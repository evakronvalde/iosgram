package org.telegram.ui.iosgram.assistant;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.poll.PollSendParams;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramSheet;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Channel post, native poll/quiz, native checklist (todo), and HD-table builder sheet.
 */
public final class IosgramAssistantPostSheet {

    private IosgramAssistantPostSheet() {
    }

    public interface PostCallback {
        void onSendPost(String markdown, String mediaPath, boolean silent, int scheduleDate, boolean asDraft);
        void onSendPoll(PollSendParams params, boolean silent, int scheduleDate);
        void onSendTodo(TLRPC.TodoList todo, boolean silent, int scheduleDate);
        void onTableImageCreated(String pngPath);
    }

    public static void show(Context context, String initialText, String lastImagePath, PostCallback cb) {
        if (context == null || cb == null) return;
        final int[] scheduleDate = {0};
        final int[] mode = {0}; // 0=post, 1=poll, 2=todo, 3=table
        final boolean[] silent = {false};
        final boolean[] attachPhoto = {!TextUtils.isEmpty(lastImagePath)};

        final IosgramSheet sheet = new IosgramSheet(context, IosgramConfig.t("Конструктор поста", "Post builder")) {
            {
                final ScrollView sv = new ScrollView(context);
                final LinearLayout body = new LinearLayout(context);
                body.setOrientation(LinearLayout.VERTICAL);
                body.setPadding(dp(16), dp(4), dp(16), dp(16));
                sv.addView(body);
                content.addView(sv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                // Mode tabs
                final LinearLayout tabs = new LinearLayout(context);
                tabs.setOrientation(LinearLayout.HORIZONTAL);
                final String[] labels = {
                    IosgramConfig.t("Пост", "Post"),
                    IosgramConfig.t("Опрос", "Poll"),
                    IosgramConfig.t("Чеклист", "Todo"),
                    IosgramConfig.t("Таблица", "Table")
                };
                final TextView[] tabViews = new TextView[labels.length];
                body.addView(tabs, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 38, 0, 0, 0, 10));

                // Hint text
                final TextView hint = new TextView(context);
                hint.setTextSize(12);
                hint.setTextColor(secondaryText());
                body.addView(hint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 2, 0, 2, 6));

                // Title / question input (used by Poll & Todo)
                final EditText titleInput = styledEdit(context, IosgramConfig.t("Заголовок / вопрос...", "Title / question..."), 1);
                titleInput.setVisibility(View.GONE);
                body.addView(titleInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

                // Main multiline editor
                final EditText editor = styledEdit(context, IosgramConfig.t("Текст поста (Markdown)...", "Post text (Markdown)..."), 6);
                if (!TextUtils.isEmpty(initialText)) editor.setText(initialText);
                body.addView(editor, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

                // Formatting toolbar (for Post mode)
                final LinearLayout fmtRow = new LinearLayout(context);
                fmtRow.setOrientation(LinearLayout.HORIZONTAL);
                final String[][] tags = {{"B", "**", "**"}, {"I", "*", "*"}, {"S", "~~", "~~"}, {"||", "||", "||"}, {"`", "`", "`"}, {">", "> ", ""}, {"URL", "[", "](https://)"}};
                for (String[] tg : tags) {
                    final TextView b = new TextView(context);
                    b.setText(tg[0]);
                    b.setTextSize(13);
                    b.setGravity(Gravity.CENTER);
                    b.setTextColor(textColor());
                    b.setBackground(Theme.createRoundRectDrawable(dp(8), cardColor()));
                    b.setPadding(dp(10), dp(6), dp(10), dp(6));
                    b.setOnClickListener(v -> wrapSelection(editor, tg[1], tg[2]));
                    fmtRow.addView(b, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));
                }
                body.addView(fmtRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

                // Counter + Poll options
                final TextView counter = new TextView(context);
                counter.setTextSize(12);
                counter.setTextColor(secondaryText());
                body.addView(counter, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 2, 0, 2, 6));

                final CheckBox cbQuiz = new CheckBox(context);
                cbQuiz.setText(IosgramConfig.t("Режим викторины (пометь верный вариант с *)", "Quiz mode (prefix correct option with *)"));
                cbQuiz.setTextColor(textColor());
                cbQuiz.setVisibility(View.GONE);
                body.addView(cbQuiz);

                final CheckBox cbMulti = new CheckBox(context);
                cbMulti.setText(IosgramConfig.t("Несколько вариантов ответа", "Multiple choice"));
                cbMulti.setTextColor(textColor());
                cbMulti.setVisibility(View.GONE);
                body.addView(cbMulti);

                final CheckBox cbPublic = new CheckBox(context);
                cbPublic.setText(IosgramConfig.t("Открытое голосование", "Public voters"));
                cbPublic.setTextColor(textColor());
                cbPublic.setVisibility(View.GONE);
                body.addView(cbPublic);

                final CheckBox cbSilent = new CheckBox(context);
                cbSilent.setText(IosgramConfig.t("Отправить без звука", "Send silently"));
                cbSilent.setTextColor(textColor());
                cbSilent.setOnCheckedChangeListener((bv, is) -> silent[0] = is);
                body.addView(cbSilent);

                final CheckBox cbPhoto = new CheckBox(context);
                if (!TextUtils.isEmpty(lastImagePath)) {
                    cbPhoto.setText(IosgramConfig.t("Прикрепить последнее фото (лимит подписи 1024)", "Attach last photo (caption limit 1024)"));
                    cbPhoto.setChecked(true);
                    cbPhoto.setTextColor(textColor());
                    cbPhoto.setOnCheckedChangeListener((bv, is) -> {
                        attachPhoto[0] = is;
                        updateCounter(counter, editor.getText().length(), is, mode[0]);
                    });
                    body.addView(cbPhoto);
                }

                // Schedule picker row
                final TextView schedBtn = new TextView(context);
                schedBtn.setTextSize(14);
                schedBtn.setTextColor(IosColors.accent());
                schedBtn.setPadding(dp(4), dp(8), dp(4), dp(10));
                schedBtn.setText(IosgramConfig.t("Время отправки: сейчас (нажми для отложки)", "Schedule: now (tap to schedule)"));
                schedBtn.setOnClickListener(v -> AlertsCreator.createScheduleDatePickerDialog(context, 0L, (notify, sched, repeat) -> {
                    scheduleDate[0] = sched;
                    schedBtn.setText(IosgramConfig.t(
                        "Отложено: " + IosgramAssistantReminders.formatDateTime(sched * 1000L),
                        "Scheduled: " + IosgramAssistantReminders.formatDateTime(sched * 1000L)
                    ));
                }));
                body.addView(schedBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                // Action buttons
                final LinearLayout actions = new LinearLayout(context);
                actions.setOrientation(LinearLayout.HORIZONTAL);
                final TextView draftBtn = makeBtn(context, IosgramConfig.t("В черновик", "Save draft"), cardColor(), textColor());
                final TextView sendBtn = makeBtn(context, IosgramConfig.t("Выбрать чат", "Pick chat"), IosColors.accent(),
                    IosgramAssistantAvatarDrawable.contrastForeground(IosColors.accent()));
                actions.addView(draftBtn, LayoutHelper.createLinear(0, 46, 1f, 0, 0, 8, 0));
                actions.addView(sendBtn, LayoutHelper.createLinear(0, 46, 1f));
                body.addView(actions, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 4));

                final Runnable refreshMode = () -> {
                    for (int i = 0; i < tabViews.length; i++) {
                        final boolean sel = i == mode[0];
                        tabViews[i].setBackground(Theme.createRoundRectDrawable(dp(10), sel ? IosColors.accent() : cardColor()));
                        tabViews[i].setTextColor(sel ? IosgramAssistantAvatarDrawable.contrastForeground(IosColors.accent()) : textColor());
                    }
                    titleInput.setVisibility((mode[0] == 1 || mode[0] == 2) ? View.VISIBLE : View.GONE);
                    fmtRow.setVisibility(mode[0] == 0 ? View.VISIBLE : View.GONE);
                    cbQuiz.setVisibility(mode[0] == 1 ? View.VISIBLE : View.GONE);
                    cbMulti.setVisibility(mode[0] == 1 ? View.VISIBLE : View.GONE);
                    cbPublic.setVisibility(mode[0] == 1 ? View.VISIBLE : View.GONE);
                    cbPhoto.setVisibility((mode[0] == 0 && !TextUtils.isEmpty(lastImagePath)) ? View.VISIBLE : View.GONE);
                    draftBtn.setVisibility(mode[0] == 0 ? View.VISIBLE : View.GONE);
                    schedBtn.setVisibility(mode[0] == 3 ? View.GONE : View.VISIBLE);
                    cbSilent.setVisibility(mode[0] == 3 ? View.GONE : View.VISIBLE);
                    if (mode[0] == 0) {
                        hint.setText(IosgramConfig.t("Поддерживаются **жирный**, *курсив*, ~~зачёркн.~~, ||спойлер||, `код`, > цитата, >> свёрнутая цитата, [текст](url).", "Supports Markdown entities converted to native Telegram formatting."));
                        editor.setHint(IosgramConfig.t("Текст поста...", "Post text..."));
                        sendBtn.setText(IosgramConfig.t("Выбрать чат", "Pick chat"));
                    } else if (mode[0] == 1) {
                        hint.setText(IosgramConfig.t("Один вариант ответа на строку (2–12 вариантов). Для викторины поставь * перед верным.", "One option per line (2-12). Prefix the right answer with * for a quiz."));
                        editor.setHint(IosgramConfig.t("Вариант 1\n*Вариант 2\nВариант 3", "Option 1\n*Option 2"));
                        sendBtn.setText(IosgramConfig.t("Отправить опрос", "Send poll"));
                    } else if (mode[0] == 2) {
                        hint.setText(IosgramConfig.t("Один пункт чеклиста на строку (1–30 пунктов).", "One checklist item per line."));
                        editor.setHint(IosgramConfig.t("Сделать обложку\nПроверить текст\nОпубликовать", "Cover art\nProofread\nPublish"));
                        sendBtn.setText(IosgramConfig.t("Отправить чеклист", "Send todo"));
                    } else {
                        hint.setText(IosgramConfig.t("Разделяй столбцы через | или ; (первая строка — заголовок). Рендерит HD PNG-карточку.", "Separate columns with | or ; (first row is header). Renders an HD PNG card."));
                        editor.setHint("Модель | Цена | Скорость\nGemini | Бесплатно | Быстро");
                        sendBtn.setText(IosgramConfig.t("Создать PNG-таблицу", "Render PNG table"));
                    }
                    updateCounter(counter, editor.getText().length(), attachPhoto[0] && !TextUtils.isEmpty(lastImagePath), mode[0]);
                };

                for (int i = 0; i < labels.length; i++) {
                    final int idx = i;
                    final TextView tv = new TextView(context);
                    tv.setText(labels[i]);
                    tv.setTextSize(13);
                    tv.setGravity(Gravity.CENTER);
                    tv.setOnClickListener(v -> {
                        mode[0] = idx;
                        refreshMode.run();
                    });
                    tabViews[i] = tv;
                    tabs.addView(tv, LayoutHelper.createLinear(0, 38, 1f, i > 0 ? 4 : 0, 0, 0, 0));
                }
                refreshMode.run();

                editor.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                    @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                        updateCounter(counter, s == null ? 0 : s.length(), attachPhoto[0] && !TextUtils.isEmpty(lastImagePath), mode[0]);
                    }
                    @Override public void afterTextChanged(Editable s) {}
                });

