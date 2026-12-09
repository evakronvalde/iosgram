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
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.ProfileGalleryView;
import org.telegram.ui.Components.RecyclerListView;

/**
 * Port of Telegram-iOS 13.3 ProfilePhoto.swift, ProfilePhotoTail.swift, and ProfilePhotoView.swift.
 *
 * Hosts multi-photo & video-avatar paging via ProfileGalleryView, stand-in underlay & collapse
 * page-0 crossfade, mirrored + blurred bottom reflection tail with elliptical radial dissolve
 * into the page backdrop, top gallery page strips, and cached photo color/lightness sampling.
 */
public final class IosgramProfileV2PhotoView extends FrameLayout {

    public interface Delegate {
        void onCenterTapOpenFullscreen(int realPosition);
        void onPhotoPageChanged(int realPosition, int totalCount);
        void onPhotoColorsSampled(int centerColor, int edgeColor, float topLightness);
    }

    /** Reflection extension below the square photo (ProfilePhoto.swift reflectionHeight = 120pt). */
    public static final float REFLECTION_HEIGHT_DP = 120.0f;
    private static final int BLUR_BUFFER_SIZE = 88;

    private static final LruCache<String, int[]> PALETTE_CACHE = new LruCache<>(64);

    private final Delegate delegate;
    private final RecyclerListView dummyListView;
    private InnerGalleryView galleryView;
    private final BackupImageView standInAvatarView;

    private final Path clipPath = new Path();
    private final RectF morphRect = new RectF();
    private final float[] morphRadii = new float[8];

    // Mirrored + blurred seamless photo tail resources (zero per-frame allocations)
    private Bitmap tailBlurBitmap;
    private Canvas tailBlurCanvas;
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tailMaskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stripPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF stripRect = new RectF();
    private final RectF srcRect = new RectF();
    private final RectF dstRect = new RectF();
    private final Matrix tailFadeMatrix = new Matrix();
    private final Matrix scrimMatrix = new Matrix();
    private RadialGradient unitEllipticalMask;
    private LinearGradient unitLegibilityScrim;

    private Bitmap lastBlurredSource;
    private int lastBlurredPage = -1;
    private long lastVideoBlurMs;

    private float expandFraction;
    private float extraStretchPx;
    private float restCenterX;
    private float restCenterY;
    private float restSizePx;
    private float restCornerRadiusPx;
    private int topInsetPx;
    private float currentTopLightness = 0.25f;
    private int sampledCenterColor;
    private int sampledEdgeColor;
    private String paletteKeyPrefix = "";

    public IosgramProfileV2PhotoView(Context context, Delegate delegate) {
        super(context);
        this.delegate = delegate;
        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);

        dummyListView = new RecyclerListView(context);
        standInAvatarView = new BackupImageView(context);
        standInAvatarView.getImageReceiver().setCrossfadeWithOldImage(true);
        standInAvatarView.getImageReceiver().setAllowStartLottieAnimation(true);

        tailMaskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));

        unitEllipticalMask = new RadialGradient(
            0.0f, 0.0f, 1.0f,
            new int[]{0xFFFFFFFF, 0xFFFFFFFF, 0x6BFFFFFF, 0x00FFFFFF},
            new float[]{0.0f, 0.6381f, 0.8952f, 1.0f},
            Shader.TileMode.CLAMP
        );
        unitLegibilityScrim = new LinearGradient(
            0.0f, 0.0f, 0.0f, 1.0f,
            new int[]{0x00000000, 0x24000000, 0x68000000, 0x26000000, 0x00000000},
            new float[]{0.0f, 0.46f, 0.74f, 0.90f, 1.0f},
            Shader.TileMode.CLAMP
        );
    }

    public void bindPeer(
        long dialogId,
        ActionBar parentActionBar,
        int classGuid,
        TLRPC.ChatFull chatFull
    ) {
        paletteKeyPrefix = "peer_" + dialogId;
        if (galleryView != null) {
            galleryView.onDestroy();
            removeView(galleryView);
            galleryView = null;
        }
        if (dialogId == 0L) {
            return;
        }
        galleryView = new InnerGalleryView(getContext(), dialogId, parentActionBar, dummyListView, classGuid, new ProfileGalleryView.Callback() {
            @Override
            public void onDown(boolean left) {
            }

            @Override
            public void onRelease() {
            }

            @Override
            public void onPhotosLoaded() {
                refreshTailAndColors(true);
                notifyPageChanged();
                invalidate();
            }

            @Override
            public void onVideoSet() {
                refreshTailAndColors(true);
                invalidate();
            }
        });
        galleryView.setParentAvatarImage(standInAvatarView);
        if (chatFull != null) {
            galleryView.setChatInfo(chatFull);
        }
        galleryView.setVisibility(VISIBLE);
        galleryView.setAlpha(1.0f);
        addView(galleryView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    public void updateChatInfo(TLRPC.ChatFull chatFull) {
        if (galleryView != null && chatFull != null) {
            galleryView.setChatInfo(chatFull);
        }
    }

    public void initAvatarLocations(
        ImageLocation fullLocation,
        ImageLocation thumbLocation,
        Object parentObject,
        android.graphics.drawable.Drawable fallbackDrawable,
        boolean reload
    ) {
        standInAvatarView.getImageReceiver().setImage(
            fullLocation, "640_640",
            thumbLocation, "120_120",
            fallbackDrawable, 0L, null, parentObject, 1
        );
        if (galleryView != null && (fullLocation != null || thumbLocation != null)) {
            galleryView.initIfEmpty(null, fullLocation, thumbLocation, reload);
        }
        postDelayed(() -> refreshTailAndColors(false), 48L);
    }

    public void onNotificationReceived(int id, int account, Object... args) {
        if (galleryView != null) {
            galleryView.didReceivedNotification(id, account, args);
            if (id == NotificationCenter.dialogPhotosLoaded || id == NotificationCenter.fileLoaded) {
                refreshTailAndColors(false);
                notifyPageChanged();
                invalidate();
            }
        }
    }

    public void onDestroy() {
        if (galleryView != null) {
            galleryView.onDestroy();
            removeView(galleryView);
            galleryView = null;
        }
        if (tailBlurBitmap != null) {
            tailBlurBitmap.recycle();
            tailBlurBitmap = null;
            tailBlurCanvas = null;
        }
        lastBlurredSource = null;
    }

    public ProfileGalleryView getGalleryView() {
        return galleryView;
    }

    public BackupImageView getStandInAvatarView() {
        return standInAvatarView;
    }

    public int getRealCount() {
        return galleryView != null ? galleryView.getRealCount() : 0;
    }

    public int getRealPosition() {
        return galleryView != null ? galleryView.getRealPosition() : 0;
    }

    public float getCurrentTopLightness() {
        return currentTopLightness;
    }

    public int getSampledCenterColor() {
        return sampledCenterColor;
    }

    public int getSampledEdgeColor() {
        return sampledEdgeColor;
    }

    /**
     * Updates the morph geometry from collapsed 120dp circle/rounded-rect at rest
     * to full-width square + 120dp mirrored blurred tail when expanded.
     */
    public void setMorphState(
        float expand,
        float extraStretchPx,
        float restCenterX,
        float restCenterY,
        float restSizePx,
        float restCornerRadiusPx,
        int topInsetPx
    ) {
        this.expandFraction = clamp01(expand);
        this.extraStretchPx = Math.max(0.0f, extraStretchPx);
        this.restCenterX = restCenterX;
        this.restCenterY = restCenterY;
        this.restSizePx = restSizePx;
        this.restCornerRadiusPx = restCornerRadiusPx;
        this.topInsetPx = topInsetPx;

        int vis = this.expandFraction > 0.002f ? VISIBLE : INVISIBLE;
        if (getVisibility() != vis) {
            setVisibility(vis);
        }
        if (galleryView != null) {
            int squareSide = Math.max(1, Math.round(getMeasuredWidth() + this.extraStretchPx));
            if (galleryView.getLayoutParams() != null && galleryView.getLayoutParams().height != squareSide) {
                galleryView.getLayoutParams().height = squareSide;
                galleryView.requestLayout();
            }
            galleryView.setRoundRadius(0, 0);
        }
        invalidate();
    }

    /**
     * Port of ProfilePhoto.swift profilePhotoGrowth:
     * bows slightly above linear (`x + 0.8 * x * (1 - x)`) so the avatar swells eagerly on expand.
     */
    public static float photoGrowth(float expand) {
        float x = clamp01(expand);
        return x + 0.8f * x * (1.0f - x);
    }

    /**
     * Port of ProfileCollapse.swift profileCollapseOverlayAlpha:
     * crossfades photo #2+ back to photo #0 during the closing collapse.
     */
    public static float collapseOverlayAlpha(float expand) {
        if (expand >= 0.88f) {
            return 0.0f;
        }
        float t = clamp01((0.88f - expand) / 0.58f);
        return t * t * (3.0f - 2.0f * t);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        // The stand-in avatar is drawn manually (morph scaling), so its receiver must be attached by hand.
        standInAvatarView.getImageReceiver().onAttachedToWindow();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        standInAvatarView.getImageReceiver().onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(w, h);
        int squareSide = Math.max(1, Math.round(w + extraStretchPx));
        standInAvatarView.measure(
            MeasureSpec.makeMeasureSpec(squareSide, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(squareSide, MeasureSpec.EXACTLY)
        );
        if (galleryView != null) {
            galleryView.measure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(squareSide, MeasureSpec.EXACTLY)
            );
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int w = right - left;
        int squareSide = Math.max(1, Math.round(w + extraStretchPx));
        standInAvatarView.layout(0, 0, w, squareSide);
        if (galleryView != null) {
            galleryView.layout(0, 0, w, squareSide);
        }
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (expandFraction <= 0.002f) {
            return;
        }
        int viewW = getWidth();
        int viewH = getHeight();
        if (viewW <= 0 || viewH <= 0) {
            return;
        }

        float g = photoGrowth(expandFraction);
        float squareH = viewW + extraStretchPx;
        float tailExt = AndroidUtilities.dp(REFLECTION_HEIGHT_DP) * smoothstep(0.35f, 1.0f, expandFraction);

        float restLeft = restCenterX - restSizePx * 0.5f;
        float restTop = restCenterY - restSizePx * 0.5f;

        float curLeft = lerp(restLeft, 0.0f, g);
        float curTop = lerp(restTop, 0.0f, g);
        float curW = lerp(restSizePx, viewW, g);
        float curSquareH = lerp(restSizePx, squareH, g);
        float curTotalH = curSquareH + tailExt;

        float topR = lerp(restCornerRadiusPx, 0.0f, smoothstep(0.15f, 0.92f, expandFraction));
        float botR = lerp(restCornerRadiusPx, 0.0f, smoothstep(0.0f, 0.65f, expandFraction));

        morphRect.set(curLeft, curTop, curLeft + curW, curTop + curTotalH);
        morphRadii[0] = morphRadii[1] = topR;
        morphRadii[2] = morphRadii[3] = topR;
        morphRadii[4] = morphRadii[5] = botR;
        morphRadii[6] = morphRadii[7] = botR;
        clipPath.reset();
        clipPath.addRoundRect(morphRect, morphRadii, Path.Direction.CW);

        float masterAlpha = smoothstep(0.0f, 0.22f, expandFraction);
        int outerSave = canvas.saveLayerAlpha(
            morphRect.left, morphRect.top,
            morphRect.right, Math.min(viewH, morphRect.bottom + 2.0f),
            Math.round(255.0f * masterAlpha)
        );
        canvas.clipPath(clipPath);

        // Scale gallery + stand-in from (0,0,viewW,squareH) into (curLeft,curTop,curW,curSquareH)
        int contentSave = canvas.save();
        float sx = curW / Math.max(1.0f, (float) viewW);
        float sy = curSquareH / Math.max(1.0f, squareH);
        canvas.translate(curLeft, curTop);
        canvas.scale(sx, sy);

        // 1. Stand-in avatar underlay so page 0 never flashes empty while hi-res/video loads
        ImageReceiver standInRec = standInAvatarView.getImageReceiver();
        standInRec.setImageCoords(0.0f, 0.0f, viewW, squareH);
        standInRec.draw(canvas);

        // 2. Real multi-photo / video-avatar ProfileGalleryView
        if (galleryView != null && galleryView.hasImages()) {
            super.dispatchDraw(canvas);
        }

        // 3. Collapse overlay when closing from photo #2+ back into the primary avatar circle
        int realPos = getRealPosition();
        if (realPos > 0 && expandFraction < 0.88f) {
            float overlayA = collapseOverlayAlpha(expandFraction);
            if (overlayA > 0.01f) {
                float prevA = standInRec.getAlpha();
                standInRec.setAlpha(overlayA);
                standInRec.draw(canvas);
                standInRec.setAlpha(prevA);
            }
        }
        canvas.restoreToCount(contentSave);

        // 4. Seamless Mirrored Reflection + Blurred Tail + Legibility Scrim
        maybeRefreshVideoTail();
        if (tailBlurBitmap != null && expandFraction > 0.18f) {
            float tailFadeIn = smoothstep(0.18f, 0.65f, expandFraction);
            float seamTop = curTop + curSquareH - AndroidUtilities.dp(74.0f) * g;
            float seamMid = curTop + curSquareH;
            float seamBot = curTop + curTotalH;

            // Upper blurred blend band overlapping bottom 74dp of the square photo
            bitmapPaint.setAlpha(Math.round(235.0f * tailFadeIn));
            srcRect.set(0, Math.round(BLUR_BUFFER_SIZE * 0.62f), BLUR_BUFFER_SIZE, BLUR_BUFFER_SIZE);
            dstRect.set(curLeft, seamTop, curLeft + curW, seamMid + AndroidUtilities.dp(4.0f));
            canvas.drawBitmap(tailBlurBitmap, null, dstRect, bitmapPaint);

            // Mirrored reflection below the square bottom edge (flipped vertically!)
            if (seamBot > seamMid + 1.0f) {
                int mirrorSave = canvas.save();
                canvas.translate(0.0f, seamMid * 2.0f);
                canvas.scale(1.0f, -1.0f);
                dstRect.set(curLeft, seamMid - (seamBot - seamMid), curLeft + curW, seamMid);
                bitmapPaint.setAlpha(Math.round(255.0f * tailFadeIn));
                canvas.drawBitmap(tailBlurBitmap, null, dstRect, bitmapPaint);
                canvas.restoreToCount(mirrorSave);
            }

            // Subtle dark legibility veil behind expanded white title/status & glass buttons
            scrimMatrix.reset();
            scrimMatrix.setScale(1.0f, Math.max(1.0f, seamBot - (curTop + curSquareH * 0.50f)));
            scrimMatrix.postTranslate(0.0f, curTop + curSquareH * 0.50f);
            unitLegibilityScrim.setLocalMatrix(scrimMatrix);
            scrimPaint.setShader(unitLegibilityScrim);
            scrimPaint.setAlpha(Math.round(210.0f * tailFadeIn));
            canvas.drawRect(curLeft, curTop + curSquareH * 0.50f, curLeft + curW, seamBot, scrimPaint);

            // ProfilePhotoTail elliptical radial fade (743.6 x 331 @ 402pt width) dissolving bottom into backdrop!
            float halfAxisX = Math.max(1.0f, curW * (743.6f / 402.0f));
            float halfAxisY = Math.max(1.0f, curTotalH);
            tailFadeMatrix.reset();
            tailFadeMatrix.setScale(halfAxisX, halfAxisY);
            tailFadeMatrix.postTranslate(curLeft + curW * 0.5f, curTop);
            unitEllipticalMask.setLocalMatrix(tailFadeMatrix);
            tailMaskPaint.setShader(unitEllipticalMask);
            canvas.drawRect(curLeft, curTop, curLeft + curW, seamBot + 2.0f, tailMaskPaint);
        }

        // 5. Top gallery page-indicator strip (ProfilePhoto.swift profilePhotoStripY)
        int totalPages = getRealCount();
        if (totalPages > 1 && expandFraction > 0.55f) {
            drawPageIndicatorStrip(canvas, curLeft, curTop, curW, totalPages, realPos);
        }

        canvas.restoreToCount(outerSave);
    }

    private void drawPageIndicatorStrip(Canvas canvas, float left, float top, float width, int count, int activeIndex) {
        float stripAlpha = smoothstep(0.55f, 0.92f, expandFraction);
        if (stripAlpha <= 0.01f) {
            return;
        }
        float sidePad = AndroidUtilities.dp(16.0f);
        float gap = AndroidUtilities.dp(4.0f);
        float barH = AndroidUtilities.dp(2.5f);
        float stripY = top + Math.max(topInsetPx + AndroidUtilities.dp(5.0f), AndroidUtilities.dp(12.0f));
        int safeCount = Math.min(count, 40);
        float availW = width - sidePad * 2.0f - gap * (safeCount - 1);
        if (availW <= safeCount) {
            return;
        }
        float segW = availW / safeCount;
        boolean darkBars = currentTopLightness > 0.76f;
        int baseColor = darkBars ? 0xFF1C1C1E : 0xFFFFFFFF;

        int clampedActive = Math.max(0, Math.min(activeIndex, safeCount - 1));
        float x = left + sidePad;
        for (int i = 0; i < safeCount; i++) {
            float a = (i == clampedActive ? 0.94f : 0.36f) * stripAlpha;
            stripPaint.setColor(ColorUtils.setAlphaComponent(baseColor, Math.round(255.0f * a)));
            stripRect.set(x, stripY, x + segW, stripY + barH);
            canvas.drawRoundRect(stripRect, barH * 0.5f, barH * 0.5f, stripPaint);
            x += segW + gap;
        }
    }

    private void maybeRefreshVideoTail() {
        if (galleryView == null || !galleryView.isCurrentItemVideo()) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastVideoBlurMs >= 75L) {
            lastVideoBlurMs = now;
            refreshTailAndColors(false);
        }
    }

    public void refreshTailAndColors(boolean force) {
        Bitmap bmp = resolveCurrentBitmap();
        if (bmp == null || bmp.isRecycled()) {
            return;
        }
        int page = getRealPosition();
        if (!force && bmp == lastBlurredSource && page == lastBlurredPage) {
            return;
        }
        lastBlurredSource = bmp;
        lastBlurredPage = page;

        try {
            if (tailBlurBitmap == null) {
                tailBlurBitmap = Bitmap.createBitmap(BLUR_BUFFER_SIZE, BLUR_BUFFER_SIZE, Bitmap.Config.ARGB_8888);
                tailBlurCanvas = new Canvas(tailBlurBitmap);
            }
            tailBlurBitmap.eraseColor(Color.TRANSPARENT);
            dstRect.set(0, 0, BLUR_BUFFER_SIZE, BLUR_BUFFER_SIZE);
            bitmapPaint.setAlpha(255);
            tailBlurCanvas.drawBitmap(bmp, null, dstRect, bitmapPaint);
            Utilities.stackBlurBitmap(tailBlurBitmap, 11);

            sampleColorsFromBlurBuffer(tailBlurBitmap, page);
        } catch (Throwable ignore) {
        }
    }

    private void sampleColorsFromBlurBuffer(Bitmap buf, int page) {
        String cacheKey = paletteKeyPrefix + "#" + page + "#" + lastBlurredSource.getGenerationId();
        int[] cached = PALETTE_CACHE.get(cacheKey);
        if (cached != null && cached.length == 3) {
            sampledCenterColor = cached[0];
            sampledEdgeColor = cached[1];
            currentTopLightness = Float.intBitsToFloat(cached[2]);
            if (delegate != null) {
                delegate.onPhotoColorsSampled(sampledCenterColor, sampledEdgeColor, currentTopLightness);
            }
            return;
        }

        int w = buf.getWidth();
        int h = buf.getHeight();
        // 1. Sample top 18% band for top bar / status bar glyph lightness
        double lumSum = 0.0;
        int lumCount = 0;
        int topRows = Math.max(2, h / 6);
        for (int y = 1; y < topRows; y += 2) {
            for (int x = 4; x < w - 4; x += 6) {
                int c = buf.getPixel(x, y);
                lumSum += ColorUtils.calculateLuminance(c);
                lumCount++;
            }
        }
        float topLum = lumCount > 0 ? (float) (lumSum / lumCount) : 0.25f;

        // 2. Sample rich harmonic center & bottom-edge colors for seamless photo-to-backdrop tinting
        long mr = 0, mg = 0, mb = 0, mw = 0;
        long br = 0, bg = 0, bb = 0, bw = 0;
        float[] hsl = new float[3];
        for (int y = h / 5; y < h; y += 4) {
            boolean lower = y >= (h * 3) / 5;
            for (int x = 4; x < w - 4; x += 4) {
                int c = buf.getPixel(x, y);
                if (Color.alpha(c) < 180) {
                    continue;
                }
                ColorUtils.colorToHSL(c, hsl);
                int weight = 1 + Math.round(hsl[1] * 5.0f);
                if (lower) {
                    br += (long) Color.red(c) * weight;
                    bg += (long) Color.green(c) * weight;
                    bb += (long) Color.blue(c) * weight;
                    bw += weight;
                } else {
                    mr += (long) Color.red(c) * weight;
                    mg += (long) Color.green(c) * weight;
                    mb += (long) Color.blue(c) * weight;
                    mw += weight;
                }
            }
        }
        int midRaw = mw > 0 ? Color.rgb((int) (mr / mw), (int) (mg / mw), (int) (mb / mw)) : 0xFF3A5A8C;
        int botRaw = bw > 0 ? Color.rgb((int) (br / bw), (int) (bg / bw), (int) (bb / bw)) : midRaw;

        int centerTuned = tuneBackdropColor(midRaw, 0.34f, 0.44f);
        int edgeTuned = tuneBackdropColor(botRaw, 0.26f, 0.36f);

        sampledCenterColor = centerTuned;
        sampledEdgeColor = edgeTuned;
        currentTopLightness = topLum;
        PALETTE_CACHE.put(cacheKey, new int[]{centerTuned, edgeTuned, Float.floatToIntBits(topLum)});

        if (delegate != null) {
            delegate.onPhotoColorsSampled(centerTuned, edgeTuned, topLum);
        }
    }

    private static int tuneBackdropColor(int raw, float minLight, float maxLight) {
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(raw, hsl);
        if (hsl[1] > 0.06f) {
            hsl[1] = Math.min(0.68f, Math.max(0.24f, hsl[1] * 1.18f));
        }
        hsl[2] = Math.max(minLight, Math.min(maxLight, hsl[2]));
        return ColorUtils.HSLToColor(hsl);
    }

    private Bitmap resolveCurrentBitmap() {
        if (galleryView != null) {
            BackupImageView itemView = galleryView.getCurrentItemView();
            if (itemView != null) {
                Bitmap b = itemView.getImageReceiver().getBitmap();
                if (b != null && !b.isRecycled()) {
                    return b;
                }
            }
        }
        Bitmap standIn = standInAvatarView.getImageReceiver().getBitmap();
        if (standIn != null && !standIn.isRecycled()) {
            return standIn;
        }
        return null;
    }

    private void notifyPageChanged() {
        if (delegate != null) {
            delegate.onPhotoPageChanged(getRealPosition(), getRealCount());
        }
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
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

    /**
     * Subclasses ProfileGalleryView to match Telegram-iOS 13.3 tap zones:
     * outer 1/5th steps prev/next photo, center 3/5ths opens fullscreen PhotoViewer.
     */
    private final class InnerGalleryView extends ProfileGalleryView {
        private float tapDownX;
        private float tapDownY;
        private boolean tapMoved;
        private final int slop;

        InnerGalleryView(
            Context context,
            long dialogId,
            ActionBar parentActionBar,
            RecyclerListView parentListView,
            int parentClassGuid,
            Callback callback
        ) {
            super(context, dialogId, parentActionBar, parentListView, null, parentClassGuid, callback, null);
            this.slop = ViewConfiguration.get(context).getScaledTouchSlop();
            addOnPageChangeListener(new OnPageChangeListener() {
                @Override
                public void onPageScrolled(int position, float positionOffset, int positionOffsetPixels) {
                }

                @Override
                public void onPageSelected(int position) {
                    refreshTailAndColors(true);
                    notifyPageChanged();
                    IosgramProfileV2PhotoView.this.invalidate();
                }

                @Override
                public void onPageScrollStateChanged(int state) {
                }
            });
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (expandFraction < 0.85f) {
                return false;
            }
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                tapDownX = ev.getX();
                tapDownY = ev.getY();
                tapMoved = false;
            } else if (action == MotionEvent.ACTION_MOVE) {
                if (Math.abs(ev.getX() - tapDownX) > slop || Math.abs(ev.getY() - tapDownY) > slop) {
                    tapMoved = true;
                }
            } else if (action == MotionEvent.ACTION_UP && !tapMoved) {
                float w = Math.max(1.0f, (float) getWidth());
                float fracX = ev.getX() / w;
                int count = getRealCount();
                if (count > 1 && (fracX < 0.22f || fracX > 0.78f)) {
                    int cur = getRealPosition();
                    int next = fracX < 0.22f ? ((cur - 1 + count) % count) : ((cur + 1) % count);
                    setCurrentRealPosition(next, false);
                    refreshTailAndColors(true);
                    notifyPageChanged();
                    IosgramProfileV2PhotoView.this.invalidate();
                    return true;
                } else {
                    if (delegate != null) {
                        delegate.onCenterTapOpenFullscreen(getRealPosition());
                    }
                    return true;
                }
            }
            return super.onTouchEvent(ev);
        }
    }
}
