package org.telegram.ui.ios;

import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.ColorMatrix;
import android.graphics.Path;
import android.graphics.RectF;

import androidx.annotation.ColorInt;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProvider;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProviderBuilder;

/**
 * Telegram-iOS glass, reproduced on top of the Android glass engine (utils/glass + blur3).
 *
 * Source of every value: submodules/TelegramUI/Components/GlassBackgroundComponent/Sources/
 *   GlassBackgroundComponent.swift  (TintColor, legacy foreground image, legacy shadow image)
 *   LegacyGlassView.swift           (backdrop filters: colour matrix + gaussian blur, glass mesh displacement)
 *   ../MeshTransform/Sources/GenerateMesh.swift (computeDisplacement / edgeBoost / displacement bezier)
 *
 * Telegram-iOS has two glass renderers:
 *   - iOS 26+: UIKit's UIGlassEffect(.regular / .clear) with a tint (TintColor.nativeEffect). UIKit internals are not
 *     public, so this one cannot be reproduced exactly.
 *   - before iOS 26, and with GlassBackgroundView.useCustomGlassImpl: "legacy" glass, fully defined in the sources:
 *     backdrop = colour matrix -> blur(2) -> mesh displacement (20 pt lens at the edge), foreground = fill + 0.8 pt rim,
 *     two soft outer shadows. This is what Android draws (see liquid_glass_shader / ios_glass_shader.agsl).
 * The difference is listed in research/design-system/MISMATCHES.md.
 */
public final class IosGlass {

    private IosGlass() {
    }

    /** Master switch: iOS glass providers and the iOS lens profile in LiquidGlassEffect. */
    public static boolean ENABLED = true;

    // ---------------------------------------------------------------- lens (LegacyGlassView.update)

    /** displacementMagnitudePoints */
    public static final float LENS_DISPLACEMENT_PT = 20f;
    /** edgeDistance: min(12, cornerRadius) */
    public static final float LENS_EDGE_DISTANCE_MAX_PT = 12f;
    /** outerEdgeDistance: extra boost (up to x1.5, smoothstep) in the outermost 2 pt */
    public static final float LENS_OUTER_EDGE_PT = 2f;
    /** mesh inset: the mesh maps the content 1 pt beyond each side (insetPoints = -1) */
    public static final float LENS_OVERSCAN_PT = 1f;
    /** DisplacementBezier(x1, y1, x2, y2) */
    public static final float[] LENS_BEZIER = {0.816137566137566f, 0.20502645502645533f, 0.5806878306878306f, 0.873015873015873f};

    /** Gaussian blur inputRadius of the backdrop: .normal 2, .clear 2 (6 on devices that are not graphically capable). */
    public static final float BLUR_RADIUS_PT = 2f;

    /**
     * CAColorMatrix of the .normal style (row-major 4x5, offsets in 0…1). Applied before the blur; .clear has no matrix.
     * "inputBackdropAware = true" has no public definition; it is ignored here (listed as a mismatch).
     */
    public static final float[] COLOR_MATRIX = {
        2.6705f, -1.1087999f, -0.1117f, 0.0f, 0.049999997f,
        -0.3295f, 1.8914f, -0.111899994f, 0.0f, 0.049999997f,
        -0.3297f, -1.1084f, 2.8881f, 0.0f, 0.049999997f,
        0.0f, 0.0f, 0.0f, 1.0f, 0.0f
    };

    /** {@link #COLOR_MATRIX} as an Android ColorMatrix (offsets scaled to 0…255). */
    public static ColorMatrix colorMatrix() {
        float[] m = COLOR_MATRIX.clone();
        for (int row = 0; row < 4; row++) {
            m[row * 5 + 4] *= 255f;
        }
        return new ColorMatrix(m);
    }

    // ---------------------------------------------------------------- tint (TintColor)

    public enum Kind {PANEL, UNTINTED, CLEAR, CUSTOM_DEFAULT, CUSTOM_CLEAR}

    /** Native (iOS 26) tint colour of UIGlassEffect, TintColor.nativeEffect(isDark:). 0 = no tint. */
    @ColorInt
    public static int nativeTint(Kind kind, boolean isDark, @ColorInt int custom) {
        switch (kind) {
            case PANEL:
                return isDark ? 0x06FFFFFF /* white 0.025 */ : 0x1AFFFFFF /* white 0.1 */;
            case CLEAR:
                return isDark ? 0x47000000 /* black 0.28 */ : 0;
            case CUSTOM_DEFAULT:
            case CUSTOM_CLEAR:
                return custom;
            default:
                return 0;
        }
    }

