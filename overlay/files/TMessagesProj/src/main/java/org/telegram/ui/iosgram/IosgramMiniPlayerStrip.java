package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

/**
 * #76 Q10: the mini player of the attach sheet («Музыка» tab) as an iOS 26 liquid-glass capsule — rounded cover,
 * title / artist, play-pause and «next» glyphs, a thin progress line inside the capsule. Replaces the stock
 * FragmentContextView bar there. The glass itself is supplied by the host (the sheet's liquid-glass factory);
 * without it a translucent glass-like fill with a rim is drawn.
 */
public class IosgramMiniPlayerStrip extends FrameLayout implements NotificationCenter.NotificationCenterDelegate {

    public interface OnShownChanged {
        void onShownChanged(boolean shown);
    }

    private final BackupImageView cover;
    private final TextView title, sub;
    private final ImageView playPause, forward;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path clip = new Path();
    private Drawable glass;
    private OnShownChanged onShownChanged;
    private boolean shown;
    private boolean pausedShown, glyphSet;
    private float progress;
    private String boundKey;
    private boolean attached;

    public static final int HEIGHT_DP = 58;

    public IosgramMiniPlayerStrip(Context context) {
        super(context);
        setWillNotDraw(false);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getHeight() / 2f);
                outline.setAlpha(dark() ? 0.45f : 0.16f);
            }
        });
        setClipToOutline(true);
        setElevation(dp(3));

        final FrameLayout coverWrap = new FrameLayout(context);
        coverWrap.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(9));
            }
        });
        coverWrap.setClipToOutline(true);
        final GradientDrawable ph = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            dark() ? new int[]{0xFF3A3A3C, 0xFF2C2C2E} : new int[]{0xFFE5E5EA, 0xFFD1D1D6});
        coverWrap.setBackground(ph);
        cover = new BackupImageView(context);
        cover.getImageReceiver().setCrossfadeDuration(220);
        coverWrap.addView(cover, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        addView(coverWrap, LayoutHelper.createFrame(42, 42, Gravity.LEFT | Gravity.CENTER_VERTICAL, 8, 0, 0, 0));

        final LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        title = new TextView(context);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        title.setTypeface(IosFonts.semibold());
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(title);
        sub = new TextView(context);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        sub.setTypeface(IosFonts.regular());
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
        addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 60, 0, 98, 0));

        playPause = new ImageView(context);
        playPause.setScaleType(ImageView.ScaleType.CENTER);
        playPause.setBackground(Theme.createSelectorDrawable(0x22888888, Theme.RIPPLE_MASK_CIRCLE_20DP));
        playPause.setOnClickListener(v -> {
            final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
            if (mo == null) return;
            v.animate().scaleX(0.84f).scaleY(0.84f).setDuration(80).withEndAction(() ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(new android.view.animation.OvershootInterpolator(2.5f)).start()).start();
            if (MediaController.getInstance().isMessagePaused()) {
                MediaController.getInstance().playMessage(mo);
            } else {
                MediaController.getInstance().pauseMessage(mo);
            }
        });
        // 32c UIB-08: 40 dp hit-boxes separated by a 4 dp dead-zone ([right-90..right-50] vs [right-46..right-6]) — zero overlap
        addView(playPause, LayoutHelper.createFrame(40, 44, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 50, 0));
        forward = new ImageView(context);
        forward.setScaleType(ImageView.ScaleType.CENTER);
        forward.setBackground(Theme.createSelectorDrawable(0x22888888, Theme.RIPPLE_MASK_CIRCLE_20DP));
        forward.setOnClickListener(v -> {
            v.animate().scaleX(0.84f).scaleY(0.84f).setDuration(80).withEndAction(() ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(new android.view.animation.OvershootInterpolator(2.5f)).start()).start();
            MediaController.getInstance().playNextMessage();
        });
        addView(forward, LayoutHelper.createFrame(40, 44, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 6, 0));

        setOnClickListener(v -> {
            if (getContext() != null) IosgramNowPlaying.showFull(getContext());
        });
        // Horizontal swipe left/right on the mini-player strip skips tracks
        final float[] swipeXY = new float[2];
        final boolean[] swipeConsumed = new boolean[1];
        setOnTouchListener((v, ev) -> {
            final int act = ev.getActionMasked();
            if (act == android.view.MotionEvent.ACTION_DOWN) {
                swipeXY[0] = ev.getX();
                swipeXY[1] = ev.getY();
                swipeConsumed[0] = false;
            } else if (act == android.view.MotionEvent.ACTION_MOVE) {
                final float dx = ev.getX() - swipeXY[0];
                final float dy = ev.getY() - swipeXY[1];
                if (!swipeConsumed[0] && Math.abs(dx) > dp(20) && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                    swipeConsumed[0] = true;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (swipeConsumed[0]) {
                    texts.setTranslationX(Math.max(-dp(32), Math.min(dp(32), dx * 0.42f)));
                    return true;
                }
            } else if (act == android.view.MotionEvent.ACTION_UP || act == android.view.MotionEvent.ACTION_CANCEL) {
                if (swipeConsumed[0]) {
                    final float dx = ev.getX() - swipeXY[0];
                    if (act == android.view.MotionEvent.ACTION_UP && Math.abs(dx) > dp(42)) {
                        if (dx < 0) MediaController.getInstance().playNextMessage();
                        else MediaController.getInstance().playPreviousMessage();
                        try { performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); } catch (Throwable ignore) {}
                    }
                    texts.animate().translationX(0f).setDuration(180).start();
                    swipeConsumed[0] = false;
                    return true;
                }
            }
            return false;
        });
        updateColors();
    }

    private static boolean dark() {
        return Theme.isCurrentThemeDark();
    }

    /** The liquid-glass drawable of the host (drawn as the capsule background). */
    public void setGlass(Drawable glass) {
        this.glass = glass;
        if (glass instanceof org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable) {
            final org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable b = (org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable) glass;
            b.setRadius(dp(HEIGHT_DP / 2f));
        }
        setBackground(glass);
        invalidate();
    }

    public void setOnShownChanged(OnShownChanged l) {
        onShownChanged = l;
    }

    public boolean isShown2() {
        return shown;
    }

    public static boolean shouldShow() {
        final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
        return mo != null && mo.isMusic();
    }

    public void updateColors() {
        final boolean d = dark();
        title.setTextColor(d ? Color.WHITE : Color.BLACK);
        sub.setTextColor(d ? 0x99EBEBF5 : 0x993C3C43);
        forward.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.FORWARD, 24, d ? Color.WHITE : Color.BLACK));
        glyphSet = false;
        update();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            final NotificationCenter nc = NotificationCenter.getInstance(a);
            nc.addObserver(this, NotificationCenter.messagePlayingDidStart);
            nc.addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
            nc.addObserver(this, NotificationCenter.messagePlayingDidReset);
            nc.addObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        }
        update();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        attached = false;
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            final NotificationCenter nc = NotificationCenter.getInstance(a);
            nc.removeObserver(this, NotificationCenter.messagePlayingDidStart);
            nc.removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
            nc.removeObserver(this, NotificationCenter.messagePlayingDidReset);
            nc.removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.messagePlayingProgressDidChanged) {
            updateProgress();
        } else {
            update();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(HEIGHT_DP), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float r = getHeight() / 2f;
        rect.set(0, 0, getWidth(), getHeight());
        clip.rewind();
        clip.addRoundRect(rect, r, r, Path.Direction.CW);
        if (glass == null || IosgramMaterial.isSolid()) {
            // Context-menu-style frosted blur fill + 0.8 pt rim (explicit designer rule for Mini Player)
            final int f = IosgramMaterial.fallbackTint(dark());
            fill.setColor(f);
            canvas.drawPath(clip, fill);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(Math.max(1, dp(0.8f)));
            rim.setColor(org.telegram.ui.ios.IosGlass.legacyRim(f, dark()));
            canvas.drawPath(clip, rim);
        }
        // progress line inside the capsule, under the texts (inset by the radius so it follows the glass shape)
        final float h = dp(2f);
        final float left = r * 0.9f, right = getWidth() - r * 0.9f, y = getHeight() - dp(4.5f);
        track.setColor(dark() ? 0x22FFFFFF : 0x16000000);
        canvas.drawRoundRect(left, y - h, right, y, h / 2, h / 2, track);
        progressPaint.setColor(org.telegram.ui.ios.IosColors.accent());
        if (progress > 0) canvas.drawRoundRect(left, y - h, left + (right - left) * progress, y, h / 2, h / 2, progressPaint);
    }

    private void updateProgress() {
        final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
        final float p = mo != null ? Math.max(0f, Math.min(1f, mo.audioProgress)) : 0f;
        if (Math.abs(p - progress) > 0.0005f) {
            progress = p;
            invalidate();
        }
    }

    public void update() {
        final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
        final boolean show = mo != null && mo.isMusic();
        if (show) {
            title.setText(mo.getMusicTitle());
            sub.setText(mo.getMusicAuthor());
            bindCover(mo);
            final boolean paused = MediaController.getInstance().isMessagePaused();
            if (!glyphSet || paused != pausedShown) {
                glyphSet = true;
                pausedShown = paused;
                playPause.setImageDrawable(new IosgramMusicGlyph(paused ? IosgramMusicGlyph.PLAY : IosgramMusicGlyph.PAUSE, 22, dark() ? Color.WHITE : Color.BLACK));
            }
            updateProgress();
        }
        if (show != shown) {
            shown = show;
            if (onShownChanged != null) onShownChanged.onShownChanged(show);
        }
    }

    private float swipeDownX, swipeDownY;
    private boolean swipingTrack;

    @Override
    public boolean onInterceptTouchEvent(android.view.MotionEvent ev) {
        if (ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            swipeDownX = ev.getX();
            swipeDownY = ev.getY();
            swipingTrack = false;
        } else if (ev.getActionMasked() == android.view.MotionEvent.ACTION_MOVE) {
            final float dx = ev.getX() - swipeDownX, dy = ev.getY() - swipeDownY;
            if (Math.abs(dx) > dp(24) && Math.abs(dx) > Math.abs(dy) * 1.6f) {
                swipingTrack = true;
                return true;
            }
        }
        return super.onInterceptTouchEvent(ev);
    }

    @Override
    public boolean onTouchEvent(android.view.MotionEvent ev) {
        if (ev.getActionMasked() == android.view.MotionEvent.ACTION_UP && swipingTrack) {
            swipingTrack = false;
            final float dx = ev.getX() - swipeDownX;
            if (Math.abs(dx) > dp(36)) {
                try { performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); } catch (Throwable ignore) {}
                if (dx < 0) MediaController.getInstance().playNextMessage();
                else MediaController.getInstance().playPreviousMessage();
                return true;
            }
        } else if (ev.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) {
            swipingTrack = false;
        }
        return super.onTouchEvent(ev);
    }

    private void bindCover(MessageObject mo) {
        final TLRPC.Document doc = mo.getDocument();
        final String own = doc != null ? IosgramMusicEdits.cover(doc.id) : null;
        final String hq = own == null ? IosgramCoverCache.get(mo, () -> { boundKey = null; update(); }) : null;
        final String localBest = own != null ? own : hq;
        final String key = (doc != null ? String.valueOf(doc.id) : String.valueOf(mo.getId())) + (localBest != null ? localBest : "");
        if (key.equals(boundKey)) return;
        boundKey = key;
        final String filter = "42_42";
        if (localBest != null) {
            cover.setImage(ImageLocation.getForPath(localBest), filter, null, null, null, 0, 1, mo);
            return;
        }
        ImageLocation thumbLocation = null;
        final TLRPC.PhotoSize thumb = doc != null ? FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 360) : null;
        if (thumb instanceof TLRPC.TL_photoSize || thumb instanceof TLRPC.TL_photoSizeProgressive) {
            thumbLocation = ImageLocation.getForDocument(thumb, doc);
        }
        if (thumbLocation != null) {
            cover.setImage(thumbLocation, filter, null, null, null, 0, 1, mo);
        } else {
            final String attachPath = mo.messageOwner != null ? mo.messageOwner.attachPath : null;
            final boolean isNative = org.telegram.ui.iosgram.music.IosgramMusicTrack.isMusicUri(attachPath);
            final org.telegram.ui.iosgram.music.IosgramMusicTrack ntr = isNative
                ? org.telegram.ui.iosgram.music.IosgramMusicProviders.findTrackByUri(attachPath) : null;
            if (ntr != null && !TextUtils.isEmpty(ntr.coverUrl)) {
                cover.setImage(ImageLocation.getForPath(ntr.coverUrl), filter, null, null, null, 0, 1, mo);
            } else if (!isNative) {
                final String art = MessageObject.iosgramStrictArtworkUrl(doc, true);
                if (!TextUtils.isEmpty(art)) {
                    cover.setImage(ImageLocation.getForPath(art), filter, null, null, null, 0, 1, mo);
                } else {
                    cover.clearImage();
                }
            } else {
                cover.clearImage();
            }
        }
    }
}
