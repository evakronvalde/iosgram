package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Switch;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Quick iOS-style in-app Language Customizer screen:
 * 1. Base language picker (Russian, English, Ukrainian, Belarusian, Kazakh, German, Spanish, or any Telegram pack).
 * 2. Live search field across label names, default base strings, custom values, and bundled iOS asset dictionary.
 * 3. Pinned expanded top sections (bottom tab bar, peer statuses, live chat actions) with adjacent inline EditText fields!
 * 4. Expandable accordion sections below for remaining UI strings + custom key / JSON export & import.
 */
public class IosgramLangCustomizerActivity extends BaseFragment {

    private static final int MENU_EXPORT_JSON = 1;
    private static final int MENU_IMPORT_JSON = 2;
    private static final int MENU_ADD_KEY = 3;
    private static final int MENU_RESET_ALL = 4;

    private final HashSet<String> expandedIds = new HashSet<>();
    private LinearLayout listContainer;
    private TextView baseLangValueView;
    private TextView applyButton;
    private String searchQuery = "";
    private boolean dirty;

    public IosgramLangCustomizerActivity() {
        for (IosgramLangCustomizer.Category c : IosgramLangCustomizer.CATEGORIES) {
            if (c.pinnedExpanded) {
                expandedIds.add(c.id);
            }
        }
    }

