package org.telegram.ui.iosgram;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Scroller;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosShapes;

import java.util.ArrayList;
import java.util.List;

/**
 * Profile V2 (Telegram iOS 13.3: {@code PeerInfo/ProfileScreen}, the experimental profile).
 *
 * <p>The page is one scrolling surface drawn from the iOS model in {@link ProfileV2Geometry}:
 * <ol>
 *   <li><b>Backdrop</b> ({@code ProfileBackdropView}): the coloured look's gradient — the top stop the centre colour
 *       darkened 8.5 %, the middle 75 % of the way to the edge at 306 pt, the edge colour from 437 pt — or the
 *       theme's page colour for the standard look.</li>
 *   <li><b>Gift orbits</b> ({@code ProfileGiftOrbitsView}): the pinned collectibles on two rings around the avatar,
 *       behind and in front of it, scattering as the photo opens and sucked in with the scroll.</li>
 *   <li><b>Photo</b> ({@code ProfilePhotoView}): the 120 pt avatar at rest, growing into the band-wide square as the
 *       page is pulled, with the 120 pt reflection tail and the fade under it.</li>
 *   <li><b>Header</b> ({@code ProfileHeaderView}): the 28 pt name (two lines at most) with its marks, the 17 pt status
 *       with the level badge and the "when?" pill, the music island and the Balance pill's row, the 54 pt glass
 *       circles with their labels, and the info and actions cards.</li>
 *   <li><b>Collapse</b> ({@code ProfileCollapse}): from the first point of scroll the avatar melts into the navigation
 *       bar's cutout island (135 pt, radius {@code (1−p)^0.85}), the name locks as the 17 pt title over the last
 *       36 pt, the content stops at the collapsed header's bottom.</li>
 *   <li><b>Tabs</b>: the existing SharedMediaLayout is layered over the page by the activity and pinned under the
 *       collapsed header, so the profile's media, files, links, music and gifts keep this fork's data path.</li>
 * </ol>
 *
 * <p>The page owns no requests: the activity binds the peer, the photo, the music and the gifts, and every action is
 * routed back through {@link Delegate} to the activity's existing handlers.
 */
public class IosgramProfileV2Page extends FrameLayout {

    /** What the page tells its activity to do; every callback maps to a handler the activity already has. */
    public interface Delegate {
        void onBackPressed();

        void onActionTap(int index);

        void onActionLongPress(int index, View anchor);

        /** A tap on the open photo: the gallery, as today's expanded avatar. */
        void onPhotoGallery();

        void onStoriesTap();

        void onMusicTap(boolean playing);

        void onMusicSeek(float fraction, boolean committed);

        void onMusicPlaylist();

        void onStatusTap();

        /** A long press on the name or the status: copy the name / phone / username. */
        void onHeaderLongPress(View anchor, CharSequence text);

        void onLevelBadgeTap();

        void onAvatarLongPress(View anchor);

        void onGiftTap(@NonNull IosgramProfileV2Surface.OrbitDrop drop);

        /** A scroll: the activity keeps the navigation bar's backdrop in step. */
        void onScrollChanged(float offset);

        /** The photo opened or closed (0…1 at rest). */
        void onExpandChanged(float expand);
    }

    /** One header action: the circle's icon and its label. */
    public static final class Action {
        public final int id;
        public int iconRes;
        public String title = "";
        public String accessibilityLabel = "";
        public boolean enabled = true;

        public Action(int id, int iconRes, String title) {
            this.id = id;
            this.iconRes = iconRes;
            this.title = title;
        }
    }

    /** One info-card row: a one-line label+value row, a two-line label over value row, or an action row. */
    public static final class CardRow {
        public final String id;
        public String label;
        public CharSequence value;
        public int iconRes;
        public boolean info;
        public boolean destructive;
        public Runnable onClick;
        public Runnable onLongClick;

        public CardRow(String id) {
            this.id = id;
        }
    }

    private static final float STORY_RING_WIDTH_PT = 3f;

    private final int currentAccount;
    private final boolean myProfile;

    private final ImageReceiver avatarReceiver = new ImageReceiver(this);
    private final ImageReceiver photoReceiver = new ImageReceiver(this);
    private final IosgramProfileV2Surface.GiftOrbitView giftOrbitView;
    private final IosgramProfileV2Surface.MusicIsland musicIsland;
    private final List<IosgramProfileV2Surface.GlassCircleButton> actionButtons = new ArrayList<>();
    private final LinearLayout balancePill;
    private final TextView balancePillText;

    private final ArrayList<Action> actions = new ArrayList<>();
    private final ArrayList<CardRow> infoRows = new ArrayList<>();
    private final ArrayList<CardRow> actionRows = new ArrayList<>();

    private CharSequence nameText = "";
    private CharSequence statusText = "";
    private String titleName = "";
    private int nameWidthPt;
    private int titleNameWidthPt;
    private int statusWidthPt;
    private int titleStatusWidthPt;
    private int whenPillWidthPt;
    private int levelBadgeRes;
    private boolean showLevelBadge;

    private final TextPaint namePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint statusPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titleNamePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titleStatusPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint cardLabelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint cardValuePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    private final Paint backdropPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint photoFadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path cardPath = new Path();
    private final RectF cardRect = new RectF();
    private final Paint separatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pocketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shieldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF avatarRect = new RectF();
    private final RectF photoRect = new RectF();
    private final RectF tailRect = new RectF();
    private final RectF islandPx = new RectF();
    private final Path roundPath = new Path();
    private final Path tailClip = new Path();
    private final Matrix imageMatrix = new Matrix();

    private IosgramProfileV2Surface.StoryRingDrawable storyRing;
    private Drawable emojiStatusDrawable;
    private Drawable verificationDrawable;
    private Drawable premiumDrawable;
    private Drawable levelBadgeDrawable;

    private ProfileV2Geometry.HeaderLayout headerLayout;
    private ProfileV2Geometry.Collapse collapseModel;
    private ProfileV2Geometry.PhotoPose photoPose;
    private ProfileV2Geometry.BackdropColors backdropColors;

    private final Scroller scroller;
    private final VelocityTracker velocityTracker;
    private final int touchSlop;
    private final int minFlingVelocity;
    private final int maxFlingVelocity;

    private float scrollOffsetY;
    private boolean dragging;
    private boolean flinging;
    private boolean draggingPull;
    private float downX, downY;
    private float pullDownY;
    private float lastTouchY;
    private boolean movedPastSlop;
    private boolean tapCandidateOnAvatar;
    private boolean tapCandidateOnPhoto;
    private boolean tapCandidateOnWhen;
    private boolean tapCandidateOnLevel;
    private boolean tapCandidateOnHeaderText;

    /** 0 = the avatar, 1 = the full-width photo; a spring may carry it a little past both. */
    private float expandProgress;
    private ValueAnimator expandAnimator;
    private ValueAnimator scrollAnimator;
    private boolean expandRising;

    private float overPhotoAmount;
    private float colorPresence;

    private int rowCenterY;
    private int measuredWidth;
    private int headerContentBottomPx;
    private int pinnedHeaderBottomPx;
    private int tabsTopPx;
    private int contentHeight;

    private int standardPageColor;
    private int standardCardColor;
    private int standardTextColor;
    private int standardSecondaryColor;
    private int standardSeparatorColor;

    private Delegate delegate;
    private boolean pageDestroyed;
    private float lastReportedScroll = Float.NaN;

    private StaticLayout nameLayoutCache;
    private int nameLayoutCacheWidth = -1;
    private int nameLayoutCacheLines = 1;

    public IosgramProfileV2Page(Context context, int account, boolean myProfile) {
        super(context);
        this.currentAccount = account;
        this.myProfile = myProfile;

        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);

        scroller = new Scroller(context);
        velocityTracker = VelocityTracker.obtain();
        final ViewConfiguration configuration = ViewConfiguration.get(context);
        touchSlop = configuration.getScaledTouchSlop();
        minFlingVelocity = configuration.getScaledMinimumFlingVelocity();
        maxFlingVelocity = configuration.getScaledMaximumFlingVelocity();

        avatarReceiver.setInvalidateAll(true);
        photoReceiver.setInvalidateAll(true);

