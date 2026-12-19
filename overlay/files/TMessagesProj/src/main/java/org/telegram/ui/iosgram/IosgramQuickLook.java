package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * F9 «Просмотр» — an in-app Quick Look in the iOS style: glass ✕ / title capsule / ⋯ over the content, find in text,
 * share / open with / save to Downloads / copy text. Content pages come from {@link IosgramQuickLookContent}.
 */
public class IosgramQuickLook extends BaseFragment {

    public static final String KEY_OPENED = "quicklook_opened";

    private final File file;
    private final String name;
    private final String mime;
    private int type;

    private FrameLayout root;
    private WebView webView;
    private RadialProgressView spinner;
    private FrameLayout topBar;
    private IosgramViewerChrome.GlassButton moreButton;
    private LinearLayout searchBar;
    private EditText searchField;
    private TextView searchCount;
    private IosgramQuickLookContent.Page page;
    private volatile byte[] currentHtmlBytes;
    private final ConcurrentHashMap<Integer, File> pdfPageFiles = new ConcurrentHashMap<>();
    private boolean searching;

    private DispatchQueue pdfQueue;
    private PdfRenderer pdfRenderer;
    private ParcelFileDescriptor pdfFd;

    /** Opens the viewer over the current screen. */
    public static boolean open(File f, String name, String mime) {
        if (f == null || !f.exists()) return false;
        final BaseFragment last = LaunchActivity.getLastFragment();
        if (last == null || last.getParentActivity() == null) return false;
        IosgramConfig.prefs().edit().putBoolean(KEY_OPENED, true).apply();
        return last.presentFragment(new IosgramQuickLook(f, name, mime));
    }

    /** Whether the viewer can show this file instead of an external app (used by the «open files inside» switch). */
    public static boolean handlesExternally(File f, String name, String mime) {
        if (f == null || !f.exists()) return false;
        final int type = IosgramQuickLookContent.detect(f, name, mime);
        // APK installs stay with the system installer; unknown binary files get a bounded hex preview.
        return type != IosgramQuickLookContent.TYPE_UNKNOWN && type != IosgramQuickLookContent.TYPE_APK;
    }

