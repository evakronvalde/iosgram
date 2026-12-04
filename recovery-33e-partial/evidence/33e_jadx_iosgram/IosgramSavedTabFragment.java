package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import j$.util.Objects;
import java.util.ArrayList;
import java.util.Iterator;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.messenger.R$string;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC$TL_error;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.SimpleActionBarMenu;
import org.telegram.ui.ActionBar.SimpleActionBarMenuItem;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.DialogsActivity$;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.MainTabsActivity$TabFragmentDelegate$CC;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.tabbar.IosTabBarMetrics;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramSavedTabFragment extends BaseFragment implements MainTabsActivity.TabFragmentDelegate, NotificationCenter.NotificationCenterDelegate {
    private static final int FILTER_ALL = 0;
    private static final int FILTER_FILES = 2;
    private static final int FILTER_LINKS = 3;
    private static final int FILTER_MEDIA = 1;
    private static final int FILTER_MUSIC = 4;
    private static final int FILTER_VOICE = 5;
    private static final int ID_MORE = 2;
    private static final int ID_OPEN_CHAT = 1;
    private int activeFilter;
    private final ArrayList<MessageObject> allMessages;
    private final ArrayList<MessageObject> filteredMessages;
    private RecyclerListView listView;
    private boolean loading;
    private SimpleActionBarMenuItem moreItem;
    private int reqId;
    private String searchQuery;

    private final class Adapter extends RecyclerListView.SelectionAdapter {
        private final Context context;
        final /* synthetic */ IosgramSavedTabFragment this$0;

        public static /* synthetic */ void $r8$lambda$EUUdg4FjUNmMBFHwUkDuSV2mOas(Adapter r0, int r1, View r2) {
            r0.lambda$buildFilterChipsCell$3(r1, r2);
        }

        public static /* synthetic */ void $r8$lambda$Siw69n3cRZxqOMHpxrkV08EKf6M(IosgramSavedTabFragment r0) {
            IosgramSavedTabFragment.m4027$$Nest$mloadSavedHistory(r0);
        }

        public static /* synthetic */ void $r8$lambda$jsdacZXXj2Rx9MWhweDheqjDXtY(Adapter r0, EditTextBoldCursor r1) {
            r0.lambda$buildComposerCell$0(r1);
        }

        Adapter(IosgramSavedTabFragment r1, Context r2) {
            this.this$0 = r1;
            this.context = r2;
        }

        public boolean isEnabled(RecyclerView.ViewHolder r1) {
            if (r1.getItemViewType() != 2) goto L6;
            return true;
        L6:
            return false;
        }

        public int getItemCount() {
            return Math.max(1, IosgramSavedTabFragment.m4023$$Nest$fgetfilteredMessages(this.this$0).size()) + 2;
        }

        public int getItemViewType(int r2) {
            if (r2 != 0) goto L6;
            return 0;
        L6:
            if (r2 != 1) goto L9;
            return 1;
        L9:
            if (IosgramSavedTabFragment.m4023$$Nest$fgetfilteredMessages(this.this$0).isEmpty() == false) goto L12;
            return 3;
        L12:
            return 2;
        }

        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup r11, int r12) {
            if (r12 != 0) goto L6;
            return new RecyclerListView.Holder(buildComposerCell());
        L6:
            if (r12 != 1) goto L10;
            return new RecyclerListView.Holder(buildFilterChipsCell());
        L10:
            if (r12 != 3) goto L13;
            TextView r13 = new TextView(this.context);
            IosFonts.textViewSetTypeface(r13, IosFonts.regular());
            IosFonts.textViewSetTextSize(r13, 1, 15.0f);
            r13.setGravity(17);
            r13.setPadding(AndroidUtilities.dp(24.0f), AndroidUtilities.dp(48.0f), AndroidUtilities.dp(24.0f), AndroidUtilities.dp(48.0f));
            r13.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, this.this$0.getResourceProvider()));
            r13.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new RecyclerListView.Holder(r13);
        L13:
            LinearLayout r14 = new LinearLayout(this.context);
            r14.setOrientation(1);
            r14.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f));
            ViewGroup.LayoutParams r3 = new RecyclerView.LayoutParams(-1, -2);
            r3.setMargins(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(4.0f));
            r14.setLayoutParams(r3);
            GradientDrawable r0 = new GradientDrawable();
            r0.setCornerRadius(AndroidUtilities.dp(14.0f));
            r0.setColor(Theme.getColor(Theme.key_windowBackgroundWhite, this.this$0.getResourceProvider()));
            r14.setBackground(r0);
            TextView r1 = new TextView(this.context);
            IosFonts.textViewSetTypeface(r1, IosFonts.semibold());
            IosFonts.textViewSetTextSize(r1, 1, 12.5f);
            r1.setTextColor(IosColors.accent());
            r14.addView(r1, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 4.0f));
            TextView r2 = new TextView(this.context);
            IosFonts.textViewSetTypeface(r2, IosFonts.regular());
            IosFonts.textViewSetTextSize(r2, 1, 15.5f);
            r2.setMaxLines(4);
            r2.setEllipsize(TextUtils.TruncateAt.END);
            r2.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, this.this$0.getResourceProvider()));
            r14.addView(r2, LayoutHelper.createLinear(-1, -2));
            return new RecyclerListView.Holder(r14);
        }

        public void onBindViewHolder(RecyclerView.ViewHolder r5, int r6) {
            int r0 = r5.getItemViewType();
            if (r0 != 3) goto L11;
            TextView r7 = (TextView) r5.itemView;
            if (IosgramSavedTabFragment.m4024$$Nest$fgetloading(this.this$0) == false) goto L7;
            String r4 = IosgramConfig.t("Загрузка избранного…", "Loading Saved Messages…");
        L8:
            r7.setText(r4);
            return;
        L7:
            r4 = IosgramConfig.t("Нет записей по выбранному фильтру", "No items match this filter");
            goto L8
        L11:
            if (r0 == 2) goto L13;
            return;
        L13:
            MessageObject r8 = (MessageObject) IosgramSavedTabFragment.m4023$$Nest$fgetfilteredMessages(this.this$0).get(r6 - 2);
            LinearLayout r9 = (LinearLayout) r5.itemView;
            TextView r1 = (TextView) r9.getChildAt(0);
            TextView r10 = (TextView) r9.getChildAt(1);
            if (r8.isMusic() == false) goto L17;
            String r2 = "🎵 " + r8.getMusicTitle() + " — " + r8.getMusicAuthor();
        L32:
            String r11 = LocaleController.formatDateAudio(r8.messageOwner.date, false);
            if (TextUtils.isEmpty(r2) == true) goto L35;
            r11 = r2 + ", " + r11;
        L35:
            r1.setText(r11);
            if (TextUtils.isEmpty(r8.caption) == true) goto L38;
            CharSequence r12 = r8.caption;
        L40:
            if (TextUtils.isEmpty(r12) == true) goto L42;
        L45:
            r10.setText(r12);
            return;
        L42:
            if (TextUtils.isEmpty(r2) == false) goto L44;
            r2 = IosgramConfig.t("Сообщение", "Message");
        L44:
            r12 = r2;
            goto L45
        L38:
            r12 = r8.messageText;
            goto L40
        L17:
            if (r8.isVoice() == false) goto L20;
            r2 = IosgramConfig.t("🎤 Голосовое сообщение", "🎤 Voice Message");
            goto L32
        L20:
            if (r8.isRoundVideo() == false) goto L23;
            r2 = IosgramConfig.t("⭕ Видеосообщение", "⭕ Video Message");
            goto L32
        L23:
            if (r8.isVideo() == false) goto L26;
            r2 = IosgramConfig.t("🎬 Видео", "🎬 Video");
            goto L32
        L26:
            if (r8.isPhoto() == false) goto L29;
            r2 = IosgramConfig.t("🖼 Фото", "🖼 Photo");
            goto L32
        L29:
            if (r8.isDocument() == false) goto L31;
            r2 = "📎 " + r8.getDocumentName();
            goto L32
        L31:
            r2 = "";
            goto L32
        }

        private View buildComposerCell() {
            boolean r0 = Theme.isCurrentThemeDark();
            LinearLayout r1 = new LinearLayout(this.context);
            r1.setOrientation(0);
            r1.setGravity(16);
            r1.setPadding(AndroidUtilities.dp(14.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(8.0f));
            ViewGroup.LayoutParams r2 = new RecyclerView.LayoutParams(-1, -2);
            r2.setMargins(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(6.0f));
            r1.setLayoutParams(r2);
            GradientDrawable r3 = new GradientDrawable();
            r3.setCornerRadius(AndroidUtilities.dp(16.0f));
            r3.setColor(Theme.getColor(Theme.key_windowBackgroundWhite, this.this$0.getResourceProvider()));
            r1.setBackground(r3);
            final EditTextBoldCursor r4 = new EditTextBoldCursor(this.context);
            r4.setHint(IosgramConfig.t("Быстрая заметка в Избранное…", "Quick note to Saved Messages…"));
            if (r0 == false) goto L5;
            int r5 = 1726737397;
        L6:
            r4.setHintTextColor(r5);
            r4.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, this.this$0.getResourceProvider()));
            IosFonts.textViewSetTypeface(r4, IosFonts.regular());
            IosFonts.textViewSetTextSize(r4, 1, 15.5f);
            r4.setSingleLine(true);
            r4.setImeOptions(4);
            r4.setBackground(null);
            r4.setCursorColor(IosColors.accent());
            r4.setCursorSize(AndroidUtilities.dp(19.0f));
            r4.setCursorWidth(1.5f);
            r1.addView(r4, LayoutHelper.createLinear(0, -2, 1.0f, 0, 0, 8, 0));
            TextView r6 = new TextView(this.context);
            r6.setText("↑");
            IosFonts.textViewSetTypeface(r6, IosFonts.bold());
            IosFonts.textViewSetTextSize(r6, 1, 17.0f);
            r6.setTextColor(-1);
            r6.setGravity(17);
            GradientDrawable r7 = new GradientDrawable();
            r7.setCornerRadius(AndroidUtilities.dp(22.0f));
            r7.setColor(IosColors.accent());
            r6.setBackground(r7);
            final Runnable r8 = new IosgramSavedTabFragment$Adapter$$ExternalSyntheticLambda2(this, r4);
            r6.setOnClickListener(new IosgramSavedTabFragment$Adapter$$ExternalSyntheticLambda3(r8));
            r4.setOnEditorActionListener(new IosgramSavedTabFragment$Adapter$$ExternalSyntheticLambda4(r8));
            r1.addView(r6, LayoutHelper.createLinear(32, 32));
            return r1;
        L5:
            r5 = 1715223619;
            goto L6
        }

        private /* synthetic */ void lambda$buildComposerCell$0(EditTextBoldCursor r19) {
            if (r19.getText() == null) goto L5;
            String r3 = r19.getText().toString().trim();
        L7:
            if (r3.isEmpty() == false) goto L9;
            return;
        L9:
            SendMessagesHelper.getInstance(IosgramSavedTabFragment.access$000(this.this$0)).sendMessage(SendMessagesHelper.SendMessageParams.of(r3, this.this$0.getUserConfig().getClientUserId(), null, null, null, true, null, null, null, true, 0, 0, null, false));
            r19.setText("");
            AndroidUtilities.hideKeyboard(r19);
            BulletinFactory.of(this.this$0).createSimpleBulletin(R$raw.saved_messages, IosgramConfig.t("Сохранено в Избранное", "Saved")).show();
            final IosgramSavedTabFragment r0 = this.this$0;
            AndroidUtilities.runOnUIThread(new IosgramSavedTabFragment$Adapter$$ExternalSyntheticLambda0(r0), 350);
            return;
        L5:
            r3 = "";
            goto L7
        }

        static /* synthetic */ void lambda$buildComposerCell$1(Runnable r0, View r1) {
            r0.run();
        }

        static /* synthetic */ boolean lambda$buildComposerCell$2(Runnable r0, TextView r1, int r2, KeyEvent r3) {
            if (r2 != 4) goto L6;
            r0.run();
            return true;
        L6:
            return false;
        }

        private View buildFilterChipsCell() {
            HorizontalScrollView r1 = new HorizontalScrollView(this.context);
            r1.setHorizontalScrollBarEnabled(false);
            r1.setPadding(AndroidUtilities.dp(12.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(8.0f));
            r1.setClipToPadding(false);
            r1.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            LinearLayout r3 = new LinearLayout(this.context);
            r3.setOrientation(0);
            String[] r4 = {IosgramConfig.t("Все", "All"), IosgramConfig.t("Медиа", "Media"), IosgramConfig.t("Файлы", "Files"), IosgramConfig.t("Ссылки", "Links"), IosgramConfig.t("Музыка", "Music"), IosgramConfig.t("Голосовые", "Voice")};
            boolean r6 = Theme.isCurrentThemeDark();
            final int r7 = 0;
        L4:
            if (r7 >= 6) goto L26;
            if (IosgramSavedTabFragment.m4022$$Nest$fgetactiveFilter(this.this$0) != r7) goto L8;
            boolean r8 = true;
        L9:
            TextView r10 = new TextView(this.context);
            r10.setText(r4[r7]);
            if (r8 == false) goto L12;
            Typeface r11 = IosFonts.semibold();
        L13:
            IosFonts.textViewSetTypeface(r10, r11);
            IosFonts.textViewSetTextSize(r10, 1, 13.5f);
            r10.setPadding(AndroidUtilities.dp(14.0f), AndroidUtilities.dp(7.0f), AndroidUtilities.dp(14.0f), AndroidUtilities.dp(7.0f));
            if (r8 == false) goto L16;
            int r9 = -1;
        L19:
            r10.setTextColor(r9);
            GradientDrawable r12 = new GradientDrawable();
            r12.setCornerRadius(AndroidUtilities.dp(18.0f));
            if (r8 == false) goto L22;
            int r13 = IosColors.accent();
        L25:
            r12.setColor(r13);
            r10.setBackground(r12);
            r10.setOnClickListener(new IosgramSavedTabFragment$Adapter$$ExternalSyntheticLambda1(this, r7));
            r3.addView(r10, LayoutHelper.createLinear(-2, -2, 4.0f, 0.0f, 4.0f, 0.0f));
            r7 = r7 + 1;
            goto L4
        L22:
            if (r6 == false) goto L24;
            r13 = -13882322;
            goto L25
        L24:
            r13 = -1710614;
            goto L25
        L16:
            if (r6 == false) goto L18;
            r9 = -1315851;
            goto L19
        L18:
            r9 = -12829629;
            goto L19
        L12:
            r11 = IosFonts.medium();
            goto L13
        L8:
            r8 = false;
            goto L9
        L26:
            r1.addView(r3);
            return r1;
        }

        private /* synthetic */ void lambda$buildFilterChipsCell$3(int r1, View r2) {
            IosgramSavedTabFragment.m4025$$Nest$fputactiveFilter(this.this$0, r1);
            IosgramSavedTabFragment.m4026$$Nest$mapplyFilters(this.this$0);
        }
    }

    public static /* synthetic */ void $r8$lambda$WHTHYLuuHLijIlCUPt1AfM0m50A(IosgramSavedTabFragment r0) {
        r0.lambda$showMoreMenu$1();
    }

    public static /* synthetic */ void $r8$lambda$aVCJKn6Dj_46CKgeLK_MaeRzanU(IosgramSavedTabFragment r0, TLObject r1) {
        r0.lambda$loadSavedHistory$2(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$b-hQObTKfMNKlxSlqrzOATnwxd0, reason: not valid java name */
    public static /* synthetic */ void m4020$r8$lambda$bhQObTKfMNKlxSlqrzOATnwxd0(IosgramSavedTabFragment r0, TLObject r1, TLRPC$TL_error r2) {
        r0.lambda$loadSavedHistory$3(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$ntDE5zGC-RUhy9vBD3xf0y_vopQ, reason: not valid java name */
    public static /* synthetic */ void m4021$r8$lambda$ntDE5zGCRUhy9vBD3xf0y_vopQ(IosgramSavedTabFragment r0, View r1, int r2) {
        r0.lambda$createView$0(r1, r2);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetactiveFilter, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m4022$$Nest$fgetactiveFilter(IosgramSavedTabFragment r0) {
        return r0.activeFilter;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetfilteredMessages, reason: not valid java name */
    static /* bridge */ /* synthetic */ ArrayList m4023$$Nest$fgetfilteredMessages(IosgramSavedTabFragment r0) {
        return r0.filteredMessages;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetloading, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m4024$$Nest$fgetloading(IosgramSavedTabFragment r0) {
        return r0.loading;
    }

    /* JADX INFO: renamed from: -$$Nest$fputactiveFilter, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4025$$Nest$fputactiveFilter(IosgramSavedTabFragment r0, int r1) {
        r0.activeFilter = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$mapplyFilters, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4026$$Nest$mapplyFilters(IosgramSavedTabFragment r0) {
        r0.applyFilters();
    }

    /* JADX INFO: renamed from: -$$Nest$mloadSavedHistory, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4027$$Nest$mloadSavedHistory(IosgramSavedTabFragment r0) {
        r0.loadSavedHistory();
    }

    /* JADX INFO: renamed from: -$$Nest$mopenFullSavedChat, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4028$$Nest$mopenFullSavedChat(IosgramSavedTabFragment r0, int r1) {
        r0.openFullSavedChat(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$mshowMoreMenu, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4029$$Nest$mshowMoreMenu(IosgramSavedTabFragment r0) {
        r0.showMoreMenu();
    }

    public boolean canParentTabsSlide(MotionEvent r1, boolean r2) {
        return true;
    }

    public boolean hasTabBarSearch() {
        return true;
    }

    public /* synthetic */ void onParentTabAppear() {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onParentTabAppear(this);
    }

    public /* synthetic */ void onTabBarSearch() {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onTabBarSearch(this);
    }

    public boolean onTabBarSearchActivated() {
        return true;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    public IosgramSavedTabFragment() {
        this.allMessages = new ArrayList();
        this.filteredMessages = new ArrayList();
        this.activeFilter = 0;
        this.searchQuery = "";
    }

    static /* synthetic */ int access$000(IosgramSavedTabFragment r0) {
        return r0.currentAccount;
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    public GlassSourceRenderNode getGlassSource() {
        return getBaseSimpleGlass().getGlassSource();
    }

    public GlassSourceRenderNode getFrostedGlassSource() {
        return getBaseSimpleGlass().getFrostedGlassSource();
    }

    public void onParentScrollToTop() {
        RecyclerListView r1 = this.listView;
        if (r1 == null) goto L6;
        r1.smoothScrollToPosition(0);
        return;
    }

    public void onTabBarSearchQuery(String r1) {
        if (r1 != null) goto L4;
        String r2 = "";
    L5:
        this.searchQuery = r2;
        applyFilters();
        return;
    L4:
        r2 = r1.trim();
        goto L5
    }

    public void onTabBarSearchDeactivated() {
        if (TextUtils.isEmpty(this.searchQuery) == true) goto L6;
        this.searchQuery = "";
        applyFilters();
        return;
    }

    public boolean onFragmentCreate() {
        if (super.onFragmentCreate() == true) goto L6;
        return false;
    L6:
        getNotificationCenter().addObserver(this, NotificationCenter.didReceiveNewMessages);
        getNotificationCenter().addObserver(this, NotificationCenter.messagesDeleted);
        return true;
    }

    public void onFragmentDestroy() {
        getNotificationCenter().removeObserver(this, NotificationCenter.didReceiveNewMessages);
        getNotificationCenter().removeObserver(this, NotificationCenter.messagesDeleted);
        if (this.reqId == 0) goto L5;
        ConnectionsManager.getInstance(this.currentAccount).cancelRequest(this.reqId, true);
        this.reqId = 0;
    L5:
        super.onFragmentDestroy();
    }

    public void didReceivedNotification(int r3, int r4, Object... r5) {
        if (r3 != NotificationCenter.didReceiveNewMessages) goto L9;
        if (((Long) r5[0]).longValue() != getUserConfig().getClientUserId()) goto L12;
        loadSavedHistory();
        return;
    L12:
        return;
    L9:
        if (r3 != NotificationCenter.messagesDeleted) goto L13;
        loadSavedHistory();
        return;
    }

    public View createView(Context r7) {
        setHasOwnBackground(true);
        this.simpleActionBar.setTitle(LocaleController.getString(R$string.SavedMessages));
        this.simpleActionBar.setActionBarMenuOnItemClick(new AnonymousClass1(this));
        SimpleActionBarMenu r1 = this.simpleActionBar.createMenu();
        r1.addItem(1, R$drawable.msg_discussion);
        this.moreItem = r1.addItem(2, R$drawable.ic_ab_other);
        FrameLayout r0 = new FrameLayout(r7);
        r0.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray, getResourceProvider()));
        this.fragmentView = r0;
        RecyclerListView r2 = new RecyclerListView(r7);
        this.listView = r2;
        r2.setLayoutManager(new LinearLayoutManager(r7));
        this.listView.setClipToPadding(false);
        this.listView.setPadding(0, AndroidUtilities.dp(90.0f), 0, IosTabBarMetrics.barTopFromBottomPx(AndroidUtilities.navigationBarHeight) + AndroidUtilities.dp(20.0f));
        this.listView.setAdapter(new Adapter(this, r7));
        this.listView.setOnItemClickListener(new IosgramSavedTabFragment$$ExternalSyntheticLambda1(this));
        r0.addView(this.listView, LayoutHelper.createFrame(-1, -1.0f));
        loadSavedHistory();
        return this.fragmentView;
    }

    private /* synthetic */ void lambda$createView$0(View r1, int r2) {
        if (r2 < 2) goto L8;
        int r3 = r2 - 2;
        if (r3 >= this.filteredMessages.size()) goto L9;
        openFullSavedChat(this.filteredMessages.get(r3).getId());
        return;
    L9:
        return;
    }

    private void openFullSavedChat(int r5) {
        Bundle r0 = new Bundle();
        r0.putLong("user_id", getUserConfig().getClientUserId());
        if (r5 <= 0) goto L5;
        r0.putInt("message_id", r5);
    L5:
        presentFragment(new ChatActivity(r0));
    }

    private void showMoreMenu() {
        SimpleActionBarMenuItem r0 = this.moreItem;
        if (r0 != null) goto L5;
        return;
    L5:
        ItemOptions r1 = ItemOptions.makeOptions(this, r0);
        r1.add(R$drawable.msg_discussion, IosgramConfig.t("Открыть чат «Избранное»", "Open Saved Messages Chat"), new IosgramSavedTabFragment$$ExternalSyntheticLambda2(this));
        MainTabsActivity r2 = MainTabsActivity.iosgramCurrent();
        if (r2 == null) goto L8;
        int r3 = R$drawable.msg_reorder;
        CharSequence r4 = r2.iosgramEditTabsText();
        Objects.requireNonNull(r2);
        r1.add(r3, r4, new DialogsActivity$.ExternalSyntheticLambda113(r2));
    L8:
        IosgramTabMenu.append(r1, this, "saved");
        r1.show();
    }

    private /* synthetic */ void lambda$showMoreMenu$1() {
        openFullSavedChat(0);
    }

    private void loadSavedHistory() {
        if (this.loading == false) goto L5;
        return;
    L5:
        this.loading = true;
        TLRPC.TL_messages_getHistory r0 = new TLRPC.TL_messages_getHistory();
        r0.peer = new TLRPC.TL_inputPeerSelf();
        r0.limit = 80;
        this.reqId = ConnectionsManager.getInstance(this.currentAccount).sendRequest(r0, new IosgramSavedTabFragment$$ExternalSyntheticLambda3(this));
    }

    private /* synthetic */ void lambda$loadSavedHistory$3(final TLObject r1, TLRPC$TL_error r2) {
        AndroidUtilities.runOnUIThread(new IosgramSavedTabFragment$$ExternalSyntheticLambda0(this, r1));
    }

    private /* synthetic */ void lambda$loadSavedHistory$2(TLObject r7) {
        this.loading = false;
        this.reqId = 0;
        if ((r7 instanceof TLRPC.messages_Messages) == false) goto L25;
        TLRPC.messages_Messages r8 = (TLRPC.messages_Messages) r7;
        MessagesController.getInstance(this.currentAccount).putUsers(r8.users, false);
        MessagesController.getInstance(this.currentAccount).putChats(r8.chats, false);
        this.allMessages.clear();
        Iterator r9 = r8.messages.iterator();
    L6:
        if (r9.hasNext() == false) goto L14;
        TLRPC.Message r1 = (TLRPC.Message) r9.next();
        if (r1 == null) goto L6;
        if ((r1 instanceof TLRPC.TL_messageEmpty) == true) goto L6;
        if ((r1 instanceof TLRPC.TL_messageService) == true) goto L6;
        this.allMessages.add(new MessageObject(this.currentAccount, r1, false, true));
        goto L6
    L14:
        applyFilters();
        return;
    }

    private void applyFilters() {
        this.filteredMessages.clear();
        String r0 = this.searchQuery.toLowerCase();
        Iterator<MessageObject> r1 = this.allMessages.iterator();
    L4:
        if (r1.hasNext() == false) goto L49;
        MessageObject r2 = r1.next();
        if (this.activeFilter != 1) goto L12;
        if (r2.isPhoto() == true) goto L12;
        if (r2.isVideo() == false) goto L4;
    L12:
        if (this.activeFilter != 2) goto L16;
        if (r2.isDocument() == false) goto L4;
    L16:
        if (this.activeFilter != 4) goto L20;
        if (r2.isMusic() == false) goto L4;
    L20:
        if (this.activeFilter != 5) goto L25;
        if (r2.isVoice() == true) goto L25;
        if (r2.isRoundVideo() == false) goto L4;
    L25:
        String r5 = "";
        if (this.activeFilter != 3) goto L38;
        if (r2.messageText == null) goto L30;
        CharSequence r3 = r2.messageText;
    L32:
        if (r3.toString().contains("http://") == true) goto L38;
        if (r3.toString().contains("https://") == true) goto L38;
        if (r3.toString().contains("t.me/") == false) goto L4;
    L30:
        r3 = "";
    L38:
        if (r0.isEmpty() == true) goto L48;
        StringBuilder r4 = new StringBuilder();
        if (r2.messageText == null) goto L42;
        String r6 = r2.messageText.toString();
    L43:
        r4.append(r6);
        r4.append(" ");
        if (r2.caption == null) goto L46;
        r5 = r2.caption.toString();
    L46:
        r4.append(r5);
        r4.append(" ");
        r4.append(r2.getDocumentName());
        if (r4.toString().toLowerCase().contains(r0) == false) goto L4;
    L42:
        r6 = "";
    L48:
        this.filteredMessages.add(r2);
        goto L4
    L49:
        RecyclerListView r7 = this.listView;
        if (r7 != null) goto L52;
        return;
    L52:
        if (r7.getAdapter() == null) goto L81;
        this.listView.getAdapter().notifyDataSetChanged();
        return;
    }
}
