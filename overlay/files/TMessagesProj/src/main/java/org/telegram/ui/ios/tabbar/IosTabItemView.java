package org.telegram.ui.ios.tabbar;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.core.graphics.ColorUtils;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.RLottieDrawable;
import org.telegram.ui.Components.blur3.drawable.GlassRim;
import org.telegram.ui.ios.IosColorTokens;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iosgram.IosgramMusicGlyph;

public class IosTabItemView extends View implements org.telegram.ui.Components.ItemOptions.ScrimView {

    /**
     * 33f #5: the «Профиль» tab under its long-press menu — the menu clone shows only the round avatar on the same
     * geometry, not the whole item plate with its caption.
     */
    @Override
    public void drawScrim(android.graphics.Canvas canvas, float progress) {
        if (this.avatarMode && this.avatarReceiver != null) {
            final float alpha = this.avatarReceiver.getAlpha();
            this.avatarReceiver.setAlpha(1f);
            this.avatarReceiver.draw(canvas);
            this.avatarReceiver.setAlpha(alpha);
            return;
        }
        draw(canvas);
    }

    public boolean isAvatarMode() {
        return this.avatarMode;
    }

    private AvatarDrawable avatarDrawable;
    private boolean avatarMode;
    private ImageReceiver avatarReceiver;
    private String badge;
    private float badgeAlpha;
    private final Paint badgeBgPaint;
    private final TextPaint badgePaint;
    private float bounce;
    private ValueAnimator bounceAnimator;
    private int colorSelected;
    private int colorUnselected;
    private float contentAlpha;
    private boolean dark;
    public final Object id;
    private final Drawable.Callback lottieCallback;
    private RLottieDrawable lottieNormal;
    private int lottieRes;
    private RLottieDrawable lottieSelected;
    private float searchFraction;
    private boolean showsTitle;
    private Drawable staticIcon;
    private PorterDuffColorFilter staticIconFilter;
    private int staticIconFilterColor;
    private CharSequence title;
    private final float[] titleCachePaint;
    private final CharSequence[] titleCacheSrc;
    private final CharSequence[] titleCacheText;
    private final float[] titleCacheTw;
    private final float[] titleCacheW;
    private final Paint.FontMetrics titleFm;
    private final TextPaint titlePaintRegular;
    private final TextPaint titlePaintSelected;
    private final RectF tmpRect;

    public IosTabItemView(Context context, Object obj) {
        super(context);
        this.title = "";
        TextPaint textPaint = new TextPaint(1);
        this.titlePaintRegular = textPaint;
        TextPaint textPaint2 = new TextPaint(1);
        this.titlePaintSelected = textPaint2;
        TextPaint textPaint3 = new TextPaint(1);
        this.badgePaint = textPaint3;
        this.badgeBgPaint = new Paint(1);
        this.tmpRect = new RectF();
        this.colorUnselected = -16777216;
        this.colorSelected = -16742145;
        this.badgeAlpha = 1.0f;
        this.contentAlpha = 1.0f;
        this.showsTitle = true;
        this.bounce = 1.0f;
        this.titleFm = new Paint.FontMetrics();
        this.titleCacheSrc = new CharSequence[2];
        this.titleCacheText = new CharSequence[2];
        this.titleCacheW = new float[2];
        this.titleCachePaint = new float[2];
        this.titleCacheTw = new float[2];
        this.lottieCallback = new Drawable.Callback() { // from class: org.telegram.ui.ios.tabbar.IosTabItemView.2
            @Override // android.graphics.drawable.Drawable.Callback
            public void invalidateDrawable(Drawable drawable) {
                IosTabItemView.this.invalidateAll();
            }

            @Override // android.graphics.drawable.Drawable.Callback
            public void scheduleDrawable(Drawable drawable, Runnable runnable, long j) {
                IosTabItemView.this.postDelayed(runnable, j - SystemClock.uptimeMillis());
            }

            @Override // android.graphics.drawable.Drawable.Callback
            public void unscheduleDrawable(Drawable drawable, Runnable runnable) {
                IosTabItemView.this.removeCallbacks(runnable);
            }
        };
        this.id = obj;
        textPaint.setTypeface(IosFonts.system(10.0f, IosFonts.Weight.MEDIUM));
        textPaint.setTextSize(AndroidUtilities.dpf2(10.0f));
        textPaint2.setTypeface(IosFonts.system(10.0f, IosFonts.Weight.SEMIBOLD));
        textPaint2.setTextSize(AndroidUtilities.dpf2(10.0f));
        textPaint3.setTypeface(IosFonts.system(12.0f, IosFonts.Weight.MEDIUM));
        textPaint3.setTextSize(AndroidUtilities.dpf2(12.0f));
        textPaint3.setColor(-1);
        setImportantForAccessibility(1);
    }

