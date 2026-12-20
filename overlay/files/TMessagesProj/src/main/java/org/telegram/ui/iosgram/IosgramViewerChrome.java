package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosGlass;
import org.telegram.ui.ios.IosGlassForeground;

/**
 * F9: iOS 26 Liquid Glass chrome shared by the Quick Look viewer, the tab editor and the built-in browser —
 * 44 pt glass circle buttons rendered with official Telegram-iOS monochrome vector templates, plus glass
 * title/address/toolbar capsules backed by {@link IosGlass} optical fills and {@link IosGlassForeground}
 * baked dual outer shadows and asymmetric directional specular rims (no live WebView RenderNode capture,
 * and no software layer / setShadowLayer).
 */
public final class IosgramViewerChrome {

    private static final Rect TMP_SHADOW_RECT = new Rect();
    private static final Rect TMP_SRC_RECT = new Rect();
    private static final RectF TMP_INNER_RECT = new RectF();
    private static final Path TMP_CLIP_PATH = new Path();
    private static final float[] TMP_RADII = new float[4];
    private static final Paint LIFT_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint SHEEN_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint LIGHT_HAIRLINE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint FALLBACK_SHADOW_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint PROGRESS_TRACK_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final DecelerateInterpolator EASE_OUT = new DecelerateInterpolator(1.8f);
    private static float cachedSheenTop = Float.NaN;
    private static float cachedSheenBottom = Float.NaN;
    private static boolean cachedSheenDark;

    static {
        LIFT_PAINT.setStyle(Paint.Style.FILL);
        SHEEN_PAINT.setStyle(Paint.Style.FILL);
        LIGHT_HAIRLINE_PAINT.setStyle(Paint.Style.STROKE);
        FALLBACK_SHADOW_PAINT.setStyle(Paint.Style.FILL);
        PROGRESS_TRACK_PAINT.setStyle(Paint.Style.FILL);
    }

    /**
     * Blurred downscaled strip of the live WebView edge captured via {@code PixelCopy} (never via
     * offscreen {@code RenderNode} capture of {@code WebView}), mapped per-column behind floating glass chrome.
     */
    static final class EdgeBackdrop {
        final Bitmap bitmap;
        private final int screenW;
        private final int originX;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private final int[] loc = new int[2];

        EdgeBackdrop(Bitmap bitmap, int screenW, int originX) {
            this.bitmap = bitmap;
            this.screenW = Math.max(1, screenW);
            this.originX = originX;
            final ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(1.22f);
            paint.setColorFilter(new ColorMatrixColorFilter(cm));
        }

        boolean draw(Canvas canvas, View host, RectF bounds, float radius) {
            if (bitmap == null || bitmap.isRecycled() || host == null) {
                return false;
            }
            final int bw = bitmap.getWidth();
            final int bh = bitmap.getHeight();
            if (bw <= 0 || bh <= 0 || bounds.width() <= 0f || bounds.height() <= 0f) {
                return false;
            }
            host.getLocationOnScreen(loc);
            final float scale = bw / (float) screenW;
            final float screenLeft = loc[0] + bounds.left - originX;
            final float screenRight = loc[0] + bounds.right - originX;
            final int srcL = Math.max(0, Math.min(bw - 1, Math.round(screenLeft * scale)));
            final int srcR = Math.max(srcL + 1, Math.min(bw, Math.round(screenRight * scale)));
            TMP_SRC_RECT.set(srcL, 0, srcR, bh);
            canvas.save();
            TMP_CLIP_PATH.reset();
            TMP_CLIP_PATH.addRoundRect(bounds, radius, radius, Path.Direction.CW);
            canvas.clipPath(TMP_CLIP_PATH);
            paint.setAlpha(255);
            canvas.drawBitmap(bitmap, TMP_SRC_RECT, bounds, paint);
            canvas.restore();
            return true;
        }

        void recycle() {
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
        }
    }

    private IosgramViewerChrome() {
    }

    public static boolean dark() {
        return Theme.isCurrentThemeDark();
    }

    public static int label() {
        return dark() ? 0xFFFFFFFF : 0xFF000000;
    }

    public static int secondary() {
        return dark() ? 0x99EBEBF5 : 0x993C3C43;
    }

