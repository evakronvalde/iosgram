package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;

import java.util.Locale;

/**
 * Hardware-decoded seamless looping video backdrop for iOSgram Wrapped.
 *
 * <p>Plays {@code R.raw.iosgram_wrapped_bg_dark} or {@code R.raw.iosgram_wrapped_bg_light}
 * (432x768 24fps H.264, muted, seamless 8s loop) inside a {@link TextureView} backed by
 * {@link MediaPlayer}, eliminating per-frame CPU/Canvas animation overhead.
 *
 * <p>A lightweight static gradient + soft aurora fallback paints immediately while the video
 * decoder warms up, if decoding fails on a device, and whenever {@link #draw(Canvas)} is
 * called for software glass-blur capture (since {@link TextureView} surfaces are hardware-only).
 * Scene/accent shifts are rendered via a cheap GPU-composited tint overlay; swipe parallax
 * simply translates the overscanned {@link TextureView} with zero redraws.
 */
public final class IosgramWrappedWinterView extends FrameLayout implements TextureView.SurfaceTextureListener {

    public static final String SCENE_HERO_FOREST = "hero_forest";
    public static final String SCENE_AIRY_CLOUDS = "airy_clouds";
    public static final String SCENE_FROST_CANVAS = "frost_canvas";
    public static final String SCENE_AURORA_NIGHT = "aurora_night";
    public static final String SCENE_LIGHT_FESTIVE = "light_festive";

    private static final float OVERSCAN_SCALE = 1.12f;

    private final TextureView textureView;
    private final TintOverlayView tintOverlay;

    private final Paint fallbackSkyPaint = new Paint(Paint.DITHER_FLAG);
    private final Paint fallbackGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint fallbackGlow2Paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Matrix videoMatrix = new Matrix();

    private MediaPlayer mediaPlayer;
    private Surface surface;
    private boolean surfaceReady;
    private boolean playerPrepared;
    private boolean playbackFailed;
    private boolean attached;
    private boolean darkMode = true;
    private boolean released;
    private int loadedRawResId;
    private int videoWidth = 432;
    private int videoHeight = 768;

    private String scene = SCENE_HERO_FOREST;
    private int accentColor = 0xFF82C6FF;
    private float parallaxOffset;
    private int cachedShaderW;
    private int cachedShaderH;
    private boolean shadersDirty = true;

    private Runnable onFrameRenderedListener;

    public IosgramWrappedWinterView(@NonNull Context context) {
        super(context);
        setWillNotDraw(false);
        setClipChildren(true);
        setClipToPadding(true);

        textureView = new TextureView(context);
        textureView.setOpaque(false);
        textureView.setAlpha(0f);
        textureView.setScaleX(OVERSCAN_SCALE);
        textureView.setScaleY(OVERSCAN_SCALE);
        textureView.setSurfaceTextureListener(this);
        addView(textureView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER));

        tintOverlay = new TintOverlayView(context);
        addView(tintOverlay, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        tintOverlay.update(darkMode, scene, accentColor);
    }

    public void setOnFrameRenderedListener(Runnable listener) {
        this.onFrameRenderedListener = listener;
        if (listener != null) {
            post(listener);
        }
    }

    public void setDarkMode(boolean dark) {
        if (this.darkMode == dark) return;
        this.darkMode = dark;
        this.shadersDirty = true;
        this.playbackFailed = false;
        tintOverlay.update(darkMode, scene, accentColor);
        invalidate();
        if (surfaceReady && attached && !released) {
            restartPlayer();
        }
        notifyGlass();
    }

    public boolean isDarkMode() {
        return darkMode;
    }

    public void setScene(String sceneName, int accent) {
        final String normalized = TextUtils.isEmpty(sceneName)
            ? SCENE_HERO_FOREST
            : sceneName.trim().toLowerCase(Locale.US);
        if (normalized.equals(this.scene) && this.accentColor == accent) return;
        this.scene = normalized;
        this.accentColor = accent;
        this.shadersDirty = true;
        tintOverlay.update(darkMode, scene, accentColor);
        invalidate();
        notifyGlass();
    }

    public void setParallaxOffset(float offset) {
        final float clamped = Math.max(-1.5f, Math.min(1.5f, offset));
        if (Math.abs(clamped - this.parallaxOffset) < 0.0005f) return;
        this.parallaxOffset = clamped;
        final float maxShift = getWidth() * (OVERSCAN_SCALE - 1f) * 0.42f;
        textureView.setTranslationX(clamped * maxShift);
    }

    public void release() {
        released = true;
        onFrameRenderedListener = null;
        releasePlayer();
        if (surface != null) {
            try {
                surface.release();
            } catch (Throwable ignore) {
            }
            surface = null;
        }
    }

    private int desiredRawResId() {
        return darkMode ? R.raw.iosgram_wrapped_bg_dark : R.raw.iosgram_wrapped_bg_light;
    }

