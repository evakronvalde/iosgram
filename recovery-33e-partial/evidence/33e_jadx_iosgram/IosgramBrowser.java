package org.telegram.ui.iosgram;

import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.text.TextUtils;
import android.view.ContextThemeWrapper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.Theme$;
import org.telegram.ui.ChatActivity$;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosFonts$$ExternalSyntheticApiModelOutline1;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramBrowser extends BaseFragment {
    private static final String DESKTOP_UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_6) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15";
    private IosgramViewerChrome.GlassCapsule address;
    private EditText addressEdit;
    private TextView addressText;
    private IosgramViewerChrome.GlassButton back;
    private FrameLayout bottomBg;
    private TextView cancelEdit;
    private WebChromeClient.CustomViewCallback customCallback;
    private View customView;
    private boolean desktop;
    private boolean editing;
    private IosgramViewerChrome.GlassButton forward;
    private boolean loading;
    private LockView lock;
    private IosgramViewerChrome.GlassButton reload;
    private FrameLayout root;
    private LinearLayout searchBar;
    private TextView searchCount;
    private EditText searchField;
    private boolean searching;
    private final String startUrl;
    private LinearLayout topBar;
    private FrameLayout topBg;
    private WebView webView;

    private static class LockView extends View {
        private final Paint p;
        private final RectF r;

        LockView(Context r2) {
            super(r2);
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.p = r3;
            this.r = new RectF();
        }

        @Override // android.view.View
        protected void onDraw(Canvas r13) {
            float r0 = getWidth();
            float r1 = getHeight();
            this.p.setColor(IosgramViewerChrome.secondary());
            this.p.setStyle(Paint.Style.FILL);
            this.r.set(0.0f, 0.42f * r1, r0, r1);
            r13.drawRoundRect(this.r, AndroidUtilities.dp(2.5f), AndroidUtilities.dp(2.5f), this.p);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(AndroidUtilities.dp(1.8f));
            float r5 = r0 * 0.2f;
            float r2 = r0 * 0.8f;
            this.r.set(r5, 0.06f * r1, r2, 0.7f * r1);
            r13.drawArc(this.r, 180.0f, 180.0f, false, this.p);
            float r8 = r1 * 0.38f;
            float r10 = r1 * 0.5f;
            r13.drawLine(r5, r8, r5, r10, this.p);
            r13.drawLine(r2, r8, r2, r10, this.p);
        }
    }

    public static /* synthetic */ void $r8$lambda$1G16WQroxlLdLMQH22tmncIoAOA(IosgramBrowser r0, View r1) {
        r0.lambda$buildTop$7(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$2z2ELloO1Puyn-Wkbkdi4huVQ_8, reason: not valid java name */
    public static /* synthetic */ void m3697$r8$lambda$2z2ELloO1PuynWkbkdi4huVQ_8(IosgramBrowser r0, View r1) {
        r0.lambda$buildBottom$11(r1);
    }

    public static /* synthetic */ void $r8$lambda$62PcmNO3QLk1IDpG9kAL1ofA1ao(IosgramBrowser r0, View r1) {
        r0.lambda$buildBottom$8(r1);
    }

    public static /* synthetic */ void $r8$lambda$B64radwK4TuiNuHaMGzsVWolECI(IosgramBrowser r0, View r1) {
        r0.lambda$buildBottom$12(r1);
    }

    public static /* synthetic */ void $r8$lambda$BfNmdYgZ_Q3qBlzVO2A42f7y5JI(IosgramBrowser r0, int r1, int r2, boolean r3) {
        r0.lambda$createView$1(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$CvpllbzfzQSGU573zpz2a5Vegvc(IosgramBrowser r0, boolean r1) {
        r0.lambda$showMenu$20(r1);
    }

    public static /* synthetic */ void $r8$lambda$H4AP4qdm5qGi5QYIuAatKS_J3gM(IosgramBrowser r0, View r1) {
        r0.lambda$buildSearch$16(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$M0oxfwyqxk5I-yfKJhf48sJKLIo, reason: not valid java name */
    public static /* synthetic */ void m3698$r8$lambda$M0oxfwyqxk5IyfKJhf48sJKLIo(IosgramBrowser r0) {
        r0.openExternal();
    }

    public static /* synthetic */ void $r8$lambda$NVahal_J7_bsumoVd5vEt9c6OBk(IosgramBrowser r0, View r1) {
        r0.lambda$buildSearch$15(r1);
    }

    public static /* synthetic */ WindowInsets $r8$lambda$NimLvf4cJPU2yYhHJsqYUkuu7p0(IosgramBrowser r0, FrameLayout.LayoutParams r1, View r2, WindowInsets r3) {
        return r0.lambda$createView$2(r1, r2, r3);
    }

    /* JADX INFO: renamed from: $r8$lambda$UG8aJdkJV3-rysOaUZafCIhd_6c, reason: not valid java name */
    public static /* synthetic */ void m3699$r8$lambda$UG8aJdkJV3rysOaUZafCIhd_6c(IosgramBrowser r0) {
        r0.lambda$showMenu$18();
    }

    /* JADX INFO: renamed from: $r8$lambda$VcV-ZW8Hy26jAdLwitePZH9UaWI, reason: not valid java name */
    public static /* synthetic */ void m3700$r8$lambda$VcVZW8Hy26jAdLwitePZH9UaWI(IosgramBrowser r0, Uri r1, String r2, String r3, String r4, String r5, AlertDialog r6, int r7) {
        r0.lambda$download$17(r1, r2, r3, r4, r5, r6, r7);
    }

    public static /* synthetic */ void $r8$lambda$XqW_OPmgKztR9s8AYL0QUICixAM(IosgramBrowser r0, View r1) {
        r0.lambda$buildBottom$10(r1);
    }

    public static /* synthetic */ void $r8$lambda$cHb9w7qyeJA9An02uFxCU2d9PT0(IosgramBrowser r0, View r1) {
        r0.lambda$buildBottom$9(r1);
    }

    public static /* synthetic */ void $r8$lambda$dZVkxw6DaeOKXflSJ9VujpkFJhk(IosgramBrowser r0) {
        r0.openSearch();
    }

    /* JADX INFO: renamed from: $r8$lambda$f-2HPfBheGRdwp3_pbPCPNsuP3g, reason: not valid java name */
    public static /* synthetic */ boolean m3701$r8$lambda$f2HPfBheGRdwp3_pbPCPNsuP3g(IosgramBrowser r0, TextView r1, int r2, KeyEvent r3) {
        return r0.lambda$buildSearch$13(r1, r2, r3);
    }

    /* JADX INFO: renamed from: $r8$lambda$jmyqVeCQdwuzgGtiTI-oKpvTW0U, reason: not valid java name */
    public static /* synthetic */ void m3702$r8$lambda$jmyqVeCQdwuzgGtiTIoKpvTW0U(IosgramBrowser r0, View r1) {
        r0.lambda$buildTop$6(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$mG7k-mBrX2-QTBOHD0YgVTsJAVQ, reason: not valid java name */
    public static /* synthetic */ void m3703$r8$lambda$mG7kmBrX2QTBOHD0YgVTsJAVQ(IosgramBrowser r0, View r1) {
        r0.lambda$buildTop$3(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$mP-1p0jTuZEZ8k_DgJAqdzckx1k, reason: not valid java name */
    public static /* synthetic */ void m3704$r8$lambda$mP1p0jTuZEZ8k_DgJAqdzckx1k(IosgramBrowser r0, View r1) {
        r0.lambda$buildSearch$14(r1);
    }

    public static /* synthetic */ void $r8$lambda$u6KPTJ5XAmEDzF3hRKIC2wxvbkI(IosgramBrowser r0) {
        r0.lambda$showMenu$19();
    }

    public static /* synthetic */ void $r8$lambda$uPjo5wDnBbBPk9HLrn22qFgur48(IosgramBrowser r0, String r1, String r2, String r3, String r4, long r5) {
        r0.lambda$createView$0(r1, r2, r3, r4, r5);
    }

    public static /* synthetic */ void $r8$lambda$yrdFPcxLjjFenwzYbI_bub0gHvw(IosgramBrowser r0, View r1) {
        r0.lambda$buildTop$5(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$zXVVoP-dhYu9U5BWa5GASqRSWeg, reason: not valid java name */
    public static /* synthetic */ boolean m3705$r8$lambda$zXVVoPdhYu9U5BWa5GASqRSWeg(IosgramBrowser r0, TextView r1, int r2, KeyEvent r3) {
        return r0.lambda$buildTop$4(r1, r2, r3);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetaddress, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramViewerChrome.GlassCapsule m3706$$Nest$fgetaddress(IosgramBrowser r0) {
        return r0.address;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcustomView, reason: not valid java name */
    static /* bridge */ /* synthetic */ View m3707$$Nest$fgetcustomView(IosgramBrowser r0) {
        return r0.customView;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetroot, reason: not valid java name */
    static /* bridge */ /* synthetic */ FrameLayout m3708$$Nest$fgetroot(IosgramBrowser r0) {
        return r0.root;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetsearchCount, reason: not valid java name */
    static /* bridge */ /* synthetic */ TextView m3709$$Nest$fgetsearchCount(IosgramBrowser r0) {
        return r0.searchCount;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetwebView, reason: not valid java name */
    static /* bridge */ /* synthetic */ WebView m3710$$Nest$fgetwebView(IosgramBrowser r0) {
        return r0.webView;
    }

    /* JADX INFO: renamed from: -$$Nest$fputcustomCallback, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3711$$Nest$fputcustomCallback(IosgramBrowser r0, WebChromeClient.CustomViewCallback r1) {
        r0.customCallback = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$fputcustomView, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3712$$Nest$fputcustomView(IosgramBrowser r0, View r1) {
        r0.customView = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$fputloading, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3713$$Nest$fputloading(IosgramBrowser r0, boolean r1) {
        r0.loading = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$mhandle, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m3714$$Nest$mhandle(IosgramBrowser r0, Uri r1) {
        return r0.handle(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$mhideCustomView, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3715$$Nest$mhideCustomView(IosgramBrowser r0) {
        r0.hideCustomView();
    }

    /* JADX INFO: renamed from: -$$Nest$mupdateChrome, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m3716$$Nest$mupdateChrome(IosgramBrowser r0, String r1) {
        r0.updateChrome(r1);
    }

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    public boolean isSwipeBackEnabled(MotionEvent r1) {
        return false;
    }

    public static boolean open(String r2) {
        BaseFragment r0 = LaunchActivity.getLastFragment();
        if (r0 != null) goto L5;
        return false;
    L5:
        if (r0.getParentActivity() != null) goto L7;
        return false;
    L7:
        if (TextUtils.isEmpty(r2) == false) goto L9;
        return false;
    L9:
        return r0.presentFragment(new IosgramBrowser(r2));
    }

    public IosgramBrowser(String r1) {
        this.startUrl = r1;
    }

    public boolean isLightStatusBar() {
        return !IosgramViewerChrome.dark();
    }

    public View createView(Context r6) {
        this.actionBar.setAddToContainer(false);
        FrameLayout r0 = new FrameLayout(r6);
        this.root = r0;
        r0.setBackgroundColor(IosgramViewerChrome.background());
        this.fragmentView = this.root;
        boolean r1 = Theme.isCurrentThemeDark();
        if (r1 == false) goto L5;
        Context r3 = new ContextThemeWrapper(r6, 16974120);
    L6:
        this.webView = new WebView(r3);
        if (WebViewFeature.isFeatureSupported("ALGORITHMIC_DARKENING") == false) goto L10;
        WebSettingsCompat.setAlgorithmicDarkeningAllowed(this.webView.getSettings(), r1);     // Catch: Throwable -> L18
    L20:
        goto L14
    L10:
        if (r1 == false) goto L20;
        if (WebViewFeature.isFeatureSupported("FORCE_DARK") == false) goto L20;
        WebSettingsCompat.setForceDark(this.webView.getSettings(), 2);     // Catch: Throwable -> L18
    L14:
        WebSettings r2 = this.webView.getSettings();
        r2.setJavaScriptEnabled(true);
        r2.setDomStorageEnabled(true);
        r2.setDatabaseEnabled(true);
        r2.setSupportZoom(true);
        r2.setBuiltInZoomControls(true);
        r2.setDisplayZoomControls(false);
        r2.setLoadWithOverviewMode(true);
        r2.setUseWideViewPort(true);
        r2.setMediaPlaybackRequiresUserGesture(false);
        r2.setMixedContentMode(2);
        r2.setAllowFileAccess(false);
        CookieManager.getInstance().setAcceptCookie(true);     // Catch: Throwable -> L19
        CookieManager.getInstance().setAcceptThirdPartyCookies(this.webView, true);     // Catch: Throwable -> L19
    L16:
        this.webView.setWebViewClient(new AnonymousClass1(this));
        this.webView.setWebChromeClient(new AnonymousClass2(this));
        this.webView.setDownloadListener(new IosgramBrowser$$ExternalSyntheticLambda5(this));
        this.webView.setFindListener(new IosgramBrowser$$ExternalSyntheticLambda6(this));
        this.root.addView(this.webView, LayoutHelper.createFrame(-1, -1.0f));
        final FrameLayout.LayoutParams r4 = (FrameLayout.LayoutParams) this.webView.getLayoutParams();
        r4.topMargin = AndroidUtilities.statusBarHeight + AndroidUtilities.dp(60.0f);
        r4.bottomMargin = AndroidUtilities.dp(64.0f) + AndroidUtilities.navigationBarHeight;
        buildTop(r6);
        buildBottom(r6);
        buildSearch(r6);
        this.root.setOnApplyWindowInsetsListener(new IosgramBrowser$$ExternalSyntheticLambda7(this, r4));
        this.webView.loadUrl(this.startUrl);
        updateChrome(this.startUrl);
        return this.root;
    L5:
        r3 = r6;
        goto L6
    }

    private /* synthetic */ void lambda$createView$0(String r1, String r2, String r3, String r4, long r5) {
        download(r1, r2, r3, r4, r5);
    }

    private /* synthetic */ void lambda$createView$1(int r3, int r4, boolean r5) {
        if (this.searchCount != null) goto L5;
        return;
    L5:
        String r1 = "";
        if (this.searchField.getText().length() != 0) goto L9;
        this.searchCount.setText("");
        return;
    L9:
        TextView r2 = this.searchCount;
        if (r4 != 0) goto L15;
        if (r5 == false) goto L13;
        r1 = IosgramConfig.t("нет", "none");
    L13:
        r2.setText(r1);
        return;
    L15:
        r2.setText((r3 + 1) + IosgramConfig.t(" из ", " of ") + r4);
    }

    private /* synthetic */ WindowInsets lambda$createView$2(FrameLayout.LayoutParams r7, View r8, WindowInsets r9) {
        if (Build.VERSION.SDK_INT < 30) goto L5;
        Insets r10 = ChatActivity$.ExternalSyntheticApiModelOutline0.m(r9, IosFonts$$ExternalSyntheticApiModelOutline1.m$1() | IosFonts$$ExternalSyntheticApiModelOutline1.m$2());
        int r0 = ChatActivity$.ExternalSyntheticApiModelOutline0.m(r10);
        int r1 = Theme$.ExternalSyntheticApiModelOutline0.m$2(r10);
        int r2 = Theme$.ExternalSyntheticApiModelOutline0.m(r10);
        int r11 = Theme$.ExternalSyntheticApiModelOutline0.m$1(r10);
    L6:
        r7.topMargin = AndroidUtilities.dp(60.0f) + r0;
        r7.bottomMargin = AndroidUtilities.dp(64.0f) + r1;
        r7.leftMargin = r2;
        r7.rightMargin = r11;
        this.webView.setLayoutParams(r7);
        FrameLayout r12 = this.topBg;
        if (r12 == null) goto L9;
        r12.setPadding(r2, AndroidUtilities.dp(2.0f) + r0, r11, AndroidUtilities.dp(2.0f));
    L9:
        FrameLayout r13 = this.bottomBg;
        if (r13 == null) goto L12;
        r13.setPadding(r2, 0, r11, r1);
    L12:
        LinearLayout r6 = this.searchBar;
        if (r6 == null) goto L15;
        r6.setPadding(r2, r0 + AndroidUtilities.dp(2.0f), r11, AndroidUtilities.dp(2.0f));
    L15:
        return r9;
    L5:
        r0 = r9.getSystemWindowInsetTop();
        r1 = r9.getSystemWindowInsetBottom();
        r2 = r9.getSystemWindowInsetLeft();
        r11 = r9.getSystemWindowInsetRight();
        goto L6
    }

    private void buildTop(Context r15) {
        FrameLayout r0 = new FrameLayout(r15);
        this.topBg = r0;
        r0.setBackgroundColor(IosgramViewerChrome.background());
        this.root.addView(r0, LayoutHelper.createFrame(-1, -2, 48));
        r0.setPadding(0, AndroidUtilities.statusBarHeight + AndroidUtilities.dp(2.0f), 0, AndroidUtilities.dp(2.0f));
        LinearLayout r1 = new LinearLayout(r15);
        this.topBar = r1;
        r1.setOrientation(0);
        this.topBar.setGravity(16);
        r0.addView(this.topBar, LayoutHelper.createFrame(-1, 56.0f));
        IosgramViewerChrome.GlassButton r2 = new IosgramViewerChrome.GlassButton(r15, 0);
        r2.setContentDescription(IosgramConfig.t("Закрыть", "Close"));
        r2.setOnClickListener(new IosgramBrowser$$ExternalSyntheticLambda17(this));
        this.topBar.addView(r2, LayoutHelper.createLinear(52, 52, 16, 8, 0, 0, 0));
        IosgramViewerChrome.GlassCapsule r3 = new IosgramViewerChrome.GlassCapsule(r15);
        this.address = r3;
        r3.setOrientation(0);
        this.address.setGravity(17);
        this.address.setPadding(AndroidUtilities.dp(18.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(18.0f), AndroidUtilities.dp(4.0f));
        LockView r4 = new LockView(r15);
        this.lock = r4;
        this.address.addView(r4, LayoutHelper.createLinear(14, 16, 16, 0, 0, 6, 0));
        TextView r5 = IosgramViewerChrome.text(r15, 16.0f, IosFonts.medium(), IosgramViewerChrome.label());
        this.addressText = r5;
        r5.setEllipsize(TextUtils.TruncateAt.END);
        this.address.addView(this.addressText, LayoutHelper.createLinear(-2, -2, 16));
        EditText r6 = new EditText(r15);
        this.addressEdit = r6;
        r6.setBackground(null);
        this.addressEdit.setSingleLine(true);
        IosFonts.textViewSetTextSize(this.addressEdit, 1, 16.0f);
        IosFonts.textViewSetTypeface(this.addressEdit, IosFonts.regular());
        this.addressEdit.setTextColor(IosgramViewerChrome.label());
        this.addressEdit.setHintTextColor(IosgramViewerChrome.secondary());
        this.addressEdit.setHint(IosgramConfig.t("Поиск или адрес сайта", "Search or enter website name"));
        this.addressEdit.setInputType(17);
        this.addressEdit.setImeOptions(2);
        this.addressEdit.setSelectAllOnFocus(true);
        this.addressEdit.setPadding(0, 0, 0, 0);
        this.addressEdit.setVisibility(8);
        this.addressEdit.setOnEditorActionListener(new IosgramBrowser$$ExternalSyntheticLambda18(this));
        this.address.addView(this.addressEdit, LayoutHelper.createLinear(0, -2, 1.0f, 16));
        this.address.setOnClickListener(new IosgramBrowser$$ExternalSyntheticLambda19(this));
        this.topBar.addView(this.address, LayoutHelper.createLinear(0, 56, 1.0f, 16, 2, 0, 2, 0));
        IosgramViewerChrome.GlassButton r7 = new IosgramViewerChrome.GlassButton(r15, 5);
        this.reload = r7;
        r7.setContentDescription(IosgramConfig.t("Обновить", "Reload"));
        this.reload.setOnClickListener(new IosgramBrowser$$ExternalSyntheticLambda20(this));
        this.topBar.addView(this.reload, LayoutHelper.createLinear(52, 52, 16, 0, 0, 8, 0));
        TextView r16 = IosgramViewerChrome.text(r15, 17.0f, IosFonts.regular(), IosColors.accent());
        this.cancelEdit = r16;
        r16.setText(IosgramConfig.t("Отмена", "Cancel"));
        this.cancelEdit.setPadding(AndroidUtilities.dp(8.0f), 0, AndroidUtilities.dp(14.0f), 0);
        this.cancelEdit.setVisibility(8);
        this.cancelEdit.setOnClickListener(new IosgramBrowser$$ExternalSyntheticLambda21(this));
        this.topBar.addView(this.cancelEdit, LayoutHelper.createLinear(-2, 52, 16));
    }

    private /* synthetic */ void lambda$buildTop$3(View r1) {
        finishFragment();
    }

    private /* synthetic */ boolean lambda$buildTop$4(TextView r1, int r2, KeyEvent r3) {
        if (r2 == 2) goto L9;
        if (r3 != null) goto L6;
        return false;
    L6:
        if (r3.getKeyCode() == 66) goto L9;
        return false;
    L9:
        go(this.addressEdit.getText().toString());
        return true;
    }

    private /* synthetic */ void lambda$buildTop$5(View r1) {
        startEdit();
    }

    private /* synthetic */ void lambda$buildTop$6(View r1) {
        boolean r2 = this.loading;
        WebView r0 = this.webView;
        if (r2 == false) goto L6;
        r0.stopLoading();
        return;
    L6:
        r0.reload();
    }

    private /* synthetic */ void lambda$buildTop$7(View r1) {
        stopEdit();
    }

    private void buildBottom(Context r21) {
        FrameLayout r2 = new FrameLayout(r21);
        this.bottomBg = r2;
        r2.setBackgroundColor(IosgramViewerChrome.background());
        int r4 = 0;
        r2.setPadding(0, 0, 0, AndroidUtilities.navigationBarHeight);
        this.root.addView(r2, LayoutHelper.createFrame(-1, -2, 80));
        IosgramViewerChrome.GlassCapsule r3 = new IosgramViewerChrome.GlassCapsule(r21);
        r3.setOrientation(0);
        r3.setGravity(16);
        r3.setPadding(AndroidUtilities.dp(10.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(4.0f));
        IosgramViewerChrome.GlassButton r5 = new IosgramViewerChrome.GlassButton(r21, 2).plain();
        this.back = r5;
        r5.setContentDescription(IosgramConfig.t("Назад", "Back"));
        this.back.setOnClickListener(new IosgramBrowser$$ExternalSyntheticLambda8(this));
        IosgramViewerChrome.GlassButton r6 = new IosgramViewerChrome.GlassButton(r21, 3).plain();
        this.forward = r6;
        r6.setContentDescription(IosgramConfig.t("Вперёд", "Forward"));
        this.forward.setOnClickListener(new IosgramBrowser$$ExternalSyntheticLambda9(this));
        IosgramViewerChrome.GlassButton r7 = new IosgramViewerChrome.GlassButton(r21, 4).plain();
        r7.setContentDescription(IosgramConfig.t("Поделиться", "Share"));
        r7.setOnClickListener(new IosgramBrowser$$ExternalSyntheticLambda10(this));
        IosgramViewerChrome.GlassButton r9 = new IosgramViewerChrome.GlassButton(r21, 6).plain();
        r9.setContentDescription(IosgramConfig.t("Открыть в браузере", "Open in Browser"));
        r9.setOnClickListener(new IosgramBrowser$$ExternalSyntheticLambda11(this));
        IosgramViewerChrome.GlassButton r1 = new IosgramViewerChrome.GlassButton(r21, 1).plain();
        r1.setContentDescription(IosgramConfig.t("Ещё", "More"));
        r1.setOnClickListener(new IosgramBrowser$$ExternalSyntheticLambda12(this));
        View[] r12 = {this.back, this.forward, r7, r9, r1};
    L3:
        if (r4 >= 5) goto L5;
        r3.addView(r12[r4], LayoutHelper.createLinear(52, 48, 16, 4, 0, 4, 0));
        r4 = r4 + 1;
        goto L3
    L5:
        r2.addView(r3, LayoutHelper.createFrame(-2, 64.0f, 49, 0.0f, 0.0f, 0.0f, 0.0f));
    }

    private /* synthetic */ void lambda$buildBottom$8(View r1) {
        if (this.webView.canGoBack() == false) goto L6;
        this.webView.goBack();
        return;
    }

    private /* synthetic */ void lambda$buildBottom$9(View r1) {
        if (this.webView.canGoForward() == false) goto L6;
        this.webView.goForward();
        return;
    }

    private /* synthetic */ void lambda$buildBottom$10(View r1) {
        share();
    }

    private /* synthetic */ void lambda$buildBottom$11(View r1) {
        openExternal();
    }

    private /* synthetic */ void lambda$buildBottom$12(View r1) {
        showMenu(r1);
    }

    private void buildSearch(Context r18) {
        LinearLayout r2 = new LinearLayout(r18);
        this.searchBar = r2;
        r2.setOrientation(0);
        this.searchBar.setGravity(16);
        this.searchBar.setVisibility(8);
        this.searchBar.setBackgroundColor(IosgramViewerChrome.background());
        this.searchBar.setPadding(0, AndroidUtilities.statusBarHeight + AndroidUtilities.dp(2.0f), 0, AndroidUtilities.dp(2.0f));
        IosgramViewerChrome.GlassCapsule r3 = new IosgramViewerChrome.GlassCapsule(r18);
        r3.setOrientation(0);
        r3.setGravity(16);
        r3.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(4.0f));
        EditText r6 = new EditText(r18);
        this.searchField = r6;
        r6.setBackground(null);
        this.searchField.setSingleLine(true);
        IosFonts.textViewSetTextSize(this.searchField, 1, 17.0f);
        IosFonts.textViewSetTypeface(this.searchField, IosFonts.regular());
        this.searchField.setTextColor(IosgramViewerChrome.label());
        this.searchField.setHintTextColor(IosgramViewerChrome.secondary());
        this.searchField.setHint(IosgramConfig.t("Найти на странице", "Find on Page"));
        this.searchField.setImeOptions(3);
        this.searchField.setPadding(0, 0, 0, 0);
        this.searchField.addTextChangedListener(new AnonymousClass3(this));
        this.searchField.setOnEditorActionListener(new IosgramBrowser$$ExternalSyntheticLambda13(this));
        r3.addView(this.searchField, LayoutHelper.createLinear(0, -2, 1.0f, 16));
        TextView r4 = IosgramViewerChrome.text(r18, 14.0f, IosFonts.regular(), IosgramViewerChrome.secondary());
        this.searchCount = r4;
        r3.addView(r4, LayoutHelper.createLinear(-2, -2, 16, 6, 0, 2, 0));
        IosgramViewerChrome.GlassButton r5 = new IosgramViewerChrome.GlassButton(r18, 7).plain();
        r5.setOnClickListener(new IosgramBrowser$$ExternalSyntheticLambda14(this));
        r3.addView(r5, LayoutHelper.createLinear(40, 40, 16));
        IosgramViewerChrome.GlassButton r7 = new IosgramViewerChrome.GlassButton(r18, 8).plain();
        r7.setOnClickListener(new IosgramBrowser$$ExternalSyntheticLambda15(this));
        r3.addView(r7, LayoutHelper.createLinear(40, 40, 16));
        this.searchBar.addView(r3, LayoutHelper.createLinear(0, 56, 1.0f, 16, 8, 0, 0, 0));
        IosgramViewerChrome.GlassButton r8 = new IosgramViewerChrome.GlassButton(r18, 11);
        r8.setOnClickListener(new IosgramBrowser$$ExternalSyntheticLambda16(this));
        this.searchBar.addView(r8, LayoutHelper.createLinear(52, 52, 16, 2, 0, 8, 0));
        this.root.addView(this.searchBar, LayoutHelper.createFrame(-1, -2, 48));
    }

    private /* synthetic */ boolean lambda$buildSearch$13(TextView r1, int r2, KeyEvent r3) {
        this.webView.findNext(true);
        return true;
    }

    private /* synthetic */ void lambda$buildSearch$14(View r1) {
        this.webView.findNext(false);
    }

    private /* synthetic */ void lambda$buildSearch$15(View r1) {
        this.webView.findNext(true);
    }

    private /* synthetic */ void lambda$buildSearch$16(View r1) {
        closeSearch();
    }

    private void updateChrome(String r5) {
        WebView r0 = this.webView;
        if (r0 != null) goto L5;
        return;
    L5:
        if (this.addressText != null) goto L7;
        return;
    L7:
        if (r0.getUrl() == null) goto L9;
        r5 = this.webView.getUrl();
    L9:
        String r1 = "";
        int r2 = 0;
        Uri r3 = Uri.parse(r5);     // Catch: Throwable -> L30
        if (r3.getHost() == null) goto L33;
        r5 = r3.getHost();     // Catch: Throwable -> L30
    L33:
    L19:
        r1 = r5;
        goto L20
    L14:
        if (r5.startsWith("www.") == false) goto L16;
        r5 = r5.substring(4);     // Catch: Throwable -> L19
    L16:
        r1 = r5;
        boolean r6 = "https".equalsIgnoreCase(r3.getScheme());     // Catch: Throwable -> L30
    L21:
        this.addressText.setText(r1);
        LockView r4 = this.lock;
        if (r6 == true) goto L24;
        r2 = 8;
    L24:
        r4.setVisibility(r2);
        IosgramViewerChrome.GlassButton r7 = this.reload;
        if (this.loading == false) goto L27;
        int r8 = 10;
    L28:
        r7.setType(r8);
        this.back.setEnabled(this.webView.canGoBack());
        this.forward.setEnabled(this.webView.canGoForward());
        return;
    L27:
        r8 = 5;
    L20:
        r6 = false;
        goto L21
    }

    private void startEdit() {
        if (this.editing == false) goto L5;
        return;
    L5:
        this.editing = true;
        this.lock.setVisibility(8);
        this.addressText.setVisibility(8);
        this.addressEdit.setVisibility(0);
        this.addressEdit.setText(this.webView.getUrl());
        this.reload.setVisibility(8);
        this.cancelEdit.setVisibility(0);
        this.addressEdit.requestFocus();
        this.addressEdit.selectAll();
        AndroidUtilities.showKeyboard(this.addressEdit);
    }

    private void stopEdit() {
        this.editing = false;
        AndroidUtilities.hideKeyboard(this.addressEdit);
        this.addressEdit.clearFocus();
        this.addressEdit.setVisibility(8);
        this.addressText.setVisibility(0);
        this.reload.setVisibility(0);
        this.cancelEdit.setVisibility(8);
        updateChrome(this.webView.getUrl());
    }

    private void go(String r3) {
        if (r3 != null) goto L4;
        String r4 = "";
    L6:
        if (r4.isEmpty() == false) goto L9;
        return;
    L9:
        if (r4.matches("(?i)^[a-z][a-z0-9+.-]*://.*") == false) goto L11;
    L16:
        stopEdit();
        this.webView.loadUrl(r4);
        return;
    L11:
        if (r4.contains(" ") == false) goto L13;
    L15:
        r4 = "https://www.google.com/search?q=" + Uri.encode(r4);
        goto L16
    L13:
        if (r4.matches("^[^\\s/]+\\.[a-zA-Z]{2,}(/.*)?$") == false) goto L15;
        r4 = "https://" + r4;
        goto L16
    L4:
        r4 = r3.trim();
        goto L6
    }

    private boolean handle(Uri r5) {
        if (r5 != null) goto L6;
        return true;
    L6:
        if (r5.getScheme() != null) goto L8;
        String r1 = "";
    L10:
        if (r1.equals("http") == false) goto L12;
    L43:
        boolean[] r2 = new boolean[1];
        if (Browser.isInternalUri(r5, r2) == true) goto L46;
    L49:
        return false;
    L46:
        if (r2[0] == true) goto L49;
        Browser.openUrl(getParentActivity(), r5);
        return true;
    L12:
        if (r1.equals("https") == true) goto L43;
        if (r1.equals("about") == false) goto L16;
    L42:
        return false;
    L16:
        if (r1.equals("data") == true) goto L42;
        if (r1.equals("blob") == true) goto L42;
        if (r1.equals("javascript") == true) goto L42;
        if (r1.equals("tg") == false) goto L53;
        Browser.openUrl(getParentActivity(), r5);
        return true;
    L53:
    L39:
        th = move-exception;
        FileLog.e(th);
    L41:
        return true;
    L26:
        if (r1.equals("intent") == false) goto L37;
        Intent r6 = Intent.parseUri(r5.toString(), 1);     // Catch: Throwable -> L39
        r6.addCategory("android.intent.category.BROWSABLE");     // Catch: Throwable -> L39
        r6.setComponent(null);     // Catch: Throwable -> L39
        r6.setSelector(null);     // Catch: Throwable -> L39
        getParentActivity().startActivity(r6);     // Catch: Throwable -> L30
    L52:
    L30:
        String r7 = r6.getStringExtra("browser_fallback_url");     // Catch: Throwable -> L39
        if (TextUtils.isEmpty(r7) == true) goto L52;
        if (r7.startsWith("https://") == false) goto L35;
    L36:
        this.webView.loadUrl(r7);     // Catch: Throwable -> L39
        goto L52
    L35:
        if (r7.startsWith("http://") == false) goto L52;
    L37:
        getParentActivity().startActivity(new Intent("android.intent.action.VIEW", r5));     // Catch: Throwable -> L39
        goto L52
    L8:
        r1 = r5.getScheme().toLowerCase(Locale.ROOT);
        goto L10
    }

    private void download(final String r8, final String r9, String r10, final String r11, long r12) {
    L40:
        th = th;
        final IosgramBrowser r13 = this;
    L42:
        Throwable r7 = th;
    L43:
        FileLog.e(r7);
        r13.openExternal();
        return;
    L4:
        if (TextUtils.isEmpty(r8) == true) goto L29;
        final Uri r14 = Uri.parse(r8);     // Catch: Throwable -> L40
        String r15 = "";
        if (r14 != null) goto L45;
    L12:
        String r3 = "";
    L14:
        if ("http".equals(r3) == false) goto L16;
    L17:
        final String r16 = URLUtil.guessFileName(r8, r10, r11);     // Catch: Throwable -> L40
        if (r14.getHost() == null) goto L20;
        String r4 = r14.getHost();     // Catch: Throwable -> L25
    L22:
        if (r12 <= 0) goto L28;
        r15 = " (" + AndroidUtilities.formatFileSize(r12) + ")";     // Catch: Throwable -> L25
    L25:
        th = move-exception;
        r13 = this;
        r7 = th;
    L28:
        if (getParentActivity() == null) goto L52;
        AlertDialog.Builder r0 = new AlertDialog.Builder(getParentActivity());     // Catch: Throwable -> L40
        r0.setTitle(IosgramConfig.t("Загрузить файл?", "Download File?"));     // Catch: Throwable -> L40
        StringBuilder r1 = new StringBuilder();     // Catch: Throwable -> L40
        r1.append(IosgramConfig.t("Загрузить «", "Do you want to download “"));     // Catch: Throwable -> L40
        r1.append(r16);     // Catch: Throwable -> L40
        r1.append(IosgramConfig.t("»", "”"));     // Catch: Throwable -> L40
        r1.append(r15);     // Catch: Throwable -> L40
        String r2 = "?";
        if (TextUtils.isEmpty(r4) == true) goto L34;
        r2 = IosgramConfig.t(" с сайта ", " from ") + r4 + "?";     // Catch: Throwable -> L40
    L34:
        r1.append(r2);     // Catch: Throwable -> L40
        r0.setMessage(r1.toString());     // Catch: Throwable -> L40
        r13 = this;
        r0.setPositiveButton(IosgramConfig.t("Загрузить", "Download"), new IosgramBrowser$$ExternalSyntheticLambda22(r13, r14, r11, r8, r9, r16));     // Catch: Throwable -> L38
        r0.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);     // Catch: Throwable -> L38
        r13.showDialog(r0.create());     // Catch: Throwable -> L38
        return;
    L38:
        th = th;
        goto L42
    L52:
        return;
    L20:
        r4 = "";
        goto L22
    L16:
        if ("https".equals(r3) == true) goto L17;
        return;
    L45:
        if (r14.getScheme() == null) goto L12;
        r3 = r14.getScheme().toLowerCase(Locale.ROOT);     // Catch: Throwable -> L25
        goto L14
    }

    private /* synthetic */ void lambda$download$17(Uri r1, String r2, String r3, String r4, String r5, AlertDialog r6, int r7) {
        DownloadManager.Request r8 = new DownloadManager.Request(r1);     // Catch: Throwable -> L9
        r8.setMimeType(r2);     // Catch: Throwable -> L9
        String r9 = CookieManager.getInstance().getCookie(r3);     // Catch: Throwable -> L9
        if (r9 == null) goto L5;
        r8.addRequestHeader("cookie", r9);     // Catch: Throwable -> L9
    L5:
        if (r4 == null) goto L7;
        r8.addRequestHeader("User-Agent", r4);     // Catch: Throwable -> L9
    L7:
        r8.setTitle(r5);     // Catch: Throwable -> L9
        r8.setNotificationVisibility(1);     // Catch: Throwable -> L9
        r8.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, r5);     // Catch: Throwable -> L9
        ((DownloadManager) ApplicationLoader.applicationContext.getSystemService("download")).enqueue(r8);     // Catch: Throwable -> L9
        BulletinFactory.of(this).createSimpleBulletin(R$raw.ic_download, IosgramConfig.t("Загрузка: ", "Downloading: ") + r5).show();     // Catch: Throwable -> L9
        return;
    L9:
        th = move-exception;
        FileLog.e(th);
    }

    private void share() {
        String r0 = this.webView.getUrl();
        if (r0 != null) goto L13;
        return;
    L13:
        Intent r1 = new Intent("android.intent.action.SEND");     // Catch: Throwable -> L10
        r1.setType("text/plain");     // Catch: Throwable -> L10
        r1.putExtra("android.intent.extra.TEXT", r0);     // Catch: Throwable -> L10
        if (this.webView.getTitle() == null) goto L8;
        r1.putExtra("android.intent.extra.SUBJECT", this.webView.getTitle());     // Catch: Throwable -> L10
    L8:
        getParentActivity().startActivity(Intent.createChooser(r1, IosgramConfig.t("Поделиться", "Share")));     // Catch: Throwable -> L10
        return;
    L10:
        th = move-exception;
        FileLog.e(th);
    }

    private void openExternal() {
        String r0 = this.webView.getUrl();
        if (r0 != null) goto L10;
        return;
    L10:
        Intent r1 = new Intent("android.intent.action.VIEW", Uri.parse(r0));     // Catch: Throwable -> L7
        r1.addCategory("android.intent.category.BROWSABLE");     // Catch: Throwable -> L7
        getParentActivity().startActivity(Intent.createChooser(r1, IosgramConfig.t("Открыть в браузере", "Open in Browser")));     // Catch: Throwable -> L7
        return;
    L7:
        th = move-exception;
        FileLog.e(th);
    }

    private void showMenu(View r6) {
        ItemOptions r7 = ItemOptions.makeOptions(this, r6);
        r7.add(R$drawable.msg_copy, IosgramConfig.t("Скопировать ссылку", "Copy Link"), new IosgramBrowser$$ExternalSyntheticLambda23(this));
        r7.add(R$drawable.msg_search, IosgramConfig.t("Найти на странице", "Find on Page"), new IosgramBrowser$$ExternalSyntheticLambda24(this));
        int r0 = R$drawable.iosgram_menu_desktop;
        if (this.desktop == false) goto L5;
        String r1 = "Мобильная версия";
        String r2 = "Request Mobile Website";
    L6:
        r7.add(r0, IosgramConfig.t(r1, r2), new IosgramBrowser$$ExternalSyntheticLambda2(this));
        final boolean r3 = IosgramAdBlock.enabled();
        int r4 = IosgramAdBlock.sessionBlockedCount();
        StringBuilder r5 = new StringBuilder();
        if (r3 == false) goto L9;
        String r8 = "Блокировщик рекламы: Вкл";
        String r9 = "AdBlock: On";
    L10:
        r5.append(IosgramConfig.t(r8, r9));
        if (r4 <= 0) goto L13;
        String r10 = " (" + r4 + ")";
    L14:
        r5.append(r10);
        r7.add(R$drawable.msg_block, r5.toString(), new IosgramBrowser$$ExternalSyntheticLambda3(this, r3));
        r7.add(R$drawable.msg_openin, IosgramConfig.t("Открыть в браузере", "Open in Browser"), new IosgramBrowser$$ExternalSyntheticLambda4(this));
        if (LocaleController.isRTL == false) goto L17;
        int r11 = 3;
    L18:
        r7.setGravity(r11);
        r7.show();
        return;
    L17:
        r11 = 5;
        goto L18
    L13:
        r10 = "";
        goto L14
    L9:
        r8 = "Блокировщик рекламы: Выкл";
        r9 = "AdBlock: Off";
        goto L10
    L5:
        r1 = "Версия для ПК";
        r2 = "Request Desktop Website";
        goto L6
    }

    private /* synthetic */ void lambda$showMenu$18() {
        if (this.webView.getUrl() == null) goto L6;
        AndroidUtilities.addToClipboard(this.webView.getUrl());
        BulletinFactory.of(this).createCopyLinkBulletin().show();
        return;
    }

    private /* synthetic */ void lambda$showMenu$19() {
        this.desktop = !this.desktop;
        WebSettings r0 = this.webView.getSettings();
        if (this.desktop == false) goto L5;
        String r1 = "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_6) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15";
    L6:
        r0.setUserAgentString(r1);
        this.webView.reload();
        return;
    L5:
        r1 = null;
        goto L6
    }

    private /* synthetic */ void lambda$showMenu$20(boolean r1) {
        IosgramAdBlock.setEnabled(!r1);
        this.webView.reload();
    }

    private void openSearch() {
        this.searching = true;
        this.searchBar.setVisibility(0);
        this.searchField.requestFocus();
        AndroidUtilities.showKeyboard(this.searchField);
    }

    private void closeSearch() {
        this.searching = false;
        AndroidUtilities.hideKeyboard(this.searchField);
        this.searchField.setText("");
        this.webView.clearMatches();
        this.searchBar.setVisibility(8);
    }

    private void hideCustomView() {
        View r0 = this.customView;
        if (r0 == null) goto L8;
        this.root.removeView(r0);
        this.customView = null;
        WebChromeClient.CustomViewCallback r1 = this.customCallback;
        if (r1 == null) goto L9;
        r1.onCustomViewHidden();
        this.customCallback = null;
        return;
    L9:
        return;
    }

    public boolean onBackPressed(boolean r3) {
        if (this.customView == null) goto L8;
        if (r3 == false) goto L6;
        hideCustomView();
    L6:
        return false;
    L8:
        if (this.searching == false) goto L13;
        if (r3 == false) goto L11;
        closeSearch();
    L11:
        return false;
    L13:
        if (this.editing == false) goto L17;
        if (r3 == false) goto L16;
        stopEdit();
    L16:
        return false;
    L17:
        WebView r0 = this.webView;
        if (r0 == null) goto L25;
        if (r0.canGoBack() == false) goto L25;
        if (r3 == false) goto L23;
        this.webView.goBack();
    L23:
        return false;
    L25:
        return super.onBackPressed(r3);
    }

    public void onResume() {
        super.onResume();
        WebView r0 = this.webView;
        if (r0 == null) goto L6;
        r0.onResume();
        return;
    }

    public void onPause() {
        super.onPause();
        WebView r0 = this.webView;
        if (r0 == null) goto L8;
        r0.onPause();
    L8:
        CookieManager.getInstance().flush();     // Catch: Throwable -> L7
        return;
    }

    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        WebView r0 = this.webView;
        if (r0 == null) goto L10;
        r0.stopLoading();     // Catch: Throwable -> L7
        ((ViewGroup) this.webView.getParent()).removeView(this.webView);     // Catch: Throwable -> L7
        this.webView.destroy();     // Catch: Throwable -> L7
    L5:
        this.webView = null;
        return;
    }
}
