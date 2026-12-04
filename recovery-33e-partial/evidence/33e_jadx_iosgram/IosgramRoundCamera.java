package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.util.Range;
import java.lang.reflect.Array;
import java.util.Iterator;
import java.util.Set;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ios.IosFonts$$ExternalSyntheticApiModelOutline1;
import org.telegram.utils.recorder.round.RoundVideoSession;
import org.telegram.utils.settings.SharedSettings;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramRoundCamera {
    public static final int FILTER_COUNT = 8;
    private static final float[][] FILTER_GL = null;
    public static final int[] FLASH_COLORS = null;
    public static final int QUALITY_HIGH = 1;
    public static final int QUALITY_MAX = 2;
    public static final int QUALITY_STANDARD = 0;
    public static final int START_FRONT = 0;
    public static final int START_LAST = 2;
    public static final int START_REAR = 1;
    private static Boolean concurrentPair;
    private static Boolean enabledCache;
    private static volatile int filterCache;

    private IosgramRoundCamera() {
    }

    private static SharedPreferences prefs() {
        return IosgramConfig.prefs();
    }

    public static boolean enabled() {
        Boolean r0 = enabledCache;
        if (r0 != null) goto L6;
        r0 = Boolean.valueOf(prefs().getBoolean("rc_enabled", true));
        enabledCache = r0;
    L6:
        return r0.booleanValue();
    }

    public static void setEnabled(boolean r2) {
        enabledCache = Boolean.valueOf(r2);
        prefs().edit().putBoolean("rc_enabled", r2).apply();
    }

    public static int quality() {
        return prefs().getInt("rc_quality", 1);
    }

    public static void setQuality(int r2) {
        prefs().edit().putInt("rc_quality", r2).apply();
    }

    public static boolean fps60() {
        return prefs().getBoolean("rc_fps60", false);
    }

    public static void setFps60(boolean r2) {
        prefs().edit().putBoolean("rc_fps60", r2).apply();
    }

    public static boolean stabilization() {
        return prefs().getBoolean("rc_stab", true);
    }

    public static void setStabilization(boolean r2) {
        prefs().edit().putBoolean("rc_stab", r2).apply();
    }

    public static boolean fastFlip() {
        return prefs().getBoolean("rc_fastflip", true);
    }

    public static void setFastFlip(boolean r2) {
        prefs().edit().putBoolean("rc_fastflip", r2).apply();
    }

    public static boolean startRear() {
        return prefs().getBoolean("rc_rear", false);
    }

    public static void setStartRear(boolean r2) {
        prefs().edit().putBoolean("rc_rear", r2).apply();
    }

    public static int startCamera() {
        SharedPreferences r0 = prefs();
        if (r0.contains("rc_start") == true) goto L10;
        if (r0.getBoolean("rc_rear", false) == false) goto L8;
        return 1;
    L8:
        return 2;
    L10:
        return r0.getInt("rc_start", 2);
    }

    public static void setStartCamera(int r2) {
        prefs().edit().putInt("rc_start", r2).apply();
    }

    public static CharSequence startCameraName(int r1) {
        if (r1 == 0) goto L10;
        if (r1 == 1) goto L8;
        return IosgramConfig.t("Последняя", "Last Used");
    L8:
        return IosgramConfig.t("Основная", "Rear");
    L10:
        return IosgramConfig.t("Фронтальная", "Front");
    }

    public static boolean startFront() {
        if (enabled() == true) goto L5;
        return true;
    L5:
        int r0 = startCamera();
        if (r0 == 0) goto L12;
        if (r0 != 1) goto L9;
        return false;
    L9:
        return prefs().getBoolean("rc_last_front", true);
    L12:
        return true;
    }

    public static void rememberFacing(boolean r2) {
        if (enabled() == false) goto L6;
        prefs().edit().putBoolean("rc_last_front", r2).apply();
        return;
    }

    public static boolean sliders() {
        return prefs().getBoolean("rc_sliders", true);
    }

    public static void setSliders(boolean r2) {
        prefs().edit().putBoolean("rc_sliders", r2).apply();
    }

    static {
        FLASH_COLORS = new int[]{-1, -6224, -3543809, -15652, -2308353, -12107, -3607086};
        filterCache = -1;
        FILTER_GL = new float[8][];
    }

    public static CharSequence flashColorName(int r1) {
        switch(r1) {
            case 1: goto L16;
            case 2: goto L14;
            case 3: goto L12;
            case 4: goto L10;
            case 5: goto L8;
            case 6: goto L6;
            default: goto L4;
        };
    L4:
        return IosgramConfig.t("Белая", "White");
    L6:
        return IosgramConfig.t("Мятная", "Mint");
    L8:
        return IosgramConfig.t("Персиковая", "Peach");
    L10:
        return IosgramConfig.t("Сиреневая", "Lilac");
    L12:
        return IosgramConfig.t("Розовая", "Pink");
    L14:
        return IosgramConfig.t("Холодная", "Cool");
    L16:
        return IosgramConfig.t("Тёплая", "Warm");
    }

    public static int flashColorIndex() {
        int r0 = prefs().getInt("rc_flash_color", 1);
        if (r0 >= 0) goto L5;
    L7:
        return 1;
    L5:
        if (r0 >= FLASH_COLORS.length) goto L7;
        return r0;
    }

    public static void setFlashColorIndex(int r2) {
        prefs().edit().putInt("rc_flash_color", r2).apply();
    }

    public static int filter() {
        int r0 = filterCache;
        if (r0 >= 0) goto L10;
        if (enabled() == false) goto L7;
        r0 = Math.max(0, Math.min(7, prefs().getInt("rc_filter", 0)));
    L8:
        filterCache = r0;
        goto L10
    L7:
        r0 = 0;
    L10:
        if (enabled() == false) goto L12;
        return r0;
    L12:
        return 0;
    }

    public static void setFilter(int r2) {
        filterCache = r2;
        prefs().edit().putInt("rc_filter", r2).apply();
    }

    public static CharSequence filterName(int r1) {
        switch(r1) {
            case 1: goto L18;
            case 2: goto L16;
            case 3: goto L14;
            case 4: goto L12;
            case 5: goto L10;
            case 6: goto L8;
            case 7: goto L6;
            default: goto L4;
        };
    L4:
        return IosgramConfig.t("Без фильтра", "Original");
    L6:
        return IosgramConfig.t("Нуар", "Noir");
    L8:
        return IosgramConfig.t("Ч/Б", "Mono");
    L10:
        return IosgramConfig.t("Сепия", "Sepia");
    L12:
        return IosgramConfig.t("Винтаж", "Vintage");
    L14:
        return IosgramConfig.t("Холодный", "Cool");
    L16:
        return IosgramConfig.t("Тёплый", "Warm");
    L18:
        return IosgramConfig.t("Яркий", "Vivid");
    }

    public static float[] filterMatrix(int r12) {
        if (r12 >= 0) goto L5;
    L6:
        r12 = 0;
    L7:
        float[] r1 = FILTER_GL[r12];
        if (r1 == null) goto L10;
        return r1;
    L10:
        float[] r2 = {0.0f, 0.0f, 0.0f};
        switch(r12) {
            case 1: goto L20;
            case 2: goto L18;
            case 3: goto L17;
            case 4: goto L16;
            case 5: goto L15;
            case 6: goto L14;
            case 7: goto L13;
            default: goto L12;
        };
    L12:
        float[][] r3 = {new float[]{1.0f, 0.0f, 0.0f}, new float[]{0.0f, 1.0f, 0.0f}, new float[]{0.0f, 0.0f, 1.0f}};
    L19:
        float[][] r11 = r3;
        float[] r4 = r2;
        float[][] r5 = r11;
    L21:
        float[] r6 = new float[16];
        int r7 = 0;
    L22:
        if (r7 >= 3) goto L27;
        int r8 = 0;
    L24:
        if (r8 >= 3) goto L26;
        r6[(r8 << 2) + r7] = r5[r7][r8];
        r8 = r8 + 1;
        goto L24
    L26:
        r6[r7 + 12] = r4[r7];
        r7 = r7 + 1;
        goto L22
    L27:
        r6[15] = 1.0f;
        FILTER_GL[r12] = r6;
        return r6;
    L13:
        r5 = new float[][]{new float[]{0.299f, 0.587f, 0.114f}, new float[]{0.299f, 0.587f, 0.114f}, new float[]{0.299f, 0.587f, 0.114f}};
        scale(r5, 1.35f);
        r4 = new float[]{-0.17f, -0.17f, -0.17f};
        goto L21
    L14:
        r3 = new float[][]{new float[]{0.299f, 0.587f, 0.114f}, new float[]{0.299f, 0.587f, 0.114f}, new float[]{0.299f, 0.587f, 0.114f}};
        goto L19
    L15:
        r3 = new float[][]{new float[]{0.393f, 0.769f, 0.189f}, new float[]{0.349f, 0.686f, 0.168f}, new float[]{0.272f, 0.534f, 0.131f}};
        goto L19
    L16:
        r5 = saturation(0.75f);
        scale(r5, 0.84f);
        r4 = new float[]{0.1f, 0.08f, 0.04f};
        goto L21
    L17:
        r5 = saturation(1.02f);
        float[] r9 = r5[0];
        r9[0] = r9[0] * 0.9f;
        float[] r10 = r5[2];
        r10[2] = r10[2] * 1.1f;
        r4 = new float[]{-0.01f, 0.01f, 0.04f};
        goto L21
    L18:
        r3 = saturation(1.08f);
        float[] r13 = r3[0];
        r13[0] = r13[0] * 1.08f;
        float[] r14 = r3[2];
        r14[2] = r14[2] * 0.86f;
        r2 = new float[]{0.03f, 0.01f, -0.01f};
        goto L19
    L20:
        r5 = saturation(1.35f);
        scale(r5, 1.04f);
        r4 = new float[]{-0.02f, -0.02f, -0.02f};
        goto L21
    L5:
        if (r12 < 8) goto L7;
        goto L6
    }

    private static float[][] saturation(float r9) {
        float[][] r0 = (float[][]) Array.newInstance(Float.TYPE, new int[]{3, 3});
        float[] r3 = {0.299f, 0.587f, 0.114f};
        int r4 = 0;
    L3:
        if (r4 >= 3) goto L12;
        int r5 = 0;
    L5:
        if (r5 >= 3) goto L11;
        float[] r6 = r0[r4];
        float r7 = (1.0f - r9) * r3[r5];
        if (r4 != r5) goto L9;
        float r8 = r9;
    L10:
        r6[r5] = r7 + r8;
        r5 = r5 + 1;
        goto L5
    L9:
        r8 = 0.0f;
        goto L10
    L11:
        r4 = r4 + 1;
        goto L3
    L12:
        return r0;
    }

    private static void scale(float[][] r6, float r7) {
        int r0 = r6.length;
        int r2 = 0;
    L3:
        if (r2 >= r0) goto L9;
        float[] r3 = r6[r2];
        int r4 = 0;
    L6:
        if (r4 >= r3.length) goto L8;
        r3[r4] = r3[r4] * r7;
        r4 = r4 + 1;
        goto L6
    L8:
        r2 = r2 + 1;
        goto L3
    }

    public static int videoSize(int r2) {
        int r3 = ((RoundVideoSession.OutputResolution) SharedSettings.roundVideoOutputResolution.get()).getSize();
        if (enabled() == false) goto L8;
        int r0 = quality();
        if (r0 == 1) goto L12;
        if (r0 != 2) goto L8;
        return Math.max(r3, 640);
    L12:
        return Math.max(r3, 512);
    L8:
        return r3;
    }

    public static int bitrate(int r2) {
        int r3 = SharedSettings.roundVideoVideoBitrate.get();
        if (enabled() == false) goto L8;
        int r0 = quality();
        if (r0 == 1) goto L12;
        if (r0 != 2) goto L8;
        return Math.round(r3 * 2.2f);
    L12:
        return Math.round(r3 * 1.6f);
    L8:
        return r3;
    }

    public static int frameRate() {
        if (enabled() == true) goto L5;
        return 30;
    L5:
        if (fps60() == false) goto L10;
        return 60;
    L10:
        return 30;
    }

    public static Range<Integer> fpsRange(CameraCharacteristics r8) {
        Range<Integer> r0 = new Range(30, 60);
        if (enabled() == false) goto L23;
        if (r8 == null) goto L23;
        Range<Integer>[] r9 = (Range[]) r8.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);     // Catch: Throwable -> L24
        if (r9 == null) goto L23;
        int r1 = frameRate();     // Catch: Throwable -> L24
        int r2 = r9.length;     // Catch: Throwable -> L24
        Range<Integer> r3 = null;
        int r4 = 0;
    L8:
        if (r4 >= r2) goto L21;
        Range<Integer> r5 = r9[r4];     // Catch: Throwable -> L24
        if (((Integer) r5.getUpper()).intValue() != r1) goto L15;
        if (((Integer) r5.getLower()).intValue() != r1) goto L15;
        return r5;
    L15:
        if (((Integer) r5.getUpper()).intValue() != r1) goto L20;
        if (r3 != null) goto L18;
    L19:
        r3 = r5;
        goto L20
    L18:
        if (((Integer) r5.getLower()).intValue() > ((Integer) r3.getLower()).intValue()) goto L19;
    L20:
        r4 = r4 + 1;
        goto L8
    L21:
        if (r3 == null) goto L23;
        return r3;
    L23:
        return r0;
    }

    public static boolean concurrentPairAvailable(Context r8) {
        Boolean r0 = concurrentPair;
        if (r0 != null) goto L5;
        boolean r2 = false;
        if (Build.VERSION.SDK_INT < 30) goto L29;
        if (r8 == null) goto L31;
    L10:
        CameraManager r9 = (CameraManager) r8.getSystemService("camera");     // Catch: Throwable -> L27
        Iterator r1 = IosFonts$$ExternalSyntheticApiModelOutline1.m(r9).iterator();     // Catch: Throwable -> L27
    L11:
        if (r1.hasNext() == false) goto L29;
        Iterator r3 = ((Set) r1.next()).iterator();     // Catch: Throwable -> L27
        boolean r4 = false;
        boolean r5 = false;
    L15:
        if (r3.hasNext() == false) goto L24;
        Integer r6 = (Integer) r9.getCameraCharacteristics((String) r3.next()).get(CameraCharacteristics.LENS_FACING);     // Catch: Throwable -> L27
        if (r6 == null) goto L15;
        if (r6.intValue() != 0) goto L22;
        r4 = true;
    L22:
        if (r6.intValue() != 1) goto L15;
        r5 = true;
        goto L15
    L24:
        if (r4 == false) goto L11;
        if (r5 == false) goto L11;
        r2 = true;
    L27:
        th = move-exception;
        FileLog.e(th);
        goto L29
    L31:
        r8 = ApplicationLoader.applicationContext;     // Catch: Throwable -> L27
    L29:
        concurrentPair = Boolean.valueOf(r2);
        return r2;
    L5:
        return r0.booleanValue();
    }

    public static boolean dualForFastFlip(Context r1, boolean r2) {
        if (r2 == false) goto L6;
        return true;
    L6:
        if (enabled() == true) goto L8;
        return false;
    L8:
        if (fastFlip() == true) goto L10;
        return false;
    L10:
        if (concurrentPairAvailable(r1) == false) goto L15;
        return true;
    L15:
        return false;
    }

    public static CharSequence qualityName(int r1) {
        if (r1 == 1) goto L11;
        if (r1 == 2) goto L9;
        return IosgramConfig.t("Стандартное (как в Telegram)", "Standard (as Telegram)");
    L9:
        return IosgramConfig.t("Максимальное (640p)", "Maximum (640p)");
    L11:
        return IosgramConfig.t("Высокое (512p)", "High (512p)");
    }
}
