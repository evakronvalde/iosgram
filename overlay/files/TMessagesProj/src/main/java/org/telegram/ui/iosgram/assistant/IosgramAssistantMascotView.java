package org.telegram.ui.iosgram.assistant;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Build;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import java.io.InputStream;
import java.lang.ref.SoftReference;

/**
 * Lightweight sprite-sheet animated mascot view for the {@code iOSgram} assistant cat.
 *
 * <p>Uses a single transparent 3x3 sprite sheet ({@code assets/assistant_cat_sheet.webp}) decoded
 * once off the UI thread and soft-cached across screens. Loops curated per-action frame subsets
 * (typing on phone, thinking with {@code ?}, sleeping with {@code ZZ}, cheering, holding a heart)
 * with zero allocations in {@link #onDraw(Canvas)} and strict lifecycle pausing when hidden,
 * paused, or detached.
 */
public final class IosgramAssistantMascotView extends View {

    public static final int MODE_TYPING = 0;
    public static final int MODE_THINK = 1;
    public static final int MODE_SLEEP = 2;
    public static final int MODE_HAPPY = 3;
    public static final int MODE_LOVE = 4;
    public static final int MODE_COZY = 5;
    public static final int MODE_WAITING = 6;

    private static final int COLS = 3;
    private static final int ROWS = 3;

    // Frame indices in the 3x3 sheet (left-to-right, top-to-bottom):
    // 0: phone alert, 1: phone wink, 2: phone jump+heart, 3: phone cozy+heart,
    // 4: sleeping ZZ, 5: lying ?, 6: cheering >D<, 7: hugging big heart, 8: sitting heart bubble
    private static final int[][] SEQUENCES = {
        {0, 1, 3, 1},       // MODE_TYPING
        {5, 5, 0, 5},       // MODE_THINK
        {4},                // MODE_SLEEP
        {6, 2, 6, 7},       // MODE_HAPPY
        {8, 7, 3, 7},       // MODE_LOVE
        {0, 1, 3, 8, 7, 3}, // MODE_COZY
        {8, 0, 8, 3}        // MODE_WAITING
    };

    private static final long[] INTERVALS_MS = {
        380L, // MODE_TYPING
        560L, // MODE_THINK
        900L, // MODE_SLEEP
        260L, // MODE_HAPPY
        760L, // MODE_LOVE
        780L, // MODE_COZY
        780L  // MODE_WAITING
    };

    private static volatile SoftReference<Bitmap> sheetCache = new SoftReference<>(null);

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();

