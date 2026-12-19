package org.telegram.ui.iosgram;

import android.net.Uri;
import android.os.SystemClock;
import android.text.TextUtils;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Fast zero-latency AdBlock & Tracker Blocker for iOSgram's built-in WebView browser
 * (and stock in-app WebViews via {@link #intercept(WebResourceRequest)} / {@link #applyCosmeticRules(WebView)}).
 *
 * Features:
 *  - 250+ ad, RTB, RU/CIS, popunder, scam, push, attribution and telemetry domains.
 *  - First-party vs third-party subdomain/path matching so site internals stay intact.
 *  - Per-site allowlist persisted in {@link IosgramConfig#prefs()}.
 *  - Per-page and session blocked counters with short-window URL deduplication.
 *  - MIME-matched 200 OK empty responses (JS, CSS, 1x1 transparent GIF, JSON, HTML, XML).
 *  - Tracking query-parameter stripping on external navigations.
 *  - Idempotent cosmetic CSS + debounced MutationObserver + popunder window.open guard.
 */
public final class IosgramAdBlock {

    private static final String KEY_ENABLED = "browser_adblock_enabled";
    private static final String KEY_ALLOWLIST = "browser_adblock_allowlist";

    private static final byte[] EMPTY_BYTES = new byte[0];
    private static final byte[] EMPTY_JS_BYTES = "/* blocked */".getBytes(StandardCharsets.UTF_8);
    private static final byte[] EMPTY_JSON_BYTES = "{}".getBytes(StandardCharsets.UTF_8);
    private static final byte[] EMPTY_HTML_BYTES = "<!doctype html><html><head><style>html,body{margin:0;padding:0;height:0!important;max-height:0!important;background:transparent!important;overflow:hidden}</style></head><body></body></html>".getBytes(StandardCharsets.UTF_8);
    private static final byte[] EMPTY_XML_BYTES = "<empty/>".getBytes(StandardCharsets.UTF_8);
    // 1x1 transparent GIF (43 bytes)
    private static final byte[] PIXEL_GIF_BYTES = new byte[] {
        0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x01, 0x00, 0x01, 0x00, (byte) 0x80, 0x00, 0x00,
        0x00, 0x00, 0x00, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, 0x21, (byte) 0xF9, 0x04,
        0x01, 0x00, 0x00, 0x00, 0x00, 0x2C, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00,
        0x00, 0x02, 0x02, 0x44, 0x01, 0x00, 0x3B
    };

    private static final HashSet<String> BLOCKED_DOMAINS = new HashSet<>(512);
    private static final HashSet<String> POPUNDER_DOMAINS = new HashSet<>(64);
    private static final HashSet<String> MULTI_PART_TLDS = new HashSet<>(32);
    private static final HashSet<String> TRACKING_PARAMS = new HashSet<>(64);

    // Path tokens safe to block on any subresource (very specific to ad-serving scripts/frames)
    private static final String[] ANY_SUBRESOURCE_PATH_TOKENS = {
        "/pagead/", "/adserver/", "/popunder", "/ads/banner", "/prebid", "/adframe.",
        "/advert.", "/adsbygoogle", "/gpt/pubads", "/pubads_impl", "/show_ads.js",
        "/tag/js/gpt.js", "/metrika/tag.js", "/metrika/watch.js", "/yandex_rtb",
        "/adfox/", "/ads/context.js", "/ads/system/context.js", "/ads/system/header-bidding"
    };

    // Broader path tokens blocked only for third-party subresources
    private static final String[] THIRD_PARTY_PATH_TOKENS = {
        "/ads/", "/ad_banner", "/adbanner", "/ad_unit", "/adunit", "/adslot", "/ad-slot",
        "/advert/", "/advertising/", "/banner_ad", "/banners/", "/sponsored/",
        "/telemetry", "/analytics.js", "/gtag/js", "/gtm.js", "/fbevents.js",
        "/rtrg", "/pixel.gif", "/pixel.png", "/tr?id=", "/collect?v=", "/pagead"
    };

    // Third-party subdomain prefixes strongly associated with ads/trackers
    private static final String[] THIRD_PARTY_SUBDOMAIN_PREFIXES = {
        "ad.", "ads.", "ads1.", "ads2.", "adserver.", "adservice.", "adsystem.", "adtech.",
        "adv.", "advert.", "advertising.", "banner.", "banners.", "popunder.", "popups.",
        "prebid.", "pixel.", "pixels.", "tracker.", "tracking.", "track.", "telemetry.",
        "metrics.", "stat.", "stats.", "counter.", "an.", "mc."
    };

    private static final String[] AUTH_PATH_HINTS = {
        "/oauth", "/authorize", "/login", "/signin", "/sign-in", "/callback", "/sso", "/auth/"
    };

    private static final String COSMETIC_JS =
        "(function(){try{" +
        "var d=document;" +
        "var SEL='ins.adsbygoogle,.adsbygoogle,amp-ad,amp-embed,amp-sticky-ad,amp-fx-flying-carpet," +
        "[id^=\"div-gpt-ad\"],[id^=\"google_ads_iframe\"],[id^=\"google_ads_\"],[id^=\"aswift_\"]," +
        "[id^=\"yandex_rtb\"],[id*=\"yandex_rtb\"],[id^=\"yandex_ad\"],[class^=\"yandex_rtb\"],[class*=\"yandex_rtb\"],[data-yandex-rtb]," +
        "[id^=\"adfox_\"],[id*=\"adfox\"],[class^=\"adfox_\"],[class*=\"adfox_\"],[id^=\"adriver_\"],[id*=\"adriver\"]," +
        ".ya-partner,.ya_partner,[class*=\"ya-partner\"],.yandex_direct,.yatag,.mgbox,.mgline,.trc_rbox,.trc_related_container,.OUTBRAIN," +
        ".taboola-widget,.relap-default,.smi2-teaser,.directadvert,.teads-inread,.teads-ui-components-credits-wrapper," +
        ".buzzoola-inread,.criteo-ad,.adsbox,.ad-banner,.banner-ad,.b-banner,.ads-banner,.ad-slot,.ad-container,.ad-wrapper,.ad-placeholder," +
        ".ad-block,.ad_block,.ad-box,.ad_box,.ad-wrap,.ad-section,.ad-holder,.ad-space,.rtb-block,.dsp-banner,.promo-banner,.sponsor-box," +
        ".adv,[class^=\"adv-\"],[class*=\" adv-\"],[id^=\"adv-\"],[class*=\"reklama\"],[id*=\"reklama\"]," +
        ".sticky-ads,.sticky-ad,.interstitial-ad,.sponsored-ad," +
        "[data-ad-slot],[data-ad-client],[data-google-query-id],[data-ads-loaded],[data-ad-name],[data-ad-region],[data-ad],[data-ads],[data-adv]," +
        "iframe[src*=\"doubleclick.net\"],iframe[src*=\"googlesyndication.com\"],iframe[src*=\"googleadservices.com\"]," +
        "iframe[src*=\"yandexadexchange.net\"],iframe[src*=\"an.yandex.ru\"],iframe[src*=\"adfox.ru\"]," +
        "iframe[src*=\"adriver.ru\"],iframe[src*=\"criteo.\"],iframe[src*=\"taboola.com\"]," +
        "iframe[src*=\"outbrain.com\"],iframe[src*=\"mgid.com\"],iframe[src*=\"exoclick.com\"]," +
        "iframe[src*=\"adsterra\"],iframe[src*=\"propellerads\"],iframe[id^=\"aswift_\"],iframe[id^=\"google_ads_\"]';" +
        "var HIDE='display:none!important;visibility:hidden!important;height:0!important;min-height:0!important;max-height:0!important;margin:0!important;padding:0!important;border:0!important;background:transparent!important;overflow:hidden!important;pointer-events:none!important;';" +
        "if(!d.getElementById('iosgram_ab')){" +
        "var s=d.createElement('style');s.id='iosgram_ab';" +
        "s.textContent=SEL+'{'+HIDE+'}';" +
        "(d.head||d.documentElement).appendChild(s);" +
        "}" +
        "if(!window.__iosgramAbPop){" +
        "window.__iosgramAbPop=true;" +
        "var origOpen=window.open;" +
        "var bad=/(?:^|\\.|\\/\\/)(?:propellerads\\.com|popads\\.net|popcash\\.net|clickadu\\.com|adsterra\\.com|adsterratools\\.com|highperformanceformat\\.com|profitablecpmrate\\.com|hilltopads\\.net|admaven\\.com|exoclick\\.com|exosrv\\.com|juicyads\\.com|trafficjunky\\.net|trafficstars\\.com|ero-advertising\\.com|plugrush\\.com|onclickalgo\\.com|onclickmax\\.com|onclickperformance\\.com|onclkds\\.com|monetag\\.com|galaksion\\.com|rollerads\\.com|mondiad\\.com|evadav\\.com|richads\\.com|push\\.house|pemsrv\\.com|magsrv\\.com|realsrv\\.com|tsyndicate\\.com|betterbannerscloud\\.com|topcreativeformat\\.com|effectivegatecpm\\.com|highcpmgate\\.com)(?:[:\\/]|$)/i;" +
        "window.open=function(u,n,f){try{if(typeof u==='string'&&bad.test(u))return null;}catch(e){}return origOpen?origOpen.apply(this,arguments):null;};" +
        "}" +
        "var collapseEmptyParent=function(el){" +
        "var p=el.parentElement;" +
        "for(var lvl=0;lvl<2&&p&&p!==d.body&&p!==d.documentElement;lvl++){" +
        "var txt=(p.textContent||'').replace(/\\s+/g,'');" +
        "if(txt.length>0||p.querySelector('img,video,canvas,input,button,a[href]'))break;" +
        "var r=p.getBoundingClientRect();" +
        "if(r.height>=20||p.style.minHeight||p.style.height){" +
        "p.style.setProperty('display','none','important');" +
        "p.style.setProperty('height','0','important');" +
        "p.style.setProperty('min-height','0','important');" +
        "p.style.setProperty('background','transparent','important');" +
        "}" +
        "p=p.parentElement;" +
        "}" +
        "};" +
        "var sweep=function(){try{" +
        "var list=d.querySelectorAll(SEL);" +
        "for(var i=0;i<list.length;i++){" +
        "var el=list[i];" +
        "if(el&&el.style){" +
        "el.style.setProperty('display','none','important');" +
        "el.style.setProperty('height','0','important');" +
        "el.style.setProperty('min-height','0','important');" +
        "el.style.setProperty('background','transparent','important');" +
        "collapseEmptyParent(el);" +
        "}" +
        "}" +
        "}catch(e){}};" +
        "sweep();setTimeout(sweep,150);setTimeout(sweep,600);setTimeout(sweep,1600);" +
        "if(!window.__iosgramAbObs&&typeof MutationObserver!=='undefined'){" +
        "window.__iosgramAbObs=true;" +
        "var timer=null;" +
        "var run=function(){timer=null;sweep();};" +
        "var root=d.body||d.documentElement;" +
        "if(root){new MutationObserver(function(muts){if(timer)return;for(var i=0;i<muts.length;i++){if(muts[i].addedNodes&&muts[i].addedNodes.length){timer=setTimeout(run,220);break;}}}).observe(root,{childList:true,subtree:true});}" +
        "}" +
        "}catch(e){}})();";

    private static final AtomicInteger SESSION_BLOCKED = new AtomicInteger(0);
    private static final AtomicInteger PAGE_BLOCKED = new AtomicInteger(0);
    private static volatile String activePageHost = "";

    private static final Object ALLOW_LOCK = new Object();
    private static volatile HashSet<String> allowlistCache;

    // Short-window ring deduplication to avoid double-counting shouldOverrideUrlLoading + shouldInterceptRequest
    private static final int DEDUP_SIZE = 64;
    private static final long DEDUP_WINDOW_MS = 1500L;
    private static final Object DEDUP_LOCK = new Object();
    private static final String[] DEDUP_KEYS = new String[DEDUP_SIZE];
    private static final long[] DEDUP_TIMES = new long[DEDUP_SIZE];
    private static int dedupCursor = 0;

    static {
        Collections.addAll(BLOCKED_DOMAINS,
            // Global ad networks, DSP/SSP & RTB
            "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
            "googletagservices.com", "2mdn.net", "pagead2.googlesyndication.com", "tpc.googlesyndication.com",
            "adnxs.com", "adsrvr.org", "criteo.com", "criteo.net", "taboola.com", "outbrain.com",
            "mgid.com", "revcontent.com", "teads.tv", "pubmatic.com", "rubiconproject.com",
            "openx.net", "smartadserver.com", "adform.net", "adform.com", "casalemedia.com",
            "indexexchange.com", "3lift.com", "sharethrough.com", "sovrn.com", "lijit.com",
            "bidswitch.net", "medianet.com", "media.net", "zedo.com", "yieldmo.com", "gumgum.com",
            "triplelift.com", "moatads.com", "doubleverify.com", "adsafeprotected.com",
            "amazon-adsystem.com", "assoc-amazon.com", "aaxads.com", "advertising.com",
            "adroll.com", "adtech.de", "adtechus.com", "adcolony.com", "applovin.com",
            "applvn.com", "unityads.unity3d.com", "vungle.com", "inmobi.com", "inmobicdn.net",
            "ironsrc.com", "supersonicads.com", "chartboost.com", "fyber.com", "inner-active.mobi",
            "mopub.com", "tapjoy.com", "smaato.net", "startappservice.com", "liftoff.io",
            "mintegral.com", "rayjump.com", "pangle-global.com", "bytedance.map.fastly.net",
            "ads.tiktok.com", "analytics.tiktok.com", "ads.twitter.com", "ads-twitter.com",
            "static.ads-twitter.com", "ads.linkedin.com", "px.ads.linkedin.com",
            "ads.pinterest.com", "ct.pinterest.com", "tr.snapchat.com", "sc-static.net",
            "an.facebook.com", "pixel.facebook.com", "bat.bing.com", "ads.yahoo.com",
            "analytics.yahoo.com", "gemini.yahoo.com", "contextweb.com", "pulsepoint.com",
            "spotxchange.com", "spotx.tv", "springserve.com", "freewheel.tv", "fwmrm.net",
            "innovid.com", "flashtalking.com", "serving-sys.com", "sizmek.com", "celtra.com",
            "undertone.com", "kargo.com", "nativo.com", "mediavine.com", "adthrive.com",
            "cafemedia.com", "raptive.com", "ezoic.net", "ezojs.com", "ezodn.com",
            "nitropay.com", "playwire.com", "intergi.com", "freestar.io", "snigelweb.com",
            "pub.network", "vdo.ai", "connatix.com", "primis.tech", "sekindo.com",
            "aniview.com", "anyclip.com", "ex.co", "minutemedia-prebid.com", "1rx.io",
            "rhythmone.com", "unrulymedia.com", "tremorhub.com", "telaria.com", "beachfront.com",
            "sonobi.com", "emxdgt.com", "improvedigital.com", "adition.com", "stroeerdigitalgroup.de",
            "yieldlab.net", "quantcount.com", "turn.com", "mathtag.com", "rlcdn.com",
            "id5-sync.com", "crwdcntrl.net", "agkn.com", "exelator.com", "tapad.com",
            "liveramp.com", "pippio.com", "adsymptotic.com", "eyeota.net", "narrativ.com",
            "skimresources.com", "viglink.com", "outbrainimg.com", "trc.taboola.com",
            "cdn.taboola.com", "contextual.media.net", "prebid.org", "rubiconproject.net",
            "bidr.io", "beeswax.com", "rtbhouse.com", "creativecdn.com", "zemanta.com",
            "quantcast.com", "stickyadstv.com", "lkqd.net", "cedexis.com", "mookie1.com",
            "rfihub.com", "rfihub.net", "simpli.fi", "adhigh.net", "getintent.com",
            "intentmedia.net", "verizonmedia.com", "oath.com", "brightroll.com", "btrll.com",
            "buysellads.com", "carbonads.com", "carbonads.net", "srv.carbonads.net",
            "ethicalads.io", "chitika.net", "infolinks.com", "kontera.com", "linksynergy.com",
            "cj.com", "emjcd.com", "awstrack.me", "awin1.com", "shareasale.com", "impactradius.com",
            // RU / CIS ad exchanges & teaser networks
            "yandexadexchange.net", "an.yandex.ru", "mc.yandex.ru", "mc.yandex.com",
            "mc.yandex.by", "mc.yandex.kz", "bs.yandex.ru", "awaps.yandex.net",
            "awaps.yandex.ru", "ads.yandex.ru", "ads.yandex.com", "direct.yandex.ru",
            "yabs.yandex.ru", "adstat.yandex.ru", "clck.yandex.ru", "log.strm.yandex.ru",
            "ad.mail.ru", "r.mail.ru", "rs.mail.ru", "top-fwz1.mail.ru", "1l-api.mail.ru",
            "ads.vk.com", "targetads.io", "ads.vk.ru", "ad.rambler.ru", "ads.rambler.ru",
            "counter.rambler.ru", "kraken.rambler.ru", "ssp.rambler.ru", "dsp.rambler.ru",
            "relap.io", "smi2.ru", "smi2.net", "directadvert.ru", "marketgid.com",
            "lentainform.com", "idealmedia.io", "adfox.ru", "banners.adfox.ru", "ads.adfox.ru",
            "adriver.ru", "content.adriver.ru", "ad.adriver.ru", "begun.ru", "autocontext.begun.ru",
            "kavanga.ru", "betweendigital.com", "ads.betweendigital.com", "buzzoola.com",
            "tube.buzzoola.com", "hybrid.ai", "st.hybrid.ai", "astralab.ru", "otm-r.com",
            "moe.video", "teasernet.com", "echo.teasernet.com", "kadam.net", "bodyclick.net",
            "bodyclick.ru", "visitweb.com", "redclick.ru", "tovarro.com", "luxup.ru",
            "mirtesen.ru", "soloway.ru", "adriver.net", "gnezdo.ru", "rec-widget.ru",
            "actionpay.ru", "admitad.com", "cityads.com", "gdeslon.ru", "advcake.ru",
            "sberads.ru", "ads.sber.ru", "adtech.sber.ru", "ads.ozon.ru", "adv.ozon.ru",
            "ads.wildberries.ru", "a.wildberries.ru", "counter.yadro.ru", "top100.rambler.ru",
            "liveinternet.ru", "openstat.net", "tns-counter.ru", "mediascope.net",
            "mycounter.ua", "bigmir.net", "hit.ua", "getmyad.com", "mediatoday.ru",
            "nativeroll.tv", "pladform.ru", "rutarget.ru", "segmento.ru", "aidata.me",
            "amberdata.ru", "cleverdata.ru", "weborama.fr", "weborama.ru", "weborama.io",
            "gemius.pl", "hit.gemius.pl", "admixer.net", "admixer.co", "admixer.ua",
            "holder.com.ua", "adwise.agency", "digitaltarget.ru", "alcmpn.com", "umg.team",
            "viqeo.tv", "seedr.com", "videonow.ru", "bumlam.com", "rotban.ru", "rotaban.ru",
            "mgts.ru", "trafmag.com", "click.ru", "elama.ru",
            // Popunder / aggressive / scam / banner / push networks
            "propellerads.com", "popads.net", "popcash.net", "adsterra.com", "adsterratools.com",
            "highperformanceformat.com", "profitablecpmrate.com", "topcreativeformat.com",
            "effectivegatecpm.com", "highcpmgate.com", "wayfarerorthodox.com",
            "clickadu.com", "hilltopads.net", "hilltopads.com", "admaven.com", "ad-maven.com",
            "exoclick.com", "exosrv.com", "magsrv.com", "realsrv.com", "pemsrv.com",
            "juicyads.com", "trafficjunky.net", "trafficstars.com", "tsyndicate.com",
            "ero-advertising.com", "plugrush.com", "bidvertiser.com", "adhitz.com",
            "a-ads.com", "coinzilla.com", "bitmedia.io", "cointraffic.io", "rollerads.com",
            "mondiad.com", "evadav.com", "richads.com", "richpush.co", "galaksion.com",
            "push.house", "monetag.com", "onclickalgo.com", "onclickmax.com",
            "onclickperformance.com", "onclkds.com", "propu.sh", "pushame.com",
            "notix.io", "gravitec.net", "izooto.com", "subscribers.com", "pushnami.com",
            "pushwoosh.com", "webpushr.com", "adspyglass.com", "trafficfactory.biz",
            "tsyndicate.net", "betterbannerscloud.com", "acscdn.com", "dtscout.com",
            "acint.net", "adskeeper.com", "adskeeper.co.uk", "outpush.com", "zeropark.com",
            "zeroredirect1.com", "clickaine.com", "mybid.io", "dao.ad", "kadam.ru",
            // Trackers, analytics, attribution, session recorders & fingerprinting
            "google-analytics.com", "analytics.google.com", "googletagmanager.com",
            "ssl.google-analytics.com", "stats.g.doubleclick.net", "ad.doubleclick.net",
            "scorecardresearch.com", "quantserve.com", "hotjar.com", "hotjar.io",
            "clarity.ms", "omtrdc.net", "2o7.net", "demdex.net", "krxd.net",
            "bluekai.com", "lotame.com", "appsflyer.com", "appsflyersdk.com",
            "adjust.com", "adjust.io", "branch.io", "app.link", "kochava.com",
            "singular.net", "tenjin.com", "amplitude.com", "mixpanel.com",
            "segment.io", "segment.com", "heapanalytics.com", "fullstory.com",
            "logrocket.com", "logrocket.io", "lr-ingest.io", "mouseflow.com",
            "luckyorange.com", "luckyorange.net", "crazyegg.com", "inspectlet.com",
            "smartlook.com", "smartlook.cloud", "contentsquare.net", "quantummetric.com",
            "glassboxdigital.io", "pendo.io", "kissmetrics.com", "chartbeat.com",
            "chartbeat.net", "parsely.com", "newrelic.com", "nr-data.net",
            "bam.nr-data.net", "dynatrace.com", "datadoghq-browser-agent.com",
            "bugsnag.com", "rollbar.com", "fpjs.io", "fingerprintjs.com", "fpnpmcdn.net",
            "openfpcdn.io", "iovation.com", "threatmetrix.com", "maxmind.com",
            "permutive.com", "permutive.app", "piano.io", "tinypass.com",
            "bounceexchange.com", "bouncex.net", "wunderkind.co", "optimizely.com",
            "visualwebsiteoptimizer.com", "vwo.com", "kameleoon.eu", "abtasty.com",
            "evergage.com", "tealiumiq.com", "tiqcdn.com", "ensighten.com",
            "mparticle.com", "rudderstack.com", "rudderlabs.com", "snowplowanalytics.com",
            "posthog.com", "plausible.io", "matomo.cloud", "statcounter.com",
            "histats.com", "clicky.com", "getclicky.com", "woopra.com",
            "hubspot.com", "hs-analytics.net", "hs-scripts.com", "hsadspixel.net",
            "marketo.net", "mktoresp.com", "munchkin.marketo.net", "pardot.com",
            "cQuotient.com", "evidon.com", "trustarc.com", "onesignal.com"
        );
        // Remove unintended non-ad domains & normalize case safety
        BLOCKED_DOMAINS.remove("mgts.ru");
        BLOCKED_DOMAINS.remove("cQuotient.com");
        BLOCKED_DOMAINS.add("cquotient.com");
        // Keep popular Russian content portal root unblocked (only ads/trackers should be blocked)
        BLOCKED_DOMAINS.remove("mirtesen.ru");
        BLOCKED_DOMAINS.remove("liveinternet.ru");
        BLOCKED_DOMAINS.remove("app.link");
        BLOCKED_DOMAINS.remove("hubspot.com");

        Collections.addAll(POPUNDER_DOMAINS,
            "propellerads.com", "popads.net", "popcash.net", "clickadu.com",
            "adsterra.com", "adsterratools.com", "highperformanceformat.com",
            "profitablecpmrate.com", "topcreativeformat.com", "effectivegatecpm.com",
            "highcpmgate.com", "wayfarerorthodox.com", "hilltopads.net", "hilltopads.com",
            "admaven.com", "ad-maven.com", "exoclick.com", "exosrv.com",
            "magsrv.com", "realsrv.com", "pemsrv.com", "juicyads.com",
            "trafficjunky.net", "trafficstars.com", "tsyndicate.com", "tsyndicate.net",
            "ero-advertising.com", "plugrush.com", "monetag.com", "onclickalgo.com",
            "onclickmax.com", "onclickperformance.com", "onclkds.com", "propu.sh",
            "pushame.com", "galaksion.com", "rollerads.com", "mondiad.com",
            "evadav.com", "richads.com", "richpush.co", "push.house",
            "zeroredirect1.com", "clickaine.com", "betterbannerscloud.com",
            "adspyglass.com", "trafficfactory.biz", "mybid.io", "dao.ad"
        );

        Collections.addAll(MULTI_PART_TLDS,
            "co.uk", "org.uk", "ac.uk", "gov.uk", "com.ru", "org.ru", "net.ru",
            "spb.ru", "msk.ru", "com.ua", "org.ua", "net.ua", "kiev.ua",
            "com.br", "com.au", "com.tr", "com.cn", "com.tw", "com.hk",
            "co.jp", "co.kr", "co.in", "co.il", "co.nz", "co.za"
        );

        Collections.addAll(TRACKING_PARAMS,
            "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
            "utm_id", "utm_name", "utm_reader", "utm_source_platform", "utm_creative_format",
            "utm_marketing_tactic", "fbclid", "gclid", "gbraid", "wbraid", "dclid",
            "gclsrc", "yclid", "ymclid", "ysclid", "_openstat", "frommarket", "etext",
            "msclkid", "ttclid", "twclid", "li_fat_id", "mc_cid", "mc_eid",
            "igshid", "igsh", "rb_clickid", "ref_src", "ref_url", "spm", "scm",
            "_hsenc", "_hsmi", "hsctatracking", "mkt_tok", "vero_id", "vero_conv",
            "s_cid", "oly_enc_id", "oly_anon_id", "wickedid", "irclickid", "erid",
            "yclid_ref", "stat_id", "ad_id", "adset_id", "campaign_id", "pk_campaign",
            "pk_kwd", "pk_medium", "pk_source", "pk_content", "mtm_source", "mtm_medium",
            "mtm_campaign", "mtm_keyword", "mtm_content", "yclid2"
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

    public static int pageBlockedCount() {
        return PAGE_BLOCKED.get();
    }

    public static void resetPage(String host) {
        activePageHost = normalizeHost(host);
        PAGE_BLOCKED.set(0);
    }

    public static String normalizeHost(String host) {
        if (TextUtils.isEmpty(host)) return "";
        String h = host.trim().toLowerCase(Locale.ROOT);
        while (h.endsWith(".")) {
            h = h.substring(0, h.length() - 1);
        }
        if (h.startsWith("www.")) {
            h = h.substring(4);
        }
        return h;
    }

    private static HashSet<String> allowlist() {
        HashSet<String> cached = allowlistCache;
        if (cached != null) return cached;
        synchronized (ALLOW_LOCK) {
            if (allowlistCache != null) return allowlistCache;
            final HashSet<String> set = new HashSet<>();
            try {
                final Set<String> stored = IosgramConfig.prefs().getStringSet(KEY_ALLOWLIST, null);
                if (stored != null) {
                    for (String s : stored) {
                        final String n = normalizeHost(s);
                        if (!n.isEmpty()) set.add(n);
                    }
                }
            } catch (Throwable ignore) {
            }
            allowlistCache = set;
            return set;
        }
    }

    public static boolean isHostAllowed(String host) {
        final String h = normalizeHost(host);
        if (h.isEmpty()) return false;
        final HashSet<String> set = allowlist();
        if (set.isEmpty()) return false;
        String cur = h;
        while (true) {
            if (set.contains(cur)) return true;
            final int dot = cur.indexOf('.');
            if (dot < 0) return false;
            cur = cur.substring(dot + 1);
            if (cur.indexOf('.') < 0) return false;
        }
    }

    public static void setHostAllowed(String host, boolean allowed) {
        final String h = normalizeHost(host);
        if (h.isEmpty()) return;
        synchronized (ALLOW_LOCK) {
            final HashSet<String> next = new HashSet<>(allowlist());
            if (allowed) {
                next.add(h);
            } else {
                next.remove(h);
            }
            allowlistCache = next;
            try {
                IosgramConfig.prefs().edit().putStringSet(KEY_ALLOWLIST, new HashSet<>(next)).apply();
            } catch (Throwable ignore) {
            }
        }
    }

    public static boolean enabledForHost(String host) {
        return enabled() && !isHostAllowed(host);
    }

    public static boolean shouldBlockPopupOrSubresource(Uri uri, boolean isMainFrame) {
        return shouldBlockPopupOrSubresource(uri, isMainFrame, null);
    }

    public static boolean shouldBlockPopupOrSubresource(Uri uri, boolean isMainFrame, String pageHost) {
        if (!enabled() || uri == null) return false;
        final String effectivePage = normalizeHost(pageHost);
        if (!effectivePage.isEmpty() && isHostAllowed(effectivePage)) return false;

        final String rawHost = uri.getHost();
        if (TextUtils.isEmpty(rawHost)) return false;
        final String h = rawHost.toLowerCase(Locale.ROOT);
        if (isMainFrame && isHostAllowed(h)) return false;

        final boolean blocked;
        if (isMainFrame) {
            blocked = isPopunderHost(h);
        } else {
            blocked = isSubresourceBlocked(uri, h, effectivePage);
        }
        if (blocked) {
            recordBlocked(uri.toString(), effectivePage);
        }
        return blocked;
    }

    private static boolean isSubresourceBlocked(Uri uri, String h, String pageHost) {
        final boolean thirdParty = isThirdParty(h, pageHost);
        // 1. Exact/suffix domain list
        if (isBlockedHost(h)) {
            return true;
        }
        // 2. Third-party ad/tracker subdomain prefixes (only when host is strictly third-party)
        if (thirdParty && !TextUtils.isEmpty(pageHost)) {
            for (String prefix : THIRD_PARTY_SUBDOMAIN_PREFIXES) {
                if (h.startsWith(prefix)) {
                    // Guard against short common domains like "an.ru" or "mc.com"
                    if (h.indexOf('.', prefix.length()) > 0) {
                        return true;
                    }
                }
            }
        }
        // 3. Path / query tokens
        final String path = uri.getEncodedPath();
        final String query = uri.getEncodedQuery();
        final String pq;
        if (!TextUtils.isEmpty(path) && !TextUtils.isEmpty(query)) {
            pq = (path + "?" + query).toLowerCase(Locale.ROOT);
        } else if (!TextUtils.isEmpty(path)) {
            pq = path.toLowerCase(Locale.ROOT);
        } else {
            pq = "";
        }
        if (!pq.isEmpty()) {
            for (String tok : ANY_SUBRESOURCE_PATH_TOKENS) {
                if (pq.contains(tok)) return true;
            }
            if (thirdParty) {
                for (String tok : THIRD_PARTY_PATH_TOKENS) {
                    if (pq.contains(tok)) return true;
                }
            }
        }
        return false;
    }

    public static WebResourceResponse intercept(WebResourceRequest request) {
        return intercept(request, null);
    }

    public static WebResourceResponse intercept(WebResourceRequest request, String pageHost) {
        if (request == null || !enabled()) return null;
        final Uri uri = request.getUrl();
        if (uri == null) return null;
        String resolvedPage = pageHost;
        if (TextUtils.isEmpty(resolvedPage)) {
            resolvedPage = extractRefererHost(request);
        }
        if (shouldBlockPopupOrSubresource(uri, request.isForMainFrame(), resolvedPage)) {
            return emptyResponseFor(uri, request);
        }
        return null;
    }

    public static void applyCosmeticRules(WebView webView) {
        if (webView == null) return;
        String host = null;
        try {
            final String u = webView.getUrl();
            if (!TextUtils.isEmpty(u)) {
                host = Uri.parse(u).getHost();
            }
        } catch (Throwable ignore) {
        }
        applyCosmeticRules(webView, host);
    }

    public static void applyCosmeticRules(WebView webView, String pageHost) {
        if (webView == null || !enabled()) return;
        if (!TextUtils.isEmpty(pageHost) && isHostAllowed(pageHost)) return;
        try {
            webView.evaluateJavascript(COSMETIC_JS, null);
        } catch (Throwable ignore) {
        }
    }

    /**
     * Strips known tracking query parameters (utm_*, fbclid, gclid, yclid, _openstat, etc.)
     * from an HTTP/HTTPS URL. Returns the original string if unchanged or disabled.
     */
    public static String stripTrackingParams(String url) {
        if (TextUtils.isEmpty(url) || !enabled() || url.indexOf('?') < 0) return url;
        try {
            final Uri uri = Uri.parse(url);
            final String scheme = uri.getScheme();
            if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
                return url;
            }
            if (isHostAllowed(uri.getHost())) {
                return url;
            }
            final String path = uri.getEncodedPath();
            if (!TextUtils.isEmpty(path)) {
                final String pLow = path.toLowerCase(Locale.ROOT);
                for (String hint : AUTH_PATH_HINTS) {
                    if (pLow.contains(hint)) return url;
                }
            }
            final Set<String> names = uri.getQueryParameterNames();
            if (names == null || names.isEmpty()) return url;
            boolean changed = false;
            for (String name : names) {
                if (isTrackingParam(name)) {
                    changed = true;
                    break;
                }
            }
            if (!changed) return url;
            final Uri.Builder builder = uri.buildUpon().clearQuery();
            for (String name : names) {
                if (isTrackingParam(name)) continue;
                for (String val : uri.getQueryParameters(name)) {
                    builder.appendQueryParameter(name, val);
                }
            }
            return builder.build().toString();
        } catch (Throwable ignore) {
            return url;
        }
    }

    private static boolean isTrackingParam(String name) {
        if (TextUtils.isEmpty(name)) return false;
        final String low = name.toLowerCase(Locale.ROOT);
        return low.startsWith("utm_") || TRACKING_PARAMS.contains(low);
    }

    private static String extractRefererHost(WebResourceRequest request) {
        try {
            final Map<String, String> headers = request.getRequestHeaders();
            if (headers == null) return null;
            String ref = headers.get("Referer");
            if (ref == null) ref = headers.get("referer");
            if (TextUtils.isEmpty(ref)) return null;
            return Uri.parse(ref).getHost();
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static boolean isThirdParty(String reqHost, String pageHost) {
        if (TextUtils.isEmpty(pageHost)) return true;
        final String a = registrableDomain(reqHost);
        final String b = registrableDomain(pageHost);
        if (a.isEmpty() || b.isEmpty()) return true;
        return !a.equals(b);
    }

    private static String registrableDomain(String host) {
        final String h = normalizeHost(host);
        if (h.isEmpty()) return "";
        final int last = h.lastIndexOf('.');
        if (last <= 0) return h;
        final int prev = h.lastIndexOf('.', last - 1);
        if (prev < 0) return h;
        final String tail2 = h.substring(prev + 1);
        if (MULTI_PART_TLDS.contains(tail2)) {
            final int prev2 = h.lastIndexOf('.', prev - 1);
            return prev2 < 0 ? h : h.substring(prev2 + 1);
        }
        return tail2;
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

    private static boolean isPopunderHost(String host) {
        String cur = host;
        while (true) {
            if (POPUNDER_DOMAINS.contains(cur)) return true;
            final int dot = cur.indexOf('.');
            if (dot < 0) return false;
            cur = cur.substring(dot + 1);
            if (cur.indexOf('.') < 0) return false;
        }
    }

    private static void recordBlocked(String url, String pageHost) {
        final long now = SystemClock.uptimeMillis();
        synchronized (DEDUP_LOCK) {
            for (int i = 0; i < DEDUP_SIZE; i++) {
                if (url.equals(DEDUP_KEYS[i]) && (now - DEDUP_TIMES[i]) < DEDUP_WINDOW_MS) {
                    return;
                }
            }
            DEDUP_KEYS[dedupCursor] = url;
            DEDUP_TIMES[dedupCursor] = now;
            dedupCursor = (dedupCursor + 1) % DEDUP_SIZE;
        }
        SESSION_BLOCKED.incrementAndGet();
        final String active = activePageHost;
        if (!active.isEmpty() && (TextUtils.isEmpty(pageHost) || active.equals(pageHost) || !isThirdParty(pageHost, active))) {
            PAGE_BLOCKED.incrementAndGet();
        }
    }

    private static WebResourceResponse emptyResponseFor(Uri uri, WebResourceRequest request) {
        final String path = uri.getEncodedPath() != null ? uri.getEncodedPath().toLowerCase(Locale.ROOT) : "";
        String accept = "";
        try {
            final Map<String, String> reqHeaders = request != null ? request.getRequestHeaders() : null;
            if (reqHeaders != null) {
                final String a = reqHeaders.get("Accept") != null ? reqHeaders.get("Accept") : reqHeaders.get("accept");
                if (a != null) accept = a.toLowerCase(Locale.ROOT);
            }
        } catch (Throwable ignore) {
        }

        final String mime;
        final String encoding;
        final int status;
        final String reason;
        final byte[] body;

        if (path.endsWith(".js") || path.endsWith(".mjs")) {
            mime = "application/javascript";
            encoding = "UTF-8";
            status = 200;
            reason = "OK";
            body = EMPTY_JS_BYTES;
        } else if (path.endsWith(".css")) {
            mime = "text/css";
            encoding = "UTF-8";
            status = 200;
            reason = "OK";
            body = EMPTY_BYTES;
        } else if (path.endsWith(".gif") || path.endsWith(".png") || path.endsWith(".jpg")
            || path.endsWith(".jpeg") || path.endsWith(".webp") || path.endsWith(".ico")
            || path.endsWith(".svg") || (accept.startsWith("image/") && !accept.contains("text/html"))) {
            mime = "image/gif";
            encoding = null;
            status = 200;
            reason = "OK";
            body = PIXEL_GIF_BYTES;
        } else if (path.endsWith(".json") || accept.contains("application/json")) {
            mime = "application/json";
            encoding = "UTF-8";
            status = 200;
            reason = "OK";
            body = EMPTY_JSON_BYTES;
        } else if (path.endsWith(".html") || path.endsWith(".htm") || accept.startsWith("text/html")) {
            mime = "text/html";
            encoding = "UTF-8";
            status = 200;
            reason = "OK";
            body = EMPTY_HTML_BYTES;
        } else if (path.endsWith(".xml") || accept.contains("application/xml")) {
            mime = "application/xml";
            encoding = "UTF-8";
            status = 200;
            reason = "OK";
            body = EMPTY_XML_BYTES;
        } else {
            mime = "text/plain";
            encoding = "UTF-8";
            status = 204;
            reason = "No Content";
            body = EMPTY_BYTES;
        }

        final HashMap<String, String> headers = new HashMap<>(4);
        headers.put("Access-Control-Allow-Origin", "*");
        headers.put("Cache-Control", "no-store");
        return new WebResourceResponse(mime, encoding, status, reason, headers, new ByteArrayInputStream(body));
    }
}