    public static int glassFill() {
        return glassFill(false);
    }

    private static int glassFill(boolean hasBackdrop) {
        final boolean d = dark();
        if (IosgramMaterial.isSolid()) {
            return d ? 0xF51C1C1E : 0xF8F7F7FA;
        }
        if (hasBackdrop) {
            // Frosted glass (iOS systemChromeMaterial): dense matte fill over a strongly blurred edge sample.
            return d ? 0xCC1E1E22 : 0xD4F6F6F9;
        }
        // Matte frosted fallback before the first PixelCopy snapshot arrives.
        return d ? 0xE01E1E22 : 0xE6F6F6F9;
    }

    public static int background() {
        return dark() ? 0xFF000000 : 0xFFFFFFFF;
    }

    /**
     * Draws an iOS 26 Liquid Glass capsule / circle: baked dual outer shadow, optional live blurred
     * edge backdrop, translucent optical fill, vertical Fresnel sheen, inner lens lift, and specular rim.
     * Signature kept for {@link IosgramTabEditor}.
     */
    static void drawGlass(Canvas canvas, RectF r, float radius, Paint fill, Paint rim) {
        drawGlass(canvas, r, radius, fill, rim, null, null);
    }

    private static void drawGlass(Canvas canvas, RectF r, float radius, Paint fill, Paint rim,
                                  @Nullable View host, @Nullable EdgeBackdrop edgeBackdrop) {
        final float w = r.width();
        final float h = r.height();
        if (w <= 0f || h <= 0f) {
            return;
        }
        final boolean d = dark();
        final float clampedR = Math.min(radius, Math.min(w, h) * 0.5f);
        final boolean isCapsule = clampedR >= Math.min(w, h) * 0.48f;

        // 1. Baked dual outer shadow (30 pt / 20 pt, cached ALPHA_8 9-slice, hardware-accelerated)
        TMP_SHADOW_RECT.set(Math.round(r.left), Math.round(r.top), Math.round(r.right), Math.round(r.bottom));
        if (!IosGlassForeground.drawShadowsBaked(canvas, TMP_SHADOW_RECT, clampedR, d ? 1.25f : 1.05f)) {
            FALLBACK_SHADOW_PAINT.setColor(d ? 0x20000000 : 0x10000000);
            TMP_INNER_RECT.set(r.left - dpf2(0.5f), r.top + dpf2(0.9f), r.right + dpf2(0.5f), r.bottom + dpf2(1.8f));
            canvas.drawRoundRect(TMP_INNER_RECT, clampedR + dpf2(0.6f), clampedR + dpf2(0.6f), FALLBACK_SHADOW_PAINT);
        }

        // 2. Live strongly blurred frosted backdrop (when available & not in Reduce Transparency mode)
        final boolean drewBackdrop = !IosgramMaterial.isSolid()
            && edgeBackdrop != null
            && edgeBackdrop.draw(canvas, host, r, clampedR);

        // 3. Dense frosted-glass tint (iOS systemChromeMaterial feel — not overly transparent)
        final int base = glassFill(drewBackdrop);
        fill.setStyle(Paint.Style.FILL);
        fill.clearShadowLayer();
        fill.setColor(base);
        canvas.drawRoundRect(r, clampedR, clampedR, fill);

        // 4. Subtle matte frosted sheen (avoids fake shiny-plastic glare)
        if (!IosgramMaterial.isSolid()) {
            if (cachedSheenTop != r.top || cachedSheenBottom != r.bottom || cachedSheenDark != d) {
                cachedSheenTop = r.top;
                cachedSheenBottom = r.bottom;
                cachedSheenDark = d;
                SHEEN_PAINT.setShader(new LinearGradient(
                    0f, r.top, 0f, r.bottom,
                    d
                        ? new int[]{0x14FFFFFF, 0x04FFFFFF, 0x00000000, 0x08FFFFFF}
                        : new int[]{0x38FFFFFF, 0x0EFFFFFF, 0x00FFFFFF, 0x12FFFFFF},
                    new float[]{0f, 0.30f, 0.65f, 1f},
                    Shader.TileMode.CLAMP
                ));
            }
            canvas.drawRoundRect(r, clampedR, clampedR, SHEEN_PAINT);
        }

        // 5. Hairline inner frosted rim lift
        final float liftInset = dpf2(0.75f);
        if (w > liftInset * 2f && h > liftInset * 2f) {
            LIFT_PAINT.setColor(d ? 0x0CFFFFFF : 0x1EFFFFFF);
            TMP_INNER_RECT.set(r.left + liftInset, r.top + liftInset, r.right - liftInset, r.bottom - liftInset);
            canvas.drawRoundRect(TMP_INNER_RECT, Math.max(0f, clampedR - liftInset), Math.max(0f, clampedR - liftInset), LIFT_PAINT);
        }

        // 6. Subtle directional specular rim
        TMP_RADII[0] = TMP_RADII[1] = TMP_RADII[2] = TMP_RADII[3] = clampedR;
        IosGlassForeground.drawRim(
            canvas,
            r.left, r.top, r.right, r.bottom,
            TMP_RADII,
            isCapsule,
            IosGlass.rimWidthPt(IosGlass.Kind.PANEL),
            base,
            d,
            0.55f
        );

        // 7. Crisp matte hairline contour so frosted chrome stays distinct over any page
        final float stroke = Math.max(0.75f, dpf2(0.55f));
        LIGHT_HAIRLINE_PAINT.setStrokeWidth(stroke);
        LIGHT_HAIRLINE_PAINT.setColor(d ? 0x24FFFFFF : 0x1A000000);
        final float half = stroke * 0.5f;
        TMP_INNER_RECT.set(r.left + half, r.top + half, r.right - half, r.bottom - half);
        canvas.drawRoundRect(TMP_INNER_RECT, Math.max(0f, clampedR - half), Math.max(0f, clampedR - half), LIGHT_HAIRLINE_PAINT);
    }

