package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.LongSparseArray;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.GroupCreateUserCell;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.Locale;
import org.telegram.tlgen.*;

/**
 * #69 (H6.3): «Добавить чаты» of the hidden chats — a self-contained sheet instead of the folder picker
 * (UsersSelectActivity crashed when opened from the hidden screen). Chats of the main list (no secret chats, no
 * Saved Messages, nothing already hidden), search by name / @username, multi-select, «Готово» applies.
 */
public class IosgramHiddenPickerSheet extends BottomSheet {

    public interface Delegate {
        void onChatsSelected(ArrayList<Long> dialogIds);
    }

    private final int account;
    private final Delegate delegate;
    private final ArrayList<TLObject> all = new ArrayList<>();
    private final ArrayList<TLObject> shown = new ArrayList<>();
    private final LongSparseArray<Boolean> selected = new LongSparseArray<>();
    private final Root root;
    private final RecyclerListView listView;
    private final Adapter adapter;
    private final TextView doneView, subtitleView;
    private final EditTextBoldCursor searchEdit;
    private String query = "";
    private boolean applied;

    public IosgramHiddenPickerSheet(Context context, int account, Theme.ResourcesProvider resourcesProvider, Delegate delegate) {
        super(context, true, resourcesProvider);
        this.account = account;
        this.delegate = delegate;
        fixNavigationBar(getThemedColor(Theme.key_windowBackgroundWhite));
        loadChats();

        root = new Root(context);
        containerView = root;

        // header: Отмена · title/subtitle · Готово
        final FrameLayout header = new FrameLayout(context);
        final TextView cancel = headerButton(context, t("Отмена", "Cancel"), false);
        cancel.setOnClickListener(v -> dismiss());
        header.addView(cancel, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 6, 0, 0, 0));
        doneView = headerButton(context, t("Готово", "Done"), true);
        doneView.setOnClickListener(v -> apply());
        header.addView(doneView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 6, 0));
        final android.widget.LinearLayout titles = new android.widget.LinearLayout(context);
        titles.setOrientation(android.widget.LinearLayout.VERTICAL);
        titles.setGravity(Gravity.CENTER);
        final TextView title = new TextView(context);
        title.setTypeface(IosFonts.semibold());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        title.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        title.setGravity(Gravity.CENTER);
        title.setText(t("Добавить чаты", "Add Chats"));
        subtitleView = new TextView(context);
        subtitleView.setTypeface(IosFonts.regular());
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        subtitleView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        subtitleView.setGravity(Gravity.CENTER);
        titles.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        titles.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        header.addView(titles, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));
        root.addView(header, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 56, Gravity.TOP, 0, 8, 0, 0));

        // search capsule
        final FrameLayout searchBox = new FrameLayout(context);
        final GradientDrawable sbg = new GradientDrawable();
        sbg.setCornerRadius(dp(18));
        sbg.setColor(Theme.isCurrentThemeDark() ? 0xFF2C2C2E : 0xFFE9E9EB);
        searchBox.setBackground(sbg);
        final android.widget.ImageView mag = new android.widget.ImageView(context);
        mag.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.SEARCH, 16, 0xFF8E8E93).setStrokeUnits(2.4f));
        mag.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        searchBox.addView(mag, LayoutHelper.createFrame(18, 18, Gravity.LEFT | Gravity.CENTER_VERTICAL, 12, 0, 0, 0));
        searchEdit = new EditTextBoldCursor(context);
        searchEdit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        searchEdit.setTypeface(IosFonts.regular());
        searchEdit.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        searchEdit.setHintTextColor(0xFF8E8E93);
        searchEdit.setHint(t("Поиск", "Search"));
        searchEdit.setSingleLine(true);
        searchEdit.setBackground(null);
        searchEdit.setPadding(0, 0, 0, 0);
        searchEdit.setCursorColor(org.telegram.ui.ios.IosColors.accent());
        searchEdit.setCursorSize(dp(19));
        searchEdit.setCursorWidth(1.5f);
        searchEdit.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s == null ? "" : s.toString().trim();
                filter();
            }
        });
        searchBox.addView(searchEdit, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.LEFT, 36, 0, 12, 0));
        root.addView(searchBox, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 36, Gravity.TOP, 16, 66, 16, 0));

        listView = new RecyclerListView(context, resourcesProvider);
        listView.setLayoutManager(new LinearLayoutManager(context));
        listView.setVerticalScrollBarEnabled(false);
        listView.setAdapter(adapter = new Adapter());
        listView.setOnItemClickListener((view, position) -> {
            if (position < 0 || position >= shown.size() || !(view instanceof GroupCreateUserCell)) return;
            final long did = dialogId(shown.get(position));
            if (did == 0) return;
            final boolean on = selected.get(did) == null;
            if (on) selected.put(did, true);
            else selected.remove(did);
            ((GroupCreateUserCell) view).setChecked(on, true);
            updateHeader();
        });
        listView.setOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING && searchEdit.hasFocus()) {
                    AndroidUtilities.hideKeyboard(searchEdit);
                }
            }
        });
        root.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP, 0, 112, 0, 0));

        final TextView empty = new TextView(context);
        empty.setTypeface(IosFonts.regular());
        empty.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        empty.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(32), 0, dp(32), 0);
        empty.setText(t("Нет чатов", "No chats"));
        root.addView(empty, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 120, Gravity.TOP, 0, 140, 0, 0));
        listView.setEmptyView(empty);

        filter();
        updateHeader();
    }

    private static long dialogId(TLObject o) {
        if (o instanceof TLGen_User) return ((TLGen_User) o).id;
        if (o instanceof TLGen_Chat) return -((TLGen_Chat) o).id;
        return 0;
    }

    private void loadChats() {
        try {
            final MessagesController mc = MessagesController.getInstance(account);
            final long self = UserConfig.getInstance(account).getClientUserId();
            final ArrayList<TLGen_Dialog> dialogs = new ArrayList<>(mc.getAllDialogs());
            for (int i = 0; i < dialogs.size(); i++) {
                final TLGen_Dialog d = dialogs.get(i);
                if (d == null || DialogObject.isEncryptedDialog(d.id) || DialogObject.isFolderDialogId(d.id) || d.id == self) continue;
                if (IosgramHiddenChats.isHidden(account, d.id)) continue;
                if (DialogObject.isUserDialog(d.id)) {
                    final TLGen_User u = mc.getUser(d.id);
                    if (u != null && !UserObject.isUserSelf(u)) all.add(u);
                } else {
                    final TLGen_Chat c = mc.getChat(-d.id);
                    if (c != null) all.add(c);
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void filter() {
        shown.clear();
        if (TextUtils.isEmpty(query)) {
            shown.addAll(all);
        } else {
            final String q = query.toLowerCase(Locale.ROOT);
            final String qt = LocaleController.getInstance().getTranslitString(q);
            for (TLObject o : all) {
                final String name, username;
                if (o instanceof TLGen_User) {
                    name = ContactsController.formatName(((TLGen_User) o).first_name, ((TLGen_User) o).last_name);
                    username = UserObject.getPublicUsername((TLGen_User) o);
                } else {
                    name = ((TLGen_Chat) o).title;
                    username = ChatObject.getPublicUsername((TLGen_Chat) o);
                }
                final String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
                final String u = username == null ? "" : username.toLowerCase(Locale.ROOT);
                if (n.contains(q) || u.contains(q.startsWith("@") ? q.substring(1) : q) || qt != null && !qt.equals(q) && n.contains(qt)) {
                    shown.add(o);
                }
            }
        }
        adapter.notifyDataSetChanged();
    }

    private void updateHeader() {
        final int n = selected.size();
        subtitleView.setText(n == 0 ? t("Выберите чаты", "Select chats") : LocaleController.formatPluralString("Chats", n));
        doneView.setEnabled(n > 0);
        doneView.setAlpha(n > 0 ? 1f : 0.4f);
    }

    private void apply() {
        if (applied || selected.size() == 0) return;
        applied = true;
        final ArrayList<Long> ids = new ArrayList<>();
        for (int i = 0; i < selected.size(); i++) ids.add(selected.keyAt(i));
        AndroidUtilities.hideKeyboard(searchEdit);
        dismiss();
        // after the sheet is gone: the main list re-sorts without this window on top
        AndroidUtilities.runOnUIThread(() -> {
            try {
                if (delegate != null) delegate.onChatsSelected(ids);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }, 250);
    }

    private TextView headerButton(Context context, String text, boolean bold) {
        final TextView tv = new TextView(context);
        tv.setTypeface(bold ? IosFonts.semibold() : IosFonts.regular());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        tv.setTextColor(org.telegram.ui.ios.IosColors.accent());
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(12), 0, dp(12), 0);
        tv.setText(text);
        tv.setBackground(Theme.createRadSelectorDrawable(Theme.multAlpha(org.telegram.ui.ios.IosColors.accent(), .12f), 18, 18));
        return tv;
    }

    @Override
    protected boolean canDismissWithSwipe() {
        return !listView.canScrollVertically(-1);
    }

    private class Adapter extends RecyclerListView.SelectionAdapter {
        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return true;
        }

        @Override
        public int getItemCount() {
            return shown.size();
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final GroupCreateUserCell cell = new GroupCreateUserCell(parent.getContext(), 1, 0, false);
            cell.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(cell);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (position < 0 || position >= shown.size()) return;
            final GroupCreateUserCell cell = (GroupCreateUserCell) holder.itemView;
            final TLObject o = shown.get(position);
            try {
                cell.setObject(o, null, null, position < shown.size() - 1);
                cell.setCheckBoxEnabled(true);
                cell.setChecked(selected.get(dialogId(o)) != null, false);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    /** The sheet: 92 % of the screen, rounded top (38), white/#1C1C1E. */
    private class Root extends FrameLayout {
        private final Path clip = new Path();
        private final RectF rect = new RectF();

        Root(Context context) {
            super(context);
            setWillNotDraw(false);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int target = (int) (AndroidUtilities.displaySize.y * 0.92f);
            final int avail = MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED
                ? MeasureSpec.getSize(heightMeasureSpec) - AndroidUtilities.statusBarHeight - dp(10)
                : target;
            final int h = Math.max(dp(220), Math.min(target, avail));
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            rect.set(0, 0, getWidth(), getHeight() + dp(38));
            clip.rewind();
            clip.addRoundRect(rect, dp(38), dp(38), Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            canvas.drawColor(getThemedColor(Theme.key_windowBackgroundWhite));
            super.dispatchDraw(canvas);
            canvas.restore();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            return true;
        }
    }
}
