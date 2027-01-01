package org.telegram.ui.iosgram.assistant;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramHttp;
import org.telegram.ui.iosgram.IosgramSheet;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.zip.Deflater;

/**
 * Telegram Bot API 10.4 HTML Widget (HTMLBubbles) toolkit:
 * <ul>
 *   <li>Zero-token local templates (countdown, pomodoro, tip calculator, habit tracker, status card, wheel).</li>
 *   <li>Strict validator matching Telegram limits: <= 32,768 B UTF-8 HTML, <= 4,096 B zlib level 9,
 *       no NUL bytes, no network APIs, no external URLs, no forbidden form/embed tags.</li>
 *   <li>Lightweight HTML/CSS/JS minifier.</li>
 *   <li>Strictly offline sandboxed preview WebView (no network, no file access, no JavascriptInterface).</li>
 *   <li>HD PNG card snapshot export and optional {@code sendWidget} via user's {@code @BotFather} token.</li>
 * </ul>
 */
public final class IosgramAssistantWidgets {

    public static final int MAX_RAW_BYTES = 32_768;
    public static final int MAX_ZLIB_BYTES = 4_096;

    private static final Pattern FORBIDDEN_TAGS = Pattern.compile("<\\s*(input|select|textarea|iframe|frame|object|embed|video|audio|base|script[^>]+src=|link[^>]+href=[\"']https?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern FORBIDDEN_NET = Pattern.compile("\\b(fetch|XMLHttpRequest|WebSocket|EventSource|sendBeacon|window\\.open|eval|Function)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern EXT_URL = Pattern.compile("(src|href|url)\\s*[=:(]\\s*['\"]?https?://", Pattern.CASE_INSENSITIVE);
    private static final Pattern HEIGHT_REL_UNIT = Pattern.compile("\\b\\d+(?:\\.\\d+)?(?:dvh|svh|lvh|vh)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern HEAVY_EFFECT = Pattern.compile("\\b(?:backdrop-filter|box-shadow|filter|opacity)\\s*:", Pattern.CASE_INSENSITIVE);

    private IosgramAssistantWidgets() {
    }

    public static final class ValidationResult {
        public final int rawBytes;
        public final int zlibBytes;
        public final boolean valid;
        public final ArrayList<String> errors = new ArrayList<>();
        public final ArrayList<String> warnings = new ArrayList<>();

        public ValidationResult(int rawBytes, int zlibBytes, boolean valid) {
            this.rawBytes = rawBytes;
            this.zlibBytes = zlibBytes;
            this.valid = valid;
        }
    }

    public static ValidationResult validate(String html) {
        final String s = html == null ? "" : html;
        final byte[] raw = s.getBytes(StandardCharsets.UTF_8);
        final int zlibLen = zlibSize(raw);
        final ValidationResult r = new ValidationResult(raw.length, zlibLen, true);
        final ArrayList<String> errs = r.errors;
        if (raw.length == 0) errs.add(IosgramConfig.t("Пустой HTML.", "Empty HTML."));
        if (s.indexOf('\0') >= 0) errs.add(IosgramConfig.t("Содержит запрещённый NUL-байт (U+0000).", "Contains forbidden NUL byte."));
        if (raw.length > MAX_RAW_BYTES) errs.add(IosgramConfig.t("Размер HTML превышает 32 КБ (" + raw.length + " Б).", "HTML exceeds 32 KB (" + raw.length + " B)."));
        if (zlibLen > MAX_ZLIB_BYTES) errs.add(IosgramConfig.t("Сжатый zlib (уровень 9) превышает 4 КБ (" + zlibLen + " Б).", "zlib level-9 size exceeds 4 KB (" + zlibLen + " B)."));
        if (FORBIDDEN_TAGS.matcher(s).find()) {
            errs.add(IosgramConfig.t("Запрещённые теги (<input>, <select>, <textarea>, <iframe>, <video> или внешний script/link).", "Forbidden tags (<input>, <select>, <textarea>, <iframe>, <video>, or external script/link)."));
        }
        if (FORBIDDEN_NET.matcher(s).find()) {
            errs.add(IosgramConfig.t("Запрещённые сетевые/динамические API (fetch, XHR, WebSocket, eval, window.open).", "Forbidden network/dynamic APIs (fetch, XHR, WebSocket, eval, window.open)."));
        }
        if (EXT_URL.matcher(s).find()) {
            r.warnings.add(IosgramConfig.t("Найдены внешние http(s)-ссылки в src/href/url — Telegram блокирует их (используй inline SVG или data:).", "External http(s) URLs in src/href/url are blocked by Telegram; use inline SVG or data: URIs."));
        }
        if (HEIGHT_REL_UNIT.matcher(s).find()) {
            r.warnings.add(IosgramConfig.t("Найдены единицы vh/dvh/svh/lvh — Telegram Widgets не поддерживают высоту относительно окна.", "Height-relative units (vh/dvh/svh/lvh) are not supported by Telegram Widgets."));
        }
        final java.util.regex.Matcher hm = HEAVY_EFFECT.matcher(s);
        int fxCount = 0;
        while (hm.find()) fxCount++;
        if (fxCount > 16) {
            r.warnings.add(IosgramConfig.t("Много blur/shadow/filter/opacity (" + fxCount + " > 16) — Telegram ограничивает до 16 таких элементов одновременно.", "Many shadow/filter/opacity rules (" + fxCount + " > 16); Telegram limits widgets to 16 at once."));
        }
        final ValidationResult out = new ValidationResult(raw.length, zlibLen, errs.isEmpty());
        out.errors.addAll(errs);
        out.warnings.addAll(r.warnings);
        return out;
    }

    public static int zlibSize(byte[] raw) {
        if (raw == null || raw.length == 0) return 0;
        final Deflater def = new Deflater(Deflater.BEST_COMPRESSION);
        try {
            def.setInput(raw);
            def.finish();
            final ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.min(raw.length, 4096));
            final byte[] buf = new byte[1024];
            while (!def.finished()) {
                final int n = def.deflate(buf);
                if (n <= 0) break;
                baos.write(buf, 0, n);
            }
            return baos.size();
        } finally {
            def.end();
        }
    }

    /** Safe conservative minifier (collapses whitespace and strips HTML/CSS block comments). */
    public static String minify(String html) {
        if (TextUtils.isEmpty(html)) return "";
        String s = html.replace("\r\n", "\n").replace("\r", "\n");
        s = s.replaceAll("<!--[\\s\\S]*?-->", "");
        s = s.replaceAll("/\\*[\\s\\S]*?\\*/", "");
        s = s.replaceAll(">\\s+<", "><");
        s = s.replaceAll("[ \\t]{2,}", " ");
        s = s.replaceAll("\\n\\s*", "\n").trim();
        return s;
    }

    public static String template(String id) {
        final String k = id == null ? "" : id.toLowerCase(Locale.US).trim();
        switch (k) {
            case "countdown":
                return "<!doctype html><meta charset=utf-8><style>"
                    + "*{box-sizing:border-box;margin:0;padding:0;font-family:-apple-system,system-ui,sans-serif}"
                    + "body{background:var(--tg-theme-secondary-bg-color,#1c1c1e);color:var(--tg-theme-text-color,#fff);padding:18px;border-radius:18px;text-align:center}"
                    + ".t{font-size:13px;opacity:.7;text-transform:uppercase;letter-spacing:.08em;margin-bottom:8px}"
                    + ".n{font-size:52px;font-weight:800;color:var(--tg-theme-button-color,#0a84ff);line-height:1}"
                    + ".s{font-size:15px;margin-top:6px;font-weight:600}"
                    + ".g{display:flex;justify-content:center;gap:12px;margin-top:14px}"
                    + ".b{background:var(--tg-theme-bg-color,#2c2c2e);padding:8px 12px;border-radius:12px;min-width:58px}"
                    + ".b b{display:block;font-size:18px}.b span{font-size:11px;opacity:.65}"
                    + "</style><div class=t id=ttl>До Нового года</div><div class=n id=d>--</div><div class=s>дней</div>"
                    + "<div class=g><div class=b><b id=h>00</b><span>час</span></div><div class=b><b id=m>00</b><span>мин</span></div><div class=b><b id=s>00</b><span>сек</span></div></div>"
                    + "<script>const tgt=new Date(new Date().getFullYear()+1,0,1,0,0,0);function u(){let r=Math.max(0,tgt-Date.now());"
                    + "d.textContent=Math.floor(r/864e5);h.textContent=String(Math.floor(r/36e5)%24).padStart(2,'0');"
                    + "m.textContent=String(Math.floor(r/6e4)%60).padStart(2,'0');s.textContent=String(Math.floor(r/1e3)%60).padStart(2,'0')}u();setInterval(u,1e3)</script>";
            case "pomodoro":
                return "<!doctype html><meta charset=utf-8><style>"
                    + "*{box-sizing:border-box;margin:0;padding:0;font-family:-apple-system,system-ui,sans-serif}"
                    + "body{background:var(--tg-theme-secondary-bg-color,#1c1c1e);color:var(--tg-theme-text-color,#fff);padding:18px;border-radius:18px;text-align:center}"
                    + ".c{font-size:48px;font-weight:800;font-variant-numeric:tabular-nums;margin:8px 0 14px}"
                    + ".r{display:flex;gap:8px;justify-content:center}"
                    + "button{border:0;border-radius:12px;padding:10px 18px;font-size:14px;font-weight:600;cursor:pointer;background:var(--tg-theme-bg-color,#2c2c2e);color:inherit}"
                    + ".p{background:var(--tg-theme-button-color,#0a84ff);color:var(--tg-theme-button-text-color,#fff)}"
                    + "</style><div style='font-size:13px;opacity:.7'>Фокус-таймер</div><div class=c id=v>25:00</div>"
                    + "<div class=r><button class=p id=go>Старт</button><button id=rs>Сброс</button><button id=md>5 мин</button></div>"
                    + "<script>let sec=1500,id=0,brk=0;const dr=()=>{v.textContent=String(Math.floor(sec/60)).padStart(2,'0')+':'+String(sec%60).padStart(2,'0')};"
                    + "go.onclick=()=>{if(id){clearInterval(id);id=0;go.textContent='Старт'}else{go.textContent='Пауза';id=setInterval(()=>{if(sec>0){sec--;dr()}else{clearInterval(id);id=0;go.textContent='Готово!'}},1e3)}};"
                    + "rs.onclick=()=>{clearInterval(id);id=0;sec=brk?300:1500;go.textContent='Старт';dr()};"
                    + "md.onclick=()=>{brk=!brk;md.textContent=brk?'25 мин':'5 мин';rs.onclick()};dr()</script>";
            case "habits":
                return "<!doctype html><meta charset=utf-8><style>"
                    + "*{box-sizing:border-box;margin:0;padding:0;font-family:-apple-system,system-ui,sans-serif}"
                    + "body{background:var(--tg-theme-secondary-bg-color,#1c1c1e);color:var(--tg-theme-text-color,#fff);padding:16px;border-radius:18px}"
                    + "h3{font-size:16px;margin-bottom:10px}.it{display:flex;align-items:center;justify-content:space-between;background:var(--tg-theme-bg-color,#2c2c2e);padding:10px 12px;border-radius:12px;margin-bottom:8px;cursor:pointer}"
                    + ".it.on{opacity:.65;text-decoration:line-through}.ck{width:22px;height:22px;border-radius:50%;border:2px solid var(--tg-theme-button-color,#0a84ff);display:grid;place-items:center;font-size:12px}"
                    + ".on .ck{background:var(--tg-theme-button-color,#0a84ff);color:#fff}"
                    + ".bar{height:6px;border-radius:3px;background:rgba(128,128,128,.25);overflow:hidden;margin-top:8px}.bar i{display:block;height:100%;background:var(--tg-theme-button-color,#0a84ff);width:0;transition:width .2s}"
                    + "</style><h3>Привычки на сегодня</h3><div id=l></div><div class=bar><i id=f></i></div>"
                    + "<script>const a=['Вода 2 литра','Прогулка 30 мин','Чтение 20 стр','Без телефона перед сном'];let st=[0,0,0,0];try{st=JSON.parse(localStorage.h)||st}catch(e){}"
                    + "function r(){l.innerHTML='';let c=0;a.forEach((t,i)=>{c+=st[i];const d=document.createElement('div');d.className='it'+(st[i]?' on':'');d.innerHTML='<span>'+t+'</span><span class=ck>'+(st[i]?'✓':'')+'</span>';d.onclick=()=>{st[i]^=1;try{localStorage.h=JSON.stringify(st)}catch(e){}r()};l.appendChild(d)});f.style.width=(c/a.length*100)+'%'};r()</script>";
            case "calc":
                return "<!doctype html><meta charset=utf-8><style>"
                    + "*{box-sizing:border-box;margin:0;padding:0;font-family:-apple-system,system-ui,sans-serif}"
                    + "body{background:var(--tg-theme-secondary-bg-color,#1c1c1e);color:var(--tg-theme-text-color,#fff);padding:12px;border-radius:18px}"
                    + ".d{text-align:right;font-size:32px;font-weight:700;padding:8px 10px 12px;overflow:hidden;text-overflow:ellipsis}"
                    + ".g{display:grid;grid-template-columns:repeat(4,1fr);gap:6px}"
                    + "button{border:0;border-radius:12px;height:44px;font-size:18px;font-weight:600;background:var(--tg-theme-bg-color,#2c2c2e);color:inherit}"
                    + ".o{background:var(--tg-theme-button-color,#0a84ff);color:var(--tg-theme-button-text-color,#fff)}"
                    + "</style><div class=d id=d>0</div><div class=g id=g></div>"
                    + "<script>const ks='C,±,%,÷,7,8,9,×,4,5,6,-,1,2,3,+,0,0,.,='.split(',');let cur='0',acc=null,op=null,clr=0;"
                    + "const u=()=>d.textContent=cur;ks.forEach((k,i)=>{if(i==17)return;const b=document.createElement('button');b.textContent=k;"
                    + "if(i==16)b.style.gridColumn='span 2';if('÷×-+='.includes(k))b.className='o';b.onclick=()=>{if(k=='C'){cur='0';acc=op=null}else if(k=='±')cur=String(-parseFloat(cur)||0);"
                    + "else if(k=='%')cur=String((parseFloat(cur)||0)/100);else if('÷×-+'.includes(k)){acc=parseFloat(cur);op=k;clr=1}else if(k=='='){if(op&&acc!==null){let x=parseFloat(cur);cur=String(op=='+'?acc+x:op=='-'?acc-x:op=='×'?acc*x:x?acc/x:0);op=null;acc=null;clr=1}}else{if(clr){cur=k=='.'?'0.':k;clr=0}else if(k=='.'&&cur.includes('.'))return;else cur=cur=='0'&&k!='.'?k:cur+k}u()};g.appendChild(b)})</script>";
            case "wheel":
                return "<!doctype html><meta charset=utf-8><style>"
                    + "*{box-sizing:border-box;margin:0;padding:0;font-family:-apple-system,system-ui,sans-serif}"
                    + "body{background:var(--tg-theme-secondary-bg-color,#1c1c1e);color:var(--tg-theme-text-color,#fff);padding:18px;border-radius:18px;text-align:center}"
                    + ".res{font-size:24px;font-weight:800;min-height:36px;margin:14px 0;color:var(--tg-theme-button-color,#0a84ff)}"
                    + "button{border:0;border-radius:14px;padding:12px 24px;font-size:15px;font-weight:700;background:var(--tg-theme-button-color,#0a84ff);color:#fff}"
                    + "</style><div style='font-size:13px;opacity:.7'>Случайный выбор</div><div class=res id=r>Нажми кнопку</div><button id=b>Крутить</button>"
                    + "<script>const a=['Да, точно!','Нет, пропустим','Отложить на завтра','Пицца','Суши','Фильм','Прогулка','Кофе'];"
                    + "b.onclick=()=>{let n=0,id=setInterval(()=>{r.textContent=a[Math.floor(Math.random()*a.length)];if(++n>14)clearInterval(id)},65)}</script>";
            case "status":
            default:
                return "<!doctype html><meta charset=utf-8><style>"
                    + "*{box-sizing:border-box;margin:0;padding:0;font-family:-apple-system,system-ui,sans-serif}"
                    + "body{background:var(--tg-theme-secondary-bg-color,#1c1c1e);color:var(--tg-theme-text-color,#fff);padding:16px;border-radius:18px}"
                    + ".top{display:flex;justify-content:space-between;align-items:center;margin-bottom:12px}"
                    + ".pill{background:#30d158;color:#000;font-size:11px;font-weight:700;padding:4px 10px;border-radius:99px}"
                    + ".row{display:flex;justify-content:space-between;padding:8px 0;border-top:1px solid rgba(128,128,128,.2);font-size:14px}"
                    + ".v{font-weight:600;color:var(--tg-theme-button-color,#0a84ff)}"
                    + "</style><div class=top><b>Карточка канала</b><span class=pill>ONLINE</span></div>"
                    + "<div class=row><span>Выпуск</span><span class=v>Каждый день 18:00</span></div>"
                    + "<div class=row><span>Реклама</span><span class=v>@admin</span></div>"
                    + "<div class=row><span>Чат</span><span class=v>Открыт</span></div>";
        }
    }

    public static String wrapWithThemeVars(String html) {
        final boolean dark = Theme.isCurrentThemeDark();
        final String bg = dark ? "#121214" : "#FFFFFF";
        final String sec = dark ? "#1C1C1E" : "#F2F2F7";
        final String txt = dark ? "#FFFFFF" : "#111114";
        final String hint = dark ? "#8E8E93" : "#6E6E73";
        final int acc = IosColors.accent();
        final String btn = String.format(Locale.US, "#%06X", acc & 0xFFFFFF);
        final String btnTxt = IosgramAssistantAvatarDrawable.contrastForeground(acc) == Color.BLACK ? "#000000" : "#FFFFFF";
        final String inject = "<style>:root{color-scheme:" + (dark ? "dark" : "light")
            + ";--tg-color-scheme:" + (dark ? "dark" : "light")
            + ";--tg-text-font-size:15px;--tg-text-line-height:1.35"
            + ";--tg-theme-bg-color:" + bg + ";--tg-theme-secondary-bg-color:" + sec
            + ";--tg-theme-text-color:" + txt + ";--tg-theme-hint-color:" + hint
            + ";--tg-theme-button-color:" + btn + ";--tg-theme-button-text-color:" + btnTxt
            + ";--tg-theme-link-color:" + btn + ";}html,body{margin:0;overflow:hidden;}</style>";
        if (html == null) return inject;
        final int idx = html.toLowerCase(Locale.US).indexOf("</head>");
        if (idx >= 0) return html.substring(0, idx) + inject + html.substring(idx);
        final java.util.regex.Matcher dm = Pattern.compile("(?is)^\\s*<!doctype[^>]*>").matcher(html);
        if (dm.find()) {
            return html.substring(0, dm.end()) + inject + html.substring(dm.end());
        }
        return inject + html;
    }

    /** Opens an interactive strictly-sandboxed offline preview sheet for the HTML widget. */
    public static void showPreviewSheet(Context context, String html, Runnable onExportPng) {
        if (context == null || TextUtils.isEmpty(html)) return;
        final ValidationResult vr = validate(html);
        final IosgramSheet sheet = new IosgramSheet(context, IosgramConfig.t("Предпросмотр виджета", "Widget preview")) {
            {
                final TextView meta = new TextView(context);
                meta.setTextSize(12);
                meta.setTextColor(vr.valid ? 0xFF30D158 : 0xFFFF453A);
                meta.setText(IosgramConfig.t(
                    "HTML: " + vr.rawBytes + " / 32768 Б, zlib: " + vr.zlibBytes + " / 4096 Б"
                        + (vr.valid ? " — подходит для Telegram" : " — есть ошибки"),
                    "HTML: " + vr.rawBytes + " / 32768 B, zlib: " + vr.zlibBytes + " / 4096 B"
                        + (vr.valid ? " — valid" : " — invalid")
                ));
                content.addView(meta, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 4, 16, 8));

                final WebView wv = new WebView(context);
                wv.setBackgroundColor(Color.TRANSPARENT);
                final WebSettings ws = wv.getSettings();
                ws.setJavaScriptEnabled(true);
                ws.setDomStorageEnabled(false);
                ws.setDatabaseEnabled(false);
                ws.setAllowFileAccess(false);
                ws.setAllowContentAccess(false);
                ws.setBlockNetworkLoads(true);
                ws.setBlockNetworkImage(true);
                ws.setJavaScriptCanOpenWindowsAutomatically(false);
                ws.setSupportMultipleWindows(false);
                ws.setBuiltInZoomControls(false);
                wv.setWebChromeClient(new WebChromeClient() {
                    @Override
                    public boolean onConsoleMessage(ConsoleMessage cm) {
                        return true;
                    }
                });
                wv.setWebViewClient(new WebViewClient() {
                    @Override
                    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                        final String u = request != null && request.getUrl() != null ? request.getUrl().toString() : "";
                        if (!u.startsWith("https://widget.iosgram.local/") && !u.startsWith("data:")) {
                            return new WebResourceResponse("text/plain", "utf-8", 403, "Blocked", null, new ByteArrayInputStream(new byte[0]));
                        }
                        return null;
                    }

                    @Override
                    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                        return true;
                    }
                });
                wv.loadDataWithBaseURL("https://widget.iosgram.local/", wrapWithThemeVars(html), "text/html", StandardCharsets.UTF_8.name(), null);
                content.addView(wv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 340, 16, 4, 16, 10));

