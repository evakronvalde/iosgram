/*
 * This is the source code of Telegram for Android.
 * It is licensed under GNU GPL v. 2 or later.
 *
 * iOS design system port: typography.
 *
 * Telegram iOS draws every string with the system font (Display/Source/Font.swift):
 *   Font.regular / medium / semibold / bold / italic / semiboldItalic -> UIFont.systemFont(ofSize:weight:)
 *   Font.with(design: .round)     -> SF Pro Rounded
 *   Font.with(design: .monospace) -> SF Mono (Menlo in a few legacy spots)
 * The iOS system font switches optical size from SF Pro Text to SF Pro Display at 20 pt and applies the
 * size-dependent tracking published in Apple's HIG ("Tracking values", iOS). Android has neither, so this
 * class reproduces both explicitly.
 *
 * Fonts live in assets/fonts/sf/ (SF Pro Text/Display, SF Mono, SF Pro Rounded).
 */

package org.telegram.ui.ios;

import android.content.res.AssetManager;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.fonts.Font;
import android.graphics.fonts.FontFamily;
import android.graphics.fonts.FontStyle;
import android.os.Build;
import android.util.TypedValue;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

public final class IosFonts {

    private IosFonts() {
    }

    /** iOS UIFont.Weight equivalents that Telegram iOS uses (Font.swift). */
    public enum Weight {
        LIGHT(300, "light"),
        REGULAR(400, "regular"),
        MEDIUM(500, "medium"),
        SEMIBOLD(600, "semibold"),
        BOLD(700, "bold"),
        HEAVY(800, "heavy");

        public final int value;
        final String file;

        Weight(int value, String file) {
            this.value = value;
            this.file = file;
        }
    }

    private static final Weight[] CORE_FAMILY_WEIGHTS = {Weight.REGULAR, Weight.MEDIUM, Weight.SEMIBOLD, Weight.BOLD};

    /** Font.Design in Telegram iOS. TEXT/DISPLAY are the two optical sizes of the default design. */
    public enum Design {
        TEXT, DISPLAY, ROUNDED, MONO
    }

    /** iOS switches SF Pro from Text to Display optical size at 20 pt. */
    public static final float DISPLAY_SIZE_THRESHOLD = 20f;

    private static final String DIR = "fonts/sf/";
    private static final Map<String, Typeface> cache = new HashMap<>();
    private static final Typeface[] fastTable = new Typeface[Design.values().length * Weight.values().length * 2];
    /** design / weight / italic of every SF typeface handed out (identity map), for Typeface.create(sf, style). */
    private static final Map<Typeface, int[]> origin = new java.util.IdentityHashMap<>();

    // ---------------------------------------------------------------------------------------------
    // Typeface access
    // ---------------------------------------------------------------------------------------------

    /** The system font as iOS would pick it for this point size (Text below 20 pt, Display from 20 pt). */
    public static Typeface system(float sizePt, Weight weight) {
        return get(sizePt >= DISPLAY_SIZE_THRESHOLD ? Design.DISPLAY : Design.TEXT, weight, false);
    }

    public static Typeface system(float sizePt, Weight weight, boolean italic) {
        return get(sizePt >= DISPLAY_SIZE_THRESHOLD ? Design.DISPLAY : Design.TEXT, weight, italic);
    }

    public static Typeface regular() {
        return get(Design.TEXT, Weight.REGULAR, false);
    }

    public static Typeface medium() {
        return get(Design.TEXT, Weight.MEDIUM, false);
    }

    public static Typeface semibold() {
        return get(Design.TEXT, Weight.SEMIBOLD, false);
    }

    public static Typeface bold() {
        return get(Design.TEXT, Weight.BOLD, false);
    }

    private static Typeface chatListPreview;
    private static final boolean IOSGRAM_PREVIEW_FOLLOWS_BOLD = true;

