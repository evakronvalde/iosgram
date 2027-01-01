package org.telegram.ui.iosgram.assistant;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.SparseArray;
import android.util.SparseIntArray;

import androidx.core.graphics.ColorUtils;

import org.json.JSONObject;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iosgram.IosgramAccent;
import org.telegram.ui.iosgram.IosgramConfig;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Locale;

/**
 * Full Telegram {@code .attheme} generator capable of overriding every single key in
 * {@link ThemeColors#createColorKeysMap()} (880+ keys).
 *
 * <p>Supports instant zero-token offline presets (including true 100% monochrome dark/light and
 * AMOLED themes with zero leftover colored accents) plus a compact JSON specification emitted by
 * the AI designer (including arbitrary per-key {@code overrides}).
 */
public final class IosgramAssistantThemeGen {

    private IosgramAssistantThemeGen() {
    }

    public static final class ThemeSpec {
        public String name = "iOSgram Theme";
        public boolean dark = true;
        public boolean monochrome = false;
        public boolean amoled = false;
        public int bg = 0;
        public int surface = 0;
        public int chatBg = 0;
        public int chatBg2 = 0;
        public int accent = 0;
        public int bubbleOut = 0;
        public int bubbleOut2 = 0;
        public int bubbleIn = 0;
        public int textPrimary = 0;
        public int textSecondary = 0;
        public int danger = 0;
        public int success = 0;
        public JSONObject overrides;

