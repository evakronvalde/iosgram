package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.DialogsHintCell;
import org.telegram.ui.ios.IosColors;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * Morning popup summary banner for the chat list (native {@link DialogsHintCell}, matching Telegram's
 * "contact has a birthday today" notice). Appears starting at 08:00 local time:
 * <ul>
 *   <li>Dec 25 – Jan 7: Year in Review (stays available until manually dismissed).</li>
 *   <li>1st of month: Previous month's summary.</li>
 *   <li>Monday: Previous week's summary.</li>
 *   <li>Every other day: Yesterday's daily summary.</li>
 * </ul>
 */
public final class IosgramSummaryBanner {

    private static final String PREF_ENABLED = "summary_morning_banner_enabled";
    private static final String PREF_DISMISS_PREFIX = "summary_banner_dismissed_";

    private static final int KIND_NONE = 0;
    private static final int KIND_DAY = 1;
    private static final int KIND_WEEK = 2;
    private static final int KIND_MONTH = 3;
    private static final int KIND_YEAR = 4;

    private IosgramSummaryBanner() {
    }

    public static boolean isEnabled() {
        return IosgramConfig.prefs().getBoolean(PREF_ENABLED, true);
    }

    public static void setEnabled(boolean enabled) {
        IosgramConfig.prefs().edit().putBoolean(PREF_ENABLED, enabled).apply();
    }

    private static boolean isDismissed(int account, String key) {
        return IosgramConfig.prefs().getBoolean(PREF_DISMISS_PREFIX + account + "_" + key, false);
    }

    private static void markDismissed(int account, String key) {
        IosgramConfig.prefs().edit().putBoolean(PREF_DISMISS_PREFIX + account + "_" + key, true).apply();
    }

    private static final class DueBanner {
        final int kind;
        final String dismissKey;
        final String periodKey;
        final String title;
        final String subtitle;

        DueBanner(int kind, String dismissKey, String periodKey, String title, String subtitle) {
            this.kind = kind;
            this.dismissKey = dismissKey;
            this.periodKey = periodKey;
            this.title = title;
            this.subtitle = subtitle;
        }
    }

    private static DueBanner computeDue(int account) {
        if (!isEnabled()) return null;
        final Calendar now = Calendar.getInstance();
        final int hour = now.get(Calendar.HOUR_OF_DAY);
        final int year = now.get(Calendar.YEAR);
        final int month = now.get(Calendar.MONTH); // 0-based
        final int dom = now.get(Calendar.DAY_OF_MONTH);
        final int dow = now.get(Calendar.DAY_OF_WEEK);

        // 1. Year in Review: Dec 25 – Jan 7 (stays visible until manually dismissed)
        final boolean inYearBannerWindow = (month == Calendar.DECEMBER && dom >= 25)
            || (month == Calendar.JANUARY && dom <= 7);
        if (inYearBannerWindow) {
            final int targetYear = (month == Calendar.JANUARY) ? (year - 1) : year;
            final String yKey = "year_" + targetYear;
            if (!isDismissed(account, yKey) && (hour >= 8 || dom != 25 || month != Calendar.DECEMBER)) {
                return new DueBanner(
                    KIND_YEAR,
                    yKey,
                    String.valueOf(targetYear),
                    IosgramConfig.t("Итоги · " + targetYear, "Year · " + targetYear),
                    IosgramConfig.t("Год в сообщениях", "A year in messages")
                );
            }
        }

        // All periodic morning summaries appear starting from 08:00 local time
        if (hour < 8) return null;

        final SimpleDateFormat dayFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        final SimpleDateFormat monthFmt = new SimpleDateFormat("yyyy-MM", Locale.US);
        final Locale ruLoc = IosgramConfig.isRussian() ? new Locale("ru") : Locale.US;

        // 2. 1st day of month -> previous month summary
        if (dom == 1) {
            final Calendar prevM = (Calendar) now.clone();
            prevM.add(Calendar.MONTH, -1);
            final String mk = monthFmt.format(prevM.getTime());
            final String dKey = "month_" + mk;
            if (!isDismissed(account, dKey)) {
                final String mName = new SimpleDateFormat("LLLL yyyy", ruLoc).format(prevM.getTime());
                return new DueBanner(
                    KIND_MONTH,
                    dKey,
                    mk,
                    IosgramConfig.t("Месяц · " + mName, "Month · " + mName),
                    IosgramConfig.t("Посмотреть цифры", "View stats")
                );
            }
        }

        // 3. Monday -> previous week summary
        if (dow == Calendar.MONDAY) {
            final Calendar prevW = (Calendar) now.clone();
            prevW.add(Calendar.DAY_OF_MONTH, -7);
            final String wk = IosgramWrappedStore.mondayOfKey(dayFmt.format(prevW.getTime()));
            final String dKey = "week_" + wk;
            if (!isDismissed(account, dKey)) {
                final Calendar weekEnd = (Calendar) prevW.clone();
                weekEnd.add(Calendar.DAY_OF_MONTH, 6);
                final SimpleDateFormat weekFmt = new SimpleDateFormat(IosgramConfig.isRussian() ? "d MMM" : "MMM d", ruLoc);
                final String weekLabel = weekFmt.format(prevW.getTime()) + "–" + weekFmt.format(weekEnd.getTime());
                return new DueBanner(
                    KIND_WEEK,
                    dKey,
                    wk,
                    IosgramConfig.t("Неделя · " + weekLabel, "Week · " + weekLabel),
                    IosgramConfig.t("Посмотреть цифры", "View stats")
                );
            }
        }

        // 4. Daily summary -> yesterday
        final Calendar yest = (Calendar) now.clone();
        yest.add(Calendar.DAY_OF_MONTH, -1);
        final String dk = dayFmt.format(yest.getTime());
        final String dKey = "day_" + dk;
        if (!isDismissed(account, dKey)) {
            final String label = new SimpleDateFormat(IosgramConfig.isRussian() ? "d MMM" : "MMM d", ruLoc).format(yest.getTime());
            return new DueBanner(
                KIND_DAY,
                dKey,
                dk,
                IosgramConfig.t("Вчера · " + label, "Yesterday · " + label),
                IosgramConfig.t("Посмотреть цифры", "View stats")
            );
        }
        return null;
    }