    public IosgramQuickLook(File file, String name, String mime) {
        this.file = file;
        this.name = TextUtils.isEmpty(name) ? file.getName() : name;
        this.mime = mime;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public boolean isLightStatusBar() {
        return !IosgramViewerChrome.dark();
    }

    @Override
    public boolean isSwipeBackEnabled(android.view.MotionEvent event) {
        // 32a User Req #3: never close QuickLook on horizontal swipe so wide Markdown tables & code scroll safely
        return false;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (webView != null) {
            try {
                webView.stopLoading();
                ((ViewGroup) webView.getParent()).removeView(webView);
                webView.destroy();
            } catch (Throwable ignore) {
            }
            webView = null;
        }
        if (pdfQueue != null) {
            final DispatchQueue q = pdfQueue;
            q.postRunnable(() -> {
                try {
                    if (pdfRenderer != null) pdfRenderer.close();
                    if (pdfFd != null) pdfFd.close();
                } catch (Throwable ignore) {
                }
                q.recycle();
            });
        }
        currentHtmlBytes = null;
        pdfPageFiles.clear();
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    public View createView(Context context) {
        actionBar.setAddToContainer(false);
        root = new FrameLayout(context);
        root.setBackgroundColor(IosgramViewerChrome.background());
        fragmentView = root;

        final boolean dark = org.telegram.ui.ActionBar.Theme.isCurrentThemeDark();
        webView = new WebView(dark ? new android.view.ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault) : context);
        webView.setBackgroundColor(IosgramViewerChrome.background());
        final WebSettings s = webView.getSettings();
        try {
            if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.ALGORITHMIC_DARKENING)) {
                androidx.webkit.WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, dark);
            } else if (dark && androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.FORCE_DARK)) {
                androidx.webkit.WebSettingsCompat.setForceDark(s, androidx.webkit.WebSettingsCompat.FORCE_DARK_ON);
            }
        } catch (Throwable ignore) {
        }
        // 32b FORK-02: disable universal/file-from-file access; enable local file access only when loading trusted PDF/image URLs
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setDomStorageEnabled(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (request == null || request.getUrl() == null) return null;
                final WebResourceResponse resp = interceptLocalAsset(request.getUrl(), request.getRequestHeaders());
                return resp != null ? resp : super.shouldInterceptRequest(view, request);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUrl(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(Uri.parse(url));
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                spinner.setVisibility(View.GONE);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    spinner.setVisibility(View.GONE);
                }
            }
        });
        webView.setFindListener((activeMatchOrdinal, numberOfMatches, isDoneCounting) -> {
            if (searchCount == null) return;
            if (searchField != null && searchField.getText().length() == 0) {
                searchCount.setText("");
            } else if (numberOfMatches == 0) {
                searchCount.setText(isDoneCounting ? t("нет", "none") : "");
            } else {
                searchCount.setText((activeMatchOrdinal + 1) + t(" из ", " of ") + numberOfMatches);
            }
        });
        root.addView(webView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        spinner = new RadialProgressView(context);
        spinner.setSize(dp(28));
        spinner.setProgressColor(IosgramViewerChrome.secondary());
        root.addView(spinner, LayoutHelper.createFrame(44, 44, Gravity.CENTER));

        buildTopBar(context);
        // 32c UIB-20: dynamically reapply system bar + 3-button nav + cutout insets on screen rotation
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int iTop, iBot, iLeft, iRight;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                final android.graphics.Insets sys = insets.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                iTop = sys.top;
                iBot = sys.bottom;
                iLeft = sys.left;
                iRight = sys.right;
            } else {
                iTop = insets.getSystemWindowInsetTop();
                iBot = insets.getSystemWindowInsetBottom();
                iLeft = insets.getSystemWindowInsetLeft();
                iRight = insets.getSystemWindowInsetRight();
            }
            if (topBar != null) {
                final FrameLayout.LayoutParams tlp = (FrameLayout.LayoutParams) topBar.getLayoutParams();
                tlp.topMargin = iTop + dp(2);
                tlp.leftMargin = iLeft;
                tlp.rightMargin = iRight;
                topBar.setLayoutParams(tlp);
            }
            if (searchBar != null) {
                final FrameLayout.LayoutParams slp = (FrameLayout.LayoutParams) searchBar.getLayoutParams();
                slp.topMargin = iTop + dp(2);
                slp.leftMargin = iLeft;
                slp.rightMargin = iRight;
                searchBar.setLayoutParams(slp);
            }
            if (webView != null) {
                final FrameLayout.LayoutParams wlp = (FrameLayout.LayoutParams) webView.getLayoutParams();
                wlp.leftMargin = iLeft;
                wlp.rightMargin = iRight;
                wlp.bottomMargin = iBot;
                webView.setLayoutParams(wlp);
            }
            return insets;
        });
        load();
        return root;
    }

    private int topInset() {
        return AndroidUtilities.statusBarHeight;
    }

    private void buildTopBar(Context context) {
        topBar = new FrameLayout(context);
        topBar.setClipChildren(false);
        topBar.setClipToPadding(false);
        final IosgramViewerChrome.GlassButton close = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.CLOSE);
        close.setContentDescription(t("Закрыть", "Close"));
        close.setOnClickListener(v -> finishFragment());
        topBar.addView(close, LayoutHelper.createFrame(52, 52, Gravity.LEFT | Gravity.CENTER_VERTICAL, 8, 0, 0, 0));

        final IosgramViewerChrome.GlassCapsule pill = new IosgramViewerChrome.GlassCapsule(context);
        pill.setOrientation(LinearLayout.VERTICAL);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(20), dp(6), dp(20), dp(6));
        final TextView title = IosgramViewerChrome.title(context);
        title.setText(name);
        pill.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));
        final TextView sub = IosgramViewerChrome.subtitle(context);
        sub.setText(IosgramQuickLookContent.typeName(IosgramQuickLookContent.detect(file, name, mime), name) + ", " + AndroidUtilities.formatFileSize(file.length()));
        pill.addView(sub, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));
        topBar.addView(pill, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 52, Gravity.CENTER, 64, 0, 64, 0));

        moreButton = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.MORE);
        moreButton.setContentDescription(t("Ещё", "More"));
        moreButton.setOnClickListener(v -> showMenu());
        topBar.addView(moreButton, LayoutHelper.createFrame(52, 52, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 8, 0));
        root.addView(topBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 56, Gravity.TOP, 0, 0, 0, 0));
        ((FrameLayout.LayoutParams) topBar.getLayoutParams()).topMargin = topInset() + dp(2);

        // find-in-page bar (replaces the title bar while searching)
        searchBar = new LinearLayout(context);
        searchBar.setClipChildren(false);
        searchBar.setClipToPadding(false);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setVisibility(View.GONE);
        final IosgramViewerChrome.GlassCapsule field = new IosgramViewerChrome.GlassCapsule(context);
        field.setOrientation(LinearLayout.HORIZONTAL);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setPadding(dp(16), dp(4), dp(6), dp(4));
        searchField = new EditText(context);
        searchField.setBackground(null);
        searchField.setSingleLine(true);
        searchField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        searchField.setTypeface(IosFonts.regular());
        searchField.setTextColor(IosgramViewerChrome.label());
        searchField.setHintTextColor(IosgramViewerChrome.secondary());
        searchField.setHint(t("Найти на странице", "Find on Page"));
        searchField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchField.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchField.setPadding(0, 0, 0, 0);
        searchField.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                if (webView != null) webView.findAllAsync(s.toString());
                if (s.length() == 0) searchCount.setText("");
            }
        });
        searchField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER) {
                if (webView != null) webView.findNext(true);
                return true;
            }
            return false;
        });
        field.addView(searchField, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));
        searchCount = IosgramViewerChrome.text(context, 14, IosFonts.regular(), IosgramViewerChrome.secondary());
        field.addView(searchCount, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 6, 0, 2, 0));
        final IosgramViewerChrome.GlassButton up = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.UP).plain();
        up.setOnClickListener(v -> {
            if (webView != null) webView.findNext(false);
        });
        field.addView(up, LayoutHelper.createLinear(40, 40, Gravity.CENTER_VERTICAL));
        final IosgramViewerChrome.GlassButton down = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.DOWN).plain();
        down.setOnClickListener(v -> {
            if (webView != null) webView.findNext(true);
        });
        field.addView(down, LayoutHelper.createLinear(40, 40, Gravity.CENTER_VERTICAL));
        searchBar.addView(field, LayoutHelper.createLinear(0, 56, 1f, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));
        final IosgramViewerChrome.GlassButton done = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.CHECK);
        done.setContentDescription(t("Готово", "Done"));
        done.setOnClickListener(v -> closeSearch());
        searchBar.addView(done, LayoutHelper.createLinear(52, 52, Gravity.CENTER_VERTICAL, 2, 0, 8, 0));
        root.addView(searchBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 56, Gravity.TOP));
        ((FrameLayout.LayoutParams) searchBar.getLayoutParams()).topMargin = topInset() + dp(2);
    }

    private void load() {
        type = IosgramQuickLookContent.detect(file, name, mime);
        final float density = AndroidUtilities.density;
        final int topPx = Math.round((topInset() + dp(64)) / density);
        final int bottomPx = Math.round((AndroidUtilities.navigationBarHeight + dp(16)) / density);
        final boolean dark = IosgramViewerChrome.dark();
        final String css = IosgramQuickLookContent.css(dark, topPx, bottomPx, IosColors.accent());
        Utilities_globalQueue(() -> {
            IosgramQuickLookContent.Page p = null;
            Throwable error = null;
            try {
                p = IosgramQuickLookContent.build(file, name, type, css, dark);
            } catch (Throwable e) {
                FileLog.e(e);
                error = e;
            }
            if (p == null) {
                try {
                    p = IosgramQuickLookContent.binaryFallback(file, name, type, css, error != null);
                } catch (Throwable e2) {
                    FileLog.e(e2);
                    p = unknownPage(css, true);
                }
            }
            final IosgramQuickLookContent.Page fp = p;
            AndroidUtilities.runOnUIThread(() -> show(fp));
        });
    }

    private static void Utilities_globalQueue(Runnable r) {
        org.telegram.messenger.Utilities.globalQueue.postRunnable(r);
    }

    private IosgramQuickLookContent.Page unknownPage(String css, boolean failed) {
        final IosgramQuickLookContent.Page p = new IosgramQuickLookContent.Page();
        final String e = IosgramQuickLookContent.ext(name).toUpperCase(Locale.ROOT);
        final String btn = "display:block;width:100%;max-width:360px;margin:10px auto 0;height:50px;border:0;border-radius:25px;font:600 17px -apple-system,system-ui,sans-serif;";
        p.html = IosgramQuickLookContent.frame(css, "<div class=\"hero\" style=\"padding-top:60px\"><div class=\"big\">" + IosgramQuickLookContent.esc(e.isEmpty() ? "?" : e)
            + "</div><h1>" + IosgramQuickLookContent.esc(name) + "</h1><p>" + IosgramQuickLookContent.esc(IosgramQuickLookContent.typeName(type, name) + ", " + AndroidUtilities.formatFileSize(file.length()))
            + "</p><p style=\"margin-top:14px\">" + IosgramQuickLookContent.esc(failed ? t("Не удалось показать содержимое этого файла.", "Couldn’t show the contents of this file.")
            : t("Предпросмотр для этого типа файлов недоступен.", "No preview is available for this kind of file."))
            + "</p></div><div style=\"padding:20px 24px\"><button style=\"" + btn + "background:var(--acc);color:#fff\" onclick=\"Ql.openWith()\">"
            + IosgramQuickLookContent.esc(t("Открыть в другом приложении", "Open in Another App")) + "</button><button style=\"" + btn + "background:var(--fill);color:var(--acc)\" onclick=\"Ql.share()\">"
            + IosgramQuickLookContent.esc(t("Поделиться", "Share")) + "</button></div>", null);
        p.searchable = false;
        p.javascript = true;
        p.nativeBridge = true;
        return p;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void show(IosgramQuickLookContent.Page p) {
        if (webView == null) return;
        page = p;
        pdfPageFiles.clear();
        currentHtmlBytes = p.html != null ? p.html.getBytes(StandardCharsets.UTF_8) : null;
        webView.removeJavascriptInterface("Ql");
        webView.removeJavascriptInterface("Pdf");
        if (p.javascript && p.nativeBridge) {
            webView.addJavascriptInterface(new Bridge(), "Ql");
            webView.addJavascriptInterface(new PdfBridge(), "Pdf");
        }
        final WebSettings s = webView.getSettings();
        // Serve local fonts/images/audio/video/PDF pages strictly through https://ql.iosgram.local/ in shouldInterceptRequest
        // so file:// access stays disabled for security while @font-face and media avoid Chromium opaque-origin CORS blocks.
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setJavaScriptEnabled(p.javascript);
        s.setSupportZoom(true);
        final boolean directDoc = p.allowDirectDoc && p.assetFile != null;
        s.setLoadWithOverviewMode(directDoc || p.url != null);
        s.setUseWideViewPort(directDoc || p.url != null);
        if (p.pdf != null) {
            pdfQueue = new DispatchQueue("iosgramPdf");
            pdfQueue.postRunnable(() -> {
                try {
                    pdfFd = ParcelFileDescriptor.open(p.pdf, ParcelFileDescriptor.MODE_READ_ONLY);
                    pdfRenderer = new PdfRenderer(pdfFd);
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            });
        }
        if (directDoc) {
            webView.loadUrl(IosgramQuickLookContent.DOC_URL);
        } else if (p.url != null) {
            s.setAllowFileAccess(true);
            webView.loadUrl(p.url);
        } else if (currentHtmlBytes != null) {
            webView.loadUrl(IosgramQuickLookContent.INDEX_URL);
        } else {
            spinner.setVisibility(View.GONE);
        }
    }

    private WebResourceResponse interceptLocalAsset(Uri uri, Map<String, String> headers) {
        if (uri == null || !"https".equalsIgnoreCase(uri.getScheme())
            || !IosgramQuickLookContent.ASSET_HOST.equalsIgnoreCase(uri.getHost())) {
            return null;
        }
        final String path = uri.getPath();
        final IosgramQuickLookContent.Page p = page;
        if (p == null || path == null) {
            return emptyResponse(404, "Not Found");
        }
        if ("/index.html".equals(path)) {
            final byte[] html = currentHtmlBytes;
            if (html == null) return emptyResponse(404, "Not Found");
            final Map<String, String> rh = new HashMap<>();
            rh.put("Cache-Control", "no-store");
            return new WebResourceResponse("text/html", "utf-8", 200, "OK", rh, new ByteArrayInputStream(html));
        }
        if ("/doc".equals(path) && p.allowDirectDoc && p.assetFile != null && p.assetFile.isFile()) {
            final Map<String, String> extra = new HashMap<>();
            extra.put("Content-Security-Policy", "script-src 'none'; object-src 'none'; base-uri 'none'");
            return serveFile(p.assetFile, p.assetMime != null ? p.assetMime : "text/html", headers, extra);
        }
        if ("/asset".equals(path) && p.assetFile != null && p.assetFile.isFile()) {
            final Map<String, String> extra = new HashMap<>();
            extra.put("Access-Control-Allow-Origin", "*");
            return serveFile(p.assetFile, p.assetMime != null ? p.assetMime : "application/octet-stream", headers, extra);
        }
        if ("/font-fallback.png".equals(path) && p.fontFallback && p.assetFile != null && p.assetFile.isFile()) {
            final byte[] png = IosgramQuickLookContent.renderNativeFontFallbackPng(p.assetFile, IosgramViewerChrome.dark());
            if (png == null) return emptyResponse(404, "Not Found");
            final Map<String, String> rh = new HashMap<>();
            rh.put("Cache-Control", "no-store");
            rh.put("Access-Control-Allow-Origin", "*");
            return new WebResourceResponse("image/png", null, 200, "OK", rh, new ByteArrayInputStream(png));
        }
        if (path.startsWith("/pdf/")) {
            try {
                final int idx = Integer.parseInt(path.substring(5));
                final File out = pdfPageFiles.get(idx);
                if (out != null && out.isFile()) {
                    return serveFile(out, "image/jpeg", headers, null);
                }
            } catch (Throwable ignore) {
            }
        }
        return emptyResponse(404, "Not Found");
    }

    private static WebResourceResponse emptyResponse(int status, String reason) {
        return new WebResourceResponse("text/plain", "utf-8", status, reason, Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
    }

    private static WebResourceResponse serveFile(File f, String mimeType, Map<String, String> reqHeaders, Map<String, String> extraHeaders) {
        try {
            final long total = f.length();
            final Map<String, String> rh = new HashMap<>();
            rh.put("Cache-Control", "no-store");
            rh.put("Accept-Ranges", "bytes");
            if (extraHeaders != null) rh.putAll(extraHeaders);
            final String encoding = mimeType.startsWith("text/") || mimeType.contains("svg") ? "utf-8" : null;
            String range = null;
            if (reqHeaders != null) {
                for (Map.Entry<String, String> e : reqHeaders.entrySet()) {
                    if ("range".equalsIgnoreCase(e.getKey())) {
                        range = e.getValue();
                        break;
                    }
                }
            }
            if (range != null && range.startsWith("bytes=") && total > 0) {
                final String spec = range.substring(6).trim();
                final int comma = spec.indexOf(',');
                final String first = comma >= 0 ? spec.substring(0, comma).trim() : spec;
                final int dash = first.indexOf('-');
                if (dash >= 0) {
                    long start = 0;
                    long end = total - 1;
                    final String sPart = first.substring(0, dash).trim();
                    final String ePart = first.substring(dash + 1).trim();
                    if (sPart.isEmpty() && !ePart.isEmpty()) {
                        final long suffix = Long.parseLong(ePart);
                        start = Math.max(0, total - suffix);
                    } else if (!sPart.isEmpty()) {
                        start = Long.parseLong(sPart);
                        if (!ePart.isEmpty()) end = Math.min(total - 1, Long.parseLong(ePart));
                    }
                    if (start < 0 || start >= total || end < start) {
                        rh.put("Content-Range", "bytes */" + total);
                        return new WebResourceResponse("text/plain", "utf-8", 416, "Range Not Satisfiable", rh, new ByteArrayInputStream(new byte[0]));
                    }
                    final long len = end - start + 1;
                    rh.put("Content-Range", "bytes " + start + "-" + end + "/" + total);
                    rh.put("Content-Length", String.valueOf(len));
                    return new WebResourceResponse(mimeType, encoding, 206, "Partial Content", rh, new BoundedFileInputStream(f, start, len));
                }
            }
            rh.put("Content-Length", String.valueOf(total));
            return new WebResourceResponse(mimeType, encoding, 200, "OK", rh, new FileInputStream(f));
        } catch (Throwable e) {
            FileLog.e(e);
            return emptyResponse(500, "Internal Error");
        }
    }

    private static final class BoundedFileInputStream extends InputStream {
        private final RandomAccessFile raf;
        private long remaining;

        BoundedFileInputStream(File file, long offset, long length) throws IOException {
            this.raf = new RandomAccessFile(file, "r");
            this.raf.seek(offset);
            this.remaining = length;
        }

        @Override
        public int read() throws IOException {
            if (remaining <= 0) return -1;
            final int b = raf.read();
            if (b >= 0) remaining--;
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (remaining <= 0) return -1;
            final int toRead = (int) Math.min(len, remaining);
            final int n = raf.read(b, off, toRead);
            if (n > 0) remaining -= n;
            return n;
        }

        @Override
        public void close() throws IOException {
            raf.close();
        }
    }

    private boolean handleUrl(Uri uri) {
        if (uri == null) return true;
        final String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (scheme.equals("https") && IosgramQuickLookContent.ASSET_HOST.equalsIgnoreCase(uri.getHost())) {
            final String p = uri.getPath();
            return !"/index.html".equals(p) && !"/doc".equals(p);
        }
        if (scheme.equals("file") || scheme.equals("data") || scheme.equals("about") || scheme.equals("javascript")) {
            return false; // in-document navigation of exported / local pages
        }
        if (scheme.equals("http") || scheme.equals("https")) {
            if (IosgramConfig.inAppBrowser()) {
                IosgramBrowser.open(uri.toString());
            } else {
                Browser.openUrl(getParentActivity(), uri);
            }
            return true;
        }
        try {
            final Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            getParentActivity().startActivity(intent);
        } catch (Throwable ignore) {
        }
        return true;
    }

    // ---- menu -----------------------------------------------------------------------------------------------------

    private void showMenu() {
        final ItemOptions o = ItemOptions.makeOptions(this, moreButton);
        o.add(R.drawable.msg_share, t("Поделиться", "Share"), this::share);
        o.add(R.drawable.msg_openin, t("Открыть в другом приложении", "Open in Another App"), this::openWith);
        o.add(R.drawable.msg_download, t("Сохранить в «Загрузки»", "Save to Downloads"), this::saveToDownloads);
        if (page != null && page.searchable) {
            o.add(R.drawable.msg_search, t("Найти на странице", "Find on Page"), this::openSearch);
        }
        if (page != null && !TextUtils.isEmpty(page.plainText)) {
            o.add(R.drawable.msg_copy, t("Скопировать текст", "Copy Text"), () -> {
                AndroidUtilities.addToClipboard(page.plainText);
            });
        }
        o.setGravity(Gravity.RIGHT);
        o.show();
    }

    private Uri shareUri() {
        File f = file;
        if (AndroidUtilities.isInternalUri(Uri.fromFile(f))) {
            f = copyToShareable();
        }
        return FileProvider.getUriForFile(getParentActivity(), ApplicationLoader.getApplicationId() + ".provider", f);
    }

    /** App-internal files (/data/data) are copied to the external cache before they leave the app. */
    private File copyToShareable() {
        try {
            File base = ApplicationLoader.applicationContext.getExternalCacheDir();
            if (base == null) return file;
            final File dir = new File(base, "iosgram_share");
            dir.mkdirs();
            final File out = new File(dir, name.replaceAll("[\\\\/:*?\"<>|]", "_"));
            try (FileInputStream in = new FileInputStream(file); FileOutputStream os = new FileOutputStream(out)) {
                final byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            }
            return out;
        } catch (Throwable e) {
            FileLog.e(e);
            return file;
        }
    }

    private String mimeType() {
        String m = mime;
        if (TextUtils.isEmpty(m)) {
            m = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(IosgramQuickLookContent.ext(name));
        }
        return TextUtils.isEmpty(m) ? "*/*" : m;
    }

    private void share() {
        try {
            final Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType(mimeType());
            intent.putExtra(Intent.EXTRA_STREAM, shareUri());
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getParentActivity().startActivity(Intent.createChooser(intent, t("Поделиться", "Share")));
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void openWith() {
        try {
            final Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(shareUri(), mimeType());
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getParentActivity().startActivity(Intent.createChooser(intent, t("Открыть в…", "Open with…")));
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void saveToDownloads() {
        File f = file;
        if (AndroidUtilities.isInternalUri(Uri.fromFile(f))) f = copyToShareable();
        MediaController.saveFile(f.getAbsolutePath(), getParentActivity(), 2, name, mimeType(), uri -> {
            if (uri != null && getParentActivity() != null) {
                org.telegram.ui.Components.BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_download, t("Сохранено в «Загрузки»", "Saved to Downloads")).show();
            }
        }, true);
    }

    private void openSearch() {
        searching = true;
        topBar.setVisibility(View.GONE);
        searchBar.setVisibility(View.VISIBLE);
        searchField.requestFocus();
        AndroidUtilities.showKeyboard(searchField);
    }

    private void closeSearch() {
        searching = false;
        AndroidUtilities.hideKeyboard(searchField);
        searchField.setText("");
        if (webView != null) webView.clearMatches();
        searchBar.setVisibility(View.GONE);
        topBar.setVisibility(View.VISIBLE);
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (searching) {
            if (invoked) closeSearch();
            return false;
        }
        return super.onBackPressed(invoked);
    }

    // ---- JS bridge ------------------------------------------------------------------------------------------------

    private class Bridge {
        @JavascriptInterface
        public void openWith() {
            AndroidUtilities.runOnUIThread(IosgramQuickLook.this::openWith);
        }

        @JavascriptInterface
        public void share() {
            AndroidUtilities.runOnUIThread(IosgramQuickLook.this::share);
        }

        /** #68 H2.1: a file inside the archive → unpacked into the cache and opened in a new viewer. */
        @JavascriptInterface
        public void openEntry(String path) {
            if (path == null || path.contains("..")) return;
            org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
                File out = null;
                try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file)) {
                    final java.util.zip.ZipEntry e = zip.getEntry(path);
                    if (e == null || e.isDirectory()) return;
                    if (e.getSize() > 300L * 1024 * 1024) {
                        AndroidUtilities.runOnUIThread(() -> org.telegram.ui.Components.BulletinFactory.of(IosgramQuickLook.this)
                            .createSimpleBulletin(R.raw.error, IosgramConfig.t("Файл слишком большой для просмотра", "The file is too large to preview")).show());
                        return;
                    }
                    final File dir = new File(AndroidUtilities.getCacheDir(), "iosgram_zip/" + Math.abs((file.getAbsolutePath() + file.length() + file.lastModified()).hashCode()));
                    String base = path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1).replaceAll("[\\\\/:*?\"<>|]", "_");
                    if (base.isEmpty() || ".".equals(base) || "..".equals(base)) base = "file";
                    out = new File(new File(dir, String.valueOf(Math.abs(path.hashCode()))), base);
                    if (!out.getCanonicalPath().startsWith(dir.getCanonicalPath() + File.separator)) return;
                    if (!out.exists() || out.length() != e.getSize()) {
                        out.getParentFile().mkdirs();
                        try (java.io.InputStream in = zip.getInputStream(e); java.io.FileOutputStream os = new java.io.FileOutputStream(out)) {
                            final byte[] buf = new byte[64 * 1024];
                            int n;
                            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                        }
                    }
                } catch (Throwable t) {
                    org.telegram.messenger.FileLog.e(t);
                    out = null;
                }
                final File result = out;
                AndroidUtilities.runOnUIThread(() -> {
                    if (result == null) {
                        org.telegram.ui.Components.BulletinFactory.of(IosgramQuickLook.this).createSimpleBulletin(R.raw.error,
                            IosgramConfig.t("Не удалось распаковать файл", "Couldn't unpack the file")).show();
                        return;
                    }
                    presentFragment(new IosgramQuickLook(result, result.getName(), null));
                });
            });
        }
    }

    private class PdfBridge {
        @JavascriptInterface
        public void render(int index) {
            if (pdfQueue == null) return;
            pdfQueue.postRunnable(() -> {
                if (pdfRenderer == null || index < 0 || index >= pdfRenderer.getPageCount()) return;
                try {
                    final File dir = new File(AndroidUtilities.getCacheDir(), "iosgram_pdf");
                    dir.mkdirs();
                    final File out = new File(dir, Math.abs((file.getAbsolutePath() + file.length() + file.lastModified()).hashCode()) + "_" + index + ".jpg");
                    if (!out.exists()) {
                        final PdfRenderer.Page pg = pdfRenderer.openPage(index);
                        final int w = Math.min(1700, Math.round(AndroidUtilities.displaySize.x * 1.6f));
                        final int h = Math.max(1, Math.round(w * pg.getHeight() / (float) Math.max(1, pg.getWidth())));
                        final Bitmap b = Bitmap.createBitmap(w, Math.min(h, w * 6), Bitmap.Config.ARGB_8888);
                        new Canvas(b).drawColor(Color.WHITE);
                        pg.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        pg.close();
                        try (FileOutputStream fos = new FileOutputStream(out)) {
                            b.compress(Bitmap.CompressFormat.JPEG, 86, fos);
                        }
                        b.recycle();
                    }
                    pdfPageFiles.put(index, out);
                    final String url = IosgramQuickLookContent.ASSET_BASE + "pdf/" + index;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (webView != null) webView.evaluateJavascript("setPage(" + index + ",'" + url + "')", null);
                    });
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            });
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (webView != null) {
            webView.onResume();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (webView != null) {
            webView.onPause();
        }
    }

}
