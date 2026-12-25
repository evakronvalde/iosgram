package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.ProxyListActivity;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

public class IosgramWsProxyActivity extends UniversalFragment {
    private static final int ID_AUTO_RESTART = 14;
    private static final int ID_CF = 4;
    private static final int ID_DIAG = 13;
    private static final int ID_DISABLE_ON_VPN = 15;
    private static final int ID_ENABLED = 1;
    private static final int ID_FRONTEND = 12;
    private static final int ID_MODE = 2;
    private static final int ID_NO_TLS = 6;
    private static final int ID_POOL = 9;
    private static final int ID_PORT = 3;
    private static final int ID_PROXY_LIST = 10;
    private static final int ID_WARP_CREATE = 7;
    private static final int ID_WARP_DELETE = 8;
    private static final int ID_WARP_IMPORT = 11;
    private static final int ID_WARP_IMPORT_FILE = 28;
    private static final int ID_WARP_RETUNE = 22;
    private static final int ID_WARP_MTU = 25;
    private static final int ID_WARP_ENDPOINT_PICKER = 26;
    private static final int ID_WARP_OBF = 27;
    private static final int ID_WORKER = 5;
    private static final int ID_WORKER_CHECK = 21;
    private static final int ID_WORKER_BYEDPI = 23;
    private static final int ID_WORKER_EDGE_IP = 24;
    private boolean busy;
    private boolean retuningWarp;
    private String lastError;
    private final Runnable statsTick = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity.1
        @Override // java.lang.Runnable
        public void run() {
            if (IosgramWsProxyActivity.this.listView != null && IosgramWsProxyActivity.this.listView.adapter != null && IosgramWsProxy.isRunning()) {
                IosgramWsProxyActivity.this.listView.adapter.update(false);
            }
            AndroidUtilities.runOnUIThread(this, 2000L);
        }
    };
    private String warpStage;

        interface TextResult {
        void done(String str);
    }

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    protected boolean onLongClick(UItem uItem, View view, int i, float f, float f2) {
        return false;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    public static CharSequence title() {
        return IosgramConfig.t("WS-прокси", "WS Proxy");
    }

    public View createView(Context context) {
        setHasOwnBackground(true);
        this.fragmentView = super.createView(context);
        this.listView.setSections();
        this.listView.setSectionsDrawBackground(true);
        return this.fragmentView;
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    protected CharSequence getTitle() {
        return title();
    }

    public void onResume() {
        super.onResume();
        AndroidUtilities.cancelRunOnUIThread(this.statsTick);
        AndroidUtilities.runOnUIThread(this.statsTick, 2000L);
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(false);
    }

    public void onPause() {
        super.onPause();
        AndroidUtilities.cancelRunOnUIThread(this.statsTick);
    }

    private static UItem icon(UItem uItem, int i) {
        uItem.iconResId = i;
        return uItem;
    }

    private CharSequence stateText() {
        if (this.busy) {
            return IosgramConfig.t("Запуск…", "Starting…");
        }
        if (!IosgramWsProxy.isRunning()) {
            return IosgramConfig.t("Выключен", "Off");
        }
        return IosgramConfig.t("Работает (127.0.0.1:" + IosgramWsProxy.port() + ")", "Running (127.0.0.1:" + IosgramWsProxy.port() + ")");
    }

    protected void fillItems(ArrayList<UItem> arrayList, UniversalAdapter universalAdapter) {
        String strT;
        boolean zIsRunning = IosgramWsProxy.isRunning();
        arrayList.add(UItem.asHeader(IosgramConfig.t("Локальный прокси", "Local Proxy")));
        boolean z = true;
        UItem uItemIcon = icon(UItem.asCheck(1, IosgramConfig.t("WS-прокси", "WS Proxy")), R.drawable.ios_item_list_icons_proxy);
        if (!zIsRunning && !this.busy) {
            z = false;
        }
        arrayList.add(uItemIcon.setChecked(z));
        arrayList.add(icon(UItem.asCheck(15, IosgramConfig.t("Отключать прокси при активном VPN", "Disable Proxy When VPN is Active")), R.drawable.ios_item_list_icons_key).setChecked(IosgramVpnProxyGuard.enabled()));
        arrayList.add(UItem.asButton(2, R.drawable.ios_item_list_icons_shuffle, IosgramConfig.t("Маршрут", "Route"), IosgramWsProxy.modeTitle(IosgramWsProxy.mode())));
        arrayList.add(UItem.asButton(12, R.drawable.ios_item_list_icons_cellular, IosgramConfig.t("Тип", "Type"), IosgramWsProxy.mtFrontend() ? "MTProto" : "SOCKS5"));
        arrayList.add(UItem.asButton(3, R.drawable.ios_item_list_icons_link, IosgramConfig.t("Порт", "Port"), String.valueOf(IosgramWsProxy.port())));
        arrayList.add(UItem.asButton(9, R.drawable.ios_item_list_icons_multiple, IosgramConfig.t("Соединений в запасе", "Pooled Connections"), String.valueOf(IosgramWsProxy.poolSize())));
        arrayList.add(UItem.asButton(13, R.drawable.ios_item_list_icons_speed, IosgramConfig.t("Проверить соединение", "Test Connection")));
        if (IosgramWsProxyLog.hasError() || (this.lastError != null && !zIsRunning)) {
            arrayList.add(UItem.asButton(19, R.drawable.ios_item_list_icons_file, IosgramConfig.t("Сохранить лог ошибки (.txt)", "Save Error Log (.txt)")));
        }
        StringBuilder sb = new StringBuilder();
        sb.append(stateText());
        String strStatusLine = IosgramWsProxyWatchdog.statusLine();
        if (zIsRunning && strStatusLine != null) {
            sb.append("\n");
            sb.append(strStatusLine);
        }
        if (this.lastError != null && !zIsRunning) {
            sb.append("\n");
            sb.append(this.lastError);
        }
        String strFailureBanner = IosgramWsProxyLog.lastFailureBanner();
        if (strFailureBanner != null && !strFailureBanner.isEmpty()) {
            sb.append("\n⚠️ ");
            sb.append(strFailureBanner);
        }
        String strStats = IosgramWsProxy.stats();
        if (zIsRunning && strStats != null) {
            sb.append("\n");
            sb.append(prettyStats(strStats));
        }
        sb.append("\n\n");
        sb.append(IosgramConfig.t("Telegram подключается к серверам через WebSocket (как веб-версия), домены Cloudflare, свой CF Worker или WARP — это помогает, когда обычное соединение блокируется. Прокси работает внутри приложения и сам выбирается в списке прокси (127.0.0.1). Тип по умолчанию — MTProto, SOCKS5 можно выбрать; маршрут WARP работает только с MTProto.", "Telegram reaches its servers through WebSocket (like the web version), Cloudflare domains, your own CF Worker or WARP — useful when the usual connection is blocked. The proxy runs inside the app and is selected in the proxy list automatically (127.0.0.1). MTProto is the default type, SOCKS5 is optional; the WARP route works only with MTProto."));
        arrayList.add(UItem.asShadow(sb.toString()));
        arrayList.add(UItem.asHeader("Cloudflare"));
        String strCfDomains = IosgramWsProxy.cfDomains();
        arrayList.add(UItem.asButton(4, R.drawable.ios_item_list_icons_language, IosgramConfig.t("Свои домены", "Own Domains"), strCfDomains.isEmpty() ? IosgramConfig.t("Встроенные", "Built-in") : String.valueOf(strCfDomains.split("[\\s,;|]+").length)));
        String strWorkerDomain = IosgramWsProxy.workerDomain();
        final boolean hasWorker = !strWorkerDomain.trim().isEmpty();
        int i = R.drawable.ios_item_list_icons_bot;
        String workerDisplay = hasWorker ? strWorkerDomain : IosgramConfig.t("Нет", "None");
        arrayList.add(UItem.asButton(5, i, "CF Worker", workerDisplay));
        arrayList.add(UItem.asButton(16, R.drawable.ios_item_list_icons_shuffle, IosgramConfig.t("Протокол Worker", "Worker Protocol"), IosgramWsProxy.workerTransportTitle(IosgramWsProxy.workerTransport())));
        if (hasWorker) {
            arrayList.add(UItem.asButton(ID_WORKER_CHECK, R.drawable.ios_item_list_icons_speed, IosgramConfig.t("Проверить CF Worker", "Check CF Worker")));
            arrayList.add(icon(UItem.asCheck(ID_WORKER_BYEDPI, IosgramConfig.t("Worker через встроенный ByeDPI", "Worker via built-in ByeDPI")), R.drawable.ios_item_list_icons_key).setChecked(IosgramWsProxy.workerUseByeDpi()));
            String edgeIp = IosgramWsProxy.workerEdgeIp();
            arrayList.add(UItem.asButton(ID_WORKER_EDGE_IP, R.drawable.ios_item_list_icons_link, IosgramConfig.t("Cloudflare IP для Worker", "Worker Cloudflare IP"), edgeIp.isEmpty() ? IosgramConfig.t("Авто (DNS)", "Auto (DNS)") : edgeIp));
        }
        arrayList.add(icon(UItem.asCheck(6, IosgramConfig.t("CF без TLS (порт 80)", "CF without TLS (port 80)")), R.drawable.ios_item_list_icons_wifi).setChecked(IosgramWsProxy.cfNoTls()));
        arrayList.add(UItem.asShadow(IosgramConfig.t("Домены — свои домены на Cloudflare, проксирующие kws*.web.telegram.org (через запятую). Worker — адрес своего Cloudflare Worker (например, name.user.workers.dev). Встроенный ByeDPI десинхронизирует TLS/HTTP к workers.dev (используется тот же пресет, что и для музыки); при сбое DNS (no such host) прокси автоматически пробует чистые Cloudflare Anycast IP. Chunk Relay требует dashboard-worker.js с CHUNK_RELAY (Regstar2); для Flowseal выберите WebSocket (/apiws).", "Domains — your own Cloudflare domains proxying kws*.web.telegram.org (comma-separated). Worker — your Cloudflare Worker address (e.g. name.user.workers.dev). Built-in ByeDPI desynchronizes TLS/HTTP to workers.dev using your active DPI preset; on DNS failure (no such host) clean Cloudflare Anycast IPs are tried automatically. Chunk Relay requires Regstar2 dashboard-worker.js with CHUNK_RELAY; for Flowseal choose WebSocket (/apiws).")));
        arrayList.add(UItem.asHeader("WARP"));
        if (IosgramWsProxy.hasWarpProfile()) {
            String curEp = IosgramWsProxy.currentWarpEndpoint();
            String shortEp = curEp != null ? curEp.trim() : "";
            if (shortEp.startsWith("engage.cloudflareclient.com:")) {
                shortEp = "engage…:" + shortEp.substring("engage.cloudflareclient.com:".length());
            }
            String colo = IosgramWsProxy.warpColo();
            String epWithColo = shortEp;
            if (colo != null && !colo.isEmpty() && (shortEp.length() + colo.length() + 3) <= 24) {
                epWithColo = shortEp + " (" + colo + ")";
            }
            String epBadge = epWithColo;
            if (IosgramWsProxy.isWarpDownlinkStalled()) {
                epBadge = "⚠ " + epWithColo;
            } else if (IosgramWsProxy.prefs().contains("warp_verified")) {
                boolean ver = IosgramWsProxy.prefs().getBoolean("warp_verified", false);
                epBadge = (ver ? "✓ " : "⚠ ") + epWithColo;
            }
            arrayList.add(UItem.asButton(ID_WARP_ENDPOINT_PICKER, R.drawable.ios_item_list_icons_link,
                IosgramConfig.t("Эндпоинт", "Endpoint"),
                epBadge));
            String retuneTitle = (this.busy && this.retuningWarp && this.warpStage != null)
                ? this.warpStage
                : IosgramConfig.t("Проверить и автоподобрать", "Check & Auto-Tune");
            arrayList.add(UItem.asButton(ID_WARP_RETUNE, R.drawable.ios_item_list_icons_speed, retuneTitle));
            arrayList.add(UItem.asButton(ID_WARP_MTU, R.drawable.ios_item_list_icons_shuffle,
                "MTU",
                formatWarpMtu(IosgramWsProxy.warpMtu())));
            arrayList.add(UItem.asButton(ID_WARP_OBF, R.drawable.ios_item_list_icons_key,
                IosgramConfig.t("Маскировка", "Obfuscation"),
                IosgramWsProxy.warpObfSummary()));
            String recreateTitle = (this.busy && !this.retuningWarp && this.warpStage != null)
                ? this.warpStage
                : IosgramConfig.t("Пересоздать профиль", "Recreate Profile");
            arrayList.add(UItem.asButton(7, R.drawable.ios_item_list_icons_update, recreateTitle));
            arrayList.add(UItem.asButton(8, IosgramConfig.t("Удалить профиль", "Delete Profile")).red());
        } else {
            int i2 = R.drawable.ios_item_list_icons_add;
            if (!this.busy || (strT = this.warpStage) == null) {
                strT = IosgramConfig.t("Создать профиль WARP", "Create WARP Profile");
            }
            arrayList.add(UItem.asButton(7, i2, strT));
        }
        arrayList.add(UItem.asButton(11, R.drawable.ios_item_list_icons_file, IosgramConfig.t("Вставить из буфера", "Paste from Clipboard")));
        arrayList.add(UItem.asButton(ID_WARP_IMPORT_FILE, R.drawable.ios_item_list_icons_folder, IosgramConfig.t("Выбрать файл конфига", "Import Config File")));
        arrayList.add(UItem.asShadow(IosgramConfig.t("Бесплатный профиль Cloudflare WARP с маскировкой AmneziaWG 3.1/2.0 (динамические CPS-пакеты DNS/STUN/QUIC/DTLS/SIP, случайный padding и тайминги рекея). Работает внутри прокси без VPN-разрешения. Автоподбор проверяет по 6 разных подсетей параллельно (162.159.*, 8.*, 188.114.*), при неудаче пробует другие маскировки и пониженный MTU, а найденный туннель переиспользует без переподключения.\n\nПоддерживается импорт отдельных конфигов AmneziaWG (.conf, ссылки vpn:// и JSON-экспорт, включая PresharedKey, ListenPort, диапазоны PersistentKeepalive, пустые I1–I5 и поля генераторов). Импортированный конфиг закрепляется без автоперезаписи; при необходимости нажмите «Проверить и автоподобрать».\n\nМаршрут «Только WARP (AmneziaWG)» не переключается на Cloudflare; если нужен запасной переход, выберите «Сначала WARP, затем запасные».", "A free Cloudflare WARP profile with AmneziaWG 3.1/2.0 obfuscation (dynamic DNS/STUN/QUIC/DTLS/SIP CPS packets, random payload padding, and rekey timings). Runs inside the proxy without VPN permission. Auto-tune probes 6 distinct subnets in parallel (162.159.*, 8.*, 188.114.*), automatically rotates masks and lowers MTU if the initial attempts fail, and reuses the verified live tunnel without reopening a new UDP socket.\n\nSupports importing standalone AmneziaWG configs (.conf files, vpn:// links, and JSON exports, including PresharedKey, ListenPort, PersistentKeepalive ranges, empty I1–I5, and standard generator fields). Imported configs are kept verbatim without automatic overwriting; tap «Check & Auto-Tune» if you want to retune them.\n\n«WARP only (AmneziaWG)» never silently switches to Cloudflare; use «WARP first, then fallbacks» if you want backup routes.")));
        arrayList.add(UItem.asHeader(IosgramConfig.t("Диагностика (по запросу)", "Diagnostics (On-Demand)")));
        arrayList.add(UItem.asButton(17, R.drawable.ios_item_list_icons_update,
            this.capturingDiag
                ? IosgramConfig.t("Запись лога… (перезапуск + тест)", "Capturing log… (restart + test)")
                : IosgramConfig.t("Перезапустить и записать лог", "Restart & Capture Log")));
        final int logCount = IosgramWsProxyLog.entryCount();
        arrayList.add(UItem.asButton(18, R.drawable.ios_item_list_icons_chat,
            IosgramConfig.t("Просмотр отчёта и причин", "View Report & Causes"),
            logCount > 0 ? String.valueOf(logCount) : IosgramConfig.t("Пусто", "Empty")));
        arrayList.add(UItem.asButton(19, R.drawable.ios_item_list_icons_file,
            IosgramConfig.t("Сохранить лог в файл (.txt)", "Save Log to File (.txt)")));
        if (logCount > 0 || IosgramWsProxyLog.hasError()) {
            arrayList.add(UItem.asButton(20, IosgramConfig.t("Очистить буфер ошибок", "Clear Error Buffer")).red());
        }
        arrayList.add(UItem.asShadow(IosgramConfig.t(
            "Постоянное логирование отключено (нулевая нагрузка на батарею). События фиксируются только при запуске (12 с), ошибках подключения или по кнопке «Перезапустить и записать лог». Каждая ошибка автоматически размечается с учётом реалий РФ (ТСПУ/DPI сброс SNI, таймаут TLS 16 КБ, подмена DNS, IPv6, CF Worker 403/522/1101, WSS Upgrade, Doze/VPN). Все секреты, адреса Worker/доменов и ключи WARP скрываются перед сохранением.",
            "Continuous logging is OFF (zero battery overhead). Events are captured only during startup (12 s), connection errors, or manual «Restart & Capture Log». Errors are automatically tagged with human & AI readable cause codes. Secrets, Worker URLs, domains, and WARP keys are redacted before export.")));
        arrayList.add(UItem.asShadow(IosgramConfig.t("Основано на tg-ws-proxy (Flowseal) и форке Regstar2 для Android.", "Based on tg-ws-proxy (Flowseal) and the Regstar2 Android fork.")));
    }

    private static String prettyStats(String str) {
        int i = 61;
        String str2 = "0";
        if (str.startsWith("mt;")) {
            HashMap map = new HashMap();
            for (String str3 : str.substring(3).split(";")) {
                int iIndexOf = str3.indexOf(61);
                if (iIndexOf > 0) {
                    map.put(str3.substring(0, iIndexOf), str3.substring(iIndexOf + 1));
                }
            }
            String str4 = (String) map.get("actual_backend");
            String selectedBackend = (String) map.get("selected_backend");
            boolean fbUsed = "true".equals(map.get("fallback_used"));
            StringBuilder sb = new StringBuilder();
            sb.append(IosgramConfig.t("Маршрут сейчас: ", "Current route: "));
            if (str4 == null || str4.isEmpty() || "none".equals(str4)) {
                if (selectedBackend != null && !selectedBackend.isEmpty() && !"none".equals(selectedBackend)) {
                    sb.append(routeName(selectedBackend)).append(IosgramConfig.t(" (ожидание…)", " (waiting…)"));
                } else {
                    sb.append(routeName((String) map.get("outbound")));
                }
            } else {
                sb.append(routeName(str4));
                if (fbUsed && selectedBackend != null && !selectedBackend.isEmpty() && !"none".equals(selectedBackend) && !selectedBackend.equals(str4)) {
                    sb.append(IosgramConfig.t(" (резерв вместо ", " (fallback from "));
                    sb.append(routeName(selectedBackend)).append(')');
                }
            }
            sb.append("\n");
            sb.append(IosgramConfig.t("Соединений: ", "Connections: "));
            sb.append(map.containsKey("active") ? (String) map.get("active") : "0");
            sb.append(IosgramConfig.t(" активных из ", " active of "));
            sb.append(map.containsKey("total") ? (String) map.get("total") : "0");
            sb.append(", ↑ ");
            sb.append(bytes((String) map.get("bytes_up")));
            sb.append(" ↓ ");
            sb.append(bytes((String) map.get("bytes_down")));
            String str5 = (String) map.get("connect_ms");
            if (str5 != null && !"0".equals(str5)) {
                sb.append(IosgramConfig.t(", пинг ", ", ping "));
                sb.append(str5);
                sb.append(IosgramConfig.t(" мс", " ms"));
            }
            String str6 = (String) map.get("handshake_rejected");
            if (str6 != null && !str6.isEmpty() && !"0".equals(str6)) {
                sb.append("\n");
                sb.append(IosgramConfig.t("Отклонено рукопожатий: ", "Rejected handshakes: "));
                sb.append(str6);
            }
            if ("true".equals(map.get("force_test_dc"))) {
                sb.append("\n");
                sb.append(IosgramConfig.t("Режим тестовых DC!", "Test DC mode!"));
            }
            String strReason = (String) map.get("route_reason");
            if ("test_dc_worker_unsupported".equals(strReason)) {
                sb.append("\n");
                sb.append(IosgramConfig.t("CF Worker не поддерживает тестовый сервер Telegram", "CF Worker does not support Telegram test server"));
            }
            if ("false".equals(map.get("mtproto_duplex_verified"))
                    && "0".equals(map.get("bytes_down"))
                    && ("awg_warp".equals(str4) || "awg_warp".equals(selectedBackend)
                        || IosgramWsProxy.MODE_WARP.equals(IosgramWsProxy.mode()))) {
                long upVal = 0;
                try { upVal = Long.parseLong(String.valueOf(map.get("bytes_up"))); } catch (Throwable ignore) {}
                if (upVal >= 1536L) {
                    sb.append("\n");
                    sb.append(IosgramConfig.t("Входящие заблокированы — автосмена узла и I1…", "Downlink stalled — rotating endpoint and I1…"));
                }
            }
            String str7 = (String) map.get("last_error");
            if (str7 != null && !str7.isEmpty() && !"none".equals(str7)) {
                sb.append("\n");
                sb.append(IosgramConfig.t("Последняя ошибка: ", "Last error: "));
                if (str7.contains("test DC")) {
                    sb.append(IosgramConfig.t("маршрут CF Worker не используется для тестового сервера Telegram", str7));
                } else {
                    sb.append(str7);
                }
            }
            return sb.toString();
        }
        String[] strArrSplit = str.split(" ");
        int length = strArrSplit.length;
        int i2 = 0;
        String str8 = "0";
        String str9 = str8;
        String str10 = str9;
        String str11 = str10;
        String str12 = str11;
        String str13 = str12;
        while (i2 < length) {
            String str14 = strArrSplit[i2];
            String[] strArr = strArrSplit;
            int iIndexOf2 = str14.indexOf(i);
            int i3 = length;
            if (iIndexOf2 > 0) {
                String strSubstring = str14.substring(0, iIndexOf2);
                String strSubstring2 = str14.substring(iIndexOf2 + 1);
                strSubstring.hashCode();
                switch (strSubstring) {
                    case "tcp_fb":
                        str11 = strSubstring2;
                        break;
                    case "worker":
                        str10 = strSubstring2;
                        break;
                    case "cf":
                        str9 = strSubstring2;
                        break;
                    case "up":
                        str12 = strSubstring2;
                        break;
                    case "ws":
                        str8 = strSubstring2;
                        break;
                    case "down":
                        str13 = strSubstring2;
                        break;
                    case "total":
                        str2 = strSubstring2;
                        break;
                }
            }
            i2++;
            strArrSplit = strArr;
            length = i3;
            i = 61;
        }
        return IosgramConfig.t("Соединений: " + str2 + " (WS " + str8 + ", CF " + str9 + ", Worker " + str10 + ", TCP " + str11 + "), ↑ " + str12 + " ↓ " + str13, "Connections: " + str2 + " (WS " + str8 + ", CF " + str9 + ", Worker " + str10 + ", TCP " + str11 + "), ↑ " + str12 + " ↓ " + str13);
    }

    private static String routeName(String str) {
        if (str == null || str.isEmpty() || "none".equals(str)) {
            return IosgramConfig.t("ещё нет", "none yet");
        }
        str.hashCode();
        switch (str) {
            case "awg_warp":
                return "WARP";
            case "cf_proxy_ws":
                return "Cloudflare";
            case "direct_ws":
                return "WebSocket";
            case "tcp_fallback":
                return "TCP";
            case "cf_worker_ws":
            case "worker_ws":
                return "CF Worker";
            default:
                return str;
        }
    }

    private static String bytes(String str) {
        long j = 0;
        if (str != null) {
            try {
                j = Long.parseLong(str.trim());
            } catch (Exception unused) {
            }
        }
        if (j >= 1024) {
            return j < 1048576 ? String.format(Locale.US, "%.1f KB", Float.valueOf(j / 1024.0f)) : String.format(Locale.US, "%.1f MB", Float.valueOf(j / 1048576.0f));
        }
        return j + " B";
    }

        public void refresh() {
        if (this.listView == null || this.listView.adapter == null) {
            return;
        }
        this.listView.adapter.update(true);
    }

    private void restartIfRunning() {
        if (IosgramWsProxy.isRunning()) {
            this.busy = true;
            refresh();
            IosgramWsProxy.start(new IosgramWsProxy.Callback() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda0
                @Override // org.telegram.ui.iosgram.IosgramWsProxy.Callback
                public final void run(boolean z, String str) {
                    IosgramWsProxyActivity.this.lambda_restartIfRunning_0(z, str);
                }
            });
        }
    }

        public void lambda_restartIfRunning_0(boolean z, String str) {
        this.busy = false;
        this.lastError = str;
        refresh();
    }

    protected void onClick(UItem uItem, View view, int i, float f, float f2) {
        CharSequence charSequenceCoerceToText;
        String string = null;
        switch (uItem.id) {
            case 1:
                if (!this.busy) {
                    if (IosgramWsProxy.isRunning()) {
                        IosgramWsProxy.stop(new IosgramWsProxy.Callback() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda20
                            @Override // org.telegram.ui.iosgram.IosgramWsProxy.Callback
                            public final void run(boolean z, String str) {
                                IosgramWsProxyActivity.this.lambda_onClick_1(z, str);
                            }
                        });
                        this.lastError = null;
                        refresh();
                    } else {
                        this.busy = true;
                        this.lastError = null;
                        refresh();
                        IosgramWsProxy.start(new IosgramWsProxy.Callback() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda2
                            @Override // org.telegram.ui.iosgram.IosgramWsProxy.Callback
                            public final void run(boolean z, String str) {
                                IosgramWsProxyActivity.this.lambda_onClick_2(z, str);
                            }
                        });
                    }
                }
                break;
            case 2:
                final String[] strArr = IosgramWsProxy.MODES;
                CharSequence[] charSequenceArr = new CharSequence[strArr.length];
                String strMode = IosgramWsProxy.mode();
                int i2 = 0;
                for (int i3 = 0; i3 < strArr.length; i3++) {
                    charSequenceArr[i3] = IosgramWsProxy.modeTitle(strArr[i3]);
                    if (strArr[i3].equals(strMode)) {
                        i2 = i3;
                    }
                }
                AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
                builder.setTitle(IosgramConfig.t("Маршрут", "Route"));
                final int i2Final = i2;
                builder.setItems(charSequenceArr, new DialogInterface.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda3
                    @Override // android.content.DialogInterface.OnClickListener
                    public final void onClick(DialogInterface dialogInterface, int i4) {
                        IosgramWsProxyActivity.this.lambda_onClick_3(i2Final, strArr, dialogInterface, i4);
                    }
                });
                builder.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), (AlertDialog.OnButtonClickListener) null);
                showDialog(builder.create());
                break;
            case 3:
                askText(IosgramConfig.t("Порт", "Port"), IosgramConfig.t("Локальный порт (1024–65535). Если на телефоне есть другие приложения с локальным прокси, проверьте, чтобы порты не совпадали.", "Local port (1024–65535). If other apps on the phone run a local proxy, make sure the ports differ."), String.valueOf(IosgramWsProxy.port()), "1080", true, new TextResult() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda4
                    @Override // org.telegram.ui.iosgram.IosgramWsProxyActivity.TextResult
                    public final void done(String str) {
                        IosgramWsProxyActivity.this.lambda_onClick_6(str);
                    }
                });
                break;
            case 4:
                askText(IosgramConfig.t("Свои домены", "Own Domains"), IosgramConfig.t("Через запятую. Пусто — встроенные домены.", "Comma-separated. Empty — built-in domains."), IosgramWsProxy.cfDomains(), "example.com", false, new TextResult() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda6
                    @Override // org.telegram.ui.iosgram.IosgramWsProxyActivity.TextResult
                    public final void done(String str) {
                        IosgramWsProxyActivity.this.lambda_onClick_8(str);
                    }
                });
                break;
            case 5:
                askText("CF Worker", IosgramConfig.t("Адрес Cloudflare Worker. Пусто — не использовать.", "Cloudflare Worker address. Empty — don't use."), IosgramWsProxy.workerDomain(), "name.user.workers.dev", false, new TextResult() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda7
                    @Override // org.telegram.ui.iosgram.IosgramWsProxyActivity.TextResult
                    public final void done(String str) {
                        IosgramWsProxyActivity.this.lambda_onClick_9(str);
                    }
                });
                break;
            case 6:
                IosgramWsProxy.prefs().edit().putBoolean("cf_no_tls", !IosgramWsProxy.cfNoTls()).apply();
                refresh();
                restartIfRunning();
                break;
            case 7:
                if (!this.busy) {
                    this.busy = true;
                    this.retuningWarp = false;
                    this.warpStage = IosgramConfig.t("Создание…", "Creating…");
                    refresh();
                    IosgramWsProxy.createWarpProfile(new IosgramWsProxy.Progress() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda8
                        @Override // org.telegram.ui.iosgram.IosgramWsProxy.Progress
                        public final void onStage(String str) {
                            IosgramWsProxyActivity.this.lambda_onClick_10(str);
                        }
                    }, new IosgramWsProxy.Callback() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda9
                        @Override // org.telegram.ui.iosgram.IosgramWsProxy.Callback
                        public final void run(boolean z, String str) {
                            IosgramWsProxyActivity.this.lambda_onClick_11(z, str);
                        }
                    });
                }
                break;
            case 8:
                AlertDialog alertDialogCreate = new AlertDialog.Builder(getParentActivity()).setTitle(IosgramConfig.t("Удалить профиль WARP?", "Delete WARP profile?")).setMessage(IosgramConfig.t("Маршрут вернётся к «Авто».", "The route goes back to «Auto».")).setPositiveButton(IosgramConfig.t("Удалить", "Delete"), new AlertDialog.OnButtonClickListener() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda10
                    public final void onClick(AlertDialog alertDialog, int i4) {
                        IosgramWsProxyActivity.this.lambda_onClick_12(alertDialog, i4);
                    }
                }).setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), (AlertDialog.OnButtonClickListener) null).create();
                showDialog(alertDialogCreate);
                View button = alertDialogCreate.getButton(-1);
                if (button instanceof TextView) {
                    ((TextView) button).setTextColor(Theme.getColor(Theme.key_text_RedBold));
                }
                break;
            case 9:
                askText(IosgramConfig.t("Соединений в запасе", "Pooled Connections"), IosgramConfig.t("Сколько WebSocket-соединений держать открытыми заранее (0–16)", "How many WebSocket connections to keep open in advance (0–16)"), String.valueOf(IosgramWsProxy.poolSize()), "4", true, new TextResult() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda5
                    @Override // org.telegram.ui.iosgram.IosgramWsProxyActivity.TextResult
                    public final void done(String str) {
                        IosgramWsProxyActivity.this.lambda_onClick_7(str);
                    }
                });
                break;
            case 10:
                presentFragment(new ProxyListActivity());
                break;
            case 11:
                try {
                    ClipboardManager clipboardManager = (ClipboardManager) getParentActivity().getSystemService("clipboard");
                    if (clipboardManager != null && clipboardManager.hasPrimaryClip() && clipboardManager.getPrimaryClip().getItemCount() > 0 && (charSequenceCoerceToText = clipboardManager.getPrimaryClip().getItemAt(0).coerceToText(getParentActivity())) != null) {
                        string = charSequenceCoerceToText.toString();
                    }
                } catch (Throwable unused) {
                }
                applyImportedWarpText(string);
                break;
            case ID_WARP_IMPORT_FILE:
                launchImportWarpPicker();
                break;
            case 12:
                final boolean zMtFrontend = IosgramWsProxy.mtFrontend();
                AlertDialog.Builder builder2 = new AlertDialog.Builder(getParentActivity());
                builder2.setTitle(IosgramConfig.t("Тип прокси", "Proxy Type"));
                builder2.setItems(new CharSequence[]{IosgramConfig.t("MTProto (по умолчанию, с WARP)", "MTProto (default, with WARP)"), IosgramConfig.t("SOCKS5 (без WARP)", "SOCKS5 (no WARP)")}, new DialogInterface.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda1
                    @Override // android.content.DialogInterface.OnClickListener
                    public final void onClick(DialogInterface dialogInterface, int i4) {
                        IosgramWsProxyActivity.this.lambda_onClick_13(zMtFrontend, dialogInterface, i4);
                    }
                });
                builder2.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), (AlertDialog.OnButtonClickListener) null);
                showDialog(builder2.create());
                break;
            case 13:
                runDiagnostics();
                break;
            case 15:
                IosgramVpnProxyGuard.setEnabled(!IosgramVpnProxyGuard.enabled());
                refresh();
                break;
            case 16: {
                // Exact upstream Regstar2 WorkerTransport choices (no fake auto downgrade)
                final String[] wTransports = {"chunk_relay", "legacy_websocket"};
                final CharSequence[] wLabels = {
                    IosgramWsProxy.workerTransportTitle("chunk_relay"),
                    IosgramWsProxy.workerTransportTitle("legacy_websocket")
                };
                AlertDialog.Builder wb = new AlertDialog.Builder(getParentActivity());
                wb.setTitle(IosgramConfig.t("Протокол CF Worker", "CF Worker Protocol"));
                wb.setItems(wLabels, (dlg, idx) -> {
                    if (idx >= 0 && idx < wTransports.length) {
                        IosgramWsProxy.prefs().edit().putString("worker_transport", wTransports[idx]).apply();
                        refresh();
                        restartIfRunning();
                    }
                });
                wb.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), (AlertDialog.OnButtonClickListener) null);
                showDialog(wb.create());
                break;
            }
            case ID_WORKER_CHECK:
                runWorkerProbe();
                break;
            case ID_WORKER_BYEDPI:
                IosgramWsProxy.prefs().edit().putBoolean("worker_use_byedpi", !IosgramWsProxy.workerUseByeDpi()).apply();
                refresh();
                restartIfRunning();
                break;
            case ID_WORKER_EDGE_IP:
                askText(
                    IosgramConfig.t("Cloudflare IP для Worker", "Worker Cloudflare IP"),
                    IosgramConfig.t("Необязательный IPv4 Cloudflare Anycast (например, 188.114.96.3 или 162.159.135.42) для обхода блокировки DNS/IP. Оставьте пустым для авто.",
                        "Optional Cloudflare Anycast IPv4 (e.g. 188.114.96.3 or 162.159.135.42) to bypass DNS/IP blocks. Leave empty for Auto."),
                    IosgramWsProxy.workerEdgeIp(),
                    "188.114.96.3",
                    false,
                    val -> {
                        String trimmed = val == null ? "" : val.trim();
                        if (!trimmed.isEmpty() && !IosgramWsProxy.isValidIpv4(trimmed)) {
                            BulletinFactory.of(this).createErrorBulletin(IosgramConfig.t("Введите корректный IPv4 или оставьте пустым", "Enter a valid IPv4 or leave empty")).show();
                            return;
                        }
                        IosgramWsProxy.prefs().edit().putString("worker_edge_ip", trimmed).apply();
                        refresh();
                        restartIfRunning();
                    });
                break;
            case ID_WARP_RETUNE:
                if (!this.busy) {
                    final boolean stalled = IosgramWsProxy.isWarpDownlinkStalled();
                    final boolean verified = IosgramWsProxy.prefs().getBoolean("warp_verified", false);
                    if (stalled || !verified || getParentActivity() == null) {
                        runWarpRetune(stalled);
                    } else {
                        AlertDialog.Builder rb = new AlertDialog.Builder(getParentActivity());
                        rb.setTitle(IosgramConfig.t("Endpoint WARP", "WARP Endpoint"));
                        rb.setMessage(IosgramConfig.t(
                            "Текущий: " + IosgramWsProxy.currentWarpEndpoint() + "\n\nЕсли Telegram зависает на «Соединение…» (↓ 0 B), выберите принудительную смену — текущий адрес будет пропущен.",
                            "Current: " + IosgramWsProxy.currentWarpEndpoint() + "\n\nIf Telegram stalls on Connecting (↓ 0 B), choose force switch to skip the current address."));
                        rb.setPositiveButton(IosgramConfig.t("Сменить на другой", "Switch Endpoint"), (d, w) -> runWarpRetune(true));
                        rb.setNeutralButton(IosgramConfig.t("Проверить текущий", "Check Current"), (d, w) -> runWarpRetune(false));
                        rb.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
                        showDialog(rb.create());
                    }
                }
                break;
            case ID_WARP_ENDPOINT_PICKER:
                if (!this.busy && getParentActivity() != null) {
                    showWarpEndpointPicker();
                }
                break;
            case ID_WARP_MTU:
                if (!this.busy && getParentActivity() != null) {
                    showWarpMtuPicker();
                }
                break;
            case ID_WARP_OBF:
                if (!this.busy && getParentActivity() != null) {
                    showWarpObfPicker();
                }
                break;
            case 17:
                startManualRestartCapture();
                break;
            case 18:
                showClassifiedLogDialog(true);
                break;
            case 19:
                exportDiagLogToFile();
                break;
            case 20:
                IosgramWsProxyLog.clear();
                this.lastError = null;
                BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, IosgramConfig.t("Буфер диагностики очищен", "Diagnostic buffer cleared")).show();
                refresh();
                break;
        }
    }

        public void lambda_onClick_1(boolean z, String str) {
        refresh();
    }

        public void lambda_onClick_2(boolean z, String str) {
        this.busy = false;
        this.lastError = str;
        if (!z && str != null) {
            BulletinFactory.of(this).createErrorBulletin(str).show();
        }
        refresh();
    }

        public void lambda_onClick_3(int i, String[] strArr, DialogInterface dialogInterface, int i2) {
        if (i2 == i) {
            return;
        }
        String chosen = strArr[i2];
        boolean isWarpMode = IosgramWsProxy.MODE_WARP.equals(chosen) || IosgramWsProxy.MODE_WARP_FIRST.equals(chosen);
        if (isWarpMode && !IosgramWsProxy.hasWarpProfile()) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, IosgramConfig.t("Сначала создайте или вставьте профиль WARP ниже", "Create or paste a WARP profile below first")).show();
        }
        if (IosgramWsProxy.MODE_WORKER_ONLY.equals(chosen) && IosgramWsProxy.workerDomain().trim().isEmpty()) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, IosgramConfig.t("Сначала укажите адрес CF Worker ниже", "Set a CF Worker address below first")).show();
        }
        android.content.SharedPreferences.Editor ed = IosgramWsProxy.prefs().edit().putString("mode", chosen);
        if (isWarpMode && !IosgramWsProxy.mtFrontend()) {
            ed.putString("frontend", "mtproto");
        }
        ed.apply();
        refresh();
        restartIfRunning();
    }

    private void runWorkerProbe() {
        final String raw = IosgramWsProxy.workerDomain().trim();
        if (raw.isEmpty() || getParentActivity() == null) return;
        final AlertDialog progressDlg = new AlertDialog(getParentActivity(), 3);
        progressDlg.setCanCancel(false);
        progressDlg.show();
        new Thread(() -> {
            final IosgramWsProxy.WorkerProbeResult res = IosgramWsProxy.probeWorker(raw);
            IosgramWsProxyLog.noteIfRecording("WORKER_PROBE", res.detailedReport().replace('\n', ' '));
            AndroidUtilities.runOnUIThread(() -> {
                try { progressDlg.dismiss(); } catch (Throwable ignore) {}
                if (getParentActivity() == null) return;
                AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
                b.setTitle(IosgramConfig.t("Проверка CF Worker", "CF Worker Check"));
                b.setMessage(res.detailedReport());
                final String btnLabel = res.recommendationButtonLabel();
                final String recTr = res.recTransport();
                final boolean recDpi = res.recUseByeDpi();
                final boolean recP80 = res.recPort80NoTls();
                final String recEdge = res.recEdgeIp();
                final boolean differs = recTr != null && (
                    !recTr.equals(IosgramWsProxy.workerTransport())
                    || recDpi != IosgramWsProxy.workerUseByeDpi()
                    || (recP80 && !IosgramWsProxy.cfNoTls())
                    || !recEdge.equals(IosgramWsProxy.workerEdgeIp())
                );
                if (differs && btnLabel != null) {
                    b.setPositiveButton(btnLabel, (d, w) -> {
                        android.content.SharedPreferences.Editor ed = IosgramWsProxy.prefs().edit()
                            .putString("worker_transport", recTr)
                            .putBoolean("worker_use_byedpi", recDpi)
                            .putString("worker_edge_ip", recEdge);
                        if (recP80) {
                            ed.putBoolean("cf_no_tls", true);
                        }
                        ed.apply();
                        refresh();
                        restartIfRunning();
                    });
                    b.setNegativeButton(IosgramConfig.t("Закрыть", "Close"), null);
                } else {
                    b.setPositiveButton("OK", null);
                }
                showDialog(b.create());
            });
        }, "iosgram-worker-probe").start();
    }

    private void runWarpRetune(boolean forceSwitch) {
        if (this.busy) {
            return;
        }
        this.busy = true;
        this.retuningWarp = true;
        this.warpStage = forceSwitch
            ? IosgramConfig.t("Подбор другого endpoint…", "Finding another endpoint…")
            : IosgramConfig.t("Проверка WARP…", "Checking WARP…");
        refresh();
        IosgramWsProxy.retuneWarpProfile(forceSwitch, stageText -> {
            this.warpStage = stageText;
            refresh();
        }, (ok, msg) -> {
            this.busy = false;
            this.retuningWarp = false;
            this.warpStage = null;
            if (ok) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, msg != null ? msg : IosgramConfig.t("WARP работает", "WARP works")).show();
                restartIfRunning();
            } else if (msg != null) {
                showWarpResultErrorDialog(IosgramConfig.t("WARP не подключился", "WARP Failed to Connect"), msg, true);
            }
            refresh();
        });
    }

    private void showWarpResultErrorDialog(String title, String msg, boolean allowFallbackAction) {
        final Activity act = getParentActivity();
        if (act == null || msg == null) {
            if (msg != null) {
                BulletinFactory.of(this).createErrorBulletin(msg).show();
            }
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(act);
        b.setTitle(title);
        b.setMessage(msg);
        final boolean isStrictWarp = IosgramWsProxy.MODE_WARP.equals(IosgramWsProxy.mode());
        if (allowFallbackAction && isStrictWarp) {
            b.setPositiveButton(IosgramConfig.t("С запасными", "Use Fallbacks"), (d, w) -> {
                android.content.SharedPreferences.Editor ed = IosgramWsProxy.prefs().edit()
                    .putString("mode", IosgramWsProxy.MODE_WARP_FIRST);
                if (!IosgramWsProxy.mtFrontend()) {
                    ed.putString("frontend", "mtproto");
                }
                ed.apply();
                refresh();
                restartIfRunning();
                BulletinFactory.of(this).createSimpleBulletin(R.raw.info,
                    IosgramConfig.t("Маршрут: сначала WARP, затем запасные", "Route: WARP first, then fallbacks")).show();
            });
        } else if (allowFallbackAction && IosgramWsProxy.hasWarpProfile()) {
            b.setPositiveButton(IosgramConfig.t("Маскировка", "Obfuscation"), (d, w) -> showWarpObfPicker());
        } else {
            b.setPositiveButton(IosgramConfig.t("Понятно", "OK"), null);
        }
        if (allowFallbackAction) {
            b.setNeutralButton(IosgramConfig.t("Сохранить лог", "Save Log"), (d, w) -> exportDiagLogToFile());
            b.setNegativeButton(IosgramConfig.t("Закрыть", "Close"), null);
        }
        showDialog(b.create());
    }

    private static String formatWarpMtu(int mtu) {
        if (mtu == 1280) {
            return IosgramConfig.t("1280 (стандарт)", "1280 (default)");
        }
        if (mtu == 1200) {
            return IosgramConfig.t("1200 (Wi-Fi / PPPoE)", "1200 (Wi-Fi / PPPoE)");
        }
        if (mtu == 1120) {
            return IosgramConfig.t("1120 (строгий)", "1120 (strict)");
        }
        return String.valueOf(mtu);
    }

    private void showWarpEndpointPicker() {
        final Activity act = getParentActivity();
        if (act == null || this.busy) {
            return;
        }
        final java.util.List<String> builtIn = IosgramWsProxy.builtInWarpEndpoints();
        final java.util.List<String> dynamicList = IosgramWsProxy.dynamicWarpEndpoints();
        final java.util.HashSet<String> builtInSet = new java.util.HashSet<>();
        for (String ep : builtIn) {
            builtInSet.add(ep.toLowerCase(Locale.US));
        }
        final java.util.ArrayList<String> combined = new java.util.ArrayList<>(builtIn);
        for (String ep : dynamicList) {
            if (!builtInSet.contains(ep.toLowerCase(Locale.US))) {
                combined.add(ep);
            }
        }
        final String curEp = IosgramWsProxy.currentWarpEndpoint();
        final boolean manualMode = IosgramWsProxy.isWarpEndpointManual();
        final long fetchedAt = IosgramWsProxy.dynamicWarpFetchedAt();
        final String dynHint;
        if (!dynamicList.isEmpty() && fetchedAt > 0) {
            long ageHours = Math.max(0L, (System.currentTimeMillis() - fetchedAt) / 3600000L);
            dynHint = IosgramConfig.t(" (" + dynamicList.size() + " в кэше, " + ageHours + " ч назад)",
                " (" + dynamicList.size() + " cached, " + ageHours + "h ago)");
        } else {
            dynHint = "";
        }
        final CharSequence[] items = new CharSequence[combined.size() + 3];
        items[0] = IosgramConfig.t(
            "Автоматический подбор (из " + combined.size() + " адресов)" + (!manualMode ? "  ✓" : ""),
            "Auto selection (from " + combined.size() + " endpoints)" + (!manualMode ? "  ✓" : ""));
        items[1] = IosgramConfig.t("Обновить свежие эндпоинты (GitHub)…" + dynHint, "Fetch fresh endpoints (GitHub)…" + dynHint);
        items[2] = IosgramConfig.t("Свой адрес (IP:порт / [IPv6]:порт)…", "Custom address (IP:port / [IPv6]:port)…");
        for (int i = 0; i < combined.size(); i++) {
            final String ep = combined.get(i);
            final String tag = IosgramWsProxy.warpEndpointTag(ep);
            final boolean isDynOnly = !builtInSet.contains(ep.toLowerCase(Locale.US));
            final String fullTag = isDynOnly ? (tag.isEmpty() ? "dyn" : tag + ", dyn") : tag;
            final boolean isSelected = ep.equalsIgnoreCase(curEp);
            items[i + 3] = ep + (fullTag.isEmpty() ? "" : "  [" + fullTag + "]") + (isSelected ? "  ✓" : "");
        }
        AlertDialog.Builder b = new AlertDialog.Builder(act);
        b.setTitle(IosgramConfig.t("Эндпоинт WARP (" + combined.size() + " адресов)", "WARP Endpoint (" + combined.size() + " endpoints)"));
        b.setItems(items, (dlg, which) -> {
            if (this.busy) return;
            if (which == 0) {
                this.busy = true;
                this.retuningWarp = true;
                this.warpStage = IosgramConfig.t("Автоподбор endpoint…", "Auto-selecting endpoint…");
                refresh();
                IosgramWsProxy.selectAutoWarpEndpoint(st -> {
                    this.warpStage = st;
                    refresh();
                }, (ok, msg) -> {
                    this.busy = false;
                    this.retuningWarp = false;
                    this.warpStage = null;
                    if (ok) {
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                            msg != null ? msg : IosgramConfig.t("Автоподбор завершён", "Auto selection complete")).show();
                        restartIfRunning();
                    } else if (msg != null) {
                        BulletinFactory.of(this).createErrorBulletin(msg).show();
                    }
                    refresh();
                });
            } else if (which == 1) {
                this.busy = true;
                this.retuningWarp = true;
                this.warpStage = IosgramConfig.t("Загрузка свежих эндпоинтов…", "Fetching fresh endpoints…");
                refresh();
                IosgramWsProxy.fetchDynamicWarpEndpointsAsync(true, (ok, msg) -> {
                    this.busy = false;
                    this.retuningWarp = false;
                    this.warpStage = null;
                    if (ok) {
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                            msg != null ? msg : IosgramConfig.t("Эндпоинты обновлены", "Endpoints updated")).show();
                    } else if (msg != null) {
                        BulletinFactory.of(this).createErrorBulletin(msg).show();
                    }
                    refresh();
                });
            } else if (which == 2) {
                askText(
                    IosgramConfig.t("Свой эндпоинт WARP", "Custom WARP Endpoint"),
                    IosgramConfig.t("Укажите адрес Cloudflare WARP в формате IPv4:порт (например, 188.114.98.58:2408 или 188.114.98.1:7559), [IPv6]:порт или engage.cloudflareclient.com:2408. В РФ лучше избегать engage.cloudflareclient.com (часто попадает на DME).",
                        "Enter a Cloudflare WARP endpoint as IPv4:port (e.g. 188.114.98.58:2408 or 188.114.98.1:7559), [IPv6]:port, or engage.cloudflareclient.com:2408. Avoid engage.cloudflareclient.com on filtered networks (often routes to DME)."),
                    curEp,
                    "188.114.98.58:2408",
                    false,
                    val -> applyChosenManualWarpEndpoint(val == null ? "" : val.trim())
                );
            } else {
                final int idx = which - 3;
                if (idx >= 0 && idx < combined.size()) {
                    applyChosenManualWarpEndpoint(combined.get(idx));
                }
            }
        });
        b.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
        showDialog(b.create());
    }

    private void applyChosenManualWarpEndpoint(String ep) {
        if (ep == null || ep.isEmpty() || this.busy) {
            return;
        }
        if (!IosgramWsProxy.isValidWarpEndpoint(ep)) {
            BulletinFactory.of(this).createErrorBulletin(
                IosgramConfig.t("Неверный формат (ожидается IP:порт или [IPv6]:порт)", "Invalid format (expected IP:port or [IPv6]:port)")).show();
            return;
        }
        this.busy = true;
        this.retuningWarp = true;
        this.warpStage = IosgramConfig.t("Применение " + ep + "…", "Applying " + ep + "…");
        refresh();
        IosgramWsProxy.selectManualWarpEndpoint(ep, st -> {
            this.warpStage = st;
            refresh();
        }, (ok, msg) -> {
            this.busy = false;
            this.retuningWarp = false;
            this.warpStage = null;
            if (ok) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                    msg != null ? msg : ep).show();
                restartIfRunning();
            } else if (msg != null) {
                BulletinFactory.of(this).createErrorBulletin(msg).show();
            }
            refresh();
        });
    }

    private void showWarpMtuPicker() {
        final int[] presets = IosgramWsProxy.WARP_MTU_PRESETS;
        final int cur = IosgramWsProxy.warpMtu();
        final CharSequence[] labels = new CharSequence[presets.length];
        for (int i = 0; i < presets.length; i++) {
            labels[i] = formatWarpMtu(presets[i]) + (presets[i] == cur ? "  ✓" : "");
        }
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(IosgramConfig.t("WARP MTU (размер пакета)", "WARP MTU (packet size)"));
        b.setItems(labels, (d, which) -> {
            if (which < 0 || which >= presets.length) {
                return;
            }
            final int chosen = presets[which];
            if (IosgramWsProxy.setWarpMtu(chosen)) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                    IosgramConfig.t("WARP MTU: " + chosen, "WARP MTU: " + chosen)).show();
                refresh();
                restartIfRunning();
            } else {
                BulletinFactory.of(this).createErrorBulletin(
                    IosgramConfig.t("Не удалось обновить MTU в профиле WARP", "Failed to update WARP profile MTU")).show();
            }
        });
        b.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
        showDialog(b.create());
    }

    private void showWarpObfPicker() {
        final Activity act = getParentActivity();
        if (act == null || this.busy) {
            return;
        }
        final String[] modes = IosgramWsProxy.WARP_OBF_MODES;
        final String cur = IosgramWsProxy.warpObfMode();
        final CharSequence[] labels = new CharSequence[modes.length];
        for (int i = 0; i < modes.length; i++) {
            labels[i] = IosgramWsProxy.warpObfModeTitle(modes[i]) + (modes[i].equals(cur) ? "  ✓" : "");
        }
        AlertDialog.Builder b = new AlertDialog.Builder(act);
        b.setTitle(IosgramConfig.t("Маскировка WARP (AmneziaWG)", "WARP Obfuscation (AmneziaWG)"));
        b.setItems(labels, (d, which) -> {
            if (which < 0 || which >= modes.length) {
                return;
            }
            final String chosen = modes[which];
            this.busy = true;
            refresh();
            IosgramWsProxy.setWarpObfMode(chosen, (ok, msg) -> {
                this.busy = false;
                if (ok) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                        msg != null ? msg : IosgramWsProxy.warpObfModeTitle(chosen)).show();
                    restartIfRunning();
                } else if (msg != null) {
                    BulletinFactory.of(this).createErrorBulletin(msg).show();
                }
                refresh();
            });
        });
        b.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
        showDialog(b.create());
    }

        public void lambda_onClick_6(String str) {
        final int iIntValue = Utilities.parseInt(str).intValue();
        if (iIntValue < 1024 || iIntValue > 65535) {
            BulletinFactory.of(this).createErrorBulletin(IosgramConfig.t("Неверный порт", "Invalid port")).show();
            return;
        }
        if (IosgramWsProxy.isRunning()) {
            IosgramWsProxy.stop(new IosgramWsProxy.Callback() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda12
                @Override // org.telegram.ui.iosgram.IosgramWsProxy.Callback
                public final void run(boolean z, String str2) {
                    IosgramWsProxyActivity.this.lambda_onClick_5(iIntValue, z, str2);
                }
            });
        } else {
            IosgramWsProxy.prefs().edit().putInt("port", iIntValue).apply();
        }
        refresh();
    }

        public void lambda_onClick_5(int i, boolean z, String str) {
        IosgramWsProxy.prefs().edit().putInt("port", i).apply();
        this.busy = true;
        IosgramWsProxy.start(new IosgramWsProxy.Callback() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda17
            @Override // org.telegram.ui.iosgram.IosgramWsProxy.Callback
            public final void run(boolean z2, String str2) {
                IosgramWsProxyActivity.this.lambda_onClick_4(z2, str2);
            }
        });
    }

        public void lambda_onClick_4(boolean z, String str) {
        this.busy = false;
        this.lastError = str;
        refresh();
    }

        public void lambda_onClick_7(String str) {
        IosgramWsProxy.prefs().edit().putInt("pool", Math.max(0, Math.min(16, Utilities.parseInt(str).intValue()))).apply();
        refresh();
        restartIfRunning();
    }

        public void lambda_onClick_8(String str) {
        IosgramWsProxy.prefs().edit().putString("cf_domains", str.trim()).apply();
        refresh();
        restartIfRunning();
    }

        public void lambda_onClick_9(String str) {
        IosgramWsProxy.prefs().edit().putString("worker", str.trim()).apply();
        refresh();
        restartIfRunning();
    }

        public void lambda_onClick_10(String str) {
        this.warpStage = str;
        refresh();
    }

        public void lambda_onClick_11(boolean z, String str) {
        this.busy = false;
        this.warpStage = null;
        if (z) {
            IosgramWsProxy.prefs().edit().putString("mode", IosgramWsProxy.MODE_WARP).putString("frontend", "mtproto").apply();
            BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, IosgramConfig.t("Профиль WARP готов — маршрут «WARP»", "WARP profile ready — «WARP» route")).show();
        } else if (str != null) {
            if (str.length() > 70 || str.indexOf('\n') >= 0) {
                showWarpResultErrorDialog(IosgramConfig.t("Профиль WARP", "WARP Profile"), str, IosgramWsProxy.hasWarpProfile());
            } else {
                BulletinFactory.of(this).createErrorBulletin(str).show();
            }
        }
        refresh();
        restartIfRunning();
    }

        public void lambda_onClick_12(AlertDialog alertDialog, int i) {
        IosgramWsProxy.deleteWarpProfile();
        String curMode = IosgramWsProxy.mode();
        if (IosgramWsProxy.MODE_WARP.equals(curMode) || IosgramWsProxy.MODE_WARP_FIRST.equals(curMode)) {
            IosgramWsProxy.prefs().edit().putString("mode", IosgramWsProxy.MODE_AUTO).apply();
        }
        refresh();
        restartIfRunning();
    }

        public void lambda_onClick_13(boolean z, DialogInterface dialogInterface, int i) {
        if ((i == 0) == z) {
            return;
        }
        IosgramWsProxy.prefs().edit().putString("frontend", i == 0 ? "mtproto" : "socks5").apply();
        refresh();
        restartIfRunning();
    }

    private void runDiagnostics() {
        runDiagnostics(this, new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda15
            @Override // java.lang.Runnable
            public final void run() {
                IosgramWsProxyActivity.this.refresh();
            }
        });
    }

    public static void runDiagnostics(final BaseFragment baseFragment, final Runnable runnable) {
        if (baseFragment == null || baseFragment.getParentActivity() == null) {
            return;
        }
        final AlertDialog alertDialog = new AlertDialog(baseFragment.getParentActivity(), 3);
        alertDialog.setCanCancel(false);
        alertDialog.show();
        new Thread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda16
            @Override // java.lang.Runnable
            public final void run() {
                IosgramWsProxyActivity.lambda_runDiagnostics_17(alertDialog, baseFragment, runnable);
            }
        }, "iosgram-ws-diag").start();
    }

    static void lambda_runDiagnostics_17(final AlertDialog alertDialog, final BaseFragment baseFragment, final Runnable runnable) {
        final IosgramWsProxy.Diagnostics diagnosticsDiagnose = IosgramWsProxy.diagnose();
        AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda14
            @Override // java.lang.Runnable
            public final void run() {
                IosgramWsProxyActivity.lambda_runDiagnostics_16(alertDialog, baseFragment, diagnosticsDiagnose, runnable);
            }
        });
    }

    static void lambda_runDiagnostics_16(AlertDialog alertDialog, final BaseFragment baseFragment, final IosgramWsProxy.Diagnostics diagnostics, Runnable runnable) {
        try {
            alertDialog.dismiss();
        } catch (Throwable unused) {
        }
        if (baseFragment.getParentActivity() != null) {
            String str = diagnostics.report;
            if (str.length() > 120000) {
                str = str.substring(0, 6000) + "\n…\n" + str.substring(str.length() - 110000);
            }
            final String strFinal = str;
            baseFragment.showDialog(new IosgramDiagSheet(baseFragment.getParentActivity(), IosgramConfig.t("Диагностика прокси", "Proxy Diagnostics"), diagnostics.summary, new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda11
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramWsProxyActivity.lambda_runDiagnostics_14(strFinal, baseFragment);
                }
            }, new Runnable() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda13
                @Override // java.lang.Runnable
                public final void run() {
                    IosgramWsProxyActivity.lambda_runDiagnostics_15(diagnostics, baseFragment, strFinal);
                }
            }));
            if (runnable != null) {
                runnable.run();
            }
        }
    }

    static void lambda_runDiagnostics_14(String str, BaseFragment baseFragment) {
        AndroidUtilities.addToClipboard(str);
        BulletinFactory.of(baseFragment).createCopyBulletin(IosgramConfig.t("Отчёт с журналом скопирован", "Report with the log copied")).show();
    }

    static void lambda_runDiagnostics_15(IosgramWsProxy.Diagnostics diagnostics, BaseFragment baseFragment, String str) {
        try {
            File file = new File(ApplicationLoader.getFilesDirFixed(), "logs");
            file.mkdirs();
            File file2 = new File(file, "iosgram-ws-proxy-report.txt");
            FileOutputStream fileOutputStream = new FileOutputStream(file2);
            try {
                fileOutputStream.write(diagnostics.report.getBytes(StandardCharsets.UTF_8));
                fileOutputStream.close();
                Intent intent = new Intent("android.intent.action.SEND");
                intent.setType("text/plain");
                intent.putExtra("android.intent.extra.STREAM", FileProvider.getUriForFile(baseFragment.getParentActivity(), ApplicationLoader.getApplicationId() + ".provider", file2));
                intent.addFlags(1);
                baseFragment.getParentActivity().startActivity(Intent.createChooser(intent, IosgramConfig.t("Отчёт прокси", "Proxy Report")));
            } catch (Throwable th) {
                try {
                    fileOutputStream.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        } catch (Throwable unused) {
            AndroidUtilities.addToClipboard(str);
            BulletinFactory.of(baseFragment).createCopyBulletin(IosgramConfig.t("Отчёт скопирован", "Report copied")).show();
        }
    }

    private void askText(CharSequence charSequence, CharSequence charSequence2, String str, String str2, boolean z, final TextResult textResult) {
        Activity parentActivity = getParentActivity();
        if (parentActivity == null) {
            return;
        }
        final EditTextBoldCursor editTextBoldCursor = new EditTextBoldCursor(parentActivity);
        IosFonts.textViewSetTextSize(editTextBoldCursor, 1, 16.0f);
        IosFonts.textViewSetTypeface(editTextBoldCursor, IosFonts.regular());
        editTextBoldCursor.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        editTextBoldCursor.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        editTextBoldCursor.setHint(str2);
        editTextBoldCursor.setSingleLine(true);
        editTextBoldCursor.setInputType(z ? 2 : 17);
        editTextBoldCursor.setImeOptions(6);
        editTextBoldCursor.setCursorColor(IosColors.accent());
        editTextBoldCursor.setCursorSize(AndroidUtilities.dp(19.0f));
        editTextBoldCursor.setCursorWidth(1.5f);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setCornerRadius(AndroidUtilities.dp(10.0f));
        gradientDrawable.setColor(Theme.isCurrentThemeDark() ? -13882322 : -1052684);
        editTextBoldCursor.setBackground(gradientDrawable);
        editTextBoldCursor.setPadding(AndroidUtilities.dp(12.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(10.0f));
        editTextBoldCursor.setText(str);
        editTextBoldCursor.setSelection(editTextBoldCursor.length());
        FrameLayout frameLayout = new FrameLayout(parentActivity);
        frameLayout.addView((View) editTextBoldCursor, (ViewGroup.LayoutParams) LayoutHelper.createFrame(-1, -2.0f, 48, 22.0f, 6.0f, 22.0f, 4.0f));
        AlertDialog alertDialogCreate = new AlertDialog.Builder(parentActivity).setTitle(charSequence).setMessage(charSequence2).setView(frameLayout).setPositiveButton(IosgramConfig.t("Готово", "Done"), new AlertDialog.OnButtonClickListener() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda18
            public final void onClick(AlertDialog alertDialog, int i) {
                IosgramWsProxyActivity.TextResult textResult2 = textResult;
                EditTextBoldCursor editTextBoldCursor2 = editTextBoldCursor;
                textResult2.done(editTextBoldCursor2.getText() == null ? "" : editTextBoldCursor2.getText().toString());
            }
        }).setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), (AlertDialog.OnButtonClickListener) null).create();
        alertDialogCreate.setOnShowListener(new DialogInterface.OnShowListener() { // from class: org.telegram.ui.iosgram.IosgramWsProxyActivity$$ExternalSyntheticLambda19
            @Override // android.content.DialogInterface.OnShowListener
            public final void onShow(DialogInterface dialogInterface) {
                IosgramWsProxyActivity.lambda_askText_19(editTextBoldCursor, dialogInterface);
            }
        });
        showDialog(alertDialogCreate);
    }

    static void lambda_askText_19(EditTextBoldCursor editTextBoldCursor, DialogInterface dialogInterface) {
        editTextBoldCursor.requestFocus();
        AndroidUtilities.showKeyboard(editTextBoldCursor);
    }

    private static final int REQ_SAVE_PROXY_LOG = 3391;
    private static final int REQ_IMPORT_WARP_CONF = 3392;
    private boolean capturingDiag;
    private String pendingExportReport;

    private void startManualRestartCapture() {
        if (this.capturingDiag || this.busy) return;
        this.capturingDiag = true;
        this.busy = true;
        this.lastError = null;
        IosgramWsProxyLog.beginManualCapture();
        refresh();
        BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip,
            IosgramConfig.t("Перезапуск прокси и запись диагностического лога…", "Restarting proxy & capturing diagnostic log…")).show();
        final Runnable doStartAndProbe = () -> IosgramWsProxy.start((ok, err) -> {
            this.lastError = err;
            if (!ok) {
                this.busy = false;
                this.capturingDiag = false;
                refresh();
                showClassifiedLogDialog(true);
                return;
            }
            Utilities.globalQueue.postRunnable(() -> {
                try {
                    Thread.sleep(1500);
                } catch (InterruptedException ignore) {
                }
                final IosgramWsProxy.Diagnostics d = IosgramWsProxy.diagnose();
                IosgramWsProxyLog.noteIfRecording("CAPTURE_DONE", d != null && d.summary != null ? d.summary.replace('\n', ' ') : "done");
                AndroidUtilities.runOnUIThread(() -> {
                    this.busy = false;
                    this.capturingDiag = false;
                    refresh();
                    showClassifiedLogDialog(true);
                });
            });
        });
        if (IosgramWsProxy.isRunning()) {
            IosgramWsProxy.stop((ok, err) -> doStartAndProbe.run());
        } else {
            doStartAndProbe.run();
        }
    }

    private void showClassifiedLogDialog(boolean includeLiveCore) {
        final Activity act = getParentActivity();
        if (act == null) return;
        Utilities.globalQueue.postRunnable(() -> {
            final String report = IosgramWsProxyLog.buildReport(includeLiveCore);
            AndroidUtilities.runOnUIThread(() -> {
                final Activity a = getParentActivity();
                if (a == null) return;
                final android.widget.ScrollView sv = new android.widget.ScrollView(a);
                final android.widget.TextView tv = new android.widget.TextView(a);
                tv.setTypeface(android.graphics.Typeface.MONOSPACE);
                tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 11f);
                tv.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
                tv.setTextIsSelectable(true);
                final int p = AndroidUtilities.dp(16f);
                tv.setPadding(p, AndroidUtilities.dp(8f), p, AndroidUtilities.dp(8f));
                tv.setText(report.length() > 14000 ? report.substring(0, 14000) + "\n\n... (truncated in preview — save .txt for full log)" : report);
                sv.addView(tv);
                AlertDialog.Builder b = new AlertDialog.Builder(a);
                b.setTitle(IosgramConfig.t("Отчёт диагностики прокси", "Proxy Diagnostic Report"));
                b.setView(sv);
                b.setPositiveButton(IosgramConfig.t("Сохранить .txt", "Save .txt"), (d, w) -> {
                    pendingExportReport = report;
                    launchSaveLogPicker(report);
                });
                b.setNeutralButton(IosgramConfig.t("Копировать", "Copy"), (d, w) -> {
                    AndroidUtilities.addToClipboard(report);
                    BulletinFactory.of(IosgramWsProxyActivity.this).createSimpleBulletin(R.raw.copy,
                        IosgramConfig.t("Отчёт скопирован (секреты скрыты)", "Report copied (secrets redacted)")).show();
                });
                b.setNegativeButton(IosgramConfig.t("Закрыть", "Close"), null);
                showDialog(b.create());
            });
        });
    }

    private void exportDiagLogToFile() {
        Utilities.globalQueue.postRunnable(() -> {
            final String report = IosgramWsProxyLog.buildReport(true);
            AndroidUtilities.runOnUIThread(() -> {
                pendingExportReport = report;
                launchSaveLogPicker(report);
            });
        });
    }

    private void launchSaveLogPicker(String report) {
        final Activity act = getParentActivity();
        if (act == null) return;
        try {
            final android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
            intent.setType("text/plain");
            intent.putExtra(android.content.Intent.EXTRA_TITLE, IosgramWsProxyLog.suggestedFileName());
            startActivityForResult(intent, REQ_SAVE_PROXY_LOG);
        } catch (Throwable e) {
            AndroidUtilities.addToClipboard(report);
            BulletinFactory.of(this).createSimpleBulletin(R.raw.copy,
                IosgramConfig.t("Отчёт скопирован в буфер (SAF недоступен)", "Report copied to clipboard (SAF unavailable)")).show();
        }
    }

    private void applyImportedWarpText(String raw) {
        final String err = IosgramWsProxy.importWarpProfile(raw);
        if (err == null) {
            IosgramWsProxy.prefs().edit().putString("mode", IosgramWsProxy.MODE_WARP).putString("frontend", "mtproto").apply();
            final String ep = IosgramWsProxy.currentWarpEndpoint();
            BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                IosgramConfig.t("Профиль импортирован (" + ep + ") — закреплён", "Profile imported (" + ep + ") — locked")).show();
            refresh();
            restartIfRunning();
        } else {
            if (err.length() > 70 || err.indexOf('\n') >= 0) {
                showWarpResultErrorDialog(IosgramConfig.t("Ошибка импорта", "Import Error"), err, false);
            } else {
                BulletinFactory.of(this).createErrorBulletin(err).show();
            }
        }
    }

    private void launchImportWarpPicker() {
        final Activity act = getParentActivity();
        if (act == null || this.busy) return;
        try {
            final Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(Intent.createChooser(intent,
                IosgramConfig.t("Выбрать конфиг WARP / AmneziaWG", "Choose WARP / AmneziaWG config")), REQ_IMPORT_WARP_CONF);
        } catch (Throwable e) {
            try {
                final Intent fallback = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                fallback.addCategory(Intent.CATEGORY_OPENABLE);
                fallback.setType("*/*");
                startActivityForResult(fallback, REQ_IMPORT_WARP_CONF);
            } catch (Throwable e2) {
                BulletinFactory.of(this).createErrorBulletin(
                    IosgramConfig.t("Не удалось открыть выбор файла — вставьте из буфера", "Could not open file picker — paste from clipboard instead")).show();
            }
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode == REQ_IMPORT_WARP_CONF && resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
            final android.net.Uri uri = data.getData();
            final Context ctx = getContext();
            if (ctx == null) return;
            Utilities.globalQueue.postRunnable(() -> {
                String loadedText = null;
                String readErr = null;
                try (java.io.InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                    if (is == null) {
                        readErr = IosgramConfig.t("Не удалось прочитать файл", "Failed to read file");
                    } else {
                        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                        byte[] buf = new byte[4096];
                        int total = 0;
                        int n;
                        while ((n = is.read(buf)) != -1) {
                            total += n;
                            if (total > 128 * 1024) {
                                readErr = IosgramConfig.t("Файл слишком большой (макс. 128 КБ)", "File is too large (max 128 KB)");
                                break;
                            }
                            bos.write(buf, 0, n);
                        }
                        if (readErr == null) {
                            loadedText = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                        }
                    }
                } catch (Throwable e) {
                    readErr = e.getMessage() != null ? e.getMessage() : IosgramConfig.t("Ошибка чтения файла", "File read error");
                }
                final String finalText = loadedText;
                final String finalErr = readErr;
                AndroidUtilities.runOnUIThread(() -> {
                    if (getParentActivity() == null) return;
                    if (finalErr != null) {
                        BulletinFactory.of(this).createErrorBulletin(finalErr).show();
                    } else {
                        applyImportedWarpText(finalText);
                    }
                });
            });
            return;
        }
        if (requestCode == REQ_SAVE_PROXY_LOG && resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
            final android.net.Uri uri = data.getData();
            final String text = pendingExportReport != null ? pendingExportReport : IosgramWsProxyLog.buildReport(true);
            pendingExportReport = null;
            Utilities.globalQueue.postRunnable(() -> {
                final boolean ok = getContext() != null && IosgramWsProxyLog.writeReportToUri(getContext(), uri, text);
                AndroidUtilities.runOnUIThread(() -> {
                    if (ok) {
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                            IosgramConfig.t("Лог прокси сохранён (секреты скрыты)", "Proxy log saved (secrets redacted)")).show();
                    } else {
                        BulletinFactory.of(this).createErrorBulletin(
                            IosgramConfig.t("Не удалось сохранить лог", "Failed to save log")).show();
                    }
                });
            });
        }
    }
}
