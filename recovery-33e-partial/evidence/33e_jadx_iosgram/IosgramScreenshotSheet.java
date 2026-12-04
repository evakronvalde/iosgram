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
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.content.FileProvider;
import j$.util.Comparator;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.regex.Pattern;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.DialogCell$;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramScreenshotSheet extends BottomSheet {
    private static final int[][] GRADIENTS = null;
    private static final Pattern REDACT_PATTERN = null;
    private final int account;
    private LinearLayout cardPreviewContainer;
    private final String chatTitle;
    private boolean darkBubbles;
    private int gradientIndex;
    private boolean hideNames;
    private boolean hideTimestamps;
    private final ArrayList<MessageObject> messages;
    private boolean redactSensitive;

    public static /* synthetic */ void $r8$lambda$CYJMQmxkkeH8O4UHFiImd1CCXCo(IosgramScreenshotSheet r0, Boolean r1) {
        r0.lambda$new$2(r1);
    }

    public static /* synthetic */ void $r8$lambda$T8jkLsbm7xpEPQd9OToptyKjsF0(IosgramScreenshotSheet r0, boolean[] r1, TextView r2, Utilities.Callback r3, View r4) {
        r0.lambda$makeToggleRow$7(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$UcE6qP7Azz4wa4AO5AgK_ktZ9WQ(IosgramScreenshotSheet r0, View r1) {
        r0.lambda$new$5(r1);
    }

    public static /* synthetic */ void $r8$lambda$_a14aqj10x7XIWtwVjK74FKNXa8(IosgramScreenshotSheet r0, Boolean r1) {
        r0.lambda$new$1(r1);
    }

    public static /* synthetic */ void $r8$lambda$c5AFh9JDw1N5ZZAnTzgcMiaeHVo(IosgramScreenshotSheet r0, Boolean r1) {
        r0.lambda$new$4(r1);
    }

    public static /* synthetic */ void $r8$lambda$h2s42aDL0gCuuPQPFSOvya5FsoY(IosgramScreenshotSheet r0, View r1) {
        r0.lambda$new$6(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$okZ2vwWmPm5FSp-vflAJBr87554, reason: not valid java name */
    public static /* synthetic */ void m4030$r8$lambda$okZ2vwWmPm5FSpvflAJBr87554(IosgramScreenshotSheet r0, int r1, LinearLayout r2, View r3) {
        r0.lambda$new$0(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$uOWOB6PstVzw2Iuq95ebSfusLn4(IosgramScreenshotSheet r0, Boolean r1) {
        r0.lambda$new$3(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetgradientIndex, reason: not valid java name */
    static /* bridge */ /* synthetic */ int m4031$$Nest$fgetgradientIndex(IosgramScreenshotSheet r0) {
        return r0.gradientIndex;
    }

    /* JADX INFO: renamed from: -$$Nest$sfgetGRADIENTS, reason: not valid java name */
    static /* bridge */ /* synthetic */ int[][] m4032$$Nest$sfgetGRADIENTS() {
        return GRADIENTS;
    }

    static {
        GRADIENTS = new int[][]{new int[]{-10778907, -13184548}, new int[]{-15458768, -14402731}, new int[]{-8453889, -2031361}, new int[]{-15623794, -13045891}, new int[]{-41107, -15503}, new int[]{-1710614, -3026474}};
        REDACT_PATTERN = Pattern.compile("(?iu)(@[a-z0-9_]{3,}|https?://\\S+|t\\.me/\\S+|\\+?\\d[\\d\\s()\\-]{7,}\\d)");
    }

    public IosgramScreenshotSheet(final Context r20, int r21, String r22, List<MessageObject> r23) {
        super(r20, false);
        this.messages = new ArrayList();
        this.hideNames = false;
        this.hideTimestamps = false;
        this.redactSensitive = false;
        this.darkBubbles = Theme.isCurrentThemeDark();
        this.gradientIndex = 0;
        this.account = r21;
        if (r22 == null) goto L5;
        String r2 = r22;
    L6:
        this.chatTitle = r2;
        if (r23 == null) goto L16;
        Iterator<MessageObject> r3 = r23.iterator();
    L10:
        if (r3.hasNext() == false) goto L16;
        MessageObject r4 = r3.next();
        if (r4 == null) goto L10;
        if (r4.messageOwner == null) goto L10;
        this.messages.add(r4);
    L16:
        Collections.sort(this.messages, Comparator.-CC.comparingInt(new DialogCell$.ExternalSyntheticLambda5()));
    L18:
        if (this.messages.size() <= 25) goto L20;
        this.messages.remove(0);
        goto L18
    L20:
        boolean r5 = Theme.isCurrentThemeDark();
        if (r5 == false) goto L23;
        int r6 = -14935010;
    L24:
        fixNavigationBar(r6);
        ScrollView r7 = new ScrollView(r20);
        r7.setVerticalScrollBarEnabled(false);
        LinearLayout r8 = new LinearLayout(r20);
        r8.setOrientation(1);
        r8.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(22.0f));
        r7.addView(r8, LayoutHelper.createFrame(-1, -2.0f));
        TextView r9 = new TextView(r20);
        IosFonts.textViewSetTypeface(r9, IosFonts.bold());
        IosFonts.textViewSetTextSize(r9, 1, 19.0f);
        if (r5 == false) goto L27;
        int r10 = -1;
    L28:
        r9.setTextColor(r10);
        r9.setGravity(17);
        r9.setText(IosgramConfig.t("Настройка скриншота", "Customize Screenshot"));
        r8.addView(r9, LayoutHelper.createLinear(-1, -2, 0.0f, 2.0f, 0.0f, 12.0f));
        LinearLayout r11 = new LinearLayout(r20);
        this.cardPreviewContainer = r11;
        r11.setOrientation(1);
        r8.addView(this.cardPreviewContainer, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 14.0f));
        final LinearLayout r12 = new LinearLayout(r20);
        r12.setOrientation(0);
        r12.setGravity(17);
        final int r13 = 0;
    L30:
        if (r13 >= GRADIENTS.length) goto L32;
        View r14 = new AnonymousClass1(this, r20, r13);
        r14.setOnClickListener(new IosgramScreenshotSheet$$ExternalSyntheticLambda0(this, r13, r12));
        r12.addView(r14, LayoutHelper.createLinear(38, 38, 4.0f, 0.0f, 4.0f, 0.0f));
        r13 = r13 + 1;
        goto L30
    L32:
        r8.addView(r12, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 12.0f));
        LinearLayout r15 = new LinearLayout(r20);
        r15.setOrientation(1);
        GradientDrawable r16 = new GradientDrawable();
        r16.setCornerRadius(AndroidUtilities.dp(16.0f));
        if (r5 == false) goto L35;
        int r17 = -13882322;
    L36:
        r16.setColor(r17);
        r15.setBackground(r16);
        r15.addView(makeToggleRow(r20, IosgramConfig.t("Скрыть имена и название чата", "Hide Names & Chat Title"), this.hideNames, new IosgramScreenshotSheet$$ExternalSyntheticLambda1(this), true));
        r15.addView(makeToggleRow(r20, IosgramConfig.t("Скрыть время сообщений", "Hide Timestamps"), this.hideTimestamps, new IosgramScreenshotSheet$$ExternalSyntheticLambda2(this), true));
        r15.addView(makeToggleRow(r20, IosgramConfig.t("Скрыть @юзернеймы, ссылки и телефоны", "Redact @Handles, Links & Phones"), this.redactSensitive, new IosgramScreenshotSheet$$ExternalSyntheticLambda3(this), true));
        r15.addView(makeToggleRow(r20, IosgramConfig.t("Тёмные облачка сообщений", "Dark Message Bubbles"), this.darkBubbles, new IosgramScreenshotSheet$$ExternalSyntheticLambda4(this), false));
        r8.addView(r15, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 16.0f));
        LinearLayout r18 = new LinearLayout(r20);
        r18.setOrientation(0);
        TextView r19 = createBtn(r20, IosgramConfig.t("Сохранить PNG", "Save PNG"), false);
        r19.setOnClickListener(new IosgramScreenshotSheet$$ExternalSyntheticLambda5(this));
        r18.addView(r19, LayoutHelper.createLinear(0, 48, 1.0f, 0, 0, 6, 0));
        TextView r1 = createBtn(r20, IosgramConfig.t("Поделиться", "Share"), true);
        r1.setOnClickListener(new IosgramScreenshotSheet$$ExternalSyntheticLambda6(this));
        r18.addView(r1, LayoutHelper.createLinear(0, 48, 1.0f, 6, 0, 0, 0));
        r8.addView(r18, LayoutHelper.createLinear(-1, -2));
        rebuildPreview();
        setCustomView(r7);
        return;
    L35:
        r17 = -1;
        goto L36
    L27:
        r10 = -16777216;
        goto L28
    L23:
        r6 = -855305;
        goto L24
    L5:
        r2 = "";
        goto L6
    }

    private /* synthetic */ void lambda$new$0(int r1, LinearLayout r2, View r3) {
        this.gradientIndex = r1;
        int r4 = 0;
    L4:
        if (r4 >= r2.getChildCount()) goto L6;
        r2.getChildAt(r4).invalidate();
        r4 = r4 + 1;
        goto L4
    L6:
        rebuildPreview();
    }

    private /* synthetic */ void lambda$new$1(Boolean r1) {
        this.hideNames = r1.booleanValue();
        rebuildPreview();
    }

    private /* synthetic */ void lambda$new$2(Boolean r1) {
        this.hideTimestamps = r1.booleanValue();
        rebuildPreview();
    }

    private /* synthetic */ void lambda$new$3(Boolean r1) {
        this.redactSensitive = r1.booleanValue();
        rebuildPreview();
    }

    private /* synthetic */ void lambda$new$4(Boolean r1) {
        this.darkBubbles = r1.booleanValue();
        rebuildPreview();
    }

    private /* synthetic */ void lambda$new$5(View r1) {
        exportCard(false);
    }

    private /* synthetic */ void lambda$new$6(View r1) {
        exportCard(true);
    }

    private View makeToggleRow(Context r11, String r12, boolean r13, final Utilities.Callback<Boolean> r14, boolean r15) {
        boolean r0 = Theme.isCurrentThemeDark();
        final boolean[] r2 = {r13};
        FrameLayout r16 = new FrameLayout(r11);
        LinearLayout r4 = new LinearLayout(r11);
        r4.setOrientation(0);
        r4.setGravity(16);
        r4.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(12.0f));
        TextView r5 = new TextView(r11);
        IosFonts.textViewSetTypeface(r5, IosFonts.regular());
        IosFonts.textViewSetTextSize(r5, 1, 15.5f);
        if (r0 == false) goto L5;
        int r7 = -1;
    L6:
        r5.setTextColor(r7);
        r5.setText(r12);
        r4.addView(r5, LayoutHelper.createLinear(0, -2, 1.0f));
        final TextView r17 = new TextView(r11);
        IosFonts.textViewSetTypeface(r17, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r17, 1, 13.0f);
        r17.setPadding(AndroidUtilities.dp(10.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(4.0f));
        updatePillStyle(r17, r2[0]);
        r4.addView(r17, LayoutHelper.createLinear(-2, -2));
        r4.setBackground(Theme.getSelectorDrawable(false));
        r4.setOnClickListener(new IosgramScreenshotSheet$$ExternalSyntheticLambda7(this, r2, r17, r14));
        r16.addView(r4, LayoutHelper.createFrame(-1, -2.0f));
        if (r15 == false) goto L13;
        View r10 = new View(r11);
        if (r0 == false) goto L11;
        int r18 = 587202559;
    L12:
        r10.setBackgroundColor(r18);
        r16.addView(r10, LayoutHelper.createFrame(-1, 0.6f, 80, 16.0f, 0.0f, 0.0f, 0.0f));
        goto L13
    L11:
        r18 = 369098752;
    L13:
        return r16;
    L5:
        r7 = -16777216;
        goto L6
    }

    private /* synthetic */ void lambda$makeToggleRow$7(boolean[] r2, TextView r3, Utilities.Callback r4, View r5) {
        r5.performHapticFeedback(3);     // Catch: Throwable -> L6
    L4:
        boolean r0 = !r2[0];
        r2[0] = r0;
        updatePillStyle(r3, r0);
        r4.run(Boolean.valueOf(r2[0]));
    }

    private void updatePillStyle(TextView r2, boolean r3) {
        GradientDrawable r1 = new GradientDrawable();
        r1.setCornerRadius(AndroidUtilities.dp(18.0f));
        if (r3 == false) goto L6;
        int r0 = IosColors.accent();
    L9:
        r1.setColor(r0);
        r2.setBackground(r1);
        if (r3 == false) goto L13;
        int r4 = -1;
    L16:
        r2.setTextColor(r4);
        if (r3 == false) goto L19;
        String r5 = "Вкл";
        String r6 = "On";
    L20:
        r2.setText(IosgramConfig.t(r5, r6));
        return;
    L19:
        r5 = "Выкл";
        r6 = "Off";
        goto L20
    L13:
        if (Theme.isCurrentThemeDark() == false) goto L15;
        r4 = -1712591883;
        goto L16
    L15:
        r4 = -1724105661;
        goto L16
    L6:
        if (Theme.isCurrentThemeDark() == false) goto L8;
        r0 = -12961220;
        goto L9
    L8:
        r0 = -1710614;
        goto L9
    }

    private TextView createBtn(Context r2, String r3, boolean r4) {
        TextView r1 = new TextView(r2);
        r1.setGravity(17);
        IosFonts.textViewSetTypeface(r1, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r1, 1, 16.0f);
        GradientDrawable r5 = new GradientDrawable();
        r5.setCornerRadius(AndroidUtilities.dp(25.0f));
        int r0 = -1;
        if (r4 == false) goto L6;
        r5.setColor(IosColors.accent());
        r1.setTextColor(-1);
    L9:
        r1.setBackground(r5);
        r1.setText(r3);
        return r1;
    L6:
        if (Theme.isCurrentThemeDark() == false) goto L8;
        r0 = -13882322;
    L8:
        r5.setColor(r0);
        r1.setTextColor(IosColors.accent());
        goto L9
    }

    private void rebuildPreview() {
        this.cardPreviewContainer.removeAllViews();
        this.cardPreviewContainer.addView(buildRenderablePoster(getContext()), LayoutHelper.createLinear(-1, -2));
    }

    private View buildRenderablePoster(final Context r30) {
        final int[] r2 = GRADIENTS[this.gradientIndex];
        LinearLayout r3 = new AnonymousClass2(this, r30, r2);
        r3.setOrientation(1);
        r3.setPadding(AndroidUtilities.dp(18.0f), AndroidUtilities.dp(18.0f), AndroidUtilities.dp(18.0f), AndroidUtilities.dp(16.0f));
        LinearLayout r5 = new LinearLayout(r30);
        r5.setOrientation(1);
        r5.setPadding(AndroidUtilities.dp(12.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(12.0f));
        GradientDrawable r7 = new GradientDrawable();
        r7.setCornerRadius(AndroidUtilities.dp(18.0f));
        if (this.darkBubbles == false) goto L5;
        int r4 = -585886698;
    L6:
        r7.setColor(r4);
        r5.setBackground(r7);
        if (this.hideNames == false) goto L9;
    L15:
        HashMap r6 = new HashMap();
        int r10 = 1;
        int r9 = 0;
    L17:
        if (r9 >= this.messages.size()) goto L71;
        MessageObject r11 = this.messages.get(r9);
        boolean r17 = r11.isOutOwner();
        LinearLayout r13 = new LinearLayout(r30);
        r13.setOrientation(1);
        r13.setPadding(AndroidUtilities.dp(12.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(7.0f));
        GradientDrawable r8 = new GradientDrawable();
        r8.setCornerRadius(AndroidUtilities.dp(15.0f));
        if (r17 == false) goto L22;
        r8.setColor(IosColors.accent());
    L26:
        r13.setBackground(r8);
        if (r17 == true) goto L37;
        long r14 = r11.getFromChatId();
        if (this.hideNames == false) goto L33;
        String r12 = (String) r6.get(Long.valueOf(r14));
        if (r12 != null) goto L35;
        StringBuilder r15 = new StringBuilder();
        r15.append(IosgramConfig.t("Собеседник ", "Participant "));
        r15.append(r10);
        r12 = r15.toString();
        r6.put(Long.valueOf(r14), r12);
        r10 = r10 + 1;
    L35:
        if (TextUtils.isEmpty(r12) == true) goto L37;
        TextView r16 = new TextView(r30);
        IosFonts.textViewSetTypeface(r16, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r16, 1, 12.0f);
        r16.setTextColor(IosColors.accent());
        r16.setText(r12);
        r13.addView(r16, LayoutHelper.createLinear(-2, -2, 0.0f, 0.0f, 0.0f, 2.0f));
        goto L37
    L33:
        r12 = resolveSenderName(r14);
    L37:
        String r18 = extractReadableText(r11);
        if (this.redactSensitive == false) goto L40;
        r18 = REDACT_PATTERN.matcher(r18).replaceAll("••••••");
    L40:
        TextView r19 = new TextView(r30);
        IosFonts.textViewSetTypeface(r19, IosFonts.regular());
        IosFonts.textViewSetTextSize(r19, 1, 15.0f);
        if (r17 == false) goto L43;
    L44:
        int r110 = -1;
    L46:
        r19.setTextColor(r110);
        r19.setText(Emoji.replaceEmoji(r18, r19.getPaint().getFontMetricsInt(), false));
        r13.addView(r19, LayoutHelper.createLinear(-2, -2));
        if (this.hideTimestamps == true) goto L61;
        if (r11.messageOwner == null) goto L61;
        if (r11.messageOwner.date <= 0) goto L61;
        TextView r20 = new TextView(r30);
        IosFonts.textViewSetTypeface(r20, IosFonts.regular());
        IosFonts.textViewSetTextSize(r20, 1, 10.5f);
        if (r17 == false) goto L56;
        int r111 = -1140850689;
    L59:
        r20.setTextColor(r111);
        r20.setGravity(5);
        r20.setText(LocaleController.getInstance().getFormatterDay().format(((long) r11.messageOwner.date) * 1000));
        r13.addView(r20, LayoutHelper.createLinear(-2, -2, 5, 0, 2, 0, 0));
        goto L61
    L56:
        if (this.darkBubbles == false) goto L58;
        r111 = -1997804555;
        goto L59
    L58:
        r111 = -2009318333;
    L61:
        if (r17 == false) goto L63;
        int r21 = 36;
        int r22 = 5;
    L64:
        if (r9 != 0) goto L66;
        int r23 = 0;
    L67:
        if (r17 == false) goto L69;
        int r24 = 0;
    L70:
        r5.addView(r13, LayoutHelper.createLinear(-2, -2, r22, r21, r23, r24, 0));
        r9 = r9 + 1;
        goto L17
    L69:
        r24 = 36;
        goto L70
    L66:
        r23 = 6;
        goto L67
    L63:
        r22 = 3;
        r21 = 0;
        goto L64
    L43:
        if (this.darkBubbles == true) goto L44;
        r110 = -16777216;
        goto L46
    L22:
        if (this.darkBubbles == false) goto L24;
        int r112 = -13882322;
    L25:
        r8.setColor(r112);
        goto L26
    L24:
        r112 = -1052684;
        goto L25
    L71:
        r3.addView(r5, LayoutHelper.createLinear(-1, -2));
        TextView r25 = new TextView(r30);
        IosFonts.textViewSetTypeface(r25, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r25, 1, 11.0f);
        if (this.gradientIndex != 5) goto L74;
        int r113 = -2009318333;
    L75:
        r25.setTextColor(r113);
        r25.setGravity(17);
        r25.setText("iOSgram");
        r3.addView(r25, LayoutHelper.createLinear(-1, -2, 0.0f, 8.0f, 0.0f, 0.0f));
        return r3;
    L74:
        r113 = -1140850689;
        goto L75
    L9:
        if (TextUtils.isEmpty(this.chatTitle) == true) goto L15;
        TextView r26 = new TextView(r30);
        IosFonts.textViewSetTypeface(r26, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r26, 1, 13.5f);
        if (this.darkBubbles == false) goto L13;
        int r27 = -855638017;
    L14:
        r26.setTextColor(r27);
        r26.setGravity(17);
        r26.setText(this.chatTitle);
        r5.addView(r26, LayoutHelper.createLinear(-1, -2, 0.0f, 0.0f, 0.0f, 8.0f));
        goto L15
    L13:
        r27 = -870573026;
        goto L14
    L5:
        r4 = -352321537;
        goto L6
    }

    private String resolveSenderName(long r3) {
        if (r3 <= 0) goto L9;
        TLRPC.User r2 = MessagesController.getInstance(this.account).getUser(Long.valueOf(r3));
        if (r2 != null) goto L7;
        return "";
    L7:
        return UserObject.getUserName(r2);
    L9:
        if (r3 >= 0) goto L14;
        TLRPC.Chat r4 = MessagesController.getInstance(this.account).getChat(Long.valueOf(-r3));
        if (r4 == null) goto L14;
        return r4.title;
    L14:
        return "";
    }

    private String extractReadableText(MessageObject r2) {
        if (TextUtils.isEmpty(r2.messageOwner.message) == true) goto L7;
        return r2.messageOwner.message;
    L7:
        if (TextUtils.isEmpty(r2.caption) == true) goto L11;
        return "📎 " + r2.caption;
    L11:
        if (r2.isVoice() == false) goto L15;
        return IosgramConfig.t("🎤 Голосовое сообщение", "🎤 Voice message");
    L15:
        if (r2.isRoundVideo() == false) goto L19;
        return IosgramConfig.t("🎥 Видеосообщение", "🎥 Video message");
    L19:
        if (r2.isSticker() == false) goto L23;
        return IosgramConfig.t("✨ Стикер", "✨ Sticker");
    L23:
        if (r2.isPhoto() == false) goto L27;
        return IosgramConfig.t("🖼 Фотография", "🖼 Photo");
    L27:
        if (r2.isVideo() == false) goto L31;
        return IosgramConfig.t("🎬 Видео", "🎬 Video");
    L31:
        return IosgramConfig.t("📄 Вложение", "📄 Attachment");
    }

    private void exportCard(boolean r9) {
        Bitmap r1 = null;
        View r2 = buildRenderablePoster(getContext());     // Catch: Throwable -> L23
        int r3 = AndroidUtilities.dp(380.0f);     // Catch: Throwable -> L23
        r2.measure(View.MeasureSpec.makeMeasureSpec(r3, 1073741824), 0);     // Catch: Throwable -> L23
        r2.layout(0, 0, r2.getMeasuredWidth(), r2.getMeasuredHeight());     // Catch: Throwable -> L23
        float r4 = 1080.0f / r3;     // Catch: Throwable -> L23
        r1 = Bitmap.createBitmap(1080, Math.max(1, Math.round(r2.getMeasuredHeight() * r4)), Bitmap.Config.ARGB_8888);     // Catch: Throwable -> L23
        Canvas r5 = new Canvas(r1);     // Catch: Throwable -> L23
        r5.scale(r4, r4);     // Catch: Throwable -> L23
        r2.draw(r5);     // Catch: Throwable -> L23
        File r6 = new File(AndroidUtilities.getCacheDir(), "iosgram_shot_" + System.currentTimeMillis() + ".png");     // Catch: Throwable -> L23
        FileOutputStream r7 = new FileOutputStream(r6);     // Catch: Throwable -> L23
        r1.compress(Bitmap.CompressFormat.PNG, 100, r7);     // Catch: Throwable -> L15
        r7.close();     // Catch: Throwable -> L23
        if (r9 == false) goto L10;
        Uri r10 = FileProvider.getUriForFile(getContext(), ApplicationLoader.getApplicationId() + ".provider", r6);     // Catch: Throwable -> L23
        Intent r0 = new Intent("android.intent.action.SEND");     // Catch: Throwable -> L23
        r0.setType("image/png");     // Catch: Throwable -> L23
        r0.putExtra("android.intent.extra.STREAM", r10);     // Catch: Throwable -> L23
        r0.addFlags(1);     // Catch: Throwable -> L23
        if ((getContext() instanceof Activity) == false) goto L11;
        getContext().startActivity(Intent.createChooser(r0, IosgramConfig.t("Поделиться скриншотом", "Share Screenshot")));     // Catch: Throwable -> L23
    L11:
        dismiss();     // Catch: Throwable -> L23
        if (r1 == null) goto L42;
        r1.recycle();
        return;
    L42:
        return;
    L10:
        MediaController.saveFile(r6.getAbsolutePath(), getContext(), 0, null, "image/png", null);     // Catch: Throwable -> L23
        goto L11
    L15:
        th = move-exception;
        r7.close();     // Catch: Throwable -> L19
    L41:
        throw th;     // Catch: Throwable -> L23
    L19:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L23
        throw th;     // Catch: Throwable -> L23
    L23:
        th = move-exception;
        FileLog.e(th);     // Catch: Throwable -> L29
        if (r1 == null) goto L43;
        r1.recycle();
        return;
    L43:
        return;
    L29:
        th = move-exception;
        if (r1 == null) goto L44;
        r1.recycle();
        throw th;
    L44:
        throw th;
    }
}
