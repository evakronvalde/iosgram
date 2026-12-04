package org.telegram.ui.iosgram;

import android.content.Context;
import android.view.View;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Cells.CheckBoxCell;
import org.telegram.ui.Cells.EditTextCell;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramDeletedFilterActivity extends UniversalFragment {
    private static final int ID_CHAT_BASE = 10000;
    private static final int ID_CLEAR_SELECTION = 3;
    private static final int ID_MODE_EXCEPT = 1;
    private static final int ID_MODE_ONLY = 2;
    private static final int ID_SEARCH_FIELD = 4;
    private final ArrayList<DialogEntry> allDialogs;
    private int mode;
    private final Runnable onChanged;
    private String query;
    private EditTextCell searchCell;
    private HashSet<Long> selectedIds;

    private static final class DialogEntry {
        final long dialogId;
        final TLObject peer;
        final String searchLower;

        DialogEntry(long r1, TLObject r3, String r4, String r5) {
            this.dialogId = r1;
            this.peer = r3;
            if (r4 != null) goto L5;
            r4 = "";
        L5:
            if (r5 != null) goto L7;
            r5 = "";
        L7:
            this.searchLower = (r4 + " " + r5).toLowerCase(Locale.ROOT);
        }
    }

    /* JADX INFO: renamed from: -$$Nest$fgetquery, reason: not valid java name */
    static /* bridge */ /* synthetic */ String m3729$$Nest$fgetquery(IosgramDeletedFilterActivity r0) {
        return r0.query;
    }

    /* JADX INFO: renamed from: -$$Nest$fputquery, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3730$$Nest$fputquery(IosgramDeletedFilterActivity r0, String r1) {
        r0.query = r1;
    }

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    protected boolean onLongClick(UItem r1, View r2, int r3, float r4, float r5) {
        return false;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    public IosgramDeletedFilterActivity() {
        this(null);
    }

    public IosgramDeletedFilterActivity(Runnable r2) {
        this.selectedIds = new HashSet();
        this.allDialogs = new ArrayList();
        this.query = "";
        this.onChanged = r2;
    }

    public static String title() {
        return IosgramConfig.t("Чаты для сохранения", "Chats to Save");
    }

    protected CharSequence getTitle() {
        return title();
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    public boolean onFragmentCreate() {
        this.mode = IosgramDeleted.filterMode(this.currentAccount);
        this.selectedIds = IosgramDeleted.getFilterDialogIds(this.currentAccount);
        loadDialogs();
        return super.onFragmentCreate();
    }

    public View createView(Context r9) {
        setHasOwnBackground(true);
        EditTextCell r1 = new EditTextCell(r9, IosgramConfig.t("Поиск чатов и каналов", "Search chats and channels"), false, false, -1, getResourceProvider());
        this.searchCell = r1;
        r1.editText.setInputType(524289);
        IosFonts.textViewSetTypeface(this.searchCell.editText, IosFonts.regular());
        this.searchCell.editText.addTextChangedListener(new AnonymousClass1(this));
        this.fragmentView = super.createView(r9);
        this.listView.setSections();
        this.listView.setSectionsDrawBackground(true);
        return this.fragmentView;
    }

    private void loadDialogs() {
        this.allDialogs.clear();
        MessagesController r0 = MessagesController.getInstance(this.currentAccount);
        long r1 = UserConfig.getInstance(this.currentAccount).getClientUserId();
        HashSet r3 = new HashSet();
        Iterator r4 = r0.getAllDialogs().iterator();
    L4:
        if (r4.hasNext() == false) goto L27;
        TLRPC.Dialog r5 = (TLRPC.Dialog) r4.next();
        if (r5 == null) goto L4;
        long r7 = r5.id;
        if (r7 == 0) goto L4;
        if (r7 == r1) goto L4;
        if (DialogObject.isEncryptedDialog(r7) == true) goto L4;
        if (r3.contains(Long.valueOf(r7)) == true) goto L4;
        if (IosgramHiddenChats.isHidden(this.currentAccount, r7) == true) goto L4;
        r3.add(Long.valueOf(r7));
        if (DialogObject.isUserDialog(r7) == true) goto L19;
        if (DialogObject.isChatDialog(r7) == false) goto L4;
        TLRPC.Chat r9 = r0.getChat(Long.valueOf(-r7));
        if (r9 == null) goto L4;
        this.allDialogs.add(new DialogEntry(r7, r9, r9.title, r9.username));
        goto L4
    L19:
        TLRPC.User r10 = r0.getUser(Long.valueOf(r7));
        if (r10 == null) goto L4;
        String r11 = ContactsController.formatName(r10.first_name, r10.last_name);
        this.allDialogs.add(new DialogEntry(r7, r10, r11, r10.username));
        goto L4
    }

    protected void fillItems(ArrayList<UItem> r8, UniversalAdapter r9) {
        r8.add(UItem.asHeader(IosgramConfig.t("Режим сохранения", "Save Mode")));
        boolean r0 = true;
        UItem r10 = UItem.asRadio(1, IosgramConfig.t("Все чаты, кроме выбранных", "All Chats Except Selected"));
        int r2 = 0;
        if (this.mode != 0) goto L5;
        boolean r1 = true;
    L6:
        r8.add(r10.setChecked(r1));
        UItem r11 = UItem.asRadio(2, IosgramConfig.t("Только выбранные чаты", "Only Selected Chats"));
        if (this.mode == 1) goto L9;
        r0 = false;
    L9:
        r8.add(r11.setChecked(r0));
        if (this.selectedIds.isEmpty() == true) goto L13;
        r8.add(UItem.asButton(3, R$drawable.msg_delete, IosgramConfig.t("Очистить выбор (" + this.selectedIds.size() + ")", "Clear Selection (" + this.selectedIds.size() + ")")).red());
    L13:
        if (this.mode != 0) goto L15;
        String r12 = IosgramConfig.t("Отмеченные ниже чаты и каналы будут пропускаться — удалённые сообщения в них сохраняться не будут.", "Checked chats and channels below are excluded — deleted messages in them will not be saved.");
    L16:
        r8.add(UItem.asShadow(r12));
        if (this.searchCell == null) goto L19;
        r8.add(UItem.asHeader(IosgramConfig.t("Чаты и каналы", "Chats & Channels")));
        r8.add(UItem.asCustom(4, this.searchCell));
        r8.add(UItem.asShadow(null));
    L19:
        int r13 = 0;
    L21:
        if (r2 >= this.allDialogs.size()) goto L28;
        DialogEntry r3 = this.allDialogs.get(r2);
        if (this.query.isEmpty() == false) goto L25;
    L26:
        r8.add(UItem.asUserCheckbox(r2 + 10000, r3.peer).setChecked(this.selectedIds.contains(Long.valueOf(r3.dialogId))));
        r13 = r13 + 1;
    L27:
        r2 = r2 + 1;
        goto L21
    L25:
        if (r3.searchLower.contains(this.query) == false) goto L27;
    L28:
        if (r13 != 0) goto L31;
        r8.add(UItem.asShadow(IosgramConfig.t("Чаты не найдены.", "No matching chats found.")));
        return;
    L31:
        r8.add(UItem.asShadow(null));
        return;
    L15:
        r12 = IosgramConfig.t("Удалённые сообщения будут сохраняться только в отмеченных ниже чатах и каналах.", "Deleted messages will be saved only in the chats and channels checked below.");
        goto L16
    L5:
        r1 = false;
        goto L6
    }

    protected void onClick(UItem r3, View r4, int r5, float r6, float r7) {
        if (r3 != null) goto L4;
        return;
    L4:
        if (r3.id == 1) goto L29;
        if (r3.id == 2) goto L29;
        if (r3.id != 3) goto L16;
        this.selectedIds.clear();
        IosgramDeleted.setFilterDialogIds(this.currentAccount, this.selectedIds);
        notifyChanged();
        if (this.listView != null) goto L12;
        return;
    L12:
        if (this.listView.adapter == null) goto L42;
        this.listView.adapter.update(true);
        return;
    L42:
        return;
    L16:
        if (r3.id >= 10000) goto L18;
        return;
    L18:
        if (r3.id >= (this.allDialogs.size() + 10000)) goto L44;
        DialogEntry r8 = this.allDialogs.get(r3.id - 10000);
        IosgramDeleted.toggleDialogInFilterSet(this.currentAccount, r8.dialogId);
        HashSet<Long> r9 = IosgramDeleted.getFilterDialogIds(this.currentAccount);
        this.selectedIds = r9;
        boolean r10 = r9.contains(Long.valueOf(r8.dialogId));
        if ((r4 instanceof CheckBoxCell) == false) goto L22;
        ((CheckBoxCell) r4).setChecked(r10, true);
    L22:
        notifyChanged();
        if (this.listView != null) goto L25;
        return;
    L25:
        if (this.listView.adapter == null) goto L46;
        this.listView.adapter.update(true);
        return;
    L46:
        return;
    L44:
        return;
    L29:
        if (r3.id != 2) goto L31;
        int r11 = 1;
    L33:
        if (this.mode == r11) goto L47;
        this.mode = r11;
        IosgramDeleted.setFilterMode(this.currentAccount, this.mode);
        notifyChanged();
        if (this.listView != null) goto L37;
        return;
    L37:
        if (this.listView.adapter == null) goto L49;
        this.listView.adapter.update(true);
        return;
    L49:
        return;
    L47:
        return;
    L31:
        r11 = 0;
        goto L33
    }

    private void notifyChanged() {
        Runnable r0 = this.onChanged;
        if (r0 == null) goto L6;
        r0.run();
        return;
    }
}