        public static ThemeSpec preset(String id) {
            final ThemeSpec s = new ThemeSpec();
            final String k = id == null ? "" : id.toLowerCase(Locale.US).trim();
            switch (k) {
                case "mono_dark":
                    s.name = "Monochrome Dark";
                    s.dark = true; s.monochrome = true;
                    s.bg = 0xFF101010; s.surface = 0xFF1A1A1A; s.chatBg = 0xFF0A0A0A; s.chatBg2 = 0xFF141414;
                    s.accent = 0xFFE5E5E5; s.bubbleOut = 0xFF2E2E2E; s.bubbleOut2 = 0xFF262626; s.bubbleIn = 0xFF181818;
                    s.textPrimary = 0xFFF5F5F5; s.textSecondary = 0xFF9A9A9A; s.danger = 0xFFBFBFBF; s.success = 0xFFD9D9D9;
                    break;
                case "amoled_mono":
                    s.name = "AMOLED Noir";
                    s.dark = true; s.monochrome = true; s.amoled = true;
                    s.bg = 0xFF000000; s.surface = 0xFF0E0E0E; s.chatBg = 0xFF000000; s.chatBg2 = 0xFF000000;
                    s.accent = 0xFFFFFFFF; s.bubbleOut = 0xFF222222; s.bubbleOut2 = 0xFF1C1C1C; s.bubbleIn = 0xFF101010;
                    s.textPrimary = 0xFFFFFFFF; s.textSecondary = 0xFF8E8E8E; s.danger = 0xFFB8B8B8; s.success = 0xFFE0E0E0;
                    break;
                case "mono_light":
                    s.name = "Monochrome Light";
                    s.dark = false; s.monochrome = true;
                    s.bg = 0xFFFFFFFF; s.surface = 0xFFF2F2F2; s.chatBg = 0xFFEBEBEB; s.chatBg2 = 0xFFF7F7F7;
                    s.accent = 0xFF1C1C1C; s.bubbleOut = 0xFFDCDCDC; s.bubbleOut2 = 0xFFD2D2D2; s.bubbleIn = 0xFFFFFFFF;
                    s.textPrimary = 0xFF111111; s.textSecondary = 0xFF666666; s.danger = 0xFF3A3A3A; s.success = 0xFF2B2B2B;
                    break;
                case "amoled_blue":
                    s.name = "AMOLED Cobalt";
                    s.dark = true; s.amoled = true;
                    s.bg = 0xFF000000; s.surface = 0xFF0C0E14; s.chatBg = 0xFF000000; s.chatBg2 = 0xFF050914;
                    s.accent = 0xFF2F81F7; s.bubbleOut = 0xFF1B4F9C; s.bubbleOut2 = 0xFF143A75; s.bubbleIn = 0xFF12151C;
                    s.textPrimary = 0xFFF0F6FC; s.textSecondary = 0xFF8B949E;
                    break;
                case "sepia":
                    s.name = "Warm Sepia";
                    s.dark = false;
                    s.bg = 0xFFF6EFE2; s.surface = 0xFFECE1CE; s.chatBg = 0xFFE8DAC2; s.chatBg2 = 0xFFF2E8D5;
                    s.accent = 0xFF7B4F2B; s.bubbleOut = 0xFFDDC5A2; s.bubbleOut2 = 0xFFD2B48C; s.bubbleIn = 0xFFFBF7EE;
                    s.textPrimary = 0xFF2E2216; s.textSecondary = 0xFF735E4A;
                    break;
                case "sakura":
                    s.name = "Sakura Blossom";
                    s.dark = false;
                    s.bg = 0xFFFFF8FA; s.surface = 0xFFFCEBF0; s.chatBg = 0xFFF9E2E9; s.chatBg2 = 0xFFFFF1F5;
                    s.accent = 0xFFD64B7A; s.bubbleOut = 0xFFF8C7D8; s.bubbleOut2 = 0xFFF4B3CA; s.bubbleIn = 0xFFFFFFFF;
                    s.textPrimary = 0xFF2B1820; s.textSecondary = 0xFF825B69;
                    break;
                case "nord":
                    s.name = "Nord Frost";
                    s.dark = true;
                    s.bg = 0xFF2E3440; s.surface = 0xFF3B4252; s.chatBg = 0xFF242933; s.chatBg2 = 0xFF2E3440;
                    s.accent = 0xFF88C0D0; s.bubbleOut = 0xFF4C566A; s.bubbleOut2 = 0xFF434C5E; s.bubbleIn = 0xFF3B4252;
                    s.textPrimary = 0xFFECEFF4; s.textSecondary = 0xFFA3B0C2;
                    break;
                case "matrix":
                    s.name = "Matrix Terminal";
                    s.dark = true; s.amoled = true;
                    s.bg = 0xFF020804; s.surface = 0xFF07140B; s.chatBg = 0xFF000000; s.chatBg2 = 0xFF030D06;
                    s.accent = 0xFF00E676; s.bubbleOut = 0xFF0D331B; s.bubbleOut2 = 0xFF082412; s.bubbleIn = 0xFF091A0F;
                    s.textPrimary = 0xFFD5FFE4; s.textSecondary = 0xFF5FA878; s.danger = 0xFF00C853; s.success = 0xFF69F0AE;
                    break;
                case "lavender_dark":
                    s.name = "Midnight Lavender";
                    s.dark = true;
                    s.bg = 0xFF13111C; s.surface = 0xFF1D1A2B; s.chatBg = 0xFF0E0C15; s.chatBg2 = 0xFF191527;
                    s.accent = 0xFFA78BFA; s.bubbleOut = 0xFF4C3575; s.bubbleOut2 = 0xFF3B285C; s.bubbleIn = 0xFF211D30;
                    s.textPrimary = 0xFFF3F0FF; s.textSecondary = 0xFF9F96BD;
                    break;
                default:
                    return preset("mono_dark");
            }
            return s;
        }

