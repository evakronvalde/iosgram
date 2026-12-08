package org.telegram.ui.ios;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.util.DisplayMetrics;

/**
 * #48: «Масштаб интерфейса как на iPhone». The port's metrics are iOS points mapped to dp 1:1, so on a phone that is
 * ~380 dp wide everything looks ~15% larger than on a 420 pt iPhone Pro Max. This overrides the density of the app's
 * contexts so that the short side of the screen is exactly 393 or 420 "points" wide. Text, icons, rows and bars scale
 * together (dp, sp, drawables); the system font scale is kept. Needs a restart: hundreds of static paints and cached
 * sizes are created once.
 */
public final class IosUiScale {

    public static final String KEY = "ui_scale";
    public static final int SYSTEM = 0;
    public static final int IPHONE = 1;      // 393 pt (iPhone 15/16/17, 15/16 Pro)
    public static final int IPHONE_MAX = 2;  // #56: 420 pt (between 16 Pro 402 and Pro Max 440 — 440 felt too small)
    public static final int CUSTOM = 3;      // #58 J15: user-defined logical width (pt), KEY_CUSTOM_PT
    /** Phase 7 #7: default interface scale across the whole app (including IntroActivity & LoginActivity) is 415 pt. */
    public static final int DEFAULT_MODE = CUSTOM;
    public static final String KEY_CUSTOM_PT = "ui_scale_custom_pt";
    public static final int CUSTOM_MIN_PT = 320, CUSTOM_MAX_PT = 600, CUSTOM_DEFAULT_PT = 415;
    private static int cachedCustomPt = -1;

    private static final String PREFS = "ios_ui";

    private static int cachedMode = -1;
    private static int systemDensityDpi;

    /** The system density (px per system dp) while the override is on, else 0. */
    public static float systemDensity() {
        return cachedMode > 0 && systemDensityDpi > 0 ? systemDensityDpi / 160f : 0f;
    }

    private IosUiScale() {
    }

    public static int widthPt(int mode) {
        if (mode == CUSTOM) {
            return cachedCustomPt > 0 ? cachedCustomPt : CUSTOM_DEFAULT_PT;
        }
        return mode == IPHONE ? 393 : mode == IPHONE_MAX ? 420 : 0;
    }

