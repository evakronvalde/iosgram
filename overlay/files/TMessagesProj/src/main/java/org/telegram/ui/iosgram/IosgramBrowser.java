package org.telegram.ui.iosgram;

import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.ContextThemeWrapper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.GlassRim;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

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
    private LinearLayout errorOverlay;
    private TextView errorTitleView;
    private TextView errorDetailView;
    private String lastFailedUrl;
    private String upgradedFromHttpUrl;

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    public boolean isSwipeBackEnabled(MotionEvent motionEvent) {
        return false;
    }

    public static boolean open(String str) {
        BaseFragment lastFragment = LaunchActivity.getLastFragment();
        if (lastFragment == null || lastFragment.getParentActivity() == null || TextUtils.isEmpty(str)) {
            return false;
        }
        return lastFragment.presentFragment(new IosgramBrowser(str));
    }

    public IosgramBrowser(String str) {
        this.startUrl = str;
    }

    public boolean isLightStatusBar() {
        return !IosgramViewerChrome.dark();
    }

    public View createView(Context context) {
        this.actionBar.setAddToContainer(false);
        FrameLayout frameLayout = new FrameLayout(context);
        this.root = frameLayout;
        frameLayout.setBackgroundColor(IosgramViewerChrome.background());
        this.fragmentView = this.root;
        boolean zIsCurrentThemeDark = Theme.isCurrentThemeDark();
        this.webView = new WebView(zIsCurrentThemeDark ? new ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault) : context);
        try {
            if (WebViewFeature.isFeatureSupported("ALGORITHMIC_DARKENING")) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(this.webView.getSettings(), zIsCurrentThemeDark);
            } else if (zIsCurrentThemeDark && WebViewFeature.isFeatureSupported("FORCE_DARK")) {
                WebSettingsCompat.setForceDark(this.webView.getSettings(), 2);
            }
        } catch (Throwable unused) {
        }
        WebSettings settings = this.webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(2);
        settings.setAllowFileAccess(false);
        try {
            CookieManager.getInstance().setAcceptCookie(true);
            CookieManager.getInstance().setAcceptThirdPartyCookies(this.webView, true);
        } catch (Throwable unused2) {
        }
        this.webView.setWebViewClient(new WebViewClient() { // from class: org.telegram.ui.iosgram.IosgramBrowser.1
            @Override // android.webkit.WebViewClient
            public WebResourceResponse shouldInterceptRequest(WebView webView, WebResourceRequest webResourceRequest) {
                WebResourceResponse webResourceResponseIntercept = IosgramAdBlock.intercept(webResourceRequest);
                return webResourceResponseIntercept != null ? webResourceResponseIntercept : super.shouldInterceptRequest(webView, webResourceRequest);
            }

            @Override // android.webkit.WebViewClient
            public boolean shouldOverrideUrlLoading(WebView webView, WebResourceRequest webResourceRequest) {
                if (IosgramAdBlock.shouldBlockPopupOrSubresource(webResourceRequest.getUrl(), webResourceRequest.isForMainFrame())) {
                    return true;
                }
                if (webResourceRequest.isForMainFrame()) {
                    return IosgramBrowser.this.handle(webResourceRequest.getUrl());
                }
                return false;
            }

            @Override // android.webkit.WebViewClient
            public boolean shouldOverrideUrlLoading(WebView webView, String str) {
                return IosgramBrowser.this.handle(Uri.parse(str));
            }

            @Override // android.webkit.WebViewClient
            public void onPageStarted(WebView webView, String str, Bitmap bitmap) {
                IosgramBrowser.this.loading = true;
                IosgramBrowser.this.hideIosErrorPage();
                IosgramBrowser.this.updateChrome(str);
            }

            @Override // android.webkit.WebViewClient
            public void onPageFinished(WebView webView, String str) {
                IosgramBrowser.this.loading = false;
                if (str != null && IosgramBrowser.this.upgradedFromHttpUrl != null && str.startsWith("https://")) {
                    IosgramBrowser.this.upgradedFromHttpUrl = null;
                }
                IosgramAdBlock.applyCosmeticRules(webView);
                IosgramBrowser.this.updateChrome(str);
            }

            @Override // android.webkit.WebViewClient
            public void onReceivedError(WebView webView, WebResourceRequest request, android.webkit.WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    final String failed = request.getUrl() != null ? request.getUrl().toString() : "";
                    final CharSequence desc = (android.os.Build.VERSION.SDK_INT >= 23 && error != null) ? error.getDescription() : null;
                    final int code = (android.os.Build.VERSION.SDK_INT >= 23 && error != null) ? error.getErrorCode() : -1;
                    if (IosgramBrowser.this.tryFallbackToHttp(failed)) {
                        return;
                    }
                    IosgramBrowser.this.showIosErrorPage(failed, code, desc != null ? desc.toString() : "");
                }
            }

            @Override // android.webkit.WebViewClient
            @SuppressWarnings("deprecation")
            public void onReceivedError(WebView webView, int errorCode, String description, String failingUrl) {
                if (android.os.Build.VERSION.SDK_INT >= 23) return;
                if (IosgramBrowser.this.tryFallbackToHttp(failingUrl)) {
                    return;
                }
                IosgramBrowser.this.showIosErrorPage(failingUrl, errorCode, description != null ? description : "");
            }

            @Override // android.webkit.WebViewClient
            public void doUpdateVisitedHistory(WebView webView, String str, boolean z) {
                IosgramBrowser.this.updateChrome(str);
            }
        });
        this.webView.setWebChromeClient(new WebChromeClient() { // from class: org.telegram.ui.iosgram.IosgramBrowser.2
            @Override // android.webkit.WebChromeClient
            public void onProgressChanged(WebView webView, int i) {
                if (IosgramBrowser.this.address != null) {
                    IosgramBrowser.this.address.setProgress(i >= 100 ? -1.0f : i / 100.0f);
                }
            }

            @Override // android.webkit.WebChromeClient
            public void onShowCustomView(View view, WebChromeClient.CustomViewCallback customViewCallback) {
                if (IosgramBrowser.this.customView != null) {
                    customViewCallback.onCustomViewHidden();
                    return;
                }
                IosgramBrowser.this.customView = view;
                IosgramBrowser.this.customCallback = customViewCallback;
                view.setBackgroundColor(-16777216);
                IosgramBrowser.this.root.addView(view, LayoutHelper.createFrame(-1, -1.0f));
            }

            @Override // android.webkit.WebChromeClient
            public void onHideCustomView() {
                IosgramBrowser.this.hideCustomView();
            }
        });
        this.webView.setDownloadListener(new DownloadListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda5
            @Override // android.webkit.DownloadListener
            public final void onDownloadStart(String str, String str2, String str3, String str4, long j) {
                IosgramBrowser.this.lambda_createView_0(str, str2, str3, str4, j);
            }
        });
        this.webView.setFindListener(new WebView.FindListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda6
            @Override // android.webkit.WebView.FindListener
            public final void onFindResultReceived(int i, int i2, boolean z) {
                IosgramBrowser.this.lambda_createView_1(i, i2, z);
            }
        });
        this.root.addView(this.webView, LayoutHelper.createFrame(-1, -1.0f));
        final FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) this.webView.getLayoutParams();
        layoutParams.topMargin = AndroidUtilities.statusBarHeight + AndroidUtilities.dp(60.0f);
        layoutParams.bottomMargin = AndroidUtilities.dp(64.0f) + AndroidUtilities.navigationBarHeight;
        buildTop(context);
        buildBottom(context);
        buildSearch(context);
        this.root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda7
            @Override // android.view.View.OnApplyWindowInsetsListener
            public final WindowInsets onApplyWindowInsets(View view, WindowInsets windowInsets) {
                return IosgramBrowser.this.lambda_createView_2(layoutParams, view, windowInsets);
            }
        });
        String initialUrl = this.startUrl;
        if (initialUrl != null && initialUrl.startsWith("http://")) {
            this.upgradedFromHttpUrl = initialUrl;
            initialUrl = "https://" + initialUrl.substring(7);
        }
        this.webView.loadUrl(initialUrl);
        updateChrome(initialUrl);
        return this.root;
    }

    private boolean tryFallbackToHttp(String failedUrl) {
        if (this.upgradedFromHttpUrl != null && failedUrl != null && failedUrl.startsWith("https://")) {
            final String origHttp = this.upgradedFromHttpUrl;
            this.upgradedFromHttpUrl = null;
            if (this.webView != null) {
                this.webView.post(() -> {
                    if (this.webView != null) {
                        this.webView.loadUrl(origHttp);
                        updateChrome(origHttp);
                    }
                });
                return true;
            }
        }
        return false;
    }

    private void hideIosErrorPage() {
        if (this.errorOverlay != null) {
            this.errorOverlay.setVisibility(View.GONE);
        }
    }

    private void showIosErrorPage(String url, int errorCode, String description) {
        final Context ctx = this.root != null ? this.root.getContext() : null;
        if (ctx == null) return;
        this.loading = false;
        this.lastFailedUrl = !TextUtils.isEmpty(url) ? url : this.startUrl;
        // Hide stock Android green-robot WebView error HTML immediately
        if (this.webView != null) {
            try {
                final boolean d = Theme.isCurrentThemeDark();
                this.webView.loadDataWithBaseURL(null,
                    "<html><body style='margin:0;background:" + (d ? "#000" : "#F2F2F7") + "'></body></html>",
                    "text/html", "UTF-8", null);
            } catch (Throwable ignore) {
            }
        }
        final boolean dark = Theme.isCurrentThemeDark();
        if (this.errorOverlay == null) {
            this.errorOverlay = new LinearLayout(ctx);
            this.errorOverlay.setOrientation(LinearLayout.VERTICAL);
            this.errorOverlay.setGravity(android.view.Gravity.CENTER);
            this.errorOverlay.setPadding(AndroidUtilities.dp(32f), AndroidUtilities.dp(24f), AndroidUtilities.dp(32f), AndroidUtilities.dp(24f));
            this.errorOverlay.setBackgroundColor(dark ? 0xFF000000 : 0xFFF2F2F7);

            final ImageView icon = new ImageView(ctx);
            icon.setImageResource(R.drawable.msg_link);
            icon.setColorFilter(new android.graphics.PorterDuffColorFilter(dark ? 0xFF636366 : 0xFF8E8E93, android.graphics.PorterDuff.Mode.SRC_IN));
            final FrameLayout badge = new FrameLayout(ctx);
            final android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            bg.setColor(dark ? 0xFF1C1C1E : 0xFFE5E5EA);
            badge.setBackground(bg);
            badge.addView(icon, LayoutHelper.createFrame(32, 32, android.view.Gravity.CENTER));
            this.errorOverlay.addView(badge, LayoutHelper.createLinear(68, 68, 0, 0, 0, 18));

            this.errorTitleView = new TextView(ctx);
            this.errorTitleView.setTypeface(IosFonts.semibold());
            this.errorTitleView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 19f);
            this.errorTitleView.setTextColor(dark ? 0xFFFFFFFF : 0xFF000000);
            this.errorTitleView.setGravity(android.view.Gravity.CENTER);
            this.errorOverlay.addView(this.errorTitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

            this.errorDetailView = new TextView(ctx);
            this.errorDetailView.setTypeface(IosFonts.regular());
            this.errorDetailView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14.5f);
            this.errorDetailView.setTextColor(dark ? 0xFF8E8E93 : 0xFF6E6E73);
            this.errorDetailView.setGravity(android.view.Gravity.CENTER);
            this.errorDetailView.setLineSpacing(AndroidUtilities.dp(3f), 1f);
            this.errorOverlay.addView(this.errorDetailView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 22, 0));

            final LinearLayout btnRow = new LinearLayout(ctx);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            btnRow.setGravity(android.view.Gravity.CENTER);

            final TextView retryBtn = new TextView(ctx);
            retryBtn.setTypeface(IosFonts.semibold());
            retryBtn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15f);
            retryBtn.setTextColor(0xFFFFFFFF);
            retryBtn.setGravity(android.view.Gravity.CENTER);
            retryBtn.setPadding(AndroidUtilities.dp(22f), AndroidUtilities.dp(11f), AndroidUtilities.dp(22f), AndroidUtilities.dp(11f));
            retryBtn.setText(IosgramConfig.t("Повторить", "Try Again"));
            final android.graphics.drawable.GradientDrawable retryBg = new android.graphics.drawable.GradientDrawable();
            retryBg.setCornerRadius(AndroidUtilities.dp(20f));
            retryBg.setColor(IosColors.accent());
            retryBtn.setBackground(retryBg);
            retryBtn.setOnClickListener(v -> {
                hideIosErrorPage();
                if (this.webView != null && !TextUtils.isEmpty(this.lastFailedUrl)) {
                    this.webView.loadUrl(this.lastFailedUrl);
                }
            });
            btnRow.addView(retryBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 10, 0));

            final TextView extBtn = new TextView(ctx);
            extBtn.setTypeface(IosFonts.medium());
            extBtn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15f);
            extBtn.setTextColor(dark ? 0xFFFFFFFF : 0xFF000000);
            extBtn.setGravity(android.view.Gravity.CENTER);
            extBtn.setPadding(AndroidUtilities.dp(18f), AndroidUtilities.dp(11f), AndroidUtilities.dp(18f), AndroidUtilities.dp(11f));
            extBtn.setText(IosgramConfig.t("В браузере", "Open in Browser"));
            final android.graphics.drawable.GradientDrawable extBg = new android.graphics.drawable.GradientDrawable();
            extBg.setCornerRadius(AndroidUtilities.dp(20f));
            extBg.setColor(dark ? 0xFF2C2C2E : 0xFFE5E5EA);
            extBtn.setBackground(extBg);
            extBtn.setOnClickListener(v -> openExternal());
            btnRow.addView(extBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            this.errorOverlay.addView(btnRow, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 22, 0, 0));
            final FrameLayout.LayoutParams elp = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT);
            elp.topMargin = AndroidUtilities.statusBarHeight + AndroidUtilities.dp(60f);
            elp.bottomMargin = AndroidUtilities.dp(64f) + AndroidUtilities.navigationBarHeight;
            this.root.addView(this.errorOverlay, elp);
            if (this.topBg != null) this.topBg.bringToFront();
            if (this.topBar != null) this.topBar.bringToFront();
            if (this.bottomBg != null) this.bottomBg.bringToFront();
        }
        String host = "";
        try {
            final String h = Uri.parse(this.lastFailedUrl).getHost();
            if (!TextUtils.isEmpty(h)) host = h;
        } catch (Throwable ignore) {
        }
        final String dLow = description != null ? description.toLowerCase(java.util.Locale.ROOT) : "";
        final String reason;
        if (dLow.contains("internet_disconnected") || dLow.contains("network_changed")) {
            reason = IosgramConfig.t("Нет подключения к интернету. Проверьте сеть и попробуйте снова.", "You are not connected to the Internet. Check your connection and try again.");
        } else if (dLow.contains("name_not_resolved")) {
            reason = IosgramConfig.t("Не удалось найти сервер «" + host + "».", "The server «" + host + "» could not be found.");
        } else if (dLow.contains("timed_out")) {
            reason = IosgramConfig.t("Сервер «" + host + "» перестал отвечать.", "The server «" + host + "» stopped responding.");
        } else if (dLow.contains("connection_reset") || dLow.contains("connection_refused") || dLow.contains("connection_closed")) {
            reason = IosgramConfig.t("Соединение с «" + host + "» было сброшено. Возможно, сайт ограничен в вашей сети.", "The connection to «" + host + "» was reset. The site may be restricted on your network.");
        } else if (dLow.contains("cleartext")) {
            reason = IosgramConfig.t("Сайт «" + host + "» использует незащищённый протокол HTTP.", "The site «" + host + "» uses an unencrypted HTTP connection.");
        } else if (!TextUtils.isEmpty(description)) {
            reason = IosgramConfig.t("Не удалось загрузить «" + host + "».\n" + description, "Could not load «" + host + "».\n" + description);
        } else {
            reason = IosgramConfig.t("Не удалось открыть «" + host + "».", "Could not open «" + host + "».");
        }
        this.errorTitleView.setText(IosgramConfig.t("Не удаётся открыть страницу", "Cannot Open Page"));
        this.errorDetailView.setText(reason);
        this.errorOverlay.setVisibility(View.VISIBLE);
    }

        public void lambda_createView_1(int i, int i2, boolean z) {
        if (this.searchCount == null) {
            return;
        }
        if (this.searchField.getText().length() == 0) {
            this.searchCount.setText("");
            return;
        }
        TextView textView = this.searchCount;
        if (i2 == 0) {
            textView.setText(z ? IosgramConfig.t("нет", "none") : "");
            return;
        }
        textView.setText((i + 1) + IosgramConfig.t(" из ", " of ") + i2);
    }

        public WindowInsets lambda_createView_2(FrameLayout.LayoutParams layoutParams, View view, WindowInsets windowInsets) {
        int systemWindowInsetTop;
        int systemWindowInsetBottom;
        int systemWindowInsetLeft;
        int systemWindowInsetRight;
        if (Build.VERSION.SDK_INT >= 30) {
            Insets insetsM = windowInsets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            systemWindowInsetTop = insetsM.top;
            systemWindowInsetBottom = insetsM.bottom;
            systemWindowInsetLeft = insetsM.left;
            systemWindowInsetRight = insetsM.right;
        } else {
            systemWindowInsetTop = windowInsets.getSystemWindowInsetTop();
            systemWindowInsetBottom = windowInsets.getSystemWindowInsetBottom();
            systemWindowInsetLeft = windowInsets.getSystemWindowInsetLeft();
            systemWindowInsetRight = windowInsets.getSystemWindowInsetRight();
        }
        layoutParams.topMargin = AndroidUtilities.dp(60.0f) + systemWindowInsetTop;
        layoutParams.bottomMargin = AndroidUtilities.dp(64.0f) + systemWindowInsetBottom;
        layoutParams.leftMargin = systemWindowInsetLeft;
        layoutParams.rightMargin = systemWindowInsetRight;
        this.webView.setLayoutParams(layoutParams);
        FrameLayout frameLayout = this.topBg;
        if (frameLayout != null) {
            frameLayout.setPadding(systemWindowInsetLeft, AndroidUtilities.dp(2.0f) + systemWindowInsetTop, systemWindowInsetRight, AndroidUtilities.dp(2.0f));
        }
        FrameLayout frameLayout2 = this.bottomBg;
        if (frameLayout2 != null) {
            frameLayout2.setPadding(systemWindowInsetLeft, 0, systemWindowInsetRight, systemWindowInsetBottom);
        }
        LinearLayout linearLayout = this.searchBar;
        if (linearLayout != null) {
            linearLayout.setPadding(systemWindowInsetLeft, systemWindowInsetTop + AndroidUtilities.dp(2.0f), systemWindowInsetRight, AndroidUtilities.dp(2.0f));
        }
        return windowInsets;
    }

    private void buildTop(Context context) {
        FrameLayout frameLayout = new FrameLayout(context);
        this.topBg = frameLayout;
        frameLayout.setBackgroundColor(IosgramViewerChrome.background());
        this.root.addView(frameLayout, LayoutHelper.createFrame(-1, -2, 48));
        frameLayout.setPadding(0, AndroidUtilities.statusBarHeight + AndroidUtilities.dp(2.0f), 0, AndroidUtilities.dp(2.0f));
        LinearLayout linearLayout = new LinearLayout(context);
        this.topBar = linearLayout;
        linearLayout.setOrientation(0);
        this.topBar.setGravity(16);
        frameLayout.addView(this.topBar, LayoutHelper.createFrame(-1, 56.0f));
        IosgramViewerChrome.GlassButton glassButton = new IosgramViewerChrome.GlassButton(context, 0);
        glassButton.setContentDescription(IosgramConfig.t("Закрыть", "Close"));
        glassButton.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda17
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramBrowser.this.lambda_buildTop_3(view);
            }
        });
        this.topBar.addView(glassButton, LayoutHelper.createLinear(52, 52, 16, 8, 0, 0, 0));
        IosgramViewerChrome.GlassCapsule glassCapsule = new IosgramViewerChrome.GlassCapsule(context);
        this.address = glassCapsule;
        glassCapsule.setOrientation(0);
        this.address.setGravity(17);
        this.address.setPadding(AndroidUtilities.dp(18.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(18.0f), AndroidUtilities.dp(4.0f));
        LockView lockView = new LockView(context);
        this.lock = lockView;
        this.address.addView(lockView, LayoutHelper.createLinear(14, 16, 16, 0, 0, 6, 0));
        TextView textViewText = IosgramViewerChrome.text(context, 16.0f, IosFonts.medium(), IosgramViewerChrome.label());
        this.addressText = textViewText;
        textViewText.setEllipsize(TextUtils.TruncateAt.END);
        this.address.addView(this.addressText, LayoutHelper.createLinear(-2, -2, 16));
        EditText editText = new EditText(context);
        this.addressEdit = editText;
        editText.setBackground(null);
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
        this.addressEdit.setOnEditorActionListener(new TextView.OnEditorActionListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda18
            @Override // android.widget.TextView.OnEditorActionListener
            public final boolean onEditorAction(TextView textView, int i, KeyEvent keyEvent) {
                return IosgramBrowser.this.lambda_buildTop_4(textView, i, keyEvent);
            }
        });
        this.address.addView(this.addressEdit, LayoutHelper.createLinear(0, -2, 1.0f, 16));
        this.address.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda19
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramBrowser.this.lambda_buildTop_5(view);
            }
        });
        this.topBar.addView(this.address, LayoutHelper.createLinear(0, 56, 1.0f, 16, 2, 0, 2, 0));
        IosgramViewerChrome.GlassButton glassButton2 = new IosgramViewerChrome.GlassButton(context, 5);
        this.reload = glassButton2;
        glassButton2.setContentDescription(IosgramConfig.t("Обновить", "Reload"));
        this.reload.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda20
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramBrowser.this.lambda_buildTop_6(view);
            }
        });
        this.topBar.addView(this.reload, LayoutHelper.createLinear(52, 52, 16, 0, 0, 8, 0));
        TextView textViewText2 = IosgramViewerChrome.text(context, 17.0f, IosFonts.regular(), IosColors.accent());
        this.cancelEdit = textViewText2;
        textViewText2.setText(IosgramConfig.t("Отмена", "Cancel"));
        this.cancelEdit.setPadding(AndroidUtilities.dp(8.0f), 0, AndroidUtilities.dp(14.0f), 0);
        this.cancelEdit.setVisibility(8);
        this.cancelEdit.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda21
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramBrowser.this.lambda_buildTop_7(view);
            }
        });
        this.topBar.addView(this.cancelEdit, LayoutHelper.createLinear(-2, 52, 16));
    }

        public void lambda_buildTop_3(View view) {
        finishFragment();
    }

        public boolean lambda_buildTop_4(TextView textView, int i, KeyEvent keyEvent) {
        if (i != 2 && (keyEvent == null || keyEvent.getKeyCode() != 66)) {
            return false;
        }
        go(this.addressEdit.getText().toString());
        return true;
    }

        public void lambda_buildTop_5(View view) {
        startEdit();
    }

        public void lambda_buildTop_6(View view) {
        boolean z = this.loading;
        WebView webView = this.webView;
        if (z) {
            webView.stopLoading();
        } else {
            webView.reload();
        }
    }

        public void lambda_buildTop_7(View view) {
        stopEdit();
    }

    private void buildBottom(Context context) {
        FrameLayout frameLayout = new FrameLayout(context);
        this.bottomBg = frameLayout;
        frameLayout.setBackgroundColor(IosgramViewerChrome.background());
        frameLayout.setPadding(0, 0, 0, AndroidUtilities.navigationBarHeight);
        this.root.addView(frameLayout, LayoutHelper.createFrame(-1, -2, 80));
        IosgramViewerChrome.GlassCapsule glassCapsule = new IosgramViewerChrome.GlassCapsule(context);
        glassCapsule.setOrientation(0);
        glassCapsule.setGravity(16);
        glassCapsule.setPadding(AndroidUtilities.dp(10.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(4.0f));
        IosgramViewerChrome.GlassButton glassButtonPlain = new IosgramViewerChrome.GlassButton(context, 2).plain();
        this.back = glassButtonPlain;
        glassButtonPlain.setContentDescription(IosgramConfig.t("Назад", "Back"));
        this.back.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda8
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramBrowser.this.lambda_buildBottom_8(view);
            }
        });
        IosgramViewerChrome.GlassButton glassButtonPlain2 = new IosgramViewerChrome.GlassButton(context, 3).plain();
        this.forward = glassButtonPlain2;
        glassButtonPlain2.setContentDescription(IosgramConfig.t("Вперёд", "Forward"));
        this.forward.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda9
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramBrowser.this.lambda_buildBottom_9(view);
            }
        });
        IosgramViewerChrome.GlassButton glassButtonPlain3 = new IosgramViewerChrome.GlassButton(context, 4).plain();
        glassButtonPlain3.setContentDescription(IosgramConfig.t("Поделиться", "Share"));
        glassButtonPlain3.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda10
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramBrowser.this.lambda_buildBottom_10(view);
            }
        });
        IosgramViewerChrome.GlassButton glassButtonPlain4 = new IosgramViewerChrome.GlassButton(context, 6).plain();
        glassButtonPlain4.setContentDescription(IosgramConfig.t("Открыть в браузере", "Open in Browser"));
        glassButtonPlain4.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda11
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramBrowser.this.lambda_buildBottom_11(view);
            }
        });
        IosgramViewerChrome.GlassButton glassButtonPlain5 = new IosgramViewerChrome.GlassButton(context, 1).plain();
        glassButtonPlain5.setContentDescription(IosgramConfig.t("Ещё", "More"));
        glassButtonPlain5.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda12
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramBrowser.this.lambda_buildBottom_12(view);
            }
        });
        View[] viewArr = {this.back, this.forward, glassButtonPlain3, glassButtonPlain4, glassButtonPlain5};
        for (int i = 0; i < 5; i++) {
            glassCapsule.addView(viewArr[i], LayoutHelper.createLinear(52, 48, 16, 4, 0, 4, 0));
        }
        frameLayout.addView(glassCapsule, LayoutHelper.createFrame(-2, 64.0f, 49, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP, GlassRim.LIGHT_TOP));
    }

        public void lambda_buildBottom_8(View view) {
        if (this.webView.canGoBack()) {
            this.webView.goBack();
        }
    }

        public void lambda_buildBottom_9(View view) {
        if (this.webView.canGoForward()) {
            this.webView.goForward();
        }
    }

        public void lambda_buildBottom_10(View view) {
        share();
    }

        public void lambda_buildBottom_11(View view) {
        openExternal();
    }

    private void buildSearch(Context context) {
        LinearLayout linearLayout = new LinearLayout(context);
        this.searchBar = linearLayout;
        linearLayout.setOrientation(0);
        this.searchBar.setGravity(16);
        this.searchBar.setVisibility(8);
        this.searchBar.setBackgroundColor(IosgramViewerChrome.background());
        this.searchBar.setPadding(0, AndroidUtilities.statusBarHeight + AndroidUtilities.dp(2.0f), 0, AndroidUtilities.dp(2.0f));
        IosgramViewerChrome.GlassCapsule glassCapsule = new IosgramViewerChrome.GlassCapsule(context);
        glassCapsule.setOrientation(0);
        glassCapsule.setGravity(16);
        glassCapsule.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(4.0f));
        EditText editText = new EditText(context);
        this.searchField = editText;
        editText.setBackground(null);
        this.searchField.setSingleLine(true);
        IosFonts.textViewSetTextSize(this.searchField, 1, 17.0f);
        IosFonts.textViewSetTypeface(this.searchField, IosFonts.regular());
        this.searchField.setTextColor(IosgramViewerChrome.label());
        this.searchField.setHintTextColor(IosgramViewerChrome.secondary());
        this.searchField.setHint(IosgramConfig.t("Найти на странице", "Find on Page"));
        this.searchField.setImeOptions(3);
        this.searchField.setPadding(0, 0, 0, 0);
        this.searchField.addTextChangedListener(new TextWatcher() { // from class: org.telegram.ui.iosgram.IosgramBrowser.3
            @Override // android.text.TextWatcher
            public void beforeTextChanged(CharSequence charSequence, int i, int i2, int i3) {
            }

            @Override // android.text.TextWatcher
            public void onTextChanged(CharSequence charSequence, int i, int i2, int i3) {
            }

            @Override // android.text.TextWatcher
            public void afterTextChanged(Editable editable) {
                IosgramBrowser.this.webView.findAllAsync(editable.toString());
                if (editable.length() == 0) {
                    IosgramBrowser.this.searchCount.setText("");
                }
            }
        });
        this.searchField.setOnEditorActionListener(new TextView.OnEditorActionListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda13
            @Override // android.widget.TextView.OnEditorActionListener
            public final boolean onEditorAction(TextView textView, int i, KeyEvent keyEvent) {
                return IosgramBrowser.this.lambda_buildSearch_13(textView, i, keyEvent);
            }
        });
        glassCapsule.addView(this.searchField, LayoutHelper.createLinear(0, -2, 1.0f, 16));
        TextView textViewText = IosgramViewerChrome.text(context, 14.0f, IosFonts.regular(), IosgramViewerChrome.secondary());
        this.searchCount = textViewText;
        glassCapsule.addView(textViewText, LayoutHelper.createLinear(-2, -2, 16, 6, 0, 2, 0));
        IosgramViewerChrome.GlassButton glassButtonPlain = new IosgramViewerChrome.GlassButton(context, 7).plain();
        glassButtonPlain.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda14
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramBrowser.this.lambda_buildSearch_14(view);
            }
        });
        glassCapsule.addView(glassButtonPlain, LayoutHelper.createLinear(40, 40, 16));
        IosgramViewerChrome.GlassButton glassButtonPlain2 = new IosgramViewerChrome.GlassButton(context, 8).plain();
        glassButtonPlain2.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda15
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramBrowser.this.lambda_buildSearch_15(view);
            }
        });
        glassCapsule.addView(glassButtonPlain2, LayoutHelper.createLinear(40, 40, 16));
        this.searchBar.addView(glassCapsule, LayoutHelper.createLinear(0, 56, 1.0f, 16, 8, 0, 0, 0));
        IosgramViewerChrome.GlassButton glassButton = new IosgramViewerChrome.GlassButton(context, 11);
        glassButton.setOnClickListener(new View.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda16
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                IosgramBrowser.this.lambda_buildSearch_16(view);
            }
        });
        this.searchBar.addView(glassButton, LayoutHelper.createLinear(52, 52, 16, 2, 0, 8, 0));
        this.root.addView(this.searchBar, LayoutHelper.createFrame(-1, -2, 48));
    }

        public boolean lambda_buildSearch_13(TextView textView, int i, KeyEvent keyEvent) {
        this.webView.findNext(true);
        return true;
    }

        public void lambda_buildSearch_14(View view) {
        this.webView.findNext(false);
    }

        public void lambda_buildSearch_15(View view) {
        this.webView.findNext(true);
    }

        public void lambda_buildSearch_16(View view) {
        closeSearch();
    }

        public void updateChrome(String str) {
        boolean zEqualsIgnoreCase;
        WebView webView = this.webView;
        if (webView == null || this.addressText == null) {
            return;
        }
        if (webView.getUrl() != null) {
            str = this.webView.getUrl();
        }
        String str2 = "";
        try {
            Uri uri = Uri.parse(str);
            if (uri.getHost() != null) {
                str = uri.getHost();
            }
            try {
                if (str.startsWith("www.")) {
                    str = str.substring(4);
                }
                str2 = str;
                zEqualsIgnoreCase = "https".equalsIgnoreCase(uri.getScheme());
            } catch (Throwable unused) {
                str2 = str;
                zEqualsIgnoreCase = false;
            }
        } catch (Throwable unused2) {
            zEqualsIgnoreCase = false;
        }
        this.addressText.setText(str2);
        this.lock.setVisibility(zEqualsIgnoreCase ? 0 : 8);
        this.reload.setType(this.loading ? 10 : 5);
        this.back.setEnabled(this.webView.canGoBack());
        this.forward.setEnabled(this.webView.canGoForward());
    }

    private void startEdit() {
        if (this.editing) {
            return;
        }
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

    private void go(String str) {
        String strTrim = str == null ? "" : str.trim();
        if (strTrim.isEmpty()) {
            return;
        }
        if (!strTrim.matches("(?i)^[a-z][a-z0-9+.-]*://.*")) {
            if (strTrim.contains(" ") || !strTrim.matches("^[^\\s/]+\\.[a-zA-Z]{2,}(/.*)?$")) {
                strTrim = "https://www.google.com/search?q=" + Uri.encode(strTrim);
            } else {
                strTrim = "https://" + strTrim;
            }
        }
        stopEdit();
        this.webView.loadUrl(strTrim);
    }

        public boolean handle(Uri uri) {
        if (uri == null) {
            return true;
        }
        String lowerCase = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (lowerCase.equals("http") || lowerCase.equals("https")) {
            boolean[] zArr = new boolean[1];
            if (!Browser.isInternalUri(uri, zArr) || zArr[0]) {
                return false;
            }
            Browser.openUrl(getParentActivity(), uri);
            return true;
        }
        if (lowerCase.equals("about") || lowerCase.equals(IosgramChatMenu.S_DATA) || lowerCase.equals("blob") || lowerCase.equals("javascript")) {
            return false;
        }
        if (lowerCase.equals("tg")) {
            Browser.openUrl(getParentActivity(), uri);
            return true;
        }
        try {
            if (lowerCase.equals("intent")) {
                Intent uri2 = Intent.parseUri(uri.toString(), 1);
                uri2.addCategory("android.intent.category.BROWSABLE");
                uri2.setComponent(null);
                uri2.setSelector(null);
                try {
                    getParentActivity().startActivity(uri2);
                } catch (Throwable unused) {
                    String stringExtra = uri2.getStringExtra("browser_fallback_url");
                    if (!TextUtils.isEmpty(stringExtra) && (stringExtra.startsWith("https://") || stringExtra.startsWith("http://"))) {
                        this.webView.loadUrl(stringExtra);
                    }
                }
            } else {
                getParentActivity().startActivity(new Intent("android.intent.action.VIEW", uri));
            }
        } catch (Throwable th) {
            FileLog.e(th);
        }
        return true;
    }

    // 33e: rewritten from bytecode (jadx inverted the http/https check and duplicated the dialog code)
    public void lambda_createView_0(final String str, final String str2, String str3, final String str4, long j) {
        try {
            if (TextUtils.isEmpty(str)) {
                return;
            }
            final Uri uri = Uri.parse(str);
            final String scheme = (uri != null && uri.getScheme() != null) ? uri.getScheme().toLowerCase(Locale.ROOT) : "";
            if (!"http".equals(scheme) && !"https".equals(scheme)) {
                return;
            }
            final String strGuessFileName = URLUtil.guessFileName(str, str3, str4);
            final String host = uri.getHost() != null ? uri.getHost() : "";
            final String size = j > 0 ? " (" + AndroidUtilities.formatFileSize(j) + ")" : "";
            if (getParentActivity() == null) {
                return;
            }
            AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
            builder.setTitle(IosgramConfig.t("Загрузить файл?", "Download File?"));
            StringBuilder sb = new StringBuilder();
            sb.append(IosgramConfig.t("Загрузить «", "Do you want to download “"));
            sb.append(strGuessFileName);
            sb.append(IosgramConfig.t("»", "”"));
            sb.append(size);
            sb.append(TextUtils.isEmpty(host) ? "?" : IosgramConfig.t(" с сайта ", " from ") + host + "?");
            builder.setMessage(sb.toString());
            builder.setPositiveButton(IosgramConfig.t("Загрузить", "Download"), (alertDialog, i) -> IosgramBrowser.this.lambda_download_17(uri, str4, str, str2, strGuessFileName, alertDialog, i));
            builder.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), (AlertDialog.OnButtonClickListener) null);
            showDialog(builder.create());
        } catch (Throwable th) {
            FileLog.e(th);
            openExternal();
        }
    }

        public void lambda_download_17(Uri uri, String str, String str2, String str3, String str4, AlertDialog alertDialog, int i) {
        try {
            DownloadManager.Request request = new DownloadManager.Request(uri);
            request.setMimeType(str);
            String cookie = CookieManager.getInstance().getCookie(str2);
            if (cookie != null) {
                request.addRequestHeader("cookie", cookie);
            }
            if (str3 != null) {
                request.addRequestHeader("User-Agent", str3);
            }
            request.setTitle(str4);
            request.setNotificationVisibility(1);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, str4);
            ((DownloadManager) ApplicationLoader.applicationContext.getSystemService("download")).enqueue(request);
            BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_download, IosgramConfig.t("Загрузка: ", "Downloading: ") + str4).show();
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    private void share() {
        String url = this.webView.getUrl();
        if (url == null) {
            return;
        }
        try {
            Intent intent = new Intent("android.intent.action.SEND");
            intent.setType("text/plain");
            intent.putExtra("android.intent.extra.TEXT", url);
            if (this.webView.getTitle() != null) {
                intent.putExtra("android.intent.extra.SUBJECT", this.webView.getTitle());
            }
            getParentActivity().startActivity(Intent.createChooser(intent, IosgramConfig.t("Поделиться", "Share")));
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

        public void openExternal() {
        String url = this.webView.getUrl();
        if (url == null) {
            return;
        }
        try {
            Intent intent = new Intent("android.intent.action.VIEW", Uri.parse(url));
            intent.addCategory("android.intent.category.BROWSABLE");
            getParentActivity().startActivity(Intent.createChooser(intent, IosgramConfig.t("Открыть в браузере", "Open in Browser")));
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

            public void lambda_buildBottom_12(View view) {
        String str;
        String str2;
        String str3;
        String str4;
        String str5;
        ItemOptions itemOptionsMakeOptions = ItemOptions.makeOptions(this, view);
        itemOptionsMakeOptions.add(R.drawable.msg_copy, IosgramConfig.t("Скопировать ссылку", "Copy Link"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda23
            @Override // java.lang.Runnable
            public final void run() {
                IosgramBrowser.this.lambda_showMenu_18();
            }
        });
        itemOptionsMakeOptions.add(R.drawable.msg_search, IosgramConfig.t("Найти на странице", "Find on Page"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda24
            @Override // java.lang.Runnable
            public final void run() {
                IosgramBrowser.this.openSearch();
            }
        });
        int i = R.drawable.iosgram_menu_desktop;
        if (this.desktop) {
            str = "Мобильная версия";
            str2 = "Request Mobile Website";
        } else {
            str = "Версия для ПК";
            str2 = "Request Desktop Website";
        }
        itemOptionsMakeOptions.add(i, IosgramConfig.t(str, str2), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                IosgramBrowser.this.lambda_showMenu_19();
            }
        });
        final boolean zEnabled = IosgramAdBlock.enabled();
        int iSessionBlockedCount = IosgramAdBlock.sessionBlockedCount();
        StringBuilder sb = new StringBuilder();
        if (zEnabled) {
            str3 = "Блокировщик рекламы: Вкл";
            str4 = "AdBlock: On";
        } else {
            str3 = "Блокировщик рекламы: Выкл";
            str4 = "AdBlock: Off";
        }
        sb.append(IosgramConfig.t(str3, str4));
        if (iSessionBlockedCount > 0) {
            str5 = " (" + iSessionBlockedCount + ")";
        } else {
            str5 = "";
        }
        sb.append(str5);
        itemOptionsMakeOptions.add(R.drawable.msg_block, sb.toString(), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                IosgramBrowser.this.lambda_showMenu_20(zEnabled);
            }
        });
        itemOptionsMakeOptions.add(R.drawable.msg_openin, IosgramConfig.t("Открыть в браузере", "Open in Browser"), new Runnable() { // from class: org.telegram.ui.iosgram.IosgramBrowser$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() {
                IosgramBrowser.this.openExternal();
            }
        });
        itemOptionsMakeOptions.setGravity(LocaleController.isRTL ? 3 : 5);
        itemOptionsMakeOptions.show();
    }

        public void lambda_showMenu_18() {
        if (this.webView.getUrl() != null) {
            AndroidUtilities.addToClipboard(this.webView.getUrl());
            BulletinFactory.of(this).createCopyLinkBulletin().show();
        }
    }

        public void lambda_showMenu_19() {
        this.desktop = !this.desktop;
        this.webView.getSettings().setUserAgentString(this.desktop ? DESKTOP_UA : null);
        this.webView.reload();
    }

        public void lambda_showMenu_20(boolean z) {
        IosgramAdBlock.setEnabled(!z);
        this.webView.reload();
    }

        public void openSearch() {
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

        public void hideCustomView() {
        View view = this.customView;
        if (view != null) {
            this.root.removeView(view);
            this.customView = null;
            WebChromeClient.CustomViewCallback customViewCallback = this.customCallback;
            if (customViewCallback != null) {
                customViewCallback.onCustomViewHidden();
                this.customCallback = null;
            }
        }
    }

    public boolean onBackPressed(boolean z) {
        if (this.customView != null) {
            if (z) {
                hideCustomView();
            }
            return false;
        }
        if (this.searching) {
            if (z) {
                closeSearch();
            }
            return false;
        }
        if (this.editing) {
            if (z) {
                stopEdit();
            }
            return false;
        }
        WebView webView = this.webView;
        if (webView == null || !webView.canGoBack()) {
            return super.onBackPressed(z);
        }
        if (z) {
            this.webView.goBack();
        }
        return false;
    }

    public void onResume() {
        super.onResume();
        WebView webView = this.webView;
        if (webView != null) {
            webView.onResume();
        }
    }

    public void onPause() {
        super.onPause();
        WebView webView = this.webView;
        if (webView != null) {
            webView.onPause();
        }
        try {
            CookieManager.getInstance().flush();
        } catch (Throwable unused) {
        }
    }

    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        WebView webView = this.webView;
        if (webView != null) {
            try {
                webView.stopLoading();
                ((ViewGroup) this.webView.getParent()).removeView(this.webView);
                this.webView.destroy();
            } catch (Throwable unused) {
            }
            this.webView = null;
        }
    }

    private static class LockView extends View {
        private final Paint p;
        private final RectF r;

        LockView(Context context) {
            super(context);
            Paint paint = new Paint(1);
            IosFonts.onNewPaint(paint);
            this.p = paint;
            this.r = new RectF();
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            float width = getWidth();
            float height = getHeight();
            this.p.setColor(IosgramViewerChrome.secondary());
            this.p.setStyle(Paint.Style.FILL);
            this.r.set(GlassRim.LIGHT_TOP, 0.42f * height, width, height);
            canvas.drawRoundRect(this.r, AndroidUtilities.dp(2.5f), AndroidUtilities.dp(2.5f), this.p);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(AndroidUtilities.dp(1.8f));
            float f = width * 0.2f;
            float f2 = width * 0.8f;
            this.r.set(f, 0.06f * height, f2, 0.7f * height);
            canvas.drawArc(this.r, 180.0f, 180.0f, false, this.p);
            float f3 = height * 0.38f;
            float f4 = height * 0.5f;
            canvas.drawLine(f, f3, f, f4, this.p);
            canvas.drawLine(f2, f3, f2, f4, this.p);
        }
    }
}
