package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import java.util.Objects;
import java.util.ArrayList;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.SimpleActionBar;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Dictation.SpeechSettingsActivity;
import org.telegram.ui.FilterCreateActivity;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.NewsActivity;
import org.telegram.ui.ios.IosCircleButtonDrawable;
import org.telegram.ui.ios.IosConfig;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosGlass;
import org.telegram.ui.ios.IosLiquidPillDrawable;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;

public class IosgramFeaturesActivity extends UniversalFragment {
    private static final int ID_ACCENT_ICONS = 11;
    private static final int ID_ACCOUNT_PROFILES = 41;
    private static final int ID_ADBLOCK = 97;
    private static final int ID_AUTOPLAY_GIF = 48;
    private static final int ID_AUTOPLAY_VIDEO = 47;
    private static final int ID_CHAR_COUNTER = 46;
    private static final int ID_CHAT_HEADER_CALL = 43;
    private static final int ID_CHAT_MENU = 8;
    private static final int ID_CONFIRM_CALLS = 2;
    private static final int ID_CONFIRM_SEND = 45;
    private static final int ID_DECOY_VAULT = 76;
    private static final int ID_DELETED_FILTER = 68;
    private static final int ID_DICTATION_134 = 9135;
    private static final int ID_DOUBLE_TAP = 44;
    private static final int ID_DOWNLOAD_BOOST = 3;
    private static final int ID_EDIT_HISTORY = 56;
    private static final int ID_EDIT_HISTORY_CLEAR = 57;
    private static final int ID_EDIT_TABS = 6;
    private static final int ID_GHOST_ONLINE = 53;
    private static final int ID_GHOST_READ = 51;
    private static final int ID_GHOST_READ_CHANNELS = 75;
    private static final int ID_GHOST_STORIES = 54;
    private static final int ID_GHOST_TYPING = 52;
    private static final int ID_HEADERS = 15;
    private static final int ID_HIDE_SECTIONS = 50;
    private static final int ID_HIDE_STORIES = 1;
    private static final int ID_HIDE_STORIES_MINI = 40;
    private static final int ID_HOLD_MENU_ONLY = 67;
    private static final int ID_HOLIDAY_EFFECTS = 64;
    private static final int ID_HOLIDAY_PREVIEW = 65;
    private static final int ID_HQ_AVATARS = 58;
    private static final int ID_INAPP_BROWSER = 5;
    private static final int ID_INAPP_VIEWER = 4;
    private static final int ID_INLINE_CALC = 66;
    private static final int ID_KEEP_DELETED = 55;
    private static final int ID_LOCAL_PREMIUM = 13;
    private static final int ID_MUSIC_BOTS = 72;
    private static final int ID_MY_HEADER = 14;
    private static final int ID_NEWS_FEED_134 = 9134;
    private static final int ID_PERF_HUD = 42;
    private static final int ID_PHOTO_HD = 49;
    private static final int ID_PROFILE_V2_135 = 9136;
    private static final int ID_RC_ENABLED = 16;
    private static final int ID_RC_FASTFLIP = 20;
    private static final int ID_RC_FILTER = 62;
    private static final int ID_RC_FLASH_COLOR = 60;
    private static final int ID_RC_FPS60 = 18;
    private static final int ID_RC_QUALITY = 17;
    private static final int ID_RC_REAR = 21;
    private static final int ID_RC_SLIDERS = 61;
    private static final int ID_RC_STAB = 19;
    private static final int ID_RC_START = 59;
    private static final int ID_RESET_TABS = 7;
    private static final int ID_SAFETY_GUARD = 98;
    private static final int ID_SEARCH_PROMPT = 71;
    private static final int ID_SETTINGS_EXPORT = 69;
    private static final int ID_SETTINGS_IMPORT = 70;
    private static final int ID_SHOW_ID = 12;
    private static final int ID_STATS_KEEP = 63;
    private static final int ID_STRICT_MTPROTO_HTTP = 99;
    private static final int ID_TAB_MENU = 10;
    private static final int ID_TAB_SWIPE = 74;
    private static final int ID_UPDATES = 9;
    private static final int ID_VOICE_SPEECH = 73;
    private static final int ID_WRAPPED = 96;
    private static final int ID_WRAPPED_AUTO_DAILY = 140;
    private static final int ID_WRAPPED_SYNC_NOW = 141;
    private static final int ID_WRAPPED_DAY = 142;
    private static final int ID_WRAPPED_WEEK = 143;
    private static final int ID_WRAPPED_MONTH = 144;
    private static final int ID_WRAPPED_DELETE = 145;
    private static final int ID_WRAPPED_AI_SETUP = 147;
    private static final int ID_SUMMARY_BANNER = 146;
    private static final int REQ_EXPORT_JSON = 9101;
    private static final int REQ_IMPORT_JSON = 9102;
    private String filterQuery = "";

    private LinearLayout inlineSearchBar;
    private EditText inlineSearchInput;
    private boolean inlineSearchVisible;