    /** #58 J15: the stored custom width (pt). */
    public static int storedCustomPt(Context context) {
        try {
            final int v = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_CUSTOM_PT, CUSTOM_DEFAULT_PT);
            return Math.max(CUSTOM_MIN_PT, Math.min(CUSTOM_MAX_PT, v));
        } catch (Throwable e) {
            return CUSTOM_DEFAULT_PT;
        }
    }

    public static void setCustomPt(Context context, int pt) {
        pt = Math.max(CUSTOM_MIN_PT, Math.min(CUSTOM_MAX_PT, pt));
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_CUSTOM_PT, pt).putInt(KEY, CUSTOM).commit();
    }

    public static int mode(Context context) {
        if (cachedMode < 0) {
            try {
                final SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                cachedMode = p.getInt(KEY, DEFAULT_MODE);
                cachedCustomPt = Math.max(CUSTOM_MIN_PT, Math.min(CUSTOM_MAX_PT, p.getInt(KEY_CUSTOM_PT, CUSTOM_DEFAULT_PT)));
            } catch (Throwable e) {
                cachedMode = DEFAULT_MODE;
                cachedCustomPt = CUSTOM_DEFAULT_PT;
            }
        }
        return cachedMode;
    }

    /** The mode stored now (the running process keeps the one it started with until the restart). */
    public static int storedMode(Context context) {
        try {
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY, DEFAULT_MODE);
        } catch (Throwable e) {
            return DEFAULT_MODE;
        }
    }

    public static void setMode(Context context, int mode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY, mode).commit();
    }

    /** Clears the process-wide cached scale so the next attachBaseContext/recreate picks up imported prefs. */
    public static void resetCache() {
        cachedMode = -1;
    }

    public static String label(int mode) {
        switch (mode) {
            case IPHONE: return "iPhone (393 pt)";
            case IPHONE_MAX: return "iPhone Pro Max (420 pt)";
            case CUSTOM: return org.telegram.ui.iosgram.IosgramConfig.t("Свой", "Custom") + " (" + storedCustomPt(org.telegram.messenger.ApplicationLoader.applicationContext) + " pt)";
            default: return org.telegram.ui.iosgram.IosgramConfig.t("Системный", "System");
        }
    }

    /** The density the system gives the screen, without the override. */
    private static float systemDensity(Configuration base) {
        return (base.densityDpi > 0 ? base.densityDpi : DisplayMetrics.DENSITY_DEVICE_STABLE) / 160f;
    }

    /**
     * A configuration with the iOS density, or null when the system scale is used (or the override makes no sense:
     * tablets, landscape-only windows with unknown sizes).
     */
    public static Configuration override(Context context, Configuration base) {
        Configuration c = densityOverride(context, base);
        if (base != null && android.os.Build.VERSION.SDK_INT >= 31 && org.telegram.ui.ios.chat.IosChatMetrics.ENABLED
                && base.fontWeightAdjustment != Configuration.FONT_WEIGHT_ADJUSTMENT_UNDEFINED && base.fontWeightAdjustment != 0) {
            // #54: системный «Жирный шрифт» Android 12+ (fontWeightAdjustment +300) TextView добавлял к уже утяжелённому
            // IosFonts начертанию (Semibold → 900): у одиночного файла SF это синтетическое «жирнение» — штрихи толще при
            // прежней ширине букв, текст выглядел сжатым (строки-переключатели), а Paint/SimpleTextView («Масштаб») — нет.
            // Утяжеление делает только IosFonts (IosConfig.boldText читает системное значение из Resources.getSystem()).
            if (c == null) {
                c = new Configuration();
                c.fontScale = 0;
            }
            c.fontWeightAdjustment = 0;
        }
        return c;
    }

    private static Configuration densityOverride(Context context, Configuration base) {
        if (base == null || mode(context) == SYSTEM) {
            return null;
        }
        final int targetPt = widthPt(mode(context));
        final float sysDensity = systemDensity(base);
        if (base.smallestScreenWidthDp == Configuration.SMALLEST_SCREEN_WIDTH_DP_UNDEFINED || base.smallestScreenWidthDp <= 0) {
            return null;
        }
        if (base.smallestScreenWidthDp >= 600) {
            return null; // tablets keep their layout
        }
        // the short side of the screen in pixels (the smallest width is in dp of the system density)
        final float shortPx = base.smallestScreenWidthDp * sysDensity;
        final int targetDpi = Math.max(120, Math.round(shortPx / targetPt * 160f));
        if (Math.abs(targetDpi - base.densityDpi) < 4) {
            return null;
        }
        // only the density: screenWidthDp/HeightDp stay in system dp (they swap on rotation, an override would pin
        // them); AndroidUtilities.checkDisplaySize converts them with systemDensity()
        systemDensityDpi = base.densityDpi;
        final Configuration c = new Configuration();
        c.fontScale = 0; // before Android 8 the empty configuration had fontScale 1, which would override the user's
        c.densityDpi = targetDpi;
        return c;
    }

    /** For Application#attachBaseContext and plain activities: a context whose resources use the iOS density. */
    public static Context wrap(Context base) {
        try {
            final Configuration ov = override(base, base.getResources().getConfiguration());
            if (ov == null) {
                return base;
            }
            // sparse override (density only): night mode, locale and font scale keep following the system
            return base.createConfigurationContext(ov);
        } catch (Throwable e) {
            return base;
        }
    }

    /** For activities (ContextThemeWrapper#applyOverrideConfiguration keeps the override over configuration changes). */
    public static Configuration activityOverride(Context base) {
        try {
            return override(base, base.getResources().getConfiguration());
        } catch (Throwable e) {
            return null;
        }
    }

    public static boolean active(Context context) {
        return mode(context) != SYSTEM;
    }
}
