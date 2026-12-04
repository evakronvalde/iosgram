package org.telegram.ui.iosgram;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.CallLogActivity;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.ContactsActivity;
import org.telegram.ui.DataSettingsActivity;
import org.telegram.ui.FiltersSetupActivity;
import org.telegram.ui.InviteContactsActivity;
import org.telegram.ui.LanguageSelectActivity;
import org.telegram.ui.LiteModeSettingsActivity;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.NewContactBottomSheet;
import org.telegram.ui.NotificationsSettingsActivity;
import org.telegram.ui.PrivacySettingsActivity;
import org.telegram.ui.QrShare.QrShareActivity;
import org.telegram.ui.SessionsActivity;
import org.telegram.ui.StickersActivity;
import org.telegram.ui.ThemeActivity;
import org.telegram.ui.UserInfoActivity;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramTabMenu {
    private IosgramTabMenu() {
    }

    public static void append(ItemOptions r5, final BaseFragment r6, String r7) {
        if (r5 == null) goto L26;
        if (r6 != null) goto L5;
        return;
    L5:
        if ("chats".equals(r7) == false) goto L11;
        final MessagesController r0 = r6.getMessagesController();
        final boolean r1 = r0.isAllChatsUnreadOnly();
        if (r1 == false) goto L9;
        int r2 = R$drawable.msg_markread;
        String r3 = "Показать все чаты";
        String r4 = "Show All Chats";
    L10:
        r5.add(r2, IosgramConfig.t(r3, r4), new IosgramTabMenu$$ExternalSyntheticLambda0(r0, r1));
        goto L11
    L9:
        r2 = R$drawable.msg_markunread;
        r3 = "Показать непрочитанные";
        r4 = "Show Unread";
    L11:
        List<IosgramChatMenu.Entry> r8 = IosgramChatMenu.tabEntries(r7);
        if (r8 != null) goto L14;
        return;
    L14:
        if (r8.isEmpty() == false) goto L16;
        return;
    L16:
        if (r5.getItemsCount() <= 0) goto L18;
        r5.addGap();
    L18:
        Iterator<IosgramChatMenu.Entry> r9 = r8.iterator();
    L20:
        if (r9.hasNext() == false) goto L33;
        final IosgramChatMenu.Entry r10 = r9.next();
        if ("b".equals(r10.kind) == false) goto L24;
        int r11 = R$drawable.msg_bot;
    L25:
        r5.add(r11, r10.title(), new IosgramTabMenu$$ExternalSyntheticLambda1(r6, r10));
        goto L20
    L24:
        r11 = r10.icon();
        goto L25
    L33:
        return;
    }

    static /* synthetic */ void lambda$append$0(MessagesController r0, boolean r1) {
        r0.setAllChatsUnreadOnly(!r1);
    }

    static /* synthetic */ void lambda$append$1(BaseFragment r0, IosgramChatMenu.Entry r1) {
        open(r0, r1);
    }

    public static boolean hasItems(String r0) {
        List<IosgramChatMenu.Entry> r1 = IosgramChatMenu.tabEntries(r0);
        if (r1 != null) goto L5;
        return false;
    L5:
        if (r1.isEmpty() == true) goto L10;
        return true;
    L10:
        return false;
    }

    public static boolean show(BaseFragment r2, View r3, String r4) {
        if (r2 == null) goto L12;
        if (r3 == null) goto L12;
        if (r2.getParentActivity() == null) goto L12;
        if (hasItems(r4) == true) goto L10;
        return false;
    L10:
        ItemOptions r5 = ItemOptions.makeOptions(r2, r3);
        append(r5, r2, r4);
        r5.setBlur(true);
        r5.translate(0.0f, -AndroidUtilities.dp(4.0f));
        r5.show();
        return true;
    L12:
        return false;
    }

    public static void open(BaseFragment r3, IosgramChatMenu.Entry r4) {
        if (r3 == null) goto L42;
        if (r4 != null) goto L5;
        return;
    L5:
        if (r3.getParentActivity() == null) goto L44;
        String r0 = r4.kind;     // Catch: Throwable -> L38
        int r1 = r0.hashCode();     // Catch: Throwable -> L38
        if (r1 == 98) goto L35;
        if (r1 == 108) goto L31;
        if (r1 == 115) goto L19;
        if (r1 == 116) goto L15;
        return;
    L15:
        if (r0.equals("t") == false) goto L46;
        openTabAction(r3, r4.key);     // Catch: Throwable -> L38
        return;
    L46:
        return;
    L19:
        if (r0.equals("s") == true) goto L21;
        return;
    L21:
        if ("mymusic".equals(r4.key) == false) goto L26;
        MainTabsActivity r2 = MainTabsActivity.iosgramCurrent();     // Catch: Throwable -> L38
        if (r2 == null) goto L26;
        if (r2.iosgramOpenMusicTab() == false) goto L26;
        return;
    L26:
        BaseFragment r5 = settingFragment(r3, r4.key);     // Catch: Throwable -> L38
        if (r5 == null) goto L49;
        r3.presentFragment(r5);     // Catch: Throwable -> L38
        return;
    L49:
        return;
    L31:
        if (r0.equals("l") == false) goto L50;
        Browser.openUrl(r3.getParentActivity(), IosgramChatMenu.fillLink(r4.key, 0, null));     // Catch: Throwable -> L38
        return;
    L50:
        return;
    L35:
        if (r0.equals("b") == false) goto L51;
        openBot(r3, Long.parseLong(r4.key));     // Catch: Throwable -> L38
        return;
    L51:
        return;
    L38:
        th = move-exception;
        FileLog.e(th);
        return;
    L44:
        return;
    }

    private static void openBot(BaseFragment r6, long r7) {
        MessagesController r0 = r6.getMessagesController();
        TLRPC.User r1 = r0.getUser(Long.valueOf(r7));
        if (r1 != null) goto L7;
        r1 = r6.getMessagesStorage().getUserSync(r7);
        if (r1 == null) goto L7;
        r0.putUser(r1, true);
    L7:
        TLRPC.User r2 = r1;
        if (r2 != null) goto L10;
    L13:
        Bundle r8 = new Bundle();
        r8.putLong("user_id", r7);
        if (r0.checkCanOpenChat(r8, r6) == false) goto L17;
        r6.presentFragment(new ChatActivity(r8));
        return;
    L17:
        return;
    L10:
        if (r2.bot_has_main_app == false) goto L13;
        r0.openApp(r6, r2, null, r6.getClassGuid(), null);
    }

    private static BaseFragment saved(BaseFragment r3) {
        Bundle r0 = new Bundle();
        r0.putLong("user_id", r3.getUserConfig().getClientUserId());
        return new ChatActivity(r0);
    }

    public static BaseFragment settingFragment(BaseFragment r3, String r4) {
        r4.hashCode();
        byte r2 = -1;
        switch(r4.hashCode()) {
            case -1613589672: goto L39;
            case -683249211: goto L36;
            case -314498168: goto L33;
            case 3076010: goto L30;
            case 106858757: goto L27;
            case 188554265: goto L24;
            case 1272354024: goto L21;
            case 1522043897: goto L18;
            case 1531715286: goto L15;
            case 1559801053: goto L12;
            case 1796717668: goto L9;
            case 1985827812: goto L6;
            default: goto L42;
        };
    L6:
        if (r4.equals("iosgram") == false) goto L42;
        r2 = 11;
        goto L42
    L9:
        if (r4.equals("appearance") == false) goto L42;
        r2 = 10;
        goto L42
    L12:
        if (r4.equals("devices") == false) goto L42;
        r2 = 9;
        goto L42
    L15:
        if (r4.equals("stickers") == false) goto L42;
        r2 = 8;
        goto L42
    L18:
        if (r4.equals("mymusic") == false) goto L42;
        r2 = 7;
        goto L42
    L21:
        if (r4.equals("notifications") == false) goto L42;
        r2 = 6;
        goto L42
    L24:
        if (r4.equals("savedmsgs") == false) goto L42;
        r2 = 5;
        goto L42
    L27:
        if (r4.equals("power") == false) goto L42;
        r2 = 4;
        goto L42
    L30:
        if (r4.equals("data") == false) goto L42;
        r2 = 3;
        goto L42
    L33:
        if (r4.equals("privacy") == false) goto L42;
        r2 = 2;
        goto L42
    L36:
        if (r4.equals("folders") == false) goto L42;
        r2 = 1;
        goto L42
    L39:
        if (r4.equals("language") == false) goto L42;
        r2 = 0;
    L42:
        switch(r2) {
            case 0: goto L67;
            case 1: goto L65;
            case 2: goto L63;
            case 3: goto L61;
            case 4: goto L59;
            case 5: goto L57;
            case 6: goto L55;
            case 7: goto L53;
            case 8: goto L51;
            case 9: goto L49;
            case 10: goto L47;
            case 11: goto L45;
            default: goto L43;
        };
    L43:
        return null;
    L45:
        return new IosgramFeaturesActivity();
    L47:
        return new ThemeActivity(0);
    L49:
        return new SessionsActivity(0);
    L51:
        return new StickersActivity(0, null);
    L53:
        return new IosgramMyMusicActivity();
    L55:
        return new NotificationsSettingsActivity();
    L57:
        return saved(r3);
    L59:
        return new LiteModeSettingsActivity();
    L61:
        return new DataSettingsActivity();
    L63:
        return new PrivacySettingsActivity();
    L65:
        return new FiltersSetupActivity();
    L67:
        return new LanguageSelectActivity();
    }

    private static void openTabAction(BaseFragment r11, String r12) {
        r12.hashCode();
        byte r8 = -1;
        switch(r12.hashCode()) {
            case -2113145798: goto L54;
            case -2030664091: goto L51;
            case -2013894666: goto L48;
            case -1653944433: goto L45;
            case -1573355259: goto L42;
            case -997659527: goto L39;
            case -997446039: goto L36;
            case -849822216: goto L33;
            case -29042265: goto L30;
            case 3431504: goto L27;
            case 17601081: goto L24;
            case 94367684: goto L21;
            case 101755852: goto L18;
            case 482746105: goto L15;
            case 497531819: goto L12;
            case 691548455: goto L9;
            case 783043500: goto L6;
            default: goto L56;
        };
    L56:
        String r0 = null;
        switch(r8) {
            case 0: goto L107;
            case 1: goto L105;
            case 2: goto L103;
            case 3: goto L101;
            case 4: goto L99;
            case 5: goto L97;
            case 6: goto L88;
            case 7: goto L86;
            case 8: goto L84;
            case 9: goto L82;
            case 10: goto L80;
            case 11: goto L78;
            case 12: goto L76;
            case 13: goto L74;
            case 14: goto L86;
            case 15: goto L61;
            case 16: goto L59;
            default: goto L58;
        };
    L58:
        return;
    L59:
        r11.presentFragment(new IosgramMyMusicActivity(4, null, 0));
        return;
    L61:
        ArrayList<IosgramMusicLibrary.Track> r13 = IosgramMusicLibrary.get(r11.getCurrentAccount()).songs();
        if (r13 != null) goto L64;
    L72:
        BulletinFactory.of(r11).createSimpleBulletin(R$raw.info, IosgramConfig.t("В «Моей музыке» пока нет песен.", "There are no songs in My Music yet.")).show();
        return;
    L64:
        if (r13.isEmpty() == true) goto L72;
        if (SharedConfig.shuffleMusic == true) goto L68;
    L69:
        SharedConfig.setPlaybackOrderType(2);
    L70:
        MediaController.getInstance().iosgramSetPlaylist(IosgramMusicLibrary.messages(r13), r13.get(Utilities.random.nextInt(r13.size())).mo());
        return;
    L68:
        if (SharedConfig.playOrderReversed == false) goto L70;
    L74:
        Bundle r1 = new Bundle();
        r1.putBoolean("needFinishFragment", false);
        r11.presentFragment(new CallLogActivity(r1));
        return;
    L76:
        CallLogActivity.openCreateCall(r11);
        return;
    L78:
        new NewContactBottomSheet(r11, r11.getParentActivity()).show();
        return;
    L80:
        r11.presentFragment(new IosgramMyMusicActivity(5, null, 0));
        return;
    L82:
        Bundle r14 = new Bundle();
        r14.putLong("user_id", r11.getUserConfig().getClientUserId());
        r11.presentFragment(new QrShareActivity(r14));
        return;
    L84:
        Bundle r2 = new Bundle();
        r2.putBoolean("needFinishFragment", false);
        r11.presentFragment(new ContactsActivity(r2));
        return;
    L86:
        r11.presentFragment(saved(r11));
        return;
    L88:
        TLRPC.User r15 = r11.getUserConfig().getCurrentUser();
        if (r15 == null) goto L92;
        r0 = UserObject.getPublicUsername(r15);
    L92:
        if (TextUtils.isEmpty(r0) == false) goto L95;
        BulletinFactory.of(r11).createSimpleBulletin(R$raw.info, IosgramConfig.t("У вас нет имени пользователя — ссылки пока нет.", "You have no username — there is no link yet.")).show();
        return;
    L95:
        AndroidUtilities.addToClipboard("https://t.me/" + r0);
        BulletinFactory.of(r11).createCopyLinkBulletin().show();
        return;
    L97:
        r11.presentFragment(new UserInfoActivity());
        return;
    L99:
        r11.presentFragment(new IosgramMyMusicActivity(6, null, 0));
        return;
    L101:
        r11.presentFragment(new IosgramMyMusicActivity(1, null, 0));
        return;
    L103:
        r11.presentFragment(new IosgramMyMusicActivity(3, null, 0));
        return;
    L105:
        r11.presentFragment(new InviteContactsActivity());
        return;
    L107:
        r11.presentFragment(new IosgramMyMusicActivity(2, null, 0));
        return;
    L6:
        if (r12.equals("m_songs") == false) goto L56;
        r8 = 16;
        goto L56
    L9:
        if (r12.equals("m_shuffle") == false) goto L56;
        r8 = 15;
        goto L56
    L12:
        if (r12.equals("c_saved") == false) goto L56;
        r8 = 14;
        goto L56
    L15:
        if (r12.equals("c_calls") == false) goto L56;
        r8 = 13;
        goto L56
    L18:
        if (r12.equals("k_new") == false) goto L56;
        r8 = 12;
        goto L56
    L21:
        if (r12.equals("c_new") == false) goto L56;
        r8 = 11;
        goto L56
    L24:
        if (r12.equals("m_downloaded") == false) goto L56;
        r8 = 10;
        goto L56
    L27:
        if (r12.equals("p_qr") == false) goto L56;
        r8 = 9;
        goto L56
    L30:
        if (r12.equals("k_contacts") == false) goto L56;
        r8 = 8;
        goto L56
    L33:
        if (r12.equals("p_saved") == false) goto L56;
        r8 = 7;
        goto L56
    L36:
        if (r12.equals("p_link") == false) goto L56;
        r8 = 6;
        goto L56
    L39:
        if (r12.equals("p_edit") == false) goto L56;
        r8 = 5;
        goto L56
    L42:
        if (r12.equals("m_favorites") == false) goto L56;
        r8 = 4;
        goto L56
    L45:
        if (r12.equals("m_playlists") == false) goto L56;
        r8 = 3;
        goto L56
    L48:
        if (r12.equals("m_albums") == false) goto L56;
        r8 = 2;
        goto L56
    L51:
        if (r12.equals("c_invite") == false) goto L56;
        r8 = 1;
        goto L56
    L54:
        if (r12.equals("m_artists") == false) goto L56;
        r8 = 0;
        goto L56
    }
}
