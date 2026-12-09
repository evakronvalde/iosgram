package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ios.IosColorTokens;
import org.telegram.ui.ios.IosColors;

/**
 * #71 L3/L4/L9 → #73 N3: the material of the glass (bottom bar, buttons, pills) — chosen in «iOS UI».
 * <ul>
 *   <li>{@link #BLUR} (default) — the look of the chat's context menu: a strongly blurred, saturated copy of what is
 *   under the surface plus the iOS contextMenu tint. Works on every device: the backdrop is a snapshot of the app
 *   window (PixelCopy), not the system cross-window blur that many OEMs switch off.</li>
 *   <li>{@link #GLASS} — the previous liquid-glass look (system blur-behind where it exists, a lighter fill).</li>
 *   <li>{@link #SOLID} — no transparency (iOS «Reduce Transparency»).</li>
 * </ul>
 */
public final class IosgramMaterial {

    private IosgramMaterial() {
    }

    public static final int BLUR = 0, GLASS = 1, SOLID = 2;
    private static final String KEY = "surface_material";

    /**
     * #73 N3: the choice is about the GLASS — the bottom bar, the round header buttons, the chat pills and capsules —
     * so it lives in the same switches the glass engine reads (LiteMode «размытие» / «жидкое стекло»): GLASS = both on
     * (the AGSL lens, Android 13+), BLUR = frosted blur without the lens, SOLID = no blur. Players, sheets and menus
     * always take the context-menu blur and don't depend on it.
     */
    public static int get() {
        try {
            if (!org.telegram.messenger.LiteMode.isEnabledSetting(org.telegram.messenger.LiteMode.FLAG_CHAT_BLUR)) return SOLID;
            if (glassSupported() && org.telegram.messenger.LiteMode.isEnabledSetting(org.telegram.messenger.LiteMode.FLAG_LIQUID_GLASS)) return GLASS;
        } catch (Throwable ignore) {
        }
        return BLUR;
    }

    public static boolean glassSupported() {
        return Build.VERSION.SDK_INT >= 33;
    }

    public static void set(int m) {
        int v = org.telegram.messenger.LiteMode.getValue(true);
        final int blur = org.telegram.messenger.LiteMode.FLAG_CHAT_BLUR, glass = org.telegram.messenger.LiteMode.FLAG_LIQUID_GLASS;
        if (m == SOLID) v &= ~(blur | glass);
        else if (m == GLASS) v |= blur | glass;
        else v = (v | blur) & ~glass;
        org.telegram.messenger.LiteMode.setAllFlags(v);
        try {
            org.telegram.utils.glass.GlassEngine.getCurrentGlassSettings();
        } catch (Throwable ignore) {
        }
        IosgramConfig.prefs().edit().putInt(KEY, m).apply();
    }

    public static boolean isBlur() {
        return get() == BLUR;
    }

    public static boolean isGlass() {
        return get() == GLASS;
    }

    public static boolean isSolid() {
        return get() == SOLID;
    }

    public static String name(int m) {
        switch (m) {
            case GLASS:
                return t("Жидкое стекло", "Liquid Glass");
            case SOLID:
                return t("Без прозрачности", "Solid");
            default:
                return t("Размытие", "Blur");
        }
    }

    public static String description(int m) {
        switch (m) {
            case GLASS:
                return t("Нижняя панель, круглые кнопки и плашки в чате — прозрачное стекло с преломлением по краям, как в iOS 26 (Android 13+).",
                    "The bottom bar, round buttons and chat pills are clear glass with refracting edges, as in iOS 26 (Android 13+).");
            case SOLID:
                return t("Нижняя панель, кнопки и плашки — плотные, без размытия (как «Понижение прозрачности» на iPhone). Экономит батарею.", "The bottom bar, buttons and pills are opaque, without blur (like «Reduce Transparency» on iPhone). Saves battery.");
            default:
                return t("Нижняя панель, кнопки и плашки — матовое размытие без эффекта линзы.", "The bottom bar, buttons and pills are frosted blur without the lens effect.");
        }
    }

    /** The tint over the blurred backdrop: the iOS contextMenu token, at most 68 % (as the chat menu). */
    public static int blurTint(boolean dark) {
        int c;
        try {
            c = IosColors.get(IosColorTokens.contextMenu_backgroundColor);
        } catch (Throwable e) {
            c = dark ? 0xC7252525 : 0xC7F9F9F9;
        }
        if (dark != (AndroidUtilities.computePerceivedBrightness(c | 0xFF000000) < 0.5f)) {
            c = dark ? 0xC7252525 : 0xC7F9F9F9;
        }
        return android.graphics.Color.alpha(c) > 0xAD ? (c & 0x00FFFFFF) | 0xAD000000 : c;
    }

    /** The tint while the backdrop isn't ready / can't be taken: dense enough to read on anything. */
    public static int fallbackTint(boolean dark) {
        return dark ? 0xEB1C1C1E : 0xEBF2F2F7;
    }

