package org.telegram.ui.iosgram.assistant;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.QuoteSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.graphics.Outline;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Switch;
import org.telegram.ui.Components.poll.PollSendParams;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramSheet;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import org.telegram.tlgen.*;

/**
 * iOS-styled channel post, native poll/quiz, native checklist (todo), and HD PNG table builder.
 */
public final class IosgramAssistantPostSheet {

    private static WeakReference<Utilities.Callback<String>> activePhotoReceiver = new WeakReference<>(null);

    private IosgramAssistantPostSheet() {
    }

    public interface PostCallback {
        void onSendPost(String markdown, String mediaPath, boolean silent, int scheduleDate, boolean asDraft);
        void onSendPoll(PollSendParams params, boolean silent, int scheduleDate);
        void onSendTodo(TLGen_TodoList todo, boolean silent, int scheduleDate);
        void onTableImageCreated(String pngPath);
        void onPickPhoto();
    }

    /** Delivers a photo picked via the system/gallery picker into the currently open builder sheet. */
    public static void deliverPickedPhoto(String path) {
        if (TextUtils.isEmpty(path)) return;
        final Utilities.Callback<String> cb = activePhotoReceiver.get();
        if (cb != null) {
            AndroidUtilities.runOnUIThread(() -> cb.run(path));
        }
    }

