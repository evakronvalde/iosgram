package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.INavigationLayout;
import org.telegram.ui.ActionBar.SimpleActionBarMenu;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.DialogCell;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.UsersSelectActivity;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.telegram.tlgen.*;

/**
 * F2.4/F2.5: the open hidden set («Скрытые чаты» mode). Shows only the chats of the phrase that opened it.
 * Leaving the screen, screen lock / sleep or 5 minutes without touches close the set and every screen above.
 */
public class IosgramHiddenChatsActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate, IosgramHiddenChats.Listener {

    private static final int ID_ADD = 1;
    private static final int ID_MORE = 2;

    private static final int TYPE_BANNER = 0, TYPE_DIALOG = 1, TYPE_INFO = 2, TYPE_FOOTER = 3;

    private RecyclerListView listView;
    private Adapter adapter;
    private final ArrayList<Long> dialogIds = new ArrayList<>();
    private boolean closing;
    private boolean openedAfterSetupExisting;
    private boolean bannerClosed;
    private org.telegram.messenger.FlagSecureReason flagSecure;

    public void setOpenedAfterSetup(boolean existing) {
        openedAfterSetupExisting = existing;
    }

    private IosgramHiddenChats hidden() {
        return IosgramHiddenChats.getInstance(currentAccount);
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public boolean onFragmentCreate() {
        if (!hidden().isOpen()) {
            return false;
        }
        bannerClosed = IosgramConfig.prefs().getBoolean("hidden_banner_closed", false);
        IosgramHiddenChats.addListener(this);
        getNotificationCenter().addObserver(this, NotificationCenter.dialogsNeedReload);
        getNotificationCenter().addObserver(this, NotificationCenter.updateInterfaces);
        getNotificationCenter().addObserver(this, NotificationCenter.messagesDeleted);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        if (flagSecure != null) {
            flagSecure.detach();
            flagSecure = null;
        }
        super.onFragmentDestroy();
        IosgramHiddenChats.removeListener(this);
        getNotificationCenter().removeObserver(this, NotificationCenter.dialogsNeedReload);
        getNotificationCenter().removeObserver(this, NotificationCenter.updateInterfaces);
        getNotificationCenter().removeObserver(this, NotificationCenter.messagesDeleted);
        closing = true;
        hidden().lock(); // leaving the mode closes the set
    }

    @Override
    public void onResume() {
        super.onResume();
        syncFlagSecure();
    }

    private void syncFlagSecure() {
        if (getParentActivity() == null || getParentActivity().getWindow() == null) {
            return;
        }
        if (flagSecure == null) {
            flagSecure = new org.telegram.messenger.FlagSecureReason(
                getParentActivity().getWindow(),
                () -> !closing && hidden().isOpen() && IosgramHiddenChats.isFlagSecureEnabled()
            );
            flagSecure.attach();
        } else {
            flagSecure.invalidate();
        }
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(IosgramHiddenChatsSetupActivity.title());
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == ID_ADD) {
                    openPicker();
                } else if (id == ID_MORE) {
                    showMoreMenu();
                }
            }
        });
        final SimpleActionBarMenu menu = simpleActionBar.createMenu();
        menu.addItem(ID_ADD, R.drawable.msg_add);
        menu.addItem(ID_MORE, R.drawable.ic_ab_other);

        final FrameLayout frame = new FrameLayout(context);
        org.telegram.ui.ActionBar.ThemeBind.iosPlainBackground(frame); // #70 J5: black at night (iOS plain list)
        fragmentView = frame;

        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setVerticalScrollBarEnabled(false);
        listView.setAdapter(adapter = new Adapter(context));
        listView.setOnItemClickListener((view, position) -> {
            final Item item = adapter.get(position);
            if (item != null && item.type == TYPE_DIALOG) {
                openDialog(item.dialogId);
            }
        });
        listView.setOnItemLongClickListener((view, position) -> {
            final Item item = adapter.get(position);
            if (item == null || item.type != TYPE_DIALOG) {
                return false;
            }
            final long did = item.dialogId;
            ItemOptions.makeOptions(this, view)
                .add(R.drawable.msg_message, t("Открыть", "Open"), () -> openDialog(did))
                .add(R.drawable.msg_unarchive, t("Вернуть в список чатов", "Return to Chat List"), () -> unhide(did))
                .show();
            return true;
        });
        frame.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        reload();
        return fragmentView;
    }

    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public void onTransitionAnimationEnd(boolean isOpen, boolean backward) {
        super.onTransitionAnimationEnd(isOpen, backward);
        if (isOpen && !backward && openedAfterSetupExisting) {
            openedAfterSetupExisting = false;
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, t("Эта фраза уже была задана — открыт её набор чатов.", "This phrase was already set — its chats are open.")).show();
        }
    }

    // ---- data ------------------------------------------------------------------------------------------------------

    private void reload() {
        dialogIds.clear();
        dialogIds.addAll(hidden().getOpenIds());
        final MessagesController mc = getMessagesController();
        Collections.sort(dialogIds, (a, b) -> {
            final TLGen_Dialog da = mc.dialogs_dict.get(a), db = mc.dialogs_dict.get(b);
            final int ta = da != null ? da.last_message_date : 0, tb = db != null ? db.last_message_date : 0;
            return Integer.compare(tb, ta);
        });
        if (adapter != null) {
            adapter.rebuild();
        }
    }

    private void openDialog(long did) {
        if (DialogObject.isEncryptedDialog(did)) {
            final Bundle args = new Bundle();
            args.putInt("enc_id", DialogObject.getEncryptedChatId(did));
            presentFragment(new ChatActivity(args));
        } else {
            presentFragment(ChatActivity.of(did));
        }
    }

    private void unhide(long did) {
        hidden().removeFromOpenSet(did);
        reload();
        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, t("Чат снова в основном списке.", "The chat is back in the main list.")).show();
    }

    private void openPicker() {
        // #68 H6.3: guarded — the picker opened from the ⋯ menu / «+» / the banner crashed on device
        if (closing || !hidden().isOpen() || getParentActivity() == null) {
            return;
        }
        try {
            // #69: own sheet instead of UsersSelectActivity (that picker crashed when opened from here)
            final IosgramHiddenPickerSheet sheet = new IosgramHiddenPickerSheet(getParentActivity(), currentAccount, getResourceProvider(), chosen -> {
                if (closing || !hidden().isOpen()) {
                    return;
                }
                final int added;
                try {
                    added = hidden().addToOpenSet(chosen);
                } catch (Throwable e) {
                    FileLog.e(e);
                    return;
                }
                reload();
                if (added > 0 && !closing && getParentActivity() != null) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                        t("Скрыто чатов: " + added + ". Они пропали из основного списка.", "Chats hidden: " + added + ". They left your main list.")).show();
                }
            });
            showDialog(sheet);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void showMoreMenu() {
        final View anchor = simpleActionBar.createMenu().getItem(ID_MORE);
        final boolean sec = IosgramHiddenChats.isFlagSecureEnabled();
        final boolean decoy = hidden().isOpenSetDecoy();
        ItemOptions.makeOptions(this, anchor != null ? anchor : simpleActionBar)
            .addChecked(
                sec,
                t("Защита от скриншотов", "Block Screenshots"),
                () -> {
                    IosgramHiddenChats.setFlagSecureEnabled(!sec);
                    syncFlagSecure();
                }
            )
            .addChecked(
                decoy,
                t("Режим «Двойное дно»", "Decoy Vault Mode"),
                () -> {
                    hidden().setOpenSetDecoy(!decoy);
                    org.telegram.ui.Components.BulletinFactory.of(this).createSimpleBulletin(
                        R.raw.contact_check,
                        !decoy
                            ? t("«Двойное дно» включено: чаты остаются и в основном списке", "Decoy mode enabled: chats stay visible in the main list")
                            : t("«Двойное дно» выключено: чаты скрыты из основного списка", "Decoy mode disabled: chats hidden from main list")
                    ).show();
                }
            )
            .addGap()
            .add(R.drawable.msg_add, t("Ещё одна фраза / сейф", "Add Another Phrase / Vault"), () -> presentFragment(new IosgramHiddenChatsSetupActivity()))
            .add(R.drawable.msg_delete, t("Удалить фразу", "Delete Phrase"), true, this::confirmDelete)
            .show();
    }

    private void confirmDelete() {
        final org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(getContext(), getResourceProvider());
        b.setTitle(t("Удалить фразу?", "Delete Phrase?"));
        b.setMessage(t("Чаты этого набора вернутся в основной список, а фраза перестанет работать.",
            "The chats of this set return to the main list and the phrase stops working."));
        b.setPositiveButton(t("Удалить", "Delete"), (d, w) -> {
            hidden().deleteOpenSet(); // locks → the listener closes this screen
        });
        b.setNegativeButton(t("Отмена", "Cancel"), null);
        final org.telegram.ui.ActionBar.AlertDialog dialog = b.create();
        showDialog(dialog);
        final View button = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        if (button instanceof TextView) {
            ((TextView) button).setTextColor(Theme.getColor(Theme.key_text_RedBold));
        }
    }

    // ---- closing -------------------------------------------------------------------------------------------------

    @Override
    public void onHiddenChatsLocked(int account) {
        if (account != currentAccount || closing) {
            return;
        }
        closing = true;
        closeModeStack();
    }

    @Override
    public void onHiddenChatsChanged(int account) {
        if (account == currentAccount) {
            reload();
        }
    }

    /** Removes this screen and everything opened from it (hidden chats, their profiles, media …). */
    private void closeModeStack() {
        try {
            final INavigationLayout layout = getParentLayout();
            if (layout == null) {
                return;
            }
            final List<BaseFragment> stack = new ArrayList<>(layout.getFragmentStack());
            final int index = stack.indexOf(this);
            if (index < 0) {
                return;
            }
            final BaseFragment top = stack.get(stack.size() - 1);
            for (int i = stack.size() - 2; i >= index; i--) {
                layout.removeFragmentFromStack(stack.get(i), true);
            }
            top.finishFragment(true);
        } catch (Throwable e) {
            FileLog.e(e);
            removeSelfFromStack(true);
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.dialogsNeedReload || id == NotificationCenter.messagesDeleted) {
            reload();
        } else if (id == NotificationCenter.updateInterfaces) {
            final int mask = args.length > 0 && args[0] instanceof Integer ? (Integer) args[0] : 0;
            if (listView != null) {
                for (int i = 0; i < listView.getChildCount(); i++) {
                    final View child = listView.getChildAt(i);
                    if (child instanceof DialogCell) {
                        ((DialogCell) child).update(mask);
                    }
                }
            }
        }
    }

    // ---- list ----------------------------------------------------------------------------------------------------

    private static class Item {
        final int type;
        final long dialogId;

        Item(int type, long dialogId) {
            this.type = type;
            this.dialogId = dialogId;
        }
    }

    private class Adapter extends RecyclerListView.SelectionAdapter {
        private final Context context;
        private final ArrayList<Item> items = new ArrayList<>();

        Adapter(Context context) {
            this.context = context;
            rebuild();
        }

        Item get(int position) {
            return position >= 0 && position < items.size() ? items.get(position) : null;
        }

        void rebuild() {
            items.clear();
            // #70 J5: the intro card only while nothing is added; then just the chats (no banner, no footer, no way-in text)
            if (dialogIds.isEmpty()) {
                items.add(new Item(TYPE_INFO, 0));
            }
            for (Long did : dialogIds) {
                items.add(new Item(TYPE_DIALOG, did));
            }
            notifyDataSetChanged();
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        @Override
        public int getItemViewType(int position) {
            return items.get(position).type;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return holder.getItemViewType() == TYPE_DIALOG;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            final View view;
            switch (viewType) {
                case TYPE_BANNER:
                    view = new BannerView(context);
                    break;
                case TYPE_INFO: {
                    // #75 P4: one title (the header), one way to add (the «+» in the header), the card centred on the screen
                    final FrameLayout wrap = new FrameLayout(context) {
                        @Override
                        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                            int h = getMeasuredHeight();
                            if (listView != null && listView.getMeasuredHeight() > 0) {
                                h = Math.max(h, listView.getMeasuredHeight() - listView.getPaddingTop() - listView.getPaddingBottom());
                            }
                            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
                        }
                    };
                    final IosgramHiddenInfoView info = new IosgramHiddenInfoView(context, IosgramHiddenChatsActivity.this, null, null);
                    info.hideTitle();
                    wrap.addView(info, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 16, 0, 16, 0));
                    view = wrap;
                    break;
                }
                case TYPE_FOOTER: {
                    final TextView tv = new TextView(context);
                    tv.setTypeface(IosFonts.regular());
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                    tv.setGravity(Gravity.CENTER);
                    tv.setPadding(dp(24), dp(14), dp(24), dp(24));
                    tv.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
                    tv.setText(t("Чтобы вернуться сюда, введите фразу в поиске чатов и удержите «✕» в поле поиска. Чаты скрыты только на этом устройстве и не синхронизируются с другими.",
                        "To come back here, type the phrase in chat search and hold «✕» in the search field. Chats are hidden only on this device and don't sync to your other devices."));
                    view = tv;
                    break;
                }
                case TYPE_DIALOG:
                default:
                    view = new DialogCell(null, context, false, false, currentAccount, getResourceProvider());
                    break;
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            final Item item = items.get(position);
            if (item.type == TYPE_DIALOG && holder.itemView instanceof DialogCell) {
                final DialogCell cell = (DialogCell) holder.itemView;
                final TLGen_Dialog dialog = getMessagesController().dialogs_dict.get(item.dialogId);
                cell.useSeparator = false;
                cell.fullSeparator = false;
                try {
                    if (dialog != null) {
                        cell.setDialog(dialog, 0, dialog.folder_id);
                    } else {
                        cell.setDialog(item.dialogId, null, 0, false, false);
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            } else if (item.type == TYPE_BANNER && holder.itemView instanceof BannerView) {
                ((BannerView) holder.itemView).setClosable(!dialogIds.isEmpty());
            }
        }
    }

    /** macOS «Add Chats» card at the top of the hidden list: blue title, grey text, ×. */
    private class BannerView extends FrameLayout {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final TextView title, text;
        private final ImageView close;

        BannerView(Context context) {
            super(context);
            setWillNotDraw(false);
            setPadding(dp(16), dp(8), dp(16), dp(4));
            final LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            title = new TextView(context);
            title.setTypeface(IosFonts.semibold());
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            title.setText(t("Добавить чаты", "Add Chats"));
            text = new TextView(context);
            text.setTypeface(IosFonts.regular());
            text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            text.setEllipsize(TextUtils.TruncateAt.END);
            text.setText(t("Выберите чаты, которые нужно держать здесь. Они пропадут из основного списка и будут беззвучны вне этого режима.",
                "Choose chats to keep here. They leave your main list and stay silent outside this mode."));
            texts.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            texts.addView(text, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
            addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 14, 10, 40, 12));
            close = new ImageView(context);
            close.setImageResource(R.drawable.ic_close_white);
            close.setScaleType(ImageView.ScaleType.CENTER);
            close.setOnClickListener(v -> {
                bannerClosed = true;
                IosgramConfig.prefs().edit().putBoolean("hidden_banner_closed", true).apply();
                adapter.rebuild();
            });
            addView(close, LayoutHelper.createFrame(36, 36, Gravity.TOP | Gravity.RIGHT, 0, 4, 4, 0));
            setOnClickListener(v -> openPicker());
            updateColors();
        }

        void setClosable(boolean closable) {
            close.setVisibility(closable ? VISIBLE : GONE);
        }

        void updateColors() {
            bg.setColor(IosgramHiddenInfoView.cardColor());
            title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
            text.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            close.setColorFilter(new android.graphics.PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), android.graphics.PorterDuff.Mode.SRC_IN));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            rect.set(getPaddingLeft(), getPaddingTop(), getWidth() - getPaddingRight(), getHeight() - getPaddingBottom());
            canvas.drawRoundRect(rect, dp(14), dp(14), bg);
        }
    }
}
