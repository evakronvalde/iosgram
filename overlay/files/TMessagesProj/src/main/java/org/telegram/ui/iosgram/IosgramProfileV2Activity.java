package org.telegram.ui.iosgram;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ClickableSpan;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.OverScroller;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.NestedScrollingParent3;
import androidx.core.view.ViewCompat;
import androidx.core.view.NestedScrollingParentHelper;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.telegram.PhoneFormat.PhoneFormat;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.NotificationsController;
import org.telegram.messenger.R;
import org.telegram.messenger.SecretChatHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC.TL_error;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.BoostsActivity;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.ChatEditActivity;
import org.telegram.ui.ChatUsersActivity;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LinkSpanDrawable;
import org.telegram.ui.Components.Premium.LimitPreviewView;
import org.telegram.ui.Components.QRCodeBottomSheet;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ShareAlert;
import org.telegram.ui.Components.SharedMediaLayout;
import org.telegram.ui.Components.StarRatingView;
import org.telegram.ui.Components.voip.VoIPHelper;
import org.telegram.ui.ContactAddActivity;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.Gifts.GiftSheet;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.PeerColorActivity;
import org.telegram.ui.PhotoViewer;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.SettingsActivity;
import org.telegram.ui.Stars.StarGiftSheet;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.Stars.StarsIntroActivity;
import org.telegram.ui.StatisticActivity;
import org.telegram.ui.Stories.StoriesController;
import org.telegram.ui.Stories.StoryViewer;
import org.telegram.ui.TopicsFragment;
import org.telegram.ui.UserInfoActivity;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosConfig;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosShapes;
import org.telegram.ui.ios.tabbar.IosTabBarMetrics;

/**
 * Telegram iOS 13.3 experimental Profile V2 port (November 2026).
 *
 * <p>Composition:
 * <ul>
 *   <li>{@link IosgramProfileV2Effects.HeaderBackdropView} — 5-ring seeded pattern backdrop, club light.</li>
 *   <li>{@link IosgramProfileV2PhotoView} — multi-photo/video square photo, 120dp mirrored blurred tail,
 *       page strips, color/lightness sampling.</li>
 *   <li>{@link IosgramProfileV2Effects.GiftOrbitsController} — 3D Liquid Glass collectible gift orbits.</li>
 *   <li>{@link IosgramProfileV2MusicEngine} — audio-reactive beat/pulse/equalizer engine.</li>
 *   <li>{@link IosgramProfileV2Views} — Liquid Glass nav buttons, music island, action buttons, cards.</li>
 * </ul>
 *
 * <p>Gated behind {@link IosConfig#profileV2()} (key {@code profile_v2_33f}) and intercepted from
 * {@link ProfileActivity} unless {@link #EXTRA_FORCE_PROFILE_V1} is set.
 */
public class IosgramProfileV2Activity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate, SharedMediaLayout.Delegate, MainTabsActivity.TabFragmentDelegate {

    private static final Pattern ENTITY_PATTERN = Pattern.compile("(@[A-Za-z0-9_]{3,32}|#[\\p{L}0-9_]{2,64}|https?://[^\\s<>\"']+)");

    /** Setting this extra on a {@link ProfileActivity} bundle keeps the classic profile. */
    public static final String EXTRA_FORCE_PROFILE_V1 = "force_profile_v1";

    /** iOS 13.3 ProfileHeaderLayout: 120pt avatar, 54pt action circles, 26pt section cards. */
    private static final int AVATAR_DIAMETER_DP = 120;
    private static final int AVATAR_RADIUS_DP = 60;
    private static final float TITLE_EXPANDED_INSET_DP = 20.0f;
    /** ProfilePull.swift: 0.55 * d / (1 + d / 600). */
    private static final float PULL_RUBBER_BAND_DIVISOR = 600.0f;
    /** ProfilePull.swift galleryStretch: pulling past 32dp opens the fullscreen gallery. */
    private static final float GALLERY_OPEN_PULL_DP = 32.0f;
    /** ProfileScrollSnap.swift: no resting inside the suction band. */
    private static final float SNAP_REST_EPSILON_DP = 1.5f;

    // ------------------------------------------------------------------ peer
    private long userId;
    private long chatId;
    private long dialogId;
    private long topicId;
    private TLRPC.User currentUser;
    private TLRPC.Chat currentChat;
    private TLRPC.UserFull userInfo;
    private TLRPC.ChatFull chatInfo;
    private boolean myProfile;
    private boolean hasMainTabs;
    private boolean openGifts;
    private boolean openCommonChats;
    private boolean expandPhotoInitially;
    private final ArrayList<Integer> sortedUsers = new ArrayList<>();

    // ------------------------------------------------------------- header state
    private ProfileV2RootView rootView;
    private float expandProgress;
    private float scrollOffsetY;
    private float pullOffsetY;
    private ValueAnimator expandAnimator;
    private ValueAnimator pullAnimator;

    // ------------------------------------------------------------------ views
    private IosgramProfileV2Effects.HeaderBackdropView backdropView;
    private IosgramProfileV2PhotoView photoView;
    private IosgramProfileV2Effects.GiftOrbitsController giftOrbits;
    private IosgramProfileV2MusicEngine musicEngine;
    private IosgramProfileV2Views.MusicIslandCapsuleView musicIslandView;
    private IosgramProfileV2Views.BalanceCapsuleView balanceCapsuleView;
    private IosgramProfileV2Views.ActionButtonsRowView actionButtonsRow;
    private IosgramProfileV2Views.GlassNavButton backNavBtn;
    private IosgramProfileV2Views.GlassNavButton editNavBtn;
    private IosgramProfileV2Views.GlassNavButton moreNavBtn;
    private IosgramProfileV2Views.GlassNavButton storyNavBtn;
    private IosgramProfileV2Views.GlassNavButton searchNavBtn;
    private IosgramProfileV2Views.GlassNavButton doneNavBtn;
    private boolean searchNavShown;
    private LinearLayout capsulesRow;
    private LinearLayout cardsStack;
    private ImageReceiver avatarReceiver;
    private SharedMediaLayout sharedMediaLayout;
    private SharedMediaLayout.SharedMediaPreloader sharedMediaPreloader;

    // ------------------------------------------------------------------- data
    private StarsController.GiftsList profileGiftsList;
    private MessagesController.SavedMusicList savedMusicList;
    private IosgramProfileV2Effects.ProfileBackdropPalette palette;
    private int lastCardsStateHash;
    private final AvatarDrawable avatarDrawable = new AvatarDrawable();
    private final int[] sampledColors = new int[2];

    // Pinned media-tab subtitle crossfade (ProfileScreen.swift mediaCountSubtitle)
    private String pinnedMediaText = "";
    private String lastPinnedMediaText = "";
    private long pinnedTextChangedAt;

    // =====================================================================
    // Interception from the classic profile
    // =====================================================================

    /**
     * 33h-fix3: the gifts page only exists in the classic profile
     * ({@code SharedMediaLayout.giftsContainer} needs a {@link ProfileActivity}), so those opens stay there.
     */
    public static boolean shouldIntercept(ProfileActivity profileActivity) {
        Bundle arguments;
        if (profileActivity == null || !IosConfig.profileV2() || (arguments = profileActivity.getArguments()) == null) {
            return false;
        }
        if (arguments.getBoolean(EXTRA_FORCE_PROFILE_V1, false)
                || arguments.getBoolean("saved", false)
                || arguments.getBoolean("similar", false)
                || arguments.getBoolean("open_gifts", false)
                || arguments.getLong("ban_chat_id", 0L) != 0L
                || arguments.getInt("report_reaction_message_id", 0) != 0
                || arguments.getLong("topic_id", 0L) != 0L) {
            return false;
        }
        boolean hasPeer = arguments.getLong("user_id", 0L) != 0L
                || arguments.getLong("chat_id", 0L) != 0L
                || arguments.getLong("dialog_id", 0L) != 0L
                || arguments.getBoolean("my_profile", false);
        return hasPeer;
    }

    public static IosgramProfileV2Activity fromProfileActivity(ProfileActivity profileActivity) {
        Bundle arguments = profileActivity.getArguments();
        return new IosgramProfileV2Activity(arguments != null ? new Bundle(arguments) : new Bundle());
    }

    public IosgramProfileV2Activity(Bundle bundle) {
        super(bundle);
    }

    public long getDialogId() {
        return dialogId;
    }

    public long getTopicId() {
        return topicId;
    }

    public TLRPC.ChatFull getChatInfo() {
        return chatInfo;
    }

    // =====================================================================
    // Lifecycle
    // =====================================================================

    @Override
    public boolean onFragmentCreate() {
        if (arguments == null) {
            return false;
        }
        userId = arguments.getLong("user_id", 0L);
        chatId = arguments.getLong("chat_id", 0L);
        topicId = arguments.getLong("topic_id", 0L);
        myProfile = arguments.getBoolean("my_profile", false);
        hasMainTabs = arguments.getBoolean("hasMainTabs", false);
        openGifts = arguments.getBoolean("open_gifts", false);
        openCommonChats = arguments.getBoolean("open_common", false);
        expandPhotoInitially = arguments.getBoolean("expandPhoto", false);

        long clientUserId = arguments.getLong("dialog_id", 0L);
        if (userId == 0L && chatId == 0L && clientUserId != 0L) {
            if (clientUserId > 0L) {
                userId = clientUserId;
            } else {
                chatId = -clientUserId;
            }
        }
        if (myProfile && userId == 0L && chatId == 0L) {
            userId = getUserConfig().getClientUserId();
        }
        if (userId != 0L) {
            dialogId = userId;
            if (userId == getUserConfig().getClientUserId()) {
                myProfile = true;
            }
            currentUser = getMessagesController().getUser(userId);
            if (currentUser == null && myProfile) {
                currentUser = getUserConfig().getCurrentUser();
                if (currentUser != null) {
                    getMessagesController().putUser(currentUser, true);
                }
            }
            if (currentUser == null) {
                TLRPC.User userSync = getMessagesStorage().getUserSync(userId);
                if (userSync != null) {
                    currentUser = userSync;
                    getMessagesController().putUser(currentUser, true);
                }
            }
            if (currentUser == null) {
                sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
                return false;
            }
            userInfo = getMessagesController().getUserFull(userId);
            getMessagesController().loadFullUser(currentUser, classGuid, true);
        } else if (chatId != 0L) {
            dialogId = -chatId;
            currentChat = getMessagesController().getChat(chatId);
            if (currentChat == null) {
                TLRPC.Chat chatSync = getMessagesStorage().getChatSync(chatId);
                if (chatSync != null) {
                    currentChat = chatSync;
                    getMessagesController().putChat(currentChat, true);
                }
            }
            if (currentChat == null) {
                sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
                return false;
            }
            chatInfo = getMessagesController().getChatFull(chatId);
            getMessagesController().loadFullChat(chatId, classGuid, true);
        } else {
            sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
            return false;
        }

        sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
        try {
            profileGiftsList = StarsController.getInstance(currentAccount).getProfileGiftsList(dialogId);
            if (profileGiftsList != null) {
                profileGiftsList.load();
            }
        } catch (Throwable ignore) {
        }

        NotificationCenter notificationCenter = getNotificationCenter();
        notificationCenter.addObserver(this, NotificationCenter.updateInterfaces);
        notificationCenter.addObserver(this, NotificationCenter.userInfoDidLoad);
        notificationCenter.addObserver(this, NotificationCenter.chatInfoDidLoad);
        notificationCenter.addObserver(this, NotificationCenter.starUserGiftsLoaded);
        notificationCenter.addObserver(this, NotificationCenter.storiesUpdated);
        notificationCenter.addObserver(this, NotificationCenter.didReceiveNewMessages);
        NotificationCenter globalInstance = NotificationCenter.getGlobalInstance();
        globalInstance.addObserver(this, NotificationCenter.messagePlayingDidStart);
        globalInstance.addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        globalInstance.addObserver(this, NotificationCenter.messagePlayingDidReset);
        globalInstance.addObserver(this, NotificationCenter.messagePlayingProgressDidChanged);

        if (expandPhotoInitially) {
            expandProgress = 1.0f;
        }
        return true;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        cancelExpandAnimator();
        if (pullAnimator != null) {
            pullAnimator.cancel();
            pullAnimator = null;
        }
        NotificationCenter notificationCenter = getNotificationCenter();
        notificationCenter.removeObserver(this, NotificationCenter.updateInterfaces);
        notificationCenter.removeObserver(this, NotificationCenter.userInfoDidLoad);
        notificationCenter.removeObserver(this, NotificationCenter.chatInfoDidLoad);
        notificationCenter.removeObserver(this, NotificationCenter.starUserGiftsLoaded);
        notificationCenter.removeObserver(this, NotificationCenter.storiesUpdated);
        notificationCenter.removeObserver(this, NotificationCenter.didReceiveNewMessages);
        NotificationCenter globalInstance = NotificationCenter.getGlobalInstance();
        globalInstance.removeObserver(this, NotificationCenter.messagePlayingDidStart);
        globalInstance.removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        globalInstance.removeObserver(this, NotificationCenter.messagePlayingDidReset);
        globalInstance.removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        if (sharedMediaPreloader != null) {
            sharedMediaPreloader.onDestroy(this);
            sharedMediaPreloader = null;
        }
        if (sharedMediaLayout != null) {
            sharedMediaLayout.onDestroy();
            sharedMediaLayout = null;
        }
        if (giftOrbits != null) {
            giftOrbits.onDetached();
        }
        if (musicEngine != null) {
            musicEngine.onDetached();
        }
        if (photoView != null) {
            photoView.onDestroy();
        }
        if (avatarReceiver != null) {
            avatarReceiver.onDetachedFromWindow();
        }
    }

    @Override
    public ActionBar createActionBar(Context context) {
        ActionBar actionBar = super.createActionBar(context);
        actionBar.setAddToContainer(false);
        return actionBar;
    }

