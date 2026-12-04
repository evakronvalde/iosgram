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

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramAdBlock {
    private static final HashSet<String> BLOCKED_DOMAINS = null;
    private static final String[] BLOCKED_PATH_TOKENS = null;
    private static final String COSMETIC_JS = "(function(){try{if(document.getElementById('iosgram_ab'))return;var s=document.createElement('style');s.id='iosgram_ab';s.textContent='ins.adsbygoogle,[id^=\"div-gpt-ad\"],[id^=\"yandex_rtb\"],.ya-partner,.mgbox,.trc_rbox,.OUTBRAIN,[class*=\"ad-banner\"],[id*=\"ad-slot\"],iframe[src*=\"doubleclick\"],iframe[src*=\"googlesyndication\"],iframe[src*=\"yandexadexchange\"]{display:none!important;height:0!important;min-height:0!important;}';(document.head||document.documentElement).appendChild(s);}catch(e){}})();";
    private static final String KEY_ENABLED = "browser_adblock_enabled";
    private static final AtomicInteger SESSION_BLOCKED = null;

    static {
        HashSet<String> r0 = new HashSet();
        BLOCKED_DOMAINS = r0;
        BLOCKED_PATH_TOKENS = new String[]{"/pagead/", "/adserver/", "/popunder", "/ads/banner", "/prebid", "/adframe.", "/advert."};
        SESSION_BLOCKED = new AtomicInteger(0);
        Collections.addAll(r0, new String[]{"doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "googletagservices.com", "2mdn.net", "adnxs.com", "adsrvr.org", "criteo.com", "criteo.net", "taboola.com", "outbrain.com", "mgid.com", "revcontent.com", "teads.tv", "pubmatic.com", "rubiconproject.com", "openx.net", "smartadserver.com", "adform.net", "casalemedia.com", "indexexchange.com", "3lift.com", "sharethrough.com", "sovrn.com", "bidswitch.net", "medianet.com", "media.net", "zedo.com", "yieldmo.com", "gumgum.com", "triplelift.com", "moatads.com", "doubleverify.com", "adsafeprotected.com", "yandexadexchange.net", "an.yandex.ru", "mc.yandex.ru", "bs.yandex.ru", "awaps.yandex.net", "ad.mail.ru", "r.mail.ru", "rs.mail.ru", "top-fwz1.mail.ru", "ads.vk.com", "relap.io", "smi2.ru", "directadvert.ru", "marketgid.com", "lentainform.com", "adfox.ru", "adriver.ru", "begun.ru", "kavanga.ru", "betweendigital.com", "buzzoola.com", "hybrid.ai", "astralab.ru", "otm-r.com", "moe.video", "propellerads.com", "popads.net", "popcash.net", "adsterra.com", "adsterratools.com", "highperformanceformat.com", "profitablecpmrate.com", "clickadu.com", "hilltopads.net", "admaven.com", "exoclick.com", "exosrv.com", "juicyads.com", "trafficjunky.net", "trafficstars.com", "ero-advertising.com", "plugrush.com", "bidvertiser.com", "adhitz.com", "a-ads.com", "coinzilla.com", "bitmedia.io", "rollerads.com", "mondiad.com", "evadav.com", "richads.com", "galaksion.com", "push.house", "scorecardresearch.com", "quantserve.com", "hotjar.com", "clarity.ms", "omtrdc.net", "demdex.net", "krxd.net", "bluekai.com", "lotame.com", "appsflyer.com", "adjust.com", "branch.io", "amplitude.com", "mixpanel.com"});
    }

    private IosgramAdBlock() {
    }

    public static boolean enabled() {
        return IosgramConfig.prefs().getBoolean("browser_adblock_enabled", true);
    }

    public static void setEnabled(boolean r2) {
        IosgramConfig.prefs().edit().putBoolean("browser_adblock_enabled", r2).apply();
    }

    public static int sessionBlockedCount() {
        return SESSION_BLOCKED.get();
    }

    public static boolean shouldBlockPopupOrSubresource(Uri r5, boolean r6) {
        if (enabled() == false) goto L25;
        if (r5 == null) goto L25;
        String r0 = r5.getHost();
        if (TextUtils.isEmpty(r0) == false) goto L8;
        return false;
    L8:
        String r1 = r0.toLowerCase(Locale.ROOT);
        if (isBlockedHost(r1) == false) goto L15;
        if (r6 == true) goto L12;
    L13:
        SESSION_BLOCKED.incrementAndGet();
        return true;
    L12:
        if (isPopunderHost(r1) == true) goto L13;
    L15:
        if (r6 == true) goto L25;
        String r7 = r5.getEncodedPath();
        if (TextUtils.isEmpty(r7) == true) goto L25;
        String r8 = r7.toLowerCase(Locale.ROOT);
        String[] r9 = BLOCKED_PATH_TOKENS;
        int r2 = r9.length;
        int r3 = 0;
    L19:
        if (r3 >= r2) goto L25;
        if (r8.contains(r9[r3]) == true) goto L22;
        r3 = r3 + 1;
        goto L19
    L22:
        SESSION_BLOCKED.incrementAndGet();
        return true;
    L25:
        return false;
    }

    public static WebResourceResponse intercept(WebResourceRequest r2) {
        if (r2 != null) goto L5;
    L10:
        return null;
    L5:
        if (enabled() == false) goto L10;
        if (shouldBlockPopupOrSubresource(r2.getUrl(), r2.isForMainFrame()) == false) goto L10;
        return emptyResponse();
    }

    public static void applyCosmeticRules(WebView r2) {
        if (enabled() == false) goto L10;
        if (r2 == null) goto L11;
        r2.evaluateJavascript("(function(){try{if(document.getElementById('iosgram_ab'))return;var s=document.createElement('style');s.id='iosgram_ab';s.textContent='ins.adsbygoogle,[id^=\"div-gpt-ad\"],[id^=\"yandex_rtb\"],.ya-partner,.mgbox,.trc_rbox,.OUTBRAIN,[class*=\"ad-banner\"],[id*=\"ad-slot\"],iframe[src*=\"doubleclick\"],iframe[src*=\"googlesyndication\"],iframe[src*=\"yandexadexchange\"]{display:none!important;height:0!important;min-height:0!important;}';(document.head||document.documentElement).appendChild(s);}catch(e){}})();", null);     // Catch: Throwable -> L7
        return;
    L12:
        return;
    L11:
        return;
    }

    private static boolean isBlockedHost(String r3) {
    L3:
        if (BLOCKED_DOMAINS.contains(r3) == true) goto L4;
        int r1 = r3.indexOf(46);
        if (r1 < 0) goto L8;
        r3 = r3.substring(r1 + 1);
        if (r3.indexOf(46) >= 0) goto L3;
        return false;
    L8:
        return false;
    L4:
        return true;
    }

    private static boolean isPopunderHost(String r1) {
        if (r1.endsWith("propellerads.com") == false) goto L5;
        return true;
    L5:
        if (r1.endsWith("popads.net") == false) goto L7;
        return true;
    L7:
        if (r1.endsWith("popcash.net") == false) goto L9;
        return true;
    L9:
        if (r1.endsWith("clickadu.com") == false) goto L11;
        return true;
    L11:
        if (r1.endsWith("adsterra.com") == false) goto L13;
        return true;
    L13:
        if (r1.endsWith("hilltopads.net") == false) goto L15;
        return true;
    L15:
        if (r1.endsWith("admaven.com") == false) goto L17;
        return true;
    L17:
        if (r1.endsWith("profitablecpmrate.com") == true) goto L28;
        return false;
    L28:
        return true;
    }

    private static WebResourceResponse emptyResponse() {
        HashMap r5 = new HashMap();
        r5.put("Access-Control-Allow-Origin", "*");
        r5.put("Cache-Control", "no-store");
        return new WebResourceResponse("text/plain", "UTF-8", 204, "No Content", r5, new ByteArrayInputStream(new byte[0]));
    }
}
