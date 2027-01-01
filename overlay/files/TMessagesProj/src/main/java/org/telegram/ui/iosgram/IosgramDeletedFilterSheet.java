package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import org.telegram.tlgen.*;

/**
 * 32a User Req #2: Per-chat include/exclude selector for «Сохранять удалённые».
 * Mode 0: save in all chats EXCEPT selected.
 * Mode 1: save ONLY in selected chats.
 */
public class IosgramDeletedFilterSheet extends IosgramSheet {

    private final int currentAccount;
    private final Runnable onChanged;
    private int mode;
    private final HashSet<Long> selectedIds;
    private final ArrayList<DialogEntry> allDialogs = new ArrayList<>();
    private final LinearLayout rowsContainer;
    private final TextView modeHintView;
    private String query = "";

    private static final class DialogEntry {
        final long dialogId;
        final String title;
        final String searchLower;
        final TLGen_User user;
        final TLGen_Chat chat;

        DialogEntry(long dialogId, String title, TLGen_User user, TLGen_Chat chat) {
            this.dialogId = dialogId;
            this.title = title != null ? title : "";
            this.searchLower = this.title.toLowerCase(Locale.ROOT);
            this.user = user;
            this.chat = chat;
        }
    }

    public IosgramDeletedFilterSheet(Context context, int account, Runnable onChanged) {
        super(context, t("Чаты для сохранения", "Chats to Save"));
        this.currentAccount = account;
        this.onChanged = onChanged;
        this.mode = IosgramDeleted.filterMode(account);
        this.selectedIds = IosgramDeleted.getFilterDialogIds(account);

        loadDialogs();

        final IosgramSegmented segmented = new IosgramSegmented(
            context,
            new String[]{
                t("Все, кроме выбранных", "All Except Selected"),
                t("Только выбранные", "Only Selected")
            },
            mode,
            idx -> {
                mode = idx;
                IosgramDeleted.setFilterMode(currentAccount, mode);
                updateModeHint();
                notifyChanged();
            }
        );
        content.addView(segmented, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36, 16, 4, 16, 6));