    @Override
    public View createView(Context context) {
        final boolean dark = Theme.isCurrentThemeDark();
        final int pageBg = dark ? 0xFF000000 : 0xFFF2F2F7;

        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(t("Свой язык", "Custom Language"));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishWithApplyPromptIfNeeded();
                } else if (id == MENU_EXPORT_JSON) {
                    exportJsonToClipboard();
                } else if (id == MENU_IMPORT_JSON) {
                    showImportJsonDialog();
                } else if (id == MENU_ADD_KEY) {
                    showAddCustomKeyDialog();
                } else if (id == MENU_RESET_ALL) {
                    confirmResetAll();
                }
            }
        });
        final ActionBarMenuItem more = actionBar.createMenu().addItem(0, R.drawable.ic_ab_other);
        more.addSubItem(MENU_ADD_KEY, R.drawable.msg_add, t("Добавить ключ вручную", "Add Custom Key"));
        more.addSubItem(MENU_EXPORT_JSON, R.drawable.msg_copy, org.telegram.ui.ios.IosStrings.isLowercaseActive()
                ? org.telegram.ui.ios.IosStrings.lowerUiText(t("Скопировать JSON-пакет", "Copy JSON Pack"))
                : t("Скопировать JSON-пакет", "Copy JSON Pack"));
        more.addSubItem(MENU_IMPORT_JSON, R.drawable.msg_download, org.telegram.ui.ios.IosStrings.isLowercaseActive()
                ? org.telegram.ui.ios.IosStrings.lowerUiText(t("Импортировать JSON", "Import JSON Pack"))
                : t("Импортировать JSON", "Import JSON Pack"));
        more.addSubItem(MENU_RESET_ALL, R.drawable.msg_delete, t("Сбросить все правки", "Reset All Edits"));

        final FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(pageBg);

        final ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, dp(10), 0, dp(88));

        final LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), 0, dp(16), dp(12));

        // 1. Top config card: Enable toggle + Base language picker
        final LinearLayout topCard = makeCard(context, dark);

        final LinearLayout enableRow = new LinearLayout(context);
        enableRow.setOrientation(LinearLayout.HORIZONTAL);
        enableRow.setGravity(Gravity.CENTER_VERTICAL);
        enableRow.setPadding(dp(16), dp(12), dp(14), dp(12));

        final TextView enableTitle = new TextView(context);
        enableTitle.setTypeface(IosFonts.regular());
        enableTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        enableTitle.setTextColor(dark ? 0xFFFFFFFF : 0xFF000000);
        enableTitle.setText(t("Свои названия активны", "Enable Custom Labels"));
        enableRow.addView(enableTitle, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        final Switch sw = new Switch(context);
        sw.setChecked(IosgramLangCustomizer.isEnabled(), false);
        sw.setOnClickListener(v -> {
            final boolean next = !IosgramLangCustomizer.isEnabled();
            IosgramLangCustomizer.setEnabled(next);
            sw.setChecked(next, true);
            markDirty();
        });
        enableRow.addView(sw, LayoutHelper.createLinear(37, 20));
        topCard.addView(enableRow);
        topCard.addView(makeDivider(context, dark), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 16, 0, 0, 0));

        final LinearLayout baseRow = new LinearLayout(context);
        baseRow.setOrientation(LinearLayout.HORIZONTAL);
        baseRow.setGravity(Gravity.CENTER_VERTICAL);
        baseRow.setPadding(dp(16), dp(13), dp(14), dp(13));
        baseRow.setOnClickListener(v -> showBaseLanguagePicker());

        final TextView baseTitle = new TextView(context);
        baseTitle.setTypeface(IosFonts.regular());
        baseTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        baseTitle.setTextColor(dark ? 0xFFFFFFFF : 0xFF000000);
        baseTitle.setText(t("Базовый язык", "Base Language"));
        baseRow.addView(baseTitle, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        baseLangValueView = new TextView(context);
        baseLangValueView.setTypeface(IosFonts.regular());
        baseLangValueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        baseLangValueView.setTextColor(dark ? 0xFF8E8E93 : 0xFF6E6E73);
        updateBaseLangLabel();
        baseRow.addView(baseLangValueView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        topCard.addView(baseRow);

        content.addView(topCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        // 2. Live search field
        final EditText searchBox = new EditText(context);
        searchBox.setSingleLine(true);
        searchBox.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchBox.setTypeface(IosFonts.regular());
        searchBox.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        searchBox.setTextColor(dark ? 0xFFFFFFFF : 0xFF000000);
        searchBox.setHintTextColor(dark ? 0xFF8E8E93 : 0xFF8E8E93);
        searchBox.setHint(t("Найти слово или строку (напр. «В сети»)", "Search label or word (e.g. «Online»)"));
        try {
            final android.graphics.drawable.Drawable searchIcon = context.getResources().getDrawable(R.drawable.msg_search).mutate();
            final int sz = dp(17);
            searchIcon.setBounds(0, 0, sz, sz);
            searchIcon.setColorFilter(new android.graphics.PorterDuffColorFilter(0xFF8E8E93, android.graphics.PorterDuff.Mode.SRC_IN));
            searchBox.setCompoundDrawablesRelative(searchIcon, null, null, null);
            searchBox.setCompoundDrawablePadding(dp(8));
        } catch (Throwable ignore) {
        }
        searchBox.setPadding(dp(12), dp(10), dp(14), dp(10));
        final GradientDrawable sBg = new GradientDrawable();
        sBg.setCornerRadius(dp(14));
        sBg.setColor(dark ? 0xFF1C1C1E : 0xFFE5E5EA);
        searchBox.setBackground(sBg);
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                searchQuery = s != null ? s.toString().trim() : "";
                rebuildSections();
            }
        });
        content.addView(searchBox, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42, 0, 0, 0, 6));

        final TextView tip = new TextView(context);
        tip.setTypeface(IosFonts.regular());
        tip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        tip.setTextColor(0xFF8E8E93);
        tip.setText(t(
            "Самые заметные подписи закреплены сверху. Просто введите свой вариант справа — оставьте поле пустым, чтобы вернуть стандартное название.",
            "The most visible labels are pinned at the top. Type a replacement on the right, or clear the field to restore the default."
        ));
        content.addView(tip, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 6, 4, 6, 12));

        // 3. Dynamic sections container
        listContainer = new LinearLayout(context);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(listContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        scroll.addView(content, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        // 4. Floating bottom Apply button
        applyButton = new TextView(context);
        applyButton.setTypeface(IosFonts.semibold());
        applyButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        applyButton.setTextColor(Color.WHITE);
        applyButton.setGravity(Gravity.CENTER);
        final GradientDrawable btnBg = new GradientDrawable();
        btnBg.setCornerRadius(dp(16));
        btnBg.setColor(IosColors.accent());
        applyButton.setBackground(btnBg);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            applyButton.setElevation(dp(8));
        }
        updateApplyButtonLabel();
        applyButton.setOnClickListener(v -> {
            AndroidUtilities.hideKeyboard(root);
            dirty = false;
            IosgramLangCustomizer.applyAndRefresh(getParentLayout());
            updateApplyButtonLabel();
            toast(t("Названия применены!", "Custom labels applied!"));
        });
        root.addView(applyButton, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.BOTTOM, 16, 0, 16, 16));

        rebuildSections();
        fragmentView = root;
        return fragmentView;
    }

    private void finishWithApplyPromptIfNeeded() {
        if (dirty) {
            dirty = false;
            IosgramLangCustomizer.applyAndRefresh(getParentLayout());
        }
        finishFragment();
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (invoked && dirty) {
            dirty = false;
            IosgramLangCustomizer.applyAndRefresh(getParentLayout());
        }
        return super.onBackPressed(invoked);
    }

    private static void toast(String msg) {
        try {
            android.content.Context c = org.telegram.messenger.ApplicationLoader.applicationContext;
            if (c != null) android.widget.Toast.makeText(c, msg, android.widget.Toast.LENGTH_SHORT).show();
        } catch (Throwable ignore) {}
    }

    private void markDirty() {
        dirty = true;
        updateApplyButtonLabel();
    }

    private void updateApplyButtonLabel() {
        if (applyButton == null) return;
        final int n = IosgramLangCustomizer.customCount();
        applyButton.setText(dirty
            ? t("Применить изменения (", "Apply Changes (") + n + ")"
            : (n > 0 ? t("Применить и обновить (", "Apply & Refresh (") + n + ")" : t("Обновить интерфейс", "Refresh Interface")));
    }

    private void updateBaseLangLabel() {
        if (baseLangValueView == null) return;
        final LocaleController.LocaleInfo li = LocaleController.getInstance().getCurrentLocaleInfo();
        final String name = li != null && !TextUtils.isEmpty(li.name) ? li.name : "English";
        baseLangValueView.setText(org.telegram.ui.ios.IosStrings.lowerUiText(name) + "  ▾");
    }

    private void showBaseLanguagePicker() {
        if (getParentActivity() == null) return;
        final ArrayList<LocaleController.LocaleInfo> langs = new ArrayList<>();
        final ArrayList<LocaleController.LocaleInfo> source = LocaleController.getInstance().languages;
        if (source != null) {
            for (LocaleController.LocaleInfo li : source) {
                if (li != null && !TextUtils.isEmpty(li.name)) {
                    langs.add(li);
                }
            }
        }
        if (langs.isEmpty()) return;
        final CharSequence[] names = new CharSequence[langs.size()];
        final LocaleController.LocaleInfo cur = LocaleController.getInstance().getCurrentLocaleInfo();
        for (int i = 0; i < langs.size(); i++) {
            final LocaleController.LocaleInfo li = langs.get(i);
            final String mark = (cur != null && TextUtils.equals(cur.shortName, li.shortName)) ? "✓  " : "";
            names[i] = mark + li.name + (!TextUtils.isEmpty(li.nameEnglish) && !li.nameEnglish.equals(li.name) ? " (" + li.nameEnglish + ")" : "");
        }
        final AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(t("Выберите базовый язык", "Choose Base Language"));
        b.setItems(names, (d, which) -> {
            final LocaleController.LocaleInfo chosen = langs.get(which);
            LocaleController.getInstance().applyLanguage(chosen, true, false, false, true, currentAccount, () -> {
                AndroidUtilities.runOnUIThread(() -> {
                    updateBaseLangLabel();
                    rebuildSections();
                    IosgramLangCustomizer.applyAndRefresh(getParentLayout());
                });
            });
            updateBaseLangLabel();
            rebuildSections();
        });
        b.setNegativeButton(t("Отмена", "Cancel"), null);
        showDialog(b.create());
    }

    private void rebuildSections() {
        if (listContainer == null || getContext() == null) return;
        listContainer.removeAllViews();
        final Context ctx = getContext();
        final boolean dark = Theme.isCurrentThemeDark();
        final boolean searching = !searchQuery.isEmpty();
        final String q = searchQuery.toLowerCase(Locale.ROOT);
        int totalShown = 0;

        for (IosgramLangCustomizer.Category cat : IosgramLangCustomizer.CATEGORIES) {
            final ArrayList<IosgramLangCustomizer.StringEntry> matching = new ArrayList<>();
            for (IosgramLangCustomizer.StringEntry se : cat.entries) {
                if (!searching) {
                    matching.add(se);
                } else {
                    final String base = IosgramLangCustomizer.resolveBaseDefault(se.key).toLowerCase(Locale.ROOT);
                    final String cur = IosgramLangCustomizer.getCustom(se.key);
                    final String curL = cur != null ? cur.toLowerCase(Locale.ROOT) : "";
                    if (se.hint().toLowerCase(Locale.ROOT).contains(q)
                            || se.key.toLowerCase(Locale.ROOT).contains(q)
                            || base.contains(q)
                            || curL.contains(q)) {
                        matching.add(se);
                    }
                }
            }
            if (matching.isEmpty()) continue;
            totalShown += matching.size();

            final boolean isExpanded = searching || expandedIds.contains(cat.id);
            final int editedCnt = IosgramLangCustomizer.customCountInCategory(cat);

            // Phase 8 #14: iOS inset-grouped accordion card header (replaces flat Android text rows)
            final LinearLayout hdr = new LinearLayout(ctx);
            hdr.setOrientation(LinearLayout.HORIZONTAL);
            hdr.setGravity(Gravity.CENTER_VERTICAL);
            if (!isExpanded) {
                final GradientDrawable cardBg = new GradientDrawable();
                cardBg.setCornerRadius(dp(18));
                cardBg.setColor(Theme.getColor(Theme.key_windowBackgroundWhite, getResourceProvider()));
                hdr.setBackground(cardBg);
                hdr.setPadding(dp(16), dp(13), dp(14), dp(13));
            } else {
                hdr.setPadding(dp(10), dp(16), dp(10), dp(6));
            }

            final LinearLayout hdrText = new LinearLayout(ctx);
            hdrText.setOrientation(LinearLayout.VERTICAL);
            final TextView titleTv = new TextView(ctx);
            titleTv.setTypeface(isExpanded ? IosFonts.semibold() : IosFonts.medium());
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, isExpanded ? 13 : 16);
            final boolean isLower = org.telegram.ui.ios.IosStrings.isLowercaseActive();
            titleTv.setAllCaps(isExpanded);
            titleTv.setTextColor(isExpanded
                ? (dark ? 0xFF98989F : 0xFF6D6D72)
                : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider()));
            final CharSequence catTitle = isExpanded
                ? cat.title().toString().toUpperCase(java.util.Locale.getDefault())
                : (isLower ? org.telegram.ui.ios.IosStrings.lowerUiText(cat.title()) : cat.title());
            titleTv.setText(catTitle + (cat.pinnedExpanded ? "  ★" : ""));
            hdrText.addView(titleTv);

            if (!isExpanded) {
                final TextView subTv = new TextView(ctx);
                subTv.setTypeface(IosFonts.regular());
                subTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                subTv.setTextColor(dark ? 0xFF8E8E93 : 0xFF6D6D72);
                subTv.setText(isLower ? org.telegram.ui.ios.IosStrings.lowerUiText(cat.subtitle()) : cat.subtitle());
                hdrText.addView(subTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 8, 0));
            }
            hdr.addView(hdrText, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

            final TextView badge = new TextView(ctx);
            badge.setTypeface(IosFonts.medium());
            badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, isExpanded ? 13 : 14);
            badge.setTextColor(editedCnt > 0 ? IosColors.accent() : 0xFF8E8E93);
            final String badgeRaw = (editedCnt > 0 ? (editedCnt + t(" изм.", " edited")) : String.valueOf(matching.size()))
                + (isExpanded ? "  ▴" : "  ›");
            badge.setText(isLower ? org.telegram.ui.ios.IosStrings.lowerUiText(badgeRaw) : badgeRaw);
            hdr.addView(badge);

            hdr.setOnClickListener(v -> {
                if (searching) return;
                if (expandedIds.contains(cat.id)) expandedIds.remove(cat.id);
                else expandedIds.add(cat.id);
                rebuildSections();
            });
            listContainer.addView(hdr, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, isExpanded ? 4 : 8, 0, 0));

            if (!isExpanded) {
                continue;
            }

            final LinearLayout card = makeCard(ctx, dark);
            for (int i = 0; i < matching.size(); i++) {
                final IosgramLangCustomizer.StringEntry se = matching.get(i);
                card.addView(buildInlineEditRow(ctx, dark, se.hint(), se.key, IosgramLangCustomizer.resolveBaseDefault(se.key),
                    val -> {
                        IosgramLangCustomizer.setEntry(se, val);
                        markDirty();
                    }));
                if (i < matching.size() - 1) {
                    card.addView(makeDivider(ctx, dark), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 14, 0, 0, 0));
                }
            }
            listContainer.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));
        }

        // Extra user-defined custom keys (added manually or via dictionary search)
        final Map<String, String> extras = IosgramLangCustomizer.getExtraCustomKeys();
        if (!extras.isEmpty()) {
            addSimpleSectionTitle(ctx, dark, t("ДОБАВЛЕННЫЕ КЛЮЧИ", "CUSTOM KEYS"));
            final LinearLayout card = makeCard(ctx, dark);
            int idx = 0;
            for (Map.Entry<String, String> e : extras.entrySet()) {
                final String key = e.getKey();
                if (searching && !key.toLowerCase(Locale.ROOT).contains(q) && !e.getValue().toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                if (idx > 0) card.addView(makeDivider(ctx, dark), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 14, 0, 0, 0));
                card.addView(buildInlineEditRow(ctx, dark, key, key, IosgramLangCustomizer.resolveBaseDefault(key),
                    val -> {
                        IosgramLangCustomizer.setRawKey(key, val);
                        markDirty();
                    }));
                idx++;
                totalShown++;
            }
            if (idx > 0) {
                listContainer.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
            }
        }

        // Full bundled iOS string dictionary matches when searching (>= 2 chars)
        if (searching && searchQuery.length() >= 2) {
            final List<String[]> dictHits = IosgramLangCustomizer.searchAssetDictionary(searchQuery, 25);
            if (!dictHits.isEmpty()) {
                addSimpleSectionTitle(ctx, dark, t("ИЗ ПОЛНОГО СЛОВАРЯ ИНТЕРФЕЙСА", "MORE STRINGS FROM DICTIONARY"));
                final LinearLayout card = makeCard(ctx, dark);
                for (int i = 0; i < dictHits.size(); i++) {
                    final String dk = dictHits.get(i)[0];
                    final String dv = dictHits.get(i)[1];
                    if (i > 0) card.addView(makeDivider(ctx, dark), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 14, 0, 0, 0));
                    card.addView(buildInlineEditRow(ctx, dark, dv, dk, dv,
                        val -> {
                            IosgramLangCustomizer.setRawKey(dk, val);
                            markDirty();
                        }));
                    totalShown++;
                }
                listContainer.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
            }
        }

        if (searching && totalShown == 0) {
            final TextView emptyTv = new TextView(ctx);
            emptyTv.setTypeface(IosFonts.regular());
            emptyTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
            emptyTv.setTextColor(0xFF8E8E93);
            emptyTv.setGravity(Gravity.CENTER);
            emptyTv.setPadding(dp(16), dp(32), dp(16), dp(16));
            emptyTv.setText(t(
                "Ничего не найдено по запросу «" + searchQuery + "». Вы можете добавить любой ключ Telegram через меню «⋮».",
                "No matches for «" + searchQuery + "». You can add any Telegram string key via the «⋮» menu."
            ));
            listContainer.addView(emptyTv);
        }
    }

    private interface ValueSaver {
        void save(String newValue);
    }

    /** Clean two-column row: readable current-language name on the left + inline EditText right next to it! */
    private View buildInlineEditRow(Context ctx, boolean dark, String labelText, String key, String baseDefault, ValueSaver saver) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(8), dp(10), dp(8));

        final LinearLayout left = new LinearLayout(ctx);
        left.setOrientation(LinearLayout.VERTICAL);

        final TextView primary = new TextView(ctx);
        primary.setTypeface(IosFonts.medium());
        primary.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        primary.setTextColor(dark ? 0xFFFFFFFF : 0xFF000000);
        primary.setSingleLine(true);
        primary.setEllipsize(TextUtils.TruncateAt.END);
        primary.setText(!TextUtils.isEmpty(baseDefault) ? baseDefault : labelText);
        left.addView(primary);

        final TextView secondary = new TextView(ctx);
        secondary.setTypeface(IosFonts.regular());
        secondary.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
        secondary.setTextColor(0xFF8E8E93);
        secondary.setSingleLine(true);
        secondary.setEllipsize(TextUtils.TruncateAt.END);
        secondary.setText(labelText.equals(baseDefault) ? key : labelText);
        left.addView(secondary);

        row.addView(left, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 0.95f, 0, 0, 8, 0));

        final String existing = IosgramLangCustomizer.getCustom(key);
        final EditText input = new EditText(ctx);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setTypeface(IosFonts.regular());
        input.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        input.setTextColor(dark ? 0xFFFFFFFF : 0xFF000000);
        input.setHintTextColor(dark ? 0xFF636366 : 0xFFAEAEB2);
        input.setHint(baseDefault);
        input.setPadding(dp(10), dp(6), dp(10), dp(6));
        if (!TextUtils.isEmpty(existing)) {
            input.setText(existing);
        }
        final GradientDrawable iBg = new GradientDrawable();
        iBg.setCornerRadius(dp(10));
        iBg.setColor(dark ? 0xFF2C2C2E : 0xFFF2F2F7);
        if (!TextUtils.isEmpty(existing)) {
            iBg.setStroke(dp(1), (IosColors.accent() & 0x00FFFFFF) | 0x99000000);
        }
        input.setBackground(iBg);

        final TextView resetDot = new TextView(ctx);
        resetDot.setText("↺");
        resetDot.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        resetDot.setTextColor(IosColors.accent());
        resetDot.setGravity(Gravity.CENTER);
        resetDot.setVisibility(TextUtils.isEmpty(existing) ? View.GONE : View.VISIBLE);
        resetDot.setOnClickListener(v -> input.setText(""));

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                final String val = s != null ? s.toString() : "";
                final boolean active = !val.trim().isEmpty();
                resetDot.setVisibility(active ? View.VISIBLE : View.GONE);
                iBg.setStroke(active ? dp(1) : 0, active ? ((IosColors.accent() & 0x00FFFFFF) | 0x99000000) : 0);
                saver.save(val);
            }
        });

        row.addView(input, LayoutHelper.createLinear(0, 36, 1.05f));
        row.addView(resetDot, LayoutHelper.createLinear(28, 36, 2, 0, 0, 0));
        return row;
    }

    private void addSimpleSectionTitle(Context ctx, boolean dark, String title) {
        final TextView tv = new TextView(ctx);
        tv.setTypeface(IosFonts.semibold());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        tv.setTextColor(dark ? 0xFF98989F : 0xFF6D6D72);
        tv.setPadding(dp(8), dp(14), dp(8), dp(6));
        tv.setText(title);
        listContainer.addView(tv);
    }

    private LinearLayout makeCard(Context ctx, boolean dark) {
        final LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        final GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(18));
        g.setColor(dark ? 0xFF1C1C1E : 0xFFFFFFFF);
        card.setBackground(g);
        return card;
    }

    private View makeDivider(Context ctx, boolean dark) {
        final View v = new View(ctx);
        v.setBackgroundColor(dark ? 0xFF38383A : 0xFFE5E5EA);
        return v;
    }

    private void exportJsonToClipboard() {
        if (getParentActivity() == null) return;
        final String json = IosgramLangCustomizer.exportJson();
        final ClipboardManager cm = (ClipboardManager) getParentActivity().getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("iOSgram Custom Language", json));
            toast(t("JSON скопирован в буфер обмена", "JSON copied to clipboard"));
        }
    }

    private EditText makeIosDialogField(Context ctx, String hint, boolean multiline) {
        final boolean dark = Theme.isCurrentThemeDark();
        final EditText et = new EditText(ctx);
        et.setTypeface(IosFonts.regular());
        et.setTextSize(TypedValue.COMPLEX_UNIT_DIP, multiline ? 14 : 16);
        et.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        et.setHintTextColor(dark ? 0xFF8E8E93 : 0xFF8E8E93);
        final boolean isLower = org.telegram.ui.ios.IosStrings.isLowercaseActive();
        et.setHint(isLower ? org.telegram.ui.ios.IosStrings.lowerUiText(hint) : hint);
        if (multiline) {
            et.setMinLines(4);
            et.setMaxLines(8);
            et.setGravity(Gravity.TOP | Gravity.LEFT);
        } else {
            et.setSingleLine(true);
        }
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(dark ? 0xFF2C2C2E : 0xFFEFEFF4);
        bg.setStroke(Math.max(1, dp(0.5f)), dark ? 0x26FFFFFF : 0x16000000);
        et.setBackground(bg);
        et.setPadding(dp(14), dp(11), dp(14), dp(11));
        return et;
    }

    private void showImportJsonDialog() {
        if (getParentActivity() == null) return;
        final LinearLayout box = new LinearLayout(getParentActivity());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(4));
        final EditText et = makeIosDialogField(getParentActivity(), "{\"strings\": {\"Online\": \"тут\"}}", true);
        box.addView(et, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        final AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(t("Импорт JSON-пакета", "Import JSON Pack"));
        b.setView(box);
        b.setPositiveButton(t("Импортировать", "Import"), (d, w) -> {
            final int n = IosgramLangCustomizer.importJson(et.getText().toString());
            if (n >= 0) {
                rebuildSections();
                markDirty();
                toast(t("Импортировано строк: ", "Imported strings: ") + n);
            } else {
                toast(t("Неверный формат JSON", "Invalid JSON format"));
            }
        });
        b.setNegativeButton(t("Отмена", "Cancel"), null);
        showDialog(b.create());
    }

    private void showAddCustomKeyDialog() {
        if (getParentActivity() == null) return;
        final LinearLayout box = new LinearLayout(getParentActivity());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(4));
        final EditText keyEt = makeIosDialogField(getParentActivity(),
                t("Ключ Telegram (напр. Online или @Common.Edit)", "Telegram key (e.g. Online or @Common.Edit)"), false);
        final EditText valEt = makeIosDialogField(getParentActivity(),
                t("Новое название", "New text"), false);
        box.addView(keyEt, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        box.addView(valEt, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));

        final AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(t("Добавить ключ", "Add Custom Key"));
        b.setView(box);
        b.setPositiveButton(t("Сохранить", "Save"), (d, w) -> {
            final String k = keyEt.getText().toString().trim();
            final String v = valEt.getText().toString().trim();
            if (!k.isEmpty() && !v.isEmpty()) {
                IosgramLangCustomizer.setRawKey(k, v);
                rebuildSections();
                markDirty();
            }
        });
        b.setNegativeButton(t("Отмена", "Cancel"), null);
        showDialog(b.create());
    }

    private void confirmResetAll() {
        if (getParentActivity() == null) return;
        final AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(t("Сбросить все правки?", "Reset All Edits?"));
        b.setMessage(t("Все переименованные названия вернутся к стандартным значениям базового языка.", "All renamed labels will return to your base language defaults."));
        b.setPositiveButton(t("Сбросить", "Reset"), (d, w) -> {
            IosgramLangCustomizer.resetAll();
            rebuildSections();
            dirty = false;
            IosgramLangCustomizer.applyAndRefresh(getParentLayout());
            updateApplyButtonLabel();
            toast(t("Все правки сброшены", "All custom labels reset"));
        });
        b.setNegativeButton(t("Отмена", "Cancel"), null);
        showDialog(b.create());
    }
}
