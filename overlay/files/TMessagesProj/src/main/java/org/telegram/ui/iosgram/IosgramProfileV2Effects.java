package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DocumentObject;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.ios.IosColors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Port of Telegram-iOS 13.3 ProfileBackdrop.swift, ProfileHeaderPatternView.swift,
 * ProfileSuctionShape.swift, ProfileClubLight.metal, ProfileGiftOrbits.swift,
 * ProfileOrbit.swift, ProfileGiftDrop.metal, ProfileGiftSparkles.swift,
 * and ProfileGiftDropPlacement.swift.
 */
public final class IosgramProfileV2Effects {

    private static RuntimeShader sClubShader;
    private static boolean sClubShaderFailed;

    private static RuntimeShader sGiftDropShader;
    private static boolean sGiftDropShaderFailed;

    private IosgramProfileV2Effects() {
    }

    // =========================================================================================
    // 1. PROFILE BACKDROP PALETTE & 5-RING SEEDED PATTERN
    // =========================================================================================

    public static final class ProfileBackdropPalette {
        public final boolean hasColorBackdrop;
        public final boolean isPhotoSampled;
        public final int topColor;
        public final int midColor;
        public final int bottomColor;
        public final int patternColor;
        public final int textColor;
        public final int buttonFillColor;
        public final long backgroundEmojiId;

        public ProfileBackdropPalette(
            boolean hasColorBackdrop,
            int topColor,
            int midColor,
            int bottomColor,
            int patternColor,
            int textColor,
            int buttonFillColor,
            long backgroundEmojiId
        ) {
            this(hasColorBackdrop, false, topColor, midColor, bottomColor, patternColor, textColor, buttonFillColor, backgroundEmojiId);
        }

        public ProfileBackdropPalette(
            boolean hasColorBackdrop,
            boolean isPhotoSampled,
            int topColor,
            int midColor,
            int bottomColor,
            int patternColor,
            int textColor,
            int buttonFillColor,
            long backgroundEmojiId
        ) {
            this.hasColorBackdrop = hasColorBackdrop;
            this.isPhotoSampled = isPhotoSampled;
            this.topColor = topColor;
            this.midColor = midColor;
            this.bottomColor = bottomColor;
            this.patternColor = patternColor;
            this.textColor = textColor;
            this.buttonFillColor = buttonFillColor;
            this.backgroundEmojiId = backgroundEmojiId;
        }
    }

    public static ProfileBackdropPalette resolvePeerPalette(
        int currentAccount,
        TLRPC.User user,
        TLRPC.Chat chat,
        StarsController.GiftsList giftsList,
        boolean isDarkTheme
    ) {
        // 1. Collectible emoji status (TL_emojiStatusCollectible) carries its own backdrop + pattern
        TLRPC.EmojiStatus status = user != null ? user.emoji_status : (chat != null ? chat.emoji_status : null);
        if (status instanceof TLRPC.TL_emojiStatusCollectible) {
            TLRPC.TL_emojiStatusCollectible col = (TLRPC.TL_emojiStatusCollectible) status;
            if (col.center_color != 0 || col.edge_color != 0) {
                int center = 0xFF000000 | col.center_color;
                int edge = 0xFF000000 | (col.edge_color != 0 ? col.edge_color : col.center_color);
                return buildProfileGradientPalette(
                    center, edge,
                    col.pattern_color != 0 ? (0x78000000 | (col.pattern_color & 0x00FFFFFF)) : ColorUtils.setAlphaComponent(Color.WHITE, 64),
                    col.text_color != 0 ? (0xFF000000 | col.text_color) : Color.WHITE,
                    col.pattern_document_id,
                    false
                );
            }
        }

        // 2. Explicit PeerColor profile palette (UserObject / ChatObject)
        int colorId = -1;
        long bgEmojiId = 0L;
        if (user != null) {
            colorId = UserObject.getProfileColorId(user);
            bgEmojiId = UserObject.getProfileEmojiId(user);
        } else if (chat != null) {
            colorId = org.telegram.messenger.ChatObject.getProfileColorId(chat);
            bgEmojiId = org.telegram.messenger.ChatObject.getProfileEmojiId(chat);
        }
        if (colorId >= 0) {
            MessagesController.PeerColors peerColors = MessagesController.getInstance(currentAccount).profilePeerColors;
            MessagesController.PeerColor pc = peerColors != null ? peerColors.getColor(colorId) : null;
            if (pc != null) {
                int c1 = pc.getColor1(isDarkTheme);
                int c2 = pc.getColor2(isDarkTheme);
                return buildProfileGradientPalette(
                    c1, c2,
                    ColorUtils.setAlphaComponent(Color.WHITE, 68),
                    Color.WHITE,
                    bgEmojiId,
                    false
                );
            }
        }

        // 3. First worn / pinned unique collectible gift backdrop
        if (giftsList != null && giftsList.gifts != null) {
            for (int i = 0, sz = giftsList.gifts.size(); i < sz; i++) {
                TL_stars.SavedStarGift saved = giftsList.gifts.get(i);
                if (saved == null || !(saved.gift instanceof TL_stars.TL_starGiftUnique)) {
                    continue;
                }
                if (!saved.pinned_to_top && i > 0) {
                    continue;
                }
                TL_stars.TL_starGiftUnique unique = (TL_stars.TL_starGiftUnique) saved.gift;
                if (unique.attributes == null) {
                    continue;
                }
                TL_stars.starGiftAttributeBackdrop backdrop = null;
                TL_stars.starGiftAttributePattern pattern = null;
                for (int a = 0; a < unique.attributes.size(); a++) {
                    TL_stars.StarGiftAttribute attr = unique.attributes.get(a);
                    if (attr instanceof TL_stars.starGiftAttributeBackdrop) {
                        backdrop = (TL_stars.starGiftAttributeBackdrop) attr;
                    } else if (attr instanceof TL_stars.starGiftAttributePattern) {
                        pattern = (TL_stars.starGiftAttributePattern) attr;
                    }
                }
                if (backdrop != null) {
                    int center = 0xFF000000 | backdrop.center_color;
                    int edge = 0xFF000000 | backdrop.edge_color;
                    int patCol = ColorUtils.setAlphaComponent(0xFF000000 | backdrop.pattern_color, 92);
                    int txtCol = backdrop.text_color != 0 ? (0xFF000000 | backdrop.text_color) : Color.WHITE;
                    long patDocId = (pattern != null && pattern.document != null) ? pattern.document.id : bgEmojiId;
                    return buildProfileGradientPalette(center, edge, patCol, txtCol, patDocId, false);
                }
            }
        }

        // 4. Neutral system grouped background (ProfileBackdrop.swift non-colored profile)
        int pageBg = IosColors.systemGroupedBackground(isDarkTheme);
        int text = IosColors.label(isDarkTheme);
        int btnFill = isDarkTheme ? 0xCC2C2C2E : 0xD9FFFFFF;
        return new ProfileBackdropPalette(false, false, pageBg, pageBg, pageBg, 0, text, btnFill, bgEmojiId);
    }

