package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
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

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramWrappedSheet extends BottomSheet {
    private static final int[][] SLIDE_BG = null;
    private static final int SLIDE_COUNT = 6;
    private final int account;
    private int currentSlide;
    private WrappedData data;
    private LinearLayout progressRow;
    private FrameLayout slideHost;
    private FrameLayout stageRoot;
    private int targetYear;

    public static final class PeerStat {
        public int count;
        public final long dialogId;
        public final String title;

        PeerStat(long r1, String r3, int r4) {
            this.dialogId = r1;
            this.title = r3;
            this.count = r4;
        }
    }

    public static final class WrappedData {
        public int activeDays;
        public int[] byHour;
        public int[] byMonth;
        public int longestStreak;
        public int peakHour;
        public int peakMonth;
        public int photosVideosCount;
        public int received;
        public int roundCount;
        public int sentByMe;
        public int stickersCount;
        public ArrayList<Map.Entry<String, Integer>> topEmoji;
        public ArrayList<PeerStat> topGroups;
        public ArrayList<PeerStat> topPeople;
        public int totalMessages;
        public int voiceCount;
        public int voiceRoundMinutes;
        public long wordsWritten;
        public int year;

        public WrappedData() {
            this.byHour = new int[24];
            this.byMonth = new int[12];
            this.peakHour = 21;
            this.peakMonth = 0;
            this.topPeople = new ArrayList();
            this.topGroups = new ArrayList();
            this.topEmoji = new ArrayList();
        }
    }

    public static /* synthetic */ void $r8$lambda$18nodkj9_bJgIsysGx0dvkpOEW8(IosgramWrappedSheet r0, int r1) {
        r0.lambda$loadWrappedAsync$3(r1);
    }

    public static /* synthetic */ void $r8$lambda$4fDEj4q5Sx2NAd4EjuRquJHrfL8(IosgramWrappedSheet r0, WrappedData r1) {
        r0.lambda$loadWrappedAsync$2(r1);
    }

    public static /* synthetic */ void $r8$lambda$kAgzVSroRYtF8BeDfFBUbeG7XHw(IosgramWrappedSheet r0, View r1) {
        r0.lambda$buildSlideSummaryCard$4(r1);
    }

    public static /* synthetic */ void $r8$lambda$msi3chvRv_ViudQjI4ogBo8CRoM(IosgramWrappedSheet r0, View r1) {
        r0.lambda$buildSlideSummaryCard$5(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$uiPxyTA4P7Nfe4hjZ22BSb-er-8, reason: not valid java name */
    public static /* synthetic */ void m4080$r8$lambda$uiPxyTA4P7Nfe4hjZ22BSber8(IosgramWrappedSheet r0, TextView r1, View r2) {
        r0.lambda$new$0(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$yZv-gaz1MeEVB9pohP9Dd5LJ_SE, reason: not valid java name */
    public static /* synthetic */ void m4081$r8$lambda$yZvgaz1MeEVB9pohP9Dd5LJ_SE(IosgramWrappedSheet r0, View r1) {
        r0.lambda$new$1(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcurrentSlide, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m4082$$Nest$fgetcurrentSlide(IosgramWrappedSheet r0) {
        return r0.currentSlide;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetdata, reason: not valid java name */
    static /* bridge */ /* synthetic */ WrappedData m4083$$Nest$fgetdata(IosgramWrappedSheet r0) {
        return r0.data;
    }

    /* JADX INFO: renamed from: -$$Nest$mstepSlide, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4084$$Nest$mstepSlide(IosgramWrappedSheet r0, int r1) {
        r0.stepSlide(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$smslideColors, reason: not valid java name */
    static /* bridge */ /* synthetic */ int[] m4085$$Nest$smslideColors(int r0) {
        return slideColors(r0);
    }

    static {
        SLIDE_BG = new int[][]{new int[]{-15785945, -13872284}, new int[]{-12968847, -2658953}, new int[]{-15511970, -9325952}, new int[]{-15062656, -14233394}, new int[]{-10402939, -11443307}, new int[]{-15458768, -14402731}};
    }

    public static boolean isWrappedSeason() {
        Calendar r0 = Calendar.getInstance();
        int r1 = r0.get(2);
        int r2 = r0.get(5);
        if (r1 == 11) goto L5;
    L6:
        if (r1 == 0) goto L8;
        return false;
    L8:
        if (r2 > 10) goto L14;
        return true;
    L14:
        return false;
    L5:
        if (r2 < 25) goto L6;
        return true;
    }

    public IosgramWrappedSheet(final Context r14, int r15) {
        super(r14, false);
        this.currentSlide = 0;
        this.account = r15;
        Calendar r16 = Calendar.getInstance();
        int r2 = r16.get(1);
        if (r16.get(2) != 0) goto L5;
        r2 = r2 - 1;
    L5:
        this.targetYear = r2;
        setApplyTopPadding(false);
        setApplyBottomPadding(false);
        fixNavigationBar(-15458768);
        FrameLayout r17 = new AnonymousClass1(this, r14);
        this.stageRoot = r17;
        r17.setMinimumHeight(AndroidUtilities.dp(560.0f));
        LinearLayout r18 = new LinearLayout(r14);
        r18.setOrientation(1);
        r18.setPadding(AndroidUtilities.dp(14.0f), AndroidUtilities.dp(14.0f), AndroidUtilities.dp(14.0f), AndroidUtilities.dp(6.0f));
        LinearLayout r3 = new LinearLayout(r14);
        this.progressRow = r3;
        r3.setOrientation(0);
        int r4 = 0;
    L7:
        if (r4 >= 6) goto L13;
        View r5 = new View(r14);
        GradientDrawable r6 = new GradientDrawable();
        r6.setCornerRadius(AndroidUtilities.dp(2.0f));
        r6.setColor(1442840575);
        r5.setBackground(r6);
        LinearLayout r7 = this.progressRow;
        if (r4 != 0) goto L11;
        int r9 = 0;
    L12:
        r7.addView(r5, LayoutHelper.createLinear(0, 3, 1.0f, r9, 0, 0, 0));
        r4 = r4 + 1;
        goto L7
    L11:
        r9 = 4;
        goto L12
    L13:
        r18.addView(this.progressRow, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 10.0f));
        LinearLayout r8 = new LinearLayout(r14);
        r8.setOrientation(0);
        r8.setGravity(16);
        final TextView r10 = new TextView(r14);
        IosFonts.textViewSetTypeface(r10, IosFonts.bold());
        IosFonts.textViewSetTextSize(r10, 1, 13.5f);
        r10.setTextColor(-1);
        r10.setPadding(AndroidUtilities.dp(10.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(4.0f));
        GradientDrawable r11 = new GradientDrawable();
        r11.setCornerRadius(AndroidUtilities.dp(18.0f));
        r11.setColor(872415231);
        r10.setBackground(r11);
        updateYearBadge(r10);
        r10.setOnClickListener(new IosgramWrappedSheet$$ExternalSyntheticLambda6(this, r10));
        r8.addView(r10, LayoutHelper.createLinear(-2, -2));
        r8.addView(new View(r14), LayoutHelper.createLinear(0, 1, 1.0f));
        TextView r0 = new TextView(r14);
        IosFonts.textViewSetTypeface(r0, IosFonts.bold());
        IosFonts.textViewSetTextSize(r0, 1, 16.0f);
        r0.setTextColor(-1);
        r0.setGravity(17);
        r0.setText("✕");
        GradientDrawable r12 = new GradientDrawable();
        r12.setShape(1);
        r12.setColor(872415231);
        r0.setBackground(r12);
        r0.setOnClickListener(new IosgramWrappedSheet$$ExternalSyntheticLambda7(this));
        r8.addView(r0, LayoutHelper.createLinear(30, 30));
        r18.addView(r8, LayoutHelper.createLinear(-1, -2));
        FrameLayout r1 = new FrameLayout(r14);
        this.slideHost = r1;
        this.stageRoot.addView(r1, LayoutHelper.createFrame(-1, 560.0f, 48, 0.0f, 56.0f, 0.0f, 0.0f));
        this.stageRoot.addView(r18, LayoutHelper.createFrame(-1, -2, 48));
        setCustomView(this.stageRoot);
        showLoadingSlide();
        loadWrappedAsync();
    }

    private /* synthetic */ void lambda$new$0(TextView r3, View r4) {
        int r5 = Calendar.getInstance().get(1);
        int r1 = this.targetYear;
        if (r1 != r5) goto L6;
        this.targetYear = r5 - 1;
    L9:
        updateYearBadge(r3);
        loadWrappedAsync();
        return;
    L6:
        if (r1 != (r5 - 1)) goto L8;
        this.targetYear = 0;
        goto L9
    L8:
        this.targetYear = r5;
        goto L9
    }

    private /* synthetic */ void lambda$new$1(View r1) {
        dismiss();
    }

    private static int[] slideColors(int r1) {
        if (r1 == 0) goto L22;
        if (r1 == 1) goto L20;
        if (r1 == 2) goto L18;
        if (r1 == 3) goto L16;
        if (r1 == 4) goto L14;
        return new int[]{-15458768, -14402731};
    L14:
        return new int[]{-10402939, -11443307};
    L16:
        return new int[]{-15062656, -14233394};
    L18:
        return new int[]{-15511970, -9325952};
    L20:
        return new int[]{-12968847, -2658953};
    L22:
        return new int[]{-15785945, -13872284};
    }

    private void updateYearBadge(TextView r4) {
        if (this.targetYear <= 0) goto L5;
        String r3 = IosgramConfig.t("Итоги ", "Year ") + this.targetYear + " ▾";
    L6:
        r4.setText(r3);
        return;
    L5:
        r3 = IosgramConfig.t("За всё время ▾", "All Time ▾");
        goto L6
    }

    private void stepSlide(int r3) {
        if (this.data == null) goto L6;
        int r4 = Math.max(0, Math.min(5, this.currentSlide + r3));
        if (r4 == this.currentSlide) goto L13;
        this.stageRoot.performHapticFeedback(3);     // Catch: Throwable -> L10
    L8:
        this.currentSlide = r4;
        renderCurrentSlide();
        return;
    L13:
        return;
    }

    private void showLoadingSlide() {
        this.slideHost.removeAllViews();
        TextView r0 = new TextView(getContext());
        IosFonts.textViewSetTypeface(r0, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r0, 1, 17.0f);
        r0.setTextColor(-1);
        r0.setGravity(17);
        r0.setText(IosgramConfig.t("Подсчитываем сообщения…", "Counting your messages…"));
        this.slideHost.addView(r0, LayoutHelper.createFrame(-1, -1.0f, 17, 24.0f, 0.0f, 24.0f, 0.0f));
    }

    private void loadWrappedAsync() {
        final int r0 = this.targetYear;
        MessagesStorage.getInstance(this.account).getStorageQueue().postRunnable(new IosgramWrappedSheet$$ExternalSyntheticLambda0(this, r0));
    }

    private /* synthetic */ void lambda$loadWrappedAsync$3(int r2) {
        final WrappedData r3 = computeWrapped(this.account, r2);
        AndroidUtilities.runOnUIThread(new IosgramWrappedSheet$$ExternalSyntheticLambda8(this, r3));
    }

    private /* synthetic */ void lambda$loadWrappedAsync$2(WrappedData r1) {
        this.data = r1;
        this.currentSlide = 0;
        renderCurrentSlide();
    }

    private void renderCurrentSlide() {
        int r1 = 0;
    L3:
        int r3 = -1;
        if (r1 >= this.progressRow.getChildCount()) goto L9;
        GradientDrawable r2 = (GradientDrawable) this.progressRow.getChildAt(r1).getBackground();
        if (r1 <= this.currentSlide) goto L8;
        r3 = 1442840575;
    L8:
        r2.setColor(r3);
        r1 = r1 + 1;
        goto L3
    L9:
        this.stageRoot.invalidate();
        this.slideHost.removeAllViews();
        if (this.data != null) goto L12;
        return;
    L12:
        Context r4 = getContext();
        LinearLayout r5 = new LinearLayout(r4);
        r5.setOrientation(1);
        r5.setGravity(1);
        r5.setPadding(AndroidUtilities.dp(22.0f), AndroidUtilities.dp(18.0f), AndroidUtilities.dp(22.0f), AndroidUtilities.dp(22.0f));
        int r6 = this.currentSlide;
        if (r6 == 0) goto L26;
        if (r6 != 1) goto L16;
        buildSlidePeers(r4, r5, true);
    L27:
        r5.setAlpha(0.0f);
        r5.setTranslationY(AndroidUtilities.dp(10.0f));
        this.slideHost.addView(r5, LayoutHelper.createFrame(-1, -1.0f));
        r5.animate().alpha(1.0f).translationY(0.0f).setDuration(200).start();
        return;
    L16:
        if (r6 != 2) goto L18;
        buildSlidePeers(r4, r5, false);
        goto L27
    L18:
        if (r6 != 3) goto L20;
        buildSlideRhythm(r4, r5);
        goto L27
    L20:
        if (r6 == 4) goto L22;
        buildSlideSummaryCard(r4, r5);
        goto L27
    L22:
        buildSlideMediaEmoji(r4, r5);
        goto L27
    L26:
        buildSlideTotals(r4, r5);
        goto L27
    }

    private void buildSlideTotals(Context r12, LinearLayout r13) {
        r13.setGravity(17);
        if (this.data.year <= 0) goto L5;
        String r1 = IosgramConfig.t("ВАШ ", "YOUR ") + this.data.year + IosgramConfig.t(" ГОД", " YEAR");
    L6:
        addKicker(r12, r13, r1);
        TextView r2 = new TextView(r12);
        IosFonts.textViewSetTypeface(r2, IosFonts.bold());
        IosFonts.textViewSetTextSize(r2, 1, 52.0f);
        r2.setTextColor(-1);
        r2.setGravity(17);
        r2.setText(fmt(this.data.totalMessages));
        r13.addView(r2, LayoutHelper.createLinear(-1, -2, 0.0f, 8.0f, 0.0f, 2.0f));
        addSub(r12, r13, IosgramConfig.t("сообщений в ваших чатах", "messages across your chats"));
        LinearLayout r0 = new LinearLayout(r12);
        r0.setOrientation(0);
        r0.addView(glassStatPill(r12, fmt(this.data.sentByMe), IosgramConfig.t("отправлено вами", "sent by you")), LayoutHelper.createLinear(0, -2, 1.0f, 0, 0, 5, 0));
        r0.addView(glassStatPill(r12, fmt(this.data.wordsWritten), IosgramConfig.t("слов написано", "words written")), LayoutHelper.createLinear(0, -2, 1.0f, 5, 0, 0, 0));
        r13.addView(r0, LayoutHelper.createLinear(-1, -2, 0.0f, 22.0f, 0.0f, 10.0f));
        LinearLayout r3 = new LinearLayout(r12);
        r3.setOrientation(0);
        r3.addView(glassStatPill(r12, fmt(this.data.activeDays), IosgramConfig.t("активных дней", "active days")), LayoutHelper.createLinear(0, -2, 1.0f, 0, 0, 5, 0));
        r3.addView(glassStatPill(r12, this.data.longestStreak + IosgramConfig.t(" дн.", " d"), IosgramConfig.t("лучшая серия подряд", "longest streak")), LayoutHelper.createLinear(0, -2, 1.0f, 5, 0, 0, 0));
        r13.addView(r3, LayoutHelper.createLinear(-1, -2));
        addHintFooter(r12, r13, IosgramConfig.t("Нажмите справа, чтобы продолжить →", "Tap right to continue →"));
        return;
    L5:
        r1 = IosgramConfig.t("ЗА ВСЁ ВРЕМЯ", "ALL TIME");
        goto L6
    }

    private void buildSlidePeers(Context r22, LinearLayout r23, boolean r24) {
        if (r24 == false) goto L5;
        String r3 = "ГЛАВНЫЕ СОБЕСЕДНИКИ";
        String r4 = "TOP PEOPLE";
    L6:
        addKicker(r22, r23, IosgramConfig.t(r3, r4));
        WrappedData r0 = this.data;
        if (r24 == false) goto L9;
        ArrayList<PeerStat> r1 = r0.topPeople;
    L10:
        TextView r5 = new TextView(r22);
        IosFonts.textViewSetTypeface(r5, IosFonts.bold());
        IosFonts.textViewSetTextSize(r5, 1, 24.0f);
        r5.setTextColor(-1);
        r5.setGravity(17);
        if (r1.isEmpty() == false) goto L13;
        String r6 = IosgramConfig.t("Пока недостаточно сообщений", "Not enough messages yet");
    L17:
        r5.setText(r6);
        r23.addView(r5, LayoutHelper.createLinear(-1, -2, 0.0f, 6.0f, 0.0f, 18.0f));
        if (r1.isEmpty() == false) goto L20;
        int r7 = 1;
    L21:
        int r8 = 0;
    L23:
        if (r8 >= Math.min(5, r1.size())) goto L29;
        PeerStat r9 = r1.get(r8);
        LinearLayout r10 = new LinearLayout(r22);
        r10.setOrientation(0);
        r10.setGravity(16);
        r10.setPadding(AndroidUtilities.dp(14.0f), AndroidUtilities.dp(11.0f), AndroidUtilities.dp(14.0f), AndroidUtilities.dp(11.0f));
        GradientDrawable r11 = new GradientDrawable();
        r11.setCornerRadius(AndroidUtilities.dp(16.0f));
        if (r8 != 0) goto L27;
        int r12 = 956301311;
    L28:
        r11.setColor(r12);
        r10.setBackground(r11);
        TextView r13 = new TextView(r22);
        IosFonts.textViewSetTypeface(r13, IosFonts.bold());
        IosFonts.textViewSetTextSize(r13, 1, 17.0f);
        r13.setTextColor(-1);
        StringBuilder r14 = new StringBuilder("#");
        r8 = r8 + 1;
        r14.append(r8);
        r13.setText(r14.toString());
        r10.addView(r13, LayoutHelper.createLinear(34, -2));
        LinearLayout r15 = new LinearLayout(r22);
        r15.setOrientation(1);
        TextView r16 = new TextView(r22);
        IosFonts.textViewSetTypeface(r16, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r16, 1, 15.5f);
        r16.setTextColor(-1);
        r16.setSingleLine(true);
        r16.setEllipsize(TextUtils.TruncateAt.END);
        r16.setText(r9.title);
        r15.addView(r16);
        View r17 = new View(r22);
        GradientDrawable r18 = new GradientDrawable();
        r18.setCornerRadius(AndroidUtilities.dp(3.0f));
        r18.setColor(-1140850689);
        r17.setBackground(r18);
        r15.addView(r17, LayoutHelper.createLinear(Math.max(24, Math.round((r9.count * 160.0f) / r7)), 4, 0.0f, 4.0f, 0.0f, 0.0f));
        r10.addView(r15, LayoutHelper.createLinear(0, -2, 1.0f));
        TextView r19 = new TextView(r22);
        IosFonts.textViewSetTypeface(r19, IosFonts.bold());
        IosFonts.textViewSetTextSize(r19, 1, 15.0f);
        r19.setTextColor(-1);
        r19.setText(fmt(r9.count));
        r10.addView(r19, LayoutHelper.createLinear(-2, -2, 8.0f, 0.0f, 0.0f, 0.0f));
        r23.addView(r10, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 8.0f));
        goto L23
    L27:
        r12 = 587202559;
        goto L28
    L29:
        return;
    L20:
        r7 = Math.max(1, r1.get(0).count);
        goto L21
    L13:
        if (r24 == false) goto L15;
        String r20 = "С кем вы общались чаще всего";
        String r21 = "People you messaged most";
    L16:
        r6 = IosgramConfig.t(r20, r21);
        goto L17
    L15:
        r20 = "Самые активные группы и каналы";
        r21 = "Most active groups and channels";
        goto L16
    L9:
        r1 = r0.topGroups;
        goto L10
    L5:
        r3 = "ГЛАВНЫЕ ГРУППЫ И КАНАЛЫ";
        r4 = "TOP GROUPS & CHANNELS";
        goto L6
    }

    private void buildSlideRhythm(final Context r19, LinearLayout r20) {
        r20.setGravity(17);
        addKicker(r19, r20, IosgramConfig.t("ВАШ РИТМ ДНЯ", "YOUR DAILY RHYTHM"));
        if (this.data.peakHour < 23) goto L5;
    L13:
        String r4 = IosgramConfig.t("Ночная активность", "Late Night");
    L14:
        TextView r5 = new TextView(r19);
        IosFonts.textViewSetTypeface(r5, IosFonts.bold());
        IosFonts.textViewSetTextSize(r5, 1, 30.0f);
        r5.setTextColor(-1);
        r5.setGravity(17);
        r5.setText(r4);
        r20.addView(r5, LayoutHelper.createLinear(-1, -2, 0.0f, 8.0f, 0.0f, 4.0f));
        addSub(r19, r20, IosgramConfig.t("Пик активности — в ", "Peak hour — ") + String.format(Locale.US, "%02d:00", new Object[]{Integer.valueOf(this.data.peakHour)}));
        r20.addView(new AnonymousClass2(this, r19), LayoutHelper.createLinear(-1, 130, 0.0f, 24.0f, 0.0f, 12.0f));
        String[] r6 = {"Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"};
        String[] r3 = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
        if (IosgramConfig.isRussian() == true) goto L17;
        r6 = r3;
    L17:
        r20.addView(glassStatPill(r19, r6[Math.max(0, Math.min(11, this.data.peakMonth))], IosgramConfig.t("самый общительный месяц", "most active month")), LayoutHelper.createLinear(-1, -2, 0.0f, 8.0f, 0.0f, 0.0f));
        return;
    L5:
        if (this.data.peakHour <= 4) goto L13;
        if (this.data.peakHour > 10) goto L10;
        r4 = IosgramConfig.t("Утренние часы", "Morning Hours");
        goto L14
    L10:
        if (this.data.peakHour > 17) goto L12;
        r4 = IosgramConfig.t("Дневная активность", "Daytime");
        goto L14
    L12:
        r4 = IosgramConfig.t("Вечерние часы", "Evening Hours");
        goto L14
    }

    private void buildSlideMediaEmoji(Context r11, LinearLayout r12) {
        r12.setGravity(17);
        addKicker(r11, r12, IosgramConfig.t("ГОЛОС И ЭМОЦИИ", "VOICE & EMOTIONS"));
        LinearLayout r1 = new LinearLayout(r11);
        r1.addView(glassStatPill(r11, fmt(this.data.voiceCount + this.data.roundCount), IosgramConfig.t("ГС и кружков", "voice & video notes")), LayoutHelper.createLinear(0, -2, 1.0f, 0, 0, 5, 0));
        r1.addView(glassStatPill(r11, this.data.voiceRoundMinutes + IosgramConfig.t(" мин", " min"), IosgramConfig.t("общей длительности", "total duration")), LayoutHelper.createLinear(0, -2, 1.0f, 5, 0, 0, 0));
        r12.addView(r1, LayoutHelper.createLinear(-1, -2, 0.0f, 14.0f, 0.0f, 10.0f));
        LinearLayout r2 = new LinearLayout(r11);
        r2.addView(glassStatPill(r11, fmt((long) this.data.photosVideosCount), IosgramConfig.t("фото и видео", "photos & videos")), LayoutHelper.createLinear(0, -2, 1.0f, 0, 0, 5, 0));
        r2.addView(glassStatPill(r11, fmt(this.data.stickersCount), IosgramConfig.t("стикеров", "stickers")), LayoutHelper.createLinear(0, -2, 1.0f, 5, 0, 0, 0));
        r12.addView(r2, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 18.0f));
        if (this.data.topEmoji.isEmpty() == true) goto L15;
        addSub(r11, r12, IosgramConfig.t("Любимые эмодзи года", "Your top emojis"));
        StringBuilder r3 = new StringBuilder();
        int r4 = 0;
    L6:
        if (r4 >= Math.min(6, this.data.topEmoji.size())) goto L10;
        if (r4 <= 0) goto L9;
        r3.append("   ");
    L9:
        r3.append(this.data.topEmoji.get(r4).getKey());
        r4 = r4 + 1;
        goto L6
    L10:
        TextView r10 = new TextView(r11);
        IosFonts.textViewSetTextSize(r10, 1, 32.0f);
        r10.setGravity(17);
        r10.setText(Emoji.replaceEmoji(r3.toString(), r10.getPaint().getFontMetricsInt(), false));
        r12.addView(r10, LayoutHelper.createLinear(-1, -2, 0.0f, 8.0f, 0.0f, 0.0f));
        return;
    }

    private void buildSlideSummaryCard(Context r11, LinearLayout r12) {
        r12.addView(buildShareableBentoPoster(r11), LayoutHelper.createLinear(-1, -2, 0.0f, 4.0f, 0.0f, 14.0f));
        LinearLayout r0 = new LinearLayout(r11);
        r0.setOrientation(0);
        TextView r1 = makeActionPill(r11, IosgramConfig.t("Сохранить PNG", "Save PNG"), false);
        r1.setOnClickListener(new IosgramWrappedSheet$$ExternalSyntheticLambda4(this));
        r0.addView(r1, LayoutHelper.createLinear(0, 46, 1.0f, 0, 0, 6, 0));
        TextView r13 = makeActionPill(r11, IosgramConfig.t("Поделиться", "Share"), true);
        r13.setOnClickListener(new IosgramWrappedSheet$$ExternalSyntheticLambda5(this));
        r0.addView(r13, LayoutHelper.createLinear(0, 46, 1.0f, 6, 0, 0, 0));
        r12.addView(r0, LayoutHelper.createLinear(-1, -2));
    }

    private /* synthetic */ void lambda$buildSlideSummaryCard$4(View r1) {
        exportWrappedCard(false);
    }

    private /* synthetic */ void lambda$buildSlideSummaryCard$5(View r1) {
        exportWrappedCard(true);
    }

    private View buildShareableBentoPoster(final Context r19) {
        LinearLayout r2 = new AnonymousClass3(this, r19);
        r2.setOrientation(1);
        r2.setPadding(AndroidUtilities.dp(18.0f), AndroidUtilities.dp(18.0f), AndroidUtilities.dp(18.0f), AndroidUtilities.dp(16.0f));
        TextView r4 = new TextView(r19);
        IosFonts.textViewSetTypeface(r4, IosFonts.bold());
        IosFonts.textViewSetTextSize(r4, 1, 13.0f);
        r4.setTextColor(-855638017);
        StringBuilder r5 = new StringBuilder();
        r5.append("iOSgram".toUpperCase(Locale.ROOT));
        r5.append("  ");
        if (this.data.year <= 0) goto L5;
        Object r6 = Integer.valueOf(this.data.year);
    L6:
        r5.append(r6);
        r4.setText(r5.toString());
        r2.addView(r4);
        TextView r7 = new TextView(r19);
        IosFonts.textViewSetTypeface(r7, IosFonts.bold());
        IosFonts.textViewSetTextSize(r7, 1, 34.0f);
        r7.setTextColor(-1);
        r7.setText(fmt(this.data.totalMessages) + IosgramConfig.t(" сообщений", " messages"));
        r2.addView(r7, LayoutHelper.createLinear(-1, -2, 0.0f, 4.0f, 0.0f, 12.0f));
        LinearLayout r8 = new LinearLayout(r19);
        r8.setOrientation(0);
        LinearLayout r9 = new LinearLayout(r19);
        r9.setOrientation(1);
        r9.addView(glassStatPill(r19, fmt(this.data.wordsWritten), IosgramConfig.t("слов от вас", "words written")), LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 8.0f));
        r9.addView(glassStatPill(r19, this.data.activeDays + IosgramConfig.t(" дн.", " d"), IosgramConfig.t("активных дней", "active days")), LayoutHelper.createLinear(-1, -2));
        r8.addView(r9, LayoutHelper.createLinear(0, -2, 1.0f, 0, 0, 5, 0));
        LinearLayout r10 = new LinearLayout(r19);
        r10.setOrientation(1);
        if (this.data.topPeople.isEmpty() == false) goto L9;
        String r11 = "—";
    L10:
        r10.addView(glassStatPill(r19, r11, IosgramConfig.t("главный чат", "top chat")), LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 8.0f));
        r10.addView(glassStatPill(r19, String.format(Locale.US, "%02d:00", new Object[]{Integer.valueOf(this.data.peakHour)}), IosgramConfig.t("любимый час", "peak hour")), LayoutHelper.createLinear(-1, -2));
        r8.addView(r10, LayoutHelper.createLinear(0, -2, 1.0f, 5, 0, 0, 0));
        r2.addView(r8, LayoutHelper.createLinear(-1, -2));
        return r2;
    L9:
        r11 = this.data.topPeople.get(0).title;
        goto L10
    L5:
        r6 = IosgramConfig.t("ИТОГИ", "SUMMARY");
        goto L6
    }

    private void exportWrappedCard(boolean r9) {
        Bitmap r1 = null;
        View r2 = buildShareableBentoPoster(getContext());     // Catch: Throwable -> L22
        int r3 = AndroidUtilities.dp(380.0f);     // Catch: Throwable -> L22
        r2.measure(View.MeasureSpec.makeMeasureSpec(r3, 1073741824), 0);     // Catch: Throwable -> L22
        r2.layout(0, 0, r2.getMeasuredWidth(), r2.getMeasuredHeight());     // Catch: Throwable -> L22
        float r4 = 1200.0f / r3;     // Catch: Throwable -> L22
        r1 = Bitmap.createBitmap(1200, Math.max(1, Math.round(r2.getMeasuredHeight() * r4)), Bitmap.Config.ARGB_8888);     // Catch: Throwable -> L22
        Canvas r5 = new Canvas(r1);     // Catch: Throwable -> L22
        r5.scale(r4, r4);     // Catch: Throwable -> L22
        r2.draw(r5);     // Catch: Throwable -> L22
        File r6 = new File(AndroidUtilities.getCacheDir(), "iosgram_wrapped_" + System.currentTimeMillis() + ".png");     // Catch: Throwable -> L22
        FileOutputStream r7 = new FileOutputStream(r6);     // Catch: Throwable -> L22
        r1.compress(Bitmap.CompressFormat.PNG, 100, r7);     // Catch: Throwable -> L14
        r7.close();     // Catch: Throwable -> L22
        if (r9 == false) goto L10;
        Uri r10 = FileProvider.getUriForFile(getContext(), ApplicationLoader.getApplicationId() + ".provider", r6);     // Catch: Throwable -> L22
        Intent r0 = new Intent("android.intent.action.SEND");     // Catch: Throwable -> L22
        r0.setType("image/png");     // Catch: Throwable -> L22
        r0.putExtra("android.intent.extra.STREAM", r10);     // Catch: Throwable -> L22
        r0.addFlags(1);     // Catch: Throwable -> L22
        if ((getContext() instanceof Activity) == false) goto L11;
        getContext().startActivity(Intent.createChooser(r0, IosgramConfig.t("Поделиться итогами года", "Share Summary")));     // Catch: Throwable -> L22
    L11:
        if (r1 == null) goto L41;
        r1.recycle();
        return;
    L41:
        return;
    L10:
        MediaController.saveFile(r6.getAbsolutePath(), getContext(), 0, null, "image/png", null);     // Catch: Throwable -> L22
        goto L11
    L14:
        th = move-exception;
        r7.close();     // Catch: Throwable -> L18
    L40:
        throw th;     // Catch: Throwable -> L22
    L18:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L22
        throw th;     // Catch: Throwable -> L22
    L22:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L28
        if (r1 == null) goto L42;
        r1.recycle();
        return;
    L42:
        return;
    L28:
        th = move-exception;
        if (r1 == null) goto L43;
        r1.recycle();
        throw th;
    L43:
        throw th;
    }

    private TextView makeActionPill(Context r3, String r4, boolean r5) {
        TextView r2 = new TextView(r3);
        r2.setGravity(17);
        IosFonts.textViewSetTypeface(r2, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r2, 1, 15.5f);
        GradientDrawable r6 = new GradientDrawable();
        r6.setCornerRadius(AndroidUtilities.dp(25.0f));
        int r0 = -1;
        if (r5 == false) goto L5;
        int r1 = -1;
    L6:
        r6.setColor(r1);
        r2.setBackground(r6);
        if (r5 == false) goto L9;
        r0 = -14935010;
    L9:
        r2.setTextColor(r0);
        r2.setText(r4);
        return r2;
    L5:
        r1 = 872415231;
        goto L6
    }

    private View glassStatPill(Context r7, String r8, String r9) {
        LinearLayout r6 = new LinearLayout(r7);
        r6.setOrientation(1);
        r6.setPadding(AndroidUtilities.dp(14.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(14.0f), AndroidUtilities.dp(12.0f));
        GradientDrawable r1 = new GradientDrawable();
        r1.setCornerRadius(AndroidUtilities.dp(16.0f));
        r1.setColor(687865855);
        r6.setBackground(r1);
        TextView r2 = new TextView(r7);
        IosFonts.textViewSetTypeface(r2, IosFonts.bold());
        IosFonts.textViewSetTextSize(r2, 1, 20.0f);
        r2.setTextColor(-1);
        r2.setSingleLine(true);
        r2.setEllipsize(TextUtils.TruncateAt.END);
        r2.setText(r8);
        r6.addView(r2);
        TextView r10 = new TextView(r7);
        IosFonts.textViewSetTypeface(r10, IosFonts.regular());
        IosFonts.textViewSetTextSize(r10, 1, 12.0f);
        r10.setTextColor(-855638017);
        r10.setSingleLine(true);
        r10.setEllipsize(TextUtils.TruncateAt.END);
        r10.setText(r9);
        r6.addView(r10);
        return r6;
    }

    private void addKicker(Context r2, LinearLayout r3, String r4) {
        TextView r1 = new TextView(r2);
        IosFonts.textViewSetTypeface(r1, IosFonts.bold());
        IosFonts.textViewSetTextSize(r1, 1, 12.0f);
        r1.setTextColor(-1140850689);
        r1.setGravity(17);
        r1.setText(r4);
        r3.addView(r1, LayoutHelper.createLinear(-1, -2));
    }

    private void addSub(Context r2, LinearLayout r3, String r4) {
        TextView r1 = new TextView(r2);
        IosFonts.textViewSetTypeface(r1, IosFonts.regular());
        IosFonts.textViewSetTextSize(r1, 1, 15.5f);
        r1.setTextColor(-570425345);
        r1.setGravity(17);
        r1.setText(r4);
        r3.addView(r1, LayoutHelper.createLinear(-1, -2));
    }

    private void addHintFooter(Context r7, LinearLayout r8, String r9) {
        TextView r6 = new TextView(r7);
        IosFonts.textViewSetTypeface(r6, IosFonts.regular());
        IosFonts.textViewSetTextSize(r6, 1, 12.5f);
        r6.setTextColor(-1711276033);
        r6.setGravity(17);
        r6.setText(r9);
        r8.addView(r6, LayoutHelper.createLinear(-1, -2, 0.0f, 22.0f, 0.0f, 0.0f));
    }

    private static String fmt(long r2) {
        return String.format(Locale.US, "%,d", new Object[]{Long.valueOf(r2)}).replace(',', ' ');
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r0v31 */
    /* JADX WARN: Type inference failed for: r0v32 */
    /* JADX WARN: Type inference failed for: r0v56 */
    /* JADX WARN: Type inference failed for: r13v0 */
    /* JADX WARN: Type inference failed for: r13v4, types: [boolean, int] */
    /* JADX WARN: Type inference failed for: r13v5 */
    private static WrappedData computeWrapped(int r23, int r24) {
        WrappedData r7 = new WrappedData();
        r7.year = r24;
        long r8 = UserConfig.getInstance(r23).getClientUserId();
        int r12 = 1;
        ?? r13 = 0;
        if (r24 <= 0) goto L5;
        Calendar r0 = Calendar.getInstance();
        r0.set(r24, 0, 1, 0, 0, 0);
        int r14 = (int) (r0.getTimeInMillis() / 1000);
        r0.set(r24 + 1, 0, 1, 0, 0, 0);
        int r1 = (int) (r0.getTimeInMillis() / 1000);
    L6:
        HashMap r2 = new HashMap();
        HashMap r3 = new HashMap();
        BitSet r4 = new BitSet();
        Calendar r5 = Calendar.getInstance();
        int r6 = 2;
        SQLiteCursor r9 = MessagesStorage.getInstance(r23).getDatabase().queryFinalized("SELECT uid, out, date, data FROM messages_v2 WHERE date >= ? AND date < ? ORDER BY date DESC LIMIT 45000", new Object[]{Integer.valueOf(r14), Integer.valueOf(r1)});     // Catch: Throwable -> L68
        int r10 = 0;
    L120:
    L65:
        th = th;
        int r18 = r12;
    L67:
        SQLiteCursor r11 = r9;
    L122:
        FileLog.e(th);     // Catch: Throwable -> L115
        if (r11 == null) goto L73;
        r11.dispose();
    L73:
        int r15 = 0;
        r7.voiceRoundMinutes = Math.max(0, Math.round(r10 / 60.0f));
        r7.activeDays = r4.cardinality();
        int r16 = r4.nextSetBit(0);
        int r17 = -2;
        int r19 = 0;
        int r20 = 0;
    L74:
        if (r16 < 0) goto L82;
        if (r16 != (r17 + 1)) goto L78;
        r20 = r20 + 1;
    L79:
        if (r20 <= r19) goto L81;
        r19 = r20;
    L81:
        r17 = r16;
        r16 = r4.nextSetBit(r16 + 1);
        goto L74
    L78:
        r20 = r18;
        goto L79
    L82:
        r7.longestStreak = r19;
        int r21 = 0;
        int r22 = 0;
    L84:
        if (r21 >= 24) goto L89;
        if (r7.byHour[r21] <= r7.byHour[r22]) goto L88;
        r22 = r21;
    L88:
        r21 = r21 + 1;
        goto L84
    L89:
        r7.peakHour = r22;
        int r110 = 0;
    L91:
        if (r110 >= 12) goto L96;
        if (r7.byMonth[r110] <= r7.byMonth[r15]) goto L95;
        r15 = r110;
    L95:
        r110 = r110 + 1;
        goto L91
    L96:
        r7.peakMonth = r15;
        Iterator r25 = r2.entrySet().iterator();
    L98:
        if (r25.hasNext() == false) goto L113;
        Map.Entry r26 = (Map.Entry) r25.next();
        Long r27 = (Long) r26.getKey();
        long r28 = r27.longValue();
        int r29 = ((Integer) r26.getValue()).intValue();
        if (DialogObject.isUserDialog(r28) == true) goto L101;
        if (DialogObject.isChatDialog(r28) == false) goto L98;
        TLRPC.Chat r30 = MessagesController.getInstance(r23).getChat(Long.valueOf(-r28));
        if (r30 == null) goto L98;
        if (TextUtils.isEmpty(r30.title) == true) goto L98;
        r7.topGroups.add(new PeerStat(r28, r30.title, r29));
        goto L98
    L101:
        TLRPC.User r31 = MessagesController.getInstance(r23).getUser(r27);
        if (r31 == null) goto L98;
        if (r31.bot == true) goto L98;
        r7.topPeople.add(new PeerStat(r28, UserObject.getUserName(r31), r29));
        goto L98
    L113:
        Collections.sort(r7.topPeople, new IosgramWrappedSheet$$ExternalSyntheticLambda1());
        Collections.sort(r7.topGroups, new IosgramWrappedSheet$$ExternalSyntheticLambda2());
        r7.topEmoji.addAll(r3.entrySet());
        Collections.sort(r7.topEmoji, new IosgramWrappedSheet$$ExternalSyntheticLambda3());
        return r7;
    L115:
        th = move-exception;
        if (r11 == null) goto L118;
        r11.dispose();
    L118:
        throw th;
    L10:
        if (r9.next() == false) goto L62;
        long r111 = r9.longValue(r13);     // Catch: Throwable -> L65
        if (r9.intValue(r12) != r12) goto L14;
        ?? r32 = r12;
    L15:
        int r112 = r9.intValue(r6);     // Catch: Throwable -> L65
        if (r111 != r8) goto L19;
    L60:
        r18 = r12;
    L61:
        r12 = r18;
        r6 = 2;
        r13 = 0;
        goto L120
    L19:
        if (r111 == 777000) goto L60;
        r18 = r12;
        r7.totalMessages++;     // Catch: Throwable -> L58
        if (r32 == 0) goto L24;
        r7.sentByMe++;     // Catch: Throwable -> L58
    L25:
        r2.put(Long.valueOf(r111), Integer.valueOf(((Integer) j$.util.Map.-EL.getOrDefault(r2, Long.valueOf(r111), Integer.valueOf(r13))).intValue() + 1));     // Catch: Throwable -> L58
        long r113 = r112;
        r5.setTimeInMillis(r113 * 1000);     // Catch: Throwable -> L58
        int[] r114 = r7.byHour;     // Catch: Throwable -> L58
        int r115 = r5.get(11);     // Catch: Throwable -> L58
        r114[r115] = r114[r115] + 1;     // Catch: Throwable -> L58
        int[] r116 = r7.byMonth;     // Catch: Throwable -> L58
        int r117 = r5.get(r6);     // Catch: Throwable -> L58
        r116[r117] = r116[r117] + 1;     // Catch: Throwable -> L58
        int r118 = (int) (r113 / 86400);     // Catch: Throwable -> L58
        if (r118 <= 0) goto L28;
        r4.set(r118);     // Catch: Throwable -> L58
    L28:
        NativeByteBuffer r119 = r9.byteBufferValue(3);     // Catch: Throwable -> L58
        if (r119 == null) goto L61;
        TLRPC.Message r120 = TLRPC.Message.TLdeserialize(r119, r119.readInt32(r13), r13);     // Catch: Throwable -> L119
        if (r120 == null) goto L56;
        if (r32 == 0) goto L40;
        if (TextUtils.isEmpty(r120.message) == true) goto L40;
        String r33 = r120.message.trim();     // Catch: Throwable -> L119
        if (r33.isEmpty() == true) goto L38;
        r7.wordsWritten += (long) r33.split("\\s+").length;     // Catch: Throwable -> L119
    L38:
        collectEmojis(r33, r3);     // Catch: Throwable -> L119
    L40:
        if (MessageObject.isVoiceMessage(r120) == false) goto L43;
        r7.voiceCount++;     // Catch: Throwable -> L119
        double r121 = MessageObject.getDocumentDuration(MessageObject.getDocument(r120));     // Catch: Throwable -> L119
    L45:
        r10 = r10 + ((int) r121);     // Catch: Throwable -> L119
        goto L56
    L43:
        if (MessageObject.isRoundVideoMessage(r120) == false) goto L47;
        r7.roundCount++;     // Catch: Throwable -> L119
        r121 = MessageObject.getDocumentDuration(MessageObject.getDocument(r120));     // Catch: Throwable -> L119
        goto L45
    L47:
        if (MessageObject.isStickerMessage(r120) == false) goto L49;
    L55:
        r7.stickersCount++;     // Catch: Throwable -> L119
        goto L56
    L49:
        if (MessageObject.isAnimatedStickerMessage(r120) == true) goto L55;
        if ((r120.media instanceof TLRPC.TL_messageMediaPhoto) == false) goto L53;
    L54:
        r7.photosVideosCount++;     // Catch: Throwable -> L119
        goto L56
    L53:
        if (MessageObject.isVideoMessage(r120) == true) goto L54;
    L56:
        r119.reuse();     // Catch: Throwable -> L58
        goto L61
    L24:
        r7.received++;     // Catch: Throwable -> L58
    L58:
        th = th;
        goto L67
    L14:
        r32 = r13;
        goto L15
    L62:
        r18 = r12;
        if (r9 == null) goto L73;
        r9.dispose();
    L68:
        th = th;
        r18 = 1;
        r11 = null;
        r10 = 0;
        goto L122
    L5:
        r1 = Integer.MAX_VALUE;
        r14 = 0;
        goto L6
    }

    static /* synthetic */ int lambda$computeWrapped$6(PeerStat r0, PeerStat r1) {
        return Integer.compare(r1.count, r0.count);
    }

    static /* synthetic */ int lambda$computeWrapped$7(PeerStat r0, PeerStat r1) {
        return Integer.compare(r1.count, r0.count);
    }

    static /* synthetic */ int lambda$computeWrapped$8(Map.Entry r0, Map.Entry r1) {
        return Integer.compare(((Integer) r1.getValue()).intValue(), ((Integer) r0.getValue()).intValue());
    }

    private static void collectEmojis(String r6, HashMap<String, Integer> r7) {
        int r0 = r6.length();
        int r2 = 0;
    L3:
        if (r2 >= r0) goto L14;
        int r3 = r6.codePointAt(r2);
        int r4 = Character.charCount(r3);
        if (r3 < 127744) goto L9;
        if (r3 > 129791) goto L9;
    L12:
        String r5 = new String(Character.toChars(r3));
        r7.put(r5, Integer.valueOf(((Integer) j$.util.Map.-EL.getOrDefault(r7, r5, 0)).intValue() + 1));
    L13:
        r2 = r2 + r4;
    L9:
        if (r3 < 9728) goto L13;
        if (r3 > 10175) goto L13;
    }
}