        public static ThemeSpec fromJson(JSONObject o) {
            if (o == null) return null;
            final ThemeSpec s = new ThemeSpec();
            s.name = o.optString("name", "AI Theme").trim();
            if (s.name.isEmpty()) s.name = "AI Theme";
            final String base = o.optString("base", "dark").toLowerCase(Locale.US);
            s.dark = !"light".equals(base);
            s.monochrome = o.optBoolean("monochrome", false);
            s.amoled = o.optBoolean("amoled", false);
            s.bg = parseColor(o.optString("bg"), s.dark ? (s.amoled ? 0xFF000000 : 0xFF121214) : 0xFFFFFFFF);
            s.surface = parseColor(o.optString("surface"), s.dark ? 0xFF1C1C1E : 0xFFF2F2F7);
            s.chatBg = parseColor(o.optString("chatBg"), s.dark ? (s.amoled ? 0xFF000000 : 0xFF0C0C0E) : 0xFFEAEAF0);
            s.chatBg2 = parseColor(o.optString("chatBg2"), s.chatBg);
            s.accent = parseColor(o.optString("accent"), s.monochrome ? (s.dark ? 0xFFEAEAEA : 0xFF1A1A1A) : 0xFF0A84FF);
            s.bubbleOut = parseColor(o.optString("bubbleOut"), s.monochrome ? (s.dark ? 0xFF2C2C2C : 0xFFDADADA) : ColorUtils.blendARGB(s.accent, s.dark ? 0xFF000000 : 0xFFFFFFFF, s.dark ? 0.35f : 0.65f));
            s.bubbleOut2 = parseColor(o.optString("bubbleOut2"), s.bubbleOut);
            s.bubbleIn = parseColor(o.optString("bubbleIn"), s.surface);
            s.textPrimary = parseColor(o.optString("textPrimary"), s.dark ? 0xFFF5F5F7 : 0xFF111114);
            s.textSecondary = parseColor(o.optString("textSecondary"), s.dark ? 0xFF98989F : 0xFF6E6E73);
            s.danger = parseColor(o.optString("danger"), s.monochrome ? s.textSecondary : 0xFFFF453A);
            s.success = parseColor(o.optString("success"), s.monochrome ? s.accent : 0xFF30D158);
            s.overrides = o.optJSONObject("overrides");
            return s;
        }
    }

    public static final class GeneratedTheme {
        public final File themeFile;
        public final File previewImage;
        public final String displayName;
        public final int keyCount;
        public final ThemeSpec spec;

        public GeneratedTheme(File themeFile, File previewImage, String displayName, int keyCount, ThemeSpec spec) {
            this.themeFile = themeFile;
            this.previewImage = previewImage;
            this.displayName = displayName;
            this.keyCount = keyCount;
            this.spec = spec;
        }
    }

    /** Detects zero-token offline theme presets directly from a user prompt. */
    public static String detectOfflinePreset(String lower) {
        if (TextUtils.isEmpty(lower)) return null;
        if (lower.contains("чб") || lower.contains("ч/б") || lower.contains("черно бел") || lower.contains("чёрно бел")
            || lower.contains("черно-бел") || lower.contains("чёрно-бел") || lower.contains("монохром") || lower.contains("monochrome") || lower.contains("grayscale")) {
            if (lower.contains("светл") || lower.contains("бел") && lower.contains("фон") || lower.contains("light")) return "mono_light";
            if (lower.contains("amoled") || lower.contains("амолед") || lower.contains("нуар") || lower.contains("noir")) return "amoled_mono";
            return "mono_dark";
        }
        if ((lower.contains("amoled") || lower.contains("амолед")) && !lower.contains("розов") && !lower.contains("красн") && !lower.contains("зелен") && !lower.contains("фиолет")) {
            return lower.contains("син") || lower.contains("blue") ? "amoled_blue" : "amoled_mono";
        }
        if (lower.contains("сепи") || lower.contains("sepia")) return "sepia";
        if (lower.contains("сакур") || lower.contains("sakura")) return "sakura";
        if (lower.contains("nord") || lower.contains("норд")) return "nord";
        if (lower.contains("матриц") || lower.contains("matrix")) return "matrix";
        if (lower.contains("лаванд") || lower.contains("lavender")) return "lavender_dark";
        return null;
    }

