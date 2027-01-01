package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.http.SslCertificate;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Modular Safari-parity UI sheets and overlays for {@link IosgramBrowser}:
 * SSL connection info, Aa text-zoom/page settings, XSS-safe native Reader Mode,
 * Bookmarks / Reading List / History manager, and Tab Switcher.
 */
final class IosgramBrowserExtras {

    static final int[] ZOOM_LEVELS = {75, 85, 100, 115, 130, 150};

    static final class TabEntry {
        String url;
        String title;
        Bundle state;
        boolean desktop;
        boolean isPrivate;
        int zoom;
        Bitmap thumb;

        TabEntry(String url, String title, boolean desktop, int zoom) {
            this(url, title, desktop, zoom, false);
        }

        TabEntry(String url, String title, boolean desktop, int zoom, boolean isPrivate) {
            this.url = url;
            this.title = title != null ? title : "";
            this.desktop = desktop;
            this.zoom = zoom;
            this.isPrivate = isPrivate;
        }

        void recycleThumb() {
            if (thumb != null) {
                if (!thumb.isRecycled()) {
                    thumb.recycle();
                }
                thumb = null;
            }
        }

        String displayTitle() {
            if (!TextUtils.isEmpty(title)) {
                return title;
            }
            return IosgramBrowserStore.hostOf(url);
        }
    }

    interface UrlCallback {
        void onUrl(String url);
    }

    interface TabCallbacks {
        void onSelect(int index);
        void onClose(int index);
        void onNewTab();
        void onNewPrivateTab();
        void onCloseAll();
    }

    interface PageSettingsCallbacks {
        void onZoom(int zoom);
        void onReader();
        void onToggleDesktop();
        void onToggleSiteAdBlock();
        void onSearchEngine(int index);
        void onClearSiteData();
    }

    interface ConnectionCallbacks {
        void onOpenProtection();
        void onCopyLink();
    }

    private IosgramBrowserExtras() {
    }

    // ---- Reader Mode JS extractor (returns JSON string of plain text nodes; zero raw HTML rendering) ----

    static final String READER_EXTRACT_JS =
        "(function(){" +
        "try{" +
        "var root=document.querySelector('article')||document.querySelector('[role=main]')||document.querySelector('main')||document.body;" +
        "if(!root)return '';" +
        "var titleEl=document.querySelector('article h1,main h1,h1');" +
        "var title=(titleEl&&titleEl.innerText?titleEl.innerText.trim():'')||document.title||'';" +
        "var metaAuthor=document.querySelector('meta[name=author],meta[property=\"article:author\"]');" +
        "var byline=metaAuthor&&metaAuthor.content?metaAuthor.content.trim():'';" +
        "var blocks=[];" +
        "var nodes=root.querySelectorAll('h2,h3,p,blockquote,li');" +
        "for(var i=0;i<nodes.length&&blocks.length<180;i++){" +
        "var el=nodes[i];" +
        "if(el.closest('nav,header,footer,aside,script,style,noscript,[hidden]'))continue;" +
        "var txt=(el.innerText||'').replace(/\\s+/g,' ').trim();" +
        "if(!txt)continue;" +
        "var tag=el.tagName.toLowerCase();" +
        "if((tag==='p'||tag==='li')&&txt.length<25&&blocks.length>0)continue;" +
        "if(blocks.length>0&&blocks[blocks.length-1].t===txt)continue;" +
        "blocks.push({k:tag,t:txt});" +
        "}" +
        "return JSON.stringify({title:title,byline:byline,blocks:blocks});" +
        "}catch(e){return '';}" +
        "})();";

    static void showReaderView(Context context, FrameLayout root, View[] holder,
                               int insetTop, int insetBottom, int insetLeft, int insetRight,
                               String rawEvalResult, String url, Runnable onClose) {
        final JSONObject data = parseReaderJson(rawEvalResult);
        if (data == null) {
            return;
        }
        final JSONArray blocks = data.optJSONArray("blocks");
        if (blocks == null || blocks.length() == 0) {
            return;
        }
        dismissOverlay(root, holder);

        final int[] paperMode = {Theme.isCurrentThemeDark() ? 2 : 0}; // 0 light, 1 sepia, 2 dark
        final boolean[] useSerif = {true};
        final float[] fontSp = {17.5f};

        final FrameLayout overlay = new FrameLayout(context);
        overlay.setClickable(true);
        overlay.setFocusable(true);

        final ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setClipToPadding(false);
        scroll.setPadding(
            AndroidUtilities.dp(22f) + insetLeft,
            insetTop + AndroidUtilities.dp(22f),
            AndroidUtilities.dp(22f) + insetRight,
            insetBottom + AndroidUtilities.dp(92f)
        );

        final LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);