    /** Legacy foreground fill (GlassBackgroundView.update, foregroundView branch). */
    @ColorInt
    public static int legacyFill(Kind kind, boolean isDark, @ColorInt int custom) {
        switch (kind) {
            case PANEL:
            case UNTINTED:
                // dark: white mixed with black (alpha 1 - 0.11) -> white 0.11, alpha 0.85; light: white 0.7
                return isDark ? 0xD91C1C1C : 0xB3FFFFFF;
            case CLEAR:
                return 0x00FFFFFF;
            default:
                return custom;
        }
    }

    /** Плотность «легибилити»-слоя линзы (0 — выключен). */
    public static final float LEGIBILITY_STRENGTH = 0.35f;
    /** #54: отрицательное значение — усиление насыщенности фона (iOS vibrancy: цветное под стеклом видно ярче). */
    public static final float LEGIBILITY_CHROMA = -0.35f;

    /**
     * #53: параметры адаптивной читаемости для ios_glass_shader по заливке стекла: тёмная заливка — подписи белые,
     * светлая — чёрные; без заливки (стекло над медиа) — только приглушение цвета.
     */
    public static float[] legibility(@ColorInt int fill) {
        final int a = android.graphics.Color.alpha(fill);
        if (a < 4) {
            return new float[]{1f, 0f, LEGIBILITY_CHROMA * 0.5f};
        }
        final double lum = androidx.core.graphics.ColorUtils.calculateLuminance(fill | 0xFF000000);
        return new float[]{lum < 0.5 ? 1f : 0f, LEGIBILITY_STRENGTH, LEGIBILITY_CHROMA};
    }

    /**
     * #53: заливка раскрытого меню из стеклянной кнопки (⋯ в шапке): у iOS меню — плотное стекло, подписи читаются над
     * любым содержимым; кнопочная заливка (0.35) для панели со строками текста слишком прозрачна.
     */
    @ColorInt
    public static int menuFill(boolean isDark) {
        // #71 L9: every menu has the tint of the chat avatar menu (contextMenu token, ≤ 68 %),
        // neutralized when dark theme token is blue-tinted (NIGHT_TINTED 0xC7213040).
        try {
            final int c = IosColors.get(IosColorTokens.contextMenu_backgroundColor);
            final boolean tokenDark = androidx.core.graphics.ColorUtils.calculateLuminance(c | 0xFF000000) < 0.5;
            if (tokenDark == isDark && android.graphics.Color.alpha(c) > 0) {
                if (isDark && android.graphics.Color.blue(c) - android.graphics.Color.red(c) > 6) {
                    return 0xAD252525;
                }
                return android.graphics.Color.alpha(c) > 0xAD ? (c & 0x00FFFFFF) | 0xAD000000 : c;
            }
        } catch (Throwable ignore) {
        }
        return isDark ? 0xAD252525 : 0xADF9F9F9;
    }

    /** Линза AGSL реально рисуется (Android 13+ и стекло включено в настройках). */
    public static boolean isLensActive() {
        return android.os.Build.VERSION.SDK_INT >= 33
            && org.telegram.messenger.LiteMode.isEnabled(org.telegram.messenger.LiteMode.FLAG_CHAT_BLUR)
            && org.telegram.messenger.LiteMode.isEnabled(org.telegram.messenger.LiteMode.FLAG_LIQUID_GLASS);
    }

    /**
     * Заливка стекла. С линзой — как iOS 26 (UIGlassEffect + TintColor.nativeEffect): фон за стеклом виден,
     * подложка лишь притемняет/высветляет его; плотная legacy-заливка (0.85 / 0.7) оставлена только для режима
     * без линзы, где она скрывает простое размытие.
     */
    @ColorInt
    public static int fill(Kind kind, boolean isDark, @ColorInt int custom) {
        if (!isLensActive()) {
            return legacyFill(kind, isDark, custom);
        }
        switch (kind) {
            case PANEL:
            case UNTINTED:
                // #59: dark was 0x59 (35 %) — over a black list the capsule came out 0x121212 (measured on the device,
                // 2026-11-24 22:11), the same value as iOS chatList.itemHighlightedBackgroundColor, so the selected
                // folder pill vanished. iOS 26 dark glass over black measures 22–25 (r/iOSProgramming tab bar sample) and
                // the iOS legacy fill (white 0.11 × 0.85) gives 24: 56 % of 1C1C1E lands the capsule at ≈ 0x18.
                return isDark ? 0x901C1C1E : 0x80FFFFFF;
            case CLEAR:
                return nativeTint(kind, isDark, custom);
            default:
                return custom;
        }
    }

