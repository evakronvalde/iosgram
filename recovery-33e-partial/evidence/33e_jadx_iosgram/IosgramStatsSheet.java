package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.widget.NestedScrollView;
import j$.util.DesugarTimeZone;
import j$.util.Objects;
import java.io.File;
import java.io.FileOutputStream;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.DocumentObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC$TL_error;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramStatsSheet extends BottomSheet {
    private static final int BACKDROP_SCALE = 10;
    private static final HashMap<String, Job> JOBS = null;
    public static final String KEY_OPENED = "stats_opened";
    private final int account;
    private BackupImageView avatarMine;
    private BackupImageView avatarTheirs;
    private Bitmap backdrop;
    private IosgramDialogStats collector;
    private LinearLayout content;
    private final long dialogId;
    private final boolean encrypted;
    private final BaseFragment fragment;
    private TextView heroProgressText;
    private boolean loadingLocal;
    private boolean loadingServer;
    private int progressCount;
    private IosgramDialogStats.Result result;
    private final NestedScrollView scroll;
    private int serverTotal;
    private final SheetView sheet;
    private final TLRPC.User user;
    private boolean wantServer;

    private static class CloseButton extends View {
        private final Paint fill;
        private final Paint stroke;

        CloseButton(Context r2) {
            super(r2);
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.fill = r3;
            Paint r4 = new Paint(1);
            IosFonts.onNewPaint(r4);
            this.stroke = r4;
            r4.setStyle(Paint.Style.STROKE);
            r4.setStrokeCap(Paint.Cap.ROUND);
            r4.setStrokeWidth(AndroidUtilities.dp(2.2f));
            if (IosgramStatsSheet.isDark() == false) goto L5;
            int r5 = 536870911;
        L6:
            setBackground(Theme.createCircleSelectorDrawable(r5, 0, 0));
            return;
        L5:
            r5 = 335544320;
            goto L6
        }

        @Override // android.view.View
        protected void onDraw(Canvas r11) {
            float r0 = getWidth() / 2.0f;
            float r2 = getHeight() / 2.0f;
            Paint r1 = this.fill;
            if (IosgramStatsSheet.isDark() == false) goto L5;
            int r3 = 1031173760;
        L6:
            r1.setColor(r3);
            r11.drawCircle(r0, r2, Math.min(r0, r2), this.fill);
            Paint r4 = this.stroke;
            if (IosgramStatsSheet.isDark() == false) goto L9;
            int r5 = -1315851;
        L10:
            r4.setColor(r5);
            float r6 = AndroidUtilities.dp(6.5f);
            float r7 = r0 - r6;
            float r8 = r2 - r6;
            float r9 = r0 + r6;
            float r10 = r2 + r6;
            r11.drawLine(r7, r8, r9, r10, this.stroke);
            r11.drawLine(r9, r8, r7, r10, this.stroke);
            return;
        L9:
            r5 = -12829629;
            goto L10
        L5:
            r3 = 527857280;
            goto L6
        }
    }

    private static class EmojiText extends TextView implements NotificationCenter.NotificationCenterDelegate {
        EmojiText(Context r1) {
            super(r1);
        }

        @Override // android.widget.TextView, android.view.View
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.emojiLoaded);
        }

        @Override // android.view.View
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.emojiLoaded);
        }

        public void didReceivedNotification(int r1, int r2, Object... r3) {
            if (r1 != NotificationCenter.emojiLoaded) goto L6;
            CharSequence r4 = getText();
            setText(null);
            setText(r4);
            invalidate();
            return;
        }
    }

    static final class IosListIconsColors {
        static final int GRAY = -7434605;
        static final int GREEN = -13318311;
        static final int ORANGE = -27392;
        static final int PINK = -53931;

        IosListIconsColors() {
        }
    }

    private static final class Job {
        IosgramDialogStats collector;
        boolean done;
        int progress;
        IosgramDialogStats.Result result;
        IosgramStatsSheet sheet;

        /* synthetic */ Job(IosgramStatsSheetIA r1) {
            this();
        }

        private Job() {
        }
    }

    private class SheetView extends FrameLayout {
        private final Paint bitmapPaint;
        private final Path clip;
        private final int[] loc;
        private final RectF rect;
        final /* synthetic */ IosgramStatsSheet this$0;
        private final Paint tint;

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent r1) {
            return true;
        }

        SheetView(IosgramStatsSheet r1, Context r2) {
            this.this$0 = r1;
            super(r2);
            this.clip = new Path();
            this.rect = new RectF();
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.tint = r3;
            Paint r4 = new Paint(2);
            IosFonts.onNewPaint(r4);
            this.bitmapPaint = r4;
            this.loc = new int[2];
            setWillNotDraw(false);
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r2, int r3) {
            int r4 = (View.MeasureSpec.getSize(r3) - AndroidUtilities.statusBarHeight) - AndroidUtilities.dp(10.0f);
            super.onMeasure(r2, View.MeasureSpec.makeMeasureSpec(Math.max(AndroidUtilities.dp(200.0f), r4), 1073741824));
        }

        @Override // android.view.View
        public void setTranslationY(float r1) {
            super.setTranslationY(r1);
            invalidate();
        }

        @Override // android.view.View
        protected void onDraw(Canvas r8) {
            float r0 = AndroidUtilities.dp(38.0f);
            this.rect.set(0.0f, 0.0f, getWidth(), getHeight() + r0);
            this.clip.reset();
            this.clip.addRoundRect(this.rect, r0, r0, Path.Direction.CW);
            r8.save();
            r8.clipPath(this.clip);
            if (IosgramStatsSheet.m4044$$Nest$fgetbackdrop(this.this$0) != null) goto L5;
        L7:
            this.tint.setColor(IosgramStatsSheet.sheetOpaque());
        L8:
            r8.drawRect(0.0f, 0.0f, getWidth(), getHeight(), this.tint);
            r8.restore();
            return;
        L5:
            if (IosgramStatsSheet.m4044$$Nest$fgetbackdrop(this.this$0).isRecycled() == true) goto L7;
            getLocationOnScreen(this.loc);
            r8.save();
            int[] r1 = this.loc;
            r8.translate(-r1[0], -r1[1]);
            r8.scale(10.0f, 10.0f);
            r8.drawBitmap(IosgramStatsSheet.m4044$$Nest$fgetbackdrop(this.this$0), 0.0f, 0.0f, this.bitmapPaint);
            r8.restore();
            this.tint.setColor(IosgramStatsSheet.sheetTint());
            goto L8
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void dispatchDraw(Canvas r2) {
            r2.save();
            r2.clipPath(this.clip);
            super.dispatchDraw(r2);
            r2.restore();
        }
    }

    public static /* synthetic */ void $r8$lambda$8iyOPhNfH935gbZAQSSxz2K41MQ(IosgramStatsSheet r0) {
        r0.editNegations();
    }

    public static /* synthetic */ void $r8$lambda$AhmGUUce_6Guit7QslSDlfhZnb8(IosgramStatsSheet r0, Uri r1) {
        r0.lambda$saveImage$8(r1);
    }

    public static /* synthetic */ void $r8$lambda$D71NFWlRRom_wSUmS72RLN4Pnkw(IosgramStatsSheet r0, TLObject r1, TLRPC$TL_error r2) {
        r0.lambda$requestServerTotal$3(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$J_qtwhDq5sZmpzHueCgo2NS1KmQ(IosgramStatsSheet r0, List r1) {
        r0.lambda$editExcluded$15(r1);
    }

    public static /* synthetic */ void $r8$lambda$L_wtqCTLC7GaYI9WNZqQ0yQcdKE(IosgramStatsSheet r0) {
        r0.loadServer();
    }

    public static /* synthetic */ void $r8$lambda$V8z33tEpDlHEyMemVwvl5RHXshA(IosgramStatsSheet r0, View r1) {
        r0.lambda$new$0(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$_btaiK6o0c-_UJJZFwSrhUyoIf4, reason: not valid java name */
    public static /* synthetic */ void m4040$r8$lambda$_btaiK6o0c_UJJZFwSrhUyoIf4(IosgramStatsSheet r0) {
        r0.lambda$editNegations$14();
    }

    public static /* synthetic */ void $r8$lambda$abm5vuuvAIW2tM08JHiWWrp9bN4(IosgramStatsSheet r0, IosgramDialogStats.Result r1) {
        r0.lambda$addShare$4(r1);
    }

    public static /* synthetic */ void $r8$lambda$cMzgTHW6kNNf3FJn2Z7NgrbGmHM(IosgramStatsSheet r0) {
        r0.lambda$addShare$5();
    }

    public static /* synthetic */ void $r8$lambda$cp29g25pw8wkGp9QCUJvZD3CS8A(IosgramStatsSheet r0, TLObject r1) {
        r0.lambda$requestServerTotal$2(r1);
    }

    public static /* synthetic */ void $r8$lambda$fhhgVVoLSNk22Gzg1Qa0L8AdetY(IosgramStatsSheet r0) {
        r0.editExcluded();
    }

    /* JADX INFO: renamed from: $r8$lambda$ga-sBvIjdKY7d5rSqRnerg5-tuM, reason: not valid java name */
    public static /* synthetic */ void m4041$r8$lambda$gasBvIjdKY7d5rSqRnerg5tuM(IosgramStatsSheet r0) {
        r0.saveImage();
    }

    /* JADX INFO: renamed from: $r8$lambda$j6ZP-Y_Fpm7KhZizW96HxcD8xyI, reason: not valid java name */
    public static /* synthetic */ void m4042$r8$lambda$j6ZPY_Fpm7KhZizW96HxcD8xyI(IosgramStatsSheet r0, List r1) {
        r0.lambda$editNegations$13(r1);
    }

    public static /* synthetic */ void $r8$lambda$jGs5llPlKQcJdoHaUpWKDYUSuT4(IosgramStatsSheet r0) {
        r0.lambda$addHero$10();
    }

    /* JADX INFO: renamed from: $r8$lambda$jmDd0kCJYd9cJpq-UfbcDnj2d98, reason: not valid java name */
    public static /* synthetic */ void m4043$r8$lambda$jmDd0kCJYd9cJpqUfbcDnj2d98(IosgramStatsSheet r0, TextView r1, View r2) {
        r0.lambda$addHero$11(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$pIMErkzAQL_IjaOjkZar4nFm2b0(IosgramStatsSheet r0) {
        r0.lambda$saveImage$7();
    }

    /* JADX INFO: renamed from: -$$Nest$fgetbackdrop, reason: not valid java name */
    static /* bridge */ /* synthetic */ Bitmap m4044$$Nest$fgetbackdrop(IosgramStatsSheet r0) {
        return r0.backdrop;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetcollector, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramDialogStats m4045$$Nest$fgetcollector(IosgramStatsSheet r0) {
        return r0.collector;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetwantServer, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m4046$$Nest$fgetwantServer(IosgramStatsSheet r0) {
        return r0.wantServer;
    }

    /* JADX INFO: renamed from: -$$Nest$fputloadingLocal, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4047$$Nest$fputloadingLocal(IosgramStatsSheet r0, boolean r1) {
        r0.loadingLocal = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$fputloadingServer, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4048$$Nest$fputloadingServer(IosgramStatsSheet r0, boolean r1) {
        r0.loadingServer = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$fputprogressCount, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4049$$Nest$fputprogressCount(IosgramStatsSheet r0, int r1) {
        r0.progressCount = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$fputresult, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4050$$Nest$fputresult(IosgramStatsSheet r0, IosgramDialogStats.Result r1) {
        r0.result = r1;
    }

    /* JADX INFO: renamed from: -$$Nest$mrebuild, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4051$$Nest$mrebuild(IosgramStatsSheet r0) {
        r0.rebuild();
    }

    /* JADX INFO: renamed from: -$$Nest$mrunServer, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4052$$Nest$mrunServer(IosgramStatsSheet r0, IosgramDialogStats r1) {
        r0.runServer(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$mupdateProgressText, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4053$$Nest$mupdateProgressText(IosgramStatsSheet r0) {
        r0.updateProgressText();
    }

    /* JADX INFO: renamed from: -$$Nest$sfgetJOBS, reason: not valid java name */
    static /* bridge */ /* synthetic */ HashMap m4054$$Nest$sfgetJOBS() {
        return JOBS;
    }

    static /* synthetic */ boolean lambda$new$1(View r0, MotionEvent r1) {
        return true;
    }

    protected boolean canDismissWithSwipe() {
        return false;
    }

    static {
        JOBS = new HashMap();
    }

    private String jobKey() {
        return this.account + "_" + this.dialogId;
    }

    public static boolean isLoading(int r2, long r3) {
        Job r4 = JOBS.get(r2 + "_" + r3);
        if (r4 != null) goto L5;
        return false;
    L5:
        if (r4.done == true) goto L10;
        return true;
    L10:
        return false;
    }

    public static boolean isDark() {
        return Theme.isCurrentThemeDark();
    }

    public static int textColor() {
        if (isDark() == false) goto L6;
        return -1;
    L6:
        return -16777216;
    }

    static int secondaryColor() {
        if (isDark() == false) goto L6;
        return -1712591883;
    L6:
        return -1724105661;
    }

    static int cardColor() {
        return IosgramExportSheet.cardColor();
    }

    static int sheetTint() {
        return IosgramExportSheet.sheetTint();
    }

    static int sheetOpaque() {
        if (isDark() == false) goto L6;
        return -14935010;
    L6:
        return -855305;
    }

    static int separatorColor() {
        if (isDark() == false) goto L6;
        return 1549030488;
    L6:
        return 1245461571;
    }

    static int partnerColor() {
        if (isDark() == false) goto L6;
        return -4236558;
    L6:
        return -5287202;
    }

    static int accent() {
        return IosColors.accent();
    }

    public static void show(BaseFragment r3, long r4) {
        if (r3 != null) goto L4;
        return;
    L4:
        if (r3.getParentActivity() == null) goto L8;
        IosgramConfig.prefs().edit().putBoolean("stats_opened", true).apply();
        r3.showDialog(new IosgramStatsSheet(r3, r4));
        return;
    }

    public static boolean wasOpened() {
        return IosgramConfig.prefs().getBoolean("stats_opened", false);
    }

    private IosgramStatsSheet(BaseFragment r21, long r22) {
        super(r21.getParentActivity(), false, r21.getResourceProvider());
        this.serverTotal = -1;
        this.fragment = r21;
        int r4 = r21.getCurrentAccount();
        this.account = r4;
        this.dialogId = r22;
        boolean r7 = DialogObject.isEncryptedDialog(r22);
        this.encrypted = r7;
        MessagesController r5 = MessagesController.getInstance(r4);
        if (r7 == false) goto L9;
        TLRPC.EncryptedChat r6 = r5.getEncryptedChat(Integer.valueOf(DialogObject.getEncryptedChatId(r22)));
        if (r6 == null) goto L7;
        TLRPC.User r8 = r5.getUser(Long.valueOf(r6.user_id));
    L8:
        this.user = r8;
    L10:
        Context r9 = getContext();
        this.backdrop = captureBackdrop(r21.getParentActivity());
        setDimBehindAlpha(92);
        fixNavigationBar(sheetOpaque());
        SheetView r2 = new SheetView(this, r9);
        this.sheet = r2;
        this.containerView = r2;
        FrameLayout r10 = new FrameLayout(r9);
        LinearLayout r11 = new LinearLayout(r9);
        r11.setOrientation(1);
        r11.setGravity(1);
        TextView r12 = new TextView(r9);
        IosFonts.textViewSetTypeface(r12, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r12, 1, 17.0f);
        r12.setTextColor(textColor());
        r12.setText(IosgramConfig.t("Статистика", "Statistics"));
        r12.setGravity(17);
        r11.addView(r12, LayoutHelper.createLinear(-2, -2, 1));
        TextView r13 = new TextView(r9);
        IosFonts.textViewSetTypeface(r13, IosFonts.regular());
        IosFonts.textViewSetTextSize(r13, 1, 13.0f);
        r13.setTextColor(secondaryColor());
        r13.setSingleLine(true);
        r13.setEllipsize(TextUtils.TruncateAt.END);
        if (r8 == null) goto L13;
        String r14 = UserObject.getUserName(r8);
    L14:
        r13.setText(r14);
        r13.setGravity(17);
        r11.addView(r13, LayoutHelper.createLinear(-2, -2, 1));
        r10.addView(r11, LayoutHelper.createFrame(-1, -2.0f, 17, 64.0f, 0.0f, 64.0f, 0.0f));
        CloseButton r15 = new CloseButton(r9);
        r15.setOnClickListener(new IosgramStatsSheet$$ExternalSyntheticLambda14(this));
        r15.setContentDescription(IosgramConfig.t("Закрыть", "Close"));
        r10.addView(r15, LayoutHelper.createFrame(44, 44.0f, 19, 14.0f, 0.0f, 0.0f, 0.0f));
        r10.setOnTouchListener(new IosgramStatsSheet$$ExternalSyntheticLambda15());
        View r16 = new View(r9);
        int r17 = IosgramExportSheet.edgeColor();
        r16.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{r17, (-788529153) & r17, 16777215 & r17}));
        r16.setClickable(false);
        r2.addView(r16, LayoutHelper.createFrame(-1, 104, 48));
        r2.addView(r10, LayoutHelper.createFrame(-1, 64.0f, 48, 0.0f, 6.0f, 0.0f, 0.0f));
        View r18 = new NestedScrollView(r9);
        this.scroll = r18;
        r18.setVerticalScrollBarEnabled(false);
        r18.setClipToPadding(false);
        r18.setPadding(0, AndroidUtilities.dp(70.0f), 0, AndroidUtilities.dp(28.0f));
        LinearLayout r19 = new LinearLayout(r9);
        this.content = r19;
        r19.setOrientation(1);
        r18.addView(this.content, new FrameLayout.LayoutParams(-1, -2));
        r2.addView(r18, 0, LayoutHelper.createFrame(-1, -1, 48));
        HashMap<String, Job> r1 = JOBS;
        Job r3 = r1.get(jobKey());
        if (r3 != null) goto L17;
    L25:
        r1.remove(jobKey());
        rebuild();
        start(false);
    L26:
        if (r7 == true) goto L29;
        requestServerTotal();
        return;
    L29:
        return;
    L17:
        if (r3.collector == null) goto L25;
        if (r3.collector.isCancelled() == true) goto L25;
        this.collector = r3.collector;
        this.result = r3.result;
        this.progressCount = r3.progress;
        this.loadingLocal = false;
        this.wantServer = true;
        if (r3.done == false) goto L23;
        r1.remove(jobKey());
        this.loadingServer = false;
    L24:
        rebuild();
        goto L26
    L23:
        r3.sheet = this;
        this.loadingServer = true;
        goto L24
    L13:
        r14 = "";
        goto L14
    L7:
        r8 = null;
        goto L8
    L9:
        r8 = r5.getUser(Long.valueOf(r22));
        this.user = r8;
        goto L10
    }

    private /* synthetic */ void lambda$new$0(View r1) {
        dismiss();
    }

    public void dismiss() {
        Job r0 = JOBS.get(jobKey());
        if (r0 != null) goto L5;
    L9:
        IosgramDialogStats r1 = this.collector;
        if (r1 == null) goto L12;
        r1.cancel();
    L12:
        super.dismiss();
        return;
    L5:
        if (r0.collector != this.collector) goto L9;
        if (r0.done == true) goto L9;
        r0.sheet = null;
        goto L12
    }

    public void dismissInternal() {
        super.dismissInternal();
        final Bitmap r0 = this.backdrop;
        if (r0 == null) goto L6;
        this.backdrop = null;
        Objects.requireNonNull(r0);
        AndroidUtilities.runOnUIThread(new IosgramStatsSheet$$ExternalSyntheticLambda4(r0), 500);
        return;
    }

    private void start(boolean r4) {
        IosgramDialogStats r0 = this.collector;
        if (r0 == null) goto L5;
        r0.cancel();
    L5:
        this.wantServer = r4;
        this.loadingLocal = true;
        this.loadingServer = false;
        this.progressCount = 0;
        this.result = null;
        rebuild();
        final IosgramDialogStats r5 = new IosgramDialogStats(this.account, this.dialogId);
        this.collector = r5;
        r5.runLocal(new AnonymousClass1(this, r5));
    }

    private void runServer(final IosgramDialogStats r4) {
        this.loadingServer = true;
        final Job r0 = new Job(null);
        r0.collector = r4;
        r0.sheet = this;
        r0.result = this.result;
        r0.progress = this.progressCount;
        JOBS.put(jobKey(), r0);
        final String r1 = jobKey();
        r4.runServer(new AnonymousClass2(this, r0, r4, r1));
    }

    private void loadServer() {
        if (this.encrypted == false) goto L5;
        return;
    L5:
        if (this.loadingServer == false) goto L7;
        return;
    L7:
        if (this.collector == null) goto L18;
        this.wantServer = true;
        if (this.loadingLocal == true) goto L19;
        IosgramDialogStats.Result r0 = this.result;
        if (r0 == null) goto L13;
        int r1 = r0.total;
    L14:
        this.progressCount = r1;
        runServer(this.collector);
        rebuild();
        return;
    L13:
        r1 = 0;
        goto L14
    L19:
        return;
    }

    private void requestServerTotal() {
        TLRPC.InputPeer r0 = MessagesController.getInstance(this.account).getInputPeer(this.dialogId);
        if (r0 != null) goto L5;
        return;
    L5:
        TLRPC.TL_messages_getHistory r1 = new TLRPC.TL_messages_getHistory();
        r1.peer = r0;
        r1.limit = 1;
        ConnectionsManager.getInstance(this.account).sendRequest(r1, new IosgramStatsSheet$$ExternalSyntheticLambda0(this));
    }

    private /* synthetic */ void lambda$requestServerTotal$3(final TLObject r1, TLRPC$TL_error r2) {
        AndroidUtilities.runOnUIThread(new IosgramStatsSheet$$ExternalSyntheticLambda3(this, r1));
    }

    private /* synthetic */ void lambda$requestServerTotal$2(TLObject r2) {
        if ((r2 instanceof TLRPC.TL_messages_messagesSlice) == false) goto L6;
        this.serverTotal = ((TLRPC.messages_Messages) r2).count;
    L9:
        if (this.serverTotal >= 0) goto L11;
        return;
    L11:
        if (this.result != null) goto L13;
        return;
    L13:
        if (this.loadingServer == true) goto L18;
        rebuild();
        return;
    L18:
        return;
    L6:
        if ((r2 instanceof TLRPC.messages_Messages) == false) goto L9;
        this.serverTotal = ((TLRPC.messages_Messages) r2).messages.size();
        goto L9
    }

    static Locale locale() {
        Locale r0 = LocaleController.getInstance().getCurrentLocale();
        if (r0 == null) goto L6;
        return r0;
    L6:
        return Locale.getDefault();
    }

    public static String formatNumber(long r3) {
        String r0 = NumberFormat.getIntegerInstance(locale()).format(r3);     // Catch: Exception -> L8
        if (IosgramConfig.isRussian() == false) goto L5;
        char r1 = ' ';
    L6:
        return r0.replace(',', r1);
    L5:
        r1 = ',';
    L9:
        return String.valueOf(r3);
    }

    static String plural(long r4, String r6, String r7, String r8) {
        long r5 = Math.abs(r4) % 100;
        long r2 = r5 % 10;
        if (r5 <= 10) goto L7;
        if (r5 >= 20) goto L7;
    L14:
        return r8;
    L7:
        if (r2 != 1) goto L10;
        return r6;
    L10:
        if (r2 < 2) goto L14;
        if (r2 > 4) goto L14;
        return r7;
    }

    static String count(long r2, String r4, String r5, String r6, String r7, String r8) {
        StringBuilder r0 = new StringBuilder();
        r0.append(formatNumber(r2));
        r0.append(" ");
        if (IosgramConfig.isRussian() == false) goto L6;
        r7 = plural(r2, r4, r5, r6);
    L8:
        r0.append(r7);
        return r0.toString();
    L6:
        if (r2 == 1) goto L8;
        r7 = r8;
        goto L8
    }

    static String duration(int r8) {
        if (r8 >= 0) goto L6;
        return "—";
    L6:
        if (r8 < 60) goto L8;
        int r9 = r8 / 60;
        if (r9 < 60) goto L12;
        int r3 = r9 / 60;
        int r10 = r9 % 60;
        String r5 = "";
        if (r3 >= 48) goto L20;
        StringBuilder r0 = new StringBuilder();
        r0.append(r3);
        r0.append(IosgramConfig.t(" ч", " h"));
        if (r10 <= 0) goto L18;
        r5 = " " + r10 + IosgramConfig.t(" мин", " min");
    L18:
        r0.append(r5);
        return r0.toString();
    L20:
        StringBuilder r11 = new StringBuilder();
        r11.append(r3 / 24);
        r11.append(IosgramConfig.t(" д", " d"));
        int r4 = r3 % 24;
        if (r4 <= 0) goto L23;
        r5 = " " + r4 + IosgramConfig.t(" ч", " h");
    L23:
        r11.append(r5);
        return r11.toString();
    L12:
        return r9 + IosgramConfig.t(" мин", " min");
    L8:
        return r8 + IosgramConfig.t(" с", " s");
    }

    static String date(long r4) {
        if (IosgramConfig.isRussian() == false) goto L5;
        String r1 = "d MMMM yyyy";
    L7:
        return new SimpleDateFormat(r1, locale()).format(new Date(r4 * 1000));
    L5:
        r1 = "MMMM d, yyyy";
        goto L7
    }

    static String dayDate(int r6) {
        if (IosgramConfig.isRussian() == false) goto L5;
        String r1 = "d MMMM yyyy";
    L6:
        SimpleDateFormat r0 = new SimpleDateFormat(r1, locale());
        r0.setTimeZone(DesugarTimeZone.getTimeZone("UTC"));
        return r0.format(new Date(((long) r6) * 86400000));
    L5:
        r1 = "MMMM d, yyyy";
        goto L6
    }

    private String partnerName() {
        TLRPC.User r3 = this.user;
        if (r3 == null) goto L5;
        String r4 = UserObject.getFirstName(r3);
        if (TextUtils.isEmpty(r4) == true) goto L9;
        return r4;
    L9:
        return IosgramConfig.t("Собеседник", "Them");
    L5:
        return IosgramConfig.t("Собеседник", "Them");
    }

    private void rebuild() {
        this.content.removeAllViews();
        this.heroProgressText = null;
        addHero();
        IosgramDialogStats.Result r0 = this.result;
        if (r0 != null) goto L6;
        return;
    L6:
        if (r0.total == 0) goto L8;
    L11:
        addWho(r0);
        addHours(r0);
        addWeekdays(r0);
        addMonths(r0);
        addStreaks(r0);
        addReplies(r0);
        addMedia(r0);
        addWords(r0);
        addEmoji(r0);
        addStickers(r0);
        addShare(r0);
        addFooter(IosgramConfig.t("Статистика считается на этом устройстве по сообщениям из кэша (и по истории, загруженной с сервера, если вы её загрузили). Никакие данные никуда не отправляются.", "Statistics are computed on this device from cached messages (and from the history loaded from the server, if you loaded it). No data is sent anywhere."));
        return;
    L8:
        if (r0.calls != 0) goto L11;
        addFooter(IosgramConfig.t("В кэше на устройстве нет сообщений этого чата. Загрузите историю с сервера, чтобы посчитать статистику.", "There are no cached messages for this chat on the device. Load the history from the server to compute the statistics."));
    }

    private void addShare(final IosgramDialogStats.Result r11) {
        addHeader(IosgramConfig.t("Поделиться", "Share"));
        LinearLayout r0 = new LinearLayout(getContext());
        int r1 = 0;
        r0.setOrientation(0);
        r0.addView(shareTile(R$drawable.msg_gallery, IosgramConfig.t("Картинкой", "Image"), new IosgramStatsSheet$$ExternalSyntheticLambda20(this)), LayoutHelper.createLinear(0, 64, 1.0f, 0, 0, 4, 0));
        View r12 = shareTile(R$drawable.msg_copy, IosgramConfig.t("Текстом", "Text"), new IosgramStatsSheet$$ExternalSyntheticLambda21(this, r11));
        if (IosgramWrappedSheet.isWrappedSeason() == false) goto L5;
        r1 = 4;
    L5:
        r0.addView(r12, LayoutHelper.createLinear(0, 64, 1.0f, 4, 0, r1, 0));
        if (IosgramWrappedSheet.isWrappedSeason() == false) goto L8;
        r0.addView(shareTile(R$drawable.msg_stats, IosgramConfig.t("Итоги года", "Wrapped"), new IosgramStatsSheet$$ExternalSyntheticLambda22(this)), LayoutHelper.createLinear(0, 64, 1.0f, 4, 0, 0, 0));
    L8:
        this.content.addView(r0, LayoutHelper.createLinear(-1, -2, 16.0f, 0.0f, 16.0f, 0.0f));
    }

    private /* synthetic */ void lambda$addShare$4(IosgramDialogStats.Result r1) {
        copyText(r1);
    }

    private /* synthetic */ void lambda$addShare$5() {
        new IosgramWrappedSheet(getContext(), this.account).show();
    }

    private View shareTile(int r13, CharSequence r14, final Runnable r15) {
        LinearLayout r0 = new LinearLayout(getContext());
        r0.setOrientation(1);
        r0.setGravity(17);
        GradientDrawable r2 = new GradientDrawable();
        r2.setColor(cardColor());
        r2.setCornerRadius(AndroidUtilities.dp(14.0f));
        Drawable[] r4 = new Drawable[2];
        r4[0] = r2;
        if (isDark() == false) goto L5;
        int r3 = 536870911;
    L6:
        r4[1] = Theme.createRadSelectorDrawable(r3, 14, 14);
        r0.setBackground(new LayerDrawable(r4));
        ImageView r5 = new ImageView(getContext());
        r5.setImageResource(r13);
        r5.setColorFilter(new PorterDuffColorFilter(accent(), PorterDuff.Mode.SRC_IN));
        r0.addView(r5, LayoutHelper.createLinear(26, 26, 1, 0, 0, 0, 3));
        TextView r12 = text(12.0f, IosFonts.medium(), accent());
        r12.setText(r14);
        r0.addView(r12, LayoutHelper.createLinear(-2, -2, 1));
        r0.setOnClickListener(new IosgramStatsSheet$$ExternalSyntheticLambda11(r15));
        return r0;
    L5:
        r3 = 335544320;
        goto L6
    }

    static /* synthetic */ void lambda$shareTile$6(Runnable r0, View r1) {
        r0.run();
    }

    private void copyText(IosgramDialogStats.Result r10) {
        StringBuilder r0 = new StringBuilder();
        int r1 = Math.max(1, r10.mine + r10.theirs);
        r0.append(IosgramConfig.t("Статистика чата", "Chat statistics"));
        if (this.user == null) goto L5;
        String r2 = " — " + UserObject.getUserName(this.user);
    L6:
        r0.append(r2);
        r0.append('\n');
        if (r10.firstDate <= 0) goto L9;
        r0.append(IosgramConfig.t("С ", "Since "));
        r0.append(date(r10.firstDate));
        r0.append('\n');
    L9:
        r0.append(IosgramConfig.t("Сообщений: ", "Messages: "));
        r0.append(formatNumber(r10.total));
        r0.append('\n');
        r0.append(IosgramConfig.t("Вы: ", "You: "));
        r0.append(formatNumber(r10.mine));
        r0.append(" (");
        float r3 = r1;
        r0.append(Math.round((r10.mine * 100.0f) / r3));
        r0.append("%)\n");
        r0.append(partnerName());
        r0.append(": ");
        r0.append(formatNumber(r10.theirs));
        r0.append(" (");
        r0.append(100 - Math.round((r10.mine * 100.0f) / r3));
        r0.append("%)\n");
        r0.append(IosgramConfig.t("Слова: ", "Words: "));
        r0.append(formatNumber(r10.wordsMine));
        r0.append(" / ");
        r0.append(formatNumber(r10.wordsTheirs));
        r0.append('\n');
        r0.append(IosgramConfig.t("Символы: ", "Characters: "));
        r0.append(formatNumber(r10.charsMine));
        r0.append(" / ");
        r0.append(formatNumber(r10.charsTheirs));
        r0.append('\n');
        r0.append(IosgramConfig.t("Фото / видео / голосовые / кружки / стикеры: ", "Photos / videos / voice / round / stickers: "));
        r0.append(r10.photos);
        r0.append(" / ");
        r0.append(r10.videos);
        r0.append(" / ");
        r0.append(r10.voices);
        r0.append(" / ");
        r0.append(r10.rounds);
        r0.append(" / ");
        r0.append(r10.stickers);
        r0.append('\n');
        if (r10.calls <= 0) goto L13;
        r0.append(IosgramConfig.t("Звонков: ", "Calls: "));
        r0.append(r10.calls);
        r0.append('\n');
    L13:
        if (r10.activeDays <= 0) goto L15;
        r0.append(IosgramConfig.t("Активных дней: ", "Active days: "));
        r0.append(r10.activeDays);
        r0.append(IosgramConfig.t(", серия подряд: ", ", longest streak: "));
        r0.append(r10.longestStreak);
        r0.append('\n');
    L15:
        int r5 = 0;
        if (r10.topWords.isEmpty() == true) goto L26;
        r0.append(IosgramConfig.t("Частые слова: ", "Top words: "));
        int r4 = 0;
    L19:
        if (r4 >= Math.min(10, r10.topWords.size())) goto L24;
        if (r4 != 0) goto L22;
        String r6 = "";
    L23:
        r0.append(r6);
        r0.append(r10.topWords.get(r4).getKey());
        r0.append(" ");
        r0.append(r10.topWords.get(r4).getValue());
        r4 = r4 + 1;
        goto L19
    L22:
        r6 = ", ";
        goto L23
    L24:
        r0.append('\n');
    L26:
        if (r10.topEmoji.isEmpty() == true) goto L32;
        r0.append(IosgramConfig.t("Эмодзи: ", "Emoji: "));
    L29:
        if (r5 >= Math.min(10, r10.topEmoji.size())) goto L31;
        r0.append(r10.topEmoji.get(r5).getKey());
        r0.append(" ");
        r0.append(r10.topEmoji.get(r5).getValue());
        r0.append("  ");
        r5 = r5 + 1;
        goto L29
    L31:
        r0.append('\n');
    L32:
        r0.append("— iOSgram");
        AndroidUtilities.addToClipboard(r0.toString());
        bulletin(R$raw.copy, IosgramConfig.t("Статистика скопирована", "Statistics copied"));
        return;
    L5:
        r2 = "";
        goto L6
    }

    private void saveImage() {
        IosgramDialogStats.Result r1 = this.result;
        if (r1 == null) goto L38;
        LinearLayout r2 = this.content;
        Bitmap r3 = null;
        LinearLayout r4 = composeBalancedPoster(r1);     // Catch: Throwable -> L19
        int r5 = AndroidUtilities.dp(680.0f);     // Catch: Throwable -> L19
        r4.measure(View.MeasureSpec.makeMeasureSpec(r5, 1073741824), 0);     // Catch: Throwable -> L19
        r4.layout(0, 0, r4.getMeasuredWidth(), r4.getMeasuredHeight());     // Catch: Throwable -> L19
        IosgramStatsCharts.AnimatedChart.finishAll(r4);     // Catch: Throwable -> L19
        float r6 = 1600.0f / r5;     // Catch: Throwable -> L19
        r3 = Bitmap.createBitmap(1600, Math.max(1, Math.round(r4.getMeasuredHeight() * r6)), Bitmap.Config.ARGB_8888);     // Catch: Throwable -> L19
        Canvas r7 = new Canvas(r3);     // Catch: Throwable -> L19
        r7.drawColor(sheetOpaque());     // Catch: Throwable -> L19
        r7.scale(r6, r6);     // Catch: Throwable -> L19
        r4.draw(r7);     // Catch: Throwable -> L19
        File r8 = new File(AndroidUtilities.getCacheDir(), "iosgram_stats_" + System.currentTimeMillis() + ".png");     // Catch: Throwable -> L19
        FileOutputStream r9 = new FileOutputStream(r8);     // Catch: Throwable -> L19
        r3.compress(Bitmap.CompressFormat.PNG, 100, r9);     // Catch: Throwable -> L12
        r9.close();     // Catch: Throwable -> L19
        MediaController.saveFile(r8.getAbsolutePath(), getContext(), 0, null, "image/png", new IosgramStatsSheet$$ExternalSyntheticLambda6(this));     // Catch: Throwable -> L19
        this.content = r2;
        if (r3 == null) goto L39;
        r3.recycle();
        return;
    L39:
        return;
    L12:
        th = move-exception;
        r9.close();     // Catch: Throwable -> L16
    L37:
        throw th;     // Catch: Throwable -> L19
    L16:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L19
        throw th;     // Catch: Throwable -> L19
    L19:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L25
        this.content = r2;
        if (r3 == null) goto L40;
        r3.recycle();
        return;
    L40:
        return;
    L25:
        th = move-exception;
        this.content = r2;
        if (r3 == null) goto L29;
        r3.recycle();
    L29:
        throw th;
    }

    private /* synthetic */ void lambda$saveImage$7() {
        bulletin(R$raw.ic_save_to_gallery, IosgramConfig.t("Сохранено в галерею", "Saved to Gallery"));
    }

    private /* synthetic */ void lambda$saveImage$8(Uri r1) {
        AndroidUtilities.runOnUIThread(new IosgramStatsSheet$$ExternalSyntheticLambda16(this));
    }

    private View posterAvatar(BackupImageView r7, TLRPC.User r8, final int r9, int r10) {
        if (r7 == null) goto L4;
        Bitmap r11 = r7.getImageReceiver().getBitmap();
    L5:
        final Bitmap r4 = r11;
        final AvatarDrawable r5 = new AvatarDrawable();
        if (r8 == null) goto L8;
        r5.setInfo(this.account, r8);
    L8:
        final Context r2 = getContext();
        return new AnonymousClass3(this, r2, r9, r4, r5);
    L4:
        r11 = null;
        goto L5
    }

    private LinearLayout composeBalancedPoster(IosgramDialogStats.Result r38) {
        Context r3 = getContext();
        LinearLayout r8 = this.content;
        LinearLayout r9 = new LinearLayout(r3);
        r9.setOrientation(1);
        r9.setPadding(AndroidUtilities.dp(20.0f), AndroidUtilities.dp(20.0f), AndroidUtilities.dp(20.0f), AndroidUtilities.dp(16.0f));
        TextView r2 = text(14.0f, IosFonts.bold(), secondaryColor());
        r2.setAllCaps(true);
        r2.setGravity(17);
        r2.setText(IosgramConfig.t("Статистика: ", "Chat Statistics: ") + partnerName());
        r9.addView(r2, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 12.0f));
        LinearLayout r14 = new LinearLayout(r3);
        boolean r15 = false;
        r14.setOrientation(0);
        LinearLayout r4 = new LinearLayout(r3);
        r4.setOrientation(1);
        LinearLayout r5 = new LinearLayout(r3);
        r5.setOrientation(1);
        this.content = r4;
        TLRPC.User r16 = UserConfig.getInstance(this.account).getCurrentUser();
        int r6 = Math.max(1, r38.mine + r38.theirs);
        if ((r38.mine + r38.theirs) <= 0) goto L5;
        int r17 = Math.round((r38.mine * 100.0f) / r6);
    L6:
        LinearLayout r7 = card(true);
        float r18 = 10.0f;
        ((LinearLayout.LayoutParams) r7.getLayoutParams()).setMargins(0, 0, 0, AndroidUtilities.dp(10.0f));
        float r20 = 14.0f;
        r7.setPadding(AndroidUtilities.dp(14.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(14.0f), AndroidUtilities.dp(14.0f));
        LinearLayout r11 = new LinearLayout(r3);
        r11.setGravity(16);
        int r10 = 0;
    L8:
        if (r10 >= 3) goto L43;
        LinearLayout r12 = r4;
        if (r10 != 1) goto L12;
        LinearLayout r26 = r7;
        LinearLayout r25 = r5;
        int r24 = r10;
        IosgramStatsCharts.Donut r13 = new IosgramStatsCharts.Donut(r3, r38.mine, r38.theirs, accent(), partnerColor());
        r13.showCenter = r15;
        r11.addView(r13, LayoutHelper.createLinear(104, 104, 16, 4, 0, 4, 0));
        float r19 = r20;
    L42:
        r10 = r24 + 1;
        r20 = r19;
        r4 = r12;
        r5 = r25;
        r7 = r26;
        r15 = false;
        goto L8
    L12:
        r25 = r5;
        r26 = r7;
        r24 = r10;
        if (r24 != 0) goto L15;
        boolean r21 = true;
    L16:
        LinearLayout r22 = new LinearLayout(r3);
        r22.setOrientation(1);
        r22.setGravity(1);
        if (r21 == false) goto L19;
        BackupImageView r23 = this.avatarMine;
        int r27 = accent();
        TLRPC.User r110 = r16;
    L20:
        r22.addView(posterAvatar(r23, r110, r27, 48), LayoutHelper.createLinear(48, 48, 1, 0, 0, 0, 5));
        TextView r28 = text(12.5f, IosFonts.regular(), secondaryColor());
        r28.setSingleLine(true);
        r28.setEllipsize(TextUtils.TruncateAt.END);
        r28.setGravity(17);
        if (r21 == false) goto L25;
        if (r16 == null) goto L24;
        String r29 = UserObject.getFirstName(r16);
    L26:
        r28.setText(r29);
        r22.addView(r28, LayoutHelper.createLinear(-1, -2));
        TextView r30 = text(18.0f, IosFonts.semibold(), textColor());
        r30.setGravity(17);
        if (r21 == false) goto L29;
        int r31 = r38.mine;
    L30:
        r30.setText(formatNumber(r31));
        r22.addView(r30, LayoutHelper.createLinear(-1, -2));
        Typeface r32 = IosFonts.semibold();
        if (r21 == false) goto L33;
        int r33 = accent();
    L34:
        r19 = r20;
        TextView r34 = text(r19, r32, r33);
        r34.setGravity(17);
        StringBuilder r35 = new StringBuilder();
        if (r21 == false) goto L38;
        int r36 = r17;
    L41:
        r35.append(r36);
        r35.append("%");
        r34.setText(r35.toString());
        r22.addView(r34, LayoutHelper.createLinear(-1, -2));
        r11.addView(r22, LayoutHelper.createLinear(0, -2, 1.0f, 16));
        goto L42
    L38:
        if ((r38.mine + r38.theirs) <= 0) goto L40;
        r36 = 100 - r17;
        goto L41
    L40:
        r36 = 0;
        goto L41
    L33:
        r33 = partnerColor();
        goto L34
    L29:
        r31 = r38.theirs;
        goto L30
    L24:
        r29 = IosgramConfig.t("Вы", "You");
        goto L26
    L25:
        r29 = partnerName();
        goto L26
    L19:
        r23 = this.avatarTheirs;
        r110 = this.user;
        r27 = partnerColor();
        goto L20
    L15:
        r21 = r15;
        goto L16
    L43:
        LinearLayout r210 = r5;
        LinearLayout r211 = r7;
        View r37 = r4;
        r211.addView(r11, LayoutHelper.createLinear(-1, -2));
        TextView r39 = text(22.0f, IosFonts.bold(), textColor());
        r39.setGravity(17);
        r39.setText(count(r38.total, "сообщение", "сообщения", "сообщений", "message", "messages"));
        r211.addView(r39, LayoutHelper.createLinear(-1, -2, 0.0f, 12.0f, 0.0f, 0.0f));
        if (r38.firstDate <= 0) goto L47;
        TextView r40 = text(13.0f, IosFonts.regular(), secondaryColor());
        r40.setGravity(17);
        r40.setText(IosgramConfig.t("с ", "since ") + date(r38.firstDate));
        r211.addView(r40, LayoutHelper.createLinear(-1, -2, 0.0f, 2.0f, 0.0f, 0.0f));
    L47:
        LinearLayout r41 = card(true);
        ((LinearLayout.LayoutParams) r41.getLayoutParams()).setMargins(0, 0, 0, 0);
        TextView r42 = text(13.0f, IosFonts.semibold(), secondaryColor());
        r42.setText(IosgramConfig.t("Медиа и вложения", "Media Breakdown"));
        r41.addView(r42, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 6.0f));
        TextView r43 = text(14.5f, IosFonts.medium(), textColor());
        r43.setText(IosgramConfig.t("Фото: ", "Photos: ") + formatNumber(r38.photos) + ",  " + IosgramConfig.t("Видео: ", "Videos: ") + formatNumber(r38.videos) + "\n" + IosgramConfig.t("ГС: ", "Voice: ") + formatNumber(r38.voices) + ",  " + IosgramConfig.t("Кружки: ", "Video notes: ") + formatNumber(r38.rounds) + ",  " + IosgramConfig.t("Стикеры: ", "Stickers: ") + formatNumber(r38.stickers));
        r41.addView(r43);
        this.content = r210;
        int r44 = 0;
        int r45 = 0;
    L49:
        if (r44 >= 24) goto L54;
        if (r38.byHour[r44] <= r38.byHour[r45]) goto L53;
        r45 = r44;
    L53:
        r44 = r44 + 1;
        goto L49
    L54:
        int r46 = 2;
        String[][] r47 = {new String[]{IosgramConfig.t("Слов всего", "Total words"), formatNumber(r38.wordsMine + r38.wordsTheirs)}, new String[]{IosgramConfig.t("Пиковый час", "Peak hour"), String.format(Locale.US, "%02d:00", new Object[]{Integer.valueOf(r45)})}, new String[]{IosgramConfig.t("Активных дней", "Active days"), formatNumber(r38.activeDays)}, new String[]{IosgramConfig.t("Лучшая серия", "Longest streak"), count(r38.longestStreak, "день", "дня", "дней", "day", "days")}};
        int r48 = 0;
    L55:
        float r49 = 12.0f;
        if (r48 >= r46) goto L69;
        LinearLayout r111 = new LinearLayout(r3);
        int r112 = 0;
    L58:
        if (r112 >= r46) goto L67;
        String[] r113 = r47[(r48 << 1) + r112];
        LinearLayout r114 = new LinearLayout(r3);
        r114.setOrientation(1);
        r114.setGravity(17);
        float r212 = r49;
        r114.setPadding(AndroidUtilities.dp(8.0f), AndroidUtilities.dp(r49), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(r212));
        GradientDrawable r50 = new GradientDrawable();
        r50.setColor(cardColor());
        r50.setCornerRadius(AndroidUtilities.dp(16.0f));
        r114.setBackground(r50);
        TextView r51 = text(18.0f, IosFonts.semibold(), textColor());
        r51.setText(r113[1]);
        r51.setSingleLine(true);
        r114.addView(r51, LayoutHelper.createLinear(-2, -2, 1));
        TextView r52 = text(r212, IosFonts.regular(), secondaryColor());
        r52.setText(r113[0]);
        r52.setSingleLine(true);
        r114.addView(r52, LayoutHelper.createLinear(-2, -2, 1));
        if (r112 != 0) goto L62;
        int r310 = 0;
    L63:
        if (r112 != 0) goto L65;
        int r311 = 5;
    L66:
        r111.addView(r114, LayoutHelper.createLinear(0, -2, 1.0f, r310, 0, r311, 0));
        r112 = r112 + 1;
        r46 = 2;
        r49 = 12.0f;
        goto L58
    L65:
        r311 = 0;
        goto L66
    L62:
        r310 = 5;
        goto L63
    L67:
        r210.addView(r111, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 10.0f));
        r48 = r48 + 1;
        r46 = 2;
        goto L55
    L69:
        if (r38.topWords.isEmpty() == true) goto L71;
    L72:
        LinearLayout r53 = card(true);
        ((LinearLayout.LayoutParams) r53.getLayoutParams()).setMargins(0, 0, 0, 0);
        if (r38.topWords.isEmpty() == true) goto L86;
        TextView r54 = text(13.0f, IosFonts.semibold(), secondaryColor());
        r54.setText(IosgramConfig.t("Частые слова", "Top words"));
        r53.addView(r54);
        StringBuilder r55 = new StringBuilder();
        int r56 = 0;
    L76:
        if (r56 >= Math.min(8, r38.topWords.size())) goto L81;
        if (r56 != 0) goto L79;
        String r57 = "";
    L80:
        r55.append(r57);
        r55.append(r38.topWords.get(r56).getKey());
        r56 = r56 + 1;
        goto L76
    L79:
        r57 = ", ";
        goto L80
    L81:
        TextView r58 = text(15.0f, IosFonts.semibold(), textColor());
        r58.setText(r55);
        if (r38.topEmoji.isEmpty() == false) goto L84;
        r18 = 0.0f;
    L84:
        r53.addView(r58, LayoutHelper.createLinear(-1, -2, 0.0f, 3.0f, 0.0f, r18));
    L86:
        if (r38.topEmoji.isEmpty() == true) goto L92;
        TextView r59 = text(13.0f, IosFonts.semibold(), secondaryColor());
        r59.setText(IosgramConfig.t("Любимые эмодзи", "Top emoji"));
        r53.addView(r59);
        StringBuilder r60 = new StringBuilder();
        int r61 = 0;
    L89:
        if (r61 >= Math.min(8, r38.topEmoji.size())) goto L91;
        r60.append(r38.topEmoji.get(r61).getKey());
        r60.append(' ');
        r61 = r61 + 1;
        goto L89
    L91:
        TextView r1 = text(22.0f, IosFonts.regular(), textColor());
        r1.setText(Emoji.replaceEmoji(r60.toString().trim(), r1.getPaint().getFontMetricsInt(), false));
        r53.addView(r1, LayoutHelper.createLinear(-1, -2, 0.0f, 3.0f, 0.0f, 0.0f));
    L92:
        this.content = r8;
        r14.addView(r37, LayoutHelper.createLinear(0, -2, 1.0f, 0, 0, 7, 0));
        r14.addView(r210, LayoutHelper.createLinear(0, -2, 1.0f, 7, 0, 0, 0));
        r9.addView(r14, LayoutHelper.createLinear(-1, -2));
        TextView r0 = text(12.0f, IosFonts.semibold(), secondaryColor());
        r0.setGravity(17);
        r0.setText("iOSgram");
        r9.addView(r0, LayoutHelper.createLinear(-1, -2, 0.0f, 12.0f, 0.0f, 0.0f));
        return r9;
    L71:
        if (r38.topEmoji.isEmpty() == true) goto L92;
    L5:
        r17 = 0;
        goto L6
    }

    private void composePoster(IosgramDialogStats.Result r29) {
        TLRPC.User r2 = UserConfig.getInstance(this.account).getCurrentUser();
        int r3 = Math.max(1, r29.mine + r29.theirs);
        boolean r6 = false;
        if ((r29.mine + r29.theirs) <= 0) goto L5;
        int r4 = Math.round((r29.mine * 100.0f) / r3);
    L6:
        TextView r5 = text(13.0f, IosFonts.semibold(), secondaryColor());
        r5.setAllCaps(true);
        r5.setGravity(17);
        r5.setText(IosgramConfig.t("Статистика чата", "Chat statistics"));
        this.content.addView(r5, LayoutHelper.createLinear(-1, -2, 16.0f, 0.0f, 16.0f, 10.0f));
        LinearLayout r7 = card(true);
        r7.setPadding(AndroidUtilities.dp(12.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(14.0f));
        LinearLayout r10 = new LinearLayout(getContext());
        r10.setGravity(16);
        int r13 = 0;
    L8:
        if (r13 >= 3) goto L41;
        if (r13 != 1) goto L11;
        IosgramStatsCharts.Donut r16 = new IosgramStatsCharts.Donut(getContext(), r29.mine, r29.theirs, accent(), partnerColor());
        r16.showCenter = r6;
        r10.addView(r16, LayoutHelper.createLinear(112, 112, 16, 4, 0, 4, 0));
    L40:
        r13 = r13 + 1;
        r6 = false;
        goto L8
    L11:
        if (r13 != 0) goto L13;
        boolean r15 = true;
    L14:
        LinearLayout r14 = new LinearLayout(getContext());
        r14.setOrientation(1);
        r14.setGravity(1);
        if (r15 == false) goto L17;
        BackupImageView r8 = this.avatarMine;
        TLRPC.User r12 = r2;
        int r9 = accent();
    L18:
        r14.addView(posterAvatar(r8, r12, r9, 52), LayoutHelper.createLinear(52, 52, 1, 0, 0, 0, 6));
        TextView r11 = text(13.0f, IosFonts.regular(), secondaryColor());
        r11.setSingleLine(true);
        r11.setEllipsize(TextUtils.TruncateAt.END);
        r11.setGravity(17);
        if (r15 == false) goto L23;
        if (r2 == null) goto L22;
        String r17 = UserObject.getFirstName(r2);
    L24:
        r11.setText(r17);
        r14.addView(r11, LayoutHelper.createLinear(-1, -2));
        TextView r18 = text(20.0f, IosFonts.semibold(), textColor());
        r18.setGravity(17);
        if (r15 == false) goto L27;
        int r19 = r29.mine;
    L28:
        r18.setText(formatNumber(r19));
        r14.addView(r18, LayoutHelper.createLinear(-1, -2));
        Typeface r20 = IosFonts.semibold();
        if (r15 == false) goto L31;
        int r21 = accent();
    L32:
        TextView r22 = text(15.0f, r20, r21);
        r22.setGravity(17);
        StringBuilder r23 = new StringBuilder();
        if (r15 == false) goto L36;
        int r110 = r4;
    L39:
        r23.append(r110);
        r23.append("%");
        r22.setText(r23.toString());
        r14.addView(r22, LayoutHelper.createLinear(-1, -2));
        r10.addView(r14, LayoutHelper.createLinear(0, -2, 1.0f, 16));
        goto L40
    L36:
        if ((r29.mine + r29.theirs) <= 0) goto L38;
        r110 = 100 - r4;
        goto L39
    L38:
        r110 = 0;
        goto L39
    L31:
        r21 = partnerColor();
        goto L32
    L27:
        r19 = r29.theirs;
        goto L28
    L22:
        r17 = IosgramConfig.t("Вы", "You");
        goto L24
    L23:
        r17 = partnerName();
        goto L24
    L17:
        r8 = this.avatarTheirs;
        r12 = this.user;
        r9 = partnerColor();
        goto L18
    L13:
        r15 = r6;
        goto L14
    L41:
        r7.addView(r10, LayoutHelper.createLinear(-1, -2));
        TextView r24 = text(24.0f, IosFonts.bold(), textColor());
        r24.setGravity(17);
        r24.setText(count(r29.total, "сообщение", "сообщения", "сообщений", "message", "messages"));
        r7.addView(r24, LayoutHelper.createLinear(-1, -2, 0.0f, 14.0f, 0.0f, 0.0f));
        if (r29.firstDate <= 0) goto L44;
        TextView r25 = text(14.0f, IosFonts.regular(), secondaryColor());
        r25.setGravity(17);
        r25.setText(IosgramConfig.t("с ", "since ") + date(r29.firstDate));
        r7.addView(r25, LayoutHelper.createLinear(-1, -2, 0.0f, 2.0f, 0.0f, 0.0f));
    L44:
        int r26 = 2;
        String[][] r111 = {new String[]{IosgramConfig.t("Слов", "Words"), formatNumber(r29.wordsMine + r29.wordsTheirs)}, new String[]{IosgramConfig.t("Медиа", "Media"), formatNumber(((((r29.photos + r29.videos) + r29.voices) + r29.rounds) + r29.stickers) + r29.gifs)}, new String[]{IosgramConfig.t("Дней с перепиской", "Active days"), formatNumber(r29.activeDays)}, new String[]{IosgramConfig.t("Лучшая серия", "Longest streak"), count(r29.longestStreak, "день", "дня", "дней", "day", "days")}};
        int r27 = 0;
    L45:
        float r28 = 10.0f;
        if (r27 >= r26) goto L59;
        LinearLayout r30 = new LinearLayout(getContext());
        int r112 = 0;
    L48:
        if (r112 >= r26) goto L57;
        String[] r113 = r111[(r27 << 1) + r112];
        LinearLayout r114 = new LinearLayout(getContext());
        r114.setOrientation(1);
        r114.setGravity(17);
        float r115 = r28;
        r114.setPadding(AndroidUtilities.dp(8.0f), AndroidUtilities.dp(r28), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(r115));
        GradientDrawable r31 = new GradientDrawable();
        r31.setColor(cardColor());
        r31.setCornerRadius(AndroidUtilities.dp(18.0f));
        r114.setBackground(r31);
        TextView r32 = text(19.0f, IosFonts.semibold(), textColor());
        r32.setText(r113[1]);
        r32.setSingleLine(true);
        r114.addView(r32, LayoutHelper.createLinear(-2, -2, 1));
        TextView r33 = text(12.0f, IosFonts.regular(), secondaryColor());
        r33.setText(r113[0]);
        r33.setSingleLine(true);
        r114.addView(r33, LayoutHelper.createLinear(-2, -2, 1));
        if (r112 != 0) goto L52;
        int r210 = 0;
    L53:
        if (r112 != 0) goto L55;
        int r211 = 5;
    L56:
        r30.addView(r114, LayoutHelper.createLinear(0, -2, 1.0f, r210, 0, r211, 0));
        r112 = r112 + 1;
        r28 = r115;
        r26 = 2;
        goto L48
    L55:
        r211 = 0;
        goto L56
    L52:
        r210 = 5;
        goto L53
    L57:
        this.content.addView(r30, LayoutHelper.createLinear(-1, -2, 16.0f, 10.0f, 16.0f, 0.0f));
        r27 = r27 + 1;
        r26 = 2;
        goto L45
    L59:
        if (r29.topWords.isEmpty() == true) goto L61;
    L62:
        LinearLayout r34 = card(true);
        ((LinearLayout.LayoutParams) r34.getLayoutParams()).topMargin = AndroidUtilities.dp(10.0f);
        if (r29.topWords.isEmpty() == true) goto L77;
        TextView r35 = text(13.0f, IosFonts.regular(), secondaryColor());
        r35.setText(IosgramConfig.t("Частые слова", "Top words"));
        r34.addView(r35);
        StringBuilder r36 = new StringBuilder();
        int r37 = 0;
    L66:
        if (r37 >= Math.min(6, r29.topWords.size())) goto L71;
        if (r37 != 0) goto L69;
        String r38 = "";
    L70:
        r36.append(r38);
        r36.append(r29.topWords.get(r37).getKey());
        r37 = r37 + 1;
        goto L66
    L69:
        r38 = ", ";
        goto L70
    L71:
        TextView r39 = text(16.0f, IosFonts.semibold(), textColor());
        r39.setText(r36);
        if (r29.topEmoji.isEmpty() == false) goto L74;
        float r116 = 0.0f;
    L75:
        r34.addView(r39, LayoutHelper.createLinear(-1, -2, 0.0f, 2.0f, 0.0f, r116));
        goto L77
    L74:
        r116 = 10.0f;
    L77:
        if (r29.topEmoji.isEmpty() == true) goto L83;
        TextView r40 = text(13.0f, IosFonts.regular(), secondaryColor());
        r40.setText(IosgramConfig.t("Эмодзи", "Emoji"));
        r34.addView(r40);
        StringBuilder r41 = new StringBuilder();
        int r42 = 0;
    L80:
        if (r42 >= Math.min(8, r29.topEmoji.size())) goto L82;
        r41.append(r29.topEmoji.get(r42).getKey());
        r41.append(' ');
        r42 = r42 + 1;
        goto L80
    L82:
        TextView r1 = text(24.0f, IosFonts.regular(), textColor());
        r1.setText(Emoji.replaceEmoji(r41.toString().trim(), r1.getPaint().getFontMetricsInt(), false));
        r34.addView(r1, LayoutHelper.createLinear(-1, -2, 0.0f, 2.0f, 0.0f, 0.0f));
    L83:
        TextView r43 = text(12.0f, IosFonts.regular(), secondaryColor());
        r43.setGravity(17);
        r43.setText("iOSgram");
        this.content.addView(r43, LayoutHelper.createLinear(-1, -2, 16.0f, 12.0f, 16.0f, 0.0f));
        return;
    L61:
        if (r29.topEmoji.isEmpty() == true) goto L83;
    L5:
        r4 = 0;
        goto L6
    }

    private void bulletin(int r2, String r3) {
        BulletinFactory.of(this.sheet, this.resourcesProvider).createSimpleBulletin(r2, r3).show();     // Catch: Throwable -> L4
        return;
    }

    private LinearLayout card(boolean r8) {
        LinearLayout r0 = new LinearLayout(getContext());
        r0.setOrientation(1);
        GradientDrawable r2 = new GradientDrawable();
        r2.setColor(cardColor());
        r2.setCornerRadius(AndroidUtilities.dp(26.0f));
        r0.setBackground(r2);
        if (r8 == false) goto L5;
        r0.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(14.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(14.0f));
    L5:
        r0.setClipToOutline(true);
        r0.setOutlineProvider(new AnonymousClass4(this));
        this.content.addView(r0, LayoutHelper.createLinear(-1, -2, 16.0f, 0.0f, 16.0f, 0.0f));
        return r0;
    }

    private void addHeader(String r8) {
        TextView r0 = new TextView(getContext());
        IosFonts.textViewSetTypeface(r0, IosFonts.regular());
        IosFonts.textViewSetTextSize(r0, 1, 13.0f);
        r0.setTextColor(secondaryColor());
        r0.setAllCaps(true);
        r0.setText(r8);
        this.content.addView(r0, LayoutHelper.createLinear(-1, -2, 32.0f, 22.0f, 32.0f, 7.0f));
    }

    private void addFooter(String r8) {
        TextView r0 = new TextView(getContext());
        IosFonts.textViewSetTypeface(r0, IosFonts.regular());
        IosFonts.textViewSetTextSize(r0, 1, 13.0f);
        r0.setTextColor(secondaryColor());
        r0.setLineSpacing(AndroidUtilities.dp(1.0f), 1.0f);
        r0.setText(r8);
        this.content.addView(r0, LayoutHelper.createLinear(-1, -2, 32.0f, 8.0f, 32.0f, 0.0f));
    }

    private TextView text(float r2, Typeface r3, int r4) {
        TextView r0 = new TextView(getContext());
        IosFonts.textViewSetTypeface(r0, r3);
        IosFonts.textViewSetTextSize(r0, 1, r2);
        r0.setTextColor(r4);
        return r0;
    }

    private View row(LinearLayout r19, int r20, int r21, CharSequence r22, CharSequence r23, boolean r24, final Runnable r25) {
        if (r19.getChildCount() <= 0) goto L9;
        View r5 = new View(getContext());
        r5.setBackgroundColor(separatorColor());
        if (r20 == 0) goto L7;
        float r10 = 59.0f;
    L8:
        r19.addView(r5, LayoutHelper.createLinear(-1, 0, r10, 0.0f, 0.0f, 0.0f));
        r5.getLayoutParams().height = Math.max(1, AndroidUtilities.dp(0.33f));
        goto L9
    L7:
        r10 = 16.0f;
    L9:
        LinearLayout r6 = new LinearLayout(getContext());
        r6.setOrientation(0);
        r6.setGravity(16);
        r6.setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), 0);
        r6.setMinimumHeight(AndroidUtilities.dp(52.0f));
        if (r20 == 0) goto L12;
        ImageView r7 = new ImageView(getContext());
        r7.setImageResource(r20);
        r7.setScaleType(ImageView.ScaleType.FIT_CENTER);
        GradientDrawable r2 = new GradientDrawable();
        r2.setColor(r21);
        r2.setCornerRadius(AndroidUtilities.dp(7.5f));
        r7.setBackground(r2);
        r6.addView(r7, LayoutHelper.createLinear(30, 30, 16, 0, 0, 13, 0));
    L12:
        TextView r3 = text(17.0f, IosFonts.regular(), textColor());
        r3.setText(r22);
        r3.setMaxLines(2);
        r3.setEllipsize(TextUtils.TruncateAt.END);
        r6.addView(r3, LayoutHelper.createLinear(0, -2, 1.0f, 16, 0, 12, 8, 12));
        if (r23 == null) goto L15;
        TextView r8 = text(17.0f, IosFonts.regular(), secondaryColor());
        r8.setText(r23);
        r8.setGravity(5);
        r8.setMaxLines(2);
        r6.addView(r8, LayoutHelper.createLinear(-2, -2, 16));
    L15:
        if (r24 == false) goto L17;
        final Context r9 = getContext();
        r6.addView(new AnonymousClass5(this, r9), LayoutHelper.createLinear(14, 20, 16, 8, 0, 0, 0));
    L17:
        if (r25 != null) goto L19;
    L23:
        r19.addView(r6, LayoutHelper.createLinear(-1, -2));
        return r6;
    L19:
        if (isDark() == false) goto L21;
        int r0 = 536870911;
    L22:
        r6.setBackground(Theme.createSelectorDrawable(r0, 2));
        r6.setOnClickListener(new IosgramStatsSheet$$ExternalSyntheticLambda9(r25));
        goto L23
    L21:
        r0 = 335544320;
        goto L22
    }

    static /* synthetic */ void lambda$row$9(Runnable r0, View r1) {
        r0.run();
    }

    private void legend(LinearLayout r13, int r14, String r15, String r16) {
        LinearLayout r0 = new LinearLayout(getContext());
        r0.setOrientation(0);
        r0.setGravity(16);
        View r2 = new View(getContext());
        GradientDrawable r3 = new GradientDrawable();
        r3.setShape(1);
        r3.setColor(r14);
        r2.setBackground(r3);
        r0.addView(r2, LayoutHelper.createLinear(9, 9, 16, 0, 0, 7, 0));
        TextView r17 = text(15.0f, IosFonts.regular(), textColor());
        r17.setText(r15);
        r17.setSingleLine(true);
        r17.setEllipsize(TextUtils.TruncateAt.END);
        r0.addView(r17, LayoutHelper.createLinear(0, -2, 1.0f));
        TextView r12 = text(15.0f, IosFonts.semibold(), textColor());
        r12.setText(r16);
        r0.addView(r12, LayoutHelper.createLinear(-2, -2, 6.0f, 0.0f, 0.0f, 0.0f));
        r13.addView(r0, LayoutHelper.createLinear(-1, -2, 0.0f, 3.0f, 0.0f, 3.0f));
    }

    private void addHero() {
        LinearLayout r2 = card(true);
        r2.setPadding(AndroidUtilities.dp(18.0f), AndroidUtilities.dp(20.0f), AndroidUtilities.dp(18.0f), AndroidUtilities.dp(12.0f));
        r2.setGravity(1);
        IosgramDialogStats.Result r1 = this.result;
        if (r1 != null) goto L6;
        LinearLayout r3 = new LinearLayout(getContext());
        r3.setGravity(17);
        RadialProgressView r4 = new RadialProgressView(getContext());
        r4.setSize(AndroidUtilities.dp(20.0f));
        r4.setProgressColor(secondaryColor());
        r3.addView(r4, LayoutHelper.createLinear(24, 24, 16, 0, 0, 10, 0));
        TextView r5 = text(17.0f, IosFonts.regular(), secondaryColor());
        this.heroProgressText = r5;
        r3.addView(r5, LayoutHelper.createLinear(-2, -2, 16));
        r2.addView(r3, LayoutHelper.createLinear(-1, 44, 0.0f, 0.0f, 0.0f, 8.0f));
        updateProgressText();
        return;
    L6:
        TextView r6 = text(30.0f, IosFonts.bold(), textColor());
        r6.setGravity(17);
        r6.setText(count(r1.total, "сообщение", "сообщения", "сообщений", "message", "messages"));
        r2.addView(r6, LayoutHelper.createLinear(-1, -2));
        if (r1.firstDate <= 0) goto L9;
        TextView r7 = text(15.0f, IosFonts.regular(), secondaryColor());
        r7.setGravity(17);
        r7.setText(IosgramConfig.t("с ", "since ") + date(r1.firstDate) + " (" + count(Math.max(1, (((System.currentTimeMillis() / 1000) - ((long) r1.firstDate)) / 86400) + 1), "день", "дня", "дней", "day", "days") + ")");
        r2.addView(r7, LayoutHelper.createLinear(-1, -2, 0.0f, 3.0f, 0.0f, 0.0f));
    L9:
        TextView r8 = text(13.0f, IosFonts.regular(), secondaryColor());
        r8.setGravity(17);
        if (this.loadingServer == false) goto L13;
        this.heroProgressText = r8;
        updateProgressText();
    L28:
        r2.addView(r8, LayoutHelper.createLinear(-1, -2, 0.0f, 12.0f, 0.0f, 4.0f));
        if (this.encrypted == true) goto L46;
        if (this.loadingServer == true) goto L46;
        if (r1.archived <= 0) goto L46;
        if (r1.fromServer == false) goto L39;
        if (r1.archiveComplete == false) goto L39;
    L43:
        r2.addView(heroButton(IosgramConfig.t("Удалить сохранённую историю", "Delete Saved History"), -47814, new IosgramStatsSheet$$ExternalSyntheticLambda12(this)), LayoutHelper.createLinear(-1, -2));
        return;
    L39:
        if (r1.archiveComplete == false) goto L41;
        String r9 = "Загрузить новые сообщения";
        String r10 = "Load New Messages";
    L42:
        r2.addView(heroButton(IosgramConfig.t(r9, r10), accent(), new IosgramStatsSheet$$ExternalSyntheticLambda10(this)), LayoutHelper.createLinear(-1, -2));
        goto L43
    L41:
        r9 = "Продолжить загрузку истории";
        r10 = "Continue Loading History";
    L46:
        if (this.encrypted == false) goto L48;
        return;
    L48:
        if (r1.fromServer == false) goto L50;
        return;
    L50:
        if (this.loadingServer == false) goto L53;
        final TextView r11 = heroButton(IosgramConfig.t("Остановить", "Stop"), accent(), null);
        r11.setOnClickListener(new IosgramStatsSheet$$ExternalSyntheticLambda13(this, r11));
        r2.addView(r11, LayoutHelper.createLinear(-1, -2));
        TextView r0 = text(12.0f, IosFonts.regular(), secondaryColor());
        r0.setGravity(17);
        r0.setText(IosgramConfig.t("Можно закрыть — загрузка продолжится, пока приложение работает.", "You can close this — loading continues while the app is running."));
        r2.addView(r0, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 4.0f));
        return;
    L53:
        r2.addView(heroButton(IosgramConfig.t("Загрузить всю историю", "Load Entire History"), accent(), new IosgramStatsSheet$$ExternalSyntheticLambda10(this)), LayoutHelper.createLinear(-1, -2));
        return;
    L13:
        if (r1.archived <= 0) goto L20;
        StringBuilder r12 = new StringBuilder();
        r12.append(IosgramConfig.t("Сохранённая история: ", "Saved history: "));
        r12.append(formatNumber(r1.archived));
        r12.append(IosgramConfig.t(" сообщ., ", " msgs, "));
        r12.append(AndroidUtilities.formatFileSize(IosgramDialogStats.archiveSize(this.account, this.dialogId)));
        if (r1.archiveComplete == false) goto L17;
        String r13 = ", вся переписка";
        String r14 = ", full history";
    L18:
        r12.append(IosgramConfig.t(r13, r14));
        r8.setText(r12.toString());
        goto L28
    L17:
        r13 = ", часть переписки";
        r14 = ", partial";
        goto L18
    L20:
        if (r1.fromServer == false) goto L23;
        r8.setText(IosgramConfig.t("Посчитано по всей истории (кэш + сервер).", "Computed from the whole history (cache + server)."));
        goto L28
    L23:
        if (this.serverTotal > 0) goto L25;
    L27:
        r8.setText(IosgramConfig.t("Посчитано по кэшу на устройстве.", "Computed from the device cache."));
        goto L28
    L25:
        if (this.encrypted == true) goto L27;
        r8.setText(IosgramConfig.t("Из кэша на устройстве: ", "From the device cache: ") + formatNumber(r1.total) + IosgramConfig.t(" из ≈", " of ≈") + formatNumber(Math.max(this.serverTotal, r1.total)) + ".");
        goto L28
    }

    private /* synthetic */ void lambda$addHero$10() {
        IosgramDialogStats r0 = this.collector;
        if (r0 == null) goto L5;
        r0.cancel();
    L5:
        JOBS.remove(jobKey());
        IosgramDialogStats.deleteArchive(this.account, this.dialogId);
        start(false);
    }

    private /* synthetic */ void lambda$addHero$11(TextView r1, View r2) {
        IosgramDialogStats r0 = this.collector;
        if (r0 == null) goto L5;
        r0.stopServer();
    L5:
        r1.setEnabled(false);
        r1.setAlpha(0.5f);
    }

    private TextView heroButton(CharSequence r3, int r4, final Runnable r5) {
        TextView r2 = text(17.0f, IosFonts.regular(), r4);
        r2.setGravity(17);
        r2.setMinHeight(AndroidUtilities.dp(44.0f));
        r2.setText(r3);
        if (r5 == null) goto L5;
        r2.setOnClickListener(new IosgramStatsSheet$$ExternalSyntheticLambda2(r5));
    L5:
        return r2;
    }

    static /* synthetic */ void lambda$heroButton$12(Runnable r0, View r1) {
        r0.run();
    }

    private void updateProgressText() {
        TextView r0 = this.heroProgressText;
        if (r0 != null) goto L6;
        return;
    L6:
        if (this.loadingServer == false) goto L14;
        StringBuilder r1 = new StringBuilder();
        r1.append(IosgramConfig.t("Загрузка с сервера… ", "Loading from the server… "));
        r1.append(formatNumber(this.progressCount));
        if (this.serverTotal <= 0) goto L10;
        String r5 = IosgramConfig.t(" из ≈", " of ≈") + formatNumber(this.serverTotal);
    L11:
        r1.append(r5);
        r0.setText(r1.toString());
        return;
    L10:
        r5 = "";
        goto L11
    L14:
        if (this.progressCount <= 0) goto L16;
        String r6 = IosgramConfig.t("Подсчёт… ", "Counting… ") + formatNumber(this.progressCount);
    L17:
        r0.setText(r6);
        return;
    L16:
        r6 = IosgramConfig.t("Подсчёт…", "Counting…");
        goto L17
    }

    private void addWho(IosgramDialogStats.Result r24) {
        addHeader(IosgramConfig.t("Кто пишет больше", "Who writes more"));
        LinearLayout r8 = card(true);
        r8.setPadding(AndroidUtilities.dp(12.0f), AndroidUtilities.dp(18.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(16.0f));
        TLRPC.User r2 = UserConfig.getInstance(this.account).getCurrentUser();
        int r1 = Math.max(1, r24.mine + r24.theirs);
        if ((r24.mine + r24.theirs) <= 0) goto L5;
        int r4 = Math.round((r24.mine * 100.0f) / r1);
    L6:
        LinearLayout r10 = new LinearLayout(getContext());
        r10.setOrientation(0);
        r10.setGravity(16);
        r10.addView(side(r2, IosgramConfig.t("Вы", "You"), r24.mine, r4, accent(), true), LayoutHelper.createLinear(0, -2, 1.0f, 16));
        IosgramStatsCharts.Donut r14 = new IosgramStatsCharts.Donut(getContext(), r24.mine, r24.theirs, accent(), partnerColor());
        r14.showCenter = false;
        r10.addView(r14, LayoutHelper.createLinear(112, 112, 16, 4, 0, 4, 0));
        TLRPC.User r3 = this.user;
        String r5 = partnerName();
        int r6 = r24.theirs;
        if ((r24.mine + r24.theirs) <= 0) goto L9;
        int r7 = 100 - r4;
    L10:
        r10.addView(side(r3, r5, r6, r7, partnerColor(), false), LayoutHelper.createLinear(0, -2, 1.0f, 16));
        r8.addView(r10, LayoutHelper.createLinear(-1, -2));
        LinearLayout r9 = card(false);
        ((LinearLayout.LayoutParams) r9.getLayoutParams()).topMargin = AndroidUtilities.dp(10.0f);
        rowDuo(r9, R$drawable.ios_item_list_icons_richtext, -16087809, IosgramConfig.t("Символы", "Characters"), formatNumber(r24.charsMine), formatNumber(r24.charsTheirs));
        rowDuo(r9, R$drawable.ios_item_list_icons_messages, -13318311, IosgramConfig.t("Слова", "Words"), formatNumber(r24.wordsMine), formatNumber(r24.wordsTheirs));
        float r11 = 0.0f;
        if (r24.textMine <= 0) goto L13;
        float r0 = r24.wordsMine / r24.textMine;
    L15:
        if (r24.textTheirs <= 0) goto L17;
        r11 = r24.wordsTheirs / r24.textTheirs;
    L17:
        rowDuo(r9, R$drawable.ios_item_list_icons_chat, -27392, IosgramConfig.t("Слов в сообщении", "Words per message"), oneDecimal(r0), oneDecimal(r11));
        return;
    L13:
        r0 = 0.0f;
        goto L15
    L9:
        r7 = 0;
        goto L10
    L5:
        r4 = 0;
        goto L6
    }

    private View side(TLRPC.User r10, String r11, int r12, int r13, int r14, boolean r15) {
        LinearLayout r0 = new LinearLayout(getContext());
        r0.setOrientation(1);
        r0.setGravity(1);
        r0.addView(duelAvatar(r10, r14, r15), LayoutHelper.createLinear(52, 52, 1, 0, 0, 0, 6));
        TextView r16 = text(13.0f, IosFonts.regular(), secondaryColor());
        r16.setText(r11);
        r16.setSingleLine(true);
        r16.setEllipsize(TextUtils.TruncateAt.END);
        r16.setGravity(17);
        r0.addView(r16, LayoutHelper.createLinear(-1, -2));
        TextView r17 = text(20.0f, IosFonts.semibold(), textColor());
        r17.setText(formatNumber(r12));
        r17.setSingleLine(true);
        r17.setGravity(17);
        r0.addView(r17, LayoutHelper.createLinear(-1, -2));
        TextView r9 = text(15.0f, IosFonts.semibold(), r14);
        r9.setText(r13 + "%");
        r9.setGravity(17);
        r0.addView(r9, LayoutHelper.createLinear(-1, -2));
        return r0;
    }

    private View duelAvatar(TLRPC.User r4, int r5, boolean r6) {
        FrameLayout r0 = new FrameLayout(getContext());
        GradientDrawable r1 = new GradientDrawable();
        r1.setShape(1);
        r1.setStroke(AndroidUtilities.dp(2.0f), r5);
        r0.setBackground(r1);
        View r7 = miniAvatar(r4, 44);
        r0.addView(r7, LayoutHelper.createFrame(44, 44, 17));
        if (r6 == false) goto L6;
        this.avatarMine = r7;
        return r0;
    L6:
        this.avatarTheirs = r7;
        return r0;
    }

    private BackupImageView miniAvatar(TLRPC.User r3, int r4) {
        BackupImageView r0 = new BackupImageView(getContext());
        r0.setRoundRadius(AndroidUtilities.dp(r4 / 2.0f));
        AvatarDrawable r5 = new AvatarDrawable();
        if (r3 == null) goto L6;
        r5.setInfo(this.account, r3);
        r0.setForUserOrChat(r3, r5);
        return r0;
    L6:
        r0.setImageDrawable(r5);
        return r0;
    }

    private LinearLayout duo(CharSequence r14, CharSequence r15, float r16, int r17) {
        TLRPC.User r0 = UserConfig.getInstance(this.account).getCurrentUser();
        LinearLayout r1 = new LinearLayout(getContext());
        int r2 = 0;
        r1.setOrientation(0);
        r1.setGravity(16);
    L4:
        if (r2 >= 2) goto L21;
        if (r2 != 0) goto L8;
        if (r14 == null) goto L20;
    L10:
        if (r1.getChildCount() <= 0) goto L12;
        r1.addView(new View(getContext()), LayoutHelper.createLinear(10, 1));
    L12:
        if (r2 != 0) goto L14;
        TLRPC.User r4 = r0;
    L15:
        r1.addView(miniAvatar(r4, r17), LayoutHelper.createLinear(r17, r17, 16, 0, 0, 5, 0));
        TextView r5 = text(r16, IosFonts.regular(), secondaryColor());
        r5.setSingleLine(true);
        if (r2 != 0) goto L18;
        CharSequence r6 = r14;
    L19:
        r5.setText(r6);
        r1.addView(r5, LayoutHelper.createLinear(-2, -2, 16));
        goto L20
    L18:
        r6 = r15;
        goto L19
    L14:
        r4 = this.user;
    L20:
        r2 = r2 + 1;
        goto L4
    L8:
        if (r15 == null) goto L20;
    L21:
        return r1;
    }

    private void rowDuo(LinearLayout r9, int r10, int r11, CharSequence r12, CharSequence r13, CharSequence r14) {
        ((LinearLayout) row(r9, r10, r11, r12, null, false, null)).addView(duo(r13, r14, 16.0f, 20), LayoutHelper.createLinear(-2, -2, 16));
    }

    static String oneDecimal(float r3) {
        String r4 = String.format(Locale.US, "%.1f", new Object[]{Float.valueOf(r3)});
        if (IosgramConfig.isRussian() == false) goto L5;
        char r0 = ',';
    L7:
        return r4.replace('.', r0);
    L5:
        r0 = '.';
        goto L7
    }

    private void addHours(IosgramDialogStats.Result r15) {
        addHeader(IosgramConfig.t("Активность по часам", "Activity by hour"));
        LinearLayout r1 = card(true);
        String[] r6 = new String[24];
        boolean[] r7 = new boolean[24];
        int r4 = 0;
        int r5 = 0;
    L3:
        if (r4 >= 24) goto L12;
        r6[r4] = String.valueOf(r4);
        if ((r4 % 6) != 0) goto L7;
        boolean r8 = true;
    L8:
        r7[r4] = r8;
        if (r15.byHour[r4] <= r15.byHour[r5]) goto L11;
        r5 = r4;
    L11:
        r4 = r4 + 1;
        goto L3
    L7:
        r8 = false;
        goto L8
    L12:
        TextView r9 = text(13.0f, IosFonts.regular(), secondaryColor());
        r9.setText(IosgramConfig.t("Чаще всего", "Most active"));
        r1.addView(r9, LayoutHelper.createLinear(-2, -2));
        TextView r10 = text(22.0f, IosFonts.semibold(), textColor());
        r10.setText(String.format(Locale.US, "%02d:00–%02d:00", new Object[]{Integer.valueOf(r5), Integer.valueOf((r5 + 1) % 24)}));
        r1.addView(r10, LayoutHelper.createLinear(-2, -2, 0.0f, 0.0f, 0.0f, 10.0f));
        r1.addView(new IosgramStatsCharts.BarChart(getContext(), r15.byHour, r6, r7, accent()), LayoutHelper.createLinear(-1, 150));
    }

    private void addWeekdays(IosgramDialogStats.Result r20) {
        addHeader(IosgramConfig.t("По дням недели", "By weekday"));
        LinearLayout r3 = card(true);
        if (IosgramConfig.isRussian() == false) goto L5;
        String[] r4 = {"пн", "вт", "ср", "чт", "пт", "сб", "вс"};
    L6:
        String[] r16 = r4;
        if (IosgramConfig.isRussian() == false) goto L9;
        String[] r5 = {"понедельник", "вторник", "среда", "четверг", "пятница", "суббота", "воскресенье"};
    L10:
        int r6 = 0;
        int r7 = 0;
    L11:
        if (r6 >= 7) goto L16;
        if (r20.byWeekday[r6] <= r20.byWeekday[r7]) goto L15;
        r7 = r6;
    L15:
        r6 = r6 + 1;
        goto L11
    L16:
        TextView r8 = text(13.0f, IosFonts.regular(), secondaryColor());
        r8.setText(IosgramConfig.t("Самый активный день недели", "Most active weekday"));
        r3.addView(r8, LayoutHelper.createLinear(-2, -2));
        TextView r9 = text(22.0f, IosFonts.semibold(), textColor());
        String r10 = r5[r7];
        if (IosgramConfig.isRussian() == false) goto L19;
        r10 = r10.substring(0, 1).toUpperCase(locale()) + r10.substring(1);
    L19:
        r9.setText(r10);
        r3.addView(r9, LayoutHelper.createLinear(-2, -2, 0.0f, 0.0f, 0.0f, 10.0f));
        r3.addView(new IosgramStatsCharts.BarChart(getContext(), r20.byWeekday, r16, null, accent()), LayoutHelper.createLinear(-1, 150));
        return;
    L9:
        r5 = new String[]{"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        goto L10
    L5:
        r4 = new String[]{"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        goto L6
    }

    private void addMonths(IosgramDialogStats.Result r10) {
        if (r10.byMonth.isEmpty() == true) goto L18;
        addHeader(IosgramConfig.t("По месяцам", "By month"));
        int r4 = -1;
        card(true).addView(new IosgramStatsCharts.Heatmap(getContext(), r10.byMonth, accent()), LayoutHelper.createLinear(-1, -2));
        Iterator<Map.Entry<Integer, Integer>> r11 = r10.byMonth.entrySet().iterator();
        int r1 = 0;
    L6:
        if (r11.hasNext() == false) goto L10;
        Map.Entry<Integer, Integer> r2 = r11.next();
        if (r2.getValue().intValue() <= r1) goto L6;
        r1 = r2.getValue().intValue();
        r4 = r2.getKey().intValue();
        goto L6
    L10:
        if (r4 < 0) goto L19;
        Calendar r12 = Calendar.getInstance();
        r12.set(r4 / 12, r4 % 12, 1);
        addFooter(IosgramConfig.t("Самый насыщенный месяц — ", "The busiest month — ") + new SimpleDateFormat("LLLL yyyy", locale()).format(r12.getTime()) + ": " + count(r1, "сообщение", "сообщения", "сообщений", "message", "messages") + ".");
        return;
    L19:
        return;
    }

    private void addStreaks(IosgramDialogStats.Result r14) {
        addHeader(IosgramConfig.t("Серии", "Streaks"));
        LinearLayout r2 = card(false);
        row(r2, R$drawable.ios_item_list_icons_timer, -27392, IosgramConfig.t("Самая длинная серия", "Longest streak"), count(r14.longestStreak, "день", "дня", "дней", "day", "days"), false, null);
        row(r2, R$drawable.ios_item_list_icons_clock, -47814, IosgramConfig.t("Текущая серия", "Current streak"), count(r14.currentStreak, "день", "дня", "дней", "day", "days"), false, null);
        row(r2, R$drawable.ios_item_list_icons_cake, -53931, IosgramConfig.t("Дней с перепиской", "Days with messages"), formatNumber(r14.activeDays), false, null);
        if (r14.bestDay < 0) goto L6;
        row(r2, R$drawable.ios_item_list_icons_stats, -10593050, IosgramConfig.t("Самый активный день", "Most active day"), dayDate(r14.bestDay) + "\n" + count(r14.bestDayCount, "сообщение", "сообщения", "сообщений", "message", "messages"), false, null);
    L6:
        if (r14.firstDate <= 0) goto L9;
        row(r2, R$drawable.ios_item_list_icons_intro, -16087809, IosgramConfig.t("Первое сообщение", "First message"), date(r14.firstDate), false, null);
    L9:
        if (r14.longestStreak <= 1) goto L12;
        addFooter(IosgramConfig.t("Серия — дни подряд, в которые кто-то из вас написал. Самая длинная закончилась ", "A streak is consecutive days with at least one message. The longest ended on ") + dayDate(r14.longestStreakEndDay) + ".");
        return;
    }

    private void addReplies(IosgramDialogStats.Result r12) {
        addHeader(IosgramConfig.t("Ответы и разговоры", "Replies and conversations"));
        LinearLayout r2 = card(false);
        int r3 = R$drawable.ios_item_list_icons_speed;
        int r4 = accent();
        String r5 = IosgramConfig.t("Вы отвечаете", "You reply in");
        String r9 = "—";
        if (r12.replyMedianMine >= 0) goto L5;
        String r6 = "—";
    L6:
        row(r2, r3, r4, r5, r6, false, null);
        int r7 = R$drawable.ios_item_list_icons_speed;
        int r8 = partnerColor();
        String r10 = partnerName() + IosgramConfig.t(" отвечает", " replies in");
        if (r12.replyMedianTheirs < 0) goto L9;
        r9 = IosgramConfig.t("≈ ", "≈ ") + duration(r12.replyMedianTheirs);
    L9:
        row(r2, r7, r8, r10, r9, false, null);
        rowDuo(r2, R$drawable.ios_item_list_icons_clock, -7434605, IosgramConfig.t("В среднем", "On average"), duration(r12.replyAvgMine), duration(r12.replyAvgTheirs));
        if ((r12.startsMine + r12.startsTheirs) <= 0) goto L20;
        LinearLayout r11 = card(true);
        ((LinearLayout.LayoutParams) r11.getLayoutParams()).topMargin = AndroidUtilities.dp(10.0f);
        TextView r13 = text(13.0f, IosFonts.regular(), secondaryColor());
        r13.setText(IosgramConfig.t("Чаще начинает разговор", "Starts conversations more often"));
        r11.addView(r13);
        TextView r14 = text(22.0f, IosFonts.semibold(), textColor());
        if (r12.startsMine != r12.startsTheirs) goto L16;
        String r15 = "Поровну";
        String r16 = "Equally";
    L14:
        String r17 = IosgramConfig.t(r15, r16);
    L19:
        r14.setText(r17);
        r11.addView(r14, LayoutHelper.createLinear(-2, -2, 0.0f, 0.0f, 0.0f, 10.0f));
        r11.addView(new IosgramStatsCharts.SplitBar(getContext(), r12.startsMine, r12.startsTheirs, accent(), partnerColor()), LayoutHelper.createLinear(-1, 12, 0.0f, 0.0f, 0.0f, 8.0f));
        LinearLayout r18 = new LinearLayout(getContext());
        r18.setOrientation(0);
        r18.addView(duo(formatNumber(r12.startsMine), null, 15.0f, 20), LayoutHelper.createLinear(0, -2, 1.0f));
        LinearLayout r19 = duo(null, formatNumber(r12.startsTheirs), 15.0f, 20);
        r19.setGravity(21);
        r18.addView(r19, LayoutHelper.createLinear(0, -2, 1.0f));
        r11.addView(r18, LayoutHelper.createLinear(-1, -2, 0.0f, 2.0f, 0.0f, 0.0f));
        goto L20
    L16:
        if (r12.startsMine <= r12.startsTheirs) goto L18;
        r15 = "Вы";
        r16 = "You";
        goto L14
    L18:
        r17 = partnerName();
    L20:
        addFooter(IosgramConfig.t("Время ответа — медиана пауз, когда собеседник ответил в течение 12 часов. Новый разговор — сообщение после паузы больше 6 часов.", "Reply time is the median pause when the other side answered within 12 hours. A new conversation is a message after a pause longer than 6 hours."));
        return;
    L5:
        r6 = IosgramConfig.t("≈ ", "≈ ") + duration(r12.replyMedianMine);
        goto L6
    }

    private void addMedia(IosgramDialogStats.Result r21) {
        IosgramStatsSheet r0 = this;
        ArrayList r2 = new ArrayList();
        if (r21.photos <= 0) goto L6;
        r2.add(new Object[]{Integer.valueOf(R$drawable.ios_item_list_icons_photo), -16087809, IosgramConfig.t("Фото", "Photos"), formatNumber(r21.photos)});
    L6:
        if (r21.videos <= 0) goto L9;
        r2.add(new Object[]{Integer.valueOf(R$drawable.ios_item_list_icons_video), -27392, IosgramConfig.t("Видео", "Videos"), formatNumber(r21.videos)});
    L9:
        if (r21.voices <= 0) goto L11;
        Integer r3 = Integer.valueOf(R$drawable.ios_item_list_icons_microphone);
        String r14 = IosgramConfig.t("Голосовые", "Voice messages");
        StringBuilder r15 = new StringBuilder();
        char r17 = 3;
        char r18 = 2;
        r15.append(formatNumber(r21.voices));
        r15.append(" (");
        r15.append(duration(r21.voiceSeconds));
        r15.append(")");
        r2.add(new Object[]{r3, -47814, r14, r15.toString()});
    L13:
        if (r21.rounds <= 0) goto L16;
        Integer r4 = Integer.valueOf(R$drawable.ios_item_list_icons_view);
        String r8 = IosgramConfig.t("Видеосообщения", "Video messages");
        String r9 = formatNumber(r21.rounds) + " (" + duration(r21.roundSeconds) + ")";
        Object[] r13 = new Object[4];
        r13[0] = r4;
        r13[1] = -10593050;
        r13[r18] = r8;
        r13[r17] = r9;
        r2.add(r13);
    L16:
        if (r21.stickers <= 0) goto L19;
        Integer r5 = Integer.valueOf(R$drawable.ios_item_list_icons_sticker);
        String r10 = IosgramConfig.t("Стикеры", "Stickers");
        String r11 = formatNumber(r21.stickers);
        Object[] r16 = new Object[4];
        r16[0] = r5;
        r16[1] = -27392;
        r16[r18] = r10;
        r16[r17] = r11;
        r2.add(r16);
    L19:
        if (r21.gifs <= 0) goto L22;
        Integer r6 = Integer.valueOf(R$drawable.ios_item_list_icons_gif);
        String r12 = formatNumber(r21.gifs);
        Object[] r19 = new Object[4];
        r19[0] = r6;
        r19[1] = -13318311;
        r19[r18] = "GIF";
        r19[r17] = r12;
        r2.add(r19);
    L22:
        if (r21.music <= 0) goto L25;
        Integer r7 = Integer.valueOf(R$drawable.ios_item_list_icons_play);
        String r20 = IosgramConfig.t("Музыка", "Music");
        String r110 = formatNumber(r21.music);
        Object[] r111 = new Object[4];
        r111[0] = r7;
        r111[1] = -53931;
        r111[r18] = r20;
        r111[r17] = r110;
        r2.add(r111);
    L25:
        if (r21.files <= 0) goto L28;
        Integer r22 = Integer.valueOf(R$drawable.ios_item_list_icons_file);
        String r23 = IosgramConfig.t("Файлы", "Files");
        String r24 = formatNumber(r21.files);
        Object[] r112 = new Object[4];
        r112[0] = r22;
        r112[1] = -16087809;
        r112[r18] = r23;
        r112[r17] = r24;
        r2.add(r112);
    L28:
        if (r21.links <= 0) goto L31;
        Integer r25 = Integer.valueOf(R$drawable.ios_item_list_icons_link);
        String r26 = IosgramConfig.t("Ссылки", "Links");
        String r27 = formatNumber(r21.links);
        Object[] r113 = new Object[4];
        r113[0] = r25;
        r113[1] = -7434605;
        r113[r18] = r26;
        r113[r17] = r27;
        r2.add(r113);
    L31:
        if (r21.calls <= 0) goto L34;
        Integer r28 = Integer.valueOf(R$drawable.ios_item_list_icons_phone);
        String r29 = IosgramConfig.t("Звонки", "Calls");
        String r1 = formatNumber(r21.calls) + " (" + duration(r21.callSeconds) + ")";
        Object[] r30 = new Object[4];
        r30[0] = r28;
        r30[1] = -13318311;
        r30[r18] = r29;
        r30[r17] = r1;
        r2.add(r30);
    L34:
        if (r2.isEmpty() == true) goto L39;
        r0.addHeader(IosgramConfig.t("Медиа", "Media"));
        LinearLayout r31 = r0.card(false);
        Iterator r32 = r2.iterator();
    L37:
        if (r32.hasNext() == false) goto L41;
        Object[] r33 = (Object[]) r32.next();
        r0.row(r31, ((Integer) r33[0]).intValue(), ((Integer) r33[1]).intValue(), (String) r33[r18], (String) r33[r17], false, null);
        r0 = this;
        goto L37
    L41:
        return;
    L39:
        return;
    L11:
        r17 = 3;
        r18 = 2;
        goto L13
    }

    private void addWords(IosgramDialogStats.Result r16) {
        addHeader(IosgramConfig.t("Частые слова", "Frequent words"));
        LinearLayout r3 = card(true);
        if (r16.topWords.isEmpty() == false) goto L5;
        TextView r4 = text(15.0f, IosFonts.regular(), secondaryColor());
        r4.setText(IosgramConfig.t("Пока недостаточно текста.", "Not enough text yet."));
        r3.addView(r4);
    L10:
        if (r16.topPhrases.isEmpty() == true) goto L15;
        addHeader(IosgramConfig.t("Частые фразы", "Frequent phrases"));
        LinearLayout r2 = card(true);
        int r12 = r16.topPhrases.get(0).getValue().intValue();
        Iterator<Map.Entry<String, Integer>> r1 = r16.topPhrases.iterator();
    L13:
        if (r1.hasNext() == false) goto L15;
        Map.Entry<String, Integer> r5 = r1.next();
        r2.addView(new IosgramStatsCharts.RankBar(getContext(), r5.getKey(), r5.getValue().intValue(), r12, partnerColor()), LayoutHelper.createLinear(-1, 34));
    L15:
        LinearLayout r6 = card(false);
        LinearLayout.LayoutParams r7 = (LinearLayout.LayoutParams) r6.getLayoutParams();
        r7.topMargin = AndroidUtilities.dp(10.0f);
        row(r6, 0, 0, IosgramConfig.t("Слова-отрицания", "Negation words"), String.valueOf(IosgramStatsWords.negations().size()), true, new IosgramStatsSheet$$ExternalSyntheticLambda23(this));
        row(r6, 0, 0, IosgramConfig.t("Не учитывать слова", "Ignored words"), String.valueOf(IosgramStatsWords.excluded().size()), true, new IosgramStatsSheet$$ExternalSyntheticLambda1(this));
        addFooter(IosgramConfig.t("Отрицание склеивается со следующим словом: «не люблю» считается отдельно от «люблю». Служебные слова (и, в, the, a…) не учитываются.", "A negation is glued to the next word: \"not like\" is counted apart from \"like\". Function words (and, the, a…) are skipped."));
        return;
    L5:
        int r13 = r16.topWords.get(0).getValue().intValue();
        Iterator<Map.Entry<String, Integer>> r8 = r16.topWords.iterator();
    L7:
        if (r8.hasNext() == false) goto L10;
        Map.Entry<String, Integer> r9 = r8.next();
        r3.addView(new IosgramStatsCharts.RankBar(getContext(), r9.getKey(), r9.getValue().intValue(), r13, accent()), LayoutHelper.createLinear(-1, 34));
        goto L7
    }

    private void addEmoji(IosgramDialogStats.Result r15) {
        if (r15.topEmoji.isEmpty() == true) goto L31;
        addHeader(IosgramConfig.t("Эмодзи", "Emoji"));
        LinearLayout r1 = card(true);
        LinearLayout r5 = null;
        int r4 = 0;
    L6:
        if (r4 >= r15.topEmoji.size()) goto L27;
        if ((r4 % 3) != 0) goto L14;
        r5 = new LinearLayout(getContext());
        r5.setOrientation(0);
        if (r4 != 0) goto L12;
        float r6 = 0.0f;
    L13:
        r1.addView(r5, LayoutHelper.createLinear(-1, -2, 0.0f, r6, 0.0f, 0.0f));
        goto L14
    L12:
        r6 = 8.0f;
    L14:
        Map.Entry<String, Integer> r7 = r15.topEmoji.get(r4);
        LinearLayout r8 = new LinearLayout(getContext());
        r8.setOrientation(1);
        r8.setGravity(1);
        EmojiText r9 = new EmojiText(getContext());
        IosFonts.textViewSetTextSize(r9, 1, 30.0f);
        r9.setTextColor(textColor());
        r9.setGravity(17);
        r9.setText(Emoji.replaceEmoji(r7.getKey(), r9.getPaint().getFontMetricsInt(), false));
        r8.addView(r9, LayoutHelper.createLinear(-2, 42, 1));
        int[] r10 = r15.emojiSplit.get(r7.getKey());
        if (r10 == null) goto L25;
        int r11 = r10[0];
        if (r11 <= 0) goto L19;
        String r12 = formatNumber(r11);
    L20:
        int r13 = r10[1];
        if (r13 <= 0) goto L23;
        String r14 = formatNumber(r13);
    L24:
        r8.addView(duo(r12, r14, 12.0f, 14), LayoutHelper.createLinear(-2, -2, 1));
    L26:
        r5.addView(r8, LayoutHelper.createLinear(0, -2, 1.0f));
        r4 = r4 + 1;
        goto L6
    L23:
        r14 = null;
        goto L24
    L19:
        r12 = null;
        goto L20
    L25:
        TextView r16 = text(13.0f, IosFonts.regular(), secondaryColor());
        r16.setText(formatNumber(r7.getValue().intValue()));
        r8.addView(r16, LayoutHelper.createLinear(-2, -2, 1));
        goto L26
    L27:
        int r17 = r15.topEmoji.size() % 3;
    L28:
        if (r17 == 0) goto L37;
        if (r17 >= 3) goto L38;
        r5.addView(new View(getContext()), LayoutHelper.createLinear(0, 1, 1.0f));
        r17 = r17 + 1;
        goto L28
    L38:
        return;
    L37:
        return;
    }

    private static boolean isDarkTheme() {
        return Theme.isCurrentThemeDark();
    }

    private void addStickers(IosgramDialogStats.Result r19) {
        if (r19.topStickers.isEmpty() == true) goto L28;
        addHeader(IosgramConfig.t("Стикеры", "Stickers"));
        LinearLayout r4 = card(true);
        LinearLayout r0 = null;
        int r6 = 0;
    L6:
        if (r6 >= r19.topStickers.size()) goto L24;
        if ((r6 % 4) != 0) goto L14;
        r0 = new LinearLayout(getContext());
        r0.setOrientation(0);
        if (r6 != 0) goto L12;
        float r7 = 0.0f;
    L13:
        r4.addView(r0, LayoutHelper.createLinear(-1, -2, 0.0f, r7, 0.0f, 0.0f));
        goto L14
    L12:
        r7 = 10.0f;
    L14:
        LinearLayout r8 = r0;
        IosgramDialogStats.StickerCount r9 = r19.topStickers.get(r6);
        LinearLayout r10 = new LinearLayout(getContext());
        r10.setOrientation(1);
        r10.setGravity(1);
        BackupImageView r11 = new BackupImageView(getContext());
        r11.setAspectFit(true);
        TLRPC.Document r1 = r9.document;     // Catch: Throwable -> L21
        TLRPC.PhotoSize r12 = FileLoader.getClosestPhotoSizeWithSize(r1.thumbs, 90);     // Catch: Throwable -> L21
        SvgHelper.SvgDrawable r13 = DocumentObject.getSvgThumb(r1, Theme.key_windowBackgroundGray, 1.0f);     // Catch: Throwable -> L21
        if (r12 == null) goto L19;
        r11.setImage(ImageLocation.getForDocument(r12, r1), "64_64", r13, r1);     // Catch: Throwable -> L21
    L23:
        r10.addView(r11, LayoutHelper.createLinear(60, 60, 1));
        TextView r2 = text(13.0f, IosFonts.regular(), secondaryColor());
        r2.setText(formatNumber(r9.count));
        r10.addView(r2, LayoutHelper.createLinear(-2, -2, 1, 0, 4, 0, 0));
        r8.addView(r10, LayoutHelper.createLinear(0, -2, 1.0f));
        r6 = r6 + 1;
        r0 = r8;
        goto L6
    L19:
        r11.setImage(ImageLocation.getForDocument(r1), "64_64", r13, r1);     // Catch: Throwable -> L21
    L21:
        th = move-exception;
        FileLog.e(th);
        goto L23
    L24:
        int r3 = r19.topStickers.size() % 4;
    L25:
        if (r3 == 0) goto L37;
        if (r3 >= 4) goto L38;
        r0.addView(new View(getContext()), LayoutHelper.createLinear(0, 1, 1.0f));
        r3 = r3 + 1;
        goto L25
    L38:
        return;
    L37:
        return;
    }

    private void editNegations() {
        showListEditor(IosgramConfig.t("Слова-отрицания", "Negation words"), IosgramConfig.t("По одному слову в строке. Отрицание склеивается со следующим словом.", "One word per line. A negation is glued to the next word."), IosgramStatsWords.negations(), true, new IosgramStatsSheet$$ExternalSyntheticLambda7(this), new IosgramStatsSheet$$ExternalSyntheticLambda8(this));
    }

    private /* synthetic */ void lambda$editNegations$13(List r1) {
        IosgramStatsWords.setNegations(r1);
        recompute();
    }

    private /* synthetic */ void lambda$editNegations$14() {
        IosgramStatsWords.resetNegations();
        recompute();
    }

    private void editExcluded() {
        showListEditor(IosgramConfig.t("Не учитывать слова", "Ignored words"), IosgramConfig.t("По одному слову или фразе в строке. Они не попадут в частые слова и фразы.", "One word or phrase per line. They won't appear in frequent words and phrases."), IosgramStatsWords.excluded(), false, new IosgramStatsSheet$$ExternalSyntheticLambda5(this), null);
    }

    private /* synthetic */ void lambda$editExcluded$15(List r1) {
        IosgramStatsWords.setExcluded(r1);
        recompute();
    }

    private void recompute() {
        IosgramDialogStats.Result r0 = this.result;
        if (r0 == null) goto L7;
        if (r0.fromServer == false) goto L7;
    L8:
        boolean r1 = true;
    L10:
        start(r1);
        return;
    L7:
        if (this.loadingServer == true) goto L8;
        r1 = false;
        goto L10
    }

    private void showListEditor(String r10, String r11, List<String> r12, boolean r13, final Utilities.Callback<List<String>> r14, final Runnable r15) {
        Context r0 = getContext();
        AlertDialog.Builder r1 = new AlertDialog.Builder(r0, this.resourcesProvider);
        r1.setTitle(r10);
        r1.setMessage(r11);
        final EditTextBoldCursor r16 = new EditTextBoldCursor(r0);
        IosFonts.textViewSetTextSize(r16, 1, 16.0f);
        IosFonts.textViewSetTypeface(r16, IosFonts.regular());
        r16.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, this.resourcesProvider));
        r16.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, this.resourcesProvider));
        r16.setHint(IosgramConfig.t("слово", "word"));
        r16.setInputType(655361);
        r16.setSingleLine(false);
        r16.setMinLines(3);
        r16.setMaxLines(8);
        r16.setGravity(51);
        GradientDrawable r17 = new GradientDrawable();
        r17.setCornerRadius(AndroidUtilities.dp(12.0f));
        if (isDarkTheme() == false) goto L5;
        int r3 = 980842112;
    L6:
        r17.setColor(r3);
        r16.setBackground(r17);
        r16.setLineColors(0, 0, 0);
        r16.setPadding(AndroidUtilities.dp(12.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(10.0f));
        r16.setText(TextUtils.join("\n", r12));
        r16.setCursorColor(accent());
        FrameLayout r9 = new FrameLayout(r0);
        r9.addView(r16, LayoutHelper.createFrame(-1, -2.0f, 48, 16.0f, 4.0f, 16.0f, 4.0f));
        r1.setView(r9);
        r1.setPositiveButton(IosgramConfig.t("Сохранить", "Save"), new IosgramStatsSheet$$ExternalSyntheticLambda17(r16, r14));
        r1.setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null);
        if (r13 == false) goto L12;
        if (r15 == null) goto L12;
        if (IosgramStatsWords.negationsCustomized() == false) goto L12;
        r1.setNeutralButton(IosgramConfig.t("Сбросить", "Reset"), new IosgramStatsSheet$$ExternalSyntheticLambda18(r15));
    L12:
        final AlertDialog r18 = r1.create();
        r18.setOnShowListener(new IosgramStatsSheet$$ExternalSyntheticLambda19(r18, r16));
        r18.show();
        return;
    L5:
        r3 = 527857280;
        goto L6
    }

    static /* synthetic */ void lambda$showListEditor$16(EditTextBoldCursor r0, Utilities.Callback r1, AlertDialog r2, int r3) {
        r1.run(new ArrayList(Arrays.asList(r0.getText().toString().split("\n"))));
    }

    static /* synthetic */ void lambda$showListEditor$17(Runnable r0, AlertDialog r1, int r2) {
        r0.run();
    }

    static /* synthetic */ void lambda$showListEditor$18(AlertDialog r0, EditTextBoldCursor r1, DialogInterface r2) {
        r0.makeRed(-3);
        r1.requestFocus();
        AndroidUtilities.showKeyboard(r1);
    }

    private static Bitmap captureBackdrop(Activity r6) {
        View r7 = r6.getWindow().getDecorView();     // Catch: Throwable -> L9
        int r1 = r7.getWidth() / 10;     // Catch: Throwable -> L9
        int r2 = r7.getHeight() / 10;     // Catch: Throwable -> L9
        if (r1 <= 0) goto L8;
        if (r2 <= 0) goto L8;
        Bitmap r3 = Bitmap.createBitmap(r1, r2, Bitmap.Config.ARGB_8888);     // Catch: Throwable -> L9
        Canvas r4 = new Canvas(r3);     // Catch: Throwable -> L9
        r4.scale(0.1f, 0.1f);     // Catch: Throwable -> L9
        r7.draw(r4);     // Catch: Throwable -> L9
        return IosgramMaterial.blurBitmapGpuOrCpu(r3, Math.max(7, (int) (Math.max(r1, r2) / 120.0f)));
    L8:
        return null;
    L9:
        th = move-exception;
        FileLog.e(th);
        return null;
    }
}