    public void setTitle(CharSequence charSequence) {
        if (TextUtils.equals(this.title, charSequence)) {
            return;
        }
        if (charSequence == null) {
            charSequence = "";
        }
        this.title = charSequence;
        setContentDescription(charSequence);
        invalidateAll();
    }

    public CharSequence getTitle() {
        return this.title;
    }

    private static boolean isPaddedIosTabLottie(int i) {
        // 33f #5: the iOSgram SF-symbol lotties share the stock 512px canvas → same 48dp padded geometry (28dp optical)
        return i == R.raw.ios_tab_chats || i == R.raw.ios_tab_contacts || i == R.raw.ios_tab_calls || i == R.raw.ios_tab_settings
            || i == R.raw.ios_tab_music || i == R.raw.ios_tab_news || i == R.raw.ios_tab_saved
            || i == R.raw.ios_tab_bot_diamond || i == R.raw.ios_tab_bot_wallet || i == R.raw.ios_tab_bot_bag
            || i == R.raw.ios_tab_bot_game || i == R.raw.ios_tab_bot_spark || i == R.raw.ios_tab_bot_globe
            || i == R.raw.ios_tab_bot_rocket || i == R.raw.ios_tab_bot_star || i == R.raw.ios_tab_bot_gift
            || i == R.raw.ios_tab_bot_robot || i == R.raw.ios_tab_bot_code || i == R.raw.ios_tab_bot_bolt
            || i == R.raw.ios_tab_bot_heart || i == R.raw.ios_tab_bot_wand || i == R.raw.ios_tab_bot_grid;
    }

    public void setLottie(int i) {
        setLottie(i, null);
    }

    /** The iOS tab bar shows the static item image while idle and plays its Lottie only when selected. */
    public void setLottie(int i, Drawable idleIcon) {
        final Drawable nextIdleIcon = idleIcon == null ? null : idleIcon.mutate();
        final boolean wantsIdleLottie = nextIdleIcon == null;
        final boolean hasIdleLottie = this.lottieNormal != null;
        if (this.lottieRes == i && (i == 0 || this.lottieSelected != null) && wantsIdleLottie == hasIdleLottie) {
            this.staticIcon = nextIdleIcon;
            this.staticIconFilter = null;
            applyColors();
            invalidateAll();
            return;
        }
        this.staticIcon = nextIdleIcon;
        this.staticIconFilter = null;
        recycleLottie();
        this.lottieRes = i;
        if (i != 0) {
            int iDp = AndroidUtilities.dp(isPaddedIosTabLottie(i) ? 48.0f : 26.0f);
            if (wantsIdleLottie) {
                this.lottieNormal = new RLottieDrawable(i, iDp, iDp);
                this.lottieNormal.setAutoRepeat(0);
                this.lottieNormal.setAllowDecodeSingleFrame(true);
                this.lottieNormal.setCallback(this.lottieCallback);
                this.lottieNormal.setCurrentFrame(i == R.raw.tab_news ? 0 : Math.max(0, this.lottieNormal.getFramesCount() - 1), false);
            }
            this.lottieSelected = new RLottieDrawable(i, iDp, iDp);
            this.lottieSelected.setAutoRepeat(0);
            this.lottieSelected.setAllowDecodeSingleFrame(true);
            this.lottieSelected.setCallback(this.lottieCallback);
            this.lottieSelected.setCurrentFrame(i == R.raw.tab_news ? 0 : Math.max(0, this.lottieSelected.getFramesCount() - 1), false);
            applyColors();
        }
        invalidateAll();
    }

