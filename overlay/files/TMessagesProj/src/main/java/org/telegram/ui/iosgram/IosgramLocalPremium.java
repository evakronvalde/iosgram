package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.LruCache;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * #76 Q1: «Локальный Premium» — on this device only, seen only by the user herself. The client treats the account as
 * Premium, so everything that is decided by the app works (premium emoji and stickers in the pickers, app icons,
 * up to 5 accounts, longer folder / pin limits in the UI, premium reactions shown, translation UI, profile decoration
 * previews…). What the server checks (sending premium emoji to others, emoji status, profile colours for others,
 * 4 GB uploads, voice-to-text…) still needs a real subscription; the server then simply refuses or strips it.
 *
 * Plus a local profile header: any picture as the background of a profile header (own and other people's),
 * stored in the app's files; the emoji pattern of the peer colour is not drawn over it.
 */
public final class IosgramLocalPremium {

    public static final int REQUEST_PICK_HEADER = 0x5121;

    // ---- #78 S3: the own emoji status with the local Premium ----
    // The server refuses account.updateEmojiStatus without a subscription and its next refresh of the own user object
    // (every couple of minutes) wiped the status. The chosen status is kept here and put back on every own user object.

    private static String statusKey(long userId) {
        return "local_emoji_status_" + userId;
    }

    /** Remembers (or clears, for null / empty) the status chosen by the user; false = not handled locally. */
    public static boolean storeLocalStatus(long userId, org.telegram.tgnet.TLRPC.EmojiStatus status, org.telegram.tgnet.TLRPC.User me) {
        if (!enabled() || me != null && me.premium) return false;
        final SharedPreferences.Editor e = prefs().edit();
        if (status instanceof org.telegram.tgnet.TLRPC.TL_emojiStatus) {
            final org.telegram.tgnet.TLRPC.TL_emojiStatus st = (org.telegram.tgnet.TLRPC.TL_emojiStatus) status;
            e.putString(statusKey(userId), st.document_id + ":" + ((st.flags & 1) != 0 ? st.until : 0));
        } else {
            e.remove(statusKey(userId));
        }
        e.apply();
        return true;
    }

    /** Puts the locally chosen status onto the own user object (no-op for other users / a real subscription). */
    public static void applyLocalStatus(org.telegram.tgnet.TLRPC.User user, long selfId) {
        if (user == null || user.id != selfId || user.premium || !enabled()) return;
        final String v;
        try {
            v = prefs().getString(statusKey(user.id), null);
        } catch (Throwable e) {
            return;
        }
        if (v == null) return;
        try {
            final int c = v.indexOf(':');
            final long doc = Long.parseLong(v.substring(0, c));
            final int until = Integer.parseInt(v.substring(c + 1));
            if (until != 0 && until <= (int) (System.currentTimeMillis() / 1000)) return;
            if (user.emoji_status instanceof org.telegram.tgnet.TLRPC.TL_emojiStatus && ((org.telegram.tgnet.TLRPC.TL_emojiStatus) user.emoji_status).document_id == doc) return;
            final org.telegram.tgnet.TLRPC.TL_emojiStatus st = new org.telegram.tgnet.TLRPC.TL_emojiStatus();
            st.document_id = doc;
            if (until != 0) {
                st.flags |= 1;
                st.until = until;
            }
            user.emoji_status = st;
            user.flags |= 1073741824;
        } catch (Throwable ignore) {
        }
    }

    // ---- #80 U5: saved-message tags with the local Premium ----
    // Without a subscription the server delivers reactions in «Избранное» as plain reactions (reactions_as_tags = false)
    // and returns no tag list, so the tag strip and the search by tag stayed empty. With the local Premium on, the
    // reactions in the own chat are treated as tags on this device: indexed, counted and searched locally.

    /** True when tags must be emulated for this account (local Premium on, no real subscription). */
    public static boolean localTags(int account) {
        if (!enabled()) return false;
        try {
            final org.telegram.tgnet.TLRPC.User me = org.telegram.messenger.UserConfig.getInstance(account).getCurrentUser();
            return me != null && !me.premium;
        } catch (Throwable e) {
            return false;
        }
    }

    /** Marks the reactions of an own «Избранное» message as tags (cheap no-op otherwise). */
    public static void tagify(org.telegram.tgnet.TLRPC.Message m, int account) {
        if (m == null || m.reactions == null || m.reactions.reactions_as_tags || !enabled()) return;
        if (m.reactions.results == null || m.reactions.results.isEmpty()) return;
        try {
            final org.telegram.messenger.UserConfig uc = org.telegram.messenger.UserConfig.getInstance(account);
            if (org.telegram.messenger.DialogObject.getPeerDialogId(m.peer_id) != uc.getClientUserId()) return;
            if (!localTags(account)) return;
            m.reactions.reactions_as_tags = true;
        } catch (Throwable ignore) {
        }
    }

    /** Same, for code paths that don't know the account (matches the peer against every logged-in account). */
    public static void tagify(org.telegram.tgnet.TLRPC.Message m) {
        if (m == null || m.reactions == null || m.reactions.reactions_as_tags || !enabled()) return;
        if (m.reactions.results == null || m.reactions.results.isEmpty()) return;
        final long peer = org.telegram.messenger.DialogObject.getPeerDialogId(m.peer_id);
        for (int a = 0; a < org.telegram.messenger.UserConfig.MAX_ACCOUNT_COUNT; a++) {
            try {
                final org.telegram.messenger.UserConfig uc = org.telegram.messenger.UserConfig.getInstance(a);
                if (uc.isClientActivated() && uc.getClientUserId() == peer) {
                    tagify(m, a);
                    return;
                }
            } catch (Throwable ignore) {
            }
        }
    }

    private IosgramLocalPremium() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram", Context.MODE_PRIVATE);
    }

    private static Boolean enabledCache;

    public static boolean enabled() {
        if (enabledCache == null) {
            try {
                enabledCache = prefs().getBoolean("local_premium", false);
            } catch (Throwable e) {
                return false;
            }
        }
        return enabledCache;
    }

    public static void setEnabled(boolean value) {
        enabledCache = value;
        prefs().edit().putBoolean("local_premium", value).apply();
        headerCache.evictAll();
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated()) {
                try {
                    final org.telegram.tgnet.TLRPC.User me = UserConfig.getInstance(a).getCurrentUser();
                    MessagesController.getInstance(a).updatePremium(value || me != null && me.premium); // #77 R10: folders
                } catch (Throwable e) {
                    FileLog.e(e);
                }
                NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.currentUserPremiumStatusChanged);
                NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
            }
        }
    }

    /**
     * #77 R10: the effective premium flag of a user — the real one, or the local one for the user herself (any of her
     * accounts). Used wherever the client read {@code user.premium} of the own user directly, so the server's periodic
     * refresh of the own user object (premium = false) no longer switches the local Premium off after a minute.
     */
    public static boolean is(org.telegram.tgnet.TLRPC.User user) {
        if (user == null) return false;
        if (user.premium) return true;
        if (!enabled()) return false;
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            final UserConfig uc = UserConfig.getInstance(a);
            if (uc.isClientActivated() && uc.getClientUserId() == user.id) return true;
        }
        return false;
    }

    /** #77 R10: a real subscription appeared — the local one switches itself off (once, with a notification). */
    public static void onRealPremium() {
        if (!enabled()) return;
        AndroidUtilities.runOnUIThread(() -> {
            if (enabled()) {
                setEnabled(false);
                prefs().edit().putBoolean("local_premium_auto_off", true).apply();
            }
        });
    }

    public static boolean wasAutoDisabled() {
        return prefs().getBoolean("local_premium_auto_off", false);
    }

    // ---- local profile header -----------------------------------------------------------------------------------

    private static final LruCache<Long, Bitmap> headerCache = new LruCache<Long, Bitmap>(12 * 1024 * 1024) {
        @Override
        protected int sizeOf(Long key, Bitmap value) {
            return value.getByteCount();
        }
    };

    public static void trimMemory() {
        headerCache.evictAll();
    }

    private static File dir() {
        final File d = new File(ApplicationLoader.applicationContext.getFilesDir(), "iosgram_headers");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static File headerFile(long peerId) {
        return new File(dir(), peerId + ".jpg");
    }

    /** #77 R10: custom profile headers are their own feature, independent of the local Premium. */
    public static boolean headersEnabled() {
        try {
            return prefs().getBoolean("custom_headers", true);
        } catch (Throwable e) {
            return false;
        }
    }

    public static void setHeadersEnabled(boolean value) {
        prefs().edit().putBoolean("custom_headers", value).apply();
        headerCache.evictAll();
        notifyChanged();
    }

    public static boolean hasHeader(long peerId) {
        return headersEnabled() && peerId != 0 && headerFile(peerId).exists();
    }

    private static final java.util.Set<Long> headerLoading = java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    /** The decoded header (≤ 1440 px), or null. Cached; decoded asynchronously when requested from the UI thread. */
    public static Bitmap header(long peerId) {
        if (!hasHeader(peerId)) return null;
        Bitmap b = headerCache.get(peerId);
        if (b != null && !b.isRecycled()) return b;
        // 32c FORK-11: never block 120 Hz UI rendering on synchronous BitmapFactory.decodeFile + stackBlurBitmap
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            if (headerLoading.add(peerId)) {
                Utilities.globalQueue.postRunnable(() -> {
                    try {
                        decodeHeaderSync(peerId);
                    } finally {
                        headerLoading.remove(peerId);
                    }
                    AndroidUtilities.runOnUIThread(IosgramLocalPremium::notifyChanged);
                });
            }
            return null;
        }
        return decodeHeaderSync(peerId);
    }

    private static final java.util.concurrent.ConcurrentHashMap<Long, Integer> avgColorCache = new java.util.concurrent.ConcurrentHashMap<>();

    private static Bitmap decodeHeaderSync(long peerId) {
        Bitmap b = headerCache.get(peerId);
        if (b != null && !b.isRecycled()) return b;
        try {
            final File f = headerFile(peerId);
            if (!f.exists()) return null;
            final BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / sample > 1440) sample *= 2;
            final BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            b = BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
            if (b != null) b = applyLook(b);
            if (b != null) {
                try {
                    final Bitmap one = Bitmap.createScaledBitmap(b, 1, 1, true);
                    avgColorCache.put(peerId, one.getPixel(0, 0) | 0xFF000000);
                    if (one != b) one.recycle();
                } catch (Throwable ignore) {
                }
                // 32c PERF-32: upload decoded header to GPU VRAM (Bitmap.Config.HARDWARE) on API 26+
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    try {
                        final Bitmap hw = b.copy(Bitmap.Config.HARDWARE, false);
                        if (hw != null) {
                            b.recycle();
                            b = hw;
                        }
                    } catch (Throwable ignore) {
                    }
                }
                headerCache.put(peerId, b);
            }
            return b;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    // #80: darkness and blur of the header pictures, like for wallpapers (all headers, 0–100)
    public static int headerDim() {
        return prefs().getInt("header_dim", 0);
    }

    public static int headerBlur() {
        return prefs().getInt("header_blur", 0);
    }

    private static final Runnable lookApply = () -> {
        headerCache.evictAll();
        notifyChanged();
    };

    public static void setHeaderLook(int dim, int blur) {
        prefs().edit().putInt("header_dim", Math.max(0, Math.min(100, dim))).putInt("header_blur", Math.max(0, Math.min(100, blur))).apply();
        AndroidUtilities.cancelRunOnUIThread(lookApply);
        AndroidUtilities.runOnUIThread(lookApply, 120); // sliders report every step
    }

    /** Blur (on a ≤ 480 px copy — it is drawn scaled up anyway) and darkening by the settings. */
    private static Bitmap applyLook(Bitmap src) {
        final int dim = headerDim(), blur = headerBlur();
        if (dim <= 0 && blur <= 0) return src;
        try {
            Bitmap b = src;
            if (blur > 0) {
                final float k = Math.min(1f, 480f / Math.max(src.getWidth(), src.getHeight()));
                b = Bitmap.createScaledBitmap(src, Math.max(1, Math.round(src.getWidth() * k)), Math.max(1, Math.round(src.getHeight() * k)), true);
                if (b == src) b = src.copy(Bitmap.Config.ARGB_8888, true);
                if (!b.isMutable() || b.getConfig() != Bitmap.Config.ARGB_8888) {
                    final Bitmap m = b.copy(Bitmap.Config.ARGB_8888, true);
                    if (b != src) b.recycle();
                    b = m;
                }
                Utilities.stackBlurBitmap(b, Math.max(1, Math.round(blur * 0.3f)));
            } else if (!b.isMutable()) {
                b = src.copy(Bitmap.Config.ARGB_8888, true);
            }
            if (dim > 0) {
                new android.graphics.Canvas(b).drawColor(Math.round(dim * 2.2f) << 24);
            }
            if (b != src) src.recycle();
            return b;
        } catch (Throwable e) {
            FileLog.e(e);
            return src;
        }
    }

    /** The average colour of the header — used as the profile colour so the texts and buttons switch to «on colour». */
    public static int averageColor(long peerId) {
        if (!hasHeader(peerId)) return 0;
        final Integer cached = avgColorCache.get(peerId);
        if (cached != null) return cached;
        final Bitmap b = header(peerId);
        final Integer after = avgColorCache.get(peerId);
        if (after != null) return after;
        if (b == null || (android.os.Build.VERSION.SDK_INT >= 26 && b.getConfig() == Bitmap.Config.HARDWARE)) return 0;
        try {
            final Bitmap one = Bitmap.createScaledBitmap(b, 1, 1, true);
            final int c = one.getPixel(0, 0) | 0xFF000000;
            if (one != b) one.recycle();
            avgColorCache.put(peerId, c);
            return c;
        } catch (Throwable e) {
            return 0;
        }
    }

    public static void clearHeader(long peerId) {
        headerCache.remove(peerId);
        avgColorCache.remove(peerId);
        try {
            headerFile(peerId).delete();
        } catch (Throwable ignore) {
        }
        notifyChanged();
    }

    public static Intent pickIntent() {
        final Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        return Intent.createChooser(i, IosgramConfig.t("Картинка для шапки", "Header Picture"));
    }

    /** Copies the picked picture (re-encoded, ≤ 2048 px) into the app's files; runs off the UI thread. */
    public static void saveHeader(long peerId, Uri uri, Runnable done) {
        if (uri == null || peerId == 0) return;
        Utilities.globalQueue.postRunnable(() -> {
            boolean ok = false;
            try {
                final Context ctx = ApplicationLoader.applicationContext;
                final BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
                    BitmapFactory.decodeStream(in, null, o);
                }
                int sample = 1;
                while (Math.max(o.outWidth, o.outHeight) / sample > 2048) sample *= 2;
                final BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = sample;
                Bitmap b;
                try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
                    b = BitmapFactory.decodeStream(in, null, o2);
                }
                if (b != null) {
                    // 32c FORK-11: preserve EXIF rotation/mirroring of gallery photos
                    try (InputStream exIn = ctx.getContentResolver().openInputStream(uri)) {
                        if (exIn != null) {
                            final androidx.exifinterface.media.ExifInterface exif = new androidx.exifinterface.media.ExifInterface(exIn);
                            final int orient = exif.getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL);
                            final android.graphics.Matrix m = new android.graphics.Matrix();
                            switch (orient) {
                                case androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90: m.postRotate(90); break;
                                case androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180: m.postRotate(180); break;
                                case androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270: m.postRotate(270); break;
                                case androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL: m.preScale(-1f, 1f); break;
                                case androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_VERTICAL: m.preScale(1f, -1f); break;
                            }
                            if (!m.isIdentity()) {
                                final Bitmap rot = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
                                if (rot != null && rot != b) {
                                    b.recycle();
                                    b = rot;
                                }
                            }
                        }
                    } catch (Throwable ignore) {
                    }
                    try (FileOutputStream out = new FileOutputStream(headerFile(peerId))) {
                        b.compress(Bitmap.CompressFormat.JPEG, 90, out);
                    }
                    b.recycle();
                    headerCache.remove(peerId);
                    decodeHeaderSync(peerId);
                    ok = true;
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            final boolean success = ok;
            AndroidUtilities.runOnUIThread(() -> {
                headerCache.remove(peerId);
                if (success) notifyChanged();
                if (done != null) done.run();
            });
        });
    }

    private static void notifyChanged() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated()) {
                NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
            }
        }
    }

    // ---- 32d U09 / C3-04: real server Premium vs Local Premium upload-limit guard ----
    public static final long SERVER_FREE_MAX_UPLOAD_BYTES = 2000L * 1024L * 1024L;

    public static boolean hasRealServerPremium(int account) {
        try {
            final org.telegram.tgnet.TLRPC.User me = UserConfig.getInstance(account).getCurrentUser();
            return me != null && me.premium;
        } catch (Throwable e) {
            return false;
        }
    }

    /** Returns true and shows an immediate user-facing warning if file exceeds 2 GB without real server Premium. */
    public static boolean rejectOversizedLocalPremiumUpload(int account, long sizeBytes) {
        if (sizeBytes <= SERVER_FREE_MAX_UPLOAD_BYTES) {
            return false;
        }
        if (hasRealServerPremium(account)) {
            return false;
        }
        AndroidUtilities.runOnUIThread(() -> {
            try {
                final String msg = IosgramConfig.t(
                        "Файлы больше 2 ГБ требуют серверную подписку Telegram Premium (Локальный Premium действует только на устройстве)",
                        "Files over 2 GB require a server Telegram Premium subscription (Local Premium applies on-device only)");
                org.telegram.ui.Components.BulletinFactory.global().createErrorBulletin(msg).show();
            } catch (Throwable ignore) {
                android.widget.Toast.makeText(ApplicationLoader.applicationContext,
                        IosgramConfig.t("Лимит сервера без Premium — 2 ГБ", "Server limit without Premium is 2 GB"),
                        android.widget.Toast.LENGTH_LONG).show();
            }
        });
        return true;
    }
}