    public static int solid(boolean dark) {
        return dark ? 0xFF1C1C1E : 0xFFF2F2F7;
    }

    // ---- the backdrop -----------------------------------------------------------------------------------------------

    /** A blurred, downscaled snapshot of the app window, drawn under a surface in screen coordinates. */
    public static final class Backdrop {
        public final Bitmap bitmap;
        private final int screenW, screenH, originX, originY;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final int[] loc = new int[2];

        private Backdrop(Bitmap bitmap, int screenW, int screenH, int originX, int originY) {
            this.bitmap = bitmap;
            this.screenW = screenW;
            this.screenH = screenH;
            this.originX = originX;
            this.originY = originY;
            final ColorMatrix m = new ColorMatrix();
            m.setSaturation(1.9f); // iOS menus: the colours under the menu glow through
            paint.setColorFilter(new ColorMatrixColorFilter(m));
        }

        /**
         * Draws the part of the snapshot that is under {@code host}; the canvas must be in {@code host}'s coordinates.
         */
        public void draw(Canvas canvas, View host, float alpha) {
            if (bitmap == null || bitmap.isRecycled() || alpha <= 0) return;
            host.getLocationOnScreen(loc);
            canvas.save();
            canvas.translate(originX - loc[0], originY - loc[1]);
            canvas.scale(screenW / (float) bitmap.getWidth(), screenH / (float) bitmap.getHeight());
            paint.setAlpha((int) (255 * Math.min(1f, alpha)));
            canvas.drawBitmap(bitmap, 0, 0, paint);
            canvas.restore();
        }
        public void recycle() {
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
        }
    }

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final int WATCH_TAG_KEY = 0x7E005E19;

