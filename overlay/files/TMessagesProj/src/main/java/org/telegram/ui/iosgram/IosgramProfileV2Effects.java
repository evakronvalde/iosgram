package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.DisplayCutout;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import java.util.ArrayList;
import java.util.Iterator;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LiteMode;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_stars.TL_starGiftUnique;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.blur3.drawable.GlassRim;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.ios.IosFonts;

public final class IosgramProfileV2Effects {
    private static final float CANONICAL_AVATAR_RADIUS = 50.0f;
    private static final float CANONICAL_AVATAR_START_Y = 123.0f;
    private static final float NECK_JOIN_START = 0.299f;
    private static final float CANONICAL_ISLAND_BOTTOM = 37.0f;
    private static final float CANONICAL_AVATAR_END_Y = 23.0f;
    private static final float[][] SUCTION_NECK_TABLE = {new float[]{NECK_JOIN_START, CANONICAL_ISLAND_BOTTOM, 5.6f, CANONICAL_ISLAND_BOTTOM, 8.5f, 44.3f, GlassRim.LIGHT_TOP, 46.6f}, new float[]{0.3125f, CANONICAL_ISLAND_BOTTOM, 11.4f, CANONICAL_ISLAND_BOTTOM, 17.6f, 41.3f, 15.1f, 48.6f}, new float[]{0.325f, CANONICAL_ISLAND_BOTTOM, 17.4f, CANONICAL_ISLAND_BOTTOM, 22.8f, 39.2f, 20.9f, 49.5f}, new float[]{0.35f, CANONICAL_ISLAND_BOTTOM, CANONICAL_AVATAR_END_Y, CANONICAL_ISLAND_BOTTOM, 28.4f, 39.4f, 27.6f, 50.4f}, new float[]{0.375f, CANONICAL_ISLAND_BOTTOM, 28.4f, CANONICAL_ISLAND_BOTTOM, 31.6f, 40.9f, 31.8f, 50.8f}, new float[]{0.4f, CANONICAL_ISLAND_BOTTOM, 33.1f, CANONICAL_ISLAND_BOTTOM, 33.5f, 41.2f, 34.4f, 50.9f}, new float[]{0.425f, CANONICAL_ISLAND_BOTTOM, CANONICAL_ISLAND_BOTTOM, CANONICAL_ISLAND_BOTTOM, 34.5f, 41.6f, 36.1f, 50.6f}, new float[]{0.45f, CANONICAL_ISLAND_BOTTOM, 41.0f, CANONICAL_ISLAND_BOTTOM, 34.8f, 42.1f, CANONICAL_ISLAND_BOTTOM, 50.1f}, new float[]{0.475f, CANONICAL_ISLAND_BOTTOM, 43.0f, CANONICAL_ISLAND_BOTTOM, 35.4f, 42.6f, 37.2f, 49.1f}, new float[]{0.5f, CANONICAL_ISLAND_BOTTOM, 44.7f, CANONICAL_ISLAND_BOTTOM, 34.9f, 42.2f, CANONICAL_ISLAND_BOTTOM, 48.1f}, new float[]{0.55f, CANONICAL_ISLAND_BOTTOM, 46.2f, CANONICAL_ISLAND_BOTTOM, 33.6f, 41.4f, 35.2f, 45.4f}, new float[]{0.6f, CANONICAL_ISLAND_BOTTOM, 45.7f, CANONICAL_ISLAND_BOTTOM, 33.4f, 42.1f, 32.1f, 42.3f}, new float[]{0.65f, CANONICAL_ISLAND_BOTTOM, 46.2f, CANONICAL_ISLAND_BOTTOM, 30.8f, 41.6f, 28.5f, 39.0f}, new float[]{0.7f, CANONICAL_ISLAND_BOTTOM, 44.7f, CANONICAL_ISLAND_BOTTOM, 28.0f, 41.2f, 24.5f, 35.4f}, new float[]{0.75f, CANONICAL_ISLAND_BOTTOM, 42.1f, CANONICAL_ISLAND_BOTTOM, 26.8f, 40.2f, 20.6f, 31.6f}, new float[]{0.8f, CANONICAL_ISLAND_BOTTOM, 40.9f, CANONICAL_ISLAND_BOTTOM, 25.0f, 38.5f, 16.5f, 27.7f}, new float[]{0.9f, CANONICAL_ISLAND_BOTTOM, 38.4f, CANONICAL_ISLAND_BOTTOM, 20.4f, 37.6f, 8.5f, 19.8f}, new float[]{1.0f, CANONICAL_ISLAND_BOTTOM, 37.2f, CANONICAL_ISLAND_BOTTOM, 16.0f, CANONICAL_ISLAND_BOTTOM, GlassRim.LIGHT_TOP, 11.9f}};
    private static final float[][] SIDE_GIFT_SLOTS = {new float[]{-1.68f, -0.32f, 0.96f}, new float[]{1.68f, -0.32f, 0.96f}, new float[]{-2.12f, 0.18f, 0.9f}, new float[]{2.12f, 0.18f, 0.9f}, new float[]{-1.58f, 0.68f, 0.94f}, new float[]{1.58f, 0.68f, 0.94f}};

    public interface OnOrbitGiftClickListener {
        void onGiftClick(TL_stars.SavedStarGift savedStarGift);
    }

    public static float UtilitiesClamp01(float f) {
        if (f < GlassRim.LIGHT_TOP) {
            return GlassRim.LIGHT_TOP;
        }
        if (f > 1.0f) {
            return 1.0f;
        }
        return f;
    }

    public static float headerColorCollapsePresence(float f) {
        if (f <= 0.4f) {
            return 1.0f;
        }
        if (f >= 0.9f) {
            return GlassRim.LIGHT_TOP;
        }
        float f2 = (f - 0.4f) / 0.5f;
        return 1.0f - ((f2 * f2) * (3.0f - (f2 * 2.0f)));
    }

