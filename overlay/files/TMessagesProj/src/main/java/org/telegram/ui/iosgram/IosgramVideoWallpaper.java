package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedFileDrawable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;

/**
 * Custom animated Video / GIF chat wallpaper powered by Telegram's native FFmpeg
 * {@link AnimatedFileDrawable} (MP4, MOV, WebM, MKV, GIF — silent looping).
 *
 * Battery & RAM discipline:
 * - Decodes capped at 720×1280 max via shared decode queue (no 4K OOMs).
 * - Automatically pauses when detached, window hidden, screen off, backgrounded, or Power Save is active
 *   (draws a crisp frozen frame in Power Save mode instead of draining battery).
 * - Strictly rendered BEHIND holiday particles and message bubbles inside {@code ChatActivity}.
 */
public final class IosgramVideoWallpaper {

    public static final int REQ_PICK_VIDEO_WALLPAPER = 3392;
    private static final long MAX_FILE_BYTES = 48L * 1024L * 1024L; // 48 MiB safety cap
    private static final int MAX_DECODE_W = 720;
    private static final int MAX_DECODE_H = 1280;

    private static final String KEY_GLOBAL_PATH = "video_wall_global_path";
    private static final String KEY_GLOBAL_DIM = "video_wall_global_dim"; // 0..65 (%)
    private static final String KEY_DIALOG_PREFIX = "video_wall_dlg_";
    private static volatile int generation = 1;

    private static void toast(String msg) {
        try {
            android.content.Context c = org.telegram.messenger.ApplicationLoader.applicationContext;
            if (c != null) android.widget.Toast.makeText(c, msg, android.widget.Toast.LENGTH_SHORT).show();
        } catch (Throwable ignore) {}
    }

    private IosgramVideoWallpaper() {
    }

    public static String getPath(long dialogId) {
        if (dialogId != 0) {
            final String per = IosgramConfig.prefs().getString(KEY_DIALOG_PREFIX + dialogId, null);
            if (!TextUtils.isEmpty(per) && new File(per).isFile()) {
                return per;
            }
        }
        final String global = IosgramConfig.prefs().getString(KEY_GLOBAL_PATH, null);
        if (!TextUtils.isEmpty(global) && new File(global).isFile()) {
            return global;
        }
        return null;
    }

    public static boolean hasCustom(long dialogId) {
        return getPath(dialogId) != null;
    }

    public static boolean hasDirectCustom(long dialogId) {
        final String key = dialogId != 0 ? (KEY_DIALOG_PREFIX + dialogId) : KEY_GLOBAL_PATH;
        final String p = IosgramConfig.prefs().getString(key, null);
        return !TextUtils.isEmpty(p) && new File(p).isFile();
    }

    public static int getDimPercent() {
        return Math.max(0, Math.min(70, IosgramConfig.prefs().getInt(KEY_GLOBAL_DIM, 20)));
    }

    public static void setDimPercent(int pct) {
        IosgramConfig.prefs().edit().putInt(KEY_GLOBAL_DIM, Math.max(0, Math.min(70, pct))).apply();
        generation++;
        notifyChanged();
    }

    public static String statusLabel(long dialogId) {
        if (!hasDirectCustom(dialogId)) {
            return t("Выкл.", "Off");
        }
        final String p = getPath(dialogId);
        final String ext = p != null && p.toLowerCase(Locale.ROOT).endsWith(".gif") ? "GIF" : t("Видео", "Video");
        return ext + ", " + t("затемн. ", "dim ") + getDimPercent() + "%";
    }

    public static void clear(long dialogId) {
        final String key = dialogId != 0 ? (KEY_DIALOG_PREFIX + dialogId) : KEY_GLOBAL_PATH;
        final String old = IosgramConfig.prefs().getString(key, null);
        IosgramConfig.prefs().edit().remove(key).apply();
        deleteQuietly(old);
        generation++;
        notifyChanged();
    }

    public static void clearAll() {
        final android.content.SharedPreferences prefs = IosgramConfig.prefs();
        final android.content.SharedPreferences.Editor ed = prefs.edit();
        for (String k : prefs.getAll().keySet()) {
            if (KEY_GLOBAL_PATH.equals(k) || k.startsWith(KEY_DIALOG_PREFIX)) {
                final Object v = prefs.getAll().get(k);
                if (v instanceof String) deleteQuietly((String) v);
                ed.remove(k);
            }
        }
        ed.apply();
        generation++;
        notifyChanged();
    }

