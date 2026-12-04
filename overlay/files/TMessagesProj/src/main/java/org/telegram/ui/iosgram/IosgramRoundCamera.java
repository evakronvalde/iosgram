package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.util.Range;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;

import java.util.Set;

/**
 * #82 W7: the iOSgram camera for round videos («кружки») — its own Camera2 pipeline settings, on by default.
 *
 * Telegram decides per server flag whether rounds use Camera2 (androidDisableRoundCamera2) and records them at the
 * server's roundVideoSize (384 px) / roundVideoBitrate. iOSgram:
 *  • always records through Camera2 (own engine) when enabled — no fallback to the deprecated Camera1;
 *  • quality: standard (server) / high (512 px, ×1.6 bitrate, default) / max (640 px, ×2.2 bitrate);
 *  • 60 fps (when the sensor supports a fixed 60 fps range), otherwise a steady 30 fps instead of a 30–60 jitter;
 *  • video stabilisation (EIS) and optical stabilisation (OIS) where available;
 *  • instant flip: both cameras are opened up front whenever the device reports a concurrent front+back pair
 *    (Android 11+), not only on «high performance class» devices — the flip is then a surface swap, no reopen;
 *    on other devices the old camera closes off the UI thread (id / size caching: TODO);
 *  • start with the rear camera (optional).
 */
public final class IosgramRoundCamera {

    private IosgramRoundCamera() {
    }

    public static final int QUALITY_STANDARD = 0, QUALITY_HIGH = 1, QUALITY_MAX = 2;

    private static SharedPreferences prefs() {
        return IosgramConfig.prefs();
    }

    private static Boolean enabledCache;

    public static boolean enabled() {
        Boolean v = enabledCache;
        if (v == null) {
            v = enabledCache = prefs().getBoolean("rc_enabled", true);
        }
        return v;
    }

    public static void setEnabled(boolean v) {
        enabledCache = v;
        prefs().edit().putBoolean("rc_enabled", v).apply();
    }

    public static int quality() {
        return prefs().getInt("rc_quality", QUALITY_HIGH);
    }

    public static void setQuality(int q) {
        prefs().edit().putInt("rc_quality", q).apply();
    }

    public static boolean fps60() {
        return prefs().getBoolean("rc_fps60", false);
    }

    public static void setFps60(boolean v) {
        prefs().edit().putBoolean("rc_fps60", v).apply();
    }

    public static boolean stabilization() {
        return prefs().getBoolean("rc_stab", true);
    }

    public static void setStabilization(boolean v) {
        prefs().edit().putBoolean("rc_stab", v).apply();
    }

    public static boolean fastFlip() {
        return prefs().getBoolean("rc_fastflip", true);
    }

    public static void setFastFlip(boolean v) {
        prefs().edit().putBoolean("rc_fastflip", v).apply();
    }

    public static boolean startRear() {
        return prefs().getBoolean("rc_rear", false);
    }

    public static void setStartRear(boolean v) {
        prefs().edit().putBoolean("rc_rear", v).apply();
    }

    // ---- #97 (13): start camera, front flash colour, filters, steady zoom / exposure sliders ----

    public static final int START_FRONT = 0, START_REAR = 1, START_LAST = 2;

    public static int startCamera() {
        final SharedPreferences p = prefs();
        if (!p.contains("rc_start")) return p.getBoolean("rc_rear", false) ? START_REAR : START_LAST;
        return p.getInt("rc_start", START_LAST);
    }

    public static void setStartCamera(int v) {
        prefs().edit().putInt("rc_start", v).apply();
    }

    public static CharSequence startCameraName(int v) {
        switch (v) {
            case START_FRONT: return IosgramConfig.t("Фронтальная", "Front");
            case START_REAR: return IosgramConfig.t("Основная", "Rear");
            default: return IosgramConfig.t("Последняя", "Last Used");
        }
    }

    /** the facing a new round recording opens with */
    public static boolean startFront() {
        if (!enabled()) return true;
        switch (startCamera()) {
            case START_REAR: return false;
            case START_FRONT: return true;
            default: return prefs().getBoolean("rc_last_front", true);
        }
    }

