package org.telegram.ui.iosgram;

/** Telegram iOS 13.3 ProfileCardStyle + ProfileHeaderLayout. sRGB, no Android dependencies. */
final class ProfilePageStyle {
    final int edge, label;
    private final double darken, shade, lift;

    ProfilePageStyle(int edge) {
        this.edge = edge;
        double y = luminance(edge);
        double lightness = y > .008856 ? 116 * Math.cbrt(y) - 16 : 903.3 * y;
        double x = Math.max(0, Math.min(1, (lightness - 52) / 14));
        darken = lightness < 26 ? 0 : .2 * .6;
        lift = lightness < 26 ? .06 : 0;
        shade = lightness < 26 ? 0 : (.1 + .08 * x * x * (3 - 2 * x)) * .6;
        int card = fill(edge);
        int soft = soft(card);
        int result = soft;
        for (int i = 1; i <= 35; i++) {
            double[] c = channels(result);
            double max = Math.max(c[0], Math.max(c[1], c[2]));
            double min = Math.min(c[0], Math.min(c[1], c[2]));
            double saturation = max > 0 ? (max - min) / max : 0;
            if (saturation <= .3 && contrast(luminance(result), luminance(card)) >= 3.5) break;
            result = mixChannel(soft, 1, i * .02);
        }
        label = result;
    }

    /** ProfileCardStyle.cardColor(over:): overlay black, shade black, lift white. */
    int fill(int background) {
        double[] c = channels(background);
        for (int i = 0; i < 3; i++) {
            c[i] = overlayChannel(c[i], 0, darken);
            c[i] = c[i] * (1 - shade);
            c[i] = c[i] * (1 - lift) + lift;
        }
        return rgb(c[0], c[1], c[2]);
    }

    private static int soft(int card) {
        double[] c = channels(card);
        for (int i = 0; i < 3; i++) {
            c[i] = overlayChannel(c[i], 1, 1);
            c[i] = overlayChannel(c[i], 1, .5);
        }
        return rgb(c[0], c[1], c[2]);
    }

    private static double overlayChannel(double base, double source, double amount) {
        double overlaid = base < .5 ? 2 * base * source : 1 - 2 * (1 - base) * (1 - source);
        return base + (overlaid - base) * amount;
    }

    private static double mixChannel(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static int mixChannel(int a, int b, double t) {
        double[] ca = channels(a), cb = channels(b);
        return rgb(mixChannel(ca[0], cb[0], t), mixChannel(ca[1], cb[1], t), mixChannel(ca[2], cb[2], t));
    }

    private static double[] channels(int color) {
        return new double[]{(color >> 16 & 255) / 255.0, (color >> 8 & 255) / 255.0, (color & 255) / 255.0};
    }

    private static double linear(int bits) {
        double c = (bits & 255) / 255.0;
        return c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4);
    }

    private static double luminance(int rgb) {
        return .2126 * linear(rgb >> 16) + .7152 * linear(rgb >> 8) + .0722 * linear(rgb);
    }

    private static double contrast(double a, double b) {
        return (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
    }

    private static int rgb(double r, double g, double b) {
        return 0xff000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    private static int clamp(double v) {
        return (int) Math.round(Math.max(0, Math.min(255, v * 255)));
    }

    static int mix(int a, int b, float t) {
        double[] ca = channels(a), cb = channels(b);
        return rgb(mixChannel(ca[0], cb[0], t), mixChannel(ca[1], cb[1], t), mixChannel(ca[2], cb[2], t));
    }

    static float pitch(float widthDp, int count, int gapDp) {
        float preferred = 54 + gapDp;
        return count < 2 ? preferred : Math.max(0, Math.min(preferred, (widthDp - 32 - 54) / (count - 1)));
    }
}
