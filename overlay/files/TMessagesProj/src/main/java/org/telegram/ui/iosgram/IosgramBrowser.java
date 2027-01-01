package org.telegram.ui.iosgram;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.PowerManager;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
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

import androidx.core.graphics.ColorUtils;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.Locale;

/**
 * F9: Built-in iOS 26 Safari-styled in-app WebView browser with a clean edge-to-edge top canvas,
 * compact floating bottom address capsule backed by hardware-safe optical Liquid Glass (never
 * capturing {@link WebView} into an offscreen {@code RenderNode}, avoiding Vulkan
 * {@code postDrawVk} crashes and scroll flicker), crisp undistorted scroll-to-minimize pill,
 * bold iOS 26 navigation icons, and integrated {@link IosgramAdBlock}.
 */
public class IosgramBrowser extends BaseFragment {

    private static final String DESKTOP_UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_6) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15";
    private static final DecelerateInterpolator CHROME_EASE = new DecelerateInterpolator(2.0f);

    private View statusBarBg;
    private View bottomScrim;
    private IosgramViewerChrome.GlassCapsule address;
    private LinearLayout titleGroup;
    private LinearLayout editRow;
    private EditText addressEdit;
    private TextView addressText;
    private ImageView clearAddressBtn;
    private ImageView lockView;
    private ImageView shieldView;
    private IosgramViewerChrome.GlassButton closeBtn;
    private IosgramViewerChrome.GlassButton reload;
    private IosgramViewerChrome.GlassButton back;
    private IosgramViewerChrome.GlassButton forward;
    private IosgramViewerChrome.GlassButton moreBtn;
    private IosgramViewerChrome.GlassButton cancelEditBtn;
    private IosgramViewerChrome.GlassCapsule compactPill;
    private ImageView compactLock;
    private TextView compactDomain;
    private IosgramViewerChrome.GlassCapsule pullPill;
    private RadialProgressView pullProgress;
    private FrameLayout bottomBg;
    private LinearLayout bottomBar;
    private LinearLayout suggestionsBox;
    private WebChromeClient.CustomViewCallback customCallback;
    private View customView;
    private FrameLayout root;
    private final View[] readerOverlayHolder = new View[1];
    private LinearLayout searchBar;
    private IosgramViewerChrome.GlassCapsule searchCapsule;
    private IosgramViewerChrome.GlassButton searchDoneBtn;
    private TextView searchCount;
    private EditText searchField;
    private ImageView clearSearchBtn;
    private WebView webView;
    private LinearLayout errorOverlay;
    private TextView errorTitleView;
    private TextView errorDetailView;

    private final String startUrl;
    private final ArrayList<IosgramBrowserExtras.TabEntry> tabs = new ArrayList<>();
    private int activeTabIndex;
    private volatile String currentPageHost = "";
    private String currentTitle = "";
    private int currentZoom = 100;
    private String lastKnownUrl;
    private String lastFailedUrl;
    private String upgradedFromHttpUrl;
    private boolean desktop;
    private boolean editing;
    private boolean minimized;
    private boolean restoredFromMinimized;
    private boolean loading;
    private boolean searching;
    private boolean bottomHidden;
    private boolean pullTracking;
    private boolean pullTriggered;
    private float pullStartY;
    private float pullDistance;
    private int touchSlop;
    private int pageThemeBg = IosgramViewerChrome.background();
    private int lastKnownBlocked = -1;
    private int scrollAccum;
    private int insetTop = AndroidUtilities.statusBarHeight;
    private int insetBottom = AndroidUtilities.navigationBarHeight;
    private int insetImeBottom;
    private int insetLeft;
    private int insetRight;
    private final Handler backdropHandler = new Handler(Looper.getMainLooper());
    private IosgramViewerChrome.EdgeBackdrop edgeBackdrop;
    private boolean backdropCaptureInFlight;
    private boolean backdropRefreshPending;
    private boolean backdropDirtyWhileInFlight;
    private long lastBackdropCaptureMs;

    private final Runnable refreshBlockedRunnable = this::updateShieldIndicator;
    private final Runnable refreshBackdropRunnable = this::captureEdgeBackdrop;

    public static boolean open(String url) {
        final BaseFragment lastFragment = LaunchActivity.getLastFragment();
        if (lastFragment == null || lastFragment.getParentActivity() == null || TextUtils.isEmpty(url)) {
            return false;
        }
        if (LaunchActivity.instance != null && LaunchActivity.instance.getBottomSheetTabs() != null
            && LaunchActivity.instance.getBottomSheetTabs().tryReopenTab(url) != null) {
            return true;
        }
        return lastFragment.presentFragment(new IosgramBrowser(url));
    }

    public IosgramBrowser(String url) {
        this.startUrl = url;
        this.lastKnownUrl = url;
    }

    public IosgramBrowser createRestoredCopy() {
        final IosgramBrowser next = new IosgramBrowser(this.startUrl);
        next.tabs.addAll(this.tabs);
        this.tabs.clear();
        next.activeTabIndex = Math.max(0, Math.min(this.activeTabIndex, Math.max(0, next.tabs.size() - 1)));
        next.desktop = this.desktop;
        next.currentZoom = this.currentZoom;
        next.currentTitle = this.currentTitle;
        next.lastKnownUrl = this.lastKnownUrl;
        next.pageThemeBg = this.pageThemeBg;
        next.restoredFromMinimized = !next.tabs.isEmpty();
        return next;
    }

    public void destroyMinimized() {
        for (int i = 0; i < this.tabs.size(); i++) {
            this.tabs.get(i).recycleThumb();
        }
        this.tabs.clear();
    }

    private void minimizeToPill() {
        if (LaunchActivity.instance == null || LaunchActivity.instance.getBottomSheetTabs() == null) {
            return;
        }
        final org.telegram.ui.ActionBar.BottomSheetTabs sheetTabs = LaunchActivity.instance.getBottomSheetTabs();
        saveActiveTabState();
        final String url = currentUrl();
        final String host = hostOf(url);
        final String tabTitle = !TextUtils.isEmpty(this.currentTitle)
            ? this.currentTitle
            : (!TextUtils.isEmpty(host) ? host : IosgramConfig.t("Браузер", "Browser"));
        final org.telegram.ui.ActionBar.BottomSheetTabs.WebTabData tab = new org.telegram.ui.ActionBar.BottomSheetTabs.WebTabData();
        tab.iosgramBrowser = this;
        tab.isWeb = true;
        tab.title = tabTitle;
        tab.startUrl = this.startUrl;
        tab.currentUrl = url;
        tab.lastUrl = url;
        tab.themeIsDark = Theme.isCurrentThemeDark();
        tab.backgroundColor = this.pageThemeBg;
        tab.actionBarColor = this.pageThemeBg;
        if (this.activeTabIndex >= 0 && this.activeTabIndex < this.tabs.size()) {
            final android.graphics.Bitmap thumb = this.tabs.get(this.activeTabIndex).thumb;
            if (thumb != null && !thumb.isRecycled()) {
                tab.previewBitmap = thumb;
            }
        }
        this.minimized = true;
        sheetTabs.pushTab(tab);
        finishFragment();
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public boolean isSwipeBackEnabled(MotionEvent motionEvent) {
        return false;
    }

    @Override
    public boolean isLightStatusBar() {
        return ColorUtils.calculateLuminance(pageThemeBg | 0xFF000000) > 0.50;
    }

    @Override
    public int getNavigationBarColor() {
        return pageThemeBg;
    }

    @Override
    public View createView(Context context) {
        this.actionBar.setAddToContainer(false);
        this.hasOwnBackground = true;
        if (!this.restoredFromMinimized) {
            this.pageThemeBg = IosgramViewerChrome.background();
            this.currentZoom = IosgramBrowserStore.getPageZoom();
        }
        this.bottomHidden = false;
        this.editing = false;
        this.searching = false;
        this.minimized = false;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        if (this.tabs.isEmpty()) {
            this.tabs.add(new IosgramBrowserExtras.TabEntry(this.startUrl, "", this.desktop, this.currentZoom));
            this.activeTabIndex = 0;
        }

        this.root = new FrameLayout(context);
        this.root.setBackgroundColor(this.pageThemeBg);
        this.root.setClipChildren(false);
        this.root.setClipToPadding(false);
        this.fragmentView = this.root;

        attachWebView(context);

        this.statusBarBg = new View(context);
        this.statusBarBg.setBackgroundColor(this.pageThemeBg);
        this.root.addView(this.statusBarBg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(0, insetTop), Gravity.TOP));

        buildPullToRefresh(context);
        buildBottom(context);
        buildCompactPill(context);
        buildSearch(context);
        applyChromeInsets();
        updateSystemBars();

        this.root.setOnApplyWindowInsetsListener((view, windowInsets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                final Insets sys = windowInsets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                final Insets ime = windowInsets.getInsets(WindowInsets.Type.ime());
                insetTop = sys.top;
                insetBottom = sys.bottom;
                insetImeBottom = ime.bottom;
                insetLeft = sys.left;
                insetRight = sys.right;
            } else {
                insetTop = windowInsets.getSystemWindowInsetTop();
                insetBottom = windowInsets.getSystemWindowInsetBottom();
                insetImeBottom = 0;
                insetLeft = windowInsets.getSystemWindowInsetLeft();
                insetRight = windowInsets.getSystemWindowInsetRight();
            }
            if (insetImeBottom > insetBottom && bottomHidden) {
                setBottomHidden(false);
            }
            applyChromeInsets();
            updateSystemBars();
            return windowInsets;
        });

        String initialUrl = this.startUrl;
        boolean restoredState = false;
        if (this.restoredFromMinimized && this.activeTabIndex >= 0 && this.activeTabIndex < this.tabs.size()) {
            this.restoredFromMinimized = false;
            final IosgramBrowserExtras.TabEntry active = this.tabs.get(this.activeTabIndex);
            this.desktop = active.desktop;
            this.currentZoom = active.zoom;
            this.currentTitle = active.title != null ? active.title : "";
            if (!TextUtils.isEmpty(active.url)) {
                initialUrl = active.url;
            }
            if (this.webView != null) {
                this.webView.getSettings().setUserAgentString(this.desktop ? DESKTOP_UA : null);
                this.webView.getSettings().setTextZoom(this.currentZoom);
                if (active.state != null) {
                    try {
                        restoredState = this.webView.restoreState(active.state) != null;
                    } catch (Throwable ignore) {
                        restoredState = false;
                    }
                }
            }
        }
        if (!restoredState) {
            if (initialUrl != null && initialUrl.startsWith("http://")) {
                this.upgradedFromHttpUrl = initialUrl;
                initialUrl = "https://" + initialUrl.substring(7);
            }
            initialUrl = IosgramAdBlock.stripTrackingParams(initialUrl);
        }
        this.lastKnownUrl = initialUrl;
        this.currentPageHost = hostOf(initialUrl);
        IosgramAdBlock.resetPage(this.currentPageHost);
        if (!restoredState && this.webView != null && !TextUtils.isEmpty(initialUrl)) {
            this.webView.loadUrl(initialUrl);
        }
        updateChrome(initialUrl);
        this.root.requestApplyInsets();
        return this.root;
    }

    private void attachWebView(Context context) {
        if (context == null || this.root == null) {
            return;
        }
        destroyWebViewSafely();
        final boolean dark = Theme.isCurrentThemeDark();
        final WebView wv = new WebView(dark ? new ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault) : context);
        wv.setBackgroundColor(IosgramViewerChrome.background());
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(wv.getSettings(), dark);
            } else if (dark && WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                WebSettingsCompat.setForceDark(wv.getSettings(), WebSettingsCompat.FORCE_DARK_ON);
            }
        } catch (Throwable ignore) {
        }

        final WebSettings settings = wv.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        settings.setAllowFileAccess(false);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setTextZoom(this.currentZoom);
        if (this.desktop) {
            settings.setUserAgentString(DESKTOP_UA);
        }
        try {
            CookieManager.getInstance().setAcceptCookie(true);
            CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true);
        } catch (Throwable ignore) {
        }

        wv.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                final WebResourceResponse blocked = IosgramAdBlock.intercept(request, currentPageHost);
                if (blocked != null) {
                    scheduleShieldRefresh();
                    return blocked;
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request == null || request.getUrl() == null) {
                    return false;
                }
                final Uri uri = request.getUrl();
                final boolean main = request.isForMainFrame();
                if (IosgramAdBlock.shouldBlockPopupOrSubresource(uri, main, currentPageHost)) {
                    scheduleShieldRefresh();
                    return true;
                }
                if (main) {
                    return handleMainNavigation(uri);
                }
                return false;
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (TextUtils.isEmpty(url)) {
                    return false;
                }
                final Uri uri = Uri.parse(url);
                if (IosgramAdBlock.shouldBlockPopupOrSubresource(uri, true, currentPageHost)) {
                    scheduleShieldRefresh();
                    return true;
                }
                return handleMainNavigation(uri);
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                loading = true;
                lastFailedUrl = null;
                if (!TextUtils.isEmpty(url)) {
                    lastKnownUrl = url;
                }
                final String host = hostOf(url);
                if (!host.equals(currentPageHost)) {
                    currentPageHost = host;
                    IosgramAdBlock.resetPage(host);
                    lastKnownBlocked = -1;
                    resetPageThemeColor();
                }
                setBottomHidden(false);
                hideIosErrorPage();
                updateChrome(url);
            }

            @Override
            public void onPageCommitVisible(WebView view, String url) {
                IosgramAdBlock.applyCosmeticRules(view, hostOf(url));
                samplePageThemeColor();
                scheduleBackdropRefresh(120L);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                loading = false;
                hidePullSpinner();
                if (!TextUtils.isEmpty(url)) {
                    lastKnownUrl = url;
                    syncActiveTab(url, currentTitle);
                    if (!activeTabIsPrivate() && IosgramBrowserStore.isStorableUrl(url)) {
                        IosgramBrowserStore.recordHistory(IosgramAdBlock.stripTrackingParams(url), currentTitle);
                    }
                }
                if (url != null && upgradedFromHttpUrl != null && url.startsWith("https://")) {
                    upgradedFromHttpUrl = null;
                }
                IosgramAdBlock.applyCosmeticRules(view, hostOf(url));
                samplePageThemeColor();
                updateChrome(url);
                scheduleBackdropRefresh(140L);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    hidePullSpinner();
                    final String failed = request.getUrl() != null ? request.getUrl().toString() : "";
                    final CharSequence desc = (Build.VERSION.SDK_INT >= 23 && error != null) ? error.getDescription() : null;
                    final int code = (Build.VERSION.SDK_INT >= 23 && error != null) ? error.getErrorCode() : -1;
                    if (tryFallbackToHttp(failed)) {
                        return;
                    }
                    showIosErrorPage(failed, code, desc != null ? desc.toString() : "");
                }
            }

            @Override
            @SuppressWarnings("deprecation")
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                if (Build.VERSION.SDK_INT >= 23) return;
                hidePullSpinner();
                if (tryFallbackToHttp(failingUrl)) {
                    return;
                }
                showIosErrorPage(failingUrl, errorCode, description != null ? description : "");
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                if (!TextUtils.isEmpty(url)) {
                    lastKnownUrl = url;
                }
                updateChrome(url);
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                if (view != webView) {
                    return false;
                }
                final boolean didCrash = Build.VERSION.SDK_INT >= 26 && detail != null && detail.didCrash();
                FileLog.e("iosgram_browser WebView render process gone (didCrash=" + didCrash + ")");
                final String url = !TextUtils.isEmpty(lastKnownUrl) ? lastKnownUrl : startUrl;
                destroyWebViewSafely();
                showIosErrorPage(url, -1, "render_process_gone");
                return true;
            }
        });

        wv.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onReceivedTitle(WebView view, String title) {
                currentTitle = title != null ? title.trim() : "";
                final String url = view != null ? view.getUrl() : lastKnownUrl;
                syncActiveTab(url, currentTitle);
                if (!activeTabIsPrivate() && !TextUtils.isEmpty(currentTitle) && IosgramBrowserStore.isStorableUrl(url)) {
                    IosgramBrowserStore.recordHistory(IosgramAdBlock.stripTrackingParams(url), currentTitle);
                }
            }

            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                final float p = newProgress >= 100 ? -1.0f : newProgress / 100.0f;
                if (address != null) {
                    address.setProgress(p);
                }
                if (compactPill != null) {
                    compactPill.setProgress(p);
                }
                if (newProgress >= 95 && !loading) {
                    hidePullSpinner();
                }
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                if (!isUserGesture && IosgramAdBlock.enabledForHost(currentPageHost)) {
                    return false;
                }
                if (resultMsg == null || !(resultMsg.obj instanceof WebView.WebViewTransport)) {
                    return false;
                }
                try {
                    final WebView popup = new WebView(view.getContext());
                    final boolean[] handled = {false};
                    popup.setWebViewClient(new WebViewClient() {
                        private boolean interceptPopup(Uri uri) {
                            if (handled[0]) return true;
                            handled[0] = true;
                            popup.post(() -> {
                                try {
                                    popup.stopLoading();
                                    popup.destroy();
                                } catch (Throwable ignore) {
                                }
                            });
                            if (uri == null) return true;
                            if (IosgramAdBlock.shouldBlockPopupOrSubresource(uri, true, currentPageHost)) {
                                scheduleShieldRefresh();
                                return true;
                            }
                            if (!handleMainNavigation(uri)) {
                                loadUrlEnsuringWebView(IosgramAdBlock.stripTrackingParams(uri.toString()));
                            }
                            return true;
                        }

                        @Override
                        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                            return interceptPopup(req != null ? req.getUrl() : null);
                        }

                        @Override
                        @SuppressWarnings("deprecation")
                        public boolean shouldOverrideUrlLoading(WebView v, String url) {
                            return interceptPopup(TextUtils.isEmpty(url) ? null : Uri.parse(url));
                        }
                    });
                    popup.postDelayed(() -> {
                        if (!handled[0]) {
                            handled[0] = true;
                            try {
                                popup.destroy();
                            } catch (Throwable ignore) {
                            }
                        }
                    }, 3000);
                    final WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                    transport.setWebView(popup);
                    resultMsg.sendToTarget();
                    return true;
                } catch (Throwable e) {
                    FileLog.e(e);
                    return false;
                }
            }

            @Override
            public void onShowCustomView(View view, WebChromeClient.CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customCallback = callback;
                view.setBackgroundColor(0xFF000000);
                root.addView(view, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            }

            @Override
            public void onHideCustomView() {
                hideCustomView();
            }
        });

        wv.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
            if (editing || searching || insetImeBottom > insetBottom
                    || (errorOverlay != null && errorOverlay.getVisibility() == View.VISIBLE)) {
                return;
            }
            if (scrollY <= AndroidUtilities.dp(8)) {
                scrollAccum = 0;
                setBottomHidden(false);
                scheduleBackdropRefresh(48L);
                return;
            }
            final int dy = scrollY - oldScrollY;
            if ((dy > 0 && scrollAccum < 0) || (dy < 0 && scrollAccum > 0)) {
                scrollAccum = 0;
            }
            scrollAccum += dy;
            if (scrollAccum > AndroidUtilities.dp(32)) {
                setBottomHidden(true);
                scrollAccum = 0;
            } else if (scrollAccum < -AndroidUtilities.dp(24)) {
                setBottomHidden(false);
                scrollAccum = 0;
            }
            scheduleBackdropRefresh(48L);
        });

        wv.setOnTouchListener((v, ev) -> {
            if (editing || searching || readerOverlayHolder[0] != null || customView != null) {
                pullTracking = false;
                return false;
            }
            final int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                pullTracking = v.getScrollY() == 0 && !loading;
                pullTriggered = false;
                pullDistance = 0f;
                pullStartY = ev.getRawY();
            } else if (act == MotionEvent.ACTION_MOVE) {
                if (pullTracking && v.getScrollY() == 0) {
                    final float dy = ev.getRawY() - pullStartY;
                    if (dy > touchSlop) {
                        final float triggerPx = AndroidUtilities.dp(68f);
                        // Gentle rubber-band curve matching iOS Safari pull-to-refresh
                        final float damped = Math.min(AndroidUtilities.dp(92f), (dy - touchSlop) * 0.48f);
                        pullDistance = damped;
                        final float progress = Math.min(1f, damped / triggerPx);
                        if (pullPill != null) {
                            pullPill.setVisibility(View.VISIBLE);
                            pullPill.setAlpha(Math.min(1f, progress * 1.25f));
                            pullPill.setTranslationY(insetTop + AndroidUtilities.dp(6f) + damped * 0.65f);
                            final float sc = 0.72f + 0.28f * progress;
                            pullPill.setScaleX(sc);
                            pullPill.setScaleY(sc);
                        }
                        if (damped >= triggerPx && !pullTriggered) {
                            pullTriggered = true;
                            performChromeHaptic(v);
                        } else if (damped < triggerPx) {
                            pullTriggered = false;
                        }
                    } else if (dy < -touchSlop) {
                        pullTracking = false;
                        hidePullSpinner();
                    }
                } else if (pullTracking && v.getScrollY() > 0) {
                    pullTracking = false;
                    hidePullSpinner();
                }
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                final boolean fire = act == MotionEvent.ACTION_UP && pullTriggered && pullDistance >= AndroidUtilities.dp(68f);
                pullTracking = false;
                pullTriggered = false;
                pullDistance = 0f;
                if (fire && webView != null) {
                    if (pullPill != null) {
                        pullPill.animate().cancel();
                        pullPill.animate()
                            .translationY(insetTop + AndroidUtilities.dp(20f))
                            .alpha(1f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(180L)
                            .start();
                    }
                    webView.reload();
                } else {
                    hidePullSpinner();
                }
            }
            return false;
        });

        wv.setDownloadListener(this::onDownloadRequested);
        wv.setFindListener(this::onFindResult);

        this.webView = wv;
        final FrameLayout.LayoutParams lp = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT);
        lp.topMargin = insetTop;
        lp.bottomMargin = 0;
        lp.leftMargin = insetLeft;
        lp.rightMargin = insetRight;
        this.root.addView(wv, 0, lp);
    }

    private void destroyWebViewSafely() {
        final WebView wv = this.webView;
        this.webView = null;
        if (wv == null) {
            return;
        }
        try {
            wv.stopLoading();
            wv.onPause();
            wv.setOnScrollChangeListener(null);
            wv.setDownloadListener(null);
            wv.setFindListener(null);
            wv.setWebChromeClient(null);
            wv.setWebViewClient(new WebViewClient());
            wv.removeAllViews();
            final ViewGroup parent = (ViewGroup) wv.getParent();
            if (parent != null) {
                parent.removeView(wv);
            }
            wv.destroy();
        } catch (Throwable ignore) {
        }
    }

    private void loadUrlEnsuringWebView(String url) {
        if (TextUtils.isEmpty(url)) {
            return;
        }
        if (this.webView == null && this.root != null) {
            attachWebView(this.root.getContext());
        }
        this.lastKnownUrl = url;
        if (this.webView != null) {
            this.webView.loadUrl(url);
        }
    }

    private void resetPageThemeColor() {
        final int base = IosgramViewerChrome.background();
        if (this.pageThemeBg != base) {
            this.pageThemeBg = base;
            updateSystemBars();
        }
    }

    private void updateSystemBars() {
        if (this.root != null) {
            this.root.setBackgroundColor(this.pageThemeBg);
        }
        if (this.statusBarBg != null) {
            this.statusBarBg.setBackgroundColor(this.pageThemeBg);
        }
        if (this.bottomScrim != null) {
            // No heavy gradient scrim under browser chrome — keep clean floating frosted glass like Now Playing.
            this.bottomScrim.setBackground(null);
            this.bottomScrim.setVisibility(View.GONE);
        }
        final Activity activity = getParentActivity();
        final Window window = activity != null ? activity.getWindow() : null;
        if (activity != null && window != null) {
            try {
                window.setStatusBarColor(Color.TRANSPARENT);
                window.setNavigationBarColor(Color.TRANSPARENT);
                if (Build.VERSION.SDK_INT >= 29) {
                    window.setNavigationBarContrastEnforced(false);
                }
                final boolean light = isLightStatusBar();
                AndroidUtilities.setLightStatusBar(window, light);
                AndroidUtilities.setLightNavigationBar(activity, light);
            } catch (Throwable ignore) {
            }
        }
    }

    private void samplePageThemeColor() {
        if (this.webView == null) return;
        final boolean dark = Theme.isCurrentThemeDark();
        try {
            this.webView.evaluateJavascript(
                "(function(){try{"
                    + "var metas=document.querySelectorAll('meta[name=\"theme-color\" i]');"
                    + "for(var i=0;i<metas.length;i++){"
                    + "  var m=metas[i].getAttribute('media');"
                    + "  if(!m||window.matchMedia(m).matches){var mc=metas[i].getAttribute('content');if(mc)return mc;}"
                    + "}"
                    + "var el=document.elementFromPoint(Math.max(2,Math.floor(window.innerWidth/2)),4);"
                    + "while(el&&el!==document){"
                    + "  var c=getComputedStyle(el).backgroundColor;"
                    + "  if(c&&c!=='transparent'&&c!=='rgba(0, 0, 0, 0)')return c;"
                    + "  el=el.parentElement;"
                    + "}"
                    + "var b=document.body,h=document.documentElement;"
                    + "var bc=b?getComputedStyle(b).backgroundColor:'';"
                    + "if(bc&&bc!=='transparent'&&bc!=='rgba(0, 0, 0, 0)')return bc;"
                    + "return h?getComputedStyle(h).backgroundColor:'';"
                    + "}catch(e){return '';}})()",
                val -> {
                    final int parsed = parseCssOpaqueColor(val);
                    int next = IosgramViewerChrome.background();
                    if (parsed != 0) {
                        final double lum = ColorUtils.calculateLuminance(parsed | 0xFF000000);
                        // Under ALGORITHMIC_DARKENING, Chromium darkens pages on the GPU while JS still reports
                        // the original light CSS color (e.g. rgb(255,255,255)). Keep the status bar dark in dark theme.
                        if (!dark || lum <= 0.32) {
                            next = parsed;
                        }
                    }
                    if (next != this.pageThemeBg) {
                        this.pageThemeBg = next;
                        updateSystemBars();
                    }
                }
            );
        } catch (Throwable ignore) {
        }
    }

    private static int parseCssOpaqueColor(String raw) {
        if (TextUtils.isEmpty(raw)) return 0;
        final String s = raw.replace("\"", "").trim().toLowerCase(Locale.US);
        if (s.startsWith("#")) {
            try {
                if (s.length() == 4) {
                    final int r = Integer.parseInt(s.substring(1, 2), 16) * 17;
                    final int g = Integer.parseInt(s.substring(2, 3), 16) * 17;
                    final int b = Integer.parseInt(s.substring(3, 4), 16) * 17;
                    return Color.rgb(r, g, b);
                }
                if (s.length() == 7 || s.length() == 9) {
                    final int c = Color.parseColor(s);
                    return Color.alpha(c) >= 216 ? (c | 0xFF000000) : 0;
                }
            } catch (Throwable ignore) {
            }
            return 0;
        }
        if (!s.startsWith("rgb")) return 0;
        final int l = s.indexOf('(');
        final int r = s.indexOf(')');
        if (l < 0 || r <= l) return 0;
        final String[] parts = s.substring(l + 1, r).replace('/', ',').split("[,\\s]+");
        if (parts.length < 3) return 0;
        try {
            final int red = Math.max(0, Math.min(255, Math.round(Float.parseFloat(parts[0].trim()))));
            final int green = Math.max(0, Math.min(255, Math.round(Float.parseFloat(parts[1].trim()))));
            final int blue = Math.max(0, Math.min(255, Math.round(Float.parseFloat(parts[2].trim()))));
            if (parts.length >= 4) {
                final float alpha = Float.parseFloat(parts[3].trim());
                if (alpha < 0.85f) return 0;
            }
            return Color.rgb(red, green, blue);
        } catch (Throwable ignore) {
            return 0;
        }
    }

    private void applyChromeInsets() {
        if (this.webView != null) {
            final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) this.webView.getLayoutParams();
            if (lp != null) {
                lp.topMargin = insetTop;
                lp.bottomMargin = 0;
                lp.leftMargin = insetLeft;
                lp.rightMargin = insetRight;
                this.webView.setLayoutParams(lp);
            }
        }
        if (this.statusBarBg != null) {
            final FrameLayout.LayoutParams slp = (FrameLayout.LayoutParams) this.statusBarBg.getLayoutParams();
            if (slp != null && slp.height != insetTop) {
                slp.height = Math.max(0, insetTop);
                this.statusBarBg.setLayoutParams(slp);
            }
        }
        final int navFloor = Math.max(insetBottom, AndroidUtilities.dp(8f));
        final int extraBottom = insetImeBottom > insetBottom
            ? (insetImeBottom + AndroidUtilities.dp(8f))
            : (navFloor + AndroidUtilities.dp(6f));
        if (this.bottomScrim != null) {
            this.bottomScrim.setBackground(null);
            this.bottomScrim.setVisibility(View.GONE);
        }
        if (this.bottomBg != null) {
            this.bottomBg.setPadding(insetLeft, AndroidUtilities.dp(4f), insetRight, extraBottom);
        }
        if (this.compactPill != null) {
            final FrameLayout.LayoutParams clp = (FrameLayout.LayoutParams) this.compactPill.getLayoutParams();
            if (clp != null) {
                clp.bottomMargin = Math.max(insetBottom, AndroidUtilities.dp(4f)) + AndroidUtilities.dp(4f);
                this.compactPill.setLayoutParams(clp);
            }
        }
        if (this.searchBar != null) {
            this.searchBar.setPadding(insetLeft, AndroidUtilities.dp(4f), insetRight, extraBottom);
        }
        if (this.suggestionsBox != null) {
            final FrameLayout.LayoutParams slp = (FrameLayout.LayoutParams) this.suggestionsBox.getLayoutParams();
            if (slp != null) {
                slp.bottomMargin = extraBottom + AndroidUtilities.dp(60f);
                slp.leftMargin = insetLeft + AndroidUtilities.dp(12f);
                slp.rightMargin = insetRight + AndroidUtilities.dp(12f);
                this.suggestionsBox.setLayoutParams(slp);
            }
        }
        if (this.errorOverlay != null) {
            final FrameLayout.LayoutParams elp = (FrameLayout.LayoutParams) this.errorOverlay.getLayoutParams();
            if (elp != null) {
                elp.topMargin = insetTop;
                elp.bottomMargin = insetBottom;
                elp.leftMargin = insetLeft;
                elp.rightMargin = insetRight;
                this.errorOverlay.setLayoutParams(elp);
            }
        }
    }

    private void setBottomHidden(boolean hidden) {
        if (this.bottomHidden == hidden || this.bottomBg == null || this.compactPill == null) {
            return;
        }
        this.bottomHidden = hidden;
        if (this.searching) {
            this.bottomBg.setVisibility(View.GONE);
            this.compactPill.setVisibility(View.GONE);
            return;
        }
        if (hidden) {
            this.bottomBg.animate().cancel();
            this.bottomBg.animate()
                .alpha(0f)
                .translationY(AndroidUtilities.dp(20f))
                .setDuration(190L)
                .setInterpolator(CHROME_EASE)
                .withEndAction(() -> {
                    if (bottomHidden && bottomBg != null) {
                        bottomBg.setVisibility(View.INVISIBLE);
                    }
                })
                .start();

            this.compactPill.animate().cancel();
            this.compactPill.setVisibility(View.VISIBLE);
            this.compactPill.setAlpha(0f);
            this.compactPill.setTranslationY(AndroidUtilities.dp(12f));
            this.compactPill.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(50L)
                .setDuration(210L)
                .setInterpolator(CHROME_EASE)
                .start();

            if (this.bottomScrim != null) {
                this.bottomScrim.animate().cancel();
                this.bottomScrim.setVisibility(View.GONE);
            }
        } else {
            this.compactPill.animate().cancel();
            this.compactPill.animate()
                .alpha(0f)
                .translationY(AndroidUtilities.dp(10f))
                .setDuration(150L)
                .setInterpolator(CHROME_EASE)
                .withEndAction(() -> {
                    if (!bottomHidden && compactPill != null) {
                        compactPill.setVisibility(View.GONE);
                    }
                })
                .start();

            this.bottomBg.animate().cancel();
            this.bottomBg.setVisibility(View.VISIBLE);
            this.bottomBg.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(210L)
                .setInterpolator(CHROME_EASE)
                .start();

            if (this.bottomScrim != null) {
                this.bottomScrim.animate().cancel();
                this.bottomScrim.setVisibility(View.GONE);
            }
        }
    }

    private void scheduleShieldRefresh() {
        if (this.root != null) {
            this.root.removeCallbacks(this.refreshBlockedRunnable);
            this.root.postDelayed(this.refreshBlockedRunnable, 120);
        }
    }

    private static void performChromeHaptic(View v) {
        if (v == null) return;
        try {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Throwable ignore) {
        }
    }

    private void scheduleBackdropRefresh(long delayMs) {
        if (IosgramMaterial.isSolid() || Build.VERSION.SDK_INT < 26 || this.root == null) {
            return;
        }
        // Throttle (NOT debounce): keep updating continuously while scrolling instead of waiting until stop.
        if (this.backdropCaptureInFlight) {
            this.backdropDirtyWhileInFlight = true;
            return;
        }
        if (this.backdropRefreshPending) {
            return;
        }
        final long interval = Math.max(40L, delayMs);
        final long elapsed = android.os.SystemClock.elapsedRealtime() - this.lastBackdropCaptureMs;
        final long wait = elapsed >= interval ? 0L : (interval - elapsed);
        this.backdropRefreshPending = true;
        this.backdropHandler.postDelayed(this.refreshBackdropRunnable, wait);
    }

    private void finishBackdropCapture() {
        this.backdropCaptureInFlight = false;
        if (this.backdropDirtyWhileInFlight) {
            this.backdropDirtyWhileInFlight = false;
            scheduleBackdropRefresh(48L);
        }
    }

    private boolean isPowerSaverOn(Activity activity) {
        try {
            final PowerManager pm = (PowerManager) activity.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isPowerSaveMode();
        } catch (Throwable ignore) {
            return false;
        }
    }

    private void captureEdgeBackdrop() {
        this.backdropRefreshPending = false;
        if (this.backdropCaptureInFlight || Build.VERSION.SDK_INT < 26 || IosgramMaterial.isSolid()
                || this.webView == null || this.root == null || !this.root.isAttachedToWindow()) {
            return;
        }
        if (this.errorOverlay != null && this.errorOverlay.getVisibility() == View.VISIBLE) {
            return;
        }
        final long now = android.os.SystemClock.elapsedRealtime();
        if (now - this.lastBackdropCaptureMs < 40L) {
            this.backdropRefreshPending = true;
            this.backdropHandler.postDelayed(this.refreshBackdropRunnable, 40L - (now - this.lastBackdropCaptureMs));
            return;
        }
        final Activity activity = getParentActivity();
        final Window window = activity != null ? activity.getWindow() : null;
        if (activity == null || window == null || isPowerSaverOn(activity)) {
            return;
        }
        final View decor = window.getDecorView();
        final int dw = decor.getWidth();
        final int dh = decor.getHeight();
        if (dw <= 0 || dh <= 0) {
            return;
        }
        final View chromeAnchor = (this.searching && this.searchBar != null && this.searchBar.getVisibility() == View.VISIBLE)
            ? this.searchBar
            : (this.bottomHidden && this.compactPill != null && this.compactPill.getVisibility() == View.VISIBLE
                ? this.compactPill
                : this.bottomBg);
        if (chromeAnchor == null || chromeAnchor.getWidth() <= 0) {
            return;
        }
        final int[] loc = new int[2];
        chromeAnchor.getLocationInWindow(loc);
        // Sample the live webpage band immediately above the floating chrome (SCALE = 6, matching IosgramMaterial / Now Playing).
        final int bandH = AndroidUtilities.dp(48f);
        final int srcBottom = Math.max(insetTop + AndroidUtilities.dp(24f), Math.min(dh, loc[1]));
        final int srcTop = Math.max(insetTop, srcBottom - bandH);
        if (srcBottom <= srcTop + 8) {
            return;
        }
        final int[] rootScreen = new int[2];
        this.root.getLocationOnScreen(rootScreen);
        final Rect srcRect = new Rect(0, srcTop, dw, srcBottom);
        final int bw = Math.max(24, dw / 6);
        final int bh = Math.max(8, (srcBottom - srcTop) / 6);
        final Bitmap bmp;
        try {
            bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        } catch (Throwable ignore) {
            return;
        }
        this.backdropCaptureInFlight = true;
        this.lastBackdropCaptureMs = now;
        try {
            PixelCopy.request(window, srcRect, bmp, result -> {
                if (result != PixelCopy.SUCCESS || this.root == null) {
                    if (!bmp.isRecycled()) bmp.recycle();
                    finishBackdropCapture();
                    return;
                }
                Utilities.globalQueue.postRunnable(() -> {
                    try {
                        // Single smooth stack blur matching IosgramMaterial.capture (fast on 1/6 scale).
                        Utilities.stackBlurBitmap(bmp, Math.max(10, Math.min(24, Math.round(14f * 1.4f))));
                        final IosgramViewerChrome.EdgeBackdrop next =
                            new IosgramViewerChrome.EdgeBackdrop(bmp, dw, rootScreen[0]);
                        AndroidUtilities.runOnUIThread(() -> {
                            if (this.root == null || !this.root.isAttachedToWindow()) {
                                this.backdropCaptureInFlight = false;
                                this.backdropDirtyWhileInFlight = false;
                                next.recycle();
                                return;
                            }
                            final IosgramViewerChrome.EdgeBackdrop prev = this.edgeBackdrop;
                            this.edgeBackdrop = next;
                            applyEdgeBackdrop(next);
                            if (prev != null) {
                                prev.recycle();
                            }
                            finishBackdropCapture();
                        });
                    } catch (Throwable ignore) {
                        if (!bmp.isRecycled()) bmp.recycle();
                        AndroidUtilities.runOnUIThread(this::finishBackdropCapture);
                    }
                });
            }, this.backdropHandler);
        } catch (Throwable ignore) {
            if (!bmp.isRecycled()) bmp.recycle();
            finishBackdropCapture();
        }
    }

    private void applyEdgeBackdrop(IosgramViewerChrome.EdgeBackdrop bd) {
        if (this.closeBtn != null) this.closeBtn.setEdgeBackdrop(bd);
        if (this.back != null) this.back.setEdgeBackdrop(bd);
        if (this.forward != null) this.forward.setEdgeBackdrop(bd);
        if (this.address != null) this.address.setEdgeBackdrop(bd);
        if (this.moreBtn != null) this.moreBtn.setEdgeBackdrop(bd);
        if (this.cancelEditBtn != null) this.cancelEditBtn.setEdgeBackdrop(bd);
        if (this.compactPill != null) this.compactPill.setEdgeBackdrop(bd);
        if (this.pullPill != null) this.pullPill.setEdgeBackdrop(bd);
        if (this.searchCapsule != null) this.searchCapsule.setEdgeBackdrop(bd);
        if (this.searchDoneBtn != null) this.searchDoneBtn.setEdgeBackdrop(bd);
    }

    private void releaseEdgeBackdrop() {
        this.backdropHandler.removeCallbacks(this.refreshBackdropRunnable);
        this.backdropRefreshPending = false;
        this.backdropDirtyWhileInFlight = false;
        final IosgramViewerChrome.EdgeBackdrop prev = this.edgeBackdrop;
        this.edgeBackdrop = null;
        applyEdgeBackdrop(null);
        if (prev != null) {
            prev.recycle();
        }
    }

    private void updateShieldIndicator() {
        if (this.shieldView == null) return;
        final int count = IosgramAdBlock.pageBlockedCount();
        final boolean hostEnabled = IosgramAdBlock.enabledForHost(this.currentPageHost);
        // Keep the Safari-style protection shield always accessible when not editing (accent when blocking, muted otherwise).
        final boolean show = !this.editing;
        if (show) {
            if (this.shieldView.getVisibility() != View.VISIBLE) {
                this.shieldView.setVisibility(View.VISIBLE);
            }
            final int tint = (hostEnabled && count > 0)
                ? IosColors.accent()
                : (hostEnabled ? IosgramViewerChrome.secondary() : Theme.multAlpha(IosgramViewerChrome.secondary(), 0.45f));
            this.shieldView.setColorFilter(new PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN));
            if (lastKnownBlocked != count) {
                lastKnownBlocked = count;
                this.shieldView.setContentDescription(
                    count > 0
                        ? IosgramConfig.t("Заблокировано: ", "Blocked: ") + count
                        : IosgramConfig.t("Защита сайта", "Website Protection")
                );
            }
        } else if (this.shieldView.getVisibility() != View.GONE) {
            this.shieldView.setVisibility(View.GONE);
        }
    }

    private static String hostOf(String url) {
        if (TextUtils.isEmpty(url)) return "";
        try {
            return IosgramAdBlock.normalizeHost(Uri.parse(url).getHost());
        } catch (Throwable ignore) {
            return "";
        }
    }

    private boolean tryFallbackToHttp(String failedUrl) {
        if (this.upgradedFromHttpUrl != null && failedUrl != null && failedUrl.startsWith("https://")) {
            final String origHttp = this.upgradedFromHttpUrl;
            this.upgradedFromHttpUrl = null;
            if (this.root != null) {
                this.root.post(() -> {
                    loadUrlEnsuringWebView(origHttp);
                    updateChrome(origHttp);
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
        if (this.webView != null && this.webView.getVisibility() != View.VISIBLE) {
            this.webView.setVisibility(View.VISIBLE);
        }
    }

    private void showIosErrorPage(String url, int errorCode, String description) {
        final Context ctx = this.root != null ? this.root.getContext() : null;
        if (ctx == null) return;
        this.loading = false;
        this.lastFailedUrl = !TextUtils.isEmpty(url) ? url : this.startUrl;
        setBottomHidden(false);
        if (this.webView != null) {
            this.webView.setVisibility(View.INVISIBLE);
        }
        final boolean dark = Theme.isCurrentThemeDark();
        if (this.errorOverlay == null) {
            this.errorOverlay = new LinearLayout(ctx);
            this.errorOverlay.setOrientation(LinearLayout.VERTICAL);
            this.errorOverlay.setGravity(Gravity.CENTER);
            this.errorOverlay.setClickable(true);
            this.errorOverlay.setPadding(AndroidUtilities.dp(32f), AndroidUtilities.dp(24f), AndroidUtilities.dp(32f), AndroidUtilities.dp(92f));
            this.errorOverlay.setBackgroundColor(dark ? 0xFF000000 : 0xFFF2F2F7);

            final ImageView icon = new ImageView(ctx);
            icon.setImageResource(R.drawable.ios_chat_context_menu_unlink);
            icon.setColorFilter(new PorterDuffColorFilter(dark ? 0xFF8E8E93 : 0xFF6E6E73, PorterDuff.Mode.SRC_IN));
            final FrameLayout badge = new FrameLayout(ctx);
            final GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(dark ? 0xFF1C1C1C : 0xFFEAEAEA);
            badge.setBackground(bg);
            badge.addView(icon, LayoutHelper.createFrame(30, 30, Gravity.CENTER));
            this.errorOverlay.addView(badge, LayoutHelper.createLinear(68, 68, 0, 0, 0, 18));

            this.errorTitleView = new TextView(ctx);
            this.errorTitleView.setTypeface(IosFonts.semibold());
            this.errorTitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 19f);
            this.errorTitleView.setTextColor(dark ? 0xFFFFFFFF : 0xFF000000);
            this.errorTitleView.setGravity(Gravity.CENTER);
            this.errorOverlay.addView(this.errorTitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

            this.errorDetailView = new TextView(ctx);
            this.errorDetailView.setTypeface(IosFonts.regular());
            this.errorDetailView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
            this.errorDetailView.setTextColor(dark ? 0xFF8E8E93 : 0xFF6E6E73);
            this.errorDetailView.setGravity(Gravity.CENTER);
            this.errorDetailView.setLineSpacing(AndroidUtilities.dp(3f), 1f);
            this.errorOverlay.addView(this.errorDetailView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 22));

            final LinearLayout btnRow = new LinearLayout(ctx);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            btnRow.setGravity(Gravity.CENTER);

            final TextView retryBtn = new TextView(ctx);
            retryBtn.setTypeface(IosFonts.semibold());
            retryBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
            retryBtn.setTextColor(0xFFFFFFFF);
            retryBtn.setGravity(Gravity.CENTER);
            retryBtn.setPadding(AndroidUtilities.dp(22f), AndroidUtilities.dp(11f), AndroidUtilities.dp(22f), AndroidUtilities.dp(11f));
            retryBtn.setText(IosgramConfig.t("Повторить", "Try Again"));
            retryBtn.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                AndroidUtilities.dp(22f), IosColors.accent(), Theme.blendOver(IosColors.accent(), 0x26000000)
            ));
            retryBtn.setOnClickListener(v -> {
                final String target = !TextUtils.isEmpty(this.lastFailedUrl) ? this.lastFailedUrl : currentUrl();
                hideIosErrorPage();
                loadUrlEnsuringWebView(target);
            });
            btnRow.addView(retryBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 10, 0));

            final TextView extBtn = new TextView(ctx);
            extBtn.setTypeface(IosFonts.medium());
            extBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
            extBtn.setTextColor(dark ? 0xFFFFFFFF : 0xFF000000);
            extBtn.setGravity(Gravity.CENTER);
            extBtn.setPadding(AndroidUtilities.dp(18f), AndroidUtilities.dp(11f), AndroidUtilities.dp(18f), AndroidUtilities.dp(11f));
            extBtn.setText(IosgramConfig.t("В браузере", "Open in Browser"));
            final int extFill = dark ? 0xFF2C2C2E : 0xFFE5E5EA;
            extBtn.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                AndroidUtilities.dp(22f), extFill, Theme.blendOver(extFill, dark ? 0x20FFFFFF : 0x16000000)
            ));
            extBtn.setOnClickListener(v -> openExternal());
            btnRow.addView(extBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            this.errorOverlay.addView(btnRow, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
            final FrameLayout.LayoutParams elp = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT);
            elp.topMargin = insetTop;
            elp.bottomMargin = insetBottom;
            elp.leftMargin = insetLeft;
            elp.rightMargin = insetRight;
            this.root.addView(this.errorOverlay, elp);
            if (this.statusBarBg != null) this.statusBarBg.bringToFront();
            if (this.bottomScrim != null) this.bottomScrim.bringToFront();
            if (this.bottomBg != null) this.bottomBg.bringToFront();
            if (this.compactPill != null) this.compactPill.bringToFront();
            if (this.searchBar != null) this.searchBar.bringToFront();
            if (this.customView != null) this.customView.bringToFront();
        }
        String host = "";
        try {
            final String h = Uri.parse(this.lastFailedUrl).getHost();
            if (!TextUtils.isEmpty(h)) host = h;
        } catch (Throwable ignore) {
        }
        final String dLow = description != null ? description.toLowerCase(Locale.ROOT) : "";
        final String reason;
        if ("render_process_gone".equals(dLow)) {
            reason = IosgramConfig.t(
                "Страница «" + host + "» неожиданно завершилась из-за нехватки памяти или сбоя WebView. Нажмите «Повторить», чтобы перезагрузить её.",
                "The page “" + host + "” stopped unexpectedly due to a WebView renderer issue. Tap Try Again to reload it."
            );
        } else if (dLow.contains("internet_disconnected") || dLow.contains("network_changed")) {
            reason = IosgramConfig.t("Нет подключения к интернету. Проверьте сеть и попробуйте снова.", "You are not connected to the Internet. Check your connection and try again.");
        } else if (dLow.contains("name_not_resolved")) {
            reason = IosgramConfig.t("Не удалось найти сервер «" + host + "».", "The server “" + host + "” could not be found.");
        } else if (dLow.contains("timed_out")) {
            reason = IosgramConfig.t("Сервер «" + host + "» перестал отвечать.", "The server “" + host + "” stopped responding.");
        } else if (dLow.contains("connection_reset") || dLow.contains("connection_refused") || dLow.contains("connection_closed")) {
            reason = IosgramConfig.t("Соединение с «" + host + "» было сброшено. Возможно, сайт ограничен в вашей сети.", "The connection to “" + host + "” was reset. The site may be restricted on your network.");
        } else if (dLow.contains("cleartext")) {
            reason = IosgramConfig.t("Сайт «" + host + "» использует незащищённый протокол HTTP.", "The site “" + host + "” uses an unencrypted HTTP connection.");
        } else if (!TextUtils.isEmpty(description)) {
            reason = IosgramConfig.t("Не удалось загрузить «" + host + "».\n" + description, "Could not load “" + host + "”.\n" + description);
        } else {
            reason = IosgramConfig.t("Не удалось открыть «" + host + "».", "Could not open “" + host + "”.");
        }
        this.errorTitleView.setText(IosgramConfig.t("Не удаётся открыть страницу", "Cannot Open Page"));
        this.errorDetailView.setText(reason);
        this.errorOverlay.setVisibility(View.VISIBLE);
        if (this.address != null) {
            this.address.setProgress(-1f);
        }
        if (this.compactPill != null) {
            this.compactPill.setProgress(-1f);
        }
        updateChrome(this.lastFailedUrl);
    }

    private void onFindResult(int activeMatchOrdinal, int numberOfMatches, boolean isDoneCounting) {
        if (this.searchCount == null) return;
        if (this.searchField.getText().length() == 0) {
            this.searchCount.setText("");
            return;
        }
        if (numberOfMatches == 0) {
            this.searchCount.setText(isDoneCounting ? IosgramConfig.t("нет", "none") : "");
            return;
        }
        this.searchCount.setText((activeMatchOrdinal + 1) + IosgramConfig.t(" из ", " of ") + numberOfMatches);
    }

    private void buildPullToRefresh(Context context) {
        this.pullPill = new IosgramViewerChrome.GlassCapsule(context);
        this.pullPill.setInsetDp(2f);
        this.pullPill.setOrientation(LinearLayout.HORIZONTAL);
        this.pullPill.setGravity(Gravity.CENTER);
        this.pullPill.setPadding(0, 0, 0, 0);
        this.pullPill.setVisibility(View.GONE);
        this.pullPill.setAlpha(0f);

        this.pullProgress = new RadialProgressView(context);
        this.pullProgress.setSize(AndroidUtilities.dp(19f));
        this.pullProgress.setProgressColor(IosgramViewerChrome.label());
        this.pullPill.addView(this.pullProgress, LayoutHelper.createLinear(28, 28, Gravity.CENTER));
        this.root.addView(this.pullPill, LayoutHelper.createFrame(48, 48, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
    }

    private void hidePullSpinner() {
        if (this.pullPill == null || this.pullPill.getVisibility() == View.GONE) {
            return;
        }
        this.pullPill.animate().cancel();
        this.pullPill.animate()
            .alpha(0f)
            .scaleX(0.7f)
            .scaleY(0.7f)
            .translationY(insetTop)
            .setDuration(170L)
            .setInterpolator(CHROME_EASE)
            .withEndAction(() -> {
                if (this.pullPill != null) {
                    this.pullPill.setVisibility(View.GONE);
                }
            })
            .start();
    }

    private void buildBottom(Context context) {
        // Soft bottom edge scrim keeps page copy comfortable beneath floating Safari chrome without hard bars
        this.bottomScrim = new View(context);
        this.bottomScrim.setClickable(false);
        this.bottomScrim.setFocusable(false);
        this.bottomScrim.setVisibility(View.GONE);
        this.root.addView(this.bottomScrim, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 1, Gravity.BOTTOM));

        // iOS 26 Safari compact floating bottom row: [ x ] [ < ] [ shield | lock domain | reload ] [ ... ]
        this.bottomBg = new FrameLayout(context);
        this.bottomBg.setClipChildren(false);
        this.bottomBg.setClipToPadding(false);
        this.root.addView(this.bottomBg, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));

        this.bottomBar = new LinearLayout(context);
        this.bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        this.bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        this.bottomBar.setClipChildren(false);
        this.bottomBar.setClipToPadding(false);
        this.bottomBg.addView(this.bottomBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 54f));

        this.closeBtn = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.CLOSE);
        this.closeBtn.setInsetDp(2f);
        this.closeBtn.setContentDescription(IosgramConfig.t("Закрыть", "Close"));
        this.closeBtn.setOnClickListener(v -> {
            performChromeHaptic(v);
            finishFragment();
        });
        this.bottomBar.addView(this.closeBtn, LayoutHelper.createLinear(48, 48, Gravity.CENTER_VERTICAL, 6, 0, 1, 0));

        this.back = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.BACK);
        this.back.setInsetDp(2f);
        this.back.setContentDescription(IosgramConfig.t("Назад", "Back"));
        this.back.setEnabled(false);
        this.back.setAlpha(0.34f);
        this.back.setOnClickListener(v -> {
            performChromeHaptic(v);
            if (this.webView != null && this.webView.canGoBack()) {
                this.webView.goBack();
            }
        });
        this.back.setOnLongClickListener(v -> {
            performChromeHaptic(v);
            return showNavHistoryMenu(v, true);
        });
        this.bottomBar.addView(this.back, LayoutHelper.createLinear(48, 48, Gravity.CENTER_VERTICAL, 0, 0, 1, 0));

        this.forward = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.FORWARD);
        this.forward.setInsetDp(2f);
        this.forward.setContentDescription(IosgramConfig.t("Вперёд", "Forward"));
        this.forward.setVisibility(View.GONE);
        this.forward.setOnClickListener(v -> {
            performChromeHaptic(v);
            if (this.webView != null && this.webView.canGoForward()) {
                this.webView.goForward();
            }
        });
        this.forward.setOnLongClickListener(v -> {
            performChromeHaptic(v);
            return showNavHistoryMenu(v, false);
        });
        this.bottomBar.addView(this.forward, LayoutHelper.createLinear(48, 48, Gravity.CENTER_VERTICAL, 0, 0, 1, 0));

        this.address = new IosgramViewerChrome.GlassCapsule(context);
        this.address.setInsetDp(2f);
        this.address.setOrientation(LinearLayout.HORIZONTAL);
        this.address.setGravity(Gravity.CENTER_VERTICAL);
        this.address.setPadding(AndroidUtilities.dp(4f), AndroidUtilities.dp(2f), AndroidUtilities.dp(4f), AndroidUtilities.dp(2f));

        final FrameLayout addressInner = new FrameLayout(context);
        addressInner.setPadding(AndroidUtilities.dp(4f), 0, AndroidUtilities.dp(4f), 0);

        this.shieldView = new ImageView(context);
        this.shieldView.setImageResource(R.drawable.ios_wallet_infoshield);
        this.shieldView.setColorFilter(new PorterDuffColorFilter(IosgramViewerChrome.secondary(), PorterDuff.Mode.SRC_IN));
        this.shieldView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        // 32 dp touch target with 4 dp padding -> 24 dp drawable (vp 28, stroke 1.66 -> 1.42 dp, matches reload ring)
        this.shieldView.setPadding(AndroidUtilities.dp(4f), AndroidUtilities.dp(4f), AndroidUtilities.dp(4f), AndroidUtilities.dp(4f));
        this.shieldView.setVisibility(View.VISIBLE);
        this.shieldView.setOnClickListener(v -> {
            performChromeHaptic(v);
            showProtectionMenu(v);
        });
        addressInner.addView(this.shieldView, LayoutHelper.createFrame(32, 32, Gravity.START | Gravity.CENTER_VERTICAL, 2, 0, 0, 0));

        this.titleGroup = new LinearLayout(context);
        this.titleGroup.setOrientation(LinearLayout.HORIZONTAL);
        this.titleGroup.setGravity(Gravity.CENTER_VERTICAL);

        this.lockView = new ImageView(context);
        this.lockView.setImageResource(R.drawable.ios_chat_input_media_panelbadgelock);
        this.lockView.setColorFilter(new PorterDuffColorFilter(IosgramViewerChrome.secondary(), PorterDuff.Mode.SRC_IN));
        this.lockView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        // 22 dp box with 2 dp padding -> 18 dp drawable -> 9.0x12.0 dp lock (matches 15.5 sp domain cap height)
        this.lockView.setPadding(AndroidUtilities.dp(2f), AndroidUtilities.dp(2f), AndroidUtilities.dp(2f), AndroidUtilities.dp(2f));
        this.lockView.setContentDescription(IosgramConfig.t("Сведения о соединении", "Connection Info"));
        this.lockView.setOnClickListener(v -> {
            performChromeHaptic(v);
            showConnectionInfo();
        });
        this.titleGroup.addView(this.lockView, LayoutHelper.createLinear(22, 22, Gravity.CENTER_VERTICAL, 0, 0, 2, 0));

        this.addressText = IosgramViewerChrome.text(context, 15.5f, IosFonts.medium(), IosgramViewerChrome.label());
        this.addressText.setEllipsize(TextUtils.TruncateAt.END);
        this.addressText.setGravity(Gravity.CENTER_VERTICAL);
        this.titleGroup.addView(this.addressText, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));

        addressInner.addView(this.titleGroup, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 38, 0, 38, 0));

        this.reload = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.RELOAD).plain().setIconSizeDp(20f);
        this.reload.setContentDescription(IosgramConfig.t("Обновить", "Reload"));
        this.reload.setOnClickListener(v -> {
            performChromeHaptic(v);
            if (this.loading && this.webView != null) {
                this.webView.stopLoading();
            } else if (this.webView == null
                    || (this.errorOverlay != null && this.errorOverlay.getVisibility() == View.VISIBLE && !TextUtils.isEmpty(this.lastFailedUrl))) {
                final String target = !TextUtils.isEmpty(this.lastFailedUrl) ? this.lastFailedUrl : currentUrl();
                hideIosErrorPage();
                loadUrlEnsuringWebView(target);
            } else {
                this.webView.reload();
            }
        });
        addressInner.addView(this.reload, LayoutHelper.createFrame(32, 32, Gravity.END | Gravity.CENTER_VERTICAL, 0, 0, 2, 0));

        this.editRow = new LinearLayout(context);
        this.editRow.setOrientation(LinearLayout.HORIZONTAL);
        this.editRow.setGravity(Gravity.CENTER_VERTICAL);
        this.editRow.setPadding(AndroidUtilities.dp(8f), 0, AndroidUtilities.dp(4f), 0);
        this.editRow.setVisibility(View.GONE);

        this.addressEdit = new EditText(context);
        this.addressEdit.setBackground(null);
        this.addressEdit.setSingleLine(true);
        IosFonts.textViewSetTextSize(this.addressEdit, TypedValue.COMPLEX_UNIT_DIP, 16f);
        IosFonts.textViewSetTypeface(this.addressEdit, IosFonts.regular());
        this.addressEdit.setTextColor(IosgramViewerChrome.label());
        this.addressEdit.setHintTextColor(IosgramViewerChrome.secondary());
        this.addressEdit.setHint(IosgramConfig.t("Поиск или адрес сайта", "Search or enter website name"));
        this.addressEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        this.addressEdit.setImeOptions(EditorInfo.IME_ACTION_GO);
        this.addressEdit.setSelectAllOnFocus(true);
        this.addressEdit.setPadding(AndroidUtilities.dp(2f), 0, AndroidUtilities.dp(4f), 0);
        this.addressEdit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (clearAddressBtn != null) {
                    clearAddressBtn.setVisibility(editing && s.length() > 0 ? View.VISIBLE : View.GONE);
                }
                if (editing) {
                    updateSuggestions(s != null ? s.toString() : "");
                }
            }
        });
        this.addressEdit.setOnEditorActionListener((tv, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_GO && (event == null || event.getKeyCode() != KeyEvent.KEYCODE_ENTER)) {
                return false;
            }
            go(this.addressEdit.getText().toString());
            return true;
        });
        this.editRow.addView(this.addressEdit, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL));

        this.clearAddressBtn = new ImageView(context);
        this.clearAddressBtn.setImageResource(R.drawable.ios_components_search_bar_clear);
        this.clearAddressBtn.setColorFilter(new PorterDuffColorFilter(IosgramViewerChrome.secondary(), PorterDuff.Mode.SRC_IN));
        this.clearAddressBtn.setScaleType(ImageView.ScaleType.FIT_CENTER);
        this.clearAddressBtn.setPadding(AndroidUtilities.dp(2f), AndroidUtilities.dp(2f), AndroidUtilities.dp(2f), AndroidUtilities.dp(2f));
        this.clearAddressBtn.setContentDescription(IosgramConfig.t("Очистить", "Clear"));
        this.clearAddressBtn.setVisibility(View.GONE);
        this.clearAddressBtn.setOnClickListener(v -> {
            this.addressEdit.setText("");
            this.addressEdit.requestFocus();
        });
        this.editRow.addView(this.clearAddressBtn, LayoutHelper.createLinear(26, 26, Gravity.CENTER_VERTICAL, 2, 0, 2, 0));

        addressInner.addView(this.editRow, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        this.address.addView(addressInner, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        this.address.setOnClickListener(v -> startEdit());
        this.bottomBar.addView(this.address, LayoutHelper.createLinear(0, 48, 1.0f, Gravity.CENTER_VERTICAL, 2, 0, 2, 0));

        this.moreBtn = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.MORE);
        this.moreBtn.setInsetDp(2f);
        this.moreBtn.setContentDescription(IosgramConfig.t("Ещё", "More"));
        this.moreBtn.setOnClickListener(v -> {
            performChromeHaptic(v);
            showMenu(v);
        });
        this.bottomBar.addView(this.moreBtn, LayoutHelper.createLinear(48, 48, Gravity.CENTER_VERTICAL, 1, 0, 6, 0));

        this.cancelEditBtn = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.CLOSE);
        this.cancelEditBtn.setInsetDp(2f);
        this.cancelEditBtn.setContentDescription(IosgramConfig.t("Отмена", "Cancel"));
        this.cancelEditBtn.setVisibility(View.GONE);
        this.cancelEditBtn.setOnClickListener(v -> {
            performChromeHaptic(v);
            stopEdit();
        });
        this.bottomBar.addView(this.cancelEditBtn, LayoutHelper.createLinear(48, 48, Gravity.CENTER_VERTICAL, 1, 0, 6, 0));

        this.suggestionsBox = new LinearLayout(context);
        this.suggestionsBox.setOrientation(LinearLayout.VERTICAL);
        this.suggestionsBox.setVisibility(View.GONE);
        final android.graphics.drawable.GradientDrawable sugBg = new android.graphics.drawable.GradientDrawable();
        sugBg.setCornerRadius(AndroidUtilities.dp(18f));
        sugBg.setColor(Theme.isCurrentThemeDark() ? 0xEB1C1C1E : 0xF2FFFFFF);
        sugBg.setStroke(Math.max(1, AndroidUtilities.dp(0.65f)), Theme.isCurrentThemeDark() ? 0x2EFFFFFF : 0x1A000000);
        this.suggestionsBox.setBackground(sugBg);
        this.suggestionsBox.setPadding(AndroidUtilities.dp(6f), AndroidUtilities.dp(6f), AndroidUtilities.dp(6f), AndroidUtilities.dp(6f));
        this.suggestionsBox.setElevation(AndroidUtilities.dp(10f));
        this.root.addView(this.suggestionsBox, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 12, 0, 12, 74));
    }

    private void buildCompactPill(Context context) {
        // Dedicated undistorted compact pill shown while scrolling down (avoids non-uniform scaleX/scaleY distortion)
        this.compactPill = new IosgramViewerChrome.GlassCapsule(context);
        this.compactPill.setInsetDp(2f);
        this.compactPill.setOrientation(LinearLayout.HORIZONTAL);
        this.compactPill.setGravity(Gravity.CENTER);
        this.compactPill.setPadding(AndroidUtilities.dp(14f), 0, AndroidUtilities.dp(14f), 0);
        this.compactPill.setVisibility(View.GONE);
        this.compactPill.setAlpha(0f);

        this.compactLock = new ImageView(context);
        this.compactLock.setImageResource(R.drawable.ios_chat_input_media_panelbadgelock);
        this.compactLock.setColorFilter(new PorterDuffColorFilter(IosgramViewerChrome.secondary(), PorterDuff.Mode.SRC_IN));
        this.compactLock.setScaleType(ImageView.ScaleType.FIT_CENTER);
        this.compactPill.addView(this.compactLock, LayoutHelper.createLinear(16, 16, Gravity.CENTER_VERTICAL, 0, 0, 4, 0));

        this.compactDomain = IosgramViewerChrome.text(context, 13.5f, IosFonts.semibold(), IosgramViewerChrome.label());
        this.compactDomain.setEllipsize(TextUtils.TruncateAt.END);
        this.compactDomain.setMaxWidth(AndroidUtilities.dp(200f));
        this.compactPill.addView(this.compactDomain, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));

        this.compactPill.setContentDescription(IosgramConfig.t("Развернуть панель", "Expand toolbar"));
        this.compactPill.setOnClickListener(v -> {
            performChromeHaptic(v);
            setBottomHidden(false);
        });
        this.root.addView(this.compactPill, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 36, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
    }

    private void buildSearch(Context context) {
        this.searchBar = new LinearLayout(context);
        this.searchBar.setOrientation(LinearLayout.HORIZONTAL);
        this.searchBar.setGravity(Gravity.CENTER_VERTICAL);
        this.searchBar.setVisibility(View.GONE);
        this.searchBar.setClipChildren(false);
        this.searchBar.setClipToPadding(false);

        final IosgramViewerChrome.GlassCapsule capsule = new IosgramViewerChrome.GlassCapsule(context);
        this.searchCapsule = capsule;
        capsule.setInsetDp(2f);
        capsule.setOrientation(LinearLayout.HORIZONTAL);
        capsule.setGravity(Gravity.CENTER_VERTICAL);
        capsule.setPadding(AndroidUtilities.dp(16f), AndroidUtilities.dp(2f), AndroidUtilities.dp(6f), AndroidUtilities.dp(2f));

        this.searchField = new EditText(context);
        this.searchField.setBackground(null);
        this.searchField.setSingleLine(true);
        IosFonts.textViewSetTextSize(this.searchField, TypedValue.COMPLEX_UNIT_DIP, 16.5f);
        IosFonts.textViewSetTypeface(this.searchField, IosFonts.regular());
        this.searchField.setTextColor(IosgramViewerChrome.label());
        this.searchField.setHintTextColor(IosgramViewerChrome.secondary());
        this.searchField.setHint(IosgramConfig.t("Найти на странице", "Find on Page"));
        this.searchField.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        this.searchField.setPadding(0, 0, 0, 0);
        this.searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (webView != null) {
                    webView.findAllAsync(s.toString());
                }
                if (s.length() == 0) {
                    searchCount.setText("");
                }
                if (clearSearchBtn != null) {
                    clearSearchBtn.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                }
            }
        });
        this.searchField.setOnEditorActionListener((tv, actionId, event) -> {
            if (this.webView != null) {
                this.webView.findNext(true);
            }
            return true;
        });
        capsule.addView(this.searchField, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL));

        this.clearSearchBtn = new ImageView(context);
        this.clearSearchBtn.setImageResource(R.drawable.ios_components_search_bar_clear);
        this.clearSearchBtn.setColorFilter(new PorterDuffColorFilter(IosgramViewerChrome.secondary(), PorterDuff.Mode.SRC_IN));
        this.clearSearchBtn.setScaleType(ImageView.ScaleType.FIT_CENTER);
        this.clearSearchBtn.setPadding(AndroidUtilities.dp(2f), AndroidUtilities.dp(2f), AndroidUtilities.dp(2f), AndroidUtilities.dp(2f));
        this.clearSearchBtn.setContentDescription(IosgramConfig.t("Очистить", "Clear"));
        this.clearSearchBtn.setVisibility(View.GONE);
        this.clearSearchBtn.setOnClickListener(v -> this.searchField.setText(""));
        capsule.addView(this.clearSearchBtn, LayoutHelper.createLinear(26, 26, Gravity.CENTER_VERTICAL, 2, 0, 2, 0));

        this.searchCount = IosgramViewerChrome.text(context, 13.5f, IosFonts.regular(), IosgramViewerChrome.secondary());
        capsule.addView(this.searchCount, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 4, 0, 2, 0));

        final IosgramViewerChrome.GlassButton upBtn = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.UP).plain();
        upBtn.setContentDescription(IosgramConfig.t("Предыдущее", "Previous"));
        upBtn.setOnClickListener(v -> {
            performChromeHaptic(v);
            if (this.webView != null) this.webView.findNext(false);
        });
        capsule.addView(upBtn, LayoutHelper.createLinear(36, 36, Gravity.CENTER_VERTICAL));

        final IosgramViewerChrome.GlassButton downBtn = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.DOWN).plain();
        downBtn.setContentDescription(IosgramConfig.t("Следующее", "Next"));
        downBtn.setOnClickListener(v -> {
            performChromeHaptic(v);
            if (this.webView != null) this.webView.findNext(true);
        });
        capsule.addView(downBtn, LayoutHelper.createLinear(36, 36, Gravity.CENTER_VERTICAL));

        this.searchBar.addView(capsule, LayoutHelper.createLinear(0, 48, 1.0f, Gravity.CENTER_VERTICAL, 8, 0, 2, 0));

        final IosgramViewerChrome.GlassButton doneBtn = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.CHECK);
        doneBtn.setInsetDp(2f);
        this.searchDoneBtn = doneBtn;
        doneBtn.setContentDescription(IosgramConfig.t("Готово", "Done"));
        doneBtn.setOnClickListener(v -> {
            performChromeHaptic(v);
            closeSearch();
        });
        this.searchBar.addView(doneBtn, LayoutHelper.createLinear(48, 48, Gravity.CENTER_VERTICAL, 2, 0, 8, 0));

        this.root.addView(this.searchBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));
    }

    private String currentUrl() {
        if (this.errorOverlay != null && this.errorOverlay.getVisibility() == View.VISIBLE && !TextUtils.isEmpty(this.lastFailedUrl)) {
            return this.lastFailedUrl;
        }
        if (this.webView != null && !TextUtils.isEmpty(this.webView.getUrl())) {
            return this.webView.getUrl();
        }
        return !TextUtils.isEmpty(this.lastKnownUrl) ? this.lastKnownUrl : this.startUrl;
    }

    private void updateChrome(String fallbackUrl) {
        if (this.addressText == null) return;
        String url = fallbackUrl;
        if (this.errorOverlay != null && this.errorOverlay.getVisibility() == View.VISIBLE && !TextUtils.isEmpty(this.lastFailedUrl)) {
            url = this.lastFailedUrl;
        } else if (this.webView != null && !TextUtils.isEmpty(this.webView.getUrl())) {
            url = this.webView.getUrl();
        }
        String display = "";
        boolean secure = false;
        try {
            final Uri uri = Uri.parse(url != null ? url : "");
            String host = uri.getHost();
            if (!TextUtils.isEmpty(host)) {
                if (host.startsWith("www.")) host = host.substring(4);
                display = host;
            } else if (url != null) {
                display = url;
            }
            secure = "https".equalsIgnoreCase(uri.getScheme());
        } catch (Throwable ignore) {
            if (url != null) display = url;
        }
        final boolean isPriv = activeTabIsPrivate();
        final int lockTint = isPriv ? 0xFF9B7BFF : IosgramViewerChrome.secondary();
        this.addressText.setText(display);
        if (this.compactDomain != null) {
            this.compactDomain.setText(isPriv ? "Private · " + display : display);
        }
        if (this.compactLock != null) {
            this.compactLock.setVisibility((secure || isPriv) ? View.VISIBLE : View.GONE);
            this.compactLock.setColorFilter(new PorterDuffColorFilter(lockTint, PorterDuff.Mode.SRC_IN));
        }
        if (!this.editing && this.lockView != null) {
            this.lockView.setVisibility((secure || isPriv) ? View.VISIBLE : View.GONE);
            this.lockView.setColorFilter(new PorterDuffColorFilter(lockTint, PorterDuff.Mode.SRC_IN));
        }
        if (this.reload != null) {
            this.reload.setType(this.loading ? IosgramViewerChrome.STOP : IosgramViewerChrome.RELOAD);
            this.reload.setIconSizeDp(this.loading ? 24f : 20f);
            this.reload.setContentDescription(this.loading ? IosgramConfig.t("Остановить", "Stop") : IosgramConfig.t("Обновить", "Reload"));
        }
        if (this.back != null) {
            final boolean canBack = this.webView != null && this.webView.canGoBack();
            // Keep the Back slot visible outside edit mode so the address capsule does not jump horizontally.
            this.back.setVisibility(!this.editing ? View.VISIBLE : View.GONE);
            this.back.setEnabled(canBack);
            this.back.setClickable(canBack);
            this.back.setAlpha(canBack ? 1f : 0.34f);
        }
        if (this.forward != null) {
            final boolean canForward = this.webView != null && this.webView.canGoForward();
            this.forward.setVisibility(!this.editing && canForward ? View.VISIBLE : View.GONE);
            this.forward.setEnabled(canForward);
            this.forward.setClickable(canForward);
        }
        updateShieldIndicator();
    }

    private void startEdit() {
        if (this.editing) return;
        setBottomHidden(false);
        this.editing = true;
        if (this.shieldView != null) this.shieldView.setVisibility(View.GONE);
        if (this.titleGroup != null) this.titleGroup.setVisibility(View.GONE);
        if (this.reload != null) this.reload.setVisibility(View.GONE);
        if (this.editRow != null) this.editRow.setVisibility(View.VISIBLE);
        final String cur = currentUrl();
        this.addressEdit.setText(cur != null ? cur : "");
        this.clearAddressBtn.setVisibility(this.addressEdit.length() > 0 ? View.VISIBLE : View.GONE);
        if (this.closeBtn != null) this.closeBtn.setVisibility(View.GONE);
        if (this.back != null) this.back.setVisibility(View.GONE);
        if (this.forward != null) this.forward.setVisibility(View.GONE);
        if (this.moreBtn != null) this.moreBtn.setVisibility(View.GONE);
        if (this.cancelEditBtn != null) this.cancelEditBtn.setVisibility(View.VISIBLE);
        final LinearLayout.LayoutParams alp = (LinearLayout.LayoutParams) this.address.getLayoutParams();
        if (alp != null) {
            alp.leftMargin = AndroidUtilities.dp(10f);
            this.address.setLayoutParams(alp);
        }
        this.addressEdit.requestFocus();
        this.addressEdit.selectAll();
        updateSuggestions(this.addressEdit.getText() != null ? this.addressEdit.getText().toString() : "");
        AndroidUtilities.showKeyboard(this.addressEdit);
    }

    private void stopEdit() {
        this.editing = false;
        AndroidUtilities.hideKeyboard(this.addressEdit);
        this.addressEdit.clearFocus();
        if (this.suggestionsBox != null) {
            this.suggestionsBox.setVisibility(View.GONE);
            this.suggestionsBox.removeAllViews();
        }
        if (this.editRow != null) this.editRow.setVisibility(View.GONE);
        if (this.clearAddressBtn != null) this.clearAddressBtn.setVisibility(View.GONE);
        if (this.titleGroup != null) this.titleGroup.setVisibility(View.VISIBLE);
        if (this.reload != null) this.reload.setVisibility(View.VISIBLE);
        if (this.closeBtn != null) this.closeBtn.setVisibility(View.VISIBLE);
        if (this.moreBtn != null) this.moreBtn.setVisibility(View.VISIBLE);
        if (this.cancelEditBtn != null) this.cancelEditBtn.setVisibility(View.GONE);
        final LinearLayout.LayoutParams alp = (LinearLayout.LayoutParams) this.address.getLayoutParams();
        if (alp != null) {
            alp.leftMargin = AndroidUtilities.dp(2f);
            this.address.setLayoutParams(alp);
        }
        updateChrome(currentUrl());
    }

    private void updateSuggestions(String rawQuery) {
        if (this.suggestionsBox == null || getParentActivity() == null) return;
        final String q = rawQuery == null ? "" : rawQuery.trim();
        final java.util.List<IosgramBrowserStore.Entry> matches = IosgramBrowserStore.matchSuggestions(q, 4);
        this.suggestionsBox.removeAllViews();
        final android.content.Context ctx = getParentActivity();
        for (int i = 0; i < matches.size(); i++) {
            final IosgramBrowserStore.Entry e = matches.get(i);
            addSuggestionRow(ctx, R.drawable.ios_item_list_icons_clock, e.displayTitle(), e.host(), () -> go(e.url));
        }
        if (!q.isEmpty() && !q.matches("(?i)^[a-z][a-z0-9+.-]*://.*")) {
            final String engine = IosgramBrowserStore.searchEngineName();
            addSuggestionRow(
                ctx,
                R.drawable.ios_chat_context_menu_search,
                IosgramConfig.t("Искать в " + engine + ": ", "Search " + engine + ": ") + q,
                null,
                () -> go(IosgramBrowserStore.searchUrl(q))
            );
        }
        this.suggestionsBox.setVisibility(this.suggestionsBox.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    private void addSuggestionRow(Context ctx, int iconRes, String title, String subtitle, Runnable action) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(10f), AndroidUtilities.dp(8f), AndroidUtilities.dp(10f), AndroidUtilities.dp(8f));
        row.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
            AndroidUtilities.dp(12f), 0, Theme.multAlpha(IosgramViewerChrome.label(), 0.08f)
        ));
        final ImageView iv = new ImageView(ctx);
        iv.setImageResource(iconRes);
        iv.setColorFilter(new PorterDuffColorFilter(IosgramViewerChrome.secondary(), PorterDuff.Mode.SRC_IN));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(iv, LayoutHelper.createLinear(18, 18, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView tv = IosgramViewerChrome.text(ctx, 14f, IosFonts.medium(), IosgramViewerChrome.label());
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setText(title);
        col.addView(tv);
        if (!TextUtils.isEmpty(subtitle)) {
            final TextView sub = IosgramViewerChrome.text(ctx, 12f, IosFonts.regular(), IosgramViewerChrome.secondary());
            sub.setEllipsize(TextUtils.TruncateAt.END);
            sub.setText(subtitle);
            col.addView(sub);
        }
        row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));
        row.setOnClickListener(v -> {
            if (action != null) action.run();
        });
        this.suggestionsBox.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private void go(String raw) {
        String target = raw == null ? "" : raw.trim();
        if (target.isEmpty()) return;
        if (!target.matches("(?i)^[a-z][a-z0-9+.-]*://.*")) {
            if (target.contains(" ") || !target.matches("^[^\\s/]+\\.[a-zA-Z]{2,}(/.*)?$")) {
                target = IosgramBrowserStore.searchUrl(target);
            } else {
                target = "https://" + target;
            }
        }
        target = IosgramAdBlock.stripTrackingParams(target);
        stopEdit();
        hideIosErrorPage();
        loadUrlEnsuringWebView(target);
    }

    private boolean handleMainNavigation(Uri uri) {
        if (uri == null) return true;
        final String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if ("http".equals(scheme) || "https".equals(scheme)) {
            final boolean[] forceBrowser = new boolean[1];
            if (!Browser.isInternalUri(uri, forceBrowser) || forceBrowser[0]) {
                final String raw = uri.toString();
                final String cleaned = IosgramAdBlock.stripTrackingParams(raw);
                if (!cleaned.equals(raw)) {
                    loadUrlEnsuringWebView(cleaned);
                    return true;
                }
                return false;
            }
            Browser.openUrl(getParentActivity(), uri);
            return true;
        }
        if ("about".equals(scheme) || "data".equals(scheme) || "blob".equals(scheme) || "javascript".equals(scheme)) {
            return false;
        }
        if ("tg".equals(scheme)) {
            Browser.openUrl(getParentActivity(), uri);
            return true;
        }
        if (getParentActivity() == null) return true;
        try {
            if ("intent".equals(scheme)) {
                final Intent intent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME);
                intent.addCategory(Intent.CATEGORY_BROWSABLE);
                intent.setComponent(null);
                intent.setSelector(null);
                try {
                    getParentActivity().startActivity(intent);
                } catch (Throwable unused) {
                    final String fallback = intent.getStringExtra("browser_fallback_url");
                    if (!TextUtils.isEmpty(fallback) && (fallback.startsWith("https://") || fallback.startsWith("http://"))) {
                        loadUrlEnsuringWebView(IosgramAdBlock.stripTrackingParams(fallback));
                    }
                }
            } else {
                getParentActivity().startActivity(new Intent(Intent.ACTION_VIEW, uri));
            }
        } catch (Throwable th) {
            FileLog.e(th);
        }
        return true;
    }

    private void onDownloadRequested(String url, String userAgent, String contentDisposition, String mimetype, long contentLength) {
        try {
            if (TextUtils.isEmpty(url)) return;
            final Uri uri = Uri.parse(url);
            final String scheme = (uri != null && uri.getScheme() != null) ? uri.getScheme().toLowerCase(Locale.ROOT) : "";
            if (!"http".equals(scheme) && !"https".equals(scheme)) return;
            final String fileName = URLUtil.guessFileName(url, contentDisposition, mimetype);
            final String host = uri.getHost() != null ? uri.getHost() : "";
            final String size = contentLength > 0 ? " (" + AndroidUtilities.formatFileSize(contentLength) + ")" : "";
            if (getParentActivity() == null) return;
            final AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
            builder.setTitle(IosgramConfig.t("Загрузить файл?", "Download File?"));
            final String msg = IosgramConfig.t("Загрузить «", "Do you want to download “")
                + fileName
                + IosgramConfig.t("»", "”")
                + size
                + (TextUtils.isEmpty(host) ? "?" : IosgramConfig.t(" с сайта ", " from ") + host + "?");
            builder.setMessage(msg);
            builder.setPositiveButton(IosgramConfig.t("Загрузить", "Download"), (d, which) -> enqueueDownload(uri, mimetype, url, userAgent, fileName));
            builder.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
            showDialog(builder.create());
        } catch (Throwable th) {
            FileLog.e(th);
            openExternal();
        }
    }

    private void enqueueDownload(Uri uri, String mimetype, String url, String userAgent, String fileName) {
        try {
            final DownloadManager.Request request = new DownloadManager.Request(uri);
            request.setMimeType(mimetype);
            final String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null) {
                request.addRequestHeader("cookie", cookie);
            }
            if (userAgent != null) {
                request.addRequestHeader("User-Agent", userAgent);
            }
            request.setTitle(fileName);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
            final DownloadManager dm = (DownloadManager) ApplicationLoader.applicationContext.getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm != null) {
                dm.enqueue(request);
                BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_download, IosgramConfig.t("Загрузка: ", "Downloading: ") + fileName).show();
            }
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    private void share() {
        final String url = currentUrl();
        if (TextUtils.isEmpty(url) || getParentActivity() == null) return;
        try {
            final Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_TEXT, IosgramAdBlock.stripTrackingParams(url));
            if (this.webView != null && this.webView.getTitle() != null) {
                intent.putExtra(Intent.EXTRA_SUBJECT, this.webView.getTitle());
            }
            getParentActivity().startActivity(Intent.createChooser(intent, IosgramConfig.t("Поделиться", "Share")));
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    private void openExternal() {
        final String url = currentUrl();
        if (TextUtils.isEmpty(url) || getParentActivity() == null) return;
        try {
            final Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            getParentActivity().startActivity(Intent.createChooser(intent, IosgramConfig.t("Открыть в браузере", "Open in Browser")));
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    private void showConnectionInfo() {
        final String url = currentUrl();
        IosgramBrowserExtras.showConnectionInfo(
            this,
            this.webView,
            url,
            this.currentPageHost,
            IosgramAdBlock.pageBlockedCount(),
            new IosgramBrowserExtras.ConnectionCallbacks() {
                @Override
                public void onOpenProtection() {
                    showProtectionMenu(shieldView != null ? shieldView : address);
                }

                @Override
                public void onCopyLink() {
                    if (!TextUtils.isEmpty(url)) {
                        AndroidUtilities.addToClipboard(IosgramAdBlock.stripTrackingParams(url));
                        BulletinFactory.of(IosgramBrowser.this).createCopyLinkBulletin().show();
                    }
                }
            }
        );
    }

    private void applyPageZoom(int zoom) {
        this.currentZoom = zoom;
        IosgramBrowserStore.setPageZoom(zoom);
        if (this.activeTabIndex >= 0 && this.activeTabIndex < this.tabs.size()) {
            this.tabs.get(this.activeTabIndex).zoom = zoom;
        }
        if (this.webView != null) {
            this.webView.getSettings().setTextZoom(zoom);
        }
    }

    private void openReaderMode() {
        if (this.webView == null || this.root == null) return;
        final String url = currentUrl();
        this.webView.evaluateJavascript(IosgramBrowserExtras.READER_EXTRACT_JS, result -> {
            if (this.root == null || getParentActivity() == null) return;
            if (!IosgramBrowserExtras.hasReadableBlocks(result)) {
                BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.info, IosgramConfig.t("Режим чтения недоступен для этой страницы", "Reader is not available on this page"))
                    .show();
                return;
            }
            IosgramBrowserExtras.showReaderView(
                getParentActivity(),
                this.root,
                this.readerOverlayHolder,
                insetTop,
                insetBottom,
                insetLeft,
                insetRight,
                result,
                url,
                () -> scheduleBackdropRefresh(100L)
            );
        });
    }

    private void syncActiveTab(String url, String title) {
        if (this.activeTabIndex < 0 || this.activeTabIndex >= this.tabs.size()) return;
        final IosgramBrowserExtras.TabEntry t = this.tabs.get(this.activeTabIndex);
        if (!TextUtils.isEmpty(url)) t.url = url;
        if (!TextUtils.isEmpty(title)) t.title = title;
        t.desktop = this.desktop;
        t.zoom = this.currentZoom;
    }

    private void saveActiveTabState() {
        if (this.webView == null || this.activeTabIndex < 0 || this.activeTabIndex >= this.tabs.size()) return;
        final IosgramBrowserExtras.TabEntry t = this.tabs.get(this.activeTabIndex);
        t.url = currentUrl();
        t.title = this.currentTitle;
        t.desktop = this.desktop;
        t.zoom = this.currentZoom;
        final Bundle b = new Bundle();
        try {
            this.webView.saveState(b);
            t.state = b;
        } catch (Throwable ignore) {
            t.state = null;
        }
    }

    private boolean activeTabIsPrivate() {
        return this.activeTabIndex >= 0
            && this.activeTabIndex < this.tabs.size()
            && this.tabs.get(this.activeTabIndex).isPrivate;
    }

    private void captureActiveTabThumb(Runnable onDone) {
        if (this.webView == null || this.activeTabIndex < 0 || this.activeTabIndex >= this.tabs.size()
            || Build.VERSION.SDK_INT < Build.VERSION_CODES.O || getParentActivity() == null) {
            if (onDone != null) onDone.run();
            return;
        }
        final android.view.Window window = getParentActivity().getWindow();
        if (window == null || this.webView.getWidth() < 40 || this.webView.getHeight() < 40) {
            if (onDone != null) onDone.run();
            return;
        }
        final IosgramBrowserExtras.TabEntry tab = this.tabs.get(this.activeTabIndex);
        try {
            final int[] loc = new int[2];
            this.webView.getLocationInWindow(loc);
            final android.graphics.Rect src = new android.graphics.Rect(
                loc[0], loc[1], loc[0] + this.webView.getWidth(), loc[1] + this.webView.getHeight()
            );
            final int tw = 132;
            final int th = Math.max(120, Math.min(200, Math.round(tw * (this.webView.getHeight() / (float) Math.max(1, this.webView.getWidth())))));
            final android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(tw, th, android.graphics.Bitmap.Config.RGB_565);
            final boolean[] fired = {false};
            final Runnable finish = () -> {
                if (fired[0]) return;
                fired[0] = true;
                if (onDone != null) onDone.run();
            };
            android.view.PixelCopy.request(window, src, bmp, result -> {
                if (result == android.view.PixelCopy.SUCCESS) {
                    tab.recycleThumb();
                    tab.thumb = bmp;
                } else {
                    bmp.recycle();
                }
                finish.run();
            }, new android.os.Handler(android.os.Looper.getMainLooper()));
        } catch (Throwable ignore) {
            if (onDone != null) onDone.run();
        }
    }

    private void showTabs() {
        saveActiveTabState();
        final Runnable openSheet = () -> IosgramBrowserExtras.showTabsSheet(this, this.tabs, this.activeTabIndex, new IosgramBrowserExtras.TabCallbacks() {
            @Override
            public void onSelect(int index) {
                switchToTab(index);
            }

            @Override
            public void onClose(int index) {
                closeTab(index);
            }

            @Override
            public void onNewTab() {
                openNewTab(false);
            }

            @Override
            public void onNewPrivateTab() {
                openNewTab(true);
            }

            @Override
            public void onCloseAll() {
                closeAllTabs();
            }
        });
        captureActiveTabThumb(openSheet);
    }

    private void switchToTab(int index) {
        if (index < 0 || index >= this.tabs.size() || index == this.activeTabIndex) return;
        IosgramBrowserExtras.dismissOverlay(this.root, this.readerOverlayHolder);
        saveActiveTabState();
        this.activeTabIndex = index;
        final IosgramBrowserExtras.TabEntry next = this.tabs.get(index);
        this.desktop = next.desktop;
        this.currentZoom = next.zoom;
        this.currentTitle = next.title != null ? next.title : "";
        this.lastKnownUrl = next.url;
        if (this.webView != null) {
            this.webView.getSettings().setUserAgentString(this.desktop ? DESKTOP_UA : null);
            this.webView.getSettings().setTextZoom(this.currentZoom);
            boolean restored = false;
            if (next.state != null) {
                try {
                    restored = this.webView.restoreState(next.state) != null;
                } catch (Throwable ignore) {
                    restored = false;
                }
            }
            if (!restored && !TextUtils.isEmpty(next.url)) {
                this.webView.loadUrl(next.url);
            }
        }
        hideIosErrorPage();
        updateChrome(next.url);
        scheduleBackdropRefresh(160L);
    }

    private void openNewTab(boolean isPrivate) {
        IosgramBrowserExtras.dismissOverlay(this.root, this.readerOverlayHolder);
        saveActiveTabState();
        final String home = isPrivate ? "about:blank" : "https://www.google.com";
        final IosgramBrowserExtras.TabEntry tab = new IosgramBrowserExtras.TabEntry(
            home,
            isPrivate ? IosgramConfig.t("Приватная вкладка", "Private Tab") : "",
            false,
            IosgramBrowserStore.getPageZoom(),
            isPrivate
        );
        this.tabs.add(tab);
        this.activeTabIndex = this.tabs.size() - 1;
        this.desktop = false;
        this.currentZoom = tab.zoom;
        this.currentTitle = tab.title;
        this.lastKnownUrl = home;
        if (this.webView != null) {
            this.webView.clearHistory();
            this.webView.getSettings().setUserAgentString(null);
            this.webView.getSettings().setTextZoom(this.currentZoom);
            this.webView.loadUrl(home);
        }
        hideIosErrorPage();
        updateChrome(home);
        startEdit();
    }

    private void closeAllTabs() {
        for (int i = 0; i < this.tabs.size(); i++) {
            this.tabs.get(i).recycleThumb();
        }
        this.tabs.clear();
        openNewTab(false);
    }

    private void closeTab(int index) {
        if (this.tabs.size() <= 1 || index < 0 || index >= this.tabs.size()) return;
        this.tabs.remove(index).recycleThumb();
        if (index < this.activeTabIndex) {
            this.activeTabIndex--;
        } else if (index == this.activeTabIndex) {
            this.activeTabIndex = Math.min(this.activeTabIndex, this.tabs.size() - 1);
            final IosgramBrowserExtras.TabEntry next = this.tabs.get(this.activeTabIndex);
            this.desktop = next.desktop;
            this.currentZoom = next.zoom;
            this.currentTitle = next.title != null ? next.title : "";
            this.lastKnownUrl = next.url;
            if (this.webView != null) {
                this.webView.getSettings().setUserAgentString(this.desktop ? DESKTOP_UA : null);
                this.webView.getSettings().setTextZoom(this.currentZoom);
                boolean restored = false;
                if (next.state != null) {
                    try {
                        restored = this.webView.restoreState(next.state) != null;
                    } catch (Throwable ignore) {
                        restored = false;
                    }
                }
                if (!restored && !TextUtils.isEmpty(next.url)) {
                    this.webView.loadUrl(next.url);
                }
            }
            hideIosErrorPage();
            updateChrome(next.url);
        }
    }

    private void showProtectionMenu(View anchor) {
        final String host = this.currentPageHost;
        final int pageCount = IosgramAdBlock.pageBlockedCount();
        final boolean allowed = IosgramAdBlock.isHostAllowed(host);
        IosgramBrowserExtras.showPageSettingsSheet(
            this,
            host,
            pageCount,
            allowed,
            this.desktop,
            this.currentZoom,
            new IosgramBrowserExtras.PageSettingsCallbacks() {
                @Override
                public void onZoom(int zoom) {
                    applyPageZoom(zoom);
                }

                @Override
                public void onReader() {
                    openReaderMode();
                }

                @Override
                public void onToggleDesktop() {
                    desktop = !desktop;
                    if (webView != null) {
                        webView.getSettings().setUserAgentString(desktop ? DESKTOP_UA : null);
                        webView.reload();
                    }
                }

                @Override
                public void onToggleSiteAdBlock() {
                    IosgramAdBlock.setHostAllowed(host, !allowed);
                    IosgramAdBlock.resetPage(host);
                    if (webView != null) webView.reload();
                    updateShieldIndicator();
                }

                @Override
                public void onSearchEngine(int index) {
                    BulletinFactory.of(IosgramBrowser.this).createSimpleBulletin(
                        R.raw.info,
                        IosgramConfig.t("Поиск: ", "Search: ") + IosgramBrowserStore.SEARCH_ENGINE_NAMES[index]
                    ).show();
                }

                @Override
                public void onClearSiteData() {
                    final String url = currentUrl();
                    try {
                        final Uri u = Uri.parse(url != null ? url : "");
                        final String scheme = u.getScheme();
                        final String h = u.getHost();
                        if (!TextUtils.isEmpty(scheme) && !TextUtils.isEmpty(h)) {
                            android.webkit.WebStorage.getInstance().deleteOrigin(scheme + "://" + h + "/");
                        }
                    } catch (Throwable ignore) {
                    }
                    if (webView != null) {
                        webView.reload();
                    }
                    BulletinFactory.of(IosgramBrowser.this).createSimpleBulletin(
                        R.raw.ic_delete,
                        IosgramConfig.t("Данные сайта очищены", "Website data cleared")
                    ).show();
                }
            }
        );
    }

    private boolean showNavHistoryMenu(View anchor, boolean backward) {
        if (this.webView == null || anchor == null) {
            return false;
        }
        final android.webkit.WebBackForwardList list = this.webView.copyBackForwardList();
        if (list == null) {
            return false;
        }
        final int cur = list.getCurrentIndex();
        final int start = backward ? cur - 1 : cur + 1;
        if (backward ? start < 0 : start >= list.getSize()) {
            return false;
        }
        final ItemOptions opts = ItemOptions.makeOptions(this, anchor);
        int shown = 0;
        for (int i = start; backward ? i >= 0 : i < list.getSize(); i += backward ? -1 : 1) {
            if (shown++ >= 12) break;
            final android.webkit.WebHistoryItem item = list.getItemAtIndex(i);
            if (item == null) continue;
            final String title = !TextUtils.isEmpty(item.getTitle())
                ? item.getTitle().trim()
                : IosgramBrowserStore.hostOf(item.getUrl());
            final int steps = i - cur;
            opts.add(
                backward ? R.drawable.ios_instant_view_back : R.drawable.ios_instant_view_forward,
                TextUtils.isEmpty(title) ? item.getUrl() : title,
                () -> {
                    if (this.webView != null) {
                        this.webView.goBackOrForward(steps);
                    }
                }
            );
        }
        if (shown == 0) {
            return false;
        }
        opts.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        opts.show();
        return true;
    }

    private void showMenu(View anchor) {
        final ItemOptions opts = ItemOptions.makeOptions(this, anchor);
        final String url = currentUrl();
        final boolean storable = IosgramBrowserStore.isStorableUrl(url);

        if (LaunchActivity.instance != null && LaunchActivity.instance.getBottomSheetTabs() != null) {
            opts.add(
                R.drawable.ios_instant_view_minimize,
                IosgramConfig.t("Свернуть в панель", "Minimize"),
                this::minimizeToPill
            );
        }
        opts.add(
            R.drawable.iosgram_browser_tabs,
            IosgramConfig.t("Вкладки", "Tabs") + " (" + Math.max(1, this.tabs.size()) + ")",
            this::showTabs
        );
        opts.add(
            R.drawable.ios_instant_view_newtab,
            IosgramConfig.t("Новая вкладка", "New Tab"),
            () -> openNewTab(false)
        );
        opts.add(
            R.drawable.ios_chat_input_media_panelbadgelock,
            IosgramConfig.t("Новая приватная вкладка", "New Private Tab"),
            () -> openNewTab(true)
        );
        if (storable && (url == null || !url.contains("translate.google.com/translate"))) {
            opts.add(
                R.drawable.ios_chat_context_menu_translate,
                IosgramConfig.t("Перевести страницу", "Translate Page"),
                () -> {
                    final String tl = LocaleController.getInstance().getCurrentLocale().getLanguage();
                    final String targetLang = TextUtils.isEmpty(tl) ? "ru" : tl;
                    go("https://translate.google.com/translate?sl=auto&tl=" + Uri.encode(targetLang) + "&u=" + Uri.encode(url));
                }
            );
        }
        opts.add(
            R.drawable.ios_instant_view_opendocument,
            IosgramConfig.t("Режим чтения", "Show Reader"),
            this::openReaderMode
        );
        opts.add(
            R.drawable.ios_instant_view_settings,
            IosgramConfig.t("Настройки страницы (Aa)", "Page Settings (Aa)"),
            () -> showProtectionMenu(anchor)
        );
        if (storable) {
            final boolean isBm = IosgramBrowserStore.isBookmarked(url);
            opts.add(
                R.drawable.ios_item_list_icons_stars,
                isBm ? IosgramConfig.t("Убрать из закладок", "Remove Bookmark") : IosgramConfig.t("Добавить в закладки", "Add Bookmark"),
                () -> {
                    final boolean added = IosgramBrowserStore.toggleBookmark(IosgramAdBlock.stripTrackingParams(url), this.currentTitle);
                    BulletinFactory.of(this).createSimpleBulletin(
                        R.raw.saved_messages,
                        added ? IosgramConfig.t("Добавлено в закладки", "Added to Bookmarks") : IosgramConfig.t("Удалено из закладок", "Removed from Bookmarks")
                    ).show();
                }
            );
            final boolean inRl = IosgramBrowserStore.isInReadingList(url);
            opts.add(
                R.drawable.ios_instant_view_bookmark,
                inRl ? IosgramConfig.t("Убрать из списка для чтения", "Remove from Reading List") : IosgramConfig.t("Добавить в список для чтения", "Add to Reading List"),
                () -> {
                    final boolean added = IosgramBrowserStore.toggleReadingList(IosgramAdBlock.stripTrackingParams(url), this.currentTitle);
                    BulletinFactory.of(this).createSimpleBulletin(
                        R.raw.saved_messages,
                        added ? IosgramConfig.t("Добавлено в список для чтения", "Added to Reading List") : IosgramConfig.t("Удалено из списка для чтения", "Removed from Reading List")
                    ).show();
                }
            );
        }
        opts.add(
            R.drawable.ios_item_list_icons_clock,
            IosgramConfig.t("Закладки и история", "Bookmarks & History"),
            () -> IosgramBrowserExtras.showLibrarySheet(this, 0, target -> go(target))
        );
        opts.add(R.drawable.ios_navigation_share, IosgramConfig.t("Поделиться", "Share"), this::share);
        opts.add(R.drawable.ios_chat_context_menu_copy, IosgramConfig.t("Скопировать ссылку", "Copy Link"), () -> {
            if (!TextUtils.isEmpty(url)) {
                AndroidUtilities.addToClipboard(IosgramAdBlock.stripTrackingParams(url));
                BulletinFactory.of(this).createCopyLinkBulletin().show();
            }
        });
        opts.add(R.drawable.ios_chat_context_menu_search, IosgramConfig.t("Найти на странице", "Find on Page"), this::openSearch);
        opts.add(
            R.drawable.iosgram_menu_desktop,
            this.desktop ? IosgramConfig.t("Мобильная версия", "Request Mobile Website") : IosgramConfig.t("Версия для ПК", "Request Desktop Website"),
            () -> {
                this.desktop = !this.desktop;
                if (this.webView != null) {
                    this.webView.getSettings().setUserAgentString(this.desktop ? DESKTOP_UA : null);
                    this.webView.reload();
                }
            }
        );

        final boolean enabled = IosgramAdBlock.enabled();
        final int sessionCount = IosgramAdBlock.sessionBlockedCount();
        final String abLabel = IosgramConfig.t(
            enabled ? "Блокировщик рекламы: Вкл" : "Блокировщик рекламы: Выкл",
            enabled ? "AdBlock: On" : "AdBlock: Off"
        ) + (sessionCount > 0 ? " (" + sessionCount + ")" : "");
        opts.add(R.drawable.ios_item_list_icons_noads, abLabel, () -> {
            IosgramAdBlock.setEnabled(!enabled);
            IosgramAdBlock.resetPage(this.currentPageHost);
            if (this.webView != null) this.webView.reload();
            updateShieldIndicator();
        });

        opts.add(R.drawable.ios_chat_context_menu_browser, IosgramConfig.t("Открыть в браузере", "Open in Browser"), this::openExternal);
        opts.setGravity(LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT);
        opts.show();
    }

    private void openSearch() {
        this.bottomHidden = false;
        this.searching = true;
        if (this.bottomBg != null) {
            this.bottomBg.animate().cancel();
            this.bottomBg.setVisibility(View.GONE);
        }
        if (this.compactPill != null) {
            this.compactPill.animate().cancel();
            this.compactPill.setVisibility(View.GONE);
        }
        if (this.bottomScrim != null) {
            this.bottomScrim.animate().cancel();
            this.bottomScrim.setAlpha(1f);
        }
        this.searchBar.setVisibility(View.VISIBLE);
        this.searchBar.bringToFront();
        this.searchField.requestFocus();
        AndroidUtilities.showKeyboard(this.searchField);
    }

    private void closeSearch() {
        this.searching = false;
        this.bottomHidden = false;
        AndroidUtilities.hideKeyboard(this.searchField);
        this.searchField.setText("");
        if (this.webView != null) {
            this.webView.clearMatches();
        }
        this.searchBar.setVisibility(View.GONE);
        if (this.bottomBg != null) {
            this.bottomBg.animate().cancel();
            this.bottomBg.setAlpha(1f);
            this.bottomBg.setTranslationY(0f);
            this.bottomBg.setVisibility(View.VISIBLE);
        }
    }

    private void hideCustomView() {
        if (this.customView != null) {
            this.root.removeView(this.customView);
            this.customView = null;
            if (this.customCallback != null) {
                this.customCallback.onCustomViewHidden();
                this.customCallback = null;
            }
        }
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (this.customView != null) {
            if (invoked) hideCustomView();
            return false;
        }
        if (this.readerOverlayHolder[0] != null) {
            if (invoked) {
                IosgramBrowserExtras.dismissOverlay(this.root, this.readerOverlayHolder);
                scheduleBackdropRefresh(100L);
            }
            return false;
        }
        if (this.searching) {
            if (invoked) closeSearch();
            return false;
        }
        if (this.editing) {
            if (invoked) stopEdit();
            return false;
        }
        if (this.webView == null || !this.webView.canGoBack()) {
            return super.onBackPressed(invoked);
        }
        if (invoked) {
            this.webView.goBack();
        }
        return false;
    }

    @Override
    public void onTransitionAnimationEnd(boolean isOpen, boolean backward) {
        super.onTransitionAnimationEnd(isOpen, backward);
        if (isOpen && !backward) {
            updateSystemBars();
            scheduleBackdropRefresh(160L);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (this.webView != null) {
            this.webView.onResume();
        }
        updateSystemBars();
        scheduleBackdropRefresh(180L);
    }

    @Override
    public void onPause() {
        this.backdropHandler.removeCallbacks(this.refreshBackdropRunnable);
        this.backdropRefreshPending = false;
        this.backdropDirtyWhileInFlight = false;
        super.onPause();
        if (this.webView != null) {
            this.webView.onPause();
        }
        try {
            CookieManager.getInstance().flush();
        } catch (Throwable ignore) {
        }
    }

    @Override
    public void onFragmentDestroy() {
        if (this.root != null) {
            this.root.removeCallbacks(this.refreshBlockedRunnable);
        }
        releaseEdgeBackdrop();
        if (!this.minimized) {
            for (int i = 0; i < this.tabs.size(); i++) {
                this.tabs.get(i).recycleThumb();
            }
        }
        IosgramBrowserExtras.dismissOverlay(this.root, this.readerOverlayHolder);
        if (this.pullPill != null) this.pullPill.animate().cancel();
        if (this.bottomBg != null) this.bottomBg.animate().cancel();
        if (this.compactPill != null) this.compactPill.animate().cancel();
        if (this.bottomScrim != null) this.bottomScrim.animate().cancel();
        super.onFragmentDestroy();
        destroyWebViewSafely();
    }
}
