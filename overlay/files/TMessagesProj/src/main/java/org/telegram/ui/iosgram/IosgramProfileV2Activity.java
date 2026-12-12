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

public class IosgramProfileV2Activity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate, SharedMediaLayout.Delegate, MainTabsActivity.TabFragmentDelegate {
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
    private TLRPC.ChatFull chatInfo;
    private TLRPC.Chat currentChat;
    private TLRPC.User currentUser;
    private long dialogId;
    private IosgramProfileV2Views.GlassNavButton editNavBtn;
    private ValueAnimator expandAnimator;
    private boolean expandPhotoInitially;
    private float expandProgress;
    private ImageReceiver fullPhotoReceiver;
    private IosgramProfileV2OrbitController giftOrbits;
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
    private float scrollOffsetY;
    private SharedMediaLayout sharedMediaLayout;
    private SharedMediaLayout.SharedMediaPreloader sharedMediaPreloader;
    private final ArrayList<Integer> sortedUsers;
    private long topicId;
    private long userId;
    private TLRPC.UserFull userInfo;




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
        IosgramProfileV2OrbitController giftOrbitsController = this.giftOrbits;
        if (giftOrbitsController != null) {
            giftOrbitsController.onDetached();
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
        IosgramProfileV2OrbitController giftOrbitsController = new IosgramProfileV2OrbitController(this.rootView);
        this.giftOrbits = giftOrbitsController;
        giftOrbitsController.setOnGiftClickListener(new IosgramProfileV2OrbitController.OnGiftClickListener() {
            @Override
            public void onGiftClick(TL_stars.SavedStarGift savedStarGift) {
                IosgramProfileV2Activity.this.lambda_createView_0(savedStarGift);
            }
        });
        ImageReceiver imageReceiver = new ImageReceiver(this.rootView);
        this.avatarReceiver = imageReceiver;
        imageReceiver.setRoundRadius(AndroidUtilities.dp(60.0f));
        this.fullPhotoReceiver = new ImageReceiver(this.rootView);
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
            IosgramProfileMusicEngine.getInstance().clear();
            this.musicIslandView.invalidate();
        }
    }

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

    private boolean musicEngineAttached;
    private boolean profileResumed;

    private void attachMusicEngine() {
        if (!musicEngineAttached) {
            musicEngineAttached = true;
            IosgramProfileMusicEngine.getInstance().attach();
        }
    }

    private void detachMusicEngine() {
        if (musicEngineAttached) {
            musicEngineAttached = false;
            IosgramProfileMusicEngine.getInstance().release();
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
        SharedMediaLayout sharedMediaLayout = this.sharedMediaLayout;
        if (sharedMediaLayout != null) {
            sharedMediaLayout.updateAdapters();
        }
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
        IosgramProfileV2OrbitController giftOrbitsController = this.giftOrbits;
        if (giftOrbitsController != null) {
            long wornGiftId = 0;
            if (this.currentUser != null && !getMessagesController().isSuspiciousPeer(this.currentUser.id) && this.currentUser.emoji_status instanceof TLRPC.TL_emojiStatusCollectible) {
                wornGiftId = ((TLRPC.TL_emojiStatusCollectible) this.currentUser.emoji_status).collectible_id;
            } else if (this.currentChat != null && this.currentChat.emoji_status instanceof TLRPC.TL_emojiStatusCollectible) {
                wornGiftId = ((TLRPC.TL_emojiStatusCollectible) this.currentChat.emoji_status).collectible_id;
            }
            giftOrbitsController.bindGifts(this.profileGiftsList, wornGiftId);
        }
        this.rootView.requestLayout();
        this.rootView.invalidate();
    }

    private void bindAvatarAndBackdrop() {
        boolean z;
        int bgColor2;
        int bgColor1;
        if (this.avatarReceiver == null || this.backdropView == null) {
            return;
        }
        boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
        int i = zIsCurrentThemeDark ? -16777216 : -855305;
        if (this.currentUser != null) {
            this.avatarDrawable.setInfo(this.currentAccount, this.currentUser);
            this.avatarReceiver.setRoundRadius(AndroidUtilities.dp(60.0f));
            if (this.currentUser.photo != null && this.currentUser.photo.photo_big != null) {
                // Use TYPE_BIG (0) with crisp 320_320 decode instead of heavily compressed TYPE_SMALL thumbnail
                final ImageLocation bigLoc = ImageLocation.getForUserOrChat(this.currentUser, ImageLocation.TYPE_BIG);
                final ImageLocation smallLoc = ImageLocation.getForUserOrChat(this.currentUser, ImageLocation.TYPE_SMALL);
                this.avatarReceiver.setImage(bigLoc, "320_320", smallLoc, "100_100", this.avatarDrawable, this.currentUser, 0);
                this.fullPhotoReceiver.setImage(bigLoc, (String) null, smallLoc, "100_100", this.avatarDrawable, this.currentUser, 0);
            } else {
                this.avatarReceiver.setForUserOrChat(this.currentUser, this.avatarDrawable, (Object) null, true, 0, false);
                this.fullPhotoReceiver.clearImage();
            }
        } else if (this.currentChat != null) {
            this.avatarDrawable.setInfo(this.currentAccount, this.currentChat);
            this.avatarReceiver.setRoundRadius(AndroidUtilities.dp(ChatObject.isForum(this.currentChat) ? 30.0f : 60.0f));
            if (this.currentChat.photo != null && this.currentChat.photo.photo_big != null) {
                final ImageLocation bigLoc = ImageLocation.getForUserOrChat(this.currentChat, ImageLocation.TYPE_BIG);
                final ImageLocation smallLoc = ImageLocation.getForUserOrChat(this.currentChat, ImageLocation.TYPE_SMALL);
                this.avatarReceiver.setImage(bigLoc, "320_320", smallLoc, "100_100", this.avatarDrawable, this.currentChat, 0);
                this.fullPhotoReceiver.setImage(bigLoc, (String) null, smallLoc, "100_100", this.avatarDrawable, this.currentChat, 0);
            } else {
                this.avatarReceiver.setForUserOrChat(this.currentChat, this.avatarDrawable, (Object) null, true, 0, false);
                this.fullPhotoReceiver.clearImage();
            }
        }
        StarsController.GiftsList giftsList = this.profileGiftsList;
        long onlyProfileEmojiId = 0;
        int backdropPatternColor = 0;
        int backdropTextColor = 0;
        boolean collectibleLook = false;
        if (giftsList == null || giftsList.gifts == null) {
            z = false;
            bgColor2 = 0;
            bgColor1 = 0;
        } else {
            z = false;
            bgColor2 = 0;
            bgColor1 = 0;
            for (int i2 = 0; i2 < this.profileGiftsList.gifts.size(); i2++) {
                TL_stars.SavedStarGift savedStarGift = this.profileGiftsList.gifts.get(i2);
                if (savedStarGift != null && savedStarGift.pinned_to_top && (savedStarGift.gift instanceof TL_stars.TL_starGiftUnique)) {
                    TL_stars.TL_starGiftUnique tL_stars$TL_starGiftUnique = (TL_stars.TL_starGiftUnique) savedStarGift.gift;
                    if (tL_stars$TL_starGiftUnique.attributes != null) {
                        for (int i3 = 0; i3 < tL_stars$TL_starGiftUnique.attributes.size(); i3++) {
                            TL_stars.StarGiftAttribute stargiftattributebackdrop = tL_stars$TL_starGiftUnique.attributes.get(i3);
                            if (stargiftattributebackdrop instanceof TL_stars.starGiftAttributeBackdrop) {
                                TL_stars.starGiftAttributeBackdrop stargiftattributebackdrop2 = (TL_stars.starGiftAttributeBackdrop) stargiftattributebackdrop;
                                int i4 = stargiftattributebackdrop2.center_color | (-16777216);
                                bgColor1 = stargiftattributebackdrop2.edge_color | (-16777216);
                                bgColor2 = i4;
                                backdropPatternColor = stargiftattributebackdrop2.pattern_color | (-16777216);
                                backdropTextColor = stargiftattributebackdrop2.text_color | (-16777216);
                                collectibleLook = true;
                                z = true;
                            } else if (stargiftattributebackdrop instanceof TL_stars.starGiftAttributePattern) {
                                TL_stars.starGiftAttributePattern stargiftattributepattern = (TL_stars.starGiftAttributePattern) stargiftattributebackdrop;
                                if (stargiftattributepattern.document != null) {
                                    onlyProfileEmojiId = stargiftattributepattern.document.id;
                                }
                            }
                        }
                    }
                    if (z) {
                        break;
                    }
                }
            }
        }
        if (!z) {
            MessagesController.PeerColor peerColor = null;
            if (this.currentUser != null) {
                final TLRPC.EmojiStatus emojiStatus = getMessagesController().isSuspiciousPeer(this.currentUser.id) ? null : this.currentUser.emoji_status;
                MessagesController.PeerColor emojiStatusFromCollectible = MessagesController.PeerColor.fromCollectible(emojiStatus);
                if (emojiStatusFromCollectible == null) {
                    int profileColorId = UserObject.getProfileColorId(this.currentUser);
                    MessagesController.PeerColors peerColors = MessagesController.getInstance(this.currentAccount).profilePeerColors;
                    if (peerColors != null && profileColorId >= 0) {
                        emojiStatusFromCollectible = peerColors.getColor(profileColorId);
                    }
                }
                if (emojiStatus instanceof TLRPC.TL_emojiStatusCollectible) {
                    TLRPC.TL_emojiStatusCollectible collectible = (TLRPC.TL_emojiStatusCollectible) emojiStatus;
                    onlyProfileEmojiId = collectible.pattern_document_id;
                    backdropPatternColor = collectible.pattern_color | (-16777216);
                    backdropTextColor = collectible.text_color | (-16777216);
                    collectibleLook = true;
                } else {
                    onlyProfileEmojiId = UserObject.getOnlyProfileEmojiId(this.currentUser);
                }
                peerColor = emojiStatusFromCollectible;
            } else {
                TLRPC.Chat chat = this.currentChat;
                if (chat != null) {
                    MessagesController.PeerColor emojiStatusFromCollectible2 = MessagesController.PeerColor.fromCollectible(chat.emoji_status);
                    if (emojiStatusFromCollectible2 == null) {
                        int profileColorId2 = ChatObject.getProfileColorId(this.currentChat);
                        MessagesController.PeerColors peerColors2 = MessagesController.getInstance(this.currentAccount).profilePeerColors;
                        if (peerColors2 != null && profileColorId2 >= 0) {
                            emojiStatusFromCollectible2 = peerColors2.getColor(profileColorId2);
                        }
                    }
                    peerColor = emojiStatusFromCollectible2;
                    onlyProfileEmojiId = ChatObject.getOnlyProfileEmojiId(this.currentChat);
                }
            }
            if (peerColor != null) {
                bgColor2 = peerColor.getBgColor2(zIsCurrentThemeDark);
                bgColor1 = peerColor.getBgColor1(zIsCurrentThemeDark);
                z = true;
            }
        }
        // 33f #1 / 33h: like ProfileHeaderComponent.swift — the header is tinted only by an explicit PeerColor or a
        // collectible gift backdrop; no colour sampled from the avatar bitmap, otherwise the plain system background.
        this.backdropView.setLook(z, bgColor2, bgColor1, i, backdropTextColor);
        this.backdropView.setPattern(onlyProfileEmojiId,
                backdropPatternColor != 0 ? backdropPatternColor : 0xFFFFFFFF, collectibleLook, collectibleLook);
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
                StarsController starsController = StarsController.getInstance(this.currentAccount);
                TL_stars.StarsAmount balance = (starsController == null || !starsController.balanceAvailable()) ? null : starsController.getBalance();
                if (balance != null && balance.amount > 0) {
                    this.balanceCapsuleView.setBalanceLabel(LocaleController.formatNumber(balance.amount, ' '));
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
            arrayList.add(new IosgramProfileV2Views.ActionSpec(2, R.drawable.msg_theme, IosgramConfig.t("цвет", "color"), () -> this.lambda_showMoreMenu_48(), null));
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
                          var3 = R.drawable.msg_gift_premium;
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
                          R.drawable.msg_location,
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
                             R.drawable.msg_gift_premium,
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
                                R.drawable.msg_share,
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
                                R.drawable.msg_addcontact,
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
                             R.drawable.msg_secret,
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
                                R.drawable.msg_edit,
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
                             R.drawable.msg_addbot,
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
                             R.drawable.msg_share,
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

                    var22 = R.drawable.msg_block;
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
                       var26 = R.drawable.msg_settings_old;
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
                                R.drawable.msg_admins,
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
                       var4 = R.drawable.msg_groups;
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
                                R.drawable.msg_stats,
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
                          var4 = R.drawable.msg_leave;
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
            itemOptionsMakeOptions.add(R.drawable.msg_notifications, LocaleController.getString(R.string.UnmuteNotifications), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda44
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_toggleOrShowMuteMenu_42();
                }
            });
        } else {
            itemOptionsMakeOptions.add(R.drawable.msg_mute_period, LocaleController.formatPluralString("Hours", 1, new Object[0]), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda55
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_toggleOrShowMuteMenu_43();
                }
            });
            itemOptionsMakeOptions.add(R.drawable.msg_mute_period, LocaleController.formatPluralString("Hours", 8, new Object[0]), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda66
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_toggleOrShowMuteMenu_44();
                }
            });
            itemOptionsMakeOptions.add(R.drawable.msg_mute_period, LocaleController.formatPluralString("Days", 2, new Object[0]), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda74
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_toggleOrShowMuteMenu_45();
                }
            });
            itemOptionsMakeOptions.add(R.drawable.msg_mute, LocaleController.getString(R.string.MuteDisable), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda75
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
            itemOptionsMakeOptions.add(R.drawable.msg_edit, IosgramConfig.t("Изменить профиль", "Edit Profile"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda29
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_showMoreMenu_47();
                }
            });
            itemOptionsMakeOptions.add(R.drawable.msg_theme, IosgramConfig.t("Оформление профиля", "Profile Color"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda34
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_showMoreMenu_48();
                }
            });
            itemOptionsMakeOptions.add(R.drawable.msg_qrcode, IosgramConfig.t("Показать QR-код", "Show QR Code"), () -> this.openPeerQrSheet());
        } else {
            TLRPC.User user = this.currentUser;
            boolean z = false;
            if (user != null) {
                if (!user.bot) {
                    itemOptionsMakeOptions.add(R.drawable.msg_gift_premium, LocaleController.getString(R.string.ProfileSendAGift), () -> this.openSendGiftSheet());
                    itemOptionsMakeOptions.add(this.currentUser.contact ? R.drawable.msg_edit : R.drawable.msg_addcontact, LocaleController.getString(this.currentUser.contact ? R.string.EditContact : R.string.AddContact), () -> this.openEditScreen());
                    if (!TextUtils.isEmpty(this.currentUser.phone) || this.currentUser.contact) {
                        itemOptionsMakeOptions.add(R.drawable.msg_share, LocaleController.getString(R.string.ShareContact), () -> this.sharePeer());
                    }
                    itemOptionsMakeOptions.add(R.drawable.msg_secret, LocaleController.getString(R.string.StartEncryptedChat), () -> this.confirmStartSecretChat());
                } else {
                    itemOptionsMakeOptions.add(R.drawable.msg_share, LocaleController.getString(R.string.BotShare), () -> this.sharePeer());
                    itemOptionsMakeOptions.add(R.drawable.msg_addbot, IosgramConfig.t("Добавить в группу", "Add to Group"), () -> this.inviteBotToGroup());
                }
                TLRPC.UserFull userFull = this.userInfo;
                if (userFull != null && userFull.blocked) {
                    z = true;
                }
                itemOptionsMakeOptions.addGap();
                itemOptionsMakeOptions.add(R.drawable.msg_block, LocaleController.getString(z ? R.string.Unblock : R.string.BlockContact), !z, () -> this.toggleBlockPeer());
            } else {
                TLRPC.Chat chat = this.currentChat;
                if (chat != null) {
                    if (ChatObject.canChangeChatInfo(chat)) {
                        itemOptionsMakeOptions.add(R.drawable.msg_edit, LocaleController.getString(R.string.ChannelEdit), () -> this.openEditScreen());
                    }
                    if (!TextUtils.isEmpty(ChatObject.getPublicUsername(this.currentChat)) || ((chatFull = this.chatInfo) != null && chatFull.exported_invite != null)) {
                        itemOptionsMakeOptions.add(R.drawable.msg_share, LocaleController.getString(R.string.ShareLink), () -> this.sharePeer());
                    }
                    TLRPC.ChatFull chatFull2 = this.chatInfo;
                    if (chatFull2 != null && chatFull2.can_view_stats) {
                        itemOptionsMakeOptions.add(R.drawable.msg_stats, LocaleController.getString(R.string.Statistics), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda30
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
                        itemOptionsMakeOptions.add(R.drawable.msg_leave, LocaleController.getString(z ? R.string.LeaveChannel : R.string.LeaveMegaMenu), true, () -> this.confirmLeaveChat());
                    }
                }
            }
        }
        itemOptionsMakeOptions.addGap();
        if ((this.currentUser != null && this.currentUser.photo != null) || (this.currentChat != null && this.currentChat.photo != null)) {
            itemOptionsMakeOptions.add(R.drawable.msg_photos,
                IosgramConfig.t("Галерея аватарок", "Avatar Gallery"),
                () -> openAvatarGallery());
        }
        itemOptionsMakeOptions.add(R.drawable.msg_openprofile, IosgramConfig.t("Классический профиль", "Classic Profile"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda32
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
            itemOptionsMakeOptions.add(R.drawable.msg_calls, LocaleController.getString(R.string.CallViaTelegram), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda57
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_showPhoneOptionsPopup_52();
                }
            });
        }
        if (!z && getParentActivity() != null) {
            itemOptionsMakeOptions.add(R.drawable.msg_calls_regular, LocaleController.getString(R.string.Call), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda58
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramProfileV2Activity.this.lambda_showPhoneOptionsPopup_53(str);
                }
            });
        }
        itemOptionsMakeOptions.add(R.drawable.msg_copy, LocaleController.getString(R.string.Copy), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda59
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
        itemOptionsMakeOptions.add(R.drawable.msg_copy, LocaleController.getString(R.string.Copy), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda54
            @Override // java.lang.Runnable
            public final void run() {
                IosgramProfileV2Activity.this.lambda_showUsernamePopup_55(str);
            }
        });
        itemOptionsMakeOptions.add(R.drawable.msg_share, LocaleController.getString(R.string.ShareLink), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramProfileV2Activity$$ExternalSyntheticLambda56
            @Override // java.lang.Runnable
            public final void run() {
                IosgramProfileV2Activity.this.lambda_showUsernamePopup_56(str2);
            }
        });
        itemOptionsMakeOptions.add(R.drawable.msg_qrcode, IosgramConfig.t("Показать QR-код", "Show QR Code"), () -> this.openPeerQrSheet());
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
            if (rootView != null) rootView.invalidate();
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
        /** Inline emoji status next to the name and the «когда?» capsule for a hidden last seen. */
        private org.telegram.ui.Components.AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable emojiStatusDrawable;
        private long emojiStatusDocId;
        private final RectF whenChipRect = new RectF();
        private boolean whenChipVisible;
        private boolean tapCandidateOnWhen;
        private final Paint whenChipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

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
        private boolean tapCandidateOnAvatar;
        private final int touchSlop;
        private VelocityTracker velocityTracker;
        private final int[] photoRadii = new int[4];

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
            final TLRPC.User u = IosgramProfileV2Activity.this.currentUser;
            if (u == null || u.bot || IosgramProfileV2Activity.this.myProfile || u.status == null) return false;
            return u.status instanceof TLRPC.TL_userStatusRecently || u.status instanceof TLRPC.TL_userStatusLastWeek
                    || u.status instanceof TLRPC.TL_userStatusLastMonth;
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
            if (a.giftOrbits != null) a.giftOrbits.onDetached();
            if (emojiStatusDrawable != null) emojiStatusDrawable.detach();
        }

        private boolean reduceMotion() {
            return !LiteMode.isEnabled(LiteMode.FLAG_ANIMATED_EMOJI_CHAT);
        }

        private boolean hasPhoto() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            return (a.currentUser != null && a.currentUser.photo != null)
                    || (a.currentChat != null && a.currentChat.photo != null);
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
            final int cardsHeight = a.cardsStack != null && a.cardsStack.getVisibility() == VISIBLE
                    ? a.cardsStack.getMeasuredHeight() : 0;
            if (cardsHeight > 0) input.cardRowHeights = new double[]{cardsHeight / density};

            headerModel = IosgramProfileV2Model.headerLayout(input);

            IosgramProfileV2Effects.resolveIslandRect(this, widthPx, modelIslandPx);
            IosgramProfileV2Model.CollapseInput ci = new IosgramProfileV2Model.CollapseInput();
            ci.scroll = IosgramProfileV2Activity.this.scrollOffsetY / density;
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
            int navButtons = 2;
            if (a.storyNavBtn != null && a.storyNavBtn.getVisibility() == VISIBLE) navButtons++;
            if (a.searchNavShown) navButtons++;
            ci.titleRoomWidth = IosgramProfileV2Model.titleRoomWidth(headerModel.bandWidth, navButtons);
            titleRoomWidthDp = ci.titleRoomWidth;
            collapseModel = IosgramProfileV2Model.collapse(ci);

            IosgramProfileV2Model.PhotoInput pi = new IosgramProfileV2Model.PhotoInput();
            pi.expand = IosgramProfileV2Activity.this.expandProgress;
            pi.scroll = ci.scroll;
            pi.restAvatarFrame = headerModel.avatarFrame;
            pi.scrolledAvatarFrame = collapseModel.avatarFrame;
            pi.bandMinX = headerModel.bandMinX;
            pi.bandWidth = headerModel.bandWidth;
            pi.screenCornerRadius = 0.0;
            pi.restStatusCenterY = headerModel.statusCenterY;
            pi.cornerFraction = cornerFraction();
            photoModel = IosgramProfileV2Model.photo(pi);
        }

        private IosgramProfileV2OrbitController.Environment fillOrbitEnvironment(double dt) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final float density = AndroidUtilities.density;
            orbitEnv.dt = dt;
            orbitEnv.centerX = headerModel.avatarFrame.midX();
            orbitEnv.centerY = headerModel.avatarFrame.midY();
            orbitEnv.suckCenterX = modelIslandPx.centerX() / density;
            orbitEnv.suckCenterY = modelIslandPx.centerY() / density;
            orbitEnv.restAvatarRadius = IosgramProfileV2Model.AVATAR_SIZE * 0.5;
            orbitEnv.stretch = Math.max(0.0, -a.scrollOffsetY / density);
            orbitEnv.expand = a.expandProgress;
            orbitEnv.suction = collapseModel.suction;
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

        /** Feeds the club, the island's bars and the gifts from the player's decoded PCM (never a wall-clock synth). */
        private void pumpMusic() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (a.backdropView == null) return;
            final boolean playing = a.musicIslandView != null && a.musicIslandView.isPlayingThisTrack()
                    && isAttachedToWindow() && a.profileResumed;
            IosgramProfileV2MusicAnalysis.MusicPulse pulse = null;
            if (playing) {
                final long positionMs = MediaController.getInstance().getCurrentPosition();
                if (positionMs >= 0L) {
                    pulse = IosgramProfileMusicEngine.getInstance().sampleAt(positionMs / 1000.0);
                }
            }
            if (a.musicIslandView != null) a.musicIslandView.setLivePulse(pulse);
            a.backdropView.setMusicClubActive(pulse != null);
            orbitPulse.recent.clear();
            if (pulse != null) {
                a.backdropView.setMusicPulse((float) pulse.bass, (float) pulse.beat, (float) pulse.energy, (float) pulse.step);
                orbitPulse.on = 1.0;
                orbitPulse.beat = pulse.beat;
                orbitPulse.bass = pulse.bass;
                orbitPulse.energy = pulse.energy;
                for (int i = 0; i < pulse.recent.size(); i++) {
                    IosgramProfileV2MusicAnalysis.Hit hit = pulse.recent.get(i);
                    orbitPulse.recent.add(new IosgramProfileV2Orbit.Hit(hit.since, hit.accent));
                }
                a.backdropView.setMusicCenterRipple((float) orbitPulse.ripple(0.0));
            } else {
                orbitPulse.on = 0.0;
                orbitPulse.beat = orbitPulse.bass = orbitPulse.energy = 0.0;
                a.backdropView.setMusicPulse(0.0f, 0.0f, 0.0f, 0.0f);
                a.backdropView.setMusicCenterRipple(0.0f);
            }
            if (a.giftOrbits != null) {
                a.giftOrbits.setPulse(orbitPulse);
                a.giftOrbits.setNight(a.backdropView.getClubFactor());
            }
        }

        private boolean stepFrameClock() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final long now = android.os.SystemClock.uptimeMillis();
            final double dt = lastFrameMs == 0L ? 1.0 / 60.0 : Math.min((now - lastFrameMs) / 1000.0, 1.0 / 30.0);
            frameDt = dt;
            lastFrameMs = now;
            boolean moving = false;
            if (!expandSpringSync) {
                expandSpring.set(a.expandProgress);
                expandSpringSync = true;
            }
            if (expandSpring.running) {
                expandSpring.step(dt, 0.0005, reduceMotion());
                a.expandProgress = (float) expandSpring.value;
                moving = true;
            }
            if (stretchSpring.running && !draggingScroll) {
                stretchSpring.step(dt, 0.0005, reduceMotion());
                a.scrollOffsetY = (float) (stretchSpring.value * AndroidUtilities.density);
                if (Math.abs(a.scrollOffsetY) < 0.5f) a.scrollOffsetY = 0.0f;
                moving = true;
            }
            if (moving) requestLayout();
            return moving;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final int width = MeasureSpec.getSize(widthMeasureSpec);
            final int height = MeasureSpec.getSize(heightMeasureSpec);
            setMeasuredDimension(width, height);
            rowCenterY = AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(28.0f);
            pinnedHeaderBottomY = rowCenterY + AndroidUtilities.dpf2(28.0f);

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

            updateModels(width);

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
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final int width = right - left;
            final int height = bottom - top;
            final float density = AndroidUtilities.density;
            updateModels(width);
            a.backdropView.layout(0, 0, width, height);

            final float scrollPx = a.scrollOffsetY;
            final float shiftPx = (float) (photoModel.contentShift * density);
            final float bandLeft = (float) (headerModel.bandMinX * density);
            final float bandWidthPx = (float) (headerModel.bandWidth * density);

            final double restCardTopDp = headerModel.cardFrame != null ? headerModel.cardFrame.y : headerModel.contentBottom;
            restFirstCardTopY = (float) (restCardTopDp * density);
            final int cardsHeight = a.cardsStack.getMeasuredHeight();
            maxHeaderCardsScroll = Math.max(0.0f, restFirstCardTopY + cardsHeight - pinnedHeaderBottomY);
            if (a.scrollOffsetY > maxHeaderCardsScroll) a.scrollOffsetY = maxHeaderCardsScroll;

            if (a.capsulesRow.getVisibility() == VISIBLE) {
                final IosgramProfileV2Model.Frame pill = headerModel.musicIslandFrame != null
                        ? headerModel.musicIslandFrame : headerModel.balancePillFrame;
                if (pill != null) {
                    final int w = a.capsulesRow.getMeasuredWidth();
                    final int x = Math.round(bandLeft + (bandWidthPx - w) * 0.5f);
                    final int y = Math.round((float) (pill.y * density) + shiftPx - scrollPx);
                    a.capsulesRow.layout(x, y, x + w, y + a.capsulesRow.getMeasuredHeight());
                    a.capsulesRow.setAlpha((float) (collapseModel.pillsAlpha
                            * (1.0 - IosgramProfileV2Model.smooth(IosgramProfileV2Model.ramp(a.expandProgress, 0.0, 0.3)))));
                }
            }

            final int buttonsY = Math.round((float) (headerModel.buttonsTop * density) + shiftPx - scrollPx);
            a.actionButtonsRow.layout(Math.round(bandLeft), buttonsY,
                    Math.round(bandLeft + bandWidthPx), buttonsY + a.actionButtonsRow.getMeasuredHeight());
            a.actionButtonsRow.applyHeaderLayout(headerModel, density);
            a.actionButtonsRow.setAlpha((float) (1.0 - IosgramProfileV2Model.smooth(
                    IosgramProfileV2Model.ramp(a.expandProgress, 0.72, 0.98))));

            final int cardsY = Math.round(restFirstCardTopY + shiftPx - scrollPx);
            a.cardsStack.layout(Math.round(bandLeft), cardsY, Math.round(bandLeft + bandWidthPx), cardsY + cardsHeight);
            final int mediaTop = Math.max(Math.round(pinnedHeaderBottomY), cardsY + cardsHeight);
            a.sharedMediaLayout.layout(0, mediaTop, width, mediaTop + a.sharedMediaLayout.getMeasuredHeight());
            a.sharedMediaLayout.setPinnedToTop(mediaTop <= Math.round(pinnedHeaderBottomY) + 1);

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
            final IosgramProfileV2Views.GlassNavButton leftNav = a.myProfile ? a.storyNavBtn : a.searchNavBtn;
            if (leftNav != null && leftNav.getVisibility() != GONE) {
                leftNav.layout(rightEdge - leftNav.getMeasuredWidth(), navTop, rightEdge, navTop + AndroidUtilities.dp(44.0f));
            }

            // ProfileScreen.swift: media search appears at collapse >= 0.98 and hides below 0.5.
            final float titleFraction = (float) collapseModel.titleFraction;
            if (!a.myProfile && a.searchNavBtn != null) {
                final boolean wasShown = a.searchNavShown;
                if (titleFraction >= 0.98f) a.searchNavShown = true;
                else if (titleFraction < 0.5f) a.searchNavShown = false;
                if (wasShown != a.searchNavShown) {
                    final View sb = a.searchNavBtn;
                    final boolean show = a.searchNavShown;
                    sb.post(() -> sb.animate().alpha(show ? 1.0f : 0.0f)
                            .scaleX(show ? 1.0f : 0.6f).scaleY(show ? 1.0f : 0.6f)
                            .setDuration(220).setInterpolator(org.telegram.ui.Components.CubicBezierInterpolator.EASE_OUT_QUINT)
                            .setUpdateListener(v -> invalidate()).start());
                }
            }

            final float colorPresence = a.backdropView.currentColorPresence();
            final float overControls = Math.max(colorPresence, (float) photoModel.overPhoto);
            a.backNavBtn.setOverColorAmount(overControls);
            a.editNavBtn.setOverColorAmount(overControls);
            a.moreNavBtn.setOverColorAmount(overControls);
            if (a.storyNavBtn != null) a.storyNavBtn.setOverColorAmount(overControls);
            if (a.searchNavBtn != null) a.searchNavBtn.setOverColorAmount(overControls);
            a.musicIslandView.setOverColorAmount(colorPresence);
            a.balanceCapsuleView.setOverColorAmount(colorPresence);
            a.actionButtonsRow.setOverColorAmount(colorPresence);

            a.backdropView.updateHeaderGeometry(AndroidUtilities.dpf2(60.0f),
                    (float) (collapseModel.avatarCenter.x * density),
                    (float) (collapseModel.avatarCenter.y * density),
                    (float) (collapseModel.avatarRadius * density),
                    (float) collapseModel.suction,
                    Math.max(0.0f, -scrollPx), a.expandProgress,
                    headerModel.buttonFrames.length > 0, true, scrollPx);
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

            // The collapsed header's pocket covers the buttons and cards as they slide under it.
            final float pocket = (float) (collapseModel.pocketAlpha * (1.0 - photoModel.overPhoto));
            if (pocket > 0.005f) {
                final int base = dark ? 0xE0101014 : 0xE8F2F2F7;
                pinnedBarPaint.setColor(ColorUtils.setAlphaComponent(base, (int) (Color.alpha(base) * pocket)));
                canvas.drawRect(0.0f, 0.0f, width, pinnedHeaderBottomY, pinnedBarPaint);
                pinnedLinePaint.setColor(ColorUtils.setAlphaComponent(dark ? 0x2AFFFFFF : 0x18000000,
                        (int) (45.0f * pocket)));
                canvas.drawLine(0.0f, pinnedHeaderBottomY, width, pinnedHeaderBottomY, pinnedLinePaint);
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

            final boolean clubLive = a.backdropView.getClubFactor() > 0.001f;
            if ((springMoving || (hasOrbits && a.giftOrbits.isAnimating()) || clubLive || flinging)
                    && isAttachedToWindow() && getVisibility() == VISIBLE && getWindowVisibility() == VISIBLE
                    && org.telegram.messenger.ApplicationLoader.isScreenOn
                    && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
                postInvalidateOnAnimation();
            } else {
                lastFrameMs = 0L;
            }
        }

        private void drawAvatarAndPhoto(Canvas canvas, int width, boolean dark, boolean hasOrbits) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            final float density = AndroidUtilities.density;
            final float beatScale = a.backdropView.getAvatarBeatScale();

            if (photoModel.isShown && hasPhoto()) {
                final IosgramProfileV2Model.Frame rect = photoModel.photoRect;
                final float x = (float) (rect.x * density), y = (float) (rect.y * density);
                final float side = (float) (rect.width * density);
                final int topR = Math.round((float) (photoModel.topRadius * density));
                final int bottomR = Math.round((float) (photoModel.bottomRadius * density));
                photoRadii[0] = topR; photoRadii[1] = topR; photoRadii[2] = bottomR; photoRadii[3] = bottomR;
                final ImageReceiver receiver = a.fullPhotoReceiver.hasBitmapImage() ? a.fullPhotoReceiver : a.avatarReceiver;
                receiver.setRoundRadius(photoRadii);
                receiver.setAlpha(1.0f);
                receiver.setImageCoords(x, y, side, side);
                receiver.draw(canvas);

                final float tail = (float) photoModel.tail;
                if (tail > 0.005f) {
                    final float scrimTop = y + side - AndroidUtilities.dpf2(188.0f) * tail;
                    final int alpha = (int) (190.0f * tail);
                    if (alpha != lastScrimAlpha || Math.abs(scrimTop - lastScrimBottom) > 0.5f) {
                        lastScrimAlpha = alpha;
                        lastScrimBottom = scrimTop;
                        photoScrimPaint.setShader(new LinearGradient(0.0f, scrimTop, 0.0f, y + side,
                                0, ColorUtils.setAlphaComponent(0xB8000000, alpha), Shader.TileMode.CLAMP));
                    }
                    photoClipPath.reset();
                    photoClipPath.addRoundRect(x, y, x + side, y + side, bottomR, bottomR, Path.Direction.CW);
                    int save = canvas.save();
                    canvas.clipPath(photoClipPath);
                    canvas.drawRect(x, scrimTop, x + side, y + side, photoScrimPaint);
                    canvas.restoreToCount(save);
                }
                if (photoModel.overPhoto > 0.005f) {
                    topScrimPaint.setColor(Color.argb((int) (90.0f * photoModel.overPhoto), 0, 0, 0));
                    canvas.drawRect(0, 0, width, pinnedHeaderBottomY, topScrimPaint);
                }
                return;
            }

            final double suction = collapseModel.suction;
            if (suction >= 0.995f || collapseModel.avatarRadius <= 0.5) return;
            final float cx = (float) (collapseModel.avatarCenter.x * density);
            final float cy = (float) (collapseModel.avatarCenter.y * density);
            final float radius = (float) (collapseModel.avatarRadius * density) * beatScale;

            StoriesController stories = a.getMessagesController().getStoriesController();
            if (!a.myProfile && stories.hasUnreadStories(a.dialogId) && suction < 0.5) {
                final float fade = IosgramProfileV2Effects.UtilitiesClamp01((float) (suction / 0.45));
                storyRingPaint.setStrokeWidth(AndroidUtilities.dpf2(2.4f));
                if (Math.abs(cx - lastRingCx) > 0.5f || Math.abs(cy - lastRingCy) > 0.5f || Math.abs(radius - lastRingR) > 0.5f) {
                    lastRingCx = cx; lastRingCy = cy; lastRingR = radius;
                    storyRingPaint.setShader(new LinearGradient(cx - radius, cy - radius, cx + radius, cy + radius,
                            storyRingColors, null, Shader.TileMode.CLAMP));
                }
                storyRingPaint.setAlpha((int) ((1.0f - fade) * 255.0f));
                canvas.drawCircle(cx, cy, radius + AndroidUtilities.dpf2(3.8f), storyRingPaint);
            }

            IosgramProfileV2Effects.drawSuctionNeck(canvas, suctionPath, suctionBlackPaint, modelIslandPx,
                    cx, cy, radius, (float) suction, (float) collapseModel.suctionAlpha);
            final float corner = radius * 2.0f * cornerFraction();
            a.avatarReceiver.setRoundRadius(Math.round(corner));
            a.avatarReceiver.setAlpha(1.0f);
            a.avatarReceiver.setImageCoords(cx - radius, cy - radius, radius * 2.0f, radius * 2.0f);
            a.avatarReceiver.draw(canvas);
            if (collapseModel.darkening > 0.01) {
                suctionBlackPaint.setColor(Color.BLACK);
                suctionBlackPaint.setAlpha((int) (collapseModel.darkening * 255.0));
                avatarDrawRect.set(cx - radius, cy - radius, cx + radius, cy + radius);
                canvas.drawRoundRect(avatarDrawRect, corner, corner, suctionBlackPaint);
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
            final float colorPresence = Math.max(a.backdropView.currentColorPresence(), overPhoto);
            final int restInk = ColorUtils.blendARGB(dark ? Color.WHITE : Color.BLACK, Color.WHITE, colorPresence);

            final float nameCx = (float) (collapseModel.nameCenter.x * density);
            final float nameCy = (float) (collapseModel.nameCenter.y * density) + shiftPx;
            final float nameScale = (float) collapseModel.nameScale;
            final long statusId = resolveEmojiStatusId();
            if (statusId != emojiStatusDocId) {
                emojiStatusDocId = statusId;
                if (statusId != 0) emojiStatus().set(statusId, true);
                else if (emojiStatusDrawable != null) emojiStatusDrawable.set((Drawable) null, false);
            }
            final float emojiGap = AndroidUtilities.dpf2(5.0f);

            // Rest block: up to two centred lines at 28 pt; a narrow title line cross-fades in for the collapsed bar.
            IosFonts.paintSetTextSize(namePaint, AndroidUtilities.dpf2(28.0f));
            namePaint.setColor(restInk);
            final float restWidth = (float) (headerModel.nameMaxWidth * density) - (statusId != 0 ? AndroidUtilities.dpf2(29.0f) : 0.0f);
            if (collapseModel.nameBlockAlpha > 0.003f) {
                final StaticLayout layout = StaticLayout.Builder.obtain(title, 0, title.length(), namePaint,
                                Math.max(AndroidUtilities.dp(80.0f), (int) restWidth))
                        .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(2)
                        .setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build();
                final int save = canvas.save();
                canvas.translate(nameCx, nameCy);
                canvas.scale(nameScale, nameScale);
                namePaint.setAlpha(Math.round(255.0f * (float) collapseModel.nameBlockAlpha));
                canvas.translate(-layout.getWidth() * 0.5f, -layout.getHeight() * 0.5f);
                layout.draw(canvas);
                if (statusId != 0 && emojiStatusDrawable != null && layout.getLineCount() > 0) {
                    final int lastLine = layout.getLineCount() - 1;
                    final float size = AndroidUtilities.dpf2(24.0f);
                    final float ex = Math.min(layout.getWidth() - size * 0.5f,
                            layout.getLineRight(lastLine) + emojiGap);
                    final float ey = (layout.getLineTop(lastLine) + layout.getLineBottom(lastLine)) * 0.5f;
                    emojiStatusDrawable.setColor(ColorUtils.blendARGB(IosColors.accent(), Color.WHITE, colorPresence));
                    emojiStatusDrawable.setBounds((int) ex, (int) (ey - size * 0.5f), (int) (ex + size), (int) (ey + size * 0.5f));
                    emojiStatusDrawable.draw(canvas);
                }
                canvas.restoreToCount(save);
                namePaint.setAlpha(255);
            }
            if (collapseModel.usesTitleLine && collapseModel.titleLineAlpha > 0.003f) {
                IosFonts.paintSetTextSize(namePaint, AndroidUtilities.dpf2(17.0f));
                namePaint.setColor(ColorUtils.blendARGB(restInk, dark ? Color.WHITE : Color.BLACK,
                        (float) collapseModel.titleFraction));
                namePaint.setAlpha(Math.round(255.0f * (float) collapseModel.titleLineAlpha));
                final float maxTitle = (float) (Math.min(IosgramProfileV2Model.TITLE_MAX_WIDTH_LIMIT,
                        titleRoomWidthDp) * density) / Math.max(0.01f, (float) collapseModel.titleLineScale);
                final CharSequence line = TextUtils.ellipsize(title, namePaint, maxTitle, TextUtils.TruncateAt.END);
                final int save = canvas.save();
                canvas.translate(nameCx, nameCy);
                final float lineScale = (float) collapseModel.titleLineScale;
                canvas.scale(lineScale, lineScale);
                canvas.drawText(line, 0, line.length(), -namePaint.measureText(line, 0, line.length()) * 0.5f,
                        -(namePaint.descent() + namePaint.ascent()) * 0.5f, namePaint);
                canvas.restoreToCount(save);
                namePaint.setAlpha(255);
            }

            whenChipVisible = false;
            if (TextUtils.isEmpty(status)) return;
            final float statusCx = (float) (collapseModel.statusCenter.x * density);
            final float statusCy = (float) (collapseModel.statusCenter.y * density) + shiftPx;
            final float statusScale = (float) collapseModel.statusScale;
            IosFonts.paintSetTextSize(statusPaint, AndroidUtilities.dpf2(17.0f));
            final int statusInk = a.backdropView.getStatusTextColor(accentOut[0]);
            final int collapsedInk = accentOut[0] ? IosColors.accent()
                    : (dark ? 0xFF98989F : 0x99000000);
            statusPaint.setColor(ColorUtils.blendARGB(
                    ColorUtils.blendARGB(statusInk, 0xCCFFFFFF, overPhoto), collapsedInk,
                    (float) collapseModel.titleFraction));

            final boolean when = isLastSeenHidden() && collapseModel.titleFraction < 0.5 && overPhoto < 0.5;
            final String whenText = IosgramConfig.t("когда?", "when?");
            final float chipTextW = when ? statusPaint.measureText(whenText) : 0.0f;
            final float chipW = when ? chipTextW + AndroidUtilities.dpf2(16.0f) : 0.0f;
            final float available = (float) (headerModel.nameMaxWidth * density);
            final CharSequence statusLine = TextUtils.ellipsize(status, statusPaint,
                    Math.max(AndroidUtilities.dp(40.0f), available - (when ? chipW + AndroidUtilities.dpf2(7.0f) : 0.0f)),
                    TextUtils.TruncateAt.END);
            final float statusW = statusPaint.measureText(statusLine, 0, statusLine.length());
            final float totalW = statusW + (when ? chipW + AndroidUtilities.dpf2(7.0f) : 0.0f);

            final int save = canvas.save();
            canvas.translate(statusCx, statusCy);
            canvas.scale(statusScale, statusScale);
            final float sx = -totalW * 0.5f;
            final float baseY = -(statusPaint.descent() + statusPaint.ascent()) * 0.5f;
            canvas.drawText(statusLine, 0, statusLine.length(), sx, baseY, statusPaint);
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
                    && y >= IosgramProfileV2Activity.this.sharedMediaLayout.getTop();
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                if (!scroller.isFinished()) scroller.abortAnimation();
                flinging = false;
                stretchSpring.set(a.scrollOffsetY / AndroidUtilities.density);
                expandSpringSync = false;
                lastTouchX = downTouchX = event.getX();
                lastTouchY = downTouchY = event.getY();
                draggingScroll = false;
                photoPull = null;
                pullTranslationDp = 0.0;
                if (downEvent != null) downEvent.recycle();
                downEvent = MotionEvent.obtain(event);
                tapCandidateOnAvatar = isTouchInsideAvatar(downTouchX, downTouchY)
                        && (a.giftOrbits == null || !a.giftOrbits.hitTest(downTouchX, downTouchY));
                tapCandidateOnWhen = whenChipVisible && whenChipRect.contains(downTouchX, downTouchY);
            } else if (tapCandidateOnWhen) {
                final int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_MOVE
                        && Math.hypot(event.getX() - downTouchX, event.getY() - downTouchY) > touchSlop) {
                    tapCandidateOnWhen = false;
                } else if (action == MotionEvent.ACTION_CANCEL) {
                    tapCandidateOnWhen = false;
                } else if (action == MotionEvent.ACTION_UP) {
                    tapCandidateOnWhen = false;
                    if (!draggingScroll && whenChipVisible && whenChipRect.contains(event.getX(), event.getY())) {
                        tapCandidateOnAvatar = false;
                        super.dispatchTouchEvent(event);
                        onWhenChipTapped();
                        return true;
                    }
                }
            }
            final boolean handled = super.dispatchTouchEvent(event);
            if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                if (downEvent != null) { downEvent.recycle(); downEvent = null; }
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
                if (a.giftOrbits != null && a.giftOrbits.isInteractive() && downEvent != null
                        && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.3f) {
                    if (a.giftOrbits.beginSpin(downEvent, fillOrbitEnvironment(0.0))) {
                        tapCandidateOnAvatar = false;
                        return true;
                    }
                }
                if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx) * 1.15f) {
                    draggingScroll = true;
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
            if (action == MotionEvent.ACTION_UP) {
                if (!draggingScroll && tapCandidateOnAvatar && isTouchInsideAvatar(x, y)) {
                    recycleVelocity();
                    a.onAvatarTapped();
                    return true;
                }
                finishVerticalGesture();
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                if (a.expandProgress > 0.0f && a.expandProgress < 1.0f) {
                    a.animateExpandTo(a.expandProgress < 0.5f ? 0.0f : 1.0f);
                }
                finishVerticalGesture();
                return true;
            }
            if (action != MotionEvent.ACTION_MOVE) return super.onTouchEvent(event);

            final float dy = lastTouchY - y;
            if (!draggingScroll && Math.abs(y - downTouchY) > touchSlop
                    && Math.abs(y - downTouchY) > Math.abs(x - downTouchX)) {
                draggingScroll = true;
                tapCandidateOnAvatar = false;
                expandSpring.set(a.expandProgress);
                expandSpringSync = true;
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
                fingerVelocityDp = -velocityTracker.getYVelocity() / density;
            }
            if (photoPull != null) {
                final IosgramProfileV2Model.PhotoToggle toggle = photoPull.end(pullTranslationDp, fingerVelocityDp,
                        a.scrollOffsetY / density, a.expandProgress > 0.5f);
                if (toggle == IosgramProfileV2Model.PhotoToggle.EXPAND) a.animateExpandTo(1.0f);
                else if (toggle == IosgramProfileV2Model.PhotoToggle.COLLAPSE) a.animateExpandTo(0.0f);
            }
            if (a.expandProgress > 0.001f && a.expandProgress < 0.999f && !expandSpring.running) {
                final boolean open = pullTranslationDp > 0.0f || fingerVelocityDp > 600.0f
                        || (Math.abs(fingerVelocityDp) <= 600.0f && a.expandProgress >= 0.36f);
                a.animateExpandTo(open ? 1.0f : 0.0f);
            } else if (a.scrollOffsetY < -0.5f && a.expandProgress < 0.001f) {
                stretchSpring.set(a.scrollOffsetY / density);
                stretchSpring.animateTo(0.0);
                postInvalidateOnAnimation();
            } else if (draggingScroll && velocityTracker != null && a.expandProgress < 0.001f) {
                final float fling = -velocityTracker.getYVelocity();
                if (Math.abs(fling) > minFlingVel && a.scrollOffsetY >= 0.0f) {
                    startCoordinatedFling((int) fling);
                }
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
            final boolean expanded = a.expandProgress > 0.001f;

            if (photo && (expanded || (deltaPx < 0.0f && a.scrollOffsetY <= 0.5f))) {
                if (photoPull == null) {
                    photoPull = new IosgramProfileV2Model.Pull(a.scrollOffsetY / density,
                            maxHeaderCardsScroll / density, true);
                    pullTranslationDp = 0.0;
                }
                pullTranslationDp -= deltaPx / density;
                if (expanded) {
                    // Interactive dismiss of the opened photo; ProfilePull decides the velocity/threshold release.
                    final double distanceDp = Math.max(160.0, getWidth() / density * 0.55);
                    a.expandProgress = (float) IosgramProfileV2Model.clamp01(1.0 + pullTranslationDp / distanceDp);
                    expandSpringSync = false;
                    final IosgramProfileV2Model.PullStep step = photoPull.moveTranslation(pullTranslationDp, true);
                    if (step.toggle == IosgramProfileV2Model.PhotoToggle.COLLAPSE) {
                        a.animateExpandTo(0.0f);
                        photoPull = null;
                    }
                } else {
                    final IosgramProfileV2Model.PullStep step = photoPull.moveTranslation(pullTranslationDp, false);
                    a.scrollOffsetY = (float) (step.offset * density);
                    if (step.toggle == IosgramProfileV2Model.PhotoToggle.EXPAND) {
                        a.scrollOffsetY = 0.0f;
                        a.animateExpandTo(1.0f);
                    }
                }
                requestLayout();
                invalidate();
                return;
            }
            photoPull = null;
            pullTranslationDp = 0.0;
            if (a.scrollOffsetY < 0.0f && deltaPx > 0.0f) {
                final float consumed = Math.min(deltaPx, -a.scrollOffsetY);
                a.scrollOffsetY += consumed;
                deltaPx -= consumed;
                if (deltaPx <= 0.5f) { requestLayout(); invalidate(); return; }
            }
            if (deltaPx > 0.0f) {
                final float room = maxHeaderCardsScroll - a.scrollOffsetY;
                if (room > 0.0f) {
                    final float used = Math.min(deltaPx, room);
                    a.scrollOffsetY += used;
                    deltaPx -= used;
                    requestLayout();
                    invalidate();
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
                requestLayout();
                invalidate();
            }
        }

        void animateExpandToModel(float target) {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            expandSpring.set(a.expandProgress);
            expandSpring.animateTo(target);
            expandSpringSync = true;
            if (reduceMotion()) {
                expandSpring.set(target);
                a.expandProgress = target;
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

        void smoothScrollToPinnedMedia() {
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            scroller.forceFinished(true);
            lastScrollerY = 0;
            flinging = true;
            final int delta = Math.round(maxHeaderCardsScroll - a.scrollOffsetY);
            if (Math.abs(delta) > 1) {
                scroller.startScroll(0, 0, 0, delta, IosColorTokens.list_itemBarChart_color2);
                postInvalidateOnAnimation();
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
                scroller.startScroll(0, 0, 0, -Math.round(a.scrollOffsetY), IosColorTokens.list_itemBarChart_color2);
                postInvalidateOnAnimation();
            }
        }

        @Override
        public void onNestedScrollAccepted(View child, View target, int axes, int type) {
            nestedHelper.onNestedScrollAccepted(child, target, axes, type);
            if (!scroller.isFinished()) scroller.abortAnimation();
            flinging = false;
        }

        @Override
        public void onStopNestedScroll(View target, int type) {
            nestedHelper.onStopNestedScroll(target, type);
            final IosgramProfileV2Activity a = IosgramProfileV2Activity.this;
            if (type == 0 && a.expandProgress > 0.001f && a.expandProgress < 0.999f) {
                a.animateExpandTo(a.expandProgress >= 0.36f ? 1.0f : 0.0f);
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
                requestLayout();
                invalidate();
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
                    requestLayout();
                    invalidate();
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
            return view != null && view.getVisibility() == VISIBLE
                    && x >= view.getLeft() && x <= view.getRight() && y >= view.getTop() && y <= view.getBottom();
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
