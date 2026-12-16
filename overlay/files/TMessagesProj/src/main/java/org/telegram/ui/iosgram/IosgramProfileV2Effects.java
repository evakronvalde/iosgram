package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.DisplayCutout;
import android.view.View;
import android.view.WindowInsets;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LiteMode;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.ios.IosFonts;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

/** Android rendering and interaction adapters for the pure 13.3 model. */
public final class IosgramProfileV2Effects {
    private IosgramProfileV2Effects() {}

    public interface OnOrbitGiftClickListener {
        void onGiftClick(TL_stars.SavedStarGift savedStarGift);
    }

    public static float UtilitiesClamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    public static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /** Telegram iOS 13.3 profileIslandRect: an off-screen stand-in, never a visible fake pill. */
    public static void resolveIslandRect(View view, int width, RectF out) {
        if (Build.VERSION.SDK_INT >= 28) {
            WindowInsets insets = view.getRootWindowInsets();
            DisplayCutout cutout = insets == null ? null : insets.getDisplayCutout();
            if (cutout != null) {
                for (Rect rect : cutout.getBoundingRects()) {
                    if (rect.width() > 0 && rect.height() > 0 && rect.top <= dp(24)
                            && Math.abs(rect.exactCenterX() - width * 0.5f) < width * 0.2f) {
                        out.set(rect);
                        return;
                    }
                }
            }
        }
        float height = AndroidUtilities.statusBarHeight;
        out.set(width * 0.5f - dpf2(63), -height, width * 0.5f + dpf2(63), 0.0f);
    }

    public static float suctionAvatarScale(float suction) {
        return (float) Math.pow(Math.max(0.0, 1.0 - UtilitiesClamp01(suction)),
                IosgramProfileV2Model.RADIUS_EXPONENT);
    }

    public static float suctionDarkenAlpha(float suction) {
        return (float) IosgramProfileV2Model.smooth(
                IosgramProfileV2Model.ramp(UtilitiesClamp01(suction), 0.35, 0.95));
    }

    private static final class Foot {
        float x, y, inwardX, inwardY, insideX, insideY;
    }

    private static Foot capsuleFoot(RectF island, float x0, float halfStraight,
                                    float corner, float distance, float side, Foot out) {
        float straight = halfStraight - side * (x0 - island.centerX());
        float phi = distance <= straight ? 0.0f
                : Math.min((float) Math.PI * 0.5f, (distance - straight) / Math.max(0.0001f, corner));
        if (distance <= straight) {
            out.x = x0 + side * distance;
            out.y = island.bottom;
        } else {
            out.x = island.centerX() + side * (halfStraight + corner * (float) Math.sin(phi));
            out.y = island.centerY() + corner * (float) Math.cos(phi);
        }
        float depth = Math.min(dpf2(2.0f), corner * 0.5f);
        out.inwardX = -side * (float) Math.cos(phi);
        out.inwardY = (float) Math.sin(phi);
        out.insideX = out.x - side * depth * (float) Math.sin(phi);
        out.insideY = out.y - depth * (float) Math.cos(phi);
        return out;
    }

    private static final double[] neckScratch = new double[4];
    private static final Foot leftFoot = new Foot();
    private static final Foot rightFoot = new Foot();

    /** Exact ProfileSuctionShape.swift capsule/neck contour, in pixels. Avatar is drawn over its centre. */
    public static void drawSuctionNeck(Canvas canvas, Path path, Paint paint, RectF island,
                                       float avatarCx, float avatarCy, float avatarRadius, float suction,
                                       float layerAlpha) {
        float s = UtilitiesClamp01(suction);
        if (s < 0.299f || avatarRadius <= 0.0f || layerAlpha <= 0.001f) return;
        IosgramProfileV2Model.suctionNeck(s, neckScratch);
        float spread = (float) neckScratch[0];
        float angle = (float) neckScratch[1];
        float islandHandle = (float) neckScratch[2];
        float avatarHandle = (float) neckScratch[3];
        if (spread <= 0.0f) return;

        float r = Math.max(0.0f, avatarRadius);
        float corner = Math.min(island.width(), island.height()) * 0.5f;
        float halfStraight = Math.max(0.0f, island.width() * 0.5f - corner);
        float x0 = Math.max(island.centerX() - halfStraight,
                Math.min(island.centerX() + halfStraight, avatarCx));
        capsuleFoot(island, x0, halfStraight, corner, Math.max(0.0f, spread * r), -1.0f, leftFoot);
        capsuleFoot(island, x0, halfStraight, corner, Math.max(0.0f, spread * r), 1.0f, rightFoot);

        float sinA = (float) Math.sin(angle);
        float cosA = (float) Math.cos(angle);
        float floorY = island.bottom - dpf2(1.0f);
        float meetY = avatarCy - r * cosA;
        float handleScale = UtilitiesClamp01((meetY - floorY) / Math.max(0.0001f, dpf2(2.0f)));
        float attachY = Math.max(floorY, meetY);
        float p2x = avatarCx - r * sinA;
        float p3x = avatarCx + r * sinA;
        float ih = islandHandle * r * handleScale;
        float ah = avatarHandle * r * handleScale;

        path.reset();
        path.setFillType(Path.FillType.WINDING);
        path.addRoundRect(island, corner, corner, Path.Direction.CW);
        path.moveTo(leftFoot.x, leftFoot.y);
        path.lineTo(leftFoot.insideX, leftFoot.insideY);
        path.lineTo(rightFoot.insideX, rightFoot.insideY);
        path.lineTo(rightFoot.x, rightFoot.y);
        path.cubicTo(rightFoot.x + ih * rightFoot.inwardX, rightFoot.y + ih * rightFoot.inwardY,
                p3x - ah * cosA, attachY - ah * sinA, p3x, attachY);
        path.lineTo(p2x, attachY);
        path.cubicTo(p2x + ah * cosA, attachY - ah * sinA,
                leftFoot.x + ih * leftFoot.inwardX, leftFoot.y + ih * leftFoot.inwardY,
                leftFoot.x, leftFoot.y);
        path.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(Color.BLACK);
        paint.setAlpha(Math.round(255.0f * UtilitiesClamp01(layerAlpha)));
        canvas.drawPath(path, paint);
    }