                if (onExportPng != null) {
                    final TextView pngBtn = new TextView(context);
                    pngBtn.setText(IosgramConfig.t("Сохранить как PNG-карточку", "Save as PNG card"));
                    pngBtn.setTextSize(15);
                    pngBtn.setGravity(Gravity.CENTER);
                    pngBtn.setTextColor(IosgramAssistantAvatarDrawable.contrastForeground(IosColors.accent()));
                    pngBtn.setBackground(Theme.createRoundRectDrawable(dp(12), IosColors.accent()));
                    pngBtn.setOnClickListener(v -> {
                        try {
                            final int w = Math.max(200, wv.getWidth());
                            final int h = Math.max(120, wv.getHeight());
                            final Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                            final Canvas c = new Canvas(bmp);
                            c.drawColor(Theme.isCurrentThemeDark() ? 0xFF121214 : 0xFFFFFFFF);
                            wv.draw(c);
                            final File out = new File(IosgramAssistantConfig.mediaDir(), "widget_card_" + System.currentTimeMillis() + ".png");
                            IosgramAssistantMedia.savePng(bmp, out);
                            bmp.recycle();
                            IosgramAssistantWidgets.lastSnapshotFile = out.getAbsolutePath();
                            dismiss();
                            onExportPng.run();
                        } catch (Throwable e) {
                            FileLog.e(e);
                        }
                    });
                    content.addView(pngBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 46, 16, 4, 16, 12));
                }
                setOnDismissListener(d -> {
                    try {
                        wv.stopLoading();
                        wv.removeAllViews();
                        wv.destroy();
                    } catch (Throwable ignore) {
                    }
                });
            }
        };
        sheet.show();
    }

    public static volatile String lastSnapshotFile = "";

    public static File saveHtmlFile(String html) {
        if (TextUtils.isEmpty(html)) return null;
        try {
            final File f = new File(IosgramAssistantConfig.mediaDir(), "widget_" + System.currentTimeMillis() + ".html");
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(html.getBytes(StandardCharsets.UTF_8));
            }
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    /** Sends an HTML widget via the user's own @BotFather bot token (blocking; call off UI thread). */
    public static String sendViaBotApi(String botToken, long chatId, String html, String title) {
        if (TextUtils.isEmpty(botToken)) {
            return IosgramConfig.t("Не указан токен бота (@BotFather).", "Missing @BotFather bot token.");
        }
        try {
            final String url = "https://api.telegram.org/bot" + botToken.trim() + "/sendWidget";
            final JSONObject body = new JSONObject();
            body.put("chat_id", chatId);
            body.put("html", html);
            if (!TextUtils.isEmpty(title)) body.put("caption", title);
            final IosgramHttp.HttpResult res = IosgramHttp.postJson(url, null, body.toString(), 10_000, 20_000, 128 * 1024);
            final String resp = res != null ? res.body : "";
            if (TextUtils.isEmpty(resp)) {
                return IosgramConfig.t("Пустой ответ от Telegram Bot API.", "Empty response from Telegram Bot API.");
            }
            final JSONObject jo = new JSONObject(resp);
            if (jo.optBoolean("ok", false)) return "OK";
            final String desc = jo.optString("description", resp);
            final String safeDesc = IosgramAssistantLlm.redactSecrets(desc);
            if (desc.contains("INPUT_MEDIA_WIDGET_NOT_ALLOWED") || desc.contains("not allowed")) {
                return IosgramConfig.t(
                    "Telegram отклонил `sendWidget` (" + safeDesc + "). Убедись, что ты нажал `/start` в личном чате со своим ботом (в продакшене Bot API 10.4 виджеты разрешены только в личных чатах и не пересылаются). Также можно экспортировать `.html` или PNG-карточку.",
                    "Telegram rejected `sendWidget` (" + safeDesc + "). Make sure you pressed `/start` in a private chat with your bot (in Bot API 10.4 production, widgets are restricted to private chats and cannot be forwarded). You can also export `.html` or a PNG card."
                );
            }
            if (desc.contains("bot was blocked") || desc.contains("chat not found") || desc.contains("can't initiate")) {
                return IosgramConfig.t(
                    "Бот не может написать первым (" + safeDesc + "). Открой чат со своим ботом и нажми `/start`, затем повтори отправку.",
                    "Bot cannot initiate the chat (" + safeDesc + "). Open your bot, tap `/start`, and try again."
                );
            }
            return "Telegram API: " + IosgramAssistantLlm.redactSecrets(desc);
        } catch (Throwable e) {
            return IosgramAssistantLlm.redactSecrets(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }
}
