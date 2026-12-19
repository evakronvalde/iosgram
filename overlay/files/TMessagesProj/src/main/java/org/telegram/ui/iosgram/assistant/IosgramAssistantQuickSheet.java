package org.telegram.ui.iosgram.assistant;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.AlertDialog;
import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramSheet;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Compact draft-only AI rewrite & reply helper invoked directly from another chat's composer.
 * Never auto-sends messages; only hands the transformed draft text back to the caller.
 */
public final class IosgramAssistantQuickSheet {

    private IosgramAssistantQuickSheet() {
    }

    public static void show(Context context, int account, CharSequence currentDraft,
                            String replyContextText, Utilities.Callback<String> onApplyDraft) {
        if (context == null || onApplyDraft == null) return;
        final String draft = currentDraft == null ? "" : currentDraft.toString().trim();
        if (draft.isEmpty() && TextUtils.isEmpty(replyContextText)) {
            Toast.makeText(context, IosgramConfig.t("Введите текст в поле ввода или выберите ответ.", "Type a draft first or reply to a message."), Toast.LENGTH_SHORT).show();
            return;
        }

        final IosgramSheet sheet = new IosgramSheet(context, IosgramConfig.t("Помощник iOSgram", "iOSgram Assistant")) {
            {
                final LinearLayout headerRow = new LinearLayout(context);
                headerRow.setOrientation(LinearLayout.HORIZONTAL);
                headerRow.setGravity(Gravity.CENTER_VERTICAL);
                final int catMode = !IosgramAssistantConfig.hasAnyAiConfigured()
                    ? IosgramAssistantMascotView.MODE_SLEEP
                    : (draft.isEmpty() ? IosgramAssistantMascotView.MODE_LOVE : IosgramAssistantMascotView.MODE_TYPING);
                final IosgramAssistantMascotView cat = new IosgramAssistantMascotView(context, catMode);
                headerRow.addView(cat, LayoutHelper.createLinear(44, 35, 0, 0, 10, 0));
                final TextView sub = new TextView(context);
                sub.setTextSize(13);
                sub.setTextColor(secondaryText());
                sub.setText(draft.isEmpty()
                    ? IosgramConfig.t("Подготовить вариант ответа (не отправляется; текст уйдёт выбранному ИИ):", "Draft a reply (never auto-sends; text goes to your selected AI):")
                    : IosgramConfig.t("Изменить черновик (не отправляется; текст уйдёт выбранному ИИ):", "Transform draft (never auto-sends; text goes to your selected AI):"));
                headerRow.addView(sub, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
                content.addView(headerRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 18, 10));

                final String[][] presets = draft.isEmpty()
                    ? new String[][]{
                        {IosgramConfig.t("Ответить вежливо и кратко", "Reply politely & briefly"), "Write a polite, concise reply to the quoted message. Output only the reply text."},
                        {IosgramConfig.t("Ответить дружелюбно", "Reply warmly"), "Write a friendly, warm reply to the quoted message. Output only the reply text."},
                        {IosgramConfig.t("Ответить официально", "Reply formally"), "Write a polite, formal reply to the quoted message. Output only the reply text."},
                        {IosgramConfig.t("Вежливо отказать", "Decline politely"), "Write a tactful, polite refusal to the quoted message. Output only the reply text."}
                    }
                    : new String[][]{
                        {IosgramConfig.t("Исправить ошибки и пунктуацию", "Fix grammar & spelling"), "Fix grammar, spelling, and punctuation without changing tone or meaning. Output only the corrected text."},
                        {IosgramConfig.t("Короче и яснее", "Shorter & clearer"), "Make this message shorter, clearer, and punchier. Output only the rewritten text."},
                        {IosgramConfig.t("Вежливо и мягко", "Polite & warm"), "Rewrite this message politely, warmly, and tactfully. Output only the rewritten text."},
                        {IosgramConfig.t("Деловой / официальный", "Formal / business"), "Rewrite this message in a clean, professional business tone. Output only the rewritten text."},
                        {IosgramConfig.t("Перевести на английский", "Translate to English"), "Translate naturally into English. Output only the translation."},
                        {IosgramConfig.t("Перевести на русский", "Translate to Russian"), "Translate naturally into Russian. Output only the translation."},
                        {IosgramConfig.t("В стиле строчных букв (локально, 0 токенов)", "Lowercase (local, 0 tokens)"), "__LOCAL_LOWER__"}
                    };

                final LinearLayout card = new LinearLayout(context);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackground(Theme.createRoundRectDrawable(dp(14), cardColor()));
                content.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 12));

                for (int i = 0; i < presets.length; i++) {
                    final String instr = presets[i][1];
                    addRow(card, context, presets[i][0], i > 0, () -> {
                        dismiss();
                        runTransform(context, account, draft, replyContextText, instr, onApplyDraft);
                    });
                }

                // Append user's saved custom AI styles
                final ArrayList<IosgramAssistantConfig.CustomStyle> custom = IosgramAssistantConfig.getCustomStyles();
                if (!custom.isEmpty() && !draft.isEmpty()) {
                    content.addView(sectionTitle(context, IosgramConfig.t("Мои стили", "My styles")),
                        LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 18, 2, 18, 4));
                    final LinearLayout cCard = new LinearLayout(context);
                    cCard.setOrientation(LinearLayout.VERTICAL);
                    cCard.setBackground(Theme.createRoundRectDrawable(dp(14), cardColor()));
                    content.addView(cCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 14));
                    for (int i = 0; i < custom.size(); i++) {
                        final IosgramAssistantConfig.CustomStyle st = custom.get(i);
                        addRow(cCard, context, st.name, i > 0, () -> {
                            dismiss();
                            runTransform(context, account, draft, replyContextText, st.instruction + " Output only the rewritten text.", onApplyDraft);
                        });
                    }
                }
            }
        };
        sheet.show();
    }

    private static void addRow(LinearLayout parent, Context ctx, String title, boolean divider, Runnable onClick) {
        if (divider) {
            final android.view.View div = new android.view.View(ctx);
            div.setBackgroundColor(Theme.isCurrentThemeDark() ? 0x1FFFFFFF : 0x14000000);
            parent.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 16, 0, 0, 0));
        }
        final TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextSize(16);
        tv.setTextColor(Theme.isCurrentThemeDark() ? 0xFFFFFFFF : 0xFF111114);
        tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        tv.setPadding(dp(16), dp(13), dp(16), dp(13));
        tv.setBackground(Theme.getSelectorDrawable(false));
        tv.setOnClickListener(v -> onClick.run());
        parent.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private static void runTransform(Context context, int account, String draft, String replyContext,
                                     String instruction, Utilities.Callback<String> onApply) {
        if ("__LOCAL_LOWER__".equals(instruction)) {
            onApply.run(draft.toLowerCase(java.util.Locale.getDefault()));
            return;
        }
        if (!IosgramAssistantConfig.hasAnyAiConfigured()) {
            Toast.makeText(context, IosgramConfig.t("Настройте API-ключ в боте iOSgram.", "Configure an AI API key in the iOSgram bot."), Toast.LENGTH_LONG).show();
            return;
        }
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        AlertDialog progressDialog = null;
        try {
            final LinearLayout box = new LinearLayout(context);
            box.setOrientation(LinearLayout.HORIZONTAL);
            box.setGravity(Gravity.CENTER_VERTICAL);
            box.setPadding(dp(20), dp(18), dp(20), dp(8));
            box.addView(new ProgressBar(context), LayoutHelper.createLinear(28, 28, 0, 0, 14, 0));
            final TextView lbl = new TextView(context);
            lbl.setText(IosgramConfig.t("iOSgram обрабатывает...", "iOSgram is thinking..."));
            lbl.setTextSize(15);
            box.addView(lbl, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
            progressDialog = new AlertDialog.Builder(context)
                .setView(box)
                .setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), (d, w) -> cancelled.set(true))
                .setOnCancelListener(d -> cancelled.set(true))
                .create();
            progressDialog.show();
        } catch (Throwable ignore) {
            Toast.makeText(context, IosgramConfig.t("iOSgram обрабатывает...", "iOSgram is thinking..."), Toast.LENGTH_SHORT).show();
        }
        final AlertDialog dlgRef = progressDialog;
        final String prompt = TextUtils.isEmpty(draft)
            ? "Quoted message:\n" + replyContext + "\n\nTask: " + instruction
            : (TextUtils.isEmpty(replyContext) ? draft : ("Replying to: " + replyContext + "\n\nDraft:\n" + draft));
        IosgramAssistantLlm.completeAsyncWithSystem(account, instruction, null, -1L, prompt, null, cancelled, null, res -> AndroidUtilities.runOnUIThread(() -> {
            if (dlgRef != null) {
                try {
                    if (dlgRef.isShowing()) dlgRef.dismiss();
                } catch (Throwable ignore) {}
            }
            if (cancelled.get() || (res != null && res.cancelled)) return;
            if (res != null && res.ok && !TextUtils.isEmpty(res.text)) {
                onApply.run(IosgramAssistantMarkdown.sanitizeDots(res.text).trim());
            } else {
                Toast.makeText(context, res != null && !TextUtils.isEmpty(res.error)
                    ? res.error
                    : IosgramConfig.t("Ошибка запроса к ИИ", "AI request error"), Toast.LENGTH_LONG).show();
            }
        }));
    }
}