    /** Builds a complete .attheme file covering every Telegram color key plus a rendered chat preview image. */
    public static GeneratedTheme generate(ThemeSpec spec) {
        if (spec == null) return null;
        try {
            final SparseArray<String> keyMap = ThemeColors.createColorKeysMap();
            final int[] defaults = ThemeColors.createDefaultColors();
            final Theme.ThemeInfo baseInfo = Theme.getTheme(spec.dark ? "Night" : "Blue");
            SparseIntArray baseValues = null;
            if (baseInfo != null) {
                try {
                    final File f = !TextUtils.isEmpty(baseInfo.pathToFile) ? new File(baseInfo.pathToFile) : null;
                    baseValues = Theme.getThemeFileValues(f != null && f.exists() ? f : null, baseInfo.assetName, null);
                } catch (Throwable ignore) {
                }
            }

            final StringBuilder out = new StringBuilder(32768);
            final float[] hsl = new float[3];
            final float[] accentHsl = new float[3];
            ColorUtils.colorToHSL(spec.accent | 0xFF000000, accentHsl);
            final boolean dark = spec.dark;
            int count = 0;

            for (int i = 0; i < keyMap.size(); i++) {
                final int key = keyMap.keyAt(i);
                final String name = keyMap.valueAt(i);
                if (TextUtils.isEmpty(name)) continue;

                // Skip binary gradient-animation flags (0 or 1), write 0 explicitly for stability
                if (name.endsWith("GradientAnimated")) {
                    out.append(name).append("=0\n");
                    count++;
                    continue;
                }

                int orig = (key >= 0 && key < defaults.length) ? defaults[key] : (dark ? 0xFF121212 : 0xFFFFFFFF);
                if (baseValues != null && baseValues.indexOfKey(key) >= 0) {
                    orig = baseValues.get(key);
                }
                final int mapped = mapColorKey(name, orig, spec, accentHsl, hsl);
                out.append(name).append('=').append(mapped).append('\n');
                count++;
            }

            // Explicit overrides (lets AI or user modify ANY exact Theme.key_* controller)
            if (spec.overrides != null) {
                final Iterator<String> it = spec.overrides.keys();
                while (it.hasNext()) {
                    final String k = it.next();
                    final int keyId = ThemeColors.stringKeyToInt(k);
                    final int val = parseColor(spec.overrides.optString(k), Integer.MIN_VALUE);
                    if (keyId >= 0 && val != Integer.MIN_VALUE) {
                        out.append(k).append('=').append(val).append('\n');
                        count++;
                    }
                }
            }

            final String safeName = IosgramAssistantFonts.sanitizeFilename(spec.name, "iosgram_theme");
            final File file = new File(IosgramAssistantConfig.mediaDir(), safeName + "_" + (System.currentTimeMillis() % 100000) + ".attheme");
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(out.toString().getBytes(StandardCharsets.UTF_8));
            }
            final File preview = renderPreview(spec, safeName);
            return new GeneratedTheme(file, preview, spec.name, count, spec);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static int mapColorKey(String name, int orig, ThemeSpec s, float[] accentHsl, float[] hsl) {
        final int alpha = Color.alpha(orig);
        final String ln = name.toLowerCase(Locale.US);

        // Chat wallpaper / background gradient
        if (ln.equals("chat_wallpaper")) return s.chatBg | 0xFF000000;
        if (ln.startsWith("chat_wallpaper_gradient_to")) return (s.chatBg2 != 0 ? s.chatBg2 : s.chatBg) | 0xFF000000;

        // Outgoing & incoming bubbles
        if (ln.equals("chat_outbubble") || ln.equals("chat_outbubblegradient1")) return withAlpha(s.bubbleOut, alpha == 0 ? 255 : alpha);
        if (ln.equals("chat_outbubblegradient2") || ln.equals("chat_outbubblegradient3")) return withAlpha(s.bubbleOut2, alpha == 0 ? 255 : alpha);
        if (ln.equals("chat_outbubbleselected")) return withAlpha(ColorUtils.blendARGB(s.bubbleOut, s.accent, 0.22f), alpha == 0 ? 255 : alpha);
        if (ln.equals("chat_inbubble") || ln.equals("chat_inbubblegradient1")) return withAlpha(s.bubbleIn, alpha == 0 ? 255 : alpha);
        if (ln.equals("chat_inbubbleselected")) return withAlpha(ColorUtils.blendARGB(s.bubbleIn, s.accent, 0.14f), alpha == 0 ? 255 : alpha);
        if (ln.equals("chat_outbubbleshadow") || ln.equals("chat_inbubbleshadow")) return withAlpha(s.dark ? 0xFF000000 : 0xFF101010, Math.min(alpha, s.dark ? 55 : 32));

        // Window backgrounds & main bars
        if (ln.equals("windowbackgroundwhite") || ln.equals("windowbackgroundgrayshadow") || ln.equals("chats_background")) {
            return withAlpha(s.bg, alpha == 0 ? 255 : alpha);
        }
        if (ln.equals("windowbackgroundgray") || ln.equals("windowbackgroundchecked") || ln.equals("chat_messagepanelbackground") || ln.equals("chats_menuItemIcon".toLowerCase(Locale.US))) {
            return withAlpha(ln.contains("icon") ? s.textSecondary : s.surface, alpha == 0 ? 255 : alpha);
        }
        if (ln.startsWith("actionbardefault") && !ln.contains("icon") && !ln.contains("title") && !ln.contains("subtitle") && !ln.contains("selector") && !ln.contains("search") && !ln.contains("sub")) {
            return withAlpha(s.surface, alpha == 0 ? 255 : alpha);
        }
        if (ln.equals("divider") || ln.endsWith("_divider")) {
            return ColorUtils.setAlphaComponent(s.textPrimary, s.dark ? 28 : 22);
        }
        if (ln.contains("actionmodebackground") || ln.equals("dialogbackground") || ln.equals("dialogbackgroundgray") || ln.equals("chat_emojipanelbackground")) {
            return withAlpha(ln.contains("gray") ? s.surface : s.bg, alpha == 0 ? 255 : alpha);
        }
        if (ln.equals("windowbackgroundwhitegraytext") || ln.startsWith("windowbackgroundwhitegraytext") || ln.endsWith("graytext") || ln.endsWith("subtitle") || ln.endsWith("hint") || ln.endsWith("timetext")) {
            return withAlpha(s.textSecondary, alpha == 0 ? 255 : alpha);
        }
        if (ln.equals("windowbackgroundwhiteblacktext") || ln.equals("dialogtextblack") || ln.equals("chat_messagetextin") || ln.equals("actionbardefaulttitle") || ln.equals("chats_name") || ln.equals("chat_messagepaneltext")) {
            return withAlpha(s.textPrimary, alpha == 0 ? 255 : alpha);
        }
        if (ln.equals("chat_messagetextout")) {
            return withAlpha(IosgramAssistantAvatarDrawable.contrastForeground(s.bubbleOut), alpha == 0 ? 255 : alpha);
        }

        // Semantic reds / greens / errors / danger
        if (ln.contains("red") || ln.contains("error") || ln.contains("delete") || ln.contains("decline")) {
            if (s.danger != 0) return withAlpha(s.danger, alpha);
        }
        if (ln.contains("green") || ln.contains("online") || ln.contains("accept")) {
            if (s.success != 0 && (s.monochrome || ln.contains("online"))) return withAlpha(s.success, alpha);
        }

        // Avatar backgrounds
        if (ln.startsWith("avatar_background") || ln.startsWith("profile_title")) {
            if (s.monochrome) {
                final int lum = Math.round((0.299f * Color.red(orig) + 0.587f * Color.green(orig) + 0.114f * Color.blue(orig)));
                final int clamped = s.dark ? Math.max(48, Math.min(130, lum)) : Math.max(110, Math.min(195, lum));
                return Color.argb(alpha == 0 ? 255 : alpha, clamped, clamped, clamped);
            }
        }

        // Full monochrome sweep guarantees ZERO saturated pixels survive anywhere
        if (s.monochrome) {
            if (alpha == 0) return 0;
            final int gray = Math.round(0.299f * Color.red(orig) + 0.587f * Color.green(orig) + 0.114f * Color.blue(orig));
            int adj = gray;
            if (s.amoled && s.dark && gray < 28 && !ln.contains("text") && !ln.contains("icon")) {
                adj = 0;
            } else if (s.dark && gray > 15 && gray < 50 && (ln.contains("background") || ln.contains("panel") || ln.contains("bubble"))) {
                adj = Math.round(Color.red(s.surface) * 0.7f + gray * 0.3f);
            }
            adj = Math.max(0, Math.min(255, adj));
            return Color.argb(alpha, adj, adj, adj);
        }

        // General chromatic remap: shift Telegram's saturated blues/accents toward spec.accent,
        // and gently tint neutral backgrounds toward spec.bg / spec.surface.
        if (alpha == 0) return 0;
        ColorUtils.colorToHSL(orig | 0xFF000000, hsl);
        final float h = hsl[0];
        final float sat = hsl[1];
        final float lig = hsl[2];

        // Blue/cyan/teal UI chrome (typical Telegram accent range 175..245 deg) or explicit blue/accent/link/check/switch keys
        final boolean isBlueAccent = (sat > 0.28f && h >= 170f && h <= 250f)
            || ln.contains("blue") || ln.contains("accent") || ln.contains("link")
            || ln.contains("switch") || ln.contains("checkbox") || ln.contains("progressbar")
            || ln.contains("seekbar") || ln.contains("fab") || ln.contains("sentcheck")
            || ln.contains("readcheck") || ln.contains("unread") || ln.contains("tabactive")
            || ln.contains("value") || ln.contains("verified");

        if (isBlueAccent && sat > 0.16f && !ln.startsWith("avatar_background")) {
            final float outL = Math.max(0.18f, Math.min(0.82f, lig * 0.55f + accentHsl[2] * 0.45f));
            final float outS = Math.min(1f, Math.max(0.18f, accentHsl[1] * 0.85f + sat * 0.15f));
            final int c = ColorUtils.HSLToColor(new float[]{accentHsl[0], outS, outL});
            return withAlpha(c, alpha);
        }

        // AMOLED pure black crushing for very dark backgrounds
        if (s.amoled && s.dark && sat < 0.2f && lig < 0.16f && (ln.contains("background") || ln.contains("panel") || ln.contains("header") || ln.contains("bar"))) {
            return withAlpha(s.bg, alpha);
        }

        // Subtle tint of neutral surfaces toward the theme's bg/surface
        if (sat < 0.18f && (ln.contains("background") || ln.contains("panel") || ln.contains("surface") || ln.contains("card"))) {
            final int target = lig < (s.dark ? 0.15f : 0.92f) ? s.bg : s.surface;
            return withAlpha(ColorUtils.blendARGB(orig | 0xFF000000, target | 0xFF000000, 0.78f), alpha);
        }

        return orig;
    }

    public static boolean applyTheme(File themeFile, String displayName, boolean temporary) {
        if (themeFile == null || !themeFile.exists()) return false;
        try {
            if (!temporary) {
                final Theme.ThemeInfo cur = Theme.getActiveTheme();
                if (cur != null && !TextUtils.isEmpty(cur.getKey())) {
                    IosgramAssistantConfig.setPrevThemeKey(cur.getKey());
                }
                // Clear incoming bubble override so the full .attheme takes effect cleanly
                try { IosgramAccent.setInBubble(0, false); } catch (Throwable ignore) {}
            }
            final String name = (TextUtils.isEmpty(displayName) ? themeFile.getName() : displayName)
                .replaceAll("[^\\p{L}\\p{N}_\\- ]", "").trim();
            final Theme.ThemeInfo info = Theme.applyThemeFile(themeFile, name.isEmpty() ? "iOSgram" : name, null, temporary);
            return info != null;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    public static boolean revertPreviousTheme() {
        final String key = IosgramAssistantConfig.getPrevThemeKey();
        if (TextUtils.isEmpty(key)) return false;
        final Theme.ThemeInfo info = Theme.getTheme(key);
        if (info == null) return false;
        try {
            Theme.applyTheme(info);
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    private static File renderPreview(ThemeSpec s, String safeName) {
        final int w = 720;
        final int h = 520;
        final Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        try {
            final Canvas c = new Canvas(bmp);
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            // Chat wallpaper gradient
            p.setShader(new LinearGradient(0, 0, w, h, s.chatBg | 0xFF000000, (s.chatBg2 != 0 ? s.chatBg2 : s.chatBg) | 0xFF000000, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);

            // Top action bar
            p.setColor(s.surface | 0xFF000000);
            c.drawRect(0, 0, w, 108, p);
            p.setColor(s.accent | 0xFF000000);
            c.drawCircle(64, 54, 28, p);
            p.setColor(IosgramAssistantAvatarDrawable.contrastForeground(s.accent));
            p.setTextSize(26);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(IosFonts.semibold() != null ? IosFonts.semibold() : Typeface.DEFAULT_BOLD);
            c.drawText("iG", 64, 63, p);

            p.setTextAlign(Paint.Align.LEFT);
            p.setColor(s.textPrimary | 0xFF000000);
            p.setTextSize(28);
            c.drawText(s.name, 112, 50, p);
            p.setColor(s.textSecondary | 0xFF000000);
            p.setTextSize(20);
            p.setTypeface(Typeface.DEFAULT);
            c.drawText(IosgramConfig.t(s.monochrome ? "монохромная тема" : "полная тема .attheme", s.monochrome ? "monochrome theme" : "full .attheme"), 112, 80, p);

            // Incoming bubble
            p.setColor(s.bubbleIn | 0xFF000000);
            c.drawRoundRect(new RectF(28, 146, 490, 232), 26, 26, p);
            p.setColor(s.textPrimary | 0xFF000000);
            p.setTextSize(25);
            c.drawText(IosgramConfig.t("Все контроллеры заменены!", "Every UI key remapped!"), 54, 198, p);

            // Outgoing bubble
            p.setShader(new LinearGradient(210, 260, 692, 348, s.bubbleOut | 0xFF000000, s.bubbleOut2 | 0xFF000000, Shader.TileMode.CLAMP));
            c.drawRoundRect(new RectF(210, 260, 692, 348), 26, 26, p);
            p.setShader(null);
            p.setColor(IosgramAssistantAvatarDrawable.contrastForeground(s.bubbleOut));
            c.drawText(IosgramConfig.t("Выглядит идеально", "Looks super clean"), 238, 314, p);

            // Swatch strip at bottom
            p.setColor(s.surface | 0xFF000000);
            c.drawRect(0, h - 96, w, h, p);
            final int[] swatches = {s.bg, s.surface, s.chatBg, s.accent, s.bubbleOut, s.bubbleIn, s.textPrimary};
            final float sw = 54;
            final float gap = 22;
            float x = (w - (swatches.length * sw + (swatches.length - 1) * gap)) * 0.5f;
            for (int col : swatches) {
                p.setColor(col | 0xFF000000);
                c.drawCircle(x + sw * 0.5f, h - 48, sw * 0.5f, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2f);
                p.setColor(ColorUtils.setAlphaComponent(s.textPrimary, 70));
                c.drawCircle(x + sw * 0.5f, h - 48, sw * 0.5f, p);
                p.setStyle(Paint.Style.FILL);
                x += sw + gap;
            }

            final File out = new File(IosgramAssistantConfig.mediaDir(), "theme_prev_" + safeName + "_" + (System.currentTimeMillis() % 100000) + ".png");
            IosgramAssistantMedia.savePng(bmp, out);
            return out;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            bmp.recycle();
        }
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }

    public static int parseColor(String raw, int fallback) {
        if (TextUtils.isEmpty(raw)) return fallback;
        String s = raw.trim();
        if (!s.startsWith("#")) s = "#" + s;
        try {
            return Color.parseColor(s);
        } catch (Throwable ignore) {
            return fallback;
        }
    }
}