    private void notifyGlass() {
        final Runnable r = onFrameRenderedListener;
        if (r != null) {
            post(r);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        released = false;
        if (surfaceReady && mediaPlayer == null && !playbackFailed) {
            restartPlayer();
        } else {
            resumePlayerIfReady();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        releasePlayer();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) {
            resumePlayerIfReady();
        } else {
            pausePlayerIfPlaying();
        }
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE && isShown()) {
            resumePlayerIfReady();
        } else {
            pausePlayerIfPlaying();
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        shadersDirty = true;
        applyCenterCropTransform(w, h);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        drawFallbackBackdrop(canvas, getWidth(), getHeight());
    }

    /**
     * Paints the lightweight static gradient + aurora + tint into any software/blur canvas
     * (TextureView does not render into software canvases).
     */
    @Override
    public void draw(@NonNull Canvas canvas) {
        if (!canvas.isHardwareAccelerated() || playbackFailed || !playerPrepared) {
            drawFallbackBackdrop(canvas, getWidth(), getHeight());
            tintOverlay.draw(canvas);
            return;
        }
        super.draw(canvas);
    }

    private void drawFallbackBackdrop(Canvas canvas, int w, int h) {
        if (w <= 0 || h <= 0) return;
        if (shadersDirty || w != cachedShaderW || h != cachedShaderH) {
            cachedShaderW = w;
            cachedShaderH = h;
            shadersDirty = false;
            final int[] colors = darkMode
                ? new int[]{0xFF050D1C, 0xFF0C1C34, 0xFF142E4C}
                : new int[]{0xFF9ABEE8, 0xFFC4DBF5, 0xFFE4EFFB};
            fallbackSkyPaint.setShader(new LinearGradient(
                0f, 0f, 0f, h, colors, new float[]{0f, 0.56f, 1f}, Shader.TileMode.CLAMP));

            final int r = Color.red(accentColor);
            final int g = Color.green(accentColor);
            final int b = Color.blue(accentColor);
            fallbackGlowPaint.setShader(new RadialGradient(
                w * 0.72f, h * 0.24f, Math.max(w, h) * 0.62f,
                Color.argb(darkMode ? 84 : 54, r, g, b), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            fallbackGlow2Paint.setShader(new RadialGradient(
                w * 0.22f, h * 0.42f, Math.max(w, h) * 0.58f,
                darkMode ? 0x424B42D8 : 0x30A8C8FF, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        }
        canvas.drawRect(0f, 0f, w, h, fallbackSkyPaint);
        canvas.drawRect(0f, 0f, w, h, fallbackGlowPaint);
        canvas.drawRect(0f, 0f, w, h, fallbackGlow2Paint);
    }

    private void applyCenterCropTransform(int viewW, int viewH) {
        if (viewW <= 0 || viewH <= 0 || videoWidth <= 0 || videoHeight <= 0) return;
        final float viewRatio = (float) viewW / viewH;
        final float videoRatio = (float) videoWidth / videoHeight;
        final float sx;
        final float sy;
        if (videoRatio > viewRatio) {
            sx = videoRatio / viewRatio;
            sy = 1f;
        } else {
            sx = 1f;
            sy = viewRatio / videoRatio;
        }
        videoMatrix.reset();
        videoMatrix.setScale(sx, sy, viewW * 0.5f, viewH * 0.5f);
        textureView.setTransform(videoMatrix);
    }

    private void restartPlayer() {
        releasePlayer();
        if (!surfaceReady || surface == null || !surface.isValid() || released || !attached) return;
        final int resId = desiredRawResId();
        loadedRawResId = resId;
        textureView.setAlpha(0f);
        AssetFileDescriptor afd = null;
        try {
            afd = getContext().getResources().openRawResourceFd(resId);
            if (afd == null) {
                playbackFailed = true;
                return;
            }
            final MediaPlayer mp = new MediaPlayer();
            mp.setSurface(surface);
            mp.setVolume(0f, 0f);
            mp.setLooping(true);
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            afd = null;
            mp.setOnVideoSizeChangedListener((p, width, height) -> {
                if (width > 0 && height > 0) {
                    videoWidth = width;
                    videoHeight = height;
                    applyCenterCropTransform(getWidth(), getHeight());
                }
            });
            mp.setOnPreparedListener(p -> {
                if (released || mediaPlayer != p || loadedRawResId != resId) {
                    try { p.release(); } catch (Throwable ignore) {}
                    return;
                }
                playerPrepared = true;
                applyCenterCropTransform(getWidth(), getHeight());
                try {
                    p.setLooping(true);
                    if (attached && getWindowVisibility() == VISIBLE) {
                        p.start();
                    }
                    textureView.animate().alpha(1f).setDuration(260).start();
                    invalidate();
                    notifyGlass();
                } catch (Throwable t) {
                    FileLog.e(t);
                    playbackFailed = true;
                    releasePlayer();
                    invalidate();
                }
            });
            mp.setOnInfoListener((p, what, extra) -> {
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START && mediaPlayer == p) {
                    textureView.setAlpha(1f);
                    invalidate();
                    return true;
                }
                return false;
            });
            mp.setOnErrorListener((p, what, extra) -> {
                playbackFailed = true;
                releasePlayer();
                invalidate();
                return true;
            });
            mediaPlayer = mp;
            mp.prepareAsync();
        } catch (Throwable t) {
            FileLog.e(t);
            playbackFailed = true;
            releasePlayer();
            invalidate();
        } finally {
            if (afd != null) {
                try { afd.close(); } catch (Throwable ignore) {}
            }
        }
    }

    private void resumePlayerIfReady() {
        final MediaPlayer mp = mediaPlayer;
        if (mp != null && playerPrepared && !released && attached) {
            try {
                if (!mp.isPlaying()) mp.start();
            } catch (Throwable ignore) {
            }
        }
    }

    private void pausePlayerIfPlaying() {
        final MediaPlayer mp = mediaPlayer;
        if (mp != null && playerPrepared) {
            try {
                if (mp.isPlaying()) mp.pause();
            } catch (Throwable ignore) {
            }
        }
    }

    private void releasePlayer() {
        playerPrepared = false;
        final MediaPlayer mp = mediaPlayer;
        mediaPlayer = null;
        if (mp != null) {
            try {
                mp.setOnPreparedListener(null);
                mp.setOnErrorListener(null);
                mp.setOnInfoListener(null);
                mp.setOnVideoSizeChangedListener(null);
                mp.setSurface(null);
                mp.reset();
                mp.release();
            } catch (Throwable ignore) {
            }
        }
        if (textureView != null) {
            textureView.animate().cancel();
            textureView.setAlpha(0f);
        }
    }

    @Override
    public void onSurfaceTextureAvailable(@NonNull SurfaceTexture st, int width, int height) {
        if (Build.VERSION.SDK_INT >= 21) {
            try { st.setDefaultBufferSize(videoWidth, videoHeight); } catch (Throwable ignore) {}
        }
        if (surface != null) {
            try { surface.release(); } catch (Throwable ignore) {}
        }
        surface = new Surface(st);
        surfaceReady = true;
        applyCenterCropTransform(width, height);
        if (attached && !released && !playbackFailed) {
            restartPlayer();
        }
    }

    @Override
    public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture st, int width, int height) {
        applyCenterCropTransform(width, height);
    }

    @Override
    public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture st) {
        surfaceReady = false;
        releasePlayer();
        if (surface != null) {
            try { surface.release(); } catch (Throwable ignore) {}
            surface = null;
        }
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(@NonNull SurfaceTexture st) {
        // Deliberately empty: avoid invalidating glass engine on every decoded frame.
    }

    private static final class TintOverlayView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final Paint washPaint = new Paint();
        private boolean dark = true;
        private String scene = SCENE_HERO_FOREST;
        private int accent = 0xFF82C6FF;
        private int lastW;
        private int lastH;
        private boolean dirty = true;

        TintOverlayView(Context context) {
            super(context);
            setWillNotDraw(false);
        }

        void update(boolean dark, String scene, int accent) {
            this.dark = dark;
            this.scene = scene != null ? scene : SCENE_HERO_FOREST;
            this.accent = accent;
            this.dirty = true;
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            dirty = true;
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final int w = getWidth();
            final int h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (dirty || w != lastW || h != lastH) {
                lastW = w;
                lastH = h;
                dirty = false;
                final int r = Color.red(accent);
                final int g = Color.green(accent);
                final int b = Color.blue(accent);
                final int peakAlpha;
                final float cx;
                final float cy;
                if (SCENE_AURORA_NIGHT.equals(scene)) {
                    peakAlpha = dark ? 76 : 44;
                    cx = 0.25f;
                    cy = 0.20f;
                    washPaint.setColor(dark ? 0x1A061022 : 0x120E2850);
                } else if (SCENE_LIGHT_FESTIVE.equals(scene)) {
                    peakAlpha = dark ? 64 : 42;
                    cx = 0.78f;
                    cy = 0.22f;
                    washPaint.setColor(dark ? 0x142A1B08 : 0x14FFF4DC);
                } else if (SCENE_FROST_CANVAS.equals(scene)) {
                    peakAlpha = dark ? 54 : 36;
                    cx = 0.50f;
                    cy = 0.18f;
                    washPaint.setColor(dark ? 0x14081D2E : 0x16EAF4FF);
                } else {
                    peakAlpha = dark ? 48 : 30;
                    cx = 0.52f;
                    cy = 0.28f;
                    washPaint.setColor(Color.TRANSPARENT);
                }
                paint.setShader(new RadialGradient(
                    w * cx, h * cy, Math.max(w, h) * 0.68f,
                    Color.argb(peakAlpha, r, g, b), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            }
            if (washPaint.getColor() != Color.TRANSPARENT) {
                canvas.drawRect(0f, 0f, w, h, washPaint);
            }
            canvas.drawRect(0f, 0f, w, h, paint);
        }
    }
}
