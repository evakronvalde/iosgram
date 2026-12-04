package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.view.View;

import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/** #88 F8.12 / #97: «Скрыть разделы» — stories, Premium / Stars / Business / Gifts / Wallet and any row of «Настройки». */
public class IosgramHiddenSectionsActivity extends UniversalFragment {

    public static CharSequence title() {
        return t("Скрыть разделы", "Hide Sections");
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        return fragmentView;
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
    protected CharSequence getTitle() {
        return title();
    }

    private static int icon(int section) {
        switch (section) {
            case IosgramConfig.SECTION_PREMIUM: return org.telegram.messenger.R.drawable.ios_item_list_icons_premium;
            case IosgramConfig.SECTION_STARS: return org.telegram.messenger.R.drawable.ios_item_list_icons_stars;
            case IosgramConfig.SECTION_BUSINESS: return org.telegram.messenger.R.drawable.ios_item_list_icons_business;
            case IosgramConfig.SECTION_GIFTS: return org.telegram.messenger.R.drawable.ios_item_list_icons_gift;
            default: return org.telegram.messenger.R.drawable.ios_item_list_icons_balance;
        }
    }

    // #97: list ids — stories, then Telegram sections (bit values 1..16), then «Настройки» rows (ROW_BASE + row id)
    private static final int ID_STORIES = 1000, ID_STORIES_MINI = 1001, ROW_BASE = 2000;

    /** {SettingsActivity row id, glyph} — every row of «Настройки» that may be hidden («Функции iOSgram» stays). */
    private static final int[][] ROWS = {
        {40, org.telegram.messenger.R.drawable.ios_item_list_icons_profile},
        {59, org.telegram.messenger.R.drawable.ios_item_list_icons_status},
        {50, org.telegram.messenger.R.drawable.ios_item_list_icons_play},
        {52, org.telegram.messenger.R.drawable.ios_item_list_icons_sticker},
        {41, org.telegram.messenger.R.drawable.ios_item_list_icons_savedmessages},
        {42, org.telegram.messenger.R.drawable.ios_item_list_icons_phone},
        {43, org.telegram.messenger.R.drawable.ios_item_list_icons_members},
        {8, org.telegram.messenger.R.drawable.ios_item_list_icons_devices},
        {7, org.telegram.messenger.R.drawable.ios_item_list_icons_folder},
        {5, org.telegram.messenger.R.drawable.ios_item_list_icons_notifications},
        {3, org.telegram.messenger.R.drawable.ios_item_list_icons_privacy},
        {6, org.telegram.messenger.R.drawable.ios_item_list_icons_data},
        {2, org.telegram.messenger.R.drawable.ios_item_list_icons_appearance},
        {9, org.telegram.messenger.R.drawable.ios_item_list_icons_powersaving},
        {10, org.telegram.messenger.R.drawable.ios_item_list_icons_language},
        {17, org.telegram.messenger.R.drawable.ios_item_list_icons_support},
        {18, org.telegram.messenger.R.drawable.ios_item_list_icons_faq},
        {23, org.telegram.messenger.R.drawable.ios_item_list_icons_tips},
        {19, org.telegram.messenger.R.drawable.ios_item_list_icons_privacy},
        {65, org.telegram.messenger.R.drawable.ios_item_list_icons_stats},
    };

    private static String rowName(int id) {
        switch (id) {
            case 40: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.MyProfile);
            case 59: return t("Эмодзи-статус", "Emoji Status");
            case 50: return IosgramMyMusicActivity.title().toString();
            case 52: return IosgramStickerCatalogActivity.title().toString();
            case 41: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SavedMessages);
            case 42: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.RecentCalls);
            case 43: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.Contacts);
            case 8: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SettingsDevices);
            case 7: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SettingsFolders);
            case 5: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SettingsNotifications);
            case 3: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SettingsPrivacySecurity);
            case 6: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SettingsData);
            case 2: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SettingsChat);
            case 9: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SettingsPowerSaving);
            case 10: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SettingsLanguage);
            case 17: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.AskAQuestion);
            case 18: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.TelegramFAQ);
            case 23: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.TelegramFeatures);
            case 19: return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.PrivacyPolicy);
            case 65: return t("Отладка", "Debug");
        }
        return "";
    }

    private static UItem check(int id, int glyph, CharSequence title, boolean hidden) {
        final UItem item = UItem.asCheck(id, title).setChecked(hidden);
        item.iconResId = glyph;
        return item;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        // #97: no explanatory footers — the switches say what they hide; stories moved here from the features list
        items.add(UItem.asHeader(t("Истории", "Stories")));
        items.add(check(ID_STORIES, org.telegram.messenger.R.drawable.ios_item_list_icons_stories, t("Все истории", "All Stories"), IosgramConfig.hideStories()));
        if (!IosgramConfig.hideStories()) {
            items.add(check(ID_STORIES_MINI, org.telegram.messenger.R.drawable.ios_item_list_icons_stories, t("Истории у статуса в шапке", "Stories Next to the Status"), IosgramConfig.hideStoriesMini()));
        }
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(t("Разделы Telegram", "Telegram Sections")));
        for (int section : IosgramConfig.SECTIONS) {
            items.add(check(section, icon(section), IosgramConfig.sectionName(section), IosgramConfig.sectionHidden(section)));
        }
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(t("Строки в «Настройках»", "Rows in Settings")));
        for (int[] row : ROWS) {
            items.add(check(ROW_BASE + row[0], row[1], rowName(row[0]), IosgramConfig.settingsRowHidden(row[0])));
        }
        items.add(UItem.asShadow(null));
    }

    private static void storiesChanged() {
        for (int a = 0; a < org.telegram.messenger.UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (org.telegram.messenger.UserConfig.getInstance(a).isClientActivated()) {
                org.telegram.messenger.NotificationCenter.getInstance(a).postNotificationName(org.telegram.messenger.NotificationCenter.storiesUpdated);
                org.telegram.messenger.NotificationCenter.getInstance(a).postNotificationName(org.telegram.messenger.NotificationCenter.updateInterfaces, org.telegram.messenger.MessagesController.UPDATE_MASK_ALL);
            }
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_STORIES) {
            IosgramConfig.setHideStories(!IosgramConfig.hideStories());
            storiesChanged();
        } else if (item.id == ID_STORIES_MINI) {
            IosgramConfig.setHideStoriesMini(!IosgramConfig.hideStoriesMini());
            storiesChanged();
        } else if (item.id >= ROW_BASE) {
            IosgramConfig.toggleSettingsRowHidden(item.id - ROW_BASE);
        } else {
            IosgramConfig.toggleSectionHidden(item.id);
        }
        if (listView != null && listView.adapter != null) listView.adapter.update(true);
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
