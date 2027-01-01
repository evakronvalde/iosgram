package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.SettingsActivity;

import java.util.ArrayList;
import java.util.List;
import org.telegram.tlgen.*;

/**
 * #73 N1: two edit screens — {@link #MODE_CHAT} the chat long-press menu (chat actions) and {@link #MODE_TAB} the extra
 * items of the «Чаты» tab-button menu (settings sections, bots, links). iOS edit list: red «−» removes, «≡» drags,
 * green «+» rows add; rows carry the coloured settings squares (the menus themselves keep the outline icons).
 * Every change is saved at once through {@link IosgramChatMenu}.
 */
public class IosgramChatMenuActivity extends UniversalFragment {

    public static final int MODE_CHAT = 0, MODE_TAB = 1, MODE_TABS = 2; // #75 P1: MODE_TABS — the list of the tab menus

    private static final int ID_ADD_BOT = 3;
    private static final int ID_ADD_LINK = 4;
    private static final int ID_RESET = 5;

    private static final int ID_TAB_BASE = 100;

    private final int mode;
    private final String tab;
    private final ArrayList<IosgramChatMenu.Entry> entries = new ArrayList<>();

    public IosgramChatMenuActivity() {
        this(MODE_CHAT);
    }

    public IosgramChatMenuActivity(int mode) {
        this(mode, IosgramTabs.CHATS);
    }

