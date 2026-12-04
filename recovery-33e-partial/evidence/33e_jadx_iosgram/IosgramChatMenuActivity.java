package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.Iterator;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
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
import org.telegram.ui.SettingsActivity$SettingCell;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramChatMenuActivity extends UniversalFragment {
    private static final int ID_ADD_BOT = 3;
    private static final int ID_ADD_LINK = 4;
    private static final int ID_RESET = 5;
    private static final int ID_TAB_BASE = 100;
    public static final int MODE_CHAT = 0;
    public static final int MODE_TAB = 1;
    public static final int MODE_TABS = 2;
    private final ArrayList<IosgramChatMenu.Entry> entries;
    private final int mode;
    private final String tab;

    public static class EntryRow extends FrameLayout {
        private boolean adding;
        private final View control;
        private boolean divider;
        private IosgramChatMenu.Entry entry;
        IosgramChatMenuActivity fragment;
        private final ImageView glyph;
        private final ImageView handle;
        UniversalRecyclerView listView;
        private final Theme.ResourcesProvider resourcesProvider;
        private final FrameLayout square;
        private final SettingsActivity$SettingCell.Background squareBg;
        private final TextView title;

        public static final class Factory extends UItem.UItemFactory<EntryRow> {
            public boolean isClickable() {
                return false;
            }

            public Factory() {
            }

            public /* bridge */ /* synthetic */ View createView(Context r1, RecyclerListView r2, int r3, int r4, Theme.ResourcesProvider r5) {
                return m3723createView(r1, r2, r3, r4, r5);
            }

            static {
                setup(new Factory());
            }

            /* JADX INFO: renamed from: createView, reason: collision with other method in class */
            public EntryRow m3723createView(Context r1, RecyclerListView r2, int r3, int r4, Theme.ResourcesProvider r5) {
                EntryRow r0 = new EntryRow(r1, r5);
                r0.setLayoutParams(new RecyclerView.LayoutParams(-1, AndroidUtilities.dp(48.0f)));
                return r0;
            }

            public void bindView(View r1, UItem r2, boolean r3, UniversalAdapter r4, UniversalRecyclerView r5) {
                EntryRow r6 = (EntryRow) r1;
                r6.listView = r5;
                if ((r2.object2 instanceof IosgramChatMenuActivity) == false) goto L5;
                IosgramChatMenuActivity r0 = (IosgramChatMenuActivity) r2.object2;
            L6:
                r6.fragment = r0;
                r6.set((IosgramChatMenu.Entry) r2.object, r2.checked, r3);
                return;
            L5:
                r0 = null;
                goto L6
            }

            public boolean equals(UItem r2, UItem r3) {
                if (r2.checked == r3.checked) goto L5;
                return false;
            L5:
                if (r2.object != null) goto L7;
                return false;
            L7:
                if (r2.object.equals(r3.object) == false) goto L13;
                return true;
            L13:
                return false;
            }

            public boolean contentsEquals(UItem r1, UItem r2) {
                return equals(r1, r2);
            }

            public static UItem of(IosgramChatMenu.Entry r1, IosgramChatMenuActivity r2, boolean r3) {
                UItem r0 = UItem.ofFactory(Factory.class);
                r0.object = r1;
                r0.object2 = r2;
                r0.checked = r3;
                return r0;
            }
        }

        public static /* synthetic */ boolean $r8$lambda$RvBS3cgF4xEoXZJcP2RcOOcKBGo(EntryRow r0, View r1, MotionEvent r2) {
            return r0.lambda$new$1(r1, r2);
        }

        /* JADX INFO: renamed from: $r8$lambda$XSmCGQx-84grZbgWkAe7t_6I1QE, reason: not valid java name */
        public static /* synthetic */ void m3720$r8$lambda$XSmCGQx84grZbgWkAe7t_6I1QE(EntryRow r0, View r1) {
            r0.lambda$new$2(r1);
        }

        /* JADX INFO: renamed from: $r8$lambda$kGYG65QJW5KyDyUk-D27FTfIDLk, reason: not valid java name */
        public static /* synthetic */ void m3721$r8$lambda$kGYG65QJW5KyDyUkD27FTfIDLk(EntryRow r0, View r1) {
            r0.lambda$new$0(r1);
        }

        /* JADX INFO: renamed from: -$$Nest$fgetadding, reason: not valid java name */
        static /* bridge */ /* synthetic */ boolean m3722$$Nest$fgetadding(EntryRow r0) {
            return r0.adding;
        }

        public EntryRow(final Context r12, Theme.ResourcesProvider r13) {
            super(r12);
            this.resourcesProvider = r13;
            setWillNotDraw(false);
            View r14 = new AnonymousClass1(this, r12);
            this.control = r14;
            r14.setOnClickListener(new IosgramChatMenuActivity$EntryRow$$ExternalSyntheticLambda0(this));
            addView(r14, LayoutHelper.createFrame(46, -1.0f, 19, 4.0f, 0.0f, 0.0f, 0.0f));
            FrameLayout r15 = new FrameLayout(r12);
            this.square = r15;
            SettingsActivity$SettingCell.Background r0 = new SettingsActivity$SettingCell.Background();
            this.squareBg = r0;
            r15.setBackground(r0);
            ImageView r1 = new ImageView(r12);
            this.glyph = r1;
            r1.setScaleType(ImageView.ScaleType.FIT_CENTER);
            r1.setColorFilter(new PorterDuffColorFilter(-1, PorterDuff.Mode.SRC_IN));
            r15.addView(r1, LayoutHelper.createFrame(30, 30, 17));
            addView(r15, LayoutHelper.createFrame(30, 30.0f, 19, 50.0f, 0.0f, 0.0f, 0.0f));
            TextView r16 = new TextView(r12);
            this.title = r16;
            IosFonts.textViewSetTextSize(r16, 1, 17.0f);
            IosFonts.textViewSetTypeface(r16, IosFonts.regular());
            r16.setSingleLine(true);
            r16.setEllipsize(TextUtils.TruncateAt.END);
            r16.setGravity(16);
            addView(r16, LayoutHelper.createFrame(-1, -1.0f, 51, 94.0f, 0.0f, 56.0f, 0.0f));
            ImageView r17 = new ImageView(r12);
            this.handle = r17;
            r17.setScaleType(ImageView.ScaleType.CENTER);
            r17.setImageResource(R$drawable.ios_item_list_reorder);
            addView(r17, LayoutHelper.createFrame(56, -1, 21));
            r17.setOnTouchListener(new IosgramChatMenuActivity$EntryRow$$ExternalSyntheticLambda1(this));
            setOnClickListener(new IosgramChatMenuActivity$EntryRow$$ExternalSyntheticLambda2(this));
        }

        private /* synthetic */ void lambda$new$0(View r3) {
            IosgramChatMenuActivity r4 = this.fragment;
            if (r4 == null) goto L12;
            IosgramChatMenu.Entry r0 = this.entry;
            if (r0 != null) goto L7;
            return;
        L7:
            if (this.adding == false) goto L10;
            r4.add(r0);
            return;
        L10:
            r4.remove(r0, this);
            return;
        }

        private /* synthetic */ boolean lambda$new$1(View r1, MotionEvent r2) {
            if (r2.getAction() == 0) goto L5;
            return false;
        L5:
            if (this.adding == true) goto L14;
            UniversalRecyclerView r3 = this.listView;
            if (r3 != null) goto L9;
            return false;
        L9:
            if (r3.itemTouchHelper == null) goto L16;
            this.listView.itemTouchHelper.startDrag(this.listView.getChildViewHolder(this));
            performHapticFeedback(3);
            return true;
        L16:
            return false;
        L14:
            return false;
        }

        private /* synthetic */ void lambda$new$2(View r1) {
            if (this.adding == false) goto L10;
            IosgramChatMenuActivity r2 = this.fragment;
            if (r2 == null) goto L11;
            IosgramChatMenu.Entry r0 = this.entry;
            if (r0 == null) goto L12;
            r2.add(r0);
            return;
        L12:
            return;
        L11:
            return;
        }

        void set(IosgramChatMenu.Entry r5, boolean r6, boolean r7) {
            this.entry = r5;
            this.adding = r6;
            this.divider = r7;
            int[] r8 = IosgramChatMenu.colored(r5);
            SettingsActivity$SettingCell.Background r0 = this.squareBg;
            boolean r1 = true;
            int r2 = r8[1];
            r0.setColor(r2, r2);
            this.squareBg.setDrawBorder(Theme.isCurrentThemeDark());
            this.glyph.setImageResource(r8[0]);
            FrameLayout.LayoutParams r3 = (FrameLayout.LayoutParams) this.glyph.getLayoutParams();
            int r9 = AndroidUtilities.dp(r8[2]);
            r3.height = r9;
            r3.width = r9;
            this.glyph.setLayoutParams(r3);
            TextView r10 = this.title;
            if ("add".equals(r5.key) == true) goto L5;
        L7:
            String r4 = r5.title();
        L8:
            r10.setText(r4);
            if (r6 == false) goto L11;
        L15:
            boolean r11 = false;
        L16:
            if (r6 == true) goto L18;
        L19:
            r1 = false;
        L20:
            TextView r12 = this.title;
            if (r11 == false) goto L23;
            int r13 = Theme.getColor(Theme.key_text_RedRegular, this.resourcesProvider);
        L26:
            r12.setTextColor(r13);
            ImageView r14 = this.handle;
            if (r6 == false) goto L29;
            int r15 = 8;
        L30:
            r14.setVisibility(r15);
            this.handle.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon, this.resourcesProvider), PorterDuff.Mode.SRC_IN));
            if (r6 == false) goto L33;
            Drawable r16 = Theme.getSelectorDrawable(false);
        L34:
            setBackground(r16);
            this.control.invalidate();
            invalidate();
            return;
        L33:
            r16 = null;
            goto L34
        L29:
            r15 = 0;
            goto L30
        L23:
            if (r1 == false) goto L25;
            r13 = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4, this.resourcesProvider);
            goto L26
        L25:
            r13 = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, this.resourcesProvider);
            goto L26
        L18:
            if ("add".equals(r5.key) == true) goto L20;
        L11:
            if ("a".equals(r5.kind) == false) goto L15;
            if ("delete".equals(r5.key) == false) goto L15;
            r11 = true;
            goto L16
        L5:
            if (r5.title == null) goto L7;
            r4 = r5.title;
            goto L8
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r2, int r3) {
            int r4 = View.MeasureSpec.getSize(r2);
            if (View.MeasureSpec.getMode(r2) == 0) goto L6;
            if (r4 == 0) goto L6;
        L10:
            super.onMeasure(View.MeasureSpec.makeMeasureSpec(r4, 1073741824), View.MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(48.0f), 1073741824));
            return;
        L6:
            if ((getParent() instanceof View) == false) goto L10;
            if (((View) getParent()).getMeasuredWidth() <= 0) goto L10;
            View r5 = (View) getParent();
            r4 = (r5.getMeasuredWidth() - r5.getPaddingLeft()) - r5.getPaddingRight();
            goto L10
        }

        @Override // android.view.View
        protected void onDraw(Canvas r8) {
            super.onDraw(r8);
            if (this.divider == false) goto L6;
            r8.drawLine(AndroidUtilities.dp(94.0f), getHeight() - 1, getWidth(), getHeight() - 1, Theme.dividerPaint);
            return;
        }
    }

    private interface Validator {
        boolean done(String[] r1);
    }

    public static /* synthetic */ boolean $r8$lambda$JAIdAzGZtmgJFvRKSln4AHmc3hs(IosgramChatMenuActivity r0, boolean[] r1, EditTextBoldCursor r2, AlertDialog[] r3, String[] r4) {
        return r0.lambda$askBot$6(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$OtJPxwnA75jbmf7zTALffGx0KO8(IosgramChatMenuActivity r0, boolean[] r1, MessagesController r2, EditTextBoldCursor r3, String r4, AlertDialog[] r5, Long r6) {
        r0.lambda$askBot$5(r1, r2, r3, r4, r5, r6);
    }

    /* JADX INFO: renamed from: $r8$lambda$UDnIzR-a-0gSjM2Zn8b-2Jo-zjI, reason: not valid java name */
    public static /* synthetic */ boolean m3719$r8$lambda$UDnIzRa0gSjM2Zn8b2JozjI(IosgramChatMenuActivity r0, EditTextBoldCursor r1, String[] r2) {
        return r0.lambda$askLink$7(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$WYLLO6sQEtDx_vP_ciJMvRQDGDo(IosgramChatMenuActivity r0, Integer r1, ArrayList r2) {
        r0.lambda$createView$0(r1, r2);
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

    public IosgramChatMenuActivity() {
        this(0);
    }

    public IosgramChatMenuActivity(int r2) {
        this(r2, "chats");
    }

    public IosgramChatMenuActivity(int r2, String r3) {
        ArrayList<IosgramChatMenu.Entry> r0 = new ArrayList();
        this.entries = r0;
        this.mode = r2;
        if (r3 != null) goto L5;
        r3 = "chats";
    L5:
        this.tab = r3;
        if (r2 != 1) goto L9;
        r0.addAll(IosgramChatMenu.tabEntries(r3));
        return;
    L9:
        if (r2 != 0) goto L12;
        r0.addAll(IosgramChatMenu.current());
        return;
    }

    public void onResume() {
        super.onResume();
        if (this.mode == 2) goto L5;
        return;
    L5:
        if (this.listView != null) goto L7;
        return;
    L7:
        if (this.listView.adapter == null) goto L12;
        this.listView.adapter.update(false);
        return;
    }

    private static String tabName(String r0) {
        return IosgramTabs.title(r0).toString();
    }

    private static int tabIcon(String r3) {
        r3.hashCode();
        byte r2 = -1;
        switch(r3.hashCode()) {
            case -567451565: goto L21;
            case -309425751: goto L18;
            case 94425557: goto L15;
            case 94623771: goto L12;
            case 104263205: goto L9;
            case 1434631203: goto L6;
            default: goto L23;
        };
    L23:
        switch(r2) {
            case 0: goto L36;
            case 1: goto L34;
            case 2: goto L32;
            case 3: goto L30;
            case 4: goto L28;
            case 5: goto L26;
            default: goto L24;
        };
    L24:
        return 0;
    L26:
        return R$drawable.ios_item_list_icons_settings;
    L28:
        return R$drawable.ios_item_list_icons_play;
    L30:
        return R$drawable.ios_item_list_icons_chat;
    L32:
        return R$drawable.ios_item_list_icons_phone;
    L34:
        return R$drawable.ios_item_list_icons_profile;
    L36:
        return R$drawable.ios_item_list_icons_member;
    L6:
        if (r3.equals("settings") == false) goto L23;
        r2 = 5;
        goto L23
    L9:
        if (r3.equals("music") == false) goto L23;
        r2 = 4;
        goto L23
    L12:
        if (r3.equals("chats") == false) goto L23;
        r2 = 3;
        goto L23
    L15:
        if (r3.equals("calls") == false) goto L23;
        r2 = 2;
        goto L23
    L18:
        if (r3.equals("profile") == false) goto L23;
        r2 = 1;
        goto L23
    L21:
        if (r3.equals("contacts") == false) goto L23;
        r2 = 0;
        goto L23
    }

    private boolean isChatsTab() {
        return "chats".equals(this.tab);
    }

    public View createView(Context r4) {
        setHasOwnBackground(true);
        this.fragmentView = super.createView(r4);
        this.fragmentView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray, getResourceProvider()));
        this.listView.setSections();
        this.listView.setSectionsDrawBackground(true);
        this.listView.listenReorder(new IosgramChatMenuActivity$$ExternalSyntheticLambda7(this));
        this.listView.setReorderLongPressEnabled(true);
        this.listView.allowReorder(true);
        IosgramHints.markShown("chat_menu_edit");
        return this.fragmentView;
    }

    private /* synthetic */ void lambda$createView$0(Integer r3, ArrayList r4) {
        ArrayList r5 = new ArrayList();
        Iterator r6 = r4.iterator();
    L4:
        if (r6.hasNext() == false) goto L9;
        UItem r0 = (UItem) r6.next();
        if ((r0.object instanceof IosgramChatMenu.Entry) == false) goto L4;
        r5.add((IosgramChatMenu.Entry) r0.object);
        goto L4
    L9:
        if (r5.size() != this.entries.size()) goto L17;
        this.entries.clear();
        this.entries.addAll(r5);
        save(false);
        return;
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    protected CharSequence getTitle() {
        int r0 = this.mode;
        if (r0 != 2) goto L7;
        return tabMenuTitle();
    L7:
        if (r0 != 1) goto L11;
        return IosgramConfig.t("Меню вкладки «" + tabName(this.tab) + "»", tabName(this.tab) + " Tab Menu");
    L11:
        return IosgramConfig.t("Меню чата", "Chat Menu");
    }

    public static CharSequence tabMenuTitle() {
        return IosgramConfig.t("Меню вкладок", "Tab Menus");
    }

    protected void fillItems(ArrayList<UItem> r10, UniversalAdapter r11) {
        int r2 = 0;
        if (this.mode != 2) goto L15;
        r10.add(UItem.asHeader(IosgramConfig.t("Вкладки", "Tabs")));
    L6:
        if (r2 >= IosgramChatMenu.MENU_TABS.size()) goto L12;
        String r9 = IosgramChatMenu.MENU_TABS.get(r2);
        int r12 = IosgramChatMenu.tabEntries(r9).size();
        int r0 = r2 + 100;
        int r1 = tabIcon(r9);
        String r13 = tabName(r9);
        if (r12 != 0) goto L10;
        String r14 = IosgramConfig.t("нет", "none");
    L11:
        r10.add(UItem.asButton(r0, r1, r13, r14));
        r2 = r2 + 1;
        goto L6
    L10:
        r14 = String.valueOf(r12);
        goto L11
    L12:
        r10.add(UItem.asShadow(IosgramConfig.t("Удерживайте вкладку внизу экрана — откроется её меню. У каждой вкладки свои пункты; боты и ссылки, которые не зависят от экрана, — в меню «Чаты».", "Hold a tab at the bottom — its menu opens. Every tab has its own items; bots and links, which don't depend on a screen, live in the «Chats» menu.")));
        return;
    L15:
        if (this.entries.isEmpty() == true) goto L22;
        r10.add(UItem.asHeader(IosgramConfig.t("Сейчас в меню", "In the Menu Now")));
        r11.reorderSectionStart();
        Iterator<IosgramChatMenu.Entry> r3 = this.entries.iterator();
    L18:
        if (r3.hasNext() == false) goto L20;
        r10.add(EntryRow.Factory.of(r3.next(), this, false));
        goto L18
    L20:
        r11.reorderSectionEnd();
    L22:
        if (this.mode != 1) goto L52;
        String r15 = tabName(this.tab);
        if (this.entries.isEmpty() == false) goto L26;
        String r16 = IosgramConfig.t("Удерживайте вкладку «" + r15 + "» внизу экрана — откроется её меню. Добавьте в него пункты ниже.", "Hold the «" + r15 + "» tab at the bottom — its menu opens. Add the items below to it.");
    L27:
        r10.add(UItem.asShadow(r16));
        if (isChatsTab() == false) goto L30;
        r10.add(UItem.asHeader(IosgramConfig.t("Добавить ботов и ссылки", "Add Bots and Links")));
        r10.add(EntryRow.Factory.of(new IosgramChatMenu.Entry("b", "add", IosgramConfig.t("Добавить бота…", "Add Bot…")), this, true).setId(3));
        r10.add(EntryRow.Factory.of(new IosgramChatMenu.Entry("l", "add", IosgramConfig.t("Добавить ссылку…", "Add Link…")), this, true).setId(4));
        r10.add(UItem.asShadow(IosgramConfig.t("Бот открывает своё мини-приложение, если оно есть, иначе — чат с ботом. Разделы настроек — в меню вкладки «Настройки».", "A bot opens its mini app if it has one, otherwise the chat with it. Settings sections are in the «Settings» tab menu.")));
    L49:
        if (this.entries.isEmpty() == true) goto L79;
        r10.add(UItem.asButton(5, IosgramConfig.t("Убрать все пункты", "Remove All Items")).red());
        r10.add(UItem.asShadow(null));
        return;
    L79:
        return;
    L30:
        Iterator<IosgramChatMenu.Entry> r17 = IosgramChatMenu.tabPalette(this.tab).iterator();
    L32:
        if (r17.hasNext() == false) goto L42;
        IosgramChatMenu.Entry r6 = r17.next();
        if (this.entries.contains(r6) == true) goto L32;
        if (r2 == 0) goto L37;
    L41:
        r10.add(EntryRow.Factory.of(r6, this, true));
        goto L32
    L37:
        if ("settings".equals(this.tab) == false) goto L39;
        String r4 = IosgramConfig.t("Добавить разделы настроек", "Add Settings Sections");
    L40:
        r10.add(UItem.asHeader(r4));
        r2 = 1;
        goto L41
    L39:
        r4 = IosgramConfig.t("Добавить в меню", "Add to Menu");
        goto L40
    L42:
        if (r2 == 0) goto L49;
        if ("settings".equals(this.tab) == false) goto L46;
        String r18 = IosgramConfig.t("Открывают нужный раздел настроек сразу из меню вкладки. Список аккаунтов остаётся в начале меню.", "Open a settings section right from the tab menu. The accounts stay at the top of the menu.");
    L47:
        r10.add(UItem.asShadow(r18));
        goto L49
    L46:
        r18 = IosgramConfig.t("Действия этого экрана — без лишних переходов.", "Actions of this screen — without extra steps.");
        goto L47
    L26:
        r16 = IosgramConfig.t("Пункты появляются в меню, которое открывается удержанием вкладки «" + r15 + "». Тяните за «≡», чтобы поменять порядок; «−» убирает пункт.", "The items appear in the menu opened by holding the «" + r15 + "» tab. Drag «≡» to reorder; «−» removes an item.");
        goto L27
    L52:
        r10.add(UItem.asShadow(IosgramConfig.t("Меню появляется, если удерживать чат в списке. Тяните за «≡», чтобы поменять порядок; «−» убирает пункт. Пункты, которые к чату не подходят, в нём не показываются.", "The menu appears when you hold a chat in the list. Drag «≡» to reorder; «−» removes an item. Items that don't apply to a chat are not shown for it.")));
        boolean r19 = false;
    L54:
        if (r2 >= IosgramChatMenu.ACTIONS.size()) goto L61;
        IosgramChatMenu.Entry r7 = IosgramChatMenu.Entry.action(IosgramChatMenu.ACTIONS.get(r2));
        if (this.entries.contains(r7) == true) goto L60;
        if (r19 == true) goto L59;
        r10.add(UItem.asHeader(IosgramConfig.t("Добавить в меню", "Add to Menu")));
        r19 = true;
    L59:
        r10.add(EntryRow.Factory.of(r7, this, true));
    L60:
        r2 = r2 + 1;
        goto L54
    L61:
        if (r19 == false) goto L64;
        r10.add(UItem.asShadow(IosgramConfig.t("Статистика, скачивание диалога, архив, очистка, профиль, ссылка — то, что можно сделать с чатом, не открывая его.", "Statistics, chat download, archive, clearing, profile, link — what you can do with a chat without opening it.")));
    L64:
        if (IosgramChatMenu.isCustom() == false) goto L80;
        r10.add(UItem.asButton(5, IosgramConfig.t("Вернуть стандартное меню", "Restore Default Menu")).red());
        r10.add(UItem.asShadow(null));
        return;
    }

    private void save(boolean r4) {
        if (this.mode != 1) goto L5;
        IosgramChatMenu.saveTab(this.tab, this.entries);
    L6:
        if (r4 == true) goto L8;
        return;
    L8:
        if (this.listView != null) goto L10;
        return;
    L10:
        if (this.listView.adapter == null) goto L15;
        this.listView.adapter.update(true);
        return;
    L15:
        return;
    L5:
        IosgramChatMenu.save(this.entries);
        goto L6
    }

    private int maxEntries() {
        if (this.mode != 1) goto L6;
        return 12;
    L6:
        return 16;
    }

    void add(IosgramChatMenu.Entry r5) {
        if (r5 != null) goto L4;
        return;
    L4:
        if ("add".equals(r5.key) == false) goto L14;
        if ("b".equals(r5.kind) == false) goto L10;
        askBot();
        return;
    L10:
        if ("l".equals(r5.kind) == false) goto L22;
        askLink();
        return;
    L22:
        return;
    L14:
        if (this.entries.contains(r5) == false) goto L17;
        return;
    L17:
        if (this.entries.size() < maxEntries()) goto L20;
        BulletinFactory.of(this).createSimpleBulletin(R$raw.error, IosgramConfig.t("В меню может быть не больше " + maxEntries() + " пунктов", "The menu can hold up to " + maxEntries() + " items")).show();
        return;
    L20:
        this.entries.add(r5);
        save(true);
    }

    void remove(IosgramChatMenu.Entry r3, View r4) {
        if (this.mode != 0) goto L11;
        if (this.entries.size() > 1) goto L11;
        if (r4 == null) goto L8;
        AndroidUtilities.shakeViewSpring(r4, -4.0f);
    L8:
        BulletinFactory.of(this).createSimpleBulletin(R$raw.error, IosgramConfig.t("В меню должен остаться хотя бы один пункт", "Keep at least one item in the menu")).show();
        return;
    L11:
        if (this.entries.remove(r3) == false) goto L14;
        save(true);
        return;
    }

    protected void onClick(UItem r1, View r2, int r3, float r4, float r5) {
        if (this.mode != 2) goto L11;
        if (r1.id < 100) goto L11;
        if (r1.id >= (IosgramChatMenu.MENU_TABS.size() + 100)) goto L11;
        presentFragment(new IosgramChatMenuActivity(1, IosgramChatMenu.MENU_TABS.get(r1.id - 100)));
        return;
    L11:
        if (r1.id == 5) goto L13;
        return;
    L13:
        if (this.mode != 1) goto L15;
        IosgramChatMenu.saveTab(this.tab, null);
        this.entries.clear();
    L17:
        if (this.listView != null) goto L19;
        return;
    L19:
        if (this.listView.adapter == null) goto L24;
        this.listView.adapter.update(true);
        return;
    L24:
        return;
    L15:
        IosgramChatMenu.reset();
        this.entries.clear();
        this.entries.addAll(IosgramChatMenu.stock());
        goto L17
    }

    private EditTextBoldCursor field(Context r4, String r5, int r6) {
        EditTextBoldCursor r0 = new EditTextBoldCursor(r4);
        IosFonts.textViewSetTextSize(r0, 1, 17.0f);
        IosFonts.textViewSetTypeface(r0, IosFonts.regular());
        r0.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        r0.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, getResourceProvider()));
        r0.setHint(r5);
        r0.setSingleLine(true);
        r0.setInputType(r6);
        r0.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, getResourceProvider()));
        r0.setCursorSize(AndroidUtilities.dp(20.0f));
        r0.setCursorWidth(1.5f);
        GradientDrawable r3 = new GradientDrawable();
        r3.setCornerRadius(AndroidUtilities.dp(10.0f));
        if (Theme.isCurrentThemeDark() == false) goto L5;
        int r7 = -13882322;
    L6:
        r3.setColor(r7);
        r0.setBackground(r3);
        r0.setPadding(AndroidUtilities.dp(12.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(10.0f));
        return r0;
    L5:
        r7 = -1052684;
        goto L6
    }

    private AlertDialog askFields(String r16, String r17, final EditTextBoldCursor[] r18, String r19, final Validator r20) {
        Activity r1 = getParentActivity();
        if (r1 != null) goto L5;
        return null;
    L5:
        LinearLayout r3 = new LinearLayout(r1);
        r3.setOrientation(1);
        int r6 = 0;
    L7:
        if (r6 >= r18.length) goto L21;
        EditTextBoldCursor r7 = r18[r6];
        if (r6 != (r18.length - 1)) goto L11;
        int r8 = 6;
    L12:
        r7.setImeOptions(r8);
        EditTextBoldCursor r9 = r18[r6];
        if (r6 != 0) goto L15;
        float r10 = 6.0f;
    L16:
        float r12 = r10;
        if (r6 != (r18.length - 1)) goto L19;
        float r11 = 4.0f;
    L20:
        r3.addView(r9, LayoutHelper.createLinear(-1, -2, 22.0f, r12, 22.0f, r11));
        r6 = r6 + 1;
        goto L7
    L19:
        r11 = 0.0f;
        goto L20
    L15:
        r10 = 8.0f;
        goto L16
    L11:
        r8 = 5;
        goto L12
    L21:
        final AlertDialog[] r13 = {r1};
        final Runnable r14 = new IosgramChatMenuActivity$$ExternalSyntheticLambda2(r18, r20, r13);
        final AlertDialog r2 = new AlertDialog.Builder(r1, getResourceProvider()).setTitle(r16).setMessage(r17).setView(r3).setPositiveButton(r19, null).setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null).create();
        r2.setOnShowListener(new IosgramChatMenuActivity$$ExternalSyntheticLambda3(r2, r14, r18));
        r18[r18.length - 1].setOnEditorActionListener(new IosgramChatMenuActivity$$ExternalSyntheticLambda4(r14));
        showDialog(r2);
        return r2;
    }

    static /* synthetic */ void lambda$askFields$1(EditTextBoldCursor[] r4, Validator r5, AlertDialog[] r6) {
        String[] r0 = new String[r4.length];
        int r2 = 0;
    L4:
        if (r2 >= r4.length) goto L11;
        if (r4[r2].getText() != null) goto L8;
        String r3 = "";
    L9:
        r0[r2] = r3;
        r2 = r2 + 1;
        goto L4
    L8:
        r3 = r4[r2].getText().toString().trim();
        goto L9
    L11:
        if (r5.done(r0) == false) goto L19;
        AlertDialog r7 = r6[0];
        if (r7 == null) goto L20;
        r7.dismiss();
        return;
    L20:
        return;
    }

    static /* synthetic */ void lambda$askFields$3(AlertDialog r0, final Runnable r1, EditTextBoldCursor[] r2, DialogInterface r3) {
        View r4 = r0.getButton(-1);
        if (r4 == null) goto L5;
        r4.setOnClickListener(new IosgramChatMenuActivity$$ExternalSyntheticLambda6(r1));
    L5:
        r2[0].requestFocus();
        AndroidUtilities.showKeyboard(r2[0]);
    }

    static /* synthetic */ void lambda$askFields$2(Runnable r0, View r1) {
        r0.run();
    }

    static /* synthetic */ boolean lambda$askFields$4(Runnable r0, TextView r1, int r2, KeyEvent r3) {
        if (r2 != 6) goto L6;
        r0.run();
        return true;
    L6:
        return false;
    }

    private void askBot() {
        Activity r0 = getParentActivity();
        if (r0 != null) goto L5;
        return;
    L5:
        final EditTextBoldCursor r1 = field(r0, IosgramConfig.t("@имя_бота", "@bot_username"), 524289);
        final boolean[] r2 = new boolean[1];
        final AlertDialog[] r3 = new AlertDialog[1];
        r3[0] = askFields(IosgramConfig.t("Добавить бота", "Add Bot"), IosgramConfig.t("Введите имя пользователя бота.", "Enter the bot's username."), new EditTextBoldCursor[]{r1}, IosgramConfig.t("Добавить", "Add"), new IosgramChatMenuActivity$$ExternalSyntheticLambda1(this, r2, r1, r3));
    }

    private /* synthetic */ boolean lambda$askBot$6(final boolean[] r11, final EditTextBoldCursor r12, final AlertDialog[] r13, String[] r14) {
        if (r11[0] == false) goto L5;
        return false;
    L5:
        String r15 = r14[0];
        if (r15.startsWith("https://t.me/") == false) goto L9;
        r15 = r15.substring(13);
    L12:
        if (r15.startsWith("@") == false) goto L14;
        r15 = r15.substring(1);
    L14:
        int r1 = r15.indexOf(63);
        if (r1 < 0) goto L18;
        r15 = r15.substring(0, r1);
    L18:
        if (r15.endsWith("/") == false) goto L20;
        r15 = r15.substring(0, r15.length() - 1);
    L20:
        final String r8 = r15;
        if (r8.matches("[A-Za-z0-9_]{3,64}") == true) goto L24;
        AndroidUtilities.shakeViewSpring(r12, -4.0f);
        return false;
    L24:
        r11[0] = true;
        final MessagesController r6 = getMessagesController();
        r6.getUserNameResolver().resolve(r8, new IosgramChatMenuActivity$$ExternalSyntheticLambda5(this, r11, r6, r12, r8, r13));
        return false;
    L9:
        if (r15.startsWith("t.me/") == false) goto L12;
        r15 = r15.substring(5);
        goto L12
    }

    private /* synthetic */ void lambda$askBot$5(boolean[] r6, MessagesController r7, EditTextBoldCursor r8, String r9, AlertDialog[] r10, Long r11) {
        r6[0] = false;
        if (r11 != null) goto L5;
    L7:
        TLRPC.User r12 = null;
    L8:
        if (r12 != null) goto L10;
    L16:
        AndroidUtilities.shakeViewSpring(r8, -4.0f);
        BulletinFactory r5 = BulletinFactory.of(this);
        int r13 = R$raw.error;
        if (r12 != null) goto L19;
        String r14 = "Бот @" + r9 + " не найден";
        String r15 = "Bot @" + r9 + " not found";
    L20:
        r5.createSimpleBulletin(r13, IosgramConfig.t(r14, r15)).show();
        return;
    L19:
        r14 = "@" + r9 + " — не бот";
        r15 = "@" + r9 + " is not a bot";
        goto L20
    L10:
        if (r12.bot == false) goto L16;
        AndroidUtilities.hideKeyboard(r8);
        AlertDialog r16 = r10[0];
        if (r16 == null) goto L14;
        r16.dismiss();
    L14:
        add(new IosgramChatMenu.Entry("b", String.valueOf(r12.id), UserObject.getUserName(r12)));
        return;
    L5:
        if (r11.longValue() <= 0) goto L7;
        r12 = r7.getUser(r11);
        goto L8
    }

    private void askLink() {
        Activity r0 = getParentActivity();
        if (r0 != null) goto L5;
        return;
    L5:
        EditTextBoldCursor r1 = field(r0, IosgramConfig.t("Название", "Title"), 16385);
        final EditTextBoldCursor r2 = field(r0, IosgramConfig.t("https://…, t.me/… или @…", "https://…, t.me/… or @…"), 17);
        askFields(IosgramConfig.t("Добавить ссылку", "Add Link"), null, new EditTextBoldCursor[]{r1, r2}, IosgramConfig.t("Добавить", "Add"), new IosgramChatMenuActivity$$ExternalSyntheticLambda0(this, r2));
    }

    private /* synthetic */ boolean lambda$askLink$7(EditTextBoldCursor r5, String[] r6) {
        String r1 = IosgramChatMenu.normalizeLink(r6[1]);
        if (r1 != null) goto L6;
        AndroidUtilities.shakeViewSpring(r5, -4.0f);
        return false;
    L6:
        AndroidUtilities.hideKeyboard(r5);
        if (TextUtils.isEmpty(r6[0]) == false) goto L9;
        String r7 = r1;
    L10:
        add(new IosgramChatMenu.Entry("l", r1, r7));
        return true;
    L9:
        r7 = r6[0];
        goto L10
    }
}