    /** Размытие фона под линзой: legacy 2 pt; с заливкой iOS 26 — 5 pt, чтобы текст под панелью не рябил. */
    public static float backdropBlurPt() {
        return isLensActive() ? 5f : BLUR_RADIUS_PT;
    }

    /** borderWidthFactor: 1 for .panel/.custom(default), 2 for .clear/.custom(clear). Rim line = 0.8 pt × factor. */
    public static float rimWidthPt(Kind kind) {
        return (kind == Kind.CLEAR || kind == Kind.CUSTOM_CLEAR) ? 1.6f : 0.8f;
    }

    /**
     * Rim stroke colour of the legacy foreground image for a given fill (generateLegacyGlassImage):
     * baseAlpha = dark 0.3 / light 0.6;
     *  s == 0 && |a - 0.7| < 0.1 && light -> white × baseAlpha (normal)
     *  s <= 0.3 && light                 -> white × 0.7·baseAlpha (normal)
     *  b >= 0.2                          -> white × max(0.5, min(1, maxAlpha·s))·baseAlpha, OVERLAY blend (approximated
     *                                       as normal blend here), maxAlpha dark 0.7 / light 0.8
     *  otherwise                         -> white × 0.5·baseAlpha
     */
    @ColorInt
    private static final float[] LEGACY_RIM_HSV = new float[3]; // #86 perf b: no per-draw allocation (UI thread only)

    public static int legacyRim(@ColorInt int fill, boolean isDark) {
        final float[] hsv = LEGACY_RIM_HSV;
        android.graphics.Color.colorToHSV(fill, hsv);
        float s = hsv[1], b = hsv[2], a = android.graphics.Color.alpha(fill) / 255f;
        float base = isDark ? 0.3f : 0.6f;
        float alpha;
        if (s == 0f && Math.abs(a - 0.7f) < 0.1f && !isDark) {
            alpha = base;
        } else if (s <= 0.3f && !isDark) {
            alpha = 0.7f * base;
        } else if (b >= 0.2f) {
            float maxAlpha = isDark ? 0.7f : 0.8f;
            alpha = Math.max(0.5f, Math.min(1f, maxAlpha * s)) * base;
        } else {
            alpha = 0.5f * base;
        }
        return android.graphics.Color.argb(Math.round(alpha * 255), 255, 255, 255);
    }

    // ---------------------------------------------------------------- shadow

    /**
     * Legacy foreground shadows: blur 30 / alpha 0.045 and blur 20 / alpha 0.01, no offset. CoreGraphics' blur is
     * about 2σ; Android's shadow radius r gives σ = 0.57735·r + 0.5 -> r ≈ (blur/2 - 0.5) / 0.57735.
     * The two are merged into one (alpha 0.055 at the larger radius).
     */
    public static final float SHADOW_BLUR_PT = 30f;
    public static final int SHADOW_COLOR = 0x0E000000;

    public static float cgBlurToAndroidRadiusPx(float blurPt) {
        return Math.max(0f, (dpf2(blurPt) / 2f - 0.5f) / 0.57735f);
    }

    // ---------------------------------------------------------------- providers for BlurredBackgroundDrawable

    /** TintColor(kind: .panel) — tab bar, navigation buttons, input panel, search field, floating buttons. */
    public static BlurredBackgroundProvider panel(Theme.ResourcesProvider resourcesProvider) {
        return build(resourcesProvider, Kind.PANEL, 0);
    }

    /** TintColor(kind: .clear) — glass over media (camera, story, media viewer). */
    public static BlurredBackgroundProvider clear(Theme.ResourcesProvider resourcesProvider) {
        return build(resourcesProvider, Kind.CLEAR, 0);
    }

    /** TintColor(kind: .custom(style: .default, color: color)). */
    public static BlurredBackgroundProvider custom(Theme.ResourcesProvider resourcesProvider, @ColorInt int color) {
        return build(resourcesProvider, Kind.CUSTOM_DEFAULT, color);
    }

    /**
     * Provider of the legacy iOS glass. BlurredBackgroundDrawable recognises it and draws the foreground of
     * generateLegacyGlassImage (two outer shadows, asymmetric rim, overlay blend) via {@link IosGlassForeground}
     * instead of the Android rim/shadow.
     */
    public static final class LegacyProvider extends BlurredBackgroundProviderBuilder {
        public final Kind kind;
        private final Theme.ResourcesProvider rp;

