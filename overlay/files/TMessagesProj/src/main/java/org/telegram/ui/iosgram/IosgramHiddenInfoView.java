package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

/**
 * F2.5: the «Скрытые чаты» tip card of macOS 13.2 beta: title · [+ Добавить чаты] [🔒 Выйти] · four rows with
 * coloured-square icons. #70 J5: shown only while the set is empty; no «Выйти», no «Насколько это безопасно?», no way-in text.
 */
public class IosgramHiddenInfoView extends LinearLayout {

    public static final int IOS_PURPLE = 0xFF5E5CE6, IOS_BLUE = 0xFF0A84FF, IOS_RED = 0xFFFF453A, IOS_ORANGE = 0xFFFF9F0A;

    private final TextView titleView;
    private TextView addButton, leaveButton;

    public IosgramHiddenInfoView(Context context, BaseFragment fragment, Runnable onAdd, Runnable onLeave) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(dp(16), dp(16), dp(16), dp(14));

        titleView = new TextView(context);
        titleView.setTypeface(IosFonts.semibold());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        titleView.setGravity(Gravity.CENTER);
        titleView.setText(IosgramHiddenChatsSetupActivity.title());
        addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        if (onAdd != null || onLeave != null) {
            final LinearLayout buttons = new LinearLayout(context);
            buttons.setOrientation(HORIZONTAL);
            if (onAdd != null) {
                addButton = pill(context, R.drawable.ios_item_list_icons_add, t("Добавить чаты", "Add Chats"));
                addButton.setOnClickListener(v -> onAdd.run());
                buttons.addView(addButton, LayoutHelper.createLinear(0, 36, 1f, 0, 0, onLeave != null ? 5 : 0, 0));
            }
            if (onLeave != null) {
                leaveButton = pill(context, R.drawable.ios_item_list_icons_privacy, t("Выйти", "Leave"));
                leaveButton.setOnClickListener(v -> onLeave.run());
                buttons.addView(leaveButton, LayoutHelper.createLinear(0, 36, 1f, onAdd != null ? 5 : 0, 0, 0, 0));
            }
            addView(buttons, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36, 0, 0, 0, 14));
        }

        addView(new Row(context, R.drawable.ios_item_list_icons_key, 0, IOS_PURPLE,
            t("Открываются только вашей фразой", "Opens only with your phrase"),
            t("Без неё этот набор никто не откроет", "Nobody can open this set without it")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
        addView(new Row(context, R.drawable.ios_item_list_icons_eyeslash, 0, IOS_BLUE,
            t("Скрыты везде", "Hidden everywhere else"),
            t("Список, поиск, счётчик, уведомления", "List, search, badge, notifications")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
        addView(new Row(context, R.drawable.ios_item_list_icons_phone, 135, IOS_RED,
            t("Звонки сбрасываются беззвучно", "Calls are declined silently"),
            t("Если вы не в этом режиме", "Unless you are in this mode")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
        addView(new Row(context, R.drawable.ios_item_list_icons_privacy, 0, IOS_ORANGE,
            t("Закрываются, когда вы отходите", "Closes when you step away"),
            t("«Назад», блокировка экрана, сон или 5 минут бездействия", "«Back», screen lock, sleep or 5 minutes idle")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 0));

        updateColors();
    }

    /** #75 P4: on the hidden screen the header already says «Скрытые чаты» — one title only. */
    public void hideTitle() {
        titleView.setVisibility(GONE);
        setPadding(getPaddingLeft(), dp(18), getPaddingRight(), dp(16));
    }

    public static boolean isDark() {
        return Theme.isCurrentThemeDark();
    }

    /** iOS grouped card colour on a plain list: systemGray6 / secondarySystemBackground. */
    public static int cardColor() {
        return isDark() ? 0xFF1C1C1D : 0xFFF2F2F7;
    }

    private static int pillColor() {
        return isDark() ? 0xFF2C2C2E : 0xFFFFFFFF;
    }

    private TextView pill(Context context, int icon, CharSequence text) {
        final TextView tv = new TextView(context);
        tv.setTypeface(IosFonts.medium());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setText(text);
        tv.setPadding(dp(8), 0, dp(8), 0);
        tv.setCompoundDrawablePadding(dp(4));
        tv.setTag(icon);
        return tv;
    }

    private void stylePill(TextView tv) {
        if (tv == null) {
            return;
        }
        final int accent = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4);
        tv.setTextColor(accent);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setColor(pillColor());
        tv.setBackground(bg);
        final Drawable d = ContextCompat.getDrawable(getContext(), (Integer) tv.getTag());
        if (d != null) {
            final Drawable icon = d.mutate();
            icon.setColorFilter(new PorterDuffColorFilter(accent, PorterDuff.Mode.SRC_IN));
            icon.setBounds(0, 0, dp(20), dp(20));
            tv.setCompoundDrawables(icon, null, null, null);
        }
    }

    public void updateColors() {
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(cardColor());
        setBackground(bg);
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        stylePill(addButton);
        stylePill(leaveButton);
        for (int i = 0; i < getChildCount(); i++) {
            if (getChildAt(i) instanceof Row) {
                ((Row) getChildAt(i)).updateColors();
            }
        }
    }

    public static void showSafetyAlert(BaseFragment fragment, Context context) {
        final AlertDialog.Builder b = new AlertDialog.Builder(context, fragment != null ? fragment.getResourceProvider() : null);
        b.setTitle(t("Насколько это безопасно?", "How safe is this?"));
        b.setMessage(t(
            "Скрытые чаты защищают от посторонних глаз на этом устройстве, но не защищают аккаунт.\n\n"
                + "Фраза нигде не хранится — только её стойкий хэш, а список скрытых чатов зашифрован ключом из фразы. "
                + "Без фразы чаты нельзя открыть и посмотреть, какие именно скрыты.\n\n"
                + "Чаты скрыты только в этом приложении на этом устройстве. В Telegram на других устройствах и в веб-версии они видны как обычно. "
                + "Если кто-то знает код-пароль вашего аккаунта или держит другой вход в аккаунт, скрытые чаты от него не защищены.",
            "Hidden chats protect against prying eyes on this device, not your account.\n\n"
                + "The phrase is never stored — only a strong hash of it, and the list of hidden chats is encrypted with a key derived from the phrase. "
                + "Without the phrase nobody can open the chats or see which ones are hidden.\n\n"
                + "Chats are hidden only in this app on this device. Telegram on your other devices and on the web shows them as usual. "
                + "Anyone with another session of your account can still see them."));
        b.setPositiveButton(t("Понятно", "Got it"), null);
        if (fragment != null) {
            fragment.showDialog(b.create());
        } else {
            b.show();
        }
    }

    /** A coloured 30 dp rounded square with a white iOS glyph (optionally rotated, e.g. phone → phone.down). */
    static class IconSquare extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Drawable glyph;
        private final float rotation;

        IconSquare(Context context, int glyphRes, float rotation, int color) {
            super(context);
            this.rotation = rotation;
            paint.setColor(color);
            final Drawable d = ContextCompat.getDrawable(context, glyphRes);
            glyph = d != null ? d.mutate() : null;
            if (glyph != null) {
                glyph.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            rect.set(0, 0, getWidth(), getHeight());
            canvas.drawRoundRect(rect, dp(7), dp(7), paint);
            if (glyph != null) {
                canvas.save();
                canvas.rotate(rotation, getWidth() / 2f, getHeight() / 2f);
                glyph.setBounds(0, 0, getWidth(), getHeight());
                glyph.draw(canvas);
                canvas.restore();
            }
        }
    }

    private static class Row extends LinearLayout {
        final TextView title, subtitle;

        Row(Context context, int glyph, float rotation, int color, CharSequence titleText, CharSequence subtitleText) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            addView(new IconSquare(context, glyph, rotation, color), LayoutHelper.createLinear(30, 30, 0, 0, 12, 0));
            final LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(VERTICAL);
            title = new TextView(context);
            title.setTypeface(IosFonts.medium());
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            title.setText(titleText);
            subtitle = new TextView(context);
            subtitle.setTypeface(IosFonts.regular());
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            subtitle.setText(subtitleText);
            texts.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            texts.addView(subtitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
            addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        }

        void updateColors() {
            title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            subtitle.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        }
    }
}
