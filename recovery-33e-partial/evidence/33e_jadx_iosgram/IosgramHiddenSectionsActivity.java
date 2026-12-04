package org.telegram.ui.iosgram;

import android.content.Context;
import android.view.View;
import java.util.ArrayList;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$string;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramHiddenSectionsActivity extends UniversalFragment {
    private static final int ID_STORIES = 1000;
    private static final int ID_STORIES_MINI = 1001;
    private static final int[][] ROWS = null;
    private static final int ROW_BASE = 2000;

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    protected boolean onLongClick(UItem r1, View r2, int r3, float r4, float r5) {
        return false;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    public IosgramHiddenSectionsActivity() {
    }

    public static CharSequence title() {
        return IosgramConfig.t("Скрыть разделы", "Hide Sections");
    }

    public View createView(Context r2) {
        setHasOwnBackground(true);
        this.fragmentView = super.createView(r2);
        this.listView.setSections();
        this.listView.setSectionsDrawBackground(true);
        return this.fragmentView;
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    protected CharSequence getTitle() {
        return title();
    }

    private static int icon(int r1) {
        if (r1 == 1) goto L19;
        if (r1 == 2) goto L17;
        if (r1 == 4) goto L15;
        if (r1 == 8) goto L13;
        return R$drawable.ios_item_list_icons_balance;
    L13:
        return R$drawable.ios_item_list_icons_gift;
    L15:
        return R$drawable.ios_item_list_icons_business;
    L17:
        return R$drawable.ios_item_list_icons_stars;
    L19:
        return R$drawable.ios_item_list_icons_premium;
    }

    static {
        ROWS = new int[][]{new int[]{40, R$drawable.ios_item_list_icons_profile}, new int[]{59, R$drawable.ios_item_list_icons_status}, new int[]{50, R$drawable.ios_item_list_icons_play}, new int[]{52, R$drawable.ios_item_list_icons_sticker}, new int[]{41, R$drawable.ios_item_list_icons_savedmessages}, new int[]{42, R$drawable.ios_item_list_icons_phone}, new int[]{43, R$drawable.ios_item_list_icons_members}, new int[]{8, R$drawable.ios_item_list_icons_devices}, new int[]{7, R$drawable.ios_item_list_icons_folder}, new int[]{5, R$drawable.ios_item_list_icons_notifications}, new int[]{3, R$drawable.ios_item_list_icons_privacy}, new int[]{6, R$drawable.ios_item_list_icons_data}, new int[]{2, R$drawable.ios_item_list_icons_appearance}, new int[]{9, R$drawable.ios_item_list_icons_powersaving}, new int[]{10, R$drawable.ios_item_list_icons_language}, new int[]{17, R$drawable.ios_item_list_icons_support}, new int[]{18, R$drawable.ios_item_list_icons_faq}, new int[]{23, R$drawable.ios_item_list_icons_tips}, new int[]{19, R$drawable.ios_item_list_icons_privacy}, new int[]{65, R$drawable.ios_item_list_icons_stats}};
    }

    private static String rowName(int r1) {
        if (r1 == 2) goto L60;
        if (r1 == 3) goto L58;
        if (r1 == 23) goto L56;
        if (r1 == 50) goto L54;
        if (r1 == 52) goto L52;
        if (r1 == 59) goto L50;
        if (r1 == 65) goto L48;
        switch(r1) {
            case 5: goto L46;
            case 6: goto L44;
            case 7: goto L42;
            case 8: goto L40;
            case 9: goto L38;
            case 10: goto L36;
            default: goto L17;
        };
    L17:
        switch(r1) {
            case 17: goto L34;
            case 18: goto L32;
            case 19: goto L30;
            default: goto L18;
        };
    L18:
        switch(r1) {
            case 40: goto L28;
            case 41: goto L26;
            case 42: goto L24;
            case 43: goto L22;
            default: goto L19;
        };
    L19:
        return "";
    L22:
        return LocaleController.getString(R$string.Contacts);
    L24:
        return LocaleController.getString(R$string.RecentCalls);
    L26:
        return LocaleController.getString(R$string.SavedMessages);
    L28:
        return LocaleController.getString(R$string.MyProfile);
    L30:
        return LocaleController.getString(R$string.PrivacyPolicy);
    L32:
        return LocaleController.getString(R$string.TelegramFAQ);
    L34:
        return LocaleController.getString(R$string.AskAQuestion);
    L36:
        return LocaleController.getString(R$string.SettingsLanguage);
    L38:
        return LocaleController.getString(R$string.SettingsPowerSaving);
    L40:
        return LocaleController.getString(R$string.SettingsDevices);
    L42:
        return LocaleController.getString(R$string.SettingsFolders);
    L44:
        return LocaleController.getString(R$string.SettingsData);
    L46:
        return LocaleController.getString(R$string.SettingsNotifications);
    L48:
        return IosgramConfig.t("Отладка", "Debug");
    L50:
        return IosgramConfig.t("Эмодзи-статус", "Emoji Status");
    L52:
        return IosgramStickerCatalogActivity.title().toString();
    L54:
        return IosgramMyMusicActivity.title().toString();
    L56:
        return LocaleController.getString(R$string.TelegramFeatures);
    L58:
        return LocaleController.getString(R$string.SettingsPrivacySecurity);
    L60:
        return LocaleController.getString(R$string.SettingsChat);
    }

    private static UItem check(int r0, int r1, CharSequence r2, boolean r3) {
        UItem r4 = UItem.asCheck(r0, r2).setChecked(r3);
        r4.iconResId = r1;
        return r4;
    }

    protected void fillItems(ArrayList<UItem> r8, UniversalAdapter r9) {
        r8.add(UItem.asHeader(IosgramConfig.t("Истории", "Stories")));
        r8.add(check(1000, R$drawable.ios_item_list_icons_stories, IosgramConfig.t("Все истории", "All Stories"), IosgramConfig.hideStories()));
        if (IosgramConfig.hideStories() == true) goto L5;
        r8.add(check(1001, R$drawable.ios_item_list_icons_stories, IosgramConfig.t("Истории у статуса в шапке", "Stories Next to the Status"), IosgramConfig.hideStoriesMini()));
    L5:
        r8.add(UItem.asShadow(null));
        r8.add(UItem.asHeader(IosgramConfig.t("Разделы Telegram", "Telegram Sections")));
        int[] r10 = IosgramConfig.SECTIONS;
        int r0 = r10.length;
        int r2 = 0;
    L6:
        if (r2 >= r0) goto L8;
        int r3 = r10[r2];
        r8.add(check(r3, icon(r3), IosgramConfig.sectionName(r3), IosgramConfig.sectionHidden(r3)));
        r2 = r2 + 1;
        goto L6
    L8:
        r8.add(UItem.asShadow(null));
        r8.add(UItem.asHeader(IosgramConfig.t("Строки в «Настройках»", "Rows in Settings")));
        int[][] r11 = ROWS;
        int r1 = r11.length;
        int r4 = 0;
    L9:
        if (r4 >= r1) goto L11;
        int[] r5 = r11[r4];
        int r6 = r5[0];
        r8.add(check(r6 + 2000, r5[1], rowName(r6), IosgramConfig.settingsRowHidden(r5[0])));
        r4 = r4 + 1;
        goto L9
    L11:
        r8.add(UItem.asShadow(null));
    }

    private static void storiesChanged() {
        int r1 = 0;
    L4:
        if (r1 >= 5) goto L9;
        if (UserConfig.getInstance(r1).isClientActivated() == false) goto L8;
        NotificationCenter.getInstance(r1).postNotificationName(NotificationCenter.storiesUpdated, new Object[0]);
        NotificationCenter.getInstance(r1).postNotificationName(NotificationCenter.updateInterfaces, new Object[]{Integer.valueOf(MessagesController.UPDATE_MASK_ALL)});
    L8:
        r1 = r1 + 1;
        goto L4
    }

    protected void onClick(UItem r1, View r2, int r3, float r4, float r5) {
        if (r1.id != 1000) goto L6;
        IosgramConfig.setHideStories(!IosgramConfig.hideStories());
        storiesChanged();
    L13:
        if (this.listView != null) goto L15;
        return;
    L15:
        if (this.listView.adapter == null) goto L19;
        this.listView.adapter.update(true);
        return;
    L19:
        return;
    L6:
        if (r1.id != 1001) goto L9;
        IosgramConfig.setHideStoriesMini(!IosgramConfig.hideStoriesMini());
        storiesChanged();
        goto L13
    L9:
        if (r1.id < 2000) goto L11;
        IosgramConfig.toggleSettingsRowHidden(r1.id - 2000);
        goto L13
    L11:
        IosgramConfig.toggleSectionHidden(r1.id);
        goto L13
    }
}
