package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import j$.util.Objects;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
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
import org.telegram.ui.DialogsActivity$;
import org.telegram.ui.Dictation.SpeechSettingsActivity;
import org.telegram.ui.FilterCreateActivity;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.NewsActivity;
import org.telegram.ui.ios.IosConfig;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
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
    private static final int REQ_EXPORT_JSON = 9101;
    private static final int REQ_IMPORT_JSON = 9102;
    private String filterQuery;

    public static /* synthetic */ void $r8$lambda$1sGjhrKYSLEgXFjWf9XSzEiVfg0(IosgramFeaturesActivity r0) {
        r0.lambda$onClick$13();
    }

    /* JADX INFO: renamed from: $r8$lambda$8sQBvqcnYsav42_S-totwWBvogg, reason: not valid java name */
    public static /* synthetic */ void m3760$r8$lambda$8sQBvqcnYsav42_StotwWBvogg(IosgramFeaturesActivity r0) {
        r0.pickHeader();
    }

    /* JADX INFO: renamed from: $r8$lambda$A4r2gSJ-4hcbqxzRMifknE-5MFw, reason: not valid java name */
    public static /* synthetic */ void m3761$r8$lambda$A4r2gSJ4hcbqxzRMifknE5MFw(IosgramFeaturesActivity r0, int r1) {
        r0.lambda$onClick$14(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$FW-iLDvIX4evUAN0wHi6_Ekm5Ko, reason: not valid java name */
    public static /* synthetic */ void m3762$r8$lambda$FWiLDvIX4evUAN0wHi6_Ekm5Ko(IosgramFeaturesActivity r0, int r1) {
        r0.lambda$onClick$16(r1);
    }

    public static /* synthetic */ void $r8$lambda$HhgettAckKhtESLVBIYulv550hs(IosgramFeaturesActivity r0, long r1) {
        r0.lambda$onClick$15(r1);
    }

    public static /* synthetic */ void $r8$lambda$KB73jm9c1QexVT7yv_7U8nUXCxQ(IosgramFeaturesActivity r0, AlertDialog r1, int r2) {
        r0.lambda$showSearchDialog$1(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$MpEYq9Rkbu6grNv6Pvk7Ywkfl2U(IosgramFeaturesActivity r0, int r1) {
        r0.lambda$onClick$7(r1);
    }

    public static /* synthetic */ void $r8$lambda$Mt2_5e7ZEFesPXR4xHmxpBFnui0(IosgramFeaturesActivity r0) {
        r0.lambda$onClick$12();
    }

    public static /* synthetic */ void $r8$lambda$N71LXyw35XosG9ZMo1eo6kFBALk(IosgramFeaturesActivity r0, int r1) {
        r0.lambda$onClick$8(r1);
    }

    public static /* synthetic */ void $r8$lambda$QUzkm8gerHR7vKcqEwUknlOcNBY(IosgramFeaturesActivity r0, EditTextBoldCursor r1, AlertDialog r2, int r3) {
        r0.lambda$onClick$9(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$XQjJuKLt3St10ZVOEKIqg6tvmJE(IosgramFeaturesActivity r0) {
        r0.lambda$onClick$10();
    }

    public static /* synthetic */ void $r8$lambda$d89yrzvruVFo5UNQxq_U_J8jhVE(IosgramFeaturesActivity r0) {
        r0.lambda$onActivityResultFragment$20();
    }

    public static /* synthetic */ void $r8$lambda$i7XN7Gkxon4gf6M2tRg7tVICWeI(IosgramFeaturesActivity r0, EditText r1, AlertDialog r2, int r3) {
        r0.lambda$showSearchDialog$0(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$jrFgSqAztVqBXsOqN8LudFlTIOI(IosgramFeaturesActivity r0, int r1) {
        r0.lambda$onClick$18(r1);
    }

    public static /* synthetic */ void $r8$lambda$mexD3sK_wEC_VAX2R4uBty9XdMc(IosgramFeaturesActivity r0, int r1) {
        r0.lambda$onClick$11(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$nJpsCTlqbQV8yX6yLhI0jVcx-Uc, reason: not valid java name */
    public static /* synthetic */ void m3763$r8$lambda$nJpsCTlqbQV8yX6yLhI0jVcxUc(IosgramFeaturesActivity r0, int r1) {
        r0.lambda$onClick$19(r1);
    }

    public static /* synthetic */ void $r8$lambda$sFl1CYXr6tqOz1CgZR3ii_9i0y4(IosgramFeaturesActivity r0, int r1) {
        r0.lambda$onClick$17(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetfilterQuery, reason: not valid java name */
    static /* bridge */ /* synthetic */ String m3764$$Nest$fgetfilterQuery(IosgramFeaturesActivity r0) {
        return r0.filterQuery;
    }

    /* JADX INFO: renamed from: -$$Nest$fputfilterQuery, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3765$$Nest$fputfilterQuery(IosgramFeaturesActivity r0, String r1) {
        r0.filterQuery = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$mshowSearchDialog, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3766$$Nest$mshowSearchDialog(IosgramFeaturesActivity r0) {
        r0.showSearchDialog();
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

    public IosgramFeaturesActivity() {
        this.filterQuery = "";
    }

    static /* synthetic */ SimpleActionBar access$000(IosgramFeaturesActivity r0) {
        return r0.simpleActionBar;
    }

    public View createView(Context r3) {
        setHasOwnBackground(true);
        this.fragmentView = super.createView(r3);
        this.listView.setSections();
        this.listView.setSectionsDrawBackground(true);
        if (this.simpleActionBar == null) goto L6;
        this.simpleActionBar.createMenu().addItem(71, R$drawable.msg_search);
        this.simpleActionBar.setActionBarMenuOnItemClick(new AnonymousClass1(this));
    L6:
        return this.fragmentView;
    }

    private void showSearchDialog() {
        if (getParentActivity() != null) goto L5;
        return;
    L5:
        Activity r0 = getParentActivity();
        final EditText r1 = new EditText(r0);
        r1.setSingleLine(true);
        r1.setText(this.filterQuery);
        r1.setSelection(r1.getText().length());
        r1.setHint(IosgramConfig.t("Поиск настроек iOSgram…", "Search iOSgram features…"));
        IosFonts.textViewSetTextSize(r1, 1, 16.0f);
        IosFonts.textViewSetTypeface(r1, IosFonts.regular());
        r1.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        r1.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        int r2 = AndroidUtilities.dp(14.0f);
        r1.setPadding(r2, AndroidUtilities.dp(10.0f), r2, AndroidUtilities.dp(10.0f));
        GradientDrawable r3 = new GradientDrawable();
        r3.setCornerRadius(AndroidUtilities.dp(10.0f));
        if (Theme.isCurrentThemeDark() == false) goto L8;
        int r4 = -13882322;
    L9:
        r3.setColor(r4);
        r1.setBackground(r3);
        FrameLayout r5 = new FrameLayout(r0);
        r5.setPadding(AndroidUtilities.dp(20.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(20.0f), 0);
        r5.addView(r1, LayoutHelper.createFrame(-1, -2.0f));
        AlertDialog.Builder r6 = new AlertDialog.Builder(r0);
        r6.setTitle(IosgramConfig.t("Поиск по функциям", "Search Features"));
        r6.setView(r5);
        r6.setPositiveButton(IosgramConfig.t("Найти", "Filter"), new IosgramFeaturesActivity$$ExternalSyntheticLambda0(this, r1));
        if (this.filterQuery.isEmpty() == true) goto L12;
        r6.setNeutralButton(IosgramConfig.t("Сбросить", "Clear"), new IosgramFeaturesActivity$$ExternalSyntheticLambda11(this));
    L12:
        r6.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
        showDialog(r6.create());
        AndroidUtilities.runOnUIThread(new IosgramFeaturesActivity$$ExternalSyntheticLambda15(r1), 120);
        return;
    L8:
        r4 = -1052684;
        goto L9
    }

    private /* synthetic */ void lambda$showSearchDialog$0(EditText r1, AlertDialog r2, int r3) {
        applyFilterQuery(r1.getText().toString());
    }

    private /* synthetic */ void lambda$showSearchDialog$1(AlertDialog r1, int r2) {
        applyFilterQuery("");
    }

    static /* synthetic */ void lambda$showSearchDialog$2(EditText r0) {
        r0.requestFocus();
        AndroidUtilities.showKeyboard(r0);
    }

    private void applyFilterQuery(String r3) {
        if (r3 != null) goto L4;
        String r4 = "";
    L5:
        this.filterQuery = r4;
        if (this.simpleActionBar == null) goto L13;
        SimpleActionBar r5 = this.simpleActionBar;
        if (this.filterQuery.isEmpty() == false) goto L10;
        CharSequence r0 = title();
    L11:
        r5.setTitle(r0);
        goto L13
    L10:
        r0 = title() + ": " + this.filterQuery;
    L13:
        if (this.listView != null) goto L15;
        return;
    L15:
        if (this.listView.adapter == null) goto L19;
        this.listView.adapter.update(true);
        return;
    L19:
        return;
    L4:
        r4 = r3.trim();
        goto L5
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    public void onResume() {
        super.onResume();
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(false);
        return;
    }

    public static CharSequence title() {
        return IosgramConfig.t("Функции iOSgram", "iOSgram Features");
    }

    protected CharSequence getTitle() {
        return title();
    }

    protected void fillItems(ArrayList<UItem> r7, UniversalAdapter r8) {
        r7.add(UItem.asHeader(IosgramConfig.t("Интерфейс", "Interface")));
        int r9 = IosgramConfig.hiddenSectionsCount();
        int r0 = R$drawable.ios_item_list_icons_eyeslash;
        CharSequence r1 = withNew(IosgramHiddenSectionsActivity.title().toString(), "f_hide_sections_97");
        if (r9 != 0) goto L5;
        String r10 = IosgramConfig.t("Нет", "None");
    L6:
        r7.add(UItem.asButton(50, r0, r1, r10));
        r7.add(icon(UItem.asCheck(12, IosgramAccountAge.title()), R$drawable.ios_item_list_icons_cake).setChecked(IosgramAccountAge.enabled()));
        r7.add(icon(UItem.asCheck(74, IosgramConfig.t("Свайп между вкладками", "Swipe Between Tabs")), R$drawable.ios_item_list_icons_multiple).setChecked(IosgramConfig.isTabSwipeEnabled()));
        r7.add(icon(UItem.asCheck(64, IosgramConfig.t("Праздничные эффекты", "Holiday Effects")), R$drawable.ios_item_list_icons_appearance).setChecked(IosgramConfig.holidayEffectsEnabled()));
        if (IosgramConfig.holidayEffectsEnabled() == false) goto L9;
        r7.add(UItem.asButton(65, R$drawable.ios_item_list_icons_view, IosgramConfig.t("Эффект", "Seasonal Effect"), IosgramHolidayView.previewModeName(IosgramHolidayView.previewMode())));
    L9:
        r7.add(UItem.asShadow(IosgramConfig.t("ID и дата регистрации видны в профиле: удержите имя пользователя (@…) — в меню будет «Скопировать ID» и примерная дата регистрации. «Праздничные эффекты» включают лёгкий снег с 24 декабря по 8 января, сердечки 14 февраля и интерактивного паучка в шапке на Хэллоуин.", "ID and join date are in the profile: hold the username (@…) — the menu has «Copy ID» and the approximate join date. «Holiday Effects» show gentle snow Dec 24 – Jan 8, hearts on Feb 14, and an interactive hanging spider in the header on Halloween.")));
        r7.add(UItem.asHeader(IosgramConfig.t("Браузер и защита", "Browser & Protection")));
        r7.add(icon(UItem.asCheck(97, IosgramConfig.t("Блокировщик рекламы в браузере", "Built-in Browser AdBlock")), R$drawable.ios_item_list_icons_noads).setChecked(IosgramAdBlock.enabled()));
        r7.add(icon(UItem.asCheck(98, IosgramConfig.t("Проверка ссылок и файлов на угрозы", "Scan Chat Links & Files for Risks")), R$drawable.ios_item_list_icons_antispam).setChecked(IosgramSafetyGuard.enabled()));
        r7.add(UItem.asShadow(IosgramConfig.t("Рекламные и трекинговые скрипты блокируются во встроенном браузере iOSgram, а подозрительные ссылки и вложения отмечаются предупреждением прямо в чате.", "Ad and tracker scripts are blocked in the built-in iOSgram browser, and suspicious links or attachments get an inline warning in chats.")));
        if (UserConfig.getActivatedAccountsCount() <= 1) goto L12;
    L13:
        r7.add(UItem.asHeader(IosgramConfig.t("Аккаунты", "Accounts")));
        r7.add(icon(UItem.asCheck(41, IosgramConfig.t("Свои настройки у аккаунта", "Settings per Account")), R$drawable.ios_item_list_icons_multiple).setChecked(IosgramAccountProfiles.enabled()));
        r7.add(UItem.asShadow(IosgramConfig.t("У каждого аккаунта свои настройки приложения: тема и ночной режим, цвета, оформление iOS, локальный Premium, переключатели iOSgram. Сеть, прокси и обновления общие. При переключении на аккаунт с другими настройками приложение перезапустится.", "Every account keeps its own app settings: theme and night mode, colours, iOS appearance, local Premium, iOSgram switches. Network, proxy and updates stay shared. Switching to an account with different settings restarts the app.")));
    L14:
        r7.add(UItem.asHeader(IosgramConfig.t("Меню", "Menus")));
        r7.add(UItem.asButton(8, R$drawable.ios_item_list_icons_messages, withNew(IosgramConfig.t("Меню чата", "Chat Menu"), "chat_menu_edit")));
        r7.add(UItem.asButton(10, R$drawable.ios_item_list_icons_multiple, IosgramChatMenuActivity.tabMenuTitle()));
        r7.add(UItem.asShadow(IosgramConfig.t("«Меню чата» — действия по удержанию чата в списке (статистика, экспорт чата, архив, очистить…). «Меню вкладок» — своё меню у каждой вкладки внизу (звонки, контакты, чаты, настройки, профиль, музыка) по удержанию; боты и ссылки — в меню «Чаты».", "«Chat Menu» — actions when you hold a chat (statistics, download, archive, clear…). «Tab Menus» — every bottom tab (calls, contacts, chats, settings, profile, music) has its own hold menu; bots and links live in the «Chats» one.")));
        r7.add(UItem.asHeader(IosgramConfig.t("Локальный Premium", "Local Premium")));
        r7.add(icon(UItem.asCheck(13, IosgramConfig.t("Локальный Premium", "Local Premium")), R$drawable.ios_item_list_icons_premium).setChecked(IosgramLocalPremium.enabled()));
        TLRPC.User r11 = UserConfig.getInstance(this.currentAccount).getCurrentUser();
        if (r11 != null) goto L17;
    L19:
        String r12 = IosgramConfig.t("Включает на этом устройстве всё, что Telegram Premium решает в самом приложении: премиум-эмодзи и стикеры у вас в панелях, иконки, лимиты в интерфейсе. Видно только вам — сервер об этом не знает, поэтому отправка премиум-эмодзи другим, эмодзи-статус и цвета профиля для других не заработают. При покупке настоящего Premium режим выключится сам.", "Turns on, on this device, everything Telegram Premium decides inside the app: premium emoji and stickers in your panels, icons, UI limits. Only you see it — the server doesn't know, so sending premium emoji to others, emoji status and profile colours for others won't work. Turns itself off when you buy real Premium.");
    L20:
        r7.add(UItem.asShadow(r12));
        r7.add(UItem.asHeader(IosgramConfig.t("Шапка профиля", "Profile Header")));
        r7.add(icon(UItem.asCheck(15, IosgramConfig.t("Свои шапки профилей", "Custom Profile Headers")), R$drawable.ios_item_list_icons_wallpaper).setChecked(IosgramLocalPremium.headersEnabled()));
        if (IosgramLocalPremium.headersEnabled() == false) goto L27;
        long r2 = UserConfig.getInstance(this.currentAccount).getClientUserId();
        int r13 = R$drawable.ios_item_list_icons_photo;
        String r4 = IosgramConfig.t("Моя шапка профиля", "My Profile Header");
        if (IosgramLocalPremium.hasHeader(r2) == false) goto L25;
        String r3 = IosgramConfig.t("Своя", "Custom");
    L26:
        r7.add(UItem.asButton(14, r13, r4, r3));
        r7.add(UItem.asShadow(null));
        r7.add(UItem.asHeader(IosgramConfig.t("Затемнение шапки", "Header Dimming")));
        r7.add(UItem.asIntSlideView(1, 0, IosgramLocalPremium.headerDim(), 100, new IosgramFeaturesActivity$$ExternalSyntheticLambda9(), new IosgramFeaturesActivity$$ExternalSyntheticLambda10()));
        r7.add(UItem.asHeader(IosgramConfig.t("Размытие шапки", "Header Blur")));
        r7.add(UItem.asIntSlideView(1, 0, IosgramLocalPremium.headerBlur(), 100, new IosgramFeaturesActivity$$ExternalSyntheticLambda12(), new IosgramFeaturesActivity$$ExternalSyntheticLambda13()));
        goto L27
    L25:
        r3 = IosgramConfig.t("Нет", "None");
    L27:
        r7.add(UItem.asShadow(IosgramConfig.t("Любая картинка в шапке профиля — своего и чужих (в чужом профиле: ⋯ → «Своя шапка профиля»), одна на человека. Видно только на этом устройстве, Premium не нужен.", "Any picture as a profile header — yours and other people's (in their profile: ⋯ → «Custom Profile Header»), one per person. Visible only on this device, no Premium needed.")));
        r7.add(UItem.asHeader(IosgramConfig.t("Режим призрака", "Ghost Mode")));
        r7.add(icon(UItem.asCheck(51, withNew(IosgramConfig.t("Не читать личные чаты", "Don't Read Private Chats"), "f_ghost")), R$drawable.ios_item_list_icons_eyeslash).setChecked(IosgramGhost.noRead()));
        r7.add(icon(UItem.asCheck(75, IosgramConfig.t("Не читать группы и каналы", "Don't Read Groups & Channels")), R$drawable.ios_item_list_icons_eyeslash).setChecked(IosgramGhost.noReadChannels()));
        r7.add(icon(UItem.asCheck(52, withNew(IosgramConfig.t("Не показывать «печатает»", "Don't Send «typing»"), "f_ghost")), R$drawable.ios_item_list_icons_messages).setChecked(IosgramGhost.noTyping()));
        r7.add(icon(UItem.asCheck(53, withNew(IosgramConfig.t("Не показывать «в сети»", "Don't Show «online»"), "f_ghost")), R$drawable.ios_item_list_icons_lastseen).setChecked(IosgramGhost.noOnline()));
        r7.add(icon(UItem.asCheck(54, withNew(IosgramConfig.t("Смотреть истории незаметно", "View Stories Anonymously"), "f_ghost")), R$drawable.ios_item_list_icons_stories).setChecked(IosgramGhost.noStories()));
        r7.add(UItem.asShadow(IosgramConfig.t("Собеседники не видят, что вы читаете, печатаете или в сети, пока вы пользуетесь этим телефоном. Telegram на компьютере или в браузере в том же аккаунте этих настроек не знает — открытый там, он покажет вас «в сети» как обычно. «Прочитано»: собеседник видит одну галочку, прослушанные голосовые и кружки тоже не отмечаются; как только вы сами напишете в чат, Telegram отметит его прочитанным. «В сети»: время «был(а)» не обновляется. Истории: автор не увидит вас среди зрителей.", "Others don't see you read, type or be online while you use this phone. Telegram on a computer or in a browser on the same account doesn't know these settings — when open there, it shows you «online» as usual. Read receipts: the other side sees one tick, played voice and video messages aren't reported either; once you write in the chat, Telegram marks it read. Online: your «last seen» doesn't update. Stories: the author won't see you among viewers.")));
        r7.add(UItem.asHeader(IosgramConfig.t("Сообщения", "Messages")));
        r7.add(UItem.asButton(44, R$drawable.ios_item_list_icons_hand, withNew(IosgramConfig.t("Двойное нажатие", "Double Tap"), "f_double_tap"), IosgramConfig.doubleTapActionName(IosgramConfig.doubleTapAction())));
        r7.add(icon(UItem.asCheck(67, IosgramConfig.t("Меню только по удержанию", "Context Menu on Hold Only")), R$drawable.ios_item_list_icons_messages).setChecked(IosgramConfig.holdMenuOnly()));
        r7.add(icon(UItem.asCheck(66, IosgramConfig.t("Вычисления в поле ввода", "Inline Input Calculations")), R$drawable.ios_item_list_icons_richtext).setChecked(IosgramConfig.inlineCalcEnabled()));
        r7.add(icon(UItem.asCheck(45, withNew(IosgramConfig.t("Подтверждать отправку", "Confirm Sending"), "f_confirm_send")), R$drawable.ios_item_list_icons_checkbox).setChecked(IosgramConfig.confirmSendMedia()));
        r7.add(icon(UItem.asCheck(46, withNew(IosgramConfig.t("Счётчик символов", "Character Counter"), "f_char_counter")), R$drawable.ios_item_list_icons_tag).setChecked(IosgramConfig.inputCharCounter()));
        r7.add(icon(UItem.asCheck(63, IosgramConfig.t("Сохранять историю для статистики", "Keep History for Statistics")), R$drawable.ios_item_list_icons_stats).setChecked(IosgramDialogStats.keepHistory()));
        r7.add(UItem.asShadow(IosgramConfig.t("«Вычисления в поле ввода» подсказывают результат выражений («145 * 18 =»), единиц измерения («5 миль в км», «98.6 F в C») и часовых поясов («15:30 NY в МСК») прямо над строкой ввода — нажмите на подсказку, чтобы вставить ответ. «Меню только по удержанию» отключает всплывающее меню по одиночному касанию сообщения.", "«Inline Input Calculations» evaluate math («145 * 18 =»), units («5 miles in km», «98.6 F in C») and time zones («15:30 NY in MSK») right above the message field — tap the pill to insert the result. «Context Menu on Hold Only» prevents single-tap bubble menus.")));
        r7.add(UItem.asHeader(IosgramConfig.t("Удалённые и правки", "Deleted and Edited")));
        r7.add(icon(UItem.asCheck(55, withNew(IosgramConfig.t("Сохранять удалённые", "Keep Deleted Messages"), "f_keep_deleted")), R$drawable.ios_item_list_icons_delete).setChecked(IosgramDeleted.enabled()));
        if (IosgramDeleted.enabled() == false) goto L30;
        r7.add(UItem.asButton(68, R$drawable.ios_item_list_icons_messages, IosgramConfig.t("Чаты для сохранения", "Chats to Save"), IosgramDeleted.filterSummary(this.currentAccount)));
    L30:
        r7.add(icon(UItem.asCheck(56, withNew(IosgramConfig.t("История правок", "Edit History"), "f_edit_history")), R$drawable.ios_item_list_icons_clock).setChecked(IosgramEditHistory.enabled()));
        if (IosgramEditHistory.enabled() == false) goto L33;
        r7.add(UItem.asButton(57, IosgramConfig.t("Очистить историю правок", "Clear Edit History")).red());
    L33:
        r7.add(UItem.asShadow(IosgramConfig.t("Работает только на этом устройстве и для сообщений, которые уже успели сюда прийти. «Сохранять удалённые» — если собеседник или админ удалит сообщение, оно останется у вас с пометкой «удалено» у времени; то, что вы удаляете сами в этом приложении, удаляется как обычно. «История правок» — до изменения сообщения запоминается прежний текст; посмотреть: долгое нажатие на сообщение с пометкой «изменено» → «История правок».", "Works on this device only and for messages that have already arrived here. «Keep Deleted Messages»: if someone or an admin deletes a message, it stays with a «deleted» mark next to the time; what you delete yourself in this app is deleted as usual. «Edit History» remembers the previous text before a message is edited; to view it, long-press an «edited» message → «Edit History».")));
        r7.add(UItem.asHeader(IosgramConfig.t("Медиа", "Media")));
        r7.add(icon(UItem.asCheck(49, withNew(IosgramConfig.t("Фото в HD по умолчанию", "Photos in HD by Default"), "f_media")), R$drawable.ios_item_list_icons_photo).setChecked(SharedConfig.photoHighQualityDefault));
        r7.add(icon(UItem.asCheck(58, withNew(IosgramConfig.t("Аватары в высоком качестве", "High-Quality Avatars"), "f_hq_avatars")), R$drawable.ios_item_list_icons_profile).setChecked(IosgramConfig.hqAvatars()));
        r7.add(icon(UItem.asCheck(47, withNew(IosgramConfig.t("Автовоспроизведение видео", "Autoplay Videos"), "f_media")), R$drawable.ios_item_list_icons_play).setChecked(SharedConfig.isAutoplayVideo()));
        r7.add(icon(UItem.asCheck(48, withNew(IosgramConfig.t("Автовоспроизведение GIF и кружков", "Autoplay GIFs and Video Messages"), "f_media")), R$drawable.ios_item_list_icons_gif).setChecked(SharedConfig.isAutoplayGifs()));
        r7.add(UItem.asShadow(IosgramConfig.t("«Фото в HD» — фото отправляются в высоком качестве (до 2560 пикс.), пока вы не переключите HD в редакторе; без сжатия совсем — «Отправить как файл» в меню вложений. «Аватары в высоком качестве» — в списке чатов грузятся большие аватары (640 пикс. вместо 160): чётче на экранах с высокой плотностью, но больше трафика и памяти. Автовоспроизведение — то же, что в «Энергосбережении»: выключите, чтобы видео, GIF и кружки в чатах не запускались сами.", "«Photos in HD» sends photos in high quality (up to 2560 px) until you switch HD off in the editor; fully uncompressed — «Send as File» in the attachment menu. «High-Quality Avatars» loads big avatars (640 px instead of 160) in the chat list: sharper on dense screens, but more traffic and memory. Autoplay is the same as in Power Saving: turn it off so videos, GIFs and video messages in chats don't start by themselves.")));
        r7.add(UItem.asHeader(IosgramConfig.t("Видеосообщения (кружки)", "Video Messages")));
        r7.add(icon(UItem.asCheck(16, IosgramConfig.t("Своя камера iOSgram", "iOSgram Camera")), R$drawable.ios_item_list_icons_video).setChecked(IosgramRoundCamera.enabled()));
        if (IosgramRoundCamera.enabled() == false) goto L37;
        r7.add(UItem.asButton(17, R$drawable.ios_item_list_icons_photo, IosgramConfig.t("Качество", "Quality"), IosgramRoundCamera.qualityName(IosgramRoundCamera.quality())));
        r7.add(icon(UItem.asCheck(20, IosgramConfig.t("Мгновенный переворот", "Instant Flip")), R$drawable.ios_item_list_icons_speed).setChecked(IosgramRoundCamera.fastFlip()));
        r7.add(icon(UItem.asCheck(19, IosgramConfig.t("Стабилизация", "Stabilization")), R$drawable.ios_item_list_icons_hand).setChecked(IosgramRoundCamera.stabilization()));
        r7.add(icon(UItem.asCheck(18, IosgramConfig.t("60 кадров/с", "60 fps")), R$drawable.ios_item_list_icons_play).setChecked(IosgramRoundCamera.fps60()));
        r7.add(UItem.asButton(59, R$drawable.ios_item_list_icons_view, IosgramConfig.t("Камера при запуске", "Start Camera"), IosgramRoundCamera.startCameraName(IosgramRoundCamera.startCamera())));
        r7.add(UItem.asButton(62, R$drawable.ios_item_list_icons_wallpaper, IosgramConfig.t("Фильтр", "Filter"), IosgramRoundCamera.filterName(IosgramRoundCamera.filter())));
        r7.add(UItem.asButton(60, R$drawable.ios_item_list_icons_appearance, IosgramConfig.t("Цвет фронтальной вспышки", "Front Flash Color"), IosgramRoundCamera.flashColorName(IosgramRoundCamera.flashColorIndex())));
        r7.add(icon(UItem.asCheck(61, IosgramConfig.t("Ползунки зума и экспозиции", "Zoom & Exposure Sliders")), R$drawable.ios_item_list_icons_settings).setChecked(IosgramRoundCamera.sliders()));
    L37:
        if (IosgramRoundCamera.enabled() == false) goto L39;
        String r14 = IosgramConfig.t("Кружки снимаются через собственный конвейер Camera2: выше разрешение и битрейт, ровная частота кадров, автофокус для видео. «Мгновенный переворот» заранее открывает обе камеры, если телефон умеет держать их одновременно, — тогда переворот без паузы. 60 кадров/с — только если камера это поддерживает. Во время съёмки: двойное касание кружка — переворот камеры, кнопка фильтра у вспышки — следующий фильтр, долгое нажатие на вспышку — её цвет; ползунок под кружком — плавный зум (держится, не прыгает обратно), справа — экспозиция.", "Video messages are recorded through iOSgram's own Camera2 pipeline: higher resolution and bitrate, steady frame rate, video autofocus. «Instant Flip» opens both cameras in advance when the phone can keep them open together, so flipping has no pause. 60 fps only where the camera supports it. While recording: double-tap the circle to flip the camera, the filter button next to the flash picks the next filter, long-press the flash to change its colour; the slider under the circle is a steady zoom (it stays put), the one on the right is exposure.");
    L40:
        r7.add(UItem.asShadow(r14));
        r7.add(UItem.asHeader(IosgramConfig.t("Звонки", "Calls")));
        r7.add(icon(UItem.asCheck(2, IosgramConfig.t("Подтверждать звонки", "Confirm Calls")), R$drawable.ios_item_list_icons_phone).setChecked(IosgramConfig.confirmCalls()));
        r7.add(UItem.asButton(43, R$drawable.ios_item_list_icons_add, withNew(IosgramConfig.t("Своя кнопка в чате", "Custom Chat Button"), "f_header_btn_97"), IosgramConfig.chatHeaderButtonName(IosgramConfig.chatHeaderButton())));
        r7.add(UItem.asShadow(IosgramConfig.t("«Подтверждать звонки» — перед аудио- и видеозвонком спросит «Позвонить?». «Своя кнопка в чате» — круглая кнопка слева от аватара в шапке чата для действия, которым вы пользуетесь чаще всего; в меню чата это действие больше не дублируется.", "«Confirm Calls» asks «Call?» before a voice or video call. «Custom Chat Button» is a round button left of the avatar in the chat header for the action you use most; it is no longer repeated in the chat menu.")));
        r7.add(UItem.asHeader(IosgramConfig.t("Приложение", "App")));
        r7.add(UItem.asButton(9, R$drawable.ios_item_list_icons_update, withNew(IosgramConfig.t("Обновление ПО", "Software Update"), "features_updates")));
        r7.add(UItem.asButton(69, R$drawable.ios_item_list_icons_upload, IosgramConfig.t("Экспорт настроек iOSgram", "Export iOSgram Settings")));
        r7.add(UItem.asButton(70, R$drawable.ios_item_list_icons_download, IosgramConfig.t("Импорт настроек iOSgram", "Import iOSgram Settings")));
        r7.add(UItem.asShadow(IosgramConfig.t("Свои обновления iOSgram по ссылке на APK-файл, а также перенос настроек iOSgram в JSON-файл.", "Own iOSgram updates from a link to an APK file, plus JSON backup/restore of your iOSgram settings.")));
        r7.add(UItem.asHeader(IosgramConfig.t("Загрузка", "Downloads")));
        r7.add(icon(UItem.asCheck(3, IosgramConfig.t("Ускорить загрузку", "Faster Downloads")), R$drawable.ios_item_list_icons_speed).setChecked(IosgramConfig.downloadBoost()));
        r7.add(UItem.asShadow(IosgramConfig.t("Файлы скачиваются крупными частями в несколько потоков, как в Telegram Premium. Сервер может ограничивать скорость аккаунтам без Premium — тогда прирост будет меньше.", "Files download in larger parts over several connections, as with Telegram Premium. The server may still limit speed for accounts without Premium, so the gain can be smaller.")));
        if (this.filterQuery.isEmpty() == true) goto L44;
        filterItemsInPlace(r7, this.filterQuery);
        return;
    L44:
        return;
    L39:
        r14 = IosgramConfig.t("Выключено — кружки снимаются как в обычном Telegram.", "Off — video messages are recorded as in stock Telegram.");
        goto L40
    L17:
        if (r11.premium == false) goto L19;
        r12 = IosgramConfig.t("У вас настоящая подписка Telegram Premium — локальный режим не нужен и выключается сам.", "You have a real Telegram Premium subscription — the local mode isn't needed and turns itself off.");
        goto L20
    L12:
        if (IosgramAccountProfiles.enabled() == false) goto L14;
    L5:
        r10 = String.valueOf(r9);
        goto L6
    }

    static /* synthetic */ CharSequence lambda$fillItems$3(Integer r1) {
        return r1 + "%";
    }

    static /* synthetic */ void lambda$fillItems$4(Integer r1) {
        IosgramLocalPremium.setHeaderLook(r1.intValue(), IosgramLocalPremium.headerBlur());
    }

    static /* synthetic */ CharSequence lambda$fillItems$5(Integer r1) {
        return r1 + "%";
    }

    static /* synthetic */ void lambda$fillItems$6(Integer r1) {
        IosgramLocalPremium.setHeaderLook(IosgramLocalPremium.headerDim(), r1.intValue());
    }

    private static void filterItemsInPlace(ArrayList<UItem> r10, String r11) {
        String r0 = r11.toLowerCase(Locale.ROOT);
        ArrayList r1 = new ArrayList();
        int r3 = 0;
        UItem r4 = null;
    L4:
        if (r3 >= r10.size()) goto L32;
        UItem r5 = r10.get(r3);
        if (r5 == null) goto L31;
        String r7 = "";
        if (r5.text == null) goto L10;
        String r6 = r5.text.toString().toLowerCase(Locale.ROOT);
    L12:
        if (r5.textValue == null) goto L15;
        r7 = r5.textValue.toString().toLowerCase(Locale.ROOT);
    L15:
        if (r5.viewType != 0) goto L18;
        r4 = r5;
        goto L31
    L18:
        if (r5.viewType == 7) goto L31;
        if (r6.contains(r0) == false) goto L22;
    L28:
        if (r4 == null) goto L30;
        r1.add(r4);
        r4 = null;
    L30:
        r1.add(r5);
        goto L31
    L22:
        if (r7.contains(r0) == true) goto L28;
        if (r4 == null) goto L31;
        if (r4.text == null) goto L31;
        if (r4.text.toString().toLowerCase(Locale.ROOT).contains(r0) == false) goto L31;
    L10:
        r6 = "";
    L31:
        r3 = r3 + 1;
        goto L4
    L32:
        r10.clear();
        if (r1.isEmpty() == false) goto L36;
        r10.add(UItem.asShadow(IosgramConfig.t("По запросу «" + r11 + "» ничего не найдено.", "Nothing found for «" + r11 + "».")));
        return;
    L36:
        r10.addAll(r1);
        r10.add(UItem.asShadow(null));
    }

    private static UItem icon(UItem r0, int r1) {
        r0.iconResId = r1;
        return r0;
    }

    private CharSequence withNew(String r3, String r4) {
        if (IosgramHints.wasShown(r4) == false) goto L5;
        return r3;
    L5:
        SpannableStringBuilder r2 = new SpannableStringBuilder(r3);
        r2.append("  ");
        String r5 = IosgramConfig.t("НОВОЕ", "NEW");
        FilterCreateActivity.NewSpan r6 = new FilterCreateActivity.NewSpan(10.0f);
        r6.setText(r5);
        r6.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
        int r0 = r2.length();
        r2.append(r5);
        r2.setSpan(r6, r0, r2.length(), 33);
        return r2;
    }

    protected void onClick(UItem r7, View r8, int r9, float r10, float r11) {
        int r12 = r7.id;
        switch(r12) {
            case 1: goto L318;
            case 2: goto L317;
            case 3: goto L316;
            case 4: goto L315;
            case 5: goto L314;
            case 6: goto L301;
            case 7: goto L292;
            case 8: goto L290;
            case 9: goto L288;
            case 10: goto L286;
            case 11: goto L285;
            case 12: goto L284;
            case 13: goto L283;
            case 14: goto L277;
            case 15: goto L271;
            case 16: goto L265;
            case 17: goto L256;
            case 18: goto L255;
            case 19: goto L254;
            case 20: goto L253;
            case 21: goto L252;
            default: goto L5;
        };
    L252:
        boolean r13 = !IosgramRoundCamera.startRear();
        IosgramRoundCamera.setStartRear(r13);
    L325:
        if ((r8 instanceof TextCheckCell) == false) goto L328;
        ((TextCheckCell) r8).setChecked(r13);
    L328:
        if (this.listView != null) goto L330;
        return;
    L330:
        if (this.listView.adapter == null) goto L423;
        this.listView.adapter.update(true);
        return;
    L423:
        return;
    L253:
        r13 = !IosgramRoundCamera.fastFlip();
        IosgramRoundCamera.setFastFlip(r13);
        goto L325
    L254:
        r13 = !IosgramRoundCamera.stabilization();
        IosgramRoundCamera.setStabilization(r13);
        goto L325
    L255:
        r13 = !IosgramRoundCamera.fps60();
        IosgramRoundCamera.setFps60(r13);
        goto L325
    L256:
        ItemOptions r14 = ItemOptions.makeOptions(this, r8);
        final int r15 = 0;
    L257:
        if (r15 > 2) goto L263;
        if (r15 != IosgramRoundCamera.quality()) goto L261;
        boolean r16 = true;
    L262:
        r14.addIosChoice(r16, IosgramRoundCamera.qualityName(r15), new IosgramFeaturesActivity$$ExternalSyntheticLambda7(this, r15));
        r15 = r15 + 1;
        goto L257
    L261:
        r16 = false;
        goto L262
    L263:
        r14.setGravity(5).show();
        return;
    L265:
        IosgramRoundCamera.setEnabled(!IosgramRoundCamera.enabled());
        if (this.listView != null) goto L268;
        return;
    L268:
        if (this.listView.adapter == null) goto L415;
        this.listView.adapter.update(true);
        return;
    L415:
        return;
    L271:
        IosgramLocalPremium.setHeadersEnabled(!IosgramLocalPremium.headersEnabled());
        if (this.listView != null) goto L274;
        return;
    L274:
        if (this.listView.adapter == null) goto L417;
        this.listView.adapter.update(true);
        return;
    L417:
        return;
    L277:
        final long r17 = UserConfig.getInstance(this.currentAccount).getClientUserId();
        if (IosgramLocalPremium.hasHeader(r17) == false) goto L281;
        ItemOptions.makeOptions(this, r8).add(R$drawable.msg_photos, IosgramConfig.t("Выбрать другую картинку", "Choose Another Picture"), new IosgramFeaturesActivity$$ExternalSyntheticLambda5(this)).add(R$drawable.msg_delete, IosgramConfig.t("Убрать шапку", "Remove Header"), true, new IosgramFeaturesActivity$$ExternalSyntheticLambda6(this, r17)).setGravity(5).show();
        return;
    L281:
        pickHeader();
        return;
    L283:
        r13 = !IosgramLocalPremium.enabled();
        IosgramLocalPremium.setEnabled(r13);
        goto L325
    L284:
        r13 = !IosgramAccountAge.enabled();
        IosgramAccountAge.setEnabled(r13);
        goto L325
    L285:
        r13 = !IosgramAccent.accentIcons();
        IosgramAccent.setAccentIcons(r13);
        goto L325
    L286:
        presentFragment(new IosgramChatMenuActivity(2));
        return;
    L288:
        IosgramHints.markShown("features_updates");
        presentFragment(new IosgramUpdateActivity());
        return;
    L290:
        presentFragment(new IosgramChatMenuActivity());
        return;
    L292:
        IosgramTabs.reset();
        MainTabsActivity r18 = MainTabsActivity.iosgramCurrent();
        if (r18 == null) goto L296;
        r18.onIosConfigChanged();
    L296:
        if (this.listView != null) goto L298;
        return;
    L298:
        if (this.listView.adapter == null) goto L419;
        this.listView.adapter.update(true);
        return;
    L419:
        return;
    L301:
        BaseFragment r19 = MainTabsActivity.iosgramCurrent();
        if (r19 != null) goto L304;
        return;
    L304:
        if (getParentLayout() == null) goto L421;
        Iterator r20 = new ArrayList(getParentLayout().getFragmentStack()).iterator();
    L307:
        if (r20.hasNext() == false) goto L312;
        BaseFragment r21 = (BaseFragment) r20.next();
        if (r21 == r19) goto L307;
        if (r21 == this) goto L307;
        getParentLayout().removeFragmentFromStack(r21);
        goto L307
    L312:
        finishFragment();
        Objects.requireNonNull(r19);
        AndroidUtilities.runOnUIThread(new DialogsActivity$.ExternalSyntheticLambda113(r19), 380);
        return;
    L421:
        return;
    L314:
        r13 = !IosgramConfig.inAppBrowser();
        IosgramConfig.setInAppBrowser(r13);
        IosgramHints.markShown("features_browser");
        goto L325
    L315:
        r13 = !IosgramConfig.inAppViewer();
        IosgramConfig.setInAppViewer(r13);
        IosgramHints.markShown("features_viewer");
        goto L325
    L316:
        r13 = !IosgramConfig.downloadBoost();
        IosgramConfig.setDownloadBoost(r13);
        goto L325
    L317:
        r13 = !IosgramConfig.confirmCalls();
        IosgramConfig.setConfirmCalls(r13);
        goto L325
    L318:
        r13 = !IosgramConfig.hideStories();
        IosgramConfig.setHideStories(r13);
        int r22 = 0;
    L319:
        if (r22 >= 5) goto L325;
        if (UserConfig.getInstance(r22).isClientActivated() == false) goto L323;
        NotificationCenter.getInstance(r22).postNotificationName(NotificationCenter.storiesUpdated, new Object[0]);
        NotificationCenter.getInstance(r22).postNotificationName(NotificationCenter.updateInterfaces, new Object[]{Integer.valueOf(MessagesController.UPDATE_MASK_ALL)});
    L323:
        r22 = r22 + 1;
        goto L319
    L5:
        switch(r12) {
            case 40: goto L240;
            case 41: goto L236;
            case 42: goto L232;
            case 43: goto L223;
            case 44: goto L214;
            case 45: goto L208;
            case 46: goto L202;
            case 47: goto L196;
            case 48: goto L190;
            case 49: goto L184;
            case 50: goto L182;
            case 51: goto L159;
            case 52: goto L159;
            case 53: goto L159;
            case 54: goto L159;
            case 55: goto L153;
            case 56: goto L147;
            case 57: goto L145;
            case 58: goto L139;
            case 59: goto L130;
            case 60: goto L120;
            case 61: goto L119;
            case 62: goto L109;
            case 63: goto L103;
            case 64: goto L97;
            case 65: goto L88;
            case 66: goto L82;
            case 67: goto L76;
            case 68: goto L74;
            case 69: goto L335;
            case 70: goto L333;
            default: goto L6;
        };
    L6:
        switch(r12) {
            case 72: goto L62;
            case 73: goto L59;
            case 74: goto L52;
            case 75: goto L159;
            case 76: goto L49;
            default: goto L7;
        };
    L7:
        switch(r12) {
            case 96: goto L45;
            case 97: goto L38;
            case 98: goto L32;
            case 99: goto L26;
            default: goto L8;
        };
    L8:
        switch(r12) {
            case 9134: goto L24;
            case 9135: goto L22;
            case 9136: goto L10;
            default: goto L424;
        };
    L10:
        boolean r23 = !IosConfig.profileV2();
        IosConfig.setProfileV2(r23);
        if ((r8 instanceof TextCheckCell) == false) goto L13;
        ((TextCheckCell) r8).setChecked(r23);
    L13:
        MainTabsActivity r24 = MainTabsActivity.iosgramCurrent();
        if (r24 == null) goto L17;
        r24.onIosConfigChanged();
    L17:
        if (this.listView != null) goto L19;
        return;
    L19:
        if (this.listView.adapter == null) goto L372;
        this.listView.adapter.update(true);
        return;
    L372:
        return;
    L22:
        presentFragment(new SpeechSettingsActivity());
        return;
    L24:
        presentFragment(new NewsActivity());
        return;
    L424:
        return;
    L26:
        IosgramConfig.setStrictNoDirectHttpUnderMtproto(!IosgramConfig.strictNoDirectHttpUnderMtproto());
        if (this.listView != null) goto L29;
        return;
    L29:
        if (this.listView.adapter == null) goto L374;
        this.listView.adapter.update(true);
        return;
    L374:
        return;
    L32:
        IosgramSafetyGuard.setEnabled(!IosgramSafetyGuard.enabled());
        if (this.listView != null) goto L35;
        return;
    L35:
        if (this.listView.adapter == null) goto L376;
        this.listView.adapter.update(true);
        return;
    L376:
        return;
    L38:
        IosgramAdBlock.setEnabled(!IosgramAdBlock.enabled());
        if (this.listView != null) goto L41;
        return;
    L41:
        if (this.listView.adapter == null) goto L378;
        this.listView.adapter.update(true);
        return;
    L378:
        return;
    L45:
        if (getParentActivity() == null) goto L379;
        new IosgramWrappedSheet(getParentActivity(), this.currentAccount).show();
        return;
    L379:
        return;
    L52:
        IosgramConfig.setTabSwipeEnabled(!IosgramConfig.isTabSwipeEnabled());
        if (this.listView != null) goto L55;
        return;
    L55:
        if (this.listView.adapter == null) goto L382;
        this.listView.adapter.update(true);
        return;
    L382:
        return;
    L62:
        IosgramMusicBots.showSourcesSheet(this, new IosgramFeaturesActivity$$ExternalSyntheticLambda2(this));
        return;
    L49:
        if (getParentActivity() == null) goto L380;
        final View r25 = new EditTextBoldCursor(getParentActivity());
        r25.setHint(IosgramConfig.t("Фраза (не менее 8 символов)", "Phrase (at least 8 characters)"));
        r25.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        r25.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        r25.setSingleLine(true);
        int r26 = AndroidUtilities.dp(20.0f);
        FrameLayout r27 = new FrameLayout(getParentActivity());
        r27.setPadding(r26, AndroidUtilities.dp(12.0f), r26, AndroidUtilities.dp(4.0f));
        r27.addView(r25, LayoutHelper.createFrame(-1, -2.0f));
        AlertDialog.Builder r28 = new AlertDialog.Builder(getParentActivity());
        r28.setTitle(IosgramConfig.t("Сейф «Двойное дно»", "Decoy Vault"));
        r28.setMessage(IosgramConfig.t("Вторая секретная фраза откроет правдоподобный ложный набор чатов, при этом эти чаты останутся и в обычном списке.", "A second secret phrase opens a plausible decoy chat vault while keeping those chats visible in the main chat list."));
        r28.setView(r27);
        r28.setPositiveButton(IosgramConfig.t("Создать", "Create"), new IosgramFeaturesActivity$$ExternalSyntheticLambda20(this, r25));
        r28.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
        showDialog(r28.create());
        return;
    L380:
        return;
    L59:
        if (getParentActivity() == null) goto L383;
        IosgramVoiceSpeech.showSettingsSheet(getParentActivity(), new IosgramFeaturesActivity$$ExternalSyntheticLambda3(this));
        return;
    L383:
        return;
    L74:
        presentFragment(new IosgramDeletedFilterActivity(new IosgramFeaturesActivity$$ExternalSyntheticLambda21(this)));
        return;
    L76:
        IosgramConfig.setHoldMenuOnly(!IosgramConfig.holdMenuOnly());
        if (this.listView != null) goto L79;
        return;
    L79:
        if (this.listView.adapter == null) goto L385;
        this.listView.adapter.update(true);
        return;
    L385:
        return;
    L82:
        IosgramConfig.setInlineCalcEnabled(!IosgramConfig.inlineCalcEnabled());
        if (this.listView != null) goto L85;
        return;
    L85:
        if (this.listView.adapter == null) goto L387;
        this.listView.adapter.update(true);
        return;
    L387:
        return;
    L88:
        ItemOptions r29 = ItemOptions.makeOptions(this, r8);
        int[] r30 = {0, 1, 2, 3, 4};
        int r31 = 0;
    L89:
        if (r31 >= 5) goto L95;
        final int r110 = r30[r31];
        if (r110 != IosgramHolidayView.previewMode()) goto L93;
        boolean r2 = true;
    L94:
        r29.addIosChoice(r2, IosgramHolidayView.previewModeName(r110), new IosgramFeaturesActivity$$ExternalSyntheticLambda1(this, r110));
        r31 = r31 + 1;
        goto L89
    L93:
        r2 = false;
        goto L94
    L95:
        r29.setGravity(5).show();
        return;
    L97:
        IosgramConfig.setHolidayEffectsEnabled(!IosgramConfig.holidayEffectsEnabled());
        if (this.listView != null) goto L100;
        return;
    L100:
        if (this.listView.adapter == null) goto L389;
        this.listView.adapter.update(true);
        return;
    L389:
        return;
    L103:
        IosgramDialogStats.setKeepHistory(!IosgramDialogStats.keepHistory());
        if (this.listView != null) goto L106;
        return;
    L106:
        if (this.listView.adapter == null) goto L391;
        this.listView.adapter.update(true);
        return;
    L391:
        return;
    L109:
        ItemOptions r32 = ItemOptions.makeOptions(this, r8);
        final int r33 = 0;
    L111:
        if (r33 >= 8) goto L117;
        if (r33 != IosgramRoundCamera.filter()) goto L115;
        boolean r34 = true;
    L116:
        r32.addIosChoice(r34, IosgramRoundCamera.filterName(r33), new IosgramFeaturesActivity$$ExternalSyntheticLambda18(this, r33));
        r33 = r33 + 1;
        goto L111
    L115:
        r34 = false;
        goto L116
    L117:
        r32.setGravity(5).show();
        return;
    L119:
        r13 = !IosgramRoundCamera.sliders();
        IosgramRoundCamera.setSliders(r13);
        goto L325
    L120:
        ItemOptions r35 = ItemOptions.makeOptions(this, r8);
        final int r36 = 0;
    L122:
        if (r36 >= IosgramRoundCamera.FLASH_COLORS.length) goto L128;
        if (r36 != IosgramRoundCamera.flashColorIndex()) goto L126;
        boolean r37 = true;
    L127:
        r35.addIosChoice(r37, IosgramRoundCamera.flashColorName(r36), new IosgramFeaturesActivity$$ExternalSyntheticLambda19(this, r36));
        r36 = r36 + 1;
        goto L122
    L126:
        r37 = false;
        goto L127
    L128:
        r35.setGravity(5).show();
        return;
    L130:
        ItemOptions r38 = ItemOptions.makeOptions(this, r8);
        int[] r39 = {2, 0, 1};
        int r40 = 0;
    L131:
        if (r40 >= 3) goto L137;
        final int r111 = r39[r40];
        if (r111 != IosgramRoundCamera.startCamera()) goto L135;
        boolean r3 = true;
    L136:
        r38.addIosChoice(r3, IosgramRoundCamera.startCameraName(r111), new IosgramFeaturesActivity$$ExternalSyntheticLambda17(this, r111));
        r40 = r40 + 1;
        goto L131
    L135:
        r3 = false;
        goto L136
    L137:
        r38.setGravity(5).show();
        return;
    L139:
        IosgramHints.markShown("f_hq_avatars");
        IosgramConfig.setHqAvatars(!IosgramConfig.hqAvatars());
        NotificationCenter.getInstance(this.currentAccount).postNotificationName(NotificationCenter.updateInterfaces, new Object[]{Integer.valueOf(MessagesController.UPDATE_MASK_AVATAR)});
        if (this.listView != null) goto L142;
        return;
    L142:
        if (this.listView.adapter == null) goto L393;
        this.listView.adapter.update(true);
        return;
    L393:
        return;
    L145:
        IosgramEditHistory.clear();
        BulletinFactory.of(this).createSimpleBulletin(R$raw.info, IosgramConfig.t("История правок очищена", "Edit history cleared")).show();
        return;
    L147:
        IosgramHints.markShown("f_edit_history");
        IosgramEditHistory.setEnabled(!IosgramEditHistory.enabled());
        if (this.listView != null) goto L150;
        return;
    L150:
        if (this.listView.adapter == null) goto L395;
        this.listView.adapter.update(true);
        return;
    L395:
        return;
    L153:
        IosgramHints.markShown("f_keep_deleted");
        IosgramDeleted.setEnabled(!IosgramDeleted.enabled());
        if (this.listView != null) goto L156;
        return;
    L156:
        if (this.listView.adapter == null) goto L397;
        this.listView.adapter.update(true);
        return;
    L397:
        return;
    L159:
        IosgramHints.markShown("f_ghost");
        if (r7.id != 51) goto L163;
        String r41 = "ghost_read";
    L173:
        if (r7.id != 75) goto L175;
        boolean r42 = IosgramGhost.noReadChannels();
    L176:
        IosgramGhost.set(r41, !r42);
        if (this.listView != null) goto L179;
        return;
    L179:
        if (this.listView.adapter == null) goto L399;
        this.listView.adapter.update(true);
        return;
    L399:
        return;
    L175:
        r42 = IosgramConfig.prefs().getBoolean(r41, false);
        goto L176
    L163:
        if (r7.id != 75) goto L166;
        r41 = "ghost_read_channels";
        goto L173
    L166:
        if (r7.id != 52) goto L169;
        r41 = "ghost_typing";
        goto L173
    L169:
        if (r7.id != 53) goto L171;
        r41 = "ghost_online";
        goto L173
    L171:
        r41 = "ghost_stories";
        goto L173
    L182:
        IosgramHints.markShown("f_hide_sections_97");
        presentFragment(new IosgramHiddenSectionsActivity());
        return;
    L184:
        IosgramHints.markShown("f_media");
        SharedConfig.photoHighQualityDefault = !SharedConfig.photoHighQualityDefault;
        ApplicationLoader.applicationContext.getSharedPreferences("mainconfig", 0).edit().putBoolean("photoHighQualityDefault", SharedConfig.photoHighQualityDefault).apply();
        if (this.listView != null) goto L187;
        return;
    L187:
        if (this.listView.adapter == null) goto L401;
        this.listView.adapter.update(true);
        return;
    L401:
        return;
    L190:
        IosgramHints.markShown("f_media");
        SharedConfig.toggleAutoplayGifs();
        if (this.listView != null) goto L193;
        return;
    L193:
        if (this.listView.adapter == null) goto L403;
        this.listView.adapter.update(true);
        return;
    L403:
        return;
    L196:
        IosgramHints.markShown("f_media");
        SharedConfig.toggleAutoplayVideo();
        if (this.listView != null) goto L199;
        return;
    L199:
        if (this.listView.adapter == null) goto L405;
        this.listView.adapter.update(true);
        return;
    L405:
        return;
    L202:
        IosgramHints.markShown("f_char_counter");
        IosgramConfig.setInputCharCounter(!IosgramConfig.inputCharCounter());
        if (this.listView != null) goto L205;
        return;
    L205:
        if (this.listView.adapter == null) goto L407;
        this.listView.adapter.update(true);
        return;
    L407:
        return;
    L208:
        IosgramHints.markShown("f_confirm_send");
        IosgramConfig.setConfirmSendMedia(!IosgramConfig.confirmSendMedia());
        if (this.listView != null) goto L211;
        return;
    L211:
        if (this.listView.adapter == null) goto L409;
        this.listView.adapter.update(true);
        return;
    L409:
        return;
    L214:
        IosgramHints.markShown("f_double_tap");
        ItemOptions r43 = ItemOptions.makeOptions(this, r8);
        final int r44 = 0;
    L215:
        if (r44 > 3) goto L221;
        if (r44 != IosgramConfig.doubleTapAction()) goto L219;
        boolean r45 = true;
    L220:
        r43.addIosChoice(r45, IosgramConfig.doubleTapActionName(r44), new IosgramFeaturesActivity$$ExternalSyntheticLambda16(this, r44));
        r44 = r44 + 1;
        goto L215
    L219:
        r45 = false;
        goto L220
    L221:
        r43.setGravity(5).show();
        return;
    L223:
        IosgramHints.markShown("f_header_btn_97");
        ItemOptions r46 = ItemOptions.makeOptions(this, r8);
        int[] r47 = IosgramConfig.HEADER_BTNS;
        int r48 = r47.length;
        int r112 = 0;
    L224:
        if (r112 >= r48) goto L230;
        final int r4 = r47[r112];
        if (r4 != IosgramConfig.chatHeaderButton()) goto L228;
        boolean r5 = true;
    L229:
        r46.addIosChoice(r5, IosgramConfig.chatHeaderButtonName(r4), new IosgramFeaturesActivity$$ExternalSyntheticLambda4(this, r4));
        r112 = r112 + 1;
        goto L224
    L228:
        r5 = false;
        goto L229
    L230:
        r46.setGravity(5).show();
        return;
    L232:
        IosgramPerfMonitor.setEnabled(!IosgramPerfMonitor.enabled(), getParentActivity());
        if ((r8 instanceof TextCheckCell) == false) goto L410;
        ((TextCheckCell) r8).setChecked(IosgramPerfMonitor.enabled());
        return;
    L410:
        return;
    L236:
        IosgramAccountProfiles.setEnabled(!IosgramAccountProfiles.enabled(), this.currentAccount);
        if ((r8 instanceof TextCheckCell) == false) goto L411;
        ((TextCheckCell) r8).setChecked(IosgramAccountProfiles.enabled());
        return;
    L411:
        return;
    L240:
        IosgramConfig.setHideStoriesMini(!IosgramConfig.hideStoriesMini());
        int r49 = 0;
    L241:
        if (r49 >= 5) goto L247;
        if (UserConfig.getInstance(r49).isClientActivated() == false) goto L245;
        NotificationCenter.getInstance(r49).postNotificationName(NotificationCenter.storiesUpdated, new Object[0]);
    L245:
        r49 = r49 + 1;
        goto L241
    L247:
        if (this.listView != null) goto L249;
        return;
    L249:
        if (this.listView.adapter == null) goto L413;
        this.listView.adapter.update(true);
        return;
    L413:
        return;
    L333:
        Intent r50 = new Intent("android.intent.action.OPEN_DOCUMENT");     // Catch: Throwable -> L66
        r50.addCategory("android.intent.category.OPENABLE");     // Catch: Throwable -> L66
        r50.setType("*/*");     // Catch: Throwable -> L66
        startActivityForResult(r50, 9102);     // Catch: Throwable -> L66
        return;
    L66:
        th = move-exception;
        FileLog.e(th);
        return;
    L335:
        Intent r51 = new Intent("android.intent.action.CREATE_DOCUMENT");     // Catch: Throwable -> L71
        r51.addCategory("android.intent.category.OPENABLE");     // Catch: Throwable -> L71
        r51.setType("application/json");     // Catch: Throwable -> L71
        r51.putExtra("android.intent.extra.TITLE", "iosgram-settings-33e.json");     // Catch: Throwable -> L71
        startActivityForResult(r51, 9101);     // Catch: Throwable -> L71
        return;
    L71:
        th = move-exception;
        FileLog.e(th);
    }

    private /* synthetic */ void lambda$onClick$7(int r1) {
        IosgramConfig.setDoubleTapAction(r1);
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(true);
        return;
    }

    private /* synthetic */ void lambda$onClick$9(EditTextBoldCursor r1, AlertDialog r2, int r3) {
        if (r1.getText() == null) goto L5;
        String r4 = r1.getText().toString().trim();
    L7:
        if (IosgramHiddenChats.isValidPhrase(r4) == true) goto L10;
        BulletinFactory.of(this).createErrorBulletin(IosgramConfig.t("Фраза должна быть не короче 8 символов", "Phrase must be at least 8 characters")).show();
        return;
    L10:
        IosgramHiddenChats.getInstance(this.currentAccount).createDecoySet(r4, new IosgramFeaturesActivity$$ExternalSyntheticLambda8(this));
        return;
    L5:
        r4 = "";
        goto L7
    }

    private /* synthetic */ void lambda$onClick$8(int r2) {
        if (r2 != 0) goto L4;
    L7:
        presentFragment(new IosgramHiddenChatsActivity());
        return;
    L4:
        if (r2 == 1) goto L7;
        BulletinFactory.of(this).createErrorBulletin(IosgramConfig.t("Не удалось создать набор", "Could not create vault")).show();
    }

    private /* synthetic */ void lambda$onClick$10() {
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(true);
        return;
    }

    private /* synthetic */ void lambda$onClick$11(int r1) {
        IosgramHolidayView.setPreviewMode(r1);
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(true);
        return;
    }

    private /* synthetic */ void lambda$onClick$12() {
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(true);
        return;
    }

    private /* synthetic */ void lambda$onClick$13() {
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(true);
        return;
    }

    private /* synthetic */ void lambda$onClick$14(int r1) {
        IosgramConfig.setChatHeaderButton(r1);
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(true);
        return;
    }

    private /* synthetic */ void lambda$onClick$15(long r1) {
        IosgramLocalPremium.clearHeader(r1);
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(true);
        return;
    }

    private /* synthetic */ void lambda$onClick$16(int r1) {
        IosgramRoundCamera.setQuality(r1);
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(true);
        return;
    }

    private /* synthetic */ void lambda$onClick$17(int r1) {
        IosgramRoundCamera.setStartCamera(r1);
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(true);
        return;
    }

    private /* synthetic */ void lambda$onClick$18(int r1) {
        IosgramRoundCamera.setFilter(r1);
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(true);
        return;
    }

    private /* synthetic */ void lambda$onClick$19(int r1) {
        IosgramRoundCamera.setFlashColorIndex(r1);
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(true);
        return;
    }

    private void pickHeader() {
        startActivityForResult(IosgramLocalPremium.pickIntent(), 20769);     // Catch: Throwable -> L4
        return;
    L4:
        th = move-exception;
        FileLog.e(th);
    }

    public void onActivityResultFragment(int r3, int r4, Intent r5) {
        if (r3 != 20769) goto L11;
        if (r4 != (-1)) goto L11;
        if (r5 == null) goto L11;
        if (r5.getData() == null) goto L11;
        IosgramLocalPremium.saveHeader(UserConfig.getInstance(this.currentAccount).getClientUserId(), r5.getData(), new IosgramFeaturesActivity$$ExternalSyntheticLambda14(this));
        return;
    L11:
        if (r3 != 9101) goto L23;
        if (r4 != (-1)) goto L23;
        if (r5 == null) goto L23;
        if (r5.getData() == null) goto L23;
        boolean r6 = IosgramSettingsBackup.writeToUri(getContext(), r5.getData());
        BulletinFactory r2 = BulletinFactory.of(this);
        int r7 = R$raw.contact_check;
        if (r6 == false) goto L19;
        String r8 = "Настройки сохранены в файл";
        String r9 = "Settings exported";
    L20:
        r2.createSimpleBulletin(r7, IosgramConfig.t(r8, r9)).show();
        return;
    L19:
        r8 = "Не удалось сохранить файл";
        r9 = "Export failed";
    L23:
        if (r3 != 9102) goto L41;
        if (r4 != (-1)) goto L42;
        if (r5 != null) goto L27;
        return;
    L27:
        if (r5.getData() == null) goto L44;
        boolean r10 = IosgramSettingsBackup.importFromUri(getContext(), r5.getData());
        if (r10 == false) goto L35;
        IosgramAccountProfiles.applySoftReload(getParentActivity(), this.currentAccount);
        if (this.listView == null) goto L35;
        if (this.listView.adapter == null) goto L35;
        this.listView.adapter.update(true);
    L35:
        BulletinFactory r11 = BulletinFactory.of(this);
        int r12 = R$raw.contact_check;
        if (r10 == false) goto L38;
        String r13 = "Настройки импортированы";
        String r14 = "Settings imported";
    L39:
        r11.createSimpleBulletin(r12, IosgramConfig.t(r13, r14)).show();
        return;
    L38:
        r13 = "Неверный файл настроек";
        r14 = "Invalid settings file";
        goto L39
    L44:
        return;
    L42:
        return;
    }

    private /* synthetic */ void lambda$onActivityResultFragment$20() {
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(true);
        return;
    }
}
