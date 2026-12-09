package org.telegram.ui.ios;

import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;

/**
 * iOS corner shapes.
 *
 * Telegram-iOS uses two kinds of rounded corners:
 *   - circular arcs (CALayer.cornerRadius with the default .circular curve, UIBezierPath(roundedRect:cornerRadius:)
 *     before iOS 7, GlassBackgroundView.generateRoundedRectPath) — Android's Path.addRoundRect;
 *   - continuous corners (layer.cornerCurve = .continuous, UIBezierPath(roundedRect:) on iOS 7+): grouped list
 *     sections (ItemListUI), the tab bar, sheets (AttachmentUI), camera/call/story containers, …
 *
 * Apple does not publish the continuous curve. It is built here with Figma's "corner smoothing" construction (Figma,
 * "Desperately seeking squircles", 2018; the open reimplementation figma-squircle), which Figma documents as matching
 * iOS at 60 % smoothing: each corner is bezier -> circular arc -> bezier, G1 continuous, spanning p = (1 + ξ)·r of
 * each edge (iOS: ≈1.5287·r per the PaintCode measurement of UIBezierPath(roundedRect:)). The residual difference
 * (well under 1 pt at r <= 26) is listed in MISMATCHES.md. When the corner does not fit, smoothing is reduced first
 * (figma-squircle with preserveSmoothing = false); a full capsule gets circular ends, as UIKit does when the radius
 * reaches half of the short side.
 */
public final class IosShapes {

    private IosShapes() {
    }

    /** iOS-like corner smoothing (Figma: 60 % ≈ iOS). */
    public static final float SMOOTHING = 0.6f;

    /** Telegram-iOS 13.3 Profile V2 rounded section card corner radius (26pt). */
    public static final float CARD_CORNER_RADIUS_DP = 26.0f;

    /** Continuous ("squircle") rounded rectangle, one radius for all corners. */
    public static Path continuousRoundRect(Path path, RectF r, float radius) {
        return continuousRoundRect(path, r.left, r.top, r.right, r.bottom, radius, radius, radius, radius);
    }

    private static final RectF arcOval = new RectF();

    /** Continuous rounded rectangle with per-corner radii (tl, tr, br, bl). */
    public static Path continuousRoundRect(Path path, float left, float top, float right, float bottom,
                                           float tl, float tr, float br, float bl) {
        path.reset();
        final float w = right - left, h = bottom - top;
        if (w <= 0 || h <= 0) {
            return path;
        }
        final float budget = Math.min(w, h) / 2f;
        if (tl >= budget && tr >= budget && br >= budget && bl >= budget) {
            path.addRoundRect(left, top, right, bottom, budget, budget, Path.Direction.CW);
            return path;
        }
        boolean first = true;
        // clockwise: top-right, bottom-right, bottom-left, top-left; (cx, cy) corner point, (ex) incoming edge
        // direction, (ey) outgoing edge direction
        first = corner(path, first, right, top, 1, 0, 0, 1, Math.min(tr, budget), budget);
        first = corner(path, first, right, bottom, 0, 1, -1, 0, Math.min(br, budget), budget);
        first = corner(path, first, left, bottom, -1, 0, 0, -1, Math.min(bl, budget), budget);
        corner(path, first, left, top, 0, -1, 1, 0, Math.min(tl, budget), budget);
        path.close();
        return path;
    }

    private static boolean corner(Path path, boolean first, float cx, float cy, float exX, float exY, float eyX, float eyY,
                                  float r, float budget) {
        if (r <= 0.01f) {
            if (first) path.moveTo(cx, cy); else path.lineTo(cx, cy);
            return false;
        }
        float xi = SMOOTHING;
        float p = (1 + xi) * r;
        // preserveSmoothing = false: reduce smoothing so that the corner fits the budget
        final float maxXi = budget / r - 1f;
        xi = Math.max(0f, Math.min(xi, maxXi));
        p = Math.min(p, budget);
        final double arcMeasure = 90.0 * (1 - xi);
        final float arcLen = (float) (Math.sin(Math.toRadians(arcMeasure / 2)) * r * Math.sqrt(2));
        final double alpha = (90.0 - arcMeasure) / 2;
        final float p3p4 = (float) (r * Math.tan(Math.toRadians(alpha / 2)));
        final double beta = 45.0 * xi;
        final float c = (float) (p3p4 * Math.cos(Math.toRadians(beta)));
        final float d = (float) (c * Math.tan(Math.toRadians(beta)));
        final float b = (p - arcLen - c - d) / 3f;
        final float a = 2 * b;

        final float x0 = cx - p * exX, y0 = cy - p * exY;
        if (first) path.moveTo(x0, y0); else path.lineTo(x0, y0);
        final float x1 = x0 + (a + b + c) * exX + d * eyX, y1 = y0 + (a + b + c) * exY + d * eyY;
        path.cubicTo(x0 + a * exX, y0 + a * exY, x0 + (a + b) * exX, y0 + (a + b) * exY, x1, y1);
        if (arcLen > 0.001f) {
            final float ox = cx - r * exX + r * eyX, oy = cy - r * exY + r * eyY;
            final float start = (float) Math.toDegrees(Math.atan2(y1 - oy, x1 - ox));
            arcOval.set(ox - r, oy - r, ox + r, oy + r);
            path.arcTo(arcOval, start, (float) arcMeasure, false);
        }
        final float x2 = x1 + arcLen * exX + arcLen * eyX, y2 = y1 + arcLen * exY + arcLen * eyY;
        path.cubicTo(x2 + d * exX + c * eyX, y2 + d * exY + c * eyY,
            x2 + d * exX + (b + c) * eyX, y2 + d * exY + (b + c) * eyY,
            x2 + d * exX + (a + b + c) * eyX, y2 + d * exY + (a + b + c) * eyY);
        return false;
    }

    private static final Path tmpPath = new Path();
    private static final RectF tmpRect = new RectF();

    /** Fills a continuous rounded rect (UI thread only: shares a temp path). */
    public static void drawContinuousRoundRect(Canvas canvas, RectF rect, float radius, Paint paint) {
        continuousRoundRect(tmpPath, rect, radius);
        canvas.drawPath(tmpPath, paint);
    }

    /** Clips the canvas to a continuous rounded rect (UI thread only). */
    public static void clipContinuousRoundRect(Canvas canvas, float left, float top, float right, float bottom, float radius) {
        tmpRect.set(left, top, right, bottom);
        continuousRoundRect(tmpPath, tmpRect, radius);
        canvas.clipPath(tmpPath);
    }

    /**
     * Outline provider with continuous corners. API 30+ accepts any path for clipping (Outline#setPath); older
     * versions only clip to circular round rects, so the outline there is the circular approximation.
     */
    public static ViewOutlineProvider continuousOutline(final float radius) {
        return new ViewOutlineProvider() {
            private final Path path = new Path();
            private final RectF rect = new RectF();

            @Override
            public void getOutline(View view, Outline outline) {
                if (Build.VERSION.SDK_INT >= 30) {
                    rect.set(0, 0, view.getWidth(), view.getHeight());
                    continuousRoundRect(path, rect, radius);
                    outline.setPath(path);
                } else {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
                }
            }
        };
    }
}
