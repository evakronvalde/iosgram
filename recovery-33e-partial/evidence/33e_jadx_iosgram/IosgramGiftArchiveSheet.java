package org.telegram.ui.iosgram;

import android.content.Context;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC$TL_error;
import org.telegram.tgnet.TLRPC$TL_inputInvoiceStarGift;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.TableView;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Stars.StarsIntroActivity;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramGiftArchiveSheet {

    private static final class IosColorsBridge {
        private IosColorsBridge() {
        }

        static int accent() {
            return IosColors.accent();
        }
    }

    private IosgramGiftArchiveSheet() {
    }

    public static void show(final Context r21, final int r22, IosgramGiftArchive.Entry r23, final long r24, final Theme.ResourcesProvider r26, final Utilities.Callback<TL_stars.StarGift> r27) {
        if (r21 == null) goto L56;
        if (r23 != null) goto L6;
        return;
    L6:
        if (r23.gift == null) goto L58;
        final TL_stars.StarGift r3 = r23.gift;
        BottomSheet.Builder r1 = new BottomSheet.Builder(r21, false, r26);
        final BottomSheet[] r7 = new BottomSheet[1];
        LinearLayout r4 = new LinearLayout(r21);
        r4.setOrientation(1);
        r4.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(20.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(8.0f));
        r4.setClipChildren(false);
        r4.setClipToPadding(false);
        if (r3.background == null) goto L10;
        final int r5 = r3.background.center_color | (-16777216);
        final int r11 = r3.background.edge_color | (-16777216);
    L11:
        FrameLayout r8 = new AnonymousClass1(r21, r5, r11, r3);
        r8.setWillNotDraw(false);
        BackupImageView r6 = new BackupImageView(r21);
        StarsIntroActivity.setGiftImage(r6.getImageReceiver(), r3, 140);
        r8.addView(r6, LayoutHelper.createFrame(130, 130, 17));
        r4.addView(r8, LayoutHelper.createLinear(170, 170, 17, 0, -6, 0, 8));
        TextView r9 = new TextView(r21);
        r9.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, r26));
        IosFonts.textViewSetTextSize(r9, 1, 22.0f);
        IosFonts.textViewSetTypeface(r9, IosFonts.bold());
        r9.setGravity(17);
        r9.setText(IosgramGiftArchive.name(r3));
        r4.addView(r9, LayoutHelper.createLinear(-1, -2, 17, 20, 0, 20, 4));
        TextView r10 = new TextView(r21);
        IosFonts.textViewSetTextSize(r10, 1, 15.0f);
        IosFonts.textViewSetTypeface(r10, IosFonts.semibold());
        r10.setGravity(17);
        boolean r12 = r23.listedNow;
        if (r12 == true) goto L14;
        int r13 = Theme.key_windowBackgroundWhiteGrayText;
    L15:
        r10.setTextColor(Theme.getColor(r13, r26));
        if (r12 == true) goto L18;
        String r14 = "Снят с витрины";
        String r15 = "No longer in the catalog";
    L19:
        r10.setText(IosgramConfig.t(r14, r15));
        r4.addView(r10, LayoutHelper.createLinear(-1, -2, 17, 20, 0, 20, 4));
        View r16 = new TableView(r21, r26);
        String r17 = IosgramGiftArchive.emoji(r3);
        if (r17.isEmpty() == true) goto L23;
        r16.addRow(IosgramConfig.t("Символ", "Symbol"), r17);
    L23:
        if (r3.background == null) goto L25;
        SpannableStringBuilder r18 = new SpannableStringBuilder();
        appendSwatch(r18, r3.background.center_color);
        r18.append(" ");
        appendSwatch(r18, r3.background.edge_color);
        r18.append("  ").append(hex(r3.background.center_color)).append(" / ").append(hex(r3.background.edge_color));
        r16.addRow(IosgramConfig.t("Цвета", "Colors"), r18);
    L25:
        r16.addRow(IosgramConfig.t("Цена", "Price"), StarsIntroActivity.replaceStarsWithPlain("⭐️ " + LocaleController.formatNumber(r3.stars, ','), 0.8f));
        if (r3.convert_stars <= 0) goto L29;
        r16.addRow(IosgramConfig.t("Обмен на звёзды", "Convert to Stars"), StarsIntroActivity.replaceStarsWithPlain("⭐️ " + LocaleController.formatNumber(r3.convert_stars, ','), 0.8f));
    L29:
        if (r3.limited == true) goto L31;
    L33:
        int r19 = IosgramGiftArchive.holidayOf(r23);
        if (r19 == 0) goto L37;
        r16.addRow(IosgramConfig.t("Праздник", "Holiday"), IosgramGiftArchive.holidayEmoji(r19) + " " + IosgramGiftArchive.holidayName(r19));
    L37:
        if (r3.first_sale_date == 0) goto L40;
        r16.addRowDateTime(IosgramConfig.t("Первая продажа", "First sale"), r3.first_sale_date);
    L40:
        if (r3.last_sale_date == 0) goto L43;
        r16.addRowDateTime(IosgramConfig.t("Последняя продажа", "Last sale"), r3.last_sale_date);
    L43:
        if (r23.firstSeen == 0) goto L45;
        r16.addRowDateTime(IosgramConfig.t("Замечен в iOSgram", "Seen in iOSgram"), r23.firstSeen);
    L45:
        if (r12 == false) goto L47;
    L49:
        r4.addView(r16, LayoutHelper.createLinear(-1, -2, 0.0f, 14.0f, 0.0f, 10.0f));
        TextView r0 = new TextView(r21);
        IosFonts.textViewSetTextSize(r0, 1, 13.0f);
        IosFonts.textViewSetTypeface(r0, IosFonts.regular());
        r0.setGravity(17);
        r0.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, r26));
        r0.setText(IosgramConfig.t("Отправка идёт обычным путём: сначала сервер проверит подарок, звёзды спишутся только после вашего подтверждения.", "Sending goes the usual way: the server checks the gift first, and Stars are charged only after you confirm."));
        r4.addView(r0, LayoutHelper.createLinear(-1, -2, 8.0f, 0.0f, 8.0f, 12.0f));
        final ButtonWithCounterView r2 = new ButtonWithCounterView(r21, r26);
        r2.setText(IosgramConfig.t("Попробовать отправить", "Try to Send"), false);
        r2.setRoundRadius(24);
        r4.addView(r2, LayoutHelper.createLinear(-1, 48));
        ButtonWithCounterView r20 = new ButtonWithCounterView(r21, false, r26);
        r20.setText(IosgramConfig.t("Закрыть", "Close"), false);
        r20.setRoundRadius(24);
        r4.addView(r20, LayoutHelper.createLinear(-1, 48, 0.0f, 4.0f, 0.0f, 0.0f));
        r1.setCustomView(r4);
        BottomSheet r25 = r1.create();
        r7[0] = r25;
        r25.useBackgroundTopPadding = false;
        r20.setOnClickListener(new IosgramGiftArchiveSheet$$ExternalSyntheticLambda0(r7));
        r2.setOnClickListener(new IosgramGiftArchiveSheet$$ExternalSyntheticLambda1(r2, r22, r3, r24, r26, r7, r27, r21));
        r7[0].fixNavigationBar();
        BaseFragment r28 = LaunchActivity.getSafeLastFragment();
        if (AndroidUtilities.isTablet() == false) goto L52;
    L54:
        r7[0].show();
        return;
    L52:
        if (AndroidUtilities.hasDialogOnTop(r28) == true) goto L54;
        r7[0].makeAttached(r28);
        goto L54
    L47:
        if (r23.delistedAt == 0) goto L49;
        r16.addRowDateTime(IosgramConfig.t("Снят (замечено)", "Removed (noticed)"), r23.delistedAt);
        goto L49
    L31:
        if (r3.availability_total <= 0) goto L33;
        r16.addRow(IosgramConfig.t("Тираж", "Edition"), LocaleController.formatNumber(r3.availability_total, ' '));
        goto L33
    L18:
        r14 = "Распродан";
        r15 = "Sold out";
        goto L19
    L14:
        r13 = Theme.key_text_RedBold;
        goto L15
    L10:
        r5 = Theme.multAlpha(IosColorsBridge.accent(), 0.3f);
        r11 = Theme.multAlpha(IosColorsBridge.accent(), 0.0f);
        goto L11
    L58:
        return;
    }

    static /* synthetic */ void lambda$show$0(BottomSheet[] r0, View r1) {
        r0[0].dismiss();
    }

    static /* synthetic */ void lambda$show$2(final ButtonWithCounterView r8, int r9, final TL_stars.StarGift r10, long r11, final Theme.ResourcesProvider r13, final BottomSheet[] r14, final Utilities.Callback r15, final Context r16, View r17) {
        if (r8.isLoading() == false) goto L5;
        return;
    L5:
        r8.setLoading(true);
        check(r9, r10, r11, r13, new IosgramGiftArchiveSheet$$ExternalSyntheticLambda3(r8, r14, r15, r10, r16, r13));
    }

    static /* synthetic */ void lambda$show$1(ButtonWithCounterView r1, BottomSheet[] r2, Utilities.Callback r3, TL_stars.StarGift r4, Context r5, Theme.ResourcesProvider r6, Boolean r7, String r8) {
        r1.setLoading(false);
        if (r7.booleanValue() == false) goto L9;
        r2[0].dismiss();
        if (r3 == null) goto L12;
        r3.run(r4);
        return;
    L12:
        return;
    L9:
        if (serverExplains(r8) == true) goto L13;
        showServerAnswer(r5, r8, r6);
        return;
    }

    private static void check(int r1, TL_stars.StarGift r2, long r3, Theme.ResourcesProvider r5, final Utilities.Callback2<Boolean, String> r6) {
        TLRPC$TL_inputInvoiceStarGift r7 = new TLRPC$TL_inputInvoiceStarGift();
        r7.peer = MessagesController.getInstance(r1).getInputPeer(r3);
        r7.gift_id = r2.id;
        TLRPC.TL_payments_getPaymentForm r4 = new TLRPC.TL_payments_getPaymentForm();
        r4.invoice = r7;
        ConnectionsManager.getInstance(r1).sendRequest(r4, new IosgramGiftArchiveSheet$$ExternalSyntheticLambda4(r6));
    }

    static /* synthetic */ void lambda$check$4(final Utilities.Callback2 r1, final TLObject r2, final TLRPC$TL_error r3) {
        AndroidUtilities.runOnUIThread(new IosgramGiftArchiveSheet$$ExternalSyntheticLambda2(r2, r1, r3));
    }

    static /* synthetic */ void lambda$check$3(TLObject r0, Utilities.Callback2 r1, TLRPC$TL_error r2) {
        if ((r0 instanceof TLRPC.TL_payments_paymentFormStarGift) == false) goto L6;
        r1.run(Boolean.TRUE, null);
        return;
    L6:
        Boolean r3 = Boolean.FALSE;
        if (r2 == null) goto L9;
        String r4 = r2.text;
    L10:
        r1.run(r3, r4);
        return;
    L9:
        r4 = "NO_PAYMENT_FORM";
        goto L10
    }

    private static boolean serverExplains(String r1) {
        if (r1 != null) goto L4;
        return false;
    L4:
        if (r1.startsWith("API_") == false) goto L6;
        return true;
    L6:
        if (r1.contains("UPDATE_APP") == false) goto L12;
        return true;
    L12:
        return false;
    }

    private static void showServerAnswer(Context r2, String r3, Theme.ResourcesProvider r4) {
        AlertDialog.Builder r0 = new AlertDialog.Builder(r2, r4);
        r0.setTitle(IosgramConfig.t("Не получилось", "Couldn't Send"));
        r0.setMessage(IosgramGiftArchive.explainError(r3) + "\n\n" + IosgramConfig.t("Ответ сервера: ", "Server response: ") + r3);
        r0.setPositiveButton(IosgramConfig.t("Понятно", "OK"), null);
        r0.show();
    }

    private static void appendSwatch(SpannableStringBuilder r3, int r4) {
        int r0 = r3.length();
        r3.append("●");
        r3.setSpan(new ForegroundColorSpan(r4 | (-16777216)), r0, r3.length(), 33);
    }

    private static String hex(int r2) {
        return String.format("#%06X", new Object[]{Integer.valueOf(r2 & 16777215)});
    }
}
