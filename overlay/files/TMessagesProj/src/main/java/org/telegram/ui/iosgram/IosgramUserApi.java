package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * Custom API credentials (api_id / api_hash):
 * - Accessible via 7-tap gesture in Settings AND directly from Settings -> Отладка -> Свой API ключ.
 * - Includes "Сбросить" (Reset to Built-In Key) action when a custom key is active (E6 / C3-01).
 */
public final class IosgramUserApi {

    private static final String PREFS = "iosgram_api";
    private static final String KEY_ID = "api_id";
    private static final String KEY_HASH = "api_hash";

    private static int tapCount;
    private static long lastTapAt;
    private static boolean applied;

    private IosgramUserApi() {}

    public static void apply(Context ctx) {
        applyAtStartup(ctx);
    }

    public static void applyAtStartup(Context ctx) {
        if (ctx == null) return;
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int id = p.getInt(KEY_ID, 0);
        String hash = p.getString(KEY_HASH, "");
        if (id <= 0 || hash == null || hash.length() < 16) return;
        if (setStaticField("APP_ID", id) & setStaticField("APP_HASH", hash)) {
            applied = true;
        }
    }

    public static boolean isApplied() {
        return applied;
    }

    public static int savedApiId(Context ctx) {
        if (ctx == null) ctx = ApplicationLoader.applicationContext;
        if (ctx == null) return 0;
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_ID, 0);
    }

    private static boolean setStaticField(String name, Object value) {
        try {
            Field f = BuildVars.class.getDeclaredField(name);
            f.setAccessible(true);
            try {
                Field mod = Field.class.getDeclaredField("accessFlags");
                mod.setAccessible(true);
                mod.setInt(f, f.getModifiers() & ~Modifier.FINAL);
            } catch (Throwable ignore) {}
            if (value instanceof Integer) {
                f.setInt(null, (Integer) value);
            } else {
                f.set(null, value);
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void attachFooterTrigger(View footer, Activity activity) {
        if (footer == null || activity == null) return;
        footer.setOnClickListener(v -> {
            long now = SystemClock.elapsedRealtime();
            if (now - lastTapAt > 900) tapCount = 0;
            lastTapAt = now;
            if (++tapCount >= 7) {
                tapCount = 0;
                showDialog(activity);
            }
        });
    }

    public static void showDialog(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        SharedPreferences p = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int curId = p.getInt(KEY_ID, 0);
        String curHash = p.getString(KEY_HASH, "");

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(20);
        box.setPadding(pad, AndroidUtilities.dp(8), pad, 0);

        TextView note = new TextView(activity);
        note.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        note.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        note.setText(IosgramConfig.t(
                (applied ? "Активен свой ключ (api_id " + curId + "). " : "Используется встроенный ключ iOSgram. ")
                        + "Получите личную пару на my.telegram.org → API development tools. Изменение вступит в силу после перезапуска приложения.",
                (applied ? "Custom key active (api_id " + curId + "). " : "Built-in iOSgram key is active. ")
                        + "Create your own pair at my.telegram.org → API development tools. Takes effect after restarting the app."));
        box.addView(note, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        EditText idField = makeField(activity, "api_id", InputType.TYPE_CLASS_NUMBER);
        if (curId > 0) idField.setText(String.valueOf(curId));
        EditText hashField = makeField(activity, "api_hash (32 hex)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        if (curHash != null && !curHash.isEmpty()) hashField.setText(curHash);
        box.addView(idField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44, 0, 0, 0, 8));
        box.addView(hashField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44));

        AlertDialog.Builder b = new AlertDialog.Builder(activity)
                .setTitle(IosgramConfig.t("Свой API ключ", "Custom API Key"))
                .setView(box)
                .setPositiveButton(LocaleController.getString(R.string.Save), (d, w) -> {
                    String idStr = idField.getText().toString().trim();
                    String hash = hashField.getText().toString().trim();
                    if (idStr.isEmpty() && hash.isEmpty()) {
                        p.edit().clear().commit();
                        Toast.makeText(activity, IosgramConfig.t(
                                "Возвращён встроенный ключ — перезапустите приложение",
                                "Reverted to built-in key — restart the app"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    int id;
                    try {
                        id = Integer.parseInt(idStr);
                    } catch (NumberFormatException e) {
                        id = 0;
                    }
                    if (id <= 0 || !hash.matches("[0-9a-fA-F]{32}")) {
                        Toast.makeText(activity, IosgramConfig.t(
                                "Проверьте формат: числовой api_id и 32 hex-символа api_hash",
                                "Invalid format: numeric api_id and 32-char hex api_hash required"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    p.edit().putInt(KEY_ID, id).putString(KEY_HASH, hash).commit();
                    Toast.makeText(activity, IosgramConfig.t(
                            "Ключ сохранён — перезапустите приложение",
                            "Key saved — restart the app"), Toast.LENGTH_LONG).show();
                })
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null);

        if (curId > 0 || applied) {
            b.setNeutralButton(IosgramConfig.t("Сбросить", "Reset"), (d, w) -> {
                p.edit().clear().commit();
                Toast.makeText(activity, IosgramConfig.t(
                        "Свой ключ удалён — перезапустите приложение",
                        "Custom key cleared — restart the app"), Toast.LENGTH_LONG).show();
            });
        }

        AlertDialog dialog = b.show();
        if (curId > 0 || applied) {
            TextView resetBtn = (TextView) dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            if (resetBtn != null) {
                resetBtn.setTextColor(Theme.getColor(Theme.key_text_RedBold));
            }
        }
    }

    private static EditText makeField(Context ctx, String hint, int inputType) {
        EditText e = new EditText(ctx);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(inputType);
        e.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        e.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        e.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText));
        e.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        int h = AndroidUtilities.dp(12);
        e.setPadding(h, 0, h, 0);
        e.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(10),
                Theme.getColor(Theme.key_windowBackgroundGray)));
        return e;
    }
}