    /** Kept for callers that only have the suction scalar. */
    public static void drawSuctionNeck(Canvas canvas, Path path, Paint paint, RectF island,
                                       float avatarCx, float avatarCy, float avatarRadius, float suction) {
        float alpha = (float) (IosgramProfileV2Model.smooth(IosgramProfileV2Model.ramp(suction, 0.004, 0.06))
                * (1.0 - IosgramProfileV2Model.smooth(IosgramProfileV2Model.ramp(suction, 0.96, 1.0))));
        drawSuctionNeck(canvas, path, paint, island, avatarCx, avatarCy, avatarRadius, suction, alpha);
    }

    public static final class HeaderBackdropView extends View {
        private final int currentAccount;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint patternPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint patternGroupPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final PorterDuffXfermode overlayXfermode = new PorterDuffXfermode(PorterDuff.Mode.OVERLAY);
        private final Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint headerFadeMaskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint headerLayerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint clubDimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint clubPoolPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix clubPoolMatrix = new Matrix();
        private final RadialGradient unitPoolGradient = new RadialGradient(0.0f, 0.0f, 1.0f,
                new int[]{0xFFFFFFFF, 0x5EFFFFFF, 0x00FFFFFF},
                new float[]{0.0f, 1.0f / 3.0f, 1.0f}, Shader.TileMode.CLAMP);
        private final RadialGradient unitFlashGradient = new RadialGradient(0.0f, 0.0f, 1.0f,
                new int[]{0xFFFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP);
        private final RectF fadeRect = new RectF();
        private final RectF headerLayerRect = new RectF();
        private final float[] iconScales = IosgramProfileV2Model.patternIconScales();
        private final float[] clubDropPos = new float[32];
        private final float[] clubDropTint = new float[32];
        private int clubDropCount;

        private boolean hasActiveColor;
        private int centerColor;
        private int edgeColor;
        private int pageBgColor;
        private int collectibleTextColor;
        private LinearGradient backdropGradient;
        private IosgramProfileV2Model.Gradient gradientModel;
        private int gradientWidth = -1;
        private int gradientHeight = -1;
        private LinearGradient headerFadeGradient;
        private float cachedFadeStart = Float.NaN;
        private float cachedFadeEnd = Float.NaN;
        private final int[] headerFadeColors;
        private final IosgramProfileV2Model.HeaderColorLatch headerColorLatch = new IosgramProfileV2Model.HeaderColorLatch();
        private float headerScrollOffsetPx;

        private AnimatedEmojiDrawable patternDrawable;
        private long patternEmojiId;
        private int patternColor;
        private boolean collectiblePattern;
        private boolean patternGlow;
        private PorterDuffColorFilter patternFilter;
        private int lastPatternTint;
        private RadialGradient cachedPatternMask;
        private float cachedMaskWidth = -1.0f, cachedMaskHeight = -1.0f;
        private RadialGradient cachedGlow;
        private float cachedGlowRadius = -1.0f;

        // Pattern inputs are pixels; equations are evaluated in dp.
        private float restAvatarRadius = dpf2(60);
        private float avatarCenterX;
        private float avatarCenterY = dpf2(136);
        private float avatarRadius = dpf2(60);
        private float suction;
        private float stretch;
        private float expandProgress;
        private boolean hasButtons = true;
        private boolean patternShown = true;
        private float firstCardTopY;
        private float collapseProgress;
        private float wallpaperReveal;

        private IosgramProfileV2Model.Spring clubSpring;
        private long lastClubFrameMs;
        private boolean musicClubTarget;
        private float clubBassLevel;
        private float clubBeatPulse;
        private float clubEnergy;
        private float clubStep;
        private float clubCenterRipple;
        private Object clubRuntimeShader;
        private boolean clubShaderTried;

        public HeaderBackdropView(Context context, int account) {
            super(context);
            currentAccount = account;
            pageBgColor = 0xFFF2F2F7;
            IosFonts.onNewPaint(paint);
            IosFonts.onNewPaint(patternPaint);
            maskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            headerFadeMaskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            clubPoolPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
            float[] stops = IosgramProfileV2Model.headerColorFadeStops(IosgramProfileV2Model.HEADER_COLOR_FADE_STOP_COUNT);
            headerFadeColors = new int[stops.length];
            for (int i = 0; i < stops.length; i++) {
                headerFadeColors[i] = Color.argb(Math.round(stops[i] * 255.0f), 255, 255, 255);
            }
            setWillNotDraw(false);
        }

        public boolean hasHeaderColor() {
            return hasActiveColor;
        }

        /** iOS 13.5 ProfileColorExtent.header presence (1 up to 40% collapse, smooths to 0 by 90%). */
        public float currentColorPresence() {
            if (!hasActiveColor) return 0.0f;
            return (float) IosgramProfileV2Model.headerColorPresence(collapseProgress);
        }

        /** Latched header chrome polarity (switches at 0.50 leave / 0.62 return, iOS 13.5). */
        public boolean isHeaderColoredLatched() {
            return hasActiveColor && !headerColorLatch.hasLeft();
        }

        /** Samples the active header gradient at screen y (px) with 0.55 alpha for glass button tinting. */
        public int getHeaderColorAtY(float screenYPx) {
            if (!hasActiveColor) return 0;
            if (gradientModel == null) {
                gradientModel = new IosgramProfileV2Model.Gradient(
                        IosgramProfileV2Model.Rgb.rgb24(centerColor), IosgramProfileV2Model.Rgb.rgb24(edgeColor));
            }
            float yDp = (screenYPx - headerScrollOffsetPx) / Math.max(0.5f, AndroidUtilities.density);
            IosgramProfileV2Model.Rgb c = gradientModel.atY(yDp);
            float night = getNightFactor();
            if (night > 0.001f) c = IosgramProfileV2Model.clubDimmed(c, night);
            return c.toArgb(0.55);
        }

        private float smoothedBeatScale = 1.0f;
        private long lastBeatScaleMs;

        public float getNightFactor() {
            final float factor = getClubFactor();
            if (!hasActiveColor) return factor * (1.0f - UtilitiesClamp01(collapseProgress * 1.4f));
            return factor * currentColorPresence();
        }

        public boolean isClubActiveOrAnimating() {
            return musicClubTarget || (clubSpring != null && clubSpring.running) || getClubFactor() > 0.001f;
        }

        public int getCenterColor() { return centerColor; }
        public int getEdgeColor() { return edgeColor; }

        public IosgramProfileV2Model.CardStyle getCardStyle() {
            return hasActiveColor ? IosgramProfileV2Model.cardStyle(IosgramProfileV2Model.Rgb.rgb24(edgeColor)) : null;
        }

        public int getStatusTextColor(boolean accent) {
            if (isHeaderColoredLatched()) {
                if (collectibleTextColor != 0) return ColorUtils.setAlphaComponent(collectibleTextColor | 0xFF000000, 191);
                return 0x99FFFFFF;
            }
            return accent ? org.telegram.ui.ios.IosColors.accent()
                    : Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
        }

        public void setBackdropColors(boolean colorful, int center, int edge, int pageBackground) {
            setLook(colorful, center, edge, pageBackground, 0);
        }

        public void setLook(boolean colorful, int center, int edge, int pageBackground, int textColor) {
            int opaqueCenter = center | 0xFF000000;
            int opaqueEdge = edge | 0xFF000000;
            int opaquePage = pageBackground | 0xFF000000;
            if (hasActiveColor == colorful && centerColor == opaqueCenter && edgeColor == opaqueEdge
                    && pageBgColor == opaquePage && collectibleTextColor == textColor) return;
            hasActiveColor = colorful;
            centerColor = opaqueCenter;
            edgeColor = opaqueEdge;
            pageBgColor = opaquePage;
            collectibleTextColor = textColor;
            backdropGradient = null;
            gradientModel = null;
            if (!colorful) headerColorLatch.reset();
            invalidate();
        }

        public void setPatternEmojiId(long id) {
            setPattern(id, patternColor, collectiblePattern, patternGlow);
        }

        public void setPattern(long id, int color, boolean collectible, boolean glow) {
            if (patternEmojiId == id && patternColor == color && collectiblePattern == collectible
                    && patternGlow == glow) return;
            if (patternDrawable != null) {
                patternDrawable.removeView(this);
                patternDrawable = null;
            }
            patternEmojiId = id;
            patternColor = color | 0xFF000000;
            collectiblePattern = collectible;
            patternGlow = glow;
            patternFilter = null;
            if (id != 0) {
                patternDrawable = AnimatedEmojiDrawable.make(currentAccount, 3, id);
                if (isAttachedToWindow()) patternDrawable.addView(this);
            }
            invalidate();
        }

        /** Legacy geometry entry point; the root uses updateHeaderGeometry for exact suction/pattern state. */
        public void updateGeometry(float cx, float cy, float cardTop, float collapse, float expand) {
            avatarCenterX = cx;
            avatarCenterY = cy;
            firstCardTopY = cardTop;
            collapseProgress = UtilitiesClamp01(collapse);
            expandProgress = expand;
            if (hasActiveColor) {
                headerColorLatch.update(IosgramProfileV2Model.headerColorPresence(collapseProgress));
            }
            invalidate();
        }

        public void updateHeaderGeometry(float restRadiusPx, float centerXPx, float centerYPx,
                                         float radiusPx, float suctionValue, float stretchPx,
                                         float expand, boolean buttons, boolean shown, float scrollPx) {
            updateHeaderGeometry(restRadiusPx, centerXPx, centerYPx, radiusPx, suctionValue, stretchPx,
                    expand, buttons, shown, scrollPx, firstCardTopY, collapseProgress, 0.0f);
        }

        public void updateHeaderGeometry(float restRadiusPx, float centerXPx, float centerYPx,
                                         float radiusPx, float suctionValue, float stretchPx,
                                         float expand, boolean buttons, boolean shown, float scrollPx,
                                         float cardTopPx, float collapse, float contentShiftPx) {
            restAvatarRadius = restRadiusPx;
            avatarCenterX = centerXPx;
            avatarCenterY = centerYPx;
            avatarRadius = radiusPx;
            suction = UtilitiesClamp01(suctionValue);
            stretch = Math.max(0.0f, stretchPx);
            expandProgress = expand;
            hasButtons = buttons;
            patternShown = shown;
            firstCardTopY = cardTopPx;
            collapseProgress = UtilitiesClamp01(collapse);
            headerScrollOffsetPx = contentShiftPx - Math.max(0.0f, scrollPx);
            if (hasActiveColor) {
                headerColorLatch.update(IosgramProfileV2Model.headerColorPresence(collapseProgress));
            }
            invalidate();
        }

        public void setChatWallpaperReveal(float reveal) {
            wallpaperReveal = UtilitiesClamp01(reveal);
            invalidate();
        }

        public void setMusicClubActive(boolean active) {
            if (musicClubTarget == active) return;
            musicClubTarget = active;
            float value = clubSpring == null ? 0.0f : (float) clubSpring.value;
            float velocity = clubSpring == null ? 0.0f : (float) clubSpring.velocity;
            clubSpring = new IosgramProfileV2Model.Spring(active ? 0.9 : 0.6, 0.0);
            clubSpring.set(value);
            clubSpring.velocity = velocity;
            clubSpring.animateTo(active ? 1.0 : 0.0);
            lastClubFrameMs = SystemClock.uptimeMillis();
            invalidate();
        }

        /** Real decoded-audio features. There is deliberately no wall-clock beat synthesizer. */
        public void setMusicPulse(float bass, float beat, float energy, float step) {
            clubBassLevel = UtilitiesClamp01(bass);
            clubBeatPulse = UtilitiesClamp01(beat);
            clubEnergy = UtilitiesClamp01(energy);
            clubStep = step;
        }

        public float getClubFactor() {
            if (clubSpring == null) return 0.0f;
            return (float) IosgramProfileV2Model.musicGroove(clubSpring.value, 1.0, expandProgress,
                    suction * IosgramProfileV2Model.SUCTION_END);
        }

        private static boolean isMotionAllowed() {
            return LiteMode.isEnabled(LiteMode.FLAG_ANIMATED_EMOJI_CHAT);
        }

        public float getClubBass() { return isMotionAllowed() ? clubBassLevel : 0.0f; }
        public float getClubBeat() { return isMotionAllowed() ? clubBeatPulse : 0.0f; }

        public void setClubGiftDrops(int count, float[] pos, float[] tint) {
            clubDropCount = Math.max(0, Math.min(8, count));
            if (clubDropCount > 0 && pos != null && tint != null) {
                System.arraycopy(pos, 0, clubDropPos, 0, Math.min(clubDropCount * 4, pos.length));
                System.arraycopy(tint, 0, clubDropTint, 0, Math.min(clubDropCount * 4, tint.length));
            }
        }

        /** Ripple arriving at the avatar's centre (ProfileOrbitPulse.ripple(0)), not the raw beat. */
        public void setMusicCenterRipple(float ripple) {
            clubCenterRipple = ripple;
        }

        public float getAvatarBeatScale() {
            if (!isMotionAllowed()) {
                smoothedBeatScale = 1.0f;
                return 1.0f;
            }
            final float club = getClubFactor();
            final long now = SystemClock.uptimeMillis();
            final float dt = lastBeatScaleMs == 0L ? 1.0f / 60.0f : Math.min(0.05f, Math.max(0.001f, (now - lastBeatScaleMs) / 1000.0f));
            lastBeatScaleMs = now;
            final float rawRipple = Math.max(-0.5f, Math.min(1.0f, clubCenterRipple));
            final float drive = UtilitiesClamp01(clubEnergy * 0.30f + clubBassLevel * 0.52f + clubBeatPulse * 0.42f + Math.max(0.0f, rawRipple) * 0.22f);
            final float target = 1.0f + club * drive * 0.088f;
            final float tau = target > smoothedBeatScale ? 0.085f : 0.235f;
            final float alpha = (float) (1.0 - Math.exp(-dt / tau));
            smoothedBeatScale += (target - smoothedBeatScale) * alpha;
            if (Math.abs(smoothedBeatScale - 1.0f) < 0.0004f && club < 0.002f) {
                smoothedBeatScale = 1.0f;
            }
            return smoothedBeatScale;
        }

        public int getClubAccentColor() {
            if (clubDropCount > 0) {
                float r = 0f, g = 0f, b = 0f;
                for (int i = 0; i < clubDropCount; i++) {
                    int k = i * 4;
                    r += clubDropTint[k];
                    g += clubDropTint[k + 1];
                    b += clubDropTint[k + 2];
                }
                return Color.rgb(
                        Math.round(UtilitiesClamp01(r / clubDropCount) * 255f),
                        Math.round(UtilitiesClamp01(g / clubDropCount) * 255f),
                        Math.round(UtilitiesClamp01(b / clubDropCount) * 255f));
            }
            return hasActiveColor
                    ? ColorUtils.blendARGB(centerColor, Color.WHITE, 0.32f)
                    : org.telegram.ui.ios.IosColors.accent();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (patternDrawable != null) patternDrawable.addView(this);
            lastClubFrameMs = SystemClock.uptimeMillis();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (patternDrawable != null) patternDrawable.removeView(this);
            super.onDetachedFromWindow();
        }

        private void ensureGradient(int width, int height) {
            if (backdropGradient != null && gradientWidth == width && gradientHeight == height) return;
            gradientWidth = width;
            gradientHeight = height;
            if (!hasActiveColor) {
                backdropGradient = null;
                return;
            }
            IosgramProfileV2Model.Gradient model = new IosgramProfileV2Model.Gradient(
                    IosgramProfileV2Model.Rgb.rgb24(centerColor), IosgramProfileV2Model.Rgb.rgb24(edgeColor));
            gradientModel = model;
            float gradientHeightPx = Math.max(height, dpf2(438));
            backdropGradient = new LinearGradient(0.0f, 0.0f, 0.0f, gradientHeightPx,
                    new int[]{model.top.toArgb(1), model.mid.toArgb(1), model.bottom.toArgb(1)},
                    new float[]{0.0f, dpf2(306) / gradientHeightPx, dpf2(437) / gradientHeightPx},
                    Shader.TileMode.CLAMP);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            stepClubClock();

            // Standard page surface underneath (Telegram-iOS 13.5 ProfileColorExtent.header).
            if (wallpaperReveal < 0.999f) {
                paint.setShader(null);
                paint.setColor(pageBgColor);
                paint.setAlpha(Math.round(255.0f * (1.0f - wallpaperReveal)));
                canvas.drawRect(0, 0, w, h, paint);
                paint.setAlpha(255);
            }

            float presence = currentColorPresence() * (1.0f - wallpaperReveal);
            if (hasActiveColor && presence > 0.002f) {
                ensureGradient(w, h);
                float density = AndroidUtilities.density;
                boolean hasFade = firstCardTopY > 1.0f;
                float middleY = firstCardTopY + (float) IosgramProfileV2Model.HEADER_COLOR_FADE_MIDDLE_BELOW * density;
                float halfBand = (float) (3.0 * IosgramProfileV2Model.HEADER_COLOR_FADE_SIGMA) * density;
                float fadeStart = middleY - halfBand;
                float fadeEnd = middleY + halfBand;
                float clipBottom = hasFade ? Math.min(h, Math.max(0.0f, fadeEnd + 1.0f)) : h;
                if (clipBottom > 0.5f) {
                    headerLayerRect.set(0.0f, 0.0f, w, clipBottom);
                    headerLayerPaint.setAlpha(Math.round(255.0f * UtilitiesClamp01(presence)));
                    int layer = canvas.saveLayer(headerLayerRect, headerLayerPaint);
                    canvas.save();
                    canvas.translate(0.0f, headerScrollOffsetPx);
                    paint.setShader(backdropGradient);
                    paint.setAlpha(255);
                    canvas.drawRect(0.0f, -dpf2(2000) - headerScrollOffsetPx, w, clipBottom - headerScrollOffsetPx, paint);
                    paint.setShader(null);
                    canvas.restore();

                    // Night dims only the coloured header; Reduce Motion keeps steady dim with bass=beat=0.
                    float night = getClubFactor() * UtilitiesClamp01(presence);
                    if (night > 0.002f) {
                        drawClubLight(canvas, w, (int) Math.ceil(clipBottom), night);
                    }
                    drawPattern(canvas);

                    if (hasFade && fadeStart < clipBottom) {
                        if (headerFadeGradient == null || Math.abs(cachedFadeStart - fadeStart) > 0.5f
                                || Math.abs(cachedFadeEnd - fadeEnd) > 0.5f) {
                            cachedFadeStart = fadeStart;
                            cachedFadeEnd = fadeEnd;
                            headerFadeGradient = new LinearGradient(0.0f, fadeStart, 0.0f, Math.max(fadeStart + 1.0f, fadeEnd),
                                    headerFadeColors, null, Shader.TileMode.CLAMP);
                        }
                        headerFadeMaskPaint.setShader(headerFadeGradient);
                        canvas.drawRect(0.0f, Math.max(0.0f, fadeStart), w, clipBottom, headerFadeMaskPaint);
                        headerFadeMaskPaint.setShader(null);
                    }
                    canvas.restoreToCount(layer);
                }
            } else {
                // Phase 31: on plain/AMOLED profiles (no peerColor), still render the user's custom emoji
                // wallpaper pattern and the dynamic beat-reactive club glow + gift light pools!
                final float plainPresence = (1.0f - wallpaperReveal) * (1.0f - UtilitiesClamp01(collapseProgress * 1.4f));
                if (plainPresence > 0.002f) {
                    final float night = getClubFactor() * plainPresence;
                    if (night > 0.002f) {
                        drawClubLight(canvas, w, h, night);
                    }
                    if ((patternDrawable != null || patternGlow) && patternShown) {
                        drawPattern(canvas);
                    }
                }
            }
            scheduleClubFrame();
        }

        public void stepClubClock() {
            if (clubSpring == null || !clubSpring.running) return;
            long now = SystemClock.uptimeMillis();
            float dt = lastClubFrameMs == 0L ? 0.0f : (now - lastClubFrameMs) / 1000.0f;
            lastClubFrameMs = now;
            clubSpring.step(dt, 0.0005, false);
        }

        private void scheduleClubFrame() {
            boolean moving = clubSpring != null && clubSpring.running;
            boolean live = musicClubTarget && getClubFactor() > 0.001f;
            if ((!moving && !live) || !isAttachedToWindow() || getVisibility() != VISIBLE
                    || getWindowVisibility() != VISIBLE
                    || !org.telegram.messenger.ApplicationLoader.isScreenOn
                    || org.telegram.messenger.ApplicationLoader.mainInterfacePaused) return;
            postInvalidateOnAnimation();
        }

        private void drawClubLight(Canvas canvas, int w, int h, float night) {
            float cx = avatarCenterX > 0 ? avatarCenterX : w * 0.5f;
            float cy = avatarCenterY > 0 ? avatarCenterY : dpf2(136);
            float radius = Math.max(dpf2(1), restAvatarRadius);
            int fallback = hasActiveColor
                    ? ColorUtils.blendARGB(centerColor, Color.WHITE, 0.3f)
                    : getClubAccentColor();
            float fbR = Color.red(fallback) / 255.0f;
            float fbG = Color.green(fallback) / 255.0f;
            float fbB = Color.blue(fallback) / 255.0f;
            float bass = getClubBass(), beat = getClubBeat();

            if (hasActiveColor && Build.VERSION.SDK_INT >= 33) {
                if (!clubShaderTried) {
                    clubShaderTried = true;
                    try (java.io.InputStream input = getResources().openRawResource(org.telegram.messenger.R.raw.ios_profile_club)) {
                        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                        byte[] buffer = new byte[1024];
                        int read;
                        while ((read = input.read(buffer)) > 0) bytes.write(buffer, 0, read);
                        clubRuntimeShader = new android.graphics.RuntimeShader(bytes.toString("UTF-8"));
                    } catch (Throwable ignore) {
                        clubRuntimeShader = null;
                    }
                }
                if (clubRuntimeShader instanceof android.graphics.RuntimeShader) {
                    try {
                        android.graphics.RuntimeShader shader = (android.graphics.RuntimeShader) clubRuntimeShader;
                        shader.setFloatUniform("uSize", w, h);
                        shader.setFloatUniform("uCenter", cx, cy);
                        shader.setFloatUniform("uAvatarR", radius);
                        shader.setFloatUniform("uClub", night);
                        shader.setFloatUniform("uBass", bass);
                        shader.setFloatUniform("uBeat", beat);
                        shader.setFloatUniform("uFallback", fbR, fbG, fbB);
                        shader.setIntUniform("uCount", clubDropCount);
                        shader.setFloatUniform("uDropPos", clubDropPos);
                        shader.setFloatUniform("uDropTint", clubDropTint);
                        paint.setShader(shader);
                        paint.setAlpha(255);
                        canvas.drawRect(0, 0, w, h, paint);
                        paint.setShader(null);
                        return;
                    } catch (Throwable ignore) {
                        clubRuntimeShader = null;
                        paint.setShader(null);
                    }
                }
            }

            if (hasActiveColor) {
                clubDimPaint.setColor(Color.argb(Math.round(night * (0.5f - 0.14f * bass) * 255), 0, 0, 0));
                canvas.drawRect(0, 0, w, h, clubDimPaint);
            }
            // Phase 31: always draw a soft dynamic aura radiating outward from the avatar to the beat
            final float auraDrive = UtilitiesClamp01(0.32f + 0.38f * bass + 0.30f * beat + 0.18f * clubEnergy);
            final float auraAlpha = UtilitiesClamp01(night * (hasActiveColor ? 0.34f : 0.44f) * auraDrive);
            if (auraAlpha > 0.004f) {
                final float auraR = radius * (2.65f + 1.15f * bass + 0.75f * beat);
                clubPoolMatrix.setScale(auraR, auraR);
                clubPoolMatrix.postTranslate(cx, cy);
                unitPoolGradient.setLocalMatrix(clubPoolMatrix);
                clubPoolPaint.setShader(unitPoolGradient);
                clubPoolPaint.setColorFilter(poolFilterFor(8, getClubAccentColor()));
                clubPoolPaint.setAlpha(Math.round(auraAlpha * 255));
                canvas.drawCircle(cx, cy, auraR, clubPoolPaint);
            }
            float sumR = 0, sumG = 0, sumB = 0;
            for (int i = 0; i < clubDropCount; i++) {
                int k = i * 4;
                float r = clubDropPos[k + 2];
                if (r < 0.5f) continue;
                float tr = clubDropTint[k], tg = clubDropTint[k + 1], tb = clubDropTint[k + 2];
                sumR += tr; sumG += tg; sumB += tb;
                float reach = r * 2.6f * 3.0f;
                float peak = UtilitiesClamp01(night * (0.1f + 0.32f * clubDropPos[k + 3]));
                if (peak <= 0.002f) continue;
                int rgb = Color.rgb(Math.round(UtilitiesClamp01(tr) * 255),
                        Math.round(UtilitiesClamp01(tg) * 255), Math.round(UtilitiesClamp01(tb) * 255));
                clubPoolMatrix.setScale(reach, reach);
                clubPoolMatrix.postTranslate(clubDropPos[k], clubDropPos[k + 1]);
                unitPoolGradient.setLocalMatrix(clubPoolMatrix);
                clubPoolPaint.setShader(unitPoolGradient);
                clubPoolPaint.setColorFilter(poolFilterFor(i, rgb));
                clubPoolPaint.setAlpha(Math.round(peak * 255));
                canvas.drawCircle(clubDropPos[k], clubDropPos[k + 1], reach, clubPoolPaint);
            }
            if (beat > 0.001f) {
                float flashAlpha = UtilitiesClamp01(0.22f * beat * night);
                if (flashAlpha > 0.002f) {
                    int flash = clubDropCount > 0 ? Color.rgb(Math.round(sumR / clubDropCount * 255),
                            Math.round(sumG / clubDropCount * 255), Math.round(sumB / clubDropCount * 255)) : fallback;
                    float flashR = radius * 8.0f;
                    clubPoolMatrix.setScale(flashR, flashR);
                    clubPoolMatrix.postTranslate(cx, cy);
                    unitFlashGradient.setLocalMatrix(clubPoolMatrix);
                    clubPoolPaint.setShader(unitFlashGradient);
                    clubPoolPaint.setColorFilter(poolFilterFor(8, flash));
                    clubPoolPaint.setAlpha(Math.round(flashAlpha * 255));
                    canvas.drawCircle(cx, cy, flashR, clubPoolPaint);
                }
            }
            clubPoolPaint.setShader(null);
            clubPoolPaint.setColorFilter(null);
            clubPoolPaint.setAlpha(255);
        }

        private final int[] clubPoolFilterColors = new int[9];
        private final PorterDuffColorFilter[] clubPoolFilters = new PorterDuffColorFilter[9];

        private PorterDuffColorFilter poolFilterFor(int slot, int rgb) {
            if (clubPoolFilters[slot] == null || clubPoolFilterColors[slot] != rgb) {
                clubPoolFilterColors[slot] = rgb;
                clubPoolFilters[slot] = new PorterDuffColorFilter(rgb, PorterDuff.Mode.SRC_IN);
            }
            return clubPoolFilters[slot];
        }

        private void drawPattern(Canvas canvas) {
            if ((patternDrawable == null && !patternGlow) || !patternShown) return;
            float shown = (float) (1.0 - IosgramProfileV2Model.smooth(
                    IosgramProfileV2Model.ramp(expandProgress, 0.0, 0.3)));
            if (shown <= 0.001f) return;
            float density = AndroidUtilities.density;
            float cx = avatarCenterX, cy = avatarCenterY;

            if (patternGlow) {
                float glowAlpha = shown * (float) (1.0 - IosgramProfileV2Model.smooth(
                        IosgramProfileV2Model.ramp(suction, 0.0, 0.5)));
                float glowRadius = dpf2(150);
                if (glowAlpha > 0.001f) {
                    if (cachedGlow == null || cachedGlowRadius != glowRadius) {
                        cachedGlowRadius = glowRadius;
                        int[] colors = new int[6];
                        float[] stops = new float[6];
                        for (int i = 0; i < 6; i++) {
                            float step = 1.0f - i / 5.0f;
                            colors[i] = Color.argb(Math.round(0.4f * step * step * 255), 255, 255, 255);
                            stops[i] = i / 5.0f;
                        }
                        cachedGlow = new RadialGradient(0, 0, glowRadius, colors, stops, Shader.TileMode.CLAMP);
                    }
                    canvas.save();
                    canvas.translate(cx, cy);
                    glowPaint.setShader(cachedGlow);
                    glowPaint.setAlpha(Math.round(glowAlpha * 255));
                    canvas.drawCircle(0, 0, glowRadius, glowPaint);
                    glowPaint.setShader(null);
                    canvas.restore();
                }
            }
            if (patternDrawable == null) return;

            boolean collectible = collectiblePattern;
            float fadeWidth = dpf2(380);
            float fadeHeight = dpf2(collectible && hasButtons ? 327 : 254);
            fadeRect.set(cx - fadeWidth * 0.5f, cy - fadeHeight * 0.5f,
                    cx + fadeWidth * 0.5f, cy + fadeHeight * 0.5f);
            if (cachedPatternMask == null || cachedMaskWidth != fadeWidth || cachedMaskHeight != fadeHeight) {
                cachedMaskWidth = fadeWidth;
                cachedMaskHeight = fadeHeight;
                // RadialGradient is circular in an untransformed canvas; scale Y to today's elliptical fade.
                cachedPatternMask = new RadialGradient(0, 0, fadeWidth * 0.5f,
                        new int[]{0x99FFFFFF, Color.TRANSPARENT}, null, Shader.TileMode.CLAMP);
            }

            final boolean plainDark = !hasActiveColor && AndroidUtilities.computePerceivedBrightness(pageBgColor) < 0.5f;
            patternGroupPaint.setAlpha(Math.round(shown * 255));
            patternGroupPaint.setXfermode((collectible || !hasActiveColor) ? null : overlayXfermode);
            int layer = canvas.saveLayer(fadeRect, patternGroupPaint);
            canvas.save();
            canvas.translate(fadeRect.left, fadeRect.top);
            int tint;
            if (collectible) {
                tint = patternColor;
            } else if (!hasActiveColor) {
                tint = plainDark ? 0x38FFFFFF : 0x20000000;
            } else {
                tint = AndroidUtilities.computePerceivedBrightness(centerColor) < 0.18f ? 0x44FFFFFF : Color.BLACK;
            }
            if (patternFilter == null || lastPatternTint != tint) {
                lastPatternTint = tint;
                patternFilter = new PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN);
            }
            patternDrawable.setColorFilter(patternFilter);

            float restRadiusDp = restAvatarRadius / density;
            float radiusDp = avatarRadius / density;
            float stretchDp = stretch / density;
            float grow = Math.max(radiusDp - restRadiusDp, 0.0f);
            float scatter = (float) IosgramProfileV2Model.smooth(
                    IosgramProfileV2Model.ramp(expandProgress, 0.0, 0.5));
            float firstDistance = restRadiusDp + 22.0f;
            float span = (float) (Math.PI * 2.0 / 6.0);
            int index = 0;
            for (int ring = 0; ring < 5; ring++) {
                float e = (float) IosgramProfileV2Model.smooth(
                        IosgramProfileV2Model.ramp(suction, 0.07 * ring, 0.55 + 0.07 * ring));
                float ringAlpha = (float) (1.0 - IosgramProfileV2Model.smooth(
                        IosgramProfileV2Model.ramp(e, 0.55, 1.0)));
                for (int icon = 0; icon < 6; icon++, index++) {
                    float angle = (float) (-Math.PI * 0.5 + icon * span + (ring % 2 != 0 ? span * 0.5 : 0.0));
                    angle += 1.2f * e * e * (Math.cos(angle) < 0.0 ? -1.0f : 1.0f);
                    float distance = firstDistance + ring * 28.0f + grow
                            + stretchDp * (0.25f + 0.1f * ring) + scatter * (90.0f + 30.0f * ring);
                    distance *= 1.0f - e;
                    float x = fadeWidth * 0.5f + (float) Math.cos(angle) * distance * density;
                    float y = fadeHeight * 0.5f + (float) Math.sin(angle) * distance * density;
                    float side = (float) Math.floor(26.0f * iconScales[index]) * density * (1.0f - 0.5f * e);
                    patternDrawable.setAlpha(Math.round(0.8f * ringAlpha * 255));
                    patternDrawable.setBounds(Math.round(x - side * 0.5f), Math.round(y - side * 0.5f),
                            Math.round(x + side * 0.5f), Math.round(y + side * 0.5f));
                    patternDrawable.draw(canvas);
                }
            }
            canvas.translate(fadeWidth * 0.5f, fadeHeight * 0.5f);
            canvas.scale(1.0f, fadeHeight / fadeWidth);
            maskPaint.setShader(cachedPatternMask);
            maskPaint.setAlpha(255);
            canvas.drawCircle(0.0f, 0.0f, fadeWidth * 0.5f, maskPaint);
            maskPaint.setShader(null);
            canvas.restore();
            canvas.restoreToCount(layer);
        }
    }
}
