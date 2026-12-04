package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.Components.TypefaceSpan;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.SimpleActionBarDoneButton;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.EditTextCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/**
 * F2.2: Конфиденциальность → «Скрытые чаты» — create a phrase (macOS 13.2 beta: «Phrase» / «Repeat Phrase», Done,
 * two footers). After «Готово» the new (empty) set opens.
 */
public class IosgramHiddenChatsSetupActivity extends UniversalFragment {

    private static final int DONE = 1;
    private static final int ID_ACCEPT_RULES = 2;

    // #68 H6.6: a phrase can't be created without reading the rules and practising the way in
    private static final int STEP_RULES = 0, STEP_PHRASE = 1, STEP_PRACTICE = 2;
    private int step = STEP_RULES;
    private String practicePhrase;
    private PracticeView practiceView;

    private EditTextCell phraseCell, repeatCell;
    private SimpleActionBarDoneButton doneButton;
    private boolean creating;

    public static CharSequence title() {
        return t("Скрытые чаты", "Hidden Chats");
    }

    public static CharSequence hintText() {
        return t("Новое: скрытые чаты. Задайте фразу — чаты откроются, если ввести её в поиске и удержать маленький крестик «✕» в поле поиска.",
            "New: hidden chats. Set a phrase — the chats open when you type it in search and hold the small cross «✕» in the search field.");
    }

    /** #68 H6.4: the way in, said the same everywhere (setup, «Как это работает», the hidden screen, Privacy). */
    public static String gestureText() {
        return t("Введите фразу в поиске чатов и удержите маленький крестик «✕» справа в поле поиска.",
            "Type the phrase in chat search and hold the small cross «✕» on the right of the search field.");
    }

    /** #68 H6.2/H6.6, #70 J3: the rules — {icon, colour, header, text}; the «Как это работает» sheet and the first setup step. */
    private static Object[][] rules() {
        return IosgramConfig.isRussian() ? new Object[][]{
            {R.drawable.ios_item_list_icons_key, IosgramHiddenInfoView.IOS_PURPLE, "Как открыть", "Введите фразу в поиске чатов и удержите маленький крестик «✕» справа в поле поиска. Сама по себе фраза ничего не открывает — это обычный поиск. Если удержать крестик с другим текстом, поле просто очистится."},
            {R.drawable.ios_item_list_icons_eyeslash, IosgramHiddenInfoView.IOS_BLUE, "Что происходит со скрытыми чатами", "Они пропадают из списка чатов, поиска, счётчика непрочитанных и уведомлений. Звонки от них сбрасываются беззвучно, пока вы не в режиме скрытых чатов. В обычном поиске такой собеседник выглядит как незнакомый аккаунт без переписки."},
            {R.drawable.ios_item_list_icons_privacy, IosgramHiddenInfoView.IOS_ORANGE, "Когда они закрываются", "Когда вы уходите с экрана скрытых чатов кнопкой «Назад», при блокировке экрана, сне устройства и через 5 минут бездействия. Чтобы вернуться — снова введите фразу и удержите маленький крестик «✕»."},
            {R.drawable.ios_item_list_icons_warning, IosgramHiddenInfoView.IOS_RED, "Фразу нельзя восстановить", "Фраза нигде не хранится. Если вы её забудете, чаты этого набора останутся скрытыми на этом устройстве навсегда — даже после выхода из аккаунта и повторного входа. Чтобы вернуть чат в общий список, откройте набор, удержите чат и выберите «Вернуть в список чатов»."},
            {R.drawable.ios_item_list_icons_multiple, IOS_GREEN, "Несколько фраз", "Каждая фраза открывает свой набор чатов. Новая фраза начинается пустой, заданные раньше продолжают работать."},
            {R.drawable.ios_item_list_icons_devices, IOS_GRAY, "Только это устройство", "Чаты скрыты только в iOSgram на этом устройстве. В Telegram на других устройствах и в веб-версии они видны как обычно."},
        } : new Object[][]{
            {R.drawable.ios_item_list_icons_key, IosgramHiddenInfoView.IOS_PURPLE, "How to open", "Type the phrase in chat search and hold the small cross «✕» on the right of the search field. The phrase alone opens nothing — it's an ordinary search. Holding the cross with any other text just clears the field."},
            {R.drawable.ios_item_list_icons_eyeslash, IosgramHiddenInfoView.IOS_BLUE, "What happens to hidden chats", "They leave the chat list, search, the unread badge and notifications. Their calls are declined silently unless you are in hidden mode. In normal search such a person looks like an unknown account with no messages."},
            {R.drawable.ios_item_list_icons_privacy, IosgramHiddenInfoView.IOS_ORANGE, "When they close", "When you leave the hidden chats screen with «Back», on screen lock, device sleep and after 5 minutes idle. To come back, type the phrase again and hold the small cross «✕»."},
            {R.drawable.ios_item_list_icons_warning, IosgramHiddenInfoView.IOS_RED, "The phrase can't be recovered", "The phrase isn't stored anywhere. If you forget it, the chats of this set stay hidden on this device for good — even if you log out and log back in. To return a chat to the main list, open the set, hold the chat and choose «Return to Chat List»."},
            {R.drawable.ios_item_list_icons_multiple, IOS_GREEN, "Several phrases", "Each phrase opens its own set of chats. A new phrase starts empty; earlier phrases keep working."},
            {R.drawable.ios_item_list_icons_devices, IOS_GRAY, "This device only", "Chats are hidden only in iOSgram on this device. Telegram on your other devices and on the web shows them as usual."},
        };
    }