        modeHintView = new TextView(context);
        modeHintView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        modeHintView.setTypeface(IosFonts.regular());
        modeHintView.setTextColor(secondaryText());
        modeHintView.setPadding(dp(20), dp(2), dp(20), dp(8));
        content.addView(modeHintView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        updateModeHint();

        final EditText searchField = new EditText(context);
        searchField.setSingleLine(true);
        searchField.setHint(t("Поиск чатов и каналов", "Search chats and channels"));
        searchField.setHintTextColor(secondaryText());
        searchField.setTextColor(textColor());
        searchField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        searchField.setTypeface(IosFonts.regular());
        searchField.setPadding(dp(14), dp(9), dp(14), dp(9));
        final GradientDrawable searchBg = new GradientDrawable();
        searchBg.setColor(cardColor());
        searchBg.setCornerRadius(dp(10));
        searchField.setBackground(searchBg);
        searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                query = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                rebuildRows(context);
            }
        });
        content.addView(searchField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 10));

        final ScrollView scrollView = new ScrollView(context);
        rowsContainer = new LinearLayout(context);
        rowsContainer.setOrientation(LinearLayout.VERTICAL);
        final GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(cardColor());
        cardBg.setCornerRadius(dp(12));
        rowsContainer.setBackground(cardBg);
        scrollView.addView(rowsContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 16, 0, 16, 8));
        final int maxH = (int) (AndroidUtilities.displaySize.y * 0.48f);
        content.addView(scrollView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, maxH));

        final TextView clearBtn = new TextView(context);
        clearBtn.setText(t("Очистить выбранные чаты", "Clear Selected Chats"));
        clearBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        clearBtn.setTypeface(IosFonts.regular());
        clearBtn.setTextColor(IosColors.accent());
        clearBtn.setGravity(Gravity.CENTER);
        clearBtn.setPadding(dp(16), dp(12), dp(16), dp(16));
        clearBtn.setOnClickListener(v -> {
            selectedIds.clear();
            IosgramDeleted.setFilterDialogIds(currentAccount, selectedIds);
            rebuildRows(context);
            notifyChanged();
        });
        content.addView(clearBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        rebuildRows(context);
    }

    private void updateModeHint() {
        if (mode == IosgramDeleted.MODE_ALL_EXCEPT) {
            modeHintView.setText(t(
                "Отметьте чаты и каналы, в которых НЕ нужно сохранять удалённые сообщения.",
                "Select chats and channels where deleted messages should NOT be saved."));
        } else {
            modeHintView.setText(t(
                "Удалённые сообщения будут сохраняться ТОЛЬКО в отмеченных ниже чатах.",
                "Deleted messages will be saved ONLY in the chats selected below."));
        }
    }

    private void loadDialogs() {
        allDialogs.clear();
        final MessagesController mc = MessagesController.getInstance(currentAccount);
        final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
        final HashSet<Long> seen = new HashSet<>();
        final ArrayList<TLGen_Dialog> dialogs = mc.getAllDialogs();
        for (int i = 0; i < dialogs.size(); i++) {
            final TLGen_Dialog d = dialogs.get(i);
            if (d == null || d.id == 0 || d.id == selfId || DialogObject.isFolderDialogId(d.id)) {
                continue;
            }
            if (IosgramHiddenChats.isHidden(currentAccount, d.id)) {
                continue;
            }
            if (!seen.add(d.id)) {
                continue;
            }
            addDialogEntry(mc, d.id);
        }
        // Also ensure any previously selected dialogId is visible at the top even if archived/old
        for (Long did : selectedIds) {
            if (did != null && did != 0 && seen.add(did) && !IosgramHiddenChats.isHidden(currentAccount, did)) {
                addDialogEntry(mc, did);
            }
        }
    }

    private void addDialogEntry(MessagesController mc, long did) {
        if (DialogObject.isUserDialog(did)) {
            final TLGen_User u = mc.getUser(did);
            if (u == null) return;
            final String name = ContactsController.formatName(u.first_name, u.last_name);
            allDialogs.add(new DialogEntry(did, TextUtils.isEmpty(name) ? ("ID " + did) : name, u, null));
        } else if (DialogObject.isChatDialog(did)) {
            final TLGen_Chat c = mc.getChat(-did);
            if (c == null) return;
            allDialogs.add(new DialogEntry(did, TextUtils.isEmpty(c.title) ? ("Chat " + (-did)) : c.title, null, c));
        }
    }

    private void rebuildRows(Context context) {
        rowsContainer.removeAllViews();
        int shown = 0;
        for (int i = 0; i < allDialogs.size(); i++) {
            final DialogEntry entry = allDialogs.get(i);
            if (!query.isEmpty() && !entry.searchLower.contains(query)) {
                continue;
            }
            if (shown > 0) {
                final View div = new View(context);
                div.setBackgroundColor(dark() ? 0xFF38383A : 0xFFC6C6C8);
                rowsContainer.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 60, 0, 0, 0));
            }
            rowsContainer.addView(buildRow(context, entry), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52));
            shown++;
            if (shown >= 250) break;
        }
        if (shown == 0) {
            final TextView empty = new TextView(context);
            empty.setText(t("Ничего не найдено", "Nothing found"));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            empty.setTypeface(IosFonts.regular());
            empty.setTextColor(secondaryText());
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(22), dp(16), dp(22));
            rowsContainer.addView(empty, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }
    }

    private View buildRow(Context context, DialogEntry entry) {
        final FrameLayout row = new FrameLayout(context);
        row.setPadding(dp(14), 0, dp(14), 0);

        final BackupImageView avatarView = new BackupImageView(context);
        avatarView.setRoundRadius(dp(18));
        final AvatarDrawable avatarDrawable = new AvatarDrawable();
        if (entry.user != null) {
            avatarDrawable.setInfo(currentAccount, entry.user);
            avatarView.setForUserOrChat(entry.user, avatarDrawable);
        } else if (entry.chat != null) {
            avatarDrawable.setInfo(currentAccount, entry.chat);
            avatarView.setForUserOrChat(entry.chat, avatarDrawable);
        }
        row.addView(avatarView, LayoutHelper.createFrame(36, 36, Gravity.LEFT | Gravity.CENTER_VERTICAL));

        final TextView titleView = new TextView(context);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        titleView.setTypeface(IosFonts.regular());
        titleView.setTextColor(textColor());
        titleView.setText(entry.title);
        row.addView(titleView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 48, 0, 34, 0));

        final ImageView checkView = new ImageView(context);
        checkView.setImageResource(R.drawable.msg_check_s);
        checkView.setColorFilter(IosColors.accent());
        checkView.setVisibility(selectedIds.contains(entry.dialogId) ? View.VISIBLE : View.INVISIBLE);
        row.addView(checkView, LayoutHelper.createFrame(22, 22, Gravity.RIGHT | Gravity.CENTER_VERTICAL));

        row.setOnClickListener(v -> {
            if (!selectedIds.remove(entry.dialogId)) {
                selectedIds.add(entry.dialogId);
            }
            checkView.setVisibility(selectedIds.contains(entry.dialogId) ? View.VISIBLE : View.INVISIBLE);
            IosgramDeleted.setFilterDialogIds(currentAccount, selectedIds);
            notifyChanged();
        });
        return row;
    }

    private void notifyChanged() {
        if (onChanged != null) {
            onChanged.run();
        }
    }
}
