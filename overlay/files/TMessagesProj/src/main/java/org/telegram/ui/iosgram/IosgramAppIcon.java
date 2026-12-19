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
import org.telegram.ui.ios.IosColorTokens;
import org.telegram.ui.ios.IosFonts;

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
    private static final Matrix matrix;
    private static final Paint paint;
    private static final Path tmp;

    private IosgramAppIcon() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram", 0);
    }

    public static int count() {
        return IosgramAppIconPalette.KEYS.length;
    }

    public static int indexOf(String str) {
        for (int i = 0; i < IosgramAppIconPalette.KEYS.length; i++) {
            if (IosgramAppIconPalette.KEYS[i].equals(str)) {
                return i;
            }
        }
        return -1;
    }

    public static String key(int i) {
        return IosgramAppIconPalette.KEYS[i];
    }

    public static int color(int i) {
        return IosgramAppIconPalette.COLORS[i];
    }

    public static int color(String str) {
        int iIndexOf = indexOf(str);
        if (iIndexOf < 0) {
            return -16777216;
        }
        return IosgramAppIconPalette.COLORS[iIndexOf];
    }

    public static String colorName(int i) {
        return IosgramConfig.t(IosgramAppIconPalette.NAMES_RU[i], IosgramAppIconPalette.NAMES_EN[i]);
    }

    public static String currentBg() {
        return valid(prefs().getString(KEY_BG, "black"), "black");
    }

    public static String currentGlyph() {
        return valid(prefs().getString(KEY_GLYPH, "white"), "white");
    }

    public static String customBg() {
        return valid(prefs().getString(KEY_CUSTOM_BG, "lilac"), "lilac");
    }

    public static String customGlyph() {
        return valid(prefs().getString(KEY_CUSTOM_GLYPH, "white"), "white");
    }

    private static String valid(String str, String str2) {
        return indexOf(str) >= 0 ? str : str2;
    }

    public static int mode() {
        String strCurrentBg = currentBg();
        String strCurrentGlyph = currentGlyph();
        if ("black".equals(strCurrentBg) && "white".equals(strCurrentGlyph)) {
            return 0;
        }
        return ("white".equals(strCurrentBg) && "black".equals(strCurrentGlyph)) ? 1 : 2;
    }

    private static boolean isDefault(String str, String str2) {
        return "black".equals(str) && "white".equals(str2);
    }

    public static String[] resolveCuratedPair(String str, String str2) {
        if ("black".equals(str) || "white".equals(str) || "black".equals(str2) || "white".equals(str2)) {
            if (str.equals(str2)) {
                return new String[]{str, "white".equals(str) ? "black" : "white"};
            }
            return new String[]{str, str2};
        }
        int iColor = color(str);
        return new String[]{str, (((((float) ((iColor >> 16) & IosColorTokens.chatList_itemBackgroundColor)) * 0.299f) + (((float) ((iColor >> 8) & IosColorTokens.chatList_itemBackgroundColor)) * 0.587f)) + (((float) (iColor & IosColorTokens.chatList_itemBackgroundColor)) * 0.114f)) / 255.0f <= 0.72f ? "white" : "black"};
    }

    private static ComponentName component(Context context, String str, String str2) {
        String str3;
        String[] strArrResolveCuratedPair = resolveCuratedPair(str, str2);
        if (isDefault(strArrResolveCuratedPair[0], strArrResolveCuratedPair[1])) {
            str3 = "org.telegram.messenger.DefaultIcon";
        } else {
            str3 = "org.telegram.messenger.IosgramIcon_" + strArrResolveCuratedPair[0] + "_" + strArrResolveCuratedPair[1];
        }
        return new ComponentName(context.getPackageName(), str3);
    }

    public static boolean apply(String str, String str2) {
        if (str != null && str2 != null && !str.equals(str2) && indexOf(str) >= 0 && indexOf(str2) >= 0) {
            Context context = ApplicationLoader.applicationContext;
            PackageManager packageManager = context.getPackageManager();
            ComponentName componentNameComponent = component(context, str, str2);
            try {
                packageManager.setComponentEnabledSetting(componentNameComponent, 1, 1);
                String string = prefs().getString(KEY_ALIAS, null);
                if (string != null && !string.equals(componentNameComponent.getClassName())) {
                    try {
                        packageManager.setComponentEnabledSetting(new ComponentName(context.getPackageName(), string), 2, 1);
                    } catch (Exception e) {
                        FileLog.e(e);
                    }
                }
                disableOtherAliases(context, packageManager, componentNameComponent);
                SharedPreferences.Editor editorPutString = prefs().edit().putString(KEY_BG, str).putString(KEY_GLYPH, str2).putString(KEY_ALIAS, componentNameComponent.getClassName()).putBoolean("app_icon_verified_once", true);
                if (!isDefault(str, str2) && (!"white".equals(str) || !"black".equals(str2))) {
                    editorPutString.putString(KEY_CUSTOM_BG, str).putString(KEY_CUSTOM_GLYPH, str2);
                }
                editorPutString.apply();
                notifyWidgetsUpdated(context);
                return true;
            } catch (Exception e2) {
                FileLog.e(e2);
            }
        }
        return false;
    }

    private static void notifyWidgetsUpdated(Context context) {
        try {
            final android.appwidget.AppWidgetManager awm = android.appwidget.AppWidgetManager.getInstance(context);
            final Class<?>[] providers = new Class<?>[] {
                org.telegram.messenger.ChatsWidgetProvider.class,
                org.telegram.messenger.ContactsWidgetProvider.class
            };
            for (Class<?> cls : providers) {
                final ComponentName cn = new ComponentName(context, cls);
                final int[] ids = awm.getAppWidgetIds(cn);
                if (ids != null && ids.length > 0) {
                    final android.content.Intent intent = new android.content.Intent(context, cls);
                    intent.setAction(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_UPDATE);
                    intent.putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
                    context.sendBroadcast(intent);
                }
            }
        } catch (Throwable ignore) {
        }
    }

    private static void disableOtherAliases(Context context, PackageManager packageManager, ComponentName componentName) {
        String packageName = context.getPackageName();
        String className = componentName.getClassName();
        for (LauncherIconController.LauncherIcon launcherIcon : LauncherIconController.LauncherIcon.values()) {
            try {
                ComponentName componentName2 = launcherIcon.getComponentName(context);
                if (!componentName2.getClassName().equals(className) && packageManager.getComponentEnabledSetting(componentName2) != 2) {
                    packageManager.setComponentEnabledSetting(componentName2, 2, 1);
                }
            } catch (Throwable unused) {
            }
        }
        try {
            ComponentName componentName3 = new ComponentName(packageName, "org.telegram.messenger.DefaultIcon");
            if (!componentName3.getClassName().equals(className) && packageManager.getComponentEnabledSetting(componentName3) == 1) {
                packageManager.setComponentEnabledSetting(componentName3, 2, 1);
            }
        } catch (Throwable unused2) {
        }
        for (String str : IosgramAppIconPalette.ALIASES) {
            try {
                ComponentName componentName4 = new ComponentName(packageName, "org.telegram.messenger.IosgramIcon_" + str);
                if (!componentName4.getClassName().equals(className) && packageManager.getComponentEnabledSetting(componentName4) == 1) {
                    packageManager.setComponentEnabledSetting(componentName4, 2, 1);
                }
            } catch (Throwable unused3) {
            }
        }
    }

    public static void ensureSingleAliasEnabled() {
        if (healedOnce) {
            return;
        }
        healedOnce = true;
        Utilities.globalQueue.postRunnable(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramAppIcon$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                try {
                    Context context = ApplicationLoader.applicationContext;
                    if (context == null) return;
                    String wanted = component(context, currentBg(), currentGlyph()).getClassName();
                    if (wanted.equals(prefs().getString(KEY_ALIAS, null)) && prefs().getBoolean("app_icon_verified_once", false)) {
                        return;
                    }
                    IosgramAppIcon.healAliasesSync();
                    prefs().edit().putBoolean("app_icon_verified_once", true).apply();
                } catch (Throwable th) {
                    FileLog.e(th);
                }
            }
        });
    }

    public static void healAliasesSync() {
        try {
            Context context = ApplicationLoader.applicationContext;
            if (context == null) {
                return;
            }
            PackageManager packageManager = context.getPackageManager();
            String strCurrentBg = currentBg();
            String strCurrentGlyph = currentGlyph();
            ComponentName componentNameComponent = component(context, strCurrentBg, strCurrentGlyph);
            int componentEnabledSetting = packageManager.getComponentEnabledSetting(componentNameComponent);
            if (componentEnabledSetting != 1 && (!isDefault(strCurrentBg, strCurrentGlyph) || componentEnabledSetting != 0)) {
                packageManager.setComponentEnabledSetting(componentNameComponent, 1, 1);
            }
            if (!componentNameComponent.getClassName().equals(prefs().getString(KEY_ALIAS, null))) {
                prefs().edit().putString(KEY_ALIAS, componentNameComponent.getClassName()).apply();
            }
            disableOtherAliases(context, packageManager, componentNameComponent);
        } catch (Throwable th) {
            FileLog.e(th);
        }
    }

    public static boolean isColorAliasEnabled() {
        try {
            if (!isDefault(currentBg(), currentGlyph())) {
                healAliasesSync();
                healedOnce = true;
                return true;
            }
            String string = prefs().getString(KEY_ALIAS, null);
            if (string != null && !string.endsWith(".DefaultIcon")) {
                Context context = ApplicationLoader.applicationContext;
                if (context.getPackageManager().getComponentEnabledSetting(new ComponentName(context.getPackageName(), string)) == 1) {
                    return true;
                }
            }
            return false;
        } catch (Throwable unused) {
            return false;
        }
    }

    private static Path glyph() {
        Path path;
        if (glyphPath == null) {
            try {
                path = PathParser.createPathFromPathData("M95.2,455.6C98.9,455.0 100.6,454.7 108.6,452.7C125.5,448.6 146.1,440.8 164.1,431.8C169.7,428.9 179.5,423.6 184.1,420.9C187.9,418.6 188.1,418.5 189.8,418.7C190.8,418.8 193.4,419.3 195.5,419.9C205.9,422.7 222.8,425.5 236.2,426.6C245.5,427.3 267.0,427.3 275.8,426.6C296.1,424.8 312.0,421.7 331.0,415.7C342.9,411.9 352.3,408.2 362.1,403.2C385.7,391.5 402.0,379.9 419.0,362.9C429.1,352.7 434.6,346.0 442.1,334.9C457.4,312.4 466.7,287.5 470.0,260.9C471.3,249.7 471.3,233.2 470.0,222.4C466.1,192.6 456.1,167.2 438.3,142.4C431.4,132.8 423.0,123.5 412.7,113.9C393.5,96.1 368.8,81.1 342.5,71.3C320.4,63.1 300.2,58.6 275.8,56.5C268.9,55.9 242.7,55.9 235.9,56.5C209.4,58.8 186.9,64.3 162.0,74.3C154.5,77.4 151.0,79.0 142.1,83.9C129.9,90.6 124.1,94.3 115.2,100.9C97.0,114.5 80.9,131.4 69.2,149.0C56.5,168.3 48.4,187.9 43.9,210.7C41.7,221.7 41.2,227.6 41.2,241.0C41.2,253.0 41.4,255.6 42.9,265.6C46.7,290.8 55.2,312.7 69.7,334.4C75.7,343.5 82.5,352.0 90.5,360.4C92.3,362.3 93.7,363.9 93.7,364.0C93.7,364.7 90.4,375.7 88.5,381.3C84.7,392.5 81.4,400.4 70.6,424.0C67.0,431.8 66.2,434.3 66.1,438.8C65.8,445.4 67.6,449.2 72.5,452.4C77.5,455.7 86.4,456.9 95.2,455.6ZM199.4,336.2C197.7,335.7 196.1,334.8 194.2,332.9C190.7,329.7 189.7,325.5 190.4,317.2C190.8,311.8 191.3,307.0 191.8,302.7C192.1,299.9 192.3,298.9 193.1,293.4C195.8,275.7 196.3,272.0 196.3,268.8C196.4,263.5 197.8,265.2 176.6,244.8C162.5,231.3 156.6,224.9 153.4,220.0C151.1,216.5 150.7,215.3 150.9,212.2C151.2,207.8 153.7,204.0 157.6,202.2C161.1,200.5 171.2,198.6 185.3,196.8C188.4,196.5 192.7,195.9 194.8,195.6C197.0,195.3 200.0,195.0 201.6,194.8C207.4,194.2 215.3,193.1 216.6,192.7C219.0,192.1 220.4,191.2 221.5,189.4C222.7,187.5 226.1,180.7 230.5,171.3C235.3,160.9 243.6,144.6 246.1,140.4C249.0,135.7 251.0,133.4 253.3,132.1C255.0,131.2 255.5,131.1 258.2,131.1C260.7,131.1 261.5,131.2 262.8,131.9C266.0,133.4 269.0,137.4 273.8,146.5C276.9,152.5 284.4,167.8 287.5,174.5C290.6,181.4 295.0,189.8 295.9,190.7C297.1,191.9 300.1,192.9 304.0,193.5C305.5,193.6 307.9,194.0 309.4,194.1C310.8,194.3 313.4,194.6 315.2,194.8C316.9,195.0 319.4,195.3 320.6,195.5C321.8,195.7 324.1,196.0 325.6,196.1C330.0,196.6 338.9,197.8 340.0,198.0C340.6,198.1 343.4,198.6 346.3,199.0C355.5,200.5 359.3,201.8 361.7,204.1C364.4,206.6 365.5,209.3 365.5,213.0C365.5,214.7 365.3,215.6 364.5,217.2C362.4,221.7 355.8,229.2 343.9,240.7C340.6,243.8 334.3,249.8 329.9,254.1C325.5,258.4 321.5,262.5 321.0,263.3C320.4,264.3 320.1,265.5 320.0,266.9C319.8,269.2 319.8,269.6 321.9,283.7C324.0,297.6 324.5,301.7 325.0,305.9C326.6,321.2 326.6,325.5 324.9,329.2C323.8,331.5 321.4,334.0 319.0,335.2C317.1,336.1 316.3,336.3 314.5,336.3C311.3,336.2 307.7,335.1 303.2,332.7C302.0,332.1 299.2,330.6 296.8,329.4C291.9,326.8 286.0,323.7 280.2,320.4C277.9,319.1 275.0,317.5 273.6,316.8C272.2,316.0 270.2,314.9 269.1,314.3C268.0,313.6 265.7,312.4 263.8,311.5C260.9,310.1 260.3,310.0 258.2,309.9C256.0,309.9 255.6,310.0 251.6,312.0C249.3,313.2 246.4,314.7 245.2,315.3C224.7,326.8 211.1,333.8 206.4,335.4C203.9,336.2 200.8,336.5 199.4,336.2Z");
                glyphPath = path;
            } catch (Exception unused) {
                path = new Path();
                glyphPath = path;
            }
            path.setFillType(Path.FillType.WINDING);
        }
        return glyphPath;
    }

    static {
        Paint paint2 = new Paint(1);
        IosFonts.onNewPaint(paint2);
        paint = paint2;
        tmp = new Path();
        matrix = new Matrix();
    }

    public static void draw(Canvas canvas, RectF rectF, int i, int i2) {
        draw(canvas, rectF, i, i2, true);
    }

    public static void drawCircle(Canvas canvas, RectF rectF, int bg, int fg, boolean border) {
        final float cx = rectF.centerX();
        final float cy = rectF.centerY();
        final float r = Math.min(rectF.width(), rectF.height()) * 0.5f;
        final Paint p = paint;
        p.setStyle(Paint.Style.FILL);
        p.setColor(bg);
        canvas.drawCircle(cx, cy, r, p);
        final float lum = (((((bg >> 16) & 255) * 0.299f) + (((bg >> 8) & 255) * 0.587f)) + ((bg & 255) * 0.114f)) / 255.0f;
        if (border && (lum > 0.92f || lum < 0.06f)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.0f, r * 2.0f / 120.0f));
            p.setColor(lum > 0.5f ? 520093696 : 788529151);
            canvas.drawCircle(cx, cy, r - p.getStrokeWidth() * 0.5f, p);
            p.setStyle(Paint.Style.FILL);
        }
        final float scale = ((r * 2.0f) / 512.0f) * 0.68f * 0.95f;
        final Matrix m = matrix;
        m.reset();
        m.postTranslate(-256.0f, -254.0f);
        m.postScale(scale, scale);
        m.postTranslate(cx, cy);
        final Path path = tmp;
        path.rewind();
        glyph().transform(m, path);
        p.setColor(fg);
        canvas.drawPath(path, p);
    }

    public static void draw(Canvas canvas, RectF rectF, int i, int i2, boolean z) {
        float fWidth = rectF.width() * 0.2237f;
        Paint paint2 = paint;
        paint2.setStyle(Paint.Style.FILL);
        paint2.setColor(i);
        canvas.drawRoundRect(rectF, fWidth, fWidth, paint2);
        float f = (((((i >> 16) & IosColorTokens.chatList_itemBackgroundColor) * 0.299f) + (((i >> 8) & IosColorTokens.chatList_itemBackgroundColor) * 0.587f)) + ((i & IosColorTokens.chatList_itemBackgroundColor) * 0.114f)) / 255.0f;
        if (z && (f > 0.92f || f < 0.06f)) {
            paint2.setStyle(Paint.Style.STROKE);
            paint2.setStrokeWidth(Math.max(1.0f, rectF.width() / 120.0f));
            paint2.setColor(f > 0.5f ? 520093696 : 788529151);
            canvas.drawRoundRect(rectF, fWidth, fWidth, paint2);
            paint2.setStyle(Paint.Style.FILL);
        }
        float fWidth2 = (rectF.width() / 512.0f) * 0.72f * 0.95f;
        Matrix matrix2 = matrix;
        matrix2.reset();
        matrix2.postTranslate(-256.0f, -254.0f);
        matrix2.postScale(fWidth2, fWidth2);
        matrix2.postTranslate(rectF.centerX(), rectF.centerY());
        Path path = tmp;
        path.rewind();
        glyph().transform(matrix2, path);
        paint2.setColor(i2);
        canvas.drawPath(path, paint2);
    }
}