        IosFonts.apply(namePaint, ProfileV2Geometry.CollapseMetrics.NAME_FONT_SIZE, IosFonts.Weight.SEMIBOLD);
        IosFonts.apply(statusPaint, ProfileV2Geometry.CollapseMetrics.STATUS_FONT_SIZE, IosFonts.Weight.REGULAR);
        IosFonts.apply(titleNamePaint, ProfileV2Geometry.CollapseMetrics.TITLE_NAME_FONT_SIZE, IosFonts.Weight.SEMIBOLD);
        IosFonts.apply(titleStatusPaint, ProfileV2Geometry.CollapseMetrics.TITLE_STATUS_FONT_SIZE, IosFonts.Weight.REGULAR);
        IosFonts.apply(cardLabelPaint, 13f, IosFonts.Weight.REGULAR);
        IosFonts.apply(cardValuePaint, 17f, IosFonts.Weight.REGULAR);
        separatorPaint.setStrokeWidth(Math.max(1f, AndroidUtilities.dpf2(ProfileV2Geometry.InfoCardMetrics.SEPARATOR_HEIGHT)));
        blackPaint.setColor(0xFF000000);

        musicIsland = new IosgramProfileV2Surface.MusicIsland(context);
        musicIsland.setVisibility(GONE);
        musicIsland.setListener(new IosgramProfileV2Surface.MusicIsland.Listener() {
            @Override
            public void onTap(boolean playing) {
                if (delegate != null) {
                    delegate.onMusicTap(playing);
                }
            }

            @Override
            public void onSeek(float fraction, boolean committed) {
                if (delegate != null) {
                    delegate.onMusicSeek(fraction, committed);
                }
            }

            @Override
            public void onShowPlaylist() {
                if (delegate != null) {
                    delegate.onMusicPlaylist();
                }
            }
        });
        addView(musicIsland, frameParams());

        balancePill = new LinearLayout(context);
        balancePill.setOrientation(LinearLayout.HORIZONTAL);
        balancePill.setGravity(Gravity.CENTER_VERTICAL);
        balancePill.setBackground(new PillBackground());
        balancePill.setVisibility(GONE);
        final ImageView star = new ImageView(context);
        try {
            final Drawable stars = ContextCompat.getDrawable(context, R.drawable.ios_item_list_icons_stars);
            if (stars != null) {
                stars.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
                star.setImageDrawable(stars);
            }
        } catch (Throwable ignore) {
        }
        balancePill.addView(star, new LinearLayout.LayoutParams(AndroidUtilities.dp(13), AndroidUtilities.dp(13)));
        balancePillText = new TextView(context);
        balancePillText.setTextColor(0xFFFFFFFF);
        IosFonts.apply(balancePillText, 12f, IosFonts.Weight.SEMIBOLD);
        final LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        textLp.leftMargin = AndroidUtilities.dp(4);
        balancePill.addView(balancePillText, textLp);
        addView(balancePill, frameParams());

        for (int i = 0; i < 5; i++) {
            final int index = i;
            final IosgramProfileV2Surface.GlassCircleButton button = new IosgramProfileV2Surface.GlassCircleButton(context);
            button.setVisibility(GONE);
            button.setOnClickListener(v -> {
                if (delegate != null) {
                    delegate.onActionTap(index);
                }
            });
            button.setOnLongClickListener(v -> {
                if (delegate != null) {
                    delegate.onActionLongPress(index, v);
                }
                return true;
            });
            actionButtons.add(button);
            addView(button, frameParams());
        }

        giftOrbitView = new IosgramProfileV2Surface.GiftOrbitView(context);
        giftOrbitView.setCallback(drop -> {
            if (delegate != null) {
                delegate.onGiftTap(drop);
            }
        });
        addView(giftOrbitView, frameParams());