    /**
     * #64 Q1d / #65 R5: chat-list preview (the second line of a row). The user wanted it a step lighter than the rest
     * of the Bold Text UI: with Bold Text it is drawn from the Regular face (no Regular → Semibold step), otherwise
     * Regular as on iOS. A Typeface of its own (the Builder cache would hand out the shared Regular object otherwise
     * and overwrite its origin), registered as Text/Regular for tracking and derived styles.
     */
    public static Typeface chatListPreview() {
        // #74 O9: the user asked to bring the step back — the preview follows Bold Text like the rest (Regular → Semibold)
        if (IOSGRAM_PREVIEW_FOLLOWS_BOLD || !boldText()) {
            return regular();
        }
        synchronized (cache) {
            if (chatListPreview == null) {
                if (ApplicationLoader.applicationContext == null) {
                    return regular();
                }
                Typeface t = null;
                try {
                    t = load(Design.TEXT, Weight.REGULAR, false);
                } catch (Throwable ignore) {
                }
                if (t == null) {
                    return regular();
                }
                origin.put(t, new int[]{Design.TEXT.ordinal(), Weight.REGULAR.ordinal(), 0});
                chatListPreview = t;
            }
            return chatListPreview;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Stage 26: «Жирный шрифт» (UIAccessibility.isBoldTextEnabled). На iOS Telegram рисует всё системным шрифтом,
    // и при включённом Bold Text UIKit сам отдаёт каждое начертание на ступень жирнее:
    // Regular → Semibold, Medium/Semibold → Bold, Bold → Heavy. Здесь то же самое. Запрошенный вес сохраняется
    // в origin, поэтому повторные запросы (смена Text/Display, Typeface.create(tf, BOLD)) не утяжеляют дважды.
    // Значение фиксируется на процесс: Typeface.DEFAULT и статические Paint создаются один раз при старте.
    // ---------------------------------------------------------------------------------------------

    private static volatile int boldTextState = -1;

    /** Включён ли «Жирный шрифт» в этом процессе (Настройки ▸ iOS UI или системный Bold text Android 12+). */
    public static boolean boldText() {
        int s = boldTextState;
        if (s < 0) {
            if (ApplicationLoader.applicationContext == null) {
                return false;
            }
            boolean v;
            try {
                v = IosConfig.boldText();
            } catch (Throwable e) {
                v = false;
            }
            s = v ? 1 : 0;
            boldTextState = s;
        }
        return s == 1;
    }

    /** Начертание, которое реально рисуется для запрошенного веса. */
    public static Weight effectiveWeight(Weight weight) {
        if (!boldText()) {
            return weight;
        }
        switch (weight) {
            case LIGHT:
                return Weight.MEDIUM;
            case REGULAR:
                return Weight.SEMIBOLD;
            case MEDIUM:
            case SEMIBOLD:
                return Weight.BOLD;
            case BOLD:
            case HEAVY:
            default:
                return Weight.HEAVY;
        }
    }

    public static Typeface get(Design design, Weight weight, boolean italic) {
        if (design == Design.ROUNDED) {
            italic = false;
        }
        final int fastIdx = (design.ordinal() * 12) + (weight.ordinal() * 2) + (italic ? 1 : 0);
        final Typeface hit = fastTable[fastIdx];
        if (hit != null) {
            return hit;
        }
        final Weight drawn = effectiveWeight(weight);
        final String path = assetPath(design, drawn, italic);
        final String key = path + "|" + weight.value + "|" + italic;
        synchronized (cache) {
            Typeface t = cache.get(key);
            if (t == null) {
                if (ApplicationLoader.applicationContext == null) {
                    // too early (static initialisers before Application.onCreate): don't cache the fallback
                    return Typeface.DEFAULT;
                }
                t = load(design, drawn, italic);
                if (t == null) {
                    t = Typeface.DEFAULT;
                } else {
                    origin.put(t, new int[]{design.ordinal(), weight.ordinal(), italic ? 1 : 0});
                }
                cache.put(key, t);
            }
            fastTable[fastIdx] = t;
            return t;
        }
    }

    /** SF Pro Rounded has no italic; iOS never requests one (Font.with(design: .round, traits:) is upright only). */
    private static String assetPath(Design design, Weight weight, boolean italic) {
        switch (design) {
            case ROUNDED:
                return DIR + "rounded_" + weight.file + ".otf";
            case MONO:
                return DIR + "mono_" + weight.file + (italic ? "_italic" : "") + ".otf";
            case DISPLAY:
                return DIR + "display_" + weight.file + (italic ? "_italic" : "") + ".otf";
            case TEXT:
            default:
                return "@font/sf_text_" + weight.file + (italic ? "_italic" : "");
        }
    }

    private static int textFontResId(Weight weight, boolean italic) {
        switch (weight) {
            case LIGHT: return italic ? org.telegram.messenger.R.font.sf_text_light_italic : org.telegram.messenger.R.font.sf_text_light;
            case MEDIUM: return italic ? org.telegram.messenger.R.font.sf_text_medium_italic : org.telegram.messenger.R.font.sf_text_medium;
            case SEMIBOLD: return italic ? org.telegram.messenger.R.font.sf_text_semibold_italic : org.telegram.messenger.R.font.sf_text_semibold;
            case BOLD: return italic ? org.telegram.messenger.R.font.sf_text_bold_italic : org.telegram.messenger.R.font.sf_text_bold;
            case HEAVY: return italic ? org.telegram.messenger.R.font.sf_text_heavy_italic : org.telegram.messenger.R.font.sf_text_heavy;
            case REGULAR:
            default: return italic ? org.telegram.messenger.R.font.sf_text_regular_italic : org.telegram.messenger.R.font.sf_text_regular;
        }
    }

    private static Typeface load(Design design, Weight weight, boolean italic) {
        // 32c UIB-31 + Phase 8 #17: SF Pro Text lives in res/font/sf_text_*.ttf.
        // Note: on API 26-28 openRawResourceFd().getFileDescriptor() points to the start of the APK
        // without offset/length, so use Font.Builder(Resources, resId) on API 29+ and ResourcesCompat below.
        if (design == Design.TEXT) {
            final int resId = textFontResId(weight, italic);
            try {
                final android.content.res.Resources res = ApplicationLoader.applicationContext.getResources();
                if (Build.VERSION.SDK_INT >= 29) {
                    final Font font = new Font.Builder(res, resId)
                            .setWeight(weight.value)
                            .setSlant(italic ? FontStyle.FONT_SLANT_ITALIC : FontStyle.FONT_SLANT_UPRIGHT)
                            .build();
                    return new Typeface.CustomFallbackBuilder(new FontFamily.Builder(font).build())
                            .setSystemFallback("sans-serif")
                            .setStyle(new FontStyle(weight.value, italic ? FontStyle.FONT_SLANT_ITALIC : FontStyle.FONT_SLANT_UPRIGHT))
                            .build();
                }
                return androidx.core.content.res.ResourcesCompat.getFont(ApplicationLoader.applicationContext, resId);
            } catch (Throwable e) {
                FileLog.e("IosFonts: failed to load R.font for " + weight + "/" + italic, e);
                try {
                    return androidx.core.content.res.ResourcesCompat.getFont(ApplicationLoader.applicationContext, resId);
                } catch (Throwable ignore) {
                    return null;
                }
            }
        }
        final String path = assetPath(design, weight, italic);
        try {
            final AssetManager assets = ApplicationLoader.applicationContext.getAssets();
            Typeface t;
            if (Build.VERSION.SDK_INT >= 26) {
                t = new Typeface.Builder(assets, path)
                        .setWeight(weight.value)
                        .setItalic(italic)
                        .build();
            } else {
                t = Typeface.createFromAsset(assets, path);
            }
            return t;
        } catch (Throwable e) {
            FileLog.e("IosFonts: failed to load " + path, e);
            return null;
        }
    }


    // ---------------------------------------------------------------------------------------------
    // Tracking (letter spacing), Apple HIG "iOS, iPadOS, visionOS tracking values"
    // ---------------------------------------------------------------------------------------------

    // {size pt, tracking in 1/1000 em}
    private static final int[][] TRACKING_SF_PRO = {
            {6, 41}, {7, 34}, {8, 26}, {9, 19}, {10, 12}, {11, 6}, {12, 0}, {13, -6}, {14, -11}, {15, -16},
            {16, -20}, {17, -26}, {18, -25}, {19, -24}, {20, -23}, {21, -18}, {22, -12}, {23, -4}, {24, 3},
            {25, 6}, {26, 8}, {27, 11}, {28, 14}, {29, 14}, {30, 14}, {31, 13}, {32, 13}, {33, 12}, {34, 12},
            {35, 11}, {36, 10}, {37, 10}, {38, 10}, {39, 10}, {40, 10}, {41, 9}, {42, 9}, {43, 9}, {44, 8},
            {45, 8}, {46, 8}, {47, 8}, {48, 8}, {49, 7}, {50, 7}, {51, 7}, {52, 6}, {53, 6}, {54, 6}, {56, 6},
            {58, 5}, {60, 4}, {62, 4}, {64, 4}, {66, 3}, {68, 2}, {70, 2}, {72, 2}, {76, 1}, {80, 0}, {96, 0}
    };

    private static final int[][] TRACKING_SF_PRO_ROUNDED = {
            {6, 87}, {7, 80}, {8, 72}, {9, 65}, {10, 58}, {11, 52}, {12, 46}, {13, 40}, {14, 35}, {15, 30},
            {16, 26}, {17, 22}, {18, 21}, {19, 20}, {20, 18}, {21, 17}, {22, 16}, {23, 16}, {24, 15}, {25, 14},
            {26, 14}, {27, 14}, {28, 13}, {29, 13}, {30, 12}, {31, 12}, {32, 12}, {33, 12}, {34, 12}, {35, 11},
            {36, 11}, {37, 10}, {38, 10}, {39, 10}, {40, 10}, {41, 10}, {42, 10}, {43, 9}, {44, 8}, {45, 8},
            {46, 8}, {47, 8}, {48, 8}, {49, 8}, {50, 7}, {51, 6}, {52, 6}, {53, 6}, {54, 6}, {56, 6}, {58, 4},
            {60, 4}, {62, 4}, {64, 3}, {66, 2}, {68, 2}, {70, 2}, {72, 2}, {76, 1}, {80, 0}, {96, 0}
    };

    /** Letter spacing in em (Paint#setLetterSpacing units) that iOS applies at this point size. */
    public static float trackingEm(Design design, float sizePt) {
        if (design == Design.MONO) {
            return 0f;
        }
        // Stage 27 (#47): SF Pro Display carries its own 'trak' table (track 0: 17pt +45/2048, 20pt +37, 28pt +26 ...),
        // identical to the SF Pro Rounded HIG table. The HIG "SF Pro" values for 20–27 pt (−23‰ at 20 pt) belong to the
        // variable font's intermediate optical sizes; on the static Display cut (≈10% narrower than Text) they made
        // every 20–27 pt title visibly squeezed (−45‰ vs CoreText). Text (< 20 pt) keeps the HIG values — they match
        // the App Store 13.3 screenshots (Regular 15 −24‰, Medium 16 −20‰ measured on text_*.ttf).
        final int[][] table = (design == Design.ROUNDED || design == Design.DISPLAY) ? TRACKING_SF_PRO_ROUNDED : TRACKING_SF_PRO;
        float em = 0f;
        if (sizePt <= table[0][0]) {
            em = table[0][1] / 1000f;
        } else {
            for (int i = 1; i < table.length; i++) {
                if (sizePt <= table[i][0]) {
                    final float x0 = table[i - 1][0], x1 = table[i][0];
                    final float y0 = table[i - 1][1], y1 = table[i][1];
                    em = (y0 + (y1 - y0) * (sizePt - x0) / (x1 - x0)) / 1000f;
                    break;
                }
            }
        }
        if (design == Design.TEXT && em < 0f) {
            // #54: the HIG values are relative to the variable SF (optical sizes, wider text cut at 17 pt); on the static
            // SF Pro Text they gave −35…−45‰ of visible squeeze (measured on device screenshots, the Bold Text rows),
            // while untracked rows looked right next to them. A third of the HIG value keeps iOS density without it.
            em *= TEXT_TRACKING_FACTOR;
        }
        return em;
    }

    /**
     * #54: share of the (negative) HIG tracking applied to SF Pro Text. 1 = HIG as is (matches original
     * iOSgram tight SF Pro tracking reference).
     */
    public static final float TEXT_TRACKING_FACTOR = 1f;

    // ---------------------------------------------------------------------------------------------
    // Paint helpers: one call reproduces Font.xxx(size) of Telegram iOS
    // ---------------------------------------------------------------------------------------------

    /** Equivalent of iOS `Font.<weight>(sizePt)`: typeface (Text/Display), size and tracking. */
    public static void apply(Paint paint, float sizePt, Weight weight) {
        apply(paint, sizePt, null, weight, false);
    }

    public static void apply(Paint paint, float sizePt, Weight weight, boolean italic) {
        apply(paint, sizePt, null, weight, italic);
    }

    /** design == null means the default system design (Text/Display chosen by size). */
    public static void apply(Paint paint, float sizePt, Design design, Weight weight, boolean italic) {
        final Design d = resolve(design, sizePt);
        paint.setTypeface(get(d, weight, italic));
        paint.setTextSize(AndroidUtilities.dpf2(sizePt));
        paint.setLetterSpacing(trackingEm(d, sizePt));
    }

    /** Re-applies the right optical size and tracking to a paint whose size was set elsewhere (px). */
    public static void track(Paint paint) {
        final float sizePt = paint.getTextSize() / AndroidUtilities.density;
        paint.setLetterSpacing(trackingEm(sizePt >= DISPLAY_SIZE_THRESHOLD ? Design.DISPLAY : Design.TEXT, sizePt));
    }

    /** Same as {@link #apply(Paint, float, Weight)} for TextViews. */
    public static void apply(android.widget.TextView view, float sizePt, Weight weight) {
        final Design d = resolve(null, sizePt);
        view.setTypeface(get(d, weight, false));
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizePt);
        view.setLetterSpacing(trackingEm(d, sizePt));
    }

    private static Design resolve(Design design, float sizePt) {
        if (design == null || design == Design.TEXT || design == Design.DISPLAY) {
            return sizePt >= DISPLAY_SIZE_THRESHOLD ? Design.DISPLAY : Design.TEXT;
        }
        return design;
    }

    // ---------------------------------------------------------------------------------------------
    // Legacy Android assets -> SF equivalents (AndroidUtilities.getTypeface)
    // ---------------------------------------------------------------------------------------------

    /**
     * Maps the Roboto assets used across the Android client onto the SF faces Telegram iOS uses for the same roles.
     * Returns null for assets that have no iOS counterpart and stay as they are (Merriweather serif for Instant View,
     * Roboto Condensed of the photo editor, the gram currency glyphs).
     */
    public static Typeface forLegacyAsset(String assetPath) {
        if (assetPath == null) {
            return null;
        }
        switch (assetPath) {
            case "fonts/rmedium.ttf":
                return get(Design.TEXT, Weight.SEMIBOLD, false);
            case "fonts/rmediumitalic.ttf":
                return get(Design.TEXT, Weight.SEMIBOLD, true);
            case "fonts/ritalic.ttf":
                return get(Design.TEXT, Weight.REGULAR, true);
            case "fonts/rextrabold.ttf":
                return get(Design.DISPLAY, Weight.BOLD, false);
            case "fonts/rmono.ttf":
            case "fonts/rmono_var.ttf":
                return get(Design.MONO, Weight.REGULAR, false);
            default:
                return null;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Global default: SF Pro Text becomes the app's default typeface
    // ---------------------------------------------------------------------------------------------

    private static boolean installed;
    private static boolean hiddenApiExempt;
    /** SF Pro Text as one multi-weight family (API 29+): platform style/weight requests pick real faces. */
    private static Typeface familyText;

    /**
     * Makes SF Pro the default typeface of the whole process, so every Paint/TextView that never sets a typeface
     * (most of the Android client) renders SF Pro Text, and "sans-serif*" lookups resolve to SF.
     * Must run before the first view is inflated (ApplicationLoader.onCreate).
     */
    public static synchronized void install() {
        if (installed) {
            return;
        }
        installed = true;
        // Android 9+ hides Typeface internals (sDefaults, sSystemFontMap, setDefault) from apps; lift the
        // restriction for this process (LSPosed HiddenApiBypass). The bytecode pinning works without it.
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                hiddenApiExempt = org.lsposed.hiddenapibypass.HiddenApiBypass.addHiddenApiExemptions("Landroid/graphics/Typeface;", "Landroid/graphics/fonts/");
            } catch (Throwable e) {
                FileLog.e("IosFonts: hidden api exemption failed", e);
            }
        } else {
            hiddenApiExempt = true;
        }
        try {
            final Typeface regular = get(Design.TEXT, Weight.REGULAR, false);
            final Typeface bold = get(Design.TEXT, Weight.BOLD, false);
            final Typeface italic = get(Design.TEXT, Weight.REGULAR, true);
            final Typeface boldItalic = get(Design.TEXT, Weight.BOLD, true);

            // A real multi-weight family where the platform allows it (API 29+), so that
            // Typeface.create(DEFAULT, 600, false) picks SF Pro Text Semibold rather than faking it.
            Typeface family = Build.VERSION.SDK_INT >= 29 ? buildFamily(Design.TEXT) : null;
            final Typeface base = family != null ? family : regular;
            if (family != null) {
                familyText = family;
                synchronized (cache) {
                    origin.put(family, new int[]{Design.TEXT.ordinal(), Weight.REGULAR.ordinal(), 0});
                }
            }
            if (base != Typeface.DEFAULT) {
                sfRegular = base;
            }
            final Typeface baseBold = family != null ? Typeface.create(family, Typeface.BOLD) : bold;
            final Typeface baseItalic = family != null ? Typeface.create(family, Typeface.ITALIC) : italic;
            final Typeface baseBoldItalic = family != null ? Typeface.create(family, Typeface.BOLD_ITALIC) : boldItalic;

            setStaticField("DEFAULT", base);
            setStaticField("SANS_SERIF", base);
            setStaticField("DEFAULT_BOLD", baseBold);
            setStaticField("sDefaults", new Typeface[]{base, baseBold, baseItalic, baseBoldItalic});

            replaceInSystemFontMap("sans-serif", base);
            replaceInSystemFontMap("sans-serif-medium", family != null ? Typeface.create(family, 500, false) : get(Design.TEXT, Weight.MEDIUM, false));
            replaceInSystemFontMap("sans-serif-light", family != null ? Typeface.create(family, 300, false) : get(Design.TEXT, Weight.LIGHT, false));
            replaceInSystemFontMap("sans-serif-black", family != null ? Typeface.create(family, 800, false) : get(Design.TEXT, Weight.HEAVY, false));
            replaceInSystemFontMap("system-ui", base);
            replaceInSystemFontMap("monospace", get(Design.MONO, Weight.REGULAR, false));

            // Native default used by every new Paint without a typeface.
            try {
                Method setDefault = Typeface.class.getDeclaredMethod("setDefault", Typeface.class);
                setDefault.setAccessible(true);
                setDefault.invoke(null, base);
            } catch (Throwable e) {
                if (BuildVars.LOGS_ENABLED) {
                    FileLog.e("IosFonts: setDefault unavailable", e);
                }
            }
        } catch (Throwable e) {
            FileLog.e("IosFonts: install failed", e);
        }
        // Theme layer (API 26+): android:fontFamily=@font/ios_sf_text on every activity theme. Needs no reflection.
        try {
            final android.content.Context ctx = ApplicationLoader.applicationContext;
            ctx.getTheme().applyStyle((boldText() ? org.telegram.messenger.R.style.IosFontOverlayBold : org.telegram.messenger.R.style.IosFontOverlay), true);
            if (ctx instanceof android.app.Application) {
                ((android.app.Application) ctx).registerActivityLifecycleCallbacks(new ThemeFontCallbacks());
            }
        } catch (Throwable e) {
            FileLog.e("IosFonts: theme overlay failed", e);
        }
        // FileLog is not initialised yet at this point of ApplicationLoader.onCreate
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            if (BuildVars.LOGS_ENABLED) {
                FileLog.d(diagnostics());
            }
        });
    }

    private static final class ThemeFontCallbacks implements android.app.Application.ActivityLifecycleCallbacks {
        private static void apply(android.app.Activity activity) {
            try {
                activity.getTheme().applyStyle((boldText() ? org.telegram.messenger.R.style.IosFontOverlayBold : org.telegram.messenger.R.style.IosFontOverlay), true);
            } catch (Throwable ignore) {
            }
        }

        @Override
        public void onActivityPreCreated(android.app.Activity activity, android.os.Bundle savedInstanceState) {
            apply(activity);
        }

        @Override
        public void onActivityCreated(android.app.Activity activity, android.os.Bundle savedInstanceState) {
            apply(activity);
        }

        @Override public void onActivityStarted(android.app.Activity activity) { }
        @Override public void onActivityResumed(android.app.Activity activity) { }
        @Override public void onActivityPaused(android.app.Activity activity) { }
        @Override public void onActivityStopped(android.app.Activity activity) { }
        @Override public void onActivitySaveInstanceState(android.app.Activity activity, android.os.Bundle outState) { }
        @Override public void onActivityDestroyed(android.app.Activity activity) { }
    }

    private static Typeface buildFamily(Design design) {
        if (Build.VERSION.SDK_INT < 29) {
            return null;
        }
        try {
            final AssetManager assets = ApplicationLoader.applicationContext.getAssets();
            final android.content.res.Resources res = ApplicationLoader.applicationContext.getResources();
            FontFamily.Builder builder = null;
            // 33e: only the 4 core weights go into the family (smaller zygote/heap footprint);
            // italics exist only for REGULAR and SEMIBOLD.
            for (Weight w : CORE_FAMILY_WEIGHTS) {
                for (int s = 0; s < 2; s++) {
                    final boolean it = s == 1;
                    if (it && w != Weight.REGULAR && w != Weight.SEMIBOLD) continue;
                    // Phase 8 #17: Design.TEXT moved from assets/ to res/font/sf_text_*.ttf — assetPath() returns
                    // "@font/..." which previously threw FileNotFoundException in Font.Builder(assets, ...) and
                    // left system default text falling back to thin/condensed Roboto!
                    final Weight eff = effectiveWeight(w);
                    final Font.Builder fb = design == Design.TEXT
                            ? new Font.Builder(res, textFontResId(eff, it))
                            : new Font.Builder(assets, assetPath(design, eff, it));
                    final Font font = fb
                            .setWeight(w.value)
                            .setSlant(it ? FontStyle.FONT_SLANT_ITALIC : FontStyle.FONT_SLANT_UPRIGHT)
                            .build();
                    if (builder == null) {
                        builder = new FontFamily.Builder(font);
                    } else {
                        builder.addFont(font);
                    }
                }
            }
            return new Typeface.CustomFallbackBuilder(builder.build())
                    .setSystemFallback("sans-serif")
                    .setStyle(new FontStyle(FontStyle.FONT_WEIGHT_NORMAL, FontStyle.FONT_SLANT_UPRIGHT))
                    .build();
        } catch (Throwable e) {
            FileLog.e("IosFonts: family build failed", e);
            return null;
        }
    }

    private static void setStaticField(String name, Object value) {
        try {
            Field f = Typeface.class.getDeclaredField(name);
            f.setAccessible(true);
            f.set(null, value);
        } catch (Throwable e) {
            if (BuildVars.LOGS_ENABLED) {
                FileLog.e("IosFonts: cannot set Typeface." + name, e);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void replaceInSystemFontMap(String name, Typeface typeface) {
        try {
            Field f = Typeface.class.getDeclaredField("sSystemFontMap");
            f.setAccessible(true);
            Map<String, Typeface> map = (Map<String, Typeface>) f.get(null);
            if (map == null) {
                return;
            }
            try {
                map.put(name, typeface);
            } catch (UnsupportedOperationException immutable) {
                Map<String, Typeface> copy = new HashMap<>(map);
                copy.put(name, typeface);
                f.set(null, copy);
            }
        } catch (Throwable e) {
            if (BuildVars.LOGS_ENABLED) {
                FileLog.e("IosFonts: cannot patch sSystemFontMap[" + name + "]", e);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Build-time pinning: called from bytecode rewritten by buildSrc/.../ios/IosFontTransform.kt.
    // Every `new Paint()`, `Typeface.DEFAULT`, `Typeface.create("sans-serif-medium", …)` … of the app ends up here,
    // so SF Pro is used even where the reflection in install() is blocked.
    // ---------------------------------------------------------------------------------------------

    public static final boolean PIN_IN_BYTECODE = true;

    private static volatile Typeface sfRegular;

    private static Typeface sfRegular() {
        Typeface t = sfRegular;
        if (t == null) {
            if (ApplicationLoader.applicationContext == null) {
                return null;
            }
            t = get(Design.TEXT, Weight.REGULAR, false);
            if (t != Typeface.DEFAULT || installed) {
                sfRegular = t;
            }
        }
        return t;
    }

    /** After `new Paint(...)` / `new TextPaint(...)` and in the constructor of direct Paint subclasses. */
    public static void onNewPaint(Paint paint) {
        if (paint != null && paint.getTypeface() == null) {
            final Typeface t = sfRegular();
            if (t != null) {
                paint.setTypeface(t);
            }
        }
        subpixel(paint);
    }

    /**
     * Stage 27 (#47): CoreText positions glyphs with fractional advances; Skia without SUBPIXEL_TEXT_FLAG rounds every
     * advance to whole pixels, which with negative tracking makes SF look uneven and "squeezed".
     */
    private static void subpixel(Paint paint) {
        if (paint != null) {
            final int f = paint.getFlags();
            final int want = f | Paint.SUBPIXEL_TEXT_FLAG;
            if (f != want) {
                paint.setFlags(want);
            }
        }
    }

    /** Paint.setTypeface(x): null ("platform default") means SF Pro Text. */
    public static Typeface paintSetTypeface(Paint paint, Typeface typeface) {
        if (paint == null) {
            return typeface;
        }
        if (typeface == null) {
            typeface = sfRegular();
        }
        // Pre-resolve optical size (TEXT vs DISPLAY >= 20pt) BEFORE touching native Paint.setTypeface,
        // so we never flip SkFont::fTypeface from DISPLAY -> TEXT -> DISPLAY on live shared paints,
        // and skip native PaintGlue::setTypeface completely when the Typeface instance is unchanged.
        final float curPx = paint.getTextSize();
        if (AUTO_TRACKING && typeface != null && curPx > 0f) {
            final int[] o = originOf(typeface);
            if (o != null) {
                final Design d = Design.values()[o[0]];
                if (d == Design.TEXT || d == Design.DISPLAY) {
                    final float density = AndroidUtilities.density > 0 ? AndroidUtilities.density : 1f;
                    final Design want = (curPx / density) >= DISPLAY_SIZE_THRESHOLD ? Design.DISPLAY : Design.TEXT;
                    if (want != d && !(want == Design.TEXT && typeface == familyText)) {
                        final Typeface swapped = get(want, Weight.values()[o[1]], o[2] == 1);
                        if (swapped != Typeface.DEFAULT) {
                            typeface = swapped;
                        }
                    }
                }
            }
        }
        final Typeface cur = paint.getTypeface();
        final Typeface r = (cur == typeface) ? cur : paint.setTypeface(typeface);
        subpixel(paint);
        if (AUTO_TRACKING) {
            autoTrack(paint, curPx, curPx);
        }
        return r;
    }

    // ---------------------------------------------------------------------------------------------
    // Stage 14: автоматический трекинг и оптический размер, как делает CoreText на iOS.
    // На iOS SF Pro сам применяет таблицу 'trak' (−0.43 pt при 17 pt и т.д.) и переключается на Display от 20 pt;
    // Android 'trak' не поддерживает, поэтому без этого SF выглядит «разреженным» и непривычным.
    // Байткод-трансформ перенаправляет Paint/TextPaint.setTextSize(float) и TextView.setTextSize(..) сюда.
    // ---------------------------------------------------------------------------------------------

    public static final boolean AUTO_TRACKING = true;

    /** Оригинал (design, weight, italic) для наших шрифтов, иначе null. */
    private static int[] originOf(Typeface t) {
        if (t == null) {
            return null;
        }
        synchronized (cache) {
            return origin.get(t);
        }
    }

    /**
     * Ставит трекинг HIG для размера и Text/Display по порогу 20 pt, если шрифт — наш SF и letterSpacing не задан
     * явно (0 или наше прежнее авто-значение для старого размера).
     */
    private static void autoTrack(Paint paint, float oldPx, float newPx) {
        final Typeface tf = paint.getTypeface();
        final int[] o = originOf(tf);
        if (o == null) {
            return;
        }
        final Design design = Design.values()[o[0]];
        if (design == Design.MONO) {
            return;
        }
        final float density = AndroidUtilities.density > 0 ? AndroidUtilities.density : 1f;
        final float oldPt = oldPx / density, newPt = newPx / density;
        final float ls = paint.getLetterSpacing();
        if (ls != 0f && Math.abs(ls - trackingEm(design, oldPt)) > 0.0005f && Math.abs(ls - trackingEm(design, newPt)) > 0.0005f) {
            return; // задан вручную
        }
        Design target = design;
        if (design == Design.TEXT || design == Design.DISPLAY) {
            target = newPt >= DISPLAY_SIZE_THRESHOLD ? Design.DISPLAY : Design.TEXT;
            if (target != design && !(target == Design.TEXT && tf == familyText)) {
                final Typeface swapped = get(target, Weight.values()[o[1]], o[2] == 1);
                if (swapped != Typeface.DEFAULT) {
                    if (paint.getTypeface() != swapped) {
                        paint.setTypeface(swapped);
                    }
                } else {
                    target = design;
                }
            }
        }
        final float em;
        final String feat = paint.getFontFeatureSettings();
        if (feat != null && feat.contains("tnum") && target == Design.TEXT) {
            em = -0.032f; // 33e: tabular digits (timers/counters) keep iOS monospaced-digit tracking
        } else {
            em = trackingEm(target, newPt);
        }
        if (ls != em) {
            paint.setLetterSpacing(em);
        }
    }

    /** Paint.setTextSize(px) / TextPaint.setTextSize(px). */
    public static void paintSetTextSize(Paint paint, float px) {
        if (paint == null) {
            return;
        }
        final float old = paint.getTextSize();
        if (Math.abs(old - px) > 0.0005f) {
            paint.setTextSize(px);
        }
        if (AUTO_TRACKING) {
            autoTrack(paint, old, px);
        }
    }

    /** TextView.setTextSize(unit, size). */
    public static void textViewSetTextSize(android.widget.TextView view, int unit, float size) {
        final float old = view.getTextSize();
        view.setTextSize(unit, size);
        subpixel(view.getPaint());
        if (AUTO_TRACKING) {
            textViewTrack(view, old);
        }
    }

    /** TextView.setTextSize(sp). */
    public static void textViewSetTextSize(android.widget.TextView view, float size) {
        final float old = view.getTextSize();
        view.setTextSize(size);
        subpixel(view.getPaint());
        if (AUTO_TRACKING) {
            textViewTrack(view, old);
        }
    }

    /** TextView.setTypeface(tf). */
    public static void textViewSetTypeface(android.widget.TextView view, Typeface tf) {
        view.setTypeface(tf == null ? sfRegular() : tf);
        subpixel(view.getPaint());
        if (AUTO_TRACKING) {
            textViewTrack(view, view.getTextSize());
        }
    }

    private static void textViewTrack(android.widget.TextView view, float oldPx) {
        final Typeface tf = view.getTypeface();
        final int[] o = originOf(tf);
        if (o == null) {
            return;
        }
        final Design design = Design.values()[o[0]];
        if (design == Design.MONO) {
            return;
        }
        final float density = AndroidUtilities.density > 0 ? AndroidUtilities.density : 1f;
        final float oldPt = oldPx / density, newPt = view.getTextSize() / density;
        final float ls = view.getLetterSpacing();
        if (ls != 0f && Math.abs(ls - trackingEm(design, oldPt)) > 0.0005f && Math.abs(ls - trackingEm(design, newPt)) > 0.0005f) {
            return;
        }
        Design target = design;
        if (design == Design.TEXT || design == Design.DISPLAY) {
            target = newPt >= DISPLAY_SIZE_THRESHOLD ? Design.DISPLAY : Design.TEXT;
            if (target != design && !(target == Design.TEXT && tf == familyText)) {
                final Typeface swapped = get(target, Weight.values()[o[1]], o[2] == 1);
                if (swapped != Typeface.DEFAULT) {
                    view.setTypeface(swapped);
                } else {
                    target = design;
                }
            }
        }
        final float em = trackingEm(target, newPt);
        if (ls != em) {
            view.setLetterSpacing(em);
        }
    }

    /**
     * #60 (29m): «Жирный шрифт» did not reach text drawn with static Paints that never set a typeface (time in the
     * bubbles, service lines, counters): give every such Paint field of {@code holder} the SF Regular of this process
     * (one step heavier with Bold Text), instead of relying on the native default typeface.
     */
    /** #60 (29m): an anti-aliased TextPaint that carries SF Regular when «Жирный шрифт» is on (otherwise no typeface). */
    public static android.text.TextPaint boldTextPaint() {
        final android.text.TextPaint p = new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        if (boldText()) {
            p.setTypeface(regular());
        }
        return p;
    }

    private static final Map<Class<?>, Field[]> staticPaintFieldsCache = new HashMap<>();

    public static void pinNullTypefaces(Class<?> holder) {
        if (holder == null || ApplicationLoader.applicationContext == null) {
            return;
        }
        final Typeface regular = get(Design.TEXT, Weight.REGULAR, false);
        if (regular == null || regular == Typeface.DEFAULT) {
            return;
        }
        Field[] paintFields;
        synchronized (staticPaintFieldsCache) {
            paintFields = staticPaintFieldsCache.get(holder);
            if (paintFields == null) {
                final java.util.ArrayList<Field> list = new java.util.ArrayList<>();
                for (Field f : holder.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())
                        && android.graphics.Paint.class.isAssignableFrom(f.getType())) {
                        try {
                            f.setAccessible(true);
                            list.add(f);
                        } catch (Throwable ignore) {
                        }
                    }
                }
                paintFields = list.toArray(new Field[0]);
                staticPaintFieldsCache.put(holder, paintFields);
            }
        }
        synchronized (holder) {
            final boolean isBold = boldText();
            for (Field f : paintFields) {
                try {
                    final android.graphics.Paint p = (android.graphics.Paint) f.get(null);
                    if (p == null) {
                        continue;
                    }
                    final Typeface cur = p.getTypeface();
                    if (cur == null || cur == Typeface.DEFAULT || (cur == familyText && isBold)) {
                        if (cur != regular) {
                            p.setTypeface(regular);
                        }
                    }
                } catch (Throwable ignore) {
                }
            }
        }
    }

    public static Typeface typefaceDefault() {
        final Typeface t = sfRegular();
        return t != null ? t : Typeface.DEFAULT;
    }

    public static Typeface typefaceSansSerif() {
        final Typeface t = sfRegular();
        return t != null ? t : Typeface.SANS_SERIF;
    }

    public static Typeface typefaceDefaultBold() {
        return ApplicationLoader.applicationContext != null ? get(Design.TEXT, Weight.BOLD, false) : Typeface.DEFAULT_BOLD;
    }

    public static Typeface typefaceMonospace() {
        return ApplicationLoader.applicationContext != null ? get(Design.MONO, Weight.REGULAR, false) : Typeface.MONOSPACE;
    }

    private static Weight nearestWeight(int w) {
        if (w < 350) return Weight.LIGHT;
        if (w < 450) return Weight.REGULAR;
        if (w < 550) return Weight.MEDIUM;
        if (w < 650) return Weight.SEMIBOLD;
        if (w < 750) return Weight.BOLD;
        return Weight.HEAVY;
    }

    private static boolean isPlatformSans(Typeface t) {
        return t == null || t == Typeface.DEFAULT || t == Typeface.SANS_SERIF || t == Typeface.DEFAULT_BOLD;
    }

    /** Typeface.defaultFromStyle(style). */
    public static Typeface defaultFromStyle(int style) {
        return createFromFamily(null, style);
    }

    /** Typeface.create(String familyName, int style). */
    public static Typeface createFromName(String familyName, int style) {
        if (ApplicationLoader.applicationContext == null) {
            return Typeface.create(familyName, style);
        }
        final String f = familyName == null ? "sans-serif" : familyName.toLowerCase(java.util.Locale.ROOT);
        Design design = Design.TEXT;
        Weight weight;
        switch (f) {
            case "sans-serif":
            case "system-ui":
            case "roboto":
            case "arial":
            case "helvetica":
            case "verdana":
            case "tahoma":
                weight = Weight.REGULAR;
                break;
            case "sans-serif-thin":
            case "sans-serif-light":
                weight = Weight.LIGHT;
                break;
            case "sans-serif-medium":
                weight = Weight.MEDIUM;
                break;
            case "sans-serif-black":
                weight = Weight.HEAVY;
                break;
            case "monospace":
            case "sans-serif-monospace":
            case "courier":
                design = Design.MONO;
                weight = Weight.REGULAR;
                break;
            default:
                // serif, sans-serif-condensed, cursive, casual… have no iOS counterpart here
                return Typeface.create(familyName, style);
        }
        return styled(design, weight, false, style);
    }

    /** Typeface.create(Typeface family, int style). */
    public static Typeface createFromFamily(Typeface family, int style) {
        if (ApplicationLoader.applicationContext == null) {
            return Typeface.create(family, style);
        }
        final int[] o;
        synchronized (cache) {
            o = family == null ? null : origin.get(family);
        }
        if (o != null) {
            return styled(Design.values()[o[0]], Weight.values()[o[1]], o[2] == 1, style);
        }
        if (isPlatformSans(family)) {
            return styled(Design.TEXT, family == Typeface.DEFAULT_BOLD ? Weight.BOLD : Weight.REGULAR, false, style);
        }
        if (family == Typeface.MONOSPACE) {
            return styled(Design.MONO, Weight.REGULAR, false, style);
        }
        return Typeface.create(family, style);
    }

    /** Typeface.create(Typeface family, int weight, boolean italic) (API 28). */
    public static Typeface createFromFamilyWeight(Typeface family, int weight, boolean italic) {
        if (ApplicationLoader.applicationContext != null) {
            final int[] o;
            synchronized (cache) {
                o = family == null ? null : origin.get(family);
            }
            if (o != null) {
                return get(Design.values()[o[0]], nearestWeight(weight), italic);
            }
            if (isPlatformSans(family)) {
                return get(Design.TEXT, nearestWeight(weight), italic);
            }
            if (family == Typeface.MONOSPACE) {
                return get(Design.MONO, nearestWeight(weight), italic);
            }
        }
        if (Build.VERSION.SDK_INT >= 28) {
            return Typeface.create(family, weight, italic);
        }
        return Typeface.create(family, (weight >= 600 ? Typeface.BOLD : 0) | (italic ? Typeface.ITALIC : 0));
    }

    /**
     * Android style semantics on an SF face: BOLD adds 300 to the weight (at least Bold, at most Heavy,
     * like the platform's font-weight adjustment); ITALIC switches the slant; NORMAL keeps the face as is.
     */
    private static Typeface styled(Design design, Weight weight, boolean italic, int style) {
        Weight w = weight;
        if ((style & Typeface.BOLD) != 0) {
            w = nearestWeight(Math.max(Weight.BOLD.value, Math.min(Weight.HEAVY.value, weight.value + 300)));
        }
        final boolean it = italic || (style & Typeface.ITALIC) != 0;
        return get(design, w, it);
    }

    // ---------------------------------------------------------------------------------------------
    // Self-check: logs which pinning layers are active (FileLog), so a device log tells what the OEM allowed.
    // ---------------------------------------------------------------------------------------------

    public static String diagnostics() {
        final StringBuilder sb = new StringBuilder("IosFonts:");
        try {
            final Typeface sf = get(Design.TEXT, Weight.REGULAR, false);
            sb.append(" sfLoaded=").append(sf != Typeface.DEFAULT || installed);
            sb.append(" bytecode=").append(PIN_IN_BYTECODE);
            sb.append(" hiddenApiExempt=").append(hiddenApiExempt);
            Typeface def = null;
            try {
                Field f = Typeface.class.getDeclaredField("DEFAULT");
                def = (Typeface) f.get(null);
            } catch (Throwable ignore) {
            }
            final boolean defInOrigin;
            synchronized (cache) {
                defInOrigin = def != null && origin.containsKey(def);
            }
            sb.append(" DEFAULT=sf:").append(def != null && (def == sf || defInOrigin || def == familyText));
            Typeface nativeDefault = null;
            try {
                Field f = Typeface.class.getDeclaredField("sDefaultTypeface");
                f.setAccessible(true);
                nativeDefault = (Typeface) f.get(null);
            } catch (Throwable ignore) {
            }
            final boolean natInOrigin;
            synchronized (cache) {
                natInOrigin = nativeDefault != null && origin.containsKey(nativeDefault);
            }
            sb.append(" sDefaultTypeface=sf:").append(nativeDefault != null && (nativeDefault == sf || nativeDefault == familyText || natInOrigin));
        } catch (Throwable e) {
            sb.append(" error=").append(e);
        }
        return sb.toString();
    }
}
