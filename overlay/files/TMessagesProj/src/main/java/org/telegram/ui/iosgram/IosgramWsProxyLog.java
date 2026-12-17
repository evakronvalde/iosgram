package org.telegram.ui.iosgram;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.text.TextUtils;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.SharedConfig;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * On-demand diagnostic logger for {@link IosgramWsProxy}.
 *
 * Design rules:
 * 1. ZERO continuous background logging, zero polling timers, zero automatic disk writes when healthy.
 * 2. Events are buffered strictly inside a bounded in-memory ring (max 280 entries) ONLY during:
 *    - The short startup/init window (12 s after start/restart),
 *    - Explicit errors / connection failures / native errors / watchdog recoveries,
 *    - An explicit user-initiated capture session («Перезапустить и записать лог»).
 * 3. Every error & core log snippet is classified with human + AI readable tags tailored for Russian
 *    network / TSPU (DPI) realities (SNI RST, 16KB TLS blackhole, DNS poisoning, IPv6 blackhole,
 *    CF Worker 403/522/1001/1101, WSS upgrade drops, port conflicts, VPN & Samsung Doze conflicts).
 * 4. All secrets (MTProto secret, custom Worker domain, CF domains, WARP PrivateKey) are redacted
 *    before export via {@link IosgramWsProxy#maskSensitiveReport(String)}.
 */
public final class IosgramWsProxyLog {

    private static final int MAX_ENTRIES = 280;
    private static final long INIT_WINDOW_MS = 12_000L;
    public static final long MANUAL_CAPTURE_MS = 20_000L;

    public static final class Cause {
        public final String code;
        public final String severity; // CRITICAL | ERROR | WARN | INFO
        public final String titleRu;
        public final String titleEn;
        public final String hintRu;
        public final String hintEn;

        Cause(String code, String severity, String titleRu, String titleEn, String hintRu, String hintEn) {
            this.code = code;
            this.severity = severity;
            this.titleRu = titleRu;
            this.titleEn = titleEn;
            this.hintRu = hintRu;
            this.hintEn = hintEn;
        }

        public String title() {
            return IosgramConfig.t(titleRu, titleEn);
        }

        public String hint() {
            return IosgramConfig.t(hintRu, hintEn);
        }
    }

    private static final class Entry {
        final long wallMs;
        final String tag;   // INIT | ERR | WARN | CAPTURE | DIAG
        final String code;  // classified cause code or EVENT
        final String message;

        Entry(long wallMs, String tag, String code, String message) {
            this.wallMs = wallMs;
            this.tag = tag;
            this.code = code;
            this.message = message;
        }
    }

    private static final Object LOCK = new Object();
    private static final ArrayDeque<Entry> RING = new ArrayDeque<>(MAX_ENTRIES);
    private static volatile long initWindowUntilMs;
    private static volatile long manualCaptureUntilMs;
    private static volatile String lastFailureSummary;
    private static volatile String lastFailureCode;
    private static volatile long lastFailureWallMs;
    private static volatile String lastCoreTailOnError;

    private IosgramWsProxyLog() {
    }

    /** Opens the brief 12-second init capture window (no disk writes, no timer). */
    public static void beginInitWindow(String contextInfo) {
        initWindowUntilMs = SystemClock.elapsedRealtime() + INIT_WINDOW_MS;
        addLocked("INIT", "PROXY_INIT", contextInfo);
    }

    /** Opens an explicit user-requested manual capture window (20 s). */
    public static void beginManualCapture() {
        manualCaptureUntilMs = SystemClock.elapsedRealtime() + MANUAL_CAPTURE_MS;
        addLocked("CAPTURE", "CAPTURE_START", "Manual diagnostic capture started (" + (MANUAL_CAPTURE_MS / 1000) + "s window)");
    }

    public static boolean isManualCaptureActive() {
        return SystemClock.elapsedRealtime() < manualCaptureUntilMs;
    }

    public static boolean isRecordingWindow() {
        final long now = SystemClock.elapsedRealtime();
        return now < initWindowUntilMs || now < manualCaptureUntilMs;
    }

    /** Logs an informational line ONLY if inside init window or active manual capture. No-op otherwise. */
    public static void noteIfRecording(String phase, String message) {
        if (!isRecordingWindow() || TextUtils.isEmpty(message)) return;
        final String tag = isManualCaptureActive() ? "CAPTURE" : "INIT";
        addLocked(tag, phase, message);
    }

    /** Always records an error event (even outside capture windows) + classifies its RF/DPI cause. */
    public static Cause recordError(String source, String detail) {
        final String raw = (source == null ? "" : source + ": ") + (detail == null ? "" : detail);
        final Cause c = classify(raw);
        addLocked("ERR", c.code, raw);
        lastFailureCode = c.code;
        lastFailureSummary = "[" + c.code + "] " + c.title() + " — " + c.hint();
        lastFailureWallMs = System.currentTimeMillis();
        return c;
    }

    /** Records an important lifecycle event regardless of capture window (e.g. WARP retune start/ok). */
    public static void recordEvent(String code, String detail) {
        if (TextUtils.isEmpty(detail)) return;
        addLocked("INFO", TextUtils.isEmpty(code) ? "INFO" : code, detail);
    }

    /** Records a warning (failover, watchdog thaw, VPN pause). */
    public static void recordWarn(String code, String detail) {
        if (TextUtils.isEmpty(detail)) return;
        addLocked("WARN", TextUtils.isEmpty(code) ? "WARN" : code, detail);
    }

    /** Clears last failure banner when connection recovers cleanly. */
    public static void recordConnectedOk(String detail) {
        noteIfRecording("PROXY_READY", detail);
        lastFailureSummary = null;
        lastFailureCode = null;
    }

    /** Captures a bounded logcat tail from our own Go core (`TgWsProxy`) strictly on demand / error. */
    public static String snapshotCoreLog(int maxLines) {
        try {
            final int lines = Math.max(50, Math.min(600, maxLines));
            final Process p = Runtime.getRuntime().exec(new String[]{
                "logcat", "-d", "-v", "time", "-t", String.valueOf(lines), "-s", "TgWsProxy:V"
            });
            final ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try (InputStream in = p.getInputStream()) {
                final byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) > 0 && bo.size() < 262_144) {
                    bo.write(buf, 0, r);
                }
            }
            try {
                p.destroy();
            } catch (Throwable ignore) {
            }
            return bo.toString("UTF-8");
        } catch (Throwable e) {
            return "(logcat unavailable: " + e.getClass().getSimpleName() + ": " + e.getMessage() + ")";
        }
    }

    public static void captureCoreTailForError() {
        final String tail = snapshotCoreLog(250);
        if (!TextUtils.isEmpty(tail)) {
            lastCoreTailOnError = tail;
            final List<Cause> detected = detectCausesInText(tail);
            if (!detected.isEmpty() && ("UNKNOWN_NET_ERR".equals(lastFailureCode) || TextUtils.isEmpty(lastFailureCode))) {
                final Cause primary = detected.get(0);
                lastFailureCode = primary.code;
                lastFailureSummary = "[" + primary.code + "] " + primary.title() + " — " + primary.hint();
            }
        }
    }

    public static boolean hasError() {
        return !TextUtils.isEmpty(lastFailureSummary);
    }

    public static String lastFailureBanner() {
        return lastFailureSummary;
    }

    public static int entryCount() {
        synchronized (LOCK) {
            return RING.size();
        }
    }

    public static void clear() {
        synchronized (LOCK) {
            RING.clear();
        }
        lastFailureSummary = null;
        lastFailureCode = null;
        lastFailureWallMs = 0L;
        lastCoreTailOnError = null;
    }

    private static void addLocked(String tag, String code, String message) {
        final String clean = message == null ? "" : message.replace('\r', ' ').trim();
        synchronized (LOCK) {
            while (RING.size() >= MAX_ENTRIES) {
                RING.pollFirst();
            }
            RING.addLast(new Entry(System.currentTimeMillis(), tag, code, clean));
        }
    }

    /** Classifies a single error or log snippet using Russian network / TSPU (DPI) signatures. */
    public static Cause classify(String text) {
        final String s = text == null ? "" : text.toLowerCase(Locale.ROOT);

        if (s.contains("unsatisfiedlinkerror") || s.contains("dlopen") || s.contains("failed to load") || s.contains("не загрузил")) {
            return new Cause(
                "CORE_LOAD_FAIL", "CRITICAL",
                "Не загрузилась нативная библиотека прокси (.so)",
                "Native proxy core (.so) failed to load",
                "Проверьте, что установлен arm64 APK, переустановите приложение.",
                "Verify arm64 APK ABI match and reinstall the app."
            );
        }
        if (s.contains("address already in use") || s.contains("eaddrinuse") || s.contains("занят") || s.contains("code -3")) {
            return new Cause(
                "PORT_IN_USE", "ERROR",
                "Локальный порт уже занят",
                "Local loopback port is already in use",
                "Выберите другой порт (например 1082 или 1443) в настройках WS-прокси.",
                "Pick another port (e.g. 1082 or 1443) in WS Proxy settings."
            );
        }
        if (s.contains("no usable route") || s.contains("не настроен") || s.contains("code -4")) {
            return new Cause(
                "ROUTE_UNCONFIGURED", "ERROR",
                "Выбранный маршрут не настроен",
                "Selected route has no configured endpoint",
                "Укажите адрес своего CF Worker, импортируйте профиль WARP или выберите другой маршрут.",
                "Configure a CF Worker URL, import a WARP profile, or switch route."
            );
        }
        if (s.contains("invalid mtproto") || s.contains("неверный секрет") || s.contains("invalid settings") || s.contains("code -2")) {
            return new Cause(
                "BAD_CONFIG", "ERROR",
                "Некорректная конфигурация прокси / секрета",
                "Invalid proxy configuration or MTProto secret",
                "Проверьте формат доменов, URL Worker (https://...) и переключите прокси.",
                "Check domain list / Worker URL format (https://...) and restart proxy."
            );
        }
        if (s.contains("vpn") && (s.contains("conflict") || s.contains("paused") || s.contains("active") || s.contains("приостанов"))) {
            return new Cause(
                "VPN_CONFLICT", "WARN",
                "Активный VPN конфликтует или приостановил прокси",
                "Active system VPN paused or conflicts with proxy",
                "Используйте либо VPN, либо WS-прокси (включите «Отключать прокси при активном VPN»).",
                "Use either system VPN or WS Proxy (enable 'Disable Proxy When VPN is Active')."
            );
        }
        if (s.contains("freezer") || s.contains("doze") || s.contains("dead loopback") || s.contains("deep sleep")) {
            return new Cause(
                "DOZE_FREEZER", "WARN",
                "Система заморозила локальный сокет (Doze / Samsung Deep Sleep)",
                "OS froze proxy loopback socket (Doze / App Freezer)",
                "Исключите iOSgram из оптимизации батареи (Samsung: Батарея → Без ограничений).",
                "Set iOSgram battery usage to Unrestricted (disable Samsung Deep Sleep)."
            );
        }
        if (s.contains("error 1101") || s.contains("error 1102") || s.contains("status 1101") || s.contains("status 1102")
                || s.contains("http 1101") || s.contains("http 1102")
                || s.contains("exceeded cpu") || s.contains("worker threw exception")) {
            return new Cause(
                "CF_WORKER_1101", "ERROR",
                "Ошибка скрипта или лимит CF Worker (HTTP 1101/1102)",
                "CF Worker exception or CPU/quota limit (1101/1102)",
                "Проверьте дневной лимит Cloudflare (100k req/day) и код Worker в дашборде.",
                "Check Cloudflare daily free quota (100k req/day) and Worker script logs."
            );
        }
        if (s.contains(" 403") || s.contains("status 403") || s.contains("http 403") || s.contains("error 1010") || s.contains("error 1020") || s.contains("forbidden")) {
            return new Cause(
                "CF_WORKER_403", "ERROR",
                "Cloudflare / Worker отклонил запрос (HTTP 403 / WAF)",
                "Cloudflare / Worker rejected request (HTTP 403 / WAF)",
                "Возможно сработало правило WAF, неверный путь/секрет или блокировка IP/ASN.",
                "Check Worker auth/path, WAF rules, or blocked ASN."
            );
        }
        if (s.contains(" 522") || s.contains(" 523") || s.contains(" 524") || s.contains(" 525") || s.contains(" 526")
                || s.contains(" 530") || s.contains("error 1001") || s.contains("error 1016")) {
            return new Cause(
                "CF_WORKER_522_524", "ERROR",
                "Cloudflare не достучался до узла (HTTP 522–530 / 1001)",
                "Cloudflare origin/DNS failure (HTTP 522–530 / 1001)",
                "Проверьте DNS-запись своего домена/Worker или смените маршрут (Direct WS / WARP).",
                "Check Cloudflare domain DNS record / Worker health or switch route."
            );
        }
        if (s.contains("bad handshake") || s.contains("websocket: ") || s.contains("unexpected eof")
                || s.contains(" 426") || s.contains(" 502") || s.contains("upgrade")) {
            return new Cause(
                "WSS_UPGRADE_DROP", "ERROR",
                "Разрыв WebSocket Upgrade (ТСПУ/прокси режет WSS)",
                "WebSocket Upgrade dropped (DPI/proxy interference)",
                "В «Протокол CF Worker» выберите chunk_relay (или Авто с failover).",
                "Switch CF Worker transport to chunk_relay (or Auto failover)."
            );
        }
        if (s.contains("no such host") || s.contains("nxdomain") || s.contains("lookup ") || s.contains("dns")
                || s.contains("127.0.0.1:443") || s.contains("0.0.0.0")) {
            return new Cause(
                "DNS_POISON", "ERROR",
                "Ошибка или подмена DNS провайдером (РФ)",
                "DNS resolution failed or poisoned",
                "Включите Персональный DNS (DoT, например dns.quad9.net / comss / свой) или переключитесь на CF Worker.",
                "Enable Private DNS (DoT) in Android settings or use a custom domain / Worker."
            );
        }
        if ((s.contains("network is unreachable") || s.contains("eafnosupport") || s.contains("no route to host"))
                && (s.contains("[") || s.contains("ipv6") || s.contains("tcp6") || s.contains("udp6"))) {
            return new Cause(
                "IPV6_BLACKHOLE", "WARN",
                "Сломанный IPv6-маршрут у оператора",
                "IPv6 blackhole / unreachable route",
                "Оператор выдал нерабочий IPv6. Отключите IPv6 в APN или используйте маршрут CF/Worker по IPv4.",
                "Carrier IPv6 route is broken; prefer IPv4 or switch route."
            );
        }
        if (s.contains("first_terminator=client_to_upstream") && s.contains("down_bytes=0")
                && s.contains("fallback_used=true")) {
            return new Cause(
                "CLIENT_TIMEOUT_BEFORE_FALLBACK", "WARN",
                "Telegram закрыл сокет до завершения фоллбэка",
                "Telegram closed the client socket before fallback connected",
                "Основной маршрут слишком долго не отвечал (например, таймаут WARP 10 с > таймаута Telegram 8 с), поэтому резервный маршрут подключился уже к закрытому сокету. Выберите режим «Авто» (сначала Cloudflare порт 80) или рабочий маршрут напрямую.",
                "Primary route timed out slower than Telegram's socket timeout, so the fallback connected after Telegram had already closed the socket. Switch mode to Auto (Cloudflare port 80 first) or directly to a working route."
            );
        }
        if (s.contains("configureawgwarp rc=") || s.contains("start.warp_configure")
                || s.contains("validateawgwarpconfig rc=") || s.contains("start.warp_validate")
                || s.contains("awg/warp route configuration rejected")
                || s.contains("resolve awg/warp endpoint")
                || s.contains("config_or_tunnel_init_failed")) {
            return new Cause(
                "WARP_CONFIG_FAILED", "ERROR",
                "Не удалось инициализировать туннель WARP (DNS или профиль)",
                "Failed to initialize WARP tunnel (DNS or profile)",
                "Ядро AmneziaWG не смогло поднять профиль (чаще всего провайдер не резолвит engage.cloudflareclient.com или повреждено поле в .conf). Нажмите «Проверить и автоподобрать», чтобы переключиться на прямой IPv4-адрес, или пересоздайте профиль.",
                "AmneziaWG core could not initialize the profile (usually ISP failed to resolve engage.cloudflareclient.com or a .conf field is invalid). Tap «Check & Auto-Tune» to switch to a direct IPv4 endpoint, or recreate the profile."
            );
        }
        if (s.contains("blocked_ru_colo_")) {
            return new Cause(
                "WARP_RU_COLO_BLOCKED", "WARN",
                "WARP направлен через российский узел Cloudflare (DME/LED/KJA)",
                "WARP routed through a Russian Cloudflare PoP (DME/LED/KJA)",
                "Провайдер маршрутизирует этот IP WARP в локальный узел Cloudflare в РФ, откуда доступ к Telegram ограничен. Повторите автоподбор или выберите адрес из подсетей 8.x / 162.159.193.x, либо переключитесь на CF Worker.",
                "ISP routes this WARP IP to a local Russian Cloudflare PoP where Telegram access is restricted. Retry auto-tune, try an 8.x / 162.159.193.x endpoint, or switch to CF Worker."
            );
        }
        if (s.contains("awg_warp_duplex_cooldown") || s.contains("zero-downlink")
                || s.contains("handshake_ok_no_tcp")
                || s.contains("telegram_roundtrip_failed")
                || s.contains("confirm_roundtrip_failed")
                || (s.contains("bytes_down=0") && parseLogLong(s, "bytes_up=") >= 1024L
                    && (s.contains("actual_backend=awg_warp") || s.contains("selected_backend=awg_warp")
                        || s.contains("mtproto_duplex_verified=false")))
                || (s.contains("down_bytes=0") && s.contains("actual_backend=awg_warp")
                    && (!s.contains("first_terminator=client_to_upstream")
                        || (!s.contains("up_bytes=0") && parseLogLong(s, "duration_ms=") >= 3000L)))) {
            return new Cause(
                "WARP_DUPLEX_BLACKHOLE", "ERROR",
                "WARP подключился, но входящий трафик заблокирован (bytes_down=0)",
                "WARP connected but downlink traffic is dropped (bytes_down=0)",
                "Рукопожатие AmneziaWG и TCP к DC Telegram прошли, но входящие пакеты не доходят — типичная пост-хендшейк блокировка ТСПУ (по статической сигнатуре I1, адресу 162.159.192.1:2408 или MTU). Нажмите «Проверить и автоподобрать» или смените «Маскировку WARP (AWG 3.1)» (STUN/SIP/DNS/DTLS/QUIC); при сохранении проблемы переключите маршрут на «Сначала WARP, затем запасные».",
                "AmneziaWG handshake and inner TCP to Telegram DC succeeded, but zero downlink bytes arrived — typical post-handshake DPI drop (static I1 signature, filtered 162.159.192.1:2408, or PMTU blackhole). Tap «Check & Auto-Tune» or switch «WARP Obfuscation (AWG 3.1)» (STUN/SIP/DNS/DTLS/QUIC), or use «WARP first, then fallbacks»."
            );
        }
        if (s.contains("reason=quota_exhausted") || s.contains("do-quota-exhausted")
                || s.contains("worker_quota_exhausted")
                || (s.contains("quota_exhausted_workers=") && !s.contains("quota_exhausted_workers=0"))) {
            return new Cause(
                "WORKER_QUOTA_EXHAUSTED", "ERROR",
                "Исчерпан дневной лимит CF Worker / Durable Objects",
                "CF Worker / Durable Objects daily quota exhausted",
                "Подождите сброса лимита (00:01 UTC), переключите протокол Worker на legacy_websocket или выберите другой маршрут.",
                "Wait for quota reset (00:01 UTC), switch Worker protocol to legacy_websocket, or change route."
            );
        }
        if (s.contains("relay_error=transport_error") || s.contains("open chunk relay:")
                || s.contains("worker_connect_timeout") || s.contains("all_workers_circuit_open")
                || s.contains("worker circuit opened") || s.contains("worker chunk_relay transport cooldown")
                || s.contains("worker domain transport circuit opened")) {
            return new Cause(
                "WORKER_TRANSPORT_FAIL", "ERROR",
                "CF Worker не отвечает (таймаут / блокировка ТСПУ)",
                "CF Worker transport error (timeout / DPI block)",
                "Не удалось установить соединение с доменом Worker (возможно, ТСПУ режет workers.dev). Прокси автоматически переключится на legacy_websocket, Cloudflare или Direct WS; для стабильности привяжите к Worker свой домен.",
                "Could not reach the Worker domain (possible ISP/DPI drop). Proxy auto-fails over to legacy_websocket, Cloudflare, or Direct WS; attaching a custom domain helps."
            );
        }
        // Note: avoid bare "rst" substring because it falsely matches "first_terminator" in normal EOF bridge logs.
        if (s.contains("connection reset") || s.contains("econnreset") || s.contains("reset by peer")
                || s.contains("tcp rst") || s.contains("rst_stream") || s.contains("=rst") || s.contains("[rst]")
                || s.contains("broken pipe")) {
            return new Cause(
                "DPI_SNI_RST", "ERROR",
                "Сброс TCP/TLS по SNI (вероятно ТСПУ / DPI)",
                "TCP/TLS connection reset by peer (likely TSPU/DPI SNI block)",
                "Провайдер сбрасывает соединение по имени домена. Попробуйте свой CF Worker (chunk_relay), свой домен, «CF без TLS (порт 80)» или WARP AmneziaWG.",
                "ISP likely resets connection on TLS SNI. Try own CF Worker (chunk_relay), custom domain, port 80, or WARP AmneziaWG."
            );
        }
        if (s.contains("нет ответа за") || s.contains("no reply in")) {
            return new Cause(
                "PROBE_TIMEOUT", "ERROR",
                "Нет ответа от DC Telegram за время проверки",
                "Telegram DC probe timed out",
                "Ни один из маршрутов цепочки не успел ответить. Смотрите конкретные причины выше (WARP / Worker / DPI) и попробуйте сменить маршрут.",
                "No route in the chain answered within the probe timeout. Inspect specific WARP/Worker/DPI causes above or switch route."
            );
        }
        if (s.contains("handshake timeout") || s.contains("tls:") || s.contains("i/o timeout") || s.contains("context deadline exceeded") || s.contains("timeout")) {
            if (s.contains("warp") || s.contains("wireguard") || s.contains("awg") || s.contains("udp")) {
                return new Cause(
                    "WARP_HANDSHAKE_FAIL", "ERROR",
                    "WARP / AmneziaWG не отвечает (фильтрация UDP или устаревший endpoint)",
                    "WARP / AmneziaWG handshake timeout (UDP filtering or stale endpoint)",
                    "Оператор может блокировать UDP/WG. Пересоздайте профиль (через VPN) или переключите маршрут на CF Worker.",
                    "UDP/WireGuard may be filtered. Recreate WARP profile via VPN or switch to CF Worker."
                );
            }
            return new Cause(
                "DPI_TLS_TIMEOUT", "ERROR",
                "Тихий дроп пакетов / таймаут TLS (ТСПУ 16 КБ / SNI blackhole)",
                "Silent packet drop / TLS handshake timeout (TSPU 16KB / SNI blackhole)",
                "Характерно для ТСПУ на Cloudflare/Telegram в РФ. Включите свой CF Worker (chunk_relay), смените домен CF или попробуйте мобильную сеть / Wi-Fi.",
                "Typical TSPU silent drop on Cloudflare/Telegram in RU. Switch to own CF Worker (chunk_relay) or alternate domain/route."
            );
        }
        if (s.contains("connection refused") || s.contains("econnrefused")) {
            return new Cause(
                "CONN_REFUSED", "ERROR",
                "Отказ в подключении (порт/узел недоступен)",
                "Connection refused (local proxy stopped or target closed)",
                "Убедитесь, что WS-прокси включён; если ошибка на внешнем узле — смените маршрут.",
                "Ensure WS Proxy is running; if remote, switch route."
            );
        }
        if (s.contains("network is unreachable") || s.contains("enetunreach") || s.contains("offline") || s.contains("no network")) {
            return new Cause(
                "NO_NETWORK", "WARN",
                "Нет активного подключения к интернету",
                "No active internet connection",
                "Проверьте Wi-Fi / мобильные данные или авиарежим.",
                "Check Wi-Fi / mobile data or airplane mode."
            );
        }
        // Empty local TCP connect+close (e.g. loopback freeze-thaw check or cancelled client socket) is NOT a secret mismatch.
        if (s.contains("handshake_read_failed") || s.contains("mtproto handshake read failed: eof")) {
            return new Cause(
                "LOCAL_PROBE_EOF", "INFO",
                "Локальный сокет закрыт до рукопожатия (EOF)",
                "Local socket closed before handshake (EOF)",
                "Обычная локальная проверка порта или отмена подключения клиентом — секрет MTProto в порядке.",
                "Benign local loopback check or client-cancelled socket — MTProto secret is fine."
            );
        }
        if (s.contains("unsupported_transport") || s.contains("invalid_dc")
                || s.contains("invalid_fake_tls") || s.contains("unexpected_client_hello")
                || s.contains("fake tls client hello verification failed")
                || s.contains("other_handshake_failure")) {
            return new Cause(
                "MTPROTO_REJECT", "ERROR",
                "Отклонено MTProto-рукопожатие",
                "MTProto handshake rejected",
                "Выключите и снова включите WS-прокси, чтобы синхронизировать секрет с Telegram.",
                "Toggle WS Proxy off and on to resync the local MTProto secret."
            );
        }
        return new Cause(
            "UNKNOWN_NET_ERR", "ERROR",
            "Неопознанная сетевая ошибка прокси",
            "Unclassified proxy network error",
            "Сохраните полный отчёт и передайте разработчику / AI — в нём отмечены все параметры и хвост ядра.",
            "Save the full report and share it for deeper analysis."
        );
    }

    private static long parseLogLong(String s, String keyEquals) {
        if (s == null || keyEquals == null) return -1L;
        int idx = s.indexOf(keyEquals);
        if (idx < 0) return -1L;
        int p = idx + keyEquals.length();
        int e = p;
        while (e < s.length() && s.charAt(e) >= '0' && s.charAt(e) <= '9') {
            e++;
        }
        if (e == p) return -1L;
        try {
            return Long.parseLong(s.substring(p, e));
        } catch (Throwable ignore) {
            return -1L;
        }
    }

    /** Scans multiline core log text and returns deduplicated RF/DPI causes ordered by severity. */
    public static List<Cause> detectCausesInText(String text) {
        final LinkedHashMap<String, Cause> found = new LinkedHashMap<>();
        if (TextUtils.isEmpty(text)) return new ArrayList<>();
        final String[] lines = text.split("\n");
        for (String line : lines) {
            final String low = line.toLowerCase(Locale.ROOT);
            if (!(low.contains("err") || low.contains("fail") || low.contains("reset") || low.contains("timeout")
                    || low.contains("refused") || low.contains("403") || low.contains("522") || low.contains("524")
                    || low.contains("530") || low.contains("1101") || low.contains("1001") || low.contains("eof")
                    || low.contains("nxdomain") || low.contains("no such host") || low.contains("unreachable")
                    || low.contains("bad handshake") || low.contains("reject") || low.contains("panic"))) {
                continue;
            }
            final Cause c = classify(line);
            if (!"UNKNOWN_NET_ERR".equals(c.code) && !"LOCAL_PROBE_EOF".equals(c.code) && !found.containsKey(c.code)) {
                found.put(c.code, c);
            }
        }
        return new ArrayList<>(found.values());
    }

    /** Builds a clean, redacted, human + AI readable diagnostic report (does NOT run continuous logging). */
    public static String buildReport(boolean includeLiveCoreLog) {
        final Context ctx = ApplicationLoader.applicationContext;
        final SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
        final StringBuilder sb = new StringBuilder(4096);

        sb.append("================================================================\n");
        sb.append("iOSgram WS-Proxy On-Demand Diagnostic Report (format v2)\n");
        sb.append("NOTE: Logging is event/error/on-demand only (no continuous daemon).\n");
        sb.append("All secrets, Worker URLs, CF domains and WARP keys are REDACTED.\n");
        sb.append("================================================================\n");
        sb.append("generated_at: ").append(iso.format(new Date())).append('\n');
        sb.append("app: ").append(IosgramConfig.APP_NAME).append(" / ").append(IosgramConfig.STAGE).append('\n');
        sb.append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
          .append(" (Android ").append(Build.VERSION.RELEASE).append(", API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("network: ").append(describeNetwork(ctx)).append('\n');
        sb.append("power: ").append(describePower(ctx)).append('\n');
        sb.append('\n');

        sb.append("[PROXY_CONFIG]\n");
        sb.append("running: ").append(IosgramWsProxy.isRunning()).append('\n');
        sb.append("mode: ").append(IosgramWsProxy.mode()).append(" (").append(IosgramWsProxy.modeTitle(IosgramWsProxy.mode())).append(")\n");
        sb.append("frontend: ").append(IosgramWsProxy.mtFrontend() ? "MTProto" : "SOCKS5").append('\n');
        sb.append("port: ").append(IosgramWsProxy.port()).append('\n');
        sb.append("pool_size: ").append(IosgramWsProxy.poolSize()).append('\n');
        sb.append("worker_configured: ").append(!TextUtils.isEmpty(IosgramWsProxy.workerDomain().trim())).append('\n');
        sb.append("worker_transport: ").append(IosgramWsProxy.workerTransport()).append('\n');
        sb.append("worker_use_byedpi: ").append(IosgramWsProxy.workerUseByeDpi())
            .append(" (byedpi_port=").append(IosgramDpiBypass.activePort()).append(")\n");
        String edgeIp = IosgramWsProxy.workerEdgeIp();
        if (!TextUtils.isEmpty(edgeIp)) {
            sb.append("worker_edge_ip: ").append(edgeIp).append('\n');
        }
        sb.append("cf_custom_domains_count: ").append(TextUtils.isEmpty(IosgramWsProxy.cfDomains().trim())
            ? 0 : IosgramWsProxy.cfDomains().trim().split("[\\s,;|]+").length).append('\n');
        sb.append("cf_no_tls_port80: ").append(IosgramWsProxy.cfNoTls()).append('\n');
        sb.append("warp_profile_present: ").append(IosgramWsProxy.hasWarpProfile()).append('\n');
        if (IosgramWsProxy.hasWarpProfile()) {
            sb.append("warp_endpoint: ").append(IosgramWsProxy.currentWarpEndpoint()).append('\n');
            sb.append("warp_endpoint_mode: ").append(IosgramWsProxy.isWarpEndpointManual() ? "manual" : "auto").append('\n');
            sb.append("warp_mtu: ").append(IosgramWsProxy.warpMtu()).append('\n');
            sb.append("warp_obf_mode: ").append(IosgramWsProxy.warpObfMode()).append('\n');
            sb.append("warp_obf_active: ").append(IosgramWsProxy.warpObfActiveLabel()).append('\n');
            sb.append("warp_imported: ").append(IosgramWsProxy.prefs().getBoolean("warp_imported", false)).append('\n');
            sb.append("warp_imported_locked: ").append(IosgramWsProxy.isWarpImportedLocked()).append('\n');
            String colo = IosgramWsProxy.warpColo();
            if (!colo.isEmpty()) {
                sb.append("warp_colo: ").append(colo).append('\n');
            }
            sb.append("warp_verified: ").append(IosgramWsProxy.prefs().contains("warp_verified")
                ? String.valueOf(IosgramWsProxy.prefs().getBoolean("warp_verified", false)) : "unchecked").append('\n');
            sb.append("warp_config_valid: ").append(IosgramWsProxy.isWarpConfigValid()).append('\n');
            sb.append("warp_configure_rc: ").append(IosgramWsProxy.lastWarpConfigureRc()).append('\n');
            org.json.JSONObject wdiag = IosgramWsProxy.warpDiagJson();
            if (wdiag != null) {
                sb.append("warp_diag: ").append(wdiag.toString()).append('\n');
            }
        }
        sb.append("vpn_guard_enabled: ").append(IosgramVpnProxyGuard.enabled()).append('\n');
        sb.append("tg_proxy_turned_off: ").append(IosgramWsProxy.turnedOffInTelegram()).append('\n');
        final String loadErr = IosgramWsProxy.loadErrorText();
        if (!TextUtils.isEmpty(loadErr)) {
            sb.append("core_load_error: ").append(loadErr).append('\n');
        }
        final String st = IosgramWsProxy.stats();
        if (!TextUtils.isEmpty(st)) {
            sb.append("live_stats: ").append(st).append('\n');
        }
        final String wd = IosgramWsProxyWatchdog.statusLine();
        if (!TextUtils.isEmpty(wd)) {
            sb.append("watchdog: ").append(wd).append('\n');
        }
        sb.append('\n');

        final String coreLog = includeLiveCoreLog ? snapshotCoreLog(350)
            : (lastCoreTailOnError != null ? lastCoreTailOnError : "");

        // Aggregate classified causes from both event ring and core log
        final LinkedHashMap<String, Cause> causes = new LinkedHashMap<>();
        final List<Entry> snapshot;
        synchronized (LOCK) {
            snapshot = new ArrayList<>(RING);
        }
        for (Entry e : snapshot) {
            if ("ERR".equals(e.tag)) {
                final Cause c = classify(e.message);
                if (!causes.containsKey(c.code)) causes.put(c.code, c);
            }
        }
        for (Cause c : detectCausesInText(coreLog)) {
            if (!causes.containsKey(c.code)) causes.put(c.code, c);
        }
        if (!TextUtils.isEmpty(st) && IosgramWsProxy.hasWarpProfile()
                && (IosgramWsProxy.isWarpDownlinkStalled()
                    || (IosgramWsProxy.MODE_WARP.equals(IosgramWsProxy.mode())
                        && st.contains("bytes_down=0") && st.contains("mtproto_duplex_verified=false")))) {
            final Cause liveCause = classify(st + ";actual_backend=awg_warp");
            if (!"UNKNOWN_NET_ERR".equals(liveCause.code) && !causes.containsKey(liveCause.code)) {
                causes.put(liveCause.code, liveCause);
            }
        }
        if (isVpnActive(ctx)) {
            final Cause vpn = new Cause("VPN_ACTIVE", "INFO",
                "В момент снятия отчёта активен системный VPN",
                "System VPN transport is active",
                "При проверке WS-прокси для РФ отключите системный VPN, чтобы исключить конфликт маршрутов.",
                "Disable system VPN when isolating WS Proxy routing issues.");
            if (!causes.containsKey(vpn.code)) causes.put(vpn.code, vpn);
        }

        sb.append("[CLASSIFIED_CAUSES]\n");
        if (causes.isEmpty()) {
            sb.append("OK | NO_KNOWN_ERRORS_DETECTED | Ошибки прокси и сигнатуры DPI/ТСПУ не зафиксированы.\n");
        } else {
            for (Cause c : causes.values()) {
                sb.append("- [").append(c.code).append(" | ").append(c.severity).append("] ")
                  .append(c.titleRu).append(" / ").append(c.titleEn).append('\n');
                sb.append("  HINT_RU: ").append(c.hintRu).append('\n');
                sb.append("  HINT_EN: ").append(c.hintEn).append('\n');
            }
        }
        if (lastFailureWallMs > 0 && !TextUtils.isEmpty(lastFailureSummary)) {
            sb.append("last_failure_at: ").append(iso.format(new Date(lastFailureWallMs))).append('\n');
            sb.append("last_failure: ").append(lastFailureSummary).append('\n');
        }
        sb.append('\n');

        sb.append("[EVENT_RING count=").append(snapshot.size()).append("]\n");
        if (snapshot.isEmpty()) {
            sb.append("(empty — no errors occurred and no manual capture was run)\n");
        } else {
            for (Entry e : snapshot) {
                sb.append(iso.format(new Date(e.wallMs)))
                  .append(" [").append(e.tag).append('/').append(e.code).append("] ")
                  .append(e.message).append('\n');
            }
        }

        if (!TextUtils.isEmpty(coreLog)) {
            sb.append("\n[CORE_LOG_TAIL tag=TgWsProxy]\n");
            // Annotate error lines inline for quick human & AI scanning
            for (String line : coreLog.split("\n")) {
                final String low = line.toLowerCase(Locale.ROOT);
                if (low.contains("err") || low.contains("fail") || low.contains("reset")
                        || low.contains("timeout") || low.contains("403") || low.contains("522")
                        || low.contains("1101") || low.contains("nxdomain") || low.contains("bad handshake")) {
                    final Cause c = classify(line);
                    if (!"UNKNOWN_NET_ERR".equals(c.code) && !"LOCAL_PROBE_EOF".equals(c.code)) {
                        sb.append("[!").append(c.code).append("] ");
                    }
                }
                sb.append(line).append('\n');
            }
        }

        return IosgramWsProxy.maskSensitiveReport(sb.toString());
    }

    public static String suggestedFileName() {
        final SimpleDateFormat df = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US);
        return "iosgram-proxy-diag-" + df.format(new Date()) + ".txt";
    }

    public static boolean writeReportToUri(Context context, Uri uri, String report) {
        try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
            if (out == null) return false;
            out.write(report.getBytes(StandardCharsets.UTF_8));
            out.flush();
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    public static File writeReportToCache(Context context, String report) {
        try {
            final File dir = new File(context.getCacheDir(), "proxy_diag");
            if (!dir.exists()) dir.mkdirs();
            final File out = new File(dir, suggestedFileName());
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(report.getBytes(StandardCharsets.UTF_8));
            }
            return out;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static boolean isVpnActive(Context ctx) {
        try {
            final ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            final Network net = cm.getActiveNetwork();
            if (net == null) return false;
            final NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        } catch (Throwable ignore) {
            return false;
        }
    }

    private static String describeNetwork(Context ctx) {
        try {
            final ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return "unknown";
            final Network net = cm.getActiveNetwork();
            if (net == null) return "OFFLINE (no active network)";
            final NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            if (caps == null) return "unknown";
            final ArrayList<String> parts = new ArrayList<>();
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) parts.add("WiFi");
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) parts.add("Cellular");
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) parts.add("Ethernet");
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) parts.add("VPN_ACTIVE");
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) parts.add("validated");
            else parts.add("NOT_VALIDATED");
            return TextUtils.join(", ", parts);
        } catch (Throwable e) {
            return "error(" + e.getClass().getSimpleName() + ")";
        }
    }

    private static String describePower(Context ctx) {
        try {
            final PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (pm == null) return "unknown";
            final boolean save = pm.isPowerSaveMode();
            final boolean ignoring = pm.isIgnoringBatteryOptimizations(ctx.getPackageName());
            return "powerSave=" + save + ", batteryUnrestricted=" + ignoring
                + ", chatBlur=" + SharedConfig.chatBlurEnabled();
        } catch (Throwable ignore) {
            return "unknown";
        }
    }
}
