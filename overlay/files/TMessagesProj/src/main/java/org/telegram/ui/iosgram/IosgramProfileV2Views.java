package org.telegram.ui.iosgram;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.Spannable;
import android.text.TextUtils;
import android.text.style.ClickableSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LinkSpanDrawable;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosGlassForeground;
import org.telegram.ui.ios.IosShapes;

import java.util.ArrayList;
import java.util.List;

/**
 * Native Liquid Glass UI views for Telegram-iOS 13.3 Profile V2:
 * GlassNavButton, MusicIslandCapsuleView, BalanceCapsuleView, ActionButtonsRowView,
 * RoundedSectionCard, InfoFieldRowView, ActionCellRowView, PersonalChannelSectionView,
 * and VerificationFooterView.
 */
public final class IosgramProfileV2Views {

    public interface DividerInsetProvider {
        int getDividerLeftInsetPx();
    }

    private IosgramProfileV2Views() {
    }

    static void applyPressScale(View view, float minScale) {
        view.setOnTouchListener((v, ev) -> {
            int a = ev.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(minScale).scaleY(minScale).setDuration(110L)
                    .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(220L)
                    .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
            }
            return false;
        });
    }

    /**
     * Shared iOS 26 / Telegram iOS 13.3 Liquid Glass capsule & circle renderer:
     * frosted / tinted body + directional top-left specular rim (IosGlassForeground) + optional colored glint.
     */
    static void drawLiquidGlassShape(
        Canvas canvas,
        RectF bounds,
        float radiusPx,
        boolean isDark,
        float overColorAmount,
        int colorFill,
        int glintColor,
        Paint fillPaint
    ) {
        int plainFill = isDark ? 0xD6262629 : 0xEBFFFFFF;
        int tintedFill = colorFill != 0 ? colorFill : 0x7818181C;
        int fill = ColorUtils.blendARGB(plainFill, tintedFill, clamp01(overColorAmount));
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(fill);
        canvas.drawRoundRect(bounds, radiusPx, radiusPx, fillPaint);

        // Subtle inner top sheen
        int sheenAlpha = Math.round(lerp(isDark ? 18.0f : 95.0f, 36.0f, clamp01(overColorAmount)));
        fillPaint.setColor(Color.argb(sheenAlpha, 255, 255, 255));
        canvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.top + bounds.height() * 0.48f, radiusPx, radiusPx, fillPaint);

        // Optional colored glint cast by nearby 3D Liquid Glass gift drop
        if (Color.alpha(glintColor) > 4) {
            fillPaint.setStyle(Paint.Style.STROKE);
            fillPaint.setStrokeWidth(AndroidUtilities.dpf2(1.4f));
            fillPaint.setColor(glintColor);
            float inset = AndroidUtilities.dpf2(0.8f);
            canvas.drawRoundRect(
                bounds.left + inset, bounds.top + inset,
                bounds.right - inset, bounds.bottom - inset,
                Math.max(0.0f, radiusPx - inset), Math.max(0.0f, radiusPx - inset),
                fillPaint
            );
            fillPaint.setStyle(Paint.Style.FILL);
        }

        // Directional top-left specular Liquid Glass rim
        float[] rimRadii = new float[]{radiusPx, radiusPx, radiusPx, radiusPx};
        IosGlassForeground.drawRim(canvas, bounds.left, bounds.top, bounds.right, bounds.bottom, rimRadii,
                false, 0.8f, fill, isDark || overColorAmount > 0.45f, 1.0f);
    }

    // =========================================================================================
    // 1. TOP LIQUID GLASS NAVIGATION BUTTON (Back / QR / Post Story / Edit / Done)
    // =========================================================================================

    public static final class GlassNavButton extends FrameLayout {
        private final ImageView iconView;
        private final TextView textView;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private boolean isDark;
        private float overColorAmount;
        private boolean overLightPhoto;
        private int tintFillColor;
        private boolean accentPrimary;

        public GlassNavButton(Context context) {
            super(context);
            setWillNotDraw(false);
            setClipToPadding(false);

            iconView = new ImageView(context);
            iconView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            addView(iconView, LayoutHelper.createFrame(22, 22, Gravity.CENTER));

            textView = new TextView(context);
            textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16.0f);
            textView.setTypeface(IosFonts.semibold());
            textView.setSingleLine(true);
            textView.setGravity(Gravity.CENTER);
            textView.setVisibility(GONE);
            addView(textView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER, 14, 0, 14, 0));

            applyPressScale(this, 0.91f);
        }

        public void setIcon(int resId) {
            textView.setVisibility(GONE);
            iconView.setVisibility(VISIBLE);
            iconView.setImageResource(resId);
            setMinimumWidth(AndroidUtilities.dp(40.0f));
            updateForegroundColors();
        }

        public void setLabel(CharSequence text) {
            setLabel(text, false);
        }

        public void setLabel(CharSequence text, boolean primaryAccent) {
            this.accentPrimary = primaryAccent;
            iconView.setVisibility(GONE);
            textView.setVisibility(VISIBLE);
            textView.setText(text);
            updateForegroundColors();
        }

        public void setGlassAppearance(boolean isDark, boolean overColoredHeader, int buttonFillColor) {
            setGlassAppearance(isDark, overColoredHeader ? 1.0f : 0.0f, false, buttonFillColor);
        }

        public void setGlassAppearance(boolean isDark, float overColorAmount, boolean overLightPhoto, int buttonFillColor) {
            this.isDark = isDark;
            this.overColorAmount = clamp01(overColorAmount);
            this.overLightPhoto = overLightPhoto;
            this.tintFillColor = buttonFillColor;
            updateForegroundColors();
            invalidate();
        }

        private void updateForegroundColors() {
            int plainFg = accentPrimary ? IosColors.systemBlue(isDark) : IosColors.label(isDark);
            int overColorFg = overLightPhoto ? 0xFF1C1C1E : Color.WHITE;
            int fg = ColorUtils.blendARGB(plainFg, overColorFg, overColorAmount);
            textView.setTextColor(fg);
            iconView.setColorFilter(new PorterDuffColorFilter(fg, PorterDuff.Mode.SRC_IN));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int h = AndroidUtilities.dp(40.0f);
            if (textView.getVisibility() == VISIBLE) {
                super.onMeasure(
                    MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
                );
                int w = Math.max(AndroidUtilities.dp(62.0f), getMeasuredWidth());
                setMeasuredDimension(w, h);
            } else {
                int s = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY);
                super.onMeasure(s, s);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float inset = AndroidUtilities.dpf2(0.5f);
            rect.set(inset, inset, getWidth() - inset, getHeight() - inset);
            float r = rect.height() * 0.5f;
            int effectiveFill = overLightPhoto
                ? 0x78FFFFFF
                : tintFillColor;
            drawLiquidGlassShape(canvas, rect, r, isDark, overColorAmount, effectiveFill, 0, paint);
        }
    }

    // =========================================================================================
    // 2. PROFILE MUSIC ISLAND CAPSULE (ProfileMusicIslandView.swift)
    // =========================================================================================

    public static final class MusicIslandCapsuleView extends View {
        public interface Listener {
            void onTapTogglePlay();
            void onLongPressOpenPlaylist();
            void onScrubTo(float fraction);
        }

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final RectF pillRect = new RectF();
        private final RectF barRect = new RectF();

        private Listener listener;
        private IosgramProfileV2MusicEngine engine;
        private String fullLabel = "";
        private String ellipsizedLabel = "";
        private int lastEllipsizedAvailPx = -1;

        private boolean isDark;
        private float overColorAmount;
        private int headerFillColor;

        // Touch / scrub / long-press state (matching ProfileMusicIslandView.swift)
        private final int touchSlop;
        private float downX;
        private float downY;
        private boolean scrubbing;
        private boolean justScrubbed;
        private boolean longPressed;
        private int lastScrubTickBucket = -1;
        private final Runnable longPressRunnable = () -> {
            if (!scrubbing) {
                longPressed = true;
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                if (listener != null) {
                    listener.onLongPressOpenPlaylist();
                }
            }
        };

        public MusicIslandCapsuleView(Context context) {
            super(context);
            this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            textPaint.setTypeface(IosFonts.medium());
            textPaint.setTextSize(AndroidUtilities.dpf2(12.5f));
            barPaint.setStyle(Paint.Style.FILL);
        }

        public void setListener(Listener listener) {
            this.listener = listener;
        }

        public void setMusicEngine(IosgramProfileV2MusicEngine engine) {
            this.engine = engine;
        }

        public void setTrackState(String label, boolean playing, float progress) {
            String safe = label != null ? label : "";
            if (!TextUtils.equals(this.fullLabel, safe)) {
                this.fullLabel = safe;
                this.lastEllipsizedAvailPx = -1;
                requestLayout();
            }
            invalidate();
        }

        public void setAppearance(boolean isDark, boolean overColoredHeader, int fillColor) {
            setAppearance(isDark, overColoredHeader ? 1.0f : 0.0f, fillColor);
        }

        public void setAppearance(boolean isDark, float overColorAmount, int fillColor) {
            this.isDark = isDark;
            this.overColorAmount = clamp01(overColorAmount);
            this.headerFillColor = fillColor;
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int maxAllowed = Math.min(MeasureSpec.getSize(widthMeasureSpec) - AndroidUtilities.dp(40.0f), AndroidUtilities.dp(276.0f));
            maxAllowed = Math.max(AndroidUtilities.dp(96.0f), maxAllowed);
            float textW = textPaint.measureText(fullLabel);
            // 9dp left pad + 13dp bars + 6dp gap + textW + 10dp right pad
            int desiredW = Math.round(AndroidUtilities.dp(38.0f) + textW);
            int finalW = Math.min(maxAllowed, Math.max(AndroidUtilities.dp(92.0f), desiredW));
            int finalH = AndroidUtilities.dp(24.0f);
            setMeasuredDimension(finalW, finalH);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            float inset = AndroidUtilities.dpf2(0.5f);
            pillRect.set(inset, inset, w - inset, h - inset);
            float r = pillRect.height() * 0.5f;

            // 1. Liquid Glass pill base (header tint at 0.55 over colored backdrops)
            int fillTint = headerFillColor != 0 ? ColorUtils.setAlphaComponent(headerFillColor, 142) : 0x721C1C1E;
            drawLiquidGlassShape(canvas, pillRect, r, isDark, overColorAmount, fillTint, 0, paint);

            // 2. Smooth linear playhead progress fill clipped inside the capsule
            float prog = engine != null ? engine.getProgress() : 0.0f;
            if (prog > 0.002f) {
                int save = canvas.save();
                clipPath.reset();
                clipPath.addRoundRect(pillRect, r, r, Path.Direction.CW);
                canvas.clipPath(clipPath);
                int progCol = overColorAmount > 0.45f
                    ? 0x36FFFFFF
                    : ColorUtils.setAlphaComponent(IosColors.systemBlue(isDark), isDark ? 68 : 44);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(progCol);
                canvas.drawRect(pillRect.left, pillRect.top, pillRect.left + pillRect.width() * prog, pillRect.bottom, paint);
                canvas.restoreToCount(save);
            }

            // 3. Spring-driven 3-bar equalizer ([12, 8, 4]dp stepped bars at rest, live audio heights when playing)
            int fg = ColorUtils.blendARGB(
                isDark ? Color.WHITE : 0xFF1C1C1E,
                Color.WHITE,
                overColorAmount
            );
            int barCol = ColorUtils.blendARGB(
                IosColors.systemBlue(isDark),
                Color.WHITE,
                overColorAmount
            );
            barPaint.setColor(barCol);

            float barLeft = AndroidUtilities.dpf2(9.5f);
            float barW = AndroidUtilities.dpf2(2.5f);
            float barGap = AndroidUtilities.dpf2(2.0f);
            float cy = h * 0.5f;

            for (int i = 0; i < 3; i++) {
                float hDp = engine != null ? engine.getBarHeightDp(i) : (12.0f - i * 4.0f);
                float barH = Math.max(AndroidUtilities.dpf2(2.8f), AndroidUtilities.dpf2(hDp));
                float bx = barLeft + i * (barW + barGap);
                barRect.set(bx, cy - barH * 0.5f, bx + barW, cy + barH * 0.5f);
                canvas.drawRoundRect(barRect, barW * 0.5f, barW * 0.5f, barPaint);
            }

            // 4. Performer • Title label
            float textStartX = barLeft + 3.0f * barW + 2.0f * barGap + AndroidUtilities.dpf2(6.0f);
            int availPx = Math.max(0, Math.round(w - textStartX - AndroidUtilities.dpf2(10.0f)));
            if (availPx != lastEllipsizedAvailPx) {
                lastEllipsizedAvailPx = availPx;
                ellipsizedLabel = TextUtils.ellipsize(fullLabel, new android.text.TextPaint(textPaint), availPx, TextUtils.TruncateAt.END).toString();
            }
            textPaint.setColor(ColorUtils.setAlphaComponent(fg, 236));
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float baseline = cy - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(ellipsizedLabel, textStartX, baseline, textPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            float x = event.getX();
            float y = event.getY();

            if (action == MotionEvent.ACTION_DOWN) {
                downX = x;
                downY = y;
                scrubbing = false;
                justScrubbed = false;
                longPressed = false;
                lastScrubTickBucket = -1;
                animate().scaleX(0.95f).scaleY(0.95f).setDuration(110L)
                    .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
                postDelayed(longPressRunnable, 400L);
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                float dx = x - downX;
                float dy = y - downY;
                if (!scrubbing && !longPressed && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                    removeCallbacks(longPressRunnable);
                    scrubbing = true;
                    justScrubbed = true;
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                } else if (!scrubbing && Math.hypot(dx, dy) > touchSlop * 1.3f) {
                    removeCallbacks(longPressRunnable);
                }
                if (scrubbing && getWidth() > 0) {
                    float frac = clamp01(x / (float) getWidth());
                    int bucket = Math.round(frac * 20.0f);
                    if (bucket != lastScrubTickBucket) {
                        lastScrubTickBucket = bucket;
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    }
                    if (listener != null) {
                        listener.onScrubTo(frac);
                    }
                }
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                removeCallbacks(longPressRunnable);
                animate().scaleX(1.0f).scaleY(1.0f).setDuration(220L)
                    .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
                if (action == MotionEvent.ACTION_UP && !scrubbing && !justScrubbed && !longPressed) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    if (listener != null) {
                        listener.onTapTogglePlay();
                    }
                }
                scrubbing = false;
                return true;
            }
            return super.onTouchEvent(event);
        }
    }

    // =========================================================================================
    // 3. STARS / TON BALANCE CAPSULE (My Profile floating bottom-right pill)
    // =========================================================================================

    public static final class BalanceCapsuleView extends LinearLayout {
        private final TextView titleView;
        private final TextView subtitleView;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private boolean isDark;

        public BalanceCapsuleView(Context context) {
            super(context);
            setWillNotDraw(false);
            setOrientation(VERTICAL);
            setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            setPadding(AndroidUtilities.dp(14.0f), AndroidUtilities.dp(7.0f), AndroidUtilities.dp(14.0f), AndroidUtilities.dp(7.0f));

            titleView = new TextView(context);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.0f);
            titleView.setTypeface(IosFonts.semibold());
            titleView.setSingleLine(true);
            addView(titleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.END));

            subtitleView = new TextView(context);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.0f);
            subtitleView.setTypeface(IosFonts.regular());
            subtitleView.setSingleLine(true);
            addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.END));

            applyPressScale(this, 0.94f);
        }

        public void setBalanceText(CharSequence starsLine, CharSequence captionLine, boolean isDark) {
            this.isDark = isDark;
            titleView.setText(starsLine);
            titleView.setTextColor(IosColors.label(isDark));
            if (TextUtils.isEmpty(captionLine)) {
                subtitleView.setVisibility(GONE);
            } else {
                subtitleView.setVisibility(VISIBLE);
                subtitleView.setText(captionLine);
                subtitleView.setTextColor(IosColors.secondaryLabel(isDark));
            }
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float inset = AndroidUtilities.dpf2(0.5f);
            rect.set(inset, inset, getWidth() - inset, getHeight() - inset);
            drawLiquidGlassShape(canvas, rect, rect.height() * 0.5f, isDark, 0.0f, 0, 0, paint);
        }
    }

    // =========================================================================================
    // 4. 54DP LIQUID GLASS ACTION BUTTONS ROW (ProfileActionButtonsView.swift)
    // =========================================================================================

    public static final class ActionSpec {
        public final String id;
        public final int iconRes;
        public final String label;
        public final Runnable onClick;
        public final Runnable onLongClick;

        public ActionSpec(String id, int iconRes, String label, Runnable onClick, Runnable onLongClick) {
            this.id = id;
            this.iconRes = iconRes;
            this.label = label;
            this.onClick = onClick;
            this.onLongClick = onLongClick;
        }
    }

    public static final class ActionCircleColumnView extends LinearLayout {
        private final FrameLayout circleView;
        private final ImageView iconView;
        private final TextView labelView;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF circleRect = new RectF();
        private final int[] locScratch = new int[2];
        private final int[] hostLocScratch = new int[2];

        private String actionId;
        private boolean isDark;
        private float overColorAmount;
        private int fillColor;
        private Boolean lastMutedState;
        private IosgramProfileV2Effects.GiftOrbitsController giftOrbits;
        private View rootCoordinateHost;

        public ActionCircleColumnView(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            setClipChildren(false);
            setClipToPadding(false);

            circleView = new FrameLayout(context) {
                @Override
                protected void onDraw(Canvas canvas) {
                    float inset = AndroidUtilities.dpf2(0.5f);
                    circleRect.set(inset, inset, getWidth() - inset, getHeight() - inset);
                    int glint = 0;
                    if (giftOrbits != null && giftOrbits.hasActiveOrbits() && rootCoordinateHost != null) {
                        getLocationInWindow(locScratch);
                        rootCoordinateHost.getLocationInWindow(hostLocScratch);
                        float cx = (locScratch[0] - hostLocScratch[0]) + getWidth() * 0.5f;
                        float cy = (locScratch[1] - hostLocScratch[1]) + getHeight() * 0.5f;
                        glint = giftOrbits.sampleButtonGlintColor(cx, cy);
                    }
                    drawLiquidGlassShape(
                        canvas, circleRect, circleRect.width() * 0.5f,
                        isDark, overColorAmount, fillColor, glint, paint
                    );
                }
            };
            circleView.setWillNotDraw(false);

            iconView = new ImageView(context);
            iconView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            circleView.addView(iconView, LayoutHelper.createFrame(25, 25, Gravity.CENTER));
            addView(circleView, LayoutHelper.createLinear(54, 54, Gravity.CENTER_HORIZONTAL));

            labelView = new TextView(context);
            labelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.0f);
            labelView.setTypeface(IosFonts.medium());
            labelView.setSingleLine(true);
            labelView.setEllipsize(TextUtils.TruncateAt.END);
            labelView.setGravity(Gravity.CENTER);
            addView(labelView, LayoutHelper.createLinear(70, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 6, 0, 0));

            applyPressScale(this, 0.90f);
        }

        public String getActionId() {
            return actionId;
        }

        public View getCircleAnchorView() {
            return circleView;
        }

        public void setGiftGlintSource(IosgramProfileV2Effects.GiftOrbitsController orbits, View rootHost) {
            this.giftOrbits = orbits;
            this.rootCoordinateHost = rootHost;
        }

        public void bind(ActionSpec spec) {
            boolean sameAction = TextUtils.equals(this.actionId, spec.id);
            this.actionId = spec.id;

            // Animated bell transition when mute <-> unmute toggles (commit 70e1cc0a5)
            boolean isMuteAction = "mute".equals(spec.id);
            boolean nowMuted = spec.iconRes == R.drawable.ios_peer_info_buttonunmute;
            if (isMuteAction && sameAction && lastMutedState != null && lastMutedState != nowMuted) {
                animateBellTransition(spec.iconRes, nowMuted);
            } else {
                iconView.setImageResource(spec.iconRes);
            }
            if (isMuteAction) {
                lastMutedState = nowMuted;
            } else {
                lastMutedState = null;
            }

            labelView.setText(spec.label != null ? spec.label.toLowerCase(LocaleController.getInstance().getCurrentLocale()) : "");
            setOnClickListener(spec.onClick != null ? v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                spec.onClick.run();
            } : null);
            setOnLongClickListener(spec.onLongClick != null ? v -> {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                spec.onLongClick.run();
                return true;
            } : null);
            updateColors();
        }

        private void animateBellTransition(int nextIconRes, boolean nowMuted) {
            iconView.animate().cancel();
            iconView.setPivotX(iconView.getWidth() * 0.5f);
            iconView.setPivotY(iconView.getHeight() * 0.18f);
            float swing = nowMuted ? -16.0f : 18.0f;
            iconView.animate()
                .rotation(swing)
                .scaleX(0.84f)
                .scaleY(0.84f)
                .setDuration(105L)
                .withEndAction(() -> {
                    iconView.setImageResource(nextIconRes);
                    updateColors();
                    iconView.animate()
                        .rotation(0.0f)
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .setDuration(240L)
                        .setInterpolator(CubicBezierInterpolator.EASE_OUT_BACK)
                        .start();
                })
                .start();
        }

        public void updateAppearance(boolean isDark, boolean overColor, int fillColor) {
            updateAppearance(isDark, overColor ? 1.0f : 0.0f, fillColor);
        }

        public void updateAppearance(boolean isDark, float overColorAmount, int fillColor) {
            this.isDark = isDark;
            this.overColorAmount = clamp01(overColorAmount);
            this.fillColor = fillColor;
            updateColors();
            circleView.invalidate();
        }

        private void updateColors() {
            int plainFg = IosColors.systemBlue(isDark);
            int fg = ColorUtils.blendARGB(plainFg, Color.WHITE, overColorAmount);
            iconView.setColorFilter(new PorterDuffColorFilter(fg, PorterDuff.Mode.SRC_IN));
            labelView.setTextColor(fg);
        }
    }

    public static final class ActionButtonsRowView extends ViewGroupContainer {
        private final ArrayList<ActionCircleColumnView> columns = new ArrayList<>();
        private boolean isDark;
        private float overColorAmount;
        private int fillColor;
        private String highlightedActionId;
        private IosgramProfileV2Effects.GiftOrbitsController giftOrbits;
        private View rootCoordinateHost;

        public ActionButtonsRowView(Context context) {
            super(context);
            setClipChildren(false);
            setClipToPadding(false);
        }

        public void setGiftGlintSource(IosgramProfileV2Effects.GiftOrbitsController orbits, View rootHost) {
            this.giftOrbits = orbits;
            this.rootCoordinateHost = rootHost;
            for (int i = 0; i < columns.size(); i++) {
                columns.get(i).setGiftGlintSource(orbits, rootHost);
            }
        }

        public void setActions(List<ActionSpec> specs) {
            int n = specs != null ? Math.min(5, specs.size()) : 0;
            while (columns.size() > n) {
                ActionCircleColumnView removed = columns.remove(columns.size() - 1);
                removeView(removed);
            }
            while (columns.size() < n) {
                ActionCircleColumnView col = new ActionCircleColumnView(getContext());
                col.setGiftGlintSource(giftOrbits, rootCoordinateHost);
                columns.add(col);
                addView(col);
            }
            for (int i = 0; i < n; i++) {
                ActionCircleColumnView col = columns.get(i);
                col.bind(specs.get(i));
                col.updateAppearance(isDark, overColorAmount, fillColor);
            }
            requestLayout();
        }

        public void updateAppearance(boolean isDark, boolean overColor, int fillColor) {
            updateAppearance(isDark, overColor ? 1.0f : 0.0f, fillColor);
        }

        public void updateAppearance(boolean isDark, float overColorAmount, int fillColor) {
            this.isDark = isDark;
            this.overColorAmount = clamp01(overColorAmount);
            this.fillColor = fillColor;
            for (int i = 0; i < columns.size(); i++) {
                columns.get(i).updateAppearance(isDark, this.overColorAmount, fillColor);
            }
        }

        public void invalidateGlints() {
            for (int i = 0; i < columns.size(); i++) {
                columns.get(i).getCircleAnchorView().invalidate();
            }
        }

        /**
         * Port of ProfileActionButtonsView.setHighlighted:
         * dims sibling buttons to 0.30 alpha while an action button's context menu is open.
         */
        public void setHighlightedAction(String actionId) {
            this.highlightedActionId = actionId;
            for (int i = 0; i < columns.size(); i++) {
                ActionCircleColumnView col = columns.get(i);
                float targetAlpha = (actionId == null || TextUtils.equals(actionId, col.getActionId())) ? 1.0f : 0.30f;
                col.animate().alpha(targetAlpha).setDuration(180L).start();
            }
        }

        public View findButtonView(String id) {
            for (int i = 0; i < columns.size(); i++) {
                if (TextUtils.equals(columns.get(i).getActionId(), id)) {
                    return columns.get(i);
                }
            }
            return this;
        }

        /**
         * Exact ProfileHeaderLayout.swift spacing:
         * 54pt circle diameter, center-to-center pitch = 54 + (42 for <=3, 30 for 4, 21 for 5).
         */
        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int availW = MeasureSpec.getSize(widthMeasureSpec);
            int count = columns.size();
            if (count == 0) {
                setMeasuredDimension(availW, 0);
                return;
            }
            int colW = AndroidUtilities.dp(72.0f);
            int maxH = AndroidUtilities.dp(76.0f);
            for (int i = 0; i < count; i++) {
                ActionCircleColumnView col = columns.get(i);
                col.measure(
                    MeasureSpec.makeMeasureSpec(colW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(92.0f), MeasureSpec.AT_MOST)
                );
                maxH = Math.max(maxH, col.getMeasuredHeight());
            }
            setMeasuredDimension(availW, maxH);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int w = r - l;
            int count = columns.size();
            if (count == 0) {
                return;
            }
            float gapDp = count <= 3 ? 42.0f : (count == 4 ? 30.0f : 21.0f);
            float circleDp = 54.0f;
            float pitchPx = AndroidUtilities.dpf2(circleDp + gapDp);
            float maxPitch = (w - AndroidUtilities.dpf2(72.0f)) / Math.max(1, count - 1);
            if (count > 1) {
                pitchPx = Math.min(pitchPx, maxPitch);
            }
            float totalSpan = pitchPx * (count - 1);
            float firstCenterX = w * 0.5f - totalSpan * 0.5f;

            for (int i = 0; i < count; i++) {
                ActionCircleColumnView col = columns.get(i);
                int cw = col.getMeasuredWidth();
                int ch = col.getMeasuredHeight();
                int cx = Math.round(firstCenterX + i * pitchPx);
                col.layout(cx - cw / 2, 0, cx - cw / 2 + cw, ch);
            }
        }
    }

    private static abstract class ViewGroupContainer extends android.view.ViewGroup {
        ViewGroupContainer(Context context) {
            super(context);
        }
    }

    // =========================================================================================
    // 5. CONTINUOUS 26DP ROUNDED SECTION CARD (Fixes JADX return; divider bug + Club Dim)
    // =========================================================================================

    public static final class RoundedSectionCard extends LinearLayout {
        private final Path clipPath = new Path();
        private final RectF cardRect = new RectF();
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint clubDimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean isDark;
        private float clubDimAmount;

        public RoundedSectionCard(Context context, boolean isDark) {
            super(context);
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(Math.max(1.0f, AndroidUtilities.dpf2(0.5f)));
            updateTheme(isDark);
        }

        public void updateTheme(boolean isDark) {
            this.isDark = isDark;
            bgPaint.setColor(IosColors.secondarySystemGroupedBackground(isDark));
            strokePaint.setColor(isDark ? 0x22FFFFFF : 0x10000000);
            dividerPaint.setColor(IosColors.separator(isDark));
            invalidate();
        }

        public void setClubDimAmount(float clubAmount) {
            float d = clamp01(clubAmount);
            if (Math.abs(this.clubDimAmount - d) > 0.004f) {
                this.clubDimAmount = d;
                invalidate();
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            cardRect.set(0.0f, 0.0f, w, h);
            float r = AndroidUtilities.dp(IosShapes.CARD_CORNER_RADIUS_DP);
            clipPath.reset();
            clipPath.addRoundRect(cardRect, r, r, Path.Direction.CW);
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            float r = AndroidUtilities.dp(IosShapes.CARD_CORNER_RADIUS_DP);
            canvas.drawRoundRect(cardRect, r, r, bgPaint);

            int save = canvas.save();
            canvas.clipPath(clipPath);
            super.dispatchDraw(canvas);

            // Draw crisp 0.5dp hairline dividers between ALL visible rows (fixes JADX early-return bug!)
            float divH = Math.max(1.0f, AndroidUtilities.dpf2(0.5f));
            int childCount = getChildCount();
            for (int i = 0; i < childCount; i++) {
                View row = getChildAt(i);
                if (row.getVisibility() != VISIBLE) {
                    continue;
                }
                boolean hasVisibleBelow = false;
                for (int j = i + 1; j < childCount; j++) {
                    if (getChildAt(j).getVisibility() == VISIBLE) {
                        hasVisibleBelow = true;
                        break;
                    }
                }
                if (!hasVisibleBelow) {
                    break;
                }
                int leftInset = AndroidUtilities.dp(16.0f);
                if (row instanceof DividerInsetProvider) {
                    leftInset = ((DividerInsetProvider) row).getDividerLeftInsetPx();
                }
                float y = row.getBottom();
                canvas.drawRect(leftInset, y - divH, getWidth(), y, dividerPaint);
            }

            if (clubDimAmount > 0.01f && !isDark) {
                clubDimPaint.setColor(Color.argb(Math.round(clubDimAmount * 28.0f), 0, 0, 0));
                canvas.drawRect(cardRect, clubDimPaint);
            }
            canvas.restoreToCount(save);

            float halfStroke = strokePaint.getStrokeWidth() * 0.5f;
            canvas.drawRoundRect(
                halfStroke, halfStroke,
                getWidth() - halfStroke, getHeight() - halfStroke,
                r, r, strokePaint
            );
        }
    }

    // =========================================================================================
    // 6. STACKED INFO FIELD ROW (mobile / username / bio / birthday / note)
    // =========================================================================================

    public static final class InfoFieldRowView extends FrameLayout implements DividerInsetProvider {
        private final LinearLayout textColumn;
        private final TextView captionView;
        private final LinkSpanDrawable.LinksTextView valueView;
        private final TextView extraLineView;
        private final ImageView endActionIcon;

        public InfoFieldRowView(Context context, boolean isDark) {
            super(context);
            setMinimumHeight(AndroidUtilities.dp(58.0f));
            setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(10.0f));

            textColumn = new LinearLayout(context);
            textColumn.setOrientation(LinearLayout.VERTICAL);
            addView(textColumn, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL));

            captionView = new TextView(context);
            captionView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.0f);
            captionView.setTypeface(IosFonts.regular());
            captionView.setSingleLine(true);
            textColumn.addView(captionView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            valueView = new LinkSpanDrawable.LinksTextView(context) {
                @Override
                public boolean onTouchEvent(MotionEvent event) {
                    CharSequence t = getText();
                    if (t instanceof Spannable && getLayout() != null) {
                        int act = event.getActionMasked();
                        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_UP) {
                            int x = (int) event.getX() - getTotalPaddingLeft() + getScrollX();
                            int y = (int) event.getY() - getTotalPaddingTop() + getScrollY();
                            Layout layout = getLayout();
                            int line = layout.getLineForVertical(y);
                            int off = layout.getOffsetForHorizontal(line, x);
                            ClickableSpan[] spans = ((Spannable) t).getSpans(off, off, ClickableSpan.class);
                            if (spans != null && spans.length > 0) {
                                return super.onTouchEvent(event);
                            }
                        }
                    }
                    return false;
                }
            };
            valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17.0f);
            valueView.setTypeface(IosFonts.regular());
            valueView.setLineSpacing(AndroidUtilities.dpf2(2.0f), 1.0f);
            textColumn.addView(valueView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

            extraLineView = new TextView(context);
            extraLineView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.0f);
            extraLineView.setTypeface(IosFonts.regular());
            extraLineView.setVisibility(GONE);
            textColumn.addView(extraLineView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

            endActionIcon = new ImageView(context);
            endActionIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            endActionIcon.setVisibility(GONE);
            addView(endActionIcon, LayoutHelper.createFrame(34, 34, Gravity.END | Gravity.CENTER_VERTICAL));

            updateTheme(isDark, false);
        }

        public void bind(CharSequence caption, CharSequence value, boolean accentValue, boolean isDark) {
            bind(caption, value, null, accentValue, isDark, 0, null);
        }

        public void bind(
            CharSequence caption,
            CharSequence value,
            CharSequence extraLine,
            boolean accentValue,
            boolean isDark,
            int endIconRes,
            Runnable onEndIconClick
        ) {
            captionView.setText(caption != null ? caption.toString().toLowerCase(LocaleController.getInstance().getCurrentLocale()) : "");
            valueView.setText(value);
            if (TextUtils.isEmpty(extraLine)) {
                extraLineView.setVisibility(GONE);
            } else {
                extraLineView.setVisibility(VISIBLE);
                extraLineView.setText(extraLine);
            }
            if (endIconRes != 0 && onEndIconClick != null) {
                endActionIcon.setVisibility(VISIBLE);
                endActionIcon.setImageResource(endIconRes);
                endActionIcon.setColorFilter(new PorterDuffColorFilter(IosColors.systemBlue(isDark), PorterDuff.Mode.SRC_IN));
                endActionIcon.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    onEndIconClick.run();
                });
                ((FrameLayout.LayoutParams) textColumn.getLayoutParams()).rightMargin = AndroidUtilities.dp(38.0f);
            } else {
                endActionIcon.setVisibility(GONE);
                endActionIcon.setOnClickListener(null);
                ((FrameLayout.LayoutParams) textColumn.getLayoutParams()).rightMargin = 0;
            }
            updateTheme(isDark, accentValue);
        }

        public LinkSpanDrawable.LinksTextView getValueView() {
            return valueView;
        }

        public void updateTheme(boolean isDark, boolean accentValue) {
            captionView.setTextColor(IosColors.secondaryLabel(isDark));
            valueView.setTextColor(accentValue ? IosColors.systemBlue(isDark) : IosColors.label(isDark));
            valueView.setLinkTextColor(IosColors.systemBlue(isDark));
            extraLineView.setTextColor(IosColors.secondaryLabel(isDark));
        }

        @Override
        public int getDividerLeftInsetPx() {
            return AndroidUtilities.dp(16.0f);
        }
    }

    // =========================================================================================
    // 7. ICON + LABEL + VALUE + CHEVRON ACTION CELL ROW
    // =========================================================================================

    public static final class ActionCellRowView extends FrameLayout implements DividerInsetProvider {
        private final ImageView iconView;
        private final TextView titleView;
        private final TextView valueView;
        private final ImageView chevronView;
        private int iconResId;

        public ActionCellRowView(Context context, boolean isDark) {
            super(context);
            setMinimumHeight(AndroidUtilities.dp(50.0f));
            setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(14.0f), 0);

            iconView = new ImageView(context);
            iconView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            addView(iconView, LayoutHelper.createFrame(24, 24, Gravity.START | Gravity.CENTER_VERTICAL));

            titleView = new TextView(context);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17.0f);
            titleView.setTypeface(IosFonts.regular());
            titleView.setSingleLine(true);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            addView(titleView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL, 38, 0, 96, 0));

            LinearLayout rightBox = new LinearLayout(context);
            rightBox.setOrientation(LinearLayout.HORIZONTAL);
            rightBox.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            addView(rightBox, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, Gravity.END | Gravity.CENTER_VERTICAL));

            valueView = new TextView(context);
            valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17.0f);
            valueView.setTypeface(IosFonts.regular());
            valueView.setSingleLine(true);
            rightBox.addView(valueView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));

            chevronView = new ImageView(context);
            chevronView.setImageResource(R.drawable.msg_arrowright);
            chevronView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            rightBox.addView(chevronView, LayoutHelper.createLinear(14, 14));
        }

        public void bind(
            int iconRes,
            CharSequence title,
            CharSequence rightValue,
            boolean accentTitle,
            boolean destructive,
            boolean showChevron,
            boolean isDark
        ) {
            this.iconResId = iconRes;
            if (iconRes != 0) {
                iconView.setVisibility(VISIBLE);
                iconView.setImageResource(iconRes);
                ((FrameLayout.LayoutParams) titleView.getLayoutParams()).leftMargin = AndroidUtilities.dp(38.0f);
            } else {
                iconView.setVisibility(GONE);
                ((FrameLayout.LayoutParams) titleView.getLayoutParams()).leftMargin = 0;
            }
            titleView.setText(title);
            if (TextUtils.isEmpty(rightValue)) {
                valueView.setVisibility(GONE);
            } else {
                valueView.setVisibility(VISIBLE);
                valueView.setText(rightValue);
            }
            chevronView.setVisibility(showChevron ? VISIBLE : GONE);

            int mainColor = destructive
                ? IosColors.systemRed(isDark)
                : (accentTitle ? IosColors.systemBlue(isDark) : IosColors.label(isDark));
            titleView.setTextColor(mainColor);
            int iconColor = destructive || accentTitle ? mainColor : IosColors.systemBlue(isDark);
            iconView.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
            valueView.setTextColor(IosColors.secondaryLabel(isDark));
            chevronView.setColorFilter(new PorterDuffColorFilter(IosColors.tertiaryLabel(isDark), PorterDuff.Mode.SRC_IN));
        }

        @Override
        public int getDividerLeftInsetPx() {
            return AndroidUtilities.dp(iconResId != 0 ? 54.0f : 16.0f);
        }
    }

    // =========================================================================================
    // 8. PERSONAL CHANNEL PREVIEW SECTION (White header on colored backdrop + Media Thumb)
    // =========================================================================================

    public static final class PersonalChannelSectionView extends LinearLayout {
        private final TextView sectionHeaderView;
        private final RoundedSectionCard cardView;
        private final BackupImageView avatarView;
        private final AvatarDrawable avatarDrawable = new AvatarDrawable();
        private final TextView channelTitleView;
        private final TextView subscribersPillView;
        private final TextView dateView;
        private final TextView previewTextView;
        private final ImageReceiver mediaThumbReceiver;
        private final FrameLayout cardInner;
        private boolean hasMediaThumb;

        public PersonalChannelSectionView(Context context, boolean isDark) {
            super(context);
            setOrientation(VERTICAL);

            sectionHeaderView = new TextView(context);
            sectionHeaderView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.0f);
            sectionHeaderView.setTypeface(IosFonts.semibold());
            sectionHeaderView.setAllCaps(true);
            sectionHeaderView.setText(LocaleController.getString(R.string.ProfileChannel));
            addView(sectionHeaderView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 6));

            cardView = new RoundedSectionCard(context, isDark);
            addView(cardView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            cardInner = new FrameLayout(context) {
                @Override
                protected void dispatchDraw(Canvas canvas) {
                    super.dispatchDraw(canvas);
                    if (hasMediaThumb) {
                        int sz = AndroidUtilities.dp(38.0f);
                        mediaThumbReceiver.setImageCoords(
                            getWidth() - AndroidUtilities.dp(14.0f) - sz,
                            getHeight() - AndroidUtilities.dp(11.0f) - sz,
                            sz, sz
                        );
                        mediaThumbReceiver.draw(canvas);
                    }
                }

                @Override
                protected void onAttachedToWindow() {
                    super.onAttachedToWindow();
                    mediaThumbReceiver.onAttachedToWindow();
                }

                @Override
                protected void onDetachedFromWindow() {
                    super.onDetachedFromWindow();
                    mediaThumbReceiver.onDetachedFromWindow();
                }
            };
            cardInner.setMinimumHeight(AndroidUtilities.dp(68.0f));
            cardInner.setPadding(AndroidUtilities.dp(14.0f), AndroidUtilities.dp(11.0f), AndroidUtilities.dp(14.0f), AndroidUtilities.dp(11.0f));
            cardView.addView(cardInner, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            mediaThumbReceiver = new ImageReceiver(cardInner);
            mediaThumbReceiver.setRoundRadius(AndroidUtilities.dp(7.0f));

            avatarView = new BackupImageView(context);
            avatarView.setRoundRadius(AndroidUtilities.dp(22.0f));
            cardInner.addView(avatarView, LayoutHelper.createFrame(44, 44, Gravity.START | Gravity.CENTER_VERTICAL));

            LinearLayout topRow = new LinearLayout(context);
            topRow.setOrientation(HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);
            cardInner.addView(topRow, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.START | Gravity.TOP, 56, 1, 56, 0));

            channelTitleView = new TextView(context);
            channelTitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16.0f);
            channelTitleView.setTypeface(IosFonts.semibold());
            channelTitleView.setSingleLine(true);
            channelTitleView.setEllipsize(TextUtils.TruncateAt.END);
            topRow.addView(channelTitleView, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f));

            subscribersPillView = new TextView(context);
            subscribersPillView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
            subscribersPillView.setTypeface(IosFonts.semibold());
            subscribersPillView.setSingleLine(true);
            subscribersPillView.setPadding(AndroidUtilities.dp(6.0f), AndroidUtilities.dp(1.5f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(1.5f));
            topRow.addView(subscribersPillView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 6, 0, 0, 0));

            dateView = new TextView(context);
            dateView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.0f);
            dateView.setTypeface(IosFonts.regular());
            dateView.setSingleLine(true);
            cardInner.addView(dateView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.END | Gravity.TOP, 0, 2, 0, 0));

            previewTextView = new TextView(context);
            previewTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
            previewTextView.setTypeface(IosFonts.regular());
            previewTextView.setMaxLines(2);
            previewTextView.setEllipsize(TextUtils.TruncateAt.END);
            cardInner.addView(previewTextView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.START | Gravity.TOP, 56, 24, 0, 0));
        }

        public void bind(
            int currentAccount,
            TLRPC.Chat channel,
            MessageObject previewMsg,
            boolean isDark,
            Runnable onClick
        ) {
            bind(currentAccount, channel, previewMsg, isDark, false, onClick);
        }

        public void bind(
            int currentAccount,
            TLRPC.Chat channel,
            MessageObject previewMsg,
            boolean isDark,
            boolean overColoredBackdrop,
            Runnable onClick
        ) {
            if (channel == null) {
                setVisibility(GONE);
                return;
            }
            setVisibility(VISIBLE);
            cardView.updateTheme(isDark);
            // Commit 6fddf35c3 / CLAUDE.md: Personal Channel header is white when sitting over a colored header!
            sectionHeaderView.setTextColor(overColoredBackdrop ? 0xD8FFFFFF : IosColors.secondaryLabel(isDark));

            avatarDrawable.setInfo(currentAccount, channel);
            avatarView.setForUserOrChat(channel, avatarDrawable);
            channelTitleView.setText(channel.title);
            channelTitleView.setTextColor(IosColors.label(isDark));

            if (channel.participants_count > 0) {
                subscribersPillView.setVisibility(VISIBLE);
                subscribersPillView.setText(LocaleController.formatShortNumber(channel.participants_count, null));
                int pillBg = ColorUtils.setAlphaComponent(IosColors.systemGray(isDark), isDark ? 56 : 36);
                subscribersPillView.setBackground(org.telegram.ui.ActionBar.Theme.createRoundRectDrawable(AndroidUtilities.dp(8.0f), pillBg));
                subscribersPillView.setTextColor(IosColors.secondaryLabel(isDark));
            } else {
                subscribersPillView.setVisibility(GONE);
            }

            hasMediaThumb = false;
            if (previewMsg != null) {
                CharSequence txt = !TextUtils.isEmpty(previewMsg.messageText)
                    ? previewMsg.messageText
                    : previewMsg.caption;
                if (TextUtils.isEmpty(txt)) {
                    txt = LocaleController.getString(R.string.AttachPhoto);
                }
                previewTextView.setText(txt);
                if (previewMsg.messageOwner != null && previewMsg.messageOwner.date > 0) {
                    dateView.setVisibility(VISIBLE);
                    dateView.setText(LocaleController.stringForMessageListDate(previewMsg.messageOwner.date));
                } else {
                    dateView.setVisibility(GONE);
                }
                if (previewMsg.photoThumbs != null && !previewMsg.photoThumbs.isEmpty()) {
                    TLRPC.PhotoSize ps = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(previewMsg.photoThumbs, 90);
                    if (ps != null) {
                        hasMediaThumb = true;
                        mediaThumbReceiver.setImage(
                            ImageLocation.getForObject(ps, previewMsg.photoThumbsObject),
                            "44_44", null, null, previewMsg, 0
                        );
                    }
                }
            } else {
                previewTextView.setText(LocaleController.getString(R.string.ChannelSubscribers));
                dateView.setVisibility(GONE);
            }
            ((FrameLayout.LayoutParams) previewTextView.getLayoutParams()).rightMargin = hasMediaThumb ? AndroidUtilities.dp(46.0f) : 0;
            dateView.setTextColor(IosColors.secondaryLabel(isDark));
            previewTextView.setTextColor(IosColors.secondaryLabel(isDark));
            cardView.setOnClickListener(onClick != null ? v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                onClick.run();
            } : null);
            cardInner.invalidate();
        }

        public RoundedSectionCard getCardView() {
            return cardView;
        }
    }

    // =========================================================================================
    // 9. THIRD-PARTY BOT VERIFICATION FOOTER (ProfileVerificationFooterView)
    // =========================================================================================

    public static final class VerificationFooterView extends FrameLayout {
        private final TextView textView;
        private AnimatedEmojiDrawable verifierDrawable;
        private long boundIconId;
        private final int currentAccount;

        public VerificationFooterView(Context context, int currentAccount) {
            super(context);
            this.currentAccount = currentAccount;
            setWillNotDraw(false);
            setPadding(AndroidUtilities.dp(36.0f), AndroidUtilities.dp(2.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(4.0f));

            textView = new TextView(context);
            textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.0f);
            textView.setTypeface(IosFonts.regular());
            textView.setLineSpacing(AndroidUtilities.dpf2(2.0f), 1.0f);
            addView(textView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        public void bind(long iconDocId, CharSequence description, boolean isDark) {
            textView.setText(description);
            int color = IosColors.secondaryLabel(isDark);
            textView.setTextColor(color);
            if (iconDocId != boundIconId) {
                detachIcon();
                boundIconId = iconDocId;
                if (iconDocId != 0L && isAttachedToWindow()) {
                    attachIcon(iconDocId, color);
                }
            } else if (verifierDrawable != null) {
                verifierDrawable.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            }
            invalidate();
        }

        private void attachIcon(long docId, int color) {
            verifierDrawable = AnimatedEmojiDrawable.make(currentAccount, AnimatedEmojiDrawable.CACHE_TYPE_MESSAGES, docId);
            verifierDrawable.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            verifierDrawable.addView(this);
        }

        private void detachIcon() {
            if (verifierDrawable != null) {
                verifierDrawable.removeView(this);
                verifierDrawable = null;
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (boundIconId != 0L && verifierDrawable == null) {
                attachIcon(boundIconId, textView.getCurrentTextColor());
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            detachIcon();
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            if (verifierDrawable != null) {
                int sz = AndroidUtilities.dp(16.0f);
                int left = AndroidUtilities.dp(16.0f);
                int top = AndroidUtilities.dp(3.0f);
                verifierDrawable.setBounds(left, top, left + sz, top + sz);
                verifierDrawable.draw(canvas);
            }
        }
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp01(float v) {
        return v < 0.0f ? 0.0f : (v > 1.0f ? 1.0f : v);
    }
}
