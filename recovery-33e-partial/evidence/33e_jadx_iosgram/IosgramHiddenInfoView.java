package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R$drawable;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramHiddenInfoView extends LinearLayout {
    public static final int IOS_BLUE = -16087809;
    public static final int IOS_ORANGE = -24822;
    public static final int IOS_PURPLE = -10593050;
    public static final int IOS_RED = -47814;
    private TextView addButton;
    private TextView leaveButton;
    private final TextView titleView;

    static class IconSquare extends View {
        private final Drawable glyph;
        private final Paint paint;
        private final RectF rect;
        private final float rotation;

        IconSquare(Context r3, int r4, float r5, int r6) {
            super(r3);
            Paint r0 = new Paint(1);
            IosFonts.onNewPaint(r0);
            this.paint = r0;
            this.rect = new RectF();
            this.rotation = r5;
            r0.setColor(r6);
            Drawable r7 = ContextCompat.getDrawable(r3, r4);
            if (r7 == null) goto L5;
            Drawable r8 = r7.mutate();
        L6:
            this.glyph = r8;
            if (r8 == null) goto L10;
            r8.setColorFilter(new PorterDuffColorFilter(-1, PorterDuff.Mode.SRC_IN));
            return;
        L10:
            return;
        L5:
            r8 = null;
            goto L6
        }

        @Override // android.view.View
        protected void onDraw(Canvas r5) {
            this.rect.set(0.0f, 0.0f, getWidth(), getHeight());
            r5.drawRoundRect(this.rect, AndroidUtilities.dp(7.0f), AndroidUtilities.dp(7.0f), this.paint);
            if (this.glyph == null) goto L6;
            r5.save();
            r5.rotate(this.rotation, getWidth() / 2.0f, getHeight() / 2.0f);
            this.glyph.setBounds(0, 0, getWidth(), getHeight());
            this.glyph.draw(r5);
            r5.restore();
            return;
        }
    }

    private static class Row extends LinearLayout {
        final TextView subtitle;
        final TextView title;

        Row(Context r9, int r10, float r11, int r12, CharSequence r13, CharSequence r14) {
            super(r9);
            setOrientation(0);
            setGravity(16);
            addView(new IconSquare(r9, r10, r11, r12), LayoutHelper.createLinear(30, 30, 0.0f, 0.0f, 12.0f, 0.0f));
            LinearLayout r15 = new LinearLayout(r9);
            r15.setOrientation(1);
            TextView r16 = new TextView(r9);
            this.title = r16;
            IosFonts.textViewSetTypeface(r16, IosFonts.medium());
            IosFonts.textViewSetTextSize(r16, 1, 15.0f);
            r16.setText(r13);
            TextView r17 = new TextView(r9);
            this.subtitle = r17;
            IosFonts.textViewSetTypeface(r17, IosFonts.regular());
            IosFonts.textViewSetTextSize(r17, 1, 13.0f);
            r17.setText(r14);
            r15.addView(r16, LayoutHelper.createLinear(-1, -2));
            r15.addView(r17, LayoutHelper.createLinear(-1, -2, 0.0f, 1.0f, 0.0f, 0.0f));
            addView(r15, LayoutHelper.createLinear(0, -2, 1.0f));
        }

        void updateColors() {
            this.title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            this.subtitle.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        }
    }

    public IosgramHiddenInfoView(Context r15, BaseFragment r16, final Runnable r17, final Runnable r18) {
        super(r15);
        setOrientation(1);
        setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(14.0f));
        TextView r4 = new TextView(r15);
        this.titleView = r4;
        IosFonts.textViewSetTypeface(r4, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r4, 1, 17.0f);
        r4.setGravity(17);
        r4.setText(IosgramHiddenChatsSetupActivity.title());
        addView(r4, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 12.0f));
        if (r17 != null) goto L5;
        if (r18 != null) goto L5;
    L19:
        addView(new Row(r15, R$drawable.ios_item_list_icons_key, 0.0f, -10593050, IosgramConfig.t("Открываются только вашей фразой", "Opens only with your phrase"), IosgramConfig.t("Без неё этот набор никто не откроет", "Nobody can open this set without it")), LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 10.0f));
        addView(new Row(r15, R$drawable.ios_item_list_icons_eyeslash, 0.0f, -16087809, IosgramConfig.t("Скрыты везде", "Hidden everywhere else"), IosgramConfig.t("Список, поиск, счётчик, уведомления", "List, search, badge, notifications")), LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 10.0f));
        addView(new Row(r15, R$drawable.ios_item_list_icons_phone, 135.0f, -47814, IosgramConfig.t("Звонки сбрасываются беззвучно", "Calls are declined silently"), IosgramConfig.t("Если вы не в этом режиме", "Unless you are in this mode")), LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 10.0f));
        addView(new Row(r15, R$drawable.ios_item_list_icons_privacy, 0.0f, -24822, IosgramConfig.t("Закрываются, когда вы отходите", "Closes when you step away"), IosgramConfig.t("«Назад», блокировка экрана, сон или 5 минут бездействия", "«Back», screen lock, sleep or 5 minutes idle")), LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 0.0f));
        updateColors();
        return;
    L5:
        LinearLayout r3 = new LinearLayout(r15);
        r3.setOrientation(0);
        if (r17 == null) goto L12;
        TextView r6 = pill(r15, R$drawable.ios_item_list_icons_add, IosgramConfig.t("Добавить чаты", "Add Chats"));
        this.addButton = r6;
        r6.setOnClickListener(new IosgramHiddenInfoView$$ExternalSyntheticLambda0(r17));
        TextView r7 = this.addButton;
        if (r18 == null) goto L10;
        int r12 = 5;
    L11:
        r3.addView(r7, LayoutHelper.createLinear(0, 36, 1.0f, 0, 0, r12, 0));
        goto L12
    L10:
        r12 = 0;
    L12:
        if (r18 == null) goto L18;
        TextView r8 = pill(r15, R$drawable.ios_item_list_icons_privacy, IosgramConfig.t("Выйти", "Leave"));
        this.leaveButton = r8;
        r8.setOnClickListener(new IosgramHiddenInfoView$$ExternalSyntheticLambda1(r18));
        TextView r2 = this.leaveButton;
        if (r17 == null) goto L16;
        int r9 = 5;
    L17:
        r3.addView(r2, LayoutHelper.createLinear(0, 36, 1.0f, r9, 0, 0, 0));
        goto L18
    L16:
        r9 = 0;
    L18:
        addView(r3, LayoutHelper.createLinear(-1, 36, 0.0f, 0.0f, 0.0f, 14.0f));
        goto L19
    }

    static /* synthetic */ void lambda$new$0(Runnable r0, View r1) {
        r0.run();
    }

    static /* synthetic */ void lambda$new$1(Runnable r0, View r1) {
        r0.run();
    }

    public void hideTitle() {
        this.titleView.setVisibility(8);
        setPadding(getPaddingLeft(), AndroidUtilities.dp(18.0f), getPaddingRight(), AndroidUtilities.dp(16.0f));
    }

    public static boolean isDark() {
        return Theme.isCurrentThemeDark();
    }

    public static int cardColor() {
        if (isDark() == false) goto L6;
        return -14935011;
    L6:
        return -855305;
    }

    private static int pillColor() {
        if (isDark() == false) goto L6;
        return -13882322;
    L6:
        return -1;
    }

    private TextView pill(Context r2, int r3, CharSequence r4) {
        TextView r1 = new TextView(r2);
        IosFonts.textViewSetTypeface(r1, IosFonts.medium());
        IosFonts.textViewSetTextSize(r1, 1, 15.0f);
        r1.setGravity(17);
        r1.setSingleLine(true);
        r1.setEllipsize(TextUtils.TruncateAt.END);
        r1.setText(r4);
        r1.setPadding(AndroidUtilities.dp(8.0f), 0, AndroidUtilities.dp(8.0f), 0);
        r1.setCompoundDrawablePadding(AndroidUtilities.dp(4.0f));
        r1.setTag(Integer.valueOf(r3));
        return r1;
    }

    private void stylePill(TextView r4) {
        if (r4 == null) goto L7;
        int r0 = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4);
        r4.setTextColor(r0);
        GradientDrawable r1 = new GradientDrawable();
        r1.setCornerRadius(AndroidUtilities.dp(18.0f));
        r1.setColor(pillColor());
        r4.setBackground(r1);
        Drawable r3 = ContextCompat.getDrawable(getContext(), ((Integer) r4.getTag()).intValue());
        if (r3 == null) goto L8;
        Drawable r5 = r3.mutate();
        r5.setColorFilter(new PorterDuffColorFilter(r0, PorterDuff.Mode.SRC_IN));
        r5.setBounds(0, 0, AndroidUtilities.dp(20.0f), AndroidUtilities.dp(20.0f));
        r4.setCompoundDrawables(r5, null, null, null);
        return;
    L8:
        return;
    }

    public void updateColors() {
        GradientDrawable r0 = new GradientDrawable();
        r0.setCornerRadius(AndroidUtilities.dp(22.0f));
        r0.setColor(cardColor());
        setBackground(r0);
        this.titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        stylePill(this.addButton);
        stylePill(this.leaveButton);
        int r1 = 0;
    L4:
        if (r1 >= getChildCount()) goto L9;
        if ((getChildAt(r1) instanceof Row) == false) goto L8;
        ((Row) getChildAt(r1)).updateColors();
    L8:
        r1 = r1 + 1;
        goto L4
    }

    public static void showSafetyAlert(BaseFragment r3, Context r4) {
        if (r3 == null) goto L5;
        Theme.ResourcesProvider r2 = r3.getResourceProvider();
    L6:
        AlertDialog.Builder r0 = new AlertDialog.Builder(r4, r2);
        r0.setTitle(IosgramConfig.t("Насколько это безопасно?", "How safe is this?"));
        r0.setMessage(IosgramConfig.t("Скрытые чаты защищают от посторонних глаз на этом устройстве, но не защищают аккаунт.\n\nФраза нигде не хранится — только её стойкий хэш, а список скрытых чатов зашифрован ключом из фразы. Без фразы чаты нельзя открыть и посмотреть, какие именно скрыты.\n\nЧаты скрыты только в этом приложении на этом устройстве. В Telegram на других устройствах и в веб-версии они видны как обычно. Если кто-то знает код-пароль вашего аккаунта или держит другой вход в аккаунт, скрытые чаты от него не защищены.", "Hidden chats protect against prying eyes on this device, not your account.\n\nThe phrase is never stored — only a strong hash of it, and the list of hidden chats is encrypted with a key derived from the phrase. Without the phrase nobody can open the chats or see which ones are hidden.\n\nChats are hidden only in this app on this device. Telegram on your other devices and on the web shows them as usual. Anyone with another session of your account can still see them."));
        r0.setPositiveButton(IosgramConfig.t("Понятно", "Got it"), null);
        if (r3 == null) goto L10;
        r3.showDialog(r0.create());
        return;
    L10:
        r0.show();
        return;
    L5:
        r2 = null;
        goto L6
    }
}