                draftBtn.setOnClickListener(v -> {
                    final String txt = editor.getText().toString().trim();
                    if (txt.isEmpty()) return;
                    dismiss();
                    cb.onSendPost(txt, null, silent[0], scheduleDate[0], true);
                });

                sendBtn.setOnClickListener(v -> {
                    final String bodyTxt = editor.getText().toString().trim();
                    if (mode[0] == 0) {
                        if (bodyTxt.isEmpty() && (!attachPhoto[0] || TextUtils.isEmpty(lastImagePath))) return;
                        dismiss();
                        cb.onSendPost(bodyTxt, attachPhoto[0] ? lastImagePath : null, silent[0], scheduleDate[0], false);
                    } else if (mode[0] == 1) {
                        final String q = titleInput.getText().toString().trim();
                        if (q.isEmpty()) {
                            Toast.makeText(context, IosgramConfig.t("Введите вопрос.", "Enter a question."), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        final PollSendParams psp = buildPoll(q, bodyTxt, cbQuiz.isChecked(), cbMulti.isChecked(), cbPublic.isChecked());
                        if (psp == null) {
                            Toast.makeText(context, IosgramConfig.t("Нужно минимум 2 варианта ответа.", "Need at least 2 options."), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        dismiss();
                        cb.onSendPoll(psp, silent[0], scheduleDate[0]);
                    } else if (mode[0] == 2) {
                        final TLRPC.TodoList todo = buildTodo(titleInput.getText().toString().trim(), bodyTxt);
                        if (todo == null) {
                            Toast.makeText(context, IosgramConfig.t("Добавьте хотя бы один пункт.", "Add at least one item."), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        dismiss();
                        cb.onSendTodo(todo, silent[0], scheduleDate[0]);
                    } else {
                        final List<String[]> rows = IosgramAssistantCreative.parseTableText(bodyTxt);
                        if (rows.isEmpty()) return;
                        final java.io.File png = IosgramAssistantCreative.renderTableCard(rows, Theme.isCurrentThemeDark());
                        if (png != null) {
                            dismiss();
                            cb.onTableImageCreated(png.getAbsolutePath());
                        }
                    }
                });
            }
        };
        sheet.show();
    }

    private static PollSendParams buildPoll(String question, String rawOptions, boolean quiz, boolean multi, boolean pub) {
        final String[] lines = rawOptions.split("\n");
        final TLRPC.TL_messageMediaPoll media = new TLRPC.TL_messageMediaPoll();
        final TLRPC.TL_poll poll = new TLRPC.TL_poll();
        poll.id = Utilities.random.nextLong();
        poll.question = new TLRPC.TL_textWithEntities();
        poll.question.text = question;
        poll.public_voters = pub;
        poll.multiple_choice = multi && !quiz;
        poll.quiz = quiz;
        if (pub) poll.flags |= org.telegram.tgnet.TLObject.FLAG_1;
        if (poll.multiple_choice) poll.flags |= org.telegram.tgnet.TLObject.FLAG_2;
        if (quiz) poll.flags |= org.telegram.tgnet.TLObject.FLAG_3;

        final ArrayList<Integer> correct = new ArrayList<>();
        int idx = 0;
        for (String ln : lines) {
            String t = ln.trim();
            if (t.isEmpty()) continue;
            if (idx >= 12) break;
            if (quiz && t.startsWith("*")) {
                t = t.substring(1).trim();
                correct.add(idx);
            }
            if (t.isEmpty()) continue;
            final TLRPC.TL_pollAnswer ans = new TLRPC.TL_pollAnswer();
            ans.text = new TLRPC.TL_textWithEntities();
            ans.text.text = t;
            ans.option = String.valueOf(idx).getBytes(StandardCharsets.UTF_8);
            poll.answers.add(ans);
            idx++;
        }
        if (poll.answers.size() < 2) return null;
        if (quiz && correct.isEmpty()) correct.add(0);
        media.poll = poll;
        media.results = new TLRPC.TL_pollResults();
        return new PollSendParams(null, media, 0L, null, null, quiz ? correct : null);
    }

    private static TLRPC.TodoList buildTodo(String title, String rawItems) {
        final TLRPC.TodoList todo = new TLRPC.TodoList();
        todo.title = new TLRPC.TL_textWithEntities();
        todo.title.text = TextUtils.isEmpty(title) ? IosgramConfig.t("Список задач", "Checklist") : title;
        todo.others_can_complete = true;
        int id = 1;
        for (String ln : rawItems.split("\n")) {
            final String t = ln.replaceFirst("^[-*\\u2022\\s\\[\\]xX]+", "").trim();
            if (t.isEmpty()) continue;
            if (id > 30) break;
            final TLRPC.TodoItem it = new TLRPC.TodoItem();
            it.id = id++;
            it.title = new TLRPC.TL_textWithEntities();
            it.title.text = t;
            todo.list.add(it);
        }
        return todo.list.isEmpty() ? null : todo;
    }

    private static EditText styledEdit(Context ctx, String hint, int minLines) {
        final EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setHintTextColor(Theme.isCurrentThemeDark() ? 0x80FFFFFF : 0x60000000);
        et.setTextColor(Theme.isCurrentThemeDark() ? 0xFFFFFFFF : 0xFF111114);
        et.setTextSize(15);
        et.setMinLines(minLines);
        et.setMaxLines(minLines == 1 ? 2 : 12);
        et.setGravity(Gravity.TOP | Gravity.START);
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        et.setBackground(Theme.createRoundRectDrawable(dp(12), Theme.isCurrentThemeDark() ? 0xFF2C2C2E : 0xFFFFFFFF));
        if (minLines > 1) {
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        } else {
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        }
        return et;
    }

    private static TextView makeBtn(Context ctx, String label, int bg, int fg) {
        final TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(15);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(fg);
        tv.setBackground(Theme.createRoundRectDrawable(dp(12), bg));
        return tv;
    }

    private static void wrapSelection(EditText et, String pre, String post) {
        final int s = Math.max(0, et.getSelectionStart());
        final int e = Math.max(s, et.getSelectionEnd());
        final Editable ed = et.getText();
        ed.insert(e, post);
        ed.insert(s, pre);
        et.setSelection(s + pre.length(), e + pre.length());
    }

    private static void updateCounter(TextView tv, int len, boolean hasPhoto, int mode) {
        if (mode != 0) {
            tv.setVisibility(View.GONE);
            return;
        }
        tv.setVisibility(View.VISIBLE);
        final int max = hasPhoto ? 1024 : 4096;
        tv.setText(len + " / " + max);
        tv.setTextColor(len > max ? 0xFFFF453A : (Theme.isCurrentThemeDark() ? 0xFF8E8E93 : 0xFF6E6E73));
    }
}
