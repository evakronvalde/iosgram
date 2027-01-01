package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSmoothScroller;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.audioinfo.AudioInfo;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ShareAlert;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Stories.DarkThemeResourceProvider;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.Locale;
import org.telegram.tlgen.*;

/**
 * F4.1 «Сейчас играет» — the Telegram music player (OverlayAudioPlayerControlsNode) stretched to the full screen
 * (#68: Telegram look, not Apple Music): theme background and accent, big artwork, title/artist with ♥ and ⋯,
 * accent scrubber, order · ⏮ · ▶︎ · ⏭ · repeat, lyrics and queue views (artwork moves into a compact header).
 * Opened inside «Моя музыка» and by tapping the title in the native player.
 */
public class IosgramNowPlaying extends BottomSheet implements NotificationCenter.NotificationCenterDelegate, IosgramMusicLikes.Listener {

    private static final int MODE_MAIN = 0, MODE_LYRICS = 1, MODE_QUEUE = 2;
    private static final int SEEK_STEP_MS = 15000;
    /** #69: bigger controls — row height, bottom (lyrics/queue) button and glyph sizes */
    private static final int CONTROLS_H = 88, BOTTOM_BTN = 56, BOTTOM_GLYPH = 34, ACTION_BTN = 46; // #71: transport smaller, the rest bigger

    private final int account;
    private final Root root;
    /** theme colours, read when the sheet is created: primary/secondary/tertiary text, fill, accent, background */
    private static int P = 0xFFFFFFFF, S = 0x99FFFFFF, T3 = 0x66FFFFFF, F = 0x26FFFFFF, L = 0x59FFFFFF, A = 0xFF0A84FF, BG = 0xFF000000;
    private static final int ON_ACCENT = 0xFFFFFFFF;
    private final View grabber;
    private final FrameLayout coverWrap;
    private final BackupImageView coverView;
    private final ImageView coverPlaceholder;
    private final LinearLayout titleBlock;
    private final TextView titleView, artistView;
    private final LinearLayout compactBlock;
    private final TextView compactTitle, compactArtist;
    private final LinearLayout actionButtons;
    private final ImageView likeButton, moreButton;
    private final IosgramMusicUi.Glyph likeGlyph;
    private final IosgramMusicUi.Slider timeline;
    private final TextView elapsedView, remainingView;
    private final LinearLayout controls;
    private final ImageView rewindButton, prevButton, playButton, nextButton, forwardButton;
    private final LinearLayout volumeRow;
    private final IosgramMusicUi.Slider volumeSlider;
    private final LinearLayout bottomRow;
    private final ImageView lyricsButton, queueButton;
    private final RecyclerListView lyricsList, queueList;
    private final LyricsAdapter lyricsAdapter;
    private final QueueAdapter queueAdapter;

    private int mode = MODE_MAIN;
    private float compact;
    private ValueAnimator modeAnimator;
    private SpringAnimation coverSpringX, coverSpringY;
    private float coverScaleTarget = 1f;

    private MessageObject current;
    private String coverKey;
    private boolean paused;
    private IosgramLyrics.Result lyrics;
    private String lyricsKey;
    private boolean lyricsLoading;
    private int lyricsIndex = -1;
    private long lastUserLyricsScroll;
    private ArrayList<MessageObject> upNext = new ArrayList<>();

    private final AudioManager audioManager;
    private BroadcastReceiver volumeReceiver;
    private boolean volumeDragging;

    /** @return the sheet for the playing music track, or null (nothing / not music playing) → use the stock player */
    public static IosgramNowPlaying create(Context context) {
        // #77 R6: everywhere — the stock AudioPlayerAlert (opened outside «Моя музыка» since #68) kept a grey plate and its
        // queue was cut at the bottom; the iOS player has its own queue view, blurred like the context menus
        // #78 S12: back to the rule of #68 — outside «Моя музыка» the stock half-height player opens first (the user
        // missed the small player); its title / ♥ lead to this full screen
        return isMyMusicVisible() ? createFull(context) : null;
    }

    /** «Моя музыка» is on screen (as a pushed screen or as the bottom tab). */
    public static boolean isMyMusicVisible() {
        final BaseFragment last = LaunchActivity.getSafeLastFragment();
        if (last instanceof IosgramMyMusicActivity) return true;
        final org.telegram.ui.MainTabsActivity tabs = org.telegram.ui.MainTabsActivity.iosgramCurrent();
        return tabs != null && tabs.iosgramIsMusicTabSelected();
    }