    private static final int IOS_GREEN = 0xFF30D158, IOS_GRAY = 0xFF8E8E93;

    /** #70 J3: each rule = a coloured iOS icon square + a bold header + the text under it. */
    static LinearLayout makeRulesLayout(Context context, int sidePaddingDp) {
        final LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(sidePaddingDp), dp(10), dp(sidePaddingDp), dp(6));
        final Object[][] rules = rules();
        for (int i = 0; i < rules.length; i++) {
            final LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.addView(new IosgramHiddenInfoView.IconSquare(context, (Integer) rules[i][0], 0, (Integer) rules[i][1]),
                LayoutHelper.createLinear(30, 30, Gravity.TOP, 0, 1, 14, 0));
            final LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            final TextView header = new TextView(context);
            header.setTypeface(IosFonts.bold());
            header.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            header.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            header.setText(org.telegram.ui.ios.IosStrings.lowerServerText((String) rules[i][2]));
            final TextView body = new TextView(context);
            body.setTypeface(IosFonts.regular());
            body.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            body.setLineSpacing(dp(1.5f), 1f);
            body.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            body.setText(org.telegram.ui.ios.IosStrings.lowerServerText((String) rules[i][3]));
            texts.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            texts.addView(body, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));
            row.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
            list.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, i == 0 ? 0 : 18, 0, 0));
        }
        return list;
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    protected CharSequence getTitle() {
        return title();
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        phraseCell = makeField(context, t("Фраза", "Phrase"));
        repeatCell = makeField(context, t("Повтор фразы", "Repeat Phrase"));
        phraseCell.setDivider(true);
        phraseCell.editText.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        repeatCell.editText.setImeOptions(EditorInfo.IME_ACTION_DONE);
        repeatCell.editText.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                processDone();
                return true;
            }
            return false;
        });

        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);

        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == DONE) {
                    processDone();
                }
            }
        });
        simpleActionBar.createMenu();
        doneButton = simpleActionBar.createDoneButton(DONE, t("Далее", "Next"));
        doneButton.setActive(false, false);
        practiceView = new PracticeView(context);
        applyStep();
        return fragmentView;
    }

    private EditTextCell makeField(Context context, String hint) {
        final EditTextCell cell = new EditTextCell(context, hint, false, false, -1, getResourceProvider());
        cell.editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        cell.editText.setTransformationMethod(PasswordTransformationMethod.getInstance());
        cell.editText.setTypeface(org.telegram.ui.ios.IosFonts.regular());
        cell.editText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateDone();
            }
        });
        return cell;
    }

    private String phrase() {
        return phraseCell == null ? "" : phraseCell.editText.getText().toString();
    }

    private String repeat() {
        return repeatCell == null ? "" : repeatCell.editText.getText().toString();
    }

    /** #68 H6.6: title, Done button and items for the current step. */
    private void applyStep() {
        if (simpleActionBar != null) {
            simpleActionBar.setTitle(step == STEP_RULES ? t("Правила", "Rules") : step == STEP_PRACTICE ? t("Проверка входа", "Try the Way In") : title());
        }
        if (doneButton != null) {
            doneButton.setVisibility(step == STEP_PHRASE ? View.VISIBLE : View.GONE);
        }
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(false);
            listView.scrollToPosition(0);
        }
        if (step == STEP_PRACTICE && practiceView != null) {
            practiceView.reset();
            AndroidUtilities.runOnUIThread(() -> {
                if (step == STEP_PRACTICE && practiceView != null && !isPaused) {
                    practiceView.field.requestFocus();
                    AndroidUtilities.showKeyboard(practiceView.field);
                }
            }, 350);
        } else if (step == STEP_PHRASE && phraseCell != null && phrase().isEmpty()) {
            AndroidUtilities.runOnUIThread(() -> {
                if (step == STEP_PHRASE && phraseCell != null && !isPaused) {
                    phraseCell.editText.requestFocus();
                    AndroidUtilities.showKeyboard(phraseCell.editText);
                }
            }, 350);
        } else {
            if (phraseCell != null) AndroidUtilities.hideKeyboard(phraseCell.editText);
        }
        updateDone();
    }

    private void goToStep(int newStep) {
        step = newStep;
        applyStep();
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (step == STEP_PRACTICE && !creating) {
            if (invoked) {
                AndroidUtilities.hideKeyboard(practiceView.field);
                goToStep(STEP_PHRASE);
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }

    private void updateDone() {
        if (doneButton != null) {
            doneButton.setActive(!creating && phrase().trim().length() >= IosgramHiddenChats.MIN_PHRASE_LENGTH && repeat().trim().length() > 0, true);
        }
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
    public void onResume() {
        super.onResume();
        if (step == STEP_PHRASE && phraseCell != null && phrase().isEmpty()) {
            AndroidUtilities.runOnUIThread(() -> {
                if (step == STEP_PHRASE && phraseCell != null && !isPaused) {
                    phraseCell.editText.requestFocus();
                    AndroidUtilities.showKeyboard(phraseCell.editText);
                }
            }, 350);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (phraseCell != null) {
            AndroidUtilities.hideKeyboard(phraseCell.editText);
        }
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (step == STEP_RULES) {
            items.add(UItem.asShadow(t(
                "Прочитайте правила до конца — без этого скрытые чаты не создать. Невнимательность здесь может стоить чатов.",
                "Read the rules to the end — hidden chats can't be created without it. Skipping them can cost you chats.")));
            items.add(UItem.asCustom(makeRulesView(getContext())));
            items.add(UItem.asButton(ID_ACCEPT_RULES, IosgramConfig.t("Я понял(а)", "I Understand")).accent());
            items.add(UItem.asShadow(t("Дальше: фраза и проверка входа.", "Next: the phrase and a try of the way in.")));
            return;
        }
        if (step == STEP_PRACTICE) {
            items.add(UItem.asShadow(t(
                "Последний шаг: попробуйте войти так же, как будете входить потом. Фраза сохранится только после удачной попытки.",
                "Last step: open hidden chats the way you will later. The phrase is saved only after a successful try.")));
            items.add(UItem.asCustom(practiceView));
            items.add(UItem.asShadow(gestureText()));
            return;
        }
        items.add(UItem.asCustom(phraseCell));
        items.add(UItem.asCustom(repeatCell));
        items.add(UItem.asShadow(t(
            "Минимум 8 символов, лучше несколько слов; только латинские буквы, цифры, пробел и знаки. Не забудьте её: фраза нигде не хранится и не восстанавливается. Без неё эти чаты останутся скрытыми на этом устройстве навсегда — даже после выхода из аккаунта и повторного входа.",
            "Use at least 8 characters, ideally several words; Latin letters, digits, spaces and symbols only. Don't forget it: the phrase isn't stored anywhere and can't be recovered. Without it, these chats stay hidden on this device for good, even if you log out and log back in.")));
    }

    private static View makeRulesView(Context context) {
        final LinearLayout l = makeRulesLayout(context, 16);
        l.setPadding(dp(16), dp(16), dp(16), dp(16));
        return l;
    }

    /** «Как это работает» (#68 H6.2): a text description in an iOS sheet — not a copy of the card on the screen. */
    public static void showInfoSheet(org.telegram.ui.ActionBar.BaseFragment fragment, Context context, Runnable onAdd, Runnable onLeave) {
        if (context == null) {
            return;
        }
        final BottomSheet.Builder builder = new BottomSheet.Builder(context, false, fragment != null ? fragment.getResourceProvider() : null);
        final BottomSheet[] sheet = new BottomSheet[1];
        final LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);

        final TextView titleView = new TextView(context);
        titleView.setTypeface(IosFonts.bold());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        titleView.setGravity(Gravity.CENTER);
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        titleView.setText(t("Как работают скрытые чаты", "How Hidden Chats Work"));
        container.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 20, 18, 20, 10));

        final ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(makeRulesLayout(context, 20));
        container.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        final TextView ok = new TextView(context);
        ok.setTypeface(IosFonts.semibold());
        ok.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        ok.setGravity(Gravity.CENTER);
        ok.setTextColor(0xFFFFFFFF);
        ok.setText(t("Понятно", "Got It"));
        final GradientDrawable okBg = new GradientDrawable();
        okBg.setCornerRadius(dp(25));
        okBg.setColor(Theme.getColor(Theme.key_featuredStickers_addButton));
        ok.setBackground(okBg);
        ok.setOnClickListener(v -> {
            if (sheet[0] != null) sheet[0].dismiss();
        });
        container.addView(ok, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50, 16, 12, 16, 12));

        // keep the sheet within ~80 % of the screen; the text scrolls
        final FrameLayout limiter = new FrameLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                final int max = (int) (AndroidUtilities.displaySize.y * 0.8f);
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST));
            }
        };
        limiter.addView(container, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        builder.setCustomView(limiter);
        sheet[0] = builder.create();
        if (fragment != null) {
            fragment.showDialog(sheet[0]);
        } else {
            sheet[0].show();
        }
    }

    private void processDone() {
        if (creating) {
            return;
        }
        final String p = phrase().trim();
        final String r = repeat().trim();
        if (IosgramHiddenChats.hasNonLatin(p)) {
            fail(phraseCell, t("Только латинские буквы, цифры, пробел и знаки.", "Latin letters, digits, spaces and symbols only."));
            return;
        }
        if (p.length() < IosgramHiddenChats.MIN_PHRASE_LENGTH) {
            fail(phraseCell, t("Минимум 8 символов.", "At least 8 characters."));
            return;
        }
        if (!p.equals(r)) {
            fail(repeatCell, t("Фразы не совпадают.", "The phrases don't match."));
            return;
        }
        // #68 H6.6: not saved yet — first the user opens it the real way once
        practicePhrase = p;
        AndroidUtilities.hideKeyboard(phraseCell.editText);
        goToStep(STEP_PRACTICE);
    }

    private void createAfterPractice() {
        final String p = practicePhrase;
        if (creating || p == null) {
            return;
        }
        creating = true;
        updateDone();
        AndroidUtilities.hideKeyboard(practiceView.field);
        IosgramHiddenChats.getInstance(currentAccount).createSet(p, result -> {
            creating = false;
            updateDone();
            if (isFinishing() || getParentActivity() == null) {
                IosgramHiddenChats.getInstance(currentAccount).lock();
                return;
            }
            if (result == IosgramHiddenChats.RESULT_ERROR) {
                fail(phraseCell, t("Не удалось сохранить фразу.", "Couldn't save the phrase."));
                goToStep(STEP_PHRASE);
                return;
            }
            practicePhrase = null;
            phraseCell.editText.setText("");
            repeatCell.editText.setText("");
            final IosgramHiddenChatsActivity mode = new IosgramHiddenChatsActivity();
            mode.setOpenedAfterSetup(result == IosgramHiddenChats.RESULT_EXISTS);
            presentFragment(mode, true);
        });
    }

    private void fail(EditTextCell cell, CharSequence text) {
        AndroidUtilities.shakeViewSpring(cell, 4);
        try {
            Theme.ResourcesProvider rp = getResourceProvider();
            BulletinFactory.of(this).createErrorBulletin(text, rp).show();
        } catch (Throwable ignore) {
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_ACCEPT_RULES) {
            goToStep(STEP_PHRASE);
            return;
        }
        if (view instanceof EditTextCell) {
            ((EditTextCell) view).editText.requestFocus();
            AndroidUtilities.showKeyboard(((EditTextCell) view).editText);
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    /**
     * #68 H6.6: a copy of the chat-search field (loupe, text, «✕»). Tapping «✕» only clears, as in the real search;
     * holding it with the new phrase saves the set and opens it.
     */
    private class PracticeView extends LinearLayout {
        final EditText field;
        final ImageView clear;
        final TextView status;
        private final FrameLayout capsule;

        PracticeView(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setPadding(dp(16), dp(16), dp(16), dp(14));

            capsule = new FrameLayout(context);
            final ImageView loupe = new ImageView(context);
            loupe.setImageResource(R.drawable.ios_components_search_bar_loupe);
            loupe.setScaleType(ImageView.ScaleType.CENTER);
            loupe.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), PorterDuff.Mode.SRC_IN));
            capsule.addView(loupe, LayoutHelper.createFrame(24, 24, Gravity.LEFT | Gravity.CENTER_VERTICAL, 10, 0, 0, 0));

            field = new EditText(context);
            field.setBackground(null);
            field.setSingleLine(true);
            field.setTypeface(IosFonts.regular());
            field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            field.setHint(t("Поиск", "Search"));
            field.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            field.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            field.setPadding(0, 0, 0, 0);
            field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            field.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            field.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
                @Override public void afterTextChanged(Editable s) {
                    updateClear();
                }
            });
            capsule.addView(field, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 40, 0, 40, 0));

            clear = new ImageView(context);
            clear.setImageResource(R.drawable.ios_components_search_bar_clear);
            clear.setScaleType(ImageView.ScaleType.CENTER);
            clear.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), PorterDuff.Mode.SRC_IN));
            clear.setOnClickListener(v -> {
                field.setText("");
                setStatus(t("Это обычное нажатие — оно только очищает поле. Введите фразу ещё раз и удержите маленький крестик «✕».",
                    "That was a tap — it only clears the field. Type the phrase again and hold the small cross «✕»."), true);
            });
            clear.setOnLongClickListener(v -> {
                final String text = field.getText().toString().trim();
                field.setText("");
                if (practicePhrase != null && practicePhrase.equals(text)) {
                    try {
                        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    } catch (Throwable ignore) {
                    }
                    setStatus(t("Получилось. Сохраняем фразу…", "That's it. Saving the phrase…"), false);
                    createAfterPractice();
                } else {
                    AndroidUtilities.shakeViewSpring(capsule, 6);
                    setStatus(t("Это не та фраза. В настоящем поиске поле просто очистилось бы. Попробуйте ещё раз.",
                        "That's not the phrase. In the real search the field would just clear. Try again."), true);
                }
                return true;
            });
            capsule.addView(clear, LayoutHelper.createFrame(40, 40, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 2, 0));

            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(22));
            bg.setColor(Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), 0.08f));
            capsule.setBackground(bg);
            addView(capsule, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44));

            status = new TextView(context);
            status.setTypeface(IosFonts.regular());
            status.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            addView(status, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 10, 4, 0));
            reset();
        }

        void reset() {
            field.setText("");
            setStatus(t("Введите только что заданную фразу и удержите маленький крестик «✕» справа.", "Type the phrase you just set and hold the small cross «✕» on the right."), false);
            updateClear();
        }

        void setStatus(CharSequence text, boolean warn) {
            status.setText(text);
            status.setTextColor(warn ? Theme.getColor(Theme.key_text_RedRegular) : Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        }

        private void updateClear() {
            final boolean visible = field.length() > 0;
            clear.setVisibility(visible ? VISIBLE : INVISIBLE);
        }
    }
}
