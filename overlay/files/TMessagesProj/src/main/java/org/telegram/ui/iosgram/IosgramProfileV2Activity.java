package org.telegram.ui.iosgram;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Bundle;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ClickableSpan;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.OverScroller;
import androidx.core.graphics.ColorUtils;
import android.graphics.drawable.Drawable;
import androidx.core.view.NestedScrollingParent3;
import androidx.core.view.NestedScrollingParentHelper;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.telegram.PhoneFormat.PhoneFormat;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.NotificationsController;
import org.telegram.messenger.R;
import org.telegram.messenger.SecretChatHelper;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC.TL_error;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_stars.StarsAmount;
import org.telegram.tgnet.tl.TL_stars.TL_starGiftUnique;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.BoostsActivity;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.ChatEditActivity;
import org.telegram.ui.ChatUsersActivity;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.AudioPlayerAlert;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.QRCodeBottomSheet;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ShareAlert;
import org.telegram.ui.Components.SharedMediaLayout;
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
import org.telegram.ui.ios.IosListIcons;
import org.telegram.ui.ios.tabbar.IosTabBarMetrics;
import org.telegram.utils.glass.source.GlassSourceRenderNode;
import org.telegram.tlgen.*;

public class IosgramProfileV2Activity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate, SharedMediaLayout.SharedMediaPreloaderDelegate, SharedMediaLayout.Delegate, SharedMediaLayout.ProfileSharedMediaHost, MainTabsActivity.TabFragmentDelegate {
    private static final Pattern ENTITY_PATTERN = Pattern.compile("(@[A-Za-z0-9_]{3,32}|#[\\p{L}0-9_]{2,64}|https?://[^\\s<>\"']+)");
    public static final String EXTRA_FORCE_PROFILE_V1 = "force_profile_v1";
    private IosgramProfileV2Views.ActionButtonsRowView actionButtonsRow;
    private final AvatarDrawable avatarDrawable;
    private ImageReceiver avatarReceiver;
    private IosgramProfileV2Views.GlassNavButton backNavBtn;
    private IosgramProfileV2Effects.HeaderBackdropView backdropView;
    private IosgramProfileV2Views.BalanceCapsuleView balanceCapsuleView;
    private LinearLayout capsulesRow;
    private LinearLayout cardsStack;
    private long chatId;
    private TLGen_ChatFull chatInfo;
    private TLGen_Chat currentChat;
    private TLGen_User currentUser;
    private long dialogId;
    private IosgramProfileV2Views.GlassNavButton editNavBtn;
    private ValueAnimator expandAnimator;
    private boolean expandPhotoInitially;
    private float expandProgress;
    private ImageReceiver fullPhotoReceiver;
    private ImageReceiver prevPhotoReceiver;
    private ImageReceiver nextPhotoReceiver;
    private long prevPhotoId = Long.MIN_VALUE;
    private long nextPhotoId = Long.MIN_VALUE;
    private final ArrayList<TLRPC.Photo> expandedPhotos = new ArrayList<>();
    private int expandedPhotoIndex;
    private long expandedPhotosDialogId = Long.MIN_VALUE;
    private long expandedPhotosPrimaryId = Long.MIN_VALUE;
    private boolean expandedPhotosLoading;
    private boolean dialogPhotosDirtyWhileViewerOpen;
    private long lastRequestedFullUserPhotoId = Long.MIN_VALUE;
    private IosgramProfileV2OrbitController giftOrbits;
    private boolean hasMainTabs;
    private int lastCardsStateHash;
    private long lastBoundAvatarDialogId = Long.MIN_VALUE;
    private long lastBoundAvatarPhotoId = Long.MIN_VALUE;
    private long lastBoundFullPhotoId = Long.MIN_VALUE;
    private long expandedPhotosAvatarPhotoId = Long.MIN_VALUE;
    private boolean lastBoundFullPhotoIsVideo;
    private boolean lastBoundAvatarIsUser;
    private boolean lastBoundAvatarCircleVideo;
    private double lastBoundFullPhotoVideoTs;
    private boolean lastBoundHasFullPhoto;
    private boolean lastBoundUserPhotoPersonal;
    private TLRPC.FileLocation lastBoundFullVideoFileLocation;
    private boolean lastBoundFullVideoStreamForced;
    private long lastBoundMusicDocId;
    private final org.telegram.utils.glass.source.GlassSourceColor headerFadeColor = new org.telegram.utils.glass.source.GlassSourceColor();
    private boolean contentOverColor;
    private int contentEdgeColor;
    private final Paint contentDividerPaint = new Paint();
    private final Theme.ResourcesProvider contentResourcesProvider = new ContentResourcesProvider();

    private final class ContentResourcesProvider implements Theme.ResourcesProvider, Theme.CardColorProvider {
        @Override
        public int getColor(int key) {
            final int color = Theme.getColor(key, resourceProvider);
            if (!contentOverColor) {
                return color;
            }
            if (key == Theme.key_windowBackgroundWhiteBlackText || key == Theme.key_dialogTextBlack
                    || key == Theme.key_windowBackgroundWhiteBlueText || key == Theme.key_windowBackgroundWhiteBlueText2
                    || key == Theme.key_windowBackgroundWhiteBlueText3 || key == Theme.key_windowBackgroundWhiteBlueText4
                    || key == Theme.key_windowBackgroundWhiteBlueText5 || key == Theme.key_windowBackgroundWhiteBlueText6
                    || key == Theme.key_windowBackgroundWhiteBlueText7 || key == Theme.key_windowBackgroundWhiteBlueButton
                    || key == Theme.key_windowBackgroundWhiteBlueIcon || key == Theme.key_chats_name
                    || key == Theme.key_windowBackgroundWhiteLinkText
                    || key == Theme.key_actionBarDefaultIcon || key == Theme.key_switch2TrackChecked
                    || key == Theme.key_profile_tabSelectedText || key == Theme.key_chat_messageLinkIn
                    || key == Theme.key_telegram_color_text || key == Theme.key_sharedMedia_linkPlaceholderText
                    || key == Theme.key_sharedMedia_startStopLoadIcon
                    || key == Theme.key_inappPlayerTitle || key == Theme.key_inappPlayerPerformer
                    || key == Theme.key_inappPlayerPlayPause || key == Theme.key_telegram_color) {
                return 0xFFFFFFFF;
            } else if (key == Theme.key_chats_attachMessage || key == Theme.key_chats_actionMessage
                    || key == Theme.key_chats_nameMessage_threeLines || key == Theme.key_inappPlayerClose
                    || key == Theme.key_windowBackgroundWhiteBlueHeader || key == Theme.key_windowBackgroundWhiteValueText) {
                return 0xC8FFFFFF;
            } else if (key == Theme.key_profile_creatorIcon || key == Theme.key_chat_inAdminText || key == Theme.key_stickers_menu) {
                return 0x9EFFFFFF;
            } else if (key == Theme.key_profile_tabText) {
                return 0xB3FFFFFF;
            } else if (key == Theme.key_divider) {
                return 0x24FFFFFF;
            } else if (key == Theme.key_chat_linkSelectBackground || key == Theme.key_windowBackgroundWhiteLinkSelection) {
                return 0x33FFFFFF;
            } else if (key == Theme.key_switchTrack) {
                return 0x40FFFFFF;
            } else if (key == Theme.key_emptyListPlaceholder) {
                return 0x1AFFFFFF;
            } else if (key == Theme.key_sharedMedia_linkPlaceholder) {
                return 0x14FFFFFF;
            } else if (key == Theme.key_graySection) {
                return 0x0FFFFFFF;
            } else if (key == Theme.key_avatar_nameInMessageGreen) {
                return 0xFFB8F5B8;
            } else if (key == Theme.key_text_RedRegular) {
                return 0xFFFFB8B8;
            } else if (key == Theme.key_dialogCardShadow) {
                return 0;
            }
            return color;
        }

        @Override
        public int getCardColor() {
            if (!contentOverColor) {
                return Theme.getColor(Theme.key_windowBackgroundWhite, resourceProvider);
            }
            // Match RoundedSectionCard (username/bio/channel sections) over colored profile backdrop.
            return IosgramProfileV2Views.RoundedSectionCard.tintedColor(contentEdgeColor);
        }

        @Override
        public Drawable getDrawable(String drawableKey) {
            return resourceProvider != null ? resourceProvider.getDrawable(drawableKey) : null;
        }

        @Override
        public Paint getPaint(String paintKey) {
            if (contentOverColor && Theme.key_paint_divider.equals(paintKey)) {
                contentDividerPaint.setColor(0x24FFFFFF);
                return contentDividerPaint;
            }
            return resourceProvider != null ? resourceProvider.getPaint(paintKey) : Theme.getThemePaint(paintKey);
        }

        @Override
        public boolean hasGradientService() {
            return resourceProvider != null && resourceProvider.hasGradientService();
        }

        @Override
        public boolean isDark() {
            return resourceProvider != null ? resourceProvider.isDark() : Theme.isCurrentThemeDark();
        }

        @Override
        public void applyServiceShaderMatrix(int w, int h, float translationX, float translationY) {
            if (resourceProvider != null) {
                resourceProvider.applyServiceShaderMatrix(w, h, translationX, translationY);
            } else {
                Theme.applyServiceShaderMatrix(w, h, translationX, translationY);
            }
        }

        @Override
        public android.graphics.ColorFilter getAnimatedEmojiColorFilter() {
            return resourceProvider != null ? resourceProvider.getAnimatedEmojiColorFilter() : Theme.chat_animatedEmojiTextColorFilter;
        }

        @Override
        public Theme.ResourcesProvider getWindowsProvider() {
            return resourceProvider;
        }
    }
    private View headerBlurView;
    private View headerFadeView;
    private org.telegram.utils.glass.fade.GlassFadeBlurredDrawable headerBlurDrawable;
    private org.telegram.utils.glass.fade.GlassFadeBlurredDrawable headerFadeDrawable;
    private IosgramProfileV2Views.GlassNavButton moreNavBtn;
    /** PeerInfoNavigationButtons: own profile — [postStory, "Изм."]; others — swap on pane latch. */
    private IosgramProfileV2Views.GlassNavButton storyNavBtn;
    private IosgramProfileV2Views.GlassNavButton searchNavBtn;
    private boolean searchNavShown;
    private final IosgramProfileV2Model.PaneSetLatch paneSetLatch = new IosgramProfileV2Model.PaneSetLatch();
    private boolean canEditPeer;
    private boolean channelCanPostStories;
    private IosgramProfileV2Views.MusicIslandCapsuleView musicIslandView;
    private boolean myProfile;
    private boolean openCommonChats;
    private boolean openGifts;
    private boolean openGiftsUpgradable;
    private boolean savedProfile;
    private org.telegram.ui.Components.UndoView undoView;
    private StarsController.GiftsList profileGiftsList;
    private ProfileV2RootView rootView;
    private boolean sampledAvatarOnce;
    private final int[] sampledColors;
    private MessagesController.SavedMusicList savedMusicList;
    private float scrollOffsetY;
    private SharedMediaLayout sharedMediaLayout;
    private SharedMediaLayout.SharedMediaPreloader sharedMediaPreloader;
    private final ArrayList<Integer> sortedUsers;
    private long topicId;
    private long userId;
    private TLGen_UserFull userInfo;




    public RecyclerListView getListView() {
        return null;
    }


    public boolean isFragmentOpened() {
        return true;
    }

    public boolean onMemberClick(TLRPC.ChatParticipant chatParticipant, boolean z, boolean z2, View view) {
        return false;
    }






    // «open_gifts» (gift sheets, t.me/…?gifts, «посмотреть в профиле») stays inside Profile V2:
    // SharedMediaLayout builds its gifts/stories containers for any profile fragment exposing dialogId/topicId.
    public static boolean shouldIntercept(ProfileActivity profileActivity) {
        Bundle arguments;
        if (profileActivity == null || !IosConfig.profileV2() || (arguments = profileActivity.getArguments()) == null || arguments.getBoolean(EXTRA_FORCE_PROFILE_V1, false) || arguments.getBoolean("saved", false) || arguments.getBoolean("similar", false) || arguments.getLong("ban_chat_id", 0L) != 0 || arguments.getInt("report_reaction_message_id", 0) != 0 || arguments.getLong("topic_id", 0L) != 0) {
            return false;
        }
        return (arguments.getLong("user_id", 0L) == 0 && arguments.getLong("chat_id", 0L) == 0 && arguments.getLong("dialog_id", 0L) == 0 && !arguments.getBoolean("my_profile", false)) ? false : true;
    }

    public static IosgramProfileV2Activity fromProfileActivity(ProfileActivity profileActivity) {
        Bundle arguments = profileActivity.getArguments();
        IosgramProfileV2Activity v2 = new IosgramProfileV2Activity(arguments != null ? new Bundle(arguments) : new Bundle());
        v2.sharedMediaPreloader = profileActivity.getSharedMediaPreloader();
        v2.chatInfo = profileActivity.getChatInfo();
        v2.userInfo = profileActivity.getUserInfo();
        return v2;
    }

    public IosgramProfileV2Activity(Bundle bundle) {
        super(bundle);
        this.sortedUsers = new ArrayList<>();
        this.avatarDrawable = new AvatarDrawable();
        this.sampledColors = new int[2];
    }

    public long getDialogId() {
        return this.dialogId;
    }

    public long getTopicId() {
        return this.topicId;
    }

    public TLGen_ChatFull getChatInfo() {
        return this.chatInfo;
    }

    public boolean onFragmentCreate() {
        if (this.arguments == null) {
            return false;
        }
        this.userId = this.arguments.getLong("user_id", 0L);
        this.chatId = this.arguments.getLong("chat_id", 0L);
        this.topicId = this.arguments.getLong("topic_id", 0L);
        this.myProfile = this.arguments.getBoolean("my_profile", false);
        this.hasMainTabs = this.arguments.getBoolean("hasMainTabs", false);
        this.openGifts = this.arguments.getBoolean("open_gifts", false);
        this.openGiftsUpgradable = this.arguments.getBoolean("open_gifts_upgradable", false);
        this.savedProfile = this.arguments.getBoolean("saved", false);
        this.openCommonChats = this.arguments.getBoolean("open_common", false);
        this.expandPhotoInitially = this.arguments.getBoolean("expandPhoto", false);
        long clientUserId = this.arguments.getLong("dialog_id", 0L);
        long j = this.userId;
        if (j != 0 || this.chatId != 0 || clientUserId == 0) {
            clientUserId = j;
        } else if (clientUserId > 0) {
            this.userId = clientUserId;
        } else {
            this.chatId = -clientUserId;
            clientUserId = j;
        }
        if (this.myProfile && clientUserId == 0) {
            clientUserId = getUserConfig().getClientUserId();
            this.userId = clientUserId;
        }
        if (clientUserId != 0) {
            this.dialogId = clientUserId;
            if (clientUserId == getUserConfig().getClientUserId()) {
                this.myProfile = true;
            }
            TLGen_User user = getMessagesController().getUser(Long.valueOf(this.userId));
            this.currentUser = user;
            if (user == null && this.myProfile) {
                TLGen_User currentUser = getUserConfig().getCurrentUser();
                this.currentUser = currentUser;
                if (currentUser != null) {
                    getMessagesController().putUser(this.currentUser, true);
                }
            }
            if (this.currentUser == null) {
                TLGen_User userSync = getMessagesStorage().getUserSync(this.userId);
                this.currentUser = userSync;
                if (userSync != null) {
                    getMessagesController().putUser(this.currentUser, true);
                }
            }
            if (this.currentUser == null) {
                this.sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
                return false;
            }
            TLGen_UserFull cachedUserFull = getMessagesController().getUserFull(this.userId);
            if (cachedUserFull != null) {
                this.userInfo = cachedUserFull;
            }
            getMessagesController().loadFullUser(this.currentUser, this.classGuid, true);
        } else {
            long j2 = this.chatId;
            if (j2 != 0) {
                this.dialogId = -j2;
                TLGen_Chat chat = getMessagesController().getChat(Long.valueOf(this.chatId));
                this.currentChat = chat;
                if (chat == null) {
                    TLGen_Chat chatSync = getMessagesStorage().getChatSync(this.chatId);
                    this.currentChat = chatSync;
                    if (chatSync != null) {
                        getMessagesController().putChat(this.currentChat, true);
                    }
                }
                if (this.currentChat == null) {
                    this.sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
                    return false;
                }
                TLGen_ChatFull cachedChatFull = getMessagesController().getChatFull(this.chatId);
                if (cachedChatFull != null) {
                    this.chatInfo = cachedChatFull;
                }
                getMessagesController().loadFullChat(this.chatId, this.classGuid, true);
            } else {
                this.sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
                return false;
            }
        }
        if (this.sharedMediaPreloader != null && this.sharedMediaPreloader.getTopicId() != this.topicId) {
            this.sharedMediaPreloader.onDestroy(this);
            this.sharedMediaPreloader = null;
        }
        if (this.sharedMediaPreloader == null) {
            this.sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
        }
        this.sharedMediaPreloader.addDelegate(this);
        try {
            StarsController.GiftsList profileGiftsList = StarsController.getInstance(this.currentAccount).getProfileGiftsList(this.dialogId);
            this.profileGiftsList = profileGiftsList;
            if (profileGiftsList != null) {
                profileGiftsList.load();
            }
        } catch (Throwable unused) {
        }
        NotificationCenter notificationCenter = getNotificationCenter();
        notificationCenter.addObserver(this, NotificationCenter.updateInterfaces);
        notificationCenter.addObserver(this, NotificationCenter.userInfoDidLoad);
        notificationCenter.addObserver(this, NotificationCenter.chatInfoDidLoad);
        notificationCenter.addObserver(this, NotificationCenter.chatOnlineCountDidLoad);
        notificationCenter.addObserver(this, NotificationCenter.starUserGiftsLoaded);
        notificationCenter.addObserver(this, NotificationCenter.starBalanceUpdated);
        notificationCenter.addObserver(this, NotificationCenter.storiesUpdated);
        notificationCenter.addObserver(this, NotificationCenter.didReceiveNewMessages);
        notificationCenter.addObserver(this, NotificationCenter.mainUserInfoChanged);
        notificationCenter.addObserver(this, NotificationCenter.dialogPhotosUpdate);
        notificationCenter.addObserver(this, NotificationCenter.channelRecommendationsLoaded);
        // Phase 32 #3h: MediaController posts playback events on per-account NotificationCenter, not global.
        notificationCenter.addObserver(this, NotificationCenter.messagePlayingDidStart);
        notificationCenter.addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        notificationCenter.addObserver(this, NotificationCenter.messagePlayingDidReset);
        notificationCenter.addObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        if (this.expandPhotoInitially) {
            this.expandProgress = 1.0f;
        }
        return true;
    }

    public void onFragmentDestroy() {
        detachMusicEngine();
        super.onFragmentDestroy();
        ValueAnimator valueAnimator = this.expandAnimator;
        if (valueAnimator != null) {
            valueAnimator.cancel();
            this.expandAnimator = null;
        }
        NotificationCenter notificationCenter = getNotificationCenter();
        notificationCenter.removeObserver(this, NotificationCenter.updateInterfaces);
        notificationCenter.removeObserver(this, NotificationCenter.userInfoDidLoad);
        notificationCenter.removeObserver(this, NotificationCenter.chatInfoDidLoad);
        notificationCenter.removeObserver(this, NotificationCenter.chatOnlineCountDidLoad);
        notificationCenter.removeObserver(this, NotificationCenter.starUserGiftsLoaded);
        notificationCenter.removeObserver(this, NotificationCenter.starBalanceUpdated);
        notificationCenter.removeObserver(this, NotificationCenter.storiesUpdated);
        notificationCenter.removeObserver(this, NotificationCenter.didReceiveNewMessages);
        notificationCenter.removeObserver(this, NotificationCenter.mainUserInfoChanged);
        notificationCenter.removeObserver(this, NotificationCenter.dialogPhotosUpdate);
        notificationCenter.removeObserver(this, NotificationCenter.channelRecommendationsLoaded);
        notificationCenter.removeObserver(this, NotificationCenter.messagePlayingDidStart);
        notificationCenter.removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        notificationCenter.removeObserver(this, NotificationCenter.messagePlayingDidReset);
        notificationCenter.removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        SharedMediaLayout.SharedMediaPreloader sharedMediaPreloader = this.sharedMediaPreloader;
        if (sharedMediaPreloader != null) {
            sharedMediaPreloader.onDestroy(this);
            sharedMediaPreloader.removeDelegate(this);
        }
        SharedMediaLayout sharedMediaLayout = this.sharedMediaLayout;
        if (sharedMediaLayout != null) {
            sharedMediaLayout.onDestroy();
        }
        IosgramProfileV2OrbitController giftOrbitsController = this.giftOrbits;
        if (giftOrbitsController != null) {
            giftOrbitsController.onDetached();
        }
        ImageReceiver imageReceiver = this.avatarReceiver;
        if (imageReceiver != null) {
            imageReceiver.clearImage();
            imageReceiver.onDetachedFromWindow();
        }
        ImageReceiver imageReceiver2 = this.fullPhotoReceiver;
        if (imageReceiver2 != null) {
            imageReceiver2.clearImage();
            imageReceiver2.onDetachedFromWindow();
        }
        if (this.prevPhotoReceiver != null) {
            this.prevPhotoReceiver.clearImage();
            this.prevPhotoReceiver.onDetachedFromWindow();
        }
        if (this.nextPhotoReceiver != null) {
            this.nextPhotoReceiver.clearImage();
            this.nextPhotoReceiver.onDetachedFromWindow();
        }
        try {
            if (this.backNavBtn != null) this.backNavBtn.setGlassFactory(null, null);
            if (this.editNavBtn != null) this.editNavBtn.setGlassFactory(null, null);
            if (this.moreNavBtn != null) this.moreNavBtn.setGlassFactory(null, null);
            if (this.storyNavBtn != null) this.storyNavBtn.setGlassFactory(null, null);
            if (this.searchNavBtn != null) this.searchNavBtn.setGlassFactory(null, null);
            if (this.musicIslandView != null) this.musicIslandView.setGlassFactory(null, null);
            if (this.balanceCapsuleView != null) this.balanceCapsuleView.setGlassFactory(null, null);
            if (this.actionButtonsRow != null) this.actionButtonsRow.setGlassFactory(null, null);
            if (this.headerBlurView != null) this.headerBlurView.setBackground(null);
            if (this.headerFadeView != null) this.headerFadeView.setBackground(null);
            this.headerBlurDrawable = null;
            this.headerFadeDrawable = null;
            org.telegram.utils.glass.BaseFragmentSimpleGlass sg = getBaseSimpleGlass();
            if (sg != null) sg.release();
        } catch (Throwable ignore) {
        }
    }

    public ActionBar createActionBar(Context context) {
        ActionBar actionBarCreateActionBar = super.createActionBar(context);
        actionBarCreateActionBar.setAddToContainer(false);
        return actionBarCreateActionBar;
    }

