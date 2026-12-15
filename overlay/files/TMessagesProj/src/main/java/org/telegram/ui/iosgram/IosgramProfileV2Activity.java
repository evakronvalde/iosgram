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
import org.telegram.messenger.FileLoader;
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
import org.telegram.ui.ChatRightsEditActivity;
import org.telegram.ui.Components.UndoView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.QRCodeBottomSheet;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ShareAlert;
import org.telegram.ui.Components.SharedMediaLayout;
import org.telegram.ui.Components.blur3.drawable.GlassRim;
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
import org.telegram.ui.ios.IosColorTokens;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosConfig;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosListIcons;
import org.telegram.ui.ios.tabbar.IosTabBarMetrics;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

public class IosgramProfileV2Activity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate, SharedMediaLayout.Delegate, SharedMediaLayout.ProfileSharedMediaHost, MainTabsActivity.TabFragmentDelegate {
    private static final Pattern ENTITY_PATTERN = Pattern.compile("(@[A-Za-z0-9_]{3,32}|#[\\p{L}0-9_]{2,64}|https?://[^\\s<>\"']+)");
    public static final String EXTRA_FORCE_PROFILE_V1 = "force_profile_v1";
    /** The wallet capsule shows TON from 0.1 TON up (nanograms). */
    private static final long TON_CAPSULE_MIN_NANOGRAMS = 100_000_000L;
    private IosgramProfileV2Views.ActionButtonsRowView actionButtonsRow;
    private final AvatarDrawable avatarDrawable;
    private ImageReceiver avatarReceiver;
    private IosgramProfileV2Views.GlassNavButton backNavBtn;
    private IosgramProfileV2Effects.HeaderBackdropView backdropView;
    private IosgramProfileV2Views.BalanceCapsuleView balanceCapsuleView;
    private LinearLayout capsulesRow;
    private LinearLayout cardsStack;
    private long chatId;
    private TLRPC.ChatFull chatInfo;
    private TLRPC.Chat currentChat;
    private TLRPC.User currentUser;
    private long dialogId;
    private IosgramProfileV2Views.GlassNavButton editNavBtn;
    private ValueAnimator expandAnimator;
    private boolean expandPhotoInitially;
    private float expandProgress;
    private ImageReceiver fullPhotoReceiver;
    private IosgramProfileV2Effects.GiftOrbitsController giftOrbits;
    /** Strictly visual ordinary (non-NFT) floating gifts shown only when the profile has zero pinned NFTs. */
    private IosgramProfileV2DecorativeGifts.DecorativeGiftsController decorativeGifts;
    private long giftsLoadStartedMs;
    private long sampledPhotoId;
    private boolean sampledColorsDark;
    private long samplingPhotoId;
    private boolean hasExplicitProfileColor;
    private int collectibleStatusTextColor;
    private long lastBoundAvatarPhotoId = Long.MIN_VALUE;
    private boolean lastBoundAvatarHasVideo;
    private boolean destroyed;
    private boolean hasMainTabs;
    private int lastCardsStateHash;
    private IosgramProfileV2Views.GlassNavButton moreNavBtn;
    /** 33f #1: own profile — [postStory, «Изменить»]; others — «🔍» shown with hysteresis once the header collapses */
    private IosgramProfileV2Views.GlassNavButton storyNavBtn;
    private IosgramProfileV2Views.GlassNavButton searchNavBtn;
    private boolean searchNavShown;
    private IosgramProfileV2Views.MusicIslandCapsuleView musicIslandView;
    private boolean myProfile;
    private boolean openCommonChats;
    private boolean openGifts;
    private StarsController.GiftsList profileGiftsList;
    private ProfileV2RootView rootView;
    private boolean sampledAvatarOnce;
    private final int[] sampledColors;
    private MessagesController.SavedMusicList savedMusicList;
    /** Peer-info member list (groups and channels): selection mode plus the moderation sheet live here. */
    private View membersList;
    /** Host-contract state SharedMediaLayout reads back from the page. */
    private boolean savedProfile;
    private boolean openGiftsUpgradable;
    private org.telegram.ui.Components.UndoView undoView;
    private boolean memberSelectMode;
    private final ArrayList<Long> selectedMemberIds = new ArrayList<>();
    private float scrollOffsetY;
    private SharedMediaLayout sharedMediaLayout;
    private SharedMediaLayout.SharedMediaPreloader sharedMediaPreloader;
    private final ArrayList<Integer> sortedUsers;
    private long topicId;
    private long userId;
    private TLRPC.UserFull userInfo;




    // ---- SharedMediaLayout.ProfileSharedMediaHost: the iOS page is a first-class shared-media host ----
    // getTopicId(), getDialogId(), getChatInfo() and scrollToSharedMedia() already exist on the page and
    // satisfy the contract; only the members it has no equivalent for are implemented here.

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

    /** ProfileActivity parity: a bottom-anchored undo banner the shared-media cells show after an action. */
    @Override
    public org.telegram.ui.Components.UndoView getUndoView() {
        if (this.undoView == null && getParentActivity() != null && this.rootView != null) {
            this.undoView = new org.telegram.ui.Components.UndoView(getParentActivity(), null, false, this.resourceProvider);
            this.rootView.addView(this.undoView, LayoutHelper.createFrame(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                android.view.Gravity.BOTTOM | android.view.Gravity.LEFT, 8, 0, 8, 8));
        }
        return this.undoView;
    }

    @Override
    public void prepareBlurBitmap() {
        // ProfileActivity parity: the shared-media cells blur the page behind them; the iOS root view is the source.
        if (this.rootView == null) {
            return;
        }
        this.rootView.invalidate();
    }

    @Override
    public void onGiftsOrderChanged() {
        this.profileGiftsList = StarsController.getInstance(this.currentAccount).getProfileGiftsList(this.dialogId);
        if (this.giftOrbits != null) {
            this.giftOrbits.invalidatePositions();
        }
        syncOrbitGiftsAndDecor();
        if (this.rootView != null) {
            this.rootView.invalidate();
        }
    }

    public RecyclerListView getListView() {
        return null;
    }


    public boolean isFragmentOpened() {
        return true;
    }

    /**
     * ProfileActivity.onMemberClick parity: a tap opens that member's profile, a long press opens the moderation
     * sheet (message / tag / admin rights / permissions / remove), and selection mode toggles the member.
     */
    public boolean onMemberClick(TLRPC.ChatParticipant participant, boolean isLong, boolean resultOnly, View view) {
        if (participant == null || getParentActivity() == null) {
            return false;
        }
        if (this.memberSelectMode && !isLong) {
            toggleSelectedMember(participant.user_id);
            return true;
        }
        final TLRPC.Chat chat = this.currentChat != null ? this.currentChat : getMessagesController().getChat(this.chatId);
        if (chat == null) {
            return false;
        }
        final TLRPC.User user = getMessagesController().getUser(participant.user_id);
        if (user == null) {
            return false;
        }
        final boolean self = participant.user_id == getUserConfig().getClientUserId();
        final boolean isChannel = ChatObject.isChannel(chat);
        final TLRPC.ChannelParticipant channelParticipant = isChannel
            ? (((TLRPC.TL_chatChannelParticipant) participant).channelParticipant) : null;
        final String rank = isChannel ? channelParticipant.rank : participant.rank;
        final boolean isAdmin = isChannel
            ? (channelParticipant instanceof TLRPC.TL_channelParticipantCreator || channelParticipant instanceof TLRPC.TL_channelParticipantAdmin)
            : (participant instanceof TLRPC.TL_chatParticipantAdmin || participant instanceof TLRPC.TL_chatParticipantCreator);
        final boolean isOwner = isChannel
            ? channelParticipant instanceof TLRPC.TL_channelParticipantCreator
            : participant instanceof TLRPC.TL_chatParticipantCreator;
        boolean canEditAdmin = isChannel ? ChatObject.canAddAdmins(chat) : chat.creator;
        boolean canRestrict = isChannel ? ChatObject.canBlockUsers(chat) : chat.creator;
        boolean allowKick = canRestrict;
        if (isChannel) {
            if (channelParticipant instanceof TLRPC.TL_channelParticipantCreator
                    || (channelParticipant instanceof TLRPC.TL_channelParticipantAdmin && !channelParticipant.can_edit)) {
                canEditAdmin = false;
                allowKick = false;
                canRestrict = false;
            }
            if (chat.gigagroup) {
                canRestrict = false;
            }
        }
        final boolean editingAdmin = isChannel
            ? channelParticipant instanceof TLRPC.TL_channelParticipantAdmin
            : participant instanceof TLRPC.TL_chatParticipantAdmin;
        if (self) {
            canEditAdmin = false;
            allowKick = false;
            canRestrict = false;
        }
        final boolean result = canEditAdmin || canRestrict || allowKick || !self;
        if (resultOnly) {
            return result;
        }
        if (!isLong) {
            if (self) {
                return false;
            }
            Bundle args = new Bundle();
            args.putLong("user_id", participant.user_id);
            args.putBoolean("preload_messages", true);
            presentFragment(new IosgramProfileV2Activity(args));
            return true;
        }
        // ItemOptions needs a scrim to anchor the sheet on.
        final View scrimView = view != null ? view : getFragmentView();
        if (scrimView == null) {
            return false;
        }
        Drawable bg = null;
        if (view != null && view.getParent() instanceof RecyclerListView) {
            bg = ((RecyclerListView) view.getParent()).getClipBackground(view);
        }
        final TLRPC.TL_chatAdminRights adminRights = isChannel ? channelParticipant.admin_rights : null;
        final TLRPC.TL_chatBannedRights bannedRights = isChannel ? channelParticipant.banned_rights : null;
        ItemOptions.makeOptions(this, scrimView)
            .setScrimViewBackground(bg)
            .setLongPressSelectionEnabled(false)
            .addIf(!self, R.drawable.ios_chat_context_menu_message, LocaleController.getString(R.string.SendMessage), () -> {
                presentFragment(ChatActivity.of(participant.user_id));
            })
            .addIf(canEditAdmin, R.drawable.ios_item_list_icons_admin,
                editingAdmin ? LocaleController.getString(R.string.EditAdminRights) : LocaleController.getString(R.string.SetAsAdmin), () -> {
                    presentFragment(new ChatRightsEditActivity(participant.user_id, chat.id, adminRights,
                        chat.default_banned_rights, bannedRights, rank, 0, true, false, null));
                })
            .addIf(canRestrict, R.drawable.ios_item_list_icons_key, LocaleController.getString(R.string.ChangePermissions), () -> {
                presentFragment(new ChatRightsEditActivity(participant.user_id, chat.id, adminRights,
                    chat.default_banned_rights, bannedRights, rank, 1, true, false, null));
            })
            .addIf(allowKick, R.drawable.ios_chat_context_menu_remove, LocaleController.getString(R.string.KickFromGroup), true, () -> {
                removeMember(participant, user);
            })
            .setMinWidth(190)
            .show();
        return true;
    }

    public boolean onMemberClick(TLRPC.ChatParticipant participant, boolean isLong, boolean resultOnly) {
        return onMemberClick(participant, isLong, resultOnly, null);
    }

    public boolean onMemberClick(TLRPC.ChatParticipant participant, boolean isLong, View view) {
        return onMemberClick(participant, isLong, false, view);
    }

    /** ProfileActivity.kickUser: optimistic removal, a bulletin, and an animated list refresh. */
    private void removeMember(TLRPC.ChatParticipant participant, TLRPC.User user) {
        getMessagesController().deleteParticipantFromChat(this.chatId, user);
        if (this.currentChat != null && user != null && BulletinFactory.canShowBulletin(this)) {
            BulletinFactory.createRemoveFromChatBulletin(this, user, this.currentChat.title).show();
        }
        if (this.chatInfo != null && this.chatInfo.participants != null && this.chatInfo.participants.participants != null) {
            this.chatInfo.participants.participants.remove(participant);
        }
        if (this.membersList != null) {
            this.membersList.invalidate();
        }
    }

    private void toggleSelectedMember(long userId) {
        if (userId == 0) {
            return;
        }
        if (!this.selectedMemberIds.contains(userId)) {
            this.selectedMemberIds.add(userId);
        } else {
            this.selectedMemberIds.remove(userId);
        }
        if (this.membersList != null) {
            this.membersList.invalidate();
        }
    }

    /**
     * Phase 23: Profile v2 now owns every shared-media host. SharedMediaLayout talks to the page through
     * SharedMediaLayout.ProfileSharedMediaHost instead of requiring a ProfileActivity, so «open_gifts»
     * (gift sheets, t.me/…?gifts, «посмотреть в профиле») and forum topics stay on the iOS layout. Only the
     * screens the V2 page genuinely has no equivalent for still fall back to the classic profile.
     */
    public static boolean shouldIntercept(ProfileActivity profileActivity) {
        Bundle arguments;
        if (profileActivity == null || !IosConfig.profileV2() || (arguments = profileActivity.getArguments()) == null
                || arguments.getBoolean(EXTRA_FORCE_PROFILE_V1, false)
                || arguments.getBoolean("saved", false)
                || arguments.getBoolean("similar", false)
                || arguments.getLong("ban_chat_id", 0L) != 0
                || arguments.getInt("report_reaction_message_id", 0) != 0) {
            return false;
        }
        return (arguments.getLong("user_id", 0L) == 0 && arguments.getLong("chat_id", 0L) == 0
                && arguments.getLong("dialog_id", 0L) == 0 && !arguments.getBoolean("my_profile", false)) ? false : true;
    }

    public static IosgramProfileV2Activity fromProfileActivity(ProfileActivity profileActivity) {
        Bundle arguments = profileActivity.getArguments();
        return new IosgramProfileV2Activity(arguments != null ? new Bundle(arguments) : new Bundle());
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

    public TLRPC.ChatFull getChatInfo() {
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
            TLRPC.User user = getMessagesController().getUser(Long.valueOf(this.userId));
            this.currentUser = user;
            if (user == null && this.myProfile) {
                TLRPC.User currentUser = getUserConfig().getCurrentUser();
                this.currentUser = currentUser;
                if (currentUser != null) {
                    getMessagesController().putUser(this.currentUser, true);
                }
            }
            if (this.currentUser == null) {
                TLRPC.User userSync = getMessagesStorage().getUserSync(this.userId);
                this.currentUser = userSync;
                if (userSync != null) {
                    getMessagesController().putUser(this.currentUser, true);
                }
            }
            if (this.currentUser == null) {
                this.sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
                return false;
            }
            this.userInfo = getMessagesController().getUserFull(this.userId);
            getMessagesController().loadFullUser(this.currentUser, this.classGuid, true);
        } else {
            long j2 = this.chatId;
            if (j2 != 0) {
                this.dialogId = -j2;
                TLRPC.Chat chat = getMessagesController().getChat(Long.valueOf(this.chatId));
                this.currentChat = chat;
                if (chat == null) {
                    TLRPC.Chat chatSync = getMessagesStorage().getChatSync(this.chatId);
                    this.currentChat = chatSync;
                    if (chatSync != null) {
                        getMessagesController().putChat(this.currentChat, true);
                    }
                }
                if (this.currentChat == null) {
                    this.sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
                    return false;
                }
                this.chatInfo = getMessagesController().getChatFull(this.chatId);
                getMessagesController().loadFullChat(this.chatId, this.classGuid, true);
            } else {
                this.sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
                return false;
            }
        }
        this.sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
        this.giftsLoadStartedMs = android.os.SystemClock.uptimeMillis();
        try {
            StarsController.GiftsList profileGiftsList = StarsController.getInstance(this.currentAccount).getProfileGiftsList(this.dialogId);
            this.profileGiftsList = profileGiftsList;
            if (profileGiftsList != null) {
                profileGiftsList.load();
            }
        } catch (Throwable unused) {
        }
        AndroidUtilities.runOnUIThread(() -> {
            if (!this.destroyed && this.rootView != null) {
                syncOrbitGiftsAndDecor();
            }
        }, 1400L);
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
        if (this.expandPhotoInitially) {
            this.expandProgress = 1.0f;
        }
        return true;
    }