    public static void rememberFacing(boolean front) {
        if (enabled()) prefs().edit().putBoolean("rc_last_front", front).apply();
    }

    public static boolean sliders() {
        return prefs().getBoolean("rc_sliders", true);
    }

    public static void setSliders(boolean v) {
        prefs().edit().putBoolean("rc_sliders", v).apply();
    }

    /** front «flash» (the screen lights up) colours, like the TikTok / iOS 18 coloured front flash */
    public static final int[] FLASH_COLORS = {0xFFFFFFFF, 0xFFFFE7B0, 0xFFC9ECFF, 0xFFFFC2DC, 0xFFDCC6FF, 0xFFFFD0B5, 0xFFC8F5D2};

    public static CharSequence flashColorName(int i) {
        switch (i) {
            case 1: return IosgramConfig.t("Тёплая", "Warm");
            case 2: return IosgramConfig.t("Холодная", "Cool");
            case 3: return IosgramConfig.t("Розовая", "Pink");
            case 4: return IosgramConfig.t("Сиреневая", "Lilac");
            case 5: return IosgramConfig.t("Персиковая", "Peach");
            case 6: return IosgramConfig.t("Мятная", "Mint");
            default: return IosgramConfig.t("Белая", "White");
        }
    }

    public static int flashColorIndex() {
        final int i = prefs().getInt("rc_flash_color", 1);
        return i >= 0 && i < FLASH_COLORS.length ? i : 1;
    }

    public static void setFlashColorIndex(int i) {
        prefs().edit().putInt("rc_flash_color", i).apply();
    }

    public static final int FILTER_COUNT = 8;
    private static volatile int filterCache = -1;

    public static int filter() {
        int f = filterCache;
        if (f < 0) f = filterCache = enabled() ? Math.max(0, Math.min(FILTER_COUNT - 1, prefs().getInt("rc_filter", 0))) : 0;
        return enabled() ? f : 0;
    }

    public static void setFilter(int f) {
        filterCache = f;
        prefs().edit().putInt("rc_filter", f).apply();
    }

    public static CharSequence filterName(int f) {
        switch (f) {
            case 1: return IosgramConfig.t("Яркий", "Vivid");
            case 2: return IosgramConfig.t("Тёплый", "Warm");
            case 3: return IosgramConfig.t("Холодный", "Cool");
            case 4: return IosgramConfig.t("Винтаж", "Vintage");
            case 5: return IosgramConfig.t("Сепия", "Sepia");
            case 6: return IosgramConfig.t("Ч/Б", "Mono");
            case 7: return IosgramConfig.t("Нуар", "Noir");
            default: return IosgramConfig.t("Без фильтра", "Original");
        }
    }

    private static final float[][] FILTER_GL = new float[FILTER_COUNT][];

