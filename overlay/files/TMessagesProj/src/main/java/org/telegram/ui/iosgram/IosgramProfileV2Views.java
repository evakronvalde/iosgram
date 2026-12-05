package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import java.util.ArrayList;
import java.util.List;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.ButtonBounce;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Text;
import org.telegram.ui.Components.blur3.drawable.GlassRim;
import org.telegram.ui.ios.IosColorTokens;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

public final class IosgramProfileV2Views {
    private IosgramProfileV2Views() {
    }

    public static class GlassNavButton extends View {
        public static final int ICON_BACK = 1;
        public static final int ICON_MORE = 2;
        public static final int ICON_QR = 3;
        public static final int ICON_SEARCH = 4;
        public static final int ICON_STORY = 5;
        private final Paint borderPaint;
        private final ButtonBounce bounce;
        private final Path chevronPath;
        private Drawable customDrawable;
        private final Paint fillPaint;
        private final Paint glyphPaint;
        private final int iconKind;
        private String labelText;
        private float overColorAmount;
        private final RectF rect;
        private final TextPaint textPaint;

        public GlassNavButton(Context context, int i, String str) {
            super(context);
            Paint paint = new Paint(1);
            IosFonts.onNewPaint(paint);
            this.fillPaint = paint;
            Paint paint2 = new Paint(1);
            IosFonts.onNewPaint(paint2);
            this.borderPaint = paint2;
            Paint paint3 = new Paint(1);
            IosFonts.onNewPaint(paint3);
            this.glyphPaint = paint3;
            TextPaint textPaint = new TextPaint(1);
            IosFonts.onNewPaint(textPaint);
            this.textPaint = textPaint;
            this.rect = new RectF();
            this.chevronPath = new Path();
            this.bounce = new ButtonBounce(this);
            this.iconKind = i;
            this.labelText = str;
            IosFonts.paintSetTypeface(textPaint, IosFonts.semibold());
            IosFonts.paintSetTextSize(textPaint, AndroidUtilities.dpf2(16.0f));
            paint2.setStyle(Paint.Style.STROKE);
            paint2.setStrokeWidth(AndroidUtilities.dpf2(0.8f));
            paint3.setStyle(Paint.Style.STROKE);
            paint3.setStrokeCap(Paint.Cap.ROUND);
            paint3.setStrokeJoin(Paint.Join.ROUND);
            if (i == 3) {
                Drawable drawable = ContextCompat.getDrawable(context, R.drawable.ios_settings_qricon);
                this.customDrawable = drawable;
                if (drawable != null) {
                    this.customDrawable = drawable.mutate();
                }
            } else if (i == 5) {
                Drawable drawable5 = ContextCompat.getDrawable(context, R.drawable.ios_chat_list_addstoryicon);
                this.customDrawable = drawable5 != null ? drawable5.mutate() : null;
            } else if (i == 4) {
                Drawable drawable2 = ContextCompat.getDrawable(context, R.drawable.ios_peer_info_buttonsearch);
                this.customDrawable = drawable2;
                if (drawable2 != null) {
                    this.customDrawable = drawable2.mutate();
                }
            }
            setClickable(true);
        }

        public void setLabelText(String str) {
            if (TextUtils.equals(this.labelText, str)) {
                return;
            }
            this.labelText = str;
            requestLayout();
            invalidate();
        }

