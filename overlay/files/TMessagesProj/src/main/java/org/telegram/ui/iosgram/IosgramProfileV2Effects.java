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
import java.util.Random;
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
import org.telegram.ui.ActionBar.Theme;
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
        private float clubBassLevel;
        private final Paint clubPaint;
        private final Paint clubDimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] clubDropPos = new float[32];  // 8 * (x, y, radiusPx, glow)
        private final float[] clubDropTint = new float[32]; // 8 * (r, g, b, 0)
        private int clubDropCount;
        private Object clubRuntimeShader; // android.graphics.RuntimeShader on API 33+
        private boolean clubShaderTried;
        private float collapseProgress;
        private final int currentAccount;
        private int edgeColor;
        private float expandProgress;
        private float firstCardTopY;
        private final Paint gradientPaint;
        private boolean hasActiveColor;
        private long lastClubFrameMs;
        private long lastClubInvalidateMs;
        private float musicClubFactor;
        private boolean musicClubTarget;
        private int pageBgColor;
        private AnimatedEmojiDrawable patternDrawable;
        private long patternEmojiId;
        private int lastPatternTint;
        private android.graphics.PorterDuffColorFilter cachedPatternFilter;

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

        private boolean ambientOrbits;
        private final android.graphics.Path starPath = new android.graphics.Path();
        private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public void setAmbientOrbits(boolean enabled) {
            if (this.ambientOrbits != enabled) {
                this.ambientOrbits = enabled;
                invalidate();
            }
        }

        public void setMusicClubActive(boolean z) {
            if (this.musicClubTarget != z) {
                this.musicClubTarget = z;
                this.lastClubFrameMs = SystemClock.uptimeMillis();
                this.lastClubInvalidateMs = 0L;
                invalidate();
            }
        }

        private void scheduleClubFrame(long now) {
            if ((!musicClubTarget && musicClubFactor <= 0.005f)
                    || headerColorCollapsePresence(collapseProgress) <= 0.02f || expandProgress >= 0.7f
                    || !isAttachedToWindow() || getVisibility() != View.VISIBLE || getWindowVisibility() != View.VISIBLE
                    || !org.telegram.messenger.ApplicationLoader.isScreenOn
                    || org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
                return;
            }
            // ~20 fps smooth ambient club pulse instead of unbounded 120 Hz GPU shader rebuilds
            postInvalidateDelayed(50L);
        }

        public float getClubFactor() {
            return this.musicClubFactor;
        }

        public float getClubBass() {
            return this.clubBassLevel;
        }

        public float getClubBeat() {
            return this.clubBeatPulse;
        }

        public void setClubGiftDrops(int count, float[] pos, float[] tint) {
            final int clamped = Math.max(0, Math.min(8, count));
            this.clubDropCount = clamped;
            if (clamped > 0 && pos != null && tint != null) {
                System.arraycopy(pos, 0, this.clubDropPos, 0, Math.min(clamped * 4, pos.length));
                System.arraycopy(tint, 0, this.clubDropTint, 0, Math.min(clamped * 4, tint.length));
            }
        }

        private void drawProfileClubLight(Canvas canvas, int w, float middleY, float presence) {
            final float club = UtilitiesClamp01(this.musicClubFactor * presence * (1f - this.expandProgress));
            if (club <= 0.005f) {
                return;
            }
            final float cx = avatarCenterX > 0 ? avatarCenterX : w * 0.5f;
            final float cy = avatarCenterY > 0 ? avatarCenterY : dpf2(130f);
            final float avR = dpf2(CANONICAL_AVATAR_RADIUS);
            final int fallbackColor = hasActiveColor ? centerColor : org.telegram.ui.ios.IosColors.accent();
            final float fbR = Color.red(fallbackColor) / 255f;
            final float fbG = Color.green(fallbackColor) / 255f;
            final float fbB = Color.blue(fallbackColor) / 255f;

            // API 33+: exact AGSL port of Telegram-iOS ProfileClubLight.metal (profileClubFragment)
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                if (!this.clubShaderTried) {
                    this.clubShaderTried = true;
                    try (java.io.InputStream is = getResources().openRawResource(org.telegram.messenger.R.raw.ios_profile_club)) {
                        final java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                        final byte[] buf = new byte[1024];
                        int n;
                        while ((n = is.read(buf)) > 0) {
                            bos.write(buf, 0, n);
                        }
                        final String src = bos.toString("UTF-8");
                        this.clubRuntimeShader = new android.graphics.RuntimeShader(src);
                    } catch (Throwable ignore) {
                        this.clubRuntimeShader = null;
                    }
                }
                if (this.clubRuntimeShader instanceof android.graphics.RuntimeShader) {
                    try {
                        final android.graphics.RuntimeShader sh = (android.graphics.RuntimeShader) this.clubRuntimeShader;
                        sh.setFloatUniform("uSize", (float) w, middleY);
                        sh.setFloatUniform("uCenter", cx, cy);
                        sh.setFloatUniform("uAvatarR", avR);
                        sh.setFloatUniform("uClub", club);
                        sh.setFloatUniform("uBass", this.clubBassLevel);
                        sh.setFloatUniform("uBeat", this.clubBeatPulse);
                        sh.setFloatUniform("uFallback", fbR, fbG, fbB);
                        sh.setIntUniform("uCount", this.clubDropCount);
                        sh.setFloatUniform("uDropPos", this.clubDropPos);
                        sh.setFloatUniform("uDropTint", this.clubDropTint);
                        clubPaint.setShader(sh);
                        clubPaint.setAlpha(255);
                        canvas.drawRect(0f, 0f, w, middleY, clubPaint);
                        clubPaint.setShader(null);
                        return;
                    } catch (Throwable ignore) {
                        this.clubRuntimeShader = null;
                    }
                }
            }

            // API < 33 fallback: exact same math as ProfileClubLight.metal using Gaussian-approximated RadialGradients
            final float dim = UtilitiesClamp01(club * (0.50f - 0.14f * this.clubBassLevel));
            clubDimPaint.setColor(Color.argb(Math.round(dim * 255f), 0, 0, 0));
            canvas.drawRect(0f, 0f, w, middleY, clubDimPaint);

            float sumR = 0f, sumG = 0f, sumB = 0f;
            for (int i = 0; i < this.clubDropCount; i++) {
                final int k = i * 4;
                final float dx = this.clubDropPos[k];
                final float dy = this.clubDropPos[k + 1];
                final float dr = Math.max(dpf2(12f), this.clubDropPos[k + 2]);
                final float glow = UtilitiesClamp01(this.clubDropPos[k + 3]);
                final float tr = this.clubDropTint[k];
                final float tg = this.clubDropTint[k + 1];
                final float tb = this.clubDropTint[k + 2];
                sumR += tr;
                sumG += tg;
                sumB += tb;
                final float reach = dr * 2.6f;
                final float peak = UtilitiesClamp01((0.10f + 0.32f * glow) * club);
                final int rgb = Color.rgb(Math.round(tr * 255f), Math.round(tg * 255f), Math.round(tb * 255f));
                clubPaint.setShader(new RadialGradient(
                    dx, dy, reach * 1.9f,
                    new int[]{
                        ColorUtils.setAlphaComponent(rgb, Math.round(peak * 255f)),
                        ColorUtils.setAlphaComponent(rgb, Math.round(peak * 0.37f * 255f)),
                        Color.TRANSPARENT
                    },
                    new float[]{0f, 0.52f, 1f},
                    Shader.TileMode.CLAMP
                ));
                canvas.drawCircle(dx, dy, reach * 1.9f, clubPaint);
            }

            final int flashRgb = this.clubDropCount > 0
                ? Color.rgb(
                    Math.round((sumR / this.clubDropCount) * 255f),
                    Math.round((sumG / this.clubDropCount) * 255f),
                    Math.round((sumB / this.clubDropCount) * 255f))
                : fallbackColor;
            final float flashPeak = UtilitiesClamp01(0.22f * this.clubBeatPulse * club);
            if (flashPeak > 0.004f) {
                final float flashR = avR * 3.2f;
                clubPaint.setShader(new RadialGradient(
                    cx, cy, flashR,
                    ColorUtils.setAlphaComponent(flashRgb, Math.round(flashPeak * 255f)),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                ));
                canvas.drawCircle(cx, cy, flashR, clubPaint);
            }
            clubPaint.setShader(null);
        }

        public float getAvatarBeatScale() {
            if (this.musicClubFactor <= 0.005f || !LiteMode.isEnabled(4112)
                    || headerColorCollapsePresence(collapseProgress) <= 0.02f || expandProgress >= 0.7f) {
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
            final float dt = Math.min(0.08f, Math.max(0f, (now - lastClubFrameMs) / 1000f));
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
                final float slowBass = 0.5f + 0.5f * (float) Math.sin(tSec * 2.55 + 0.4);
                clubBeatPulse = UtilitiesClamp01(0.65f * wave1 * wave1 + 0.35f * wave2);
                clubBassLevel = UtilitiesClamp01(0.55f * slowBass + 0.45f * wave2 * wave2);
            } else {
                clubBeatPulse = 0f;
                clubBassLevel = 0f;
            }

            final boolean discoActive = musicClubFactor > 0.005f;
            if (!hasActiveColor && !discoActive && !ambientOrbits) {
                scheduleClubFrame(now);
                return;
            }

            final float presence = headerColorCollapsePresence(collapseProgress);
            if (presence <= 0.005f) {
                return;
            }

            final float sigma = dpf2(24f);
            final float middleY = Math.max(dpf2(120f), firstCardTopY + dpf2(24f));
            final float fadeBottomY = Math.min(h, middleY + 3.0f * sigma);

            if (hasActiveColor) {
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
            }

            // 3. Authentic Telegram-iOS Disco Mode (ProfileClubLight.metal port: dim + per-gift Gaussian pools + behind-avatar beat flash)
            if (discoActive && LiteMode.isEnabled(LiteMode.FLAG_ANIMATED_EMOJI_CHAT)) {
                drawProfileClubLight(canvas, w, middleY, presence);
            }

            // 4. Radial background emoji pattern halo OR ambient star orbits when user has no NFT gifts/pattern
            if (collapseProgress < 0.85f && expandProgress < 0.7f) {
                final float patternMaster = presence * (1f - collapseProgress / 0.85f) * (1f - expandProgress / 0.7f);
                final float cx = avatarCenterX > 0 ? avatarCenterX : w * 0.5f;
                final float cy = avatarCenterY > 0 ? avatarCenterY : dpf2(136f);
                if (patternDrawable != null) {
                    final int tint = ColorUtils.blendARGB(edgeColor, Color.BLACK, 0.28f);
                    if (cachedPatternFilter == null || lastPatternTint != tint) {
                        lastPatternTint = tint;
                        cachedPatternFilter = new android.graphics.PorterDuffColorFilter(tint, android.graphics.PorterDuff.Mode.SRC_IN);
                    }
                    patternDrawable.setColorFilter(cachedPatternFilter);
                    for (float[] pt : HALO_POINTS) {
                        final float px = cx + dpf2(pt[0]);
                        final float py = cy + dpf2(pt[1]);
                        if (py > middleY - dpf2(12f) || py < dpf2(16f)) continue;
                        final int half = dp(pt[2] * 0.5f);
                        patternDrawable.setAlpha((int) (255f * pt[3] * patternMaster));
                        patternDrawable.setBounds((int) (px - half), (int) (py - half), (int) (px + half), (int) (py + half));
                        patternDrawable.draw(canvas);
                    }
                } else if (ambientOrbits && (hasActiveColor || discoActive)) {
                    final int baseStar = hasActiveColor ? Color.WHITE : org.telegram.ui.ios.IosColors.accent();
                    final double tStar = now / 1000.0;
                    starPaint.setStyle(Paint.Style.FILL);
                    for (int si = 0; si < HALO_POINTS.length; si += 2) {
                        final float[] pt = HALO_POINTS[si];
                        final float phase = (float) (tStar * (discoActive ? 2.4 : 0.7) + si * 0.9);
                        final float driftY = discoActive ? dpf2(3.5f) * (float) Math.sin(phase) : 0f;
                        final float px = cx + dpf2(pt[0]);
                        final float py = cy + dpf2(pt[1]) + driftY;
                        if (py > middleY - dpf2(14f) || py < dpf2(16f)) continue;
                        final float r = dpf2(pt[2] * (discoActive ? 0.34f + 0.08f * clubBeatPulse : 0.26f));
                        final float pulse = discoActive ? (0.55f + 0.45f * (float) Math.sin(phase)) : 0.72f;
                        starPaint.setColor(ColorUtils.setAlphaComponent(baseStar, (int) (140f * pt[3] * patternMaster * pulse)));
                        starPath.rewind();
                        starPath.moveTo(px, py - r);
                        starPath.quadTo(px, py, px + r, py);
                        starPath.quadTo(px, py, px, py + r);
                        starPath.quadTo(px, py, px - r, py);
                        starPath.quadTo(px, py, px, py - r);
                        starPath.close();
                        canvas.drawPath(starPath, starPaint);
                    }
                }
            }

            scheduleClubFrame(now);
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
        public float drawRotation;
        public float offsetX;
        public float offsetY;
        public float baseScale = 1.0f;
        public float animationPhase;
        public float drawGlow;
        public float ringSizeDp = 28.0f;
        public int backdropTint = 0xFF7CB8FF;
        public boolean hasPosition;
        public final ImageReceiver imageReceiver;
        public final TL_stars.SavedStarGift savedGift;
        public final int slotIndex;
        public final int totalSlots;

        OrbitGiftSlot(View view, TL_stars.SavedStarGift savedStarGift, int i, int i2) {
            this.savedGift = savedStarGift;
            this.slotIndex = i;
            this.totalSlots = Math.max(1, i2);
            this.animationPhase = i * 1.5f;
            this.backdropTint = extractBackdropTint(savedStarGift, i);
            ImageReceiver imageReceiver = new ImageReceiver(view);
            this.imageReceiver = imageReceiver;
            imageReceiver.setAllowStartLottieAnimation(true);
            imageReceiver.setAutoRepeat(1);
        }

        private static int extractBackdropTint(TL_stars.SavedStarGift saved, int idx) {
            if (saved != null && saved.gift instanceof TL_stars.TL_starGiftUnique && saved.gift.attributes != null) {
                for (TL_stars.StarGiftAttribute attr : saved.gift.attributes) {
                    if (attr instanceof TL_stars.starGiftAttributeBackdrop) {
                        final TL_stars.starGiftAttributeBackdrop bd = (TL_stars.starGiftAttributeBackdrop) attr;
                        final int c = bd.center_color != 0 ? bd.center_color : bd.edge_color;
                        if (c != 0) {
                            return c | 0xFF000000;
                        }
                    }
                }
            }
            final int[] palette = {0xFF64D2FF, 0xFFFF9F0A, 0xFFBF5AF2, 0xFF30D158, 0xFFFF375F, 0xFF5E5CE6};
            return palette[Math.abs(idx) % palette.length];
        }
    }

    public static final class GiftOrbitsController {
        private OnOrbitGiftClickListener clickListener;
        private final View hostView;
        private long openStartMs;
        private final ArrayList<OrbitGiftSlot> slots = new ArrayList<>(6);
        private final long positionSeed = System.currentTimeMillis();
        private int positionsWidth = -1;
        private int positionsHeight = -1;
        private int positionsCount = -1;
        private float positionsAvatarRadius = Float.NaN;
        private float positionsMinY = Float.NaN;
        private OrbitGiftSlot pressedSlot;
        private float downX;
        private float downY;
        // Exact Telegram-iOS ProfileOrbit.swift 3-ring geometry
        private static final float[] RING_RADIUS_PT = {96.0f, 138.0f, 176.0f};
        private static final float[] RING_TILT_DEG = {30.0f, 26.0f, 22.0f};
        private static final float[] RING_ROLL_DEG = {14.0f, -10.0f, 6.0f};
        private static final float[] RING_SIZE_PT = {30.0f, 26.0f, 22.0f};
        private static final float[] RING_SPEED_RAD = {0.24f, -0.17f, 0.12f};
        private static final int[] RING_ORDER = {1, 0, 2};

        private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] clubPosBuf = new float[32];
        private final float[] clubTintBuf = new float[32];
        private float clubFactor;
        private float clubBass;
        private float clubBeat;
        private float animationSeconds;
        private boolean reduceMotion;

        public void setClubPulse(float club, float bass, float beat) {
            this.clubFactor = UtilitiesClamp01(club);
            this.clubBass = UtilitiesClamp01(bass);
            this.clubBeat = UtilitiesClamp01(beat);
        }

        public void fillClubDrops(HeaderBackdropView backdrop) {
            if (backdrop == null) return;
            int out = 0;
            final int n = this.slots.size();
            for (int i = 0; i < n && out < 8; i++) {
                final OrbitGiftSlot s = this.slots.get(i);
                if (!s.hasPosition || s.drawAlpha <= 0.05f) continue;
                final int k = out * 4;
                clubPosBuf[k] = s.drawX;
                clubPosBuf[k + 1] = s.drawY;
                clubPosBuf[k + 2] = Math.max(AndroidUtilities.dpf2(14f), AndroidUtilities.dpf2(s.ringSizeDp) * s.drawScale * 0.65f);
                clubPosBuf[k + 3] = s.drawGlow * s.drawAlpha;
                clubTintBuf[k] = Color.red(s.backdropTint) / 255f;
                clubTintBuf[k + 1] = Color.green(s.backdropTint) / 255f;
                clubTintBuf[k + 2] = Color.blue(s.backdropTint) / 255f;
                clubTintBuf[k + 3] = 0f;
                out++;
            }
            backdrop.setClubGiftDrops(out, clubPosBuf, clubTintBuf);
        }

        private static final class OrbitPosition {
            final float x;
            final float y;
            final float scale;

            OrbitPosition(float x, float y, float scale) {
                this.x = x;
                this.y = y;
                this.scale = scale;
            }
        }

        public GiftOrbitsController(View view) {
            this.hostView = view;
            this.sparklePaint.setStyle(Paint.Style.FILL);
            this.sparklePaint.setColor(Color.WHITE);
        }

        public void setOnGiftClickListener(OnOrbitGiftClickListener onOrbitGiftClickListener) {
            this.clickListener = onOrbitGiftClickListener;
        }

        private static TLRPC.Document orbitDocument(TL_stars.StarGift gift) {
            if (!(gift instanceof TL_stars.TL_starGiftUnique) || gift.attributes == null) {
                return null;
            }
            for (TL_stars.StarGiftAttribute attribute : gift.attributes) {
                if (attribute instanceof TL_stars.starGiftAttributeModel) {
                    return ((TL_stars.starGiftAttributeModel) attribute).document;
                }
            }
            return null;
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

        public void bindGifts(StarsController.GiftsList giftsList, long wornGiftId) {
            final ArrayList<TL_stars.SavedStarGift> orbitGifts = new ArrayList<>(6);
            if (giftsList != null && giftsList.gifts != null) {
                for (int i = 0; i < giftsList.gifts.size() && orbitGifts.size() < 6; i++) {
                    final TL_stars.SavedStarGift savedGift = giftsList.gifts.get(i);
                    if (savedGift == null || savedGift.unsaved || !savedGift.pinned_to_top || !(savedGift.gift instanceof TL_stars.TL_starGiftUnique)) {
                        continue;
                    }
                    final TL_stars.TL_starGiftUnique uniqueGift = (TL_stars.TL_starGiftUnique) savedGift.gift;
                    if (uniqueGift.id != wornGiftId && orbitDocument(uniqueGift) != null) {
                        orbitGifts.add(savedGift);
                    }
                }
            }
            if (orbitGifts.size() == this.slots.size()) {
                boolean same = true;
                for (int i = 0; i < orbitGifts.size(); i++) {
                    final TL_stars.SavedStarGift gift = orbitGifts.get(i);
                    if (gift.saved_id != this.slots.get(i).savedGift.saved_id || gift.msg_id != this.slots.get(i).savedGift.msg_id) {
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
            this.positionsCount = -1;
            for (int i = 0; i < orbitGifts.size(); i++) {
                final TL_stars.SavedStarGift savedGift = orbitGifts.get(i);
                final TLRPC.Document document = orbitDocument(savedGift.gift);
                final OrbitGiftSlot orbitGiftSlot = new OrbitGiftSlot(this.hostView, savedGift, i, orbitGifts.size());
                orbitGiftSlot.imageReceiver.setFileLoadingPriority(FileLoader.PRIORITY_HIGH);
                final org.telegram.messenger.SvgHelper.SvgDrawable svgThumb = document != null ? org.telegram.messenger.DocumentObject.getSvgThumb(document, Theme.key_windowBackgroundGray, 0.3f) : null;
                final TLRPC.PhotoSize thumbSize = document != null ? FileLoader.getClosestPhotoSizeWithSize(document.thumbs, AndroidUtilities.dp(64)) : null;
                orbitGiftSlot.imageReceiver.setImage(
                    ImageLocation.getForDocument(document), "96_96_nolimit_pcache",
                    thumbSize != null ? ImageLocation.getForDocument(thumbSize, document) : null, "96_96",
                    svgThumb, 0L, (String) null, savedGift, 0
                );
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

        /** iOS loads the pinned collectibles around the avatar, then gently floats each one in place. */
        private static final int INNER_GIFT_COUNT = 4;
        private static final int MAX_PLAYING_GIFTS = 6;

        private void updatePositions(float cx, float cy, float avatarRadius, float minY, int width, int height) {
            final int count = this.slots.size();
            if (count == 0 || width <= 0 || height <= 0) {
                return;
            }
            if (this.positionsWidth == width && this.positionsHeight == height && this.positionsCount == count
                    && Math.abs(this.positionsAvatarRadius - avatarRadius) < AndroidUtilities.dpf2(0.5f)
                    && Math.abs(this.positionsMinY - minY) < AndroidUtilities.dpf2(0.5f)) {
                return;
            }
            this.positionsWidth = width;
            this.positionsHeight = height;
            this.positionsCount = count;
            this.positionsAvatarRadius = avatarRadius;
            this.positionsMinY = minY;

            final float edge = AndroidUtilities.dpf2(5.0f);
            final float itemSize = AndroidUtilities.dpf2(32.0f);
            final float topEdge = Math.max(edge, Math.max(AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(4.0f), minY - avatarRadius * 2.2f));
            final float bottomEdge = Math.min(height - edge, cy + avatarRadius + AndroidUtilities.dpf2(170.0f));
            final float titleWidth = Math.min(width - edge * 2.0f, AndroidUtilities.dpf2(240.0f));
            final RectF titleRect = new RectF(
                cx - titleWidth * 0.5f,
                cy + avatarRadius + AndroidUtilities.dpf2(6.0f),
                cx + titleWidth * 0.5f,
                cy + avatarRadius + AndroidUtilities.dpf2(106.0f)
            );
            final Random random = new Random(this.positionSeed ^ (((long) width) << 32) ^ height ^ ((long) count * 0x9E3779B97F4A7C15L));
            final ArrayList<OrbitPosition> positions = new ArrayList<>(count);
            final int innerCount = Math.min(INNER_GIFT_COUNT, count);
            final int maxAttempts = count * 200;
            final float maxPossibleDistance = (float) Math.hypot(width, height) * 0.5f;
            final float minimumDistance = AndroidUtilities.dpf2(42.0f);
            int leftPositions = 0;
            int rightPositions = 0;
            int attempts = 0;

            while (positions.size() < count && attempts < maxAttempts) {
                attempts++;
                final boolean inner = positions.size() < innerCount;
                final boolean left = inner ? rightPositions > leftPositions : rightPositions >= leftPositions;
                final float minFactor = inner ? 1.4f : 2.5f;
                final float maxFactor = inner ? 2.2f : 3.6f;
                final float distance = (minFactor + (maxFactor - minFactor) * random.nextFloat()) * avatarRadius;
                final float angle = (left ? (float) Math.PI * 0.5f : (float) -Math.PI * 0.5f) + (float) Math.PI * random.nextFloat();
                final float x = cx + distance * (float) Math.cos(angle);
                final float y = cy + distance * (float) Math.sin(angle);
                final float scale = inner ? 1.15f - 0.35f * random.nextFloat()
                    : 1.15f - Math.min(distance / Math.max(1.0f, maxPossibleDistance), 1.0f) * 0.45f;
                final float half = itemSize * scale * 0.5f;
                final RectF candidate = new RectF(x - half, y - half, x + half, y + half);
                if (candidate.left < edge || candidate.right > width - edge || candidate.top < topEdge || candidate.bottom > bottomEdge) {
                    continue;
                }
                if (RectF.intersects(candidate, titleRect)) {
                    continue;
                }
                final float topButtonsBottom = AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(64.0f);
                if (candidate.top < topButtonsBottom && (candidate.left < AndroidUtilities.dpf2(72.0f) || candidate.right > width - AndroidUtilities.dpf2(72.0f))) {
                    continue;
                }
                if (Math.hypot(x - cx, y - cy) < avatarRadius + half + AndroidUtilities.dpf2(4.0f)) {
                    continue;
                }
                boolean overlaps = false;
                final float effectiveMinDistance = positions.size() > 5 ? Math.max(minimumDistance * 0.7f, AndroidUtilities.dpf2(10.0f)) : minimumDistance;
                for (OrbitPosition position : positions) {
                    if (Math.hypot(position.x - x, position.y - y) < effectiveMinDistance) {
                        overlaps = true;
                        break;
                    }
                }
                if (overlaps) {
                    continue;
                }
                positions.add(new OrbitPosition(x - cx, y - cy, scale));
                if (x < cx) {
                    leftPositions++;
                } else {
                    rightPositions++;
                }
            }

            for (int i = 0; i < this.slots.size(); i++) {
                final OrbitGiftSlot slot = this.slots.get(i);
                slot.hasPosition = i < positions.size();
                if (slot.hasPosition) {
                    final OrbitPosition position = positions.get(i);
                    slot.offsetX = position.x;
                    slot.offsetY = position.y;
                    slot.baseScale = position.scale;
                }
            }
        }

        public void stepAndProject(float cx, float cy, float avatarRadius, float minY, float collapse, float expand) {
            final int count = this.slots.size();
            if (count == 0) {
                return;
            }
            final long now = SystemClock.uptimeMillis();
            if (this.openStartMs == 0) {
                this.openStartMs = now;
            }
            final int width = this.hostView.getWidth();
            final int height = this.hostView.getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }
            final boolean reduceMotion = org.telegram.messenger.SharedConfig.getDevicePerformanceClass() == org.telegram.messenger.SharedConfig.PERFORMANCE_CLASS_LOW
                || !org.telegram.messenger.LiteMode.isEnabled(org.telegram.messenger.LiteMode.FLAG_ANIMATED_EMOJI_CHAT);
            final float open = UtilitiesClamp01((now - this.openStartMs) / 420.0f);
            final float openEase = 1.0f - ((float) Math.pow(1.0d - open, 3.0d));
            final float collapseK = UtilitiesClamp01(collapse / 0.7f);
            final float shrink = 1.0f - (collapseK * collapseK);
            final float expandGrow = 1.0f + (0.35f * expand);
            final float visibility = (1.0f - collapseK) * openEase * (1.0f - UtilitiesClamp01(1.4f * expand));
            final float seconds = (now - this.openStartMs) / 1000.0f;
            this.animationSeconds = seconds;
            this.reduceMotion = reduceMotion;

            // Count gifts per ring using ProfileOrbit.swift assignment: ring = [1, 0, 2][i % 3]
            final int[] ringTotals = new int[3];
            final int[] ringCursors = new int[3];
            for (int i = 0; i < count; i++) {
                ringTotals[RING_ORDER[i % 3]]++;
            }
            // ProfileOrbit.swift crowdScale: 1.0 (<=3), max(0.5, 0.92 - 0.06*(n-4))
            final float crowdScale = count <= 3 ? 1.0f : Math.max(0.5f, 0.92f - 0.06f * (count - 4));
            final float maxHalfW = Math.max(avatarRadius * 1.45f, width * 0.46f);
            final float widthScale = Math.min(1.0f, maxHalfW / AndroidUtilities.dpf2(RING_RADIUS_PT[2]));
            final float edge = AndroidUtilities.dpf2(8.0f);
            final float liveGlow = Math.min(1.0f, 0.25f * clubFactor * clubBass + 0.55f * clubFactor * clubBeat);
            final float speedBoost = 1.0f + 0.45f * clubFactor;

            int playing = 0;
            for (int i = 0; i < count; i++) {
                final OrbitGiftSlot slot = this.slots.get(i);
                final int ring = RING_ORDER[i % 3];
                final int inRingIdx = ringCursors[ring]++;
                final int inRingTotal = Math.max(1, ringTotals[ring]);

                // Distribute evenly around each tilted ring with a nice asymmetrical seed phase
                final float baseAngle = (float) ((2.0 * Math.PI * inRingIdx) / inRingTotal)
                    + (ring == 0 ? 0.35f : (ring == 1 ? -0.52f : 1.05f));
                final float angle = reduceMotion ? baseAngle : (baseAngle + seconds * RING_SPEED_RAD[ring] * speedBoost);

                final float baseRadiusPx = AndroidUtilities.dpf2(RING_RADIUS_PT[ring]) * widthScale;
                // profileGiftLiveBeat ripple propagating outward from avatar center
                final float delay = baseRadiusPx / Math.max(1f, AndroidUtilities.dpf2(650f));
                final float lag = Math.max(0f, (seconds % 1.25f) - delay);
                final float ripple = clubFactor > 0.01f
                    ? (float) (Math.exp(-lag / 0.32f) * Math.sin(lag * 13.0f)) * clubFactor * (0.35f + 0.65f * clubBeat)
                    : 0f;
                final float radiusFactor = (1.0f + 0.12f * ripple + 0.02f * clubFactor * clubBass) * openEase * shrink * expandGrow;
                final float rPx = baseRadiusPx * radiusFactor;

                final double tiltRad = Math.toRadians(RING_TILT_DEG[ring]);
                final double rollRad = Math.toRadians(RING_ROLL_DEG[ring]);
                final float cosA = (float) Math.cos(angle);
                final float sinA = (float) Math.sin(angle);
                final float sinT = (float) Math.sin(tiltRad);
                final float cosT = (float) Math.cos(tiltRad);

                final float x0 = cosA * rPx;
                final float y0 = sinA * rPx * sinT;
                final float z0 = sinA * rPx * cosT; // >= 0 near half (frontContainer, in front of avatar), < 0 far half (back)

                final float cosR = (float) Math.cos(rollRad);
                final float sinR = (float) Math.sin(rollRad);
                final float rx = x0 * cosR - y0 * sinR;
                final float ry = x0 * sinR + y0 * cosR;

                // Subtle vertical compression so lower front orbit frames bottom of avatar cleanly without colliding with name
                final float zNorm = rPx > 1f ? (z0 / Math.max(1f, rPx * cosT)) : 0f; // -1 (far) .. +1 (near)
                final float perspScale = 0.84f + 0.24f * (0.5f + 0.5f * zNorm);
                final float collapseScale = ((0.45f * shrink) + 0.55f) * expandGrow;

                slot.hasPosition = true;
                slot.ringSizeDp = RING_SIZE_PT[ring];
                slot.offsetX = rx;
                slot.offsetY = ry;
                slot.drawX = Math.max(edge, Math.min(width - edge, cx + rx));
                slot.drawY = Math.max(Math.max(edge, AndroidUtilities.statusBarHeight + AndroidUtilities.dpf2(4f)), Math.min(height - edge, cy + ry));
                slot.depthZ = z0;
                slot.drawScale = crowdScale * perspScale * collapseScale * (1.0f + 0.08f * liveGlow);
                // Gently dim far-back gifts slightly for natural 3D depth separation
                final float depthAlpha = zNorm < 0f ? (0.76f + 0.24f * (1.0f + zNorm)) : 1.0f;
                slot.drawAlpha = visibility * depthAlpha;
                slot.drawGlow = liveGlow;
                slot.drawRotation = reduceMotion ? 0.0f : (float) Math.sin(seconds * 2.1 + slot.animationPhase) * (3.0f + 2.5f * clubFactor);
                final org.telegram.ui.Components.RLottieDrawable lottie = slot.imageReceiver.getLottieAnimation();
                final boolean play = !reduceMotion && slot.drawAlpha > 0.5f && playing < MAX_PLAYING_GIFTS
                        && this.hostView.isAttachedToWindow() && this.hostView.getVisibility() == View.VISIBLE
                        && this.hostView.getWindowVisibility() == View.VISIBLE
                        && org.telegram.messenger.ApplicationLoader.isScreenOn
                        && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused;
                slot.imageReceiver.setAllowStartLottieAnimation(play);
                if (lottie != null) {
                    if (play) {
                        playing++;
                        lottie.setAutoRepeat(1);
                        if (!lottie.isRunning()) {
                            lottie.start();
                        }
                    } else {
                        if (lottie.isRunning()) {
                            lottie.stop();
                        }
                    }
                } else if (play) {
                    playing++;
                }
            }
            if (visibility > 0.01f && (!reduceMotion || open < 1.0f) && this.hostView.isAttachedToWindow()
                    && this.hostView.getVisibility() == View.VISIBLE && this.hostView.getWindowVisibility() == View.VISIBLE
                    && org.telegram.messenger.ApplicationLoader.isScreenOn
                    && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
                if (open < 0.999f || clubFactor > 0.01f) {
                    this.hostView.postInvalidateOnAnimation();
                } else {
                    // Smooth ~30 fps idle 3D elliptical orbit rotation
                    this.hostView.postInvalidateDelayed(33L);
                }
            }
        }

        public void drawHemisphere(Canvas canvas, boolean front) {
            if (this.slots.isEmpty()) {
                return;
            }
            for (int i = 0; i < this.slots.size(); i++) {
                final OrbitGiftSlot slot = this.slots.get(i);
                if (!slot.hasPosition || slot.drawAlpha <= 0.02f) {
                    continue;
                }
                // Near half (z >= 0) draws in front of avatar; far half (z < 0) behind avatar (ProfileOrbit.swift)
                final boolean isNear = slot.depthZ >= 0.0f;
                if (isNear != front) {
                    continue;
                }
                final float size = slot.drawScale * AndroidUtilities.dpf2(slot.ringSizeDp);
                final float half = size * 0.5f;
                canvas.save();
                if (slot.drawGlow > 0.02f) {
                    final float haloR = size * (0.95f + 0.25f * slot.drawGlow);
                    glowPaint.setShader(new RadialGradient(
                        slot.drawX, slot.drawY, haloR,
                        ColorUtils.setAlphaComponent(slot.backdropTint, Math.round(92f * slot.drawGlow * slot.drawAlpha)),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP
                    ));
                    canvas.drawCircle(slot.drawX, slot.drawY, haloR, glowPaint);
                    glowPaint.setShader(null);
                }
                if (slot.drawRotation != 0.0f) {
                    canvas.rotate(slot.drawRotation, slot.drawX, slot.drawY);
                }
                if (!this.reduceMotion) {
                    for (int spark = 0; spark < 3; spark++) {
                        final float phase = this.animationSeconds * (float) (Math.PI * 2.0d / 2.8d) + slot.animationPhase + spark * 2.094f;
                        final float distance = size * (0.64f + 0.10f * (float) Math.sin(phase * 0.7f));
                        final float sx = slot.drawX + distance * (float) Math.cos(phase);
                        final float sy = slot.drawY + distance * (float) Math.sin(phase);
                        sparklePaint.setAlpha((int) ((28 + 82 * (0.5f + 0.5f * (float) Math.sin(phase))) * slot.drawAlpha));
                        canvas.drawCircle(sx, sy, AndroidUtilities.dpf2(0.75f), sparklePaint);
                    }
                }
                slot.imageReceiver.setAlpha(slot.drawAlpha);
                slot.imageReceiver.setImageCoords(slot.drawX - half, slot.drawY - half, size, size);
                slot.imageReceiver.draw(canvas);
                canvas.restore();
            }
        }

        public boolean onTouchEvent(MotionEvent motionEvent, float f, float f2, float f3, float f4, float f5) {
            final int action = motionEvent.getActionMasked();
            if (this.slots.isEmpty() || f4 > 0.65f || f5 > 0.4f) {
                this.pressedSlot = null;
                return false;
            }
            final float x = motionEvent.getX();
            final float y = motionEvent.getY();
            if (action == MotionEvent.ACTION_DOWN) {
                this.pressedSlot = findHitSlot(x, y);
                this.downX = x;
                this.downY = y;
                return this.pressedSlot != null;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                if (this.pressedSlot == null) {
                    return false;
                }
                if (Math.hypot(x - this.downX, y - this.downY) > AndroidUtilities.touchSlop) {
                    this.pressedSlot = null;
                    return false;
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                final OrbitGiftSlot pressed = this.pressedSlot;
                this.pressedSlot = null;
                final OrbitGiftSlot released = findHitSlot(x, y);
                if (pressed != null && pressed == released && this.clickListener != null) {
                    this.clickListener.onGiftClick(pressed.savedGift);
                    return true;
                }
                return pressed != null;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                final boolean handled = this.pressedSlot != null;
                this.pressedSlot = null;
                return handled;
            }
            return this.pressedSlot != null;
        }

        public OrbitGiftSlot findHitSlot(float f, float f2) {
            float fDpf2 = AndroidUtilities.dpf2(24.0f);
            OrbitGiftSlot orbitGiftSlot = null;
            float f3 = -99.0f;
            for (int i = 0; i < this.slots.size(); i++) {
                OrbitGiftSlot orbitGiftSlot2 = this.slots.get(i);
                if (orbitGiftSlot2.hasPosition && orbitGiftSlot2.drawAlpha > 0.15f) {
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
