package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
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
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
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

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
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
    private static final int ID_WORKER = 5;
    private boolean busy;
    private String lastError;
    private final Runnable statsTick;
    private String warpStage;

    private interface TextResult {
        void done(String r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$4nafc57cI_4sd4y7-V4OtoklYWQ, reason: not valid java name */
    public static /* synthetic */ void m4086$r8$lambda$4nafc57cI_4sd4y7V4OtoklYWQ(IosgramWsProxyActivity r0, boolean r1, String r2) {
        r0.lambda$restartIfRunning$0(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$68dWP5pquPdQeAflhsHsgELxgwo(IosgramWsProxyActivity r0, AlertDialog r1, int r2) {
        r0.lambda$onClick$12(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$AuGTQalMhrF0on_U6yfYWx6C648(IosgramWsProxyActivity r0, String r1) {
        r0.lambda$onClick$7(r1);
    }

    public static /* synthetic */ void $r8$lambda$Bm94YY5dQ8Ln8k1NuSGGpJd5GiI(IosgramWsProxyActivity r0, String r1) {
        r0.lambda$onClick$10(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$DS5mMLGDtTfeeUehp-KqzsDK8i8, reason: not valid java name */
    public static /* synthetic */ void m4087$r8$lambda$DS5mMLGDtTfeeUehpKqzsDK8i8(IosgramWsProxyActivity r0, int r1, String[] r2, DialogInterface r3, int r4) {
        r0.lambda$onClick$3(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$F8ls8u0t5XFZMhagUgAbsaOjxxs(IosgramWsProxyActivity r0, boolean r1, String r2) {
        r0.lambda$onClick$2(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$avJM2dy5SUBYCPQUOJjRAEEpngw(IosgramWsProxyActivity r0, int r1, boolean r2, String r3) {
        r0.lambda$onClick$5(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$p5GP1vLqIT2euRspm2DSoYMN_n4(IosgramWsProxyActivity r0, String r1) {
        r0.lambda$onClick$6(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$pEhMAnJjTmkrYtJZhKM_1Q-5NtQ, reason: not valid java name */
    public static /* synthetic */ void m4088$r8$lambda$pEhMAnJjTmkrYtJZhKM_1Q5NtQ(IosgramWsProxyActivity r0, boolean r1, String r2) {
        r0.lambda$onClick$1(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$rOGEEVRk-e82YpBo5baNTZ2832g, reason: not valid java name */
    public static /* synthetic */ void m4089$r8$lambda$rOGEEVRke82YpBo5baNTZ2832g(IosgramWsProxyActivity r0) {
        r0.refresh();
    }

    public static /* synthetic */ void $r8$lambda$s9sVO0usxc7qgw_kAdsQMm0ehTY(IosgramWsProxyActivity r0, boolean r1, String r2) {
        r0.lambda$onClick$11(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$vRpFhCR04RoWqydNNB36otiVWiA(IosgramWsProxyActivity r0, boolean r1, String r2) {
        r0.lambda$onClick$4(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$vpIHGC6AC_qHoS5sOpUCFXcR8bs(IosgramWsProxyActivity r0, String r1) {
        r0.lambda$onClick$8(r1);
    }

    public static /* synthetic */ void $r8$lambda$yeKwsF8M0mjeD2lJFB8PIgM5ZiA(IosgramWsProxyActivity r0, boolean r1, DialogInterface r2, int r3) {
        r0.lambda$onClick$13(r1, r2, r3);
    }

    /* JADX INFO: renamed from: $r8$lambda$zWkWVCJicIsoAfNACoa-4x7o03k, reason: not valid java name */
    public static /* synthetic */ void m4090$r8$lambda$zWkWVCJicIsoAfNACoa4x7o03k(IosgramWsProxyActivity r0, String r1) {
        r0.lambda$onClick$9(r1);
    }

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    protected boolean onLongClick(UItem r1, View r2, int r3, float r4, float r5) {
        return false;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    public IosgramWsProxyActivity() {
        this.statsTick = new AnonymousClass1(this);
    }

    public static CharSequence title() {
        return IosgramConfig.t("WS-прокси", "WS Proxy");
    }

    public View createView(Context r2) {
        setHasOwnBackground(true);
        this.fragmentView = super.createView(r2);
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
        AndroidUtilities.runOnUIThread(this.statsTick, 2000);
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(false);
        return;
    }

    public void onPause() {
        super.onPause();
        AndroidUtilities.cancelRunOnUIThread(this.statsTick);
    }

    private static UItem icon(UItem r0, int r1) {
        r0.iconResId = r1;
        return r0;
    }

    private CharSequence stateText() {
        if (this.busy == false) goto L7;
        return IosgramConfig.t("Запуск…", "Starting…");
    L7:
        if (IosgramWsProxy.isRunning() == false) goto L11;
        return IosgramConfig.t("Работает (127.0.0.1:" + IosgramWsProxy.port() + ")", "Running (127.0.0.1:" + IosgramWsProxy.port() + ")");
    L11:
        return IosgramConfig.t("Выключен", "Off");
    }

    protected void fillItems(ArrayList<UItem> r5, UniversalAdapter r6) {
        boolean r7 = IosgramWsProxy.isRunning();
        r5.add(UItem.asHeader(IosgramConfig.t("Локальный прокси", "Local Proxy")));
        boolean r1 = true;
        UItem r0 = icon(UItem.asCheck(1, IosgramConfig.t("WS-прокси", "WS Proxy")), R$drawable.ios_item_list_icons_proxy);
        if (r7 == false) goto L5;
    L7:
        r5.add(r0.setChecked(r1));
        r5.add(icon(UItem.asCheck(15, IosgramConfig.t("Отключать прокси при активном VPN", "Disable Proxy When VPN is Active")), R$drawable.ios_item_list_icons_key).setChecked(IosgramVpnProxyGuard.enabled()));
        r5.add(UItem.asButton(2, R$drawable.ios_item_list_icons_shuffle, IosgramConfig.t("Маршрут", "Route"), IosgramWsProxy.modeTitle(IosgramWsProxy.mode())));
        int r2 = R$drawable.ios_item_list_icons_cellular;
        String r3 = IosgramConfig.t("Тип", "Type");
        if (IosgramWsProxy.mtFrontend() == false) goto L10;
        String r4 = "MTProto";
    L11:
        r5.add(UItem.asButton(12, r2, r3, r4));
        r5.add(UItem.asButton(3, R$drawable.ios_item_list_icons_link, IosgramConfig.t("Порт", "Port"), String.valueOf(IosgramWsProxy.port())));
        r5.add(UItem.asButton(9, R$drawable.ios_item_list_icons_multiple, IosgramConfig.t("Соединений в запасе", "Pooled Connections"), String.valueOf(IosgramWsProxy.poolSize())));
        r5.add(UItem.asButton(13, R$drawable.ios_item_list_icons_speed, IosgramConfig.t("Проверить соединение", "Test Connection")));
        StringBuilder r8 = new StringBuilder();
        r8.append(stateText());
        String r9 = IosgramWsProxyWatchdog.statusLine();
        if (r7 == false) goto L16;
        if (r9 == null) goto L16;
        r8.append("\n");
        r8.append(r9);
    L16:
        if (this.lastError == null) goto L19;
        if (r7 == true) goto L19;
        r8.append("\n");
        r8.append(this.lastError);
    L19:
        String r10 = IosgramWsProxy.stats();
        if (r7 == false) goto L23;
        if (r10 == null) goto L23;
        r8.append("\n");
        r8.append(prettyStats(r10));
    L23:
        r8.append("\n\n");
        r8.append(IosgramConfig.t("Telegram подключается к серверам через WebSocket (как веб-версия), домены Cloudflare, свой CF Worker или WARP — это помогает, когда обычное соединение блокируется. Прокси работает внутри приложения и сам выбирается в списке прокси (127.0.0.1). Тип по умолчанию — MTProto, SOCKS5 можно выбрать; маршрут WARP работает только с MTProto.", "Telegram reaches its servers through WebSocket (like the web version), Cloudflare domains, your own CF Worker or WARP — useful when the usual connection is blocked. The proxy runs inside the app and is selected in the proxy list automatically (127.0.0.1). MTProto is the default type, SOCKS5 is optional; the WARP route works only with MTProto."));
        r5.add(UItem.asShadow(r8.toString()));
        r5.add(UItem.asHeader("Cloudflare"));
        String r11 = IosgramWsProxy.cfDomains();
        int r12 = R$drawable.ios_item_list_icons_language;
        String r13 = IosgramConfig.t("Свои домены", "Own Domains");
        if (r11.isEmpty() == false) goto L26;
        String r14 = IosgramConfig.t("Встроенные", "Built-in");
    L27:
        r5.add(UItem.asButton(4, r12, r13, r14));
        String r15 = IosgramWsProxy.workerDomain();
        int r16 = R$drawable.ios_item_list_icons_bot;
        if (r15.isEmpty() == false) goto L30;
        r15 = IosgramConfig.t("Нет", "None");
    L30:
        r5.add(UItem.asButton(5, r16, "CF Worker", r15));
        r5.add(icon(UItem.asCheck(6, IosgramConfig.t("CF без TLS (порт 80)", "CF without TLS (port 80)")), R$drawable.ios_item_list_icons_wifi).setChecked(IosgramWsProxy.cfNoTls()));
        r5.add(UItem.asShadow(IosgramConfig.t("Домены — свои домены на Cloudflare, проксирующие kws*.web.telegram.org (через запятую). Worker — адрес своего Cloudflare Worker (например, name.user.workers.dev). Без TLS соединение с Cloudflare идёт по порту 80 — иногда это обходит блокировку SNI; трафик Telegram при этом всё равно зашифрован.", "Domains — your own Cloudflare domains proxying kws*.web.telegram.org (comma-separated). Worker — your Cloudflare Worker address (e.g. name.user.workers.dev). Without TLS Cloudflare is reached over port 80, which sometimes bypasses SNI blocking; Telegram traffic stays encrypted anyway.")));
        r5.add(UItem.asHeader("WARP"));
        if (IosgramWsProxy.hasWarpProfile() == false) goto L33;
        String r17 = IosgramWsProxy.prefs().getString("warp_endpoint", "");
        r5.add(UItem.asButton(7, R$drawable.ios_item_list_icons_update, IosgramConfig.t("Пересоздать профиль", "Recreate Profile"), r17));
        r5.add(UItem.asButton(8, IosgramConfig.t("Удалить профиль WARP", "Delete WARP Profile")).red());
    L39:
        r5.add(UItem.asButton(11, R$drawable.ios_item_list_icons_file, IosgramConfig.t("Вставить профиль из буфера (.conf)", "Paste Profile from Clipboard (.conf)")));
        r5.add(UItem.asShadow(IosgramConfig.t("Бесплатный профиль Cloudflare WARP с маскировкой AmneziaWG. Работает внутри прокси, без VPN-разрешения; используется в маршруте «WARP (AmneziaWG)» первым, остальные — запасные.\n\n⚠️ Создавайте профиль с включённым VPN: регистрация в Cloudflare WARP из России часто блокируется, без VPN профиль может получиться нерабочим. Потом VPN можно выключить. Можно вставить и готовый .conf из приложения tg-ws-proxy (Настройки → Cloudflare → WARP / AmneziaWG → экспорт).", "A free Cloudflare WARP profile with AmneziaWG obfuscation. Runs inside the proxy without VPN permission; the «WARP (AmneziaWG)» route uses it first, the others as fallbacks.\n\n⚠️ Create the profile with a VPN on: WARP registration is often blocked in some countries and the profile may not work without it. You can turn the VPN off afterwards. You can also paste a ready .conf exported from the tg-ws-proxy app.")));
        r5.add(UItem.asShadow(IosgramConfig.t("Основано на tg-ws-proxy (Flowseal) и форке Regstar2 для Android.", "Based on tg-ws-proxy (Flowseal) and the Regstar2 Android fork.")));
        return;
    L33:
        int r18 = R$drawable.ios_item_list_icons_add;
        if (this.busy == false) goto L37;
        String r19 = this.warpStage;
        if (r19 == null) goto L37;
    L38:
        r5.add(UItem.asButton(7, r18, r19));
    L37:
        r19 = IosgramConfig.t("Создать профиль WARP", "Create WARP Profile");
        goto L38
    L26:
        r14 = String.valueOf(r11.split("[\\s,;|]+").length);
        goto L27
    L10:
        r4 = "SOCKS5";
        goto L11
    L5:
        if (this.busy == true) goto L7;
        r1 = false;
        goto L7
    }

    private static String prettyStats(String r18) {
        int r2 = 61;
        String r9 = "0";
        if (r18.startsWith("mt;") == false) goto L45;
        HashMap r1 = new HashMap();
        String[] r0 = r18.substring(3).split(";");
        int r5 = r0.length;
        int r10 = 0;
    L5:
        if (r10 >= r5) goto L10;
        String r11 = r0[r10];
        int r12 = r11.indexOf(61);
        if (r12 <= 0) goto L9;
        r1.put(r11.substring(0, r12), r11.substring(r12 + 1));
    L9:
        r10 = r10 + 1;
        goto L5
    L10:
        String r3 = (String) r1.get("actual_backend");
        if (r3 != null) goto L13;
    L14:
        r3 = (String) r1.get("outbound");
    L15:
        StringBuilder r4 = new StringBuilder();
        r4.append(IosgramConfig.t("Маршрут сейчас: ", "Current route: "));
        r4.append(routeName(r3));
        r4.append("\n");
        r4.append(IosgramConfig.t("Соединений: ", "Connections: "));
        if (r1.containsKey("active") == false) goto L18;
        String r6 = (String) r1.get("active");
    L19:
        r4.append(r6);
        r4.append(IosgramConfig.t(" активных из ", " active of "));
        if (r1.containsKey("total") == false) goto L22;
        String r7 = (String) r1.get("total");
    L23:
        r4.append(r7);
        r4.append(", ↑ ");
        r4.append(bytes((String) r1.get("bytes_up")));
        r4.append(" ↓ ");
        r4.append(bytes((String) r1.get("bytes_down")));
        String r8 = (String) r1.get("connect_ms");
        if (r8 != null) goto L26;
    L28:
        String r13 = (String) r1.get("handshake_rejected");
        if (r13 == null) goto L36;
        if (r13.isEmpty() == true) goto L36;
        if ("0".equals(r13) == true) goto L36;
        r4.append("\n");
        r4.append(IosgramConfig.t("Отклонено рукопожатий: ", "Rejected handshakes: "));
        r4.append(r13);
    L36:
        if ("true".equals(r1.get("force_test_dc")) == false) goto L38;
        r4.append("\n");
        r4.append(IosgramConfig.t("Режим тестовых DC!", "Test DC mode!"));
    L38:
        String r14 = (String) r1.get("last_error");
        if (r14 == null) goto L44;
        if (r14.isEmpty() == true) goto L44;
        r4.append("\n");
        r4.append(IosgramConfig.t("Последняя ошибка: ", "Last error: "));
        r4.append(r14);
    L44:
        return r4.toString();
    L26:
        if ("0".equals(r8) == true) goto L28;
        r4.append(IosgramConfig.t(", пинг ", ", ping "));
        r4.append(r8);
        r4.append(IosgramConfig.t(" мс", " ms"));
        goto L28
    L22:
        r7 = "0";
        goto L23
    L18:
        r6 = "0";
        goto L19
    L13:
        if (r3.isEmpty() == false) goto L15;
    L45:
        String[] r15 = r18.split(" ");
        int r16 = r15.length;
        int r17 = 0;
        String r19 = "0";
        String r110 = r19;
        String r111 = r110;
        String r112 = r111;
        String r113 = r112;
        String r114 = r113;
    L46:
        if (r17 >= r16) goto L84;
        String r20 = r15[r17];
        String[] r115 = r15;
        int r21 = r20.indexOf(r2);
        int r116 = r16;
        if (r21 <= 0) goto L82;
        String r22 = r20.substring(0, r21);
        String r23 = r20.substring(r21 + 1);
        r22.hashCode();
        byte r117 = -1;
        switch(r22.hashCode()) {
            case -879126054: goto L71;
            case -782085250: goto L68;
            case 3171: goto L65;
            case 3739: goto L62;
            case 3804: goto L59;
            case 3089570: goto L56;
            case 110549828: goto L53;
            default: goto L73;
        };
    L73:
        switch(r117) {
            case 0: goto L81;
            case 1: goto L80;
            case 2: goto L79;
            case 3: goto L78;
            case 4: goto L77;
            case 5: goto L76;
            case 6: goto L75;
            default: goto L82;
        };
    L75:
        r9 = r23;
        goto L82
    L76:
        r114 = r23;
        goto L82
    L77:
        r19 = r23;
        goto L82
    L78:
        r113 = r23;
        goto L82
    L79:
        r110 = r23;
        goto L82
    L80:
        r111 = r23;
        goto L82
    L81:
        r112 = r23;
        goto L82
    L53:
        if (r22.equals("total") == false) goto L73;
        r117 = 6;
        goto L73
    L56:
        if (r22.equals("down") == false) goto L73;
        r117 = 5;
        goto L73
    L59:
        if (r22.equals("ws") == false) goto L73;
        r117 = 4;
        goto L73
    L62:
        if (r22.equals("up") == false) goto L73;
        r117 = 3;
        goto L73
    L65:
        if (r22.equals("cf") == false) goto L73;
        r117 = 2;
        goto L73
    L68:
        if (r22.equals("worker") == false) goto L73;
        r117 = 1;
        goto L73
    L71:
        if (r22.equals("tcp_fb") == false) goto L73;
        r117 = 0;
    L82:
        r17 = r17 + 1;
        r15 = r115;
        r16 = r116;
        r2 = 61;
        goto L46
    L84:
        return IosgramConfig.t("Соединений: " + r9 + " (WS " + r19 + ", CF " + r110 + ", Worker " + r111 + ", TCP " + r112 + "), ↑ " + r113 + " ↓ " + r114, "Connections: " + r9 + " (WS " + r19 + ", CF " + r110 + ", Worker " + r111 + ", TCP " + r112 + "), ↑ " + r113 + " ↓ " + r114);
    }

    private static String routeName(String r2) {
        if (r2 == null) goto L41;
        if (r2.isEmpty() == true) goto L41;
        if ("none".equals(r2) == true) goto L41;
        r2.hashCode();
        byte r1 = -1;
        switch(r2.hashCode()) {
            case -1467154666: goto L26;
            case -1268724055: goto L23;
            case -962600206: goto L20;
            case 601253248: goto L17;
            case 895921761: goto L14;
            case 1095993149: goto L11;
            default: goto L28;
        };
    L28:
        switch(r1) {
            case 0: goto L38;
            case 1: goto L36;
            case 2: goto L34;
            case 3: goto L32;
            case 4: goto L30;
            case 5: goto L30;
            default: goto L29;
        };
    L29:
        return r2;
    L30:
        return "CF Worker";
    L32:
        return "TCP";
    L34:
        return "WebSocket";
    L36:
        return "Cloudflare";
    L38:
        return "WARP";
    L11:
        if (r2.equals("worker_ws") == false) goto L28;
        r1 = 5;
        goto L28
    L14:
        if (r2.equals("cf_worker_ws") == false) goto L28;
        r1 = 4;
        goto L28
    L17:
        if (r2.equals("tcp_fallback") == false) goto L28;
        r1 = 3;
        goto L28
    L20:
        if (r2.equals("direct_ws") == false) goto L28;
        r1 = 2;
        goto L28
    L23:
        if (r2.equals("cf_proxy_ws") == false) goto L28;
        r1 = 1;
        goto L28
    L26:
        if (r2.equals("awg_warp") == false) goto L28;
        r1 = 0;
    L41:
        return IosgramConfig.t("ещё нет", "none yet");
    }

    private static String bytes(String r4) {
        long r0 = 0;
        if (r4 == null) goto L6;
        r0 = Long.parseLong(r4.trim());     // Catch: Exception -> L15
    L6:
        if (r0 >= 1024) goto L10;
        return r0 + " B";
    L10:
        if (r0 >= 1048576) goto L14;
        return String.format(Locale.US, "%.1f KB", new Object[]{Float.valueOf(r0 / 1024.0f)});
    L14:
        return String.format(Locale.US, "%.1f MB", new Object[]{Float.valueOf(r0 / 1048576.0f)});
    }

    private void refresh() {
        if (this.listView != null) goto L5;
        return;
    L5:
        if (this.listView.adapter == null) goto L9;
        this.listView.adapter.update(true);
        return;
    }

    private void restartIfRunning() {
        if (IosgramWsProxy.isRunning() == false) goto L6;
        this.busy = true;
        refresh();
        IosgramWsProxy.start(new IosgramWsProxyActivity$$ExternalSyntheticLambda0(this));
        return;
    }

    private /* synthetic */ void lambda$restartIfRunning$0(boolean r1, String r2) {
        this.busy = false;
        this.lastError = r2;
        refresh();
    }

    protected void onClick(UItem r12, View r13, int r14, float r15, float r16) {
        int r4 = 0;
        String r5 = null;
        switch(r12.id) {
            case 1: goto L55;
            case 2: goto L45;
            case 3: goto L43;
            case 4: goto L41;
            case 5: goto L39;
            case 6: goto L37;
            case 7: goto L34;
            case 8: goto L29;
            case 9: goto L27;
            case 10: goto L25;
            case 11: goto L63;
            case 12: goto L9;
            case 13: goto L7;
            case 14: goto L73;
            case 15: goto L5;
            default: goto L73;
        };
    L5:
        IosgramVpnProxyGuard.setEnabled(!IosgramVpnProxyGuard.enabled());
        refresh();
        return;
    L7:
        runDiagnostics();
        return;
    L9:
        final boolean r1 = IosgramWsProxy.mtFrontend();
        AlertDialog.Builder r7 = new AlertDialog.Builder(getParentActivity());
        r7.setTitle(IosgramConfig.t("Тип прокси", "Proxy Type"));
        r7.setItems(new CharSequence[]{IosgramConfig.t("MTProto (по умолчанию, с WARP)", "MTProto (default, with WARP)"), IosgramConfig.t("SOCKS5 (без WARP)", "SOCKS5 (no WARP)")}, new IosgramWsProxyActivity$$ExternalSyntheticLambda1(this, r1));
        r7.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
        showDialog(r7.create());
        return;
    L25:
        presentFragment(new ProxyListActivity());
        return;
    L27:
        askText(IosgramConfig.t("Соединений в запасе", "Pooled Connections"), IosgramConfig.t("Сколько WebSocket-соединений держать открытыми заранее (0–16)", "How many WebSocket connections to keep open in advance (0–16)"), String.valueOf(IosgramWsProxy.poolSize()), "4", true, new IosgramWsProxyActivity$$ExternalSyntheticLambda5(this));
        return;
    L29:
        AlertDialog r2 = new AlertDialog.Builder(getParentActivity()).setTitle(IosgramConfig.t("Удалить профиль WARP?", "Delete WARP profile?")).setMessage(IosgramConfig.t("Маршрут вернётся к «Авто».", "The route goes back to «Auto».")).setPositiveButton(IosgramConfig.t("Удалить", "Delete"), new IosgramWsProxyActivity$$ExternalSyntheticLambda10(this)).setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null).create();
        showDialog(r2);
        View r0 = r2.getButton(-1);
        if ((r0 instanceof TextView) == false) goto L70;
        ((TextView) r0).setTextColor(Theme.getColor(Theme.key_text_RedBold));
        return;
    L70:
        return;
    L37:
        IosgramWsProxy.prefs().edit().putBoolean("cf_no_tls", !IosgramWsProxy.cfNoTls()).apply();
        refresh();
        restartIfRunning();
        return;
    L39:
        askText("CF Worker", IosgramConfig.t("Адрес Cloudflare Worker. Пусто — не использовать.", "Cloudflare Worker address. Empty — don't use."), IosgramWsProxy.workerDomain(), "name.user.workers.dev", false, new IosgramWsProxyActivity$$ExternalSyntheticLambda7(this));
        return;
    L41:
        askText(IosgramConfig.t("Свои домены", "Own Domains"), IosgramConfig.t("Через запятую. Пусто — встроенные домены.", "Comma-separated. Empty — built-in domains."), IosgramWsProxy.cfDomains(), "example.com", false, new IosgramWsProxyActivity$$ExternalSyntheticLambda6(this));
        return;
    L43:
        askText(IosgramConfig.t("Порт", "Port"), IosgramConfig.t("Локальный порт (1024–65535). Если на телефоне есть другие приложения с локальным прокси, проверьте, чтобы порты не совпадали.", "Local port (1024–65535). If other apps on the phone run a local proxy, make sure the ports differ."), String.valueOf(IosgramWsProxy.port()), "1080", true, new IosgramWsProxyActivity$$ExternalSyntheticLambda4(this));
        return;
    L45:
        final String[] r3 = IosgramWsProxy.MODES;
        CharSequence[] r6 = new CharSequence[r3.length];
        String r8 = IosgramWsProxy.mode();
        final int r9 = 0;
    L47:
        if (r4 >= r3.length) goto L52;
        r6[r4] = IosgramWsProxy.modeTitle(r3[r4]);
        if (r3[r4].equals(r8) == false) goto L51;
        r9 = r4;
    L51:
        r4 = r4 + 1;
        goto L47
    L52:
        AlertDialog.Builder r10 = new AlertDialog.Builder(getParentActivity());
        r10.setTitle(IosgramConfig.t("Маршрут", "Route"));
        r10.setItems(r6, new IosgramWsProxyActivity$$ExternalSyntheticLambda3(this, r9, r3));
        r10.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
        showDialog(r10.create());
        return;
    L63:
        ClipboardManager r11 = (ClipboardManager) getParentActivity().getSystemService("clipboard");     // Catch: Throwable -> L62
        if (r11 == null) goto L21;
        if (r11.hasPrimaryClip() == false) goto L21;
        if (r11.getPrimaryClip().getItemCount() <= 0) goto L21;
        CharSequence r17 = r11.getPrimaryClip().getItemAt(0).coerceToText(getParentActivity());     // Catch: Throwable -> L62
        if (r17 == null) goto L21;
        r5 = r17.toString();     // Catch: Throwable -> L62
    L21:
        String r18 = IosgramWsProxy.importWarpProfile(r5);
        if (r18 != null) goto L24;
        IosgramWsProxy.prefs().edit().putString("mode", "warp").putString("frontend", "mtproto").apply();
        BulletinFactory.of(this).createSimpleBulletin(R$raw.contact_check, IosgramConfig.t("Профиль WARP вставлен — маршрут «WARP»", "WARP profile pasted — «WARP» route")).show();
        refresh();
        restartIfRunning();
        return;
    L24:
        BulletinFactory.of(this).createErrorBulletin(r18).show();
        return;
    L73:
        return;
    L34:
        if (this.busy == true) goto L71;
        this.busy = true;
        this.warpStage = IosgramConfig.t("Создание…", "Creating…");
        refresh();
        IosgramWsProxy.createWarpProfile(new IosgramWsProxyActivity$$ExternalSyntheticLambda8(this), new IosgramWsProxyActivity$$ExternalSyntheticLambda9(this));
        return;
    L71:
        return;
    L55:
        if (this.busy == false) goto L57;
        return;
    L57:
        if (IosgramWsProxy.isRunning() == false) goto L60;
        IosgramWsProxy.stop(new IosgramWsProxyActivity$$ExternalSyntheticLambda20(this));
        this.lastError = null;
        refresh();
        return;
    L60:
        this.busy = true;
        this.lastError = null;
        refresh();
        IosgramWsProxy.start(new IosgramWsProxyActivity$$ExternalSyntheticLambda2(this));
    }

    private /* synthetic */ void lambda$onClick$1(boolean r1, String r2) {
        refresh();
    }

    private /* synthetic */ void lambda$onClick$2(boolean r2, String r3) {
        this.busy = false;
        this.lastError = r3;
        if (r2 == true) goto L6;
        if (r3 == null) goto L6;
        BulletinFactory.of(this).createErrorBulletin(r3).show();
    L6:
        refresh();
    }

    private /* synthetic */ void lambda$onClick$3(int r3, String[] r4, DialogInterface r5, int r6) {
        if (r6 != r3) goto L5;
        return;
    L5:
        if ("warp".equals(r4[r6]) == true) goto L7;
    L9:
        IosgramWsProxy.prefs().edit().putString("mode", r4[r6]).apply();
        refresh();
        restartIfRunning();
        return;
    L7:
        if (IosgramWsProxy.hasWarpProfile() == true) goto L9;
        BulletinFactory.of(this).createSimpleBulletin(R$raw.info, IosgramConfig.t("Сначала создайте профиль WARP ниже", "Create a WARP profile below first")).show();
        goto L9
    }

    private /* synthetic */ void lambda$onClick$6(String r3) {
        final int r4 = Utilities.parseInt(r3).intValue();
        if (r4 >= 1024) goto L5;
    L12:
        BulletinFactory.of(this).createErrorBulletin(IosgramConfig.t("Неверный порт", "Invalid port")).show();
        return;
    L5:
        if (r4 > 65535) goto L12;
        if (IosgramWsProxy.isRunning() == false) goto L9;
        IosgramWsProxy.stop(new IosgramWsProxyActivity$$ExternalSyntheticLambda12(this, r4));
    L10:
        refresh();
        return;
    L9:
        IosgramWsProxy.prefs().edit().putInt("port", r4).apply();
        goto L10
    }

    private /* synthetic */ void lambda$onClick$5(int r1, boolean r2, String r3) {
        IosgramWsProxy.prefs().edit().putInt("port", r1).apply();
        this.busy = true;
        IosgramWsProxy.start(new IosgramWsProxyActivity$$ExternalSyntheticLambda17(this));
    }

    private /* synthetic */ void lambda$onClick$4(boolean r1, String r2) {
        this.busy = false;
        this.lastError = r2;
        refresh();
    }

    private /* synthetic */ void lambda$onClick$7(String r3) {
        int r4 = Math.max(0, Math.min(16, Utilities.parseInt(r3).intValue()));
        IosgramWsProxy.prefs().edit().putInt("pool", r4).apply();
        refresh();
        restartIfRunning();
    }

    private /* synthetic */ void lambda$onClick$8(String r3) {
        IosgramWsProxy.prefs().edit().putString("cf_domains", r3.trim()).apply();
        refresh();
        restartIfRunning();
    }

    private /* synthetic */ void lambda$onClick$9(String r3) {
        IosgramWsProxy.prefs().edit().putString("worker", r3.trim()).apply();
        refresh();
        restartIfRunning();
    }

    private /* synthetic */ void lambda$onClick$10(String r1) {
        this.warpStage = r1;
        refresh();
    }

    private /* synthetic */ void lambda$onClick$11(boolean r3, String r4) {
        this.busy = false;
        this.warpStage = null;
        if (r3 == false) goto L5;
        IosgramWsProxy.prefs().edit().putString("mode", "warp").putString("frontend", "mtproto").apply();
        BulletinFactory.of(this).createSimpleBulletin(R$raw.contact_check, IosgramConfig.t("Профиль WARP готов — маршрут «WARP»", "WARP profile ready — «WARP» route")).show();
    L7:
        refresh();
        restartIfRunning();
        return;
    L5:
        if (r4 == null) goto L7;
        BulletinFactory.of(this).createErrorBulletin(r4).show();
        goto L7
    }

    private /* synthetic */ void lambda$onClick$12(AlertDialog r2, int r3) {
        IosgramWsProxy.deleteWarpProfile();
        if ("warp".equals(IosgramWsProxy.mode()) == false) goto L5;
        IosgramWsProxy.prefs().edit().putString("mode", "auto").apply();
    L5:
        refresh();
        restartIfRunning();
    }

    private /* synthetic */ void lambda$onClick$13(boolean r1, DialogInterface r2, int r3) {
        if (r3 != 0) goto L4;
        boolean r4 = true;
    L5:
        if (r4 != r1) goto L7;
        return;
    L7:
        SharedPreferences.Editor r5 = IosgramWsProxy.prefs().edit();
        if (r3 != 0) goto L10;
        String r6 = "mtproto";
    L11:
        r5.putString("frontend", r6).apply();
        refresh();
        restartIfRunning();
        return;
    L10:
        r6 = "socks5";
        goto L11
    L4:
        r4 = false;
        goto L5
    }

    private void runDiagnostics() {
        runDiagnostics(this, new IosgramWsProxyActivity$$ExternalSyntheticLambda15(this));
    }

    public static void runDiagnostics(final BaseFragment r3, final Runnable r4) {
        if (r3 != null) goto L4;
        return;
    L4:
        if (r3.getParentActivity() == null) goto L8;
        final AlertDialog r0 = new AlertDialog(r3.getParentActivity(), 3);
        r0.setCanCancel(false);
        r0.show();
        new Thread(new IosgramWsProxyActivity$$ExternalSyntheticLambda16(r0, r3, r4), "iosgram-ws-diag").start();
        return;
    }

    static /* synthetic */ void lambda$runDiagnostics$17(final AlertDialog r2, final BaseFragment r3, final Runnable r4) {
        final IosgramWsProxy.Diagnostics r0 = IosgramWsProxy.diagnose();
        AndroidUtilities.runOnUIThread(new IosgramWsProxyActivity$$ExternalSyntheticLambda14(r2, r3, r0, r4));
    }

    static /* synthetic */ void lambda$runDiagnostics$16(AlertDialog r6, final BaseFragment r7, final IosgramWsProxy.Diagnostics r8, Runnable r9) {
        r6.dismiss();     // Catch: Throwable -> L12
    L4:
        if (r7.getParentActivity() == null) goto L15;
        final String r10 = r8.report;
        if (r10.length() <= 120000) goto L8;
        r10 = r10.substring(0, 6000) + "\n…\n" + r10.substring(r10.length() - 110000);
    L8:
        r7.showDialog(new IosgramDiagSheet(r7.getParentActivity(), IosgramConfig.t("Диагностика прокси", "Proxy Diagnostics"), r8.summary, new IosgramWsProxyActivity$$ExternalSyntheticLambda11(r10, r7), new IosgramWsProxyActivity$$ExternalSyntheticLambda13(r8, r7, r10)));
        if (r9 == null) goto L16;
        r9.run();
        return;
    L16:
        return;
    }

    static /* synthetic */ void lambda$runDiagnostics$14(String r1, BaseFragment r2) {
        AndroidUtilities.addToClipboard(r1);
        BulletinFactory.of(r2).createCopyBulletin(IosgramConfig.t("Отчёт с журналом скопирован", "Report with the log copied")).show();
    }

    static /* synthetic */ void lambda$runDiagnostics$15(IosgramWsProxy.Diagnostics r5, BaseFragment r6, String r7) {
        File r0 = new File(ApplicationLoader.getFilesDirFixed(), "logs");     // Catch: Throwable -> L12
        r0.mkdirs();     // Catch: Throwable -> L12
        File r1 = new File(r0, "iosgram-ws-proxy-report.txt");     // Catch: Throwable -> L12
        FileOutputStream r2 = new FileOutputStream(r1);     // Catch: Throwable -> L12
        r2.write(r5.report.getBytes(StandardCharsets.UTF_8));     // Catch: Throwable -> L6
        r2.close();     // Catch: Throwable -> L12
        Intent r8 = new Intent("android.intent.action.SEND");     // Catch: Throwable -> L12
        r8.setType("text/plain");     // Catch: Throwable -> L12
        r8.putExtra("android.intent.extra.STREAM", FileProvider.getUriForFile(r6.getParentActivity(), ApplicationLoader.getApplicationId() + ".provider", r1));     // Catch: Throwable -> L12
        r8.addFlags(1);     // Catch: Throwable -> L12
        r6.getParentActivity().startActivity(Intent.createChooser(r8, IosgramConfig.t("Отчёт прокси", "Proxy Report")));     // Catch: Throwable -> L12
        return;
    L6:
        th = move-exception;
        r2.close();     // Catch: Throwable -> L9
    L11:
        throw th;     // Catch: Throwable -> L12
    L9:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L12
    L12:
        AndroidUtilities.addToClipboard(r7);
        BulletinFactory.of(r6).createCopyBulletin(IosgramConfig.t("Отчёт скопирован", "Report copied")).show();
    }

    private void askText(CharSequence r10, CharSequence r11, String r12, String r13, boolean r14, final TextResult r15) {
        Activity r0 = getParentActivity();
        if (r0 != null) goto L5;
        return;
    L5:
        final EditTextBoldCursor r1 = new EditTextBoldCursor(r0);
        IosFonts.textViewSetTextSize(r1, 1, 16.0f);
        IosFonts.textViewSetTypeface(r1, IosFonts.regular());
        r1.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        r1.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        r1.setHint(r13);
        r1.setSingleLine(true);
        if (r14 == false) goto L8;
        int r16 = 2;
    L9:
        r1.setInputType(r16);
        r1.setImeOptions(6);
        r1.setCursorColor(IosColors.accent());
        r1.setCursorSize(AndroidUtilities.dp(19.0f));
        r1.setCursorWidth(1.5f);
        GradientDrawable r17 = new GradientDrawable();
        r17.setCornerRadius(AndroidUtilities.dp(10.0f));
        if (Theme.isCurrentThemeDark() == false) goto L12;
        int r2 = -13882322;
    L13:
        r17.setColor(r2);
        r1.setBackground(r17);
        r1.setPadding(AndroidUtilities.dp(12.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(10.0f));
        r1.setText(r12);
        r1.setSelection(r1.length());
        FrameLayout r18 = new FrameLayout(r0);
        r18.addView(r1, LayoutHelper.createFrame(-1, -2.0f, 48, 22.0f, 6.0f, 22.0f, 4.0f));
        AlertDialog r19 = new AlertDialog.Builder(r0).setTitle(r10).setMessage(r11).setView(r18).setPositiveButton(IosgramConfig.t("Готово", "Done"), new IosgramWsProxyActivity$$ExternalSyntheticLambda18(r15, r1)).setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null).create();
        r19.setOnShowListener(new IosgramWsProxyActivity$$ExternalSyntheticLambda19(r1));
        showDialog(r19);
        return;
    L12:
        r2 = -1052684;
        goto L13
    L8:
        r16 = 17;
        goto L9
    }

    static /* synthetic */ void lambda$askText$18(TextResult r0, EditTextBoldCursor r1, AlertDialog r2, int r3) {
        if (r1.getText() != null) goto L5;
        String r4 = "";
    L6:
        r0.done(r4);
        return;
    L5:
        r4 = r1.getText().toString();
        goto L6
    }

    static /* synthetic */ void lambda$askText$19(EditTextBoldCursor r0, DialogInterface r1) {
        r0.requestFocus();
        AndroidUtilities.showKeyboard(r0);
    }
}
