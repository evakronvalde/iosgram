package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Build;
import android.os.Looper;
import android.util.LruCache;
import android.widget.Toast;
import androidx.exifinterface.media.ExifInterface;
import j$.util.DesugarCollections;
import j$.util.concurrent.ConcurrentHashMap;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.PhotoViewer$$ExternalSyntheticApiModelOutline0;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramLocalPremium {
    public static final int REQUEST_PICK_HEADER = 20769;
    public static final long SERVER_FREE_MAX_UPLOAD_BYTES = 2097152000;
    private static final ConcurrentHashMap<Long, Integer> avgColorCache = null;
    private static Boolean enabledCache;
    private static final LruCache<Long, Bitmap> headerCache = null;
    private static final Set<Long> headerLoading = null;
    private static final Runnable lookApply = null;

    public static /* synthetic */ void $r8$lambda$8YUgzmhQ6Yy0Iz92VTlLfdBKyeE() {
        notifyChanged();
    }

    private static String statusKey(long r2) {
        return "local_emoji_status_" + r2;
    }

    public static boolean storeLocalStatus(long r5, TLRPC.EmojiStatus r7, TLRPC.User r8) {
        int r1 = 0;
        if (enabled() == false) goto L16;
        if (r8 != null) goto L6;
    L7:
        SharedPreferences.Editor r9 = prefs().edit();
        if ((r7 instanceof TLRPC.TL_emojiStatus) == false) goto L13;
        TLRPC.TL_emojiStatus r10 = (TLRPC.TL_emojiStatus) r7;
        String r6 = statusKey(r5);
        StringBuilder r11 = new StringBuilder();
        r11.append(r10.document_id);
        r11.append(":");
        if ((r10.flags & 1) == 0) goto L12;
        r1 = r10.until;
    L12:
        r11.append(r1);
        r9.putString(r6, r11.toString());
    L14:
        r9.apply();
        return true;
    L13:
        r9.remove(statusKey(r5));
        goto L14
    L6:
        if (r8.premium == false) goto L7;
    L16:
        return false;
    }

    public static void applyLocalStatus(TLRPC.User r6, long r7) {
        if (r6 != null) goto L4;
        return;
    L4:
        if (r6.id == r7) goto L6;
        return;
    L6:
        if (r6.premium == false) goto L8;
        return;
    L8:
        if (enabled() == false) goto L30;
        String r8 = prefs().getString(statusKey(r6.id), null);     // Catch: Throwable -> L24
        if (r8 == null) goto L31;
        int r9 = r8.indexOf(58);     // Catch: Throwable -> L24
        long r0 = Long.parseLong(r8.substring(0, r9));     // Catch: Throwable -> L24
        int r10 = Integer.parseInt(r8.substring(r9 + 1));     // Catch: Throwable -> L24
        if (r10 == 0) goto L16;
        if (r10 > ((int) (System.currentTimeMillis() / 1000))) goto L16;
        return;
    L16:
        if ((r6.emoji_status instanceof TLRPC.TL_emojiStatus) == true) goto L18;
    L19:
        TLRPC.TL_emojiStatus r11 = new TLRPC.TL_emojiStatus();     // Catch: Throwable -> L24
        r11.document_id = r0;     // Catch: Throwable -> L24
        if (r10 == 0) goto L22;
        r11.flags |= 1;     // Catch: Throwable -> L24
        r11.until = r10;     // Catch: Throwable -> L24
    L22:
        r6.emoji_status = r11;     // Catch: Throwable -> L24
        r6.flags |= 1073741824;     // Catch: Throwable -> L24
        return;
    L18:
        if (r6.emoji_status.document_id != r0) goto L19;
        return;
    L31:
        return;
    L34:
        return;
    }

    public static boolean localTags(int r2) {
        if (enabled() == true) goto L13;
        return false;
    L13:
        TLRPC.User r3 = UserConfig.getInstance(r2).getCurrentUser();     // Catch: Throwable -> L12
        if (r3 == null) goto L11;
        if (r3.premium == true) goto L11;
        return true;
    L11:
        return false;
    }

    public static void tagify(TLRPC.Message r5, int r6) {
        if (r5 != null) goto L4;
        return;
    L4:
        if (r5.reactions != null) goto L6;
        return;
    L6:
        if (r5.reactions.reactions_as_tags == false) goto L8;
        return;
    L8:
        if (enabled() == true) goto L10;
        return;
    L10:
        if (r5.reactions.results != null) goto L12;
        return;
    L12:
        if (r5.reactions.results.isEmpty() == true) goto L27;
        UserConfig r0 = UserConfig.getInstance(r6);     // Catch: Throwable -> L19
        if (DialogObject.getPeerDialogId(r5.peer_id) == r0.getClientUserId()) goto L16;
        return;
    L16:
        if (localTags(r6) == false) goto L29;
        r5.reactions.reactions_as_tags = true;     // Catch: Throwable -> L19
        return;
    L29:
        return;
    L30:
        return;
    }

    public static void tagify(TLRPC.Message r5) {
        if (r5 != null) goto L4;
        return;
    L4:
        if (r5.reactions != null) goto L6;
        return;
    L6:
        if (r5.reactions.reactions_as_tags == false) goto L8;
        return;
    L8:
        if (enabled() == true) goto L10;
        return;
    L10:
        if (r5.reactions.results != null) goto L12;
        return;
    L12:
        if (r5.reactions.results.isEmpty() == true) goto L35;
        long r0 = DialogObject.getPeerDialogId(r5.peer_id);
        int r2 = 0;
    L15:
        if (r2 >= 5) goto L37;
        UserConfig r3 = UserConfig.getInstance(r2);     // Catch: Throwable -> L24
        if (r3.isClientActivated() == false) goto L22;
        if (r3.getClientUserId() != r0) goto L22;
        tagify(r5, r2);     // Catch: Throwable -> L24
        return;
    L22:
        r2 = r2 + 1;
        goto L15
    L37:
        return;
    }

    private IosgramLocalPremium() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram", 0);
    }

    public static boolean enabled() {
        Boolean r0 = enabledCache;
        if (r0 != null) goto L9;
        Boolean r1 = Boolean.valueOf(prefs().getBoolean("local_premium", false));     // Catch: Throwable -> L7
        enabledCache = r1;     // Catch: Throwable -> L7
        r0 = r1;
    L7:
        return false;
    L9:
        return r0.booleanValue();
    }

    public static void setEnabled(boolean r6) {
        enabledCache = Boolean.valueOf(r6);
        prefs().edit().putBoolean("local_premium", r6).apply();
        headerCache.evictAll();
        int r1 = 0;
    L4:
        if (r1 >= 5) goto L21;
        if (UserConfig.getInstance(r1).isClientActivated() == false) goto L20;
        TLRPC.User r3 = UserConfig.getInstance(r1).getCurrentUser();     // Catch: Throwable -> L17
        MessagesController r4 = MessagesController.getInstance(r1);     // Catch: Throwable -> L17
        if (r6 == true) goto L14;
        if (r3 != null) goto L12;
    L13:
        boolean r5 = false;
    L15:
        r4.updatePremium(r5);     // Catch: Throwable -> L17
    L19:
        NotificationCenter.getInstance(r1).postNotificationName(NotificationCenter.currentUserPremiumStatusChanged, new Object[0]);
        NotificationCenter.getInstance(r1).postNotificationName(NotificationCenter.updateInterfaces, new Object[]{Integer.valueOf(MessagesController.UPDATE_MASK_ALL)});
        goto L20
    L12:
        if (r3.premium == false) goto L13;
    L14:
        r5 = true;
    L17:
        th = move-exception;
        FileLog.e(th);
    L20:
        r1 = r1 + 1;
        goto L4
    }

    public static boolean is(TLRPC.User r7) {
        if (r7 != null) goto L6;
        return false;
    L6:
        if (r7.premium == false) goto L9;
        return true;
    L9:
        if (enabled() == true) goto L11;
        return false;
    L11:
        int r1 = 0;
    L13:
        if (r1 >= 5) goto L20;
        UserConfig r3 = UserConfig.getInstance(r1);
        if (r3.isClientActivated() == false) goto L19;
        if (r3.getClientUserId() != r7.id) goto L19;
        return true;
    L19:
        r1 = r1 + 1;
        goto L13
    L20:
        return false;
    }

    public static void onRealPremium() {
        if (enabled() == true) goto L5;
        return;
    L5:
        AndroidUtilities.runOnUIThread(new IosgramLocalPremium$$ExternalSyntheticLambda1());
    }

    static /* synthetic */ void lambda$onRealPremium$0() {
        if (enabled() == false) goto L6;
        setEnabled(false);
        prefs().edit().putBoolean("local_premium_auto_off", true).apply();
        return;
    }

    public static boolean wasAutoDisabled() {
        return prefs().getBoolean("local_premium_auto_off", false);
    }

    static {
        final int r1 = 12582912;
        headerCache = new AnonymousClass1(r1);
        headerLoading = DesugarCollections.synchronizedSet(new HashSet());
        avgColorCache = new ConcurrentHashMap();
        lookApply = new IosgramLocalPremium$$ExternalSyntheticLambda3();
    }

    private static File dir() {
        File r0 = new File(ApplicationLoader.applicationContext.getFilesDir(), "iosgram_headers");
        if (r0.exists() == true) goto L5;
        r0.mkdirs();
    L5:
        return r0;
    }

    public static File headerFile(long r3) {
        return new File(dir(), r3 + ".jpg");
    }

    public static boolean headersEnabled() {
        return prefs().getBoolean("custom_headers", true);
    L4:
        return false;
    }

    public static void setHeadersEnabled(boolean r2) {
        prefs().edit().putBoolean("custom_headers", r2).apply();
        headerCache.evictAll();
        notifyChanged();
    }

    public static boolean hasHeader(long r2) {
        if (headersEnabled() == true) goto L5;
        return false;
    L5:
        if (r2 != 0) goto L7;
        return false;
    L7:
        if (headerFile(r2).exists() == false) goto L13;
        return true;
    L13:
        return false;
    }

    public static Bitmap header(final long r3) {
        if (hasHeader(r3) == true) goto L5;
        return null;
    L5:
        Bitmap r0 = headerCache.get(Long.valueOf(r3));
        if (r0 == null) goto L11;
        if (r0.isRecycled() == true) goto L11;
        return r0;
    L11:
        if (Looper.myLooper() != Looper.getMainLooper()) goto L17;
        if (headerLoading.add(Long.valueOf(r3)) == false) goto L15;
        Utilities.globalQueue.postRunnable(new IosgramLocalPremium$$ExternalSyntheticLambda0(r3));
    L15:
        return null;
    L17:
        return decodeHeaderSync(r3);
    }

    static /* synthetic */ void lambda$header$1(long r2) {
        decodeHeaderSync(r2);     // Catch: Throwable -> L5
        headerLoading.remove(Long.valueOf(r2));
        AndroidUtilities.runOnUIThread(new IosgramLocalPremium$$ExternalSyntheticLambda2());
        return;
    L5:
        th = move-exception;
        headerLoading.remove(Long.valueOf(r2));
        throw th;
    }

    private static Bitmap decodeHeaderSync(long r8) {
        Bitmap r0 = headerCache.get(Long.valueOf(r8));
        if (r0 == null) goto L37;
        if (r0.isRecycled() == true) goto L37;
        return r0;
    L37:
        File r1 = headerFile(r8);     // Catch: Throwable -> L32
        if (r1.exists() == true) goto L11;
        return null;
    L11:
        BitmapFactory.Options r2 = new BitmapFactory.Options();     // Catch: Throwable -> L32
        r2.inJustDecodeBounds = true;     // Catch: Throwable -> L32
        BitmapFactory.decodeFile(r1.getAbsolutePath(), r2);     // Catch: Throwable -> L32
        int r4 = 1;
    L13:
        if ((Math.max(r2.outWidth, r2.outHeight) / r4) <= 1440) goto L15;
        r4 = r4 << 1;     // Catch: Throwable -> L32
        goto L13
    L15:
        BitmapFactory.Options r3 = new BitmapFactory.Options();     // Catch: Throwable -> L32
        r3.inSampleSize = r4;     // Catch: Throwable -> L32
        Bitmap r5 = BitmapFactory.decodeFile(r1.getAbsolutePath(), r3);     // Catch: Throwable -> L32
        if (r5 == null) goto L18;
        r5 = applyLook(r5);     // Catch: Throwable -> L32
    L18:
        if (r5 != null) goto L39;
    L31:
        return r5;
    L39:
        Bitmap r6 = Bitmap.createScaledBitmap(r5, 1, 1, true);     // Catch: Throwable -> L35
        avgColorCache.put(Long.valueOf(r8), Integer.valueOf(r6.getPixel(0, 0) | (-16777216)));     // Catch: Throwable -> L35
        if (r6 == r5) goto L25;
        r6.recycle();     // Catch: Throwable -> L35
    L25:
        if (Build.VERSION.SDK_INT >= 26) goto L41;
    L30:
        headerCache.put(Long.valueOf(r8), r5);     // Catch: Throwable -> L32
        goto L31
    L41:
        Bitmap r7 = r5.copy(PhotoViewer$$ExternalSyntheticApiModelOutline0.m848m(), false);     // Catch: Throwable -> L36
        if (r7 == null) goto L30;
        r5.recycle();     // Catch: Throwable -> L36
        r5 = r7;
    L32:
        th = move-exception;
        FileLog.e(th);
        return null;
    }

    public static int headerDim() {
        return prefs().getInt("header_dim", 0);
    }

    public static int headerBlur() {
        return prefs().getInt("header_blur", 0);
    }

    static /* synthetic */ void lambda$static$2() {
        headerCache.evictAll();
        notifyChanged();
    }

    public static void setHeaderLook(int r4, int r5) {
        prefs().edit().putInt("header_dim", Math.max(0, Math.min(100, r4))).putInt("header_blur", Math.max(0, Math.min(100, r5))).apply();
        Runnable r6 = lookApply;
        AndroidUtilities.cancelRunOnUIThread(r6);
        AndroidUtilities.runOnUIThread(r6, 120);
    }

    private static Bitmap applyLook(Bitmap r6) {
        int r0 = headerDim();
        int r1 = headerBlur();
        if (r0 > 0) goto L32;
        if (r1 > 0) goto L32;
        return r6;
    L32:
        if (r1 <= 0) goto L21;
        float r3 = Math.min(1.0f, 480.0f / Math.max(r6.getWidth(), r6.getHeight()));     // Catch: Throwable -> L29
        Bitmap r4 = Bitmap.createScaledBitmap(r6, Math.max(1, Math.round(r6.getWidth() * r3)), Math.max(1, Math.round(r6.getHeight() * r3)), true);     // Catch: Throwable -> L29
        if (r4 != r6) goto L12;
        r4 = r6.copy(Bitmap.Config.ARGB_8888, true);     // Catch: Throwable -> L29
    L12:
        if (r4.isMutable() == true) goto L14;
    L15:
        Bitmap r5 = r4.copy(Bitmap.Config.ARGB_8888, true);     // Catch: Throwable -> L29
        if (r4 == r6) goto L18;
        r4.recycle();     // Catch: Throwable -> L29
    L18:
        r4 = r5;
    L19:
        Utilities.stackBlurBitmap(r4, Math.max(1, Math.round(r1 * 0.3f)));     // Catch: Throwable -> L29
    L24:
        if (r0 <= 0) goto L26;
        new Canvas(r4).drawColor(Math.round(r0 * 2.2f) << 24);     // Catch: Throwable -> L29
    L26:
        if (r4 == r6) goto L28;
        r6.recycle();     // Catch: Throwable -> L29
    L28:
        return r4;
    L14:
        if (r4.getConfig() == Bitmap.Config.ARGB_8888) goto L19;
    L21:
        if (r6.isMutable() == true) goto L23;
        r4 = r6.copy(Bitmap.Config.ARGB_8888, true);     // Catch: Throwable -> L29
        goto L24
    L23:
        r4 = r6;
    L29:
        th = move-exception;
        FileLog.e(th);
        return r6;
    }

    public static int averageColor(long r6) {
        if (hasHeader(r6) == true) goto L5;
        return 0;
    L5:
        ConcurrentHashMap<Long, Integer> r0 = avgColorCache;
        Integer r2 = (Integer) r0.get(Long.valueOf(r6));
        if (r2 != null) goto L8;
        Bitmap r3 = header(r6);
        Integer r4 = (Integer) r0.get(Long.valueOf(r6));
        if (r4 != null) goto L12;
        if (r3 != null) goto L15;
    L24:
        return 0;
    L15:
        if (Build.VERSION.SDK_INT < 26) goto L26;
        if (r3.getConfig() == PhotoViewer$$ExternalSyntheticApiModelOutline0.m848m()) goto L24;
    L26:
        Bitmap r5 = Bitmap.createScaledBitmap(r3, 1, 1, true);     // Catch: Throwable -> L25
        int r7 = r5.getPixel(0, 0) | (-16777216);     // Catch: Throwable -> L25
        if (r5 == r3) goto L22;
        r5.recycle();     // Catch: Throwable -> L25
    L22:
        r0.put(Long.valueOf(r6), Integer.valueOf(r7));     // Catch: Throwable -> L25
        return r7;
    L12:
        return r4.intValue();
    L8:
        return r2.intValue();
    }

    public static void clearHeader(long r2) {
        headerCache.remove(Long.valueOf(r2));
        avgColorCache.remove(Long.valueOf(r2));
        headerFile(r2).delete();     // Catch: Throwable -> L6
    L4:
        notifyChanged();
    }

    public static Intent pickIntent() {
        Intent r0 = new Intent("android.intent.action.GET_CONTENT");
        r0.setType("image/*");
        r0.addCategory("android.intent.category.OPENABLE");
        return Intent.createChooser(r0, IosgramConfig.t("Картинка для шапки", "Header Picture"));
    }

    public static void saveHeader(final long r2, final Uri r4, final Runnable r5) {
        if (r4 != null) goto L4;
        return;
    L4:
        if (r2 == 0) goto L8;
        Utilities.globalQueue.postRunnable(new IosgramLocalPremium$$ExternalSyntheticLambda5(r4, r2, r5));
        return;
    }

    static /* synthetic */ void lambda$saveHeader$4(Uri r13, final long r14, final Runnable r16) {
        final boolean r1 = false;
        Context r0 = ApplicationLoader.applicationContext;     // Catch: Throwable -> L80
        BitmapFactory.Options r2 = new BitmapFactory.Options();     // Catch: Throwable -> L80
        r2.inJustDecodeBounds = true;     // Catch: Throwable -> L80
        InputStream r4 = r0.getContentResolver().openInputStream(r13);     // Catch: Throwable -> L80
        BitmapFactory.decodeStream(r4, null, r2);     // Catch: Throwable -> L72
        if (r4 == null) goto L8;
        r4.close();     // Catch: Throwable -> L80
    L8:
        int r5 = 1;
    L10:
        if ((Math.max(r2.outWidth, r2.outHeight) / r5) <= 2048) goto L12;
        r5 = r5 << 1;     // Catch: Throwable -> L80
        goto L10
    L12:
        BitmapFactory.Options r3 = new BitmapFactory.Options();     // Catch: Throwable -> L80
        r3.inSampleSize = r5;     // Catch: Throwable -> L80
        InputStream r6 = r0.getContentResolver().openInputStream(r13);     // Catch: Throwable -> L80
        Bitmap r7 = BitmapFactory.decodeStream(r6, null, r3);     // Catch: Throwable -> L64
        if (r6 == null) goto L16;
        r6.close();     // Catch: Throwable -> L80
    L16:
        if (r7 != null) goto L100;
    L82:
        AndroidUtilities.runOnUIThread(new IosgramLocalPremium$$ExternalSyntheticLambda6(r14, r1, r16));
        return;
    L100:
        InputStream r15 = r0.getContentResolver().openInputStream(r13);     // Catch: Throwable -> L84
        if (r15 != null) goto L96;
    L50:
        if (r15 == null) goto L52;
        r15.close();     // Catch: Throwable -> L84
        goto L52
    L96:
        int r8 = new ExifInterface(r15).getAttributeInt("Orientation", 1);     // Catch: Throwable -> L41
        Matrix r11 = new Matrix();     // Catch: Throwable -> L41
        if (r8 != 2) goto L22;
        r11.preScale(-1.0f, 1.0f);     // Catch: Throwable -> L41
    L35:
        if (r11.isIdentity() == true) goto L50;
        Bitmap r9 = Bitmap.createBitmap(r7, 0, 0, r7.getWidth(), r7.getHeight(), r11, true);     // Catch: Throwable -> L41
        if (r9 == null) goto L50;
        if (r9 == r7) goto L50;
        r7.recycle();     // Catch: Throwable -> L41
        r7 = r9;
        goto L50
        goto L52
    L22:
        if (r8 != 3) goto L24;
        r11.postRotate(180.0f);     // Catch: Throwable -> L41
        goto L35
    L24:
        if (r8 != 4) goto L26;
        r11.preScale(1.0f, -1.0f);     // Catch: Throwable -> L41
        goto L35
    L26:
        if (r8 != 6) goto L28;
        r11.postRotate(90.0f);     // Catch: Throwable -> L41
        goto L35
    L28:
        if (r8 != 8) goto L35;
        r11.postRotate(270.0f);     // Catch: Throwable -> L41
    L41:
        th = move-exception;
        if (r15 == null) goto L104;
        r15.close();     // Catch: Throwable -> L46
        goto L52
    L105:
        throw th;     // Catch: Throwable -> L84
    L46:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L84
        throw th;     // Catch: Throwable -> L84
    L104:
        throw th;     // Catch: Throwable -> L84
    L52:
        FileOutputStream r17 = new FileOutputStream(headerFile(r14));     // Catch: Throwable -> L80
        r7.compress(Bitmap.CompressFormat.JPEG, 90, r17);     // Catch: Throwable -> L56
        r17.close();     // Catch: Throwable -> L80
        r7.recycle();     // Catch: Throwable -> L80
        headerCache.remove(Long.valueOf(r14));     // Catch: Throwable -> L80
        decodeHeaderSync(r14);     // Catch: Throwable -> L80
        r1 = true;
        goto L82
    L56:
        th = move-exception;
        r17.close();     // Catch: Throwable -> L60
    L106:
        throw th;     // Catch: Throwable -> L80
    L60:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L80
        throw th;     // Catch: Throwable -> L80
    L64:
        th = move-exception;
        if (r6 == null) goto L107;
        r6.close();     // Catch: Throwable -> L69
    L108:
        throw th;     // Catch: Throwable -> L80
    L69:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L80
        throw th;     // Catch: Throwable -> L80
    L107:
        throw th;     // Catch: Throwable -> L80
    L72:
        th = move-exception;
        if (r4 == null) goto L109;
        r4.close();     // Catch: Throwable -> L77
    L110:
        throw th;     // Catch: Throwable -> L80
    L77:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L80
        throw th;     // Catch: Throwable -> L80
    L109:
        throw th;     // Catch: Throwable -> L80
    L80:
        th = move-exception;
        FileLog.e(th);
        goto L82
    }

    static /* synthetic */ void lambda$saveHeader$3(long r1, boolean r3, Runnable r4) {
        headerCache.remove(Long.valueOf(r1));
        if (r3 == false) goto L5;
        notifyChanged();
    L5:
        if (r4 == null) goto L8;
        r4.run();
        return;
    }

    private static void notifyChanged() {
        int r1 = 0;
    L4:
        if (r1 >= 5) goto L9;
        if (UserConfig.getInstance(r1).isClientActivated() == false) goto L8;
        NotificationCenter.getInstance(r1).postNotificationName(NotificationCenter.updateInterfaces, new Object[]{Integer.valueOf(MessagesController.UPDATE_MASK_ALL)});
    L8:
        r1 = r1 + 1;
        goto L4
    }

    public static boolean hasRealServerPremium(int r1) {
        TLRPC.User r2 = UserConfig.getInstance(r1).getCurrentUser();     // Catch: Throwable -> L10
        if (r2 == null) goto L9;
        if (r2.premium == false) goto L9;
        return true;
    L9:
        return false;
    }

    public static boolean rejectOversizedLocalPremiumUpload(int r2, long r3) {
        if (r3 > 2097152000) goto L6;
        return false;
    L6:
        if (hasRealServerPremium(r2) == false) goto L8;
        return false;
    L8:
        AndroidUtilities.runOnUIThread(new IosgramLocalPremium$$ExternalSyntheticLambda4());
        return true;
    }

    static /* synthetic */ void lambda$rejectOversizedLocalPremiumUpload$5() {
        String r0 = IosgramConfig.t("Файлы больше 2 ГБ требуют серверную подписку Telegram Premium (Локальный Premium действует только на устройстве)", "Files over 2 GB require a server Telegram Premium subscription (Local Premium applies on-device only)");     // Catch: Throwable -> L4
        BulletinFactory.global().createErrorBulletin(r0).show();     // Catch: Throwable -> L4
        return;
    L4:
        Toast.makeText(ApplicationLoader.applicationContext, IosgramConfig.t("Лимит сервера без Premium — 2 ГБ", "Server limit without Premium is 2 GB"), 1).show();
    }
}
