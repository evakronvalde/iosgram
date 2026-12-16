package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.Switch;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosGlass;
import org.telegram.ui.ios.IosLiquidPillDrawable;
import org.telegram.ui.ios.IosMetrics;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Native Telegram-iOS 13.5 / iOSgram settings surface for Wrapped AI &amp; privacy.
 *
 * <ul>
 *   <li>{@link SettingsFragment} extends {@link UniversalFragment} — pushed straight onto the
 *       Settings stack from {@link IosgramFeaturesActivity}, identical to
 *       {@link IosgramMusicSourcesActivity} and {@link IosgramStatsStorageActivity}.</li>
 *   <li>{@link IosgramWrappedSetupSheet} extends {@link BottomSheet} — presented over
 *       {@link IosgramWrappedSheet} without dismissing the user's open story, using the exact
 *       same {@link Theme} keys, {@link IosgramAccent}, {@link IosMetrics} radii/insets,
 *       native {@link Switch} toggles, and {@link EditTextBoldCursor} dialogs.</li>
 * </ul>
 */
public final class IosgramWrappedSetupSheet extends BottomSheet {

    private static final int ID_AI_ENABLED = 1;
    private static final int ID_INCLUDE_PHRASES = 2;
    private static final int ID_INCLUDE_CHANNELS = 3;
    private static final int ID_INCLUDE_CHAT_SAMPLES = 10;
    private static final int ID_INCLUDE_OWN_CHANNEL = 11;
    private static final int ID_GENDER_OVERRIDE = 12;
    private static final int ID_EXCLUDE_CHATS = 4;
    private static final int ID_PREVIEW_JSON = 5;
    private static final int ID_TOGGLE_BACKUP = 6;
    private static final int ID_QUOTA_REQ = 7;
    private static final int ID_QUOTA_CF = 8;
    private static final int ID_RESET_COOLDOWNS = 9;
    private static final int ID_KEY_BASE = 100;

    private static final class KeySpec {
        final String titleRu;
        final String titleEn;
        final String descRu;
        final String descEn;
        final String hint;
        final int iconRes;
        final boolean backup;
        final boolean isLlm;
        final Utilities.Callback0Return<String> getter;
        final Utilities.Callback<String> setter;

        KeySpec(String titleRu, String titleEn, String descRu, String descEn, String hint,
                int iconRes, boolean backup, boolean isLlm,
                Utilities.Callback0Return<String> getter, Utilities.Callback<String> setter) {
            this.titleRu = titleRu;
            this.titleEn = titleEn;
            this.descRu = descRu;
            this.descEn = descEn;
            this.hint = hint;
            this.iconRes = iconRes;
            this.backup = backup;
            this.isLlm = isLlm;
            this.getter = getter;
            this.setter = setter;
        }

        String title() { return t(titleRu, titleEn); }
        String desc() { return t(descRu, descEn); }
    }

    private static KeySpec[] keySpecs() {
        return new KeySpec[]{
            new KeySpec(
                "Google Gemini", "Google Gemini",
                "Бесплатный тариф Google AI Studio (aistudio.google.com, без карты). Текст: gemini-3.8-flash и 3.5-flash-lite. Если на вашем проекте доступна gemini-2.5-flash-lite, этот же ключ автоматически ищет картинки через бесплатный Google Search (генерация Imagen/Nano Banana у Google только платная).",
                "Free tier from Google AI Studio (aistudio.google.com, no card). Text: gemini-3.8-flash / 3.5-flash-lite. If gemini-2.5-flash-lite is available on your project, the same key also searches images via free Google Search grounding.",
                "AIza...", R.drawable.ios_item_list_icons_key, false, true,
                IosgramWrappedSecrets::getGeminiKey, IosgramWrappedSecrets::setGeminiKey),
            new KeySpec(
                "Z.AI Standard", "Z.AI Standard",
                "Постоянный бесплатный план Standard на z.ai (модель GLM-4.7-Flash, 0 ₽, обычно работает без VPN). Внимание: Coding Plan здесь не подходит.",
                "Permanent free Standard tier at z.ai (GLM-4.7-Flash, free, no Coding Plan).",
                "zai key", R.drawable.ios_item_list_icons_key, false, true,
                IosgramWrappedSecrets::getZaiKey, IosgramWrappedSecrets::setZaiKey),
            new KeySpec(
                "OpenRouter", "OpenRouter",
                "Только модели из белого списка с суффиксом :free на openrouter.ai. Платные модели заблокированы на уровне клиента.",
                "Allowlisted :free models only at openrouter.ai. Paid models are blocked client-side.",
                "sk-or-v1-...", R.drawable.ios_item_list_icons_key, false, true,
                IosgramWrappedSecrets::getOpenRouterKey, IosgramWrappedSecrets::setOpenRouterKey),
            new KeySpec(
                "Tavily Search", "Tavily Search",
                "Бесплатный веб-поиск картинок (1 000 запросов/мес на app.tavily.com, регистрация по email / GitHub / Google — без SMS и карты). Без ключа уже работают Openverse, Wikipedia, Art Institute of Chicago, Wikimedia и iTunes.",
                "Free web image search (1,000 searches/month at app.tavily.com, email/GitHub/Google signup — no phone or card). Without a key, Openverse, Wikipedia, Art Institute of Chicago, Wikimedia, and iTunes work automatically.",
                "tvly-...", R.drawable.ios_item_list_icons_photo, false, false,
                IosgramWrappedSecrets::getTavilyKey, IosgramWrappedSecrets::setTavilyKey),
            new KeySpec(
                "Cloudflare Token", "Cloudflare Token",
                "Резервный провайдер Workers AI (10 000 бесплатных нейронов/день). Также умеет генерировать запасные фото через FLUX.1-schnell (~45 нейронов/фото), если реальных картинок не нашлось.",
                "Backup Workers AI provider (10,000 free neurons/day). Also powers last-resort FLUX.1-schnell fallback imagery (~45 neurons/image) when no real photo is found.",
                "cf api token", R.drawable.ios_item_list_icons_key, true, true,
                IosgramWrappedSecrets::getCloudflareToken, IosgramWrappedSecrets::setCloudflareToken),
            new KeySpec(
                "Cloudflare Account ID", "Cloudflare Account ID",
                "32-символьный идентификатор аккаунта из панели Cloudflare Workers AI.",
                "32-character Account ID from your Cloudflare Workers AI dashboard.",
                "account id", R.drawable.ios_item_list_icons_key, true, false,
                IosgramWrappedSecrets::getCloudflareAccountId, IosgramWrappedSecrets::setCloudflareAccountId),
            new KeySpec(
                "Groq API", "Groq API",
                "Резервный быстрый LLM-провайдер (бесплатный тариф console.groq.com, Llama 3.3 / Qwen 3).",
                "Backup fast LLM provider (free tier at console.groq.com, Llama 3.3 / Qwen 3).",
                "gsk_...", R.drawable.ios_item_list_icons_key, true, true,
                IosgramWrappedSecrets::getGroqKey, IosgramWrappedSecrets::setGroqKey),
            new KeySpec(
                "Unsplash API", "Unsplash API",
                "Бесплатный поиск живых фотографий в высоком качестве (50 запросов/час в Demo-режиме на unsplash.com/developers, регистрация по email — без SMS и карты). Укажите Access Key.",
                "Free high-resolution photography search (50 req/hr Demo tier at unsplash.com/developers, email signup — no phone or card). Enter your Access Key.",
                "unsplash access key", R.drawable.ios_item_list_icons_photo, true, false,
                IosgramWrappedSecrets::getUnsplashKey, IosgramWrappedSecrets::setUnsplashKey),
        };
    }