    public static float lerp(float f, float f2, float f3) {
        return f + ((f2 - f) * f3);
    }

    private IosgramProfileV2Effects() {
    }

    public static void resolveIslandRect(View view, int i, RectF rectF) {
        WindowInsets rootWindowInsets;
        DisplayCutout displayCutoutM;
        Rect rect;
        if (Build.VERSION.SDK_INT >= 28 && (rootWindowInsets = view.getRootWindowInsets()) != null && (displayCutoutM = rootWindowInsets.getDisplayCutout()) != null && !displayCutoutM.getBoundingRects().isEmpty()) {
            float f = i;
            float f2 = f * 0.5f;
            Iterator it = displayCutoutM.getBoundingRects().iterator();
            while (true) {
                if (!it.hasNext()) {
                    rect = null;
                    break;
                }
                rect = (Rect) it.next();
                if (rect.top <= AndroidUtilities.dp(24.0f) && Math.abs(rect.exactCenterX() - f2) < 0.2f * f) {
                    break;
                }
            }
            if (rect != null && rect.width() > 0 && rect.height() > 0) {
                float fMax = Math.max(rect.width(), AndroidUtilities.dp(92.0f));
                float fExactCenterX = rect.exactCenterX();
                float f3 = fMax * 0.5f;
                rectF.set(fExactCenterX - f3, Math.max(GlassRim.LIGHT_TOP, rect.top), fExactCenterX + f3, rect.bottom);
                return;
            }
        }
        float f4 = i * 0.5f;
        float fDp = AndroidUtilities.dp(122.0f) * 0.5f;
        rectF.set(f4 - fDp, -AndroidUtilities.dp(26.0f), f4 + fDp, AndroidUtilities.dp(4.0f));
    }

    public static float suctionAvatarScale(float f) {
        float fUtilitiesClamp01 = UtilitiesClamp01(f);
        if (fUtilitiesClamp01 <= GlassRim.LIGHT_TOP) {
            return 1.0f;
        }
        return fUtilitiesClamp01 >= 1.0f ? GlassRim.LIGHT_TOP : (float) Math.pow(1.0d - ((double) fUtilitiesClamp01), 0.85d);
    }

    public static float suctionDarkenAlpha(float f) {
        float fUtilitiesClamp01 = UtilitiesClamp01((f - 0.26f) / 0.62f);
        return fUtilitiesClamp01 * fUtilitiesClamp01 * (3.0f - (fUtilitiesClamp01 * 2.0f));
    }

    public static void drawSuctionNeck(Canvas canvas, Path path, Paint paint, RectF rectF, float f, float f2, float f3, float f4) {
        float[][] fArr;
        float fUtilitiesClamp01 = UtilitiesClamp01(f4);
        if (fUtilitiesClamp01 < NECK_JOIN_START || rectF.bottom <= GlassRim.LIGHT_TOP) {
            return;
        }
        int i = 1;
        int length = SUCTION_NECK_TABLE.length - 1;
        while (true) {
            fArr = SUCTION_NECK_TABLE;
            if (i >= fArr.length) {
                break;
            }
            if (fArr[i][0] >= fUtilitiesClamp01) {
                length = i;
                break;
            }
            i++;
        }
        float[] fArr2 = fArr[Math.max(0, length - 1)];
        float[] fArr3 = fArr[length];
        float f5 = fArr3[0];
        float f6 = fArr2[0];
        float f7 = f5 - f6;
        float fUtilitiesClamp02 = f7 > 1.0E-5f ? UtilitiesClamp01((fUtilitiesClamp01 - f6) / f7) : 0.0f;
        float fLerp = lerp(fArr2[2], fArr3[2], fUtilitiesClamp02);
        float fLerp2 = lerp(fArr2[3], fArr3[3], fUtilitiesClamp02);
        float fLerp3 = lerp(fArr2[4], fArr3[4], fUtilitiesClamp02);
        float fLerp4 = lerp(fArr2[5], fArr3[5], fUtilitiesClamp02);
        float fLerp5 = lerp(fArr2[6], fArr3[6], fUtilitiesClamp02);
        float fLerp6 = lerp(fArr2[7], fArr3[7], fUtilitiesClamp02);
        float f8 = f3 / CANONICAL_AVATAR_RADIUS;
        float fMax = Math.max(AndroidUtilities.dpf2(4.0f), f2 - rectF.bottom) / Math.max(8.0f, lerp(CANONICAL_AVATAR_START_Y, CANONICAL_AVATAR_END_Y, fUtilitiesClamp01) - CANONICAL_ISLAND_BOTTOM);
        float f9 = rectF.bottom;
        float f10 = fLerp * f8;
        float fMin = Math.min(Math.max(GlassRim.LIGHT_TOP, (rectF.width() * 0.5f) - (rectF.height() * 0.5f)), 0.45f * f10);
        float f11 = ((fLerp2 - CANONICAL_ISLAND_BOTTOM) * fMax) + f9;
        float f12 = fLerp3 * f8;
        float f13 = ((fLerp4 - CANONICAL_ISLAND_BOTTOM) * fMax) + f9;
        float f14 = fLerp5 * f8;
        float f15 = ((fLerp6 - CANONICAL_ISLAND_BOTTOM) * fMax) + f9;
        path.reset();
        float f16 = f - fMin;
        path.moveTo(f16, f9 - AndroidUtilities.dpf2(1.0f));
        path.lineTo(f + fMin, f9 - AndroidUtilities.dpf2(1.0f));
        path.cubicTo(f + f10, f11, f + f12, f13, f + f14, f15);
        path.lineTo(f - f14, f15);
        path.cubicTo(f - f12, f13, f - f10, f11, f16, f9 - AndroidUtilities.dpf2(1.0f));
        path.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(-16777216);
        paint.setAlpha((int) (UtilitiesClamp01((fUtilitiesClamp01 - NECK_JOIN_START) / 0.08f) * 255.0f));
        canvas.drawPath(path, paint);
    }

