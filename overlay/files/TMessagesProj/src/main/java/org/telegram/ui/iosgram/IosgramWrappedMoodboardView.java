package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ios.IosShapes;

import java.util.ArrayList;
import java.util.List;

/**
 * Dynamic iOS 26 squircle moodboard view supporting 5 distinct magazine-grade layouts:
 * {@code HERO_STRIP}, {@code ASYM_MASONRY}, {@code COLLAGE_FLOAT}, {@code EDITORIAL_SPLIT},
 * and {@code QUAD_GRID}.
 *
 * <p>Decodes cached bitmaps asynchronously off the UI thread, renders smooth tinted gradient
 * placeholders when a slot is empty or loading, and exposes 1-tap photo replacement callbacks.
 */
public final class IosgramWrappedMoodboardView extends View {

    public interface OnSlotTapListener {
        void onSlotTap(int slotIndex);
    }

    private String layoutMode = "ASYM_MASONRY";
    private int accentColor = 0xFF82C6FF;
    private int[] palette = new int[]{0xFF82C6FF, 0xFF243447, 0xFFF3CA7E, 0xFF5AD4AC};
    private boolean darkTheme = true;
    private final List<String> paths = new ArrayList<>();
    private final Bitmap[] bitmaps = new Bitmap[4];
    private final RectF[] slotRects = new RectF[]{new RectF(), new RectF(), new RectF(), new RectF()};
    private final float[] slotRot = new float[4];
    private final Path clipPath = new Path();
    private final Rect srcRect = new Rect();
    private final Paint imgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final LinearGradient[] slotGradients = new LinearGradient[4];
    private int slotCount;
    private int lastGradW;
    private int lastGradH;
    private int bindToken;
    private OnSlotTapListener tapListener;
    private float downX;
    private float downY;

    public IosgramWrappedMoodboardView(Context context) {
        super(context);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(Math.max(1f, dp(0.75f)));
        badgePaint.setStyle(Paint.Style.FILL);
    }

    public void setOnSlotTapListener(OnSlotTapListener l) {
        this.tapListener = l;
    }

