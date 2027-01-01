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
import org.telegram.tlgen.*;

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
                    openLinkOfflineAware(f, IosgramChatMenu.fillLink(e.key, 0, null));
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
        TLGen_User bot = mc.getUser(botId);
        if (bot == null) {
            bot = f.getMessagesStorage().getUserSync(botId);
            if (bot != null) mc.putUser(bot, true);
        }
        if (bot != null && bot.bot_has_main_app && org.telegram.messenger.ApplicationLoader.isNetworkOnline()) {
            mc.openApp(f, bot, null, f.getClassGuid(), null);
        } else {
            final Bundle b = new Bundle();
            b.putLong("user_id", botId);
            if (mc.checkCanOpenChat(b, f)) f.presentFragment(new org.telegram.ui.ChatActivity(b));
        }
    }

    /**
     * Resolves pinned Telegram chat/channel links from local {@link MessagesController} /
     * {@link org.telegram.messenger.MessagesStorage} cache first so pinned chats in the Chats
     * tab hold menu open reliably offline without a network {@code contacts.resolveUsername} call.
     */
    private static void openLinkOfflineAware(BaseFragment f, String rawUrl) {
        if (TextUtils.isEmpty(rawUrl)) return;
        final String trimmed = rawUrl.trim();
        final MessagesController mc = f.getMessagesController();
        final org.telegram.messenger.MessagesStorage ms = f.getMessagesStorage();
        try {
            String username = null;
            long channelId = 0L;
            long userId = 0L;
            int msgId = 0;

            if (trimmed.startsWith("@") && trimmed.length() > 1 && trimmed.indexOf('/') < 0) {
                username = trimmed.substring(1);
            } else {
                final android.net.Uri uri = android.net.Uri.parse(trimmed.contains("://") ? trimmed : ("https://" + trimmed));
                final String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(java.util.Locale.US) : "";
                final String host = uri.getHost() != null ? uri.getHost().toLowerCase(java.util.Locale.US) : "";
                if ("tg".equals(scheme)) {
                    if ("resolve".equals(host)) {
                        username = uri.getQueryParameter("domain");
                        final String p = uri.getQueryParameter("post");
                        if (!TextUtils.isEmpty(p)) {
                            try { msgId = Integer.parseInt(p); } catch (NumberFormatException ignore) {}
                        }
                    } else if ("openmessage".equals(host) || "user".equals(host)) {
                        final String uid = uri.getQueryParameter("user_id");
                        final String cid = uri.getQueryParameter("chat_id");
                        final String mid = uri.getQueryParameter("message_id");
                        if (!TextUtils.isEmpty(uid)) {
                            try { userId = Long.parseLong(uid); } catch (NumberFormatException ignore) {}
                        }
                        if (!TextUtils.isEmpty(cid)) {
                            try { channelId = Long.parseLong(cid); } catch (NumberFormatException ignore) {}
                        }
                        if (!TextUtils.isEmpty(mid)) {
                            try { msgId = Integer.parseInt(mid); } catch (NumberFormatException ignore) {}
                        }
                    } else if ("privatepost".equals(host)) {
                        final String ch = uri.getQueryParameter("channel");
                        final String p = uri.getQueryParameter("post");
                        if (!TextUtils.isEmpty(ch)) {
                            try { channelId = Long.parseLong(ch); } catch (NumberFormatException ignore) {}
                        }
                        if (!TextUtils.isEmpty(p)) {
                            try { msgId = Integer.parseInt(p); } catch (NumberFormatException ignore) {}
                        }
                    }
                } else if ("t.me".equals(host) || "telegram.me".equals(host) || "telegram.dog".equals(host) || "www.t.me".equals(host)) {
                    final List<String> segs = uri.getPathSegments();
                    if (segs != null && !segs.isEmpty()) {
                        final String s0 = segs.get(0);
                        if ("c".equals(s0) && segs.size() >= 2) {
                            try { channelId = Long.parseLong(segs.get(1)); } catch (NumberFormatException ignore) {}
                            if (segs.size() >= 3) {
                                try { msgId = Integer.parseInt(segs.get(2)); } catch (NumberFormatException ignore) {}
                            }
                        } else if (!TextUtils.isEmpty(s0) && !s0.startsWith("+") && !"joinchat".equals(s0)
                                && !"addstickers".equals(s0) && !"addemoji".equals(s0) && !"addlist".equals(s0)
                                && !"proxy".equals(s0) && !"socks".equals(s0) && !"share".equals(s0) && !"s".equals(s0)) {
                            username = s0;
                            if (segs.size() >= 2) {
                                try { msgId = Integer.parseInt(segs.get(1)); } catch (NumberFormatException ignore) {}
                            }
                        } else if ("s".equals(s0) && segs.size() >= 2) {
                            username = segs.get(1);
                            if (segs.size() >= 3) {
                                try { msgId = Integer.parseInt(segs.get(2)); } catch (NumberFormatException ignore) {}
                            }
                        }
                    }
                }
            }

            if (channelId > 0L) {
                TLGen_Chat chat = mc.getChat(channelId);
                if (chat == null) {
                    chat = ms.getChatSync(channelId);
                    if (chat != null) mc.putChat(chat, true);
                }
                if (chat != null) {
                    final Bundle b = new Bundle();
                    b.putLong("chat_id", channelId);
                    if (msgId > 0) b.putInt("message_id", msgId);
                    f.presentFragment(new org.telegram.ui.ChatActivity(b));
                    return;
                }
            }
            if (userId > 0L) {
                TLGen_User user = mc.getUser(userId);
                if (user == null) {
                    user = ms.getUserSync(userId);
                    if (user != null) mc.putUser(user, true);
                }
                if (user != null) {
                    final Bundle b = new Bundle();
                    b.putLong("user_id", userId);
                    if (msgId > 0) b.putInt("message_id", msgId);
                    f.presentFragment(new org.telegram.ui.ChatActivity(b));
                    return;
                }
            }
            if (!TextUtils.isEmpty(username)) {
                final String target = username.trim().toLowerCase(java.util.Locale.US);
                org.telegram.tgnet.TLObject cached = mc.getUserOrChat(username.trim());
                if (cached == null) {
                    final ArrayList<TLGen_Dialog> dialogs = mc.getAllDialogs();
                    if (dialogs != null) {
                        for (int i = 0; i < dialogs.size(); i++) {
                            final TLGen_Dialog d = dialogs.get(i);
                            if (d == null) continue;
                            if (d.id > 0) {
                                final TLGen_User u = mc.getUser(d.id);
                                if (u != null && target.equalsIgnoreCase(UserObject.getPublicUsername(u))) {
                                    cached = u;
                                    break;
                                }
                            } else if (d.id < 0) {
                                final TLGen_Chat c = mc.getChat(-d.id);
                                if (c != null && target.equalsIgnoreCase(org.telegram.messenger.ChatObject.getPublicUsername(c))) {
                                    cached = c;
                                    break;
                                }
                            }
                        }
                    }
                }
                if (cached instanceof TLGen_User) {
                    final TLGen_User u = (TLGen_User) cached;
                    if (u.bot && u.bot_has_main_app && org.telegram.messenger.ApplicationLoader.isNetworkOnline()) {
                        mc.openApp(f, u, null, f.getClassGuid(), null);
                    } else {
                        final Bundle b = new Bundle();
                        b.putLong("user_id", u.id);
                        if (msgId > 0) b.putInt("message_id", msgId);
                        f.presentFragment(new org.telegram.ui.ChatActivity(b));
                    }
                    return;
                } else if (cached instanceof TLGen_Chat) {
                    final TLGen_Chat c = (TLGen_Chat) cached;
                    final Bundle b = new Bundle();
                    b.putLong("chat_id", c.id);
                    if (msgId > 0) b.putInt("message_id", msgId);
                    f.presentFragment(new org.telegram.ui.ChatActivity(b));
                    return;
                }
            }
        } catch (Throwable ignore) {
        }
        if (!org.telegram.messenger.ApplicationLoader.isNetworkOnline()) {
            BulletinFactory.of(f).createSimpleBulletin(R.raw.info,
                t("Нет сети, а этот чат ещё не сохранён в кэше.", "Offline — this chat isn't cached locally yet.")).show();
            return;
        }
        org.telegram.messenger.browser.Browser.openUrl(f.getParentActivity(), trimmed);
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
            case IosgramChatMenu.S_ASSISTANT: return new org.telegram.ui.iosgram.assistant.IosgramAssistantActivity();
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
                final TLGen_User me = f.getUserConfig().getCurrentUser();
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
                        final TLGen_Dialog d = mc.dialogsChannelsOnly.get(i);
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