    public static float erfcApprox(float f) {
        float fAbs = Math.abs(f);
        float f2 = 1.0f / ((0.3275911f * fAbs) + 1.0f);
        float fExp = ((((((((1.0614054f * f2) - 1.4531521f) * f2) + 1.4214138f) * f2) - 0.28449672f) * f2) + 0.2548296f) * f2 * ((float) Math.exp((-fAbs) * fAbs));
        return f >= GlassRim.LIGHT_TOP ? fExp : 2.0f - fExp;
    }

    public static boolean sampleAvatarBackdrop(Bitmap bitmap, int[] iArr) {
        boolean z;
        Bitmap bitmap2;
        Bitmap bitmapCopy;
        boolean z2 = false;
        z2 = false;
        if (bitmap == null || bitmap.isRecycled() || bitmap.getWidth() < 4 || bitmap.getHeight() < 4) {
            return false;
        }
        Bitmap bitmapCreateScaledBitmap = null;
        try {
            if (Build.VERSION.SDK_INT < 26 || bitmap.getConfig() != Bitmap.Config.HARDWARE) {
                bitmapCopy = bitmap;
                bitmap2 = null;
            } else {
                bitmapCopy = bitmap.copy(Bitmap.Config.ARGB_8888, false);
                if (bitmapCopy == null) {
                    if (bitmapCopy != null && bitmapCopy != bitmap && !bitmapCopy.isRecycled()) {
                        bitmapCopy.recycle();
                    }
                    return false;
                }
                bitmap2 = bitmapCopy;
            }
            try {
                int iMin = Math.min(24, Math.max(4, bitmapCopy.getWidth()));
                int iMin2 = Math.min(24, Math.max(4, bitmapCopy.getHeight()));
                Bitmap bitmap3 = ((bitmapCopy.getWidth() == iMin && bitmapCopy.getHeight() == iMin2 && bitmapCopy.getConfig() == Bitmap.Config.ARGB_8888) || (bitmapCreateScaledBitmap = Bitmap.createScaledBitmap(bitmapCopy, iMin, iMin2, true)) == null || bitmapCreateScaledBitmap == bitmapCopy) ? bitmapCopy : bitmapCreateScaledBitmap;
                int width = bitmap3.getWidth();
                int height = bitmap3.getHeight();
                int i = width * height;
                int[] iArr2 = new int[i];
                bitmap3.getPixels(iArr2, 0, width, 0, 0, width, height);
                int i2 = 0;
                long j = 0;
                long jRed = 0;
                long jGreen = 0;
                long jBlue = 0;
                while (i2 < i) {
                    int i3 = iArr2[i2];
                    z = z2;
                    try {
                        if (Color.alpha(i3) >= 128) {
                            jRed += (long) Color.red(i3);
                            jGreen += (long) Color.green(i3);
                            jBlue += (long) Color.blue(i3);
                            j++;
                        }
                        i2++;
                        z2 = z;
                    } catch (Throwable unused) {
                        if (bitmapCreateScaledBitmap != null && bitmapCreateScaledBitmap != bitmap && bitmapCreateScaledBitmap != bitmap2 && !bitmapCreateScaledBitmap.isRecycled()) {
                            bitmapCreateScaledBitmap.recycle();
                        }
                        if (bitmap2 != null && bitmap2 != bitmap && !bitmap2.isRecycled()) {
                            bitmap2.recycle();
                        }
                        return z;
                    }
                }
                z = z2;
                if (j == 0) {
                    if (bitmapCreateScaledBitmap != null && bitmapCreateScaledBitmap != bitmap && bitmapCreateScaledBitmap != bitmap2 && !bitmapCreateScaledBitmap.isRecycled()) {
                        bitmapCreateScaledBitmap.recycle();
                    }
                    if (bitmap2 != null && bitmap2 != bitmap && !bitmap2.isRecycled()) {
                        bitmap2.recycle();
                    }
                    return z;
                }
                float[] fArr = new float[3];
                Color.colorToHSV(Color.rgb((int) (jRed / j), (int) (jGreen / j), (int) (jBlue / j)), fArr);
                float f = fArr[1];
                if (f < 0.08f) {
                    fArr[0] = 215.0f;
                    fArr[1] = 0.24f;
                } else {
                    fArr[1] = Math.min(0.72f, Math.max(0.38f, f * 1.15f));
                }
                float f2 = fArr[0];
                float fMax = Math.max(0.28f, fArr[1] * 0.85f);
                float fMin = Math.min(0.78f, Math.max(0.46f, fArr[2] * 1.08f));
                float[] fArr2 = new float[3];
                fArr2[0] = f2;
                fArr2[1] = fMax;
                fArr2[2] = fMin;
                float f3 = (fArr[0] + 12.0f) % 360.0f;
                float fMin2 = Math.min(0.82f, fArr[1] * 1.05f);
                float fMin3 = Math.min(0.58f, Math.max(0.3f, fArr[2] * 0.82f));
                float[] fArr3 = new float[3];
                fArr3[0] = f3;
                fArr3[1] = fMin2;
                fArr3[2] = fMin3;
                iArr[0] = Color.HSVToColor(fArr2);
                iArr[1] = Color.HSVToColor(fArr3);
                if (bitmapCreateScaledBitmap != null && bitmapCreateScaledBitmap != bitmap && bitmapCreateScaledBitmap != bitmap2 && !bitmapCreateScaledBitmap.isRecycled()) {
                    bitmapCreateScaledBitmap.recycle();
                }
                if (bitmap2 != null && bitmap2 != bitmap && !bitmap2.isRecycled()) {
                    bitmap2.recycle();
                }
                return true;
            } catch (Throwable unused2) {
                z = z2;
            }
        } catch (Throwable unused3) {
            z = false;
            bitmap2 = null;
        }
        if (bitmap2 != null && bitmap2 != bitmap && !bitmap2.isRecycled()) {
            bitmap2.recycle();
        }
        return false;
    }