                public View createView(Context context) {
        int i;
        int i2;
        TLGen_UserFull userFull;
        int i3;
        int i4;
        this.hasOwnBackground = true;
        if (this.actionBar == null) {
            this.actionBar = createActionBar(context);
        }
        if (this.actionBar != null) {
            this.actionBar.setAddToContainer(false);
            this.actionBar.createMenu();
        }
        if (this.sharedMediaPreloader == null) {
            this.sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
        }
        if (this.currentUser == null && this.userId != 0) {
            TLGen_User user = getMessagesController().getUser(Long.valueOf(this.userId));
            this.currentUser = user;
            if (user == null && this.myProfile) {
                this.currentUser = getUserConfig().getCurrentUser();
            }
        }
        if (this.currentChat == null && this.chatId != 0) {
            this.currentChat = getMessagesController().getChat(Long.valueOf(this.chatId));
        }
        ProfileV2RootView profileV2RootView = new ProfileV2RootView(context);
        this.rootView = profileV2RootView;
        this.fragmentView = profileV2RootView;
        IosgramProfileV2Effects.HeaderBackdropView headerBackdropView = new IosgramProfileV2Effects.HeaderBackdropView(context, this.currentAccount);
        this.backdropView = headerBackdropView;
        this.rootView.addView(headerBackdropView, LayoutHelper.createFrame(-1, -1.0f));
        IosgramProfileV2OrbitController giftOrbitsController = new IosgramProfileV2OrbitController(this.rootView);
        giftOrbitsController.setCurrentAccount(this.currentAccount);
        this.giftOrbits = giftOrbitsController;
        giftOrbitsController.setOnGiftClickListener(new IosgramProfileV2OrbitController.OnGiftClickListener() {
            @Override
            public void onGiftClick(TLGen_SavedStarGift savedStarGift) {
                IosgramProfileV2Activity.this.lambda_createView_0(savedStarGift);
            }
        });
        ImageReceiver imageReceiver = new ImageReceiver(this.rootView);
        this.avatarReceiver = imageReceiver;
        imageReceiver.setCurrentAccount(this.currentAccount);
        imageReceiver.setRoundRadius(AndroidUtilities.dp(60.0f));
        this.fullPhotoReceiver = new ImageReceiver(this.rootView);
        this.fullPhotoReceiver.setCurrentAccount(this.currentAccount);
        this.fullPhotoReceiver.setAllowStartAnimation(true);
        this.prevPhotoReceiver = new ImageReceiver(this.rootView);
        this.prevPhotoReceiver.setCurrentAccount(this.currentAccount);
        this.prevPhotoReceiver.setAllowStartAnimation(false);
        this.nextPhotoReceiver = new ImageReceiver(this.rootView);
        this.nextPhotoReceiver.setCurrentAccount(this.currentAccount);
        this.nextPhotoReceiver.setAllowStartAnimation(false);
        LinearLayout linearLayout = new LinearLayout(context);
        this.capsulesRow = linearLayout;
        linearLayout.setOrientation(0);
        this.capsulesRow.setGravity(17);
        this.capsulesRow.setClipChildren(false);
        this.capsulesRow.setClipToPadding(false);
        IosgramProfileV2Views.MusicIslandCapsuleView musicIslandCapsuleView = new IosgramProfileV2Views.MusicIslandCapsuleView(context);
        this.musicIslandView = musicIslandCapsuleView;
        musicIslandCapsuleView.setAccount(this.currentAccount);
        musicIslandCapsuleView.setPeerDialogId(this.dialogId);
        musicIslandCapsuleView.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda62
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramProfileV2Activity.this.lambda_createView_1(view);
            }
        });
        this.musicIslandView.setOnSeekListener(new IosgramProfileV2Views.MusicIslandCapsuleView.OnSeekListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda63
            @Override // org.telegram.ui.iosgram.IosgramProfileV2Views.MusicIslandCapsuleView.OnSeekListener
            public final void onSeek(float f) {
                IosgramProfileV2Activity.this.lambda_createView_2(f);
            }
        });
        this.musicIslandView.setOnLongPressPlaylist(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda64
            @Override // java.lang.Runnable
            public final void run() {
                IosgramProfileV2Activity.this.openProfileMusicPlaylist();
            }
        });
        this.capsulesRow.addView(this.musicIslandView, LayoutHelper.createLinear(-2, 24));
        IosgramProfileV2Views.BalanceCapsuleView balanceCapsuleView = new IosgramProfileV2Views.BalanceCapsuleView(context);
        this.balanceCapsuleView = balanceCapsuleView;
        balanceCapsuleView.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda65
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramProfileV2Activity.this.lambda_createView_3(view);
            }
        });
        this.capsulesRow.addView(this.balanceCapsuleView, LayoutHelper.createLinear(-2, 24, 8.0f, 0.0f, 0.0f, 0.0f));
        this.rootView.addView(this.capsulesRow, LayoutHelper.createFrame(-1, 24, 48));
        IosgramProfileV2Views.ActionButtonsRowView actionButtonsRowView = new IosgramProfileV2Views.ActionButtonsRowView(context);
        this.actionButtonsRow = actionButtonsRowView;
        this.rootView.addView(actionButtonsRowView, LayoutHelper.createFrame(-1, 74, 48));
        LinearLayout linearLayout2 = new LinearLayout(context);
        this.cardsStack = linearLayout2;
        linearLayout2.setOrientation(1);
        this.cardsStack.setClipChildren(false);
        this.cardsStack.setClipToPadding(false);
        this.cardsStack.setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), 0);
        this.cardsStack.setVisibility(View.GONE);
        this.rootView.addView(this.cardsStack, LayoutHelper.createFrame(-1, -2, 48));
        // Phase 32 #3f: on own profile open Publications (TAB_STORIES = 8), never Saved Messages (TAB_PHOTOVIDEO = 0).
        final int initialTab = this.openCommonChats ? 6
                : (this.openGifts ? SharedMediaLayout.TAB_GIFTS
                : (this.myProfile ? SharedMediaLayout.TAB_STORIES : -1));
        final int commonChatsCount = this.userInfo != null ? this.userInfo.common_chats_count : 0;
        org.telegram.utils.glass.BaseFragmentSimpleGlass simpleGlass = null;
        try {
            simpleGlass = getBaseSimpleGlass();
        } catch (Throwable ignore) {
            simpleGlass = null;
        }
        final org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory glassFactory =
                simpleGlass != null ? simpleGlass.factory : null;
        SharedMediaLayout mediaView = new SharedMediaLayout(context, this.dialogId, this.sharedMediaPreloader, commonChatsCount, this.sortedUsers, this.chatInfo, this.userInfo, initialTab, -1, this, this, 1, this.contentResourcesProvider, glassFactory) { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity.1
            @Override
            public boolean addActionButtons() {
                return false;
            }

            @Override
            public boolean isSelf() {
                return IosgramProfileV2Activity.this.myProfile;
            }

            @Override
            protected boolean isStoriesView() {
                return IosgramProfileV2Activity.this.myProfile;
            }

            @Override
            protected int getInitialTab() {
                if (IosgramProfileV2Activity.this.openCommonChats) return 6;
                if (IosgramProfileV2Activity.this.openGifts) return SharedMediaLayout.TAB_GIFTS;
                if (IosgramProfileV2Activity.this.myProfile) return SharedMediaLayout.TAB_STORIES;
                return super.getInitialTab();
            }

            @Override
            protected void onSelectedTabChanged() {
                IosgramProfileV2Activity.this.updateSelectedMediaTabText();
                IosgramProfileV2Activity.this.applyNavBarVisibility();
            }
        };
        this.sharedMediaLayout = mediaView;
        if (this.sharedMediaPreloader != null && this.sharedMediaPreloader.isMediaWasLoaded()) {
            final int[] counts = this.sharedMediaPreloader.getLastMediaCount();
            if (counts != null) {
                mediaView.setNewMediaCounts(counts);
            }
        }
        mediaView.setOnTopPanelShiftChanged(() -> {
            if (this.rootView != null) {
                this.rootView.requestLayout();
                this.rootView.invalidate();
            }
        });
        this.rootView.addView(mediaView, LayoutHelper.createFrame(-1, -1, 48));

        // Phase 35: progressive blur header matching Profile 1 (headerBlurView over cards, headerFadeView over media pages below tabs)
        this.headerFadeView = new View(context);
        this.headerFadeView.setClickable(false);
        this.headerFadeView.setFocusable(false);
        this.headerFadeView.setAlpha(0.0f);
        this.sharedMediaLayout.addPagesOverlay(this.headerFadeView, 0);
        this.headerBlurView = new View(context);
        this.headerBlurView.setClickable(false);
        this.headerBlurView.setFocusable(false);
        this.headerBlurView.setAlpha(0.0f);
        this.rootView.addView(this.headerBlurView, LayoutHelper.createFrame(-1, 88, 48));

        // Root profile tab shows QR on the left; pushed profiles (including My Profile from Settings) show Back.
        final int leftIcon = (this.hasMainTabs && this.myProfile)
                ? IosgramProfileV2Views.GlassNavButton.ICON_QR
                : IosgramProfileV2Views.GlassNavButton.ICON_BACK;
        this.backNavBtn = new IosgramProfileV2Views.GlassNavButton(context, leftIcon, null);
        this.backNavBtn.setOnClickListener(view2 -> IosgramProfileV2Activity.this.lambda_createView_4(view2));
        if (this.hasMainTabs && !this.myProfile) {
            this.backNavBtn.setVisibility(8);
        }
        this.rootView.addView(this.backNavBtn, LayoutHelper.createFrame(-2, 44, 8388659));

        // Telegram-iOS Common.Edit ("Изм." in RU, "Edit" in EN).
        this.editNavBtn = new IosgramProfileV2Views.GlassNavButton(context, 0, IosgramConfig.t("Изм.", "Edit"));
        this.editNavBtn.setOnClickListener(view2 -> IosgramProfileV2Activity.this.lambda_createView_5(view2));
        this.editNavBtn.setOnLongClickListener(view2 -> {
            IosgramProfileV2Activity.this.showMoreMenu(view2);
            return true;
        });
        this.rootView.addView(this.editNavBtn, LayoutHelper.createFrame(-2, 44, 8388661));

        this.moreNavBtn = new IosgramProfileV2Views.GlassNavButton(context, IosgramProfileV2Views.GlassNavButton.ICON_MORE, null);
        this.moreNavBtn.setOnClickListener(view2 -> IosgramProfileV2Activity.this.lambda_createView_6(view2));
        this.rootView.addView(this.moreNavBtn, LayoutHelper.createFrame(44, 44, 8388661));

        this.storyNavBtn = new IosgramProfileV2Views.GlassNavButton(context, IosgramProfileV2Views.GlassNavButton.ICON_STORY, null);
        this.storyNavBtn.setContentDescription(IosgramConfig.t("Опубликовать историю", "Post Story"));
        this.storyNavBtn.setOnClickListener(v -> this.openStoryRecorder());
        this.storyNavBtn.setVisibility(8);
        this.rootView.addView(this.storyNavBtn, LayoutHelper.createFrame(44, 44, 8388661));

        this.searchNavBtn = new IosgramProfileV2Views.GlassNavButton(context, IosgramProfileV2Views.GlassNavButton.ICON_SEARCH, null);
        this.searchNavBtn.setContentDescription(IosgramConfig.t("Поиск", "Search"));
        this.searchNavBtn.setOnClickListener(v -> this.openChatSearch());
        this.searchNavBtn.setAlpha(0.0f);
        this.searchNavBtn.setVisibility(8);
        this.rootView.addView(this.searchNavBtn, LayoutHelper.createFrame(44, 44, 8388661));

        this.undoView = new org.telegram.ui.Components.UndoView(context, null, false, this.resourceProvider);
        this.rootView.addView(this.undoView, LayoutHelper.createFrame(-1, -2.0f, 83, 8.0f, 0.0f, 8.0f, 8.0f));

        // Phase 32 #3c: wire live Liquid Glass (BaseFragmentSimpleGlass + GlassEngine) across Profile v2 controls
        if (simpleGlass != null) {
            try {
                this.glassEngine.setRoot(this.rootView);
                simpleGlass.setViews(this.rootView, (View) null, this.resourceProvider);
                simpleGlass.setCapture((canvas, bounds) -> {
                    if (this.rootView != null) this.rootView.drawGlassBackdrop(canvas, bounds);
                });
                this.headerFadeColor.setColor(Theme.getColor(Theme.key_windowBackgroundGray));
                if (this.headerBlurView != null) {
                    final android.graphics.drawable.Drawable blurD = simpleGlass.createActionBarFadeDrawable(this.headerBlurView);
                    if (blurD instanceof org.telegram.utils.glass.fade.GlassFadeBlurredDrawable) {
                        this.headerBlurDrawable = (org.telegram.utils.glass.fade.GlassFadeBlurredDrawable) blurD;
                        this.headerBlurDrawable.setOverlayColorSource(this.headerFadeColor);
                    }
                    this.headerBlurView.setBackground(blurD);
                }
                if (this.headerFadeView != null) {
                    final android.graphics.drawable.Drawable fadeD = simpleGlass.createActionBarFadeDrawable(this.headerFadeView);
                    if (fadeD instanceof org.telegram.utils.glass.fade.GlassFadeBlurredDrawable) {
                        this.headerFadeDrawable = (org.telegram.utils.glass.fade.GlassFadeBlurredDrawable) fadeD;
                        this.headerFadeDrawable.setOverlayColorSource(this.headerFadeColor);
                    }
                    this.headerFadeView.setBackground(fadeD);
                }
                final org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProvider navProvider =
                        org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl.mainTabs(this.resourceProvider);
                final org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProvider tabsProvider =
                        org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl.topPanelTabs(this.resourceProvider);
                if (this.backNavBtn != null) this.backNavBtn.setGlassFactory(simpleGlass.factory, navProvider);
                if (this.editNavBtn != null) this.editNavBtn.setGlassFactory(simpleGlass.factory, navProvider);
                if (this.moreNavBtn != null) this.moreNavBtn.setGlassFactory(simpleGlass.factory, navProvider);
                if (this.storyNavBtn != null) this.storyNavBtn.setGlassFactory(simpleGlass.factory, navProvider);
                if (this.searchNavBtn != null) this.searchNavBtn.setGlassFactory(simpleGlass.factory, navProvider);
                if (this.musicIslandView != null) this.musicIslandView.setGlassFactory(simpleGlass.factory, navProvider);
                if (this.balanceCapsuleView != null) this.balanceCapsuleView.setGlassFactory(simpleGlass.factory, navProvider);
                if (this.actionButtonsRow != null) this.actionButtonsRow.setGlassFactory(simpleGlass.factory, navProvider);
                if (this.sharedMediaLayout != null) {
                    this.sharedMediaLayout.setTabsGlass(simpleGlass.factory, tabsProvider);
                    this.sharedMediaLayout.setPagesGlassEngine(this.glassEngine);
                }
            } catch (Throwable ignore) {
            }
        }

        refreshAll(true);
        return this.rootView;
    }

        public void lambda_createView_0(TLGen_SavedStarGift savedStarGift) {
        if (getContext() == null) {
            return;
        }
        new StarGiftSheet(getContext(), this.currentAccount, this.dialogId, this.resourceProvider).set(savedStarGift, this.profileGiftsList).show();
    }

        public void lambda_createView_1(View view) {
        toggleProfileMusicPlayback();
    }

        public void lambda_createView_2(float f) {
        MediaController mediaController = MediaController.getInstance();
        MessageObject playingMessageObject = mediaController.getPlayingMessageObject();
        if (playingMessageObject != null) {
            mediaController.seekToProgress(playingMessageObject, f);
            IosgramProfileMusicEngine.getInstance().clear();
            this.musicIslandView.invalidate();
        }
    }

        public void lambda_createView_3(View view) {
        presentFragment(new StarsIntroActivity());
    }

        public void lambda_createView_4(View view) {
        if (this.expandProgress > 0.5f) {
            animateExpandTo(0.0f);
        } else if (this.hasMainTabs && this.myProfile) {
            openPeerQrSheet();
        } else {
            finishFragment();
        }
    }

        public void lambda_createView_5(View view) {
        openEditScreen();
    }

        public void lambda_createView_6(View view) {
        showMoreMenu(this.moreNavBtn);
    }

    private boolean musicEngineAttached;
    private boolean profileResumed;

    private final Runnable musicAnalysisWake = () -> {
        if (this.rootView != null) {
            this.rootView.postInvalidateOnAnimation();
        }
    };

    private void attachMusicEngine() {
        if (!musicEngineAttached) {
            musicEngineAttached = true;
            IosgramProfileMusicEngine engine = IosgramProfileMusicEngine.getInstance();
            engine.setOnAnalysisListener(musicAnalysisWake);
            engine.attach();
        }
    }

    private void detachMusicEngine() {
        if (musicEngineAttached) {
            musicEngineAttached = false;
            IosgramProfileMusicEngine engine = IosgramProfileMusicEngine.getInstance();
            engine.setOnAnalysisListener(null);
            engine.release();
        }
    }

    public void onPause() {
        profileResumed = false;
        IosgramProfileV2Effects.HeaderBackdropView backdrop = this.backdropView;
        if (backdrop != null) backdrop.setMusicClubActive(false);
        detachMusicEngine();
        super.onPause();
    }

    public void onResume() {
        super.onResume();
        profileResumed = true;
        attachMusicEngine();
        if (this.rootView != null) {
            this.rootView.onMusicResume();
        }
        SharedMediaLayout sharedMediaLayout = this.sharedMediaLayout;
        if (sharedMediaLayout != null) {
            sharedMediaLayout.updateAdapters();
        }
        refreshAll(false);
        if (!PhotoViewer.getInstance().isVisible()) {
            restoreAvatarReceiversVisible(null);
        }
        if (this.rootView != null) {
            this.rootView.settleExpandAndStretchIfIdle(true);
        }
        if (this.glassEngine != null && this.rootView != null && this.rootView.isAttachedToWindow()) {
            this.glassEngine.invalidate();
        }
    }

    private void refreshAll(boolean z) {
        if (this.rootView == null) {
            return;
        }
        if (this.userId != 0) {
            TLGen_User user = getMessagesController().getUser(Long.valueOf(this.userId));
            if (user != null) {
                this.currentUser = user;
            }
            TLGen_UserFull userFull = getMessagesController().getUserFull(this.userId);
            if (userFull != null) {
                this.userInfo = userFull;
            }
        } else if (this.chatId != 0) {
            TLGen_Chat chat = getMessagesController().getChat(Long.valueOf(this.chatId));
            if (chat != null) {
                this.currentChat = chat;
            }
            TLGen_ChatFull chatFull = getMessagesController().getChatFull(this.chatId);
            if (chatFull != null) {
                this.chatInfo = chatFull;
            }
        }
        bindAvatarAndBackdrop();
        bindCapsules();
        bindNavAndActionButtons();
        bindCardsIfNeeded(z);
        syncOrbitGifts();
        this.rootView.requestLayout();
        this.rootView.invalidate();
    }

    private boolean shouldShowGiftOrbits() {
        boolean isUser = this.currentUser != null;
        boolean isBot = isUser && this.currentUser.bot;
        boolean isChannel = this.currentChat != null && ChatObject.isChannel(this.currentChat) && !this.currentChat.megagroup;
        boolean isGroup = this.currentChat != null && !isChannel;
        return IosgramProfileV2Model.showsGiftOrbits(isUser, false, this.myProfile, isChannel, isBot, isGroup, this.savedProfile);
    }

    private int giftPinLimit() {
        try {
            return Math.max(1, getMessagesController().config.stargiftsPinnedToTopLimit.get());
        } catch (Throwable ignore) {
            return 6;
        }
    }

    private void syncOrbitGifts() {
        IosgramProfileV2OrbitController giftOrbitsController = this.giftOrbits;
        if (giftOrbitsController == null) {
            return;
        }
        long wornGiftId = 0;
        if (this.currentUser != null && !getMessagesController().isSuspiciousPeer(this.currentUser.id) && this.currentUser.emoji_status instanceof TLRPC.TL_emojiStatusCollectible) {
            wornGiftId = ((TLRPC.TL_emojiStatusCollectible) this.currentUser.emoji_status).collectible_id;
        } else if (this.currentChat != null && this.currentChat.emoji_status instanceof TLRPC.TL_emojiStatusCollectible) {
            wornGiftId = ((TLRPC.TL_emojiStatusCollectible) this.currentChat.emoji_status).collectible_id;
        }
        giftOrbitsController.bindGifts(this.profileGiftsList, wornGiftId, shouldShowGiftOrbits(), giftPinLimit());
    }

    private TLRPC.Photo pickProfileFullPhoto() {
        if (this.currentUser != null && this.expandedPhotosDialogId == this.dialogId && !this.expandedPhotos.isEmpty()) {
            final int idx = Math.max(0, Math.min(this.expandedPhotoIndex, this.expandedPhotos.size() - 1));
            final TLRPC.Photo ep = this.expandedPhotos.get(idx);
            if (ep instanceof TLRPC.TL_photo) {
                final boolean isPersonal = this.currentUser.photo != null && this.currentUser.photo.personal;
                if (!isPersonal || (this.userInfo != null && this.userInfo.personal_photo != null && ep.id == this.userInfo.personal_photo.id)) {
                    return ep;
                }
            }
        }
        if (this.currentUser != null && this.userInfo != null) {
            final long photoId = this.currentUser.photo != null ? this.currentUser.photo.photo_id : 0L;
            final boolean isPersonal = this.currentUser.photo != null && this.currentUser.photo.personal;
            if (isPersonal && this.userInfo.personal_photo instanceof TLRPC.TL_photo) {
                return this.userInfo.personal_photo;
            }
            if (this.userInfo.profile_photo instanceof TLRPC.TL_photo
                    && (photoId == 0L || this.userInfo.profile_photo.id == photoId)) {
                return this.userInfo.profile_photo;
            }
            if (this.userInfo.fallback_photo instanceof TLRPC.TL_photo
                    && photoId != 0L && this.userInfo.fallback_photo.id == photoId) {
                return this.userInfo.fallback_photo;
            }
            if (photoId == 0L) {
                if (this.userInfo.profile_photo instanceof TLRPC.TL_photo) {
                    return this.userInfo.profile_photo;
                }
                if (this.userInfo.personal_photo instanceof TLRPC.TL_photo) {
                    return this.userInfo.personal_photo;
                }
                if (this.userInfo.fallback_photo instanceof TLRPC.TL_photo) {
                    return this.userInfo.fallback_photo;
                }
            }
        } else if (this.currentChat != null && this.chatInfo != null
                && this.chatInfo.chat_photo instanceof TLRPC.TL_photo) {
            return this.chatInfo.chat_photo;
        }
        return null;
    }

    private static TLRPC.VideoSize pickLargestNonFrameVideoSize(TLRPC.Photo photo) {
        if (photo == null || photo.video_sizes == null || photo.video_sizes.isEmpty()) {
            return null;
        }
        TLRPC.VideoSize best = null;
        for (int i = 0; i < photo.video_sizes.size(); i++) {
            final TLRPC.VideoSize vs = photo.video_sizes.get(i);
            if (vs == null || "f".equals(vs.type)) {
                continue;
            }
            if (best == null || vs.w > best.w || (vs.w == best.w && vs.size > best.size)) {
                best = vs;
            }
        }
        return best;
    }

    private void bindAvatarAndBackdrop() {
        boolean z = false;
        int bgColor2 = 0;
        int bgColor1 = 0;
        if (this.avatarReceiver == null || this.backdropView == null) {
            return;
        }
        boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
        int pageBg = Theme.getColor(Theme.key_windowBackgroundGray);
        final String avatarParent = "avatar_" + this.dialogId;
        final boolean viewerVisible = PhotoViewer.getInstance().isVisible();
        if (this.currentUser != null) {
            this.avatarDrawable.setInfo(this.currentAccount, this.currentUser);
            final boolean hasUserPhoto = hasValidUserPhoto();
            final long photoId = hasUserPhoto ? this.currentUser.photo.photo_id : 0L;
            final boolean isPersonal = hasUserPhoto && this.currentUser.photo.personal;
            if (this.expandedPhotosDialogId != this.dialogId
                    || (photoId != 0L && this.expandedPhotosAvatarPhotoId != Long.MIN_VALUE && this.expandedPhotosAvatarPhotoId != photoId)
                    || (!hasUserPhoto && !this.expandedPhotos.isEmpty())) {
                if (this.expandedPhotosDialogId != Long.MIN_VALUE && this.expandedPhotosDialogId != this.dialogId) {
                    clearExpandedPhotosState();
                } else if (photoId != 0L && this.expandedPhotosAvatarPhotoId != Long.MIN_VALUE && this.expandedPhotosAvatarPhotoId != photoId) {
                    clearExpandedPhotosState();
                } else if (!hasUserPhoto && !this.expandedPhotos.isEmpty()) {
                    clearExpandedPhotosState();
                }
            }
            final TLRPC.Photo fullPhoto = pickProfileFullPhoto();
            final boolean hasFullPhoto = fullPhoto != null;
            final TLRPC.VideoSize fullVideoSize = pickLargestNonFrameVideoSize(fullPhoto);
            final boolean userHasVideoFlag = hasUserPhoto && this.currentUser.photo.has_video;
            final long fullPhotoId = fullPhoto != null ? fullPhoto.id : photoId;
            final boolean fullIsVideo = fullVideoSize != null || (!hasFullPhoto && userHasVideoFlag);
            final double fullVideoTs = fullVideoSize != null ? fullVideoSize.video_start_ts : 0.0;
            final ImageLocation bigLocCheck = (hasUserPhoto && this.currentUser.photo.photo_big != null)
                    ? ImageLocation.getForUserOrChat(this.currentUser, ImageLocation.TYPE_BIG) : null;
            final ImageLocation smallLocCheck = hasUserPhoto
                    ? ImageLocation.getForUserOrChat(this.currentUser, ImageLocation.TYPE_SMALL) : null;
            final ImageLocation videoBigLocCheck = userHasVideoFlag
                    ? ImageLocation.getForUserOrChat(this.currentUser, ImageLocation.TYPE_VIDEO_BIG) : null;
            final boolean allowCircleVideo = (bigLocCheck != null || smallLocCheck != null)
                    && hasFullPhoto && videoBigLocCheck != null
                    && fullVideoSize != null && fullVideoTs <= 0.0
                    && org.telegram.messenger.SharedConfig.isAutoplayGifs();
            final boolean avatarUnchanged = this.lastBoundAvatarIsUser
                    && this.lastBoundAvatarDialogId == this.currentUser.id
                    && this.lastBoundAvatarPhotoId == photoId
                    && this.lastBoundUserPhotoPersonal == isPersonal
                    && this.lastBoundAvatarCircleVideo == allowCircleVideo
                    && this.avatarReceiver.hasImageSet();
            final boolean browsingOtherExpanded = this.expandProgress > 0.05f
                    && this.expandedPhotoIndex > 0
                    && this.expandedPhotoIndex < this.expandedPhotos.size()
                    && avatarUnchanged;
            final boolean fullUnchanged = browsingOtherExpanded
                    || (this.lastBoundAvatarIsUser
                    && this.lastBoundAvatarDialogId == this.currentUser.id
                    && this.lastBoundHasFullPhoto == hasFullPhoto
                    && this.lastBoundFullPhotoId == fullPhotoId
                    && this.lastBoundFullPhotoIsVideo == fullIsVideo
                    && Double.compare(this.lastBoundFullPhotoVideoTs, fullVideoTs) == 0
                    && (!hasFullPhoto && !hasUserPhoto ? true : this.fullPhotoReceiver.hasImageSet()));
            if (photoId != 0L && this.userInfo != null && !isPersonal
                    && this.userInfo.profile_photo instanceof TLRPC.TL_photo
                    && this.userInfo.profile_photo.id != photoId
                    && this.lastRequestedFullUserPhotoId != photoId) {
                this.lastRequestedFullUserPhotoId = photoId;
                getMessagesController().loadFullUser(this.currentUser, this.classGuid, true);
            }
            if (!avatarUnchanged || !fullUnchanged) {
                this.lastBoundAvatarIsUser = true;
                this.lastBoundAvatarDialogId = this.currentUser.id;
                this.lastBoundAvatarPhotoId = photoId;
                this.lastBoundUserPhotoPersonal = isPersonal;
                this.lastBoundAvatarCircleVideo = allowCircleVideo;
                this.avatarReceiver.setRoundRadius(AndroidUtilities.dp(60.0f));
                if ((hasUserPhoto && this.currentUser.photo.photo_big != null) || fullPhoto != null) {
                    if (!avatarUnchanged) {
                        if (bigLocCheck != null || smallLocCheck != null) {
                            if (allowCircleVideo) {
                                this.avatarReceiver.setAllowStartAnimation(true);
                                this.avatarReceiver.setAutoRepeat(1);
                                this.avatarReceiver.setImage(videoBigLocCheck, "avatar", bigLocCheck != null ? bigLocCheck : smallLocCheck, "138_138",
                                        smallLocCheck, "50_50", this.avatarDrawable, 0, "mp4", this.currentUser, 0);
                            } else {
                                this.avatarReceiver.setImage(bigLocCheck != null ? bigLocCheck : smallLocCheck, "138_138", smallLocCheck, "50_50",
                                        this.avatarDrawable, this.currentUser, 0);
                            }
                        } else {
                            final TLRPC.PhotoSize thumb = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(fullPhoto.sizes, 640);
                            patchPhotoSizeLocation(thumb, fullPhoto);
                            this.avatarReceiver.setImage(ImageLocation.getForPhoto(thumb, fullPhoto), "138_138", null, null,
                                    this.avatarDrawable, avatarParent, 0);
                        }
                    }
                    if (!fullUnchanged) {
                        this.lastBoundHasFullPhoto = hasFullPhoto;
                        this.lastBoundFullPhotoId = fullPhotoId;
                        this.lastBoundFullPhotoIsVideo = fullIsVideo;
                        this.lastBoundFullPhotoVideoTs = fullVideoTs;
                        this.lastBoundFullVideoFileLocation = null;
                        this.lastBoundFullVideoStreamForced = false;
                        if (this.rootView != null) this.rootView.resetExpandedPhotoAnim();
                        this.fullPhotoReceiver.setAllowStartAnimation(true);
                        this.fullPhotoReceiver.setAllowStartLottieAnimation(true);
                        this.fullPhotoReceiver.setAutoRepeat(1);
                        if (fullPhoto != null) {
                            final TLRPC.PhotoSize hi = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(fullPhoto.sizes, 1280);
                            patchPhotoSizeLocation(hi, fullPhoto);
                            final ImageLocation hiLoc = hi != null ? ImageLocation.getForPhoto(hi, fullPhoto) : (bigLocCheck != null ? bigLocCheck : smallLocCheck);
                            final boolean samePhoto = fullPhoto.id != 0L && fullPhoto.id == photoId;
                            final TLRPC.PhotoSize ownThumb = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(fullPhoto.sizes, 160);
                            patchPhotoSizeLocation(ownThumb, fullPhoto);
                            final ImageLocation fullThumbLoc = samePhoto ? smallLocCheck
                                    : (ownThumb != null ? ImageLocation.getForPhoto(ownThumb, fullPhoto) : null);
                            final String fullThumbFilter = samePhoto ? "50_50"
                                    : (ownThumb instanceof TLRPC.TL_photoStrippedSize ? "b" : "100_100");
                            final android.graphics.drawable.Drawable staticThumb = buildFallbackForPhoto(fullPhoto, samePhoto);
                            if (fullVideoSize != null) {
                                final ImageLocation vidLoc = ImageLocation.getForPhoto(fullVideoSize, fullPhoto);
                                this.lastBoundFullVideoFileLocation = vidLoc != null ? vidLoc.location : null;
                                this.fullPhotoReceiver.setImage(vidLoc, org.telegram.messenger.ImageLoader.AUTOPLAY_FILTER,
                                        hiLoc, null, fullThumbLoc, fullThumbFilter, staticThumb,
                                        Math.max(0, fullVideoSize.size), "mp4", avatarParent, 1);
                            } else {
                                this.fullPhotoReceiver.setImage(null, null, hiLoc, null,
                                        fullThumbLoc, fullThumbFilter, staticThumb,
                                        hi != null ? Math.max(0, hi.size) : 0, null, avatarParent, 1);
                            }
                        } else if (videoBigLocCheck != null) {
                            final android.graphics.drawable.Drawable staticThumb = buildAvatarBitmapFallbackDrawable();
                            this.lastBoundFullVideoFileLocation = videoBigLocCheck.location;
                            this.fullPhotoReceiver.setImage(videoBigLocCheck, org.telegram.messenger.ImageLoader.AUTOPLAY_FILTER,
                                    bigLocCheck != null ? bigLocCheck : smallLocCheck, "138_138", smallLocCheck, "50_50",
                                    staticThumb, 0, "mp4", this.currentUser, 1);
                        } else {
                            final android.graphics.drawable.Drawable staticThumb = buildAvatarBitmapFallbackDrawable();
                            this.fullPhotoReceiver.setImage(bigLocCheck != null ? bigLocCheck : smallLocCheck, (String) null,
                                    smallLocCheck, "50_50", staticThumb, this.currentUser, 1);
                        }
                        if (this.expandProgress > 0.05f) {
                            prefetchAdjacentPhotos();
                        }
                    }
                } else {
                    if (!avatarUnchanged) {
                        this.avatarReceiver.setForUserOrChat(this.currentUser, this.avatarDrawable, (Object) null, true, 0, false);
                    }
                    this.lastBoundHasFullPhoto = false;
                    this.lastBoundFullPhotoId = 0L;
                    this.lastBoundFullPhotoIsVideo = false;
                    this.lastBoundFullPhotoVideoTs = 0.0;
                    this.lastBoundFullVideoFileLocation = null;
                    this.lastBoundFullVideoStreamForced = false;
                    this.fullPhotoReceiver.clearImage();
                    clearNeighborPhotoReceivers();
                }
            }
            if (!viewerVisible) {
                if (!this.avatarReceiver.getVisible()) this.avatarReceiver.setVisible(true, false);
                if (!this.fullPhotoReceiver.getVisible()) this.fullPhotoReceiver.setVisible(true, false);
            }
            if (hasUserPhoto) {
                ensureExpandedPhotosLoaded();
            }
        } else if (this.currentChat != null) {
            this.avatarDrawable.setInfo(this.currentAccount, this.currentChat);
            final boolean hasChatPhoto = hasValidChatPhoto();
            final long photoId = hasChatPhoto ? this.currentChat.photo.photo_id : 0L;
            if ((this.expandedPhotosDialogId != Long.MIN_VALUE && this.expandedPhotosDialogId != this.dialogId)
                    || (photoId != 0L && this.expandedPhotosAvatarPhotoId != Long.MIN_VALUE && this.expandedPhotosAvatarPhotoId != photoId)
                    || (!hasChatPhoto && !this.expandedPhotos.isEmpty())) {
                clearExpandedPhotosState();
            }
            final TLRPC.Photo chatPhoto = pickProfileFullPhoto();
            final boolean hasFullPhoto = chatPhoto != null;
            final TLRPC.VideoSize chatVideoSize = pickLargestNonFrameVideoSize(chatPhoto);
            final long fullPhotoId = chatPhoto != null ? chatPhoto.id : photoId;
            final boolean fullIsVideo = chatVideoSize != null;
            final double fullVideoTs = chatVideoSize != null ? chatVideoSize.video_start_ts : 0.0;
            final boolean avatarUnchanged = !this.lastBoundAvatarIsUser
                    && this.lastBoundAvatarDialogId == this.currentChat.id
                    && this.lastBoundAvatarPhotoId == photoId
                    && this.avatarReceiver.hasImageSet();
            final boolean browsingOtherExpanded = this.expandProgress > 0.05f
                    && this.expandedPhotoIndex > 0
                    && this.expandedPhotoIndex < this.expandedPhotos.size()
                    && avatarUnchanged;
            final boolean fullUnchanged = browsingOtherExpanded
                    || (!this.lastBoundAvatarIsUser
                    && this.lastBoundAvatarDialogId == this.currentChat.id
                    && this.lastBoundHasFullPhoto == hasFullPhoto
                    && this.lastBoundFullPhotoId == fullPhotoId
                    && this.lastBoundFullPhotoIsVideo == fullIsVideo
                    && Double.compare(this.lastBoundFullPhotoVideoTs, fullVideoTs) == 0
                    && (!hasFullPhoto && !hasChatPhoto ? true : this.fullPhotoReceiver.hasImageSet()));
            if (!avatarUnchanged || !fullUnchanged) {
                this.lastBoundAvatarIsUser = false;
                this.lastBoundAvatarDialogId = this.currentChat.id;
                this.lastBoundAvatarPhotoId = photoId;
                this.lastBoundUserPhotoPersonal = false;
                this.lastBoundAvatarCircleVideo = false;
                this.avatarReceiver.setRoundRadius(AndroidUtilities.dp(ChatObject.isForum(this.currentChat) ? 30.0f : 60.0f));
                if ((hasChatPhoto && this.currentChat.photo.photo_big != null) || chatPhoto != null) {
                    final ImageLocation bigLoc = ImageLocation.getForUserOrChat(this.currentChat, ImageLocation.TYPE_BIG);
                    final ImageLocation smallLoc = ImageLocation.getForUserOrChat(this.currentChat, ImageLocation.TYPE_SMALL);
                    if (!avatarUnchanged) {
                        if (bigLoc != null || smallLoc != null) {
                            this.avatarReceiver.setImage(bigLoc != null ? bigLoc : smallLoc, "320_320", smallLoc, "100_100",
                                    this.avatarDrawable, this.currentChat, 0);
                        } else {
                            final TLRPC.PhotoSize thumb = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(chatPhoto.sizes, 640);
                            patchPhotoSizeLocation(thumb, chatPhoto);
                            this.avatarReceiver.setImage(ImageLocation.getForPhoto(thumb, chatPhoto), "320_320", null, null,
                                    this.avatarDrawable, avatarParent, 0);
                        }
                    }
                    if (!fullUnchanged) {
                        this.lastBoundHasFullPhoto = hasFullPhoto;
                        this.lastBoundFullPhotoId = fullPhotoId;
                        this.lastBoundFullPhotoIsVideo = fullIsVideo;
                        this.lastBoundFullPhotoVideoTs = fullVideoTs;
                        this.lastBoundFullVideoFileLocation = null;
                        this.lastBoundFullVideoStreamForced = false;
                        if (this.rootView != null) this.rootView.resetExpandedPhotoAnim();
                        this.fullPhotoReceiver.setAllowStartAnimation(true);
                        this.fullPhotoReceiver.setAllowStartLottieAnimation(true);
                        this.fullPhotoReceiver.setAutoRepeat(1);
                        if (chatPhoto != null) {
                            final TLRPC.PhotoSize hi = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(chatPhoto.sizes, 1280);
                            patchPhotoSizeLocation(hi, chatPhoto);
                            final ImageLocation hiLoc = hi != null ? ImageLocation.getForPhoto(hi, chatPhoto) : (bigLoc != null ? bigLoc : smallLoc);
                            final boolean samePhoto = chatPhoto.id != 0L && chatPhoto.id == photoId;
                            final TLRPC.PhotoSize ownThumb = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(chatPhoto.sizes, 160);
                            patchPhotoSizeLocation(ownThumb, chatPhoto);
                            final ImageLocation fullThumbLoc = samePhoto ? smallLoc
                                    : (ownThumb != null ? ImageLocation.getForPhoto(ownThumb, chatPhoto) : null);
                            final String fullThumbFilter = samePhoto ? "100_100"
                                    : (ownThumb instanceof TLRPC.TL_photoStrippedSize ? "b" : "100_100");
                            final android.graphics.drawable.Drawable staticThumb = buildFallbackForPhoto(chatPhoto, samePhoto);
                            if (chatVideoSize != null) {
                                final ImageLocation vidLoc = ImageLocation.getForPhoto(chatVideoSize, chatPhoto);
                                this.lastBoundFullVideoFileLocation = vidLoc != null ? vidLoc.location : null;
                                this.fullPhotoReceiver.setImage(vidLoc, org.telegram.messenger.ImageLoader.AUTOPLAY_FILTER,
                                        hiLoc, null, fullThumbLoc, fullThumbFilter, staticThumb,
                                        Math.max(0, chatVideoSize.size), "mp4", avatarParent, 1);
                            } else {
                                this.fullPhotoReceiver.setImage(null, null, hiLoc, null,
                                        fullThumbLoc, fullThumbFilter, staticThumb,
                                        hi != null ? Math.max(0, hi.size) : 0, null, avatarParent, 1);
                            }
                        } else {
                            final android.graphics.drawable.Drawable staticThumb = buildAvatarBitmapFallbackDrawable();
                            this.fullPhotoReceiver.setImage(bigLoc != null ? bigLoc : smallLoc, (String) null,
                                    smallLoc, "100_100", staticThumb, this.currentChat, 1);
                        }
                        if (this.expandProgress > 0.05f) {
                            prefetchAdjacentPhotos();
                        }
                    }
                } else {
                    if (!avatarUnchanged) {
                        this.avatarReceiver.setForUserOrChat(this.currentChat, this.avatarDrawable, (Object) null, true, 0, false);
                    }
                    this.lastBoundHasFullPhoto = false;
                    this.lastBoundFullPhotoId = 0L;
                    this.lastBoundFullPhotoIsVideo = false;
                    this.lastBoundFullPhotoVideoTs = 0.0;
                    this.lastBoundFullVideoFileLocation = null;
                    this.lastBoundFullVideoStreamForced = false;
                    this.fullPhotoReceiver.clearImage();
                    clearNeighborPhotoReceivers();
                }
            }
            if (!viewerVisible) {
                if (!this.avatarReceiver.getVisible()) this.avatarReceiver.setVisible(true, false);
                if (!this.fullPhotoReceiver.getVisible()) this.fullPhotoReceiver.setVisible(true, false);
            }
        }
        // Telegram-iOS 13.5 ProfileSnapshotAdapter.swift:72-91 precedence:
        // (1) worn collectible emoji_status (unless suspicious peer), (2) peer profile_color, (3) standard theme.
        // Never derived from an arbitrary pinned NFT or sampled from avatar pixels.
        long onlyProfileEmojiId = 0;
        int backdropPatternColor = 0;
        int backdropTextColor = 0;
        boolean collectibleLook = false;
        TLRPC.EmojiStatus emojiStatus = null;
        int profileColorId = -1;
        long fallbackPatternId = 0;
        if (this.currentUser != null) {
            if (!getMessagesController().isSuspiciousPeer(this.currentUser.id)) {
                emojiStatus = this.currentUser.emoji_status;
            }
            profileColorId = UserObject.getProfileColorId(this.currentUser);
            fallbackPatternId = UserObject.getOnlyProfileEmojiId(this.currentUser);
        } else if (this.currentChat != null) {
            emojiStatus = this.currentChat.emoji_status;
            profileColorId = ChatObject.getProfileColorId(this.currentChat);
            fallbackPatternId = ChatObject.getOnlyProfileEmojiId(this.currentChat);
        }
        if (emojiStatus instanceof TLRPC.TL_emojiStatusCollectible) {
            TLRPC.TL_emojiStatusCollectible collectible = (TLRPC.TL_emojiStatusCollectible) emojiStatus;
            MessagesController.PeerColor fromCollectible = MessagesController.PeerColor.fromCollectible(emojiStatus);
            if (fromCollectible != null) {
                int main = fromCollectible.getBgColor1(zIsCurrentThemeDark);
                int secondary = fromCollectible.getBgColor2(zIsCurrentThemeDark);
                bgColor1 = main;
                bgColor2 = secondary != 0 ? secondary : main;
                z = true;
            }
            onlyProfileEmojiId = collectible.pattern_document_id;
            backdropPatternColor = collectible.pattern_color != 0 ? (collectible.pattern_color | 0xFF000000) : 0xFFFFFFFF;
            backdropTextColor = collectible.text_color != 0 ? (collectible.text_color | 0xFF000000) : 0;
            collectibleLook = z;
        }
        if (!z) {
            MessagesController.PeerColor peerColor = null;
            MessagesController.PeerColors peerColors = MessagesController.getInstance(this.currentAccount).profilePeerColors;
            if (peerColors != null && profileColorId >= 0) {
                peerColor = peerColors.getColor(profileColorId);
            }
            if (peerColor != null) {
                int main = peerColor.getBgColor1(zIsCurrentThemeDark);
                int secondary = peerColor.getBgColor2(zIsCurrentThemeDark);
                bgColor1 = main;
                bgColor2 = secondary != 0 ? secondary : main;
                onlyProfileEmojiId = fallbackPatternId;
                backdropPatternColor = 0;
                backdropTextColor = 0;
                collectibleLook = false;
                z = true;
            }
        }
        if (!z && onlyProfileEmojiId == 0 && fallbackPatternId != 0) {
            onlyProfileEmojiId = fallbackPatternId;
        }
        this.backdropView.setLook(z, bgColor2, bgColor1, pageBg, backdropTextColor);
        this.backdropView.setPattern(onlyProfileEmojiId,
                backdropPatternColor != 0 ? backdropPatternColor : 0xFFFFFFFF, collectibleLook, collectibleLook);
    }

    private boolean isThisPeerMusicSession() {
        MediaController mc = MediaController.getInstance();
        MessageObject playing = mc.getPlayingMessageObject();
        if (playing == null || playing.getDocument() == null) {
            return false;
        }
        if (mc.currentSavedMusicList != null
                && mc.currentSavedMusicList.currentAccount == this.currentAccount
                && mc.currentSavedMusicList.dialogId == this.dialogId) {
            return true;
        }
        final long playingId = playing.getDocument().id;
        if (this.userInfo != null && this.userInfo.saved_music != null && playingId == this.userInfo.saved_music.id) {
            return true;
        }
        if (this.savedMusicList != null && this.savedMusicList.list != null) {
            for (int i = 0, n = this.savedMusicList.list.size(); i < n; i++) {
                final MessageObject item = this.savedMusicList.list.get(i);
                if (item != null && item.getDocument() != null && item.getDocument().id == playingId) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isPlayingThisPeerMusic() {
        return isThisPeerMusicSession() && !MediaController.getInstance().isMessagePaused();
    }

    private void bindCapsules() {
        if (this.capsulesRow == null || this.musicIslandView == null || this.balanceCapsuleView == null) {
            return;
        }
        this.musicIslandView.setPeerDialogId(this.dialogId);
        TLRPC.Document islandDoc = null;
        if (isThisPeerMusicSession()) {
            MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
            if (playing != null) islandDoc = playing.getDocument();
        }
        if (islandDoc == null && this.userInfo != null) {
            islandDoc = this.userInfo.saved_music;
        }
        this.lastBoundMusicDocId = islandDoc != null ? islandDoc.id : 0L;
        final boolean zBindDocument = islandDoc != null && this.musicIslandView.bindDocument(islandDoc);
        if (!zBindDocument) {
            this.musicIslandView.bindDocument(null);
        }
        this.musicIslandView.setVisibility(zBindDocument ? 0 : 8);
        // Phase 35: Telegram iOS does not show the Stars balance capsule beside profile music (Stars live in Settings).
        final boolean z = false;
        this.balanceCapsuleView.setBalanceLabel(null);
        this.balanceCapsuleView.setVisibility(z ? 0 : 8);
        LinearLayout.LayoutParams layoutParams = (LinearLayout.LayoutParams) this.balanceCapsuleView.getLayoutParams();
        layoutParams.leftMargin = (zBindDocument && z) ? AndroidUtilities.dp(8.0f) : 0;
        this.capsulesRow.setVisibility((zBindDocument || z) ? 0 : 8);
    }

    private boolean isOpenedFromSameChat() {
        org.telegram.ui.ActionBar.INavigationLayout layout = getParentLayout();
        if (layout == null) return false;
        java.util.List<BaseFragment> stack = layout.getFragmentStack();
        if (stack == null || stack.size() < 2) return false;
        BaseFragment prev = stack.get(stack.size() - 2);
        return (prev instanceof ChatActivity) && ((ChatActivity) prev).getDialogId() == this.dialogId;
    }

    private void applyNavBarVisibility() {
        if (this.editNavBtn == null || this.moreNavBtn == null) return;
        final boolean expanded = this.paneSetLatch.isExpanded();
        if (expanded) {
            if (this.storyNavBtn != null) this.storyNavBtn.setVisibility(8);
            this.editNavBtn.setVisibility(8);
            int tab = this.sharedMediaLayout != null ? this.sharedMediaLayout.getSelectedTab() : -1;
            // Search on files(1), links(3), music(4), voice(5), members(8); more on media(0), stories(9/11), gifts(14).
            boolean showSearch = !this.myProfile && (tab == 1 || tab == 3 || tab == 4 || tab == 5 || tab == 8);
            boolean showMore = !this.myProfile && !showSearch;
            if (this.myProfile) {
                this.editNavBtn.setVisibility(0);
                // Phase 32 #3e: hide story button when header is collapsed (matches Profile 1 & widens title room).
                if (this.storyNavBtn != null) this.storyNavBtn.setVisibility(8);
                showMore = false;
                showSearch = false;
            }
            this.moreNavBtn.setVisibility(showMore ? 0 : 8);
            if (this.searchNavBtn != null) {
                this.searchNavShown = showSearch;
                this.searchNavBtn.setVisibility(showSearch ? 0 : 8);
                this.searchNavBtn.setAlpha(showSearch ? 1.0f : 0.0f);
                this.searchNavBtn.setScaleX(1.0f);
                this.searchNavBtn.setScaleY(1.0f);
            }
            return;
        }
        // Rest navigation set (PeerInfoNavigationButtons.swift):
        // myProfile -> [postStory, "Изм."]; canEdit -> [postStory?, "Изм."]; non-editable -> [] (more is in action row).
        this.editNavBtn.setVisibility((this.myProfile || this.canEditPeer) ? 0 : 8);
        this.moreNavBtn.setVisibility(8);
        if (this.storyNavBtn != null) {
            this.storyNavBtn.setVisibility((this.myProfile || this.channelCanPostStories) ? 0 : 8);
        }
        if (this.searchNavBtn != null) {
            this.searchNavShown = false;
            this.searchNavBtn.setVisibility(8);
            this.searchNavBtn.setAlpha(0.0f);
        }
    }

    private void bindNavAndActionButtons() {
        int i;
        String strT;
        String str;
        String str2;
        TLGen_ChatFull chatFull;
        if (this.actionButtonsRow == null || this.editNavBtn == null || this.moreNavBtn == null) {
            return;
        }
        TLGen_Chat chat = this.currentChat;
        boolean canEditChat = chat != null && ChatObject.canChangeChatInfo(chat);
        this.channelCanPostStories = chat != null && ChatObject.isChannel(chat) && !chat.megagroup
                && getMessagesController().getStoriesController().canPostStories(chat);
        TLGen_User user = this.currentUser;
        boolean canEditContact = (user != null && !this.myProfile && user.contact);
        this.canEditPeer = canEditChat || canEditContact;
        applyNavBarVisibility();
        ArrayList arrayList = new ArrayList(5);
        if (getMessagesController().isDialogMuted(this.dialogId, this.topicId)) {
            i = R.drawable.ios_peer_info_buttonunmute;
            strT = IosgramConfig.t("вкл. звук", "unmute");
        } else {
            i = R.drawable.ios_peer_info_buttonmute;
            strT = IosgramConfig.t("звук", "mute");
        }
        int i2 = i;
        String str3 = strT;
        if (this.myProfile) {
            // Telegram-iOS 13.5 ProfileSnapshotAdapter.swift:265: buttons = [] on own profile.
        } else {
            final boolean fromChat = isOpenedFromSameChat();
            TLGen_User user2 = this.currentUser;
            if (user2 != null && user2.bot) {
                if (!fromChat) {
                    arrayList.add(new IosgramProfileV2Views.ActionSpec(1, R.drawable.ios_peer_info_buttonmessage, IosgramConfig.t("написать", "message"), () -> this.openChatWithPeer(), null));
                }
                arrayList.add(new IosgramProfileV2Views.ActionSpec(2, i2, str3, () -> this.lambda_bindNavAndActionButtons_11(), view -> this.lambda_bindNavAndActionButtons_12(view)));
                if (fromChat) {
                    arrayList.add(new IosgramProfileV2Views.ActionSpec(3, R.drawable.ios_peer_info_buttonsearch, IosgramConfig.t("поиск", "search"), () -> this.openChatSearch(), null));
                }
                if (this.userInfo == null || !this.userInfo.blocked) {
                    arrayList.add(new IosgramProfileV2Views.ActionSpec(4, R.drawable.ios_peer_info_buttonstop, IosgramConfig.t("стоп", "stop"), () -> this.toggleBlockPeer(), null));
                }
                arrayList.add(new IosgramProfileV2Views.ActionSpec(5, R.drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"), () -> this.lambda_bindNavAndActionButtons_13(), null));
            } else if (this.currentUser != null) {
                if (!fromChat) {
                    arrayList.add(new IosgramProfileV2Views.ActionSpec(1, R.drawable.ios_peer_info_buttonmessage, IosgramConfig.t("написать", "message"), () -> this.openChatWithPeer(), null));
                }
                boolean canCall = !UserObject.isDeleted(this.currentUser) && !UserObject.isReplyUser(this.currentUser)
                        && this.currentUser.id != 777000L && this.currentUser.id != 42777L
                        && (this.userInfo == null || this.userInfo.phone_calls_available);
                if (canCall) {
                    arrayList.add(new IosgramProfileV2Views.ActionSpec(2, R.drawable.ios_peer_info_buttoncall, IosgramConfig.t("звонок", "call"), () -> this.lambda_bindNavAndActionButtons_14(), null));
                    if (this.userInfo == null || this.userInfo.video_calls_available) {
                        arrayList.add(new IosgramProfileV2Views.ActionSpec(3, R.drawable.ios_peer_info_buttonvideo, IosgramConfig.t("видео", "video"), () -> this.lambda_bindNavAndActionButtons_15(), null));
                    }
                }
                arrayList.add(new IosgramProfileV2Views.ActionSpec(4, i2, str3, () -> this.lambda_bindNavAndActionButtons_16(), view -> this.lambda_bindNavAndActionButtons_17(view)));
                if (fromChat) {
                    arrayList.add(new IosgramProfileV2Views.ActionSpec(6, R.drawable.ios_peer_info_buttonsearch, IosgramConfig.t("поиск", "search"), () -> this.openChatSearch(), null));
                }
                arrayList.add(new IosgramProfileV2Views.ActionSpec(5, R.drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"), () -> this.lambda_bindNavAndActionButtons_18(), null));
            } else {
                TLGen_Chat chat2 = this.currentChat;
                if (chat2 != null) {
                    boolean z3 = ChatObject.isChannel(chat2) && !this.currentChat.megagroup;
                    if (!z3) {
                        arrayList.add(new IosgramProfileV2Views.ActionSpec(1, R.drawable.ios_peer_info_buttonmessage, IosgramConfig.t("чат", "message"), () -> this.openChatWithPeer(), null));
                    }
                    arrayList.add(new IosgramProfileV2Views.ActionSpec(2, i2, str3, new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda41
                        @Override // java.lang.Runnable
                        public final void run() {
                            IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_19();
                        }
                    }, new View.OnLongClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda42
                        @Override // android.view.View.OnLongClickListener
                        public final boolean onLongClick(View view) {
                            return IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_20(view);
                        }
                    }));
                    if (z3 && (chatFull = this.chatInfo) != null && chatFull.linked_chat_id != 0) {
                        arrayList.add(new IosgramProfileV2Views.ActionSpec(3, R.drawable.ios_peer_info_buttonmessage, IosgramConfig.t("чат", "discuss"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda43
                            @Override // java.lang.Runnable
                            public final void run() {
                                IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_21();
                            }
                        }, null));
                    }
                    if (this.currentChat.call_active || ChatObject.canManageCalls(this.currentChat)) {
                        int i3 = R.drawable.ios_peer_info_buttonvoicechat;
                        if (z3) {
                            str = "эфир";
                            str2 = "stream";
                        } else {
                            str = "видеочат";
                            str2 = "voice";
                        }
                        arrayList.add(new IosgramProfileV2Views.ActionSpec(4, i3, IosgramConfig.t(str, str2), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda45
                            @Override // java.lang.Runnable
                            public final void run() {
                                IosgramProfileV2Activity.this.startOrJoinGroupCall();
                            }
                        }, null));
                    } else {
                        arrayList.add(new IosgramProfileV2Views.ActionSpec(4, R.drawable.ios_peer_info_buttonsearch, IosgramConfig.t("поиск", "search"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda47
                            @Override // java.lang.Runnable
                            public final void run() {
                                IosgramProfileV2Activity.this.openChatSearch();
                            }
                        }, null));
                    }
                    arrayList.add(new IosgramProfileV2Views.ActionSpec(5, R.drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda48
                        @Override // java.lang.Runnable
                        public final void run() {
                            IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_22();
                        }
                    }, null));
                }
            }
        }
        // Telegram-iOS 13.5 ProfileSnapshotAdapter.swift: no action buttons on own profile.
        if (this.myProfile) {
            arrayList.clear();
        }
        this.actionButtonsRow.setVisibility(arrayList.isEmpty() ? 8 : 0);
        this.actionButtonsRow.setActions(arrayList);
    }

        public void lambda_bindNavAndActionButtons_7() {
        presentFragment(new UserInfoActivity());
    }

        public void lambda_bindNavAndActionButtons_8() {
        presentFragment(new PeerColorActivity(0L));
    }

        public void lambda_bindNavAndActionButtons_9() {
        presentFragment(new SettingsActivity());
    }

        public void lambda_bindNavAndActionButtons_10() {
        showMoreMenu(this.actionButtonsRow);
    }

        public void lambda_bindNavAndActionButtons_11() {
        toggleOrShowMuteMenu(this.actionButtonsRow, false);
    }

        public boolean lambda_bindNavAndActionButtons_12(View view) {
        toggleOrShowMuteMenu(view, true);
        return true;
    }

        public void lambda_bindNavAndActionButtons_13() {
        showMoreMenu(this.actionButtonsRow);
    }

        public void lambda_bindNavAndActionButtons_14() {
        startPeerCall(false);
    }

        public void lambda_bindNavAndActionButtons_15() {
        startPeerCall(true);
    }

        public void lambda_bindNavAndActionButtons_16() {
        toggleOrShowMuteMenu(this.actionButtonsRow, false);
    }

        public boolean lambda_bindNavAndActionButtons_17(View view) {
        toggleOrShowMuteMenu(view, true);
        return true;
    }

        public void lambda_bindNavAndActionButtons_18() {
        showMoreMenu(this.actionButtonsRow);
    }

        public void lambda_bindNavAndActionButtons_19() {
        toggleOrShowMuteMenu(this.actionButtonsRow, false);
    }

        public boolean lambda_bindNavAndActionButtons_20(View view) {
        toggleOrShowMuteMenu(view, true);
        return true;
    }

        public void lambda_bindNavAndActionButtons_21() {
        Bundle bundle = new Bundle();
        bundle.putLong("chat_id", this.chatInfo.linked_chat_id);
        presentFragment(new ChatActivity(bundle));
    }

        public void lambda_bindNavAndActionButtons_22() {
        showMoreMenu(this.actionButtonsRow);
    }

    // 33e: ported from a Vineflower decompile (jadx mis-structured this method: duplicated tail, inverted myProfile checks)
    private void bindCardsIfNeeded(boolean var1) {
        if (this.cardsStack != null && this.getContext() != null) {
           TLGen_User var10 = this.currentUser;
           int var4;
           if (var10 != null) {
              var4 = (int)var10.id;
           } else {
              var4 = 0;
           }

           TLGen_Chat var46 = this.currentChat;
           int var5;
           if (var46 != null) {
              var5 = (int)var46.id;
           } else {
              var5 = 0;
           }

           TLGen_UserFull var47 = this.userInfo;
           int var2;
           if (var47 != null) {
              if (TextUtils.isEmpty(var47.about)) {
                 var2 = 1;
              } else {
                 var2 = this.userInfo.about.hashCode();
              }
           } else {
              var2 = 0;
           }

           TLGen_UserFull var48 = this.userInfo;
           int var6;
           if (var48 != null) {
              var6 = (int)var48.personal_channel_id;
           } else {
              var6 = 0;
           }

           TLGen_UserFull var49 = this.userInfo;
           int var7;
           if (var49 != null && var49.birthday != null) {
              var7 = this.userInfo.birthday.day + (this.userInfo.birthday.month << 5);
           } else {
              var7 = 0;
           }

           TLGen_UserFull var50 = this.userInfo;
           int var8;
           if (var50 != null && var50.blocked) {
              var8 = 1;
           } else {
              var8 = 0;
           }

           TLGen_ChatFull var51 = this.chatInfo;
           int var3;
           if (var51 != null) {
              if (TextUtils.isEmpty(var51.about)) {
                 var3 = 1;
              } else {
                 var3 = this.chatInfo.about.hashCode();
              }
           } else {
              var3 = 0;
           }

           TLGen_ChatFull var52 = this.chatInfo;
           int var9;
           if (var52 != null) {
              var9 = var52.participants_count + this.chatInfo.admins_count * 7;
           } else {
              var9 = 0;
           }

           var2 = ((((((((527 + var4) * 31 + var5) * 31 + var2) * 31 + var6) * 31 + var7) * 31 + var8) * 31 + var3) * 31 + var9) * 31
              + (Theme.isCurrentThemeDark() ? 1 : 0);
           if (var1 || var2 != this.lastCardsStateHash) {
              this.lastCardsStateHash = var2;
              Context var13 = this.getContext();
              this.cardsStack.removeAllViews();
              TLGen_UserFull var53 = this.userInfo;
              StringBuilder var12 = null;
              if (var53 != null && var53.personal_channel_id != 0L) {
                 TLGen_Chat var11 = this.getMessagesController().getChat(this.userInfo.personal_channel_id);
                 if (var11 == null) {
                    this.getMessagesController().loadFullChat(this.userInfo.personal_channel_id, this.classGuid, true);
                 } else {
                    ArrayList var54 = (ArrayList)this.getMessagesController().dialogMessage.get(-this.userInfo.personal_channel_id);
                    MessageObject var55;
                    if (var54 != null && !var54.isEmpty()) {
                       var55 = (MessageObject)var54.get(0);
                    } else {
                       if (this.userInfo.personal_channel_message != 0) {
                          this.loadPersonalChannelMessage(var11, this.userInfo.personal_channel_message);
                       }

                       var55 = null;
                    }

                    IosgramProfileV2Views.PersonalChannelSectionView var56 = new IosgramProfileV2Views.PersonalChannelSectionView(
                       var13, this.currentAccount, var11, var55, ((Runnable) () -> this.lambda_bindCardsIfNeeded_23(var11))
                    );
                    this.cardsStack.addView(var56, LayoutHelper.createLinear(-1, -2, 0.0F, 0.0F, 0.0F, 16.0F));
                 }
              }

              IosgramProfileV2Views.RoundedSectionCard var14 = new IosgramProfileV2Views.RoundedSectionCard(var13);
              var10 = this.currentUser;
              int var22;
              if (var10 != null && !TextUtils.isEmpty(var10.phone)) {
                 var1 = this.currentUser.phone.startsWith("888");
                 String var58;
                 if (var1) {
                    var58 = LocaleController.getString(R.string.AnonymousNumber);
                 } else {
                    var58 = LocaleController.getString(R.string.PhoneMobile);
                 }

                 PhoneFormat var15 = PhoneFormat.getInstance();
                 StringBuilder var85 = new StringBuilder("+");
                 var85.append(this.currentUser.phone);
                 IosgramProfileV2Views.InfoFieldRowView var59 = new IosgramProfileV2Views.InfoFieldRowView(var13, var58, var15.format(var85.toString()), true, false, 0, null);
                 final boolean anonNumber = var1;
                 var59.setOnClickListener(((android.view.View.OnClickListener) (p0) -> this.lambda_bindCardsIfNeeded_24(var59, anonNumber, p0)));
                 var59.setOnLongClickListener(((android.view.View.OnLongClickListener) (p0) -> this.lambda_bindCardsIfNeeded_25(var59, anonNumber, p0)));
                 var14.addView(var59, LayoutHelper.createLinear(-1, -2));
                 var22 = 1;
              } else {
                 var22 = 0;
              }

              var10 = this.currentUser;
              String var61;
              if (var10 != null) {
                 var61 = UserObject.getPublicUsername(var10);
              } else {
                 TLGen_Chat var62 = this.currentChat;
                 if (var62 != null) {
                    var61 = ChatObject.getPublicUsername(var62);
                 } else {
                    var61 = null;
                 }
              }

              label317: {
                 if (!TextUtils.isEmpty(var61)) {
                    StringBuilder var104 = new StringBuilder("@");
                    var104.append(var61);
                    TLGen_User var86 = this.currentUser;
                    ArrayList var87;
                    if (var86 != null) {
                       var87 = var86.usernames;
                    } else {
                       TLGen_Chat var88 = this.currentChat;
                       if (var88 != null) {
                          var87 = var88.usernames;
                       } else {
                          var87 = null;
                       }
                    }

                    if (var87 != null && var87.size() > 1) {
                       ArrayList var16 = new ArrayList();

                       for (int var31 = 0; var31 < var87.size(); var31++) {
                          TLGen_Username var17 = (TLGen_Username)var87.get(var31);
                          if (var17 != null && var17.active && !TextUtils.isEmpty(var17.username) && !var17.username.equalsIgnoreCase(var61)) {
                             StringBuilder var18 = new StringBuilder("@");
                             var18.append(var17.username);
                             var16.add(var18.toString());
                          }
                       }

                       if (!var16.isEmpty()) {
                          var104.append("\n");
                          var104.append(IosgramConfig.t("также ", "also "));
                          var104.append(TextUtils.join(", ", var16));
                       }
                    }

                    IosgramProfileV2Views.InfoFieldRowView var89 = new IosgramProfileV2Views.InfoFieldRowView(
                       var13,
                       LocaleController.getString(R.string.Username),
                       var104.toString(),
                       true,
                       false,
                       R.drawable.ios_settings_qricon,
                       ((Runnable) () -> this.openPeerQrSheet())
                    );
                    var89.setOnClickListener(((android.view.View.OnClickListener) (p0) -> this.lambda_bindCardsIfNeeded_26(var89, var61, p0)));
                    var89.setOnLongClickListener(((android.view.View.OnLongClickListener) (p0) -> this.lambda_bindCardsIfNeeded_27(var61, p0)));
                    var14.addView(var89, LayoutHelper.createLinear(-1, -2));
                 } else {
                    var3 = var22;
                    if (this.currentChat == null) {
                       break label317;
                    }

                    TLGen_ChatFull var63 = this.chatInfo;
                    var3 = var22;
                    if (var63 == null) {
                       break label317;
                    }

                    var3 = var22;
                    if (var63.exported_invite == null) {
                       break label317;
                    }

                    var3 = var22;
                    if (TextUtils.isEmpty(this.chatInfo.exported_invite.link)) {
                       break label317;
                    }

                    String var90 = this.chatInfo.exported_invite.link;
                    IosgramProfileV2Views.InfoFieldRowView var64 = new IosgramProfileV2Views.InfoFieldRowView(
                       var13,
                       LocaleController.getString(R.string.InviteLink),
                       var90.replaceFirst("^https?://", ""),
                       true,
                       false,
                       R.drawable.ios_settings_qricon,
                       ((Runnable) () -> this.lambda_bindCardsIfNeeded_28(var90))
                    );
                    var64.setOnClickListener(((android.view.View.OnClickListener) (p0) -> this.lambda_bindCardsIfNeeded_29(var90, p0)));
                    var14.addView(var64, LayoutHelper.createLinear(-1, -2));
                 }

                 var3 = var22 + 1;
              }

              TLGen_UserFull var65 = this.userInfo;
              String var66;
              if (var65 != null) {
                 var66 = var65.about;
              } else {
                 TLGen_ChatFull var67 = this.chatInfo;
                 if (var67 != null) {
                    var66 = var67.about;
                 } else {
                    var66 = null;
                 }
              }

              var22 = var3;
              if (!TextUtils.isEmpty(var66)) {
                 TLGen_User var91 = this.currentUser;
                 String var92;
                 if (var91 != null && !var91.bot) {
                    var92 = LocaleController.getString(R.string.UserBio);
                 } else {
                    var92 = LocaleController.getString(R.string.DescriptionPlaceholder);
                 }

                 IosgramProfileV2Views.InfoFieldRowView var93 = new IosgramProfileV2Views.InfoFieldRowView(var13, var92, this.buildClickableEntities(var66), false, true, 0, null);
                 var93.setOnLongClickListener(((android.view.View.OnLongClickListener) (p0) -> this.lambda_bindCardsIfNeeded_30(var66, p0)));
                 var14.addView(var93, LayoutHelper.createLinear(-1, -2));
                 var22 = var3 + 1;
              }

              TLGen_UserFull var68 = this.userInfo;
              var3 = var22;
              if (var68 != null) {
                 var3 = var22;
                 if (var68.birthday != null) {
                    String var94 = this.formatBirthdayString(this.userInfo.birthday);
                    var3 = var22;
                    if (!TextUtils.isEmpty(var94)) {
                       String var105 = LocaleController.getString(R.string.ProfileBirthday);
                       if (!this.myProfile) {
                          var3 = R.drawable.ios_chat_context_menu_gift;
                       } else {
                          var3 = 0;
                       }

                       Runnable var69;
                       if (!this.myProfile) {
                          var69 = ((Runnable) () -> this.openSendGiftSheet());
                       } else {
                          var69 = null;
                       }

                       IosgramProfileV2Views.InfoFieldRowView var70 = new IosgramProfileV2Views.InfoFieldRowView(var13, var105, var94, false, false, var3, var69);
                       var70.setOnLongClickListener(((android.view.View.OnLongClickListener) (p0) -> this.lambda_bindCardsIfNeeded_31(var94, p0)));
                       var14.addView(var70, LayoutHelper.createLinear(-1, -2));
                       var3 = var22 + 1;
                    }
                 }
              }

              TLGen_UserFull var71 = this.userInfo;
              var4 = var3;
              if (var71 != null) {
                 var4 = var3;
                 if (var71.business_location != null) {
                    var4 = var3;
                    if (!TextUtils.isEmpty(this.userInfo.business_location.address)) {
                       String var106 = this.userInfo.business_location.address;
                       TLGen_GeoPoint var95 = this.userInfo.business_location.geo_point;
                       IosgramProfileV2Views.InfoFieldRowView var72 = new IosgramProfileV2Views.InfoFieldRowView(
                          var13,
                          IosgramConfig.t("Адрес", "Location"),
                          var106,
                          false,
                          false,
                          R.drawable.ios_item_list_icons_location,
                          ((Runnable) () -> this.lambda_bindCardsIfNeeded_32(var106, var95))
                       );
                       var72.setOnClickListener(((android.view.View.OnClickListener) (p0) -> this.lambda_bindCardsIfNeeded_33(var106, var95, p0)));
                       var14.addView(var72, LayoutHelper.createLinear(-1, -2));
                       var4 = var3 + 1;
                    }
                 }
              }

              // Phase 29: ID & approximate registration date moved off the main info card
              // into the username popup and the ⋯ "More" menu (matches classic ProfileActivity / IosgramAccountAge).
              var3 = var4;

              if (var3 > 0) {
                 this.cardsStack.addView(var14, LayoutHelper.createLinear(-1, -2, 0.0F, 0.0F, 0.0F, 12.0F));
              }

              if (!this.myProfile) {
                 // User/bot actions (gift, add/share contact, secret chat, block) live inside the «More» (⋯) menu.
                 TLGen_Chat var75 = this.currentChat;
                 if (var75 != null) {
                    boolean var44;
                    if (ChatObject.isChannel(var75) && !this.currentChat.megagroup) {
                       var44 = true;
                    } else {
                       var44 = false;
                    }

                    var14 = new IosgramProfileV2Views.RoundedSectionCard(var13);
                    int var26;
                    if (ChatObject.canChangeChatInfo(this.currentChat)) {
                       var26 = R.drawable.ios_chat_context_menu_settings;
                       String var76;
                       String var98;
                       if (var44) {
                          var76 = "Управление каналом";
                          var98 = "Channel Settings";
                       } else {
                          var76 = "Управление группой";
                          var98 = "Group Settings";
                       }

                       var14.addView(
                          new IosgramProfileV2Views.ActionCellRowView(
                             var13, var26, IosgramConfig.t(var76, var98), null, false, false, true, ((Runnable) () -> this.openEditScreen())
                          )
                       );
                       var26 = 1;
                    } else {
                       var26 = 0;
                    }

                    TLGen_ChatFull var77 = this.chatInfo;
                    var4 = var26;
                    label265:
                    if (var77 != null) {
                       if (!var77.can_view_participants && !this.currentChat.creator) {
                          var4 = var26;
                          if (this.currentChat.admin_rights == null) {
                             break label265;
                          }
                       }

                       var3 = var26;
                       if (this.chatInfo.admins_count > 0) {
                          var14.addView(
                             new IosgramProfileV2Views.ActionCellRowView(
                                var13,
                                R.drawable.ios_chat_context_menu_stars,
                                LocaleController.getString(R.string.ChannelAdministrators),
                                String.valueOf(this.chatInfo.admins_count),
                                false,
                                false,
                                true,
                                ((Runnable) () -> this.lambda_bindCardsIfNeeded_36())
                             )
                          );
                          var3 = var26 + 1;
                       }

                       var6 = Math.max(this.currentChat.participants_count, this.chatInfo.participants_count);
                       var4 = R.drawable.ios_chat_context_menu_groups;
                       if (var44) {
                          var26 = R.string.ChannelSubscribers;
                       } else {
                          var26 = R.string.ChannelMembers;
                       }

                       String var99 = LocaleController.getString(var26);
                       String var78;
                       if (var6 > 0) {
                          var78 = LocaleController.formatNumber(var6, ' ');
                       } else {
                          var78 = null;
                       }

                       var14.addView(
                          new IosgramProfileV2Views.ActionCellRowView(var13, var4, var99, var78, false, false, true, ((Runnable) () -> this.lambda_bindCardsIfNeeded_37()))
                       );
                       var4 = var3 + 1;
                    }

                    TLGen_ChatFull var79 = this.chatInfo;
                    var3 = var4;
                    if (var79 != null) {
                       var3 = var4;
                       if (var79.can_view_stats) {
                          var14.addView(
                             new IosgramProfileV2Views.ActionCellRowView(
                                var13,
                                R.drawable.ios_chat_context_menu_statistics,
                                LocaleController.getString(R.string.Statistics),
                                null,
                                false,
                                false,
                                true,
                                ((Runnable) () -> this.lambda_bindCardsIfNeeded_38())
                             )
                          );
                          var3 = var4 + 1;
                       }
                    }

                    var26 = var3;
                    if (ChatObject.isBoostSupported(this.currentChat)) {
                       var26 = R.drawable.ios_chat_context_menu_boost;
                       String var100 = IosgramConfig.t("Голоса", "Boosts");
                       String var80 = null;
                       if (this.currentChat.level > 0) {
                          StringBuilder var81 = new StringBuilder("Ур. ");
                          var81.append(this.currentChat.level);
                          String var82 = var81.toString();
                          var12 = new StringBuilder("Lvl ");
                          var12.append(this.currentChat.level);
                          var80 = IosgramConfig.t(var82, var12.toString());
                       }

                       var14.addView(
                          new IosgramProfileV2Views.ActionCellRowView(var13, var26, var100, var80, false, false, true, ((Runnable) () -> this.lambda_bindCardsIfNeeded_39()))
                       );
                       var26 = var3 + 1;
                    }

                    var3 = var26;
                    if (!ChatObject.isNotInChat(this.currentChat)) {
                       var3 = var26;
                       if (!this.currentChat.creator) {
                          var4 = R.drawable.ios_chat_context_menu_logout;
                          if (var44) {
                             var3 = R.string.LeaveChannel;
                          } else {
                             var3 = R.string.LeaveMegaMenu;
                          }

                          var14.addView(
                             new IosgramProfileV2Views.ActionCellRowView(
                                var13,
                                var4,
                                LocaleController.getString(var3),
                                null,
                                false,
                                true,
                                false,
                                ((Runnable) () -> this.confirmLeaveChat())
                             )
                          );
                          var3 = var26 + 1;
                       }
                    }

                    if (var3 > 0) {
                       this.cardsStack.addView(var14, LayoutHelper.createLinear(-1, -2, 0.0F, 0.0F, 0.0F, 8.0F));
                    }
                 }
              }
              final boolean hasCards = this.cardsStack.getChildCount() > 0;
              this.cardsStack.setVisibility(hasCards ? View.VISIBLE : View.GONE);
              this.cardsStack.setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), hasCards ? AndroidUtilities.dp(8.0f) : 0);
              this.cardsStack.forceLayout();
              this.cardsStack.requestLayout();
           }
        }
     }


        public void lambda_bindCardsIfNeeded_23(TLGen_Chat chat) {
        Bundle bundle = new Bundle();
        bundle.putLong("chat_id", chat.id);
        presentFragment(new ChatActivity(bundle));
    }

        public void lambda_bindCardsIfNeeded_24(IosgramProfileV2Views.InfoFieldRowView infoFieldRowView, boolean z, View view) {
        showPhoneOptionsPopup(infoFieldRowView, this.currentUser.phone, z);
    }

        public boolean lambda_bindCardsIfNeeded_25(IosgramProfileV2Views.InfoFieldRowView infoFieldRowView, boolean z, View view) {
        showPhoneOptionsPopup(infoFieldRowView, this.currentUser.phone, z);
        return true;
    }

        public void lambda_bindCardsIfNeeded_26(IosgramProfileV2Views.InfoFieldRowView infoFieldRowView, String str, View view) {
        showUsernamePopup(infoFieldRowView, str);
    }

        public boolean lambda_bindCardsIfNeeded_27(String str, View view) {
        lambda_showPhoneOptionsPopup_54("@" + str);
        return true;
    }

        public void lambda_bindCardsIfNeeded_28(String str) {
        showQrForLink(this.currentChat.title, str);
    }

        public void lambda_bindCardsIfNeeded_29(String str, View view) {
        lambda_showPhoneOptionsPopup_54(str);
    }

        public boolean lambda_bindCardsIfNeeded_30(String str, View view) {
        lambda_showPhoneOptionsPopup_54(str);
        return true;
    }

        public boolean lambda_bindCardsIfNeeded_31(String str, View view) {
        lambda_showPhoneOptionsPopup_54(str);
        return true;
    }

        public void lambda_bindCardsIfNeeded_33(String str, TLGen_GeoPoint geoPoint, View view) {
        lambda_bindCardsIfNeeded_32(str, geoPoint);
    }

        public boolean lambda_bindCardsIfNeeded_34(String str, View view) {
        lambda_showPhoneOptionsPopup_54(str);
        return true;
    }

        public void lambda_bindCardsIfNeeded_35(String str, View view) {
        lambda_showPhoneOptionsPopup_54(str);
    }

        public void lambda_bindCardsIfNeeded_36() {
        openChatUsers(1);
    }

        public void lambda_bindCardsIfNeeded_37() {
        openChatUsers(2);
    }

        public void lambda_bindCardsIfNeeded_38() {
        BaseFragment baseFragmentCreate = StatisticActivity.create(this.currentChat);
        if (baseFragmentCreate != null) {
            presentFragment(baseFragmentCreate);
        }
    }

        public void lambda_bindCardsIfNeeded_39() {
        presentFragment(new BoostsActivity(-this.currentChat.id));
    }

        public void openChatWithPeer() {
        List fragmentStack = getParentLayout() != null ? getParentLayout().getFragmentStack() : null;
        if (fragmentStack != null && fragmentStack.size() >= 2) {
            BaseFragment chatActivity = (BaseFragment) fragmentStack.get(fragmentStack.size() - 2);
            if ((chatActivity instanceof ChatActivity) && ((ChatActivity) chatActivity).getDialogId() == this.dialogId) {
                finishFragment();
                return;
            }
        }
        Bundle bundle = new Bundle();
        long j = this.userId;
        if (j != 0) {
            bundle.putLong("user_id", j);
        } else {
            long j2 = this.chatId;
            if (j2 != 0) {
                bundle.putLong("chat_id", j2);
            }
        }
        presentFragment(new ChatActivity(bundle));
    }

        private void openStoryRecorder() {
        if (getParentActivity() == null) {
            return;
        }
        final org.telegram.ui.ActionBar.AlertDialog progressDialog = new org.telegram.ui.ActionBar.AlertDialog(getContext(), org.telegram.ui.ActionBar.AlertDialog.ALERT_TYPE_SPINNER, this.resourceProvider);
        progressDialog.showDelayed(200);
        final long storyPeerId = this.myProfile ? getUserConfig().getClientUserId() : this.dialogId;
        getMessagesController().getStoriesController().canSendStoryFor(storyPeerId, ok -> {
            progressDialog.dismiss();
            if (ok && getParentActivity() != null) {
                org.telegram.ui.Stories.recorder.StoryRecorder.getInstance(getParentActivity(), getCurrentAccount())
                    .selectedPeerId(storyPeerId)
                    .open(null);
            }
        }, true, this.resourceProvider);
    }

        public void openChatSearch() {
        Bundle bundle = new Bundle();
        long j = this.userId;
        if (j != 0) {
            bundle.putLong("user_id", j);
        } else {
            long j2 = this.chatId;
            if (j2 != 0) {
                bundle.putLong("chat_id", j2);
            }
        }
        bundle.putBoolean("open_search", true);
        presentFragment(new ChatActivity(bundle));
    }

    private void startPeerCall(final boolean z) {
        if (this.currentUser == null || getParentActivity() == null) {
            return;
        }
        final Runnable runnable = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda70
            @Override // java.lang.Runnable
            public final void run() {
                IosgramProfileV2Activity.this.lambda_startPeerCall_40(z);
            }
        };
        if (IosgramConfig.confirmCalls() && getContext() != null) {
            new AlertDialog.Builder(getContext(), this.resourceProvider).setTitle(LocaleController.getString(z ? R.string.VideoCall : R.string.Call)).setMessage(IosgramConfig.t("Позвонить " + UserObject.getUserName(this.currentUser) + "?", "Call " + UserObject.getUserName(this.currentUser) + "?")).setPositiveButton(LocaleController.getString(R.string.Call), new AlertDialog.OnButtonClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda71
                public final void onClick(AlertDialog alertDialog, int i) {
                    runnable.run();
                }
            }).setNegativeButton(LocaleController.getString(R.string.Cancel), (AlertDialog.OnButtonClickListener) null).show();
            return;
        }
        runnable.run();
    }

        public void lambda_startPeerCall_40(boolean z) {
        TLGen_UserFull userFull;
        VoIPHelper.startCall(this.currentUser, z, z || ((userFull = this.userInfo) != null && userFull.video_calls_available), getParentActivity(), this.userInfo, getAccountInstance());
    }

        public void startOrJoinGroupCall() {
        if (this.currentChat == null || getParentActivity() == null) {
            return;
        }
        TLGen_Chat chat = this.currentChat;
        VoIPHelper.startCall(chat, null, null, !chat.call_active, getParentActivity(), this, getAccountInstance());
    }

    private void toggleOrShowMuteMenu(View view, boolean z) {
        boolean zIsDialogMuted = getMessagesController().isDialogMuted(this.dialogId, this.topicId);
        if (!z && zIsDialogMuted) {
            NotificationsController.getInstance(this.currentAccount).muteDialog(this.dialogId, this.topicId, false);
            bindNavAndActionButtons();
            return;
        }
        ItemOptions itemOptionsMakeOptions = ItemOptions.makeOptions(this, view);
        if (zIsDialogMuted) {
            itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_unmute, LocaleController.getString(R.string.UnmuteNotifications), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda44
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_toggleOrShowMuteMenu_42();
                }
            });
        } else {
            itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_timer, LocaleController.formatPluralString("Hours", 1, new Object[0]), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda55
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_toggleOrShowMuteMenu_43();
                }
            });
            itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_timer, LocaleController.formatPluralString("Hours", 8, new Object[0]), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda66
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_toggleOrShowMuteMenu_44();
                }
            });
            itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_timer, LocaleController.formatPluralString("Days", 2, new Object[0]), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda74
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_toggleOrShowMuteMenu_45();
                }
            });
            itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_muted, LocaleController.getString(R.string.MuteDisable), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda75
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_toggleOrShowMuteMenu_46();
                }
            });
        }
        itemOptionsMakeOptions.show();
    }

        public void lambda_toggleOrShowMuteMenu_42() {
        NotificationsController.getInstance(this.currentAccount).muteDialog(this.dialogId, this.topicId, false);
        bindNavAndActionButtons();
    }

        public void lambda_toggleOrShowMuteMenu_43() {
        muteForSeconds(3600);
    }

        public void lambda_toggleOrShowMuteMenu_44() {
        muteForSeconds(28800);
    }

        public void lambda_toggleOrShowMuteMenu_45() {
        muteForSeconds(172800);
    }

        public void lambda_toggleOrShowMuteMenu_46() {
        NotificationsController.getInstance(this.currentAccount).muteDialog(this.dialogId, this.topicId, true);
        bindNavAndActionButtons();
    }

    private void muteForSeconds(int i) {
        NotificationsController.getInstance(this.currentAccount).muteUntil(this.dialogId, this.topicId, ConnectionsManager.getInstance(this.currentAccount).getCurrentTime() + i);
        bindNavAndActionButtons();
    }

        public void openEditScreen() {
        if (this.myProfile) {
            presentFragment(new UserInfoActivity());
            return;
        }
        TLGen_Chat chat = this.currentChat;
        if (chat != null && ChatObject.canChangeChatInfo(chat)) {
            Bundle bundle = new Bundle();
            bundle.putLong("chat_id", this.currentChat.id);
            presentFragment(new ChatEditActivity(bundle));
        } else if (this.currentUser != null) {
            Bundle bundle2 = new Bundle();
            bundle2.putLong("user_id", this.currentUser.id);
            bundle2.putBoolean("addContact", !this.currentUser.contact);
            presentFragment(new ContactAddActivity(bundle2));
        }
    }

    private void showMoreMenu(View view) {
        TLGen_ChatFull chatFull;
        ItemOptions itemOptionsMakeOptions = ItemOptions.makeOptions(this, view);
        if (this.myProfile) {
            itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_edit, IosgramConfig.t("Изменить профиль", "Edit Profile"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda29
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_showMoreMenu_47();
                }
            });
            itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_palette, IosgramConfig.t("Оформление профиля", "Profile Color"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda34
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_showMoreMenu_48();
                }
            });
            itemOptionsMakeOptions.add(R.drawable.ios_settings_qricon, IosgramConfig.t("Показать QR-код", "Show QR Code"), () -> this.openPeerQrSheet());
        } else {
            TLGen_User user = this.currentUser;
            boolean z = false;
            if (user != null) {
                final boolean isDeleted = UserObject.isDeleted(user);
                if (!isDeleted) {
                    if (!user.bot) {
                        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_gift, LocaleController.getString(R.string.ProfileSendAGift), () -> this.openSendGiftSheet());
                        itemOptionsMakeOptions.add(this.currentUser.contact ? R.drawable.ios_chat_context_menu_edit : R.drawable.ios_chat_context_menu_adduser, LocaleController.getString(this.currentUser.contact ? R.string.EditContact : R.string.AddContact), () -> this.openEditScreen());
                        if (!TextUtils.isEmpty(this.currentUser.phone) || this.currentUser.contact) {
                            itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_share, LocaleController.getString(R.string.ShareContact), () -> this.sharePeer());
                        }
                        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_lock, LocaleController.getString(R.string.StartEncryptedChat), () -> this.confirmStartSecretChat());
                    } else {
                        if (user.bot_can_edit) {
                            itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_edit, IosgramConfig.t("Настройки бота", "Edit Bot"), () -> this.openChatWithPeer());
                        }
                        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_bots, IosgramConfig.t("Добавить в группу", "Add to Group"), () -> this.inviteBotToGroup());
                        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_share, LocaleController.getString(R.string.BotShare), () -> this.sharePeer());
                    }
                    itemOptionsMakeOptions.addGap();
                }
                TLGen_UserFull userFull = this.userInfo;
                if (userFull != null && userFull.blocked) {
                    z = true;
                }
                final String blockLabel = z ? LocaleController.getString(R.string.Unblock)
                        : (user.bot ? IosgramConfig.t("Остановить бота", "Stop Bot") : LocaleController.getString(R.string.BlockContact));
                itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_ban, blockLabel, !z, () -> this.toggleBlockPeer());
            } else {
                TLGen_Chat chat = this.currentChat;
                if (chat != null) {
                    if (ChatObject.canChangeChatInfo(chat)) {
                        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_edit, LocaleController.getString(R.string.ChannelEdit), () -> this.openEditScreen());
                    }
                    if (!TextUtils.isEmpty(ChatObject.getPublicUsername(this.currentChat)) || ((chatFull = this.chatInfo) != null && chatFull.exported_invite != null)) {
                        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_share, LocaleController.getString(R.string.ShareLink), () -> this.sharePeer());
                    }
                    TLGen_ChatFull chatFull2 = this.chatInfo;
                    if (chatFull2 != null && chatFull2.can_view_stats) {
                        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_statistics, LocaleController.getString(R.string.Statistics), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda30
                            @Override // java.lang.Runnable
                            public final void run() {
                                IosgramProfileV2Activity.this.lambda_showMoreMenu_49();
                            }
                        });
                    }
                    if (ChatObject.isBoostSupported(this.currentChat)) {
                        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_boost, IosgramConfig.t("Голоса", "Boosts"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda31
                            @Override // java.lang.Runnable
                            public final void run() {
                                IosgramProfileV2Activity.this.lambda_showMoreMenu_50();
                            }
                        });
                    }
                    if (!ChatObject.isNotInChat(this.currentChat) && !this.currentChat.creator) {
                        itemOptionsMakeOptions.addGap();
                        if (ChatObject.isChannel(this.currentChat) && !this.currentChat.megagroup) {
                            z = true;
                        }
                        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_logout, LocaleController.getString(z ? R.string.LeaveChannel : R.string.LeaveMegaMenu), true, () -> this.confirmLeaveChat());
                    }
                }
            }
        }
        itemOptionsMakeOptions.addGap();
        if ((this.currentUser != null && this.currentUser.photo != null) || (this.currentChat != null && this.currentChat.photo != null)) {
            itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_image,
                IosgramConfig.t("Галерея аватарок", "Avatar Gallery"),
                () -> openSingleAvatarPhoto());
        }
        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_user, IosgramConfig.t("Классический профиль", "Classic Profile"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda32
            @Override // java.lang.Runnable
            public final void run() {
                IosgramProfileV2Activity.this.lambda_showMoreMenu_51();
            }
        });
        appendAccountAgeMenuItems(itemOptionsMakeOptions);
        itemOptionsMakeOptions.show();
    }

    private void appendAccountAgeMenuItems(ItemOptions options) {
        if (options == null || !IosgramAccountAge.enabled()) return;
        if (this.currentUser != null && !this.currentUser.bot && this.currentUser.id != 777000L && this.currentUser.id != 42777L) {
            final String uidStr = String.valueOf(this.currentUser.id);
            final String info = IosgramAccountAge.value(this.currentUser.id);
            if (!TextUtils.isEmpty(info)) {
                options.addGap();
                options.add(R.drawable.ios_chat_context_menu_copy, IosgramConfig.t("Скопировать ID", "Copy ID"),
                        () -> copyToClipboardWithNotice(uidStr, IosgramConfig.t("ID скопирован", "ID copied")));
                options.addText(info, 13);
            }
        } else if (this.currentUser == null && this.dialogId != 0L) {
            final String idStr = String.valueOf(this.dialogId);
            options.addGap();
            options.add(R.drawable.ios_chat_context_menu_copy, IosgramConfig.t("Скопировать ID", "Copy ID"),
                    () -> copyToClipboardWithNotice(idStr, IosgramConfig.t("ID скопирован", "ID copied")));
            options.addText("ID " + idStr, 13);
        }
    }

    private void copyToClipboardWithNotice(String value, String label) {
        lambda_showPhoneOptionsPopup_54(value);
    }

        public void lambda_showMoreMenu_47() {
        presentFragment(new UserInfoActivity());
    }

        public void lambda_showMoreMenu_48() {
        presentFragment(new PeerColorActivity(0L));
    }

        public void lambda_showMoreMenu_49() {
        BaseFragment baseFragmentCreate = StatisticActivity.create(this.currentChat);
        if (baseFragmentCreate != null) {
            presentFragment(baseFragmentCreate);
        }
    }

        public void lambda_showMoreMenu_50() {
        presentFragment(new BoostsActivity(-this.currentChat.id));
    }

        public void lambda_showMoreMenu_51() {
        Bundle bundle = this.arguments != null ? new Bundle(this.arguments) : new Bundle();
        bundle.putBoolean(EXTRA_FORCE_PROFILE_V1, true);
        bundle.putBoolean("hasMainTabs", false);
        presentFragment(new ProfileActivity(bundle), !this.hasMainTabs);
    }

    private void showPhoneOptionsPopup(View view, final String str, boolean z) {
        TLGen_UserFull userFull;
        final String str2 = PhoneFormat.getInstance().format("+" + str);
        ItemOptions itemOptionsMakeOptions = ItemOptions.makeOptions(this, view);
        if (!z) {
            String strSubtitleForPhone = IosgramPhoneCountry.subtitleForPhone(str);
            if (!TextUtils.isEmpty(strSubtitleForPhone)) {
                itemOptionsMakeOptions.addText(strSubtitleForPhone, 13);
                itemOptionsMakeOptions.addGap();
            }
        }
        if (this.currentUser != null && !this.myProfile && ((userFull = this.userInfo) == null || userFull.phone_calls_available)) {
            itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_call, LocaleController.getString(R.string.CallViaTelegram), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda57
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_showPhoneOptionsPopup_52();
                }
            });
        }
        if (!z && getParentActivity() != null) {
            itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_phonecall, LocaleController.getString(R.string.Call), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda58
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_showPhoneOptionsPopup_53(str);
                }
            });
        }
        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_copy, LocaleController.getString(R.string.Copy), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda59
            @Override // java.lang.Runnable
            public final void run() {
                IosgramProfileV2Activity.this.lambda_showPhoneOptionsPopup_54(str2);
            }
        });
        itemOptionsMakeOptions.show();
    }

        public void lambda_showPhoneOptionsPopup_52() {
        startPeerCall(false);
    }

        public void lambda_showPhoneOptionsPopup_53(String str) {
        try {
            getParentActivity().startActivity(new Intent("android.intent.action.DIAL", Uri.parse("tel:+" + str)));
        } catch (Throwable unused) {
        }
    }

    private void showUsernamePopup(View view, final String str) {
        final String str2 = "https://" + getMessagesController().linkPrefix + "/" + str;
        ItemOptions itemOptionsMakeOptions = ItemOptions.makeOptions(this, view);
        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_copy, LocaleController.getString(R.string.Copy), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda54
            @Override // java.lang.Runnable
            public final void run() {
                IosgramProfileV2Activity.this.lambda_showUsernamePopup_55(str);
            }
        });
        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_share, LocaleController.getString(R.string.ShareLink), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda56
            @Override // java.lang.Runnable
            public final void run() {
                IosgramProfileV2Activity.this.lambda_showUsernamePopup_56(str2);
            }
        });
        itemOptionsMakeOptions.add(R.drawable.ios_settings_qricon, IosgramConfig.t("Показать QR-код", "Show QR Code"), () -> this.openPeerQrSheet());
        appendAccountAgeMenuItems(itemOptionsMakeOptions);
        itemOptionsMakeOptions.show();
    }

        public void lambda_showUsernamePopup_55(String str) {
        lambda_showPhoneOptionsPopup_54("@" + str);
    }

        public void lambda_showUsernamePopup_56(String str) {
        if (getContext() != null) {
            try {
                Intent intent = new Intent("android.intent.action.SEND");
                intent.setType("text/plain");
                intent.putExtra("android.intent.extra.TEXT", str);
                getParentActivity().startActivity(Intent.createChooser(intent, LocaleController.getString(R.string.ShareLink)));
            } catch (Throwable unused) {
            }
        }
    }

        public void openPeerQrSheet() {
        if (this.currentUser != null) {
            final Bundle args = new Bundle();
            args.putLong("user_id", this.currentUser.id);
            presentFragment(new org.telegram.ui.QrShare.QrShareActivity(args));
            return;
        }
        if (this.currentChat != null) {
            if (!TextUtils.isEmpty(ChatObject.getPublicUsername(this.currentChat))) {
                final Bundle args = new Bundle();
                args.putLong("chat_id", this.currentChat.id);
                presentFragment(new org.telegram.ui.QrShare.QrShareActivity(args));
                return;
            }
            TLGen_ChatFull chatFull = this.chatInfo;
            if (chatFull != null && chatFull.exported_invite != null && !TextUtils.isEmpty(chatFull.exported_invite.link)) {
                showQrForLink(this.currentChat.title, chatFull.exported_invite.link);
            }
        }
    }

    private void showQrForLink(String str, String str2) {
        if (getContext() == null) {
            return;
        }
        showDialog(new QRCodeBottomSheet(getContext(), str, str2, "", true, this.resourceProvider));
    }

        public void openSendGiftSheet() {
        if (getContext() == null || this.userId == 0) {
            return;
        }
        new GiftSheet(getContext(), this.currentAccount, this.userId, null).show();
    }

        public void sharePeer() {
        String publicUsername;
        if (getContext() != null) {
            TLGen_User user = this.currentUser;
            String str = null;
            if (user != null) {
                publicUsername = UserObject.getPublicUsername(user);
            } else {
                TLGen_Chat chat = this.currentChat;
                publicUsername = chat != null ? ChatObject.getPublicUsername(chat) : null;
            }
            if (!TextUtils.isEmpty(publicUsername)) {
                str = "https://" + getMessagesController().linkPrefix + "/" + publicUsername;
            } else {
                TLGen_ChatFull chatFull = this.chatInfo;
                if (chatFull != null && chatFull.exported_invite != null) {
                    str = this.chatInfo.exported_invite.link;
                }
            }
            String str2 = str;
            if (!TextUtils.isEmpty(str2)) {
                showDialog(new ShareAlert(getContext(), (ArrayList) null, str2, false, str2, false, this.resourceProvider));
                return;
            }
            TLGen_User user2 = this.currentUser;
            if (user2 == null || TextUtils.isEmpty(user2.phone)) {
                return;
            }
            showDialog(new ShareAlert(getContext(), (ArrayList) null, "+" + this.currentUser.phone, false, (String) null, false, this.resourceProvider));
        }
    }

        public void confirmStartSecretChat() {
        if (this.currentUser == null || getContext() == null) {
            return;
        }
        new AlertDialog.Builder(getContext(), this.resourceProvider).setTitle(LocaleController.getString(R.string.AreYouSureSecretChatTitle)).setMessage(LocaleController.getString(R.string.AreYouSureSecretChat)).setPositiveButton(LocaleController.getString(R.string.Start), new AlertDialog.OnButtonClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda22
            public final void onClick(AlertDialog alertDialog, int i) {
                IosgramProfileV2Activity.this.lambda_confirmStartSecretChat_57(alertDialog, i);
            }
        }).setNegativeButton(LocaleController.getString(R.string.Cancel), (AlertDialog.OnButtonClickListener) null).show();
    }

        public void lambda_confirmStartSecretChat_57(AlertDialog alertDialog, int i) {
        SecretChatHelper.getInstance(this.currentAccount).startSecretChat(getParentActivity(), this.currentUser);
    }

        public void inviteBotToGroup() {
        if (this.currentUser == null) {
            return;
        }
        Bundle bundle = new Bundle();
        bundle.putBoolean("onlySelect", true);
        bundle.putInt("dialogsType", 6);
        DialogsActivity dialogsActivity = new DialogsActivity(bundle);
        dialogsActivity.setDelegate(new DialogsActivity.DialogsActivityDelegate() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda72

            public final boolean didSelectDialogs(DialogsActivity dialogsActivity2, ArrayList arrayList, CharSequence charSequence, boolean z, boolean z2, int i, int i2, TopicsFragment topicsFragment) {
                return IosgramProfileV2Activity.this.lambda_inviteBotToGroup_58(dialogsActivity2, arrayList, charSequence, z, z2, i, i2, topicsFragment);
            }

        });
        presentFragment(dialogsActivity);
    }

        public boolean lambda_inviteBotToGroup_58(DialogsActivity dialogsActivity, ArrayList arrayList, CharSequence charSequence, boolean z, boolean z2, int i, int i2, TopicsFragment topicsFragment) {
        if (!arrayList.isEmpty()) {
            long j = -((MessagesStorage.TopicKey) arrayList.get(0)).dialogId;
            getMessagesController().addUserToChat(j, this.currentUser, 0, (String) null, this, (Runnable) null);
            Bundle bundle = new Bundle();
            bundle.putLong("chat_id", j);
            presentFragment(new ChatActivity(bundle), true);
        }
        return true;
    }

        public void toggleBlockPeer() {
        if (this.currentUser == null || getContext() == null) {
            return;
        }
        TLGen_UserFull userFull = this.userInfo;
        if (userFull != null && userFull.blocked) {
            getMessagesController().unblockPeer(this.currentUser.id);
        } else {
            new AlertDialog.Builder(getContext(), this.resourceProvider).setTitle(LocaleController.getString(R.string.BlockUser)).setMessage(AndroidUtilities.replaceTags(LocaleController.formatString("AreYouSureBlockContact2", R.string.AreYouSureBlockContact2, new Object[]{UserObject.getFirstName(this.currentUser)}))).setPositiveButton(LocaleController.getString(R.string.BlockContact), new AlertDialog.OnButtonClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda33
                public final void onClick(AlertDialog alertDialog, int i) {
                    IosgramProfileV2Activity.this.lambda_toggleBlockPeer_59(alertDialog, i);
                }
            }).setNegativeButton(LocaleController.getString(R.string.Cancel), (AlertDialog.OnButtonClickListener) null).show();
        }
    }

        public void lambda_toggleBlockPeer_59(AlertDialog alertDialog, int i) {
        getMessagesController().blockPeer(this.currentUser.id);
    }

        public void confirmLeaveChat() {
        if (this.currentChat == null || getParentActivity() == null) {
            return;
        }
        boolean zIsForum = ChatObject.isForum(this.currentChat);
        TLGen_Chat chat = this.currentChat;
        AlertsCreator.createClearOrDeleteDialogAlert(this, false, chat, (TLGen_User) null, false, zIsForum || chat.creator, false, !zIsForum, new MessagesStorage.BooleanCallback() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda11
            public final void run(boolean z) {
                IosgramProfileV2Activity.this.lambda_confirmLeaveChat_60(z);
            }
        });
    }

        public void lambda_confirmLeaveChat_60(boolean z) {
        getNotificationCenter().postNotificationName(NotificationCenter.closeChats, new Object[0]);
        finishFragment();
        getNotificationCenter().postNotificationName(NotificationCenter.needDeleteDialog, new Object[]{Long.valueOf(-this.currentChat.id), null, this.currentChat, Boolean.valueOf(z)});
    }

    private void openChatUsers(int i) {
        if (this.currentChat == null) {
            return;
        }
        Bundle bundle = new Bundle();
        bundle.putLong("chat_id", this.currentChat.id);
        bundle.putInt("type", i);
        ChatUsersActivity chatUsersActivity = new ChatUsersActivity(bundle);
        chatUsersActivity.setInfo(this.chatInfo);
        presentFragment(chatUsersActivity);
    }

            public void lambda_bindCardsIfNeeded_32(String str, TLGen_GeoPoint geoPoint) {
        String str2;
        if (getParentActivity() != null) {
            try {
                if (geoPoint != null) {
                    str2 = String.format(Locale.US, "geo:%f,%f?q=%f,%f(%s)", Double.valueOf(geoPoint.lat), Double.valueOf(geoPoint._long), Double.valueOf(geoPoint.lat), Double.valueOf(geoPoint._long), Uri.encode(str));
                } else {
                    str2 = "geo:0,0?q=" + Uri.encode(str);
                }
                getParentActivity().startActivity(new Intent("android.intent.action.VIEW", Uri.parse(str2)));
            } catch (Throwable unused) {
            }
        }
    }

            public void lambda_showPhoneOptionsPopup_54(String str) {
        AndroidUtilities.addToClipboard(str);
        BulletinFactory.of(this).createCopyBulletin(LocaleController.getString(R.string.TextCopied)).show();
    }

    private void ensureSavedMusicLoaded() {
        MediaController mediaController = MediaController.getInstance();
        if (mediaController.currentSavedMusicList != null
                && mediaController.currentSavedMusicList.currentAccount == this.currentAccount
                && mediaController.currentSavedMusicList.dialogId == this.dialogId) {
            this.savedMusicList = mediaController.currentSavedMusicList;
            return;
        }
        if (this.savedMusicList == null) {
            this.savedMusicList = new MessagesController.SavedMusicList(this.currentAccount, this.dialogId);
        }
        TLGen_UserFull userFull = this.userInfo;
        if (userFull != null && userFull.saved_music != null && this.savedMusicList.list.isEmpty()) {
            this.savedMusicList.setup(userFull.saved_music);
        }
    }

    private void toggleProfileMusicPlayback() {
        ensureSavedMusicLoaded();
        MediaController mediaController = MediaController.getInstance();
        if (isThisPeerMusicSession()) {
            MessageObject playing = mediaController.getPlayingMessageObject();
            if (playing != null) {
                if (mediaController.isMessagePaused()) {
                    mediaController.playMessage(playing);
                } else {
                    mediaController.pauseMessage(playing);
                }
                if (this.musicIslandView != null) this.musicIslandView.invalidate();
                if (this.rootView != null) this.rootView.postInvalidateOnAnimation();
                return;
            }
        }
        MessagesController.SavedMusicList list = this.savedMusicList;
        if (list == null || list.list.isEmpty()) {
            return;
        }
        list.load();
        MessageObject first = (MessageObject) list.list.get(0);
        mediaController.cleanup();
        mediaController.currentSavedMusicList = list;
        mediaController.getPlaylist().clear();
        mediaController.getPlaylist().addAll(list.list);
        mediaController.playMessage(first);
        bindCapsules();
        if (this.musicIslandView != null) this.musicIslandView.invalidate();
        if (this.rootView != null) this.rootView.postInvalidateOnAnimation();
    }

    public void openProfileMusicPlaylist() {
        ensureSavedMusicLoaded();
        if (getContext() == null) {
            return;
        }
        if (!isThisPeerMusicSession()) {
            MessagesController.SavedMusicList list = this.savedMusicList;
            if (list == null || list.list.isEmpty()) {
                return;
            }
            list.load();
            MediaController mediaController = MediaController.getInstance();
            MessageObject first = (MessageObject) list.list.get(0);
            mediaController.cleanup();
            mediaController.currentSavedMusicList = list;
            mediaController.getPlaylist().clear();
            mediaController.getPlaylist().addAll(list.list);
            mediaController.playMessage(first);
            bindCapsules();
        } else if (this.savedMusicList != null) {
            this.savedMusicList.load();
        }
        showDialog(new AudioPlayerAlert(getContext(), this.resourceProvider));
    }

    private void loadPersonalChannelMessage(final TLGen_Chat chat, int i) {
        TLMethod_channels_getMessages tL_channels_getMessages = new TLMethod_channels_getMessages();
        tL_channels_getMessages.channel = MessagesController.getInputChannel(chat);
        tL_channels_getMessages.id.add(org.telegram.messenger.MessagesController.getInputMessage(Integer.valueOf(i)));
        getConnectionsManager().sendRequest(tL_channels_getMessages, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda73
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                IosgramProfileV2Activity.this.lambda_loadPersonalChannelMessage_62(chat, tLObject, tLRPC$TL_error);
            }
        });
    }

        public void lambda_loadPersonalChannelMessage_62(final TLGen_Chat chat, TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
        if (tLObject instanceof TLGen_messages_Messages) {
            final TLGen_messages_Messages messages_messages = (TLGen_messages_Messages) tLObject;
            if (messages_messages.messages.isEmpty()) {
                return;
            }
            AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda28
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_loadPersonalChannelMessage_61(messages_messages, chat);
                }
            });
        }
    }

        public void lambda_loadPersonalChannelMessage_61(TLGen_messages_Messages messages_messages, TLGen_Chat chat) {
        if (isFinishing() || this.rootView == null) {
            return;
        }
        getMessagesController().putUsers(messages_messages.users, false);
        getMessagesController().putChats(messages_messages.chats, false);
        MessageObject messageObject = new MessageObject(this.currentAccount, (TLRPC.Message) messages_messages.messages.get(0), false, true);
        ArrayList arrayList = new ArrayList(1);
        arrayList.add(messageObject);
        getMessagesController().dialogMessage.put(-chat.id, arrayList);
        bindCardsIfNeeded(true);
    }

    private CharSequence buildClickableEntities(String str) {
        SpannableStringBuilder spannableStringBuilder = new SpannableStringBuilder(str);
        Matcher matcher = ENTITY_PATTERN.matcher(str);
        while (matcher.find()) {
            final String strGroup = matcher.group();
            spannableStringBuilder.setSpan(new ClickableSpan() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity.2
                @Override // android.text.style.ClickableSpan
                public void onClick(View view) {
                    if (strGroup.startsWith("@")) {
                        IosgramProfileV2Activity.this.getMessagesController().openByUserName(strGroup.substring(1), IosgramProfileV2Activity.this, 0);
                        return;
                    }
                    boolean zStartsWith = strGroup.startsWith("#");
                    IosgramProfileV2Activity iosgramProfileV2Activity = IosgramProfileV2Activity.this;
                    if (zStartsWith) {
                        iosgramProfileV2Activity.openChatSearch();
                    } else if (iosgramProfileV2Activity.getContext() != null) {
                        Browser.openUrl(IosgramProfileV2Activity.this.getContext(), strGroup);
                    }
                }

                @Override // android.text.style.ClickableSpan, android.text.style.CharacterStyle
                public void updateDrawState(TextPaint textPaint) {
                    textPaint.setColor(IosColors.accent());
                    textPaint.setUnderlineText(false);
                }
            }, matcher.start(), matcher.end(), 33);
        }
        return org.telegram.messenger.Emoji.replaceEmoji(spannableStringBuilder,
                this.rootView != null ? this.rootView.statusPaint.getFontMetricsInt() : null, false);
    }

    private String formatBirthdayString(TLGen_Birthday tL_birthday) {
        if (tL_birthday.day <= 0 || tL_birthday.month <= 0) {
            return null;
        }
        Calendar calendar = Calendar.getInstance();
        calendar.set(2, Math.max(0, Math.min(11, tL_birthday.month - 1)));
        calendar.set(5, tL_birthday.day);
        if ((tL_birthday.flags & 1) != 0 && tL_birthday.year > 1900) {
            calendar.set(1, tL_birthday.year);
            String str = LocaleController.getInstance().getFormatterDayMonth().format(calendar.getTime()) + " " + tL_birthday.year;
            Calendar calendar2 = Calendar.getInstance();
            int i = calendar2.get(1) - tL_birthday.year;
            if (calendar2.get(2) + 1 < tL_birthday.month || (calendar2.get(2) + 1 == tL_birthday.month && calendar2.get(5) < tL_birthday.day)) {
                i--;
            }
            if (i <= 0 || i >= 130) {
                return str;
            }
            return str + " (" + LocaleController.formatPluralString("Years", i, new Object[0]) + ")";
        }
        return LocaleController.getInstance().getFormatterDayMonth().format(calendar.getTime());
    }

        public String resolvePeerTitle() {
        TLGen_User user = this.currentUser;
        if (user != null) {
            return UserObject.getUserName(user);
        }
        TLGen_Chat chat = this.currentChat;
        return (chat == null || chat.title == null) ? "" : this.currentChat.title;
    }

        public String resolvePeerStatus(boolean[] zArr) {
        boolean z;
        zArr[0] = false;
        TLGen_User user = this.currentUser;
        if (user != null) {
            if (user.id == 777000 || this.currentUser.id == 42777) {
                return LocaleController.getString(R.string.ServiceNotifications);
            }
            if (this.currentUser.bot) {
                if (this.currentUser.bot_active_users > 0) {
                    return LocaleController.formatPluralStringComma("BotUsers", this.currentUser.bot_active_users);
                }
                return LocaleController.getString(R.string.Bot);
            }
            if (this.myProfile) {
                zArr[0] = true;
                return LocaleController.getString(R.string.Online);
            }
            z = this.currentUser.status != null && this.currentUser.status.expires > getConnectionsManager().getCurrentTime();
            zArr[0] = z;
            if (z) {
                return LocaleController.getString(R.string.Online);
            }
            return LocaleController.formatUserStatus(this.currentAccount, this.currentUser);
        }
        TLGen_Chat chat = this.currentChat;
        if (chat != null) {
            z = ChatObject.isChannel(chat) && !this.currentChat.megagroup;
            int i = this.currentChat.participants_count;
            TLGen_ChatFull chatFull = this.chatInfo;
            int iMax = Math.max(i, chatFull != null ? chatFull.participants_count : 0);
            if (iMax > 0) {
                if (z) {
                    return LocaleController.formatPluralStringComma("Subscribers", iMax);
                }
                int online = chatFull != null ? Math.min(chatFull.online_count, iMax) : 0;
                if (online > 1) {
                    return String.format("%s, %s",
                            LocaleController.formatPluralStringComma("Members", iMax),
                            LocaleController.formatPluralStringComma("OnlineCount", online));
                }
                return LocaleController.formatPluralStringComma("Members", iMax);
            }
            if (z) {
                return LocaleController.getString(R.string.ChannelPublic);
            }
            return LocaleController.getString(R.string.MegaPublic);
        }
        return "";
    }

    public void didReceivedNotification(int i, int i2, Object... objArr) {
        if (i == NotificationCenter.userInfoDidLoad) {
            if (((Long) objArr[0]).longValue() == this.userId) {
                TLGen_UserFull prevUserInfo = this.userInfo;
                TLGen_UserFull userFull = (TLGen_UserFull) objArr[1];
                this.userInfo = userFull;
                long prevMusicId = (prevUserInfo != null && prevUserInfo.saved_music != null) ? prevUserInfo.saved_music.id : 0L;
                long nextMusicId = (userFull != null && userFull.saved_music != null) ? userFull.saved_music.id : 0L;
                if (prevMusicId != nextMusicId && !isThisPeerMusicSession()) {
                    this.savedMusicList = null;
                }
                SharedMediaLayout sharedMediaLayout = this.sharedMediaLayout;
                if (sharedMediaLayout != null) {
                    sharedMediaLayout.setUserInfo(userFull);
                }
                refreshAll(true);
                return;
            }
            return;
        }
        if (i == NotificationCenter.chatInfoDidLoad) {
            TLGen_ChatFull chatFull = (TLGen_ChatFull) objArr[0];
            if (chatFull != null && chatFull.id == this.chatId) {
                this.chatInfo = chatFull;
                SharedMediaLayout sharedMediaLayout2 = this.sharedMediaLayout;
                if (sharedMediaLayout2 != null) {
                    sharedMediaLayout2.setChatInfo(chatFull);
                }
                refreshAll(true);
                return;
            }
            if (this.userInfo == null || chatFull == null || chatFull.id != this.userInfo.personal_channel_id) {
                return;
            }
            bindCardsIfNeeded(true);
            return;
        }
        if (i == NotificationCenter.starUserGiftsLoaded) {
            if (objArr.length > 0) {
                Object obj = objArr[0];
                if ((obj instanceof Long) && ((Long) obj).longValue() == this.dialogId) {
                    refreshAll(false);
                    return;
                }
                return;
            }
            return;
        }
        if (i == NotificationCenter.chatOnlineCountDidLoad) {
            if (this.chatInfo != null && objArr.length > 1 && objArr[0] instanceof Long && ((Long) objArr[0]).longValue() == this.chatId && objArr[1] instanceof Integer) {
                this.chatInfo.online_count = ((Integer) objArr[1]).intValue();
                if (this.rootView != null) this.rootView.invalidate();
            }
            return;
        }
        if (i == NotificationCenter.starBalanceUpdated) {
            bindCapsules();
            if (this.rootView != null) {
                this.rootView.requestLayout();
                this.rootView.invalidate();
            }
            return;
        }
        if (i == NotificationCenter.mainUserInfoChanged) {
            if (this.myProfile) {
                this.expandedPhotosDialogId = Long.MIN_VALUE;
                this.expandedPhotosPrimaryId = Long.MIN_VALUE;
                this.expandedPhotosAvatarPhotoId = Long.MIN_VALUE;
                this.expandedPhotoIndex = 0;
                this.expandedPhotos.clear();
                this.expandedPhotosLoading = false;
                this.lastBoundAvatarPhotoId = Long.MIN_VALUE;
                this.lastBoundFullPhotoId = Long.MIN_VALUE;
                refreshAll(false);
            }
            return;
        }
        if (i == NotificationCenter.dialogPhotosUpdate) {
            if (objArr != null && objArr.length > 0 && objArr[0] instanceof MessagesController.DialogPhotos) {
                final MessagesController.DialogPhotos dp = (MessagesController.DialogPhotos) objArr[0];
                if (dp.dialogId == this.dialogId && !dp.fromCache) {
                    boolean changed = this.expandedPhotos.isEmpty() || this.expandedPhotosDialogId != this.dialogId;
                    if (!changed && dp.photos != null && !dp.photos.isEmpty()) {
                        if (dp.photos.size() != this.expandedPhotos.size()) {
                            changed = true;
                        } else {
                            for (int pi = 0; pi < dp.photos.size(); pi++) {
                                final TLRPC.Photo aPhoto = dp.photos.get(pi);
                                final TLRPC.Photo bPhoto = this.expandedPhotos.get(pi);
                                final long aId = aPhoto != null ? aPhoto.id : 0L;
                                final long bId = bPhoto != null ? bPhoto.id : 0L;
                                if (aId != bId) {
                                    changed = true;
                                    break;
                                }
                            }
                        }
                    }
                    if (changed) {
                        if (PhotoViewer.getInstance().isVisible()) {
                            this.dialogPhotosDirtyWhileViewerOpen = true;
                        } else {
                            ensureExpandedPhotosLoaded(true);
                        }
                    }
                }
            }
            return;
        }
        if (i == NotificationCenter.channelRecommendationsLoaded) {
            if (objArr != null && objArr.length > 0 && objArr[0] instanceof Long && ((Long) objArr[0]).longValue() == this.dialogId) {
                updateSelectedMediaTabText();
                if (this.rootView != null) {
                    this.rootView.requestLayout();
                    this.rootView.invalidate();
                }
            }
            return;
        }
        if (i == NotificationCenter.updateInterfaces || i == NotificationCenter.storiesUpdated) {
            if (i == NotificationCenter.updateInterfaces && objArr != null && objArr.length > 0 && objArr[0] instanceof Integer) {
                final int mask = ((Integer) objArr[0]).intValue();
                if ((mask & MessagesController.UPDATE_MASK_AVATAR) != 0) {
                    long latestPhotoId = Long.MIN_VALUE;
                    if (this.userId != 0L) {
                        final TLGen_User u = getMessagesController().getUser(this.userId);
                        latestPhotoId = (u != null && u.photo != null && !(u.photo instanceof TLRPC.TL_userProfilePhotoEmpty))
                                ? u.photo.photo_id : 0L;
                    } else if (this.chatId != 0L) {
                        final TLGen_Chat c = getMessagesController().getChat(this.chatId);
                        latestPhotoId = (c != null && c.photo != null && !(c.photo instanceof TLRPC.TL_chatPhotoEmpty))
                                ? c.photo.photo_id : 0L;
                    }
                    if (latestPhotoId != Long.MIN_VALUE && latestPhotoId != this.lastBoundAvatarPhotoId) {
                        this.expandedPhotosDialogId = Long.MIN_VALUE;
                        this.expandedPhotosPrimaryId = Long.MIN_VALUE;
                        this.expandedPhotosAvatarPhotoId = Long.MIN_VALUE;
                        this.expandedPhotosLoading = false;
                    }
                }
            }
            refreshAll(false);
            return;
        }
        if (i == NotificationCenter.messagePlayingDidStart || i == NotificationCenter.messagePlayingPlayStateChanged || i == NotificationCenter.messagePlayingDidReset || i == NotificationCenter.messagePlayingProgressDidChanged) {
            if (i == NotificationCenter.messagePlayingDidStart || i == NotificationCenter.messagePlayingDidReset) {
                IosgramProfileMusicEngine.getInstance().clear();
                bindCapsules();
                if (this.rootView != null) this.rootView.requestLayout();
            } else if (i == NotificationCenter.messagePlayingPlayStateChanged) {
                final MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
                final long playingId = (playing != null && playing.getDocument() != null) ? playing.getDocument().id : 0L;
                if (playingId != this.lastBoundMusicDocId) {
                    bindCapsules();
                    if (this.rootView != null) this.rootView.requestLayout();
                }
            }
            if (this.musicIslandView != null) {
                this.musicIslandView.invalidate();
            }
            if (this.rootView != null) {
                this.rootView.invalidate();
                if (isPlayingThisPeerMusic()) {
                    this.rootView.postInvalidateOnAnimation();
                }
            }
        }
    }

    @Override
    public void mediaCountUpdated() {
        if (this.sharedMediaLayout != null && this.sharedMediaPreloader != null) {
            final int[] counts = this.sharedMediaPreloader.getLastMediaCount();
            if (counts != null) {
                this.sharedMediaLayout.setNewMediaCounts(counts);
            }
        }
        updateSelectedMediaTabText();
        if (this.rootView != null) {
            this.rootView.requestLayout();
            this.rootView.invalidate();
            if (this.glassEngine != null && this.rootView.isAttachedToWindow()) {
                this.glassEngine.invalidate();
            }
        }
    }

    @Override
    public boolean isSavedProfile() {
        return this.savedProfile;
    }

    @Override
    public boolean isMyProfile() {
        return this.myProfile;
    }

    @Override
    public boolean isOpenGiftsUpgradable() {
        return this.openGiftsUpgradable;
    }

    @Override
    public org.telegram.ui.Components.UndoView getUndoView() {
        return this.undoView;
    }

    @Override
    public void prepareBlurBitmap() {
    }

    @Override
    public void scrollToSharedMedia(boolean animated) {
        if (this.rootView == null) return;
        if (animated) {
            this.rootView.smoothScrollToPinnedMedia();
        } else {
            this.rootView.jumpScrollToPinnedMedia();
        }
    }

    @Override
    public void onGiftsOrderChanged() {
        syncOrbitGifts();
        if (this.rootView != null) {
            this.rootView.requestLayout();
            this.rootView.invalidate();
        }
    }

    public void scrollToSharedMedia() {
        scrollToSharedMedia(true);
    }

    public TLGen_Chat getCurrentChat() {
        return this.currentChat;
    }

    public boolean isSettings() {
        return this.myProfile && !this.hasMainTabs;
    }

    public boolean isChat() {
        return this.chatId != 0;
    }

        public RecyclerListView getCurrentInnerMediaListView() {
        SharedMediaLayout sharedMediaLayout = this.sharedMediaLayout;
        if (sharedMediaLayout != null) {
            return sharedMediaLayout.getCurrentListView();
        }
        return null;
    }

    public boolean canSearchMembers() {
        return this.currentChat != null;
    }

    public void updateSelectedMediaTabText() {
        ProfileV2RootView profileV2RootView = this.rootView;
        if (profileV2RootView != null) {
            profileV2RootView.requestLayout();
            this.rootView.invalidate();
            if (this.glassEngine != null && profileV2RootView.isAttachedToWindow()) {
                this.glassEngine.invalidate();
            }
        }
    }

    @Override
    public org.telegram.utils.glass.source.GlassSourceRenderNode getGlassSource() {
        final org.telegram.utils.glass.BaseFragmentSimpleGlass sg = getBaseSimpleGlass();
        return sg != null ? sg.getGlassSource() : null;
    }

    @Override
    public org.telegram.utils.glass.source.GlassSourceRenderNode getFrostedGlassSource() {
        final org.telegram.utils.glass.BaseFragmentSimpleGlass sg = getBaseSimpleGlass();
        return sg != null ? sg.getFrostedGlassSource() : null;
    }

    @Override
    public boolean drawEdgeNavigationBar() {
        return !this.hasMainTabs;
    }

    @Override
    public void onParentTabAppear() {
        if (this.glassEngine != null) {
            this.glassEngine.invalidate();
        }
    }

    public void onParentScrollToTop() {
        ProfileV2RootView profileV2RootView = this.rootView;
        if (profileV2RootView != null) {
            profileV2RootView.smoothScrollToTop();
        }
    }

        public void animateExpandTo(float f) {
        if (this.expandAnimator != null) {
            this.expandAnimator.cancel();
            this.expandAnimator = null;
        }
        if (this.rootView != null) {
            this.rootView.animateExpandToModel(f);
        } else {
            this.expandProgress = f;
        }
    }


        public void onAvatarTapped() {
        TLGen_Chat chat;
        if (getMessagesController().getStoriesController().hasStories(this.dialogId) && getContext() != null) {
            getOrCreateStoryViewer().open(getContext(), this.dialogId, new StoryViewer.PlaceProvider() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda0
                @Override // org.telegram.ui.Stories.StoryViewer.PlaceProvider
                public final boolean findView(long j, int i, int i2, int i3, StoryViewer.TransitionViewHolder transitionViewHolder) {
                    return IosgramProfileV2Activity.this.lambda_onAvatarTapped_64(j, i, i2, i3, transitionViewHolder);
                }


                @Override // org.telegram.ui.Stories.StoryViewer.PlaceProvider
                public void preLayout(long j, int i, Runnable runnable) {
                    runnable.run();
                }
            });
            return;
        }
        if (!hasValidUserPhoto() && !hasValidChatPhoto() && pickProfileFullPhoto() == null) {
            if (this.myProfile) {
                presentFragment(new UserInfoActivity());
                return;
            }
            return;
        }
        if (this.expandProgress < 0.5f) {
            animateExpandTo(1.0f);
            return;
        }
        if (getParentActivity() != null) {
            if (this.expandedPhotoIndex >= 0 && this.expandedPhotoIndex < this.expandedPhotos.size()) {
                openPhotoInViewer(this.expandedPhotos.get(this.expandedPhotoIndex), null, null);
            } else {
                openSingleAvatarPhoto();
            }
        }
    }

    private void onExpandedAvatarTappedAt(float tapX, float viewWidth) {
        if (this.expandProgress < 0.5f) {
            onAvatarTapped();
            return;
        }
        ensureExpandedPhotosLoaded();
        if (this.expandedPhotos.size() > 1 && viewWidth > 0.0f) {
            if (tapX < viewWidth * 0.28f) {
                if (this.expandedPhotoIndex > 0) {
                    stepExpandedPhoto(-1, false);
                } else if (this.rootView != null) {
                    this.rootView.triggerAvatarEdgeBounce(+1);
                }
                return;
            }
            if (tapX > viewWidth * 0.72f) {
                if (this.expandedPhotoIndex + 1 < this.expandedPhotos.size()) {
                    stepExpandedPhoto(+1, false);
                } else if (this.rootView != null) {
                    this.rootView.triggerAvatarEdgeBounce(-1);
                }
                return;
            }
        }
        onAvatarTapped();
    }

    private boolean hasValidUserPhoto() {
        return this.currentUser != null && this.currentUser.photo != null
                && !(this.currentUser.photo instanceof TLRPC.TL_userProfilePhotoEmpty);
    }

    private boolean hasValidChatPhoto() {
        return this.currentChat != null && this.currentChat.photo != null
                && !(this.currentChat.photo instanceof TLRPC.TL_chatPhotoEmpty);
    }

    private static void patchPhotoSizeLocation(TLRPC.PhotoSize size, TLRPC.Photo photo) {
        if (size != null && size.location != null && photo != null && photo.dc_id != 0) {
            size.location.dc_id = photo.dc_id;
            size.location.file_reference = photo.file_reference;
        }
    }

    private static void patchVideoSizeLocation(TLRPC.VideoSize size, TLRPC.Photo photo) {
        if (size != null && size.location != null && photo != null && photo.dc_id != 0) {
            size.location.dc_id = photo.dc_id;
            size.location.file_reference = photo.file_reference;
        }
    }

    private static android.graphics.drawable.Drawable buildStrippedThumb(TLRPC.Photo photo) {
        if (photo == null || photo.sizes == null || photo.sizes.isEmpty()) {
            return null;
        }
        for (int i = 0; i < photo.sizes.size(); i++) {
            final TLRPC.PhotoSize ps = photo.sizes.get(i);
            if (ps instanceof TLRPC.TL_photoStrippedSize && ps.bytes != null && ps.bytes.length > 0) {
                try {
                    final android.graphics.Bitmap b = org.telegram.messenger.ImageLoader.getStrippedPhotoBitmap(ps.bytes, "b");
                    if (b != null && !b.isRecycled() && org.telegram.messenger.ApplicationLoader.applicationContext != null) {
                        return new android.graphics.drawable.BitmapDrawable(
                                org.telegram.messenger.ApplicationLoader.applicationContext.getResources(), b);
                    }
                } catch (Throwable ignore) {
                }
            }
        }
        return null;
    }

    private android.graphics.drawable.Drawable buildAvatarBitmapFallbackDrawable() {
        if (this.avatarReceiver == null || org.telegram.messenger.ApplicationLoader.applicationContext == null) {
            return null;
        }
        final android.graphics.Bitmap b = this.avatarReceiver.getBitmap();
        if (b != null && !b.isRecycled()) {
            return new android.graphics.drawable.BitmapDrawable(
                    org.telegram.messenger.ApplicationLoader.applicationContext.getResources(), b);
        }
        final android.graphics.Bitmap tb = this.avatarReceiver.getThumbBitmap();
        if (tb != null && !tb.isRecycled()) {
            return new android.graphics.drawable.BitmapDrawable(
                    org.telegram.messenger.ApplicationLoader.applicationContext.getResources(), tb);
        }
        return null;
    }

    private android.graphics.drawable.Drawable buildFallbackForPhoto(TLRPC.Photo photo, boolean sameAsMainAvatar) {
        if (sameAsMainAvatar) {
            final android.graphics.drawable.Drawable av = buildAvatarBitmapFallbackDrawable();
            if (av != null) {
                return av;
            }
        }
        return buildStrippedThumb(photo);
    }

    private static boolean hasRealPhotoDrawable(ImageReceiver rx) {
        if (rx == null) {
            return false;
        }
        if (rx.hasImageLoaded() || rx.getAnimation() != null || rx.getThumbBitmap() != null) {
            return true;
        }
        final android.graphics.drawable.Drawable st = rx.getStaticThumb();
        return st != null && !(st instanceof AvatarDrawable);
    }

    private void clearNeighborPhotoReceivers() {
        this.prevPhotoId = Long.MIN_VALUE;
        this.nextPhotoId = Long.MIN_VALUE;
        if (this.prevPhotoReceiver != null) {
            this.prevPhotoReceiver.stopAnimation();
            this.prevPhotoReceiver.clearImage();
        }
        if (this.nextPhotoReceiver != null) {
            this.nextPhotoReceiver.stopAnimation();
            this.nextPhotoReceiver.clearImage();
        }
    }

    private void clearExpandedPhotosState() {
        this.expandedPhotosDialogId = Long.MIN_VALUE;
        this.expandedPhotosPrimaryId = Long.MIN_VALUE;
        this.expandedPhotosAvatarPhotoId = Long.MIN_VALUE;
        this.expandedPhotoIndex = 0;
        this.expandedPhotos.clear();
        this.expandedPhotosLoading = false;
        clearNeighborPhotoReceivers();
    }

    private void restoreAvatarReceiversVisible(ImageReceiver extra) {
        if (extra != null && !extra.getVisible()) {
            extra.setVisible(true, true);
        }
        if (this.avatarReceiver != null && !this.avatarReceiver.getVisible()) {
            this.avatarReceiver.setVisible(true, true);
        }
        if (this.fullPhotoReceiver != null && !this.fullPhotoReceiver.getVisible()) {
            this.fullPhotoReceiver.setVisible(true, true);
        }
        if (this.prevPhotoReceiver != null && !this.prevPhotoReceiver.getVisible()) {
            this.prevPhotoReceiver.setVisible(true, false);
        }
        if (this.nextPhotoReceiver != null && !this.nextPhotoReceiver.getVisible()) {
            this.nextPhotoReceiver.setVisible(true, false);
        }
        if (this.rootView != null) {
            this.rootView.invalidate();
        }
    }

    private static boolean locationsMatch(TLRPC.FileLocation a, TLRPC.FileLocation b) {
        return a != null && b != null
                && (a.volume_id != 0L || a.local_id != 0)
                && a.volume_id == b.volume_id && a.local_id == b.local_id;
    }

    private static boolean matchesPhotoLocation(TLRPC.Photo photo, TLRPC.FileLocation fl) {
        if (photo == null || fl == null || (fl.volume_id == 0L && fl.local_id == 0)) {
            return false;
        }
        if (photo.sizes != null) {
            for (int i = 0; i < photo.sizes.size(); i++) {
                final TLRPC.PhotoSize ps = photo.sizes.get(i);
                if (ps != null && locationsMatch(ps.location, fl)) {
                    return true;
                }
            }
        }
        if (photo.video_sizes != null) {
            for (int i = 0; i < photo.video_sizes.size(); i++) {
                final TLRPC.VideoSize vs = photo.video_sizes.get(i);
                if (vs != null && locationsMatch(vs.location, fl)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean photoListsHaveSameIds(ArrayList<TLRPC.Photo> a, ArrayList<TLRPC.Photo> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            final TLRPC.Photo pa = a.get(i);
            final TLRPC.Photo pb = b.get(i);
            if ((pa != null ? pa.id : 0L) != (pb != null ? pb.id : 0L)) {
                return false;
            }
        }
        return true;
    }

    private void applyLoadedExpandedPhotos(long reqDialogId, ArrayList<TLRPC.Photo> list, long avatarIdNow, long primaryIdFallback) {
        final long keepPhotoId = (this.expandedPhotoIndex >= 0 && this.expandedPhotoIndex < this.expandedPhotos.size()
                && this.expandedPhotos.get(this.expandedPhotoIndex) != null)
                ? this.expandedPhotos.get(this.expandedPhotoIndex).id : 0L;
        final boolean sameList = photoListsHaveSameIds(this.expandedPhotos, list);
        final long firstId = !list.isEmpty() && list.get(0) != null ? list.get(0).id : primaryIdFallback;
        this.expandedPhotos.clear();
        this.expandedPhotos.addAll(list);
        this.expandedPhotosDialogId = reqDialogId;
        this.expandedPhotosPrimaryId = firstId;
        this.expandedPhotosAvatarPhotoId = avatarIdNow;
        int resolvedIdx = 0;
        if (keepPhotoId != 0L && (this.expandProgress > 0.05f || this.expandedPhotoIndex > 0)) {
            int found = -1;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i) != null && list.get(i).id == keepPhotoId) {
                    found = i;
                    break;
                }
            }
            resolvedIdx = found >= 0 ? found : Math.max(0, Math.min(this.expandedPhotoIndex, Math.max(0, list.size() - 1)));
        } else {
            resolvedIdx = Math.max(0, Math.min(this.expandedPhotoIndex, Math.max(0, list.size() - 1)));
        }
        this.expandedPhotoIndex = resolvedIdx;
        if (!sameList) {
            // Invalidate neighbor slot tracking only if the photo at that slot actually changed.
            final long wantPrev = resolvedIdx > 0 && list.get(resolvedIdx - 1) != null ? list.get(resolvedIdx - 1).id : Long.MIN_VALUE;
            final long wantNext = resolvedIdx + 1 < list.size() && list.get(resolvedIdx + 1) != null ? list.get(resolvedIdx + 1).id : Long.MIN_VALUE;
            if (this.prevPhotoId != wantPrev) {
                this.prevPhotoId = Long.MIN_VALUE;
                if (wantPrev == Long.MIN_VALUE && this.prevPhotoReceiver != null) {
                    this.prevPhotoReceiver.clearImage();
                }
            }
            if (this.nextPhotoId != wantNext) {
                this.nextPhotoId = Long.MIN_VALUE;
                if (wantNext == Long.MIN_VALUE && this.nextPhotoReceiver != null) {
                    this.nextPhotoReceiver.clearImage();
                }
            }
        }
        if (resolvedIdx < list.size() && list.get(resolvedIdx) != null) {
            final TLRPC.Photo cur = list.get(resolvedIdx);
            if ((cur.id != 0L && cur.id != this.lastBoundFullPhotoId) || !this.lastBoundHasFullPhoto) {
                bindPhotoToFullReceiver(this.fullPhotoReceiver, cur, true);
            }
        }
        if (this.expandProgress > 0.05f) {
            prefetchAdjacentPhotos();
        }
        if (this.rootView != null) this.rootView.invalidate();
    }

    private void ensureExpandedPhotosLoaded() {
        ensureExpandedPhotosLoaded(false);
    }

    private void ensureExpandedPhotosLoaded(boolean force) {
        final TLRPC.Photo primary = pickProfileFullPhoto();
        final long primaryId = primary != null ? primary.id
                : (hasValidUserPhoto() ? this.currentUser.photo.photo_id
                : (hasValidChatPhoto() ? this.currentChat.photo.photo_id : 0L));
        if (this.expandedPhotosLoading && !force) return;
        if (!force && this.expandedPhotosDialogId == this.dialogId && this.expandedPhotosPrimaryId == primaryId && !this.expandedPhotos.isEmpty()) {
            return;
        }
        final long reqDialogId = this.dialogId;
        this.expandedPhotosLoading = true;
        if (this.currentUser != null) {
            final TLMethod_photos_getUserPhotos req = new TLMethod_photos_getUserPhotos();
            req.user_id = getMessagesController().getInputUser(this.currentUser);
            req.offset = 0;
            req.max_id = 0;
            req.limit = 40;
            getConnectionsManager().sendRequest((org.telegram.tgnet.TLMethod<?>) req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                this.expandedPhotosLoading = false;
                if (isFinishing() || this.dialogId != reqDialogId) return;
                final ArrayList<TLRPC.Photo> list = new ArrayList<>();
                final TLGen_UserFull uf = this.userInfo != null ? this.userInfo : getMessagesController().getUserFull(reqDialogId);
                if (uf != null && uf.personal_photo instanceof TLRPC.TL_photo) {
                    list.add(uf.personal_photo);
                }
                if (response instanceof TLGen_photos_Photos) {
                    final TLGen_photos_Photos res = (TLGen_photos_Photos) response;
                    if (res.users != null && !res.users.isEmpty()) {
                        getMessagesStorage().putUsersAndChats(res.users, null, true, true);
                        getMessagesController().putUsers(res.users, false);
                    }
                    if (res.photos != null) {
                        for (int i = 0; i < res.photos.size(); i++) {
                            final TLRPC.Photo p = res.photos.get(i);
                            if (p == null || p instanceof TLRPC.TL_photoEmpty) continue;
                            boolean dup = false;
                            for (int j = 0; j < list.size(); j++) {
                                if (list.get(j).id == p.id && p.id != 0L) { dup = true; break; }
                            }
                            if (!dup) list.add(p);
                        }
                    }
                }
                if (this.myProfile && UserObject.hasFallbackPhoto(uf) && uf.fallback_photo instanceof TLRPC.TL_photo) {
                    boolean dup = false;
                    for (int j = 0; j < list.size(); j++) {
                        if (list.get(j).id == uf.fallback_photo.id && uf.fallback_photo.id != 0L) { dup = true; break; }
                    }
                    if (!dup) list.add(uf.fallback_photo);
                }
                if (list.isEmpty()) {
                    final TLRPC.Photo curPrimary = pickProfileFullPhoto();
                    if (curPrimary != null) list.add(curPrimary);
                }
                final long avatarIdNow = hasValidUserPhoto() ? this.currentUser.photo.photo_id : 0L;
                applyLoadedExpandedPhotos(reqDialogId, list, avatarIdNow, avatarIdNow);
            }));
        } else if (this.currentChat != null) {
            final ArrayList<TLRPC.Photo> list = new ArrayList<>();
            if (primary != null) list.add(primary);
            final TLMethod_messages_search req = new TLMethod_messages_search();
            req.peer = getMessagesController().getInputPeer(-this.currentChat.id);
            req.filter = new TLGen_MessagesFilter_inputMessagesFilterChatPhotos();
            req.q = "";
            req.limit = 30;
            getConnectionsManager().sendRequest((org.telegram.tgnet.TLMethod<?>) req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                this.expandedPhotosLoading = false;
                if (isFinishing() || this.dialogId != reqDialogId) return;
                if (response instanceof TLGen_messages_Messages) {
                    final TLGen_messages_Messages res = (TLGen_messages_Messages) response;
                    if (res.messages != null) {
                        for (int i = 0; i < res.messages.size(); i++) {
                            final TLRPC.Message m = res.messages.get(i);
                            if (m != null && m.action instanceof TLGen_MessageAction_messageActionChatEditPhoto && m.action.photo instanceof TLRPC.TL_photo) {
                                final TLRPC.Photo p = m.action.photo;
                                boolean dup = false;
                                for (int j = 0; j < list.size(); j++) {
                                    if (list.get(j).id == p.id && p.id != 0L) { dup = true; break; }
                                }
                                if (!dup) list.add(p);
                            }
                        }
                    }
                }
                final long avatarIdNow = hasValidChatPhoto() ? this.currentChat.photo.photo_id : 0L;
                applyLoadedExpandedPhotos(reqDialogId, list, avatarIdNow, primaryId);
            }));
        } else {
            this.expandedPhotosLoading = false;
        }
    }

    private void applyFullPhotoStateMetadata(TLRPC.Photo photo) {
        if (photo == null) return;
        final TLRPC.VideoSize vs = pickLargestNonFrameVideoSize(photo);
        patchVideoSizeLocation(vs, photo);
        this.lastBoundHasFullPhoto = true;
        this.lastBoundFullPhotoId = photo.id;
        if (vs != null) {
            final ImageLocation vidLoc = ImageLocation.getForPhoto(vs, photo);
            this.lastBoundFullPhotoIsVideo = true;
            this.lastBoundFullPhotoVideoTs = vs.video_start_ts;
            this.lastBoundFullVideoFileLocation = vidLoc != null ? vidLoc.location : null;
            this.lastBoundFullVideoStreamForced = false;
        } else {
            this.lastBoundFullPhotoIsVideo = false;
            this.lastBoundFullPhotoVideoTs = 0.0;
            this.lastBoundFullVideoFileLocation = null;
            this.lastBoundFullVideoStreamForced = false;
        }
        if (this.fullPhotoReceiver != null) {
            this.fullPhotoReceiver.setAllowStartAnimation(true);
            this.fullPhotoReceiver.setAllowStartLottieAnimation(true);
            this.fullPhotoReceiver.setAutoRepeat(1);
            if (!PhotoViewer.getInstance().isVisible() && !this.fullPhotoReceiver.getVisible()) {
                this.fullPhotoReceiver.setVisible(true, false);
            }
        }
        if (this.rootView != null) {
            this.rootView.resetExpandedPhotoAnim();
        }
    }

    private void bindPhotoToFullReceiver(ImageReceiver rx, TLRPC.Photo photo, boolean updateVideoState) {
        if (rx == null || photo == null) return;
        final String parent = "avatar_" + this.dialogId;
        final TLRPC.PhotoSize hi = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 1280);
        final TLRPC.PhotoSize thumb = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 160);
        patchPhotoSizeLocation(hi, photo);
        patchPhotoSizeLocation(thumb, photo);
        final ImageLocation hiLoc = hi != null ? ImageLocation.getForPhoto(hi, photo) : null;
        final ImageLocation thumbLoc = (thumb != null && !(thumb instanceof TLRPC.TL_photoStrippedSize))
                ? ImageLocation.getForPhoto(thumb, photo) : null;
        final String thumbFilter = thumbLoc != null ? "100_100" : null;
        final boolean sameAsMainAvatar = photo.id != 0L && photo.id == this.lastBoundAvatarPhotoId;
        final android.graphics.drawable.Drawable staticThumb = buildFallbackForPhoto(photo, sameAsMainAvatar);
        final TLRPC.VideoSize vs = pickLargestNonFrameVideoSize(photo);
        patchVideoSizeLocation(vs, photo);
        rx.setAllowStartAnimation(updateVideoState);
        rx.setAllowStartLottieAnimation(updateVideoState);
        rx.setAutoRepeat(1);
        if (!PhotoViewer.getInstance().isVisible() && !rx.getVisible()) {
            rx.setVisible(true, false);
        }
        if (vs != null) {
            final ImageLocation vidLoc = ImageLocation.getForPhoto(vs, photo);
            if (updateVideoState) {
                this.lastBoundFullPhotoIsVideo = true;
                this.lastBoundFullPhotoVideoTs = vs.video_start_ts;
                this.lastBoundFullVideoFileLocation = vidLoc != null ? vidLoc.location : null;
                this.lastBoundFullVideoStreamForced = false;
            }
            rx.setImage(vidLoc, org.telegram.messenger.ImageLoader.AUTOPLAY_FILTER,
                    hiLoc, null, thumbLoc, thumbFilter, staticThumb,
                    Math.max(0, vs.size), "mp4", parent, 1);
            if (!updateVideoState) {
                rx.stopAnimation();
            }
        } else {
            if (updateVideoState) {
                this.lastBoundFullPhotoIsVideo = false;
                this.lastBoundFullPhotoVideoTs = 0.0;
                this.lastBoundFullVideoFileLocation = null;
                this.lastBoundFullVideoStreamForced = false;
            }
            rx.setImage(null, null, hiLoc, null, thumbLoc, thumbFilter, staticThumb,
                    hi != null ? Math.max(0, hi.size) : 0, null, parent, 1);
        }
        if (updateVideoState) {
            this.lastBoundHasFullPhoto = true;
            this.lastBoundFullPhotoId = photo.id;
            if (this.rootView != null) this.rootView.resetExpandedPhotoAnim();
        }
    }

    private void prefetchAdjacentPhotos() {
        final int count = this.expandedPhotos.size();
        if (count <= 1) {
            return;
        }
        final int prevIdx = this.expandedPhotoIndex - 1;
        if (prevIdx >= 0 && prevIdx < count && this.prevPhotoReceiver != null) {
            final TLRPC.Photo prevPhoto = this.expandedPhotos.get(prevIdx);
            final long pid = prevPhoto != null ? prevPhoto.id : 0L;
            if (prevPhoto != null && (pid == 0L || this.prevPhotoId != pid || !this.prevPhotoReceiver.hasImageSet())) {
                bindPhotoToFullReceiver(this.prevPhotoReceiver, prevPhoto, false);
                this.prevPhotoId = pid != 0L ? pid : Long.MIN_VALUE;
            }
        } else if (this.prevPhotoId != Long.MIN_VALUE) {
            this.prevPhotoId = Long.MIN_VALUE;
            if (this.prevPhotoReceiver != null) {
                this.prevPhotoReceiver.stopAnimation();
                this.prevPhotoReceiver.clearImage();
            }
        }
        final int nextIdx = this.expandedPhotoIndex + 1;
        if (nextIdx >= 0 && nextIdx < count && this.nextPhotoReceiver != null) {
            final TLRPC.Photo nextPhoto = this.expandedPhotos.get(nextIdx);
            final long nid = nextPhoto != null ? nextPhoto.id : 0L;
            if (nextPhoto != null && (nid == 0L || this.nextPhotoId != nid || !this.nextPhotoReceiver.hasImageSet())) {
                bindPhotoToFullReceiver(this.nextPhotoReceiver, nextPhoto, false);
                this.nextPhotoId = nid != 0L ? nid : Long.MIN_VALUE;
            }
        } else if (this.nextPhotoId != Long.MIN_VALUE) {
            this.nextPhotoId = Long.MIN_VALUE;
            if (this.nextPhotoReceiver != null) {
                this.nextPhotoReceiver.stopAnimation();
                this.nextPhotoReceiver.clearImage();
            }
        }
    }

    private void rotateExpandedReceiversTo(int targetIndex) {
        final int cur = this.expandedPhotoIndex;
        if (targetIndex < 0 || targetIndex >= this.expandedPhotos.size() || targetIndex == cur) return;
        final TLRPC.Photo oldPhoto = (cur >= 0 && cur < this.expandedPhotos.size()) ? this.expandedPhotos.get(cur) : null;
        final long oldId = oldPhoto != null ? oldPhoto.id : this.lastBoundFullPhotoId;
        final TLRPC.Photo newPhoto = this.expandedPhotos.get(targetIndex);
        final long newId = newPhoto != null ? newPhoto.id : 0L;
        final int delta = targetIndex - cur;
        this.expandedPhotoIndex = targetIndex;
        if (delta == 1 && this.prevPhotoReceiver != null && this.nextPhotoReceiver != null && this.fullPhotoReceiver != null) {
            final boolean nextReady = newId != 0L && this.nextPhotoId == newId && this.nextPhotoReceiver.hasImageSet();
            final ImageReceiver recycled = this.prevPhotoReceiver;
            recycled.stopAnimation();
            recycled.setAllowStartAnimation(false);
            this.fullPhotoReceiver.stopAnimation();
            this.fullPhotoReceiver.setAllowStartAnimation(false);
            this.prevPhotoReceiver = this.fullPhotoReceiver;
            this.prevPhotoId = oldId != 0L ? oldId : Long.MIN_VALUE;
            this.fullPhotoReceiver = this.nextPhotoReceiver;
            this.nextPhotoReceiver = recycled;
            this.nextPhotoId = Long.MIN_VALUE;
            if (nextReady) {
                applyFullPhotoStateMetadata(newPhoto);
            } else {
                bindPhotoToFullReceiver(this.fullPhotoReceiver, newPhoto, true);
            }
        } else if (delta == -1 && this.prevPhotoReceiver != null && this.nextPhotoReceiver != null && this.fullPhotoReceiver != null) {
            final boolean prevReady = newId != 0L && this.prevPhotoId == newId && this.prevPhotoReceiver.hasImageSet();
            final ImageReceiver recycled = this.nextPhotoReceiver;
            recycled.stopAnimation();
            recycled.setAllowStartAnimation(false);
            this.fullPhotoReceiver.stopAnimation();
            this.fullPhotoReceiver.setAllowStartAnimation(false);
            this.nextPhotoReceiver = this.fullPhotoReceiver;
            this.nextPhotoId = oldId != 0L ? oldId : Long.MIN_VALUE;
            this.fullPhotoReceiver = this.prevPhotoReceiver;
            this.prevPhotoReceiver = recycled;
            this.prevPhotoId = Long.MIN_VALUE;
            if (prevReady) {
                applyFullPhotoStateMetadata(newPhoto);
            } else {
                bindPhotoToFullReceiver(this.fullPhotoReceiver, newPhoto, true);
            }
        } else {
            bindPhotoToFullReceiver(this.fullPhotoReceiver, newPhoto, true);
        }
        if (this.expandProgress > 0.05f) {
            prefetchAdjacentPhotos();
        }
    }

    private void selectExpandedPhoto(int targetIndex) {
        if (targetIndex < 0 || targetIndex >= this.expandedPhotos.size()) return;
        if (targetIndex == this.expandedPhotoIndex) return;
        rotateExpandedReceiversTo(targetIndex);
        if (this.rootView != null) {
            this.rootView.invalidate();
        }
    }

    private void stepExpandedPhoto(int delta, boolean fromDrag) {
        final int next = this.expandedPhotoIndex + delta;
        if (next < 0 || next >= this.expandedPhotos.size() || next == this.expandedPhotoIndex) return;
        rotateExpandedReceiversTo(next);
        if (this.rootView != null) {
            this.rootView.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            this.rootView.startAvatarSlide(delta > 0 ? +1 : -1, fromDrag);
        }
    }

    private void openPhotoInViewer(TLRPC.Photo photo, TLRPC.FileLocation fallbackFileLoc, ImageLocation fallbackThumbLoc) {
        if (getParentActivity() == null) return;
        if (this.rootView != null) {
            this.rootView.settleExpandAndStretchIfIdle(true);
        }
        PhotoViewer.getInstance().setParentActivity(this);
        TLRPC.FileLocation fileLoc = fallbackFileLoc;
        ImageLocation thumbLoc = fallbackThumbLoc;
        ImageLocation videoLoc = null;
        if (photo != null) {
            final TLRPC.PhotoSize big = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 1280);
            patchPhotoSizeLocation(big, photo);
            if (big != null && big.location != null) {
                fileLoc = big.location;
                thumbLoc = ImageLocation.getForPhoto(big, photo);
            }
            final TLRPC.VideoSize vs = pickLargestNonFrameVideoSize(photo);
            patchVideoSizeLocation(vs, photo);
            if (vs != null) {
                videoLoc = ImageLocation.getForPhoto(vs, photo);
            }
        }
        if (fileLoc == null) {
            if (hasValidUserPhoto() && this.currentUser.photo.photo_big != null) {
                fileLoc = this.currentUser.photo.photo_big;
                if (this.currentUser.photo.dc_id != 0) fileLoc.dc_id = this.currentUser.photo.dc_id;
            } else if (hasValidChatPhoto() && this.currentChat.photo.photo_big != null) {
                fileLoc = this.currentChat.photo.photo_big;
                if (this.currentChat.photo.dc_id != 0) fileLoc.dc_id = this.currentChat.photo.dc_id;
            }
        }
        if (fileLoc == null) return;
        final TLRPC.Photo openedPhoto = photo;
        final TLRPC.FileLocation openedLoc = fileLoc;
        final ImageReceiver openedRec = (this.expandProgress > 0.5f && this.fullPhotoReceiver != null && hasRealPhotoDrawable(this.fullPhotoReceiver))
                ? this.fullPhotoReceiver : this.avatarReceiver;
        final boolean[] closedMatched = new boolean[]{true};
        final int[] pendingClosedIdx = new int[]{-1};
        final PhotoViewer.PhotoViewerProvider pvProvider = new PhotoViewer.EmptyPhotoViewerProvider() {
            private boolean matchesCurrent(TLRPC.FileLocation fl) {
                final TLRPC.Photo curPhoto = (expandProgress > 0.5f && expandedPhotoIndex >= 0 && expandedPhotoIndex < expandedPhotos.size())
                        ? expandedPhotos.get(expandedPhotoIndex)
                        : (openedPhoto != null ? openedPhoto : pickProfileFullPhoto());
                if (matchesPhotoLocation(curPhoto, fl)) {
                    return true;
                }
                if (locationsMatch(fl, openedLoc)) {
                    return true;
                }
                if (expandedPhotoIndex == 0 || expandProgress <= 0.5f) {
                    if (openedPhoto != null && matchesPhotoLocation(openedPhoto, fl)) {
                        return true;
                    }
                    if (hasValidUserPhoto() && (locationsMatch(currentUser.photo.photo_big, fl) || locationsMatch(currentUser.photo.photo_small, fl))) {
                        return true;
                    }
                    if (hasValidChatPhoto() && (locationsMatch(currentChat.photo.photo_big, fl) || locationsMatch(currentChat.photo.photo_small, fl))) {
                        return true;
                    }
                }
                return false;
            }

            @Override
            public PhotoViewer.PlaceProviderObject getPlaceForPhoto(MessageObject messageObject, TLRPC.FileLocation fl, int index, boolean needPreview, boolean closing) {
                if (fl == null || rootView == null || !rootView.isAttachedToWindow()) {
                    if (closing) closedMatched[0] = false;
                    return null;
                }
                if (!matchesCurrent(fl)) {
                    if (closing) {
                        closedMatched[0] = false;
                        if (expandProgress > 0.5f) {
                            for (int k = 0; k < expandedPhotos.size(); k++) {
                                if (matchesPhotoLocation(expandedPhotos.get(k), fl)) {
                                    pendingClosedIdx[0] = k;
                                    break;
                                }
                            }
                        }
                    }
                    return null;
                }
                final ImageReceiver rec = (expandProgress > 0.5f && fullPhotoReceiver != null && hasRealPhotoDrawable(fullPhotoReceiver))
                        ? fullPhotoReceiver : avatarReceiver;
                if (rec == null) {
                    if (closing) closedMatched[0] = false;
                    return null;
                }
                final ImageReceiver.BitmapHolder thumb = rec.getBitmapSafe();
                if (closing && thumb == null) {
                    closedMatched[0] = false;
                    return null;
                }
                final int[] coords = new int[2];
                rootView.getLocationInWindow(coords);
                final PhotoViewer.PlaceProviderObject obj = new PhotoViewer.PlaceProviderObject();
                obj.viewX = coords[0];
                obj.viewY = coords[1];
                obj.parentView = rootView;
                obj.imageReceiver = rec;
                obj.keepImageReceiverVisible = (rec == fullPhotoReceiver);
                obj.dialogId = dialogId;
                obj.canEdit = myProfile;
                obj.thumb = thumb;
                obj.size = -1;
                obj.radius = rec.getRoundRadius(true);
                obj.scale = 1.0f;
                if (closing) closedMatched[0] = true;
                return obj;
            }

            @Override
            public void onPreClose() {
                if (!closedMatched[0] || openedRec != avatarReceiver) {
                    restoreAvatarReceiversVisible(openedRec);
                }
            }

            @Override
            public void willHidePhotoViewer() {
                restoreAvatarReceiversVisible(openedRec);
            }

            @Override
            public void onClose() {
                restoreAvatarReceiversVisible(openedRec);
                if (pendingClosedIdx[0] >= 0 && expandProgress > 0.5f && pendingClosedIdx[0] < expandedPhotos.size()) {
                    selectExpandedPhoto(pendingClosedIdx[0]);
                }
                if (rootView != null) {
                    rootView.resetExpandedPhotoAnim();
                    if (lastBoundFullPhotoIsVideo && expandProgress > 0.08f && fullPhotoReceiver != null) {
                        fullPhotoReceiver.setAllowStartAnimation(true);
                        fullPhotoReceiver.startAnimation(true);
                    }
                    rootView.settleExpandAndStretchIfIdle(true);
                    rootView.invalidate();
                }
                if (glassEngine != null && rootView != null && rootView.isAttachedToWindow()) {
                    glassEngine.invalidate();
                }
                if (dialogPhotosDirtyWhileViewerOpen) {
                    dialogPhotosDirtyWhileViewerOpen = false;
                    ensureExpandedPhotosLoaded(true);
                }
            }
        };
        if (this.dialogId != 0L) {
            final MessagesController.DialogPhotos dp = getMessagesController().getDialogPhotos(this.dialogId);
            if (dp != null && (dp.photos.size() <= 1 || dp.fromCache)) {
                dp.load(0, MessagesController.DialogPhotos.STEP);
            }
        }
        PhotoViewer.getInstance().openPhotoWithVideo(fileLoc, thumbLoc, videoLoc, pvProvider);
    }

    private void openSingleAvatarPhoto() {
        if (getParentActivity() == null) return;
        final TLRPC.Photo fullPhoto = pickProfileFullPhoto();
        if (this.currentUser != null) {
            final TLRPC.FileLocation loc = this.currentUser.photo != null ? this.currentUser.photo.photo_big : null;
            openPhotoInViewer(fullPhoto, loc, loc != null ? ImageLocation.getForUserOrChat(this.currentUser, 0) : null);
            return;
        }
        if (this.currentChat != null) {
            final TLRPC.FileLocation loc = this.currentChat.photo != null ? this.currentChat.photo.photo_big : null;
            openPhotoInViewer(fullPhoto, loc, loc != null ? ImageLocation.getForUserOrChat(this.currentChat, 0) : null);
        }
    }

    /** Full avatar gallery with swipe/preview and «Сделать основной» (for «переливашка» circular avatar preview). */
    private void openAvatarGallery() {
        final android.app.Activity act = getParentActivity();
        if (act == null) return;
        if (this.currentUser == null) {
            openSingleAvatarPhoto();
            return;
        }
        final TLMethod_photos_getUserPhotos req = new TLMethod_photos_getUserPhotos();
        req.user_id = getMessagesController().getInputUser(this.currentUser);
        req.offset = 0;
        req.max_id = 0;
        req.limit = 40;
        getConnectionsManager().sendRequest((org.telegram.tgnet.TLMethod<?>) req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (getParentActivity() == null) return;
            final ArrayList<TLRPC.Photo> photos = new ArrayList<>();
            if (response instanceof TLGen_photos_Photos) {
                final TLGen_photos_Photos res = (TLGen_photos_Photos) response;
                if (res.photos != null) {
                    for (int i = 0; i < res.photos.size(); i++) {
                        final TLRPC.Photo p = res.photos.get(i);
                        if (p != null && !(p instanceof TLRPC.TL_photoEmpty)) photos.add(p);
                    }
                }
            }
            if (photos.size() <= 1 && !this.myProfile) {
                openSingleAvatarPhoto();
                return;
            }
            if (photos.isEmpty()) {
                openSingleAvatarPhoto();
                return;
            }
            final android.widget.LinearLayout sheet = new android.widget.LinearLayout(act);
            sheet.setOrientation(android.widget.LinearLayout.VERTICAL);
            sheet.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(16));
            final android.widget.TextView title = new android.widget.TextView(act);
            title.setTypeface(IosFonts.bold());
            title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 18);
            title.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            title.setText(IosgramConfig.t("Аватарки профиля", "Profile Photos") + " (" + photos.size() + ")");
            sheet.addView(title, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

            final android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(act);
            hsv.setHorizontalScrollBarEnabled(false);
            final android.widget.LinearLayout row = new android.widget.LinearLayout(act);
            row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            hsv.addView(row);
            sheet.addView(hsv, LayoutHelper.createLinear(-1, -2));

            final org.telegram.ui.ActionBar.BottomSheet bs = new org.telegram.ui.ActionBar.BottomSheet(act, false);
            bs.setCustomView(sheet);

            final long currentMainId = (this.currentUser != null && this.currentUser.photo != null && this.currentUser.photo.photo_id != 0L)
                    ? this.currentUser.photo.photo_id
                    : (this.userInfo != null && this.userInfo.profile_photo instanceof TLRPC.TL_photo ? this.userInfo.profile_photo.id : 0L);
            if (currentMainId != 0L) {
                for (int mi = 1; mi < photos.size(); mi++) {
                    if (photos.get(mi).id == currentMainId) {
                        photos.add(0, photos.remove(mi));
                        break;
                    }
                }
            }
            for (int i = 0; i < photos.size(); i++) {
                final TLRPC.Photo photo = photos.get(i);
                final int idx = i;
                final boolean isMain = currentMainId != 0L ? (photo.id == currentMainId) : (idx == 0);
                final android.widget.LinearLayout col = new android.widget.LinearLayout(act);
                col.setOrientation(android.widget.LinearLayout.VERTICAL);
                col.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                final org.telegram.ui.Components.BackupImageView biv = new org.telegram.ui.Components.BackupImageView(act);
                biv.setRoundRadius(AndroidUtilities.dp(isMain ? 64 : 18));
                final TLRPC.PhotoSize big = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 640);
                final TLRPC.PhotoSize small = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 160);
                patchPhotoSizeLocation(big, photo);
                patchPhotoSizeLocation(small, photo);
                final android.graphics.drawable.Drawable stripped = buildStrippedThumb(photo);
                biv.setImage(ImageLocation.getForPhoto(big, photo), "240_240", ImageLocation.getForPhoto(small, photo), "100_100", stripped, null, null, 0, photo);
                biv.setOnClickListener(v -> {
                    bs.dismiss();
                    if (big != null && big.location != null) {
                        openPhotoInViewer(photo, big.location, ImageLocation.getForPhoto(big, photo));
                    } else {
                        openSingleAvatarPhoto();
                    }
                });
                col.addView(biv, LayoutHelper.createLinear(128, 128));
                if (this.myProfile) {
                    final android.widget.TextView btn = new android.widget.TextView(act);
                    btn.setTypeface(IosFonts.semibold());
                    btn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 12);
                    btn.setGravity(android.view.Gravity.CENTER);
                    btn.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(6), AndroidUtilities.dp(10), AndroidUtilities.dp(6));
                    if (isMain) {
                        btn.setText(IosgramConfig.t("Основная", "Main"));
                        btn.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
                    } else {
                        btn.setText(IosgramConfig.t("Сделать основной", "Set as Main"));
                        btn.setTextColor(IosColors.accent());
                        btn.setBackground(org.telegram.ui.ios.IosLiquidPillDrawable.filterPill(false, Theme.isCurrentThemeDark()));
                        btn.setOnClickListener(v -> {
                            final TLMethod_photos_updateProfilePhoto upd = new TLMethod_photos_updateProfilePhoto();
                            final TLGen_InputPhoto_inputPhoto ip = new TLGen_InputPhoto_inputPhoto();
                            ip.id = photo.id;
                            ip.access_hash = photo.access_hash;
                            ip.file_reference = photo.file_reference != null ? photo.file_reference : new byte[0];
                            upd.id = ip;
                            getConnectionsManager().sendRequest(upd, (r2, e2) -> AndroidUtilities.runOnUIThread(() -> {
                                if (e2 == null) {
                                    bs.dismiss();
                                    TLRPC.Photo newPhoto = photo;
                                    if (r2 instanceof TLGen_photos_Photo) {
                                        final TLGen_photos_Photo pp = (TLGen_photos_Photo) r2;
                                        if (pp.users != null && !pp.users.isEmpty()) {
                                            getMessagesController().putUsers(pp.users, false);
                                        }
                                        if (pp.photo instanceof TLRPC.TL_photo) {
                                            newPhoto = pp.photo;
                                        }
                                    }
                                    TLGen_User user = getMessagesController().getUser(getUserConfig().getClientUserId());
                                    if (user == null) user = this.currentUser;
                                    if (user != null) {
                                        final TLRPC.PhotoSize bigSize = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(newPhoto.sizes, 800);
                                        final TLRPC.PhotoSize smallSize = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(newPhoto.sizes, 90);
                                        if (user.photo == null || user.photo instanceof TLRPC.TL_userProfilePhotoEmpty) {
                                            user.photo = new TLRPC.TL_userProfilePhoto();
                                        }
                                        user.photo.photo_id = newPhoto.id;
                                        if (newPhoto.dc_id != 0) user.photo.dc_id = newPhoto.dc_id;
                                        user.photo.has_video = newPhoto.video_sizes != null && !newPhoto.video_sizes.isEmpty();
                                        if (smallSize != null && smallSize.location != null) user.photo.photo_small = smallSize.location;
                                        if (bigSize != null && bigSize.location != null) user.photo.photo_big = bigSize.location;
                                        getUserConfig().setCurrentUser(user);
                                        getUserConfig().saveConfig(true);
                                        final ArrayList<TLGen_User> users = new ArrayList<>(1);
                                        users.add(user);
                                        getMessagesStorage().putUsersAndChats(users, null, false, true);
                                        final TLGen_UserFull uf = getMessagesController().getUserFull(user.id);
                                        if (uf != null) {
                                            uf.profile_photo = newPhoto;
                                            getMessagesStorage().updateUserInfo(uf, false);
                                            this.userInfo = uf;
                                        }
                                        getMessagesController().getDialogPhotos(user.id).reset();
                                        getMessagesController().getDialogPhotos(user.id).load(0, MessagesController.DialogPhotos.STEP);
                                        this.currentUser = user;
                                        getNotificationCenter().postNotificationName(NotificationCenter.mainUserInfoChanged);
                                        getNotificationCenter().postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_AVATAR);
                                    }
                                    this.expandedPhotosDialogId = Long.MIN_VALUE;
                                    this.expandedPhotosPrimaryId = Long.MIN_VALUE;
                                    this.expandedPhotosAvatarPhotoId = Long.MIN_VALUE;
                                    this.expandedPhotoIndex = 0;
                                    this.expandedPhotos.clear();
                                    this.expandedPhotosLoading = false;
                                    this.lastBoundAvatarPhotoId = Long.MIN_VALUE;
                                    this.lastBoundFullPhotoId = Long.MIN_VALUE;
                                    this.lastRequestedFullUserPhotoId = Long.MIN_VALUE;
                                    if (this.currentUser != null) {
                                        getMessagesController().loadFullUser(this.currentUser, this.classGuid, true);
                                    }
                                    bindAvatarAndBackdrop();
                                    BulletinFactory.of(IosgramProfileV2Activity.this).createSimpleBulletin(R.raw.contact_check,
                                        IosgramConfig.t("Главная аватарка обновлена", "Main photo updated")).show();
                                } else {
                                    BulletinFactory.of(IosgramProfileV2Activity.this).createErrorBulletin(
                                        IosgramConfig.t("Не удалось обновить аватарку", "Failed to update photo")).show();
                                }
                            }));
                        });
                    }
                    col.addView(btn, LayoutHelper.createLinear(-2, -2, 0, 8, 0, 0));
                }
                row.addView(col, LayoutHelper.createLinear(-2, -2, idx == 0 ? 0 : 12, 0, 0, 0));
            }
            showDialog(bs);
        }));
    }

        public boolean lambda_onAvatarTapped_64(long j, int i, int i2, int i3, StoryViewer.TransitionViewHolder transitionViewHolder) {
        ProfileV2RootView profileV2RootView = this.rootView;
        if (profileV2RootView == null) {
            return false;
        }
        transitionViewHolder.view = profileV2RootView;
        transitionViewHolder.avatarImage = this.avatarReceiver;
        transitionViewHolder.clipParent = profileV2RootView;
        transitionViewHolder.clipTop = 0.0f;
        transitionViewHolder.clipBottom = this.rootView.getHeight();
        return true;
    }

    private final class ProfileV2RootView extends FrameLayout implements NestedScrollingParent3 {
        /** Inline emoji status next to the name and the «когда?» capsule for a hidden last seen. */
        private org.telegram.ui.Components.AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable emojiStatusDrawable;
        private long emojiStatusDocId;
        private final RectF whenChipRect = new RectF();
        private boolean whenChipVisible;
        private boolean tapCandidateOnWhen;
        private final RectF ratingBadgeRect = new RectF();
        private final Path ratingShieldPath = new Path();
        private boolean ratingBadgeVisible;
        private boolean tapCandidateOnRating;
        private boolean capturingGlass;
        private boolean fullPhotoAnimStarted;
        private boolean expandDragActive;
        private float expandDragStart;
        private float expandDragDyDp;
        private boolean draggingAvatarPager;
        private float avatarSlideOffsetPx;
        private int avatarSlideDir;
        private boolean touchDown;
        private float pendingExpandTarget = Float.NaN;
        private final Paint avatarPlaceholderPaint = new Paint();
        private int lastHeaderBlurH = -1;
        private float lastMediaTopForBlur = Float.NaN;
        private final Paint photoBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF photoBarRect = new RectF();
        private int lastPinnedBarBase;
        private int lastPinnedBarAlpha;
        private float lastPinnedBarBottom;
        private final android.graphics.PorterDuffXfermode avatarAuraXfermode =
                new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.ADD);
        private final android.graphics.Matrix avatarAuraMatrix = new android.graphics.Matrix();
        private final android.graphics.RadialGradient avatarAuraUnitGradient =
                new android.graphics.RadialGradient(0.0f, 0.0f, 1.0f,
                        new int[]{0xFFFFFFFF, 0x6BFFFFFF, 0x00FFFFFF},
                        new float[]{0.34f, 0.70f, 1.0f},
                        Shader.TileMode.CLAMP);
        private int lastAvatarAuraColor;
        private android.graphics.PorterDuffColorFilter avatarAuraFilter;
        private final Paint whenChipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean initialGlassInvalidated;

        void resetExpandedPhotoAnim() {
            fullPhotoAnimStarted = false;
        }

        void startAvatarSlide(int dir, boolean fromDrag) {
            final float w = Math.max(1.0f, getWidth());
            avatarSlideDir = dir;
            if (fromDrag) {
                final float shifted = avatarSlideOffsetPx + dir * w;
                avatarSlideOffsetPx = dir > 0
                        ? Math.max(0.0f, Math.min(w, shifted))
                        : Math.min(0.0f, Math.max(-w, shifted));
            } else {
                avatarSlideOffsetPx = dir * w * 0.90f;
            }
            postInvalidateOnAnimation();
        }

        void settleExpandAndStretchIfIdle(boolean clearDrags) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (clearDrags) {
                expandDragActive = false;
                draggingScroll = false;
                draggingAvatarPager = false;
                expandDragDyDp = 0.0f;
                photoPull = null;
                pullTranslationDp = 0.0;
                touchDown = false;
            }
            if (draggingScroll || expandDragActive || draggingAvatarPager) {
                return;
            }
            if (a.expandProgress > 0.001f && a.expandProgress < 0.999f) {
                if (!expandSpring.running) {
                    final float target;
                    if (!hasPhoto()) {
                        target = 0.0f;
                    } else if (!Float.isNaN(pendingExpandTarget)) {
                        target = pendingExpandTarget >= 0.5f ? 1.0f : 0.0f;
                    } else {
                        target = a.expandProgress >= 0.5f ? 1.0f : 0.0f;
                    }
                    pendingExpandTarget = Float.NaN;
                    a.animateExpandTo(target);
                }
            } else {
                pendingExpandTarget = Float.NaN;
                if (a.expandProgress <= 0.001f && a.expandProgress != 0.0f && !expandSpring.running) {
                    a.expandProgress = 0.0f;
                } else if (a.expandProgress >= 0.999f && a.expandProgress != 1.0f && !expandSpring.running) {
                    a.expandProgress = 1.0f;
                }
            }
            if (a.scrollOffsetY < -0.5f && !stretchSpring.running) {
                stretchSpring.set(a.scrollOffsetY / AndroidUtilities.density);
                stretchSpring.animateTo(0.0);
                postInvalidateOnAnimation();
            }
        }

        void triggerAvatarEdgeBounce(int dir) {
            avatarSlideDir = 0;
            avatarSlideOffsetPx = dir * AndroidUtilities.dpf2(22.0f);
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            postInvalidateOnAnimation();
        }

        private void layoutChildAtOriginIfNeeded(View child, int w, int h, boolean force) {
            if (child == null) return;
            final int cw = Math.max(0, w);
            final int ch = Math.max(0, h);
            if (force || child.isLayoutRequested()
                    || child.getLeft() != 0 || child.getTop() != 0
                    || child.getWidth() != cw || child.getHeight() != ch) {
                child.layout(0, 0, cw, ch);
            }
        }

        private final RectF captureBoundsScratch = new RectF();
        private final RectF captureChildScratch = new RectF();
        private boolean glassScrollDirty;

        void drawGlassBackdrop(Canvas canvas, RectF bounds) {
            if (capturingGlass || !isAttachedToWindow()) return;
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (a.isFinishing() || a.fragmentView == null || a.backdropView == null) return;
            final int width = getWidth();
            final int height = getHeight();
            if (width <= 0 || height <= 0) return;
            capturingGlass = true;
            try {
                final boolean dark = Theme.isCurrentThemeDark();
                canvas.drawColor(dark ? 0xFF000000 : 0xFFF2F2F7);
                a.backdropView.draw(canvas);
                final RectF clip = bounds;
                if (a.cardsStack != null && a.cardsStack.getVisibility() == VISIBLE && a.cardsStack.getAlpha() > 0.01f) {
                    final float cx = a.cardsStack.getX();
                    final float cy = a.cardsStack.getY();
                    captureChildScratch.set(cx, cy, cx + a.cardsStack.getWidth(), cy + a.cardsStack.getHeight());
                    if (clip == null || RectF.intersects(clip, captureChildScratch)) {
                        int sc = canvas.save();
                        canvas.translate(cx, cy);
                        a.cardsStack.draw(canvas);
                        canvas.restoreToCount(sc);
                    }
                }
                if (a.sharedMediaLayout != null && a.sharedMediaLayout.getVisibility() == VISIBLE) {
                    // Phase 33: NEVER call sharedMediaLayout.draw(canvas) inside a GlassEngine capture callback —
                    // its glass tab strip samples the same RenderNode and causes HWUI RenderNode recursion / SIGSEGV.
                    // Match ProfileActivity by using capturePages(canvas, bounds, root).
                    try {
                        final RectF pageBounds = clip != null ? clip : captureBoundsScratch;
                        if (clip == null) {
                            pageBounds.set(0.0f, 0.0f, width, height);
                        }
                        a.sharedMediaLayout.capturePages(canvas, pageBounds, this);
                    } catch (Throwable ignore) {
                    }
                }
                if (headerModel != null && collapseModel != null && photoModel != null) {
                    drawAvatarAndPhoto(canvas, width, dark, false);
                }
            } finally {
                capturingGlass = false;
            }
        }

        // iOS 13.3 model state (all in dp; converted to px only for Android views/canvas).
        private IosgramProfileV2Model.HeaderLayout headerModel;
        private IosgramProfileV2Model.Collapse collapseModel;
        private IosgramProfileV2Model.PhotoPose photoModel;
        private final RectF modelIslandPx = new RectF();
        private final IosgramProfileV2Model.Spring expandSpring = new IosgramProfileV2Model.Spring(0.42, 0.0);
        private final IosgramProfileV2Model.Spring stretchSpring = new IosgramProfileV2Model.Spring(0.42, 0.0);
        private boolean expandSpringSync = true;
        private long lastFrameMs;
        private double frameDt = 1.0 / 60.0;
        private double titleRoomWidthDp = 180.0;
        private final IosgramProfileV2OrbitController.Environment orbitEnv = new IosgramProfileV2OrbitController.Environment();
        private final IosgramProfileV2Orbit.Pulse orbitPulse = new IosgramProfileV2Orbit.Pulse();

        // Photo pull (ProfilePull.swift).
        private IosgramProfileV2Model.Pull photoPull;
        private double pullTranslationDp;
        private MotionEvent downEvent;

        private final RectF avatarDrawRect = new RectF();
        private float downTouchX, downTouchY;
        private boolean draggingScroll;
        private boolean flinging;
        private int lastScrollerY;
        private float lastTouchX, lastTouchY;
        private final int maxFlingVel;
        private float maxHeaderCardsScroll;
        private final int minFlingVel;
        private final TextPaint namePaint;
        private final NestedScrollingParentHelper nestedHelper;
        private final Paint photoScrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint topScrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float lastScrimBottom = Float.NaN;
        private int lastScrimAlpha = -1;
        private float lastRingCx = Float.NaN, lastRingCy = Float.NaN, lastRingR = Float.NaN;
        private final int[] storyRingColors = new int[]{-13318311, -16726082, -16745729};
        private final Paint pinnedBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float pinnedHeaderBottomY;
        private final Paint pinnedLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float rowCenterY;
        private final OverScroller scroller;
        private final TextPaint statusPaint;
        private final Paint storyRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint suctionBlackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path suctionPath = new Path();
        private final Path photoClipPath = new Path();
        private final float[] photoClipRadii = new float[8];
        private boolean tapCandidateOnAvatar;
        private final int touchSlop;
        private VelocityTracker velocityTracker;
        private final int[] photoRadii = new int[4];
        private final Paint readStoryRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private double musicLevel;
        private long musicLevelMs;
        private long musicHoldUntilMs;
        private boolean musicClubPlaying;
        private StaticLayout cachedNameLayout;
        private CharSequence cachedNameSource;
        private int cachedNameWidth = -1;
        private int cachedNameColor = 0;
        private android.graphics.drawable.Drawable verifiedBadgeDrawable;
        private android.graphics.drawable.Drawable premiumBadgeDrawable;
        private int lastBadgeTint;
        private android.graphics.PorterDuffColorFilter badgeTintFilter;

        ProfileV2RootView(Context context) {
            super(context);
            nestedHelper = new NestedScrollingParentHelper(this);
            namePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            statusPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            IosFonts.onNewPaint(namePaint);
            IosFonts.onNewPaint(statusPaint);
            IosFonts.onNewPaint(pinnedBarPaint);
            IosFonts.onNewPaint(pinnedLinePaint);
            IosFonts.onNewPaint(suctionBlackPaint);
            IosFonts.onNewPaint(storyRingPaint);
            IosFonts.onNewPaint(photoScrimPaint);
            IosFonts.paintSetTypeface(namePaint, IosFonts.semibold());
            IosFonts.paintSetTypeface(statusPaint, IosFonts.regular());
            storyRingPaint.setStyle(Paint.Style.STROKE);
            readStoryRingPaint.setStyle(Paint.Style.STROKE);
            pinnedLinePaint.setStrokeWidth(Math.max(1.0f, AndroidUtilities.dpf2(0.55f)));
            setWillNotDraw(false);
            setClipChildren(false);
            scroller = new OverScroller(context);
            ViewConfiguration configuration = ViewConfiguration.get(context);
            touchSlop = configuration.getScaledTouchSlop();
            minFlingVel = configuration.getScaledMinimumFlingVelocity();
            maxFlingVel = configuration.getScaledMaximumFlingVelocity();
        }

        @Override
        protected boolean verifyDrawable(@androidx.annotation.NonNull Drawable who) {
            return who == emojiStatusDrawable || super.verifyDrawable(who);
        }

        private org.telegram.ui.Components.AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable emojiStatus() {
            if (emojiStatusDrawable == null) {
                emojiStatusDrawable = new org.telegram.ui.Components.AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(this, AndroidUtilities.dp(24.0f));
                emojiStatusDrawable.center = true;
                if (isAttachedToWindow()) emojiStatusDrawable.attach();
            }
            return emojiStatusDrawable;
        }

        private long resolveEmojiStatusId() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (a.currentUser != null) {
                if (a.getMessagesController().isSuspiciousPeer(a.currentUser.id)) return 0;
                final Long id = UserObject.getEmojiStatusDocumentId(a.currentUser);
                return id != null ? id : 0;
            }
            if (a.currentChat != null) {
                return org.telegram.messenger.DialogObject.getEmojiStatusDocumentId(a.currentChat.emoji_status);
            }
            return 0;
        }

        private boolean isLastSeenHidden() {
            final TLGen_User u = IosgramProfileV2Activity.this.currentUser;
            if (u == null || u.bot || IosgramProfileV2Activity.this.myProfile || u.status == null) return false;
            return u.status instanceof TLGen_UserStatus_userStatusRecently || u.status instanceof TLGen_UserStatus_userStatusLastWeek
                    || u.status instanceof TLGen_UserStatus_userStatusLastMonth;
        }

        private void onWhenChipTapped() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (a.getParentActivity() == null || a.currentUser == null) return;
            try {
                performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            } catch (Throwable ignore) {
            }
            if (a.currentUser.status != null && a.currentUser.status.by_me || !a.getUserConfig().isPremium()) {
                org.telegram.ui.Components.MessagePrivateSeenView.showSheet(a.getParentActivity(), a.currentAccount,
                        a.currentUser.id, true, null, () -> a.getMessagesController().reloadUser(a.currentUser.id), a.resourceProvider);
            } else {
                a.presentFragment(new org.telegram.ui.PrivacyControlActivity(org.telegram.messenger.ContactsController.PRIVACY_RULES_TYPE_LASTSEEN));
            }
        }

        @Override
        public boolean onStartNestedScroll(View view, View view2, int axes, int type) {
            return (axes & 2) != 0;
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (a.avatarReceiver != null) a.avatarReceiver.onAttachedToWindow();
            if (a.fullPhotoReceiver != null) a.fullPhotoReceiver.onAttachedToWindow();
            if (a.prevPhotoReceiver != null) a.prevPhotoReceiver.onAttachedToWindow();
            if (a.nextPhotoReceiver != null) a.nextPhotoReceiver.onAttachedToWindow();
            if (a.giftOrbits != null) a.giftOrbits.onAttached();
            if (emojiStatusDrawable != null) emojiStatusDrawable.attach();
            lastFrameMs = 0L;
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (a.avatarReceiver != null) a.avatarReceiver.onDetachedFromWindow();
            if (a.fullPhotoReceiver != null) a.fullPhotoReceiver.onDetachedFromWindow();
            if (a.prevPhotoReceiver != null) a.prevPhotoReceiver.onDetachedFromWindow();
            if (a.nextPhotoReceiver != null) a.nextPhotoReceiver.onDetachedFromWindow();
            if (a.giftOrbits != null) a.giftOrbits.onDetached();
            if (emojiStatusDrawable != null) emojiStatusDrawable.detach();
        }

        @Override
        public void onWindowFocusChanged(boolean hasWindowFocus) {
            super.onWindowFocusChanged(hasWindowFocus);
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (!hasWindowFocus) {
                settleExpandAndStretchIfIdle(true);
            } else {
                settleExpandAndStretchIfIdle(false);
                if (!PhotoViewer.getInstance().isVisible()) {
                    a.restoreAvatarReceiversVisible(null);
                }
            }
        }

        private boolean reduceMotion() {
            return !LiteMode.isEnabled(LiteMode.FLAG_ANIMATED_EMOJI_CHAT);
        }

        private boolean hasPhoto() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            return a.hasValidUserPhoto() || a.hasValidChatPhoto() || a.pickProfileFullPhoto() != null;
        }

        private float cornerFraction() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            return a.currentChat != null && ChatObject.isForum(a.currentChat) ? 0.25f : 0.5f;
        }

        /** ProfileHeaderLayout + ProfileCollapse + ProfilePhoto, evaluated in dp from the current scroll/expand. */
        private void updateModels(int widthPx) {
            if (widthPx <= 0) return;
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final float density = AndroidUtilities.density;
            final double widthDp = widthPx / density;

            IosgramProfileV2Model.HeaderInput input = new IosgramProfileV2Model.HeaderInput();
            input.width = widthDp;
            input.rowCenterY = rowCenterY / density;
            double inset = IosgramProfileV2Model.contentBandInset(widthDp, 0.0);
            input.sideInsetLeft = inset;
            input.sideInsetRight = inset;

            // Name lines at the iOS rest size (28 pt semibold, band - 48 pt).
            IosFonts.paintSetTextSize(namePaint, AndroidUtilities.dpf2(28.0f));
            final String title = a.resolvePeerTitle();
            final double nameMaxDp = Math.max(0.0, widthDp - 2.0 * inset - IosgramProfileV2Model.NAME_HORIZONTAL_INSET);
            double nameWidthDp = namePaint.measureText(title) / density;
            input.nameLineCount = nameWidthDp > nameMaxDp ? 2 : 1;

            IosFonts.paintSetTextSize(statusPaint, AndroidUtilities.dpf2(17.0f));
            final String status = a.resolvePeerStatus(new boolean[1]);
            input.statusWidth = TextUtils.isEmpty(status) ? 0.0 : statusPaint.measureText(status) / density;
            input.hasLevel = false;
            if (isLastSeenHidden()) {
                final String when = IosgramConfig.t("когда?", "when?");
                input.statusBadgeSize = new IosgramProfileV2Model.Size(
                        statusPaint.measureText(when) / density + 16.0, 24.0);
            }

            final boolean showMusic = a.musicIslandView != null && a.musicIslandView.getVisibility() == VISIBLE;
            final boolean showBalance = a.balanceCapsuleView != null && a.balanceCapsuleView.getVisibility() == VISIBLE;
            if (showMusic) input.musicIslandWidth = a.musicIslandView.getMeasuredWidth() / density;
            if (showBalance) {
                input.balancePillSize = new IosgramProfileV2Model.Size(a.balanceCapsuleView.getMeasuredWidth() / density, 24.0);
            }
            final int buttons = a.actionButtonsRow != null && a.actionButtonsRow.getVisibility() == VISIBLE
                    ? a.actionButtonsRow.getChildCount() : 0;
            input.buttonCount = buttons;
            input.reservesButtonsBand = buttons > 0;
            final int cardsHeight = (a.cardsStack != null && a.cardsStack.getVisibility() == VISIBLE
                    && a.cardsStack.getChildCount() > 0)
                    ? a.cardsStack.getMeasuredHeight() : 0;
            if (cardsHeight > 0) input.cardRowHeights = new double[]{cardsHeight / density};

            headerModel = IosgramProfileV2Model.headerLayout(input);

            IosgramProfileV2Effects.resolveIslandRect(this, widthPx, modelIslandPx);
            final double rawScrollDp = IosgramProfileV2Activity.this.scrollOffsetY / density;

            // Compute exact left/right bar insets inside the content band so titleShift centres between asymmetric keys.
            double leftInsetDp = 0.0;
            if (a.backNavBtn != null && a.backNavBtn.getVisibility() == VISIBLE) {
                leftInsetDp = Math.max(0.0, 16.0 + a.backNavBtn.getMeasuredWidth() / density + 8.0 - headerModel.bandMinX);
            }
            double rightUsedDp = 16.0;
            if (a.moreNavBtn != null && a.moreNavBtn.getVisibility() == VISIBLE) {
                rightUsedDp += a.moreNavBtn.getMeasuredWidth() / density + 8.0;
            }
            if (a.editNavBtn != null && a.editNavBtn.getVisibility() == VISIBLE) {
                rightUsedDp += a.editNavBtn.getMeasuredWidth() / density + 8.0;
            }
            if (a.storyNavBtn != null && a.storyNavBtn.getVisibility() == VISIBLE) {
                rightUsedDp += a.storyNavBtn.getMeasuredWidth() / density + 8.0;
            }
            if (a.searchNavBtn != null && a.searchNavBtn.getVisibility() == VISIBLE) {
                rightUsedDp += a.searchNavBtn.getMeasuredWidth() / density + 8.0;
            }
            double rightInsetDp = Math.max(0.0, rightUsedDp - headerModel.bandMinX);

            IosgramProfileV2Model.CollapseInput ci = new IosgramProfileV2Model.CollapseInput();
            ci.scroll = rawScrollDp;
            ci.rowCenterY = input.rowCenterY;
            ci.header = headerModel;
            ci.nameLineCount = input.nameLineCount;
            double bandMid = headerModel.bandMinX + headerModel.bandWidth * 0.5;
            ci.nameRestCenter = new IosgramProfileV2Model.Point(bandMid, headerModel.nameCenterY);
            ci.island = new IosgramProfileV2Model.Frame(modelIslandPx.left / density, modelIslandPx.top / density,
                    modelIslandPx.width() / density, modelIslandPx.height() / density);
            ci.nameWidth = nameWidthDp;
            IosFonts.paintSetTextSize(namePaint, AndroidUtilities.dpf2(17.0f));
            ci.titleNameWidth = namePaint.measureText(title) / density;
            ci.statusWidth = input.statusWidth;
            IosFonts.paintSetTextSize(statusPaint, AndroidUtilities.dpf2(11.0f));
            ci.titleStatusWidth = TextUtils.isEmpty(status) ? 0.0 : statusPaint.measureText(status) / density;
            ci.titleMaxWidth = IosgramProfileV2Model.TITLE_MAX_WIDTH_LIMIT;
            ci.titleRoomInsetLeft = leftInsetDp;
            ci.titleRoomInsetRight = rightInsetDp;
            ci.titleRoomWidth = Math.max(80.0, headerModel.bandWidth - leftInsetDp - rightInsetDp);
            titleRoomWidthDp = ci.titleRoomWidth;
            collapseModel = IosgramProfileV2Model.collapse(ci);

            IosgramProfileV2Model.PhotoInput pi = new IosgramProfileV2Model.PhotoInput();
            pi.expand = IosgramProfileV2Activity.this.expandProgress;
            pi.scroll = rawScrollDp;
            pi.restAvatarFrame = headerModel.avatarFrame;
            pi.scrolledAvatarFrame = collapseModel.avatarFrame;
            pi.bandMinX = headerModel.bandMinX;
            pi.bandWidth = headerModel.bandWidth;
            pi.screenCornerRadius = 0.0;
            pi.restStatusCenterY = headerModel.statusCenterY;
            pi.cornerFraction = cornerFraction();
            photoModel = IosgramProfileV2Model.photo(pi);

            // Re-evaluate title scroll when photo expansion shifts the rest header (ProfileCollapse.profileTitleScroll).
            if (Math.abs(photoModel.contentShift) > 0.01) {
                ci.scroll = IosgramProfileV2Model.titleScroll(rawScrollDp, photoModel.contentShift);
                collapseModel = IosgramProfileV2Model.collapse(ci);
            }
        }

        private float lastExpandForOrbit;

        private IosgramProfileV2OrbitController.Environment fillOrbitEnvironment(double dt) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final float density = AndroidUtilities.density;
            orbitEnv.dt = dt;
            // Anchor orbits to the live collapsing/stretching avatar center (same coordinates as drawAvatarAndPhoto / drawAvatarLight).
            if (collapseModel != null && collapseModel.avatarCenter != null) {
                orbitEnv.centerX = collapseModel.avatarCenter.x;
                orbitEnv.centerY = collapseModel.avatarCenter.y;
            } else {
                orbitEnv.centerX = headerModel.avatarFrame.midX();
                orbitEnv.centerY = headerModel.avatarFrame.midY();
            }
            orbitEnv.suckCenterX = modelIslandPx.centerX() / density;
            orbitEnv.suckCenterY = modelIslandPx.centerY() / density;
            orbitEnv.restAvatarRadius = IosgramProfileV2Model.AVATAR_SIZE * 0.5;
            orbitEnv.stretch = Math.max(0.0, -a.scrollOffsetY / density);
            orbitEnv.expand = a.expandProgress;
            orbitEnv.expandIsRising = a.expandProgress >= lastExpandForOrbit - 0.0005f;
            lastExpandForOrbit = a.expandProgress;
            orbitEnv.suction = collapseModel != null ? collapseModel.suction : 0.0;
            orbitEnv.scroll = a.scrollOffsetY / density;
            orbitEnv.reduceMotion = reduceMotion();
            orbitEnv.minX = 0.0;
            orbitEnv.minY = 0.0;
            orbitEnv.maxX = getWidth() / density;
            orbitEnv.maxY = getHeight() / density;
            orbitEnv.clockRunning = isAttachedToWindow() && getWindowVisibility() == VISIBLE
                    && org.telegram.messenger.ApplicationLoader.isScreenOn
                    && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused;
            return orbitEnv;
        }

        void onMusicResume() {
            if (musicLevel > 0.5) {
                musicHoldUntilMs = android.os.SystemClock.uptimeMillis() + 1000L;
            }
            musicLevelMs = android.os.SystemClock.uptimeMillis();
            if (IosgramProfileV2Activity.this.isPlayingThisPeerMusic()) {
                postInvalidateOnAnimation();
            }
        }

        /** Feeds the club, the island's bars and the gifts from the player's decoded PCM (never a wall-clock synth). */
        private void pumpMusic() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (a.backdropView == null) return;
            final long nowMs = android.os.SystemClock.uptimeMillis();
            final double dt = musicLevelMs == 0L ? 0.0 : Math.min(Math.max((nowMs - musicLevelMs) / 1000.0, 0.0), 0.1);
            musicLevelMs = nowMs;

            final boolean playing = a.isPlayingThisPeerMusic() && isAttachedToWindow() && a.profileResumed;
            musicClubPlaying = playing;
            IosgramProfileV2MusicAnalysis.MusicPulse pulse = null;
            if (playing) {
                final long positionMs = MediaController.getInstance().getCurrentPosition();
                if (positionMs >= 0L) {
                    pulse = IosgramProfileMusicEngine.getInstance().sampleAt(positionMs / 1000.0);
                }
            }
            if (a.musicIslandView != null) a.musicIslandView.setLivePulse(pulse);
            final boolean analysed = playing && (pulse != null || nowMs < musicHoldUntilMs);
            final double targetLevel = playing ? 1.0 : 0.0;
            if (dt > 0.0) {
                musicLevel += (targetLevel - musicLevel) * (1.0 - Math.exp(-dt / 0.35));
            }
            if (musicLevel < 0.0005) musicLevel = 0.0;
            else if (musicLevel > 0.9995) musicLevel = 1.0;

            a.backdropView.setMusicClubActive(playing);
            a.backdropView.stepClubClock();
            orbitPulse.recent.clear();
            if (pulse != null) {
                a.backdropView.setMusicPulse((float) pulse.bass, (float) pulse.beat, (float) pulse.energy, (float) pulse.step);
                orbitPulse.on = musicLevel;
                orbitPulse.beat = pulse.beat;
                orbitPulse.bass = pulse.bass;
                orbitPulse.energy = pulse.energy;
                for (int i = 0; i < pulse.recent.size(); i++) {
                    IosgramProfileV2MusicAnalysis.Hit hit = pulse.recent.get(i);
                    orbitPulse.recent.add(new IosgramProfileV2Orbit.Hit(hit.since, hit.accent));
                }
                a.backdropView.setMusicCenterRipple((float) orbitPulse.ripple(0.0));
            } else if (playing && musicLevel > 0.01) {
                // Phase 31: smooth breathing glow while waiting for initial PCM analysis (or remote stream).
                final double t = nowMs / 1000.0;
                final double softBass = 0.28 + 0.24 * Math.max(0.0, Math.sin(t * 2.1 * Math.PI * 0.5));
                final double softBeat = Math.pow(Math.max(0.0, Math.sin(t * 2.1 * Math.PI * 0.5)), 4.0) * 0.52;
                final double softEnergy = 0.36 + 0.16 * Math.sin(t * 1.15);
                a.backdropView.setMusicPulse((float) softBass, (float) softBeat, (float) softEnergy, (float) (t % 1.0));
                orbitPulse.on = musicLevel * 0.85;
                orbitPulse.beat = softBeat;
                orbitPulse.bass = softBass;
                orbitPulse.energy = softEnergy;
                a.backdropView.setMusicCenterRipple((float) (softBeat * 0.65));
            } else {
                orbitPulse.on = 0.0;
                orbitPulse.beat = orbitPulse.bass = orbitPulse.energy = 0.0;
                a.backdropView.setMusicPulse(0.0f, 0.0f, 0.0f, 0.0f);
                a.backdropView.setMusicCenterRipple(0.0f);
            }
            if (a.giftOrbits != null) {
                a.giftOrbits.setPulse(orbitPulse);
                a.giftOrbits.setNight(a.backdropView.getNightFactor());
            }
        }

        private boolean stepFrameClock() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final long now = android.os.SystemClock.uptimeMillis();
            final double dt = lastFrameMs == 0L ? 1.0 / 60.0 : Math.min((now - lastFrameMs) / 1000.0, 1.0 / 30.0);
            frameDt = dt;
            lastFrameMs = now;
            boolean moving = false;
            if (expandDragActive) {
                expandSpring.set(a.expandProgress);
                expandSpringSync = true;
            } else {
                if (!expandSpringSync) {
                    expandSpring.set(a.expandProgress);
                    expandSpringSync = true;
                }
                if (expandSpring.running) {
                    expandSpring.step(dt, 0.0005, reduceMotion());
                    a.expandProgress = (float) expandSpring.value;
                    moving = true;
                }
            }
            if (!draggingAvatarPager && Math.abs(avatarSlideOffsetPx) > 0.5f) {
                final float decay = (float) Math.exp(-dt * 18.0);
                avatarSlideOffsetPx *= decay;
                if (Math.abs(avatarSlideOffsetPx) <= 0.5f) {
                    avatarSlideOffsetPx = 0.0f;
                    avatarSlideDir = 0;
                }
                moving = true;
            }
            if (stretchSpring.running && !draggingScroll) {
                stretchSpring.step(dt, 0.0005, reduceMotion());
                a.scrollOffsetY = (float) (stretchSpring.value * AndroidUtilities.density);
                if (Math.abs(a.scrollOffsetY) < 0.5f) a.scrollOffsetY = 0.0f;
                moving = true;
            }
            if (!touchDown && nestedHelper.getNestedScrollAxes() == 0
                    && !draggingScroll && !expandDragActive && !draggingAvatarPager) {
                if (a.expandProgress > 0.001f && a.expandProgress < 0.999f && !expandSpring.running) {
                    final float target = !hasPhoto() ? 0.0f
                            : (!Float.isNaN(pendingExpandTarget) ? (pendingExpandTarget >= 0.5f ? 1.0f : 0.0f)
                            : (a.expandProgress >= 0.5f ? 1.0f : 0.0f));
                    pendingExpandTarget = Float.NaN;
                    expandSpring.set(a.expandProgress);
                    expandSpring.animateTo(target);
                    expandSpringSync = true;
                    moving = true;
                }
                if (a.scrollOffsetY < -0.5f && !stretchSpring.running) {
                    stretchSpring.set(a.scrollOffsetY / AndroidUtilities.density);
                    stretchSpring.animateTo(0.0);
                    moving = true;
                }
            }
            if (moving && getWidth() > 0 && getHeight() > 0) {
                applyScrollLayout(getWidth(), getHeight());
            }
            return moving;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final int width = MeasureSpec.getSize(widthMeasureSpec);
            final int height = MeasureSpec.getSize(heightMeasureSpec);
            setMeasuredDimension(width, height);
            rowCenterY = AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(28.0f);
            pinnedHeaderBottomY = rowCenterY + AndroidUtilities.dpf2((float) IosgramProfileV2Model.HEADER_BOTTOM_OFFSET);

            a.backdropView.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
            if (a.backNavBtn.getVisibility() != GONE) {
                a.backNavBtn.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(44.0f), MeasureSpec.EXACTLY));
            }
            if (a.editNavBtn.getVisibility() != GONE) {
                a.editNavBtn.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(44.0f), MeasureSpec.EXACTLY));
            }
            if (a.moreNavBtn.getVisibility() != GONE) {
                a.moreNavBtn.measure(MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(44.0f), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(44.0f), MeasureSpec.EXACTLY));
            }
            if (a.capsulesRow.getVisibility() != GONE) {
                a.capsulesRow.measure(MeasureSpec.makeMeasureSpec(width - AndroidUtilities.dp(32.0f), MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(24.0f), MeasureSpec.EXACTLY));
            }
            final int navSpec = MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(44.0f), MeasureSpec.EXACTLY);
            if (a.storyNavBtn != null && a.storyNavBtn.getVisibility() != GONE) a.storyNavBtn.measure(navSpec, navSpec);
            if (a.searchNavBtn != null && a.searchNavBtn.getVisibility() != GONE) a.searchNavBtn.measure(navSpec, navSpec);
            a.actionButtonsRow.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(79.0f), MeasureSpec.EXACTLY));
            a.cardsStack.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            if (a.undoView != null) {
                a.undoView.measure(MeasureSpec.makeMeasureSpec(Math.max(0, width - AndroidUtilities.dp(16.0f)), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            }

            updateModels(width);
            if (headerModel != null) {
                final int bandW = Math.max(0, Math.round((float) (headerModel.bandWidth * AndroidUtilities.density)));
                if (bandW > 0 && bandW != width) {
                    a.actionButtonsRow.measure(MeasureSpec.makeMeasureSpec(bandW, MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(79.0f), MeasureSpec.EXACTLY));
                    a.cardsStack.measure(MeasureSpec.makeMeasureSpec(bandW, MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                }
            }

            final int bottomInset = a.hasMainTabs
                    ? IosTabBarMetrics.barTopFromBottomPx(AndroidUtilities.navigationBarHeight)
                    : AndroidUtilities.navigationBarHeight;
            a.sharedMediaLayout.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.max(AndroidUtilities.dp(240.0f),
                            (int) (height - pinnedHeaderBottomY)), MeasureSpec.EXACTLY));
            RecyclerListView inner = a.getCurrentInnerMediaListView();
            if (inner != null && inner.getPaddingBottom() < AndroidUtilities.dp(12.0f) + bottomInset) {
                inner.setClipToPadding(false);
                inner.setPadding(inner.getPaddingLeft(), inner.getPaddingTop(), inner.getPaddingRight(),
                        bottomInset + AndroidUtilities.dp(12.0f));
            }
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            final int width = right - left;
            final int height = bottom - top;
            IosgramProfileV2Activity.this.backdropView.layout(0, 0, width, height);
            applyScrollLayout(width, height, true);
            if ((changed || !initialGlassInvalidated) && width > 0 && height > 0) {
                initialGlassInvalidated = true;
                final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
                if (a.glassEngine != null && isAttachedToWindow()) {
                    a.glassEngine.invalidate();
                } else {
                    post(() -> {
                        if (a.glassEngine != null && isAttachedToWindow()) {
                            a.glassEngine.invalidate();
                        }
                    });
                }
            }
        }

        /** Phase 31: repositions children during interactive scroll/spring without triggering full tree re-measure. */
        private void applyScrollLayout(int width, int height) {
            applyScrollLayout(width, height, false);
        }

        private void applyScrollLayout(int width, int height, boolean force) {
            if (width <= 0 || height <= 0) return;
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final float density = AndroidUtilities.density;
            updateModels(width);

            final float scrollPx = a.scrollOffsetY;
            final float shiftPx = (float) (photoModel.contentShift * density);
            final float bandLeft = (float) (headerModel.bandMinX * density);
            final float bandWidthPx = (float) (headerModel.bandWidth * density);

            final boolean peerHasPhoto = hasPhoto();
            if (!peerHasPhoto && a.expandProgress > 0.002f) {
                a.expandProgress = 0.0f;
                expandSpring.set(0.0);
                expandSpringSync = true;
                updateModels(width);
            }
            final double restCardTopDp = headerModel.cardFrame != null ? headerModel.cardFrame.y : headerModel.contentBottom;
            restFirstCardTopY = (float) (restCardTopDp * density);
            final float expandT = (float) IosgramProfileV2Model.clamp01(a.expandProgress);
            final float layoutShiftPx;
            if (photoModel.isShown && Math.abs(a.expandProgress) > 0.002f && peerHasPhoto) {
                final float photoBottomPx = (float) ((photoModel.photoRect.y + photoModel.photoRect.height) * density);
                final float targetCardsTopPx = photoBottomPx + AndroidUtilities.dpf2(14.0f);
                layoutShiftPx = (targetCardsTopPx + scrollPx - restFirstCardTopY) * expandT;
            } else {
                layoutShiftPx = peerHasPhoto ? shiftPx : 0.0f;
            }
            final int cardsHeight = (a.cardsStack.getVisibility() == VISIBLE && a.cardsStack.getChildCount() > 0)
                    ? a.cardsStack.getMeasuredHeight() : 0;
            maxHeaderCardsScroll = Math.max(0.0f, restFirstCardTopY + cardsHeight - pinnedHeaderBottomY);
            if (a.scrollOffsetY > maxHeaderCardsScroll) a.scrollOffsetY = maxHeaderCardsScroll;

            // Phase 32 #3a: keep scrolling views laid out at (0,0) and move with GPU sub-pixel translationX/Y
            // to eliminate scroll jitter caused by per-frame View.layout() invalidations.
            if (a.capsulesRow.getVisibility() == VISIBLE) {
                final IosgramProfileV2Model.Frame pill = headerModel.musicIslandFrame != null
                        ? headerModel.musicIslandFrame : headerModel.balancePillFrame;
                if (pill != null) {
                    final int w = a.capsulesRow.getMeasuredWidth();
                    final float x = bandLeft + (bandWidthPx - w) * 0.5f;
                    final float y = (float) (pill.y * density) + shiftPx - scrollPx;
                    layoutChildAtOriginIfNeeded(a.capsulesRow, w, a.capsulesRow.getMeasuredHeight(), force);
                    a.capsulesRow.setTranslationX(x);
                    a.capsulesRow.setTranslationY(y);
                    a.capsulesRow.setAlpha((float) (collapseModel.pillsAlpha
                            * (1.0 - IosgramProfileV2Model.smooth(IosgramProfileV2Model.ramp(a.expandProgress, 0.0, 0.3)))));
                }
            }

            final int bandWidthInt = Math.max(0, Math.round(bandWidthPx));
            final float buttonsYf = (float) (headerModel.buttonsTop * density) + layoutShiftPx - scrollPx;
            final int buttonsY = Math.round(buttonsYf);
            layoutChildAtOriginIfNeeded(a.actionButtonsRow, bandWidthInt, a.actionButtonsRow.getMeasuredHeight(), force);
            a.actionButtonsRow.setTranslationX(bandLeft);
            a.actionButtonsRow.setTranslationY(buttonsYf);
            a.actionButtonsRow.applyHeaderLayout(headerModel, density);
            final double expandBtnAlpha = 1.0 - IosgramProfileV2Model.smooth(
                    IosgramProfileV2Model.ramp(a.expandProgress, 0.72, 0.98));
            final float btnBottom = buttonsYf + a.actionButtonsRow.getMeasuredHeight();
            final double scrollBtnAlpha = IosgramProfileV2Model.smooth(
                    IosgramProfileV2Model.ramp(btnBottom - pinnedHeaderBottomY, AndroidUtilities.dpf2(4f), AndroidUtilities.dpf2(40f)));
            a.actionButtonsRow.setAlpha((float) (expandBtnAlpha * scrollBtnAlpha));

            final float cardsYf = restFirstCardTopY + layoutShiftPx - scrollPx;
            final int cardsY = Math.round(cardsYf);
            layoutChildAtOriginIfNeeded(a.cardsStack, bandWidthInt, cardsHeight, force);
            a.cardsStack.setTranslationX(bandLeft);
            a.cardsStack.setTranslationY(cardsYf);
            final float mediaTopF = Math.max(pinnedHeaderBottomY, cardsYf + cardsHeight);
            final int mediaTop = Math.round(mediaTopF);
            layoutChildAtOriginIfNeeded(a.sharedMediaLayout, width, a.sharedMediaLayout.getMeasuredHeight(), force);
            a.sharedMediaLayout.setTranslationX(0.0f);
            a.sharedMediaLayout.setTranslationY(mediaTopF);
            final boolean hasMediaTabs = a.sharedMediaLayout != null
                    && a.sharedMediaLayout.scrollSlidingTextTabStrip != null
                    && a.sharedMediaLayout.scrollSlidingTextTabStrip.getTabsCount() > 0;
            final int blurBaseH = Math.round(pinnedHeaderBottomY);
            final int fullExtra = hasMediaTabs
                    ? AndroidUtilities.dp(44.0f) + Math.max(0, a.sharedMediaLayout.getTopPanelShift())
                    : 0;
            final int extraBlur = hasMediaTabs ? Math.max(0, fullExtra - Math.max(0, mediaTop - blurBaseH)) : 0;
            final int totalBlurH = blurBaseH + extraBlur;
            if (a.headerBlurView != null) {
                if (force || lastHeaderBlurH != totalBlurH || a.headerBlurView.getWidth() != width || a.headerBlurView.getHeight() != totalBlurH) {
                    a.headerBlurView.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(totalBlurH, MeasureSpec.EXACTLY));
                    a.headerBlurView.layout(0, 0, width, totalBlurH);
                    lastHeaderBlurH = totalBlurH;
                }
            }
            if (a.headerFadeView != null) {
                final android.view.ViewGroup.LayoutParams flp = a.headerFadeView.getLayoutParams();
                if (flp != null && flp.height != totalBlurH) {
                    flp.height = totalBlurH;
                    if (a.headerFadeView.isLaidOut() && a.headerFadeView.getWidth() == width) {
                        a.headerFadeView.setBottom(a.headerFadeView.getTop() + totalBlurH);
                    } else {
                        a.headerFadeView.requestLayout();
                    }
                }
                a.headerFadeView.setTranslationY(-mediaTopF);
            }
            lastMediaTopForBlur = mediaTopF;
            final boolean tabsPinned = mediaTop <= Math.round(pinnedHeaderBottomY) + 1;
            a.sharedMediaLayout.setPinnedToTop(tabsPinned);
            if (a.sharedMediaLayout.scrollSlidingTextTabStrip != null) {
                a.sharedMediaLayout.scrollSlidingTextTabStrip.setOpen(tabsPinned);
            }

            final double collapseProgress = maxHeaderCardsScroll > 0.5f
                    ? IosgramProfileV2Model.clamp01((scrollPx - shiftPx) / Math.max(1.0f, restFirstCardTopY - pinnedHeaderBottomY))
                    : collapseModel.titleFraction;
            final boolean wasExpandedSet = a.paneSetLatch.isExpanded();
            final double paneProgress = tabsPinned ? 1.0 : collapseModel.titleFraction;
            if (wasExpandedSet != a.paneSetLatch.update(paneProgress)) {
                a.applyNavBarVisibility();
                // Measure any newly visible nav button immediately before layout.
                final int navSpec = MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(44.0f), MeasureSpec.EXACTLY);
                if (a.editNavBtn.getVisibility() == VISIBLE && a.editNavBtn.getMeasuredWidth() == 0) {
                    a.editNavBtn.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), navSpec);
                }
                if (a.moreNavBtn.getVisibility() == VISIBLE && a.moreNavBtn.getMeasuredWidth() == 0) {
                    a.moreNavBtn.measure(navSpec, navSpec);
                }
                if (a.storyNavBtn != null && a.storyNavBtn.getVisibility() == VISIBLE && a.storyNavBtn.getMeasuredWidth() == 0) {
                    a.storyNavBtn.measure(navSpec, navSpec);
                }
                if (a.searchNavBtn != null && a.searchNavBtn.getVisibility() == VISIBLE && a.searchNavBtn.getMeasuredWidth() == 0) {
                    a.searchNavBtn.measure(navSpec, navSpec);
                }
            }

            final int navTop = Math.round(rowCenterY - AndroidUtilities.dpf2(22.0f));
            if (a.backNavBtn.getVisibility() != GONE) {
                a.backNavBtn.layout(AndroidUtilities.dp(16.0f), navTop,
                        AndroidUtilities.dp(16.0f) + a.backNavBtn.getMeasuredWidth(), navTop + AndroidUtilities.dp(44.0f));
            }
            int rightEdge = width - AndroidUtilities.dp(16.0f);
            if (a.moreNavBtn.getVisibility() != GONE) {
                final int w = a.moreNavBtn.getMeasuredWidth();
                a.moreNavBtn.layout(rightEdge - w, navTop, rightEdge, navTop + AndroidUtilities.dp(44.0f));
                rightEdge -= w + AndroidUtilities.dp(8.0f);
            }
            if (a.editNavBtn.getVisibility() != GONE) {
                final int w = a.editNavBtn.getMeasuredWidth();
                a.editNavBtn.layout(rightEdge - w, navTop, rightEdge, navTop + AndroidUtilities.dp(44.0f));
                rightEdge -= w + AndroidUtilities.dp(8.0f);
            }
            if (a.storyNavBtn != null && a.storyNavBtn.getVisibility() != GONE) {
                final int w = a.storyNavBtn.getMeasuredWidth();
                a.storyNavBtn.layout(rightEdge - w, navTop, rightEdge, navTop + AndroidUtilities.dp(44.0f));
                rightEdge -= w + AndroidUtilities.dp(8.0f);
            }
            if (a.searchNavBtn != null && a.searchNavBtn.getVisibility() != GONE) {
                final int w = a.searchNavBtn.getMeasuredWidth();
                a.searchNavBtn.layout(rightEdge - w, navTop, rightEdge, navTop + AndroidUtilities.dp(44.0f));
            }

            if (a.undoView != null) {
                final int uh = a.undoView.getMeasuredHeight();
                final int bottomInset = a.hasMainTabs
                        ? IosTabBarMetrics.barTopFromBottomPx(AndroidUtilities.navigationBarHeight)
                        : AndroidUtilities.navigationBarHeight;
                final int ub = height - bottomInset - AndroidUtilities.dp(8.0f);
                a.undoView.layout(AndroidUtilities.dp(8.0f), Math.max(0, ub - uh),
                        width - AndroidUtilities.dp(8.0f), ub);
            }

            // Phase 33: keep colored profile backdrop seamless across the entire screen behind cards and tabs.
            final float firstCardScreenY = a.backdropView.hasHeaderColor() ? -1.0f
                    : (a.expandProgress > 0.01f ? -1.0f : (cardsHeight > 0 ? cardsY : mediaTop));
            a.backdropView.updateHeaderGeometry(AndroidUtilities.dpf2(60.0f),
                    (float) (collapseModel.avatarCenter.x * density),
                    (float) (collapseModel.avatarCenter.y * density),
                    (float) (collapseModel.avatarRadius * density),
                    (float) collapseModel.suction,
                    Math.max(0.0f, -scrollPx), a.expandProgress,
                    headerModel.buttonFrames.length > 0, true, scrollPx,
                    firstCardScreenY, (float) collapseProgress, layoutShiftPx);

            final boolean hasHeaderColor = a.backdropView.hasHeaderColor();
            final float colorPresence = hasHeaderColor ? 1.0f : a.backdropView.currentColorPresence();
            final float overControls = Math.max(hasHeaderColor ? 1.0f
                    : (a.backdropView.isHeaderColoredLatched() ? colorPresence : 0.0f),
                    (float) photoModel.overPhoto);
            final int navGlassTint = a.backdropView.getHeaderColorAtY(rowCenterY);
            a.backNavBtn.setGlassTintColor(navGlassTint);
            a.editNavBtn.setGlassTintColor(navGlassTint);
            a.moreNavBtn.setGlassTintColor(navGlassTint);
            if (a.storyNavBtn != null) a.storyNavBtn.setGlassTintColor(navGlassTint);
            if (a.searchNavBtn != null) a.searchNavBtn.setGlassTintColor(navGlassTint);
            a.backNavBtn.setOverColorAmount(overControls);
            a.editNavBtn.setOverColorAmount(overControls);
            a.moreNavBtn.setOverColorAmount(overControls);
            if (a.storyNavBtn != null) a.storyNavBtn.setOverColorAmount(overControls);
            if (a.searchNavBtn != null) a.searchNavBtn.setOverColorAmount(overControls);

            final float capsuleMidY = a.capsulesRow.getVisibility() == VISIBLE
                    ? (a.capsulesRow.getY() + a.capsulesRow.getHeight() * 0.5f) : rowCenterY;
            glassScrollDirty = true;
            a.musicIslandView.setGlassTintColor(a.backdropView.getHeaderColorAtY(capsuleMidY));
            a.musicIslandView.setOverColorAmount(colorPresence);
            a.balanceCapsuleView.setOverColorAmount(colorPresence);

            final float buttonsMidY = buttonsY + AndroidUtilities.dpf2(27.0f);
            a.actionButtonsRow.setGlassTintColor(a.backdropView.getHeaderColorAtY(buttonsMidY));
            a.actionButtonsRow.setOverColorAmount(colorPresence);

            final boolean coloredCards = hasHeaderColor;
            final int cardEdgeColor = a.backdropView.getEdgeColor();
            if (a.contentOverColor != coloredCards || (coloredCards && a.contentEdgeColor != cardEdgeColor)) {
                a.contentOverColor = coloredCards;
                a.contentEdgeColor = cardEdgeColor;
                if (a.sharedMediaLayout != null) {
                    a.sharedMediaLayout.updateColors();
                    a.sharedMediaLayout.invalidate();
                }
            }
            for (int ci = 0; ci < a.cardsStack.getChildCount(); ci++) {
                final View child = a.cardsStack.getChildAt(ci);
                if (child instanceof IosgramProfileV2Views.PersonalChannelSectionView) {
                    ((IosgramProfileV2Views.PersonalChannelSectionView) child).setOverColor(coloredCards, cardEdgeColor);
                } else if (child instanceof IosgramProfileV2Views.RoundedSectionCard) {
                    ((IosgramProfileV2Views.RoundedSectionCard) child).setOverColor(coloredCards, cardEdgeColor);
                } else if (child instanceof IosgramProfileV2Views.SectionHeaderLabelView) {
                    ((IosgramProfileV2Views.SectionHeaderLabelView) child).setOverColor(coloredCards);
                }
            }
        }

        private float restFirstCardTopY;

        @Override
        protected void dispatchDraw(Canvas canvas) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final int width = getWidth();
            final int height = getHeight();
            if (width <= 0 || height <= 0) return;
            final float density = AndroidUtilities.density;
            if (headerModel == null) updateModels(width);
            final boolean springMoving = stepFrameClock();
            if (springMoving) updateModels(width);

            final boolean dark = Theme.isCurrentThemeDark();
            canvas.drawColor(dark ? 0xFF000000 : 0xFFF2F2F7);

            // Orbits advance first so the backdrop's club light sees this frame's drops.
            pumpMusic();
            final boolean hasOrbits = a.giftOrbits != null && a.giftOrbits.hasGifts();
            if (hasOrbits) {
                a.giftOrbits.update(fillOrbitEnvironment(frameDt));
                a.giftOrbits.fillClubDrops(a.backdropView);
            } else {
                a.backdropView.setClubGiftDrops(0, null, null);
            }
            final long drawingTime = getDrawingTime();
            drawChild(canvas, a.backdropView, drawingTime);
            if (hasOrbits) a.giftOrbits.draw(canvas, false);

            if (a.capsulesRow.getVisibility() == VISIBLE) drawChild(canvas, a.capsulesRow, drawingTime);
            if (a.actionButtonsRow.getVisibility() == VISIBLE) drawChild(canvas, a.actionButtonsRow, drawingTime);
            drawChild(canvas, a.cardsStack, drawingTime);
            drawChild(canvas, a.sharedMediaLayout, drawingTime);

            // Phase 35: true progressive blur header matching Profile 1 (no opaque gradient covering the blur).
            final float pocket = (float) (collapseModel.pocketAlpha * (1.0 - photoModel.overPhoto));
            if (pocket > 0.005f && (a.headerBlurDrawable != null || a.headerFadeDrawable != null)) {
                int fadeCol = Theme.getColor(Theme.key_windowBackgroundGray);
                if (a.backdropView.hasHeaderColor()) {
                    fadeCol = a.backdropView.getEdgeColor();
                } else if (a.backdropView.isHeaderColoredLatched()) {
                    fadeCol = ColorUtils.blendARGB(fadeCol, a.backdropView.getEdgeColor(), a.backdropView.currentColorPresence());
                }
                if (a.headerFadeColor.getColor() != fadeCol) {
                    a.headerFadeColor.setColor(fadeCol);
                    if (a.headerBlurDrawable != null) {
                        a.headerBlurDrawable.updateColors();
                        a.headerBlurDrawable.invalidateSelf();
                    }
                    if (a.headerFadeDrawable != null) {
                        a.headerFadeDrawable.updateColors();
                        a.headerFadeDrawable.invalidateSelf();
                    }
                }
            }
            final boolean hasMediaTabsDraw = a.sharedMediaLayout != null
                    && a.sharedMediaLayout.scrollSlidingTextTabStrip != null
                    && a.sharedMediaLayout.scrollSlidingTextTabStrip.getTabsCount() > 0;
            if (a.headerFadeView != null) {
                a.headerFadeView.setAlpha(hasMediaTabsDraw ? pocket : 0.0f);
                a.headerFadeView.setVisibility(hasMediaTabsDraw && pocket > 0.005f ? VISIBLE : GONE);
            }
            if (a.headerBlurView != null) {
                a.headerBlurView.setAlpha(pocket);
                a.headerBlurView.setVisibility(pocket > 0.005f ? VISIBLE : GONE);
                if (pocket > 0.005f) {
                    if (hasMediaTabsDraw && !Float.isNaN(lastMediaTopForBlur)) {
                        final int sv = canvas.save();
                        canvas.clipRect(0.0f, 0.0f, width, lastMediaTopForBlur);
                        drawChild(canvas, a.headerBlurView, drawingTime);
                        canvas.restoreToCount(sv);
                    } else {
                        drawChild(canvas, a.headerBlurView, drawingTime);
                    }
                }
            }
            if (a.headerBlurDrawable == null && pocket > 0.005f) {
                final int pageBg = Theme.getColor(Theme.key_windowBackgroundGray);
                final int base = a.backdropView.hasHeaderColor()
                        ? ColorUtils.blendARGB(pageBg, a.backdropView.getEdgeColor(), 0.96f)
                        : (a.backdropView.isHeaderColoredLatched()
                                ? ColorUtils.blendARGB(pageBg, a.backdropView.getEdgeColor(), a.backdropView.currentColorPresence() * 0.90f)
                                : (dark ? 0xFF000000 : pageBg));
                final int baseRgb = base & 0x00FFFFFF;
                final int topA = Math.round(255.0f * pocket);
                final float fadeBottom = pinnedHeaderBottomY + AndroidUtilities.dpf2(16.0f);
                if (baseRgb != lastPinnedBarBase || topA != lastPinnedBarAlpha || Math.abs(fadeBottom - lastPinnedBarBottom) > 0.5f) {
                    lastPinnedBarBase = baseRgb;
                    lastPinnedBarAlpha = topA;
                    lastPinnedBarBottom = fadeBottom;
                    pinnedBarPaint.setShader(new LinearGradient(0.0f, 0.0f, 0.0f, fadeBottom,
                            new int[]{
                                baseRgb | (topA << 24),
                                baseRgb | (Math.round(topA * 0.88f) << 24),
                                baseRgb | (Math.round(topA * 0.45f) << 24),
                                baseRgb
                            },
                            new float[]{0.0f, 0.52f, 0.82f, 1.0f},
                            Shader.TileMode.CLAMP));
                }
                canvas.drawRect(0.0f, 0.0f, width, fadeBottom, pinnedBarPaint);
            }

            drawAvatarAndPhoto(canvas, width, dark, hasOrbits);
            if (hasOrbits) a.giftOrbits.draw(canvas, true);
            drawMorphingTitleAndStatus(canvas, width, dark);

            if (a.backNavBtn.getVisibility() == VISIBLE) drawChild(canvas, a.backNavBtn, drawingTime);
            if (a.editNavBtn.getVisibility() == VISIBLE) drawChild(canvas, a.editNavBtn, drawingTime);
            if (a.moreNavBtn.getVisibility() == VISIBLE) drawChild(canvas, a.moreNavBtn, drawingTime);
            if (a.storyNavBtn != null && a.storyNavBtn.getVisibility() == VISIBLE) drawChild(canvas, a.storyNavBtn, drawingTime);
            if (a.searchNavBtn != null && a.searchNavBtn.getVisibility() == VISIBLE && a.searchNavBtn.getAlpha() > 0.01f) {
                drawChild(canvas, a.searchNavBtn, drawingTime);
            }
            if (a.undoView != null && a.undoView.getVisibility() == VISIBLE) {
                drawChild(canvas, a.undoView, drawingTime);
            }

            if (glassScrollDirty && a.glassEngine != null && isAttachedToWindow() && !capturingGlass) {
                glassScrollDirty = false;
                a.glassEngine.invalidateScroll();
            }

            final boolean musicNeedsFrames = musicClubPlaying
                    || (a.musicEngineAttached && musicLevel > 0.001)
                    || musicLevel > 0.001
                    || a.backdropView.isClubActiveOrAnimating();
            if ((springMoving || (hasOrbits && a.giftOrbits.isAnimating()) || musicNeedsFrames || flinging || Math.abs(avatarSlideOffsetPx) > 0.5f)
                    && isAttachedToWindow() && getVisibility() == VISIBLE && getWindowVisibility() == VISIBLE
                    && org.telegram.messenger.ApplicationLoader.isScreenOn
                    && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
                postInvalidateOnAnimation();
            } else {
                lastFrameMs = 0L;
            }
        }

        private int lastScrimColor;
        private float lastTopScrimH;
        private int lastTopScrimAlpha;
        private final Paint avatarAuraPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ratingBadgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint ratingTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

        private void drawAvatarAndPhoto(Canvas canvas, int width, boolean dark, boolean hasOrbits) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final float density = AndroidUtilities.density;
            if (!expandSpring.running && Math.abs(a.expandProgress) < 0.001f) {
                a.expandProgress = 0.0f;
            }
            if (!stretchSpring.running && !draggingScroll && Math.abs(a.scrollOffsetY) < 0.5f) {
                a.scrollOffsetY = 0.0f;
            }
            final boolean musicActive = (musicClubPlaying || musicLevel > 0.001) && a.backdropView.getClubFactor() > 0.001f;
            final float beatScale = (musicActive || a.backdropView.isClubActiveOrAnimating()) ? a.backdropView.getAvatarBeatScale() : 1.0f;

            if (!capturingGlass && !PhotoViewer.getInstance().isVisible()) {
                if (a.avatarReceiver != null && !a.avatarReceiver.getVisible()) a.avatarReceiver.setVisible(true, false);
                if (a.fullPhotoReceiver != null && !a.fullPhotoReceiver.getVisible()) a.fullPhotoReceiver.setVisible(true, false);
                if (a.prevPhotoReceiver != null && !a.prevPhotoReceiver.getVisible()) a.prevPhotoReceiver.setVisible(true, false);
                if (a.nextPhotoReceiver != null && !a.nextPhotoReceiver.getVisible()) a.nextPhotoReceiver.setVisible(true, false);
            }
            if (photoModel.isShown && Math.abs(a.expandProgress) > 0.002f && hasPhoto()) {
                if (a.expandProgress > 0.08f && !capturingGlass) {
                    a.ensureExpandedPhotosLoaded();
                    a.prefetchAdjacentPhotos();
                }
                final IosgramProfileV2Model.Frame rect = photoModel.photoRect;
                final float x = (float) (rect.x * density), y = (float) (rect.y * density);
                final float side = (float) (rect.width * density);
                final int topR = Math.round((float) (photoModel.topRadius * density));
                final int bottomR = Math.round((float) (photoModel.bottomRadius * density));
                photoRadii[0] = topR; photoRadii[1] = topR; photoRadii[2] = bottomR; photoRadii[3] = bottomR;
                final boolean hasFull = hasRealPhotoDrawable(a.fullPhotoReceiver);
                final boolean avatarHasReal = hasRealPhotoDrawable(a.avatarReceiver);
                if (a.lastBoundFullPhotoIsVideo && a.expandProgress > 0.08f && !capturingGlass) {
                    if (!a.lastBoundFullVideoStreamForced && a.lastBoundFullVideoFileLocation != null) {
                        a.lastBoundFullVideoStreamForced = true;
                        org.telegram.messenger.FileLoader.getInstance(a.currentAccount)
                                .setForceStreamLoadingFile(a.lastBoundFullVideoFileLocation, "mp4");
                    }
                    if (!fullPhotoAnimStarted) {
                        a.fullPhotoReceiver.setAllowStartAnimation(true);
                        a.fullPhotoReceiver.startAnimation(true);
                        final org.telegram.ui.Components.AnimatedFileDrawable anim = a.fullPhotoReceiver.getAnimation();
                        if (anim != null && anim.isRunning()) {
                            fullPhotoAnimStarted = true;
                        }
                    }
                }
                final boolean isPrimarySlot = a.expandedPhotoIndex == 0 || a.expandedPhotos.isEmpty();
                final boolean distinctFull = !isPrimarySlot
                        || (a.lastBoundFullPhotoId != 0L && a.lastBoundFullPhotoId != a.lastBoundAvatarPhotoId);
                final float crossT = hasFull
                        ? (isPrimarySlot ? IosgramProfileV2Effects.UtilitiesClamp01(a.expandProgress / (distinctFull ? 0.22f : 0.32f)) : 1.0f)
                        : 0.0f;
                final float slideX = (a.expandedPhotos.size() > 1) ? avatarSlideOffsetPx : 0.0f;
                final int placeholderColor = (a.backdropView != null && a.backdropView.hasHeaderColor())
                        ? (a.backdropView.getEdgeColor() | 0xFF000000)
                        : (dark ? 0xFF1C1C1E : 0xFFE5E5EA);
                avatarPlaceholderPaint.setColor(placeholderColor);
                if (isPrimarySlot && (!hasFull || (crossT < 0.99f && avatarHasReal)) && Math.abs(slideX) <= 0.5f) {
                    a.avatarReceiver.setRoundRadius(photoRadii);
                    a.avatarReceiver.setAlpha(1.0f);
                    a.avatarReceiver.setImageCoords(x, y, side, side);
                    a.avatarReceiver.draw(canvas);
                }
                if (Math.abs(slideX) > 0.5f) {
                    photoClipRadii[0] = topR; photoClipRadii[1] = topR;
                    photoClipRadii[2] = topR; photoClipRadii[3] = topR;
                    photoClipRadii[4] = bottomR; photoClipRadii[5] = bottomR;
                    photoClipRadii[6] = bottomR; photoClipRadii[7] = bottomR;
                    photoClipPath.reset();
                    photoClipPath.addRoundRect(x, y, x + side, y + side, photoClipRadii, Path.Direction.CW);
                    final int sv = canvas.save();
                    canvas.clipPath(photoClipPath);
                    canvas.drawRect(x, y, x + side, y + side, avatarPlaceholderPaint);
                    if (slideX > 0.5f && a.expandedPhotoIndex > 0 && a.prevPhotoReceiver != null && hasRealPhotoDrawable(a.prevPhotoReceiver)) {
                        a.prevPhotoReceiver.setRoundRadius(0);
                        a.prevPhotoReceiver.setAlpha(1.0f);
                        a.prevPhotoReceiver.setImageCoords(x + slideX - side, y, side, side);
                        a.prevPhotoReceiver.draw(canvas);
                    } else if (slideX < -0.5f && a.expandedPhotoIndex + 1 < a.expandedPhotos.size() && a.nextPhotoReceiver != null && hasRealPhotoDrawable(a.nextPhotoReceiver)) {
                        a.nextPhotoReceiver.setRoundRadius(0);
                        a.nextPhotoReceiver.setAlpha(1.0f);
                        a.nextPhotoReceiver.setImageCoords(x + slideX + side, y, side, side);
                        a.nextPhotoReceiver.draw(canvas);
                    }
                    if (hasFull) {
                        a.fullPhotoReceiver.setRoundRadius(0);
                        a.fullPhotoReceiver.setAlpha(1.0f);
                        a.fullPhotoReceiver.setImageCoords(x + slideX, y, side, side);
                        a.fullPhotoReceiver.draw(canvas);
                    } else if (isPrimarySlot && avatarHasReal) {
                        a.avatarReceiver.setRoundRadius(0);
                        a.avatarReceiver.setAlpha(1.0f);
                        a.avatarReceiver.setImageCoords(x + slideX, y, side, side);
                        a.avatarReceiver.draw(canvas);
                    }
                    canvas.restoreToCount(sv);
                } else if (hasFull) {
                    a.fullPhotoReceiver.setRoundRadius(photoRadii);
                    a.fullPhotoReceiver.setAlpha((isPrimarySlot && avatarHasReal) ? crossT : 1.0f);
                    a.fullPhotoReceiver.setImageCoords(x, y, side, side);
                    a.fullPhotoReceiver.draw(canvas);
                } else if (!isPrimarySlot) {
                    photoClipRadii[0] = topR; photoClipRadii[1] = topR;
                    photoClipRadii[2] = topR; photoClipRadii[3] = topR;
                    photoClipRadii[4] = bottomR; photoClipRadii[5] = bottomR;
                    photoClipRadii[6] = bottomR; photoClipRadii[7] = bottomR;
                    photoClipPath.reset();
                    photoClipPath.addRoundRect(x, y, x + side, y + side, photoClipRadii, Path.Direction.CW);
                    canvas.drawPath(photoClipPath, avatarPlaceholderPaint);
                }

                // Phase 31: seamless 8-stop eased fade into the profile page/header background (no hard cut at bottom).
                final float tail = Math.max((float) photoModel.tail, IosgramProfileV2Effects.UtilitiesClamp01(a.expandProgress));
                if (tail > 0.005f) {
                    final float fadeHeight = Math.max(AndroidUtilities.dpf2(210.0f), side * 0.50f) * tail;
                    final float scrimTop = y + side - fadeHeight;
                    final float scrimBottom = y + side + AndroidUtilities.dpf2(10.0f) * tail;
                    final int pageBg = Theme.getColor(Theme.key_windowBackgroundGray);
                    final int fadeBase = (dark && !a.backdropView.hasHeaderColor()) ? 0xFF000000
                            : (a.backdropView.hasHeaderColor()
                                    ? a.backdropView.getEdgeColor()
                                    : pageBg);
                    final int alpha = Math.round(255.0f * tail);
                    if (alpha != lastScrimAlpha || fadeBase != lastScrimColor || Math.abs(scrimBottom - lastScrimBottom) > 0.5f) {
                        lastScrimAlpha = alpha;
                        lastScrimColor = fadeBase;
                        lastScrimBottom = scrimBottom;
                        final int rgb = fadeBase & 0x00FFFFFF;
                        photoScrimPaint.setShader(new LinearGradient(0.0f, scrimTop, 0.0f, scrimBottom,
                                new int[]{
                                    rgb,
                                    rgb | (Math.round(alpha * 0.05f) << 24),
                                    rgb | (Math.round(alpha * 0.16f) << 24),
                                    rgb | (Math.round(alpha * 0.34f) << 24),
                                    rgb | (Math.round(alpha * 0.58f) << 24),
                                    rgb | (Math.round(alpha * 0.82f) << 24),
                                    rgb | (Math.round(alpha * 0.96f) << 24),
                                    rgb | (alpha << 24)
                                },
                                new float[]{0.0f, 0.18f, 0.36f, 0.54f, 0.72f, 0.86f, 0.94f, 1.0f},
                                Shader.TileMode.CLAMP));
                    }
                    if (bottomR > 2) {
                        photoClipRadii[0] = topR; photoClipRadii[1] = topR;
                        photoClipRadii[2] = topR; photoClipRadii[3] = topR;
                        photoClipRadii[4] = bottomR; photoClipRadii[5] = bottomR;
                        photoClipRadii[6] = bottomR; photoClipRadii[7] = bottomR;
                        photoClipPath.reset();
                        photoClipPath.addRoundRect(x, y, x + side, y + side, photoClipRadii, Path.Direction.CW);
                        int save = canvas.save();
                        canvas.clipPath(photoClipPath);
                        canvas.drawRect(x, scrimTop, x + side, y + side, photoScrimPaint);
                        canvas.restoreToCount(save);
                    } else {
                        canvas.drawRect(x, scrimTop, x + side, scrimBottom, photoScrimPaint);
                    }
                }
                if (photoModel.overPhoto > 0.005f) {
                    final float topH = pinnedHeaderBottomY + AndroidUtilities.dpf2(30.0f);
                    final int topA = Math.round(145.0f * (float) photoModel.overPhoto);
                    if (topA != lastTopScrimAlpha || Math.abs(topH - lastTopScrimH) > 0.5f) {
                        lastTopScrimAlpha = topA;
                        lastTopScrimH = topH;
                        topScrimPaint.setShader(new LinearGradient(0.0f, 0.0f, 0.0f, topH,
                                new int[]{
                                    Color.argb(topA, 0, 0, 0),
                                    Color.argb(Math.round(topA * 0.65f), 0, 0, 0),
                                    Color.argb(Math.round(topA * 0.25f), 0, 0, 0),
                                    0
                                },
                                new float[]{0.0f, 0.42f, 0.76f, 1.0f},
                                Shader.TileMode.CLAMP));
                    }
                    canvas.drawRect(0, 0, width, topH, topScrimPaint);
                    final int photoCount = a.expandedPhotos.size();
                    if (photoCount > 1) {
                        final float barMargin = AndroidUtilities.dpf2(10.0f);
                        final float barGap = AndroidUtilities.dpf2(photoCount > 18 ? 2.0f : 3.5f);
                        final float barH = AndroidUtilities.dpf2(2.4f);
                        final float barY = AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(4.0f);
                        final float barW = Math.max(AndroidUtilities.dpf2(2.0f), (width - barMargin * 2.0f - barGap * (photoCount - 1)) / photoCount);
                        final float barR = barH * 0.5f;
                        final float op = (float) photoModel.overPhoto;
                        for (int bi = 0; bi < photoCount; bi++) {
                            final float bx = barMargin + bi * (barW + barGap);
                            photoBarRect.set(bx, barY, bx + barW, barY + barH);
                            final boolean active = bi == a.expandedPhotoIndex;
                            photoBarPaint.setColor(Color.argb(Math.round((active ? 245 : 96) * op), 255, 255, 255));
                            canvas.drawRoundRect(photoBarRect, barR, barR, photoBarPaint);
                        }
                    }
                }
                return;
            }
            if (!capturingGlass && a.expandedPhotoIndex != 0 && !expandDragActive && !expandSpring.running && a.expandProgress <= 0.002f) {
                if (!a.expandedPhotos.isEmpty()) {
                    a.selectExpandedPhoto(0);
                } else {
                    a.expandedPhotoIndex = 0;
                    a.lastBoundFullPhotoId = Long.MIN_VALUE;
                    a.bindAvatarAndBackdrop();
                }
            }

            final double suction = collapseModel.suction;
            if (suction >= 0.995f || collapseModel.avatarRadius <= 0.5) return;
            final float cx = (float) (collapseModel.avatarCenter.x * density);
            final float cy = (float) (collapseModel.avatarCenter.y * density);
            final float radius = (float) (collapseModel.avatarRadius * density) * beatScale;

            if (fullPhotoAnimStarted) {
                fullPhotoAnimStarted = false;
                a.fullPhotoReceiver.stopAnimation();
            }
            // Phase 32 #3a/#3d: restrained beat-reactive halo behind circular avatar, zero per-frame allocations.
            final float club = a.backdropView.getClubFactor() * (float) (1.0 - suction);
            if (club > 0.005f) {
                final float pulse = IosgramProfileV2Effects.UtilitiesClamp01(
                        0.29f + 0.39f * a.backdropView.getClubBass() + 0.34f * a.backdropView.getClubBeat());
                final float haloR = radius * (1.56f + 0.30f * pulse);
                final int accentRgb = a.backdropView.getClubAccentColor() | 0xFF000000;
                final int coreA = Math.round(Math.min(1.0f, club * (0.45f + 0.34f * pulse)) * 122.0f);
                if (avatarAuraFilter == null || lastAvatarAuraColor != accentRgb) {
                    lastAvatarAuraColor = accentRgb;
                    avatarAuraFilter = new android.graphics.PorterDuffColorFilter(accentRgb, android.graphics.PorterDuff.Mode.SRC_IN);
                }
                avatarAuraMatrix.setScale(haloR, haloR);
                avatarAuraMatrix.postTranslate(cx, cy);
                avatarAuraUnitGradient.setLocalMatrix(avatarAuraMatrix);
                avatarAuraPaint.setXfermode(avatarAuraXfermode);
                avatarAuraPaint.setShader(avatarAuraUnitGradient);
                avatarAuraPaint.setColorFilter(avatarAuraFilter);
                avatarAuraPaint.setAlpha(coreA);
                canvas.drawCircle(cx, cy, haloR, avatarAuraPaint);
                avatarAuraPaint.setAlpha(255);
                avatarAuraPaint.setColorFilter(null);
                avatarAuraPaint.setShader(null);
                avatarAuraPaint.setXfermode(null);
            }

            StoriesController stories = a.getMessagesController().getStoriesController();
            if (suction < 0.5 && stories.hasStories(a.dialogId)) {
                final float fade = IosgramProfileV2Effects.UtilitiesClamp01((float) (suction / 0.45));
                if (stories.hasUnreadStories(a.dialogId)) {
                    storyRingPaint.setStrokeWidth(AndroidUtilities.dpf2(2.4f));
                    if (Math.abs(cx - lastRingCx) > 0.5f || Math.abs(cy - lastRingCy) > 0.5f || Math.abs(radius - lastRingR) > 0.5f) {
                        lastRingCx = cx; lastRingCy = cy; lastRingR = radius;
                        storyRingPaint.setShader(new LinearGradient(cx - radius, cy - radius, cx + radius, cy + radius,
                                storyRingColors, null, Shader.TileMode.CLAMP));
                    }
                    storyRingPaint.setAlpha((int) ((1.0f - fade) * 255.0f));
                    canvas.drawCircle(cx, cy, radius + AndroidUtilities.dpf2(3.8f), storyRingPaint);
                } else {
                    readStoryRingPaint.setStrokeWidth(AndroidUtilities.dpf2(1.8f));
                    int readColor = a.backdropView.isHeaderColoredLatched() ? 0x66FFFFFF : (dark ? 0x4DFFFFFF : 0x33000000);
                    readStoryRingPaint.setColor(ColorUtils.setAlphaComponent(readColor, (int) (Color.alpha(readColor) * (1.0f - fade))));
                    canvas.drawCircle(cx, cy, radius + AndroidUtilities.dpf2(3.6f), readStoryRingPaint);
                }
            }

            // Phase 33: only draw the black Dynamic Island suction neck/mask on wide pill cutouts (>= 64dp).
            // On standard punch-hole cameras it produced a squished black vertical oval floating over scrolled content.
            final boolean hasWideIsland = modelIslandPx.width() >= AndroidUtilities.dpf2(64.0f) && modelIslandPx.top >= 0.0f;
            final float avatarFade = hasWideIsland ? 1.0f
                    : (1.0f - (float) IosgramProfileV2Model.smooth(IosgramProfileV2Model.ramp(suction, 0.20, 0.88)));
            if (hasWideIsland) {
                IosgramProfileV2Effects.drawSuctionNeck(canvas, suctionPath, suctionBlackPaint, modelIslandPx,
                        cx, cy, radius, (float) suction, (float) collapseModel.suctionAlpha);
            }
            if (avatarFade > 0.01f && radius > 0.5f && suction < 0.96) {
                final float corner = radius * 2.0f * cornerFraction();
                final boolean atRest = a.expandProgress == 0.0f && a.scrollOffsetY == 0.0f
                        && suction < 0.001 && !draggingScroll && !flinging && !expandSpring.running
                        && !stretchSpring.running && Math.abs(beatScale - 1.0f) < 0.0005f;
                final float drawLeft = atRest ? Math.round(cx - radius) : (cx - radius);
                final float drawTop = atRest ? Math.round(cy - radius) : (cy - radius);
                final float drawSize = atRest ? Math.round(radius * 2.0f) : (radius * 2.0f);
                a.avatarReceiver.setRoundRadius(Math.round(corner));
                a.avatarReceiver.setAlpha(avatarFade);
                a.avatarReceiver.setImageCoords(drawLeft, drawTop, drawSize, drawSize);
                a.avatarReceiver.draw(canvas);
                if (hasWideIsland && collapseModel.darkening > 0.01) {
                    suctionBlackPaint.setColor(Color.BLACK);
                    suctionBlackPaint.setAlpha((int) (collapseModel.darkening * 255.0));
                    avatarDrawRect.set(cx - radius, cy - radius, cx + radius, cy + radius);
                    canvas.drawRoundRect(avatarDrawRect, corner, corner, suctionBlackPaint);
                }
            }
            if (hasOrbits) {
                a.giftOrbits.drawAvatarLight(canvas, collapseModel.avatarCenter.x, collapseModel.avatarCenter.y,
                        collapseModel.avatarRadius * beatScale, cornerFraction());
            }
        }

        private void drawMorphingTitleAndStatus(Canvas canvas, int width, boolean dark) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final float density = AndroidUtilities.density;
            final String title = a.resolvePeerTitle();
            final boolean[] accentOut = new boolean[1];
            final String status = a.resolvePeerStatus(accentOut);
            final float shiftPx = (float) (photoModel.contentShift * density);
            final float overPhoto = (float) photoModel.overPhoto;
            final float expandT = (float) IosgramProfileV2Model.clamp01(a.expandProgress);
            final boolean photoExpanded = photoModel.isShown && Math.abs(a.expandProgress) > 0.002f && hasPhoto();
            final float colorPresence = a.backdropView.hasHeaderColor() ? 1.0f : Math.max(a.backdropView.currentColorPresence(), Math.max(overPhoto, expandT));
            final int restInk = ColorUtils.blendARGB(dark ? Color.WHITE : Color.BLACK, Color.WHITE, colorPresence);

            // updateModels already folded photoModel.contentShift into collapseModel via titleScroll;
            // never add shiftPx a second time. During photo expand, anchor name & status inside the
            // bottom gradient scrim of the expanded photo (matching Telegram iOS).
            final float nameCx = (float) (collapseModel.nameCenter.x * density);
            float nameCy = (float) (collapseModel.nameCenter.y * density);
            final float photoBottomPx = photoExpanded
                    ? (float) ((photoModel.photoRect.y + photoModel.photoRect.height) * density) : 0.0f;
            final float nameScale = (float) collapseModel.nameScale;
            final long statusId = resolveEmojiStatusId();
            if (statusId != emojiStatusDocId) {
                emojiStatusDocId = statusId;
                if (statusId != 0) emojiStatus().set(statusId, true);
                else if (emojiStatusDrawable != null) emojiStatusDrawable.set((Drawable) null, false);
            }
            if (statusId != 0 && emojiStatusDrawable != null && isAttachedToWindow()) {
                emojiStatusDrawable.attach();
            }
            final boolean isVerified = (a.currentUser != null && a.currentUser.verified)
                    || (a.currentChat != null && a.currentChat.verified);
            final boolean isPremium = statusId == 0 && a.currentUser != null && a.currentUser.premium
                    && !a.getMessagesController().isSuspiciousPeer(a.currentUser.id);
            final boolean hasBadge = statusId != 0 || isVerified || isPremium;
            final float badgeGap = AndroidUtilities.dpf2(5.0f);
            final float badgeSlot = hasBadge ? AndroidUtilities.dpf2(29.0f) : 0.0f;

            // Rest block: up to two centred lines at 28 pt; cached to avoid per-frame StaticLayout allocation.
            IosFonts.paintSetTextSize(namePaint, AndroidUtilities.dpf2(28.0f));
            namePaint.setColor(restInk);
            final int restWidthInt = Math.max(AndroidUtilities.dp(80.0f),
                    (int) ((headerModel.nameMaxWidth * density) - badgeSlot));
            if (collapseModel.nameBlockAlpha > 0.003f) {
                if (cachedNameLayout == null || cachedNameWidth != restWidthInt
                        || cachedNameColor != restInk || !TextUtils.equals(cachedNameSource, title)) {
                    cachedNameSource = title;
                    cachedNameWidth = restWidthInt;
                    cachedNameColor = restInk;
                    CharSequence styled = org.telegram.messenger.Emoji.replaceEmoji(title, namePaint.getFontMetricsInt(), false);
                    cachedNameLayout = StaticLayout.Builder.obtain(styled, 0, styled.length(), namePaint, restWidthInt)
                            .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(2)
                            .setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build();
                }
                final StaticLayout layout = cachedNameLayout;
                if (photoExpanded) {
                    final float unshiftedNameCy = Math.abs(photoModel.contentShift) > 0.01 ? (nameCy - shiftPx) : nameCy;
                    final float extraHalf = layout.getLineCount() > 1 ? AndroidUtilities.dpf2(16.0f) : 0.0f;
                    final float targetNameCy = photoBottomPx - AndroidUtilities.dpf2(TextUtils.isEmpty(status) ? 34.0f : 56.0f) - extraHalf;
                    final float dockKeep = 1.0f - (float) collapseModel.titleFraction;
                    nameCy = unshiftedNameCy + (targetNameCy - unshiftedNameCy) * expandT * dockKeep;
                }
                if (expandT > 0.2f || overPhoto > 0.2f) {
                    namePaint.setShadowLayer(AndroidUtilities.dpf2(4.0f), 0.0f, AndroidUtilities.dpf2(1.0f),
                            ColorUtils.setAlphaComponent(Color.BLACK, Math.round(140.0f * Math.max(expandT, overPhoto))));
                } else {
                    namePaint.clearShadowLayer();
                }
                // Phase 31: center the (name + badge) pair horizontally instead of shifting right by half badgeSlot,
                // and keep horizontally centered when expanded over the photo.
                final float drawNameCx = photoExpanded ? (nameCx + (width * 0.5f - nameCx) * expandT) : nameCx;
                final float badgeCenterShift = (hasBadge && layout.getLineCount() == 1) ? badgeSlot * 0.5f : 0.0f;
                final int save = canvas.save();
                canvas.translate(drawNameCx, nameCy);
                canvas.scale(nameScale, nameScale);
                namePaint.setAlpha(Math.round(255.0f * (float) collapseModel.nameBlockAlpha));
                canvas.translate(-layout.getWidth() * 0.5f - badgeCenterShift, -layout.getHeight() * 0.5f);
                layout.draw(canvas);
                if (hasBadge && layout.getLineCount() > 0) {
                    final int lastLine = layout.getLineCount() - 1;
                    final float size = AndroidUtilities.dpf2(24.0f);
                    final float ex = Math.min(layout.getWidth() - size * 0.5f,
                            layout.getLineRight(lastLine) + badgeGap);
                    final float ey = (layout.getLineTop(lastLine) + layout.getLineBottom(lastLine)) * 0.5f;
                    final int badgeTint = ColorUtils.blendARGB(IosColors.accent(), Color.WHITE, colorPresence);
                    if (statusId != 0 && emojiStatusDrawable != null) {
                        emojiStatusDrawable.setColor(badgeTint);
                        emojiStatusDrawable.setAlpha(Math.round(255.0f * (float) collapseModel.nameBlockAlpha));
                        emojiStatusDrawable.setBounds((int) ex, (int) (ey - size * 0.5f), (int) (ex + size), (int) (ey + size * 0.5f));
                        emojiStatusDrawable.draw(canvas);
                    } else if (isVerified) {
                        if (verifiedBadgeDrawable == null) {
                            Drawable d = androidx.core.content.ContextCompat.getDrawable(getContext(), R.drawable.ios_peer_info_verifiedicon);
                            verifiedBadgeDrawable = d != null ? d.mutate() : null;
                        }
                        if (verifiedBadgeDrawable != null) {
                            if (badgeTintFilter == null || lastBadgeTint != badgeTint) {
                                lastBadgeTint = badgeTint;
                                badgeTintFilter = new android.graphics.PorterDuffColorFilter(badgeTint, android.graphics.PorterDuff.Mode.SRC_IN);
                            }
                            verifiedBadgeDrawable.setColorFilter(badgeTintFilter);
                            verifiedBadgeDrawable.setAlpha(Math.round(255.0f * (float) collapseModel.nameBlockAlpha));
                            verifiedBadgeDrawable.setBounds((int) ex, (int) (ey - size * 0.5f), (int) (ex + size), (int) (ey + size * 0.5f));
                            verifiedBadgeDrawable.draw(canvas);
                        }
                    } else if (isPremium) {
                        if (premiumBadgeDrawable == null) {
                            Drawable d = androidx.core.content.ContextCompat.getDrawable(getContext(), R.drawable.ios_peer_info_premiumicon);
                            premiumBadgeDrawable = d != null ? d.mutate() : null;
                        }
                        if (premiumBadgeDrawable != null) {
                            if (badgeTintFilter == null || lastBadgeTint != badgeTint) {
                                lastBadgeTint = badgeTint;
                                badgeTintFilter = new android.graphics.PorterDuffColorFilter(badgeTint, android.graphics.PorterDuff.Mode.SRC_IN);
                            }
                            premiumBadgeDrawable.setColorFilter(badgeTintFilter);
                            premiumBadgeDrawable.setAlpha(Math.round(255.0f * (float) collapseModel.nameBlockAlpha));
                            premiumBadgeDrawable.setBounds((int) ex, (int) (ey - size * 0.5f), (int) (ex + size), (int) (ey + size * 0.5f));
                            premiumBadgeDrawable.draw(canvas);
                        }
                    }
                }
                canvas.restoreToCount(save);
                namePaint.clearShadowLayer();
                namePaint.setAlpha(255);
            }
            if (collapseModel.usesTitleLine && collapseModel.titleLineAlpha > 0.003f) {
                IosFonts.paintSetTextSize(namePaint, AndroidUtilities.dpf2(17.0f));
                final int dockedInk = (a.backdropView.hasHeaderColor() || a.backdropView.isHeaderColoredLatched() || overPhoto > 0.5f)
                        ? Color.WHITE : (dark ? Color.WHITE : Color.BLACK);
                namePaint.setColor(ColorUtils.blendARGB(restInk, dockedInk, (float) collapseModel.titleFraction));
                namePaint.setAlpha(Math.round(255.0f * (float) collapseModel.titleLineAlpha));
                final float miniBadge = (hasBadge && statusId != 0 && emojiStatusDrawable != null) ? AndroidUtilities.dpf2(18.0f) : 0.0f;
                final float maxTitle = (float) (Math.max(120.0,
                        titleRoomWidthDp - 8.0) * density) / Math.max(0.01f, (float) collapseModel.titleLineScale) - miniBadge;
                final CharSequence line = TextUtils.ellipsize(title, namePaint, Math.max(AndroidUtilities.dp(40.0f), maxTitle), TextUtils.TruncateAt.END);
                final float lineW = namePaint.measureText(line, 0, line.length());
                final float totalTitleW = lineW + miniBadge;
                final int save = canvas.save();
                canvas.translate(nameCx, nameCy);
                final float lineScale = (float) collapseModel.titleLineScale;
                canvas.scale(lineScale, lineScale);
                canvas.drawText(line, 0, line.length(), -totalTitleW * 0.5f,
                        -(namePaint.descent() + namePaint.ascent()) * 0.5f, namePaint);
                if (miniBadge > 0.0f) {
                    final float bSize = AndroidUtilities.dpf2(15.0f);
                    final float bx = -totalTitleW * 0.5f + lineW + AndroidUtilities.dpf2(3.0f);
                    emojiStatusDrawable.setAlpha(Math.round(255.0f * (float) collapseModel.titleLineAlpha));
                    emojiStatusDrawable.setBounds((int) bx, (int) (-bSize * 0.5f), (int) (bx + bSize), (int) (bSize * 0.5f));
                    emojiStatusDrawable.draw(canvas);
                }
                canvas.restoreToCount(save);
                namePaint.setAlpha(255);
            }

            whenChipVisible = false;
            ratingBadgeVisible = false;
            if (TextUtils.isEmpty(status)) return;
            // Center the full [rating + status + when?] row on the name/avatar axis instead of statusCenter.x
            // (which already shifts left by half of statusBadgeSize.width, causing double-shifting).
            final float statusCx = (float) (collapseModel.nameCenter.x * density);
            float statusCy = (float) (collapseModel.statusCenter.y * density);
            if (photoExpanded) {
                final float unshiftedStatusCy = Math.abs(photoModel.contentShift) > 0.01 ? (statusCy - shiftPx) : statusCy;
                final float targetStatusCy = photoBottomPx - AndroidUtilities.dpf2(20.0f);
                statusCy = unshiftedStatusCy + (targetStatusCy - unshiftedStatusCy) * expandT;
            }
            final float statusScale = (float) collapseModel.statusScale;
            IosFonts.paintSetTextSize(statusPaint, AndroidUtilities.dpf2(17.0f));
            final int statusInk = a.backdropView.getStatusTextColor(accentOut[0]);
            final float photoStatusBlend = Math.max(overPhoto, expandT);
            final int collapsedInk = (a.backdropView.hasHeaderColor() || a.backdropView.isHeaderColoredLatched())
                    ? statusInk
                    : (photoStatusBlend > 0.5f ? 0xE6FFFFFF
                    : (accentOut[0] ? IosColors.accent() : (dark ? 0xFF98989F : 0x99000000)));
            statusPaint.setColor(ColorUtils.blendARGB(
                    ColorUtils.blendARGB(statusInk, 0xE6FFFFFF, photoStatusBlend), collapsedInk,
                    (float) collapseModel.titleFraction));
            if (photoStatusBlend > 0.2f) {
                statusPaint.setShadowLayer(AndroidUtilities.dpf2(3.0f), 0.0f, AndroidUtilities.dpf2(1.0f),
                        ColorUtils.setAlphaComponent(Color.BLACK, Math.round(130.0f * photoStatusBlend)));
            } else {
                statusPaint.clearShadowLayer();
            }

            final boolean when = isLastSeenHidden() && collapseModel.titleFraction < 0.5 && overPhoto < 0.5;
            // Phase 33: rating shield sits on the LEFT and "when?" on the RIGHT — show both consistently so the badge doesn't jump on expand.
            final int ratingLevel = (a.userInfo != null && a.userInfo.stars_rating != null && a.userInfo.stars_rating.level > 0
                    && collapseModel.titleFraction < 0.5) ? a.userInfo.stars_rating.level : 0;
            final String ratingLabel = ratingLevel > 0 ? String.valueOf(ratingLevel) : null;
            final String whenText = IosgramConfig.t("когда?", "when?");
            final float chipTextW = when ? statusPaint.measureText(whenText) : 0.0f;
            final float chipW = when ? chipTextW + AndroidUtilities.dpf2(16.0f) : 0.0f;
            float ratingW = 0.0f;
            if (ratingLabel != null) {
                ratingTextPaint.setTypeface(IosFonts.semibold());
                IosFonts.paintSetTextSize(ratingTextPaint, AndroidUtilities.dpf2(11.5f));
                ratingW = Math.max(AndroidUtilities.dpf2(19.0f), ratingTextPaint.measureText(ratingLabel) + AndroidUtilities.dpf2(11.0f));
            }
            // Phase 32 #3g: draw stars rating as a clickable shield badge on the LEFT of the status text.
            final float ratingGap = AndroidUtilities.dpf2(6.0f);
            final float ratingLead = (ratingLabel != null && ratingW > 0.0f) ? (ratingW + ratingGap) : 0.0f;
            final float extraTail = when ? (chipW + AndroidUtilities.dpf2(7.0f)) : 0.0f;
            final float available = (float) (headerModel.nameMaxWidth * density);
            final CharSequence statusLine = TextUtils.ellipsize(status, statusPaint,
                    Math.max(AndroidUtilities.dp(40.0f), available - ratingLead - extraTail),
                    TextUtils.TruncateAt.END);
            final float statusW = statusPaint.measureText(statusLine, 0, statusLine.length());
            final float totalW = ratingLead + statusW + extraTail;

            final float drawStatusCx = photoExpanded ? (statusCx + (width * 0.5f - statusCx) * expandT) : statusCx;
            final int save = canvas.save();
            canvas.translate(drawStatusCx, statusCy);
            canvas.scale(statusScale, statusScale);
            final float rowStartX = -totalW * 0.5f;
            final float sx = rowStartX + ratingLead;
            final float baseY = -(statusPaint.descent() + statusPaint.ascent()) * 0.5f;
            final float rAlpha = (float) collapseModel.pillsAlpha;
            final float rh = AndroidUtilities.dpf2(19.0f);
            if (ratingLabel != null && ratingW > 0.0f && rAlpha > 0.02f) {
                final float rx0 = rowStartX;
                final float rx1 = rx0 + ratingW;
                final float rmx = (rx0 + rx1) * 0.5f;
                final float ry0 = -rh * 0.5f;
                final float ry1 = rh * 0.5f;
                final float shoulder = ry0 + rh * 0.22f;
                final float taper = ry0 + rh * 0.64f;
                ratingShieldPath.reset();
                ratingShieldPath.moveTo(rmx, ry0);
                ratingShieldPath.quadTo(rmx + ratingW * 0.26f, ry0 + rh * 0.03f, rx1, shoulder);
                ratingShieldPath.lineTo(rx1, taper);
                ratingShieldPath.quadTo(rx1, ry1 - rh * 0.14f, rmx, ry1);
                ratingShieldPath.quadTo(rx0, ry1 - rh * 0.14f, rx0, taper);
                ratingShieldPath.lineTo(rx0, shoulder);
                ratingShieldPath.quadTo(rmx - ratingW * 0.26f, ry0 + rh * 0.03f, rmx, ry0);
                ratingShieldPath.close();
                final int badgeBg = (photoStatusBlend > 0.4f || colorPresence > 0.4f)
                        ? 0xFFFFFFFF : (dark ? 0xFF98989F : 0xFF8E8E93);
                ratingBadgePaint.setColor(ColorUtils.setAlphaComponent(badgeBg, Math.round(230.0f * rAlpha)));
                canvas.drawPath(ratingShieldPath, ratingBadgePaint);
                ratingTextPaint.setColor(ColorUtils.setAlphaComponent(
                        (photoStatusBlend > 0.4f || colorPresence > 0.4f) ? 0xFF000000 : (dark ? 0xFF000000 : 0xFFFFFFFF),
                        Math.round(255.0f * rAlpha)));
                final float rtw = ratingTextPaint.measureText(ratingLabel);
                final float rtBaseY = -(ratingTextPaint.descent() + ratingTextPaint.ascent()) * 0.5f;
                canvas.drawText(ratingLabel, rmx - rtw * 0.5f, rtBaseY, ratingTextPaint);
                ratingBadgeVisible = true;
            }
            canvas.drawText(statusLine, 0, statusLine.length(), sx, baseY, statusPaint);
            statusPaint.clearShadowLayer();
            if (when) {
                final float cx0 = sx + statusW + AndroidUtilities.dpf2(7.0f);
                final float ch = AndroidUtilities.dpf2(24.0f);
                whenChipRect.set(cx0, -ch * 0.5f, cx0 + chipW, ch * 0.5f);
                whenChipPaint.setColor(ColorUtils.blendARGB(dark ? 0x33FFFFFF : 0x1A000000, 0x33FFFFFF, colorPresence));
                whenChipPaint.setAlpha((int) (Color.alpha(whenChipPaint.getColor()) * collapseModel.pillsAlpha));
                canvas.drawRoundRect(whenChipRect, ch * 0.5f, ch * 0.5f, whenChipPaint);
                final int oldColor = statusPaint.getColor();
                statusPaint.setColor(ColorUtils.blendARGB(dark ? Color.WHITE : Color.BLACK, Color.WHITE, colorPresence));
                statusPaint.setAlpha((int) (255 * collapseModel.pillsAlpha));
                canvas.drawText(whenText, cx0 + AndroidUtilities.dpf2(8.0f), baseY, statusPaint);
                statusPaint.setColor(oldColor);
                statusPaint.setAlpha(255);
                whenChipVisible = true;
            }
            canvas.restoreToCount(save);
            if (ratingBadgeVisible) {
                final float pad = AndroidUtilities.dpf2(6.0f);
                ratingBadgeRect.set(
                        drawStatusCx + rowStartX * statusScale - pad,
                        statusCy - (rh * 0.5f) * statusScale - pad,
                        drawStatusCx + (rowStartX + ratingW) * statusScale + pad,
                        statusCy + (rh * 0.5f) * statusScale + pad);
            }
            if (when) {
                // Map the chip back to view coordinates for hit testing.
                final float scale = statusScale;
                whenChipRect.set(statusCx + (sx + statusW + AndroidUtilities.dpf2(7.0f)) * scale,
                        statusCy - AndroidUtilities.dpf2(12.0f) * scale,
                        statusCx + (sx + statusW + AndroidUtilities.dpf2(7.0f) + chipW) * scale,
                        statusCy + AndroidUtilities.dpf2(12.0f) * scale);
            }
        }

        private boolean isTouchInsideAvatar(float x, float y) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final float density = AndroidUtilities.density;
            if (photoModel != null && a.expandProgress > 0.5f) {
                final IosgramProfileV2Model.Frame rect = photoModel.photoRect;
                return x >= rect.x * density && x <= rect.maxX() * density
                        && y >= rect.y * density && y <= rect.maxY() * density;
            }
            if (collapseModel == null || collapseModel.suction > 0.5) return false;
            final float cx = (float) (collapseModel.avatarCenter.x * density);
            final float cy = (float) (collapseModel.avatarCenter.y * density);
            final float r = (float) (collapseModel.avatarRadius * density) + AndroidUtilities.dp(4.0f);
            final float dx = x - cx, dy = y - cy;
            return dx * dx + dy * dy <= r * r;
        }

        private boolean isTouchInsideSharedMedia(float y) {
            return IosgramProfileV2Activity.this.sharedMediaLayout != null
                    && y >= IosgramProfileV2Activity.this.sharedMediaLayout.getY();
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final int masked = event.getActionMasked();
            if (masked == MotionEvent.ACTION_DOWN) {
                touchDown = true;
                pendingExpandTarget = expandSpring.running ? (float) expandSpring.target : Float.NaN;
                if (!scroller.isFinished()) scroller.abortAnimation();
                flinging = false;
                stretchSpring.set(a.scrollOffsetY / AndroidUtilities.density);
                expandSpringSync = false;
                lastTouchX = downTouchX = event.getX();
                lastTouchY = downTouchY = event.getY();
                draggingScroll = false;
                draggingAvatarPager = false;
                expandDragActive = false;
                expandDragStart = a.expandProgress;
                expandDragDyDp = 0.0f;
                expandSpring.set(a.expandProgress);
                photoPull = null;
                pullTranslationDp = 0.0;
                if (downEvent != null) downEvent.recycle();
                downEvent = MotionEvent.obtain(event);
                tapCandidateOnAvatar = isTouchInsideAvatar(downTouchX, downTouchY)
                        && (a.giftOrbits == null || !a.giftOrbits.hitTest(downTouchX, downTouchY));
                tapCandidateOnWhen = whenChipVisible && whenChipRect.contains(downTouchX, downTouchY);
                tapCandidateOnRating = ratingBadgeVisible && ratingBadgeRect.contains(downTouchX, downTouchY);
            } else if (tapCandidateOnRating) {
                if (masked == MotionEvent.ACTION_MOVE
                        && Math.hypot(event.getX() - downTouchX, event.getY() - downTouchY) > touchSlop) {
                    tapCandidateOnRating = false;
                } else if (masked == MotionEvent.ACTION_CANCEL) {
                    tapCandidateOnRating = false;
                } else if (masked == MotionEvent.ACTION_UP) {
                    tapCandidateOnRating = false;
                    if (!draggingScroll && ratingBadgeVisible && ratingBadgeRect.contains(event.getX(), event.getY())) {
                        tapCandidateOnAvatar = false;
                        super.dispatchTouchEvent(event);
                        if (downEvent != null) { downEvent.recycle(); downEvent = null; }
                        settleExpandAndStretchIfIdle(true);
                        if (a.getContext() != null && a.userInfo != null) {
                            org.telegram.ui.ProfileActivity.showStarRatingBottomSheet(
                                    a.getContext(), a.currentAccount, a.dialogId, a.userInfo, a.resourceProvider);
                        }
                        return true;
                    }
                }
            } else if (tapCandidateOnWhen) {
                if (masked == MotionEvent.ACTION_MOVE
                        && Math.hypot(event.getX() - downTouchX, event.getY() - downTouchY) > touchSlop) {
                    tapCandidateOnWhen = false;
                } else if (masked == MotionEvent.ACTION_CANCEL) {
                    tapCandidateOnWhen = false;
                } else if (masked == MotionEvent.ACTION_UP) {
                    tapCandidateOnWhen = false;
                    if (!draggingScroll && whenChipVisible && whenChipRect.contains(event.getX(), event.getY())) {
                        tapCandidateOnAvatar = false;
                        super.dispatchTouchEvent(event);
                        if (downEvent != null) { downEvent.recycle(); downEvent = null; }
                        settleExpandAndStretchIfIdle(true);
                        onWhenChipTapped();
                        return true;
                    }
                }
            }
            final boolean handled = super.dispatchTouchEvent(event);
            if (masked == MotionEvent.ACTION_UP || masked == MotionEvent.ACTION_CANCEL) {
                if (downEvent != null) { downEvent.recycle(); downEvent = null; }
                settleExpandAndStretchIfIdle(true);
            }
            return handled;
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent event) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final int action = event.getActionMasked();
            final float x = event.getX(), y = event.getY();
            if (y <= pinnedHeaderBottomY && (isInsideVisibleView(a.backNavBtn, x, y)
                    || isInsideVisibleView(a.editNavBtn, x, y) || isInsideVisibleView(a.moreNavBtn, x, y)
                    || isInsideVisibleView(a.storyNavBtn, x, y)
                    || (a.searchNavShown && isInsideVisibleView(a.searchNavBtn, x, y)))) {
                return false;
            }
            if (action == MotionEvent.ACTION_DOWN && a.giftOrbits != null && !isTouchInsideSharedMedia(y)
                    && a.giftOrbits.hitTest(x, y)) {
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE && !isTouchInsideSharedMedia(downTouchY)) {
                final float dx = x - downTouchX, dy = y - downTouchY;
                if (a.expandProgress > 0.55f && isTouchInsideAvatar(downTouchX, downTouchY)
                        && a.expandedPhotos.size() > 1
                        && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.15f) {
                    draggingAvatarPager = true;
                    tapCandidateOnAvatar = false;
                    avatarSlideDir = 0;
                    a.prefetchAdjacentPhotos();
                    lastTouchX = x;
                    lastTouchY = y;
                    final android.view.ViewParent parent = getParent();
                    if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                    initOrTrackVelocity(event);
                    return true;
                }
                if (a.giftOrbits != null && a.giftOrbits.isInteractive() && downEvent != null
                        && !isInsideVisibleView(a.capsulesRow, downTouchX, downTouchY)
                        && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.3f) {
                    if (a.giftOrbits.beginSpin(downEvent, fillOrbitEnvironment(0.0))) {
                        tapCandidateOnAvatar = false;
                        return true;
                    }
                }
                if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx) * 1.15f) {
                    draggingScroll = true;
                    expandDragActive = false;
                    expandDragStart = a.expandProgress;
                    expandDragDyDp = 0.0f;
                    expandSpring.set(a.expandProgress);
                    expandSpringSync = false;
                    tapCandidateOnAvatar = false;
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
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final float x = event.getX(), y = event.getY();
            final int action = event.getActionMasked();
            if (a.giftOrbits != null && (a.giftOrbits.hasTouch()
                    || (action == MotionEvent.ACTION_DOWN && a.giftOrbits.hitTest(x, y)))) {
                if (a.giftOrbits.onTouchEvent(event, fillOrbitEnvironment(0.0))) {
                    tapCandidateOnAvatar = false;
                    return true;
                }
            }
            initOrTrackVelocity(event);
            if (action == MotionEvent.ACTION_DOWN) {
                lastTouchX = x;
                lastTouchY = y;
                return true;
            }
            if (draggingAvatarPager) {
                if (action == MotionEvent.ACTION_MOVE) {
                    float rawDx = x - downTouchX;
                    if ((rawDx > 0.0f && a.expandedPhotoIndex == 0)
                            || (rawDx < 0.0f && a.expandedPhotoIndex + 1 >= a.expandedPhotos.size())) {
                        rawDx *= 0.25f;
                    }
                    avatarSlideOffsetPx = rawDx;
                    avatarSlideDir = 0;
                    lastTouchX = x;
                    lastTouchY = y;
                    postInvalidateOnAnimation();
                    return true;
                }
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    draggingAvatarPager = false;
                    float vxDp = 0.0f;
                    if (velocityTracker != null) {
                        velocityTracker.computeCurrentVelocity(1000, maxFlingVel);
                        vxDp = velocityTracker.getXVelocity() / AndroidUtilities.density;
                    }
                    final float thresh = Math.max(AndroidUtilities.dpf2(48.0f), getWidth() * 0.20f);
                    if (action == MotionEvent.ACTION_UP && (avatarSlideOffsetPx < -thresh || vxDp < -520.0f)
                            && a.expandedPhotoIndex + 1 < a.expandedPhotos.size()) {
                        a.stepExpandedPhoto(+1, true);
                    } else if (action == MotionEvent.ACTION_UP && (avatarSlideOffsetPx > thresh || vxDp > 520.0f)
                            && a.expandedPhotoIndex > 0) {
                        a.stepExpandedPhoto(-1, true);
                    } else {
                        postInvalidateOnAnimation();
                    }
                    recycleVelocity();
                    return true;
                }
            }
            if (action == MotionEvent.ACTION_UP) {
                if (!draggingScroll && tapCandidateOnAvatar && isTouchInsideAvatar(x, y)) {
                    recycleVelocity();
                    a.onExpandedAvatarTappedAt(x, getWidth());
                    return true;
                }
                finishVerticalGesture();
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                expandDragActive = false;
                if (a.expandProgress > 0.0f && a.expandProgress < 1.0f) {
                    a.animateExpandTo(a.expandProgress < 0.5f ? 0.0f : 1.0f);
                }
                finishVerticalGesture();
                return true;
            }
            if (action != MotionEvent.ACTION_MOVE) return super.onTouchEvent(event);

            if (!draggingScroll && a.expandProgress > 0.55f && isTouchInsideAvatar(downTouchX, downTouchY)
                    && a.expandedPhotos.size() > 1
                    && Math.abs(x - downTouchX) > touchSlop && Math.abs(x - downTouchX) > Math.abs(y - downTouchY) * 1.15f) {
                draggingAvatarPager = true;
                tapCandidateOnAvatar = false;
                final android.view.ViewParent parent = getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                return true;
            }

            final float dy = lastTouchY - y;
            if (!draggingScroll && Math.abs(y - downTouchY) > touchSlop
                    && Math.abs(y - downTouchY) > Math.abs(x - downTouchX)) {
                draggingScroll = true;
                expandDragActive = false;
                expandDragStart = a.expandProgress;
                expandDragDyDp = 0.0f;
                tapCandidateOnAvatar = false;
                expandSpring.set(a.expandProgress);
                expandSpringSync = false;
            }
            if (draggingScroll) applyScrollDelta(dy);
            lastTouchX = x;
            lastTouchY = y;
            return true;
        }

        private void finishVerticalGesture() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final float density = AndroidUtilities.density;
            float fingerVelocityDp = 0.0f;
            if (velocityTracker != null) {
                velocityTracker.computeCurrentVelocity(1000, maxFlingVel);
                fingerVelocityDp = velocityTracker.getYVelocity() / density;
            }
            final boolean wasExpandDrag = expandDragActive;
            final float startExp = expandDragStart;
            expandDragActive = false;
            expandDragDyDp = 0.0f;
            if (a.expandProgress > 0.001f && a.expandProgress < 0.999f) {
                final boolean open;
                if (fingerVelocityDp > 360.0f) open = true;
                else if (fingerVelocityDp < -360.0f) open = false;
                else if (startExp < 0.5f) open = a.expandProgress >= 0.25f;
                else open = a.expandProgress >= 0.72f;
                pendingExpandTarget = Float.NaN;
                a.animateExpandTo(open ? 1.0f : 0.0f);
            } else if (!wasExpandDrag && draggingScroll && velocityTracker != null && a.expandProgress < 0.001f && a.scrollOffsetY >= 0.0f) {
                final float fling = -velocityTracker.getYVelocity();
                if (Math.abs(fling) > minFlingVel) {
                    startCoordinatedFling((int) fling);
                }
            }
            if (a.scrollOffsetY < -0.5f) {
                stretchSpring.set(a.scrollOffsetY / density);
                stretchSpring.animateTo(0.0);
                postInvalidateOnAnimation();
            }
            photoPull = null;
            pullTranslationDp = 0.0;
            draggingScroll = false;
            tapCandidateOnAvatar = false;
            recycleVelocity();
        }

        private void applyScrollDelta(float deltaPx) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (deltaPx == 0.0f) return;
            final float density = AndroidUtilities.density;
            final boolean photo = hasPhoto();

            // Phase 35: direct 1:1 tracking of expandProgress during drag (no mid-drag animateExpandTo / photoPull reset jitter).
            if (photo && (expandDragActive || a.expandProgress > 0.001f || (deltaPx < 0.0f && a.scrollOffsetY <= 0.5f))) {
                if (!expandDragActive) {
                    expandDragActive = true;
                    expandDragStart = a.expandProgress;
                    expandDragDyDp = 0.0f;
                    expandSpring.set(a.expandProgress);
                    expandSpringSync = false;
                }
                expandDragDyDp -= deltaPx / density;
                final float rangeDp = Math.max(180.0f, getWidth() / density * 0.60f);
                final float rawTarget = expandDragStart + expandDragDyDp / rangeDp;
                if (rawTarget <= 0.0f) {
                    final float prevExp = a.expandProgress;
                    a.expandProgress = 0.0f;
                    expandDragActive = false;
                    expandDragDyDp = 0.0f;
                    a.scrollOffsetY = 0.0f;
                    if (prevExp <= 0.001f && deltaPx > 0.0f) {
                        // Fall through smoothly into regular header/card scroll
                    } else {
                        if (getWidth() > 0 && getHeight() > 0) applyScrollLayout(getWidth(), getHeight());
                        else requestLayout();
                        postInvalidateOnAnimation();
                        return;
                    }
                } else if (rawTarget >= 1.0f) {
                    a.expandProgress = 1.0f;
                    final double overshootDp = (rawTarget - 1.0f) * rangeDp * 0.45;
                    a.scrollOffsetY = (float) (-IosgramProfileV2Model.pullResistance(overshootDp) * density);
                    if (getWidth() > 0 && getHeight() > 0) applyScrollLayout(getWidth(), getHeight());
                    else requestLayout();
                    postInvalidateOnAnimation();
                    return;
                } else {
                    a.expandProgress = rawTarget;
                    a.scrollOffsetY = 0.0f;
                    if (getWidth() > 0 && getHeight() > 0) applyScrollLayout(getWidth(), getHeight());
                    else requestLayout();
                    postInvalidateOnAnimation();
                    return;
                }
            }
            photoPull = null;
            pullTranslationDp = 0.0;
            if (a.scrollOffsetY < 0.0f && deltaPx > 0.0f) {
                final float consumed = Math.min(deltaPx, -a.scrollOffsetY);
                a.scrollOffsetY += consumed;
                deltaPx -= consumed;
                if (deltaPx <= 0.5f) {
                    if (getWidth() > 0 && getHeight() > 0) applyScrollLayout(getWidth(), getHeight());
                    else requestLayout();
                    postInvalidateOnAnimation();
                    return;
                }
            }
            if (deltaPx > 0.0f) {
                final float room = maxHeaderCardsScroll - a.scrollOffsetY;
                if (room > 0.0f) {
                    final float used = Math.min(deltaPx, room);
                    a.scrollOffsetY += used;
                    deltaPx -= used;
                    if (getWidth() > 0 && getHeight() > 0) applyScrollLayout(getWidth(), getHeight());
                    else requestLayout();
                    postInvalidateOnAnimation();
                }
                if (deltaPx <= 0.5f) return;
                RecyclerListView inner = a.getCurrentInnerMediaListView();
                if (inner != null) inner.scrollBy(0, Math.round(deltaPx));
                return;
            }
            RecyclerListView inner = a.getCurrentInnerMediaListView();
            if (inner != null && inner.canScrollVertically(-1)) {
                inner.scrollBy(0, Math.round(deltaPx));
            } else if (a.scrollOffsetY > 0.0f) {
                a.scrollOffsetY = Math.max(0.0f, a.scrollOffsetY + deltaPx);
                if (getWidth() > 0 && getHeight() > 0) applyScrollLayout(getWidth(), getHeight());
                else requestLayout();
                postInvalidateOnAnimation();
            }
        }

        void animateExpandToModel(float target) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final float safeTarget = (target > 0.5f && !hasPhoto()) ? 0.0f : target;
            if (safeTarget > 0.5f) {
                a.ensureExpandedPhotosLoaded();
                a.prefetchAdjacentPhotos();
            }
            pendingExpandTarget = Float.NaN;
            expandSpring.set(a.expandProgress);
            expandSpring.animateTo(safeTarget);
            expandSpringSync = true;
            if (reduceMotion()) {
                expandSpring.set(safeTarget);
                a.expandProgress = safeTarget;
            }
            requestLayout();
            postInvalidateOnAnimation();
        }

        private void startCoordinatedFling(int velocity) {
            scroller.forceFinished(true);
            lastScrollerY = 0;
            flinging = true;
            scroller.fling(0, 0, 0, velocity, 0, 0, -AndroidUtilities.dp(8000.0f), AndroidUtilities.dp(8000.0f));
            postInvalidateOnAnimation();
        }

        @Override
        public void computeScroll() {
            if (flinging && scroller.computeScrollOffset()) {
                final int y = scroller.getCurrY();
                final int delta = y - lastScrollerY;
                lastScrollerY = y;
                if (delta != 0) applyScrollDelta(delta);
                if (!scroller.isFinished()) postInvalidateOnAnimation();
                else flinging = false;
            }
        }

        void jumpScrollToPinnedMedia() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            scroller.forceFinished(true);
            flinging = false;
            a.scrollOffsetY = maxHeaderCardsScroll;
            requestLayout();
            invalidate();
        }

        void smoothScrollToPinnedMedia() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            scroller.forceFinished(true);
            lastScrollerY = 0;
            final int delta = Math.round(maxHeaderCardsScroll - a.scrollOffsetY);
            if (Math.abs(delta) > 1) {
                flinging = true;
                scroller.startScroll(0, 0, 0, delta, 320);
                postInvalidateOnAnimation();
            } else {
                flinging = false;
            }
        }

        void smoothScrollToTop() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            RecyclerListView inner = a.getCurrentInnerMediaListView();
            if (inner != null) inner.scrollToPosition(0);
            if (a.scrollOffsetY > 1.0f) {
                scroller.forceFinished(true);
                lastScrollerY = 0;
                flinging = true;
                scroller.startScroll(0, 0, 0, -Math.round(a.scrollOffsetY), 320);
                postInvalidateOnAnimation();
            }
        }

        @Override
        public void onNestedScrollAccepted(View child, View target, int axes, int type) {
            nestedHelper.onNestedScrollAccepted(child, target, axes, type);
            if (!scroller.isFinished()) scroller.abortAnimation();
            flinging = false;
            if (type == 0) {
                expandDragActive = false;
                expandDragStart = IosgramProfileV2Activity.this.expandProgress;
                expandDragDyDp = 0.0f;
                expandSpring.set(IosgramProfileV2Activity.this.expandProgress);
                expandSpringSync = false;
            }
        }

        @Override
        public void onStopNestedScroll(View target, int type) {
            nestedHelper.onStopNestedScroll(target, type);
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final float startExp = expandDragStart;
            if (type == 0) {
                expandDragActive = false;
                expandDragDyDp = 0.0f;
            }
            if (type == 0 && a.expandProgress > 0.001f && a.expandProgress < 0.999f) {
                final boolean open = startExp < 0.5f ? (a.expandProgress >= 0.25f) : (a.expandProgress >= 0.72f);
                pendingExpandTarget = Float.NaN;
                a.animateExpandTo(open ? 1.0f : 0.0f);
            }
            if (type == 0 && a.scrollOffsetY < -0.5f) {
                stretchSpring.set(a.scrollOffsetY / AndroidUtilities.density);
                stretchSpring.animateTo(0.0);
                postInvalidateOnAnimation();
            }
        }

        @Override
        public void onNestedPreScroll(View target, int dx, int dy, int[] consumed, int type) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (dy == 0 || dy <= 0) return;
            if (a.expandProgress > 0.001f) {
                if (type == 0) {
                    applyScrollDelta(dy);
                    consumed[1] = dy;
                }
                return;
            }
            final float room = maxHeaderCardsScroll - a.scrollOffsetY;
            if (room > 0.5f) {
                final int used = (int) Math.min(dy, Math.ceil(room));
                a.scrollOffsetY = Math.min(maxHeaderCardsScroll, a.scrollOffsetY + used);
                consumed[1] = used;
                if (getWidth() > 0 && getHeight() > 0) applyScrollLayout(getWidth(), getHeight());
                else requestLayout();
                postInvalidateOnAnimation();
            }
        }

        @Override
        public void onNestedScroll(View target, int dxConsumed, int dyConsumed, int dxUnconsumed, int dyUnconsumed,
                                   int type, int[] consumed) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (dyUnconsumed < 0) {
                if (a.scrollOffsetY > 0.0f) {
                    final float used = Math.max(dyUnconsumed, -a.scrollOffsetY);
                    a.scrollOffsetY = Math.max(0.0f, a.scrollOffsetY + used);
                    consumed[1] = Math.round(used);
                    if (getWidth() > 0 && getHeight() > 0) applyScrollLayout(getWidth(), getHeight());
                    else requestLayout();
                    postInvalidateOnAnimation();
                    return;
                }
                if (type == 0 && hasPhoto()) {
                    applyScrollDelta(dyUnconsumed);
                    consumed[1] = dyUnconsumed;
                }
            }
        }

        @Override
        public void onNestedScroll(View target, int dxConsumed, int dyConsumed, int dxUnconsumed, int dyUnconsumed, int type) {
            onNestedScroll(target, dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, type, new int[2]);
        }

        @Override
        public boolean onNestedPreFling(View target, float velocityX, float velocityY) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (velocityY <= 0.0f || a.scrollOffsetY >= maxHeaderCardsScroll - 1.0f) return false;
            startCoordinatedFling((int) velocityY);
            return true;
        }

        @Override
        public int getNestedScrollAxes() {
            return nestedHelper.getNestedScrollAxes();
        }

        private boolean isInsideVisibleView(View view, float x, float y) {
            if (view == null || view.getVisibility() != VISIBLE) return false;
            final float vx = view.getX();
            final float vy = view.getY();
            return x >= vx && x <= vx + view.getWidth() && y >= vy && y <= vy + view.getHeight();
        }

        private void initOrTrackVelocity(MotionEvent event) {
            if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
            velocityTracker.addMovement(event);
        }

        private void recycleVelocity() {
            if (velocityTracker != null) {
                velocityTracker.recycle();
                velocityTracker = null;
            }
        }
    }
}