    public IosgramChatMenuActivity(int mode, String tab) {
        this.mode = mode;
        this.tab = tab == null ? IosgramTabs.CHATS : tab;
        if (mode == MODE_TAB) entries.addAll(IosgramChatMenu.tabEntries(this.tab));
        else if (mode == MODE_CHAT) entries.addAll(IosgramChatMenu.current());
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mode == MODE_TABS && listView != null && listView.adapter != null) listView.adapter.update(false); // counts
    }

    private static String tabName(String tab) {
        return IosgramTabs.title(tab).toString();
    }

    /** #76 Q9: the iOS settings square of every tab in the «Меню вкладок» list */
    private static int tabIcon(String tab) {
        switch (tab) {
            case IosgramTabs.CONTACTS: return org.telegram.messenger.R.drawable.ios_item_list_icons_member;
            case IosgramTabs.CALLS: return org.telegram.messenger.R.drawable.ios_item_list_icons_phone;
            case IosgramTabs.CHATS: return org.telegram.messenger.R.drawable.ios_item_list_icons_chat;
            case IosgramTabs.SETTINGS: return org.telegram.messenger.R.drawable.ios_item_list_icons_settings;
            case IosgramTabs.PROFILE: return org.telegram.messenger.R.drawable.ios_item_list_icons_profile;
            case IosgramTabs.MUSIC: return org.telegram.messenger.R.drawable.ios_item_list_icons_play;
            case IosgramTabs.FEED: return org.telegram.messenger.R.drawable.ios_item_list_icons_channel;
            case IosgramTabs.SAVED: return org.telegram.messenger.R.drawable.ios_item_list_icons_savedmessages;
            case IosgramTabs.MINIAPP: return org.telegram.messenger.R.drawable.ios_item_list_icons_stars;
        }
        return 0;
    }

    private boolean isChatsTab() {
        return IosgramTabs.CHATS.equals(tab);
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        fragmentView = super.createView(context);
        // #71 L2: an opaque page — nothing of the previous screen (it stays under for the swipe-back) can show through
        fragmentView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray, getResourceProvider()));
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        listView.listenReorder((sectionId, items) -> {
            final ArrayList<IosgramChatMenu.Entry> next = new ArrayList<>();
            for (UItem it : items) {
                if (it.object instanceof IosgramChatMenu.Entry) next.add((IosgramChatMenu.Entry) it.object);
            }
            if (next.size() == entries.size()) {
                entries.clear();
                entries.addAll(next);
                save(false);
            }
        });
        listView.setReorderLongPressEnabled(true);
        listView.allowReorder(true);
        IosgramHints.markShown(IosgramHints.HINT_CHAT_MENU_EDIT);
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
    protected CharSequence getTitle() {
        if (mode == MODE_TABS) return tabMenuTitle();
        return mode == MODE_TAB ? t("Меню вкладки «" + tabName(tab) + "»", tabName(tab) + " Tab Menu") : t("Меню чата", "Chat Menu");
    }

    public static CharSequence tabMenuTitle() {
        return t("Меню вкладок", "Tab Menus");
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (mode == MODE_TABS) {
            // #75 P1: one menu per tab of the bottom bar
            items.add(UItem.asHeader(t("Вкладки", "Tabs")));
            for (int i = 0; i < IosgramChatMenu.MENU_TABS.size(); i++) {
                final String k = IosgramChatMenu.MENU_TABS.get(i);
                final int n = IosgramChatMenu.tabEntries(k).size();
                items.add(UItem.asButton(ID_TAB_BASE + i, tabIcon(k), tabName(k), n == 0 ? t("нет", "none") : String.valueOf(n)));
            }
            items.add(UItem.asShadow(t("Удерживайте вкладку внизу экрана — откроется её меню. У каждой вкладки свои пункты; боты и ссылки, которые не зависят от экрана, — в меню «Чаты».",
                "Hold a tab at the bottom — its menu opens. Every tab has its own items; bots and links, which don't depend on a screen, live in the «Chats» menu.")));
            return;
        }
        // #73 N1: the rows are plain section items (no forced «white» section — the card of that one stayed empty)
        if (!entries.isEmpty()) {
            items.add(UItem.asHeader(t("Сейчас в меню", "In the Menu Now"))); // #77 R12: which card is the menu itself
            adapter.reorderSectionStart();
            for (IosgramChatMenu.Entry e : entries) {
                items.add(EntryRow.Factory.of(e, this, false));
            }
            adapter.reorderSectionEnd();
        }
        if (mode == MODE_TAB) {
            final String name = tabName(tab);
            items.add(UItem.asShadow(entries.isEmpty()
                ? t("Удерживайте вкладку «" + name + "» внизу экрана — откроется её меню. Добавьте в него пункты ниже.",
                    "Hold the «" + name + "» tab at the bottom — its menu opens. Add the items below to it.")
                : t("Пункты появляются в меню, которое открывается удержанием вкладки «" + name + "». Тяните за «≡», чтобы поменять порядок; «−» убирает пункт.",
                    "The items appear in the menu opened by holding the «" + name + "» tab. Drag «≡» to reorder; «−» removes an item.")));
            if (isChatsTab()) {
                // #75 P1: «Чаты» — what doesn't depend on a screen: bots and links
                items.add(UItem.asHeader(t("Добавить в меню: боты и ссылки", "Add to Menu: Bots and Links")));
                items.add(EntryRow.Factory.of(new IosgramChatMenu.Entry(IosgramChatMenu.KIND_BOT, "add", t("Добавить бота…", "Add Bot…")), this, true).setId(ID_ADD_BOT));
                items.add(EntryRow.Factory.of(new IosgramChatMenu.Entry(IosgramChatMenu.KIND_LINK, "add", t("Добавить ссылку…", "Add Link…")), this, true).setId(ID_ADD_LINK));
                items.add(UItem.asShadow(t("Бот открывает своё мини-приложение, если оно есть, иначе — чат с ботом. Разделы настроек — в меню вкладки «Настройки».",
                    "A bot opens its mini app if it has one, otherwise the chat with it. Settings sections are in the «Settings» tab menu.")));
            } else {
                boolean header = false;
                for (IosgramChatMenu.Entry e : IosgramChatMenu.tabPalette(tab)) {
                    if (entries.contains(e)) continue;
                    if (!header) {
                        items.add(UItem.asHeader(IosgramTabs.SETTINGS.equals(tab) ? t("Добавить в меню: разделы настроек", "Add to Menu: Settings Sections") : t("Добавить в меню", "Add to Menu")));
                        header = true;
                    }
                    items.add(EntryRow.Factory.of(e, this, true));
                }
                if (header) items.add(UItem.asShadow(IosgramTabs.SETTINGS.equals(tab)
                    ? t("Открывают нужный раздел настроек сразу из меню вкладки. Список аккаунтов остаётся в начале меню.", "Open a settings section right from the tab menu. The accounts stay at the top of the menu.")
                    : t("Действия этого экрана — без лишних переходов.", "Actions of this screen — without extra steps.")));
            }
            if (!entries.isEmpty()) {
                items.add(UItem.asButton(ID_RESET, t("Убрать все пункты", "Remove All Items")).red());
                items.add(UItem.asShadow(null));
            }
        } else {
            items.add(UItem.asShadow(t("Меню появляется, если удерживать чат в списке. Тяните за «≡», чтобы поменять порядок; «−» убирает пункт. Пункты, которые к чату не подходят, в нём не показываются.",
                "The menu appears when you hold a chat in the list. Drag «≡» to reorder; «−» removes an item. Items that don't apply to a chat are not shown for it.")));
            boolean header = false;
            for (int i = 0; i < IosgramChatMenu.ACTIONS.size(); i++) {
                final IosgramChatMenu.Entry e = IosgramChatMenu.Entry.action(IosgramChatMenu.ACTIONS.get(i));
                if (entries.contains(e)) continue;
                if (!header) {
                    items.add(UItem.asHeader(t("Добавить в меню", "Add to Menu"))); // #78 S4
                    header = true;
                }
                items.add(EntryRow.Factory.of(e, this, true));
            }
            if (header) items.add(UItem.asShadow(t("Статистика, скачивание диалога, архив, очистка, профиль, ссылка — то, что можно сделать с чатом, не открывая его.",
                "Statistics, chat download, archive, clearing, profile, link — what you can do with a chat without opening it.")));
            if (IosgramChatMenu.isCustom()) {
                items.add(UItem.asButton(ID_RESET, t("Вернуть стандартное меню", "Restore Default Menu")).red());
                items.add(UItem.asShadow(null));
            }
        }
    }

    private void save(boolean refresh) {
        if (mode == MODE_TAB) IosgramChatMenu.saveTab(tab, entries);
        else IosgramChatMenu.save(entries);
        if (refresh && listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    private int maxEntries() {
        return mode == MODE_TAB ? IosgramChatMenu.TAB_MAX_ENTRIES : IosgramChatMenu.MAX_ENTRIES;
    }

    void add(IosgramChatMenu.Entry e) {
        if (e == null) return;
        if ("add".equals(e.key)) {
            if (IosgramChatMenu.KIND_BOT.equals(e.kind)) askBot();
            else if (IosgramChatMenu.KIND_LINK.equals(e.kind)) askLink();
            return;
        }
        if (entries.contains(e)) return;
        if (entries.size() >= maxEntries()) {
            BulletinFactory.of(this).createSimpleBulletin(org.telegram.messenger.R.raw.error,
                t("В меню может быть не больше " + maxEntries() + " пунктов", "The menu can hold up to " + maxEntries() + " items")).show();
            return;
        }
        entries.add(e);
        save(true);
    }

    void remove(IosgramChatMenu.Entry e, View row) {
        if (mode == MODE_CHAT && entries.size() <= 1) {
            if (row != null) AndroidUtilities.shakeViewSpring(row, -4);
            BulletinFactory.of(this).createSimpleBulletin(org.telegram.messenger.R.raw.error,
                t("В меню должен остаться хотя бы один пункт", "Keep at least one item in the menu")).show();
            return;
        }
        if (entries.remove(e)) {
            save(true);
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (mode == MODE_TABS && item.id >= ID_TAB_BASE && item.id < ID_TAB_BASE + IosgramChatMenu.MENU_TABS.size()) {
            presentFragment(new IosgramChatMenuActivity(MODE_TAB, IosgramChatMenu.MENU_TABS.get(item.id - ID_TAB_BASE)));
            return;
        }
        if (item.id == ID_RESET) {
            if (mode == MODE_TAB) {
                IosgramChatMenu.saveTab(tab, null);
                entries.clear();
            } else {
                IosgramChatMenu.reset();
                entries.clear();
                entries.addAll(IosgramChatMenu.stock());
            }
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    // ---------------------------------------------------------------- input alerts

    private EditTextBoldCursor field(Context context, String hint, int inputType) {
        final EditTextBoldCursor edit = new EditTextBoldCursor(context);
        edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        edit.setTypeface(IosFonts.regular());
        edit.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        edit.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, getResourceProvider()));
        edit.setHint(hint);
        edit.setSingleLine(true);
        edit.setInputType(inputType);
        edit.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, getResourceProvider()));
        edit.setCursorSize(dp(20));
        edit.setCursorWidth(1.5f);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(10));
        bg.setColor(Theme.isCurrentThemeDark() ? 0xFF2C2C2E : 0xFFEFEFF4);
        edit.setBackground(bg);
        edit.setPadding(dp(12), dp(10), dp(12), dp(10));
        return edit;
    }

    private interface Validator {
        /** @return true to close the alert */
        boolean done(String[] values);
    }

    private AlertDialog askFields(String title, String message, EditTextBoldCursor[] fields, String positive, Validator validator) {
        final Context context = getParentActivity();
        if (context == null) return null;
        final LinearLayout wrap = new LinearLayout(context);
        wrap.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < fields.length; i++) {
            fields[i].setImeOptions(i == fields.length - 1 ? EditorInfo.IME_ACTION_DONE : EditorInfo.IME_ACTION_NEXT);
            wrap.addView(fields[i], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 22, i == 0 ? 6 : 8, 22, i == fields.length - 1 ? 4 : 0));
        }
        final AlertDialog[] holder = new AlertDialog[1];
        final Runnable done = () -> {
            final String[] values = new String[fields.length];
            for (int i = 0; i < fields.length; i++) {
                values[i] = fields[i].getText() == null ? "" : fields[i].getText().toString().trim();
            }
            if (validator.done(values) && holder[0] != null) {
                holder[0].dismiss();
            }
        };
        final AlertDialog d = new AlertDialog.Builder(context, getResourceProvider())
            .setTitle(title)
            .setMessage(message)
            .setView(wrap)
            .setPositiveButton(positive, null)
            .setNegativeButton(t("Отмена", "Cancel"), null)
            .create();
        holder[0] = d;
        d.setOnShowListener(di -> {
            final View b = d.getButton(AlertDialog.BUTTON_POSITIVE);
            if (b != null) b.setOnClickListener(v -> done.run());
            fields[0].requestFocus();
            AndroidUtilities.showKeyboard(fields[0]);
        });
        fields[fields.length - 1].setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                done.run();
                return true;
            }
            return false;
        });
        showDialog(d);
        return d;
    }

    private void askBot() {
        final Context context = getParentActivity();
        if (context == null) return;
        final EditTextBoldCursor name = field(context, t("@имя_бота", "@bot_username"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        final boolean[] busy = new boolean[1];
        final AlertDialog[] alert = new AlertDialog[1];
        alert[0] = askFields(t("Добавить бота", "Add Bot"), t("Введите имя пользователя бота.", "Enter the bot's username."), new EditTextBoldCursor[]{name}, t("Добавить", "Add"), values -> {
            if (busy[0]) return false;
            String u = values[0];
            if (u.startsWith("https://t.me/")) u = u.substring(13);
            else if (u.startsWith("t.me/")) u = u.substring(5);
            if (u.startsWith("@")) u = u.substring(1);
            final int q = u.indexOf('?');
            if (q >= 0) u = u.substring(0, q);
            if (u.endsWith("/")) u = u.substring(0, u.length() - 1);
            if (!u.matches("[A-Za-z0-9_]{3,64}")) {
                AndroidUtilities.shakeViewSpring(name, -4);
                return false;
            }
            busy[0] = true;
            final String username = u;
            final MessagesController mc = getMessagesController();
            mc.getUserNameResolver().resolve(username, peerId -> {
                busy[0] = false;
                final TLGen_User user = peerId != null && peerId > 0 ? mc.getUser(peerId) : null;
                if (user == null || !user.bot) {
                    AndroidUtilities.shakeViewSpring(name, -4);
                    BulletinFactory.of(this).createSimpleBulletin(org.telegram.messenger.R.raw.error,
                        user == null ? t("Бот @" + username + " не найден", "Bot @" + username + " not found") : t("@" + username + " — не бот", "@" + username + " is not a bot")).show();
                    return;
                }
                AndroidUtilities.hideKeyboard(name);
                if (alert[0] != null) alert[0].dismiss();
                add(new IosgramChatMenu.Entry(IosgramChatMenu.KIND_BOT, String.valueOf(user.id), UserObject.getUserName(user)));
            });
            return false;
        });
    }

    private void askLink() {
        final Context context = getParentActivity();
        if (context == null) return;
        final EditTextBoldCursor title = field(context, t("Название", "Title"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        final EditTextBoldCursor url = field(context, t("https://…, t.me/… или @…", "https://…, t.me/… or @…"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        askFields(t("Добавить ссылку", "Add Link"), null, new EditTextBoldCursor[]{title, url}, t("Добавить", "Add"), values -> {
            final String link = IosgramChatMenu.normalizeLink(values[1]);
            if (link == null) {
                AndroidUtilities.shakeViewSpring(url, -4);
                return false;
            }
            AndroidUtilities.hideKeyboard(url);
            add(new IosgramChatMenu.Entry(IosgramChatMenu.KIND_LINK, link, TextUtils.isEmpty(values[0]) ? link : values[0]));
            return true;
        });
    }

    // ---------------------------------------------------------------- the edit row

    /** #73 N1: «−»/«+» circle · coloured square · title · «≡» — real child views (the self-drawn row stayed blank). */
    @SuppressLint("ViewConstructor")
    public static class EntryRow extends FrameLayout {

        private final Theme.ResourcesProvider resourcesProvider;
        private final View control;
        private final FrameLayout square;
        private final SettingsActivity.SettingCell.Background squareBg;
        private final ImageView glyph;
        private final TextView title;
        private final ImageView handle;
        private IosgramChatMenu.Entry entry;
        private boolean adding, divider;
        UniversalRecyclerView listView;
        IosgramChatMenuActivity fragment;

        public EntryRow(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context);
            this.resourcesProvider = resourcesProvider;
            setWillNotDraw(false);
            control = new View(context) {
                private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

                @Override
                protected void onDraw(Canvas canvas) {
                    final float cx = getWidth() / 2f, cy = getHeight() / 2f, r = dp(11);
                    p.setColor(adding ? 0xFF34C759 : 0xFFFF3B30);
                    canvas.drawCircle(cx, cy, r, p);
                    p.setColor(0xFFFFFFFF);
                    canvas.drawRoundRect(cx - dp(6), cy - dp(1), cx + dp(6), cy + dp(1), dp(1), dp(1), p);
                    if (adding) canvas.drawRoundRect(cx - dp(1), cy - dp(6), cx + dp(1), cy + dp(6), dp(1), dp(1), p);
                }
            };
            control.setOnClickListener(v -> {
                if (fragment == null || entry == null) return;
                if (adding) fragment.add(entry);
                else fragment.remove(entry, this);
            });
            addView(control, LayoutHelper.createFrame(46, LayoutHelper.MATCH_PARENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 4, 0, 0, 0));

            square = new FrameLayout(context);
            square.setBackground(squareBg = new SettingsActivity.SettingCell.Background());
            glyph = new ImageView(context);
            glyph.setScaleType(ImageView.ScaleType.FIT_CENTER);
            glyph.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
            square.addView(glyph, LayoutHelper.createFrame(30, 30, Gravity.CENTER));
            addView(square, LayoutHelper.createFrame(30, 30, Gravity.LEFT | Gravity.CENTER_VERTICAL, 50, 0, 0, 0));

            title = new TextView(context);
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            title.setTypeface(IosFonts.regular());
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setGravity(Gravity.CENTER_VERTICAL);
            addView(title, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.LEFT | Gravity.TOP, 94, 0, 56, 0));

            handle = new ImageView(context);
            handle.setScaleType(ImageView.ScaleType.CENTER);
            handle.setImageResource(org.telegram.messenger.R.drawable.ios_item_list_reorder);
            addView(handle, LayoutHelper.createFrame(56, LayoutHelper.MATCH_PARENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL));
            handle.setOnTouchListener((v, event) -> {
                if (event.getAction() == MotionEvent.ACTION_DOWN && !adding && listView != null && listView.itemTouchHelper != null) {
                    listView.itemTouchHelper.startDrag(listView.getChildViewHolder(this));
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    return true;
                }
                return false;
            });
            setOnClickListener(v -> {
                if (adding && fragment != null && entry != null) fragment.add(entry);
            });
        }

        void set(IosgramChatMenu.Entry e, boolean adding, boolean divider) {
            this.entry = e;
            this.adding = adding;
            this.divider = divider;
            final int[] c = IosgramChatMenu.colored(e);
            squareBg.setColor(c[1], c[1]);
            squareBg.setDrawBorder(Theme.isCurrentThemeDark());
            glyph.setImageResource(c[0]);
            final LayoutParams lp = (LayoutParams) glyph.getLayoutParams();
            lp.width = lp.height = dp(c[2]);
            glyph.setLayoutParams(lp);
            title.setText("add".equals(e.key) && e.title != null ? e.title : e.title());
            final boolean red = !adding && IosgramChatMenu.KIND_ACTION.equals(e.kind) && IosgramChatMenu.A_DELETE.equals(e.key);
            final boolean addLink = adding && "add".equals(e.key);
            title.setTextColor(red ? Theme.getColor(Theme.key_text_RedRegular, resourcesProvider)
                : addLink ? Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4, resourcesProvider)
                : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
            handle.setVisibility(adding ? GONE : VISIBLE);
            handle.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon, resourcesProvider), PorterDuff.Mode.SRC_IN));
            setBackground(adding ? Theme.getSelectorDrawable(false) : null);
            control.invalidate();
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            // #76 Q7: a row without LayoutParams got WRAP_CONTENT width → the card was cut to the text width
            int w = MeasureSpec.getSize(widthMeasureSpec);
            // #77 R12: the spec of a MATCH_PARENT row already excludes the section side margins (item decoration) —
            // the parent's full width pushed the card past the right edge. Fall back only for an unspecified spec.
            if ((MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED || w == 0) && getParent() instanceof View && ((View) getParent()).getMeasuredWidth() > 0) {
                final View p = (View) getParent();
                w = p.getMeasuredWidth() - p.getPaddingLeft() - p.getPaddingRight();
            }
            super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(48), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (divider) {
                canvas.drawLine(dp(94), getHeight() - 1, getWidth(), getHeight() - 1, Theme.dividerPaint);
            }
        }

        public static final class Factory extends UItem.UItemFactory<EntryRow> {
            static {
                setup(new Factory());
            }

            @Override
            public EntryRow createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
                final EntryRow row = new EntryRow(context, resourcesProvider);
                row.setLayoutParams(new androidx.recyclerview.widget.RecyclerView.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
                return row;
            }

            @Override
            public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
                final EntryRow row = (EntryRow) view;
                row.listView = listView;
                row.fragment = item.object2 instanceof IosgramChatMenuActivity ? (IosgramChatMenuActivity) item.object2 : null;
                row.set((IosgramChatMenu.Entry) item.object, item.checked, divider);
            }

            @Override
            public boolean isClickable() {
                return false;
            }

            @Override
            public boolean equals(UItem a, UItem b) {
                return a.checked == b.checked && a.object != null && a.object.equals(b.object);
            }

            @Override
            public boolean contentsEquals(UItem a, UItem b) {
                return equals(a, b);
            }

            public static UItem of(IosgramChatMenu.Entry e, IosgramChatMenuActivity fragment, boolean adding) {
                final UItem item = UItem.ofFactory(Factory.class);
                item.object = e;
                item.object2 = fragment;
                item.checked = adding;
                return item;
            }
        }
    }
}