        public void setOverColorAmount(float f) {
            float fUtilitiesClamp01 = IosgramProfileV2Effects.UtilitiesClamp01(f);
            if (Math.abs(this.overColorAmount - fUtilitiesClamp01) > 0.01f) {
                this.overColorAmount = fUtilitiesClamp01;
                invalidate();
            }
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            int iDp;
            // 33f #1: ProfileNavigationButton.swift — 44 pt glass capsules
            int iDp2 = AndroidUtilities.dp(44.0f);
            if (!TextUtils.isEmpty(this.labelText)) {
                iDp = Math.max(AndroidUtilities.dp(44.0f), ((int) Math.ceil(this.textPaint.measureText(this.labelText))) + AndroidUtilities.dp(30.0f));
            } else {
                iDp = AndroidUtilities.dp(44.0f);
            }
            setMeasuredDimension(iDp, iDp2);
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            if (!isEnabled() || getAlpha() < 0.05f) {
                return false;
            }
            int actionMasked = motionEvent.getActionMasked();
            if (actionMasked == 0) {
                this.bounce.setPressed(true);
            } else if (actionMasked == 1 || actionMasked == 3) {
                this.bounce.setPressed(false);
            }
            return super.onTouchEvent(motionEvent);
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            int width = getWidth();
            int height = getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }
            boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
            int i = zIsCurrentThemeDark ? -870573026 : -335544321;
            int i2 = zIsCurrentThemeDark ? 872415231 : 436207616;
            int i3 = zIsCurrentThemeDark ? -1 : -16777216;
            int iBlendARGB = ColorUtils.blendARGB(i, 939524096, this.overColorAmount);
            int iBlendARGB2 = ColorUtils.blendARGB(i2, 1040187391, this.overColorAmount);
            int iBlendARGB3 = ColorUtils.blendARGB(i3, -1, this.overColorAmount);
            float scale = this.bounce.getScale(0.08f);
            canvas.save();
            float f = width;
            float f2 = f * 0.5f;
            float f3 = height;
            float f4 = f3 * 0.5f;
            canvas.scale(scale, scale, f2, f4);
            float fDpf2 = AndroidUtilities.dpf2(0.6f);
            this.rect.set(fDpf2, fDpf2, f - fDpf2, f3 - fDpf2);
            float f5 = (f3 - (fDpf2 * 2.0f)) * 0.5f;
            this.fillPaint.setColor(iBlendARGB);
            canvas.drawRoundRect(this.rect, f5, f5, this.fillPaint);
            this.borderPaint.setColor(iBlendARGB2);
            canvas.drawRoundRect(this.rect, f5, f5, this.borderPaint);
            if (!TextUtils.isEmpty(this.labelText)) {
                this.textPaint.setColor(iBlendARGB3);
                canvas.drawText(this.labelText, (f - this.textPaint.measureText(this.labelText)) * 0.5f, f4 - ((this.textPaint.descent() + this.textPaint.ascent()) * 0.5f), this.textPaint);
            } else {
                int i4 = this.iconKind;
                if (i4 == 1) {
                    this.glyphPaint.setStyle(Paint.Style.STROKE);
                    this.glyphPaint.setStrokeWidth(AndroidUtilities.dpf2(2.3f));
                    this.glyphPaint.setColor(iBlendARGB3);
                    float fDpf3 = f2 - AndroidUtilities.dpf2(1.0f);
                    this.chevronPath.reset();
                    this.chevronPath.moveTo(AndroidUtilities.dpf2(3.5f) + fDpf3, f4 - AndroidUtilities.dpf2(7.5f));
                    this.chevronPath.lineTo(fDpf3 - AndroidUtilities.dpf2(4.5f), f4);
                    this.chevronPath.lineTo(fDpf3 + AndroidUtilities.dpf2(3.5f), f4 + AndroidUtilities.dpf2(7.5f));
                    canvas.drawPath(this.chevronPath, this.glyphPaint);
                } else if (i4 == 2) {
                    this.glyphPaint.setStyle(Paint.Style.FILL);
                    this.glyphPaint.setColor(iBlendARGB3);
                    float fDpf4 = AndroidUtilities.dpf2(2.1f);
                    float fDpf5 = AndroidUtilities.dpf2(6.2f);
                    canvas.drawCircle(f2 - fDpf5, f4, fDpf4, this.glyphPaint);
                    canvas.drawCircle(f2, f4, fDpf4, this.glyphPaint);
                    canvas.drawCircle(f2 + fDpf5, f4, fDpf4, this.glyphPaint);
                } else {
                    Drawable drawable = this.customDrawable;
                    if (drawable != null) {
                        drawable.setColorFilter(new PorterDuffColorFilter(iBlendARGB3, PorterDuff.Mode.SRC_IN));
                        int iDp = AndroidUtilities.dp(24.0f);
                        int i5 = (width - iDp) / 2;
                        int i6 = (height - iDp) / 2;
                        this.customDrawable.setBounds(i5, i6, i5 + iDp, iDp + i6);
                        this.customDrawable.draw(canvas);
                    }
                }
            }
            canvas.restore();
        }
    }

    public static class MusicIslandCapsuleView extends View {
        private Text artistText;
        private final float[] barHeightsDp;
        private final Paint barPaint;
        private final RectF barRect;
        private final float[] barVel;
        private final Paint borderPaint;
        private final ButtonBounce bounce;
        private final Path clipPath;
        private long currentDocumentId;
        private float downX;
        private float downY;
        private final Paint fillPaint;
        private long lastFrameMs;
        private int lastTickStep;
        private final Runnable longPressRunnable;
        private boolean longPressTriggered;
        private Runnable onLongPressPlaylist;
        private OnSeekListener onSeekListener;
        private float overColorAmount;
        private final Paint progressPaint;
        private final RectF rect;
        private float scrubFraction;
        private float scrubStartProgress;
        private boolean scrubbing;
        private Text titleText;
        private final int touchSlop;

        public interface OnSeekListener {
            void onSeek(float f);
        }

                public void lambda_new_0() {
            if (this.scrubbing || !this.bounce.isPressed()) {
                return;
            }
            this.longPressTriggered = true;
            this.bounce.setPressed(false);
            try {
                performHapticFeedback(0);
            } catch (Throwable unused) {
            }
            Runnable runnable = this.onLongPressPlaylist;
            if (runnable != null) {
                runnable.run();
            }
        }

        public MusicIslandCapsuleView(Context context) {
            super(context);
            this.barHeightsDp = new float[]{12.0f, 8.0f, 4.0f};
            this.barVel = new float[]{GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP};
            Paint paint = new Paint(1);
            IosFonts.onNewPaint(paint);
            this.fillPaint = paint;
            Paint paint2 = new Paint(1);
            IosFonts.onNewPaint(paint2);
            this.borderPaint = paint2;
            Paint paint3 = new Paint(1);
            IosFonts.onNewPaint(paint3);
            this.progressPaint = paint3;
            Paint paint4 = new Paint(1);
            IosFonts.onNewPaint(paint4);
            this.barPaint = paint4;
            this.rect = new RectF();
            this.barRect = new RectF();
            this.clipPath = new Path();
            this.bounce = new ButtonBounce(this);
            this.scrubFraction = -1.0f;
            this.lastTickStep = -1;
            this.longPressRunnable = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Views$MusicIslandCapsuleView$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    MusicIslandCapsuleView.this.lambda_new_0();
                }
            };
            this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            paint2.setStyle(Paint.Style.STROKE);
            paint2.setStrokeWidth(AndroidUtilities.dpf2(0.7f));
            setClickable(true);
        }

        public void setOnSeekListener(OnSeekListener onSeekListener) {
            this.onSeekListener = onSeekListener;
        }

        public void setOnLongPressPlaylist(Runnable runnable) {
            this.onLongPressPlaylist = runnable;
        }

        public void setOverColorAmount(float f) {
            float fUtilitiesClamp01 = IosgramProfileV2Effects.UtilitiesClamp01(f);
            if (Math.abs(this.overColorAmount - fUtilitiesClamp01) > 0.01f) {
                this.overColorAmount = fUtilitiesClamp01;
                invalidate();
            }
        }

        public boolean bindDocument(TLRPC.Document document) {
            String string;
            String str;
            int i = 0;
            Text text = null;
            if (document == null) {
                this.currentDocumentId = 0L;
                this.titleText = null;
                this.artistText = null;
                return false;
            }
            this.currentDocumentId = document.id;
            string = null;
            str = null;
            while (document.attributes != null) {
                if (i >= document.attributes.size()) {
                    string = null;
                    str = null;
                    break;
                }
                TLRPC.DocumentAttribute documentAttribute = (TLRPC.DocumentAttribute) document.attributes.get(i);
                if (documentAttribute instanceof TLRPC.TL_documentAttributeAudio) {
                    string = documentAttribute.title;
                    str = documentAttribute.performer;
                    break;
                }
                i++;
            }
            if (IosgramMusicTitles.isMeaninglessTitle(string)) {
                string = IosgramMusicTitles.extractTitle(document, null); // 33h8: an empty tag only — digits are a real title
            }
            this.titleText = new Text(string, 12.0f, IosFonts.semibold());
            if (!TextUtils.isEmpty(str)) {
                text = new Text(" — " + str, 12.0f, IosFonts.regular());
            }
            this.artistText = text;
            requestLayout();
            invalidate();
            return true;
        }

        public boolean isPlayingThisTrack() {
            MessageObject playingMessageObject;
            return (this.currentDocumentId == 0 || (playingMessageObject = MediaController.getInstance().getPlayingMessageObject()) == null || playingMessageObject.getDocument() == null || playingMessageObject.getDocument().id != this.currentDocumentId || MediaController.getInstance().isMessagePaused()) ? false : true;
        }

        public float currentPlaybackProgress() {
            MessageObject playingMessageObject;
            if (this.scrubbing) {
                float f = this.scrubFraction;
                if (f >= GlassRim.LIGHT_TOP) {
                    return f;
                }
            }
            return (this.currentDocumentId == 0 || (playingMessageObject = MediaController.getInstance().getPlayingMessageObject()) == null || playingMessageObject.getDocument() == null || playingMessageObject.getDocument().id != this.currentDocumentId) ? GlassRim.LIGHT_TOP : IosgramProfileV2Effects.UtilitiesClamp01(playingMessageObject.audioProgress);
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            int iMax = Math.max(AndroidUtilities.dp(120.0f), View.MeasureSpec.getSize(i));
            float fDpf2 = AndroidUtilities.dpf2(37.0f);
            Text text = this.titleText;
            float currentWidth = GlassRim.LIGHT_TOP;
            float currentWidth2 = fDpf2 + (text != null ? text.getCurrentWidth() : 0.0f);
            Text text2 = this.artistText;
            if (text2 != null) {
                currentWidth = text2.getCurrentWidth();
            }
            setMeasuredDimension(Math.min(iMax, (int) Math.ceil(currentWidth2 + currentWidth)), AndroidUtilities.dp(24.0f));
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            MessageObject playingMessageObject;
            if (this.titleText == null) {
                return false;
            }
            int actionMasked = motionEvent.getActionMasked();
            if (actionMasked == 0) {
                this.downX = motionEvent.getX();
                this.downY = motionEvent.getY();
                this.scrubbing = false;
                this.scrubFraction = -1.0f;
                this.lastTickStep = -1;
                this.longPressTriggered = false;
                this.bounce.setPressed(true);
                removeCallbacks(this.longPressRunnable);
                if (this.onLongPressPlaylist != null) {
                    postDelayed(this.longPressRunnable, 400L);
                }
                return true;
            }
            if (actionMasked == 2) {
                float x = motionEvent.getX() - this.downX;
                float y = motionEvent.getY() - this.downY;
                if (!this.scrubbing && !this.longPressTriggered && Math.abs(x) > this.touchSlop && Math.abs(x) > Math.abs(y) * 1.2f && (playingMessageObject = MediaController.getInstance().getPlayingMessageObject()) != null && playingMessageObject.getDocument() != null && playingMessageObject.getDocument().id == this.currentDocumentId && this.onSeekListener != null) {
                    this.scrubbing = true;
                    this.scrubStartProgress = IosgramProfileV2Effects.UtilitiesClamp01(playingMessageObject.audioProgress);
                    removeCallbacks(this.longPressRunnable);
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                }
                if (this.scrubbing) {
                    float fUtilitiesClamp01 = IosgramProfileV2Effects.UtilitiesClamp01(this.scrubStartProgress + (x / Math.max(AndroidUtilities.dp(80.0f), getWidth())));
                    this.scrubFraction = fUtilitiesClamp01;
                    int i = (int) (fUtilitiesClamp01 * 20.0f);
                    if (i != this.lastTickStep) {
                        this.lastTickStep = i;
                        try {
                            performHapticFeedback(4);
                        } catch (Throwable unused) {
                        }
                    }
                    OnSeekListener onSeekListener = this.onSeekListener;
                    if (onSeekListener != null) {
                        onSeekListener.onSeek(this.scrubFraction);
                    }
                    invalidate();
                    return true;
                }
            } else {
                if (actionMasked == 1) {
                    removeCallbacks(this.longPressRunnable);
                    this.bounce.setPressed(false);
                    if (this.scrubbing) {
                        OnSeekListener onSeekListener2 = this.onSeekListener;
                        if (onSeekListener2 != null) {
                            float f = this.scrubFraction;
                            if (f >= GlassRim.LIGHT_TOP) {
                                onSeekListener2.onSeek(f);
                            }
                        }
                        this.scrubbing = false;
                        this.scrubFraction = -1.0f;
                        invalidate();
                        return true;
                    }
                    if (!this.longPressTriggered) {
                        performClick();
                    }
                    this.longPressTriggered = false;
                    return true;
                }
                if (actionMasked == 3) {
                    removeCallbacks(this.longPressRunnable);
                    this.bounce.setPressed(false);
                    this.scrubbing = false;
                    this.scrubFraction = -1.0f;
                    this.longPressTriggered = false;
                    invalidate();
                    return true;
                }
            }
            return super.onTouchEvent(motionEvent);
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            float f;
            float fSin;
            Canvas canvas2 = canvas;
            if (this.titleText != null) {
                int width = getWidth();
                int height = getHeight();
                if (width <= 0 || height <= 0) {
                    return;
                }
                boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
                int i = zIsCurrentThemeDark ? -870573026 : -419430401;
                int i2 = zIsCurrentThemeDark ? -1 : -16777216;
                int iBlendARGB = ColorUtils.blendARGB(i, 805306368, this.overColorAmount);
                int iBlendARGB2 = ColorUtils.blendARGB(i2, -1, this.overColorAmount);
                int iBlendARGB3 = ColorUtils.blendARGB(zIsCurrentThemeDark ? 654311423 : 335544320, 872415231, this.overColorAmount);
                float scale = this.bounce.getScale(0.06f);
                canvas2.save();
                float f2 = width;
                float f3 = 0.5f;
                float f4 = height;
                float f5 = f4 * 0.5f;
                canvas2.scale(scale, scale, f2 * 0.5f, f5);
                this.rect.set(GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, f2, f4);
                this.clipPath.reset();
                this.clipPath.addRoundRect(this.rect, f5, f5, Path.Direction.CW);
                canvas2.save();
                canvas2.clipPath(this.clipPath);
                this.fillPaint.setColor(iBlendARGB);
                canvas2.drawRect(this.rect, this.fillPaint);
                float fCurrentPlaybackProgress = currentPlaybackProgress();
                if (fCurrentPlaybackProgress > 0.002f) {
                    this.progressPaint.setColor(ColorUtils.setAlphaComponent(iBlendARGB2, this.overColorAmount > 0.5f ? 46 : 28));
                    canvas.drawRect(GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, f2 * fCurrentPlaybackProgress, f4, this.progressPaint);
                    canvas2 = canvas;
                }
                canvas2.restore();
                this.borderPaint.setColor(iBlendARGB3);
                canvas2.drawRoundRect(this.rect, f5, f5, this.borderPaint);
                boolean zIsPlayingThisTrack = isPlayingThisTrack();
                long jUptimeMillis = SystemClock.uptimeMillis();
                long j = this.lastFrameMs;
                float fMin = j == 0 ? 0.016f : Math.min(0.032f, Math.max(0.001f, (jUptimeMillis - j) / 1000.0f));
                this.lastFrameMs = jUptimeMillis;
                double d = jUptimeMillis / 1000.0d;
                int i3 = 0;
                boolean z = false;
                while (true) {
                    f = 3.0f;
                    if (i3 >= 3) {
                        break;
                    }
                    float f6 = f3;
                    float f7 = f5;
                    if (zIsPlayingThisTrack) {
                        double d2 = i3;
                        fSin = (((float) ((Math.sin((((2.3d * d2) + 6.2d) * d) + (d2 * 1.35d)) * 0.5d) + 0.5d)) * 8.5f) + 3.5f;
                    } else if (i3 == 0) {
                        fSin = 11.0f;
                    } else {
                        fSin = i3 == 1 ? 7.5f : 4.0f;
                    }
                    float[] fArr = this.barHeightsDp;
                    float f8 = (fSin - fArr[i3]) * 380.0f;
                    float[] fArr2 = this.barVel;
                    float f9 = fArr2[i3];
                    float f10 = f9 + ((f8 - (30.0f * f9)) * fMin);
                    fArr2[i3] = f10;
                    float f11 = fArr[i3] + (f10 * fMin);
                    fArr[i3] = f11;
                    fArr[i3] = Math.max(3.0f, Math.min(13.0f, f11));
                    if (zIsPlayingThisTrack || Math.abs(fSin - this.barHeightsDp[i3]) > 0.12f || Math.abs(this.barVel[i3]) > 0.3f) {
                        z = true;
                    }
                    i3++;
                    f3 = f6;
                    f5 = f7;
                }
                float f12 = f3;
                float f13 = f5;
                this.barPaint.setColor(iBlendARGB2);
                float fDpf2 = AndroidUtilities.dpf2(2.3f);
                float fDpf3 = AndroidUtilities.dpf2(1.6f);
                float f14 = 10.0f;
                float fDpf4 = AndroidUtilities.dpf2(10.0f);
                float fDpf5 = f13 + AndroidUtilities.dpf2(5.5f);
                int i4 = 0;
                while (i4 < 3) {
                    float f15 = (i4 * (fDpf2 + fDpf3)) + fDpf4;
                    this.barRect.set(f15, fDpf5 - AndroidUtilities.dpf2(this.barHeightsDp[i4]), f15 + fDpf2, fDpf5);
                    float f16 = fDpf2 * f12;
                    canvas2.drawRoundRect(this.barRect, f16, f16, this.barPaint);
                    i4++;
                    f14 = f14;
                    f = f;
                }
                float fDpf6 = fDpf4 + (fDpf2 * f) + (fDpf3 * 2.0f) + AndroidUtilities.dpf2(6.0f);
                float fMax = Math.max(GlassRim.LIGHT_TOP, (f2 - fDpf6) - AndroidUtilities.dpf2(f14));
                float fMin2 = this.artistText != null ? Math.min(this.titleText.getCurrentWidth(), 0.62f * fMax) : fMax;
                this.titleText.ellipsize(fMin2).draw(canvas2, fDpf6, f13, iBlendARGB2, 1.0f);
                if (this.artistText != null) {
                    float fMin3 = Math.min(this.titleText.getCurrentWidth(), fMin2);
                    float f17 = fMax - fMin3;
                    if (f17 > AndroidUtilities.dpf2(14.0f)) {
                        this.artistText.ellipsize(f17).draw(canvas, fDpf6 + fMin3, f13, ColorUtils.setAlphaComponent(iBlendARGB2, IosColorTokens.chat_message_outgoing_bubble_withoutWallpaper_reactionActiveBackground), 1.0f);
                    }
                }
                canvas.restore();
                if (z && isAttachedToWindow() && getVisibility() == View.VISIBLE && getWindowVisibility() == View.VISIBLE
                        && org.telegram.messenger.ApplicationLoader.isScreenOn && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
                    postInvalidateOnAnimation();
                }
            }
        }
    }

    public static class BalanceCapsuleView extends View {
        private Text balanceText;
        private final Paint borderPaint;
        private final ButtonBounce bounce;
        private final Paint fillPaint;
        private float overColorAmount;
        private final RectF rect;
        private Drawable starDrawable;

        public BalanceCapsuleView(Context context) {
            super(context);
            Paint paint = new Paint(1);
            IosFonts.onNewPaint(paint);
            this.fillPaint = paint;
            Paint paint2 = new Paint(1);
            IosFonts.onNewPaint(paint2);
            this.borderPaint = paint2;
            this.rect = new RectF();
            this.bounce = new ButtonBounce(this);
            Drawable drawable = ContextCompat.getDrawable(context, R.drawable.star_small_inner);
            this.starDrawable = drawable;
            if (drawable != null) {
                this.starDrawable = drawable.mutate();
            }
            paint2.setStyle(Paint.Style.STROKE);
            paint2.setStrokeWidth(AndroidUtilities.dpf2(0.7f));
            setClickable(true);
        }

        public void setBalanceLabel(String str) {
            if (TextUtils.isEmpty(str)) {
                this.balanceText = null;
            } else {
                this.balanceText = new Text(str, 12.0f, IosFonts.semibold());
            }
            requestLayout();
            invalidate();
        }

        public boolean hasBalance() {
            return this.balanceText != null;
        }

        public void setOverColorAmount(float f) {
            float fUtilitiesClamp01 = IosgramProfileV2Effects.UtilitiesClamp01(f);
            if (Math.abs(this.overColorAmount - fUtilitiesClamp01) > 0.01f) {
                this.overColorAmount = fUtilitiesClamp01;
                invalidate();
            }
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            if (this.balanceText == null) {
                setMeasuredDimension(0, AndroidUtilities.dp(24.0f));
            } else {
                setMeasuredDimension((int) Math.ceil(AndroidUtilities.dpf2(37.0f) + this.balanceText.getCurrentWidth()), AndroidUtilities.dp(24.0f));
            }
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            int actionMasked = motionEvent.getActionMasked();
            if (actionMasked == 0) {
                this.bounce.setPressed(true);
            } else if (actionMasked == 1 || actionMasked == 3) {
                this.bounce.setPressed(false);
            }
            return super.onTouchEvent(motionEvent);
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            if (this.balanceText != null) {
                int width = getWidth();
                int height = getHeight();
                if (width <= 0 || height <= 0) {
                    return;
                }
                boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
                int iBlendARGB = ColorUtils.blendARGB(zIsCurrentThemeDark ? -870573026 : -419430401, 805306368, this.overColorAmount);
                int iBlendARGB2 = ColorUtils.blendARGB(zIsCurrentThemeDark ? -1 : -16777216, -1, this.overColorAmount);
                int iBlendARGB3 = ColorUtils.blendARGB(zIsCurrentThemeDark ? 654311423 : 335544320, 872415231, this.overColorAmount);
                float scale = this.bounce.getScale(0.06f);
                canvas.save();
                float f = width;
                float f2 = height;
                float f3 = f2 * 0.5f;
                canvas.scale(scale, scale, f * 0.5f, f3);
                this.rect.set(GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, f, f2);
                this.fillPaint.setColor(iBlendARGB);
                canvas.drawRoundRect(this.rect, f3, f3, this.fillPaint);
                this.borderPaint.setColor(iBlendARGB3);
                canvas.drawRoundRect(this.rect, f3, f3, this.borderPaint);
                if (this.starDrawable != null) {
                    int iDp = AndroidUtilities.dp(14.0f);
                    int iDp2 = AndroidUtilities.dp(9.0f);
                    int i = (height - iDp) / 2;
                    this.starDrawable.setBounds(iDp2, i, iDp2 + iDp, iDp + i);
                    this.starDrawable.draw(canvas);
                }
                this.balanceText.draw(canvas, AndroidUtilities.dpf2(27.0f), f3, iBlendARGB2, 1.0f);
                canvas.restore();
            }
        }
    }

    public static final class ActionSpec {
        public final int iconRes;
        public final int id;
        public final String label;
        public final Runnable onClick;
        public final View.OnLongClickListener onLongClick;

        public ActionSpec(int i, int i2, String str, Runnable runnable, View.OnLongClickListener onLongClickListener) {
            this.id = i;
            this.iconRes = i2;
            this.label = str;
            this.onClick = runnable;
            this.onLongClick = onLongClickListener;
        }
    }

    public static class ActionCircleColumnView extends View {
        private final Paint borderPaint;
        private final ButtonBounce bounce;
        private Drawable iconDrawable;
        private final TextPaint labelPaint;
        private float overColorAmount;
        private ActionSpec spec;
        private final Paint tilePaint;
        private final RectF tileRect;

        public ActionCircleColumnView(Context context) {
            super(context);
            Paint paint = new Paint(1);
            IosFonts.onNewPaint(paint);
            this.tilePaint = paint;
            Paint paint2 = new Paint(1);
            IosFonts.onNewPaint(paint2);
            this.borderPaint = paint2;
            TextPaint textPaint = new TextPaint(1);
            IosFonts.onNewPaint(textPaint);
            this.labelPaint = textPaint;
            this.tileRect = new RectF();
            this.bounce = new ButtonBounce(this);
            paint2.setStyle(Paint.Style.STROKE);
            paint2.setStrokeWidth(Math.max(1.0f, AndroidUtilities.dpf2(0.65f)));
            IosFonts.paintSetTypeface(textPaint, IosFonts.medium());
            IosFonts.paintSetTextSize(textPaint, AndroidUtilities.dpf2(11.0f));
            setClickable(true);
        }

        public void bind(final ActionSpec actionSpec) {
            this.spec = actionSpec;
            Drawable drawable = ContextCompat.getDrawable(getContext(), actionSpec.iconRes);
            this.iconDrawable = drawable;
            if (drawable != null) {
                this.iconDrawable = drawable.mutate();
            }
            setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Views$ActionCircleColumnView$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    actionSpec.onClick.run();
                }
            });
            if (actionSpec.onLongClick != null) {
                setLongClickable(true);
                setOnLongClickListener(actionSpec.onLongClick);
            } else {
                setLongClickable(false);
                setOnLongClickListener(null);
            }
            invalidate();
        }

        public void setOverColorAmount(float f) {
            float fUtilitiesClamp01 = IosgramProfileV2Effects.UtilitiesClamp01(f);
            if (Math.abs(this.overColorAmount - fUtilitiesClamp01) > 0.01f) {
                this.overColorAmount = fUtilitiesClamp01;
                invalidate();
            }
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            int iDp;
            if (View.MeasureSpec.getMode(i) == 1073741824) {
                iDp = View.MeasureSpec.getSize(i);
            } else {
                iDp = AndroidUtilities.dp(76.0f);
            }
            // 33f #1: ProfileActionsComponent.swift — a 54 pt circle with the label under it (column 74 pt)
            setMeasuredDimension(iDp, AndroidUtilities.dp(74.0f));
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            int actionMasked = motionEvent.getActionMasked();
            if (actionMasked == 0) {
                this.bounce.setPressed(true);
            } else if (actionMasked == 1 || actionMasked == 3) {
                this.bounce.setPressed(false);
            }
            return super.onTouchEvent(motionEvent);
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            if (this.spec != null) {
                int width = getWidth();
                int height = getHeight();
                if (width <= 0 || height <= 0) {
                    return;
                }
                boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
                int i = zIsCurrentThemeDark ? -14935010 : -1;
                int iAccent = IosColors.accent();
                int iAccent2 = IosColors.accent();
                int i2 = zIsCurrentThemeDark ? 385875967 : 201326592;
                int iBlendARGB = ColorUtils.blendARGB(i, 771751936, this.overColorAmount);
                int iBlendARGB2 = ColorUtils.blendARGB(i2, 822083583, this.overColorAmount);
                int iBlendARGB3 = ColorUtils.blendARGB(iAccent, -1, this.overColorAmount);
                int iBlendARGB4 = ColorUtils.blendARGB(iAccent2, -1, this.overColorAmount);
                float scale = this.bounce.getScale(0.06f);
                float f = width;
                float f2 = f * 0.5f;
                final float d = AndroidUtilities.dpf2(54.0f);
                final float r = d * 0.5f;
                final float cy = r + AndroidUtilities.dpf2(1.0f);
                canvas.save();
                canvas.scale(scale, scale, f2, cy);
                this.tileRect.set(f2 - r, cy - r, f2 + r, cy + r);
                this.tilePaint.setColor(iBlendARGB);
                canvas.drawOval(this.tileRect, this.tilePaint);
                this.borderPaint.setColor(iBlendARGB2);
                final float inset = this.borderPaint.getStrokeWidth() * 0.5f;
                this.tileRect.inset(inset, inset);
                canvas.drawOval(this.tileRect, this.borderPaint);
                Drawable drawable = this.iconDrawable;
                if (drawable != null) {
                    drawable.setColorFilter(new PorterDuffColorFilter(iBlendARGB3, PorterDuff.Mode.SRC_IN));
                    int iDp = AndroidUtilities.dp(26.0f);
                    int ix = Math.round(f2 - (iDp * 0.5f));
                    int iy = Math.round(cy - (iDp * 0.5f));
                    this.iconDrawable.setBounds(ix, iy, ix + iDp, iy + iDp);
                    this.iconDrawable.draw(canvas);
                }
                canvas.restore();
                canvas.save();
                this.labelPaint.setColor(iBlendARGB4);
                CharSequence charSequenceEllipsize = TextUtils.ellipsize(this.spec.label, this.labelPaint, Math.max(AndroidUtilities.dp(24.0f), width - AndroidUtilities.dp(4.0f)), TextUtils.TruncateAt.END);
                canvas.drawText(charSequenceEllipsize, 0, charSequenceEllipsize.length(), f2 - (this.labelPaint.measureText(charSequenceEllipsize, 0, charSequenceEllipsize.length()) * 0.5f), cy + r + AndroidUtilities.dpf2(15.0f), this.labelPaint);
                canvas.restore();
            }
        }
    }

    public static class ActionButtonsRowView extends LinearLayout {
        private final ArrayList<ActionCircleColumnView> columns;
        private float overColorAmount;

        public ActionButtonsRowView(Context context) {
            super(context);
            this.columns = new ArrayList<>(5);
            setOrientation(0);
            setGravity(16);
            setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), 0);
            setClipChildren(false);
            setClipToPadding(false);
        }

        public void setActions(List<ActionSpec> list) {
            removeAllViews();
            this.columns.clear();
            int iMin = Math.min(5, list.size());
            for (int i = 0; i < iMin; i++) {
                ActionCircleColumnView actionCircleColumnView = new ActionCircleColumnView(getContext());
                actionCircleColumnView.bind(list.get(i));
                actionCircleColumnView.setOverColorAmount(this.overColorAmount);
                LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(74.0f), 1.0f);
                if (i > 0) {
                    layoutParams.leftMargin = AndroidUtilities.dp(8.0f);
                }
                addView(actionCircleColumnView, layoutParams);
                this.columns.add(actionCircleColumnView);
            }
        }

        public void setOverColorAmount(float f) {
            this.overColorAmount = IosgramProfileV2Effects.UtilitiesClamp01(f);
            for (int i = 0; i < this.columns.size(); i++) {
                this.columns.get(i).setOverColorAmount(this.overColorAmount);
            }
        }
    }

    public static class RoundedSectionCard extends LinearLayout {
        private final Paint cardPaint;
        private final RectF cardRect;
        private final Paint dividerPaint;

        public RoundedSectionCard(Context context) {
            super(context);
            Paint paint = new Paint(1);
            IosFonts.onNewPaint(paint);
            this.cardPaint = paint;
            Paint paint2 = new Paint(1);
            IosFonts.onNewPaint(paint2);
            this.dividerPaint = paint2;
            this.cardRect = new RectF();
            setOrientation(1);
            setWillNotDraw(false);
            setClipToOutline(true);
            setOutlineProvider(new ViewOutlineProvider() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Views.RoundedSectionCard.1
                @Override // android.view.ViewOutlineProvider
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), AndroidUtilities.dp(24.0f));
                }
            });
            paint2.setStrokeWidth(Math.max(1.0f, AndroidUtilities.dpf2(0.55f)));
        }

        @Override // android.widget.LinearLayout, android.view.View
        protected void onDraw(Canvas canvas) {
            this.cardPaint.setColor(Theme.isCurrentThemeDark() ? -14935010 : -1);
            this.cardRect.set(GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, getWidth(), getHeight());
            canvas.drawRoundRect(this.cardRect, AndroidUtilities.dpf2(24.0f), AndroidUtilities.dpf2(24.0f), this.cardPaint);
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void dispatchDraw(Canvas canvas) {
            Canvas canvas2;
            super.dispatchDraw(canvas);
            this.dividerPaint.setColor(Theme.isCurrentThemeDark() ? 704643071 : 369098752);
            int childCount = getChildCount();
            int i = 0;
            while (i < childCount - 1) {
                View childAt = getChildAt(i);
                if (childAt.getVisibility() == 0) {
                    for (int i2 = i + 1; i2 < childCount; i2++) {
                        if (getChildAt(i2).getVisibility() == 0) {
                            float fDpf2 = AndroidUtilities.dpf2(16.0f);
                            if ((childAt instanceof ActionCellRowView) && ((ActionCellRowView) childAt).hasLeadingIcon()) {
                                fDpf2 = AndroidUtilities.dpf2(54.0f);
                            }
                            float bottom = childAt.getBottom();
                            canvas2 = canvas;
                            canvas2.drawLine(fDpf2, bottom, getWidth(), bottom, this.dividerPaint);
                        }
                    }
                    return;
                }
                canvas2 = canvas;
                i++;
                canvas = canvas2;
            }
        }
    }

    public static class SectionHeaderLabelView extends FrameLayout {
        private final TextView leftView;
        private final TextView rightView;

        public SectionHeaderLabelView(Context context, String str, String str2) {
            super(context);
            int i = Theme.isCurrentThemeDark() ? -1712591883 : -1724105661;
            TextView textView = new TextView(context);
            this.leftView = textView;
            IosFonts.textViewSetTypeface(textView, IosFonts.regular());
            IosFonts.textViewSetTextSize(textView, 1, 13.0f);
            textView.setTextColor(i);
            textView.setText(str.toUpperCase());
            addView(textView, LayoutHelper.createFrame(-2, -2.0f, 8388691, 16.0f, 4.0f, 16.0f, 6.0f));
            TextView textView2 = new TextView(context);
            this.rightView = textView2;
            IosFonts.textViewSetTypeface(textView2, IosFonts.regular());
            IosFonts.textViewSetTextSize(textView2, 1, 13.0f);
            textView2.setTextColor(i);
            if (!TextUtils.isEmpty(str2)) {
                textView2.setText(str2);
            } else {
                textView2.setVisibility(8);
            }
            addView(textView2, LayoutHelper.createFrame(-2, -2.0f, 8388693, 16.0f, 4.0f, 16.0f, 6.0f));
        }

        public void setRightSubtitle(String str) {
            boolean zIsEmpty = TextUtils.isEmpty(str);
            TextView textView = this.rightView;
            if (zIsEmpty) {
                textView.setVisibility(8);
            } else {
                textView.setText(str);
                this.rightView.setVisibility(0);
            }
        }
    }

    public static class InfoFieldRowView extends FrameLayout {
        private boolean collapsible;
        private boolean expanded;
        private CharSequence fullValue;
        private final TextView labelView;
        private ImageView trailingIconView;
        private final TextView valueView;

        public InfoFieldRowView(Context context, String str, CharSequence charSequence, boolean z, boolean z2, int i, final Runnable runnable) {
            super(context);
            this.fullValue = charSequence;
            this.collapsible = z2;
            boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
            setBackground(Theme.getSelectorDrawable(false));
            setMinimumHeight(AndroidUtilities.dp(62.0f));
            LinearLayout linearLayout = new LinearLayout(context);
            linearLayout.setOrientation(1);
            addView(linearLayout, LayoutHelper.createFrame(-1, -2.0f, 16, 16.0f, 10.0f, i != 0 ? 54 : 16, 10.0f));
            TextView textView = new TextView(context);
            this.labelView = textView;
            IosFonts.textViewSetTypeface(textView, IosFonts.regular());
            IosFonts.textViewSetTextSize(textView, 1, 13.0f);
            textView.setTextColor(zIsCurrentThemeDark ? -1712591883 : -1724105661);
            textView.setText(str);
            int iAccent = -1;
            linearLayout.addView(textView, LayoutHelper.createLinear(-1, -2));
            TextView textView2 = new TextView(context);
            this.valueView = textView2;
            IosFonts.textViewSetTypeface(textView2, IosFonts.regular());
            IosFonts.textViewSetTextSize(textView2, 1, 17.0f);
            textView2.setLineSpacing(AndroidUtilities.dpf2(2.0f), 1.0f);
            if (z) {
                iAccent = IosColors.accent();
            } else if (!zIsCurrentThemeDark) {
                iAccent = -16777216;
            }
            textView2.setTextColor(iAccent);
            textView2.setLinkTextColor(IosColors.accent());
            if (charSequence instanceof Spanned) {
                textView2.setMovementMethod(LinkMovementMethod.getInstance());
            }
            linearLayout.addView(textView2, LayoutHelper.createLinear(-1, -2, GlassRim.LIGHT_TOP, 2.0f, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP));
            if (i != 0) {
                ImageView imageView = new ImageView(context);
                this.trailingIconView = imageView;
                imageView.setScaleType(ImageView.ScaleType.CENTER);
                this.trailingIconView.setImageResource(i);
                this.trailingIconView.setColorFilter(new PorterDuffColorFilter(IosColors.accent(), PorterDuff.Mode.SRC_IN));
                this.trailingIconView.setBackground(Theme.createSelectorDrawable(ColorUtils.setAlphaComponent(IosColors.accent(), 28), 1, AndroidUtilities.dp(18.0f)));
                if (runnable != null) {
                    this.trailingIconView.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Views$InfoFieldRowView$$ExternalSyntheticLambda0
                        @Override // android.view.View.OnClickListener
                        public final void onClick(View view) {
                            runnable.run();
                        }
                    });
                }
                addView(this.trailingIconView, LayoutHelper.createFrame(38, 38.0f, 8388629, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, 10.0f, GlassRim.LIGHT_TOP));
            }
            applyCollapseState();
        }

                public void applyCollapseState() {
            CharSequence charSequence;
            if (!this.collapsible || this.expanded || (charSequence = this.fullValue) == null || charSequence.length() <= 135) {
                this.valueView.setMaxLines(Integer.MAX_VALUE);
                this.valueView.setText(this.fullValue);
                return;
            }
            int length = 0;
            int i = 0;
            while (true) {
                if (length >= this.fullValue.length()) {
                    length = -1;
                    break;
                } else if (this.fullValue.charAt(length) == '\n' && (i = i + 1) == 3) {
                    break;
                } else {
                    length++;
                }
            }
            if (length <= 0) {
                length = this.fullValue.length();
            }
            int iMin = Math.min(length, IosColorTokens.chat_message_incoming_bubble_withWallpaper_stroke);
            while (iMin > 60 && !Character.isWhitespace(this.fullValue.charAt(iMin - 1))) {
                iMin--;
            }
            String strT = IosgramConfig.t(" ещё", " more");
            SpannableStringBuilder spannableStringBuilder = new SpannableStringBuilder(this.fullValue.subSequence(0, iMin).toString().trim());
            spannableStringBuilder.append((CharSequence) "…");
            int length2 = spannableStringBuilder.length();
            spannableStringBuilder.append((CharSequence) strT);
            spannableStringBuilder.setSpan(new ClickableSpan() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Views.InfoFieldRowView.1
                @Override // android.text.style.ClickableSpan
                public void onClick(View view) {
                    InfoFieldRowView.this.expanded = true;
                    InfoFieldRowView.this.applyCollapseState();
                    InfoFieldRowView.this.requestLayout();
                }

                @Override // android.text.style.ClickableSpan, android.text.style.CharacterStyle
                public void updateDrawState(TextPaint textPaint) {
                    textPaint.setColor(IosColors.accent());
                    textPaint.setUnderlineText(false);
                }
            }, length2, spannableStringBuilder.length(), 33);
            this.valueView.setMovementMethod(LinkMovementMethod.getInstance());
            this.valueView.setText(spannableStringBuilder);
        }
    }

    public static class ActionCellRowView extends FrameLayout {
        private final boolean hasIcon;

        public ActionCellRowView(Context context, int i, String str, String str2, boolean z, boolean z2, boolean z3, final Runnable runnable) {
            super(context);
            int iAccent;
            this.hasIcon = i != 0;
            boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
            setBackground(Theme.getSelectorDrawable(false));
            setMinimumHeight(AndroidUtilities.dp(52.0f));
            setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Views$ActionCellRowView$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    runnable.run();
                }
            });
            if (z2) {
                iAccent = -50384;
            } else if (z) {
                iAccent = IosColors.accent();
            } else {
                iAccent = zIsCurrentThemeDark ? -1 : -16777216;
            }
            if (i != 0) {
                ImageView imageView = new ImageView(context);
                imageView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                imageView.setImageResource(i);
                imageView.setColorFilter(new PorterDuffColorFilter(z2 ? -50384 : IosColors.accent(), PorterDuff.Mode.SRC_IN));
                addView(imageView, LayoutHelper.createFrame(24, 24.0f, 8388627, 16.0f, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP));
            }
            TextView textView = new TextView(context);
            IosFonts.textViewSetTypeface(textView, IosFonts.regular());
            IosFonts.textViewSetTextSize(textView, 1, 17.0f);
            textView.setTextColor(iAccent);
            textView.setSingleLine(true);
            textView.setEllipsize(TextUtils.TruncateAt.END);
            textView.setText(str);
            addView(textView, LayoutHelper.createFrame(-1, -2.0f, 8388627, i != 0 ? 54.0f : 16.0f, GlassRim.LIGHT_TOP, !TextUtils.isEmpty(str2) ? 96 : z3 ? 36 : 16, GlassRim.LIGHT_TOP));
            if (!TextUtils.isEmpty(str2) || z3) {
                LinearLayout linearLayout = new LinearLayout(context);
                linearLayout.setOrientation(0);
                linearLayout.setGravity(16);
                if (!TextUtils.isEmpty(str2)) {
                    TextView textView2 = new TextView(context);
                    IosFonts.textViewSetTypeface(textView2, IosFonts.regular());
                    IosFonts.textViewSetTextSize(textView2, 1, 16.0f);
                    textView2.setTextColor(zIsCurrentThemeDark ? -1712591883 : -1724105661);
                    textView2.setText(str2);
                    linearLayout.addView(textView2, LayoutHelper.createLinear(-2, -2, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, z3 ? 6.0f : GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP));
                }
                if (z3) {
                    ImageView imageView2 = new ImageView(context);
                    imageView2.setImageResource(R.drawable.msg_arrowright);
                    imageView2.setColorFilter(new PorterDuffColorFilter(zIsCurrentThemeDark ? 1508633589 : 1295793219, PorterDuff.Mode.SRC_IN));
                    linearLayout.addView(imageView2, LayoutHelper.createLinear(16, 16));
                }
                addView(linearLayout, LayoutHelper.createFrame(-2, -2.0f, 8388629, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, 14.0f, GlassRim.LIGHT_TOP));
            }
        }

        public boolean hasLeadingIcon() {
            return this.hasIcon;
        }
    }

    public static class PersonalChannelSectionView extends LinearLayout {
        private final AvatarDrawable avatarDrawable;
        private final BackupImageView avatarView;
        private final TextView dateView;
        private final SectionHeaderLabelView headerView;
        private final TextView previewView;
        private final TextView titleView;

        public PersonalChannelSectionView(Context context, int i, TLRPC.Chat chat, MessageObject messageObject, final Runnable runnable) {
            super(context);
            AvatarDrawable avatarDrawable = new AvatarDrawable();
            this.avatarDrawable = avatarDrawable;
            setOrientation(1);
            boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
            SectionHeaderLabelView sectionHeaderLabelView = new SectionHeaderLabelView(context, IosgramConfig.t("Канал", "Channel"), chat.participants_count > 0 ? LocaleController.formatPluralString("Subscribers", chat.participants_count, new Object[0]) : null);
            this.headerView = sectionHeaderLabelView;
            addView(sectionHeaderLabelView, LayoutHelper.createLinear(-1, -2));
            RoundedSectionCard roundedSectionCard = new RoundedSectionCard(context);
            FrameLayout frameLayout = new FrameLayout(context);
            frameLayout.setBackground(Theme.getSelectorDrawable(false));
            frameLayout.setMinimumHeight(AndroidUtilities.dp(72.0f));
            frameLayout.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Views$PersonalChannelSectionView$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    runnable.run();
                }
            });
            BackupImageView backupImageView = new BackupImageView(context);
            this.avatarView = backupImageView;
            backupImageView.setRoundRadius(AndroidUtilities.dp(24.0f));
            avatarDrawable.setInfo(i, chat);
            backupImageView.setForUserOrChat(chat, avatarDrawable);
            frameLayout.addView(backupImageView, LayoutHelper.createFrame(48, 48.0f, 8388627, 14.0f, 12.0f, GlassRim.LIGHT_TOP, 12.0f));
            FrameLayout frameLayout2 = new FrameLayout(context);
            TextView textView = new TextView(context);
            this.titleView = textView;
            IosFonts.textViewSetTypeface(textView, IosFonts.semibold());
            IosFonts.textViewSetTextSize(textView, 1, 16.0f);
            textView.setTextColor(zIsCurrentThemeDark ? -1 : -16777216);
            textView.setSingleLine(true);
            textView.setEllipsize(TextUtils.TruncateAt.END);
            textView.setText(chat.title);
            frameLayout2.addView(textView, LayoutHelper.createFrame(-1, -2.0f, 8388627, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, 64.0f, GlassRim.LIGHT_TOP));
            TextView textView2 = new TextView(context);
            this.dateView = textView2;
            IosFonts.textViewSetTypeface(textView2, IosFonts.regular());
            IosFonts.textViewSetTextSize(textView2, 1, 13.0f);
            textView2.setTextColor(zIsCurrentThemeDark ? -1712591883 : -1724105661);
            frameLayout2.addView(textView2, LayoutHelper.createFrame(-2, -2, 8388629));
            frameLayout.addView(frameLayout2, LayoutHelper.createFrame(-1, -2.0f, 48, 74.0f, 13.0f, 16.0f, GlassRim.LIGHT_TOP));
            TextView textView3 = new TextView(context);
            this.previewView = textView3;
            IosFonts.textViewSetTypeface(textView3, IosFonts.regular());
            IosFonts.textViewSetTextSize(textView3, 1, 14.5f);
            textView3.setTextColor(zIsCurrentThemeDark ? -1276384267 : -1287898045);
            textView3.setMaxLines(2);
            textView3.setEllipsize(TextUtils.TruncateAt.END);
            frameLayout.addView(textView3, LayoutHelper.createFrame(-1, -2.0f, 48, 74.0f, 35.0f, 16.0f, 12.0f));
            roundedSectionCard.addView(frameLayout, LayoutHelper.createLinear(-1, -2));
            addView(roundedSectionCard, LayoutHelper.createLinear(-1, -2));
            bindPreview(chat, messageObject);
        }

        public void bindPreview(TLRPC.Chat chat, MessageObject messageObject) {
            String strT;
            if (chat.participants_count > 0) {
                this.headerView.setRightSubtitle(LocaleController.formatPluralString("Subscribers", chat.participants_count, new Object[0]));
            }
            this.titleView.setText(chat.title);
            if (messageObject != null) {
                CharSequence charSequenceT = messageObject.messageText;
                if (TextUtils.isEmpty(charSequenceT) && messageObject.caption != null) {
                    charSequenceT = messageObject.caption;
                }
                if (TextUtils.isEmpty(charSequenceT)) {
                    charSequenceT = IosgramConfig.t("Публикация в канале", "Channel post");
                }
                this.previewView.setText(charSequenceT);
                if (messageObject.messageOwner != null && messageObject.messageOwner.date > 0) {
                    this.dateView.setText(LocaleController.stringForMessageListDate(messageObject.messageOwner.date));
                    this.dateView.setVisibility(0);
                    return;
                } else {
                    this.dateView.setVisibility(8);
                    return;
                }
            }
            String publicUsername = ChatObject.getPublicUsername(chat);
            TextView textView = this.previewView;
            if (TextUtils.isEmpty(publicUsername)) {
                strT = IosgramConfig.t("Открыть канал", "Open channel");
            } else {
                strT = "@" + publicUsername;
            }
            textView.setText(strT);
            this.dateView.setVisibility(8);
        }
    }
}
