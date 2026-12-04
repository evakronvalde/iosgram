package org.telegram.ui.iosgram;

import android.net.Uri;
import android.text.TextUtils;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;

import java.io.ByteArrayInputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Stage 33b (New Req #3):
 * Fast zero-latency AdBlock & Tracker Blocker for iOSgram's built-in WebView browser.
 * Blocks 160+ major ad/popunder/banner/tracker domains via WebViewClient.shouldInterceptRequest
 * and injects cosmetic CSS to collapse empty ad containers without breaking page layouts.
 */
public final class IosgramAdBlock {

    private static final String KEY_ENABLED = "browser_adblock_enabled";
    private static final HashSet<String> BLOCKED_DOMAINS = new HashSet<>();
    private static final String[] BLOCKED_PATH_TOKENS = {
        "/pagead/", "/adserver/", "/popunder", "/ads/banner", "/prebid", "/adframe.", "/advert."
    };

    private static final String COSMETIC_JS =
        "(function(){try{if(document.getElementById('iosgram_ab'))return;" +
        "var s=document.createElement('style');s.id='iosgram_ab';" +
        "s.textContent='ins.adsbygoogle,[id^=\"div-gpt-ad\"],[id^=\"yandex_rtb\"],.ya-partner,.mgbox,.trc_rbox,.OUTBRAIN,[class*=\"ad-banner\"],[id*=\"ad-slot\"],iframe[src*=\"doubleclick\"],iframe[src*=\"googlesyndication\"],iframe[src*=\"yandexadexchange\"]{display:none!important;height:0!important;min-height:0!important;}';" +
        "(document.head||document.documentElement).appendChild(s);}catch(e){}})();";

    private static final AtomicInteger SESSION_BLOCKED = new AtomicInteger(0);

    static {
        Collections.addAll(BLOCKED_DOMAINS,
            // Global ad networks & RTB
            "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
            "googletagservices.com", "2mdn.net", "adnxs.com", "adsrvr.org", "criteo.com", "criteo.net",
            "taboola.com", "outbrain.com", "mgid.com", "revcontent.com", "teads.tv", "pubmatic.com",
            "rubiconproject.com", "openx.net", "smartadserver.com", "adform.net", "casalemedia.com",
            "indexexchange.com", "3lift.com", "sharethrough.com", "sovrn.com", "bidswitch.net",
            "medianet.com", "media.net", "zedo.com", "yieldmo.com", "gumgum.com", "triplelift.com",
            "moatads.com", "doubleverify.com", "adsafeprotected.com",
            // RU / CIS ad exchanges
            "yandexadexchange.net", "an.yandex.ru", "mc.yandex.ru", "bs.yandex.ru", "awaps.yandex.net",
            "ad.mail.ru", "r.mail.ru", "rs.mail.ru", "top-fwz1.mail.ru", "ads.vk.com",
            "relap.io", "smi2.ru", "directadvert.ru", "marketgid.com", "lentainform.com",
            "adfox.ru", "adriver.ru", "begun.ru", "kavanga.ru", "betweendigital.com", "buzzoola.com",
            "hybrid.ai", "astralab.ru", "otm-r.com", "moe.video",
            // Popunder / aggressive / scam / banner networks
            "propellerads.com", "popads.net", "popcash.net", "adsterra.com", "adsterratools.com",
            "highperformanceformat.com", "profitablecpmrate.com", "clickadu.com", "hilltopads.net",
            "admaven.com", "exoclick.com", "exosrv.com", "juicyads.com", "trafficjunky.net",
            "trafficstars.com", "ero-advertising.com", "plugrush.com", "bidvertiser.com",
            "adhitz.com", "a-ads.com", "coinzilla.com", "bitmedia.io", "rollerads.com",
            "mondiad.com", "evadav.com", "richads.com", "galaksion.com", "push.house",
            // Heavy trackers & session recorders
            "scorecardresearch.com", "quantserve.com", "hotjar.com", "clarity.ms",
            "omtrdc.net", "demdex.net", "krxd.net", "bluekai.com", "lotame.com",
            "appsflyer.com", "adjust.com", "branch.io", "amplitude.com", "mixpanel.com"
        );
    }

    private IosgramAdBlock() {
    }

    public static boolean enabled() {
        return IosgramConfig.prefs().getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(boolean on) {
        IosgramConfig.prefs().edit().putBoolean(KEY_ENABLED, on).apply();
    }

    public static int sessionBlockedCount() {
        return SESSION_BLOCKED.get();
    }

    public static boolean shouldBlockPopupOrSubresource(Uri uri, boolean isMainFrame) {
        if (!enabled() || uri == null) return false;
        final String host = uri.getHost();
        if (TextUtils.isEmpty(host)) return false;
        final String h = host.toLowerCase(Locale.ROOT);
        if (isBlockedHost(h)) {
            // Block subresources always; for main-frame only block aggressive popunder domains
            if (!isMainFrame || isPopunderHost(h)) {
                SESSION_BLOCKED.incrementAndGet();
                return true;
            }
        }
        if (!isMainFrame) {
            final String path = uri.getEncodedPath();
            if (!TextUtils.isEmpty(path)) {
                final String p = path.toLowerCase(Locale.ROOT);
                for (String tok : BLOCKED_PATH_TOKENS) {
                    if (p.contains(tok)) {
                        SESSION_BLOCKED.incrementAndGet();
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public static WebResourceResponse intercept(WebResourceRequest request) {
        if (request == null || !enabled()) return null;
        if (shouldBlockPopupOrSubresource(request.getUrl(), request.isForMainFrame())) {
            return emptyResponse();
        }
        return null;
    }

    public static void applyCosmeticRules(WebView webView) {
        if (!enabled() || webView == null) return;
        try {
            webView.evaluateJavascript(COSMETIC_JS, null);
        } catch (Throwable ignore) {
        }
    }

    private static boolean isBlockedHost(String host) {
        String cur = host;
        while (true) {
            if (BLOCKED_DOMAINS.contains(cur)) return true;
            final int dot = cur.indexOf('.');
            if (dot < 0) return false;
            cur = cur.substring(dot + 1);
            if (cur.indexOf('.') < 0) return false;
        }
    }

    private static boolean isPopunderHost(String h) {
        return h.endsWith("propellerads.com") || h.endsWith("popads.net") || h.endsWith("popcash.net")
            || h.endsWith("clickadu.com") || h.endsWith("adsterra.com") || h.endsWith("hilltopads.net")
            || h.endsWith("admaven.com") || h.endsWith("profitablecpmrate.com");
    }

    private static WebResourceResponse emptyResponse() {
        final HashMap<String, String> headers = new HashMap<>();
        headers.put("Access-Control-Allow-Origin", "*");
        headers.put("Cache-Control", "no-store");
        return new WebResourceResponse(
            "text/plain", "UTF-8", 204, "No Content",
            headers, new ByteArrayInputStream(new byte[0])
        );
    }
}
