package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.os.Bundle;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;

import java.util.ArrayList;
import java.util.List;

/**
 * #75 P1: the user's part of every tab-button menu (long press on a tab of the bottom bar). Each tab has its own list
 * ({@link IosgramChatMenu#tabEntries(String)}), edited on one screen ({@link IosgramChatMenuActivity}); «Чаты» holds the
 * items not tied to a screen (bots, links), «Настройки» the settings sections, the other tabs their own actions.
 */
public final class IosgramTabMenu {

    private IosgramTabMenu() {
    }

    /** Adds the tab's items (after a gap) to a menu that is about to be shown. #76 Q7: no «Изменить меню» in the menu
     *  itself — the menus are edited only in Settings → «Функции iOSgram» → «Меню вкладок». */
    public static void append(ItemOptions o, BaseFragment fragment, String tab) {
        if (o == null || fragment == null) return;
        final List<IosgramChatMenu.Entry> list = IosgramChatMenu.tabEntries(tab);
        if (list == null || list.isEmpty()) return;
        if (o.getItemsCount() > 0) o.addGap();
        for (IosgramChatMenu.Entry e : list) {
            o.add(IosgramChatMenu.KIND_BOT.equals(e.kind) ? R.drawable.msg_bot : e.icon(), e.title(), () -> open(fragment, e));
        }
    }

    public static boolean hasItems(String tab) {
        final List<IosgramChatMenu.Entry> list = IosgramChatMenu.tabEntries(tab);
        return list != null && !list.isEmpty();
    }

    /** The «Профиль» / «Музыка» tab menus — nothing stock there, only the user's items. */
    public static boolean show(BaseFragment fragment, android.view.View anchor, String tab) {
        if (fragment == null || anchor == null || fragment.getParentActivity() == null) return false;
        if (!hasItems(tab)) return false; // #76 Q7: an empty menu is not shown at all
        final ItemOptions o = ItemOptions.makeOptions(fragment, anchor);
        append(o, fragment, tab);
        o.setBlur(true);
        o.translate(0, -AndroidUtilities.dp(4));
        o.show();
        return true;
    }

    public static void open(BaseFragment f, IosgramChatMenu.Entry e) {
        if (f == null || e == null || f.getParentActivity() == null) return;
        try {
            switch (e.kind) {
                case IosgramChatMenu.KIND_SETTING: {
                    if (IosgramChatMenu.S_MY_MUSIC.equals(e.key)) {
                        // #75 P7: keep the tab bar — switch to the music tab when it is on the bar
                        final org.telegram.ui.MainTabsActivity tabs = org.telegram.ui.MainTabsActivity.iosgramCurrent();
                        if (tabs != null && tabs.iosgramOpenMusicTab()) break;
                    }
                    final BaseFragment s = settingFragment(f, e.key);
                    if (s != null) f.presentFragment(s);
                    break;
                }
                case IosgramChatMenu.KIND_BOT:
                    openBot(f, Long.parseLong(e.key));
                    break;
                case IosgramChatMenu.KIND_LINK:
                    org.telegram.messenger.browser.Browser.openUrl(f.getParentActivity(), IosgramChatMenu.fillLink(e.key, 0, null));
                    break;
                case IosgramChatMenu.KIND_TAB:
                    openTabAction(f, e.key);
                    break;
            }
        } catch (Throwable ex) {
            FileLog.e(ex);
        }
    }

    private static void openBot(BaseFragment f, long botId) {
        final MessagesController mc = f.getMessagesController();
        TLRPC.User bot = mc.getUser(botId);
        if (bot == null) {
            bot = f.getMessagesStorage().getUserSync(botId);
            if (bot != null) mc.putUser(bot, true);
        }
        if (bot != null && bot.bot_has_main_app) {
            mc.openApp(f, bot, null, f.getClassGuid(), null);
        } else {
            final Bundle b = new Bundle();
            b.putLong("user_id", botId);
            if (mc.checkCanOpenChat(b, f)) f.presentFragment(new org.telegram.ui.ChatActivity(b));
        }
    }

    private static BaseFragment saved(BaseFragment f) {
        final Bundle b = new Bundle();
        b.putLong("user_id", f.getUserConfig().getClientUserId());
        return new org.telegram.ui.ChatActivity(b);
    }