    private IosgramAccentCell cachedAccentCell;
    private IosgramAccentCell cachedBubbleCell;
    private IosgramAccentCell cachedInBubbleCell;
    private IosgramStickerSizeCell cachedStickerSizeCell;
    private boolean expandedColorsInConsolidated;

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    protected boolean onLongClick(UItem uItem, View view, int i, float f, float f2) {
        return false;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    public View createView(Context context) {
        setHasOwnBackground(true);
        this.fragmentView = super.createView(context);
        this.listView.setSections();
        this.listView.setSectionsDrawBackground(true);
        if (this.simpleActionBar != null) {
            this.simpleActionBar.createMenu().addItem(71, R.drawable.msg_search);
            this.simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity.1
                public void onItemClick(int i) {
                    if (i != -1) {
                        if (i == 71) {
                            IosgramFeaturesActivity.this.showSearchDialog();
                            return;
                        }
                        return;
                    }
                    if (IosgramFeaturesActivity.this.inlineSearchVisible || !IosgramFeaturesActivity.this.filterQuery.isEmpty()) {
                        IosgramFeaturesActivity.this.hideInlineSearch(true);
                        return;
                    }
                    IosgramFeaturesActivity.this.finishFragment();
                }
            });
        }
        setupInlineSearchBar(context);
        return this.fragmentView;
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (this.inlineSearchVisible || !this.filterQuery.isEmpty()) {
            if (invoked) {
                hideInlineSearch(true);
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }

    @Override
    public void onFragmentDestroy() {
        // Phase 8 #8: clear "новое" badges permanently after the user has visited iOSgram Settings
        IosgramHints.markFeatureBadgesSeen();
        this.inlineSearchBar = null;
        this.inlineSearchInput = null;
        this.inlineSearchVisible = false;
        this.cachedAccentCell = null;
        this.cachedBubbleCell = null;
        this.cachedInBubbleCell = null;
        this.cachedStickerSizeCell = null;
        super.onFragmentDestroy();
    }

    private void setupInlineSearchBar(Context context) {
        if (!(this.fragmentView instanceof FrameLayout)) {
            return;
        }
        final FrameLayout root = (FrameLayout) this.fragmentView;
        final boolean dark = Theme.isCurrentThemeDark();
        final LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(8), AndroidUtilities.dp(14), AndroidUtilities.dp(10) + AndroidUtilities.navigationBarHeight);
        bar.setVisibility(View.GONE);
        bar.setAlpha(0f);
        bar.setTranslationY(AndroidUtilities.dp(24));

        // Native iOS 26 Liquid Glass floating search pill + circular close button
        final BaseFragmentSimpleGlass sg = getBaseSimpleGlass();
        final LinearLayout pill = new LinearLayout(context);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setBaselineAligned(false);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(10), 0);
        final IosLiquidPillDrawable pillSpec = new IosLiquidPillDrawable(false, dark,
            dark ? 0x3828282E : 0x52FFFFFF, 22);
        Drawable pillBg = pillSpec;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && sg != null) {
            try {
                final BlurredBackgroundDrawable gpu = sg.factory.create(pill)
                    .setColorProvider(IosGlass.panel(getResourceProvider()))
                    .setRadius(AndroidUtilities.dp(22));
                pillBg = new LayerDrawable(new Drawable[]{gpu, pillSpec});
            } catch (Throwable ignore) {}
        }
        pill.setBackground(pillBg);

        final android.widget.ImageView lens = new android.widget.ImageView(context);
        lens.setImageResource(R.drawable.msg_search);
        lens.setColorFilter(dark ? 0x99EBEBF5 : 0x993C3C43, android.graphics.PorterDuff.Mode.SRC_IN);
        pill.addView(lens, LayoutHelper.createLinear(19, 19, 0, 0, 8, 0));

        final EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setBackground(null);
        input.setHint(IosgramConfig.t("Поиск", "Search"));
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        IosFonts.textViewSetTextSize(input, 1, 16.0f);
        IosFonts.textViewSetTypeface(input, IosFonts.regular());
        input.setTextColor(dark ? 0xFFFFFFFF : 0xFF000000);
        input.setHintTextColor(dark ? 0x80EBEBF5 : 0x803C3C43);
        input.setPadding(0, AndroidUtilities.dp(9), 0, AndroidUtilities.dp(9));

        final android.widget.TextView clearTextBtn = new android.widget.TextView(context);
        clearTextBtn.setText("×");
        clearTextBtn.setGravity(Gravity.CENTER);
        clearTextBtn.setTextColor(dark ? 0xFF1C1C1E : 0xFFFFFFFF);
        IosFonts.textViewSetTextSize(clearTextBtn, 1, 13.0f);
        IosFonts.textViewSetTypeface(clearTextBtn, IosFonts.semibold());
        final GradientDrawable clrBg = new GradientDrawable();
        clrBg.setShape(GradientDrawable.OVAL);
        clrBg.setColor(dark ? 0x80EBEBF5 : 0x663C3C43);
        clearTextBtn.setBackground(clrBg);
        clearTextBtn.setVisibility(View.GONE);
        clearTextBtn.setOnClickListener(v -> {
            input.setText("");
            applyFilterQuery("");
        });

        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(android.text.Editable s) {
                final String q = s == null ? "" : s.toString();
                clearTextBtn.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
                applyFilterQuery(q);
            }
        });
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                AndroidUtilities.hideKeyboard(input);
                return true;
            }
            return false;
        });

        pill.addView(input, LayoutHelper.createLinear(0, 44, 1f));
        pill.addView(clearTextBtn, LayoutHelper.createLinear(18, 18, 6, 0, 2, 0));
        bar.addView(pill, LayoutHelper.createLinear(0, 44, 1f, 0, 0, 10, 0));

        // Circular 44dp Liquid Glass × dismiss button matching iOS 26 chat search bar
        final ImageView closeBtn = new ImageView(context);
        closeBtn.setScaleType(ImageView.ScaleType.CENTER);
        closeBtn.setContentDescription(IosgramConfig.t("Закрыть поиск", "Close search"));
        final IosLiquidPillDrawable closeSpec = new IosLiquidPillDrawable(false, dark,
            dark ? 0x3828282E : 0x52FFFFFF, 22);
        Drawable closeBg = closeSpec;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && sg != null) {
            try {
                final BlurredBackgroundDrawable gpuClose = sg.factory.create(closeBtn)
                    .setColorProvider(IosGlass.panel(getResourceProvider()))
                    .setRadius(AndroidUtilities.dp(22));
                closeBg = new LayerDrawable(new Drawable[]{gpuClose, closeSpec});
            } catch (Throwable ignore) {}
        }
        closeBtn.setBackground(closeBg);
        closeBtn.setImageDrawable(new IosCircleButtonDrawable(IosCircleButtonDrawable.CLOSE, () -> Theme.isCurrentThemeDark() ? 0xFFFFFFFF : 0xFF000000));
        closeBtn.setOnClickListener(v -> hideInlineSearch(true));
        bar.setBaselineAligned(false);
        bar.addView(closeBtn, LayoutHelper.createLinear(44, 44));

        bar.setOnApplyWindowInsetsListener((v, insets) -> {
            int bottomInset = AndroidUtilities.navigationBarHeight;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                final int ime = insets.getInsets(android.view.WindowInsets.Type.ime()).bottom;
                final int nav = insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom;
                bottomInset = Math.max(ime, nav);
            } else {
                bottomInset = Math.max(bottomInset, insets.getSystemWindowInsetBottom());
            }
            v.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(8), AndroidUtilities.dp(14), AndroidUtilities.dp(10) + bottomInset);
            if (this.listView != null && this.inlineSearchVisible) {
                this.listView.setPadding(this.listView.getPaddingLeft(), this.listView.getPaddingTop(),
                    this.listView.getPaddingRight(), AndroidUtilities.dp(68) + bottomInset);
            }
            return insets;
        });

        root.addView(bar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));
        this.inlineSearchBar = bar;
        this.inlineSearchInput = input;
    }

    public void showSearchDialog() {
        if (this.inlineSearchBar == null || this.inlineSearchInput == null) {
            return;
        }
        if (this.inlineSearchVisible) {
            this.inlineSearchInput.requestFocus();
            AndroidUtilities.showKeyboard(this.inlineSearchInput);
            return;
        }
        this.inlineSearchVisible = true;
        this.inlineSearchBar.setVisibility(View.VISIBLE);
        this.inlineSearchBar.requestApplyInsets();
        this.inlineSearchBar.animate().alpha(1f).translationY(0f).setDuration(180).start();
        if (this.listView != null) {
            this.listView.setClipToPadding(false);
            this.listView.setPadding(this.listView.getPaddingLeft(), this.listView.getPaddingTop(),
                this.listView.getPaddingRight(), AndroidUtilities.dp(68) + AndroidUtilities.navigationBarHeight);
        }
        if (!this.filterQuery.equals(this.inlineSearchInput.getText().toString())) {
            this.inlineSearchInput.setText(this.filterQuery);
        }
        this.inlineSearchInput.setSelection(this.inlineSearchInput.getText().length());
        this.inlineSearchInput.requestFocus();
        AndroidUtilities.runOnUIThread(() -> {
            if (this.inlineSearchInput != null && this.inlineSearchVisible) {
                this.inlineSearchInput.requestFocus();
                AndroidUtilities.showKeyboard(this.inlineSearchInput);
            }
        }, 60L);
    }

    private void hideInlineSearch(boolean clearFilter) {
        this.inlineSearchVisible = false;
        if (this.inlineSearchInput != null) {
            AndroidUtilities.hideKeyboard(this.inlineSearchInput);
            if (clearFilter && this.inlineSearchInput.length() > 0) {
                this.inlineSearchInput.setText("");
            }
        }
        if (clearFilter && !this.filterQuery.isEmpty()) {
            applyFilterQuery("");
        }
        if (this.listView != null) {
            this.listView.setPadding(this.listView.getPaddingLeft(), this.listView.getPaddingTop(),
                this.listView.getPaddingRight(), AndroidUtilities.navigationBarHeight);
        }
        if (this.inlineSearchBar != null) {
            this.inlineSearchBar.animate().alpha(0f).translationY(AndroidUtilities.dp(24)).setDuration(150).withEndAction(() -> {
                if (!this.inlineSearchVisible && this.inlineSearchBar != null) {
                    this.inlineSearchBar.setVisibility(View.GONE);
                }
            }).start();
        }
    }

    private void applyFilterQuery(String str) {
        CharSequence charSequenceTitle;
        this.filterQuery = str == null ? "" : str.trim();
        if (this.simpleActionBar != null) {
            SimpleActionBar simpleActionBar = this.simpleActionBar;
            if (this.filterQuery.isEmpty()) {
                charSequenceTitle = title();
            } else {
                charSequenceTitle = ((Object) title()) + ": " + this.filterQuery;
            }
            simpleActionBar.setTitle(charSequenceTitle);
        }
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (this.fragmentView != null) {
            this.fragmentView.postDelayed(IosgramHints::markFeatureBadgesSeen, 1500);
        }
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(false);
    }

    public static CharSequence title() {
        return IosgramConfig.t("Функции iOSgram", "iOSgram Features");
    }

    protected CharSequence getTitle() {
        return title();
    }

    protected void fillItems(ArrayList<UItem> arrayList, UniversalAdapter universalAdapter) {
        String strT;
        String strT2;
        arrayList.add(icon(UItem.asCheck(110, IosgramConfig.t("Все настройки в одном месте", "All Settings in One Place")), R.drawable.ios_item_list_icons_settings).setChecked(IosgramConfig.consolidateSettings()));
        arrayList.add(UItem.asShadow(IosgramConfig.t("Собирает все разделы и переключатели iOSgram на этом экране, чтобы стандартные экраны настроек оставались лаконичными.", "Consolidates all iOSgram sections and switches onto this screen so standard Settings pages stay uncluttered.")));
        arrayList.add(UItem.asHeader(IosgramConfig.t("Интерфейс", "Interface")));
        int iHiddenSectionsCount = IosgramConfig.hiddenSectionsCount();
        arrayList.add(UItem.asButton(50, R.drawable.ios_item_list_icons_eyeslash, withNew(IosgramHiddenSectionsActivity.title().toString(), IosgramHints.HINT_F_HIDE_SECTIONS), iHiddenSectionsCount == 0 ? IosgramConfig.t("Нет", "None") : String.valueOf(iHiddenSectionsCount)));
        arrayList.add(icon(UItem.asCheck(12, IosgramAccountAge.title()), R.drawable.ios_item_list_icons_cake).setChecked(IosgramAccountAge.enabled()));
        arrayList.add(icon(UItem.asCheck(74, IosgramConfig.t("Свайп между вкладками", "Swipe Between Tabs")), R.drawable.ios_item_list_icons_multiple).setChecked(IosgramConfig.isTabSwipeEnabled()));
        arrayList.add(icon(UItem.asCheck(64, IosgramConfig.t("Праздничные эффекты", "Holiday Effects")), R.drawable.ios_item_list_icons_appearance).setChecked(IosgramConfig.holidayEffectsEnabled()));
        if (IosgramConfig.holidayEffectsEnabled()) {
            arrayList.add(UItem.asButton(65, R.drawable.ios_item_list_icons_view, IosgramConfig.t("Эффект", "Seasonal Effect"), IosgramHolidayView.previewModeName(IosgramHolidayView.previewMode())));
            if (IosgramHolidayView.previewMode() != IosgramHolidayView.EFFECT_AUTO) {
                arrayList.add(UItem.asButton(105, R.drawable.ios_item_list_icons_folder, IosgramConfig.t("Где показывать", "Display Area"), IosgramHolidayView.placementName(IosgramHolidayView.placement())));
            }
        }
        arrayList.add(UItem.asShadow(IosgramConfig.t("ID и дата регистрации видны в профиле: удержите имя пользователя (@…) — в меню будет «Скопировать ID» и примерная дата регистрации. «Праздничные эффекты» включают композиции в шапке (не перекрывая кнопки) и на фоне чатов позади сообщений: Новый год (гирлянда и снежинки), 14 февраля (сердечки), 8 Марта (цветы и мимоза), Весна (сакура), Лето (светлячки), 1 сентября / Осень (листопад) и Хэллоуин (паутина, паучок, тыквы, привидения, летучие мыши).", "ID and join date are in the profile: hold the username (@…) — the menu has «Copy ID» and the approximate join date. «Holiday Effects» render top-edge header accents (clear of buttons) and ambient chat backgrounds behind messages: New Year (garland & snowflakes), Feb 14 (hearts), March 8 (flowers & mimosa), Spring (sakura), Summer (fireflies), Sep 1 / Autumn (falling leaves), and Halloween (cobwebs, spider, pumpkins, ghosts, bats).")));
        arrayList.add(UItem.asHeader(IosgramConfig.t("Браузер и защита", "Browser & Protection")));
        arrayList.add(icon(UItem.asCheck(97, IosgramConfig.t("Блокировщик рекламы в браузере", "Built-in Browser AdBlock")), R.drawable.ios_item_list_icons_noads).setChecked(IosgramAdBlock.enabled()));
        arrayList.add(icon(UItem.asCheck(98, IosgramConfig.t("Проверка ссылок и файлов на угрозы", "Scan Chat Links & Files for Risks")), R.drawable.ios_item_list_icons_antispam).setChecked(IosgramSafetyGuard.enabled()));
        arrayList.add(UItem.asShadow(IosgramConfig.t("Рекламные и трекинговые скрипты блокируются во встроенном браузере iOSgram, а подозрительные ссылки и вложения отмечаются предупреждением прямо в чате.", "Ad and tracker scripts are blocked in the built-in iOSgram browser, and suspicious links or attachments get an inline warning in chats.")));
        if (UserConfig.getActivatedAccountsCount() > 1 || IosgramAccountProfiles.enabled()) {
            arrayList.add(UItem.asHeader(IosgramConfig.t("Аккаунты", "Accounts")));
            arrayList.add(icon(UItem.asCheck(41, IosgramConfig.t("Свои настройки у аккаунта", "Settings per Account")), R.drawable.ios_item_list_icons_multiple).setChecked(IosgramAccountProfiles.enabled()));
            arrayList.add(UItem.asShadow(IosgramConfig.t("У каждого аккаунта свои настройки приложения: тема и ночной режим, цвета, оформление iOS, локальный Premium, переключатели iOSgram. Сеть, прокси и обновления общие. При переключении на аккаунт с другими настройками приложение перезапустится.", "Every account keeps its own app settings: theme and night mode, colours, iOS appearance, local Premium, iOSgram switches. Network, proxy and updates stay shared. Switching to an account with different settings restarts the app.")));
        }
        arrayList.add(UItem.asHeader(IosgramConfig.t("Меню", "Menus")));
        arrayList.add(UItem.asButton(8, R.drawable.ios_item_list_icons_messages, withNew(IosgramConfig.t("Меню чата", "Chat Menu"), IosgramHints.HINT_CHAT_MENU_EDIT)));
        arrayList.add(UItem.asButton(10, R.drawable.ios_item_list_icons_multiple, IosgramChatMenuActivity.tabMenuTitle()));
        arrayList.add(UItem.asShadow(IosgramConfig.t("«Меню чата» — действия по удержанию чата в списке (статистика, экспорт чата, архив, очистить…). «Меню вкладок» — своё меню у каждой вкладки внизу (звонки, контакты, чаты, настройки, профиль, музыка) по удержанию; боты и ссылки — в меню «Чаты».", "«Chat Menu» — actions when you hold a chat (statistics, download, archive, clear…). «Tab Menus» — every bottom tab (calls, contacts, chats, settings, profile, music) has its own hold menu; bots and links live in the «Chats» one.")));
        arrayList.add(UItem.asHeader(IosgramConfig.t("Локальный Premium", "Local Premium")));
        arrayList.add(icon(UItem.asCheck(13, IosgramConfig.t("Локальный Premium", "Local Premium")), R.drawable.ios_item_list_icons_premium).setChecked(IosgramLocalPremium.enabled()));
        TLRPC.User currentUser = UserConfig.getInstance(this.currentAccount).getCurrentUser();
        if (currentUser != null && currentUser.premium) {
            strT = IosgramConfig.t("У вас настоящая подписка Telegram Premium — локальный режим не нужен и выключается сам.", "You have a real Telegram Premium subscription — the local mode isn't needed and turns itself off.");
        } else {
            strT = IosgramConfig.t("Включает на этом устройстве всё, что Telegram Premium решает в самом приложении: премиум-эмодзи и стикеры у вас в панелях, иконки, лимиты в интерфейсе. Видно только вам — сервер об этом не знает, поэтому отправка премиум-эмодзи другим, эмодзи-статус и цвета профиля для других не заработают. При покупке настоящего Premium режим выключится сам.", "Turns on, on this device, everything Telegram Premium decides inside the app: premium emoji and stickers in your panels, icons, UI limits. Only you see it — the server doesn't know, so sending premium emoji to others, emoji status and profile colours for others won't work. Turns itself off when you buy real Premium.");
        }
        arrayList.add(UItem.asShadow(strT));
        arrayList.add(UItem.asHeader(IosgramConfig.t("Шапка профиля", "Profile Header")));
        arrayList.add(icon(UItem.asCheck(15, IosgramConfig.t("Свои шапки профилей", "Custom Profile Headers")), R.drawable.ios_item_list_icons_wallpaper).setChecked(IosgramLocalPremium.headersEnabled()));
        if (IosgramLocalPremium.headersEnabled()) {
            arrayList.add(UItem.asButton(14, R.drawable.ios_item_list_icons_photo, IosgramConfig.t("Моя шапка профиля", "My Profile Header"), IosgramLocalPremium.hasHeader(UserConfig.getInstance(this.currentAccount).getClientUserId()) ? IosgramConfig.t("Своя", "Custom") : IosgramConfig.t("Нет", "None")));
            arrayList.add(UItem.asShadow((CharSequence) null));
            arrayList.add(UItem.asHeader(IosgramConfig.t("Затемнение шапки", "Header Dimming")));
            arrayList.add(UItem.asIntSlideView(1, 0, IosgramLocalPremium.headerDim(), 100, new Utilities.CallbackReturn() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda9
                public final Object run(Object obj) {
                    return IosgramFeaturesActivity.lambda_fillItems_3((Integer) obj);
                }
            }, new Utilities.Callback() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda10
                public final void run(Object obj) {
                    IosgramLocalPremium.setHeaderLook(((Integer) obj).intValue(), IosgramLocalPremium.headerBlur());
                }
            }));
            arrayList.add(UItem.asHeader(IosgramConfig.t("Размытие шапки", "Header Blur")));
            arrayList.add(UItem.asIntSlideView(1, 0, IosgramLocalPremium.headerBlur(), 100, new Utilities.CallbackReturn() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda12
                public final Object run(Object obj) {
                    return IosgramFeaturesActivity.lambda_fillItems_5((Integer) obj);
                }
            }, new Utilities.Callback() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda13
                public final void run(Object obj) {
                    IosgramLocalPremium.setHeaderLook(IosgramLocalPremium.headerDim(), ((Integer) obj).intValue());
                }
            }));
        }
        arrayList.add(UItem.asShadow(IosgramConfig.t("Любая картинка в шапке профиля — своего и чужих (в чужом профиле: ⋯ → «Своя шапка профиля»), одна на человека. Видно только на этом устройстве, Premium не нужен.", "Any picture as a profile header — yours and other people's (in their profile: ⋯ → «Custom Profile Header»), one per person. Visible only on this device, no Premium needed.")));
        arrayList.add(UItem.asHeader(IosgramConfig.t("Режим призрака", "Ghost Mode")));
        arrayList.add(icon(UItem.asCheck(51, withNew(IosgramConfig.t("Не читать личные чаты", "Don't Read Private Chats"), IosgramHints.HINT_F_GHOST)), R.drawable.ios_item_list_icons_eyeslash).setChecked(IosgramGhost.noRead()));
        arrayList.add(icon(UItem.asCheck(75, IosgramConfig.t("Не читать группы и каналы", "Don't Read Groups & Channels")), R.drawable.ios_item_list_icons_eyeslash).setChecked(IosgramGhost.noReadChannels()));
        arrayList.add(icon(UItem.asCheck(52, withNew(IosgramConfig.t("Скрыть «печатает»", "Hide «typing»"), IosgramHints.HINT_F_GHOST)), R.drawable.ios_item_list_icons_messages).setChecked(IosgramGhost.noTyping()));
        arrayList.add(icon(UItem.asCheck(53, withNew(IosgramConfig.t("Скрыть «в сети»", "Hide «online»"), IosgramHints.HINT_F_GHOST)), R.drawable.ios_item_list_icons_lastseen).setChecked(IosgramGhost.noOnline()));
        arrayList.add(icon(UItem.asCheck(54, withNew(IosgramConfig.t("Истории незаметно", "Stealth Stories"), IosgramHints.HINT_F_GHOST)), R.drawable.ios_item_list_icons_stories).setChecked(IosgramGhost.noStories()));
        arrayList.add(UItem.asShadow(IosgramConfig.t("Собеседники не видят, что вы читаете, печатаете или в сети, пока вы пользуетесь этим телефоном. Telegram на компьютере или в браузере в том же аккаунте этих настроек не знает — открытый там, он покажет вас «в сети» как обычно. «Прочитано»: собеседник видит одну галочку, прослушанные голосовые и кружки тоже не отмечаются; как только вы сами напишете в чат, Telegram отметит его прочитанным. «В сети»: время «был(а)» не обновляется. Истории: автор не увидит вас среди зрителей.", "Others don't see you read, type or be online while you use this phone. Telegram on a computer or in a browser on the same account doesn't know these settings — when open there, it shows you «online» as usual. Read receipts: the other side sees one tick, played voice and video messages aren't reported either; once you write in the chat, Telegram marks it read. Online: your «last seen» doesn't update. Stories: the author won't see you among viewers.")));
        arrayList.add(UItem.asHeader(IosgramConfig.t("Сообщения", "Messages")));
        arrayList.add(UItem.asButton(44, R.drawable.ios_item_list_icons_hand, withNew(IosgramConfig.t("Двойное нажатие", "Double Tap"), IosgramHints.HINT_F_DOUBLE_TAP), IosgramConfig.doubleTapActionName(IosgramConfig.doubleTapAction())));
        arrayList.add(icon(UItem.asCheck(67, IosgramConfig.t("Меню только по удержанию", "Context Menu on Hold Only")), R.drawable.ios_item_list_icons_messages).setChecked(IosgramConfig.holdMenuOnly()));
        arrayList.add(icon(UItem.asCheck(66, IosgramConfig.t("Вычисления в поле ввода", "Inline Input Calculations")), R.drawable.ios_item_list_icons_richtext).setChecked(IosgramConfig.inlineCalcEnabled()));
        if (IosgramConfig.inlineCalcEnabled()) {
            arrayList.add(UItem.asButton(106, R.drawable.ios_item_list_icons_language, IosgramConfig.t("Страна и валюта", "Country & Currency"), IosgramInlineCalc.countryShortValue()));
        }
        arrayList.add(icon(UItem.asCheck(45, withNew(IosgramConfig.t("Подтверждать отправку", "Confirm Sending"), IosgramHints.HINT_F_CONFIRM_SEND)), R.drawable.ios_item_list_icons_checkbox).setChecked(IosgramConfig.confirmSendMedia()));
        arrayList.add(icon(UItem.asCheck(46, withNew(IosgramConfig.t("Счётчик символов", "Character Counter"), IosgramHints.HINT_F_CHAR_COUNTER)), R.drawable.ios_item_list_icons_tag).setChecked(IosgramConfig.inputCharCounter()));
        arrayList.add(UItem.asShadow(IosgramConfig.t("«Вычисления в поле ввода» подсказывают результат выражений («145 * 18 =»), единиц измерения («5 миль в км», «98.6 F в C») и часовых поясов («15:30 NY в МСК») прямо над строкой ввода — нажмите на подсказку, чтобы вставить ответ. «Меню только по удержанию» отключает всплывающее меню по одиночному касанию сообщения.", "«Inline Input Calculations» evaluate math («145 * 18 =»), units («5 miles in km», «98.6 F in C») and time zones («15:30 NY in MSK») right above the message field — tap the pill to insert the result. «Context Menu on Hold Only» prevents single-tap bubble menus.")));
        arrayList.add(UItem.asHeader(IosgramConfig.t("Удалённые и правки", "Deleted and Edited")));
        arrayList.add(icon(UItem.asCheck(55, withNew(IosgramConfig.t("Сохранять удалённые", "Keep Deleted Messages"), IosgramHints.HINT_F_KEEP_DELETED)), R.drawable.ios_item_list_icons_delete).setChecked(IosgramDeleted.enabled()));
        if (IosgramDeleted.enabled()) {
            arrayList.add(UItem.asButton(68, R.drawable.ios_item_list_icons_messages, IosgramConfig.t("Чаты для сохранения", "Chats to Save"), IosgramDeleted.filterSummary(this.currentAccount)));
        }
        arrayList.add(icon(UItem.asCheck(56, withNew(IosgramConfig.t("История правок", "Edit History"), IosgramHints.HINT_F_EDIT_HISTORY)), R.drawable.ios_item_list_icons_clock).setChecked(IosgramEditHistory.enabled()));
        if (IosgramEditHistory.enabled()) {
            arrayList.add(UItem.asButton(57, IosgramConfig.t("Очистить историю правок", "Clear Edit History")).red());
        }
        arrayList.add(UItem.asShadow(IosgramConfig.t("Работает только на этом устройстве и для сообщений, которые уже успели сюда прийти. «Сохранять удалённые» — если собеседник или админ удалит сообщение, оно останется у вас с пометкой «удалено» у времени; то, что вы удаляете сами в этом приложении, удаляется как обычно. «История правок» — до изменения сообщения запоминается прежний текст; посмотреть: долгое нажатие на сообщение с пометкой «изменено» → «История правок».", "Works on this device only and for messages that have already arrived here. «Keep Deleted Messages»: if someone or an admin deletes a message, it stays with a «deleted» mark next to the time; what you delete yourself in this app is deleted as usual. «Edit History» remembers the previous text before a message is edited; to view it, long-press an «edited» message → «Edit History».")));
        arrayList.add(UItem.asHeader(IosgramConfig.t("Медиа", "Media")));
        arrayList.add(UItem.asButton(ID_MUSIC_BOTS, R.drawable.ios_item_list_icons_play, IosgramMusicSourcesActivity.title(), IosgramMusicSourcesActivity.summary()));
        arrayList.add(icon(UItem.asCheck(49, withNew(IosgramConfig.t("Фото в HD", "Photos in HD"), IosgramHints.HINT_F_MEDIA)), R.drawable.ios_item_list_icons_photo).setChecked(SharedConfig.photoHighQualityDefault));
        arrayList.add(icon(UItem.asCheck(58, withNew(IosgramConfig.t("HD-аватары", "HD Avatars"), IosgramHints.HINT_F_HQ_AVATARS)), R.drawable.ios_item_list_icons_profile).setChecked(IosgramConfig.hqAvatars()));
        // Phase 8 #8: removed duplicate autoplay toggles (id 47/48) already provided in stock Telegram settings
        arrayList.add(UItem.asShadow(IosgramConfig.t("«Фото в HD» — фото отправляются в высоком качестве (до 2560 пикс.), пока вы не переключите HD в редакторе; без сжатия совсем — «Отправить как файл» в меню вложений. «HD-аватары» — в списке чатов грузятся большие аватары (640 пикс. вместо 160): чётче на экранах с высокой плотностью, но больше трафика и памяти.", "«Photos in HD» sends photos in high quality (up to 2560 px) until you switch HD off in the editor; fully uncompressed — «Send as File» in the attachment menu. «HD Avatars» loads big avatars (640 px instead of 160) in the chat list: sharper on dense screens, but more traffic and memory.")));
        arrayList.add(UItem.asHeader(IosgramConfig.t("Видеосообщения (кружки)", "Video Messages")));
        arrayList.add(icon(UItem.asCheck(16, IosgramConfig.t("Своя камера iOSgram", "iOSgram Camera")), R.drawable.ios_item_list_icons_video).setChecked(IosgramRoundCamera.enabled()));
        if (IosgramRoundCamera.enabled()) {
            arrayList.add(UItem.asButton(17, R.drawable.ios_item_list_icons_photo, IosgramConfig.t("Качество", "Quality"), IosgramRoundCamera.qualityName(IosgramRoundCamera.quality())));
            arrayList.add(icon(UItem.asCheck(20, IosgramConfig.t("Мгновенный переворот", "Instant Flip")), R.drawable.ios_item_list_icons_speed).setChecked(IosgramRoundCamera.fastFlip()));
            arrayList.add(icon(UItem.asCheck(19, IosgramConfig.t("Стабилизация", "Stabilization")), R.drawable.ios_item_list_icons_hand).setChecked(IosgramRoundCamera.stabilization()));
            arrayList.add(icon(UItem.asCheck(18, IosgramConfig.t("60 кадров/с", "60 fps")), R.drawable.ios_item_list_icons_play).setChecked(IosgramRoundCamera.fps60()));
            arrayList.add(UItem.asButton(59, R.drawable.ios_item_list_icons_view, IosgramConfig.t("Камера при запуске", "Start Camera"), IosgramRoundCamera.startCameraName(IosgramRoundCamera.startCamera())));
            arrayList.add(UItem.asButton(62, R.drawable.ios_item_list_icons_wallpaper, IosgramConfig.t("Фильтр", "Filter"), IosgramRoundCamera.filterName(IosgramRoundCamera.filter())));
            arrayList.add(UItem.asButton(60, R.drawable.ios_item_list_icons_appearance, IosgramConfig.t("Цвет фронтальной вспышки", "Front Flash Color"), IosgramRoundCamera.flashColorName(IosgramRoundCamera.flashColorIndex())));
            arrayList.add(icon(UItem.asCheck(61, IosgramConfig.t("Ползунки зума и экспозиции", "Zoom & Exposure Sliders")), R.drawable.ios_item_list_icons_settings).setChecked(IosgramRoundCamera.sliders()));
        }
        if (IosgramRoundCamera.enabled()) {
            strT2 = IosgramConfig.t("Кружки снимаются через собственный конвейер Camera2: выше разрешение и битрейт, ровная частота кадров, автофокус для видео. «Мгновенный переворот» заранее открывает обе камеры, если телефон умеет держать их одновременно, — тогда переворот без паузы. 60 кадров/с — только если камера это поддерживает. Во время съёмки: двойное касание кружка — переворот камеры, кнопка фильтра у вспышки — следующий фильтр, долгое нажатие на вспышку — её цвет; ползунок под кружком — плавный зум (держится, не прыгает обратно), справа — экспозиция.", "Video messages are recorded through iOSgram's own Camera2 pipeline: higher resolution and bitrate, steady frame rate, video autofocus. «Instant Flip» opens both cameras in advance when the phone can keep them open together, so flipping has no pause. 60 fps only where the camera supports it. While recording: double-tap the circle to flip the camera, the filter button next to the flash picks the next filter, long-press the flash to change its colour; the slider under the circle is a steady zoom (it stays put), the one on the right is exposure.");
        } else {
            strT2 = IosgramConfig.t("Выключено — кружки снимаются как в обычном Telegram.", "Off — video messages are recorded as in stock Telegram.");
        }
        arrayList.add(UItem.asShadow(strT2));
        arrayList.add(UItem.asHeader(IosgramConfig.t("Звонки", "Calls")));
        arrayList.add(icon(UItem.asCheck(2, IosgramConfig.t("Подтверждать звонки", "Confirm Calls")), R.drawable.ios_item_list_icons_phone).setChecked(IosgramConfig.confirmCalls()));
        arrayList.add(UItem.asButton(43, R.drawable.ios_item_list_icons_add, withNew(IosgramConfig.t("Своя кнопка в чате", "Custom Chat Button"), IosgramHints.HINT_F_HEADER_BTN), IosgramConfig.chatHeaderButtonName(IosgramConfig.chatHeaderButton())));
        arrayList.add(UItem.asShadow(IosgramConfig.t("«Подтверждать звонки» — перед аудио- и видеозвонком спросит «Позвонить?». «Своя кнопка в чате» — круглая кнопка слева от аватара в шапке чата для действия, которым вы пользуетесь чаще всего; в меню чата это действие больше не дублируется.", "«Confirm Calls» asks «Call?» before a voice or video call. «Custom Chat Button» is a round button left of the avatar in the chat header for the action you use most; it is no longer repeated in the chat menu.")));
        arrayList.add(UItem.asHeader(IosgramConfig.t("Приложение", "App")));
        arrayList.add(UItem.asButton(9, R.drawable.ios_item_list_icons_update, withNew(IosgramConfig.t("Обновление ПО", "Software Update"), IosgramHints.HINT_FEATURES_UPDATES)));
        arrayList.add(UItem.asButton(69, R.drawable.ios_item_list_icons_upload, IosgramConfig.t("Экспорт настроек iOSgram", "Export iOSgram Settings")));
        arrayList.add(UItem.asButton(70, R.drawable.ios_item_list_icons_download, IosgramConfig.t("Импорт настроек iOSgram", "Import iOSgram Settings")));
        arrayList.add(UItem.asShadow(IosgramConfig.t("Обновления iOSgram с проверкой SHA-256 и резервное копирование всех настроек в JSON.", "SHA-256 verified iOSgram updates and full JSON settings backup/restore.")));
        if (this.cachedAccentCell == null && getContext() != null) {
            this.cachedAccentCell = new IosgramAccentCell(getContext(), this);
        }
        if (this.cachedBubbleCell == null && getContext() != null) {
            this.cachedBubbleCell = new IosgramAccentCell(getContext(), this, true, false);
        }
        if (this.cachedInBubbleCell == null && getContext() != null) {
            this.cachedInBubbleCell = new IosgramAccentCell(getContext(), this, true, true);
        }
        if (this.cachedStickerSizeCell == null && getContext() != null) {
            this.cachedStickerSizeCell = new IosgramStickerSizeCell(getContext(), getResourceProvider(), () -> {
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
            });
        }
        if (IosgramConfig.consolidateSettings()) {
            arrayList.add(UItem.asHeader(IosgramConfig.t("Каталоги и сервисы", "Catalogs & Services")));
            arrayList.add(UItem.asButton(111, R.drawable.ios_item_list_icons_play, IosgramMyMusicActivity.title()));
            arrayList.add(UItem.asButton(112, R.drawable.ios_item_list_icons_sticker, IosgramStickerCatalogActivity.title()));
            if (!IosgramConfig.sectionHidden(IosgramConfig.SECTION_GIFTS)) {
                arrayList.add(UItem.asButton(113, R.drawable.ios_item_list_icons_gift, IosgramGiftCatalogActivity.title()));
            }
            arrayList.add(UItem.asButton(114, R.drawable.ios_item_list_icons_channel, IosgramConfig.t("Лента новостей каналов", "Channel News Feed")));
            arrayList.add(UItem.asButton(115, R.drawable.ios_item_list_icons_privacy, IosgramHiddenChatsSetupActivity.title()));
            arrayList.add(UItem.asShadow(null));

            arrayList.add(UItem.asHeader(IosgramConfig.t("Сеть и прокси", "Network & Proxy")));
            arrayList.add(UItem.asButton(127, R.drawable.ios_item_list_icons_data, IosgramWsProxyActivity.title(),
                IosgramWsProxy.isRunning() ? IosgramConfig.t("Вкл.", "On") : IosgramConfig.t("Выкл.", "Off")));
            arrayList.add(icon(UItem.asCheck(128, IosgramConfig.t("Отключать прокси при VPN", "Disable Proxy on VPN")),
                R.drawable.ios_item_list_icons_privacy).setChecked(IosgramVpnProxyGuard.enabled()));
            arrayList.add(UItem.asButton(129, R.drawable.ios_item_list_icons_link, IosgramByeDpiActivity.title(),
                IosgramDpiBypass.shortStatusLabel()));
            arrayList.add(UItem.asShadow(IosgramConfig.t(
                "WS-прокси, защита от конфликта с VPN (перенесены из «Прокси») и встроенный обход блокировок ByeDPI для музыки и внешних HTTPS-запросов.",
                "WS-Proxy, VPN proxy conflict guard (moved from Proxy settings), and embedded ByeDPI bypass for music and external HTTPS requests.")));

            arrayList.add(UItem.asHeader(IosgramConfig.t("Язык и речь", "Language & Speech")));
            final int lm = IosgramConfig.getLowercaseMode();
            final String lmVal = lm == 2 ? IosgramConfig.t("Все строчные", "All lowercase")
                : lm == 1 ? IosgramConfig.t("Предложение", "Sentence")
                : IosgramConfig.t("Выкл.", "Off");
            arrayList.add(UItem.asButton(117, R.drawable.ios_item_list_icons_richtext, IosgramConfig.t("Строчные буквы", "Lowercase UI"), lmVal));
            arrayList.add(UItem.asButton(118, R.drawable.ios_item_list_icons_language, IosgramConfig.t("Свой язык (быстрый редактор)", "Custom Language (Quick Editor)"), IosgramLangCustomizer.summaryBadge()));
            arrayList.add(UItem.asButton(119, R.drawable.ios_item_list_icons_microphone, IosgramConfig.t("Голос в текст", "Speech to Text")));
            arrayList.add(UItem.asShadow(null));

            arrayList.add(UItem.asHeader(IosgramConfig.t("Интерфейс iOS", "iOS Interface")));
            arrayList.add(icon(UItem.asCheck(120, IosgramConfig.t("Вкладки App Store 13.3", "App Store 13.3 Tabs")), R.drawable.ios_item_list_icons_folder).setChecked(org.telegram.ui.ios.IosConfig.appStoreTabBar()));
            arrayList.add(icon(UItem.asCheck(121, IosgramConfig.t("Профиль v2 (новый экран)", "Profile v2 (New Screen)")), R.drawable.ios_item_list_icons_profile).setChecked(org.telegram.ui.ios.IosConfig.profileV2()));
            arrayList.add(icon(UItem.asCheck(148, IosgramConfig.t("Декоративные подарки в профиле", "Decorative Profile Gifts")), R.drawable.ios_item_list_icons_gift).setChecked(org.telegram.ui.ios.IosConfig.profileV2DecorativeGifts()));
            arrayList.add(icon(UItem.asCheck(149, IosgramConfig.t("Цвет шапки из фото профиля", "Header Color from Profile Photo")), R.drawable.ios_item_list_icons_appearance).setChecked(org.telegram.ui.ios.IosConfig.profileV2PhotoColor()));
            arrayList.add(icon(UItem.asCheck(122, IosgramConfig.t("Жирный шрифт", "Bold Text")), R.drawable.ios_item_list_icons_richtext).setChecked(org.telegram.ui.ios.IosConfig.boldText()));
            arrayList.add(icon(UItem.asCheck(123, IosgramConfig.t("Камера в галерее по нажатию", "Gallery Camera on Tap")), R.drawable.ios_item_list_icons_photo).setChecked(org.telegram.ui.ios.IosConfig.lazyAttachCamera()));
            arrayList.add(UItem.asButton(124, R.drawable.ios_item_list_icons_view, IosgramConfig.t("Масштаб интерфейса", "Interface Scale"), org.telegram.ui.ios.IosUiScale.label(org.telegram.ui.ios.IosUiScale.storedMode(ApplicationLoader.applicationContext))));
            arrayList.add(UItem.asButton(125, R.drawable.ios_item_list_icons_appearance, IosgramMaterialActivity.title(), IosgramMaterial.name(IosgramMaterial.get())));
            arrayList.add(icon(UItem.asCheck(126, IosgramConfig.t("Значки в цвет акцента", "Accent-Colored Icons")), R.drawable.ios_item_list_icons_icons).setChecked(IosgramAccent.accentIcons()));
            arrayList.add(UItem.asButton(130, R.drawable.ios_item_list_icons_richtext, IosgramConfig.t("Шрифт сообщений", "Message Font"),
                IosgramConfig.serifMessageFontEnabled() ? "New York" : IosgramConfig.t("По умолчанию", "Default")));
            arrayList.add(icon(UItem.asCheck(131, IosgramConfig.t("Сообщения в пузырях", "Bubble Mode")), R.drawable.ios_item_list_icons_messages).setChecked(IosgramConfig.bubbleModeEnabled()));
            arrayList.add(UItem.asShadow(null));

            if (IosgramAccent.available() && this.cachedAccentCell != null) {
                arrayList.add(UItem.asHeader(IosgramConfig.t("Цвет акцента и пузырей", "Accent & Bubble Colors")));
                arrayList.add(UItem.asCustom(132, this.cachedAccentCell));
                arrayList.add(UItem.asButton(133, R.drawable.ios_item_list_icons_appearance,
                    IosgramConfig.t("Цвета сообщений и тема", "Message Colors & Theme"),
                    this.expandedColorsInConsolidated ? IosgramConfig.t("Скрыть", "Hide") : IosgramConfig.t("Показать", "Show")));
                if (this.expandedColorsInConsolidated) {
                    if (this.cachedBubbleCell != null) {
                        arrayList.add(UItem.asCustom(134, this.cachedBubbleCell));
                    }
                    if (this.cachedInBubbleCell != null) {
                        arrayList.add(UItem.asCustom(135, this.cachedInBubbleCell));
                    }
                    arrayList.add(UItem.asButton(136, R.drawable.ios_item_list_icons_photo,
                        IosgramConfig.t("Тема из картинки", "Theme from Image")));
                }
                arrayList.add(UItem.asShadow(IosgramConfig.t(
                    "Все настройки акцента, исходящих/входящих пузырей и подбора темы по фото перенесены сюда из «Оформление».",
                    "Accent color, outgoing/incoming bubble tints, and photo theme extraction are consolidated here from Appearance.")));
            }
            if (this.cachedStickerSizeCell != null) {
                arrayList.add(UItem.asHeader(IosgramConfig.t("Размер стикеров", "Sticker Size")));
                arrayList.add(UItem.asCustom(137, this.cachedStickerSizeCell));
                arrayList.add(UItem.asShadow(IosgramConfig.t(
                    "Регулирует размер стикеров в чатах. При выключении «Все настройки iOSgram здесь» все эти разделы вернутся в стандартные экраны Telegram.",
                    "Adjusts sticker size inside chats. Turning off «Consolidate iOSgram Settings» moves these sections back to standard Telegram screens.")));
            }
        }
        arrayList.add(UItem.asHeader(IosgramConfig.t("Загрузка", "Downloads")));
        arrayList.add(icon(UItem.asCheck(3, IosgramConfig.t("Ускорить загрузку", "Faster Downloads")), R.drawable.ios_item_list_icons_speed).setChecked(IosgramConfig.downloadBoost()));
        arrayList.add(UItem.asShadow(IosgramConfig.t("Файлы скачиваются крупными частями в несколько потоков, как в Telegram Premium. Сервер может ограничивать скорость аккаунтам без Premium — тогда прирост будет меньше.", "Files download in larger parts over several connections, as with Telegram Premium. The server may still limit speed for accounts without Premium, so the gain can be smaller.")));
        arrayList.add(UItem.asHeader(IosgramConfig.t("Статистика", "Statistics")));
        final int wrappedDefaultYear = IosgramWrappedSheet.defaultWrappedYear();
        final IosgramWrappedStore wrappedStore = IosgramWrappedStore.getInstance(this.currentAccount);
        final IosgramWrappedStore.SyncState wrappedSync = wrappedStore.getSyncState();
        final long wrappedBytes = wrappedStore.getStorageSizeBytes();
        final int wrappedDays = wrappedStore.getTotalTrackedDays();
        arrayList.add(UItem.asButton(ID_WRAPPED_DAY, R.drawable.ios_item_list_icons_stats, IosgramConfig.t("Сводка дня", "Daily Summary")));
        arrayList.add(UItem.asButton(ID_WRAPPED_WEEK, R.drawable.ios_item_list_icons_stats, IosgramConfig.t("Сводка недели", "Weekly Summary")));
        arrayList.add(UItem.asButton(ID_WRAPPED_MONTH, R.drawable.ios_item_list_icons_stats, IosgramConfig.t("Сводка месяца", "Monthly Summary")));
        arrayList.add(UItem.asButton(96, R.drawable.ios_item_list_icons_premium, IosgramConfig.t("Итоги года", "Year in Review"), String.valueOf(wrappedDefaultYear)));
        final int aiKeys = IosgramWrappedSecrets.configuredLlmCount();
        arrayList.add(UItem.asButton(ID_WRAPPED_AI_SETUP, R.drawable.ios_item_list_icons_aitools,
            IosgramConfig.t("ИИ-итоги и приватность", "AI Wrapped & Privacy"),
            aiKeys > 0 ? IosgramConfig.t("ключей: ", "keys: ") + aiKeys : IosgramConfig.t("локально", "local")));
        arrayList.add(icon(UItem.asCheck(63, IosgramConfig.t("Сохранять историю для статистики", "Keep History for Statistics")), R.drawable.ios_item_list_icons_stats).setChecked(IosgramDialogStats.keepHistory()));
        arrayList.add(icon(UItem.asCheck(ID_SUMMARY_BANNER, IosgramConfig.t("Утренний баннер сводок", "Morning Summary Banner")), R.drawable.ios_item_list_icons_view).setChecked(IosgramSummaryBanner.isEnabled()));
        arrayList.add(icon(UItem.asCheck(ID_WRAPPED_AUTO_DAILY, IosgramConfig.t("Ежедневный фоновый сбор", "Automatic Daily Collection")), R.drawable.ios_item_list_icons_clock).setChecked(IosgramWrappedStore.isAutoDailySyncEnabled()));
        final String syncVal;
        if (wrappedSync != null && wrappedSync.running) {
            syncVal = IosgramConfig.t("идёт (", "syncing (") + wrappedSync.dialogsDone + "/" + Math.max(wrappedSync.dialogsDone, wrappedSync.dialogsTotal) + ")";
        } else if (wrappedDays > 0) {
            syncVal = wrappedDays + IosgramConfig.t(" дн.", " d");
        } else {
            syncVal = IosgramConfig.t("обновить", "sync");
        }
        arrayList.add(UItem.asButton(ID_WRAPPED_SYNC_NOW, R.drawable.ios_item_list_icons_update,
            (wrappedSync != null && wrappedSync.running)
                ? IosgramConfig.t("Пауза сбора сводок", "Pause Summary Sync")
                : IosgramConfig.t("Собрать данные в фоне", "Sync Data in Background"),
            syncVal));
        arrayList.add(icon(UItem.asCheck(101, IosgramConfig.t("Показать в настройках (отладка)", "Show in Settings (Debug)")), R.drawable.ios_item_list_icons_view).setChecked(IosgramWrappedSheet.isForceShowEnabled()));
        arrayList.add(UItem.asButton(ID_WRAPPED_DELETE, R.drawable.ios_item_list_icons_delete,
            IosgramConfig.t("Стереть статистику сводок", "Erase Summary Data"),
            org.telegram.messenger.AndroidUtilities.formatFileSize(wrappedBytes)).red());
        arrayList.add(UItem.asShadow(IosgramConfig.t("С 8:00 утра в списке чатов показывается баннер сводки за вчера (в понедельник — за прошлую неделю, 1-го числа — за прошлый месяц, с 15 декабря по 20 января — итоги года, пока вы не закроете). Пункт «Итоги года» доступен в настройках круглый год: до 15 декабря открывается прошлый год. Обычная очистка кэша Telegram эту базу не трогает.", "From 8:00 AM a banner appears in your chat list for yesterday's summary (Mondays: last week, 1st of month: last month, Dec 15 – Jan 20: Year in Review until dismissed). Year in Review stays available in Settings year-round (previous year before Dec 15). Regular Telegram cache clearing never deletes this database.")));
        if (this.filterQuery.isEmpty()) {
            return;
        }
        filterItemsInPlace(arrayList, this.filterQuery);
    }

    static CharSequence lambda_fillItems_3(Integer num) {
        return num + "%";
    }

    static CharSequence lambda_fillItems_5(Integer num) {
        return num + "%";
    }

    private static void filterItemsInPlace(ArrayList<UItem> arrayList, String str) {
        String lowerCase = str.toLowerCase(Locale.ROOT);
        ArrayList arrayList2 = new ArrayList();
        UItem uItem = null;
        for (int i = 0; i < arrayList.size(); i++) {
            UItem uItem2 = arrayList.get(i);
            if (uItem2 != null) {
                String lowerCase2 = uItem2.text != null ? uItem2.text.toString().toLowerCase(Locale.ROOT) : "";
                String lowerCase3 = uItem2.textValue != null ? uItem2.textValue.toString().toLowerCase(Locale.ROOT) : "";
                if (uItem2.viewType == 0) {
                    uItem = uItem2;
                } else if (uItem2.viewType != 7 && (lowerCase2.contains(lowerCase) || lowerCase3.contains(lowerCase) || (uItem != null && uItem.text != null && uItem.text.toString().toLowerCase(Locale.ROOT).contains(lowerCase)))) {
                    if (uItem != null) {
                        arrayList2.add(uItem);
                        uItem = null;
                    }
                    arrayList2.add(uItem2);
                }
            }
        }
        arrayList.clear();
        if (arrayList2.isEmpty()) {
            arrayList.add(UItem.asShadow(IosgramConfig.t("По запросу «" + str + "» ничего не найдено.", "Nothing found for «" + str + "».")));
            return;
        }
        arrayList.addAll(arrayList2);
        arrayList.add(UItem.asShadow((CharSequence) null));
    }

    private static UItem icon(UItem uItem, int i) {
        uItem.iconResId = i;
        return uItem;
    }

    private CharSequence withNew(String str, String str2) {
        if (IosgramHints.wasShown(str2)) {
            return str;
        }
        SpannableStringBuilder spannableStringBuilder = new SpannableStringBuilder(str);
        spannableStringBuilder.append((CharSequence) "  ");
        String strT = IosgramConfig.t("НОВОЕ", "NEW");
        FilterCreateActivity.NewSpan newSpan = new FilterCreateActivity.NewSpan(10.0f);
        newSpan.setText(strT);
        newSpan.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
        int length = spannableStringBuilder.length();
        spannableStringBuilder.append((CharSequence) strT);
        spannableStringBuilder.setSpan(newSpan, length, spannableStringBuilder.length(), 33);
        return spannableStringBuilder;
    }

                                                    protected void onClick(UItem uItem, View view, int i, float f, float f2) {
        boolean z;
        String str;
        boolean zNoReadChannels;
        int i2 = uItem.id;
        switch (i2) {
            case 1:
                z = !IosgramConfig.hideStories();
                IosgramConfig.setHideStories(z);
                for (int i3 = 0; i3 < 5; i3++) {
                    if (UserConfig.getInstance(i3).isClientActivated()) {
                        NotificationCenter.getInstance(i3).postNotificationName(NotificationCenter.storiesUpdated, new Object[0]);
                        NotificationCenter.getInstance(i3).postNotificationName(NotificationCenter.updateInterfaces, new Object[]{Integer.valueOf(MessagesController.UPDATE_MASK_ALL)});
                    }
                }
                break;
            case 2:
                z = !IosgramConfig.confirmCalls();
                IosgramConfig.setConfirmCalls(z);
                break;
            case 3:
                z = !IosgramConfig.downloadBoost();
                IosgramConfig.setDownloadBoost(z);
                break;
            case 4:
                z = !IosgramConfig.inAppViewer();
                IosgramConfig.setInAppViewer(z);
                IosgramHints.markShown(IosgramHints.HINT_FEATURES_VIEWER);
                break;
            case 5:
                z = !IosgramConfig.inAppBrowser();
                IosgramConfig.setInAppBrowser(z);
                IosgramHints.markShown(IosgramHints.HINT_FEATURES_BROWSER);
                break;
            case 6:
                BaseFragment baseFragmentIosgramCurrent = MainTabsActivity.iosgramCurrent();
                if (baseFragmentIosgramCurrent == null || getParentLayout() == null) {
                    return;
                }
                for (Object baseFragmentObj : new ArrayList(getParentLayout().getFragmentStack())) { BaseFragment baseFragment = (BaseFragment) baseFragmentObj;
                    if (baseFragment != baseFragmentIosgramCurrent && baseFragment != this) {
                        getParentLayout().removeFragmentFromStack(baseFragment);
                    }
                }
                finishFragment();
                if (baseFragmentIosgramCurrent instanceof MainTabsActivity) {
                    AndroidUtilities.runOnUIThread(((MainTabsActivity) baseFragmentIosgramCurrent)::iosgramStartTabsEditing, 380L);
                }
                return;
            case 7:
                IosgramTabs.reset();
                MainTabsActivity mainTabsActivityIosgramCurrent = MainTabsActivity.iosgramCurrent();
                if (mainTabsActivityIosgramCurrent != null) {
                    mainTabsActivityIosgramCurrent.onIosConfigChanged();
                }
                if (this.listView == null || this.listView.adapter == null) {
                    return;
                }
                this.listView.adapter.update(true);
                return;
            case 8:
                presentFragment(new IosgramChatMenuActivity());
                return;
            case 9:
                IosgramHints.markShown(IosgramHints.HINT_FEATURES_UPDATES);
                presentFragment(new IosgramUpdateActivity());
                return;
            case 10:
                presentFragment(new IosgramChatMenuActivity(2));
                return;
            case 11:
                z = !IosgramAccent.accentIcons();
                IosgramAccent.setAccentIcons(z);
                break;
            case 12:
                z = !IosgramAccountAge.enabled();
                IosgramAccountAge.setEnabled(z);
                break;
            case 13:
                z = !IosgramLocalPremium.enabled();
                IosgramLocalPremium.setEnabled(z);
                break;
            case 14:
                final long clientUserId = UserConfig.getInstance(this.currentAccount).getClientUserId();
                if (IosgramLocalPremium.hasHeader(clientUserId)) {
                    ItemOptions.makeOptions(this, view).add(R.drawable.msg_photos, IosgramConfig.t("Выбрать другую картинку", "Choose Another Picture"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda5
                        @Override // java.lang.Runnable
                        public final void run() {
                            IosgramFeaturesActivity.this.pickHeader();
                        }
                    }).add(R.drawable.msg_delete, IosgramConfig.t("Убрать шапку", "Remove Header"), true, new Runnable() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda6
                        @Override // java.lang.Runnable
                        public final void run() {
                            IosgramFeaturesActivity.this.lambda_onClick_15(clientUserId);
                        }
                    }).setGravity(5).show();
                    return;
                } else {
                    pickHeader();
                    return;
                }
            case 15:
                IosgramLocalPremium.setHeadersEnabled(!IosgramLocalPremium.headersEnabled());
                if (this.listView == null || this.listView.adapter == null) {
                    return;
                }
                this.listView.adapter.update(true);
                return;
            case 16:
                IosgramRoundCamera.setEnabled(!IosgramRoundCamera.enabled());
                if (this.listView == null || this.listView.adapter == null) {
                    return;
                }
                this.listView.adapter.update(true);
                return;
            case 17:
                ItemOptions itemOptionsMakeOptions = ItemOptions.makeOptions(this, view);
                int i4 = 0;
                while (i4 <= 2) {
                    final int i4Final = i4;
                    itemOptionsMakeOptions.addIosChoice(i4 == IosgramRoundCamera.quality(), IosgramRoundCamera.qualityName(i4), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda7
                        @Override // java.lang.Runnable
                        public final void run() {
                            IosgramFeaturesActivity.this.lambda_onClick_16(i4Final);
                        }
                    });
                    i4++;
                }
                itemOptionsMakeOptions.setGravity(5).show();
                return;
            case 18:
                z = !IosgramRoundCamera.fps60();
                IosgramRoundCamera.setFps60(z);
                break;
            case 19:
                z = !IosgramRoundCamera.stabilization();
                IosgramRoundCamera.setStabilization(z);
                break;
            case 20:
                z = !IosgramRoundCamera.fastFlip();
                IosgramRoundCamera.setFastFlip(z);
                break;
            case 21:
                z = !IosgramRoundCamera.startRear();
                IosgramRoundCamera.setStartRear(z);
                break;
            default:
                switch (i2) {
                    case 40:
                        IosgramConfig.setHideStoriesMini(!IosgramConfig.hideStoriesMini());
                        for (int i5 = 0; i5 < 5; i5++) {
                            if (UserConfig.getInstance(i5).isClientActivated()) {
                                NotificationCenter.getInstance(i5).postNotificationName(NotificationCenter.storiesUpdated, new Object[0]);
                            }
                        }
                        if (this.listView != null && this.listView.adapter != null) {
                            this.listView.adapter.update(true);
                            break;
                        }
                        break;
                    case 41:
                        IosgramAccountProfiles.setEnabled(!IosgramAccountProfiles.enabled(), this.currentAccount);
                        if (view instanceof TextCheckCell) {
                            ((TextCheckCell) view).setChecked(IosgramAccountProfiles.enabled());
                        }
                        break;
                    case 42:
                        IosgramPerfMonitor.setEnabled(!IosgramPerfMonitor.enabled(), getParentActivity());
                        if (view instanceof TextCheckCell) {
                            ((TextCheckCell) view).setChecked(IosgramPerfMonitor.enabled());
                        }
                        break;
                    case 43:
                        IosgramHints.markShown(IosgramHints.HINT_F_HEADER_BTN);
                        ItemOptions itemOptionsMakeOptions2 = ItemOptions.makeOptions(this, view);
                        int[] iArr = IosgramConfig.HEADER_BTNS;
                        int length = iArr.length;
                        for (int i6 = 0; i6 < length; i6++) {
                            final int i7 = iArr[i6];
                            itemOptionsMakeOptions2.addIosChoice(i7 == IosgramConfig.chatHeaderButton(), IosgramConfig.chatHeaderButtonName(i7), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda4
                                @Override // java.lang.Runnable
                                public final void run() {
                                    IosgramFeaturesActivity.this.lambda_onClick_14(i7);
                                }
                            });
                        }
                        itemOptionsMakeOptions2.setGravity(5).show();
                        break;
                    case 44:
                        IosgramHints.markShown(IosgramHints.HINT_F_DOUBLE_TAP);
                        ItemOptions itemOptionsMakeOptions3 = ItemOptions.makeOptions(this, view);
                        int i8 = 0;
                        while (i8 <= 3) {
                            final int i8Final = i8;
                            itemOptionsMakeOptions3.addIosChoice(i8 == IosgramConfig.doubleTapAction(), IosgramConfig.doubleTapActionName(i8), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda16
                                @Override // java.lang.Runnable
                                public final void run() {
                                    IosgramFeaturesActivity.this.lambda_onClick_7(i8Final);
                                }
                            });
                            i8++;
                        }
                        itemOptionsMakeOptions3.setGravity(5).show();
                        break;
                    case 45:
                        IosgramHints.markShown(IosgramHints.HINT_F_CONFIRM_SEND);
                        IosgramConfig.setConfirmSendMedia(!IosgramConfig.confirmSendMedia());
                        if (this.listView != null && this.listView.adapter != null) {
                            this.listView.adapter.update(true);
                            break;
                        }
                        break;
                    case 46:
                        IosgramHints.markShown(IosgramHints.HINT_F_CHAR_COUNTER);
                        IosgramConfig.setInputCharCounter(!IosgramConfig.inputCharCounter());
                        if (this.listView != null && this.listView.adapter != null) {
                            this.listView.adapter.update(true);
                            break;
                        }
                        break;
                    case 47:
                        IosgramHints.markShown(IosgramHints.HINT_F_MEDIA);
                        SharedConfig.toggleAutoplayVideo();
                        if (this.listView != null && this.listView.adapter != null) {
                            this.listView.adapter.update(true);
                            break;
                        }
                        break;
                    case 48:
                        IosgramHints.markShown(IosgramHints.HINT_F_MEDIA);
                        SharedConfig.toggleAutoplayGifs();
                        if (this.listView != null && this.listView.adapter != null) {
                            this.listView.adapter.update(true);
                            break;
                        }
                        break;
                    case 49:
                        IosgramHints.markShown(IosgramHints.HINT_F_MEDIA);
                        SharedConfig.photoHighQualityDefault = !SharedConfig.photoHighQualityDefault;
                        ApplicationLoader.applicationContext.getSharedPreferences("mainconfig", 0).edit().putBoolean("photoHighQualityDefault", SharedConfig.photoHighQualityDefault).apply();
                        if (this.listView != null && this.listView.adapter != null) {
                            this.listView.adapter.update(true);
                            break;
                        }
                        break;
                    case 50:
                        IosgramHints.markShown(IosgramHints.HINT_F_HIDE_SECTIONS);
                        presentFragment(new IosgramHiddenSectionsActivity());
                        break;
                    case 51:
                    case 52:
                    case 53:
                    case 54:
                        IosgramHints.markShown(IosgramHints.HINT_F_GHOST);
                        if (uItem.id == 51) {
                            str = "ghost_read";
                        } else if (uItem.id == 75) {
                            str = "ghost_read_channels";
                        } else if (uItem.id == 52) {
                            str = "ghost_typing";
                        } else if (uItem.id == 53) {
                            str = "ghost_online";
                        } else {
                            str = "ghost_stories";
                        }
                        if (uItem.id == 75) {
                            zNoReadChannels = IosgramGhost.noReadChannels();
                        } else {
                            zNoReadChannels = IosgramConfig.prefs().getBoolean(str, false);
                        }
                        IosgramGhost.set(str, !zNoReadChannels);
                        if (this.listView != null && this.listView.adapter != null) {
                            this.listView.adapter.update(true);
                            break;
                        }
                        break;
                    case 55:
                        IosgramHints.markShown(IosgramHints.HINT_F_KEEP_DELETED);
                        IosgramDeleted.setEnabled(!IosgramDeleted.enabled());
                        if (this.listView != null && this.listView.adapter != null) {
                            this.listView.adapter.update(true);
                            break;
                        }
                        break;
                    case 56:
                        IosgramHints.markShown(IosgramHints.HINT_F_EDIT_HISTORY);
                        IosgramEditHistory.setEnabled(!IosgramEditHistory.enabled());
                        if (this.listView != null && this.listView.adapter != null) {
                            this.listView.adapter.update(true);
                            break;
                        }
                        break;
                    case 57:
                        IosgramEditHistory.clear();
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, IosgramConfig.t("История правок очищена", "Edit history cleared")).show();
                        break;
                    case 58:
                        IosgramHints.markShown(IosgramHints.HINT_F_HQ_AVATARS);
                        IosgramConfig.setHqAvatars(!IosgramConfig.hqAvatars());
                        NotificationCenter.getInstance(this.currentAccount).postNotificationName(NotificationCenter.updateInterfaces, new Object[]{Integer.valueOf(MessagesController.UPDATE_MASK_AVATAR)});
                        if (this.listView != null && this.listView.adapter != null) {
                            this.listView.adapter.update(true);
                            break;
                        }
                        break;
                    case 59:
                        ItemOptions itemOptionsMakeOptions4 = ItemOptions.makeOptions(this, view);
                        int[] iArr2 = {2, 0, 1};
                        for (int i9 = 0; i9 < 3; i9++) {
                            final int i10 = iArr2[i9];
                            itemOptionsMakeOptions4.addIosChoice(i10 == IosgramRoundCamera.startCamera(), IosgramRoundCamera.startCameraName(i10), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda17
                                @Override // java.lang.Runnable
                                public final void run() {
                                    IosgramFeaturesActivity.this.lambda_onClick_17(i10);
                                }
                            });
                        }
                        itemOptionsMakeOptions4.setGravity(5).show();
                        break;
                    case 60:
                        ItemOptions itemOptionsMakeOptions5 = ItemOptions.makeOptions(this, view);
                        int i11 = 0;
                        while (i11 < IosgramRoundCamera.FLASH_COLORS.length) {
                            final int i11Final = i11;
                            itemOptionsMakeOptions5.addIosChoice(i11 == IosgramRoundCamera.flashColorIndex(), IosgramRoundCamera.flashColorName(i11), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda19
                                @Override // java.lang.Runnable
                                public final void run() {
                                    IosgramFeaturesActivity.this.lambda_onClick_19(i11Final);
                                }
                            });
                            i11++;
                        }
                        itemOptionsMakeOptions5.setGravity(5).show();
                        break;
                    case 61:
                        z = !IosgramRoundCamera.sliders();
                        IosgramRoundCamera.setSliders(z);
                        break;
                    case 62:
                        ItemOptions itemOptionsMakeOptions6 = ItemOptions.makeOptions(this, view);
                        int i12 = 0;
                        while (i12 < 8) {
                            final int i12Final = i12;
                            itemOptionsMakeOptions6.addIosChoice(i12Final == IosgramRoundCamera.filter(), IosgramRoundCamera.filterName(i12Final), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda18
                                @Override // java.lang.Runnable
                                public final void run() {
                                    IosgramFeaturesActivity.this.lambda_onClick_18(i12Final);
                                }
                            });
                            i12++;
                        }
                        itemOptionsMakeOptions6.setGravity(5).show();
                        break;
                    case 63:
                        IosgramDialogStats.setKeepHistory(!IosgramDialogStats.keepHistory());
                        if (this.listView != null && this.listView.adapter != null) {
                            this.listView.adapter.update(true);
                            break;
                        }
                        break;
                    case 64:
                        IosgramConfig.setHolidayEffectsEnabled(!IosgramConfig.holidayEffectsEnabled());
                        if (this.listView != null && this.listView.adapter != null) {
                            this.listView.adapter.update(true);
                            break;
                        }
                        break;
                    case 65:
                        ItemOptions itemOptionsMakeOptions7 = ItemOptions.makeOptions(this, view);
                        for (final int modeId : IosgramHolidayView.ALL_PREVIEW_MODES) {
                            itemOptionsMakeOptions7.addIosChoice(modeId == IosgramHolidayView.previewMode(), IosgramHolidayView.previewModeName(modeId), () -> {
                                IosgramFeaturesActivity.this.lambda_onClick_11(modeId);
                            });
                        }
                        itemOptionsMakeOptions7.setGravity(5).show();
                        break;
                    case 105: {
                        ItemOptions placementOpts = ItemOptions.makeOptions(this, view);
                        for (final int pId : IosgramHolidayView.ALL_PLACEMENTS) {
                            placementOpts.addIosChoice(pId == IosgramHolidayView.placement(), IosgramHolidayView.placementName(pId), () -> {
                                IosgramHolidayView.setPlacement(pId);
                                if (this.listView != null && this.listView.adapter != null) {
                                    this.listView.adapter.update(true);
                                }
                            });
                        }
                        placementOpts.setGravity(5).show();
                        break;
                    }
                    case 106: {
                        if (getContext() == null) break;
                        final String curIso = IosgramInlineCalc.overrideCountryIso2();
                        final String[][] opts = IosgramInlineCalc.COUNTRY_OPTIONS;
                        final CharSequence[] labels = new CharSequence[opts.length];
                        for (int ci = 0; ci < opts.length; ci++) {
                            final boolean sel = opts[ci][0].equals(curIso);
                            labels[ci] = (sel ? "✓ " : "") + IosgramInlineCalc.countryDisplayLabel(opts[ci][0]);
                        }
                        new AlertDialog.Builder(getContext(), getResourceProvider())
                            .setTitle(IosgramConfig.t("Страна и валюта", "Country & Currency"))
                            .setItems(labels, (d, which) -> {
                                if (which >= 0 && which < opts.length) {
                                    IosgramInlineCalc.setOverrideCountryIso2(opts[which][0]);
                                    if (this.listView != null && this.listView.adapter != null) {
                                        this.listView.adapter.update(true);
                                    }
                                }
                            })
                            .setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null)
                            .show();
                        break;
                    }
                    case 66:
                        IosgramConfig.setInlineCalcEnabled(!IosgramConfig.inlineCalcEnabled());
                        if (this.listView != null && this.listView.adapter != null) {
                            this.listView.adapter.update(true);
                            break;
                        }
                        break;
                    case 67:
                        IosgramConfig.setHoldMenuOnly(!IosgramConfig.holdMenuOnly());
                        if (this.listView != null && this.listView.adapter != null) {
                            this.listView.adapter.update(true);
                            break;
                        }
                        break;
                    case 68:
                        presentFragment(new IosgramDeletedFilterActivity(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda21
                            @Override // java.lang.Runnable
                            public final void run() {
                                IosgramFeaturesActivity.this.lambda_onClick_10();
                            }
                        }));
                        break;
                    case 69:
                        try {
                            Intent intent = new Intent("android.intent.action.CREATE_DOCUMENT");
                            intent.addCategory("android.intent.category.OPENABLE");
                            intent.setType("application/json");
                            intent.putExtra("android.intent.extra.TITLE", "iosgram-settings-33e.json");
                            startActivityForResult(intent, REQ_EXPORT_JSON);
                        } catch (Throwable th) {
                            FileLog.e(th);
                            return;
                        }
                        break;
                    case 70:
                        try {
                            Intent intent2 = new Intent("android.intent.action.OPEN_DOCUMENT");
                            intent2.addCategory("android.intent.category.OPENABLE");
                            intent2.setType("*/*");
                            startActivityForResult(intent2, REQ_IMPORT_JSON);
                        } catch (Throwable th2) {
                            FileLog.e(th2);
                            return;
                        }
                        break;
                    default:
                        switch (i2) {
                            case 72:
                                IosgramMusicBots.showSourcesSheet(this, new Runnable() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda2
                                    @Override // java.lang.Runnable
                                    public final void run() {
                                        IosgramFeaturesActivity.this.lambda_onClick_12();
                                    }
                                });
                                break;
                            case 73:
                                if (getParentActivity() != null) {
                                    IosgramVoiceSpeech.showSettingsSheet(getParentActivity(), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda3
                                        @Override // java.lang.Runnable
                                        public final void run() {
                                            IosgramFeaturesActivity.this.lambda_onClick_13();
                                        }
                                    });
                                }
                                break;
                            case 74:
                                IosgramConfig.setTabSwipeEnabled(!IosgramConfig.isTabSwipeEnabled());
                                if (this.listView != null && this.listView.adapter != null) {
                                    this.listView.adapter.update(true);
                                    break;
                                }
                                break;
                            case 75:
                                IosgramHints.markShown(IosgramHints.HINT_F_GHOST);
                                if (uItem.id == 51) {
                                    str = "ghost_read";
                                } else if (uItem.id == 75) {
                                    str = "ghost_read_channels";
                                } else if (uItem.id == 52) {
                                    str = "ghost_typing";
                                } else if (uItem.id == 53) {
                                    str = "ghost_online";
                                } else {
                                    str = "ghost_stories";
                                }
                                if (uItem.id == 75) {
                                    zNoReadChannels = IosgramGhost.noReadChannels();
                                } else {
                                    zNoReadChannels = IosgramConfig.prefs().getBoolean(str, false);
                                }
                                IosgramGhost.set(str, !zNoReadChannels);
                                if (this.listView != null && this.listView.adapter != null) {
                                    this.listView.adapter.update(true);
                                }
                                break;
                            case 76:
                                if (getParentActivity() != null) {
                                    final EditTextBoldCursor editTextBoldCursor = new EditTextBoldCursor(getParentActivity());
                                    editTextBoldCursor.setHint(IosgramConfig.t("Фраза (не менее 8 символов)", "Phrase (at least 8 characters)"));
                                    editTextBoldCursor.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
                                    editTextBoldCursor.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
                                    editTextBoldCursor.setSingleLine(true);
                                    int iDp = AndroidUtilities.dp(20.0f);
                                    FrameLayout frameLayout = new FrameLayout(getParentActivity());
                                    frameLayout.setPadding(iDp, AndroidUtilities.dp(12.0f), iDp, AndroidUtilities.dp(4.0f));
                                    frameLayout.addView(editTextBoldCursor, LayoutHelper.createFrame(-1, -2.0f));
                                    AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
                                    builder.setTitle(IosgramConfig.t("Сейф «Двойное дно»", "Decoy Vault"));
                                    builder.setMessage(IosgramConfig.t("Вторая секретная фраза откроет правдоподобный ложный набор чатов, при этом эти чаты останутся и в обычном списке.", "A second secret phrase opens a plausible decoy chat vault while keeping those chats visible in the main chat list."));
                                    builder.setView(frameLayout);
                                    builder.setPositiveButton(IosgramConfig.t("Создать", "Create"), new AlertDialog.OnButtonClickListener() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda20
                                        public final void onClick(AlertDialog alertDialog, int i15) {
                                            IosgramFeaturesActivity.this.lambda_onClick_9(editTextBoldCursor, alertDialog, i15);
                                        }
                                    });
                                    builder.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), (AlertDialog.OnButtonClickListener) null);
                                    showDialog(builder.create());
                                }
                                break;
                            default:
                                switch (i2) {
                                    case 96:
                                        if (getParentActivity() != null) {
                                            new IosgramWrappedSheet(getParentActivity(), this.currentAccount).show();
                                        }
                                        break;
                                    case ID_WRAPPED_AUTO_DAILY: {
                                        final boolean next = !IosgramWrappedStore.isAutoDailySyncEnabled();
                                        IosgramWrappedStore.setAutoDailySyncEnabled(next);
                                        if (next) {
                                            IosgramWrappedStore.scheduleDeferredAutoSync(1500L);
                                        }
                                        if (this.listView != null && this.listView.adapter != null) {
                                            this.listView.adapter.update(true);
                                        }
                                        break;
                                    }
                                    case ID_WRAPPED_SYNC_NOW: {
                                        final IosgramWrappedStore ws = IosgramWrappedStore.getInstance(this.currentAccount);
                                        if (ws.isSyncing()) {
                                            ws.pauseSync();
                                            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, IosgramConfig.t("Синхронизация итогов на паузе", "Wrapped sync paused")).show();
                                        } else {
                                            ws.startSync(IosgramWrappedSheet.defaultWrappedYear(), true);
                                            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, IosgramConfig.t("Фоновый сбор запущен — можно закрыть настройки", "Background sync started — you can leave settings")).show();
                                        }
                                        if (this.listView != null && this.listView.adapter != null) {
                                            this.listView.adapter.update(true);
                                        }
                                        break;
                                    }
                                    case ID_WRAPPED_DAY:
                                        if (getParentActivity() != null) {
                                            IosgramWrappedSheet.showPeriodRecap(getParentActivity(), this.currentAccount, IosgramWrappedPeriodSheet.MODE_DAY);
                                        }
                                        break;
                                    case ID_WRAPPED_WEEK:
                                        if (getParentActivity() != null) {
                                            IosgramWrappedSheet.showPeriodRecap(getParentActivity(), this.currentAccount, IosgramWrappedPeriodSheet.MODE_WEEK);
                                        }
                                        break;
                                    case ID_WRAPPED_MONTH:
                                        if (getParentActivity() != null) {
                                            IosgramWrappedSheet.showPeriodRecap(getParentActivity(), this.currentAccount, IosgramWrappedPeriodSheet.MODE_MONTH);
                                        }
                                        break;
                                    case ID_SUMMARY_BANNER:
                                        IosgramSummaryBanner.setEnabled(!IosgramSummaryBanner.isEnabled());
                                        if (this.listView != null && this.listView.adapter != null) {
                                            this.listView.adapter.update(true);
                                        }
                                        break;
                                    case ID_WRAPPED_AI_SETUP:
                                        presentFragment(new IosgramWrappedSetupSheet.SettingsFragment(() -> {
                                            if (this.listView != null && this.listView.adapter != null) {
                                                this.listView.adapter.update(true);
                                            }
                                        }));
                                        break;
                                    case ID_WRAPPED_DELETE:
                                        if (getParentActivity() != null) {
                                            IosgramWrappedSheet.showDeleteDialog(getParentActivity(), this.currentAccount, () -> {
                                                if (this.listView != null && this.listView.adapter != null) {
                                                    this.listView.adapter.update(true);
                                                }
                                            });
                                        }
                                        break;
                                    case 101:
                                        IosgramWrappedSheet.setForceShowEnabled(!IosgramWrappedSheet.isForceShowEnabled());
                                        if (this.listView != null && this.listView.adapter != null) {
                                            this.listView.adapter.update(true);
                                        }
                                        break;
                                    case 110:
                                        IosgramConfig.setConsolidateSettings(!IosgramConfig.consolidateSettings());
                                        if (this.listView != null && this.listView.adapter != null) {
                                            this.listView.adapter.update(true);
                                        }
                                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
                                        if (this.parentLayout != null) {
                                            this.parentLayout.rebuildAllFragmentViews(false, false);
                                        }
                                        break;
                                    case 111:
                                        presentFragment(new IosgramMyMusicActivity());
                                        break;
                                    case 112:
                                        presentFragment(new IosgramStickerCatalogActivity());
                                        break;
                                    case 113:
                                        presentFragment(new IosgramGiftCatalogActivity());
                                        break;
                                    case 114:
                                        presentFragment(new org.telegram.ui.NewsActivity());
                                        break;
                                    case 115:
                                        if (IosgramHiddenChats.getInstance(this.currentAccount).hasSets() && getParentActivity() != null) {
                                            final AlertDialog.Builder hb = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
                                            hb.setTitle(IosgramHiddenChatsSetupActivity.title());
                                            hb.setMessage(IosgramHiddenChatsSetupActivity.gestureText() + "\n\n"
                                                + IosgramConfig.t("Сама фраза без удержания маленького крестика «✕» ничего не открывает.", "The phrase alone, without holding the small cross «✕», opens nothing."));
                                            hb.setPositiveButton(IosgramConfig.t("Понятно", "Got It"), null);
                                            hb.setNeutralButton(IosgramConfig.t("Новая фраза", "New Phrase"), (d, w) -> presentFragment(new IosgramHiddenChatsSetupActivity()));
                                            hb.setNegativeButton(IosgramConfig.t("Как это работает", "How It Works"), (d, w) ->
                                                IosgramHiddenChatsSetupActivity.showInfoSheet(this, getParentActivity(), null, null));
                                            showDialog(hb.create());
                                        } else {
                                            presentFragment(new IosgramHiddenChatsSetupActivity());
                                        }
                                        break;
                                    case 117: {
                                        final int curMode = IosgramConfig.getLowercaseMode();
                                        final int nextMode = (curMode + 1) % 3;
                                        IosgramConfig.setLowercaseMode(nextMode);
                                        if (this.listView != null && this.listView.adapter != null) {
                                            this.listView.adapter.update(true);
                                        }
                                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
                                        if (this.parentLayout != null) {
                                            this.parentLayout.rebuildAllFragmentViews(false, false);
                                        }
                                        break;
                                    }
                                    case 118:
                                        presentFragment(new IosgramLangCustomizerActivity());
                                        break;
                                    case 119:
                                        presentFragment(new org.telegram.ui.Dictation.SpeechSettingsActivity());
                                        break;
                                    case 120:
                                        org.telegram.ui.ios.IosConfig.setAppStoreTabBar(!org.telegram.ui.ios.IosConfig.appStoreTabBar());
                                        if (this.listView != null && this.listView.adapter != null) this.listView.adapter.update(true);
                                        break;
                                    case 121:
                                        org.telegram.ui.ios.IosConfig.setProfileV2(!org.telegram.ui.ios.IosConfig.profileV2());
                                        if (this.listView != null && this.listView.adapter != null) this.listView.adapter.update(true);
                                        break;
                                    case 148:
                                        org.telegram.ui.ios.IosConfig.setProfileV2DecorativeGifts(!org.telegram.ui.ios.IosConfig.profileV2DecorativeGifts());
                                        if (this.listView != null && this.listView.adapter != null) this.listView.adapter.update(true);
                                        break;
                                    case 149:
                                        org.telegram.ui.ios.IosConfig.setProfileV2PhotoColor(!org.telegram.ui.ios.IosConfig.profileV2PhotoColor());
                                        if (this.listView != null && this.listView.adapter != null) this.listView.adapter.update(true);
                                        break;
                                    case 122:
                                        org.telegram.ui.ios.IosConfig.setBoldText(!org.telegram.ui.ios.IosConfig.boldText());
                                        if (this.listView != null && this.listView.adapter != null) this.listView.adapter.update(true);
                                        break;
                                    case 123:
                                        org.telegram.ui.ios.IosConfig.setLazyAttachCamera(!org.telegram.ui.ios.IosConfig.lazyAttachCamera());
                                        if (this.listView != null && this.listView.adapter != null) this.listView.adapter.update(true);
                                        break;
                                    case 124: {
                                        if (getParentActivity() != null) {
                                            final int cur = org.telegram.ui.ios.IosUiScale.storedMode(ApplicationLoader.applicationContext);
                                            final int[] modes = {org.telegram.ui.ios.IosUiScale.SYSTEM, org.telegram.ui.ios.IosUiScale.IPHONE, org.telegram.ui.ios.IosUiScale.IPHONE_MAX};
                                            final CharSequence[] labels = new CharSequence[modes.length];
                                            for (int k = 0; k < modes.length; k++) {
                                                labels[k] = (modes[k] == cur ? "✓ " : "") + org.telegram.ui.ios.IosUiScale.label(modes[k]);
                                            }
                                            new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                                                .setTitle(IosgramConfig.t("Масштаб интерфейса", "Interface Scale"))
                                                .setItems(labels, (d, which) -> {
                                                    org.telegram.ui.ios.IosUiScale.setMode(ApplicationLoader.applicationContext, modes[which]);
                                                    if (this.listView != null && this.listView.adapter != null) this.listView.adapter.update(true);
                                                })
                                                .setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null)
                                                .show();
                                        }
                                        break;
                                    }
                                    case 125:
                                        presentFragment(new IosgramMaterialActivity());
                                        break;
                                    case 126:
                                        IosgramAccent.setAccentIcons(!IosgramAccent.accentIcons());
                                        if (this.listView != null && this.listView.adapter != null) this.listView.adapter.update(true);
                                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
                                        break;
                                    case 127:
                                        presentFragment(new IosgramWsProxyActivity());
                                        break;
                                    case 128: {
                                        final boolean nextVpn = !IosgramVpnProxyGuard.enabled();
                                        IosgramVpnProxyGuard.setEnabled(nextVpn);
                                        if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(nextVpn);
                                        if (this.listView != null && this.listView.adapter != null) this.listView.adapter.update(true);
                                        break;
                                    }
                                    case 129:
                                        presentFragment(new IosgramByeDpiActivity(() -> {
                                            if (this.listView != null && this.listView.adapter != null) this.listView.adapter.update(true);
                                        }));
                                        break;
                                    case 130: {
                                        final boolean nextSerif = !IosgramConfig.serifMessageFontEnabled();
                                        IosgramConfig.setSerifMessageFontEnabled(nextSerif);
                                        if (this.listView != null && this.listView.adapter != null) this.listView.adapter.update(true);
                                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
                                        break;
                                    }
                                    case 131: {
                                        final boolean nextBubble = !IosgramConfig.bubbleModeEnabled();
                                        IosgramConfig.setBubbleModeEnabled(nextBubble);
                                        if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(nextBubble);
                                        if (this.listView != null && this.listView.adapter != null) this.listView.adapter.update(true);
                                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
                                        break;
                                    }
                                    case 133:
                                        this.expandedColorsInConsolidated = !this.expandedColorsInConsolidated;
                                        if (this.listView != null && this.listView.adapter != null) this.listView.adapter.update(true);
                                        break;
                                    case 136:
                                        IosgramThemeFromImage.open(this);
                                        break;
                                    case 97:
                                        IosgramAdBlock.setEnabled(!IosgramAdBlock.enabled());
                                        if (this.listView != null && this.listView.adapter != null) {
                                            this.listView.adapter.update(true);
                                            break;
                                        }
                                        break;
                                    case 98:
                                        IosgramSafetyGuard.setEnabled(!IosgramSafetyGuard.enabled());
                                        if (this.listView != null && this.listView.adapter != null) {
                                            this.listView.adapter.update(true);
                                            break;
                                        }
                                        break;
                                    case 99:
                                        IosgramConfig.setStrictNoDirectHttpUnderMtproto(!IosgramConfig.strictNoDirectHttpUnderMtproto());
                                        if (this.listView != null && this.listView.adapter != null) {
                                            this.listView.adapter.update(true);
                                            break;
                                        }
                                        break;
                                    default:
                                        switch (i2) {
                                            case ID_NEWS_FEED_134 /* 9134 */:
                                                presentFragment(new NewsActivity());
                                                break;
                                            case ID_DICTATION_134 /* 9135 */:
                                                presentFragment(new SpeechSettingsActivity());
                                                break;
                                            case ID_PROFILE_V2_135 /* 9136 */:
                                                boolean z2 = !IosConfig.profileV2();
                                                IosConfig.setProfileV2(z2);
                                                if (view instanceof TextCheckCell) {
                                                    ((TextCheckCell) view).setChecked(z2);
                                                }
                                                MainTabsActivity mainTabsActivityIosgramCurrent2 = MainTabsActivity.iosgramCurrent();
                                                if (mainTabsActivityIosgramCurrent2 != null) {
                                                    mainTabsActivityIosgramCurrent2.onIosConfigChanged();
                                                }
                                                if (this.listView != null && this.listView.adapter != null) {
                                                    this.listView.adapter.update(true);
                                                    break;
                                                }
                                                break;
                                        }
                                        break;
                                }
                                break;
                        }
                        break;
                }
                return;
        }
        if (view instanceof TextCheckCell) {
            ((TextCheckCell) view).setChecked(z);
        }
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }

        public void lambda_onClick_7(int i) {
        IosgramConfig.setDoubleTapAction(i);
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }

        public void lambda_onClick_9(EditTextBoldCursor editTextBoldCursor, AlertDialog alertDialog, int i) {
        String strTrim = editTextBoldCursor.getText() != null ? editTextBoldCursor.getText().toString().trim() : "";
        if (!IosgramHiddenChats.isValidPhrase(strTrim)) {
            BulletinFactory.of(this).createErrorBulletin(IosgramConfig.t("Фраза должна быть не короче 8 символов", "Phrase must be at least 8 characters")).show();
        } else {
            IosgramHiddenChats.getInstance(this.currentAccount).createDecoySet(strTrim, new IosgramHiddenChats.CreateCallback() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda8
                @Override // org.telegram.ui.iosgram.IosgramHiddenChats.CreateCallback
                public final void run(int i2) {
                    IosgramFeaturesActivity.this.lambda_onClick_8(i2);
                }
            });
        }
    }

        public void lambda_onClick_8(int i) {
        if (i == 0 || i == 1) {
            presentFragment(new IosgramHiddenChatsActivity());
        } else {
            BulletinFactory.of(this).createErrorBulletin(IosgramConfig.t("Не удалось создать набор", "Could not create vault")).show();
        }
    }

        public void lambda_onClick_10() {
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }

        public void lambda_onClick_11(int i) {
        IosgramHolidayView.setPreviewMode(i);
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }

        public void lambda_onClick_12() {
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }

        public void lambda_onClick_13() {
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }

        public void lambda_onClick_14(int i) {
        IosgramConfig.setChatHeaderButton(i);
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }

        public void lambda_onClick_15(long j) {
        IosgramLocalPremium.clearHeader(j);
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }

        public void lambda_onClick_16(int i) {
        IosgramRoundCamera.setQuality(i);
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }

        public void lambda_onClick_17(int i) {
        IosgramRoundCamera.setStartCamera(i);
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }

        public void lambda_onClick_18(int i) {
        IosgramRoundCamera.setFilter(i);
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }

        public void lambda_onClick_19(int i) {
        IosgramRoundCamera.setFlashColorIndex(i);
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }

        public void pickHeader() {
        try {
            startActivityForResult(IosgramLocalPremium.pickIntent(), IosgramLocalPremium.REQUEST_PICK_HEADER);
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    public void onActivityResultFragment(int i, int i2, Intent intent) {
        if (i == IosgramThemeFromImage.REQUEST_CODE && i2 == -1 && intent != null && intent.getData() != null) {
            IosgramThemeFromImage.onResult(this, intent.getData());
            return;
        }
        String str;
        String str2;
        String str3;
        String str4;
        if (i == 20769 && i2 == -1 && intent != null && intent.getData() != null) {
            IosgramLocalPremium.saveHeader(UserConfig.getInstance(this.currentAccount).getClientUserId(), intent.getData(), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramFeaturesActivity$$ExternalSyntheticLambda14
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramFeaturesActivity.this.lambda_onActivityResultFragment_20();
                }
            });
            return;
        }
        if (i == REQ_EXPORT_JSON && i2 == -1 && intent != null && intent.getData() != null) {
            boolean zWriteToUri = IosgramSettingsBackup.writeToUri(getContext(), intent.getData());
            BulletinFactory bulletinFactoryOf = BulletinFactory.of(this);
            int i3 = R.raw.contact_check;
            if (zWriteToUri) {
                str3 = "Настройки сохранены в файл";
                str4 = "Settings exported";
            } else {
                str3 = "Не удалось сохранить файл";
                str4 = "Export failed";
            }
            bulletinFactoryOf.createSimpleBulletin(i3, IosgramConfig.t(str3, str4)).show();
            return;
        }
        if (i != REQ_IMPORT_JSON || i2 != -1 || intent == null || intent.getData() == null) {
            return;
        }
        boolean zImportFromUri = IosgramSettingsBackup.importFromUri(getContext(), intent.getData());
        if (zImportFromUri) {
            IosgramAccountProfiles.applySoftReload(getParentActivity(), this.currentAccount);
            if (this.listView != null && this.listView.adapter != null) {
                this.listView.adapter.update(true);
            }
            final android.app.Activity act = getParentActivity();
            if (act != null && IosgramSettingsBackup.lastImportNeedsRecreate) {
                IosgramSettingsBackup.lastImportNeedsRecreate = false;
                org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                    try {
                        org.telegram.ui.ios.IosUiScale.resetCache();
                    } catch (Throwable ignore) {
                    }
                    try {
                        act.recreate();
                    } catch (Throwable ignore) {
                    }
                }, 260);
            }
        }
        BulletinFactory bulletinFactoryOf2 = BulletinFactory.of(this);
        int i4 = R.raw.contact_check;
        if (zImportFromUri) {
            str = "Настройки импортированы";
            str2 = "Settings imported";
        } else {
            str = "Неверный файл настроек";
            str2 = "Invalid settings file";
        }
        bulletinFactoryOf2.createSimpleBulletin(i4, IosgramConfig.t(str, str2)).show();
    }

        public void lambda_onActivityResultFragment_20() {
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }
}
