package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

/** Explicit one-time personal Worker setup; Zero Setup local Atlas never depends on this screen. */
public final class IosgramWrappedAtlasSettingsActivity extends BaseFragment {
    private EditText urlField, tokenField;
    private TextView status;

    private boolean ru() { return IosgramConfig.isRussian(); }
    private String t(String ru, String en) { return ru() ? ru : en; }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(org.telegram.messenger.R.drawable.ic_ab_back);
        actionBar.setTitle(t("AI Worker и приватность", "AI Worker & privacy"));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        FrameLayout root = new FrameLayout(context); root.setBackgroundColor(0xFF07111F);
        ScrollView scroll = new ScrollView(context); scroll.setFillViewport(true);
        LinearLayout column = new LinearLayout(context); column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), dp(18), dp(20), dp(36));
        scroll.addView(column, new ScrollView.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        root.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        addText(column, t("Необязательное творческое переосмысление", "Optional creative reinterpretation"), 24, IosFonts.Weight.BOLD, Color.WHITE, 10);
        addText(column, t("Локальные числа, темы, Duet, обложки, PNG и Musical Reel работают сразу. Personal BYOW добавляет только названия сцен, связи похожих хобби и визуальные концепты. Модель не получает доступ к Telegram и не считает факты.",
            "Local facts, topics, Duet, covers, PNG and Musical Reel work immediately. Personal BYOW adds only scene titles, related-hobby links and visual concepts. The model cannot access Telegram or calculate facts."), 15, IosFonts.Weight.REGULAR, 0xCCFFFFFF, 22);

        addText(column, t("Личный Cloudflare Worker", "Your Cloudflare Worker"), 18, IosFonts.Weight.SEMIBOLD, Color.WHITE, 8);
        addText(column, t("Разверни `wrapped-worker` в своём аккаунте Cloudflare, задай WRAPPED_API_TOKEN и включи Workers AI для @cf/zai-org/glm-4.7-flash. URL и Bearer сохраняются только на этом устройстве; Bearer защищён Android Keystore AES‑256‑GCM.",
            "Deploy `wrapped-worker` in your Cloudflare account, set WRAPPED_API_TOKEN and enable Workers AI for @cf/zai-org/glm-4.7-flash. URL and Bearer stay on this device; Bearer is protected by Android Keystore AES‑256‑GCM."), 14, IosFonts.Weight.REGULAR, 0xB8FFFFFF, 14);

        urlField = field(context, t("https://your-worker.workers.dev", "https://your-worker.workers.dev"), false);
        urlField.setText(IosgramWrappedAi.workerUrl(currentAccount));
        column.addView(urlField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52, 0, 0, 0, 10));
        tokenField = field(context, IosgramWrappedAi.hasToken(currentAccount)
            ? t("Токен уже сохранён • введи новый только для замены", "Token saved • enter a new one only to replace it")
            : t("WRAPPED_API_TOKEN (минимум 16 символов)", "WRAPPED_API_TOKEN (at least 16 characters)"), true);
        column.addView(tokenField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52, 0, 0, 0, 14));

        LinearLayout buttons = new LinearLayout(context); buttons.setOrientation(LinearLayout.HORIZONTAL);
        TextView save = button(context, t("Сохранить", "Save"), true);
        save.setOnClickListener(v -> save());
        buttons.addView(save, LayoutHelper.createLinear(0, 48, 1f, 0, 0, 5, 0));
        TextView health = button(context, t("Проверить /health", "Check /health"), false);
        health.setOnClickListener(v -> checkHealth(health));
        buttons.addView(health, LayoutHelper.createLinear(0, 48, 1f, 5, 0, 0, 0));
        column.addView(buttons, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));
        if (IosgramWrappedAi.isConfigured(currentAccount)) {
            TextView disconnect = button(context, t("Отключить AI и удалить токен", "Disconnect AI and erase token"), false);
            disconnect.setOnClickListener(v -> {
                IosgramWrappedAi.disconnect(currentAccount); tokenField.setText(""); urlField.setText("");
                status.setText(t("AI отключён. SQLite-кэш останется локальным до очистки данных Wrapped.", "AI is disconnected. Local SQLite cache stays until Wrapped data is cleared."));
            });
            column.addView(disconnect, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 10, 0, 0));
        }
        status = addText(column, "", 14, IosFonts.Weight.MEDIUM, 0xFFAEEBFF, 18);

        final int policyYear = IosgramWrappedStore.currentYear();
        addText(column, t("Часовой пояс истории", "History timezone"), 18, IosFonts.Weight.SEMIBOLD, Color.WHITE, 8);
        addText(column, t(
            IosgramWrappedStore.getInstance(currentAccount).timeZonePolicySummary(policyYear)
                + ". Один IANA-пояс фиксируется для всей шкалы аккаунта, поэтому границы разных лет не пересекаются после переезда. Поездка и обычный resync не переставляют прошлые дни, часы и streak. UTC timestamp и offset момента хранятся в facts; playback остаётся в дне фактического прослушивания.",
            IosgramWrappedStore.getInstance(currentAccount).timeZonePolicySummary(policyYear)
                + ". One IANA zone locks the account's entire timeline so year boundaries cannot overlap after travel. Travel and year resyncs never move historical days, hours or streaks. Facts retain UTC timestamp and event offset; playback stays on its actual observation day."),
            14, IosFonts.Weight.REGULAR, 0xCCFFFFFF, 18);

        addText(column, t("Что уходит в digest", "What the digest contains"), 18, IosFonts.Weight.SEMIBOLD, Color.WHITE, 8);
        addText(column, t("До 24 КиБ allowlist-агрегатов: округлённые объёмы, топ-артисты, безопасные словарные темы/фразы и, при явном opt-in, ограниченный двусторонний результат. Никаких raw-переписок, имён собеседников, ID чатов, username, телефонов, ссылок, location, IP, цитат sensitive-тем или личных медиа. Worker отвечает строго по JSON Schema, ответ проверяется повторно на устройстве.",
            "Up to 24 KiB of allowlisted aggregates: rounded volumes, top artists, safe dictionary topics/phrases and, only after explicit opt-in, a bounded two-sided result. No raw chats, peer names, chat IDs, usernames, phone numbers, links, location, IP, sensitive quotes or personal media. The Worker answers against strict JSON Schema and the device validates it again."), 14, IosFonts.Weight.REGULAR, 0xCCFFFFFF, 18);

        addText(column, t("Free-режим без скрытого платного failover", "Free mode without hidden paid failover"), 18, IosFonts.Weight.SEMIBOLD, Color.WHITE, 8);
        addText(column, t("Workers AI Free включает до 10 000 Neurons в сутки на аккаунт Cloudflare; при исчерпании API возвращает 429 до reset следующего дня. Worker мягко ограничивает себя до 30 вызовов / 8 000 оценочных Neurons в сутки, клиент допускает до 6 творческих вариантов и повторно использует SQLite-кэш. Лимит Cloudflare общий для всех моделей аккаунта. При 429 или офлайне колода не ломается и плата не включается.",
            "Workers AI Free includes up to 10,000 Neurons/day per Cloudflare account; exhaustion returns HTTP 429 until the next daily reset. The Worker softly budgets 30 calls / 8,000 estimated Neurons per day, the client allows up to 6 creative variants and reuses SQLite cache. Cloudflare's quota is shared across all account models. A 429 or offline response keeps the local deck intact and never enables billing."), 14, IosFonts.Weight.REGULAR, 0xCCFFFFFF, 18);

        addText(column, t("Логи и регион обработки", "Logging and processing region"), 18, IosFonts.Weight.SEMIBOLD, Color.WHITE, 8);
        addText(column, t("Workers AI использует Zero Data Retention для входов/выходов модели и обрабатывает запросы в глобальной сети Cloudflare; это не российская резидентность данных. AI Gateway prompt logging и stateful логи в конфигурации отключены. Включай AI только если такой трансграничный маршрут допустим для твоих обезличенных агрегатов. Локальный Atlas этот маршрут не использует.",
            "Workers AI uses Zero Data Retention for model inputs/outputs and processes requests across Cloudflare's global network; this is not Russian data residency. AI Gateway prompt/stateful logging is disabled in the Worker config. Enable AI only if that cross-border route is acceptable for your anonymized aggregates. The local Atlas never uses it."), 14, IosFonts.Weight.REGULAR, 0xCCFFFFFF, 0);
        fragmentView = root;
        return fragmentView;
    }

    private void save() {
        String url = urlField.getText().toString().trim();
        String token = tokenField.getText().toString().trim();
        boolean ok;
        if (TextUtils.isEmpty(token) && IosgramWrappedAi.hasToken(currentAccount)) ok = IosgramWrappedAi.updateWorkerUrl(currentAccount, url);
        else ok = IosgramWrappedAi.configure(currentAccount, url, token);
        if (!ok) {
            status.setText(t("Проверь HTTPS URL и токен. Keystore должен быть доступен; ничего не сохранено в открытом виде.", "Check the HTTPS URL and token. Android Keystore must be available; nothing is stored in plaintext."));
            tokenField.setText(""); return;
        }
        tokenField.setText(""); tokenField.setHint(t("Токен сохранён • введи новый только для замены", "Token saved • enter a new one only to replace it"));
        status.setText(t("Подключение сохранено. Проверь /health и вернись в атлас.", "Connection saved. Check /health and return to your Atlas."));
    }

    private void checkHealth(TextView button) {
        save();
        if (!IosgramWrappedAi.isConfigured(currentAccount)) return;
        button.setEnabled(false); status.setText(t("Проверяем Worker…", "Checking Worker…"));
        IosgramWrappedAi.healthAsync(currentAccount, (ok, code) -> {
            if (getParentActivity() == null) return;
            button.setEnabled(true);
            if (ok) status.setText(t("Готово: GLM‑4.7‑Flash Free eligible. Вернись назад — AI-сцены появятся автоматически.", "Ready: GLM‑4.7‑Flash is Free eligible. Go back; AI scenes will arrive automatically."));
            else if ("http_401".equals(code) || "http_403".equals(code)) status.setText(t("Worker доступен, но отклонил WRAPPED_API_TOKEN.", "Worker responded, but rejected WRAPPED_API_TOKEN."));
            else if ("http_429".equals(code)) status.setText(t("Суточная квота исчерпана. Локальный Atlas продолжает работать бесплатно.", "Daily quota exhausted. Local Atlas keeps working at no cost."));
            else status.setText(t("Worker пока недоступен: ", "Worker unavailable: ") + code + t(". Локальная колода не затронута.", ". Your local deck is unaffected."));
        });
    }

    private EditText field(Context context, String hint, boolean password) {
        EditText field = new EditText(context); field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15); field.setTextColor(Color.WHITE);
        field.setHintTextColor(0x80FFFFFF); field.setHint(hint); field.setSingleLine(true); field.setPadding(dp(14), 0, dp(14), 0);
        field.setInputType(password ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
            : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        GradientDrawable bg = new GradientDrawable(); bg.setColor(0x16FFFFFF); bg.setCornerRadius(dp(14)); bg.setStroke(dp(1), 0x30FFFFFF);
        field.setBackground(bg);
        return field;
    }

    private TextView addText(LinearLayout column, String text, float sp, IosFonts.Weight weight, int color, int bottom) {
        TextView view = new TextView(column.getContext()); view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTypeface(IosFonts.system(sp, weight)); view.setTextColor(color); view.setText(text); view.setLineSpacing(dp(3), 1f);
        column.addView(view, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, bottom));
        return view;
    }

    private TextView button(Context context, String text, boolean accent) {
        TextView view = new TextView(context); view.setText(text); view.setTextColor(Color.WHITE);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14); view.setTypeface(IosFonts.system(14, IosFonts.Weight.SEMIBOLD));
        view.setGravity(Gravity.CENTER); view.setPadding(dp(10), 0, dp(10), 0);
        GradientDrawable bg = new GradientDrawable(); bg.setColor(accent ? 0xD67863E8 : 0x24FFFFFF); bg.setCornerRadius(dp(16)); bg.setStroke(dp(1), 0x30FFFFFF);
        if (Build.VERSION.SDK_INT >= 21) view.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x30FFFFFF), bg, null));
        else view.setBackground(bg);
        return view;
    }

    private int dp(float value) { return AndroidUtilities.dp(value); }
}