    private Bitmap sheet;
    private int baseMode = MODE_COZY;
    private boolean cheering;
    private int stepIndex;
    private boolean attached;
    private boolean windowVisible = true;
    private boolean hostPaused;
    private boolean running;
    private AnimatorSet breathAnim;

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            final int mode = activeMode();
            final int[] seq = SEQUENCES[mode];
            if (seq.length > 1) {
                stepIndex = (stepIndex + 1) % seq.length;
                invalidate();
                postDelayed(this, INTERVALS_MS[mode]);
            }
        }
    };

    private final Runnable endCheerRunnable = () -> {
        cheering = false;
        stepIndex = 0;
        invalidate();
        syncAnimationState();
    };

    public IosgramAssistantMascotView(Context context) {
        this(context, MODE_COZY);
    }

    public IosgramAssistantMascotView(Context context, int mode) {
        super(context);
        this.baseMode = clampMode(mode);
        setOnClickListener(v -> cheerOnce());
        loadSheet();
    }

    private static int clampMode(int mode) {
        return (mode >= 0 && mode < SEQUENCES.length) ? mode : MODE_COZY;
    }

    private int activeMode() {
        return cheering ? MODE_HAPPY : baseMode;
    }

    public void setMode(int mode) {
        final int clamped = clampMode(mode);
        if (this.baseMode == clamped && !cheering) return;
        this.baseMode = clamped;
        if (!cheering) {
            this.stepIndex = 0;
            invalidate();
            syncAnimationState();
        }
    }

    /**
     * Briefly plays the happy cheering animation (e.g. on tap) and returns to the current mode.
     */
    public void cheerOnce() {
        removeCallbacks(endCheerRunnable);
        cheering = true;
        stepIndex = 0;
        invalidate();
        syncAnimationState();
        animate().cancel();
        setScaleX(0.92f);
        setScaleY(0.92f);
        animate().scaleX(1f).scaleY(1f).setDuration(220L).start();
        postDelayed(endCheerRunnable, 1250L);
    }

    public void pause() {
        hostPaused = true;
        syncAnimationState();
    }

    public void resume() {
        hostPaused = false;
        syncAnimationState();
    }

    private void loadSheet() {
        loadSheetAsync(getContext(), ready -> {
            if (ready == null || ready.isRecycled()) return;
            sheet = ready;
            invalidate();
            syncAnimationState();
        });
    }

    /**
     * Loads and soft-caches the 3x3 transparent cat mascot sprite sheet off the UI thread.
     */
    public static void loadSheetAsync(Context context, Utilities.Callback<Bitmap> callback) {
        if (callback == null) return;
        final Bitmap cached = sheetCache.get();
        if (cached != null && !cached.isRecycled()) {
            callback.run(cached);
            return;
        }
        final Context appCtx = context != null
            ? context.getApplicationContext()
            : ApplicationLoader.applicationContext;
        if (appCtx == null) return;
        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
            Bitmap bmp = sheetCache.get();
            if (bmp == null || bmp.isRecycled()) {
                try (InputStream is = appCtx.getAssets().open(IosgramAssistantConfig.CAT_SHEET_ASSET)) {
                    final BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                    opts.inScaled = false;
                    bmp = BitmapFactory.decodeStream(is, null, opts);
                } catch (Throwable t) {
                    FileLog.e("iosgram_assistant cat sheet load failed", t);
                }
                if (bmp != null) {
                    sheetCache = new SoftReference<>(bmp);
                }
            }
            if (bmp != null) {
                final Bitmap ready = bmp;
                AndroidUtilities.runOnUIThread(() -> {
                    if (!ready.isRecycled()) {
                        callback.run(ready);
                    }
                });
            }
        });
    }

    static void drawSheetFrame(Canvas canvas, Bitmap sheet, int frame,
                               int boxLeft, int boxTop, int boxW, int boxH,
                               Rect srcRect, Rect dstRect, Paint paint) {
        if (canvas == null || sheet == null || sheet.isRecycled() || boxW <= 0 || boxH <= 0) return;
        final int cellW = sheet.getWidth() / COLS;
        final int cellH = sheet.getHeight() / ROWS;
        if (cellW <= 0 || cellH <= 0) return;
        final int safeFrame = ((frame % (COLS * ROWS)) + (COLS * ROWS)) % (COLS * ROWS);
        final int col = safeFrame % COLS;
        final int row = safeFrame / COLS;
        srcRect.set(col * cellW + 1, row * cellH + 1, (col + 1) * cellW - 1, (row + 1) * cellH - 1);
        final float scale = Math.min(boxW / (float) cellW, boxH / (float) cellH);
        final int dw = Math.round(cellW * scale);
        final int dh = Math.round(cellH * scale);
        final int left = boxLeft + (boxW - dw) / 2;
        final int top = boxTop + (boxH - dh);
        dstRect.set(left, top, left + dw, top + dh);
        canvas.drawBitmap(sheet, srcRect, dstRect, paint);
    }

    /**
     * Lightweight, zero-allocation mascot sprite driver for embedding the looped cat animation
     * directly inside a non-ViewGroup native {@link View} such as {@code BotHelpCell}.
     */
    public static final class InlineMascot {
        private final View host;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Rect srcRect = new Rect();
        private final Rect dstRect = new Rect();
        private final Rect hitRect = new Rect();

        private Bitmap sheet;
        private boolean enabled;
        private boolean attached;
        private boolean windowVisible = true;
        private boolean cheering;
        private boolean running;
        private int stepIndex;
        private long cheerStartMs;
        private final int baseMode;

        private final Runnable tickRunnable = new Runnable() {
            @Override
            public void run() {
                if (!running) return;
                final int mode = cheering ? MODE_HAPPY : baseMode;
                final int[] seq = SEQUENCES[mode];
                if (seq.length > 1) {
                    stepIndex = (stepIndex + 1) % seq.length;
                    host.invalidate();
                    host.postDelayed(this, INTERVALS_MS[mode]);
                }
            }
        };

        private final Runnable endCheerRunnable = new Runnable() {
            @Override
            public void run() {
                cheering = false;
                stepIndex = 0;
                host.invalidate();
                sync();
            }
        };

        public InlineMascot(View host, int mode) {
            this.host = host;
            this.baseMode = clampMode(mode);
            this.attached = host != null && host.isAttachedToWindow();
            this.windowVisible = host == null || host.getWindowVisibility() == View.VISIBLE;
        }

        public void setEnabled(boolean value) {
            if (this.enabled == value) return;
            this.enabled = value;
            if (value) {
                if (sheet == null || sheet.isRecycled()) {
                    loadSheetAsync(host.getContext(), ready -> {
                        if (ready == null || ready.isRecycled()) return;
                        sheet = ready;
                        host.invalidate();
                        sync();
                    });
                }
                sync();
            } else {
                cheering = false;
                hitRect.setEmpty();
                host.removeCallbacks(endCheerRunnable);
                stop();
            }
        }

        public void onAttachedToWindow() {
            attached = true;
            windowVisible = host.getWindowVisibility() == View.VISIBLE;
            if (enabled && (sheet == null || sheet.isRecycled())) {
                loadSheetAsync(host.getContext(), ready -> {
                    if (ready == null || ready.isRecycled()) return;
                    sheet = ready;
                    host.invalidate();
                    sync();
                });
            }
            sync();
        }

        public void onDetachedFromWindow() {
            attached = false;
            cheering = false;
            host.removeCallbacks(endCheerRunnable);
            stop();
        }

        public void onVisibilityChanged() {
            sync();
        }

        public void onWindowVisibilityChanged(int visibility) {
            windowVisible = (visibility == View.VISIBLE);
            sync();
        }

        public boolean hitTest(float x, float y) {
            return enabled && !hitRect.isEmpty() && hitRect.contains((int) x, (int) y);
        }

        public void cheerOnce() {
            if (!enabled) return;
            host.removeCallbacks(endCheerRunnable);
            cheering = true;
            cheerStartMs = android.os.SystemClock.uptimeMillis();
            stepIndex = 0;
            host.invalidate();
            sync();
            host.postDelayed(endCheerRunnable, 1250L);
        }

        public void draw(Canvas canvas, int left, int top, int width, int height) {
            if (!enabled || width <= 0 || height <= 0) {
                hitRect.setEmpty();
                return;
            }
            hitRect.set(left, top, left + width, top + height);
            if (sheet == null || sheet.isRecycled()) return;
            final int mode = cheering ? MODE_HAPPY : baseMode;
            final int[] seq = SEQUENCES[mode];
            final int frame = seq[stepIndex % seq.length];
            float scale = 1f;
            if (cheering) {
                final long elapsed = android.os.SystemClock.uptimeMillis() - cheerStartMs;
                if (elapsed >= 0L && elapsed < 220L) {
                    final float t = elapsed / 220f;
                    scale = 0.90f + 0.14f * (float) Math.sin(t * Math.PI * 0.5f) - 0.04f * t * t;
                    host.postInvalidateOnAnimation();
                }
            }
            if (scale != 1f) {
                canvas.save();
                canvas.scale(scale, scale, left + width * 0.5f, top + height);
                drawSheetFrame(canvas, sheet, frame, left, top, width, height, srcRect, dstRect, paint);
                canvas.restore();
            } else {
                drawSheetFrame(canvas, sheet, frame, left, top, width, height, srcRect, dstRect, paint);
            }
        }

        private void sync() {
            final boolean shouldRun = enabled && attached && windowVisible
                && host.isShown() && sheet != null && !sheet.isRecycled();
            if (!shouldRun) {
                stop();
                return;
            }
            final int mode = cheering ? MODE_HAPPY : baseMode;
            final int[] seq = SEQUENCES[mode];
            if (seq.length > 1) {
                host.removeCallbacks(tickRunnable);
                running = true;
                host.postDelayed(tickRunnable, INTERVALS_MS[mode]);
            } else {
                stop();
            }
        }

        private void stop() {
            running = false;
            host.removeCallbacks(tickRunnable);
        }
    }

    private void syncAnimationState() {
        final boolean shouldRun = attached && windowVisible && !hostPaused
            && isShown() && sheet != null && !sheet.isRecycled();
        if (!shouldRun) {
            stopTick();
            stopBreath();
            return;
        }
        final int mode = activeMode();
        final int[] seq = SEQUENCES[mode];
        if (seq.length > 1) {
            stopBreath();
            removeCallbacks(tickRunnable);
            running = true;
            postDelayed(tickRunnable, INTERVALS_MS[mode]);
        } else {
            stopTick();
            if (mode == MODE_SLEEP) {
                startBreath();
            } else {
                stopBreath();
            }
        }
    }

    private void stopTick() {
        running = false;
        removeCallbacks(tickRunnable);
    }

    private void startBreath() {
        if (breathAnim == null) {
            setPivotY(getHeight() > 0 ? getHeight() : dp(48));
            final ObjectAnimator sy = ObjectAnimator.ofFloat(this, View.SCALE_Y, 1.0f, 0.935f);
            final ObjectAnimator ty = ObjectAnimator.ofFloat(this, View.TRANSLATION_Y, 0f, dp(1.5f));
            for (ObjectAnimator a : new ObjectAnimator[]{sy, ty}) {
                a.setDuration(1900L);
                a.setRepeatCount(ValueAnimator.INFINITE);
                a.setRepeatMode(ValueAnimator.REVERSE);
                a.setInterpolator(new AccelerateDecelerateInterpolator());
            }
            breathAnim = new AnimatorSet();
            breathAnim.playTogether(sy, ty);
        }
        if (Build.VERSION.SDK_INT >= 19 && breathAnim.isPaused()) {
            breathAnim.resume();
        } else if (!breathAnim.isStarted()) {
            breathAnim.start();
        }
    }

    private void stopBreath() {
        if (breathAnim != null) {
            if (Build.VERSION.SDK_INT >= 19 && breathAnim.isRunning()) {
                breathAnim.pause();
            } else if (breathAnim.isStarted()) {
                breathAnim.cancel();
            }
        }
        if (getScaleY() != 1f) setScaleY(1f);
        if (getTranslationY() != 0f) setTranslationY(0f);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        setPivotX(w * 0.5f);
        setPivotY(h);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        windowVisible = getWindowVisibility() == VISIBLE;
        if (sheet == null || sheet.isRecycled()) {
            loadSheet();
        } else {
            syncAnimationState();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        attached = false;
        removeCallbacks(endCheerRunnable);
        cheering = false;
        stopTick();
        if (breathAnim != null) {
            breathAnim.cancel();
            breathAnim = null;
        }
        animate().cancel();
        setScaleX(1f);
        setScaleY(1f);
        setTranslationY(0f);
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        syncAnimationState();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        windowVisible = (visibility == VISIBLE);
        syncAnimationState();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (sheet == null || sheet.isRecycled()) return;
        final int vw = getWidth() - getPaddingLeft() - getPaddingRight();
        final int vh = getHeight() - getPaddingTop() - getPaddingBottom();
        if (vw <= 0 || vh <= 0) return;

        final int cellW = sheet.getWidth() / COLS;
        final int cellH = sheet.getHeight() / ROWS;
        if (cellW <= 0 || cellH <= 0) return;

        final int[] seq = SEQUENCES[activeMode()];
        final int frame = seq[stepIndex % seq.length];
        final int col = frame % COLS;
        final int row = frame / COLS;
        // Inset by 1px to guard against bilinear bleed across sprite cell edges
        srcRect.set(col * cellW + 1, row * cellH + 1, (col + 1) * cellW - 1, (row + 1) * cellH - 1);

        final float scale = Math.min(vw / (float) cellW, vh / (float) cellH);
        final int dw = Math.round(cellW * scale);
        final int dh = Math.round(cellH * scale);
        final int left = getPaddingLeft() + (vw - dw) / 2;
        final int top = getPaddingTop() + (vh - dh);
        dstRect.set(left, top, left + dw, top + dh);

        canvas.drawBitmap(sheet, srcRect, dstRect, paint);
    }
}
