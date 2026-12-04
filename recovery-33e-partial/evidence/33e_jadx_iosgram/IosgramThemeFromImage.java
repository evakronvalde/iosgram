package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.graphics.ColorUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R$raw;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.EmojiThemes;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramThemeFromImage extends IosgramSheet {
    private static final String RECENT_KEY = "theme_images";
    private static final int RECENT_MAX = 12;
    public static final int REQUEST_CODE = 8806;
    private final PreviewView bigPreview;
    private String currentId;
    private Variant edit;
    private final BaseFragment fragment;
    private final LinearLayout recentRow;
    private final LinearLayout swatches;
    private ImageView thumbView;
    private final LinearLayout variantRow;
    private ArrayList<Variant> variants;

    private static final class PreviewView extends View {
        private final boolean big;
        boolean chosen;
        private final Paint p;
        private final RectF r;
        Variant variant;

        PreviewView(Context r2, boolean r3) {
            super(r2);
            Paint r4 = new Paint(1);
            IosFonts.onNewPaint(r4);
            this.p = r4;
            this.r = new RectF();
            this.big = r3;
        }

        @Override // android.view.View
        protected void onDraw(Canvas r20) {
            if (this.variant == null) goto L20;
            float r2 = getWidth();
            float r3 = getHeight();
            if (this.chosen == false) goto L7;
            float r4 = AndroidUtilities.dp(3.0f);
        L8:
            this.r.set(r4, r4, r2 - r4, r3 - r4);
            this.p.setStyle(Paint.Style.FILL);
            this.p.setShader(new LinearGradient(0.0f, this.r.top, 0.3f * this.r.right, this.r.bottom, this.variant.bg1, this.variant.bg2, Shader.TileMode.CLAMP));
            r20.drawRoundRect(this.r, AndroidUtilities.dp(12.0f), AndroidUtilities.dp(12.0f), this.p);
            this.p.setShader(null);
            if (this.big == false) goto L11;
            int r5 = AndroidUtilities.dp(1.6f);
        L12:
            float r6 = r5;
            this.p.setColor(this.variant.in);
            float r9 = 6.0f * r6;
            float r8 = this.r.left + r9;
            float r11 = 0.18f * r3;
            float r10 = this.r.top + r11;
            float r12 = this.r.left + (this.r.width() * 0.62f);
            float r13 = this.r.top + r11;
            float r14 = 16.0f * r6;
            RectF r7 = new RectF(r8, r10, r12, r13 + r14);
            float r15 = 8.0f * r6;
            r20.drawRoundRect(r7, r15, r15, this.p);
            float r16 = 0.46f * r3;
            RectF r17 = new RectF(this.r.right - (this.r.width() * 0.66f), this.r.top + r16, this.r.right - r9, (this.r.top + r16) + r14);
            Paint r18 = this.p;
            float r19 = r17.top;
            float r110 = r17.bottom;
            int r111 = this.variant.out2;
            Variant r112 = this.variant;
            if (r111 == 0) goto L15;
            int r113 = r112.out2;
        L16:
            r18.setShader(new LinearGradient(0.0f, r19, 0.0f, r110, r113, this.variant.out1, Shader.TileMode.CLAMP));
            r20.drawRoundRect(r17, r15, r15, this.p);
            this.p.setShader(null);
            RectF r21 = new RectF(this.r.right - (this.r.width() * 0.45f), r17.bottom + (4.0f * r6), this.r.right - r9, r17.bottom + (20.0f * r6));
            this.p.setColor(this.variant.out1);
            r20.drawRoundRect(r21, r15, r15, this.p);
            this.p.setColor(this.variant.accent);
            float r22 = 10.0f * r6;
            r20.drawCircle(this.r.left + r22, this.r.bottom - r22, r6 * 5.0f, this.p);
            if (this.chosen == false) goto L21;
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(AndroidUtilities.dp(2.0f));
            this.p.setColor(IosColors.accent());
            this.r.set(AndroidUtilities.dp(1.0f), AndroidUtilities.dp(1.0f), r2 - AndroidUtilities.dp(1.0f), r3 - AndroidUtilities.dp(1.0f));
            r20.drawRoundRect(this.r, AndroidUtilities.dp(14.0f), AndroidUtilities.dp(14.0f), this.p);
            return;
        L21:
            return;
        L15:
            r113 = r112.out1;
            goto L16
        L11:
            r5 = AndroidUtilities.dp(1.0f);
            goto L12
        L7:
            r4 = 0.0f;
            goto L8
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r3) {
            if (r3.getAction() != 0) goto L6;
            setScaleX(0.96f);
            setScaleY(0.96f);
        L11:
            return super.onTouchEvent(r3);
        L6:
            if (r3.getAction() != 1) goto L8;
        L9:
            setScaleX(1.0f);
            setScaleY(1.0f);
            goto L11
        L8:
            if (r3.getAction() != 3) goto L11;
            goto L9
        }
    }

    static final class Variant {
        int accent;
        int bg1;
        int bg2;
        boolean dark;
        int in;
        int out1;
        int out2;

        Variant() {
        }

        Variant copy() {
            Variant r0 = new Variant();
            r0.dark = this.dark;
            r0.accent = this.accent;
            r0.out1 = this.out1;
            r0.out2 = this.out2;
            r0.in = this.in;
            r0.bg1 = this.bg1;
            r0.bg2 = this.bg2;
            return r0;
        }
    }

    public static /* synthetic */ void $r8$lambda$3A2fDlR6ini0ZNE_5H_bndMtl_4(IosgramThemeFromImage r0, String r1) {
        r0.lambda$openRecent$13(r1);
    }

    public static /* synthetic */ void $r8$lambda$AqsPP7bx5EMGYixR_Xs7ijhDELE(IosgramThemeFromImage r0, int r1, View r2) {
        r0.lambda$fillVariants$5(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$BhzeGe8rG-gOcKud-EsDL2wTqPo, reason: not valid java name */
    public static /* synthetic */ void m4072$r8$lambda$BhzeGe8rGgOcKudEsDL2wTqPo(IosgramThemeFromImage r0, int r1, Integer r2) {
        r0.lambda$rebuildSwatches$14(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$FG0-sLtMtLt6dcAHigL10PzCUPQ, reason: not valid java name */
    public static /* synthetic */ void m4073$r8$lambda$FG0sLtMtLt6dcAHigL10PzCUPQ(IosgramThemeFromImage r0, View r1) {
        r0.lambda$new$4(r1);
    }

    public static /* synthetic */ void $r8$lambda$GyedWJxGbCxcBYcKhQoRn3GfzKU(IosgramThemeFromImage r0, View r1) {
        r0.lambda$rebuildRecent$6(r1);
    }

    public static /* synthetic */ void $r8$lambda$Nei4gyxz0cWfLJAVGD9nGJVc3PU(IosgramThemeFromImage r0, Utilities.Callback r1, Integer r2) {
        r0.lambda$swatch$15(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$SiW_Zmg3qPKs7z0Sjd28IGPvD-M, reason: not valid java name */
    public static /* synthetic */ void m4074$r8$lambda$SiW_Zmg3qPKs7z0Sjd28IGPvDM(IosgramThemeFromImage r0, String r1, View r2) {
        r0.lambda$rebuildRecent$9(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$SqfijIqN6unqRiOK6HKfgEYvkXE(IosgramThemeFromImage r0, String r1, int r2, Utilities.Callback r3, View r4) {
        r0.lambda$swatch$16(r1, r2, r3, r4);
    }

    /* JADX INFO: renamed from: $r8$lambda$eKg4yvS-8hxvN6iEdwZs7z9CDmY, reason: not valid java name */
    public static /* synthetic */ void m4075$r8$lambda$eKg4yvS8hxvN6iEdwZs7z9CDmY(IosgramThemeFromImage r0, ArrayList r1, String r2, Bitmap r3) {
        r0.lambda$openRecent$12(r1, r2, r3);
    }

    /* JADX INFO: renamed from: $r8$lambda$gcKOPxTJ0QwqVuFy5-P-XgOdoUM, reason: not valid java name */
    public static /* synthetic */ boolean m4076$r8$lambda$gcKOPxTJ0QwqVuFy5PXgOdoUM(IosgramThemeFromImage r0, String r1, View r2) {
        return r0.lambda$rebuildRecent$11(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$qZwuxm6Pw5LsHOeI9Rr3vV07Jzc(IosgramThemeFromImage r0) {
        r0.lambda$saveTheme$17();
    }

    public static /* synthetic */ void $r8$lambda$vdFlwArxKW6VCc8TbgJb6m8cWyo(IosgramThemeFromImage r0, String r1, AlertDialog r2, int r3) {
        r0.lambda$rebuildRecent$10(r1, r2, r3);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcurrentId, reason: not valid java name */
    static /* bridge */ /* synthetic */ String m4077$$Nest$fgetcurrentId(IosgramThemeFromImage r0) {
        return r0.currentId;
    }

    private static File recentDir() {
        File r0 = new File(ApplicationLoader.getFilesDirFixed(), "iosgram_theme_images");
        if (r0.exists() == true) goto L5;
        r0.mkdirs();
    L5:
        return r0;
    }

    static ArrayList<String> recentIds() {
        ArrayList<String> r0 = new ArrayList();
        String r1 = IosgramConfig.prefs().getString("theme_images", "");
        if (r1 != null) goto L5;
    L14:
        return r0;
    L5:
        if (r1.isEmpty() == true) goto L14;
        String[] r2 = r1.split(",");
        int r3 = r2.length;
        int r4 = 0;
    L7:
        if (r4 >= r3) goto L14;
        String r5 = r2[r4];
        if (r5.isEmpty() == true) goto L13;
        if (new File(recentDir(), r5 + ".jpg").exists() == false) goto L13;
        r0.add(r5);
    L13:
        r4 = r4 + 1;
        goto L7
    }

    private static void storeIds(ArrayList<String> r2) {
        IosgramConfig.prefs().edit().putString("theme_images", TextUtils.join(",", r2)).apply();
    }

    private static String hashOf(Bitmap r14) {
        int r3 = r14.getWidth();     // Catch: Throwable -> L14
        int r8 = r14.getHeight();     // Catch: Throwable -> L14
        MessageDigest r9 = MessageDigest.getInstance("MD5");     // Catch: Throwable -> L14
        r9.update(new byte[]{(byte) (r3 >>> 24), (byte) (r3 >>> 16), (byte) (r3 >>> 8), (byte) r3, (byte) (r8 >>> 24), (byte) (r8 >>> 16), (byte) (r8 >>> 8), (byte) r8});     // Catch: Throwable -> L14
        int[] r1 = new int[r3];     // Catch: Throwable -> L14
        byte[] r10 = new byte[r3 << 2];     // Catch: Throwable -> L14
        int r5 = 0;
    L3:
        if (r5 >= r8) goto L8;
        Bitmap r0 = r14;
        r0.getPixels(r1, 0, r3, 0, r5, r3, 1);     // Catch: Throwable -> L14
        int r15 = 0;
        int r2 = 0;
    L5:
        if (r15 >= r3) goto L7;
        int r4 = r1[r15];     // Catch: Throwable -> L14
        r10[r2] = (byte) (r4 >>> 24);     // Catch: Throwable -> L14
        r10[r2 + 1] = (byte) (r4 >>> 16);     // Catch: Throwable -> L14
        int r6 = r2 + 3;     // Catch: Throwable -> L14
        r10[r2 + 2] = (byte) (r4 >>> 8);     // Catch: Throwable -> L14
        r2 = r2 + 4;     // Catch: Throwable -> L14
        r10[r6] = (byte) r4;     // Catch: Throwable -> L14
        r15 = r15 + 1;     // Catch: Throwable -> L14
        goto L5
    L7:
        r9.update(r10);     // Catch: Throwable -> L14
        r5 = r5 + 1;     // Catch: Throwable -> L14
        r14 = r0;
        goto L3
    L8:
        byte[] r16 = r9.digest();     // Catch: Throwable -> L14
        StringBuilder r7 = new StringBuilder(20);     // Catch: Throwable -> L14
        int r11 = 0;
    L10:
        if (r11 >= 10) goto L12;
        r7.append(String.format(Locale.US, "%02x", new Object[]{Byte.valueOf(r16[r11])}));     // Catch: Throwable -> L14
        r11 = r11 + 1;     // Catch: Throwable -> L14
        goto L10
    L12:
        return r7.toString();
    L15:
        return Long.toHexString(System.nanoTime());
    }

    private static String remember(Bitmap r7) {
        String r1 = hashOf(r7);
        ArrayList<String> r2 = recentIds();
        if (r2.contains(r1) == false) goto L27;
        return r1;
    L27:
        FileOutputStream r3 = new FileOutputStream(new File(recentDir(), r1 + ".jpg"));     // Catch: Throwable -> L20
        r7.compress(Bitmap.CompressFormat.JPEG, 90, r3);     // Catch: Throwable -> L14
        r3.close();     // Catch: Throwable -> L20
        r2.add(0, r1);
    L10:
        if (r2.size() <= 12) goto L12;
        String r8 = r2.remove(r2.size() - 1);
        new File(recentDir(), r8 + ".jpg").delete();
        goto L10
    L12:
        storeIds(r2);
        return r1;
    L14:
        th = move-exception;
        r3.close();     // Catch: Throwable -> L17
    L19:
        throw th;     // Catch: Throwable -> L20
    L17:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L20
    L20:
        th = move-exception;
        FileLog.e(th);
        return null;
    }

    private static void forget(String r3) {
        ArrayList<String> r0 = recentIds();
        r0.remove(r3);
        storeIds(r0);
        new File(recentDir(), r3 + ".jpg").delete();
    }

    private static Bitmap loadRecent(String r3) {
        return BitmapFactory.decodeFile(new File(recentDir(), r3 + ".jpg").getAbsolutePath());
    L4:
        th = move-exception;
        FileLog.e(th);
        return null;
    }

    private static ArrayList<Variant> variantsFor(Bitmap r4) {
        float r1 = Math.min(1.0f, 160.0f / Math.max(r4.getWidth(), r4.getHeight()));
        if (r1 >= 1.0f) goto L5;
        Bitmap r0 = Bitmap.createScaledBitmap(r4, Math.max(1, (int) (r4.getWidth() * r1)), Math.max(1, (int) (r4.getHeight() * r1)), true);
        ArrayList<Variant> r2 = variantsOf(r0);
        if (r0 == r4) goto L9;
        r0.recycle();
    L9:
        return r2;
    L5:
        return variantsOf(r4);
    }

    public static void open(final BaseFragment r3) {
        ArrayList<String> r0 = recentIds();
        if (r0.isEmpty() == false) goto L6;
        pick(r3);
        return;
    L6:
        final String r1 = r0.get(0);
        Utilities.globalQueue.postRunnable(new IosgramThemeFromImage$$ExternalSyntheticLambda1(r1, r3));
    }

    static /* synthetic */ void lambda$open$1(final String r3, final BaseFragment r4) {
        final Bitmap r0 = loadRecent(r3);
        if (r0 != null) goto L5;
        final ArrayList<Variant> r1 = null;
    L6:
        AndroidUtilities.runOnUIThread(new IosgramThemeFromImage$$ExternalSyntheticLambda15(r4, r1, r3, r0));
        return;
    L5:
        r1 = variantsFor(r0);
        goto L6
    }

    static /* synthetic */ void lambda$open$0(BaseFragment r1, ArrayList r2, String r3, Bitmap r4) {
        if (r1.getParentActivity() != null) goto L5;
        return;
    L5:
        if (r2 != null) goto L7;
    L10:
        forget(r3);
        pick(r1);
        return;
    L7:
        if (r2.isEmpty() == true) goto L10;
        new IosgramThemeFromImage(r1, r4, r2, r3).show();
    }

    public static void pick(BaseFragment r2) {
        Intent r0 = new Intent("android.intent.action.GET_CONTENT");     // Catch: Throwable -> L4
        r0.setType("image/*");     // Catch: Throwable -> L4
        r0.addCategory("android.intent.category.OPENABLE");     // Catch: Throwable -> L4
        r2.startActivityForResult(r0, 8806);     // Catch: Throwable -> L4
        return;
    L4:
        th = move-exception;
        FileLog.e(th);
    }

    public static void onResult(final BaseFragment r3, final Uri r4) {
        if (r3 != null) goto L4;
        return;
    L4:
        if (r3.getParentActivity() == null) goto L9;
        if (r4 == null) goto L10;
        final Activity r0 = r3.getParentActivity();
        Utilities.globalQueue.postRunnable(new IosgramThemeFromImage$$ExternalSyntheticLambda9(r0, r4, r3));
        return;
    L10:
        return;
    }

    static /* synthetic */ void lambda$onResult$3(Context r2, Uri r3, final BaseFragment r4) {
        final String r1 = null;
        final Bitmap r5 = decode(r2, r3, 400);     // Catch: Throwable -> L5
    L7:
        if (r5 != null) goto L9;
        final ArrayList<Variant> r6 = null;
    L10:
        if (r6 != null) goto L12;
    L14:
        AndroidUtilities.runOnUIThread(new IosgramThemeFromImage$$ExternalSyntheticLambda14(r4, r6, r5, r1));
        return;
    L12:
        if (r6.isEmpty() == true) goto L14;
        r1 = remember(r5);
        goto L14
    L9:
        r6 = variantsFor(r5);
    L5:
        th = move-exception;
        FileLog.e(th);
        r5 = null;
        goto L7
    }

    static /* synthetic */ void lambda$onResult$2(BaseFragment r1, ArrayList r2, Bitmap r3, String r4) {
        if (r1.getParentActivity() != null) goto L5;
        return;
    L5:
        if (r2 != null) goto L7;
    L10:
        BulletinFactory.of(r1).createSimpleBulletin(R$raw.error, IosgramConfig.t("Не удалось прочитать картинку.", "Couldn't read the picture.")).show();
        return;
    L7:
        if (r2.isEmpty() == true) goto L10;
        new IosgramThemeFromImage(r1, r3, r2, r4).show();
    }

    private static Bitmap decode(Context r6, Uri r7, int r8) throws Exception {
        BitmapFactory.Options r0 = new BitmapFactory.Options();
        r0.inJustDecodeBounds = true;
        InputStream r2 = r6.getContentResolver().openInputStream(r7);
        BitmapFactory.decodeStream(r2, null, r0);     // Catch: Throwable -> L35
        if (r2 == null) goto L6;
        r2.close();
    L6:
        int r3 = 1;
    L7:
        int r5 = r3 << 1;
        if ((Math.max(r0.outWidth, r0.outHeight) / r5) < r8) goto L10;
        r3 = r5;
        goto L7
    L10:
        BitmapFactory.Options r1 = new BitmapFactory.Options();
        r1.inSampleSize = r3;
        InputStream r9 = r6.getContentResolver().openInputStream(r7);
        Bitmap r10 = BitmapFactory.decodeStream(r9, null, r1);     // Catch: Throwable -> L28
        if (r10 != null) goto L17;
        if (r9 == null) goto L15;
        r9.close();
    L15:
        return null;
    L17:
        float r11 = Math.min(1.0f, r8 / Math.max(r10.getWidth(), r10.getHeight()));     // Catch: Throwable -> L28
        if (r11 >= 1.0f) goto L25;
        Bitmap r12 = Bitmap.createScaledBitmap(r10, Math.max(1, (int) (r10.getWidth() * r11)), Math.max(1, (int) (r10.getHeight() * r11)), true);     // Catch: Throwable -> L28
        if (r12 == r10) goto L22;
        r10.recycle();     // Catch: Throwable -> L28
    L22:
        if (r9 == null) goto L24;
        r9.close();
    L24:
        return r12;
    L25:
        if (r9 == null) goto L27;
        r9.close();
    L27:
        return r10;
    L28:
        th = move-exception;
        if (r9 != null) goto L48;
    L34:
        throw th;
    L48:
        r9.close();     // Catch: Throwable -> L32
    L32:
        th = move-exception;
        th.addSuppressed(th);
    L35:
        th = move-exception;
        if (r2 != null) goto L46;
    L41:
        throw th;
    L46:
        r2.close();     // Catch: Throwable -> L39
    L39:
        th = move-exception;
        th.addSuppressed(th);
        goto L41
    }

    private static int hsv(float r2, float r3, float r4) {
        return Color.HSVToColor(new float[]{((r2 % 360.0f) + 360.0f) % 360.0f, Math.max(0.0f, Math.min(1.0f, r3)), Math.max(0.0f, Math.min(1.0f, r4))});
    }

    /* JADX WARN: Multi-variable type inference failed */
    static ArrayList<Variant> variantsOf(Bitmap r27) {
        int r3 = r27.getWidth();
        int r7 = r27.getHeight();
        int r8 = r3 * r7;
        int[] r1 = new int[r8];
        r27.getPixels(r1, 0, r3, 0, 0, r3, r7);
        int r0 = 24;
        float[] r2 = new float[24];
        float[] r4 = new float[24];
        float[] r5 = new float[24];
        double[] r6 = new double[24];
        double[] r9 = new double[24];
        float[] r10 = new float[3];
        int r12 = 0;
        float r13 = 0.0f;
        float r14 = 0.0f;
    L3:
        boolean r15 = true;
        char r18 = 0;
        if (r12 >= r8) goto L12;
        Color.colorToHSV(r1[r12], r10);
        float r11 = r10[1];
        float r16 = r10[2];
        if (r11 >= 0.12f) goto L8;
    L10:
        r13 = r13 + 1.0f;
        r14 = r14 + r16;
    L11:
        r12 = r12 + 1;
        r1 = r1;
        r0 = 24;
        goto L3
    L8:
        if (r16 < 0.12f) goto L10;
        float r17 = (0.35f + r16) * r11;
        int r19 = Math.min(23, (int) (r10[0] / 15.0f));
        r2[r19] = r2[r19] + r17;
        r4[r19] = r4[r19] + (r11 * r17);
        r5[r19] = r5[r19] + (r16 * r17);
        double r20 = Math.toRadians(r10[0]);
        double r21 = r6[r19];
        double r23 = Math.cos(r20);
        double r22 = r17;
        r6[r19] = r21 + (r23 * r22);
        r9[r19] = r9[r19] + (Math.sin(r20) * r22);
        goto L11
    L12:
        float[] r24 = new float[r0];
        int r25 = 0;
    L14:
        if (r25 >= r0) goto L16;
        int r110 = r25 + 1;
        r24[r25] = r2[r25] + ((r2[r110 % 24] + r2[(r25 + 23) % 24]) * 0.5f);
        r25 = r110;
        goto L14
    L16:
        ArrayList r26 = new ArrayList();
        boolean[] r111 = new boolean[r0];
        int r112 = 0;
    L18:
        if (r112 >= 3) goto L42;
        int r28 = 0;
        int r113 = -1;
    L20:
        if (r28 >= r0) goto L28;
        if (r111[r28] == true) goto L27;
        if (r113 >= 0) goto L25;
    L26:
        r113 = r28;
        goto L27
    L25:
        if (r24[r28] > r24[r113]) goto L26;
    L27:
        r28 = r28 + 1;
        r0 = 24;
        goto L20
    L28:
        if (r113 < 0) goto L42;
        float r29 = r24[r113];
        if (r29 <= 0.0f) goto L42;
        if (r112 > 0) goto L33;
    L34:
        float r30 = Math.max(0.001f, r2[r113]);
        float[] r31 = r24;
        float[] r210 = r2;
        float[] r211 = r4;
        float r32 = (float) ((Math.toDegrees(Math.atan2(r9[r113], r6[r113])) + 360.0d) % 360.0d);
        if (r210[r113] > 0.0f) goto L37;
        r32 = r113 * 15.0f;
    L37:
        float r33 = r211[r113] / r30;
        float r34 = r5[r113] / r30;
        boolean r212 = r15;
        float[] r114 = new float[3];
        r114[0] = r32;
        r114[r212 ? 1 : 0] = r33;
        r114[2] = r34;
        r26.add(r114);
        int r35 = -1;
    L38:
        if (r35 > r212) goto L40;
        r111[((r113 + r35) + 24) % 24] = r212;
        r35 = r35 + 1;
        goto L38
    L40:
        r111[(r113 + 2) % 24] = r212;
        r111[(r113 + 22) % 24] = r212;
        r112 = r112 + 1;
        r24 = r31;
        r0 = 24;
        r2 = r210;
        r4 = r211;
        r15 = true;
        goto L18
    L33:
        if (r29 >= ((r8 * 0.04f) * 0.3f)) goto L34;
    L42:
        if (r26.isEmpty() == true) goto L44;
    L48:
        ArrayList<Variant> r36 = new ArrayList();
        int r37 = 0;
    L50:
        if (r37 >= r26.size()) goto L56;
        float[] r38 = (float[]) r26.get(r37);
        r37 = r37 + 1;
        float[] r39 = (float[]) r26.get(r37 % r26.size());
        float r40 = r38[r18];
        if (r26.size() <= 1) goto L54;
        float r41 = r39[r18];
    L55:
        float r42 = Math.max(0.35f, Math.min(0.9f, r38[1]));
        Variant r43 = new Variant();
        r43.dark = r18;
        r43.accent = hsv(r40, Math.max(0.55f, r42), 0.78f);
        r43.out1 = hsv(r40, Math.max(0.5f, r42 * 0.95f), 0.86f);
        float r115 = 18.0f + r40;
        r43.out2 = hsv(r115, Math.max(0.5f, 0.85f * r42), 0.93f);
        r43.in = -1;
        r43.bg1 = hsv(r40, 0.2f, 0.93f);
        r43.bg2 = hsv(r41, 0.26f, 0.86f);
        r36.add(r43);
        Variant r44 = new Variant();
        r44.dark = true;
        r44.accent = hsv(r40, Math.max(0.45f, 0.8f * r42), 0.95f);
        r44.out1 = hsv(r40, Math.max(0.55f, r42), 0.58f);
        r44.out2 = hsv(r115, Math.max(0.55f, r42), 0.46f);
        r44.in = hsv(r40, 0.18f, 0.2f);
        r44.bg1 = hsv(r40, 0.42f, 0.17f);
        r44.bg2 = hsv(r41, 0.48f, 0.1f);
        r36.add(r44);
        r18 = 0;
        goto L50
    L54:
        r41 = 28.0f + r40;
        goto L55
    L56:
        return r36;
    L44:
        if (r13 <= 0.0f) goto L46;
        float r116 = r14 / r13;
    L47:
        r26.add(new float[]{215.0f, 0.25f, r116});
        goto L48
    L46:
        r116 = 0.5f;
        goto L47
    }

    private IosgramThemeFromImage(BaseFragment r21, Bitmap r22, ArrayList<Variant> r23, String r24) {
        super(r21.getParentActivity(), IosgramConfig.t("Тема из картинки", "Theme from Image"));
        this.fragment = r21;
        this.variants = r23;
        this.currentId = r24;
        this.edit = r23.get(0).copy();
        final Context r2 = getContext();
        LinearLayout r4 = new LinearLayout(r2);
        r4.setOrientation(1);
        ScrollView r6 = new AnonymousClass1(this, r2);
        r6.setVerticalScrollBarEnabled(false);
        r6.addView(r4, LayoutHelper.createFrame(-1, -2.0f));
        this.content.addView(r6, LayoutHelper.createLinear(-1, -2));
        LinearLayout r7 = this.content;
        r4.addView(sectionTitle(r2, IosgramConfig.t("Недавние картинки", "Recent Pictures")), LayoutHelper.createLinear(-1, -2));
        HorizontalScrollView r8 = new HorizontalScrollView(r2);
        r8.setHorizontalScrollBarEnabled(false);
        LinearLayout r10 = new LinearLayout(r2);
        this.recentRow = r10;
        r10.setOrientation(0);
        r10.setPadding(AndroidUtilities.dp(12.0f), 0, AndroidUtilities.dp(12.0f), 0);
        r8.addView(r10);
        r4.addView(r8, LayoutHelper.createLinear(-1, 64, 0.0f, 0.0f, 0.0f, 14.0f));
        rebuildRecent();
        LinearLayout r9 = new LinearLayout(r2);
        r9.setOrientation(0);
        r9.setGravity(16);
        ImageView r11 = new AnonymousClass2(this, r2);
        r11.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (r22 == null) goto L5;
        r11.setImageBitmap(r22);
    L5:
        this.thumbView = r11;
        r9.addView(r11, LayoutHelper.createLinear(96, 150, 0.0f, 0.0f, 12.0f, 0.0f));
        PreviewView r1 = new PreviewView(r2, true);
        this.bigPreview = r1;
        r9.addView(r1, LayoutHelper.createLinear(0, 150, 1.0f));
        r4.addView(r9, LayoutHelper.createLinear(-1, -2, 16.0f, 0.0f, 16.0f, 14.0f));
        r4.addView(sectionTitle(r2, IosgramConfig.t("Варианты", "Variants")), LayoutHelper.createLinear(-1, -2));
        HorizontalScrollView r3 = new HorizontalScrollView(r2);
        r3.setHorizontalScrollBarEnabled(false);
        LinearLayout r12 = new LinearLayout(r2);
        this.variantRow = r12;
        r12.setOrientation(0);
        r12.setPadding(AndroidUtilities.dp(12.0f), 0, AndroidUtilities.dp(12.0f), 0);
        fillVariants();
        r3.addView(r12);
        r4.addView(r3, LayoutHelper.createLinear(-1, 104, 0.0f, 0.0f, 0.0f, 16.0f));
        r4.addView(sectionTitle(r2, IosgramConfig.t("Цвета — нажмите, чтобы изменить", "Colours — tap to edit")), LayoutHelper.createLinear(-1, -2));
        LinearLayout r5 = new LinearLayout(r2);
        this.swatches = r5;
        r5.setOrientation(1);
        r5.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(12.0f), cardColor()));
        r5.setPadding(0, AndroidUtilities.dp(6.0f), 0, AndroidUtilities.dp(6.0f));
        r4.addView(r5, LayoutHelper.createLinear(-1, -2, 16.0f, 0.0f, 16.0f, 16.0f));
        int r13 = IosColors.accent();
        TextView r14 = new TextView(r2);
        r14.setText(IosgramConfig.t("Сохранить как тему", "Save as Theme"));
        IosFonts.textViewSetTypeface(r14, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r14, 1, 17.0f);
        r14.setTextColor(IosColors.onAccent(r13));
        r14.setGravity(17);
        r14.setBackground(Theme.createSimpleSelectorRoundRectDrawable(AndroidUtilities.dp(25.0f), r13, ColorUtils.blendARGB(r13, -16777216, 0.14f)));
        r14.setOnClickListener(new IosgramThemeFromImage$$ExternalSyntheticLambda8(this));
        r7.addView(r14, LayoutHelper.createLinear(-1, 50, 16.0f, 6.0f, 16.0f, 18.0f));
        select(0);
    }

    private /* synthetic */ void lambda$new$4(View r1) {
        saveTheme(r1);
    }

    private void fillVariants() {
        this.variantRow.removeAllViews();
        final int r1 = 0;
    L4:
        if (r1 >= this.variants.size()) goto L6;
        PreviewView r2 = new PreviewView(getContext(), false);
        r2.variant = this.variants.get(r1);
        r2.setOnClickListener(new IosgramThemeFromImage$$ExternalSyntheticLambda2(this, r1));
        this.variantRow.addView(r2, LayoutHelper.createLinear(78, 104, 4.0f, 0.0f, 4.0f, 0.0f));
        r1 = r1 + 1;
        goto L4
    }

    private /* synthetic */ void lambda$fillVariants$5(int r1, View r2) {
        select(r1);
    }

    private void rebuildRecent() {
        final Context r0 = getContext();
        this.recentRow.removeAllViews();
        View r1 = new AnonymousClass3(this, r0);
        r1.setContentDescription(IosgramConfig.t("Новая картинка", "New Picture"));
        r1.setOnClickListener(new IosgramThemeFromImage$$ExternalSyntheticLambda4(this));
        this.recentRow.addView(r1, LayoutHelper.createLinear(64, 64, 4.0f, 0.0f, 4.0f, 0.0f));
        Iterator<String> r2 = recentIds().iterator();
    L4:
        if (r2.hasNext() == false) goto L6;
        final String r3 = r2.next();
        final ImageView r4 = new AnonymousClass4(this, r0, r3);
        r4.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Utilities.globalQueue.postRunnable(new IosgramThemeFromImage$$ExternalSyntheticLambda5(r3, r4));
        r4.setOnClickListener(new IosgramThemeFromImage$$ExternalSyntheticLambda6(this, r3));
        r4.setOnLongClickListener(new IosgramThemeFromImage$$ExternalSyntheticLambda7(this, r3));
        this.recentRow.addView(r4, LayoutHelper.createLinear(64, 64, 4.0f, 0.0f, 4.0f, 0.0f));
        goto L4
    }

    private /* synthetic */ void lambda$rebuildRecent$6(View r1) {
        dismiss();
        pick(this.fragment);
    }

    static /* synthetic */ void lambda$rebuildRecent$8(String r1, final ImageView r2) {
        final Bitmap r3 = loadRecent(r1);
        if (r3 == null) goto L6;
        AndroidUtilities.runOnUIThread(new IosgramThemeFromImage$$ExternalSyntheticLambda13(r2, r3));
        return;
    }

    static /* synthetic */ void lambda$rebuildRecent$7(ImageView r0, Bitmap r1) {
        r0.setImageBitmap(r1);
    }

    private /* synthetic */ void lambda$rebuildRecent$9(String r1, View r2) {
        openRecent(r1);
    }

    private /* synthetic */ boolean lambda$rebuildRecent$11(final String r3, View r4) {
        AlertDialog.Builder r5 = new AlertDialog.Builder(getContext());
        r5.setTitle(IosgramConfig.t("Убрать из недавних?", "Remove from Recent?"));
        r5.setMessage(IosgramConfig.t("Картинка исчезнет из списка недавних. Сохранённые темы останутся.", "The picture leaves the recent list. Saved themes stay."));
        r5.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
        r5.setPositiveButton(IosgramConfig.t("Убрать", "Remove"), new IosgramThemeFromImage$$ExternalSyntheticLambda10(this, r3));
        AlertDialog r2 = r5.create();
        r2.show();
        r2.redPositive();
        return true;
    }

    private /* synthetic */ void lambda$rebuildRecent$10(String r1, AlertDialog r2, int r3) {
        forget(r1);
        rebuildRecent();
    }

    private void openRecent(final String r3) {
        if (r3.equals(this.currentId) == false) goto L5;
        return;
    L5:
        Utilities.globalQueue.postRunnable(new IosgramThemeFromImage$$ExternalSyntheticLambda16(this, r3));
    }

    private /* synthetic */ void lambda$openRecent$13(final String r4) {
        final Bitmap r0 = loadRecent(r4);
        if (r0 != null) goto L5;
        final ArrayList<Variant> r1 = null;
    L6:
        AndroidUtilities.runOnUIThread(new IosgramThemeFromImage$$ExternalSyntheticLambda3(this, r1, r4, r0));
        return;
    L5:
        r1 = variantsFor(r0);
        goto L6
    }

    private /* synthetic */ void lambda$openRecent$12(ArrayList r2, String r3, Bitmap r4) {
        if (r2 != null) goto L4;
    L10:
        forget(r3);
        rebuildRecent();
        return;
    L4:
        if (r2.isEmpty() == true) goto L10;
        this.currentId = r3;
        this.variants = r2;
        this.thumbView.setImageBitmap(r4);
        fillVariants();
        int r5 = 0;
        select(0);
    L7:
        if (r5 >= this.recentRow.getChildCount()) goto L9;
        this.recentRow.getChildAt(r5).invalidate();
        r5 = r5 + 1;
        goto L7
    }

    private void select(int r6) {
        this.edit = this.variants.get(r6).copy();
        int r1 = 0;
    L4:
        if (r1 >= this.variantRow.getChildCount()) goto L13;
        View r2 = this.variantRow.getChildAt(r1);
        if ((r2 instanceof PreviewView) == false) goto L12;
        PreviewView r3 = (PreviewView) r2;
        if (r1 != r6) goto L10;
        boolean r4 = true;
    L11:
        r3.chosen = r4;
        r2.invalidate();
        goto L12
    L10:
        r4 = false;
    L12:
        r1 = r1 + 1;
        goto L4
    L13:
        rebuildSwatches();
    }

    private void rebuildSwatches() {
        this.bigPreview.variant = this.edit;
        this.bigPreview.invalidate();
        this.swatches.removeAllViews();
        String[] r0 = {IosgramConfig.t("Акцент", "Accent"), IosgramConfig.t("Мои", "Outgoing"), IosgramConfig.t("Мои (градиент)", "Outgoing Gradient"), IosgramConfig.t("Входящие", "Incoming"), IosgramConfig.t("Фон сверху", "Bg top"), IosgramConfig.t("Фон снизу", "Bg bottom")};
        int[] r1 = {this.edit.accent, this.edit.out1, this.edit.out2, this.edit.in, this.edit.bg1, this.edit.bg2};
        LinearLayout r2 = null;
        final int r4 = 0;
    L4:
        if (r4 >= 6) goto L9;
        if ((r4 % 3) != 0) goto L8;
        r2 = new LinearLayout(getContext());
        r2.setOrientation(0);
        this.swatches.addView(r2, LayoutHelper.createLinear(-1, 70));
    L8:
        r2.addView(swatch(r0[r4], r1[r4], new IosgramThemeFromImage$$ExternalSyntheticLambda0(this, r4)), LayoutHelper.createLinear(0, -1, 1.0f));
        r4 = r4 + 1;
        goto L4
    }

    private /* synthetic */ void lambda$rebuildSwatches$14(int r2, Integer r3) {
        if (r2 != 0) goto L4;
        Variant r1 = this.edit;
        r1.accent = r3.intValue();
        return;
    L4:
        if (r2 != 1) goto L6;
        Variant r4 = this.edit;
        r4.out1 = r3.intValue();
        return;
    L6:
        if (r2 != 2) goto L8;
        Variant r5 = this.edit;
        r5.out2 = r3.intValue();
        return;
    L8:
        if (r2 == 3) goto L15;
        Variant r6 = this.edit;
        if (r2 == 4) goto L13;
        r6.bg2 = r3.intValue();
        return;
    L13:
        r6.bg1 = r3.intValue();
        return;
    L15:
        Variant r7 = this.edit;
        r7.in = r3.intValue();
    }

    private View swatch(final String r12, final int r13, final Utilities.Callback<Integer> r14) {
        final Context r0 = getContext();
        LinearLayout r1 = new LinearLayout(r0);
        r1.setOrientation(1);
        r1.setGravity(17);
        r1.addView(new AnonymousClass5(this, r0, r13), LayoutHelper.createLinear(34, 34, 1));
        TextView r4 = new TextView(r0);
        r4.setText(r12);
        IosFonts.textViewSetTextSize(r4, 1, 12.0f);
        IosFonts.textViewSetTypeface(r4, IosFonts.regular());
        r4.setTextColor(secondaryText());
        r4.setGravity(17);
        r4.setSingleLine(true);
        r4.setEllipsize(TextUtils.TruncateAt.END);
        r1.addView(r4, LayoutHelper.createLinear(-1, -2, 4.0f, 4.0f, 4.0f, 0.0f));
        r1.setOnClickListener(new IosgramThemeFromImage$$ExternalSyntheticLambda12(this, r12, r13, r14));
        return r1;
    }

    private /* synthetic */ void lambda$swatch$16(String r3, int r4, final Utilities.Callback r5, View r6) {
        new IosgramColorPicker(getContext(), r3, r4, new IosgramThemeFromImage$$ExternalSyntheticLambda17(this, r5)).show();
    }

    private /* synthetic */ void lambda$swatch$15(Utilities.Callback r2, Integer r3) {
        r2.run(Integer.valueOf(r3.intValue() | (-16777216)));
        rebuildSwatches();
    }

    private void saveTheme(View r8) {
    L25:
        th = move-exception;
        FileLog.e(th);
        BulletinFactory.of(this.fragment).createSimpleBulletin(R$raw.error, IosgramConfig.t("Не удалось сохранить тему.", "Couldn't save the theme.")).show();
        return;
    L3:
        if (this.edit.dark == false) goto L5;
        String r0 = "Night";
    L6:
        Theme.ThemeInfo r1 = Theme.getTheme(r0);     // Catch: Throwable -> L25
        if (r1 == null) goto L24;
        boolean r2 = true;
        Theme.ThemeAccent r3 = r1.getAccent(true);     // Catch: Throwable -> L25
        if (r3 == null) goto L22;
        r3.accentColor = this.edit.accent | (-16777216);     // Catch: Throwable -> L25
        r3.accentColor2 = 0;     // Catch: Throwable -> L25
        r3.myMessagesAccentColor = this.edit.out1 | (-16777216);     // Catch: Throwable -> L25
        int r5 = this.edit.out2;     // Catch: Throwable -> L25
        Variant r6 = this.edit;     // Catch: Throwable -> L25
        if (r5 == 0) goto L13;
        int r7 = r6.out2;     // Catch: Throwable -> L25
    L14:
        r3.myMessagesGradientAccentColor1 = r7 | (-16777216);     // Catch: Throwable -> L25
        r3.myMessagesGradientAccentColor2 = 0;     // Catch: Throwable -> L25
        r3.myMessagesGradientAccentColor3 = 0;     // Catch: Throwable -> L25
        r3.myMessagesAnimated = false;     // Catch: Throwable -> L25
        r3.backgroundOverrideColor = this.edit.bg1 | (-16777216);     // Catch: Throwable -> L25
        r3.backgroundGradientOverrideColor1 = this.edit.bg2 | (-16777216);     // Catch: Throwable -> L25
        r3.backgroundGradientOverrideColor2 = 4294967296L;     // Catch: Throwable -> L25
        r3.backgroundGradientOverrideColor3 = 4294967296L;     // Catch: Throwable -> L25
        r3.backgroundRotation = 45;     // Catch: Throwable -> L25
        r3.patternSlug = "";     // Catch: Throwable -> L25
        r3.patternIntensity = 0.0f;     // Catch: Throwable -> L25
        r3.patternMotion = false;     // Catch: Throwable -> L25
        r3.overrideWallpaper = null;     // Catch: Throwable -> L25
        r1.overrideWallpaper = null;     // Catch: Throwable -> L25
        r3.info = null;     // Catch: Throwable -> L25
        IosgramAccent.adoptGenerated(r1, r3, this.edit.out1, this.edit.out2, this.edit.in);     // Catch: Throwable -> L25
        Theme.saveThemeAccents(r1, true, false, false, false);     // Catch: Throwable -> L25
        if (Theme.isCurrentThemeNight() == true) goto L17;
    L18:
        r2 = false;
    L19:
        Theme.switchThemeWithReveal(r1, r2, r3.id, r8);     // Catch: Throwable -> L25
        EmojiThemes.saveCustomTheme(r1, r3.id);     // Catch: Throwable -> L25
        dismiss();     // Catch: Throwable -> L25
        AndroidUtilities.runOnUIThread(new IosgramThemeFromImage$$ExternalSyntheticLambda11(this), 400);     // Catch: Throwable -> L25
        return;
    L17:
        if (Theme.isCurrentThemeDark() == this.edit.dark) goto L19;
    L13:
        r7 = r6.out1;     // Catch: Throwable -> L25
        goto L14
    L22:
        throw new IllegalStateException("no accent");     // Catch: Throwable -> L25
    L24:
        throw new IllegalStateException("no base theme");     // Catch: Throwable -> L25
    L5:
        r0 = "Blue";
        goto L6
    }

    private /* synthetic */ void lambda$saveTheme$17() {
        if (this.fragment.getParentActivity() == null) goto L6;
        BulletinFactory.of(this.fragment).createSimpleBulletin(R$raw.contact_check, IosgramConfig.t("Тема сохранена — она в списке тем.", "Theme saved — it's in the theme list.")).show();
        return;
    }
}