    public static void show(Context context, String initialText, String lastImagePath, PostCallback cb) {
        if (context == null || cb == null) return;
        final int[] scheduleDate = {0};
        final int[] mode = {0}; // 0=post, 1=poll, 2=todo, 3=table
        final boolean[] silent = {false};
        final boolean[] attachPhoto = {!TextUtils.isEmpty(lastImagePath)};
        final String[] photoPath = {lastImagePath == null ? "" : lastImagePath};
        final boolean[] quiz = {false};
        final boolean[] multi = {false};
        final boolean[] pub = {false};
        final boolean[] todoCanComplete = {true};
        final boolean[] todoCanAppend = {false};
        final boolean[] tableDark = {Theme.isCurrentThemeDark()};
        final boolean[] previewOn = {false};
        final boolean[] busy = {false};

        final IosgramSheet sheet = new IosgramSheet(context, IosgramConfig.t("Конструктор поста", "Post builder")) {
            {
                final boolean isDark = dark();
                final int fg = textColor();
                final int sub = secondaryText();
                final int card = cardColor();
                final int sep = isDark ? 0x1FFFFFFF : 0x16000000;
                final int accent = IosColors.accent();
                final int accentFg = IosgramAssistantAvatarDrawable.contrastForeground(accent);
                final int segBg = isDark ? 0x1FFFFFFF : 0x12000000;

                // Top segmented control
                final LinearLayout segWrap = new LinearLayout(context);
                segWrap.setOrientation(LinearLayout.HORIZONTAL);
                segWrap.setPadding(dp(3), dp(3), dp(3), dp(3));
                final GradientDrawable segBgDr = new GradientDrawable();
                segBgDr.setCornerRadius(dp(11));
                segBgDr.setColor(segBg);
                segWrap.setBackground(segBgDr);

                final String[] labels = {
                    IosgramConfig.t("Пост", "Post"),
                    IosgramConfig.t("Опрос", "Poll"),
                    IosgramConfig.t("Чеклист", "Todo"),
                    IosgramConfig.t("Таблица", "Table")
                };
                final TextView[] tabViews = new TextView[labels.length];
                content.addView(segWrap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40, 16, 4, 16, 10));

                // Scrollable body
                final ScrollView sv = new ScrollView(context) {
                    @Override
                    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                        final int maxH = Math.max(dp(260), (int) (AndroidUtilities.displaySize.y * 0.56f));
                        final int hMode = MeasureSpec.getMode(heightMeasureSpec);
                        final int hSize = MeasureSpec.getSize(heightMeasureSpec);
                        if (hMode == MeasureSpec.UNSPECIFIED || hSize > maxH) {
                            heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST);
                        }
                        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
                    }
                };
                sv.setVerticalScrollBarEnabled(false);
                sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
                final LinearLayout body = new LinearLayout(context);
                body.setOrientation(LinearLayout.VERTICAL);
                body.setPadding(dp(16), dp(2), dp(16), dp(12));
                sv.addView(body, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                content.addView(sv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                // Title / Question input (poll & todo)
                final EditText titleInput = styledField(context, IosgramConfig.t("Вопрос или заголовок...", "Question or title..."), false, card, sep, fg, sub, accent);
                titleInput.setVisibility(View.GONE);
                body.addView(titleInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

                // Formatting toolbar + Preview toggle (post only)
                final LinearLayout fmtOuter = new LinearLayout(context);
                fmtOuter.setOrientation(LinearLayout.HORIZONTAL);
                fmtOuter.setGravity(Gravity.CENTER_VERTICAL);

                final HorizontalScrollView fmtScroll = new HorizontalScrollView(context);
                fmtScroll.setHorizontalScrollBarEnabled(false);
                fmtScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
                final LinearLayout fmtRow = new LinearLayout(context);
                fmtRow.setOrientation(LinearLayout.HORIZONTAL);
                fmtRow.setGravity(Gravity.CENTER_VERTICAL);
                fmtScroll.addView(fmtRow);
                fmtOuter.addView(fmtScroll, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 6, 0));

                final TextView previewToggle = makeChip(context, IosgramConfig.t("Превью", "Preview"), card, fg);
                fmtOuter.addView(previewToggle, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 32));
                body.addView(fmtOuter, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

                // Main multiline editor + live Markdown preview view
                final EditText editor = styledField(context, IosgramConfig.t("Текст поста...", "Post text..."), true, card, sep, fg, sub, accent);
                editor.setMinLines(5);
                editor.setMaxLines(12);
                if (!TextUtils.isEmpty(initialText)) {
                    editor.setText(initialText);
                    editor.setSelection(editor.getText().length());
                }
                body.addView(editor, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

                final TextView previewView = new TextView(context);
                previewView.setTextColor(fg);
                previewView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
                previewView.setTypeface(fontReg());
                previewView.setLineSpacing(dp(2), 1f);
                previewView.setPadding(dp(12), dp(10), dp(12), dp(10));
                previewView.setMinHeight(dp(120));
                previewView.setBackground(roundCard(dp(12), card, sep));
                previewView.setVisibility(View.GONE);
                body.addView(previewView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

                // Quiz explanation input (only when mode == 1 && quiz)
                final EditText solutionInput = styledField(context, IosgramConfig.t("Пояснение к ответу (необязательно)...", "Quiz explanation (optional)..."), true, card, sep, fg, sub, accent);
                solutionInput.setMinLines(2);
                solutionInput.setMaxLines(4);
                solutionInput.setVisibility(View.GONE);
                body.addView(solutionInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 4));

                // Hint + counter row
                final LinearLayout metaRow = new LinearLayout(context);
                metaRow.setOrientation(LinearLayout.HORIZONTAL);
                metaRow.setGravity(Gravity.TOP);
                final TextView hint = new TextView(context);
                hint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
                hint.setTypeface(fontReg());
                hint.setTextColor(sub);
                hint.setLineSpacing(dp(1.5f), 1f);
                final TextView counter = new TextView(context);
                counter.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
                counter.setTypeface(fontMed());
                counter.setTextColor(sub);
                counter.setGravity(Gravity.END);
                metaRow.addView(hint, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 2, 2, 8, 8));
                metaRow.addView(counter, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 2, 2, 8));
                body.addView(metaRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                // Formatting chip buttons
                final String[][] fmts = {
                    {"B", "**", "**"},
                    {"I", "*", "*"},
                    {"S", "~~", "~~"},
                    {"||", "||", "||"},
                    {"</>", "`", "`"},
                    {">", "> ", ""},
                    {"URL", "[", "](https://)"}
                };
                for (String[] f : fmts) {
                    final TextView b = makeChip(context, f[0], card, fg);
                    if ("B".equals(f[0])) b.setTypeface(fontBold());
                    else if ("I".equals(f[0])) b.setTypeface(Typeface.create(fontReg(), Typeface.ITALIC));
                    b.setOnClickListener(v -> {
                        if (previewOn[0]) {
                            previewOn[0] = false;
                            previewView.setVisibility(View.GONE);
                            editor.setVisibility(View.VISIBLE);
                            styleChip(previewToggle, false, card, fg, accent, accentFg);
                        }
                        wrapSelection(editor, f[1], f[2]);
                    });
                    fmtRow.addView(b, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 32, 0, 0, 6, 0));
                }

                // Inline validation banner (replaces Toast)
                final TextView errorBanner = new TextView(context);
                errorBanner.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
                errorBanner.setTypeface(fontMed());
                errorBanner.setTextColor(isDark ? 0xFFFF6961 : 0xFFD70015);
                errorBanner.setPadding(dp(12), dp(8), dp(12), dp(8));
                errorBanner.setBackground(roundCard(dp(10), isDark ? 0x26FF453A : 0x18FF3B30, 0));
                errorBanner.setVisibility(View.GONE);
                body.addView(errorBanner, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

                final Utilities.Callback<String> showError = msg -> {
                    errorBanner.setText(msg);
                    errorBanner.setVisibility(TextUtils.isEmpty(msg) ? View.GONE : View.VISIBLE);
                    if (!TextUtils.isEmpty(msg)) {
                        sv.post(() -> sv.smoothScrollTo(0, errorBanner.getTop()));
                    }
                };

                // Photo card (post mode)
                final LinearLayout photoCard = new LinearLayout(context);
                photoCard.setOrientation(LinearLayout.HORIZONTAL);
                photoCard.setGravity(Gravity.CENTER_VERTICAL);
                photoCard.setPadding(dp(12), dp(10), dp(12), dp(10));
                photoCard.setBackground(roundCard(dp(14), card, sep));

                final ImageView photoThumb = new ImageView(context);
                photoThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                photoThumb.setBackground(roundCard(dp(8), isDark ? 0x1FFFFFFF : 0x12000000, 0));
                if (Build.VERSION.SDK_INT >= 21) {
                    photoThumb.setClipToOutline(true);
                    photoThumb.setOutlineProvider(new ViewOutlineProvider() {
                        @Override
                        public void getOutline(View view, Outline outline) {
                            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(8));
                        }
                    });
                }
                photoThumb.setVisibility(View.GONE);
                photoCard.addView(photoThumb, LayoutHelper.createLinear(42, 42, 0, 0, 10, 0));

                final LinearLayout photoTextCol = new LinearLayout(context);
                photoTextCol.setOrientation(LinearLayout.VERTICAL);
                final TextView photoTitle = new TextView(context);
                photoTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
                photoTitle.setTypeface(fontReg());
                photoTitle.setTextColor(fg);
                final TextView photoSub = new TextView(context);
                photoSub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
                photoSub.setTypeface(fontReg());
                photoSub.setTextColor(sub);
                photoSub.setSingleLine(true);
                photoSub.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                photoTextCol.addView(photoTitle);
                photoTextCol.addView(photoSub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
                photoCard.addView(photoTextCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));

                final TextView pickPhotoBtn = new TextView(context);
                pickPhotoBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
                pickPhotoBtn.setTypeface(fontMed());
                pickPhotoBtn.setTextColor(accent);
                pickPhotoBtn.setPadding(dp(8), dp(6), dp(8), dp(6));
                pickPhotoBtn.setOnClickListener(v -> cb.onPickPhoto());
                photoCard.addView(pickPhotoBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 4, 0));

