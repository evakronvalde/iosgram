package org.telegram.ui.iosgram;

import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Message;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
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

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;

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
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProvider;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;
import org.telegram.utils.glass.source.GlassSourceRenderNode;

import java.util.Locale;

/**
 * F9: Built-in iOS 26 Safari-styled in-app WebView browser with a compact floating bottom address
 * capsule, live Liquid Glass chrome (no opaque edge fade bands), scroll-to-minimize morph,
 * optically matched Telegram-iOS vector icons, and integrated {@link IosgramAdBlock}.
 */
public class IosgramBrowser extends BaseFragment {

    private static final String DESKTOP_UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_6) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15";
    private static final DecelerateInterpolator CHROME_EASE = new DecelerateInterpolator(2.0f);

    private IosgramViewerChrome.GlassCapsule address;
    private EditText addressEdit;
    private TextView addressText;
    private ImageView clearAddressBtn;
    private ImageView lockView;
    private ImageView shieldView;
    private IosgramViewerChrome.GlassButton closeBtn;
    private IosgramViewerChrome.GlassButton reload;
    private IosgramViewerChrome.GlassButton back;
    private IosgramViewerChrome.GlassButton moreBtn;
    private IosgramViewerChrome.GlassButton cancelEditBtn;
    private IosgramViewerChrome.GlassCapsule searchCapsule;
    private IosgramViewerChrome.GlassButton searchDoneBtn;
    private FrameLayout topBg;
    private FrameLayout bottomBg;
    private LinearLayout bottomBar;
    private WebChromeClient.CustomViewCallback customCallback;
    private View customView;
    private FrameLayout root;
    private LinearLayout searchBar;
    private TextView searchCount;
    private EditText searchField;
    private ImageView clearSearchBtn;
    private WebView webView;
    private LinearLayout errorOverlay;
    private TextView errorTitleView;
    private TextView errorDetailView;

    private final String startUrl;
    private volatile String currentPageHost = "";
    private String lastFailedUrl;
    private String upgradedFromHttpUrl;
    private boolean desktop;
    private boolean editing;
    private boolean loading;
    private boolean searching;
    private boolean bottomHidden;
    private boolean pageCommitted;
    private boolean capturingGlass;
    private boolean webViewCaptureFailed;
    private int pageThemeBg = IosgramViewerChrome.background();
    private int lastKnownBlocked = -1;
    private int scrollAccum;
    private int insetTop = AndroidUtilities.statusBarHeight;
    private int insetBottom = AndroidUtilities.navigationBarHeight;
    private int insetImeBottom;
    private int insetLeft;
    private int insetRight;

    private final Runnable refreshBlockedRunnable = this::updateShieldIndicator;

    public static boolean open(String url) {
        final BaseFragment lastFragment = LaunchActivity.getLastFragment();
        if (lastFragment == null || lastFragment.getParentActivity() == null || TextUtils.isEmpty(url)) {
            return false;
        }
        return lastFragment.presentFragment(new IosgramBrowser(url));
    }

    public IosgramBrowser(String url) {
        this.startUrl = url;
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
    public GlassSourceRenderNode getGlassSource() {
        final BaseFragmentSimpleGlass sg = getBaseSimpleGlass();
        return sg != null ? sg.getGlassSource() : null;
    }

    @Override
    public GlassSourceRenderNode getFrostedGlassSource() {
        final BaseFragmentSimpleGlass sg = getBaseSimpleGlass();
        return sg != null ? sg.getFrostedGlassSource() : null;
    }

    @Override
    public View createView(Context context) {
        this.actionBar.setAddToContainer(false);
        this.hasOwnBackground = true;
        this.pageThemeBg = IosgramViewerChrome.background();
        this.pageCommitted = false;
        this.webViewCaptureFailed = false;

        this.root = new FrameLayout(context);
        this.root.setBackgroundColor(this.pageThemeBg);
        this.root.setClipChildren(false);
        this.root.setClipToPadding(false);
        this.fragmentView = this.root;

        final boolean dark = Theme.isCurrentThemeDark();
        this.webView = new WebView(dark ? new ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault) : context);
        this.webView.setBackgroundColor(IosgramViewerChrome.background());
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(this.webView.getSettings(), dark);
            } else if (dark && WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                WebSettingsCompat.setForceDark(this.webView.getSettings(), WebSettingsCompat.FORCE_DARK_ON);
            }
        } catch (Throwable ignore) {
        }

        final WebSettings settings = this.webView.getSettings();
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
        try {
            CookieManager.getInstance().setAcceptCookie(true);
            CookieManager.getInstance().setAcceptThirdPartyCookies(this.webView, true);
        } catch (Throwable ignore) {
        }

        this.webView.setWebViewClient(new WebViewClient() {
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
                final String host = hostOf(url);
                if (!host.equals(currentPageHost)) {
                    currentPageHost = host;
                    IosgramAdBlock.resetPage(host);
                    lastKnownBlocked = -1;
                }
                setBottomHidden(false);
                hideIosErrorPage();
                updateChrome(url);
            }

            @Override
            public void onPageCommitVisible(WebView view, String url) {
                pageCommitted = true;
                IosgramAdBlock.applyCosmeticRules(view, hostOf(url));
                samplePageThemeColor();
                invalidateGlass(true);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                loading = false;
                pageCommitted = true;
                if (url != null && upgradedFromHttpUrl != null && url.startsWith("https://")) {
                    upgradedFromHttpUrl = null;
                }
                IosgramAdBlock.applyCosmeticRules(view, hostOf(url));
                samplePageThemeColor();
                updateChrome(url);
                invalidateGlass(true);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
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
                if (tryFallbackToHttp(failingUrl)) {
                    return;
                }
                showIosErrorPage(failingUrl, errorCode, description != null ? description : "");
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                updateChrome(url);
            }
        });

        this.webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (address != null) {
                    address.setProgress(newProgress >= 100 ? -1.0f : newProgress / 100.0f);
                }
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                // Silently suppress unprompted popups when AdBlock is active for this site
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
                            if (webView != null && !handleMainNavigation(uri)) {
                                final String cleaned = IosgramAdBlock.stripTrackingParams(uri.toString());
                                webView.loadUrl(cleaned);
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
                    // Safety cleanup if the popup never navigates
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

        this.webView.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
            invalidateGlass(false);
            if (editing || searching || (errorOverlay != null && errorOverlay.getVisibility() == View.VISIBLE)) {
                return;
            }
            if (scrollY <= AndroidUtilities.dp(8)) {
                scrollAccum = 0;
                setBottomHidden(false);
                return;
            }
            final int dy = scrollY - oldScrollY;
            if ((dy > 0 && scrollAccum < 0) || (dy < 0 && scrollAccum > 0)) {
                scrollAccum = 0;
            }
            scrollAccum += dy;
            final int threshold = AndroidUtilities.dp(28);
            if (scrollAccum > threshold) {
                setBottomHidden(true);
                scrollAccum = 0;
            } else if (scrollAccum < -threshold) {
                setBottomHidden(false);
                scrollAccum = 0;
            }
        });

        this.webView.setDownloadListener(this::onDownloadRequested);
        this.webView.setFindListener(this::onFindResult);

        // Edge-to-edge web canvas below the status bar: content glides directly beneath the floating
        // Liquid Glass close button and compact bottom address capsule with no opaque fade bands.
        this.root.addView(this.webView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        applyWebViewMargins();

        buildTop(context);
        buildBottom(context);
        buildSearch(context);
        wireLiveGlass();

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
            applyChromeInsets();
            return windowInsets;
        });

        String initialUrl = this.startUrl;
        if (initialUrl != null && initialUrl.startsWith("http://")) {
            this.upgradedFromHttpUrl = initialUrl;
            initialUrl = "https://" + initialUrl.substring(7);
        }
        initialUrl = IosgramAdBlock.stripTrackingParams(initialUrl);
        this.currentPageHost = hostOf(initialUrl);
        IosgramAdBlock.resetPage(this.currentPageHost);
        this.webView.loadUrl(initialUrl);
        updateChrome(initialUrl);
        this.root.post(() -> invalidateGlass(true));
        return this.root;
    }

    private void wireLiveGlass() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || this.root == null) {
            return;
        }
        try {
            final BaseFragmentSimpleGlass simpleGlass = getBaseSimpleGlass();
            if (simpleGlass == null) {
                return;
            }
            glassEngine.setRoot(this.root);
            simpleGlass.setViews(this.root, (View) null, resourceProvider);
            simpleGlass.setCapture(this::drawGlassBackdrop);
            final BlurredBackgroundProvider navProvider = BlurredBackgroundProviderImpl.mainTabs(resourceProvider);
            if (this.closeBtn != null) this.closeBtn.setGlassFactory(simpleGlass.factory, navProvider);
            if (this.back != null) this.back.setGlassFactory(simpleGlass.factory, navProvider);
            if (this.address != null) this.address.setGlassFactory(simpleGlass.factory, navProvider);
            if (this.moreBtn != null) this.moreBtn.setGlassFactory(simpleGlass.factory, navProvider);
            if (this.cancelEditBtn != null) this.cancelEditBtn.setGlassFactory(simpleGlass.factory, navProvider);
            if (this.searchCapsule != null) this.searchCapsule.setGlassFactory(simpleGlass.factory, navProvider);
            if (this.searchDoneBtn != null) this.searchDoneBtn.setGlassFactory(simpleGlass.factory, navProvider);
        } catch (Throwable t) {
            FileLog.e("iosgram_browser glass init failed", t);
        }
    }

    private void drawGlassBackdrop(Canvas canvas, RectF bounds) {
        if (this.capturingGlass || isFinishing() || this.root == null || !this.root.isAttachedToWindow()) {
            return;
        }
        this.capturingGlass = true;
        final int sc = canvas.save();
        try {
            if (bounds != null) {
                canvas.clipRect(bounds);
            }
            canvas.drawColor(this.pageThemeBg);
            if (this.errorOverlay != null && this.errorOverlay.getVisibility() == View.VISIBLE) {
                canvas.translate(this.errorOverlay.getLeft(), this.errorOverlay.getTop());
                this.errorOverlay.draw(canvas);
            } else if (canvas.isHardwareAccelerated()
                    && this.pageCommitted
                    && !this.webViewCaptureFailed
                    && this.customView == null
                    && this.webView != null
                    && this.webView.isAttachedToWindow()
                    && this.webView.getWidth() > 0
                    && this.webView.getHeight() > 0) {
                try {
                    canvas.translate(this.webView.getLeft(), this.webView.getTop());
                    canvas.clipRect(0, 0, this.webView.getWidth(), this.webView.getHeight());
                    this.webView.draw(canvas);
                } catch (Throwable t) {
                    this.webViewCaptureFailed = true;
                    canvas.drawColor(this.pageThemeBg);
                }
            }
        } catch (Throwable ignore) {
        } finally {
            canvas.restoreToCount(sc);
            this.capturingGlass = false;
        }
    }

    private void invalidateGlass(boolean contentChanged) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                if (contentChanged) {
                    glassEngine.invalidate();
                } else {
                    glassEngine.invalidateScroll();
                }
            } catch (Throwable ignore) {
            }
        }
    }

    private void samplePageThemeColor() {
        if (this.webView == null) return;
        try {
            this.webView.evaluateJavascript(
                "(function(){try{var b=document.body,h=document.documentElement;"
                    + "var c=b?getComputedStyle(b).backgroundColor:'';"
                    + "if(!c||c==='transparent'||c==='rgba(0, 0, 0, 0)'){c=h?getComputedStyle(h).backgroundColor:'';}"
                    + "return c||'';}catch(e){return '';}})()",
                val -> {
                    final int parsed = parseCssOpaqueColor(val);
                    final int next = parsed != 0 ? parsed : IosgramViewerChrome.background();
                    if (next != this.pageThemeBg) {
                        this.pageThemeBg = next;
                        if (this.root != null) {
                            this.root.setBackgroundColor(next);
                        }
                        if (getParentActivity() != null && getParentActivity().getWindow() != null) {
                            AndroidUtilities.setLightStatusBar(getParentActivity().getWindow(), isLightStatusBar());
                        }
                        invalidateGlass(true);
                    }
                }
            );
        } catch (Throwable ignore) {
        }
    }

    private static int parseCssOpaqueColor(String raw) {
        if (TextUtils.isEmpty(raw)) return 0;
        final String s = raw.replace("\"", "").trim().toLowerCase(Locale.US);
        if (!s.startsWith("rgb")) return 0;
        final int l = s.indexOf('(');
        final int r = s.indexOf(')');
        if (l < 0 || r <= l) return 0;
        final String[] parts = s.substring(l + 1, r).split(",");
        if (parts.length < 3) return 0;
        try {
            final int red = Math.max(0, Math.min(255, Integer.parseInt(parts[0].trim())));
            final int green = Math.max(0, Math.min(255, Integer.parseInt(parts[1].trim())));
            final int blue = Math.max(0, Math.min(255, Integer.parseInt(parts[2].trim())));
            if (parts.length >= 4) {
                final float alpha = Float.parseFloat(parts[3].trim());
                if (alpha < 0.85f) return 0;
            }
            return Color.rgb(red, green, blue);
        } catch (Throwable ignore) {
            return 0;
        }
    }

    private void applyWebViewMargins() {
        if (this.webView == null) return;
        final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) this.webView.getLayoutParams();
        if (lp == null) return;
        lp.topMargin = insetTop;
        lp.bottomMargin = 0;
        lp.leftMargin = insetLeft;
        lp.rightMargin = insetRight;
        this.webView.setLayoutParams(lp);
    }

    private void applyChromeInsets() {
        applyWebViewMargins();
        if (this.topBg != null) {
            this.topBg.setPadding(insetLeft + AndroidUtilities.dp(10f), insetTop + AndroidUtilities.dp(4f), AndroidUtilities.dp(4f), AndroidUtilities.dp(4f));
        }
        final int extraBottom = insetImeBottom > insetBottom
            ? (insetImeBottom + AndroidUtilities.dp(8f))
            : (Math.max(insetBottom, AndroidUtilities.dp(8f)) + AndroidUtilities.dp(6f));
        if (this.bottomBg != null) {
            this.bottomBg.setPadding(insetLeft, AndroidUtilities.dp(4f), insetRight, extraBottom);
        }
        if (this.searchBar != null) {
            this.searchBar.setPadding(insetLeft, AndroidUtilities.dp(4f), insetRight, extraBottom);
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
        invalidateGlass(true);
    }

    private void setBottomHidden(boolean hidden) {
        if (this.bottomHidden == hidden || this.bottomBg == null) {
            return;
        }
        this.bottomHidden = hidden;
        final long dur = hidden ? 230L : 260L;
        if (this.closeBtn != null) {
            this.closeBtn.animate().cancel();
            this.closeBtn.animate()
                .alpha(hidden ? 0f : 1f)
                .scaleX(hidden ? 0.78f : 1f)
                .scaleY(hidden ? 0.78f : 1f)
                .translationY(hidden ? -AndroidUtilities.dp(14f) : 0f)
                .setDuration(dur)
                .setInterpolator(CHROME_EASE)
                .start();
            this.closeBtn.setClickable(!hidden);
        }
        if (this.back != null) {
            this.back.animate().cancel();
            this.back.animate()
                .alpha(hidden ? 0f : 1f)
                .scaleX(hidden ? 0.72f : 1f)
                .scaleY(hidden ? 0.72f : 1f)
                .translationX(hidden ? AndroidUtilities.dp(14f) : 0f)
                .setDuration(dur)
                .setInterpolator(CHROME_EASE)
                .start();
            this.back.setClickable(!hidden && this.webView != null && this.webView.canGoBack());
        }
        if (this.moreBtn != null) {
            this.moreBtn.animate().cancel();
            this.moreBtn.animate()
                .alpha(hidden ? 0f : 1f)
                .scaleX(hidden ? 0.72f : 1f)
                .scaleY(hidden ? 0.72f : 1f)
                .translationX(hidden ? -AndroidUtilities.dp(14f) : 0f)
                .setDuration(dur)
                .setInterpolator(CHROME_EASE)
                .start();
            this.moreBtn.setClickable(!hidden);
        }
        if (this.reload != null) {
            this.reload.animate().cancel();
            this.reload.animate()
                .alpha(hidden ? 0f : 1f)
                .scaleX(hidden ? 0.6f : 1f)
                .scaleY(hidden ? 0.6f : 1f)
                .setDuration(180L)
                .setInterpolator(CHROME_EASE)
                .start();
            this.reload.setClickable(!hidden);
        }
        if (this.address != null) {
            this.address.animate().cancel();
            this.address.animate()
                .scaleX(hidden ? 0.58f : 1f)
                .scaleY(hidden ? 0.72f : 1f)
                .translationY(hidden ? AndroidUtilities.dp(12f) : 0f)
                .setDuration(dur)
                .setInterpolator(CHROME_EASE)
                .withEndAction(() -> invalidateGlass(false))
                .start();
        }
    }

    private void scheduleShieldRefresh() {
        if (this.root != null) {
            this.root.removeCallbacks(this.refreshBlockedRunnable);
            this.root.postDelayed(this.refreshBlockedRunnable, 120);
        }
    }

    private void updateShieldIndicator() {
        if (this.shieldView == null) return;
        final int count = IosgramAdBlock.pageBlockedCount();
        final boolean show = !this.editing && IosgramAdBlock.enabledForHost(this.currentPageHost) && count > 0;
        if (show) {
            if (this.shieldView.getVisibility() != View.VISIBLE) {
                this.shieldView.setVisibility(View.VISIBLE);
            }
            if (lastKnownBlocked != count) {
                lastKnownBlocked = count;
                this.shieldView.setContentDescription(
                    IosgramConfig.t("Заблокировано: ", "Blocked: ") + count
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
        // Hide stock WebView error page visually without calling loadDataWithBaseURL (which corrupts getUrl/history).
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
            bg.setColor(dark ? 0xFF1C1C1E : 0xFFE5E5EA);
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
                final String target = this.lastFailedUrl;
                hideIosErrorPage();
                if (this.webView != null && !TextUtils.isEmpty(target)) {
                    this.webView.loadUrl(target);
                }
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
            if (this.topBg != null) this.topBg.bringToFront();
            if (this.bottomBg != null) this.bottomBg.bringToFront();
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
        if (this.address != null) {
            this.address.setProgress(-1f);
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

    private void buildTop(Context context) {
        // Minimal floating Liquid Glass close circle in the top-left (no opaque top fade band)
        this.topBg = new FrameLayout(context);
        this.topBg.setClipChildren(false);
        this.topBg.setClipToPadding(false);
        this.topBg.setPadding(insetLeft + AndroidUtilities.dp(10f), insetTop + AndroidUtilities.dp(4f), AndroidUtilities.dp(4f), AndroidUtilities.dp(4f));
        this.root.addView(this.topBg, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT));

        this.closeBtn = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.CLOSE);
        this.closeBtn.setContentDescription(IosgramConfig.t("Закрыть", "Close"));
        this.closeBtn.setOnClickListener(v -> finishFragment());
        this.topBg.addView(this.closeBtn, LayoutHelper.createFrame(50, 50));
    }

    private void buildBottom(Context context) {
        // iOS 26 Safari compact floating bottom row: [ < ]  [ shield/lock | domain | reload ]  [ ... ]
        this.bottomBg = new FrameLayout(context);
        this.bottomBg.setClipChildren(false);
        this.bottomBg.setClipToPadding(false);
        final int extraBottom = Math.max(insetBottom, AndroidUtilities.dp(8f)) + AndroidUtilities.dp(6f);
        this.bottomBg.setPadding(insetLeft, AndroidUtilities.dp(4f), insetRight, extraBottom);
        this.root.addView(this.bottomBg, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));

        this.bottomBar = new LinearLayout(context);
        this.bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        this.bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        this.bottomBar.setClipChildren(false);
        this.bottomBar.setClipToPadding(false);
        this.bottomBg.addView(this.bottomBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 54f));

        this.back = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.BACK);
        this.back.setContentDescription(IosgramConfig.t("Назад", "Back"));
        this.back.setOnClickListener(v -> {
            if (this.webView != null && this.webView.canGoBack()) {
                this.webView.goBack();
            }
        });
        this.bottomBar.addView(this.back, LayoutHelper.createLinear(50, 50, Gravity.CENTER_VERTICAL, 10, 0, 2, 0));

        this.address = new IosgramViewerChrome.GlassCapsule(context);
        this.address.setOrientation(LinearLayout.HORIZONTAL);
        this.address.setGravity(Gravity.CENTER_VERTICAL);
        this.address.setPadding(AndroidUtilities.dp(14f), AndroidUtilities.dp(4f), AndroidUtilities.dp(8f), AndroidUtilities.dp(4f));

        this.shieldView = new ImageView(context);
        this.shieldView.setImageResource(R.drawable.ios_chat_list_proxyshieldicon);
        this.shieldView.setColorFilter(new PorterDuffColorFilter(IosColors.accent(), PorterDuff.Mode.SRC_IN));
        this.shieldView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        this.shieldView.setVisibility(View.GONE);
        this.shieldView.setOnClickListener(this::showProtectionMenu);
        this.address.addView(this.shieldView, LayoutHelper.createLinear(15, 15, Gravity.CENTER_VERTICAL, 0, 0, 5, 0));

        this.lockView = new ImageView(context);
        this.lockView.setImageResource(R.drawable.ios_chat_input_media_panelbadgelock);
        this.lockView.setColorFilter(new PorterDuffColorFilter(IosgramViewerChrome.secondary(), PorterDuff.Mode.SRC_IN));
        this.lockView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        this.address.addView(this.lockView, LayoutHelper.createLinear(13, 13, Gravity.CENTER_VERTICAL, 0, 0, 4, 0));

        this.addressText = IosgramViewerChrome.text(context, 15.5f, IosFonts.medium(), IosgramViewerChrome.label());
        this.addressText.setEllipsize(TextUtils.TruncateAt.END);
        this.addressText.setGravity(Gravity.CENTER);
        this.address.addView(this.addressText, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL, 2, 0, 2, 0));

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
        this.addressEdit.setVisibility(View.GONE);
        this.addressEdit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (clearAddressBtn != null) {
                    clearAddressBtn.setVisibility(editing && s.length() > 0 ? View.VISIBLE : View.GONE);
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
        this.address.addView(this.addressEdit, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1.0f, Gravity.CENTER_VERTICAL));

        this.clearAddressBtn = new ImageView(context);
        this.clearAddressBtn.setImageResource(R.drawable.ios_components_search_bar_clear);
        this.clearAddressBtn.setColorFilter(new PorterDuffColorFilter(IosgramViewerChrome.secondary(), PorterDuff.Mode.SRC_IN));
        this.clearAddressBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        this.clearAddressBtn.setContentDescription(IosgramConfig.t("Очистить", "Clear"));
        this.clearAddressBtn.setVisibility(View.GONE);
        this.clearAddressBtn.setOnClickListener(v -> {
            this.addressEdit.setText("");
            this.addressEdit.requestFocus();
        });
        this.address.addView(this.clearAddressBtn, LayoutHelper.createLinear(28, 28, Gravity.CENTER_VERTICAL, 2, 0, 2, 0));

        this.reload = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.RELOAD).plain().setIconSizeDp(17.5f);
        this.reload.setContentDescription(IosgramConfig.t("Обновить", "Reload"));
        this.reload.setOnClickListener(v -> {
            if (this.bottomHidden) {
                setBottomHidden(false);
                return;
            }
            if (this.webView == null) return;
            if (this.loading) {
                this.webView.stopLoading();
            } else if (this.errorOverlay != null && this.errorOverlay.getVisibility() == View.VISIBLE && !TextUtils.isEmpty(this.lastFailedUrl)) {
                final String target = this.lastFailedUrl;
                hideIosErrorPage();
                this.webView.loadUrl(target);
            } else {
                this.webView.reload();
            }
        });
        this.address.addView(this.reload, LayoutHelper.createLinear(34, 34, Gravity.CENTER_VERTICAL, 2, 0, 0, 0));

        this.address.setOnClickListener(v -> {
            if (this.bottomHidden) {
                setBottomHidden(false);
                return;
            }
            startEdit();
        });
        this.bottomBar.addView(this.address, LayoutHelper.createLinear(0, 52, 1.0f, Gravity.CENTER_VERTICAL, 2, 0, 2, 0));

        this.moreBtn = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.MORE);
        this.moreBtn.setContentDescription(IosgramConfig.t("Ещё", "More"));
        this.moreBtn.setOnClickListener(this::showMenu);
        this.bottomBar.addView(this.moreBtn, LayoutHelper.createLinear(50, 50, Gravity.CENTER_VERTICAL, 2, 0, 10, 0));

        this.cancelEditBtn = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.CLOSE);
        this.cancelEditBtn.setContentDescription(IosgramConfig.t("Отмена", "Cancel"));
        this.cancelEditBtn.setVisibility(View.GONE);
        this.cancelEditBtn.setOnClickListener(v -> stopEdit());
        this.bottomBar.addView(this.cancelEditBtn, LayoutHelper.createLinear(50, 50, Gravity.CENTER_VERTICAL, 2, 0, 10, 0));
    }

    private void buildSearch(Context context) {
        this.searchBar = new LinearLayout(context);
        this.searchBar.setOrientation(LinearLayout.HORIZONTAL);
        this.searchBar.setGravity(Gravity.CENTER_VERTICAL);
        this.searchBar.setVisibility(View.GONE);
        this.searchBar.setClipChildren(false);
        this.searchBar.setClipToPadding(false);
        final int extraBottom = Math.max(insetBottom, AndroidUtilities.dp(8f)) + AndroidUtilities.dp(6f);
        this.searchBar.setPadding(insetLeft, AndroidUtilities.dp(4f), insetRight, extraBottom);

        final IosgramViewerChrome.GlassCapsule capsule = new IosgramViewerChrome.GlassCapsule(context);
        capsule.setOrientation(LinearLayout.HORIZONTAL);
        capsule.setGravity(Gravity.CENTER_VERTICAL);
        capsule.setPadding(AndroidUtilities.dp(16f), AndroidUtilities.dp(4f), AndroidUtilities.dp(6f), AndroidUtilities.dp(4f));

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
            @Override
            public void afterTextChanged(Editable s) {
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
        this.clearSearchBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        this.clearSearchBtn.setContentDescription(IosgramConfig.t("Очистить", "Clear"));
        this.clearSearchBtn.setVisibility(View.GONE);
        this.clearSearchBtn.setOnClickListener(v -> this.searchField.setText(""));
        capsule.addView(this.clearSearchBtn, LayoutHelper.createLinear(26, 26, Gravity.CENTER_VERTICAL, 2, 0, 2, 0));

        this.searchCount = IosgramViewerChrome.text(context, 13.5f, IosFonts.regular(), IosgramViewerChrome.secondary());
        capsule.addView(this.searchCount, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 4, 0, 2, 0));

        final IosgramViewerChrome.GlassButton upBtn = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.UP).plain();
        upBtn.setContentDescription(IosgramConfig.t("Предыдущее", "Previous"));
        upBtn.setOnClickListener(v -> {
            if (this.webView != null) this.webView.findNext(false);
        });
        capsule.addView(upBtn, LayoutHelper.createLinear(38, 38, Gravity.CENTER_VERTICAL));

        final IosgramViewerChrome.GlassButton downBtn = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.DOWN).plain();
        downBtn.setContentDescription(IosgramConfig.t("Следующее", "Next"));
        downBtn.setOnClickListener(v -> {
            if (this.webView != null) this.webView.findNext(true);
        });
        capsule.addView(downBtn, LayoutHelper.createLinear(38, 38, Gravity.CENTER_VERTICAL));

        this.searchCapsule = capsule;
        this.searchBar.addView(capsule, LayoutHelper.createLinear(0, 52, 1.0f, Gravity.CENTER_VERTICAL, 10, 0, 2, 0));

        final IosgramViewerChrome.GlassButton doneBtn = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.CHECK);
        doneBtn.setContentDescription(IosgramConfig.t("Готово", "Done"));
        doneBtn.setOnClickListener(v -> closeSearch());
        this.searchDoneBtn = doneBtn;
        this.searchBar.addView(doneBtn, LayoutHelper.createLinear(50, 50, Gravity.CENTER_VERTICAL, 2, 0, 10, 0));

        this.root.addView(this.searchBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));
    }

    private String currentUrl() {
        if (this.errorOverlay != null && this.errorOverlay.getVisibility() == View.VISIBLE && !TextUtils.isEmpty(this.lastFailedUrl)) {
            return this.lastFailedUrl;
        }
        if (this.webView != null && !TextUtils.isEmpty(this.webView.getUrl())) {
            return this.webView.getUrl();
        }
        return this.startUrl;
    }

    private void updateChrome(String fallbackUrl) {
        if (this.webView == null || this.addressText == null) return;
        String url = fallbackUrl;
        if (this.errorOverlay != null && this.errorOverlay.getVisibility() == View.VISIBLE && !TextUtils.isEmpty(this.lastFailedUrl)) {
            url = this.lastFailedUrl;
        } else if (!TextUtils.isEmpty(this.webView.getUrl())) {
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
        this.addressText.setText(display);
        if (!this.editing) {
            this.lockView.setVisibility(secure ? View.VISIBLE : View.GONE);
        }
        this.reload.setType(this.loading ? IosgramViewerChrome.STOP : IosgramViewerChrome.RELOAD);
        this.reload.setContentDescription(this.loading ? IosgramConfig.t("Остановить", "Stop") : IosgramConfig.t("Обновить", "Reload"));
        final boolean canBack = this.webView.canGoBack();
        this.back.setEnabled(canBack);
        this.back.setClickable(!this.bottomHidden && canBack);
        updateShieldIndicator();
    }

    private void startEdit() {
        if (this.editing) return;
        setBottomHidden(false);
        this.editing = true;
        this.address.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        this.address.setPadding(AndroidUtilities.dp(14f), AndroidUtilities.dp(4f), AndroidUtilities.dp(10f), AndroidUtilities.dp(4f));
        this.shieldView.setVisibility(View.GONE);
        this.lockView.setVisibility(View.GONE);
        this.addressText.setVisibility(View.GONE);
        this.addressEdit.setVisibility(View.VISIBLE);
        final String cur = currentUrl();
        this.addressEdit.setText(cur != null ? cur : "");
        this.clearAddressBtn.setVisibility(this.addressEdit.length() > 0 ? View.VISIBLE : View.GONE);
        this.reload.setVisibility(View.GONE);
        if (this.back != null) this.back.setVisibility(View.GONE);
        if (this.moreBtn != null) this.moreBtn.setVisibility(View.GONE);
        if (this.cancelEditBtn != null) this.cancelEditBtn.setVisibility(View.VISIBLE);
        final LinearLayout.LayoutParams alp = (LinearLayout.LayoutParams) this.address.getLayoutParams();
        if (alp != null) {
            alp.leftMargin = AndroidUtilities.dp(10f);
            this.address.setLayoutParams(alp);
        }
        this.addressEdit.requestFocus();
        this.addressEdit.selectAll();
        AndroidUtilities.showKeyboard(this.addressEdit);
        invalidateGlass(true);
    }

    private void stopEdit() {
        this.editing = false;
        AndroidUtilities.hideKeyboard(this.addressEdit);
        this.addressEdit.clearFocus();
        this.addressEdit.setVisibility(View.GONE);
        this.clearAddressBtn.setVisibility(View.GONE);
        this.address.setGravity(Gravity.CENTER_VERTICAL);
        this.address.setPadding(AndroidUtilities.dp(14f), AndroidUtilities.dp(4f), AndroidUtilities.dp(8f), AndroidUtilities.dp(4f));
        this.addressText.setVisibility(View.VISIBLE);
        this.reload.setVisibility(View.VISIBLE);
        if (this.back != null) this.back.setVisibility(View.VISIBLE);
        if (this.moreBtn != null) this.moreBtn.setVisibility(View.VISIBLE);
        if (this.cancelEditBtn != null) this.cancelEditBtn.setVisibility(View.GONE);
        final LinearLayout.LayoutParams alp = (LinearLayout.LayoutParams) this.address.getLayoutParams();
        if (alp != null) {
            alp.leftMargin = AndroidUtilities.dp(2f);
            this.address.setLayoutParams(alp);
        }
        updateChrome(currentUrl());
        invalidateGlass(true);
    }

    private void go(String raw) {
        String target = raw == null ? "" : raw.trim();
        if (target.isEmpty()) return;
        if (!target.matches("(?i)^[a-z][a-z0-9+.-]*://.*")) {
            if (target.contains(" ") || !target.matches("^[^\\s/]+\\.[a-zA-Z]{2,}(/.*)?$")) {
                target = "https://www.google.com/search?q=" + Uri.encode(target);
            } else {
                target = "https://" + target;
            }
        }
        target = IosgramAdBlock.stripTrackingParams(target);
        stopEdit();
        if (this.webView != null) {
            this.webView.loadUrl(target);
        }
    }

    private boolean handleMainNavigation(Uri uri) {
        if (uri == null) return true;
        final String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if ("http".equals(scheme) || "https".equals(scheme)) {
            final boolean[] forceBrowser = new boolean[1];
            if (!Browser.isInternalUri(uri, forceBrowser) || forceBrowser[0]) {
                final String raw = uri.toString();
                final String cleaned = IosgramAdBlock.stripTrackingParams(raw);
                if (!cleaned.equals(raw) && this.webView != null) {
                    this.webView.loadUrl(cleaned);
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
                        if (this.webView != null) {
                            this.webView.loadUrl(IosgramAdBlock.stripTrackingParams(fallback));
                        }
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

    private void showProtectionMenu(View anchor) {
        final String host = this.currentPageHost;
        final int pageCount = IosgramAdBlock.pageBlockedCount();
        final boolean allowed = IosgramAdBlock.isHostAllowed(host);
        final ItemOptions opts = ItemOptions.makeOptions(this, anchor);
        if (!TextUtils.isEmpty(host)) {
            opts.add(
                allowed ? R.drawable.ios_chat_context_menu_check : R.drawable.ios_chat_list_proxyshieldicon,
                allowed
                    ? IosgramConfig.t("Включить защиту для " + host, "Enable Protection for " + host)
                    : IosgramConfig.t("Отключить защиту для " + host, "Pause Protection for " + host),
                () -> {
                    IosgramAdBlock.setHostAllowed(host, !allowed);
                    IosgramAdBlock.resetPage(host);
                    if (this.webView != null) this.webView.reload();
                    updateShieldIndicator();
                }
            );
        }
        opts.add(
            R.drawable.ios_item_list_icons_noads,
            IosgramConfig.t("На странице заблокировано: " + pageCount, "Blocked on page: " + pageCount),
            () -> {}
        );
        opts.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        opts.show();
    }

    private void showMenu(View anchor) {
        final ItemOptions opts = ItemOptions.makeOptions(this, anchor);
        if (this.webView != null && this.webView.canGoForward()) {
            opts.add(R.drawable.ios_instant_view_forward, IosgramConfig.t("Вперёд", "Forward"), () -> {
                if (this.webView != null && this.webView.canGoForward()) {
                    this.webView.goForward();
                }
            });
        }
        opts.add(R.drawable.ios_instant_view_share, IosgramConfig.t("Поделиться", "Share"), this::share);
        opts.add(R.drawable.ios_chat_context_menu_copy, IosgramConfig.t("Скопировать ссылку", "Copy Link"), () -> {
            final String url = currentUrl();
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

        final String host = this.currentPageHost;
        if (enabled && !TextUtils.isEmpty(host)) {
            final boolean allowed = IosgramAdBlock.isHostAllowed(host);
            opts.add(
                allowed ? R.drawable.ios_chat_context_menu_check : R.drawable.ios_chat_list_proxyshieldicon,
                allowed
                    ? IosgramConfig.t("Включить AdBlock на этом сайте", "Enable AdBlock on This Site")
                    : IosgramConfig.t("Отключить AdBlock на этом сайте", "Disable AdBlock on This Site"),
                () -> {
                    IosgramAdBlock.setHostAllowed(host, !allowed);
                    IosgramAdBlock.resetPage(host);
                    if (this.webView != null) this.webView.reload();
                    updateShieldIndicator();
                }
            );
        }

        opts.add(R.drawable.ios_chat_context_menu_browser, IosgramConfig.t("Открыть в браузере", "Open in Browser"), this::openExternal);
        opts.setGravity(LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT);
        opts.show();
    }

    private void openSearch() {
        setBottomHidden(false);
        this.searching = true;
        if (this.bottomBg != null) this.bottomBg.setVisibility(View.GONE);
        this.searchBar.setVisibility(View.VISIBLE);
        this.searchBar.bringToFront();
        this.searchField.requestFocus();
        AndroidUtilities.showKeyboard(this.searchField);
        invalidateGlass(true);
    }

    private void closeSearch() {
        this.searching = false;
        AndroidUtilities.hideKeyboard(this.searchField);
        this.searchField.setText("");
        if (this.webView != null) {
            this.webView.clearMatches();
        }
        this.searchBar.setVisibility(View.GONE);
        if (this.bottomBg != null) this.bottomBg.setVisibility(View.VISIBLE);
        invalidateGlass(true);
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
    public void onResume() {
        super.onResume();
        if (this.webView != null) {
            this.webView.onResume();
        }
        if (this.root != null) {
            this.root.post(() -> invalidateGlass(true));
        }
    }

    @Override
    public void onPause() {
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
        if (this.closeBtn != null) this.closeBtn.setGlassFactory(null, null);
        if (this.back != null) this.back.setGlassFactory(null, null);
        if (this.address != null) this.address.setGlassFactory(null, null);
        if (this.moreBtn != null) this.moreBtn.setGlassFactory(null, null);
        if (this.cancelEditBtn != null) this.cancelEditBtn.setGlassFactory(null, null);
        if (this.searchCapsule != null) this.searchCapsule.setGlassFactory(null, null);
        if (this.searchDoneBtn != null) this.searchDoneBtn.setGlassFactory(null, null);
        super.onFragmentDestroy();
        if (this.webView != null) {
            try {
                this.webView.stopLoading();
                final ViewGroup parent = (ViewGroup) this.webView.getParent();
                if (parent != null) parent.removeView(this.webView);
                this.webView.destroy();
            } catch (Throwable ignore) {
            }
            this.webView = null;
        }
    }
}