    /**
     * Draws live {@link BlurredBackgroundDrawable} Liquid Glass when wired and hardware-accelerated,
     * falling back to {@link #drawGlass} (with optional {@link EdgeBackdrop}) otherwise.
     */
    static void drawLiveOrFallbackGlass(Canvas canvas, RectF r, float radius,
                                        @Nullable BlurredBackgroundDrawable glassDrawable,
                                        boolean attached, Paint fill, Paint rim,
                                        @Nullable View host, @Nullable EdgeBackdrop edgeBackdrop) {
        final float w = r.width();
        final float h = r.height();
        if (w <= 0f || h <= 0f) {
            return;
        }
        if (glassDrawable != null && attached && canvas.isHardwareAccelerated()) {
            final boolean d = dark();
            final float clampedR = Math.min(radius, Math.min(w, h) * 0.5f);
            final boolean isCapsule = clampedR >= Math.min(w, h) * 0.48f;
            final int base = IosGlass.legacyFill(IosGlass.Kind.PANEL, d, 0);
            TMP_SHADOW_RECT.set(Math.round(r.left), Math.round(r.top), Math.round(r.right), Math.round(r.bottom));
            IosGlassForeground.drawShadowsBaked(canvas, TMP_SHADOW_RECT, clampedR, d ? 1.35f : 1.15f);
            glassDrawable.setRadius(clampedR);
            glassDrawable.setPadding(0);
            glassDrawable.setBounds(TMP_SHADOW_RECT);
            glassDrawable.draw(canvas);
            TMP_RADII[0] = TMP_RADII[1] = TMP_RADII[2] = TMP_RADII[3] = clampedR;
            IosGlassForeground.drawRim(
                canvas, r.left, r.top, r.right, r.bottom, TMP_RADII, isCapsule,
                IosGlass.rimWidthPt(IosGlass.Kind.PANEL), base, d, 0.90f
            );
            final float stroke = Math.max(0.75f, dpf2(0.5f));
            LIGHT_HAIRLINE_PAINT.setStrokeWidth(stroke);
            LIGHT_HAIRLINE_PAINT.setColor(d ? 0x1EFFFFFF : 0x14000000);
            final float half = stroke * 0.5f;
            TMP_INNER_RECT.set(r.left + half, r.top + half, r.right - half, r.bottom - half);
            canvas.drawRoundRect(TMP_INNER_RECT, Math.max(0f, clampedR - half), Math.max(0f, clampedR - half), LIGHT_HAIRLINE_PAINT);
            return;
        }
        drawGlass(canvas, r, radius, fill, rim, host, edgeBackdrop);
    }

