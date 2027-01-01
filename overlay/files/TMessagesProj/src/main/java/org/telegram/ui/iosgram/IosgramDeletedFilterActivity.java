package org.telegram.ui.iosgram;

import android.content.Context;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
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
import org.telegram.tlgen.*;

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

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    protected boolean onLongClick(UItem uItem, View view, int i, float f, float f2) {
        return false;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    private static final class DialogEntry {
        final long dialogId;
        final TLObject peer;
        final String searchLower;

        DialogEntry(long j, TLObject tLObject, String str, String str2) {
            this.dialogId = j;
            this.peer = tLObject;
            this.searchLower = ((str == null ? "" : str) + " " + (str2 == null ? "" : str2)).toLowerCase(Locale.ROOT);
        }
    }

    public IosgramDeletedFilterActivity() {
        this(null);
    }

    public IosgramDeletedFilterActivity(Runnable runnable) {
        this.selectedIds = new HashSet<>();
        this.allDialogs = new ArrayList<>();
        this.query = "";
        this.onChanged = runnable;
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

    public View createView(Context context) {
        setHasOwnBackground(true);
        EditTextCell editTextCell = new EditTextCell(context, IosgramConfig.t("Поиск чатов и каналов", "Search chats and channels"), false, false, -1, getResourceProvider());
        this.searchCell = editTextCell;
        editTextCell.editText.setInputType(524289);
        IosFonts.textViewSetTypeface(this.searchCell.editText, IosFonts.regular());
        this.searchCell.editText.addTextChangedListener(new TextWatcher() { // from class: org.telegram.ui.iosgram.IosgramDeletedFilterActivity.1
            @Override // android.text.TextWatcher
            public void beforeTextChanged(CharSequence charSequence, int i, int i2, int i3) {
            }

            @Override // android.text.TextWatcher
            public void onTextChanged(CharSequence charSequence, int i, int i2, int i3) {
            }

            @Override // android.text.TextWatcher
            public void afterTextChanged(Editable editable) {
                String lowerCase = editable != null ? editable.toString().trim().toLowerCase(Locale.ROOT) : "";
                if (TextUtils.equals(IosgramDeletedFilterActivity.this.query, lowerCase)) {
                    return;
                }
                IosgramDeletedFilterActivity.this.query = lowerCase;
                if (IosgramDeletedFilterActivity.this.listView == null || IosgramDeletedFilterActivity.this.listView.adapter == null) {
                    return;
                }
                IosgramDeletedFilterActivity.this.listView.adapter.update(true);
            }
        });
        this.fragmentView = super.createView(context);
        this.listView.setSections();
        this.listView.setSectionsDrawBackground(true);
        return this.fragmentView;
    }

    private void loadDialogs() {
        TLGen_Chat chat;
        this.allDialogs.clear();
        MessagesController messagesController = MessagesController.getInstance(this.currentAccount);
        long clientUserId = UserConfig.getInstance(this.currentAccount).getClientUserId();
        HashSet hashSet = new HashSet();
        for (TLGen_Dialog dialog : messagesController.getAllDialogs()) {
            if (dialog != null) {
                long j = dialog.id;
                if (j != 0 && j != clientUserId && !DialogObject.isEncryptedDialog(j) && !hashSet.contains(Long.valueOf(j)) && !IosgramHiddenChats.isHidden(this.currentAccount, j)) {
                    hashSet.add(Long.valueOf(j));
                    if (DialogObject.isUserDialog(j)) {
                        TLGen_User user = messagesController.getUser(Long.valueOf(j));
                        if (user != null) {
                            this.allDialogs.add(new DialogEntry(j, user, ContactsController.formatName(user.first_name, user.last_name), user.username));
                        }
                    } else if (DialogObject.isChatDialog(j) && (chat = messagesController.getChat(Long.valueOf(-j))) != null) {
                        this.allDialogs.add(new DialogEntry(j, chat, chat.title, chat.username));
                    }
                }
            }
        }
    }

    protected void fillItems(ArrayList<UItem> arrayList, UniversalAdapter universalAdapter) {
        String strT;
        arrayList.add(UItem.asHeader(IosgramConfig.t("Режим сохранения", "Save Mode")));
        arrayList.add(UItem.asRadio(1, IosgramConfig.t("Все чаты, кроме выбранных", "All Chats Except Selected")).setChecked(this.mode == 0));
        arrayList.add(UItem.asRadio(2, IosgramConfig.t("Только выбранные чаты", "Only Selected Chats")).setChecked(this.mode == 1));
        if (!this.selectedIds.isEmpty()) {
            arrayList.add(UItem.asButton(3, R.drawable.msg_delete, IosgramConfig.t("Очистить выбор (" + this.selectedIds.size() + ")", "Clear Selection (" + this.selectedIds.size() + ")")).red());
        }
        if (this.mode == 0) {
            strT = IosgramConfig.t("Отмеченные ниже чаты и каналы будут пропускаться — удалённые сообщения в них сохраняться не будут.", "Checked chats and channels below are excluded — deleted messages in them will not be saved.");
        } else {
            strT = IosgramConfig.t("Удалённые сообщения будут сохраняться только в отмеченных ниже чатах и каналах.", "Deleted messages will be saved only in the chats and channels checked below.");
        }
        arrayList.add(UItem.asShadow(strT));
        if (this.searchCell != null) {
            arrayList.add(UItem.asHeader(IosgramConfig.t("Чаты и каналы", "Chats & Channels")));
            arrayList.add(UItem.asCustom(4, this.searchCell));
            arrayList.add(UItem.asShadow((CharSequence) null));
        }
        int i = 0;
        for (int i2 = 0; i2 < this.allDialogs.size(); i2++) {
            DialogEntry dialogEntry = this.allDialogs.get(i2);
            if (this.query.isEmpty() || dialogEntry.searchLower.contains(this.query)) {
                arrayList.add(UItem.asUserCheckbox(i2 + ID_CHAT_BASE, dialogEntry.peer).setChecked(this.selectedIds.contains(Long.valueOf(dialogEntry.dialogId))));
                i++;
            }
        }
        if (i == 0) {
            arrayList.add(UItem.asShadow(IosgramConfig.t("Чаты не найдены.", "No matching chats found.")));
        } else {
            arrayList.add(UItem.asShadow((CharSequence) null));
        }
    }

    protected void onClick(UItem uItem, View view, int i, float f, float f2) {
        if (uItem != null) {
            if (uItem.id == 1 || uItem.id == 2) {
                int i2 = uItem.id == 2 ? 1 : 0;
                if (this.mode != i2) {
                    this.mode = i2;
                    IosgramDeleted.setFilterMode(this.currentAccount, this.mode);
                    notifyChanged();
                    if (this.listView == null || this.listView.adapter == null) {
                        return;
                    }
                    this.listView.adapter.update(true);
                    return;
                }
                return;
            }
            if (uItem.id == 3) {
                this.selectedIds.clear();
                IosgramDeleted.setFilterDialogIds(this.currentAccount, this.selectedIds);
                notifyChanged();
                if (this.listView == null || this.listView.adapter == null) {
                    return;
                }
                this.listView.adapter.update(true);
                return;
            }
            if (uItem.id < ID_CHAT_BASE || uItem.id >= this.allDialogs.size() + ID_CHAT_BASE) {
                return;
            }
            DialogEntry dialogEntry = this.allDialogs.get(uItem.id - ID_CHAT_BASE);
            IosgramDeleted.toggleDialogInFilterSet(this.currentAccount, dialogEntry.dialogId);
            HashSet<Long> filterDialogIds = IosgramDeleted.getFilterDialogIds(this.currentAccount);
            this.selectedIds = filterDialogIds;
            boolean zContains = filterDialogIds.contains(Long.valueOf(dialogEntry.dialogId));
            if (view instanceof CheckBoxCell) {
                ((CheckBoxCell) view).setChecked(zContains, true);
            }
            notifyChanged();
            if (this.listView == null || this.listView.adapter == null) {
                return;
            }
            this.listView.adapter.update(true);
        }
    }

    private void notifyChanged() {
        Runnable runnable = this.onChanged;
        if (runnable != null) {
            runnable.run();
        }
    }
}