        updateThemeColors();
    }

    private static LayoutParams frameParams() {
        final LayoutParams lp = new LayoutParams(0, 0);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        return lp;
    }

    // -----------------------------------------------------------------------------------------------------------
    // Binding
    // -----------------------------------------------------------------------------------------------------------

    public void setDelegate(@Nullable Delegate d) {
        delegate = d;
    }

    public IosgramProfileV2Surface.GiftOrbitView getGiftOrbitView() {
        return giftOrbitView;
    }

    public IosgramProfileV2Surface.MusicIsland getMusicIsland() {
        return musicIsland;
    }

    public ImageReceiver getAvatarReceiver() {
        return avatarReceiver;
    }

    public ImageReceiver getPhotoReceiver() {
        return photoReceiver;
    }

    public float getScrollOffsetY() {
        return scrollOffsetY;
    }

    public float getExpandProgress() {
        return expandProgress;
    }

    public boolean hasColoredBackdrop() {
        return backdropColors != null;
    }

    public void setName(CharSequence name) {
        nameText = name == null ? "" : name;
        titleName = nameText.toString();
        nameWidthPt = Math.round(namePaint.measureText(titleName) / AndroidUtilities.density);
        titleNameWidthPt = Math.round(titleNamePaint.measureText(titleName) / AndroidUtilities.density);
        nameLayoutCache = null;
        nameLayoutCacheWidth = -1;
        requestLayout();
        invalidate();
    }

    public void setStatus(CharSequence status) {
        statusText = status == null ? "" : status;
        statusWidthPt = Math.round(statusPaint.measureText(statusText, 0, statusText.length()) / AndroidUtilities.density);
        titleStatusWidthPt = Math.round(titleStatusPaint.measureText(statusText, 0, statusText.length()) / AndroidUtilities.density);
        requestLayout();
        invalidate();
    }

    /** The "when?" capsule after the status (a hidden last seen); false removes it. */
    public void setWhenPill(boolean visible) {
        final int next = visible ? 44 : 0;
        if (whenPillWidthPt != next) {
            whenPillWidthPt = next;
            requestLayout();
        }
        invalidate();
    }

    public void setLevelBadge(int res) {
        levelBadgeRes = res;
        showLevelBadge = res != 0;
        if (res != 0) {
            try {
                levelBadgeDrawable = ContextCompat.getDrawable(getContext(), res);
            } catch (Throwable ignore) {
                levelBadgeDrawable = null;
            }
        } else {
            levelBadgeDrawable = null;
        }
        requestLayout();
        invalidate();
    }

    public void setMarks(@Nullable Drawable emojiStatus, @Nullable Drawable verified, @Nullable Drawable premium) {
        emojiStatusDrawable = emojiStatus;
        verificationDrawable = verified;
        premiumDrawable = premium;
        invalidate();
    }

    public void setHasStories(boolean has) {
        if (has && storyRing == null) {
            storyRing = new IosgramProfileV2Surface.StoryRingDrawable(STORY_RING_WIDTH_PT);
        } else if (!has) {
            storyRing = null;
        }
        invalidate();
    }

    public void setAvatarImage(ImageLocation location, String filter, ImageLocation thumb, String thumbFilter, Drawable placeholder, Object parentObject) {
        avatarReceiver.setImage(location, filter, thumb, thumbFilter, placeholder, parentObject, 0);
        invalidate();
    }

    public void setAvatarPlaceholder(Drawable placeholder) {
        avatarReceiver.setImage(null, null, null, null, placeholder, null, 0);
        invalidate();
    }

    public void setPhotoImage(ImageLocation location, String filter, ImageLocation thumb, String thumbFilter, Drawable placeholder, Object parentObject) {
        photoReceiver.setImage(location, filter, thumb, thumbFilter, placeholder, parentObject, 0);
        invalidate();
    }

    public void clearPhotoImage() {
        photoReceiver.clearImage();
        invalidate();
    }

    public void setActions(@NonNull List<Action> next) {
        actions.clear();
        actions.addAll(next);
        for (int i = 0; i < actionButtons.size(); i++) {
            final IosgramProfileV2Surface.GlassCircleButton button = actionButtons.get(i);
            if (i < actions.size()) {
                final Action action = actions.get(i);
                button.setVisibility(VISIBLE);
                button.setButton(action.iconRes, action.title, TextUtils.isEmpty(action.accessibilityLabel) ? action.title : action.accessibilityLabel);
                button.setEnabledState(action.enabled);
            } else {
                button.setVisibility(GONE);
            }
        }
        requestLayout();
        invalidate();
    }

    public int getActionCount() {
        return actions.size();
    }

    public void setCardRows(@NonNull List<CardRow> info, @NonNull List<CardRow> actionsRows) {
        infoRows.clear();
        infoRows.addAll(info);
        actionRows.clear();
        actionRows.addAll(actionsRows);
        requestLayout();
        invalidate();
    }

    public List<CardRow> getInfoRows() {
        return infoRows;
    }

    public List<CardRow> getActionRows() {
        return actionRows;
    }

    public void setBalancePill(@Nullable CharSequence label) {
        if (label == null || label.length() == 0) {
            balancePill.setVisibility(GONE);
        } else {
            balancePillText.setText(label);
            balancePill.setVisibility(VISIBLE);
        }
        requestLayout();
        invalidate();
    }

    public void setMusicIslandVisible(boolean visible) {
        if (musicIsland.getVisibility() != (visible ? VISIBLE : GONE)) {
            musicIsland.setVisibility(visible ? VISIBLE : GONE);
            requestLayout();
        }
        invalidate();
    }

    /** The coloured look: the backdrop's colours, or null for the standard one. */
    public void setBackdrop(@Nullable ProfileV2Geometry.BackdropColors colors) {
        backdropColors = colors;
        colorPresence = colors == null ? 0f : 1f;
        updateInkColors();
        invalidate();
    }

    /** The page's scroll area is the screen: the activity layers the tabs over it (SharedMediaLayout). */
    public void setTabsTop(int topPx) {
        tabsTopPx = topPx;
    }

    public int getTabsTopPx() {
        return tabsTopPx;
    }

    public void scrollToTop() {
        animateScrollTo(0f, 320);
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        avatarReceiver.onAttachedToWindow();
        photoReceiver.onAttachedToWindow();
        if (giftOrbitView != null) {
            giftOrbitView.attachImages();
        }
    }

    @Override
    public void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        avatarReceiver.onDetachedFromWindow();
        photoReceiver.onDetachedFromWindow();
        if (giftOrbitView != null) {
            giftOrbitView.releaseImages();
        }
    }

    /** The screen closed: drop the animated frames and the clock (the fork's pages release everything here). */
    public void destroy() {
        pageDestroyed = true;
        if (expandAnimator != null) {
            expandAnimator.cancel();
            expandAnimator = null;
        }
        if (scrollAnimator != null) {
            scrollAnimator.cancel();
            scrollAnimator = null;
        }
        avatarReceiver.onDetachedFromWindow();
        photoReceiver.onDetachedFromWindow();
        if (giftOrbitView != null) {
            giftOrbitView.releaseImages();
        }
        velocityTracker.recycle();
    }

    /** A theme change while the page is open. */
    public void updateTheme() {
        updateThemeColors();
        requestLayout();
        invalidate();
    }

    // -----------------------------------------------------------------------------------------------------------
    // Colours
    // -----------------------------------------------------------------------------------------------------------

    private void updateThemeColors() {
        final boolean dark = Theme.isCurrentThemeDark();
        standardPageColor = dark ? 0xFF000000 : 0xFFEFEFF4;
        standardCardColor = dark ? 0xFF1C1C1E : 0xFFFFFFFF;
        standardTextColor = dark ? 0xFFFFFFFF : 0xFF000000;
        standardSecondaryColor = dark ? 0x8CFFFFFF : 0x99000000;
        standardSeparatorColor = dark ? 0x1FFFFFFF : 0x1A000000;
        cardLabelPaint.setColor(standardSecondaryColor);
        cardValuePaint.setColor(standardTextColor);
        updateInkColors();
    }

    /** The ink of everything over the header: white over the colour or the photo, the theme's otherwise. */
    private void updateInkColors() {
        final boolean overColor = backdropColors != null || overPhotoAmount > 0.5f;
        final int ink = overColor ? 0xFFFFFFFF : standardTextColor;
        final int secondary = overColor ? 0x99FFFFFF : standardSecondaryColor;
        namePaint.setColor(ink);
        titleNamePaint.setColor(ink);
        statusPaint.setColor(secondary);
        titleStatusPaint.setColor(secondary);
        final int glassTint = headerColorUnder();
        for (IosgramProfileV2Surface.GlassCircleButton button : actionButtons) {
            button.setInk(ink);
            button.setGlassTint(glassTint, overColor);
        }
        balancePillText.setTextColor(ink);
        musicIsland.setStyle(glassTint, overColor, ink);
    }

    private int headerColorUnder() {
        if (backdropColors != null) {
            return new ProfileV2Geometry.Gradient(backdropColors).colorAtY(rowCenterY / Math.max(1f, AndroidUtilities.density)).toColor();
        }
        return standardPageColor;
    }

    // -----------------------------------------------------------------------------------------------------------
    // Measurement
    // -----------------------------------------------------------------------------------------------------------

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec);
        final int height = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(width, height);
        measuredWidth = width;

        rowCenterY = Math.round(AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(28f));
        final float density = AndroidUtilities.density;
        final int nameMaxWidthPx = Math.max(AndroidUtilities.dp(1), width - AndroidUtilities.dp(ProfileV2Geometry.HeaderMetrics.NAME_HORIZONTAL_INSET));
        ensureNameLayout(nameMaxWidthPx);

        final ProfileV2Geometry.HeaderInput input = new ProfileV2Geometry.HeaderInput();
        input.width = width / density;
        input.rowCenterY = rowCenterY / density;
        input.sideInsetLeft = 0f;
        input.sideInsetRight = 0f;
        input.nameLineCount = nameLayoutCacheLines;
        input.hasLevel = showLevelBadge;
        input.buttonCount = actions.size();
        input.statusWidth = statusWidthPt;
        input.statusBadgeWidth = whenPillWidthPt;
        input.statusBadgeHeight = whenPillWidthPt > 0 ? 20f : 0f;
        input.balancePillWidth = balancePill.getVisibility() == VISIBLE ? measureBalancePillPt() : 0f;
        input.musicIslandWidth = musicIsland.getVisibility() == VISIBLE ? musicIsland.measureWidth() / density : 0f;
        input.reservesButtonsBand = true;
        final ArrayList<Float> heights = new ArrayList<>(2);
        if (!infoRows.isEmpty()) {
            heights.add(measureInfoCard() / density);
        }
        if (!actionRows.isEmpty()) {
            heights.add(measureActionsCard() / density);
        }
        final float[] cardHeights = new float[heights.size()];
        for (int i = 0; i < cardHeights.length; i++) {
            cardHeights[i] = heights.get(i);
        }
        input.cardRowHeights = cardHeights;
        headerLayout = ProfileV2Geometry.headerLayout(input);

        recomputeModels();

        headerContentBottomPx = Math.round(AndroidUtilities.dpf2(headerLayout.contentBottom));
        pinnedHeaderBottomPx = Math.round(rowCenterY + AndroidUtilities.dpf2(ProfileV2Geometry.CollapseMetrics.HEADER_BOTTOM_OFFSET));
        tabsTopPx = Math.max(pinnedHeaderBottomPx, headerContentBottomPx);
        contentHeight = Math.max(height, tabsTopPx + AndroidUtilities.dp(400f));

        layoutActionButtons();
        layoutIslandAndPill();
        updateOrbitGeometry();
        invalidate();
    }

    private void recomputeModels() {
        if (headerLayout == null) {
            return;
        }
        final float density = AndroidUtilities.density;
        final ProfileV2Geometry.CollapseInput collapseInput = new ProfileV2Geometry.CollapseInput();
        collapseInput.scroll = scrollOffsetY / density;
        collapseInput.rowCenterY = headerLayout.avatarFrame.centerY() - ProfileV2Geometry.HeaderMetrics.AVATAR_CENTER_OFFSET;
        collapseInput.header = headerLayout;
        collapseInput.bandMinX = 0f;
        collapseInput.bandWidth = measuredWidth / density;
        collapseInput.nameLineCount = nameLayoutCacheLines;
        collapseInput.nameRestX = headerLayout.avatarFrame.centerX();
        collapseInput.nameRestY = headerLayout.nameCenterY;
        collapseInput.island = navBarIslandPt();
        collapseInput.nameWidth = nameWidthPt;
        collapseInput.titleNameWidth = titleNameWidthPt;
        collapseInput.statusWidth = statusWidthPt;
        collapseInput.titleStatusWidth = titleStatusWidthPt;
        collapseInput.titleMaxWidth = ProfileV2Geometry.CollapseMetrics.TITLE_MAX_WIDTH_LIMIT;
        collapseInput.titleRoomWidth = Math.max(0f, measuredWidth / density - 140f);
        collapseModel = ProfileV2Geometry.collapse(collapseInput);

        final ProfileV2Geometry.PhotoInput photoInput = new ProfileV2Geometry.PhotoInput();
        photoInput.expand = expandProgress;
        photoInput.scroll = scrollOffsetY / density;
        photoInput.restAvatarFrame.set(headerLayout.avatarFrame);
        photoInput.scrolledAvatarFrame = collapseModel.avatarFrame();
        photoInput.bandMinX = 0f;
        photoInput.bandWidth = measuredWidth / density;
        photoInput.screenCornerRadius = 44f;
        photoInput.restStatusCenterY = headerLayout.statusCenterY;
        photoPose = ProfileV2Geometry.photo(photoInput);
        overPhotoAmount = photoPose.overPhoto;
    }

    private void ensureNameLayout(int maxWidthPx) {
        if (nameLayoutCache != null && nameLayoutCacheWidth == maxWidthPx) {
            return;
        }
        if (nameText.length() == 0) {
            nameLayoutCache = null;
            nameLayoutCacheWidth = maxWidthPx;
            nameLayoutCacheLines = 1;
            return;
        }
        nameLayoutCache = StaticLayout.Builder.obtain(nameText, 0, nameText.length(), namePaint, Math.max(1, maxWidthPx))
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1f)
                .setMaxLines(2)
                .setIncludePad(false)
                .build();
        nameLayoutCacheWidth = maxWidthPx;
        nameLayoutCacheLines = Math.min(2, nameLayoutCache.getLineCount());
    }

    /** The navigation bar's cutout island: the status bar plus the 54 pt key row, centred (the prototype's pill). */
    private RectF navBarIslandPt() {
        final float density = AndroidUtilities.density;
        final float heightPt = (AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(ProfileV2Geometry.HeaderMetrics.BUTTON_SIZE)) / density;
        final float widthPt = Math.max(ProfileV2Geometry.CollapseMetrics.PILL_WIDTH, 2f * ProfileV2Geometry.HeaderMetrics.BUTTON_SIZE);
        final float cx = measuredWidth / density / 2f;
        return new RectF(cx - widthPt / 2f, 0f, cx + widthPt / 2f, heightPt);
    }

    private float measureBalancePillPt() {
        final float width = balancePillText.getPaint() == null ? 0f : balancePillText.getPaint().measureText(balancePillText.getText().toString());
        return (width + AndroidUtilities.dp(31)) / AndroidUtilities.density;
    }

    private int measureInfoCard() {
        int height = 0;
        for (CardRow row : infoRows) {
            height += measureRow(row);
        }
        return Math.max(AndroidUtilities.dp(ProfileV2Geometry.InfoCardMetrics.ONE_LINE_ROW_HEIGHT), height);
    }

    private int measureActionsCard() {
        return AndroidUtilities.dp(52) * actionRows.size();
    }

    private int measureRow(CardRow row) {
        if (!row.info) {
            return AndroidUtilities.dp(52);
        }
        final int maxWidth = Math.max(AndroidUtilities.dp(1), measuredWidth - AndroidUtilities.dp(ProfileV2Geometry.InfoCardMetrics.HORIZONTAL_INSET * 2f));
        if (TextUtils.isEmpty(row.label)) {
            return AndroidUtilities.dp(ProfileV2Geometry.InfoCardMetrics.ONE_LINE_ROW_HEIGHT);
        }
        final CharSequence value = row.value == null ? "" : row.value;
        final StaticLayout valueLayout = new StaticLayout(value, cardValuePaint, maxWidth, Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
        final int lines = Math.max(1, valueLayout.getLineCount());
        return AndroidUtilities.dp(ProfileV2Geometry.InfoCardMetrics.TOP_PADDING + ProfileV2Geometry.InfoCardMetrics.LABEL_LINE_HEIGHT
                + ProfileV2Geometry.InfoCardMetrics.LABEL_VALUE_SPACING + ProfileV2Geometry.InfoCardMetrics.VALUE_LINE_HEIGHT * lines
                + ProfileV2Geometry.InfoCardMetrics.BOTTOM_PADDING);
    }

    private void layoutActionButtons() {
        for (int i = 0; i < actionButtons.size(); i++) {
            final IosgramProfileV2Surface.GlassCircleButton button = actionButtons.get(i);
            if (button.getVisibility() == GONE || headerLayout == null || i >= headerLayout.buttonFrames.length) {
                continue;
            }
            button.measure(MeasureSpec.makeMeasureSpec(getWidth(), MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(80), MeasureSpec.AT_MOST));
            final RectF frame = headerLayout.buttonFrames[i];
            final float centerX = AndroidUtilities.dpf2(frame.centerX());
            final int left = Math.round(centerX - button.getMeasuredWidth() / 2f);
            final int top = Math.round(AndroidUtilities.dpf2(frame.top) - AndroidUtilities.dp(7f));
            button.layout(left, top, left + button.getMeasuredWidth(), top + button.getMeasuredHeight());
        }
    }

    private void layoutIslandAndPill() {
        if (headerLayout == null) {
            return;
        }
        final int islandHeight = AndroidUtilities.dp(ProfileV2Geometry.ProfileMusicIslandMetrics.HEIGHT);
        if (headerLayout.musicIslandFrame != null && musicIsland.getVisibility() == VISIBLE) {
            final int left = Math.round(AndroidUtilities.dpf2(headerLayout.musicIslandFrame.left));
            final int top = Math.round(AndroidUtilities.dpf2(headerLayout.musicIslandFrame.top));
            musicIsland.measure(MeasureSpec.makeMeasureSpec(Math.round(AndroidUtilities.dpf2(headerLayout.musicIslandFrame.width())), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(islandHeight, MeasureSpec.EXACTLY));
            musicIsland.layout(left, top, left + musicIsland.getMeasuredWidth(), top + islandHeight);
        }
        if (headerLayout.balancePillFrame != null && balancePill.getVisibility() == VISIBLE) {
            final int left = Math.round(AndroidUtilities.dpf2(headerLayout.balancePillFrame.left));
            final int top = Math.round(AndroidUtilities.dpf2(headerLayout.balancePillFrame.top));
            final int width = Math.round(AndroidUtilities.dpf2(headerLayout.balancePillFrame.width()));
            balancePill.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(islandHeight, MeasureSpec.EXACTLY));
            balancePill.layout(left, top, left + width, top + islandHeight);
        }
    }

    private void updateOrbitGeometry() {
        if (giftOrbitView != null && headerLayout != null) {
            giftOrbitView.setAvatarGeometry(headerLayout.avatarFrame, 0f, headerLayout.avatarFrame.centerX() * 2f);
        }
    }

    // -----------------------------------------------------------------------------------------------------------
    // Drawing
    // -----------------------------------------------------------------------------------------------------------

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (pageDestroyed) {
            return;
        }
        drawBackdrop(canvas);
        final int saveLayer = canvas.saveLayerAlpha(null, 255, Canvas.ALL_SAVE_FLAG);
        canvas.translate(0, -scrollOffsetY);

        final IosgramProfileV2Surface.GiftOrbitView orbits = giftOrbitView;
        final boolean photoOverAvatar = photoPose != null && photoPose.photoGrowth > 0.62f;
        if (orbits != null && orbits.getVisibility() == VISIBLE) {
            canvas.save();
            canvas.translate(0, scrollOffsetY);
            orbits.drawBack(canvas);
            canvas.restore();
        }
        if (!photoOverAvatar) {
            drawAvatar(canvas);
        } else {
            drawPhoto(canvas);
        }
        if (orbits != null && orbits.getVisibility() == VISIBLE) {
            canvas.save();
            canvas.translate(0, scrollOffsetY);
            orbits.drawFront(canvas);
            canvas.restore();
        }
        drawHeaderText(canvas);
        canvas.restoreToCount(saveLayer);
        drawPinnedChrome(canvas);
        super.dispatchDraw(canvas);
    }

    private void drawBackdrop(Canvas canvas) {
        if (backdropColors != null) {
            final ProfileV2Geometry.Gradient gradient = new ProfileV2Geometry.Gradient(backdropColors);
            final float midY = Math.max(AndroidUtilities.dpf2(ProfileV2Geometry.Gradient.MID_Y), 1f);
            final float edgeY = Math.max(AndroidUtilities.dpf2(ProfileV2Geometry.Gradient.EDGE_Y), midY + 1f);
            final int[] colors = {gradient.top.toColor(), gradient.mid.toColor(), gradient.bottom.toColor()};
            final float[] stops = {0f, midY / edgeY, 1f};
            backdropPaint.setShader(new LinearGradient(0, 0, 0, edgeY, colors, stops, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, getWidth(), Math.max(getHeight(), edgeY), backdropPaint);
            backdropPaint.setShader(null);
            backdropPaint.setColor(gradient.bottom.toColor());
            if (getHeight() > edgeY) {
                canvas.drawRect(0, edgeY, getWidth(), getHeight(), backdropPaint);
            }
        } else {
            backdropPaint.setShader(null);
            backdropPaint.setColor(standardPageColor);
            canvas.drawRect(0, 0, getWidth(), getHeight(), backdropPaint);
        }
    }

    private void drawAvatar(Canvas canvas) {
        final ProfileV2Geometry.Collapse model = collapseModel;
        if (model == null) {
            return;
        }
        final float cx = AndroidUtilities.dpf2(model.avatarCenterX);
        final float cy = AndroidUtilities.dpf2(model.avatarCenterY);
        final float radius = AndroidUtilities.dpf2(model.avatarRadius);
        avatarRect.set(cx - radius, cy - radius, cx + radius, cy + radius);
        if (storyRing != null && model.suction < 0.98f) {
            final int inset = AndroidUtilities.dp(STORY_RING_WIDTH_PT + 1f);
            storyRing.setBounds(Math.round(avatarRect.left) - inset, Math.round(avatarRect.top) - inset,
                    Math.round(avatarRect.right) + inset, Math.round(avatarRect.bottom) + inset);
            storyRing.setAlpha((int) (255 * (1f - model.suction)));
            if (storyRing.getAlpha() > 2) {
                storyRing.draw(canvas);
            }
        }
        avatarReceiver.setRoundRadius(Math.round(radius));
        avatarReceiver.setImageCoords(avatarRect.left, avatarRect.top, avatarRect.width(), avatarRect.height());
        avatarReceiver.draw(canvas);
    }

    private void drawPhoto(Canvas canvas) {
        final ProfileV2Geometry.PhotoPose pose = photoPose;
        if (pose == null) {
            return;
        }
        photoRect.set(AndroidUtilities.dpf2(pose.photoRect.left), AndroidUtilities.dpf2(pose.photoRect.top),
                AndroidUtilities.dpf2(pose.photoRect.right), AndroidUtilities.dpf2(pose.photoRect.bottom));
        if (photoRect.width() <= 1f) {
            return;
        }
        final float radius = AndroidUtilities.dpf2(pose.topRadius);
        final float bottomRadius = AndroidUtilities.dpf2(pose.bottomRadius);

        final float tail = AndroidUtilities.dpf2(ProfileV2Geometry.PhotoMetrics.REFLECTION_HEIGHT) * pose.tail;
        if (tail > 1f) {
            tailRect.set(photoRect.left, photoRect.bottom, photoRect.right, photoRect.bottom + tail);
            final int save = canvas.save();
            tailClip.reset();
            tailClip.addRect(tailRect, Path.Direction.CW);
            canvas.clipPath(tailClip);
            canvas.save();
            imageMatrix.reset();
            imageMatrix.setScale(1f, -1f, photoRect.centerX(), photoRect.bottom);
            canvas.concat(imageMatrix);
            drawPhotoBitmap(canvas, photoRect, radius);
            canvas.restore();
            photoFadePaint.setShader(new LinearGradient(0, photoRect.bottom, 0, photoRect.bottom + tail,
                    0x8C000000, 0x00000000, Shader.TileMode.CLAMP));
            canvas.drawRect(tailRect, photoFadePaint);
            photoFadePaint.setShader(null);
            canvas.restoreToCount(save);
        }

        drawPhotoBitmap(canvas, photoRect, radius);

        if (bottomRadius > 0.5f && radius > 0.5f) {
            // The circle-to-square mask: the top corners keep the avatar's radius, the bottom ones square at full
            final Path shape = new Path();
            shape.addRoundRect(photoRect, new float[]{radius, radius, radius, radius, bottomRadius, bottomRadius, bottomRadius, bottomRadius}, Path.Direction.CW);
            final int save = canvas.save();
            canvas.clipPath(shape);
            photoReceiver.setImageCoords(photoRect.left, photoRect.top, photoRect.width(), photoRect.height());
            photoReceiver.draw(canvas);
            canvas.restoreToCount(save);
            // The corners outside the shape are cut from the photo: they show the backdrop
            return;
        }

        final float scrim = pose.overPhoto;
        if (scrim > 0.01f) {
            final int topAlpha = Math.round(scrim * 0.55f * 255);
            shieldPaint.setShader(new LinearGradient(0, photoRect.top, 0, photoRect.top + AndroidUtilities.dpf2(240),
                    ColorUtils.setAlphaComponent(0xFF000000, topAlpha), 0x00000000, Shader.TileMode.CLAMP));
            canvas.drawRect(photoRect.left, photoRect.top, photoRect.right, photoRect.top + AndroidUtilities.dpf2(240), shieldPaint);
            shieldPaint.setShader(null);
        }
    }

    private void drawPhotoBitmap(Canvas canvas, RectF rect, float radius) {
        if (radius > 0.5f) {
            roundPath.reset();
            roundPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
            final int save = canvas.save();
            canvas.clipPath(roundPath);
            photoReceiver.setImageCoords(rect.left, rect.top, rect.width(), rect.height());
            photoReceiver.draw(canvas);
            canvas.restoreToCount(save);
        } else {
            photoReceiver.setImageCoords(rect.left, rect.top, rect.width(), rect.height());
            photoReceiver.draw(canvas);
        }
    }

    private void drawHeaderText(Canvas canvas) {
        final ProfileV2Geometry.HeaderLayout layout = headerLayout;
        final ProfileV2Geometry.Collapse model = collapseModel;
        if (layout == null || model == null) {
            return;
        }
        drawName(canvas, model);
        drawMarks(canvas, layout, model);
        drawStatus(canvas, layout, model);
        drawWhenPill(canvas, model);
        drawLevelBadge(canvas, layout, model);
        drawCards(canvas, layout);
    }

    private void drawName(Canvas canvas, ProfileV2Geometry.Collapse model) {
        if (nameText.length() == 0 || nameLayoutCache == null) {
            return;
        }
        final float lineHeight = AndroidUtilities.dpf2(ProfileV2Geometry.HeaderMetrics.NAME_LINE_HEIGHT);
        final float blockHeight = nameLayoutCacheLines * lineHeight;
        final float cx = AndroidUtilities.dpf2(model.nameCenterX);
        final float cy = AndroidUtilities.dpf2(model.nameCenterY);
        final int blockAlpha = (int) (255 * model.nameBlockAlpha);
        if (blockAlpha > 2) {
            final int save = canvas.saveLayerAlpha(null, blockAlpha, Canvas.ALL_SAVE_FLAG);
            canvas.save();
            canvas.translate(cx - nameLayoutCache.getWidth() * model.nameScale / 2f, cy - blockHeight * model.nameScale / 2f);
            canvas.scale(model.nameScale, model.nameScale);
            nameLayoutCache.draw(canvas);
            canvas.restore();
            canvas.restoreToCount(save);
        }
        if (model.titleLineAlpha > 0.002f && titleName.length() > 0) {
            final float maxWidth = AndroidUtilities.dp(ProfileV2Geometry.CollapseMetrics.TITLE_MAX_WIDTH_LIMIT);
            final float textWidth = titleNamePaint.measureText(titleName);
            final float width = Math.min(textWidth, maxWidth);
            final int alpha = (int) (255 * model.titleLineAlpha);
            final int save = canvas.saveLayerAlpha(null, alpha, Canvas.ALL_SAVE_FLAG);
            final float baseline = cy - (titleNamePaint.descent() + titleNamePaint.ascent()) / 2f;
            final float left = cx - width / 2f;
            final boolean clipped = textWidth > maxWidth;
            if (clipped) {
                canvas.save();
                canvas.clipRect(left, cy - AndroidUtilities.dp(11f), left + width, cy + AndroidUtilities.dp(11f));
            }
            canvas.drawText(titleName, left, baseline, titleNamePaint);
            if (clipped) {
                canvas.restore();
            }
            canvas.restoreToCount(save);
        }
    }

    private void drawMarks(Canvas canvas, ProfileV2Geometry.HeaderLayout layout, ProfileV2Geometry.Collapse model) {
        final float fade = 1f - model.suction;
        if (fade <= 0.02f) {
            return;
        }
        final float density = AndroidUtilities.density;
        final float nameScaleWidth = nameWidthPt * density * model.nameScale;
        final float cx = AndroidUtilities.dpf2(model.nameCenterX);
        final float cy = AndroidUtilities.dpf2(model.nameCenterY);
        final float top = cy - AndroidUtilities.dpf2(ProfileV2Geometry.HeaderMetrics.NAME_LINE_HEIGHT) / 2f;
        final int alpha = (int) (255 * fade * model.nameBlockAlpha);
        float rightX = cx + nameScaleWidth / 2f + AndroidUtilities.dp(6f);
        if (verificationDrawable != null) {
            final int size = AndroidUtilities.dp(16f);
            verificationDrawable.setBounds(Math.round(rightX), Math.round(top + AndroidUtilities.dp(9f)),
                    Math.round(rightX) + size, Math.round(top + AndroidUtilities.dp(9f)) + size);
            verificationDrawable.setAlpha(alpha);
            verificationDrawable.draw(canvas);
            rightX += size + AndroidUtilities.dp(4f);
        }
        if (emojiStatusDrawable != null) {
            final int size = AndroidUtilities.dp(23f);
            emojiStatusDrawable.setBounds(Math.round(rightX), Math.round(top + AndroidUtilities.dp(5f)),
                    Math.round(rightX) + size, Math.round(top + AndroidUtilities.dp(5f)) + size);
            emojiStatusDrawable.setAlpha(alpha);
            emojiStatusDrawable.draw(canvas);
        }
        if (premiumDrawable != null) {
            final int size = AndroidUtilities.dp(29f);
            final int left = Math.round(cx - nameScaleWidth / 2f - AndroidUtilities.dp(6f) - size);
            premiumDrawable.setBounds(left, Math.round(top), left + size, Math.round(top) + size);
            premiumDrawable.setAlpha(alpha);
            premiumDrawable.draw(canvas);
        }
    }

    private void drawStatus(Canvas canvas, ProfileV2Geometry.HeaderLayout layout, ProfileV2Geometry.Collapse model) {
        if (statusText.length() == 0) {
            return;
        }
        final int alpha = (int) (255 * model.pillsAlpha);
        if (alpha <= 2) {
            return;
        }
        final int save = canvas.saveLayerAlpha(null, alpha, Canvas.ALL_SAVE_FLAG);
        canvas.save();
        canvas.translate(AndroidUtilities.dpf2(model.statusCenterX), AndroidUtilities.dpf2(model.statusCenterY));
        canvas.scale(model.statusScale, model.statusScale);
        final float width = statusPaint.measureText(statusText, 0, statusText.length());
        final float baseline = -(statusPaint.descent() + statusPaint.ascent()) / 2f;
        canvas.drawText(statusText, 0, statusText.length(), -width / 2f, baseline, statusPaint);
        canvas.restore();
        canvas.restoreToCount(save);
    }

    private void drawWhenPill(Canvas canvas, ProfileV2Geometry.Collapse model) {
        if (whenPillWidthPt <= 0) {
            return;
        }
        final int alpha = (int) (255 * model.pillsAlpha);
        if (alpha <= 2) {
            return;
        }
        final float halfHeight = AndroidUtilities.dpf2(9f);
        final float left = AndroidUtilities.dpf2(model.statusCenterX) + AndroidUtilities.dpf2(statusWidthPt * model.statusScale) / 2f
                + AndroidUtilities.dpf2(ProfileV2Geometry.HeaderMetrics.STATUS_BADGE_GAP);
        final float cy = AndroidUtilities.dpf2(model.statusCenterY);
        final int save = canvas.saveLayerAlpha(null, alpha, Canvas.ALL_SAVE_FLAG);
        shieldPaint.setShader(null);
        shieldPaint.setColor(backdropColors != null ? 0x40FFFFFF : (Theme.isCurrentThemeDark() ? 0x24FFFFFF : 0x14000000));
        canvas.drawRoundRect(left, cy - halfHeight, left + AndroidUtilities.dpf2(whenPillWidthPt), cy + halfHeight, halfHeight, halfHeight, shieldPaint);
        final int ink = backdropColors != null ? 0xFFFFFFFF : standardSecondaryColor;
        titleStatusPaint.setColor(ink);
        final float baseline = cy - (titleStatusPaint.descent() + titleStatusPaint.ascent()) / 2f;
        canvas.drawText(IosgramConfig.t("когда?", "when?"), left + AndroidUtilities.dp(8f), baseline, titleStatusPaint);
        titleStatusPaint.setColor(backdropColors != null ? 0x99FFFFFF : standardSecondaryColor);
        canvas.restoreToCount(save);
    }

    private void drawLevelBadge(Canvas canvas, ProfileV2Geometry.HeaderLayout layout, ProfileV2Geometry.Collapse model) {
        if (layout.levelFrame == null || levelBadgeDrawable == null || model.levelFraction <= 0.02f) {
            return;
        }
        final float size = AndroidUtilities.dpf2(ProfileV2Geometry.HeaderMetrics.LEVEL_SIZE) * model.levelFraction;
        final float cx = AndroidUtilities.dpf2(layout.levelFrame.centerX());
        final float cy = AndroidUtilities.dpf2(model.statusCenterY);
        levelBadgeDrawable.setBounds(Math.round(cx - size / 2f), Math.round(cy - size / 2f), Math.round(cx + size / 2f), Math.round(cy + size / 2f));
        levelBadgeDrawable.setAlpha((int) (255 * model.levelFraction));
        levelBadgeDrawable.draw(canvas);
    }

    private void drawCards(Canvas canvas, ProfileV2Geometry.HeaderLayout layout) {
        if (infoRows.isEmpty() && actionRows.isEmpty()) {
            return;
        }
        final float left = AndroidUtilities.dpf2(ProfileV2Geometry.HeaderMetrics.CARD_HORIZONTAL_INSET);
        final float right = measuredWidth - left;
        float top = AndroidUtilities.dpf2(layout.statusCenterY + ProfileV2Geometry.HeaderMetrics.BUTTONS_BELOW_STATUS
                + ProfileV2Geometry.HeaderMetrics.CARD_BELOW_BUTTONS_TOP);
        if (layout.musicIslandFrame != null) {
            top += AndroidUtilities.dpf2(ProfileV2Geometry.ProfileMusicIslandMetrics.PUSH);
        }
        if (!infoRows.isEmpty()) {
            final int height = measureInfoCard();
            drawInfoCard(canvas, left, top, right, height);
            top += height + AndroidUtilities.dpf2(ProfileV2Geometry.HeaderMetrics.CARD_SPACING);
        }
        if (!actionRows.isEmpty()) {
            final int height = measureActionsCard();
            drawCardBackground(canvas, left, top, right, top + height);
            drawRows(canvas, left, top, right, actionRows, false);
        }
    }

    private void drawCardBackground(Canvas canvas, float left, float top, float right, float bottom) {
        cardRect.set(left, top, right, bottom);
        cardPath.reset();
        IosShapes.continuousRoundRect(cardPath, cardRect, AndroidUtilities.dpf2(ProfileV2Geometry.InfoCardMetrics.CORNER_RADIUS));
        cardPaint.setColor(backdropColors != null ? ColorUtils.setAlphaComponent(standardCardColor, Math.round(255 * 0.72f)) : standardCardColor);
        canvas.drawPath(cardPath, cardPaint);
    }

    private void drawInfoCard(Canvas canvas, float left, float top, float right, int height) {
        drawCardBackground(canvas, left, top, right, top + height);
        drawRows(canvas, left, top, right, infoRows, true);
    }

    private void drawRows(Canvas canvas, float left, float top, float right, List<CardRow> rows, boolean info) {
        final float inset = AndroidUtilities.dpf2(ProfileV2Geometry.InfoCardMetrics.HORIZONTAL_INSET);
        final float hairline = Math.max(1f, AndroidUtilities.dpf2(ProfileV2Geometry.InfoCardMetrics.SEPARATOR_HEIGHT));
        float y = top;
        for (int i = 0; i < rows.size(); i++) {
            final CardRow row = rows.get(i);
            final int height = info ? measureRow(row) : AndroidUtilities.dp(52);
            final float rowTop = y;
            final float rowBottom = y + height;
            if (info && !TextUtils.isEmpty(row.label)) {
                final float labelBaseline = rowTop + AndroidUtilities.dpf2(ProfileV2Geometry.InfoCardMetrics.TOP_PADDING
                        + ProfileV2Geometry.InfoCardMetrics.LABEL_LINE_HEIGHT) - cardLabelPaint.descent();
                canvas.drawText(row.label, left + inset, labelBaseline, cardLabelPaint);
                final CharSequence value = row.value == null ? "" : row.value;
                final int maxWidth = Math.max(1, Math.round(right - left - inset * 2f));
                final StaticLayout valueLayout = new StaticLayout(value, cardValuePaint, maxWidth, Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
                final float valueTop = rowTop + AndroidUtilities.dpf2(ProfileV2Geometry.InfoCardMetrics.TOP_PADDING
                        + ProfileV2Geometry.InfoCardMetrics.LABEL_LINE_HEIGHT + ProfileV2Geometry.InfoCardMetrics.LABEL_VALUE_SPACING);
                canvas.save();
                canvas.translate(left + inset, valueTop);
                valueLayout.draw(canvas);
                canvas.restore();
            } else if (row.value != null && row.value.length() > 0) {
                final float baseline = (rowTop + rowBottom) / 2f - (cardValuePaint.descent() + cardValuePaint.ascent()) / 2f;
                cardValuePaint.setColor(row.destructive ? (Theme.isCurrentThemeDark() ? 0xFFFF453A : 0xFFFF3B30) : standardTextColor);
                canvas.drawText(row.value, 0, row.value.length(), left + inset, baseline, cardValuePaint);
                cardValuePaint.setColor(standardTextColor);
            }
            if (row.iconRes != 0) {
                try {
                    final Drawable d = ContextCompat.getDrawable(getContext(), row.iconRes);
                    if (d != null) {
                        final int size = AndroidUtilities.dp(22f);
                        d.setBounds(Math.round(right - inset - size), Math.round((rowTop + rowBottom) / 2f - size / 2f),
                                Math.round(right - inset), Math.round((rowTop + rowBottom) / 2f + size / 2f));
                        d.draw(canvas);
                    }
                } catch (Throwable ignore) {
                }
            }
            if (i < rows.size() - 1) {
                separatorPaint.setShader(null);
                separatorPaint.setColor(standardSeparatorColor);
                canvas.drawRect(left + inset, rowBottom - hairline / 2f, right, rowBottom + hairline / 2f, separatorPaint);
            }
            y = rowBottom;
        }
    }

    /** The suction's bridge and the header's soft edge (ProfileSuctionView, ProfileCollapse.pocketAlpha). */
    private void drawPinnedChrome(Canvas canvas) {
        final ProfileV2Geometry.Collapse model = collapseModel;
        if (model == null) {
            return;
        }
        if (model.suction > 0.02f && model.darkening > 0.02f) {
            final RectF island = navBarIslandPt();
            islandPx.set(AndroidUtilities.dpf2(island.left), AndroidUtilities.dpf2(island.top), AndroidUtilities.dpf2(island.right), AndroidUtilities.dpf2(island.bottom));
            final float cx = AndroidUtilities.dpf2(model.avatarCenterX);
            final float top = islandPx.bottom - AndroidUtilities.dp(4f);
            final float bottom = AndroidUtilities.dpf2(model.avatarCenterY);
            if (bottom > top) {
                final float halfWidth = Math.min(AndroidUtilities.dp(ProfileV2Geometry.CollapseMetrics.PILL_WIDTH / 2f), avatarRect.width() / 2f + AndroidUtilities.dp(8f));
                shieldPaint.setShader(null);
                shieldPaint.setColor(ColorUtils.setAlphaComponent(0xFF000000, Math.round(255 * model.darkening * 0.92f)));
                islandPx.set(cx - halfWidth, islandPx.top, cx + halfWidth, islandPx.bottom);
                final Path neck = new Path();
                final float curve = Math.min(AndroidUtilities.dpf2(model.bridgeSoftness), (bottom - islandPx.bottom) * 0.5f + 1f);
                neck.moveTo(cx - halfWidth, islandPx.bottom);
                neck.cubicTo(cx - halfWidth - curve, islandPx.bottom + curve, cx - halfWidth * 0.7f, bottom, cx - halfWidth * 0.7f, bottom);
                neck.lineTo(cx + halfWidth * 0.7f, bottom);
                neck.cubicTo(cx + halfWidth * 0.7f, bottom, cx + halfWidth + curve, islandPx.bottom + curve, cx + halfWidth, islandPx.bottom);
                neck.close();
                canvas.drawPath(neck, shieldPaint);
            }
        }
        if (model.pocketAlpha > 0.01f) {
            final float bottom = pinnedHeaderBottomPx;
            final float top = bottom - AndroidUtilities.dpf2(20f);
            if (!tabsPinnedOverPocket()) {
                pocketPaint.setShader(new LinearGradient(0, top, 0, bottom,
                        ColorUtils.setAlphaComponent(standardPageColor, 0),
                        ColorUtils.setAlphaComponent(standardPageColor, Math.min(255, Math.round(255 * model.pocketAlpha))),
                        Shader.TileMode.CLAMP));
                canvas.drawRect(0, top, getWidth(), bottom, pocketPaint);
                pocketPaint.setShader(null);
            }
        }
    }

    private boolean tabsPinnedOverPocket() {
        return false;
    }

    // -----------------------------------------------------------------------------------------------------------
    // Touch: pull, scroll, fling, taps
    // -----------------------------------------------------------------------------------------------------------

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            prepareTouch(event);
            return false;
        }
        return movedPastSlop;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return handleTouch(event);
    }

    private void prepareTouch(MotionEvent event) {
        scroller.forceFinished(true);
        flinging = false;
        dragging = false;
        draggingPull = false;
        movedPastSlop = false;
        downX = event.getX();
        downY = event.getY();
        pullDownY = 0f;
        lastTouchY = downY;
        velocityTracker.clear();
        velocityTracker.addMovement(event);
        tapCandidateOnAvatar = hitAvatar(event.getX(), event.getY());
        tapCandidateOnPhoto = false;
        tapCandidateOnWhen = hitWhenPill(event.getX(), event.getY());
        tapCandidateOnLevel = hitLevel(event.getX(), event.getY());
        tapCandidateOnHeaderText = hitHeaderText(event.getX(), event.getY());
    }

    private boolean handleTouch(MotionEvent event) {
        if (pageDestroyed) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (movedPastSlop) {
                    prepareTouch(event);
                } else {
                    prepareTouch(event);
                }
                return true;
            case MotionEvent.ACTION_MOVE: {
                velocityTracker.addMovement(event);
                final float dy = event.getY() - downY;
                final float dx = event.getX() - downX;
                if (!movedPastSlop) {
                    if (Math.abs(dy) < touchSlop && Math.abs(dx) < touchSlop) {
                        return true;
                    }
                    movedPastSlop = true;
                }
                if (Math.abs(dy) >= Math.abs(dx) * 1.2f) {
                    if (scrollOffsetY <= 0f && dy > 0f && Math.abs(dy) > Math.abs(dx)) {
                        draggingPull = true;
                        pullDownY = dy;
                        dragging = false;
                        invalidate();
                        return true;
                    }
                    draggingPull = false;
                    dragging = true;
                    final float delta = lastTouchY - event.getY();
                    lastTouchY = event.getY();
                    if (Math.abs(delta) > 0.01f) {
                        setScrollInternal(scrollOffsetY + delta);
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                velocityTracker.addMovement(event);
                velocityTracker.computeCurrentVelocity(1000, maxFlingVelocity);
                if (!movedPastSlop) {
                    handleTap(event);
                } else if (draggingPull) {
                    if (pullDownY > AndroidUtilities.dp(32f) && delegate != null) {
                        if (expandProgress > 0f) {
                            delegate.onPhotoGallery();
                        } else {
                            animateExpand(1f);
                        }
                    } else {
                        animateExpand(0f);
                    }
                    pullDownY = 0f;
                    invalidate();
                } else if (dragging) {
                    final float velocity = velocityTracker.getYVelocity();
                    final float min = -AndroidUtilities.dp(120f);
                    final float max = Math.max(0f, contentHeight - getHeight());
                    if (Math.abs(velocity) > minFlingVelocity) {
                        flinging = true;
                        scroller.fling(0, Math.round(scrollOffsetY), 0, Math.round(-velocity), 0, 0, Math.round(min), Math.round(max));
                        invalidate();
                    } else {
                        settleScroll();
                    }
                }
                dragging = false;
                draggingPull = false;
                return true;
            }
        }
        return false;
    }

    private void handleTap(MotionEvent event) {
        if (delegate == null) {
            return;
        }
        if (tapCandidateOnWhen && hitWhenPill(event.getX(), event.getY())) {
            delegate.onStatusTap();
            return;
        }
        if (tapCandidateOnLevel && hitLevel(event.getX(), event.getY()) && collapseModel != null && collapseModel.isLevelTappable) {
            delegate.onLevelBadgeTap();
            return;
        }
        if (expandProgress > 0.5f) {
            if (photoRect.contains(event.getX(), event.getY())) {
                delegate.onPhotoGallery();
            } else {
                animateExpand(0f);
            }
            return;
        }
        if (tapCandidateOnAvatar && hitAvatar(event.getX(), event.getY())) {
            if (storyRing != null) {
                delegate.onStoriesTap();
            } else {
                animateExpand(1f);
            }
            return;
        }
        if (tapCandidateOnHeaderText && hitHeaderText(event.getX(), event.getY())) {
            delegate.onHeaderLongPress(null, nameText);
        }
    }

    private boolean hitAvatar(float x, float y) {
        if (collapseModel == null) {
            return false;
        }
        final float r = AndroidUtilities.dpf2(collapseModel.avatarRadius) + AndroidUtilities.dp(6f);
        final float dx = x - AndroidUtilities.dpf2(collapseModel.avatarCenterX);
        final float dy = y - AndroidUtilities.dpf2(collapseModel.avatarCenterY);
        return dx * dx + dy * dy <= r * r;
    }

    private boolean hitWhenPill(float x, float y) {
        if (whenPillWidthPt <= 0 || collapseModel == null) {
            return false;
        }
        final float left = AndroidUtilities.dpf2(collapseModel.statusCenterX) + AndroidUtilities.dpf2(statusWidthPt * collapseModel.statusScale) / 2f
                + AndroidUtilities.dpf2(ProfileV2Geometry.HeaderMetrics.STATUS_BADGE_GAP);
        final float cy = AndroidUtilities.dpf2(collapseModel.statusCenterY);
        return x >= left && x <= left + AndroidUtilities.dpf2(whenPillWidthPt) && Math.abs(y - cy) <= AndroidUtilities.dp(12f);
    }

    private boolean hitLevel(float x, float y) {
        if (headerLayout == null || headerLayout.levelFrame == null || collapseModel == null) {
            return false;
        }
        final float cx = AndroidUtilities.dpf2(headerLayout.levelFrame.centerX());
        final float cy = AndroidUtilities.dpf2(collapseModel.statusCenterY);
        final float r = AndroidUtilities.dpf2(ProfileV2Geometry.HeaderMetrics.LEVEL_SIZE) / 2f + AndroidUtilities.dp(4f);
        final float dx = x - cx;
        final float dy = y - cy;
        return dx * dx + dy * dy <= r * r;
    }

    private boolean hitHeaderText(float x, float y) {
        if (collapseModel == null) {
            return false;
        }
        final float cx = AndroidUtilities.dpf2(collapseModel.nameCenterX);
        final float cy = AndroidUtilities.dpf2(collapseModel.nameCenterY);
        final float halfWidth = Math.max(AndroidUtilities.dp(40f), AndroidUtilities.dpf2(nameWidthPt * collapseModel.nameScale) / 2f);
        return Math.abs(x - cx) <= halfWidth && Math.abs(y - cy) <= AndroidUtilities.dp(24f);
    }

    // -----------------------------------------------------------------------------------------------------------
    // Scroll and expansion
    // -----------------------------------------------------------------------------------------------------------

    private void setScrollInternal(float value) {
        final float min = -AndroidUtilities.dp(120f);
        final float max = Math.max(0f, contentHeight - getHeight());
        final float clamped = Math.max(min, Math.min(max, value));
        if (Math.abs(clamped - scrollOffsetY) <= 0.01f) {
            return;
        }
        scrollOffsetY = clamped;
        final float prevExpand = expandProgress;
        recomputeModels();
        if (prevExpand != expandProgress && delegate != null) {
            delegate.onExpandChanged(expandProgress);
        }
        if (delegate != null && (Float.isNaN(lastReportedScroll) || Math.abs(scrollOffsetY - lastReportedScroll) > AndroidUtilities.dp(24f))) {
            lastReportedScroll = scrollOffsetY;
            delegate.onScrollChanged(scrollOffsetY);
        }
        invalidate();
    }

    private void settleScroll() {
        if (collapseModel == null) {
            return;
        }
        final float collapsed = AndroidUtilities.dpf2(collapseModel.collapsedScroll);
        final float hidden = AndroidUtilities.dpf2(collapseModel.hiddenScroll);
        final float target;
        if (scrollOffsetY <= 0f) {
            target = 0f;
        } else if (scrollOffsetY < collapsed * 0.5f) {
            target = 0f;
        } else if (scrollOffsetY < hidden - Math.max(1f, (hidden - collapsed) * 0.5f)) {
            target = collapsed;
        } else {
            target = hidden;
        }
        animateScrollTo(target, 300);
    }

    private void animateScrollTo(float target, int duration) {
        if (scrollAnimator != null) {
            scrollAnimator.cancel();
        }
        final float start = scrollOffsetY;
        final float delta = target - start;
        if (Math.abs(delta) < 0.5f) {
            return;
        }
        scrollAnimator = ValueAnimator.ofFloat(0f, 1f);
        scrollAnimator.setDuration(duration);
        scrollAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        scrollAnimator.addUpdateListener(a -> {
            final float t = (float) a.getAnimatedValue();
            setScrollInternal(start + delta * t);
        });
        scrollAnimator.start();
    }

    private void animateExpand(float target) {
        if (expandAnimator != null) {
            expandAnimator.cancel();
        }
        expandRising = Math.abs(target) > Math.abs(expandProgress);
        if (giftOrbitView != null) {
            giftOrbitView.setExpandRising(expandRising);
        }
        final float start = expandProgress;
        expandAnimator = ValueAnimator.ofFloat(0f, 1f);
        expandAnimator.setDuration(expandRising ? 420 : 380);
        expandAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        expandAnimator.addUpdateListener(a -> {
            final float t = (float) a.getAnimatedValue();
            expandProgress = start + (target - start) * t;
            recomputeModels();
            updateInkColors();
            if (delegate != null) {
                delegate.onExpandChanged(expandProgress);
            }
            invalidate();
        });
        expandAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                expandProgress = target;
                recomputeModels();
                updateInkColors();
                if (delegate != null) {
                    delegate.onExpandChanged(expandProgress);
                }
                invalidate();
            }
        });
        expandAnimator.start();
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            setScrollInternal(scroller.getCurrY());
        } else if (flinging) {
            flinging = false;
            settleScroll();
        }
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        return super.onGenericMotionEvent(event);
    }

    /** The Balance capsule's glass. */
    private static final class PillBackground extends android.graphics.drawable.Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        @Override
        public void setBounds(int left, int top, int right, int bottom) {
            super.setBounds(left, top, right, bottom);
            rect.set(left, top, right, bottom);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Theme.isCurrentThemeDark() ? 0x3DFFFFFF : 0x40FFFFFF);
            canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(AndroidUtilities.dpf2(0.8f));
            paint.setColor(Theme.isCurrentThemeDark() ? 0x33FFFFFF : 0x66FFFFFF);
            canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(@Nullable android.graphics.ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }
}