    public static final int CLOSE = 0, MORE = 1, BACK = 2, FORWARD = 3, SHARE = 4, RELOAD = 5, COMPASS = 6, UP = 7, DOWN = 8, SEARCH = 9, STOP = 10, CHECK = 11;

    @DrawableRes
    private static int iconResFor(int type) {
        switch (type) {
            case CLOSE:
            case STOP:
                return R.drawable.ios_navigation_close;
            case MORE:
                return R.drawable.ios_peer_info_buttonmore;
            case BACK:
            case FORWARD:
                return R.drawable.ios_navigation_back;
            case SHARE:
                return R.drawable.ios_navigation_share;
            case RELOAD:
                return 0; // drawn directly as a crisp SF-weight clockwise reload arc
            case COMPASS:
                return R.drawable.ios_instant_view_browser;
            case UP:
                return R.drawable.ios_chat_input_search_upbutton;
            case DOWN:
                return R.drawable.ios_chat_input_search_downbutton;
            case SEARCH:
                return R.drawable.ios_navigation_search;
            case CHECK:
                return R.drawable.ios_navigation_done;
            default:
                return 0;
        }
    }

    /**
     * Optically matched sizes calibrated from exact XML path bounding boxes so every glyph renders
     * at a uniform ~15–16.5 dp visual height inside 44 dp chrome circles (~13.5–15 dp inside capsules).
     */
    private static float iconSizeDpFor(int type) {
        switch (type) {
            case CLOSE:
                return 28f; // 17.0x17.1 in 30 vp -> 15.9x16.0 dp
            case MORE:
                return 28f; // 21.0x5.0 in 40 vp -> 14.7x3.5 dp (matches hairline stroke weight)
            case BACK:
            case FORWARD:
                return 26f; // 10.6x18.5 in 30 vp -> 9.2x16.0 dp
            case CHECK:
                return 26f; // 18.6x18.4 in 30 vp -> 16.1x15.9 dp
            case COMPASS:
                return 23f; // 21.7x21.7 in 30 vp -> 16.6x16.6 dp
            case SEARCH:
                return 23f; // 21.0x21.2 in 30 vp -> 16.1x16.3 dp
            case SHARE:
                return 21f; // 20.4x24.9 in 30 vp -> 14.3x17.4 dp
            case UP:
            case DOWN:
                return 22f; // 17.8x9.8 in 30 vp -> 13.1x7.2 dp
            case RELOAD:
                return 20f; // arc diameter = 0.72 * 20 = 14.4 dp
            case STOP:
                return 24f; // 17.0x17.1 in 30 vp -> 13.6x13.7 dp (matches RELOAD inside address bar)
            default:
                return 24f;
        }
    }

    /** Optical X offset in dp for asymmetric vector templates (e.g. chevron '<' bbox centered at x=13.6 in 30). */
    private static float iconOffsetXDpFor(int type) {
        switch (type) {
            case BACK:
                return 1.2f;
            case FORWARD:
                return -1.2f;
            case SEARCH:
                return 0.4f;
            default:
                return 0f;
        }
    }

    /** 44 pt glass circle (inside a 50 pt touch frame) with an official Telegram-iOS monochrome vector glyph. */
    public static class GlassButton extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final Path path = new Path();
        private Drawable iconDrawable;
        private int iconDrawableType = -1;
        private int lastTintColor = 0;
        private boolean hasLastTint;
        private int type;
        private boolean glass = true;
        private float insetDp = 3f;
        private float customIconSizeDp = -1f;
        private @Nullable BlurredBackgroundDrawable glassDrawable;
        private @Nullable EdgeBackdrop edgeBackdrop;
        private float press;
        private ValueAnimator pressAnimator;

        public GlassButton(Context context, int type) {
            super(context);
            this.type = type;
            glyph.setStyle(Paint.Style.STROKE);
            glyph.setStrokeCap(Paint.Cap.ROUND);
            glyph.setStrokeJoin(Paint.Join.ROUND);
            pressPaint.setStyle(Paint.Style.FILL);
        }

