package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.LongSparseArray;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Locale;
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
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramHiddenPickerSheet extends BottomSheet {
    private final int account;
    private final Adapter adapter;
    private final ArrayList<TLObject> all;
    private boolean applied;
    private final Delegate delegate;
    private final TextView doneView;
    private final RecyclerListView listView;
    private String query;
    private final Root root;
    private final EditTextBoldCursor searchEdit;
    private final LongSparseArray<Boolean> selected;
    private final ArrayList<TLObject> shown;
    private final TextView subtitleView;

    private class Adapter extends RecyclerListView.SelectionAdapter {
        final /* synthetic */ IosgramHiddenPickerSheet this$0;

        /* synthetic */ Adapter(IosgramHiddenPickerSheet r1, IosgramHiddenPickerSheetIA r2) {
            this(r1);
        }

        public boolean isEnabled(RecyclerView.ViewHolder r1) {
            return true;
        }

        private Adapter(IosgramHiddenPickerSheet r1) {
            this.this$0 = r1;
        }

        public int getItemCount() {
            return IosgramHiddenPickerSheet.m3798$$Nest$fgetshown(this.this$0).size();
        }

        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup r2, int r3) {
            GroupCreateUserCell r1 = new GroupCreateUserCell(r2.getContext(), 1, 0, false);
            r1.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new RecyclerListView.Holder(r1);
        }

        public void onBindViewHolder(RecyclerView.ViewHolder r5, int r6) {
            if (r6 >= 0) goto L4;
            return;
        L4:
            if (r6 >= IosgramHiddenPickerSheet.m3798$$Nest$fgetshown(this.this$0).size()) goto L21;
            GroupCreateUserCell r7 = r5.itemView;
            TLObject r0 = (TLObject) IosgramHiddenPickerSheet.m3798$$Nest$fgetshown(this.this$0).get(r6);
            boolean r2 = true;
            if (r6 >= (IosgramHiddenPickerSheet.m3798$$Nest$fgetshown(this.this$0).size() - 1)) goto L9;
            boolean r8 = true;
        L10:
            r7.setObject(r0, null, null, r8);     // Catch: Throwable -> L15
            r7.setCheckBoxEnabled(true);     // Catch: Throwable -> L15
            if (IosgramHiddenPickerSheet.m3797$$Nest$fgetselected(this.this$0).get(IosgramHiddenPickerSheet.m3801$$Nest$smdialogId(r0)) != null) goto L13;
            r2 = false;
        L13:
            r7.setChecked(r2, false);     // Catch: Throwable -> L15
            return;
        L9:
            r8 = false;
        L15:
            th = move-exception;
            FileLog.e(th);
            return;
        }
    }

    public interface Delegate {
        void onChatsSelected(ArrayList<Long> r1);
    }

    private class Root extends FrameLayout {
        private final Path clip;
        private final RectF rect;
        final /* synthetic */ IosgramHiddenPickerSheet this$0;

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r1) {
            return true;
        }

        Root(IosgramHiddenPickerSheet r1, Context r2) {
            this.this$0 = r1;
            super(r2);
            this.clip = new Path();
            this.rect = new RectF();
            setWillNotDraw(false);
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r3, int r4) {
            int r0 = (int) (AndroidUtilities.displaySize.y * 0.92f);
            if (View.MeasureSpec.getMode(r4) == 0) goto L5;
            int r5 = (View.MeasureSpec.getSize(r4) - AndroidUtilities.statusBarHeight) - AndroidUtilities.dp(10.0f);
        L6:
            super.onMeasure(r3, View.MeasureSpec.makeMeasureSpec(Math.max(AndroidUtilities.dp(220.0f), Math.min(r0, r5)), 1073741824));
            return;
        L5:
            r5 = r0;
            goto L6
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void dispatchDraw(Canvas r6) {
            this.rect.set(0.0f, 0.0f, getWidth(), getHeight() + AndroidUtilities.dp(38.0f));
            this.clip.rewind();
            this.clip.addRoundRect(this.rect, AndroidUtilities.dp(38.0f), AndroidUtilities.dp(38.0f), Path.Direction.CW);
            r6.save();
            r6.clipPath(this.clip);
            r6.drawColor(IosgramHiddenPickerSheet.access$000(this.this$0, Theme.key_windowBackgroundWhite));
            super.dispatchDraw(r6);
            r6.restore();
        }
    }

    public static /* synthetic */ void $r8$lambda$KaIyrCyK8yq6X2HyyBJtaqNLKjo(IosgramHiddenPickerSheet r0, View r1) {
        r0.lambda$new$0(r1);
    }

    public static /* synthetic */ void $r8$lambda$hrzAUWnJGlTHarx3CsiH0Lq01vk(IosgramHiddenPickerSheet r0, View r1, int r2) {
        r0.lambda$new$2(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$kmUwdYdvE8gDf4GqE6VbkGIyLxU(IosgramHiddenPickerSheet r0, ArrayList r1) {
        r0.lambda$apply$3(r1);
    }

    public static /* synthetic */ void $r8$lambda$op4JGFeze2WvClp6jYXWUWFu4bo(IosgramHiddenPickerSheet r0, View r1) {
        r0.lambda$new$1(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetsearchEdit, reason: not valid java name */
    static /* bridge */ /* synthetic */ EditTextBoldCursor m3796$$Nest$fgetsearchEdit(IosgramHiddenPickerSheet r0) {
        return r0.searchEdit;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetselected, reason: not valid java name */
    static /* bridge */ /* synthetic */ LongSparseArray m3797$$Nest$fgetselected(IosgramHiddenPickerSheet r0) {
        return r0.selected;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetshown, reason: not valid java name */
    static /* bridge */ /* synthetic */ ArrayList m3798$$Nest$fgetshown(IosgramHiddenPickerSheet r0) {
        return r0.shown;
    }

    /* JADX INFO: renamed from: -$$Nest$fputquery, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3799$$Nest$fputquery(IosgramHiddenPickerSheet r0, String r1) {
        r0.query = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$mfilter, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3800$$Nest$mfilter(IosgramHiddenPickerSheet r0) {
        r0.filter();
    }

    /* JADX INFO: renamed from: -$$Nest$smdialogId, reason: not valid java name */
    static /* bridge */ /* synthetic */ long m3801$$Nest$smdialogId(TLObject r2) {
        return dialogId(r2);
    }

    static /* synthetic */ int access$000(IosgramHiddenPickerSheet r0, int r1) {
        return r0.getThemedColor(r1);
    }

    public IosgramHiddenPickerSheet(Context r22, int r23, Theme.ResourcesProvider r24, Delegate r25) {
        super(r22, true, r24);
        this.all = new ArrayList();
        this.shown = new ArrayList();
        this.selected = new LongSparseArray();
        this.query = "";
        this.account = r23;
        this.delegate = r25;
        fixNavigationBar(getThemedColor(Theme.key_windowBackgroundWhite));
        loadChats();
        Root r4 = new Root(this, r22);
        this.root = r4;
        this.containerView = r4;
        FrameLayout r5 = new FrameLayout(r22);
        TextView r6 = headerButton(r22, IosgramConfig.t("Отмена", "Cancel"), false);
        r6.setOnClickListener(new IosgramHiddenPickerSheet$$ExternalSyntheticLambda1(this));
        r5.addView(r6, LayoutHelper.createFrame(-2, -1.0f, 19, 6.0f, 0.0f, 0.0f, 0.0f));
        TextView r7 = headerButton(r22, IosgramConfig.t("Готово", "Done"), true);
        this.doneView = r7;
        r7.setOnClickListener(new IosgramHiddenPickerSheet$$ExternalSyntheticLambda2(this));
        r5.addView(r7, LayoutHelper.createFrame(-2, -1.0f, 21, 0.0f, 0.0f, 6.0f, 0.0f));
        LinearLayout r8 = new LinearLayout(r22);
        r8.setOrientation(1);
        r8.setGravity(17);
        TextView r9 = new TextView(r22);
        IosFonts.textViewSetTypeface(r9, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r9, 1, 17.0f);
        r9.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        r9.setGravity(17);
        r9.setText(IosgramConfig.t("Добавить чаты", "Add Chats"));
        TextView r11 = new TextView(r22);
        this.subtitleView = r11;
        IosFonts.textViewSetTypeface(r11, IosFonts.regular());
        IosFonts.textViewSetTextSize(r11, 1, 13.0f);
        r11.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        r11.setGravity(17);
        r8.addView(r9, LayoutHelper.createLinear(-2, -2, 1));
        r8.addView(r11, LayoutHelper.createLinear(-2, -2, 1));
        r5.addView(r8, LayoutHelper.createFrame(-2, -2, 17));
        r4.addView(r5, LayoutHelper.createFrame(-1, 56.0f, 48, 0.0f, 8.0f, 0.0f, 0.0f));
        FrameLayout r10 = new FrameLayout(r22);
        GradientDrawable r12 = new GradientDrawable();
        r12.setCornerRadius(AndroidUtilities.dp(18.0f));
        if (Theme.isCurrentThemeDark() == false) goto L5;
        int r13 = -13882322;
    L6:
        r12.setColor(r13);
        r10.setBackground(r12);
        ImageView r14 = new ImageView(r22);
        r14.setImageDrawable(new IosgramMusicGlyph(13, 16, -7434605).setStrokeUnits(2.4f));
        r14.setScaleType(ImageView.ScaleType.CENTER);
        r10.addView(r14, LayoutHelper.createFrame(18, 18.0f, 19, 12.0f, 0.0f, 0.0f, 0.0f));
        EditTextBoldCursor r15 = new EditTextBoldCursor(r22);
        this.searchEdit = r15;
        IosFonts.textViewSetTextSize(r15, 1, 17.0f);
        IosFonts.textViewSetTypeface(r15, IosFonts.regular());
        r15.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        r15.setHintTextColor(-7434605);
        r15.setHint(IosgramConfig.t("Поиск", "Search"));
        r15.setSingleLine(true);
        r15.setBackground(null);
        r15.setPadding(0, 0, 0, 0);
        r15.setCursorColor(IosColors.accent());
        r15.setCursorSize(AndroidUtilities.dp(19.0f));
        r15.setCursorWidth(1.5f);
        r15.setImeOptions(3);
        r15.setInputType(524289);
        r15.addTextChangedListener(new AnonymousClass1(this));
        r10.addView(r15, LayoutHelper.createFrame(-1, -1.0f, 3, 36.0f, 0.0f, 12.0f, 0.0f));
        r4.addView(r10, LayoutHelper.createFrame(-1, 36.0f, 48, 16.0f, 66.0f, 16.0f, 0.0f));
        View r16 = new RecyclerListView(r22, r24);
        this.listView = r16;
        r16.setLayoutManager(new LinearLayoutManager(r22));
        r16.setVerticalScrollBarEnabled(false);
        Adapter r2 = new Adapter(this, null);
        this.adapter = r2;
        r16.setAdapter(r2);
        r16.setOnItemClickListener(new IosgramHiddenPickerSheet$$ExternalSyntheticLambda3(this));
        r16.setOnScrollListener(new AnonymousClass2(this));
        r4.addView(r16, LayoutHelper.createFrame(-1, -1.0f, 48, 0.0f, 112.0f, 0.0f, 0.0f));
        TextView r3 = new TextView(r22);
        IosFonts.textViewSetTypeface(r3, IosFonts.regular());
        IosFonts.textViewSetTextSize(r3, 1, 15.0f);
        r3.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        r3.setGravity(17);
        r3.setPadding(AndroidUtilities.dp(32.0f), 0, AndroidUtilities.dp(32.0f), 0);
        r3.setText(IosgramConfig.t("Нет чатов", "No chats"));
        r4.addView(r3, LayoutHelper.createFrame(-1, 120.0f, 48, 0.0f, 140.0f, 0.0f, 0.0f));
        r16.setEmptyView(r3);
        filter();
        updateHeader();
        return;
    L5:
        r13 = -1447445;
        goto L6
    }

    private /* synthetic */ void lambda$new$0(View r1) {
        dismiss();
    }

    private /* synthetic */ void lambda$new$1(View r1) {
        apply();
    }

    private /* synthetic */ void lambda$new$2(View r6, int r7) {
        if (r7 >= 0) goto L4;
        return;
    L4:
        if (r7 < this.shown.size()) goto L6;
        return;
    L6:
        if ((r6 instanceof GroupCreateUserCell) == false) goto L21;
        long r0 = dialogId(this.shown.get(r7));
        if (r0 != 0) goto L10;
        return;
    L10:
        if (this.selected.get(r0) != null) goto L12;
        boolean r8 = true;
    L13:
        LongSparseArray<Boolean> r3 = this.selected;
        if (r8 == false) goto L16;
        r3.put(r0, Boolean.TRUE);
    L17:
        ((GroupCreateUserCell) r6).setChecked(r8, true);
        updateHeader();
        return;
    L16:
        r3.remove(r0);
        goto L17
    L12:
        r8 = false;
        goto L13
    }

    private static long dialogId(TLObject r2) {
        if ((r2 instanceof TLRPC.User) == false) goto L7;
        return ((TLRPC.User) r2).id;
    L7:
        if ((r2 instanceof TLRPC.Chat) == true) goto L9;
        return 0;
    L9:
        return -((TLRPC.Chat) r2).id;
    }

    private void loadChats() {
        MessagesController r0 = MessagesController.getInstance(this.account);     // Catch: Throwable -> L27
        long r1 = UserConfig.getInstance(this.account).getClientUserId();     // Catch: Throwable -> L27
        ArrayList r3 = new ArrayList(r0.getAllDialogs());     // Catch: Throwable -> L27
        int r4 = 0;
    L3:
        if (r4 >= r3.size()) goto L26;
        TLRPC.Dialog r5 = (TLRPC.Dialog) r3.get(r4);     // Catch: Throwable -> L27
        if (r5 == null) goto L25;
        if (DialogObject.isEncryptedDialog(r5.id) == true) goto L25;
        if (DialogObject.isFolderDialogId(r5.id) == true) goto L25;
        if (r5.id == r1) goto L25;
        if (IosgramHiddenChats.isHidden(this.account, r5.id) == true) goto L25;
        if (DialogObject.isUserDialog(r5.id) == false) goto L22;
        TLObject r6 = r0.getUser(Long.valueOf(r5.id));     // Catch: Throwable -> L27
        if (r6 == null) goto L25;
        if (UserObject.isUserSelf(r6) == true) goto L25;
        this.all.add(r6);     // Catch: Throwable -> L27
        goto L25
    L22:
        TLObject r7 = r0.getChat(Long.valueOf(-r5.id));     // Catch: Throwable -> L27
        if (r7 == null) goto L25;
        this.all.add(r7);     // Catch: Throwable -> L27
    L25:
        r4 = r4 + 1;
        goto L3
    L26:
        return;
    L27:
        th = move-exception;
        FileLog.e(th);
    }

    private void filter() {
        this.shown.clear();
        if (TextUtils.isEmpty(this.query) == false) goto L5;
        this.shown.addAll(this.all);
    L32:
        this.adapter.notifyDataSetChanged();
        return;
    L5:
        String r0 = this.query.toLowerCase(Locale.ROOT);
        String r1 = LocaleController.getInstance().getTranslitString(r0);
        Iterator<TLObject> r2 = this.all.iterator();
    L7:
        if (r2.hasNext() == false) goto L32;
        TLRPC.User r3 = (TLObject) r2.next();
        if ((r3 instanceof TLRPC.User) == false) goto L11;
        TLRPC.User r4 = r3;
        String r5 = ContactsController.formatName(r4.first_name, r4.last_name);
        String r6 = UserObject.getPublicUsername(r4);
    L12:
        String r7 = "";
        if (r5 != null) goto L15;
        String r8 = "";
    L16:
        if (r6 == null) goto L19;
        r7 = r6.toLowerCase(Locale.ROOT);
    L19:
        if (r8.contains(r0) == true) goto L31;
        if (r0.startsWith("@") == false) goto L23;
        String r9 = r0.substring(1);
    L25:
        if (r7.contains(r9) == true) goto L31;
        if (r1 == null) goto L7;
        if (r1.equals(r0) == true) goto L7;
        if (r8.contains(r1) == false) goto L7;
    L23:
        r9 = r0;
    L31:
        this.shown.add(r3);
        goto L7
    L15:
        r8 = r5.toLowerCase(Locale.ROOT);
        goto L16
    L11:
        TLRPC.Chat r10 = (TLRPC.Chat) r3;
        r5 = r10.title;
        r6 = ChatObject.getPublicUsername(r10);
        goto L12
    }

    private void updateHeader() {
        int r0 = this.selected.size();
        TextView r1 = this.subtitleView;
        boolean r2 = false;
        if (r0 != 0) goto L5;
        String r3 = IosgramConfig.t("Выберите чаты", "Select chats");
    L6:
        r1.setText(r3);
        TextView r4 = this.doneView;
        if (r0 <= 0) goto L9;
        r2 = true;
    L9:
        r4.setEnabled(r2);
        TextView r5 = this.doneView;
        if (r0 <= 0) goto L12;
        float r6 = 1.0f;
    L13:
        r5.setAlpha(r6);
        return;
    L12:
        r6 = 0.4f;
        goto L13
    L5:
        r3 = LocaleController.formatPluralString("Chats", r0, new Object[0]);
        goto L6
    }

    private void apply() {
        if (this.applied == false) goto L5;
        return;
    L5:
        if (this.selected.size() == 0) goto L14;
        this.applied = true;
        final ArrayList r0 = new ArrayList();
        int r1 = 0;
    L8:
        if (r1 >= this.selected.size()) goto L10;
        r0.add(Long.valueOf(this.selected.keyAt(r1)));
        r1 = r1 + 1;
        goto L8
    L10:
        AndroidUtilities.hideKeyboard(this.searchEdit);
        dismiss();
        AndroidUtilities.runOnUIThread(new IosgramHiddenPickerSheet$$ExternalSyntheticLambda0(this, r0), 250);
        return;
    }

    private /* synthetic */ void lambda$apply$3(ArrayList r1) {
        Delegate r0 = this.delegate;     // Catch: Throwable -> L6
        if (r0 == null) goto L11;
        r0.onChatsSelected(r1);     // Catch: Throwable -> L6
        return;
    L11:
        return;
    L6:
        th = move-exception;
        FileLog.e(th);
    }

    private TextView headerButton(Context r2, String r3, boolean r4) {
        TextView r1 = new TextView(r2);
        if (r4 == false) goto L5;
        Typeface r5 = IosFonts.semibold();
    L6:
        IosFonts.textViewSetTypeface(r1, r5);
        IosFonts.textViewSetTextSize(r1, 1, 17.0f);
        r1.setTextColor(IosColors.accent());
        r1.setGravity(17);
        r1.setPadding(AndroidUtilities.dp(12.0f), 0, AndroidUtilities.dp(12.0f), 0);
        r1.setText(r3);
        r1.setBackground(Theme.createRadSelectorDrawable(Theme.multAlpha(IosColors.accent(), 0.12f), 18, 18));
        return r1;
    L5:
        r5 = IosFonts.regular();
        goto L6
    }

    protected boolean canDismissWithSwipe() {
        return !this.listView.canScrollVertically(-1);
    }
}
