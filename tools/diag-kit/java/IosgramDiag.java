package org.telegram.ui.iosgram;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SNIServerName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Диагностика сети и механизмов обхода блокировок (ТСПУ, ByeDPI, ws-proxy, WARP).
 * Точка входа {@link #run(String, int, String)} пригодна для вызова из BroadcastReceiver и из приложения.
 */
public final class IosgramDiag {

    private static final String TAG = "IosgramDiag";
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private static FileOutputStream out;
    private static int done;
    private static int total;

    private IosgramDiag() {}

    /**
     * cmd: snapshot | watch | tspu | byedpi | proxy | warp.
     * Возвращает файл отчёта JSONL или null, если уже выполняется другой прогон или недоступно хранилище.
     */
    public static File run(String cmd, int seconds, String runId) {
        final String safeCmd = cmd != null ? cmd.trim() : "snapshot";
        final String safeRunId = runId != null ? runId.replaceAll("[^A-Za-z0-9_-]", "") : "run";
        final String effectiveRunId = safeRunId.isEmpty() ? "run" : safeRunId;
        if (!BUSY.compareAndSet(false, true)) {
            android.util.Log.i(TAG, "IGDIAG|BUSY|" + effectiveRunId);
            return null;
        }
        File file = null;
        try {
            final Context ctx = ApplicationLoader.applicationContext;
            final File base = ctx != null ? ctx.getExternalFilesDir(null) : null;
            if (base == null) {
                android.util.Log.e(TAG, "IGDIAG|ERR|" + effectiveRunId + "|external_files_dir_null");
                return null;
            }
            final File dir = new File(base, "iosgram_diag");
            if (!dir.exists() && !dir.mkdirs()) {
                android.util.Log.e(TAG, "IGDIAG|ERR|" + effectiveRunId + "|mkdir_failed");
                return null;
            }
            file = new File(dir, effectiveRunId + "_" + safeCmd + ".jsonl");
            out = new FileOutputStream(file, true);
            done = 0;
            total = 1;
            event("snapshot_before", snapshot());
            if ("watch".equals(safeCmd)) {
                watch(seconds);
            } else if ("tspu".equals(safeCmd)) {
                tspu();
            } else if ("byedpi".equals(safeCmd)) {
                byedpi();
            } else if ("proxy".equals(safeCmd)) {
                isolated(false);
            } else if ("warp".equals(safeCmd)) {
                isolated(true);
            } else if (!"snapshot".equals(safeCmd)) {
                event("note", obj("unknownCmd", safeCmd));
            }
            event("snapshot_after", snapshot());
        } catch (Throwable e) {
            event("fatal", obj("error", android.util.Log.getStackTraceString(e)));
        } finally {
            if (out != null) {
                try { out.close(); } catch (Throwable ignore) {}
                out = null;
            }
            BUSY.set(false);
            android.util.Log.i(TAG, "IGDIAG|END|" + effectiveRunId + "|" + (file != null ? file.getAbsolutePath() : "-"));
        }
        return file;
    }

    // ---------- вывод ----------

    private static JSONObject obj(Object... kv) {
        final JSONObject o = new JSONObject();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            try {
                o.put(String.valueOf(kv[i]), kv[i + 1] == null ? JSONObject.NULL : kv[i + 1]);
            } catch (Throwable ignore) {}
        }
        return o;
    }

    private static synchronized void event(String type, JSONObject data) {
        try {
            String line = obj("t", System.currentTimeMillis(), "up", SystemClock.elapsedRealtime(), "type", type, "data", data).toString();
            line = mask(line);
            if (out == null) {
                android.util.Log.i(TAG, "IGDIAG|FALLBACK|" + line);
                return;
            }
            out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (Throwable e) {
            android.util.Log.e(TAG, "write", e);
        }
    }

    private static String mask(String s) {
        if (s == null) return "";
        try {
            s = IosgramWsProxy.maskSensitiveReport(s);
            for (String w : IosgramWsProxy.workerDomain().split("[,;\\s]+")) {
                if (w.length() > 4) {
                    s = s.replace(w, "<worker>");
                }
            }
            s = s.replaceAll("(?i)(PrivateKey|PresharedKey|secret|token)(\\\\?\"?\\s*[=:]\\s*\\\\?\"?)[A-Za-z0-9+/=_-]{16,}", "$1$2<скрыто>");
        } catch (Throwable ignore) {}
        return s;
    }

    private static void step(String text) {
        android.util.Log.i(TAG, "IGDIAG|P|" + done + "|" + total + "|" + text);
        done++;
    }

    // ---------- рефлексия ----------

    private static Object call(Class<?> c, String name, Class<?>[] types, Object... args) throws Exception {
        final Method m = c.getDeclaredMethod(name, types);
        m.setAccessible(true);
        return m.invoke(null, args);
    }

    private static Object field(Class<?> c, String name) {
        try {
            final Field f = c.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(null);
        } catch (Throwable e) {
            return "?";
        }
    }

    private static void setProbing(boolean v) {
        try {
            final Field f = IosgramWsProxy.class.getDeclaredField("sProbing");
            f.setAccessible(true);
            f.setBoolean(null, v);
        } catch (Throwable ignore) {}
    }

    // ---------- снимок состояния ----------

    private static JSONObject privateDns() {
        final JSONObject o = new JSONObject();
        try {
            final Context ctx = ApplicationLoader.applicationContext;
            if (ctx != null) {
                final ContentResolver cr = ctx.getContentResolver();
                o.put("mode", Settings.Global.getString(cr, "private_dns_mode"));
                o.put("specifier", Settings.Global.getString(cr, "private_dns_specifier"));
            }
        } catch (Throwable e) {
            return obj("error", e.toString());
        }
        return o;
    }

    private static JSONObject network() {
        final JSONObject o = new JSONObject();
        try {
            final ConnectivityManager cm = (ConnectivityManager) ApplicationLoader.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return obj("error", "ConnectivityManager null");
            final Network active = cm.getActiveNetwork();
            o.put("active", String.valueOf(active));
            o.put("privateDns", privateDns());
            final JSONArray all = new JSONArray();
            for (Network n : cm.getAllNetworks()) {
                final NetworkCapabilities c = cm.getNetworkCapabilities(n);
                final LinkProperties l = cm.getLinkProperties(n);
                if (c == null) continue;
                all.put(obj(
                    "id", String.valueOf(n),
                    "wifi", c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
                    "mobile", c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
                    "vpn", c.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
                    "validated", c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                    "iface", l != null ? l.getInterfaceName() : null,
                    "dns", l != null ? String.valueOf(l.getDnsServers()) : null,
                    "mtu", l != null && Build.VERSION.SDK_INT >= 29 ? l.getMtu() : 0
                ));
            }
            o.put("networks", all);
        } catch (Throwable e) {
            return obj("error", e.toString());
        }
        return o;
    }

    private static String listening(int port) {
        if (port <= 0) return "нет порта";
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", port), 300);
            return "да";
        } catch (Throwable e) {
            return e.getClass().getSimpleName();
        }
    }

    public static JSONObject snapshot() {
        final JSONObject o = new JSONObject();
        try {
            final SharedPreferences main = MessagesController.getGlobalMainSettings();
            final JSONArray accounts = new JSONArray();
            for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
                if (UserConfig.getInstance(i).isClientActivated()) {
                    accounts.put(ConnectionsManager.getInstance(i).getConnectionState());
                }
            }
            o.put("pid", android.os.Process.myPid());
            o.put("screenOn", ApplicationLoader.isScreenOn);
            o.put("paused", ApplicationLoader.mainInterfacePaused);
            o.put("connStates", accounts);
            o.put("tgProxyEnabled", main.getBoolean("proxy_enabled", false));
            o.put("tgProxy", main.getString("proxy_ip", "") + ":" + main.getInt("proxy_port", 0));
            final SharedConfig.ProxyInfo cur = SharedConfig.currentProxy;
            o.put("currentProxy", cur != null && cur.settings != null ? cur.settings.getAddress() + ":" + cur.settings.getPort() : null);
            o.put("wsEnabled", IosgramWsProxy.enabled());
            o.put("wsRunning", IosgramWsProxy.isRunning());
            o.put("wsProbing", IosgramWsProxy.isProbing());
            o.put("wsMode", IosgramWsProxy.mode());
            o.put("wsListening", listening(IosgramWsProxy.port()));
            o.put("wsStats", IosgramWsProxy.stats());
            o.put("wsStatus", IosgramWsProxy.statusJson());
            o.put("warpDiag", IosgramWsProxy.hasWarpProfile() && IosgramWsProxy.isRunning() ? IosgramWsProxy.warpDiagJson() : null);
            o.put("wdScheduled", field(IosgramWsProxyWatchdog.class, "scheduled"));
            o.put("wdRestarting", field(IosgramWsProxyWatchdog.class, "restarting"));
            o.put("wdRestarts", IosgramWsProxyWatchdog.restartCount);
            o.put("wdReason", IosgramWsProxyWatchdog.lastRestartReason);
            o.put("freezerHookInstalled", field(IosgramWsProxy.class, "sFreezerWatchdogInstalled"));
            o.put("byeActive", IosgramDpiBypass.isByeDpiActive());
            o.put("byePort", IosgramDpiBypass.activePort());
            o.put("byeListening", listening(IosgramDpiBypass.activePort()));
            o.put("byeError", IosgramDpiBypass.lastError());
            o.put("network", network());
        } catch (Throwable e) {
            try { o.put("error", e.toString()); } catch (Throwable ignore) {}
        }
        return o;
    }

    private static void watch(int seconds) throws Exception {
        final int bounded = Math.max(2, seconds);
        total = Math.max(1, bounded / 2);
        final long end = SystemClock.elapsedRealtime() + bounded * 1000L;
        long prev = SystemClock.elapsedRealtime();
        while (SystemClock.elapsedRealtime() < end) {
            final long now = SystemClock.elapsedRealtime();
            if (now - prev > 6000) {
                event("freeze_gap", obj("ms", now - prev));
            }
            prev = now;
            event("watch", snapshot());
            step("наблюдение");
            Thread.sleep(2000);
        }
    }

    // ---------- проверки провайдера ----------

    private static String kind(Throwable e) {
        final String s = String.valueOf(e).toLowerCase();
        if (s.contains("timeout") || s.contains("timed out")) return "ТАЙМАУТ";
        if (s.contains("reset") || s.contains("broken pipe")) return "СБРОС";
        if (s.contains("refused")) return "ОТКАЗ";
        if (s.contains("unreachable")) return "НЕТ_МАРШРУТА";
        if (s.contains("unknownhost")) return "DNS";
        if (s.contains("certpath") || s.contains("certificate") || s.contains("alert")) return "СЕРВЕР_ОТВЕТИЛ";
        if (s.contains("eof") || s.contains("closed")) return "ОБРЫВ";
        return "ПРОЧЕЕ";
    }

    private static JSONObject tcp(String ip, int port) {
        final long t = SystemClock.elapsedRealtime();
        try (Socket s = new Socket(Proxy.NO_PROXY)) {
            s.connect(new InetSocketAddress(ip, port), 5000);
            return obj("ip", ip, "port", port, "result", "OK", "ms", SystemClock.elapsedRealtime() - t);
        } catch (Throwable e) {
            return obj("ip", ip, "port", port, "result", kind(e), "ms", SystemClock.elapsedRealtime() - t, "error", e.toString());
        }
    }

    /** sni == null: без расширения SNI. mode > 0: дробление ClientHello средствами IosgramDpiBypass. */
    private static JSONObject tls(String ip, String sni, int mode) {
        final long t = SystemClock.elapsedRealtime();
        String stage = "tcp";
        SSLSocket s = null;
        try (Socket raw = new Socket(Proxy.NO_PROXY)) {
            raw.connect(new InetSocketAddress(ip, 443), 5000);
            raw.setSoTimeout(6000);
            stage = "tls";
            SSLSocketFactory f = (SSLSocketFactory) SSLSocketFactory.getDefault();
            if (mode > 0) {
                final Class<?> c = Class.forName("org.telegram.ui.iosgram.IosgramDpiBypass$BypassSSLSocketFactory");
                final Constructor<?> k = c.getDeclaredConstructor(int.class, int.class);
                k.setAccessible(true);
                f = (SSLSocketFactory) k.newInstance(mode, 5000);
            }
            s = (SSLSocket) f.createSocket(raw, sni != null ? sni : ip, 443, true);
            if (mode == 0) {
                final SSLParameters p = s.getSSLParameters();
                p.setServerNames(sni == null
                    ? Collections.<SNIServerName>emptyList()
                    : Collections.<SNIServerName>singletonList(new SNIHostName(sni)));
                s.setSSLParameters(p);
            }
            s.startHandshake();
            return obj("ip", ip, "sni", sni, "split", mode, "result", "OK", "ms", SystemClock.elapsedRealtime() - t);
        } catch (Throwable e) {
            return obj("ip", ip, "sni", sni, "split", mode, "result", kind(e), "stage", stage, "ms", SystemClock.elapsedRealtime() - t, "error", e.toString());
        } finally {
            if (s != null) {
                try { s.close(); } catch (Throwable ignore) {}
            }
        }
    }

    private static boolean answered(JSONObject o) {
        final String r = o.optString("result");
        return r.equals("OK") || r.equals("СЕРВЕР_ОТВЕТИЛ");
    }

    private static JSONObject download(String url) {
        final long t = SystemClock.elapsedRealtime();
        int got = 0;
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection(Proxy.NO_PROXY);
            c.setConnectTimeout(6000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Accept-Encoding", "identity");
            c.setRequestProperty("Connection", "close");
            try (InputStream in = c.getInputStream()) {
                final byte[] b = new byte[1024];
                int n;
                while (got < 200000 && SystemClock.elapsedRealtime() - t < 25000 && (n = in.read(b)) > 0) {
                    got += n;
                }
            }
            return obj("url", url, "result", "OK", "bytes", got, "ms", SystemClock.elapsedRealtime() - t);
        } catch (Throwable e) {
            return obj(
                "url", url,
                "result", kind(e),
                "bytes", got,
                "ms", SystemClock.elapsedRealtime() - t,
                "freeze16k", got >= 10000 && got <= 30000,
                "error", e.toString()
            );
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static JSONObject udp(String name, String host, int port, byte[] payload) {
        final long t = SystemClock.elapsedRealtime();
        try (DatagramSocket s = new DatagramSocket()) {
            s.setSoTimeout(2500);
            final DatagramPacket p = new DatagramPacket(payload, payload.length, InetAddress.getByName(host), port);
            for (int i = 1; i <= 3; i++) {
                s.send(p);
                try {
                    final DatagramPacket r = new DatagramPacket(new byte[2048], 2048);
                    s.receive(r);
                    return obj("test", name, "host", host, "port", port, "result", "OK", "try", i, "len", r.getLength(), "ms", SystemClock.elapsedRealtime() - t);
                } catch (SocketTimeoutException ignore) {}
            }
            return obj("test", name, "host", host, "port", port, "result", "ТАЙМАУТ");
        } catch (Throwable e) {
            return obj("test", name, "host", host, "port", port, "result", kind(e), "error", e.toString());
        }
    }

    private static void tspu() {
        final String[] hosts = {"www.youtube.com", "www.instagram.com", "x.com", "soundcloud.com", "discord.com", "api.cloudflareclient.com", "web.telegram.org", "ya.ru"};
        final String[] dcs = {"149.154.175.53", "149.154.167.51", "149.154.167.91", "149.154.175.100", "91.108.56.130"};
        final int[] ports = {443, 80, 5222};
        total = hosts.length + dcs.length + 4;
        event("note", obj("vpnOrNetwork", network()));
        for (String h : hosts) {
            step("сайт " + h);
            String sys = null;
            String doh = null;
            String sysError = null;
            try {
                sys = InetAddress.getByName(h).getHostAddress();
            } catch (Throwable e) {
                sysError = e.toString();
            }
            try {
                final InetAddress[] a = (InetAddress[]) call(IosgramDpiBypass.class, "queryDoh", new Class<?>[]{String.class, int.class}, h, 3500);
                if (a != null && a.length > 0) doh = a[0].getHostAddress();
            } catch (Throwable ignore) {}
            event("dns", obj("host", h, "system", sys, "doh", doh, "systemError", sysError));
            final String ip = doh != null ? doh : sys;
            if (ip == null) continue;
            final JSONObject real = tls(ip, h, 0);
            final JSONObject neutral = tls(ip, "example.com", 0);
            final JSONObject none = tls(ip, null, 0);
            final JSONArray split = new JSONArray();
            String works = "";
            for (int mode : new int[]{IosgramDpiBypass.MODE_RECORD_SPLIT, IosgramDpiBypass.MODE_TCP_SPLIT, IosgramDpiBypass.MODE_OOB_SPLIT}) {
                final JSONObject r = tls(ip, h, mode);
                split.put(r);
                if (answered(r)) works += " " + IosgramDpiBypass.modeLabel(mode) + ";";
            }
            final String verdict;
            if (answered(real)) {
                verdict = "TLS проходит напрямую";
            } else if (answered(neutral) || answered(none)) {
                verdict = "похоже на фильтр по SNI";
            } else if ("tcp".equals(real.optString("stage"))) {
                verdict = "не устанавливается TCP: похоже на блок по адресу или порту";
            } else {
                verdict = "TLS не проходит с любым SNI: адрес, отпечаток или сам сервер";
            }
            event("sni", obj("host", h, "verdict", verdict, "splitHelps", works, "real", real, "neutral", neutral, "noSni", none, "split", split));
        }
        for (String ip : dcs) {
            step("сервер Telegram " + ip);
            for (int p : ports) event("telegram_tcp", tcp(ip, p));
        }
        step("обрыв после 16 КБ");
        for (String u : new String[]{"https://speed.cloudflare.com/__down?bytes=200000", "https://proof.ovh.net/files/1Mb.dat", "https://speed.hetzner.de/100MB.bin"}) {
            event("volume", download(u));
        }
        step("UDP: обычный");
        final SecureRandom rnd = new SecureRandom();
        final byte[] stun = new byte[20];
        rnd.nextBytes(stun);
        System.arraycopy(new byte[]{0, 1, 0, 0, 0x21, 0x12, (byte) 0xA4, 0x42}, 0, stun, 0, 8);
        event("udp", udp("stun", "stun.cloudflare.com", 3478, stun));
        event("udp", udp("stun", "stun.l.google.com", 19302, stun));
        final byte[] dns = {0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0, 2, 'y', 'a', 2, 'r', 'u', 0, 0, 1, 0, 1};
        event("udp", udp("dns", "1.1.1.1", 53, dns));
        event("udp", udp("dns", "77.88.8.8", 53, dns));
        step("UDP: QUIC");
        final byte[] quic = new byte[1200];
        System.arraycopy(new byte[]{(byte) 0xC0, 0x1a, 0x2a, 0x3a, 0x4a, 8, 1, 2, 3, 4, 5, 6, 7, 8, 0}, 0, quic, 0, 15);
        event("udp", udp("quic_version", "1.1.1.1", 443, quic));
        event("udp", udp("quic_version", "www.google.com", 443, quic));
        step("готово");
    }

    // ---------- ByeDPI ----------

    private static void byedpi() {
        final String[] urls = {"https://www.youtube.com/generate_204", "https://i.ytimg.com/generate_204", "https://soundcloud.com/", "https://www.instagram.com/", "https://x.com/"};
        final IosgramDpiBypass.Preset[] presets = IosgramDpiBypass.presets();
        final List<String[]> list = new ArrayList<>();
        for (IosgramDpiBypass.Preset p : presets) {
            list.add(new String[]{p.id, p.args});
        }
        if (IosgramConfig.byeDpiUseCustomArgs()) {
            list.add(new String[]{"custom", IosgramConfig.byeDpiCustomArgs()});
        }
        total = list.size() + 1;
        event("note", obj("engine", IosgramDpiBypass.engineVersion()));
        step("контроль без обхода");
        for (String u : urls) {
            event("direct", probe(IosgramDpiBypass.probeDirectUrl(u, 4000)));
        }
        IosgramDpiBypass.setProbeMode(true);
        try {
            for (String[] p : list) {
                step("ByeDPI: " + p[0]);
                final int port = IosgramDpiBypass.startByeDpiWithStrategy(p[1], IosgramConfig.byeDpiIpv4Only());
                if (port <= 0) {
                    event("byedpi", obj("preset", p[0], "args", p[1], "started", false, "error", IosgramDpiBypass.lastError()));
                    continue;
                }
                final JSONArray res = new JSONArray();
                int ok = 0;
                for (String u : urls) {
                    final JSONObject r = probe(IosgramDpiBypass.probeUrlViaPort(u, port, 2500, 2));
                    if (r.optBoolean("ok")) ok++;
                    res.put(r);
                }
                event("byedpi", obj(
                    "preset", p[0],
                    "args", p[1],
                    "started", true,
                    "ok", ok,
                    "of", urls.length,
                    "aliveAfter", IosgramDpiBypass.isByeDpiActive(),
                    "results", res
                ));
            }
        } finally {
            IosgramDpiBypass.stopByeDpi();
            IosgramDpiBypass.setProbeMode(false);
            IosgramDpiBypass.restartByeDpi();
        }
    }

    private static JSONObject probe(IosgramDpiBypass.ProbeResult r) {
        return obj("host", r.host, "ok", r.ok, "code", r.code(), "stage", r.stage, "ms", r.elapsedMs, "error", r.error);
    }

    // ---------- прокси и WARP ----------

    private interface Op {
        void go(IosgramWsProxy.Callback cb);
    }

    private static String await(int seconds, Op op) throws Exception {
        final CountDownLatch latch = new CountDownLatch(1);
        final String[] res = {"нет ответа за " + seconds + " с (очередь занята?)"};
        final long t = SystemClock.elapsedRealtime();
        AndroidUtilities.runOnUIThread(() -> op.go((ok, err) -> {
            res[0] = ok ? "OK" : String.valueOf(err);
            latch.countDown();
        }));
        latch.await(seconds, TimeUnit.SECONDS);
        return res[0] + " (" + (SystemClock.elapsedRealtime() - t) + " мс)";
    }

    private static void trial(String name) throws Exception {
        final String start = await(90, cb -> IosgramWsProxy.start(cb));
        AndroidUtilities.runOnUIThread(IosgramWsProxyWatchdog::stop);
        Thread.sleep(1500);
        final JSONObject r = obj("name", name, "start", start, "running", IosgramWsProxy.isRunning());
        if (IosgramWsProxy.isRunning() && IosgramWsProxy.mtFrontend()) {
            for (int dc : new int[]{2, 4}) {
                try {
                    r.put("dc" + dc, call(IosgramWsProxy.class, "probeDc", new Class<?>[]{int.class, String.class, int.class},
                        IosgramWsProxy.port(), IosgramWsProxy.mtSecret(), dc));
                } catch (Throwable e) {
                    r.put("dc" + dc, "err: " + e);
                }
            }
        }
        r.put("state", snapshot());
        r.put("coreLog", IosgramWsProxyLog.snapshotCoreLog(120));
        event("proxy", r);
        event("stop", obj("name", name, "result", await(60, cb -> IosgramWsProxy.stop(cb))));
    }

    @SuppressWarnings("unchecked")
    private static void restorePrefs(SharedPreferences prefs, Map<String, ?> saved) {
        final SharedPreferences.Editor e = prefs.edit().clear();
        for (Map.Entry<String, ?> x : saved.entrySet()) {
            final Object v = x.getValue();
            if (v instanceof String) e.putString(x.getKey(), (String) v);
            else if (v instanceof Boolean) e.putBoolean(x.getKey(), (Boolean) v);
            else if (v instanceof Integer) e.putInt(x.getKey(), (Integer) v);
            else if (v instanceof Long) e.putLong(x.getKey(), (Long) v);
            else if (v instanceof Float) e.putFloat(x.getKey(), (Float) v);
            else if (v instanceof Set) e.putStringSet(x.getKey(), (Set<String>) v);
        }
        e.commit();
    }

    private static byte[] read(File f) throws Exception {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            final byte[] b = new byte[(int) r.length()];
            r.readFully(b);
            return b;
        }
    }

    private static void write(File f, byte[] b) throws Exception {
        try (FileOutputStream o = new FileOutputStream(f)) {
            o.write(b);
        }
    }

    /** Меняет настройки только на время проверки и возвращает всё как было. */
    private static void isolated(boolean warp) throws Exception {
        if (!IosgramWsProxy.ensureLoaded()) {
            event("fatal", obj("error", IosgramWsProxy.loadErrorText()));
            return;
        }
        final SharedPreferences ws = IosgramWsProxy.prefs();
        final SharedPreferences main = MessagesController.getGlobalMainSettings();
        final Map<String, Object> savedWs = new HashMap<>(ws.getAll());
        final int savedDpiMode = IosgramConfig.musicDpiBypassMode();
        final boolean wasEnabled = IosgramWsProxy.enabled();
        final boolean stdEnabled = main.getBoolean("proxy_enabled", false);
        final SharedConfig.ProxyInfo stdProxy = SharedConfig.currentProxy;
        final File conf = IosgramWsProxy.warpConfigFile();
        final File bak = new File(conf.getPath() + ".diagbak");
        final byte[] savedConf = conf.exists() ? read(conf) : null;
        if (savedConf != null) {
            write(bak, savedConf);
        }
        setProbing(true);
        try {
            event("stop", obj("name", "initial", "result", await(60, cb -> IosgramWsProxy.stop(cb))));
            if (!warp) {
                final boolean hasWorker = !IosgramWsProxy.workerDomain().trim().isEmpty();
                final String[] transports = hasWorker ? new String[]{"chunk_relay", "legacy_websocket"} : new String[]{null};
                final List<String[]> cases = new ArrayList<>();
                for (String mode : IosgramWsProxy.MODES) {
                    for (String tr : transports) {
                        if (tr != null && !mode.startsWith("worker") && !"chunk_relay".equals(tr)) {
                            continue;
                        }
                        cases.add(new String[]{mode, tr});
                    }
                }
                total = cases.size() + (hasWorker ? 3 : 0);
                for (String[] c : cases) {
                    final String mode = c[0];
                    final String tr = c[1];
                    final String name = mode + (tr != null ? " / " + tr : "");
                    step("прокси: " + name);
                    final SharedPreferences.Editor e = ws.edit().putString("mode", mode);
                    if (tr != null) e.putString("worker_transport", tr);
                    e.commit();
                    trial(name);
                    setProbing(true);
                }
                if (hasWorker) {
                    for (boolean use : new boolean[]{true, false}) {
                        ws.edit().putString("mode", "worker_only").putBoolean("worker_use_byedpi", use).commit();
                        step("конфликт: worker, ByeDPI=" + use);
                        trial("worker_only byedpi=" + use);
                        setProbing(true);
                    }
                    ws.edit().putString("mode", "worker_only").putBoolean("worker_use_byedpi", true).commit();
                    step("конфликт: перезапуск ByeDPI под работающим прокси");
                    final int dpiModeBefore = IosgramConfig.musicDpiBypassMode();
                    if (dpiModeBefore != IosgramDpiBypass.MODE_AUTO) {
                        IosgramConfig.setMusicDpiBypassMode(IosgramDpiBypass.MODE_AUTO);
                    }
                    final String started = await(90, cb -> IosgramWsProxy.start(cb));
                    AndroidUtilities.runOnUIThread(IosgramWsProxyWatchdog::stop);
                    Thread.sleep(1000);
                    final Class<?>[] sig = {int.class, String.class, int.class};
                    Object before = null;
                    Object after = null;
                    int newPort = 0;
                    if (IosgramWsProxy.isRunning() && IosgramWsProxy.mtFrontend()) {
                        before = call(IosgramWsProxy.class, "probeDc", sig, IosgramWsProxy.port(), IosgramWsProxy.mtSecret(), 2);
                        newPort = IosgramDpiBypass.restartByeDpi();
                        Thread.sleep(500);
                        after = call(IosgramWsProxy.class, "probeDc", sig, IosgramWsProxy.port(), IosgramWsProxy.mtSecret(), 2);
                    }
                    event("conflict", obj("dpiModeBefore", dpiModeBefore, "start", started, "running", IosgramWsProxy.isRunning(), "before", before, "byePort", newPort, "after", after));
                    event("stop", obj("name", "conflict", "result", await(60, cb -> IosgramWsProxy.stop(cb))));
                    if (dpiModeBefore != IosgramDpiBypass.MODE_AUTO) {
                        IosgramConfig.setMusicDpiBypassMode(dpiModeBefore);
                    }
                } else {
                    event("note", obj("conflict", "worker не настроен, связка прокси+ByeDPI не проверялась"));
                }
            } else {
                warpTests(conf);
            }
        } finally {
            await(60, cb -> IosgramWsProxy.stop(cb));
            if (savedConf != null) {
                write(conf, savedConf);
            }
            if (bak.exists()) {
                bak.delete();
            }
            restorePrefs(ws, savedWs);
            if (IosgramConfig.musicDpiBypassMode() != savedDpiMode) {
                IosgramConfig.setMusicDpiBypassMode(savedDpiMode);
            }
            setProbing(false);
            if (wasEnabled) {
                event("restore", obj("result", await(90, cb -> IosgramWsProxy.start(cb))));
            } else {
                ws.edit().putBoolean("enabled", false).commit();
                if (stdEnabled && stdProxy != null) {
                    main.edit().putBoolean("proxy_enabled", true).commit();
                    SharedConfig.currentProxy = stdProxy;
                    ConnectionsManager.setProxySettings(true, stdProxy.settings);
                }
            }
        }
    }

    private static void warpTests(File conf) throws Exception {
        if (!IosgramWsProxy.hasWarpProfile() || !conf.exists()) {
            event("fatal", obj("error", "нет профиля WARP: создай его в настройках прокси и повтори"));
            return;
        }
        final String base = new String(read(conf), StandardCharsets.UTF_8);
        final List<String> eps = IosgramWsProxy.builtInWarpEndpoints();
        final int stride = Math.max(1, eps.size() / 30);
        final int epCount = eps.isEmpty() ? 0 : (eps.size() + stride - 1) / stride;
        total = IosgramWsProxy.WARP_OBF_MODES.length + epCount;
        IosgramWsProxy.prefs().edit().putString("mode", IosgramWsProxy.MODE_WARP).putString("frontend", "mtproto").commit();
        for (String obf : IosgramWsProxy.WARP_OBF_MODES) {
            step("WARP маскировка: " + obf);
            final String applied = await(30, cb -> IosgramWsProxy.setWarpObfMode(obf, cb));
            event("warp_obf", obj("mode", obf, "applied", applied));
            trial("warp / " + obf);
            setProbing(true);
        }
        final File tmp = new File(conf.getParentFile(), "iosgram_warp.diag.conf");
        try {
            for (int i = 0; i < eps.size(); i += stride) {
                final String ep = eps.get(i);
                step("WARP адрес: " + ep);
                final String patched = (String) call(IosgramWsProxy.class, "replaceEndpoint", new Class<?>[]{String.class, String.class}, base, ep);
                write(tmp, patched.getBytes(StandardCharsets.UTF_8));
                final long t = SystemClock.elapsedRealtime();
                final Object raw = call(IosgramWsProxy.class, "nativeProbeWarp", new Class<?>[]{String.class, String.class, long.class},
                    tmp.getAbsolutePath(), "149.154.167.51:443", 6000L);
                event("warp_endpoint", obj("endpoint", ep, "ms", SystemClock.elapsedRealtime() - t, "core", String.valueOf(raw)));
                try {
                    call(IosgramWsProxy.class, "nativeResetWarp", new Class<?>[0]);
                } catch (Throwable ignore) {}
            }
        } finally {
            tmp.delete();
        }
    }
}