        public GlassButton setIconSizeDp(float sizeDp) {
            this.customIconSizeDp = sizeDp;
            invalidate();
            return this;
        }

        void setEdgeBackdrop(@Nullable EdgeBackdrop backdrop) {
            if (this.edgeBackdrop != backdrop) {
                this.edgeBackdrop = backdrop;
                invalidate();
            }
        }

        public void setGlassFactory(@Nullable BlurredBackgroundDrawableViewFactory factory,
                                    @Nullable BlurredBackgroundColorProvider provider) {
            if (glassDrawable != null) {
                glassDrawable.setCallback(null);
            }
            if (factory == null || provider == null) {
                glassDrawable = null;
                invalidate();
                return;
            }
            try {
                glassDrawable = factory.create(this, provider);
                if (glassDrawable != null) {
                    glassDrawable.setCallback(this);
                }
            } catch (Throwable ignore) {
                glassDrawable = null;
            }
            invalidate();
        }

        @Override
        protected boolean verifyDrawable(@NonNull Drawable who) {
            return who == glassDrawable || super.verifyDrawable(who);
        }

        @Override
        public void setPressed(boolean pressed) {
            final boolean was = isPressed();
            super.setPressed(pressed);
            if (was == pressed || !isEnabled()) return;
            if (pressAnimator != null) pressAnimator.cancel();
            pressAnimator = ValueAnimator.ofFloat(press, pressed ? 1f : 0f);
            pressAnimator.setDuration(pressed ? 85 : 240);
            pressAnimator.setInterpolator(EASE_OUT);
            pressAnimator.addUpdateListener(an -> {
                press = (float) an.getAnimatedValue();
                final float s = 1f - press * (glass ? 0.08f : 0.10f);
                setScaleX(s);
                setScaleY(s);
                invalidate();
            });
            pressAnimator.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (pressAnimator != null) {
                pressAnimator.cancel();
                pressAnimator = null;
            }
            if (press != 0f) {
                press = 0f;
                setScaleX(1f);
                setScaleY(1f);
            }
        }

        public void setType(int type) {
            if (this.type != type) {
                this.type = type;
                invalidate();
            }
        }

        /** Without its own circle (inside a toolbar capsule). */
        public GlassButton plain() {
            glass = false;
            return this;
        }

        public void setInsetDp(float insetDp) {
            if (this.insetDp != insetDp) {
                this.insetDp = insetDp;
                invalidate();
            }
        }

        @Override
        public void setEnabled(boolean enabled) {
            super.setEnabled(enabled);
            if (!enabled && press != 0f) {
                if (pressAnimator != null) pressAnimator.cancel();
                press = 0f;
                setScaleX(1f);
                setScaleY(1f);
            }
            invalidate();
        }

