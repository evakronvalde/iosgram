package org.telegram.ui.iosgram;

import android.content.SharedPreferences;
import android.text.TextUtils;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Authenticator;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC$TL_error;
import org.telegram.tgnet.TLRPC$TL_inputPhotoFileLocation;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramHttp {
    private static volatile boolean authInstalled;

    private IosgramHttp() {
    }

    private static synchronized void ensureSocksAuthenticator() {
        monitor-enter(IosgramHttp.class);
    L15:
        th = move-exception;
        throw th;
    L5:
        if (authInstalled == false) goto L9;
        monitor-exit(IosgramHttp.class);
        return;
    L9:
        authInstalled = true;     // Catch: Throwable -> L15
        Authenticator.setDefault(new AnonymousClass1());     // Catch: Throwable -> L17
    L11:
        monitor-exit(IosgramHttp.class);
    }

    public static HttpURLConnection open(String r5, int r6, int r7) throws IOException {
        URL r0 = new URL(r5);
        SharedPreferences r8 = MessagesController.getGlobalMainSettings();
        if (r8 == null) goto L33;
        if (r8.getBoolean("proxy_enabled", false) == false) goto L33;
        if (TextUtils.isEmpty(r8.getString("proxy_secret", "")) == false) goto L9;
        String r1 = r8.getString("proxy_ip", "");
        int r2 = r8.getInt("proxy_port", 1080);
        if (TextUtils.isEmpty(r1) == true) goto L31;
        if (r2 <= 0) goto L31;
        if (r2 > 65535) goto L31;
        if (TextUtils.isEmpty(r8.getString("proxy_user", "")) == true) goto L28;
        ensureSocksAuthenticator();
    L28:
        HttpURLConnection r9 = (HttpURLConnection) r0.openConnection(new Proxy(Proxy.Type.SOCKS, InetSocketAddress.createUnresolved(r1, r2)));
        r9.setConnectTimeout(r6);
        r9.setReadTimeout(r7);
        return r9;
    L31:
        throw new IOException("Invalid active SOCKS5 proxy configuration (MUS-05)");
    L9:
        if (IosgramWsProxy.isRunning() == false) goto L15;
        if (IosgramWsProxy.mtFrontend() == true) goto L15;
        HttpURLConnection r10 = (HttpURLConnection) r0.openConnection(new Proxy(Proxy.Type.SOCKS, new InetSocketAddress("127.0.0.1", IosgramWsProxy.port())));
        r10.setConnectTimeout(r6);
        r10.setReadTimeout(r7);
        return r10;
    L15:
        if (IosgramConfig.strictNoDirectHttpUnderMtproto() == true) goto L19;
        HttpURLConnection r11 = (HttpURLConnection) r0.openConnection();
        r11.setRequestProperty("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1");
        r11.setConnectTimeout(r6);
        r11.setReadTimeout(r7);
        return r11;
    L19:
        throw new IOException("Blocked external HTTP request while MTProto-only proxy is active (strict mode)");
    L33:
        if (IosgramWsProxy.isRunning() == true) goto L35;
    L38:
        HttpURLConnection r12 = (HttpURLConnection) r0.openConnection();
        r12.setConnectTimeout(r6);
        r12.setReadTimeout(r7);
        return r12;
    L35:
        if (IosgramWsProxy.mtFrontend() == true) goto L38;
        HttpURLConnection r13 = (HttpURLConnection) r0.openConnection(new Proxy(Proxy.Type.SOCKS, new InetSocketAddress("127.0.0.1", IosgramWsProxy.port())));
        r13.setConnectTimeout(r6);
        r13.setReadTimeout(r7);
        return r13;
    }

    public static String getString(String r4, int r5, int r6) throws IOException {
        HttpURLConnection r0 = null;
        HttpURLConnection r7 = open(r4, r5, r5);     // Catch: Throwable -> L31
        r7.setRequestProperty("User-Agent", "iOSgram/32d (Android)");     // Catch: Throwable -> L29
        r7.setRequestProperty("Accept", "application/json");     // Catch: Throwable -> L29
        if (r7.getResponseCode() == 200) goto L10;
        if (r7 == null) goto L9;
        r7.disconnect();
    L9:
        return null;
    L10:
        InputStream r8 = r7.getInputStream();     // Catch: Throwable -> L29
        ByteArrayOutputStream r1 = new ByteArrayOutputStream();     // Catch: Throwable -> L22
        byte[] r2 = new byte[8192];     // Catch: Throwable -> L22
    L12:
        int r3 = r8.read(r2);     // Catch: Throwable -> L22
        if (r3 <= 0) goto L16;
        r1.write(r2, 0, r3);     // Catch: Throwable -> L22
        if (r1.size() < r6) goto L12;
    L16:
        String r9 = r1.toString("UTF-8");     // Catch: Throwable -> L22
        if (r8 == null) goto L19;
        r8.close();     // Catch: Throwable -> L29
    L19:
        if (r7 == null) goto L21;
        r7.disconnect();
    L21:
        return r9;
    L22:
        th = move-exception;
        if (r8 != null) goto L35;
    L28:
        throw th;     // Catch: Throwable -> L29
    L35:
        r8.close();     // Catch: Throwable -> L26
    L26:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L29
    L29:
        th = th;
        r0 = r7;
    L32:
        if (r0 == null) goto L34;
        r0.disconnect();
    L34:
        throw th;
    L31:
        th = th;
        goto L32
    }

    /* JADX WARN: Type inference failed for: r5v4, types: [org.telegram.tgnet.TLRPC$InputFileLocation, org.telegram.tgnet.TLRPC$TL_inputPhotoFileLocation] */
    public static boolean downloadImageViaMtproto(int r22, String r23, File r24) {
        boolean r2 = false;
        if (TextUtils.isEmpty(r23) == true) goto L74;
        if (r24 == null) goto L74;
        final CountDownLatch r1 = new CountDownLatch(1);     // Catch: Throwable -> L71
        final TLRPC.Photo[] r4 = new TLRPC.Photo[1];     // Catch: Throwable -> L71
        TLRPC.TL_messages_getWebPage r5 = new TLRPC.TL_messages_getWebPage();     // Catch: Throwable -> L71
        r5.url = r23;     // Catch: Throwable -> L71
        r5.hash = 0;     // Catch: Throwable -> L71
        ConnectionsManager.getInstance(r22).sendRequest(r5, new IosgramHttp$$ExternalSyntheticLambda0(r4, r1));     // Catch: Throwable -> L71
        if (r1.await(10, TimeUnit.SECONDS) == false) goto L70;
        TLRPC.Photo r3 = r4[0];     // Catch: Throwable -> L71
        if (r3 == null) goto L70;
        TLRPC.PhotoSize r6 = FileLoader.getClosestPhotoSizeWithSize(r3.sizes, 800);     // Catch: Throwable -> L71
        if (r6 != null) goto L13;
        return false;
    L13:
        if (r6.bytes != null) goto L15;
    L30:
        ?? r7 = new TLRPC$TL_inputPhotoFileLocation();     // Catch: Throwable -> L71
        ((TLRPC$TL_inputPhotoFileLocation) r7).id = r3.id;     // Catch: Throwable -> L71
        ((TLRPC$TL_inputPhotoFileLocation) r7).access_hash = r3.access_hash;     // Catch: Throwable -> L71
        if (r3.file_reference == null) goto L33;
        byte[] r8 = r3.file_reference;     // Catch: Throwable -> L71
    L34:
        ((TLRPC$TL_inputPhotoFileLocation) r7).file_reference = r8;     // Catch: Throwable -> L71
        ((TLRPC$TL_inputPhotoFileLocation) r7).thumb_size = r6.type;     // Catch: Throwable -> L71
        ByteArrayOutputStream r9 = new ByteArrayOutputStream();     // Catch: Throwable -> L71
        int r10 = 0;
        int r11 = 0;
    L36:
        if (r10 >= 32) goto L52;
        final CountDownLatch r12 = new CountDownLatch(1);     // Catch: Throwable -> L71
        final byte[][] r13 = new byte[1][];     // Catch: Throwable -> L71
        TLRPC.TL_upload_getFile r14 = new TLRPC.TL_upload_getFile();     // Catch: Throwable -> L71
        r14.location = r7;     // Catch: Throwable -> L71
        r14.offset = r11;     // Catch: Throwable -> L71
        r14.limit = 32768;     // Catch: Throwable -> L71
        ConnectionsManager r15 = ConnectionsManager.getInstance(r22);     // Catch: Throwable -> L71
        RequestDelegate r16 = new IosgramHttp$$ExternalSyntheticLambda1(r13, r12);     // Catch: Throwable -> L71
        boolean r21 = r2;
        if (r3.dc_id == 0) goto L42;
        int r17 = r3.dc_id;     // Catch: Throwable -> L75
    L43:
        r15.sendRequest(r14, r16, null, null, 0, r17, 2, true);     // Catch: Throwable -> L75
        if (r12.await(8, TimeUnit.SECONDS) == false) goto L54;
        byte[] r18 = r13[r21 ? 1 : 0];     // Catch: Throwable -> L75
        if (r18 == null) goto L54;
        if (r18.length == 0) goto L54;
        r9.write(r18);     // Catch: Throwable -> L75
        byte[] r19 = r13[r21 ? 1 : 0];     // Catch: Throwable -> L75
        r11 = r11 + r19.length;     // Catch: Throwable -> L75
        if (r19.length < 32768) goto L54;
        r10 = r10 + 1;     // Catch: Throwable -> L75
        r2 = r21 ? 1 : 0;
    L54:
        if (r9.size() <= 0) goto L93;
        FileOutputStream r20 = new FileOutputStream(r24);     // Catch: Throwable -> L75
        r20.write(r9.toByteArray());     // Catch: Throwable -> L62
        r20.close();     // Catch: Throwable -> L75
        if (r24.length() <= 0) goto L61;
        return true;
    L61:
        return r21;
    L62:
        th = move-exception;
        r20.close();     // Catch: Throwable -> L66
        goto L94
    L92:
        throw th;     // Catch: Throwable -> L75
    L66:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L75
        throw th;     // Catch: Throwable -> L75
    L93:
        return r21;
    L42:
        r17 = Integer.MAX_VALUE;
    L94:
        return r21;
    L52:
        r21 = r2;
        goto L54
    L33:
        r8 = new byte[0];     // Catch: Throwable -> L71
        goto L34
    L15:
        if (r6.bytes.length <= 0) goto L30;
        FileOutputStream r25 = new FileOutputStream(r24);     // Catch: Throwable -> L71
        r25.write(r6.bytes);     // Catch: Throwable -> L23
        r25.close();     // Catch: Throwable -> L71
        if (r24.length() <= 0) goto L22;
        return true;
    L22:
        return false;
    L23:
        th = move-exception;
        r25.close();     // Catch: Throwable -> L27
        goto L72
    L91:
        throw th;     // Catch: Throwable -> L71
    L27:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L71
        throw th;     // Catch: Throwable -> L71
    L70:
        return false;
    L72:
        return false;
    L74:
        return false;
    }

    static /* synthetic */ void lambda$downloadImageViaMtproto$0(TLRPC.Photo[] r1, CountDownLatch r2, TLObject r3, TLRPC$TL_error r4) {
        if ((r3 instanceof TLRPC.TL_messages_webPage) == false) goto L10;
        TLRPC.WebPage r5 = ((TLRPC.TL_messages_webPage) r3).webpage;
        if (r5 != null) goto L7;
    L14:
        r2.countDown();
        return;
    L7:
        if (r5.photo == null) goto L14;
        r1[0] = r5.photo;
        goto L14
    L10:
        if ((r3 instanceof TLRPC.WebPage) == false) goto L14;
        TLRPC.WebPage r6 = (TLRPC.WebPage) r3;
        if (r6.photo == null) goto L14;
        r1[0] = r6.photo;
        goto L14
    }

    static /* synthetic */ void lambda$downloadImageViaMtproto$1(byte[][] r1, CountDownLatch r2, TLObject r3, TLRPC$TL_error r4) {
        if ((r3 instanceof TLRPC.TL_upload_file) == false) goto L7;
        TLRPC.TL_upload_file r5 = (TLRPC.TL_upload_file) r3;
        if (r5.bytes == null) goto L7;
        r5.bytes.position(0);
        r1[0] = r5.bytes.readData(r5.bytes.limit(), false);
    L7:
        r2.countDown();
    }
}
