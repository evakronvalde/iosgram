package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.List;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC.TL_error;
import org.telegram.tlgen.TLGen_InputBotApp_inputBotAppShortName;
import org.telegram.tlgen.TLMethod_messages_requestAppWebView;
import org.telegram.tlgen.TLMethod_messages_requestMainWebView;
import org.telegram.tlgen.TLMethod_messages_requestWebView;
import org.telegram.tlgen.TLGen_WebViewResult;
import org.telegram.tgnet.tl.TL_bots;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SizeNotifierFrameLayout;
import org.telegram.ui.Components.blur3.drawable.GlassRim;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.tabbar.IosTabBarMetrics;
import org.telegram.utils.glass.source.GlassSource;
import org.telegram.utils.glass.source.GlassSourceColor;
import org.telegram.utils.glass.source.GlassSourceRenderNode;
import org.telegram.tlgen.*;

public class IosgramMiniAppTabFragment extends BaseFragment implements MainTabsActivity.TabFragmentDelegate {
    private static final int MENU_MORE = 2;
    private static final int MENU_RELOAD = 1;
    private String activeResolvedWebUrl;
    private FrameLayout bodyContainer;
    private LinearLayout emptyStateCard;
    private TextView emptyStatusText;
    private final GlassSourceColor glassSourceColor = new GlassSourceColor();
    private GlassSourceRenderNode tabGlassSource;
    private int loadGeneration = 0;
    private String loadedConfigUrl;
    private ProgressBar loadingSpinner;
    private WebView webView;
    /** 33f #5: bot web apps run in the stock BotWebViewContainer (full TelegramWebviewProxy bridge) */
    private org.telegram.ui.web.BotWebViewContainer botContainer;
    private TextView botMainButton;
    /** 33f #5: ordinary bots without a WebApp get a live chat terminal right inside the tab */
    private IosgramBotTerminalView botTerminal;
    private boolean botWebOverTerminal;










    public boolean canParentTabsSlide(MotionEvent motionEvent, boolean z) {
        return this.webView == null;
    }