        private Drawable resolveIcon(int tint) {
            if (iconDrawableType != type) {
                iconDrawableType = type;
                hasLastTint = false;
                final int resId = iconResFor(type);
                if (resId != 0) {
                    final Drawable raw = ContextCompat.getDrawable(getContext(), resId);
                    iconDrawable = raw != null ? raw.mutate() : null;
                } else {
                    iconDrawable = null;
                }
            }
            if (iconDrawable != null && (!hasLastTint || lastTintColor != tint)) {
                lastTintColor = tint;
                hasLastTint = true;
                iconDrawable.setColorFilter(new PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN));
            }
            return iconDrawable;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), h = getHeight();
            if (w <= 0f || h <= 0f) return;
            final float cx = w / 2f, cy = h / 2f;
            final boolean d = dark();
            if (glass) {
                final float rad = Math.min(w, h) / 2f - dpf2(insetDp);
                r.set(cx - rad, cy - rad, cx + rad, cy + rad);
                drawLiveOrFallbackGlass(canvas, r, rad, glassDrawable, isAttachedToWindow(), fill, rim, this, edgeBackdrop);
            }
            if (press > 0f) {
                pressPaint.setColor(Theme.multAlpha(d ? 0xFFFFFFFF : 0xFF000000, (d ? 0.16f : 0.10f) * press));
                final float pr = Math.min(w, h) / 2f - dpf2(glass ? insetDp : Math.max(1f, insetDp - 1f));
                canvas.drawCircle(cx, cy, pr, pressPaint);
            }
            final int tint = isEnabled() ? label() : (d ? 0x45FFFFFF : 0x40000000);
            final float iconDp = customIconSizeDp > 0f ? customIconSizeDp : iconSizeDpFor(type);
            final Drawable dr = resolveIcon(tint);
            if (dr != null) {
                final int size = Math.round(dpf2(iconDp));
                final int half = size / 2;
                final float ox = dpf2(iconOffsetXDpFor(type));
                final int icx = Math.round(cx + (type == FORWARD ? -ox : ox));
                final int icy = Math.round(cy);
                dr.setBounds(icx - half, icy - half, icx - half + size, icy - half + size);
                if (type == FORWARD) {
                    canvas.save();
                    canvas.scale(-1f, 1f, cx, cy);
                    dr.draw(canvas);
                    canvas.restore();
                } else {
                    dr.draw(canvas);
                }
                return;
            }
            glyph.setColor(tint);
            glyph.setStyle(Paint.Style.STROKE);
            if (type == RELOAD) {
                final float rad = dpf2(iconDp * 0.36f);
                final float sw = dpf2(1.65f);
                glyph.setStrokeWidth(sw);
                r.set(cx - rad, cy - rad + dpf2(0.4f), cx + rad, cy + rad + dpf2(0.4f));
                // Clockwise SF Symbols `arrow.clockwise`: starts near 3 o'clock (-10 deg), sweeps 315 deg to ~1 o'clock (-55 deg)
                canvas.drawArc(r, -10f, 315f, false, glyph);
                final double tipRad = Math.toRadians(-55.0);
                final float tx = r.centerX() + (float) (Math.cos(tipRad) * rad);
                final float ty = r.centerY() + (float) (Math.sin(tipRad) * rad);
                final float head = dpf2(iconDp * 0.21f);
                path.reset();
                path.moveTo(tx - head * 0.99f, ty + head * 0.12f);
                path.lineTo(tx, ty);
                path.lineTo(tx - head * 0.22f, ty - head * 0.97f);
                canvas.drawPath(path, glyph);
                return;
            }
            // Minimal fallback if a vector resource is ever unavailable
            glyph.setStrokeWidth(dpf2(2f));
            path.reset();
            final float a = dpf2(6.5f);
            canvas.drawLine(cx - a, cy - a, cx + a, cy + a, glyph);
            canvas.drawLine(cx + a, cy - a, cx - a, cy + a, glyph);
        }
    }

    /** Glass capsule behind any child layout (title pill, address bar, toolbar). */
    public static class GlassCapsule extends LinearLayout {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final Path clip = new Path();
        private @Nullable BlurredBackgroundDrawable glassDrawable;
        private @Nullable EdgeBackdrop edgeBackdrop;
        private float progress = -1f;
        private float progressAlpha = 0f;
        private ValueAnimator progressFadeAnimator;
        private float press;
        private ValueAnimator pressAnimator;
        private float insetDp = 4f;

        public GlassCapsule(Context context) {
            super(context);
            setWillNotDraw(false);
            setClipChildren(false);
            setClipToPadding(false);
            final int pad = dp(4);
            setPadding(pad, pad, pad, pad);
        }

        public void setInsetDp(float insetDp) {
            if (this.insetDp != insetDp) {
                this.insetDp = insetDp;
                invalidate();
            }
        }

        void setEdgeBackdrop(@Nullable EdgeBackdrop backdrop) {
            if (this.edgeBackdrop != backdrop) {
                this.edgeBackdrop = backdrop;
                invalidate();
            }
        }

        public void setGlassFactory(@Nullable BlurredBackgroundDrawableViewFactory factory,
                                    @Nullable BlurredBackgroundColorProvider provider) {
            if (glassDrawable != null) {
                glassDrawable.setCallback(null);
            }
            if (factory == null || provider == null) {
                glassDrawable = null;
                invalidate();
                return;
            }
            try {
                glassDrawable = factory.create(this, provider);
                if (glassDrawable != null) {
                    glassDrawable.setCallback(this);
                }
            } catch (Throwable ignore) {
                glassDrawable = null;
            }
            invalidate();
        }

        @Override
        protected boolean verifyDrawable(@NonNull Drawable who) {
            return who == glassDrawable || super.verifyDrawable(who);
        }

        @Override
        public void setPressed(boolean pressed) {
            final boolean was = isPressed();
            super.setPressed(pressed);
            if (was == pressed || !isClickable()) {
                return;
            }
            if (pressAnimator != null) pressAnimator.cancel();
            pressAnimator = ValueAnimator.ofFloat(press, pressed ? 1f : 0f);
            pressAnimator.setDuration(pressed ? 85 : 240);
            pressAnimator.setInterpolator(EASE_OUT);
            pressAnimator.addUpdateListener(a -> {
                press = (float) a.getAnimatedValue();
                final float s = 1f - press * 0.015f;
                setScaleX(s);
                setScaleY(s);
                invalidate();
            });
            pressAnimator.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (pressAnimator != null) {
                pressAnimator.cancel();
                pressAnimator = null;
            }
            if (progressFadeAnimator != null) {
                progressFadeAnimator.cancel();
                progressFadeAnimator = null;
            }
        }

        /** Loading progress drawn as a thin accent line along the bottom of the capsule; < 0 or >= 1 fades out smoothly. */
        public void setProgress(float progress) {
            if (progress >= 0f && progress < 1f) {
                if (progressFadeAnimator != null) {
                    progressFadeAnimator.cancel();
                    progressFadeAnimator = null;
                }
                this.progress = Math.max(0.05f, progress);
                this.progressAlpha = 1f;
                invalidate();
            } else if (this.progress >= 0f && progressAlpha > 0f) {
                this.progress = 1f;
                if (progressFadeAnimator == null) {
                    progressFadeAnimator = ValueAnimator.ofFloat(progressAlpha, 0f);
                    progressFadeAnimator.setStartDelay(90);
                    progressFadeAnimator.setDuration(220);
                    progressFadeAnimator.setInterpolator(EASE_OUT);
                    progressFadeAnimator.addUpdateListener(a -> {
                        progressAlpha = (float) a.getAnimatedValue();
                        if (progressAlpha <= 0f) {
                            this.progress = -1f;
                        }
                        invalidate();
                    });
                    progressFadeAnimator.start();
                }
                invalidate();
            } else {
                this.progress = -1f;
                this.progressAlpha = 0f;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float inset = dpf2(insetDp);
            if (getWidth() <= inset * 2f || getHeight() <= inset * 2f) {
                return;
            }
            r.set(inset, inset, getWidth() - inset, getHeight() - inset);
            final float rad = r.height() / 2f;
            drawLiveOrFallbackGlass(canvas, r, rad, glassDrawable, isAttachedToWindow(), fill, rim, this, edgeBackdrop);
            if (press > 0f) {
                pressPaint.setColor(Theme.multAlpha(label(), 0.10f * press));
                canvas.drawRoundRect(r, rad, rad, pressPaint);
            }
            if (progress >= 0f && progressAlpha > 0f) {
                final float barH = dpf2(2.4f);
                canvas.save();
                clip.reset();
                clip.addRoundRect(r, rad, rad, Path.Direction.CW);
                canvas.clipPath(clip);
                PROGRESS_TRACK_PAINT.setColor(Theme.multAlpha(label(), (dark() ? 0.14f : 0.08f) * progressAlpha));
                canvas.drawRect(r.left, r.bottom - barH, r.right, r.bottom, PROGRESS_TRACK_PAINT);
                progressPaint.setColor(Theme.multAlpha(IosColors.accent(), progressAlpha));
                canvas.drawRect(r.left, r.bottom - barH, r.left + r.width() * progress, r.bottom, progressPaint);
                canvas.restore();
            }
        }
    }

    public static TextView text(Context context, float size, android.graphics.Typeface tf, int color) {
        final TextView tv = new TextView(context);
        tv.setTypeface(tf);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        tv.setTextColor(color);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        tv.setGravity(Gravity.CENTER);
        return tv;
    }

    public static TextView title(Context context) {
        return text(context, 15, IosFonts.semibold(), label());
    }

    public static TextView subtitle(Context context) {
        return text(context, 12, IosFonts.regular(), secondary());
    }
}
