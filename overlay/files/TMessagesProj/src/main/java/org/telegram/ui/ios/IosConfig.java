package org.telegram.ui.ios;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

/**
 * User-switchable variants of the iOS port where open sources disagree (see research/design-system/MISMATCHES.md).
 * Stored in their own preferences file so that no upstream preference changes meaning.
 */
public final class IosConfig {

    private IosConfig() {}

    private static final String PREFS = "ios_ui";

    /**
     * Tab bar variant.
     * false (default) = Telegram-iOS 13.2 beta source: [Calls] Chats Settings, no Contacts tab (Settings ▸ Contacts),
     *                   no tab bar search button (no controller sets tabBarSearchState in 13.2);
     * true            = App Store 13.3 screenshots: Contacts Calls Chats Settings + search button.
     */
    public static final String KEY_APPSTORE_TAB_BAR = "appstore_tab_bar";

    public static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static volatile int cachedAppStoreTabBar = -1;
    private static volatile int cachedBoldText = -1;
    private static volatile int cachedLazyCamera = -1;

    public static boolean appStoreTabBar() {
        int v = cachedAppStoreTabBar;
        if (v < 0) {
            v = prefs().getBoolean(KEY_APPSTORE_TAB_BAR, true) ? 1 : 0;
            cachedAppStoreTabBar = v;
        }
        return v == 1;
    }

    public static void setAppStoreTabBar(boolean value) {
        cachedAppStoreTabBar = value ? 1 : 0;
        prefs().edit().putBoolean(KEY_APPSTORE_TAB_BAR, value).apply();
    }

    /**
     * Profile V2 (в 13.3 — за debug-флагом «Profile V2»): шапка профиля без своего цвета заливается цветом аватара,
     * кнопки становятся стеклянными на этом фоне. По решению 10.2 основной профиль — обычный, V2 — за переключателем.
     */
    // 33f: the iOS ProfileScreen port is the main profile now — a new key, so it is on for everyone once
    // (the old «profile_v2» = false of earlier builds is not carried over); the switch in Settings still works
    public static final String KEY_PROFILE_V2 = "profile_v2_33f";

    public static boolean profileV2() {
        return prefs().getBoolean(KEY_PROFILE_V2, true);
    }

    public static void setProfileV2(boolean value) {
        prefs().edit().putBoolean(KEY_PROFILE_V2, value).apply();
    }

    /** Decorative ordinary (non-NFT) floating gifts around the Profile V2 avatar when the peer has zero pinned NFTs. */
    public static final String KEY_PROFILE_V2_DECOR_GIFTS = "profile_v2_decor_gifts";

    public static boolean profileV2DecorativeGifts() {
        return prefs().getBoolean(KEY_PROFILE_V2_DECOR_GIFTS, true);
    }

    public static void setProfileV2DecorativeGifts(boolean value) {
        prefs().edit().putBoolean(KEY_PROFILE_V2_DECOR_GIFTS, value).apply();
    }

    /** Automatic header palette extracted from the avatar photo when no collectible status or profile color is set. */
    public static final String KEY_PROFILE_V2_PHOTO_COLOR = "profile_v2_photo_color";

    public static boolean profileV2PhotoColor() {
        return prefs().getBoolean(KEY_PROFILE_V2_PHOTO_COLOR, true);
    }

    public static void setProfileV2PhotoColor(boolean value) {
        prefs().edit().putBoolean(KEY_PROFILE_V2_PHOTO_COLOR, value).apply();
    }

    /**
     * «Жирный шрифт», как системная настройка iOS «Универсальный доступ ▸ Жирный шрифт» (UIAccessibility.isBoldTextEnabled):
     * все начертания SF на ступень жирнее. Пока пользователь не выбрал сам, следует системному «Жирному шрифту»
     * Android 12+ (Configuration.fontWeightAdjustment). Применяется после перезапуска приложения.
     */
    public static final String KEY_BOLD_TEXT = "bold_text";

    public static boolean boldText() {
        int v = cachedBoldText;
        if (v < 0) {
            final SharedPreferences p = prefs();
            final boolean res = p.contains(KEY_BOLD_TEXT) ? p.getBoolean(KEY_BOLD_TEXT, false) : systemBoldText();
            v = res ? 1 : 0;
            cachedBoldText = v;
        }
        return v == 1;
    }

    public static boolean systemBoldText() {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            try {
                // Resources.getSystem(): контекст приложения/активностей обнуляет fontWeightAdjustment (IosUiScale.override)
                final int adj = android.content.res.Resources.getSystem().getConfiguration().fontWeightAdjustment;
                return adj != android.content.res.Configuration.FONT_WEIGHT_ADJUSTMENT_UNDEFINED && adj >= 100;
            } catch (Throwable ignore) {
            }
        }
        return false;
    }

    public static void setBoldText(boolean value) {
        cachedBoldText = value ? 1 : 0;
        prefs().edit().putBoolean(KEY_BOLD_TEXT, value).commit();
    }

    /**
     * #49: камера во вложениях («Галерея») не запускается при открытии — плитка камеры статична,
     * камера включается только по нажатию на плитку. По умолчанию включено.
     */
    public static final String KEY_LAZY_CAMERA = "lazy_attach_camera";

    public static boolean lazyAttachCamera() {
        int v = cachedLazyCamera;
        if (v < 0) {
            v = prefs().getBoolean(KEY_LAZY_CAMERA, true) ? 1 : 0;
            cachedLazyCamera = v;
        }
        return v == 1;
    }

    public static void setLazyAttachCamera(boolean value) {
        cachedLazyCamera = value ? 1 : 0;
        prefs().edit().putBoolean(KEY_LAZY_CAMERA, value).apply();
    }

    /** Полный перезапуск процесса (шрифт по умолчанию и статические Paint задаются один раз при старте). */
    public static void restartApp(android.app.Activity activity) {
        try {
            final Context ctx = ApplicationLoader.applicationContext;
            final android.content.Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(ctx.getPackageName());
            if (launch == null || launch.getComponent() == null) {
                return;
            }
            final android.content.Intent restart = android.content.Intent.makeRestartActivityTask(launch.getComponent());
            restart.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            if (activity != null) {
                activity.startActivity(restart);
                activity.finishAffinity();
            } else {
                ctx.startActivity(restart);
            }
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> Runtime.getRuntime().exit(0), 150);
        } catch (Throwable e) {
            org.telegram.messenger.FileLog.e(e);
        }
    }
}
