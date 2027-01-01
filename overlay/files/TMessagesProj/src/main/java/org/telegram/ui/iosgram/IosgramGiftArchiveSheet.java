package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.messenger.Utilities;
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
import org.telegram.ui.ios.IosFonts;
import org.telegram.tlgen.*;

/**
 * F1: an archived gift — its sticker on the gift's own colours, the local name, status, symbol, colours, price and
 * dates, and «Попробовать отправить»: the server is asked for the payment form first (nothing is charged); when it
 * agrees, the usual send sheet opens, otherwise its answer is shown as is.
 */
public final class IosgramGiftArchiveSheet {

    private IosgramGiftArchiveSheet() {
    }

    public static void show(Context context, int account, IosgramGiftArchive.Entry entry, long dialogId,
                            Theme.ResourcesProvider rp, Utilities.Callback<TL_stars.StarGift> openSend) {
        if (context == null || entry == null || entry.gift == null) return;
        final TL_stars.StarGift gift = entry.gift;
        final BottomSheet.Builder b = new BottomSheet.Builder(context, false, rp);
        final BottomSheet[] sheet = new BottomSheet[1];

        final LinearLayout ll = new LinearLayout(context);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(dp(16), dp(20), dp(16), dp(8));
        ll.setClipChildren(false);
        ll.setClipToPadding(false);

        // the sticker on a soft disc of the gift's own background colours (when the server gave them)
        final int center, edge;
        if (gift.background != null) {
            center = 0xFF000000 | gift.background.center_color;
            edge = 0xFF000000 | gift.background.edge_color;
        } else {
            center = Theme.multAlpha(IosColorsBridge.accent(), 0.30f);
            edge = Theme.multAlpha(IosColorsBridge.accent(), 0.0f);
        }
        final FrameLayout imageWrap = new FrameLayout(context) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void dispatchDraw(Canvas canvas) {
                final float r = Math.min(getWidth(), getHeight()) / 2f;
                p.setShader(new RadialGradient(getWidth() / 2f, getHeight() / 2f, Math.max(1, r), center, Theme.multAlpha(edge, gift.background != null ? 1f : 0f), Shader.TileMode.CLAMP));
                canvas.drawCircle(getWidth() / 2f, getHeight() / 2f, r, p);
                super.dispatchDraw(canvas);
            }
        };
        imageWrap.setWillNotDraw(false);
        final BackupImageView imageView = new BackupImageView(context);
        StarsIntroActivity.setGiftImage(imageView.getImageReceiver(), gift, 140);
        imageWrap.addView(imageView, LayoutHelper.createFrame(130, 130, Gravity.CENTER));
        ll.addView(imageWrap, LayoutHelper.createLinear(170, 170, Gravity.CENTER, 0, -6, 0, 8));