    @Override
    public View createView(Context context) {
        hasOwnBackground = true;
        if (actionBar == null) {
            actionBar = createActionBar(context);
        }
        if (actionBar != null) {
            actionBar.setAddToContainer(false);
        }
        if (sharedMediaPreloader == null) {
            sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
        }
        if (currentUser == null && userId != 0L) {
            currentUser = getMessagesController().getUser(userId);
            if (currentUser == null && myProfile) {
                currentUser = getUserConfig().getCurrentUser();
            }
        }
        if (currentChat == null && chatId != 0L) {
            currentChat = getMessagesController().getChat(chatId);
        }

        rootView = new ProfileV2RootView(context);
        fragmentView = rootView;

        // 1. Backdrop: gradient + 5-ring seeded pattern + club light
        backdropView = new IosgramProfileV2Effects.HeaderBackdropView(context, currentAccount);
        rootView.addView(backdropView, LayoutHelper.createFrame(-1, -1.0f));

        // 2. 3D Liquid Glass gift orbits
        giftOrbits = new IosgramProfileV2Effects.GiftOrbitsController(rootView, currentAccount);
        giftOrbits.setOnGiftTapListener(gift -> {
            if (getContext() == null) {
                return;
            }
            new StarGiftSheet(getContext(), currentAccount, dialogId, resourceProvider)
                    .set(gift, profileGiftsList)
                    .show();
        });
        backdropView.setGiftOrbits(giftOrbits);

        // 3. Multi-photo / video square photo with 120dp mirrored blurred tail
        photoView = new IosgramProfileV2PhotoView(context, new IosgramProfileV2PhotoView.Delegate() {
            @Override
            public void onCenterTapOpenFullscreen(int realPosition) {
                openAvatarGallery();
            }

            @Override
            public void onPhotoPageChanged(int realPosition, int totalCount) {
                if (rootView != null) {
                    rootView.invalidate();
                }
            }

            @Override
            public void onPhotoColorsSampled(int centerColor, int edgeColor, float topLightness) {
                sampledColors[0] = centerColor;
                sampledColors[1] = edgeColor;
                updateGlassAppearance();
            }
        });
        rootView.addView(photoView, LayoutHelper.createFrame(-1, -1.0f));

        // 4. Collapsed circular avatar receiver (also the story-viewer transition anchor)
        avatarReceiver = new ImageReceiver(rootView);
        avatarReceiver.setRoundRadius(AndroidUtilities.dp(AVATAR_RADIUS_DP));

        // 5. Audio-reactive music engine + Liquid Glass music island
        musicEngine = new IosgramProfileV2MusicEngine(new IosgramProfileV2MusicEngine.Listener() {
            @Override
            public void onMusicEngineFrame(IosgramProfileV2MusicEngine engine) {
                if (musicIslandView != null) {
                    musicIslandView.invalidate();
                }
                if (backdropView != null) {
                    backdropView.setMusicClubState(engine.getNight(), engine.getBass(), engine.getBeat());
                }
                if (giftOrbits != null && giftOrbits.hasActiveOrbits() && rootView != null) {
                    rootView.invalidate();
                }
            }

            @Override
            public void onMusicTrackChanged(MessageObject track, int trackIndex, int totalCount, boolean playing) {
                if (musicIslandView != null) {
                    musicIslandView.setTrackState(
                            IosgramProfileV2MusicEngine.formatTrackLabel(track),
                            playing,
                            musicEngine != null ? musicEngine.getProgress() : 0.0f);
                }
            }
        });

        capsulesRow = new LinearLayout(context);
        capsulesRow.setOrientation(LinearLayout.HORIZONTAL);
        capsulesRow.setGravity(Gravity.CENTER);
        capsulesRow.setClipChildren(false);
        capsulesRow.setClipToPadding(false);

        musicIslandView = new IosgramProfileV2Views.MusicIslandCapsuleView(context);
        musicIslandView.setMusicEngine(musicEngine);
        musicIslandView.setListener(new IosgramProfileV2Views.MusicIslandCapsuleView.Listener() {
            @Override
            public void onTapTogglePlay() {
                if (musicEngine != null) {
                    musicEngine.togglePlayback();
                }
            }

            @Override
            public void onLongPressOpenPlaylist() {
                // Telegram-iOS d6a9f8061: long-press opens the Saved Music playlist sheet, never autoplay.
                openProfileMusicPlaylist();
            }

            @Override
            public void onScrubTo(float fraction) {
                if (musicEngine != null) {
                    musicEngine.seekToFraction(fraction);
                }
            }
        });
        capsulesRow.addView(musicIslandView, LayoutHelper.createLinear(-2, 24));

        balanceCapsuleView = new IosgramProfileV2Views.BalanceCapsuleView(context);
        balanceCapsuleView.setOnClickListener(v -> presentFragment(new StarsIntroActivity()));
        capsulesRow.addView(balanceCapsuleView, LayoutHelper.createLinear(-2, -2, 8.0f, 0.0f, 0.0f, 0.0f));
        rootView.addView(capsulesRow, LayoutHelper.createFrame(-1, 24, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 0, 0, 0));

        // 6. 54dp Liquid Glass action buttons row
        actionButtonsRow = new IosgramProfileV2Views.ActionButtonsRowView(context);
        actionButtonsRow.setGiftGlintSource(giftOrbits, rootView);
        rootView.addView(actionButtonsRow, LayoutHelper.createFrame(-1, 76));

        // 7. Info / action cards stack
        cardsStack = new LinearLayout(context);
        cardsStack.setOrientation(LinearLayout.VERTICAL);
        cardsStack.setClipChildren(false);
        cardsStack.setClipToPadding(false);
        cardsStack.setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), AndroidUtilities.dp(20.0f));
        rootView.addView(cardsStack, LayoutHelper.createFrame(-1, -2));

        // 8. Shared media (or the common-groups tab directly)
        int initialTab = openCommonChats ? SharedMediaLayout.TAB_COMMON_GROUPS : (openGifts ? SharedMediaLayout.TAB_GIFTS : -1);
        int commonChats = userInfo != null ? userInfo.common_chats_count : 0;
        sharedMediaLayout = new SharedMediaLayout(context, dialogId, sharedMediaPreloader, commonChats, sortedUsers, chatInfo, userInfo, initialTab, -1, this, this, 1, resourceProvider) {
            @Override
            public boolean addActionButtons() {
                return false;
            }

            @Override
            public boolean isSelf() {
                return myProfile;
            }

            @Override
            protected boolean isStoriesView() {
                return myProfile;
            }

            @Override
            protected void onSelectedTabChanged() {
                updateSelectedMediaTabText();
            }
        };
        rootView.addView(sharedMediaLayout, LayoutHelper.createFrame(-1, -1));

        // 9. Top Liquid Glass navigation buttons
        backNavBtn = new IosgramProfileV2Views.GlassNavButton(context);
        backNavBtn.setIcon(R.drawable.ios_chat_context_menu_back);
        backNavBtn.setContentDescription(IosgramConfig.t("Назад", "Back"));
        backNavBtn.setOnClickListener(v -> {
            if (expandProgress > 0.5f) {
                animateExpandTo(0.0f);
            } else if (hasMainTabs && myProfile) {
                openPeerQrSheet();
            } else {
                finishFragment();
            }
        });
        rootView.addView(backNavBtn, LayoutHelper.createFrame(-2, 44, Gravity.LEFT | Gravity.TOP, 16, 0, 0, 0));

        editNavBtn = new IosgramProfileV2Views.GlassNavButton(context);
        editNavBtn.setLabel(IosgramConfig.t("Изменить", "Edit"), true);
        editNavBtn.setOnClickListener(v -> openEditScreen());
        rootView.addView(editNavBtn, LayoutHelper.createFrame(-2, 44, Gravity.RIGHT | Gravity.TOP, 0, 0, 16, 0));

        moreNavBtn = new IosgramProfileV2Views.GlassNavButton(context);
        moreNavBtn.setIcon(R.drawable.ios_chat_context_menu_more);
        moreNavBtn.setContentDescription(IosgramConfig.t("Ещё", "More"));
        moreNavBtn.setOnClickListener(v -> showMoreMenu(moreNavBtn));
        rootView.addView(moreNavBtn, LayoutHelper.createFrame(44, 44, Gravity.RIGHT | Gravity.TOP, 0, 0, 16, 0));

        storyNavBtn = new IosgramProfileV2Views.GlassNavButton(context);
        storyNavBtn.setIcon(R.drawable.ios_avatar_repoststoryicon);
        storyNavBtn.setContentDescription(IosgramConfig.t("Опубликовать историю", "Post Story"));
        storyNavBtn.setOnClickListener(v -> openStoryRecorder());
        rootView.addView(storyNavBtn, LayoutHelper.createFrame(44, 44, Gravity.RIGHT | Gravity.TOP, 0, 0, 16, 0));

        searchNavBtn = new IosgramProfileV2Views.GlassNavButton(context);
        searchNavBtn.setIcon(R.drawable.ios_chat_context_menu_search);
        searchNavBtn.setContentDescription(IosgramConfig.t("Поиск", "Search"));
        searchNavBtn.setOnClickListener(v -> openChatSearch());
        searchNavBtn.setAlpha(0.0f);
        rootView.addView(searchNavBtn, LayoutHelper.createFrame(44, 44, Gravity.RIGHT | Gravity.TOP, 0, 0, 16, 0));

        doneNavBtn = new IosgramProfileV2Views.GlassNavButton(context);
        doneNavBtn.setLabel(IosgramConfig.t("Готово", "Done"), true);
        doneNavBtn.setOnClickListener(v -> {
            if (sharedMediaLayout != null) {
                sharedMediaLayout.saveAndStopAlbumsReorder();
            }
        });
        doneNavBtn.setVisibility(View.GONE);
        rootView.addView(doneNavBtn, LayoutHelper.createFrame(-2, 44, Gravity.RIGHT | Gravity.TOP, 0, 0, 16, 0));

        refreshAll(true);
        return rootView;
    }

    @Override
    public void onPause() {
        if (backdropView != null) {
            backdropView.setClubActive(false);
        }
        super.onPause();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (sharedMediaLayout != null) {
            sharedMediaLayout.updateAdapters();
        }
        refreshAll(false);
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        // iOS Profile V2: the expanded / gallery sheet closes first, then the fragment itself
        if (expandProgress > 0.01f) {
            animateExpandTo(0.0f);
            return false;
        }
        return super.onBackPressed(invoked);
    }

    // =====================================================================
    // Binding
    // =====================================================================

    private void refreshAll(boolean force) {
        if (rootView == null) {
            return;
        }
        if (userId != 0L) {
            TLRPC.User user = getMessagesController().getUser(userId);
            if (user != null) {
                currentUser = user;
            }
            TLRPC.UserFull userFull = getMessagesController().getUserFull(userId);
            if (userFull != null) {
                userInfo = userFull;
            }
        } else if (chatId != 0L) {
            TLRPC.Chat chat = getMessagesController().getChat(chatId);
            if (chat != null) {
                currentChat = chat;
            }
            TLRPC.ChatFull chatFull = getMessagesController().getChatFull(chatId);
            if (chatFull != null) {
                chatInfo = chatFull;
            }
        }
        bindBackdropAndPhoto(force);
        bindCapsules();
        bindNavAndActionButtons();
        bindCards(force);
        bindGifts();
        updateGlassAppearance();
        rootView.requestLayout();
        rootView.invalidate();
    }

    private void bindBackdropAndPhoto(boolean force) {
        if (backdropView == null) {
            return;
        }
        boolean isDark = Theme.isCurrentThemeDark();
        IosgramProfileV2Effects.ProfileBackdropPalette next = IosgramProfileV2Effects.resolvePeerPalette(
                currentAccount, currentUser, currentChat, profileGiftsList, isDark);
        if (next == null) {
            return;
        }
        palette = next;
        int pageBg = IosColors.systemGroupedBackground(isDark);
        backdropView.setPaletteAnimated(next, pageBg, !force && backdropView.isAttachedToWindow());
        if (musicEngine != null) {
            musicEngine.setHasColorBackdrop(next.hasColorBackdrop);
        }

        // Photo host: multi-photo gallery + stand-in avatar underlay + reflection tail
        if (photoView != null) {
            photoView.bindPeer(dialogId, actionBar, classGuid, chatInfo);
            ImageLocation big = null;
            ImageLocation small = null;
            Object parent = null;
            if (currentUser != null) {
                avatarDrawable.setInfo(currentAccount, currentUser);
                big = ImageLocation.getForUserOrChat(currentUser, ImageLocation.TYPE_BIG);
                small = ImageLocation.getForUserOrChat(currentUser, ImageLocation.TYPE_SMALL);
                parent = currentUser;
            } else if (currentChat != null) {
                avatarDrawable.setInfo(currentAccount, currentChat);
                big = ImageLocation.getForUserOrChat(currentChat, ImageLocation.TYPE_BIG);
                small = ImageLocation.getForUserOrChat(currentChat, ImageLocation.TYPE_SMALL);
                parent = currentChat;
            }
            photoView.initAvatarLocations(big, small, parent, avatarDrawable, force);
        }

        // Collapsed circular avatar receiver (suction morph target + story viewer anchor)
        if (avatarReceiver != null) {
            if (currentUser != null) {
                avatarDrawable.setInfo(currentAccount, currentUser);
            } else if (currentChat != null) {
                avatarDrawable.setInfo(currentAccount, currentChat);
            }
            boolean round = currentChat == null || !ChatObject.isForum(currentChat);
            avatarReceiver.setRoundRadius(round ? AndroidUtilities.dp(AVATAR_RADIUS_DP) : AndroidUtilities.dp(30.0f));
            if (currentUser != null) {
                avatarReceiver.setForUserOrChat(currentUser, avatarDrawable, null, true, 0, false);
            } else if (currentChat != null) {
                avatarReceiver.setForUserOrChat(currentChat, avatarDrawable, null, true, 0, false);
            }
        }
    }

    private void bindCapsules() {
        if (capsulesRow == null || musicIslandView == null || balanceCapsuleView == null) {
            return;
        }
        ensureSavedMusicLoaded();
        boolean hasMusic = savedMusicList != null && savedMusicList.list != null && !savedMusicList.list.isEmpty();
        musicIslandView.setVisibility(hasMusic ? View.VISIBLE : View.GONE);
        if (hasMusic && musicEngine != null) {
            musicEngine.setSavedMusicList(savedMusicList);
        }

        boolean hasBalance = false;
        if (myProfile) {
            try {
                StarsController starsController = StarsController.getInstance(currentAccount);
                TL_stars.StarsAmount balance = (starsController == null || !starsController.balanceAvailable()) ? null : starsController.getBalance();
                if (balance != null && balance.amount > 0) {
                    balanceCapsuleView.setBalanceText(
                            LocaleController.formatNumber(balance.amount, ' '),
                            IosgramConfig.t("Stars", "Stars"),
                            Theme.isCurrentThemeDark());
                    hasBalance = true;
                }
            } catch (Throwable ignore) {
            }
        }
        balanceCapsuleView.setVisibility(hasBalance ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) balanceCapsuleView.getLayoutParams();
        if (lp != null) {
            lp.leftMargin = (hasMusic && hasBalance) ? AndroidUtilities.dp(8.0f) : 0;
        }
        capsulesRow.setVisibility((hasMusic || hasBalance) ? View.VISIBLE : View.GONE);
    }

    private void bindGifts() {
        if (giftOrbits != null) {
            giftOrbits.bindGifts(profileGiftsList);
        }
        boolean noGifts = profileGiftsList == null || profileGiftsList.gifts == null || profileGiftsList.gifts.isEmpty();
        if (backdropView != null) {
            boolean club = isDiscoForced() || (musicEngine != null && musicEngine.isPlaying());
            backdropView.setClubActive(club);
            if (club) {
                backdropView.setMusicClubState(musicEngine != null ? musicEngine.getNight() : 0.0f,
                        musicEngine != null ? musicEngine.getBass() : 0.0f,
                        musicEngine != null ? musicEngine.getBeat() : 0.0f);
            }
        }
        if (rootView != null) {
            rootView.setHasGifts(!noGifts);
        }
    }

    private void updateGlassAppearance() {
        boolean isDark = Theme.isCurrentThemeDark();
        float presence = 0.0f;
        if (palette != null && palette.hasColorBackdrop) {
            presence = 1.0f;
        }
        boolean overLight = photoView != null && photoView.getCurrentTopLightness() > 0.72f && expandProgress > 0.5f;
        int fill = palette != null ? palette.buttonFillColor : 0;

        if (backNavBtn != null) {
            backNavBtn.setGlassAppearance(isDark, Math.max(presence, expandProgress * 0.85f), overLight, fill);
        }
        if (editNavBtn != null) {
            editNavBtn.setGlassAppearance(isDark, Math.max(presence, expandProgress * 0.85f), overLight, fill);
        }
        if (moreNavBtn != null) {
            moreNavBtn.setGlassAppearance(isDark, Math.max(presence, expandProgress * 0.85f), overLight, fill);
        }
        if (storyNavBtn != null) {
            storyNavBtn.setGlassAppearance(isDark, Math.max(presence, expandProgress * 0.85f), overLight, fill);
        }
        if (searchNavBtn != null) {
            searchNavBtn.setGlassAppearance(isDark, Math.max(presence, expandProgress * 0.85f), overLight, fill);
        }
        if (doneNavBtn != null) {
            doneNavBtn.setGlassAppearance(isDark, Math.max(presence, expandProgress * 0.85f), overLight, fill);
        }
        if (musicIslandView != null) {
            musicIslandView.setAppearance(isDark, presence, fill);
        }
        if (actionButtonsRow != null) {
            actionButtonsRow.updateAppearance(isDark, Math.max(presence, expandProgress * 0.85f), fill);
        }
    }

    private void bindNavAndActionButtons() {
        if (actionButtonsRow == null) {
            return;
        }
        boolean canEditChat = currentChat != null && ChatObject.canChangeChatInfo(currentChat);
        boolean isContact = currentUser != null && !myProfile && currentUser.contact;
        boolean showEdit = myProfile || canEditChat || isContact;

        editNavBtn.setVisibility(showEdit ? View.VISIBLE : View.GONE);
        moreNavBtn.setVisibility((myProfile || !showEdit) ? View.VISIBLE : View.GONE);
        storyNavBtn.setVisibility(myProfile && !hasMainTabs ? View.VISIBLE : View.GONE);
        if (!myProfile) {
            searchNavBtn.setVisibility(View.VISIBLE);
        }

        boolean muted = getMessagesController().isDialogMuted(dialogId, topicId);
        int muteIcon = muted ? R.drawable.ios_peer_info_buttonunmute : R.drawable.ios_peer_info_buttonmute;
        String muteLabel = muted
                ? IosgramConfig.t("вкл. звук", "unmute")
                : IosgramConfig.t("звук", "mute");

        ArrayList<IosgramProfileV2Views.ActionSpec> specs = new ArrayList<>(5);
        if (myProfile) {
            specs.add(new IosgramProfileV2Views.ActionSpec(
                    "photo", R.drawable.ios_peer_info_suggestavatar, IosgramConfig.t("фото", "set photo"),
                    this::openAvatarGallery, null));
            specs.add(new IosgramProfileV2Views.ActionSpec(
                    "appearance", R.drawable.ios_peer_info_wearicon, IosgramConfig.t("оформление", "appearance"),
                    () -> presentFragment(new PeerColorActivity(0L)), null));
            if (hasMainTabs) {
                specs.add(new IosgramProfileV2Views.ActionSpec(
                        "settings", R.drawable.ios_peer_info_botsettings, IosgramConfig.t("настройки", "settings"),
                        () -> presentFragment(new SettingsActivity()), null));
            }
            specs.add(new IosgramProfileV2Views.ActionSpec(
                    "more", R.drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"),
                    () -> showMoreMenu(actionButtonsRow), null));
        } else if (currentUser != null) {
            if (currentUser.bot) {
                specs.add(new IosgramProfileV2Views.ActionSpec(
                        "message", R.drawable.ios_peer_info_buttonmessage, IosgramConfig.t("написать", "message"),
                        this::openChatWithPeer, null));
                specs.add(new IosgramProfileV2Views.ActionSpec(
                        "mute", muteIcon, muteLabel,
                        () -> toggleOrShowMuteMenu(actionButtonsRow, false),
                        () -> toggleOrShowMuteMenu(actionButtonsRow, true)));
                specs.add(new IosgramProfileV2Views.ActionSpec(
                        "search", R.drawable.ios_peer_info_buttonsearch, IosgramConfig.t("поиск", "search"),
                        this::openChatSearch, null));
                specs.add(new IosgramProfileV2Views.ActionSpec(
                        "more", R.drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"),
                        () -> showMoreMenu(actionButtonsRow), null));
            } else {
                specs.add(new IosgramProfileV2Views.ActionSpec(
                        "message", R.drawable.ios_peer_info_buttonmessage, IosgramConfig.t("написать", "message"),
                        this::openChatWithPeer, null));
                boolean callsAllowed = userInfo == null || userInfo.phone_calls_available;
                if (callsAllowed) {
                    specs.add(new IosgramProfileV2Views.ActionSpec(
                            "call", R.drawable.ios_peer_info_buttoncall, IosgramConfig.t("звонок", "call"),
                            () -> startPeerCall(false), null));
                    if (userInfo == null || userInfo.video_calls_available) {
                        specs.add(new IosgramProfileV2Views.ActionSpec(
                                "video", R.drawable.ios_peer_info_buttonvideo, IosgramConfig.t("видео", "video"),
                                () -> startPeerCall(true), null));
                    }
                }
                specs.add(new IosgramProfileV2Views.ActionSpec(
                        "mute", muteIcon, muteLabel,
                        () -> toggleOrShowMuteMenu(actionButtonsRow, false),
                        () -> toggleOrShowMuteMenu(actionButtonsRow, true)));
                specs.add(new IosgramProfileV2Views.ActionSpec(
                        "more", R.drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"),
                        () -> showMoreMenu(actionButtonsRow), null));
            }
        } else if (currentChat != null) {
            boolean isChannel = ChatObject.isChannel(currentChat) && !currentChat.megagroup;
            if (!isChannel) {
                specs.add(new IosgramProfileV2Views.ActionSpec(
                        "message", R.drawable.ios_peer_info_buttonmessage, IosgramConfig.t("чат", "message"),
                        this::openChatWithPeer, null));
            }
            specs.add(new IosgramProfileV2Views.ActionSpec(
                    "mute", muteIcon, muteLabel,
                    () -> toggleOrShowMuteMenu(actionButtonsRow, false),
                    () -> toggleOrShowMuteMenu(actionButtonsRow, true)));
            if (isChannel && chatInfo != null && chatInfo.linked_chat_id != 0L) {
                specs.add(new IosgramProfileV2Views.ActionSpec(
                        "discuss", R.drawable.ios_peer_info_buttonmessage, IosgramConfig.t("чат", "discuss"),
                        () -> {
                            Bundle bundle = new Bundle();
                            bundle.putLong("chat_id", chatInfo.linked_chat_id);
                            presentFragment(new ChatActivity(bundle));
                        }, null));
            }
            if (currentChat.call_active || ChatObject.canManageCalls(currentChat)) {
                specs.add(new IosgramProfileV2Views.ActionSpec(
                        "voice", R.drawable.ios_peer_info_buttonvoicechat,
                        isChannel ? IosgramConfig.t("эфир", "stream") : IosgramConfig.t("видеочат", "voice"),
                        this::startOrJoinGroupCall, null));
            } else {
                specs.add(new IosgramProfileV2Views.ActionSpec(
                        "search", R.drawable.ios_peer_info_buttonsearch, IosgramConfig.t("поиск", "search"),
                        this::openChatSearch, null));
            }
            specs.add(new IosgramProfileV2Views.ActionSpec(
                    "more", R.drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"),
                    () -> showMoreMenu(actionButtonsRow), null));
        }
        actionButtonsRow.setVisibility(specs.isEmpty() ? View.GONE : View.VISIBLE);
        actionButtonsRow.setActions(specs);
        updateGlassAppearance();
    }

    // =====================================================================
    // Cards
    // =====================================================================

    private int computeCardsHash() {
        int userHash = currentUser != null ? (int) currentUser.id : 0;
        int chatHash = currentChat != null ? (int) currentChat.id : 0;
        int aboutHash = 1;
        if (userInfo != null) {
            aboutHash = TextUtils.isEmpty(userInfo.about) ? 1 : userInfo.about.hashCode();
        } else if (chatInfo != null) {
            aboutHash = TextUtils.isEmpty(chatInfo.about) ? 1 : chatInfo.about.hashCode();
        }
        int channelHash = userInfo != null ? (int) userInfo.personal_channel_id : 0;
        int birthdayHash = (userInfo != null && userInfo.birthday != null)
                ? userInfo.birthday.day + (userInfo.birthday.month << 5) : 0;
        int blockedHash = (userInfo != null && userInfo.blocked) ? 1 : 0;
        int participantsHash = chatInfo != null
                ? chatInfo.participants_count + chatInfo.admins_count * 7 : 0;
        int starsHash = userInfo != null && userInfo.stars_rating != null ? userInfo.stars_rating.hashCode() : 0;
        int verifyHash = 0;
        if (userInfo != null && userInfo.bot_verification != null) {
            verifyHash = (int) userInfo.bot_verification.icon;
        }
        int hash = 527;
        hash = hash * 31 + userHash;
        hash = hash * 31 + chatHash;
        hash = hash * 31 + aboutHash;
        hash = hash * 31 + channelHash;
        hash = hash * 31 + birthdayHash;
        hash = hash * 31 + blockedHash;
        hash = hash * 31 + participantsHash;
        hash = hash * 31 + starsHash;
        hash = hash * 31 + verifyHash;
        hash = hash * 31 + (Theme.isCurrentThemeDark() ? 1 : 0);
        hash = hash * 31 + (myProfile ? 1 : 0);
        return hash;
    }

    private void bindCards(boolean force) {
        if (cardsStack == null || getContext() == null) {
            return;
        }
        int hash = computeCardsHash();
        if (!force && hash == lastCardsStateHash) {
            return;
        }
        lastCardsStateHash = hash;
        Context context = getContext();
        boolean isDark = Theme.isCurrentThemeDark();
        boolean overColor = palette != null && palette.hasColorBackdrop;
        cardsStack.removeAllViews();

        // 1. Personal channel preview (ProfilePersonalChannelComponent.swift)
        if (userInfo != null && userInfo.personal_channel_id != 0L) {
            TLRPC.Chat channel = getMessagesController().getChat(userInfo.personal_channel_id);
            if (channel == null) {
                getMessagesController().loadFullChat(userInfo.personal_channel_id, classGuid, true);
            } else {
                MessageObject preview = null;
                ArrayList<MessageObject> dialogMessages = getMessagesController().dialogMessage.get(-userInfo.personal_channel_id);
                if (dialogMessages != null && !dialogMessages.isEmpty()) {
                    preview = dialogMessages.get(0);
                } else if (userInfo.personal_channel_message != 0) {
                    loadPersonalChannelMessage(channel, userInfo.personal_channel_message);
                }
                IosgramProfileV2Views.PersonalChannelSectionView section = new IosgramProfileV2Views.PersonalChannelSectionView(context, isDark);
                section.bind(currentAccount, channel, preview, isDark, overColor, () -> {
                    Bundle bundle = new Bundle();
                    bundle.putLong("chat_id", channel.id);
                    presentFragment(new ChatActivity(bundle));
                });
                cardsStack.addView(section, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 16.0f));
            }
        }

        // 2. Stacked info fields card (mobile / username / bio / birthday / business / age)
        IosgramProfileV2Views.RoundedSectionCard infoCard = new IosgramProfileV2Views.RoundedSectionCard(context, isDark);
        int infoRows = 0;

        if (currentUser != null && !TextUtils.isEmpty(currentUser.phone)) {
            boolean anonymous = currentUser.phone.startsWith("888");
            String caption = anonymous
                    ? LocaleController.getString(R.string.AnonymousNumber)
                    : LocaleController.getString(R.string.PhoneMobile);
            String value = PhoneFormat.getInstance().format("+" + currentUser.phone);
            IosgramProfileV2Views.InfoFieldRowView phoneRow = new IosgramProfileV2Views.InfoFieldRowView(context, isDark);
            phoneRow.bind(caption, value, null, true, isDark, 0, null);
            phoneRow.setOnClickListener(v -> showPhoneOptionsPopup(phoneRow, currentUser.phone, anonymous));
            phoneRow.setOnLongClickListener(v -> {
                showPhoneOptionsPopup(phoneRow, currentUser.phone, anonymous);
                return true;
            });
            infoCard.addView(phoneRow, LayoutHelper.createLinear(-1, -2));
            infoRows++;
        }

        String publicUsername = currentUser != null
                ? UserObject.getPublicUsername(currentUser)
                : (currentChat != null ? ChatObject.getPublicUsername(currentChat) : null);
        if (!TextUtils.isEmpty(publicUsername)) {
            StringBuilder value = new StringBuilder("@").append(publicUsername);
            ArrayList<TLRPC.TL_username> usernames = currentUser != null ? currentUser.usernames : (currentChat != null ? currentChat.usernames : null);
            if (usernames != null && usernames.size() > 1) {
                ArrayList<String> also = new ArrayList<>();
                for (int i = 0; i < usernames.size(); i++) {
                    TLRPC.TL_username u = usernames.get(i);
                    if (u != null && u.active && !TextUtils.isEmpty(u.username) && !u.username.equalsIgnoreCase(publicUsername)) {
                        also.add("@" + u.username);
                    }
                }
                if (!also.isEmpty()) {
                    value.append("\n").append(IosgramConfig.t("также ", "also ")).append(TextUtils.join(", ", also));
                }
            }
            IosgramProfileV2Views.InfoFieldRowView usernameRow = new IosgramProfileV2Views.InfoFieldRowView(context, isDark);
            usernameRow.bind(LocaleController.getString(R.string.Username), value.toString(), null, true, isDark,
                    R.drawable.ios_settings_qricon, this::openPeerQrSheet);
            usernameRow.setOnClickListener(v -> showUsernamePopup(usernameRow, publicUsername));
            usernameRow.setOnLongClickListener(v -> {
                copyToClipboard("@" + publicUsername);
                return true;
            });
            infoCard.addView(usernameRow, LayoutHelper.createLinear(-1, -2));
            infoRows++;
        } else if (currentChat != null && chatInfo != null && chatInfo.exported_invite != null
                && !TextUtils.isEmpty(chatInfo.exported_invite.link)) {
            String link = chatInfo.exported_invite.link;
            IosgramProfileV2Views.InfoFieldRowView linkRow = new IosgramProfileV2Views.InfoFieldRowView(context, isDark);
            linkRow.bind(LocaleController.getString(R.string.InviteLink), link.replaceFirst("^https?://", ""), null, true, isDark,
                    R.drawable.ios_settings_qricon, () -> showQrForLink(currentChat.title, link));
            linkRow.setOnClickListener(v -> copyToClipboard(link));
            infoCard.addView(linkRow, LayoutHelper.createLinear(-1, -2));
            infoRows++;
        }

        String about = userInfo != null ? userInfo.about : (chatInfo != null ? chatInfo.about : null);
        if (!TextUtils.isEmpty(about)) {
            String caption = (currentUser != null && !currentUser.bot)
                    ? LocaleController.getString(R.string.UserBio)
                    : LocaleController.getString(R.string.DescriptionPlaceholder);
            IosgramProfileV2Views.InfoFieldRowView bioRow = new IosgramProfileV2Views.InfoFieldRowView(context, isDark);
            bioRow.bind(caption, buildClickableEntities(about), null, false, isDark, 0, null);
            bioRow.setOnLongClickListener(v -> {
                copyToClipboard(about);
                return true;
            });
            infoCard.addView(bioRow, LayoutHelper.createLinear(-1, -2));
            infoRows++;
        }

        if (userInfo != null && userInfo.birthday != null) {
            String birthday = formatBirthdayString(userInfo.birthday);
            if (!TextUtils.isEmpty(birthday)) {
                IosgramProfileV2Views.InfoFieldRowView birthdayRow = new IosgramProfileV2Views.InfoFieldRowView(context, isDark);
                birthdayRow.bind(LocaleController.getString(R.string.ProfileBirthday), birthday, null, false, isDark,
                        myProfile ? 0 : R.drawable.msg_gift_premium,
                        myProfile ? null : this::openSendGiftSheet);
                birthdayRow.setOnLongClickListener(v -> {
                    copyToClipboard(birthday);
                    return true;
                });
                infoCard.addView(birthdayRow, LayoutHelper.createLinear(-1, -2));
                infoRows++;
            }
        }

        if (userInfo != null && userInfo.business_work_hours != null) {
            org.telegram.ui.Business.ProfileHoursCell hoursCell =
                    new org.telegram.ui.Business.ProfileHoursCell(context, resourceProvider);
            hoursCell.set(userInfo.business_work_hours, false, true, false);
            infoCard.addView(hoursCell, LayoutHelper.createLinear(-1, -2));
            infoRows++;
        }

        if (userInfo != null && userInfo.business_location != null && !TextUtils.isEmpty(userInfo.business_location.address)) {
            org.telegram.ui.Business.ProfileLocationCell locationCell =
                    new org.telegram.ui.Business.ProfileLocationCell(context, resourceProvider);
            locationCell.set(userInfo.business_location, false);
            locationCell.setOnClickListener(v -> openGeoLocation(userInfo.business_location.address, userInfo.business_location.geo_point));
            infoCard.addView(locationCell, LayoutHelper.createLinear(-1, -2));
            infoRows++;
        }

        if (currentUser != null && IosgramAccountAge.enabled()) {
            String age = IosgramAccountAge.value(currentUser.id);
            if (!TextUtils.isEmpty(age)) {
                IosgramProfileV2Views.InfoFieldRowView ageRow = new IosgramProfileV2Views.InfoFieldRowView(context, isDark);
                ageRow.bind(IosgramConfig.t("Дата регистрации", "Registered"), age, null, false, isDark, 0, null);
                ageRow.setOnLongClickListener(v -> {
                    copyToClipboard(age);
                    return true;
                });
                infoCard.addView(ageRow, LayoutHelper.createLinear(-1, -2));
                infoRows++;
            }
        } else if (currentUser == null && IosgramAccountAge.enabled()) {
            String id = String.valueOf(dialogId);
            IosgramProfileV2Views.InfoFieldRowView idRow = new IosgramProfileV2Views.InfoFieldRowView(context, isDark);
            idRow.bind("ID", id, null, false, isDark, 0, null);
            idRow.setOnClickListener(v -> copyToClipboard(id));
            infoCard.addView(idRow, LayoutHelper.createLinear(-1, -2));
            infoRows++;
        }

        if (infoRows > 0) {
            cardsStack.addView(infoCard, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 12.0f));
        }

        // 3. Actions card (never on my own profile — ProfileActionsComponent.swift)
        if (!myProfile) {
            IosgramProfileV2Views.RoundedSectionCard actionsCard = new IosgramProfileV2Views.RoundedSectionCard(context, isDark);
            int actionRows = 0;
            if (currentUser != null) {
                if (!currentUser.bot) {
                    actionRows += addActionRow(actionsCard, R.drawable.msg_gift_premium,
                            LocaleController.getString(R.string.ProfileSendAGift), null, false, false, false,
                            this::openSendGiftSheet);
                    if (currentUser.contact) {
                        actionRows += addActionRow(actionsCard, R.drawable.msg_share,
                                LocaleController.getString(R.string.ShareContact), null, false, false, false,
                                this::sharePeer);
                    } else {
                        actionRows += addActionRow(actionsCard, R.drawable.msg_addcontact,
                                LocaleController.getString(R.string.AddContact), null, false, false, false,
                                this::openEditScreen);
                    }
                    actionRows += addActionRow(actionsCard, R.drawable.msg_secret,
                            LocaleController.getString(R.string.StartEncryptedChat), null, false, false, false,
                            this::confirmStartSecretChat);
                } else {
                    if (currentUser.bot_can_edit) {
                        actionRows += addActionRow(actionsCard, R.drawable.msg_edit,
                                IosgramConfig.t("Настройки бота", "Edit Bot"), null, false, false, false,
                                this::openChatWithPeer);
                    }
                    actionRows += addActionRow(actionsCard, R.drawable.msg_addbot,
                            IosgramConfig.t("Добавить в группу", "Add to Group"), null, false, false, false,
                            this::inviteBotToGroup);
                    actionRows += addActionRow(actionsCard, R.drawable.msg_share,
                            LocaleController.getString(R.string.BotShare), null, false, false, false,
                            this::sharePeer);
                }
                boolean blocked = userInfo != null && userInfo.blocked;
                String blockTitle;
                if (blocked) {
                    blockTitle = LocaleController.getString(R.string.Unblock);
                } else if (currentUser.bot) {
                    blockTitle = IosgramConfig.t("Остановить бота", "Stop Bot");
                } else {
                    blockTitle = LocaleController.getString(R.string.BlockContact);
                }
                actionRows += addActionRow(actionsCard, R.drawable.msg_block, blockTitle, null, blocked, !blocked, false,
                        this::toggleBlockPeer);
            } else if (currentChat != null) {
                boolean isChannel = ChatObject.isChannel(currentChat) && !currentChat.megagroup;
                if (ChatObject.canChangeChatInfo(currentChat)) {
                    actionRows += addActionRow(actionsCard, R.drawable.msg_settings_old,
                            isChannel
                                    ? IosgramConfig.t("Управление каналом", "Channel Settings")
                                    : IosgramConfig.t("Управление группой", "Group Settings"),
                            null, false, false, true, this::openEditScreen);
                }
                if (chatInfo != null) {
                    boolean canViewParticipants = chatInfo.can_view_participants
                            || currentChat.creator
                            || currentChat.admin_rights != null;
                    if (canViewParticipants && chatInfo.admins_count > 0) {
                        actionRows += addActionRow(actionsCard, R.drawable.msg_admins,
                                LocaleController.getString(R.string.ChannelAdministrators),
                                String.valueOf(chatInfo.admins_count), false, false, true,
                                () -> openChatUsers(1));
                    }
                    if (canViewParticipants) {
                        int count = Math.max(currentChat.participants_count, chatInfo.participants_count);
                        String value = count > 0 ? LocaleController.formatNumber(count, ' ') : null;
                        actionRows += addActionRow(actionsCard, R.drawable.msg_groups,
                                LocaleController.getString(isChannel ? R.string.ChannelSubscribers : R.string.ChannelMembers),
                                value, false, false, true, () -> openChatUsers(2));
                    }
                    if (chatInfo.can_view_stats) {
                        actionRows += addActionRow(actionsCard, R.drawable.msg_stats,
                                LocaleController.getString(R.string.Statistics), null, false, false, true,
                                () -> {
                                    BaseFragment stats = StatisticActivity.create(currentChat);
                                    if (stats != null) {
                                        presentFragment(stats);
                                    }
                                });
                    }
                }
                if (ChatObject.isBoostSupported(currentChat)) {
                    String levelValue = null;
                    if (currentChat.level > 0) {
                        levelValue = IosgramConfig.t("Ур. " + currentChat.level, "Lvl " + currentChat.level);
                    }
                    actionRows += addActionRow(actionsCard, R.drawable.ios_premium_avatarboost,
                            IosgramConfig.t("Голоса", "Boosts"), levelValue, false, false, true,
                            () -> presentFragment(new BoostsActivity(-currentChat.id)));
                }
                if (!ChatObject.isNotInChat(currentChat) && !currentChat.creator) {
                    actionRows += addActionRow(actionsCard, R.drawable.msg_leave,
                            LocaleController.getString(isChannel ? R.string.LeaveChannel : R.string.LeaveMegaMenu),
                            null, false, true, false, this::confirmLeaveChat);
                }
            }
            if (actionRows > 0) {
                cardsStack.addView(actionsCard, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 8.0f));
            }
        }

        // 4. Third-party bot verification footer (ProfileVerificationFooterView)
        if (userInfo != null && userInfo.bot_verification != null) {
            IosgramProfileV2Views.VerificationFooterView footer = new IosgramProfileV2Views.VerificationFooterView(context, currentAccount);
            CharSequence description = userInfo.bot_verification.description != null
                    ? userInfo.bot_verification.description.text
                    : null;
            footer.bind(userInfo.bot_verification.icon, description, isDark);
            cardsStack.addView(footer, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 8.0f));
        }
    }

    private int addActionRow(
            IosgramProfileV2Views.RoundedSectionCard card,
            int iconRes,
            CharSequence title,
            CharSequence rightValue,
            boolean accent,
            boolean destructive,
            boolean chevron,
            Runnable onClick
    ) {
        if (getContext() == null) {
            return 0;
        }
        IosgramProfileV2Views.ActionCellRowView row = new IosgramProfileV2Views.ActionCellRowView(getContext(), Theme.isCurrentThemeDark());
        row.bind(iconRes, title, rightValue, accent, destructive, chevron, Theme.isCurrentThemeDark());
        row.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            onClick.run();
        });
        card.addView(row, LayoutHelper.createLinear(-1, -2));
        return 1;
    }

    // =====================================================================
    // Text helpers
    // =====================================================================

    private CharSequence buildClickableEntities(String text) {
        SpannableStringBuilder builder = new SpannableStringBuilder(text);
        Matcher matcher = ENTITY_PATTERN.matcher(text);
        while (matcher.find()) {
            final String match = matcher.group();
            builder.setSpan(new ClickableSpan() {
                @Override
                public void onClick(View widget) {
                    if (match.startsWith("@")) {
                        getMessagesController().openByUserName(match.substring(1), IosgramProfileV2Activity.this, 0);
                    } else if (match.startsWith("#")) {
                        openChatSearch();
                    } else if (getContext() != null) {
                        Browser.openUrl(getContext(), match);
                    }
                }

                @Override
                public void updateDrawState(TextPaint paint) {
                    paint.setColor(IosColors.accent());
                    paint.setUnderlineText(false);
                }
            }, matcher.start(), matcher.end(), SpannableStringBuilder.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return builder;
    }

    private String formatBirthdayString(TL_account.TL_birthday birthday) {
        if (birthday == null || birthday.day <= 0 || birthday.month <= 0) {
            return null;
        }
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.MONTH, Math.max(0, Math.min(11, birthday.month - 1)));
        calendar.set(Calendar.DAY_OF_MONTH, birthday.day);
        if ((birthday.flags & 1) != 0 && birthday.year > 1900) {
            calendar.set(Calendar.YEAR, birthday.year);
            String formatted = LocaleController.getInstance().getFormatterYearMax().format(calendar.getTime());
            Calendar now = Calendar.getInstance();
            int years = now.get(Calendar.YEAR) - birthday.year;
            if (now.get(Calendar.MONTH) + 1 < birthday.month
                    || (now.get(Calendar.MONTH) + 1 == birthday.month && now.get(Calendar.DAY_OF_MONTH) < birthday.day)) {
                years--;
            }
            if (years <= 0 || years >= 130) {
                return formatted;
            }
            return formatted + " (" + LocaleController.formatPluralString("Years", years) + ")";
        }
        return LocaleController.getInstance().getFormatterDayMonth().format(calendar.getTime());
    }

    public String resolvePeerTitle() {
        if (currentUser != null) {
            return UserObject.getUserName(currentUser);
        }
        return currentChat == null || currentChat.title == null ? "" : currentChat.title;
    }

    /** @param onlineOut [0] is set to {@code true} when the user is currently online. */
    public String resolvePeerStatus(boolean[] onlineOut) {
        onlineOut[0] = false;
        if (currentUser != null) {
            if (currentUser.id == 777000 || currentUser.id == 42777) {
                return LocaleController.getString(R.string.ServiceNotifications);
            }
            if (currentUser.bot) {
                if (currentUser.bot_active_users > 0) {
                    return LocaleController.formatPluralStringComma("BotUsers", currentUser.bot_active_users);
                }
                return LocaleController.getString(R.string.Bot);
            }
            boolean online = !myProfile && currentUser.status != null
                    && currentUser.status.expires > getConnectionsManager().getCurrentTime();
            onlineOut[0] = online;
            if (online) {
                return LocaleController.getString(R.string.Online);
            }
            return LocaleController.formatUserStatus(currentAccount, currentUser);
        }
        if (currentChat != null) {
            boolean isChannel = ChatObject.isChannel(currentChat) && !currentChat.megagroup;
            int count = Math.max(currentChat.participants_count, chatInfo != null ? chatInfo.participants_count : 0);
            if (count > 0) {
                return LocaleController.formatPluralStringComma(isChannel ? "Subscribers" : "Members", count);
            }
            return LocaleController.getString(isChannel ? R.string.ChannelPublic : R.string.MegaPublic);
        }
        return "";
    }

    private boolean hasVerifiedBadge() {
        if (currentUser != null) {
            return currentUser.verified || currentUser.scam || currentUser.fake;
        }
        return currentChat != null && (currentChat.verified || currentChat.scam || currentChat.fake);
    }

    private void copyToClipboard(String text) {
        AndroidUtilities.addToClipboard(text);
        BulletinFactory.of(this).createCopyBulletin(LocaleController.getString(R.string.TextCopied)).show();
    }

    // =====================================================================
    // Actions & menus
    // =====================================================================

    public void openChatWithPeer() {
        List<BaseFragment> stack = getParentLayout() != null ? getParentLayout().getFragmentStack() : null;
        if (stack != null && stack.size() >= 2) {
            BaseFragment previous = stack.get(stack.size() - 2);
            if (previous instanceof ChatActivity && ((ChatActivity) previous).getDialogId() == dialogId) {
                finishFragment();
                return;
            }
        }
        Bundle bundle = new Bundle();
        if (userId != 0L) {
            bundle.putLong("user_id", userId);
        } else if (chatId != 0L) {
            bundle.putLong("chat_id", chatId);
        }
        presentFragment(new ChatActivity(bundle));
    }

    private void openStoryRecorder() {
        if (getParentActivity() == null) {
            return;
        }
        final AlertDialog progressDialog = new AlertDialog(getContext(), AlertDialog.ALERT_TYPE_SPINNER, resourceProvider);
        progressDialog.showDelayed(200L);
        getMessagesController().getStoriesController().canSendStoryFor(getUserConfig().getClientUserId(), ok -> {
            progressDialog.dismiss();
            if (ok && getParentActivity() != null) {
                org.telegram.ui.Stories.recorder.StoryRecorder.getInstance(getParentActivity(), currentAccount)
                        .selectedPeerId(getUserConfig().getClientUserId())
                        .open(null);
            }
        }, true, resourceProvider);
    }

    public void openChatSearch() {
        Bundle bundle = new Bundle();
        if (userId != 0L) {
            bundle.putLong("user_id", userId);
        } else if (chatId != 0L) {
            bundle.putLong("chat_id", chatId);
        }
        bundle.putBoolean("open_search", true);
        presentFragment(new ChatActivity(bundle));
    }

    private void startPeerCall(final boolean video) {
        if (currentUser == null || getParentActivity() == null) {
            return;
        }
        Runnable call = () -> {
            boolean videoAllowed = video || (userInfo != null && userInfo.video_calls_available);
            VoIPHelper.startCall(currentUser, video, videoAllowed, getParentActivity(), userInfo, getAccountInstance());
        };
        if (IosgramConfig.confirmCalls() && getContext() != null) {
            String name = UserObject.getUserName(currentUser);
            new AlertDialog.Builder(getContext(), resourceProvider)
                    .setTitle(LocaleController.getString(video ? R.string.VideoCall : R.string.Call))
                    .setMessage(IosgramConfig.t("Позвонить " + name + "?", "Call " + name + "?"))
                    .setPositiveButton(LocaleController.getString(R.string.Call), (dialog, which) -> call.run())
                    .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                    .show();
            return;
        }
        call.run();
    }

    private void startOrJoinGroupCall() {
        if (currentChat == null || getParentActivity() == null) {
            return;
        }
        VoIPHelper.startCall(currentChat, null, null, !currentChat.call_active, getParentActivity(), this, getAccountInstance());
    }

    private void toggleOrShowMuteMenu(View anchor, boolean forceMenu) {
        boolean muted = getMessagesController().isDialogMuted(dialogId, topicId);
        if (!forceMenu && muted) {
            NotificationsController.getInstance(currentAccount).muteDialog(dialogId, topicId, false);
            refreshAll(false);
            return;
        }
        ItemOptions options = ItemOptions.makeOptions(this, anchor);
        if (muted) {
            options.add(R.drawable.msg_notifications, LocaleController.getString(R.string.UnmuteNotifications), () -> {
                NotificationsController.getInstance(currentAccount).muteDialog(dialogId, topicId, false);
                refreshAll(false);
            });
        } else {
            options.add(R.drawable.msg_mute_period, LocaleController.formatPluralString("Hours", 1), () -> muteForSeconds(3600));
            options.add(R.drawable.msg_mute_period, LocaleController.formatPluralString("Hours", 8), () -> muteForSeconds(28800));
            options.add(R.drawable.msg_mute_period, LocaleController.formatPluralString("Days", 2), () -> muteForSeconds(172800));
            options.add(R.drawable.msg_mute, LocaleController.getString(R.string.MuteDisable), () -> {
                NotificationsController.getInstance(currentAccount).muteDialog(dialogId, topicId, true);
                refreshAll(false);
            });
        }
        highlightActionWhile(options, "mute");
        options.show();
    }

    /** ProfileActionButtonsView.setHighlighted: dim siblings to 0.30 while a context menu is open. */
    private void highlightActionWhile(ItemOptions options, String actionId) {
        if (actionButtonsRow == null) {
            return;
        }
        actionButtonsRow.setHighlightedAction(actionId);
        options.setOnDismiss(() -> {
            if (actionButtonsRow != null) {
                actionButtonsRow.setHighlightedAction(null);
            }
        });
    }

    private void muteForSeconds(int seconds) {
        NotificationsController.getInstance(currentAccount).muteUntil(
                dialogId,
                topicId,
                ConnectionsManager.getInstance(currentAccount).getCurrentTime() + seconds);
        refreshAll(false);
    }

    public void openEditScreen() {
        if (myProfile) {
            presentFragment(new UserInfoActivity());
            return;
        }
        if (currentChat != null && ChatObject.canChangeChatInfo(currentChat)) {
            Bundle bundle = new Bundle();
            bundle.putLong("chat_id", currentChat.id);
            presentFragment(new ChatEditActivity(bundle));
        } else if (currentUser != null) {
            Bundle bundle = new Bundle();
            bundle.putLong("user_id", currentUser.id);
            bundle.putBoolean("addContact", !currentUser.contact);
            presentFragment(new ContactAddActivity(bundle));
        }
    }

    private void showMoreMenu(View anchor) {
        ItemOptions options = ItemOptions.makeOptions(this, anchor);
        if (myProfile) {
            options.add(R.drawable.msg_edit, IosgramConfig.t("Изменить профиль", "Edit Profile"), this::openEditScreen);
            options.add(R.drawable.msg_theme, IosgramConfig.t("Оформление профиля", "Profile Color"),
                    () -> presentFragment(new PeerColorActivity(0L)));
            options.add(R.drawable.msg_qrcode, IosgramConfig.t("Показать QR-код", "Show QR Code"), this::openPeerQrSheet);
        } else if (currentUser != null) {
            boolean blocked = userInfo != null && userInfo.blocked;
            if (!currentUser.bot) {
                options.add(R.drawable.msg_gift_premium, LocaleController.getString(R.string.ProfileSendAGift), this::openSendGiftSheet);
                options.add(currentUser.contact ? R.drawable.msg_edit : R.drawable.msg_addcontact,
                        LocaleController.getString(currentUser.contact ? R.string.EditContact : R.string.AddContact),
                        this::openEditScreen);
                if (!TextUtils.isEmpty(currentUser.phone) || currentUser.contact) {
                    options.add(R.drawable.msg_share, LocaleController.getString(R.string.ShareContact), this::sharePeer);
                }
                options.add(R.drawable.msg_secret, LocaleController.getString(R.string.StartEncryptedChat), this::confirmStartSecretChat);
            } else {
                options.add(R.drawable.msg_share, LocaleController.getString(R.string.BotShare), this::sharePeer);
                options.add(R.drawable.msg_addbot, IosgramConfig.t("Добавить в группу", "Add to Group"), this::inviteBotToGroup);
            }
            options.addGap();
            options.add(R.drawable.msg_block, LocaleController.getString(blocked ? R.string.Unblock : R.string.BlockContact),
                    !blocked, this::toggleBlockPeer);
        } else if (currentChat != null) {
            boolean isChannel = ChatObject.isChannel(currentChat) && !currentChat.megagroup;
            if (ChatObject.canChangeChatInfo(currentChat)) {
                options.add(R.drawable.msg_edit, LocaleController.getString(R.string.ChannelEdit), this::openEditScreen);
            }
            if (!TextUtils.isEmpty(ChatObject.getPublicUsername(currentChat))
                    || (chatInfo != null && chatInfo.exported_invite != null)) {
                options.add(R.drawable.msg_share, LocaleController.getString(R.string.ShareLink), this::sharePeer);
            }
            if (chatInfo != null && chatInfo.can_view_stats) {
                options.add(R.drawable.msg_stats, LocaleController.getString(R.string.Statistics), () -> {
                    BaseFragment stats = StatisticActivity.create(currentChat);
                    if (stats != null) {
                        presentFragment(stats);
                    }
                });
            }
            if (ChatObject.isBoostSupported(currentChat)) {
                options.add(R.drawable.ios_premium_avatarboost, IosgramConfig.t("Голоса", "Boosts"),
                        () -> presentFragment(new BoostsActivity(-currentChat.id)));
            }
            if (!ChatObject.isNotInChat(currentChat) && !currentChat.creator) {
                options.addGap();
                options.add(R.drawable.msg_leave, LocaleController.getString(isChannel ? R.string.LeaveChannel : R.string.LeaveMegaMenu),
                        true, this::confirmLeaveChat);
            }
        }

        options.addGap();
        boolean discoOn = isDiscoForced();
        options.add(R.drawable.msg_colors, (discoOn ? "✓ " : "") + IosgramConfig.t("Диско-режим", "Disco Mode"), this::toggleDiscoMode);
        if ((currentUser != null && currentUser.photo != null) || (currentChat != null && currentChat.photo != null)) {
            options.add(R.drawable.msg_photos, IosgramConfig.t("Галерея аватарок", "Avatar Gallery"), this::openAvatarGallery);
        }
        options.add(R.drawable.msg_openprofile, IosgramConfig.t("Классический профиль", "Classic Profile"), () -> {
            Bundle bundle = arguments != null ? new Bundle(arguments) : new Bundle();
            bundle.putBoolean(EXTRA_FORCE_PROFILE_V1, true);
            bundle.putBoolean("hasMainTabs", false);
            presentFragment(new ProfileActivity(bundle), !hasMainTabs);
        });

        if (actionButtonsRow != null) {
            highlightActionWhile(options, "more");
        }
        options.show();
    }

    private void showPhoneOptionsPopup(View anchor, final String phone, boolean anonymous) {
        final String formatted = PhoneFormat.getInstance().format("+" + phone);
        ItemOptions options = ItemOptions.makeOptions(this, anchor);
        if (!anonymous) {
            String country = IosgramPhoneCountry.subtitleForPhone(phone);
            if (!TextUtils.isEmpty(country)) {
                options.addText(country, 13);
                options.addGap();
            }
        }
        if (currentUser != null && !myProfile && (userInfo == null || userInfo.phone_calls_available)) {
            options.add(R.drawable.msg_calls, LocaleController.getString(R.string.CallViaTelegram), () -> startPeerCall(false));
        }
        if (!anonymous && getParentActivity() != null) {
            options.add(R.drawable.msg_calls_regular, LocaleController.getString(R.string.Call), () -> {
                try {
                    getParentActivity().startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:+" + phone)));
                } catch (Throwable ignore) {
                }
            });
        }
        options.add(R.drawable.msg_copy, LocaleController.getString(R.string.Copy), () -> copyToClipboard(formatted));
        options.show();
    }

    private void showUsernamePopup(View anchor, final String username) {
        final String url = "https://" + getMessagesController().linkPrefix + "/" + username;
        ItemOptions options = ItemOptions.makeOptions(this, anchor);
        options.add(R.drawable.msg_copy, LocaleController.getString(R.string.Copy), () -> copyToClipboard("@" + username));
        options.add(R.drawable.msg_share, LocaleController.getString(R.string.ShareLink), () -> {
            if (getContext() == null) {
                return;
            }
            try {
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType("text/plain");
                intent.putExtra(Intent.EXTRA_TEXT, url);
                getParentActivity().startActivity(Intent.createChooser(intent, LocaleController.getString(R.string.ShareLink)));
            } catch (Throwable ignore) {
            }
        });
        options.add(R.drawable.msg_qrcode, IosgramConfig.t("Показать QR-код", "Show QR Code"), this::openPeerQrSheet);
        options.show();
    }

    public void openPeerQrSheet() {
        String username = currentUser != null
                ? UserObject.getPublicUsername(currentUser)
                : (currentChat != null ? ChatObject.getPublicUsername(currentChat) : null);
        if (!TextUtils.isEmpty(username)) {
            String title = currentUser != null ? UserObject.getUserName(currentUser) : currentChat.title;
            showQrForLink(title, "https://" + getMessagesController().linkPrefix + "/" + username);
            return;
        }
        if (chatInfo != null && chatInfo.exported_invite != null && !TextUtils.isEmpty(chatInfo.exported_invite.link)) {
            showQrForLink(currentChat != null ? currentChat.title : "", chatInfo.exported_invite.link);
        }
    }

    private void showQrForLink(String title, String url) {
        if (getContext() == null) {
            return;
        }
        showDialog(new QRCodeBottomSheet(getContext(), title, url, "", true, resourceProvider));
    }

    public void openSendGiftSheet() {
        if (getContext() == null || userId == 0L) {
            return;
        }
        new GiftSheet(getContext(), currentAccount, userId, null).show();
    }

    public void sharePeer() {
        if (getContext() == null) {
            return;
        }
        String username = currentUser != null
                ? UserObject.getPublicUsername(currentUser)
                : (currentChat != null ? ChatObject.getPublicUsername(currentChat) : null);
        String url = null;
        if (!TextUtils.isEmpty(username)) {
            url = "https://" + getMessagesController().linkPrefix + "/" + username;
        } else if (chatInfo != null && chatInfo.exported_invite != null) {
            url = chatInfo.exported_invite.link;
        }
        if (!TextUtils.isEmpty(url)) {
            showDialog(new ShareAlert(getContext(), null, url, false, url, false, resourceProvider));
            return;
        }
        if (currentUser != null && !TextUtils.isEmpty(currentUser.phone)) {
            showDialog(new ShareAlert(getContext(), null, "+" + currentUser.phone, false, null, false, resourceProvider));
        }
    }

    public void confirmStartSecretChat() {
        if (currentUser == null || getContext() == null) {
            return;
        }
        new AlertDialog.Builder(getContext(), resourceProvider)
                .setTitle(LocaleController.getString(R.string.AreYouSureSecretChatTitle))
                .setMessage(LocaleController.getString(R.string.AreYouSureSecretChat))
                .setPositiveButton(LocaleController.getString(R.string.Start), (dialog, which) ->
                        SecretChatHelper.getInstance(currentAccount).startSecretChat(getParentActivity(), currentUser))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .show();
    }

    public void inviteBotToGroup() {
        if (currentUser == null) {
            return;
        }
        Bundle bundle = new Bundle();
        bundle.putBoolean("onlySelect", true);
        bundle.putInt("dialogsType", 6);
        DialogsActivity dialogsActivity = new DialogsActivity(bundle);
        dialogsActivity.setDelegate(new DialogsActivity.DialogsActivityDelegate() {
            @Override
            public boolean didSelectDialogs(
                    DialogsActivity activity,
                    ArrayList<MessagesStorage.TopicKey> dids,
                    CharSequence message,
                    boolean param,
                    boolean param2,
                    int param3,
                    int param4,
                    TopicsFragment topicsFragment) {
                if (dids == null || dids.isEmpty()) {
                    return true;
                }
                long chatId = -dids.get(0).dialogId;
                getMessagesController().addUserToChat(chatId, currentUser, 0, null, IosgramProfileV2Activity.this, null);
                Bundle bundle = new Bundle();
                bundle.putLong("chat_id", chatId);
                presentFragment(new ChatActivity(bundle), true);
                return true;
            }
        });
        presentFragment(dialogsActivity);
    }

    public void toggleBlockPeer() {
        if (currentUser == null || getContext() == null) {
            return;
        }
        if (userInfo != null && userInfo.blocked) {
            getMessagesController().unblockPeer(currentUser.id);
            return;
        }
        new AlertDialog.Builder(getContext(), resourceProvider)
                .setTitle(LocaleController.getString(R.string.BlockUser))
                .setMessage(AndroidUtilities.replaceTags(LocaleController.formatString(
                        "AreYouSureBlockContact2", R.string.AreYouSureBlockContact2, UserObject.getFirstName(currentUser))))
                .setPositiveButton(LocaleController.getString(R.string.BlockContact), (dialog, which) ->
                        getMessagesController().blockPeer(currentUser.id))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .show();
    }

    public void confirmLeaveChat() {
        if (currentChat == null || getParentActivity() == null) {
            return;
        }
        boolean isForum = ChatObject.isForum(currentChat);
        AlertsCreator.createClearOrDeleteDialogAlert(this, false, currentChat, null, false,
                isForum || currentChat.creator, false, !isForum, new MessagesStorage.BooleanCallback() {
                    @Override
                    public void run(boolean byAdmins) {
                        getNotificationCenter().postNotificationName(NotificationCenter.closeChats);
                        finishFragment();
                        getNotificationCenter().postNotificationName(NotificationCenter.needDeleteDialog,
                                -currentChat.id, null, currentChat, byAdmins);
                    }
                });
    }

    private void openChatUsers(int type) {
        if (currentChat == null) {
            return;
        }
        Bundle bundle = new Bundle();
        bundle.putLong("chat_id", currentChat.id);
        bundle.putInt("type", type);
        ChatUsersActivity activity = new ChatUsersActivity(bundle);
        activity.setInfo(chatInfo);
        presentFragment(activity);
    }

    private void openGeoLocation(String address, TLRPC.GeoPoint geoPoint) {
        if (getParentActivity() == null) {
            return;
        }
        try {
            String uri;
            if (geoPoint != null) {
                uri = String.format(Locale.US, "geo:%f,%f?q=%f,%f(%s)",
                        geoPoint.lat, geoPoint._long, geoPoint.lat, geoPoint._long, Uri.encode(address));
            } else {
                uri = "geo:0,0?q=" + Uri.encode(address);
            }
            getParentActivity().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(uri)));
        } catch (Throwable ignore) {
        }
    }

    // =====================================================================
    // Saved Music
    // =====================================================================

    private void ensureSavedMusicLoaded() {
        MediaController mediaController = MediaController.getInstance();
        if (savedMusicList == null) {
            if (mediaController.currentSavedMusicList != null
                    && mediaController.currentSavedMusicList.currentAccount == currentAccount
                    && mediaController.currentSavedMusicList.dialogId == dialogId) {
                savedMusicList = mediaController.currentSavedMusicList;
            } else {
                savedMusicList = new MessagesController.SavedMusicList(currentAccount, dialogId);
                if (userInfo != null && userInfo.saved_music != null) {
                    savedMusicList.setup(userInfo.saved_music);
                }
            }
        }
        if (musicEngine != null) {
            musicEngine.setSavedMusicList(savedMusicList);
        }
    }

    /**
     * Telegram-iOS d6a9f8061: long-press on the music island opens the Saved Music playlist
     * sheet <b>without</b> starting playback. Only tapping a row starts that track.
     */
    private void openProfileMusicPlaylist() {
        ensureSavedMusicLoaded();
        if (savedMusicList == null || savedMusicList.list == null || savedMusicList.list.isEmpty() || getContext() == null) {
            return;
        }
        Context context = getContext();
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(4.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(8.0f));

        TextView title = new TextView(context);
        title.setTypeface(IosFonts.semibold());
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 17.0f);
        title.setTextColor(IosColors.label(Theme.isCurrentThemeDark()));
        title.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(8.0f));
        title.setText(IosgramConfig.t("Сохранённая музыка", "Saved Music"));
        content.addView(title, LayoutHelper.createLinear(-1, -2));

        final BottomSheet[] sheet = new BottomSheet[1];
        for (int i = 0, n = savedMusicList.list.size(); i < n; i++) {
            final MessageObject track = savedMusicList.list.get(i);
            if (track == null) {
                continue;
            }
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f));

            TextView index = new TextView(context);
            index.setTypeface(IosFonts.medium());
            index.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13.0f);
            index.setTextColor(IosColors.secondaryLabel(Theme.isCurrentThemeDark()));
            index.setText(String.valueOf(i + 1));
            row.addView(index, LayoutHelper.createLinear(24, -2));

            TextView label = new TextView(context);
            label.setTypeface(IosFonts.regular());
            label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15.5f);
            label.setTextColor(IosColors.label(Theme.isCurrentThemeDark()));
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setText(IosgramProfileV2MusicEngine.formatTrackLabel(track));
            row.addView(label, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

            row.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), 1));
            final int position = i;
            row.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                if (musicEngine != null) {
                    musicEngine.playTrackAt(position);
                }
                if (sheet[0] != null) {
                    sheet[0].dismiss();
                }
            });
            content.addView(row, LayoutHelper.createLinear(-1, -2));
        }

        BottomSheet bottomSheet = new BottomSheet(context, false);
        bottomSheet.setCustomView(content);
        sheet[0] = bottomSheet;
        showDialog(bottomSheet);
    }

    // =====================================================================
    // Notifications
    // =====================================================================

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.userInfoDidLoad) {
            if (args.length >= 2 && (Long) args[0] == userId) {
                userInfo = (TLRPC.UserFull) args[1];
                if (sharedMediaLayout != null) {
                    sharedMediaLayout.setUserInfo(userInfo);
                }
                if (photoView != null) {
                    photoView.onNotificationReceived(id, account, args);
                }
                refreshAll(true);
            }
            return;
        }
        if (id == NotificationCenter.chatInfoDidLoad) {
            TLRPC.ChatFull full = (TLRPC.ChatFull) args[0];
            if (full != null && full.id == chatId) {
                chatInfo = full;
                if (sharedMediaLayout != null) {
                    sharedMediaLayout.setChatInfo(full);
                }
                if (photoView != null) {
                    photoView.updateChatInfo(full);
                    photoView.onNotificationReceived(id, account, args);
                }
                refreshAll(true);
                return;
            }
            if (userInfo != null && full != null && full.id == userInfo.personal_channel_id) {
                bindCards(true);
            }
            return;
        }
        if (id == NotificationCenter.starUserGiftsLoaded) {
            if (args.length > 0 && args[0] instanceof Long && (Long) args[0] == dialogId) {
                refreshAll(false);
            }
            return;
        }
        if (id == NotificationCenter.updateInterfaces || id == NotificationCenter.storiesUpdated) {
            refreshAll(false);
            return;
        }
        if (id == NotificationCenter.didReceiveNewMessages) {
            if (photoView != null) {
                photoView.onNotificationReceived(id, account, args);
            }
            return;
        }
        if (id == NotificationCenter.messagePlayingDidStart
                || id == NotificationCenter.messagePlayingPlayStateChanged
                || id == NotificationCenter.messagePlayingDidReset
                || id == NotificationCenter.messagePlayingProgressDidChanged) {
            if (musicEngine != null) {
                musicEngine.syncWithMediaController(false);
            }
            if (musicIslandView != null) {
                musicIslandView.invalidate();
            }
            if (backdropView != null && musicEngine != null) {
                backdropView.setMusicClubState(musicEngine.getNight(), musicEngine.getBass(), musicEngine.getBeat());
            }
            if (rootView != null) {
                rootView.invalidate();
            }
        }
    }

    // =====================================================================
    // SharedMediaLayout.Delegate + MainTabsActivity.TabFragmentDelegate
    // =====================================================================

    @Override
    public RecyclerListView getListView() {
        return null;
    }

    @Override
    public boolean isFragmentOpened() {
        return true;
    }

    @Override
    public boolean onMemberClick(TLRPC.ChatParticipant participant, boolean param, boolean resultOnly, View view) {
        return false;
    }

    @Override
    public void scrollToSharedMedia() {
        if (rootView != null) {
            rootView.smoothScrollToPinnedMedia();
        }
    }

    @Override
    public TLRPC.Chat getCurrentChat() {
        return currentChat;
    }

    /** LaunchActivity uses this to decide whether the profile tab acts as the Settings tab. */
    public boolean isSettings() {
        return myProfile && !hasMainTabs;
    }

    public boolean isChat() {
        return chatId != 0L;
    }

    public RecyclerListView getCurrentInnerMediaListView() {
        return sharedMediaLayout != null ? sharedMediaLayout.getCurrentListView() : null;
    }

    @Override
    public boolean canSearchMembers() {
        return currentChat != null;
    }

    @Override
    public void updateSelectedMediaTabText() {
        if (sharedMediaLayout == null || sharedMediaPreloader == null) {
            return;
        }
        int id = sharedMediaLayout.getClosestTab();
        int[] mediaCount = sharedMediaPreloader.getLastMediaCount();
        String text;
        if (id == SharedMediaLayout.TAB_PHOTOVIDEO) {
            if (mediaCount[MediaDataController.MEDIA_VIDEOS_ONLY] <= 0
                    && mediaCount[MediaDataController.MEDIA_PHOTOS_ONLY] <= 0) {
                text = mediaCount[MediaDataController.MEDIA_PHOTOVIDEO] <= 0
                        ? LocaleController.getString(R.string.SharedMedia)
                        : LocaleController.formatPluralString("Media", mediaCount[MediaDataController.MEDIA_PHOTOVIDEO]);
            } else if (sharedMediaLayout.getPhotosVideosTypeFilter() == SharedMediaLayout.FILTER_PHOTOS_ONLY
                    || mediaCount[MediaDataController.MEDIA_VIDEOS_ONLY] <= 0) {
                text = LocaleController.formatPluralString("Photos", mediaCount[MediaDataController.MEDIA_PHOTOS_ONLY]);
            } else if (sharedMediaLayout.getPhotosVideosTypeFilter() == SharedMediaLayout.FILTER_VIDEOS_ONLY
                    || mediaCount[MediaDataController.MEDIA_PHOTOS_ONLY] <= 0) {
                text = LocaleController.formatPluralString("Videos", mediaCount[MediaDataController.MEDIA_VIDEOS_ONLY]);
            } else {
                text = String.format("%s, %s",
                        LocaleController.formatPluralString("Photos", mediaCount[MediaDataController.MEDIA_PHOTOS_ONLY]),
                        LocaleController.formatPluralString("Videos", mediaCount[MediaDataController.MEDIA_VIDEOS_ONLY]));
            }
        } else if (id == SharedMediaLayout.TAB_FILES) {
            text = mediaCount[MediaDataController.MEDIA_FILE] <= 0
                    ? LocaleController.getString(R.string.Files)
                    : LocaleController.formatPluralString("Files", mediaCount[MediaDataController.MEDIA_FILE]);
        } else if (id == SharedMediaLayout.TAB_VOICE) {
            text = mediaCount[MediaDataController.MEDIA_AUDIO] <= 0
                    ? LocaleController.getString(R.string.Voice)
                    : LocaleController.formatPluralString("Voice", mediaCount[MediaDataController.MEDIA_AUDIO]);
        } else if (id == SharedMediaLayout.TAB_LINKS) {
            text = mediaCount[MediaDataController.MEDIA_URL] <= 0
                    ? LocaleController.getString(R.string.SharedLinks)
                    : LocaleController.formatPluralString("Links", mediaCount[MediaDataController.MEDIA_URL]);
        } else if (id == SharedMediaLayout.TAB_AUDIO) {
            text = mediaCount[MediaDataController.MEDIA_MUSIC] <= 0
                    ? LocaleController.getString(R.string.Music)
                    : LocaleController.formatPluralString("MusicFiles", mediaCount[MediaDataController.MEDIA_MUSIC]);
        } else if (id == SharedMediaLayout.TAB_GIF) {
            text = mediaCount[MediaDataController.MEDIA_GIF] <= 0
                    ? LocaleController.getString(R.string.AccDescrGIFs)
                    : LocaleController.formatPluralString("GIFs", mediaCount[MediaDataController.MEDIA_GIF]);
        } else if (id == SharedMediaLayout.TAB_COMMON_GROUPS) {
            text = LocaleController.formatPluralString("CommonGroups", userInfo != null ? userInfo.common_chats_count : 0);
        } else if (id == SharedMediaLayout.TAB_GROUPUSERS) {
            text = resolvePeerStatus(new boolean[1]);
        } else if (id == SharedMediaLayout.TAB_STORIES || SharedMediaLayout.isStoryAlbumPageType(id)) {
            int count = sharedMediaLayout.getStoriesCount(id);
            text = count > 0
                    ? LocaleController.formatPluralString("ProfileStoriesCount", count)
                    : LocaleController.getString(R.string.ProfileStoriesCountZero);
        } else if (id == SharedMediaLayout.TAB_BOT_PREVIEWS) {
            text = sharedMediaLayout.getBotPreviewsSubtitle(true);
        } else if (id == SharedMediaLayout.TAB_ARCHIVED_STORIES) {
            text = LocaleController.formatPluralString("ProfileStoriesArchiveCount", sharedMediaLayout.getStoriesCount(id));
        } else if (id == SharedMediaLayout.TAB_RECOMMENDED_CHANNELS) {
            MessagesController.ChannelRecommendations rec =
                    getMessagesController().getChannelRecommendations(getDialogId());
            text = LocaleController.formatPluralString(
                    currentUser != null && currentUser.bot ? "Bots" : "Channels",
                    rec == null ? 0 : rec.chats.size() + rec.more);
        } else if (id == SharedMediaLayout.TAB_SAVED_MESSAGES) {
            int count = getMessagesController().getSavedMessagesController().getMessagesCount(getDialogId());
            text = LocaleController.formatPluralString("SavedMessagesCount", Math.max(1, count));
        } else if (id == SharedMediaLayout.TAB_GIFTS) {
            int count = sharedMediaLayout.giftsContainer == null ? 0 : sharedMediaLayout.giftsContainer.getGiftsCount();
            text = LocaleController.formatPluralStringComma("ProfileGiftsCount", count);
        } else if (id == SharedMediaLayout.TAB_POLL) {
            int count = mediaCount[MediaDataController.MEDIA_POLL];
            text = count <= 0
                    ? LocaleController.getString(R.string.SharedPollTab)
                    : LocaleController.formatPluralStringComma("ProfilePollsCount", count);
        } else {
            text = "";
        }
        setPinnedMediaText(text);
    }

    private void setPinnedMediaText(String text) {
        if (text == null) {
            text = "";
        }
        if (TextUtils.equals(text, pinnedMediaText)) {
            return;
        }
        lastPinnedMediaText = pinnedMediaText;
        pinnedMediaText = text;
        pinnedTextChangedAt = android.os.SystemClock.uptimeMillis();
        if (rootView != null) {
            rootView.invalidate();
        }
    }

    @Override
    public void onParentScrollToTop() {
        if (rootView != null) {
            rootView.smoothScrollToTop();
        }
    }

    @Override
    public boolean canParentTabsSlide(MotionEvent ev, boolean forward) {
        RecyclerListView list = getCurrentInnerMediaListView();
        return list == null || (!list.canScrollVertically(forward ? 1 : -1) && scrollOffsetY <= 0.5f);
    }

    // =====================================================================
    // Expand / collapse
    // =====================================================================

    private void cancelExpandAnimator() {
        if (expandAnimator != null) {
            expandAnimator.cancel();
            expandAnimator = null;
        }
    }

    public void animateExpandTo(float target) {
        cancelExpandAnimator();
        if (Math.abs(expandProgress - target) < 0.005f) {
            expandProgress = target;
            if (rootView != null) {
                rootView.requestLayout();
                rootView.invalidate();
            }
            return;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(expandProgress, target);
        expandAnimator = animator;
        animator.setDuration(300L);
        animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        animator.addUpdateListener(valueAnimator -> {
            expandProgress = (float) valueAnimator.getAnimatedValue();
            if (rootView != null) {
                rootView.requestLayout();
                rootView.invalidate();
            }
            updateGlassAppearance();
        });
        animator.start();
    }

    public void onAvatarTapped() {
        StoriesController stories = getMessagesController().getStoriesController();
        if (stories.hasStories(dialogId) && getContext() != null && rootView != null) {
            getOrCreateStoryViewer().open(getContext(), dialogId, new StoryViewer.PlaceProvider() {
                @Override
                public boolean findView(long dialogId, int messageId, int storyId, int type, StoryViewer.TransitionViewHolder holder) {
                    if (rootView == null) {
                        return false;
                    }
                    holder.view = rootView;
                    holder.avatarImage = avatarReceiver;
                    holder.clipTop = 0;
                    holder.clipBottom = rootView.getHeight();
                    return true;
                }

                @Override
                public void preLayout(long dialogId, int messageId, Runnable runnable) {
                    runnable.run();
                }
            });
            return;
        }
        boolean hasPhoto = (currentUser != null && currentUser.photo != null)
                || (currentChat != null && currentChat.photo != null);
        if (!hasPhoto) {
            if (myProfile) {
                presentFragment(new UserInfoActivity());
            }
            return;
        }
        if (expandProgress < 0.5f) {
            animateExpandTo(1.0f);
            return;
        }
        if (getParentActivity() != null) {
            openAvatarGallery();
        }
    }

    // =====================================================================
    // Disco mode / avatar gallery / rating
    // =====================================================================

    private static boolean isDiscoForced() {
        return IosgramConfig.prefs().getBoolean("pv2_disco", false);
    }

    private void toggleDiscoMode() {
        boolean next = !isDiscoForced();
        IosgramConfig.prefs().edit().putBoolean("pv2_disco", next).apply();
        if (backdropView != null) {
            backdropView.setClubActive(next || (musicEngine != null && musicEngine.isPlaying()));
        }
        if (rootView != null) {
            rootView.invalidate();
        }
        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                next ? IosgramConfig.t("Диско-режим включён", "Disco Mode on")
                        : IosgramConfig.t("Диско-режим выключён", "Disco Mode off")).show();
    }

    private void openSingleAvatarPhoto() {
        if (getParentActivity() == null) {
            return;
        }
        PhotoViewer.getInstance().setParentActivity(this);
        TLRPC.User user = currentUser;
        if (user != null && user.photo != null && user.photo.photo_big != null) {
            PhotoViewer.getInstance().openPhoto(user.photo.photo_big,
                    ImageLocation.getForUserOrChat(user, ImageLocation.TYPE_BIG),
                    new PhotoViewer.EmptyPhotoViewerProvider());
            return;
        }
        TLRPC.Chat chat = currentChat;
        if (chat != null && chat.photo != null && chat.photo.photo_big != null) {
            PhotoViewer.getInstance().openPhoto(chat.photo.photo_big,
                    ImageLocation.getForUserOrChat(chat, ImageLocation.TYPE_BIG),
                    new PhotoViewer.EmptyPhotoViewerProvider());
        }
    }

    /** Full avatar gallery with preview + «Сделать основной» for the owner (ProfilePhotoFullscreen). */
    private void openAvatarGallery() {
        if (getParentActivity() == null) {
            return;
        }
        if (currentUser == null) {
            openSingleAvatarPhoto();
            return;
        }
        TLRPC.TL_photos_getUserPhotos request = new TLRPC.TL_photos_getUserPhotos();
        request.user_id = getMessagesController().getInputUser(currentUser);
        request.offset = 0;
        request.limit = 40;
        getConnectionsManager().sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (getParentActivity() == null) {
                return;
            }
            ArrayList<TLRPC.Photo> photos = new ArrayList<>();
            if (response instanceof TLRPC.photos_Photos) {
                ArrayList<TLRPC.Photo> list = ((TLRPC.photos_Photos) response).photos;
                if (list != null) {
                    for (int i = 0; i < list.size(); i++) {
                        TLRPC.Photo photo = list.get(i);
                        if (photo != null && !(photo instanceof TLRPC.TL_photoEmpty)) {
                            photos.add(photo);
                        }
                    }
                }
            }
            if (photos.isEmpty() || (photos.size() <= 1 && !myProfile)) {
                openSingleAvatarPhoto();
                return;
            }
            Context context = getContext();
            if (context == null) {
                return;
            }
            boolean isDark = Theme.isCurrentThemeDark();
            LinearLayout sheetContent = new LinearLayout(context);
            sheetContent.setOrientation(LinearLayout.VERTICAL);
            sheetContent.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(16));

            TextView titleView = new TextView(context);
            titleView.setTypeface(IosFonts.bold());
            titleView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 18.0f);
            titleView.setTextColor(IosColors.label(isDark));
            titleView.setText(IosgramConfig.t("Аватарки профиля", "Profile Photos") + " (" + photos.size() + ")");
            sheetContent.addView(titleView, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 12.0f));

            android.widget.HorizontalScrollView scrollView = new android.widget.HorizontalScrollView(context);
            scrollView.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            scrollView.addView(row);
            sheetContent.addView(scrollView, LayoutHelper.createLinear(-1, -2));

            BottomSheet bottomSheet = new BottomSheet(context, false);
            bottomSheet.setCustomView(sheetContent);

            for (int i = 0; i < photos.size(); i++) {
                TLRPC.Photo photo = photos.get(i);
                final int index = i;
                LinearLayout column = new LinearLayout(context);
                column.setOrientation(LinearLayout.VERTICAL);
                column.setGravity(Gravity.CENTER_HORIZONTAL);

                BackupImageView imageView = new BackupImageView(context);
                imageView.setRoundRadius(AndroidUtilities.dp(index == 0 ? 64 : 18));
                TLRPC.PhotoSize big = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 640);
                TLRPC.PhotoSize small = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 160);
                imageView.setImage(
                        ImageLocation.getForPhoto(big, photo), "240_240",
                        ImageLocation.getForPhoto(small, photo), "100_100",
                        avatarDrawable, null, null, 0, photo);
                imageView.setOnClickListener(v -> {
                    bottomSheet.dismiss();
                    if (big != null && big.location != null) {
                        PhotoViewer.getInstance().setParentActivity(IosgramProfileV2Activity.this);
                        PhotoViewer.getInstance().openPhoto(big.location,
                                ImageLocation.getForPhoto(big, photo),
                                new PhotoViewer.EmptyPhotoViewerProvider());
                    } else {
                        openSingleAvatarPhoto();
                    }
                });
                column.addView(imageView, LayoutHelper.createLinear(128, 128));

                if (myProfile) {
                    TextView action = new TextView(context);
                    action.setTypeface(IosFonts.semibold());
                    action.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 12.0f);
                    action.setGravity(Gravity.CENTER);
                    action.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(6), AndroidUtilities.dp(10), AndroidUtilities.dp(6));
                    if (index == 0) {
                        action.setText(IosgramConfig.t("Основная", "Main"));
                        action.setTextColor(IosColors.secondaryLabel(isDark));
                    } else {
                        action.setText(IosgramConfig.t("Сделать основной", "Set as Main"));
                        action.setTextColor(IosColors.systemBlue(isDark));
                        action.setOnClickListener(v -> setMainProfilePhoto(photo, bottomSheet));
                    }
                    column.addView(action, LayoutHelper.createLinear(-2, -2, 0.0f, 8.0f, 0.0f, 0.0f));
                }
                row.addView(column, LayoutHelper.createLinear(-2, -2, index == 0 ? 0.0f : 12.0f, 0.0f, 0.0f, 0.0f));
            }
            showDialog(bottomSheet);
        }));
    }

    private void setMainProfilePhoto(TLRPC.Photo photo, BottomSheet sheet) {
        TLRPC.TL_inputPhoto inputPhoto = new TLRPC.TL_inputPhoto();
        inputPhoto.id = photo.id;
        inputPhoto.access_hash = photo.access_hash;
        inputPhoto.file_reference = photo.file_reference != null ? photo.file_reference : new byte[0];
        TLRPC.TL_photos_updateProfilePhoto request = new TLRPC.TL_photos_updateProfilePhoto();
        request.id = inputPhoto;
        getConnectionsManager().sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (error == null) {
                sheet.dismiss();
                if (currentUser != null) {
                    getMessagesController().reloadUser(currentUser.id);
                }
                BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                        IosgramConfig.t("Главная аватарка обновлена", "Main photo updated")).show();
            }
        }));
    }

    /** Star rating sheet (ProfileScreen.swift ratingTap -> StarRatingBottomSheet). */
    private void showStarRatingSheet() {
        if (getContext() == null || userInfo == null || userInfo.stars_rating == null) {
            return;
        }
        Context context = getContext();
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setClipChildren(false);
        content.setClipToPadding(false);

        LimitPreviewView previewView = new LimitPreviewView(
                context, R.drawable.filled_rating_crown, 0, 0, resourceProvider);
        previewView.setHideNegativeValues(dialogId != UserConfig.getInstance(currentAccount).getClientUserId());
        previewView.setStarRating(userInfo.stars_rating);
        previewView.setTranslationY(-AndroidUtilities.dp(14.0f));
        content.addView(previewView, LayoutHelper.createLinear(-1, -2, Gravity.CENTER, 0.0f, 20.0f, 0.0f, 10.0f));

        StarRatingView ratingView = new StarRatingView(context);
        ratingView.setResourcesProvider(resourceProvider);
        ratingView.set(userInfo.stars_rating);
        content.addView(ratingView, LayoutHelper.createLinear(32, 32, Gravity.CENTER, 0.0f, 4.0f, 0.0f, 18.0f));

        BottomSheet.Builder builder = new BottomSheet.Builder(context);
        builder.setCustomView(content);
        showDialog(builder.create());
    }

    private void loadPersonalChannelMessage(TLRPC.Chat channel, int messageId) {
        if (channel == null) {
            return;
        }
        TLRPC.TL_channels_getMessages request = new TLRPC.TL_channels_getMessages();
        request.channel = MessagesController.getInputChannel(channel);
        request.id.add(messageId);
        getConnectionsManager().sendRequest(request, (response, error) -> {
            if (response instanceof TLRPC.messages_Messages) {
                AndroidUtilities.runOnUIThread(() -> {
                    TLRPC.messages_Messages messages = (TLRPC.messages_Messages) response;
                    if (isFinishing() || rootView == null || messages.messages.isEmpty()) {
                        return;
                    }
                    getMessagesController().putUsers(messages.users, false);
                    getMessagesController().putChats(messages.chats, false);
                    MessageObject messageObject = new MessageObject(
                            currentAccount, messages.messages.get(0), false, true);
                    ArrayList<MessageObject> list = new ArrayList<>(1);
                    list.add(messageObject);
                    getMessagesController().dialogMessage.put(-channel.id, list);
                    bindCards(true);
                });
            }
        });
    }

    // =====================================================================
    // Root view: layout, Liquid Glass header, scroll, gestures
    // =====================================================================

    private final class ProfileV2RootView extends FrameLayout implements NestedScrollingParent3 {

        private final NestedScrollingParentHelper nestedHelper = new NestedScrollingParentHelper(this);
        private final OverScroller scroller;

        private final Paint backgroundPaint = new Paint();
        private final Paint pinnedBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pinnedLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint pinnedTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint storyRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint suctionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path suctionPath = new Path();
        private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint badgeTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint namePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint statusPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ratingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint ratingTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint avatarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final RectF islandRect = new RectF();
        private final RectF avatarRect = new RectF();
        private final RectF ratingRect = new RectF();
        private final RectF emojiRect = new RectF();
        private final RectF badgeRect = new RectF();
        private final float[] suctionOut = new float[4];

        private final int storyRingColors[] = new int[]{0xFF33C759, 0xFF00AFF0, 0xFFFF9500};

        private final int touchSlop;
        private final int minFlingVel;
        private final int maxFlingVel;

        // geometry (px)
        private float rowCenterY;
        private float pinnedHeaderBottomY;
        private float restFirstCardTopY;
        private float maxHeaderCardsScroll;

        // gesture state
        private float downTouchX;
        private float downTouchY;
        private float lastTouchX;
        private float lastTouchY;
        private boolean draggingScroll;
        private boolean flinging;
        private boolean tapCandidateOnAvatar;
        private boolean tapCandidateOnRating;
        private boolean tapCandidateOnEmoji;
        private boolean pullCandidate;
        private boolean pulling;
        private int lastScrollerY;

        private org.telegram.ui.Components.AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable emojiStatusDrawable;
        private long boundEmojiStatusId;

        private boolean hasGifts;
        private boolean lastPinnedTextVisible;
        private float lastPinnedAlpha = -1.0f;

        private ValueAnimator scrollAnimator;

        ProfileV2RootView(Context context) {
            super(context);
            setWillNotDraw(false);
            setClipChildren(false);
            setClipToPadding(false);
            scroller = new OverScroller(context);
            ViewConfiguration configuration = ViewConfiguration.get(context);
            touchSlop = configuration.getScaledTouchSlop();
            minFlingVel = configuration.getScaledMinimumFlingVelocity();
            maxFlingVel = configuration.getScaledMaximumFlingVelocity();

            IosFonts.onNewPaint(pinnedBarPaint);
            IosFonts.onNewPaint(pinnedLinePaint);
            IosFonts.onNewPaint(storyRingPaint);
            IosFonts.onNewPaint(suctionPaint);
            IosFonts.onNewPaint(badgePaint);
            IosFonts.onNewPaint(ratingPaint);
            IosFonts.onNewPaint(avatarPaint);
            IosFonts.onNewPaint(pinnedTextPaint);
            IosFonts.onNewPaint(badgeTextPaint);
            IosFonts.onNewPaint(namePaint);
            IosFonts.onNewPaint(statusPaint);
            IosFonts.onNewPaint(ratingTextPaint);

            IosFonts.paintSetTypeface(namePaint, IosFonts.bold());
            IosFonts.paintSetTypeface(statusPaint, IosFonts.regular());
            IosFonts.paintSetTypeface(pinnedTextPaint, IosFonts.semibold());
            IosFonts.paintSetTypeface(badgeTextPaint, IosFonts.semibold());
            IosFonts.paintSetTypeface(ratingTextPaint, IosFonts.semibold());
            storyRingPaint.setStyle(Paint.Style.STROKE);
            pinnedLinePaint.setStrokeWidth(Math.max(1.0f, AndroidUtilities.dpf2(0.55f)));
        }

        void setHasGifts(boolean value) {
            if (hasGifts != value) {
                hasGifts = value;
                invalidate();
            }
        }

        private float avatarCenterY() {
            return rowCenterY + AndroidUtilities.dpf2(AVATAR_RADIUS_DP);
        }

        private float titleRestY() {
            return rowCenterY + AndroidUtilities.dpf2(142.0f);
        }

        private float statusRestY() {
            return rowCenterY + AndroidUtilities.dpf2(168.0f);
        }

        private boolean capsulesVisible() {
            return capsulesRow != null && capsulesRow.getVisibility() == View.VISIBLE;
        }

        private float actionRowTopY() {
            return rowCenterY + AndroidUtilities.dpf2(capsulesVisible() ? 218.0f : 186.0f);
        }

        private float firstCardTopY() {
            boolean actions = actionButtonsRow != null && actionButtonsRow.getVisibility() == View.VISIBLE;
            return actionRowTopY() + AndroidUtilities.dpf2(actions ? 84.0f : 10.0f);
        }

        private float headerShift() {
            return pullOffsetY - scrollOffsetY;
        }

        private float collapseProgress() {
            float range = Math.min(AndroidUtilities.dpf2(190.0f),
                    Math.max(AndroidUtilities.dpf2(150.0f), restFirstCardTopY - pinnedHeaderBottomY));
            return clamp01(scrollOffsetY / range);
        }

        private float suctionProgress() {
            return clamp01(scrollOffsetY / AndroidUtilities.dpf2(135.0f));
        }

        private float pinnedAlpha() {
            return clamp01((collapseProgress() - 0.68f) / 0.28f) * (1.0f - expandProgress);
        }

        // ---------------------------------------------------------------- measure / layout

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            int height = MeasureSpec.getSize(heightMeasureSpec);
            setMeasuredDimension(width, height);

            rowCenterY = AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(28.0f);
            pinnedHeaderBottomY = rowCenterY + AndroidUtilities.dpf2(28.0f);

            backdropView.measure(
                    MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
            photoView.measure(
                    MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));

            int navHeight = AndroidUtilities.dp(44);
            if (backNavBtn.getVisibility() != View.GONE) {
                backNavBtn.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(navHeight, MeasureSpec.EXACTLY));
            }
            if (editNavBtn.getVisibility() != View.GONE) {
                editNavBtn.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(navHeight, MeasureSpec.EXACTLY));
            }
            if (doneNavBtn.getVisibility() != View.GONE) {
                doneNavBtn.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(navHeight, MeasureSpec.EXACTLY));
            }
            int square = MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(44), MeasureSpec.EXACTLY);
            if (moreNavBtn.getVisibility() != View.GONE) {
                moreNavBtn.measure(square, square);
            }
            if (storyNavBtn.getVisibility() != View.GONE) {
                storyNavBtn.measure(square, square);
            }
            if (searchNavBtn.getVisibility() != View.GONE) {
                searchNavBtn.measure(square, square);
            }
            if (capsulesRow.getVisibility() != View.GONE) {
                capsulesRow.measure(MeasureSpec.makeMeasureSpec(width - AndroidUtilities.dp(32), MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(24), MeasureSpec.EXACTLY));
            }
            actionButtonsRow.measure(
                    MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(92), MeasureSpec.AT_MOST));
            cardsStack.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), 0);

            int bottomBar = hasMainTabs
                    ? IosTabBarMetrics.barTopFromBottomPx(AndroidUtilities.navigationBarHeight)
                    : AndroidUtilities.navigationBarHeight;
            sharedMediaLayout.measure(
                    MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.max(AndroidUtilities.dp(240), height - (int) pinnedHeaderBottomY), MeasureSpec.EXACTLY));

            RecyclerListView list = getCurrentInnerMediaListView();
            if (list != null && list.getPaddingBottom() < AndroidUtilities.dp(12) + bottomBar) {
                list.setClipToPadding(false);
                list.setPadding(list.getPaddingLeft(), list.getPaddingTop(), list.getPaddingRight(),
                        bottomBar + AndroidUtilities.dp(12));
            }
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            int width = right - left;
            int height = bottom - top;

            backdropView.layout(0, 0, width, height);
            photoView.layout(0, 0, width, height);

            float shift = headerShift();
            float capsulesTop = rowCenterY + AndroidUtilities.dpf2(186.0f) + shift;
            float actionTop = actionRowTopY() + shift;
            float cardsTop = firstCardTopY() + shift;

            restFirstCardTopY = firstCardTopY();
            maxHeaderCardsScroll = Math.max(0.0f,
                    restFirstCardTopY + cardsStack.getMeasuredHeight() - pinnedHeaderBottomY);
            if (scrollOffsetY > maxHeaderCardsScroll) {
                scrollOffsetY = maxHeaderCardsScroll;
            }

            if (capsulesRow.getVisibility() != View.GONE) {
                int cw = capsulesRow.getMeasuredWidth();
                int cx = (width - cw) / 2;
                int cy = Math.round(capsulesTop);
                capsulesRow.layout(cx, cy, cx + cw, cy + AndroidUtilities.dp(24));
                capsulesRow.setAlpha((1.0f - clamp01(scrollOffsetY / AndroidUtilities.dpf2(110.0f)))
                        * (1.0f - expandProgress * 0.85f));
            }

            int ay = Math.round(actionTop);
            actionButtonsRow.layout(0, ay, width, ay + actionButtonsRow.getMeasuredHeight());
            actionButtonsRow.setAlpha(1.0f - clamp01((scrollOffsetY - AndroidUtilities.dpf2(60.0f)) / AndroidUtilities.dpf2(115.0f)));

            int ky = Math.round(cardsTop);
            cardsStack.layout(0, ky, width, ky + cardsStack.getMeasuredHeight());

            int mediaTop = Math.max(Math.round(pinnedHeaderBottomY), ky + cardsStack.getMeasuredHeight());
            sharedMediaLayout.layout(0, mediaTop, width, mediaTop + sharedMediaLayout.getMeasuredHeight());
            sharedMediaLayout.setPinnedToTop(mediaTop <= Math.round(pinnedHeaderBottomY) + 1);

            layoutNavButtons(width);

            if (!myProfile && searchNavBtn != null) {
                boolean wasShown = searchNavShown;
                float collapse = collapseProgress();
                if (collapse >= 0.98f) {
                    searchNavShown = true;
                } else if (collapse < 0.5f) {
                    searchNavShown = false;
                }
                if (wasShown != searchNavShown) {
                    final View searchButton = searchNavBtn;
                    final boolean show = searchNavShown;
                    searchButton.post(() -> searchButton.animate()
                            .alpha(show ? 1.0f : 0.0f)
                            .scaleX(show ? 1.0f : 0.6f)
                            .scaleY(show ? 1.0f : 0.6f)
                            .setDuration(220L)
                            .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                            .setUpdateListener(animator -> invalidate())
                            .start());
                }
            }

            // Photo morph geometry (collapsed circle -> full-width square + 120dp tail)
            if (photoView != null) {
                photoView.setMorphState(
                        expandProgress,
                        0.0f,
                        width * 0.5f,
                        avatarCenterY() + shift,
                        AndroidUtilities.dpf2(AVATAR_DIAMETER_DP),
                        AndroidUtilities.dpf2(AVATAR_RADIUS_DP),
                        Math.round(pinnedHeaderBottomY));
            }
            if (giftOrbits != null) {
                giftOrbits.setHeaderTransitionState(scrollOffsetY, expandProgress, suctionProgress());
            }
            updateGlassAppearance();
        }

        private void layoutNavButtons(int width) {
            boolean reordering = sharedMediaLayout != null && sharedMediaLayout.isReordering();
            doneNavBtn.setVisibility(reordering ? View.VISIBLE : View.GONE);
            if (reordering) {
                editNavBtn.setVisibility(View.GONE);
                moreNavBtn.setVisibility(View.GONE);
                storyNavBtn.setVisibility(View.GONE);
                searchNavBtn.setVisibility(View.GONE);
            }

            float shift = headerShift();
            int navTop = Math.round(rowCenterY - AndroidUtilities.dpf2(22.0f) + shift);
            int navBottom = navTop + AndroidUtilities.dp(44);

            if (backNavBtn.getVisibility() != View.GONE) {
                backNavBtn.layout(AndroidUtilities.dp(16.0f), navTop,
                        AndroidUtilities.dp(16.0f) + backNavBtn.getMeasuredWidth(), navBottom);
            }
            int right = width - AndroidUtilities.dp(16.0f);
            if (doneNavBtn.getVisibility() != View.GONE) {
                int dw = doneNavBtn.getMeasuredWidth();
                doneNavBtn.layout(right - dw, navTop, right, navBottom);
                right -= dw + AndroidUtilities.dp(8.0f);
            }
            if (moreNavBtn.getVisibility() != View.GONE) {
                int mw = moreNavBtn.getMeasuredWidth();
                moreNavBtn.layout(right - mw, navTop, right, navBottom);
                right -= mw + AndroidUtilities.dp(8.0f);
            }
            if (editNavBtn.getVisibility() != View.GONE) {
                int ew = editNavBtn.getMeasuredWidth();
                editNavBtn.layout(right - ew, navTop, right, navBottom);
                right -= ew + AndroidUtilities.dp(8.0f);
            }
            IosgramProfileV2Views.GlassNavButton leftNav = myProfile ? storyNavBtn : searchNavBtn;
            if (leftNav != null && leftNav.getVisibility() != View.GONE) {
                int lw = leftNav.getMeasuredWidth();
                leftNav.layout(right - lw, navTop, right, navBottom);
            }
        }

        // -------------------------------------------------------------------- draw

        @Override
        protected void dispatchDraw(Canvas canvas) {
            int width = getWidth();
            int height = getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }
            boolean isDark = Theme.isCurrentThemeDark();
            int pageBg = palette != null && palette.hasColorBackdrop
                    ? palette.bottomColor
                    : IosColors.systemGroupedBackground(isDark);
            backgroundPaint.setColor(pageBg);
            canvas.drawRect(0.0f, 0.0f, width, height, backgroundPaint);

            drawChild(canvas, backdropView, getDrawingTime());

            float shift = headerShift();
            float suction = suctionProgress();
            float collapse = collapseProgress();

            // Dynamic island / cutout metaball suction target
            resolveIslandRect(this, width, islandRect);

            float restX = width * 0.5f;
            float restY = avatarCenterY() + shift;
            float restRadius = AndroidUtilities.dpf2(AVATAR_RADIUS_DP);
            IosgramProfileV2Effects.suctionMetrics(suction, restX, restY, restRadius,
                    islandRect.centerX(), islandRect.bottom(), suctionOut);
            float avatarX = suctionOut[0];
            float avatarY = suctionOut[1];
            float avatarScale = suctionOut[2];
            float avatarRadius = restRadius * avatarScale
                    * (musicEngine != null ? musicEngine.getAvatarPulseScale() : 1.0f);

            // Gift orbits: back hemisphere behind the avatar / photo
            if (giftOrbits != null && giftOrbits.hasActiveOrbits()) {
                giftOrbits.stepAndDrawPass(canvas, avatarX, avatarY, Math.max(avatarRadius, restRadius * 0.9f),
                        1.0f - expandProgress * 0.85f, false);
            }

            // Expanded square photo + reflection tail
            if (expandProgress > 0.002f) {
                drawChild(canvas, photoView, getDrawingTime());
            }

            // Collapsed circular avatar + liquid suction neck
            if (expandProgress < 0.98f && avatarReceiver != null) {
                drawCollapsedAvatar(canvas, avatarX, avatarY, avatarRadius, suction, isDark);
            }

            long drawingTime = getDrawingTime();
            if (capsulesRow.getVisibility() == View.VISIBLE) {
                drawChild(canvas, capsulesRow, drawingTime);
            }
            if (actionButtonsRow.getVisibility() == View.VISIBLE) {
                drawChild(canvas, actionButtonsRow, drawingTime);
            }
            drawChild(canvas, cardsStack, drawingTime);
            drawChild(canvas, sharedMediaLayout, drawingTime);

            drawPinnedHeader(canvas, width, isDark, collapse);

            if (giftOrbits != null && giftOrbits.hasActiveOrbits()) {
                giftOrbits.stepAndDrawPass(canvas, avatarX, avatarY, Math.max(avatarRadius, restRadius * 0.9f),
                        1.0f - expandProgress * 0.85f, true);
                giftOrbits.drawAvatarRimLight(canvas, avatarX, avatarY, Math.max(avatarRadius, 4.0f), 1.0f);
            }

            drawMorphingTitleAndStatus(canvas, width, isDark, collapse, shift);

            if (backNavBtn.getVisibility() == View.VISIBLE) {
                drawChild(canvas, backNavBtn, drawingTime);
            }
            if (editNavBtn.getVisibility() == View.VISIBLE) {
                drawChild(canvas, editNavBtn, drawingTime);
            }
            if (moreNavBtn.getVisibility() == View.VISIBLE) {
                drawChild(canvas, moreNavBtn, drawingTime);
            }
            if (storyNavBtn.getVisibility() == View.VISIBLE) {
                drawChild(canvas, storyNavBtn, drawingTime);
            }
            if (searchNavBtn.getVisibility() == View.VISIBLE && searchNavBtn.getAlpha() > 0.01f) {
                drawChild(canvas, searchNavBtn, drawingTime);
            }
            if (doneNavBtn.getVisibility() == View.VISIBLE) {
                drawChild(canvas, doneNavBtn, drawingTime);
            }

            boolean animating = (musicEngine != null && musicEngine.isPlaying())
                    || (giftOrbits != null && giftOrbits.hasActiveOrbits())
                    || !scroller.isFinished();
            if (animating && isAttachedToWindow() && getWindowVisibility() == View.VISIBLE
                    && ApplicationLoader.isScreenOn && !ApplicationLoader.mainInterfacePaused) {
                postInvalidateDelayed(32L);
            }
        }

        private void drawCollapsedAvatar(Canvas canvas, float cx, float cy, float radius, float suction, boolean isDark) {
            boolean forum = currentChat != null && ChatObject.isForum(currentChat);
            float roundRadius = forum ? radius * 0.5f : radius;
            int alpha = Math.round(255.0f * (1.0f - clamp01(expandProgress / 0.18f)));

            // Liquid neck from the Dynamic Island to the shrinking avatar
            if (suction > 0.02f && suction < 0.99f && !forum) {
                IosgramProfileV2Effects.drawSuctionNeck(
                        canvas, suctionPath, suctionPaint,
                        islandRect.centerX(), islandRect.bottom(), (islandRect.right - islandRect.left) * 0.5f,
                        cx, cy, radius, suction,
                        isDark ? 0xFF000000 : 0xFFF2F2F7);
            }

            // Unread story ring
            if (!myProfile && suction < 0.5f && currentChat == null) {
                StoriesController stories = getMessagesController().getStoriesController();
                if (stories.hasUnreadStories(dialogId)) {
                    storyRingPaint.setStrokeWidth(AndroidUtilities.dpf2(2.4f));
                    storyRingPaint.setShader(new LinearGradient(
                            cx - radius, cy - radius, cx + radius, cy + radius,
                            storyRingColors, null, Shader.TileMode.CLAMP));
                    storyRingPaint.setAlpha(Math.round((1.0f - suction / 0.45f) * 255.0f * (alpha / 255.0f)));
                    canvas.drawCircle(cx, cy, radius + AndroidUtilities.dpf2(3.8f), storyRingPaint);
                }
            }

            avatarReceiver.setAlpha(alpha / 255.0f);
            avatarReceiver.setRoundRadius(Math.max(1, Math.round(roundRadius)));
            avatarRect.set(cx - radius, cy - radius, cx + radius, cy + radius);
            avatarReceiver.setImageCoords(avatarRect.left, avatarRect.top, avatarRect.width(), avatarRect.height());
            avatarReceiver.draw(canvas);

            float darken = clamp01((suction - 0.26f) / 0.62f);
            float darkenAlpha = darken * darken * (3.0f - 2.0f * darken);
            if (darkenAlpha > 0.01f) {
                avatarPaint.setColor(Color.BLACK);
                avatarPaint.setAlpha(Math.round(darkenAlpha * 210.0f * (alpha / 255.0f)));
                canvas.drawRoundRect(avatarRect, roundRadius, roundRadius, avatarPaint);
            }
        }

        private void drawPinnedHeader(Canvas canvas, int width, boolean isDark, float collapse) {
            float pinned = pinnedAlpha();
            if (pinned > 0.005f) {
                int barColor = isDark ? 0xE0202022 : 0xE8F7F7F7;
                pinnedBarPaint.setColor(ColorUtils.setAlphaComponent(barColor, Math.round(Color.alpha(barColor) * pinned)));
                canvas.drawRect(0.0f, 0.0f, width, pinnedHeaderBottomY, pinnedBarPaint);
                int lineColor = isDark ? 0x2AFFFFFF : 0x18000000;
                pinnedLinePaint.setColor(ColorUtils.setAlphaComponent(lineColor, Math.round(45.0f * pinned)));
                canvas.drawLine(0.0f, pinnedHeaderBottomY, width, pinnedHeaderBottomY, pinnedLinePaint);

                // Media-tab subtitle crossfade (ProfileScreen.swift mediaCountSubtitle)
                String text = pinnedMediaText;
                boolean visible = !TextUtils.isEmpty(text);
                if (visible) {
                    long age = android.os.SystemClock.uptimeMillis() - pinnedTextChangedAt;
                    float appear = lastPinnedTextVisible ? 1.0f : clamp01(age / 180.0f);
                    if (appear > 0.01f) {
                        IosFonts.paintSetTextSize(pinnedTextPaint, AndroidUtilities.dpf2(11.5f));
                        int color = palette != null && palette.hasColorBackdrop
                                ? palette.textColor
                                : IosColors.secondaryLabel(isDark);
                        pinnedTextPaint.setColor(ColorUtils.setAlphaComponent(color, Math.round(255.0f * pinned * appear)));
                        float baseline = pinnedHeaderBottomY - AndroidUtilities.dpf2(7.0f);
                        canvas.drawText(text, (width - pinnedTextPaint.measureText(text)) * 0.5f, baseline, pinnedTextPaint);
                    }
                }
                lastPinnedTextVisible = visible;
            }
        }

        private void drawMorphingTitleAndStatus(Canvas canvas, int width, boolean isDark, float collapse, float shift) {
            String title = resolvePeerTitle();
            boolean[] online = new boolean[1];
            String status = resolvePeerStatus(online);

            float pinned = clamp01((collapse - 0.68f) / 0.28f);
            float expand = expandProgress;
            float leftNavEdge = AndroidUtilities.dp(16.0f);
            if (backNavBtn.getVisibility() == View.VISIBLE) {
                leftNavEdge = backNavBtn.getRight() + AndroidUtilities.dp(10.0f);
            }
            float pinnedLeft = Math.max(AndroidUtilities.dp(16.0f), leftNavEdge);

            float align = Math.max(expand, smoothstep(0.55f, 1.0f, pinned));
            float nameY = lerp(
                    lerp(titleRestY() - scrollOffsetY * 0.72f, rowCenterY - AndroidUtilities.dpf2(7.0f), pinned),
                    width - AndroidUtilities.dpf2(64.0f),
                    expand);
            float statusY = lerp(
                    lerp(statusRestY() - scrollOffsetY * 0.72f, rowCenterY + AndroidUtilities.dpf2(10.5f), pinned),
                    width - AndroidUtilities.dpf2(34.0f),
                    expand);
            float nameSize = lerp(lerp(AndroidUtilities.dpf2(26.0f), AndroidUtilities.dpf2(17.0f), pinned),
                    AndroidUtilities.dpf2(30.0f), expand);
            float statusSize = lerp(lerp(AndroidUtilities.dpf2(15.5f), AndroidUtilities.dpf2(11.5f), pinned),
                    AndroidUtilities.dpf2(15.0f), expand);

            boolean darkText = palette == null || !palette.hasColorBackdrop;
            int baseText = darkText ? (isDark ? Color.WHITE : Color.BLACK) : Color.WHITE;
            int baseSecondary = darkText
                    ? (isDark ? 0xEBEBEBF5 : 0xD93C3C43)
                    : ColorUtils.setAlphaComponent(Color.WHITE, 214);
            if (online[0]) {
                baseSecondary = isDark ? 0xFF34C759 : 0xFF30B350;
            }

            IosFonts.paintSetTextSize(namePaint, nameSize);
            namePaint.setColor(baseText);

            float textX = lerp(width * 0.5f, Math.max(pinnedLeft, AndroidUtilities.dpf2(TITLE_EXPANDED_INSET_DP)), align);
            float available = align > 0.5f
                    ? width - textX - AndroidUtilities.dp(16.0f)
                    : Math.max(AndroidUtilities.dp(90.0f), width - (Math.max(pinnedLeft, AndroidUtilities.dp(16.0f)) * 2.0f));

            CharSequence name = TextUtils.ellipsize(title, namePaint, available, TextUtils.TruncateAt.END);
            float nameWidth = namePaint.measureText(name, 0, name.length());

            // Emoji status (tappable) right after the name
            long emojiId = resolveEmojiStatusId();
            float emojiSize = AndroidUtilities.dpf2(expand > 0.5f ? 26.0f : (pinned > 0.5f ? 17.0f : 24.0f));
            float emojiGap = AndroidUtilities.dpf2(5.0f);
            float emojiLeft;
            float emojiCy = nameY;
            if (align < 0.5f) {
                float total = nameWidth + (emojiId != 0L ? emojiGap + emojiSize : 0.0f);
                float startX = (width - total) * 0.5f;
                canvas.drawText(name, 0, name.length(), startX,
                        nameY - (namePaint.descent() + namePaint.ascent()) * 0.5f, namePaint);
                emojiLeft = startX + nameWidth + emojiGap;
            } else {
                canvas.drawText(name, 0, name.length(), textX,
                        nameY - (namePaint.descent() + namePaint.ascent()) * 0.5f, namePaint);
                emojiLeft = textX + nameWidth + emojiGap;
            }
            emojiRect.setEmpty();
            if (emojiId != 0L) {
                emojiRect.set(emojiLeft, emojiCy - emojiSize * 0.5f, emojiLeft + emojiSize, emojiCy + emojiSize * 0.5f);
                AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable drawable = emojiStatus(emojiId);
                drawable.setColor(baseText);
                drawable.setBounds(
                        (int) emojiRect.left, (int) emojiRect.top, (int) emojiRect.right, (int) emojiRect.bottom);
                drawable.draw(canvas);
            }

            // Verified / Premium / Scam / Fake badge after the emoji status
            badgeRect.setEmpty();
            String badge = resolveBadgeText();
            if (!TextUtils.isEmpty(badge)) {
                float badgeLeft = emojiRect.isEmpty() ? (align < 0.5f ? (width + nameWidth) * 0.5f : textX + nameWidth) + AndroidUtilities.dpf2(6.0f)
                        : emojiRect.right + AndroidUtilities.dpf2(6.0f);
                drawBadge(canvas, badgeLeft, nameY, badge, resolveBadgeColor(isDark), isDark);
            }

            if (TextUtils.isEmpty(status)) {
                ratingRect.setEmpty();
                return;
            }

            IosFonts.paintSetTextSize(statusPaint, statusSize);
            statusPaint.setColor(baseSecondary);

            // Star rating / boost level pill to the left of the status text
            String pill = resolveStatusPill();
            float pillW = 0.0f;
            float pillH = statusSize + AndroidUtilities.dpf2(8.0f);
            if (!TextUtils.isEmpty(pill)) {
                pillW = statusPaint.measureText(pill) + AndroidUtilities.dpf2(16.0f);
            }

            float statusAvailable = Math.max(AndroidUtilities.dp(40.0f),
                    (align > 0.5f ? width - textX - AndroidUtilities.dp(16.0f) : width * 0.82f) - pillW - AndroidUtilities.dpf2(6.0f));
            CharSequence statusText = TextUtils.ellipsize(status, statusPaint, statusAvailable, TextUtils.TruncateAt.END);
            float statusW = statusPaint.measureText(statusText, 0, statusText.length());

            float groupW = statusW + (pillW > 0.0f ? pillW + AndroidUtilities.dpf2(6.0f) : 0.0f);
            float startX = align > 0.5f ? textX : (width - groupW) * 0.5f;
            float baseline = statusY - (statusPaint.descent() + statusPaint.ascent()) * 0.5f;

            ratingRect.setEmpty();
            if (pillW > 0.0f) {
                ratingRect.set(startX, statusY - pillH * 0.5f, startX + pillW, statusY + pillH * 0.5f);
                int pillBg = isDark ? 0x33FFFFFF : 0x14000000;
                if (!darkText) {
                    pillBg = 0x33FFFFFF;
                }
                ratingPaint.setColor(pillBg);
                canvas.drawRoundRect(ratingRect, pillH * 0.5f, pillH * 0.5f, ratingPaint);
                IosFonts.paintSetTextSize(ratingTextPaint, statusSize - AndroidUtilities.dpf2(0.5f));
                ratingTextPaint.setColor(baseSecondary);
                canvas.drawText(pill, startX + AndroidUtilities.dpf2(8.0f), baseline, ratingTextPaint);
                startX += pillW + AndroidUtilities.dpf2(6.0f);
            }
            canvas.drawText(statusText, 0, statusText.length(), startX, baseline, statusPaint);
        }

        private void drawBadge(Canvas canvas, float left, float centerY, String text, int bgColor, boolean isDark) {
            IosFonts.paintSetTextSize(badgeTextPaint, AndroidUtilities.dpf2(10.5f));
            float textW = badgeTextPaint.measureText(text);
            float height = AndroidUtilities.dpf2(16.0f);
            float width = textW + AndroidUtilities.dpf2(10.0f);
            badgeRect.set(left, centerY - height * 0.5f, left + width, centerY + height * 0.5f);
            badgePaint.setColor(bgColor);
            canvas.drawRoundRect(badgeRect, height * 0.32f, height * 0.32f, badgePaint);
            badgeTextPaint.setColor(Color.WHITE);
            canvas.drawText(text, left + AndroidUtilities.dpf2(5.0f),
                    centerY - (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f, badgeTextPaint);
        }

        private String resolveBadgeText() {
            if (currentUser != null) {
                if (currentUser.scam) {
                    return IosgramConfig.t("Мошенник", "Scam");
                }
                if (currentUser.fake) {
                    return IosgramConfig.t("Фейк", "Fake");
                }
                if (currentUser.verified) {
                    return IosgramConfig.t("Подтверждён", "Verified");
                }
                if (currentUser.premium) {
                    return "Premium";
                }
                return null;
            }
            if (currentChat != null) {
                if (currentChat.scam) {
                    return IosgramConfig.t("Мошенник", "Scam");
                }
                if (currentChat.fake) {
                    return IosgramConfig.t("Фейк", "Fake");
                }
                if (currentChat.verified) {
                    return IosgramConfig.t("Подтверждён", "Verified");
                }
                return null;
            }
            return null;
        }

        private int resolveBadgeColor(boolean isDark) {
            if (currentUser != null && (currentUser.scam || currentUser.fake)
                    || currentChat != null && (currentChat.scam || currentChat.fake)) {
                return IosColors.systemRed(isDark);
            }
            if ((currentUser != null && currentUser.verified) || (currentChat != null && currentChat.verified)) {
                return IosColors.systemBlue(isDark);
            }
            return 0xFFE2A500;
        }

        private String resolveStatusPill() {
            if (userInfo != null && userInfo.stars_rating != null) {
                long stars = userInfo.stars_rating.stars;
                if (stars > 0) {
                    return "★ " + LocaleController.formatNumber(stars, ' ');
                }
            }
            if (currentChat != null && currentChat.level > 0) {
                return IosgramConfig.t("Ур. " + currentChat.level, "Lvl " + currentChat.level);
            }
            return null;
        }

        private long resolveEmojiStatusId() {
            if (currentUser != null) {
                if (getMessagesController().isSuspiciousPeer(currentUser.id)) {
                    return 0L;
                }
                Long id = UserObject.getEmojiStatusDocumentId(currentUser);
                return id != null ? id : 0L;
            }
            if (currentChat != null) {
                return DialogObject.getEmojiStatusDocumentId(currentChat.emoji_status);
            }
            return 0L;
        }

        private AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable emojiStatus(long docId) {
            if (emojiStatusDrawable == null) {
                emojiStatusDrawable = new AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(this, AndroidUtilities.dp(24.0f));
                emojiStatusDrawable.center = true;
                if (isAttachedToWindow()) {
                    emojiStatusDrawable.attach();
                }
            }
            if (boundEmojiStatusId != docId) {
                boundEmojiStatusId = docId;
                if (docId != 0L) {
                    emojiStatusDrawable.set(docId, true);
                } else {
                    emojiStatusDrawable.set((Drawable) null, false);
                }
            }
            return emojiStatusDrawable;
        }

        @Override
        protected boolean verifyDrawable(@NonNull Drawable who) {
            return who == emojiStatusDrawable || super.verifyDrawable(who);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (avatarReceiver != null) {
                avatarReceiver.onAttachedToWindow();
            }
            if (giftOrbits != null) {
                giftOrbits.onAttached();
            }
            if (musicEngine != null) {
                musicEngine.onAttached();
            }
            if (emojiStatusDrawable != null) {
                emojiStatusDrawable.attach();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (avatarReceiver != null) {
                avatarReceiver.onDetachedFromWindow();
            }
            if (giftOrbits != null) {
                giftOrbits.onDetached();
            }
            if (musicEngine != null) {
                musicEngine.onDetached();
            }
            if (emojiStatusDrawable != null) {
                emojiStatusDrawable.detach();
            }
        }

        // ------------------------------------------------------------------ touch

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                if (!scroller.isFinished()) {
                    scroller.abortAnimation();
                }
                if (scrollAnimator != null) {
                    scrollAnimator.cancel();
                    scrollAnimator = null;
                }
                cancelPullAnimator();
                flinging = false;
                downTouchX = lastTouchX = event.getX();
                downTouchY = lastTouchY = event.getY();
                draggingScroll = false;
                pulling = false;
                tapCandidateOnRating = !ratingRect.isEmpty() && ratingRect.contains(downTouchX, downTouchY);
                tapCandidateOnEmoji = !emojiRect.isEmpty() && emojiRect.contains(downTouchX, downTouchY);
                tapCandidateOnAvatar = !tapCandidateOnRating && !tapCandidateOnEmoji
                        && isTouchInsideAvatar(downTouchX, downTouchY)
                        && (giftOrbits == null || !giftOrbits.hasSatelliteNear(downTouchX, downTouchY));
                RecyclerListView list = getCurrentInnerMediaListView();
                pullCandidate = scrollOffsetY <= 0.5f
                        && expandProgress <= 0.02f
                        && (list == null || !list.canScrollVertically(-1))
                        && event.getY() > pinnedHeaderBottomY;
            } else if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                if (tapCandidateOnRating && !draggingScroll && !pulling
                        && ratingRect.contains(event.getX(), event.getY())) {
                    tapCandidateOnRating = false;
                    super.dispatchTouchEvent(event);
                    showStarRatingSheet();
                    return true;
                }
                if (tapCandidateOnEmoji && !draggingScroll && !pulling
                        && emojiRect.contains(event.getX(), event.getY())) {
                    tapCandidateOnEmoji = false;
                    super.dispatchTouchEvent(event);
                    if (currentUser != null && getParentActivity() != null) {
                        presentFragment(new UserInfoActivity());
                    }
                    return true;
                }
            }
            return super.dispatchTouchEvent(event);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            float x = event.getX();
            float y = event.getY();

            if (y <= pinnedHeaderBottomY && (isInsideVisibleView(backNavBtn, x, y)
                    || isInsideVisibleView(editNavBtn, x, y)
                    || isInsideVisibleView(moreNavBtn, x, y)
                    || isInsideVisibleView(storyNavBtn, x, y)
                    || isInsideVisibleView(doneNavBtn, x, y)
                    || (searchNavShown && isInsideVisibleView(searchNavBtn, x, y)))) {
                return false;
            }
            if (action == MotionEvent.ACTION_DOWN && giftOrbits != null && giftOrbits.hasActiveOrbits()
                    && !isTouchInsideSharedMedia(y) && giftOrbits.hasSatelliteNear(x, y)) {
                return true;
            }
            if (!isTouchInsideSharedMedia(downTouchY) && action == MotionEvent.ACTION_MOVE) {
                float dx = x - downTouchX;
                float dy = y - downTouchY;
                // Horizontal swipe across the header spins the 3D orbital rings
                if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.15f
                        && y <= rowCenterY + AndroidUtilities.dpf2(150.0f)
                        && giftOrbits != null && giftOrbits.beginHorizontalSpinDrag(downTouchX, downTouchY)) {
                    draggingScroll = false;
                    tapCandidateOnAvatar = false;
                    return true;
                }
                if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx) * 1.15f) {
                    draggingScroll = true;
                    tapCandidateOnAvatar = false;
                    tapCandidateOnRating = false;
                    tapCandidateOnEmoji = false;
                    lastTouchX = x;
                    lastTouchY = y;
                    initOrTrackVelocity(event);
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            float x = event.getX();
            float y = event.getY();

            if (giftOrbits != null && giftOrbits.hasActiveOrbits()
                    && giftOrbits.onTouchEvent(event, 0.0f, rowCenterY + AndroidUtilities.dpf2(150.0f))) {
                tapCandidateOnAvatar = false;
                invalidate();
                return true;
            }
            initOrTrackVelocity(event);

            if (action == MotionEvent.ACTION_DOWN) {
                lastTouchX = x;
                lastTouchY = y;
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                float dy = lastTouchY - y;
                if (pullCandidate && !draggingScroll && expandProgress <= 0.02f && scrollOffsetY <= 0.5f) {
                    float raw = Math.max(0.0f, y - downTouchY);
                    if (raw > touchSlop) {
                        pulling = true;
                        pullOffsetY = PULL_RUBBER_BAND_DIVISOR * raw / (PULL_RUBBER_BAND_DIVISOR + raw)
                                * (0.55f * 600.0f / PULL_RUBBER_BAND_DIVISOR);
                        requestLayout();
                        invalidate();
                        lastTouchY = y;
                        return true;
                    }
                }
                if (!draggingScroll && Math.abs(y - downTouchY) > touchSlop
                        && Math.abs(y - downTouchY) > Math.abs(x - downTouchX)) {
                    draggingScroll = true;
                    tapCandidateOnAvatar = false;
                    tapCandidateOnRating = false;
                    tapCandidateOnEmoji = false;
                    cancelExpandAnimator();
                }
                if (draggingScroll) {
                    applyScrollDelta(dy);
                }
                lastTouchX = x;
                lastTouchY = y;
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                if (pulling) {
                    handlePullRelease();
                    return true;
                }
                if (!draggingScroll && tapCandidateOnAvatar && isTouchInsideAvatar(x, y)) {
                    recycleVelocity();
                    IosgramProfileV2Activity.this.onAvatarTapped();
                    return true;
                }
                if (expandProgress > 0.0f && expandProgress < 1.0f) {
                    animateExpandTo(expandProgress < 0.36f ? 0.0f : 1.0f);
                } else if (draggingScroll && velocityTracker != null) {
                    velocityTracker.computeCurrentVelocity(1000, maxFlingVel);
                    float velocity = -velocityTracker.getYVelocity();
                    if (Math.abs(velocity) > minFlingVel) {
                        startCoordinatedFling((int) velocity);
                    } else {
                        snapHeader();
                    }
                } else if (draggingScroll) {
                    snapHeader();
                }
                draggingScroll = false;
                tapCandidateOnAvatar = false;
                recycleVelocity();
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                if (pulling) {
                    animatePullTo(0.0f);
                }
                if (expandProgress > 0.0f && expandProgress < 1.0f) {
                    animateExpandTo(expandProgress < 0.5f ? 1.0f : 0.0f);
                }
                draggingScroll = false;
                tapCandidateOnAvatar = false;
                recycleVelocity();
                return true;
            }
            return super.onTouchEvent(event);
        }

        private void handlePullRelease() {
            pulling = false;
            if (pullOffsetY > AndroidUtilities.dp(GALLERY_OPEN_PULL_DP)) {
                animatePullTo(0.0f);
                if (getParentActivity() != null) {
                    // ProfilePull.swift galleryStretch: 32dp opens the fullscreen PhotoViewer
                    openSingleAvatarPhoto();
                }
            } else {
                animatePullTo(0.0f);
            }
        }

        private void animatePullTo(float target) {
            cancelPullAnimator();
            if (Math.abs(pullOffsetY - target) < 0.5f) {
                pullOffsetY = target;
                requestLayout();
                invalidate();
                return;
            }
            ValueAnimator animator = ValueAnimator.ofFloat(pullOffsetY, target);
            pullAnimator = animator;
            animator.setDuration(260L);
            animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            animator.addUpdateListener(valueAnimator -> {
                pullOffsetY = (float) valueAnimator.getAnimatedValue();
                requestLayout();
                invalidate();
            });
            animator.start();
        }

        private void cancelPullAnimator() {
            if (pullAnimator != null) {
                pullAnimator.cancel();
                pullAnimator = null;
            }
        }

        private boolean isTouchInsideAvatar(float x, float y) {
            if (expandProgress > 0.5f) {
                return y > pinnedHeaderBottomY && y < getWidth();
            }
            if (scrollOffsetY > AndroidUtilities.dpf2(85.0f)) {
                return false;
            }
            float radius = AndroidUtilities.dpf2(AVATAR_RADIUS_DP + 4.0f);
            float cx = getWidth() * 0.5f;
            float cy = avatarCenterY() - scrollOffsetY * 0.5f;
            float dx = x - cx;
            float dy = y - cy;
            return dx * dx + dy * dy <= radius * radius;
        }

        private boolean isTouchInsideSharedMedia(float y) {
            return sharedMediaLayout != null && y >= sharedMediaLayout.getTop();
        }

        private void applyScrollDelta(float delta) {
            if (delta == 0.0f) {
                return;
            }
            boolean hasPhoto = (currentUser != null && currentUser.photo != null)
                    || (currentChat != null && currentChat.photo != null);
            if (expandProgress > 0.0f || (delta < 0.0f && scrollOffsetY <= 0.5f && hasPhoto)) {
                float range = Math.max(AndroidUtilities.dpf2(160.0f), getWidth() * 0.55f);
                expandProgress = clamp01(expandProgress - delta / range);
                requestLayout();
                invalidate();
                updateGlassAppearance();
                return;
            }
            if (delta > 0.0f) {
                float remaining = maxHeaderCardsScroll - scrollOffsetY;
                if (remaining > 0.0f) {
                    float consumed = Math.min(delta, remaining);
                    scrollOffsetY += consumed;
                    delta -= consumed;
                    requestLayout();
                    invalidate();
                }
                if (delta <= 0.5f) {
                    return;
                }
                RecyclerListView list = getCurrentInnerMediaListView();
                if (list != null) {
                    list.scrollBy(0, Math.round(delta));
                }
                return;
            }
            RecyclerListView list = getCurrentInnerMediaListView();
            if (list != null && list.canScrollVertically(-1)) {
                list.scrollBy(0, Math.round(delta));
            } else if (scrollOffsetY > 0.0f) {
                scrollOffsetY = Math.max(0.0f, scrollOffsetY + delta);
                requestLayout();
                invalidate();
            }
        }

        /** ProfileScrollSnap.swift: never rest inside the Dynamic Island suction band. */
        private void snapHeader() {
            float target;
            if (scrollOffsetY < AndroidUtilities.dpf2(135.0f)) {
                target = 0.0f;
            } else {
                target = maxHeaderCardsScroll;
            }
            if (Math.abs(scrollOffsetY - target) <= AndroidUtilities.dp(SNAP_REST_EPSILON_DP)) {
                scrollOffsetY = target;
                requestLayout();
                invalidate();
                return;
            }
            if (scrollAnimator != null) {
                scrollAnimator.cancel();
            }
            ValueAnimator animator = ValueAnimator.ofFloat(scrollOffsetY, target);
            scrollAnimator = animator;
            animator.setDuration(240L);
            animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            animator.addUpdateListener(valueAnimator -> {
                scrollOffsetY = (float) valueAnimator.getAnimatedValue();
                requestLayout();
                invalidate();
            });
            animator.start();
        }

        private void startCoordinatedFling(int velocity) {
            scroller.forceFinished(true);
            lastScrollerY = 0;
            flinging = true;
            scroller.fling(0, 0, 0, velocity, 0, 0, -AndroidUtilities.dp(8000), AndroidUtilities.dp(8000));
            postInvalidateOnAnimation();
        }

        @Override
        public void computeScroll() {
            if (flinging && scroller.computeScrollOffset()) {
                int currY = scroller.getCurrY();
                int delta = currY - lastScrollerY;
                lastScrollerY = currY;
                if (delta != 0) {
                    applyScrollDelta(delta);
                }
                if (!scroller.isFinished()) {
                    postInvalidateOnAnimation();
                } else {
                    flinging = false;
                    snapHeader();
                }
            }
        }

        void smoothScrollToPinnedMedia() {
            scroller.forceFinished(true);
            lastScrollerY = 0;
            flinging = true;
            int delta = Math.round(maxHeaderCardsScroll - scrollOffsetY);
            if (Math.abs(delta) > 1) {
                scroller.startScroll(0, 0, 0, delta, 320);
                postInvalidateOnAnimation();
            }
        }

        void smoothScrollToTop() {
            RecyclerListView list = getCurrentInnerMediaListView();
            if (list != null) {
                list.scrollToPosition(0);
            }
            if (scrollOffsetY > 1.0f) {
                scroller.forceFinished(true);
                lastScrollerY = 0;
                flinging = true;
                scroller.startScroll(0, 0, 0, -Math.round(scrollOffsetY), 320);
                postInvalidateOnAnimation();
            }
        }

        // ---------------------------------------------------------- nested scrolling

        @Override
        public boolean onStartNestedScroll(View child, View target, int axes, int type) {
            return (axes & ViewCompat.SCROLL_AXIS_VERTICAL) != 0;
        }

        @Override
        public void onNestedScrollAccepted(View child, View target, int axes, int type) {
            nestedHelper.onNestedScrollAccepted(child, target, axes, type);
            if (!scroller.isFinished()) {
                scroller.abortAnimation();
            }
            flinging = false;
        }

        @Override
        public void onStopNestedScroll(View child, int type) {
            nestedHelper.onStopNestedScroll(child, type);
            if (type == ViewCompat.TYPE_TOUCH) {
                if (expandProgress > 0.0f && expandProgress < 1.0f) {
                    animateExpandTo(expandProgress >= 0.36f ? 1.0f : 0.0f);
                }
                if (scrollOffsetY > 0.0f && scrollOffsetY < maxHeaderCardsScroll - 0.5f) {
                    snapHeader();
                }
            }
        }

        @Override
        public void onNestedPreScroll(View target, int dx, int dy, int[] consumed, int type) {
            if (dy == 0) {
                return;
            }
            if (expandProgress > 0.0f) {
                if (type == ViewCompat.TYPE_TOUCH) {
                    float range = Math.max(AndroidUtilities.dpf2(160.0f), getWidth() * 0.55f);
                    expandProgress = clamp01(expandProgress - dy / range);
                    consumed[1] = dy;
                    requestLayout();
                    invalidate();
                    updateGlassAppearance();
                }
                return;
            }
            float remaining = maxHeaderCardsScroll - scrollOffsetY;
            if (remaining > 0.5f) {
                int consumedY = (int) Math.min(dy, Math.ceil(remaining));
                scrollOffsetY = Math.min(maxHeaderCardsScroll, scrollOffsetY + consumedY);
                consumed[1] = consumedY;
                requestLayout();
                invalidate();
            }
        }

        @Override
        public void onNestedScroll(View target, int dxConsumed, int dyConsumed, int dxUnconsumed, int dyUnconsumed, int type, int[] consumed) {
            if (dyUnconsumed < 0) {
                if (scrollOffsetY > 0.0f) {
                    float delta = Math.max(dyUnconsumed, -scrollOffsetY);
                    scrollOffsetY = Math.max(0.0f, scrollOffsetY + delta);
                    consumed[1] = Math.round(delta);
                    requestLayout();
                    invalidate();
                    return;
                }
                if (type == ViewCompat.TYPE_TOUCH) {
                    boolean hasPhoto = (currentUser != null && currentUser.photo != null)
                            || (currentChat != null && currentChat.photo != null);
                    if (!hasPhoto) {
                        return;
                    }
                    float range = Math.max(AndroidUtilities.dpf2(160.0f), getWidth() * 0.55f);
                    expandProgress = clamp01(expandProgress - dyUnconsumed / range);
                    consumed[1] = dyUnconsumed;
                    requestLayout();
                    invalidate();
                    updateGlassAppearance();
                }
            }
        }

        @Override
        public void onNestedScroll(View target, int dxConsumed, int dyConsumed, int dxUnconsumed, int dyUnconsumed, int type) {
            onNestedScroll(target, dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, type, new int[2]);
        }

        @Override
        public boolean onNestedPreFling(View target, float velocityX, float velocityY) {
            if (velocityY <= 0.0f || scrollOffsetY >= maxHeaderCardsScroll - 1.0f) {
                return false;
            }
            startCoordinatedFling((int) velocityY);
            return true;
        }

        @Override
        public int getNestedScrollAxes() {
            return nestedHelper.getNestedScrollAxes();
        }

        // ------------------------------------------------------------------ helpers

        /** Dynamic Island / display cutout suction target (ProfileCollapse.swift islandRect). */
        private static void resolveIslandRect(View view, int width, RectF out) {
            float half = AndroidUtilities.dp(46.0f);
            out.set(width * 0.5f - half, 0.0f, width * 0.5f + half, AndroidUtilities.dp(36.0f));
            if (Build.VERSION.SDK_INT < 28) {
                return;
            }
            WindowInsets insets = view.getRootWindowInsets();
            if (insets == null) {
                return;
            }
            DisplayCutout cutout = insets.getDisplayCutout();
            if (cutout == null || cutout.getBoundingRects().isEmpty()) {
                return;
            }
            Rect best = null;
            for (Rect rect : cutout.getBoundingRects()) {
                if (rect.top <= AndroidUtilities.dp(24.0f)
                        && Math.abs(rect.exactCenterX() - width * 0.5f) < 0.2f * width) {
                    best = rect;
                    break;
                }
            }
            if (best != null && best.width() > 0 && best.height() > 0) {
                float cutHalf = Math.max(best.width(), AndroidUtilities.dp(92.0f)) * 0.5f;
                float cx = best.exactCenterX();
                out.set(cx - cutHalf, Math.max(0.0f, best.top), cx + cutHalf, best.bottom);
            }
        }

        private boolean isInsideVisibleView(View view, float x, float y) {
            return view != null && view.getVisibility() == View.VISIBLE
                    && x >= view.getLeft() && x <= view.getRight()
                    && y >= view.getTop() && y <= view.getBottom();
        }

        private void initOrTrackVelocity(MotionEvent event) {
            if (velocityTracker == null) {
                velocityTracker = VelocityTracker.obtain();
            }
            velocityTracker.addMovement(event);
        }

        private void recycleVelocity() {
            if (velocityTracker != null) {
                velocityTracker.recycle();
                velocityTracker = null;
            }
        }

        private VelocityTracker velocityTracker;

        private float lerp(float a, float b, float t) {
            return a + (b - a) * t;
        }

        private float clamp01(float value) {
            return value < 0.0f ? 0.0f : (value > 1.0f ? 1.0f : value);
        }

        private float smoothstep(float edge0, float edge1, float x) {
            if (edge1 <= edge0) {
                return x >= edge1 ? 1.0f : 0.0f;
            }
            float t = clamp01((x - edge0) / (edge1 - edge0));
            return t * t * (3.0f - 2.0f * t);
        }
    }
}