    @Override
    public GlassSourceRenderNode getGlassSource() {
        this.glassSourceColor.setColor(getThemedColor(Theme.key_windowBackgroundGray));
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            if (this.tabGlassSource == null) {
                this.tabGlassSource = new GlassSourceRenderNode(this.glassSourceColor);
                this.tabGlassSource.setUnderSource(this.glassSourceColor);
            }
            return this.tabGlassSource;
        }
        return null;
    }

    @Override
    public GlassSourceRenderNode getFrostedGlassSource() {
        return getGlassSource();
    }

    public GlassSource getGlassSource(int i) {
        this.glassSourceColor.setColor(getThemedColor(Theme.key_windowBackgroundGray));
        return this.glassSourceColor;
    }

    public View createView(final Context context) {
        this.actionBar.setBackButtonImage(0);
        this.actionBar.setAllowOverlayTitle(true);
        this.actionBar.setTitle(IosgramTabs.title(IosgramTabs.MINIAPP));
        ActionBarMenu actionBarMenuCreateMenu = this.actionBar.createMenu();
        actionBarMenuCreateMenu.addItem(1, R.drawable.msg_retry);
        final ActionBarMenuItem actionBarMenuItemAddItem = actionBarMenuCreateMenu.addItem(2, R.drawable.ios_chat_list_navigationmore); // 33g: iOS ⋯ glyph
        this.actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment.1
            public void onItemClick(int i) {
                if (i == 1) {
                    IosgramMiniAppTabFragment.this.loadedConfigUrl = null;
                    IosgramMiniAppTabFragment.this.refreshContent(context, true);
                } else if (i == 2) {
                    IosgramMiniAppTabFragment.this.showMoreMenu(actionBarMenuItemAddItem);
                }
            }
        });
        SizeNotifierFrameLayout sizeNotifierFrameLayout = new SizeNotifierFrameLayout(context) { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment.2
            protected void dispatchDraw(Canvas canvas) {
                canvas.drawColor(IosgramMiniAppTabFragment.this.getThemedColor(Theme.key_windowBackgroundGray));
                super.dispatchDraw(canvas);
            }
        };
        this.fragmentView = sizeNotifierFrameLayout;
        FrameLayout frameLayout = new FrameLayout(context);
        this.bodyContainer = frameLayout;
        sizeNotifierFrameLayout.addView(frameLayout, LayoutHelper.createFrame(-1, -1.0f));
        refreshContent(context, false);
        return this.fragmentView;
    }

        public void showMoreMenu(View view) {
        ItemOptions itemOptionsMakeOptions = ItemOptions.makeOptions(this, view);
        itemOptionsMakeOptions.add(R.drawable.msg_edit, IosgramConfig.t("Настроить вкладку", "Configure Tab"), () -> this.openConfigSheet());
        WebView webView = this.webView;
        if (webView != null && webView.canGoBack()) {
            itemOptionsMakeOptions.add(R.drawable.msg_arrow_back, IosgramConfig.t("Назад", "Back"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda10
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramMiniAppTabFragment.this.lambda_showMoreMenu_0();
                }
            });
        }
        itemOptionsMakeOptions.add(R.drawable.msg_retry, IosgramConfig.t("Обновить", "Reload"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda11
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMiniAppTabFragment.this.lambda_showMoreMenu_1();
            }
        });
        final String strMiniAppUrl = !TextUtils.isEmpty(this.activeResolvedWebUrl) ? this.activeResolvedWebUrl : IosgramTabs.miniAppUrl();
        if (!TextUtils.isEmpty(strMiniAppUrl) && getContext() != null) {
            itemOptionsMakeOptions.add(R.drawable.msg_openin, IosgramConfig.t("Открыть отдельно", "Open Fullscreen"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda12
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramMiniAppTabFragment.this.lambda_showMoreMenu_2(strMiniAppUrl);
                }
            });
        }
        itemOptionsMakeOptions.show();
    }

        public void lambda_showMoreMenu_0() {
        this.webView.goBack();
    }

        public void lambda_showMoreMenu_1() {
        WebView webView = this.webView;
        if (webView != null) {
            webView.reload();
        } else if (getContext() != null) {
            this.loadedConfigUrl = null;
            refreshContent(getContext(), true);
        }
    }

        public void lambda_showMoreMenu_2(String str) {
        Browser.openUrl(getContext(), str);
    }

        public void openConfigSheet() {
        if (getContext() == null) {
            return;
        }
        new IosgramMiniAppTabSheet(getContext(), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda5
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMiniAppTabFragment.this.lambda_openConfigSheet_3();
            }
        }).show();
    }

        public void lambda_openConfigSheet_3() {
        if (this.actionBar != null) {
            this.actionBar.setTitle(IosgramTabs.title(IosgramTabs.MINIAPP));
        }
        MainTabsActivity mainTabsActivityIosgramCurrent = MainTabsActivity.iosgramCurrent();
        if (mainTabsActivityIosgramCurrent != null) {
            mainTabsActivityIosgramCurrent.iosgramRefreshMiniAppTabItem();
        }
        if (getContext() != null) {
            this.loadedConfigUrl = null;
            refreshContent(getContext(), true);
        }
    }

        public void refreshContent(Context context, boolean z) {
        if (this.bodyContainer != null) {
            String strMiniAppUrl = IosgramTabs.miniAppUrl();
            if (z || !TextUtils.equals(strMiniAppUrl, this.loadedConfigUrl) || (this.webView == null && this.emptyStateCard == null)) {
                this.loadedConfigUrl = strMiniAppUrl;
                this.activeResolvedWebUrl = null;
                int i = this.loadGeneration + 1;
                this.loadGeneration = i;
                destroyWebView();
                this.bodyContainer.removeAllViews();
                this.emptyStateCard = null;
                this.loadingSpinner = null;
                int currentActionBarHeight = ActionBar.getCurrentActionBarHeight() + AndroidUtilities.statusBarHeight;
                int iBarTopFromBottomPx = IosTabBarMetrics.barTopFromBottomPx(AndroidUtilities.navigationBarHeight);
                if (TextUtils.isEmpty(strMiniAppUrl)) {
                    showSetupOrMessageState(context, currentActionBarHeight, iBarTopFromBottomPx, IosgramConfig.t("Мини-приложение", "Mini-App"), IosgramConfig.t("Прикрепите любое мини-приложение или веб-апп бота (Кошелёк, Fragment, Игры и др.) прямо на нижнюю панель.", "Pin any Telegram Mini-App or bot WebApp (Wallet, Fragment, Games, etc.) right to your bottom tab bar."), IosgramConfig.t("Выбрать мини-приложение", "Choose Mini-App"), () -> this.openConfigSheet());
                    return;
                }
                TelegramTarget telegramTarget = parseTelegramTarget(strMiniAppUrl);
                if (telegramTarget == null) {
                    mountAndLoadWebUrl(context, strMiniAppUrl, currentActionBarHeight, iBarTopFromBottomPx);
                    return;
                }
                ProgressBar progressBar = new ProgressBar(context);
                this.loadingSpinner = progressBar;
                this.bodyContainer.addView(progressBar, LayoutHelper.createFrame(36, 36, 17));
                resolveAndMountTelegramMiniApp(context, telegramTarget, currentActionBarHeight, iBarTopFromBottomPx, i);
            }
        }
    }

        static final class TelegramTarget {
        String appShortName;
        String rawUrl;
        String startParam;
        String username;

        private TelegramTarget() {
        }
    }

    private static TelegramTarget parseTelegramTarget(String str) {
        String lowerCase = str.toLowerCase();
        if (!lowerCase.startsWith("tg://") && !lowerCase.contains("://t.me/") && !lowerCase.contains("://telegram.me/") && !lowerCase.contains("://telegram.dog/")) {
            return null;
        }
        try {
            Uri uri = Uri.parse(str);
            TelegramTarget telegramTarget = new TelegramTarget();
            telegramTarget.rawUrl = str;
            if ("tg".equalsIgnoreCase(uri.getScheme())) {
                telegramTarget.username = uri.getQueryParameter("domain");
                telegramTarget.appShortName = uri.getQueryParameter("appname");
                telegramTarget.startParam = uri.getQueryParameter("startapp");
                if (TextUtils.isEmpty(telegramTarget.startParam)) {
                    telegramTarget.startParam = uri.getQueryParameter("start");
                }
            } else {
                List<String> pathSegments = uri.getPathSegments();
                if (pathSegments != null && !pathSegments.isEmpty()) {
                    telegramTarget.username = pathSegments.get(0);
                    if (pathSegments.size() >= 2 && !"start".equalsIgnoreCase(pathSegments.get(1))) {
                        telegramTarget.appShortName = pathSegments.get(1);
                    }
                }
                telegramTarget.startParam = uri.getQueryParameter("startapp");
                if (TextUtils.isEmpty(telegramTarget.startParam)) {
                    telegramTarget.startParam = uri.getQueryParameter("start");
                }
            }
            if (telegramTarget.username != null && telegramTarget.username.startsWith("@")) {
                telegramTarget.username = telegramTarget.username.substring(1);
            }
            if (TextUtils.isEmpty(telegramTarget.username)) {
                return null;
            }
            return telegramTarget;
        } catch (Throwable unused) {
            return null;
        }
    }

        public TLGen_DataJSON buildThemeParams() {
        TLGen_DataJSON tL_dataJSON = new TLGen_DataJSON();
        try {
            boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("bg_color", hexRgb(zIsCurrentThemeDark ? 1842206 : 16777215));
            jSONObject.put("secondary_bg_color", hexRgb(zIsCurrentThemeDark ? 0 : 15921911));
            jSONObject.put("header_bg_color", hexRgb(zIsCurrentThemeDark ? 1842206 : 16777215));
            jSONObject.put("bottom_bar_bg_color", hexRgb(zIsCurrentThemeDark ? 1842206 : 15921911));
            jSONObject.put("section_bg_color", hexRgb(zIsCurrentThemeDark ? 1842206 : 16777215));
            jSONObject.put("text_color", hexRgb(zIsCurrentThemeDark ? 16777215 : 0));
            jSONObject.put("hint_color", hexRgb(zIsCurrentThemeDark ? 9342611 : 7171442));
            jSONObject.put("link_color", hexRgb(getThemedColor(Theme.key_windowBackgroundWhiteLinkText)));
            jSONObject.put("button_color", hexRgb(getThemedColor(Theme.key_featuredStickers_addButton)));
            jSONObject.put("button_text_color", "#ffffff");
            tL_dataJSON.data = jSONObject.toString();
            return tL_dataJSON;
        } catch (Throwable unused) {
            tL_dataJSON.data = "{}";
            return tL_dataJSON;
        }
    }

    private static String hexRgb(int i) {
        return String.format("#%06x", Integer.valueOf(i & 16777215));
    }

    private void resolveAndMountTelegramMiniApp(Context context, final TelegramTarget telegramTarget, final int i, final int i2, final int i3) {
        final MessagesController messagesController = getMessagesController();
        TLObject userOrChat = messagesController.getUserOrChat(telegramTarget.username);
        if (userOrChat instanceof TLGen_User) {
            requestBotWebAppUrl(context, (TLGen_User) userOrChat, telegramTarget, i, i2, i3);
            return;
        }
        TLMethod_contacts_resolveUsername tL_contacts_resolveUsername = new TLMethod_contacts_resolveUsername();
        tL_contacts_resolveUsername.username = telegramTarget.username;
        getConnectionsManager().sendRequest(tL_contacts_resolveUsername, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda4
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                IosgramMiniAppTabFragment.this.lambda_resolveAndMountTelegramMiniApp_5(i3, messagesController, telegramTarget, i, i2, tLObject, tLRPC$TL_error);
            }
        });
    }

        public void lambda_resolveAndMountTelegramMiniApp_5(final int i, final MessagesController messagesController, final TelegramTarget telegramTarget, final int i2, final int i3, final TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMiniAppTabFragment.this.lambda_resolveAndMountTelegramMiniApp_4(i, tLObject, messagesController, telegramTarget, i2, i3);
            }
        });
    }

            public void lambda_resolveAndMountTelegramMiniApp_4(int i, TLObject tLObject, MessagesController messagesController, TelegramTarget telegramTarget, int i2, int i3) {
        TLGen_User user;
        if (i != this.loadGeneration || getContext() == null) {
            return;
        }
        if (tLObject instanceof TLGen_contacts_ResolvedPeer) {
            TLGen_contacts_ResolvedPeer tL_contacts_resolvedPeer = (TLGen_contacts_ResolvedPeer) tLObject;
            messagesController.putUsers(tL_contacts_resolvedPeer.users, false);
            messagesController.putChats(tL_contacts_resolvedPeer.chats, false);
            if (tL_contacts_resolvedPeer.users.isEmpty()) {
                user = null;
            } else {
                user = (TLGen_User) tL_contacts_resolvedPeer.users.get(0);
            }
        } else {
            user = null;
        }
        TLGen_User user2 = user;
        if (user2 != null) {
            requestBotWebAppUrl(getContext(), user2, telegramTarget, i2, i3, i);
        } else {
            mountAndLoadWebUrl(getContext(), telegramTarget.rawUrl, i2, i3);
        }
    }

    private void requestBotWebAppUrl(Context context, final TLGen_User user, final TelegramTarget telegramTarget, final int i, final int i2, final int i3) {
        TLGen_InputUser inputUser = getMessagesController().getInputUser(user);
        TLGen_InputPeer_inputPeerSelf tL_inputPeerSelf = new TLGen_InputPeer_inputPeerSelf();
        TLGen_DataJSON tL_dataJSONBuildThemeParams = buildThemeParams();
        if (!TextUtils.isEmpty(telegramTarget.appShortName)) {
            TLMethod_messages_requestAppWebView tLRPC$TLMethod_messages_requestAppWebView = new TLMethod_messages_requestAppWebView();
            tLRPC$TLMethod_messages_requestAppWebView.peer = tL_inputPeerSelf;
            TLGen_InputBotApp_inputBotAppShortName tLRPC$TLGen_InputBotApp_inputBotAppShortName = new TLGen_InputBotApp_inputBotAppShortName();
            tLRPC$TLGen_InputBotApp_inputBotAppShortName.bot_id = inputUser;
            tLRPC$TLGen_InputBotApp_inputBotAppShortName.short_name = telegramTarget.appShortName;
            tLRPC$TLMethod_messages_requestAppWebView.app = tLRPC$TLGen_InputBotApp_inputBotAppShortName;
            tLRPC$TLMethod_messages_requestAppWebView.write_allowed = true;
            tLRPC$TLMethod_messages_requestAppWebView.platform = "android";
            tLRPC$TLMethod_messages_requestAppWebView.theme_params = tL_dataJSONBuildThemeParams;
            tLRPC$TLMethod_messages_requestAppWebView.flags |= 4;
            if (!TextUtils.isEmpty(telegramTarget.startParam)) {
                tLRPC$TLMethod_messages_requestAppWebView.start_param = telegramTarget.startParam;
                tLRPC$TLMethod_messages_requestAppWebView.flags |= 2;
            }
            getConnectionsManager().sendRequest(tLRPC$TLMethod_messages_requestAppWebView, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda14
                public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                    IosgramMiniAppTabFragment.this.lambda_requestBotWebAppUrl_7(i3, i, i2, user, telegramTarget, tLObject, tLRPC$TL_error);
                }
            });
            return;
        }
        requestMainOrMenuWebApp(context, user, telegramTarget, i, i2, i3);
    }

        public void lambda_requestBotWebAppUrl_7(final int i, final int i2, final int i3, final TLGen_User user, final TelegramTarget telegramTarget, final TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMiniAppTabFragment.this.lambda_requestBotWebAppUrl_6(i, tLObject, i2, i3, user, telegramTarget);
            }
        });
    }

        public void lambda_requestBotWebAppUrl_6(int i, TLObject tLObject, int i2, int i3, TLGen_User user, TelegramTarget telegramTarget) {
        if (i != this.loadGeneration || getContext() == null) {
            return;
        }
        if (tLObject instanceof TLGen_WebViewResult) {
            TLGen_WebViewResult tLRPC$TLGen_WebViewResult = (TLGen_WebViewResult) tLObject;
            if (!TextUtils.isEmpty(tLRPC$TLGen_WebViewResult.url)) {
                mountAndLoadWebUrl(getContext(), tLRPC$TLGen_WebViewResult.url, i2, i3);
                return;
            }
        }
        requestMainOrMenuWebApp(getContext(), user, telegramTarget, i2, i3, i);
    }

    private void requestMainOrMenuWebApp(Context context, final TLGen_User user, final TelegramTarget telegramTarget, final int i, final int i2, final int i3) {
        TLMethod_messages_requestMainWebView tLRPC$TLMethod_messages_requestMainWebView = new TLMethod_messages_requestMainWebView();
        tLRPC$TLMethod_messages_requestMainWebView.peer = new TLGen_InputPeer_inputPeerSelf();
        tLRPC$TLMethod_messages_requestMainWebView.bot = getMessagesController().getInputUser(user);
        tLRPC$TLMethod_messages_requestMainWebView.platform = "android";
        tLRPC$TLMethod_messages_requestMainWebView.theme_params = buildThemeParams();
        tLRPC$TLMethod_messages_requestMainWebView.flags |= 1;
        if (!TextUtils.isEmpty(telegramTarget.startParam)) {
            tLRPC$TLMethod_messages_requestMainWebView.start_param = telegramTarget.startParam;
            tLRPC$TLMethod_messages_requestMainWebView.flags |= 2;
        }
        getConnectionsManager().sendRequest(tLRPC$TLMethod_messages_requestMainWebView, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda0
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                IosgramMiniAppTabFragment.this.lambda_requestMainOrMenuWebApp_9(i3, i, i2, user, telegramTarget, tLObject, tLRPC$TL_error);
            }
        });
    }

        public void lambda_requestMainOrMenuWebApp_9(final int i, final int i2, final int i3, final TLGen_User user, final TelegramTarget telegramTarget, final TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda7
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMiniAppTabFragment.this.lambda_requestMainOrMenuWebApp_8(i, tLObject, i2, i3, user, telegramTarget);
            }
        });
    }

        public void lambda_requestMainOrMenuWebApp_8(int i, TLObject tLObject, int i2, int i3, TLGen_User user, TelegramTarget telegramTarget) {
        if (i != this.loadGeneration || getContext() == null) {
            return;
        }
        if (tLObject instanceof TLGen_WebViewResult) {
            TLGen_WebViewResult tLRPC$TLGen_WebViewResult = (TLGen_WebViewResult) tLObject;
            if (!TextUtils.isEmpty(tLRPC$TLGen_WebViewResult.url)) {
                mountAndLoadWebUrl(getContext(), tLRPC$TLGen_WebViewResult.url, i2, i3);
                return;
            }
        }
        requestMenuButtonWebApp(getContext(), user, telegramTarget, i2, i3, i);
    }

    private void requestMenuButtonWebApp(Context context, final TLGen_User user, final TelegramTarget telegramTarget, final int i, final int i2, final int i3) {
        TLMethod_users_getFullUser tL_users_getFullUser = new TLMethod_users_getFullUser();
        tL_users_getFullUser.id = getMessagesController().getInputUser(user);
        getConnectionsManager().sendRequest(tL_users_getFullUser, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda8
            public final void run(TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
                IosgramMiniAppTabFragment.this.lambda_requestMenuButtonWebApp_13(i3, user, i, i2, telegramTarget, tLObject, tLRPC$TL_error);
            }
        });
    }

        public void lambda_requestMenuButtonWebApp_13(final int i, final TLGen_User user, final int i2, final int i3, final TelegramTarget telegramTarget, final TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda13
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMiniAppTabFragment.this.lambda_requestMenuButtonWebApp_12(i, tLObject, user, i2, i3, telegramTarget);
            }
        });
    }

        public void lambda_requestMenuButtonWebApp_12(final int i, TLObject tLObject, TLGen_User user, final int i2, final int i3, TelegramTarget telegramTarget) {
        TLGen_UserFull userFull;
        if (i != this.loadGeneration || getContext() == null) {
            return;
        }
        String str = (!(tLObject instanceof TLGen_users_UserFull) || (userFull = ((TLGen_users_UserFull) tLObject).full_user) == null || userFull.bot_info == null || !(userFull.bot_info.menu_button instanceof TLGen_BotMenuButton_botMenuButton)) ? null : ((TLGen_BotMenuButton_botMenuButton) userFull.bot_info.menu_button).url;
        if (!TextUtils.isEmpty(str)) {
            TLMethod_messages_requestWebView tLRPC$TLMethod_messages_requestWebView = new TLMethod_messages_requestWebView();
            tLRPC$TLMethod_messages_requestWebView.from_bot_menu = true;
            tLRPC$TLMethod_messages_requestWebView.peer = getMessagesController().getInputPeer(user.id);
            tLRPC$TLMethod_messages_requestWebView.bot = getMessagesController().getInputUser(user);
            tLRPC$TLMethod_messages_requestWebView.url = str;
            tLRPC$TLMethod_messages_requestWebView.flags |= 2;
            tLRPC$TLMethod_messages_requestWebView.platform = "android";
            tLRPC$TLMethod_messages_requestWebView.theme_params = buildThemeParams();
            tLRPC$TLMethod_messages_requestWebView.flags |= 4;
            final String str2 = str;
            getConnectionsManager().sendRequest(tLRPC$TLMethod_messages_requestWebView, new RequestDelegate() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda15
                public final void run(TLObject tLObject2, TLRPC.TL_error tLRPC$TL_error) {
                    IosgramMiniAppTabFragment.this.lambda_requestMenuButtonWebApp_11(i, i2, i3, str2, tLObject2, tLRPC$TL_error);
                }
            });
            return;
        }
        final ProgressBar spinner = this.loadingSpinner;
        if (spinner != null) {
            this.bodyContainer.removeView(spinner);
            this.loadingSpinner = null;
        }
        showSetupOrMessageState(getContext(), i2, i3, "@" + telegramTarget.username,
            IosgramConfig.t("У бота @" + telegramTarget.username + " нет встроенного мини-приложения (WebApp). Выберите бота с мини-приложением или веб-адрес.", "Bot @" + telegramTarget.username + " does not provide a Telegram Mini-App (WebApp). Pick a Mini-App bot or web URL."),
            IosgramConfig.t("Изменить мини-приложение", "Change Mini-App"), this::openConfigSheet);
    }

        public void lambda_requestMenuButtonWebApp_11(final int i, final int i2, final int i3, final String str, final TLObject tLObject, TLRPC.TL_error tLRPC$TL_error) {
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                IosgramMiniAppTabFragment.this.lambda_requestMenuButtonWebApp_10(i, tLObject, i2, i3, str);
            }
        });
    }

        public void lambda_requestMenuButtonWebApp_10(int i, TLObject tLObject, int i2, int i3, String str) {
        if (i != this.loadGeneration || getContext() == null) {
            return;
        }
        if (tLObject instanceof TLGen_WebViewResult) {
            TLGen_WebViewResult tLRPC$TLGen_WebViewResult = (TLGen_WebViewResult) tLObject;
            if (!TextUtils.isEmpty(tLRPC$TLGen_WebViewResult.url)) {
                mountAndLoadWebUrl(getContext(), tLRPC$TLGen_WebViewResult.url, i2, i3);
                return;
            }
        }
        mountAndLoadWebUrl(getContext(), str, i2, i3);
    }

    private void mountAndLoadWebUrl(final Context context, String str, int i, int i2) {
        if (this.bodyContainer == null) {
            return;
        }
        this.activeResolvedWebUrl = str;
        destroyWebView();
        this.bodyContainer.removeAllViews();
        this.emptyStateCard = null;
        this.loadingSpinner = null;
        try {
            WebView webView = new WebView(context);
            this.webView = webView;
            webView.setBackgroundColor(Theme.isCurrentThemeDark() ? -14935010 : -1);
            WebSettings settings = this.webView.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setDatabaseEnabled(true);
            settings.setLoadWithOverviewMode(true);
            settings.setUseWideViewPort(true);
            settings.setMediaPlaybackRequiresUserGesture(false);
            settings.setMixedContentMode(2);
            CookieManager.getInstance().setAcceptCookie(true);
            CookieManager.getInstance().setAcceptThirdPartyCookies(this.webView, true);
            this.webView.addJavascriptInterface(new MiniAppJsBridge(), "TelegramWebviewProxy");
            this.webView.setWebChromeClient(new WebChromeClient());
            this.webView.setWebViewClient(new WebViewClient() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment.3
                @Override // android.webkit.WebViewClient
                public boolean shouldOverrideUrlLoading(WebView webView2, String str2) {
                    if (str2 == null) {
                        return false;
                    }
                    if (!str2.startsWith("tg://") && !str2.contains("://t.me/")) {
                        return false;
                    }
                    Browser.openUrl(context, str2);
                    return true;
                }
            });
            FrameLayout.LayoutParams layoutParamsCreateFrame = LayoutHelper.createFrame(-1, -1.0f);
            layoutParamsCreateFrame.topMargin = i;
            layoutParamsCreateFrame.bottomMargin = i2;
            this.bodyContainer.addView(this.webView, layoutParamsCreateFrame);
            this.webView.loadUrl(str);
        } catch (Throwable th) {
            FileLog.e(th);
            Browser.openUrl(context, str);
        }
    }

        final class MiniAppJsBridge {
        private MiniAppJsBridge() {
        }

        @JavascriptInterface
        public void postEvent(final String str, final String str2) {
            AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$MiniAppJsBridge$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    MiniAppJsBridge.this.lambda_postEvent_0(str, str2);
                }
            });
        }

                public void lambda_postEvent_0(String str, String str2) {
            String strOptString;
            if (IosgramMiniAppTabFragment.this.webView == null || str == null) {
                return;
            }
            try {
                if ("web_app_request_theme".equals(str)) {
                    String str3 = IosgramMiniAppTabFragment.this.buildThemeParams().data;
                    IosgramMiniAppTabFragment.this.webView.evaluateJavascript("window.Telegram && window.Telegram.WebView && window.Telegram.WebView.receiveEvent('theme_changed', {theme_params: " + str3 + "});", null);
                    return;
                }
                if ("web_app_request_viewport".equals(str)) {
                    int iMax = Math.max(300, (int) (IosgramMiniAppTabFragment.this.webView.getHeight() / AndroidUtilities.density));
                    IosgramMiniAppTabFragment.this.webView.evaluateJavascript("window.Telegram && window.Telegram.WebView && window.Telegram.WebView.receiveEvent('viewport_changed', {height: " + iMax + ", is_state_stable: true, is_expanded: true});", null);
                    return;
                }
                if ("web_app_open_link".equals(str) || "web_app_open_tg_link".equals(str)) {
                    JSONObject jSONObject = new JSONObject(str2);
                    if (jSONObject.has("url")) {
                        strOptString = jSONObject.optString("url");
                    } else {
                        strOptString = "https://t.me" + jSONObject.optString("path_full");
                    }
                    if (TextUtils.isEmpty(strOptString) || IosgramMiniAppTabFragment.this.getContext() == null) {
                        return;
                    }
                    Browser.openUrl(IosgramMiniAppTabFragment.this.getContext(), strOptString);
                }
            } catch (Throwable unused) {
            }
        }
    }

    private void showSetupOrMessageState(Context context, int i, int i2, String str, String str2, String str3, final Runnable runnable) {
        int i3;
        int i4;
        int i5;
        if (Theme.isCurrentThemeDark()) {
            i4 = -7434605;
            i5 = -14935010;
            i3 = -1;
        } else {
            i3 = -16777216;
            i4 = -9605774;
            i5 = -1;
        }
        int themedColor = getThemedColor(Theme.key_featuredStickers_addButton);
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(1);
        linearLayout.setGravity(1);
        linearLayout.setPadding(AndroidUtilities.dp(24.0f), AndroidUtilities.dp(28.0f), AndroidUtilities.dp(24.0f), AndroidUtilities.dp(24.0f));
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i5);
        gradientDrawable.setCornerRadius(AndroidUtilities.dp(26.0f));
        linearLayout.setBackground(gradientDrawable);
        View view = new View(context);
        Drawable drawableForMiniAppPreview = IosgramTabGlyph.forMiniAppPreview(IosgramTabs.miniAppIconIndex(), 44);
        drawableForMiniAppPreview.setColorFilter(new PorterDuffColorFilter(themedColor, PorterDuff.Mode.SRC_IN));
        view.setBackground(drawableForMiniAppPreview);
        linearLayout.addView(view, LayoutHelper.createLinear(44, 44, 1, 0, 0, 0, 14));
        TextView textView = new TextView(context);
        IosFonts.textViewSetTypeface(textView, IosFonts.semibold());
        IosFonts.textViewSetTextSize(textView, 1, 19.0f);
        textView.setTextColor(i3);
        textView.setGravity(17);
        textView.setText(str);
        linearLayout.addView(textView, LayoutHelper.createLinear(-1, -2, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, 8.0f));
        TextView textView2 = new TextView(context);
        this.emptyStatusText = textView2;
        IosFonts.textViewSetTypeface(textView2, IosFonts.regular());
        IosFonts.textViewSetTextSize(this.emptyStatusText, 1, 14.0f);
        this.emptyStatusText.setTextColor(i4);
        this.emptyStatusText.setGravity(17);
        this.emptyStatusText.setText(str2);
        linearLayout.addView(this.emptyStatusText, LayoutHelper.createLinear(-1, -2, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, 20.0f));
        TextView textView3 = new TextView(context);
        IosFonts.textViewSetTypeface(textView3, IosFonts.semibold());
        IosFonts.textViewSetTextSize(textView3, 1, 15.5f);
        textView3.setTextColor(-1);
        textView3.setGravity(17);
        textView3.setPadding(AndroidUtilities.dp(24.0f), 0, AndroidUtilities.dp(24.0f), 0);
        textView3.setText(str3);
        GradientDrawable gradientDrawable2 = new GradientDrawable();
        gradientDrawable2.setColor(themedColor);
        gradientDrawable2.setCornerRadius(AndroidUtilities.dp(24.0f));
        textView3.setBackground(gradientDrawable2);
        textView3.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramMiniAppTabFragment$$ExternalSyntheticLambda6
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                IosgramMiniAppTabFragment.lambda_showSetupOrMessageState_14(runnable, view2);
            }
        });
        linearLayout.addView(textView3, LayoutHelper.createLinear(-1, 48));
        FrameLayout.LayoutParams layoutParamsCreateFrame = LayoutHelper.createFrame(-1, -2.0f, 17, 20.0f, GlassRim.LIGHT_TOP, 20.0f, GlassRim.LIGHT_TOP);
        layoutParamsCreateFrame.topMargin = i / 2;
        layoutParamsCreateFrame.bottomMargin = i2 / 2;
        this.bodyContainer.addView(linearLayout, layoutParamsCreateFrame);
        this.emptyStateCard = linearLayout;
    }

    static void lambda_showSetupOrMessageState_14(Runnable runnable, View view) {
        if (runnable != null) {
            runnable.run();
        }
    }

    /** 33f #5: hosts a bot web app in the stock BotWebViewContainer; returns false if it could not be created. */
    private boolean mountBotWebView(final Context context, final TLGen_User user, String url, int top, int bottom) {
        try {
            final int bg = Theme.isCurrentThemeDark() ? 0xFF1C1C1E : 0xFFFFFFFF;
            final org.telegram.ui.web.BotWebViewContainer c = new org.telegram.ui.web.BotWebViewContainer(context, getResourceProvider(), bg, true) { };
            this.botContainer = c;
            c.setBackgroundColor(bg);
            if (getParentActivity() != null) {
                c.setParentActivity(getParentActivity());
            }
            final TextView mainBtn = new TextView(context);
            mainBtn.setGravity(android.view.Gravity.CENTER);
            mainBtn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16);
            mainBtn.setTypeface(org.telegram.ui.ios.IosFonts.semibold());
            mainBtn.setVisibility(View.GONE);
            mainBtn.setOnClickListener(v -> {
                if (this.botContainer != null) this.botContainer.onMainButtonPressed();
            });
            this.botMainButton = mainBtn;
            c.setDelegate(new org.telegram.ui.web.BotWebViewContainer.Delegate() {
                @Override public void onCloseRequested(Runnable callback) {
                    if (botWebOverTerminal) {
                        destroyBotViews();
                    }
                    if (callback != null) callback.run();
                }
                @Override public void onWebAppSetupClosingBehavior(boolean needConfirmation) {}
                @Override public void onWebAppSwipingBehavior(boolean allowSwiping) {}
                @Override public void onWebAppSetActionBarColor(int colorKey, int color, boolean isOverrideColor) {}
                @Override public void onWebAppSetBackgroundColor(int color) {
                    if (botContainer != null) botContainer.setBackgroundColor(color);
                }
                @Override public void onWebAppExpand() {}
                @Override public void onWebAppSwitchInlineQuery(TLGen_User botUser, String query, java.util.List<String> chatTypes) {}
                @Override public void onWebAppOpenInvoice(TLGen_InputInvoice inputInvoice, String slug, TLObject response) {
                    if (getParentActivity() != null && slug != null) {
                        Browser.openUrl(getParentActivity(), "https://t.me/$" + slug);
                    }
                }
                @Override public void onSetupMainButton(boolean isVisible, boolean isActive, String text, long emojiId, int color, int textColor, boolean isProgressVisible, boolean hasShineEffect) {
                    if (botMainButton == null) return;
                    botMainButton.setVisibility(isVisible && !TextUtils.isEmpty(text) ? View.VISIBLE : View.GONE);
                    botMainButton.setText(text);
                    botMainButton.setEnabled(isActive);
                    botMainButton.setAlpha(isActive ? 1f : 0.6f);
                    botMainButton.setTextColor(textColor);
                    final android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
                    d.setColor(color);
                    d.setCornerRadius(AndroidUtilities.dp(25));
                    botMainButton.setBackground(d);
                }
                @Override public void onSetupSecondaryButton(boolean isVisible, boolean isActive, String text, long emojiId, int color, int textColor, boolean isProgressVisible, boolean hasShineEffect, String position) {}
                @Override public void onSetBackButtonVisible(boolean visible) {}
                @Override public void onSetSettingsButtonVisible(boolean visible) {}
                @Override public String getWebAppName() {
                    return user != null ? org.telegram.messenger.UserObject.getUserName(user) : null;
                }
            });
            c.setBotUser(user);
            final FrameLayout.LayoutParams lp = LayoutHelper.createFrame(-1, -1.0f);
            lp.topMargin = top;
            lp.bottomMargin = bottom;
            this.bodyContainer.addView(c, lp);
            final FrameLayout.LayoutParams blp = LayoutHelper.createFrame(-1, 50, android.view.Gravity.BOTTOM, 16, 0, 16, 0);
            blp.bottomMargin = bottom + AndroidUtilities.dp(10);
            this.bodyContainer.addView(mainBtn, blp);
            c.loadUrl(this.currentAccount, url);
            return true;
        } catch (Throwable t) {
            FileLog.e(t);
            destroyBotViews();
            return false;
        }
    }

    private void mountBotTerminal(Context context, final TLGen_User user, int top, int bottom) {
        if (this.bodyContainer == null || context == null) return;
        destroyWebView();
        this.bodyContainer.removeAllViews();
        this.emptyStateCard = null;
        this.loadingSpinner = null;
        final IosgramBotTerminalView t = new IosgramBotTerminalView(context, this.currentAccount, user, top, bottom, this::openTerminalWebApp);
        this.botTerminal = t;
        this.bodyContainer.addView(t, LayoutHelper.createFrame(-1, -1.0f));
    }

    /** web-app buttons inside the terminal: request a signed URL, then lay the container over the terminal (back returns). */
    private void openTerminalWebApp(final TLGen_User bot, final String url, final boolean simple) {
        final int gen = this.loadGeneration;
        final TLObject req;
        if (simple) {
            final TLMethod_messages_requestSimpleWebView r = new TLMethod_messages_requestSimpleWebView();
            r.bot = getMessagesController().getInputUser(bot);
            r.url = url;
            r.flags |= 8;
            r.theme_params = buildThemeParams();
            r.flags |= 1;
            r.platform = "android";
            req = r;
        } else {
            final TLMethod_messages_requestWebView r = new TLMethod_messages_requestWebView();
            r.peer = getMessagesController().getInputPeer(bot.id);
            r.bot = getMessagesController().getInputUser(bot);
            r.url = url;
            r.flags |= 2;
            r.theme_params = buildThemeParams();
            r.flags |= 4;
            r.platform = "android";
            req = r;
        }
        getConnectionsManager().sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (gen != this.loadGeneration || getContext() == null || this.bodyContainer == null) return;
            final String signed = res instanceof TLGen_WebViewResult ? ((TLGen_WebViewResult) res).url : null;
            if (TextUtils.isEmpty(signed)) {
                Browser.openUrl(getContext(), url);
                return;
            }
            destroyBotViews();
            final int top = ActionBar.getCurrentActionBarHeight() + AndroidUtilities.statusBarHeight;
            final int bottom = IosTabBarMetrics.barTopFromBottomPx(AndroidUtilities.navigationBarHeight);
            if (mountBotWebView(getContext(), bot, signed, top, bottom)) {
                this.botWebOverTerminal = true;
            }
        }));
    }

    private void destroyBotViews() {
        if (this.botContainer != null) {
            try {
                this.botContainer.destroyWebView();
            } catch (Throwable ignore) {
            }
            if (this.botContainer.getParent() instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) this.botContainer.getParent()).removeView(this.botContainer);
            }
            this.botContainer = null;
        }
        if (this.botMainButton != null && this.botMainButton.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) this.botMainButton.getParent()).removeView(this.botMainButton);
        }
        this.botMainButton = null;
        this.botWebOverTerminal = false;
    }

    private void destroyWebView() {
        destroyBotViews();
        this.botTerminal = null;
        WebView webView = this.webView;
        if (webView != null) {
            try {
                webView.stopLoading();
                this.webView.loadUrl("about:blank");
                this.webView.destroy();
            } catch (Throwable unused) {
            }
            this.webView = null;
        }
    }

    public void onResume() {
        super.onResume();
        WebView webView = this.webView;
        if (webView != null) {
            webView.onResume();
        }
        if (this.botContainer != null && this.botContainer.getWebView() != null) {
            this.botContainer.getWebView().onResume();
        }
        if (this.actionBar != null) {
            this.actionBar.setTitle(IosgramTabs.title(IosgramTabs.MINIAPP));
        }
        if (getContext() == null || TextUtils.equals(IosgramTabs.miniAppUrl(), this.loadedConfigUrl)) {
            return;
        }
        refreshContent(getContext(), true);
    }

    public void onPause() {
        WebView webView = this.webView;
        if (webView != null) {
            webView.onPause();
        }
        if (this.botContainer != null && this.botContainer.getWebView() != null) {
            this.botContainer.getWebView().onPause();
        }
        super.onPause();
    }

    public void onFragmentDestroy() {
        this.loadGeneration++;
        destroyWebView();
        super.onFragmentDestroy();
    }

    public boolean onBackPressed(boolean z) {
        if (this.botContainer != null) {
            if (!z) {
                return false;
            }
            if (this.botContainer.onBackPressed()) {
                return false;
            }
            if (this.botWebOverTerminal) {
                destroyBotViews();
                return false;
            }
        }
        WebView webView = this.webView;
        if (webView == null || !webView.canGoBack()) {
            return super.onBackPressed(z);
        }
        if (!z) {
            return false;
        }
        this.webView.goBack();
        return false;
    }
}
