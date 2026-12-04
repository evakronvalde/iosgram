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
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.OverScroller;
import androidx.core.graphics.ColorUtils;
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
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.NotificationsController;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$string;
import org.telegram.messenger.SecretChatHelper;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC$TL_error;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_stars$StarsAmount;
import org.telegram.tgnet.tl.TL_stars$TL_starGiftUnique;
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
import org.telegram.ui.MainTabsActivity$TabFragmentDelegate$CC;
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
import org.telegram.ui.ios.tabbar.IosTabBarMetrics;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramProfileV2Activity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate, SharedMediaLayout.Delegate, MainTabsActivity.TabFragmentDelegate {
    private static final Pattern ENTITY_PATTERN = null;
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
    private IosgramProfileV2Effects.GiftOrbitsController giftOrbits;
    private boolean hasMainTabs;
    private int lastCardsStateHash;
    private IosgramProfileV2Views.GlassNavButton moreNavBtn;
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

    private final class ProfileV2RootView extends FrameLayout implements NestedScrollingParent3 {
        private final RectF avatarDrawRect;
        private float downTouchX;
        private float downTouchY;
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
        final /* synthetic */ IosgramProfileV2Activity this$0;
        private final int touchSlop;
        private VelocityTracker velocityTracker;

        public boolean onStartNestedScroll(View r1, View r2, int r3, int r4) {
            if ((r3 & 2) == 0) goto L6;
            return true;
        L6:
            return false;
        }

        ProfileV2RootView(IosgramProfileV2Activity r5, Context r6) {
            this.this$0 = r5;
            super(r6);
            this.nestedHelper = new NestedScrollingParentHelper(this);
            Paint r7 = new Paint(1);
            IosFonts.onNewPaint(r7);
            this.pinnedBarPaint = r7;
            Paint r8 = new Paint(1);
            IosFonts.onNewPaint(r8);
            this.pinnedLinePaint = r8;
            Paint r1 = new Paint(1);
            IosFonts.onNewPaint(r1);
            this.suctionBlackPaint = r1;
            Paint r2 = new Paint(1);
            IosFonts.onNewPaint(r2);
            this.storyRingPaint = r2;
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.photoScrimPaint = r3;
            TextPaint r4 = new TextPaint(1);
            IosFonts.onNewPaint(r4);
            this.namePaint = r4;
            TextPaint r9 = new TextPaint(1);
            IosFonts.onNewPaint(r9);
            this.statusPaint = r9;
            this.suctionPath = new Path();
            this.islandRect = new RectF();
            this.avatarDrawRect = new RectF();
            setWillNotDraw(false);
            setClipChildren(false);
            this.scroller = new OverScroller(r6);
            ViewConfiguration r10 = ViewConfiguration.get(r6);
            this.touchSlop = r10.getScaledTouchSlop();
            this.minFlingVel = r10.getScaledMinimumFlingVelocity();
            this.maxFlingVel = r10.getScaledMaximumFlingVelocity();
            IosFonts.paintSetTypeface(r4, IosFonts.bold());
            IosFonts.paintSetTypeface(r9, IosFonts.regular());
            r2.setStyle(Paint.Style.STROKE);
            r8.setStrokeWidth(Math.max(1.0f, AndroidUtilities.dpf2(0.55f)));
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (IosgramProfileV2Activity.m3974$$Nest$fgetavatarReceiver(this.this$0) == null) goto L6;
            IosgramProfileV2Activity.m3974$$Nest$fgetavatarReceiver(this.this$0).onAttachedToWindow();
        L6:
            if (IosgramProfileV2Activity.m3986$$Nest$fgetfullPhotoReceiver(this.this$0) == null) goto L9;
            IosgramProfileV2Activity.m3986$$Nest$fgetfullPhotoReceiver(this.this$0).onAttachedToWindow();
        L9:
            if (IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0) == null) goto L12;
            IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0).onAttached();
            return;
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (IosgramProfileV2Activity.m3974$$Nest$fgetavatarReceiver(this.this$0) == null) goto L6;
            IosgramProfileV2Activity.m3974$$Nest$fgetavatarReceiver(this.this$0).onDetachedFromWindow();
        L6:
            if (IosgramProfileV2Activity.m3986$$Nest$fgetfullPhotoReceiver(this.this$0) == null) goto L9;
            IosgramProfileV2Activity.m3986$$Nest$fgetfullPhotoReceiver(this.this$0).onDetachedFromWindow();
        L9:
            if (IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0) == null) goto L12;
            IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0).onDetached();
            return;
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r8, int r9) {
            int r10 = View.MeasureSpec.getSize(r8);
            int r11 = View.MeasureSpec.getSize(r9);
            setMeasuredDimension(r10, r11);
            float r0 = AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(28.0f);
            this.rowCenterY = r0;
            this.pinnedHeaderBottomY = r0 + AndroidUtilities.dpf2(28.0f);
            IosgramProfileV2Activity.m3976$$Nest$fgetbackdropView(this.this$0).measure(View.MeasureSpec.makeMeasureSpec(r10, 1073741824), View.MeasureSpec.makeMeasureSpec(r11, 1073741824));
            if (IosgramProfileV2Activity.m3975$$Nest$fgetbackNavBtn(this.this$0).getVisibility() == 8) goto L6;
            IosgramProfileV2Activity.m3975$$Nest$fgetbackNavBtn(this.this$0).measure(View.MeasureSpec.makeMeasureSpec(r10, Integer.MIN_VALUE), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(38.0f), 1073741824));
        L6:
            if (IosgramProfileV2Activity.m3983$$Nest$fgeteditNavBtn(this.this$0).getVisibility() == 8) goto L9;
            IosgramProfileV2Activity.m3983$$Nest$fgeteditNavBtn(this.this$0).measure(View.MeasureSpec.makeMeasureSpec(r10, Integer.MIN_VALUE), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(38.0f), 1073741824));
        L9:
            if (IosgramProfileV2Activity.m3989$$Nest$fgetmoreNavBtn(this.this$0).getVisibility() == 8) goto L12;
            IosgramProfileV2Activity.m3989$$Nest$fgetmoreNavBtn(this.this$0).measure(View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(38.0f), 1073741824), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(38.0f), 1073741824));
        L12:
            if (IosgramProfileV2Activity.m3978$$Nest$fgetcapsulesRow(this.this$0).getVisibility() == 8) goto L14;
            IosgramProfileV2Activity.m3978$$Nest$fgetcapsulesRow(this.this$0).measure(View.MeasureSpec.makeMeasureSpec(r10 - AndroidUtilities.dp(32.0f), Integer.MIN_VALUE), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(24.0f), 1073741824));
        L14:
            IosgramProfileV2Activity.m3973$$Nest$fgetactionButtonsRow(this.this$0).measure(View.MeasureSpec.makeMeasureSpec(r10, 1073741824), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(58.0f), 1073741824));
            IosgramProfileV2Activity.m3979$$Nest$fgetcardsStack(this.this$0).measure(View.MeasureSpec.makeMeasureSpec(r10, 1073741824), 0);
            if (IosgramProfileV2Activity.m3988$$Nest$fgethasMainTabs(this.this$0) == false) goto L17;
            int r1 = IosTabBarMetrics.barTopFromBottomPx(AndroidUtilities.navigationBarHeight);
        L18:
            IosgramProfileV2Activity.m3993$$Nest$fgetsharedMediaLayout(this.this$0).measure(View.MeasureSpec.makeMeasureSpec(r10, 1073741824), View.MeasureSpec.makeMeasureSpec(Math.max(AndroidUtilities.dp(240.0f), (int) (r11 - this.pinnedHeaderBottomY)), 1073741824));
            RecyclerListView r7 = IosgramProfileV2Activity.m3997$$Nest$mgetCurrentInnerMediaListView(this.this$0);
            if (r7 != null) goto L21;
            return;
        L21:
            if (r7.getPaddingBottom() >= (AndroidUtilities.dp(12.0f) + r1)) goto L25;
            r7.setClipToPadding(false);
            r7.setPadding(r7.getPaddingLeft(), r7.getPaddingTop(), r7.getPaddingRight(), r1 + AndroidUtilities.dp(12.0f));
            return;
        L25:
            return;
        L17:
            r1 = AndroidUtilities.navigationBarHeight;
            goto L18
        }

        @Override // android.widget.FrameLayout, android.view.ViewGroup, android.view.View
        protected void onLayout(boolean r15, int r16, int r17, int r18, int r19) {
            int r0 = r18 - r16;
            boolean r3 = false;
            IosgramProfileV2Activity.m3976$$Nest$fgetbackdropView(this.this$0).layout(0, 0, r0, r19 - r17);
            if (IosgramProfileV2Activity.m3978$$Nest$fgetcapsulesRow(this.this$0).getVisibility() == 8) goto L5;
            boolean r1 = true;
        L6:
            float r5 = this.rowCenterY + AndroidUtilities.dpf2(194.0f);
            float r6 = this.rowCenterY;
            if (r1 == false) goto L9;
            float r7 = 232.0f;
        L10:
            float r8 = r6 + AndroidUtilities.dpf2(r7);
            float r9 = r0;
            float r10 = IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0) * Math.max(0.0f, r9 - (this.rowCenterY + AndroidUtilities.dpf2(190.0f)));
            float r11 = (r8 + r10) - IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0);
            float r12 = (r5 + r10) - IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0);
            float r13 = r8 + AndroidUtilities.dpf2(74.0f);
            this.restFirstCardTopY = r13;
            float r14 = (r13 + r10) - IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0);
            int r20 = IosgramProfileV2Activity.m3979$$Nest$fgetcardsStack(this.this$0).getMeasuredHeight();
            this.maxHeaderCardsScroll = Math.max(0.0f, (this.restFirstCardTopY + r20) - this.pinnedHeaderBottomY);
            float r110 = IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0);
            float r111 = this.maxHeaderCardsScroll;
            if (r110 <= r111) goto L14;
            IosgramProfileV2Activity.m3995$$Nest$fputscrollOffsetY(this.this$0, r111);
        L14:
            if (r1 == false) goto L16;
            int r2 = IosgramProfileV2Activity.m3978$$Nest$fgetcapsulesRow(this.this$0).getMeasuredWidth();
            int r112 = (r0 - r2) / 2;
            int r21 = Math.round(r12);
            IosgramProfileV2Activity.m3978$$Nest$fgetcapsulesRow(this.this$0).layout(r112, r21, r2 + r112, AndroidUtilities.dp(24.0f) + r21);
            IosgramProfileV2Activity.m3978$$Nest$fgetcapsulesRow(this.this$0).setAlpha((1.0f - IosgramProfileV2Effects.UtilitiesClamp01(IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) / AndroidUtilities.dpf2(110.0f))) * (1.0f - (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0) * 0.85f)));
        L16:
            int r4 = Math.round(r11);
            IosgramProfileV2Activity.m3973$$Nest$fgetactionButtonsRow(this.this$0).layout(0, r4, r0, IosgramProfileV2Activity.m3973$$Nest$fgetactionButtonsRow(this.this$0).getMeasuredHeight() + r4);
            IosgramProfileV2Activity.m3973$$Nest$fgetactionButtonsRow(this.this$0).setAlpha(1.0f - IosgramProfileV2Effects.UtilitiesClamp01((IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) - AndroidUtilities.dpf2(60.0f)) / AndroidUtilities.dpf2(115.0f)));
            int r22 = Math.round(r14);
            int r23 = r20 + r22;
            IosgramProfileV2Activity.m3979$$Nest$fgetcardsStack(this.this$0).layout(0, r22, r0, r23);
            int r24 = Math.max(Math.round(this.pinnedHeaderBottomY), r23);
            IosgramProfileV2Activity.m3993$$Nest$fgetsharedMediaLayout(this.this$0).layout(0, r24, r0, IosgramProfileV2Activity.m3993$$Nest$fgetsharedMediaLayout(this.this$0).getMeasuredHeight() + r24);
            SharedMediaLayout r25 = IosgramProfileV2Activity.m3993$$Nest$fgetsharedMediaLayout(this.this$0);
            if (r24 > (Math.round(this.pinnedHeaderBottomY) + 1)) goto L19;
            r3 = true;
        L19:
            r25.setPinnedToTop(r3);
            int r26 = Math.round(this.rowCenterY - AndroidUtilities.dpf2(19.0f));
            if (IosgramProfileV2Activity.m3975$$Nest$fgetbackNavBtn(this.this$0).getVisibility() == 8) goto L22;
            IosgramProfileV2Activity.m3975$$Nest$fgetbackNavBtn(this.this$0).layout(AndroidUtilities.dp(16.0f), r26, AndroidUtilities.dp(16.0f) + IosgramProfileV2Activity.m3975$$Nest$fgetbackNavBtn(this.this$0).getMeasuredWidth(), AndroidUtilities.dp(38.0f) + r26);
        L22:
            int r27 = r0 - AndroidUtilities.dp(16.0f);
            if (IosgramProfileV2Activity.m3989$$Nest$fgetmoreNavBtn(this.this$0).getVisibility() == 8) goto L26;
            int r28 = IosgramProfileV2Activity.m3989$$Nest$fgetmoreNavBtn(this.this$0).getMeasuredWidth();
            IosgramProfileV2Activity.m3989$$Nest$fgetmoreNavBtn(this.this$0).layout(r27 - r28, r26, r27, AndroidUtilities.dp(38.0f) + r26);
            r27 = r27 - (r28 + AndroidUtilities.dp(8.0f));
        L26:
            if (IosgramProfileV2Activity.m3983$$Nest$fgeteditNavBtn(this.this$0).getVisibility() == 8) goto L28;
            IosgramProfileV2Activity.m3983$$Nest$fgeteditNavBtn(this.this$0).layout(r27 - IosgramProfileV2Activity.m3983$$Nest$fgeteditNavBtn(this.this$0).getMeasuredWidth(), r26, r27, AndroidUtilities.dp(38.0f) + r26);
        L28:
            float r29 = computeCollapseProgress();
            float r30 = IosgramProfileV2Activity.m3976$$Nest$fgetbackdropView(this.this$0).currentColorPresence();
            float r31 = Math.max(r30, IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0));
            IosgramProfileV2Activity.m3975$$Nest$fgetbackNavBtn(this.this$0).setOverColorAmount(r31);
            IosgramProfileV2Activity.m3983$$Nest$fgeteditNavBtn(this.this$0).setOverColorAmount(r31);
            IosgramProfileV2Activity.m3989$$Nest$fgetmoreNavBtn(this.this$0).setOverColorAmount(r31);
            IosgramProfileV2Activity.m3990$$Nest$fgetmusicIslandView(this.this$0).setOverColorAmount(r30);
            IosgramProfileV2Activity.m3977$$Nest$fgetbalanceCapsuleView(this.this$0).setOverColorAmount(r30);
            IosgramProfileV2Activity.m3973$$Nest$fgetactionButtonsRow(this.this$0).setOverColorAmount(r30);
            IosgramProfileV2Activity.m3976$$Nest$fgetbackdropView(this.this$0).updateGeometry(r9 * 0.5f, (this.rowCenterY + AndroidUtilities.dpf2(64.0f)) - (IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) * 0.45f), r14, r29, IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0));
            return;
        L9:
            r7 = 198.0f;
            goto L10
        L5:
            r1 = false;
            goto L6
        }

        private float computeCollapseProgress() {
            float r0 = Math.max(AndroidUtilities.dpf2(150.0f), this.restFirstCardTopY - this.pinnedHeaderBottomY);
            return IosgramProfileV2Effects.UtilitiesClamp01(IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) / Math.min(AndroidUtilities.dpf2(190.0f), r0));
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void dispatchDraw(Canvas r34) {
            Canvas r1 = r34;
            int r9 = getWidth();
            int r2 = getHeight();
            if (r9 <= 0) goto L91;
            if (r2 <= 0) goto L92;
            boolean r10 = Theme.isCurrentThemeDark();
            if (r10 == false) goto L8;
            int r3 = -16777216;
        L9:
            r1.drawColor(r3);
            drawChild(r1, IosgramProfileV2Activity.m3976$$Nest$fgetbackdropView(this.this$0), getDrawingTime());
            IosgramProfileV2Effects.resolveIslandRect(this, r9, this.islandRect);
            float r8 = IosgramProfileV2Effects.UtilitiesClamp01(IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) / AndroidUtilities.dpf2(135.0f));
            float r4 = r9;
            float r5 = r4 * 0.5f;
            float r7 = this.rowCenterY + AndroidUtilities.dpf2(64.0f);
            float r15 = AndroidUtilities.dpf2(60.0f);
            if (IosgramProfileV2Activity.m3976$$Nest$fgetbackdropView(this.this$0) == null) goto L12;
            float r20 = IosgramProfileV2Activity.m3976$$Nest$fgetbackdropView(this.this$0).getAvatarBeatScale();
        L13:
            float r6 = IosgramProfileV2Effects.lerp(r7, this.islandRect.centerY(), r8);
            float r21 = (IosgramProfileV2Effects.suctionAvatarScale(r8) * r15) * r20;
            if (IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0) != null) goto L16;
        L18:
            float r13 = r5;
            float r17 = r8;
        L19:
            long r11 = getDrawingTime();
            if (IosgramProfileV2Activity.m3978$$Nest$fgetcapsulesRow(this.this$0).getVisibility() != 0) goto L23;
            drawChild(r1, IosgramProfileV2Activity.m3978$$Nest$fgetcapsulesRow(this.this$0), r11);
        L23:
            if (IosgramProfileV2Activity.m3973$$Nest$fgetactionButtonsRow(this.this$0).getVisibility() != 0) goto L25;
            drawChild(r1, IosgramProfileV2Activity.m3973$$Nest$fgetactionButtonsRow(this.this$0), r11);
        L25:
            drawChild(r1, IosgramProfileV2Activity.m3979$$Nest$fgetcardsStack(this.this$0), r11);
            drawChild(r1, IosgramProfileV2Activity.m3993$$Nest$fgetsharedMediaLayout(this.this$0), r11);
            float r16 = IosgramProfileV2Effects.UtilitiesClamp01((computeCollapseProgress() - 0.68f) / 0.28f) * (1.0f - IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0));
            if (r16 <= 0.005f) goto L35;
            if (r10 == false) goto L29;
            int r12 = -535423464;
        L30:
            this.pinnedBarPaint.setColor(ColorUtils.setAlphaComponent(r12, (int) (Color.alpha(r12) * r16)));
            float r14 = r6;
            float r18 = 1.0f;
            r1.drawRect(0.0f, 0.0f, r4, this.pinnedHeaderBottomY, this.pinnedBarPaint);
            Paint r19 = this.pinnedLinePaint;
            if (r10 == false) goto L33;
            int r22 = 704643071;
        L34:
            r19.setColor(ColorUtils.setAlphaComponent(r22, (int) (45.0f * r16)));
            float r23 = this.pinnedHeaderBottomY;
            r1 = r34;
            r1.drawLine(0.0f, r23, r4, r23, this.pinnedLinePaint);
        L37:
            if (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0) <= 0.005f) goto L46;
            float r24 = r13 - r15;
            float r25 = r7 - r15;
            float r26 = IosgramProfileV2Effects.lerp(r24, 0.0f, IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0));
            float r27 = IosgramProfileV2Effects.lerp(r25, 0.0f, IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0));
            float r110 = r15 * 2.0f;
            float r28 = IosgramProfileV2Effects.lerp(r24 + r110, r4, IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0));
            float r29 = IosgramProfileV2Effects.lerp(r25 + r110, r4, IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0));
            int r30 = Math.round(IosgramProfileV2Effects.lerp(r15, 0.0f, IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0)));
            boolean r31 = IosgramProfileV2Activity.m3986$$Nest$fgetfullPhotoReceiver(this.this$0).hasBitmapImage();
            IosgramProfileV2Activity r32 = this.this$0;
            if (r31 == false) goto L41;
            ImageReceiver r33 = IosgramProfileV2Activity.m3986$$Nest$fgetfullPhotoReceiver(r32);
        L42:
            r33.setRoundRadius(r30);
            r33.setAlpha(r18);
            r33.setImageCoords(r26, r27, r28 - r26, r29 - r27);
            r33.draw(r1);
            float r35 = AndroidUtilities.dpf2(188.0f) * IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0);
            if (r35 <= 2.0f) goto L45;
            float r210 = r29 - r35;
            this.photoScrimPaint.setShader(new LinearGradient(0.0f, r210, 0.0f, r29, 0, ColorUtils.setAlphaComponent(-1207959552, (int) (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0) * 190.0f)), Shader.TileMode.CLAMP));
            boolean r111 = true;
            r1.drawRect(r26, r210, r28, r29, this.photoScrimPaint);
        L72:
            boolean r112 = r111;
        L74:
            if (IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0) != null) goto L76;
        L78:
            drawMorphingTitleAndStatus(r1, r9, r10);
            if (IosgramProfileV2Activity.m3975$$Nest$fgetbackNavBtn(this.this$0).getVisibility() != 0) goto L82;
            drawChild(r1, IosgramProfileV2Activity.m3975$$Nest$fgetbackNavBtn(this.this$0), r11);
        L82:
            if (IosgramProfileV2Activity.m3983$$Nest$fgeteditNavBtn(this.this$0).getVisibility() != 0) goto L85;
            drawChild(r1, IosgramProfileV2Activity.m3983$$Nest$fgeteditNavBtn(this.this$0), r11);
        L85:
            if (IosgramProfileV2Activity.m3989$$Nest$fgetmoreNavBtn(this.this$0).getVisibility() != 0) goto L88;
            drawChild(r1, IosgramProfileV2Activity.m3989$$Nest$fgetmoreNavBtn(this.this$0), r11);
        L88:
            if (r20 <= 1.001f) goto L93;
            postInvalidateOnAnimation();
            return;
        L93:
            return;
        L76:
            if (IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0).hasGifts() == false) goto L78;
            IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0).drawHemisphere(r1, r112);
            goto L78
        L45:
            r111 = true;
            goto L72
        L41:
            r33 = IosgramProfileV2Activity.m3974$$Nest$fgetavatarReceiver(r32);
            goto L42
        L46:
            r111 = true;
            if (r17 >= 0.995f) goto L72;
            if (r21 <= 0.5f) goto L72;
            StoriesController r36 = this.this$0.getMessagesController().getStoriesController();
            if (IosgramProfileV2Activity.m3991$$Nest$fgetmyProfile(this.this$0) == false) goto L53;
        L57:
            float r37 = r14;
            float r38 = r13;
            r112 = true;
            boolean r211 = false;
            IosgramProfileV2Effects.drawSuctionNeck(r1, this.suctionPath, this.suctionBlackPaint, this.islandRect, r38, r37, r15, r17);
            if (IosgramProfileV2Activity.m3980$$Nest$fgetcurrentChat(this.this$0) != null) goto L60;
        L62:
            ImageReceiver r39 = IosgramProfileV2Activity.m3974$$Nest$fgetavatarReceiver(this.this$0);
            if (r211 == false) goto L65;
            float r40 = r21 * 0.5f;
        L66:
            r39.setRoundRadius(Math.round(r40));
            IosgramProfileV2Activity.m3974$$Nest$fgetavatarReceiver(this.this$0).setAlpha(r18 - IosgramProfileV2Effects.UtilitiesClamp01((r17 - 0.88f) / 0.12f));
            float r41 = r38 - r21;
            float r42 = r37 - r21;
            float r43 = r21 * 2.0f;
            IosgramProfileV2Activity.m3974$$Nest$fgetavatarReceiver(this.this$0).setImageCoords(r41, r42, r43, r43);
            IosgramProfileV2Activity.m3974$$Nest$fgetavatarReceiver(this.this$0).draw(r1);
            float r44 = IosgramProfileV2Effects.suctionDarkenAlpha(r17);
            if (r44 <= 0.01f) goto L74;
            this.suctionBlackPaint.setColor(-16777216);
            this.suctionBlackPaint.setAlpha((int) (r44 * 255.0f));
            this.avatarDrawRect.set(r41, r42, r38 + r21, r37 + r21);
            if (r211 == false) goto L71;
            r21 = r21 * 0.5f;
        L71:
            float r45 = r21;
            r1.drawRoundRect(this.avatarDrawRect, r45, r45, this.suctionBlackPaint);
            goto L74
        L65:
            r40 = r21;
            goto L66
        L60:
            if (ChatObject.isForum(IosgramProfileV2Activity.m3980$$Nest$fgetcurrentChat(this.this$0)) == false) goto L62;
            r211 = true;
            goto L62
        L53:
            if (r36.hasUnreadStories(IosgramProfileV2Activity.m3982$$Nest$fgetdialogId(this.this$0)) == false) goto L57;
            if (r17 >= 0.5f) goto L57;
            float r46 = r18 - IosgramProfileV2Effects.UtilitiesClamp01(r17 / 0.45f);
            this.storyRingPaint.setStrokeWidth(AndroidUtilities.dpf2(2.4f));
            this.storyRingPaint.setShader(new LinearGradient(r13 - r21, r14 - r21, r13 + r21, r14 + r21, new int[]{-13318311, -16726082, -16745729}, null, Shader.TileMode.CLAMP));
            this.storyRingPaint.setAlpha((int) (r46 * 255.0f));
            r1.drawCircle(r13, r14, r21 + AndroidUtilities.dpf2(3.8f), this.storyRingPaint);
            goto L57
        L33:
            r22 = 402653184;
            goto L34
        L29:
            r12 = -386270725;
            goto L30
        L35:
            r18 = 1.0f;
            r14 = r6;
            goto L37
        L16:
            if (IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0).hasGifts() == false) goto L18;
            float r113 = this.rowCenterY + AndroidUtilities.dpf2(36.0f);
            r13 = r5;
            r17 = r8;
            IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0).stepAndProject(r13, r7 - (IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) * 0.35f), r15, r113, r17, IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0));
            IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0).drawHemisphere(r1, false);
            goto L19
        L12:
            r20 = 1.0f;
            goto L13
        L8:
            r3 = -855305;
            goto L9
        L92:
            return;
        }

        private void drawMorphingTitleAndStatus(Canvas r20, int r21, boolean r22) {
            String r3 = IosgramProfileV2Activity.m4001$$Nest$mresolvePeerTitle(this.this$0);
            boolean[] r8 = new boolean[1];
            String r9 = IosgramProfileV2Activity.m4000$$Nest$mresolvePeerStatus(this.this$0, r8);
            float r5 = AndroidUtilities.dp(16.0f);
            if (IosgramProfileV2Activity.m3975$$Nest$fgetbackNavBtn(this.this$0).getVisibility() != 0) goto L5;
            r5 = IosgramProfileV2Activity.m3975$$Nest$fgetbackNavBtn(this.this$0).getRight() + AndroidUtilities.dp(10.0f);
        L5:
            float r4 = AndroidUtilities.dp(16.0f);
            int r6 = IosgramProfileV2Activity.m3983$$Nest$fgeteditNavBtn(this.this$0).getVisibility();
            IosgramProfileV2Activity r10 = this.this$0;
            if (r6 != 0) goto L9;
            r4 = Math.max(r4, (r21 - IosgramProfileV2Activity.m3983$$Nest$fgeteditNavBtn(r10).getLeft()) + AndroidUtilities.dp(10.0f));
        L11:
            float r11 = r21;
            float r7 = Math.max(AndroidUtilities.dp(90.0f), r11 - (Math.max(r5, r4) * 2.0f));
            float r12 = IosgramProfileV2Effects.UtilitiesClamp01((IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) - AndroidUtilities.dpf2(95.0f)) / AndroidUtilities.dpf2(60.0f)) * (1.0f - IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0));
            float r13 = (3.0f - (r12 * 2.0f)) * (r12 * r12);
            float r14 = IosgramProfileV2Effects.lerp(IosgramProfileV2Effects.lerp((this.rowCenterY + AndroidUtilities.dpf2(148.0f)) - (IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) * 0.72f), r11 - AndroidUtilities.dpf2(54.0f), IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0)), this.rowCenterY - AndroidUtilities.dpf2(7.0f), r13);
            float r15 = IosgramProfileV2Effects.lerp(AndroidUtilities.dpf2(26.0f), AndroidUtilities.dpf2(17.0f), r13);
            float r16 = IosgramProfileV2Activity.m3976$$Nest$fgetbackdropView(this.this$0).currentColorPresence();
            int r17 = -1;
            if (r22 == false) goto L14;
            int r18 = -1;
        L15:
            int r19 = ColorUtils.blendARGB(r18, -1, Math.max(r16, IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0)));
            if (r22 == true) goto L18;
            r17 = -16777216;
        L18:
            int r23 = ColorUtils.blendARGB(r19, r17, r13);
            IosFonts.paintSetTextSize(this.namePaint, r15);
            this.namePaint.setColor(r23);
            float r110 = IosgramProfileV2Effects.lerp(r21 - AndroidUtilities.dp(40.0f), r7, r13);
            if (r13 < 0.35f) goto L21;
        L25:
            CharSequence r2 = TextUtils.ellipsize(r3, this.namePaint, r110, TextUtils.TruncateAt.END);
            float r24 = (r11 - this.namePaint.measureText(r2, 0, r2.length())) * 0.5f;
            r20.drawText(r2, 0, r2.length(), IosgramProfileV2Effects.lerp(r24, r24, r13), r14 - ((this.namePaint.descent() + this.namePaint.ascent()) * 0.5f), this.namePaint);
        L27:
            if (TextUtils.isEmpty(r9) == true) goto L36;
            float r1 = IosgramProfileV2Effects.lerp(IosgramProfileV2Effects.lerp((this.rowCenterY + AndroidUtilities.dpf2(176.0f)) - (IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) * 0.72f), r11 - AndroidUtilities.dpf2(26.0f), IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0)), this.rowCenterY + AndroidUtilities.dpf2(10.5f), r13);
            float r25 = IosgramProfileV2Effects.lerp(AndroidUtilities.dpf2(15.5f), AndroidUtilities.dpf2(11.5f), r13);
            if (r8[0] == false) goto L31;
            int r26 = IosColors.accent();
        L34:
            int r27 = ColorUtils.blendARGB(ColorUtils.blendARGB(r26, -637534209, Math.max(r16, IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0))), r26, r13);
            IosFonts.paintSetTextSize(this.statusPaint, r25);
            this.statusPaint.setColor(r27);
            CharSequence r28 = TextUtils.ellipsize(r9, this.statusPaint, r110, TextUtils.TruncateAt.END);
            float r29 = this.statusPaint.measureText(r28, 0, r28.length());
            r20.drawText(r28, 0, r28.length(), (r11 - r29) * 0.5f, r1 - ((this.statusPaint.descent() + this.statusPaint.ascent()) * 0.5f), this.statusPaint);
            return;
        L31:
            if (r22 == false) goto L33;
            r26 = -1712591883;
            goto L34
        L33:
            r26 = -1724105661;
            goto L34
        L36:
            return;
        L21:
            if (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0) >= 0.5f) goto L25;
            if (this.namePaint.measureText(r3) <= r110) goto L25;
            StaticLayout r30 = StaticLayout.Builder.obtain(r3, 0, r3.length(), this.namePaint, Math.max(AndroidUtilities.dp(80.0f), (int) r110)).setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build();
            r20.save();
            r20.translate((r21 - r30.getWidth()) * 0.5f, r14 - (r30.getHeight() * 0.5f));
            r30.draw(r20);
            r20.restore();
            goto L27
        L14:
            r18 = -16777216;
            goto L15
        L9:
            if (IosgramProfileV2Activity.m3989$$Nest$fgetmoreNavBtn(r10).getVisibility() != 0) goto L11;
            r4 = Math.max(r4, (r21 - IosgramProfileV2Activity.m3989$$Nest$fgetmoreNavBtn(this.this$0).getLeft()) + AndroidUtilities.dp(10.0f));
            goto L11
        }

        private boolean isTouchInsideAvatar(float r7, float r8) {
            if (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0) <= 0.5f) goto L11;
            if (r8 > this.pinnedHeaderBottomY) goto L7;
        L9:
            return false;
        L7:
            if (r8 >= getWidth()) goto L9;
            return true;
        L11:
            if (IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) <= AndroidUtilities.dpf2(85.0f)) goto L13;
            return false;
        L13:
            float r0 = getWidth() * 0.5f;
            float r4 = (this.rowCenterY + AndroidUtilities.dpf2(64.0f)) - (IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) * 0.5f);
            float r6 = AndroidUtilities.dpf2(62.0f);
            float r9 = r7 - r0;
            float r10 = r8 - r4;
            if (((r9 * r9) + (r10 * r10)) > (r6 * r6)) goto L16;
            return true;
        L16:
            return false;
        }

        private boolean isTouchInsideSharedMedia(float r2) {
            if (IosgramProfileV2Activity.m3993$$Nest$fgetsharedMediaLayout(this.this$0) != null) goto L5;
            return false;
        L5:
            if (r2 < IosgramProfileV2Activity.m3993$$Nest$fgetsharedMediaLayout(this.this$0).getTop()) goto L10;
            return true;
        L10:
            return false;
        }

        @Override // android.view.ViewGroup, android.view.View
        public boolean dispatchTouchEvent(MotionEvent r5) {
            if (r5.getActionMasked() != 0) goto L16;
            if (this.scroller.isFinished() == true) goto L7;
            this.scroller.abortAnimation();
        L7:
            boolean r0 = false;
            this.flinging = false;
            float r1 = r5.getX();
            this.lastTouchX = r1;
            this.downTouchX = r1;
            float r2 = r5.getY();
            this.lastTouchY = r2;
            this.downTouchY = r2;
            this.draggingScroll = false;
            if (isTouchInsideAvatar(this.downTouchX, r2) == true) goto L10;
        L14:
            this.tapCandidateOnAvatar = r0;
            goto L16
        L10:
            if (IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0) != null) goto L12;
        L13:
            r0 = true;
            goto L14
        L12:
            if (IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0).findHitSlot(this.downTouchX, this.downTouchY) != null) goto L14;
        L16:
            return super.dispatchTouchEvent(r5);
        }

        @Override // android.view.ViewGroup
        public boolean onInterceptTouchEvent(MotionEvent r9) {
            int r0 = r9.getActionMasked();
            float r1 = r9.getX();
            float r2 = r9.getY();
            if (r2 > this.pinnedHeaderBottomY) goto L12;
            if (isInsideVisibleView(IosgramProfileV2Activity.m3975$$Nest$fgetbackNavBtn(this.this$0), r1, r2) == false) goto L7;
        L10:
            return false;
        L7:
            if (isInsideVisibleView(IosgramProfileV2Activity.m3983$$Nest$fgeteditNavBtn(this.this$0), r1, r2) == true) goto L10;
            if (isInsideVisibleView(IosgramProfileV2Activity.m3989$$Nest$fgetmoreNavBtn(this.this$0), r1, r2) == true) goto L10;
        L12:
            if (r0 != 0) goto L23;
            if (IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0) == null) goto L23;
            if (IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0).hasGifts() == false) goto L23;
            if (isTouchInsideSharedMedia(r2) == true) goto L23;
            if (IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0).findHitSlot(r1, r2) == null) goto L23;
            return true;
        L23:
            if (isTouchInsideSharedMedia(this.downTouchY) == false) goto L26;
            return false;
        L26:
            if (r0 != 2) goto L33;
            float r3 = r1 - this.downTouchX;
            float r5 = r2 - this.downTouchY;
            if (Math.abs(r5) <= this.touchSlop) goto L33;
            if (Math.abs(r5) <= (Math.abs(r3) * 1.15f)) goto L33;
            this.draggingScroll = true;
            this.tapCandidateOnAvatar = false;
            this.lastTouchX = r1;
            this.lastTouchY = r2;
            initOrTrackVelocity(r9);
            return true;
        L33:
            return false;
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r15) {
            float r0 = r15.getX();
            float r1 = r15.getY();
            int r2 = r15.getActionMasked();
            if (IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0) != null) goto L5;
        L10:
            MotionEvent r8 = r15;
        L11:
            initOrTrackVelocity(r8);
            if (r2 == 0) goto L70;
            float r16 = 1.0f;
            if (r2 == 1) goto L46;
            if (r2 != 2) goto L18;
            float r17 = this.lastTouchY - r1;
            float r3 = r1 - this.downTouchY;
            if (this.draggingScroll == true) goto L41;
            if (Math.abs(r3) <= this.touchSlop) goto L41;
            if (Math.abs(r3) <= Math.abs(r0 - this.downTouchX)) goto L41;
            this.draggingScroll = true;
            this.tapCandidateOnAvatar = false;
            if (IosgramProfileV2Activity.m3984$$Nest$fgetexpandAnimator(this.this$0) == null) goto L41;
            IosgramProfileV2Activity.m3984$$Nest$fgetexpandAnimator(this.this$0).cancel();
        L41:
            if (this.draggingScroll == false) goto L43;
            applyScrollDelta(r17);
        L43:
            this.lastTouchX = r0;
            this.lastTouchY = r1;
            return true;
        L18:
            if (r2 == 3) goto L22;
            return super.onTouchEvent(r8);
        L22:
            if (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0) > 0.0f) goto L24;
        L29:
            this.draggingScroll = false;
            this.tapCandidateOnAvatar = false;
            recycleVelocity();
            return true;
        L24:
            if (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0) >= 1.0f) goto L29;
            IosgramProfileV2Activity r4 = this.this$0;
            if (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(r4) >= 0.5f) goto L28;
            r16 = 0.0f;
        L28:
            IosgramProfileV2Activity.m3996$$Nest$manimateExpandTo(r4, r16);
            goto L29
        L46:
            if (this.draggingScroll == true) goto L54;
            if (this.tapCandidateOnAvatar == false) goto L54;
            if (isTouchInsideAvatar(r0, r1) == false) goto L54;
            recycleVelocity();
            IosgramProfileV2Activity.m3998$$Nest$monAvatarTapped(this.this$0);
            return true;
        L54:
            if (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0) <= 0.0f) goto L62;
            if (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0) >= 1.0f) goto L62;
            IosgramProfileV2Activity r5 = this.this$0;
            if (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(r5) >= 0.36f) goto L60;
            r16 = 0.0f;
        L60:
            IosgramProfileV2Activity.m3996$$Nest$manimateExpandTo(r5, r16);
        L68:
            this.draggingScroll = false;
            this.tapCandidateOnAvatar = false;
            recycleVelocity();
            return true;
        L62:
            if (this.draggingScroll == false) goto L68;
            VelocityTracker r18 = this.velocityTracker;
            if (r18 == null) goto L68;
            r18.computeCurrentVelocity(1000, this.maxFlingVel);
            float r19 = -this.velocityTracker.getYVelocity();
            if (Math.abs(r19) <= this.minFlingVel) goto L68;
            startCoordinatedFling((int) r19);
            goto L68
        L70:
            this.lastTouchX = r0;
            this.lastTouchY = r1;
            return true;
        L5:
            if (IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0).hasGifts() == false) goto L10;
            r8 = r15;
            if (IosgramProfileV2Activity.m3987$$Nest$fgetgiftOrbits(this.this$0).onTouchEvent(r8, getWidth() * 0.5f, (this.rowCenterY + AndroidUtilities.dpf2(64.0f)) - (IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) * 0.35f), AndroidUtilities.dpf2(60.0f), IosgramProfileV2Effects.UtilitiesClamp01(IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) / AndroidUtilities.dpf2(135.0f)), IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0)) == false) goto L11;
            this.tapCandidateOnAvatar = false;
            return true;
        }

        private void applyScrollDelta(float r7) {
            if (r7 != 0.0f) goto L5;
            return;
        L5:
            if (IosgramProfileV2Activity.m3981$$Nest$fgetcurrentUser(this.this$0) == null) goto L9;
            if (IosgramProfileV2Activity.m3981$$Nest$fgetcurrentUser(this.this$0).photo == null) goto L9;
        L12:
            boolean r2 = true;
        L15:
            if (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0) <= 0.0f) goto L17;
        L41:
            float r0 = Math.max(AndroidUtilities.dpf2(160.0f), getWidth() * 0.55f);
            IosgramProfileV2Activity r1 = this.this$0;
            IosgramProfileV2Activity.m3994$$Nest$fputexpandProgress(r1, IosgramProfileV2Effects.UtilitiesClamp01(IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(r1) - (r7 / r0)));
            requestLayout();
            invalidate();
            return;
        L17:
            if (r7 < 0.0f) goto L19;
        L21:
            if (r7 <= 0.0f) goto L31;
            float r3 = this.maxHeaderCardsScroll - IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0);
            if (r3 <= 0.0f) goto L26;
            float r4 = Math.min(r7, r3);
            IosgramProfileV2Activity r5 = this.this$0;
            IosgramProfileV2Activity.m3995$$Nest$fputscrollOffsetY(r5, IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(r5) + r4);
            r7 = r7 - r4;
            requestLayout();
            invalidate();
        L26:
            if (r7 <= 0.5f) goto L44;
            RecyclerListView r6 = IosgramProfileV2Activity.m3997$$Nest$mgetCurrentInnerMediaListView(this.this$0);
            if (r6 == null) goto L45;
            r6.scrollBy(0, Math.round(r7));
            return;
        L45:
            return;
        L44:
            return;
        L31:
            RecyclerListView r8 = IosgramProfileV2Activity.m3997$$Nest$mgetCurrentInnerMediaListView(this.this$0);
            if (r8 == null) goto L38;
            if (r8.canScrollVertically(-1) == false) goto L38;
            r8.scrollBy(0, Math.round(r7));
            return;
        L38:
            if (IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) <= 0.0f) goto L46;
            IosgramProfileV2Activity r9 = this.this$0;
            IosgramProfileV2Activity.m3995$$Nest$fputscrollOffsetY(r9, Math.max(0.0f, IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(r9) + r7));
            requestLayout();
            invalidate();
            return;
        L46:
            return;
        L19:
            if (IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) > 0.5f) goto L21;
            if (r2 == true) goto L41;
        L9:
            if (IosgramProfileV2Activity.m3980$$Nest$fgetcurrentChat(this.this$0) != null) goto L11;
        L13:
            r2 = false;
            goto L15
        L11:
            if (IosgramProfileV2Activity.m3980$$Nest$fgetcurrentChat(this.this$0).photo == null) goto L13;
            goto L12
        }

        private void startCoordinatedFling(int r12) {
            this.scroller.forceFinished(true);
            this.lastScrollerY = 0;
            this.flinging = true;
            this.scroller.fling(0, 0, 0, r12, 0, 0, -AndroidUtilities.dp(8000.0f), AndroidUtilities.dp(8000.0f));
            postInvalidateOnAnimation();
        }

        @Override // android.view.View
        public void computeScroll() {
            if (this.flinging == true) goto L5;
            return;
        L5:
            if (this.scroller.computeScrollOffset() == false) goto L16;
            int r0 = this.scroller.getCurrY();
            int r1 = r0 - this.lastScrollerY;
            this.lastScrollerY = r0;
            if (r1 == 0) goto L10;
            applyScrollDelta(r1);
        L10:
            if (this.scroller.isFinished() == true) goto L13;
            postInvalidateOnAnimation();
            return;
        L13:
            this.flinging = false;
            return;
        }

        void smoothScrollToPinnedMedia() {
            this.scroller.forceFinished(true);
            this.lastScrollerY = 0;
            this.flinging = true;
            int r6 = Math.round(this.maxHeaderCardsScroll - IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0));
            if (Math.abs(r6) <= 1) goto L6;
            this.scroller.startScroll(0, 0, 0, r6, 340);
            postInvalidateOnAnimation();
            return;
        }

        void smoothScrollToTop() {
            RecyclerListView r0 = IosgramProfileV2Activity.m3997$$Nest$mgetCurrentInnerMediaListView(this.this$0);
            if (r0 == null) goto L6;
            r0.scrollToPosition(0);
        L6:
            if (IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) <= 1.0f) goto L9;
            this.scroller.forceFinished(true);
            this.lastScrollerY = 0;
            this.flinging = true;
            this.scroller.startScroll(0, 0, 0, -Math.round(IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0)), 340);
            postInvalidateOnAnimation();
            return;
        }

        public void onNestedScrollAccepted(View r2, View r3, int r4, int r5) {
            this.nestedHelper.onNestedScrollAccepted(r2, r3, r4, r5);
            if (this.scroller.isFinished() == true) goto L5;
            this.scroller.abortAnimation();
        L5:
            this.flinging = false;
        }

        public void onStopNestedScroll(View r3, int r4) {
            this.nestedHelper.onStopNestedScroll(r3, r4);
            if (r4 != 0) goto L13;
            float r5 = 0.0f;
            if (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0) > 0.0f) goto L7;
            return;
        L7:
            if (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0) >= 1.0f) goto L15;
            IosgramProfileV2Activity r2 = this.this$0;
            if (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(r2) < 0.36f) goto L11;
            r5 = 1.0f;
        L11:
            IosgramProfileV2Activity.m3996$$Nest$manimateExpandTo(r2, r5);
            return;
        L15:
            return;
        }

        public void onNestedPreScroll(View r5, int r6, int r7, int[] r8, int r9) {
            if (r7 == 0) goto L13;
            if (r7 > 0) goto L5;
            return;
        L5:
            if (IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(this.this$0) <= 0.0f) goto L9;
            if (r9 != 0) goto L15;
            float r10 = Math.max(AndroidUtilities.dpf2(160.0f), getWidth() * 0.55f);
            IosgramProfileV2Activity r11 = this.this$0;
            IosgramProfileV2Activity.m3994$$Nest$fputexpandProgress(r11, IosgramProfileV2Effects.UtilitiesClamp01(IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(r11) - (r7 / r10)));
            r8[1] = r7;
            requestLayout();
            invalidate();
            return;
        L15:
            return;
        L9:
            float r12 = this.maxHeaderCardsScroll - IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0);
            if (r12 <= 0.5f) goto L16;
            int r13 = (int) Math.min(r7, Math.ceil(r12));
            IosgramProfileV2Activity r14 = this.this$0;
            IosgramProfileV2Activity.m3995$$Nest$fputscrollOffsetY(r14, Math.min(this.maxHeaderCardsScroll, IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(r14) + r13));
            r8[1] = r13;
            requestLayout();
            invalidate();
            return;
        L16:
            return;
        }

        public void onNestedScroll(View r1, int r2, int r3, int r4, int r5, int r6, int[] r7) {
            if (r5 < 0) goto L4;
            return;
        L4:
            if (IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) <= 0.0f) goto L7;
            float r8 = Math.max(r5, -IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0));
            IosgramProfileV2Activity r9 = this.this$0;
            IosgramProfileV2Activity.m3995$$Nest$fputscrollOffsetY(r9, Math.max(0.0f, IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(r9) + r8));
            r7[1] = Math.round(r8);
            requestLayout();
            invalidate();
            return;
        L7:
            if (r6 == 0) goto L9;
            return;
        L9:
            if (IosgramProfileV2Activity.m3981$$Nest$fgetcurrentUser(this.this$0) == null) goto L13;
            if (IosgramProfileV2Activity.m3981$$Nest$fgetcurrentUser(this.this$0).photo == null) goto L13;
        L16:
            float r10 = Math.max(AndroidUtilities.dpf2(160.0f), getWidth() * 0.55f);
            IosgramProfileV2Activity r11 = this.this$0;
            IosgramProfileV2Activity.m3994$$Nest$fputexpandProgress(r11, IosgramProfileV2Effects.UtilitiesClamp01(IosgramProfileV2Activity.m3985$$Nest$fgetexpandProgress(r11) - (r5 / r10)));
            r7[1] = r5;
            requestLayout();
            invalidate();
            return;
        L13:
            if (IosgramProfileV2Activity.m3980$$Nest$fgetcurrentChat(this.this$0) != null) goto L15;
            return;
        L15:
            if (IosgramProfileV2Activity.m3980$$Nest$fgetcurrentChat(this.this$0).photo != null) goto L16;
        }

        public void onNestedScroll(View r10, int r11, int r12, int r13, int r14, int r15) {
            onNestedScroll(r10, r11, r12, r13, r14, r15, new int[2]);
        }

        @Override // android.view.ViewGroup, android.view.ViewParent
        public boolean onNestedPreFling(View r2, float r3, float r4) {
            if (r4 > 0.0f) goto L5;
            return false;
        L5:
            if (IosgramProfileV2Activity.m3992$$Nest$fgetscrollOffsetY(this.this$0) >= (this.maxHeaderCardsScroll - 1.0f)) goto L10;
            startCoordinatedFling((int) r4);
            return true;
        L10:
            return false;
        }

        @Override // android.view.ViewGroup
        public int getNestedScrollAxes() {
            return this.nestedHelper.getNestedScrollAxes();
        }

        private boolean isInsideVisibleView(View r1, float r2, float r3) {
            if (r1 != null) goto L4;
            return false;
        L4:
            if (r1.getVisibility() == 0) goto L6;
            return false;
        L6:
            if (r2 >= r1.getLeft()) goto L8;
            return false;
        L8:
            if (r2 <= r1.getRight()) goto L10;
            return false;
        L10:
            if (r3 >= r1.getTop()) goto L12;
            return false;
        L12:
            if (r3 > r1.getBottom()) goto L21;
            return true;
        L21:
            return false;
        }

        private void initOrTrackVelocity(MotionEvent r2) {
            VelocityTracker r0 = this.velocityTracker;
            if (r0 != null) goto L5;
            r0 = VelocityTracker.obtain();
            this.velocityTracker = r0;
        L5:
            r0.addMovement(r2);
        }

        private void recycleVelocity() {
            VelocityTracker r0 = this.velocityTracker;
            if (r0 == null) goto L6;
            r0.recycle();
            this.velocityTracker = null;
            return;
        }
    }

    /* JADX INFO: renamed from: $r8$lambda$-mcDtuPiQQ-7919_AYrT4gmubC4, reason: not valid java name */
    public static /* synthetic */ void m3950$r8$lambda$mcDtuPiQQ7919_AYrT4gmubC4(IosgramProfileV2Activity r0, String r1) {
        r0.lambda$showPhoneOptionsPopup$54(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$0K-s0IhPtMllh745Zuk0VJsf7QA, reason: not valid java name */
    public static /* synthetic */ void m3951$r8$lambda$0Ks0IhPtMllh745Zuk0VJsf7QA(IosgramProfileV2Activity r0, String r1) {
        r0.lambda$showUsernamePopup$55(r1);
    }

    public static /* synthetic */ void $r8$lambda$0ZSyeGMifPn2_dddB2MpJ5rmalU(IosgramProfileV2Activity r0) {
        r0.lambda$bindNavAndActionButtons$21();
    }

    /* JADX INFO: renamed from: $r8$lambda$1ABhunfpuML-Ld5L9dIJcK7m8l8, reason: not valid java name */
    public static /* synthetic */ void m3952$r8$lambda$1ABhunfpuMLLd5L9dIJcK7m8l8(IosgramProfileV2Activity r0) {
        r0.openPeerQrSheet();
    }

    /* JADX INFO: renamed from: $r8$lambda$2dSWLQBmD_3IL-GWodxxlzhcwa8, reason: not valid java name */
    public static /* synthetic */ void m3953$r8$lambda$2dSWLQBmD_3ILGWodxxlzhcwa8(IosgramProfileV2Activity r0) {
        r0.lambda$bindNavAndActionButtons$19();
    }

    public static /* synthetic */ void $r8$lambda$3NfWwEevnBpFy4EgyQVQMjxOT50(IosgramProfileV2Activity r0, float r1) {
        r0.lambda$createView$2(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$74gc39WmBkDjh-GSLv5xR6T6rHs, reason: not valid java name */
    public static /* synthetic */ void m3954$r8$lambda$74gc39WmBkDjhGSLv5xR6T6rHs(IosgramProfileV2Activity r0) {
        r0.startOrJoinGroupCall();
    }

    public static /* synthetic */ void $r8$lambda$8jAE7_sGt8SZQZWtnQH1t72Tvew(IosgramProfileV2Activity r0) {
        r0.lambda$bindNavAndActionButtons$10();
    }

    public static /* synthetic */ void $r8$lambda$9LhWOJAIdd5MQASBqte2z4Q7gzU(IosgramProfileV2Activity r0) {
        r0.lambda$bindNavAndActionButtons$15();
    }

    public static /* synthetic */ void $r8$lambda$9MeNRNz2AHF9ff3n3KGuHlCZTHE(IosgramProfileV2Activity r0) {
        r0.lambda$toggleOrShowMuteMenu$46();
    }

    /* JADX INFO: renamed from: $r8$lambda$9vadaiyDQCODOL5ugYk-XuYoJaI, reason: not valid java name */
    public static /* synthetic */ void m3955$r8$lambda$9vadaiyDQCODOL5ugYkXuYoJaI(IosgramProfileV2Activity r0) {
        r0.lambda$showMoreMenu$48();
    }

    public static /* synthetic */ void $r8$lambda$A5nSVjJSRhXf5_aac87FDB_mILw(IosgramProfileV2Activity r0, AlertDialog r1, int r2) {
        r0.lambda$confirmStartSecretChat$57(r1, r2);
    }

    public static /* synthetic */ boolean $r8$lambda$AaMykH6HY4sbz1tANciSmGwZnTA(IosgramProfileV2Activity r0, String r1, View r2) {
        return r0.lambda$bindCardsIfNeeded$31(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$DeViGy_pvD4O9ejXLyE_oEZddzA(IosgramProfileV2Activity r0) {
        r0.openChatWithPeer();
    }

    public static /* synthetic */ void $r8$lambda$F0UDF9V_XGygA5nMrDg1ZFmGw5o(IosgramProfileV2Activity r0) {
        r0.lambda$bindCardsIfNeeded$39();
    }

    /* JADX INFO: renamed from: $r8$lambda$FKLy-no81A7OmgyARoFg5gcGhtk, reason: not valid java name */
    public static /* synthetic */ void m3956$r8$lambda$FKLyno81A7OmgyARoFg5gcGhtk(IosgramProfileV2Activity r0, TLRPC.Chat r1, TLObject r2, TLRPC$TL_error r3) {
        r0.lambda$loadPersonalChannelMessage$62(r1, r2, r3);
    }

    public static /* synthetic */ boolean $r8$lambda$GhboxlNDO7DVX9jcfH8JuwZGXQ0(IosgramProfileV2Activity r0, View r1) {
        return r0.lambda$bindNavAndActionButtons$20(r1);
    }

    public static /* synthetic */ void $r8$lambda$H5jWB9OHfAoRSuHj322dv0OVPvY(IosgramProfileV2Activity r0) {
        r0.openProfileMusicPlaylist();
    }

    public static /* synthetic */ void $r8$lambda$HeSEimGxvAevNiZxvNc3Cxh8rYA(IosgramProfileV2Activity r0, IosgramProfileV2Views.InfoFieldRowView r1, String r2, View r3) {
        r0.lambda$bindCardsIfNeeded$26(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$HlrRxy2bPluNagvNJ0e2KBt9uwg(IosgramProfileV2Activity r0) {
        r0.openChatSearch();
    }

    public static /* synthetic */ void $r8$lambda$Ilq15g2Pru9VfVHjzAn4l3ggkY4(IosgramProfileV2Activity r0) {
        r0.lambda$showMoreMenu$51();
    }

    public static /* synthetic */ void $r8$lambda$JEhb91hfgPGF9GgrDom2gJwsxPs(IosgramProfileV2Activity r0) {
        r0.lambda$toggleOrShowMuteMenu$45();
    }

    public static /* synthetic */ void $r8$lambda$LbWZvnaufp4YYuprzcMNY1c3Vro(IosgramProfileV2Activity r0) {
        r0.lambda$showMoreMenu$47();
    }

    public static /* synthetic */ void $r8$lambda$LqAhCpk331mCk4Ip8IdAyUNlBWc(IosgramProfileV2Activity r0, View r1) {
        r0.lambda$createView$6(r1);
    }

    public static /* synthetic */ void $r8$lambda$MxZFsP6eLQR6D3zLV1L5AHJs1jo(IosgramProfileV2Activity r0, String r1, View r2) {
        r0.lambda$bindCardsIfNeeded$35(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$NpunobHuodBoz_Y01-jp0-e6YvM, reason: not valid java name */
    public static /* synthetic */ boolean m3957$r8$lambda$NpunobHuodBoz_Y01jp0e6YvM(IosgramProfileV2Activity r0, String r1, View r2) {
        return r0.lambda$bindCardsIfNeeded$34(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$P1BlcZLGxBSLBxxssq_6q-qRMy4, reason: not valid java name */
    public static /* synthetic */ void m3958$r8$lambda$P1BlcZLGxBSLBxxssq_6qqRMy4(IosgramProfileV2Activity r0) {
        r0.openEditScreen();
    }

    public static /* synthetic */ void $r8$lambda$Pe6StptYhzVRZvsBBc1Yc3reClo(IosgramProfileV2Activity r0, String r1, View r2) {
        r0.lambda$bindCardsIfNeeded$29(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$Py29RsY2vkFOhV2QkBLrdTO0bB0(IosgramProfileV2Activity r0) {
        r0.lambda$bindNavAndActionButtons$22();
    }

    /* JADX INFO: renamed from: $r8$lambda$QTTl9TjQqWmFi4-ZXK6cvVm0Dec, reason: not valid java name */
    public static /* synthetic */ void m3959$r8$lambda$QTTl9TjQqWmFi4ZXK6cvVm0Dec(IosgramProfileV2Activity r0) {
        r0.lambda$bindNavAndActionButtons$9();
    }

    public static /* synthetic */ void $r8$lambda$QpFP_SkQCZixsDjQrDI9LIwlgMo(IosgramProfileV2Activity r0) {
        r0.lambda$bindNavAndActionButtons$14();
    }

    public static /* synthetic */ void $r8$lambda$Sy1Le6lTAQxaYUa3Dh0eocE_y7U(IosgramProfileV2Activity r0) {
        r0.lambda$showMoreMenu$49();
    }

    public static /* synthetic */ void $r8$lambda$T1UMfMXTNJf3xU2YrxlIrNyiecs(IosgramProfileV2Activity r0, TLRPC.Chat r1) {
        r0.lambda$bindCardsIfNeeded$23(r1);
    }

    public static /* synthetic */ void $r8$lambda$T5kc_YQyXfFRb30jX6fEhqc1yTE(IosgramProfileV2Activity r0, ValueAnimator r1) {
        r0.lambda$animateExpandTo$63(r1);
    }

    public static /* synthetic */ void $r8$lambda$VDhrtRBvaK0GeYADh_XjW8wGOEU(IosgramProfileV2Activity r0) {
        r0.lambda$showPhoneOptionsPopup$52();
    }

    public static /* synthetic */ void $r8$lambda$VGHCJFEpRi_LbFA9X9YVYj2R2Gs(IosgramProfileV2Activity r0) {
        r0.toggleBlockPeer();
    }

    /* JADX INFO: renamed from: $r8$lambda$VXfz-bbT9VVMrJXSQGeQQ2SexiU, reason: not valid java name */
    public static /* synthetic */ void m3960$r8$lambda$VXfzbbT9VVMrJXSQGeQQ2SexiU(IosgramProfileV2Activity r0) {
        r0.lambda$bindNavAndActionButtons$8();
    }

    public static /* synthetic */ void $r8$lambda$WOgBWjKTZEEK4qOypfkO9nJ0TVk(IosgramProfileV2Activity r0, String r1) {
        r0.lambda$showPhoneOptionsPopup$53(r1);
    }

    public static /* synthetic */ void $r8$lambda$XVULbhF_ZPcIwIxwJ6fXdIqcPNY(IosgramProfileV2Activity r0, IosgramProfileV2Views.InfoFieldRowView r1, boolean r2, View r3) {
        r0.lambda$bindCardsIfNeeded$24(r1, r2, r3);
    }

    public static /* synthetic */ boolean $r8$lambda$_M9XOJXvdtSiGK8vIuXJhQSnAjs(IosgramProfileV2Activity r0, String r1, View r2) {
        return r0.lambda$bindCardsIfNeeded$30(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$_PUuq17tInXZKrC38wSZaCKf8r4(IosgramProfileV2Activity r0) {
        r0.sharePeer();
    }

    public static /* synthetic */ void $r8$lambda$_XiN619HlIDzW8iAsigkHHnzA0U(IosgramProfileV2Activity r0) {
        r0.lambda$toggleOrShowMuteMenu$42();
    }

    /* JADX INFO: renamed from: $r8$lambda$aSVlddFF-zZfokesxDC9TKdrSjg, reason: not valid java name */
    public static /* synthetic */ boolean m3961$r8$lambda$aSVlddFFzZfokesxDC9TKdrSjg(IosgramProfileV2Activity r0, String r1, View r2) {
        return r0.lambda$bindCardsIfNeeded$27(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$avsygvqP9SGQe4sZaHaAuoBZtss(IosgramProfileV2Activity r0) {
        r0.lambda$bindNavAndActionButtons$7();
    }

    public static /* synthetic */ void $r8$lambda$axxjMjc_HH5CbYsZ6J25SfdfuLE(IosgramProfileV2Activity r0, String r1, TLRPC.GeoPoint r2, View r3) {
        r0.lambda$bindCardsIfNeeded$33(r1, r2, r3);
    }

    public static /* synthetic */ boolean $r8$lambda$bjpscO_Wuil_myJMqoVhxY15cak(IosgramProfileV2Activity r0, long r1, int r3, int r4, int r5, StoryViewer.TransitionViewHolder r6) {
        return r0.lambda$onAvatarTapped$64(r1, r3, r4, r5, r6);
    }

    /* JADX INFO: renamed from: $r8$lambda$c-1wbh_-uirdqXcVGv1KSsq1r6M, reason: not valid java name */
    public static /* synthetic */ void m3962$r8$lambda$c1wbh_uirdqXcVGv1KSsq1r6M(IosgramProfileV2Activity r0, View r1) {
        r0.lambda$createView$3(r1);
    }

    public static /* synthetic */ void $r8$lambda$deKEY724VSDtu4TNeP7htKKcmQk(IosgramProfileV2Activity r0) {
        r0.confirmStartSecretChat();
    }

    public static /* synthetic */ void $r8$lambda$dthD78XC1qca0hRfy8I1ulq_At8(IosgramProfileV2Activity r0, TLRPC.messages_Messages r1, TLRPC.Chat r2) {
        r0.lambda$loadPersonalChannelMessage$61(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$edY8sItZIQvJ9zzTli6JXUqcVTU(IosgramProfileV2Activity r0) {
        r0.openSendGiftSheet();
    }

    public static /* synthetic */ void $r8$lambda$eeyXT4CORa6jR4M8HwIKCf_fsfM(IosgramProfileV2Activity r0, boolean r1) {
        r0.lambda$startPeerCall$40(r1);
    }

    public static /* synthetic */ boolean $r8$lambda$etN3WwpGzeT9r6aa4U5oKXoQHVo(IosgramProfileV2Activity r0, View r1) {
        return r0.lambda$bindNavAndActionButtons$12(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$f6MUt_92HkuYpxDR4sv-KsikKJA, reason: not valid java name */
    public static /* synthetic */ void m3963$r8$lambda$f6MUt_92HkuYpxDR4svKsikKJA(IosgramProfileV2Activity r0) {
        r0.confirmLeaveChat();
    }

    public static /* synthetic */ void $r8$lambda$fbqI8rtsWZu4fKBIUy4iMizVWwE(IosgramProfileV2Activity r0) {
        r0.lambda$bindNavAndActionButtons$16();
    }

    public static /* synthetic */ void $r8$lambda$g6xRIUQ9vi6ZCNOsHvKFORiIPyI(IosgramProfileV2Activity r0, View r1) {
        r0.lambda$createView$1(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$iWyOVB7C7KNjt-GD2gi45S6w5JI, reason: not valid java name */
    public static /* synthetic */ void m3964$r8$lambda$iWyOVB7C7KNjtGD2gi45S6w5JI(IosgramProfileV2Activity r0) {
        r0.lambda$showMoreMenu$50();
    }

    public static /* synthetic */ void $r8$lambda$kbvCLtWMaN2UXjDl6UiipcS6w9o(IosgramProfileV2Activity r0, String r1, TLRPC.GeoPoint r2) {
        r0.lambda$bindCardsIfNeeded$32(r1, r2);
    }

    public static /* synthetic */ boolean $r8$lambda$mMIafN20Ng4XKe69JGEpbMRFoOo(IosgramProfileV2Activity r0, DialogsActivity r1, ArrayList r2, CharSequence r3, boolean r4, boolean r5, int r6, int r7, TopicsFragment r8) {
        return r0.lambda$inviteBotToGroup$58(r1, r2, r3, r4, r5, r6, r7, r8);
    }

    /* JADX INFO: renamed from: $r8$lambda$nQINV3Xdu7MtO41JXQ6WvoRzl-U, reason: not valid java name */
    public static /* synthetic */ void m3965$r8$lambda$nQINV3Xdu7MtO41JXQ6WvoRzlU(IosgramProfileV2Activity r0) {
        r0.lambda$toggleOrShowMuteMenu$43();
    }

    public static /* synthetic */ boolean $r8$lambda$npyqPAcWt4Ukxohn9ipalQ7F3EQ(IosgramProfileV2Activity r0, View r1) {
        return r0.lambda$bindNavAndActionButtons$17(r1);
    }

    public static /* synthetic */ void $r8$lambda$oDVzTIflV1WSTgWtPdNgNsEiflw(IosgramProfileV2Activity r0) {
        r0.lambda$bindCardsIfNeeded$36();
    }

    /* JADX INFO: renamed from: $r8$lambda$pB3zP-2CPzV15cq2Rxu3J10SgGk, reason: not valid java name */
    public static /* synthetic */ void m3966$r8$lambda$pB3zP2CPzV15cq2Rxu3J10SgGk(IosgramProfileV2Activity r0) {
        r0.lambda$bindNavAndActionButtons$13();
    }

    public static /* synthetic */ void $r8$lambda$pbY6fECMULLAQQVpj12ewpPcPcQ(IosgramProfileV2Activity r0) {
        r0.lambda$bindNavAndActionButtons$18();
    }

    public static /* synthetic */ void $r8$lambda$pjO4vsLMW84FrCSm3JLWOLAkb7g(IosgramProfileV2Activity r0, View r1) {
        r0.lambda$createView$4(r1);
    }

    public static /* synthetic */ void $r8$lambda$q08O3XOYxxWi3yG8dyHlVXC22f0(IosgramProfileV2Activity r0, View r1) {
        r0.lambda$createView$5(r1);
    }

    public static /* synthetic */ boolean $r8$lambda$q3qdPKer6sXuGp3FCwkMGqRf98A(IosgramProfileV2Activity r0, IosgramProfileV2Views.InfoFieldRowView r1, boolean r2, View r3) {
        return r0.lambda$bindCardsIfNeeded$25(r1, r2, r3);
    }

    /* JADX INFO: renamed from: $r8$lambda$rFGRL8YN3eujKgNOX-uVFVyq8ZE, reason: not valid java name */
    public static /* synthetic */ void m3967$r8$lambda$rFGRL8YN3eujKgNOXuVFVyq8ZE(IosgramProfileV2Activity r0, TL_stars.SavedStarGift r1) {
        r0.lambda$createView$0(r1);
    }

    public static /* synthetic */ void $r8$lambda$rr35R1uBmDY8CJSZEJUaztJGxtI(IosgramProfileV2Activity r0, boolean r1) {
        r0.lambda$confirmLeaveChat$60(r1);
    }

    public static /* synthetic */ void $r8$lambda$sRmssLBdpIu2fKVyupH8xn4s4sg(IosgramProfileV2Activity r0) {
        r0.lambda$bindCardsIfNeeded$37();
    }

    /* JADX INFO: renamed from: $r8$lambda$tHujlYw-UcdUTWD_kUEzlogIlNE, reason: not valid java name */
    public static /* synthetic */ void m3968$r8$lambda$tHujlYwUcdUTWD_kUEzlogIlNE(IosgramProfileV2Activity r0, String r1) {
        r0.lambda$bindCardsIfNeeded$28(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$vFy-Pv6vavrX69DtZx9kQu-s2kY, reason: not valid java name */
    public static /* synthetic */ void m3969$r8$lambda$vFyPv6vavrX69DtZx9kQus2kY(IosgramProfileV2Activity r0, AlertDialog r1, int r2) {
        r0.lambda$toggleBlockPeer$59(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$vpa85o8t_GMMrUKK-H2ROskXQMQ, reason: not valid java name */
    public static /* synthetic */ void m3970$r8$lambda$vpa85o8t_GMMrUKKH2ROskXQMQ(IosgramProfileV2Activity r0) {
        r0.inviteBotToGroup();
    }

    /* JADX INFO: renamed from: $r8$lambda$wEiKZfFemKrO7W5MJrLlx1YQ-Rc, reason: not valid java name */
    public static /* synthetic */ void m3971$r8$lambda$wEiKZfFemKrO7W5MJrLlx1YQRc(IosgramProfileV2Activity r0, String r1) {
        r0.lambda$showUsernamePopup$56(r1);
    }

    public static /* synthetic */ void $r8$lambda$wXTpweih_aK0CQBz36V9JoGI8ME(IosgramProfileV2Activity r0) {
        r0.lambda$toggleOrShowMuteMenu$44();
    }

    /* JADX INFO: renamed from: $r8$lambda$yphT-L1NjCOm9I26val1n45iLvI, reason: not valid java name */
    public static /* synthetic */ void m3972$r8$lambda$yphTL1NjCOm9I26val1n45iLvI(IosgramProfileV2Activity r0) {
        r0.lambda$bindCardsIfNeeded$38();
    }

    public static /* synthetic */ void $r8$lambda$ytBsltA5u5gc0ow8EstY5NRkOrY(IosgramProfileV2Activity r0) {
        r0.lambda$bindNavAndActionButtons$11();
    }

    /* JADX INFO: renamed from: -$$Nest$fgetactionButtonsRow, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramProfileV2Views.ActionButtonsRowView m3973$$Nest$fgetactionButtonsRow(IosgramProfileV2Activity r0) {
        return r0.actionButtonsRow;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetavatarReceiver, reason: not valid java name */
    static /* bridge */ /* synthetic */ ImageReceiver m3974$$Nest$fgetavatarReceiver(IosgramProfileV2Activity r0) {
        return r0.avatarReceiver;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetbackNavBtn, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramProfileV2Views.GlassNavButton m3975$$Nest$fgetbackNavBtn(IosgramProfileV2Activity r0) {
        return r0.backNavBtn;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetbackdropView, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramProfileV2Effects.HeaderBackdropView m3976$$Nest$fgetbackdropView(IosgramProfileV2Activity r0) {
        return r0.backdropView;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetbalanceCapsuleView, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramProfileV2Views.BalanceCapsuleView m3977$$Nest$fgetbalanceCapsuleView(IosgramProfileV2Activity r0) {
        return r0.balanceCapsuleView;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcapsulesRow, reason: not valid java name */
    static /* bridge */ /* synthetic */ LinearLayout m3978$$Nest$fgetcapsulesRow(IosgramProfileV2Activity r0) {
        return r0.capsulesRow;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcardsStack, reason: not valid java name */
    static /* bridge */ /* synthetic */ LinearLayout m3979$$Nest$fgetcardsStack(IosgramProfileV2Activity r0) {
        return r0.cardsStack;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcurrentChat, reason: not valid java name */
    static /* bridge */ /* synthetic */ TLRPC.Chat m3980$$Nest$fgetcurrentChat(IosgramProfileV2Activity r0) {
        return r0.currentChat;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcurrentUser, reason: not valid java name */
    static /* bridge */ /* synthetic */ TLRPC.User m3981$$Nest$fgetcurrentUser(IosgramProfileV2Activity r0) {
        return r0.currentUser;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetdialogId, reason: not valid java name */
    static /* bridge */ /* synthetic */ long m3982$$Nest$fgetdialogId(IosgramProfileV2Activity r2) {
        return r2.dialogId;
    }

    /* JADX INFO: renamed from: -$$Nest$fgeteditNavBtn, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramProfileV2Views.GlassNavButton m3983$$Nest$fgeteditNavBtn(IosgramProfileV2Activity r0) {
        return r0.editNavBtn;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetexpandAnimator, reason: not valid java name */
    static /* bridge */ /* synthetic */ ValueAnimator m3984$$Nest$fgetexpandAnimator(IosgramProfileV2Activity r0) {
        return r0.expandAnimator;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetexpandProgress, reason: not valid java name */
    static /* bridge */ /* synthetic */ float m3985$$Nest$fgetexpandProgress(IosgramProfileV2Activity r0) {
        return r0.expandProgress;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetfullPhotoReceiver, reason: not valid java name */
    static /* bridge */ /* synthetic */ ImageReceiver m3986$$Nest$fgetfullPhotoReceiver(IosgramProfileV2Activity r0) {
        return r0.fullPhotoReceiver;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetgiftOrbits, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramProfileV2Effects.GiftOrbitsController m3987$$Nest$fgetgiftOrbits(IosgramProfileV2Activity r0) {
        return r0.giftOrbits;
    }

    /* JADX INFO: renamed from: -$$Nest$fgethasMainTabs, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3988$$Nest$fgethasMainTabs(IosgramProfileV2Activity r0) {
        return r0.hasMainTabs;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetmoreNavBtn, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramProfileV2Views.GlassNavButton m3989$$Nest$fgetmoreNavBtn(IosgramProfileV2Activity r0) {
        return r0.moreNavBtn;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetmusicIslandView, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramProfileV2Views.MusicIslandCapsuleView m3990$$Nest$fgetmusicIslandView(IosgramProfileV2Activity r0) {
        return r0.musicIslandView;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetmyProfile, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3991$$Nest$fgetmyProfile(IosgramProfileV2Activity r0) {
        return r0.myProfile;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetscrollOffsetY, reason: not valid java name */
    static /* bridge */ /* synthetic */ float m3992$$Nest$fgetscrollOffsetY(IosgramProfileV2Activity r0) {
        return r0.scrollOffsetY;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetsharedMediaLayout, reason: not valid java name */
    static /* bridge */ /* synthetic */ SharedMediaLayout m3993$$Nest$fgetsharedMediaLayout(IosgramProfileV2Activity r0) {
        return r0.sharedMediaLayout;
    }

    /* JADX INFO: renamed from: -$$Nest$fputexpandProgress, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3994$$Nest$fputexpandProgress(IosgramProfileV2Activity r0, float r1) {
        r0.expandProgress = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$fputscrollOffsetY, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3995$$Nest$fputscrollOffsetY(IosgramProfileV2Activity r0, float r1) {
        r0.scrollOffsetY = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$manimateExpandTo, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3996$$Nest$manimateExpandTo(IosgramProfileV2Activity r0, float r1) {
        r0.animateExpandTo(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$mgetCurrentInnerMediaListView, reason: not valid java name */
    static /* bridge */ /* synthetic */ RecyclerListView m3997$$Nest$mgetCurrentInnerMediaListView(IosgramProfileV2Activity r0) {
        return r0.getCurrentInnerMediaListView();
    }

    /* JADX INFO: renamed from: -$$Nest$monAvatarTapped, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3998$$Nest$monAvatarTapped(IosgramProfileV2Activity r0) {
        r0.onAvatarTapped();
    }

    /* JADX INFO: renamed from: -$$Nest$mopenChatSearch, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3999$$Nest$mopenChatSearch(IosgramProfileV2Activity r0) {
        r0.openChatSearch();
    }

    /* JADX INFO: renamed from: -$$Nest$mresolvePeerStatus, reason: not valid java name */
    static /* bridge */ /* synthetic */ String m4000$$Nest$mresolvePeerStatus(IosgramProfileV2Activity r0, boolean[] r1) {
        return r0.resolvePeerStatus(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$mresolvePeerTitle, reason: not valid java name */
    static /* bridge */ /* synthetic */ String m4001$$Nest$mresolvePeerTitle(IosgramProfileV2Activity r0) {
        return r0.resolvePeerTitle();
    }

    public /* synthetic */ boolean canParentTabsSlide(MotionEvent r1, boolean r2) {
        return MainTabsActivity$TabFragmentDelegate$CC.$default$canParentTabsSlide(this, r1, r2);
    }

    public /* synthetic */ GlassSourceRenderNode getFrostedGlassSource() {
        return MainTabsActivity$TabFragmentDelegate$CC.$default$getFrostedGlassSource(this);
    }

    public /* synthetic */ GlassSourceRenderNode getGlassSource() {
        return MainTabsActivity$TabFragmentDelegate$CC.$default$getGlassSource(this);
    }

    public RecyclerListView getListView() {
        return null;
    }

    public /* synthetic */ boolean hasTabBarSearch() {
        return MainTabsActivity$TabFragmentDelegate$CC.$default$hasTabBarSearch(this);
    }

    public boolean isFragmentOpened() {
        return true;
    }

    public boolean onMemberClick(TLRPC.ChatParticipant r1, boolean r2, boolean r3, View r4) {
        return false;
    }

    public /* synthetic */ void onParentTabAppear() {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onParentTabAppear(this);
    }

    public /* synthetic */ void onTabBarSearch() {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onTabBarSearch(this);
    }

    public /* synthetic */ boolean onTabBarSearchActivated() {
        return MainTabsActivity$TabFragmentDelegate$CC.$default$onTabBarSearchActivated(this);
    }

    public /* synthetic */ void onTabBarSearchDeactivated() {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onTabBarSearchDeactivated(this);
    }

    public /* synthetic */ void onTabBarSearchQuery(String r1) {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onTabBarSearchQuery(this, r1);
    }

    static {
        ENTITY_PATTERN = Pattern.compile("(@[A-Za-z0-9_]{3,32}|#[\\p{L}0-9_]{2,64}|https?://[^\\s<>\"']+)");
    }

    public static boolean shouldIntercept(ProfileActivity r10) {
        if (r10 != null) goto L5;
    L32:
        return false;
    L5:
        if (IosConfig.profileV2() == false) goto L32;
        Bundle r11 = r10.getArguments();
        if (r11 != null) goto L10;
        return false;
    L10:
        if (r11.getBoolean("force_profile_v1", false) == true) goto L32;
        if (r11.getBoolean("saved", false) == true) goto L32;
        if (r11.getBoolean("similar", false) == true) goto L32;
        if (r11.getLong("ban_chat_id", 0) != 0) goto L32;
        if (r11.getInt("report_reaction_message_id", 0) != 0) goto L32;
        if (r11.getLong("topic_id", 0) != 0) goto L32;
        long r4 = r11.getLong("user_id", 0);
        long r6 = r11.getLong("chat_id", 0);
        long r8 = r11.getLong("dialog_id", 0);
        if (r4 == 0) goto L24;
        return true;
    L24:
        if (r6 == 0) goto L26;
        return true;
    L26:
        if (r8 == 0) goto L28;
        return true;
    L28:
        if (r11.getBoolean("my_profile", false) == true) goto L35;
        return false;
    L35:
        return true;
    }

    public static IosgramProfileV2Activity fromProfileActivity(ProfileActivity r2) {
        Bundle r3 = r2.getArguments();
        if (r3 == null) goto L5;
        Bundle r1 = new Bundle(r3);
    L7:
        return new IosgramProfileV2Activity(r1);
    L5:
        r1 = new Bundle();
        goto L7
    }

    public IosgramProfileV2Activity(Bundle r1) {
        super(r1);
        this.sortedUsers = new ArrayList();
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
        if (this.arguments != null) goto L5;
        return false;
    L5:
        this.userId = this.arguments.getLong("user_id", 0);
        this.chatId = this.arguments.getLong("chat_id", 0);
        this.topicId = this.arguments.getLong("topic_id", 0);
        this.myProfile = this.arguments.getBoolean("my_profile", false);
        this.hasMainTabs = this.arguments.getBoolean("hasMainTabs", false);
        this.openGifts = this.arguments.getBoolean("open_gifts", false);
        this.openCommonChats = this.arguments.getBoolean("open_common", false);
        this.expandPhotoInitially = this.arguments.getBoolean("expandPhoto", false);
        long r5 = this.arguments.getLong("dialog_id", 0);
        long r7 = this.userId;
        if (r7 == 0) goto L8;
    L14:
        r5 = r7;
    L16:
        if (this.myProfile == false) goto L21;
        if (r5 != 0) goto L21;
        r5 = getUserConfig().getClientUserId();
        this.userId = r5;
    L21:
        if (r5 == 0) goto L42;
        this.dialogId = r5;
        if (r5 != getUserConfig().getClientUserId()) goto L25;
        this.myProfile = true;
    L25:
        TLRPC.User r0 = getMessagesController().getUser(Long.valueOf(this.userId));
        this.currentUser = r0;
        if (r0 != null) goto L33;
        if (this.myProfile == false) goto L33;
        TLRPC.User r1 = getUserConfig().getCurrentUser();
        this.currentUser = r1;
        if (r1 == null) goto L33;
        getMessagesController().putUser(this.currentUser, true);
    L33:
        if (this.currentUser != null) goto L38;
        TLRPC.User r2 = getMessagesStorage().getUserSync(this.userId);
        this.currentUser = r2;
        if (r2 == null) goto L38;
        getMessagesController().putUser(this.currentUser, true);
    L38:
        if (this.currentUser != null) goto L41;
        this.sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
        return false;
    L41:
        this.userInfo = getMessagesController().getUserFull(this.userId);
        getMessagesController().loadFullUser(this.currentUser, this.classGuid, true);
    L54:
        this.sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
        StarsController.GiftsList r3 = StarsController.getInstance(this.currentAccount).getProfileGiftsList(this.dialogId);     // Catch: Throwable -> L64
        this.profileGiftsList = r3;     // Catch: Throwable -> L64
        if (r3 == null) goto L58;
        r3.load();     // Catch: Throwable -> L64
    L58:
        NotificationCenter r4 = getNotificationCenter();
        r4.addObserver(this, NotificationCenter.updateInterfaces);
        r4.addObserver(this, NotificationCenter.userInfoDidLoad);
        r4.addObserver(this, NotificationCenter.chatInfoDidLoad);
        r4.addObserver(this, NotificationCenter.starUserGiftsLoaded);
        r4.addObserver(this, NotificationCenter.storiesUpdated);
        r4.addObserver(this, NotificationCenter.didReceiveNewMessages);
        NotificationCenter r6 = NotificationCenter.getGlobalInstance();
        r6.addObserver(this, NotificationCenter.messagePlayingDidStart);
        r6.addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        r6.addObserver(this, NotificationCenter.messagePlayingDidReset);
        r6.addObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        if (this.expandPhotoInitially == false) goto L61;
        this.expandProgress = 1.0f;
    L61:
        return true;
    L42:
        long r8 = this.chatId;
        if (r8 == 0) goto L62;
        this.dialogId = -r8;
        TLRPC.Chat r9 = getMessagesController().getChat(Long.valueOf(this.chatId));
        this.currentChat = r9;
        if (r9 != null) goto L50;
        TLRPC.Chat r10 = getMessagesStorage().getChatSync(this.chatId);
        this.currentChat = r10;
        if (r10 == null) goto L50;
        getMessagesController().putChat(this.currentChat, true);
    L50:
        if (this.currentChat != null) goto L53;
        this.sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
        return false;
    L53:
        this.chatInfo = getMessagesController().getChatFull(this.chatId);
        getMessagesController().loadFullChat(this.chatId, this.classGuid, true);
        goto L54
    L62:
        this.sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
        return false;
    L8:
        if (this.chatId != 0) goto L14;
        if (r5 == 0) goto L14;
        if (r5 <= 0) goto L13;
        this.userId = r5;
        goto L16
    L13:
        this.chatId = -r5;
        goto L14
    }

    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        ValueAnimator r0 = this.expandAnimator;
        if (r0 == null) goto L5;
        r0.cancel();
        this.expandAnimator = null;
    L5:
        NotificationCenter r1 = getNotificationCenter();
        r1.removeObserver(this, NotificationCenter.updateInterfaces);
        r1.removeObserver(this, NotificationCenter.userInfoDidLoad);
        r1.removeObserver(this, NotificationCenter.chatInfoDidLoad);
        r1.removeObserver(this, NotificationCenter.starUserGiftsLoaded);
        r1.removeObserver(this, NotificationCenter.storiesUpdated);
        r1.removeObserver(this, NotificationCenter.didReceiveNewMessages);
        NotificationCenter r2 = NotificationCenter.getGlobalInstance();
        r2.removeObserver(this, NotificationCenter.messagePlayingDidStart);
        r2.removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        r2.removeObserver(this, NotificationCenter.messagePlayingDidReset);
        r2.removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        SharedMediaLayout.SharedMediaPreloader r3 = this.sharedMediaPreloader;
        if (r3 == null) goto L8;
        r3.onDestroy(this);
    L8:
        SharedMediaLayout r4 = this.sharedMediaLayout;
        if (r4 == null) goto L11;
        r4.onDestroy();
    L11:
        IosgramProfileV2Effects.GiftOrbitsController r5 = this.giftOrbits;
        if (r5 == null) goto L14;
        r5.onDetached();
    L14:
        ImageReceiver r6 = this.avatarReceiver;
        if (r6 == null) goto L17;
        r6.onDetachedFromWindow();
    L17:
        ImageReceiver r7 = this.fullPhotoReceiver;
        if (r7 == null) goto L21;
        r7.onDetachedFromWindow();
        return;
    }

    public ActionBar createActionBar(Context r1) {
        ActionBar r0 = super.createActionBar(r1);
        r0.setAddToContainer(false);
        return r0;
    }

    public View createView(final Context r22) {
        this.hasOwnBackground = true;
        if (this.actionBar != null) goto L6;
        this.actionBar = createActionBar(r22);
    L6:
        if (this.actionBar == null) goto L9;
        this.actionBar.setAddToContainer(false);
        this.actionBar.createMenu();
    L9:
        if (this.sharedMediaPreloader != null) goto L12;
        this.sharedMediaPreloader = new SharedMediaLayout.SharedMediaPreloader(this);
    L12:
        if (this.currentUser != null) goto L21;
        if (this.userId == 0) goto L21;
        TLRPC.User r3 = getMessagesController().getUser(Long.valueOf(this.userId));
        this.currentUser = r3;
        if (r3 != null) goto L21;
        if (this.myProfile == false) goto L21;
        this.currentUser = getUserConfig().getCurrentUser();
    L21:
        if (this.currentChat == null) goto L23;
    L25:
        ProfileV2RootView r4 = new ProfileV2RootView(this, r22);
        this.rootView = r4;
        this.fragmentView = r4;
        IosgramProfileV2Effects.HeaderBackdropView r5 = new IosgramProfileV2Effects.HeaderBackdropView(r22, this.currentAccount);
        this.backdropView = r5;
        this.rootView.addView(r5, LayoutHelper.createFrame(-1, -1.0f));
        IosgramProfileV2Effects.GiftOrbitsController r6 = new IosgramProfileV2Effects.GiftOrbitsController(this.rootView);
        this.giftOrbits = r6;
        r6.setOnGiftClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda61(this));
        ImageReceiver r7 = new ImageReceiver(this.rootView);
        this.avatarReceiver = r7;
        r7.setRoundRadius(AndroidUtilities.dp(60.0f));
        this.fullPhotoReceiver = new ImageReceiver(this.rootView);
        LinearLayout r8 = new LinearLayout(r22);
        this.capsulesRow = r8;
        r8.setOrientation(0);
        this.capsulesRow.setGravity(17);
        this.capsulesRow.setClipChildren(false);
        this.capsulesRow.setClipToPadding(false);
        IosgramProfileV2Views.MusicIslandCapsuleView r9 = new IosgramProfileV2Views.MusicIslandCapsuleView(r22);
        this.musicIslandView = r9;
        r9.setOnClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda62(this));
        this.musicIslandView.setOnSeekListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda63(this));
        this.musicIslandView.setOnLongPressPlaylist(new IosgramProfileV2Activity$$ExternalSyntheticLambda64(this));
        this.capsulesRow.addView(this.musicIslandView, LayoutHelper.createLinear(-2, 24));
        IosgramProfileV2Views.BalanceCapsuleView r10 = new IosgramProfileV2Views.BalanceCapsuleView(r22);
        this.balanceCapsuleView = r10;
        r10.setOnClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda65(this));
        this.capsulesRow.addView(this.balanceCapsuleView, LayoutHelper.createLinear(-2, 24, 8.0f, 0.0f, 0.0f, 0.0f));
        this.rootView.addView(this.capsulesRow, LayoutHelper.createFrame(-1, 24, 48));
        IosgramProfileV2Views.ActionButtonsRowView r11 = new IosgramProfileV2Views.ActionButtonsRowView(r22);
        this.actionButtonsRow = r11;
        this.rootView.addView(r11, LayoutHelper.createFrame(-1, 58, 48));
        LinearLayout r12 = new LinearLayout(r22);
        this.cardsStack = r12;
        r12.setOrientation(1);
        this.cardsStack.setClipChildren(false);
        this.cardsStack.setClipToPadding(false);
        this.cardsStack.setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), AndroidUtilities.dp(20.0f));
        this.rootView.addView(this.cardsStack, LayoutHelper.createFrame(-1, -2, 48));
        if (this.openCommonChats == false) goto L30;
        int r13 = 6;
    L28:
        final int r14 = r13;
    L33:
        final long r15 = this.dialogId;
        final SharedMediaLayout.SharedMediaPreloader r16 = this.sharedMediaPreloader;
        TLRPC.UserFull r17 = this.userInfo;
        if (r17 == null) goto L36;
        int r18 = r17.common_chats_count;
    L37:
        final ArrayList<Integer> r19 = this.sortedUsers;
        final TLRPC.ChatFull r20 = this.chatInfo;
        final TLRPC.UserFull r21 = this.userInfo;
        final int r110 = 1;
        final Theme.ResourcesProvider r111 = this.resourceProvider;
        final int r112 = -1;
        final int r23 = r18;
        View r0 = new AnonymousClass1(this, r22, r15, r16, r23, r19, r20, r21, r14, r112, this, this, r110, r111);
        this.sharedMediaLayout = r0;
        this.rootView.addView(r0, LayoutHelper.createFrame(-1, -1, 48));
        if (this.hasMainTabs == true) goto L40;
    L42:
        int r24 = 1;
    L43:
        IosgramProfileV2Views.GlassNavButton r1 = new IosgramProfileV2Views.GlassNavButton(r22, r24, null);
        this.backNavBtn = r1;
        r1.setOnClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda67(this));
        if (this.hasMainTabs == true) goto L46;
    L48:
        this.rootView.addView(this.backNavBtn, LayoutHelper.createFrame(-2, 38, 8388659));
        IosgramProfileV2Views.GlassNavButton r2 = new IosgramProfileV2Views.GlassNavButton(r22, 0, IosgramConfig.t("Изменить", "Edit"));
        this.editNavBtn = r2;
        r2.setOnClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda68(this));
        this.rootView.addView(this.editNavBtn, LayoutHelper.createFrame(-2, 38, 8388661));
        IosgramProfileV2Views.GlassNavButton r25 = new IosgramProfileV2Views.GlassNavButton(r22, 2, null);
        this.moreNavBtn = r25;
        r25.setOnClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda69(this));
        this.rootView.addView(this.moreNavBtn, LayoutHelper.createFrame(38, 38, 8388661));
        refreshAll(true);
        return this.rootView;
    L46:
        if (this.myProfile == true) goto L48;
        this.backNavBtn.setVisibility(8);
        goto L48
    L40:
        if (this.myProfile == false) goto L42;
        r24 = 3;
        goto L43
    L36:
        r18 = 0;
        goto L37
    L30:
        if (this.openGifts == false) goto L32;
        r13 = 14;
        goto L28
    L32:
        r14 = -1;
        goto L33
    L23:
        if (this.chatId == 0) goto L25;
        this.currentChat = getMessagesController().getChat(Long.valueOf(this.chatId));
        goto L25
    }

    private /* synthetic */ void lambda$createView$0(TL_stars.SavedStarGift r8) {
        if (getContext() != null) goto L5;
        return;
    L5:
        new StarGiftSheet(getContext(), this.currentAccount, this.dialogId, this.resourceProvider).set(r8, this.profileGiftsList).show();
    }

    private /* synthetic */ void lambda$createView$1(View r1) {
        toggleProfileMusicPlayback();
    }

    private /* synthetic */ void lambda$createView$2(float r3) {
        MediaController r0 = MediaController.getInstance();
        MessageObject r1 = r0.getPlayingMessageObject();
        if (r1 == null) goto L6;
        r0.seekToProgress(r1, r3);
        this.musicIslandView.invalidate();
        return;
    }

    private /* synthetic */ void lambda$createView$3(View r1) {
        presentFragment(new StarsIntroActivity());
    }

    private /* synthetic */ void lambda$createView$4(View r2) {
        if (this.expandProgress <= 0.5f) goto L7;
        animateExpandTo(0.0f);
        return;
    L7:
        if (this.hasMainTabs == true) goto L9;
    L12:
        finishFragment();
        return;
    L9:
        if (this.myProfile == false) goto L12;
        openPeerQrSheet();
    }

    private /* synthetic */ void lambda$createView$5(View r1) {
        openEditScreen();
    }

    private /* synthetic */ void lambda$createView$6(View r1) {
        showMoreMenu(this.moreNavBtn);
    }

    public void onResume() {
        super.onResume();
        SharedMediaLayout r0 = this.sharedMediaLayout;
        if (r0 == null) goto L5;
        r0.updateAdapters();
    L5:
        refreshAll(false);
    }

    private void refreshAll(boolean r5) {
        if (this.rootView != null) goto L6;
        return;
    L6:
        if (this.userId == 0) goto L14;
        TLRPC.User r0 = getMessagesController().getUser(Long.valueOf(this.userId));
        if (r0 == null) goto L10;
        this.currentUser = r0;
    L10:
        TLRPC.UserFull r1 = getMessagesController().getUserFull(this.userId);
        if (r1 == null) goto L21;
        this.userInfo = r1;
    L21:
        bindAvatarAndBackdrop();
        bindCapsules();
        bindNavAndActionButtons();
        bindCardsIfNeeded(r5);
        IosgramProfileV2Effects.GiftOrbitsController r6 = this.giftOrbits;
        if (r6 == null) goto L24;
        r6.bindGifts(this.profileGiftsList);
    L24:
        this.rootView.requestLayout();
        this.rootView.invalidate();
        return;
    L14:
        if (this.chatId == 0) goto L21;
        TLRPC.Chat r2 = getMessagesController().getChat(Long.valueOf(this.chatId));
        if (r2 == null) goto L18;
        this.currentChat = r2;
    L18:
        TLRPC.ChatFull r3 = getMessagesController().getChatFull(this.chatId);
        if (r3 == null) goto L21;
        this.chatInfo = r3;
        goto L21
    }

    private void bindAvatarAndBackdrop() {
        if (this.avatarReceiver != null) goto L5;
        return;
    L5:
        if (this.backdropView == null) goto L115;
        boolean r0 = Theme.isCurrentThemeDark();
        if (r0 == false) goto L9;
        int r2 = -16777216;
    L10:
        float r4 = 60.0f;
        boolean r5 = true;
        if (this.currentUser == null) goto L19;
        this.avatarDrawable.setInfo(this.currentAccount, this.currentUser);
        this.avatarReceiver.setRoundRadius(AndroidUtilities.dp(60.0f));
        this.avatarReceiver.setForUserOrChat(this.currentUser, this.avatarDrawable, null, true, 0, false);
        if (this.currentUser.photo != null) goto L15;
    L17:
        this.fullPhotoReceiver.clearImage();
    L29:
        StarsController.GiftsList r3 = this.profileGiftsList;
        long r7 = 0;
        if (r3 != null) goto L32;
    L58:
        boolean r6 = false;
        int r9 = 0;
        int r10 = 0;
    L59:
        if (r6 == true) goto L87;
        TLRPC.EmojiStatus r8 = null;
        if (this.currentUser != null) goto L63;
        TLRPC.Chat r1 = this.currentChat;
        if (r1 == null) goto L85;
        TLRPC.EmojiStatus r11 = MessagesController.PeerColor.fromCollectible(r1.emoji_status);
        if (r11 != null) goto L84;
        int r12 = ChatObject.getProfileColorId(this.currentChat);
        MessagesController.PeerColors r13 = MessagesController.getInstance(this.currentAccount).profilePeerColors;
        if (r13 == null) goto L84;
        if (r12 < 0) goto L84;
        r11 = r13.getColor(r12);
    L84:
        r8 = r11;
        r7 = ChatObject.getOnlyProfileEmojiId(this.currentChat);
    L85:
        if (r8 == null) goto L87;
        r9 = r8.getBgColor2(r0);
        r10 = r8.getBgColor1(r0);
        r6 = true;
        goto L87
    L63:
        if (getMessagesController().isSuspiciousPeer(this.currentUser.id) == true) goto L65;
        r8 = this.currentUser.emoji_status;
    L65:
        TLRPC.EmojiStatus r14 = MessagesController.PeerColor.fromCollectible(r8);
        if (r14 != null) goto L72;
        int r15 = UserObject.getProfileColorId(this.currentUser);
        MessagesController.PeerColors r16 = MessagesController.getInstance(this.currentAccount).profilePeerColors;
        if (r16 == null) goto L72;
        if (r15 < 0) goto L72;
        r14 = r16.getColor(r15);
    L72:
        if ((r8 instanceof TLRPC.TL_emojiStatusCollectible) == false) goto L74;
        r7 = ((TLRPC.TL_emojiStatusCollectible) r8).pattern_document_id;
    L75:
        r8 = r14;
        goto L85
    L74:
        r7 = UserObject.getOnlyProfileEmojiId(this.currentUser);
    L87:
        if (r6 == false) goto L89;
    L96:
        this.backdropView.setBackdropColors(r6, r9, r10, r2);
        this.backdropView.setPatternEmojiId(r7);
        IosgramProfileV2Effects.HeaderBackdropView r17 = this.backdropView;
        IosgramProfileV2Views.MusicIslandCapsuleView r18 = this.musicIslandView;
        if (r18 != null) goto L99;
    L100:
        r5 = false;
    L101:
        r17.setMusicClubActive(r5);
        return;
    L99:
        if (r18.isPlayingThisTrack() == true) goto L101;
    L89:
        if (this.sampledAvatarOnce == true) goto L94;
        if (this.avatarReceiver.getBitmap() == null) goto L94;
        this.sampledAvatarOnce = IosgramProfileV2Effects.sampleAvatarBackdrop(this.avatarReceiver.getBitmap(), this.sampledColors);
    L94:
        if (this.sampledAvatarOnce == false) goto L96;
        int[] r19 = this.sampledColors;
        r9 = r19[0];
        r10 = r19[1];
        r6 = true;
        goto L96
    L32:
        if (r3.gifts == null) goto L58;
        int r20 = 0;
        r6 = false;
        r9 = 0;
        r10 = 0;
    L35:
        if (r20 >= this.profileGiftsList.gifts.size()) goto L59;
        TL_stars.SavedStarGift r110 = this.profileGiftsList.gifts.get(r20);
        if (r110 == null) goto L57;
        if (r110.pinned_to_top == false) goto L57;
        if ((r110.gift instanceof TL_stars$TL_starGiftUnique) == false) goto L57;
        TL_stars$TL_starGiftUnique r111 = (TL_stars$TL_starGiftUnique) r110.gift;
        if (r111.attributes == null) goto L56;
        int r112 = 0;
    L46:
        if (r112 >= r111.attributes.size()) goto L56;
        TL_stars.starGiftAttributeBackdrop r113 = (TL_stars.StarGiftAttribute) r111.attributes.get(r112);
        if ((r113 instanceof TL_stars.starGiftAttributeBackdrop) == false) goto L51;
        TL_stars.starGiftAttributeBackdrop r114 = r113;
        int r21 = r114.center_color | (-16777216);
        r10 = r114.edge_color | (-16777216);
        r9 = r21;
        r6 = true;
    L55:
        r112 = r112 + 1;
        goto L46
    L51:
        if ((r113 instanceof TL_stars.starGiftAttributePattern) == false) goto L55;
        TL_stars.starGiftAttributePattern r115 = (TL_stars.starGiftAttributePattern) r113;
        if (r115.document == null) goto L55;
        r7 = r115.document.id;
    L56:
        if (r6 == true) goto L59;
    L57:
        r20 = r20 + 1;
        goto L35
    L15:
        if (this.currentUser.photo.photo_big == null) goto L17;
        this.fullPhotoReceiver.setImage(ImageLocation.getForUserOrChat(this.currentUser, 0), null, ImageLocation.getForUserOrChat(this.currentUser, 1), "80_80", this.avatarDrawable, this.currentUser, 0);
        goto L29
    L19:
        if (this.currentChat == null) goto L29;
        this.avatarDrawable.setInfo(this.currentAccount, this.currentChat);
        boolean r22 = ChatObject.isForum(this.currentChat);
        ImageReceiver r23 = this.avatarReceiver;
        if (r22 == false) goto L23;
        r4 = 30.0f;
    L23:
        r23.setRoundRadius(AndroidUtilities.dp(r4));
        this.avatarReceiver.setForUserOrChat(this.currentChat, this.avatarDrawable, null, true, 0, false);
        if (this.currentChat.photo != null) goto L26;
    L28:
        this.fullPhotoReceiver.clearImage();
        goto L29
    L26:
        if (this.currentChat.photo.photo_big == null) goto L28;
        this.fullPhotoReceiver.setImage(ImageLocation.getForUserOrChat(this.currentChat, 0), null, ImageLocation.getForUserOrChat(this.currentChat, 1), "80_80", this.avatarDrawable, this.currentChat, 0);
        goto L29
    L9:
        r2 = -855305;
        goto L10
    }

    private void bindCapsules() {
        if (this.capsulesRow != null) goto L5;
        return;
    L5:
        if (this.musicIslandView != null) goto L7;
        return;
    L7:
        if (this.balanceCapsuleView == null) goto L59;
        TLRPC.UserFull r0 = this.userInfo;
        boolean r2 = false;
        if (r0 != null) goto L11;
    L13:
        this.musicIslandView.bindDocument(null);
        boolean r1 = false;
    L14:
        IosgramProfileV2Views.MusicIslandCapsuleView r3 = this.musicIslandView;
        int r4 = 8;
        if (r1 == false) goto L17;
        int r5 = 0;
    L18:
        r3.setVisibility(r5);
        if (this.myProfile == true) goto L56;
        this.balanceCapsuleView.setBalanceLabel(null);
    L34:
        boolean r6 = false;
    L35:
        IosgramProfileV2Views.BalanceCapsuleView r7 = this.balanceCapsuleView;
        if (r6 == false) goto L38;
        int r8 = 0;
    L39:
        r7.setVisibility(r8);
        LinearLayout.LayoutParams r9 = (LinearLayout.LayoutParams) this.balanceCapsuleView.getLayoutParams();
        if (r1 == false) goto L43;
        if (r6 == false) goto L43;
        int r10 = AndroidUtilities.dp(8.0f);
    L44:
        r9.leftMargin = r10;
        LinearLayout r11 = this.capsulesRow;
        if (r1 == true) goto L47;
        if (r6 == true) goto L47;
    L48:
        r11.setVisibility(r4);
        IosgramProfileV2Effects.HeaderBackdropView r12 = this.backdropView;
        if (r12 == null) goto L60;
        if (r1 == true) goto L52;
    L54:
        r12.setMusicClubActive(r2);
        return;
    L52:
        if (this.musicIslandView.isPlayingThisTrack() == false) goto L54;
        r2 = true;
        goto L54
    L60:
        return;
    L47:
        r4 = 0;
    L43:
        r10 = 0;
        goto L44
    L38:
        r8 = 8;
        goto L39
    L56:
        StarsController r13 = StarsController.getInstance(this.currentAccount);     // Catch: Throwable -> L32
        if (r13 != null) goto L23;
    L25:
        TL_stars$StarsAmount r14 = null;
    L26:
        if (r14 != null) goto L28;
    L30:
        this.balanceCapsuleView.setBalanceLabel(null);     // Catch: Throwable -> L32
        goto L34
    L28:
        if (r14.amount <= 0) goto L30;
        this.balanceCapsuleView.setBalanceLabel(LocaleController.formatNumber(r14.amount, ' '));     // Catch: Throwable -> L32
        r6 = true;
        goto L35
    L23:
        if (r13.balanceAvailable() == false) goto L25;
        r14 = r13.getBalance();     // Catch: Throwable -> L32
    L32:
        this.balanceCapsuleView.setBalanceLabel(null);
        goto L34
    L17:
        r5 = 8;
        goto L18
    L11:
        if (r0.saved_music == null) goto L13;
        r1 = this.musicIslandView.bindDocument(this.userInfo.saved_music);
        goto L14
    }

    private void bindNavAndActionButtons() {
        if (this.actionButtonsRow != null) goto L5;
        return;
    L5:
        if (this.editNavBtn != null) goto L7;
        return;
    L7:
        if (this.moreNavBtn == null) goto L92;
        TLRPC.Chat r1 = this.currentChat;
        boolean r2 = true;
        if (r1 != null) goto L11;
    L13:
        boolean r3 = false;
    L14:
        TLRPC.User r4 = this.currentUser;
        if (r4 != null) goto L17;
    L21:
        boolean r5 = false;
    L22:
        int r6 = 8;
        if (this.myProfile == true) goto L29;
        if (r3 == true) goto L29;
        IosgramProfileV2Views.GlassNavButton r7 = this.editNavBtn;
        if (r5 == false) goto L28;
        r7.setVisibility(0);
        this.moreNavBtn.setVisibility(8);
    L33:
        ArrayList r8 = new ArrayList(5);
        if (getMessagesController().isDialogMuted(this.dialogId, this.topicId) == false) goto L36;
        int r9 = R$drawable.ios_peer_info_buttonunmute;
        String r10 = IosgramConfig.t("вкл. звук", "unmute");
    L37:
        int r11 = r9;
        String r12 = r10;
        if (this.myProfile == false) goto L43;
        r8.add(new IosgramProfileV2Views.ActionSpec(1, R$drawable.ios_peer_info_suggestavatar, IosgramConfig.t("фото", "set photo"), new IosgramProfileV2Activity$$ExternalSyntheticLambda35(this), null));
        r8.add(new IosgramProfileV2Views.ActionSpec(2, R$drawable.ios_peer_info_wearicon, IosgramConfig.t("оформление", "appearance"), new IosgramProfileV2Activity$$ExternalSyntheticLambda46(this), null));
        if (this.hasMainTabs == false) goto L42;
        r8.add(new IosgramProfileV2Views.ActionSpec(3, R$drawable.ios_peer_info_botsettings, IosgramConfig.t("настройки", "settings"), new IosgramProfileV2Activity$$ExternalSyntheticLambda49(this), null));
    L42:
        r8.add(new IosgramProfileV2Views.ActionSpec(4, R$drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"), new IosgramProfileV2Activity$$ExternalSyntheticLambda50(this), null));
    L88:
        this.actionButtonsRow.setActions(r8);
        return;
    L43:
        TLRPC.User r13 = this.currentUser;
        if (r13 == null) goto L49;
        if (r13.bot == false) goto L49;
        r8.add(new IosgramProfileV2Views.ActionSpec(1, R$drawable.ios_peer_info_buttonmessage, IosgramConfig.t("написать", "message"), new IosgramProfileV2Activity$$ExternalSyntheticLambda10(this), null));
        r8.add(new IosgramProfileV2Views.ActionSpec(2, r11, r12, new IosgramProfileV2Activity$$ExternalSyntheticLambda51(this), new IosgramProfileV2Activity$$ExternalSyntheticLambda52(this)));
        r8.add(new IosgramProfileV2Views.ActionSpec(3, R$drawable.ios_peer_info_buttonsearch, IosgramConfig.t("поиск", "search"), new IosgramProfileV2Activity$$ExternalSyntheticLambda47(this), null));
        r8.add(new IosgramProfileV2Views.ActionSpec(4, R$drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"), new IosgramProfileV2Activity$$ExternalSyntheticLambda53(this), null));
    L49:
        if (this.currentUser == null) goto L60;
        r8.add(new IosgramProfileV2Views.ActionSpec(1, R$drawable.ios_peer_info_buttonmessage, IosgramConfig.t("написать", "message"), new IosgramProfileV2Activity$$ExternalSyntheticLambda10(this), null));
        TLRPC.UserFull r14 = this.userInfo;
        if (r14 != null) goto L53;
    L54:
        r8.add(new IosgramProfileV2Views.ActionSpec(2, R$drawable.ios_peer_info_buttoncall, IosgramConfig.t("звонок", "call"), new IosgramProfileV2Activity$$ExternalSyntheticLambda36(this), null));
        TLRPC.UserFull r15 = this.userInfo;
        if (r15 != null) goto L57;
    L58:
        r8.add(new IosgramProfileV2Views.ActionSpec(3, R$drawable.ios_peer_info_buttonvideo, IosgramConfig.t("видео", "video"), new IosgramProfileV2Activity$$ExternalSyntheticLambda37(this), null));
    L59:
        r8.add(new IosgramProfileV2Views.ActionSpec(4, r11, r12, new IosgramProfileV2Activity$$ExternalSyntheticLambda38(this), new IosgramProfileV2Activity$$ExternalSyntheticLambda39(this)));
        r8.add(new IosgramProfileV2Views.ActionSpec(5, R$drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"), new IosgramProfileV2Activity$$ExternalSyntheticLambda40(this), null));
        goto L88
    L57:
        if (r15.video_calls_available == false) goto L59;
    L53:
        if (r14.phone_calls_available == false) goto L59;
    L60:
        TLRPC.Chat r16 = this.currentChat;
        if (r16 == null) goto L88;
        if (ChatObject.isChannel(r16) == true) goto L65;
    L66:
        r2 = false;
    L68:
        if (r2 == true) goto L70;
        r8.add(new IosgramProfileV2Views.ActionSpec(1, R$drawable.ios_peer_info_buttonmessage, IosgramConfig.t("чат", "message"), new IosgramProfileV2Activity$$ExternalSyntheticLambda10(this), null));
    L70:
        r8.add(new IosgramProfileV2Views.ActionSpec(2, r11, r12, new IosgramProfileV2Activity$$ExternalSyntheticLambda41(this), new IosgramProfileV2Activity$$ExternalSyntheticLambda42(this)));
        if (r2 == false) goto L78;
        TLRPC.ChatFull r17 = this.chatInfo;
        if (r17 == null) goto L78;
        if (r17.linked_chat_id == 0) goto L78;
        r8.add(new IosgramProfileV2Views.ActionSpec(3, R$drawable.ios_peer_info_buttonmessage, IosgramConfig.t("чат", "discuss"), new IosgramProfileV2Activity$$ExternalSyntheticLambda43(this), null));
    L78:
        if (this.currentChat.call_active == false) goto L80;
    L82:
        int r18 = R$drawable.ios_peer_info_buttonvoicechat;
        if (r2 == false) goto L85;
        String r19 = "эфир";
        String r20 = "stream";
    L86:
        r8.add(new IosgramProfileV2Views.ActionSpec(4, r18, IosgramConfig.t(r19, r20), new IosgramProfileV2Activity$$ExternalSyntheticLambda45(this), null));
    L87:
        r8.add(new IosgramProfileV2Views.ActionSpec(5, R$drawable.ios_peer_info_buttonmore, IosgramConfig.t("ещё", "more"), new IosgramProfileV2Activity$$ExternalSyntheticLambda48(this), null));
        goto L88
    L85:
        r19 = "видеочат";
        r20 = "voice";
        goto L86
    L80:
        if (ChatObject.canManageCalls(this.currentChat) == true) goto L82;
        r8.add(new IosgramProfileV2Views.ActionSpec(4, R$drawable.ios_peer_info_buttonsearch, IosgramConfig.t("поиск", "search"), new IosgramProfileV2Activity$$ExternalSyntheticLambda47(this), null));
        goto L87
    L65:
        if (this.currentChat.megagroup == false) goto L68;
    L36:
        r9 = R$drawable.ios_peer_info_buttonmute;
        r10 = IosgramConfig.t("звук", "mute");
        goto L37
    L28:
        r7.setVisibility(8);
        this.moreNavBtn.setVisibility(0);
    L29:
        this.editNavBtn.setVisibility(0);
        IosgramProfileV2Views.GlassNavButton r21 = this.moreNavBtn;
        if (this.myProfile == true) goto L32;
        r6 = 0;
    L32:
        r21.setVisibility(r6);
        goto L33
    L17:
        if (this.myProfile == true) goto L21;
        if (r4.contact == false) goto L21;
        r5 = true;
        goto L22
    L11:
        if (ChatObject.canChangeChatInfo(r1) == false) goto L13;
        r3 = true;
        goto L14
    }

    private /* synthetic */ void lambda$bindNavAndActionButtons$7() {
        presentFragment(new UserInfoActivity());
    }

    private /* synthetic */ void lambda$bindNavAndActionButtons$8() {
        presentFragment(new PeerColorActivity(0));
    }

    private /* synthetic */ void lambda$bindNavAndActionButtons$9() {
        presentFragment(new SettingsActivity());
    }

    private /* synthetic */ void lambda$bindNavAndActionButtons$10() {
        showMoreMenu(this.actionButtonsRow);
    }

    private /* synthetic */ void lambda$bindNavAndActionButtons$11() {
        toggleOrShowMuteMenu(this.actionButtonsRow, false);
    }

    private /* synthetic */ boolean lambda$bindNavAndActionButtons$12(View r2) {
        toggleOrShowMuteMenu(r2, true);
        return true;
    }

    private /* synthetic */ void lambda$bindNavAndActionButtons$13() {
        showMoreMenu(this.actionButtonsRow);
    }

    private /* synthetic */ void lambda$bindNavAndActionButtons$14() {
        startPeerCall(false);
    }

    private /* synthetic */ void lambda$bindNavAndActionButtons$15() {
        startPeerCall(true);
    }

    private /* synthetic */ void lambda$bindNavAndActionButtons$16() {
        toggleOrShowMuteMenu(this.actionButtonsRow, false);
    }

    private /* synthetic */ boolean lambda$bindNavAndActionButtons$17(View r2) {
        toggleOrShowMuteMenu(r2, true);
        return true;
    }

    private /* synthetic */ void lambda$bindNavAndActionButtons$18() {
        showMoreMenu(this.actionButtonsRow);
    }

    private /* synthetic */ void lambda$bindNavAndActionButtons$19() {
        toggleOrShowMuteMenu(this.actionButtonsRow, false);
    }

    private /* synthetic */ boolean lambda$bindNavAndActionButtons$20(View r2) {
        toggleOrShowMuteMenu(r2, true);
        return true;
    }

    private /* synthetic */ void lambda$bindNavAndActionButtons$21() {
        Bundle r0 = new Bundle();
        r0.putLong("chat_id", this.chatInfo.linked_chat_id);
        presentFragment(new ChatActivity(r0));
    }

    private /* synthetic */ void lambda$bindNavAndActionButtons$22() {
        showMoreMenu(this.actionButtonsRow);
    }

    private void bindCardsIfNeeded(boolean r19) {
        if (this.cardsStack != null) goto L5;
        return;
    L5:
        if (getContext() == null) goto L274;
        TLRPC.User r1 = this.currentUser;
        if (r1 == null) goto L9;
        int r2 = (int) r1.id;
    L10:
        int r3 = (527 + r2) * 31;
        TLRPC.Chat r4 = this.currentChat;
        if (r4 == null) goto L13;
        int r5 = (int) r4.id;
    L14:
        int r6 = (r3 + r5) * 31;
        TLRPC.UserFull r7 = this.userInfo;
        if (r7 != null) goto L17;
        int r8 = 0;
    L21:
        int r9 = (r6 + r8) * 31;
        TLRPC.UserFull r10 = this.userInfo;
        if (r10 == null) goto L24;
        int r11 = (int) r10.personal_channel_id;
    L25:
        int r12 = (r9 + r11) * 31;
        TLRPC.UserFull r13 = this.userInfo;
        if (r13 != null) goto L28;
    L30:
        int r14 = 0;
    L31:
        int r15 = (r12 + r14) * 31;
        TLRPC.UserFull r16 = this.userInfo;
        if (r16 != null) goto L34;
    L36:
        int r17 = 0;
    L37:
        int r18 = (r15 + r17) * 31;
        TLRPC.ChatFull r20 = this.chatInfo;
        if (r20 != null) goto L40;
        int r21 = 0;
    L44:
        int r22 = (r18 + r21) * 31;
        TLRPC.ChatFull r23 = this.chatInfo;
        if (r23 == null) goto L47;
        int r24 = r23.participants_count + (this.chatInfo.admins_count * 7);
    L48:
        int r25 = ((r22 + r24) * 31) + (Theme.isCurrentThemeDark() ? 1 : 0);
        if (r19 == false) goto L51;
    L52:
        this.lastCardsStateHash = r25;
        Context r26 = getContext();
        this.cardsStack.removeAllViews();
        TLRPC.UserFull r27 = this.userInfo;
        String r28 = null;
        if (r27 != null) goto L55;
    L69:
        IosgramProfileV2Views.RoundedSectionCard r29 = new IosgramProfileV2Views.RoundedSectionCard(r26);
        TLRPC.User r30 = this.currentUser;
        if (r30 != null) goto L72;
    L78:
        int r110 = 0;
    L79:
        TLRPC.User r31 = this.currentUser;
        if (r31 == null) goto L82;
        String r32 = UserObject.getPublicUsername(r31);
    L87:
        if (TextUtils.isEmpty(r32) == true) goto L117;
        StringBuilder r33 = new StringBuilder("@");
        r33.append(r32);
        TLRPC.User r34 = this.currentUser;
        if (r34 == null) goto L91;
        ArrayList r35 = r34.usernames;
    L95:
        if (r35 != null) goto L97;
    L114:
        final String r36 = r32;
        final IosgramProfileV2Views.InfoFieldRowView r37 = new IosgramProfileV2Views.InfoFieldRowView(r26, LocaleController.getString(R$string.Username), r33.toString(), true, false, R$drawable.ios_settings_qricon, new IosgramProfileV2Activity$$ExternalSyntheticLambda21(this));
        r37.setOnClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda23(this, r37, r36));
        r37.setOnLongClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda24(this, r36));
        r29.addView(r37, LayoutHelper.createLinear(-1, -2));
    L115:
        r110 = r110 + 1;
    L125:
        TLRPC.UserFull r38 = this.userInfo;
        if (r38 == null) goto L128;
        final String r39 = r38.about;
    L133:
        if (TextUtils.isEmpty(r39) == true) goto L141;
        TLRPC.User r40 = this.currentUser;
        if (r40 != null) goto L137;
    L139:
        String r41 = LocaleController.getString(R$string.DescriptionPlaceholder);
    L140:
        IosgramProfileV2Views.InfoFieldRowView r42 = new IosgramProfileV2Views.InfoFieldRowView(r26, r41, buildClickableEntities(r39), false, true, 0, null);
        r42.setOnLongClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda27(this, r39));
        r29.addView(r42, LayoutHelper.createLinear(-1, -2));
        r110 = r110 + 1;
        goto L141
    L137:
        if (r40.bot == true) goto L139;
        r41 = LocaleController.getString(R$string.UserBio);
    L141:
        TLRPC.UserFull r43 = this.userInfo;
        if (r43 != null) goto L144;
    L156:
        TLRPC.UserFull r44 = this.userInfo;
        if (r44 == null) goto L164;
        if (r44.business_location == null) goto L164;
        if (TextUtils.isEmpty(this.userInfo.business_location.address) == true) goto L164;
        final String r45 = this.userInfo.business_location.address;
        final TLRPC.GeoPoint r46 = this.userInfo.business_location.geo_point;
        IosgramProfileV2Views.InfoFieldRowView r47 = new IosgramProfileV2Views.InfoFieldRowView(r26, IosgramConfig.t("Адрес", "Location"), r45, false, false, R$drawable.msg_location, new IosgramProfileV2Activity$$ExternalSyntheticLambda2(this, r45, r46));
        r47.setOnClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda3(this, r45, r46));
        r29.addView(r47, LayoutHelper.createLinear(-1, -2));
        r110 = r110 + 1;
    L164:
        if (this.currentUser == null) goto L171;
        if (IosgramAccountAge.enabled() == false) goto L171;
        final String r48 = IosgramAccountAge.value(this.currentUser.id);
        if (TextUtils.isEmpty(r48) == true) goto L171;
        IosgramProfileV2Views.InfoFieldRowView r49 = new IosgramProfileV2Views.InfoFieldRowView(r26, IosgramConfig.t("Дата регистрации", "Registered"), r48, false, false, 0, null);
        r49.setOnLongClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda4(this, r48));
        r29.addView(r49, LayoutHelper.createLinear(-1, -2));
        r110 = r110 + 1;
    L171:
        if (this.currentUser == null) goto L173;
    L175:
        if (r110 <= 0) goto L178;
        this.cardsStack.addView(r29, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 12.0f));
    L178:
        if (this.myProfile == false) goto L180;
        return;
    L180:
        if (this.currentUser == null) goto L208;
        IosgramProfileV2Views.RoundedSectionCard r50 = new IosgramProfileV2Views.RoundedSectionCard(r26);
        if (this.currentUser.bot == true) goto L189;
        r50.addView(new IosgramProfileV2Views.ActionCellRowView(r26, R$drawable.msg_gift_premium, LocaleController.getString(R$string.ProfileSendAGift), null, true, false, false, new IosgramProfileV2Activity$$ExternalSyntheticLambda6(this)));
        if (this.currentUser.contact == false) goto L186;
        r50.addView(new IosgramProfileV2Views.ActionCellRowView(r26, R$drawable.msg_share, LocaleController.getString(R$string.ShareContact), null, true, false, false, new IosgramProfileV2Activity$$ExternalSyntheticLambda7(this)));
    L187:
        r50.addView(new IosgramProfileV2Views.ActionCellRowView(r26, R$drawable.msg_secret, LocaleController.getString(R$string.StartEncryptedChat), null, true, false, false, new IosgramProfileV2Activity$$ExternalSyntheticLambda9(this)));
    L192:
        TLRPC.UserFull r51 = this.userInfo;
        if (r51 != null) goto L195;
    L197:
        boolean r111 = false;
    L198:
        int r52 = R$drawable.msg_block;
        if (r111 == false) goto L203;
        String r53 = LocaleController.getString(R$string.Unblock);
    L206:
        r50.addView(new IosgramProfileV2Views.ActionCellRowView(r26, r52, r53, null, r111, !r111, false, new IosgramProfileV2Activity$$ExternalSyntheticLambda14(this)));
        this.cardsStack.addView(r50, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 8.0f));
        return;
    L203:
        if (this.currentUser.bot == false) goto L205;
        r53 = IosgramConfig.t("Остановить бота", "Stop Bot");
        goto L206
    L205:
        r53 = LocaleController.getString(R$string.BlockContact);
        goto L206
    L195:
        if (r51.blocked == false) goto L197;
        r111 = true;
        goto L198
    L186:
        r50.addView(new IosgramProfileV2Views.ActionCellRowView(r26, R$drawable.msg_addcontact, LocaleController.getString(R$string.AddContact), null, true, false, false, new IosgramProfileV2Activity$$ExternalSyntheticLambda8(this)));
        goto L187
    L189:
        if (this.currentUser.bot_can_edit == false) goto L191;
        r50.addView(new IosgramProfileV2Views.ActionCellRowView(r26, R$drawable.msg_edit, IosgramConfig.t("Настройки бота", "Edit Bot"), null, false, false, true, new IosgramProfileV2Activity$$ExternalSyntheticLambda10(this)));
    L191:
        r50.addView(new IosgramProfileV2Views.ActionCellRowView(r26, R$drawable.msg_addbot, IosgramConfig.t("Добавить в группу", "Add to Group"), null, true, false, false, new IosgramProfileV2Activity$$ExternalSyntheticLambda13(this)));
        r50.addView(new IosgramProfileV2Views.ActionCellRowView(r26, R$drawable.msg_share, LocaleController.getString(R$string.BotShare), null, true, false, false, new IosgramProfileV2Activity$$ExternalSyntheticLambda7(this)));
        goto L192
    L208:
        TLRPC.Chat r54 = this.currentChat;
        if (r54 != null) goto L211;
        return;
    L211:
        if (ChatObject.isChannel(r54) == true) goto L213;
    L215:
        boolean r55 = false;
    L216:
        IosgramProfileV2Views.RoundedSectionCard r56 = new IosgramProfileV2Views.RoundedSectionCard(r26);
        if (ChatObject.canChangeChatInfo(this.currentChat) == false) goto L223;
        int r57 = R$drawable.msg_settings_old;
        if (r55 == false) goto L221;
        String r58 = "Управление каналом";
        String r59 = "Channel Settings";
    L222:
        r56.addView(new IosgramProfileV2Views.ActionCellRowView(r26, r57, IosgramConfig.t(r58, r59), null, false, false, true, new IosgramProfileV2Activity$$ExternalSyntheticLambda8(this)));
        int r112 = 1;
    L224:
        TLRPC.ChatFull r60 = this.chatInfo;
        if (r60 != null) goto L227;
    L244:
        TLRPC.ChatFull r61 = this.chatInfo;
        if (r61 == null) goto L250;
        if (r61.can_view_stats == false) goto L250;
        r56.addView(new IosgramProfileV2Views.ActionCellRowView(r26, R$drawable.msg_stats, LocaleController.getString(R$string.Statistics), null, false, false, true, new IosgramProfileV2Activity$$ExternalSyntheticLambda17(this)));
        r112 = r112 + 1;
    L250:
        if (ChatObject.isBoostSupported(this.currentChat) == false) goto L256;
        int r62 = R$drawable.ios_premium_avatarboost;
        String r63 = IosgramConfig.t("Голоса", "Boosts");
        if (this.currentChat.level <= 0) goto L254;
        r28 = IosgramConfig.t("Ур. " + this.currentChat.level, "Lvl " + this.currentChat.level);
    L254:
        r56.addView(new IosgramProfileV2Views.ActionCellRowView(r26, r62, r63, r28, false, false, true, new IosgramProfileV2Activity$$ExternalSyntheticLambda18(this)));
        r112 = r112 + 1;
    L256:
        if (ChatObject.isNotInChat(this.currentChat) == false) goto L258;
    L264:
        if (r112 <= 0) goto L278;
        this.cardsStack.addView(r56, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 8.0f));
        return;
    L278:
        return;
    L258:
        if (this.currentChat.creator == true) goto L264;
        int r64 = R$drawable.msg_leave;
        if (r55 == false) goto L262;
        int r65 = R$string.LeaveChannel;
    L263:
        r56.addView(new IosgramProfileV2Views.ActionCellRowView(r26, r64, LocaleController.getString(r65), null, false, true, false, new IosgramProfileV2Activity$$ExternalSyntheticLambda19(this)));
        r112 = r112 + 1;
        goto L264
    L262:
        r65 = R$string.LeaveMegaMenu;
        goto L263
    L227:
        if (r60.can_view_participants == true) goto L233;
        if (this.currentChat.creator == true) goto L233;
        if (this.currentChat.admin_rights == null) goto L244;
    L233:
        if (this.chatInfo.admins_count <= 0) goto L235;
        r56.addView(new IosgramProfileV2Views.ActionCellRowView(r26, R$drawable.msg_admins, LocaleController.getString(R$string.ChannelAdministrators), String.valueOf(this.chatInfo.admins_count), false, false, true, new IosgramProfileV2Activity$$ExternalSyntheticLambda15(this)));
        r112 = r112 + 1;
    L235:
        int r66 = Math.max(this.currentChat.participants_count, this.chatInfo.participants_count);
        int r67 = R$drawable.msg_groups;
        if (r55 == false) goto L238;
        int r68 = R$string.ChannelSubscribers;
    L239:
        String r69 = LocaleController.getString(r68);
        if (r66 <= 0) goto L242;
        String r70 = LocaleController.formatNumber(r66, ' ');
    L243:
        r56.addView(new IosgramProfileV2Views.ActionCellRowView(r26, r67, r69, r70, false, false, true, new IosgramProfileV2Activity$$ExternalSyntheticLambda16(this)));
        r112 = r112 + 1;
        goto L244
    L242:
        r70 = null;
        goto L243
    L238:
        r68 = R$string.ChannelMembers;
        goto L239
    L221:
        r58 = "Управление группой";
        r59 = "Group Settings";
        goto L222
    L223:
        r112 = 0;
        goto L224
    L213:
        if (this.currentChat.megagroup == true) goto L215;
        r55 = true;
        goto L216
    L173:
        if (IosgramAccountAge.enabled() == false) goto L175;
        final String r71 = String.valueOf(this.dialogId);
        IosgramProfileV2Views.InfoFieldRowView r72 = new IosgramProfileV2Views.InfoFieldRowView(r26, "ID", r71, false, false, 0, null);
        r72.setOnClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda5(this, r71));
        r29.addView(r72, LayoutHelper.createLinear(-1, -2));
        r110 = r110 + 1;
        goto L175
    L144:
        if (r43.birthday == null) goto L156;
        final String r73 = formatBirthdayString(this.userInfo.birthday);
        if (TextUtils.isEmpty(r73) == true) goto L156;
        String r74 = LocaleController.getString(R$string.ProfileBirthday);
        if (this.myProfile == true) goto L150;
        int r113 = R$drawable.msg_gift_premium;
    L152:
        if (this.myProfile == true) goto L154;
        IosgramProfileV2Activity$$ExternalSyntheticLambda6 r114 = new IosgramProfileV2Activity$$ExternalSyntheticLambda6(this);
    L155:
        IosgramProfileV2Views.InfoFieldRowView r75 = new IosgramProfileV2Views.InfoFieldRowView(r26, r74, r73, false, false, r113, r114);
        r75.setOnLongClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda1(this, r73));
        r29.addView(r75, LayoutHelper.createLinear(-1, -2));
        r110 = r110 + 1;
        goto L156
    L154:
        r114 = null;
        goto L155
    L150:
        r113 = 0;
        goto L152
    L128:
        TLRPC.ChatFull r76 = this.chatInfo;
        if (r76 == null) goto L131;
        r39 = r76.about;
        goto L133
    L131:
        r39 = null;
        goto L133
    L97:
        if (r35.size() <= 1) goto L114;
        ArrayList r115 = new ArrayList();
        int r116 = 0;
    L100:
        if (r116 >= r35.size()) goto L112;
        TLRPC.TL_username r117 = (TLRPC.TL_username) r35.get(r116);
        if (r117 == null) goto L110;
        if (r117.active == false) goto L110;
        if (TextUtils.isEmpty(r117.username) == true) goto L110;
        if (r117.username.equalsIgnoreCase(r32) == true) goto L110;
        r115.add("@" + r117.username);
    L110:
        r116 = r116 + 1;
        goto L100
    L112:
        if (r115.isEmpty() == true) goto L114;
        r33.append("\n");
        r33.append(IosgramConfig.t("также ", "also "));
        r33.append(TextUtils.join(", ", r115));
        goto L114
    L91:
        TLRPC.Chat r77 = this.currentChat;
        if (r77 == null) goto L94;
        r35 = r77.usernames;
        goto L95
    L94:
        r35 = null;
        goto L95
    L117:
        if (this.currentChat == null) goto L125;
        TLRPC.ChatFull r78 = this.chatInfo;
        if (r78 == null) goto L125;
        if (r78.exported_invite == null) goto L125;
        if (TextUtils.isEmpty(this.chatInfo.exported_invite.link) == true) goto L125;
        final String r79 = this.chatInfo.exported_invite.link;
        IosgramProfileV2Views.InfoFieldRowView r80 = new IosgramProfileV2Views.InfoFieldRowView(r26, LocaleController.getString(R$string.InviteLink), r79.replaceFirst("^https?://", ""), true, false, R$drawable.ios_settings_qricon, new IosgramProfileV2Activity$$ExternalSyntheticLambda25(this, r79));
        r80.setOnClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda26(this, r79));
        r29.addView(r80, LayoutHelper.createLinear(-1, -2));
        goto L115
    L82:
        TLRPC.Chat r81 = this.currentChat;
        if (r81 == null) goto L85;
        r32 = ChatObject.getPublicUsername(r81);
        goto L87
    L85:
        r32 = null;
        goto L87
    L72:
        if (TextUtils.isEmpty(r30.phone) == true) goto L78;
        final boolean r118 = this.currentUser.phone.startsWith("888");
        if (r118 == false) goto L76;
        String r82 = LocaleController.getString(R$string.AnonymousNumber);
    L77:
        final IosgramProfileV2Views.InfoFieldRowView r83 = new IosgramProfileV2Views.InfoFieldRowView(r26, r82, PhoneFormat.getInstance().format("+" + this.currentUser.phone), true, false, 0, null);
        r83.setOnClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda12(this, r83, r118));
        r83.setOnLongClickListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda20(this, r83, r118));
        r29.addView(r83, LayoutHelper.createLinear(-1, -2));
        r110 = 1;
        goto L79
    L76:
        r82 = LocaleController.getString(R$string.PhoneMobile);
        goto L77
    L55:
        if (r27.personal_channel_id == 0) goto L69;
        final TLRPC.Chat r84 = getMessagesController().getChat(Long.valueOf(this.userInfo.personal_channel_id));
        if (r84 == null) goto L68;
        ArrayList r85 = (ArrayList) getMessagesController().dialogMessage.get(-this.userInfo.personal_channel_id);
        if (r85 == null) goto L64;
        if (r85.isEmpty() == true) goto L64;
        MessageObject r86 = (MessageObject) r85.get(0);
    L67:
        this.cardsStack.addView(new IosgramProfileV2Views.PersonalChannelSectionView(r26, this.currentAccount, r84, r86, new IosgramProfileV2Activity$$ExternalSyntheticLambda76(this, r84)), LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 16.0f));
    L64:
        if (this.userInfo.personal_channel_message == 0) goto L66;
        loadPersonalChannelMessage(r84, this.userInfo.personal_channel_message);
    L66:
        r86 = null;
        goto L67
    L68:
        getMessagesController().loadFullChat(this.userInfo.personal_channel_id, this.classGuid, true);
        goto L69
    L51:
        if (r25 != this.lastCardsStateHash) goto L52;
        return;
    L47:
        r24 = 0;
        goto L48
    L40:
        if (TextUtils.isEmpty(r20.about) == false) goto L42;
        r21 = 1;
        goto L44
    L42:
        r21 = this.chatInfo.about.hashCode();
        goto L44
    L34:
        if (r16.blocked == false) goto L36;
        r17 = 1;
        goto L37
    L28:
        if (r13.birthday == null) goto L30;
        r14 = this.userInfo.birthday.day + (this.userInfo.birthday.month << 5);
        goto L31
    L24:
        r11 = 0;
        goto L25
    L17:
        if (TextUtils.isEmpty(r7.about) == false) goto L19;
        r8 = 1;
        goto L21
    L19:
        r8 = this.userInfo.about.hashCode();
        goto L21
    L13:
        r5 = 0;
        goto L14
    L9:
        r2 = 0;
        goto L10
    }

    private /* synthetic */ void lambda$bindCardsIfNeeded$23(TLRPC.Chat r5) {
        Bundle r0 = new Bundle();
        r0.putLong("chat_id", r5.id);
        presentFragment(new ChatActivity(r0));
    }

    private /* synthetic */ void lambda$bindCardsIfNeeded$24(IosgramProfileV2Views.InfoFieldRowView r1, boolean r2, View r3) {
        showPhoneOptionsPopup(r1, this.currentUser.phone, r2);
    }

    private /* synthetic */ boolean lambda$bindCardsIfNeeded$25(IosgramProfileV2Views.InfoFieldRowView r1, boolean r2, View r3) {
        showPhoneOptionsPopup(r1, this.currentUser.phone, r2);
        return true;
    }

    private /* synthetic */ void lambda$bindCardsIfNeeded$26(IosgramProfileV2Views.InfoFieldRowView r1, String r2, View r3) {
        showUsernamePopup(r1, r2);
    }

    private /* synthetic */ boolean lambda$bindCardsIfNeeded$27(String r2, View r3) {
        copyTextWithToast("@" + r2);
        return true;
    }

    private /* synthetic */ void lambda$bindCardsIfNeeded$28(String r2) {
        showQrForLink(this.currentChat.title, r2);
    }

    private /* synthetic */ void lambda$bindCardsIfNeeded$29(String r1, View r2) {
        copyTextWithToast(r1);
    }

    private /* synthetic */ boolean lambda$bindCardsIfNeeded$30(String r1, View r2) {
        copyTextWithToast(r1);
        return true;
    }

    private /* synthetic */ boolean lambda$bindCardsIfNeeded$31(String r1, View r2) {
        copyTextWithToast(r1);
        return true;
    }

    private /* synthetic */ void lambda$bindCardsIfNeeded$32(String r1, TLRPC.GeoPoint r2) {
        openBusinessMap(r1, r2);
    }

    private /* synthetic */ void lambda$bindCardsIfNeeded$33(String r1, TLRPC.GeoPoint r2, View r3) {
        openBusinessMap(r1, r2);
    }

    private /* synthetic */ boolean lambda$bindCardsIfNeeded$34(String r1, View r2) {
        copyTextWithToast(r1);
        return true;
    }

    private /* synthetic */ void lambda$bindCardsIfNeeded$35(String r1, View r2) {
        copyTextWithToast(r1);
    }

    private /* synthetic */ void lambda$bindCardsIfNeeded$36() {
        openChatUsers(1);
    }

    private /* synthetic */ void lambda$bindCardsIfNeeded$37() {
        openChatUsers(2);
    }

    private /* synthetic */ void lambda$bindCardsIfNeeded$38() {
        BaseFragment r0 = StatisticActivity.create(this.currentChat);
        if (r0 == null) goto L6;
        presentFragment(r0);
        return;
    }

    private /* synthetic */ void lambda$bindCardsIfNeeded$39() {
        presentFragment(new BoostsActivity(-this.currentChat.id));
    }

    private void openChatWithPeer() {
        if (getParentLayout() == null) goto L5;
        List r0 = getParentLayout().getFragmentStack();
    L6:
        if (r0 != null) goto L8;
    L15:
        Bundle r1 = new Bundle();
        long r2 = this.userId;
        if (r2 == 0) goto L18;
        r1.putLong("user_id", r2);
    L21:
        presentFragment(new ChatActivity(r1));
        return;
    L18:
        long r3 = this.chatId;
        if (r3 == 0) goto L21;
        r1.putLong("chat_id", r3);
        goto L21
    L8:
        if (r0.size() < 2) goto L15;
        ChatActivity r4 = (BaseFragment) r0.get(r0.size() - 2);
        if ((r4 instanceof ChatActivity) == false) goto L15;
        if (r4.getDialogId() != this.dialogId) goto L15;
        finishFragment();
        return;
    L5:
        r0 = null;
        goto L6
    }

    private void openChatSearch() {
        Bundle r0 = new Bundle();
        long r1 = this.userId;
        if (r1 == 0) goto L5;
        r0.putLong("user_id", r1);
    L8:
        r0.putBoolean("open_search", true);
        presentFragment(new ChatActivity(r0));
        return;
    L5:
        long r2 = this.chatId;
        if (r2 == 0) goto L8;
        r0.putLong("chat_id", r2);
        goto L8
    }

    private void startPeerCall(final boolean r6) {
        if (this.currentUser != null) goto L5;
        return;
    L5:
        if (getParentActivity() == null) goto L19;
        final Runnable r0 = new IosgramProfileV2Activity$$ExternalSyntheticLambda70(this, r6);
        if (IosgramConfig.confirmCalls() == true) goto L9;
    L16:
        r0.run();
        return;
    L9:
        if (getContext() == null) goto L16;
        AlertDialog.Builder r1 = new AlertDialog.Builder(getContext(), this.resourceProvider);
        if (r6 == false) goto L13;
        int r7 = R$string.VideoCall;
    L14:
        r1.setTitle(LocaleController.getString(r7)).setMessage(IosgramConfig.t("Позвонить " + UserObject.getUserName(this.currentUser) + "?", "Call " + UserObject.getUserName(this.currentUser) + "?")).setPositiveButton(LocaleController.getString(R$string.Call), new IosgramProfileV2Activity$$ExternalSyntheticLambda71(r0)).setNegativeButton(LocaleController.getString(R$string.Cancel), null).show();
        return;
    L13:
        r7 = R$string.Call;
        goto L14
    }

    private /* synthetic */ void lambda$startPeerCall$40(boolean r7) {
        TLRPC.User r0 = this.currentUser;
        if (r7 == true) goto L9;
        TLRPC.UserFull r1 = this.userInfo;
        if (r1 != null) goto L7;
    L8:
        boolean r2 = false;
    L10:
        VoIPHelper.startCall(r0, r7, r2, getParentActivity(), this.userInfo, getAccountInstance());
        return;
    L7:
        if (r1.video_calls_available == false) goto L8;
    L9:
        r2 = true;
        goto L10
    }

    static /* synthetic */ void lambda$startPeerCall$41(Runnable r0, AlertDialog r1, int r2) {
        r0.run();
    }

    private void startOrJoinGroupCall() {
        if (this.currentChat != null) goto L5;
        return;
    L5:
        if (getParentActivity() == null) goto L9;
        TLRPC.Chat r1 = this.currentChat;
        VoIPHelper.startCall(r1, null, null, !r1.call_active, getParentActivity(), this, getAccountInstance());
        return;
    }

    private void toggleOrShowMuteMenu(View r7, boolean r8) {
        boolean r0 = getMessagesController().isDialogMuted(this.dialogId, this.topicId);
        if (r8 == true) goto L7;
        if (r0 == false) goto L7;
        NotificationsController.getInstance(this.currentAccount).muteDialog(this.dialogId, this.topicId, false);
        bindNavAndActionButtons();
        return;
    L7:
        ItemOptions r9 = ItemOptions.makeOptions(this, r7);
        if (r0 == false) goto L10;
        r9.add(R$drawable.msg_notifications, LocaleController.getString(R$string.UnmuteNotifications), new IosgramProfileV2Activity$$ExternalSyntheticLambda44(this));
    L11:
        r9.show();
        return;
    L10:
        r9.add(R$drawable.msg_mute_period, LocaleController.formatPluralString("Hours", 1, new Object[0]), new IosgramProfileV2Activity$$ExternalSyntheticLambda55(this));
        r9.add(R$drawable.msg_mute_period, LocaleController.formatPluralString("Hours", 8, new Object[0]), new IosgramProfileV2Activity$$ExternalSyntheticLambda66(this));
        r9.add(R$drawable.msg_mute_period, LocaleController.formatPluralString("Days", 2, new Object[0]), new IosgramProfileV2Activity$$ExternalSyntheticLambda74(this));
        r9.add(R$drawable.msg_mute, LocaleController.getString(R$string.MuteDisable), new IosgramProfileV2Activity$$ExternalSyntheticLambda75(this));
        goto L11
    }

    private /* synthetic */ void lambda$toggleOrShowMuteMenu$42() {
        NotificationsController.getInstance(this.currentAccount).muteDialog(this.dialogId, this.topicId, false);
        bindNavAndActionButtons();
    }

    private /* synthetic */ void lambda$toggleOrShowMuteMenu$43() {
        muteForSeconds(3600);
    }

    private /* synthetic */ void lambda$toggleOrShowMuteMenu$44() {
        muteForSeconds(28800);
    }

    private /* synthetic */ void lambda$toggleOrShowMuteMenu$45() {
        muteForSeconds(172800);
    }

    private /* synthetic */ void lambda$toggleOrShowMuteMenu$46() {
        NotificationsController.getInstance(this.currentAccount).muteDialog(this.dialogId, this.topicId, true);
        bindNavAndActionButtons();
    }

    private void muteForSeconds(int r8) {
        NotificationsController.getInstance(this.currentAccount).muteUntil(this.dialogId, this.topicId, ConnectionsManager.getInstance(this.currentAccount).getCurrentTime() + r8);
        bindNavAndActionButtons();
    }

    private void openEditScreen() {
        if (this.myProfile == false) goto L6;
        presentFragment(new UserInfoActivity());
        return;
    L6:
        TLRPC.Chat r0 = this.currentChat;
        if (r0 == null) goto L13;
        if (ChatObject.canChangeChatInfo(r0) == false) goto L13;
        Bundle r1 = new Bundle();
        r1.putLong("chat_id", this.currentChat.id);
        presentFragment(new ChatEditActivity(r1));
        return;
    L13:
        if (this.currentUser == null) goto L16;
        Bundle r2 = new Bundle();
        r2.putLong("user_id", this.currentUser.id);
        r2.putBoolean("addContact", !this.currentUser.contact);
        presentFragment(new ContactAddActivity(r2));
        return;
    }

    private void showMoreMenu(View r6) {
        ItemOptions r7 = ItemOptions.makeOptions(this, r6);
        if (this.myProfile == false) goto L5;
        r7.add(R$drawable.msg_edit, IosgramConfig.t("Изменить профиль", "Edit Profile"), new IosgramProfileV2Activity$$ExternalSyntheticLambda29(this));
        r7.add(R$drawable.msg_theme, IosgramConfig.t("Оформление профиля", "Profile Color"), new IosgramProfileV2Activity$$ExternalSyntheticLambda34(this));
        r7.add(R$drawable.msg_qrcode, IosgramConfig.t("Показать QR-код", "Show QR Code"), new IosgramProfileV2Activity$$ExternalSyntheticLambda21(this));
    L68:
        r7.addGap();
        r7.add(R$drawable.msg_openprofile, IosgramConfig.t("Классический профиль", "Classic Profile"), new IosgramProfileV2Activity$$ExternalSyntheticLambda32(this));
        r7.show();
        return;
    L5:
        TLRPC.User r0 = this.currentUser;
        boolean r1 = false;
        if (r0 != null) goto L8;
        TLRPC.Chat r2 = this.currentChat;
        if (r2 == null) goto L68;
        if (ChatObject.canChangeChatInfo(r2) == false) goto L40;
        r7.add(R$drawable.msg_edit, LocaleController.getString(R$string.ChannelEdit), new IosgramProfileV2Activity$$ExternalSyntheticLambda8(this));
    L40:
        if (TextUtils.isEmpty(ChatObject.getPublicUsername(this.currentChat)) == false) goto L45;
        TLRPC.ChatFull r3 = this.chatInfo;
        if (r3 != null) goto L44;
    L46:
        TLRPC.ChatFull r4 = this.chatInfo;
        if (r4 == null) goto L52;
        if (r4.can_view_stats == false) goto L52;
        r7.add(R$drawable.msg_stats, LocaleController.getString(R$string.Statistics), new IosgramProfileV2Activity$$ExternalSyntheticLambda30(this));
    L52:
        if (ChatObject.isBoostSupported(this.currentChat) == false) goto L55;
        r7.add(R$drawable.ios_premium_avatarboost, IosgramConfig.t("Голоса", "Boosts"), new IosgramProfileV2Activity$$ExternalSyntheticLambda31(this));
    L55:
        if (ChatObject.isNotInChat(this.currentChat) == true) goto L68;
        if (this.currentChat.creator == true) goto L68;
        r7.addGap();
        if (ChatObject.isChannel(this.currentChat) == true) goto L61;
    L63:
        int r5 = R$drawable.msg_leave;
        if (r1 == false) goto L66;
        int r8 = R$string.LeaveChannel;
    L67:
        r7.add(r5, LocaleController.getString(r8), true, new IosgramProfileV2Activity$$ExternalSyntheticLambda19(this));
        goto L68
    L66:
        r8 = R$string.LeaveMegaMenu;
        goto L67
    L61:
        if (this.currentChat.megagroup == true) goto L63;
        r1 = true;
        goto L63
    L44:
        if (r3.exported_invite == null) goto L46;
    L45:
        r7.add(R$drawable.msg_share, LocaleController.getString(R$string.ShareLink), new IosgramProfileV2Activity$$ExternalSyntheticLambda7(this));
        goto L46
    L8:
        if (r0.bot == true) goto L23;
        r7.add(R$drawable.msg_gift_premium, LocaleController.getString(R$string.ProfileSendAGift), new IosgramProfileV2Activity$$ExternalSyntheticLambda6(this));
        if (this.currentUser.contact == false) goto L12;
        int r9 = R$drawable.msg_edit;
    L14:
        if (this.currentUser.contact == false) goto L16;
        int r10 = R$string.EditContact;
    L17:
        r7.add(r9, LocaleController.getString(r10), new IosgramProfileV2Activity$$ExternalSyntheticLambda8(this));
        if (TextUtils.isEmpty(this.currentUser.phone) == true) goto L20;
    L21:
        r7.add(R$drawable.msg_share, LocaleController.getString(R$string.ShareContact), new IosgramProfileV2Activity$$ExternalSyntheticLambda7(this));
    L22:
        r7.add(R$drawable.msg_secret, LocaleController.getString(R$string.StartEncryptedChat), new IosgramProfileV2Activity$$ExternalSyntheticLambda9(this));
    L24:
        TLRPC.UserFull r11 = this.userInfo;
        if (r11 != null) goto L27;
    L29:
        r7.addGap();
        int r12 = R$drawable.msg_block;
        if (r1 == false) goto L32;
        int r13 = R$string.Unblock;
    L33:
        r7.add(r12, LocaleController.getString(r13), !r1, new IosgramProfileV2Activity$$ExternalSyntheticLambda14(this));
        goto L68
    L32:
        r13 = R$string.BlockContact;
        goto L33
    L27:
        if (r11.blocked == false) goto L29;
        r1 = true;
        goto L29
    L20:
        if (this.currentUser.contact == false) goto L22;
    L16:
        r10 = R$string.AddContact;
        goto L17
    L12:
        r9 = R$drawable.msg_addcontact;
        goto L14
    L23:
        r7.add(R$drawable.msg_share, LocaleController.getString(R$string.BotShare), new IosgramProfileV2Activity$$ExternalSyntheticLambda7(this));
        r7.add(R$drawable.msg_addbot, IosgramConfig.t("Добавить в группу", "Add to Group"), new IosgramProfileV2Activity$$ExternalSyntheticLambda13(this));
        goto L24
    }

    private /* synthetic */ void lambda$showMoreMenu$47() {
        presentFragment(new UserInfoActivity());
    }

    private /* synthetic */ void lambda$showMoreMenu$48() {
        presentFragment(new PeerColorActivity(0));
    }

    private /* synthetic */ void lambda$showMoreMenu$49() {
        BaseFragment r0 = StatisticActivity.create(this.currentChat);
        if (r0 == null) goto L6;
        presentFragment(r0);
        return;
    }

    private /* synthetic */ void lambda$showMoreMenu$50() {
        presentFragment(new BoostsActivity(-this.currentChat.id));
    }

    private /* synthetic */ void lambda$showMoreMenu$51() {
        if (this.arguments == null) goto L5;
        Bundle r0 = new Bundle(this.arguments);
    L6:
        r0.putBoolean("force_profile_v1", true);
        r0.putBoolean("hasMainTabs", false);
        presentFragment(new ProfileActivity(r0), !this.hasMainTabs);
        return;
    L5:
        r0 = new Bundle();
        goto L6
    }

    private void showPhoneOptionsPopup(View r5, final String r6, boolean r7) {
        final String r0 = PhoneFormat.getInstance().format("+" + r6);
        ItemOptions r8 = ItemOptions.makeOptions(this, r5);
        if (r7 == true) goto L8;
        String r1 = IosgramPhoneCountry.subtitleForPhone(r6);
        if (TextUtils.isEmpty(r1) == true) goto L8;
        r8.addText(r1, 13);
        r8.addGap();
    L8:
        if (this.currentUser != null) goto L10;
    L16:
        if (r7 == false) goto L18;
    L20:
        r8.add(R$drawable.msg_copy, LocaleController.getString(R$string.Copy), new IosgramProfileV2Activity$$ExternalSyntheticLambda59(this, r0));
        r8.show();
        return;
    L18:
        if (getParentActivity() == null) goto L20;
        r8.add(R$drawable.msg_calls_regular, LocaleController.getString(R$string.Call), new IosgramProfileV2Activity$$ExternalSyntheticLambda58(this, r6));
        goto L20
    L10:
        if (this.myProfile == true) goto L16;
        TLRPC.UserFull r2 = this.userInfo;
        if (r2 != null) goto L14;
    L15:
        r8.add(R$drawable.msg_calls, LocaleController.getString(R$string.CallViaTelegram), new IosgramProfileV2Activity$$ExternalSyntheticLambda57(this));
        goto L16
    L14:
        if (r2.phone_calls_available == false) goto L16;
        goto L15
    }

    private /* synthetic */ void lambda$showPhoneOptionsPopup$52() {
        startPeerCall(false);
    }

    private /* synthetic */ void lambda$showPhoneOptionsPopup$53(String r5) {
        getParentActivity().startActivity(new Intent("android.intent.action.DIAL", Uri.parse("tel:+" + r5)));     // Catch: Throwable -> L5
        return;
    }

    private /* synthetic */ void lambda$showPhoneOptionsPopup$54(String r1) {
        copyTextWithToast(r1);
    }

    private void showUsernamePopup(View r5, final String r6) {
        final String r0 = "https://" + getMessagesController().linkPrefix + "/" + r6;
        ItemOptions r7 = ItemOptions.makeOptions(this, r5);
        r7.add(R$drawable.msg_copy, LocaleController.getString(R$string.Copy), new IosgramProfileV2Activity$$ExternalSyntheticLambda54(this, r6));
        r7.add(R$drawable.msg_share, LocaleController.getString(R$string.ShareLink), new IosgramProfileV2Activity$$ExternalSyntheticLambda56(this, r0));
        r7.add(R$drawable.msg_qrcode, IosgramConfig.t("Показать QR-код", "Show QR Code"), new IosgramProfileV2Activity$$ExternalSyntheticLambda21(this));
        r7.show();
    }

    private /* synthetic */ void lambda$showUsernamePopup$55(String r3) {
        copyTextWithToast("@" + r3);
    }

    private /* synthetic */ void lambda$showUsernamePopup$56(String r3) {
        if (getContext() == null) goto L9;
        Intent r0 = new Intent("android.intent.action.SEND");     // Catch: Throwable -> L6
        r0.setType("text/plain");     // Catch: Throwable -> L6
        r0.putExtra("android.intent.extra.TEXT", r3);     // Catch: Throwable -> L6
        getParentActivity().startActivity(Intent.createChooser(r0, LocaleController.getString(R$string.ShareLink)));     // Catch: Throwable -> L6
        return;
    L10:
        return;
    }

    private void openPeerQrSheet() {
        TLRPC.User r0 = this.currentUser;
        if (r0 == null) goto L5;
        String r1 = UserObject.getPublicUsername(r0);
    L10:
        if (TextUtils.isEmpty(r1) == true) goto L17;
        TLRPC.User r2 = this.currentUser;
        if (r2 == null) goto L14;
        String r3 = UserObject.getUserName(r2);
    L15:
        showQrForLink(r3, "https://" + getMessagesController().linkPrefix + "/" + r1);
        return;
    L14:
        r3 = this.currentChat.title;
        goto L15
    L17:
        TLRPC.ChatFull r4 = this.chatInfo;
        if (r4 != null) goto L20;
        return;
    L20:
        if (r4.exported_invite != null) goto L22;
        return;
    L22:
        if (TextUtils.isEmpty(this.chatInfo.exported_invite.link) == true) goto L31;
        TLRPC.Chat r5 = this.currentChat;
        if (r5 == null) goto L26;
        String r6 = r5.title;
    L27:
        showQrForLink(r6, this.chatInfo.exported_invite.link);
        return;
    L26:
        r6 = "";
        goto L27
    L31:
        return;
    L5:
        TLRPC.Chat r7 = this.currentChat;
        if (r7 == null) goto L8;
        r1 = ChatObject.getPublicUsername(r7);
        goto L10
    L8:
        r1 = null;
        goto L10
    }

    private void showQrForLink(String r9, String r10) {
        if (getContext() != null) goto L5;
        return;
    L5:
        showDialog(new QRCodeBottomSheet(getContext(), r9, r10, "", true, this.resourceProvider));
    }

    private void openSendGiftSheet() {
        if (getContext() != null) goto L5;
        return;
    L5:
        if (this.userId == 0) goto L9;
        new GiftSheet(getContext(), this.currentAccount, this.userId, null).show();
        return;
    }

    private void sharePeer() {
        if (getContext() == null) goto L29;
        TLRPC.User r0 = this.currentUser;
        String r1 = null;
        if (r0 == null) goto L7;
        String r2 = UserObject.getPublicUsername(r0);
    L12:
        if (TextUtils.isEmpty(r2) == true) goto L14;
        r1 = "https://" + getMessagesController().linkPrefix + "/" + r2;
    L19:
        String r5 = r1;
        if (TextUtils.isEmpty(r5) == true) goto L23;
        showDialog(new ShareAlert(getContext(), null, r5, false, r5, false, this.resourceProvider));
        return;
    L23:
        TLRPC.User r3 = this.currentUser;
        if (r3 != null) goto L26;
        return;
    L26:
        if (TextUtils.isEmpty(r3.phone) == true) goto L31;
        showDialog(new ShareAlert(getContext(), null, "+" + this.currentUser.phone, false, null, false, this.resourceProvider));
        return;
    L31:
        return;
    L14:
        TLRPC.ChatFull r4 = this.chatInfo;
        if (r4 == null) goto L19;
        if (r4.exported_invite == null) goto L19;
        r1 = this.chatInfo.exported_invite.link;
        goto L19
    L7:
        TLRPC.Chat r6 = this.currentChat;
        if (r6 == null) goto L10;
        r2 = ChatObject.getPublicUsername(r6);
        goto L12
    L10:
        r2 = null;
        goto L12
    }

    private void confirmStartSecretChat() {
        if (this.currentUser != null) goto L5;
        return;
    L5:
        if (getContext() == null) goto L9;
        new AlertDialog.Builder(getContext(), this.resourceProvider).setTitle(LocaleController.getString(R$string.AreYouSureSecretChatTitle)).setMessage(LocaleController.getString(R$string.AreYouSureSecretChat)).setPositiveButton(LocaleController.getString(R$string.Start), new IosgramProfileV2Activity$$ExternalSyntheticLambda22(this)).setNegativeButton(LocaleController.getString(R$string.Cancel), null).show();
        return;
    }

    private /* synthetic */ void lambda$confirmStartSecretChat$57(AlertDialog r1, int r2) {
        SecretChatHelper.getInstance(this.currentAccount).startSecretChat(getParentActivity(), this.currentUser);
    }

    private void inviteBotToGroup() {
        if (this.currentUser != null) goto L5;
        return;
    L5:
        Bundle r0 = new Bundle();
        r0.putBoolean("onlySelect", true);
        r0.putInt("dialogsType", 6);
        DialogsActivity r1 = new DialogsActivity(r0);
        r1.setDelegate(new IosgramProfileV2Activity$$ExternalSyntheticLambda72(this));
        presentFragment(r1);
    }

    private /* synthetic */ boolean lambda$inviteBotToGroup$58(DialogsActivity r9, ArrayList r10, CharSequence r11, boolean r12, boolean r13, int r14, int r15, TopicsFragment r16) {
        if (r10.isEmpty() == true) goto L5;
        long r17 = ((MessagesStorage.TopicKey) r10.get(0)).dialogId;
        long r1 = -r17;
        getMessagesController().addUserToChat(r1, this.currentUser, 0, null, this, null);
        Bundle r18 = new Bundle();
        r18.putLong("chat_id", r1);
        presentFragment(new ChatActivity(r18), true);
    L5:
        return true;
    }

    private void toggleBlockPeer() {
        if (this.currentUser != null) goto L5;
        return;
    L5:
        if (getContext() == null) goto L15;
        TLRPC.UserFull r0 = this.userInfo;
        if (r0 != null) goto L9;
    L12:
        new AlertDialog.Builder(getContext(), this.resourceProvider).setTitle(LocaleController.getString(R$string.BlockUser)).setMessage(AndroidUtilities.replaceTags(LocaleController.formatString("AreYouSureBlockContact2", R$string.AreYouSureBlockContact2, new Object[]{UserObject.getFirstName(this.currentUser)}))).setPositiveButton(LocaleController.getString(R$string.BlockContact), new IosgramProfileV2Activity$$ExternalSyntheticLambda33(this)).setNegativeButton(LocaleController.getString(R$string.Cancel), null).show();
        return;
    L9:
        if (r0.blocked == false) goto L12;
        getMessagesController().unblockPeer(this.currentUser.id);
        return;
    }

    private /* synthetic */ void lambda$toggleBlockPeer$59(AlertDialog r3, int r4) {
        getMessagesController().blockPeer(this.currentUser.id);
    }

    private void confirmLeaveChat() {
        if (this.currentChat != null) goto L5;
        return;
    L5:
        if (getParentActivity() == null) goto L15;
        boolean r0 = ChatObject.isForum(this.currentChat);
        TLRPC.Chat r3 = this.currentChat;
        if (r0 == false) goto L9;
    L11:
        boolean r6 = true;
    L12:
        AlertsCreator.createClearOrDeleteDialogAlert(this, false, r3, null, false, r6, false, !r0, new IosgramProfileV2Activity$$ExternalSyntheticLambda11(this));
        return;
    L9:
        if (r3.creator == true) goto L11;
        r6 = false;
        goto L12
    }

    private /* synthetic */ void lambda$confirmLeaveChat$60(boolean r6) {
        getNotificationCenter().postNotificationName(NotificationCenter.closeChats, new Object[0]);
        finishFragment();
        getNotificationCenter().postNotificationName(NotificationCenter.needDeleteDialog, new Object[]{Long.valueOf(-this.currentChat.id), null, this.currentChat, Boolean.valueOf(r6)});
    }

    private void openChatUsers(int r5) {
        if (this.currentChat != null) goto L5;
        return;
    L5:
        Bundle r0 = new Bundle();
        r0.putLong("chat_id", this.currentChat.id);
        r0.putInt("type", r5);
        ChatUsersActivity r6 = new ChatUsersActivity(r0);
        r6.setInfo(this.chatInfo);
        presentFragment(r6);
    }

    private void openBusinessMap(String r8, TLRPC.GeoPoint r9) {
        if (getParentActivity() == null) goto L12;
        if (r9 == null) goto L6;
        String r10 = String.format(Locale.US, "geo:%f,%f?q=%f,%f(%s)", new Object[]{Double.valueOf(r9.lat), Double.valueOf(r9._long), Double.valueOf(r9.lat), Double.valueOf(r9._long), Uri.encode(r8)});     // Catch: Throwable -> L9
    L7:
        getParentActivity().startActivity(new Intent("android.intent.action.VIEW", Uri.parse(r10)));     // Catch: Throwable -> L9
        return;
    L6:
        r10 = "geo:0,0?q=" + Uri.encode(r8);     // Catch: Throwable -> L9
    L13:
        return;
    }

    private void copyTextWithToast(String r1) {
        AndroidUtilities.addToClipboard(r1);
        BulletinFactory.of(this).createCopyBulletin(LocaleController.getString(R$string.TextCopied)).show();
    }

    private void ensureSavedMusicLoaded() {
        if (this.savedMusicList != null) goto L18;
        MediaController r0 = MediaController.getInstance();
        if (r0.currentSavedMusicList != null) goto L7;
    L12:
        this.savedMusicList = new MessagesController.SavedMusicList(this.currentAccount, this.dialogId);
        TLRPC.UserFull r1 = this.userInfo;
        if (r1 != null) goto L15;
        return;
    L15:
        if (r1.saved_music == null) goto L20;
        this.savedMusicList.setup(this.userInfo.saved_music);
        return;
    L20:
        return;
    L7:
        if (r0.currentSavedMusicList.currentAccount != this.currentAccount) goto L12;
        if (r0.currentSavedMusicList.dialogId != this.dialogId) goto L12;
        this.savedMusicList = r0.currentSavedMusicList;
        return;
    }

    private void toggleProfileMusicPlayback() {
        ensureSavedMusicLoaded();
        MessagesController.SavedMusicList r0 = this.savedMusicList;
        if (r0 != null) goto L5;
        return;
    L5:
        if (r0.list.isEmpty() == true) goto L28;
        MediaController r1 = MediaController.getInstance();
        boolean r2 = false;
        MessageObject r3 = (MessageObject) this.savedMusicList.list.get(0);
        if (r1.currentSavedMusicList == this.savedMusicList) goto L9;
    L14:
        r1.cleanup();
        r1.currentSavedMusicList = this.savedMusicList;
        r1.getPlaylist().clear();
        r1.getPlaylist().addAll(this.savedMusicList.list);
        r1.playMessage(r3);
    L15:
        IosgramProfileV2Views.MusicIslandCapsuleView r4 = this.musicIslandView;
        if (r4 == null) goto L18;
        r4.invalidate();
    L18:
        IosgramProfileV2Effects.HeaderBackdropView r5 = this.backdropView;
        if (r5 == null) goto L29;
        IosgramProfileV2Views.MusicIslandCapsuleView r6 = this.musicIslandView;
        if (r6 != null) goto L23;
    L25:
        r5.setMusicClubActive(r2);
        return;
    L23:
        if (r6.isPlayingThisTrack() == false) goto L25;
        r2 = true;
        goto L25
    L29:
        return;
    L9:
        if (r1.isPlayingMessage(r3) == false) goto L14;
        if (r1.isMessagePaused() == false) goto L13;
        r1.playMessage(r3);
        goto L15
    L13:
        r1.pauseMessage(r3);
        goto L15
    }

    private void openProfileMusicPlaylist() {
        ensureSavedMusicLoaded();
        MessagesController.SavedMusicList r0 = this.savedMusicList;
        if (r0 != null) goto L5;
        return;
    L5:
        if (r0.list.isEmpty() == false) goto L7;
        return;
    L7:
        if (getContext() == null) goto L17;
        MediaController r1 = MediaController.getInstance();
        MessageObject r2 = (MessageObject) this.savedMusicList.list.get(0);
        if (r1.currentSavedMusicList == this.savedMusicList) goto L11;
    L12:
        r1.cleanup();
        r1.currentSavedMusicList = this.savedMusicList;
        r1.getPlaylist().clear();
        r1.getPlaylist().addAll(this.savedMusicList.list);
        r1.playMessage(r2);
    L13:
        showDialog(new AudioPlayerAlert(getContext(), this.resourceProvider));
        return;
    L11:
        if (r1.isPlayingMessage(r2) == true) goto L13;
    }

    private void loadPersonalChannelMessage(final TLRPC.Chat r3, int r4) {
        TLRPC.TL_channels_getMessages r0 = new TLRPC.TL_channels_getMessages();
        r0.channel = MessagesController.getInputChannel(r3);
        r0.id.add(Integer.valueOf(r4));
        getConnectionsManager().sendRequest(r0, new IosgramProfileV2Activity$$ExternalSyntheticLambda73(this, r3));
    }

    private /* synthetic */ void lambda$loadPersonalChannelMessage$62(final TLRPC.Chat r1, TLObject r2, TLRPC$TL_error r3) {
        if ((r2 instanceof TLRPC.messages_Messages) == false) goto L8;
        final TLRPC.messages_Messages r4 = (TLRPC.messages_Messages) r2;
        if (r4.messages.isEmpty() == true) goto L9;
        AndroidUtilities.runOnUIThread(new IosgramProfileV2Activity$$ExternalSyntheticLambda28(this, r4, r1));
        return;
    L9:
        return;
    }

    private /* synthetic */ void lambda$loadPersonalChannelMessage$61(TLRPC.messages_Messages r5, TLRPC.Chat r6) {
        if (isFinishing() == false) goto L5;
        return;
    L5:
        if (this.rootView == null) goto L9;
        getMessagesController().putUsers(r5.users, false);
        getMessagesController().putChats(r5.chats, false);
        MessageObject r0 = new MessageObject(this.currentAccount, (TLRPC.Message) r5.messages.get(0), false, true);
        ArrayList r7 = new ArrayList(1);
        r7.add(r0);
        getMessagesController().dialogMessage.put(-r6.id, r7);
        bindCardsIfNeeded(true);
        return;
    }

    private CharSequence buildClickableEntities(String r6) {
        SpannableStringBuilder r0 = new SpannableStringBuilder(r6);
        Matcher r7 = ENTITY_PATTERN.matcher(r6);
    L4:
        if (r7.find() == false) goto L6;
        final String r1 = r7.group();
        int r2 = r7.start();
        int r3 = r7.end();
        r0.setSpan(new AnonymousClass2(this, r1), r2, r3, 33);
        goto L4
    L6:
        return r0;
    }

    private String formatBirthdayString(TL_account.TL_birthday r9) {
        if (r9.day > 0) goto L5;
        return null;
    L5:
        if (r9.month <= 0) goto L28;
        Calendar r8 = Calendar.getInstance();
        r8.set(2, Math.max(0, Math.min(11, r9.month - 1)));
        r8.set(5, r9.day);
        if ((r9.flags & 1) == 0) goto L23;
        if (r9.year <= 1900) goto L23;
        r8.set(1, r9.year);
        String r10 = LocaleController.getInstance().getFormatterYearMax().format(r8.getTime());
        Calendar r0 = Calendar.getInstance();
        int r5 = r0.get(1) - r9.year;
        if ((r0.get(2) + 1) >= r9.month) goto L13;
    L16:
        r5 = r5 - 1;
    L17:
        if (r5 > 0) goto L19;
        return r10;
    L19:
        if (r5 < 130) goto L21;
        return r10;
    L21:
        return r10 + " (" + LocaleController.formatPluralString("Years", r5, new Object[0]) + ")";
    L13:
        if ((r0.get(2) + 1) != r9.month) goto L17;
        if (r0.get(5) >= r9.day) goto L17;
    L23:
        return LocaleController.getInstance().getFormatterDayMonth().format(r8.getTime());
    L28:
        return null;
    }

    private String resolvePeerTitle() {
        TLRPC.User r0 = this.currentUser;
        if (r0 != null) goto L5;
        TLRPC.Chat r1 = this.currentChat;
        if (r1 != null) goto L9;
    L12:
        return "";
    L9:
        if (r1.title == null) goto L12;
        return this.currentChat.title;
    L5:
        return UserObject.getUserName(r0);
    }

    private String resolvePeerStatus(boolean[] r8) {
        int r0 = 0;
        r8[0] = false;
        TLRPC.User r1 = this.currentUser;
        boolean r2 = true;
        if (r1 != null) goto L5;
        TLRPC.Chat r9 = this.currentChat;
        if (r9 != null) goto L34;
        return "";
    L34:
        if (ChatObject.isChannel(r9) == true) goto L36;
    L37:
        r2 = false;
    L38:
        int r10 = this.currentChat.participants_count;
        TLRPC.ChatFull r7 = this.chatInfo;
        if (r7 == null) goto L41;
        r0 = r7.participants_count;
    L41:
        int r11 = Math.max(r10, r0);
        if (r11 <= 0) goto L48;
        if (r2 == false) goto L47;
        return LocaleController.formatPluralStringComma("Subscribers", r11);
    L47:
        return LocaleController.formatPluralStringComma("Members", r11);
    L48:
        if (r2 == false) goto L52;
        return LocaleController.getString(R$string.ChannelPublic);
    L52:
        return LocaleController.getString(R$string.MegaPublic);
    L36:
        if (this.currentChat.megagroup == false) goto L38;
    L5:
        if (r1.id == 777000) goto L30;
        if (this.currentUser.id == 42777) goto L30;
        if (this.currentUser.bot == false) goto L17;
        if (this.currentUser.bot_active_users <= 0) goto L15;
        return LocaleController.formatPluralStringComma("BotUsers", this.currentUser.bot_active_users);
    L15:
        return LocaleController.getString(R$string.Bot);
    L17:
        if (this.myProfile == false) goto L19;
    L22:
        r2 = false;
    L23:
        r8[0] = r2;
        if (r2 == false) goto L28;
        return LocaleController.getString(R$string.Online);
    L28:
        return LocaleController.formatUserStatus(this.currentAccount, this.currentUser);
    L19:
        if (this.currentUser.status == null) goto L22;
        if (this.currentUser.status.expires > getConnectionsManager().getCurrentTime()) goto L23;
    L30:
        return LocaleController.getString(R$string.ServiceNotifications);
    }

    public void didReceivedNotification(int r5, int r6, Object... r7) {
        boolean r0 = true;
        if (r5 != NotificationCenter.userInfoDidLoad) goto L12;
        if (((Long) r7[0]).longValue() != this.userId) goto L65;
        TLRPC.UserFull r8 = (TLRPC.UserFull) r7[1];
        this.userInfo = r8;
        SharedMediaLayout r9 = this.sharedMediaLayout;
        if (r9 == null) goto L9;
        r9.setUserInfo(r8);
    L9:
        refreshAll(true);
        return;
    L65:
        return;
    L12:
        if (r5 != NotificationCenter.chatInfoDidLoad) goto L30;
        TLRPC.ChatFull r10 = (TLRPC.ChatFull) r7[0];
        if (r10 == null) goto L23;
        if (r10.id != this.chatId) goto L23;
        this.chatInfo = r10;
        SharedMediaLayout r11 = this.sharedMediaLayout;
        if (r11 == null) goto L20;
        r11.setChatInfo(r10);
    L20:
        refreshAll(true);
        return;
    L23:
        if (this.userInfo == null) goto L66;
        if (r10 != null) goto L26;
        return;
    L26:
        if (r10.id != this.userInfo.personal_channel_id) goto L68;
        bindCardsIfNeeded(true);
        return;
    L68:
        return;
    L66:
        return;
    L30:
        if (r5 != NotificationCenter.starUserGiftsLoaded) goto L40;
        if (r7.length <= 0) goto L69;
        Object r12 = r7[0];
        if ((r12 instanceof Long) == true) goto L36;
        return;
    L36:
        if (((Long) r12).longValue() != this.dialogId) goto L71;
        refreshAll(false);
        return;
    L71:
        return;
    L69:
        return;
    L40:
        if (r5 != NotificationCenter.updateInterfaces) goto L42;
    L63:
        refreshAll(false);
        return;
    L42:
        if (r5 == NotificationCenter.storiesUpdated) goto L63;
        if (r5 != NotificationCenter.messagePlayingDidStart) goto L46;
    L51:
        IosgramProfileV2Views.MusicIslandCapsuleView r13 = this.musicIslandView;
        if (r13 == null) goto L54;
        r13.invalidate();
    L54:
        IosgramProfileV2Effects.HeaderBackdropView r14 = this.backdropView;
        if (r14 == null) goto L73;
        IosgramProfileV2Views.MusicIslandCapsuleView r4 = this.musicIslandView;
        if (r4 != null) goto L59;
    L60:
        r0 = false;
    L61:
        r14.setMusicClubActive(r0);
        return;
    L59:
        if (r4.isPlayingThisTrack() == true) goto L61;
    L73:
        return;
    L46:
        if (r5 == NotificationCenter.messagePlayingPlayStateChanged) goto L51;
        if (r5 == NotificationCenter.messagePlayingDidReset) goto L51;
        if (r5 == NotificationCenter.messagePlayingProgressDidChanged) goto L51;
    }

    public void scrollToSharedMedia() {
        ProfileV2RootView r0 = this.rootView;
        if (r0 == null) goto L6;
        r0.smoothScrollToPinnedMedia();
        return;
    }

    public TLRPC.Chat getCurrentChat() {
        return this.currentChat;
    }

    public boolean isSettings() {
        if (this.myProfile == true) goto L5;
        return false;
    L5:
        if (this.hasMainTabs == true) goto L10;
        return true;
    L10:
        return false;
    }

    public boolean isChat() {
        if (this.chatId == 0) goto L6;
        return true;
    L6:
        return false;
    }

    private RecyclerListView getCurrentInnerMediaListView() {
        SharedMediaLayout r0 = this.sharedMediaLayout;
        if (r0 != null) goto L5;
        return null;
    L5:
        return r0.getCurrentListView();
    }

    public boolean canSearchMembers() {
        if (this.currentChat == null) goto L6;
        return true;
    L6:
        return false;
    }

    public void updateSelectedMediaTabText() {
        ProfileV2RootView r0 = this.rootView;
        if (r0 == null) goto L6;
        r0.requestLayout();
        this.rootView.invalidate();
        return;
    }

    public void onParentScrollToTop() {
        ProfileV2RootView r0 = this.rootView;
        if (r0 == null) goto L6;
        r0.smoothScrollToTop();
        return;
    }

    private void animateExpandTo(float r4) {
        ValueAnimator r0 = this.expandAnimator;
        if (r0 == null) goto L5;
        r0.cancel();
    L5:
        float r1 = this.expandProgress;
        if (Math.abs(r1 - r4) >= 0.005f) goto L11;
        this.expandProgress = r4;
        ProfileV2RootView r5 = this.rootView;
        if (r5 == null) goto L13;
        r5.requestLayout();
        this.rootView.invalidate();
        return;
    L13:
        return;
    L11:
        ValueAnimator r6 = ValueAnimator.ofFloat(new float[]{r1, r4});
        this.expandAnimator = r6;
        r6.setDuration(300);
        this.expandAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        this.expandAnimator.addUpdateListener(new IosgramProfileV2Activity$$ExternalSyntheticLambda60(this));
        this.expandAnimator.start();
    }

    private /* synthetic */ void lambda$animateExpandTo$63(ValueAnimator r1) {
        this.expandProgress = ((Float) r1.getAnimatedValue()).floatValue();
        ProfileV2RootView r2 = this.rootView;
        if (r2 == null) goto L6;
        r2.requestLayout();
        this.rootView.invalidate();
        return;
    }

    private void onAvatarTapped() {
        if (getMessagesController().getStoriesController().hasStories(this.dialogId) == true) goto L5;
    L8:
        TLRPC.User r0 = this.currentUser;
        if (r0 != null) goto L11;
    L12:
        TLRPC.Chat r1 = this.currentChat;
        if (r1 == null) goto L39;
        if (r1.photo == null) goto L39;
    L17:
        if (this.expandProgress >= 0.5f) goto L21;
        animateExpandTo(1.0f);
        return;
    L21:
        if (getParentActivity() == null) goto L42;
        PhotoViewer.getInstance().setParentActivity(this);
        TLRPC.User r2 = this.currentUser;
        if (r2 != null) goto L25;
    L30:
        TLRPC.Chat r3 = this.currentChat;
        if (r3 != null) goto L33;
        return;
    L33:
        if (r3.photo != null) goto L35;
        return;
    L35:
        if (this.currentChat.photo.photo_big == null) goto L45;
        PhotoViewer.getInstance().openPhoto(this.currentChat.photo.photo_big, ImageLocation.getForUserOrChat(this.currentChat, 0), new PhotoViewer.EmptyPhotoViewerProvider());
        return;
    L45:
        return;
    L25:
        if (r2.photo == null) goto L30;
        if (this.currentUser.photo.photo_big == null) goto L30;
        PhotoViewer.getInstance().openPhoto(this.currentUser.photo.photo_big, ImageLocation.getForUserOrChat(this.currentUser, 0), new PhotoViewer.EmptyPhotoViewerProvider());
        return;
    L42:
        return;
    L39:
        if (this.myProfile == false) goto L46;
        presentFragment(new UserInfoActivity());
        return;
    L46:
        return;
    L11:
        if (r0.photo != null) goto L17;
    L5:
        if (getContext() == null) goto L8;
        getOrCreateStoryViewer().open(getContext(), this.dialogId, new IosgramProfileV2Activity$$ExternalSyntheticLambda0(this));
    }

    private /* synthetic */ boolean lambda$onAvatarTapped$64(long r1, int r3, int r4, int r5, StoryViewer.TransitionViewHolder r6) {
        ProfileV2RootView r2 = this.rootView;
        if (r2 != null) goto L6;
        return false;
    L6:
        r6.view = r2;
        r6.avatarImage = this.avatarReceiver;
        r6.clipTop = 0.0f;
        r6.clipBottom = this.rootView.getHeight();
        return true;
    }
}
