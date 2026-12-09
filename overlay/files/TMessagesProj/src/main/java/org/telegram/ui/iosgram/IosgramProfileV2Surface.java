package org.telegram.ui.iosgram;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosGlass;
import org.telegram.ui.ios.IosShapes;

import java.util.ArrayList;
import java.util.List;

/**
 * Profile V2 (Telegram iOS 13.3, {@code PeerInfo/ProfileScreen}) native views.
 *
 * <p>The parts that draw themselves, ported from the iOS sources of the same names:
 * <ul>
 *   <li>{@link GlassCircleButton} — {@code ProfileActionButtonsView}: a 54 pt Liquid Glass circle, a 40 pt white icon
 *       box inside it and an 11 pt lowercase label 6 pt under it; the label and the circle are one tap target, a long
 *       press opens the button's menu. The prototype's own glass comes from this fork's {@link IosGlass} (fill, rim
 *       and legibility), so the circles read like the rest of the iOSgram UI.</li>
 *   <li>{@link MusicIsland} — {@code ProfileMusicIslandView}: a 24 pt glass capsule with three bars (the ▶ glyph
 *       12/8/4 while paused, the bass/beat/energy heights while playing, sprung at k 380 / c 30), "Title - Artist" at
 *       12 pt (semibold title, 65 % artist), the progress filling the whole capsule, tap to play/pause, horizontal drag
 *       to seek, long press for the playlist.</li>
 *   <li>{@link GiftOrbitView} — {@code ProfileGiftOrbitsView}/{@code ProfileOrbit}: six drops at most on two rings
 *       around the avatar (r 1.4–2.2× and 2.5–3.6× of the avatar radius), 32 pt glass bubbles holding the gifts'
 *       animated model frames, a slow cruise, a gentle hover/wiggle, the photo-open scatter and the scroll suck-in.</li>
 *   <li>{@link StoryRingDrawable} — {@code ProfileStoryRing}: the gradient ring around the avatar while this peer has
 *       unseen stories.</li>
 * </ul>
 */
public final class IosgramProfileV2Surface {

    private IosgramProfileV2Surface() {}

    static boolean isDark() {
        return Theme.isCurrentThemeDark();
    }

    /** The iOS glass fill of a bar key or a capsule (ProfileNavigationIconButton, GlassBackgroundView). */
    static int glassFill(int tint, boolean tinted) {
        if (tinted) {
            return ColorUtils.setAlphaComponent(tint, isDark() ? 0x5E : 0x66);
        }
        return IosGlass.legacyFill(IosGlass.Kind.UNTINTED, isDark(), 0);
    }

    /** The glass's rim, the 0.8 pt white line of the fork's glass (legacyRim). */
    static int glassRim(int fill) {
        return IosGlass.legacyRim(fill, isDark());
    }

    // -----------------------------------------------------------------------------------------------------------
    // GlassCircleButton — ProfileActionButtonsView
    // -----------------------------------------------------------------------------------------------------------

    /**
     * One of the header's glass circles: 54 pt, a 40 pt icon, the lowercase 11 pt label under it.
     * A column is {@code max(54, labelWidth)} wide; the caller lays the circles out from the layout's frames.
     */
    public static final class GlassCircleButton extends FrameLayout {

        public static final float LABEL_HEIGHT = 13f;
        private static final float LABEL_FONT = 11f;
        private static final float ICON_BOX = 40f;

        private final GlassCircleDrawable circle = new GlassCircleDrawable();
        private final TextView label;
        private final ImageView iconView;
        private final Paint pressedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private Drawable icon;
        private int iconTint = 0xFFFFFFFF;
        private int glassTint;
        private boolean tinted;
        private float overColorAmount;
        private String title = "";
        private boolean labelsShown = true;
        private float pressProgress;
        private ValueAnimator pressAnimator;

        public GlassCircleButton(Context context) {
            super(context);
            setWillNotDraw(false);
            setClipChildren(false);
            setClipToPadding(false);
            setClickable(true);
            setFocusable(true);

            iconView = new ImageView(context);
            iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iconView.setColorFilter(new PorterDuffColorFilter(iconTint, PorterDuff.Mode.SRC_IN));
            addView(iconView, layoutParamsDp(ICON_BOX, ICON_BOX, 0, 7, 0, 0));

            label = new TextView(context);
            label.setSingleLine(true);
            label.setGravity(android.view.Gravity.CENTER);
            label.setTextColor(0xFFFFFFFF);
            IosFonts.apply(label, LABEL_FONT, IosFonts.Weight.REGULAR);
            label.setAlpha(0.92f);
            addView(label, layoutParamsDp( LayoutParams.MATCH_PARENT, LABEL_HEIGHT, 0, 0, 0, 7 + ICON_BOX + 6));

            pressedPaint.setColor(0x33FFFFFF);
        }

        private static LayoutParams layoutParamsDp(int w, float h, float l, float t, float r, float b) {
            final LayoutParams lp = new LayoutParams(w, AndroidUtilities.dp(h));
            lp.leftMargin = AndroidUtilities.dp(l);
            lp.topMargin = AndroidUtilities.dp(t);
            lp.rightMargin = AndroidUtilities.dp(r);
            lp.bottomMargin = AndroidUtilities.dp(b);
            return lp;
        }

        /** The button's content: the icon resource (drawn white, tinted) and the label (lowercased by iOS). */
        public void setButton(int iconRes, @NonNull String title, @NonNull String contentDescription) {
            this.title = title;
            label.setText(title.toLowerCase());
            setIconResource(iconRes);
            setContentDescription(contentDescription);
        }