    /**
     * Port of ProfileBackdrop.swift ProfileGradient:
     * top = center * 0.915, mid = mix(top, edge, 0.75), bottom = edge.
     */
    public static ProfileBackdropPalette buildProfileGradientPalette(
        int centerColor,
        int edgeColor,
        int patternColor,
        int textColor,
        long bgEmojiId,
        boolean isPhotoSampled
    ) {
        int top = scaleRgb(centerColor, 0.915f);
        int mid = ColorUtils.blendARGB(top, edgeColor, 0.75f);
        int bottom = 0xFF000000 | (edgeColor & 0x00FFFFFF);
        int btnFill = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(edgeColor, Color.BLACK, 0.24f), 148);
        return new ProfileBackdropPalette(true, isPhotoSampled, top, mid, bottom, patternColor, textColor, btnFill, bgEmojiId);
    }

    public static ProfileBackdropPalette buildPhotoSampledPalette(int centerColor, int edgeColor, long bgEmojiId) {
        return buildProfileGradientPalette(
            centerColor,
            edgeColor,
            ColorUtils.setAlphaComponent(Color.WHITE, 56),
            Color.WHITE,
            bgEmojiId,
            true
        );
    }

    private static int scaleRgb(int c, float factor) {
        int r = Math.min(255, Math.max(0, Math.round(Color.red(c) * factor)));
        int g = Math.min(255, Math.max(0, Math.round(Color.green(c) * factor)));
        int b = Math.min(255, Math.max(0, Math.round(Color.blue(c) * factor)));
        return Color.rgb(r, g, b);
    }

    public static boolean sampleAvatarBackdrop(Bitmap bitmap, int[] outTwoColors) {
        if (bitmap == null || bitmap.isRecycled() || outTwoColors == null || outTwoColors.length < 2) {
            return false;
        }
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        if (w < 4 || h < 4) {
            return false;
        }
        long tr = 0, tg = 0, tb = 0, tw = 0;
        long br = 0, bg = 0, bb = 0, bw = 0;
        int stepX = Math.max(1, w / 16);
        int stepY = Math.max(1, h / 16);
        float[] hsl = new float[3];
        for (int y = 0; y < h; y += stepY) {
            boolean lower = y >= h / 2;
            for (int x = 0; x < w; x += stepX) {
                int px = bitmap.getPixel(x, y);
                if (Color.alpha(px) < 160) {
                    continue;
                }
                ColorUtils.colorToHSL(px, hsl);
                int weight = 1 + Math.round(hsl[1] * 4.0f);
                if (lower) {
                    br += (long) Color.red(px) * weight;
                    bg += (long) Color.green(px) * weight;
                    bb += (long) Color.blue(px) * weight;
                    bw += weight;
                } else {
                    tr += (long) Color.red(px) * weight;
                    tg += (long) Color.green(px) * weight;
                    tb += (long) Color.blue(px) * weight;
                    tw += weight;
                }
            }
        }
        if (tw == 0 && bw == 0) {
            return false;
        }
        int c1 = tw > 0 ? Color.rgb((int) (tr / tw), (int) (tg / tw), (int) (tb / tw)) : 0xFF3A5A8C;
        int c2 = bw > 0 ? Color.rgb((int) (br / bw), (int) (bg / bw), (int) (bb / bw)) : c1;
        outTwoColors[0] = tuneBackdropColor(c1, 0.34f);
        outTwoColors[1] = tuneBackdropColor(c2, 0.28f);
        return true;
    }

    private static int tuneBackdropColor(int color, float targetL) {
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(color, hsl);
        hsl[1] = Math.min(0.66f, Math.max(0.22f, hsl[1] * 1.15f));
        hsl[2] = Math.min(0.46f, Math.max(0.24f, hsl[2] * 0.55f + targetL * 0.45f));
        return ColorUtils.HSLToColor(hsl);
    }

    // =========================================================================================
    // 2. HEADER BACKDROP VIEW (ProfileGradient + 5-Ring Seeded Pattern + Club Light)
    // =========================================================================================

    public static final class HeaderBackdropView extends View {
        // Port of ProfileHeaderPatternView.swift: 5 concentric rings * 6 icons = 30 icons
        private static final int PATTERN_RINGS = 5;
        private static final int ICONS_PER_RING = 6;
        private static final int TOTAL_ICONS = PATTERN_RINGS * ICONS_PER_RING;
        private static final float[] DETERMINISTIC_SCALES = new float[TOTAL_ICONS];

        static {
            // Seeded deterministic scales in [0.70 .. 1.00] matching LokiRng(123, 0, 0)
            long state = 0x123456789ABCDEFL;
            for (int i = 0; i < TOTAL_ICONS; i++) {
                state ^= (state << 13);
                state ^= (state >>> 7);
                state ^= (state << 17);
                float u = ((state >>> 40) & 0xFFFFL) / 65535.0f;
                DETERMINISTIC_SCALES[i] = 0.70f + 0.30f * u;
            }
        }

        private final int currentAccount;
        private ProfileBackdropPalette palette;
        private ProfileBackdropPalette fromPalette;
        private long paletteAnimStartMs;
        private static final long PALETTE_CROSSFADE_MS = 240L;

        private int pageBackgroundColor;
        private float headerBottomPx;
        private float avatarCenterX;
        private float avatarCenterY;
        private float avatarRadiusPx;
        private float suctionFraction;
        private float expandFraction;

        // Driven smoothly at 60fps by IosgramProfileV2MusicEngine
        private float clubProgress;
        private float beatBass;
        private float beatPulse;

        private AnimatedEmojiDrawable patternEmojiDrawable;
        private long boundEmojiId;
        private GiftOrbitsController giftOrbits;

        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fallbackPatternPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix glowMatrix = new Matrix();
        private final RadialGradient unitGlowGradient = new RadialGradient(
            0.0f, 0.0f, 1.0f,
            new int[]{0x58FFFFFF, 0x24FFFFFF, 0x00FFFFFF},
            new float[]{0.0f, 0.55f, 1.0f},
            Shader.TileMode.CLAMP
        );
        private LinearGradient cachedShader;
        private int cachedShaderW;
        private float cachedShaderFadeBottom;
        private int cachedTop;
        private int cachedMid;
        private int cachedBot;
        private int cachedPage;

        public HeaderBackdropView(Context context, int currentAccount) {
            super(context);
            this.currentAccount = currentAccount;
            glowPaint.setShader(unitGlowGradient);
        }

        public void setGiftOrbits(GiftOrbitsController orbits) {
            this.giftOrbits = orbits;
        }

        public void setPalette(ProfileBackdropPalette newPalette, int pageBackgroundColor) {
            setPaletteAnimated(newPalette, pageBackgroundColor, this.palette != null);
        }

        public void setPaletteAnimated(ProfileBackdropPalette newPalette, int pageBackgroundColor, boolean animate) {
            if (animate && this.palette != null && newPalette != null
                && (this.palette.topColor != newPalette.topColor || this.palette.bottomColor != newPalette.bottomColor)) {
                this.fromPalette = this.palette;
                this.paletteAnimStartMs = SystemClock.uptimeMillis();
            } else {
                this.fromPalette = null;
                this.paletteAnimStartMs = 0L;
            }
            this.palette = newPalette;
            this.pageBackgroundColor = pageBackgroundColor;
            this.cachedShader = null;

            long emojiId = newPalette != null ? newPalette.backgroundEmojiId : 0L;
            if (emojiId != boundEmojiId) {
                detachPatternDrawable();
                boundEmojiId = emojiId;
                if (emojiId != 0L && isAttachedToWindow()) {
                    attachPatternDrawable(emojiId);
                }
            }
            invalidate();
        }

        public void setHeaderGeometry(float headerBottomPx, float avatarCenterX, float avatarCenterY, float avatarRadiusPx) {
            setHeaderGeometry(headerBottomPx, avatarCenterX, avatarCenterY, avatarRadiusPx, 0.0f, 0.0f);
        }

        public void setHeaderGeometry(
            float headerBottomPx,
            float avatarCenterX,
            float avatarCenterY,
            float avatarRadiusPx,
            float suctionFraction,
            float expandFraction
        ) {
            if (Math.abs(this.headerBottomPx - headerBottomPx) > 0.5f) {
                this.cachedShader = null;
            }
            this.headerBottomPx = headerBottomPx;
            this.avatarCenterX = avatarCenterX;
            this.avatarCenterY = avatarCenterY;
            this.avatarRadiusPx = avatarRadiusPx;
            this.suctionFraction = clamp01(suctionFraction);
            this.expandFraction = clamp01(expandFraction);
            invalidate();
        }

        public void setClubActive(boolean active) {
            if (!active && clubProgress > 0.0f) {
                clubProgress = 0.0f;
                beatBass = 0.0f;
                beatPulse = 0.0f;
                invalidate();
            }
        }

        public void setMusicClubState(float night, float bass, float beat) {
            float n = clamp01(night);
            if (Math.abs(this.clubProgress - n) > 0.002f
                || Math.abs(this.beatBass - bass) > 0.004f
                || Math.abs(this.beatPulse - beat) > 0.004f) {
                this.clubProgress = n;
                this.beatBass = clamp01(bass);
                this.beatPulse = clamp01(beat);
                invalidate();
            }
        }

        private void attachPatternDrawable(long docId) {
            if (docId == 0L) {
                return;
            }
            patternEmojiDrawable = AnimatedEmojiDrawable.make(currentAccount, AnimatedEmojiDrawable.CACHE_TYPE_ALERT_PREVIEW, docId);
            patternEmojiDrawable.addView(this);
        }

        private void detachPatternDrawable() {
            if (patternEmojiDrawable != null) {
                patternEmojiDrawable.removeView(this);
                patternEmojiDrawable = null;
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (boundEmojiId != 0L && patternEmojiDrawable == null) {
                attachPatternDrawable(boundEmojiId);
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            detachPatternDrawable();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            if (palette == null || !palette.hasColorBackdrop) {
                canvas.drawColor(pageBackgroundColor);
                return;
            }

            int topCol = palette.topColor;
            int midCol = palette.midColor;
            int botCol = palette.bottomColor;
            boolean animatingPalette = false;
            if (fromPalette != null && paletteAnimStartMs > 0L) {
                float t = (SystemClock.uptimeMillis() - paletteAnimStartMs) / (float) PALETTE_CROSSFADE_MS;
                if (t >= 1.0f) {
                    fromPalette = null;
                    paletteAnimStartMs = 0L;
                } else {
                    float s = smoothstep(0.0f, 1.0f, t);
                    topCol = ColorUtils.blendARGB(fromPalette.topColor, palette.topColor, s);
                    midCol = ColorUtils.blendARGB(fromPalette.midColor, palette.midColor, s);
                    botCol = ColorUtils.blendARGB(fromPalette.bottomColor, palette.bottomColor, s);
                    animatingPalette = true;
                }
            }

            // ProfileHeaderColorFade: Gaussian-like tail (sigma = 24dp, middleY = firstCardMinY + 24dp)
            float sigma = AndroidUtilities.dp(24.0f);
            float middleY = Math.max(AndroidUtilities.dp(220.0f), headerBottomPx + sigma);
            float fadeTop = Math.max(AndroidUtilities.dp(140.0f), middleY - 2.6f * sigma);
            float fadeBot = Math.min((float) h, middleY + 2.8f * sigma);
            float midStopY = Math.min(fadeTop * 0.85f, AndroidUtilities.dp(260.0f));

            if (cachedShader == null
                || cachedShaderW != w
                || Math.abs(cachedShaderFadeBottom - fadeBot) > 1.0f
                || cachedTop != topCol
                || cachedMid != midCol
                || cachedBot != botCol
                || cachedPage != pageBackgroundColor) {
                cachedShaderW = w;
                cachedShaderFadeBottom = fadeBot;
                cachedTop = topCol;
                cachedMid = midCol;
                cachedBot = botCol;
                cachedPage = pageBackgroundColor;
                float denom = Math.max(fadeBot, 1.0f);
                float s1 = clamp01(midStopY / denom);
                float s2 = clamp01(fadeTop / denom);
                float s3 = clamp01(middleY / denom);
                cachedShader = new LinearGradient(
                    0.0f, 0.0f, 0.0f, denom,
                    new int[]{
                        topCol,
                        midCol,
                        botCol,
                        ColorUtils.blendARGB(botCol, pageBackgroundColor, 0.50f),
                        pageBackgroundColor
                    },
                    new float[]{0.0f, s1, Math.max(s1 + 0.02f, s2), Math.max(s2 + 0.02f, s3), 1.0f},
                    Shader.TileMode.CLAMP
                );
            }
            bgPaint.setShader(cachedShader);
            canvas.drawRect(0.0f, 0.0f, w, h, bgPaint);

            // Soft 300dp center glow behind the avatar (ProfileHeaderPatternView.swift)
            float visFade = (1.0f - smoothstep(0.35f, 0.92f, expandFraction));
            if (visFade > 0.01f && avatarRadiusPx > 0.0f) {
                float glowR = AndroidUtilities.dp(240.0f);
                glowMatrix.reset();
                glowMatrix.setScale(glowR, glowR);
                glowMatrix.postTranslate(avatarCenterX, avatarCenterY);
                unitGlowGradient.setLocalMatrix(glowMatrix);
                glowPaint.setAlpha(Math.round(110.0f * visFade * (1.0f - suctionFraction * 0.65f)));
                canvas.drawRect(0.0f, 0.0f, w, Math.min(h, fadeBot), glowPaint);
            }

            // 5-Ring x 6-Icon Seeded Pattern Halo (ProfileHeaderPatternView.swift)
            drawFiveRingPatternHalo(canvas, w, Math.min(h, fadeBot), visFade);

            // Night-club backdrop dim + gift drop floor light pools + avatar beat flash
            if (clubProgress > 0.004f) {
                drawProfileClubLight(
                    canvas, w, Math.min(h, Math.round(fadeBot)),
                    avatarCenterX, avatarCenterY,
                    clubProgress, beatBass, beatPulse,
                    giftOrbits
                );
            }

            if (animatingPalette) {
                postInvalidateOnAnimation();
            }
        }

        private void drawFiveRingPatternHalo(Canvas canvas, int w, float maxBottomY, float visFade) {
            if (visFade <= 0.01f || (patternEmojiDrawable == null && palette.patternColor == 0)) {
                return;
            }
            float baseAvatarR = Math.max(AndroidUtilities.dp(60.0f), avatarRadiusPx);
            float firstRingGap = AndroidUtilities.dp(22.0f);
            float ringDistance = AndroidUtilities.dp(28.0f);
            float baseIconPx = AndroidUtilities.dp(26.0f);
            float maxReach = AndroidUtilities.dp(215.0f);

            // Ring closing motion as avatar collapses into the top island (closing(fraction, t))
            float closeAmt = smoothstep(0.0f, 0.95f, suctionFraction);
            int patCol = palette.patternColor != 0 ? palette.patternColor : 0x44FFFFFF;
            PorterDuffColorFilter tintFilter = new PorterDuffColorFilter(
                0xFF000000 | (patCol & 0x00FFFFFF),
                PorterDuff.Mode.SRC_IN
            );
            if (patternEmojiDrawable != null) {
                patternEmojiDrawable.setColorFilter(tintFilter);
            } else {
                fallbackPatternPaint.setColor(0xFF000000 | (patCol & 0x00FFFFFF));
            }

            int idx = 0;
            for (int ring = 0; ring < PATTERN_RINGS; ring++) {
                float ringClose = clamp01(closeAmt * (1.0f + 0.14f * (PATTERN_RINGS - 1 - ring)));
                float ringRadius = (baseAvatarR + firstRingGap + ring * ringDistance) * (1.0f - 0.62f * ringClose);
                float angleOffset = (ring % 2 == 1) ? (float) (Math.PI / ICONS_PER_RING) : 0.0f;

                for (int slot = 0; slot < ICONS_PER_RING; slot++, idx++) {
                    double angle = -Math.PI * 0.5 + slot * (2.0 * Math.PI / ICONS_PER_RING) + angleOffset;
                    float cx = avatarCenterX + (float) Math.cos(angle) * ringRadius;
                    float cy = avatarCenterY + (float) Math.sin(angle) * ringRadius;
                    if (cy < -baseIconPx || cy > maxBottomY || cx < -baseIconPx || cx > w + baseIconPx) {
                        continue;
                    }

                    float radialT = clamp01((ringRadius - baseAvatarR) / maxReach);
                    float radialAlpha = (1.0f - radialT * 0.78f) * (1.0f - ringClose * 0.88f) * visFade;
                    if (radialAlpha <= 0.02f) {
                        continue;
                    }

                    float scale = DETERMINISTIC_SCALES[idx] * (1.0f - 0.35f * ringClose);
                    int half = Math.max(3, Math.round(baseIconPx * scale * 0.5f));
                    int alphaInt = Math.min(255, Math.max(0, Math.round(120.0f * radialAlpha)));

                    if (patternEmojiDrawable != null) {
                        patternEmojiDrawable.setAlpha(alphaInt);
                        patternEmojiDrawable.setBounds(
                            Math.round(cx) - half,
                            Math.round(cy) - half,
                            Math.round(cx) + half,
                            Math.round(cy) + half
                        );
                        patternEmojiDrawable.draw(canvas);
                    } else {
                        // Subtle 4-point star sparkle when collectible backdrop has no custom emoji document
                        fallbackPatternPaint.setAlpha(Math.round(alphaInt * 0.55f));
                        drawFourPointStar(canvas, cx, cy, half * 0.52f, fallbackPatternPaint);
                    }
                }
            }
        }

        private static void drawFourPointStar(Canvas canvas, float cx, float cy, float r, Paint p) {
            canvas.drawCircle(cx, cy, r * 0.42f, p);
            float prevW = p.getStrokeWidth();
            p.setStrokeWidth(Math.max(1.5f, r * 0.24f));
            canvas.drawLine(cx - r, cy, cx + r, cy, p);
            canvas.drawLine(cx, cy - r, cx, cy + r, p);
            p.setStrokeWidth(prevW);
        }
    }

    // =========================================================================================
    // 3. DYNAMIC ISLAND / CUTOUT METABALL SUCTION (ProfileCollapse.swift + ProfileSuctionShape)
    // =========================================================================================

    public static void suctionMetrics(
        float suctionProgress,
        float restCenterX,
        float restCenterY,
        float restRadius,
        float islandCenterX,
        float islandBottomY,
        float[] out4
    ) {
        float t = clamp01(suctionProgress);
        float yEase = t * t * (3.0f - 2.0f * t);
        float targetY = islandBottomY - restRadius * 0.14f;
        float cx = lerp(restCenterX, islandCenterX, yEase * yEase);
        float cy = lerp(restCenterY, targetY, yEase);
        float scale = lerp(1.0f, 0.22f, (float) Math.pow(t, 0.85));
        float blur = smoothstep(0.18f, 0.92f, t) * 12.0f;
        out4[0] = cx;
        out4[1] = cy;
        out4[2] = scale;
        out4[3] = blur;
    }

    /**
     * Port of ProfileSuctionShape.swift (ProfileSuctionNeck.table):
     * draws a tangent-continuous liquid neck connecting the top Dynamic Island / cutout
     * to the shrinking circular avatar, with zero pinch or sharp corners.
     */
    public static void drawSuctionNeck(
        Canvas canvas,
        Path reusablePath,
        Paint paint,
        float islandCenterX,
        float islandBottomY,
        float islandHalfWidth,
        float avatarCenterX,
        float avatarCenterY,
        float avatarRadius,
        float suctionProgress,
        int neckColor
    ) {
        float s = clamp01(suctionProgress);
        if (s <= 0.08f || s >= 0.985f || avatarRadius <= 1.0f) {
            return;
        }
        float topY = Math.max(0.0f, islandBottomY - AndroidUtilities.dp(4.0f));
        float attachAngle = lerp(0.62f, 0.96f, smoothstep(0.10f, 0.85f, s));
        float footDx = avatarRadius * (float) Math.sin(attachAngle);
        float footY = avatarCenterY - avatarRadius * (float) Math.cos(attachAngle);
        if (footY <= topY - avatarRadius * 0.5f) {
            return;
        }

        float envelope = smoothstep(0.08f, 0.30f, s) * (1.0f - smoothstep(0.86f, 0.985f, s));
        if (envelope <= 0.01f) {
            return;
        }

        float topHalfSpan = Math.min(islandHalfWidth * 0.92f, lerp(avatarRadius * 0.42f, islandHalfWidth * 0.78f, s));
        float waistFrac = lerp(0.46f, 0.38f, s);
        float waistHalf = Math.min(topHalfSpan, footDx) * lerp(0.42f, 0.76f, smoothstep(0.12f, 0.72f, s));
        float waistY = lerp(topY, footY, waistFrac);
        float midX = lerp(islandCenterX, avatarCenterX, waistFrac);

        // Tangent handle along circle perimeter at attachAngle so the neck meets the circle C1-smoothly
        float tanX = (float) Math.cos(attachAngle);
        float tanY = (float) Math.sin(attachAngle);
        float handleLen = Math.max(AndroidUtilities.dp(4.0f), Math.abs(footY - waistY) * 0.44f);

        reusablePath.reset();
        reusablePath.moveTo(islandCenterX - topHalfSpan, 0.0f);
        reusablePath.lineTo(islandCenterX - topHalfSpan, topY);
        reusablePath.cubicTo(
            islandCenterX - topHalfSpan * 0.85f, lerp(topY, waistY, 0.55f),
            midX - waistHalf, lerp(topY, waistY, 0.82f),
            midX - waistHalf, waistY
        );
        reusablePath.cubicTo(
            midX - waistHalf, lerp(waistY, footY, 0.45f),
            (avatarCenterX - footDx) + tanX * handleLen * 0.35f, footY - tanY * handleLen,
            avatarCenterX - footDx, footY
        );
        reusablePath.lineTo(avatarCenterX + footDx, footY);
        reusablePath.cubicTo(
            (avatarCenterX + footDx) - tanX * handleLen * 0.35f, footY - tanY * handleLen,
            midX + waistHalf, lerp(waistY, footY, 0.45f),
            midX + waistHalf, waistY
        );
        reusablePath.cubicTo(
            midX + waistHalf, lerp(topY, waistY, 0.82f),
            islandCenterX + topHalfSpan * 0.85f, lerp(topY, waistY, 0.55f),
            islandCenterX + topHalfSpan, topY
        );
        reusablePath.lineTo(islandCenterX + topHalfSpan, 0.0f);
        reusablePath.close();

        int prevColor = paint.getColor();
        Paint.Style prevStyle = paint.getStyle();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(ColorUtils.setAlphaComponent(neckColor, Math.round(255.0f * envelope)));
        canvas.drawPath(reusablePath, paint);
        paint.setColor(prevColor);
        paint.setStyle(prevStyle);
    }

    // =========================================================================================
    // 4. NIGHT CLUB LIGHT SHADER + API < 33 FALLBACK (ProfileClubLight.metal)
    // =========================================================================================

    public static void drawProfileClubLight(
        Canvas canvas,
        int width,
        int height,
        float avatarX,
        float avatarY,
        float clubAmount,
        float bass,
        float beat,
        GiftOrbitsController orbits
    ) {
        if (clubAmount <= 0.004f || width <= 0 || height <= 0) {
            return;
        }
        int poolCount = orbits != null ? Math.min(6, orbits.getActiveSatelliteCount()) : 0;

        if (Build.VERSION.SDK_INT >= 33 && !sClubShaderFailed) {
            try {
                if (sClubShader == null) {
                    String agsl = AndroidUtilities.readRes(R.raw.ios_profile_club);
                    sClubShader = new RuntimeShader(agsl);
                }
                float[] pos = new float[12];
                float[] rad = new float[6];
                float[] col = new float[18];
                if (orbits != null) {
                    orbits.exportClubPools(pos, rad, col, 6);
                }
                sClubShader.setFloatUniform("uSize", (float) width, (float) height);
                sClubShader.setFloatUniform("uAvatar", avatarX, avatarY);
                sClubShader.setFloatUniform("uClub", clubAmount);
                sClubShader.setFloatUniform("uBass", bass);
                sClubShader.setFloatUniform("uBeat", beat);
                sClubShader.setIntUniform("uCount", poolCount);
                sClubShader.setFloatUniform("uPoolPos", pos);
                sClubShader.setFloatUniform("uPoolRadius", rad);
                sClubShader.setFloatUniform("uPoolColor", col);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setShader(sClubShader);
                canvas.drawRect(0.0f, 0.0f, width, height, p);
                return;
            } catch (Throwable ignore) {
                sClubShaderFailed = true;
            }
        }

        // Smooth Canvas fallback for API < 33
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float dim = clubAmount * (0.50f - 0.14f * bass);
        p.setColor(Color.argb(Math.round(clamp01(dim) * 255.0f), 0, 0, 0));
        canvas.drawRect(0.0f, 0.0f, width, height, p);

        if (orbits != null && poolCount > 0) {
            float[] pos = new float[12];
            float[] rad = new float[6];
            float[] col = new float[18];
            orbits.exportClubPools(pos, rad, col, 6);
            for (int i = 0; i < poolCount; i++) {
                float r = rad[i];
                if (r <= 1.0f) {
                    continue;
                }
                float px = pos[i * 2];
                float py = pos[i * 2 + 1];
                int tint = Color.rgb(
                    Math.round(clamp01(col[i * 3]) * 255.0f),
                    Math.round(clamp01(col[i * 3 + 1]) * 255.0f),
                    Math.round(clamp01(col[i * 3 + 2]) * 255.0f)
                );
                int centerA = Math.round(clamp01(clubAmount * (0.28f + 0.18f * beat)) * 255.0f);
                p.setShader(new RadialGradient(
                    px, py, r,
                    new int[]{ColorUtils.setAlphaComponent(tint, centerA), ColorUtils.setAlphaComponent(tint, 0)},
                    null,
                    Shader.TileMode.CLAMP
                ));
                canvas.drawCircle(px, py, r, p);
            }
        }

        if (beat > 0.02f) {
            float flashR = AndroidUtilities.dp(170.0f);
            int flashA = Math.round(clamp01(clubAmount * beat * 0.20f) * 255.0f);
            p.setShader(new RadialGradient(
                avatarX, avatarY, flashR,
                new int[]{Color.argb(flashA, 255, 255, 255), 0x00FFFFFF},
                null,
                Shader.TileMode.CLAMP
            ));
            canvas.drawCircle(avatarX, avatarY, flashR, p);
        }
    }

    // =========================================================================================
    // 5. 3D LIQUID GLASS COLLECTIBLE GIFT ORBITS (ProfileGiftOrbits + ProfileGiftDrop.metal)
    // =========================================================================================

    public static final class GiftOrbitsController {

        public interface OnGiftTapListener {
            void onGiftTapped(TL_stars.SavedStarGift gift);
        }

        private static final int MAX_ORBIT_GIFTS = 12;
        private static final float[] RING_RADIUS_DP = new float[]{102.0f, 144.0f, 182.0f};
        private static final float[] RING_TILT_DEG = new float[]{30.0f, 26.0f, 22.0f};
        private static final float[] RING_ROLL_DEG = new float[]{14.0f, -10.0f, 6.0f};
        private static final float[] RING_SPEED_RAD = new float[]{0.34f, -0.25f, 0.19f};
        private static final int SPARKLES_PER_DROP = 8;

        private static final class Satellite {
            TL_stars.SavedStarGift savedGift;
            ImageReceiver modelReceiver;
            ImageReceiver patternReceiver;
            int ringIndex;
            float baseAngle;
            float phaseSeed;
            int tintColor;
            int edgeColor;

            // Projected 3D state
            float screenX;
            float screenY;
            float depthZ; // [-1..1], < 0 behind avatar, >= 0 in front of avatar
            float drawRadiusPx;
            float alpha;

            // Interactive & spring state
            float introScale;
            float introVel;
            float popScale = 1.0f;
            float popVel;
            float holdGrow;
            float dragOffsetX;
            float dragOffsetY;
            float dragVelX;
            float dragVelY;
            float pullVecX;
            float pullVecY;
            float squashAmt;
            float squashDirX = 1.0f;
            float squashDirY = 0.0f;
            float stirEnergy;

            // Snow-globe sparkles (3D spherical coords inside the drop)
            final float[] spTheta = new float[SPARKLES_PER_DROP];
            final float[] spPhi = new float[SPARKLES_PER_DROP];
            final float[] spRad = new float[SPARKLES_PER_DROP];
            final float[] spVelTheta = new float[SPARKLES_PER_DROP];
            final float[] spScale = new float[SPARKLES_PER_DROP];
        }

        private final View hostView;
        private final int currentAccount;
        private final ArrayList<Satellite> satellites = new ArrayList<>();
        private final ArrayList<Satellite> sortedScratch = new ArrayList<>();
        private final Comparator<Satellite> depthComparator = (a, b) -> Float.compare(a.depthZ, b.depthZ);

        private OnGiftTapListener tapListener;
        private IosgramProfileV2MusicEngine musicEngine;
        private boolean attached;
        private long lastStepMs;
        private long introStartMs;

        // Global orbital spin & header state
        private float globalSpinAngle;
        private float globalSpinVelocity;
        private float lastHapticSpinBucket;
        private float scrollPixels;
        private float expandFraction;
        private float suctionFraction;

        // Touch tracking (tap / hold+drag tether / horizontal ring spin)
        private final int touchSlop;
        private int activePointerId = MotionEvent.INVALID_POINTER_ID;
        private Satellite touchedSatellite;
        private boolean draggingSatellite;
        private boolean spinningRings;
        private float downX;
        private float downY;
        private float lastMoveX;
        private long lastMoveMs;
        private float lastCenterX;
        private float lastCenterY;

        // Reusable rendering paints (zero per-frame allocations)
        private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fallbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimLightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sparkleFallbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arcRect = new RectF();
        private final Path wobblePath = new Path();

        public GiftOrbitsController(View hostView, int currentAccount) {
            this.hostView = hostView;
            this.currentAccount = currentAccount;
            this.touchSlop = ViewConfiguration.get(hostView.getContext()).getScaledTouchSlop();
            this.rimLightPaint.setStyle(Paint.Style.STROKE);
        }

        public void setOnGiftTapListener(OnGiftTapListener listener) {
            this.tapListener = listener;
        }

        public void setMusicEngine(IosgramProfileV2MusicEngine engine) {
            this.musicEngine = engine;
        }

        public void setHeaderTransitionState(float scrollPixels, float expandFraction, float suctionFraction) {
            this.scrollPixels = Math.max(0.0f, scrollPixels);
            this.expandFraction = clamp01(expandFraction);
            this.suctionFraction = clamp01(suctionFraction);
        }

        public int getActiveSatelliteCount() {
            return satellites.size();
        }

        public boolean hasActiveOrbits() {
            return !satellites.isEmpty();
        }

        public void onAttached() {
            if (!attached) {
                attached = true;
                for (int i = 0; i < satellites.size(); i++) {
                    Satellite s = satellites.get(i);
                    s.modelReceiver.onAttachedToWindow();
                    if (s.patternReceiver != null) {
                        s.patternReceiver.onAttachedToWindow();
                    }
                }
            }
        }

        public void onDetached() {
            if (attached) {
                attached = false;
                for (int i = 0; i < satellites.size(); i++) {
                    Satellite s = satellites.get(i);
                    s.modelReceiver.onDetachedFromWindow();
                    if (s.patternReceiver != null) {
                        s.patternReceiver.onDetachedFromWindow();
                    }
                }
            }
        }

        public void bindGifts(StarsController.GiftsList giftsList) {
            ArrayList<TL_stars.SavedStarGift> picked = new ArrayList<>();
            int maxLimit = MessagesController.getInstance(currentAccount).config.stargiftsPinnedToTopLimit.get();
            if (maxLimit <= 0) {
                maxLimit = 6;
            }
            maxLimit = Math.min(MAX_ORBIT_GIFTS, Math.max(6, maxLimit));

            if (giftsList != null && giftsList.gifts != null) {
                // First pass: pinned unique collectible gifts (matching ProfileGiftOrbits.swift)
                for (int i = 0; i < giftsList.gifts.size() && picked.size() < maxLimit; i++) {
                    TL_stars.SavedStarGift g = giftsList.gifts.get(i);
                    if (g != null && g.pinned_to_top && g.gift instanceof TL_stars.TL_starGiftUnique) {
                        picked.add(g);
                    }
                }
                // Second pass: worn / top unique gifts if none explicitly pinned yet
                if (picked.isEmpty()) {
                    for (int i = 0; i < giftsList.gifts.size() && picked.size() < Math.min(6, maxLimit); i++) {
                        TL_stars.SavedStarGift g = giftsList.gifts.get(i);
                        if (g != null && g.gift instanceof TL_stars.TL_starGiftUnique) {
                            picked.add(g);
                        }
                    }
                }
            }

            if (sameGiftSelection(picked)) {
                return;
            }

            clearSatellites();
            if (picked.isEmpty()) {
                hostView.invalidate();
                return;
            }

            introStartMs = SystemClock.uptimeMillis();
            lastStepMs = 0L;

            // Distribute across the 3 tilted 3D rings (2-2-2 for 6, balanced up to 12)
            int total = picked.size();
            int[] ringCounts = new int[3];
            for (int i = 0; i < total; i++) {
                ringCounts[ringForIndex(i, total)]++;
            }
            int[] ringSeen = new int[3];

            for (int i = 0; i < total; i++) {
                TL_stars.SavedStarGift saved = picked.get(i);
                int ring = ringForIndex(i, total);
                int slotInRing = ringSeen[ring]++;
                int slotsInThisRing = Math.max(1, ringCounts[ring]);

                Satellite sat = new Satellite();
                sat.savedGift = saved;
                sat.ringIndex = ring;
                sat.phaseSeed = i * 1.73f + 0.61f;
                sat.baseAngle = (float) ((2.0 * Math.PI * slotInRing) / slotsInThisRing) + ring * 0.85f;
                sat.introScale = 0.0f;

                initSnowGlobeSparkles(sat, i);

                TLRPC.Document modelDoc = saved.gift != null ? saved.gift.sticker : null;
                TLRPC.Document patternDoc = null;
                int centerCol = 0xFF5E9BFF;
                int edgeCol = 0xFF3468D6;

                if (saved.gift instanceof TL_stars.TL_starGiftUnique) {
                    TL_stars.TL_starGiftUnique unique = (TL_stars.TL_starGiftUnique) saved.gift;
                    if (unique.attributes != null) {
                        for (int a = 0; a < unique.attributes.size(); a++) {
                            TL_stars.StarGiftAttribute attr = unique.attributes.get(a);
                            if (attr instanceof TL_stars.starGiftAttributeModel) {
                                TLRPC.Document d = ((TL_stars.starGiftAttributeModel) attr).document;
                                if (d != null) {
                                    modelDoc = d;
                                }
                            } else if (attr instanceof TL_stars.starGiftAttributeBackdrop) {
                                TL_stars.starGiftAttributeBackdrop bd = (TL_stars.starGiftAttributeBackdrop) attr;
                                centerCol = 0xFF000000 | bd.center_color;
                                edgeCol = 0xFF000000 | bd.edge_color;
                            } else if (attr instanceof TL_stars.starGiftAttributePattern) {
                                patternDoc = ((TL_stars.starGiftAttributePattern) attr).document;
                            }
                        }
                    }
                }
                sat.tintColor = centerCol;
                sat.edgeColor = edgeCol;

                sat.modelReceiver = new ImageReceiver(hostView);
                sat.modelReceiver.setAllowStartLottieAnimation(true);
                sat.modelReceiver.setAutoRepeat(1);
                if (modelDoc != null) {
                    SvgHelper.SvgDrawable svgThumb = DocumentObject.getSvgThumb(modelDoc, Theme.key_windowBackgroundGray, 0.25f);
                    TLRPC.PhotoSize thumb = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(modelDoc.thumbs, 90);
                    sat.modelReceiver.setImage(
                        ImageLocation.getForDocument(modelDoc), "72_72",
                        ImageLocation.getForDocument(thumb, modelDoc), "72_72",
                        svgThumb, 0L, null, saved, 0
                    );
                }
                if (patternDoc != null) {
                    sat.patternReceiver = new ImageReceiver(hostView);
                    TLRPC.PhotoSize pThumb = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(patternDoc.thumbs, 64);
                    sat.patternReceiver.setImage(
                        ImageLocation.getForDocument(patternDoc), "28_28_pcache",
                        ImageLocation.getForDocument(pThumb, patternDoc), "28_28",
                        null, 0L, null, saved, 0
                    );
                }

                if (attached) {
                    sat.modelReceiver.onAttachedToWindow();
                    if (sat.patternReceiver != null) {
                        sat.patternReceiver.onAttachedToWindow();
                    }
                }
                satellites.add(sat);
            }
            hostView.invalidate();
        }

        private static int ringForIndex(int i, int total) {
            if (total <= 2) {
                return 0;
            }
            if (total <= 4) {
                return i < 2 ? 0 : 1;
            }
            return i % 3;
        }

        private static void initSnowGlobeSparkles(Satellite sat, int seedBase) {
            long s = 0x9E3779B97F4A7C15L * (seedBase + 5L);
            for (int k = 0; k < SPARKLES_PER_DROP; k++) {
                s ^= (s << 13);
                s ^= (s >>> 7);
                s ^= (s << 17);
                float u1 = ((s >>> 16) & 0xFFFFL) / 65535.0f;
                float u2 = ((s >>> 32) & 0xFFFFL) / 65535.0f;
                float u3 = ((s >>> 48) & 0xFFFFL) / 65535.0f;
                sat.spTheta[k] = (float) (u1 * Math.PI * 2.0);
                sat.spPhi[k] = (u2 - 0.5f) * 2.1f;
                sat.spRad[k] = 0.42f + 0.40f * u3;
                sat.spVelTheta[k] = (k % 2 == 0 ? 1.0f : -1.0f) * (0.45f + 0.35f * u1);
                sat.spScale[k] = 0.72f + 0.42f * u2;
            }
        }

        private boolean sameGiftSelection(List<TL_stars.SavedStarGift> next) {
            if (next.size() != satellites.size()) {
                return false;
            }
            for (int i = 0; i < next.size(); i++) {
                TL_stars.SavedStarGift a = next.get(i);
                TL_stars.SavedStarGift b = satellites.get(i).savedGift;
                long idA = (a != null && a.gift != null) ? a.gift.id : -1L;
                long idB = (b != null && b.gift != null) ? b.gift.id : -2L;
                if (idA != idB) {
                    return false;
                }
            }
            return true;
        }

        private void clearSatellites() {
            for (int i = 0; i < satellites.size(); i++) {
                Satellite s = satellites.get(i);
                if (attached) {
                    s.modelReceiver.onDetachedFromWindow();
                    if (s.patternReceiver != null) {
                        s.patternReceiver.onDetachedFromWindow();
                    }
                }
            }
            satellites.clear();
            sortedScratch.clear();
        }

        public void exportClubPools(float[] outPos, float[] outRadius, float[] outColor, int maxPools) {
            int n = Math.min(maxPools, satellites.size());
            for (int i = 0; i < n; i++) {
                Satellite s = satellites.get(i);
                outPos[i * 2] = s.screenX;
                outPos[i * 2 + 1] = s.screenY + AndroidUtilities.dp(10.0f);
                outRadius[i] = s.drawRadiusPx * 2.65f * s.alpha;
                outColor[i * 3] = Color.red(s.tintColor) / 255.0f;
                outColor[i * 3 + 1] = Color.green(s.tintColor) / 255.0f;
                outColor[i * 3 + 2] = Color.blue(s.tintColor) / 255.0f;
            }
        }

        /**
         * Steps 3D orbital mechanics, scroll spiral suction, photo expand scatter,
         * finger drag tether, ring spin momentum, and music beat shockwaves.
         */
        public void stepAndDrawPass(
            Canvas canvas,
            float avatarCenterX,
            float avatarCenterY,
            float avatarRadiusPx,
            float masterAlpha,
            boolean frontPass
        ) {
            if (satellites.isEmpty() || masterAlpha <= 0.004f) {
                return;
            }
            if (!frontPass) {
                stepSimulation(avatarCenterX, avatarCenterY, avatarRadiusPx, masterAlpha);
            }

            sortedScratch.clear();
            for (int i = 0; i < satellites.size(); i++) {
                Satellite s = satellites.get(i);
                if (s.alpha <= 0.005f || s.drawRadiusPx <= 1.0f) {
                    continue;
                }
                boolean isFront = (s == touchedSatellite && draggingSatellite) || s.depthZ >= 0.0f;
                if (isFront == frontPass) {
                    sortedScratch.add(s);
                }
            }
            if (sortedScratch.isEmpty()) {
                return;
            }
            Collections.sort(sortedScratch, depthComparator);

            float nowSec = (SystemClock.uptimeMillis() & 0x3FFFFFFFL) * 0.001f;
            float night = musicEngine != null ? musicEngine.getNight() : 0.0f;
            for (int i = 0; i < sortedScratch.size(); i++) {
                drawLiquidGlassDrop(canvas, sortedScratch.get(i), nowSec, night);
            }

            // Keep animating smoothly while visible & not sucked/scattered away
            if (frontPass && masterAlpha > 0.01f && expandFraction < 0.96f && suctionFraction < 0.95f) {
                hostView.postInvalidateOnAnimation();
            }
        }

        private void stepSimulation(float cx, float cy, float avatarRadiusPx, float masterAlpha) {
            this.lastCenterX = cx;
            this.lastCenterY = cy;

            long nowMs = SystemClock.uptimeMillis();
            float dt = lastStepMs == 0L ? (1.0f / 60.0f) : ((nowMs - lastStepMs) * 0.001f);
            lastStepMs = nowMs;
            dt = Math.max(1.0f / 240.0f, Math.min(0.05f, dt));
            float nowSec = (nowMs & 0x3FFFFFFFL) * 0.001f;

            // Cruise boost during music Groove + user swipe spin inertia
            float groove = musicEngine != null ? musicEngine.getGroove() : 0.0f;
            float speedMul = 1.0f + 0.52f * groove;
            if (!spinningRings && Math.abs(globalSpinVelocity) > 0.001f) {
                globalSpinAngle += globalSpinVelocity * dt;
                globalSpinVelocity *= (float) Math.exp(-dt * 2.65f);
                if (Math.abs(globalSpinVelocity) > 2.2f) {
                    float bucket = (float) Math.floor(globalSpinAngle / 0.65f);
                    if (bucket != lastHapticSpinBucket) {
                        lastHapticSpinBucket = bucket;
                        hostView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    }
                }
            }

            // Scroll spiral suction (ProfileGiftDropPlacement.swift: vanish = 0.72 * 135pt, turn = 1.3 * e)
            float vanishPx = AndroidUtilities.dp(97.2f);
            float sucked = clamp01(scrollPixels / Math.max(1.0f, vanishPx));
            float suckedEase = sucked * sucked;
            float spiralTurn = 1.30f * suckedEase;

            // Photo expand radial scatter (ProfileGiftDropPlacement.swift: profileGiftScatterReach = 300pt)
            float scatter = IosgramProfileV2PhotoView.photoGrowth(expandFraction);
            float scatterReachPx = AndroidUtilities.dp(300.0f);

            // Crowd scale when > 6 pinned gifts
            int count = satellites.size();
            float crowdScale = count <= 6 ? 1.0f : Math.max(0.76f, 1.0f - (count - 6) * 0.04f);
            float baseDropRadiusPx = AndroidUtilities.dp(24.0f) * crowdScale;

            float elapsedIntroSec = (nowMs - introStartMs) * 0.001f;

            for (int i = 0; i < count; i++) {
                Satellite s = satellites.get(i);

                // 1. Staggered intro spring (0 -> 1)
                float introTarget = elapsedIntroSec >= i * 0.055f ? 1.0f : 0.0f;
                float introForce = -260.0f * (s.introScale - introTarget) - 21.0f * s.introVel;
                s.introVel += introForce * dt;
                s.introScale += s.introVel * dt;

                // 2. Tap pop spring (-> 1)
                float popForce = -340.0f * (s.popScale - 1.0f) - 22.0f * s.popVel;
                s.popVel += popForce * dt;
                s.popScale += s.popVel * dt;

                // 3. Hold grow & spring-back drag offset
                boolean held = (s == touchedSatellite && draggingSatellite);
                float growTarget = held ? 1.0f : 0.0f;
                s.holdGrow += (growTarget - s.holdGrow) * Math.min(1.0f, dt * 14.0f);
                if (!held) {
                    float kx = -240.0f * s.dragOffsetX - 19.0f * s.dragVelX;
                    float ky = -240.0f * s.dragOffsetY - 19.0f * s.dragVelY;
                    s.dragVelX += kx * dt;
                    s.dragVelY += ky * dt;
                    s.dragOffsetX += s.dragVelX * dt;
                    s.dragOffsetY += s.dragVelY * dt;
                    s.pullVecX *= (float) Math.exp(-dt * 12.0f);
                    s.pullVecY *= (float) Math.exp(-dt * 12.0f);
                }
                s.squashAmt *= (float) Math.exp(-dt * 10.0f);

                // 4. 3D tilted orbital ring projection
                int ring = s.ringIndex;
                float orbitR = AndroidUtilities.dp(RING_RADIUS_DP[ring]);
                float theta = s.baseAngle + nowSec * RING_SPEED_RAD[ring] * speedMul + globalSpinAngle + spiralTurn;
                float tilt = (float) Math.toRadians(RING_TILT_DEG[ring]);
                float roll = (float) Math.toRadians(RING_ROLL_DEG[ring]);

                float xOrb = orbitR * (float) Math.cos(theta);
                float yFlat = orbitR * (float) Math.sin(theta);
                float yTilted = yFlat * (float) Math.sin(tilt);
                float zDepth = (float) (Math.sin(theta) * Math.cos(tilt)); // [-1..1]

                // Apply ring roll rotation around Z
                float cosR = (float) Math.cos(roll);
                float sinR = (float) Math.sin(roll);
                float rx = xOrb * cosR - yTilted * sinR;
                float ry = xOrb * sinR + yTilted * cosR;

                // Apply scroll suction inward toward avatar center & behind avatar
                float suctionPull = 1.0f - 0.88f * suckedEase;
                rx *= suctionPull;
                ry *= suctionPull;
                if (sucked > 0.15f) {
                    zDepth = lerp(zDepth, -0.85f, smoothstep(0.15f, 0.65f, sucked));
                }

                // Apply photo expand radial scatter outward off screen edges
                if (scatter > 0.001f) {
                    float dist = Math.max(1.0f, (float) Math.hypot(rx, ry));
                    rx += (rx / dist) * scatterReachPx * scatter;
                    ry += (ry / dist) * scatterReachPx * scatter;
                }

                // Music outward beat wave at distance from avatar
                float beatWave = 0.0f;
                if (musicEngine != null && groove > 0.01f) {
                    float distDp = (float) Math.hypot(rx, ry) / Math.max(1.0f, AndroidUtilities.density);
                    beatWave = Math.max(0.0f, musicEngine.ripple(distDp / 650.0f)) * groove;
                }

                // Perspective scale [0.80 .. 1.14] * intro * pop * hold * suction * beat
                float perspScale = 0.96f + 0.17f * zDepth;
                float suctionScale = lerp(1.0f, 0.28f, suckedEase);
                float scatterAlpha = 1.0f - smoothstep(0.55f, 0.98f, scatter);
                float suctionAlpha = 1.0f - smoothstep(0.55f, 0.98f, sucked);

                s.screenX = cx + rx + s.dragOffsetX;
                s.screenY = cy + ry + s.dragOffsetY;
                s.depthZ = zDepth;
                s.drawRadiusPx = baseDropRadiusPx
                    * perspScale
                    * Math.max(0.0f, s.introScale)
                    * s.popScale
                    * (1.0f + 0.22f * s.holdGrow + 0.11f * beatWave)
                    * suctionScale;
                s.alpha = clamp01(masterAlpha * scatterAlpha * suctionAlpha * clamp01(s.introScale * 1.25f));

                // Stir snow-globe sparkles on drag or music beat
                s.stirEnergy = Math.max(s.stirEnergy * (float) Math.exp(-dt * 3.5f),
                    held ? 1.0f : beatWave * 0.85f);
                for (int k = 0; k < SPARKLES_PER_DROP; k++) {
                    s.spTheta[k] += s.spVelTheta[k] * (1.0f + 3.4f * s.stirEnergy) * dt;
                }
            }

            // Soft neighbor collision squash when a dragged drop sweeps past another drop
            for (int i = 0; i < count; i++) {
                Satellite a = satellites.get(i);
                for (int j = i + 1; j < count; j++) {
                    Satellite b = satellites.get(j);
                    float dx = b.screenX - a.screenX;
                    float dy = b.screenY - a.screenY;
                    float dist = (float) Math.hypot(dx, dy);
                    float minDist = (a.drawRadiusPx + b.drawRadiusPx) * 1.05f;
                    if (dist > 1.0f && dist < minDist) {
                        float overlap = clamp01((minDist - dist) / minDist) * 0.26f;
                        float nx = dx / dist;
                        float ny = dy / dist;
                        if (overlap > a.squashAmt) {
                            a.squashAmt = overlap;
                            a.squashDirX = nx;
                            a.squashDirY = ny;
                        }
                        if (overlap > b.squashAmt) {
                            b.squashAmt = overlap;
                            b.squashDirX = -nx;
                            b.squashDirY = -ny;
                        }
                    }
                }
            }
        }

        private void drawLiquidGlassDrop(Canvas canvas, Satellite s, float nowSec, float night) {
            float r = s.drawRadiusPx;
            float cx = s.screenX;
            float cy = s.screenY;
            float alpha = s.alpha;
            float phase = nowSec * 1.65f + s.phaseSeed;
            float baseGlow = 0.28f + 0.42f * s.holdGrow;
            // ProfileMusicClub.swift profileClubNeonGlow: glow * (1 + 1.3 * night) + 0.25 * night
            float glow = baseGlow * (1.0f + 1.30f * night) + 0.25f * night;

            boolean shaderOk = false;
            if (Build.VERSION.SDK_INT >= 33 && !sGiftDropShaderFailed) {
                shaderOk = drawGlassPassAgsl(canvas, s, cx, cy, r, phase, glow, alpha, false);
            }
            if (!shaderOk) {
                drawGlassBackFallback(canvas, s, cx, cy, r, phase, glow, alpha);
            }

            // Back-hemisphere snow-globe sparkles (behind the 3D gift model)
            drawSnowGlobeSparkles(canvas, s, cx, cy, r, alpha, false);

            // Collectible 3D gift model sticker inside the liquid glass sphere
            float stickerSize = r * 1.32f;
            int save = canvas.save();
            float tiltDeg = clamp(-18.0f, 18.0f, s.pullVecX * 26.0f);
            if (Math.abs(tiltDeg) > 0.2f) {
                canvas.rotate(tiltDeg, cx, cy);
            }
            s.modelReceiver.setAlpha(alpha);
            s.modelReceiver.setImageCoords(
                cx - stickerSize * 0.5f,
                cy - stickerSize * 0.5f,
                stickerSize,
                stickerSize
            );
            s.modelReceiver.draw(canvas);
            canvas.restoreToCount(save);

            // Front-hemisphere snow-globe sparkles (in front of the 3D gift model)
            drawSnowGlobeSparkles(canvas, s, cx, cy, r, alpha, true);

            // Front specular glass dome (rim + inner groove + crescent glint + oval highlight + warm bounce)
            boolean frontShaderOk = false;
            if (Build.VERSION.SDK_INT >= 33 && !sGiftDropShaderFailed) {
                frontShaderOk = drawGlassPassAgsl(canvas, s, cx, cy, r, phase, glow, alpha, true);
            }
            if (!frontShaderOk) {
                drawGlassFrontFallback(canvas, s, cx, cy, r, phase, alpha);
            }
        }

        private boolean drawGlassPassAgsl(
            Canvas canvas,
            Satellite s,
            float cx,
            float cy,
            float radius,
            float phase,
            float glow,
            float alpha,
            boolean frontSpecularPass
        ) {
            if (Build.VERSION.SDK_INT < 33) {
                return false;
            }
            try {
                if (sGiftDropShader == null) {
                    String src = AndroidUtilities.readRes(R.raw.ios_profile_gift_drop);
                    sGiftDropShader = new RuntimeShader(src);
                }
                // Tile side = radius / 0.275 so halo & pull stretch never clip
                float tileSide = radius / 0.275f;
                float half = tileSide * 0.5f;
                sGiftDropShader.setFloatUniform("uSize", tileSide, tileSide);
                sGiftDropShader.setFloatUniform(
                    "uTint",
                    Color.red(s.tintColor) / 255.0f,
                    Color.green(s.tintColor) / 255.0f,
                    Color.blue(s.tintColor) / 255.0f
                );
                sGiftDropShader.setFloatUniform("uPhase", phase);
                sGiftDropShader.setFloatUniform("uGlow", glow);
                sGiftDropShader.setFloatUniform("uPull", s.pullVecX, s.pullVecY);
                sGiftDropShader.setFloatUniform("uSquash", s.squashDirX, s.squashDirY);
                sGiftDropShader.setFloatUniform("uSquashAmt", s.squashAmt);
                sGiftDropShader.setFloatUniform("uAlpha", alpha);
                sGiftDropShader.setFloatUniform("uPass", frontSpecularPass ? 1.0f : 0.0f);

                shaderPaint.setShader(sGiftDropShader);
                int save = canvas.save();
                canvas.translate(cx - half, cy - half);
                canvas.drawRect(0.0f, 0.0f, tileSide, tileSide, shaderPaint);
                canvas.restoreToCount(save);
                return true;
            } catch (Throwable ignore) {
                sGiftDropShaderFailed = true;
                return false;
            }
        }

        private void drawGlassBackFallback(
            Canvas canvas,
            Satellite s,
            float cx,
            float cy,
            float radius,
            float phase,
            float glow,
            float alpha
        ) {
            // Outer neon halo + tinted smoky glass body for API < 33
            int haloA = Math.round(clamp01((0.18f + 0.24f * glow) * alpha) * 255.0f);
            int coreA = Math.round(clamp01(0.32f * alpha) * 255.0f);
            int rimTintA = Math.round(clamp01(0.58f * alpha) * 255.0f);
            int brightTint = ColorUtils.blendARGB(s.tintColor, Color.WHITE, 0.22f);

            fallbackPaint.setStyle(Paint.Style.FILL);
            fallbackPaint.setShader(new RadialGradient(
                cx, cy, radius * 1.55f,
                new int[]{
                    ColorUtils.setAlphaComponent(brightTint, coreA),
                    ColorUtils.setAlphaComponent(s.tintColor, rimTintA),
                    ColorUtils.setAlphaComponent(brightTint, haloA),
                    ColorUtils.setAlphaComponent(s.tintColor, 0)
                },
                new float[]{0.0f, 0.62f, 0.76f, 1.0f},
                Shader.TileMode.CLAMP
            ));
            canvas.drawCircle(cx, cy, radius * 1.55f, fallbackPaint);
            fallbackPaint.setShader(null);
        }

        private void drawGlassFrontFallback(
            Canvas canvas,
            Satellite s,
            float cx,
            float cy,
            float radius,
            float phase,
            float alpha
        ) {
            buildWobbleDropPath(wobblePath, cx, cy, radius, phase);

            // Specular rim stroke lit from top-left
            int topRim = ColorUtils.setAlphaComponent(Color.WHITE, Math.round(215.0f * alpha));
            int botRim = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(s.tintColor, Color.WHITE, 0.45f), Math.round(125.0f * alpha));
            fallbackPaint.setStyle(Paint.Style.STROKE);
            fallbackPaint.setStrokeWidth(Math.max(1.4f, radius * 0.065f));
            fallbackPaint.setShader(new LinearGradient(
                cx - radius, cy - radius, cx + radius, cy + radius,
                topRim, botRim, Shader.TileMode.CLAMP
            ));
            canvas.drawPath(wobblePath, fallbackPaint);

            // Rotated oval specular highlight in upper-left quadrant
            fallbackPaint.setStyle(Paint.Style.FILL);
            fallbackPaint.setShader(null);
            fallbackPaint.setColor(ColorUtils.setAlphaComponent(Color.WHITE, Math.round(135.0f * alpha)));
            int save = canvas.save();
            canvas.translate(cx - radius * 0.34f, cy - radius * 0.36f);
            canvas.rotate(-36.0f);
            arcRect.set(-radius * 0.28f, -radius * 0.13f, radius * 0.28f, radius * 0.13f);
            canvas.drawOval(arcRect, fallbackPaint);
            canvas.restoreToCount(save);
        }

        private static void buildWobbleDropPath(Path out, float cx, float cy, float radius, float phase) {
            out.reset();
            final int segs = 28;
            for (int i = 0; i <= segs; i++) {
                float a = (float) ((i % segs) * (Math.PI * 2.0 / segs));
                float w = 1.0f
                    + 0.042f * (float) Math.sin(a * 2.0f + phase * 0.9f)
                    + 0.026f * (float) Math.sin(a * 3.0f - phase * 1.3f + 1.0f);
                float px = cx + (float) Math.cos(a) * radius * w;
                float py = cy + (float) Math.sin(a) * radius * w;
                if (i == 0) {
                    out.moveTo(px, py);
                } else {
                    out.lineTo(px, py);
                }
            }
            out.close();
        }

        private void drawSnowGlobeSparkles(
            Canvas canvas,
            Satellite s,
            float cx,
            float cy,
            float radius,
            float alpha,
            boolean frontHemisphere
        ) {
            PorterDuffColorFilter tint = new PorterDuffColorFilter(
                ColorUtils.blendARGB(s.tintColor, Color.WHITE, 0.65f),
                PorterDuff.Mode.SRC_IN
            );
            for (int k = 0; k < SPARKLES_PER_DROP; k++) {
                float theta = s.spTheta[k];
                float phi = s.spPhi[k];
                float cosPhi = (float) Math.cos(phi);
                float sz = (float) Math.sin(theta) * cosPhi;
                if ((sz >= 0.0f) != frontHemisphere) {
                    continue;
                }
                float sx = (float) Math.cos(theta) * cosPhi * s.spRad[k];
                float sy = (float) Math.sin(phi) * s.spRad[k];
                float px = cx + sx * radius * 0.86f;
                float py = cy + sy * radius * 0.86f;
                float spAlpha = alpha * (frontHemisphere ? 0.62f : 0.36f) * (0.75f + 0.25f * s.stirEnergy);
                float spSize = Math.max(AndroidUtilities.dp(4.0f), radius * 0.26f * s.spScale[k]);

                if (s.patternReceiver != null && s.patternReceiver.hasBitmapImage()) {
                    s.patternReceiver.setColorFilter(tint);
                    s.patternReceiver.setAlpha(spAlpha);
                    s.patternReceiver.setImageCoords(px - spSize * 0.5f, py - spSize * 0.5f, spSize, spSize);
                    s.patternReceiver.draw(canvas);
                } else {
                    sparkleFallbackPaint.setColor(ColorUtils.setAlphaComponent(
                        ColorUtils.blendARGB(s.tintColor, Color.WHITE, 0.72f),
                        Math.round(255.0f * spAlpha)
                    ));
                    canvas.drawCircle(px, py, spSize * 0.26f, sparkleFallbackPaint);
                }
            }
        }

        /**
         * Port of ProfileGiftDrop.metal profileGiftLightFragment (avatar rim arcs):
         * nearby orbiting gift drops cast colored specular rim light onto the 120dp avatar edge.
         */
        public void drawAvatarRimLight(Canvas canvas, float avatarX, float avatarY, float avatarRadius, float masterAlpha) {
            if (satellites.isEmpty() || masterAlpha <= 0.02f || avatarRadius <= 4.0f) {
                return;
            }
            float strokeW = Math.max(AndroidUtilities.dp(2.0f), avatarRadius * 0.042f);
            rimLightPaint.setStrokeWidth(strokeW);
            rimLightPaint.setStrokeCap(Paint.Cap.ROUND);
            arcRect.set(
                avatarX - avatarRadius + strokeW * 0.5f,
                avatarY - avatarRadius + strokeW * 0.5f,
                avatarX + avatarRadius - strokeW * 0.5f,
                avatarY + avatarRadius - strokeW * 0.5f
            );

            float reach = AndroidUtilities.dp(175.0f);
            for (int i = 0; i < satellites.size(); i++) {
                Satellite s = satellites.get(i);
                if (s.alpha <= 0.04f) {
                    continue;
                }
                float dx = s.screenX - avatarX;
                float dy = s.screenY - avatarY;
                float dist = (float) Math.hypot(dx, dy);
                float proximity = clamp01(1.0f - (dist - avatarRadius) / reach);
                if (proximity <= 0.04f) {
                    continue;
                }
                float deg = (float) Math.toDegrees(Math.atan2(dy, dx));
                float sweep = 34.0f + 22.0f * proximity;
                int lightCol = ColorUtils.blendARGB(s.tintColor, Color.WHITE, 0.42f);
                int a = Math.round(clamp01(proximity * proximity * 0.62f * s.alpha * masterAlpha) * 255.0f);
                rimLightPaint.setColor(ColorUtils.setAlphaComponent(lightCol, a));
                canvas.drawArc(arcRect, deg - sweep * 0.5f, sweep, false, rimLightPaint);
            }
        }

        /**
         * Samples nearest orbiting gift drop glint color for the 54dp Liquid Glass action buttons.
         */
        public int sampleButtonGlintColor(float buttonScreenCenterX, float buttonScreenCenterY) {
            if (satellites.isEmpty()) {
                return 0;
            }
            float reach = AndroidUtilities.dp(145.0f);
            float bestWeight = 0.0f;
            int bestColor = 0;
            for (int i = 0; i < satellites.size(); i++) {
                Satellite s = satellites.get(i);
                if (s.alpha <= 0.05f) {
                    continue;
                }
                float dist = (float) Math.hypot(s.screenX - buttonScreenCenterX, s.screenY - buttonScreenCenterY);
                float w = clamp01(1.0f - dist / reach) * s.alpha;
                if (w > bestWeight) {
                    bestWeight = w;
                    bestColor = s.tintColor;
                }
            }
            if (bestWeight <= 0.04f) {
                return 0;
            }
            int tint = ColorUtils.blendARGB(bestColor, Color.WHITE, 0.35f);
            return ColorUtils.setAlphaComponent(tint, Math.round(bestWeight * 115.0f));
        }

        /**
         * Handles tap, hold+drag liquid tether, and horizontal swipe ring-spin in the header!
         */
        public boolean onTouchEvent(MotionEvent ev, float spinZoneTopY, float spinZoneBottomY) {
            if (satellites.isEmpty() || expandFraction > 0.35f || suctionFraction > 0.70f) {
                return false;
            }
            int action = ev.getActionMasked();
            float x = ev.getX();
            float y = ev.getY();

            if (action == MotionEvent.ACTION_DOWN) {
                Satellite hit = findHitSatellite(x, y);
                boolean inSpinBand = y >= spinZoneTopY && y <= spinZoneBottomY;
                if (hit == null && !inSpinBand) {
                    return false;
                }
                activePointerId = ev.getPointerId(0);
                touchedSatellite = hit;
                draggingSatellite = false;
                spinningRings = false;
                downX = lastMoveX = x;
                downY = y;
                lastMoveMs = SystemClock.uptimeMillis();
                if (hit != null) {
                    // Subtle immediate press response on the touched liquid drop
                    hit.popVel = -2.4f;
                    hostView.invalidate();
                    return true;
                }
                // For empty header space in spin band, do not steal vertical scroll yet — wait for horizontal move in parent
                return false;
            }

            if (activePointerId == MotionEvent.INVALID_POINTER_ID) {
                return false;
            }

            if (action == MotionEvent.ACTION_MOVE) {
                float dxTotal = x - downX;
                float dyTotal = y - downY;
                long now = SystemClock.uptimeMillis();
                float dtSec = Math.max(0.004f, (now - lastMoveMs) * 0.001f);
                float stepDx = x - lastMoveX;
                lastMoveX = x;
                lastMoveMs = now;

                if (touchedSatellite != null) {
                    if (!draggingSatellite && Math.hypot(dxTotal, dyTotal) > touchSlop * 0.75f) {
                        draggingSatellite = true;
                        hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        if (hostView.getParent() != null) {
                            hostView.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                    }
                    if (draggingSatellite) {
                        // ProfileOrbit.swift profileOrbitTether: asymptotic reach up to 95dp
                        float maxReach = AndroidUtilities.dp(95.0f);
                        float dist = (float) Math.hypot(dxTotal, dyTotal);
                        float tethered = maxReach * dist / (dist + maxReach * 0.85f);
                        float scale = dist > 0.001f ? (tethered / dist) : 0.0f;
                        touchedSatellite.dragOffsetX = dxTotal * scale;
                        touchedSatellite.dragOffsetY = dyTotal * scale;
                        touchedSatellite.dragVelX = 0.0f;
                        touchedSatellite.dragVelY = 0.0f;
                        touchedSatellite.pullVecX = clamp(-0.45f, 0.45f, dxTotal / Math.max(1.0f, maxReach));
                        touchedSatellite.pullVecY = clamp(-0.45f, 0.45f, dyTotal / Math.max(1.0f, maxReach));
                        hostView.invalidate();
                    }
                    return true;
                } else if (spinningRings) {
                    float radPerPx = 1.0f / Math.max(AndroidUtilities.dp(130.0f), 1.0f);
                    globalSpinAngle += stepDx * radPerPx;
                    globalSpinVelocity = clamp(-10.0f, 10.0f, (stepDx * radPerPx) / dtSec);
                    hostView.invalidate();
                    return true;
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                boolean handled = false;
                if (touchedSatellite != null) {
                    if (!draggingSatellite && action == MotionEvent.ACTION_UP) {
                        touchedSatellite.popVel = 6.2f;
                        hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        if (tapListener != null) {
                            tapListener.onGiftTapped(touchedSatellite.savedGift);
                        }
                    } else if (draggingSatellite) {
                        hostView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    }
                    handled = true;
                } else if (spinningRings) {
                    handled = true;
                }
                touchedSatellite = null;
                draggingSatellite = false;
                spinningRings = false;
                activePointerId = MotionEvent.INVALID_POINTER_ID;
                hostView.invalidate();
                return handled;
            }
            return false;
        }

        /**
         * Allows parent scroll container to hand off horizontal swipes across the header spin area
         * to spin the 3D orbital rings without interfering with vertical scrolling!
         */
        public boolean beginHorizontalSpinDrag(float startX, float startY) {
            if (satellites.isEmpty() || expandFraction > 0.35f || suctionFraction > 0.70f) {
                return false;
            }
            activePointerId = 0;
            touchedSatellite = null;
            draggingSatellite = false;
            spinningRings = true;
            downX = lastMoveX = startX;
            downY = startY;
            lastMoveMs = SystemClock.uptimeMillis();
            globalSpinVelocity = 0.0f;
            return true;
        }

        public boolean handleTap(float x, float y) {
            Satellite hit = findHitSatellite(x, y);
            if (hit == null) {
                return false;
            }
            hit.popVel = 6.2f;
            hostView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            hostView.invalidate();
            if (tapListener != null) {
                tapListener.onGiftTapped(hit.savedGift);
            }
            return true;
        }

        public boolean hasSatelliteNear(float x, float y) {
            return findHitSatellite(x, y) != null;
        }

        private Satellite findHitSatellite(float x, float y) {
            Satellite best = null;
            float bestZ = -999.0f;
            for (int i = 0; i < satellites.size(); i++) {
                Satellite s = satellites.get(i);
                if (s.alpha < 0.20f || s.drawRadiusPx < 4.0f) {
                    continue;
                }
                float hitR = Math.max(AndroidUtilities.dp(26.0f), s.drawRadiusPx * 1.25f);
                float dx = x - s.screenX;
                float dy = y - s.screenY;
                if (dx * dx + dy * dy <= hitR * hitR && s.depthZ >= bestZ) {
                    best = s;
                    bestZ = s.depthZ;
                }
            }
            return best;
        }
    }

    // =========================================================================================
    // MATH HELPERS
    // =========================================================================================

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp(float lo, float hi, float v) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static float clamp01(float v) {
        return v < 0.0f ? 0.0f : (v > 1.0f ? 1.0f : v);
    }

    private static float smoothstep(float e0, float e1, float x) {
        if (e1 <= e0) {
            return x >= e1 ? 1.0f : 0.0f;
        }
        float t = clamp01((x - e0) / (e1 - e0));
        return t * t * (3.0f - 2.0f * t);
    }
}