    public static class HeaderBackdropView extends View {
        private static final float[][] HALO_POINTS = {new float[]{-92.0f, -44.0f, 22.0f, 0.28f}, new float[]{92.0f, -44.0f, 22.0f, 0.28f}, new float[]{-124.0f, 4.0f, 20.0f, 0.22f}, new float[]{124.0f, 4.0f, 20.0f, 0.22f}, new float[]{-84.0f, 48.0f, 21.0f, 0.25f}, new float[]{84.0f, 48.0f, 21.0f, 0.25f}, new float[]{-44.0f, -72.0f, 18.0f, 0.2f}, new float[]{44.0f, -72.0f, 18.0f, 0.2f}, new float[]{-148.0f, -38.0f, 16.0f, 0.15f}, new float[]{148.0f, -38.0f, 16.0f, 0.15f}, new float[]{-140.0f, 52.0f, 16.0f, 0.14f}, new float[]{140.0f, 52.0f, 16.0f, 0.14f}};
        private float avatarCenterX;
        private float avatarCenterY;
        private float cachedAvatarCx;
        private float cachedAvatarCy;
        private int cachedCenter;
        private int cachedEdge;
        private LinearGradient cachedFadeMask;
        private float cachedFirstCardTop;
        private int cachedH;
        private int cachedPageBg;
        private RadialGradient cachedRadial;
        private int cachedW;
        private int centerColor;
        private float clubBeatPulse;
        private final Paint clubPaint;
        private float collapseProgress;
        private final int currentAccount;
        private int edgeColor;
        private float expandProgress;
        private float firstCardTopY;
        private final Paint gradientPaint;
        private boolean hasActiveColor;
        private long lastClubFrameMs;
        private float musicClubFactor;
        private boolean musicClubTarget;
        private int pageBgColor;
        private AnimatedEmojiDrawable patternDrawable;
        private long patternEmojiId;

        public HeaderBackdropView(Context context, int i) {
            super(context);
            this.pageBgColor = -855305;
            Paint paint = new Paint(1);
            IosFonts.onNewPaint(paint);
            this.gradientPaint = paint;
            Paint paint2 = new Paint(1);
            IosFonts.onNewPaint(paint2);
            this.clubPaint = paint2;
            this.cachedFirstCardTop = -1.0f;
            this.cachedAvatarCx = -1.0f;
            this.cachedAvatarCy = -1.0f;
            this.currentAccount = i;
        }

        public boolean hasHeaderColor() {
            return this.hasActiveColor && IosgramProfileV2Effects.headerColorCollapsePresence(this.collapseProgress) > 0.02f;
        }

        public float currentColorPresence() {
            return this.hasActiveColor ? IosgramProfileV2Effects.headerColorCollapsePresence(this.collapseProgress) : GlassRim.LIGHT_TOP;
        }

        public int getCenterColor() {
            return this.centerColor;
        }

        public int getEdgeColor() {
            return this.edgeColor;
        }

        public void setBackdropColors(boolean z, int i, int i2, int i3) {
            if (this.hasActiveColor == z && this.centerColor == i && this.edgeColor == i2 && this.pageBgColor == i3) {
                return;
            }
            this.hasActiveColor = z;
            this.centerColor = i | (-16777216);
            this.edgeColor = i2 | (-16777216);
            this.pageBgColor = i3 | (-16777216);
            this.cachedRadial = null;
            this.cachedFadeMask = null;
            invalidate();
        }

        public void setPatternEmojiId(long j) {
            if (this.patternEmojiId == j) {
                return;
            }
            AnimatedEmojiDrawable animatedEmojiDrawable = this.patternDrawable;
            if (animatedEmojiDrawable != null) {
                animatedEmojiDrawable.removeView(this);
                this.patternDrawable = null;
            }
            this.patternEmojiId = j;
            if (j != 0) {
                AnimatedEmojiDrawable animatedEmojiDrawableMake = AnimatedEmojiDrawable.make(this.currentAccount, 3, j);
                this.patternDrawable = animatedEmojiDrawableMake;
                animatedEmojiDrawableMake.addView(this);
            }
            invalidate();
        }

        public void updateGeometry(float f, float f2, float f3, float f4, float f5) {
            boolean z = Math.abs(this.firstCardTopY - f3) > 0.5f || Math.abs(this.avatarCenterX - f) > 0.5f || Math.abs(this.avatarCenterY - f2) > 0.5f;
            this.avatarCenterX = f;
            this.avatarCenterY = f2;
            this.firstCardTopY = f3;
            this.collapseProgress = f4;
            this.expandProgress = f5;
            if (z) {
                this.cachedRadial = null;
                this.cachedFadeMask = null;
            }
            invalidate();
        }

        public void setMusicClubActive(boolean z) {
            if (this.musicClubTarget != z) {
                this.musicClubTarget = z;
                this.lastClubFrameMs = SystemClock.uptimeMillis();
                invalidate();
            }
        }

        public float getAvatarBeatScale() {
            if (this.musicClubFactor <= 0.005f || !LiteMode.isEnabled(4112)) {
                return 1.0f;
            }
            return (this.musicClubFactor * 0.045f * this.clubBeatPulse) + 1.0f;
        }

        @Override // android.view.View
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            AnimatedEmojiDrawable animatedEmojiDrawable = this.patternDrawable;
            if (animatedEmojiDrawable != null) {
                animatedEmojiDrawable.addView(this);
            }
        }