    private static void deleteQuietly(String path) {
        if (TextUtils.isEmpty(path)) return;
        try {
            final File f = new File(path);
            if (f.exists()) f.delete();
        } catch (Throwable ignore) {
        }
    }

    private static void notifyChanged() {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewWallpapper);
            } catch (Throwable ignore) {
            }
        });
    }

    public static void openRowAction(BaseFragment fragment, long dialogId, Runnable onUpdated) {
        if (fragment == null || fragment.getParentActivity() == null) return;
        if (!hasDirectCustom(dialogId)) {
            launchPicker(fragment);
            return;
        }
        final CharSequence[] items = new CharSequence[]{
            t("Выбрать другое видео / GIF", "Choose Another Video / GIF"),
            t("Затемнение: ", "Dimming: ") + getDimPercent() + "%",
            t("Убрать видео-обои", "Remove Video Wallpaper")
        };
        final AlertDialog.Builder b = new AlertDialog.Builder(fragment.getParentActivity());
        b.setTitle(t("Видео / GIF обои", "Video / GIF Wallpaper"));
        b.setItems(items, (d, which) -> {
            if (which == 0) {
                launchPicker(fragment);
            } else if (which == 1) {
                showDimPicker(fragment, onUpdated);
            } else if (which == 2) {
                clear(dialogId);
                toast(t("Видео-обои убраны", "Video wallpaper removed"));
                if (onUpdated != null) onUpdated.run();
            }
        });
        b.setNegativeButton(t("Отмена", "Cancel"), null);
        fragment.showDialog(b.create());
    }

    private static void showDimPicker(BaseFragment fragment, Runnable onUpdated) {
        if (fragment.getParentActivity() == null) return;
        final int[] vals = {0, 15, 25, 40, 55};
        final CharSequence[] labels = {
            t("0% — без затемнения", "0% — None"),
            "15%",
            t("25% — мягкое (рекомендуется)", "25% — Soft (recommended)"),
            "40%",
            t("55% — сильное", "55% — Strong")
        };
        final AlertDialog.Builder b = new AlertDialog.Builder(fragment.getParentActivity());
        b.setTitle(t("Затемнение видео-обоев", "Wallpaper Dimming"));
        b.setItems(labels, (d, which) -> {
            setDimPercent(vals[which]);
            if (onUpdated != null) onUpdated.run();
        });
        b.setNegativeButton(t("Отмена", "Cancel"), null);
        fragment.showDialog(b.create());
    }

    public static void launchPicker(BaseFragment fragment) {
        try {
            final Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("video/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "video/mp4", "video/webm", "video/quicktime", "video/x-matroska", "video/*", "image/gif"
            });
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            fragment.startActivityForResult(Intent.createChooser(intent,
                t("Выбрать видео или GIF", "Choose video or GIF")), REQ_PICK_VIDEO_WALLPAPER);
        } catch (Throwable e) {
            try {
                final Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
                fallback.addCategory(Intent.CATEGORY_OPENABLE);
                fallback.setType("*/*");
                fallback.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                fragment.startActivityForResult(Intent.createChooser(fallback,
                    t("Выбрать видео или GIF", "Choose video or GIF")), REQ_PICK_VIDEO_WALLPAPER);
            } catch (Throwable e2) {
                FileLog.e(e2);
                toast(t("Не удалось открыть выбор файла", "Could not open file picker"));
            }
        }
    }

    /** Handles SAF picker result. Returns {@code true} if {@code requestCode} matched. */
    public static boolean handleActivityResult(Context context, int requestCode, int resultCode, Intent data, long dialogId, Runnable onSuccess) {
        if (requestCode != REQ_PICK_VIDEO_WALLPAPER) return false;
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null || context == null) {
            return true;
        }
        final Uri uri = data.getData();
        final Context appCtx = context.getApplicationContext();
        toast(t("Импортируем видео-обои…", "Importing animated wallpaper…"));
        Utilities.globalQueue.postRunnable(() -> {
            try {
                final ContentResolver cr = appCtx.getContentResolver();
                final String mime = cr.getType(uri);
                final String ext = resolveExtension(cr, uri, mime);
                if (ext == null) {
                    AndroidUtilities.runOnUIThread(() ->
                        toast(t("Поддерживаются только видео (MP4/WebM/MOV) и GIF", "Only video (MP4/WebM/MOV) and GIF files are supported")));
                    return;
                }
                final File dir = new File(appCtx.getFilesDir(), "iosgram_wallpapers");
                if (!dir.exists()) dir.mkdirs();
                final String stem = dialogId != 0 ? ("dlg_" + dialogId + "_" + System.currentTimeMillis()) : ("global_" + System.currentTimeMillis());
                final File tmp = new File(dir, stem + ".tmp");
                final File dst = new File(dir, stem + "." + ext);

                long total = 0;
                try (InputStream is = cr.openInputStream(uri);
                     FileOutputStream fos = new FileOutputStream(tmp)) {
                    if (is == null) throw new IllegalStateException("Cannot open stream");
                    final byte[] buf = new byte[16384];
                    int n;
                    while ((n = is.read(buf)) > 0) {
                        total += n;
                        if (total > MAX_FILE_BYTES) {
                            tmp.delete();
                            AndroidUtilities.runOnUIThread(() ->
                                toast(t("Файл слишком большой (макс. 48 МБ)", "File too large (max 48 MB)")));
                            return;
                        }
                        fos.write(buf, 0, n);
                    }
                }
                if (total < 128 || !tmp.renameTo(dst)) {
                    tmp.delete();
                    AndroidUtilities.runOnUIThread(() ->
                        toast(t("Не удалось сохранить файл", "Failed to save wallpaper file")));
                    return;
                }

                // Quick sanity-check with FFmpeg decoder so broken files don't leave a black chat
                AnimatedFileDrawable probe = null;
                boolean valid = false;
                try {
                    probe = new AnimatedFileDrawable(dst, true, 0, 0, null, null, null, 0, 0, true, 128, 128, null);
                    valid = probe.hasBitmap() || probe.getDurationMs() > 0;
                } catch (Throwable ignore) {
                    valid = false;
                } finally {
                    if (probe != null) {
                        try { probe.recycle(); } catch (Throwable ignore) {}
                    }
                }
                if (!valid) {
                    dst.delete();
                    AndroidUtilities.runOnUIThread(() ->
                        toast(t("Формат видео/GIF не поддерживается", "Unsupported video/GIF format")));
                    return;
                }

                final String key = dialogId != 0 ? (KEY_DIALOG_PREFIX + dialogId) : KEY_GLOBAL_PATH;
                final String prev = IosgramConfig.prefs().getString(key, null);
                IosgramConfig.prefs().edit().putString(key, dst.getAbsolutePath()).apply();
                if (prev != null && !prev.equals(dst.getAbsolutePath())) {
                    deleteQuietly(prev);
                }
                generation++;
                notifyChanged();
                AndroidUtilities.runOnUIThread(() -> {
                    toast(t("Видео / GIF обои установлены!", "Video / GIF wallpaper applied!"));
                    if (onSuccess != null) onSuccess.run();
                });
            } catch (Throwable e) {
                FileLog.e(e);
                AndroidUtilities.runOnUIThread(() ->
                    toast(t("Ошибка импорта обоев", "Wallpaper import failed")));
            }
        });
        return true;
    }

    private static String resolveExtension(ContentResolver cr, Uri uri, String mime) {
        if (mime != null) {
            final String m = mime.toLowerCase(Locale.ROOT);
            if (m.contains("gif")) return "gif";
            if (m.contains("webm")) return "webm";
            if (m.contains("quicktime") || m.contains("mov")) return "mov";
            if (m.contains("matroska") || m.contains("mkv")) return "mkv";
            if (m.startsWith("video/")) return "mp4";
        }
        String name = null;
        try (Cursor c = cr.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(0);
        } catch (Throwable ignore) {
        }
        if (name != null) {
            final String l = name.toLowerCase(Locale.ROOT);
            if (l.endsWith(".gif")) return "gif";
            if (l.endsWith(".webm")) return "webm";
            if (l.endsWith(".mov")) return "mov";
            if (l.endsWith(".mkv")) return "mkv";
            if (l.endsWith(".mp4") || l.endsWith(".m4v") || l.endsWith(".3gp")) return "mp4";
        }
        return null;
    }

    // =========================================================================
    // Chat background host View (mounted right behind holidayView & chatListView)
    // =========================================================================

    public static final class BackgroundView extends View implements NotificationCenter.NotificationCenterDelegate {
        private final long dialogId;
        private final int account;
        private final Paint dimPaint = new Paint();
        private AnimatedFileDrawable drawable;
        private String loadedPath;
        private int loadedGen = -1;
        private boolean playing;

        public BackgroundView(Context context, int account, long dialogId) {
            super(context);
            this.account = account;
            this.dialogId = dialogId;
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        private void reloadIfNeeded() {
            final int gen = generation;
            final String path = getPath(dialogId);
            if (gen == loadedGen && TextUtils.equals(path, loadedPath)) {
                updatePlaybackState();
                return;
            }
            loadedGen = gen;
            if (TextUtils.equals(path, loadedPath) && drawable != null) {
                updatePlaybackState();
                invalidate();
                return;
            }
            releaseDrawable();
            loadedPath = path;
            if (TextUtils.isEmpty(path)) {
                setVisibility(GONE);
                return;
            }
            final File f = new File(path);
            if (!f.isFile()) {
                setVisibility(GONE);
                return;
            }
            try {
                final int w = Math.min(MAX_DECODE_W, Math.max(360, AndroidUtilities.displaySize.x));
                final int h = Math.min(MAX_DECODE_H, Math.max(640, AndroidUtilities.displaySize.y));
                drawable = new AnimatedFileDrawable(f, true, 0, 0, null, null, null, 0, account, false, w, h, null, 0, true);
                drawable.setAllowDecodeSingleFrame(true);
                drawable.setUseSharedQueue(true);
                drawable.setParentView(this);
                setVisibility(VISIBLE);
                updatePlaybackState();
                invalidate();
            } catch (Throwable e) {
                FileLog.e(e);
                releaseDrawable();
                setVisibility(GONE);
            }
        }

        private boolean shouldAnimate() {
            if (!isAttachedToWindow() || getWindowVisibility() != VISIBLE || !ApplicationLoader.isScreenOn || ApplicationLoader.mainInterfacePaused) {
                return false;
            }
            try {
                final PowerManager pm = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
                if (pm != null && pm.isPowerSaveMode()) return false;
            } catch (Throwable ignore) {
            }
            return true;
        }

        private void updatePlaybackState() {
            if (drawable == null) return;
            final boolean want = shouldAnimate();
            if (want && !playing) {
                drawable.start();
                playing = true;
            } else if (!want && playing) {
                drawable.stop();
                playing = false;
            }
        }

        private void releaseDrawable() {
            if (drawable != null) {
                try {
                    drawable.stop();
                    drawable.setParentView(null);
                    drawable.recycle();
                } catch (Throwable ignore) {
                }
                drawable = null;
            }
            playing = false;
            loadedPath = null;
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.didSetNewWallpapper);
            reloadIfNeeded();
        }

        @Override
        protected void onDetachedFromWindow() {
            NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.didSetNewWallpapper);
            releaseDrawable();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            if (visibility == VISIBLE) reloadIfNeeded();
            else updatePlaybackState();
        }

        @Override
        public void didReceivedNotification(int id, int account, Object... args) {
            if (id == NotificationCenter.didSetNewWallpapper) {
                reloadIfNeeded();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (drawable == null) return;
            updatePlaybackState();
            final int vw = getWidth();
            final int vh = getHeight();
            if (vw <= 0 || vh <= 0) return;
            // Do not draw a dark scrim over the stock wallpaper before FFmpeg produces a real decoded frame
            if (!drawable.hasBitmap()) {
                return;
            }

            final int dw = Math.max(1, drawable.getIntrinsicWidth());
            final int dh = Math.max(1, drawable.getIntrinsicHeight());
            final float scale = Math.max(vw / (float) dw, vh / (float) dh);
            final int rw = Math.round(dw * scale);
            final int rh = Math.round(dh * scale);
            final int left = (vw - rw) / 2;
            final int top = (vh - rh) / 2;
            drawable.setBounds(left, top, left + rw, top + rh);
            drawable.draw(canvas);

            // Dimming scrim (slightly deeper automatically on dark theme for legible glass/bubbles)
            final int baseDim = getDimPercent();
            final int effective = Theme.isCurrentThemeDark() ? Math.min(75, baseDim + 12) : baseDim;
            if (effective > 0) {
                dimPaint.setColor(((effective * 255) / 100) << 24);
                canvas.drawRect(0, 0, vw, vh, dimPaint);
            }
        }
    }
}