    public void setStaticIcon(Drawable drawable) {
        recycleLottie();
        Drawable drawableMutate = drawable == null ? null : drawable.mutate();
        this.lottieRes = 0;
        this.staticIconFilter = null;
        this.staticIcon = drawableMutate;
        applyColors();
        invalidateAll();
    }

    public void setAvatar(int i, TLRPC.User user) {
        if (user == null) {
            this.avatarMode = false;
            invalidateAll();
            return;
        }
        if (this.avatarReceiver == null) {
            ImageReceiver imageReceiver = new ImageReceiver(this);
            this.avatarReceiver = imageReceiver;
            imageReceiver.setRoundRadius(AndroidUtilities.dp(28.0f) / 2);
            this.avatarDrawable = new AvatarDrawable();
            if (isAttachedToWindow()) {
                this.avatarReceiver.onAttachedToWindow();
            }
        }
        this.avatarDrawable.setInfo(i, user);
        this.avatarReceiver.setForUserOrChat(user, this.avatarDrawable);
        this.avatarMode = true;
        invalidateAll();
    }

    public void clearAvatar() {
        if (this.avatarMode) {
            this.avatarMode = false;
            invalidateAll();
        }
    }

    public void setBadge(String str) {
        if (TextUtils.equals(this.badge, str)) {
            return;
        }
        if (TextUtils.isEmpty(str)) {
            str = null;
        }
        this.badge = str;
        invalidateAll();
    }

    public String getBadge() {
        return this.badge;
    }

    public void setColors(int i, int i2, boolean z) {
        if (this.colorUnselected == i && this.colorSelected == i2 && this.dark == z) {
            return;
        }
        this.colorUnselected = i;
        this.colorSelected = i2;
        this.dark = z;
        applyColors();
        invalidateAll();
    }

    public void setContentAlpha(float f) {
        if (this.contentAlpha != f) {
            this.contentAlpha = f;
            invalidateAll();
        }
    }

    public void setShowsTitle(boolean z) {
        if (this.showsTitle != z) {
            this.showsTitle = z;
            invalidateAll();
        }
    }

    public void setSearchFraction(float f) {
        if (this.searchFraction != f) {
            this.searchFraction = f;
            int iBlendARGB = ColorUtils.blendARGB(this.colorSelected, this.colorUnselected, f);
            this.titlePaintSelected.setColor(iBlendARGB);
            RLottieDrawable rLottieDrawable = this.lottieSelected;
            if (rLottieDrawable != null) {
                rLottieDrawable.setColorFilter(new PorterDuffColorFilter(iBlendARGB, PorterDuff.Mode.SRC_IN));
            }
            invalidateAll();
        }
    }

    public void setBadgeAlpha(float f) {
        if (this.badgeAlpha != f) {
            this.badgeAlpha = f;
            invalidateAll();
        }
    }

    private void applyColors() {
        this.titlePaintRegular.setColor(this.colorUnselected);
        int iBlendARGB = ColorUtils.blendARGB(this.colorSelected, this.colorUnselected, this.searchFraction);
        this.titlePaintSelected.setColor(iBlendARGB);
        this.badgeBgPaint.setColor(this.dark ? -48571 : -51140);
        RLottieDrawable rLottieDrawable = this.lottieNormal;
        if (rLottieDrawable != null) {
            rLottieDrawable.setColorFilter(new PorterDuffColorFilter(this.colorUnselected, PorterDuff.Mode.SRC_IN));
        }
        RLottieDrawable rLottieDrawable2 = this.lottieSelected;
        if (rLottieDrawable2 != null) {
            rLottieDrawable2.setColorFilter(new PorterDuffColorFilter(iBlendARGB, PorterDuff.Mode.SRC_IN));
        }
    }