                final Switch swPhoto = new Switch(context);
                swPhoto.setChecked(attachPhoto[0], false);
                photoCard.addView(swPhoto, LayoutHelper.createLinear(37, 20));
                body.addView(photoCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

                // Options grouped card
                final LinearLayout optCard = new LinearLayout(context);
                optCard.setOrientation(LinearLayout.VERTICAL);
                optCard.setBackground(roundCard(dp(14), card, sep));
                body.addView(optCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

                final Switch[] swQuizRef = new Switch[1];
                final Switch[] swMultiRef = new Switch[1];
                final View rowQuiz = makeSwitchRow(context, IosgramConfig.t("Режим викторины", "Quiz mode"),
                    IosgramConfig.t("Отметь верный вариант звёздочкой *", "Prefix correct option with *"),
                    false, fg, sub, sw -> swQuizRef[0] = sw, v -> {
                        quiz[0] = v;
                        if (v && multi[0]) {
                            multi[0] = false;
                            if (swMultiRef[0] != null) swMultiRef[0].setChecked(false, true);
                        }
                        solutionInput.setVisibility(v ? View.VISIBLE : View.GONE);
                    });
                final View sepQuiz = makeDivider(context, sep);
                final View rowMulti = makeSwitchRow(context, IosgramConfig.t("Несколько вариантов", "Multiple answers"),
                    null, false, fg, sub, sw -> swMultiRef[0] = sw, v -> {
                        multi[0] = v;
                        if (v && quiz[0]) {
                            quiz[0] = false;
                            if (swQuizRef[0] != null) swQuizRef[0].setChecked(false, true);
                            solutionInput.setVisibility(View.GONE);
                        }
                    });
                final View sepMulti = makeDivider(context, sep);
                final View rowPublic = makeSwitchRow(context, IosgramConfig.t("Открытое голосование", "Public voters"),
                    IosgramConfig.t("Видно, кто за что проголосовал", "Show who voted for what"),
                    false, fg, sub, null, v -> pub[0] = v);

                final View rowTodoComplete = makeSwitchRow(context, IosgramConfig.t("Другие могут отмечать", "Others can complete"),
                    null, true, fg, sub, null, v -> todoCanComplete[0] = v);
                final View sepTodo = makeDivider(context, sep);
                final View rowTodoAppend = makeSwitchRow(context, IosgramConfig.t("Другие могут добавлять", "Others can add items"),
                    null, false, fg, sub, null, v -> todoCanAppend[0] = v);

                final View rowTableDark = makeSwitchRow(context, IosgramConfig.t("Тёмная карточка", "Dark card"),
                    null, tableDark[0], fg, sub, null, v -> tableDark[0] = v);

                final View sepBeforeCommon = makeDivider(context, sep);
                final View rowSilent = makeSwitchRow(context, IosgramConfig.t("Отправить без звука", "Send silently"),
                    null, false, fg, sub, null, v -> silent[0] = v);

                // Schedule row inside grouped card
                final View sepSched = makeDivider(context, sep);
                final LinearLayout rowSched = new LinearLayout(context);
                rowSched.setOrientation(LinearLayout.HORIZONTAL);
                rowSched.setGravity(Gravity.CENTER_VERTICAL);
                rowSched.setPadding(dp(14), dp(12), dp(14), dp(12));
                final TextView schedLabel = new TextView(context);
                schedLabel.setText(IosgramConfig.t("Время отправки", "Schedule"));
                schedLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
                schedLabel.setTypeface(fontReg());
                schedLabel.setTextColor(fg);
                final TextView schedVal = new TextView(context);
                schedVal.setText(IosgramConfig.t("Сейчас", "Now"));
                schedVal.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
                schedVal.setTypeface(fontReg());
                schedVal.setTextColor(sub);
                final TextView schedClear = new TextView(context);
                schedClear.setText(IosgramConfig.t("Сбросить", "Reset"));
                schedClear.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
                schedClear.setTypeface(fontMed());
                schedClear.setTextColor(accent);
                schedClear.setPadding(dp(8), dp(2), 0, dp(2));
                schedClear.setVisibility(View.GONE);
                rowSched.addView(schedLabel, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));
                rowSched.addView(schedVal, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
                rowSched.addView(schedClear, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
                rowSched.setOnClickListener(v -> AlertsCreator.createScheduleDatePickerDialog(context, 0L, (notify, sched, repeat) -> {
                    scheduleDate[0] = sched;
                    if (sched > 0) {
                        schedVal.setText(IosgramAssistantReminders.formatDateTime(sched * 1000L));
                        schedVal.setTextColor(accent);
                        schedClear.setVisibility(View.VISIBLE);
                    } else {
                        schedVal.setText(IosgramConfig.t("Сейчас", "Now"));
                        schedVal.setTextColor(sub);
                        schedClear.setVisibility(View.GONE);
                    }
                }));
                schedClear.setOnClickListener(v -> {
                    scheduleDate[0] = 0;
                    schedVal.setText(IosgramConfig.t("Сейчас", "Now"));
                    schedVal.setTextColor(sub);
                    schedClear.setVisibility(View.GONE);
                });

                optCard.addView(rowQuiz);
                optCard.addView(sepQuiz);
                optCard.addView(rowMulti);
                optCard.addView(sepMulti);
                optCard.addView(rowPublic);
                optCard.addView(rowTodoComplete);
                optCard.addView(sepTodo);
                optCard.addView(rowTodoAppend);
                optCard.addView(rowTableDark);
                optCard.addView(sepBeforeCommon);
                optCard.addView(rowSilent);
                optCard.addView(sepSched);
                optCard.addView(rowSched);

                // Fixed bottom action bar
                content.addView(makeDivider(context, sep), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 0, 0, 0, 0));
                final LinearLayout actions = new LinearLayout(context);
                actions.setOrientation(LinearLayout.HORIZONTAL);
                actions.setPadding(dp(16), dp(10), dp(16), dp(14));
                final TextView draftBtn = makeActionBtn(context, IosgramConfig.t("В черновик", "Save draft"), card, fg);
                final TextView sendBtn = makeActionBtn(context, IosgramConfig.t("Выбрать чат", "Pick chat"), accent, accentFg);
                actions.addView(draftBtn, LayoutHelper.createLinear(0, 48, 1f, 0, 0, 10, 0));
                actions.addView(sendBtn, LayoutHelper.createLinear(0, 48, 1f));
                content.addView(actions, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                final Runnable refreshCounter = () -> {
                    final String txt = editor.getText() == null ? "" : editor.getText().toString();
                    final boolean hasPhoto = attachPhoto[0] && !TextUtils.isEmpty(photoPath[0]);
                    updateCounter(counter, txt, hasPhoto, mode[0], sub);
                };

                final Runnable refreshPhoto = () -> {
                    final boolean has = !TextUtils.isEmpty(photoPath[0]) && new File(photoPath[0]).isFile();
                    if (has) {
                        final String p = photoPath[0];
                        photoTitle.setText(IosgramConfig.t("Фото к посту", "Post photo"));
                        photoSub.setText(new File(p).getName());
                        pickPhotoBtn.setText(IosgramConfig.t("Заменить", "Change"));
                        swPhoto.setVisibility(View.VISIBLE);
                        swPhoto.setChecked(attachPhoto[0], false);
                        photoThumb.setVisibility(View.VISIBLE);
                        photoThumb.setAlpha(attachPhoto[0] ? 1f : 0.45f);
                        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
                            final Bitmap bmp = IosgramAssistantMedia.decodeScaled(p, 160);
                            AndroidUtilities.runOnUIThread(() -> {
                                if (bmp != null && p.equals(photoPath[0])) {
                                    photoThumb.setImageBitmap(bmp);
                                }
                            });
                        });
                    } else {
                        photoPath[0] = "";
                        attachPhoto[0] = false;
                        photoTitle.setText(IosgramConfig.t("Фото", "Photo"));
                        photoSub.setText(IosgramConfig.t("Не прикреплено", "Not attached"));
                        pickPhotoBtn.setText(IosgramConfig.t("Выбрать", "Pick"));
                        swPhoto.setVisibility(View.GONE);
                        photoThumb.setVisibility(View.GONE);
                        photoThumb.setImageDrawable(null);
                    }
                    refreshCounter.run();
                };

                swPhoto.setOnClickListener(v -> {
                    final boolean nv = !swPhoto.isChecked();
                    swPhoto.setChecked(nv, true);
                    attachPhoto[0] = nv;
                    photoThumb.setAlpha(nv ? 1f : 0.45f);
                    refreshCounter.run();
                });

                activePhotoReceiver = new WeakReference<>(picked -> {
                    photoPath[0] = picked;
                    attachPhoto[0] = true;
                    refreshPhoto.run();
                });

                previewToggle.setOnClickListener(v -> {
                    previewOn[0] = !previewOn[0];
                    styleChip(previewToggle, previewOn[0], card, fg, accent, accentFg);
                    if (previewOn[0]) {
                        final String raw = editor.getText() == null ? "" : editor.getText().toString();
                        previewView.setText(raw.trim().isEmpty()
                            ? IosgramConfig.t("Пустой текст", "Empty text")
                            : renderMarkdownPreview(raw, isDark, accent));
                        editor.setVisibility(View.GONE);
                        previewView.setVisibility(View.VISIBLE);
                    } else {
                        previewView.setVisibility(View.GONE);
                        editor.setVisibility(View.VISIBLE);
                    }
                });

                final Runnable refreshMode = () -> {
                    showError.run("");
                    for (int i = 0; i < tabViews.length; i++) {
                        final boolean sel = i == mode[0];
                        final GradientDrawable d = new GradientDrawable();
                        d.setCornerRadius(dp(8.5f));
                        d.setColor(sel ? accent : 0x00000000);
                        tabViews[i].setBackground(d);
                        tabViews[i].setTextColor(sel ? accentFg : sub);
                        tabViews[i].setTypeface(sel ? fontSemibold() : fontMed());
                    }
                    final int m = mode[0];
                    if (m != 0 && previewOn[0]) {
                        previewOn[0] = false;
                        previewView.setVisibility(View.GONE);
                        editor.setVisibility(View.VISIBLE);
                        styleChip(previewToggle, false, card, fg, accent, accentFg);
                    }
                    titleInput.setVisibility((m == 1 || m == 2) ? View.VISIBLE : View.GONE);
                    fmtOuter.setVisibility(m == 0 ? View.VISIBLE : View.GONE);
                    photoCard.setVisibility(m == 0 ? View.VISIBLE : View.GONE);
                    solutionInput.setVisibility((m == 1 && quiz[0]) ? View.VISIBLE : View.GONE);

                    rowQuiz.setVisibility(m == 1 ? View.VISIBLE : View.GONE);
                    sepQuiz.setVisibility(m == 1 ? View.VISIBLE : View.GONE);
                    rowMulti.setVisibility(m == 1 ? View.VISIBLE : View.GONE);
                    sepMulti.setVisibility(m == 1 ? View.VISIBLE : View.GONE);
                    rowPublic.setVisibility(m == 1 ? View.VISIBLE : View.GONE);

                    rowTodoComplete.setVisibility(m == 2 ? View.VISIBLE : View.GONE);
                    sepTodo.setVisibility(m == 2 ? View.VISIBLE : View.GONE);
                    rowTodoAppend.setVisibility(m == 2 ? View.VISIBLE : View.GONE);

                    rowTableDark.setVisibility(m == 3 ? View.VISIBLE : View.GONE);

                    sepBeforeCommon.setVisibility((m == 1 || m == 2) ? View.VISIBLE : View.GONE);
                    rowSilent.setVisibility(m == 3 ? View.GONE : View.VISIBLE);
                    sepSched.setVisibility(m == 3 ? View.GONE : View.VISIBLE);
                    rowSched.setVisibility(m == 3 ? View.GONE : View.VISIBLE);
                    draftBtn.setVisibility(m == 0 ? View.VISIBLE : View.GONE);

                    if (m == 0) {
                        hint.setText(IosgramConfig.t("Поддерживаются **жирный**, *курсив*, ~~зачёркн.~~, ||спойлер||, `код`, > цитата, [текст](url).", "Supports Markdown converted to native Telegram entities."));
                        editor.setHint(IosgramConfig.t("Текст поста...", "Post text..."));
                        sendBtn.setText(IosgramConfig.t("Выбрать чат", "Pick chat"));
                    } else if (m == 1) {
                        titleInput.setHint(IosgramConfig.t("Вопрос опроса...", "Poll question..."));
                        hint.setText(IosgramConfig.t("Один вариант на строку (2–12). В викторине поставь * перед верным.", "One option per line (2–12). Prefix the right answer with * for a quiz."));
                        editor.setHint(IosgramConfig.t("Вариант 1\n*Вариант 2\nВариант 3", "Option 1\n*Option 2"));
                        sendBtn.setText(IosgramConfig.t("Отправить опрос", "Send poll"));
                    } else if (m == 2) {
                        titleInput.setHint(IosgramConfig.t("Название чеклиста...", "Checklist title..."));
                        hint.setText(IosgramConfig.t("Один пункт на строку (1–30).", "One item per line (1–30)."));
                        editor.setHint(IosgramConfig.t("Сделать обложку\nПроверить текст\nОпубликовать", "Cover art\nProofread\nPublish"));
                        sendBtn.setText(IosgramConfig.t("Отправить чеклист", "Send checklist"));
                    } else {
                        hint.setText(IosgramConfig.t("Столбцы через | или ; (первая строка — заголовок). Рендерит HD PNG-карточку.", "Columns separated by | or ; (first row is header). Renders an HD PNG card."));
                        editor.setHint("Модель | Цена | Скорость\nGemini | Бесплатно | Быстро");
                        sendBtn.setText(IosgramConfig.t("Создать PNG-таблицу", "Render PNG table"));
                    }
                    refreshCounter.run();
                };

                for (int i = 0; i < labels.length; i++) {
                    final int idx = i;
                    final TextView tv = new TextView(context);
                    tv.setText(labels[i]);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
                    tv.setGravity(Gravity.CENTER);
                    tv.setSingleLine(true);
                    tv.setEllipsize(TextUtils.TruncateAt.END);
                    tv.setOnClickListener(v -> {
                        if (busy[0]) return;
                        mode[0] = idx;
                        refreshMode.run();
                    });
                    tabViews[i] = tv;
                    segWrap.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f));
                }

                refreshPhoto.run();
                refreshMode.run();

                editor.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                    @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                        if (errorBanner.getVisibility() == View.VISIBLE) showError.run("");
                        refreshCounter.run();
                    }
                    @Override public void afterTextChanged(Editable s) {}
                });

                draftBtn.setOnClickListener(v -> {
                    if (busy[0]) return;
                    final String txt = editor.getText().toString().trim();
                    if (txt.isEmpty()) {
                        showError.run(IosgramConfig.t("Введите текст для черновика.", "Enter text for the draft."));
                        return;
                    }
                    if (attachPhoto[0] && !TextUtils.isEmpty(photoPath[0])) {
                        android.widget.Toast.makeText(
                            context,
                            IosgramConfig.t("Черновик сохранит только текст (фото не прикрепляется).", "Draft saves text only (attached photo is omitted)."),
                            android.widget.Toast.LENGTH_SHORT
                        ).show();
                    }
                    dismiss();
                    cb.onSendPost(txt, null, silent[0], scheduleDate[0], true);
                });

                sendBtn.setOnClickListener(v -> {
                    if (busy[0]) return;
                    final String bodyTxt = editor.getText().toString().trim();
                    if (mode[0] == 0) {
                        final String p = (attachPhoto[0] && !TextUtils.isEmpty(photoPath[0])) ? photoPath[0] : null;
                        if (bodyTxt.isEmpty() && p == null) {
                            showError.run(IosgramConfig.t("Введите текст или прикрепите фото.", "Enter text or attach a photo."));
                            return;
                        }
                        final int limit = p != null ? 1024 : 4096;
                        final int parsedLen = IosgramAssistantMarkdown.toTelegramEntities(bodyTxt).text.length();
                        if (parsedLen > limit) {
                            showError.run(IosgramConfig.t("Превышен лимит символов (" + parsedLen + "/" + limit + ").", "Character limit exceeded (" + parsedLen + "/" + limit + ")."));
                            return;
                        }
                        dismiss();
                        cb.onSendPost(bodyTxt, p, silent[0], scheduleDate[0], false);
                    } else if (mode[0] == 1) {
                        final String q = titleInput.getText().toString().trim();
                        if (q.isEmpty()) {
                            showError.run(IosgramConfig.t("Введите вопрос опроса.", "Enter a poll question."));
                            return;
                        }
                        if (q.length() > 255) {
                            showError.run(IosgramConfig.t("Вопрос опроса длиннее 255 символов (" + q.length() + ").", "Poll question exceeds 255 chars (" + q.length() + ")."));
                            return;
                        }
                        final String sol = solutionInput.getText().toString().trim();
                        final PollSendParams psp = buildPoll(q, bodyTxt, quiz[0], multi[0], pub[0], sol);
                        if (psp == null) {
                            showError.run(IosgramConfig.t("Укажите от 2 до 12 вариантов (до 100 симв., в викторине один *верный).", "Provide 2 to 12 options (<=100 chars, one *correct in quiz)."));
                            return;
                        }
                        dismiss();
                        cb.onSendPoll(psp, silent[0], scheduleDate[0]);
                    } else if (mode[0] == 2) {
                        final String todoTitle = titleInput.getText().toString().trim();
                        if (todoTitle.length() > 255) {
                            showError.run(IosgramConfig.t("Название списка длиннее 255 символов.", "Checklist title exceeds 255 chars."));
                            return;
                        }
                        final TLGen_TodoList todo = buildTodo(todoTitle, bodyTxt, todoCanComplete[0], todoCanAppend[0]);
                        if (todo == null) {
                            showError.run(IosgramConfig.t("Добавьте хотя бы один пункт (по одному на строку).", "Add at least one item (one per line)."));
                            return;
                        }
                        dismiss();
                        cb.onSendTodo(todo, silent[0], scheduleDate[0]);
                    } else {
                        final List<String[]> rows = IosgramAssistantCreative.parseTableText(bodyTxt);
                        if (rows.isEmpty()) {
                            showError.run(IosgramConfig.t("Введите хотя бы одну строку таблицы (через | или ;).", "Enter at least one table row (separated by | or ;)."));
                            return;
                        }
                        busy[0] = true;
                        sendBtn.setAlpha(0.6f);
                        sendBtn.setText(IosgramConfig.t("Создаю...", "Rendering..."));
                        final boolean useDark = tableDark[0];
                        IosgramAssistantDialog.ASSISTANT_IO_QUEUE.postRunnable(() -> {
                            final File png = IosgramAssistantCreative.renderTableCard(rows, useDark);
                            AndroidUtilities.runOnUIThread(() -> {
                                busy[0] = false;
                                sendBtn.setAlpha(1f);
                                sendBtn.setText(IosgramConfig.t("Создать PNG-таблицу", "Render PNG table"));
                                if (png != null) {
                                    dismiss();
                                    cb.onTableImageCreated(png.getAbsolutePath());
                                } else {
                                    showError.run(IosgramConfig.t("Не удалось создать таблицу.", "Failed to render table."));
                                }
                            });
                        });
                    }
                });

                setOnDismissListener(d -> {
                    activePhotoReceiver.clear();
                });
            }
        };
        sheet.show();
    }

    private static PollSendParams buildPoll(String question, String rawOptions, boolean quiz, boolean multi, boolean pub, String solution) {
        final String[] lines = rawOptions.split("\n");
        final TLRPC.TL_messageMediaPoll media = new TLRPC.TL_messageMediaPoll();
        final TLGen_Poll poll = new TLGen_Poll_poll();
        poll.id = Utilities.random.nextLong();
        poll.question = new TLRPC.TL_textWithEntities();
        poll.question.text = question;
        poll.public_voters = pub;
        poll.multiple_choice = multi && !quiz;
        poll.quiz = quiz;
        if (pub) poll.flags |= TLObject.FLAG_1;
        if (poll.multiple_choice) poll.flags |= TLObject.FLAG_2;
        if (quiz) poll.flags |= TLObject.FLAG_3;

        final ArrayList<Integer> correct = new ArrayList<>();
        int idx = 0;
        for (String ln : lines) {
            String t = ln.trim();
            if (t.isEmpty()) continue;
            if (idx >= 12) break;
            if (quiz && t.startsWith("*")) {
                t = t.substring(1).trim();
                // Quiz mode allows exactly one correct option; reject ambiguous multiple '*' markers.
                if (!correct.isEmpty()) return null;
                correct.add(idx);
            }
            if (t.isEmpty()) continue;
            if (t.length() > 100) t = t.substring(0, 100);
            final TLRPC.TL_pollAnswer ans = new TLRPC.TL_pollAnswer();
            ans.text = new TLRPC.TL_textWithEntities();
            ans.text.text = t;
            try {
                ans.option = String.valueOf(idx).getBytes("UTF-8");
            } catch (Throwable e) {
                ans.option = String.valueOf(idx).getBytes();
            }
            poll.answers.add(ans);
            idx++;
        }
        if (poll.answers.size() < 2) return null;
        if (quiz && correct.isEmpty()) correct.add(0);
        media.poll = poll;
        media.results = new TLGen_PollResults_pollResults();
        if (quiz && !TextUtils.isEmpty(solution)) {
            media.results.solution = solution.length() > 200 ? solution.substring(0, 200) : solution;
        }
        return new PollSendParams(null, media, 0L, null, null, quiz ? correct : null);
    }

    private static TLGen_TodoList buildTodo(String title, String rawItems, boolean canComplete, boolean canAppend) {
        final TLGen_TodoList todo = new TLGen_TodoList();
        todo.title = new TLRPC.TL_textWithEntities();
        todo.title.text = TextUtils.isEmpty(title) ? IosgramConfig.t("Список задач", "Checklist") : title;
        todo.others_can_complete = canComplete;
        todo.others_can_append = canAppend;
        int id = 1;
        for (String ln : rawItems.split("\n")) {
            final String t = ln.trim().replaceFirst("^(?:[-*\\u2022]\\s*)?(?:\\[[ xX]?\\]\\s*)?", "").trim();
            if (t.isEmpty()) continue;
            if (id > 30) break;
            final TLGen_TodoItem it = new TLGen_TodoItem();
            it.id = id++;
            it.title = new TLRPC.TL_textWithEntities();
            it.title.text = t.length() > 100 ? t.substring(0, 100) : t;
            todo.list.add(it);
        }
        return todo.list.isEmpty() ? null : todo;
    }

    private static CharSequence renderMarkdownPreview(String raw, boolean dark, int accent) {
        final IosgramAssistantMarkdown.TelegramParsed parsed = IosgramAssistantMarkdown.toTelegramEntities(raw);
        final SpannableStringBuilder ssb = new SpannableStringBuilder(parsed.text);
        if (parsed.entities != null) {
            final int len = ssb.length();
            for (TLRPC.MessageEntity e : parsed.entities) {
                final int st = Math.max(0, Math.min(len, e.offset));
                final int en = Math.max(st, Math.min(len, e.offset + e.length));
                if (en <= st) continue;
                if (e instanceof TLRPC.TL_messageEntityBold) {
                    ssb.setSpan(new StyleSpan(Typeface.BOLD), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                } else if (e instanceof TLRPC.TL_messageEntityItalic) {
                    ssb.setSpan(new StyleSpan(Typeface.ITALIC), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                } else if (e instanceof TLRPC.TL_messageEntityUnderline) {
                    ssb.setSpan(new UnderlineSpan(), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                } else if (e instanceof TLRPC.TL_messageEntityStrike) {
                    ssb.setSpan(new StrikethroughSpan(), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                } else if (e instanceof TLRPC.TL_messageEntityCode || e instanceof TLRPC.TL_messageEntityPre) {
                    ssb.setSpan(new TypefaceSpan("monospace"), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.setSpan(new BackgroundColorSpan(dark ? 0x28FFFFFF : 0x14000000), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                } else if (e instanceof TLRPC.TL_messageEntitySpoiler) {
                    ssb.setSpan(new BackgroundColorSpan(dark ? 0x55FFFFFF : 0x33000000), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                } else if (e instanceof TLRPC.TL_messageEntityBlockquote) {
                    ssb.setSpan(new QuoteSpan(accent), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                } else if (e instanceof TLRPC.TL_messageEntityTextUrl) {
                    ssb.setSpan(new ForegroundColorSpan(accent), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.setSpan(new UnderlineSpan(), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }
        return ssb;
    }

    private static EditText styledField(Context ctx, String hint, boolean multi, int card, int sep, int fg, int sub, int accent) {
        final EditText et = IosgramAssistantDialog.styleEditText(ctx, new EditText(ctx), hint, multi, null);
        et.setTextColor(fg);
        et.setHintTextColor(sub);
        et.setHighlightColor(Theme.multAlpha(accent, 0.30f));
        et.setBackground(roundCard(dp(12), card, sep));
        return et;
    }

    private static TextView makeChip(Context ctx, String text, int card, int fg) {
        final TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
        tv.setTypeface(fontMed());
        tv.setTextColor(fg);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(11), 0, dp(11), 0);
        tv.setBackground(roundCard(dp(9), card, 0));
        return tv;
    }

    private static void styleChip(TextView tv, boolean active, int card, int fg, int accent, int accentFg) {
        tv.setBackground(roundCard(dp(9), active ? accent : card, 0));
        tv.setTextColor(active ? accentFg : fg);
    }

    private static TextView makeActionBtn(Context ctx, String label, int bg, int fg) {
        final TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        tv.setTypeface(fontSemibold());
        tv.setTextColor(fg);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(roundCard(dp(13), bg, 0));
        return tv;
    }

    private static View makeSwitchRow(Context ctx, String title, String subtitle, boolean checked, int fg, int sub,
                                      Utilities.Callback<Switch> swOut, Utilities.Callback<Boolean> onToggle) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(11), dp(14), dp(11));

        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
        t.setTypeface(fontReg());
        t.setTextColor(fg);
        col.addView(t);
        if (!TextUtils.isEmpty(subtitle)) {
            final TextView s = new TextView(ctx);
            s.setText(subtitle);
            s.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
            s.setTypeface(fontReg());
            s.setTextColor(sub);
            col.addView(s, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1.5f, 0, 0));
        }
        row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 12, 0));

        final Switch sw = new Switch(ctx);
        sw.setChecked(checked, false);
        row.addView(sw, LayoutHelper.createLinear(37, 20));
        if (swOut != null) swOut.run(sw);
        row.setOnClickListener(v -> {
            final boolean nv = !sw.isChecked();
            sw.setChecked(nv, true);
            if (onToggle != null) onToggle.run(nv);
        });
        return row;
    }

    private static View makeDivider(Context ctx, int color) {
        final View v = new View(ctx);
        v.setBackgroundColor(color);
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f)));
        lp.leftMargin = dp(14);
        v.setLayoutParams(lp);
        return v;
    }

    private static GradientDrawable roundCard(int radiusPx, int fill, int stroke) {
        final GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(radiusPx);
        d.setColor(fill);
        if (stroke != 0) d.setStroke(Math.max(1, dp(0.5f)), stroke);
        return d;
    }

    private static void wrapSelection(EditText et, String pre, String post) {
        final Editable ed = et.getText();
        final int s = Math.max(0, et.getSelectionStart());
        final int e = Math.max(s, et.getSelectionEnd());
        ed.insert(e, post);
        ed.insert(s, pre);
        et.setSelection(s + pre.length(), e + pre.length());
    }

    private static void updateCounter(TextView tv, String txt, boolean hasPhoto, int mode, int subColor) {
        if (mode == 0) {
            final int limit = hasPhoto ? 1024 : 4096;
            tv.setText(txt.length() + " / " + limit);
            tv.setTextColor(txt.length() > limit ? 0xFFFF453A : subColor);
        } else {
            int lines = 0;
            for (String ln : txt.split("\n")) {
                if (!ln.trim().isEmpty()) lines++;
            }
            if (mode == 1) {
                tv.setText(lines + " / 12");
                tv.setTextColor(lines > 12 ? 0xFFFF453A : subColor);
            } else if (mode == 2) {
                tv.setText(lines + " / 30");
                tv.setTextColor(lines > 30 ? 0xFFFF453A : subColor);
            } else {
                tv.setText(lines + " " + IosgramConfig.t("стр.", "rows"));
                tv.setTextColor(subColor);
            }
        }
    }

    private static Typeface fontReg() {
        final Typeface t = IosFonts.regular();
        return t != null ? t : Typeface.DEFAULT;
    }

    private static Typeface fontMed() {
        final Typeface t = IosFonts.medium();
        return t != null ? t : Typeface.DEFAULT;
    }

    private static Typeface fontSemibold() {
        final Typeface t = IosFonts.semibold();
        return t != null ? t : Typeface.DEFAULT_BOLD;
    }

    private static Typeface fontBold() {
        final Typeface t = IosFonts.bold();
        return t != null ? t : Typeface.DEFAULT_BOLD;
    }
}
