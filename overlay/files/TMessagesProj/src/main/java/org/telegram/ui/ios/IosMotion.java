package org.telegram.ui.ios;

import android.os.Build;
import android.view.View;
import android.view.animation.Interpolator;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.blur3.drawable.GlassRim;

public final class IosMotion {
    public static final Interpolator SPRING;
    public static final Interpolator SPRING_26;
    public static final float SPRING_26_DURATION = 0.3832f;
    public static final Interpolator EASE_IN_OUT = new CubicBezierInterpolator(0.42d, 0.0d, 0.58d, 1.0d);
    public static final Interpolator EASE_IN = new CubicBezierInterpolator(0.42d, 0.0d, 1.0d, 1.0d);
    public static final Interpolator SPRING_FALLBACK = new CubicBezierInterpolator(0.38d, 0.7d, 0.125d, 1.0d);
    public static final Interpolator SPRING_LEGACY = new SpringInterpolator(1.0d, 333.3333333333333d, 36.51483716701107d, 0.5d);
    public static final Interpolator SPRING_LEGACY_BEZIER = new CubicBezierInterpolator(0.23d, 1.0d, 0.32d, 1.0d);

    private IosMotion() {
    }

    static {
        SpringInterpolator springInterpolator = new SpringInterpolator(1.0d, 555.027d, 47.118d, 0.3831999897956848d);
        SPRING_26 = springInterpolator;
        SPRING = springInterpolator;
    }

    public static SpringForce spring(float f, float f2) {
        float f3 = (float) (6.283185307179586d / ((double) f2));
        return new SpringForce().setStiffness(f3 * f3).setDampingRatio(f);
    }

    public static SpringForce caSpring(float f, float f2, float f3) {
        return new SpringForce().setStiffness(f2 / f).setDampingRatio((float) (((double) f3) / (Math.sqrt(f2 * f) * 2.0d)));
    }

    public static SpringForce glassNonInteractive() {
        return spring(1.0f, 0.3f);
    }

    public static SpringForce glassInteractive() {
        return spring(0.85f, 0.3f);
    }

    public static SpringForce glassTracking() {
        return spring(0.85f, 0.08f);
    }

    public static SpringForce bounce(float f) {
        return caSpring(5.0f, 900.0f, f);
    }

    public static SpringAnimation configureVrrSpring(SpringAnimation springAnimation, final View view, final boolean z) {
        if (springAnimation == null) {
            return null;
        }
        springAnimation.setMinimumVisibleChange(z ? 0.002f : 1.0f);
        if (Build.VERSION.SDK_INT >= 34 && view != null) {
            springAnimation.addUpdateListener(new DynamicAnimation.OnAnimationUpdateListener() { // from class: org.telegram.ui.ios.IosMotion$$ExternalSyntheticLambda1
                public final void onAnimationUpdate(DynamicAnimation dynamicAnimation, float f, float f2) {
                    boolean z2 = z;
                    View view2 = view;
                    view2.setFrameContentVelocity(z2 ? Math.abs(f2) * Math.max(view2.getWidth(), IosColorTokens.chat_serviceMessage_components_withDefaultWallpaper_dateFillFloating) : Math.abs(f2));
                }
            });
        }
        return springAnimation;
    }

    public static final class SpringInterpolator implements Interpolator {
        private final double duration;
        private final double end;
        private final double w0;
        private final double zeta;

        public SpringInterpolator(double d, double d2, double d3, double d4) {
            this.w0 = Math.sqrt(d2 / d);
            this.zeta = d3 / (Math.sqrt(d2 * d) * 2.0d);
            this.duration = d4;
            this.end = value(d4);
        }

        private double value(double d) {
            double d2 = this.zeta;
            if (d2 < 1.0d) {
                double dSqrt = this.w0 * Math.sqrt(1.0d - (d2 * d2));
                double dExp = Math.exp((-this.zeta) * this.w0 * d);
                double d3 = d * dSqrt;
                return 1.0d - (dExp * (Math.cos(d3) + (((this.zeta * this.w0) / dSqrt) * Math.sin(d3))));
            }
            if (Math.abs(d2 - 1.0d) < 0.001d) {
                double d4 = this.w0;
                return 1.0d - (((d4 * d) + 1.0d) * Math.exp((-d4) * d));
            }
            double d5 = this.zeta;
            double dSqrt2 = Math.sqrt((d5 * d5) - 1.0d);
            double d6 = this.w0;
            double d7 = this.zeta;
            double d8 = (-d6) * (d7 - dSqrt2);
            double d9 = (-d6) * (d7 + dSqrt2);
            return 1.0d - (((Math.exp(d8 * d) * d9) - (Math.exp(d * d9) * d8)) / (d9 - d8));
        }

        @Override // android.animation.TimeInterpolator
        public float getInterpolation(float f) {
            if (f <= GlassRim.LIGHT_TOP) {
                return GlassRim.LIGHT_TOP;
            }
            if (f >= 1.0f) {
                return 1.0f;
            }
            return (float) (value(((double) f) * this.duration) / this.end);
        }
    }
}