    /** The full screen regardless of where it is opened from (title tap in the native player). */
    public static IosgramNowPlaying createFull(Context context) {
        final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
        if (mo == null || !mo.isMusic()) return null;
        final Context ctx = context != null ? context : LaunchActivity.instance;
        if (ctx == null) return null;
        try {
            return new IosgramNowPlaying(ctx);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    public static boolean show(Context context) {
        final IosgramNowPlaying sheet = create(context);
        if (sheet == null) return false;
        sheet.show();
        return true;
    }

    public static boolean showFull(Context context) {
        final IosgramNowPlaying sheet = createFull(context);
        if (sheet == null) return false;
        sheet.show();
        return true;
    }

    private IosgramNowPlaying(Context context) {
        super(context, false, null);
        readColors();
        final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
        account = mo != null ? mo.currentAccount : UserConfig.selectedAccount;
        audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        occupyNavigationBar = true;
        drawNavigationBar = false;
        drawDoubleNavigationBar = false;
        setDimBehindAlpha(0x40); // #69: liquid glass sheet (blur behind) — like the native player
        setOverlayNavBarColor(0);

        root = new Root(context);
        containerView = root;


        grabber = new View(context);
        final GradientDrawable gb = new GradientDrawable();
        gb.setColor(org.telegram.ui.ios.IosColors.multAlpha(S, 0.5f));
        gb.setCornerRadius(dp(2.5f));
        grabber.setBackground(gb);
        root.addView(grabber);

        // artwork
        coverWrap = new FrameLayout(context);
        coverWrap.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                // #82 W4: the compact artwork is the big one scaled down — its radius shrank with it (≈4 dp at 65 dp).
                // Counter-scale towards 10 dp on screen in the compact (lyrics / queue) state.
                final float big = coverRadius(view.getWidth());
                final float small = coverCompactScale > 0 ? dp(10) / coverCompactScale : big;
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), big + (small - big) * coverCompactT);
            }
        });
        coverWrap.setClipToOutline(true);
        coverWrap.setElevation(dp(8));
        if (Build.VERSION.SDK_INT >= 28) {
            coverWrap.setOutlineAmbientShadowColor(0x66000000);
            coverWrap.setOutlineSpotShadowColor(0x66000000);
        }
        coverPlaceholder = new ImageView(context);
        coverPlaceholder.setScaleType(ImageView.ScaleType.CENTER);
        coverPlaceholder.setImageDrawable(new IosgramMusicUi.Glyph(IosgramMusicUi.NOTE, 112, S));
        final GradientDrawable pg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{org.telegram.ui.ios.IosColors.multAlpha(A, 0.30f), org.telegram.ui.ios.IosColors.multAlpha(A, 0.12f)});
        coverPlaceholder.setBackground(pg);
        coverWrap.addView(coverPlaceholder, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        coverView = new BackupImageView(context);
        coverView.getImageReceiver().setDelegate(new ImageReceiver.ImageReceiverDelegate() {
            @Override
            public void didSetImage(ImageReceiver imageReceiver, boolean set, boolean thumb, boolean memCache) {
                if (set && imageReceiver.getBitmap() != null) {
                    coverPlaceholder.setVisibility(View.INVISIBLE);
                }
            }
        });
        coverWrap.addView(coverView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        final float[] coverSwipeDown = new float[2];
        final boolean[] coverSwiping = new boolean[1];
        coverWrap.setOnTouchListener((v, ev) -> {
            if (mode != MODE_MAIN) return false;
            final int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                coverSwipeDown[0] = ev.getRawX();
                coverSwipeDown[1] = ev.getRawY();
                coverSwiping[0] = false;
                return false;
            } else if (act == MotionEvent.ACTION_MOVE) {
                final float dx = ev.getRawX() - coverSwipeDown[0];
                final float dy = ev.getRawY() - coverSwipeDown[1];
                if (!coverSwiping[0] && Math.abs(dx) > dp(18) && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                    coverSwiping[0] = true;
                    if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (coverSwiping[0]) {
                    final float damped = dx * 0.42f;
                    v.setTranslationX(damped);
                    v.setRotation(Math.max(-5f, Math.min(5f, damped / dp(45))));
                    return true;
                }
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                if (coverSwiping[0]) {
                    coverSwiping[0] = false;
                    final float dx = ev.getRawX() - coverSwipeDown[0];
                    final boolean trigger = act == MotionEvent.ACTION_UP && Math.abs(dx) > dp(58);
                    if (trigger) {
                        try {
                            v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                        } catch (Throwable ignore) {
                        }
                        if (dx < 0) MediaController.getInstance().playNextMessage();
                        else MediaController.getInstance().playPreviousMessage();
                    }
                    v.animate().translationX(0f).rotation(0f).setDuration(240)
                        .setInterpolator(org.telegram.ui.Components.CubicBezierInterpolator.EASE_OUT_QUINT).start();
                    return true;
                }
            }
            return false;
        });
        coverWrap.setOnClickListener(v -> {
            if (mode != MODE_MAIN) setMode(MODE_MAIN);
        });
        root.addView(coverWrap);

        // title (main)
        titleBlock = new LinearLayout(context);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        titleView = text(context, 24, IosFonts.semibold(), P);
        // Phase 33: SF Pro Display is already optically narrower than Text; -0.02f visibly squeezed track titles.
        titleView.setLetterSpacing(Math.max(0.004f, IosFonts.trackingEm(IosFonts.Design.DISPLAY, 24f)));
        // #72 M3: the author one step heavier than Regular — but with Bold Text Medium and Semibold both become Bold,
        // so the title and the author looked the same (#80): there the author stays one step under the title
        artistView = text(context, 19, IosFonts.boldText() ? IosFonts.regular() : IosFonts.medium(), S);
        artistView.setLetterSpacing(0f);
        // #69: centred under the big artwork (OverlayAudioPlayerControlsNode: expanded → title centred)
        titleView.setGravity(Gravity.CENTER_HORIZONTAL);
        artistView.setGravity(Gravity.CENTER_HORIZONTAL);
        titleBlock.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        titleBlock.addView(artistView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        root.addView(titleBlock);

        // title (compact header of lyrics/queue)
        compactBlock = new LinearLayout(context);
        compactBlock.setOrientation(LinearLayout.VERTICAL);
        compactBlock.setGravity(Gravity.CENTER_VERTICAL);
        compactTitle = text(context, 17, IosFonts.semibold(), P);
        compactTitle.setLetterSpacing(0f);
        compactArtist = text(context, 17, IosFonts.regular(), S);
        compactArtist.setLetterSpacing(0f);
        compactBlock.addView(compactTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        compactBlock.addView(compactArtist, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        compactBlock.setAlpha(0f);
        compactBlock.setOnClickListener(v -> setMode(MODE_MAIN));
        root.addView(compactBlock);

        // ♥ ⋯
        actionButtons = new LinearLayout(context);
        actionButtons.setOrientation(LinearLayout.HORIZONTAL);
        likeGlyph = new IosgramMusicUi.Glyph(IosgramMusicUi.HEART, 30, S);
        likeButton = circleButton(context, likeGlyph);
        likeButton.setOnClickListener(v -> toggleLike());
        moreButton = circleButton(context, new IosgramMusicUi.Glyph(IosgramMusicUi.ELLIPSIS, 30, S));
        moreButton.setOnClickListener(v -> showMore());
        root.addView(likeButton);
        root.addView(moreButton);

        // timeline
        timeline = new IosgramMusicUi.Slider(context, 6, 10);
        timeline.setTelegramStyle(F, org.telegram.ui.ios.IosColors.multAlpha(S, 0.35f), A);
        timeline.setDelegate(new IosgramMusicUi.Slider.Delegate() {
            @Override
            public void onDragStart() {
            }

            @Override
            public void onValueChanged(float value) {
                updateTimes(value);
            }

            @Override
            public void onDragEnd(float value) {
                final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
                if (mo != null) {
                    MediaController.getInstance().seekToProgress(mo, value);
                }
            }
        });
        root.addView(timeline);
        elapsedView = text(context, 12, IosFonts.semibold(), S);
        remainingView = text(context, 12, IosFonts.semibold(), S);
        remainingView.setGravity(Gravity.RIGHT);
        root.addView(elapsedView);
        root.addView(remainingView);

        // order · ⏮ · ▶︎ · ⏭ · repeat (as in the Telegram player)
        controls = new LinearLayout(context);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        rewindButton = controlButton(context, tinted(context, R.drawable.iosgram_mp_shuffle), 31); // #77 R4: SF shuffle / repeat match iOS — a bit smaller
        rewindButton.setOnClickListener(v -> cycleOrder());
        prevButton = controlButton(context, tinted(context, R.drawable.ios_globalmusicplayer_previous), 42);
        prevButton.setOnClickListener(v -> MediaController.getInstance().playPreviousMessage());
        playButton = controlButton(context, tinted(context, R.drawable.ios_globalmusicplayer_pause), 58);
        playButton.setOnClickListener(v -> togglePlay());
        nextButton = controlButton(context, tinted(context, R.drawable.ios_globalmusicplayer_next), 42);
        nextButton.setOnClickListener(v -> MediaController.getInstance().playNextMessage());
        forwardButton = controlButton(context, tinted(context, R.drawable.iosgram_mp_repeat), 31);
        forwardButton.setOnClickListener(v -> cycleRepeat());
        controls.addView(rewindButton, LayoutHelper.createLinear(0, CONTROLS_H, 0.8f));
        controls.addView(prevButton, LayoutHelper.createLinear(0, CONTROLS_H, 1f));
        controls.addView(playButton, LayoutHelper.createLinear(0, CONTROLS_H, 1.25f));
        controls.addView(nextButton, LayoutHelper.createLinear(0, CONTROLS_H, 1f));
        controls.addView(forwardButton, LayoutHelper.createLinear(0, CONTROLS_H, 0.8f));
        root.addView(controls);

        // volume
        volumeRow = new LinearLayout(context);
        volumeRow.setOrientation(LinearLayout.HORIZONTAL);
        volumeRow.setGravity(Gravity.CENTER_VERTICAL);
        final ImageView low = new ImageView(context);
        low.setImageDrawable(new IosgramMusicUi.Glyph(IosgramMusicUi.SPEAKER, 18, S));
        low.setScaleType(ImageView.ScaleType.CENTER);
        low.setOnClickListener(v -> stepVolume(-1));
        final ImageView high = new ImageView(context);
        high.setImageDrawable(new IosgramMusicUi.Glyph(IosgramMusicUi.SPEAKER_WAVES, 18, S));
        high.setScaleType(ImageView.ScaleType.CENTER);
        high.setOnClickListener(v -> stepVolume(1));
        volumeSlider = new IosgramMusicUi.Slider(context, 7, 13);
        volumeSlider.setDelegate(new IosgramMusicUi.Slider.Delegate() {
            @Override
            public void onDragStart() {
                volumeDragging = true;
            }

            @Override
            public void onValueChanged(float value) {
                applyVolume(value);
            }

            @Override
            public void onDragEnd(float value) {
                applyVolume(value);
                volumeDragging = false;
            }
        });
        volumeRow.addView(low, LayoutHelper.createLinear(28, 36, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));
        volumeRow.addView(volumeSlider, LayoutHelper.createLinear(0, 36, 1f, Gravity.CENTER_VERTICAL));
        volumeRow.addView(high, LayoutHelper.createLinear(28, 36, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));
        // #73 N16: the volume row is back — in the free space above lyrics · queue (as Apple Music / the old iOSgram player)
        volumeSlider.setTelegramStyle(F, org.telegram.ui.ios.IosColors.multAlpha(S, 0.35f), A);
        root.addView(volumeRow);

        // lyrics · queue
        bottomRow = new LinearLayout(context);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);
        // #73 N20: SF quote.bubble / list.bullet (were self-drawn)
        lyricsButton = toggleButton(context, new VGlyph(context, R.drawable.iosgram_mp_lyrics, BOTTOM_GLYPH, S));
        lyricsButton.setContentDescription(t("Текст песни", "Lyrics"));
        lyricsButton.setOnClickListener(v -> setMode(mode == MODE_LYRICS ? MODE_MAIN : MODE_LYRICS));
        queueButton = toggleButton(context, new VGlyph(context, R.drawable.iosgram_mp_queue, BOTTOM_GLYPH, S));
        queueButton.setContentDescription(t("Далее", "Up Next"));
        queueButton.setOnClickListener(v -> setMode(mode == MODE_QUEUE ? MODE_MAIN : MODE_QUEUE));
        bottomRow.addView(lyricsButton, LayoutHelper.createLinear(BOTTOM_BTN, BOTTOM_BTN));
        bottomRow.addView(new View(context), LayoutHelper.createLinear(0, 1, 1f));
        bottomRow.addView(queueButton, LayoutHelper.createLinear(BOTTOM_BTN, BOTTOM_BTN));
        root.addView(bottomRow);

        // lyrics list
        lyricsList = new FadeList(context, dp(56));
        lyricsList.setLayoutManager(new LinearLayoutManager(context));
        lyricsList.setAdapter(lyricsAdapter = new LyricsAdapter());
        lyricsList.setClipToPadding(false);
        lyricsList.setVisibility(View.GONE);
        lyricsList.setOnItemClickListener((view, position) -> {
            if (lyricSelecting) { // #77 R16: multi-line selection — a tap toggles the line
                toggleLyricLine(position);
                return;
            }
            if (lyrics != null && lyrics.synced && position >= 0 && position < lyrics.lines.size()) {
                final MessageObject m = MediaController.getInstance().getPlayingMessageObject();
                if (m != null) {
                    MediaController.getInstance().seekToProgressMs(m, lyrics.lines.get(position).timeMs);
                    lastUserLyricsScroll = 0;
                }
            }
        });
        lyricsList.setOnItemLongClickListener((view, position) -> {
            // #76 Q14: copy one line or the whole text
            if (lyrics == null || lyrics.lines.isEmpty() || position < 0 || position >= lyrics.lines.size()) return false;
            if (lyricSelecting) {
                // #77 R16: holding another line selects the whole range from the last tapped one
                selectLyricRange(position);
                try {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                } catch (Throwable ignore) {
                }
                return true;
            }
            final String line = lyrics.lines.get(position).text;
            final ItemOptions o = ItemOptions.makeOptions(root, resourcesProvider, view).setBlur(true, true);
            if (!TextUtils.isEmpty(line)) {
                o.add(R.drawable.msg_copy, t("Копировать строку", "Copy Line"), () -> copyText(line));
            }
            final int pressedLine = position;
            o.add(R.drawable.msg_select, t("Выбрать несколько строк", "Select Lines"), () -> startLyricSelection(pressedLine));
            o.add(R.drawable.msg_copy, t("Копировать весь текст", "Copy All Lyrics"), () -> {
                final StringBuilder sb = new StringBuilder();
                for (IosgramLyrics.Line l : lyrics.lines) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(l.text == null ? "" : l.text);
                }
                copyText(sb.toString());
            });
            if (lyrics.synced) {
                o.addGap();
                o.add(R.drawable.msg_speed, t("Сдвиг текста −0,5 с", "Sync Offset −0.5s"), () -> adjustLyricsOffset(-500));
                o.add(R.drawable.msg_speed, t("Сдвиг текста +0,5 с", "Sync Offset +0.5s"), () -> adjustLyricsOffset(500));
                if (lyricsSyncOffsetMs != 0) {
                    o.add(R.drawable.msg_reset, t("Сбросить сдвиг", "Reset Sync Offset"), () -> adjustLyricsOffset(-lyricsSyncOffsetMs));
                }
            }
            o.setGravity(Gravity.LEFT);
            o.show();
            try {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            } catch (Throwable ignore) {
            }
            return true;
        });
        lyricsList.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING || newState == RecyclerView.SCROLL_STATE_SETTLING) {
                    lastUserLyricsScroll = System.currentTimeMillis();
                }
            }
        });
        lyricsList.setOnTouchListener((v, ev) -> {
            final int a = ev.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE) {
                lyricsTouchHeld = true;
                lastUserLyricsScroll = System.currentTimeMillis();
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                lyricsTouchHeld = false;
                lastUserLyricsScroll = System.currentTimeMillis();
            }
            return false;
        });
        root.addView(lyricsList);

        // queue list
        queueList = new FadeList(context, dp(48));
        queueList.setLayoutManager(new LinearLayoutManager(context));
        queueList.setAdapter(queueAdapter = new QueueAdapter());
        queueList.setVisibility(View.GONE);
        queueList.setOnItemClickListener((view, position) -> {
            final int i = position - 1;
            if (i >= 0 && i < upNext.size()) {
                MediaController.getInstance().iosgramPlayQueueItem(upNext.get(i));
            }
        });
        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            private int dragFrom = -1, dragTo = -1;

            @Override
            public int getMovementFlags(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                if (viewHolder.getAdapterPosition() <= 0) return 0;
                return makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
            }

            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder source, @NonNull RecyclerView.ViewHolder target) {
                final int from = source.getAdapterPosition() - 1, to = target.getAdapterPosition() - 1;
                if (from < 0 || to < 0 || from >= upNext.size() || to >= upNext.size()) return false;
                if (dragFrom < 0) dragFrom = from;
                dragTo = to;
                upNext.add(to, upNext.remove(from));
                queueAdapter.notifyItemMoved(from + 1, to + 1);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }

            @Override
            public boolean isLongPressDragEnabled() {
                return true;
            }

            @Override
            public void onSelectedChanged(RecyclerView.ViewHolder viewHolder, int actionState) {
                super.onSelectedChanged(viewHolder, actionState);
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    viewHolder.itemView.setAlpha(0.85f);
                    viewHolder.itemView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                } else if (actionState == ItemTouchHelper.ACTION_STATE_IDLE && dragFrom >= 0 && dragTo >= 0) {
                    MediaController.getInstance().iosgramMoveUpNext(dragFrom, dragTo);
                    dragFrom = dragTo = -1;
                    refreshQueue();
                }
            }

            @Override
            public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                super.clearView(recyclerView, viewHolder);
                viewHolder.itemView.setAlpha(1f);
            }
        }).attachToRecyclerView(queueList);
        root.addView(queueList);

        updateAll(true);
        updateVolume();
        // 32c MUS-12: restore open Lyrics / Queue mode across screen rotations & sheet re-creation
        if (lastOpenMode != MODE_MAIN) {
            final int savedMode = lastOpenMode;
            AndroidUtilities.runOnUIThread(() -> setMode(savedMode));
        }
    }

    private boolean backgroundFromThumbAllowed = true;

    // ---- liquid glass (#69) ----------------------------------------------------------------------------------------

    /** blur-behind is on (Android 12+ with cross-window blur); otherwise a denser translucent fill */
    private boolean glass, glassNoBlur;
    private ValueAnimator blurAnimator;

    // #71 L3: the material from «iOS UI» — by default the blur of the chat context menu (snapshot of the window)
    private IosgramMaterial.Backdrop backdrop;
    private float backdropAlpha;
    private ValueAnimator backdropFadeAnimator;
    private static final boolean MENU_BLUR = true;

    private int glassFill() {
        final boolean darkTheme = AndroidUtilities.computePerceivedBrightness(P) > 0.5f;
        // #73 N13 (explicit designer exception): Now Playing always keeps context-menu frosted blur
        if (MENU_BLUR) {
            return androidx.core.graphics.ColorUtils.blendARGB(
                IosgramMaterial.fallbackTint(darkTheme),
                IosgramMaterial.blurTint(darkTheme),
                backdropAlpha
            );
        }
        if (!glass) return BG;
        if (glassNoBlur) return darkTheme ? 0xD81C1C1C : 0xE0F2F2F2;
        return darkTheme ? 0xA61C1C1C : 0xBFF2F2F2;
    }

    private int backdropCaptureGen;

    private void requestBackdropCapture(int attempt, int gen) {
        if (gen != backdropCaptureGen || !isShowing() || root == null) return;
        final android.app.Activity activity = AndroidUtilities.findActivity(getContext());
        if (activity == null) return;
        IosgramMaterial.capture(activity, 1.6f, b -> {
            if (gen != backdropCaptureGen || !isShowing() || root == null) {
                if (b != null) b.recycle();
                return;
            }
            if (b == null) {
                // Retry while the host window / decor finishes its first frame so the player never stays on fallback tint.
                if (attempt < 3) {
                    final long delay = attempt == 0 ? 80L : (attempt == 1 ? 180L : 360L);
                    root.postDelayed(() -> requestBackdropCapture(attempt + 1, gen), delay);
                }
                return;
            }
            final IosgramMaterial.Backdrop prev = backdrop;
            backdrop = b;
            if (prev != null && prev != b) prev.recycle();
            IosgramMaterial.watchLocation(root);
            if (backdropFadeAnimator != null) backdropFadeAnimator.cancel();
            backdropFadeAnimator = ValueAnimator.ofFloat(backdropAlpha, 1f);
            backdropFadeAnimator.setDuration(backdropAlpha > 0.5f ? 80 : 180);
            backdropFadeAnimator.addUpdateListener(v -> {
                backdropAlpha = (float) v.getAnimatedValue();
                if (root != null) root.invalidate();
            });
            backdropFadeAnimator.start();
        });
    }

    private void enableGlass() {
        if (getWindow() == null) return;
        if (MENU_BLUR || !IosgramMaterial.isGlass()) {
            glass = false;
            glassNoBlur = true;
            if (MENU_BLUR) {
                final int gen = ++backdropCaptureGen;
                if (backdrop == null) {
                    backdropAlpha = 0f;
                }
                requestBackdropCapture(0, gen);
            }
            if (root != null) root.invalidate();
            return;
        }
        try {
            final android.view.WindowManager wm = (android.view.WindowManager) getContext().getSystemService(Context.WINDOW_SERVICE);
            glass = true;
            if (Build.VERSION.SDK_INT < 31 || wm == null || !wm.isCrossWindowBlurEnabled()) {
                glassNoBlur = true;
            } else {
                final android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.flags |= android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                lp.setBlurBehindRadius(1);
                getWindow().setAttributes(lp);
                animateBlur(1, dp(26));
            }
            if (root != null) root.invalidate();
        } catch (Throwable e) {
            FileLog.e(e);
            glass = false;
        }
    }

    private void animateBlur(int from, int to) {
        if (Build.VERSION.SDK_INT < 31 || !glass || glassNoBlur) return;
        if (blurAnimator != null) blurAnimator.cancel();
        blurAnimator = ValueAnimator.ofInt(from, to);
        blurAnimator.setDuration(to > from ? 320 : 220);
        blurAnimator.addUpdateListener(a -> {
            final android.view.Window w = getWindow();
            if (w == null) return;
            try {
                final android.view.WindowManager.LayoutParams lp = w.getAttributes();
                lp.setBlurBehindRadius(Math.max(to == 0 ? 0 : 1, (int) a.getAnimatedValue()));
                w.setAttributes(lp);
            } catch (Throwable ignore) {
            }
        });
        blurAnimator.start();
    }

    /** A list that fades its own top/bottom edges (the view bounds, not the padding: lyrics use clipToPadding=false). */
    private static class FadeList extends RecyclerListView {
        private final int fade;
        private final Paint fadePaint = new Paint();
        private android.graphics.LinearGradient top, bottom;
        private int gradH = -1;

        FadeList(Context context, int fade) {
            super(context);
            this.fade = fade;
            fadePaint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT));
        }

        @Override
        public void draw(Canvas canvas) {
            final int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) {
                super.draw(canvas);
                return;
            }
            final boolean needTop = canScrollVertically(-1);
            final boolean needBottom = canScrollVertically(1);
            if (!needTop && !needBottom) {
                super.draw(canvas);
                return;
            }
            if (gradH != h) {
                gradH = h;
                final int steps = 9;
                final int[] tc = new int[steps];
                final int[] bc = new int[steps];
                final float[] fp = new float[steps];
                for (int i = 0; i < steps; i++) {
                    final float t = i / (float) (steps - 1);
                    final float s = t * t * (3f - 2f * t);
                    tc[i] = Math.round(255 * (1f - s)) << 24;
                    bc[i] = Math.round(255 * s) << 24;
                    fp[i] = t;
                }
                top = new android.graphics.LinearGradient(0, 0, 0, fade, tc, fp, android.graphics.Shader.TileMode.CLAMP);
                bottom = new android.graphics.LinearGradient(0, h - fade * 1.6f, 0, h, bc, fp, android.graphics.Shader.TileMode.CLAMP);
            }
            final int sc = canvas.saveLayer(0, 0, w, h, null);
            super.draw(canvas);
            if (needTop) {
                fadePaint.setShader(top);
                canvas.drawRect(0, 0, w, fade, fadePaint);
            }
            if (needBottom) {
                fadePaint.setShader(bottom);
                canvas.drawRect(0, h - fade * 1.6f, w, h, fadePaint);
            }
            canvas.restoreToCount(sc);
        }
    }

    private float coverCompactT, coverCompactScale;

    private static float coverRadius(int side) {
        return Math.max(dp(14), side * 0.06f); // #69: rounder, in proportion to the screen
    }

    // ---- life cycle ------------------------------------------------------------------------------------------------

    @Override
    public void show() {
        super.show();
        enableGlass();
        final NotificationCenter nc = NotificationCenter.getInstance(account);
        nc.addObserver(this, NotificationCenter.messagePlayingDidStart);
        nc.addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        nc.addObserver(this, NotificationCenter.messagePlayingDidReset);
        nc.addObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        nc.addObserver(this, NotificationCenter.musicDidLoad);
        nc.addObserver(this, NotificationCenter.moreMusicDidLoad);
        nc.addObserver(this, NotificationCenter.fileLoaded);
        IosgramMusicLikes.addListener(this);
        try {
            volumeReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (!volumeDragging) updateVolume();
                }
            };
            final IntentFilter filter = new IntentFilter("android.media.VOLUME_CHANGED_ACTION");
            if (Build.VERSION.SDK_INT >= 33) {
                getContext().registerReceiver(volumeReceiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                getContext().registerReceiver(volumeReceiver, filter);
            }
        } catch (Throwable e) {
            volumeReceiver = null;
        }
        try {
            final boolean light = AndroidUtilities.computePerceivedBrightness(BG) > 0.5f;
            AndroidUtilities.setLightNavigationBar(this, light);
            AndroidUtilities.setLightStatusBar(this, light);
        } catch (Throwable ignore) {
        }
    }

    @Override
    public void dismiss() {
        animateBlur(dp(26), 0);
        super.dismiss();
    }

    @Override
    public void dismissInternal() {
        backdropCaptureGen++;
        final NotificationCenter nc = NotificationCenter.getInstance(account);
        nc.removeObserver(this, NotificationCenter.messagePlayingDidStart);
        nc.removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        nc.removeObserver(this, NotificationCenter.messagePlayingDidReset);
        nc.removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        nc.removeObserver(this, NotificationCenter.musicDidLoad);
        nc.removeObserver(this, NotificationCenter.moreMusicDidLoad);
        nc.removeObserver(this, NotificationCenter.fileLoaded);
        IosgramMusicLikes.removeListener(this);
        if (backdropFadeAnimator != null) {
            backdropFadeAnimator.cancel();
            backdropFadeAnimator = null;
        }
        if (blurAnimator != null) {
            blurAnimator.cancel();
            blurAnimator = null;
        }
        if (backdrop != null) {
            backdrop.recycle();
            backdrop = null;
            backdropAlpha = 0f;
        }
        if (volumeReceiver != null) {
            try {
                getContext().unregisterReceiver(volumeReceiver);
            } catch (Throwable ignore) {
            }
            volumeReceiver = null;
        }
        super.dismissInternal();
    }

    @Override
    protected boolean canDismissWithSwipe() {
        if (timeline.isDragging() || volumeSlider.isDragging()) return false;
        if (mode == MODE_LYRICS) return !lyricsList.canScrollVertically(-1);
        if (mode == MODE_QUEUE) return !queueList.canScrollVertically(-1);
        return true;
    }

    @Override
    public void didReceivedNotification(int id, int acc, Object... args) {
        if (id == NotificationCenter.messagePlayingDidStart || id == NotificationCenter.messagePlayingPlayStateChanged) {
            updateAll(false);
        } else if (id == NotificationCenter.messagePlayingDidReset) {
            final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
            if (mo == null || !mo.isMusic()) {
                dismiss();
            } else {
                updateAll(false);
            }
        } else if (id == NotificationCenter.messagePlayingProgressDidChanged) {
            updateProgress();
        } else if (id == NotificationCenter.musicDidLoad || id == NotificationCenter.moreMusicDidLoad) {
            refreshQueue();
        } else if (id == NotificationCenter.fileLoaded) {
            // the file of the current track finished downloading: real artwork and lyrics from the tags may appear
            if (current != null && args.length > 0 && args[0] instanceof String && args[0].equals(FileLoader.getAttachFileName(current.getDocument()))) {
                AndroidUtilities.runOnUIThread(() -> {
                    coverKey = null;
                    updateCover();
                }, 300);
            }
        }
    }

    @Override
    public void onLikesChanged() {
        updateLike(false);
    }

    // ---- state -----------------------------------------------------------------------------------------------------

    private void updateAll(boolean first) {
        final MediaController mc = MediaController.getInstance();
        final MessageObject mo = mc.getPlayingMessageObject();
        if (mo == null) return;
        final boolean trackChanged = current == null || current.getId() != mo.getId() || current.getDialogId() != mo.getDialogId()
            || current.getDocument() != null && mo.getDocument() != null && current.getDocument().id != mo.getDocument().id;
        current = mo;
        final String title = mo.getMusicTitle();
        final String artist = mo.getMusicAuthor();
        titleView.setText(title);
        artistView.setText(artist);
        compactTitle.setText(title);
        compactArtist.setText(artist);
        if (trackChanged) {
            if (!first) {
                IosgramMusicSession.onTrackChanged();
            }
            IosgramMusicSession.saveProgress(mo);
            updateCover();
            updateLike(false);
            lyricsIndex = -1;
            stopLyricSelection();
            if (mode == MODE_LYRICS) loadLyrics();
            refreshQueue();
        }
        final boolean nowPaused = mc.isMessagePaused();
        if (first || nowPaused != paused) {
            paused = nowPaused;
            playButton.setImageDrawable(tinted(getContext(), paused ? R.drawable.ios_globalmusicplayer_play : R.drawable.ios_globalmusicplayer_pause));
            playButton.setContentDescription(paused ? t("Играть", "Play") : t("Пауза", "Pause"));
            animateCoverScale(first);
        }
        updateModes();
        updateProgress();
    }

    private void updateCover() {
        final MessageObject mo = current;
        if (mo == null) return;
        final AudioInfo info = MediaController.getInstance().getAudioInfo();
        final TLRPC.Document doc = mo.getDocument();
        final String own = doc != null ? IosgramMusicEdits.cover(doc.id) : null; // #72 M3: own cover
        final String key = (doc != null ? doc.id : mo.getId()) + "_" + (info != null && info.getCover() != null) + "_" + own;
        if (key.equals(coverKey)) return;
        coverKey = key;
        if (own != null) {
            backgroundFromThumbAllowed = true;
            coverView.setImage(ImageLocation.getForPath(own), null, (Drawable) null, mo);
            coverPlaceholder.setVisibility(View.INVISIBLE);
            return;
        }
        backgroundFromThumbAllowed = true;
        coverPlaceholder.setVisibility(View.VISIBLE);
        // Never overwrite an authentic track cover (own edit, native provider cover, ID3 HQ cover,
        // or embedded Telegram thumb) with a fuzzy iTunes search guess that swaps in ~1s later.
        final String attachPath = mo.messageOwner != null ? mo.messageOwner.attachPath : null;
        final boolean isNativeProvider = org.telegram.ui.iosgram.music.IosgramMusicTrack.isMusicUri(attachPath);
        final org.telegram.ui.iosgram.music.IosgramMusicTrack nativeTrack = isNativeProvider
            ? org.telegram.ui.iosgram.music.IosgramMusicProviders.findTrackByUri(attachPath) : null;
        final boolean hasNativeCover = nativeTrack != null && !TextUtils.isEmpty(nativeTrack.coverUrl);
        final TLRPC.PhotoSize thumb = doc != null ? FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 360) : null;
        final boolean hasEmbedded = thumb instanceof TLRPC.TL_photoSize || thumb instanceof TLRPC.TL_photoSizeProgressive;
        final String hq = IosgramCoverCache.get(mo, () -> {
            if (key.equals(coverKey)) {
                coverKey = null;
                updateCover();
            }
        });
        ImageLocation primaryLoc = null;
        ImageLocation thumbLocation = null;
        if (hq != null) {
            primaryLoc = ImageLocation.getForPath(hq);
        } else if (hasNativeCover) {
            primaryLoc = ImageLocation.getForPath(nativeTrack.coverUrl);
        } else if (hasEmbedded) {
            thumbLocation = ImageLocation.getForDocument(thumb, doc);
        } else if (info != null && info.getCover() != null) {
            coverView.setImageBitmap(info.getCover());
            coverPlaceholder.setVisibility(View.INVISIBLE);
            return;
        } else if (!isNativeProvider) {
            final String artworkUrl = MessageObject.iosgramStrictArtworkUrl(doc, false);
            if (!TextUtils.isEmpty(artworkUrl)) {
                primaryLoc = ImageLocation.getForPath(artworkUrl);
            }
            final String small = MessageObject.iosgramStrictArtworkUrl(doc, true);
            if (!TextUtils.isEmpty(small)) {
                thumbLocation = ImageLocation.getForPath(small);
            }
        }
        if (primaryLoc != null) {
            coverView.setImage(primaryLoc, null, thumbLocation, null, null, 0, 1, mo);
        } else if (thumbLocation != null) {
            coverView.setImage(null, null, thumbLocation, null, null, 0, 1, mo);
        } else if (info != null && info.getCover() != null) {
            coverView.setImageBitmap(info.getCover());
            coverPlaceholder.setVisibility(View.INVISIBLE);
        } else {
            coverView.setImageDrawable(null);
        }
    }

    private long smoothAnchorMs;
    private float smoothAnchorProgress = -1f;
    private int smoothAnchorMsgId;
    private int lastElapsedSec = Integer.MIN_VALUE;
    private int lastRemainingSec = Integer.MIN_VALUE;
    private boolean smoothTickPosted;

    private final Runnable smoothProgressRunnable = new Runnable() {
        @Override
        public void run() {
            smoothTickPosted = false;
            if (!isShowing() || root == null || !root.isAttachedToWindow()
                    || root.getWindowVisibility() != View.VISIBLE
                    || !org.telegram.messenger.ApplicationLoader.isScreenOn
                    || org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
                return;
            }
            final MediaController mc = MediaController.getInstance();
            final MessageObject mo = mc.getPlayingMessageObject();
            if (mo == null || mc.isMessagePaused()) {
                return;
            }
            if (!timeline.isDragging()) {
                final float p = computeSmoothProgress(mo);
                timeline.setValue(p);
                updateTimes(p);
            }
            scheduleSmoothProgress();
        }
    };

    private float computeSmoothProgress(MessageObject mo) {
        if (mo == null) return 0f;
        final float raw = Math.max(0f, Math.min(1f, mo.audioProgress));
        final int id = mo.getId();
        final long now = android.os.SystemClock.elapsedRealtime();
        if (id != smoothAnchorMsgId || smoothAnchorProgress < 0f || Math.abs(raw - smoothAnchorProgress) > 0.0001f) {
            smoothAnchorMsgId = id;
            smoothAnchorProgress = raw;
            smoothAnchorMs = now;
        }
        final MediaController mc = MediaController.getInstance();
        final long docId = mo.getDocument() != null ? mo.getDocument().id : 0L;
        if (mc.isMessagePaused() || mc.isDownloadingCurrentMessage()
                || org.telegram.ui.iosgram.music.IosgramMusicProviders.isResolvingStream(docId)) {
            return raw;
        }
        // Never extrapolate past 0 while resolving/buffering or when synthetic stream duration is unknown (<= 1s)
        final double durSec = mo.getDuration();
        if (durSec <= 1.5 || (raw <= 0.0001f && mo.audioProgressSec <= 0)) {
            return raw;
        }
        final float speed = Math.max(0.25f, mc.getPlaybackSpeed(true));
        final float dtSec = Math.min(0.6f, Math.max(0f, (now - smoothAnchorMs) / 1000f));
        final float interp = smoothAnchorProgress + (float) ((dtSec * speed) / durSec);
        return Math.max(0f, Math.min(1f, interp));
    }

    private void scheduleSmoothProgress() {
        if (smoothTickPosted || root == null) return;
        if (!isShowing() || !root.isAttachedToWindow() || root.getWindowVisibility() != View.VISIBLE) return;
        if (!org.telegram.messenger.ApplicationLoader.isScreenOn || org.telegram.messenger.ApplicationLoader.mainInterfacePaused) return;
        if (MediaController.getInstance().isMessagePaused()) return;
        smoothTickPosted = true;
        root.postOnAnimation(smoothProgressRunnable);
    }

    private void updateProgress() {
        final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
        if (mo == null) return;
        final float p = computeSmoothProgress(mo);
        if (!timeline.isDragging()) {
            timeline.setValue(p);
            updateTimes(p);
        }
        try {
            final float buffered = FileLoader.getInstance(account).getBufferedProgressFromPosition(mo.audioProgress, FileLoader.getAttachFileName(mo.getDocument()));
            timeline.setSecondary(buffered);
        } catch (Throwable ignore) {
        }
        if (mode == MODE_LYRICS) updateLyricsPosition(false);
        scheduleSmoothProgress();
    }

    private void updateTimes(float progress) {
        final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
        int duration = mo != null ? (int) Math.round(mo.getDuration()) : 0;
        if (duration <= 1 && mo != null) {
            if (mo.audioPlayerDuration > 1) {
                duration = mo.audioPlayerDuration;
            } else {
                final int known = org.telegram.ui.iosgram.music.IosgramMusicProviders.lookupKnownDuration(mo);
                if (known > 1) {
                    duration = known;
                }
            }
            if (duration > 1) {
                org.telegram.ui.iosgram.music.IosgramMusicProviders.backfillMessageDuration(mo, duration);
            }
        }
        final String ap = mo != null && mo.messageOwner != null ? mo.messageOwner.attachPath : null;
        final boolean unknownStreamDur = ap != null && ap.startsWith("iosmusic://") && duration <= 1;
        if (unknownStreamDur) {
            final int livePos = mo != null ? Math.max(0, mo.audioProgressSec) : 0;
            if (lastElapsedSec != livePos) {
                lastElapsedSec = livePos;
                elapsedView.setText(AndroidUtilities.formatShortDuration(livePos));
            }
            if (lastRemainingSec != -999) {
                lastRemainingSec = -999;
                remainingView.setText("--:--");
            }
            return;
        }
        final int pos = Math.max(0, Math.min(duration, Math.round(duration * progress)));
        final int rem = Math.max(0, duration - pos);
        if (pos != lastElapsedSec) {
            lastElapsedSec = pos;
            elapsedView.setText(AndroidUtilities.formatShortDuration(pos));
        }
        if (rem != lastRemainingSec) {
            lastRemainingSec = rem;
            remainingView.setText("-" + AndroidUtilities.formatShortDuration(rem));
        }
    }

    private void togglePlay() {
        final MediaController mc = MediaController.getInstance();
        final MessageObject mo = mc.getPlayingMessageObject();
        if (mo == null) return;
        if (mc.isMessagePaused()) {
            mc.playMessage(mo);
        } else {
            mc.pauseMessage(mo);
        }
        playButton.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    }

    private void seekBy(int deltaMs) {
        final MediaController mc = MediaController.getInstance();
        final MessageObject mo = mc.getPlayingMessageObject();
        if (mo == null) return;
        final long durationMs = (long) (mo.getDuration() * 1000);
        final long posMs = (long) (mo.audioProgress * durationMs);
        final long target = Math.max(0, Math.min(durationMs - 500, posMs + deltaMs));
        mc.seekToProgressMs(mo, target);
    }

    private void animateCoverScale(boolean immediate) {
        coverScaleTarget = 1f; // the Telegram player does not «breathe» the artwork
        if (immediate) {
            coverWrap.setScaleX(coverScaleTarget);
            coverWrap.setScaleY(coverScaleTarget);
            coverWrap.setElevation(dp(8));
            return;
        }
        if (mode != MODE_MAIN) {
            return; // the compact artwork does not breathe
        }
        if (coverSpringX == null) {
            coverSpringX = new SpringAnimation(coverWrap, DynamicAnimation.SCALE_X);
            coverSpringY = new SpringAnimation(coverWrap, DynamicAnimation.SCALE_Y);
            for (SpringAnimation s : new SpringAnimation[]{coverSpringX, coverSpringY}) {
                s.setMinimumVisibleChange(0.002f); // 32c UIB-67: clean spring tail cutoff on LTPO 1-120 Hz VRR displays
                s.setSpring(new SpringForce().setDampingRatio(0.62f).setStiffness(320f));
            }
        }
        coverSpringX.animateToFinalPosition(coverScaleTarget);
        coverSpringY.animateToFinalPosition(coverScaleTarget);
        final ValueAnimator elev = ValueAnimator.ofFloat(coverWrap.getElevation(), dp(8));
        elev.setDuration(350);
        elev.addUpdateListener(a -> coverWrap.setElevation((float) a.getAnimatedValue()));
        elev.start();
    }

    private void updateLike(boolean animated) {
        final boolean liked = current != null && IosgramMusicLikes.isLiked(current);
        final IosgramMusicUi.Glyph g = new IosgramMusicUi.Glyph(liked ? IosgramMusicUi.HEART_FILL : IosgramMusicUi.HEART, 30, liked ? A : S);
        likeButton.setImageDrawable(g);
        likeButton.setContentDescription(liked ? t("Убрать из любимых", "Remove from Favourites") : t("В любимые", "Add to Favourites"));
        if (animated) {
            likeButton.setScaleX(0.6f);
            likeButton.setScaleY(0.6f);
            likeButton.animate().scaleX(1f).scaleY(1f).setInterpolator(new android.view.animation.OvershootInterpolator(3f)).setDuration(320).start();
        }
    }

    private void toggleLike() {
        if (current == null) return;
        IosgramMusicLikes.toggle(current);
        updateLike(true);
        likeButton.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    }

    private void readColors() {
        P = org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhiteBlackText);
        S = org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhiteGrayText);
        T3 = org.telegram.ui.ios.IosColors.multAlpha(S, 0.7f);
        F = org.telegram.ui.ios.IosColors.multAlpha(P, 0.10f);
        L = org.telegram.ui.ios.IosColors.multAlpha(P, 0.32f);
        A = org.telegram.ui.ios.IosColors.accent();
        BG = org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_windowBackgroundWhite);
    }

    /** order: regular → reversed → shuffle (OverlayAudioPlayerControlsNode cycles the same way) */
    private void cycleOrder() {
        final int type = SharedConfig.shuffleMusic ? 2 : SharedConfig.playOrderReversed ? 1 : 0;
        MediaController.getInstance().setPlaybackOrderType(type == 0 ? 1 : type == 1 ? 2 : 0);
        rewindButton.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        updateModes();
        refreshQueue();
    }

    private void cycleRepeat() {
        final int r = SharedConfig.repeatMode;
        SharedConfig.setRepeatMode(r == 0 ? 1 : r == 1 ? 2 : 0);
        forwardButton.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        updateModes();
        refreshQueue();
    }

    private void updateModes() {
        final Drawable order = getContext().getResources().getDrawable(SharedConfig.shuffleMusic ? R.drawable.iosgram_mp_shuffle : SharedConfig.playOrderReversed ? R.drawable.iosgram_mp_reverse : R.drawable.iosgram_mp_shuffle).mutate(); // #73 N20
        order.setColorFilter(new android.graphics.PorterDuffColorFilter(SharedConfig.shuffleMusic || SharedConfig.playOrderReversed ? A : S, android.graphics.PorterDuff.Mode.SRC_IN));
        rewindButton.setImageDrawable(order);
        rewindButton.setContentDescription(SharedConfig.shuffleMusic ? t("Перемешать", "Shuffle") : SharedConfig.playOrderReversed ? t("Обратный порядок", "Reverse Order") : t("По порядку", "In Order"));
        final int r = SharedConfig.repeatMode;
        final Drawable repeat = getContext().getResources().getDrawable(r == 2 ? R.drawable.iosgram_mp_repeat1 : R.drawable.iosgram_mp_repeat).mutate(); // #73 N20
        repeat.setColorFilter(new android.graphics.PorterDuffColorFilter(r != 0 ? A : S, android.graphics.PorterDuff.Mode.SRC_IN));
        forwardButton.setImageDrawable(repeat);
        forwardButton.setContentDescription(r == 2 ? t("Повтор песни", "Repeat One") : r == 1 ? t("Повтор", "Repeat") : t("Без повтора", "No Repeat"));
    }

    // ---- volume ----------------------------------------------------------------------------------------------------

    private void updateVolume() {
        if (audioManager == null) return;
        try {
            final int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            final int cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            volumeSlider.setValue(max > 0 ? cur / (float) max : 0);
        } catch (Throwable ignore) {
        }
    }

    private void applyVolume(float value) {
        if (audioManager == null) return;
        try {
            final int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            final int target = Math.round(value * max);
            if (target != audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void stepVolume(int dir) {
        if (audioManager == null) return;
        try {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
            updateVolume();
        } catch (Throwable ignore) {
        }
    }

    // ---- ⋯ menu ----------------------------------------------------------------------------------------------------

    private void showMore() {
        final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
        if (mo == null) return;
        final String attach = mo.messageOwner != null ? mo.messageOwner.attachPath : null;
        final boolean isIosMusic = org.telegram.ui.iosgram.music.IosgramMusicTrack.isMusicUri(attach);
        final boolean isSaf = attach != null && attach.startsWith("content://");
        final ItemOptions o = ItemOptions.makeOptions(root, resourcesProvider, moreButton).setBlur(true, true);
        if (!isIosMusic && !isSaf) {
            o.add(R.drawable.msg_message, t("Перейти к сообщению", "Show in Chat"), () -> openMessage(mo));
            o.add(R.drawable.msg_share, t("Поделиться", "Share"), () -> {
                try {
                    final ShareAlert alert = ShareAlert.createShareAlert(getContext(), mo, null, false, null, false);
                    alert.show();
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            });
        } else if (isIosMusic) {
            org.telegram.ui.iosgram.music.IosgramMusicProviders.prefetchTrackForShare(mo);
            o.add(R.drawable.msg_share, t("Поделиться в чат", "Share to Chat"), () -> {
                try {
                    org.telegram.ui.iosgram.music.IosgramMusicProviders.prefetchTrackForShare(mo);
                    final ShareAlert alert = ShareAlert.createShareAlert(getContext(), mo, null, false, null, false);
                    alert.show();
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            });
            final org.telegram.ui.iosgram.music.IosgramMusicTrack mtr =
                org.telegram.ui.iosgram.music.IosgramMusicProviders.findTrackByUri(attach);
            if (mtr != null && !org.telegram.ui.iosgram.music.IosgramMusicProviders.isTrackSaved(mtr.ensureDocId())) {
                o.add(R.drawable.msg_download, t("Сохранить в медиатеку", "Save to Library"), () -> {
                    IosgramMusicLibrary.get(account).addMessageObject(mo);
                    try {
                        org.telegram.ui.Components.BulletinFactory.of(root, resourcesProvider)
                            .createSimpleBulletin(R.raw.contact_check, t("Добавлено в медиатеку", "Added to Library")).show();
                    } catch (Throwable ignore) {}
                });
            }
            final String shareUrl = mtr != null && !TextUtils.isEmpty(mtr.webUrl)
                ? mtr.webUrl : (mo.messageOwner != null ? mo.messageOwner.message : null);
            if (!TextUtils.isEmpty(shareUrl)) {
                o.add(R.drawable.msg_link, t("Скопировать ссылку", "Copy Track Link"), () -> copyText(shareUrl));
            }
        }
        final float speed = MediaController.getInstance().getPlaybackSpeed(true);
        o.add(R.drawable.msg_speed, t("Скорость", "Speed") + ", " + formatSpeed(speed), this::showSpeed);
        final int cf = IosgramConfig.getCrossfadeSeconds();
        o.add(R.drawable.msg_tone_on, t("Плавный переход", "Crossfade") + ", " + (cf == 0 ? t("Выкл.", "Off") : (cf + t(" с", " s"))), this::showCrossfadeMenu);
        if (lyrics != null && lyrics.synced) {
            final String sign = lyricsSyncOffsetMs > 0 ? "+" : "";
            final String offLabel = String.format(Locale.US, "%s%.1f %s", sign, lyricsSyncOffsetMs / 1000f, t("с", "s"));
            o.add(R.drawable.msg_retry, t("Сдвиг текста (−0.5 с)", "Lyrics Offset (−0.5 s)") + " [" + offLabel + "]", () -> adjustLyricsOffset(-500));
            o.add(R.drawable.msg_retry, t("Сдвиг текста (+0.5 с)", "Lyrics Offset (+0.5 s)"), () -> adjustLyricsOffset(500));
        }
        o.add(R.drawable.msg_autodelete, IosgramMusicSession.sleepTimerLabel(), () -> IosgramMusicSession.showSleepTimerDialog(getContext(), null));
        o.setGravity(Gravity.RIGHT);
        o.show();
    }

    private void showCrossfadeMenu() {
        final ItemOptions o = ItemOptions.makeOptions(root, resourcesProvider, moreButton).setBlur(true, true);
        final int cur = IosgramConfig.getCrossfadeSeconds();
        final int[] opts = {0, 2, 4, 6};
        for (int sec : opts) {
            final int s = sec;
            o.add(s == cur ? R.drawable.checkbig : 0, s == 0 ? t("Выкл.", "Off") : (s + t(" с", " s")), () -> {
                IosgramConfig.setCrossfadeSeconds(s);
                try {
                    org.telegram.ui.Components.BulletinFactory.of(root, resourcesProvider)
                        .createSimpleBulletin(R.raw.contact_check, s == 0 ? t("Плавный переход выключен", "Crossfade off") : (t("Плавный переход: ", "Crossfade: ") + s + t(" с", " s")))
                        .show();
                } catch (Throwable ignore) {}
            });
        }
        o.setGravity(Gravity.RIGHT).show();
    }

    private void adjustLyricsOffset(long deltaMs) {
        lyricsSyncOffsetMs = Math.max(-15000L, Math.min(15000L, lyricsSyncOffsetMs + deltaMs));
        if (!TextUtils.isEmpty(lyricsKey)) {
            IosgramConfig.prefs().edit().putLong("lrc_off_" + lyricsKey, lyricsSyncOffsetMs).apply();
        }
        lyricsIndex = -1;
        updateLyricsPosition(true);
        try {
            final String sign = lyricsSyncOffsetMs > 0 ? "+" : "";
            org.telegram.ui.Components.BulletinFactory.of(root, resourcesProvider)
                .createSimpleBulletin(R.raw.contact_check, t("Сдвиг текста: ", "Lyrics offset: ") + String.format(Locale.US, "%s%.1f %s", sign, lyricsSyncOffsetMs / 1000f, t("с", "s")))
                .show();
        } catch (Throwable ignore) {}
    }

    private void copyText(String text) {
        if (TextUtils.isEmpty(text)) return;
        if (AndroidUtilities.addToClipboard(text)) {
            try {
                org.telegram.ui.Components.BulletinFactory.of(root, resourcesProvider).createCopyBulletin(t("Текст скопирован", "Text copied")).show();
            } catch (Throwable ignore) {
            }
        }
    }

    private static String formatSpeed(float s) {
        String v = String.format(Locale.US, "%.2f", s);
        while (v.contains(".") && (v.endsWith("0") || v.endsWith("."))) v = v.substring(0, v.length() - 1);
        return v.replace('.', IosgramConfig.isRussian() ? ',' : '.') + "×";
    }

    private void showSpeed() {
        // #73 N17: a scale in 0.05 steps + «Менять высоту тона» instead of six fixed speeds
        final ItemOptions o = ItemOptions.makeOptions(root, resourcesProvider, moreButton).setBlur(true, true);
        final int text = org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_actionBarDefaultSubmenuItem, resourcesProvider);
        final int sub = org.telegram.ui.ios.IosColors.multAlpha(text, 0.55f);
        o.addView(new IosgramSpeedScale(getContext(), text, sub, A), LayoutHelper.createLinear(300, LayoutHelper.WRAP_CONTENT));
        o.setGravity(Gravity.RIGHT);
        o.show();
    }

    private void openMessage(MessageObject mo) {
        final BaseFragment last = LaunchActivity.getSafeLastFragment();
        if (last == null) return;
        if (UserConfig.selectedAccount != mo.currentAccount && LaunchActivity.instance != null) {
            LaunchActivity.instance.switchToAccount(mo.currentAccount, true);
        }
        long did = mo.getDialogId();
        final Bundle args = new Bundle();
        if (DialogObject.isEncryptedDialog(did)) {
            args.putInt("enc_id", DialogObject.getEncryptedChatId(did));
        } else if (DialogObject.isUserDialog(did)) {
            args.putLong("user_id", did);
        } else {
            final TLGen_Chat chat = MessagesController.getInstance(mo.currentAccount).getChat(-did);
            if (chat != null && chat.migrated_to != null) {
                args.putLong("migrated_to", did);
                did = -chat.migrated_to.channel_id;
            }
            args.putLong("chat_id", -did);
        }
        args.putInt("message_id", mo.getId());
        dismiss();
        final BaseFragment target = LaunchActivity.getSafeLastFragment();
        if (target != null) target.presentFragment(new ChatActivity(args));
    }

    // ---- modes -----------------------------------------------------------------------------------------------------

    private static int lastOpenMode = MODE_MAIN;

    private void setMode(int newMode) {
        if (newMode == mode) return;
        final int old = mode;
        mode = newMode;
        lastOpenMode = newMode;
        if (mode != MODE_LYRICS) stopLyricSelection();
        updateToggle(lyricsButton, mode == MODE_LYRICS);
        updateToggle(queueButton, mode == MODE_QUEUE);
        if (mode == MODE_LYRICS) {
            loadLyrics();
        } else if (mode == MODE_QUEUE) {
            refreshQueue();
        }
        final RecyclerListView show = mode == MODE_LYRICS ? lyricsList : mode == MODE_QUEUE ? queueList : null;
        final RecyclerListView hide = old == MODE_LYRICS ? lyricsList : old == MODE_QUEUE ? queueList : null;
        if (show != null) {
            show.setVisibility(View.VISIBLE);
            show.setAlpha(0f);
            show.animate().alpha(1f).setStartDelay(old == MODE_MAIN ? 120 : 0).setDuration(220).start();
        }
        if (hide != null) {
            hide.animate().alpha(0f).setStartDelay(0).setDuration(160).withEndAction(() -> {
                if (mode != (hide == lyricsList ? MODE_LYRICS : MODE_QUEUE)) hide.setVisibility(View.GONE);
            }).start();
        }
        final float target = mode == MODE_MAIN ? 0f : 1f;
        if (target != compact) {
            if (coverSpringX != null) {
                coverSpringX.cancel();
                coverSpringY.cancel();
            }
            if (modeAnimator != null) modeAnimator.cancel();
            modeAnimator = ValueAnimator.ofFloat(compact, target);
            modeAnimator.setDuration(420);
            modeAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            modeAnimator.addUpdateListener(a -> {
                compact = (float) a.getAnimatedValue();
                root.applyCompact();
            });
            modeAnimator.start();
        }
    }

    private void updateToggle(ImageView button, boolean active) {
        // #69: the active lyrics/queue button is highlighted with a rounded square (glyph in the sheet colour on it)
        final boolean darkTheme = AndroidUtilities.computePerceivedBrightness(P) > 0.5f;
        final Drawable d = button.getDrawable();
        if (d instanceof VGlyph && (button == lyricsButton || button == queueButton)) {
            // #76 Q10: as iOS — the outline glyph turns into its filled variant (no white rectangle behind it)
            final boolean lyr = button == lyricsButton;
            ((VGlyph) d).setRes(getContext(), active ? (lyr ? R.drawable.iosgram_mp_lyrics_fill : R.drawable.iosgram_mp_queue_fill)
                : (lyr ? R.drawable.iosgram_mp_lyrics : R.drawable.iosgram_mp_queue));
            ((VGlyph) d).setColor(active ? P : S);
            button.setBackground(null);
            return;
        }
        if (d instanceof IosgramMusicUi.Glyph && ((IosgramMusicUi.Glyph) d).type == IosgramMusicUi.LYRICS) {
            // #71: the lyrics glyph is itself the rounded square with «Aa» — filled when on, no extra highlight
            ((IosgramMusicUi.Glyph) d).setActive(active);
            ((IosgramMusicUi.Glyph) d).setColor(active ? P : S);
            button.setBackground(null);
            return;
        }
        if (d instanceof IosgramMusicUi.Glyph) {
            ((IosgramMusicUi.Glyph) d).setColor(active ? (darkTheme ? 0xFF1C1C1E : 0xFFFFFFFF) : S);
        } else if (d instanceof VGlyph) {
            ((VGlyph) d).setColor(active ? (darkTheme ? 0xFF1C1C1E : 0xFFFFFFFF) : S);
        }
        final GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(12));
        bg.setColor(active ? org.telegram.ui.ios.IosColors.multAlpha(P, 0.88f) : 0);
        button.setBackground(bg);
    }

    private static int darken(int c) {
        final int r = (int) (((c >> 16) & 0xFF) * 0.55f), g = (int) (((c >> 8) & 0xFF) * 0.55f), b = (int) ((c & 0xFF) * 0.55f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    // ---- lyrics ----------------------------------------------------------------------------------------------------

    private void loadLyrics() {
        final MessageObject mo = current;
        if (mo == null) return;
        final TLRPC.Document doc = mo.getDocument();
        final String key = String.valueOf(doc != null ? doc.id : mo.getId());
        if (key.equals(lyricsKey) && (lyrics != null || lyricsLoading)) return;
        lyricsKey = key;
        lyricsSyncOffsetMs = IosgramConfig.prefs().getLong("lrc_off_" + key, 0L);
        lyrics = null;
        lyricsLoading = true;
        lyricsIndex = -1;
        lyricsAdapter.notifyDataSetChanged();
        final AudioInfo info = MediaController.getInstance().getAudioInfo();
        final String fileLyrics = info != null ? info.getLyrics() : null;
        final String album = info != null ? info.getAlbum() : null;
        IosgramLyrics.load(key, mo.getMusicTitle(), mo.getMusicAuthor(), album, (int) Math.round(mo.getDuration()), fileLyrics, result -> {
            if (!key.equals(lyricsKey)) return;
            lyricsLoading = false;
            lyrics = result;
            lyricsAdapter.notifyDataSetChanged();
            lyricsList.scrollToPosition(0);
            AndroidUtilities.runOnUIThread(() -> updateLyricsPosition(true), 50);
        });
    }

    private boolean lyricsTouchHeld;

    private void updateLyricsPosition(boolean jump) {
        if (lyrics == null || !lyrics.synced) return;
        final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
        if (mo == null) return;
        final long ms = (long) (mo.audioProgress * mo.getDuration() * 1000) + 250 + lyricsSyncOffsetMs;
        final int idx = lyrics.indexAt(Math.max(0, ms));
        if (idx == lyricsIndex) return;
        final int old = lyricsIndex;
        lyricsIndex = idx;
        if (old >= 0) lyricsAdapter.notifyItemChanged(old, 1);
        if (idx >= 0) lyricsAdapter.notifyItemChanged(idx, 1);
        if (idx >= 0 && !lyricsTouchHeld && System.currentTimeMillis() - lastUserLyricsScroll > 4500) {
            scrollLyricsTo(idx, jump);
        }
    }

    private long lyricsSyncOffsetMs = 0;

    private void scrollLyricsTo(int index, boolean jump) {
        final LinearLayoutManager lm = (LinearLayoutManager) lyricsList.getLayoutManager();
        if (lm == null) return;
        final int offset = (int) (lyricsList.getHeight() * 0.22f);
        if (jump) {
            lm.scrollToPositionWithOffset(index, offset);
            return;
        }
        final LinearSmoothScroller scroller = new LinearSmoothScroller(getContext()) {
            @Override
            public int calculateDtToFit(int viewStart, int viewEnd, int boxStart, int boxEnd, int snapPreference) {
                return boxStart + offset - viewStart;
            }

            @Override
            protected int calculateTimeForScrolling(int dx) {
                return Math.min(600, Math.max(280, super.calculateTimeForScrolling(dx) * 3));
            }
        };
        scroller.setTargetPosition(index);
        lm.startSmoothScroll(scroller);
    }

    private class LyricsAdapter extends RecyclerListView.SelectionAdapter {
        private static final int TYPE_LINE = 0, TYPE_STATUS = 1;

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return holder.getItemViewType() == TYPE_LINE && lyrics != null; // #76 Q14: unsynced lines take long press (copy)
        }

        @Override
        public int getItemCount() {
            if (lyrics == null || lyrics.lines.isEmpty()) return 1;
            return lyrics.lines.size() + 1; // + source footer
        }

        @Override
        public int getItemViewType(int position) {
            if (lyrics == null || lyrics.lines.isEmpty() || position >= lyrics.lines.size()) return TYPE_STATUS;
            return TYPE_LINE;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final TextView tv = new TextView(parent.getContext());
            if (viewType == TYPE_LINE) {
                // Match iPhone Apple Music / iOS lyrics typography: SF Pro Display Bold, open tracking & airy line height
                tv.setTypeface(IosFonts.get(IosFonts.Design.DISPLAY, IosFonts.Weight.BOLD, false));
                tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 28);
                tv.setTextScaleX(1.0f);
                tv.setLetterSpacing(IosFonts.trackingEm(IosFonts.Design.DISPLAY, 28f));
                tv.setLineSpacing(dp(3), 1.18f);
                tv.setIncludeFontPadding(false);
                tv.setPadding(dp(26), dp(12), dp(26), dp(12));
            } else {
                tv.setTypeface(IosFonts.regular());
                tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                tv.setLetterSpacing(IosFonts.trackingEm(IosFonts.Design.TEXT, 13f));
                tv.setPadding(dp(30), dp(18), dp(30), dp(18));
            }
            tv.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(tv);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            final TextView tv = (TextView) holder.itemView;
            if (holder.getItemViewType() == TYPE_LINE) {
                final IosgramLyrics.Line l = lyrics.lines.get(position);
                tv.setText(l.text.isEmpty() ? " " : l.text);
                bindLineColor(tv, position);
                // #77 R16: selected lines get a soft rounded highlight
                if (lyricSelecting && lyricSel.contains(position)) {
                    final android.graphics.drawable.GradientDrawable hl = new android.graphics.drawable.GradientDrawable();
                    hl.setCornerRadius(dp(12));
                    hl.setColor(0x33FFFFFF);
                    tv.setBackground(new android.graphics.drawable.InsetDrawable(hl, dp(18), dp(2), dp(18), dp(2)));
                } else {
                    tv.setBackground(null);
                }
                return;
            }
            if (lyricsLoading) {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
                tv.setTypeface(IosFonts.semibold());
                tv.setTextColor(S);
                tv.setText(t("Поиск текста…", "Looking for lyrics…"));
            } else if (lyrics == null || lyrics.lines.isEmpty()) {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
                tv.setTypeface(IosFonts.semibold());
                tv.setTextColor(S);
                tv.setText(lyrics != null && lyrics.instrumental ? t("Инструментальная композиция", "Instrumental")
                    : t("Текст этой песни не найден", "Lyrics for this song are not available"));
            } else {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                tv.setTypeface(IosFonts.regular());
                tv.setTextColor(S);
                tv.setText(lyrics.source == IosgramLyrics.SOURCE_FILE ? t("Текст из тегов файла", "Lyrics from the file tags")
                    : t("Текст: LRCLIB (lrclib.net)", "Lyrics: LRCLIB (lrclib.net)"));
            }
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position, @NonNull java.util.List payloads) {
            if (!payloads.isEmpty() && holder.getItemViewType() == TYPE_LINE) {
                bindLineColor((TextView) holder.itemView, position);
                return;
            }
            onBindViewHolder(holder, position);
        }

        private void bindLineColor(TextView tv, int position) {
            final int color;
            if (lyrics == null || !lyrics.synced) {
                color = P;
            } else if (position == lyricsIndex) {
                color = A;
            } else {
                color = L;
            }
            if (tv.getCurrentTextColor() != color) {
                final int from = tv.getCurrentTextColor();
                final ValueAnimator a = ValueAnimator.ofArgb(from, color);
                a.setDuration(260);
                a.addUpdateListener(v -> tv.setTextColor((int) v.getAnimatedValue()));
                a.start();
            }
            final float scale = lyrics != null && lyrics.synced && position == lyricsIndex ? 1.0f : 0.97f;
            tv.setPivotX(dp(30));
            tv.setPivotY(tv.getHeight() / 2f);
            tv.animate().scaleX(scale).scaleY(scale).setDuration(260).start();
        }
    }

    // ---- #77 R16: multi-line lyrics selection ---------------------------------------------------------------------

    private boolean lyricSelecting;
    private final java.util.TreeSet<Integer> lyricSel = new java.util.TreeSet<>();
    private int lyricAnchor = -1;
    private android.widget.LinearLayout lyricSelBar;
    private TextView lyricSelCopy;

    private void startLyricSelection(int position) {
        if (lyrics == null || lyrics.lines.isEmpty()) return;
        lyricSelecting = true;
        lyricSel.clear();
        if (position >= 0 && position < lyrics.lines.size()) lyricSel.add(position);
        lyricAnchor = position;
        lastUserLyricsScroll = System.currentTimeMillis();
        ensureLyricSelBar();
        lyricSelBar.setVisibility(View.VISIBLE);
        lyricSelBar.setAlpha(0f);
        lyricSelBar.setTranslationY(dp(12));
        lyricSelBar.animate().alpha(1f).translationY(0).setDuration(200).start();
        updateLyricSelection();
    }

    private void stopLyricSelection() {
        if (!lyricSelecting) return;
        lyricSelecting = false;
        lyricSel.clear();
        lyricAnchor = -1;
        if (lyricSelBar != null) {
            lyricSelBar.animate().alpha(0f).translationY(dp(12)).setDuration(160).withEndAction(() -> {
                if (!lyricSelecting) lyricSelBar.setVisibility(View.GONE);
            }).start();
        }
        lyricsAdapter.notifyDataSetChanged();
    }

    private void toggleLyricLine(int position) {
        if (lyrics == null || position < 0 || position >= lyrics.lines.size()) return;
        if (!lyricSel.remove(position)) lyricSel.add(position);
        lyricAnchor = position;
        updateLyricSelection();
    }

    private void selectLyricRange(int position) {
        if (lyrics == null || position < 0 || position >= lyrics.lines.size()) return;
        final int a = lyricAnchor < 0 ? position : lyricAnchor;
        for (int i = Math.min(a, position); i <= Math.max(a, position); i++) lyricSel.add(i);
        lyricAnchor = position;
        updateLyricSelection();
    }

    private void updateLyricSelection() {
        lastUserLyricsScroll = System.currentTimeMillis();
        if (lyricSelCopy != null) {
            final int n = lyricSel.size();
            lyricSelCopy.setText(n == 0 ? t("Копировать", "Copy") : t("Копировать (" + n + ")", "Copy (" + n + ")"));
            lyricSelCopy.setAlpha(n == 0 ? 0.4f : 1f);
            lyricSelCopy.setEnabled(n > 0);
        }
        lyricsAdapter.notifyDataSetChanged();
    }

    private void copyLyricSelection() {
        if (lyrics == null || lyricSel.isEmpty()) return;
        final StringBuilder sb = new StringBuilder();
        for (int i : lyricSel) {
            if (i < 0 || i >= lyrics.lines.size()) continue;
            if (sb.length() > 0) sb.append('\n');
            final String tx = lyrics.lines.get(i).text;
            sb.append(tx == null ? "" : tx);
        }
        copyText(sb.toString());
        stopLyricSelection();
    }

    private void ensureLyricSelBar() {
        if (lyricSelBar != null) return;
        final Context context = root.getContext();
        lyricSelBar = new android.widget.LinearLayout(context);
        lyricSelBar.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        lyricSelBar.setGravity(Gravity.CENTER_VERTICAL);
        final android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(24));
        bg.setColor(0x52FFFFFF);
        lyricSelBar.setBackground(bg);
        lyricSelBar.setPadding(dp(6), 0, dp(6), 0);
        final TextView cancel = new TextView(context);
        cancel.setText(t("Готово", "Done"));
        cancel.setTextColor(0xFFFFFFFF);
        cancel.setTypeface(IosFonts.regular());
        cancel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(dp(16), 0, dp(16), 0);
        cancel.setOnClickListener(v -> stopLyricSelection());
        lyricSelBar.addView(cancel, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 44));
        final View sep = new View(context);
        sep.setBackgroundColor(0x40FFFFFF);
        lyricSelBar.addView(sep, LayoutHelper.createLinear(1, 22));
        lyricSelCopy = new TextView(context);
        lyricSelCopy.setTextColor(0xFFFFFFFF);
        lyricSelCopy.setTypeface(IosFonts.semibold());
        lyricSelCopy.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        lyricSelCopy.setGravity(Gravity.CENTER);
        lyricSelCopy.setPadding(dp(16), 0, dp(16), 0);
        lyricSelCopy.setOnClickListener(v -> copyLyricSelection());
        lyricSelBar.addView(lyricSelCopy, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 44));
        lyricSelBar.setVisibility(View.GONE);
        root.addView(lyricSelBar);
    }

    // ---- queue -----------------------------------------------------------------------------------------------------

    private void refreshQueue() {
        upNext = MediaController.getInstance().iosgramUpNext();
        queueAdapter.notifyDataSetChanged();
    }

    private class QueueAdapter extends RecyclerListView.SelectionAdapter {
        private static final int TYPE_HEADER = 0, TYPE_TRACK = 1;

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return holder.getItemViewType() == TYPE_TRACK;
        }

        @Override
        public int getItemCount() {
            return 1 + Math.max(1, upNext.size());
        }

        @Override
        public int getItemViewType(int position) {
            return position == 0 ? TYPE_HEADER : TYPE_TRACK;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final View v = viewType == TYPE_HEADER ? new QueueHeader(parent.getContext()) : new TrackCell(parent.getContext());
            v.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder.getItemViewType() == TYPE_HEADER) {
                ((QueueHeader) holder.itemView).update();
            } else {
                final int i = position - 1;
                ((TrackCell) holder.itemView).set(i < upNext.size() ? upNext.get(i) : null);
            }
        }
    }

    private class QueueHeader extends LinearLayout {
        private final TextView title, subtitle;
        private final TextView shuffle, repeat;

        QueueHeader(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setPadding(dp(28), dp(6), dp(28), dp(10));
            final LinearLayout top = new LinearLayout(context);
            top.setOrientation(HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            final LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(VERTICAL);
            title = text(context, 17, IosFonts.semibold(), P);
            title.setText(t("Далее", "Playing Next"));
            subtitle = text(context, 14, IosFonts.regular(), S);
            texts.addView(title);
            texts.addView(subtitle);
            top.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
            shuffle = pill(context, t("Перемешать", "Shuffle"));
            shuffle.setOnClickListener(v -> {
                MediaController.getInstance().setPlaybackOrderType(SharedConfig.shuffleMusic ? 0 : 2);
                refreshQueue();
            });
            repeat = pill(context, t("Повтор", "Repeat"));
            repeat.setOnClickListener(v -> {
                final int r = SharedConfig.repeatMode;
                SharedConfig.setRepeatMode(r == 0 ? 1 : r == 1 ? 2 : 0);
                update();
            });
            final LinearLayout pills = new LinearLayout(context);
            pills.setOrientation(HORIZONTAL);
            pills.addView(shuffle, LayoutHelper.createLinear(0, 36, 1f, 0, 0, 5, 0));
            pills.addView(repeat, LayoutHelper.createLinear(0, 36, 1f, 5, 0, 0, 0));
            addView(top, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            addView(pills, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36, 0, 12, 0, 0));
        }

        void update() {
            final MessageObject mo = current;
            String chat = null;
            if (mo != null) {
                final long did = mo.getDialogId();
                if (did != 0) chat = DialogObject.getShortName(mo.currentAccount, did);
            }
            CharSequence from = TextUtils.isEmpty(chat) ? t("Из текущего плейлиста", "From the current playlist") : t("Из чата «", "From “") + chat + t("»", "”");
            // lc_32 #417: hand-queued tracks («Воспроизвести далее» / «В конец очереди») are counted in front
            final int queued = MediaController.getInstance().iosgramPriorityCount();
            subtitle.setText(queued > 0 ? t("В очереди: ", "Queued: ") + queued + ", " + from : from);
            subtitle.setVisibility(View.VISIBLE);
            setPillIcon(shuffle, R.drawable.iosgram_mp_shuffle); // #73 N20: SF shuffle / repeat / repeat.1
            setPillActive(shuffle, SharedConfig.shuffleMusic);
            final int r = SharedConfig.repeatMode;
            repeat.setText(r == 2 ? t("Повтор: песня", "Repeat One") : t("Повтор", "Repeat"));
            setPillIcon(repeat, r == 2 ? R.drawable.iosgram_mp_repeat1 : R.drawable.iosgram_mp_repeat);
            setPillActive(repeat, r != 0);
        }
    }

    private TextView pill(Context context, String text) {
        final TextView tv = text(context, 15, IosFonts.semibold(), P);
        tv.setGravity(Gravity.CENTER);
        tv.setText(text);
        setPillActive(tv, false);
        return tv;
    }

    private void setPillActive(TextView tv, boolean active) {
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setColor(active ? A : F);
        tv.setBackground(bg);
        tv.setTextColor(active ? ON_ACCENT : P);
        final Drawable icon = tv.getCompoundDrawables()[0];
        if (icon != null) icon.setColorFilter(new android.graphics.PorterDuffColorFilter(active ? ON_ACCENT : P, android.graphics.PorterDuff.Mode.SRC_IN));
    }

    private void setPillIcon(TextView tv, int res) {
        final Drawable d = getContext().getResources().getDrawable(res).mutate();
        d.setBounds(0, 0, dp(17), dp(17));
        tv.setCompoundDrawables(d, null, null, null);
        tv.setCompoundDrawablePadding(dp(6));
        tv.setPadding(dp(12), 0, dp(12), 0);
    }

    private class TrackCell extends FrameLayout {
        private final BackupImageView image;
        private final ImageView placeholder;
        private final TextView title, artist;
        private MessageObject mo; // #80

        TrackCell(Context context) {
            super(context);
            setPadding(dp(28), dp(7), dp(20), dp(7));
            final FrameLayout cover = new FrameLayout(context);
            cover.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(6));
                }
            });
            cover.setClipToOutline(true);
            placeholder = new ImageView(context);
            placeholder.setScaleType(ImageView.ScaleType.CENTER);
            placeholder.setImageDrawable(new IosgramMusicUi.Glyph(IosgramMusicUi.NOTE, 26, S));
            placeholder.setBackgroundColor(F);
            cover.addView(placeholder, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            image = new BackupImageView(context);
            cover.addView(image, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            addView(cover, LayoutHelper.createFrame(48, 48, Gravity.LEFT | Gravity.CENTER_VERTICAL));
            final LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            title = text(context, 16, IosFonts.semibold(), P);
            artist = text(context, 14, IosFonts.regular(), S); // #80: was Medium = the title's weight
            texts.addView(title);
            texts.addView(artist);
            addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 62, 0, 40, 0));
            final ImageView drag = new ImageView(context);
            drag.setImageDrawable(new IosgramMusicUi.Glyph(IosgramMusicUi.DRAG, 22, T3));
            drag.setScaleType(ImageView.ScaleType.CENTER);
            addView(drag, LayoutHelper.createFrame(32, 48, Gravity.RIGHT | Gravity.CENTER_VERTICAL));
            setBackground(org.telegram.ui.ActionBar.Theme.createSelectorDrawable(F, org.telegram.ui.ActionBar.Theme.RIPPLE_MASK_ALL));
        }

        void set(MessageObject mo) {
            this.mo = mo;
            if (mo == null) {
                title.setText(t("Больше ничего нет", "Nothing else in the queue"));
                artist.setText(t("Включите «Повтор», чтобы плейлист играл по кругу", "Turn on Repeat to loop the playlist"));
                image.setImageDrawable(null);
                return;
            }
            title.setText(mo.getMusicTitle());
            artist.setText(mo.getMusicAuthor());
            final TLRPC.Document doc = mo.getDocument();
            // #78 S12: the queue covers were blurry — the closest-to-90 thumb is often the stripped (blurred) preview;
            // a real-pixel thumb (≥ 2× of 48 pt) or the sharp stock artwork instead
            TLRPC.PhotoSize thumb = doc != null ? FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 320) : null;
            if (!(thumb instanceof TLRPC.TL_photoSize || thumb instanceof TLRPC.TL_photoSizeProgressive)) thumb = null;
            final String own = doc != null ? IosgramMusicEdits.cover(doc.id) : null;
            final String hq = own == null ? IosgramCoverCache.get(mo, () -> {
                if (this.mo == mo) set(mo);
            }) : null;
            if (own != null) {
                image.setImage(ImageLocation.getForPath(own), "48_48", (Drawable) null, mo); // #72 M3
            } else if (hq != null) {
                image.setImage(ImageLocation.getForPath(hq), "48_48", (Drawable) null, mo); // #80
            } else if (thumb != null) {
                image.setImage(ImageLocation.getForDocument(thumb, doc), "48_48", (Drawable) null, mo);
            } else {
                final String ap = mo.messageOwner != null ? mo.messageOwner.attachPath : null;
                final boolean isNat = org.telegram.ui.iosgram.music.IosgramMusicTrack.isMusicUri(ap);
                final org.telegram.ui.iosgram.music.IosgramMusicTrack ntr = isNat
                    ? org.telegram.ui.iosgram.music.IosgramMusicProviders.findTrackByUri(ap) : null;
                if (ntr != null && !TextUtils.isEmpty(ntr.coverUrl)) {
                    image.setImage(ImageLocation.getForPath(ntr.coverUrl), "48_48", (Drawable) null, mo);
                } else if (!isNat) {
                    final String url = MessageObject.iosgramStrictArtworkUrl(doc, true);
                    if (url != null) {
                        image.setImage(ImageLocation.getForPath(url), "48_48", (Drawable) null, mo);
                    } else {
                        image.setImageDrawable(null);
                    }
                } else {
                    image.setImageDrawable(null);
                }
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(62), MeasureSpec.EXACTLY));
        }
    }

    // ---- helpers ---------------------------------------------------------------------------------------------------

    private static TextView text(Context context, float size, android.graphics.Typeface tf, int color) {
        final TextView tv = new TextView(context);
        tv.setTypeface(tf);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        tv.setTextColor(color);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        return tv;
    }

    private static ImageView circleButton(Context context, Drawable glyph) {
        final ImageView iv = new ImageView(context);
        iv.setImageDrawable(glyph);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setBackground(org.telegram.ui.ActionBar.Theme.createSelectorDrawable(F, org.telegram.ui.ActionBar.Theme.RIPPLE_MASK_CIRCLE_20DP));
        return iv;
    }

    private static ImageView toggleButton(Context context, Drawable glyph) {
        final ImageView iv = new ImageView(context);
        iv.setImageDrawable(glyph);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        return iv;
    }

    private static ImageView controlButton(Context context, Drawable d, int glyphDp) {
        final ImageView iv = new ImageView(context) {
            @Override
            public boolean onTouchEvent(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    animate().scaleX(0.86f).scaleY(0.86f).alpha(0.7f).setDuration(90).start();
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(220).start();
                }
                return super.onTouchEvent(e);
            }
        };
        iv.setImageDrawable(d);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        final int pad = Math.max(0, (dp(CONTROLS_H) - dp(glyphDp)) / 2);
        iv.setPadding(0, pad, 0, pad);
        return iv;
    }

    /** #73 N20: a vector glyph of a given size whose colour can change (lyrics / queue toggles). */
    private static class VGlyph extends Drawable {
        private Drawable d;
        private final int size;
        private int res;

        VGlyph(Context context, int res, int sizeDp, int color) {
            this.res = res;
            d = context.getResources().getDrawable(res).mutate();
            size = dp(sizeDp);
            setColor(color);
        }

        void setRes(Context context, int newRes) {
            if (newRes == res) return;
            res = newRes;
            d = context.getResources().getDrawable(newRes).mutate();
            invalidateSelf();
        }

        void setColor(int color) {
            d.setColorFilter(new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN));
            invalidateSelf();
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            d.setBounds(getBounds());
            d.draw(canvas);
        }

        @Override
        public int getIntrinsicWidth() {
            return size;
        }

        @Override
        public int getIntrinsicHeight() {
            return size;
        }

        @Override
        public void setAlpha(int alpha) {
            d.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    private static Drawable tinted(Context context, int res) {
        final Drawable d = context.getResources().getDrawable(res).mutate();
        d.setColorFilter(new android.graphics.PorterDuffColorFilter(P, android.graphics.PorterDuff.Mode.SRC_IN));
        return d;
    }

    /** gobackward.15 / goforward.15: the iOS gallery skip arrow with «15» in the middle. */
    private static class SkipGlyph extends Drawable {
        private final Drawable arrow;
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        SkipGlyph(boolean forward) {
            arrow = ApplicationLoaderHolder.drawable(forward ? R.drawable.ios_media_gallery_forwardbutton : R.drawable.ios_media_gallery_backwardbutton);
            textPaint.setColor(P);
            textPaint.setTypeface(IosFonts.semibold());
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            final android.graphics.Rect b = getBounds();
            final int side = Math.min(b.width(), b.height());
            final int l = b.centerX() - side / 2, tp = b.centerY() - side / 2;
            arrow.setBounds(l, tp, l + side, tp + side);
            arrow.draw(canvas);
            textPaint.setTextSize(side * 0.30f);
            canvas.drawText("15", b.centerX(), b.centerY() + side * 0.115f, textPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            arrow.setAlpha(alpha);
            textPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }

        @Override
        public int getIntrinsicWidth() {
            return dp(30);
        }

        @Override
        public int getIntrinsicHeight() {
            return dp(30);
        }
    }

    private static final class ApplicationLoaderHolder {
        static Drawable drawable(int res) {
            final Drawable d = org.telegram.messenger.ApplicationLoader.applicationContext.getResources().getDrawable(res).mutate();
            d.setColorFilter(new android.graphics.PorterDuffColorFilter(P, android.graphics.PorterDuff.Mode.SRC_IN));
            return d;
        }
    }

    // ---- root layout -----------------------------------------------------------------------------------------------

    /**
     * Manual layout (like the Music app): from the bottom — lyrics/queue buttons, volume, controls, timeline, title;
     * the artwork fills the rest. In lyrics/queue mode the artwork flies into a 64 dp header and the list takes the
     * middle. The sheet starts 6 dp below the status bar and has 38 dp corners.
     */
    private class Root extends FrameLayout {
        private final RectF big = new RectF(), small = new RectF();
        private float titleTop, compactListTop, listBottom;
        private final android.graphics.Path clip = new android.graphics.Path();
        private final RectF clipRect = new RectF();
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Root(Context context) {
            super(context);
            setClipChildren(false);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int w = MeasureSpec.getSize(widthMeasureSpec);
            final int h = Math.max(dp(480), MeasureSpec.getSize(heightMeasureSpec) - AndroidUtilities.statusBarHeight - dp(6));
            setMeasuredDimension(w, h);
            final int padH = dp(28);
            final int inner = w - padH * 2;
            measureExactly(grabber, dp(36), dp(5));
            measureExactly(titleBlock, inner - dp(ACTION_BTN) * 2 - dp(16), LayoutHelper.WRAP_CONTENT);
            measureExactly(compactBlock, w - padH - dp(64) - dp(14) - padH - dp(ACTION_BTN) * 2 - dp(8), dp(64));
            measureExactly(likeButton, dp(ACTION_BTN), dp(ACTION_BTN));
            measureExactly(moreButton, dp(ACTION_BTN), dp(ACTION_BTN));
            measureExactly(timeline, inner, dp(26));
            measureExactly(elapsedView, inner / 2, dp(18));
            measureExactly(remainingView, inner / 2, dp(18));
            measureExactly(controls, inner + dp(8), dp(CONTROLS_H));
            measureExactly(volumeRow, inner, dp(36));
            measureExactly(bottomRow, inner + dp(16), dp(BOTTOM_BTN));
        }

        private void measureExactly(View v, int w, int h) {
            v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                h == LayoutHelper.WRAP_CONTENT ? MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED) : MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            final int w = r - l, h = b - t;
            final int padH = dp(28);
            final int navInset = AndroidUtilities.navigationBarHeight;
            grabber.layout((w - dp(36)) / 2, dp(8), (w + dp(36)) / 2, dp(13));

            int y = h - navInset - dp(14);
            place(bottomRow, padH - dp(8), y - dp(BOTTOM_BTN));
            y -= dp(BOTTOM_BTN) + dp(6);
            place(volumeRow, padH, y - dp(36));
            y -= dp(36) + dp(10);
            place(controls, padH - dp(4), y - dp(CONTROLS_H));
            y -= dp(CONTROLS_H) + dp(4);
            final int timesTop = y - dp(18);
            place(elapsedView, padH, timesTop);
            place(remainingView, w / 2, timesTop);
            place(timeline, padH, timesTop - dp(26));
            y = timesTop - dp(26) - dp(14);
            final int titleH = titleBlock.getMeasuredHeight();
            titleTop = y - titleH;
            place(titleBlock, (w - titleBlock.getMeasuredWidth()) / 2, (int) titleTop);
            listBottom = timesTop - dp(26) - dp(8);

            // artwork: big (main) and small (compact header)
            final int top = dp(34);
            final int avail = (int) titleTop - dp(26) - top;
            final int side = Math.max(dp(120), Math.min(w - padH * 2, avail));
            final float bx = (w - side) / 2f, by = top + Math.max(0, (avail - side) / 2f);
            big.set(bx, by, bx + side, by + side);
            small.set(padH, top + dp(4), padH + dp(64), top + dp(4) + dp(64));
            coverWrap.measure(MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY));
            coverWrap.layout((int) big.left, (int) big.top, (int) big.right, (int) big.bottom);
            coverWrap.setPivotX(side / 2f);
            coverWrap.setPivotY(side / 2f);
            place(compactBlock, (int) small.right + dp(14), (int) small.top);
            compactListTop = small.bottom + dp(14);

            final int listW = w;
            final int listH = (int) (listBottom - compactListTop);
            for (RecyclerListView list : new RecyclerListView[]{lyricsList, queueList}) {
                list.measure(MeasureSpec.makeMeasureSpec(listW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(Math.max(dp(80), listH), MeasureSpec.EXACTLY));
                list.layout(0, (int) compactListTop, listW, (int) compactListTop + list.getMeasuredHeight());
            }
            lyricsList.setPadding(0, dp(8), 0, (int) (listH * 0.55f));
            if (lyricSelBar != null) {
                lyricSelBar.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(dp(44), MeasureSpec.EXACTLY));
                final int bw = lyricSelBar.getMeasuredWidth();
                final int by2 = (int) listBottom - dp(44) - dp(4);
                lyricSelBar.layout((w - bw) / 2, by2, (w + bw) / 2, by2 + dp(44));
            }
            applyCompact();
        }

        private void place(View v, int x, int y) {
            v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
        }

        void applyCompact() {
            final float c = compact;
            if (big.width() <= 0) return;
            // artwork
            final float pauseScale = c > 0 ? 1f : coverScaleTarget;
            final float scaleBig = c <= 0 && coverSpringX != null && coverSpringX.isRunning() ? coverWrap.getScaleX() : pauseScale;
            final float targetScale = small.width() / big.width();
            final float scale = scaleBig + (targetScale - scaleBig) * c;
            final float cx = big.centerX() + (small.centerX() - big.centerX()) * c;
            final float cy = big.centerY() + (small.centerY() - big.centerY()) * c;
            coverWrap.setScaleX(scale);
            coverWrap.setScaleY(scale);
            if (coverCompactT != c || coverCompactScale != targetScale) {
                coverCompactT = c;
                coverCompactScale = targetScale;
                coverWrap.invalidateOutline();
            }
            coverWrap.setTranslationX(cx - big.centerX());
            coverWrap.setTranslationY(cy - big.centerY());
            // titles
            titleBlock.setAlpha(Math.max(0, 1 - c * 2));
            titleBlock.setTranslationY(-dp(16) * c);
            titleBlock.setVisibility(c >= 0.99f ? View.INVISIBLE : View.VISIBLE);
            compactBlock.setAlpha(Math.max(0, c * 2 - 1));
            compactBlock.setVisibility(c <= 0.01f ? View.INVISIBLE : View.VISIBLE);
            // ♥ ⋯ ride from the title row into the header
            final int w = getWidth(), padH = dp(28);
            // #69: main — ♥ left / ⋯ right of the centred title; header — ♥ ⋯ together on the right
            final int bs = dp(ACTION_BTN);
            final float mainY = titleTop + (titleBlock.getMeasuredHeight() - bs) / 2f, headY = small.centerY() - bs / 2f;
            final float likeMainX = padH - dp(6), likeHeadX = w - padH - bs * 2 - dp(4);
            final float moreMainX = w - padH - bs + dp(6), moreHeadX = w - padH - bs + dp(6);
            likeButton.layout((int) likeMainX, (int) mainY, (int) likeMainX + bs, (int) mainY + bs);
            likeButton.setTranslationX((likeHeadX - likeMainX) * c);
            likeButton.setTranslationY((headY - mainY) * c);
            moreButton.layout((int) moreMainX, (int) mainY, (int) moreMainX + bs, (int) mainY + bs);
            moreButton.setTranslationX((moreHeadX - moreMainX) * c);
            moreButton.setTranslationY((headY - mainY) * c);
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            clipRect.set(0, 0, getWidth(), getHeight() + dp(38));
            clip.reset();
            clip.addRoundRect(clipRect, dp(38), dp(38), android.graphics.Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            if (backdrop != null) {
                backdrop.draw(canvas, this, backdropAlpha);
            }
            canvas.drawColor(glassFill());
            super.dispatchDraw(canvas);
            canvas.restore();
            if (glass || backdrop != null) {
                // the glass rim (as the native glass player: 0.8 pt, α by the fill)
                rimPaint.setStyle(Paint.Style.STROKE);
                rimPaint.setStrokeWidth(Math.max(1, dp(0.8f)));
                rimPaint.setColor(org.telegram.ui.ios.IosGlass.legacyRim(glassFill(), AndroidUtilities.computePerceivedBrightness(P) > 0.5f));
                canvas.drawPath(clip, rimPaint);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            return true;
        }
    }
}
