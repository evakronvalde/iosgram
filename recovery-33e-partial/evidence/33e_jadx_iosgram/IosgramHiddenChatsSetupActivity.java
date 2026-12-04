package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.GradientDrawable;
import android.text.method.PasswordTransformationMethod;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R$drawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.SimpleActionBar;
import org.telegram.ui.ActionBar.SimpleActionBarDoneButton;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.EditTextCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosStrings;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramHiddenChatsSetupActivity extends UniversalFragment {
    private static final int DONE = 1;
    private static final int ID_ACCEPT_RULES = 2;
    private static final int IOS_GRAY = -7434605;
    private static final int IOS_GREEN = -13577896;
    private static final int STEP_PHRASE = 1;
    private static final int STEP_PRACTICE = 2;
    private static final int STEP_RULES = 0;
    private boolean creating;
    private SimpleActionBarDoneButton doneButton;
    private EditTextCell phraseCell;
    private String practicePhrase;
    private PracticeView practiceView;
    private EditTextCell repeatCell;
    private int step;

    private class PracticeView extends LinearLayout {
        private final FrameLayout capsule;
        final ImageView clear;
        final EditText field;
        final TextView status;
        final /* synthetic */ IosgramHiddenChatsSetupActivity this$0;

        public static /* synthetic */ void $r8$lambda$5pwCKHcLInFRf9yvglHDAe4iKVs(PracticeView r0, View r1) {
            r0.lambda$new$0(r1);
        }

        public static /* synthetic */ boolean $r8$lambda$uu7JHKKU47mims_8ExmBrJ217zY(PracticeView r0, View r1) {
            return r0.lambda$new$1(r1);
        }

        /* JADX INFO: renamed from: -$$Nest$mupdateClear, reason: not valid java name */
        static /* bridge */ /* synthetic */ void m3795$$Nest$mupdateClear(PracticeView r0) {
            r0.updateClear();
        }

        PracticeView(final IosgramHiddenChatsSetupActivity r18, Context r19) {
            this.this$0 = r18;
            super(r19);
            setOrientation(1);
            setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(14.0f));
            FrameLayout r4 = new FrameLayout(r19);
            this.capsule = r4;
            ImageView r5 = new ImageView(r19);
            r5.setImageResource(R$drawable.ios_components_search_bar_loupe);
            r5.setScaleType(ImageView.ScaleType.CENTER);
            r5.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), PorterDuff.Mode.SRC_IN));
            r4.addView(r5, LayoutHelper.createFrame(24, 24.0f, 19, 10.0f, 0.0f, 0.0f, 0.0f));
            EditText r6 = new EditText(r19);
            this.field = r6;
            r6.setBackground(null);
            r6.setSingleLine(true);
            IosFonts.textViewSetTypeface(r6, IosFonts.regular());
            IosFonts.textViewSetTextSize(r6, 1, 17.0f);
            r6.setHint(IosgramConfig.t("Поиск", "Search"));
            r6.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            r6.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            r6.setPadding(0, 0, 0, 0);
            r6.setInputType(524433);
            r6.setImeOptions(268435459);
            r6.addTextChangedListener(new AnonymousClass1(this, r18));
            r4.addView(r6, LayoutHelper.createFrame(-1, -1.0f, 19, 40.0f, 0.0f, 40.0f, 0.0f));
            ImageView r1 = new ImageView(r19);
            this.clear = r1;
            r1.setImageResource(R$drawable.ios_components_search_bar_clear);
            r1.setScaleType(ImageView.ScaleType.CENTER);
            r1.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), PorterDuff.Mode.SRC_IN));
            r1.setOnClickListener(new IosgramHiddenChatsSetupActivity$PracticeView$$ExternalSyntheticLambda0(this));
            r1.setOnLongClickListener(new IosgramHiddenChatsSetupActivity$PracticeView$$ExternalSyntheticLambda1(this));
            r4.addView(r1, LayoutHelper.createFrame(40, 40.0f, 21, 0.0f, 0.0f, 2.0f, 0.0f));
            GradientDrawable r2 = new GradientDrawable();
            r2.setCornerRadius(AndroidUtilities.dp(22.0f));
            r2.setColor(Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), 0.08f));
            r4.setBackground(r2);
            addView(r4, LayoutHelper.createLinear(-1, 44));
            TextView r3 = new TextView(r19);
            this.status = r3;
            IosFonts.textViewSetTypeface(r3, IosFonts.regular());
            IosFonts.textViewSetTextSize(r3, 1, 14.0f);
            addView(r3, LayoutHelper.createLinear(-1, -2, 4.0f, 10.0f, 4.0f, 0.0f));
            reset();
        }

        private /* synthetic */ void lambda$new$0(View r2) {
            this.field.setText("");
            setStatus(IosgramConfig.t("Это обычное нажатие — оно только очищает поле. Введите фразу ещё раз и удержите маленький крестик «✕».", "That was a tap — it only clears the field. Type the phrase again and hold the small cross «✕»."), true);
        }

        private /* synthetic */ boolean lambda$new$1(View r4) {
            String r5 = this.field.getText().toString().trim();
            this.field.setText("");
            if (IosgramHiddenChatsSetupActivity.m3791$$Nest$fgetpracticePhrase(this.this$0) != null) goto L5;
        L9:
            AndroidUtilities.shakeViewSpring(this.capsule, 6.0f);
            setStatus(IosgramConfig.t("Это не та фраза. В настоящем поиске поле просто очистилось бы. Попробуйте ещё раз.", "That's not the phrase. In the real search the field would just clear. Try again."), true);
        L10:
            return true;
        L5:
            if (IosgramHiddenChatsSetupActivity.m3791$$Nest$fgetpracticePhrase(this.this$0).equals(r5) == false) goto L9;
            performHapticFeedback(0);     // Catch: Throwable -> L11
        L8:
            setStatus(IosgramConfig.t("Получилось. Сохраняем фразу…", "That's it. Saving the phrase…"), false);
            IosgramHiddenChatsSetupActivity.m3792$$Nest$mcreateAfterPractice(this.this$0);
            goto L10
        }

        void reset() {
            this.field.setText("");
            setStatus(IosgramConfig.t("Введите только что заданную фразу и удержите маленький крестик «✕» справа.", "Type the phrase you just set and hold the small cross «✕» on the right."), false);
            updateClear();
        }

        void setStatus(CharSequence r2, boolean r3) {
            this.status.setText(r2);
            TextView r1 = this.status;
            if (r3 == false) goto L5;
            int r4 = Theme.key_text_RedRegular;
        L6:
            r1.setTextColor(Theme.getColor(r4));
            return;
        L5:
            r4 = Theme.key_windowBackgroundWhiteGrayText;
            goto L6
        }

        private void updateClear() {
            int r1 = 0;
            if (this.field.length() <= 0) goto L5;
            boolean r0 = true;
        L6:
            ImageView r2 = this.clear;
            if (r0 == true) goto L9;
            r1 = 4;
        L9:
            r2.setVisibility(r1);
            return;
        L5:
            r0 = false;
            goto L6
        }
    }

    public static /* synthetic */ boolean $r8$lambda$6r3Deg0GOcQ2VtCg_PUtp6vBnhU(IosgramHiddenChatsSetupActivity r0, TextView r1, int r2, KeyEvent r3) {
        return r0.lambda$createView$0(r1, r2, r3);
    }

    /* JADX INFO: renamed from: $r8$lambda$9BFk84ZX2-TQOMhxDBw6wfci2cA, reason: not valid java name */
    public static /* synthetic */ void m3789$r8$lambda$9BFk84ZX2TQOMhxDBw6wfci2cA(IosgramHiddenChatsSetupActivity r0, int r1) {
        r0.lambda$createAfterPractice$5(r1);
    }

    public static /* synthetic */ void $r8$lambda$E7sI3XF93Bs3ZucvS3USvvPJUVE(IosgramHiddenChatsSetupActivity r0) {
        r0.lambda$applyStep$1();
    }

    public static /* synthetic */ void $r8$lambda$H4gjD1CF9sOrJpJ0_v8c3cyhg4k(IosgramHiddenChatsSetupActivity r0) {
        r0.lambda$onResume$3();
    }

    /* JADX INFO: renamed from: $r8$lambda$sklr2XDhgC-jALxfd1KN29Rpgzc, reason: not valid java name */
    public static /* synthetic */ void m3790$r8$lambda$sklr2XDhgCjALxfd1KN29Rpgzc(IosgramHiddenChatsSetupActivity r0) {
        r0.lambda$applyStep$2();
    }

    /* JADX INFO: renamed from: -$$Nest$fgetpracticePhrase, reason: not valid java name */
    static /* bridge */ /* synthetic */ String m3791$$Nest$fgetpracticePhrase(IosgramHiddenChatsSetupActivity r0) {
        return r0.practicePhrase;
    }

    /* JADX INFO: renamed from: -$$Nest$mcreateAfterPractice, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3792$$Nest$mcreateAfterPractice(IosgramHiddenChatsSetupActivity r0) {
        r0.createAfterPractice();
    }

    /* JADX INFO: renamed from: -$$Nest$mprocessDone, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3793$$Nest$mprocessDone(IosgramHiddenChatsSetupActivity r0) {
        r0.processDone();
    }

    /* JADX INFO: renamed from: -$$Nest$mupdateDone, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3794$$Nest$mupdateDone(IosgramHiddenChatsSetupActivity r0) {
        r0.updateDone();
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

    public IosgramHiddenChatsSetupActivity() {
        this.step = 0;
    }

    public static CharSequence title() {
        return IosgramConfig.t("Скрытые чаты", "Hidden Chats");
    }

    public static CharSequence hintText() {
        return IosgramConfig.t("Новое: скрытые чаты. Задайте фразу — чаты откроются, если ввести её в поиске и удержать маленький крестик «✕» в поле поиска.", "New: hidden chats. Set a phrase — the chats open when you type it in search and hold the small cross «✕» in the search field.");
    }

    public static String gestureText() {
        return IosgramConfig.t("Введите фразу в поиске чатов и удержите маленький крестик «✕» справа в поле поиска.", "Type the phrase in chat search and hold the small cross «✕» on the right of the search field.");
    }

    private static Object[][] rules() {
        if (IosgramConfig.isRussian() == false) goto L7;
        return new Object[][]{new Object[]{Integer.valueOf(R$drawable.ios_item_list_icons_key), -10593050, "Как открыть", "Введите фразу в поиске чатов и удержите маленький крестик «✕» справа в поле поиска. Сама по себе фраза ничего не открывает — это обычный поиск. Если удержать крестик с другим текстом, поле просто очистится."}, new Object[]{Integer.valueOf(R$drawable.ios_item_list_icons_eyeslash), -16087809, "Что происходит со скрытыми чатами", "Они пропадают из списка чатов, поиска, счётчика непрочитанных и уведомлений. Звонки от них сбрасываются беззвучно, пока вы не в режиме скрытых чатов. В обычном поиске такой собеседник выглядит как незнакомый аккаунт без переписки."}, new Object[]{Integer.valueOf(R$drawable.ios_item_list_icons_privacy), -24822, "Когда они закрываются", "Когда вы уходите с экрана скрытых чатов кнопкой «Назад», при блокировке экрана, сне устройства и через 5 минут бездействия. Чтобы вернуться — снова введите фразу и удержите маленький крестик «✕»."}, new Object[]{Integer.valueOf(R$drawable.ios_item_list_icons_warning), -47814, "Фразу нельзя восстановить", "Фраза нигде не хранится. Если вы её забудете, чаты этого набора останутся скрытыми на этом устройстве навсегда — даже после выхода из аккаунта и повторного входа. Чтобы вернуть чат в общий список, откройте набор, удержите чат и выберите «Вернуть в список чатов»."}, new Object[]{Integer.valueOf(R$drawable.ios_item_list_icons_multiple), -13577896, "Несколько фраз", "Каждая фраза открывает свой набор чатов. Новая фраза начинается пустой, заданные раньше продолжают работать."}, new Object[]{Integer.valueOf(R$drawable.ios_item_list_icons_devices), -7434605, "Только это устройство", "Чаты скрыты только в iOSgram на этом устройстве. В Telegram на других устройствах и в веб-версии они видны как обычно."}};
    L7:
        return new Object[][]{new Object[]{Integer.valueOf(R$drawable.ios_item_list_icons_key), -10593050, "How to open", "Type the phrase in chat search and hold the small cross «✕» on the right of the search field. The phrase alone opens nothing — it's an ordinary search. Holding the cross with any other text just clears the field."}, new Object[]{Integer.valueOf(R$drawable.ios_item_list_icons_eyeslash), -16087809, "What happens to hidden chats", "They leave the chat list, search, the unread badge and notifications. Their calls are declined silently unless you are in hidden mode. In normal search such a person looks like an unknown account with no messages."}, new Object[]{Integer.valueOf(R$drawable.ios_item_list_icons_privacy), -24822, "When they close", "When you leave the hidden chats screen with «Back», on screen lock, device sleep and after 5 minutes idle. To come back, type the phrase again and hold the small cross «✕»."}, new Object[]{Integer.valueOf(R$drawable.ios_item_list_icons_warning), -47814, "The phrase can't be recovered", "The phrase isn't stored anywhere. If you forget it, the chats of this set stay hidden on this device for good — even if you log out and log back in. To return a chat to the main list, open the set, hold the chat and choose «Return to Chat List»."}, new Object[]{Integer.valueOf(R$drawable.ios_item_list_icons_multiple), -13577896, "Several phrases", "Each phrase opens its own set of chats. A new phrase starts empty; earlier phrases keep working."}, new Object[]{Integer.valueOf(R$drawable.ios_item_list_icons_devices), -7434605, "This device only", "Chats are hidden only in iOSgram on this device. Telegram on your other devices and on the web shows them as usual."}};
    }

    static LinearLayout makeRulesLayout(Context r20, int r21) {
        LinearLayout r1 = new LinearLayout(r20);
        r1.setOrientation(1);
        float r3 = r21;
        r1.setPadding(AndroidUtilities.dp(r3), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(r3), AndroidUtilities.dp(6.0f));
        Object[][] r4 = rules();
        int r5 = 0;
    L4:
        if (r5 >= r4.length) goto L9;
        LinearLayout r6 = new LinearLayout(r20);
        r6.setOrientation(0);
        float r10 = 0.0f;
        r6.addView(new IosgramHiddenInfoView.IconSquare(r20, ((Integer) r4[r5][0]).intValue(), 0.0f, ((Integer) r4[r5][1]).intValue()), LayoutHelper.createLinear(30, 30, 48, 0, 1, 14, 0));
        LinearLayout r7 = new LinearLayout(r20);
        r7.setOrientation(1);
        TextView r8 = new TextView(r20);
        IosFonts.textViewSetTypeface(r8, IosFonts.bold());
        IosFonts.textViewSetTextSize(r8, 1, 17.0f);
        r8.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        r8.setText(IosStrings.lowerServerText((String) r4[r5][2]));
        TextView r9 = new TextView(r20);
        IosFonts.textViewSetTypeface(r9, IosFonts.regular());
        IosFonts.textViewSetTextSize(r9, 1, 15.0f);
        r9.setLineSpacing(AndroidUtilities.dp(1.5f), 1.0f);
        r9.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        r9.setText(IosStrings.lowerServerText((String) r4[r5][3]));
        r7.addView(r8, LayoutHelper.createLinear(-1, -2));
        r7.addView(r9, LayoutHelper.createLinear(-1, -2, 0.0f, 3.0f, 0.0f, 0.0f));
        r6.addView(r7, LayoutHelper.createLinear(0, -2, 1.0f));
        if (r5 == 0) goto L8;
        r10 = 18.0f;
    L8:
        r1.addView(r6, LayoutHelper.createLinear(-1, -2, 0.0f, r10, 0.0f, 0.0f));
        r5 = r5 + 1;
        goto L4
    L9:
        return r1;
    }

    protected CharSequence getTitle() {
        return title();
    }

    public View createView(Context r5) {
        setHasOwnBackground(true);
        this.phraseCell = makeField(r5, IosgramConfig.t("Фраза", "Phrase"));
        this.repeatCell = makeField(r5, IosgramConfig.t("Повтор фразы", "Repeat Phrase"));
        this.phraseCell.setDivider(true);
        this.phraseCell.editText.setImeOptions(5);
        this.repeatCell.editText.setImeOptions(6);
        this.repeatCell.editText.setOnEditorActionListener(new IosgramHiddenChatsSetupActivity$$ExternalSyntheticLambda3(this));
        this.fragmentView = super.createView(r5);
        this.listView.setSections();
        this.listView.setSectionsDrawBackground(true);
        this.simpleActionBar.setActionBarMenuOnItemClick(new AnonymousClass1(this));
        this.simpleActionBar.createMenu();
        SimpleActionBarDoneButton r0 = this.simpleActionBar.createDoneButton(1, IosgramConfig.t("Далее", "Next"));
        this.doneButton = r0;
        r0.setActive(false, false);
        this.practiceView = new PracticeView(this, r5);
        applyStep();
        return this.fragmentView;
    }

    private /* synthetic */ boolean lambda$createView$0(TextView r1, int r2, KeyEvent r3) {
        if (r2 != 6) goto L6;
        processDone();
        return true;
    L6:
        return false;
    }

    private EditTextCell makeField(Context r8, String r9) {
        EditTextCell r0 = new EditTextCell(r8, r9, false, false, -1, getResourceProvider());
        r0.editText.setInputType(524417);
        r0.editText.setTransformationMethod(PasswordTransformationMethod.getInstance());
        IosFonts.textViewSetTypeface(r0.editText, IosFonts.regular());
        r0.editText.addTextChangedListener(new AnonymousClass2(this));
        return r0;
    }

    private String phrase() {
        EditTextCell r0 = this.phraseCell;
        if (r0 != null) goto L7;
        return "";
    L7:
        return r0.editText.getText().toString();
    }

    private String repeat() {
        EditTextCell r0 = this.repeatCell;
        if (r0 != null) goto L7;
        return "";
    L7:
        return r0.editText.getText().toString();
    }

    private void applyStep() {
        if (this.simpleActionBar == null) goto L12;
        SimpleActionBar r0 = this.simpleActionBar;
        int r2 = this.step;
        if (r2 != 0) goto L8;
        String r3 = "Правила";
        String r4 = "Rules";
    L7:
        CharSequence r5 = IosgramConfig.t(r3, r4);
    L11:
        r0.setTitle(r5);
        goto L12
    L8:
        if (r2 != 2) goto L10;
        r3 = "Проверка входа";
        r4 = "Try the Way In";
        goto L7
    L10:
        r5 = title();
    L12:
        SimpleActionBarDoneButton r1 = this.doneButton;
        if (r1 == null) goto L20;
        if (this.step != 1) goto L17;
        int r6 = 0;
    L18:
        r1.setVisibility(r6);
        goto L20
    L17:
        r6 = 8;
    L20:
        if (this.listView != null) goto L22;
    L24:
        int r7 = this.step;
        if (r7 != 2) goto L29;
        PracticeView r8 = this.practiceView;
        if (r8 == null) goto L29;
        r8.reset();
        AndroidUtilities.runOnUIThread(new IosgramHiddenChatsSetupActivity$$ExternalSyntheticLambda0(this), 350);
    L38:
        updateDone();
        return;
    L29:
        if (r7 == 1) goto L31;
    L35:
        EditTextCell r9 = this.phraseCell;
        if (r9 == null) goto L38;
        AndroidUtilities.hideKeyboard(r9.editText);
        goto L38
    L31:
        if (this.phraseCell == null) goto L35;
        if (phrase().isEmpty() == false) goto L35;
        AndroidUtilities.runOnUIThread(new IosgramHiddenChatsSetupActivity$$ExternalSyntheticLambda1(this), 350);
        goto L38
    L22:
        if (this.listView.adapter == null) goto L24;
        this.listView.adapter.update(false);
        this.listView.scrollToPosition(0);
        goto L24
    }

    private /* synthetic */ void lambda$applyStep$1() {
        if (this.step == 2) goto L5;
        return;
    L5:
        if (this.practiceView != null) goto L7;
        return;
    L7:
        if (this.isPaused == true) goto L12;
        this.practiceView.field.requestFocus();
        AndroidUtilities.showKeyboard(this.practiceView.field);
        return;
    }

    private /* synthetic */ void lambda$applyStep$2() {
        if (this.step == 1) goto L5;
        return;
    L5:
        if (this.phraseCell != null) goto L7;
        return;
    L7:
        if (this.isPaused == true) goto L12;
        this.phraseCell.editText.requestFocus();
        AndroidUtilities.showKeyboard(this.phraseCell.editText);
        return;
    }

    private void goToStep(int r1) {
        this.step = r1;
        applyStep();
    }

    public boolean onBackPressed(boolean r3) {
        if (this.step != 2) goto L11;
        if (this.creating == true) goto L11;
        if (r3 == false) goto L12;
        AndroidUtilities.hideKeyboard(this.practiceView.field);
        goToStep(1);
        return false;
    L12:
        return false;
    L11:
        return super.onBackPressed(r3);
    }

    private void updateDone() {
        SimpleActionBarDoneButton r0 = this.doneButton;
        if (r0 != null) goto L5;
        return;
    L5:
        if (this.creating == false) goto L7;
    L11:
        boolean r4 = false;
    L12:
        r0.setActive(r4, true);
        return;
    L7:
        if (phrase().trim().length() < 8) goto L11;
        if (repeat().trim().length() <= 0) goto L11;
        r4 = true;
        goto L12
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    public void onResume() {
        super.onResume();
        if (this.step == 1) goto L5;
        return;
    L5:
        if (this.phraseCell != null) goto L7;
        return;
    L7:
        if (phrase().isEmpty() == false) goto L12;
        AndroidUtilities.runOnUIThread(new IosgramHiddenChatsSetupActivity$$ExternalSyntheticLambda4(this), 350);
        return;
    }

    private /* synthetic */ void lambda$onResume$3() {
        if (this.step == 1) goto L5;
        return;
    L5:
        if (this.phraseCell != null) goto L7;
        return;
    L7:
        if (this.isPaused == true) goto L12;
        this.phraseCell.editText.requestFocus();
        AndroidUtilities.showKeyboard(this.phraseCell.editText);
        return;
    }

    public void onPause() {
        super.onPause();
        EditTextCell r0 = this.phraseCell;
        if (r0 == null) goto L6;
        AndroidUtilities.hideKeyboard(r0.editText);
        return;
    }

    protected void fillItems(ArrayList<UItem> r3, UniversalAdapter r4) {
        int r5 = this.step;
        if (r5 != 0) goto L6;
        r3.add(UItem.asShadow(IosgramConfig.t("Прочитайте правила до конца — без этого скрытые чаты не создать. Невнимательность здесь может стоить чатов.", "Read the rules to the end — hidden chats can't be created without it. Skipping them can cost you chats.")));
        r3.add(UItem.asCustom(makeRulesView(getContext())));
        r3.add(UItem.asButton(2, IosgramConfig.t("Я понял(а)", "I Understand")).accent());
        r3.add(UItem.asShadow(IosgramConfig.t("Дальше: фраза и проверка входа.", "Next: the phrase and a try of the way in.")));
        return;
    L6:
        if (r5 != 2) goto L9;
        r3.add(UItem.asShadow(IosgramConfig.t("Последний шаг: попробуйте войти так же, как будете входить потом. Фраза сохранится только после удачной попытки.", "Last step: open hidden chats the way you will later. The phrase is saved only after a successful try.")));
        r3.add(UItem.asCustom(this.practiceView));
        r3.add(UItem.asShadow(gestureText()));
        return;
    L9:
        r3.add(UItem.asCustom(this.phraseCell));
        r3.add(UItem.asCustom(this.repeatCell));
        r3.add(UItem.asShadow(IosgramConfig.t("Минимум 8 символов, лучше несколько слов; только латинские буквы, цифры, пробел и знаки. Не забудьте её: фраза нигде не хранится и не восстанавливается. Без неё эти чаты останутся скрытыми на этом устройстве навсегда — даже после выхода из аккаунта и повторного входа.", "Use at least 8 characters, ideally several words; Latin letters, digits, spaces and symbols only. Don't forget it: the phrase isn't stored anywhere and can't be recovered. Without it, these chats stay hidden on this device for good, even if you log out and log back in.")));
    }

    private static View makeRulesView(Context r4) {
        LinearLayout r5 = makeRulesLayout(r4, 16);
        r5.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f));
        return r5;
    }

    public static void showInfoSheet(BaseFragment r17, final Context r18, Runnable r19, Runnable r20) {
        if (r18 != null) goto L6;
        return;
    L6:
        if (r17 == null) goto L8;
        Theme.ResourcesProvider r3 = r17.getResourceProvider();
    L9:
        BottomSheet.Builder r2 = new BottomSheet.Builder(r18, false, r3);
        LinearLayout r6 = new LinearLayout(r18);
        r6.setOrientation(1);
        TextView r7 = new TextView(r18);
        IosFonts.textViewSetTypeface(r7, IosFonts.bold());
        IosFonts.textViewSetTextSize(r7, 1, 20.0f);
        r7.setGravity(17);
        r7.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        r7.setText(IosgramConfig.t("Как работают скрытые чаты", "How Hidden Chats Work"));
        r6.addView(r7, LayoutHelper.createLinear(-1, -2, 20.0f, 18.0f, 20.0f, 10.0f));
        ScrollView r8 = new ScrollView(r18);
        r8.setVerticalScrollBarEnabled(false);
        r8.addView(makeRulesLayout(r18, 20));
        r6.addView(r8, LayoutHelper.createLinear(-1, 0, 1.0f));
        TextView r9 = new TextView(r18);
        IosFonts.textViewSetTypeface(r9, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r9, 1, 17.0f);
        r9.setGravity(17);
        r9.setTextColor(-1);
        r9.setText(IosgramConfig.t("Понятно", "Got It"));
        GradientDrawable r4 = new GradientDrawable();
        r4.setCornerRadius(AndroidUtilities.dp(25.0f));
        r4.setColor(Theme.getColor(Theme.key_featuredStickers_addButton));
        r9.setBackground(r4);
        r9.setOnClickListener(new IosgramHiddenChatsSetupActivity$$ExternalSyntheticLambda2(r5));
        r6.addView(r9, LayoutHelper.createLinear(-1, 50, 16.0f, 12.0f, 16.0f, 12.0f));
        FrameLayout r5 = new AnonymousClass3(r18);
        r5.addView(r6, LayoutHelper.createFrame(-1, -2.0f));
        r2.setCustomView(r5);
        BottomSheet r1 = r2.create();
        final BottomSheet[] r10 = {r1};
        if (r17 == null) goto L13;
        r17.showDialog(r1);
        return;
    L13:
        r1.show();
        return;
    L8:
        r3 = null;
        goto L9
    }

    static /* synthetic */ void lambda$showInfoSheet$4(BottomSheet[] r0, View r1) {
        BottomSheet r2 = r0[0];
        if (r2 == null) goto L6;
        r2.dismiss();
        return;
    }

    private void processDone() {
        if (this.creating == false) goto L5;
        return;
    L5:
        String r0 = phrase().trim();
        String r1 = repeat().trim();
        if (IosgramHiddenChats.hasNonLatin(r0) == false) goto L10;
        fail(this.phraseCell, IosgramConfig.t("Только латинские буквы, цифры, пробел и знаки.", "Latin letters, digits, spaces and symbols only."));
        return;
    L10:
        if (r0.length() >= 8) goto L14;
        fail(this.phraseCell, IosgramConfig.t("Минимум 8 символов.", "At least 8 characters."));
        return;
    L14:
        if (r0.equals(r1) == true) goto L17;
        fail(this.repeatCell, IosgramConfig.t("Фразы не совпадают.", "The phrases don't match."));
        return;
    L17:
        this.practicePhrase = r0;
        AndroidUtilities.hideKeyboard(this.phraseCell.editText);
        goToStep(2);
    }

    private void createAfterPractice() {
        String r0 = this.practicePhrase;
        if (this.creating == true) goto L7;
        if (r0 == null) goto L8;
        this.creating = true;
        updateDone();
        AndroidUtilities.hideKeyboard(this.practiceView.field);
        IosgramHiddenChats.getInstance(this.currentAccount).createSet(r0, new IosgramHiddenChatsSetupActivity$$ExternalSyntheticLambda5(this));
        return;
    L8:
        return;
    }

    private /* synthetic */ void lambda$createAfterPractice$5(int r5) {
        boolean r0 = false;
        this.creating = false;
        updateDone();
        if (isFinishing() == false) goto L5;
    L15:
        IosgramHiddenChats.getInstance(this.currentAccount).lock();
        return;
    L5:
        if (getParentActivity() == null) goto L15;
        if (r5 != 2) goto L10;
        fail(this.phraseCell, IosgramConfig.t("Не удалось сохранить фразу.", "Couldn't save the phrase."));
        goToStep(1);
        return;
    L10:
        this.practicePhrase = null;
        this.phraseCell.editText.setText("");
        this.repeatCell.editText.setText("");
        IosgramHiddenChatsActivity r1 = new IosgramHiddenChatsActivity();
        if (r5 != 1) goto L13;
        r0 = true;
    L13:
        r1.setOpenedAfterSetup(r0);
        presentFragment(r1, true);
    }

    private void fail(EditTextCell r2, CharSequence r3) {
        AndroidUtilities.shakeViewSpring(r2, 4.0f);
        Theme.ResourcesProvider r4 = getResourceProvider();     // Catch: Throwable -> L5
        BulletinFactory.of(this).createErrorBulletin(r3, r4).show();     // Catch: Throwable -> L5
        return;
    }

    protected void onClick(UItem r1, View r2, int r3, float r4, float r5) {
        if (r1.id != 2) goto L7;
        goToStep(1);
        return;
    L7:
        if ((r2 instanceof EditTextCell) == false) goto L10;
        EditTextCell r6 = (EditTextCell) r2;
        r6.editText.requestFocus();
        AndroidUtilities.showKeyboard(r6.editText);
        return;
    }
}