    public static BaseFragment settingFragment(BaseFragment f, String key) {
        switch (key) {
            case IosgramChatMenu.S_NOTIFICATIONS: return new org.telegram.ui.NotificationsSettingsActivity();
            case IosgramChatMenu.S_PRIVACY: return new org.telegram.ui.PrivacySettingsActivity();
            case IosgramChatMenu.S_DATA: return new org.telegram.ui.DataSettingsActivity();
            case IosgramChatMenu.S_APPEARANCE: return new org.telegram.ui.ThemeActivity(org.telegram.ui.ThemeActivity.THEME_TYPE_BASIC);
            case IosgramChatMenu.S_FOLDERS: return new org.telegram.ui.FiltersSetupActivity();
            case IosgramChatMenu.S_DEVICES: return new org.telegram.ui.SessionsActivity(0);
            case IosgramChatMenu.S_LANGUAGE: return new org.telegram.ui.LanguageSelectActivity();
            case IosgramChatMenu.S_POWER: return new org.telegram.ui.LiteModeSettingsActivity();
            case IosgramChatMenu.S_STICKERS: return new org.telegram.ui.StickersActivity(MediaDataController.TYPE_IMAGE, null);
            case IosgramChatMenu.S_MY_MUSIC: return new IosgramMyMusicActivity();
            case IosgramChatMenu.S_IOSGRAM: return new IosgramFeaturesActivity();
            case IosgramChatMenu.S_SAVED: return saved(f);
        }
        return null;
    }

