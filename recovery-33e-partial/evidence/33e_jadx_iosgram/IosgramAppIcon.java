package org.telegram.ui.iosgram;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import androidx.core.graphics.PathParser;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.ui.LauncherIconController;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramAppIcon {
    private static final String KEY_ALIAS = "app_icon_alias";
    private static final String KEY_BG = "app_icon_bg";
    private static final String KEY_CUSTOM_BG = "app_icon_custom_bg";
    private static final String KEY_CUSTOM_GLYPH = "app_icon_custom_glyph";
    private static final String KEY_GLYPH = "app_icon_glyph";
    public static final int MODE_CUSTOM = 2;
    public static final int MODE_DARK = 0;
    public static final int MODE_LIGHT = 1;
    private static final String PREFS = "iosgram";
    private static Path glyphPath;
    private static volatile boolean healedOnce;
    private static final Matrix matrix = null;
    private static final Paint paint = null;
    private static final Path tmp = null;

    private IosgramAppIcon() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram", 0);
    }

    public static int count() {
        return IosgramAppIconPalette.KEYS.length;
    }

    public static int indexOf(String r2) {
        int r0 = 0;
    L4:
        if (r0 >= IosgramAppIconPalette.KEYS.length) goto L9;
        if (IosgramAppIconPalette.KEYS[r0].equals(r2) == true) goto L7;
        r0 = r0 + 1;
        goto L4
    L7:
        return r0;
    L9:
        return -1;
    }

    public static String key(int r1) {
        return IosgramAppIconPalette.KEYS[r1];
    }

    public static int color(int r1) {
        return IosgramAppIconPalette.COLORS[r1];
    }

    public static int color(String r1) {
        int r2 = indexOf(r1);
        if (r2 >= 0) goto L7;
        return -16777216;
    L7:
        return IosgramAppIconPalette.COLORS[r2];
    }

    public static String colorName(int r2) {
        return IosgramConfig.t(IosgramAppIconPalette.NAMES_RU[r2], IosgramAppIconPalette.NAMES_EN[r2]);
    }

    public static String currentBg() {
        return valid(prefs().getString("app_icon_bg", "black"), "black");
    }

    public static String currentGlyph() {
        return valid(prefs().getString("app_icon_glyph", "white"), "white");
    }

    public static String customBg() {
        return valid(prefs().getString("app_icon_custom_bg", "lilac"), "lilac");
    }

    public static String customGlyph() {
        return valid(prefs().getString("app_icon_custom_glyph", "white"), "white");
    }

    private static String valid(String r1, String r2) {
        if (indexOf(r1) < 0) goto L5;
        return r1;
    L5:
        return r2;
    }

    public static int mode() {
        String r0 = currentBg();
        String r1 = currentGlyph();
        if ("black".equals(r0) == false) goto L9;
        if ("white".equals(r1) == false) goto L9;
        return 0;
    L9:
        if ("white".equals(r0) == true) goto L11;
        return 2;
    L11:
        if ("black".equals(r1) == false) goto L16;
        return 1;
    L16:
        return 2;
    }

    private static boolean isDefault(String r1, String r2) {
        if ("black".equals(r1) == true) goto L5;
        return false;
    L5:
        if ("white".equals(r2) == false) goto L10;
        return true;
    L10:
        return false;
    }

    public static String[] resolveCuratedPair(String r5, String r6) {
        String r0 = "black";
        if ("black".equals(r5) == true) goto L16;
        if ("white".equals(r5) == true) goto L16;
        if ("black".equals(r6) == true) goto L16;
        if ("white".equals(r6) == true) goto L16;
        int r7 = color(r5);
        if (((((((r7 >> 16) & 255) * 0.299f) + (((r7 >> 8) & 255) * 0.587f)) + ((r7 & 255) * 0.114f)) / 255.0f) > 0.72f) goto L14;
        r0 = "white";
    L14:
        return new String[]{r5, r0};
    L16:
        if (r5.equals(r6) == true) goto L20;
        return new String[]{r5, r6};
    L20:
        if ("white".equals(r5) == true) goto L23;
        r0 = "white";
    L23:
        return new String[]{r5, r0};
    }

    private static ComponentName component(Context r3, String r4, String r5) {
        String[] r6 = resolveCuratedPair(r4, r5);
        if (isDefault(r6[0], r6[1]) == false) goto L5;
        String r7 = "org.telegram.messenger.DefaultIcon";
    L7:
        return new ComponentName(r3.getPackageName(), r7);
    L5:
        r7 = "org.telegram.messenger.IosgramIcon_" + r6[0] + "_" + r6[1];
        goto L7
    }

    public static boolean apply(String r9, String r10) {
        if (r9 == null) goto L32;
        if (r10 == null) goto L32;
        if (r9.equals(r10) == true) goto L32;
        if (indexOf(r9) < 0) goto L32;
        if (indexOf(r10) < 0) goto L32;
        Context r2 = ApplicationLoader.applicationContext;
        PackageManager r3 = r2.getPackageManager();
        ComponentName r4 = component(r2, r9, r10);
        r3.setComponentEnabledSetting(r4, 1, 1);     // Catch: Exception -> L30
        String r6 = prefs().getString("app_icon_alias", null);     // Catch: Exception -> L30
        if (r6 != null) goto L15;
    L20:
        disableOtherAliases(r2, r3, r4);     // Catch: Exception -> L30
        SharedPreferences.Editor r0 = prefs().edit().putString("app_icon_bg", r9).putString("app_icon_glyph", r10).putString("app_icon_alias", r4.getClassName());
        if (isDefault(r9, r10) == false) goto L24;
    L28:
        r0.apply();
        return true;
    L24:
        if ("white".equals(r9) == true) goto L26;
    L27:
        r0.putString("app_icon_custom_bg", r9).putString("app_icon_custom_glyph", r10);
        goto L28
    L26:
        if ("black".equals(r10) == true) goto L28;
    L15:
        if (r6.equals(r4.getClassName()) == true) goto L20;
        r3.setComponentEnabledSetting(new ComponentName(r2.getPackageName(), r6), 2, 1);     // Catch: Exception -> L18
    L18:
        e = move-exception;
        FileLog.e(e);     // Catch: Exception -> L30
    L30:
        e = move-exception;
        FileLog.e(e);
    L32:
        return false;
    }

    private static void disableOtherAliases(Context r9, PackageManager r10, ComponentName r11) {
        String r0 = r9.getPackageName();
        String r12 = r11.getClassName();
        LauncherIconController.LauncherIcon[] r1 = LauncherIconController.LauncherIcon.values();
        int r2 = r1.length;
        int r3 = 0;
        int r4 = 0;
    L4:
        if (r4 < r2) goto L34;
        ComponentName r13 = new ComponentName(r0, "org.telegram.messenger.DefaultIcon");     // Catch: Throwable -> L28
        if (r13.getClassName().equals(r12) == true) goto L17;
        if (r10.getComponentEnabledSetting(r13) != 1) goto L17;
        r10.setComponentEnabledSetting(r13, 2, 1);     // Catch: Throwable -> L28
    L17:
        String[] r14 = IosgramAppIconPalette.ALIASES;
        int r5 = r14.length;
    L18:
        if (r3 >= r5) goto L26;
        ComponentName r6 = new ComponentName(r0, "org.telegram.messenger.IosgramIcon_" + r14[r3]);     // Catch: Throwable -> L29
        if (r6.getClassName().equals(r12) == true) goto L25;
        if (r10.getComponentEnabledSetting(r6) != 1) goto L25;
        r10.setComponentEnabledSetting(r6, 2, 1);     // Catch: Throwable -> L29
    L25:
        r3 = r3 + 1;
        goto L18
    L26:
        return;
    L34:
        ComponentName r7 = r1[r4].getComponentName(r9);     // Catch: Throwable -> L27
        if (r7.getClassName().equals(r12) == true) goto L11;
        if (r10.getComponentEnabledSetting(r7) == 2) goto L11;
        r10.setComponentEnabledSetting(r7, 2, 1);     // Catch: Throwable -> L27
    L11:
        r4 = r4 + 1;
        goto L4
    }

    public static void ensureSingleAliasEnabled() {
        if (healedOnce == false) goto L5;
        return;
    L5:
        healedOnce = true;
        Utilities.globalQueue.postRunnable(new IosgramAppIcon$$ExternalSyntheticLambda0());
    }

    public static void healAliasesSync() {
        Context r1 = ApplicationLoader.applicationContext;     // Catch: Throwable -> L17
        if (r1 != null) goto L6;
        return;
    L6:
        PackageManager r2 = r1.getPackageManager();     // Catch: Throwable -> L17
        String r3 = currentBg();     // Catch: Throwable -> L17
        String r4 = currentGlyph();     // Catch: Throwable -> L17
        ComponentName r5 = component(r1, r3, r4);     // Catch: Throwable -> L17
        int r6 = r2.getComponentEnabledSetting(r5);     // Catch: Throwable -> L17
        if (r6 != 1) goto L9;
    L12:
        String r7 = prefs().getString("app_icon_alias", null);     // Catch: Throwable -> L17
        if (r5.getClassName().equals(r7) == true) goto L15;
        prefs().edit().putString("app_icon_alias", r5.getClassName()).apply();     // Catch: Throwable -> L17
    L15:
        disableOtherAliases(r1, r2, r5);     // Catch: Throwable -> L17
        return;
    L9:
        if (isDefault(r3, r4) == false) goto L11;
        if (r6 == 0) goto L12;
    L11:
        r2.setComponentEnabledSetting(r5, 1, 1);     // Catch: Throwable -> L17
    L17:
        th = move-exception;
        FileLog.e(th);
    }

    public static boolean isColorAliasEnabled() {
        if (isDefault(currentBg(), currentGlyph()) == true) goto L7;
        healAliasesSync();     // Catch: Throwable -> L15
        healedOnce = true;     // Catch: Throwable -> L15
        return true;
    L7:
        String r1 = prefs().getString("app_icon_alias", null);     // Catch: Throwable -> L15
        if (r1 == null) goto L14;
        if (r1.endsWith(".DefaultIcon") == true) goto L14;
        Context r3 = ApplicationLoader.applicationContext;     // Catch: Throwable -> L15
        if (r3.getPackageManager().getComponentEnabledSetting(new ComponentName(r3.getPackageName(), r1)) != 1) goto L14;
        return true;
    L14:
        return false;
    }

    private static Path glyph() {
        if (glyphPath != null) goto L9;
        Path r0 = PathParser.createPathFromPathData("M95.2,455.6C98.9,455.0 100.6,454.7 108.6,452.7C125.5,448.6 146.1,440.8 164.1,431.8C169.7,428.9 179.5,423.6 184.1,420.9C187.9,418.6 188.1,418.5 189.8,418.7C190.8,418.8 193.4,419.3 195.5,419.9C205.9,422.7 222.8,425.5 236.2,426.6C245.5,427.3 267.0,427.3 275.8,426.6C296.1,424.8 312.0,421.7 331.0,415.7C342.9,411.9 352.3,408.2 362.1,403.2C385.7,391.5 402.0,379.9 419.0,362.9C429.1,352.7 434.6,346.0 442.1,334.9C457.4,312.4 466.7,287.5 470.0,260.9C471.3,249.7 471.3,233.2 470.0,222.4C466.1,192.6 456.1,167.2 438.3,142.4C431.4,132.8 423.0,123.5 412.7,113.9C393.5,96.1 368.8,81.1 342.5,71.3C320.4,63.1 300.2,58.6 275.8,56.5C268.9,55.9 242.7,55.9 235.9,56.5C209.4,58.8 186.9,64.3 162.0,74.3C154.5,77.4 151.0,79.0 142.1,83.9C129.9,90.6 124.1,94.3 115.2,100.9C97.0,114.5 80.9,131.4 69.2,149.0C56.5,168.3 48.4,187.9 43.9,210.7C41.7,221.7 41.2,227.6 41.2,241.0C41.2,253.0 41.4,255.6 42.9,265.6C46.7,290.8 55.2,312.7 69.7,334.4C75.7,343.5 82.5,352.0 90.5,360.4C92.3,362.3 93.7,363.9 93.7,364.0C93.7,364.7 90.4,375.7 88.5,381.3C84.7,392.5 81.4,400.4 70.6,424.0C67.0,431.8 66.2,434.3 66.1,438.8C65.8,445.4 67.6,449.2 72.5,452.4C77.5,455.7 86.4,456.9 95.2,455.6ZM199.4,336.2C197.7,335.7 196.1,334.8 194.2,332.9C190.7,329.7 189.7,325.5 190.4,317.2C190.8,311.8 191.3,307.0 191.8,302.7C192.1,299.9 192.3,298.9 193.1,293.4C195.8,275.7 196.3,272.0 196.3,268.8C196.4,263.5 197.8,265.2 176.6,244.8C162.5,231.3 156.6,224.9 153.4,220.0C151.1,216.5 150.7,215.3 150.9,212.2C151.2,207.8 153.7,204.0 157.6,202.2C161.1,200.5 171.2,198.6 185.3,196.8C188.4,196.5 192.7,195.9 194.8,195.6C197.0,195.3 200.0,195.0 201.6,194.8C207.4,194.2 215.3,193.1 216.6,192.7C219.0,192.1 220.4,191.2 221.5,189.4C222.7,187.5 226.1,180.7 230.5,171.3C235.3,160.9 243.6,144.6 246.1,140.4C249.0,135.7 251.0,133.4 253.3,132.1C255.0,131.2 255.5,131.1 258.2,131.1C260.7,131.1 261.5,131.2 262.8,131.9C266.0,133.4 269.0,137.4 273.8,146.5C276.9,152.5 284.4,167.8 287.5,174.5C290.6,181.4 295.0,189.8 295.9,190.7C297.1,191.9 300.1,192.9 304.0,193.5C305.5,193.6 307.9,194.0 309.4,194.1C310.8,194.3 313.4,194.6 315.2,194.8C316.9,195.0 319.4,195.3 320.6,195.5C321.8,195.7 324.1,196.0 325.6,196.1C330.0,196.6 338.9,197.8 340.0,198.0C340.6,198.1 343.4,198.6 346.3,199.0C355.5,200.5 359.3,201.8 361.7,204.1C364.4,206.6 365.5,209.3 365.5,213.0C365.5,214.7 365.3,215.6 364.5,217.2C362.4,221.7 355.8,229.2 343.9,240.7C340.6,243.8 334.3,249.8 329.9,254.1C325.5,258.4 321.5,262.5 321.0,263.3C320.4,264.3 320.1,265.5 320.0,266.9C319.8,269.2 319.8,269.6 321.9,283.7C324.0,297.6 324.5,301.7 325.0,305.9C326.6,321.2 326.6,325.5 324.9,329.2C323.8,331.5 321.4,334.0 319.0,335.2C317.1,336.1 316.3,336.3 314.5,336.3C311.3,336.2 307.7,335.1 303.2,332.7C302.0,332.1 299.2,330.6 296.8,329.4C291.9,326.8 286.0,323.7 280.2,320.4C277.9,319.1 275.0,317.5 273.6,316.8C272.2,316.0 270.2,314.9 269.1,314.3C268.0,313.6 265.7,312.4 263.8,311.5C260.9,310.1 260.3,310.0 258.2,309.9C256.0,309.9 255.6,310.0 251.6,312.0C249.3,313.2 246.4,314.7 245.2,315.3C224.7,326.8 211.1,333.8 206.4,335.4C203.9,336.2 200.8,336.5 199.4,336.2Z");     // Catch: Exception -> L6
        glyphPath = r0;     // Catch: Exception -> L6
    L7:
        r0.setFillType(Path.FillType.WINDING);
    L6:
        r0 = new Path();
        glyphPath = r0;
    L9:
        return glyphPath;
    }

    static {
        Paint r0 = new Paint(1);
        IosFonts.onNewPaint(r0);
        paint = r0;
        tmp = new Path();
        matrix = new Matrix();
    }

    public static void draw(Canvas r1, RectF r2, int r3, int r4) {
        draw(r1, r2, r3, r4, true);
    }

    public static void draw(Canvas r5, RectF r6, int r7, int r8, boolean r9) {
        float r0 = r6.width() * 0.2237f;
        Paint r1 = paint;
        r1.setStyle(Paint.Style.FILL);
        r1.setColor(r7);
        r5.drawRoundRect(r6, r0, r0, r1);
        float r2 = (((((r7 >> 16) & 255) * 0.299f) + (((r7 >> 8) & 255) * 0.587f)) + ((r7 & 255) * 0.114f)) / 255.0f;
        if (r9 == true) goto L5;
    L13:
        float r10 = ((r6.width() / 512.0f) * 0.72f) * 0.95f;
        Matrix r11 = matrix;
        r11.reset();
        r11.postTranslate(-256.0f, -254.0f);
        r11.postScale(r10, r10);
        r11.postTranslate(r6.centerX(), r6.centerY());
        Path r12 = tmp;
        r12.rewind();
        glyph().transform(r11, r12);
        r1.setColor(r8);
        r5.drawPath(r12, r1);
        return;
    L5:
        if (r2 <= 0.92f) goto L7;
    L8:
        r1.setStyle(Paint.Style.STROKE);
        r1.setStrokeWidth(Math.max(1.0f, r6.width() / 120.0f));
        if (r2 <= 0.5f) goto L11;
        int r13 = 520093696;
    L12:
        r1.setColor(r13);
        r5.drawRoundRect(r6, r0, r0, r1);
        r1.setStyle(Paint.Style.FILL);
        goto L13
    L11:
        r13 = 788529151;
        goto L12
    L7:
        if (r2 >= 0.06f) goto L13;
        goto L8
    }
}
