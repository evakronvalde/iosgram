package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramDeletedFilterSheet extends IosgramSheet {
    private final ArrayList<DialogEntry> allDialogs;
    private final int currentAccount;
    private int mode;
    private final TextView modeHintView;
    private final Runnable onChanged;
    private String query;
    private final LinearLayout rowsContainer;
    private final HashSet<Long> selectedIds;

    private static final class DialogEntry {
        final TLRPC.Chat chat;
        final long dialogId;
        final String searchLower;
        final String title;
        final TLRPC.User user;

        DialogEntry(long r1, String r3, TLRPC.User r4, TLRPC.Chat r5) {
            this.dialogId = r1;
            if (r3 != null) goto L5;
            r3 = "";
        L5:
            this.title = r3;
            this.searchLower = r3.toLowerCase(Locale.ROOT);
            this.user = r4;
            this.chat = r5;
        }
    }

    public static /* synthetic */ void $r8$lambda$iSPW1vASvH1524RWry8_Uceqr0Y(IosgramDeletedFilterSheet r0, DialogEntry r1, ImageView r2, View r3) {
        r0.lambda$buildRow$2(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$mkiVPfHJ9mLMk8fWxrfX1PTnm1E(IosgramDeletedFilterSheet r0, Integer r1) {
        r0.lambda$new$0(r1);
    }

    public static /* synthetic */ void $r8$lambda$s7_xzA5911F2GvEPQXa1RGbi0rE(IosgramDeletedFilterSheet r0, Context r1, View r2) {
        r0.lambda$new$1(r1, r2);
    }

    /* JADX INFO: renamed from: -$$Nest$fputquery, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3731$$Nest$fputquery(IosgramDeletedFilterSheet r0, String r1) {
        r0.query = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$mrebuildRows, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3732$$Nest$mrebuildRows(IosgramDeletedFilterSheet r0, Context r1) {
        r0.rebuildRows(r1);
    }

    public IosgramDeletedFilterSheet(final Context r19, int r20, Runnable r21) {
        super(r19, IosgramConfig.t("Чаты для сохранения", "Chats to Save"));
        this.allDialogs = new ArrayList();
        this.query = "";
        this.currentAccount = r20;
        this.onChanged = r21;
        this.mode = IosgramDeleted.filterMode(r20);
        this.selectedIds = IosgramDeleted.getFilterDialogIds(r20);
        loadDialogs();
        this.content.addView(new IosgramSegmented(r19, new String[]{IosgramConfig.t("Все, кроме выбранных", "All Except Selected"), IosgramConfig.t("Только выбранные", "Only Selected")}, this.mode, new IosgramDeletedFilterSheet$$ExternalSyntheticLambda0(this)), LayoutHelper.createLinear(-1, 36, 16.0f, 4.0f, 16.0f, 6.0f));
        TextView r2 = new TextView(r19);
        this.modeHintView = r2;
        IosFonts.textViewSetTextSize(r2, 1, 13.0f);
        IosFonts.textViewSetTypeface(r2, IosFonts.regular());
        r2.setTextColor(secondaryText());
        r2.setPadding(AndroidUtilities.dp(20.0f), AndroidUtilities.dp(2.0f), AndroidUtilities.dp(20.0f), AndroidUtilities.dp(8.0f));
        this.content.addView(r2, LayoutHelper.createLinear(-1, -2));
        updateModeHint();
        EditText r3 = new EditText(r19);
        r3.setSingleLine(true);
        r3.setHint(IosgramConfig.t("Поиск чатов и каналов", "Search chats and channels"));
        r3.setHintTextColor(secondaryText());
        r3.setTextColor(textColor());
        IosFonts.textViewSetTextSize(r3, 1, 16.0f);
        IosFonts.textViewSetTypeface(r3, IosFonts.regular());
        r3.setPadding(AndroidUtilities.dp(14.0f), AndroidUtilities.dp(9.0f), AndroidUtilities.dp(14.0f), AndroidUtilities.dp(9.0f));
        GradientDrawable r7 = new GradientDrawable();
        r7.setColor(cardColor());
        r7.setCornerRadius(AndroidUtilities.dp(10.0f));
        r3.setBackground(r7);
        r3.addTextChangedListener(new AnonymousClass1(this, r19));
        this.content.addView(r3, LayoutHelper.createLinear(-1, -2, 16.0f, 0.0f, 16.0f, 10.0f));
        ScrollView r4 = new ScrollView(r19);
        LinearLayout r8 = new LinearLayout(r19);
        this.rowsContainer = r8;
        r8.setOrientation(1);
        GradientDrawable r9 = new GradientDrawable();
        r9.setColor(cardColor());
        r9.setCornerRadius(AndroidUtilities.dp(12.0f));
        r8.setBackground(r9);
        r4.addView(r8, LayoutHelper.createFrame(-1, -2.0f, 48, 16.0f, 0.0f, 16.0f, 8.0f));
        this.content.addView(r4, LayoutHelper.createLinear(-1, (int) (AndroidUtilities.displaySize.y * 0.48f)));
        TextView r5 = new TextView(r19);
        r5.setText(IosgramConfig.t("Очистить выбранные чаты", "Clear Selected Chats"));
        IosFonts.textViewSetTextSize(r5, 1, 15.0f);
        IosFonts.textViewSetTypeface(r5, IosFonts.regular());
        r5.setTextColor(IosColors.accent());
        r5.setGravity(17);
        r5.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f));
        r5.setOnClickListener(new IosgramDeletedFilterSheet$$ExternalSyntheticLambda1(this, r19));
        this.content.addView(r5, LayoutHelper.createLinear(-1, -2));
        rebuildRows(r19);
    }

    private /* synthetic */ void lambda$new$0(Integer r2) {
        int r3 = r2.intValue();
        this.mode = r3;
        IosgramDeleted.setFilterMode(this.currentAccount, r3);
        updateModeHint();
        notifyChanged();
    }

    private /* synthetic */ void lambda$new$1(Context r2, View r3) {
        this.selectedIds.clear();
        IosgramDeleted.setFilterDialogIds(this.currentAccount, this.selectedIds);
        rebuildRows(r2);
        notifyChanged();
    }

    private void updateModeHint() {
        int r0 = this.mode;
        TextView r2 = this.modeHintView;
        if (r0 != 0) goto L6;
        r2.setText(IosgramConfig.t("Отметьте чаты и каналы, в которых НЕ нужно сохранять удалённые сообщения.", "Select chats and channels where deleted messages should NOT be saved."));
        return;
    L6:
        r2.setText(IosgramConfig.t("Удалённые сообщения будут сохраняться ТОЛЬКО в отмеченных ниже чатах.", "Deleted messages will be saved ONLY in the chats selected below."));
    }

    private void loadDialogs() {
        this.allDialogs.clear();
        MessagesController r0 = MessagesController.getInstance(this.currentAccount);
        long r1 = UserConfig.getInstance(this.currentAccount).getClientUserId();
        HashSet r3 = new HashSet();
        ArrayList r4 = r0.getAllDialogs();
        int r5 = 0;
    L4:
        if (r5 >= r4.size()) goto L19;
        TLRPC.Dialog r6 = (TLRPC.Dialog) r4.get(r5);
        if (r6 == null) goto L18;
        if (r6.id == 0) goto L18;
        if (r6.id == r1) goto L18;
        if (DialogObject.isFolderDialogId(r6.id) == true) goto L18;
        if (IosgramHiddenChats.isHidden(this.currentAccount, r6.id) == true) goto L18;
        if (r3.add(Long.valueOf(r6.id)) == false) goto L18;
        addDialogEntry(r0, r6.id);
    L18:
        r5 = r5 + 1;
        goto L4
    L19:
        Iterator<Long> r2 = this.selectedIds.iterator();
    L21:
        if (r2.hasNext() == false) goto L31;
        Long r7 = r2.next();
        if (r7 == null) goto L21;
        if (r7.longValue() == 0) goto L21;
        if (r3.add(r7) == false) goto L21;
        if (IosgramHiddenChats.isHidden(this.currentAccount, r7.longValue()) == true) goto L21;
        addDialogEntry(r0, r7.longValue());
        goto L21
    }

    private void addDialogEntry(MessagesController r9, long r10) {
        if (DialogObject.isUserDialog(r10) == false) goto L12;
        TLRPC.User r5 = r9.getUser(Long.valueOf(r10));
        if (r5 == null) goto L21;
        String r11 = ContactsController.formatName(r5.first_name, r5.last_name);
        ArrayList<DialogEntry> r8 = this.allDialogs;
        if (TextUtils.isEmpty(r11) == false) goto L9;
        r11 = "ID " + r10;
    L9:
        r8.add(new DialogEntry(r10, r11, r5, null));
        return;
    L21:
        return;
    L12:
        if (DialogObject.isChatDialog(r10) == false) goto L22;
        long r12 = -r10;
        TLRPC.Chat r7 = r9.getChat(Long.valueOf(r12));
        if (r7 == null) goto L23;
        ArrayList<DialogEntry> r13 = this.allDialogs;
        if (TextUtils.isEmpty(r7.title) == false) goto L18;
        String r14 = "Chat " + r12;
    L19:
        r13.add(new DialogEntry(r10, r14, null, r7));
        return;
    L18:
        r14 = r7.title;
        goto L19
    L23:
        return;
    }

    private void rebuildRows(Context r13) {
        this.rowsContainer.removeAllViews();
        int r0 = 0;
        int r1 = 0;
    L4:
        if (r0 >= this.allDialogs.size()) goto L18;
        DialogEntry r2 = this.allDialogs.get(r0);
        if (this.query.isEmpty() == false) goto L8;
    L9:
        if (r1 <= 0) goto L15;
        View r4 = new View(r13);
        if (dark() == false) goto L13;
        int r5 = -13092806;
    L14:
        r4.setBackgroundColor(r5);
        this.rowsContainer.addView(r4, LayoutHelper.createLinear(-1, 1, 60.0f, 0.0f, 0.0f, 0.0f));
        goto L15
    L13:
        r5 = -3750200;
    L15:
        this.rowsContainer.addView(buildRow(r13, r2), LayoutHelper.createLinear(-1, 52));
        r1 = r1 + 1;
        if (r1 >= 250) goto L18;
    L17:
        r0 = r0 + 1;
        goto L4
    L8:
        if (r2.searchLower.contains(this.query) == false) goto L17;
    L18:
        if (r1 != 0) goto L25;
        TextView r3 = new TextView(r13);
        r3.setText(IosgramConfig.t("Ничего не найдено", "Nothing found"));
        IosFonts.textViewSetTextSize(r3, 1, 15.0f);
        IosFonts.textViewSetTypeface(r3, IosFonts.regular());
        r3.setTextColor(secondaryText());
        r3.setGravity(17);
        r3.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(22.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(22.0f));
        this.rowsContainer.addView(r3, LayoutHelper.createLinear(-1, -2));
        return;
    }

    private View buildRow(Context r12, final DialogEntry r13) {
        FrameLayout r0 = new FrameLayout(r12);
        int r3 = 0;
        r0.setPadding(AndroidUtilities.dp(14.0f), 0, AndroidUtilities.dp(14.0f), 0);
        View r1 = new BackupImageView(r12);
        r1.setRoundRadius(AndroidUtilities.dp(18.0f));
        AvatarDrawable r2 = new AvatarDrawable();
        if (r13.user == null) goto L6;
        r2.setInfo(this.currentAccount, r13.user);
        r1.setForUserOrChat(r13.user, r2);
    L8:
        r0.addView(r1, LayoutHelper.createFrame(36, 36, 19));
        TextView r4 = new TextView(r12);
        r4.setSingleLine(true);
        r4.setEllipsize(TextUtils.TruncateAt.END);
        IosFonts.textViewSetTextSize(r4, 1, 16.0f);
        IosFonts.textViewSetTypeface(r4, IosFonts.regular());
        r4.setTextColor(textColor());
        r4.setText(r13.title);
        r0.addView(r4, LayoutHelper.createFrame(-1, -2.0f, 19, 48.0f, 0.0f, 34.0f, 0.0f));
        final ImageView r5 = new ImageView(r12);
        r5.setImageResource(R$drawable.msg_check_s);
        r5.setColorFilter(IosColors.accent());
        if (this.selectedIds.contains(Long.valueOf(r13.dialogId)) == true) goto L11;
        r3 = 4;
    L11:
        r5.setVisibility(r3);
        r0.addView(r5, LayoutHelper.createFrame(22, 22, 21));
        r0.setOnClickListener(new IosgramDeletedFilterSheet$$ExternalSyntheticLambda2(this, r13, r5));
        return r0;
    L6:
        if (r13.chat == null) goto L8;
        r2.setInfo(this.currentAccount, r13.chat);
        r1.setForUserOrChat(r13.chat, r2);
        goto L8
    }

    private /* synthetic */ void lambda$buildRow$2(DialogEntry r3, ImageView r4, View r5) {
        if (this.selectedIds.remove(Long.valueOf(r3.dialogId)) == true) goto L6;
        this.selectedIds.add(Long.valueOf(r3.dialogId));
    L6:
        if (this.selectedIds.contains(Long.valueOf(r3.dialogId)) == false) goto L8;
        int r6 = 0;
    L9:
        r4.setVisibility(r6);
        IosgramDeleted.setFilterDialogIds(this.currentAccount, this.selectedIds);
        notifyChanged();
        return;
    L8:
        r6 = 4;
        goto L9
    }

    private void notifyChanged() {
        Runnable r0 = this.onChanged;
        if (r0 == null) goto L6;
        r0.run();
        return;
    }
}