    private static void openTabAction(BaseFragment f, String key) {
        switch (key) {
            case IosgramChatMenu.T_CONTACT_NEW:
                new org.telegram.ui.NewContactBottomSheet(f, f.getParentActivity()).show();
                break;
            case IosgramChatMenu.T_CONTACT_INVITE:
                f.presentFragment(new org.telegram.ui.InviteContactsActivity());
                break;
            case IosgramChatMenu.T_CONTACT_CALLS: {
                final Bundle args = new Bundle();
                args.putBoolean("needFinishFragment", false);
                f.presentFragment(new org.telegram.ui.CallLogActivity(args));
                break;
            }
            case IosgramChatMenu.T_CONTACT_SAVED:
            case IosgramChatMenu.T_PROFILE_SAVED:
                f.presentFragment(saved(f));
                break;
            case IosgramChatMenu.T_CALL_NEW:
                org.telegram.ui.CallLogActivity.openCreateCall(f);
                break;
            case IosgramChatMenu.T_CALL_CONTACTS: {
                final Bundle args = new Bundle();
                args.putBoolean("needFinishFragment", false);
                f.presentFragment(new org.telegram.ui.ContactsActivity(args));
                break;
            }
            case IosgramChatMenu.T_PROFILE_EDIT:
                f.presentFragment(new org.telegram.ui.UserInfoActivity());
                break;
            case IosgramChatMenu.T_PROFILE_QR: {
                final Bundle args = new Bundle();
                args.putLong("user_id", f.getUserConfig().getClientUserId());
                f.presentFragment(new org.telegram.ui.QrShare.QrShareActivity(args));
                break;
            }
            case IosgramChatMenu.T_PROFILE_LINK: {
                final TLRPC.User me = f.getUserConfig().getCurrentUser();
                final String username = me == null ? null : UserObject.getPublicUsername(me);
                if (TextUtils.isEmpty(username)) {
                    BulletinFactory.of(f).createSimpleBulletin(R.raw.info, t("У вас нет имени пользователя — ссылки пока нет.", "You have no username — there is no link yet.")).show();
                } else {
                    AndroidUtilities.addToClipboard("https://t.me/" + username);
                    BulletinFactory.of(f).createCopyLinkBulletin().show();
                }
                break;
            }
            case IosgramChatMenu.T_MUSIC_SHUFFLE: {
                final ArrayList<IosgramMusicLibrary.Track> songs = IosgramMusicLibrary.get(f.getCurrentAccount()).songs();
                if (songs == null || songs.isEmpty()) {
                    BulletinFactory.of(f).createSimpleBulletin(R.raw.info, t("В «Моей музыке» пока нет песен.", "There are no songs in My Music yet.")).show();
                    break;
                }
                if (!SharedConfig.shuffleMusic || SharedConfig.playOrderReversed) SharedConfig.setPlaybackOrderType(2);
                final IosgramMusicLibrary.Track start = songs.get(Utilities.random.nextInt(songs.size()));
                MediaController.getInstance().iosgramSetPlaylist(IosgramMusicLibrary.messages(songs), start.mo());
                break;
            }
            case IosgramChatMenu.T_MUSIC_SONGS:
                f.presentFragment(new IosgramMyMusicActivity(IosgramMyMusicActivity.MODE_SONGS, null, 0));
                break;
            case IosgramChatMenu.T_MUSIC_PLAYLISTS:
                f.presentFragment(new IosgramMyMusicActivity(IosgramMyMusicActivity.MODE_PLAYLISTS, null, 0));
                break;
            case IosgramChatMenu.T_MUSIC_ALBUMS:
                f.presentFragment(new IosgramMyMusicActivity(IosgramMyMusicActivity.MODE_ALBUMS, null, 0));
                break;
            case IosgramChatMenu.T_MUSIC_ARTISTS:
                f.presentFragment(new IosgramMyMusicActivity(IosgramMyMusicActivity.MODE_ARTISTS, null, 0));
                break;
            case IosgramChatMenu.T_MUSIC_FAVORITES:
                f.presentFragment(new IosgramMyMusicActivity(IosgramMyMusicActivity.MODE_FAVORITES, null, 0));
                break;
            case IosgramChatMenu.T_MUSIC_DOWNLOADED:
                f.presentFragment(new IosgramMyMusicActivity(IosgramMyMusicActivity.MODE_DOWNLOADED, null, 0));
                break;
            case IosgramChatMenu.T_FEED_REFRESH: {
                org.telegram.messenger.NotificationCenter.getInstance(f.getCurrentAccount())
                    .postNotificationName(org.telegram.messenger.NotificationCenter.dialogsNeedReload);
                BulletinFactory.of(f).createSimpleBulletin(R.raw.contact_check, t("Лента обновлена", "Feed refreshed")).show();
                break;
            }
            case IosgramChatMenu.T_FEED_MARK_READ: {
                final MessagesController mc = f.getMessagesController();
                int count = 0;
                if (mc != null && mc.dialogsChannelsOnly != null) {
                    for (int i = 0; i < mc.dialogsChannelsOnly.size(); i++) {
                        final TLRPC.Dialog d = mc.dialogsChannelsOnly.get(i);
                        if (d != null && d.unread_count > 0 && d.top_message > 0) {
                            mc.markDialogAsRead(d.id, d.top_message, d.top_message, d.last_message_date, false, 0, 0, true, 0);
                            count++;
                        }
                    }
                }
                BulletinFactory.of(f).createSimpleBulletin(R.raw.contact_check,
                    count > 0 ? t("Все каналы прочитаны", "All channels marked read") : t("Нет непрочитанных", "All caught up")).show();
                break;
            }
            case IosgramChatMenu.T_FEED_CHANNELS:
                f.presentFragment(new IosgramChatMenuActivity(IosgramChatMenuActivity.MODE_TAB, IosgramTabs.FEED));
                break;
            case IosgramChatMenu.T_SAVED_OPEN:
                f.presentFragment(saved(f));
                break;
            case IosgramChatMenu.T_SAVED_VIEW_CHATS: {
                final MessagesController mc = f.getMessagesController();
                if (mc != null) {
                    final boolean next = !mc.savedViewAsChats;
                    mc.setSavedViewAs(next);
                    BulletinFactory.of(f).createSimpleBulletin(R.raw.contact_check,
                        next ? t("Вид: как чаты", "View: as chats") : t("Вид: как сообщения", "View: as messages")).show();
                }
                break;
            }
            case IosgramChatMenu.T_SAVED_SEARCH: {
                final Bundle args = new Bundle();
                args.putLong("user_id", f.getUserConfig().getClientUserId());
                args.putBoolean("open_search", true);
                f.presentFragment(new org.telegram.ui.ChatActivity(args));
                break;
            }
            case IosgramChatMenu.T_MINIAPP_OPEN: {
                final String url = IosgramTabs.miniAppUrl();
                if (!android.text.TextUtils.isEmpty(url) && f.getParentActivity() != null) {
                    org.telegram.messenger.browser.Browser.openUrl(f.getParentActivity(), url);
                } else if (f.getParentActivity() != null) {
                    new IosgramMiniAppTabSheet(f.getParentActivity(), () -> {
                        if (f instanceof org.telegram.ui.MainTabsActivity) {
                            ((org.telegram.ui.MainTabsActivity) f).iosgramRefreshMiniAppTabItem();
                        }
                    }).show();
                }
                break;
            }
            case IosgramChatMenu.T_MINIAPP_EDIT_TABS:
                if (f.getParentActivity() != null) {
                    new IosgramMiniAppTabSheet(f.getParentActivity(), () -> {
                        if (f instanceof org.telegram.ui.MainTabsActivity) {
                            ((org.telegram.ui.MainTabsActivity) f).iosgramRefreshMiniAppTabItem();
                        }
                    }).show();
                }
                break;
        }
    }
}
