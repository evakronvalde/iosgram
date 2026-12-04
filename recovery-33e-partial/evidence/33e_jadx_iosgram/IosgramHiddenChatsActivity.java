package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.FlagSecureReason;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.INavigationLayout;
import org.telegram.ui.ActionBar.SimpleActionBar;
import org.telegram.ui.ActionBar.SimpleActionBarMenu;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.DialogCell;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramHiddenChatsActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate, IosgramHiddenChats.Listener {
    private static final int ID_ADD = 1;
    private static final int ID_MORE = 2;
    private static final int TYPE_BANNER = 0;
    private static final int TYPE_DIALOG = 1;
    private static final int TYPE_FOOTER = 3;
    private static final int TYPE_INFO = 2;
    private Adapter adapter;
    private boolean bannerClosed;
    private boolean closing;
    private final ArrayList<Long> dialogIds;
    private FlagSecureReason flagSecure;
    private RecyclerListView listView;
    private boolean openedAfterSetupExisting;

    private class Adapter extends RecyclerListView.SelectionAdapter {
        private final Context context;
        private final ArrayList<Item> items;
        final /* synthetic */ IosgramHiddenChatsActivity this$0;

        Adapter(IosgramHiddenChatsActivity r1, Context r2) {
            this.this$0 = r1;
            this.items = new ArrayList();
            this.context = r2;
            rebuild();
        }

        Item get(int r2) {
            if (r2 >= 0) goto L4;
            return null;
        L4:
            if (r2 < this.items.size()) goto L6;
            return null;
        L6:
            return this.items.get(r2);
        }

        void rebuild() {
            this.items.clear();
            if (IosgramHiddenChatsActivity.m3784$$Nest$fgetdialogIds(this.this$0).isEmpty() == false) goto L5;
            this.items.add(new Item(2, 0));
        L5:
            Iterator r0 = IosgramHiddenChatsActivity.m3784$$Nest$fgetdialogIds(this.this$0).iterator();
        L7:
            if (r0.hasNext() == false) goto L9;
            Long r1 = (Long) r0.next();
            this.items.add(new Item(1, r1.longValue()));
            goto L7
        L9:
            notifyDataSetChanged();
        }

        public int getItemCount() {
            return this.items.size();
        }

        public int getItemViewType(int r1) {
            return this.items.get(r1).type;
        }

        public boolean isEnabled(RecyclerView.ViewHolder r1) {
            if (r1.getItemViewType() != 1) goto L5;
            return true;
        L5:
            return false;
        }

        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup r10, int r11) {
            if (r11 != 0) goto L4;
            DialogCell r0 = new BannerView(this.this$0, this.context);
        L11:
            r0.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new RecyclerListView.Holder(r0);
        L4:
            if (r11 != 2) goto L6;
            final Context r12 = this.context;
            r0 = new AnonymousClass1(this, r12);
            IosgramHiddenInfoView r13 = new IosgramHiddenInfoView(this.context, this.this$0, null, null);
            r13.hideTitle();
            r0.addView(r13, LayoutHelper.createFrame(-1, -2.0f, 17, 16.0f, 0.0f, 16.0f, 0.0f));
            goto L11
        L6:
            if (r11 == 3) goto L8;
            r0 = new DialogCell(null, this.context, false, false, IosgramHiddenChatsActivity.access$000(this.this$0), this.this$0.getResourceProvider());
            goto L11
        L8:
            r0 = new TextView(this.context);
            IosFonts.textViewSetTypeface(r0, IosFonts.regular());
            IosFonts.textViewSetTextSize(r0, 1, 13.0f);
            r0.setGravity(17);
            r0.setPadding(AndroidUtilities.dp(24.0f), AndroidUtilities.dp(14.0f), AndroidUtilities.dp(24.0f), AndroidUtilities.dp(24.0f));
            r0.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            r0.setText(IosgramConfig.t("Чтобы вернуться сюда, введите фразу в поиске чатов и удержите «✕» в поле поиска. Чаты скрыты только на этом устройстве и не синхронизируются с другими.", "To come back here, type the phrase in chat search and hold «✕» in the search field. Chats are hidden only on this device and don't sync to your other devices."));
            goto L11
        }

        public void onBindViewHolder(RecyclerView.ViewHolder r8, int r9) {
            Item r10 = this.items.get(r9);
            if (r10.type != 1) goto L14;
            if ((r8.itemView instanceof DialogCell) == false) goto L14;
            DialogCell r0 = r8.itemView;
            TLRPC.Dialog r7 = (TLRPC.Dialog) this.this$0.getMessagesController().dialogs_dict.get(r10.dialogId);
            r0.useSeparator = false;
            r0.fullSeparator = false;
            if (r7 == null) goto L9;
            r0.setDialog(r7, 0, r7.folder_id);     // Catch: Throwable -> L11
        L19:
            return;
        L9:
            r0.setDialog(r10.dialogId, null, 0, false, false);     // Catch: Throwable -> L11
        L11:
            th = move-exception;
            FileLog.e(th);
            return;
        L14:
            if (r10.type == 0) goto L16;
            return;
        L16:
            if ((r8.itemView instanceof BannerView) == false) goto L25;
            ((BannerView) r8.itemView).setClosable(!IosgramHiddenChatsActivity.m3784$$Nest$fgetdialogIds(this.this$0).isEmpty());
            return;
        }
    }

    private class BannerView extends FrameLayout {
        private final Paint bg;
        private final ImageView close;
        private final RectF rect;
        private final TextView text;
        final /* synthetic */ IosgramHiddenChatsActivity this$0;
        private final TextView title;

        public static /* synthetic */ void $r8$lambda$C_DyA_CbkTh_jvoGSRIs7w73vTA(BannerView r0, View r1) {
            r0.lambda$new$0(r1);
        }

        public static /* synthetic */ void $r8$lambda$NNLfHd0KXxZy6n2EiEb4oQxx22g(BannerView r0, View r1) {
            r0.lambda$new$1(r1);
        }

        BannerView(IosgramHiddenChatsActivity r11, Context r12) {
            this.this$0 = r11;
            super(r12);
            Paint r13 = new Paint(1);
            IosFonts.onNewPaint(r13);
            this.bg = r13;
            this.rect = new RectF();
            setWillNotDraw(false);
            setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(4.0f));
            LinearLayout r14 = new LinearLayout(r12);
            r14.setOrientation(1);
            TextView r1 = new TextView(r12);
            this.title = r1;
            IosFonts.textViewSetTypeface(r1, IosFonts.semibold());
            IosFonts.textViewSetTextSize(r1, 1, 15.0f);
            r1.setText(IosgramConfig.t("Добавить чаты", "Add Chats"));
            TextView r2 = new TextView(r12);
            this.text = r2;
            IosFonts.textViewSetTypeface(r2, IosFonts.regular());
            IosFonts.textViewSetTextSize(r2, 1, 14.0f);
            r2.setEllipsize(TextUtils.TruncateAt.END);
            r2.setText(IosgramConfig.t("Выберите чаты, которые нужно держать здесь. Они пропадут из основного списка и будут беззвучны вне этого режима.", "Choose chats to keep here. They leave your main list and stay silent outside this mode."));
            r14.addView(r1, LayoutHelper.createLinear(-1, -2));
            r14.addView(r2, LayoutHelper.createLinear(-1, -2, 0.0f, 2.0f, 0.0f, 0.0f));
            addView(r14, LayoutHelper.createFrame(-1, -2.0f, 48, 14.0f, 10.0f, 40.0f, 12.0f));
            ImageView r15 = new ImageView(r12);
            this.close = r15;
            r15.setImageResource(R$drawable.ic_close_white);
            r15.setScaleType(ImageView.ScaleType.CENTER);
            r15.setOnClickListener(new IosgramHiddenChatsActivity$BannerView$$ExternalSyntheticLambda0(this));
            addView(r15, LayoutHelper.createFrame(36, 36.0f, 53, 0.0f, 4.0f, 4.0f, 0.0f));
            setOnClickListener(new IosgramHiddenChatsActivity$BannerView$$ExternalSyntheticLambda1(this));
            updateColors();
        }

        private /* synthetic */ void lambda$new$0(View r3) {
            IosgramHiddenChatsActivity.m3786$$Nest$fputbannerClosed(this.this$0, true);
            IosgramConfig.prefs().edit().putBoolean("hidden_banner_closed", true).apply();
            IosgramHiddenChatsActivity.m3783$$Nest$fgetadapter(this.this$0).rebuild();
        }

        private /* synthetic */ void lambda$new$1(View r1) {
            IosgramHiddenChatsActivity.m3787$$Nest$mopenPicker(this.this$0);
        }

        void setClosable(boolean r1) {
            ImageView r0 = this.close;
            if (r1 == false) goto L5;
            int r2 = 0;
        L6:
            r0.setVisibility(r2);
            return;
        L5:
            r2 = 8;
            goto L6
        }

        void updateColors() {
            this.bg.setColor(IosgramHiddenInfoView.cardColor());
            this.title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
            this.text.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            this.close.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), PorterDuff.Mode.SRC_IN));
        }

        @Override // android.view.View
        protected void onDraw(Canvas r7) {
            this.rect.set(getPaddingLeft(), getPaddingTop(), getWidth() - getPaddingRight(), getHeight() - getPaddingBottom());
            r7.drawRoundRect(this.rect, AndroidUtilities.dp(14.0f), AndroidUtilities.dp(14.0f), this.bg);
        }
    }

    private static class Item {
        final long dialogId;
        final int type;

        Item(int r1, long r2) {
            this.type = r1;
            this.dialogId = r2;
        }
    }

    /* JADX INFO: renamed from: $r8$lambda$5n67drVy0Jo7ZrZE9-rCo9hJruo, reason: not valid java name */
    public static /* synthetic */ void m3781$r8$lambda$5n67drVy0Jo7ZrZE9rCo9hJruo(IosgramHiddenChatsActivity r0, long r1) {
        r0.lambda$createView$2(r1);
    }

    public static /* synthetic */ void $r8$lambda$6qTRR2kCfI1E78ARa1BgV_y4jaY(IosgramHiddenChatsActivity r0, boolean r1) {
        r0.lambda$showMoreMenu$7(r1);
    }

    public static /* synthetic */ void $r8$lambda$7I9F4TtGjqGlYxztfsPgJD2HTRg(IosgramHiddenChatsActivity r0, long r1) {
        r0.lambda$createView$3(r1);
    }

    public static /* synthetic */ boolean $r8$lambda$9SzYK3QiYOuEjXhYVoy6DDr47BA(IosgramHiddenChatsActivity r0) {
        return r0.lambda$syncFlagSecure$0();
    }

    public static /* synthetic */ void $r8$lambda$HBffXfwNeUbbvloaPMYxGcMo7ec(IosgramHiddenChatsActivity r0) {
        r0.confirmDelete();
    }

    /* JADX INFO: renamed from: $r8$lambda$MgfE2boFL-0PUF3t3tTyprXLKHk, reason: not valid java name */
    public static /* synthetic */ void m3782$r8$lambda$MgfE2boFL0PUF3t3tTyprXLKHk(IosgramHiddenChatsActivity r0, View r1, int r2) {
        r0.lambda$createView$1(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$WADBVBiqryPCAXzKCMvNMjJy538(IosgramHiddenChatsActivity r0, ArrayList r1) {
        r0.lambda$openPicker$6(r1);
    }

    public static /* synthetic */ void $r8$lambda$iAGApeblH3xNNpPQQsAhuPEjByw(IosgramHiddenChatsActivity r0) {
        r0.lambda$showMoreMenu$9();
    }

    public static /* synthetic */ void $r8$lambda$m1vwSlyAG4zJh4U_SG4y2kmmrIk(IosgramHiddenChatsActivity r0, AlertDialog r1, int r2) {
        r0.lambda$confirmDelete$10(r1, r2);
    }

    public static /* synthetic */ boolean $r8$lambda$mDYOiYgXvnfFbhw6HliUIbhG9M0(IosgramHiddenChatsActivity r0, View r1, int r2) {
        return r0.lambda$createView$4(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$uJajbE7fzmKSI2SnRkdMOuMTc5Y(IosgramHiddenChatsActivity r0, boolean r1) {
        r0.lambda$showMoreMenu$8(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetadapter, reason: not valid java name */
    static /* bridge */ /* synthetic */ Adapter m3783$$Nest$fgetadapter(IosgramHiddenChatsActivity r0) {
        return r0.adapter;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetdialogIds, reason: not valid java name */
    static /* bridge */ /* synthetic */ ArrayList m3784$$Nest$fgetdialogIds(IosgramHiddenChatsActivity r0) {
        return r0.dialogIds;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetlistView, reason: not valid java name */
    static /* bridge */ /* synthetic */ RecyclerListView m3785$$Nest$fgetlistView(IosgramHiddenChatsActivity r0) {
        return r0.listView;
    }

    /* JADX INFO: renamed from: -$$Nest$fputbannerClosed, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3786$$Nest$fputbannerClosed(IosgramHiddenChatsActivity r0, boolean r1) {
        r0.bannerClosed = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$mopenPicker, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3787$$Nest$mopenPicker(IosgramHiddenChatsActivity r0) {
        r0.openPicker();
    }

    /* JADX INFO: renamed from: -$$Nest$mshowMoreMenu, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3788$$Nest$mshowMoreMenu(IosgramHiddenChatsActivity r0) {
        r0.showMoreMenu();
    }

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    public IosgramHiddenChatsActivity() {
        this.dialogIds = new ArrayList();
    }

    static /* synthetic */ int access$000(IosgramHiddenChatsActivity r0) {
        return r0.currentAccount;
    }

    public void setOpenedAfterSetup(boolean r1) {
        this.openedAfterSetupExisting = r1;
    }

    private IosgramHiddenChats hidden() {
        return IosgramHiddenChats.getInstance(this.currentAccount);
    }

    public boolean onFragmentCreate() {
        if (hidden().isOpen() == true) goto L5;
        return false;
    L5:
        this.bannerClosed = IosgramConfig.prefs().getBoolean("hidden_banner_closed", false);
        IosgramHiddenChats.addListener(this);
        getNotificationCenter().addObserver(this, NotificationCenter.dialogsNeedReload);
        getNotificationCenter().addObserver(this, NotificationCenter.updateInterfaces);
        getNotificationCenter().addObserver(this, NotificationCenter.messagesDeleted);
        return super.onFragmentCreate();
    }

    public void onFragmentDestroy() {
        FlagSecureReason r0 = this.flagSecure;
        if (r0 == null) goto L5;
        r0.detach();
        this.flagSecure = null;
    L5:
        super.onFragmentDestroy();
        IosgramHiddenChats.removeListener(this);
        getNotificationCenter().removeObserver(this, NotificationCenter.dialogsNeedReload);
        getNotificationCenter().removeObserver(this, NotificationCenter.updateInterfaces);
        getNotificationCenter().removeObserver(this, NotificationCenter.messagesDeleted);
        this.closing = true;
        hidden().lock();
    }

    public void onResume() {
        super.onResume();
        syncFlagSecure();
    }

    private void syncFlagSecure() {
        if (getParentActivity() != null) goto L5;
        return;
    L5:
        if (getParentActivity().getWindow() == null) goto L13;
        FlagSecureReason r0 = this.flagSecure;
        if (r0 != null) goto L10;
        FlagSecureReason r1 = new FlagSecureReason(getParentActivity().getWindow(), new IosgramHiddenChatsActivity$$ExternalSyntheticLambda2(this));
        this.flagSecure = r1;
        r1.attach();
        return;
    L10:
        r0.invalidate();
        return;
    }

    private /* synthetic */ boolean lambda$syncFlagSecure$0() {
        if (this.closing == false) goto L5;
        return false;
    L5:
        if (hidden().isOpen() == true) goto L7;
        return false;
    L7:
        if (IosgramHiddenChats.isFlagSecureEnabled() == false) goto L13;
        return true;
    L13:
        return false;
    }

    public View createView(Context r6) {
        setHasOwnBackground(true);
        this.simpleActionBar.setBackButtonImage(R$drawable.ic_ab_back);
        this.simpleActionBar.setTitle(IosgramHiddenChatsSetupActivity.title());
        this.simpleActionBar.setActionBarMenuOnItemClick(new AnonymousClass1(this));
        SimpleActionBarMenu r1 = this.simpleActionBar.createMenu();
        r1.addItem(1, R$drawable.msg_add);
        r1.addItem(2, R$drawable.ic_ab_other);
        FrameLayout r2 = new FrameLayout(r6);
        ThemeBind.iosPlainBackground(r2);
        this.fragmentView = r2;
        RecyclerListView r3 = new RecyclerListView(r6);
        this.listView = r3;
        r3.setLayoutManager(new LinearLayoutManager(r6, 1, false));
        this.listView.setVerticalScrollBarEnabled(false);
        RecyclerListView r0 = this.listView;
        Adapter r4 = new Adapter(this, r6);
        this.adapter = r4;
        r0.setAdapter(r4);
        this.listView.setOnItemClickListener(new IosgramHiddenChatsActivity$$ExternalSyntheticLambda9(this));
        this.listView.setOnItemLongClickListener(new IosgramHiddenChatsActivity$$ExternalSyntheticLambda10(this));
        r2.addView(this.listView, LayoutHelper.createFrame(-1, -1.0f));
        reload();
        return this.fragmentView;
    }

    private /* synthetic */ void lambda$createView$1(View r2, int r3) {
        Item r4 = this.adapter.get(r3);
        if (r4 != null) goto L5;
        return;
    L5:
        if (r4.type != 1) goto L9;
        openDialog(r4.dialogId);
        return;
    }

    private /* synthetic */ boolean lambda$createView$4(View r6, int r7) {
        Item r8 = this.adapter.get(r7);
        if (r8 != null) goto L5;
        return false;
    L5:
        if (r8.type != 1) goto L10;
        final long r2 = r8.dialogId;
        ItemOptions.makeOptions(this, r6).add(R$drawable.msg_message, IosgramConfig.t("Открыть", "Open"), new IosgramHiddenChatsActivity$$ExternalSyntheticLambda11(this, r2)).add(R$drawable.msg_unarchive, IosgramConfig.t("Вернуть в список чатов", "Return to Chat List"), new IosgramHiddenChatsActivity$$ExternalSyntheticLambda1(this, r2)).show();
        return true;
    L10:
        return false;
    }

    private /* synthetic */ void lambda$createView$2(long r1) {
        openDialog(r1);
    }

    private /* synthetic */ void lambda$createView$3(long r1) {
        unhide(r1);
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    public void onTransitionAnimationEnd(boolean r2, boolean r3) {
        super.onTransitionAnimationEnd(r2, r3);
        if (r2 == false) goto L9;
        if (r3 == false) goto L6;
        return;
    L6:
        if (this.openedAfterSetupExisting == false) goto L11;
        this.openedAfterSetupExisting = false;
        BulletinFactory.of(this).createSimpleBulletin(R$raw.info, IosgramConfig.t("Эта фраза уже была задана — открыт её набор чатов.", "This phrase was already set — its chats are open.")).show();
        return;
    L11:
        return;
    }

    private void reload() {
        this.dialogIds.clear();
        this.dialogIds.addAll(hidden().getOpenIds());
        final MessagesController r0 = getMessagesController();
        Collections.sort(this.dialogIds, new IosgramHiddenChatsActivity$$ExternalSyntheticLambda6(r0));
        Adapter r3 = this.adapter;
        if (r3 == null) goto L6;
        r3.rebuild();
        return;
    }

    static /* synthetic */ int lambda$reload$5(MessagesController r3, Long r4, Long r5) {
        TLRPC.Dialog r6 = (TLRPC.Dialog) r3.dialogs_dict.get(r4.longValue());
        TLRPC.Dialog r7 = (TLRPC.Dialog) r3.dialogs_dict.get(r5.longValue());
        int r8 = 0;
        if (r6 == null) goto L5;
        int r9 = r6.last_message_date;
    L6:
        if (r7 == null) goto L9;
        r8 = r7.last_message_date;
    L9:
        return Integer.compare(r8, r9);
    L5:
        r9 = 0;
        goto L6
    }

    private void openDialog(long r3) {
        if (DialogObject.isEncryptedDialog(r3) == false) goto L6;
        Bundle r0 = new Bundle();
        r0.putInt("enc_id", DialogObject.getEncryptedChatId(r3));
        presentFragment(new ChatActivity(r0));
        return;
    L6:
        presentFragment(ChatActivity.of(r3));
    }

    private void unhide(long r2) {
        hidden().removeFromOpenSet(r2);
        reload();
        BulletinFactory.of(this).createSimpleBulletin(R$raw.contact_check, IosgramConfig.t("Чат снова в основном списке.", "The chat is back in the main list.")).show();
    }

    private void openPicker() {
        if (this.closing == false) goto L5;
        return;
    L5:
        if (hidden().isOpen() == true) goto L7;
        return;
    L7:
        if (getParentActivity() == null) goto L17;
        showDialog(new IosgramHiddenPickerSheet(getParentActivity(), this.currentAccount, getResourceProvider(), new IosgramHiddenChatsActivity$$ExternalSyntheticLambda7(this)));     // Catch: Throwable -> L10
        return;
    L10:
        th = move-exception;
        FileLog.e(th);
        return;
    }

    private /* synthetic */ void lambda$openPicker$6(ArrayList r5) {
        if (this.closing == false) goto L5;
        return;
    L5:
        if (hidden().isOpen() == false) goto L21;
        int r6 = hidden().addToOpenSet(r5);     // Catch: Throwable -> L15
        reload();
        if (r6 > 0) goto L10;
        return;
    L10:
        if (this.closing == false) goto L12;
        return;
    L12:
        if (getParentActivity() == null) goto L24;
        BulletinFactory.of(this).createSimpleBulletin(R$raw.contact_check, IosgramConfig.t("Скрыто чатов: " + r6 + ". Они пропали из основного списка.", "Chats hidden: " + r6 + ". They left your main list.")).show();
        return;
    L24:
        return;
    L15:
        th = move-exception;
        FileLog.e(th);
        return;
    }

    private void showMoreMenu() {
        SimpleActionBar r0 = this.simpleActionBar.createMenu().getItem(2);
        final boolean r1 = IosgramHiddenChats.isFlagSecureEnabled();
        final boolean r2 = hidden().isOpenSetDecoy();
        if (r0 != null) goto L5;
        r0 = this.simpleActionBar;
    L5:
        ItemOptions.makeOptions(this, r0).addChecked(r1, IosgramConfig.t("Защита от скриншотов", "Block Screenshots"), new IosgramHiddenChatsActivity$$ExternalSyntheticLambda0(this, r1)).addChecked(r2, IosgramConfig.t("Режим «Двойное дно»", "Decoy Vault Mode"), new IosgramHiddenChatsActivity$$ExternalSyntheticLambda3(this, r2)).addGap().add(R$drawable.msg_add, IosgramConfig.t("Ещё одна фраза / сейф", "Add Another Phrase / Vault"), new IosgramHiddenChatsActivity$$ExternalSyntheticLambda4(this)).add(R$drawable.msg_delete, IosgramConfig.t("Удалить фразу", "Delete Phrase"), true, new IosgramHiddenChatsActivity$$ExternalSyntheticLambda5(this)).show();
    }

    private /* synthetic */ void lambda$showMoreMenu$7(boolean r1) {
        IosgramHiddenChats.setFlagSecureEnabled(!r1);
        syncFlagSecure();
    }

    private /* synthetic */ void lambda$showMoreMenu$8(boolean r3) {
        hidden().setOpenSetDecoy(!r3);
        BulletinFactory r2 = BulletinFactory.of(this);
        int r0 = R$raw.contact_check;
        if (r3 == true) goto L5;
        String r4 = IosgramConfig.t("«Двойное дно» включено: чаты остаются и в основном списке", "Decoy mode enabled: chats stay visible in the main list");
    L6:
        r2.createSimpleBulletin(r0, r4).show();
        return;
    L5:
        r4 = IosgramConfig.t("«Двойное дно» выключено: чаты скрыты из основного списка", "Decoy mode disabled: chats hidden from main list");
        goto L6
    }

    private /* synthetic */ void lambda$showMoreMenu$9() {
        presentFragment(new IosgramHiddenChatsSetupActivity());
    }

    private void confirmDelete() {
        AlertDialog.Builder r0 = new AlertDialog.Builder(getContext(), getResourceProvider());
        r0.setTitle(IosgramConfig.t("Удалить фразу?", "Delete Phrase?"));
        r0.setMessage(IosgramConfig.t("Чаты этого набора вернутся в основной список, а фраза перестанет работать.", "The chats of this set return to the main list and the phrase stops working."));
        r0.setPositiveButton(IosgramConfig.t("Удалить", "Delete"), new IosgramHiddenChatsActivity$$ExternalSyntheticLambda8(this));
        r0.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
        AlertDialog r1 = r0.create();
        showDialog(r1);
        View r3 = r1.getButton(-1);
        if ((r3 instanceof TextView) == false) goto L6;
        ((TextView) r3).setTextColor(Theme.getColor(Theme.key_text_RedBold));
        return;
    }

    private /* synthetic */ void lambda$confirmDelete$10(AlertDialog r1, int r2) {
        hidden().deleteOpenSet();
    }

    @Override // org.telegram.ui.iosgram.IosgramHiddenChats.Listener
    public void onHiddenChatsLocked(int r2) {
        if (r2 == this.currentAccount) goto L5;
        return;
    L5:
        if (this.closing == true) goto L9;
        this.closing = true;
        closeModeStack();
        return;
    }

    @Override // org.telegram.ui.iosgram.IosgramHiddenChats.Listener
    public void onHiddenChatsChanged(int r2) {
        if (r2 != this.currentAccount) goto L6;
        reload();
        return;
    }

    private void closeModeStack() {
        INavigationLayout r1 = getParentLayout();     // Catch: Throwable -> L13
        if (r1 == null) goto L7;
        ArrayList r2 = new ArrayList(r1.getFragmentStack());     // Catch: Throwable -> L13
        int r3 = r2.indexOf(this);     // Catch: Throwable -> L13
        if (r3 < 0) goto L19;
        BaseFragment r4 = (BaseFragment) r2.get(r2.size() - 1);     // Catch: Throwable -> L13
        int r5 = r2.size() - 2;     // Catch: Throwable -> L13
    L9:
        if (r5 < r3) goto L11;
        r1.removeFragmentFromStack((BaseFragment) r2.get(r5), true);     // Catch: Throwable -> L13
        r5 = r5 - 1;     // Catch: Throwable -> L13
        goto L9
    L11:
        r4.finishFragment(true);     // Catch: Throwable -> L13
        return;
    L19:
        return;
    L7:
        return;
    L13:
        th = move-exception;
        FileLog.e(th);
        removeSelfFromStack(true);
    }

    public void didReceivedNotification(int r2, int r3, Object... r4) {
        if (r2 != NotificationCenter.dialogsNeedReload) goto L5;
    L23:
        reload();
        return;
    L5:
        if (r2 == NotificationCenter.messagesDeleted) goto L23;
        if (r2 != NotificationCenter.updateInterfaces) goto L22;
        int r5 = 0;
        if (r4.length <= 0) goto L13;
        Object r6 = r4[0];
        if ((r6 instanceof Integer) == false) goto L13;
        int r7 = ((Integer) r6).intValue();
    L15:
        if (this.listView != null) goto L17;
        return;
    L17:
        if (r5 >= this.listView.getChildCount()) goto L29;
        DialogCell r8 = this.listView.getChildAt(r5);
        if ((r8 instanceof DialogCell) == false) goto L21;
        r8.update(r7);
    L21:
        r5 = r5 + 1;
        goto L17
    L29:
        return;
    L13:
        r7 = 0;
        goto L15
    }
}
