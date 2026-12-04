package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramMiniAppTabSheet extends BottomSheet {
    public static final int ICON_COUNT = 36;
    private static final String[][] PRESETS = null;
    private final FrameLayout[] iconCells;
    private final ImageView[] iconImages;
    private int selectedIcon;

    public static /* synthetic */ void $r8$lambda$CwYqN3jbcRwhlOENzrMNx81nM1o(IosgramMiniAppTabSheet r0, EditText r1, String[] r2, EditText r3, int r4, int r5, int r6, View r7) {
        r0.lambda$new$1(r1, r2, r3, r4, r5, r6, r7);
    }

    /* JADX INFO: renamed from: $r8$lambda$J-cF5nBLrARYwSQxmxCopXXEYs4, reason: not valid java name */
    public static /* synthetic */ void m3813$r8$lambda$JcF5nBLrARYwSQxmxCopXXEYs4(IosgramMiniAppTabSheet r0, int r1, int r2, int r3, int r4, View r5) {
        r0.lambda$new$2(r1, r2, r3, r4, r5);
    }

    public static /* synthetic */ void $r8$lambda$_XPCFmq3FP5hBdX9cC3pREJOK1w(IosgramMiniAppTabSheet r0, EditText r1, EditText r2, Runnable r3, View r4) {
        r0.lambda$new$3(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$wtTS6KLvvT6ekEkVozqdKJ28tHY(IosgramMiniAppTabSheet r0, View r1) {
        r0.lambda$new$0(r1);
    }

    public static int resolveLottieRes(int r0) {
        return R$raw.tab_models;
    }

    public static Drawable resolveTabDrawable(int r0) {
        return IosgramTabGlyph.forMiniApp(r0);
    }

    static {
        PRESETS = new String[][]{new String[]{"Кошелёк", "Wallet", "https://t.me/wallet", "1"}, new String[]{"Fragment", "Fragment", "https://fragment.com", "0"}, new String[]{"Durger King", "Durger King", "https://t.me/DurgerKingBot", "2"}, new String[]{"Gamee", "Gamee", "https://t.me/gamee", "3"}, new String[]{"Стикеры", "Stickers", "https://t.me/Stickers", "4"}, new String[]{"TON Space", "TON Space", "https://t.me/wallet/start", "10"}};
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r13v1, types: [android.view.View, android.widget.LinearLayout] */
    /* JADX WARN: Type inference failed for: r14v17, types: [android.view.View, android.widget.HorizontalScrollView] */
    /* JADX WARN: Type inference failed for: r24v5, types: [android.view.View] */
    /* JADX WARN: Type inference failed for: r24v7 */
    /* JADX WARN: Type inference failed for: r31v0, types: [org.telegram.ui.iosgram.IosgramMiniAppTabSheet] */
    /* JADX WARN: Type inference failed for: r4v16, types: [android.view.View, android.widget.FrameLayout] */
    /* JADX WARN: Type inference failed for: r9v12 */
    /* JADX WARN: Type inference failed for: r9v13 */
    /* JADX WARN: Type inference failed for: r9v3, types: [android.widget.ScrollView] */
    /* JADX WARN: Type inference failed for: r9v4 */
    public IosgramMiniAppTabSheet(Context r32, final Runnable r33) {
        int r8 = 1;
        super(r32, true);
        this.iconCells = new FrameLayout[36];
        this.iconImages = new ImageView[36];
        setApplyBottomPadding(false);
        setApplyTopPadding(false);
        boolean r0 = Theme.isCurrentThemeDark();
        final int r3 = -13882322;
        if (r0 == false) goto L5;
        int r4 = -14935010;
        int r5 = -7434605;
        int r7 = -1;
    L6:
        int r12 = Theme.getColor(Theme.key_featuredStickers_addButton);
        fixNavigationBar(r4);
        GradientDrawable r13 = new GradientDrawable();
        r13.setColor(r4);
        r13.setCornerRadii(new float[]{AndroidUtilities.dp(26.0f), AndroidUtilities.dp(26.0f), AndroidUtilities.dp(26.0f), AndroidUtilities.dp(26.0f), 0.0f, 0.0f, 0.0f, 0.0f});
        ((IosgramMiniAppTabSheet) this).shadowDrawable = r13;
        this.selectedIcon = IosgramTabGlyph.normalizeMiniAppIndex(IosgramTabs.miniAppIconIndex());
        ?? r9 = new ScrollView(r32);
        r9.setFillViewport(true);
        r9.setVerticalScrollBarEnabled(false);
        ?? r14 = new LinearLayout(r32);
        r14.setOrientation(1);
        r14.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(24.0f) + AndroidUtilities.navigationBarHeight);
        r9.addView(r14, LayoutHelper.createFrame(-1, -2.0f));
        View r6 = new View(r32);
        GradientDrawable r10 = new GradientDrawable();
        if (r0 == false) goto L9;
        int r15 = 1157627903;
    L10:
        r10.setColor(r15);
        r10.setCornerRadius(AndroidUtilities.dp(2.5f));
        r6.setBackground(r10);
        r14.addView(r6, LayoutHelper.createLinear(36, 5, 1, 0, 0, 0, 10));
        ?? r11 = new FrameLayout(r32);
        TextView r16 = new TextView(r32);
        r16.setText(IosgramConfig.t("Вкладка мини-приложения", "Mini-App Tab"));
        IosFonts.textViewSetTypeface(r16, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r16, 1, 18.0f);
        r16.setTextColor(r7);
        r16.setGravity(17);
        r11.addView(r16, LayoutHelper.createFrame(-1, -2.0f, 17, 40.0f, 0.0f, 40.0f, 0.0f));
        ImageView r17 = new ImageView(r32);
        r17.setScaleType(ImageView.ScaleType.CENTER);
        r17.setImageResource(R$drawable.ic_close_white);
        r17.setColorFilter(new PorterDuffColorFilter(r5, PorterDuff.Mode.SRC_IN));
        GradientDrawable r18 = new GradientDrawable();
        r18.setShape(1);
        if (r0 == false) goto L13;
        int r1 = -13882322;
    L14:
        r18.setColor(r1);
        r17.setBackground(r18);
        r17.setOnClickListener(new IosgramMiniAppTabSheet$$ExternalSyntheticLambda0(this));
        r11.addView(r17, LayoutHelper.createFrame(30, 30, 8388629));
        r14.addView(r11, LayoutHelper.createLinear(-1, 36, 0.0f, 0.0f, 0.0f, 14.0f));
        r14.addView(makeSectionLabel(r32, IosgramConfig.t("ССЫЛКА НА МИНИ-ПРИЛОЖЕНИЕ ИЛИ БОТА", "MINI-APP OR BOT LINK"), r5), LayoutHelper.createLinear(-1, -2, 4.0f, 0.0f, 4.0f, 6.0f));
        int r19 = r7;
        EditText r2 = makeField(r32, r3, r19, r5, "t.me/wallet, t.me/bot/app, @bot", IosgramTabs.miniAppUrl());
        r14.addView(r2, LayoutHelper.createLinear(-1, 48, 0.0f, 0.0f, 0.0f, 10.0f));
        EditText r20 = makeField(r32, r3, r19, r5, IosgramConfig.t("Подпись вкладки (напр. Кошелёк)", "Tab title (e.g. Wallet)"), IosgramTabs.miniAppCustomTitle());
        HorizontalScrollView r21 = new HorizontalScrollView(r32);
        r21.setHorizontalScrollBarEnabled(false);
        LinearLayout r22 = new LinearLayout(r32);
        r22.setOrientation(0);
        int r110 = 0;
        int r111 = 0;
        ?? r23 = r9;
    L15:
        String[][] r112 = PRESETS;
        if (r110 >= r112.length) goto L22;
        final String[] r113 = r112[r110];
        int r24 = r8;
        TextView r25 = new TextView(r32);
        final EditText r26 = r2;
        r25.setText(IosgramConfig.t(r113[r111], r113[r24]));
        IosFonts.textViewSetTypeface(r25, IosFonts.medium());
        IosFonts.textViewSetTextSize(r25, r24, 13.0f);
        r25.setTextColor(r12);
        r25.setGravity(17);
        HorizontalScrollView r27 = r21;
        int r28 = r111;
        r25.setPadding(AndroidUtilities.dp(14.0f), r28, AndroidUtilities.dp(14.0f), r28);
        GradientDrawable r29 = new GradientDrawable();
        r29.setColor(r3);
        r29.setCornerRadius(AndroidUtilities.dp(17.0f));
        r25.setBackground(r29);
        ?? r210 = r23;
        LinearLayout r30 = r22;
        final int r31 = r19;
        final EditText r34 = r20;
        final int r35 = r12;
        int r114 = r5;
        final int r36 = r3;
        r3 = r36;
        r25.setOnClickListener(new IosgramMiniAppTabSheet$$ExternalSyntheticLambda1(this, r26, r113, r34, r36, r35, r31));
        if (r110 >= (r112.length - 1)) goto L20;
        float r211 = 8.0f;
    L21:
        r30.addView(r25, LayoutHelper.createLinear(-2, 34, 0.0f, 0.0f, r211, 0.0f));
        r110 = r110 + 1;
        r12 = r35;
        r19 = r31;
        r5 = r114;
        r2 = r26;
        r20 = r34;
        r22 = r30;
        r21 = r27;
        r23 = r210;
        r8 = 1;
        r111 = 0;
        goto L15
    L20:
        r211 = 0.0f;
        goto L21
    L22:
        int r115 = r5;
        final int r37 = r19;
        final int r38 = r12;
        ?? r116 = r21;
        ?? r212 = r23;
        LinearLayout r39 = r22;
        final EditText r40 = r20;
        final EditText r41 = r2;
        r116.addView(r39);
        r14.addView(r116, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 16.0f));
        r14.addView(makeSectionLabel(r32, IosgramConfig.t("НАЗВАНИЕ НА ПАНЕЛИ ВКЛАДОК", "TAB BAR LABEL"), r115), LayoutHelper.createLinear(-1, -2, 4.0f, 0.0f, 4.0f, 6.0f));
        r14.addView(r40, LayoutHelper.createLinear(-1, 48, 0.0f, 0.0f, 0.0f, 16.0f));
        r14.addView(makeSectionLabel(r32, IosgramConfig.t("ЗНАЧОК ВКЛАДКИ", "TAB ICON"), r115), LayoutHelper.createLinear(-1, -2, 4.0f, 0.0f, 4.0f, 8.0f));
        GridLayout r42 = new GridLayout(r32);
        r42.setColumnCount(6);
        final int r43 = 0;
    L24:
        if (r43 >= 36) goto L26;
        FrameLayout r117 = new FrameLayout(r32);
        ImageView r118 = new ImageView(r32);
        r118.setScaleType(ImageView.ScaleType.FIT_CENTER);
        r118.setImageDrawable(IosgramTabGlyph.forMiniAppPreview(r43, 26));
        r117.addView(r118, LayoutHelper.createFrame(26, 26, 17));
        r117.setOnClickListener(new IosgramMiniAppTabSheet$$ExternalSyntheticLambda2(this, r43, r3, r38, r37));
        GridLayout.LayoutParams r44 = new GridLayout.LayoutParams();
        r44.width = 0;
        r44.height = AndroidUtilities.dp(48.0f);
        r44.columnSpec = GridLayout.spec(r43 % 6, 1.0f);
        int r213 = r43;
        r44.setMargins(AndroidUtilities.dp(3.0f), AndroidUtilities.dp(3.0f), AndroidUtilities.dp(3.0f), AndroidUtilities.dp(3.0f));
        r42.addView(r117, r44);
        this.iconCells[r213] = r117;
        this.iconImages[r213] = r118;
        r43 = r213 + 1;
        goto L24
    L26:
        refreshIconSelection(r3, r38, r37);
        r14.addView(r42, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 20.0f));
        TextView r45 = new TextView(r32);
        r45.setText(IosgramConfig.t("Сохранить вкладку", "Save Tab"));
        IosFonts.textViewSetTypeface(r45, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r45, 1, 16.0f);
        r45.setTextColor(-1);
        r45.setGravity(17);
        GradientDrawable r46 = new GradientDrawable();
        r46.setColor(r38);
        r46.setCornerRadius(AndroidUtilities.dp(25.0f));
        r45.setBackground(r46);
        r45.setOnClickListener(new IosgramMiniAppTabSheet$$ExternalSyntheticLambda3(this, r41, r40, r33));
        r14.addView(r45, LayoutHelper.createLinear(-1, 50));
        setCustomView(r212);
        return;
    L13:
        r1 = -1710614;
        goto L14
    L9:
        r15 = 855638016;
        goto L10
    L5:
        r4 = -855305;
        r7 = -16777216;
        r5 = -9605774;
        r3 = -1;
        goto L6
    }

    private /* synthetic */ void lambda$new$0(View r1) {
        dismiss();
    }

    private /* synthetic */ void lambda$new$1(EditText r1, String[] r2, EditText r3, int r4, int r5, int r6, View r7) {
        r1.setText(r2[2]);
        r1.setSelection(r1.getText().length());
        if (TextUtils.isEmpty(r3.getText()) == false) goto L9;
        r3.setText(IosgramConfig.t(r2[0], r2[1]));
    L9:
        this.selectedIcon = Integer.parseInt(r2[3]);     // Catch: Throwable -> L8
        refreshIconSelection(r4, r5, r6);     // Catch: Throwable -> L8
        return;
    }

    private /* synthetic */ void lambda$new$2(int r1, int r2, int r3, int r4, View r5) {
        this.selectedIcon = r1;
        refreshIconSelection(r2, r3, r4);
    }

    private /* synthetic */ void lambda$new$3(EditText r5, EditText r6, Runnable r7, View r8) {
        String r0 = "";
        if (r5.getText() != null) goto L5;
        String r9 = "";
    L7:
        if (TextUtils.isEmpty(r9) == true) goto L25;
        if (r9.startsWith("@") == false) goto L12;
        r9 = "https://t.me/" + r9.substring(1);
        goto L25
    L12:
        if (r9.startsWith("http://") == true) goto L25;
        if (r9.startsWith("https://") == true) goto L25;
        if (r9.startsWith("tg://") == true) goto L25;
        if (r9.startsWith("t.me/") == false) goto L21;
        r9 = "https://" + r9;
        goto L25
    L21:
        if (r9.contains(".") == true) goto L23;
        r9 = "https://t.me/" + r9;
        goto L25
    L23:
        r9 = "https://" + r9;
    L25:
        if (r6.getText() == null) goto L27;
        r0 = r6.getText().toString().trim();
    L27:
        IosgramTabs.saveMiniAppConfig(r9, r0, this.selectedIcon);
        AndroidUtilities.hideKeyboard(r5);
        dismiss();
        if (r7 == null) goto L31;
        r7.run();
        return;
    L31:
        return;
    L5:
        r9 = r5.getText().toString().trim();
        goto L7
    }

    private void refreshIconSelection(int r8, int r9, int r10) {
        int r1 = 0;
    L4:
        if (r1 >= 36) goto L23;
        FrameLayout r2 = this.iconCells[r1];
        if (r2 == null) goto L22;
        if (r1 != this.selectedIcon) goto L10;
        boolean r3 = true;
    L11:
        GradientDrawable r4 = new GradientDrawable();
        r4.setCornerRadius(AndroidUtilities.dp(14.0f));
        if (r3 == false) goto L14;
        r4.setColor((16777215 & r9) | 637534208);
        r4.setStroke(AndroidUtilities.dp(1.8f), r9);
    L15:
        r2.setBackground(r4);
        ImageView r5 = this.iconImages[r1];
        if (r5 == null) goto L22;
        if (r3 == false) goto L20;
        int r6 = r9;
    L21:
        r5.setColorFilter(new PorterDuffColorFilter(r6, PorterDuff.Mode.SRC_IN));
        goto L22
    L20:
        r6 = r10;
        goto L21
    L14:
        r4.setColor(r8);
        goto L15
    L10:
        r3 = false;
    L22:
        r1 = r1 + 1;
        goto L4
    }

    private static TextView makeSectionLabel(Context r1, String r2, int r3) {
        TextView r0 = new TextView(r1);
        r0.setText(r2);
        IosFonts.textViewSetTypeface(r0, IosFonts.regular());
        IosFonts.textViewSetTextSize(r0, 1, 12.0f);
        r0.setTextColor(r3);
        return r0;
    }

    private static EditText makeField(Context r2, int r3, int r4, int r5, String r6, String r7) {
        EditText r0 = new EditText(r2);
        IosFonts.textViewSetTypeface(r0, IosFonts.regular());
        IosFonts.textViewSetTextSize(r0, 1, 16.0f);
        r0.setTextColor(r4);
        r0.setHintTextColor(r5);
        r0.setHint(r6);
        r0.setText(r7);
        r0.setSingleLine(true);
        r0.setInputType(524289);
        r0.setImeOptions(6);
        r0.setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), 0);
        GradientDrawable r8 = new GradientDrawable();
        r8.setColor(r3);
        r8.setCornerRadius(AndroidUtilities.dp(24.0f));
        r0.setBackground(r8);
        return r0;
    }
}
