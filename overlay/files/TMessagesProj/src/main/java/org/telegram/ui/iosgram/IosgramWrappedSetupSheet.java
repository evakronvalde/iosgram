package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Native configuration sheet for optional strictly-free ($0 / 0 RUB) LLM &amp; image search API keys,
 * privacy controls, chat exclusions, and pre-send anonymized JSON preview.
 */
public final class IosgramWrappedSetupSheet extends BottomSheet {

    private final int account;
    private final Runnable onSaved;
    private final boolean dark;

    private EditText etGemini, etZai, etOpenRouter, etSerpApi, etCfToken, etCfAccount, etGroq, etFlickr;
    private CheckBox cbAi, cbPhrases, cbChannels;
    private LinearLayout extraBox;
    private TextView extraToggle;

    public IosgramWrappedSetupSheet(Context context, int account, Runnable onSaved) {
        super(context, true);
        this.account = account;
        this.onSaved = onSaved;
        this.dark = Theme.isCurrentThemeDark();
        setBackgroundColor(dark ? 0xFF14181F : 0xFFF2F5FA);

        final ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        final LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(16), dp(20), dp(24));

        final TextView title = makeText(context, t("ИИ-итоги и приватность", "AI Wrapped & Privacy"), 22, true,
            dark ? 0xFFF8FAFC : 0xFF0F1E2C);
        root.addView(title, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));

        final TextView desc = makeText(context, t(
            "Только постоянные бесплатные тарифы (0 ₽, без привязки карт). Можно оставить все поля пустыми — тогда итоги соберутся полностью локально. При наличии нескольких ключей клиент сам переключается при лимитах. Ключи не попадают в бэкап настроек.",
            "Permanent free tiers only ($0, no credit cards). Leave all fields blank to generate Wrapped fully locally. With multiple keys, fallback happens automatically. Keys are excluded from settings backups."),
            13, false, dark ? 0xFFB0C0D0 : 0xFF52667A);
        root.addView(desc, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));

        // Privacy toggles
        root.addView(sectionHeader(context, t("ПРИВАТНОСТЬ И СОСТАВ СВОДКИ", "PRIVACY & SUMMARY")),
            LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
        cbAi = addCheck(context, root, t("Использовать бесплатную LLM (если добавлен ключ)", "Use free cloud LLM (when a key is set)"),
            IosgramWrappedSecrets.isAiEnabled());
        cbPhrases = addCheck(context, root, t("Включать частые фразы (≥4 повторов)", "Include recurring phrases (4+ times)"),
            IosgramWrappedSecrets.includePhrases());
        cbChannels = addCheck(context, root, t("Включать названия любимых каналов", "Include favorite channel titles"),
            IosgramWrappedSecrets.includeChannels());

        final int exclCnt = IosgramWrappedSecrets.getExcludedDialogs(account).size();
        addActionButton(context, root,
            t("Исключить отдельные чаты", "Exclude Specific Chats") + (exclCnt > 0 ? " (" + exclCnt + ")" : ""),
            false, this::openExcludeChatsDialog);
        addActionButton(context, root,
            t("Посмотреть JSON перед отправкой", "Preview Anonymized JSON"),
            false, this::openJsonPreviewDialog);

        // Primary free API keys
        root.addView(sectionHeader(context, t("БЕСПЛАТНЫЕ API-КЛЮЧИ (ОПЦИОНАЛЬНО)", "FREE API KEYS (OPTIONAL)")),
            LayoutHelper.createLinear(-1, -2, 0, 16, 0, 6));
        etGemini = addKeyField(context, root, "Google Gemini API (gemini-3.8-flash / 3.5-flash-lite)",
            IosgramWrappedSecrets.getGeminiKey(), "aistudio.google.com");
        etZai = addKeyField(context, root, "Z.AI Standard API (glm-4.7-flash · работает без VPN)",
            IosgramWrappedSecrets.getZaiKey(), "api.z.ai/api/paas/v4");
        etOpenRouter = addKeyField(context, root, "OpenRouter (:free модели · 50/день)",
            IosgramWrappedSecrets.getOpenRouterKey(), "openrouter.ai");
        etSerpApi = addKeyField(context, root, t("SerpApi Free (фото из Google Images / Pinterest · 250/мес)", "SerpApi Free (Google Images / Pinterest · 250/mo)"),
            IosgramWrappedSecrets.getSerpApiKey(), "serpapi.com");

        // Expandable extra free providers
        extraToggle = makeText(context, t("▾ Показать резервные провайдеры (Cloudflare, Groq, Flickr)", "▾ Show backup providers (Cloudflare, Groq, Flickr)"),
            13, true, dark ? 0xFF82C6FF : 0xFF1D6FA5);
        extraToggle.setPadding(0, dp(10), 0, dp(6));
        extraToggle.setOnClickListener(v -> {
            final boolean show = extraBox.getVisibility() != View.VISIBLE;
            extraBox.setVisibility(show ? View.VISIBLE : View.GONE);
            extraToggle.setText(show
                ? t("▴ Скрыть резервные провайдеры", "▴ Hide backup providers")
                : t("▾ Показать резервные провайдеры (Cloudflare, Groq, Flickr)", "▾ Show backup providers (Cloudflare, Groq, Flickr)"));
        });
        root.addView(extraToggle, LayoutHelper.createLinear(-1, -2));

        extraBox = new LinearLayout(context);
        extraBox.setOrientation(LinearLayout.VERTICAL);
        extraBox.setVisibility(View.GONE);
        etCfToken = addKeyField(context, extraBox, "Cloudflare Workers AI Token (10 000 нейронов/день)",
            IosgramWrappedSecrets.getCloudflareToken(), "dash.cloudflare.com");
        etCfAccount = addKeyField(context, extraBox, "Cloudflare Account ID",
            IosgramWrappedSecrets.getCloudflareAccountId(), "32-char hex id");
        etGroq = addKeyField(context, extraBox, "Groq API (openai/gpt-oss-120b · пакетный режим)",
            IosgramWrappedSecrets.getGroqKey(), "console.groq.com");
        etFlickr = addKeyField(context, extraBox, t("Flickr API (некоммерческий ключ для архивных фото)", "Flickr API (free non-commercial photo key)"),
            IosgramWrappedSecrets.getFlickrKey(), "flickr.com/services/api");
        root.addView(extraBox, LayoutHelper.createLinear(-1, -2));

        // Quota status
        final String qLine = t("Запросов сегодня: ", "Requests today: ")
            + IosgramWrappedSecrets.getDailyRequestsUsed() + " / " + IosgramWrappedCore.MAX_REQS_PER_DAY
            + "   ·   Cloudflare: " + IosgramWrappedSecrets.getCloudflareNeuronsUsed() + " / " + IosgramWrappedCore.CF_NEURON_SOFT_CAP;
        final TextView qTv = makeText(context, qLine, 12, false, dark ? 0xFF98ADC0 : 0xFF667C91);
        root.addView(qTv, LayoutHelper.createLinear(-1, -2, 0, 12, 0, 8));

        addActionButton(context, root, t("Сбросить паузы и заморозки лимитов", "Reset Rate-Limit Cooldowns"), false, () -> {
            IosgramWrappedSecrets.clearAllCooldowns();
            Toast.makeText(context, t("Лимиты сброшены", "Cooldowns reset"), Toast.LENGTH_SHORT).show();
        });

        addActionButton(context, root, t("Сохранить", "Save"), true, () -> {
            IosgramWrappedSecrets.setAiEnabled(cbAi.isChecked());
            IosgramWrappedSecrets.setIncludePhrases(cbPhrases.isChecked());
            IosgramWrappedSecrets.setIncludeChannels(cbChannels.isChecked());
            IosgramWrappedSecrets.setGeminiKey(etGemini.getText().toString());
            IosgramWrappedSecrets.setZaiKey(etZai.getText().toString());
            IosgramWrappedSecrets.setOpenRouterKey(etOpenRouter.getText().toString());
            IosgramWrappedSecrets.setSerpApiKey(etSerpApi.getText().toString());
            IosgramWrappedSecrets.setCloudflareToken(etCfToken.getText().toString());
            IosgramWrappedSecrets.setCloudflareAccountId(etCfAccount.getText().toString());
            IosgramWrappedSecrets.setGroqKey(etGroq.getText().toString());
            IosgramWrappedSecrets.setFlickrKey(etFlickr.getText().toString());
            Toast.makeText(context, t("Настройки сохранены", "Settings saved"), Toast.LENGTH_SHORT).show();
            if (this.onSaved != null) this.onSaved.run();
            dismiss();
        });

        scroll.addView(root, LayoutHelper.createScroll(-1, -2, Gravity.TOP));
        setCustomView(scroll);
    }

    private void openExcludeChatsDialog() {
        Utilities.globalQueue.postRunnable(() -> {
            final int yr = IosgramWrappedSheet.defaultWrappedYear();
            final IosgramWrappedStore.PeriodStats st = IosgramWrappedStore.getInstance(account).loadYear(yr);
            final List<IosgramWrappedStore.PeerAgg> all = new ArrayList<>();
            if (st != null) {
                all.addAll(st.topPeople);
                all.addAll(st.topGroups);
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (all.isEmpty()) {
                    Toast.makeText(getContext(), t("Сначала соберите статистику за год", "Collect yearly stats first"), Toast.LENGTH_SHORT).show();
                    return;
                }
                final Set<Long> excl = new HashSet<>(IosgramWrappedSecrets.getExcludedDialogs(account));
                final int n = Math.min(30, all.size());
                final String[] names = new String[n];
                final boolean[] checked = new boolean[n];
                final long[] ids = new long[n];
                for (int i = 0; i < n; i++) {
                    final IosgramWrappedStore.PeerAgg p = all.get(i);
                    ids[i] = p.dialogId;
                    names[i] = p.name + " (" + p.sentCount + ")";
                    checked[i] = excl.contains(p.dialogId);
                }
                final AlertDialog.Builder b = new AlertDialog.Builder(getContext());
                b.setTitle(t("Исключить из Итогов", "Exclude from Wrapped"));
                final ScrollView sv = new ScrollView(getContext());
                final LinearLayout box = new LinearLayout(getContext());
                box.setOrientation(LinearLayout.VERTICAL);
                box.setPadding(dp(20), dp(8), dp(20), dp(8));
                for (int i = 0; i < n; i++) {
                    final int idx = i;
                    final CheckBox cb = new CheckBox(getContext());
                    cb.setText(names[i]);
                    cb.setChecked(checked[i]);
                    cb.setOnCheckedChangeListener((btn, isCh) -> {
                        if (isCh) excl.add(ids[idx]); else excl.remove(ids[idx]);
                    });
                    box.addView(cb);
                }
                sv.addView(box);
                b.setView(sv);
                b.setPositiveButton(t("Готово", "Done"), (d, w) -> {
                    IosgramWrappedSecrets.setExcludedDialogs(account, excl);
                    IosgramWrappedV3Store.getInstance(account).deleteAiOnly(0);
                    Toast.makeText(getContext(), t("Исключения сохранены — пересоберите год для применения", "Exclusions saved — rebuild year to apply"), Toast.LENGTH_SHORT).show();
                });
                b.setNegativeButton(t("Отмена", "Cancel"), null);
                b.show();
            });
        });
    }

    private void openJsonPreviewDialog() {
        Utilities.globalQueue.postRunnable(() -> {
            final int yr = IosgramWrappedSheet.defaultWrappedYear();
            final IosgramWrappedStore.PeriodStats st = IosgramWrappedStore.getInstance(account).loadYear(yr);
            final IosgramWrappedCore.SummaryInput in = IosgramWrappedV3Store.getInstance(account).buildSummaryInput(yr, st);
            in.includePhrases = cbPhrases.isChecked();
            in.includeChannels = cbChannels.isChecked();
            final IosgramWrappedCore.WrappedSummaryV1 sum = IosgramWrappedCore.SummaryBuilder.build(in);
            final String header = t("Примерно токенов: ~", "Estimated tokens: ~") + sum.estimatedTokens
                + "   ·   " + t("Имена заменены на p1..p5", "Names replaced with p1..p5") + "\n\n";
            final String preview = header + sum.prettyJson;
            AndroidUtilities.runOnUIThread(() -> {
                final AlertDialog.Builder b = new AlertDialog.Builder(getContext());
                b.setTitle(t("Анонимная сводка JSON", "Anonymized Summary JSON"));
                final ScrollView sv = new ScrollView(getContext());
                final TextView tv = new TextView(getContext());
                tv.setPadding(dp(18), dp(10), dp(18), dp(10));
                tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
                tv.setTypeface(IosFonts.typefaceMonospace());
                tv.setTextColor(dark ? 0xFFD4E0EC : 0xFF1A2836);
                tv.setTextIsSelectable(true);
                tv.setText(preview);
                sv.addView(tv);
                b.setView(sv);
                b.setPositiveButton(t("Закрыть", "Close"), null);
                b.show();
            });
        });
    }

    private TextView sectionHeader(Context ctx, String text) {
        final TextView tv = makeText(ctx, text, 11, true, dark ? 0xFF8CA0B5 : 0xFF667C91);
        tv.setLetterSpacing(0.06f);
        return tv;
    }

    private CheckBox addCheck(Context ctx, LinearLayout parent, String label, boolean checked) {
        final CheckBox cb = new CheckBox(ctx);
        cb.setText(label);
        cb.setChecked(checked);
        cb.setTextColor(dark ? 0xFFEAF2FA : 0xFF0F1E2C);
        cb.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        cb.setTypeface(IosFonts.regular());
        parent.addView(cb, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 2));
        return cb;
    }

    private EditText addKeyField(Context ctx, LinearLayout parent, String label, String value, String hint) {
        final TextView lbl = makeText(ctx, label, 12, true, dark ? 0xFFD4E0EC : 0xFF3A5065);
        parent.addView(lbl, LayoutHelper.createLinear(-1, -2, 0, 10, 0, 4));
        final EditText et = new EditText(ctx);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        et.setText(value);
        et.setHint(hint);
        et.setHintTextColor(dark ? 0xFF667C91 : 0xFF98ADC0);
        et.setTextColor(dark ? 0xFFF8FAFC : 0xFF0F1E2C);
        et.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        et.setTypeface(IosFonts.typefaceMonospace());
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(dark ? 0xFF1E2631 : 0xFFFFFFFF);
        bg.setStroke(Math.max(1, dp(0.75f)), dark ? 0x2EFFFFFF : 0x220F1E2C);
        et.setBackground(bg);
        parent.addView(et, LayoutHelper.createLinear(-1, 42));
        return et;
    }

    private void addActionButton(Context ctx, LinearLayout parent, String label, boolean primary, Runnable onClick) {
        final TextView btn = new TextView(ctx);
        btn.setText(label);
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        btn.setTypeface(IosFonts.semibold());
        btn.setTextColor(primary ? 0xFF101A24 : (dark ? 0xFFEAF2FA : 0xFF0F1E2C));
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(primary ? 0xFFF3CA7E : (dark ? 0xFF232C38 : 0xFFE2E8F0));
        btn.setBackground(bg);
        btn.setOnClickListener(v -> onClick.run());
        parent.addView(btn, LayoutHelper.createLinear(-1, 44, 0, 8, 0, 0));
    }

    private static TextView makeText(Context ctx, String text, int sizeDp, boolean bold, int color) {
        final TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp);
        tv.setTypeface(bold ? IosFonts.semibold() : IosFonts.regular());
        tv.setTextColor(color);
        return tv;
    }
}