    private static final KeySpec[] SPECS = keySpecs();

    // ---- Shared dialogs & theme helpers -------------------------------------------------------

    private static boolean hasValue(KeySpec spec) {
        final String v = spec.getter.run();
        return v != null && !v.trim().isEmpty();
    }

    private static String statusLabel(KeySpec spec) {
        if (!hasValue(spec)) {
            return t("не задан", "not set");
        }
        return t("добавлен", "added");
    }

    private static int sheetBackgroundColor(Theme.ResourcesProvider rp) {
        final int gray = Theme.getColor(Theme.key_windowBackgroundGray, rp);
        final int white = Theme.getColor(Theme.key_windowBackgroundWhite, rp);
        if (gray != white) return gray;
        final boolean dark = Theme.isCurrentThemeDark();
        return ColorUtils.blendARGB(gray, dark ? 0xFF000000 : 0xFFF2F2F7, 0.45f);
    }

    private static void openKeyEditDialog(Context ctx, BaseFragment hostFragment, Theme.ResourcesProvider rp,
                                          int account, KeySpec spec, Runnable onChanged) {
        if (ctx == null) return;
        final String existing = spec.getter.run();
        final EditTextBoldCursor edit = new EditTextBoldCursor(ctx);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        edit.setHint(spec.hint);
        edit.setSingleLine(true);
        edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        edit.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        edit.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, rp));
        edit.setCursorColor(IosgramAccent.current());
        edit.setCursorWidth(1.5f);
        if (!TextUtils.isEmpty(existing)) {
            edit.setText(existing);
            edit.setSelection(existing.length());
        }

        final FrameLayout wrap = new FrameLayout(ctx);
        wrap.setPadding(dp(22), dp(10), dp(22), dp(4));
        wrap.addView(edit, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final AlertDialog.Builder b = new AlertDialog.Builder(ctx, rp)
            .setTitle(spec.title())
            .setMessage(spec.desc())
            .setView(wrap)
            .setPositiveButton(LocaleController.getString(R.string.Save), (d, w) -> {
                final String val = edit.getText() != null ? edit.getText().toString().trim() : "";
                spec.setter.run(val);
                IosgramWrappedImageResolver.resetSessionFlags();
                IosgramWrappedV3Store.getInstance(account).deleteAiOnly(0);
                if (onChanged != null) onChanged.run();
                if (hostFragment != null) {
                    BulletinFactory.of(hostFragment).createSimpleBulletin(
                        R.raw.contact_check,
                        TextUtils.isEmpty(val)
                            ? t("Ключ удалён: ", "Key removed: ") + spec.title()
                            : t("Сохранено: ", "Saved: ") + spec.title()
                    ).show();
                }
            })
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null);

        if (!TextUtils.isEmpty(existing)) {
            b.setNeutralButton(t("Удалить", "Clear"), (d, w) -> {
                spec.setter.run("");
                IosgramWrappedV3Store.getInstance(account).deleteAiOnly(0);
                if (onChanged != null) onChanged.run();
                if (hostFragment != null) {
                    BulletinFactory.of(hostFragment).createSimpleBulletin(
                        R.raw.ic_delete,
                        t("Ключ удалён: ", "Key removed: ") + spec.title()
                    ).show();
                }
            });
        }
        final AlertDialog dlg = b.create();
        if (hostFragment != null) {
            hostFragment.showDialog(dlg);
        } else {
            dlg.show();
        }
    }

    private static String genderLabel(String code) {
        if ("f".equals(code)) return t("Женский", "Feminine");
        if ("m".equals(code)) return t("Мужской", "Masculine");
        if ("n".equals(code)) return t("Нейтральный", "Neutral");
        return t("Авто", "Auto");
    }

    private static void openGenderPickerDialog(Context ctx, Theme.ResourcesProvider rp, int account, Runnable onChanged) {
        final String[] codes = new String[]{"auto", "f", "m", "n"};
        final CharSequence[] labels = new CharSequence[]{
            t("Авто (по сообщениям)", "Auto (from messages)"),
            t("Женский (играла, слушала)", "Feminine"),
            t("Мужской (играл, слушал)", "Masculine"),
            t("Нейтральный", "Neutral")
        };
        new AlertDialog.Builder(ctx, rp)
            .setTitle(t("Грамматический род", "Grammatical Gender"))
            .setItems(labels, (d, which) -> {
                if (which >= 0 && which < codes.length) {
                    IosgramWrappedSecrets.setGenderOverride(codes[which]);
                    IosgramWrappedV3Store.getInstance(account).deleteAiOnly(0);
                    if (onChanged != null) onChanged.run();
                }
            })
            .show();
    }

    private static void openExcludeChatsDialog(Context ctx, BaseFragment hostFragment, Theme.ResourcesProvider rp,
                                               int account, Runnable onChanged, Utilities.Callback<String> notify) {
        if (ctx == null) return;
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
                    if (notify != null) notify.run(t("Сначала соберите статистику за год", "Collect yearly stats first"));
                    return;
                }
                final Set<Long> excl = new HashSet<>(IosgramWrappedSecrets.getExcludedDialogs(account));
                final int n = Math.min(30, all.size());
                final int textC = Theme.getColor(Theme.key_dialogTextBlack, rp);
                final int subC = Theme.getColor(Theme.key_dialogTextGray3, rp);
                final int divC = Theme.getColor(Theme.key_divider, rp);
                final boolean dark = Theme.isCurrentThemeDark();

                final ScrollView sv = new ScrollView(ctx);
                final LinearLayout box = new LinearLayout(ctx);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setPadding(0, dp(4), 0, dp(4));

                for (int i = 0; i < n; i++) {
                    final IosgramWrappedStore.PeerAgg p = all.get(i);
                    final long dialogId = p.dialogId;
                    if (i > 0) {
                        final View div = new View(ctx);
                        div.setBackgroundColor(divC);
                        box.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 22, 0, 22, 0));
                    }
                    final LinearLayout row = new LinearLayout(ctx);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(22), dp(10), dp(22), dp(10));
                    row.setBackground(Theme.createSelectorDrawable(dark ? 0x14FFFFFF : 0x0F000000, Theme.RIPPLE_MASK_ALL));

                    final LinearLayout col = new LinearLayout(ctx);
                    col.setOrientation(LinearLayout.VERTICAL);
                    final TextView nameTv = new TextView(ctx);
                    nameTv.setText(p.name);
                    nameTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                    nameTv.setTypeface(IosFonts.regular());
                    nameTv.setTextColor(textC);
                    nameTv.setSingleLine(true);
                    nameTv.setEllipsize(TextUtils.TruncateAt.END);
                    col.addView(nameTv);

                    final TextView cntTv = new TextView(ctx);
                    cntTv.setText(p.sentCount + t(" сообщ.", " msgs"));
                    cntTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                    cntTv.setTextColor(subC);
                    col.addView(cntTv);
                    row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

                    final Switch sw = new Switch(ctx, rp);
                    sw.setChecked(excl.contains(dialogId), false);
                    sw.setClickable(false);
                    row.addView(sw, LayoutHelper.createLinear(63, 28, Gravity.CENTER_VERTICAL));

                    row.setOnClickListener(v -> {
                        final boolean next = !sw.isChecked();
                        sw.setChecked(next, true);
                        if (next) excl.add(dialogId); else excl.remove(dialogId);
                    });
                    box.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                }
                sv.addView(box);

                final AlertDialog dlg = new AlertDialog.Builder(ctx, rp)
                    .setTitle(t("Исключить из Итогов", "Exclude from Wrapped"))
                    .setView(sv)
                    .setPositiveButton(LocaleController.getString(R.string.Done), (d, w) -> {
                        IosgramWrappedSecrets.setExcludedDialogs(account, excl);
                        IosgramWrappedV3Store.getInstance(account).deleteAiOnly(0);
                        if (onChanged != null) onChanged.run();
                        if (notify != null) notify.run(t("Исключения сохранены — пересоберите год", "Exclusions saved — rebuild year"));
                    })
                    .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                    .create();
                if (hostFragment != null) {
                    hostFragment.showDialog(dlg);
                } else {
                    dlg.show();
                }
            });
        });
    }

    private static void openJsonPreviewDialog(Context ctx, BaseFragment hostFragment, Theme.ResourcesProvider rp,
                                              int account, Utilities.Callback<String> notify) {
        if (ctx == null) return;
        Utilities.globalQueue.postRunnable(() -> {
            final int yr = IosgramWrappedSheet.defaultWrappedYear();
            final IosgramWrappedStore.PeriodStats st = IosgramWrappedStore.getInstance(account).loadYear(yr);
            final IosgramWrappedCore.SummaryInput in = IosgramWrappedV3Store.getInstance(account).buildSummaryInput(yr, st);
            in.includePhrases = IosgramWrappedSecrets.includePhrases();
            in.includeChannels = IosgramWrappedSecrets.includeChannels();
            final IosgramWrappedCore.WrappedSummaryV1 sum = IosgramWrappedCore.SummaryBuilder.build(in);
            final String header = t("Примерно токенов: ~", "Estimated tokens: ~") + sum.estimatedTokens
                + "  ·  " + t("Имена заменены на p1..p5", "Names replaced with p1..p5") + "\n\n";
            final String preview = header + sum.prettyJson;
            AndroidUtilities.runOnUIThread(() -> {
                final ScrollView sv = new ScrollView(ctx);
                final TextView tv = new TextView(ctx);
                tv.setPadding(dp(22), dp(10), dp(22), dp(12));
                tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                tv.setTypeface(IosFonts.typefaceMonospace());
                tv.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
                tv.setTextIsSelectable(true);
                tv.setText(preview);
                sv.addView(tv);

                final AlertDialog dlg = new AlertDialog.Builder(ctx, rp)
                    .setTitle(t("Анонимная сводка JSON", "Anonymized Summary JSON"))
                    .setView(sv)
                    .setPositiveButton(LocaleController.getString(R.string.Close), null)
                    .setNeutralButton(LocaleController.getString(R.string.Copy), (d, w) -> {
                        AndroidUtilities.addToClipboard(sum.prettyJson);
                        if (notify != null) notify.run(t("JSON скопирован", "JSON copied"));
                    })
                    .create();
                if (hostFragment != null) {
                    hostFragment.showDialog(dlg);
                } else {
                    dlg.show();
                }
            });
        });
    }

    private static UItem icon(UItem item, int resId) {
        item.iconResId = resId;
        return item;
    }

    // ---- 1. Native Settings UniversalFragment (used from IosgramFeaturesActivity) -------------

    public static final class SettingsFragment extends UniversalFragment {

        private final Runnable onChanged;
        private boolean showBackup;

        public SettingsFragment() {
            this(null);
        }

        public SettingsFragment(Runnable onChanged) {
            this.onChanged = onChanged;
            for (KeySpec s : SPECS) {
                if (s.backup && hasValue(s)) {
                    this.showBackup = true;
                    break;
                }
            }
        }

        @Override
        protected boolean useSimpleActionBar() {
            return true;
        }

        @Override
        public boolean isSupportEdgeToEdge() {
            return true;
        }

        @Override
        protected RecyclerListView getListViewForSimpleGlass() {
            return listView;
        }

        @Override
        protected CharSequence getTitle() {
            return t("ИИ-итоги и приватность", "AI Wrapped & Privacy");
        }

        @Override
        public View createView(Context context) {
            final View v = super.createView(context);
            if (listView != null) {
                listView.setSections();
                listView.setSectionsDrawBackground(true);
            }
            setHasOwnBackground(true);
            if (v != null) {
                v.setBackgroundColor(sheetBackgroundColor(getResourceProvider()));
            }
            return v;
        }

        @Override
        public void onResume() {
            super.onResume();
            if (fragmentView != null) {
                fragmentView.setBackgroundColor(sheetBackgroundColor(getResourceProvider()));
            }
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(false);
            }
        }

        private void notifyChanged() {
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
            if (onChanged != null) onChanged.run();
        }

        @Override
        protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            final int excludedCount = IosgramWrappedSecrets.getExcludedDialogs(currentAccount).size();

            items.add(UItem.asHeader(t("Приватность и состав сводки", "Privacy & Summary Content")));
            items.add(icon(UItem.asCheck(ID_AI_ENABLED, t("Использовать бесплатную LLM", "Use Free LLM")),
                R.drawable.ios_item_list_icons_aitools).setChecked(IosgramWrappedSecrets.isAiEnabled()));
            items.add(icon(UItem.asCheck(ID_INCLUDE_PHRASES, t("Включать частые фразы (≥4)", "Include Frequent Phrases (≥4)")),
                R.drawable.ios_item_list_icons_messages).setChecked(IosgramWrappedSecrets.includePhrases()));
            items.add(icon(UItem.asCheck(ID_INCLUDE_CHANNELS, t("Включать любимые каналы", "Include Favorite Channels")),
                R.drawable.ios_item_list_icons_channel).setChecked(IosgramWrappedSecrets.includeChannels()));
            items.add(icon(UItem.asCheck(ID_INCLUDE_CHAT_SAMPLES, t("Передавать примеры переписок в ИИ", "Send Chat Samples to AI")),
                R.drawable.ios_item_list_icons_chat).setChecked(IosgramWrappedSecrets.includeChatSamples()));
            items.add(icon(UItem.asCheck(ID_INCLUDE_OWN_CHANNEL, t("Анализировать свой канал", "Analyze Own Channel")),
                R.drawable.ios_item_list_icons_channel).setChecked(IosgramWrappedSecrets.includeOwnChannel()));
            items.add(UItem.asButton(ID_GENDER_OVERRIDE, R.drawable.ios_item_list_icons_profile,
                t("Обращение / грамматический род", "Grammatical Gender"),
                genderLabel(IosgramWrappedSecrets.getGenderOverride())));
            items.add(UItem.asButton(ID_EXCLUDE_CHATS, R.drawable.ios_item_list_icons_eyeslash,
                t("Исключить отдельные чаты", "Exclude Specific Chats"),
                excludedCount > 0 ? String.valueOf(excludedCount) : t("нет", "none")));
            items.add(UItem.asButton(ID_PREVIEW_JSON, R.drawable.ios_item_list_icons_file,
                t("Посмотреть JSON сводки", "Preview Summary JSON")));
            items.add(UItem.asShadow(t(
                "Все поля опциональны. Без ключей «Итоги года» полностью собираются на устройстве. Имена и юзернеймы заменяются на псевдонимы p1..p5, ключи хранятся локально и не попадают в бэкап настроек.",
                "All fields are optional. With blank keys, Year in Review runs fully on-device. Names and usernames are anonymized to p1..p5; keys stay local and are excluded from settings backups.")));

            items.add(UItem.asHeader(t("Бесплатные API-ключи", "Free API Keys")));
            for (int i = 0; i < SPECS.length; i++) {
                final KeySpec s = SPECS[i];
                if (s.backup && !showBackup) continue;
                items.add(UItem.asButton(ID_KEY_BASE + i, s.iconRes, s.title(), statusLabel(s)));
            }
            items.add(UItem.asButton(ID_TOGGLE_BACKUP, R.drawable.ios_item_list_icons_settings,
                t("Резервные провайдеры", "Backup Providers"),
                showBackup ? t("скрыть", "hide") : "Cloudflare, Groq, Unsplash").accent());
            items.add(UItem.asShadow(t(
                "Поддерживаются только постоянные бесплатные тарифы (0 ₽, без привязки карты). Если добавить несколько ключей, клиент автоматически переключается при исчерпании лимита.",
                "Only permanent free tiers ($0, no card required) are supported. When multiple keys are configured, the client automatically rotates across them on rate limits.")));

            final int usedReq = IosgramWrappedSecrets.getDailyRequestsUsed();
            final int usedCf = IosgramWrappedSecrets.getCloudflareNeuronsUsed();
            items.add(UItem.asHeader(t("Квоты и лимиты", "Quotas & Limits")));
            items.add(UItem.asButton(ID_QUOTA_REQ, R.drawable.ios_item_list_icons_speed,
                t("Запросов сегодня", "Requests Today"),
                usedReq + " / " + IosgramWrappedCore.MAX_REQS_PER_DAY));
            items.add(UItem.asButton(ID_QUOTA_CF, R.drawable.ios_item_list_icons_data,
                t("Cloudflare нейроны", "Cloudflare Neurons"),
                usedCf + " / " + IosgramWrappedCore.CF_NEURON_SOFT_CAP));
            items.add(UItem.asButton(ID_RESET_COOLDOWNS, R.drawable.ios_item_list_icons_update,
                t("Сбросить паузы лимитов", "Reset Cooldowns")).accent());
            final String diagText = buildDiagnosticsText();
            if (!TextUtils.isEmpty(diagText)) {
                items.add(UItem.asShadow(diagText));
            }
        }

        @Override
        protected void onClick(UItem item, View view, int position, float x, float y) {
            final Context ctx = getParentActivity();
            if (ctx == null) return;
            final Utilities.Callback<String> showMsg = msg ->
                BulletinFactory.of(this).createSimpleBulletin(R.raw.info, msg).show();

            switch (item.id) {
                case ID_AI_ENABLED:
                    IosgramWrappedSecrets.setAiEnabled(!IosgramWrappedSecrets.isAiEnabled());
                    IosgramWrappedV3Store.getInstance(currentAccount).deleteAiOnly(0);
                    notifyChanged();
                    return;
                case ID_INCLUDE_PHRASES:
                    IosgramWrappedSecrets.setIncludePhrases(!IosgramWrappedSecrets.includePhrases());
                    IosgramWrappedV3Store.getInstance(currentAccount).deleteAiOnly(0);
                    notifyChanged();
                    return;
                case ID_INCLUDE_CHANNELS:
                    IosgramWrappedSecrets.setIncludeChannels(!IosgramWrappedSecrets.includeChannels());
                    IosgramWrappedV3Store.getInstance(currentAccount).deleteAiOnly(0);
                    notifyChanged();
                    return;
                case ID_INCLUDE_CHAT_SAMPLES:
                    IosgramWrappedSecrets.setIncludeChatSamples(!IosgramWrappedSecrets.includeChatSamples());
                    IosgramWrappedV3Store.getInstance(currentAccount).deleteAiOnly(0);
                    notifyChanged();
                    return;
                case ID_INCLUDE_OWN_CHANNEL:
                    IosgramWrappedSecrets.setIncludeOwnChannel(!IosgramWrappedSecrets.includeOwnChannel());
                    IosgramWrappedV3Store.getInstance(currentAccount).deleteAiOnly(0);
                    notifyChanged();
                    return;
                case ID_GENDER_OVERRIDE:
                    openGenderPickerDialog(ctx, getResourceProvider(), currentAccount, this::notifyChanged);
                    return;
                case ID_EXCLUDE_CHATS:
                    openExcludeChatsDialog(ctx, this, getResourceProvider(), currentAccount, this::notifyChanged, showMsg);
                    return;
                case ID_PREVIEW_JSON:
                    openJsonPreviewDialog(ctx, this, getResourceProvider(), currentAccount, showMsg);
                    return;
                case ID_TOGGLE_BACKUP:
                    showBackup = !showBackup;
                    if (listView != null && listView.adapter != null) listView.adapter.update(true);
                    return;
                case ID_RESET_COOLDOWNS:
                    IosgramWrappedSecrets.clearAllCooldowns();
                    IosgramWrappedImageResolver.resetSessionFlags();
                    notifyChanged();
                    BulletinFactory.of(this).createSimpleBulletin(
                        R.raw.contact_check,
                        t("Паузы лимитов сброшены", "Cooldowns cleared")).show();
                    return;
                default:
                    if (item.id >= ID_KEY_BASE && item.id < ID_KEY_BASE + SPECS.length) {
                        openKeyEditDialog(ctx, this, getResourceProvider(), currentAccount, SPECS[item.id - ID_KEY_BASE], this::notifyChanged);
                    }
            }
        }

        @Override
        protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
            return false;
        }
    }

    // ---- 2. Native iOS 26 Modal BottomSheet (used over IosgramWrappedSheet) -------------------

    private final int account;
    private final Runnable onSaved;
    private final LinearLayout contentRoot;
    private final TextView toastBanner;
    private boolean showBackup;

    private final Runnable hideToastRunnable = new Runnable() {
        @Override
        public void run() {
            if (toastBanner != null) {
                toastBanner.animate().alpha(0f).setDuration(180).withEndAction(() -> {
                    if (toastBanner != null) toastBanner.setVisibility(View.GONE);
                }).start();
            }
        }
    };

    public IosgramWrappedSetupSheet(Context context, int account, Runnable onSaved) {
        super(context, false, null);
        this.account = account;
        this.onSaved = onSaved;
        for (KeySpec s : SPECS) {
            if (s.backup && hasValue(s)) {
                this.showBackup = true;
                break;
            }
        }

        occupyNavigationBar = true;
        drawNavigationBar = false;
        drawDoubleNavigationBar = false;
        setDimBehindAlpha(0x5C);
        setOverlayNavBarColor(0);

        final SheetContainer sheet = new SheetContainer(context);
        containerView = sheet;

        final boolean dark = Theme.isCurrentThemeDark();
        final int textC = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);

        final ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        final int navH = Math.max(0, AndroidUtilities.navigationBarHeight);
        scroll.setPadding(0, dp(Math.round(IosMetrics.NAV_BAR_HEIGHT_MODAL_GLASS) + 6), 0, dp(24) + navH);

        contentRoot = new LinearLayout(context);
        contentRoot.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(contentRoot, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        sheet.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        // Floating iOS 26 modal header: centered title + 44 dp glass close button + grabber
        final FrameLayout headerWrap = new FrameLayout(context);
        headerWrap.setBackgroundColor(ColorUtils.setAlphaComponent(sheetBackgroundColor(resourcesProvider), 0xEB));

        final View grabber = new View(context);
        final GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(3));
        gd.setColor(dark ? 0x4DFFFFFF : 0x33000000);
        grabber.setBackground(gd);
        headerWrap.addView(grabber, LayoutHelper.createFrame(36, 5, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 8, 0, 0));

        final FrameLayout bar = new FrameLayout(context);
        final ImageView closeBtn = new ImageView(context);
        closeBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        closeBtn.setPadding(dp(11), dp(11), dp(11), dp(11));
        closeBtn.setBackground(new IosLiquidPillDrawable(false, dark, 0, 22));
        final Drawable closeIcon = ContextCompat.getDrawable(context, R.drawable.ios_navigation_close);
        if (closeIcon != null) {
            final Drawable m = closeIcon.mutate();
            m.setColorFilter(new PorterDuffColorFilter(textC, PorterDuff.Mode.SRC_IN));
            closeBtn.setImageDrawable(m);
        }
        closeBtn.setContentDescription(LocaleController.getString(R.string.Close));
        closeBtn.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            dismiss();
        });
        bar.addView(closeBtn, LayoutHelper.createFrame(44, 44, Gravity.LEFT | Gravity.CENTER_VERTICAL, 16, 0, 0, 0));

        final TextView titleTv = new TextView(context);
        titleTv.setText(t("ИИ-итоги и приватность", "AI Wrapped & Privacy"));
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        titleTv.setTypeface(IosFonts.semibold());
        titleTv.setTextColor(textC);
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        titleTv.setGravity(Gravity.CENTER);
        bar.addView(titleTv, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 68, 0, 68, 0));

        headerWrap.addView(bar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 56, Gravity.BOTTOM));
        sheet.addView(headerWrap, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, Math.round(IosMetrics.NAV_BAR_HEIGHT_MODAL_GLASS) + 4, Gravity.TOP));

        toastBanner = new TextView(context);
        toastBanner.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        toastBanner.setTypeface(IosFonts.semibold());
        toastBanner.setTextColor(dark ? 0xFFFFFFFF : 0xFFFFFFFF);
        toastBanner.setPadding(dp(18), dp(10), dp(18), dp(10));
        toastBanner.setGravity(Gravity.CENTER);
        final GradientDrawable tbBg = new GradientDrawable();
        tbBg.setCornerRadius(dp(22));
        tbBg.setColor(dark ? 0xEE2C2C2E : 0xEE1C1C1E);
        toastBanner.setBackground(tbBg);
        toastBanner.setVisibility(View.GONE);
        toastBanner.setAlpha(0f);
        sheet.addView(toastBanner, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
            Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM, 24, 0, 24, 18 + (int) Math.ceil(navH / Math.max(1f, AndroidUtilities.density))));

        rebuildSections();
    }

    @Override
    protected boolean canDismissWithSwipe() {
        return true;
    }

    @Override
    public void dismiss() {
        AndroidUtilities.cancelRunOnUIThread(hideToastRunnable);
        super.dismiss();
    }

    private void showInlineNotice(String msg) {
        if (TextUtils.isEmpty(msg) || toastBanner == null) return;
        AndroidUtilities.cancelRunOnUIThread(hideToastRunnable);
        toastBanner.setText(msg);
        toastBanner.setVisibility(View.VISIBLE);
        toastBanner.animate().alpha(1f).setDuration(160).start();
        AndroidUtilities.runOnUIThread(hideToastRunnable, 2200L);
    }

    private void refreshAndNotify() {
        rebuildSections();
        if (onSaved != null) onSaved.run();
    }

    private void rebuildSections() {
        final Context ctx = getContext();
        contentRoot.removeAllViews();

        final boolean dark = Theme.isCurrentThemeDark();
        final int cardBg = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
        final int textC = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        final int subC = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText4, resourcesProvider);
        final int valueC = Theme.getColor(Theme.key_windowBackgroundWhiteValueText, resourcesProvider);
        final int divC = Theme.getColor(Theme.key_divider, resourcesProvider);
        final int iconC = Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon, resourcesProvider);
        final int accentC = IosgramAccent.current();
        final int rippleC = dark ? 0x14FFFFFF : 0x0F000000;
        final float cardRadius = dp(Math.round(IosMetrics.LIST_CORNER_RADIUS_GLASS));

        // Section 1: Privacy & Summary Content
        addSectionHeader(ctx, t("Приватность и состав сводки", "Privacy & Summary Content"), subC, true);
        final LinearLayout privCard = createGroupedCard(ctx, cardBg, cardRadius);
        addSwitchRow(ctx, privCard, R.drawable.ios_item_list_icons_aitools,
            t("Использовать бесплатную LLM", "Use Free LLM"),
            IosgramWrappedSecrets.isAiEnabled(), iconC, textC, rippleC, divC, false, val -> {
                IosgramWrappedSecrets.setAiEnabled(val);
                IosgramWrappedV3Store.getInstance(account).deleteAiOnly(0);
                if (onSaved != null) onSaved.run();
            });
        addSwitchRow(ctx, privCard, R.drawable.ios_item_list_icons_messages,
            t("Включать частые фразы (≥4)", "Include Frequent Phrases (≥4)"),
            IosgramWrappedSecrets.includePhrases(), iconC, textC, rippleC, divC, true, val -> {
                IosgramWrappedSecrets.setIncludePhrases(val);
                IosgramWrappedV3Store.getInstance(account).deleteAiOnly(0);
                if (onSaved != null) onSaved.run();
            });
        addSwitchRow(ctx, privCard, R.drawable.ios_item_list_icons_channel,
            t("Включать любимые каналы", "Include Favorite Channels"),
            IosgramWrappedSecrets.includeChannels(), iconC, textC, rippleC, divC, true, val -> {
                IosgramWrappedSecrets.setIncludeChannels(val);
                IosgramWrappedV3Store.getInstance(account).deleteAiOnly(0);
                if (onSaved != null) onSaved.run();
            });
        addSwitchRow(ctx, privCard, R.drawable.ios_item_list_icons_chat,
            t("Передавать примеры переписок в ИИ", "Send Chat Samples to AI"),
            IosgramWrappedSecrets.includeChatSamples(), iconC, textC, rippleC, divC, true, val -> {
                IosgramWrappedSecrets.setIncludeChatSamples(val);
                IosgramWrappedV3Store.getInstance(account).deleteAiOnly(0);
                if (onSaved != null) onSaved.run();
            });
        addSwitchRow(ctx, privCard, R.drawable.ios_item_list_icons_channel,
            t("Анализировать свой канал", "Analyze Own Channel"),
            IosgramWrappedSecrets.includeOwnChannel(), iconC, textC, rippleC, divC, true, val -> {
                IosgramWrappedSecrets.setIncludeOwnChannel(val);
                IosgramWrappedV3Store.getInstance(account).deleteAiOnly(0);
                if (onSaved != null) onSaved.run();
            });
        addValueRow(ctx, privCard, R.drawable.ios_item_list_icons_profile,
            t("Обращение / грамматический род", "Grammatical Gender"),
            genderLabel(IosgramWrappedSecrets.getGenderOverride()),
            iconC, textC, accentC, rippleC, divC, true, true,
            () -> openGenderPickerDialog(ctx, resourcesProvider, account, this::refreshAndNotify));
        final int excludedCount = IosgramWrappedSecrets.getExcludedDialogs(account).size();
        addValueRow(ctx, privCard, R.drawable.ios_item_list_icons_eyeslash,
            t("Исключить отдельные чаты", "Exclude Specific Chats"),
            excludedCount > 0 ? String.valueOf(excludedCount) : t("нет", "none"),
            iconC, textC, excludedCount > 0 ? accentC : valueC, rippleC, divC, true, true,
            () -> openExcludeChatsDialog(ctx, null, resourcesProvider, account, this::refreshAndNotify, this::showInlineNotice));
        addValueRow(ctx, privCard, R.drawable.ios_item_list_icons_file,
            t("Посмотреть JSON сводки", "Preview Summary JSON"),
            null, iconC, textC, valueC, rippleC, divC, true, true,
            () -> openJsonPreviewDialog(ctx, null, resourcesProvider, account, this::showInlineNotice));
        contentRoot.addView(privCard);
        addSectionFooter(ctx, t(
            "Все поля опциональны. Без ключей «Итоги года» полностью собираются на устройстве. Имена и юзернеймы заменяются на псевдонимы p1..p5, ключи хранятся локально и не попадают в бэкап настроек.",
            "All fields are optional. With blank keys, Year in Review runs fully on-device. Names and usernames are anonymized to p1..p5; keys stay local and are excluded from settings backups."), subC);

        // Section 2: Free API Keys
        addSectionHeader(ctx, t("Бесплатные API-ключи", "Free API Keys"), subC, false);
        final LinearLayout keysCard = createGroupedCard(ctx, cardBg, cardRadius);
        boolean firstKey = true;
        for (KeySpec s : SPECS) {
            if (s.backup && !showBackup) continue;
            final boolean set = hasValue(s);
            addValueRow(ctx, keysCard, s.iconRes, s.title(), statusLabel(s),
                set ? accentC : iconC, textC, set ? accentC : valueC, rippleC, divC, !firstKey, true,
                () -> openKeyEditDialog(ctx, null, resourcesProvider, account, s, () -> {
                    refreshAndNotify();
                    showInlineNotice((hasValue(s) ? t("Сохранено: ", "Saved: ") : t("Ключ удалён: ", "Key removed: ")) + s.title());
                }));
            firstKey = false;
        }
        addValueRow(ctx, keysCard, R.drawable.ios_item_list_icons_settings,
            t("Резервные провайдеры", "Backup Providers"),
            showBackup ? t("скрыть", "hide") : "Cloudflare, Groq…",
            accentC, accentC, valueC, rippleC, divC, !firstKey, false,
            () -> {
                showBackup = !showBackup;
                rebuildSections();
            });
        contentRoot.addView(keysCard);
        addSectionFooter(ctx, t(
            "Поддерживаются только постоянные бесплатные тарифы (0 ₽, без привязки карты). Если добавить несколько ключей, клиент автоматически переключается при исчерпании лимита.",
            "Only permanent free tiers ($0, no card required) are supported. When multiple keys are configured, the client automatically rotates across them on rate limits."), subC);

        // Section 3: Quotas & Limits
        final int usedReq = IosgramWrappedSecrets.getDailyRequestsUsed();
        final int usedCf = IosgramWrappedSecrets.getCloudflareNeuronsUsed();
        addSectionHeader(ctx, t("Квоты и лимиты", "Quotas & Limits"), subC, false);
        final LinearLayout quotaCard = createGroupedCard(ctx, cardBg, cardRadius);
        addValueRow(ctx, quotaCard, R.drawable.ios_item_list_icons_speed,
            t("Запросов сегодня", "Requests Today"),
            usedReq + " / " + IosgramWrappedCore.MAX_REQS_PER_DAY,
            iconC, textC, valueC, 0, divC, false, false, null);
        addValueRow(ctx, quotaCard, R.drawable.ios_item_list_icons_data,
            t("Cloudflare нейроны", "Cloudflare Neurons"),
            usedCf + " / " + IosgramWrappedCore.CF_NEURON_SOFT_CAP,
            iconC, textC, valueC, 0, divC, true, false, null);
        addValueRow(ctx, quotaCard, R.drawable.ios_item_list_icons_update,
            t("Сбросить паузы лимитов", "Reset Cooldowns"),
            null, accentC, accentC, valueC, rippleC, divC, true, false,
            () -> {
                IosgramWrappedSecrets.clearAllCooldowns();
                IosgramWrappedImageResolver.resetSessionFlags();
                refreshAndNotify();
                showInlineNotice(t("Паузы лимитов сброшены", "Cooldowns cleared"));
            });
        contentRoot.addView(quotaCard);
        final String diagText = buildDiagnosticsText();
        if (!TextUtils.isEmpty(diagText)) {
            addSectionFooter(ctx, diagText, subC);
        }
    }

    private static String buildDiagnosticsText() {
        final String ai = IosgramWrappedSecrets.getLastAiDiag();
        final String img = IosgramWrappedSecrets.getLastImageDiag();
        if (TextUtils.isEmpty(ai) && TextUtils.isEmpty(img)) return "";
        final StringBuilder sb = new StringBuilder();
        sb.append(t("Последний запуск:\n", "Last run diagnostics:\n"));
        if (!TextUtils.isEmpty(ai)) {
            sb.append("LLM: ").append(ai);
            if (ai.toLowerCase(java.util.Locale.US).contains("location is not supported")) {
                sb.append("\n").append(t(
                    "Подсказка: Google Gemini API может требовать VPN из-за региональных ограничений (или используйте бесплатный ключ OpenRouter / Z.AI / Cloudflare).",
                    "Tip: Gemini API may require a VPN in your region (or use a free OpenRouter / Z.AI / Cloudflare key)."));
            }
        }
        if (!TextUtils.isEmpty(img)) {
            if (!TextUtils.isEmpty(ai)) sb.append("\n");
            sb.append(t("Фото: ", "Images: ")).append(img);
        }
        return sb.toString();
    }

    private void addSectionHeader(Context ctx, String text, int color, boolean first) {
        final TextView tv = new TextView(ctx);
        tv.setText(text.toUpperCase(java.util.Locale.getDefault()));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, IosMetrics.FONT_LIST_HEADER);
        tv.setTypeface(IosFonts.regular());
        tv.setTextColor(color);
        tv.setLetterSpacing(0.02f);
        tv.setPadding(dp(32), dp(first ? 12 : 22), dp(32), dp(7));
        contentRoot.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private void addSectionFooter(Context ctx, String text, int color) {
        final TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        tv.setTypeface(IosFonts.regular());
        tv.setTextColor(color);
        tv.setLineSpacing(dp(2), 1f);
        tv.setPadding(dp(32), dp(7), dp(32), dp(2));
        contentRoot.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private LinearLayout createGroupedCard(Context ctx, int bgColor, float radiusPx) {
        final LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        final GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(radiusPx);
        card.setBackground(gd);
        card.setClipToOutline(true);
        card.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
            }
        });
        card.setLayoutParams(LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 0));
        return card;
    }

    private void addDivider(Context ctx, LinearLayout card, int divColor) {
        final View div = new View(ctx);
        div.setBackgroundColor(divColor);
        card.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 56, 0, 16, 0));
    }

    private ImageView makeLeadingIcon(Context ctx, int resId, int tintColor) {
        final ImageView iv = new ImageView(ctx);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        final Drawable d = ContextCompat.getDrawable(ctx, resId);
        if (d != null) {
            final Drawable m = d.mutate();
            m.setColorFilter(new PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN));
            iv.setImageDrawable(m);
        }
        return iv;
    }

    private void addSwitchRow(Context ctx, LinearLayout card, int iconRes, String title, boolean checked,
                              int iconC, int textC, int rippleC, int divC, boolean divider,
                              Utilities.Callback<Boolean> onToggle) {
        if (divider) addDivider(ctx, card, divC);
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(52));
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        row.setBackground(Theme.createSelectorDrawable(rippleC, Theme.RIPPLE_MASK_ALL));

        row.addView(makeLeadingIcon(ctx, iconRes, iconC), LayoutHelper.createLinear(26, 26, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        final TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        tv.setTypeface(IosFonts.regular());
        tv.setTextColor(textC);
        tv.setMaxLines(2);
        row.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        final Switch sw = new Switch(ctx, resourcesProvider);
        sw.setChecked(checked, false);
        sw.setClickable(false);
        row.addView(sw, LayoutHelper.createLinear(63, 28, Gravity.CENTER_VERTICAL));

        row.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            final boolean next = !sw.isChecked();
            sw.setChecked(next, true);
            AndroidUtilities.runOnUIThread(() -> onToggle.run(next), 140);
        });
        card.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private void addValueRow(Context ctx, LinearLayout card, int iconRes, String title, String value,
                             int iconC, int textC, int valueC, int rippleC, int divC,
                             boolean divider, boolean chevron, Runnable onClick) {
        if (divider) addDivider(ctx, card, divC);
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(50));
        row.setPadding(dp(16), dp(12), dp(14), dp(12));
        if (onClick != null && rippleC != 0) {
            row.setBackground(Theme.createSelectorDrawable(rippleC, Theme.RIPPLE_MASK_ALL));
        }

        row.addView(makeLeadingIcon(ctx, iconRes, iconC), LayoutHelper.createLinear(26, 26, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        final TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        tv.setTypeface(IosFonts.regular());
        tv.setTextColor(textC);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

        if (!TextUtils.isEmpty(value)) {
            final TextView vv = new TextView(ctx);
            vv.setText(value);
            vv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            vv.setTypeface(IosFonts.regular());
            vv.setTextColor(valueC);
            vv.setSingleLine(true);
            row.addView(vv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, chevron ? 2 : 2, 0));
        }
        if (chevron) {
            final ImageView arrow = new ImageView(ctx);
            arrow.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            final Drawable d = ContextCompat.getDrawable(ctx, R.drawable.ios_item_list_disclosurearrow);
            if (d != null) {
                final Drawable m = d.mutate();
                m.setColorFilter(new PorterDuffColorFilter(ColorUtils.setAlphaComponent(textC, 0x4C), PorterDuff.Mode.SRC_IN));
                arrow.setImageDrawable(m);
            }
            row.addView(arrow, LayoutHelper.createLinear(18, 18, Gravity.CENTER_VERTICAL));
        }

        if (onClick != null) {
            row.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                onClick.run();
            });
        }
        card.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private final class SheetContainer extends FrameLayout {
        private final Path clip = new Path();
        private final RectF rect = new RectF();
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        SheetContainer(Context context) {
            super(context);
            setWillNotDraw(false);
            setBackgroundColor(sheetBackgroundColor(resourcesProvider));
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(Math.max(1f, dp(0.8f)));
            setClipToOutline(true);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    final int r = dp(38);
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight() + r, r);
                }
            });
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int fullW = MeasureSpec.getSize(widthMeasureSpec);
            if (fullW > dp(600)) {
                widthMeasureSpec = MeasureSpec.makeMeasureSpec(dp(540), MeasureSpec.EXACTLY);
            }
            final int h = Math.max(dp(360), MeasureSpec.getSize(heightMeasureSpec) - AndroidUtilities.statusBarHeight - dp(10));
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            final float r = dp(38);
            rect.set(0, 0, getWidth(), getHeight() + r);
            clip.reset();
            clip.addRoundRect(rect, r, r, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            super.dispatchDraw(canvas);
            canvas.restore();

            final boolean dark = Theme.isCurrentThemeDark();
            rimPaint.setColor(IosGlass.legacyRim(dark ? 0xFF1C1C1E : 0xFFF2F2F7, dark));
            final float inset = rimPaint.getStrokeWidth() * 0.5f;
            rect.inset(inset, inset);
            canvas.drawRoundRect(rect, r, r, rimPaint);
        }
    }
}