    public void onFragmentDestroy() {
        this.destroyed = true;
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
        notificationCenter.removeObserver(this, NotificationCenter.starUserGiftsLoaded);
        notificationCenter.removeObserver(this, NotificationCenter.storiesUpdated);
        notificationCenter.removeObserver(this, NotificationCenter.didReceiveNewMessages);
        NotificationCenter globalInstance = NotificationCenter.getGlobalInstance();
        globalInstance.removeObserver(this, NotificationCenter.messagePlayingDidStart);
        globalInstance.removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        globalInstance.removeObserver(this, NotificationCenter.messagePlayingDidReset);
        globalInstance.removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        SharedMediaLayout.SharedMediaPreloader sharedMediaPreloader = this.sharedMediaPreloader;
        if (sharedMediaPreloader != null) {
            sharedMediaPreloader.onDestroy(this);
        }
        SharedMediaLayout sharedMediaLayout = this.sharedMediaLayout;
        if (sharedMediaLayout != null) {
            sharedMediaLayout.onDestroy();
        }
        IosgramProfileV2Effects.GiftOrbitsController giftOrbitsController = this.giftOrbits;
        if (giftOrbitsController != null) {
            giftOrbitsController.setPaused(true);
            giftOrbitsController.onDetached();
        }
        IosgramProfileV2DecorativeGifts.DecorativeGiftsController decor = this.decorativeGifts;
        if (decor != null) {
            decor.setPaused(true);
            decor.release();
        }
        ImageReceiver imageReceiver = this.avatarReceiver;
        if (imageReceiver != null) {
            imageReceiver.onDetachedFromWindow();
        }
        ImageReceiver imageReceiver2 = this.fullPhotoReceiver;
        if (imageReceiver2 != null) {
            imageReceiver2.onDetachedFromWindow();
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
        TLRPC.UserFull userFull;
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
            TLRPC.User user = getMessagesController().getUser(Long.valueOf(this.userId));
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
        IosgramProfileV2Effects.GiftOrbitsController giftOrbitsController = new IosgramProfileV2Effects.GiftOrbitsController(this.rootView);
        this.giftOrbits = giftOrbitsController;
        giftOrbitsController.setOnGiftClickListener(new IosgramProfileV2Effects.OnOrbitGiftClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda61
            @Override // org.telegram.ui.iosgram.IosgramProfileV2Effects.OnOrbitGiftClickListener
            public final void onGiftClick(TL_stars.SavedStarGift savedStarGift) {
                IosgramProfileV2Activity.this.lambda_createView_0(savedStarGift);
            }
        });
        this.decorativeGifts = new IosgramProfileV2DecorativeGifts.DecorativeGiftsController(this.rootView, this.dialogId);
        ImageReceiver imageReceiver = new ImageReceiver(this.rootView);
        this.avatarReceiver = imageReceiver;
        imageReceiver.setRoundRadius(AndroidUtilities.dp(60.0f));
        imageReceiver.setAllowStartAnimation(true);
        imageReceiver.setAutoRepeat(1);
        imageReceiver.setDelegate(new ImageReceiver.ImageReceiverDelegate() {
            @Override
            public void didSetImage(ImageReceiver receiver, boolean set, boolean thumb, boolean memCache) {
                if (set && !destroyed && IosConfig.profileV2PhotoColor() && !hasExplicitProfileColor) {
                    scheduleAvatarPaletteExtraction();
                }
            }
        });
        this.fullPhotoReceiver = new ImageReceiver(this.rootView);
        this.fullPhotoReceiver.setAllowStartAnimation(true);
        this.fullPhotoReceiver.setAutoRepeat(1);
        LinearLayout linearLayout = new LinearLayout(context);
        this.capsulesRow = linearLayout;
        linearLayout.setOrientation(0);
        this.capsulesRow.setGravity(17);
        this.capsulesRow.setClipChildren(false);
        this.capsulesRow.setClipToPadding(false);
        IosgramProfileV2Views.MusicIslandCapsuleView musicIslandCapsuleView = new IosgramProfileV2Views.MusicIslandCapsuleView(context);
        this.musicIslandView = musicIslandCapsuleView;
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
        this.capsulesRow.addView(this.balanceCapsuleView, LayoutHelper.createLinear(-2, 24, 8.0f, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP));
        this.rootView.addView(this.capsulesRow, LayoutHelper.createFrame(-1, 24, 48));
        IosgramProfileV2Views.ActionButtonsRowView actionButtonsRowView = new IosgramProfileV2Views.ActionButtonsRowView(context);
        this.actionButtonsRow = actionButtonsRowView;
        this.rootView.addView(actionButtonsRowView, LayoutHelper.createFrame(-1, 74, 48));
        LinearLayout linearLayout2 = new LinearLayout(context);
        this.cardsStack = linearLayout2;
        linearLayout2.setOrientation(1);
        this.cardsStack.setClipChildren(false);
        this.cardsStack.setClipToPadding(false);
        this.cardsStack.setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), AndroidUtilities.dp(20.0f));
        this.rootView.addView(this.cardsStack, LayoutHelper.createFrame(-1, -2, 48));
        if (!this.openCommonChats) {
            i = this.openGifts ? 14 : -1;
            long j = this.dialogId;
            SharedMediaLayout.SharedMediaPreloader sharedMediaPreloader = this.sharedMediaPreloader;
            userFull = this.userInfo;
            if (userFull != null) {
                i3 = userFull.common_chats_count;
            } else {
                i3 = 0;
            }
            SharedMediaLayout view = new SharedMediaLayout(context, j, sharedMediaPreloader, i3, this.sortedUsers, this.chatInfo, this.userInfo, i, -1, this, this, 1, this.resourceProvider) { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity.1
                public boolean addActionButtons() {
                    return false;
                }

                public boolean isSelf() {
                    return IosgramProfileV2Activity.this.myProfile;
                }

                protected boolean isStoriesView() {
                    return IosgramProfileV2Activity.this.myProfile;
                }

                protected void onSelectedTabChanged() {
                    IosgramProfileV2Activity.this.updateSelectedMediaTabText();
                }
            };
            this.sharedMediaLayout = view;
            this.rootView.addView(view, LayoutHelper.createFrame(-1, -1, 48));
            if (this.hasMainTabs || !this.myProfile) {
                i4 = 1;
            } else {
                i4 = 3;
            }
            IosgramProfileV2Views.GlassNavButton glassNavButton = new IosgramProfileV2Views.GlassNavButton(context, i4, null);
            this.backNavBtn = glassNavButton;
            glassNavButton.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda67
                @Override // android.view.View.OnClickListener
                public final void onClick(View view2) {
                    IosgramProfileV2Activity.this.lambda_createView_4(view2);
                }
            });
            if (this.hasMainTabs && !this.myProfile) {
                this.backNavBtn.setVisibility(8);
            }
            this.rootView.addView(this.backNavBtn, LayoutHelper.createFrame(-2, 44, 8388659));
            IosgramProfileV2Views.GlassNavButton glassNavButton2 = new IosgramProfileV2Views.GlassNavButton(context, 0, IosgramConfig.t("Изменить", "Edit"));
            this.editNavBtn = glassNavButton2;
            glassNavButton2.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda68
                @Override // android.view.View.OnClickListener
                public final void onClick(View view2) {
                    IosgramProfileV2Activity.this.lambda_createView_5(view2);
                }
            });
            this.rootView.addView(this.editNavBtn, LayoutHelper.createFrame(-2, 44, 8388661));
            IosgramProfileV2Views.GlassNavButton glassNavButton3 = new IosgramProfileV2Views.GlassNavButton(context, 2, null);
            this.moreNavBtn = glassNavButton3;
            glassNavButton3.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda69
                @Override // android.view.View.OnClickListener
                public final void onClick(View view2) {
                    IosgramProfileV2Activity.this.lambda_createView_6(view2);
                }
            });
            this.rootView.addView(this.moreNavBtn, LayoutHelper.createFrame(44, 44, 8388661));
            this.storyNavBtn = new IosgramProfileV2Views.GlassNavButton(context, IosgramProfileV2Views.GlassNavButton.ICON_STORY, null);
            this.storyNavBtn.setContentDescription(IosgramConfig.t("Опубликовать историю", "Post Story"));
            this.storyNavBtn.setOnClickListener(v -> this.openStoryRecorder());
            this.storyNavBtn.setVisibility(this.myProfile ? 0 : 8);
            this.rootView.addView(this.storyNavBtn, LayoutHelper.createFrame(44, 44, 8388661));
            this.searchNavBtn = new IosgramProfileV2Views.GlassNavButton(context, IosgramProfileV2Views.GlassNavButton.ICON_SEARCH, null);
            this.searchNavBtn.setContentDescription(IosgramConfig.t("Поиск", "Search"));
            this.searchNavBtn.setOnClickListener(v -> this.openChatSearch());
            this.searchNavBtn.setAlpha(0.0f);
            this.searchNavBtn.setVisibility(this.myProfile ? 8 : 0);
            this.rootView.addView(this.searchNavBtn, LayoutHelper.createFrame(44, 44, 8388661));
            refreshAll(true);
            return this.rootView;
        }
        i2 = 6;
        i = i2;
        long j2 = this.dialogId;
        SharedMediaLayout.SharedMediaPreloader sharedMediaPreloader2 = this.sharedMediaPreloader;
        userFull = this.userInfo;
        if (userFull != null) {
            i3 = userFull.common_chats_count;
        } else {
            i3 = 0;
        }
        SharedMediaLayout view2 = new SharedMediaLayout(context, j2, sharedMediaPreloader2, i3, this.sortedUsers, this.chatInfo, this.userInfo, i, -1, this, this, 1, this.resourceProvider) { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity.1
            public boolean addActionButtons() {
                return false;
            }

            public boolean isSelf() {
                return IosgramProfileV2Activity.this.myProfile;
            }

            protected boolean isStoriesView() {
                return IosgramProfileV2Activity.this.myProfile;
            }

            protected void onSelectedTabChanged() {
                IosgramProfileV2Activity.this.updateSelectedMediaTabText();
            }
        };
        this.sharedMediaLayout = view2;
        this.rootView.addView(view2, LayoutHelper.createFrame(-1, -1, 48));
        if (this.hasMainTabs) {
            i4 = 1;
        } else {
            i4 = 1;
        }
        IosgramProfileV2Views.GlassNavButton glassNavButton4 = new IosgramProfileV2Views.GlassNavButton(context, i4, null);
        this.backNavBtn = glassNavButton4;
        glassNavButton4.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda67
            @Override // android.view.View.OnClickListener
            public final void onClick(View view3) {
                IosgramProfileV2Activity.this.lambda_createView_4(view3);
            }
        });
        if (this.hasMainTabs) {
            this.backNavBtn.setVisibility(8);
        }
        this.rootView.addView(this.backNavBtn, LayoutHelper.createFrame(-2, 44, 8388659));
        IosgramProfileV2Views.GlassNavButton glassNavButton5 = new IosgramProfileV2Views.GlassNavButton(context, 0, IosgramConfig.t("Изменить", "Edit"));
        this.editNavBtn = glassNavButton5;
        glassNavButton5.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda68
            @Override // android.view.View.OnClickListener
            public final void onClick(View view3) {
                IosgramProfileV2Activity.this.lambda_createView_5(view3);
            }
        });
        this.rootView.addView(this.editNavBtn, LayoutHelper.createFrame(-2, 44, 8388661));
        IosgramProfileV2Views.GlassNavButton glassNavButton6 = new IosgramProfileV2Views.GlassNavButton(context, 2, null);
        this.moreNavBtn = glassNavButton6;
        glassNavButton6.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda69
            @Override // android.view.View.OnClickListener
            public final void onClick(View view3) {
                IosgramProfileV2Activity.this.lambda_createView_6(view3);
            }
        });
        this.rootView.addView(this.moreNavBtn, LayoutHelper.createFrame(44, 44, 8388661));
        this.storyNavBtn = new IosgramProfileV2Views.GlassNavButton(context, IosgramProfileV2Views.GlassNavButton.ICON_STORY, null);
        this.storyNavBtn.setContentDescription(IosgramConfig.t("Опубликовать историю", "Post Story"));
        this.storyNavBtn.setOnClickListener(v -> this.openStoryRecorder());
        this.storyNavBtn.setVisibility(this.myProfile ? 0 : 8);
        this.rootView.addView(this.storyNavBtn, LayoutHelper.createFrame(44, 44, 8388661));
        this.searchNavBtn = new IosgramProfileV2Views.GlassNavButton(context, IosgramProfileV2Views.GlassNavButton.ICON_SEARCH, null);
        this.searchNavBtn.setContentDescription(IosgramConfig.t("Поиск", "Search"));
        this.searchNavBtn.setOnClickListener(v -> this.openChatSearch());
        this.searchNavBtn.setAlpha(0.0f);
        this.searchNavBtn.setVisibility(this.myProfile ? 8 : 0);
        this.rootView.addView(this.searchNavBtn, LayoutHelper.createFrame(44, 44, 8388661));
        refreshAll(true);
        return this.rootView;
    }

        public void lambda_createView_0(TL_stars.SavedStarGift savedStarGift) {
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
            this.musicIslandView.invalidate();
        }
    }

        /**
         * ProfileWallet parity: the capsule opens the stars/TON balance page. Upstream ProfileActivity presents the
         * same StarsIntroActivity for both its starsRow and tonRow (the TON panel is selected inside the page from
         * StarsController.getTonInstance). The TON switch helper lives on that page's inner balance view rather
         * than on the fragment, so the capsule simply routes there.
         */
        public void lambda_createView_3(View view) {
            presentFragment(new StarsIntroActivity());
        }

        public void lambda_createView_4(View view) {
        if (this.expandProgress > 0.5f) {
            animateExpandTo(GlassRim.LIGHT_TOP);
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

    public void onPause() {
        IosgramProfileV2Effects.HeaderBackdropView backdrop = this.backdropView;
        if (backdrop != null) backdrop.setMusicClubActive(false);
        IosgramProfileV2Views.MusicIslandCapsuleView island = this.musicIslandView;
        if (island != null) island.setBeatTracking(false);
        if (this.giftOrbits != null) this.giftOrbits.setPaused(true);
        if (this.decorativeGifts != null) this.decorativeGifts.setPaused(true);
        if (this.avatarReceiver != null) this.avatarReceiver.stopAnimation();
        if (this.fullPhotoReceiver != null) this.fullPhotoReceiver.stopAnimation();
        super.onPause();
    }

    public void onResume() {
        super.onResume();
        SharedMediaLayout sharedMediaLayout = this.sharedMediaLayout;
        if (sharedMediaLayout != null) {
            sharedMediaLayout.updateAdapters();
        }
        // ProfileMusicIsland: the bars and the club light follow the decoded track's own PCM, no system audio session.
        IosgramProfileV2Views.MusicIslandCapsuleView island = this.musicIslandView;
        if (island != null) island.setBeatTracking(true);
        if (this.giftOrbits != null) this.giftOrbits.setPaused(false);
        if (this.decorativeGifts != null) this.decorativeGifts.setPaused(false);
        if (this.avatarReceiver != null) this.avatarReceiver.startAnimation();
        if (this.fullPhotoReceiver != null) this.fullPhotoReceiver.startAnimation();
        refreshAll(false);
    }

    private void refreshAll(boolean z) {
        if (this.rootView == null) {
            return;
        }
        if (this.userId != 0) {
            TLRPC.User user = getMessagesController().getUser(Long.valueOf(this.userId));
            if (user != null) {
                this.currentUser = user;
            }
            TLRPC.UserFull userFull = getMessagesController().getUserFull(this.userId);
            if (userFull != null) {
                this.userInfo = userFull;
            }
        } else if (this.chatId != 0) {
            TLRPC.Chat chat = getMessagesController().getChat(Long.valueOf(this.chatId));
            if (chat != null) {
                this.currentChat = chat;
            }
            TLRPC.ChatFull chatFull = getMessagesController().getChatFull(this.chatId);
            if (chatFull != null) {
                this.chatInfo = chatFull;
            }
        }
        bindAvatarAndBackdrop();
        bindCapsules();
        bindNavAndActionButtons();
        bindCardsIfNeeded(z);
        syncOrbitGiftsAndDecor();
        this.rootView.requestLayout();
        this.rootView.invalidate();
    }

    /** ProfileGiftOrbits.swift: orbits appear only on users, secret chats, My Profile, and broadcast channels. */
    private boolean shouldShowGiftOrbits() {
        if (this.savedProfile) {
            return false;
        }
        if (this.currentUser != null) {
            return !this.currentUser.bot;
        }
        if (this.currentChat != null) {
            return ChatObject.isChannelAndNotMegaGroup(this.currentChat);
        }
        return false;
    }

    private boolean isGiftsListSettled() {
        if (this.profileGiftsList != null && (!this.profileGiftsList.loading || this.profileGiftsList.endReached)) {
            return true;
        }
        return this.giftsLoadStartedMs > 0L && (android.os.SystemClock.uptimeMillis() - this.giftsLoadStartedMs) >= 1350L;
    }

    private void syncOrbitGiftsAndDecor() {
        final boolean orbitsAllowed = shouldShowGiftOrbits();
        final IosgramProfileV2Effects.GiftOrbitsController giftOrbitsController = this.giftOrbits;
        if (giftOrbitsController != null) {
            if (orbitsAllowed) {
                long wornGiftId = 0;
                if (this.currentUser != null && !getMessagesController().isSuspiciousPeer(this.currentUser.id) && this.currentUser.emoji_status instanceof TLRPC.TL_emojiStatusCollectible) {
                    wornGiftId = ((TLRPC.TL_emojiStatusCollectible) this.currentUser.emoji_status).collectible_id;
                } else if (this.currentChat != null && this.currentChat.emoji_status instanceof TLRPC.TL_emojiStatusCollectible) {
                    wornGiftId = ((TLRPC.TL_emojiStatusCollectible) this.currentChat.emoji_status).collectible_id;
                }
                giftOrbitsController.bindGifts(this.profileGiftsList, wornGiftId);
            } else {
                giftOrbitsController.bindGifts(null, 0);
            }
        }
        final boolean hasRealNft = giftOrbitsController != null && giftOrbitsController.hasGifts();
        final IosgramProfileV2DecorativeGifts.DecorativeGiftsController decor = this.decorativeGifts;
        if (decor != null) {
            if (hasRealNft) {
                // Real pinned collectible gifts always take exclusive precedence — never substitute.
                decor.hideImmediately();
            } else {
                decor.setEnabled(orbitsAllowed && IosConfig.profileV2DecorativeGifts() && isGiftsListSettled());
            }
        }
        if (this.backdropView != null) {
            final boolean decorOn = decor != null && decor.isActive();
            this.backdropView.setAmbientOrbits(!hasRealNft && !decorOn && isDiscoForced());
            if (isDiscoForced()) {
                this.backdropView.setMusicClubActive(true);
            }
        }
    }

    private long currentAvatarPhotoId() {
        if (this.currentUser != null && this.currentUser.photo != null) {
            return this.currentUser.photo.photo_id;
        }
        if (this.currentChat != null && this.currentChat.photo != null) {
            return this.currentChat.photo.photo_id;
        }
        return 0L;
    }

    private int resolvePageBackgroundColor() {
        final int themed = Theme.getColor(Theme.key_windowBackgroundGray);
        return themed != 0 ? (themed | 0xFF000000) : (Theme.isCurrentThemeDark() ? 0xFF000000 : 0xFFF2F2F7);
    }

    private ImageLocation resolveChatVideoAvatarLocation() {
        if (this.chatInfo == null || this.chatInfo.chat_photo == null
                || this.chatInfo.chat_photo.video_sizes == null || this.chatInfo.chat_photo.video_sizes.isEmpty()) {
            return null;
        }
        final TLRPC.VideoSize vs = FileLoader.getClosestVideoSizeWithSize(this.chatInfo.chat_photo.video_sizes, 1000);
        return vs != null ? ImageLocation.getForPhoto(vs, this.chatInfo.chat_photo) : null;
    }

    private void scheduleAvatarPaletteExtraction() {
        if (this.destroyed || this.hasExplicitProfileColor || !IosConfig.profileV2PhotoColor() || this.avatarReceiver == null) {
            return;
        }
        final long photoId = currentAvatarPhotoId();
        final boolean dark = Theme.isCurrentThemeDark();
        if (photoId == 0L) {
            this.sampledPhotoId = 0L;
            this.samplingPhotoId = 0L;
            return;
        }
        if ((this.sampledPhotoId == photoId && this.sampledColorsDark == dark) || this.samplingPhotoId == photoId) {
            return;
        }
        final Bitmap bmp = this.avatarReceiver.getBitmap();
        if (bmp == null || bmp.isRecycled()) {
            return;
        }
        final Bitmap sampleCopy;
        try {
            sampleCopy = Bitmap.createScaledBitmap(bmp, Math.min(32, Math.max(1, bmp.getWidth())), Math.min(32, Math.max(1, bmp.getHeight())), true);
        } catch (Throwable ignored) {
            return;
        }
        this.samplingPhotoId = photoId;
        Utilities.globalQueue.postRunnable(() -> {
            final int[] out = new int[2];
            final boolean ok;
            try {
                ok = IosgramProfileV2Effects.extractAvatarPalette(sampleCopy, dark, out);
            } finally {
                if (sampleCopy != bmp && !sampleCopy.isRecycled()) {
                    sampleCopy.recycle();
                }
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (this.destroyed) {
                    return;
                }
                if (this.samplingPhotoId == photoId) {
                    this.samplingPhotoId = 0L;
                }
                if (!ok || currentAvatarPhotoId() != photoId || Theme.isCurrentThemeDark() != dark) {
                    return;
                }
                this.sampledColors[0] = out[0];
                this.sampledColors[1] = out[1];
                this.sampledPhotoId = photoId;
                this.sampledColorsDark = dark;
                if (!this.hasExplicitProfileColor && IosConfig.profileV2PhotoColor() && this.backdropView != null) {
                    this.backdropView.setBackdropColors(true, out[0], out[1], resolvePageBackgroundColor());
                    if (this.rootView != null) {
                        this.rootView.requestLayout();
                        this.rootView.invalidate();
                    }
                }
            });
        });
    }

    private void bindAvatarAndBackdrop() {
        boolean hasColor = false;
        int bgColor2 = 0;
        int bgColor1 = 0;
        if (this.avatarReceiver == null || this.backdropView == null) {
            return;
        }
        final boolean dark = Theme.isCurrentThemeDark();
        final int pageBg = resolvePageBackgroundColor();
        final boolean allowVideo = LiteMode.isEnabled(LiteMode.FLAG_ANIMATED_EMOJI_CHAT);
        final long photoId = currentAvatarPhotoId();

        if (this.currentUser != null) {
            this.avatarDrawable.setInfo(this.currentAccount, this.currentUser);
            this.avatarReceiver.setRoundRadius(AndroidUtilities.dp(60.0f));
            final ImageLocation videoLoc = (allowVideo && this.currentUser.photo != null && this.currentUser.photo.has_video)
                ? ImageLocation.getForUserOrChat(this.currentAccount, this.currentUser, ImageLocation.TYPE_VIDEO_BIG)
                : null;
            final boolean hasVideo = videoLoc != null;
            if (this.lastBoundAvatarPhotoId != photoId || this.lastBoundAvatarHasVideo != hasVideo) {
                this.lastBoundAvatarPhotoId = photoId;
                this.lastBoundAvatarHasVideo = hasVideo;
                if (this.currentUser.photo != null && this.currentUser.photo.photo_big != null) {
                    final ImageLocation bigLoc = ImageLocation.getForUserOrChat(this.currentUser, ImageLocation.TYPE_BIG);
                    final ImageLocation smallLoc = ImageLocation.getForUserOrChat(this.currentUser, ImageLocation.TYPE_SMALL);
                    if (videoLoc != null) {
                        this.avatarReceiver.setImage(videoLoc, null, bigLoc, "320_320", this.avatarDrawable, 0L, null, this.currentUser, 0);
                        this.fullPhotoReceiver.setImage(videoLoc, null, bigLoc, null, this.avatarDrawable, 0L, null, this.currentUser, 0);
                    } else {
                        this.avatarReceiver.setImage(bigLoc, "320_320", smallLoc, "100_100", this.avatarDrawable, this.currentUser, 0);
                        this.fullPhotoReceiver.setImage(bigLoc, (String) null, smallLoc, "100_100", this.avatarDrawable, this.currentUser, 0);
                    }
                } else {
                    this.avatarReceiver.setForUserOrChat(this.currentUser, this.avatarDrawable, (Object) null, true, 0, false);
                    this.fullPhotoReceiver.clearImage();
                    this.sampledPhotoId = 0L;
                }
            }
        } else if (this.currentChat != null) {
            this.avatarDrawable.setInfo(this.currentAccount, this.currentChat);
            this.avatarReceiver.setRoundRadius(AndroidUtilities.dp(ChatObject.isForum(this.currentChat) ? 30.0f : 60.0f));
            final ImageLocation videoLoc = allowVideo ? resolveChatVideoAvatarLocation() : null;
            final boolean hasVideo = videoLoc != null;
            if (this.lastBoundAvatarPhotoId != photoId || this.lastBoundAvatarHasVideo != hasVideo) {
                this.lastBoundAvatarPhotoId = photoId;
                this.lastBoundAvatarHasVideo = hasVideo;
                if (this.currentChat.photo != null && this.currentChat.photo.photo_big != null) {
                    final ImageLocation bigLoc = ImageLocation.getForUserOrChat(this.currentChat, ImageLocation.TYPE_BIG);
                    final ImageLocation smallLoc = ImageLocation.getForUserOrChat(this.currentChat, ImageLocation.TYPE_SMALL);
                    if (videoLoc != null) {
                        this.avatarReceiver.setImage(videoLoc, null, bigLoc, "320_320", this.avatarDrawable, 0L, null, this.currentChat, 0);
                        this.fullPhotoReceiver.setImage(videoLoc, null, bigLoc, null, this.avatarDrawable, 0L, null, this.currentChat, 0);
                    } else {
                        this.avatarReceiver.setImage(bigLoc, "320_320", smallLoc, "100_100", this.avatarDrawable, this.currentChat, 0);
                        this.fullPhotoReceiver.setImage(bigLoc, (String) null, smallLoc, "100_100", this.avatarDrawable, this.currentChat, 0);
                    }
                } else {
                    this.avatarReceiver.setForUserOrChat(this.currentChat, this.avatarDrawable, (Object) null, true, 0, false);
                    this.fullPhotoReceiver.clearImage();
                    this.sampledPhotoId = 0L;
                }
            }
        }

        // Exact Telegram-iOS ProfileSnapshotAdapter.swift priority:
        // 1) Worn collectible emoji status (unless peer is suspicious) -> center/edge/pattern/text colours.
        //    (Pattern document may also come from starGiftAttributePattern on the collectible; emoji status carries it directly.)
        // 2) Explicit peer.profileColor -> secondary/main colours + background emoji.
        // 3) Optional avatar-photo extracted palette (when enabled and a profile photo is present).
        // 4) Standard native Telegram theme page background.
        long onlyProfileEmojiId = 0L;
        MessagesController.PeerColor peerColor = null;
        final TLRPC.EmojiStatus statusForPattern;
        if (this.currentUser != null) {
            statusForPattern = getMessagesController().isSuspiciousPeer(this.currentUser.id) ? null : this.currentUser.emoji_status;
            peerColor = MessagesController.PeerColor.fromCollectible(statusForPattern);
            if (peerColor == null) {
                final int profileColorId = UserObject.getProfileColorId(this.currentUser);
                final MessagesController.PeerColors peerColors = MessagesController.getInstance(this.currentAccount).profilePeerColors;
                if (peerColors != null && profileColorId >= 0) {
                    peerColor = peerColors.getColor(profileColorId);
                }
            }
            if (statusForPattern instanceof TLRPC.TL_emojiStatusCollectible) {
                onlyProfileEmojiId = ((TLRPC.TL_emojiStatusCollectible) statusForPattern).pattern_document_id;
            } else {
                onlyProfileEmojiId = UserObject.getOnlyProfileEmojiId(this.currentUser);
            }
        } else if (this.currentChat != null) {
            statusForPattern = this.currentChat.emoji_status;
            peerColor = MessagesController.PeerColor.fromCollectible(statusForPattern);
            if (peerColor == null) {
                final int profileColorId = ChatObject.getProfileColorId(this.currentChat);
                final MessagesController.PeerColors peerColors = MessagesController.getInstance(this.currentAccount).profilePeerColors;
                if (peerColors != null && profileColorId >= 0) {
                    peerColor = peerColors.getColor(profileColorId);
                }
            }
            if (statusForPattern instanceof TLRPC.TL_emojiStatusCollectible) {
                onlyProfileEmojiId = ((TLRPC.TL_emojiStatusCollectible) statusForPattern).pattern_document_id;
            } else {
                onlyProfileEmojiId = ChatObject.getOnlyProfileEmojiId(this.currentChat);
            }
        } else {
            statusForPattern = null;
        }

        final boolean collectiblePattern = statusForPattern instanceof TLRPC.TL_emojiStatusCollectible;
        int collectibleColor = 0;
        this.collectibleStatusTextColor = 0;
        if (peerColor != null) {
            bgColor2 = peerColor.getBgColor2(dark);
            bgColor1 = peerColor.getBgColor1(dark);
            hasColor = true;
            if (collectiblePattern) {
                collectibleColor = peerColor.patternColor != 0 ? peerColor.patternColor : bgColor2;
                this.collectibleStatusTextColor = peerColor.textColor;
            }
        }
        // Fallback: if a peer carries a pinned collectible with starGiftAttributePattern while emoji status lacked one
        if (!hasColor && this.profileGiftsList != null && this.profileGiftsList.gifts != null && photoId == 0L) {
            for (int i2 = 0; i2 < this.profileGiftsList.gifts.size(); i2++) {
                final TL_stars.SavedStarGift savedStarGift = this.profileGiftsList.gifts.get(i2);
                if (savedStarGift != null && savedStarGift.pinned_to_top && savedStarGift.gift instanceof TL_stars.TL_starGiftUnique && savedStarGift.gift.attributes != null) {
                    for (int i3 = 0; i3 < savedStarGift.gift.attributes.size(); i3++) {
                        final TL_stars.StarGiftAttribute attr = savedStarGift.gift.attributes.get(i3);
                        if (attr instanceof TL_stars.starGiftAttributePattern && ((TL_stars.starGiftAttributePattern) attr).document != null && onlyProfileEmojiId == 0L) {
                            onlyProfileEmojiId = ((TL_stars.starGiftAttributePattern) attr).document.id;
                        }
                    }
                    break;
                }
            }
        }

        this.hasExplicitProfileColor = hasColor;
        if (!hasColor && IosConfig.profileV2PhotoColor() && photoId != 0L) {
            if (this.sampledPhotoId == photoId && this.sampledColorsDark == dark) {
                bgColor2 = this.sampledColors[0];
                bgColor1 = this.sampledColors[1];
                hasColor = true;
            } else {
                scheduleAvatarPaletteExtraction();
            }
        }

        this.backdropView.setBackdropColors(hasColor, bgColor2, bgColor1, pageBg);
        this.backdropView.setPatternEmojiId(onlyProfileEmojiId);
        this.backdropView.setPatternSource(collectiblePattern, collectibleColor, actionButtonsVisible());
        this.backdropView.setMusicClubActive(isDiscoForced() || (this.musicIslandView != null && this.musicIslandView.isPlayingThisTrack()));
    }

    /** ProfileHeaderPatternView.Inputs.hasButtons: the taller collectible fade only when actions are shown. */
    private boolean actionButtonsVisible() {
        return this.actionButtonsRow != null && this.actionButtonsRow.getVisibility() == View.VISIBLE
            && this.actionButtonsRow.getChildCount() > 0;
    }

    private void bindCapsules() {
        if (this.capsulesRow == null || this.musicIslandView == null || this.balanceCapsuleView == null) {
            return;
        }
        final boolean zBindDocument;
        TLRPC.UserFull userFull = this.userInfo;
        if (userFull != null && userFull.saved_music != null) {
            zBindDocument = this.musicIslandView.bindDocument(this.userInfo.saved_music);
        } else {
            this.musicIslandView.bindDocument(null);
            zBindDocument = false;
        }
        this.musicIslandView.setVisibility(zBindDocument ? 0 : 8);
        boolean z = false;
        if (this.myProfile) {
            try {
                // ProfileWallet: the capsule leads with TON once the balance reaches 0.1 TON (1e8 nanograms),
                // and falls back to Stars; a tap opens the wallet card.
                StarsController tonController = StarsController.getTonInstance(this.currentAccount);
                TL_stars.StarsAmount ton = (tonController == null || !tonController.balanceAvailable())
                    ? null : tonController.getBalance();
                StarsController starsController = StarsController.getInstance(this.currentAccount);
                TL_stars.StarsAmount stars = (starsController == null || !starsController.balanceAvailable())
                    ? null : starsController.getBalance();
                if (ton != null && ton.amount >= TON_CAPSULE_MIN_NANOGRAMS) {
                    this.balanceCapsuleView.setBalanceLabel(
                        StarsIntroActivity.formatStarsAmount(ton, 0.85f, ' ') + " TON");
                    z = true;
                } else if (stars != null && stars.amount > 0) {
                    this.balanceCapsuleView.setBalanceLabel(
                        String.valueOf(StarsIntroActivity.formatStarsAmount(stars, 0.85f, ' ')));
                    z = true;
                } else {
                    this.balanceCapsuleView.setBalanceLabel(null);
                }
            } catch (Throwable unused) {
                this.balanceCapsuleView.setBalanceLabel(null);
            }
        } else {
            this.balanceCapsuleView.setBalanceLabel(null);
        }
        this.balanceCapsuleView.setVisibility(z ? 0 : 8);
        LinearLayout.LayoutParams layoutParams = (LinearLayout.LayoutParams) this.balanceCapsuleView.getLayoutParams();
        layoutParams.leftMargin = (zBindDocument && z) ? AndroidUtilities.dp(8.0f) : 0;
        this.capsulesRow.setVisibility((zBindDocument || z) ? 0 : 8);
        IosgramProfileV2Effects.HeaderBackdropView headerBackdropView = this.backdropView;
        if (headerBackdropView != null) {
            headerBackdropView.setMusicClubActive(isDiscoForced() || (zBindDocument && this.musicIslandView.isPlayingThisTrack()));
        }
    }

    private void bindNavAndActionButtons() {
        int i;
        String strT;
        String str;
        String str2;
        TLRPC.ChatFull chatFull;
        if (this.actionButtonsRow == null || this.editNavBtn == null || this.moreNavBtn == null) {
            return;
        }
        TLRPC.Chat chat = this.currentChat;
        boolean z = chat != null && ChatObject.canChangeChatInfo(chat);
        TLRPC.User user = this.currentUser;
        boolean z2 = (user == null || this.myProfile || !user.contact) ? false : true;
        if (this.myProfile || z) {
            this.editNavBtn.setVisibility(0);
            this.moreNavBtn.setVisibility(this.myProfile ? 8 : 0);
        } else {
            IosgramProfileV2Views.GlassNavButton glassNavButton = this.editNavBtn;
            if (z2) {
                glassNavButton.setVisibility(0);
                this.moreNavBtn.setVisibility(8);
            } else {
                glassNavButton.setVisibility(8);
                this.moreNavBtn.setVisibility(0);
            }
        }
        ArrayList arrayList = new ArrayList(5);
        if (getMessagesController().isDialogMuted(this.dialogId, this.topicId)) {
            i = R.drawable.ios_peer_info_buttonunmute;
            strT = IosgramConfig.t("вкл. звук", "unmute");
        } else {
            i = R.drawable.ios_peer_info_buttonmute;
            strT = IosgramConfig.t("звук", IosgramChatMenu.A_MUTE);
        }
        int i2 = i;
        String str3 = strT;
        if (this.myProfile) {
            arrayList.add(new IosgramProfileV2Views.ActionSpec(1, R.drawable.ios_peer_info_suggestavatar, IosgramConfig.t("фото", "set photo"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda35
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_7();
                }
            }, null));
            arrayList.add(new IosgramProfileV2Views.ActionSpec(2, R.drawable.ios_peer_info_wearicon, IosgramConfig.t("оформление", IosgramChatMenu.S_APPEARANCE), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda46
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_8();
                }
            }, null));
            if (this.hasMainTabs) {
                arrayList.add(new IosgramProfileV2Views.ActionSpec(3, R.drawable.ios_peer_info_botsettings, IosgramConfig.t("настройки", IosgramTabs.SETTINGS), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda49
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_9();
                    }
                }, null));
            }
            arrayList.add(new IosgramProfileV2Views.ActionSpec(4, R.drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda50
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_10();
                }
            }, null));
        } else {
            TLRPC.User user2 = this.currentUser;
            if (user2 != null && user2.bot) {
                arrayList.add(new IosgramProfileV2Views.ActionSpec(1, R.drawable.ios_peer_info_buttonmessage, IosgramConfig.t("написать", "message"), () -> this.openChatWithPeer(), null));
                arrayList.add(new IosgramProfileV2Views.ActionSpec(2, i2, str3, new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda51
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_11();
                    }
                }, new View.OnLongClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda52
                    @Override // android.view.View.OnLongClickListener
                    public final boolean onLongClick(View view) {
                        return IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_12(view);
                    }
                }));
                arrayList.add(new IosgramProfileV2Views.ActionSpec(3, R.drawable.ios_peer_info_buttonsearch, IosgramConfig.t("поиск", "search"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda47
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramProfileV2Activity.this.openChatSearch();
                    }
                }, null));
                arrayList.add(new IosgramProfileV2Views.ActionSpec(4, R.drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda53
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_13();
                    }
                }, null));
            } else if (this.currentUser != null) {
                arrayList.add(new IosgramProfileV2Views.ActionSpec(1, R.drawable.ios_peer_info_buttonmessage, IosgramConfig.t("написать", "message"), () -> this.openChatWithPeer(), null));
                TLRPC.UserFull userFull = this.userInfo;
                if (userFull == null || userFull.phone_calls_available) {
                    arrayList.add(new IosgramProfileV2Views.ActionSpec(2, R.drawable.ios_peer_info_buttoncall, IosgramConfig.t("звонок", "call"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda36
                        @Override // java.lang.Runnable
                        public final void run() {
                            IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_14();
                        }
                    }, null));
                    TLRPC.UserFull userFull2 = this.userInfo;
                    if (userFull2 == null || userFull2.video_calls_available) {
                        arrayList.add(new IosgramProfileV2Views.ActionSpec(3, R.drawable.ios_peer_info_buttonvideo, IosgramConfig.t("видео", "video"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda37
                            @Override // java.lang.Runnable
                            public final void run() {
                                IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_15();
                            }
                        }, null));
                    }
                }
                arrayList.add(new IosgramProfileV2Views.ActionSpec(4, i2, str3, new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda38
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_16();
                    }
                }, new View.OnLongClickListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda39
                    @Override // android.view.View.OnLongClickListener
                    public final boolean onLongClick(View view) {
                        return IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_17(view);
                    }
                }));
                arrayList.add(new IosgramProfileV2Views.ActionSpec(5, R.drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda40
                    @Override // java.lang.Runnable
                    public final void run() {
                        IosgramProfileV2Activity.this.lambda_bindNavAndActionButtons_18();
                    }
                }, null));
            } else {
                TLRPC.Chat chat2 = this.currentChat;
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
        // 33f #1: ProfileActionsComponent.swift shows no action buttons on your own profile
        if (this.myProfile) {
            arrayList.clear();
            arrayList.add(new IosgramProfileV2Views.ActionSpec(1, R.drawable.ios_item_list_icons_photo, IosgramConfig.t("фото", "photos"), () -> this.openAvatarGallery(), null));
            arrayList.add(new IosgramProfileV2Views.ActionSpec(2, R.drawable.ios_item_list_icons_appearance, IosgramConfig.t("цвет", "color"), () -> this.lambda_showMoreMenu_48(), null));
            arrayList.add(new IosgramProfileV2Views.ActionSpec(3, R.drawable.ios_settings_qricon, IosgramConfig.t("QR-код", "QR code"), () -> this.openPeerQrSheet(), null));
            arrayList.add(new IosgramProfileV2Views.ActionSpec(4, R.drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"), () -> this.showMoreMenu(this.actionButtonsRow), null));
        }
        this.actionButtonsRow.setVisibility(arrayList.isEmpty() ? 8 : 0);
        if (this.storyNavBtn != null) {
            this.storyNavBtn.setVisibility(this.myProfile ? 0 : 8);
        }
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
           TLRPC.User var10 = this.currentUser;
           int var4;
           if (var10 != null) {
              var4 = (int)var10.id;
           } else {
              var4 = 0;
           }

           TLRPC.Chat var46 = this.currentChat;
           int var5;
           if (var46 != null) {
              var5 = (int)var46.id;
           } else {
              var5 = 0;
           }

           TLRPC.UserFull var47 = this.userInfo;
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

           TLRPC.UserFull var48 = this.userInfo;
           int var6;
           if (var48 != null) {
              var6 = (int)var48.personal_channel_id;
           } else {
              var6 = 0;
           }

           TLRPC.UserFull var49 = this.userInfo;
           int var7;
           if (var49 != null && var49.birthday != null) {
              var7 = this.userInfo.birthday.day + (this.userInfo.birthday.month << 5);
           } else {
              var7 = 0;
           }

           TLRPC.UserFull var50 = this.userInfo;
           int var8;
           if (var50 != null && var50.blocked) {
              var8 = 1;
           } else {
              var8 = 0;
           }

           TLRPC.ChatFull var51 = this.chatInfo;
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

           TLRPC.ChatFull var52 = this.chatInfo;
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
              TLRPC.UserFull var53 = this.userInfo;
              StringBuilder var12 = null;
              if (var53 != null && var53.personal_channel_id != 0L) {
                 TLRPC.Chat var11 = this.getMessagesController().getChat(this.userInfo.personal_channel_id);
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
                 TLRPC.Chat var62 = this.currentChat;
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
                    TLRPC.User var86 = this.currentUser;
                    ArrayList var87;
                    if (var86 != null) {
                       var87 = var86.usernames;
                    } else {
                       TLRPC.Chat var88 = this.currentChat;
                       if (var88 != null) {
                          var87 = var88.usernames;
                       } else {
                          var87 = null;
                       }
                    }

                    if (var87 != null && var87.size() > 1) {
                       ArrayList var16 = new ArrayList();

                       for (int var31 = 0; var31 < var87.size(); var31++) {
                          TLRPC.TL_username var17 = (TLRPC.TL_username)var87.get(var31);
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

                    TLRPC.ChatFull var63 = this.chatInfo;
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

              TLRPC.UserFull var65 = this.userInfo;
              String var66;
              if (var65 != null) {
                 var66 = var65.about;
              } else {
                 TLRPC.ChatFull var67 = this.chatInfo;
                 if (var67 != null) {
                    var66 = var67.about;
                 } else {
                    var66 = null;
                 }
              }

              var22 = var3;
              if (!TextUtils.isEmpty(var66)) {
                 TLRPC.User var91 = this.currentUser;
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

              TLRPC.UserFull var68 = this.userInfo;
              var3 = var22;
              if (var68 != null) {
                 var3 = var22;
                 if (var68.birthday != null) {
                    String var94 = this.formatBirthdayString(this.userInfo.birthday);
                    var3 = var22;
                    if (!TextUtils.isEmpty(var94)) {
                       String var105 = LocaleController.getString(R.string.ProfileBirthday);
                       if (!this.myProfile) {
                          var3 = R.drawable.ios_item_list_icons_gift;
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

              TLRPC.UserFull var71 = this.userInfo;
              var4 = var3;
              if (var71 != null) {
                 var4 = var3;
                 if (var71.business_location != null) {
                    var4 = var3;
                    if (!TextUtils.isEmpty(this.userInfo.business_location.address)) {
                       String var106 = this.userInfo.business_location.address;
                       TLRPC.GeoPoint var95 = this.userInfo.business_location.geo_point;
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

              var22 = var4;
              if (this.currentUser != null) {
                 var22 = var4;
                 if (IosgramAccountAge.enabled()) {
                    String var96 = IosgramAccountAge.value(this.currentUser.id);
                    var22 = var4;
                    if (!TextUtils.isEmpty(var96)) {
                       IosgramProfileV2Views.InfoFieldRowView var73 = new IosgramProfileV2Views.InfoFieldRowView(var13, IosgramConfig.t("Дата регистрации", "Registered"), var96, false, false, 0, null);
                       var73.setOnLongClickListener(((android.view.View.OnLongClickListener) (p0) -> this.lambda_bindCardsIfNeeded_34(var96, p0)));
                       var14.addView(var73, LayoutHelper.createLinear(-1, -2));
                       var22 = var4 + 1;
                    }
                 }
              }

              var3 = var22;
              if (this.currentUser == null) {
                 var3 = var22;
                 if (IosgramAccountAge.enabled()) {
                    String var74 = String.valueOf(this.dialogId);
                    IosgramProfileV2Views.InfoFieldRowView var97 = new IosgramProfileV2Views.InfoFieldRowView(var13, "ID", var74, false, false, 0, null);
                    var97.setOnClickListener(((android.view.View.OnClickListener) (p0) -> this.lambda_bindCardsIfNeeded_35(var74, p0)));
                    var14.addView(var97, LayoutHelper.createLinear(-1, -2));
                    var3 = var22 + 1;
                 }
              }

              if (var3 > 0) {
                 this.cardsStack.addView(var14, LayoutHelper.createLinear(-1, -2, 0.0F, 0.0F, 0.0F, 12.0F));
              }

              if (!this.myProfile) {
                 if (this.currentUser != null) {
                    IosgramProfileV2Views.RoundedSectionCard var101 = new IosgramProfileV2Views.RoundedSectionCard(var13);
                    if (!this.currentUser.bot) {
                       var101.addView(
                          new IosgramProfileV2Views.ActionCellRowView(
                             var13,
                             R.drawable.ios_item_list_icons_gift,
                             LocaleController.getString(R.string.ProfileSendAGift),
                             null,
                             true,
                             false,
                             false,
                             ((Runnable) () -> this.openSendGiftSheet())
                          )
                       );
                       if (this.currentUser.contact) {
                          var101.addView(
                             new IosgramProfileV2Views.ActionCellRowView(
                                var13,
                                R.drawable.ios_chat_context_menu_share,
                                LocaleController.getString(R.string.ShareContact),
                                null,
                                true,
                                false,
                                false,
                                ((Runnable) () -> this.sharePeer())
                             )
                          );
                       } else {
                          var101.addView(
                             new IosgramProfileV2Views.ActionCellRowView(
                                var13,
                                R.drawable.ios_chat_context_menu_adduser,
                                LocaleController.getString(R.string.AddContact),
                                null,
                                true,
                                false,
                                false,
                                ((Runnable) () -> this.openEditScreen())
                             )
                          );
                       }

                       var101.addView(
                          new IosgramProfileV2Views.ActionCellRowView(
                             var13,
                             R.drawable.ios_chat_context_menu_lock,
                             LocaleController.getString(R.string.StartEncryptedChat),
                             null,
                             true,
                             false,
                             false,
                             ((Runnable) () -> this.confirmStartSecretChat())
                          )
                       );
                    } else {
                       if (this.currentUser.bot_can_edit) {
                          var101.addView(
                             new IosgramProfileV2Views.ActionCellRowView(
                                var13,
                                R.drawable.ios_chat_context_menu_edit,
                                IosgramConfig.t("Настройки бота", "Edit Bot"),
                                null,
                                false,
                                false,
                                true,
                                ((Runnable) () -> this.openChatWithPeer())
                             )
                          );
                       }

                       var101.addView(
                          new IosgramProfileV2Views.ActionCellRowView(
                             var13,
                             R.drawable.ios_item_list_icons_bot,
                             IosgramConfig.t("Добавить в группу", "Add to Group"),
                             null,
                             true,
                             false,
                             false,
                             ((Runnable) () -> this.inviteBotToGroup())
                          )
                       );
                       var101.addView(
                          new IosgramProfileV2Views.ActionCellRowView(
                             var13,
                             R.drawable.ios_chat_context_menu_share,
                             LocaleController.getString(R.string.BotShare),
                             null,
                             true,
                             false,
                             false,
                             ((Runnable) () -> this.sharePeer())
                          )
                       );
                    }

                    TLRPC.UserFull var83 = this.userInfo;
                    if (var83 != null && var83.blocked) {
                       var1 = true;
                    } else {
                       var1 = false;
                    }

                    var22 = R.drawable.ios_item_list_icons_block;
                    String var84;
                    if (var1) {
                       var84 = LocaleController.getString(R.string.Unblock);
                    } else if (this.currentUser.bot) {
                       var84 = IosgramConfig.t("Остановить бота", "Stop Bot");
                    } else {
                       var84 = LocaleController.getString(R.string.BlockContact);
                    }

                    var101.addView(
                       new IosgramProfileV2Views.ActionCellRowView(var13, var22, var84, null, var1, var1 ^ true, false, ((Runnable) () -> this.toggleBlockPeer()))
                    );
                    this.cardsStack.addView(var101, LayoutHelper.createLinear(-1, -2, 0.0F, 0.0F, 0.0F, 8.0F));
                    return;
                 }

                 TLRPC.Chat var75 = this.currentChat;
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
                       var26 = R.drawable.ios_item_list_icons_settings;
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

                    TLRPC.ChatFull var77 = this.chatInfo;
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
                                R.drawable.ios_item_list_icons_admin,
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
                       var4 = R.drawable.ios_item_list_icons_group;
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

                    TLRPC.ChatFull var79 = this.chatInfo;
                    var3 = var4;
                    if (var79 != null) {
                       var3 = var4;
                       if (var79.can_view_stats) {
                          var14.addView(
                             new IosgramProfileV2Views.ActionCellRowView(
                                var13,
                                R.drawable.ios_item_list_icons_stats,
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
                       var26 = R.drawable.ios_premium_avatarboost;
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
                          var4 = R.drawable.ios_peer_info_buttonleave;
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
           }
        }
     }


        public void lambda_bindCardsIfNeeded_23(TLRPC.Chat chat) {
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

        public void lambda_bindCardsIfNeeded_33(String str, TLRPC.GeoPoint geoPoint, View view) {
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
        getMessagesController().getStoriesController().canSendStoryFor(getUserConfig().getClientUserId(), ok -> {
            progressDialog.dismiss();
            if (ok && getParentActivity() != null) {
                org.telegram.ui.Stories.recorder.StoryRecorder.getInstance(getParentActivity(), getCurrentAccount())
                    .selectedPeerId(getUserConfig().getClientUserId())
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
        TLRPC.UserFull userFull;
        VoIPHelper.startCall(this.currentUser, z, z || ((userFull = this.userInfo) != null && userFull.video_calls_available), getParentActivity(), this.userInfo, getAccountInstance());
    }

        public void startOrJoinGroupCall() {
        if (this.currentChat == null || getParentActivity() == null) {
            return;
        }
        TLRPC.Chat chat = this.currentChat;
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
        TLRPC.Chat chat = this.currentChat;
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
        TLRPC.ChatFull chatFull;
        ItemOptions itemOptionsMakeOptions = ItemOptions.makeOptions(this, view);
        if (this.myProfile) {
            itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_edit, IosgramConfig.t("Изменить профиль", "Edit Profile"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda29
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_showMoreMenu_47();
                }
            });
            itemOptionsMakeOptions.add(R.drawable.ios_item_list_icons_appearance, IosgramConfig.t("Оформление профиля", "Profile Color"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda34
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_showMoreMenu_48();
                }
            });
            itemOptionsMakeOptions.add(R.drawable.ios_chat_links_qrlogo, IosgramConfig.t("Показать QR-код", "Show QR Code"), () -> this.openPeerQrSheet());
        } else {
            TLRPC.User user = this.currentUser;
            boolean z = false;
            if (user != null) {
                if (!user.bot) {
                    itemOptionsMakeOptions.add(R.drawable.ios_item_list_icons_gift, LocaleController.getString(R.string.ProfileSendAGift), () -> this.openSendGiftSheet());
                    itemOptionsMakeOptions.add(this.currentUser.contact ? R.drawable.ios_chat_context_menu_edit : R.drawable.ios_chat_context_menu_adduser, LocaleController.getString(this.currentUser.contact ? R.string.EditContact : R.string.AddContact), () -> this.openEditScreen());
                    if (!TextUtils.isEmpty(this.currentUser.phone) || this.currentUser.contact) {
                        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_share, LocaleController.getString(R.string.ShareContact), () -> this.sharePeer());
                    }
                    itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_lock, LocaleController.getString(R.string.StartEncryptedChat), () -> this.confirmStartSecretChat());
                } else {
                    itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_share, LocaleController.getString(R.string.BotShare), () -> this.sharePeer());
                    itemOptionsMakeOptions.add(R.drawable.ios_item_list_icons_bot, IosgramConfig.t("Добавить в группу", "Add to Group"), () -> this.inviteBotToGroup());
                }
                TLRPC.UserFull userFull = this.userInfo;
                if (userFull != null && userFull.blocked) {
                    z = true;
                }
                itemOptionsMakeOptions.addGap();
                itemOptionsMakeOptions.add(R.drawable.ios_item_list_icons_block, LocaleController.getString(z ? R.string.Unblock : R.string.BlockContact), !z, () -> this.toggleBlockPeer());
            } else {
                TLRPC.Chat chat = this.currentChat;
                if (chat != null) {
                    if (ChatObject.canChangeChatInfo(chat)) {
                        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_edit, LocaleController.getString(R.string.ChannelEdit), () -> this.openEditScreen());
                    }
                    if (!TextUtils.isEmpty(ChatObject.getPublicUsername(this.currentChat)) || ((chatFull = this.chatInfo) != null && chatFull.exported_invite != null)) {
                        itemOptionsMakeOptions.add(R.drawable.ios_chat_context_menu_share, LocaleController.getString(R.string.ShareLink), () -> this.sharePeer());
                    }
                    TLRPC.ChatFull chatFull2 = this.chatInfo;
                    if (chatFull2 != null && chatFull2.can_view_stats) {
                        itemOptionsMakeOptions.add(R.drawable.ios_item_list_icons_stats, LocaleController.getString(R.string.Statistics), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda30
                            @Override // java.lang.Runnable
                            public final void run() {
                                IosgramProfileV2Activity.this.lambda_showMoreMenu_49();
                            }
                        });
                    }
                    if (ChatObject.isBoostSupported(this.currentChat)) {
                        itemOptionsMakeOptions.add(R.drawable.ios_premium_avatarboost, IosgramConfig.t("Голоса", "Boosts"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda31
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
                        itemOptionsMakeOptions.add(R.drawable.ios_peer_info_buttonleave, LocaleController.getString(z ? R.string.LeaveChannel : R.string.LeaveMegaMenu), true, () -> this.confirmLeaveChat());
                    }
                }
            }
        }
        itemOptionsMakeOptions.addGap();
        final boolean discoOn = isDiscoForced();
        itemOptionsMakeOptions.add(R.drawable.ios_item_list_icons_brush,
            (discoOn ? "✓ " : "") + IosgramConfig.t("Диско-режим", "Disco Mode"),
            () -> toggleDiscoMode());
        if ((this.currentUser != null && this.currentUser.photo != null) || (this.currentChat != null && this.currentChat.photo != null)) {
            itemOptionsMakeOptions.add(R.drawable.ios_item_list_icons_photo,
                IosgramConfig.t("Галерея аватарок", "Avatar Gallery"),
                () -> openAvatarGallery());
        }
        itemOptionsMakeOptions.add(R.drawable.ios_item_list_icons_profile, IosgramConfig.t("Классический профиль", "Classic Profile"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda32
            @Override // java.lang.Runnable
            public final void run() {
                IosgramProfileV2Activity.this.lambda_showMoreMenu_51();
            }
        });
        itemOptionsMakeOptions.show();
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
        TLRPC.UserFull userFull;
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
        itemOptionsMakeOptions.add(R.drawable.ios_chat_links_qrlogo, IosgramConfig.t("Показать QR-код", "Show QR Code"), () -> this.openPeerQrSheet());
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
        String publicUsername;
        TLRPC.User user = this.currentUser;
        if (user != null) {
            publicUsername = UserObject.getPublicUsername(user);
        } else {
            TLRPC.Chat chat = this.currentChat;
            publicUsername = chat != null ? ChatObject.getPublicUsername(chat) : null;
        }
        if (!TextUtils.isEmpty(publicUsername)) {
            TLRPC.User user2 = this.currentUser;
            showQrForLink(user2 != null ? UserObject.getUserName(user2) : this.currentChat.title, "https://" + getMessagesController().linkPrefix + "/" + publicUsername);
            return;
        }
        TLRPC.ChatFull chatFull = this.chatInfo;
        if (chatFull == null || chatFull.exported_invite == null || TextUtils.isEmpty(this.chatInfo.exported_invite.link)) {
            return;
        }
        TLRPC.Chat chat2 = this.currentChat;
        showQrForLink(chat2 != null ? chat2.title : "", this.chatInfo.exported_invite.link);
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
            TLRPC.User user = this.currentUser;
            String str = null;
            if (user != null) {
                publicUsername = UserObject.getPublicUsername(user);
            } else {
                TLRPC.Chat chat = this.currentChat;
                publicUsername = chat != null ? ChatObject.getPublicUsername(chat) : null;
            }
            if (!TextUtils.isEmpty(publicUsername)) {
                str = "https://" + getMessagesController().linkPrefix + "/" + publicUsername;
            } else {
                TLRPC.ChatFull chatFull = this.chatInfo;
                if (chatFull != null && chatFull.exported_invite != null) {
                    str = this.chatInfo.exported_invite.link;
                }
            }
            String str2 = str;
            if (!TextUtils.isEmpty(str2)) {
                showDialog(new ShareAlert(getContext(), (ArrayList) null, str2, false, str2, false, this.resourceProvider));
                return;
            }
            TLRPC.User user2 = this.currentUser;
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
        TLRPC.UserFull userFull = this.userInfo;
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
        TLRPC.Chat chat = this.currentChat;
        AlertsCreator.createClearOrDeleteDialogAlert(this, false, chat, (TLRPC.User) null, false, zIsForum || chat.creator, false, !zIsForum, new MessagesStorage.BooleanCallback() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda11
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

            public void lambda_bindCardsIfNeeded_32(String str, TLRPC.GeoPoint geoPoint) {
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
        if (this.savedMusicList == null) {
            MediaController mediaController = MediaController.getInstance();
            if (mediaController.currentSavedMusicList != null && mediaController.currentSavedMusicList.currentAccount == this.currentAccount && mediaController.currentSavedMusicList.dialogId == this.dialogId) {
                this.savedMusicList = mediaController.currentSavedMusicList;
                return;
            }
            this.savedMusicList = new MessagesController.SavedMusicList(this.currentAccount, this.dialogId);
            TLRPC.UserFull userFull = this.userInfo;
            if (userFull == null || userFull.saved_music == null) {
                return;
            }
            this.savedMusicList.setup(this.userInfo.saved_music);
        }
    }

    private void toggleProfileMusicPlayback() {
        ensureSavedMusicLoaded();
        MessagesController.SavedMusicList savedMusicList = this.savedMusicList;
        if (savedMusicList == null || savedMusicList.list.isEmpty()) {
            return;
        }
        MediaController mediaController = MediaController.getInstance();
        boolean z = false;
        MessageObject messageObject = (MessageObject) this.savedMusicList.list.get(0);
        if (mediaController.currentSavedMusicList == this.savedMusicList && mediaController.isPlayingMessage(messageObject)) {
            if (mediaController.isMessagePaused()) {
                mediaController.playMessage(messageObject);
            } else {
                mediaController.pauseMessage(messageObject);
            }
        } else {
            mediaController.cleanup();
            mediaController.currentSavedMusicList = this.savedMusicList;
            mediaController.getPlaylist().clear();
            mediaController.getPlaylist().addAll(this.savedMusicList.list);
            mediaController.playMessage(messageObject);
        }
        IosgramProfileV2Views.MusicIslandCapsuleView musicIslandCapsuleView = this.musicIslandView;
        if (musicIslandCapsuleView != null) {
            musicIslandCapsuleView.invalidate();
        }
        IosgramProfileV2Effects.HeaderBackdropView headerBackdropView = this.backdropView;
        if (headerBackdropView != null) {
            IosgramProfileV2Views.MusicIslandCapsuleView musicIslandCapsuleView2 = this.musicIslandView;
            if (musicIslandCapsuleView2 != null && musicIslandCapsuleView2.isPlayingThisTrack()) {
                z = true;
            }
            headerBackdropView.setMusicClubActive(z || isDiscoForced());
        }
    }

        public void openProfileMusicPlaylist() {
        ensureSavedMusicLoaded();
        MessagesController.SavedMusicList savedMusicList = this.savedMusicList;
        if (savedMusicList == null || savedMusicList.list.isEmpty() || getContext() == null) {
            return;
        }
        MediaController mediaController = MediaController.getInstance();
        MessageObject messageObject = (MessageObject) this.savedMusicList.list.get(0);
        if (mediaController.currentSavedMusicList != this.savedMusicList || !mediaController.isPlayingMessage(messageObject)) {
            mediaController.cleanup();
            mediaController.currentSavedMusicList = this.savedMusicList;
            mediaController.getPlaylist().clear();
            mediaController.getPlaylist().addAll(this.savedMusicList.list);
            mediaController.playMessage(messageObject);
        }
        showDialog(new AudioPlayerAlert(getContext(), this.resourceProvider));
    }

    private void loadPersonalChannelMessage(final TLRPC.Chat chat, int i) {
        TLRPC.TL_channels_getMessages tL_channels_getMessages = new TLRPC.TL_channels_getMessages();
        tL_channels_getMessages.channel = MessagesController.getInputChannel(chat);
        tL_channels_getMessages.id.add(Integer.valueOf(i));
        getConnectionsManager().sendRequest(tL_channels_getMessages, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda73
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                IosgramProfileV2Activity.this.lambda_loadPersonalChannelMessage_62(chat, tLObject, tLRPC$TL_error);
            }
        });
    }

        public void lambda_loadPersonalChannelMessage_62(final TLRPC.Chat chat, TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
        if (tLObject instanceof TLRPC.messages_Messages) {
            final TLRPC.messages_Messages messages_messages = (TLRPC.messages_Messages) tLObject;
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

        public void lambda_loadPersonalChannelMessage_61(TLRPC.messages_Messages messages_messages, TLRPC.Chat chat) {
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
        return spannableStringBuilder;
    }

    private String formatBirthdayString(TL_account.TL_birthday tL_birthday) {
        if (tL_birthday.day <= 0 || tL_birthday.month <= 0) {
            return null;
        }
        Calendar calendar = Calendar.getInstance();
        calendar.set(2, Math.max(0, Math.min(11, tL_birthday.month - 1)));
        calendar.set(5, tL_birthday.day);
        if ((tL_birthday.flags & 1) != 0 && tL_birthday.year > 1900) {
            calendar.set(1, tL_birthday.year);
            String str = LocaleController.getInstance().getFormatterYearMax().format(calendar.getTime());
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
        TLRPC.User user = this.currentUser;
        if (user != null) {
            return UserObject.getUserName(user);
        }
        TLRPC.Chat chat = this.currentChat;
        return (chat == null || chat.title == null) ? "" : this.currentChat.title;
    }

        public String resolvePeerStatus(boolean[] zArr) {
        boolean z;
        zArr[0] = false;
        TLRPC.User user = this.currentUser;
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
            z = (this.myProfile || this.currentUser.status == null || this.currentUser.status.expires <= getConnectionsManager().getCurrentTime()) ? false : true;
            zArr[0] = z;
            if (z) {
                return LocaleController.getString(R.string.Online);
            }
            return LocaleController.formatUserStatus(this.currentAccount, this.currentUser);
        }
        TLRPC.Chat chat = this.currentChat;
        if (chat != null) {
            z = ChatObject.isChannel(chat) && !this.currentChat.megagroup;
            int i = this.currentChat.participants_count;
            TLRPC.ChatFull chatFull = this.chatInfo;
            int iMax = Math.max(i, chatFull != null ? chatFull.participants_count : 0);
            if (iMax > 0) {
                if (z) {
                    return LocaleController.formatPluralStringComma("Subscribers", iMax);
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
                TLRPC.UserFull userFull = (TLRPC.UserFull) objArr[1];
                this.userInfo = userFull;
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
            TLRPC.ChatFull chatFull = (TLRPC.ChatFull) objArr[0];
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
        if (i == NotificationCenter.updateInterfaces || i == NotificationCenter.storiesUpdated) {
            refreshAll(false);
            return;
        }
        if (i == NotificationCenter.messagePlayingDidStart || i == NotificationCenter.messagePlayingPlayStateChanged || i == NotificationCenter.messagePlayingDidReset || i == NotificationCenter.messagePlayingProgressDidChanged) {
            IosgramProfileV2Views.MusicIslandCapsuleView musicIslandCapsuleView = this.musicIslandView;
            if (musicIslandCapsuleView != null) {
                musicIslandCapsuleView.invalidate();
            }
            IosgramProfileV2Effects.HeaderBackdropView headerBackdropView = this.backdropView;
            if (headerBackdropView != null) {
                IosgramProfileV2Views.MusicIslandCapsuleView musicIslandCapsuleView2 = this.musicIslandView;
                headerBackdropView.setMusicClubActive(isDiscoForced() || (musicIslandCapsuleView2 != null && musicIslandCapsuleView2.isPlayingThisTrack()));
            }
        }
    }

    /** SharedMediaLayout.ProfileSharedMediaHost: the animated variant the gifts container calls back into. */
    @Override
    public void scrollToSharedMedia(boolean animated) {
        ProfileV2RootView rootView = this.rootView;
        if (rootView == null) {
            return;
        }
        if (animated) {
            rootView.smoothScrollToPinnedMedia();
        } else {
            scrollToSharedMedia();
        }
    }

    public void scrollToSharedMedia() {
        ProfileV2RootView profileV2RootView = this.rootView;
        if (profileV2RootView != null) {
            profileV2RootView.smoothScrollToPinnedMedia();
        }
    }

    public TLRPC.Chat getCurrentChat() {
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
        }
    }

    public void onParentScrollToTop() {
        ProfileV2RootView profileV2RootView = this.rootView;
        if (profileV2RootView != null) {
            profileV2RootView.smoothScrollToTop();
        }
    }

        public void animateExpandTo(float f) {
        ValueAnimator valueAnimator = this.expandAnimator;
        if (valueAnimator != null) {
            valueAnimator.cancel();
        }
        float f2 = this.expandProgress;
        if (Math.abs(f2 - f) < 0.005f) {
            this.expandProgress = f;
            ProfileV2RootView profileV2RootView = this.rootView;
            if (profileV2RootView != null) {
                profileV2RootView.requestLayout();
                this.rootView.invalidate();
                return;
            }
            return;
        }
        ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(f2, f);
        this.expandAnimator = valueAnimatorOfFloat;
        valueAnimatorOfFloat.setDuration(300L);
        this.expandAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        this.expandAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda60
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator2) {
                IosgramProfileV2Activity.this.lambda_animateExpandTo_63(valueAnimator2);
            }
        });
        this.expandAnimator.start();
    }

        public void lambda_animateExpandTo_63(ValueAnimator valueAnimator) {
        this.expandProgress = ((Float) valueAnimator.getAnimatedValue()).floatValue();
        ProfileV2RootView profileV2RootView = this.rootView;
        if (profileV2RootView != null) {
            profileV2RootView.requestLayout();
            this.rootView.invalidate();
        }
    }

        public void onAvatarTapped() {
        TLRPC.Chat chat;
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
        TLRPC.User user = this.currentUser;
        if ((user == null || user.photo == null) && ((chat = this.currentChat) == null || chat.photo == null)) {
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
            openAvatarGallery();
        }
    }

    private static boolean isDiscoForced() {
        return IosgramConfig.prefs().getBoolean("pv2_disco", false);
    }

    private void toggleDiscoMode() {
        final boolean next = !isDiscoForced();
        IosgramConfig.prefs().edit().putBoolean("pv2_disco", next).apply();
        if (this.backdropView != null) {
            final boolean playing = this.musicIslandView != null && this.musicIslandView.isPlayingThisTrack();
            this.backdropView.setMusicClubActive(next || playing);
            final boolean noGifts = this.profileGiftsList == null || this.profileGiftsList.gifts == null || this.profileGiftsList.gifts.isEmpty();
            this.backdropView.setAmbientOrbits(next && noGifts && (this.decorativeGifts == null || !this.decorativeGifts.isActive()));
        }
        if (this.rootView != null) this.rootView.invalidate();
        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
            next ? IosgramConfig.t("Диско-режим включён", "Disco Mode on") : IosgramConfig.t("Диско-режим выключен", "Disco Mode off")).show();
    }

    private void openSingleAvatarPhoto() {
        if (getParentActivity() == null) return;
        PhotoViewer.getInstance().setParentActivity(this);
        TLRPC.User user2 = this.currentUser;
        if (user2 != null && user2.photo != null && this.currentUser.photo.photo_big != null) {
            PhotoViewer.getInstance().openPhoto(this.currentUser.photo.photo_big, ImageLocation.getForUserOrChat(this.currentUser, 0), new PhotoViewer.EmptyPhotoViewerProvider());
            return;
        }
        TLRPC.Chat chat2 = this.currentChat;
        if (chat2 != null && chat2.photo != null && this.currentChat.photo.photo_big != null) {
            PhotoViewer.getInstance().openPhoto(this.currentChat.photo.photo_big, ImageLocation.getForUserOrChat(this.currentChat, 0), new PhotoViewer.EmptyPhotoViewerProvider());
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
        final TLRPC.TL_photos_getUserPhotos req = new TLRPC.TL_photos_getUserPhotos();
        req.user_id = getMessagesController().getInputUser(this.currentUser);
        req.offset = 0;
        req.max_id = 0;
        req.limit = 40;
        getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (getParentActivity() == null) return;
            final ArrayList<TLRPC.Photo> photos = new ArrayList<>();
            if (response instanceof TLRPC.photos_Photos) {
                final TLRPC.photos_Photos res = (TLRPC.photos_Photos) response;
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

            for (int i = 0; i < photos.size(); i++) {
                final TLRPC.Photo photo = photos.get(i);
                final int idx = i;
                final android.widget.LinearLayout col = new android.widget.LinearLayout(act);
                col.setOrientation(android.widget.LinearLayout.VERTICAL);
                col.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                final org.telegram.ui.Components.BackupImageView biv = new org.telegram.ui.Components.BackupImageView(act);
                biv.setRoundRadius(AndroidUtilities.dp(idx == 0 ? 64 : 18));
                final TLRPC.PhotoSize big = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 640);
                final TLRPC.PhotoSize small = org.telegram.messenger.FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 160);
                biv.setImage(ImageLocation.getForPhoto(big, photo), "240_240", ImageLocation.getForPhoto(small, photo), "100_100", this.avatarDrawable, null, null, 0, photo);
                biv.setOnClickListener(v -> {
                    bs.dismiss();
                    if (big != null && big.location != null) {
                        PhotoViewer.getInstance().setParentActivity(IosgramProfileV2Activity.this);
                        PhotoViewer.getInstance().openPhoto(big.location, ImageLocation.getForPhoto(big, photo), new PhotoViewer.EmptyPhotoViewerProvider());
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
                    if (idx == 0) {
                        btn.setText(IosgramConfig.t("Основная", "Main"));
                        btn.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
                    } else {
                        btn.setText(IosgramConfig.t("Сделать основной", "Set as Main"));
                        btn.setTextColor(IosColors.accent());
                        btn.setBackground(org.telegram.ui.ios.IosLiquidPillDrawable.filterPill(false, Theme.isCurrentThemeDark()));
                        btn.setOnClickListener(v -> {
                            final TLRPC.TL_photos_updateProfilePhoto upd = new TLRPC.TL_photos_updateProfilePhoto();
                            final TLRPC.TL_inputPhoto ip = new TLRPC.TL_inputPhoto();
                            ip.id = photo.id;
                            ip.access_hash = photo.access_hash;
                            ip.file_reference = photo.file_reference != null ? photo.file_reference : new byte[0];
                            upd.id = ip;
                            getConnectionsManager().sendRequest(upd, (r2, e2) -> AndroidUtilities.runOnUIThread(() -> {
                                if (e2 == null) {
                                    bs.dismiss();
                                    getMessagesController().reloadUser(this.currentUser.id);
                                    BulletinFactory.of(IosgramProfileV2Activity.this).createSimpleBulletin(R.raw.contact_check,
                                        IosgramConfig.t("Главная аватарка обновлена", "Main photo updated")).show();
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
        transitionViewHolder.clipTop = GlassRim.LIGHT_TOP;
        transitionViewHolder.clipBottom = this.rootView.getHeight();
        return true;
    }

    private final class ProfileV2RootView extends FrameLayout implements NestedScrollingParent3 {
        /** 33f #1: inline emoji status next to the name (24 → 17 dp) and the «когда?» capsule for a hidden last seen */
        private org.telegram.ui.Components.AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable emojiStatusDrawable;
        private long emojiStatusDocId;
        private final RectF whenChipRect = new RectF();
        private boolean whenChipVisible;
        private boolean tapCandidateOnWhen;
        private final Paint whenChipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path photoClipPath = new Path();
        private final RectF photoClipRect = new RectF();
        private final float[] photoCornerRadii = new float[8];
        private final Paint topPhotoScrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint photoTailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float lastTopScrimH = -1f, lastTopScrimY = -1f;
        private int lastTopScrimA = -1;
        private float lastTailH = -1f, lastTailY = -1f;
        private int lastTailBase = 0, lastTailBg = 0, lastTailA = -1;

        @Override
        protected boolean verifyDrawable(@androidx.annotation.NonNull Drawable who) {
            return who == this.emojiStatusDrawable || super.verifyDrawable(who);
        }

        private org.telegram.ui.Components.AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable emojiStatus() {
            if (this.emojiStatusDrawable == null) {
                this.emojiStatusDrawable = new org.telegram.ui.Components.AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(this, AndroidUtilities.dp(24.0f));
                this.emojiStatusDrawable.center = true;
                if (isAttachedToWindow()) {
                    this.emojiStatusDrawable.attach();
                }
            }
            return this.emojiStatusDrawable;
        }

        private long resolveEmojiStatusId() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (a.currentUser != null) {
                if (a.getMessagesController().isSuspiciousPeer(a.currentUser.id)) {
                    return 0;
                }
                final Long id = UserObject.getEmojiStatusDocumentId(a.currentUser);
                return id != null ? id : 0;
            }
            if (a.currentChat != null) {
                return org.telegram.messenger.DialogObject.getEmojiStatusDocumentId(a.currentChat.emoji_status);
            }
            return 0;
        }

        private boolean isLastSeenHidden() {
            final TLRPC.User u = IosgramProfileV2Activity.this.currentUser;
            if (u == null || u.bot || IosgramProfileV2Activity.this.myProfile || u.status == null) {
                return false;
            }
            return u.status instanceof TLRPC.TL_userStatusRecently || u.status instanceof TLRPC.TL_userStatusLastWeek || u.status instanceof TLRPC.TL_userStatusLastMonth;
        }

        private void onWhenChipTapped() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (a.getParentActivity() == null || a.currentUser == null) {
                return;
            }
            try {
                performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            } catch (Throwable ignore) {
            }
            if (a.currentUser.status != null && a.currentUser.status.by_me || !a.getUserConfig().isPremium()) {
                org.telegram.ui.Components.MessagePrivateSeenView.showSheet(a.getParentActivity(), a.currentAccount, a.currentUser.id, true, null,
                    () -> a.getMessagesController().reloadUser(a.currentUser.id), a.resourceProvider);
            } else {
                a.presentFragment(new org.telegram.ui.PrivacyControlActivity(org.telegram.messenger.ContactsController.PRIVACY_RULES_TYPE_LASTSEEN));
            }
        }
        private final RectF avatarDrawRect;
        private float downTouchX;
        private float downTouchY;
        /** Where the photo-expand drag began, for ProfileCollapse's distance rule. */
        private float expandTouchStartY = -1.0f;
        private boolean draggingScroll;
        private boolean flinging;
        private final RectF islandRect;
        private int lastScrollerY;
        private float lastTouchX;
        private float lastTouchY;
        private final int maxFlingVel;
        private float maxHeaderCardsScroll;
        private final int minFlingVel;
        private final TextPaint namePaint;
        private final NestedScrollingParentHelper nestedHelper;
        private final Paint photoScrimPaint;
        private float lastScrimTop = Float.NaN, lastScrimBottom = Float.NaN;
        private int lastScrimAlpha = -1;
        private float lastRingCx = Float.NaN, lastRingCy = Float.NaN, lastRingR = Float.NaN;
        private final int[] storyRingColors = new int[]{-13318311, -16726082, -16745729};
        private final Paint pinnedBarPaint;
        private float pinnedHeaderBottomY;
        private final Paint pinnedLinePaint;
        private float restFirstCardTopY;
        private float rowCenterY;
        private final OverScroller scroller;
        private final TextPaint statusPaint;
        private final Paint storyRingPaint;
        private final Paint suctionBlackPaint;
        private final Path suctionPath;
        private boolean tapCandidateOnAvatar;
        private final int touchSlop;
        private VelocityTracker velocityTracker;

        public boolean onStartNestedScroll(View view, View view2, int i, int i2) {
            return (i & 2) != 0;
        }

        ProfileV2RootView(Context context) {
            super(context);
            this.nestedHelper = new NestedScrollingParentHelper(this);
            Paint paint = new Paint(1);
            IosFonts.onNewPaint(paint);
            this.pinnedBarPaint = paint;
            Paint paint2 = new Paint(1);
            IosFonts.onNewPaint(paint2);
            this.pinnedLinePaint = paint2;
            Paint paint3 = new Paint(1);
            IosFonts.onNewPaint(paint3);
            this.suctionBlackPaint = paint3;
            Paint paint4 = new Paint(1);
            IosFonts.onNewPaint(paint4);
            this.storyRingPaint = paint4;
            Paint paint5 = new Paint(1);
            IosFonts.onNewPaint(paint5);
            this.photoScrimPaint = paint5;
            TextPaint textPaint = new TextPaint(1);
            IosFonts.onNewPaint(textPaint);
            this.namePaint = textPaint;
            TextPaint textPaint2 = new TextPaint(1);
            IosFonts.onNewPaint(textPaint2);
            this.statusPaint = textPaint2;
            this.suctionPath = new Path();
            this.islandRect = new RectF();
            this.avatarDrawRect = new RectF();
            setWillNotDraw(false);
            setClipChildren(false);
            this.scroller = new OverScroller(context);
            ViewConfiguration viewConfiguration = ViewConfiguration.get(context);
            this.touchSlop = viewConfiguration.getScaledTouchSlop();
            this.minFlingVel = viewConfiguration.getScaledMinimumFlingVelocity();
            this.maxFlingVel = viewConfiguration.getScaledMaximumFlingVelocity();
            IosFonts.paintSetTypeface(textPaint, IosFonts.bold());
            IosFonts.paintSetTypeface(textPaint2, IosFonts.regular());
            paint4.setStyle(Paint.Style.STROKE);
            paint2.setStrokeWidth(Math.max(1.0f, AndroidUtilities.dpf2(0.55f)));
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (IosgramProfileV2Activity.this.avatarReceiver != null) {
                IosgramProfileV2Activity.this.avatarReceiver.onAttachedToWindow();
            }
            if (IosgramProfileV2Activity.this.fullPhotoReceiver != null) {
                IosgramProfileV2Activity.this.fullPhotoReceiver.onAttachedToWindow();
            }
            if (IosgramProfileV2Activity.this.giftOrbits != null) {
                IosgramProfileV2Activity.this.giftOrbits.onAttached();
            }
            if (IosgramProfileV2Activity.this.decorativeGifts != null) {
                IosgramProfileV2Activity.this.decorativeGifts.onAttached();
            }
            if (this.emojiStatusDrawable != null) {
                this.emojiStatusDrawable.attach();
            }
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (IosgramProfileV2Activity.this.avatarReceiver != null) {
                IosgramProfileV2Activity.this.avatarReceiver.onDetachedFromWindow();
            }
            if (IosgramProfileV2Activity.this.fullPhotoReceiver != null) {
                IosgramProfileV2Activity.this.fullPhotoReceiver.onDetachedFromWindow();
            }
            if (IosgramProfileV2Activity.this.giftOrbits != null) {
                IosgramProfileV2Activity.this.giftOrbits.onDetached();
            }
            if (IosgramProfileV2Activity.this.decorativeGifts != null) {
                IosgramProfileV2Activity.this.decorativeGifts.onDetached();
            }
            if (this.emojiStatusDrawable != null) {
                this.emojiStatusDrawable.detach();
            }
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int i, int i2) {
            int iBarTopFromBottomPx;
            int size = View.MeasureSpec.getSize(i);
            int size2 = View.MeasureSpec.getSize(i2);
            setMeasuredDimension(size, size2);
            float fDpf2 = AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(28.0f);
            this.rowCenterY = fDpf2;
            this.pinnedHeaderBottomY = fDpf2 + AndroidUtilities.dpf2(28.0f);
            IosgramProfileV2Activity.this.backdropView.measure(View.MeasureSpec.makeMeasureSpec(size, 1073741824), View.MeasureSpec.makeMeasureSpec(size2, 1073741824));
            if (IosgramProfileV2Activity.this.backNavBtn.getVisibility() != 8) {
                IosgramProfileV2Activity.this.backNavBtn.measure(View.MeasureSpec.makeMeasureSpec(size, Integer.MIN_VALUE), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(44.0f), 1073741824));
            }
            if (IosgramProfileV2Activity.this.editNavBtn.getVisibility() != 8) {
                IosgramProfileV2Activity.this.editNavBtn.measure(View.MeasureSpec.makeMeasureSpec(size, Integer.MIN_VALUE), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(44.0f), 1073741824));
            }
            if (IosgramProfileV2Activity.this.moreNavBtn.getVisibility() != 8) {
                IosgramProfileV2Activity.this.moreNavBtn.measure(View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(44.0f), 1073741824), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(44.0f), 1073741824));
            }
            if (IosgramProfileV2Activity.this.capsulesRow.getVisibility() != 8) {
                IosgramProfileV2Activity.this.capsulesRow.measure(View.MeasureSpec.makeMeasureSpec(size - AndroidUtilities.dp(32.0f), Integer.MIN_VALUE), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(24.0f), 1073741824));
            }
            final int navSpec = View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(44.0f), 1073741824);
            if (IosgramProfileV2Activity.this.storyNavBtn != null && IosgramProfileV2Activity.this.storyNavBtn.getVisibility() != 8) {
                IosgramProfileV2Activity.this.storyNavBtn.measure(navSpec, navSpec);
            }
            if (IosgramProfileV2Activity.this.searchNavBtn != null && IosgramProfileV2Activity.this.searchNavBtn.getVisibility() != 8) {
                IosgramProfileV2Activity.this.searchNavBtn.measure(navSpec, navSpec);
            }
            IosgramProfileV2Activity.this.actionButtonsRow.measure(View.MeasureSpec.makeMeasureSpec(size, 1073741824), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(74.0f), 1073741824));
            IosgramProfileV2Activity.this.cardsStack.measure(View.MeasureSpec.makeMeasureSpec(size, 1073741824), 0);
            if (IosgramProfileV2Activity.this.hasMainTabs) {
                iBarTopFromBottomPx = IosTabBarMetrics.barTopFromBottomPx(AndroidUtilities.navigationBarHeight);
            } else {
                iBarTopFromBottomPx = AndroidUtilities.navigationBarHeight;
            }
            IosgramProfileV2Activity.this.sharedMediaLayout.measure(View.MeasureSpec.makeMeasureSpec(size, 1073741824), View.MeasureSpec.makeMeasureSpec(Math.max(AndroidUtilities.dp(240.0f), (int) (size2 - this.pinnedHeaderBottomY)), 1073741824));
            RecyclerListView currentInnerMediaListView = IosgramProfileV2Activity.this.getCurrentInnerMediaListView();
            if (currentInnerMediaListView == null || currentInnerMediaListView.getPaddingBottom() >= AndroidUtilities.dp(12.0f) + iBarTopFromBottomPx) {
                return;
            }
            currentInnerMediaListView.setClipToPadding(false);
            currentInnerMediaListView.setPadding(currentInnerMediaListView.getPaddingLeft(), currentInnerMediaListView.getPaddingTop(), currentInnerMediaListView.getPaddingRight(), iBarTopFromBottomPx + AndroidUtilities.dp(12.0f));
        }

        @Override // android.widget.FrameLayout, android.view.ViewGroup, android.view.View
        protected void onLayout(boolean z, int i, int i2, int i3, int i4) {
            int i5 = i3 - i;
            IosgramProfileV2Activity.this.backdropView.layout(0, 0, i5, i4 - i2);
            boolean z2 = IosgramProfileV2Activity.this.capsulesRow.getVisibility() != 8;
            float fDpf2 = this.rowCenterY + AndroidUtilities.dpf2(183.0f);
            float fDpf3 = this.rowCenterY + AndroidUtilities.dpf2(z2 ? 221.0f : 187.0f);
            float f = i5;
            float fMax = IosgramProfileV2Activity.this.expandProgress * Math.max(GlassRim.LIGHT_TOP, f - (this.rowCenterY + AndroidUtilities.dpf2(190.0f)));
            float f2 = (fDpf3 + fMax) - IosgramProfileV2Activity.this.scrollOffsetY;
            float f3 = (fDpf2 + fMax) - IosgramProfileV2Activity.this.scrollOffsetY;
            float fDpf4 = fDpf3 + AndroidUtilities.dpf2(IosgramProfileV2Activity.this.actionButtonsRow.getVisibility() != 8 ? 90.0f : 8.0f);
            this.restFirstCardTopY = fDpf4;
            float f4 = (fDpf4 + fMax) - IosgramProfileV2Activity.this.scrollOffsetY;
            int measuredHeight = IosgramProfileV2Activity.this.cardsStack.getMeasuredHeight();
            this.maxHeaderCardsScroll = Math.max(GlassRim.LIGHT_TOP, (this.restFirstCardTopY + measuredHeight) - this.pinnedHeaderBottomY);
            float f5 = IosgramProfileV2Activity.this.scrollOffsetY;
            float f6 = this.maxHeaderCardsScroll;
            if (f5 > f6) {
                IosgramProfileV2Activity.this.scrollOffsetY = f6;
            }
            if (z2) {
                int measuredWidth = IosgramProfileV2Activity.this.capsulesRow.getMeasuredWidth();
                int i6 = (i5 - measuredWidth) / 2;
                int iRound = Math.round(f3);
                IosgramProfileV2Activity.this.capsulesRow.layout(i6, iRound, measuredWidth + i6, AndroidUtilities.dp(24.0f) + iRound);
                IosgramProfileV2Activity.this.capsulesRow.setAlpha((1.0f - IosgramProfileV2Effects.UtilitiesClamp01(IosgramProfileV2Activity.this.scrollOffsetY / AndroidUtilities.dpf2(110.0f))) * (1.0f - (IosgramProfileV2Activity.this.expandProgress * 0.85f)));
            }
            int iRound2 = Math.round(f2);
            IosgramProfileV2Activity.this.actionButtonsRow.layout(0, iRound2, i5, IosgramProfileV2Activity.this.actionButtonsRow.getMeasuredHeight() + iRound2);
            IosgramProfileV2Activity.this.actionButtonsRow.setAlpha(1.0f - IosgramProfileV2Effects.UtilitiesClamp01((IosgramProfileV2Activity.this.scrollOffsetY - AndroidUtilities.dpf2(60.0f)) / AndroidUtilities.dpf2(115.0f)));
            int iRound3 = Math.round(f4);
            int i7 = measuredHeight + iRound3;
            IosgramProfileV2Activity.this.cardsStack.layout(0, iRound3, i5, i7);
            int iMax = Math.max(Math.round(this.pinnedHeaderBottomY), i7);
            IosgramProfileV2Activity.this.sharedMediaLayout.layout(0, iMax, i5, IosgramProfileV2Activity.this.sharedMediaLayout.getMeasuredHeight() + iMax);
            IosgramProfileV2Activity.this.sharedMediaLayout.setPinnedToTop(iMax <= Math.round(this.pinnedHeaderBottomY) + 1);
            int iRound4 = Math.round(this.rowCenterY - AndroidUtilities.dpf2(22.0f));
            if (IosgramProfileV2Activity.this.backNavBtn.getVisibility() != 8) {
                IosgramProfileV2Activity.this.backNavBtn.layout(AndroidUtilities.dp(16.0f), iRound4, AndroidUtilities.dp(16.0f) + IosgramProfileV2Activity.this.backNavBtn.getMeasuredWidth(), AndroidUtilities.dp(44.0f) + iRound4);
            }
            int iDp = i5 - AndroidUtilities.dp(16.0f);
            if (IosgramProfileV2Activity.this.moreNavBtn.getVisibility() != 8) {
                int measuredWidth2 = IosgramProfileV2Activity.this.moreNavBtn.getMeasuredWidth();
                IosgramProfileV2Activity.this.moreNavBtn.layout(iDp - measuredWidth2, iRound4, iDp, AndroidUtilities.dp(44.0f) + iRound4);
                iDp -= measuredWidth2 + AndroidUtilities.dp(8.0f);
            }
            if (IosgramProfileV2Activity.this.editNavBtn.getVisibility() != 8) {
                IosgramProfileV2Activity.this.editNavBtn.layout(iDp - IosgramProfileV2Activity.this.editNavBtn.getMeasuredWidth(), iRound4, iDp, AndroidUtilities.dp(44.0f) + iRound4);
                iDp -= IosgramProfileV2Activity.this.editNavBtn.getMeasuredWidth() + AndroidUtilities.dp(8.0f);
            }
            final IosgramProfileV2Views.GlassNavButton leftNav = IosgramProfileV2Activity.this.myProfile ? IosgramProfileV2Activity.this.storyNavBtn : IosgramProfileV2Activity.this.searchNavBtn;
            if (leftNav != null && leftNav.getVisibility() != 8) {
                leftNav.layout(iDp - leftNav.getMeasuredWidth(), iRound4, iDp, AndroidUtilities.dp(44.0f) + iRound4);
            }
            float fComputeCollapseProgress = computeCollapseProgress();
            if (!IosgramProfileV2Activity.this.myProfile && IosgramProfileV2Activity.this.searchNavBtn != null) {
                // ProfileScreen.swift: the media search button appears at collapse >= 0.98 and hides again below 0.5
                final boolean wasShown = IosgramProfileV2Activity.this.searchNavShown;
                if (fComputeCollapseProgress >= 0.98f) {
                    IosgramProfileV2Activity.this.searchNavShown = true;
                } else if (fComputeCollapseProgress < 0.5f) {
                    IosgramProfileV2Activity.this.searchNavShown = false;
                }
                if (wasShown != IosgramProfileV2Activity.this.searchNavShown) {
                    final View sb = IosgramProfileV2Activity.this.searchNavBtn;
                    final boolean show = IosgramProfileV2Activity.this.searchNavShown;
                    sb.post(() -> sb.animate().alpha(show ? 1.0f : 0.0f).scaleX(show ? 1.0f : 0.6f).scaleY(show ? 1.0f : 0.6f)
                        .setDuration(220).setInterpolator(org.telegram.ui.Components.CubicBezierInterpolator.EASE_OUT_QUINT)
                        .setUpdateListener(a -> invalidate()).start());
                }
            }
            float fCurrentColorPresence = IosgramProfileV2Activity.this.backdropView.currentColorPresence();
            float fMax2 = Math.max(fCurrentColorPresence, IosgramProfileV2Activity.this.expandProgress);
            IosgramProfileV2Activity.this.backNavBtn.setOverColorAmount(fMax2);
            IosgramProfileV2Activity.this.editNavBtn.setOverColorAmount(fMax2);
            IosgramProfileV2Activity.this.moreNavBtn.setOverColorAmount(fMax2);
            if (IosgramProfileV2Activity.this.storyNavBtn != null) IosgramProfileV2Activity.this.storyNavBtn.setOverColorAmount(fMax2);
            if (IosgramProfileV2Activity.this.searchNavBtn != null) IosgramProfileV2Activity.this.searchNavBtn.setOverColorAmount(fMax2);
            IosgramProfileV2Activity.this.musicIslandView.setOverColorAmount(fCurrentColorPresence);
            IosgramProfileV2Activity.this.balanceCapsuleView.setOverColorAmount(fCurrentColorPresence);
            IosgramProfileV2Activity.this.actionButtonsRow.setOverColorAmount(fCurrentColorPresence);
            IosgramProfileV2Activity.this.backdropView.updateGeometry(f * 0.5f, (this.rowCenterY + AndroidUtilities.dpf2(50.0f)) - (IosgramProfileV2Activity.this.scrollOffsetY * 0.45f), f4, fComputeCollapseProgress, IosgramProfileV2Activity.this.expandProgress);
        }

        private float computeCollapseProgress() {
            return IosgramProfileV2Effects.UtilitiesClamp01(IosgramProfileV2Activity.this.scrollOffsetY / Math.min(AndroidUtilities.dpf2(190.0f), Math.max(AndroidUtilities.dpf2(150.0f), this.restFirstCardTopY - this.pinnedHeaderBottomY)));
        }

                                                @Override // android.view.ViewGroup, android.view.View
        // 33e: ported from Vineflower (jadx duplicated the tail and lost the front/back gift hemisphere flag)
        protected void dispatchDraw(Canvas var1) {
           int var14 = this.getWidth();
           int var12 = this.getHeight();
           if (var14 > 0 && var12 > 0) {
              boolean var15 = Theme.isCurrentThemeDark();
              final int pageBg = IosgramProfileV2Activity.this.resolvePageBackgroundColor();
              var1.drawColor(pageBg);
              this.drawChild(var1, IosgramProfileV2Activity.this.backdropView, this.getDrawingTime());
              IosgramProfileV2Effects.resolveIslandRect(this, var14, this.islandRect);
              float var6 = IosgramProfileV2Effects.UtilitiesClamp01(IosgramProfileV2Activity.this.scrollOffsetY / AndroidUtilities.dpf2(135.0F));
              float var8 = var14;
              float var5 = var8 * 0.5F;
              float var9 = this.rowCenterY + AndroidUtilities.dpf2(50.0F);
              // ProfileHeaderMetrics.avatarSize = 120pt -> 60dp radius at rest.
              float var4 = AndroidUtilities.dpf2(60.0F);
              float var2;
              if (IosgramProfileV2Activity.this.backdropView != null) {
                 var2 = IosgramProfileV2Activity.this.backdropView.getAvatarBeatScale();
              } else {
                 var2 = 1.0F;
              }
              final float bounceOffset = IosgramProfileV2Activity.this.giftOrbits != null
                 ? IosgramProfileV2Activity.this.giftOrbits.getAvatarBounceOffset() * (1.0F - var6)
                 : 0.0F;
              float var7 = IosgramProfileV2Effects.lerp(var9, this.islandRect.centerY(), var6) + bounceOffset;
              float var3 = IosgramProfileV2Effects.suctionAvatarScale(var6) * var4 * var2;
              final boolean hasRealNft = IosgramProfileV2Activity.this.giftOrbits != null && IosgramProfileV2Activity.this.giftOrbits.hasGifts();
              final boolean hasDecor = !hasRealNft && IosgramProfileV2Activity.this.decorativeGifts != null && IosgramProfileV2Activity.this.decorativeGifts.isActive();
              final boolean overColor = IosgramProfileV2Activity.this.backdropView != null && IosgramProfileV2Activity.this.backdropView.hasHeaderColor();
              if (hasRealNft) {
                 float var11 = this.rowCenterY;
                 float var10 = AndroidUtilities.dpf2(36.0F);
                 if (IosgramProfileV2Activity.this.backdropView != null) {
                    IosgramProfileV2Activity.this.giftOrbits.setClubPulse(
                       IosgramProfileV2Activity.this.backdropView.getClubFactor(),
                       IosgramProfileV2Activity.this.backdropView.getClubBass(),
                       IosgramProfileV2Activity.this.backdropView.getClubBeat()
                    );
                 }
                 IosgramProfileV2Activity.this.giftOrbits.stepAndProject(var5, var9 - IosgramProfileV2Activity.this.scrollOffsetY * 0.35F, var4, var11 + var10, var6, IosgramProfileV2Activity.this.expandProgress);
                 if (IosgramProfileV2Activity.this.backdropView != null) {
                    IosgramProfileV2Activity.this.giftOrbits.fillClubDrops(IosgramProfileV2Activity.this.backdropView);
                 }
                 IosgramProfileV2Activity.this.giftOrbits.drawHemisphere(var1, false);
              } else if (hasDecor) {
                 float var11 = this.rowCenterY;
                 float var10 = AndroidUtilities.dpf2(36.0F);
                 if (IosgramProfileV2Activity.this.backdropView != null) {
                    IosgramProfileV2Activity.this.decorativeGifts.setClubPulse(
                       IosgramProfileV2Activity.this.backdropView.getClubFactor(),
                       IosgramProfileV2Activity.this.backdropView.getClubBass(),
                       IosgramProfileV2Activity.this.backdropView.getClubBeat()
                    );
                 }
                 IosgramProfileV2Activity.this.decorativeGifts.stepAndProject(var5, var9 - IosgramProfileV2Activity.this.scrollOffsetY * 0.35F, var4, var11 + var10, var6, IosgramProfileV2Activity.this.expandProgress);
                 if (IosgramProfileV2Activity.this.backdropView != null) {
                    IosgramProfileV2Activity.this.decorativeGifts.fillClubDrops(IosgramProfileV2Activity.this.backdropView);
                 }
                 IosgramProfileV2Activity.this.decorativeGifts.drawHemisphere(var1, false, var15, overColor);
              } else if (IosgramProfileV2Activity.this.backdropView != null) {
                 IosgramProfileV2Activity.this.backdropView.setClubGiftDrops(0, null, null);
              }

              long var17 = this.getDrawingTime();
              if (IosgramProfileV2Activity.this.capsulesRow.getVisibility() == 0) {
                 this.drawChild(var1, IosgramProfileV2Activity.this.capsulesRow, var17);
              }

              if (IosgramProfileV2Activity.this.actionButtonsRow.getVisibility() == 0) {
                 this.drawChild(var1, IosgramProfileV2Activity.this.actionButtonsRow, var17);
              }

              this.drawChild(var1, IosgramProfileV2Activity.this.cardsStack, var17);
              this.drawChild(var1, IosgramProfileV2Activity.this.sharedMediaLayout, var17);
              float var38 = IosgramProfileV2Effects.UtilitiesClamp01((this.computeCollapseProgress() - 0.68F) / 0.28F) * (1.0F - IosgramProfileV2Activity.this.expandProgress);
              if (var38 > 0.005F) {
                 if (var15) {
                    var12 = -535423464;
                 } else {
                    var12 = -386270725;
                 }

                 this.pinnedBarPaint.setColor(ColorUtils.setAlphaComponent(var12, (int)(Color.alpha(var12) * var38)));
                 var1.drawRect(0.0F, 0.0F, var8, this.pinnedHeaderBottomY, this.pinnedBarPaint);
                 Paint var19 = this.pinnedLinePaint;
                 if (var15) {
                    var12 = 704643071;
                 } else {
                    var12 = 402653184;
                 }

                 var19.setColor(ColorUtils.setAlphaComponent(var12, (int)(45.0F * var38)));
                 var38 = this.pinnedHeaderBottomY;
                 var1.drawLine(0.0F, var38, var8, var38, this.pinnedLinePaint);
              }

              if (IosgramProfileV2Activity.this.expandProgress > 0.005F) {
                 // ProfilePhoto.swift: growth leads expansion (x + 0.8x(1 - x)); top corners meet screen, bottom squares off.
                 final float exp = IosgramProfileV2Activity.this.expandProgress;
                 final float growth = IosgramProfileV2Effects.UtilitiesClamp01(IosgramProfileV2Effects.profilePhotoGrowth(exp));
                 final float avLeft = var5 - var4;
                 final float avTop = var9 - var4;
                 final float avDiam = var4 * 2.0F;
                 var3 = IosgramProfileV2Effects.lerp(avLeft, 0.0F, growth);
                 var6 = IosgramProfileV2Effects.lerp(avTop, 0.0F, growth);
                 var5 = IosgramProfileV2Effects.lerp(avLeft + avDiam, var8, growth);
                 var7 = IosgramProfileV2Effects.lerp(avTop + avDiam, var8, growth);
                 final float cornerFrac = (IosgramProfileV2Activity.this.currentChat != null && ChatObject.isForum(IosgramProfileV2Activity.this.currentChat)) ? 0.25F : 0.5F;
                 final float curR = (var5 - var3) * cornerFrac;
                 final float topR = IosgramProfileV2Effects.lerp(curR, Math.min(curR, AndroidUtilities.dpf2(26.0F)), IosgramProfileV2Effects.UtilitiesClamp01(exp));
                 final float botR = curR * (1.0F - IosgramProfileV2Effects.UtilitiesClamp01(exp));
                 this.photoCornerRadii[0] = topR;
                 this.photoCornerRadii[1] = topR;
                 this.photoCornerRadii[2] = topR;
                 this.photoCornerRadii[3] = topR;
                 this.photoCornerRadii[4] = botR;
                 this.photoCornerRadii[5] = botR;
                 this.photoCornerRadii[6] = botR;
                 this.photoCornerRadii[7] = botR;
                 this.photoClipRect.set(var3, var6, var5, var7);
                 this.photoClipPath.rewind();
                 this.photoClipPath.addRoundRect(this.photoClipRect, this.photoCornerRadii, Path.Direction.CW);
                 boolean var16 = IosgramProfileV2Activity.this.fullPhotoReceiver.hasBitmapImage() || IosgramProfileV2Activity.this.fullPhotoReceiver.getAnimation() != null;
                 IosgramProfileV2Activity var45 = IosgramProfileV2Activity.this;
                 ImageReceiver var46 = var16 ? var45.fullPhotoReceiver : var45.avatarReceiver;

                 var1.save();
                 var1.clipPath(this.photoClipPath);
                 var46.setRoundRadius(0);
                 var46.setAlpha(1.0F);
                 var46.setImageCoords(var3, var6, var5 - var3, var7 - var6);
                 var46.draw(var1);
                 // Top scrim under status bar and navigation capsules
                 final float topScrimH = (this.pinnedHeaderBottomY + AndroidUtilities.dpf2(42.0F)) * exp;
                 if (topScrimH > 2.0F) {
                    final int topA = Math.round(exp * 115.0F);
                    if (topA != this.lastTopScrimA || Math.abs(topScrimH - this.lastTopScrimH) > 0.5F || Math.abs(var6 - this.lastTopScrimY) > 0.5F) {
                       this.lastTopScrimA = topA;
                       this.lastTopScrimH = topScrimH;
                       this.lastTopScrimY = var6;
                       this.topPhotoScrimPaint.setShader(new LinearGradient(
                          0.0F, var6, 0.0F, var6 + topScrimH,
                          ColorUtils.setAlphaComponent(0xFF000000, topA), 0, Shader.TileMode.CLAMP
                       ));
                    }
                    var1.drawRect(var3, var6, var5, var6 + topScrimH, this.topPhotoScrimPaint);
                 }
                 // Bottom scrim dissolving into name/status & page tail (ProfilePhotoTail)
                 var4 = AndroidUtilities.dpf2(188.0F) * exp;
                 if (var4 > 2.0F) {
                    Paint var47 = this.photoScrimPaint;
                    var4 = var7 - var4;
                    final int scrimAlpha = (int)(exp * 210.0F);
                    final int tailBase = (overColor && IosgramProfileV2Activity.this.backdropView != null)
                       ? IosgramProfileV2Activity.this.backdropView.getEdgeColor()
                       : 0xFF18181A;
                    if (scrimAlpha != this.lastScrimAlpha || Math.abs(var4 - this.lastScrimTop) > 0.5F || Math.abs(var7 - this.lastScrimBottom) > 0.5F) {
                       this.lastScrimAlpha = scrimAlpha;
                       this.lastScrimTop = var4;
                       this.lastScrimBottom = var7;
                       var47.setShader(
                          new LinearGradient(
                             0.0F, var4, 0.0F, var7, 0, ColorUtils.setAlphaComponent(tailBase, scrimAlpha), Shader.TileMode.CLAMP
                          )
                       );
                    }
                    var1.drawRect(var3, var4, var5, var7, this.photoScrimPaint);
                 }
                 var1.restore();
                 // ProfilePhotoTail soft continuation below the expanded photo square
                 final float tailH = AndroidUtilities.dpf2(110.0F) * IosgramProfileV2Effects.UtilitiesClamp01((exp - 0.12F) / 0.55F);
                 if (tailH > 2.0F) {
                    final int tailBase = (overColor && IosgramProfileV2Activity.this.backdropView != null)
                       ? IosgramProfileV2Activity.this.backdropView.getEdgeColor()
                       : pageBg;
                    final int tailA = Math.round(exp * 210.0F);
                    if (tailA != this.lastTailA || tailBase != this.lastTailBase || pageBg != this.lastTailBg
                          || Math.abs(tailH - this.lastTailH) > 0.5F || Math.abs(var7 - this.lastTailY) > 0.5F) {
                       this.lastTailA = tailA;
                       this.lastTailBase = tailBase;
                       this.lastTailBg = pageBg;
                       this.lastTailH = tailH;
                       this.lastTailY = var7;
                       this.photoTailPaint.setShader(new LinearGradient(
                          0.0F, var7, 0.0F, var7 + tailH,
                          ColorUtils.setAlphaComponent(tailBase, tailA),
                          ColorUtils.setAlphaComponent(pageBg, 0),
                          Shader.TileMode.CLAMP
                       ));
                    }
                    var1.drawRect(0.0F, var7, var8, var7 + tailH, this.photoTailPaint);
                 }
              } else if (var6 < 0.995F && var3 > 0.5F) {
                 StoriesController var48 = IosgramProfileV2Activity.this.getMessagesController().getStoriesController();
                 if (!IosgramProfileV2Activity.this.myProfile && var48.hasUnreadStories(IosgramProfileV2Activity.this.dialogId) && var6 < 0.5F) {
                    var8 = IosgramProfileV2Effects.UtilitiesClamp01(var6 / 0.45F);
                    this.storyRingPaint.setStrokeWidth(AndroidUtilities.dpf2(2.4F));
                    if (Math.abs(var5 - this.lastRingCx) > 0.5F || Math.abs(var7 - this.lastRingCy) > 0.5F || Math.abs(var3 - this.lastRingR) > 0.5F) {
                       this.lastRingCx = var5;
                       this.lastRingCy = var7;
                       this.lastRingR = var3;
                       this.storyRingPaint.setShader(
                          new LinearGradient(var5 - var3, var7 - var3, var5 + var3, var7 + var3, this.storyRingColors, null, Shader.TileMode.CLAMP)
                       );
                    }
                    this.storyRingPaint.setAlpha((int)((1.0F - var8) * 255.0F));
                    var1.drawCircle(var5, var7, var3 + AndroidUtilities.dpf2(3.8F), this.storyRingPaint);
                 }

                 Path var53 = this.suctionPath;
                 Paint var21 = this.suctionBlackPaint;
                 RectF var50 = this.islandRect;
                 boolean var13 = false;
                 IosgramProfileV2Effects.drawSuctionNeck(var1, var53, var21, var50, var5, var7, var4, var6);
                 boolean var44 = var13;
                 if (IosgramProfileV2Activity.this.currentChat != null) {
                    var44 = var13;
                    if (ChatObject.isForum(IosgramProfileV2Activity.this.currentChat)) {
                       var44 = true;
                    }
                 }

                 ImageReceiver var51 = IosgramProfileV2Activity.this.avatarReceiver;
                 if (var44) {
                    var4 = var3 * 0.5F;
                 } else {
                    var4 = var3;
                 }

                 var51.setRoundRadius(Math.round(var4));
                 IosgramProfileV2Activity.this.avatarReceiver.setAlpha(1.0F - IosgramProfileV2Effects.UtilitiesClamp01((var6 - 0.88F) / 0.12F));
                 ImageReceiver var52 = IosgramProfileV2Activity.this.avatarReceiver;
                 var4 = var5 - var3;
                 var8 = var7 - var3;
                 var9 = var3 * 2.0F;
                 var52.setImageCoords(var4, var8, var9, var9);
                 IosgramProfileV2Activity.this.avatarReceiver.draw(var1);
                 var6 = IosgramProfileV2Effects.suctionDarkenAlpha(var6);
                 if (var6 > 0.01F) {
                    this.suctionBlackPaint.setColor(-16777216);
                    this.suctionBlackPaint.setAlpha((int)(var6 * 255.0F));
                    this.avatarDrawRect.set(var4, var8, var5 + var3, var7 + var3);
                    var4 = var3;
                    if (var44) {
                       var4 = var3 * 0.5F;
                    }

                    var1.drawRoundRect(this.avatarDrawRect, var4, var4, this.suctionBlackPaint);
                 }
              }

              if (hasRealNft) {
                 if (IosgramProfileV2Activity.this.expandProgress <= 0.005F && var3 > 2.0F && (IosgramProfileV2Activity.this.currentChat == null || !ChatObject.isForum(IosgramProfileV2Activity.this.currentChat))) {
                    IosgramProfileV2Activity.this.giftOrbits.drawAvatarRimLight(var1, var5, var7, var3, 1.0F);
                 }
                 IosgramProfileV2Activity.this.giftOrbits.drawHemisphere(var1, true);
              } else if (hasDecor) {
                 if (IosgramProfileV2Activity.this.expandProgress <= 0.005F && var3 > 2.0F && (IosgramProfileV2Activity.this.currentChat == null || !ChatObject.isForum(IosgramProfileV2Activity.this.currentChat))) {
                    IosgramProfileV2Activity.this.decorativeGifts.drawAvatarRimLight(var1, var5, var7, var3, 1.0F);
                 }
                 IosgramProfileV2Activity.this.decorativeGifts.drawHemisphere(var1, true, var15, overColor);
              }

              this.drawMorphingTitleAndStatus(var1, var14, var15);
              if (IosgramProfileV2Activity.this.backNavBtn.getVisibility() == 0) {
                 this.drawChild(var1, IosgramProfileV2Activity.this.backNavBtn, var17);
              }

              if (IosgramProfileV2Activity.this.editNavBtn.getVisibility() == 0) {
                 this.drawChild(var1, IosgramProfileV2Activity.this.editNavBtn, var17);
              }

              if (IosgramProfileV2Activity.this.moreNavBtn.getVisibility() == 0) {
                 this.drawChild(var1, IosgramProfileV2Activity.this.moreNavBtn, var17);
              }

              if (IosgramProfileV2Activity.this.storyNavBtn != null && IosgramProfileV2Activity.this.storyNavBtn.getVisibility() == 0) {
                 this.drawChild(var1, IosgramProfileV2Activity.this.storyNavBtn, var17);
              }

              if (IosgramProfileV2Activity.this.searchNavBtn != null && IosgramProfileV2Activity.this.searchNavBtn.getVisibility() == 0 && IosgramProfileV2Activity.this.searchNavBtn.getAlpha() > 0.01f) {
                 this.drawChild(var1, IosgramProfileV2Activity.this.searchNavBtn, var17);
              }

              if (var2 > 1.001F && this.isAttachedToWindow() && this.getVisibility() == View.VISIBLE
                      && this.getWindowVisibility() == View.VISIBLE
                      && org.telegram.messenger.ApplicationLoader.isScreenOn
                      && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
                 this.postInvalidateDelayed(50L);
              }
           }
        }

        private void drawMorphingTitleAndStatus(Canvas canvas, int i, boolean z) {
            int iAccent;
            String strResolvePeerTitle = IosgramProfileV2Activity.this.resolvePeerTitle();
            boolean[] zArr = new boolean[1];
            String strResolvePeerStatus = IosgramProfileV2Activity.this.resolvePeerStatus(zArr);
            float fDp = AndroidUtilities.dp(16.0f);
            if (IosgramProfileV2Activity.this.backNavBtn.getVisibility() == 0) {
                fDp = IosgramProfileV2Activity.this.backNavBtn.getRight() + AndroidUtilities.dp(10.0f);
            }
            float fDp2 = AndroidUtilities.dp(16.0f);
            int visibility = IosgramProfileV2Activity.this.editNavBtn.getVisibility();
            IosgramProfileV2Activity iosgramProfileV2Activity = IosgramProfileV2Activity.this;
            if (visibility == 0) {
                fDp2 = Math.max(fDp2, (i - iosgramProfileV2Activity.editNavBtn.getLeft()) + AndroidUtilities.dp(10.0f));
            } else if (iosgramProfileV2Activity.moreNavBtn.getVisibility() == 0) {
                fDp2 = Math.max(fDp2, (i - IosgramProfileV2Activity.this.moreNavBtn.getLeft()) + AndroidUtilities.dp(10.0f));
            }
            if (IosgramProfileV2Activity.this.storyNavBtn != null && IosgramProfileV2Activity.this.storyNavBtn.getVisibility() == 0) {
                fDp2 = Math.max(fDp2, (i - IosgramProfileV2Activity.this.storyNavBtn.getLeft()) + AndroidUtilities.dp(10.0f));
            } else if (IosgramProfileV2Activity.this.searchNavShown && IosgramProfileV2Activity.this.searchNavBtn != null) {
                fDp2 = Math.max(fDp2, (i - IosgramProfileV2Activity.this.searchNavBtn.getLeft()) + AndroidUtilities.dp(10.0f));
            }
            float f = i;
            float fMax = Math.max(AndroidUtilities.dp(90.0f), f - (Math.max(fDp, fDp2) * 2.0f));
            float fUtilitiesClamp01 = IosgramProfileV2Effects.UtilitiesClamp01((IosgramProfileV2Activity.this.scrollOffsetY - AndroidUtilities.dpf2(95.0f)) / AndroidUtilities.dpf2(60.0f)) * (1.0f - IosgramProfileV2Activity.this.expandProgress);
            float f2 = (3.0f - (fUtilitiesClamp01 * 2.0f)) * fUtilitiesClamp01 * fUtilitiesClamp01;
            float fLerp = IosgramProfileV2Effects.lerp(IosgramProfileV2Effects.lerp((this.rowCenterY + AndroidUtilities.dpf2(135.0f)) - (IosgramProfileV2Activity.this.scrollOffsetY * 0.72f), f - AndroidUtilities.dpf2(54.0f), IosgramProfileV2Activity.this.expandProgress), this.rowCenterY - AndroidUtilities.dpf2(7.0f), f2);
            float fLerp2 = IosgramProfileV2Effects.lerp(AndroidUtilities.dpf2(26.0f), AndroidUtilities.dpf2(17.0f), f2);
            float fCurrentColorPresence = IosgramProfileV2Activity.this.backdropView.currentColorPresence();
            int iBlendARGB = ColorUtils.blendARGB(ColorUtils.blendARGB(z ? -1 : -16777216, -1, Math.max(fCurrentColorPresence, IosgramProfileV2Activity.this.expandProgress)), z ? -1 : -16777216, f2);
            IosFonts.paintSetTextSize(this.namePaint, fLerp2);
            this.namePaint.setColor(iBlendARGB);
            float fLerp3 = IosgramProfileV2Effects.lerp(i - AndroidUtilities.dp(40.0f), fMax, f2);
            final long statusId = resolveEmojiStatusId();
            if (statusId != this.emojiStatusDocId) {
                this.emojiStatusDocId = statusId;
                if (statusId != 0) {
                    emojiStatus().set(statusId, true);
                } else if (this.emojiStatusDrawable != null) {
                    this.emojiStatusDrawable.set((Drawable) null, false);
                }
            }
            final float emojiSize = IosgramProfileV2Effects.lerp(AndroidUtilities.dpf2(24.0f), AndroidUtilities.dpf2(17.0f), f2);
            final float emojiGap = AndroidUtilities.dpf2(5.0f);
            if (statusId != 0) {
                fLerp3 = Math.max(AndroidUtilities.dp(60.0f), fLerp3 - emojiSize - emojiGap);
            }
            if (f2 < 0.35f && IosgramProfileV2Activity.this.expandProgress < 0.5f && this.namePaint.measureText(strResolvePeerTitle) > fLerp3) {
                StaticLayout staticLayoutBuild = StaticLayout.Builder.obtain(strResolvePeerTitle, 0, strResolvePeerTitle.length(), this.namePaint, Math.max(AndroidUtilities.dp(80.0f), (int) fLerp3)).setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build();
                final float tx = (i - staticLayoutBuild.getWidth()) * 0.5f;
                final float ty = fLerp - (staticLayoutBuild.getHeight() * 0.5f);
                canvas.save();
                canvas.translate(tx, ty);
                staticLayoutBuild.draw(canvas);
                canvas.restore();
                if (statusId != 0 && this.emojiStatusDrawable != null && staticLayoutBuild.getLineCount() > 0) {
                    final int lastLine = staticLayoutBuild.getLineCount() - 1;
                    final float ex = Math.min(i - emojiSize - AndroidUtilities.dp(8), tx + staticLayoutBuild.getLineRight(lastLine) + emojiGap);
                    final float ey = ty + (staticLayoutBuild.getLineTop(lastLine) + staticLayoutBuild.getLineBottom(lastLine)) * 0.5f;
                    this.emojiStatusDrawable.setColor(ColorUtils.blendARGB(IosColors.accent(), iBlendARGB, Math.max(fCurrentColorPresence, IosgramProfileV2Activity.this.expandProgress)));
                    this.emojiStatusDrawable.setBounds((int) ex, (int) (ey - emojiSize / 2f), (int) (ex + emojiSize), (int) (ey + emojiSize / 2f));
                    this.emojiStatusDrawable.draw(canvas);
                }
            } else {
                CharSequence charSequenceEllipsize = TextUtils.ellipsize(strResolvePeerTitle, this.namePaint, fLerp3, TextUtils.TruncateAt.END);
                final float nameW = this.namePaint.measureText(charSequenceEllipsize, 0, charSequenceEllipsize.length());
                float fMeasureText = (f - nameW - (statusId != 0 ? emojiSize + emojiGap : 0)) * 0.5f;
                canvas.drawText(charSequenceEllipsize, 0, charSequenceEllipsize.length(), fMeasureText, fLerp - ((this.namePaint.descent() + this.namePaint.ascent()) * 0.5f), this.namePaint);
                if (statusId != 0 && this.emojiStatusDrawable != null) {
                    final float ex = fMeasureText + nameW + emojiGap;
                    this.emojiStatusDrawable.setColor(ColorUtils.blendARGB(IosColors.accent(), iBlendARGB, Math.max(fCurrentColorPresence, IosgramProfileV2Activity.this.expandProgress)));
                    this.emojiStatusDrawable.setBounds((int) ex, (int) (fLerp - emojiSize / 2f), (int) (ex + emojiSize), (int) (fLerp + emojiSize / 2f));
                    this.emojiStatusDrawable.draw(canvas);
                }
            }
            if (TextUtils.isEmpty(strResolvePeerStatus)) {
                return;
            }
            float fLerp4 = IosgramProfileV2Effects.lerp(IosgramProfileV2Effects.lerp((this.rowCenterY + AndroidUtilities.dpf2(165.0f)) - (IosgramProfileV2Activity.this.scrollOffsetY * 0.72f), f - AndroidUtilities.dpf2(26.0f), IosgramProfileV2Activity.this.expandProgress), this.rowCenterY + AndroidUtilities.dpf2(10.5f), f2);
            float fLerp5 = IosgramProfileV2Effects.lerp(AndroidUtilities.dpf2(15.5f), AndroidUtilities.dpf2(11.5f), f2);
            if (zArr[0]) {
                iAccent = IosColors.accent();
            } else {
                iAccent = z ? -1712591883 : -1724105661;
            }
            // ProfileBackdrop.swift profileStatusColor: collectible textColor @ 0.75, profile color white @ 0.60, over photo white @ 0.85.
            final int overColorStatus;
            if (IosgramProfileV2Activity.this.expandProgress > fCurrentColorPresence) {
                overColorStatus = ColorUtils.setAlphaComponent(Color.WHITE, 217);
            } else if (IosgramProfileV2Activity.this.collectibleStatusTextColor != 0) {
                overColorStatus = ColorUtils.setAlphaComponent(IosgramProfileV2Activity.this.collectibleStatusTextColor, 191);
            } else {
                overColorStatus = ColorUtils.setAlphaComponent(Color.WHITE, 153);
            }
            int iBlendARGB2 = ColorUtils.blendARGB(ColorUtils.blendARGB(iAccent, overColorStatus, Math.max(fCurrentColorPresence, IosgramProfileV2Activity.this.expandProgress)), iAccent, f2);
            IosFonts.paintSetTextSize(this.statusPaint, fLerp5);
            this.statusPaint.setColor(iBlendARGB2);
            final boolean when = isLastSeenHidden() && f2 < 0.5f && IosgramProfileV2Activity.this.expandProgress < 0.5f;
            final String whenText = IosgramConfig.t("когда?", "when?");
            float chipW = 0, chipTextW = 0;
            if (when) {
                chipTextW = this.statusPaint.measureText(whenText);
                chipW = chipTextW + AndroidUtilities.dpf2(16.0f);
            }
            CharSequence charSequenceEllipsize2 = TextUtils.ellipsize(strResolvePeerStatus, this.statusPaint, when ? Math.max(AndroidUtilities.dp(40.0f), fLerp3 - chipW - AndroidUtilities.dpf2(6.0f)) : fLerp3, TextUtils.TruncateAt.END);
            final float statusW = this.statusPaint.measureText(charSequenceEllipsize2, 0, charSequenceEllipsize2.length());
            final float sx = (f - statusW - (when ? chipW + AndroidUtilities.dpf2(6.0f) : 0)) * 0.5f;
            final float baseY = fLerp4 - ((this.statusPaint.descent() + this.statusPaint.ascent()) * 0.5f);
            canvas.drawText(charSequenceEllipsize2, 0, charSequenceEllipsize2.length(), sx, baseY, this.statusPaint);
            this.whenChipVisible = when;
            if (when) {
                final float cx0 = sx + statusW + AndroidUtilities.dpf2(6.0f);
                final float ch = fLerp5 + AndroidUtilities.dpf2(7.0f);
                this.whenChipRect.set(cx0, fLerp4 - ch / 2f, cx0 + chipW, fLerp4 + ch / 2f);
                final float presence = Math.max(fCurrentColorPresence, IosgramProfileV2Activity.this.expandProgress);
                this.whenChipPaint.setColor(ColorUtils.blendARGB(z ? 0x33FFFFFF : 0x1A000000, 0x33FFFFFF, presence));
                this.whenChipPaint.setAlpha((int) (this.whenChipPaint.getAlpha() * (1.0f - f2 * 2.0f)));
                canvas.drawRoundRect(this.whenChipRect, ch / 2f, ch / 2f, this.whenChipPaint);
                final int oldColor = this.statusPaint.getColor();
                this.statusPaint.setColor(ColorUtils.blendARGB(z ? -1 : -16777216, -1, presence));
                this.statusPaint.setAlpha((int) (255 * (1.0f - f2 * 2.0f)));
                canvas.drawText(whenText, cx0 + AndroidUtilities.dpf2(8.0f), baseY, this.statusPaint);
                this.statusPaint.setColor(oldColor);
            }
        }

        private boolean isTouchInsideAvatar(float f, float f2) {
            if (IosgramProfileV2Activity.this.expandProgress > 0.5f) {
                return f2 > this.pinnedHeaderBottomY && f2 < ((float) getWidth());
            }
            if (IosgramProfileV2Activity.this.scrollOffsetY > AndroidUtilities.dpf2(85.0f)) {
                return false;
            }
            float width = getWidth() * 0.5f;
            float fDpf2 = (this.rowCenterY + AndroidUtilities.dpf2(50.0f)) - (IosgramProfileV2Activity.this.scrollOffsetY * 0.5f);
            float fDpf3 = AndroidUtilities.dpf2(62.0f);
            float f3 = f - width;
            float f4 = f2 - fDpf2;
            return (f3 * f3) + (f4 * f4) <= fDpf3 * fDpf3;
        }

        private boolean isTouchInsideSharedMedia(float f) {
            return IosgramProfileV2Activity.this.sharedMediaLayout != null && f >= ((float) IosgramProfileV2Activity.this.sharedMediaLayout.getTop());
        }

        @Override // android.view.ViewGroup, android.view.View
        public boolean dispatchTouchEvent(MotionEvent motionEvent) {
            if (motionEvent.getActionMasked() == 0) {
                if (!this.scroller.isFinished()) {
                    this.scroller.abortAnimation();
                }
                boolean z = false;
                this.flinging = false;
                float x = motionEvent.getX();
                this.lastTouchX = x;
                this.downTouchX = x;
                float y = motionEvent.getY();
                this.lastTouchY = y;
                this.downTouchY = y;
                this.expandTouchStartY = y;
                this.draggingScroll = false;
                if (isTouchInsideAvatar(this.downTouchX, y) && (IosgramProfileV2Activity.this.giftOrbits == null || IosgramProfileV2Activity.this.giftOrbits.findHitSlot(this.downTouchX, this.downTouchY) == null)) {
                    z = true;
                }
                this.tapCandidateOnAvatar = z;
                this.tapCandidateOnWhen = this.whenChipVisible && this.whenChipRect.contains(this.downTouchX, this.downTouchY);
            } else if (this.tapCandidateOnWhen) {
                final int am = motionEvent.getActionMasked();
                if (am == 2 && Math.hypot(motionEvent.getX() - this.downTouchX, motionEvent.getY() - this.downTouchY) > this.touchSlop) {
                    this.tapCandidateOnWhen = false;
                } else if (am == 3) {
                    this.tapCandidateOnWhen = false;
                } else if (am == 1) {
                    this.tapCandidateOnWhen = false;
                    if (!this.draggingScroll && this.whenChipVisible && this.whenChipRect.contains(motionEvent.getX(), motionEvent.getY())) {
                        this.tapCandidateOnAvatar = false;
                        super.dispatchTouchEvent(motionEvent);
                        onWhenChipTapped();
                        return true;
                    }
                }
            }
            return super.dispatchTouchEvent(motionEvent);
        }

        @Override // android.view.ViewGroup
        public boolean onInterceptTouchEvent(MotionEvent motionEvent) {
            int actionMasked = motionEvent.getActionMasked();
            float x = motionEvent.getX();
            float y = motionEvent.getY();
            if (y <= this.pinnedHeaderBottomY && (isInsideVisibleView(IosgramProfileV2Activity.this.backNavBtn, x, y) || isInsideVisibleView(IosgramProfileV2Activity.this.editNavBtn, x, y) || isInsideVisibleView(IosgramProfileV2Activity.this.moreNavBtn, x, y) || isInsideVisibleView(IosgramProfileV2Activity.this.storyNavBtn, x, y) || (IosgramProfileV2Activity.this.searchNavShown && isInsideVisibleView(IosgramProfileV2Activity.this.searchNavBtn, x, y)))) {
                return false;
            }
            if (actionMasked == 0 && !isTouchInsideSharedMedia(y)) {
                if (IosgramProfileV2Activity.this.giftOrbits != null && IosgramProfileV2Activity.this.giftOrbits.hasGifts()
                        && IosgramProfileV2Activity.this.giftOrbits.findHitSlot(x, y) != null) {
                    return true;
                }
                final float collapse = IosgramProfileV2Effects.UtilitiesClamp01(IosgramProfileV2Activity.this.scrollOffsetY / AndroidUtilities.dpf2(135.0f));
                if ((IosgramProfileV2Activity.this.giftOrbits == null || !IosgramProfileV2Activity.this.giftOrbits.hasGifts())
                        && IosgramProfileV2Activity.this.decorativeGifts != null
                        && IosgramProfileV2Activity.this.decorativeGifts.hasHitAt(x, y, collapse, IosgramProfileV2Activity.this.expandProgress)) {
                    return true;
                }
            }
            if (!isTouchInsideSharedMedia(this.downTouchY) && actionMasked == 2) {
                float f = x - this.downTouchX;
                float f2 = y - this.downTouchY;
                if (Math.abs(f2) > this.touchSlop && Math.abs(f2) > Math.abs(f) * 1.15f) {
                    this.draggingScroll = true;
                    this.tapCandidateOnAvatar = false;
                    this.lastTouchX = x;
                    this.lastTouchY = y;
                    initOrTrackVelocity(motionEvent);
                    return true;
                }
            }
            return false;
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            MotionEvent motionEvent2;
            VelocityTracker velocityTracker;
            float x = motionEvent.getX();
            float y = motionEvent.getY();
            int actionMasked = motionEvent.getActionMasked();
            final float collapse = IosgramProfileV2Effects.UtilitiesClamp01(IosgramProfileV2Activity.this.scrollOffsetY / AndroidUtilities.dpf2(135.0f));
            if (IosgramProfileV2Activity.this.giftOrbits != null && IosgramProfileV2Activity.this.giftOrbits.hasGifts()) {
                motionEvent2 = motionEvent;
                if (IosgramProfileV2Activity.this.giftOrbits.onTouchEvent(motionEvent2, getWidth() * 0.5f, (this.rowCenterY + AndroidUtilities.dpf2(50.0f)) - (IosgramProfileV2Activity.this.scrollOffsetY * 0.35f), AndroidUtilities.dpf2(60.0f), collapse, IosgramProfileV2Activity.this.expandProgress)) {
                    this.tapCandidateOnAvatar = false;
                    return true;
                }
            } else {
                motionEvent2 = motionEvent;
                if (IosgramProfileV2Activity.this.decorativeGifts != null
                        && IosgramProfileV2Activity.this.decorativeGifts.onTouchEvent(motionEvent2, collapse, IosgramProfileV2Activity.this.expandProgress)) {
                    this.tapCandidateOnAvatar = false;
                    return true;
                }
            }
            initOrTrackVelocity(motionEvent2);
            if (actionMasked == 0) {
                this.lastTouchX = x;
                this.lastTouchY = y;
                return true;
            }
            if (actionMasked == 1) {
                if (!this.draggingScroll && this.tapCandidateOnAvatar && isTouchInsideAvatar(x, y)) {
                    recycleVelocity();
                    IosgramProfileV2Activity.this.onAvatarTapped();
                    return true;
                }
                if (IosgramProfileV2Activity.this.expandProgress > GlassRim.LIGHT_TOP && IosgramProfileV2Activity.this.expandProgress < 1.0f) {
                    // ProfileCollapse settles on distance and velocity, not on a bare fraction of progress.
                    float pull = 0.0f, velocity = 0.0f;
                    if (this.velocityTracker != null) {
                        this.velocityTracker.computeCurrentVelocity(1000, this.maxFlingVel);
                        velocity = -this.velocityTracker.getYVelocity();
                        pull = (this.expandTouchStartY >= 0.0f) ? (this.expandTouchStartY - y) : 0.0f;
                    }
                    IosgramProfileV2Activity iosgramProfileV2Activity = IosgramProfileV2Activity.this;
                    if (IosgramProfileV2Effects.shouldExpandPhoto(pull, velocity)) {
                        iosgramProfileV2Activity.animateExpandTo(1.0f);
                    } else if (IosgramProfileV2Effects.shouldCollapsePhoto(pull, velocity) || iosgramProfileV2Activity.expandProgress < 0.36f) {
                        iosgramProfileV2Activity.animateExpandTo(GlassRim.LIGHT_TOP);
                    } else {
                        iosgramProfileV2Activity.animateExpandTo(iosgramProfileV2Activity.expandProgress < 0.5f ? 0.0f : 1.0f);
                    }
                } else if (this.draggingScroll && (velocityTracker = this.velocityTracker) != null) {
                    velocityTracker.computeCurrentVelocity(1000, this.maxFlingVel);
                    float f = -this.velocityTracker.getYVelocity();
                    if (Math.abs(f) > this.minFlingVel) {
                        startCoordinatedFling((int) f);
                    }
                }
                this.draggingScroll = false;
                this.tapCandidateOnAvatar = false;
                this.expandTouchStartY = -1.0f;
                recycleVelocity();
                return true;
            }
            if (actionMasked != 2) {
                if (actionMasked == 3) {
                    if (IosgramProfileV2Activity.this.expandProgress > GlassRim.LIGHT_TOP && IosgramProfileV2Activity.this.expandProgress < 1.0f) {
                        IosgramProfileV2Activity iosgramProfileV2Activity2 = IosgramProfileV2Activity.this;
                        iosgramProfileV2Activity2.animateExpandTo(iosgramProfileV2Activity2.expandProgress < 0.5f ? 0.0f : 1.0f);
                    }
                    this.draggingScroll = false;
                    this.tapCandidateOnAvatar = false;
                    recycleVelocity();
                    return true;
                }
                return super.onTouchEvent(motionEvent2);
            }
            float f2 = this.lastTouchY - y;
            float f3 = y - this.downTouchY;
            if (!this.draggingScroll && Math.abs(f3) > this.touchSlop && Math.abs(f3) > Math.abs(x - this.downTouchX)) {
                this.draggingScroll = true;
                this.tapCandidateOnAvatar = false;
                if (IosgramProfileV2Activity.this.expandAnimator != null) {
                    IosgramProfileV2Activity.this.expandAnimator.cancel();
                }
            }
            if (this.draggingScroll) {
                applyScrollDelta(f2);
            } else if (IosgramProfileV2Activity.this.giftOrbits != null && IosgramProfileV2Activity.this.giftOrbits.hasGifts()
                    && IosgramProfileV2Activity.this.expandProgress < 0.1f && !isTouchInsideSharedMedia(this.downTouchY)
                    && this.downTouchY < this.restFirstCardTopY
                    && Math.abs(x - this.downTouchX) > this.touchSlop * 0.5f
                    && Math.abs(x - this.downTouchX) > Math.abs(f3) * 1.25f) {
                this.tapCandidateOnAvatar = false;
                IosgramProfileV2Activity.this.giftOrbits.applyHorizontalSpin(x - this.lastTouchX);
            }
            this.lastTouchX = x;
            this.lastTouchY = y;
            return true;
        }

        private void applyScrollDelta(float f) {
            RecyclerListView currentInnerMediaListView;
            if (f != GlassRim.LIGHT_TOP) {
                boolean z = ((IosgramProfileV2Activity.this.currentUser == null || IosgramProfileV2Activity.this.currentUser.photo == null) && (IosgramProfileV2Activity.this.currentChat == null || IosgramProfileV2Activity.this.currentChat.photo == null)) ? false : true;
                if (IosgramProfileV2Activity.this.expandProgress > GlassRim.LIGHT_TOP || (f < GlassRim.LIGHT_TOP && IosgramProfileV2Activity.this.scrollOffsetY <= 0.5f && z)) {
                    float fMax = Math.max(AndroidUtilities.dpf2(160.0f), getWidth() * 0.55f);
                    IosgramProfileV2Activity iosgramProfileV2Activity = IosgramProfileV2Activity.this;
                    iosgramProfileV2Activity.expandProgress = IosgramProfileV2Effects.UtilitiesClamp01(iosgramProfileV2Activity.expandProgress - (f / fMax));
                    requestLayout();
                    invalidate();
                    return;
                }
                if (f > GlassRim.LIGHT_TOP) {
                    float f2 = this.maxHeaderCardsScroll - IosgramProfileV2Activity.this.scrollOffsetY;
                    if (f2 > GlassRim.LIGHT_TOP) {
                        float fMin = Math.min(f, f2);
                        IosgramProfileV2Activity.this.scrollOffsetY += fMin;
                        f -= fMin;
                        requestLayout();
                        invalidate();
                    }
                    if (f <= 0.5f || (currentInnerMediaListView = IosgramProfileV2Activity.this.getCurrentInnerMediaListView()) == null) {
                        return;
                    }
                    currentInnerMediaListView.scrollBy(0, Math.round(f));
                    return;
                }
                RecyclerListView currentInnerMediaListView2 = IosgramProfileV2Activity.this.getCurrentInnerMediaListView();
                if (currentInnerMediaListView2 != null && currentInnerMediaListView2.canScrollVertically(-1)) {
                    currentInnerMediaListView2.scrollBy(0, Math.round(f));
                } else if (IosgramProfileV2Activity.this.scrollOffsetY > GlassRim.LIGHT_TOP) {
                    IosgramProfileV2Activity iosgramProfileV2Activity2 = IosgramProfileV2Activity.this;
                    iosgramProfileV2Activity2.scrollOffsetY = Math.max(GlassRim.LIGHT_TOP, iosgramProfileV2Activity2.scrollOffsetY + f);
                    requestLayout();
                    invalidate();
                }
            }
        }

        private void startCoordinatedFling(int i) {
            this.scroller.forceFinished(true);
            this.lastScrollerY = 0;
            this.flinging = true;
            this.scroller.fling(0, 0, 0, i, 0, 0, -AndroidUtilities.dp(8000.0f), AndroidUtilities.dp(8000.0f));
            postInvalidateOnAnimation();
        }

        @Override // android.view.View
        public void computeScroll() {
            if (this.flinging && this.scroller.computeScrollOffset()) {
                int currY = this.scroller.getCurrY();
                int i = currY - this.lastScrollerY;
                this.lastScrollerY = currY;
                if (i != 0) {
                    applyScrollDelta(i);
                }
                if (!this.scroller.isFinished()) {
                    postInvalidateOnAnimation();
                } else {
                    this.flinging = false;
                }
            }
        }

        void smoothScrollToPinnedMedia() {
            this.scroller.forceFinished(true);
            this.lastScrollerY = 0;
            this.flinging = true;
            int iRound = Math.round(this.maxHeaderCardsScroll - IosgramProfileV2Activity.this.scrollOffsetY);
            if (Math.abs(iRound) > 1) {
                this.scroller.startScroll(0, 0, 0, iRound, IosColorTokens.list_itemBarChart_color2);
                postInvalidateOnAnimation();
            }
        }

        void smoothScrollToTop() {
            RecyclerListView currentInnerMediaListView = IosgramProfileV2Activity.this.getCurrentInnerMediaListView();
            if (currentInnerMediaListView != null) {
                currentInnerMediaListView.scrollToPosition(0);
            }
            if (IosgramProfileV2Activity.this.scrollOffsetY > 1.0f) {
                this.scroller.forceFinished(true);
                this.lastScrollerY = 0;
                this.flinging = true;
                this.scroller.startScroll(0, 0, 0, -Math.round(IosgramProfileV2Activity.this.scrollOffsetY), IosColorTokens.list_itemBarChart_color2);
                postInvalidateOnAnimation();
            }
        }

        public void onNestedScrollAccepted(View view, View view2, int i, int i2) {
            this.nestedHelper.onNestedScrollAccepted(view, view2, i, i2);
            if (!this.scroller.isFinished()) {
                this.scroller.abortAnimation();
            }
            this.flinging = false;
        }

        public void onStopNestedScroll(View view, int i) {
            this.nestedHelper.onStopNestedScroll(view, i);
            if (i == 0) {
                float f = IosgramProfileV2Activity.this.expandProgress;
                float f2 = GlassRim.LIGHT_TOP;
                if (f <= GlassRim.LIGHT_TOP || IosgramProfileV2Activity.this.expandProgress >= 1.0f) {
                    return;
                }
                IosgramProfileV2Activity iosgramProfileV2Activity = IosgramProfileV2Activity.this;
                if (iosgramProfileV2Activity.expandProgress >= 0.36f) {
                    f2 = 1.0f;
                }
                iosgramProfileV2Activity.animateExpandTo(f2);
            }
        }

        public void onNestedPreScroll(View view, int i, int i2, int[] iArr, int i3) {
            if (i2 == 0 || i2 <= 0) {
                return;
            }
            if (IosgramProfileV2Activity.this.expandProgress > GlassRim.LIGHT_TOP) {
                if (i3 == 0) {
                    float fMax = Math.max(AndroidUtilities.dpf2(160.0f), getWidth() * 0.55f);
                    IosgramProfileV2Activity iosgramProfileV2Activity = IosgramProfileV2Activity.this;
                    iosgramProfileV2Activity.expandProgress = IosgramProfileV2Effects.UtilitiesClamp01(iosgramProfileV2Activity.expandProgress - (i2 / fMax));
                    iArr[1] = i2;
                    requestLayout();
                    invalidate();
                    return;
                }
                return;
            }
            float f = this.maxHeaderCardsScroll - IosgramProfileV2Activity.this.scrollOffsetY;
            if (f > 0.5f) {
                int iMin = (int) Math.min(i2, Math.ceil(f));
                IosgramProfileV2Activity iosgramProfileV2Activity2 = IosgramProfileV2Activity.this;
                iosgramProfileV2Activity2.scrollOffsetY = Math.min(this.maxHeaderCardsScroll, iosgramProfileV2Activity2.scrollOffsetY + iMin);
                iArr[1] = iMin;
                requestLayout();
                invalidate();
            }
        }

        public void onNestedScroll(View view, int i, int i2, int i3, int i4, int i5, int[] iArr) {
            if (i4 < 0) {
                if (IosgramProfileV2Activity.this.scrollOffsetY > GlassRim.LIGHT_TOP) {
                    float fMax = Math.max(i4, -IosgramProfileV2Activity.this.scrollOffsetY);
                    IosgramProfileV2Activity iosgramProfileV2Activity = IosgramProfileV2Activity.this;
                    iosgramProfileV2Activity.scrollOffsetY = Math.max(GlassRim.LIGHT_TOP, iosgramProfileV2Activity.scrollOffsetY + fMax);
                    iArr[1] = Math.round(fMax);
                    requestLayout();
                    invalidate();
                    return;
                }
                if (i5 == 0) {
                    if ((IosgramProfileV2Activity.this.currentUser == null || IosgramProfileV2Activity.this.currentUser.photo == null) && (IosgramProfileV2Activity.this.currentChat == null || IosgramProfileV2Activity.this.currentChat.photo == null)) {
                        return;
                    }
                    float fMax2 = Math.max(AndroidUtilities.dpf2(160.0f), getWidth() * 0.55f);
                    IosgramProfileV2Activity iosgramProfileV2Activity2 = IosgramProfileV2Activity.this;
                    iosgramProfileV2Activity2.expandProgress = IosgramProfileV2Effects.UtilitiesClamp01(iosgramProfileV2Activity2.expandProgress - (i4 / fMax2));
                    iArr[1] = i4;
                    requestLayout();
                    invalidate();
                }
            }
        }

        public void onNestedScroll(View view, int i, int i2, int i3, int i4, int i5) {
            onNestedScroll(view, i, i2, i3, i4, i5, new int[2]);
        }

        @Override // android.view.ViewGroup, android.view.ViewParent
        public boolean onNestedPreFling(View view, float f, float f2) {
            if (f2 <= GlassRim.LIGHT_TOP || IosgramProfileV2Activity.this.scrollOffsetY >= this.maxHeaderCardsScroll - 1.0f) {
                return false;
            }
            startCoordinatedFling((int) f2);
            return true;
        }

        @Override // android.view.ViewGroup
        public int getNestedScrollAxes() {
            return this.nestedHelper.getNestedScrollAxes();
        }

        private boolean isInsideVisibleView(View view, float f, float f2) {
            return view != null && view.getVisibility() == 0 && f >= ((float) view.getLeft()) && f <= ((float) view.getRight()) && f2 >= ((float) view.getTop()) && f2 <= ((float) view.getBottom());
        }

        private void initOrTrackVelocity(MotionEvent motionEvent) {
            VelocityTracker velocityTrackerObtain = this.velocityTracker;
            if (velocityTrackerObtain == null) {
                velocityTrackerObtain = VelocityTracker.obtain();
                this.velocityTracker = velocityTrackerObtain;
            }
            velocityTrackerObtain.addMovement(motionEvent);
        }

        private void recycleVelocity() {
            VelocityTracker velocityTracker = this.velocityTracker;
            if (velocityTracker != null) {
                velocityTracker.recycle();
                this.velocityTracker = null;
            }
        }
    }
}
