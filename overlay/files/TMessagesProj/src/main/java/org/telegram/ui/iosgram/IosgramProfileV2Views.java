package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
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
import org.telegram.messenger.Emoji;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.ui.Components.AnimatedEmojiSpan;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.ButtonBounce;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Text;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;
import org.telegram.ui.ios.IosColorTokens;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.tlgen.*;

public final class IosgramProfileV2Views {
    private IosgramProfileV2Views() {
    }

    public static class GlassNavButton extends View {
        public static final int ICON_BACK = 1;
        public static final int ICON_MORE = 2;
        public static final int ICON_QR = 3;
        public static final int ICON_SEARCH = 4;
        public static final int ICON_STORY = 5;
        public static final int ICON_SETTINGS = 6;
        private final Paint borderPaint;
        private final ButtonBounce bounce;
        private final Path chevronPath;
        private Drawable customDrawable;
        private final Paint fillPaint;
        private final Paint glyphPaint;
        private final int iconKind;
        private String labelText;
        private float overColorAmount;
        private int glassTintColor;
        private BlurredBackgroundDrawable glassDrawable;
        private int lastGlyphFilterColor;
        private PorterDuffColorFilter glyphFilter;
        private final RectF rect;
        private final TextPaint textPaint;

        public void setGlassFactory(BlurredBackgroundDrawableViewFactory factory, BlurredBackgroundColorProvider provider) {
            if (this.glassDrawable != null) {
                this.glassDrawable.setCallback(null);
            }
            if (factory == null || provider == null) {
                this.glassDrawable = null;
                invalidate();
                return;
            }
            try {
                this.glassDrawable = factory.create(this, provider);
                if (this.glassDrawable != null) {
                    this.glassDrawable.setCallback(this);
                }
            } catch (Throwable ignore) {
                this.glassDrawable = null;
            }
            invalidate();
        }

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
            IosFonts.paintSetTextSize(textPaint, AndroidUtilities.dpf2(17.0f));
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
            } else if (i == ICON_SETTINGS) {
                Drawable drawable6 = ContextCompat.getDrawable(context, R.drawable.ios_item_list_icons_settings);
                this.customDrawable = drawable6 != null ? drawable6.mutate() : null;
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

        public void setGlassTintColor(int tint) {
            if (this.glassTintColor != tint) {
                this.glassTintColor = tint;
                if (this.overColorAmount > 0.01f) invalidate();
            }
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            int iDp;
            // ProfileCollapseMetrics: 44 pt glass pills, 17 pt semibold text with 12 pt inset each side.
            int iDp2 = AndroidUtilities.dp(44.0f);
            if (!TextUtils.isEmpty(this.labelText)) {
                iDp = Math.max(AndroidUtilities.dp(44.0f), ((int) Math.ceil(this.textPaint.measureText(this.labelText))) + AndroidUtilities.dp(24.0f));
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
            int overBg = this.glassTintColor != 0 ? ColorUtils.blendARGB(this.glassTintColor, 0x38000000, 0.35f) : 0x38000000;
            int iBlendARGB = ColorUtils.blendARGB(i, overBg, this.overColorAmount);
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
            if (this.glassDrawable != null && isAttachedToWindow()) {
                this.glassDrawable.setRadius(f5);
                this.glassDrawable.setPadding(0);
                this.glassDrawable.setBounds(0, 0, width, height);
                this.glassDrawable.draw(canvas);
                this.borderPaint.setColor(ColorUtils.setAlphaComponent(iBlendARGB2, Math.min(95, Color.alpha(iBlendARGB2))));
                canvas.drawRoundRect(this.rect, f5, f5, this.borderPaint);
            } else {
                this.fillPaint.setColor(iBlendARGB);
                canvas.drawRoundRect(this.rect, f5, f5, this.fillPaint);
                this.borderPaint.setColor(iBlendARGB2);
                canvas.drawRoundRect(this.rect, f5, f5, this.borderPaint);
            }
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
                        if (this.glyphFilter == null || this.lastGlyphFilterColor != iBlendARGB3) {
                            this.lastGlyphFilterColor = iBlendARGB3;
                            this.glyphFilter = new PorterDuffColorFilter(iBlendARGB3, PorterDuff.Mode.SRC_IN);
                        }
                        drawable.setColorFilter(this.glyphFilter);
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
        private final Paint borderPaint;
        private final IosgramMusicGlyph musicGlyph;
        private final ButtonBounce bounce;
        private final Path clipPath;
        private long currentDocumentId;
        private float downX;
        private float downY;
        private final Paint fillPaint;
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
        private final Paint eqPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF eqRect = new RectF();
        private final float[] eqHeightsDp = {12.0f, 8.0f, 4.0f};
        private IosgramProfileV2MusicAnalysis.MusicPulse livePulse;
        private final float[] eqVel = {0f, 0f, 0f};
        private long lastEqFrameMs;
        private int observedAccount = -1;
        private long peerDialogId;
        private int glassTintColor;
        private final org.telegram.messenger.NotificationCenter.NotificationCenterDelegate playbackObserver = (id, account, args) -> postInvalidateOnAnimation();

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
            Paint paint = new Paint(1);
            IosFonts.onNewPaint(paint);
            this.fillPaint = paint;
            Paint paint2 = new Paint(1);
            IosFonts.onNewPaint(paint2);
            this.borderPaint = paint2;
            Paint paint3 = new Paint(1);
            IosFonts.onNewPaint(paint3);
            this.progressPaint = paint3;
            this.musicGlyph = new IosgramMusicGlyph(IosgramMusicGlyph.DOUBLE_NOTE, 16, 0xFFFFFFFF).setStrokeUnits(1.8f);
            this.rect = new RectF();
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
                // iOS 13.5 ProfileMusicIslandView.swift: " - " + content.artist @ 65% alpha
                text = new Text(" - " + str, 12.0f, IosFonts.regular());
            }
            this.artistText = text;
            requestLayout();
            invalidate();
            return true;
        }

        private BlurredBackgroundDrawable glassDrawable;
        private int preferredAccount = -1;

        public void setAccount(int account) {
            if (this.preferredAccount != account) {
                this.preferredAccount = account;
                if (isAttachedToWindow() && this.observedAccount >= 0 && this.observedAccount != account) {
                    final org.telegram.messenger.NotificationCenter oldNc = org.telegram.messenger.NotificationCenter.getInstance(this.observedAccount);
                    oldNc.removeObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingPlayStateChanged);
                    oldNc.removeObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingDidStart);
                    oldNc.removeObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingDidReset);
                    oldNc.removeObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingProgressDidChanged);
                    this.observedAccount = account;
                    final org.telegram.messenger.NotificationCenter newNc = org.telegram.messenger.NotificationCenter.getInstance(account);
                    newNc.addObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingPlayStateChanged);
                    newNc.addObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingDidStart);
                    newNc.addObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingDidReset);
                    newNc.addObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingProgressDidChanged);
                    invalidate();
                }
            }
        }

        public void setGlassFactory(BlurredBackgroundDrawableViewFactory factory, BlurredBackgroundColorProvider provider) {
            if (this.glassDrawable != null) {
                this.glassDrawable.setCallback(null);
            }
            if (factory == null || provider == null) {
                this.glassDrawable = null;
                invalidate();
                return;
            }
            try {
                this.glassDrawable = factory.create(this, provider);
                if (this.glassDrawable != null) {
                    this.glassDrawable.setCallback(this);
                }
            } catch (Throwable ignore) {
                this.glassDrawable = null;
            }
            invalidate();
        }

        public void setPeerDialogId(long dialogId) {
            this.peerDialogId = dialogId;
        }

        public void setGlassTintColor(int tint) {
            if (this.glassTintColor != tint) {
                this.glassTintColor = tint;
                if (this.overColorAmount > 0.01f) invalidate();
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (this.observedAccount < 0) {
                this.observedAccount = this.preferredAccount >= 0 ? this.preferredAccount : org.telegram.messenger.UserConfig.selectedAccount;
                final org.telegram.messenger.NotificationCenter nc = org.telegram.messenger.NotificationCenter.getInstance(this.observedAccount);
                nc.addObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingPlayStateChanged);
                nc.addObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingDidStart);
                nc.addObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingDidReset);
                nc.addObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingProgressDidChanged);
            }
            postInvalidateOnAnimation();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            removeCallbacks(this.longPressRunnable);
            if (this.observedAccount >= 0) {
                final org.telegram.messenger.NotificationCenter nc = org.telegram.messenger.NotificationCenter.getInstance(this.observedAccount);
                nc.removeObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingPlayStateChanged);
                nc.removeObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingDidStart);
                nc.removeObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingDidReset);
                nc.removeObserver(this.playbackObserver, org.telegram.messenger.NotificationCenter.messagePlayingProgressDidChanged);
                this.observedAccount = -1;
            }
            stopEqTick();
        }

        private boolean eqTickerPosted;
        private final Runnable eqTickRunnable = () -> {
            this.eqTickerPosted = false;
            if (!isAttachedToWindow() || getWindowVisibility() != View.VISIBLE || getVisibility() != View.VISIBLE) {
                this.lastEqFrameMs = 0L;
                return;
            }
            boolean playing = isPlayingThisTrack();
            boolean active = (playing || barsSettled(false))
                    && org.telegram.messenger.ApplicationLoader.isScreenOn
                    && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused;
            if (active) {
                invalidate();
                scheduleEqTick();
            } else {
                this.lastEqFrameMs = 0L;
                invalidate();
            }
        };

        private void scheduleEqTick() {
            if (!this.eqTickerPosted && isAttachedToWindow() && getWindowVisibility() == View.VISIBLE) {
                this.eqTickerPosted = true;
                postDelayed(this.eqTickRunnable, 33L);
            }
        }

        private void stopEqTick() {
            if (this.eqTickerPosted) {
                removeCallbacks(this.eqTickRunnable);
                this.eqTickerPosted = false;
            }
            this.lastEqFrameMs = 0L;
        }

        /** Decoded-audio pulse for this island's track; null until the live analysis covers the playhead. */
        public void setLivePulse(IosgramProfileV2MusicAnalysis.MusicPulse pulse) {
            this.livePulse = pulse;
        }

        /** ProfileMusicIslandView: k 380, c 30 towards profileMusicBarTargets; settles into the 12/8/4 play glyph. */
        private void stepEqBars(boolean activePlaying) {
            final long now = android.os.SystemClock.uptimeMillis();
            final double dt = this.lastEqFrameMs == 0L ? 1.0 / 30.0
                    : Math.min((now - this.lastEqFrameMs) / 1000.0, 1.0 / 30.0);
            this.lastEqFrameMs = now;
            final double[] targets;
            if (!activePlaying) {
                targets = IosgramProfileV2Model.musicBarTargets(false, 0.0, 0.0, 0.0, 0.0);
            } else if (!org.telegram.messenger.LiteMode.isEnabled(org.telegram.messenger.LiteMode.FLAG_ANIMATED_EMOJI_CHAT)) {
                targets = IosgramProfileV2Model.musicBarTargets(true, 0.5, 0.5, 0.5, 0.5);
            } else {
                final IosgramProfileV2MusicAnalysis.MusicPulse pulse = this.livePulse;
                if (pulse != null) {
                    targets = IosgramProfileV2Model.musicBarTargets(true, pulse.bass, pulse.beat, pulse.energy, pulse.step);
                } else {
                    // ProfileMusicIslandView.swift:280-285 placeholder wave while the first ~2.3 s FFT window fills.
                    final double t = now / 1000.0;
                    final double b = 0.5 + 0.5 * Math.sin(t * Math.PI * 2.0 * 1.7);
                    final double bt = 0.5 + 0.5 * Math.sin(t * Math.PI * 2.0 * 2.0);
                    final double en = 0.5 + 0.5 * Math.sin(t * Math.PI * 2.0 * 0.9 + 1.0);
                    targets = IosgramProfileV2Model.musicBarTargets(true, b, bt, en, t * 2.0);
                }
            }
            for (int i = 0; i < 3; i++) {
                this.eqVel[i] += (float) ((380.0 * (targets[i] - this.eqHeightsDp[i]) - 30.0 * this.eqVel[i]) * dt);
                this.eqHeightsDp[i] += this.eqVel[i] * (float) dt;
            }
        }

        private boolean barsSettled(boolean activePlaying) {
            if (activePlaying) return false;
            final float[] rest = {12.0f, 8.0f, 4.0f};
            for (int i = 0; i < 3; i++) {
                if (Math.abs(this.eqHeightsDp[i] - rest[i]) > 0.05f || Math.abs(this.eqVel[i]) > 0.05f) return true;
            }
            return false;
        }

        private boolean matchesCurrentSession(MediaController mc, MessageObject playing) {
            if (playing == null || playing.getDocument() == null) return false;
            if (this.peerDialogId != 0 && mc.currentSavedMusicList != null
                    && mc.currentSavedMusicList.dialogId == this.peerDialogId) {
                return true;
            }
            if (this.currentDocumentId != 0 && playing.getDocument().id == this.currentDocumentId) {
                return true;
            }
            if (this.titleText != null) {
                final CharSequence pt = org.telegram.ui.Components.ProfileMusicView.getTitle(playing.getDocument());
                final CharSequence ct = this.titleText.getText();
                if (!TextUtils.isEmpty(pt) && !TextUtils.isEmpty(ct) && pt.toString().trim().equalsIgnoreCase(ct.toString().trim())) {
                    return true;
                }
            }
            return false;
        }

        public boolean isPlayingThisTrack() {
            final MediaController mc = MediaController.getInstance();
            final MessageObject playingMessageObject = mc.getPlayingMessageObject();
            if (mc.isMessagePaused() || !matchesCurrentSession(mc, playingMessageObject)) {
                return false;
            }
            if (mc.isDownloadingCurrentMessage() && playingMessageObject.audioProgress <= 0.0005f && playingMessageObject.audioProgressSec <= 0) {
                return false;
            }
            return true;
        }

        public float currentPlaybackProgress() {
            if (this.scrubbing && this.scrubFraction >= 0.0f) {
                return this.scrubFraction;
            }
            final MediaController mc = MediaController.getInstance();
            final MessageObject playing = mc.getPlayingMessageObject();
            if (!matchesCurrentSession(mc, playing)) {
                return 0.0f;
            }
            final long dur = mc.getDuration();
            final long pos = mc.getCurrentPosition();
            if (dur > 0 && pos >= 0) {
                return IosgramProfileV2Effects.UtilitiesClamp01((float) pos / (float) dur);
            }
            return IosgramProfileV2Effects.UtilitiesClamp01(playing.audioProgress);
        }

        @Override // android.view.View
        protected void onMeasure(int i, int i2) {
            int specSize = View.MeasureSpec.getSize(i);
            int iMax = specSize > 0 ? specSize : AndroidUtilities.dp(120.0f);
            float fDpf2 = AndroidUtilities.dpf2(30.0f) + AndroidUtilities.dpf2(14.0f);
            Text text = this.titleText;
            float currentWidth = 0.0f;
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
                            if (f >= 0.0f) {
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
                int overBg = this.glassTintColor != 0 ? ColorUtils.blendARGB(this.glassTintColor, 0x30000000, 0.35f) : 0x30000000;
                int iBlendARGB = ColorUtils.blendARGB(i, overBg, this.overColorAmount);
                int iBlendARGB2 = ColorUtils.blendARGB(i2, -1, this.overColorAmount);
                int iBlendARGB3 = ColorUtils.blendARGB(zIsCurrentThemeDark ? 654311423 : 335544320, 872415231, this.overColorAmount);
                float scale = this.bounce.getScale(0.06f);
                canvas2.save();
                float f2 = width;
                float f3 = 0.5f;
                float f4 = height;
                float f5 = f4 * 0.5f;
                canvas2.scale(scale, scale, f2 * 0.5f, f5);
                this.rect.set(0.0f, 0.0f, f2, f4);
                this.clipPath.reset();
                this.clipPath.addRoundRect(this.rect, f5, f5, Path.Direction.CW);
                if (this.glassDrawable != null && isAttachedToWindow()) {
                    this.glassDrawable.setRadius(f5);
                    this.glassDrawable.setPadding(0);
                    this.glassDrawable.setBounds(0, 0, width, height);
                    this.glassDrawable.draw(canvas2);
                }
                canvas2.save();
                canvas2.clipPath(this.clipPath);
                if (this.glassDrawable == null) {
                    this.fillPaint.setColor(iBlendARGB);
                    canvas2.drawRect(this.rect, this.fillPaint);
                }
                float fCurrentPlaybackProgress = currentPlaybackProgress();
                if (fCurrentPlaybackProgress > 0.002f) {
                    this.progressPaint.setColor(ColorUtils.setAlphaComponent(iBlendARGB2, this.overColorAmount > 0.5f ? 46 : 28));
                    canvas.drawRect(0.0f, 0.0f, f2 * fCurrentPlaybackProgress, f4, this.progressPaint);
                    canvas2 = canvas;
                }
                canvas2.restore();
                this.borderPaint.setColor(iBlendARGB3);
                canvas2.drawRoundRect(this.rect, f5, f5, this.borderPaint);
                boolean isPlaying = isPlayingThisTrack();
                stepEqBars(isPlaying);
                boolean barsActive = isPlaying || barsSettled(false);
                // Phase 31: never artificially chop title at 62% when title + artist both fit; center when shorter than capsule.
                final float padL = AndroidUtilities.dpf2(14.0f);
                final float padR = AndroidUtilities.dpf2(14.0f);
                final float eqGap = AndroidUtilities.dpf2(8.0f);
                final float barW = AndroidUtilities.dpf2(2.0f);
                final float eqW = AndroidUtilities.dpf2(8.0f);
                final float maxTextWidth = Math.max(0.0f, f2 - padL - padR - eqW - eqGap);
                final float titleNeed = this.titleText.getCurrentWidth();
                final float artistNeed = this.artistText != null ? this.artistText.getCurrentWidth() : 0.0f;
                final float titleMaxWidth;
                if (this.artistText == null) {
                    titleMaxWidth = maxTextWidth;
                } else if (titleNeed + artistNeed <= maxTextWidth) {
                    titleMaxWidth = titleNeed;
                } else {
                    float minArtist = Math.min(artistNeed, Math.max(AndroidUtilities.dpf2(42.0f), maxTextWidth * 0.28f));
                    titleMaxWidth = Math.max(AndroidUtilities.dpf2(40.0f), Math.min(titleNeed, maxTextWidth - minArtist));
                }
                final float titleWidth = Math.min(titleNeed, titleMaxWidth);
                final float remainingWidth = Math.max(0.0f, maxTextWidth - titleWidth);
                final boolean showArtist = this.artistText != null && remainingWidth > AndroidUtilities.dpf2(12.0f);
                final float artistWidth = showArtist ? Math.min(artistNeed, remainingWidth) : 0.0f;
                final float totalContentW = eqW + eqGap + titleWidth + artistWidth;
                final float startX = Math.max(padL, (f2 - totalContentW) * 0.5f);
                // ProfileMusicIslandMetrics: inset 14, 2 pt bars at a 3 pt pitch (8 pt wide), vertically centred.
                this.eqPaint.setColor(iBlendARGB2);
                for (int b = 0; b < 3; b++) {
                    float bh = AndroidUtilities.dpf2(Math.max(2.0f, Math.min(12.0f, this.eqHeightsDp[b])));
                    float bx = startX + b * AndroidUtilities.dpf2(3.0f);
                    this.eqRect.set(bx, f5 - bh * 0.5f, bx + barW, f5 + bh * 0.5f);
                    canvas2.drawRoundRect(this.eqRect, barW * 0.5f, barW * 0.5f, this.eqPaint);
                }
                final float textStart = startX + eqW + eqGap;
                this.titleText.ellipsize(titleMaxWidth).draw(canvas2, textStart, f5, iBlendARGB2, 1.0f);
                if (showArtist) {
                    this.artistText.ellipsize(remainingWidth).draw(canvas2, textStart + titleWidth, f5, ColorUtils.setAlphaComponent(iBlendARGB2, 166), 1.0f);
                }
                canvas.restore();
                if (barsActive && isAttachedToWindow() && getWindowVisibility() == View.VISIBLE
                        && org.telegram.messenger.ApplicationLoader.isScreenOn
                        && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
                    // Phase 9 #3: reliable 60fps handler ticker immune to clipped parent / animator_duration_scale
                    scheduleEqTick();
                } else {
                    stopEqTick();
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

        private BlurredBackgroundDrawable glassDrawable;

        public void setGlassFactory(BlurredBackgroundDrawableViewFactory factory, BlurredBackgroundColorProvider provider) {
            if (this.glassDrawable != null) {
                this.glassDrawable.setCallback(null);
            }
            if (factory == null || provider == null) {
                this.glassDrawable = null;
                invalidate();
                return;
            }
            try {
                this.glassDrawable = factory.create(this, provider);
                if (this.glassDrawable != null) {
                    this.glassDrawable.setCallback(this);
                }
            } catch (Throwable ignore) {
                this.glassDrawable = null;
            }
            invalidate();
        }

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
                this.rect.set(0.0f, 0.0f, f, f2);
                if (this.glassDrawable != null && isAttachedToWindow()) {
                    this.glassDrawable.setRadius(f3);
                    this.glassDrawable.setPadding(0);
                    this.glassDrawable.setBounds(0, 0, width, height);
                    this.glassDrawable.draw(canvas);
                    this.borderPaint.setColor(ColorUtils.setAlphaComponent(iBlendARGB3, Math.min(85, Color.alpha(iBlendARGB3))));
                    canvas.drawRoundRect(this.rect, f3, f3, this.borderPaint);
                } else {
                    this.fillPaint.setColor(iBlendARGB);
                    canvas.drawRoundRect(this.rect, f3, f3, this.fillPaint);
                    this.borderPaint.setColor(iBlendARGB3);
                    canvas.drawRoundRect(this.rect, f3, f3, this.borderPaint);
                }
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
        private int glassTintColor;
        private BlurredBackgroundDrawable glassDrawable;
        private int lastIconFilterColor;

        public void setGlassFactory(BlurredBackgroundDrawableViewFactory factory, BlurredBackgroundColorProvider provider) {
            if (this.glassDrawable != null) {
                this.glassDrawable.setCallback(null);
            }
            if (factory == null || provider == null) {
                this.glassDrawable = null;
                invalidate();
                return;
            }
            try {
                this.glassDrawable = factory.create(this, provider);
                if (this.glassDrawable != null) {
                    this.glassDrawable.setCallback(this);
                }
            } catch (Throwable ignore) {
                this.glassDrawable = null;
            }
            invalidate();
        }
        private PorterDuffColorFilter iconFilter;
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

        public void setGlassTintColor(int tint) {
            if (this.glassTintColor != tint) {
                this.glassTintColor = tint;
                if (this.overColorAmount > 0.01f) invalidate();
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
                int overBg = this.glassTintColor != 0 ? this.glassTintColor : 0x2E000000;
                int iBlendARGB = ColorUtils.blendARGB(i, overBg, this.overColorAmount);
                int iBlendARGB2 = ColorUtils.blendARGB(i2, 822083583, this.overColorAmount);
                int iBlendARGB3 = ColorUtils.blendARGB(iAccent, -1, this.overColorAmount);
                int iBlendARGB4 = ColorUtils.blendARGB(iAccent2, -1, this.overColorAmount);
                float scale = this.bounce.getScale(0.06f);
                float f = width;
                float f2 = f * 0.5f;
                final float d = AndroidUtilities.dpf2(54.0f);
                final float r = d * 0.5f;
                final float cy = r;
                canvas.save();
                canvas.scale(scale, scale, f2, cy);
                this.tileRect.set(f2 - r, cy - r, f2 + r, cy + r);
                if (this.glassDrawable != null && isAttachedToWindow() && (this.overColorAmount > 0.01f || zIsCurrentThemeDark)) {
                    this.glassDrawable.setRadius(r);
                    this.glassDrawable.setPadding(0);
                    this.glassDrawable.setBounds(Math.round(f2 - r), Math.round(cy - r), Math.round(f2 + r), Math.round(cy + r));
                    this.glassDrawable.draw(canvas);
                } else {
                    this.tilePaint.setColor(iBlendARGB);
                    canvas.drawOval(this.tileRect, this.tilePaint);
                }
                this.borderPaint.setColor(iBlendARGB2);
                final float inset = this.borderPaint.getStrokeWidth() * 0.5f;
                this.tileRect.inset(inset, inset);
                canvas.drawOval(this.tileRect, this.borderPaint);
                Drawable drawable = this.iconDrawable;
                if (drawable != null) {
                    if (this.iconFilter == null || this.lastIconFilterColor != iBlendARGB3) {
                        this.lastIconFilterColor = iBlendARGB3;
                        this.iconFilter = new PorterDuffColorFilter(iBlendARGB3, PorterDuff.Mode.SRC_IN);
                    }
                    drawable.setColorFilter(this.iconFilter);
                    // Phase 33: Telegram-iOS 40pt action PDFs (call/mute/search/more/message/voicechat) draw a 20pt glyph
                    // inside a 40pt viewport (50%), while 30pt ones (video/stop) draw a 25pt glyph inside 30pt (83%).
                    // Match visual glyph size (~21.5dp) across all action circles.
                    final int iw = drawable.getIntrinsicWidth();
                    final int iDp = iw >= AndroidUtilities.dp(36.0f) ? AndroidUtilities.dp(42.0f) : AndroidUtilities.dp(26.0f);
                    final int ix = Math.round(f2 - (iDp * 0.5f));
                    final int iy = Math.round(cy - (iDp * 0.5f));
                    this.iconDrawable.setBounds(ix, iy, ix + iDp, iy + iDp);
                    this.iconDrawable.draw(canvas);
                }
                canvas.restore();
                canvas.save();
                this.labelPaint.setColor(iBlendARGB4);
                String lowerLabel = this.spec.label == null ? "" : this.spec.label.toLowerCase(java.util.Locale.getDefault());
                CharSequence charSequenceEllipsize = TextUtils.ellipsize(lowerLabel, this.labelPaint, Math.max(AndroidUtilities.dp(24.0f), width - AndroidUtilities.dp(4.0f)), TextUtils.TruncateAt.END);
                final float labelCenter = AndroidUtilities.dpf2(54.0f + 6.0f + 6.5f);
                canvas.drawText(charSequenceEllipsize, 0, charSequenceEllipsize.length(), f2 - (this.labelPaint.measureText(charSequenceEllipsize, 0, charSequenceEllipsize.length()) * 0.5f), labelCenter - ((this.labelPaint.descent() + this.labelPaint.ascent()) * 0.5f), this.labelPaint);
                canvas.restore();
            }
        }
    }

    public static class ActionButtonsRowView extends LinearLayout {
        private final ArrayList<ActionCircleColumnView> columns;
        private float overColorAmount;
        private int glassTintColor;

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
            int iMin = Math.min(5, list.size());
            if (iMin == this.columns.size()) {
                boolean same = true;
                for (int i = 0; i < iMin; i++) {
                    ActionSpec prev = this.columns.get(i).spec;
                    ActionSpec next = list.get(i);
                    if (prev == null || prev.id != next.id || prev.iconRes != next.iconRes
                            || !TextUtils.equals(prev.label, next.label)) {
                        same = false;
                        break;
                    }
                }
                if (same) {
                    for (int i = 0; i < iMin; i++) {
                        this.columns.get(i).bind(list.get(i));
                    }
                    return;
                }
            }
            removeAllViews();
            this.columns.clear();
            for (int i = 0; i < iMin; i++) {
                ActionCircleColumnView actionCircleColumnView = new ActionCircleColumnView(getContext());
                actionCircleColumnView.bind(list.get(i));
                actionCircleColumnView.setOverColorAmount(this.overColorAmount);
                actionCircleColumnView.setGlassTintColor(this.glassTintColor);
                if (this.glassFactory != null && this.glassProvider != null) {
                    actionCircleColumnView.setGlassFactory(this.glassFactory, this.glassProvider);
                }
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

        private BlurredBackgroundDrawableViewFactory glassFactory;
        private BlurredBackgroundColorProvider glassProvider;

        public void setGlassFactory(BlurredBackgroundDrawableViewFactory factory, BlurredBackgroundColorProvider provider) {
            this.glassFactory = factory;
            this.glassProvider = provider;
            for (int i = 0; i < this.columns.size(); i++) {
                this.columns.get(i).setGlassFactory(factory, provider);
            }
        }

        public void setGlassTintColor(int tint) {
            if (this.glassTintColor == tint) return;
            this.glassTintColor = tint;
            for (int i = 0; i < this.columns.size(); i++) {
                this.columns.get(i).setGlassTintColor(tint);
            }
        }

        private IosgramProfileV2Model.Frame[] modelFrames;

        /** ProfileHeaderLayout buttonFrames: exact 54 pt circles, iOS gaps and column widths. */
        public void applyHeaderLayout(IosgramProfileV2Model.HeaderLayout layout, float density) {
            pendingHeader = layout;
            modelFrames = layout.buttonFrames;
            if (modelFrames == null || modelFrames.length != columns.size()) return;
            final int columnWidth = Math.round((float) (layout.buttonColumnWidth * density));
            final int columnHeight = AndroidUtilities.dp(74.0f);
            for (int i = 0; i < columns.size(); i++) {
                final ActionCircleColumnView column = columns.get(i);
                column.measure(MeasureSpec.makeMeasureSpec(columnWidth, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(columnHeight, MeasureSpec.EXACTLY));
                final int cx = Math.round((float) ((modelFrames[i].midX() - layout.bandMinX) * density));
                column.layout(cx - columnWidth / 2, 0, cx + columnWidth / 2, columnHeight);
            }
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            if (modelFrames != null && modelFrames.length == columns.size()) {
                applyHeaderLayoutFromLayout();
                return;
            }
            super.onLayout(changed, l, t, r, b);
        }

        private IosgramProfileV2Model.HeaderLayout pendingHeader;

        private void applyHeaderLayoutFromLayout() {
            if (pendingHeader != null) applyHeaderLayout(pendingHeader, AndroidUtilities.density);
        }
    }

    public static class RoundedSectionCard extends LinearLayout {
        private final Paint cardPaint;
        private final RectF cardRect;
        private final Paint dividerPaint;
        private boolean overColor;
        private int overEdgeColor;

        public void setOverColor(boolean overColor, int edgeColor) {
            if (this.overColor == overColor && this.overEdgeColor == edgeColor) return;
            this.overColor = overColor;
            this.overEdgeColor = edgeColor;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child instanceof InfoFieldRowView) {
                    ((InfoFieldRowView) child).setOverColor(overColor);
                } else if (child instanceof ActionCellRowView) {
                    ((ActionCellRowView) child).setOverColor(overColor);
                }
            }
            invalidate();
        }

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
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), AndroidUtilities.dp(26.0f));
                }
            });
            paint2.setStrokeWidth(Math.max(1.0f, AndroidUtilities.dpf2(0.55f)));
        }

        public static int tintedColor(int edgeColor) {
            return ColorUtils.blendARGB(0x52000000, ColorUtils.setAlphaComponent(edgeColor, 0x6B), 0.28f);
        }

        @Override // android.widget.LinearLayout, android.view.View
        protected void onDraw(Canvas canvas) {
            if (this.overColor) {
                this.cardPaint.setColor(tintedColor(this.overEdgeColor));
            } else {
                this.cardPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            }
            this.cardRect.set(0.0f, 0.0f, getWidth(), getHeight());
            canvas.drawRoundRect(this.cardRect, AndroidUtilities.dpf2(26.0f), AndroidUtilities.dpf2(26.0f), this.cardPaint);
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            this.dividerPaint.setColor(this.overColor ? 0x26FFFFFF : Theme.getColor(Theme.key_divider));
            int childCount = getChildCount();
            for (int i = 0; i < childCount - 1; i++) {
                View childAt = getChildAt(i);
                if (childAt.getVisibility() != View.VISIBLE) {
                    continue;
                }
                for (int i2 = i + 1; i2 < childCount; i2++) {
                    if (getChildAt(i2).getVisibility() == View.VISIBLE) {
                        float left = AndroidUtilities.dpf2(16.0f);
                        if ((childAt instanceof ActionCellRowView) && ((ActionCellRowView) childAt).hasLeadingIcon()) {
                            left = AndroidUtilities.dpf2(54.0f);
                        }
                        float bottom = childAt.getBottom();
                        canvas.drawLine(left, bottom, getWidth(), bottom, this.dividerPaint);
                        break;
                    }
                }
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

        public void setOverColor(boolean overColor) {
            int color = overColor ? 0xE6FFFFFF : (Theme.isCurrentThemeDark() ? -1712591883 : -1724105661);
            this.leftView.setTextColor(color);
            this.rightView.setTextColor(overColor ? 0xCCFFFFFF : color);
        }
    }

    public static class InfoFieldRowView extends FrameLayout {
        private boolean collapsible;
        private boolean expanded;
        private CharSequence fullValue;
        private final TextView labelView;
        private ImageView trailingIconView;
        private final TextView valueView;
        private final boolean accentValue;

        public void setOverColor(boolean overColor) {
            final boolean dark = Theme.isCurrentThemeDark();
            this.labelView.setTextColor(overColor ? 0xB8FFFFFF : (dark ? -1712591883 : -1724105661));
            this.valueView.setTextColor(overColor ? 0xFFFFFFFF : (this.accentValue ? IosColors.accent() : (dark ? -1 : -16777216)));
            this.valueView.setLinkTextColor(overColor ? 0xFFFFFFFF : IosColors.accent());
            if (this.trailingIconView != null) {
                final int ic = overColor ? 0xFFFFFFFF : IosColors.accent();
                this.trailingIconView.setColorFilter(new PorterDuffColorFilter(ic, PorterDuff.Mode.SRC_IN));
                this.trailingIconView.setBackground(Theme.createSelectorDrawable(ColorUtils.setAlphaComponent(ic, overColor ? 36 : 28), 1, AndroidUtilities.dp(18.0f)));
            }
        }

        public InfoFieldRowView(Context context, String str, CharSequence charSequence, boolean z, boolean z2, int i, final Runnable runnable) {
            super(context);
            this.fullValue = charSequence;
            this.collapsible = z2;
            this.accentValue = z;
            boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
            setBackground(Theme.getSelectorDrawable(false));
            setMinimumHeight(AndroidUtilities.dp(64.0f));
            LinearLayout linearLayout = new LinearLayout(context);
            linearLayout.setOrientation(1);
            addView(linearLayout, LayoutHelper.createFrame(-1, -2.0f, 16, 16.0f, 10.0f, i != 0 ? 54 : 16, 10.0f));
            TextView textView = new TextView(context);
            this.labelView = textView;
            IosFonts.textViewSetTypeface(textView, IosFonts.regular());
            IosFonts.textViewSetTextSize(textView, 1, 15.0f);
            textView.setTextColor(zIsCurrentThemeDark ? -1712591883 : -1724105661);
            textView.setText(str);
            int iAccent = -1;
            linearLayout.addView(textView, LayoutHelper.createLinear(-1, -2));
            TextView textView2 = new AnimatedEmojiSpan.TextViewEmojis(context);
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
            linearLayout.addView(textView2, LayoutHelper.createLinear(-1, -2, 0.0f, 2.0f, 0.0f, 0.0f));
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
                addView(this.trailingIconView, LayoutHelper.createFrame(38, 38.0f, 8388629, 0.0f, 0.0f, 10.0f, 0.0f));
            }
            applyCollapseState();
        }

                public void setValue(CharSequence value) {
            this.fullValue = value;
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
        private final boolean accent;
        private final boolean destructive;
        private ImageView iconView;
        private TextView titleView;
        private TextView subtitleView;
        private ImageView chevronView;

        public void setOverColor(boolean overColor) {
            final boolean dark = Theme.isCurrentThemeDark();
            if (this.titleView != null) {
                final int tc = overColor ? 0xFFFFFFFF
                        : (this.destructive ? -50384 : (this.accent ? IosColors.accent() : (dark ? -1 : -16777216)));
                this.titleView.setTextColor(tc);
            }
            if (this.iconView != null) {
                final int ic = overColor ? 0xFFFFFFFF : (this.destructive ? -50384 : IosColors.accent());
                this.iconView.setColorFilter(new PorterDuffColorFilter(ic, PorterDuff.Mode.SRC_IN));
            }
            if (this.subtitleView != null) {
                this.subtitleView.setTextColor(overColor ? 0xB8FFFFFF : (dark ? -1712591883 : -1724105661));
            }
            if (this.chevronView != null) {
                final int cc = overColor ? 0x70FFFFFF : (dark ? 0x4DEBEBF5 : 0x4D3C3C43);
                this.chevronView.setColorFilter(new PorterDuffColorFilter(cc, PorterDuff.Mode.SRC_IN));
            }
        }

        public ActionCellRowView(Context context, int i, String str, String str2, boolean z, boolean z2, boolean z3, final Runnable runnable) {
            super(context);
            int iAccent;
            this.hasIcon = i != 0;
            this.accent = z;
            this.destructive = z2;
            boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
            setBackground(Theme.getSelectorDrawable(false));
            setMinimumHeight(AndroidUtilities.dp(56.0f));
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
                this.iconView = imageView;
                imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
                imageView.setImageResource(i);
                imageView.setColorFilter(new PorterDuffColorFilter(z2 ? -50384 : IosColors.accent(), PorterDuff.Mode.SRC_IN));
                addView(imageView, LayoutHelper.createFrame(24, 24.0f, 8388627, 16.0f, 0.0f, 0.0f, 0.0f));
            }
            TextView textView = new TextView(context);
            this.titleView = textView;
            IosFonts.textViewSetTypeface(textView, IosFonts.regular());
            IosFonts.textViewSetTextSize(textView, 1, 17.0f);
            textView.setTextColor(iAccent);
            textView.setSingleLine(true);
            textView.setEllipsize(TextUtils.TruncateAt.END);
            textView.setText(str);
            addView(textView, LayoutHelper.createFrame(-1, -2.0f, 8388627, i != 0 ? 54.0f : 16.0f, 0.0f, !TextUtils.isEmpty(str2) ? 96 : z3 ? 36 : 16, 0.0f));
            if (!TextUtils.isEmpty(str2) || z3) {
                LinearLayout linearLayout = new LinearLayout(context);
                linearLayout.setOrientation(0);
                linearLayout.setGravity(16);
                if (!TextUtils.isEmpty(str2)) {
                    TextView textView2 = new TextView(context);
                    this.subtitleView = textView2;
                    IosFonts.textViewSetTypeface(textView2, IosFonts.regular());
                    IosFonts.textViewSetTextSize(textView2, 1, 16.0f);
                    textView2.setTextColor(zIsCurrentThemeDark ? -1712591883 : -1724105661);
                    textView2.setText(str2);
                    linearLayout.addView(textView2, LayoutHelper.createLinear(-2, -2, 0.0f, 0.0f, z3 ? 6.0f : 0.0f, 0.0f));
                }
                if (z3) {
                    ImageView imageView2 = new ImageView(context);
                    this.chevronView = imageView2;
                    imageView2.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    imageView2.setImageResource(R.drawable.ios_wallet_chevron);
                    imageView2.setColorFilter(new PorterDuffColorFilter(zIsCurrentThemeDark ? 0x4DEBEBF5 : 0x4D3C3C43, PorterDuff.Mode.SRC_IN));
                    linearLayout.addView(imageView2, LayoutHelper.createLinear(8, 16));
                }
                addView(linearLayout, LayoutHelper.createFrame(-2, -2.0f, 8388629, 0.0f, 0.0f, 14.0f, 0.0f));
            }
        }

        public void setSubtitleText(String value) {
            if (this.subtitleView != null) {
                this.subtitleView.setText(value);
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
        private final RoundedSectionCard cardView;

        public PersonalChannelSectionView(Context context, int i, TLGen_Chat chat, MessageObject messageObject, final Runnable runnable) {
            super(context);
            AvatarDrawable avatarDrawable = new AvatarDrawable();
            this.avatarDrawable = avatarDrawable;
            setOrientation(1);
            boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
            SectionHeaderLabelView sectionHeaderLabelView = new SectionHeaderLabelView(context, IosgramConfig.t("Канал", "Channel"), chat.participants_count > 0 ? LocaleController.formatPluralString("Subscribers", chat.participants_count, new Object[0]) : null);
            this.headerView = sectionHeaderLabelView;
            addView(sectionHeaderLabelView, LayoutHelper.createLinear(-1, -2));
            RoundedSectionCard roundedSectionCard = new RoundedSectionCard(context);
            this.cardView = roundedSectionCard;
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
            frameLayout.addView(backupImageView, LayoutHelper.createFrame(48, 48.0f, 8388627, 14.0f, 12.0f, 0.0f, 12.0f));
            FrameLayout frameLayout2 = new FrameLayout(context);
            TextView textView = new AnimatedEmojiSpan.TextViewEmojis(context);
            this.titleView = textView;
            IosFonts.textViewSetTypeface(textView, IosFonts.semibold());
            IosFonts.textViewSetTextSize(textView, 1, 16.0f);
            textView.setTextColor(zIsCurrentThemeDark ? -1 : -16777216);
            textView.setSingleLine(true);
            textView.setEllipsize(TextUtils.TruncateAt.END);
            textView.setText(Emoji.replaceEmoji(chat.title, textView.getPaint().getFontMetricsInt(), false));
            frameLayout2.addView(textView, LayoutHelper.createFrame(-1, -2.0f, 8388627, 0.0f, 0.0f, 64.0f, 0.0f));
            TextView textView2 = new TextView(context);
            this.dateView = textView2;
            IosFonts.textViewSetTypeface(textView2, IosFonts.regular());
            IosFonts.textViewSetTextSize(textView2, 1, 13.0f);
            textView2.setTextColor(zIsCurrentThemeDark ? -1712591883 : -1724105661);
            frameLayout2.addView(textView2, LayoutHelper.createFrame(-2, -2, 8388629));
            frameLayout.addView(frameLayout2, LayoutHelper.createFrame(-1, -2.0f, 48, 74.0f, 13.0f, 16.0f, 0.0f));
            TextView textView3 = new AnimatedEmojiSpan.TextViewEmojis(context);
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

        public void setHeaderOverColor(boolean overColor) {
            setOverColor(overColor, 0);
        }

        public void setOverColor(boolean overColor, int edgeColor) {
            if (this.headerView != null) {
                this.headerView.setOverColor(overColor);
            }
            if (this.cardView != null) {
                this.cardView.setOverColor(overColor, edgeColor);
            }
            final boolean dark = Theme.isCurrentThemeDark();
            if (this.titleView != null) {
                this.titleView.setTextColor(overColor ? 0xFFFFFFFF : (dark ? -1 : -16777216));
            }
            if (this.dateView != null) {
                this.dateView.setTextColor(overColor ? 0xB8FFFFFF : (dark ? -1712591883 : -1724105661));
            }
            if (this.previewView != null) {
                this.previewView.setTextColor(overColor ? 0xCCFFFFFF : (dark ? -1276384267 : -1287898045));
            }
        }

        public void bindPreview(TLGen_Chat chat, MessageObject messageObject) {
            String strT;
            if (chat.participants_count > 0) {
                this.headerView.setRightSubtitle(LocaleController.formatPluralString("Subscribers", chat.participants_count, new Object[0]));
            }
            this.titleView.setText(Emoji.replaceEmoji(chat.title, this.titleView.getPaint().getFontMetricsInt(), false));
            if (messageObject != null) {
                CharSequence charSequenceT = messageObject.messageText;
                if (TextUtils.isEmpty(charSequenceT) && messageObject.caption != null) {
                    charSequenceT = messageObject.caption;
                }
                if (TextUtils.isEmpty(charSequenceT)) {
                    charSequenceT = IosgramConfig.t("Публикация в канале", "Channel post");
                } else {
                    // Phase 31: always materialize TL_messageEntityCustomEmoji via MessageObject.replaceAnimatedEmoji
                    // so premium custom emoji render instead of fallback unicode stars.
                    final android.graphics.Paint.FontMetricsInt fm = this.previewView.getPaint().getFontMetricsInt();
                    SpannableStringBuilder sb = new SpannableStringBuilder(charSequenceT);
                    if (messageObject.messageOwner != null && messageObject.messageOwner.entities != null && !messageObject.messageOwner.entities.isEmpty()) {
                        boolean hasCustomSpans = sb.getSpans(0, sb.length(), AnimatedEmojiSpan.class).length > 0;
                        if (!hasCustomSpans) {
                            MessageObject.addEntitiesToText(sb, messageObject.messageOwner.entities, false, false, false, false);
                            MessageObject.replaceAnimatedEmoji(sb, messageObject.messageOwner.entities, fm);
                        } else {
                            charSequenceT = AnimatedEmojiSpan.cloneSpans(sb, -1, fm);
                            sb = new SpannableStringBuilder(charSequenceT);
                        }
                    } else if (sb.getSpans(0, sb.length(), AnimatedEmojiSpan.class).length > 0) {
                        sb = new SpannableStringBuilder(AnimatedEmojiSpan.cloneSpans(sb, -1, fm));
                    }
                    charSequenceT = Emoji.replaceEmoji(sb, fm, false);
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