        LegacyProvider(Theme.ResourcesProvider resourcesProvider, Kind kind) {
            super(resourcesProvider);
            this.rp = resourcesProvider;
            this.kind = kind;
        }

        public float lineWidthPt() {
            return rimWidthPt(kind);
        }

        public boolean isDarkNow() {
            return (rp instanceof org.telegram.ui.Stories.DarkThemeResourceProvider) || (rp != null ? rp.isDark() : Theme.isCurrentThemeDark());
        }
    }

    private static BlurredBackgroundProvider build(Theme.ResourcesProvider resourcesProvider, Kind kind, int custom) {
        final float rim = dpf2(rimWidthPt(kind));
        final LegacyProvider provider = new LegacyProvider(resourcesProvider, kind);
        provider
            .setBackgroundColor((r, isDark) -> {
                if (!org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl.checkBlurEnabled(r)) {
                    // blur switched off (power saving / server config): opaque bar, as iOS does with reduced transparency
                    return androidx.core.graphics.ColorUtils.setAlphaComponent(Theme.getColor(Theme.key_windowBackgroundWhite, r), 255);
                }
                return fill(kind, isDark, custom);
            })
            .setStrokeColorTop((r, isDark) -> legacyRim(fill(kind, isDark, custom), isDark))
            .setStrokeColorBottom((r, isDark) -> legacyRim(fill(kind, isDark, custom), isDark))
            .setShadowColor(SHADOW_COLOR, SHADOW_COLOR)
            .setShadowLayer(cgBlurToAndroidRadiusPx(SHADOW_BLUR_PT), 0, 0)
            .setStrokeWidth(rim, rim);
        return provider;
    }

    /**
     * Context menu / scrim menu container: the iOS menu is a blurred panel tinted with the theme's
     * contextMenu.background token (dayClassic C7F9F9F9, night C7252525) — see IosColors / theme tokens.
     */
    public static BlurredBackgroundProvider contextMenu(Theme.ResourcesProvider resourcesProvider) {
        return new BlurredBackgroundProviderBuilder(resourcesProvider)
            .setBackgroundColor((r, isDark) -> {
                // #54: токен C7 (78 %) над и так размытым снимком делал меню почти сплошным; у iPhone под меню видны
                // цвета содержимого — плотность 68 %, насыщенность снимка (×2…×3) даёт цветной отсвет.
                // Нейтрализуем синеватый оттенок NIGHT_TINTED (0xC7213040) до нейтрально-серого 0xAD252525.
                final int c = IosColors.get(IosColorTokens.contextMenu_backgroundColor);
                if (isDark && android.graphics.Color.blue(c) - android.graphics.Color.red(c) > 6) {
                    return 0xAD252525;
                }
                return android.graphics.Color.alpha(c) > 0xAD ? (c & 0x00FFFFFF) | 0xAD000000 : c;
            })
            .setStrokeColorTop(0, 0)
            .setStrokeColorBottom(0, 0)
            .setShadowColor(0x26000000, 0x26000000)
            .setShadowLayer(cgBlurToAndroidRadiusPx(SHADOW_BLUR_PT), 0, 0)
            .setStrokeWidth(0, 0)
            .build();
    }

    // ---------------------------------------------------------------- shapes (LiquidGlassShapes / IosMetrics)

    /** GlassBackgroundView.clampedCornerRadii: scale all radii down together so that no edge is over-committed. */
    public static void clampRadii(float w, float h, float[] r /* tl, tr, br, bl */) {
        float scale = 1f;
        scale = Math.min(scale, fit(w, r[0], r[1]));
        scale = Math.min(scale, fit(w, r[3], r[2]));
        scale = Math.min(scale, fit(h, r[0], r[3]));
        scale = Math.min(scale, fit(h, r[1], r[2]));
        if (scale < 1f) {
            for (int i = 0; i < 4; i++) {
                r[i] *= scale;
            }
        }
    }

    private static float fit(float edge, float a, float b) {
        float sum = a + b;
        return (sum <= edge || sum == 0f) ? 1f : edge / sum;
    }

    /** GlassBackgroundView.generateRoundedRectPath: circular (not continuous) corners via addArc(tangent…). */
    public static Path roundedRectPath(Path path, RectF rect, float[] radii) {
        float[] r = radii.clone();
        clampRadii(rect.width(), rect.height(), r);
        path.reset();
        path.addRoundRect(rect, new float[]{r[0], r[0], r[1], r[1], r[2], r[2], r[3], r[3]}, Path.Direction.CW);
        return path;
    }
}
