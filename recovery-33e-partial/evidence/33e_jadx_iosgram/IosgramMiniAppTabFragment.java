package org.telegram.ui.iosgram;

import android.content.Context;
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
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.List;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC$TL_error;
import org.telegram.tgnet.TLRPC$TL_inputBotAppShortName;
import org.telegram.tgnet.TLRPC$TL_messages_requestAppWebView;
import org.telegram.tgnet.TLRPC$TL_messages_requestMainWebView;
import org.telegram.tgnet.TLRPC$TL_messages_requestWebView;
import org.telegram.tgnet.TLRPC$TL_webViewResultUrl;
import org.telegram.tgnet.tl.TL_bots;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SizeNotifierFrameLayout;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.MainTabsActivity$TabFragmentDelegate$CC;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.tabbar.IosTabBarMetrics;
import org.telegram.utils.glass.source.GlassSource;
import org.telegram.utils.glass.source.GlassSourceColor;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramMiniAppTabFragment extends BaseFragment implements MainTabsActivity.TabFragmentDelegate {
    private static final int MENU_MORE = 2;
    private static final int MENU_RELOAD = 1;
    private String activeResolvedWebUrl;
    private FrameLayout bodyContainer;
    private LinearLayout emptyStateCard;
    private TextView emptyStatusText;
    private final GlassSourceColor glassSourceColor;
    private int loadGeneration;
    private String loadedConfigUrl;
    private ProgressBar loadingSpinner;
    private WebView webView;

    private final class MiniAppJsBridge {
        final /* synthetic */ IosgramMiniAppTabFragment this$0;

        /* JADX INFO: renamed from: $r8$lambda$idD2WNL_kiDQG6SrbnT8q5-9X7I, reason: not valid java name */
        public static /* synthetic */ void m3812$r8$lambda$idD2WNL_kiDQG6SrbnT8q59X7I(MiniAppJsBridge r0, String r1, String r2) {
            r0.lambda$postEvent$0(r1, r2);
        }

        /* synthetic */ MiniAppJsBridge(IosgramMiniAppTabFragment r1, IosgramMiniAppTabFragmentIA r2) {
            this(r1);
        }

        private MiniAppJsBridge(IosgramMiniAppTabFragment r1) {
            this.this$0 = r1;
        }

        @JavascriptInterface
        public void postEvent(final String r2, final String r3) {
            AndroidUtilities.runOnUIThread(new IosgramMiniAppTabFragment$MiniAppJsBridge$$ExternalSyntheticLambda0(this, r2, r3));
        }

        private /* synthetic */ void lambda$postEvent$0(String r7, String r8) {
            if (IosgramMiniAppTabFragment.m3807$$Nest$fgetwebView(this.this$0) == null) goto L29;
            if (r7 == null) goto L30;
            if ("web_app_request_theme".equals(r7) == false) goto L10;
            String r9 = IosgramMiniAppTabFragment.m3809$$Nest$mbuildThemeParams(this.this$0).data;     // Catch: Throwable -> L27
            IosgramMiniAppTabFragment.m3807$$Nest$fgetwebView(this.this$0).evaluateJavascript("window.Telegram && window.Telegram.WebView && window.Telegram.WebView.receiveEvent('theme_changed', {theme_params: " + r9 + "});", null);     // Catch: Throwable -> L27
            return;
        L10:
            if ("web_app_request_viewport".equals(r7) == false) goto L14;
            int r10 = Math.max(300, (int) (IosgramMiniAppTabFragment.m3807$$Nest$fgetwebView(this.this$0).getHeight() / AndroidUtilities.density));     // Catch: Throwable -> L27
            IosgramMiniAppTabFragment.m3807$$Nest$fgetwebView(this.this$0).evaluateJavascript("window.Telegram && window.Telegram.WebView && window.Telegram.WebView.receiveEvent('viewport_changed', {height: " + r10 + ", is_state_stable: true, is_expanded: true});", null);     // Catch: Throwable -> L27
            return;
        L14:
            if ("web_app_open_link".equals(r7) == false) goto L16;
        L17:
            JSONObject r11 = new JSONObject(r8);     // Catch: Throwable -> L27
            if (r11.has("url") == false) goto L20;
            String r12 = r11.optString("url");     // Catch: Throwable -> L27
        L22:
            if (TextUtils.isEmpty(r12) == false) goto L24;
            return;
        L24:
            if (this.this$0.getContext() == null) goto L33;
            Browser.openUrl(this.this$0.getContext(), r12);     // Catch: Throwable -> L27
            return;
        L33:
            return;
        L20:
            r12 = "https://t.me" + r11.optString("path_full");     // Catch: Throwable -> L27
            goto L22
        L16:
            if ("web_app_open_tg_link".equals(r7) == true) goto L17;
            return;
        L34:
            return;
        L30:
            return;
        }
    }

    private static final class TelegramTarget {
        String appShortName;
        String rawUrl;
        String startParam;
        String username;

        /* synthetic */ TelegramTarget(IosgramMiniAppTabFragmentIA r1) {
            this();
        }

        private TelegramTarget() {
        }
    }

    public static /* synthetic */ void $r8$lambda$2P382ybkl7e6bDVV1Ez0r2_cLVM(IosgramMiniAppTabFragment r0, int r1, TLObject r2, int r3, int r4, String r5) {
        r0.lambda$requestMenuButtonWebApp$10(r1, r2, r3, r4, r5);
    }

    public static /* synthetic */ void $r8$lambda$2gRvnxE4IMhUz3f1TfflwcJxlcQ(IosgramMiniAppTabFragment r0, int r1, TLObject r2, int r3, int r4, TLRPC.User r5, TelegramTarget r6) {
        r0.lambda$requestBotWebAppUrl$6(r1, r2, r3, r4, r5, r6);
    }

    public static /* synthetic */ void $r8$lambda$4OrqaVRD7OekuTKVcUFCIhYQ7Ms(IosgramMiniAppTabFragment r0, int r1, TLObject r2, TLRPC.User r3, int r4, int r5, TelegramTarget r6) {
        r0.lambda$requestMenuButtonWebApp$12(r1, r2, r3, r4, r5, r6);
    }

    public static /* synthetic */ void $r8$lambda$PUPAeMvVfH749Birkc3m_U1Ymys(IosgramMiniAppTabFragment r0, int r1, TLRPC.User r2, int r3, int r4, TelegramTarget r5, TLObject r6, TLRPC$TL_error r7) {
        r0.lambda$requestMenuButtonWebApp$13(r1, r2, r3, r4, r5, r6, r7);
    }

    /* JADX INFO: renamed from: $r8$lambda$Ptm-r3yHUtRPps7IRI3x5DSKUAs, reason: not valid java name */
    public static /* synthetic */ void m3803$r8$lambda$Ptmr3yHUtRPps7IRI3x5DSKUAs(IosgramMiniAppTabFragment r0) {
        r0.lambda$showMoreMenu$1();
    }

    /* JADX INFO: renamed from: $r8$lambda$Ra2LDHmJ6AG3xDmb0Ph-aOIm2TI, reason: not valid java name */
    public static /* synthetic */ void m3804$r8$lambda$Ra2LDHmJ6AG3xDmb0PhaOIm2TI(IosgramMiniAppTabFragment r0, int r1, int r2, int r3, TLRPC.User r4, TelegramTarget r5, TLObject r6, TLRPC$TL_error r7) {
        r0.lambda$requestBotWebAppUrl$7(r1, r2, r3, r4, r5, r6, r7);
    }

    /* JADX INFO: renamed from: $r8$lambda$VFVzqKj-9zZ0nRP9wYAR2kWQRtI, reason: not valid java name */
    public static /* synthetic */ void m3805$r8$lambda$VFVzqKj9zZ0nRP9wYAR2kWQRtI(IosgramMiniAppTabFragment r0) {
        r0.openConfigSheet();
    }

    public static /* synthetic */ void $r8$lambda$Vh0HJ3MerjOjZ6TP6S51JKQoLCg(IosgramMiniAppTabFragment r0) {
        r0.lambda$openConfigSheet$3();
    }

    public static /* synthetic */ void $r8$lambda$WJbaa340U3LC_Jol4paY0mxTm_A(IosgramMiniAppTabFragment r0) {
        r0.lambda$showMoreMenu$0();
    }

    public static /* synthetic */ void $r8$lambda$aXOIO8jCVwK90CqiMYN95mLGCxQ(IosgramMiniAppTabFragment r0, int r1, TLObject r2, MessagesController r3, TelegramTarget r4, int r5, int r6) {
        r0.lambda$resolveAndMountTelegramMiniApp$4(r1, r2, r3, r4, r5, r6);
    }

    public static /* synthetic */ void $r8$lambda$ekjzmn3j_ZQgACNBTtlS2pxhjBY(IosgramMiniAppTabFragment r0, int r1, TLObject r2, int r3, int r4, TLRPC.User r5, TelegramTarget r6) {
        r0.lambda$requestMainOrMenuWebApp$8(r1, r2, r3, r4, r5, r6);
    }

    public static /* synthetic */ void $r8$lambda$gBufKWm_9nGHrOpsBjinmbyAlfs(IosgramMiniAppTabFragment r0, int r1, MessagesController r2, TelegramTarget r3, int r4, int r5, TLObject r6, TLRPC$TL_error r7) {
        r0.lambda$resolveAndMountTelegramMiniApp$5(r1, r2, r3, r4, r5, r6, r7);
    }

    public static /* synthetic */ void $r8$lambda$nA3xDMG7FvWfsOQrrjRc6juNR8I(IosgramMiniAppTabFragment r0, int r1, int r2, int r3, String r4, TLObject r5, TLRPC$TL_error r6) {
        r0.lambda$requestMenuButtonWebApp$11(r1, r2, r3, r4, r5, r6);
    }

    public static /* synthetic */ void $r8$lambda$xczwcMejbDalBpjOtlCQiyA_aJg(IosgramMiniAppTabFragment r0, int r1, int r2, int r3, TLRPC.User r4, TelegramTarget r5, TLObject r6, TLRPC$TL_error r7) {
        r0.lambda$requestMainOrMenuWebApp$9(r1, r2, r3, r4, r5, r6, r7);
    }

    /* JADX INFO: renamed from: $r8$lambda$zAO8F5L-f4eG7DOncn_LRX2Mq5Q, reason: not valid java name */
    public static /* synthetic */ void m3806$r8$lambda$zAO8F5Lf4eG7DOncn_LRX2Mq5Q(IosgramMiniAppTabFragment r0, String r1) {
        r0.lambda$showMoreMenu$2(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetwebView, reason: not valid java name */
    static /* bridge */ /* synthetic */ WebView m3807$$Nest$fgetwebView(IosgramMiniAppTabFragment r0) {
        return r0.webView;
    }

    /* JADX INFO: renamed from: -$$Nest$fputloadedConfigUrl, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3808$$Nest$fputloadedConfigUrl(IosgramMiniAppTabFragment r0, String r1) {
        r0.loadedConfigUrl = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$mbuildThemeParams, reason: not valid java name */
    static /* bridge */ /* synthetic */ TLRPC.TL_dataJSON m3809$$Nest$mbuildThemeParams(IosgramMiniAppTabFragment r0) {
        return r0.buildThemeParams();
    }

    /* JADX INFO: renamed from: -$$Nest$mrefreshContent, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3810$$Nest$mrefreshContent(IosgramMiniAppTabFragment r0, Context r1, boolean r2) {
        r0.refreshContent(r1, r2);
    }

    /* JADX INFO: renamed from: -$$Nest$mshowMoreMenu, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3811$$Nest$mshowMoreMenu(IosgramMiniAppTabFragment r0, View r1) {
        r0.showMoreMenu(r1);
    }

    public /* synthetic */ GlassSourceRenderNode getFrostedGlassSource() {
        return MainTabsActivity$TabFragmentDelegate$CC.$default$getFrostedGlassSource(this);
    }

    public /* synthetic */ GlassSourceRenderNode getGlassSource() {
        return MainTabsActivity$TabFragmentDelegate$CC.$default$getGlassSource(this);
    }

    public /* synthetic */ boolean hasTabBarSearch() {
        return MainTabsActivity$TabFragmentDelegate$CC.$default$hasTabBarSearch(this);
    }

    public /* synthetic */ void onParentScrollToTop() {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onParentScrollToTop(this);
    }

    public /* synthetic */ void onParentTabAppear() {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onParentTabAppear(this);
    }

    public /* synthetic */ void onTabBarSearch() {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onTabBarSearch(this);
    }

    public /* synthetic */ boolean onTabBarSearchActivated() {
        return MainTabsActivity$TabFragmentDelegate$CC.$default$onTabBarSearchActivated(this);
    }

    public /* synthetic */ void onTabBarSearchDeactivated() {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onTabBarSearchDeactivated(this);
    }

    public /* synthetic */ void onTabBarSearchQuery(String r1) {
        MainTabsActivity$TabFragmentDelegate$CC.$default$onTabBarSearchQuery(this, r1);
    }

    public IosgramMiniAppTabFragment() {
        this.glassSourceColor = new GlassSourceColor();
        this.loadGeneration = 0;
    }

    public boolean canParentTabsSlide(MotionEvent r1, boolean r2) {
        if (this.webView != null) goto L6;
        return true;
    L6:
        return false;
    }

    public GlassSource getGlassSource(int r2) {
        this.glassSourceColor.setColor(getThemedColor(Theme.key_windowBackgroundGray));
        return this.glassSourceColor;
    }

    public View createView(final Context r6) {
        this.actionBar.setBackButtonImage(0);
        this.actionBar.setAllowOverlayTitle(true);
        this.actionBar.setTitle(IosgramTabs.title("miniapp"));
        ActionBarMenu r0 = this.actionBar.createMenu();
        r0.addItem(1, R$drawable.msg_retry);
        final ActionBarMenuItem r1 = r0.addItem(2, R$drawable.ic_ab_other);
        this.actionBar.setActionBarMenuOnItemClick(new AnonymousClass1(this, r6, r1));
        SizeNotifierFrameLayout r2 = new AnonymousClass2(this, r6);
        this.fragmentView = r2;
        FrameLayout r3 = new FrameLayout(r6);
        this.bodyContainer = r3;
        r2.addView(r3, LayoutHelper.createFrame(-1, -1.0f));
        refreshContent(r6, false);
        return this.fragmentView;
    }

    private void showMoreMenu(View r5) {
        ItemOptions r6 = ItemOptions.makeOptions(this, r5);
        r6.add(R$drawable.msg_edit, IosgramConfig.t("Настроить вкладку", "Configure Tab"), new IosgramMiniAppTabFragment$$ExternalSyntheticLambda9(this));
        WebView r0 = this.webView;
        if (r0 != null) goto L5;
    L7:
        r6.add(R$drawable.msg_retry, IosgramConfig.t("Обновить", "Reload"), new IosgramMiniAppTabFragment$$ExternalSyntheticLambda11(this));
        if (TextUtils.isEmpty(this.activeResolvedWebUrl) == true) goto L10;
        final String r1 = this.activeResolvedWebUrl;
    L12:
        if (TextUtils.isEmpty(r1) == false) goto L14;
    L16:
        r6.show();
        return;
    L14:
        if (getContext() == null) goto L16;
        r6.add(R$drawable.msg_openin, IosgramConfig.t("Открыть отдельно", "Open Fullscreen"), new IosgramMiniAppTabFragment$$ExternalSyntheticLambda12(this, r1));
        goto L16
    L10:
        r1 = IosgramTabs.miniAppUrl();
        goto L12
    L5:
        if (r0.canGoBack() == false) goto L7;
        r6.add(R$drawable.msg_arrow_back, IosgramConfig.t("Назад", "Back"), new IosgramMiniAppTabFragment$$ExternalSyntheticLambda10(this));
        goto L7
    }

    private /* synthetic */ void lambda$showMoreMenu$0() {
        this.webView.goBack();
    }

    private /* synthetic */ void lambda$showMoreMenu$1() {
        WebView r0 = this.webView;
        if (r0 == null) goto L7;
        r0.reload();
        return;
    L7:
        if (getContext() == null) goto L10;
        this.loadedConfigUrl = null;
        refreshContent(getContext(), true);
        return;
    }

    private /* synthetic */ void lambda$showMoreMenu$2(String r1) {
        Browser.openUrl(getContext(), r1);
    }

    private void openConfigSheet() {
        if (getContext() != null) goto L5;
        return;
    L5:
        new IosgramMiniAppTabSheet(getContext(), new IosgramMiniAppTabFragment$$ExternalSyntheticLambda5(this)).show();
    }

    private /* synthetic */ void lambda$openConfigSheet$3() {
        if (this.actionBar == null) goto L5;
        this.actionBar.setTitle(IosgramTabs.title("miniapp"));
    L5:
        MainTabsActivity r0 = MainTabsActivity.iosgramCurrent();
        if (r0 == null) goto L9;
        r0.iosgramRefreshMiniAppTabItem();
    L9:
        if (getContext() == null) goto L12;
        this.loadedConfigUrl = null;
        refreshContent(getContext(), true);
        return;
    }

    private void refreshContent(Context r11, boolean r12) {
        if (this.bodyContainer == null) goto L12;
        String r1 = IosgramTabs.miniAppUrl();
        if (r12 == false) goto L7;
    L13:
        this.loadedConfigUrl = r1;
        this.activeResolvedWebUrl = null;
        int r5 = this.loadGeneration + 1;
        this.loadGeneration = r5;
        destroyWebView();
        this.bodyContainer.removeAllViews();
        this.emptyStateCard = null;
        this.loadingSpinner = null;
        int r2 = ActionBar.getCurrentActionBarHeight() + AndroidUtilities.statusBarHeight;
        int r3 = IosTabBarMetrics.barTopFromBottomPx(AndroidUtilities.navigationBarHeight);
        if (TextUtils.isEmpty(r1) == false) goto L17;
        showSetupOrMessageState(r11, r2, r3, IosgramConfig.t("Мини-приложение", "Mini-App"), IosgramConfig.t("Прикрепите любое мини-приложение или веб-апп бота (Кошелёк, Fragment, Игры и др.) прямо на нижнюю панель.", "Pin any Telegram Mini-App or bot WebApp (Wallet, Fragment, Games, etc.) right to your bottom tab bar."), IosgramConfig.t("Выбрать мини-приложение", "Choose Mini-App"), new IosgramMiniAppTabFragment$$ExternalSyntheticLambda9(this));
        return;
    L17:
        TelegramTarget r6 = parseTelegramTarget(r1);
        if (r6 != null) goto L21;
        mountAndLoadWebUrl(r11, r1, r2, r3);
        return;
    L21:
        ProgressBar r4 = new ProgressBar(r11);
        this.loadingSpinner = r4;
        this.bodyContainer.addView(r4, LayoutHelper.createFrame(36, 36, 17));
        resolveAndMountTelegramMiniApp(r11, r6, r2, r3, r5);
        return;
    L7:
        if (TextUtils.equals(r1, this.loadedConfigUrl) == false) goto L13;
        if (this.webView == null) goto L11;
        return;
    L11:
        if (this.emptyStateCard == null) goto L13;
        return;
    }

    private static TelegramTarget parseTelegramTarget(String r8) {
        String r0 = r8.toLowerCase();
        IosgramMiniAppTabFragmentIA r2 = null;
        if (r0.startsWith("tg://") == false) goto L5;
    L39:
        Uri r1 = Uri.parse(r8);     // Catch: Throwable -> L38
        TelegramTarget r3 = new TelegramTarget(r2);     // Catch: Throwable -> L38
        r3.rawUrl = r8;     // Catch: Throwable -> L38
        if ("tg".equalsIgnoreCase(r1.getScheme()) == false) goto L17;
        r3.username = r1.getQueryParameter("domain");     // Catch: Throwable -> L38
        r3.appShortName = r1.getQueryParameter("appname");     // Catch: Throwable -> L38
        r3.startParam = r1.getQueryParameter("startapp");     // Catch: Throwable -> L38
        if (TextUtils.isEmpty(r3.startParam) == false) goto L30;
        r3.startParam = r1.getQueryParameter("start");     // Catch: Throwable -> L38
    L30:
        if (r3.username != null) goto L32;
    L34:
        if (TextUtils.isEmpty(r3.username) == false) goto L37;
        return null;
    L37:
        return r3;
    L32:
        if (r3.username.startsWith("@") == false) goto L34;
        r3.username = r3.username.substring(1);     // Catch: Throwable -> L38
        goto L34
    L17:
        List<String> r9 = r1.getPathSegments();     // Catch: Throwable -> L38
        if (r9 != null) goto L20;
    L26:
        r3.startParam = r1.getQueryParameter("startapp");     // Catch: Throwable -> L38
        if (TextUtils.isEmpty(r3.startParam) == false) goto L30;
        r3.startParam = r1.getQueryParameter("start");     // Catch: Throwable -> L38
        goto L30
    L20:
        if (r9.isEmpty() == true) goto L26;
        r3.username = r9.get(0);     // Catch: Throwable -> L38
        if (r9.size() < 2) goto L26;
        if ("start".equalsIgnoreCase(r9.get(1)) == true) goto L26;
        r3.appShortName = r9.get(1);     // Catch: Throwable -> L38
    L38:
        return null;
    L5:
        if (r0.contains("://t.me/") == true) goto L39;
        if (r0.contains("://telegram.me/") == true) goto L39;
        if (r0.contains("://telegram.dog/") == true) goto L39;
        return null;
    }

    private TLRPC.TL_dataJSON buildThemeParams() {
        TLRPC.TL_dataJSON r0 = new TLRPC.TL_dataJSON();
        boolean r1 = Theme.isCurrentThemeDark();     // Catch: Throwable -> L30
        JSONObject r2 = new JSONObject();     // Catch: Throwable -> L30
        int r4 = 1842206;
        int r5 = 16777215;
        if (r1 == false) goto L6;
        int r6 = 1842206;
    L7:
        r2.put("bg_color", hexRgb(r6));     // Catch: Throwable -> L30
        int r7 = 15921911;
        if (r1 == false) goto L10;
        int r8 = 0;
    L11:
        r2.put("secondary_bg_color", hexRgb(r8));     // Catch: Throwable -> L30
        if (r1 == false) goto L14;
        int r9 = 1842206;
    L15:
        r2.put("header_bg_color", hexRgb(r9));     // Catch: Throwable -> L30
        if (r1 == false) goto L18;
        r7 = 1842206;
    L18:
        r2.put("bottom_bar_bg_color", hexRgb(r7));     // Catch: Throwable -> L30
        if (r1 == true) goto L21;
        r4 = 16777215;
    L21:
        r2.put("section_bg_color", hexRgb(r4));     // Catch: Throwable -> L30
        if (r1 == true) goto L24;
        r5 = 0;
    L24:
        r2.put("text_color", hexRgb(r5));     // Catch: Throwable -> L30
        if (r1 == false) goto L27;
        int r3 = 9342611;
    L28:
        r2.put("hint_color", hexRgb(r3));     // Catch: Throwable -> L30
        r2.put("link_color", hexRgb(getThemedColor(Theme.key_windowBackgroundWhiteLinkText)));     // Catch: Throwable -> L30
        r2.put("button_color", hexRgb(getThemedColor(Theme.key_featuredStickers_addButton)));     // Catch: Throwable -> L30
        r2.put("button_text_color", "#ffffff");     // Catch: Throwable -> L30
        r0.data = r2.toString();     // Catch: Throwable -> L30
        return r0;
    L27:
        r3 = 7171442;
        goto L28
    L14:
        r9 = 16777215;
        goto L15
    L10:
        r8 = 15921911;
        goto L11
    L6:
        r6 = 16777215;
    L30:
        r0.data = "{}";
        return r0;
    }

    private static String hexRgb(int r2) {
        return String.format("#%06x", new Object[]{Integer.valueOf(r2 & 16777215)});
    }

    private void resolveAndMountTelegramMiniApp(Context r10, final TelegramTarget r11, final int r12, final int r13, final int r14) {
        final MessagesController r0 = getMessagesController();
        TLObject r1 = r0.getUserOrChat(r11.username);
        if ((r1 instanceof TLRPC.User) == false) goto L6;
        requestBotWebAppUrl(r10, (TLRPC.User) r1, r11, r12, r13, r14);
        return;
    L6:
        TLRPC.TL_contacts_resolveUsername r7 = new TLRPC.TL_contacts_resolveUsername();
        r7.username = r11.username;
        getConnectionsManager().sendRequest(r7, new IosgramMiniAppTabFragment$$ExternalSyntheticLambda4(this, r14, r0, r11, r12, r13));
    }

    private /* synthetic */ void lambda$resolveAndMountTelegramMiniApp$5(final int r1, final MessagesController r2, final TelegramTarget r3, final int r4, final int r5, final TLObject r6, TLRPC$TL_error r7) {
        AndroidUtilities.runOnUIThread(new IosgramMiniAppTabFragment$$ExternalSyntheticLambda3(this, r1, r6, r2, r3, r4, r5));
    }

    private /* synthetic */ void lambda$resolveAndMountTelegramMiniApp$4(int r8, TLObject r9, MessagesController r10, TelegramTarget r11, int r12, int r13) {
        if (r8 == this.loadGeneration) goto L5;
        return;
    L5:
        if (getContext() != null) goto L7;
        return;
    L7:
        if ((r9 instanceof TLRPC.TL_contacts_resolvedPeer) == false) goto L11;
        TLRPC.TL_contacts_resolvedPeer r14 = (TLRPC.TL_contacts_resolvedPeer) r9;
        r10.putUsers(r14.users, false);
        r10.putChats(r14.chats, false);
        if (r14.users.isEmpty() == true) goto L11;
        TLRPC.User r15 = (TLRPC.User) r14.users.get(0);
    L12:
        TLRPC.User r2 = r15;
        if (r2 == null) goto L16;
        requestBotWebAppUrl(getContext(), r2, r11, r12, r13, r8);
        return;
    L16:
        mountAndLoadWebUrl(getContext(), r11.rawUrl, r12, r13);
        return;
    L11:
        r15 = null;
        goto L12
    }

    private void requestBotWebAppUrl(Context r10, final TLRPC.User r11, final TelegramTarget r12, final int r13, final int r14, final int r15) {
        TLRPC.InputUser r0 = getMessagesController().getInputUser(r11);
        TLRPC.TL_inputPeerSelf r1 = new TLRPC.TL_inputPeerSelf();
        TLRPC.TL_dataJSON r2 = buildThemeParams();
        if (TextUtils.isEmpty(r12.appShortName) == true) goto L9;
        TLRPC$TL_messages_requestAppWebView r16 = new TLRPC$TL_messages_requestAppWebView();
        r16.peer = r1;
        TLRPC$TL_inputBotAppShortName r3 = new TLRPC$TL_inputBotAppShortName();
        r3.bot_id = r0;
        r3.short_name = r12.appShortName;
        r16.app = r3;
        r16.write_allowed = true;
        r16.platform = "android";
        r16.theme_params = r2;
        r16.flags |= 4;
        if (TextUtils.isEmpty(r12.startParam) == true) goto L7;
        r16.start_param = r12.startParam;
        r16.flags |= 2;
    L7:
        getConnectionsManager().sendRequest(r16, new IosgramMiniAppTabFragment$$ExternalSyntheticLambda14(this, r15, r13, r14, r11, r12));
        return;
    L9:
        requestMainOrMenuWebApp(r10, r11, r12, r13, r14, r15);
    }

    private /* synthetic */ void lambda$requestBotWebAppUrl$7(final int r1, final int r2, final int r3, final TLRPC.User r4, final TelegramTarget r5, final TLObject r6, TLRPC$TL_error r7) {
        AndroidUtilities.runOnUIThread(new IosgramMiniAppTabFragment$$ExternalSyntheticLambda1(this, r1, r6, r2, r3, r4, r5));
    }

    private /* synthetic */ void lambda$requestBotWebAppUrl$6(int r8, TLObject r9, int r10, int r11, TLRPC.User r12, TelegramTarget r13) {
        if (r8 == this.loadGeneration) goto L5;
        return;
    L5:
        if (getContext() != null) goto L7;
        return;
    L7:
        if ((r9 instanceof TLRPC$TL_webViewResultUrl) == false) goto L12;
        TLRPC$TL_webViewResultUrl r14 = (TLRPC$TL_webViewResultUrl) r9;
        if (TextUtils.isEmpty(r14.url) == true) goto L12;
        mountAndLoadWebUrl(getContext(), r14.url, r10, r11);
        return;
    L12:
        requestMainOrMenuWebApp(getContext(), r12, r13, r10, r11, r8);
    }

    private void requestMainOrMenuWebApp(Context r9, final TLRPC.User r10, final TelegramTarget r11, final int r12, final int r13, final int r14) {
        TLRPC$TL_messages_requestMainWebView r15 = new TLRPC$TL_messages_requestMainWebView();
        r15.peer = new TLRPC.TL_inputPeerSelf();
        r15.bot = getMessagesController().getInputUser(r10);
        r15.platform = "android";
        r15.theme_params = buildThemeParams();
        r15.flags |= 1;
        if (TextUtils.isEmpty(r11.startParam) == true) goto L5;
        r15.start_param = r11.startParam;
        r15.flags |= 2;
    L5:
        getConnectionsManager().sendRequest(r15, new IosgramMiniAppTabFragment$$ExternalSyntheticLambda0(this, r14, r12, r13, r10, r11));
    }

    private /* synthetic */ void lambda$requestMainOrMenuWebApp$9(final int r1, final int r2, final int r3, final TLRPC.User r4, final TelegramTarget r5, final TLObject r6, TLRPC$TL_error r7) {
        AndroidUtilities.runOnUIThread(new IosgramMiniAppTabFragment$$ExternalSyntheticLambda7(this, r1, r6, r2, r3, r4, r5));
    }

    private /* synthetic */ void lambda$requestMainOrMenuWebApp$8(int r8, TLObject r9, int r10, int r11, TLRPC.User r12, TelegramTarget r13) {
        if (r8 == this.loadGeneration) goto L5;
        return;
    L5:
        if (getContext() != null) goto L7;
        return;
    L7:
        if ((r9 instanceof TLRPC$TL_webViewResultUrl) == false) goto L12;
        TLRPC$TL_webViewResultUrl r14 = (TLRPC$TL_webViewResultUrl) r9;
        if (TextUtils.isEmpty(r14.url) == true) goto L12;
        mountAndLoadWebUrl(getContext(), r14.url, r10, r11);
        return;
    L12:
        requestMenuButtonWebApp(getContext(), r12, r13, r10, r11, r8);
    }

    private void requestMenuButtonWebApp(Context r9, final TLRPC.User r10, final TelegramTarget r11, final int r12, final int r13, final int r14) {
        TLRPC.TL_users_getFullUser r15 = new TLRPC.TL_users_getFullUser();
        r15.id = getMessagesController().getInputUser(r10);
        getConnectionsManager().sendRequest(r15, new IosgramMiniAppTabFragment$$ExternalSyntheticLambda8(this, r14, r10, r12, r13, r11));
    }

    private /* synthetic */ void lambda$requestMenuButtonWebApp$13(final int r1, final TLRPC.User r2, final int r3, final int r4, final TelegramTarget r5, final TLObject r6, TLRPC$TL_error r7) {
        AndroidUtilities.runOnUIThread(new IosgramMiniAppTabFragment$$ExternalSyntheticLambda13(this, r1, r6, r2, r3, r4, r5));
    }

    private /* synthetic */ void lambda$requestMenuButtonWebApp$12(final int r10, TLObject r11, TLRPC.User r12, final int r13, final int r14, TelegramTarget r15) {
        if (r10 == this.loadGeneration) goto L5;
        return;
    L5:
        if (getContext() != null) goto L7;
        return;
    L7:
        if ((r11 instanceof TLRPC.TL_users_userFull) == false) goto L15;
        TLRPC.UserFull r1 = ((TLRPC.TL_users_userFull) r11).full_user;
        if (r1 == null) goto L15;
        if (r1.bot_info == null) goto L15;
        if ((r1.bot_info.menu_button instanceof TL_bots.TL_botMenuButton) == false) goto L15;
        String r2 = r1.bot_info.menu_button.url;
    L17:
        if (TextUtils.isEmpty(r2) == true) goto L20;
        TLRPC$TL_messages_requestWebView r6 = new TLRPC$TL_messages_requestWebView();
        r6.from_bot_menu = true;
        r6.peer = getMessagesController().getInputPeer(r12.id);
        r6.bot = getMessagesController().getInputUser(r12);
        r6.url = r2;
        r6.flags |= 2;
        r6.platform = "android";
        r6.theme_params = buildThemeParams();
        r6.flags |= 4;
        final String r5 = r2;
        getConnectionsManager().sendRequest(r6, new IosgramMiniAppTabFragment$$ExternalSyntheticLambda15(this, r10, r13, r14, r5));
        return;
    L20:
        ProgressBar r3 = this.loadingSpinner;
        if (r3 == null) goto L23;
        this.bodyContainer.removeView(r3);
        this.loadingSpinner = null;
    L23:
        showSetupOrMessageState(getContext(), r13, r14, "@" + r15.username, IosgramConfig.t("У бота @" + r15.username + " нет встроенного мини-приложения (WebApp). Выберите бота с мини-приложением или веб-адрес.", "Bot @" + r15.username + " does not provide a Telegram Mini-App (WebApp). Pick a Mini-App bot or web URL."), IosgramConfig.t("Изменить мини-приложение", "Change Mini-App"), new IosgramMiniAppTabFragment$$ExternalSyntheticLambda9(this));
        return;
    L15:
        r2 = null;
        goto L17
    }

    private /* synthetic */ void lambda$requestMenuButtonWebApp$11(final int r2, final int r3, final int r4, final String r5, final TLObject r6, TLRPC$TL_error r7) {
        AndroidUtilities.runOnUIThread(new IosgramMiniAppTabFragment$$ExternalSyntheticLambda2(this, r2, r6, r3, r4, r5));
    }

    private /* synthetic */ void lambda$requestMenuButtonWebApp$10(int r2, TLObject r3, int r4, int r5, String r6) {
        if (r2 == this.loadGeneration) goto L5;
        return;
    L5:
        if (getContext() != null) goto L7;
        return;
    L7:
        if ((r3 instanceof TLRPC$TL_webViewResultUrl) == false) goto L12;
        TLRPC$TL_webViewResultUrl r7 = (TLRPC$TL_webViewResultUrl) r3;
        if (TextUtils.isEmpty(r7.url) == true) goto L12;
        mountAndLoadWebUrl(getContext(), r7.url, r4, r5);
        return;
    L12:
        mountAndLoadWebUrl(getContext(), r6, r4, r5);
    }

    private void mountAndLoadWebUrl(final Context r6, String r7, int r8, int r9) {
        if (this.bodyContainer != null) goto L5;
        return;
    L5:
        this.activeResolvedWebUrl = r7;
        destroyWebView();
        this.bodyContainer.removeAllViews();
        IosgramMiniAppTabFragmentIA r0 = null;
        this.emptyStateCard = null;
        this.loadingSpinner = null;
        WebView r1 = new WebView(r6);     // Catch: Throwable -> L12
        this.webView = r1;     // Catch: Throwable -> L12
        if (Theme.isCurrentThemeDark() == false) goto L9;
        int r2 = -14935010;
    L10:
        r1.setBackgroundColor(r2);     // Catch: Throwable -> L12
        WebSettings r3 = this.webView.getSettings();     // Catch: Throwable -> L12
        r3.setJavaScriptEnabled(true);     // Catch: Throwable -> L12
        r3.setDomStorageEnabled(true);     // Catch: Throwable -> L12
        r3.setDatabaseEnabled(true);     // Catch: Throwable -> L12
        r3.setLoadWithOverviewMode(true);     // Catch: Throwable -> L12
        r3.setUseWideViewPort(true);     // Catch: Throwable -> L12
        r3.setMediaPlaybackRequiresUserGesture(false);     // Catch: Throwable -> L12
        r3.setMixedContentMode(2);     // Catch: Throwable -> L12
        CookieManager.getInstance().setAcceptCookie(true);     // Catch: Throwable -> L12
        CookieManager.getInstance().setAcceptThirdPartyCookies(this.webView, true);     // Catch: Throwable -> L12
        this.webView.addJavascriptInterface(new MiniAppJsBridge(this, r0), "TelegramWebviewProxy");     // Catch: Throwable -> L12
        this.webView.setWebChromeClient(new WebChromeClient());     // Catch: Throwable -> L12
        this.webView.setWebViewClient(new AnonymousClass3(this, r6));     // Catch: Throwable -> L12
        FrameLayout.LayoutParams r4 = LayoutHelper.createFrame(-1, -1.0f);     // Catch: Throwable -> L12
        r4.topMargin = r8;     // Catch: Throwable -> L12
        r4.bottomMargin = r9;     // Catch: Throwable -> L12
        this.bodyContainer.addView(this.webView, r4);     // Catch: Throwable -> L12
        this.webView.loadUrl(r7);     // Catch: Throwable -> L12
        return;
    L9:
        r2 = -1;
    L12:
        th = move-exception;
        FileLog.e(th);
        Browser.openUrl(r6, r7);
    }

    private void showSetupOrMessageState(Context r21, int r22, int r23, String r24, String r25, String r26, final Runnable r27) {
        if (Theme.isCurrentThemeDark() == false) goto L5;
        int r5 = -7434605;
        int r4 = -14935010;
        int r2 = -1;
    L6:
        int r6 = getThemedColor(Theme.key_featuredStickers_addButton);
        LinearLayout r7 = new LinearLayout(r21);
        r7.setOrientation(1);
        r7.setGravity(1);
        r7.setPadding(AndroidUtilities.dp(24.0f), AndroidUtilities.dp(28.0f), AndroidUtilities.dp(24.0f), AndroidUtilities.dp(24.0f));
        GradientDrawable r10 = new GradientDrawable();
        r10.setColor(r4);
        r10.setCornerRadius(AndroidUtilities.dp(26.0f));
        r7.setBackground(r10);
        View r8 = new View(r21);
        Drawable r11 = IosgramTabGlyph.forMiniAppPreview(IosgramTabs.miniAppIconIndex(), 44);
        r11.setColorFilter(new PorterDuffColorFilter(r6, PorterDuff.Mode.SRC_IN));
        r8.setBackground(r11);
        r7.addView(r8, LayoutHelper.createLinear(44, 44, 1, 0, 0, 0, 14));
        TextView r9 = new TextView(r21);
        IosFonts.textViewSetTypeface(r9, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r9, 1, 19.0f);
        r9.setTextColor(r2);
        r9.setGravity(17);
        r9.setText(r24);
        r7.addView(r9, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 8.0f));
        TextView r12 = new TextView(r21);
        this.emptyStatusText = r12;
        IosFonts.textViewSetTypeface(r12, IosFonts.regular());
        IosFonts.textViewSetTextSize(this.emptyStatusText, 1, 14.0f);
        this.emptyStatusText.setTextColor(r5);
        this.emptyStatusText.setGravity(17);
        this.emptyStatusText.setText(r25);
        r7.addView(this.emptyStatusText, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 20.0f));
        TextView r13 = new TextView(r21);
        IosFonts.textViewSetTypeface(r13, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r13, 1, 15.5f);
        r13.setTextColor(-1);
        r13.setGravity(17);
        r13.setPadding(AndroidUtilities.dp(24.0f), 0, AndroidUtilities.dp(24.0f), 0);
        r13.setText(r26);
        GradientDrawable r1 = new GradientDrawable();
        r1.setColor(r6);
        r1.setCornerRadius(AndroidUtilities.dp(24.0f));
        r13.setBackground(r1);
        r13.setOnClickListener(new IosgramMiniAppTabFragment$$ExternalSyntheticLambda6(r27));
        r7.addView(r13, LayoutHelper.createLinear(-1, 48));
        FrameLayout.LayoutParams r3 = LayoutHelper.createFrame(-1, -2.0f, 17, 20.0f, 0.0f, 20.0f, 0.0f);
        r3.topMargin = r22 / 2;
        r3.bottomMargin = r23 / 2;
        this.bodyContainer.addView(r7, r3);
        this.emptyStateCard = r7;
        return;
    L5:
        r2 = -16777216;
        r5 = -9605774;
        r4 = -1;
        goto L6
    }

    static /* synthetic */ void lambda$showSetupOrMessageState$14(Runnable r0, View r1) {
        if (r0 == null) goto L5;
        r0.run();
        return;
    }

    private void destroyWebView() {
        WebView r0 = this.webView;
        if (r0 == null) goto L10;
        r0.stopLoading();     // Catch: Throwable -> L7
        this.webView.loadUrl("about:blank");     // Catch: Throwable -> L7
        this.webView.destroy();     // Catch: Throwable -> L7
    L5:
        this.webView = null;
        return;
    }

    public void onResume() {
        super.onResume();
        WebView r0 = this.webView;
        if (r0 == null) goto L6;
        r0.onResume();
    L6:
        if (this.actionBar == null) goto L9;
        this.actionBar.setTitle(IosgramTabs.title("miniapp"));
    L9:
        if (getContext() != null) goto L11;
        return;
    L11:
        if (TextUtils.equals(IosgramTabs.miniAppUrl(), this.loadedConfigUrl) == true) goto L15;
        refreshContent(getContext(), true);
        return;
    }

    public void onPause() {
        WebView r0 = this.webView;
        if (r0 == null) goto L5;
        r0.onPause();
    L5:
        super.onPause();
    }

    public void onFragmentDestroy() {
        this.loadGeneration++;
        destroyWebView();
        super.onFragmentDestroy();
    }

    public boolean onBackPressed(boolean r2) {
        WebView r0 = this.webView;
        if (r0 == null) goto L11;
        if (r0.canGoBack() == false) goto L11;
        if (r2 == false) goto L12;
        this.webView.goBack();
        return false;
    L12:
        return false;
    L11:
        return super.onBackPressed(r2);
    }
}