    public void bind(String layout, int wantCount, List<String> imagePaths, List<String> paletteHex,
                     int accent, boolean dark) {
        this.layoutMode = TextUtils.isEmpty(layout) ? "ASYM_MASONRY" : layout;
        this.accentColor = accent != 0 ? accent : 0xFF82C6FF;
        this.darkTheme = dark;
        this.slotCount = Math.max(0, Math.min(4, wantCount));
        if (paletteHex != null && !paletteHex.isEmpty()) {
            this.palette = new int[paletteHex.size()];
            for (int i = 0; i < paletteHex.size(); i++) {
                this.palette[i] = IosgramWrappedCore.ImageRanker.parseHexColor(paletteHex.get(i), accentColor);
            }
        }
        this.paths.clear();
        for (int i = 0; i < 4; i++) bitmaps[i] = null;
        if (imagePaths != null) {
            for (int i = 0; i < Math.min(4, imagePaths.size()); i++) {
                final String p = imagePaths.get(i);
                if (!TextUtils.isEmpty(p) && new java.io.File(p).exists()) {
                    paths.add(p);
                }
            }
        }
        // Collapse failed/missing slots so users never see an empty blank orb tile beside real photos
        if (!paths.isEmpty() && paths.size() < this.slotCount) {
            this.slotCount = paths.size();
        }
        while (paths.size() < slotCount) paths.add("");
        this.lastGradW = 0;
        this.rimPaint.setColor(dark ? 0x38FFFFFF : 0x66FFFFFF);
        final int tok = ++bindToken;

        for (int i = 0; i < slotCount; i++) {
            final int idx = i;
            final String p = paths.get(i);
            if (TextUtils.isEmpty(p)) continue;
            Utilities.globalQueue.postRunnable(() -> {
                final Bitmap bmp = IosgramWrappedImageResolver.loadCachedBitmap(p);
                if (bmp != null) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (tok == bindToken) {
                            bitmaps[idx] = bmp;
                            invalidate();
                        }
                    });
                }
            });
        }
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int w = MeasureSpec.getSize(widthMeasureSpec);
        if (slotCount <= 0) {
            setMeasuredDimension(w, 0);
            return;
        }
        final int h;
        if ("QUAD_GRID".equals(layoutMode)) {
            h = Math.min(dp(340), Math.max(dp(240), w - dp(24)));
        } else if ("HERO_STRIP".equals(layoutMode)) {
            h = slotCount == 1 ? dp(210) : dp(285);
        } else if ("COLLAGE_FLOAT".equals(layoutMode)) {
            h = dp(245);
        } else if ("EDITORIAL_SPLIT".equals(layoutMode)) {
            h = dp(215);
        } else {
            // ASYM_MASONRY
            h = slotCount <= 2 ? dp(195) : dp(250);
        }
        setMeasuredDimension(w, h);
    }

    private void computeSlots(int w, int h) {
        final float gap = dp(8);
        for (int i = 0; i < 4; i++) {
            slotRects[i].setEmpty();
            slotRot[i] = 0f;
        }
        if (slotCount == 1) {
            slotRects[0].set(0, 0, w, h);
            return;
        }
        if ("HERO_STRIP".equals(layoutMode)) {
            final float topH = h * 0.58f;
            slotRects[0].set(0, 0, w, topH - gap * 0.5f);
            final int sub = slotCount - 1;
            final float cw = (w - gap * (sub - 1)) / sub;
            for (int i = 0; i < sub; i++) {
                final float l = i * (cw + gap);
                slotRects[i + 1].set(l, topH + gap * 0.5f, l + cw, h);
            }
            return;
        }
        if ("QUAD_GRID".equals(layoutMode) && slotCount >= 4) {
            final float cw = (w - gap) * 0.5f;
            final float ch = (h - gap) * 0.5f;
            slotRects[0].set(0, 0, cw, ch);
            slotRects[1].set(cw + gap, 0, w, ch);
            slotRects[2].set(0, ch + gap, cw, h);
            slotRects[3].set(cw + gap, ch + gap, w, h);
            return;
        }
        if ("COLLAGE_FLOAT".equals(layoutMode)) {
            final float pad = dp(8);
            if (slotCount == 2) {
                slotRects[0].set(pad, pad, w * 0.56f, h - pad * 1.4f);
                slotRot[0] = -2.2f;
                slotRects[1].set(w * 0.44f, pad * 1.6f, w - pad, h - pad);
                slotRot[1] = 2.0f;
            } else {
                slotRects[0].set(pad, pad * 1.6f, w * 0.40f, h - pad);
                slotRot[0] = -2.6f;
                slotRects[1].set(w * 0.30f, pad * 0.5f, w * 0.70f, h - pad * 1.8f);
                slotRot[1] = 0.6f;
                slotRects[2].set(w * 0.60f, pad * 1.8f, w - pad, h - pad * 0.8f);
                slotRot[2] = 2.4f;
                if (slotCount == 4) {
                    slotRects[3].set(w * 0.38f, h * 0.52f, w * 0.64f, h - pad * 0.4f);
                    slotRot[3] = -1.2f;
                }
            }
            return;
        }
        if ("EDITORIAL_SPLIT".equals(layoutMode) || slotCount == 2) {
            final float lw = (w - gap) * 0.52f;
            slotRects[0].set(0, 0, lw, h);
            slotRects[1].set(lw + gap, 0, w, h);
            return;
        }
        // ASYM_MASONRY (3 or 4 slots)
        final float lw = (w - gap) * 0.57f;
        slotRects[0].set(0, 0, lw, h);
        if (slotCount == 3) {
            final float ch = (h - gap) * 0.5f;
            slotRects[1].set(lw + gap, 0, w, ch);
            slotRects[2].set(lw + gap, ch + gap, w, h);
        } else {
            final float ch = (h - gap * 2f) / 3f;
            slotRects[1].set(lw + gap, 0, w, ch);
            slotRects[2].set(lw + gap, ch + gap, w, ch * 2f + gap);
            slotRects[3].set(lw + gap, ch * 2f + gap * 2f, w, h);
        }
    }

    private void ensureGradients(int w, int h) {
        if (w == lastGradW && h == lastGradH && slotGradients[0] != null) return;
        lastGradW = w;
        lastGradH = h;
        for (int i = 0; i < 4; i++) {
            final int c1 = palette[i % palette.length];
            final int c2 = blendColor(c1, darkTheme ? 0xFF0E1824 : 0xFFE6EEF6, darkTheme ? 0.55f : 0.45f);
            final RectF r = slotRects[i];
            slotGradients[i] = new LinearGradient(r.left, r.top, Math.max(r.left + 1, r.right), Math.max(r.top + 1, r.bottom),
                c1, c2, Shader.TileMode.CLAMP);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0 || slotCount <= 0) return;
        computeSlots(w, h);
        ensureGradients(w, h);
        final float radius = dp(18);

        for (int i = 0; i < slotCount; i++) {
            final RectF r = slotRects[i];
            if (r.isEmpty()) continue;
            canvas.save();
            if (slotRot[i] != 0f) {
                canvas.rotate(slotRot[i], r.centerX(), r.centerY());
            }
            clipPath.reset();
            IosShapes.continuousRoundRect(clipPath, r, radius);
            canvas.clipPath(clipPath);

            final Bitmap bmp = bitmaps[i];
            if (bmp != null && !bmp.isRecycled()) {
                computeCenterCrop(bmp.getWidth(), bmp.getHeight(), r.width(), r.height(), srcRect);
                canvas.drawBitmap(bmp, srcRect, r, imgPaint);
            } else {
                bgPaint.setShader(slotGradients[i]);
                canvas.drawRect(r, bgPaint);
                bgPaint.setShader(null);
            }
            canvas.drawPath(clipPath, rimPaint);
            canvas.restore();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (tapListener == null) return super.onTouchEvent(ev);
        if (ev.getAction() == MotionEvent.ACTION_DOWN) {
            downX = ev.getX();
            downY = ev.getY();
            return true;
        }
        if (ev.getAction() == MotionEvent.ACTION_UP) {
            final float dx = ev.getX() - downX;
            final float dy = ev.getY() - downY;
            if (dx * dx + dy * dy < dp(16) * dp(16)) {
                for (int i = slotCount - 1; i >= 0; i--) {
                    if (slotRects[i].contains(ev.getX(), ev.getY())) {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        tapListener.onSlotTap(i);
                        return true;
                    }
                }
            }
        }
        return super.onTouchEvent(ev);
    }

    private static void computeCenterCrop(int bw, int bh, float dw, float dh, Rect out) {
        final float bAspect = (float) bw / Math.max(1, bh);
        final float dAspect = dw / Math.max(1f, dh);
        if (bAspect > dAspect) {
            final int cw = Math.round(bh * dAspect);
            final int left = (bw - cw) / 2;
            out.set(left, 0, left + cw, bh);
        } else {
            final int ch = Math.round(bw / dAspect);
            final int top = (bh - ch) / 2;
            out.set(0, top, bw, top + ch);
        }
    }

    private static int blendColor(int a, int b, float t) {
        final float it = 1f - t;
        return Color.argb(
            255,
            Math.round(Color.red(a) * it + Color.red(b) * t),
            Math.round(Color.green(a) * it + Color.green(b) * t),
            Math.round(Color.blue(a) * it + Color.blue(b) * t));
    }
}