        final TextView title = new TextView(context);
        title.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
        title.setTypeface(IosFonts.bold());
        title.setGravity(Gravity.CENTER);
        title.setText(IosgramGiftArchive.name(gift));
        ll.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 20, 0, 20, 4));

        final TextView status = new TextView(context);
        status.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        status.setTypeface(IosFonts.semibold());
        status.setGravity(Gravity.CENTER);
        final boolean delisted = !entry.listedNow;
        status.setTextColor(delisted ? Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, rp) : Theme.getColor(Theme.key_text_RedBold, rp));
        status.setText(delisted ? t("Снят с витрины", "No longer in the catalog") : t("Распродан", "Sold out"));
        ll.addView(status, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 20, 0, 20, 4));

        final TableView table = new TableView(context, rp);
        final String emoji = IosgramGiftArchive.emoji(gift);
        if (!emoji.isEmpty()) {
            table.addRow(t("Символ", "Symbol"), emoji);
        }
        if (gift.background != null) {
            final SpannableStringBuilder sb = new SpannableStringBuilder();
            appendSwatch(sb, gift.background.center_color);
            sb.append(" ");
            appendSwatch(sb, gift.background.edge_color);
            sb.append("  ").append(hex(gift.background.center_color)).append(" — ").append(hex(gift.background.edge_color));
            table.addRow(t("Цвета", "Colors"), sb);
        }
        table.addRow(t("Цена", "Price"), StarsIntroActivity.replaceStarsWithPlain("⭐️ " + LocaleController.formatNumber(gift.stars, ','), .8f));
        if (gift.convert_stars > 0) {
            table.addRow(t("Обмен на звёзды", "Convert to Stars"), StarsIntroActivity.replaceStarsWithPlain("⭐️ " + LocaleController.formatNumber(gift.convert_stars, ','), .8f));
        }
        if (gift.limited && gift.availability_total > 0) {
            table.addRow(t("Тираж", "Edition"), LocaleController.formatNumber(gift.availability_total, ' '));
        }
        final int holiday = IosgramGiftArchive.holidayOf(entry);
        if (holiday != IosgramGiftArchive.H_NONE) {
            table.addRow(t("Праздник", "Holiday"), IosgramGiftArchive.holidayEmoji(holiday) + " " + IosgramGiftArchive.holidayName(holiday));
        }
        if (gift.first_sale_date != 0) {
            table.addRowDateTime(t("Первая продажа", "First sale"), gift.first_sale_date);
        }
        if (gift.last_sale_date != 0) {
            table.addRowDateTime(t("Последняя продажа", "Last sale"), gift.last_sale_date);
        }
        if (entry.firstSeen != 0) {
            table.addRowDateTime(t("Замечен в " + IosgramConfig.APP_NAME, "Seen in " + IosgramConfig.APP_NAME), entry.firstSeen);
        }
        if (delisted && entry.delistedAt != 0) {
            table.addRowDateTime(t("Снят (замечено)", "Removed (noticed)"), entry.delistedAt);
        }
        ll.addView(table, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 14, 0, 10));

        final TextView note = new TextView(context);
        note.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        note.setTypeface(IosFonts.regular());
        note.setGravity(Gravity.CENTER);
        note.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, rp));
        note.setText(t("Отправка идёт обычным путём: сначала сервер проверит подарок, звёзды спишутся только после вашего подтверждения.",
            "Sending goes the usual way: the server checks the gift first, and Stars are charged only after you confirm."));
        ll.addView(note, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 0, 8, 12));

        final ButtonWithCounterView button = new ButtonWithCounterView(context, rp);
        button.setText(t("Попробовать отправить", "Try to Send"), false);
        button.setRoundRadius(24); // #75 P8: iOS capsule, not a rounded rectangle
        ll.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));

        final ButtonWithCounterView close = new ButtonWithCounterView(context, false, rp);
        close.setText(t("Закрыть", "Close"), false);
        close.setRoundRadius(24);
        ll.addView(close, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 4, 0, 0));

        b.setCustomView(ll);
        sheet[0] = b.create();
        sheet[0].useBackgroundTopPadding = false;
        close.setOnClickListener(v -> sheet[0].dismiss());
        button.setOnClickListener(v -> {
            if (button.isLoading()) return;
            button.setLoading(true);
            check(account, gift, dialogId, rp, (ok, code) -> {
                button.setLoading(false);
                if (ok) {
                    sheet[0].dismiss();
                    if (openSend != null) openSend.run(gift);
                } else if (!serverExplains(code)) {
                    showServerAnswer(context, code, rp);
                }
            });
        });
        sheet[0].fixNavigationBar();
        final BaseFragment fragment = LaunchActivity.getSafeLastFragment();
        if (!AndroidUtilities.isTablet() && !AndroidUtilities.hasDialogOnTop(fragment)) {
            sheet[0].makeAttached(fragment);
        }
        sheet[0].show();
    }

    /** payments.getPaymentForm for this gift — the server's yes / no, nothing is paid here. */
    private static void check(int account, TL_stars.StarGift gift, long dialogId, Theme.ResourcesProvider rp, Utilities.Callback2<Boolean, String> done) {
        final TLGen_InputInvoice_inputInvoiceStarGift invoice = new TLGen_InputInvoice_inputInvoiceStarGift();
        invoice.peer = MessagesController.getInstance(account).getInputPeer(dialogId);
        invoice.gift_id = gift.id;
        final TLMethod_payments_getPaymentForm req = new TLMethod_payments_getPaymentForm();
        req.invoice = invoice;
        ConnectionsManager.getInstance(account).sendRequest((org.telegram.tgnet.TLMethod<?>) req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (res instanceof TLGen_payments_PaymentForm_paymentFormStarGift) {
                done.run(true, null);
            } else {
                done.run(false, err != null ? err.text : "NO_PAYMENT_FORM");
            }
        }));
    }

    /**
     * #75 P8: errors like API_GIFT_RESTRICTED_UPDATE_APP come with the server's own popup (updateServiceNotification,
     * «Этот подарок временно недоступен…») — then ours is not shown, the user saw one alert, not two.
     */
    private static boolean serverExplains(String code) {
        return code != null && (code.startsWith("API_") || code.contains("UPDATE_APP"));
    }

    private static void showServerAnswer(Context context, String code, Theme.ResourcesProvider rp) {
        final AlertDialog.Builder b = new AlertDialog.Builder(context, rp);
        b.setTitle(t("Не получилось", "Couldn't Send"));
        b.setMessage(IosgramGiftArchive.explainError(code) + "\n\n" + t("Ответ сервера: ", "Server response: ") + code);
        b.setPositiveButton(t("Понятно", "OK"), null);
        b.show();
    }

    private static void appendSwatch(SpannableStringBuilder sb, int rgb) {
        final int start = sb.length();
        sb.append("●");
        sb.setSpan(new ForegroundColorSpan(0xFF000000 | rgb), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private static String hex(int rgb) {
        return String.format("#%06X", rgb & 0xFFFFFF);
    }

    /** IosColors lives in ui.ios — kept behind a tiny bridge so this file reads on its own. */
    private static final class IosColorsBridge {
        static int accent() {
            return org.telegram.ui.ios.IosColors.accent();
        }
    }
}