    /** the colour matrix of a filter for the shader (GL mat4, column-major: out = M · (r, g, b, 1)) */
    public static float[] filterMatrix(int f) {
        if (f < 0 || f >= FILTER_COUNT) f = 0;
        float[] m = FILTER_GL[f];
        if (m != null) return m;
        final float lr = 0.299f, lg = 0.587f, lb = 0.114f;
        float[][] a;
        float[] b = {0, 0, 0};
        switch (f) {
            case 1: a = saturation(1.35f); scale(a, 1.04f); b = new float[]{-0.02f, -0.02f, -0.02f}; break;
            case 2: a = saturation(1.08f); a[0][0] *= 1.08f; a[2][2] *= 0.86f; b = new float[]{0.03f, 0.01f, -0.01f}; break;
            case 3: a = saturation(1.02f); a[0][0] *= 0.90f; a[2][2] *= 1.10f; b = new float[]{-0.01f, 0.01f, 0.04f}; break;
            case 4: a = saturation(0.75f); scale(a, 0.84f); b = new float[]{0.10f, 0.08f, 0.04f}; break;
            case 5: a = new float[][]{{0.393f, 0.769f, 0.189f}, {0.349f, 0.686f, 0.168f}, {0.272f, 0.534f, 0.131f}}; break;
            case 6: a = new float[][]{{lr, lg, lb}, {lr, lg, lb}, {lr, lg, lb}}; break;
            case 7: a = new float[][]{{lr, lg, lb}, {lr, lg, lb}, {lr, lg, lb}}; scale(a, 1.35f); b = new float[]{-0.17f, -0.17f, -0.17f}; break;
            default: a = new float[][]{{1, 0, 0}, {0, 1, 0}, {0, 0, 1}}; break;
        }
        m = new float[16];
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) m[c * 4 + r] = a[r][c];
            m[12 + r] = b[r];
        }
        m[15] = 1f;
        return FILTER_GL[f] = m;
    }

    private static float[][] saturation(float s) {
        final float lr = 0.299f, lg = 0.587f, lb = 0.114f;
        final float[][] a = new float[3][3];
        final float[] l = {lr, lg, lb};
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++) a[r][c] = (1 - s) * l[c] + (r == c ? s : 0);
        return a;
    }

    private static void scale(float[][] a, float k) {
        for (float[] row : a) for (int i = 0; i < row.length; i++) row[i] *= k;
    }

    /** side of the recorded square (px) */
    public static int videoSize(int account) {
        final int server = org.telegram.utils.settings.SharedSettings.roundVideoOutputResolution.get().getSize();
        if (!enabled()) return server;
        switch (quality()) {
            case QUALITY_MAX:
                return Math.max(server, 640);
            case QUALITY_HIGH:
                return Math.max(server, 512);
            default:
                return server;
        }
    }

    /** encoder bitrate (bit/s) */
    public static int bitrate(int account) {
        final int server = org.telegram.utils.settings.SharedSettings.roundVideoVideoBitrate.get();
        if (!enabled()) return server;
        switch (quality()) {
            case QUALITY_MAX:
                return Math.round(server * 2.2f);
            case QUALITY_HIGH:
                return Math.round(server * 1.6f);
            default:
                return server;
        }
    }

    public static int frameRate() {
        return enabled() && fps60() ? 60 : 30;
    }

    /** the AE target range for the recording session of camera {@code ch} */
    public static Range<Integer> fpsRange(CameraCharacteristics ch) {
        final Range<Integer> legacy = new Range<>(30, 60);
        if (!enabled() || ch == null) return legacy;
        try {
            final Range<Integer>[] ranges = ch.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
            if (ranges == null) return legacy;
            final int want = frameRate();
            Range<Integer> best = null;
            for (Range<Integer> r : ranges) {
                if (r.getUpper() == want && r.getLower() == want) return r; // a fixed range: smooth, no jitter
                if (r.getUpper() == want && (best == null || r.getLower() > best.getLower())) best = r;
            }
            return best != null ? best : legacy;
        } catch (Throwable e) {
            return legacy;
        }
    }

    private static Boolean concurrentPair;

    /** a concurrent front+back camera pair (Android 11+ CameraManager.getConcurrentCameraIds) */
    public static boolean concurrentPairAvailable(Context context) {
        if (concurrentPair != null) return concurrentPair;
        boolean ok = false;
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                final Context c = context != null ? context : ApplicationLoader.applicationContext;
                final CameraManager cm = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
                for (Set<String> set : cm.getConcurrentCameraIds()) {
                    boolean front = false, back = false;
                    for (String id : set) {
                        final Integer f = cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
                        if (f == null) continue;
                        if (f == CameraCharacteristics.LENS_FACING_FRONT) front = true;
                        if (f == CameraCharacteristics.LENS_FACING_BACK) back = true;
                    }
                    if (front && back) {
                        ok = true;
                        break;
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        concurrentPair = ok;
        return ok;
    }

    /** both cameras pre-opened → the flip is instant */
    public static boolean dualForFastFlip(Context context, boolean stockDual) {
        if (stockDual) return true;
        return enabled() && fastFlip() && concurrentPairAvailable(context);
    }

    public static CharSequence qualityName(int q) {
        switch (q) {
            case QUALITY_MAX:
                return IosgramConfig.t("Максимальное (640p)", "Maximum (640p)");
            case QUALITY_HIGH:
                return IosgramConfig.t("Высокое (512p)", "High (512p)");
            default:
                return IosgramConfig.t("Стандартное (как в Telegram)", "Standard (as Telegram)");
        }
    }
}