    /**
     * #76 Q10: a backdrop host that moves without redrawing (a sheet sliding in / dragged by translation) showed the
     * snapshot glued to the sheet — the blur looked like a see-through window. Redraw it whenever its screen
     * position changes.
     */
    public static void watchLocation(View host) {
        if (host == null) return;
        if (Boolean.TRUE.equals(host.getTag(WATCH_TAG_KEY))) return;
        host.setTag(WATCH_TAG_KEY, Boolean.TRUE);
        final int[] last = {Integer.MIN_VALUE, Integer.MIN_VALUE};
        final int[] tmp = new int[2];
        final android.view.ViewTreeObserver[] boundObserver = {null};
        final android.view.ViewTreeObserver.OnPreDrawListener preDraw = () -> {
            if (!isSolid() && host.isAttachedToWindow() && host.isShown()
                    && host.getWindowVisibility() == View.VISIBLE
                    && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
                host.getLocationOnScreen(tmp);
                if (tmp[0] != last[0] || tmp[1] != last[1]) {
                    last[0] = tmp[0];
                    last[1] = tmp[1];
                    host.invalidate();
                }
            }
            return true;
        };
        final Runnable detachObs = () -> {
            final android.view.ViewTreeObserver prev = boundObserver[0];
            boundObserver[0] = null;
            if (prev != null && prev.isAlive()) {
                prev.removeOnPreDrawListener(preDraw);
            }
            final android.view.ViewTreeObserver cur = host.getViewTreeObserver();
            if (cur != null && cur.isAlive()) {
                cur.removeOnPreDrawListener(preDraw);
            }
        };
        final Runnable attachObs = () -> {
            detachObs.run();
            final android.view.ViewTreeObserver cur = host.getViewTreeObserver();
            if (cur != null && cur.isAlive()) {
                cur.addOnPreDrawListener(preDraw);
                boundObserver[0] = cur;
            }
        };
        if (host.isAttachedToWindow()) {
            attachObs.run();
        }
        host.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                attachObs.run();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                detachObs.run();
            }
        });
    }

    private static boolean isPowerSaverActive(Activity activity) {
        try {
            android.os.PowerManager pm = (android.os.PowerManager) activity.getSystemService(android.content.Context.POWER_SERVICE);
            return pm != null && pm.isPowerSaveMode();
        } catch (Throwable ignore) {
            return false;
        }
    }

    public interface Callback {
        void onBackdrop(Backdrop backdrop);
    }

    private static final int SCALE = 6;

    /** Takes the snapshot of the activity window (async on Android 8+); the callback runs on the UI thread. */
    public static void capture(Activity activity, Callback callback) {
        capture(activity, 1f, callback);
    }

    /** #77 R3 + 32a (PERF-17/48): skips PixelCopy in SOLID/BatterySaver and blurs off the UI thread. */
    public static void capture(Activity activity, float strength, Callback callback) {
        if (activity == null || activity.getWindow() == null || isSolid() || isPowerSaverActive(activity)) {
            callback.onBackdrop(null);
            return;
        }
        final Window window = activity.getWindow();
        final View decor = window.getDecorView();
        final int w = decor.getWidth(), h = decor.getHeight();
        if (w <= 0 || h <= 0) {
            callback.onBackdrop(null);
            return;
        }
        final int[] origin = new int[2];
        decor.getLocationOnScreen(origin);
        final int bw = Math.max(1, w / SCALE), bh = Math.max(1, h / SCALE);
        final Bitmap bitmap;
        try {
            bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        } catch (Throwable e) {
            callback.onBackdrop(null);
            return;
        }
        final Runnable finish = () -> Utilities.globalQueue.postRunnable(() -> {
            try {
                final int r1 = Math.max(6, Math.round(bw / 22f * strength));
                final Bitmap blurred = blurBitmapGpuOrCpu(bitmap, r1 + (strength > 1.3f ? Math.max(4, Math.round(bw / 30f * strength)) : 0));
                final Backdrop bd = new Backdrop(blurred, w, h, origin[0], origin[1]);
                AndroidUtilities.runOnUIThread(() -> callback.onBackdrop(bd));
            } catch (Throwable e) {
                FileLog.e(e);
                if (!bitmap.isRecycled()) bitmap.recycle();
                AndroidUtilities.runOnUIThread(() -> callback.onBackdrop(null));
            }
        });
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                android.view.PixelCopy.request(window, bitmap, result -> {
                    if (result == android.view.PixelCopy.SUCCESS) {
                        finish.run();
                    } else if (drawFallback(decor, bitmap, w, h)) {
                        finish.run();
                    } else {
                        if (!bitmap.isRecycled()) bitmap.recycle();
                        callback.onBackdrop(null);
                    }
                }, MAIN_HANDLER);
                return;
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        if (drawFallback(decor, bitmap, w, h)) {
            finish.run();
        } else {
            if (!bitmap.isRecycled()) bitmap.recycle();
            callback.onBackdrop(null);
        }
    }

    private static boolean drawFallback(View decor, Bitmap bitmap, int w, int h) {
        try {
            final Canvas c = new Canvas(bitmap);
            c.drawColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            c.scale(bitmap.getWidth() / (float) w, bitmap.getHeight() / (float) h);
            decor.draw(c);
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    /** 32d UXP-05: GPU HardwareRenderer + RenderEffect blur on Android 12+ (API 31+) with CPU stackBlurBitmap fallback. */
    public static Bitmap blurBitmapGpuOrCpu(Bitmap src, int radius) {
        if (src == null || src.isRecycled() || radius <= 0) {
            return src;
        }
        if (Build.VERSION.SDK_INT >= 31) {
            android.media.ImageReader imageReader = null;
            android.graphics.HardwareRenderer renderer = null;
            try {
                final int w = src.getWidth();
                final int h = src.getHeight();
                if (w > 0 && h > 0) {
                    imageReader = android.media.ImageReader.newInstance(
                            w, h, android.graphics.PixelFormat.RGBA_8888, 1,
                            android.hardware.HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE | android.hardware.HardwareBuffer.USAGE_GPU_COLOR_OUTPUT);
                    final android.graphics.RenderNode node = new android.graphics.RenderNode("IosgramBlur");
                    node.setPosition(0, 0, w, h);
                    final float sigma = Math.max(1f, Math.min(80f, radius));
                    node.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                            sigma, sigma, android.graphics.Shader.TileMode.CLAMP));
                    final android.graphics.RecordingCanvas rc = node.beginRecording(w, h);
                    rc.drawBitmap(src, 0f, 0f, null);
                    node.endRecording();

                    renderer = new android.graphics.HardwareRenderer();
                    renderer.setSurface(imageReader.getSurface());
                    renderer.setContentRoot(node);
                    final int sync = renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw();
                    if ((sync & (android.graphics.HardwareRenderer.SYNC_CONTEXT_IS_STOPPED | android.graphics.HardwareRenderer.SYNC_LOST_SURFACE_REWARD_IF_FOUND)) == 0) {
                        final android.media.Image img = imageReader.acquireNextImage();
                        if (img != null) {
                            try {
                                final android.hardware.HardwareBuffer hb = img.getHardwareBuffer();
                                if (hb != null) {
                                    try {
                                        final Bitmap hw = Bitmap.wrapHardwareBuffer(hb, null);
                                        if (hw != null) {
                                            final Bitmap sw = hw.copy(Bitmap.Config.ARGB_8888, true);
                                            hw.recycle();
                                            if (sw != null) {
                                                src.recycle();
                                                return sw;
                                            }
                                        }
                                    } finally {
                                        hb.close();
                                    }
                                }
                            } finally {
                                img.close();
                            }
                        }
                    }
                }
            } catch (Throwable ignore) {
            } finally {
                if (renderer != null) {
                    try { renderer.destroy(); } catch (Throwable ignore) {}
                }
                if (imageReader != null) {
                    try { imageReader.close(); } catch (Throwable ignore) {}
                }
            }
        }
        Utilities.stackBlurBitmap(src, radius);
        return src;
    }
}
