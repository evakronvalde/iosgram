package org.telegram.ui.ios;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;

import java.util.function.IntSupplier;

/**
 * iOS EdgeEffectView (ChatListContainerItemNode: edge .bottom): полоса высотой insets.bottom + 8 над таб-баром,
 * залитая цветом фона списка с alpha 0.6, без размытия. Верхние min(h, 40) pt — плавный переход по кривой
 * EdgeEffectView.generateEdgeGradient (90 точек, здесь 10 опорных), ниже — сплошная заливка.
 */
public class IosEdgeFadeDrawable extends Drawable {

    public static final float EDGE_SIZE = 40f;
    public static final float CONTENT_ALPHA = 0.6f;

    /** generateEdgeGradient: расстояние от края (0 = нижний край) и непрозрачность в этой точке. */
    private static final float[] LOCATIONS = {0f, 0.171f, 0.244f, 0.289f, 0.341f, 0.404f, 0.47f, 0.533f, 0.606f, 1f};
    private static final float[] ALPHAS = {1f, 0.954f, 0.907f, 0.861f, 0.792f, 0.681f, 0.546f, 0.417f, 0.273f, 0f};

    private final IntSupplier color;
    private final Paint paint = new Paint();
    private int alpha = 255;

    private LinearGradient shader;
    private int shaderColor, shaderTop, shaderHeight, shaderAlpha = -1;

    public IosEdgeFadeDrawable(IntSupplier color) {
        this.color = color;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        final Rect b = getBounds();
        final int h = b.height();
        if (h <= 0 || alpha == 0) {
            return;
        }
        final int c = color.getAsInt();
        final int gh = Math.min(h, AndroidUtilities.dp(EDGE_SIZE));
        final float baseA = ((c >>> 24) / 255f) * CONTENT_ALPHA * (alpha / 255f);
        final int rgb = c & 0x00FFFFFF;
        if (shader == null || shaderColor != c || shaderTop != b.top || shaderHeight != gh || shaderAlpha != alpha) {
            final int n = LOCATIONS.length;
            final int[] colors = new int[n];
            final float[] positions = new float[n];
            for (int i = 0; i < n; i++) {
                // сверху вниз: позиция 1 - location, прозрачная вверху и плотная к нижнему краю зоны
                final int j = n - 1 - i;
                positions[i] = 1f - LOCATIONS[j];
                colors[i] = ((int) (255 * baseA * ALPHAS[j]) << 24) | rgb;
            }
            shader = new LinearGradient(0, b.top, 0, b.top + gh, colors, positions, Shader.TileMode.CLAMP);
            shaderColor = c;
            shaderTop = b.top;
            shaderHeight = gh;
            shaderAlpha = alpha;
        }
        paint.setShader(shader);
        canvas.drawRect(b.left, b.top, b.right, b.top + gh, paint);
        paint.setShader(null);
        if (h > gh) {
            paint.setColor(((int) (255 * baseA) << 24) | rgb);
            canvas.drawRect(b.left, b.top + gh, b.right, b.bottom, paint);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        if (this.alpha != alpha) {
            this.alpha = alpha;
            invalidateSelf();
        }
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