        final TextView domainView = new TextView(context);
        domainView.setTypeface(IosFonts.medium());
        domainView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        domainView.setText(IosgramBrowserStore.hostOf(url).toUpperCase(Locale.ROOT));
        content.addView(domainView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

        final TextView titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 25f);
        titleView.setLineSpacing(AndroidUtilities.dp(3f), 1.0f);
        final String titleStr = data.optString("title", "");
        titleView.setText(!TextUtils.isEmpty(titleStr) ? titleStr : IosgramBrowserStore.hostOf(url));
        content.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        final String bylineStr = data.optString("byline", "");
        final TextView bylineView = new TextView(context);
        bylineView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        if (!TextUtils.isEmpty(bylineStr)) {
            bylineView.setText(bylineStr);
            content.addView(bylineView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));
        }

        final View divider = new View(context);
        content.addView(divider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 0, 0, 0, 18));

        final TextView[] bodyViews = new TextView[blocks.length()];
        final String[] bodyKinds = new String[blocks.length()];
        for (int i = 0; i < blocks.length(); i++) {
            final JSONObject b = blocks.optJSONObject(i);
            if (b == null) continue;
            final String kind = b.optString("k", "p");
            final String txt = b.optString("t", "");
            if (TextUtils.isEmpty(txt)) continue;
            final TextView tv = new TextView(context);
            tv.setTextIsSelectable(true);
            tv.setText("li".equals(kind) ? ("•  " + txt) : txt);
            tv.setLineSpacing(AndroidUtilities.dp(4.5f), 1.12f);
            bodyKinds[i] = kind;
            bodyViews[i] = tv;
            if ("h2".equals(kind) || "h3".equals(kind)) {
                content.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 16, 0, 8));
            } else if ("blockquote".equals(kind)) {
                tv.setPadding(AndroidUtilities.dp(14f), AndroidUtilities.dp(2f), 0, AndroidUtilities.dp(2f));
                content.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 12));
            } else {
                content.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));
            }
        }

        scroll.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        overlay.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        // Floating Liquid Glass Reader toolbar at bottom
        final LinearLayout barWrap = new LinearLayout(context);
        barWrap.setOrientation(LinearLayout.HORIZONTAL);
        barWrap.setGravity(Gravity.CENTER_VERTICAL);
        barWrap.setPadding(
            AndroidUtilities.dp(12f) + insetLeft,
            AndroidUtilities.dp(4f),
            AndroidUtilities.dp(12f) + insetRight,
            Math.max(insetBottom, AndroidUtilities.dp(8f)) + AndroidUtilities.dp(6f)
        );

        final IosgramViewerChrome.GlassCapsule capsule = new IosgramViewerChrome.GlassCapsule(context);
        capsule.setInsetDp(2f);
        capsule.setOrientation(LinearLayout.HORIZONTAL);
        capsule.setGravity(Gravity.CENTER_VERTICAL);
        capsule.setPadding(AndroidUtilities.dp(8f), AndroidUtilities.dp(2f), AndroidUtilities.dp(8f), AndroidUtilities.dp(2f));

        final TextView smallerBtn = makeReaderChip(context, "A−", 14f);
        final TextView largerBtn = makeReaderChip(context, "A+", 16f);
        final TextView fontBtn = makeReaderChip(context, "Serif", 13.5f);
        final TextView themeBtn = makeReaderChip(context, IosgramConfig.t("Бумага", "Paper"), 13.5f);

        capsule.addView(smallerBtn, LayoutHelper.createLinear(0, 40, 1f, Gravity.CENTER_VERTICAL));
        capsule.addView(largerBtn, LayoutHelper.createLinear(0, 40, 1f, Gravity.CENTER_VERTICAL));
        capsule.addView(fontBtn, LayoutHelper.createLinear(0, 40, 1f, Gravity.CENTER_VERTICAL));
        capsule.addView(themeBtn, LayoutHelper.createLinear(0, 40, 1.2f, Gravity.CENTER_VERTICAL));

        final IosgramViewerChrome.GlassButton closeBtn = new IosgramViewerChrome.GlassButton(context, IosgramViewerChrome.CLOSE);
        closeBtn.setInsetDp(2f);
        closeBtn.setContentDescription(IosgramConfig.t("Закрыть режим чтения", "Close Reader"));
        closeBtn.setOnClickListener(v -> {
            dismissOverlay(root, holder);
            if (onClose != null) onClose.run();
        });

        barWrap.addView(capsule, LayoutHelper.createLinear(0, 48, 1f, Gravity.CENTER_VERTICAL, 0, 0, 4, 0));
        barWrap.addView(closeBtn, LayoutHelper.createLinear(48, 48, Gravity.CENTER_VERTICAL));
        overlay.addView(barWrap, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));

        final Runnable applyStyle = () -> {
            final int bg;
            final int fg;
            final int sub;
            final int divColor;
            if (paperMode[0] == 1) {
                bg = 0xFFF4ECD8;
                fg = 0xFF3A2F22;
                sub = 0xFF7D6E59;
                divColor = 0x223A2F22;
            } else if (paperMode[0] == 2) {
                bg = 0xFF141414;
                fg = 0xFFEBEBEB;
                sub = 0xFF9E9E9E;
                divColor = 0x28FFFFFF;
            } else {
                bg = 0xFFFBFBF8;
                fg = 0xFF1C1C1C;
                sub = 0xFF6E6E6E;
                divColor = 0x1A000000;
            }
            overlay.setBackgroundColor(bg);
            domainView.setTextColor(sub);
            titleView.setTextColor(fg);
            bylineView.setTextColor(sub);
            divider.setBackgroundColor(divColor);
            final Typeface tf = useSerif[0] ? Typeface.SERIF : IosFonts.regular();
            final Typeface tfBold = useSerif[0] ? Typeface.create(Typeface.SERIF, Typeface.BOLD) : IosFonts.semibold();
            titleView.setTypeface(tfBold);
            bylineView.setTypeface(tf);
            fontBtn.setText(useSerif[0] ? "Serif" : "Sans");
            themeBtn.setText(paperMode[0] == 1
                ? IosgramConfig.t("Сепия", "Sepia")
                : (paperMode[0] == 2 ? IosgramConfig.t("Тёмная", "Dark") : IosgramConfig.t("Светлая", "Light")));
            for (int i = 0; i < bodyViews.length; i++) {
                final TextView tv = bodyViews[i];
                if (tv == null) continue;
                final String kind = bodyKinds[i];
                if ("h2".equals(kind)) {
                    tv.setTypeface(tfBold);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, fontSp[0] + 3.5f);
                    tv.setTextColor(fg);
                } else if ("h3".equals(kind)) {
                    tv.setTypeface(tfBold);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, fontSp[0] + 1.5f);
                    tv.setTextColor(fg);
                } else if ("blockquote".equals(kind)) {
                    tv.setTypeface(tf);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, fontSp[0]);
                    tv.setTextColor(sub);
                } else {
                    tv.setTypeface(tf);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, fontSp[0]);
                    tv.setTextColor(fg);
                }
            }
        };

        final IosgramViewerChrome.EdgeBackdrop[] readerBackdrop = new IosgramViewerChrome.EdgeBackdrop[1];
        final boolean[] readerCaptureInFlight = {false};
        final long[] readerLastCaptureMs = {0L};
        final Handler readerHandler = new Handler(Looper.getMainLooper());
        final Runnable[] captureReaderBackdrop = new Runnable[1];
        captureReaderBackdrop[0] = () -> {
            if (readerCaptureInFlight[0] || Build.VERSION.SDK_INT < 26 || IosgramMaterial.isSolid()
                    || !overlay.isAttachedToWindow() || barWrap.getWidth() <= 0) {
                return;
            }
            final long now = android.os.SystemClock.elapsedRealtime();
            if (now - readerLastCaptureMs[0] < 140L) {
                return;
            }
            final Activity activity = AndroidUtilities.findActivity(context);
            final Window window = activity != null ? activity.getWindow() : null;
            if (window == null) return;
            final View decor = window.getDecorView();
            final int dw = decor.getWidth();
            final int dh = decor.getHeight();
            if (dw <= 0 || dh <= 0) return;
            final int[] loc = new int[2];
            barWrap.getLocationInWindow(loc);
            final int bandH = AndroidUtilities.dp(64f);
            final int srcBottom = Math.max(insetTop + AndroidUtilities.dp(24f), Math.min(dh, loc[1]));
            final int srcTop = Math.max(insetTop, srcBottom - bandH);
            if (srcBottom <= srcTop + 8) return;
            final int[] overlayScreen = new int[2];
            overlay.getLocationOnScreen(overlayScreen);
            final int bw = Math.max(24, dw / 6);
            final int bh = Math.max(8, (srcBottom - srcTop) / 6);
            final Bitmap bmp;
            try {
                bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            } catch (Throwable ignore) {
                return;
            }
            readerCaptureInFlight[0] = true;
            readerLastCaptureMs[0] = now;
            try {
                PixelCopy.request(window, new Rect(0, srcTop, dw, srcBottom), bmp, result -> {
                    if (result != PixelCopy.SUCCESS || !overlay.isAttachedToWindow()) {
                        readerCaptureInFlight[0] = false;
                        if (!bmp.isRecycled()) bmp.recycle();
                        return;
                    }
                    Utilities.globalQueue.postRunnable(() -> {
                        try {
                            Utilities.stackBlurBitmap(bmp, Math.max(12, Math.min(28, Math.round(18f * 1.4f))));
                            final IosgramViewerChrome.EdgeBackdrop next =
                                new IosgramViewerChrome.EdgeBackdrop(bmp, dw, overlayScreen[0]);
                            AndroidUtilities.runOnUIThread(() -> {
                                readerCaptureInFlight[0] = false;
                                if (!overlay.isAttachedToWindow()) {
                                    next.recycle();
                                    return;
                                }
                                final IosgramViewerChrome.EdgeBackdrop prev = readerBackdrop[0];
                                readerBackdrop[0] = next;
                                capsule.setEdgeBackdrop(next);
                                closeBtn.setEdgeBackdrop(next);
                                if (prev != null) prev.recycle();
                            });
                        } catch (Throwable ignore) {
                            if (!bmp.isRecycled()) bmp.recycle();
                            AndroidUtilities.runOnUIThread(() -> readerCaptureInFlight[0] = false);
                        }
                    });
                }, readerHandler);
            } catch (Throwable ignore) {
                readerCaptureInFlight[0] = false;
                if (!bmp.isRecycled()) bmp.recycle();
            }
        };
        final Runnable scheduleReaderBackdrop = () -> {
            readerHandler.removeCallbacks(captureReaderBackdrop[0]);
            readerHandler.postDelayed(captureReaderBackdrop[0], 110L);
        };
        final android.view.ViewTreeObserver.OnScrollChangedListener readerScrollListener = scheduleReaderBackdrop::run;
        scroll.getViewTreeObserver().addOnScrollChangedListener(readerScrollListener);
        overlay.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                scheduleReaderBackdrop.run();
            }
            @Override public void onViewDetachedFromWindow(View v) {
                readerHandler.removeCallbacks(captureReaderBackdrop[0]);
                try {
                    if (scroll.getViewTreeObserver().isAlive()) {
                        scroll.getViewTreeObserver().removeOnScrollChangedListener(readerScrollListener);
                    }
                } catch (Throwable ignore) {
                }
                final IosgramViewerChrome.EdgeBackdrop prev = readerBackdrop[0];
                readerBackdrop[0] = null;
                capsule.setEdgeBackdrop(null);
                closeBtn.setEdgeBackdrop(null);
                if (prev != null) prev.recycle();
            }
        });

        smallerBtn.setOnClickListener(v -> {
            fontSp[0] = Math.max(14f, fontSp[0] - 1.5f);
            applyStyle.run();
            scheduleReaderBackdrop.run();
        });
        largerBtn.setOnClickListener(v -> {
            fontSp[0] = Math.min(26f, fontSp[0] + 1.5f);
            applyStyle.run();
            scheduleReaderBackdrop.run();
        });
        fontBtn.setOnClickListener(v -> {
            useSerif[0] = !useSerif[0];
            applyStyle.run();
            scheduleReaderBackdrop.run();
        });
        themeBtn.setOnClickListener(v -> {
            paperMode[0] = (paperMode[0] + 1) % 3;
            applyStyle.run();
            scheduleReaderBackdrop.run();
        });

        applyStyle.run();
        holder[0] = overlay;
        root.addView(overlay, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
    }

    static boolean hasReadableBlocks(String rawEvalResult) {
        final JSONObject data = parseReaderJson(rawEvalResult);
        if (data == null) return false;
        final JSONArray blocks = data.optJSONArray("blocks");
        return blocks != null && blocks.length() > 0;
    }

    private static JSONObject parseReaderJson(String rawEvalResult) {
        if (TextUtils.isEmpty(rawEvalResult) || "null".equals(rawEvalResult)) {
            return null;
        }
        try {
            Object first = new JSONTokener(rawEvalResult).nextValue();
            if (first instanceof String) {
                final String inner = (String) first;
                if (TextUtils.isEmpty(inner)) return null;
                first = new JSONTokener(inner).nextValue();
            }
            if (first instanceof JSONObject) {
                return (JSONObject) first;
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    static void dismissOverlay(FrameLayout root, View[] holder) {
        if (holder != null && holder[0] != null) {
            if (root != null) {
                root.removeView(holder[0]);
            }
            holder[0] = null;
        }
    }

    private static TextView makeReaderChip(Context context, String label, float sizeDp) {
        final TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTypeface(IosFonts.semibold());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp);
        tv.setTextColor(IosgramViewerChrome.label());
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
            AndroidUtilities.dp(16f), 0, Theme.multAlpha(IosgramViewerChrome.label(), 0.10f)
        ));
        return tv;
    }

    // ---- SSL / Connection Info sheet (triggered when tapping the lock icon) ----

    static void showConnectionInfo(BaseFragment fragment, WebView webView, String url,
                                   String host, int blockedCount, ConnectionCallbacks callbacks) {
        final Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        final boolean secure = url != null && url.toLowerCase(Locale.ROOT).startsWith("https://");
        final SslCertificate cert = (secure && webView != null) ? webView.getCertificate() : null;

        final LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(22f), AndroidUtilities.dp(8f), AndroidUtilities.dp(22f), AndroidUtilities.dp(4f));

        final TextView status = new TextView(activity);
        status.setTypeface(IosFonts.semibold());
        status.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        status.setTextColor(secure ? 0xFF34C759 : 0xFFFF3B30);
        status.setText(secure
            ? IosgramConfig.t("Защищённое соединение (HTTPS)", "Secure Connection (HTTPS)")
            : IosgramConfig.t("Незащищённое соединение (HTTP)", "Not Secure (HTTP)"));
        box.addView(status, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        addInfoLine(box, activity, IosgramConfig.t("Сайт", "Website"), !TextUtils.isEmpty(host) ? host : url);
        if (cert != null) {
            final SslCertificate.DName issuedTo = cert.getIssuedTo();
            final SslCertificate.DName issuedBy = cert.getIssuedBy();
            if (issuedTo != null && !TextUtils.isEmpty(issuedTo.getCName())) {
                addInfoLine(box, activity, IosgramConfig.t("Сертификат для", "Issued To"), issuedTo.getCName());
            }
            if (issuedBy != null) {
                final String issuer = !TextUtils.isEmpty(issuedBy.getOName()) ? issuedBy.getOName() : issuedBy.getCName();
                if (!TextUtils.isEmpty(issuer)) {
                    addInfoLine(box, activity, IosgramConfig.t("Выдан", "Issued By"), issuer);
                }
            }
            final Date from = cert.getValidNotBeforeDate();
            final Date to = cert.getValidNotAfterDate();
            if (from != null && to != null) {
                final DateFormat df = DateFormat.getDateInstance(DateFormat.MEDIUM);
                addInfoLine(box, activity, IosgramConfig.t("Действителен", "Valid"), df.format(from) + " — " + df.format(to));
            }
        }
        addInfoLine(
            box,
            activity,
            IosgramConfig.t("Заблокировано трекеров", "Trackers Blocked"),
            String.valueOf(Math.max(0, blockedCount))
        );

        final AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle(IosgramConfig.t("Сведения о соединении", "Connection Info"));
        b.setView(box);
        b.setPositiveButton(IosgramConfig.t("Готово", "Done"), null);
        if (callbacks != null) {
            b.setNeutralButton(IosgramConfig.t("Защита сайта", "Protection"), (d, w) -> callbacks.onOpenProtection());
            b.setNegativeButton(IosgramConfig.t("Копировать", "Copy Link"), (d, w) -> callbacks.onCopyLink());
        }
        fragment.showDialog(b.create());
    }

    private static void addInfoLine(LinearLayout box, Context ctx, String label, String value) {
        if (TextUtils.isEmpty(value)) return;
        final TextView k = new TextView(ctx);
        k.setTypeface(IosFonts.regular());
        k.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
        k.setTextColor(IosgramViewerChrome.secondary());
        k.setText(label);
        box.addView(k, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 1));

        final TextView v = new TextView(ctx);
        v.setTypeface(IosFonts.medium());
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        v.setTextColor(IosgramViewerChrome.label());
        v.setText(value);
        v.setTextIsSelectable(true);
        box.addView(v, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));
    }

    // ---- Safari Aa Page Settings & Protection Sheet ----

    static void showPageSettingsSheet(BaseFragment fragment, String host, int blockedCount,
                                      boolean hostAllowed, boolean desktop, int currentZoom,
                                      PageSettingsCallbacks callbacks) {
        final Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        final boolean dark = Theme.isCurrentThemeDark();
        final LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(20f), AndroidUtilities.dp(6f), AndroidUtilities.dp(20f), AndroidUtilities.dp(8f));

        final TextView zoomHeader = new TextView(activity);
        zoomHeader.setTypeface(IosFonts.semibold());
        zoomHeader.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
        zoomHeader.setTextColor(IosgramViewerChrome.secondary());
        zoomHeader.setText(IosgramConfig.t("Масштаб текста", "Text Size") + " · " + currentZoom + "%");
        box.addView(zoomHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 8));

        final LinearLayout zoomRow = new LinearLayout(activity);
        zoomRow.setOrientation(LinearLayout.HORIZONTAL);
        zoomRow.setGravity(Gravity.CENTER_VERTICAL);
        final AlertDialog[] dlgRef = new AlertDialog[1];
        for (int z : ZOOM_LEVELS) {
            final TextView chip = new TextView(activity);
            chip.setText(z + "%");
            chip.setTypeface(z == currentZoom ? IosFonts.semibold() : IosFonts.regular());
            chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
            chip.setGravity(Gravity.CENTER);
            chip.setTextColor(z == currentZoom ? 0xFFFFFFFF : IosgramViewerChrome.label());
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(AndroidUtilities.dp(10f));
            bg.setColor(z == currentZoom ? IosColors.accent() : (dark ? 0xFF2C2C2C : 0xFFEAEAEA));
            chip.setBackground(bg);
            chip.setOnClickListener(v -> {
                if (callbacks != null) callbacks.onZoom(z);
                if (dlgRef[0] != null) dlgRef[0].dismiss();
            });
            zoomRow.addView(chip, LayoutHelper.createLinear(0, 36, 1f, Gravity.CENTER_VERTICAL, 2, 0, 2, 0));
        }
        box.addView(zoomRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        addSheetAction(box, activity, R.drawable.ios_instant_view_opendocument,
            IosgramConfig.t("Режим чтения", "Show Reader"), null, () -> {
                if (dlgRef[0] != null) dlgRef[0].dismiss();
                if (callbacks != null) callbacks.onReader();
            });
        addSheetAction(box, activity, R.drawable.iosgram_menu_desktop,
            desktop ? IosgramConfig.t("Мобильная версия", "Request Mobile Website") : IosgramConfig.t("Версия для ПК", "Request Desktop Website"),
            null, () -> {
                if (dlgRef[0] != null) dlgRef[0].dismiss();
                if (callbacks != null) callbacks.onToggleDesktop();
            });
        if (!TextUtils.isEmpty(host)) {
            addSheetAction(box, activity,
                hostAllowed ? R.drawable.ios_chat_context_menu_check : R.drawable.ios_wallet_infoshield,
                hostAllowed
                    ? IosgramConfig.t("Включить защиту для " + host, "Enable Protection for " + host)
                    : IosgramConfig.t("Приостановить защиту для " + host, "Pause Protection for " + host),
                IosgramConfig.t("Заблокировано на странице: ", "Blocked on page: ") + Math.max(0, blockedCount),
                () -> {
                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                    if (callbacks != null) callbacks.onToggleSiteAdBlock();
                });
            addSheetAction(box, activity, R.drawable.ios_chat_context_menu_delete,
                IosgramConfig.t("Очистить данные сайта", "Clear Website Data"),
                host,
                () -> {
                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                    if (callbacks != null) callbacks.onClearSiteData();
                });
        }

        final TextView engHeader = new TextView(activity);
        engHeader.setTypeface(IosFonts.semibold());
        engHeader.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
        engHeader.setTextColor(IosgramViewerChrome.secondary());
        engHeader.setText(IosgramConfig.t("Поисковая система", "Search Engine"));
        box.addView(engHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 8));

        final android.widget.HorizontalScrollView engScroll = new android.widget.HorizontalScrollView(activity);
        engScroll.setHorizontalScrollBarEnabled(false);
        final LinearLayout engRow = new LinearLayout(activity);
        engRow.setOrientation(LinearLayout.HORIZONTAL);
        final int curEngine = IosgramBrowserStore.getSearchEngine();
        for (int i = 0; i < IosgramBrowserStore.SEARCH_ENGINE_NAMES.length; i++) {
            final int idx = i;
            final boolean selected = idx == curEngine;
            final TextView chip = new TextView(activity);
            chip.setText(IosgramBrowserStore.SEARCH_ENGINE_NAMES[i]);
            chip.setTypeface(selected ? IosFonts.semibold() : IosFonts.regular());
            chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
            chip.setPadding(AndroidUtilities.dp(12f), AndroidUtilities.dp(8f), AndroidUtilities.dp(12f), AndroidUtilities.dp(8f));
            chip.setTextColor(selected ? 0xFFFFFFFF : IosgramViewerChrome.label());
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(AndroidUtilities.dp(10f));
            bg.setColor(selected ? IosColors.accent() : (dark ? 0xFF2C2C2C : 0xFFEAEAEA));
            chip.setBackground(bg);
            chip.setOnClickListener(v -> {
                IosgramBrowserStore.setSearchEngine(idx);
                if (callbacks != null) callbacks.onSearchEngine(idx);
                if (dlgRef[0] != null) dlgRef[0].dismiss();
            });
            engRow.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));
        }
        engScroll.addView(engRow, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(engScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

        final AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle(!TextUtils.isEmpty(host) ? host : IosgramConfig.t("Настройки страницы", "Page Settings"));
        b.setView(box);
        b.setPositiveButton(IosgramConfig.t("Готово", "Done"), null);
        final AlertDialog dlg = b.create();
        dlgRef[0] = dlg;
        fragment.showDialog(dlg);
    }

    // ---- Bookmarks / Reading List / History Sheet ----

    static void showLibrarySheet(BaseFragment fragment, int initialTab, UrlCallback onOpenUrl) {
        final Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        final boolean dark = Theme.isCurrentThemeDark();
        final int[] activeTab = {Math.max(0, Math.min(2, initialTab))};
        final AlertDialog[] dlgRef = new AlertDialog[1];

        final LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(16f), AndroidUtilities.dp(6f), AndroidUtilities.dp(16f), AndroidUtilities.dp(4f));

        final LinearLayout tabsRow = new LinearLayout(activity);
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);
        tabsRow.setGravity(Gravity.CENTER_VERTICAL);
        final String[] labels = {
            IosgramConfig.t("Закладки", "Bookmarks"),
            IosgramConfig.t("Читать позже", "Reading List"),
            IosgramConfig.t("История", "History")
        };
        final TextView[] tabViews = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            final TextView tv = new TextView(activity);
            tv.setText(labels[i]);
            tv.setSingleLine(true);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
            tv.setGravity(Gravity.CENTER);
            tabViews[i] = tv;
            tabsRow.addView(tv, LayoutHelper.createLinear(0, 34, 1f, Gravity.CENTER_VERTICAL, 2, 0, 2, 0));
        }
        root.addView(tabsRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        final ScrollView scroll = new ScrollView(activity);
        final LinearLayout listBox = new LinearLayout(activity);
        listBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listBox, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, Math.min(AndroidUtilities.dp(340f), AndroidUtilities.displaySize.y / 2)));

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            for (int i = 0; i < 3; i++) {
                final boolean sel = i == activeTab[0];
                tabViews[i].setTypeface(sel ? IosFonts.semibold() : IosFonts.regular());
                tabViews[i].setTextColor(sel ? 0xFFFFFFFF : IosgramViewerChrome.label());
                final GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(AndroidUtilities.dp(17f));
                bg.setColor(sel ? IosColors.accent() : (dark ? 0xFF2C2C2C : 0xFFEAEAEA));
                tabViews[i].setBackground(bg);
            }
            listBox.removeAllViews();
            final List<IosgramBrowserStore.Entry> entries = activeTab[0] == 0
                ? IosgramBrowserStore.getBookmarks()
                : (activeTab[0] == 1 ? IosgramBrowserStore.getReadingList() : IosgramBrowserStore.getHistory());
            if (entries.isEmpty()) {
                final TextView empty = new TextView(activity);
                empty.setTypeface(IosFonts.regular());
                empty.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
                empty.setTextColor(IosgramViewerChrome.secondary());
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(0, AndroidUtilities.dp(36f), 0, AndroidUtilities.dp(36f));
                empty.setText(activeTab[0] == 0
                    ? IosgramConfig.t("Пока нет закладок", "No bookmarks yet")
                    : (activeTab[0] == 1
                        ? IosgramConfig.t("Список для чтения пуст", "Reading list is empty")
                        : IosgramConfig.t("История пуста", "No history yet")));
                listBox.addView(empty, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                return;
            }
            for (IosgramBrowserStore.Entry e : entries) {
                final LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(AndroidUtilities.dp(6f), AndroidUtilities.dp(8f), AndroidUtilities.dp(2f), AndroidUtilities.dp(8f));
                row.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                    AndroidUtilities.dp(10f), 0, Theme.multAlpha(IosgramViewerChrome.label(), 0.08f)
                ));

                final LinearLayout col = new LinearLayout(activity);
                col.setOrientation(LinearLayout.VERTICAL);
                final TextView title = new TextView(activity);
                title.setTypeface(IosFonts.medium());
                title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
                title.setTextColor(IosgramViewerChrome.label());
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.END);
                title.setText(e.displayTitle());
                col.addView(title);

                final TextView sub = new TextView(activity);
                sub.setTypeface(IosFonts.regular());
                sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
                sub.setTextColor(IosgramViewerChrome.secondary());
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.END);
                sub.setText(e.host());
                col.addView(sub);

                row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));

                final ImageView del = new ImageView(activity);
                del.setImageResource(R.drawable.ios_item_list_icons_delete);
                del.setColorFilter(new PorterDuffColorFilter(IosgramViewerChrome.secondary(), PorterDuff.Mode.SRC_IN));
                del.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                del.setContentDescription(IosgramConfig.t("Удалить", "Delete"));
                del.setOnClickListener(v -> {
                    if (activeTab[0] == 0) IosgramBrowserStore.removeBookmark(e.url);
                    else if (activeTab[0] == 1) IosgramBrowserStore.removeReadingList(e.url);
                    else IosgramBrowserStore.removeHistory(e.url);
                    render[0].run();
                });
                row.addView(del, LayoutHelper.createLinear(34, 34, Gravity.CENTER_VERTICAL, 4, 0, 0, 0));

                row.setOnClickListener(v -> {
                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                    if (onOpenUrl != null) onOpenUrl.onUrl(e.url);
                });
                listBox.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            }
            if (activeTab[0] == 2) {
                final TextView clearBtn = new TextView(activity);
                clearBtn.setTypeface(IosFonts.medium());
                clearBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
                clearBtn.setTextColor(0xFFFF3B30);
                clearBtn.setGravity(Gravity.CENTER);
                clearBtn.setPadding(0, AndroidUtilities.dp(12f), 0, AndroidUtilities.dp(8f));
                clearBtn.setText(IosgramConfig.t("Очистить историю", "Clear History"));
                clearBtn.setOnClickListener(v -> {
                    IosgramBrowserStore.clearHistory();
                    render[0].run();
                });
                listBox.addView(clearBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            }
        };

        for (int i = 0; i < 3; i++) {
            final int idx = i;
            tabViews[i].setOnClickListener(v -> {
                if (activeTab[0] != idx) {
                    activeTab[0] = idx;
                    render[0].run();
                }
            });
        }
        render[0].run();

        final AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle(IosgramConfig.t("Библиотека", "Library"));
        b.setView(root);
        b.setPositiveButton(IosgramConfig.t("Готово", "Done"), null);
        final AlertDialog dlg = b.create();
        dlgRef[0] = dlg;
        fragment.showDialog(dlg);
    }

    // ---- Tabs Switcher Sheet ----

    static void showTabsSheet(BaseFragment fragment, List<TabEntry> tabs, int activeIndex, TabCallbacks callbacks) {
        final Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        final boolean dark = Theme.isCurrentThemeDark();
        final AlertDialog[] dlgRef = new AlertDialog[1];

        final ScrollView scroll = new ScrollView(activity);
        final LinearLayout listBox = new LinearLayout(activity);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(AndroidUtilities.dp(16f), AndroidUtilities.dp(6f), AndroidUtilities.dp(16f), AndroidUtilities.dp(6f));
        scroll.addView(listBox, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        for (int i = 0; i < tabs.size(); i++) {
            final int idx = i;
            final TabEntry tab = tabs.get(i);
            final boolean isActive = idx == activeIndex;

            final LinearLayout card = new LinearLayout(activity);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(AndroidUtilities.dp(8f), AndroidUtilities.dp(8f), AndroidUtilities.dp(6f), AndroidUtilities.dp(8f));
            final GradientDrawable cardBg = new GradientDrawable();
            cardBg.setCornerRadius(AndroidUtilities.dp(14f));
            cardBg.setColor(tab.isPrivate ? (dark ? 0xFF282038 : 0xFFF3EEFC) : (dark ? 0xFF2C2C2C : 0xFFF2F2F2));
            if (isActive) {
                cardBg.setStroke(AndroidUtilities.dp(2f), tab.isPrivate ? 0xFF9B7BFF : IosColors.accent());
            }
            card.setBackground(cardBg);

            final ImageView preview = new ImageView(activity);
            final GradientDrawable prevBg = new GradientDrawable();
            prevBg.setCornerRadius(AndroidUtilities.dp(8f));
            prevBg.setColor(dark ? 0xFF1C1C1E : 0xFFE5E5EA);
            preview.setBackground(prevBg);
            preview.setClipToOutline(true);
            if (tab.thumb != null && !tab.thumb.isRecycled()) {
                preview.setImageBitmap(tab.thumb);
                preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            } else {
                preview.setImageResource(tab.isPrivate ? R.drawable.ios_chat_input_media_panelbadgelock : R.drawable.iosgram_browser_tabs);
                preview.setColorFilter(new PorterDuffColorFilter(tab.isPrivate ? 0xFF9B7BFF : IosgramViewerChrome.secondary(), PorterDuff.Mode.SRC_IN));
                preview.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                preview.setPadding(AndroidUtilities.dp(10f), AndroidUtilities.dp(10f), AndroidUtilities.dp(10f), AndroidUtilities.dp(10f));
            }
            card.addView(preview, LayoutHelper.createLinear(44, 56, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

            final LinearLayout col = new LinearLayout(activity);
            col.setOrientation(LinearLayout.VERTICAL);
            final TextView title = new TextView(activity);
            title.setTypeface(isActive ? IosFonts.semibold() : IosFonts.medium());
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
            title.setTextColor(IosgramViewerChrome.label());
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setText(tab.displayTitle());
            col.addView(title);

            final TextView sub = new TextView(activity);
            sub.setTypeface(IosFonts.regular());
            sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
            sub.setTextColor(tab.isPrivate ? 0xFF9B7BFF : IosgramViewerChrome.secondary());
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            final String host = IosgramBrowserStore.hostOf(tab.url);
            sub.setText(tab.isPrivate ? IosgramConfig.t("Приватная · ", "Private · ") + host : host);
            col.addView(sub);

            card.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));

            if (tabs.size() > 1) {
                final ImageView close = new ImageView(activity);
                close.setImageResource(R.drawable.ios_navigation_close);
                close.setColorFilter(new PorterDuffColorFilter(IosgramViewerChrome.secondary(), PorterDuff.Mode.SRC_IN));
                close.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                close.setPadding(AndroidUtilities.dp(6f), AndroidUtilities.dp(6f), AndroidUtilities.dp(6f), AndroidUtilities.dp(6f));
                close.setContentDescription(IosgramConfig.t("Закрыть вкладку", "Close Tab"));
                close.setOnClickListener(v -> {
                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                    if (callbacks != null) callbacks.onClose(idx);
                });
                card.addView(close, LayoutHelper.createLinear(34, 34, Gravity.CENTER_VERTICAL));
            }

            card.setOnClickListener(v -> {
                if (dlgRef[0] != null) dlgRef[0].dismiss();
                if (callbacks != null) callbacks.onSelect(idx);
            });
            listBox.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        }

        if (tabs.size() > 1) {
            final TextView closeAll = new TextView(activity);
            closeAll.setTypeface(IosFonts.medium());
            closeAll.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
            closeAll.setTextColor(0xFFFF3B30);
            closeAll.setGravity(Gravity.CENTER);
            closeAll.setPadding(0, AndroidUtilities.dp(6f), 0, AndroidUtilities.dp(4f));
            closeAll.setText(IosgramConfig.t("Закрыть все вкладки", "Close All Tabs"));
            closeAll.setOnClickListener(v -> {
                if (dlgRef[0] != null) dlgRef[0].dismiss();
                if (callbacks != null) callbacks.onCloseAll();
            });
            listBox.addView(closeAll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        final AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle(IosgramConfig.t("Вкладки", "Tabs") + " (" + tabs.size() + ")");
        b.setView(scroll);
        b.setPositiveButton(IosgramConfig.t("Готово", "Done"), null);
        b.setNegativeButton(IosgramConfig.t("Приватная", "Private"), (d, w) -> {
            if (callbacks != null) callbacks.onNewPrivateTab();
        });
        b.setNeutralButton(IosgramConfig.t("Новая вкладка", "New Tab"), (d, w) -> {
            if (callbacks != null) callbacks.onNewTab();
        });
        final AlertDialog dlg = b.create();
        dlgRef[0] = dlg;
        fragment.showDialog(dlg);
    }

    private static void addSheetAction(LinearLayout box, Context ctx, int iconRes,
                                       String title, String subtitle, Runnable action) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(8f), AndroidUtilities.dp(10f), AndroidUtilities.dp(8f), AndroidUtilities.dp(10f));
        row.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
            AndroidUtilities.dp(10f), 0, Theme.multAlpha(IosgramViewerChrome.label(), 0.08f)
        ));

        final ImageView iv = new ImageView(ctx);
        iv.setImageResource(iconRes);
        iv.setColorFilter(new PorterDuffColorFilter(IosgramViewerChrome.label(), PorterDuff.Mode.SRC_IN));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(iv, LayoutHelper.createLinear(22, 22, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        final LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView tv = new TextView(ctx);
        tv.setTypeface(IosFonts.medium());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
        tv.setTextColor(IosgramViewerChrome.label());
        tv.setText(title);
        col.addView(tv);
        if (!TextUtils.isEmpty(subtitle)) {
            final TextView sub = new TextView(ctx);
            sub.setTypeface(IosFonts.regular());
            sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
            sub.setTextColor(IosgramViewerChrome.secondary());
            sub.setText(subtitle);
            col.addView(sub);
        }
        row.addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));

        row.setOnClickListener(v -> {
            if (action != null) action.run();
        });
        box.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 2));
    }
}
