package org.telegram.ui.iosgram;

import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewPropertyAnimator;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.graphics.ColorUtils;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import androidx.media3.common.C$;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSmoothScroller;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.audioinfo.AudioInfo;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.Theme$;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ShareAlert;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosFonts$$ExternalSyntheticApiModelOutline1;
import org.telegram.ui.ios.IosGlass;
import org.telegram.ui.ios.IosMotion;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramNowPlaying extends BottomSheet implements NotificationCenter.NotificationCenterDelegate, IosgramMusicLikes.Listener {
    private static int A = -16087809;
    private static final int ACTION_BTN = 46;
    private static int BG = -16777216;
    private static final int BOTTOM_BTN = 56;
    private static final int BOTTOM_GLYPH = 34;
    private static final int CONTROLS_H = 88;
    private static int F = 654311423;
    private static int L = 1509949439;
    private static final boolean MENU_BLUR = true;
    private static final int MODE_LYRICS = 1;
    private static final int MODE_MAIN = 0;
    private static final int MODE_QUEUE = 2;
    private static final int ON_ACCENT = -1;
    private static int P = -1;
    private static int S = -1711276033;
    private static final int SEEK_STEP_MS = 15000;
    private static int T3 = 1728053247;
    private static int lastOpenMode;
    private final int account;
    private final LinearLayout actionButtons;
    private final TextView artistView;
    private final AudioManager audioManager;
    private IosgramMaterial.Backdrop backdrop;
    private float backdropAlpha;
    private boolean backgroundFromThumbAllowed;
    private ValueAnimator blurAnimator;
    private final LinearLayout bottomRow;
    private float compact;
    private final TextView compactArtist;
    private final LinearLayout compactBlock;
    private final TextView compactTitle;
    private final LinearLayout controls;
    private float coverCompactScale;
    private float coverCompactT;
    private String coverKey;
    private final ImageView coverPlaceholder;
    private float coverScaleTarget;
    private SpringAnimation coverSpringX;
    private SpringAnimation coverSpringY;
    private final BackupImageView coverView;
    private final FrameLayout coverWrap;
    private MessageObject current;
    private final TextView elapsedView;
    private final ImageView forwardButton;
    private boolean glass;
    private boolean glassNoBlur;
    private final View grabber;
    private long lastUserLyricsScroll;
    private final ImageView likeButton;
    private final IosgramMusicUi.Glyph likeGlyph;
    private int lyricAnchor;
    private final TreeSet<Integer> lyricSel;
    private LinearLayout lyricSelBar;
    private TextView lyricSelCopy;
    private boolean lyricSelecting;
    private IosgramLyrics.Result lyrics;
    private final LyricsAdapter lyricsAdapter;
    private final ImageView lyricsButton;
    private int lyricsIndex;
    private String lyricsKey;
    private final RecyclerListView lyricsList;
    private boolean lyricsLoading;
    private long lyricsSyncOffsetMs;
    private boolean lyricsTouchHeld;
    private int mode;
    private ValueAnimator modeAnimator;
    private final ImageView moreButton;
    private final ImageView nextButton;
    private boolean paused;
    private final ImageView playButton;
    private final ImageView prevButton;
    private final QueueAdapter queueAdapter;
    private final ImageView queueButton;
    private final RecyclerListView queueList;
    private final TextView remainingView;
    private final ImageView rewindButton;
    private final Root root;
    private final IosgramMusicUi.Slider timeline;
    private final LinearLayout titleBlock;
    private final TextView titleView;
    private ArrayList<MessageObject> upNext;
    private boolean volumeDragging;
    private BroadcastReceiver volumeReceiver;
    private final LinearLayout volumeRow;
    private final IosgramMusicUi.Slider volumeSlider;

    private static final class ApplicationLoaderHolder {
        private ApplicationLoaderHolder() {
        }

        static Drawable drawable(int r3) {
            Drawable r4 = ApplicationLoader.applicationContext.getResources().getDrawable(r3).mutate();
            r4.setColorFilter(new PorterDuffColorFilter(IosgramNowPlaying.m3942$$Nest$sfgetP(), PorterDuff.Mode.SRC_IN));
            return r4;
        }
    }

    private static class FadeList extends RecyclerListView {
        private LinearGradient bottom;
        private final int fade;
        private final Paint fadePaint;
        private int gradH;
        private LinearGradient top;

        FadeList(Context r2, int r3) {
            super(r2);
            Paint r4 = new Paint();
            IosFonts.onNewPaint(r4);
            this.fadePaint = r4;
            this.gradH = -1;
            this.fade = r3;
            r4.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        }

        public void draw(Canvas r14) {
            int r0 = getWidth();
            int r1 = getHeight();
            if (r0 <= 0) goto L13;
            if (r1 <= 0) goto L13;
            if (this.gradH == r1) goto L8;
            this.gradH = r1;
            this.top = new LinearGradient(0.0f, 0.0f, 0.0f, this.fade, -16777216, 0, Shader.TileMode.CLAMP);
            float r9 = r1;
            this.bottom = new LinearGradient(0.0f, r9 - (this.fade * 1.6f), 0.0f, r9, 0, -16777216, Shader.TileMode.CLAMP);
        L8:
            float r10 = r0;
            float r11 = r1;
            int r15 = r14.saveLayer(0.0f, 0.0f, r10, r11, null);
            super.draw(r14);
            if (canScrollVertically(-1) == false) goto L11;
            this.fadePaint.setShader(this.top);
            r14.drawRect(0.0f, 0.0f, r10, this.fade, this.fadePaint);
        L11:
            this.fadePaint.setShader(this.bottom);
            r14.drawRect(0.0f, r11 - (this.fade * 1.6f), r10, r11, this.fadePaint);
            r14.restoreToCount(r15);
            return;
        L13:
            super.draw(r14);
        }
    }

    private class LyricsAdapter extends RecyclerListView.SelectionAdapter {
        private static final int TYPE_LINE = 0;
        private static final int TYPE_STATUS = 1;
        final /* synthetic */ IosgramNowPlaying this$0;

        /* synthetic */ LyricsAdapter(IosgramNowPlaying r1, IosgramNowPlayingIA r2) {
            this(r1);
        }

        private LyricsAdapter(IosgramNowPlaying r1) {
            this.this$0 = r1;
        }

        public boolean isEnabled(RecyclerView.ViewHolder r1) {
            if (r1.getItemViewType() == 0) goto L5;
            return false;
        L5:
            if (IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0) == null) goto L10;
            return true;
        L10:
            return false;
        }

        public int getItemCount() {
            if (IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0) != null) goto L5;
        L8:
            return 1;
        L5:
            if (IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0).lines.isEmpty() == true) goto L8;
            return IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0).lines.size() + 1;
        }

        public int getItemViewType(int r2) {
            if (IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0) != null) goto L5;
            return 1;
        L5:
            if (IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0).lines.isEmpty() == false) goto L7;
            return 1;
        L7:
            if (r2 >= IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0).lines.size()) goto L13;
            return 0;
        L13:
            return 1;
        }

        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup r3, int r4) {
            TextView r2 = new TextView(r3.getContext());
            if (r4 != 0) goto L5;
            IosFonts.textViewSetTypeface(r2, IosFonts.bold());
            IosFonts.textViewSetTextSize(r2, 1, 27.0f);
            r2.setLineSpacing(0.0f, 1.05f);
            r2.setPadding(AndroidUtilities.dp(30.0f), AndroidUtilities.dp(9.0f), AndroidUtilities.dp(30.0f), AndroidUtilities.dp(9.0f));
        L6:
            r2.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new RecyclerListView.Holder(r2);
        L5:
            IosFonts.textViewSetTypeface(r2, IosFonts.regular());
            IosFonts.textViewSetTextSize(r2, 1, 13.0f);
            r2.setPadding(AndroidUtilities.dp(30.0f), AndroidUtilities.dp(18.0f), AndroidUtilities.dp(30.0f), AndroidUtilities.dp(18.0f));
            goto L6
        }

        public void onBindViewHolder(RecyclerView.ViewHolder r8, int r9) {
            TextView r0 = (TextView) r8.itemView;
            int r10 = r8.getItemViewType();
            IosgramNowPlaying r1 = this.this$0;
            if (r10 != 0) goto L17;
            IosgramLyrics.Line r11 = IosgramNowPlaying.m3914$$Nest$fgetlyrics(r1).lines.get(r9);
            if (r11.text.isEmpty() == false) goto L7;
            String r12 = " ";
        L8:
            r0.setText(r12);
            bindLineColor(r0, r9);
            if (IosgramNowPlaying.m3913$$Nest$fgetlyricSelecting(this.this$0) == true) goto L11;
        L14:
            r0.setBackground(null);
            return;
        L11:
            if (IosgramNowPlaying.m3911$$Nest$fgetlyricSel(this.this$0).contains(Integer.valueOf(r9)) == false) goto L14;
            GradientDrawable r2 = new GradientDrawable();
            r2.setCornerRadius(AndroidUtilities.dp(12.0f));
            r2.setColor(872415231);
            r0.setBackground(new InsetDrawable(r2, AndroidUtilities.dp(18.0f), AndroidUtilities.dp(2.0f), AndroidUtilities.dp(18.0f), AndroidUtilities.dp(2.0f)));
            return;
        L7:
            r12 = r11.text;
            goto L8
        L17:
            if (IosgramNowPlaying.m3917$$Nest$fgetlyricsLoading(r1) == false) goto L21;
            IosFonts.textViewSetTextSize(r0, 1, 20.0f);
            IosFonts.textViewSetTypeface(r0, IosFonts.semibold());
            r0.setTextColor(IosgramNowPlaying.m3943$$Nest$sfgetS());
            r0.setText(IosgramConfig.t("Поиск текста…", "Looking for lyrics…"));
            return;
        L21:
            if (IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0) != null) goto L23;
        L30:
            IosFonts.textViewSetTextSize(r0, 1, 20.0f);
            IosFonts.textViewSetTypeface(r0, IosFonts.semibold());
            r0.setTextColor(IosgramNowPlaying.m3943$$Nest$sfgetS());
            if (IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0) != null) goto L33;
        L35:
            String r7 = IosgramConfig.t("Текст этой песни не найден", "Lyrics for this song are not available");
        L36:
            r0.setText(r7);
            return;
        L33:
            if (IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0).instrumental == false) goto L35;
            r7 = IosgramConfig.t("Инструментальная композиция", "Instrumental");
            goto L36
        L23:
            if (IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0).lines.isEmpty() == true) goto L30;
            IosFonts.textViewSetTextSize(r0, 1, 13.0f);
            IosFonts.textViewSetTypeface(r0, IosFonts.regular());
            r0.setTextColor(IosgramNowPlaying.m3943$$Nest$sfgetS());
            if (IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0).source != 1) goto L27;
            String r13 = IosgramConfig.t("Текст из тегов файла", "Lyrics from the file tags");
        L28:
            r0.setText(r13);
            return;
        L27:
            r13 = IosgramConfig.t("Текст: LRCLIB (lrclib.net)", "Lyrics: LRCLIB (lrclib.net)");
            goto L28
        }

        public void onBindViewHolder(RecyclerView.ViewHolder r1, int r2, List r3) {
            if (r3.isEmpty() == false) goto L5;
        L8:
            onBindViewHolder(r1, r2);
            return;
        L5:
            if (r1.getItemViewType() != 0) goto L8;
            bindLineColor((TextView) r1.itemView, r2);
        }

        private void bindLineColor(final TextView r5, int r6) {
            if (IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0) != null) goto L5;
        L10:
            int r0 = IosgramNowPlaying.m3942$$Nest$sfgetP();
        L12:
            if (r5.getCurrentTextColor() == r0) goto L15;
            ValueAnimator r1 = ValueAnimator.ofArgb(new int[]{r5.getCurrentTextColor(), r0});
            r1.setDuration(260);
            r1.addUpdateListener(new IosgramNowPlaying$LyricsAdapter$$ExternalSyntheticLambda0(r5));
            r1.start();
        L15:
            if (IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0) != null) goto L17;
        L21:
            float r4 = 0.97f;
        L22:
            r5.setPivotX(AndroidUtilities.dp(30.0f));
            r5.setPivotY(r5.getHeight() / 2.0f);
            r5.animate().scaleX(r4).scaleY(r4).setDuration(260).start();
            return;
        L17:
            if (IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0).synced == false) goto L21;
            if (r6 != IosgramNowPlaying.m3915$$Nest$fgetlyricsIndex(this.this$0)) goto L21;
            r4 = 1.0f;
            goto L22
        L5:
            if (IosgramNowPlaying.m3914$$Nest$fgetlyrics(this.this$0).synced == false) goto L10;
            if (r6 != IosgramNowPlaying.m3915$$Nest$fgetlyricsIndex(this.this$0)) goto L9;
            r0 = IosgramNowPlaying.m3939$$Nest$sfgetA();
            goto L12
        L9:
            r0 = IosgramNowPlaying.m3941$$Nest$sfgetL();
            goto L12
        }

        static /* synthetic */ void lambda$bindLineColor$0(TextView r0, ValueAnimator r1) {
            r0.setTextColor(((Integer) r1.getAnimatedValue()).intValue());
        }
    }

    private class QueueAdapter extends RecyclerListView.SelectionAdapter {
        private static final int TYPE_HEADER = 0;
        private static final int TYPE_TRACK = 1;
        final /* synthetic */ IosgramNowPlaying this$0;

        /* synthetic */ QueueAdapter(IosgramNowPlaying r1, IosgramNowPlayingIA r2) {
            this(r1);
        }

        public int getItemViewType(int r1) {
            if (r1 != 0) goto L5;
            return 0;
        L5:
            return 1;
        }

        private QueueAdapter(IosgramNowPlaying r1) {
            this.this$0 = r1;
        }

        public boolean isEnabled(RecyclerView.ViewHolder r1) {
            if (r1.getItemViewType() != 1) goto L5;
            return true;
        L5:
            return false;
        }

        public int getItemCount() {
            return Math.max(1, IosgramNowPlaying.m3924$$Nest$fgetupNext(this.this$0).size()) + 1;
        }

        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup r2, int r3) {
            if (r3 != 0) goto L4;
            View r4 = new QueueHeader(this.this$0, r2.getContext());
        L5:
            r4.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new RecyclerListView.Holder(r4);
        L4:
            r4 = new TrackCell(this.this$0, r2.getContext());
            goto L5
        }

        public void onBindViewHolder(RecyclerView.ViewHolder r2, int r3) {
            if (r2.getItemViewType() != 0) goto L6;
            ((QueueHeader) r2.itemView).update();
            return;
        L6:
            int r4 = r3 - 1;
            TrackCell r5 = (TrackCell) r2.itemView;
            if (r4 >= IosgramNowPlaying.m3924$$Nest$fgetupNext(this.this$0).size()) goto L9;
            MessageObject r1 = (MessageObject) IosgramNowPlaying.m3924$$Nest$fgetupNext(this.this$0).get(r4);
        L10:
            r5.set(r1);
            return;
        L9:
            r1 = null;
            goto L10
        }
    }

    private class QueueHeader extends LinearLayout {
        private final TextView repeat;
        private final TextView shuffle;
        private final TextView subtitle;
        final /* synthetic */ IosgramNowPlaying this$0;
        private final TextView title;

        public static /* synthetic */ void $r8$lambda$Dw7dcoBwez9JR2SnpKpb2iu22bo(QueueHeader r0, View r1) {
            r0.lambda$new$1(r1);
        }

        /* JADX INFO: renamed from: $r8$lambda$PcASVM7OURMZ0lHaGnoNQ46-6cI, reason: not valid java name */
        public static /* synthetic */ void m3947$r8$lambda$PcASVM7OURMZ0lHaGnoNQ466cI(QueueHeader r0, View r1) {
            r0.lambda$new$0(r1);
        }

        QueueHeader(IosgramNowPlaying r13, Context r14) {
            this.this$0 = r13;
            super(r14);
            setOrientation(1);
            setPadding(AndroidUtilities.dp(28.0f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(28.0f), AndroidUtilities.dp(10.0f));
            LinearLayout r1 = new LinearLayout(r14);
            r1.setOrientation(0);
            r1.setGravity(16);
            LinearLayout r3 = new LinearLayout(r14);
            r3.setOrientation(1);
            TextView r0 = IosgramNowPlaying.m3946$$Nest$smtext(r14, 17.0f, IosFonts.semibold(), IosgramNowPlaying.m3942$$Nest$sfgetP());
            this.title = r0;
            r0.setText(IosgramConfig.t("Далее", "Playing Next"));
            TextView r4 = IosgramNowPlaying.m3946$$Nest$smtext(r14, 14.0f, IosFonts.regular(), IosgramNowPlaying.m3943$$Nest$sfgetS());
            this.subtitle = r4;
            r3.addView(r0);
            r3.addView(r4);
            r1.addView(r3, LayoutHelper.createLinear(0, -2, 1.0f));
            TextView r2 = IosgramNowPlaying.m3933$$Nest$mpill(r13, r14, IosgramConfig.t("Перемешать", "Shuffle"));
            this.shuffle = r2;
            r2.setOnClickListener(new IosgramNowPlaying$QueueHeader$$ExternalSyntheticLambda0(this));
            TextView r15 = IosgramNowPlaying.m3933$$Nest$mpill(r13, r14, IosgramConfig.t("Повтор", "Repeat"));
            this.repeat = r15;
            r15.setOnClickListener(new IosgramNowPlaying$QueueHeader$$ExternalSyntheticLambda1(this));
            LinearLayout r5 = new LinearLayout(r14);
            r5.setOrientation(0);
            r5.addView(r2, LayoutHelper.createLinear(0, 36, 1.0f, 0, 0, 5, 0));
            r5.addView(r15, LayoutHelper.createLinear(0, 36, 1.0f, 5, 0, 0, 0));
            addView(r1, LayoutHelper.createLinear(-1, -2));
            addView(r5, LayoutHelper.createLinear(-1, 36, 0.0f, 12.0f, 0.0f, 0.0f));
        }

        private /* synthetic */ void lambda$new$0(View r2) {
            MediaController r3 = MediaController.getInstance();
            if (SharedConfig.shuffleMusic == false) goto L5;
            int r0 = 0;
        L6:
            r3.setPlaybackOrderType(r0);
            IosgramNowPlaying.m3934$$Nest$mrefreshQueue(this.this$0);
            return;
        L5:
            r0 = 2;
            goto L6
        }

        private /* synthetic */ void lambda$new$1(View r2) {
            int r3 = SharedConfig.repeatMode;
            int r0 = 1;
            if (r3 == 0) goto L7;
            if (r3 != 1) goto L6;
            r0 = 2;
            goto L7
        L6:
            r0 = 0;
        L7:
            SharedConfig.setRepeatMode(r0);
            update();
        }

        void update() {
            MessageObject r0 = IosgramNowPlaying.m3906$$Nest$fgetcurrent(this.this$0);
            if (r0 == null) goto L7;
            long r1 = r0.getDialogId();
            if (r1 == 0) goto L7;
            String r2 = DialogObject.getShortName(r0.currentAccount, r1);
        L8:
            TextView r3 = this.subtitle;
            if (TextUtils.isEmpty(r2) == false) goto L11;
            String r4 = IosgramConfig.t("Из текущего плейлиста", "From the current playlist");
        L12:
            r3.setText(r4);
            boolean r5 = false;
            this.subtitle.setVisibility(0);
            IosgramNowPlaying.m3936$$Nest$msetPillIcon(this.this$0, this.shuffle, R$drawable.iosgram_mp_shuffle);
            IosgramNowPlaying.m3935$$Nest$msetPillActive(this.this$0, this.shuffle, SharedConfig.shuffleMusic);
            int r6 = SharedConfig.repeatMode;
            TextView r7 = this.repeat;
            if (r6 != 2) goto L15;
            String r8 = "Повтор: песня";
            String r9 = "Repeat One";
        L16:
            r7.setText(IosgramConfig.t(r8, r9));
            IosgramNowPlaying r10 = this.this$0;
            TextView r11 = this.repeat;
            if (r6 != 2) goto L19;
            int r12 = R$drawable.iosgram_mp_repeat1;
        L20:
            IosgramNowPlaying.m3936$$Nest$msetPillIcon(r10, r11, r12);
            IosgramNowPlaying r13 = this.this$0;
            TextView r14 = this.repeat;
            if (r6 == 0) goto L23;
            r5 = true;
        L23:
            IosgramNowPlaying.m3935$$Nest$msetPillActive(r13, r14, r5);
            return;
        L19:
            r12 = R$drawable.iosgram_mp_repeat;
            goto L20
        L15:
            r8 = "Повтор";
            r9 = "Repeat";
            goto L16
        L11:
            r4 = IosgramConfig.t("Из чата «", "From “") + r2 + IosgramConfig.t("»", "”");
        L7:
            r2 = null;
            goto L8
        }
    }

    private class Root extends FrameLayout {
        private final RectF big;
        private final Path clip;
        private final RectF clipRect;
        private float compactListTop;
        private float listBottom;
        private final Paint rimPaint;
        private final RectF small;
        final /* synthetic */ IosgramNowPlaying this$0;
        private float titleTop;

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r1) {
            return true;
        }

        Root(IosgramNowPlaying r1, Context r2) {
            this.this$0 = r1;
            super(r2);
            this.big = new RectF();
            this.small = new RectF();
            this.clip = new Path();
            this.clipRect = new RectF();
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.rimPaint = r3;
            setClipChildren(false);
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r8, int r9) {
            int r10 = View.MeasureSpec.getSize(r8);
            setMeasuredDimension(r10, Math.max(AndroidUtilities.dp(480.0f), (View.MeasureSpec.getSize(r9) - AndroidUtilities.statusBarHeight) - AndroidUtilities.dp(6.0f)));
            int r11 = AndroidUtilities.dp(28.0f);
            int r0 = r10 - (r11 << 1);
            measureExactly(IosgramNowPlaying.m3909$$Nest$fgetgrabber(this.this$0), AndroidUtilities.dp(36.0f), AndroidUtilities.dp(5.0f));
            measureExactly(IosgramNowPlaying.m3923$$Nest$fgettitleBlock(this.this$0), (r0 - (AndroidUtilities.dp(46.0f) << 1)) - AndroidUtilities.dp(16.0f), -2);
            measureExactly(IosgramNowPlaying.m3898$$Nest$fgetcompactBlock(this.this$0), (((((r10 - r11) - AndroidUtilities.dp(64.0f)) - AndroidUtilities.dp(14.0f)) - r11) - (AndroidUtilities.dp(46.0f) << 1)) - AndroidUtilities.dp(8.0f), AndroidUtilities.dp(64.0f));
            measureExactly(IosgramNowPlaying.m3910$$Nest$fgetlikeButton(this.this$0), AndroidUtilities.dp(46.0f), AndroidUtilities.dp(46.0f));
            measureExactly(IosgramNowPlaying.m3918$$Nest$fgetmoreButton(this.this$0), AndroidUtilities.dp(46.0f), AndroidUtilities.dp(46.0f));
            measureExactly(IosgramNowPlaying.m3922$$Nest$fgettimeline(this.this$0), r0, AndroidUtilities.dp(26.0f));
            int r1 = r0 / 2;
            measureExactly(IosgramNowPlaying.m3907$$Nest$fgetelapsedView(this.this$0), r1, AndroidUtilities.dp(18.0f));
            measureExactly(IosgramNowPlaying.m3921$$Nest$fgetremainingView(this.this$0), r1, AndroidUtilities.dp(18.0f));
            measureExactly(IosgramNowPlaying.m3899$$Nest$fgetcontrols(this.this$0), AndroidUtilities.dp(8.0f) + r0, AndroidUtilities.dp(88.0f));
            measureExactly(IosgramNowPlaying.m3926$$Nest$fgetvolumeRow(this.this$0), r0, AndroidUtilities.dp(36.0f));
            measureExactly(IosgramNowPlaying.m3896$$Nest$fgetbottomRow(this.this$0), r0 + AndroidUtilities.dp(16.0f), AndroidUtilities.dp(56.0f));
        }

        private void measureExactly(View r2, int r3, int r4) {
            int r5 = View.MeasureSpec.makeMeasureSpec(r3, 1073741824);
            if (r4 != (-2)) goto L5;
            int r1 = 0;
        L6:
            r2.measure(r5, r1);
            return;
        L5:
            r1 = View.MeasureSpec.makeMeasureSpec(r4, 1073741824);
            goto L6
        }

        @Override // android.widget.FrameLayout, android.view.ViewGroup, android.view.View
        protected void onLayout(boolean r11, int r12, int r13, int r14, int r15) {
            int r16 = r14 - r12;
            int r17 = AndroidUtilities.dp(28.0f);
            int r18 = AndroidUtilities.navigationBarHeight;
            IosgramNowPlaying.m3909$$Nest$fgetgrabber(this.this$0).layout((r16 - AndroidUtilities.dp(36.0f)) / 2, AndroidUtilities.dp(8.0f), (AndroidUtilities.dp(36.0f) + r16) / 2, AndroidUtilities.dp(13.0f));
            int r19 = ((r15 - r13) - r18) - AndroidUtilities.dp(14.0f);
            place(IosgramNowPlaying.m3896$$Nest$fgetbottomRow(this.this$0), r17 - AndroidUtilities.dp(8.0f), r19 - AndroidUtilities.dp(56.0f));
            int r110 = r19 - (AndroidUtilities.dp(56.0f) + AndroidUtilities.dp(6.0f));
            place(IosgramNowPlaying.m3926$$Nest$fgetvolumeRow(this.this$0), r17, r110 - AndroidUtilities.dp(36.0f));
            int r111 = r110 - (AndroidUtilities.dp(36.0f) + AndroidUtilities.dp(10.0f));
            place(IosgramNowPlaying.m3899$$Nest$fgetcontrols(this.this$0), r17 - AndroidUtilities.dp(4.0f), r111 - AndroidUtilities.dp(88.0f));
            int r112 = (r111 - (AndroidUtilities.dp(88.0f) + AndroidUtilities.dp(4.0f))) - AndroidUtilities.dp(18.0f);
            place(IosgramNowPlaying.m3907$$Nest$fgetelapsedView(this.this$0), r17, r112);
            place(IosgramNowPlaying.m3921$$Nest$fgetremainingView(this.this$0), r16 / 2, r112);
            place(IosgramNowPlaying.m3922$$Nest$fgettimeline(this.this$0), r17, r112 - AndroidUtilities.dp(26.0f));
            this.titleTop = ((r112 - AndroidUtilities.dp(26.0f)) - AndroidUtilities.dp(14.0f)) - IosgramNowPlaying.m3923$$Nest$fgettitleBlock(this.this$0).getMeasuredHeight();
            place(IosgramNowPlaying.m3923$$Nest$fgettitleBlock(this.this$0), (r16 - IosgramNowPlaying.m3923$$Nest$fgettitleBlock(this.this$0).getMeasuredWidth()) / 2, (int) this.titleTop);
            this.listBottom = (r112 - AndroidUtilities.dp(26.0f)) - AndroidUtilities.dp(8.0f);
            int r113 = AndroidUtilities.dp(34.0f);
            int r114 = (((int) this.titleTop) - AndroidUtilities.dp(26.0f)) - r113;
            int r1 = Math.max(AndroidUtilities.dp(120.0f), Math.min(r16 - (r17 << 1), r114));
            float r4 = (r16 - r1) / 2.0f;
            float r6 = r113 + Math.max(0.0f, (r114 - r1) / 2.0f);
            float r7 = r1;
            this.big.set(r4, r6, r4 + r7, r6 + r7);
            this.small.set(r17, AndroidUtilities.dp(4.0f) + r113, r17 + AndroidUtilities.dp(64.0f), (r113 + AndroidUtilities.dp(4.0f)) + AndroidUtilities.dp(64.0f));
            IosgramNowPlaying.m3905$$Nest$fgetcoverWrap(this.this$0).measure(View.MeasureSpec.makeMeasureSpec(r1, 1073741824), View.MeasureSpec.makeMeasureSpec(r1, 1073741824));
            IosgramNowPlaying.m3905$$Nest$fgetcoverWrap(this.this$0).layout((int) this.big.left, (int) this.big.top, (int) this.big.right, (int) this.big.bottom);
            float r8 = r7 / 2.0f;
            IosgramNowPlaying.m3905$$Nest$fgetcoverWrap(this.this$0).setPivotX(r8);
            IosgramNowPlaying.m3905$$Nest$fgetcoverWrap(this.this$0).setPivotY(r8);
            place(IosgramNowPlaying.m3898$$Nest$fgetcompactBlock(this.this$0), ((int) this.small.right) + AndroidUtilities.dp(14.0f), (int) this.small.top);
            float r115 = this.small.bottom + AndroidUtilities.dp(14.0f);
            this.compactListTop = r115;
            int r116 = (int) (this.listBottom - r115);
            RecyclerListView[] r117 = {IosgramNowPlaying.m3916$$Nest$fgetlyricsList(this.this$0), IosgramNowPlaying.m3920$$Nest$fgetqueueList(this.this$0)};
            int r118 = 0;
        L3:
            if (r118 >= 2) goto L5;
            RecyclerListView r5 = r117[r118];
            r5.measure(View.MeasureSpec.makeMeasureSpec(r16, 1073741824), View.MeasureSpec.makeMeasureSpec(Math.max(AndroidUtilities.dp(80.0f), r116), 1073741824));
            float r9 = this.compactListTop;
            r5.layout(0, (int) r9, r16, ((int) r9) + r5.getMeasuredHeight());
            r118 = r118 + 1;
            goto L3
        L5:
            IosgramNowPlaying.m3916$$Nest$fgetlyricsList(this.this$0).setPadding(0, AndroidUtilities.dp(8.0f), 0, (int) (r116 * 0.55f));
            if (IosgramNowPlaying.m3912$$Nest$fgetlyricSelBar(this.this$0) == null) goto L8;
            IosgramNowPlaying.m3912$$Nest$fgetlyricSelBar(this.this$0).measure(View.MeasureSpec.makeMeasureSpec(r16, Integer.MIN_VALUE), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(44.0f), 1073741824));
            int r119 = IosgramNowPlaying.m3912$$Nest$fgetlyricSelBar(this.this$0).getMeasuredWidth();
            int r120 = (((int) this.listBottom) - AndroidUtilities.dp(44.0f)) - AndroidUtilities.dp(4.0f);
            IosgramNowPlaying.m3912$$Nest$fgetlyricSelBar(this.this$0).layout((r16 - r119) / 2, r120, (r16 + r119) / 2, AndroidUtilities.dp(44.0f) + r120);
        L8:
            applyCompact();
        }

        private void place(View r2, int r3, int r4) {
            r2.layout(r3, r4, r2.getMeasuredWidth() + r3, r2.getMeasuredHeight() + r4);
        }

        void applyCompact() {
            float r0 = IosgramNowPlaying.m3897$$Nest$fgetcompact(this.this$0);
            if (this.big.width() > 0.0f) goto L6;
            return;
        L6:
            if (r0 <= 0.0f) goto L8;
            float r1 = 1.0f;
        L10:
            if (r0 <= 0.0f) goto L12;
        L16:
            float r4 = this.small.width() / this.big.width();
            float r2 = r1 + ((r4 - r1) * r0);
            float r5 = this.big.centerX() + ((this.small.centerX() - this.big.centerX()) * r0);
            float r6 = this.big.centerY() + ((this.small.centerY() - this.big.centerY()) * r0);
            IosgramNowPlaying.m3905$$Nest$fgetcoverWrap(this.this$0).setScaleX(r2);
            IosgramNowPlaying.m3905$$Nest$fgetcoverWrap(this.this$0).setScaleY(r2);
            if (IosgramNowPlaying.m3901$$Nest$fgetcoverCompactT(this.this$0) == r0) goto L19;
        L20:
            IosgramNowPlaying.m3928$$Nest$fputcoverCompactT(this.this$0, r0);
            IosgramNowPlaying.m3927$$Nest$fputcoverCompactScale(this.this$0, r4);
            IosgramNowPlaying.m3905$$Nest$fgetcoverWrap(this.this$0).invalidateOutline();
        L21:
            IosgramNowPlaying.m3905$$Nest$fgetcoverWrap(this.this$0).setTranslationX(r5 - this.big.centerX());
            IosgramNowPlaying.m3905$$Nest$fgetcoverWrap(this.this$0).setTranslationY(r6 - this.big.centerY());
            float r7 = r0 * 2.0f;
            IosgramNowPlaying.m3923$$Nest$fgettitleBlock(this.this$0).setAlpha(Math.max(0.0f, 1.0f - r7));
            IosgramNowPlaying.m3923$$Nest$fgettitleBlock(this.this$0).setTranslationY((-AndroidUtilities.dp(16.0f)) * r0);
            LinearLayout r3 = IosgramNowPlaying.m3923$$Nest$fgettitleBlock(this.this$0);
            int r8 = 4;
            if (r0 < 0.99f) goto L24;
            int r9 = 4;
        L25:
            r3.setVisibility(r9);
            IosgramNowPlaying.m3898$$Nest$fgetcompactBlock(this.this$0).setAlpha(Math.max(0.0f, r7 - 1.0f));
            LinearLayout r10 = IosgramNowPlaying.m3898$$Nest$fgetcompactBlock(this.this$0);
            if (r0 <= 0.01f) goto L28;
            r8 = 0;
        L28:
            r10.setVisibility(r8);
            int r11 = getWidth();
            int r12 = AndroidUtilities.dp(28.0f);
            int r13 = AndroidUtilities.dp(46.0f);
            float r14 = this.titleTop + ((IosgramNowPlaying.m3923$$Nest$fgettitleBlock(this.this$0).getMeasuredHeight() - r13) / 2.0f);
            float r15 = this.small.centerY() - (r13 / 2.0f);
            float r16 = r12 - AndroidUtilities.dp(6.0f);
            int r17 = r11 - r12;
            float r18 = (r17 - (r13 << 1)) - AndroidUtilities.dp(4.0f);
            int r19 = r17 - r13;
            float r20 = AndroidUtilities.dp(6.0f) + r19;
            float r21 = r19 + AndroidUtilities.dp(6.0f);
            int r22 = (int) r16;
            int r110 = (int) r14;
            int r111 = r110 + r13;
            IosgramNowPlaying.m3910$$Nest$fgetlikeButton(this.this$0).layout(r22, r110, r22 + r13, r111);
            IosgramNowPlaying.m3910$$Nest$fgetlikeButton(this.this$0).setTranslationX((r18 - r16) * r0);
            float r23 = (r15 - r14) * r0;
            IosgramNowPlaying.m3910$$Nest$fgetlikeButton(this.this$0).setTranslationY(r23);
            int r24 = (int) r20;
            IosgramNowPlaying.m3918$$Nest$fgetmoreButton(this.this$0).layout(r24, r110, r13 + r24, r111);
            IosgramNowPlaying.m3918$$Nest$fgetmoreButton(this.this$0).setTranslationX((r21 - r20) * r0);
            IosgramNowPlaying.m3918$$Nest$fgetmoreButton(this.this$0).setTranslationY(r23);
            return;
        L24:
            r9 = 0;
            goto L25
        L19:
            if (IosgramNowPlaying.m3900$$Nest$fgetcoverCompactScale(this.this$0) == r4) goto L21;
        L12:
            if (IosgramNowPlaying.m3904$$Nest$fgetcoverSpringX(this.this$0) == null) goto L16;
            if (IosgramNowPlaying.m3904$$Nest$fgetcoverSpringX(this.this$0).isRunning() == false) goto L16;
            r1 = IosgramNowPlaying.m3905$$Nest$fgetcoverWrap(this.this$0).getScaleX();
            goto L16
        L8:
            r1 = IosgramNowPlaying.m3903$$Nest$fgetcoverScaleTarget(this.this$0);
            goto L10
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void dispatchDraw(Canvas r6) {
            this.clipRect.set(0.0f, 0.0f, getWidth(), getHeight() + AndroidUtilities.dp(38.0f));
            this.clip.reset();
            this.clip.addRoundRect(this.clipRect, AndroidUtilities.dp(38.0f), AndroidUtilities.dp(38.0f), Path.Direction.CW);
            r6.save();
            r6.clipPath(this.clip);
            if (IosgramNowPlaying.m3894$$Nest$fgetbackdrop(this.this$0) == null) goto L5;
            IosgramNowPlaying.m3894$$Nest$fgetbackdrop(this.this$0).draw(r6, this, IosgramNowPlaying.m3895$$Nest$fgetbackdropAlpha(this.this$0));
        L5:
            r6.drawColor(IosgramNowPlaying.m3932$$Nest$mglassFill(this.this$0));
            super.dispatchDraw(r6);
            r6.restore();
            if (IosgramNowPlaying.m3908$$Nest$fgetglass(this.this$0) == false) goto L8;
        L10:
            this.rimPaint.setStyle(Paint.Style.STROKE);
            boolean r2 = true;
            this.rimPaint.setStrokeWidth(Math.max(1, AndroidUtilities.dp(0.8f)));
            Paint r0 = this.rimPaint;
            int r1 = IosgramNowPlaying.m3932$$Nest$mglassFill(this.this$0);
            if (AndroidUtilities.computePerceivedBrightness(IosgramNowPlaying.m3942$$Nest$sfgetP()) > 0.5f) goto L13;
            r2 = false;
        L13:
            r0.setColor(IosGlass.legacyRim(r1, r2));
            r6.drawPath(this.clip, this.rimPaint);
            return;
        L8:
            if (IosgramNowPlaying.m3894$$Nest$fgetbackdrop(this.this$0) != null) goto L10;
        }
    }

    private static class SkipGlyph extends Drawable {
        private final Drawable arrow;
        private final Paint textPaint;

        @Override // android.graphics.drawable.Drawable
        public int getOpacity() {
            return -3;
        }

        @Override // android.graphics.drawable.Drawable
        public void setColorFilter(ColorFilter r1) {
        }

        SkipGlyph(boolean r3) {
            Paint r0 = new Paint(1);
            IosFonts.onNewPaint(r0);
            this.textPaint = r0;
            if (r3 == false) goto L5;
            int r4 = R$drawable.ios_media_gallery_forwardbutton;
        L6:
            this.arrow = ApplicationLoaderHolder.drawable(r4);
            r0.setColor(IosgramNowPlaying.m3942$$Nest$sfgetP());
            IosFonts.paintSetTypeface(r0, IosFonts.semibold());
            r0.setTextAlign(Paint.Align.CENTER);
            return;
        L5:
            r4 = R$drawable.ios_media_gallery_backwardbutton;
            goto L6
        }

        @Override // android.graphics.drawable.Drawable
        public void draw(Canvas r8) {
            Rect r0 = getBounds();
            int r1 = Math.min(r0.width(), r0.height());
            int r3 = r1 / 2;
            int r2 = r0.centerX() - r3;
            int r4 = r0.centerY() - r3;
            this.arrow.setBounds(r2, r4, r2 + r1, r4 + r1);
            this.arrow.draw(r8);
            float r5 = r1;
            IosFonts.paintSetTextSize(this.textPaint, 0.3f * r5);
            r8.drawText("15", r0.centerX(), r0.centerY() + (r5 * 0.115f), this.textPaint);
        }

        @Override // android.graphics.drawable.Drawable
        public void setAlpha(int r2) {
            this.arrow.setAlpha(r2);
            this.textPaint.setAlpha(r2);
        }

        @Override // android.graphics.drawable.Drawable
        public int getIntrinsicWidth() {
            return AndroidUtilities.dp(30.0f);
        }

        @Override // android.graphics.drawable.Drawable
        public int getIntrinsicHeight() {
            return AndroidUtilities.dp(30.0f);
        }
    }

    private class TrackCell extends FrameLayout {
        private final TextView artist;
        private final BackupImageView image;
        private MessageObject mo;
        private final ImageView placeholder;
        final /* synthetic */ IosgramNowPlaying this$0;
        private final TextView title;

        public static /* synthetic */ void $r8$lambda$EYKdGU1YgYWabUpoKyA2g_vjCX4(TrackCell r0, MessageObject r1) {
            r0.lambda$set$0(r1);
        }

        TrackCell(final IosgramNowPlaying r14, Context r15) {
            this.this$0 = r14;
            super(r15);
            setPadding(AndroidUtilities.dp(28.0f), AndroidUtilities.dp(7.0f), AndroidUtilities.dp(20.0f), AndroidUtilities.dp(7.0f));
            FrameLayout r0 = new FrameLayout(r15);
            r0.setOutlineProvider(new AnonymousClass1(this, r14));
            r0.setClipToOutline(true);
            ImageView r1 = new ImageView(r15);
            this.placeholder = r1;
            r1.setScaleType(ImageView.ScaleType.CENTER);
            r1.setImageDrawable(new IosgramMusicUi.Glyph(7, 22, IosgramNowPlaying.m3943$$Nest$sfgetS()));
            r1.setBackgroundColor(IosgramNowPlaying.m3940$$Nest$sfgetF());
            r0.addView(r1, LayoutHelper.createFrame(-1, -1.0f));
            View r2 = new BackupImageView(r15);
            this.image = r2;
            r0.addView(r2, LayoutHelper.createFrame(-1, -1.0f));
            addView(r0, LayoutHelper.createFrame(48, 48, 19));
            LinearLayout r3 = new LinearLayout(r15);
            r3.setOrientation(1);
            TextView r16 = IosgramNowPlaying.m3946$$Nest$smtext(r15, 16.0f, IosFonts.semibold(), IosgramNowPlaying.m3942$$Nest$sfgetP());
            this.title = r16;
            TextView r4 = IosgramNowPlaying.m3946$$Nest$smtext(r15, 14.0f, IosFonts.regular(), IosgramNowPlaying.m3943$$Nest$sfgetS());
            this.artist = r4;
            r3.addView(r16);
            r3.addView(r4);
            addView(r3, LayoutHelper.createFrame(-1, -2.0f, 16, 62.0f, 0.0f, 40.0f, 0.0f));
            ImageView r17 = new ImageView(r15);
            r17.setImageDrawable(new IosgramMusicUi.Glyph(6, 22, IosgramNowPlaying.m3944$$Nest$sfgetT3()));
            r17.setScaleType(ImageView.ScaleType.CENTER);
            addView(r17, LayoutHelper.createFrame(32, 48, 21));
            setBackground(Theme.createSelectorDrawable(IosgramNowPlaying.m3940$$Nest$sfgetF(), 2));
        }

        void set(final MessageObject r7) {
            this.mo = r7;
            TextView r0 = this.title;
            if (r7 != null) goto L6;
            r0.setText(IosgramConfig.t("Больше ничего нет", "Nothing else in the queue"));
            this.artist.setText(IosgramConfig.t("Включите «Повтор», чтобы плейлист играл по кругу", "Turn on Repeat to loop the playlist"));
            this.image.setImageDrawable(null);
            return;
        L6:
            r0.setText(r7.getMusicTitle());
            this.artist.setText(r7.getMusicAuthor());
            TLRPC.Document r1 = r7.getDocument();
            if (r1 == null) goto L9;
            TLRPC.PhotoSize r2 = FileLoader.getClosestPhotoSizeWithSize(r1.thumbs, 320);
        L11:
            if ((r2 instanceof TLRPC.TL_photoSize) == false) goto L13;
        L15:
            if (r1 == null) goto L17;
            String r3 = IosgramMusicEdits.cover(r1.id);
        L18:
            if (r3 != null) goto L20;
            String r4 = IosgramCoverCache.get(r7, new IosgramNowPlaying$TrackCell$$ExternalSyntheticLambda0(this, r7));
        L22:
            if (r3 == null) goto L25;
            Drawable r5 = (Drawable) null;
            this.image.setImage(ImageLocation.getForPath(r3), "48_48", null, r7);
            return;
        L25:
            if (r4 == null) goto L28;
            Drawable r6 = (Drawable) null;
            this.image.setImage(ImageLocation.getForPath(r4), "48_48", null, r7);
            return;
        L28:
            if (r2 == null) goto L31;
            BackupImageView r8 = this.image;
            ImageLocation r9 = ImageLocation.getForDocument(r2, r1);
            Drawable r10 = (Drawable) null;
            r8.setImage(r9, "48_48", null, r7);
            return;
        L31:
            String r11 = r7.getArtworkUrl(false);
            BackupImageView r12 = this.image;
            if (r11 == null) goto L35;
            Drawable r13 = (Drawable) null;
            r12.setImage(ImageLocation.getForPath(r11), "48_48", null, r7);
            return;
        L35:
            r12.setImageDrawable(null);
            return;
        L20:
            r4 = null;
            goto L22
        L17:
            r3 = null;
            goto L18
        L13:
            if ((r2 instanceof TLRPC.TL_photoSizeProgressive) == true) goto L15;
            r2 = null;
            goto L15
        L9:
            r2 = null;
            goto L11
        }

        private /* synthetic */ void lambda$set$0(MessageObject r2) {
            if (this.mo != r2) goto L6;
            set(r2);
            return;
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r2, int r3) {
            super.onMeasure(r2, View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(62.0f), 1073741824));
        }
    }

    private static class VGlyph extends Drawable {
        private Drawable d;
        private int res;
        private final int size;

        @Override // android.graphics.drawable.Drawable
        public int getOpacity() {
            return -3;
        }

        @Override // android.graphics.drawable.Drawable
        public void setColorFilter(ColorFilter r1) {
        }

        VGlyph(Context r1, int r2, int r3, int r4) {
            this.res = r2;
            this.d = r1.getResources().getDrawable(r2).mutate();
            this.size = AndroidUtilities.dp(r3);
            setColor(r4);
        }

        void setRes(Context r2, int r3) {
            if (r3 != this.res) goto L5;
            return;
        L5:
            this.res = r3;
            this.d = r2.getResources().getDrawable(r3).mutate();
            invalidateSelf();
        }

        void setColor(int r4) {
            this.d.setColorFilter(new PorterDuffColorFilter(r4, PorterDuff.Mode.SRC_IN));
            invalidateSelf();
        }

        @Override // android.graphics.drawable.Drawable
        public void draw(Canvas r3) {
            this.d.setBounds(getBounds());
            this.d.draw(r3);
        }

        @Override // android.graphics.drawable.Drawable
        public int getIntrinsicWidth() {
            return this.size;
        }

        @Override // android.graphics.drawable.Drawable
        public int getIntrinsicHeight() {
            return this.size;
        }

        @Override // android.graphics.drawable.Drawable
        public void setAlpha(int r1) {
            this.d.setAlpha(r1);
        }
    }

    /* JADX INFO: renamed from: $r8$lambda$-APTseO-k8gVSAxsLb29PR5Rulc, reason: not valid java name */
    public static /* synthetic */ void m3877$r8$lambda$APTseOk8gVSAxsLb29PR5Rulc(IosgramNowPlaying r0) {
        r0.lambda$new$19();
    }

    /* JADX INFO: renamed from: $r8$lambda$3NyPRxy9Q1PISknU6c5Wonvv_-8, reason: not valid java name */
    public static /* synthetic */ void m3878$r8$lambda$3NyPRxy9Q1PISknU6c5Wonvv_8(IosgramNowPlaying r0, View r1) {
        r0.lambda$ensureLyricSelBar$42(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$4RX1lk-2rHhv8Cx5pKscEAQvntI, reason: not valid java name */
    public static /* synthetic */ void m3879$r8$lambda$4RX1lk2rHhv8Cx5pKscEAQvntI(IosgramNowPlaying r0, View r1, int r2) {
        r0.lambda$new$13(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$6nE7DrfYVc-SEGLZ9C8aHzvwY_w, reason: not valid java name */
    public static /* synthetic */ void m3880$r8$lambda$6nE7DrfYVcSEGLZ9C8aHzvwY_w(IosgramNowPlaying r0, View r1) {
        r0.lambda$new$11(r1);
    }

    public static /* synthetic */ void $r8$lambda$94vhKRf0vSdLZ7dDkLZqqEckGJU(IosgramNowPlaying r0, View r1) {
        r0.lambda$new$2(r1);
    }

    public static /* synthetic */ void $r8$lambda$9AR1AEQIHJAHRuR_mwSPvt7o77I(IosgramNowPlaying r0) {
        r0.lambda$stopLyricSelection$40();
    }

    public static /* synthetic */ void $r8$lambda$B10kuDff9_y_MZsG5CLvMJiAp1Y(IosgramNowPlaying r0, MessageObject r1) {
        r0.lambda$showMore$31(r1);
    }

    public static /* synthetic */ void $r8$lambda$B4CGMhsBZS7qGNoq8cQqtLSPJS0(IosgramNowPlaying r0, MessageObject r1) {
        r0.lambda$showMore$30(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$EiJRRUOrVMR4TRBFGA-hm4Y13xM, reason: not valid java name */
    public static /* synthetic */ void m3881$r8$lambda$EiJRRUOrVMR4TRBFGAhm4Y13xM(IosgramNowPlaying r0, View r1) {
        r0.lambda$new$9(r1);
    }

    public static /* synthetic */ void $r8$lambda$EizRNhJzopgDUqHyzNMblQ2z8jA(IosgramNowPlaying r0, View r1) {
        r0.lambda$new$0(r1);
    }

    public static /* synthetic */ void $r8$lambda$I1sab8pt5G7e1FGHX0wVAAGW_F4(IosgramNowPlaying r0, int r1) {
        r0.lambda$new$15(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$ITag0hd-ZH_otwL1PYanE4HnvR8, reason: not valid java name */
    public static /* synthetic */ boolean m3882$r8$lambda$ITag0hdZH_otwL1PYanE4HnvR8(IosgramNowPlaying r0, View r1, MotionEvent r2) {
        return r0.lambda$new$21(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$KFAw24pVRBv2AMSESLKZkic3Ruo(IosgramNowPlaying r0, View r1) {
        r0.lambda$new$8(r1);
    }

    public static /* synthetic */ void $r8$lambda$KQ2Hy57Yo3d5twKDFQU65iBMsAY(IosgramNowPlaying r0, IosgramMaterial.Backdrop r1) {
        r0.lambda$enableGlass$25(r1);
    }

    public static /* synthetic */ void $r8$lambda$OeB6TgpqqtnqAf0DFpRcTPY6fDk(IosgramNowPlaying r0, View r1) {
        r0.lambda$new$3(r1);
    }

    public static /* synthetic */ void $r8$lambda$QFSOckHGC487Fysbcxk_9cStp4w(IosgramNowPlaying r0) {
        r0.lambda$showMore$34();
    }

    /* JADX INFO: renamed from: $r8$lambda$RUPcieRQruk-NYjPSM9n4noD5Do, reason: not valid java name */
    public static /* synthetic */ void m3883$r8$lambda$RUPcieRQrukNYjPSM9n4noD5Do(IosgramNowPlaying r0) {
        r0.lambda$didReceivedNotification$27();
    }

    public static /* synthetic */ void $r8$lambda$RcrdC581c871Y5QX2598k8yfugs(IosgramNowPlaying r0) {
        r0.showCrossfadeMenu();
    }

    public static /* synthetic */ void $r8$lambda$T5TWlcuGS2MlAkY9TAiuJ2rs56o(IosgramNowPlaying r0, ValueAnimator r1) {
        r0.lambda$setMode$37(r1);
    }

    public static /* synthetic */ void $r8$lambda$Vc_SW2ZPBm608wjGFE3VBsUAOl8(IosgramNowPlaying r0) {
        r0.lambda$showMore$32();
    }

    public static /* synthetic */ void $r8$lambda$VdiUF6v9R2d5_BlUSs0weNyaFvM(IosgramNowPlaying r0, int r1) {
        r0.lambda$new$23(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$X-2np16OhvjGD3TNrZRIWrHSL4s, reason: not valid java name */
    public static /* synthetic */ void m3884$r8$lambda$X2np16OhvjGD3TNrZRIWrHSL4s(IosgramNowPlaying r0, int r1) {
        r0.lambda$showCrossfadeMenu$35(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$X7aRC-h8l5d5V-eTfDMXQlmgYUU, reason: not valid java name */
    public static /* synthetic */ void m3885$r8$lambda$X7aRCh8l5d5VeTfDMXQlmgYUU(IosgramNowPlaying r0) {
        r0.lambda$loadLyrics$38();
    }

    public static /* synthetic */ void $r8$lambda$XNSh31olPOFgyx3Hkmsvni7S8zA(IosgramNowPlaying r0, RecyclerListView r1) {
        r0.lambda$setMode$36(r1);
    }

    public static /* synthetic */ void $r8$lambda$Xk9JXJlF2dmgu1LLdFiTRpHL8sA(IosgramNowPlaying r0, View r1) {
        r0.lambda$new$1(r1);
    }

    public static /* synthetic */ void $r8$lambda$XvGYPy3L1pPo6xr5Q9szUTOLVrU(IosgramNowPlaying r0, View r1) {
        r0.lambda$new$6(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$Z-i99V12xP39RH2ujeNT5zz5_Ds, reason: not valid java name */
    public static /* synthetic */ void m3886$r8$lambda$Zi99V12xP39RH2ujeNT5zz5_Ds(IosgramNowPlaying r0, int r1, ValueAnimator r2) {
        r0.lambda$animateBlur$26(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$Zzhc6vikzlINhDflSysjqbP5LvM(IosgramNowPlaying r0) {
        r0.showSpeed();
    }

    public static /* synthetic */ void $r8$lambda$b_F4vOzJbXy_bUrsZs6i_Q5aQj8(IosgramNowPlaying r0, View r1) {
        r0.lambda$ensureLyricSelBar$41(r1);
    }

    public static /* synthetic */ void $r8$lambda$fGlUV6L2fUcxvHvRhzG9Od9zJwg(IosgramNowPlaying r0, ValueAnimator r1) {
        r0.lambda$enableGlass$24(r1);
    }

    public static /* synthetic */ void $r8$lambda$lF0IHrFNMfamok35HisSMGIHRRI(IosgramNowPlaying r0, View r1) {
        r0.lambda$new$4(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$lFQHlWHblYTiPRXz-0TT156N7ZY, reason: not valid java name */
    public static /* synthetic */ void m3887$r8$lambda$lFQHlWHblYTiPRXz0TT156N7ZY(IosgramNowPlaying r0, String r1, IosgramLyrics.Result r2) {
        r0.lambda$loadLyrics$39(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$lWrMADgwvfvY9DMd-n2_phgUJss, reason: not valid java name */
    public static /* synthetic */ void m3888$r8$lambda$lWrMADgwvfvY9DMdn2_phgUJss(IosgramNowPlaying r0) {
        r0.lambda$showMore$33();
    }

    public static /* synthetic */ void $r8$lambda$lnApc_zyF10FqK87Wbgikh_XCxE(IosgramNowPlaying r0, ValueAnimator r1) {
        r0.lambda$animateCoverScale$29(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$oB7JgNhMga_QSHcL-he-ikMf5lw, reason: not valid java name */
    public static /* synthetic */ void m3889$r8$lambda$oB7JgNhMga_QSHcLheikMf5lw(IosgramNowPlaying r0, View r1) {
        r0.lambda$new$12(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$qozazL-mNt_YBGf6UWJhBwUcaLY, reason: not valid java name */
    public static /* synthetic */ boolean m3890$r8$lambda$qozazLmNt_YBGf6UWJhBwUcaLY(IosgramNowPlaying r0, View r1, int r2) {
        return r0.lambda$new$20(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$rJWZr3DiS28j_p4a6pXUWFvMPXY(IosgramNowPlaying r0) {
        r0.lambda$new$16();
    }

    /* JADX INFO: renamed from: $r8$lambda$rcoqJe1j-zGEubSseE8f9PTwQM8, reason: not valid java name */
    public static /* synthetic */ void m3891$r8$lambda$rcoqJe1jzGEubSseE8f9PTwQM8(IosgramNowPlaying r0, String r1) {
        r0.lambda$new$14(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$sL2y-Yf9gMWJq_2JDQEZ0Eod8Y0, reason: not valid java name */
    public static /* synthetic */ void m3892$r8$lambda$sL2yYf9gMWJq_2JDQEZ0Eod8Y0(IosgramNowPlaying r0, View r1, int r2) {
        r0.lambda$new$22(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$vqptRn7litAmnANuTwLKGCDARNo(IosgramNowPlaying r0) {
        r0.lambda$new$18();
    }

    public static /* synthetic */ void $r8$lambda$wa4NZ3QL83Y89aFNA2xduBOYAU4(IosgramNowPlaying r0, View r1) {
        r0.lambda$new$10(r1);
    }

    public static /* synthetic */ void $r8$lambda$yzcOundf2olhe1Wmh1l6yXhdB98(IosgramNowPlaying r0) {
        r0.lambda$new$17();
    }

    /* JADX INFO: renamed from: $r8$lambda$zkaW_nNPz5u-3unwejeemO5zodM, reason: not valid java name */
    public static /* synthetic */ void m3893$r8$lambda$zkaW_nNPz5u3unwejeemO5zodM(IosgramNowPlaying r0, String r1) {
        r0.lambda$updateCover$28(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetbackdrop, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramMaterial.Backdrop m3894$$Nest$fgetbackdrop(IosgramNowPlaying r0) {
        return r0.backdrop;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetbackdropAlpha, reason: not valid java name */
    static /* bridge */ /* synthetic */ float m3895$$Nest$fgetbackdropAlpha(IosgramNowPlaying r0) {
        return r0.backdropAlpha;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetbottomRow, reason: not valid java name */
    static /* bridge */ /* synthetic */ LinearLayout m3896$$Nest$fgetbottomRow(IosgramNowPlaying r0) {
        return r0.bottomRow;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcompact, reason: not valid java name */
    static /* bridge */ /* synthetic */ float m3897$$Nest$fgetcompact(IosgramNowPlaying r0) {
        return r0.compact;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcompactBlock, reason: not valid java name */
    static /* bridge */ /* synthetic */ LinearLayout m3898$$Nest$fgetcompactBlock(IosgramNowPlaying r0) {
        return r0.compactBlock;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcontrols, reason: not valid java name */
    static /* bridge */ /* synthetic */ LinearLayout m3899$$Nest$fgetcontrols(IosgramNowPlaying r0) {
        return r0.controls;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcoverCompactScale, reason: not valid java name */
    static /* bridge */ /* synthetic */ float m3900$$Nest$fgetcoverCompactScale(IosgramNowPlaying r0) {
        return r0.coverCompactScale;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcoverCompactT, reason: not valid java name */
    static /* bridge */ /* synthetic */ float m3901$$Nest$fgetcoverCompactT(IosgramNowPlaying r0) {
        return r0.coverCompactT;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcoverPlaceholder, reason: not valid java name */
    static /* bridge */ /* synthetic */ ImageView m3902$$Nest$fgetcoverPlaceholder(IosgramNowPlaying r0) {
        return r0.coverPlaceholder;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcoverScaleTarget, reason: not valid java name */
    static /* bridge */ /* synthetic */ float m3903$$Nest$fgetcoverScaleTarget(IosgramNowPlaying r0) {
        return r0.coverScaleTarget;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcoverSpringX, reason: not valid java name */
    static /* bridge */ /* synthetic */ SpringAnimation m3904$$Nest$fgetcoverSpringX(IosgramNowPlaying r0) {
        return r0.coverSpringX;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcoverWrap, reason: not valid java name */
    static /* bridge */ /* synthetic */ FrameLayout m3905$$Nest$fgetcoverWrap(IosgramNowPlaying r0) {
        return r0.coverWrap;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcurrent, reason: not valid java name */
    static /* bridge */ /* synthetic */ MessageObject m3906$$Nest$fgetcurrent(IosgramNowPlaying r0) {
        return r0.current;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetelapsedView, reason: not valid java name */
    static /* bridge */ /* synthetic */ TextView m3907$$Nest$fgetelapsedView(IosgramNowPlaying r0) {
        return r0.elapsedView;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetglass, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3908$$Nest$fgetglass(IosgramNowPlaying r0) {
        return r0.glass;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetgrabber, reason: not valid java name */
    static /* bridge */ /* synthetic */ View m3909$$Nest$fgetgrabber(IosgramNowPlaying r0) {
        return r0.grabber;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetlikeButton, reason: not valid java name */
    static /* bridge */ /* synthetic */ ImageView m3910$$Nest$fgetlikeButton(IosgramNowPlaying r0) {
        return r0.likeButton;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetlyricSel, reason: not valid java name */
    static /* bridge */ /* synthetic */ TreeSet m3911$$Nest$fgetlyricSel(IosgramNowPlaying r0) {
        return r0.lyricSel;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetlyricSelBar, reason: not valid java name */
    static /* bridge */ /* synthetic */ LinearLayout m3912$$Nest$fgetlyricSelBar(IosgramNowPlaying r0) {
        return r0.lyricSelBar;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetlyricSelecting, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3913$$Nest$fgetlyricSelecting(IosgramNowPlaying r0) {
        return r0.lyricSelecting;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetlyrics, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramLyrics.Result m3914$$Nest$fgetlyrics(IosgramNowPlaying r0) {
        return r0.lyrics;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetlyricsIndex, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3915$$Nest$fgetlyricsIndex(IosgramNowPlaying r0) {
        return r0.lyricsIndex;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetlyricsList, reason: not valid java name */
    static /* bridge */ /* synthetic */ RecyclerListView m3916$$Nest$fgetlyricsList(IosgramNowPlaying r0) {
        return r0.lyricsList;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetlyricsLoading, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3917$$Nest$fgetlyricsLoading(IosgramNowPlaying r0) {
        return r0.lyricsLoading;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetmoreButton, reason: not valid java name */
    static /* bridge */ /* synthetic */ ImageView m3918$$Nest$fgetmoreButton(IosgramNowPlaying r0) {
        return r0.moreButton;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetqueueAdapter, reason: not valid java name */
    static /* bridge */ /* synthetic */ QueueAdapter m3919$$Nest$fgetqueueAdapter(IosgramNowPlaying r0) {
        return r0.queueAdapter;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetqueueList, reason: not valid java name */
    static /* bridge */ /* synthetic */ RecyclerListView m3920$$Nest$fgetqueueList(IosgramNowPlaying r0) {
        return r0.queueList;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetremainingView, reason: not valid java name */
    static /* bridge */ /* synthetic */ TextView m3921$$Nest$fgetremainingView(IosgramNowPlaying r0) {
        return r0.remainingView;
    }

    /* JADX INFO: renamed from: -$$Nest$fgettimeline, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramMusicUi.Slider m3922$$Nest$fgettimeline(IosgramNowPlaying r0) {
        return r0.timeline;
    }

    /* JADX INFO: renamed from: -$$Nest$fgettitleBlock, reason: not valid java name */
    static /* bridge */ /* synthetic */ LinearLayout m3923$$Nest$fgettitleBlock(IosgramNowPlaying r0) {
        return r0.titleBlock;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetupNext, reason: not valid java name */
    static /* bridge */ /* synthetic */ ArrayList m3924$$Nest$fgetupNext(IosgramNowPlaying r0) {
        return r0.upNext;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetvolumeDragging, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3925$$Nest$fgetvolumeDragging(IosgramNowPlaying r0) {
        return r0.volumeDragging;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetvolumeRow, reason: not valid java name */
    static /* bridge */ /* synthetic */ LinearLayout m3926$$Nest$fgetvolumeRow(IosgramNowPlaying r0) {
        return r0.volumeRow;
    }

    /* JADX INFO: renamed from: -$$Nest$fputcoverCompactScale, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3927$$Nest$fputcoverCompactScale(IosgramNowPlaying r0, float r1) {
        r0.coverCompactScale = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$fputcoverCompactT, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3928$$Nest$fputcoverCompactT(IosgramNowPlaying r0, float r1) {
        r0.coverCompactT = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$fputlastUserLyricsScroll, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3929$$Nest$fputlastUserLyricsScroll(IosgramNowPlaying r0, long r1) {
        r0.lastUserLyricsScroll = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$fputvolumeDragging, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3930$$Nest$fputvolumeDragging(IosgramNowPlaying r0, boolean r1) {
        r0.volumeDragging = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$mapplyVolume, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3931$$Nest$mapplyVolume(IosgramNowPlaying r0, float r1) {
        r0.applyVolume(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$mglassFill, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3932$$Nest$mglassFill(IosgramNowPlaying r0) {
        return r0.glassFill();
    }

    /* JADX INFO: renamed from: -$$Nest$mpill, reason: not valid java name */
    static /* bridge */ /* synthetic */ TextView m3933$$Nest$mpill(IosgramNowPlaying r0, Context r1, String r2) {
        return r0.pill(r1, r2);
    }

    /* JADX INFO: renamed from: -$$Nest$mrefreshQueue, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3934$$Nest$mrefreshQueue(IosgramNowPlaying r0) {
        r0.refreshQueue();
    }

    /* JADX INFO: renamed from: -$$Nest$msetPillActive, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3935$$Nest$msetPillActive(IosgramNowPlaying r0, TextView r1, boolean r2) {
        r0.setPillActive(r1, r2);
    }

    /* JADX INFO: renamed from: -$$Nest$msetPillIcon, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3936$$Nest$msetPillIcon(IosgramNowPlaying r0, TextView r1, int r2) {
        r0.setPillIcon(r1, r2);
    }

    /* JADX INFO: renamed from: -$$Nest$mupdateTimes, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3937$$Nest$mupdateTimes(IosgramNowPlaying r0, float r1) {
        r0.updateTimes(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$mupdateVolume, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3938$$Nest$mupdateVolume(IosgramNowPlaying r0) {
        r0.updateVolume();
    }

    /* JADX INFO: renamed from: -$$Nest$sfgetA, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3939$$Nest$sfgetA() {
        return A;
    }

    /* JADX INFO: renamed from: -$$Nest$sfgetF, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3940$$Nest$sfgetF() {
        return F;
    }

    /* JADX INFO: renamed from: -$$Nest$sfgetL, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3941$$Nest$sfgetL() {
        return L;
    }

    /* JADX INFO: renamed from: -$$Nest$sfgetP, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3942$$Nest$sfgetP() {
        return P;
    }

    /* JADX INFO: renamed from: -$$Nest$sfgetS, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3943$$Nest$sfgetS() {
        return S;
    }

    /* JADX INFO: renamed from: -$$Nest$sfgetT3, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m3944$$Nest$sfgetT3() {
        return T3;
    }

    /* JADX INFO: renamed from: -$$Nest$smcoverRadius, reason: not valid java name */
    static /* bridge */ /* synthetic */ float m3945$$Nest$smcoverRadius(int r0) {
        return coverRadius(r0);
    }

    /* JADX INFO: renamed from: -$$Nest$smtext, reason: not valid java name */
    static /* bridge */ /* synthetic */ TextView m3946$$Nest$smtext(Context r0, float r1, Typeface r2, int r3) {
        return text(r0, r1, r2, r3);
    }

    static {
    }

    private static int darken(int r3) {
        return (((((int) (((r3 >> 16) & 255) * 0.55f)) << 16) | (-16777216)) | (((int) (((r3 >> 8) & 255) * 0.55f)) << 8)) | ((int) ((r3 & 255) * 0.55f));
    }

    public static IosgramNowPlaying create(Context r1) {
        if (isMyMusicVisible() == true) goto L5;
        return null;
    L5:
        return createFull(r1);
    }

    public static boolean isMyMusicVisible() {
        if ((LaunchActivity.getSafeLastFragment() instanceof IosgramMyMusicActivity) == false) goto L5;
        return true;
    L5:
        MainTabsActivity r0 = MainTabsActivity.iosgramCurrent();
        if (r0 != null) goto L8;
        return false;
    L8:
        if (r0.iosgramIsMusicTabSelected() == false) goto L12;
        return true;
    L12:
        return false;
    }

    public static IosgramNowPlaying createFull(Context r2) {
        MessageObject r0 = MediaController.getInstance().getPlayingMessageObject();
        if (r0 != null) goto L5;
    L14:
        return null;
    L5:
        if (r0.isMusic() == false) goto L14;
        if (r2 != null) goto L8;
        r2 = LaunchActivity.instance;
    L8:
        if (r2 != null) goto L15;
        return null;
    L15:
        return new IosgramNowPlaying(r2);
    L12:
        th = move-exception;
        FileLog.e(th);
        goto L14
    }

    public static boolean show(Context r0) {
        IosgramNowPlaying r1 = create(r0);
        if (r1 != null) goto L6;
        return false;
    L6:
        r1.show();
        return true;
    }

    public static boolean showFull(Context r0) {
        IosgramNowPlaying r1 = createFull(r0);
        if (r1 != null) goto L6;
        return false;
    L6:
        r1.show();
        return true;
    }

    private IosgramNowPlaying(Context r24) {
        final int r2 = 0;
        super(r24, false, null);
        this.mode = 0;
        this.coverScaleTarget = 1.0f;
        this.lyricsIndex = -1;
        this.upNext = new ArrayList();
        this.backgroundFromThumbAllowed = true;
        this.lyricsSyncOffsetMs = 0;
        this.lyricSel = new TreeSet();
        this.lyricAnchor = -1;
        readColors();
        MessageObject r7 = MediaController.getInstance().getPlayingMessageObject();
        if (r7 == null) goto L5;
        int r8 = r7.currentAccount;
    L6:
        this.account = r8;
        this.audioManager = (AudioManager) r24.getSystemService("audio");
        this.occupyNavigationBar = true;
        this.drawNavigationBar = false;
        this.drawDoubleNavigationBar = false;
        setDimBehindAlpha(64);
        setOverlayNavBarColor(0);
        Root r9 = new Root(this, r24);
        this.root = r9;
        this.containerView = r9;
        View r10 = new View(r24);
        this.grabber = r10;
        GradientDrawable r11 = new GradientDrawable();
        r11.setColor(IosColors.multAlpha(S, 0.5f));
        r11.setCornerRadius(AndroidUtilities.dp(2.5f));
        r10.setBackground(r11);
        r9.addView(r10);
        FrameLayout r12 = new FrameLayout(r24);
        this.coverWrap = r12;
        r12.setOutlineProvider(new AnonymousClass1(this));
        r12.setClipToOutline(true);
        r12.setElevation(AndroidUtilities.dp(8.0f));
        if (Build.VERSION.SDK_INT < 28) goto L9;
        IosFonts$$ExternalSyntheticApiModelOutline1.m(r12, 1711276032);
        IosFonts$$ExternalSyntheticApiModelOutline1.m$1(r12, 1711276032);
    L9:
        ImageView r13 = new ImageView(r24);
        this.coverPlaceholder = r13;
        r13.setScaleType(ImageView.ScaleType.CENTER);
        r13.setImageDrawable(new IosgramMusicUi.Glyph(7, 72, S));
        r13.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{IosColors.multAlpha(A, 0.3f), IosColors.multAlpha(A, 0.12f)}));
        r12.addView(r13, LayoutHelper.createFrame(-1, -1.0f));
        View r14 = new BackupImageView(r24);
        this.coverView = r14;
        r14.getImageReceiver().setDelegate(new AnonymousClass2(this));
        r12.addView(r14, LayoutHelper.createFrame(-1, -1.0f));
        r12.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda8(this));
        r9.addView(r12);
        LinearLayout r15 = new LinearLayout(r24);
        this.titleBlock = r15;
        r15.setOrientation(1);
        TextView r16 = text(r24, 24.0f, IosFonts.semibold(), P);
        this.titleView = r16;
        if (IosFonts.boldText() == false) goto L12;
        Typeface r17 = IosFonts.regular();
    L13:
        TextView r18 = text(r24, 19.0f, r17, S);
        this.artistView = r18;
        r16.setGravity(1);
        r18.setGravity(1);
        r15.addView(r16, LayoutHelper.createLinear(-1, -2));
        r15.addView(r18, LayoutHelper.createLinear(-1, -2));
        r9.addView(r15);
        LinearLayout r19 = new LinearLayout(r24);
        this.compactBlock = r19;
        r19.setOrientation(1);
        r19.setGravity(16);
        TextView r110 = text(r24, 17.0f, IosFonts.semibold(), P);
        this.compactTitle = r110;
        TextView r111 = text(r24, 17.0f, IosFonts.regular(), S);
        this.compactArtist = r111;
        r19.addView(r110, LayoutHelper.createLinear(-1, -2));
        r19.addView(r111, LayoutHelper.createLinear(-1, -2));
        r19.setAlpha(0.0f);
        r19.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda9(this));
        r9.addView(r19);
        LinearLayout r5 = new LinearLayout(r24);
        this.actionButtons = r5;
        r5.setOrientation(0);
        IosgramMusicUi.Glyph r6 = new IosgramMusicUi.Glyph(0, 30, S);
        this.likeGlyph = r6;
        ImageView r20 = circleButton(r24, r6);
        this.likeButton = r20;
        r20.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda10(this));
        ImageView r21 = circleButton(r24, new IosgramMusicUi.Glyph(8, 30, S));
        this.moreButton = r21;
        r21.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda11(this));
        r9.addView(r20);
        r9.addView(r21);
        IosgramMusicUi.Slider r22 = new IosgramMusicUi.Slider(r24, 6.0f, 10.0f);
        this.timeline = r22;
        r22.setTelegramStyle(F, IosColors.multAlpha(S, 0.35f), A);
        r22.setDelegate(new AnonymousClass3(this));
        r9.addView(r22);
        TextView r23 = text(r24, 12.0f, IosFonts.semibold(), S);
        this.elapsedView = r23;
        TextView r25 = text(r24, 12.0f, IosFonts.semibold(), S);
        this.remainingView = r25;
        r25.setGravity(5);
        r9.addView(r23);
        r9.addView(r25);
        LinearLayout r26 = new LinearLayout(r24);
        this.controls = r26;
        r26.setOrientation(0);
        r26.setGravity(17);
        ImageView r27 = controlButton(r24, tinted(r24, R$drawable.iosgram_mp_shuffle), 31);
        this.rewindButton = r27;
        r27.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda12(this));
        ImageView r112 = controlButton(r24, tinted(r24, R$drawable.ios_globalmusicplayer_previous), 42);
        this.prevButton = r112;
        r112.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda13());
        ImageView r113 = controlButton(r24, tinted(r24, R$drawable.ios_globalmusicplayer_pause), 58);
        this.playButton = r113;
        r113.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda14(this));
        ImageView r114 = controlButton(r24, tinted(r24, R$drawable.ios_globalmusicplayer_next), 42);
        this.nextButton = r114;
        r114.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda15());
        ImageView r115 = controlButton(r24, tinted(r24, R$drawable.iosgram_mp_repeat), 31);
        this.forwardButton = r115;
        r115.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda43(this));
        r26.addView(r27, LayoutHelper.createLinear(0, 88, 0.8f));
        r26.addView(r112, LayoutHelper.createLinear(0, 88, 1.0f));
        r26.addView(r113, LayoutHelper.createLinear(0, 88, 1.25f));
        r26.addView(r114, LayoutHelper.createLinear(0, 88, 1.0f));
        r26.addView(r115, LayoutHelper.createLinear(0, 88, 0.8f));
        r9.addView(r26);
        LinearLayout r3 = new LinearLayout(r24);
        this.volumeRow = r3;
        r3.setOrientation(0);
        r3.setGravity(16);
        ImageView r28 = new ImageView(r24);
        r28.setImageDrawable(new IosgramMusicUi.Glyph(2, 18, S));
        r28.setScaleType(ImageView.ScaleType.CENTER);
        r28.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda44(this));
        ImageView r29 = new ImageView(r24);
        final int r116 = 3;
        r29.setImageDrawable(new IosgramMusicUi.Glyph(3, 18, S));
        r29.setScaleType(ImageView.ScaleType.CENTER);
        r29.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda45(this));
        IosgramMusicUi.Slider r30 = new IosgramMusicUi.Slider(r24, 7.0f, 13.0f);
        this.volumeSlider = r30;
        r30.setDelegate(new AnonymousClass4(this));
        r3.addView(r28, LayoutHelper.createLinear(28, 36, 16, 0, 0, 8, 0));
        r3.addView(r30, LayoutHelper.createLinear(0, 36, 1.0f, 16));
        r3.addView(r29, LayoutHelper.createLinear(28, 36, 16, 8, 0, 0, 0));
        r30.setTelegramStyle(F, IosColors.multAlpha(S, 0.35f), A);
        r9.addView(r3);
        LinearLayout r4 = new LinearLayout(r24);
        this.bottomRow = r4;
        r4.setOrientation(0);
        r4.setGravity(16);
        ImageView r31 = toggleButton(r24, new VGlyph(r24, R$drawable.iosgram_mp_lyrics, 34, S));
        this.lyricsButton = r31;
        r31.setContentDescription(IosgramConfig.t("Текст песни", "Lyrics"));
        r31.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda46(this));
        ImageView r32 = toggleButton(r24, new VGlyph(r24, R$drawable.iosgram_mp_queue, 34, S));
        this.queueButton = r32;
        r32.setContentDescription(IosgramConfig.t("Далее", "Up Next"));
        r32.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda2(this));
        r4.addView(r31, LayoutHelper.createLinear(56, 56));
        r4.addView(new View(r24), LayoutHelper.createLinear(0, 1, 1.0f));
        r4.addView(r32, LayoutHelper.createLinear(56, 56));
        r9.addView(r4);
        RecyclerListView r33 = new FadeList(r24, AndroidUtilities.dp(56.0f));
        this.lyricsList = r33;
        r33.setLayoutManager(new LinearLayoutManager(r24));
        LyricsAdapter r34 = new LyricsAdapter(this, null);
        this.lyricsAdapter = r34;
        r33.setAdapter(r34);
        r33.setClipToPadding(false);
        r33.setVisibility(8);
        r33.setOnItemClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda3(this));
        r33.setOnItemLongClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda4(this));
        r33.addOnScrollListener(new AnonymousClass5(this));
        r33.setOnTouchListener(new IosgramNowPlaying$$ExternalSyntheticLambda5(this));
        r9.addView(r33);
        RecyclerListView r35 = new FadeList(r24, AndroidUtilities.dp(28.0f));
        this.queueList = r35;
        r35.setLayoutManager(new LinearLayoutManager(r24));
        QueueAdapter r1 = new QueueAdapter(this, null);
        this.queueAdapter = r1;
        r35.setAdapter(r1);
        r35.setVisibility(8);
        r35.setOnItemClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda6(this));
        new ItemTouchHelper(new AnonymousClass6(this, r116, r2)).attachToRecyclerView(r35);
        r9.addView(r35);
        updateAll(true);
        updateVolume();
        final int r36 = lastOpenMode;
        if (r36 == 0) goto L17;
        AndroidUtilities.runOnUIThread(new IosgramNowPlaying$$ExternalSyntheticLambda7(this, r36));
        return;
    L17:
        return;
    L12:
        r17 = IosFonts.medium();
        goto L13
    L5:
        r8 = UserConfig.selectedAccount;
        goto L6
    }

    private /* synthetic */ void lambda$new$0(View r1) {
        if (this.mode == 0) goto L6;
        setMode(0);
        return;
    }

    private /* synthetic */ void lambda$new$1(View r1) {
        setMode(0);
    }

    private /* synthetic */ void lambda$new$2(View r1) {
        toggleLike();
    }

    private /* synthetic */ void lambda$new$3(View r1) {
        showMore();
    }

    private /* synthetic */ void lambda$new$4(View r1) {
        cycleOrder();
    }

    static /* synthetic */ void lambda$new$5(View r0) {
        MediaController.getInstance().playPreviousMessage();
    }

    private /* synthetic */ void lambda$new$6(View r1) {
        togglePlay();
    }

    static /* synthetic */ void lambda$new$7(View r0) {
        MediaController.getInstance().playNextMessage();
    }

    private /* synthetic */ void lambda$new$8(View r1) {
        cycleRepeat();
    }

    private /* synthetic */ void lambda$new$9(View r1) {
        stepVolume(-1);
    }

    private /* synthetic */ void lambda$new$10(View r1) {
        stepVolume(1);
    }

    private /* synthetic */ void lambda$new$11(View r2) {
        int r0 = 1;
        if (this.mode != 1) goto L5;
        r0 = 0;
    L5:
        setMode(r0);
    }

    private /* synthetic */ void lambda$new$12(View r2) {
        int r0 = 2;
        if (this.mode != 2) goto L5;
        r0 = 0;
    L5:
        setMode(r0);
    }

    private /* synthetic */ void lambda$new$13(View r4, int r5) {
        if (this.lyricSelecting == false) goto L6;
        toggleLyricLine(r5);
        return;
    L6:
        IosgramLyrics.Result r6 = this.lyrics;
        if (r6 != null) goto L9;
        return;
    L9:
        if (r6.synced == false) goto L18;
        if (r5 >= 0) goto L12;
        return;
    L12:
        if (r5 >= this.lyrics.lines.size()) goto L20;
        MessageObject r7 = MediaController.getInstance().getPlayingMessageObject();
        if (r7 == null) goto L21;
        MediaController.getInstance().seekToProgressMs(r7, this.lyrics.lines.get(r5).timeMs);
        this.lastUserLyricsScroll = 0;
        return;
    L21:
        return;
    L20:
        return;
    }

    private /* synthetic */ boolean lambda$new$20(View r9, final int r10) {
        IosgramLyrics.Result r0 = this.lyrics;
        if (r0 != null) goto L5;
    L25:
        return false;
    L5:
        if (r0.lines.isEmpty() == true) goto L25;
        if (r10 < 0) goto L25;
        if (r10 >= this.lyrics.lines.size()) goto L25;
        if (this.lyricSelecting == false) goto L14;
        selectLyricRange(r10);
        r9.performHapticFeedback(0);     // Catch: Throwable -> L26
    L13:
        return true;
    L14:
        final String r1 = this.lyrics.lines.get(r10).text;
        ItemOptions r3 = ItemOptions.makeOptions(this.root, this.resourcesProvider, r9);
        if (TextUtils.isEmpty(r1) == true) goto L17;
        r3.add(R$drawable.msg_copy, IosgramConfig.t("Копировать строку", "Copy Line"), new IosgramNowPlaying$$ExternalSyntheticLambda34(this, r1));
    L17:
        r3.add(R$drawable.msg_select, IosgramConfig.t("Выбрать несколько строк", "Select Lines"), new IosgramNowPlaying$$ExternalSyntheticLambda35(this, r10));
        r3.add(R$drawable.msg_copy, IosgramConfig.t("Копировать весь текст", "Copy All Lyrics"), new IosgramNowPlaying$$ExternalSyntheticLambda36(this));
        if (this.lyrics.synced == false) goto L22;
        r3.addGap();
        r3.add(R$drawable.msg_speed, IosgramConfig.t("Сдвиг текста −0,5 с", "Sync Offset −0.5s"), new IosgramNowPlaying$$ExternalSyntheticLambda37(this));
        r3.add(R$drawable.msg_speed, IosgramConfig.t("Сдвиг текста +0,5 с", "Sync Offset +0.5s"), new IosgramNowPlaying$$ExternalSyntheticLambda38(this));
        if (this.lyricsSyncOffsetMs == 0) goto L22;
        r3.add(R$drawable.msg_reset, IosgramConfig.t("Сбросить сдвиг", "Reset Sync Offset"), new IosgramNowPlaying$$ExternalSyntheticLambda39(this));
    L22:
        r3.setGravity(3);
        r3.show();
        r9.performHapticFeedback(0);     // Catch: Throwable -> L27
    L24:
        return true;
    }

    private /* synthetic */ void lambda$new$14(String r1) {
        copyText(r1);
    }

    private /* synthetic */ void lambda$new$15(int r1) {
        startLyricSelection(r1);
    }

    private /* synthetic */ void lambda$new$16() {
        StringBuilder r0 = new StringBuilder();
        Iterator<IosgramLyrics.Line> r1 = this.lyrics.lines.iterator();
    L4:
        if (r1.hasNext() == false) goto L13;
        IosgramLyrics.Line r2 = r1.next();
        if (r0.length() <= 0) goto L9;
        r0.append('\n');
    L9:
        if (r2.text != null) goto L11;
        String r3 = "";
    L12:
        r0.append(r3);
        goto L4
    L11:
        r3 = r2.text;
        goto L12
    L13:
        copyText(r0.toString());
    }

    private /* synthetic */ void lambda$new$17() {
        adjustLyricsOffset(-500);
    }

    private /* synthetic */ void lambda$new$18() {
        adjustLyricsOffset(500);
    }

    private /* synthetic */ void lambda$new$19() {
        adjustLyricsOffset(-this.lyricsSyncOffsetMs);
    }

    private /* synthetic */ boolean lambda$new$21(View r3, MotionEvent r4) {
        int r5 = r4.getActionMasked();
        if (r5 != 0) goto L5;
    L10:
        this.lyricsTouchHeld = true;
        this.lastUserLyricsScroll = System.currentTimeMillis();
    L11:
        return false;
    L5:
        if (r5 == 2) goto L10;
        if (r5 != 1) goto L8;
    L9:
        this.lyricsTouchHeld = false;
        this.lastUserLyricsScroll = System.currentTimeMillis();
        goto L11
    L8:
        if (r5 != 3) goto L11;
        goto L9
    }

    private /* synthetic */ void lambda$new$22(View r1, int r2) {
        int r3 = r2 - 1;
        if (r3 >= 0) goto L5;
        return;
    L5:
        if (r3 >= this.upNext.size()) goto L9;
        MediaController.getInstance().iosgramPlayQueueItem(this.upNext.get(r3));
        return;
    }

    private /* synthetic */ void lambda$new$23(int r1) {
        setMode(r1);
    }

    private int glassFill() {
        if (AndroidUtilities.computePerceivedBrightness(P) <= 0.5f) goto L5;
        boolean r0 = true;
    L7:
        if (IosgramMaterial.isSolid() == true) goto L11;
        return ColorUtils.blendARGB(IosgramMaterial.fallbackTint(r0), IosgramMaterial.blurTint(r0), this.backdropAlpha);
    L11:
        return IosgramMaterial.fallbackTint(r0);
    L5:
        r0 = false;
        goto L7
    }

    private void enableGlass() {
        if (IosGlass.ENABLED == true) goto L5;
        return;
    L5:
        if (getWindow() == null) goto L12;
        this.glass = false;
        if (IosgramMaterial.isSolid() == true) goto L9;
        IosgramMaterial.capture(AndroidUtilities.findActivity(getContext()), 1.6f, new IosgramNowPlaying$$ExternalSyntheticLambda20(this));
    L9:
        this.root.invalidate();
        return;
    }

    private /* synthetic */ void lambda$enableGlass$25(IosgramMaterial.Backdrop r3) {
        if (r3 != null) goto L4;
        return;
    L4:
        this.backdrop = r3;
        IosgramMaterial.watchLocation(this.root);
        ValueAnimator r4 = ValueAnimator.ofFloat(new float[]{0.0f, 1.0f});
        r4.setDuration(180);
        r4.addUpdateListener(new IosgramNowPlaying$$ExternalSyntheticLambda40(this));
        r4.start();
    }

    private /* synthetic */ void lambda$enableGlass$24(ValueAnimator r1) {
        this.backdropAlpha = ((Float) r1.getAnimatedValue()).floatValue();
        this.root.invalidate();
    }

    private void animateBlur(int r4, final int r5) {
        if (Build.VERSION.SDK_INT >= 31) goto L5;
        return;
    L5:
        if (this.glass == true) goto L7;
        return;
    L7:
        if (this.glassNoBlur == true) goto L19;
        ValueAnimator r0 = this.blurAnimator;
        if (r0 == null) goto L11;
        r0.cancel();
    L11:
        ValueAnimator r1 = ValueAnimator.ofInt(new int[]{r4, r5});
        this.blurAnimator = r1;
        if (r5 <= r4) goto L14;
        long r2 = 320;
    L15:
        r1.setDuration(r2);
        this.blurAnimator.addUpdateListener(new IosgramNowPlaying$$ExternalSyntheticLambda31(this, r5));
        this.blurAnimator.start();
        return;
    L14:
        r2 = 220;
        goto L15
    }

    private /* synthetic */ void lambda$animateBlur$26(int r2, ValueAnimator r3) {
        Window r1 = getWindow();
        if (r1 == null) goto L13;
        WindowManager.LayoutParams r0 = r1.getAttributes();     // Catch: Throwable -> L10
        if (r2 != 0) goto L7;
        int r4 = 0;
    L8:
        Theme$.ExternalSyntheticApiModelOutline0.m(r0, Math.max(r4, ((Integer) r3.getAnimatedValue()).intValue()));     // Catch: Throwable -> L10
        r1.setAttributes(r0);     // Catch: Throwable -> L10
        return;
    L7:
        r4 = 1;
    L14:
        return;
    }

    private static float coverRadius(int r2) {
        return Math.max(AndroidUtilities.dp(14.0f), r2 * 0.06f);
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void show() {
        super.show();
        enableGlass();
        NotificationCenter r0 = NotificationCenter.getInstance(this.account);
        r0.addObserver(this, NotificationCenter.messagePlayingDidStart);
        r0.addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        r0.addObserver(this, NotificationCenter.messagePlayingDidReset);
        r0.addObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        r0.addObserver(this, NotificationCenter.musicDidLoad);
        r0.addObserver(this, NotificationCenter.moreMusicDidLoad);
        r0.addObserver(this, NotificationCenter.fileLoaded);
        IosgramMusicLikes.addListener(this);
        this.volumeReceiver = new AnonymousClass7(this);     // Catch: Throwable -> L8
        IntentFilter r1 = new IntentFilter("android.media.VOLUME_CHANGED_ACTION");     // Catch: Throwable -> L8
        if (Build.VERSION.SDK_INT < 33) goto L6;
        C$.ExternalSyntheticApiModelOutline0.m(getContext(), this.volumeReceiver, r1, 2);     // Catch: Throwable -> L8
    L16:
    L8:
        this.volumeReceiver = null;
        goto L16
    L10:
        if (AndroidUtilities.computePerceivedBrightness(BG) <= 0.5f) goto L12;
        boolean r2 = true;
    L13:
        AndroidUtilities.setLightNavigationBar(this, r2);     // Catch: Throwable -> L15
        AndroidUtilities.setLightStatusBar(this, r2);     // Catch: Throwable -> L15
        return;
    L12:
        r2 = false;
    L23:
        return;
    L6:
        getContext().registerReceiver(this.volumeReceiver, r1);     // Catch: Throwable -> L8
        goto L16
    L20:
        this.volumeReceiver = null;
        goto L16
    }

    public void dismiss() {
        animateBlur(AndroidUtilities.dp(26.0f), 0);
        super.dismiss();
    }

    public void dismissInternal() {
        NotificationCenter r0 = NotificationCenter.getInstance(this.account);
        r0.removeObserver(this, NotificationCenter.messagePlayingDidStart);
        r0.removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        r0.removeObserver(this, NotificationCenter.messagePlayingDidReset);
        r0.removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        r0.removeObserver(this, NotificationCenter.musicDidLoad);
        r0.removeObserver(this, NotificationCenter.moreMusicDidLoad);
        r0.removeObserver(this, NotificationCenter.fileLoaded);
        IosgramMusicLikes.removeListener(this);
        if (this.volumeReceiver != null) goto L9;
    L6:
        super.dismissInternal();
        return;
    L9:
        getContext().unregisterReceiver(this.volumeReceiver);     // Catch: Throwable -> L8
    L5:
        this.volumeReceiver = null;
        goto L6
    }

    protected boolean canDismissWithSwipe() {
        if (this.timeline.isDragging() == false) goto L5;
        return false;
    L5:
        if (this.volumeSlider.isDragging() == true) goto L17;
        int r0 = this.mode;
        if (r0 != 1) goto L12;
        boolean r4 = this.lyricsList.canScrollVertically(-1);
    L10:
        return !r4;
    L12:
        if (r0 != 2) goto L14;
        r4 = this.queueList.canScrollVertically(-1);
        goto L10
    L14:
        return true;
    L17:
        return false;
    }

    public void didReceivedNotification(int r2, int r3, Object... r4) {
        if (r2 != NotificationCenter.messagePlayingDidStart) goto L5;
    L38:
        updateAll(false);
        return;
    L5:
        if (r2 == NotificationCenter.messagePlayingPlayStateChanged) goto L38;
        if (r2 != NotificationCenter.messagePlayingDidReset) goto L17;
        MessageObject r5 = MediaController.getInstance().getPlayingMessageObject();
        if (r5 != null) goto L11;
    L14:
        dismiss();
        return;
    L11:
        if (r5.isMusic() == false) goto L14;
        updateAll(false);
        return;
    L17:
        if (r2 != NotificationCenter.messagePlayingProgressDidChanged) goto L21;
        updateProgress();
        return;
    L21:
        if (r2 != NotificationCenter.musicDidLoad) goto L23;
    L36:
        refreshQueue();
        return;
    L23:
        if (r2 == NotificationCenter.moreMusicDidLoad) goto L36;
        if (r2 != NotificationCenter.fileLoaded) goto L40;
        MessageObject r6 = this.current;
        if (r6 != null) goto L29;
        return;
    L29:
        if (r4.length <= 0) goto L42;
        Object r7 = r4[0];
        if ((r7 instanceof String) == true) goto L33;
        return;
    L33:
        if (r7.equals(FileLoader.getAttachFileName(r6.getDocument())) == false) goto L44;
        AndroidUtilities.runOnUIThread(new IosgramNowPlaying$$ExternalSyntheticLambda17(this), 300);
        return;
    L44:
        return;
    L42:
        return;
    }

    private /* synthetic */ void lambda$didReceivedNotification$27() {
        this.coverKey = null;
        updateCover();
    }

    @Override // org.telegram.ui.iosgram.IosgramMusicLikes.Listener
    public void onLikesChanged() {
        updateLike(false);
    }

    private void updateAll(boolean r10) {
        MediaController r0 = MediaController.getInstance();
        MessageObject r1 = r0.getPlayingMessageObject();
        if (r1 != null) goto L5;
        return;
    L5:
        MessageObject r2 = this.current;
        if (r2 != null) goto L8;
    L18:
        boolean r3 = true;
    L19:
        this.current = r1;
        String r5 = r1.getMusicTitle();
        String r6 = r1.getMusicAuthor();
        this.titleView.setText(r5);
        this.artistView.setText(r6);
        this.compactTitle.setText(r5);
        this.compactArtist.setText(r6);
        if (r3 == false) goto L27;
        if (r10 == true) goto L23;
        IosgramMusicSession.onTrackChanged();
    L23:
        IosgramMusicSession.saveProgress(r1);
        updateCover();
        updateLike(false);
        this.lyricsIndex = -1;
        stopLyricSelection();
        if (this.mode != 1) goto L26;
        loadLyrics();
    L26:
        refreshQueue();
    L27:
        boolean r4 = r0.isMessagePaused();
        if (r10 == false) goto L30;
    L31:
        this.paused = r4;
        ImageView r7 = this.playButton;
        Context r8 = getContext();
        if (this.paused == false) goto L34;
        int r9 = R$drawable.ios_globalmusicplayer_play;
    L35:
        r7.setImageDrawable(tinted(r8, r9));
        ImageView r11 = this.playButton;
        if (this.paused == false) goto L38;
        String r12 = "Играть";
        String r13 = "Play";
    L39:
        r11.setContentDescription(IosgramConfig.t(r12, r13));
        animateCoverScale(r10);
    L40:
        updateModes();
        updateProgress();
        return;
    L38:
        r12 = "Пауза";
        r13 = "Pause";
        goto L39
    L34:
        r9 = R$drawable.ios_globalmusicplayer_pause;
        goto L35
    L30:
        if (r4 == this.paused) goto L40;
    L8:
        if (r2.getId() != r1.getId()) goto L18;
        if (this.current.getDialogId() != r1.getDialogId()) goto L18;
        if (this.current.getDocument() != null) goto L14;
    L17:
        r3 = false;
        goto L19
    L14:
        if (r1.getDocument() == null) goto L17;
        if (this.current.getDocument().id != r1.getDocument().id) goto L18;
        goto L17
    }

    private void updateCover() {
        MessageObject r9 = this.current;
        if (r9 == null) goto L20;
        AudioInfo r0 = MediaController.getInstance().getAudioInfo();
        TLRPC.Document r1 = r9.getDocument();
        if (r1 == null) goto L7;
        String r3 = IosgramMusicEdits.cover(r1.id);
    L8:
        StringBuilder r4 = new StringBuilder();
        if (r1 == null) goto L11;
        long r5 = r1.id;
    L12:
        r4.append(r5);
        r4.append("_");
        if (r0 != null) goto L15;
    L17:
        boolean r8 = false;
    L18:
        r4.append(r8);
        r4.append("_");
        r4.append(r3);
        final String r6 = r4.toString();
        if (r6.equals(this.coverKey) == true) goto L65;
        this.coverKey = r6;
        if (r3 == null) goto L25;
        this.backgroundFromThumbAllowed = true;
        BackupImageView r2 = this.coverView;
        ImageLocation r7 = ImageLocation.getForPath(r3);
        Drawable r10 = (Drawable) null;
        r2.setImage(r7, null, null, r9);
        this.coverPlaceholder.setVisibility(4);
        return;
    L25:
        this.backgroundFromThumbAllowed = true;
        this.coverPlaceholder.setVisibility(0);
        if (r1 == null) goto L28;
        TLRPC.PhotoSize r11 = FileLoader.getClosestPhotoSizeWithSize(r1.thumbs, 360);
    L30:
        if ((r11 instanceof TLRPC.TL_photoSize) == false) goto L32;
    L34:
        String r12 = MessageObject.iosgramStrictArtworkUrl(r1, false);
    L35:
        if (r1 == null) goto L37;
        TLRPC.PhotoSize r13 = FileLoader.getClosestPhotoSizeWithSize(r1.thumbs, 360);
    L38:
        String r14 = IosgramCoverCache.get(r9, new IosgramNowPlaying$$ExternalSyntheticLambda30(this, r6));
        if (r14 == null) goto L43;
        ImageLocation r15 = ImageLocation.getForPath(r14);
    L41:
        ImageLocation r16 = r15;
    L52:
        if (TextUtils.isEmpty(r12) == true) goto L55;
        this.coverView.setImage(ImageLocation.getForPath(r12), null, r16, null, null, 0, 1, r9);
        return;
    L55:
        if (r16 == null) goto L58;
        this.coverView.setImage(null, null, r16, null, null, 0, 1, r9);
        return;
    L58:
        if (r0 != null) goto L60;
    L63:
        this.coverView.setImageDrawable(null);
        return;
    L60:
        if (r0.getCover() == null) goto L63;
        this.coverView.setImageBitmap(r0.getCover());
        this.coverPlaceholder.setVisibility(4);
        return;
    L43:
        if ((r13 instanceof TLRPC.TL_photoSize) == false) goto L45;
    L50:
        r15 = ImageLocation.getForDocument(r13, r1);
        goto L41
    L45:
        if ((r13 instanceof TLRPC.TL_photoSizeProgressive) == true) goto L50;
        String r17 = r9.getArtworkUrl(true);
        if (r17 == null) goto L49;
        r15 = ImageLocation.getForPath(r17);
        goto L41
    L49:
        r16 = null;
        goto L52
    L37:
        r13 = null;
        goto L38
    L32:
        if ((r11 instanceof TLRPC.TL_photoSizeProgressive) == true) goto L34;
        r12 = r9.getArtworkUrl(false);
        goto L35
    L28:
        r11 = null;
        goto L30
    L65:
        return;
    L15:
        if (r0.getCover() == null) goto L17;
        r8 = true;
        goto L18
    L11:
        r5 = r9.getId();
        goto L12
    L7:
        r3 = null;
        goto L8
    }

    private /* synthetic */ void lambda$updateCover$28(String r2) {
        if (r2.equals(this.coverKey) == false) goto L6;
        this.coverKey = null;
        updateCover();
        return;
    }

    private void updateProgress() {
        MessageObject r0 = MediaController.getInstance().getPlayingMessageObject();
        if (r0 != null) goto L5;
        return;
    L5:
        if (this.timeline.isDragging() == true) goto L13;
        this.timeline.setValue(r0.audioProgress);
        updateTimes(r0.audioProgress);
    L13:
        float r1 = FileLoader.getInstance(this.account).getBufferedProgressFromPosition(r0.audioProgress, FileLoader.getAttachFileName(r0.getDocument()));     // Catch: Throwable -> L12
        this.timeline.setSecondary(r1);     // Catch: Throwable -> L12
    L9:
        if (this.mode != 1) goto L16;
        updateLyricsPosition(false);
        return;
    }

    private void updateTimes(float r5) {
        MessageObject r0 = MediaController.getInstance().getPlayingMessageObject();
        if (r0 == null) goto L5;
        int r1 = (int) Math.round(r0.getDuration());
    L6:
        int r6 = Math.round(r1 * r5);
        this.elapsedView.setText(AndroidUtilities.formatShortDuration(r6));
        this.remainingView.setText("-" + AndroidUtilities.formatShortDuration(Math.max(0, r1 - r6)));
        return;
    L5:
        r1 = 0;
        goto L6
    }

    private void togglePlay() {
        MediaController r0 = MediaController.getInstance();
        MessageObject r1 = r0.getPlayingMessageObject();
        if (r1 != null) goto L6;
        return;
    L6:
        if (r0.isMessagePaused() == false) goto L8;
        r0.playMessage(r1);
    L9:
        this.playButton.performHapticFeedback(3);
        return;
    L8:
        r0.pauseMessage(r1);
        goto L9
    }

    private void seekBy(int r8) {
        MediaController r7 = MediaController.getInstance();
        MessageObject r0 = r7.getPlayingMessageObject();
        if (r0 != null) goto L5;
        return;
    L5:
        long r1 = (long) (r0.getDuration() * 1000.0d);
        r7.seekToProgressMs(r0, Math.max(0, Math.min(r1 - 500, ((long) (r0.audioProgress * r1)) + ((long) r8))));
    }

    private void animateCoverScale(boolean r9) {
        this.coverScaleTarget = 1.0f;
        if (r9 == false) goto L7;
        this.coverWrap.setScaleX(1.0f);
        this.coverWrap.setScaleY(this.coverScaleTarget);
        this.coverWrap.setElevation(AndroidUtilities.dp(8.0f));
        return;
    L7:
        if (this.mode == 0) goto L10;
        return;
    L10:
        if (this.coverSpringX != null) goto L14;
        this.coverSpringX = new SpringAnimation(this.coverWrap, DynamicAnimation.SCALE_X);
        SpringAnimation r10 = new SpringAnimation(this.coverWrap, DynamicAnimation.SCALE_Y);
        this.coverSpringY = r10;
        SpringAnimation[] r4 = {this.coverSpringX, r10};
        int r11 = 0;
    L12:
        if (r11 >= 2) goto L14;
        SpringAnimation r5 = r4[r11];
        IosMotion.configureVrrSpring(r5, this.coverWrap, true);
        r5.setMinimumVisibleChange(0.002f);
        r5.setSpring(new SpringForce().setDampingRatio(0.62f).setStiffness(320.0f));
        r11 = r11 + 1;
    L14:
        this.coverSpringX.animateToFinalPosition(this.coverScaleTarget);
        this.coverSpringY.animateToFinalPosition(this.coverScaleTarget);
        ValueAnimator r12 = ValueAnimator.ofFloat(new float[]{this.coverWrap.getElevation(), AndroidUtilities.dp(8.0f)});
        r12.setDuration(350);
        r12.addUpdateListener(new IosgramNowPlaying$$ExternalSyntheticLambda16(this));
        r12.start();
    }

    private /* synthetic */ void lambda$animateCoverScale$29(ValueAnimator r1) {
        this.coverWrap.setElevation(((Float) r1.getAnimatedValue()).floatValue());
    }

    private void updateLike(boolean r5) {
        MessageObject r0 = this.current;
        if (r0 != null) goto L5;
    L7:
        int r1 = 0;
    L9:
        if (r1 == 0) goto L11;
        int r2 = A;
    L12:
        IosgramMusicUi.Glyph r3 = new IosgramMusicUi.Glyph(r1, 30, r2);
        this.likeButton.setImageDrawable(r3);
        ImageView r4 = this.likeButton;
        if (r1 == 0) goto L15;
        String r6 = "Убрать из любимых";
        String r7 = "Remove from Favourites";
    L16:
        r4.setContentDescription(IosgramConfig.t(r6, r7));
        if (r5 == false) goto L20;
        this.likeButton.setScaleX(0.6f);
        this.likeButton.setScaleY(0.6f);
        this.likeButton.animate().scaleX(1.0f).scaleY(1.0f).setInterpolator(new OvershootInterpolator(3.0f)).setDuration(320).start();
        return;
    L20:
        return;
    L15:
        r6 = "В любимые";
        r7 = "Add to Favourites";
        goto L16
    L11:
        r2 = S;
        goto L12
    L5:
        if (IosgramMusicLikes.isLiked(r0) == false) goto L7;
        r1 = 1;
        goto L9
    }

    private void toggleLike() {
        MessageObject r0 = this.current;
        if (r0 != null) goto L5;
        return;
    L5:
        IosgramMusicLikes.toggle(r0);
        updateLike(true);
        this.likeButton.performHapticFeedback(3);
    }

    private void readColors() {
        P = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        int r1 = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
        S = r1;
        T3 = IosColors.multAlpha(r1, 0.7f);
        F = IosColors.multAlpha(P, 0.1f);
        L = IosColors.multAlpha(P, 0.32f);
        A = IosColors.accent();
        BG = Theme.getColor(Theme.key_windowBackgroundWhite);
    }

    private void cycleOrder() {
        int r1 = 0;
        if (SharedConfig.shuffleMusic == false) goto L6;
        char r0 = 2;
    L9:
        MediaController r4 = MediaController.getInstance();
        if (r0 != 0) goto L12;
        r1 = 1;
    L14:
        r4.setPlaybackOrderType(r1);
        this.rewindButton.performHapticFeedback(3);
        updateModes();
        refreshQueue();
        return;
    L12:
        if (r0 != 1) goto L14;
        r1 = 2;
        goto L14
    L6:
        if (SharedConfig.playOrderReversed == false) goto L8;
        r0 = 1;
        goto L9
    L8:
        r0 = 0;
        goto L9
    }

    private void cycleRepeat() {
        int r0 = SharedConfig.repeatMode;
        int r1 = 1;
        if (r0 == 0) goto L7;
        if (r0 != 1) goto L6;
        r1 = 2;
        goto L7
    L6:
        r1 = 0;
    L7:
        SharedConfig.setRepeatMode(r1);
        this.forwardButton.performHapticFeedback(3);
        updateModes();
        refreshQueue();
    }

    private void updateModes() {
        Resources r0 = getContext().getResources();
        if (SharedConfig.shuffleMusic == false) goto L5;
    L7:
        int r1 = R$drawable.iosgram_mp_shuffle;
    L8:
        Drawable r2 = r0.getDrawable(r1).mutate();
        if (SharedConfig.shuffleMusic == false) goto L11;
    L13:
        int r3 = A;
    L14:
        r2.setColorFilter(new PorterDuffColorFilter(r3, PorterDuff.Mode.SRC_IN));
        this.rewindButton.setImageDrawable(r2);
        ImageView r4 = this.rewindButton;
        if (SharedConfig.shuffleMusic == false) goto L19;
        String r5 = "Перемешать";
        String r6 = "Shuffle";
    L22:
        r4.setContentDescription(IosgramConfig.t(r5, r6));
        int r7 = SharedConfig.repeatMode;
        Resources r8 = getContext().getResources();
        if (r7 != 2) goto L25;
        int r9 = R$drawable.iosgram_mp_repeat1;
    L26:
        Drawable r10 = r8.getDrawable(r9).mutate();
        if (r7 == 0) goto L29;
        int r11 = A;
    L30:
        r10.setColorFilter(new PorterDuffColorFilter(r11, PorterDuff.Mode.SRC_IN));
        this.forwardButton.setImageDrawable(r10);
        ImageView r12 = this.forwardButton;
        if (r7 != 2) goto L35;
        String r13 = "Повтор песни";
        String r14 = "Repeat One";
    L38:
        r12.setContentDescription(IosgramConfig.t(r13, r14));
        return;
    L35:
        if (r7 != 1) goto L37;
        r13 = "Повтор";
        r14 = "Repeat";
        goto L38
    L37:
        r13 = "Без повтора";
        r14 = "No Repeat";
        goto L38
    L29:
        r11 = S;
        goto L30
    L25:
        r9 = R$drawable.iosgram_mp_repeat;
        goto L26
    L19:
        if (SharedConfig.playOrderReversed == false) goto L21;
        r5 = "Обратный порядок";
        r6 = "Reverse Order";
        goto L22
    L21:
        r5 = "По порядку";
        r6 = "In Order";
        goto L22
    L11:
        if (SharedConfig.playOrderReversed == true) goto L13;
        r3 = S;
        goto L14
    L5:
        if (SharedConfig.playOrderReversed == false) goto L7;
        r1 = R$drawable.iosgram_mp_reverse;
        goto L8
    }

    private void updateVolume() {
        AudioManager r0 = this.audioManager;
        if (r0 != null) goto L12;
        return;
    L12:
        int r1 = r0.getStreamMaxVolume(3);     // Catch: Throwable -> L11
        int r2 = this.audioManager.getStreamVolume(3);     // Catch: Throwable -> L11
        IosgramMusicUi.Slider r3 = this.volumeSlider;     // Catch: Throwable -> L11
        if (r1 <= 0) goto L8;
        float r4 = r2 / r1;     // Catch: Throwable -> L11
    L9:
        r3.setValue(r4);     // Catch: Throwable -> L11
        return;
    L8:
        r4 = 0.0f;
    }

    private void applyVolume(float r3) {
        AudioManager r0 = this.audioManager;
        if (r0 != null) goto L12;
        return;
    L12:
        int r4 = Math.round(r3 * r0.getStreamMaxVolume(3));     // Catch: Throwable -> L9
        if (r4 == this.audioManager.getStreamVolume(3)) goto L15;
        this.audioManager.setStreamVolume(3, r4, 0);     // Catch: Throwable -> L9
        return;
    L15:
        return;
    L9:
        th = move-exception;
        FileLog.e(th);
    }

    private void stepVolume(int r4) {
        AudioManager r0 = this.audioManager;
        if (r0 == null) goto L13;
        if (r4 <= 0) goto L6;
        int r5 = 1;
    L11:
        r0.adjustStreamVolume(3, r5, 0);     // Catch: Throwable -> L10
        updateVolume();     // Catch: Throwable -> L10
        return;
    L14:
        return;
    L6:
        r5 = -1;
        goto L11
    }

    private void showMore() {
        final MessageObject r0 = MediaController.getInstance().getPlayingMessageObject();
        if (r0 != null) goto L5;
        return;
    L5:
        ItemOptions r1 = ItemOptions.makeOptions(this.root, this.resourcesProvider, this.moreButton);
        r1.add(R$drawable.msg_message, IosgramConfig.t("Перейти к сообщению", "Show in Chat"), new IosgramNowPlaying$$ExternalSyntheticLambda23(this, r0));
        r1.add(R$drawable.msg_share, IosgramConfig.t("Поделиться", "Share"), new IosgramNowPlaying$$ExternalSyntheticLambda24(this, r0));
        float r2 = MediaController.getInstance().getPlaybackSpeed(true);
        r1.add(R$drawable.msg_speed, IosgramConfig.t("Скорость", "Speed") + " (" + formatSpeed(r2) + ")", new IosgramNowPlaying$$ExternalSyntheticLambda25(this));
        int r3 = IosgramConfig.getCrossfadeSeconds();
        int r4 = R$drawable.msg_tone_on;
        StringBuilder r5 = new StringBuilder();
        r5.append(IosgramConfig.t("Плавный переход", "Crossfade"));
        r5.append(": ");
        if (r3 != 0) goto L8;
        String r6 = IosgramConfig.t("Выкл.", "Off");
    L9:
        r5.append(r6);
        r1.add(r4, r5.toString(), new IosgramNowPlaying$$ExternalSyntheticLambda26(this));
        IosgramLyrics.Result r7 = this.lyrics;
        if (r7 != null) goto L12;
    L18:
        r1.add(R$drawable.msg_autodelete, IosgramMusicSession.sleepTimerLabel(), new IosgramNowPlaying$$ExternalSyntheticLambda29(this));
        r1.setGravity(5);
        r1.show();
        return;
    L12:
        if (r7.synced == false) goto L18;
        if (this.lyricsSyncOffsetMs <= 0) goto L16;
        String r8 = "+";
    L17:
        String r9 = String.format(Locale.US, "%s%.1f %s", new Object[]{r8, Float.valueOf(this.lyricsSyncOffsetMs / 1000.0f), IosgramConfig.t("с", "s")});
        r1.add(R$drawable.msg_retry, IosgramConfig.t("Сдвиг текста (−0.5 с)", "Lyrics Offset (−0.5 s)") + " [" + r9 + "]", new IosgramNowPlaying$$ExternalSyntheticLambda27(this));
        r1.add(R$drawable.msg_retry, IosgramConfig.t("Сдвиг текста (+0.5 с)", "Lyrics Offset (+0.5 s)"), new IosgramNowPlaying$$ExternalSyntheticLambda28(this));
        goto L18
    L16:
        r8 = "";
        goto L17
    L8:
        r6 = r3 + IosgramConfig.t(" с", " s");
        goto L9
    }

    private /* synthetic */ void lambda$showMore$30(MessageObject r1) {
        openMessage(r1);
    }

    private /* synthetic */ void lambda$showMore$31(MessageObject r7) {
        ShareAlert.createShareAlert(getContext(), r7, null, false, null, false).show();     // Catch: Throwable -> L4
        return;
    L4:
        th = move-exception;
        FileLog.e(th);
    }

    private /* synthetic */ void lambda$showMore$32() {
        adjustLyricsOffset(-500);
    }

    private /* synthetic */ void lambda$showMore$33() {
        adjustLyricsOffset(500);
    }

    private /* synthetic */ void lambda$showMore$34() {
        IosgramMusicSession.showSleepTimerDialog(getContext(), null);
    }

    private void showCrossfadeMenu() {
        ItemOptions r0 = ItemOptions.makeOptions(this.root, this.resourcesProvider, this.moreButton);
        int r1 = IosgramConfig.getCrossfadeSeconds();
        int[] r2 = {0, 2, 4, 6};
        int r3 = 0;
    L3:
        if (r3 >= 4) goto L12;
        final int r6 = r2[r3];
        if (r6 != r1) goto L7;
        int r7 = R$drawable.checkbig;
    L8:
        if (r6 != 0) goto L10;
        String r8 = IosgramConfig.t("Выкл.", "Off");
    L11:
        r0.add(r7, r8, new IosgramNowPlaying$$ExternalSyntheticLambda18(this, r6));
        r3 = r3 + 1;
        goto L3
    L10:
        r8 = r6 + IosgramConfig.t(" с", " s");
        goto L11
    L7:
        r7 = 0;
        goto L8
    L12:
        r0.setGravity(5).show();
    }

    private /* synthetic */ void lambda$showCrossfadeMenu$35(int r5) {
        IosgramConfig.setCrossfadeSeconds(r5);
        BulletinFactory r4 = BulletinFactory.of(this.root, this.resourcesProvider);     // Catch: Throwable -> L9
        int r0 = R$raw.contact_check;     // Catch: Throwable -> L9
        if (r5 != 0) goto L6;
        String r6 = IosgramConfig.t("Плавный переход выключен", "Crossfade off");     // Catch: Throwable -> L9
    L7:
        r4.createSimpleBulletin(r0, r6).show();     // Catch: Throwable -> L9
        return;
    L6:
        r6 = IosgramConfig.t("Плавный переход: ", "Crossfade: ") + r5 + IosgramConfig.t(" с", " s");     // Catch: Throwable -> L9
    }

    private void adjustLyricsOffset(long r9) {
        this.lyricsSyncOffsetMs = Math.max(-15000, Math.min(15000, this.lyricsSyncOffsetMs + r9));
        if (TextUtils.isEmpty(this.lyricsKey) == true) goto L5;
        IosgramConfig.prefs().edit().putLong("lrc_off_" + this.lyricsKey, this.lyricsSyncOffsetMs).apply();
    L5:
        this.lyricsIndex = -1;
        updateLyricsPosition(true);
        if (this.lyricsSyncOffsetMs <= 0) goto L9;
        String r10 = "+";
    L10:
        BulletinFactory.of(this.root, this.resourcesProvider).createSimpleBulletin(R$raw.contact_check, IosgramConfig.t("Сдвиг текста: ", "Lyrics offset: ") + String.format(Locale.US, "%s%.1f %s", new Object[]{r10, Float.valueOf(this.lyricsSyncOffsetMs / 1000.0f), IosgramConfig.t("с", "s")})).show();     // Catch: Throwable -> L12
        return;
    L9:
        r10 = "";
    }

    private void copyText(String r2) {
        if (TextUtils.isEmpty(r2) == false) goto L5;
        return;
    L5:
        if (AndroidUtilities.addToClipboard(r2) == false) goto L12;
        BulletinFactory.of(this.root, this.resourcesProvider).createCopyBulletin(IosgramConfig.t("Текст скопирован", "Text copied")).show();     // Catch: Throwable -> L8
        return;
    L13:
        return;
    }

    private static String formatSpeed(float r4) {
        String r5 = String.format(Locale.US, "%.2f", new Object[]{Float.valueOf(r4)});
    L4:
        if (r5.contains(".") == false) goto L10;
        if (r5.endsWith("0") == true) goto L9;
        if (r5.endsWith(".") == false) goto L10;
    L9:
        r5 = r5.substring(0, r5.length() - 1);
    L10:
        StringBuilder r0 = new StringBuilder();
        if (IosgramConfig.isRussian() == false) goto L13;
        char r1 = ',';
    L14:
        r0.append(r5.replace('.', r1));
        r0.append("×");
        return r0.toString();
    L13:
        r1 = '.';
        goto L14
    }

    private void showSpeed() {
        ItemOptions r0 = ItemOptions.makeOptions(this.root, this.resourcesProvider, this.moreButton);
        int r1 = Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, this.resourcesProvider);
        int r2 = IosColors.multAlpha(r1, 0.55f);
        r0.addView(new IosgramSpeedScale(getContext(), r1, r2, A), LayoutHelper.createLinear(300, -2));
        r0.setGravity(5);
        r0.show();
    }

    private void openMessage(MessageObject r7) {
        if (LaunchActivity.getSafeLastFragment() != null) goto L5;
        return;
    L5:
        if (UserConfig.selectedAccount != r7.currentAccount) goto L7;
    L9:
        long r0 = r7.getDialogId();
        Bundle r2 = new Bundle();
        if (DialogObject.isEncryptedDialog(r0) == false) goto L13;
        r2.putInt("enc_id", DialogObject.getEncryptedChatId(r0));
    L21:
        r2.putInt("message_id", r7.getId());
        dismiss();
        BaseFragment r6 = LaunchActivity.getSafeLastFragment();
        if (r6 == null) goto L26;
        r6.presentFragment(new ChatActivity(r2));
        return;
    L26:
        return;
    L13:
        if (DialogObject.isUserDialog(r0) == false) goto L15;
        r2.putLong("user_id", r0);
        goto L21
    L15:
        TLRPC.Chat r3 = MessagesController.getInstance(r7.currentAccount).getChat(Long.valueOf(-r0));
        if (r3 != null) goto L18;
    L20:
        r2.putLong("chat_id", -r0);
        goto L21
    L18:
        if (r3.migrated_to == null) goto L20;
        r2.putLong("migrated_to", r0);
        r0 = -r3.migrated_to.channel_id;
        goto L20
    L7:
        if (LaunchActivity.instance == null) goto L9;
        LaunchActivity.instance.switchToAccount(r7.currentAccount, true);
        goto L9
    }

    private void setMode(int r12) {
        int r0 = this.mode;
        if (r12 == r0) goto L52;
        this.mode = r12;
        lastOpenMode = r12;
        if (r12 == 1) goto L7;
        stopLyricSelection();
    L7:
        ImageView r13 = this.lyricsButton;
        if (this.mode != 1) goto L10;
        boolean r2 = true;
    L11:
        updateToggle(r13, r2);
        ImageView r14 = this.queueButton;
        if (this.mode != 2) goto L14;
        boolean r3 = true;
    L15:
        updateToggle(r14, r3);
        int r15 = this.mode;
        if (r15 != 1) goto L18;
        loadLyrics();
    L20:
        int r16 = this.mode;
        final RecyclerListView r4 = null;
        if (r16 != 1) goto L23;
        RecyclerListView r17 = this.lyricsList;
    L26:
        if (r0 != 1) goto L28;
        r4 = this.lyricsList;
    L30:
        float r7 = 1.0f;
        if (r17 == null) goto L37;
        r17.setVisibility(0);
        r17.setAlpha(0.0f);
        ViewPropertyAnimator r18 = r17.animate().alpha(1.0f);
        if (r0 != 0) goto L35;
        long r9 = 120;
    L36:
        r18.setStartDelay(r9).setDuration(220).start();
        goto L37
    L35:
        r9 = 0;
    L37:
        if (r4 == null) goto L40;
        r4.animate().alpha(0.0f).setStartDelay(0).setDuration(160).withEndAction(new IosgramNowPlaying$$ExternalSyntheticLambda32(this, r4)).start();
    L40:
        if (this.mode != 0) goto L43;
        r7 = 0.0f;
    L43:
        if (r7 == this.compact) goto L53;
        SpringAnimation r19 = this.coverSpringX;
        if (r19 == null) goto L47;
        r19.cancel();
        this.coverSpringY.cancel();
    L47:
        ValueAnimator r110 = this.modeAnimator;
        if (r110 == null) goto L50;
        r110.cancel();
    L50:
        ValueAnimator r111 = ValueAnimator.ofFloat(new float[]{this.compact, r7});
        this.modeAnimator = r111;
        r111.setDuration(420);
        this.modeAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        this.modeAnimator.addUpdateListener(new IosgramNowPlaying$$ExternalSyntheticLambda33(this));
        this.modeAnimator.start();
        return;
    L53:
        return;
    L28:
        if (r0 != 2) goto L30;
        r4 = this.queueList;
        goto L30
    L23:
        if (r16 != 2) goto L25;
        r17 = this.queueList;
        goto L26
    L25:
        r17 = null;
        goto L26
    L18:
        if (r15 != 2) goto L20;
        refreshQueue();
        goto L20
    L14:
        r3 = false;
        goto L15
    L10:
        r2 = false;
        goto L11
    }

    private /* synthetic */ void lambda$setMode$36(RecyclerListView r2) {
        int r0 = this.mode;
        if (r2 != this.lyricsList) goto L5;
        int r1 = 1;
    L6:
        if (r0 == r1) goto L9;
        r2.setVisibility(8);
        return;
    L9:
        return;
    L5:
        r1 = 2;
        goto L6
    }

    private /* synthetic */ void lambda$setMode$37(ValueAnimator r1) {
        this.compact = ((Float) r1.getAnimatedValue()).floatValue();
        this.root.applyCompact();
    }

    private void updateToggle(ImageView r9, boolean r10) {
        boolean r1 = true;
        int r2 = 0;
        if (AndroidUtilities.computePerceivedBrightness(P) <= 0.5f) goto L5;
        boolean r0 = true;
    L6:
        Drawable r3 = r9.getDrawable();
        boolean r4 = r3 instanceof VGlyph;
        if (r4 == false) goto L28;
        ImageView r6 = this.lyricsButton;
        if (r9 != r6) goto L11;
    L12:
        if (r9 == r6) goto L14;
        r1 = false;
    L14:
        VGlyph r5 = (VGlyph) r3;
        Context r8 = getContext();
        if (r10 == false) goto L19;
        if (r1 == false) goto L18;
        int r7 = R$drawable.iosgram_mp_lyrics_fill;
    L22:
        r5.setRes(r8, r7);
        if (r10 == false) goto L25;
        int r11 = P;
    L26:
        r5.setColor(r11);
        r9.setBackground(null);
        return;
    L25:
        r11 = S;
        goto L26
    L18:
        r7 = R$drawable.iosgram_mp_queue_fill;
        goto L22
    L19:
        if (r1 == false) goto L21;
        r7 = R$drawable.iosgram_mp_lyrics;
        goto L22
    L21:
        r7 = R$drawable.iosgram_mp_queue;
        goto L22
    L11:
        if (r9 == this.queueButton) goto L12;
    L28:
        int r12 = -14935010;
        if ((r3 instanceof IosgramMusicUi.Glyph) == false) goto L44;
        IosgramMusicUi.Glyph r13 = (IosgramMusicUi.Glyph) r3;
        if (r13.type != 4) goto L38;
        r13.setActive(r10);
        if (r10 == false) goto L35;
        int r14 = P;
    L36:
        r13.setColor(r14);
        r9.setBackground(null);
        return;
    L35:
        r14 = S;
        goto L36
    L38:
        IosgramMusicUi.Glyph r15 = (IosgramMusicUi.Glyph) r3;
        if (r10 == false) goto L42;
        if (r0 == true) goto L43;
        r12 = -1;
    L43:
        r15.setColor(r12);
    L51:
        GradientDrawable r16 = new GradientDrawable();
        r16.setShape(0);
        r16.setCornerRadius(AndroidUtilities.dp(12.0f));
        if (r10 == false) goto L54;
        r2 = IosColors.multAlpha(P, 0.88f);
    L54:
        r16.setColor(r2);
        r9.setBackground(r16);
        return;
    L42:
        r12 = S;
        goto L43
    L44:
        if (r4 == false) goto L51;
        VGlyph r17 = (VGlyph) r3;
        if (r10 == false) goto L49;
        if (r0 == true) goto L50;
        r12 = -1;
    L50:
        r17.setColor(r12);
        goto L51
    L49:
        r12 = S;
        goto L50
    L5:
        r0 = false;
        goto L6
    }

    private void loadLyrics() {
        MessageObject r0 = this.current;
        if (r0 == null) goto L14;
        TLRPC.Document r1 = r0.getDocument();
        if (r1 == null) goto L7;
        long r2 = r1.id;
    L8:
        final String r3 = String.valueOf(r2);
        if (r3.equals(this.lyricsKey) == true) goto L11;
    L15:
        this.lyricsKey = r3;
        this.lyricsSyncOffsetMs = IosgramConfig.prefs().getLong("lrc_off_" + r3, 0);
        this.lyrics = null;
        this.lyricsLoading = true;
        this.lyricsIndex = -1;
        this.lyricsAdapter.notifyDataSetChanged();
        AudioInfo r4 = MediaController.getInstance().getAudioInfo();
        if (r4 == null) goto L18;
        String r8 = r4.getLyrics();
        String r6 = r4.getAlbum();
    L19:
        IosgramLyrics.load(r3, r0.getMusicTitle(), r0.getMusicAuthor(), r6, (int) Math.round(r0.getDuration()), r8, new IosgramNowPlaying$$ExternalSyntheticLambda41(this, r3));
        return;
    L18:
        r6 = null;
        r8 = null;
        goto L19
    L11:
        if (this.lyrics == null) goto L13;
        return;
    L13:
        if (this.lyricsLoading == false) goto L15;
        return;
    L7:
        r2 = r0.getId();
        goto L8
    }

    private /* synthetic */ void lambda$loadLyrics$39(String r3, IosgramLyrics.Result r4) {
        if (r3.equals(this.lyricsKey) == true) goto L5;
        return;
    L5:
        this.lyricsLoading = false;
        this.lyrics = r4;
        this.lyricsAdapter.notifyDataSetChanged();
        this.lyricsList.scrollToPosition(0);
        AndroidUtilities.runOnUIThread(new IosgramNowPlaying$$ExternalSyntheticLambda42(this), 50);
    }

    private /* synthetic */ void lambda$loadLyrics$38() {
        updateLyricsPosition(true);
    }

    private void updateLyricsPosition(boolean r6) {
        IosgramLyrics.Result r0 = this.lyrics;
        if (r0 != null) goto L5;
        return;
    L5:
        if (r0.synced == false) goto L21;
        MessageObject r1 = MediaController.getInstance().getPlayingMessageObject();
        if (r1 == null) goto L22;
        long r2 = (((long) ((((double) r1.audioProgress) * r1.getDuration()) * 1000.0d)) + 250) + this.lyricsSyncOffsetMs;
        int r3 = this.lyrics.indexAt(Math.max(0, r2));
        int r4 = this.lyricsIndex;
        if (r3 == r4) goto L23;
        this.lyricsIndex = r3;
        if (r4 < 0) goto L13;
        this.lyricsAdapter.notifyItemChanged(r4, 1);
    L13:
        if (r3 < 0) goto L24;
        this.lyricsAdapter.notifyItemChanged(r3, 1);
        if (this.lyricsTouchHeld == false) goto L17;
        return;
    L17:
        if ((System.currentTimeMillis() - this.lastUserLyricsScroll) <= 4500) goto L26;
        scrollLyricsTo(r3, r6);
        return;
    L26:
        return;
    L24:
        return;
    L23:
        return;
    L22:
        return;
    }

    private void scrollLyricsTo(int r4, boolean r5) {
        LinearLayoutManager r0 = this.lyricsList.getLayoutManager();
        if (r0 != null) goto L5;
        return;
    L5:
        final int r1 = (int) (this.lyricsList.getHeight() * 0.22f);
        if (r5 == false) goto L9;
        r0.scrollToPositionWithOffset(r4, r1);
        return;
    L9:
        final Context r2 = getContext();
        LinearSmoothScroller r6 = new AnonymousClass8(this, r2, r1);
        r6.setTargetPosition(r4);
        r0.startSmoothScroll(r6);
    }

    private void startLyricSelection(int r3) {
        IosgramLyrics.Result r0 = this.lyrics;
        if (r0 != null) goto L5;
        return;
    L5:
        if (r0.lines.isEmpty() == true) goto L14;
        this.lyricSelecting = true;
        this.lyricSel.clear();
        if (r3 >= 0) goto L9;
    L11:
        this.lyricAnchor = r3;
        this.lastUserLyricsScroll = System.currentTimeMillis();
        ensureLyricSelBar();
        this.lyricSelBar.setVisibility(0);
        this.lyricSelBar.setAlpha(0.0f);
        this.lyricSelBar.setTranslationY(AndroidUtilities.dp(12.0f));
        this.lyricSelBar.animate().alpha(1.0f).translationY(0.0f).setDuration(200).start();
        updateLyricSelection();
        return;
    L9:
        if (r3 >= this.lyrics.lines.size()) goto L11;
        this.lyricSel.add(Integer.valueOf(r3));
        goto L11
    }

    private void stopLyricSelection() {
        if (this.lyricSelecting == true) goto L5;
        return;
    L5:
        this.lyricSelecting = false;
        this.lyricSel.clear();
        this.lyricAnchor = -1;
        LinearLayout r0 = this.lyricSelBar;
        if (r0 == null) goto L8;
        r0.animate().alpha(0.0f).translationY(AndroidUtilities.dp(12.0f)).setDuration(160).withEndAction(new IosgramNowPlaying$$ExternalSyntheticLambda19(this)).start();
    L8:
        this.lyricsAdapter.notifyDataSetChanged();
    }

    private /* synthetic */ void lambda$stopLyricSelection$40() {
        if (this.lyricSelecting == true) goto L6;
        this.lyricSelBar.setVisibility(8);
        return;
    }

    private void toggleLyricLine(int r3) {
        IosgramLyrics.Result r0 = this.lyrics;
        if (r0 == null) goto L12;
        if (r3 >= 0) goto L6;
        return;
    L6:
        if (r3 < r0.lines.size()) goto L8;
        return;
    L8:
        if (this.lyricSel.remove(Integer.valueOf(r3)) == true) goto L10;
        this.lyricSel.add(Integer.valueOf(r3));
    L10:
        this.lyricAnchor = r3;
        updateLyricSelection();
        return;
    }

    private void selectLyricRange(int r5) {
        IosgramLyrics.Result r0 = this.lyrics;
        if (r0 == null) goto L17;
        if (r5 >= 0) goto L6;
        return;
    L6:
        if (r5 >= r0.lines.size()) goto L19;
        int r1 = this.lyricAnchor;
        if (r1 >= 0) goto L10;
        r1 = r5;
    L10:
        int r2 = Math.min(r1, r5);
    L12:
        if (r2 > Math.max(r1, r5)) goto L14;
        this.lyricSel.add(Integer.valueOf(r2));
        r2 = r2 + 1;
        goto L12
    L14:
        this.lyricAnchor = r5;
        updateLyricSelection();
        return;
    L19:
        return;
    }

    private void updateLyricSelection() {
        this.lastUserLyricsScroll = System.currentTimeMillis();
        if (this.lyricSelCopy == null) goto L17;
        int r0 = this.lyricSel.size();
        TextView r1 = this.lyricSelCopy;
        if (r0 != 0) goto L7;
        String r2 = "Копировать";
        String r3 = "Copy";
    L8:
        r1.setText(IosgramConfig.t(r2, r3));
        TextView r4 = this.lyricSelCopy;
        if (r0 != 0) goto L11;
        float r5 = 0.4f;
    L12:
        r4.setAlpha(r5);
        TextView r6 = this.lyricSelCopy;
        if (r0 <= 0) goto L15;
        boolean r7 = true;
    L16:
        r6.setEnabled(r7);
        goto L17
    L15:
        r7 = false;
        goto L16
    L11:
        r5 = 1.0f;
        goto L12
    L7:
        r2 = "Копировать (" + r0 + ")";
        r3 = "Copy (" + r0 + ")";
    L17:
        this.lyricsAdapter.notifyDataSetChanged();
    }

    private void copyLyricSelection() {
        if (this.lyrics != null) goto L5;
        return;
    L5:
        if (this.lyricSel.isEmpty() == true) goto L30;
        StringBuilder r0 = new StringBuilder();
        Iterator<Integer> r1 = this.lyricSel.iterator();
    L8:
        if (r1.hasNext() == false) goto L20;
        int r2 = r1.next().intValue();
        if (r2 < 0) goto L8;
        if (r2 >= this.lyrics.lines.size()) goto L8;
        if (r0.length() <= 0) goto L16;
        r0.append('\n');
    L16:
        String r3 = this.lyrics.lines.get(r2).text;
        if (r3 != null) goto L19;
        r3 = "";
    L19:
        r0.append(r3);
        goto L8
    L20:
        copyText(r0.toString());
        stopLyricSelection();
        return;
    }

    private void ensureLyricSelBar() {
        if (this.lyricSelBar == null) goto L5;
        return;
    L5:
        Context r0 = this.root.getContext();
        LinearLayout r1 = new LinearLayout(r0);
        this.lyricSelBar = r1;
        r1.setOrientation(0);
        this.lyricSelBar.setGravity(16);
        GradientDrawable r2 = new GradientDrawable();
        r2.setCornerRadius(AndroidUtilities.dp(24.0f));
        r2.setColor(1392508927);
        this.lyricSelBar.setBackground(r2);
        this.lyricSelBar.setPadding(AndroidUtilities.dp(6.0f), 0, AndroidUtilities.dp(6.0f), 0);
        TextView r3 = new TextView(r0);
        r3.setText(IosgramConfig.t("Готово", "Done"));
        r3.setTextColor(-1);
        IosFonts.textViewSetTypeface(r3, IosFonts.regular());
        IosFonts.textViewSetTextSize(r3, 1, 16.0f);
        r3.setGravity(17);
        r3.setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), 0);
        r3.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda21(this));
        this.lyricSelBar.addView(r3, LayoutHelper.createLinear(-2, 44));
        View r4 = new View(r0);
        r4.setBackgroundColor(1090519039);
        this.lyricSelBar.addView(r4, LayoutHelper.createLinear(1, 22));
        TextView r5 = new TextView(r0);
        this.lyricSelCopy = r5;
        r5.setTextColor(-1);
        IosFonts.textViewSetTypeface(this.lyricSelCopy, IosFonts.semibold());
        IosFonts.textViewSetTextSize(this.lyricSelCopy, 1, 16.0f);
        this.lyricSelCopy.setGravity(17);
        this.lyricSelCopy.setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), 0);
        this.lyricSelCopy.setOnClickListener(new IosgramNowPlaying$$ExternalSyntheticLambda22(this));
        this.lyricSelBar.addView(this.lyricSelCopy, LayoutHelper.createLinear(-2, 44));
        this.lyricSelBar.setVisibility(8);
        this.root.addView(this.lyricSelBar);
    }

    private /* synthetic */ void lambda$ensureLyricSelBar$41(View r1) {
        stopLyricSelection();
    }

    private /* synthetic */ void lambda$ensureLyricSelBar$42(View r1) {
        copyLyricSelection();
    }

    private void refreshQueue() {
        this.upNext = MediaController.getInstance().iosgramUpNext();
        this.queueAdapter.notifyDataSetChanged();
    }

    private TextView pill(Context r4, String r5) {
        TextView r6 = text(r4, 15.0f, IosFonts.semibold(), P);
        r6.setGravity(17);
        r6.setText(r5);
        setPillActive(r6, false);
        return r6;
    }

    private void setPillActive(TextView r2, boolean r3) {
        GradientDrawable r1 = new GradientDrawable();
        r1.setCornerRadius(AndroidUtilities.dp(18.0f));
        if (r3 == false) goto L5;
        int r0 = A;
    L6:
        r1.setColor(r0);
        r2.setBackground(r1);
        int r4 = -1;
        if (r3 == false) goto L9;
        int r5 = -1;
    L10:
        r2.setTextColor(r5);
        Drawable r6 = r2.getCompoundDrawables()[0];
        if (r6 != null) goto L13;
        return;
    L13:
        if (r3 == true) goto L15;
        r4 = P;
    L15:
        r6.setColorFilter(new PorterDuffColorFilter(r4, PorterDuff.Mode.SRC_IN));
        return;
    L9:
        r5 = P;
        goto L10
    L5:
        r0 = F;
        goto L6
    }

    private void setPillIcon(TextView r3, int r4) {
        Drawable r2 = getContext().getResources().getDrawable(r4).mutate();
        r2.setBounds(0, 0, AndroidUtilities.dp(17.0f), AndroidUtilities.dp(17.0f));
        r3.setCompoundDrawables(r2, null, null, null);
        r3.setCompoundDrawablePadding(AndroidUtilities.dp(6.0f));
        r3.setPadding(AndroidUtilities.dp(12.0f), 0, AndroidUtilities.dp(12.0f), 0);
    }

    private static TextView text(Context r1, float r2, Typeface r3, int r4) {
        TextView r0 = new TextView(r1);
        IosFonts.textViewSetTypeface(r0, r3);
        IosFonts.textViewSetTextSize(r0, 1, r2);
        r0.setTextColor(r4);
        r0.setSingleLine(true);
        r0.setEllipsize(TextUtils.TruncateAt.END);
        return r0;
    }

    private static ImageView circleButton(Context r1, Drawable r2) {
        ImageView r0 = new ImageView(r1);
        r0.setImageDrawable(r2);
        r0.setScaleType(ImageView.ScaleType.CENTER);
        r0.setBackground(Theme.createSelectorDrawable(F, 1));
        return r0;
    }

    private static ImageView toggleButton(Context r1, Drawable r2) {
        ImageView r0 = new ImageView(r1);
        r0.setImageDrawable(r2);
        r0.setScaleType(ImageView.ScaleType.CENTER);
        return r0;
    }

    private static ImageView controlButton(final Context r1, Drawable r2, int r3) {
        ImageView r0 = new AnonymousClass9(r1);
        r0.setImageDrawable(r2);
        r0.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int r4 = Math.max(0, (AndroidUtilities.dp(88.0f) - AndroidUtilities.dp(r3)) / 2);
        r0.setPadding(0, r4, 0, r4);
        return r0;
    }

    private static Drawable tinted(Context r2, int r3) {
        Drawable r4 = r2.getResources().getDrawable(r3).mutate();
        r4.setColorFilter(new PorterDuffColorFilter(P, PorterDuff.Mode.SRC_IN));
        return r4;
    }
}
