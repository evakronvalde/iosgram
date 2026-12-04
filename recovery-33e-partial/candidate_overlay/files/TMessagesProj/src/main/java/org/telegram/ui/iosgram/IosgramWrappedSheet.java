package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Stage 33b (#10):
 * «Итоги года» (Telegram Wrapped) — interactive 6-slide Story Wrapped deck + shareable Bento PNG card,
 * computed 100% locally on device from MessagesStorage across all user dialogs.
 */
public class IosgramWrappedSheet extends BottomSheet {

    private static final int SLIDE_COUNT = 6;
    private static final int[][] SLIDE_BG = {
        {0xFF0F2027, 0xFF2C5364}, // 0: Intro / Totals
        {0xFF3A1C71, 0xFFD76D77}, // 1: Top People
        {0xFF134E5E, 0xFF71B280}, // 2: Top Groups & Channels
        {0xFF1A2980, 0xFF26D0CE}, // 3: Rhythm of Day
        {0xFF614385, 0xFF516395}, // 4: Voice, Media & Emoji
        {0xFF141E30, 0xFF243B55}, // 5: Summary Bento Card
    };

    public static final class WrappedData {
        public int year;
        public int totalMessages;
        public int sentByMe;
        public int received;
        public long wordsWritten;
        public int activeDays;
        public int longestStreak;
        public int voiceCount;
        public int roundCount;
        public int voiceRoundMinutes;
        public int photosVideosCount;
        public int stickersCount;
        public int[] byHour = new int[24];
        public int[] byMonth = new int[12];
        public int peakHour = 21;
        public int peakMonth = 0;
        public ArrayList<PeerStat> topPeople = new ArrayList<>();
        public ArrayList<PeerStat> topGroups = new ArrayList<>();
        public ArrayList<Map.Entry<String, Integer>> topEmoji = new ArrayList<>();
    }

    public static final class PeerStat {
        public final long dialogId;
        public final String title;
        public int count;

        PeerStat(long dialogId, String title, int count) {
            this.dialogId = dialogId;
            this.title = title;
            this.count = count;
        }
    }

    private final int account;
    private int targetYear;
    private WrappedData data;
    private int currentSlide = 0;

    private FrameLayout stageRoot;
    private LinearLayout progressRow;
    private FrameLayout slideHost;

    /** Year-end Wrapped is shown only during New Year season (Dec 25 – Jan 10). */
    public static boolean isWrappedSeason() {
        final Calendar cal = Calendar.getInstance();
        final int m = cal.get(Calendar.MONTH);
        final int d = cal.get(Calendar.DAY_OF_MONTH);
        return m == Calendar.DECEMBER && d >= 25 || m == Calendar.JANUARY && d <= 10;
    }

    public IosgramWrappedSheet(Context context, int account) {
        super(context, false);
        this.account = account;
        final Calendar cal = Calendar.getInstance();
        final int year = cal.get(Calendar.YEAR);
        this.targetYear = cal.get(Calendar.MONTH) == Calendar.JANUARY ? year - 1 : year; // in January: the year that just ended
        setApplyTopPadding(false);
        setApplyBottomPadding(false);
        fixNavigationBar(0xFF141E30);

        stageRoot = new FrameLayout(context) {
            final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            final RectF r = new RectF();
            float downX, downY;

            @Override
            protected void dispatchDraw(Canvas canvas) {
                final int[] cols = slideColors(currentSlide);
                r.set(0, 0, getWidth(), getHeight());
                bgPaint.setShader(new LinearGradient(0, 0, getWidth(), getHeight(), cols[0], cols[1], Shader.TileMode.CLAMP));
                canvas.drawRoundRect(r, dp(24), dp(24), bgPaint);
                bgPaint.setShader(null);
                super.dispatchDraw(canvas);
            }

            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    downX = ev.getX();
                    downY = ev.getY();
                }
                return super.onInterceptTouchEvent(ev);
            }

            @Override
            public boolean onTouchEvent(MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                    final float dx = ev.getX() - downX;
                    final float dy = ev.getY() - downY;
                    if (Math.abs(dx) > dp(42) && Math.abs(dx) > Math.abs(dy)) {
                        stepSlide(dx < 0 ? 1 : -1);
                        return true;
                    } else if (Math.abs(dx) < dp(12) && Math.abs(dy) < dp(12) && ev.getY() > dp(72) && ev.getY() < getHeight() - dp(96)) {
                        stepSlide(ev.getX() < getWidth() * 0.34f ? -1 : 1);
                        return true;
                    }
                }
                return true;
            }
        };
        stageRoot.setMinimumHeight(dp(560));

        // Top Story progress bars + year switcher + close button
        final LinearLayout topChrome = new LinearLayout(context);
        topChrome.setOrientation(LinearLayout.VERTICAL);
        topChrome.setPadding(dp(14), dp(14), dp(14), dp(6));

        progressRow = new LinearLayout(context);
        progressRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < SLIDE_COUNT; i++) {
            final View seg = new View(context);
            final GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(2));
            g.setColor(0x55FFFFFF);
            seg.setBackground(g);
            progressRow.addView(seg, LayoutHelper.createLinear(0, 3, 1f, i == 0 ? 0 : 4, 0, 0, 0));
        }
        topChrome.addView(progressRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        final LinearLayout headerLine = new LinearLayout(context);
        headerLine.setOrientation(LinearLayout.HORIZONTAL);
        headerLine.setGravity(Gravity.CENTER_VERTICAL);

        final TextView badge = new TextView(context);
        badge.setTypeface(IosFonts.bold());
        badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        badge.setTextColor(Color.WHITE);
        badge.setPadding(dp(10), dp(4), dp(10), dp(4));
        final GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(12));
        badgeBg.setColor(0x33FFFFFF);
        badge.setBackground(badgeBg);
        updateYearBadge(badge);
        badge.setOnClickListener(v -> {
            final int curYear = Calendar.getInstance().get(Calendar.YEAR);
            if (targetYear == curYear) targetYear = curYear - 1;
            else if (targetYear == curYear - 1) targetYear = 0; // All time
            else targetYear = curYear;
            updateYearBadge(badge);
            loadWrappedAsync();
        });
        headerLine.addView(badge, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        final View spacer = new View(context);
        headerLine.addView(spacer, LayoutHelper.createLinear(0, 1, 1f));

        final TextView closeBtn = new TextView(context);
        closeBtn.setTypeface(IosFonts.bold());
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        closeBtn.setTextColor(Color.WHITE);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setText("✕");
        final GradientDrawable cBg = new GradientDrawable();
        cBg.setShape(GradientDrawable.OVAL);
        cBg.setColor(0x33FFFFFF);
        closeBtn.setBackground(cBg);
        closeBtn.setOnClickListener(v -> dismiss());
        headerLine.addView(closeBtn, LayoutHelper.createLinear(30, 30));

        topChrome.addView(headerLine, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        slideHost = new FrameLayout(context);
        stageRoot.addView(slideHost, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 560, Gravity.TOP, 0, 56, 0, 0));
        stageRoot.addView(topChrome, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));

        setCustomView(stageRoot);
        showLoadingSlide();
        loadWrappedAsync();
    }

    private static int[] slideColors(int idx) {
        switch (idx) {
            case 0: return new int[]{0xFF0F2027, 0xFF2C5364};
            case 1: return new int[]{0xFF3A1C71, 0xFFD76D77};
            case 2: return new int[]{0xFF134E5E, 0xFF71B280};
            case 3: return new int[]{0xFF1A2980, 0xFF26D0CE};
            case 4: return new int[]{0xFF614385, 0xFF516395};
            default: return new int[]{0xFF141E30, 0xFF243B55};
        }
    }

    private void updateYearBadge(TextView badge) {
        badge.setText("✨ " + (targetYear > 0
            ? (t("Итоги ", "Wrapped ") + targetYear + " ▾")
            : t("За всё время ▾", "All Time ▾")));
    }

    private void stepSlide(int delta) {
        if (data == null) return;
        final int next = Math.max(0, Math.min(SLIDE_COUNT - 1, currentSlide + delta));
        if (next == currentSlide) return;
        try { stageRoot.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); } catch (Throwable ignore) {}
        currentSlide = next;
        renderCurrentSlide();
    }

    private void showLoadingSlide() {
        slideHost.removeAllViews();
        final TextView tv = new TextView(getContext());
        tv.setTypeface(IosFonts.semibold());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        tv.setTextColor(Color.WHITE);
        tv.setGravity(Gravity.CENTER);
        tv.setText(t("Собираем ваши итоги года…", "Crunching your Year in Telegram…"));
        slideHost.addView(tv, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER, 24, 0, 24, 0));
    }

    private void loadWrappedAsync() {
        final int reqYear = targetYear;
        MessagesStorage.getInstance(account).getStorageQueue().postRunnable(() -> {
            final WrappedData wd = computeWrapped(account, reqYear);
            AndroidUtilities.runOnUIThread(() -> {
                data = wd;
                currentSlide = 0;
                renderCurrentSlide();
            });
        });
    }

    private void renderCurrentSlide() {
        for (int i = 0; i < progressRow.getChildCount(); i++) {
            final GradientDrawable g = (GradientDrawable) progressRow.getChildAt(i).getBackground();
            g.setColor(i <= currentSlide ? Color.WHITE : 0x55FFFFFF);
        }
        stageRoot.invalidate();
        slideHost.removeAllViews();
        if (data == null) return;

        final Context ctx = getContext();
        final LinearLayout page = new LinearLayout(ctx);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(22), dp(18), dp(22), dp(22));

        switch (currentSlide) {
            case 0: buildSlideTotals(ctx, page); break;
            case 1: buildSlidePeers(ctx, page, true); break;
            case 2: buildSlidePeers(ctx, page, false); break;
            case 3: buildSlideRhythm(ctx, page); break;
            case 4: buildSlideMediaEmoji(ctx, page); break;
            default: buildSlideSummaryCard(ctx, page); break;
        }

        page.setAlpha(0f);
        page.setTranslationY(dp(10));
        slideHost.addView(page, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        page.animate().alpha(1f).translationY(0f).setDuration(200).start();
    }

    private void buildSlideTotals(Context ctx, LinearLayout page) {
        page.setGravity(Gravity.CENTER);
        addKicker(ctx, page, data.year > 0 ? (t("ВАШ ", "YOUR ") + data.year + t(" ГОД", " YEAR")) : t("ЗА ВСЁ ВРЕМЯ", "ALL TIME"));
        final TextView big = new TextView(ctx);
        big.setTypeface(IosFonts.bold());
        big.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 52);
        big.setTextColor(Color.WHITE);
        big.setGravity(Gravity.CENTER);
        big.setText(fmt(data.totalMessages));
        page.addView(big, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 2));

        addSub(ctx, page, t("сообщений в ваших чатах", "messages across your chats"));

        final LinearLayout grid = new LinearLayout(ctx);
        grid.setOrientation(LinearLayout.HORIZONTAL);
        grid.addView(glassStatPill(ctx, fmt(data.sentByMe), t("отправлено вами", "sent by you")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 5, 0));
        grid.addView(glassStatPill(ctx, fmt(data.wordsWritten), t("слов написано", "words written")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 5, 0, 0, 0));
        page.addView(grid, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 22, 0, 10));

        final LinearLayout grid2 = new LinearLayout(ctx);
        grid2.setOrientation(LinearLayout.HORIZONTAL);
        grid2.addView(glassStatPill(ctx, fmt(data.activeDays), t("активных дней", "active days")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 5, 0));
        grid2.addView(glassStatPill(ctx, data.longestStreak + t(" дн.", " d"), t("лучшая серия подряд", "longest streak")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 5, 0, 0, 0));
        page.addView(grid2, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        addHintFooter(ctx, page, t("Нажмите справа, чтобы продолжить →", "Tap right to continue →"));
    }

    private void buildSlidePeers(Context ctx, LinearLayout page, boolean privatePeers) {
        addKicker(ctx, page, privatePeers ? t("ГЛАВНЫЕ СОБЕСЕДНИКИ", "TOP PEOPLE") : t("ГЛАВНЫЕ ГРУППЫ И КАНАЛЫ", "TOP GROUPS & CHANNELS"));
        final ArrayList<PeerStat> list = privatePeers ? data.topPeople : data.topGroups;
        final TextView headline = new TextView(ctx);
        headline.setTypeface(IosFonts.bold());
        headline.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24);
        headline.setTextColor(Color.WHITE);
        headline.setGravity(Gravity.CENTER);
        headline.setText(list.isEmpty()
            ? t("Пока недостаточно сообщений", "Not enough messages yet")
            : (privatePeers ? t("С кем вы были ближе всего", "Who you talked with most") : t("Где кипела жизнь", "Where you spent the most time")));
        page.addView(headline, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 18));

        final int maxCount = list.isEmpty() ? 1 : Math.max(1, list.get(0).count);
        for (int i = 0; i < Math.min(5, list.size()); i++) {
            final PeerStat ps = list.get(i);
            final LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(11), dp(14), dp(11));
            final GradientDrawable rBg = new GradientDrawable();
            rBg.setCornerRadius(dp(16));
            rBg.setColor(i == 0 ? 0x38FFFFFF : 0x22FFFFFF);
            row.setBackground(rBg);

            final TextView rank = new TextView(ctx);
            rank.setTypeface(IosFonts.bold());
            rank.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            rank.setTextColor(Color.WHITE);
            rank.setText("#" + (i + 1));
            row.addView(rank, LayoutHelper.createLinear(34, LayoutHelper.WRAP_CONTENT));

            final LinearLayout mid = new LinearLayout(ctx);
            mid.setOrientation(LinearLayout.VERTICAL);
            final TextView name = new TextView(ctx);
            name.setTypeface(IosFonts.semibold());
            name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
            name.setTextColor(Color.WHITE);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setText(ps.title);
            mid.addView(name);

            final View bar = new View(ctx);
            final GradientDrawable bBg = new GradientDrawable();
            bBg.setCornerRadius(dp(3));
            bBg.setColor(0xBBFFFFFF);
            bar.setBackground(bBg);
            final int pctW = Math.max(24, Math.round(160f * ps.count / maxCount));
            mid.addView(bar, LayoutHelper.createLinear(pctW, 4, 0, 4, 0, 0));

            row.addView(mid, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

            final TextView cnt = new TextView(ctx);
            cnt.setTypeface(IosFonts.bold());
            cnt.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            cnt.setTextColor(Color.WHITE);
            cnt.setText(fmt(ps.count));
            row.addView(cnt, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 8, 0, 0, 0));

            page.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        }
    }

    private void buildSlideRhythm(Context ctx, LinearLayout page) {
        page.setGravity(Gravity.CENTER);
        addKicker(ctx, page, t("ВАШ РИТМ ДНЯ", "YOUR DAILY RHYTHM"));
        final String persona;
        if (data.peakHour >= 23 || data.peakHour <= 4) persona = t("🦉 Ночная сова", "🦉 Night Owl");
        else if (data.peakHour <= 10) persona = t("🌅 Ранний жаворонок", "🌅 Early Bird");
        else if (data.peakHour <= 17) persona = t("⚡ На пике днём", "⚡ Daytime Dynamo");
        else persona = t("🌆 Вечерний вайб", "🌆 Evening Vibe");

        final TextView title = new TextView(ctx);
        title.setTypeface(IosFonts.bold());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 30);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        title.setText(persona);
        page.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 4));

        addSub(ctx, page, t("Пик активности — в ", "Peak hour — ") + String.format(Locale.US, "%02d:00", data.peakHour));

        // 24-hour bar chart
        final View chart = new View(ctx) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            final RectF r = new RectF();
            @Override
            protected void onDraw(Canvas c) {
                int max = 1;
                for (int v : data.byHour) if (v > max) max = v;
                final float gap = dp(3);
                final float barW = (getWidth() - gap * 23f) / 24f;
                final float h = getHeight() - dp(18);
                for (int i = 0; i < 24; i++) {
                    final float bh = Math.max(dp(4), h * (data.byHour[i] / (float) max));
                    final float left = i * (barW + gap);
                    r.set(left, h - bh, left + barW, h);
                    p.setColor(i == data.peakHour ? Color.WHITE : 0x66FFFFFF);
                    c.drawRoundRect(r, dp(3), dp(3), p);
                }
            }
        };
        page.addView(chart, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 130, 0, 24, 0, 12));

        final String[] ruMonths = {"Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"};
        final String[] enMonths = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
        final String mName = (IosgramConfig.isRussian() ? ruMonths : enMonths)[Math.max(0, Math.min(11, data.peakMonth))];
        page.addView(glassStatPill(ctx, mName, t("самый общительный месяц", "most active month")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
    }

    private void buildSlideMediaEmoji(Context ctx, LinearLayout page) {
        page.setGravity(Gravity.CENTER);
        addKicker(ctx, page, t("ГОЛОС И ЭМОЦИИ", "VOICE & EMOTIONS"));

        final LinearLayout r1 = new LinearLayout(ctx);
        r1.addView(glassStatPill(ctx, fmt(data.voiceCount + data.roundCount), t("ГС и кружков", "voice & video notes")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 5, 0));
        r1.addView(glassStatPill(ctx, data.voiceRoundMinutes + t(" мин", " min"), t("общей длительности", "total duration")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 5, 0, 0, 0));
        page.addView(r1, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 14, 0, 10));

        final LinearLayout r2 = new LinearLayout(ctx);
        r2.addView(glassStatPill(ctx, fmt(data.photosVideosCount), t("фото и видео", "photos & videos")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 5, 0));
        r2.addView(glassStatPill(ctx, fmt(data.stickersCount), t("стикеров", "stickers")), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 5, 0, 0, 0));
        page.addView(r2, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

        if (!data.topEmoji.isEmpty()) {
            addSub(ctx, page, t("Любимые эмодзи года", "Your top emojis"));
            final StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(6, data.topEmoji.size()); i++) {
                if (i > 0) sb.append("   ");
                sb.append(data.topEmoji.get(i).getKey());
            }
            final TextView em = new TextView(ctx);
            em.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 32);
            em.setGravity(Gravity.CENTER);
            em.setText(Emoji.replaceEmoji(sb.toString(), em.getPaint().getFontMetricsInt(), false));
            page.addView(em, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
        }
    }

    private void buildSlideSummaryCard(Context ctx, LinearLayout page) {
        final View card = buildShareableBentoPoster(ctx);
        page.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 14));

        final LinearLayout btns = new LinearLayout(ctx);
        btns.setOrientation(LinearLayout.HORIZONTAL);

        final TextView save = makeActionPill(ctx, t("Сохранить PNG", "Save PNG"), false);
        save.setOnClickListener(v -> exportWrappedCard(false));
        btns.addView(save, LayoutHelper.createLinear(0, 46, 1f, 0, 0, 6, 0));

        final TextView share = makeActionPill(ctx, t("Поделиться ✨", "Share ✨"), true);
        share.setOnClickListener(v -> exportWrappedCard(true));
        btns.addView(share, LayoutHelper.createLinear(0, 46, 1f, 6, 0, 0, 0));

        page.addView(btns, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private View buildShareableBentoPoster(Context ctx) {
        final LinearLayout box = new LinearLayout(ctx) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            final RectF r = new RectF();
            @Override
            protected void dispatchDraw(Canvas c) {
                r.set(0, 0, getWidth(), getHeight());
                p.setShader(new LinearGradient(0, 0, getWidth(), getHeight(), 0xFF1F1C2C, 0xFF3A1C71, Shader.TileMode.CLAMP));
                c.drawRoundRect(r, dp(22), dp(22), p);
                p.setShader(null);
                super.dispatchDraw(c);
            }
        };
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(18), dp(18), dp(16));

        final TextView hdr = new TextView(ctx);
        hdr.setTypeface(IosFonts.bold());
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        hdr.setTextColor(0xCCFFFFFF);
        hdr.setText("✨ " + IosgramConfig.APP_NAME.toUpperCase(Locale.ROOT) + " · " + (data.year > 0 ? data.year : t("ИТОГИ", "WRAPPED")));
        box.addView(hdr);

        final TextView totalTv = new TextView(ctx);
        totalTv.setTypeface(IosFonts.bold());
        totalTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 34);
        totalTv.setTextColor(Color.WHITE);
        totalTv.setText(fmt(data.totalMessages) + t(" сообщений", " messages"));
        box.addView(totalTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 12));

        // 2-column Bento summary inside the poster
        final LinearLayout cols = new LinearLayout(ctx);
        cols.setOrientation(LinearLayout.HORIZONTAL);

        final LinearLayout left = new LinearLayout(ctx);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(glassStatPill(ctx, fmt(data.wordsWritten), t("слов от вас", "words written")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        left.addView(glassStatPill(ctx, data.activeDays + t(" дн.", " d"), t("активных дней", "active days")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        cols.addView(left, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 5, 0));

        final LinearLayout right = new LinearLayout(ctx);
        right.setOrientation(LinearLayout.VERTICAL);
        final String topPerson = data.topPeople.isEmpty() ? "—" : data.topPeople.get(0).title;
        right.addView(glassStatPill(ctx, topPerson, t("главный чат", "top chat")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
        right.addView(glassStatPill(ctx, String.format(Locale.US, "%02d:00", data.peakHour), t("любимый час", "peak hour")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        cols.addView(right, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 5, 0, 0, 0));

        box.addView(cols, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return box;
    }

    private void exportWrappedCard(boolean share) {
        Bitmap bmp = null;
        try {
            final View poster = buildShareableBentoPoster(getContext());
            final int w = dp(380);
            poster.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            poster.layout(0, 0, poster.getMeasuredWidth(), poster.getMeasuredHeight());
            final float scale = 1200f / w;
            bmp = Bitmap.createBitmap(1200, Math.max(1, Math.round(poster.getMeasuredHeight() * scale)), Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(bmp);
            c.scale(scale, scale);
            poster.draw(c);

            final File f = new File(AndroidUtilities.getCacheDir(), "iosgram_wrapped_" + System.currentTimeMillis() + ".png");
            try (FileOutputStream out = new FileOutputStream(f)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
            if (share) {
                final Uri uri = FileProvider.getUriForFile(getContext(), ApplicationLoader.getApplicationId() + ".provider", f);
                final Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType("image/png");
                intent.putExtra(Intent.EXTRA_STREAM, uri);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (getContext() instanceof Activity) {
                    getContext().startActivity(Intent.createChooser(intent, t("Поделиться итогами года", "Share Wrapped")));
                }
            } else {
                MediaController.saveFile(f.getAbsolutePath(), getContext(), 0, null, "image/png", null);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (bmp != null) bmp.recycle();
        }
    }

    private TextView makeActionPill(Context ctx, String label, boolean solidWhite) {
        final TextView tv = new TextView(ctx);
        tv.setGravity(Gravity.CENTER);
        tv.setTypeface(IosFonts.semibold());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        final GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setColor(solidWhite ? Color.WHITE : 0x33FFFFFF);
        tv.setBackground(g);
        tv.setTextColor(solidWhite ? 0xFF1C1C1E : Color.WHITE);
        tv.setText(label);
        return tv;
    }

    private View glassStatPill(Context ctx, String value, String caption) {
        final LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(12), dp(14), dp(12));
        final GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(16));
        g.setColor(0x28FFFFFF);
        box.setBackground(g);

        final TextView v = new TextView(ctx);
        v.setTypeface(IosFonts.bold());
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        v.setTextColor(Color.WHITE);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setText(value);
        box.addView(v);

        final TextView c = new TextView(ctx);
        c.setTypeface(IosFonts.regular());
        c.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        c.setTextColor(0xCCFFFFFF);
        c.setSingleLine(true);
        c.setEllipsize(TextUtils.TruncateAt.END);
        c.setText(caption);
        box.addView(c);
        return box;
    }

    private void addKicker(Context ctx, LinearLayout page, String text) {
        final TextView tv = new TextView(ctx);
        tv.setTypeface(IosFonts.bold());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        tv.setTextColor(0xBBFFFFFF);
        tv.setGravity(Gravity.CENTER);
        tv.setText(text);
        page.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private void addSub(Context ctx, LinearLayout page, String text) {
        final TextView tv = new TextView(ctx);
        tv.setTypeface(IosFonts.regular());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
        tv.setTextColor(0xDDFFFFFF);
        tv.setGravity(Gravity.CENTER);
        tv.setText(text);
        page.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private void addHintFooter(Context ctx, LinearLayout page, String text) {
        final TextView tv = new TextView(ctx);
        tv.setTypeface(IosFonts.regular());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        tv.setTextColor(0x99FFFFFF);
        tv.setGravity(Gravity.CENTER);
        tv.setText(text);
        page.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 22, 0, 0));
    }

    private static String fmt(long n) {
        return String.format(Locale.US, "%,d", n).replace(',', ' ');
    }

    private static WrappedData computeWrapped(int account, int year) {
        final WrappedData d = new WrappedData();
        d.year = year;
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        int startTs = 0;
        int endTs = Integer.MAX_VALUE;
        if (year > 0) {
            final Calendar cal = Calendar.getInstance();
            cal.set(year, Calendar.JANUARY, 1, 0, 0, 0);
            startTs = (int) (cal.getTimeInMillis() / 1000L);
            cal.set(year + 1, Calendar.JANUARY, 1, 0, 0, 0);
            endTs = (int) (cal.getTimeInMillis() / 1000L);
        }

        final HashMap<Long, Integer> peerCounts = new HashMap<>();
        final HashMap<String, Integer> emojiCounts = new HashMap<>();
        final BitSet dayBits = new BitSet();
        final Calendar cal = Calendar.getInstance();
        int totalVoiceSec = 0;

        SQLiteCursor cursor = null;
        try {
            cursor = MessagesStorage.getInstance(account).getDatabase().queryFinalized(
                "SELECT uid, out, date, data FROM messages_v2 WHERE date >= ? AND date < ? ORDER BY date DESC LIMIT 45000",
                startTs, endTs
            );
            while (cursor.next()) {
                final long uid = cursor.longValue(0);
                final boolean out = cursor.intValue(1) == 1;
                final int date = cursor.intValue(2);
                if (uid == selfId || uid == 777000L) continue;

                d.totalMessages++;
                if (out) d.sentByMe++;
                else d.received++;
                peerCounts.put(uid, peerCounts.getOrDefault(uid, 0) + 1);

                cal.setTimeInMillis((long) date * 1000L);
                d.byHour[cal.get(Calendar.HOUR_OF_DAY)]++;
                d.byMonth[cal.get(Calendar.MONTH)]++;
                final int dayKey = (int) (date / 86400L);
                if (dayKey > 0) dayBits.set(dayKey);

                final NativeByteBuffer buf = cursor.byteBufferValue(3);
                if (buf != null) {
                    try {
                        final TLRPC.Message msg = TLRPC.Message.TLdeserialize(buf, buf.readInt32(false), false);
                        if (msg != null) {
                            if (out && !TextUtils.isEmpty(msg.message)) {
                                final String txt = msg.message.trim();
                                if (!txt.isEmpty()) {
                                    d.wordsWritten += txt.split("\\s+").length;
                                }
                                collectEmojis(txt, emojiCounts);
                            }
                            if (MessageObject.isVoiceMessage(msg)) {
                                d.voiceCount++;
                                totalVoiceSec += (int) MessageObject.getDocumentDuration(MessageObject.getDocument(msg));
                            } else if (MessageObject.isRoundVideoMessage(msg)) {
                                d.roundCount++;
                                totalVoiceSec += (int) MessageObject.getDocumentDuration(MessageObject.getDocument(msg));
                            } else if (MessageObject.isStickerMessage(msg) || MessageObject.isAnimatedStickerMessage(msg)) {
                                d.stickersCount++;
                            } else if (msg.media instanceof TLRPC.TL_messageMediaPhoto || MessageObject.isVideoMessage(msg)) {
                                d.photosVideosCount++;
                            }
                        }
                    } catch (Throwable ignore) {
                    } finally {
                        buf.reuse();
                    }
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (cursor != null) cursor.dispose();
        }

        d.voiceRoundMinutes = Math.max(0, Math.round(totalVoiceSec / 60f));
        d.activeDays = dayBits.cardinality();
        int curStreak = 0, bestStreak = 0, prevDay = -2;
        for (int bit = dayBits.nextSetBit(0); bit >= 0; bit = dayBits.nextSetBit(bit + 1)) {
            if (bit == prevDay + 1) curStreak++;
            else curStreak = 1;
            if (curStreak > bestStreak) bestStreak = curStreak;
            prevDay = bit;
        }
        d.longestStreak = bestStreak;

        int bestH = 0;
        for (int h = 0; h < 24; h++) if (d.byHour[h] > d.byHour[bestH]) bestH = h;
        d.peakHour = bestH;

        int bestM = 0;
        for (int m = 0; m < 12; m++) if (d.byMonth[m] > d.byMonth[bestM]) bestM = m;
        d.peakMonth = bestM;

        for (Map.Entry<Long, Integer> e : peerCounts.entrySet()) {
            final long did = e.getKey();
            final int cnt = e.getValue();
            if (DialogObject.isUserDialog(did)) {
                final TLRPC.User u = MessagesController.getInstance(account).getUser(did);
                if (u != null && !u.bot) {
                    d.topPeople.add(new PeerStat(did, UserObject.getUserName(u), cnt));
                }
            } else if (DialogObject.isChatDialog(did)) {
                final TLRPC.Chat c = MessagesController.getInstance(account).getChat(-did);
                if (c != null && !TextUtils.isEmpty(c.title)) {
                    d.topGroups.add(new PeerStat(did, c.title, cnt));
                }
            }
        }
        Collections.sort(d.topPeople, (a, b) -> Integer.compare(b.count, a.count));
        Collections.sort(d.topGroups, (a, b) -> Integer.compare(b.count, a.count));

        d.topEmoji.addAll(emojiCounts.entrySet());
        Collections.sort(d.topEmoji, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
        return d;
    }

    private static void collectEmojis(String s, HashMap<String, Integer> map) {
        final int len = s.length();
        for (int i = 0; i < len; ) {
            final int cp = s.codePointAt(i);
            final int charCount = Character.charCount(cp);
            if ((cp >= 0x1F300 && cp <= 0x1FAFF) || (cp >= 0x2600 && cp <= 0x27BF)) {
                final String em = new String(Character.toChars(cp));
                map.put(em, map.getOrDefault(em, 0) + 1);
            }
            i += charCount;
        }
    }
}