        public void setIconResource(int res) {
            if (res == 0) {
                icon = null;
                iconView.setImageDrawable(null);
                return;
            }
            try {
                icon = ContextCompat.getDrawable(getContext(), res);
                iconView.setImageDrawable(icon);
            } catch (Throwable ignore) {
                icon = null;
                iconView.setImageDrawable(null);
            }
        }

        /** The icon's line colour, kept for the tint filter when the ink changes. */
        public void setIconTint(int color) {
            iconTint = color;
            iconView.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
        }

        /** The ink of the circle and the label: white over a coloured profile or the photo, standard otherwise. */
        public void setInk(int color) {
            iconTint = color;
            iconView.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            label.setTextColor(color);
            circle.setInk(color);
            invalidate();
        }

        /** The glass's tint (a coloured profile: the colour under the circle at 0.55), or none. */
        public void setGlassTint(int color, boolean isTinted) {
            glassTint = color;
            tinted = isTinted;
            circle.setTint(color, isTinted);
            invalidate();
        }

        public void setOverColorAmount(float amount) {
            overColorAmount = Math.max(0f, Math.min(1f, amount));
            label.setAlpha(0.92f);
        }

        public void setLabelsShown(boolean shown) {
            labelsShown = shown;
            label.setVisibility(shown ? VISIBLE : GONE);
        }

        public boolean areLabelsShown() {
            return labelsShown;
        }

        /** The label's centre in the button's coordinates, for the caller's column measuring. */
        public float labelCenterY() {
            return AndroidUtilities.dpf2(7 + ICON_BOX + 6 + LABEL_HEIGHT / 2f);
        }

