package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosGlass;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramMiniPlayerStrip extends FrameLayout implements NotificationCenter.NotificationCenterDelegate {
    public static final int HEIGHT_DP = 58;
    private boolean attached;
    private String boundKey;
    private final Path clip;
    private final BackupImageView cover;
    private final Paint fill;
    private final ImageView forward;
    private Drawable glass;
    private boolean glyphSet;
    private OnShownChanged onShownChanged;
    private boolean pausedShown;
    private final ImageView playPause;
    private float progress;
    private final Paint progressPaint;
    private final RectF rect;
    private final Paint rim;
    private boolean shown;
    private final TextView sub;
    private float swipeDownX;
    private float swipeDownY;
    private boolean swipingTrack;
    private final TextView title;
    private final Paint track;

    public interface OnShownChanged {
        void onShownChanged(boolean r1);
    }

    public static /* synthetic */ void $r8$lambda$bOqat4cm42Ge4pY8NcNXxBWw0o8(IosgramMiniPlayerStrip r0) {
        r0.lambda$bindCover$5();
    }

    public static /* synthetic */ void $r8$lambda$jCduwkEmQSQOPjANQStQ2du9dmo(IosgramMiniPlayerStrip r0, View r1) {
        r0.lambda$new$4(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$smdark, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3814$$Nest$smdark() {
        return dark();
    }

    public IosgramMiniPlayerStrip(Context r12) {
        super(r12);
        Paint r0 = new Paint(1);
        IosFonts.onNewPaint(r0);
        this.fill = r0;
        Paint r1 = new Paint(1);
        IosFonts.onNewPaint(r1);
        this.rim = r1;
        Paint r2 = new Paint(1);
        IosFonts.onNewPaint(r2);
        this.track = r2;
        Paint r3 = new Paint(1);
        IosFonts.onNewPaint(r3);
        this.progressPaint = r3;
        this.rect = new RectF();
        this.clip = new Path();
        setWillNotDraw(false);
        setOutlineProvider(new AnonymousClass1(this));
        setElevation(AndroidUtilities.dp(3.0f));
        FrameLayout r4 = new FrameLayout(r12);
        r4.setOutlineProvider(new AnonymousClass2(this));
        r4.setClipToOutline(true);
        GradientDrawable.Orientation r5 = GradientDrawable.Orientation.TOP_BOTTOM;
        if (dark() == false) goto L5;
        int[] r6 = {-12961220, -13882322};
    L6:
        r4.setBackground(new GradientDrawable(r5, r6));
        BackupImageView r7 = new BackupImageView(r12);
        this.cover = r7;
        r7.getImageReceiver().setCrossfadeDuration(220);
        r4.addView(r7, LayoutHelper.createFrame(-1, -1.0f));
        addView(r4, LayoutHelper.createFrame(42, 42.0f, 19, 8.0f, 0.0f, 0.0f, 0.0f));
        LinearLayout r8 = new LinearLayout(r12);
        r8.setOrientation(1);
        TextView r9 = new TextView(r12);
        this.title = r9;
        IosFonts.textViewSetTextSize(r9, 1, 15.0f);
        IosFonts.textViewSetTypeface(r9, IosFonts.semibold());
        r9.setSingleLine(true);
        r9.setEllipsize(TextUtils.TruncateAt.END);
        r8.addView(r9);
        TextView r10 = new TextView(r12);
        this.sub = r10;
        IosFonts.textViewSetTextSize(r10, 1, 13.0f);
        IosFonts.textViewSetTypeface(r10, IosFonts.regular());
        r10.setSingleLine(true);
        r10.setEllipsize(TextUtils.TruncateAt.END);
        r8.addView(r10, LayoutHelper.createLinear(-1, -2, 0.0f, 1.0f, 0.0f, 0.0f));
        addView(r8, LayoutHelper.createFrame(-1, -2.0f, 19, 60.0f, 0.0f, 98.0f, 0.0f));
        ImageView r11 = new ImageView(r12);
        this.playPause = r11;
        r11.setScaleType(ImageView.ScaleType.CENTER);
        r11.setBackground(Theme.createSelectorDrawable(579373192, 1));
        r11.setOnClickListener(new IosgramMiniPlayerStrip$$ExternalSyntheticLambda2());
        addView(r11, LayoutHelper.createFrame(40, 44.0f, 21, 0.0f, 0.0f, 50.0f, 0.0f));
        ImageView r13 = new ImageView(r12);
        this.forward = r13;
        r13.setScaleType(ImageView.ScaleType.CENTER);
        r13.setBackground(Theme.createSelectorDrawable(579373192, 1));
        r13.setOnClickListener(new IosgramMiniPlayerStrip$$ExternalSyntheticLambda3());
        addView(r13, LayoutHelper.createFrame(40, 44.0f, 21, 0.0f, 0.0f, 6.0f, 0.0f));
        setOnClickListener(new IosgramMiniPlayerStrip$$ExternalSyntheticLambda4(this));
        updateColors();
        return;
    L5:
        r6 = new int[]{-1710614, -3026474};
        goto L6
    }

    static /* synthetic */ void lambda$new$1(final View r4) {
        MessageObject r0 = MediaController.getInstance().getPlayingMessageObject();
        if (r0 != null) goto L5;
        return;
    L5:
        r4.animate().scaleX(0.84f).scaleY(0.84f).setDuration(80).withEndAction(new IosgramMiniPlayerStrip$$ExternalSyntheticLambda1(r4)).start();
        if (MediaController.getInstance().isMessagePaused() == false) goto L9;
        MediaController.getInstance().playMessage(r0);
        return;
    L9:
        MediaController.getInstance().pauseMessage(r0);
    }

    static /* synthetic */ void lambda$new$0(View r2) {
        r2.animate().scaleX(1.0f).scaleY(1.0f).setDuration(220).setInterpolator(new OvershootInterpolator(2.5f)).start();
    }

    static /* synthetic */ void lambda$new$3(final View r3) {
        r3.animate().scaleX(0.84f).scaleY(0.84f).setDuration(80).withEndAction(new IosgramMiniPlayerStrip$$ExternalSyntheticLambda0(r3)).start();
        MediaController.getInstance().playNextMessage();
    }

    static /* synthetic */ void lambda$new$2(View r2) {
        r2.animate().scaleX(1.0f).scaleY(1.0f).setDuration(220).setInterpolator(new OvershootInterpolator(2.5f)).start();
    }

    private /* synthetic */ void lambda$new$4(View r1) {
        if (getContext() == null) goto L6;
        IosgramNowPlaying.showFull(getContext());
        return;
    }

    private static boolean dark() {
        return Theme.isCurrentThemeDark();
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void setGlass(Drawable r3) {
        this.glass = r3;
        if ((r3 instanceof BlurredBackgroundDrawable) == false) goto L5;
        ((BlurredBackgroundDrawable) r3).setRadius(AndroidUtilities.dp(29.0f));
    L5:
        setBackground(r3);
        invalidate();
    }

    public void setOnShownChanged(OnShownChanged r1) {
        this.onShownChanged = r1;
    }

    public boolean isShown2() {
        return this.shown;
    }

    public static boolean shouldShow() {
        MessageObject r0 = MediaController.getInstance().getPlayingMessageObject();
        if (r0 != null) goto L5;
        return false;
    L5:
        if (r0.isMusic() == false) goto L10;
        return true;
    L10:
        return false;
    }

    public void updateColors() {
        boolean r0 = dark();
        TextView r1 = this.title;
        int r2 = -1;
        if (r0 == false) goto L5;
        int r4 = -1;
    L6:
        r1.setTextColor(r4);
        TextView r3 = this.sub;
        if (r0 == false) goto L9;
        int r5 = -1712591883;
    L10:
        r3.setTextColor(r5);
        ImageView r6 = this.forward;
        if (r0 == true) goto L13;
        r2 = -16777216;
    L13:
        r6.setImageDrawable(new IosgramMusicGlyph(7, 24, r2));
        this.glyphSet = false;
        update();
        return;
    L9:
        r5 = -1724105661;
        goto L10
    L5:
        r4 = -16777216;
        goto L6
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        this.attached = true;
        int r0 = 0;
    L4:
        if (r0 >= 5) goto L6;
        NotificationCenter r1 = NotificationCenter.getInstance(r0);
        r1.addObserver(this, NotificationCenter.messagePlayingDidStart);
        r1.addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        r1.addObserver(this, NotificationCenter.messagePlayingDidReset);
        r1.addObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        r0 = r0 + 1;
        goto L4
    L6:
        update();
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        int r0 = 0;
        this.attached = false;
    L4:
        if (r0 >= 5) goto L6;
        NotificationCenter r1 = NotificationCenter.getInstance(r0);
        r1.removeObserver(this, NotificationCenter.messagePlayingDidStart);
        r1.removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        r1.removeObserver(this, NotificationCenter.messagePlayingDidReset);
        r1.removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        r0 = r0 + 1;
        goto L4
    }

    public void didReceivedNotification(int r1, int r2, Object... r3) {
        if (r1 != NotificationCenter.messagePlayingProgressDidChanged) goto L6;
        updateProgress();
        return;
    L6:
        update();
    }

    @Override // android.widget.FrameLayout, android.view.View
    protected void onMeasure(int r2, int r3) {
        super.onMeasure(r2, View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(58.0f), 1073741824));
    }

    @Override // android.view.View
    protected void onDraw(Canvas r15) {
        float r0 = getHeight() / 2.0f;
        this.rect.set(0.0f, 0.0f, getWidth(), getHeight());
        this.clip.rewind();
        this.clip.addRoundRect(this.rect, r0, r0, Path.Direction.CW);
        if (this.glass != null) goto L5;
        int r2 = IosGlass.legacyFill(IosGlass.Kind.PANEL, dark(), 0);
        this.fill.setColor(r2);
        r15.drawPath(this.clip, this.fill);
        this.rim.setStyle(Paint.Style.STROKE);
        this.rim.setStrokeWidth(Math.max(1, AndroidUtilities.dp(0.8f)));
        this.rim.setColor(IosGlass.legacyRim(r2, dark()));
        r15.drawPath(this.clip, this.rim);
    L5:
        float r3 = AndroidUtilities.dp(2.0f);
        float r7 = r0 * 0.9f;
        float r9 = getWidth() - r7;
        float r10 = getHeight() - AndroidUtilities.dp(4.5f);
        Paint r1 = this.track;
        if (dark() == false) goto L8;
        int r4 = 587202559;
    L9:
        r1.setColor(r4);
        float r8 = r10 - r3;
        float r11 = r3 / 2.0f;
        r15.drawRoundRect(r7, r8, r9, r10, r11, r11, this.track);
        this.progressPaint.setColor(IosColors.accent());
        float r16 = this.progress;
        if (r16 <= 0.0f) goto L13;
        r15.drawRoundRect(r7, r8, ((r9 - r7) * r16) + r7, r10, r11, r11, this.progressPaint);
        return;
    L13:
        return;
    L8:
        r4 = 369098752;
        goto L9
    }

    private void updateProgress() {
        MessageObject r0 = MediaController.getInstance().getPlayingMessageObject();
        float r1 = 0.0f;
        if (r0 == null) goto L6;
        r1 = Math.max(0.0f, Math.min(1.0f, r0.audioProgress));
    L6:
        if (Math.abs(r1 - this.progress) <= 5.0E-4f) goto L9;
        this.progress = r1;
        invalidate();
        return;
    }

    public void update() {
        MessageObject r0 = MediaController.getInstance().getPlayingMessageObject();
        if (r0 != null) goto L5;
    L7:
        boolean r2 = false;
    L8:
        if (r2 == false) goto L24;
        this.title.setText(r0.getMusicTitle());
        this.sub.setText(r0.getMusicAuthor());
        bindCover(r0);
        boolean r1 = MediaController.getInstance().isMessagePaused();
        if (this.glyphSet == true) goto L12;
    L13:
        this.glyphSet = true;
        this.pausedShown = r1;
        ImageView r3 = this.playPause;
        if (r1 == false) goto L16;
        int r4 = 5;
    L18:
        if (dark() == false) goto L20;
        int r5 = -1;
    L21:
        r3.setImageDrawable(new IosgramMusicGlyph(r4, 22, r5));
    L22:
        updateProgress();
        goto L24
    L20:
        r5 = -16777216;
        goto L21
    L16:
        r4 = 6;
        goto L18
    L12:
        if (r1 == this.pausedShown) goto L22;
    L24:
        if (r2 == this.shown) goto L29;
        this.shown = r2;
        OnShownChanged r6 = this.onShownChanged;
        if (r6 == null) goto L30;
        r6.onShownChanged(r2);
        return;
    L30:
        return;
    L29:
        return;
    L5:
        if (r0.isMusic() == false) goto L7;
        r2 = true;
        goto L8
    }

    @Override // android.view.ViewGroup
    public boolean onInterceptTouchEvent(MotionEvent r5) {
        if (r5.getActionMasked() != 0) goto L6;
        this.swipeDownX = r5.getX();
        this.swipeDownY = r5.getY();
        this.swipingTrack = false;
    L14:
        return super.onInterceptTouchEvent(r5);
    L6:
        if (r5.getActionMasked() != 2) goto L14;
        float r0 = r5.getX() - this.swipeDownX;
        float r1 = r5.getY() - this.swipeDownY;
        if (Math.abs(r0) <= AndroidUtilities.dp(24.0f)) goto L14;
        if (Math.abs(r0) <= (Math.abs(r1) * 1.6f)) goto L14;
        this.swipingTrack = true;
        return true;
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent r6) {
        if (r6.getActionMasked() != 1) goto L15;
        if (this.swipingTrack == false) goto L15;
        this.swipingTrack = false;
        float r0 = r6.getX() - this.swipeDownX;
        if (Math.abs(r0) <= AndroidUtilities.dp(36.0f)) goto L18;
        performHapticFeedback(3);     // Catch: Throwable -> L19
    L10:
        if (r0 >= 0.0f) goto L12;
        MediaController.getInstance().playNextMessage();
    L13:
        return true;
    L12:
        MediaController.getInstance().playPreviousMessage();
    L18:
        return super.onTouchEvent(r6);
    L15:
        if (r6.getActionMasked() != 3) goto L18;
        this.swipingTrack = false;
        goto L18
    }

    private void bindCover(MessageObject r11) {
        TLRPC.Document r1 = r11.getDocument();
        ImageLocation r2 = null;
        if (r1 == null) goto L5;
        String r3 = IosgramMusicEdits.cover(r1.id);
    L6:
        if (r3 != null) goto L8;
        r3 = IosgramCoverCache.get(r11, new IosgramMiniPlayerStrip$$ExternalSyntheticLambda5(this));
    L8:
        StringBuilder r4 = new StringBuilder();
        if (r1 == null) goto L11;
        String r5 = String.valueOf(r1.id);
    L12:
        r4.append(r5);
        if (r3 == null) goto L15;
        String r6 = r3;
    L16:
        r4.append(r6);
        String r7 = r4.toString();
        if (r7.equals(this.boundKey) == false) goto L19;
        return;
    L19:
        this.boundKey = r7;
        if (r3 == null) goto L23;
        this.cover.setImage(ImageLocation.getForPath(r3), "42_42", null, null, null, 0, 1, r11);
        return;
    L23:
        if (r1 == null) goto L25;
        TLRPC.PhotoSize r8 = FileLoader.getClosestPhotoSizeWithSize(r1.thumbs, 360);
    L27:
        if ((r8 instanceof TLRPC.TL_photoSize) == false) goto L29;
    L30:
        r2 = ImageLocation.getForDocument(r8, r1);
    L31:
        ImageLocation r9 = r2;
        if (r9 == null) goto L39;
        String r10 = MessageObject.iosgramStrictArtworkUrl(r1, true);
        boolean r12 = TextUtils.isEmpty(r10);
        BackupImageView r0 = this.cover;
        if (r12 == true) goto L37;
        r0.setImage(ImageLocation.getForPath(r10), "42_42", r9, "42_42", null, 0, 1, r11);
        return;
    L37:
        r0.setImage(r9, "42_42", null, null, null, 0, 1, r11);
        return;
    L39:
        String r13 = r11.getArtworkUrl(true);
        boolean r14 = TextUtils.isEmpty(r13);
        BackupImageView r15 = this.cover;
        if (r14 == true) goto L43;
        r15.setImage(ImageLocation.getForPath(r13), "42_42", null, null, null, 0, 1, r11);
        return;
    L43:
        r15.clearImage();
        return;
    L29:
        if ((r8 instanceof TLRPC.TL_photoSizeProgressive) == false) goto L31;
    L25:
        r8 = null;
        goto L27
    L15:
        r6 = "";
        goto L16
    L11:
        r5 = String.valueOf(r11.getId());
        goto L12
    L5:
        r3 = null;
        goto L6
    }

    private /* synthetic */ void lambda$bindCover$5() {
        this.boundKey = null;
        update();
    }
}