    private void playBounce() {
        if (IosTabBarView.isReduceMotion()) {
            return;
        }
        ValueAnimator valueAnimator = this.bounceAnimator;
        if (valueAnimator != null) {
            valueAnimator.cancel();
        }
        ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(GlassRim.LIGHT_TOP, 1.0f);
        this.bounceAnimator = valueAnimatorOfFloat;
        valueAnimatorOfFloat.setDuration(this.staticIcon instanceof IosgramMusicGlyph ? 620L : 420L);
        this.bounceAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: org.telegram.ui.ios.tabbar.IosTabItemView$$ExternalSyntheticLambda0
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator2) {
                IosTabItemView.this.lambda_playBounce_0(valueAnimator2);
            }
        });
        this.bounceAnimator.addListener(new AnimatorListenerAdapter() { // from class: org.telegram.ui.ios.tabbar.IosTabItemView.1
            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                IosTabItemView.this.bounce = 1.0f;
                if (IosTabItemView.this.staticIcon instanceof IosgramMusicGlyph) {
                    ((IosgramMusicGlyph) IosTabItemView.this.staticIcon).setSelectionProgress(-1.0f);
                }
                IosTabItemView.this.invalidateAll();
            }
        });
        this.bounceAnimator.start();
    }

        public void lambda_playBounce_0(ValueAnimator valueAnimator) {
        float fFloatValue = ((Float) valueAnimator.getAnimatedValue()).floatValue();
        Drawable drawable = this.staticIcon;
        if (drawable instanceof IosgramMusicGlyph) {
            ((IosgramMusicGlyph) drawable).setSelectionProgress(fFloatValue);
        }
        if (fFloatValue < 0.3f) {
            this.bounce = 1.0f - ((fFloatValue / 0.3f) * 0.18f);
        } else if (fFloatValue < 0.65f) {
            this.bounce = (((fFloatValue - 0.3f) / 0.35f) * 0.26f) + 0.82f;
        } else {
            this.bounce = 1.08f - (((fFloatValue - 0.65f) / 0.35f) * 0.08f);
        }
        invalidateAll();
    }

    public void playSelectionAnimation() {
        RLottieDrawable rLottieDrawable = this.lottieSelected;
        if (this.avatarMode || (rLottieDrawable == null && this.staticIcon != null)) {
            playBounce();
            return;
        }
        if (rLottieDrawable == null) {
            return;
        }
        rLottieDrawable.stop();
        rLottieDrawable.setCurrentFrame(0, false, true);
        rLottieDrawable.start();
        invalidateAll();
    }

    public float measureTitleWidth() {
        TextPaint textPaint = this.titlePaintRegular;
        CharSequence charSequence = this.title;
        return (float) Math.ceil(textPaint.measureText(charSequence, 0, charSequence.length()) / AndroidUtilities.density);
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        drawContent(canvas, false);
    }

                public void drawContent(Canvas canvas, boolean z) {
        float f;
        float f2;
        float f3;
        float fDpf2;
        float f4;
        float f5;
        int iDp;
        int iDpf2;
        float f6;
        CharSequence charSequenceEllipsize;
        float fMeasureText;
        if (this.contentAlpha <= GlassRim.LIGHT_TOP) {
            return;
        }
        float width = getWidth();
        float height = getHeight();
        int iSave = canvas.save();
        float f7 = this.contentAlpha;
        float f8 = 255.0f;
        int i = (int) (f7 * 255.0f);
        float f9 = 2.0f;
        float fFloor = (((float) Math.floor((width / 2.0f) / AndroidUtilities.density)) * AndroidUtilities.density) + AndroidUtilities.dpf2(16.5f);
        if (this.avatarMode && this.avatarReceiver != null) {
            float fDpf3 = AndroidUtilities.dpf2(31.0f);
            float fFloor2 = (float) Math.floor((width - fDpf3) / 2.0f);
            float f10 = fDpf3 / 2.0f;
            float fDpf4 = AndroidUtilities.dpf2(20.0f) - f10;
            if (this.showsTitle) {
                f4 = 0.0f;
            } else {
                float fFloor3 = (float) Math.floor((height - fDpf3) / 2.0f);
                f4 = fFloor3 - fDpf4;
                fDpf4 = fFloor3;
            }
            float fDpf5 = AndroidUtilities.dpf2(1.5f);
            f = 0.0f;
            float f11 = fFloor2 + fDpf5;
            f2 = 4.0f;
            float f12 = fDpf4 + fDpf5;
            float f13 = fDpf3 - (fDpf5 * f9);
            this.avatarReceiver.setImageCoords(f11, f12, f13, f13);
            if (this.bounce != 1.0f) {
                canvas.save();
                float f14 = this.bounce;
                canvas.scale(f14, f14, fFloor2 + f10, fDpf4 + f10);
            }
            float alpha = this.avatarReceiver.getAlpha();
            if (f7 < 1.0f) {
                this.avatarReceiver.setAlpha(alpha * f7);
            }
            this.avatarReceiver.draw(canvas);
            if (f7 < 1.0f) {
                this.avatarReceiver.setAlpha(alpha);
            }
            if (this.bounce != 1.0f) {
                canvas.restore();
            }
            height = height;
            fDpf2 = fFloor2 + fDpf3;
            f3 = 1.0f;
        } else {
            f = 0.0f;
            f8 = 255.0f;
            f9 = 2.0f;
            f2 = 4.0f;
            RLottieDrawable rLottieDrawable = z ? this.lottieSelected : this.lottieNormal;
            if (rLottieDrawable != null && (z || this.staticIcon == null)) {
                boolean zIsPaddedIosTabLottie = isPaddedIosTabLottie(this.lottieRes);
                if (zIsPaddedIosTabLottie) {
                    iDp = (int) (AndroidUtilities.dp(48.0f) * 1.0f /* 33f #5: uniform SF-Symbol size, no 1.22x contacts inflation */);
                } else {
                    iDp = AndroidUtilities.dp(26.0f);
                }
                float f15 = iDp;
                f3 = 1.0f;
                int iFloor = (int) Math.floor((width - f15) / 2.0f);
                if (zIsPaddedIosTabLottie) {
                    iDpf2 = (-AndroidUtilities.dp(4.0f)) - ((iDp - AndroidUtilities.dp(48.0f)) / 2);
                } else {
                    iDpf2 = (int) (AndroidUtilities.dpf2(20.0f) - (f15 / 2.0f));
                }
                if (this.showsTitle) {
                    f6 = 0.0f;
                } else {
                    int iFloor2 = (int) Math.floor((height - f15) / 2.0f);
                    f6 = iFloor2 - iDpf2;
                    iDpf2 = iFloor2;
                }
                rLottieDrawable.setBounds(iFloor, iDpf2, iFloor + iDp, iDp + iDpf2);
                if (f7 < 1.0f) {
                    rLottieDrawable.setAlpha(i);
                }
                rLottieDrawable.draw(canvas);
                if (f7 < 1.0f) {
                    rLottieDrawable.setAlpha(IosColorTokens.chatList_itemBackgroundColor);
                }
                height = height;
                f4 = f6;
                fDpf2 = AndroidUtilities.dpf2(16.5f) + iFloor + (f15 / 2.0f);
            } else {
                f3 = 1.0f;
                if (this.staticIcon != null) {
                    int iDp2 = AndroidUtilities.dp(30.0f);
                    int iDp3 = AndroidUtilities.dp(30.0f);
                    float f16 = iDp2;
                    int iFloor3 = (int) Math.floor((width - f16) / 2.0f);
                    float f17 = iDp3;
                    float f18 = f17 / 2.0f;
                    int iDpf3 = (int) (AndroidUtilities.dpf2(20.0f) - f18);
                    if (this.showsTitle) {
                        f5 = 0.0f;
                    } else {
                        int iFloor4 = (int) Math.floor((height - f17) / 2.0f);
                        f5 = iFloor4 - iDpf3;
                        iDpf3 = iFloor4;
                    }
                    int iBlendARGB = z ? ColorUtils.blendARGB(this.colorSelected, this.colorUnselected, this.searchFraction) : this.colorUnselected;
                    PorterDuffColorFilter porterDuffColorFilter = this.staticIconFilter;
                    if (porterDuffColorFilter == null || this.staticIconFilterColor != iBlendARGB) {
                        this.staticIconFilterColor = iBlendARGB;
                        porterDuffColorFilter = new PorterDuffColorFilter(iBlendARGB, PorterDuff.Mode.SRC_IN);
                        this.staticIconFilter = porterDuffColorFilter;
                    }
                    this.staticIcon.setColorFilter(porterDuffColorFilter);
                    this.staticIcon.setAlpha(i);
                    int i2 = iDp2 + iFloor3;
                    this.staticIcon.setBounds(iFloor3, iDpf3, i2, iDp3 + iDpf3);
                    if (this.bounce != 1.0f) {
                        canvas.save();
                        float f19 = this.bounce;
                        canvas.scale(f19, f19, iFloor3 + (f16 / 2.0f), iDpf3 + f18);
                    }
                    this.staticIcon.draw(canvas);
                    if (this.bounce != 1.0f) {
                        canvas.restore();
                    }
                    fDpf2 = i2;
                    f4 = f5;
                } else {
                    height = height;
                    fDpf2 = fFloor;
                    f4 = 0.0f;
                }
            }
        }
        TextPaint textPaint = z ? this.titlePaintSelected : this.titlePaintRegular;
        if (this.title.length() > 0 && this.showsTitle) {
            float f20 = this.searchFraction;
            if (f20 < f3) {
                textPaint.setAlpha((int) ((f3 - f20) * f8 * f7));
                textPaint.getFontMetrics(this.titleFm);
                float fDpf6 = ((height - AndroidUtilities.dpf2(7.0f)) - (this.titleFm.descent - this.titleFm.ascent)) - this.titleFm.ascent;
                if (this.titleCacheSrc[z ? 1 : 0] == this.title && this.titleCacheW[z ? 1 : 0] == width) {
                    if (this.titleCachePaint[z ? 1 : 0] != textPaint.getTextSize() * (textPaint.getTypeface() != null ? textPaint.getTypeface().hashCode() : 1)) {
                        charSequenceEllipsize = this.title;
                        fMeasureText = textPaint.measureText(charSequenceEllipsize, 0, charSequenceEllipsize.length());
                        if (fMeasureText > width) {
                            charSequenceEllipsize = TextUtils.ellipsize(charSequenceEllipsize, textPaint, width, TextUtils.TruncateAt.END);
                            fMeasureText = textPaint.measureText(charSequenceEllipsize, 0, charSequenceEllipsize.length());
                        }
                        this.titleCacheSrc[z ? 1 : 0] = this.title;
                        this.titleCacheW[z ? 1 : 0] = width;
                        this.titleCachePaint[z ? 1 : 0] = textPaint.getTextSize() * (textPaint.getTypeface() != null ? textPaint.getTypeface().hashCode() : 1);
                        this.titleCacheText[z ? 1 : 0] = charSequenceEllipsize;
                        this.titleCacheTw[z ? 1 : 0] = fMeasureText;
                    }
                } else {
                    charSequenceEllipsize = this.title;
                    fMeasureText = textPaint.measureText(charSequenceEllipsize, 0, charSequenceEllipsize.length());
                    if (fMeasureText > width) {
                        charSequenceEllipsize = TextUtils.ellipsize(charSequenceEllipsize, textPaint, width, TextUtils.TruncateAt.END);
                        fMeasureText = textPaint.measureText(charSequenceEllipsize, 0, charSequenceEllipsize.length());
                    }
                    this.titleCacheSrc[z ? 1 : 0] = this.title;
                    this.titleCacheW[z ? 1 : 0] = width;
                    this.titleCachePaint[z ? 1 : 0] = textPaint.getTextSize() * (textPaint.getTypeface() != null ? textPaint.getTypeface().hashCode() : 1);
                    this.titleCacheText[z ? 1 : 0] = charSequenceEllipsize;
                    this.titleCacheTw[z ? 1 : 0] = fMeasureText;
                }
                CharSequence charSequence = this.titleCacheText[z ? 1 : 0];
                canvas.drawText(charSequence, 0, charSequence.length(), (float) Math.floor((width - this.titleCacheTw[z ? 1 : 0]) / f9), fDpf6, textPaint);
            }
        }
        if (this.badge != null && this.badgeAlpha > f) {
            Paint.FontMetrics fontMetrics = this.badgePaint.getFontMetrics();
            float fCeil = (float) Math.ceil(fontMetrics.descent - fontMetrics.ascent);
            float fCeil2 = (float) Math.ceil(this.badgePaint.measureText(this.badge));
            float fDpf7 = fCeil + (AndroidUtilities.dpf2(f9) * f9);
            float fMax = Math.max(fDpf7, (AndroidUtilities.dpf2(f2) * f9) + fCeil2);
            float fDpf8 = fDpf2 - AndroidUtilities.dpf2(5.0f);
            float fDpf9 = AndroidUtilities.dpf2(f9) + f4;
            this.tmpRect.set(fDpf8, fDpf9, fDpf8 + fMax, fDpf9 + fDpf7);
            int i3 = (int) (this.badgeAlpha * f8 * f7);
            this.badgeBgPaint.setAlpha(i3);
            this.badgePaint.setAlpha(i3);
            float f21 = fDpf7 / f9;
            canvas.drawRoundRect(this.tmpRect, f21, f21, this.badgeBgPaint);
            canvas.drawText(this.badge, fDpf8 + ((float) Math.floor((fMax - fCeil2) / f9)), (fDpf9 + AndroidUtilities.dpf2(f9)) - fontMetrics.ascent, this.badgePaint);
        }
        canvas.restoreToCount(iSave);
    }

    public void invalidateAll() {
        invalidate();
        if (getParent() instanceof View) {
            ((View) getParent()).invalidate();
        }
    }

    @Override // android.view.View
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ImageReceiver imageReceiver = this.avatarReceiver;
        if (imageReceiver != null) {
            imageReceiver.onAttachedToWindow();
        }
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        ImageReceiver imageReceiver = this.avatarReceiver;
        if (imageReceiver != null) {
            imageReceiver.onDetachedFromWindow();
        }
    }

    private void recycleLottie() {
        RLottieDrawable rLottieDrawable = this.lottieNormal;
        if (rLottieDrawable != null) {
            rLottieDrawable.setCallback((Drawable.Callback) null);
            this.lottieNormal.recycle(false);
            this.lottieNormal = null;
        }
        RLottieDrawable rLottieDrawable2 = this.lottieSelected;
        if (rLottieDrawable2 != null) {
            rLottieDrawable2.setCallback((Drawable.Callback) null);
            this.lottieSelected.recycle(false);
            this.lottieSelected = null;
        }
    }

    @Override // android.view.View
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo accessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(accessibilityNodeInfo);
        accessibilityNodeInfo.setClassName("android.widget.Button");
        accessibilityNodeInfo.setSelected(isSelected());
        if (this.badge != null) {
            accessibilityNodeInfo.setText(((Object) this.title) + ", " + this.badge);
        }
    }
}