        public void setEnabledState(boolean enabled) {
            setEnabled(enabled);
            setAlpha(enabled ? 1f : 0.45f);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            final boolean handled = super.onTouchEvent(event);
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                animatePress(true);
            } else if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                animatePress(false);
            }
            return handled;
        }

        private void animatePress(boolean down) {
            if (pressAnimator != null) {
                pressAnimator.cancel();
            }
            pressAnimator = ValueAnimator.ofFloat(pressProgress, down ? 1f : 0f);
            pressAnimator.setDuration(down ? 90 : 180);
            pressAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            pressAnimator.addUpdateListener(a -> {
                pressProgress = (float) a.getAnimatedValue();
                final float scale = 1f - 0.06f * pressProgress;
                circle.setScale(scale);
                iconView.setScaleX(scale);
                iconView.setScaleY(scale);
                invalidate();
            });
            pressAnimator.start();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int width = Math.max(AndroidUtilities.dp(GlassCircleDrawable.SIZE), measureLabelWidth());
            final int height = AndroidUtilities.dp(7 + ICON_BOX + 6 + LABEL_HEIGHT + 4);
            setMeasuredDimension(width, height);
            final int childWidth = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY);
            for (int i = 0; i < getChildCount(); i++) {
                final View child = getChildAt(i);
                if (child == iconView) {
                    child.measure(MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(ICON_BOX), MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(ICON_BOX), MeasureSpec.EXACTLY));
                } else if (child == label) {
                    child.measure(childWidth, MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(LABEL_HEIGHT), MeasureSpec.EXACTLY));
                }
            }
        }

        private int measureLabelWidth() {
            final TextPaint paint = label.getPaint();
            if (paint == null) {
                return 0;
            }
            return (int) Math.ceil(paint.measureText(label.getText().toString())) + AndroidUtilities.dp(4);
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            final int w = right - left;
            final int circleSize = AndroidUtilities.dp(GlassCircleDrawable.SIZE);
            final int iconSize = AndroidUtilities.dp(ICON_BOX);
            final int iconLeft = (w - iconSize) / 2;
            final int iconTop = AndroidUtilities.dp(7);
            iconView.layout(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize);
            final int labelTop = AndroidUtilities.dp(7 + ICON_BOX + 6);
            label.layout(0, labelTop, w, labelTop + AndroidUtilities.dp(LABEL_HEIGHT));
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            final int w = getWidth();
            final int size = AndroidUtilities.dp(GlassCircleDrawable.SIZE);
            final int left = (w - size) / 2;
            final int top = AndroidUtilities.dp(7);
            circle.setBounds(left, top, left + size, top + size);
            circle.setTint(glassTint, tinted);
            circle.draw(canvas);
            if (pressProgress > 0f) {
                pressedPaint.setAlpha((int) (0x33 * pressProgress));
                canvas.drawCircle(left + size / 2f, top + size / 2f, size / 2f, pressedPaint);
            }
            super.dispatchDraw(canvas);
        }

        @Override
        public CharSequence getAccessibilityClassName() {
            return android.widget.Button.class.getName();
        }
    }

    /** The 54 pt Liquid Glass circle: the fill, the rim and the specular top edge of this fork's glass. */
    public static final class GlassCircleDrawable extends android.graphics.drawable.Drawable {
        public static final float SIZE = 54f;

        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint specPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint inkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final RectF inner = new RectF();
        private int tint;
        private boolean tinted;
        private int ink = 0xFFFFFFFF;
        private float scale = 1f;

        GlassCircleDrawable() {
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(AndroidUtilities.dpf2(0.8f));
            specPaint.setShader(null);
            inkPaint.setStyle(Paint.Style.STROKE);
        }

        void setTint(int color, boolean isTinted) {
            tint = color;
            tinted = isTinted;
            fillPaint.setColor(glassFill(color, isTinted));
            rimPaint.setColor(glassRim(fillPaint.getColor()));
            specPaint.setShader(new LinearGradient(0, 0, 0, 1, 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        }

        void setInk(int color) {
            ink = color;
            inkPaint.setColor(color);
        }

        void setScale(float s) {
            scale = s;
        }

        @Override
        public void setBounds(int left, int top, int right, int bottom) {
            super.setBounds(left, top, right, bottom);
            final float cx = (left + right) / 2f;
            final float cy = (top + bottom) / 2f;
            final float r = Math.min(right - left, bottom - top) / 2f * scale;
            rect.set(cx - r, cy - r, cx + r, cy + r);
            inner.set(rect);
            inner.inset(AndroidUtilities.dpf2(0.8f), AndroidUtilities.dpf2(0.8f));
            specPaint.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                    0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (rect.isEmpty()) {
                return;
            }
            canvas.drawCircle(rect.centerX(), rect.centerY(), rect.width() / 2f, fillPaint);
            // The specular sheen: white at the top edge fading to nothing at the middle.
            canvas.save();
            canvas.clipPath(circlePath(rect));
            canvas.drawRect(rect, specPaint);
            canvas.restore();
            canvas.drawCircle(rect.centerX(), rect.centerY(), inner.width() / 2f, rimPaint);
        }

        private static Path circlePath(RectF r) {
            final Path p = new Path();
            p.addCircle(r.centerX(), r.centerY(), r.width() / 2f, Path.Direction.CW);
            return p;
        }

        @Override
        public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(@Nullable android.graphics.ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    // -----------------------------------------------------------------------------------------------------------
    // MusicIsland — ProfileMusicIslandView
    // -----------------------------------------------------------------------------------------------------------

    /**
     * The music island: a 24 pt glass capsule under the status. Three bars on the left (the ▶ glyph while paused),
     * "Title - Artist" in 12 pt, the progress as a light fill across the capsule; tap plays or pauses, a horizontal drag
     * seeks, a long press opens the playlist.
     */
    public static final class MusicIsland extends View {

        public interface Listener {
            /** The capsule's tap: play or pause this peer's music (the caller starts it when nothing plays). */
            void onTap(boolean playing);

            /** A horizontal drag across the capsule: the fraction 0…1 to seek to, live while dragging and at the end. */
            void onSeek(float fraction, boolean committed);

            /** A long press: the playlist. */
            void onShowPlaylist();
        }

        private static final float HEIGHT = 24f;
        private static final float INSET = 14f;
        private static final float BARS_WIDTH = 8f;
        private static final float BARS_GAP = 8f;
        private static final float FONT = 12f;

        private final Paint glassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint clipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint artistPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF capsule = new RectF();
        private final Path capsulePath = new Path();
        private final float[] barHeights = {12f, 8f, 4f};
        private final float[] barVelocities = {0f, 0f, 0f};
        private final float[] barTargets = {12f, 8f, 4f};

        private final GestureDetector gestures;
        private final int touchSlop;
        private final int minFlingVelocity;

        private String title = "";
        private String artist = "";
        private boolean playing;
        private float progress;
        private float scrubProgress = -1f;
        private float scrubStartFraction;
        private float downX, downY;
        private boolean dragging;
        private boolean justScrubbed;
        private long lastFrameTime;
        private float barsPhase;
        private boolean barsRunning;
        private ValueAnimator barsAnimator;
        private Listener listener;
        private int tint;
        private boolean tinted;
        private int ink = 0xFFFFFFFF;

        public MusicIsland(Context context) {
            super(context);
            setClickable(true);
            setFocusable(true);
            IosFonts.apply(titlePaint, FONT, IosFonts.Weight.SEMIBOLD);
            IosFonts.apply(artistPaint, FONT, IosFonts.Weight.REGULAR);
            artistPaint.setAlpha(0xA6);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(AndroidUtilities.dpf2(0.8f));
            barPaint.setColor(0xFFFFFFFF);
            gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDown(MotionEvent e) {
                    return true;
                }

                @Override
                public void onLongPress(MotionEvent e) {
                    if (!dragging && listener != null) {
                        listener.onShowPlaylist();
                    }
                }

                @Override
                public boolean onSingleTapUp(MotionEvent e) {
                    if (justScrubbed) {
                        justScrubbed = false;
                        return true;
                    }
                    if (listener != null) {
                        performClick();
                        listener.onTap(playing);
                    }
                    return true;
                }
            });
            final ViewConfiguration configuration = ViewConfiguration.get(context);
            touchSlop = configuration.getScaledTouchSlop();
            minFlingVelocity = configuration.getScaledMinimumFlingVelocity();
            setContentDescription("music");
        }

        public void setListener(Listener l) {
            listener = l;
        }

        public void setStyle(int tintColor, boolean isTinted, int inkColor) {
            tint = tintColor;
            tinted = isTinted;
            ink = inkColor;
            glassPaint.setColor(glassFill(tint, tinted));
            rimPaint.setColor(glassRim(glassPaint.getColor()));
            titlePaint.setColor(ink);
            artistPaint.setColor(ColorUtils.setAlphaComponent(ink, 0xA6));
            fillPaint.setColor(ColorUtils.setAlphaComponent(ink, isDark() ? 0x2E : 0x33));
            barPaint.setColor(ink);
            invalidate();
        }

        /** The island's content; the caller has already resolved this peer's track. */
        public void setContent(String trackTitle, String trackArtist) {
            final boolean changed = !TextUtils.equals(title, trackTitle) || !TextUtils.equals(artist, trackArtist);
            title = trackTitle == null ? "" : trackTitle;
            artist = trackArtist == null ? "" : trackArtist;
            if (changed) {
                requestLayout();
                invalidate();
            }
        }

        public void setPlaying(boolean isPlaying) {
            if (playing != isPlaying) {
                keepBars();
                playing = isPlaying;
                barTargets();
                invalidate();
            }
        }

        public void setProgress(float fraction) {
            progress = Math.max(0f, Math.min(1f, fraction));
            if (scrubProgress < 0f) {
                invalidate();
            }
        }

        /** The music pulse of this peer's analysed track (ProfileMusicPulseSource): bass, beat, energy 0…1. */
        public void setPulse(double bass, double beat, double energy) {
            barTargets[0] = 4f + 8f * (float) bass;
            barTargets[1] = 4f + 8f * (float) Math.min(0.35 * energy + 0.8 * beat, 1.0);
            barTargets[2] = 4f + 8f * (float) (energy * (0.55 + 0.45 * Math.sin(Math.PI * barsPhase)));
            lastFrameTime = 0;
            ensureBarsRunning();
            if (!playing) {
                barTargets[0] = 12f;
                barTargets[1] = 8f;
                barTargets[2] = 4f;
            }
        }

        private void barTargets() {
            if (!playing) {
                barTargets[0] = 12f;
                barTargets[1] = 8f;
                barTargets[2] = 4f;
            }
            ensureBarsRunning();
        }

        private void keepBars() {
            System.arraycopy(barHeights, 0, barVelocities, 0, barVelocities.length);
        }

        /** The island's width for its content: the insets, the bars, their gap and the text (Music.swift:539-542). */
        public int measureWidth() {
            final String text = buildText();
            final float textWidth = titlePaint.measureText(title) + artistPaint.measureText(artist.length() > 0 ? " - " + artist : "");
            return (int) Math.ceil(AndroidUtilities.dpf2(INSET * 2 + BARS_WIDTH + BARS_GAP) + textWidth) + AndroidUtilities.dp(2);
        }

        private String buildText() {
            return artist.length() > 0 ? title + " - " + artist : title;
        }

        private void ensureBarsRunning() {
            if (barsAnimator != null && barsAnimator.isRunning()) {
                return;
            }
            barsAnimator = ValueAnimator.ofFloat(0f, 1f);
            barsAnimator.setDuration(4000);
            barsAnimator.setRepeatCount(ValueAnimator.INFINITE);
            barsAnimator.addUpdateListener(a -> stepBars());
            barsAnimator.start();
        }

        /** The springs (Music.swift:687-718): k 380, c 30, towards `profileMusicBarTargets`. */
        private void stepBars() {
            final long now = android.os.SystemClock.uptimeMillis();
            if (lastFrameTime == 0) {
                lastFrameTime = now;
            }
            float dt = (now - lastFrameTime) / 1000f;
            lastFrameTime = now;
            if (dt > 0.05f) {
                dt = 0.05f;
            }
            if (dt <= 0f) {
                return;
            }
            barsPhase += dt * 1.6;
            if (barsPhase > 2f) {
                barsPhase -= 2f;
            }
            final float k = 380f;
            final float c = 30f;
            boolean settled = true;
            for (int i = 0; i < 3; i++) {
                final float target = playing ? Math.max(2f, Math.min(12f, barTargets[i])) : (i == 0 ? 12f : i == 1 ? 8f : 4f);
                final float accel = (target - barHeights[i]) * k - barVelocities[i] * c;
                barVelocities[i] += accel * dt;
                barHeights[i] += barVelocities[i] * dt;
                if (Math.abs(target - barHeights[i]) > 0.05f || Math.abs(barVelocities[i]) > 0.05f) {
                    settled = false;
                }
            }
            if (settled && !playing) {
                lastFrameTime = 0;
            }
            invalidate();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            ensureBarsRunning();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (barsAnimator != null) {
                barsAnimator.cancel();
                barsAnimator = null;
            }
            lastFrameTime = 0;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = measureWidth();
            final int mode = MeasureSpec.getMode(widthMeasureSpec);
            if (mode == MeasureSpec.EXACTLY) {
                width = MeasureSpec.getSize(widthMeasureSpec);
            } else if (mode == MeasureSpec.AT_MOST) {
                width = Math.min(width, MeasureSpec.getSize(widthMeasureSpec));
            }
            setMeasuredDimension(width, AndroidUtilities.dp(HEIGHT));
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            gestures.onTouchEvent(event);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = event.getX();
                    downY = event.getY();
                    dragging = false;
                    scrubProgress = -1f;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (!dragging && Math.abs(event.getX() - downX) > touchSlop && Math.abs(event.getX() - downX) > Math.abs(event.getY() - downY)) {
                        dragging = true;
                        // The seek starts from where the finger came down (the prototype's drag translation).
                        scrubStartFraction = Math.max(0f, Math.min(1f, progress - (event.getX() - downX) / Math.max(1f, getWidth())));
                    }
                    if (dragging) {
                        final float fraction = scrubStartFraction + (event.getX() - downX) / Math.max(1f, getWidth());
                        scrubProgress = Math.max(0f, Math.min(1f, fraction));
                        if (listener != null) {
                            listener.onSeek(scrubProgress, false);
                        }
                        invalidate();
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (dragging) {
                        if (listener != null && scrubProgress >= 0f) {
                            listener.onSeek(scrubProgress, true);
                        }
                        dragging = false;
                        scrubProgress = -1f;
                        justScrubbed = true;
                        postDelayed(() -> justScrubbed = false, 260);
                    }
                    break;
                case MotionEvent.ACTION_CANCEL:
                    if (dragging) {
                        dragging = false;
                        scrubProgress = -1f;
                        justScrubbed = true;
                        postDelayed(() -> justScrubbed = false, 260);
                    }
                    break;
            }
            return true;
        }

        @Override
        public boolean performClick() {
            return super.performClick();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float h = getHeight();
            final float w = getWidth();
            capsule.set(0, 0, w, h);
            capsulePath.reset();
            final float radius = h / 2f;
            capsulePath.addRoundRect(capsule, radius, radius, Path.Direction.CW);

            canvas.drawPath(capsulePath, glassPaint);
            canvas.save();
            canvas.clipPath(capsulePath);
            final float fraction = scrubProgress >= 0f ? scrubProgress : progress;
            if (fraction > 0f) {
                final RectF fill = new RectF(0, 0, w * fraction, h);
                canvas.drawRect(fill, fillPaint);
            }
            // A white edge at the top, as the glass's specular line
            rimPaint.setColor(glassRim(glassPaint.getColor()));
            canvas.drawPath(capsulePath, rimPaint);
            canvas.restore();

            final float textX = AndroidUtilities.dpf2(INSET + BARS_WIDTH + BARS_GAP);
            final float centerY = h / 2f;
            for (int i = 0; i < 3; i++) {
                final float barHeight = AndroidUtilities.dpf2(barHeights[i]);
                final float x = AndroidUtilities.dpf2(INSET + i * (BARS_WIDTH / 3f) + BARS_WIDTH / 6f);
                final float halfBar = AndroidUtilities.dpf2(BARS_WIDTH / 6f);
                canvas.drawRoundRect(x - halfBar, centerY - barHeight / 2f, x + halfBar, centerY + barHeight / 2f,
                        AndroidUtilities.dpf2(1f), AndroidUtilities.dpf2(1f), barPaint);
            }

            final float textBaseline = centerY - (titlePaint.descent() + titlePaint.ascent()) / 2f;
            final float available = w - textX - AndroidUtilities.dpf2(INSET);
            float titleWidth = titlePaint.measureText(title);
            float artistWidth = artist.length() > 0 ? artistPaint.measureText(" - " + artist) : 0f;
            if (titleWidth + artistWidth > available) {
                final float scale = available / (titleWidth + artistWidth);
                canvas.save();
                canvas.scale(scale, 1f, textX, textBaseline);
                canvas.drawText(title, textX, textBaseline, titlePaint);
                canvas.drawText(" - " + artist, textX + titleWidth, textBaseline, artistPaint);
                canvas.restore();
            } else {
                canvas.drawText(title, textX, textBaseline, titlePaint);
                if (artist.length() > 0) {
                    canvas.drawText(" - " + artist, textX + titleWidth, textBaseline, artistPaint);
                }
            }
        }
    }

    // -----------------------------------------------------------------------------------------------------------
    // GiftOrbitView — ProfileGiftOrbitsView + ProfileOrbit
    // -----------------------------------------------------------------------------------------------------------

    /** A gift on the orbits: the bubble's centre in the page's coordinates, its radius and its bubble slot. */
    public static final class OrbitDrop {
        public String id = "";
        public ImageReceiver image;
        public long uniqueId;
        public float angle;
        public float speed;
        public float ringRadius;
        public float radiusPt = 16f;
        public boolean front = true;
        public float cx, cy;
        public float presence;
        public float presenceVelocity;
        public float hoverPhase;
        public float hoverPhaseVelocity;
        public float alpha = 1f;
        public float seed;
        public boolean leaving;
    }

    /**
     * The drops' orbits around the avatar (ProfileOrbit.swift, ProfileGiftOrbitsView.swift): at most six pinned
     * collectibles on two rings, cruise around the avatar, hover and wiggle at rest, fly off as the photo opens and are
     * sucked in with the scroll. One view for every drop; the bubbles are drawn with their own {@link ImageReceiver}.
     */
    public static final class GiftOrbitView extends View {

        public interface Callback {
            void onGiftClick(@NonNull OrbitDrop drop);
        }

        /** Six drops at most ({@code profileOrbitGifts}' limit is the server's pinned limit). */
        public static final int MAX_DROPS = 6;
        /** The drop's diameter, as the fork's earlier orbit port used (32 dp). */
        public static final float DROP_SIZE_PT = 32f;
        /** The rings: 1.4–2.2× and 2.5–3.6× of the avatar radius (ProfileOrbitGiftsSource/ProfileOrbit). */
        private static final float INNER_MIN = 1.40f, INNER_MAX = 2.20f;
        private static final float OUTER_MIN = 2.50f, OUTER_MAX = 3.60f;
        /** The cruise: a half turn in about nine seconds. */
        private static final float CRUISE_RADIANS_PER_SECOND = (float) (Math.PI / 9.0);

        private final ArrayList<OrbitDrop> drops = new ArrayList<>();
        private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RadialGradient[] shadowGradients = new RadialGradient[1];
        private final RectF avatarRect = new RectF();
        private final float[] pressedDown = new float[2];

        private Callback callback;
        private float avatarCenterX, avatarCenterY, avatarRadius;
        private float bandMinX, bandMaxX;
        private boolean clockRunning;
        private long lastFrame;
        private float time;
        /** The drops are interactive (no menu, no photo, no scroll: ProfileGiftOrbitsGates). */
        private boolean interactive = true;
        /** 0…1: the photo's scatter target. */
        private float scatter;
        /** 0…1: the suction. */
        private float suck;
        /** 0…1: the drops shown (edit, search, selection fade them). */
        private float shown = 1f;
        private boolean reduceMotion;
        private OrbitDrop pressed;
        private boolean dragging;
        private float lastTouchX, lastTouchY;
        private final int touchSlop;

        public GiftOrbitView(Context context) {
            super(context);
            setWillNotDraw(false);
            setClipChildren(false);
            bubblePaint.setColor(isDark() ? 0x3D1C1C1E : 0x40FFFFFF);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(AndroidUtilities.dpf2(0.8f));
            rimPaint.setColor(isDark() ? 0x33FFFFFF : 0x66FFFFFF);
            shadowPaint.setColor(0x33000000);
            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        }

        public void setCallback(Callback c) {
            callback = c;
        }

        /** The avatar's rest frame (pt, the page's coordinates) and the band the drops must stay in. */
        public void setAvatarGeometry(RectF avatar, float bandLeft, float bandRight) {
            avatarRect.set(avatar);
            avatarCenterX = avatar.centerX();
            avatarCenterY = avatar.centerY();
            avatarRadius = avatar.width() / 2f;
            bandMinX = bandLeft + DROP_SIZE_PT * 0.75f;
            bandMaxX = bandRight - DROP_SIZE_PT * 0.75f;
            layoutDrops();
            invalidate();
        }

        public boolean hasGifts() {
            return !drops.isEmpty();
        }

        public int getDropCount() {
            return drops.size();
        }

        /**
         * Binds the profile's pinned collectibles (ProfileOrbitGiftsSource): pinned unique gifts in pin order, without
         * the one worn as the emoji status, at most {@link #MAX_DROPS}.
         */
        public void bindGifts(List<OrbitDrop> next) {
            final ArrayList<OrbitDrop> kept = new ArrayList<>();
            for (OrbitDrop candidate : next) {
                if (kept.size() >= MAX_DROPS) {
                    break;
                }
                OrbitDrop existing = null;
                for (OrbitDrop drop : drops) {
                    if (TextUtils.equals(drop.id, candidate.id)) {
                        existing = drop;
                        break;
                    }
                }
                if (existing != null) {
                    existing.image = candidate.image;
                    existing.uniqueId = candidate.uniqueId;
                    kept.add(existing);
                } else {
                    candidate.seed = (float) (Math.abs(candidate.id.hashCode()) % 1000) / 1000f;
                    candidate.presence = 0f;
                    candidate.presenceVelocity = 0f;
                    candidate.angle = candidate.seed * (float) (Math.PI * 2.0);
                    kept.add(candidate);
                }
            }
            for (OrbitDrop drop : drops) {
                boolean stillThere = false;
                for (OrbitDrop keep : kept) {
                    if (keep == drop) {
                        stillThere = true;
                        break;
                    }
                }
                if (!stillThere) {
                    drop.leaving = true;
                }
            }
            drops.clear();
            drops.addAll(kept);
            assignRings();
            for (int i = 0; i < getChildCount(); i++) {
            }
            ensureClock();
            invalidate();
        }

        /**
         * The drops' seats (ProfileGiftOrbitsSource → the earlier orbit port's seeded scatter): each drop gets a ring
         * (the first half inner, the second outer), a speed (sign alternating, so the rings counter-rotate) and a
         * seeded angle; the two rings' drops are spread so neighbours never overlap.
         */
        private void assignRings() {
            final int count = drops.size();
            for (int i = 0; i < count; i++) {
                final OrbitDrop drop = drops.get(i);
                final boolean inner = i < (count + 1) / 2;
                drop.ringRadius = avatarRadius * (inner ? INNER_MIN + (INNER_MAX - INNER_MIN) * 0.5f
                        : OUTER_MIN + (OUTER_MAX - OUTER_MIN) * 0.5f);
                drop.speed = CRUISE_RADIANS_PER_SECOND * (inner ? 1f : -0.8f) * (0.9f + 0.2f * drop.seed);
                drop.front = drop.seed > 0.5f;
                drop.hoverPhase = drop.seed * 6.283f;
                drop.hoverPhaseVelocity = 0.6f + 0.5f * drop.seed;
            }
        }

        /** The view's say per frame (ProfileGiftOrbitsGates). */
        public void setGates(float shownFraction, float scatterTarget, float suckFraction, boolean interactive, boolean isGone, boolean reduceMotionFlag) {
            shown = shownFraction;
            scatter = scatterTarget;
            suck = suckFraction;
            this.interactive = interactive;
            reduceMotion = reduceMotionFlag;
            if (!isGone) {
                ensureClock();
            }
            invalidate();
        }

        private void layoutDrops() {
            for (OrbitDrop drop : drops) {
                drop.radiusPt = DROP_SIZE_PT / 2f;
            }
        }

        private void ensureClock() {
            if (!clockRunning && !reduceMotion) {
                clockRunning = true;
                lastFrame = 0;
                postInvalidateOnAnimation();
            }
        }

        private void step() {
            final long now = android.os.SystemClock.uptimeMillis();
            if (lastFrame == 0) {
                lastFrame = now;
            }
            float dt = (now - lastFrame) / 1000f;
            lastFrame = now;
            if (dt > 0.05f) {
                dt = 0.05f;
            }
            if (dt <= 0f) {
                return;
            }
            time += dt;
            final float centerX = avatarCenterX;
            final float centerY = avatarCenterY;
            for (int i = drops.size() - 1; i >= 0; i--) {
                final OrbitDrop drop = drops.get(i);
                drop.angle += drop.speed * dt;
                drop.hoverPhase += drop.hoverPhaseVelocity * dt;
                final float presenceTarget = drop.leaving ? 0f : 1f;
                final float k = 120f, c = 22f;
                final float accel = (presenceTarget - drop.presence) * k - drop.presenceVelocity * c;
                drop.presenceVelocity += accel * dt;
                drop.presence += drop.presenceVelocity * dt;
                if (drop.leaving && drop.presence <= 0.01f) {
                    drops.remove(i);
                    continue;
                }
                final float hover = (float) Math.sin(drop.hoverPhase) * AndroidUtilities.dpf2(1.6f);
                final float radius = drop.ringRadius + hover / Math.max(1f, AndroidUtilities.dpf2(1f));
                final float scatterDistance = scatter * (avatarRadius * 5f + drop.seed * 200f);
                final float scatterAngle = drop.angle + drop.seed * 3f;
                // The suction: the drops spiral in towards the island with the scroll (0.72 of the suction's run).
                final float sucked = suck * (1f - 0.55f * drop.seed);
                float x = centerX + (float) Math.cos(drop.angle) * (radius + scatterDistance);
                float y = centerY + (float) Math.sin(drop.angle) * (radius + scatterDistance);
                x = x + (centerX - x) * sucked + (float) Math.cos(scatterAngle) * scatter * 0f;
                y = y + (centerY - y) * sucked;
                final float minX = AndroidUtilities.dpf2(bandMinX);
                final float maxX = AndroidUtilities.dpf2(bandMaxX);
                drop.cx = Math.max(minX, Math.min(maxX, x));
                drop.cy = Math.max(AndroidUtilities.dpf2(DROP_SIZE_PT), y);
                drop.alpha = drop.presence * shown * (1f - Math.min(1f, scatter * 1.4f));
            }
            if (!drops.isEmpty()) {
                postInvalidateOnAnimation();
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!drops.isEmpty()) {
                ensureClock();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            releaseImages();
        }

        /** Releases the gifts' animated frames: the caller's profile is gone. */
        public void releaseImages() {
            clockRunning = false;
            lastFrame = 0;
            for (OrbitDrop drop : drops) {
                if (drop.image != null) {
                    drop.image.onDetachedFromWindow();
                }
            }
        }

        public void attachImages() {
            for (OrbitDrop drop : drops) {
                if (drop.image != null) {
                    drop.image.setParentView(this);
                    drop.image.onAttachedToWindow();
                }
            }
        }

        /** Where the photo's expansion is heading (the drops scatter at once on the way up, later on the way down). */
        public void setExpandRising(boolean rising) {
            expandRising = rising;
        }

        private boolean expandRising = true;
        private boolean drawnThisFrame;
        private boolean extraDrops;

        /** The drops behind the avatar. */
        public void drawBack(Canvas canvas) {
            stepIfNeeded();
            drawDropPass(canvas, true);
        }

        /** The drops in front of the avatar. */
        public void drawFront(Canvas canvas) {
            stepIfNeeded();
            drawDropPass(canvas, false);
        }

        private void stepIfNeeded() {
            if (reduceMotion) {
                return;
            }
            step();
        }

        private void drawDropPass(Canvas canvas, boolean back) {
            if (drops.isEmpty()) {
                return;
            }
            final float dropSize = AndroidUtilities.dpf2(DROP_SIZE_PT);
            final float half = dropSize / 2f;
            for (OrbitDrop drop : drops) {
                if (back == drop.front) {
                    continue;
                }
                if (drop.alpha <= 0.01f) {
                    continue;
                }
                final float x = drop.cx;
                final float y = drop.cy;
                final int save = canvas.saveLayerAlpha(x - half - AndroidUtilities.dp(2f), y - half - AndroidUtilities.dp(2f),
                        x + half + AndroidUtilities.dp(2f), y + half + AndroidUtilities.dp(2f), (int) (255 * Math.min(1f, drop.alpha)), Canvas.ALL_SAVE_FLAG);
                canvas.drawCircle(x, y, half + AndroidUtilities.dpf2(1.4f), shadowPaint);
                canvas.drawCircle(x, y, half, bubblePaint);
                if (drop.image != null) {
                    drop.image.setImageCoords(x - half, y - half, dropSize, dropSize);
                    drop.image.draw(canvas);
                }
                canvas.drawCircle(x, y, half - AndroidUtilities.dpf2(0.4f), rimPaint);
                canvas.restoreToCount(save);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (drops.isEmpty()) {
                return;
            }
            if (!reduceMotion) {
                step();
            } else {
                // Reduce Motion: the drops sit on their rings, no cruise, no hover (spec §7).
                for (OrbitDrop drop : drops) {
                    final float radius = drop.ringRadius;
                    drop.cx = (avatarCenterX + (float) Math.cos(drop.angle) * radius);
                    drop.cy = (avatarCenterY + (float) Math.sin(drop.angle) * radius);
                    drop.alpha = drop.presence * shown;
                }
            }
            final float dropSize = AndroidUtilities.dpf2(DROP_SIZE_PT);
            final float half = dropSize / 2f;
            // Back drops first, then the front ones, each deeper drop above the shallower (README: z ordering).
            for (int pass = 0; pass < 2; pass++) {
                for (OrbitDrop drop : drops) {
                    if ((pass == 0) == drop.front) {
                        continue;
                    }
                    if (drop.alpha <= 0.01f) {
                        continue;
                    }
                    final float x = drop.cx;
                    final float y = drop.cy;
                    final int save = canvas.saveLayerAlpha(x - half, y - half, x + half, y + half, (int) (255 * Math.min(1f, drop.alpha)), Canvas.ALL_SAVE_FLAG);
                    canvas.drawCircle(x, y, half + AndroidUtilities.dpf2(1.4f), shadowPaint);
                    canvas.drawCircle(x, y, half, bubblePaint);
                    if (drop.image != null) {
                        drop.image.setImageCoords(x - half, y - half, dropSize, dropSize);
                        drop.image.draw(canvas);
                    }
                    canvas.drawCircle(x, y, half - AndroidUtilities.dpf2(0.4f), rimPaint);
                    canvas.restoreToCount(save);
                }
            }
        }

        @Nullable
        private OrbitDrop dropAt(float x, float y) {
            final float half = AndroidUtilities.dpf2(DROP_SIZE_PT) / 2f;
            for (int i = drops.size() - 1; i >= 0; i--) {
                final OrbitDrop drop = drops.get(i);
                if (drop.alpha <= 0.3f) {
                    continue;
                }
                final float dx = x - drop.cx;
                final float dy = y - drop.cy;
                if (dx * dx + dy * dy <= half * half) {
                    return drop;
                }
            }
            return null;
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!interactive) {
                return false;
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pressed = dropAt(event.getX(), event.getY());
                    dragging = false;
                    lastTouchX = event.getX();
                    lastTouchY = event.getY();
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (pressed != null && !dragging && Math.abs(event.getX() - lastTouchX) > touchSlop) {
                        dragging = true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (pressed != null && !dragging && callback != null) {
                        callback.onGiftClick(pressed);
                    }
                    pressed = null;
                    break;
                case MotionEvent.ACTION_CANCEL:
                    pressed = null;
                    dragging = false;
                    break;
            }
            return pressed != null || super.onTouchEvent(event);
        }
    }

    // -----------------------------------------------------------------------------------------------------------
    // StoryRingDrawable — ProfileStoryRing
    // -----------------------------------------------------------------------------------------------------------

    /** The 3 pt gradient ring around the avatar while this peer has unseen stories. */
    public static final class StoryRingDrawable extends android.graphics.drawable.Drawable {
        private static final int[] COLORS = {0xFF34C7FE, 0xFF7E57FF, 0xFFFF3B8E};
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float stroke;
        private final RectF rect = new RectF();

        public StoryRingDrawable(float strokeWidthDp) {
            paint.setStyle(Paint.Style.STROKE);
            stroke = AndroidUtilities.dpf2(strokeWidthDp);
            paint.setStrokeWidth(stroke);
        }

        @Override
        public void setBounds(int left, int top, int right, int bottom) {
            super.setBounds(left, top, right, bottom);
            rect.set(left + stroke / 2f, top + stroke / 2f, right - stroke / 2f, bottom - stroke / 2f);
            paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom, COLORS, null, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            canvas.drawOval(rect, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(@Nullable android.graphics.ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    // -----------------------------------------------------------------------------------------------------------
    // InfoCard — ProfileInfoCardView
    // -----------------------------------------------------------------------------------------------------------

    /**
     * One rounded card of rows (F §2.9, {@code ProfileInfoCardView}): a 26 pt continuous-corner card holding
     * {@link InfoRow}s, each 64 pt for one line with an 0.66 pt separator, or taller for the two-line rows (the info
     * card's label over its value) — the row measures itself with its real text.
     */
    public static class InfoCard extends LinearLayout {

        public static final float CORNER_RADIUS = 26f;
        public static final float ONE_LINE_ROW_HEIGHT = 64f;
        public static final float HORIZONTAL_INSET = 16f;
        public static final float SEPARATOR_HEIGHT = 0.66f;

        private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path backgroundPath = new Path();
        private final RectF backgroundRect = new RectF();
        private int cardColor;
        private boolean colored;

        public InfoCard(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            setClipToPadding(false);
            cardColor = Theme.getColor(Theme.key_windowBackgroundWhite);
        }

        /** The card's fill: the theme's cell colour, or the backdrop under it darkened on a coloured page. */
        public void setCardColor(int color, boolean isColored) {
            cardColor = color;
            colored = isColored;
            invalidate();
        }

        public int getRowCount() {
            return getChildCount();
        }

        public int getRowHeights() {
            int sum = 0;
            for (int i = 0; i < getChildCount(); i++) {
                sum += getChildAt(i).getMeasuredHeight();
            }
            return sum;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float inset = 0f;
            backgroundRect.set(inset, inset, getWidth() - inset, getHeight() - inset);
            backgroundPath.reset();
            IosShapes.continuousRoundRect(backgroundPath, backgroundRect, AndroidUtilities.dpf2(CORNER_RADIUS));
            canvas.drawPath(backgroundPath, backgroundPaint);
            super.onDraw(canvas);
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            backgroundPaint.setColor(cardColor);
            super.dispatchDraw(canvas);
        }

        /** The row's separator: the hairline between two rows, inset by 16 pt. */
        public static final class Separator extends View {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private float insetPt = HORIZONTAL_INSET;
            private int color;

            public Separator(Context context) {
                super(context);
            }

            public void setSeparatorColor(int c) {
                color = c;
                invalidate();
            }

            public void setInsetPt(float inset) {
                insetPt = inset;
                invalidate();
            }

            @Override
            protected void onDraw(Canvas canvas) {
                paint.setColor(color);
                final float h = Math.max(1f, AndroidUtilities.dpf2(SEPARATOR_HEIGHT));
                canvas.drawRect(AndroidUtilities.dpf2(insetPt), getHeight() - h, getWidth(), getHeight(), paint);
            }
        }
    }
}
