package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.reflect.Field;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R$string;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramUserApi {
    private static final String KEY_HASH = "api_hash";
    private static final String KEY_ID = "api_id";
    private static final String PREFS = "iosgram_api";
    private static boolean applied;
    private static long lastTapAt;
    private static int tapCount;

    private IosgramUserApi() {
    }

    public static void apply(Context r0) {
        applyAtStartup(r0);
    }

    public static void applyAtStartup(Context r3) {
        if (r3 == null) goto L12;
        SharedPreferences r4 = r3.getSharedPreferences("iosgram_api", 0);
        int r0 = r4.getInt("api_id", 0);
        String r5 = r4.getString("api_hash", "");
        if (r0 <= 0) goto L13;
        if (r5 != null) goto L7;
        return;
    L7:
        if (r5.length() >= 16) goto L9;
        return;
    L9:
        if ((setStaticField("APP_ID", Integer.valueOf(r0)) & setStaticField("APP_HASH", r5)) == false) goto L16;
        applied = true;
        return;
    L16:
        return;
    L13:
        return;
    }

    public static boolean isApplied() {
        return applied;
    }

    public static int savedApiId(Context r2) {
        if (r2 != null) goto L5;
        r2 = ApplicationLoader.applicationContext;
    L5:
        if (r2 != null) goto L8;
        return 0;
    L8:
        return r2.getSharedPreferences("iosgram_api", 0).getInt("api_id", 0);
    }

    private static boolean setStaticField(String r3, Object r4) {
        Field r5 = BuildVars.class.getDeclaredField(r3);     // Catch: Throwable -> L9
        r5.setAccessible(true);     // Catch: Throwable -> L9
        Field r1 = Field.class.getDeclaredField("accessFlags");     // Catch: Throwable -> L11
        r1.setAccessible(true);     // Catch: Throwable -> L11
        r1.setInt(r5, r5.getModifiers() & (-17));     // Catch: Throwable -> L11
    L5:
        if ((r4 instanceof Integer) == false) goto L7;
        r5.setInt(null, ((Integer) r4).intValue());     // Catch: Throwable -> L9
    L8:
        return true;
    L7:
        r5.set(null, r4);     // Catch: Throwable -> L9
    L9:
        return false;
    }

    public static void attachFooterTrigger(View r1, final Activity r2) {
        if (r1 == null) goto L6;
        if (r2 == null) goto L7;
        r1.setOnClickListener(new IosgramUserApi$$ExternalSyntheticLambda0(r2));
        return;
    L7:
        return;
    }

    static /* synthetic */ void lambda$attachFooterTrigger$0(Activity r6, View r7) {
        long r0 = SystemClock.elapsedRealtime();
        if ((r0 - lastTapAt) <= 900) goto L5;
        tapCount = 0;
    L5:
        lastTapAt = r0;
        int r8 = tapCount + 1;
        tapCount = r8;
        if (r8 < 7) goto L9;
        tapCount = 0;
        showDialog(r6);
        return;
    }

    public static void showDialog(final Activity r13) {
        if (r13 != null) goto L4;
        return;
    L4:
        if (r13.isFinishing() == true) goto L35;
        final SharedPreferences r0 = r13.getSharedPreferences("iosgram_api", 0);
        int r3 = r0.getInt("api_id", 0);
        String r4 = r0.getString("api_hash", "");
        LinearLayout r5 = new LinearLayout(r13);
        r5.setOrientation(1);
        int r7 = AndroidUtilities.dp(20.0f);
        r5.setPadding(r7, AndroidUtilities.dp(8.0f), r7, 0);
        TextView r1 = new TextView(r13);
        IosFonts.textViewSetTextSize(r1, 1, 13.0f);
        r1.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        StringBuilder r6 = new StringBuilder();
        if (applied == false) goto L8;
        String r8 = "Активен свой ключ (api_id " + r3 + "). ";
    L9:
        r6.append(r8);
        r6.append("Получите личную пару на my.telegram.org → API development tools. Изменение вступит в силу после перезапуска приложения.");
        String r9 = r6.toString();
        StringBuilder r10 = new StringBuilder();
        if (applied == false) goto L12;
        String r11 = "Custom key active (api_id " + r3 + "). ";
    L13:
        r10.append(r11);
        r10.append("Create your own pair at my.telegram.org → API development tools. Takes effect after restarting the app.");
        r1.setText(IosgramConfig.t(r9, r10.toString()));
        r5.addView(r1, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 12.0f));
        final EditText r2 = makeField(r13, "api_id", 2);
        if (r3 <= 0) goto L16;
        r2.setText(String.valueOf(r3));
    L16:
        final EditText r12 = makeField(r13, "api_hash (32 hex)", 524433);
        if (r4 != null) goto L19;
    L21:
        r5.addView(r2, LayoutHelper.createLinear(-1, 44, 0.0f, 0.0f, 0.0f, 8.0f));
        r5.addView(r12, LayoutHelper.createLinear(-1, 44));
        AlertDialog.Builder r14 = new AlertDialog.Builder(r13).setTitle(IosgramConfig.t("Свой API ключ", "Custom API Key")).setView(r5).setPositiveButton(LocaleController.getString(R$string.Save), new IosgramUserApi$$ExternalSyntheticLambda1(r2, r12, r0, r13)).setNegativeButton(LocaleController.getString(R$string.Cancel), null);
        if (r3 <= 0) goto L24;
    L25:
        r14.setNeutralButton(IosgramConfig.t("Сбросить", "Reset"), new IosgramUserApi$$ExternalSyntheticLambda2(r0, r13));
    L26:
        AlertDialog r15 = r14.show();
        if (r3 <= 0) goto L29;
    L30:
        TextView r16 = (TextView) r15.getButton(-3);
        if (r16 == null) goto L37;
        r16.setTextColor(Theme.getColor(Theme.key_text_RedBold));
        return;
    L37:
        return;
    L29:
        if (applied == true) goto L30;
        return;
    L24:
        if (applied == false) goto L26;
    L19:
        if (r4.isEmpty() == true) goto L21;
        r12.setText(r4);
        goto L21
    L12:
        r11 = "Built-in iOSgram key is active. ";
        goto L13
    L8:
        r8 = "Используется встроенный ключ iOSgram. ";
        goto L9
    }

    static /* synthetic */ void lambda$showDialog$1(EditText r0, EditText r1, SharedPreferences r2, Activity r3, AlertDialog r4, int r5) {
        String r6 = r0.getText().toString().trim();
        String r7 = r1.getText().toString().trim();
        if (r6.isEmpty() == true) goto L5;
    L18:
        int r8 = Integer.parseInt(r6);     // Catch: NumberFormatException -> L10
    L11:
        if (r8 > 0) goto L13;
    L16:
        Toast.makeText(r3, IosgramConfig.t("Проверьте формат: числовой api_id и 32 hex-символа api_hash", "Invalid format: numeric api_id and 32-char hex api_hash required"), 1).show();
        return;
    L13:
        if (r7.matches("[0-9a-fA-F]{32}") == false) goto L16;
        r2.edit().putInt("api_id", r8).putString("api_hash", r7).commit();
        Toast.makeText(r3, IosgramConfig.t("Ключ сохранён — перезапустите приложение", "Key saved — restart the app"), 1).show();
        return;
    L10:
        r8 = 0;
        goto L11
    L5:
        if (r7.isEmpty() == false) goto L18;
        r2.edit().clear().commit();
        Toast.makeText(r3, IosgramConfig.t("Возвращён встроенный ключ — перезапустите приложение", "Reverted to built-in key — restart the app"), 1).show();
    }

    static /* synthetic */ void lambda$showDialog$2(SharedPreferences r0, Activity r1, AlertDialog r2, int r3) {
        r0.edit().clear().commit();
        Toast.makeText(r1, IosgramConfig.t("Свой ключ удалён — перезапустите приложение", "Custom key cleared — restart the app"), 1).show();
    }

    private static EditText makeField(Context r1, String r2, int r3) {
        EditText r0 = new EditText(r1);
        r0.setHint(r2);
        r0.setSingleLine(true);
        r0.setInputType(r3);
        IosFonts.textViewSetTextSize(r0, 1, 15.0f);
        r0.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        r0.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText));
        r0.setGravity(8388627);
        int r4 = AndroidUtilities.dp(12.0f);
        r0.setPadding(r4, 0, r4, 0);
        r0.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(10.0f), Theme.getColor(Theme.key_windowBackgroundGray)));
        return r0;
    }
}