        @Override // android.view.View
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            AnimatedEmojiDrawable animatedEmojiDrawable = this.patternDrawable;
            if (animatedEmojiDrawable != null) {
                animatedEmojiDrawable.removeView(this);
            }
        }

                                                                                        /*  JADX ERROR: Types fix failed
            jadx.core.utils.exceptions.JadxRuntimeException: Type update failed for variable: r15v2 ??, new type: long
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:109)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:59)
            	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryPossibleTypes(FixTypesVisitor.java:186)
            	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.deduceType(FixTypesVisitor.java:245)
            	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryDeduceTypes(FixTypesVisitor.java:224)
            	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.visit(FixTypesVisitor.java:94)
            Caused by: java.lang.NullPointerException: Cannot invoke "jadx.core.dex.instructions.args.InsnArg.getType()" because "arg" is null
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.verifyType(TypeUpdate.java:210)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.queueTypeUpdate(TypeUpdate.java:171)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.sameFirstArgListener(TypeUpdate.java:454)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.requestUpdate(TypeUpdate.java:310)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.runUpdate(TypeUpdate.java:124)
            	at jadx.core.dex.visitors.typeinference.TypeUpdate.apply(TypeUpdate.java:91)
            	... 5 more
            */
        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final int w = getWidth();
            final int h = getHeight();
            if (w <= 0 || h <= 0) return;

            // Step Night Club envelope (0.9s fade-in, 0.6s fade-out)
            final long now = SystemClock.uptimeMillis();
            if (lastClubFrameMs == 0L) lastClubFrameMs = now;
            final float dt = Math.min(0.05f, Math.max(0f, (now - lastClubFrameMs) / 1000f));
            lastClubFrameMs = now;
            if (musicClubTarget && musicClubFactor < 1f) {
                musicClubFactor = Math.min(1f, musicClubFactor + dt / 0.90f);
            } else if (!musicClubTarget && musicClubFactor > 0f) {
                musicClubFactor = Math.max(0f, musicClubFactor - dt / 0.60f);
            }
            if (musicClubFactor > 0.005f) {
                final double tSec = now / 1000.0;
                final float wave1 = (float) Math.max(0.0, Math.sin(tSec * 6.8));
                final float wave2 = (float) Math.max(0.0, Math.sin(tSec * 3.4 + 1.1));
                clubBeatPulse = UtilitiesClamp01(0.65f * wave1 * wave1 + 0.35f * wave2);
            } else {
                clubBeatPulse = 0f;
            }

            if (!hasActiveColor) {
                if (musicClubTarget || musicClubFactor > 0.005f) {
                    postInvalidateOnAnimation();
                }
                return;
            }

            final float presence = headerColorCollapsePresence(collapseProgress);
            if (presence <= 0.005f) {
                return;
            }

            final float sigma = dpf2(24f);
            final float middleY = Math.max(dpf2(120f), firstCardTopY + dpf2(24f));
            final float fadeBottomY = Math.min(h, middleY + 3.0f * sigma);

            if (cachedRadial == null || cachedW != w || cachedH != h
                || cachedCenter != centerColor || cachedEdge != edgeColor || cachedPageBg != pageBgColor
                || Math.abs(cachedFirstCardTop - firstCardTopY) > 1f
                || Math.abs(cachedAvatarCx - avatarCenterX) > 1f
                || Math.abs(cachedAvatarCy - avatarCenterY) > 1f) {
                cachedW = w;
                cachedH = h;
                cachedCenter = centerColor;
                cachedEdge = edgeColor;
                cachedPageBg = pageBgColor;
                cachedFirstCardTop = firstCardTopY;
                cachedAvatarCx = avatarCenterX;
                cachedAvatarCy = avatarCenterY;

                final float rad = Math.max(w * 0.72f, dpf2(220f));
                cachedRadial = new RadialGradient(
                    avatarCenterX > 0 ? avatarCenterX : w * 0.5f,
                    avatarCenterY > 0 ? avatarCenterY : dpf2(136f),
                    rad,
                    centerColor,
                    edgeColor,
                    Shader.TileMode.CLAMP
                );

                // 17-stop Gaussian erfc vertical fade from edgeColor -> pageBgColor
                final int stops = 17;
                final int[] fadeColors = new int[stops];
                final float[] fadePos = new float[stops];
                final float fadeStart = Math.max(0f, middleY - 3.0f * sigma);
                final float span = Math.max(dpf2(24f), fadeBottomY - fadeStart);
                final float invSqrt2Sigma = 1.0f / (1.41421356f * sigma);
                for (int i = 0; i < stops; i++) {
                    final float frac = i / (float) (stops - 1);
                    final float y = fadeStart + frac * span;
                    final float weight = 0.5f * erfcApprox((y - middleY) * invSqrt2Sigma);
                    // Blend smoothly into pageBgColor
                    fadeColors[i] = ColorUtils.blendARGB(edgeColor, pageBgColor, 1f - UtilitiesClamp01(weight));
                    fadePos[i] = UtilitiesClamp01(y / Math.max(1f, fadeBottomY));
                }
                fadePos[0] = 0f;
                fadePos[stops - 1] = 1f;
                cachedFadeMask = new LinearGradient(0f, 0f, 0f, fadeBottomY, fadeColors, fadePos, Shader.TileMode.CLAMP);
            }

            // 1. Base edge->page Gaussian erfc vertical backdrop
            gradientPaint.setShader(cachedFadeMask);
            gradientPaint.setAlpha((int) (255f * presence));
            canvas.drawRect(0f, 0f, w, fadeBottomY, gradientPaint);

            // 2. Center glow around avatar fading well before middleY
            final float glowAlpha = presence * (1f - 0.55f * expandProgress);
            if (glowAlpha > 0.01f) {
                gradientPaint.setShader(cachedRadial);
                gradientPaint.setAlpha((int) (210f * glowAlpha));
                canvas.drawRect(0f, 0f, w, Math.min(fadeBottomY, middleY - sigma * 0.4f), gradientPaint);
            }

            // 3. Night Club beat-reactive light pools on colored header (ProfileClubLightView.swift)
            if (musicClubFactor > 0.005f && LiteMode.isEnabled(LiteMode.FLAG_ANIMATED_EMOJI_CHAT)) {
                final double t = now / 1000.0;
                final int neonA = boostNeon(centerColor, 28f);
                final int neonB = boostNeon(edgeColor, -34f);
                final float poolR = w * (0.42f + 0.08f * clubBeatPulse);
                final float lx1 = w * (0.30f + 0.16f * (float) Math.sin(t * 1.7));
                final float ly1 = (avatarCenterY > 0 ? avatarCenterY : dpf2(130f)) + dpf2(20f) * (float) Math.cos(t * 2.1);
                clubPaint.setShader(new RadialGradient(lx1, ly1, poolR,
                    ColorUtils.setAlphaComponent(neonA, (int) (120 * musicClubFactor * presence * (0.55f + 0.45f * clubBeatPulse))),
                    Color.TRANSPARENT, Shader.TileMode.CLAMP));
                canvas.drawRect(0f, 0f, w, middleY, clubPaint);

                final float lx2 = w * (0.70f + 0.16f * (float) Math.cos(t * 1.4 + 0.8));
                final float ly2 = (avatarCenterY > 0 ? avatarCenterY : dpf2(130f)) + dpf2(26f) * (float) Math.sin(t * 1.9);
                clubPaint.setShader(new RadialGradient(lx2, ly2, poolR * 0.92f,
                    ColorUtils.setAlphaComponent(neonB, (int) (105 * musicClubFactor * presence * (0.50f + 0.50f * clubBeatPulse))),
                    Color.TRANSPARENT, Shader.TileMode.CLAMP));
                canvas.drawRect(0f, 0f, w, middleY, clubPaint);
            }

            // 4. Radial background emoji pattern halo around the 120dp avatar
            if (patternDrawable != null && collapseProgress < 0.85f && expandProgress < 0.7f) {
                final float patternMaster = presence * (1f - collapseProgress / 0.85f) * (1f - expandProgress / 0.7f);
                final int tint = ColorUtils.blendARGB(edgeColor, Color.BLACK, 0.28f);
                patternDrawable.setColorFilter(new android.graphics.PorterDuffColorFilter(tint, android.graphics.PorterDuff.Mode.SRC_IN));
                final float cx = avatarCenterX > 0 ? avatarCenterX : w * 0.5f;
                final float cy = avatarCenterY > 0 ? avatarCenterY : dpf2(136f);
                for (float[] pt : HALO_POINTS) {
                    final float px = cx + dpf2(pt[0]);
                    final float py = cy + dpf2(pt[1]);
                    if (py > middleY - dpf2(12f) || py < dpf2(16f)) continue;
                    final int half = dp(pt[2] * 0.5f);
                    patternDrawable.setAlpha((int) (255f * pt[3] * patternMaster));
                    patternDrawable.setBounds((int) (px - half), (int) (py - half), (int) (px + half), (int) (py + half));
                    patternDrawable.draw(canvas);
                }
            }

            if (musicClubTarget || musicClubFactor > 0.005f) {
                postInvalidateOnAnimation();
            }
        }

        private static int boostNeon(int i, float f) {
            float[] fArr = new float[3];
            Color.colorToHSV(i, fArr);
            fArr[0] = ((fArr[0] + f) + 360.0f) % 360.0f;
            fArr[1] = Math.min(1.0f, Math.max(0.65f, fArr[1] * 1.25f));
            fArr[2] = 1.0f;
            return Color.HSVToColor(fArr);
        }
    }

    public static final class OrbitGiftSlot {
        public float depthZ;
        public float drawAlpha;
        public float drawScale;
        public float drawX;
        public float drawY;
        public final ImageReceiver imageReceiver;
        public final TL_stars.SavedStarGift savedGift;
        public final int slotIndex;
        public final int totalSlots;

        OrbitGiftSlot(View view, TL_stars.SavedStarGift savedStarGift, int i, int i2) {
            this.savedGift = savedStarGift;
            this.slotIndex = i;
            this.totalSlots = Math.max(1, i2);
            ImageReceiver imageReceiver = new ImageReceiver(view);
            this.imageReceiver = imageReceiver;
            imageReceiver.setAllowStartLottieAnimation(false);
            imageReceiver.setAutoRepeat(0);
        }
    }

    public static final class GiftOrbitsController {
        private OnOrbitGiftClickListener clickListener;
        private float downX;
        private float downY;
        private boolean draggingOrbit;
        private final View hostView;
        private long lastStepMs;
        private int lastTickStep;
        private long openStartMs;
        private final ArrayList<OrbitGiftSlot> slots = new ArrayList<>(6);
        private float spinAngleRad;
        private float spinVelocityRad;

        public GiftOrbitsController(View view) {
            this.hostView = view;
        }

        public void setOnGiftClickListener(OnOrbitGiftClickListener onOrbitGiftClickListener) {
            this.clickListener = onOrbitGiftClickListener;
        }

        public boolean hasGifts() {
            return !this.slots.isEmpty();
        }

        public void onAttached() {
            for (int i = 0; i < this.slots.size(); i++) {
                this.slots.get(i).imageReceiver.onAttachedToWindow();
            }
        }

        public void onDetached() {
            for (int i = 0; i < this.slots.size(); i++) {
                this.slots.get(i).imageReceiver.onDetachedFromWindow();
            }
        }

        public void bindGifts(StarsController.GiftsList giftsList) {
            ArrayList arrayList = new ArrayList(6);
            if (giftsList != null && giftsList.gifts != null) {
                for (int i = 0; i < 2 && arrayList.size() < 6; i++) {
                    for (int i2 = 0; i2 < giftsList.gifts.size() && arrayList.size() < 6; i2++) {
                        TL_stars.SavedStarGift savedStarGift = giftsList.gifts.get(i2);
                        if (savedStarGift != null && !savedStarGift.unsaved && savedStarGift.gift != null && savedStarGift.gift.getDocument() != null) {
                            boolean z = savedStarGift.pinned_to_top || (savedStarGift.gift instanceof TL_stars.TL_starGiftUnique);
                            if ((i == 0 && z) || (i == 1 && !z && !arrayList.contains(savedStarGift))) {
                                arrayList.add(savedStarGift);
                            }
                        }
                    }
                }
            }
            if (arrayList.size() == this.slots.size()) {
                boolean same = true;
                for (int i3 = 0; i3 < arrayList.size(); i3++) {
                    if (!(((TL_stars.SavedStarGift) arrayList.get(i3)).saved_id == this.slots.get(i3).savedGift.saved_id && ((TL_stars.SavedStarGift) arrayList.get(i3)).msg_id == this.slots.get(i3).savedGift.msg_id)) {
                        same = false;
                        break;
                    }
                }
                if (same) {
                    return;
                }
            }
            onDetached();
            this.slots.clear();
            for (int i4 = 0; i4 < arrayList.size(); i4++) {
                TL_stars.SavedStarGift savedStarGift2 = (TL_stars.SavedStarGift) arrayList.get(i4);
                OrbitGiftSlot orbitGiftSlot = new OrbitGiftSlot(this.hostView, savedStarGift2, i4, arrayList.size());
                TLRPC.Document document = savedStarGift2.gift.getDocument();
                orbitGiftSlot.imageReceiver.setImage(ImageLocation.getForDocument(document), "44_44", ImageLocation.getForDocument(FileLoader.getClosestPhotoSizeWithSize(document.thumbs, 90), document), "44_44", (Drawable) null, 0L, (String) null, savedStarGift2, 0);
                if (this.hostView.isAttachedToWindow()) {
                    orbitGiftSlot.imageReceiver.onAttachedToWindow();
                }
                this.slots.add(orbitGiftSlot);
            }
            if (this.openStartMs == 0) {
                this.openStartMs = SystemClock.uptimeMillis();
            }
            this.hostView.invalidate();
        }

        /** 33f #1: ProfileGiftsCoverComponent.swift — three tilted 3D orbits around the avatar */
        private static final float[] ORBIT_RADIUS_DP = {96.0f, 132.0f, 166.0f};
        private static final float[] ORBIT_TILT_DEG = {20.0f, -17.0f, 11.0f};
        private static final float ORBIT_SPEED_RAD = 0.35f;
        /** vertical squash of an orbit seen from slightly above */
        private static final float ORBIT_PITCH = 0.30f;
        private static final int MAX_PLAYING_GIFTS = 3;

        public void stepAndProject(float cx, float cy, float avatarRadius, float minY, float collapse, float expand) {
            if (this.slots.isEmpty()) {
                return;
            }
            final long now = SystemClock.uptimeMillis();
            if (this.openStartMs == 0) {
                this.openStartMs = now;
            }
            long last = this.lastStepMs;
            if (last == 0) {
                last = now;
            }
            final float dt = Math.min(0.05f, Math.max(0.0f, (now - last) / 1000.0f));
            this.lastStepMs = now;
            final boolean reduceMotion = org.telegram.messenger.SharedConfig.getDevicePerformanceClass() == org.telegram.messenger.SharedConfig.PERFORMANCE_CLASS_LOW
                || !org.telegram.messenger.LiteMode.isEnabled(org.telegram.messenger.LiteMode.FLAG_ANIMATED_EMOJI_CHAT);
            if (!this.draggingOrbit) {
                this.spinAngleRad += (reduceMotion ? 0.0f : ORBIT_SPEED_RAD * dt) + this.spinVelocityRad * dt;
                this.spinVelocityRad *= (float) Math.pow(0.05d, dt);
                if (Math.abs(this.spinVelocityRad) < 0.015f) {
                    this.spinVelocityRad = 0.0f;
                }
            }
            final float open = UtilitiesClamp01((now - this.openStartMs) / 520.0f);
            final float openEase = 1.0f - ((float) Math.pow(1.0d - open, 3.0d));
            final float collapseK = UtilitiesClamp01(collapse / 0.7f);
            final float shrink = 1.0f - (collapseK * collapseK);
            final float expandGrow = 1.0f + (0.35f * expand);
            final float visibility = (1.0f - collapseK) * openEase * (1.0f - UtilitiesClamp01(1.4f * expand));
            final int width = this.hostView.getWidth();
            final float edge = AndroidUtilities.dpf2(20.0f);
            final int n = this.slots.size();
            int playing = 0;
            for (int i = 0; i < n; i++) {
                final OrbitGiftSlot slot = this.slots.get(i);
                final int orbit = i % 3;
                final int onOrbit = (n + 2 - orbit) / 3;
                final int idxOnOrbit = i / 3;
                final float radius = AndroidUtilities.dpf2(ORBIT_RADIUS_DP[orbit]) * openEase * shrink * expandGrow;
                final double tilt = Math.toRadians(ORBIT_TILT_DEG[orbit]);
                // inner orbits run a bit faster, alternating direction like the iOS cover
                final float dir = orbit == 1 ? -1.0f : 1.0f;
                final float speedK = orbit == 0 ? 1.15f : orbit == 1 ? 0.9f : 0.75f;
                final double theta = dir * this.spinAngleRad * speedK + (Math.PI * 2.0d * idxOnOrbit / Math.max(1, onOrbit)) + orbit * 0.9d + Math.PI / 2.0d;
                final float ox = (float) (radius * Math.cos(theta));
                final float oyFlat = (float) (radius * Math.sin(theta) * ORBIT_PITCH);
                final float depth = (float) Math.sin(theta); // > 0 — in front of the avatar
                final float rx = (float) (ox * Math.cos(tilt) - oyFlat * Math.sin(tilt));
                final float ry = (float) (ox * Math.sin(tilt) + oyFlat * Math.cos(tilt));
                float x = cx + rx;
                if (width > 0) {
                    x = Math.max(edge, Math.min(width - edge, x));
                }
                slot.drawX = x;
                slot.drawY = Math.max(minY, cy + ry);
                final boolean behind = depth < 0.0f && Math.abs(rx) < avatarRadius * 1.05f;
                slot.depthZ = behind ? -1.0f : depth;
                slot.drawScale = (0.78f + 0.24f * (depth * 0.5f + 0.5f)) * ((0.45f * shrink) + 0.55f);
                slot.drawAlpha = (behind ? 0.45f : 0.62f + 0.36f * (depth * 0.5f + 0.5f)) * visibility;
                final org.telegram.ui.Components.RLottieDrawable lottie = slot.imageReceiver.getLottieAnimation();
                if (lottie != null) {
                    final boolean play = !reduceMotion && depth > 0.15f && slot.drawAlpha > 0.5f && playing < MAX_PLAYING_GIFTS;
                    if (play) {
                        playing++;
                        slot.imageReceiver.setAllowStartLottieAnimation(true);
                        if (!lottie.isRunning()) {
                            lottie.setAutoRepeat(1);
                            lottie.start();
                        }
                    } else if (lottie.isRunning()) {
                        lottie.stop();
                    }
                }
            }
            if (visibility > 0.01f && (!reduceMotion || open < 1.0f || this.spinVelocityRad != 0.0f)) {
                this.hostView.postInvalidateOnAnimation();
            }
        }

        public void drawHemisphere(Canvas canvas, boolean z) {
            if (this.slots.isEmpty()) {
                return;
            }
            float fDpf2 = AndroidUtilities.dpf2(36.0f);
            for (int i = 0; i < this.slots.size(); i++) {
                OrbitGiftSlot orbitGiftSlot = this.slots.get(i);
                if ((orbitGiftSlot.depthZ >= GlassRim.LIGHT_TOP) == z && orbitGiftSlot.drawAlpha > 0.02f) {
                    float f = orbitGiftSlot.drawScale * fDpf2;
                    orbitGiftSlot.imageReceiver.setAlpha(orbitGiftSlot.drawAlpha);
                    float f2 = 0.5f * f;
                    orbitGiftSlot.imageReceiver.setImageCoords(orbitGiftSlot.drawX - f2, orbitGiftSlot.drawY - f2, f, f);
                    orbitGiftSlot.imageReceiver.draw(canvas);
                }
            }
        }

        public boolean onTouchEvent(MotionEvent motionEvent, float f, float f2, float f3, float f4, float f5) {
            OrbitGiftSlot orbitGiftSlotFindHitSlot;
            OnOrbitGiftClickListener onOrbitGiftClickListener;
            if (this.slots.isEmpty() || f4 > 0.65f || f5 > 0.4f) {
                this.draggingOrbit = false;
                return false;
            }
            float x = motionEvent.getX();
            float y = motionEvent.getY();
            int actionMasked = motionEvent.getActionMasked();
            if (actionMasked == 0) {
                OrbitGiftSlot orbitGiftSlotFindHitSlot2 = findHitSlot(x, y);
                float f6 = y - f2;
                float fHypot = (float) Math.hypot(x - f, f6);
                if (orbitGiftSlotFindHitSlot2 == null && (fHypot <= 0.95f * f3 || fHypot >= AndroidUtilities.dpf2(176.0f) || Math.abs(f6) >= AndroidUtilities.dpf2(70.0f))) {
                    return false;
                }
                this.downX = x;
                this.downY = y;
                this.draggingOrbit = false;
                this.lastTickStep = (int) Math.floor(this.spinAngleRad / 0.55f);
                return orbitGiftSlotFindHitSlot2 != null;
            }
            if (actionMasked != 1) {
                if (actionMasked == 2) {
                    float f7 = x - this.downX;
                    float f8 = y - this.downY;
                    if (!this.draggingOrbit && Math.abs(f7) > AndroidUtilities.touchSlop && Math.abs(f7) > Math.abs(f8) * 1.25f) {
                        this.draggingOrbit = true;
                        if (this.hostView.getParent() != null) {
                            this.hostView.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                    }
                    if (this.draggingOrbit) {
                        float fMax = (x - this.downX) / Math.max(AndroidUtilities.dpf2(80.0f), f3 * 1.3f);
                        float f9 = this.spinAngleRad + fMax;
                        this.spinAngleRad = f9;
                        this.spinVelocityRad = fMax * 35.0f;
                        this.downX = x;
                        this.downY = y;
                        int iFloor = (int) Math.floor(f9 / 0.55f);
                        if (iFloor != this.lastTickStep) {
                            this.lastTickStep = iFloor;
                            try {
                                this.hostView.performHapticFeedback(4);
                            } catch (Throwable unused) {
                            }
                        }
                        this.hostView.invalidate();
                        return true;
                    }
                } else if (actionMasked == 3) {
                    this.draggingOrbit = false;
                }
            } else {
                if (!this.draggingOrbit && (orbitGiftSlotFindHitSlot = findHitSlot(x, y)) != null && (onOrbitGiftClickListener = this.clickListener) != null) {
                    onOrbitGiftClickListener.onGiftClick(orbitGiftSlotFindHitSlot.savedGift);
                    return true;
                }
                this.draggingOrbit = false;
            }
            return this.draggingOrbit;
        }

        public OrbitGiftSlot findHitSlot(float f, float f2) {
            float fDpf2 = AndroidUtilities.dpf2(24.0f);
            OrbitGiftSlot orbitGiftSlot = null;
            float f3 = -99.0f;
            for (int i = 0; i < this.slots.size(); i++) {
                OrbitGiftSlot orbitGiftSlot2 = this.slots.get(i);
                if (orbitGiftSlot2.drawAlpha > 0.15f) {
                    float f4 = f - orbitGiftSlot2.drawX;
                    float f5 = f2 - orbitGiftSlot2.drawY;
                    if ((f4 * f4) + (f5 * f5) <= fDpf2 * fDpf2 && orbitGiftSlot2.depthZ >= f3) {
                        f3 = orbitGiftSlot2.depthZ;
                        orbitGiftSlot = orbitGiftSlot2;
                    }
                }
            }
            return orbitGiftSlot;
        }
    }
}