    /**
     * Binds the morning summary notice onto Telegram's native {@link DialogsHintCell} if one is due.
     *
     * @return {@code true} if the banner was bound and should be shown.
     */
    public static boolean bindIfDue(BaseFragment fragment, DialogsHintCell cell, int account, Runnable onDismissRefresh) {
        if (fragment == null || cell == null) return false;
        final DueBanner due = computeDue(account);
        if (due == null) return false;

        final Context ctx = cell.getContext();
        try {
            final Drawable badge = buildBadgeDrawable(ctx);
            if (badge != null) {
                cell.imageView.setVisibility(View.VISIBLE);
                cell.imageView.setImageDrawable(badge);
            }
        } catch (Throwable ignore) {}

        cell.setText(due.title, due.subtitle);
        cell.setOnClickListener(v -> {
            final Activity act = fragment.getParentActivity();
            if (act == null) return;
            if (due.kind == KIND_YEAR) {
                new IosgramWrappedSheet(act, account).show();
            } else if (due.kind == KIND_MONTH) {
                IosgramWrappedPeriodSheet.show(act, account, IosgramWrappedPeriodSheet.MODE_MONTH, due.periodKey);
            } else if (due.kind == KIND_WEEK) {
                IosgramWrappedPeriodSheet.show(act, account, IosgramWrappedPeriodSheet.MODE_WEEK, due.periodKey);
            } else if (due.kind == KIND_DAY) {
                IosgramWrappedPeriodSheet.show(act, account, IosgramWrappedPeriodSheet.MODE_DAY, due.periodKey);
            }
        });
        cell.setOnCloseListener(v -> {
            markDismissed(account, due.dismissKey);
            if (onDismissRefresh != null) {
                onDismissRefresh.run();
            }
        });
        return true;
    }

    private static Drawable buildBadgeDrawable(Context ctx) {
        if (ctx == null) return null;
        final GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Theme.multAlpha(IosColors.accent(), 0.18f));
        final Drawable ic = ctx.getResources().getDrawable(R.drawable.ios_item_list_icons_stats);
        if (ic == null) return bg;
        final Drawable mut = ic.mutate();
        mut.setColorFilter(new PorterDuffColorFilter(IosColors.accent(), PorterDuff.Mode.SRC_IN));
        final LayerDrawable ld = new LayerDrawable(new Drawable[]{bg, mut});
        final int pad = AndroidUtilities.dp(7);
        ld.setLayerInset(1, pad, pad, pad, pad);
        return ld;
    }
}
