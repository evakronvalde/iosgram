package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.ArrayList;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramUpdateActivity extends UniversalFragment implements IosgramUpdates.Listener {
    private static final int ID_AUTO = 2;
    private static final int ID_CANCEL = 5;
    private static final int ID_CHECK = 3;
    private static final int ID_INSTALL = 4;
    private static final int ID_MARK_CURRENT = 6;
    private static final int ID_URL = 1;
    private HeaderView header;

    private class HeaderView extends FrameLayout {
        private final IconView icon;
        private final ProgressLine line;
        private final TextView name;
        private final TextView status;
        final /* synthetic */ IosgramUpdateActivity this$0;

        HeaderView(IosgramUpdateActivity r10, Context r11) {
            this.this$0 = r10;
            super(r11);
            IconView r12 = new IconView(r11);
            this.icon = r12;
            addView(r12, LayoutHelper.createFrame(76, 76.0f, 49, 0.0f, 18.0f, 0.0f, 0.0f));
            TextView r13 = new TextView(r11);
            this.name = r13;
            IosFonts.textViewSetTypeface(r13, IosFonts.semibold());
            IosFonts.textViewSetTextSize(r13, 1, 17.0f);
            r13.setGravity(17);
            addView(r13, LayoutHelper.createFrame(-1, -2.0f, 48, 24.0f, 104.0f, 24.0f, 0.0f));
            TextView r14 = new TextView(r11);
            this.status = r14;
            IosFonts.textViewSetTypeface(r14, IosFonts.regular());
            IosFonts.textViewSetTextSize(r14, 1, 15.0f);
            r14.setGravity(17);
            r14.setLineSpacing(AndroidUtilities.dp(2.0f), 1.0f);
            addView(r14, LayoutHelper.createFrame(-1, -2.0f, 48, 32.0f, 132.0f, 32.0f, 0.0f));
            ProgressLine r15 = new ProgressLine(r11);
            this.line = r15;
            addView(r15, LayoutHelper.createFrame(-1, 22.0f, 48, 48.0f, 0.0f, 48.0f, 0.0f));
        }

        @Override // android.widget.FrameLayout, android.view.View
        protected void onMeasure(int r5, int r6) {
            int r7 = View.MeasureSpec.getSize(r5);
            boolean r2 = false;
            this.status.measure(View.MeasureSpec.makeMeasureSpec(r7 - AndroidUtilities.dp(64.0f), 1073741824), 0);
            int r8 = AndroidUtilities.dp(132.0f) + this.status.getMeasuredHeight();
            if (this.line.getVisibility() != 0) goto L5;
            r2 = true;
        L5:
            FrameLayout.LayoutParams r0 = (FrameLayout.LayoutParams) this.line.getLayoutParams();
            r0.topMargin = AndroidUtilities.dp(8.0f) + r8;
            if (r2 == false) goto L8;
            float r1 = 34.0f;
        L9:
            super.onMeasure(r5, View.MeasureSpec.makeMeasureSpec(r8 + AndroidUtilities.dp(r1), 1073741824));
            return;
        L8:
            r1 = 18.0f;
            goto L9
        }

        void update() {
            int r0 = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
            int r1 = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2);
            this.name.setTextColor(r0);
            this.status.setTextColor(r1);
            this.name.setText("iOSgram " + IosgramUpdates.versionName() + " (33e)");
            IosgramUpdates.Info r2 = IosgramUpdates.available();
            String r3 = "";
            switch(IosgramUpdates.state()) {
                case 1: goto L40;
                case 2: goto L39;
                case 3: goto L11;
                case 4: goto L11;
                case 5: goto L11;
                case 6: goto L7;
                default: goto L5;
            };
        L7:
            StringBuilder r4 = new StringBuilder();
            r4.append(IosgramConfig.t("Не удалось проверить обновление", "Unable to Check for Update"));
            if (TextUtils.isEmpty(IosgramUpdates.error()) == true) goto L10;
            r3 = "\n" + IosgramUpdates.error();
        L10:
            r4.append(r3);
            String r5 = r4.toString();
        L42:
            this.status.setText(r5);
            ProgressLine r6 = this.line;
            if (IosgramUpdates.state() != 4) goto L45;
            int r7 = 0;
        L46:
            r6.setVisibility(r7);
            this.line.invalidate();
            requestLayout();
            return;
        L45:
            r7 = 8;
            goto L46
        L11:
            StringBuilder r8 = new StringBuilder();
            if (r2 != null) goto L14;
        L16:
            r8.append(IosgramConfig.t("Доступна новая сборка", "A new build is available"));
        L18:
            if (r2 != null) goto L20;
        L22:
            if (r2 == null) goto L27;
            if (r2.modified <= 0) goto L27;
            r8.append("\n");
            r8.append(LocaleController.formatDateTime(r2.modified / 1000, true));
        L27:
            if (IosgramUpdates.state() != 4) goto L36;
            r8.append("\n");
            r8.append(IosgramConfig.t("Загрузка… ", "Downloading… "));
            if (IosgramUpdates.totalBytes() <= 0) goto L32;
            r8.append(Math.round(IosgramUpdates.progress() * 100.0f));
            r8.append("%, ");
            r8.append(AndroidUtilities.formatFileSize(IosgramUpdates.downloadedBytes()));
            r8.append(" / ");
            r8.append(AndroidUtilities.formatFileSize(IosgramUpdates.totalBytes()));
        L38:
            r5 = r8.toString();
            goto L42
        L32:
            if (IosgramUpdates.downloadedBytes() <= 0) goto L34;
            r8.append(AndroidUtilities.formatFileSize(IosgramUpdates.downloadedBytes()));
            goto L38
        L34:
            r8.append(Math.round(IosgramUpdates.progress() * 100.0f));
            r8.append("%");
            goto L38
        L36:
            if (IosgramUpdates.state() != 5) goto L38;
            r8.append("\n");
            r8.append(IosgramConfig.t("Загружено, можно устанавливать", "Downloaded, ready to install"));
            goto L38
        L20:
            if (r2.size <= 0) goto L22;
            r8.append(", ");
            r8.append(IosgramUpdateActivity.m4078$$Nest$smsize(r2.size));
            goto L22
        L14:
            if (TextUtils.isEmpty(r2.version) == true) goto L16;
            r8.append(IosgramConfig.t("Доступна версия ", "Version "));
            r8.append(r2.version);
            r8.append(IosgramConfig.t("", " available"));
            goto L18
        L39:
            r5 = IosgramConfig.t("Установлена последняя версия iOSgram.", "iOSgram is up to date.");
            goto L42
        L40:
            r5 = IosgramConfig.t("Проверка наличия обновлений…", "Checking for Update…");
            goto L42
        L5:
            if (TextUtils.isEmpty(IosgramUpdates.url()) == false) goto L41;
            r5 = IosgramConfig.t("Укажите ссылку на обновление ниже — и iOSgram сможет обновляться сам.", "Set the update link below so iOSgram can update itself.");
            goto L42
        L41:
            r5 = IosgramConfig.t("Нажмите «Проверить обновления».", "Tap Check for Updates.");
            goto L42
        }
    }

    private static class IconView extends View {
        private final RectF r;

        IconView(Context r1) {
            super(r1);
            this.r = new RectF();
        }

        @Override // android.view.View
        protected void onDraw(Canvas r5) {
            this.r.set(0.0f, 0.0f, getWidth(), getHeight());
            IosgramAppIcon.draw(r5, this.r, IosgramAppIcon.color(IosgramAppIcon.currentBg()), IosgramAppIcon.color(IosgramAppIcon.currentGlyph()), false);
        }
    }

    private static class ProgressLine extends View {
        private final Paint p;
        private final RectF r;

        ProgressLine(Context r2) {
            super(r2);
            Paint r3 = new Paint(1);
            IosFonts.onNewPaint(r3);
            this.p = r3;
            this.r = new RectF();
        }

        @Override // android.view.View
        protected void onDraw(Canvas r8) {
            float r0 = AndroidUtilities.dp(5.0f);
            float r1 = (getHeight() - r0) / 2.0f;
            this.r.set(0.0f, r1, getWidth(), r1 + r0);
            Paint r2 = this.p;
            if (Theme.isCurrentThemeDark() == false) goto L5;
            int r3 = -12961220;
        L6:
            r2.setColor(r3);
            float r4 = r0 / 2.0f;
            r8.drawRoundRect(this.r, r4, r4, this.p);
            this.r.right = getWidth() * IosgramUpdates.progress();
            this.p.setColor(IosColors.accent());
            r8.drawRoundRect(this.r, r4, r4, this.p);
            return;
        L5:
            r3 = -1710614;
            goto L6
        }
    }

    public static /* synthetic */ void $r8$lambda$CVq7FKcL4IRyEDSI6BVNCJZf4F8(IosgramUpdateActivity r0, EditTextBoldCursor r1, AlertDialog r2, int r3) {
        r0.lambda$askUrl$0(r1, r2, r3);
    }

    /* JADX INFO: renamed from: -$$Nest$smsize, reason: not valid java name */
    static /* bridge */ /* synthetic */ String m4078$$Nest$smsize(long r0) {
        return size(r0);
    }

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    protected boolean onLongClick(UItem r1, View r2, int r3, float r4, float r5) {
        return false;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    public IosgramUpdateActivity() {
    }

    public static CharSequence title() {
        return IosgramConfig.t("Обновление ПО", "Software Update");
    }

    public boolean onFragmentCreate() {
        IosgramUpdates.addListener(this);
        return super.onFragmentCreate();
    }

    public void onFragmentDestroy() {
        IosgramUpdates.removeListener(this);
        super.onFragmentDestroy();
    }

    public View createView(Context r3) {
        setHasOwnBackground(true);
        this.header = new HeaderView(this, r3);
        this.fragmentView = super.createView(r3);
        this.listView.setSections();
        this.listView.setSectionsDrawBackground(true);
        return this.fragmentView;
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    protected CharSequence getTitle() {
        return title();
    }

    @Override // org.telegram.ui.iosgram.IosgramUpdates.Listener
    public void onUpdateStateChanged() {
        HeaderView r0 = this.header;
        if (r0 == null) goto L6;
        r0.update();
    L6:
        if (this.listView != null) goto L8;
        return;
    L8:
        if (this.listView.adapter == null) goto L12;
        this.listView.adapter.update(true);
        return;
    }

    private static String size(long r2) {
        if (r2 > 0) goto L5;
        return "";
    L5:
        return AndroidUtilities.formatFileSize(r2);
    }

    protected void fillItems(ArrayList<UItem> r7, UniversalAdapter r8) {
        HeaderView r9 = this.header;
        if (r9 != null) goto L5;
        r9 = new HeaderView(this, getContext());
        this.header = r9;
    L5:
        r9.update();
        r7.add(UItem.asCustom(this.header));
        int r6 = IosgramUpdates.state();
        IosgramUpdates.Info r10 = IosgramUpdates.available();
        boolean r0 = TextUtils.isEmpty(IosgramUpdates.url());
        if (r6 == 3) goto L9;
        if (r6 == 5) goto L9;
        if (r6 == 4) goto L9;
    L27:
        r7.add(UItem.asHeader(IosgramConfig.t("Проверка", "Check")));
        if (r6 != 1) goto L30;
        String r11 = "Проверяем…";
        String r2 = "Checking…";
    L31:
        r7.add(UItem.asButton(3, IosgramConfig.t(r11, r2)).accent());
        UItem r12 = UItem.asCheck(2, IosgramConfig.t("Проверять автоматически", "Automatic Check")).setChecked(IosgramUpdates.autoCheck());
        r12.iconResId = R$drawable.ios_item_list_icons_clock;
        r7.add(r12);
        long r1 = IosgramUpdates.lastCheck();
        StringBuilder r13 = new StringBuilder();
        r13.append(IosgramConfig.t("Раз в сутки при запуске; о новой сборке расскажет плашка внизу экрана. Загрузка и установка — только по вашему нажатию.", "Once a day on launch; a new build is announced at the bottom of the screen. Download and install only when you tap."));
        if (r1 <= 0) goto L34;
        String r3 = "\n" + IosgramConfig.t("Последняя проверка: ", "Last check: ") + LocaleController.formatDateTime(r1 / 1000, true);
    L35:
        r13.append(r3);
        r7.add(UItem.asShadow(r13.toString()));
        r7.add(UItem.asHeader(IosgramConfig.t("Источник", "Source")));
        int r14 = R$drawable.ios_item_list_icons_link;
        String r4 = IosgramConfig.t("Ссылка на обновление", "Update Link");
        if (r0 == true) goto L38;
        String r5 = shortUrl(IosgramUpdates.url());
    L39:
        r7.add(UItem.asButton(1, r14, r4, r5));
        r7.add(UItem.asShadow(IosgramConfig.t("Адрес, по которому сразу скачивается файл сборки iOSgram (.apk) — например, файл в релизе GitHub, на вашем сервере или в облаке с прямым скачиванием. iOSgram проверяет, изменился ли файл, и предлагает поставить новый. Можно указать и JSON-файл вида {\"version\": \"30n\", \"url\": \"…apk\", \"notes\": \"…\"} — тогда видны номер версии и описание. Сборки Telegram сюда не приходят.", "An address that downloads an iOSgram build (.apk) right away — e.g. a GitHub release asset, your server or a cloud direct-download link. iOSgram checks whether the file changed and offers to install it. A JSON file like {\"version\": \"30n\", \"url\": \"…apk\", \"notes\": \"…\"} also works and shows the version and notes. Telegram builds never arrive here.")));
        return;
    L38:
        r5 = IosgramConfig.t("Не задана", "Not Set");
        goto L39
    L34:
        r3 = "";
        goto L35
    L30:
        r11 = "Проверить обновления";
        r2 = "Check for Updates";
    L9:
        r7.add(UItem.asHeader(IosgramConfig.t("Доступно", "Available")));
        if (r6 != 4) goto L12;
        r7.add(UItem.asButton(5, IosgramConfig.t("Отменить загрузку", "Cancel Download")).red());
    L16:
        if (r10 != null) goto L18;
    L21:
        StringBuilder r15 = new StringBuilder();
        if (r10 != null) goto L24;
    L26:
        r15.append(IosgramConfig.t("Обновление ставится поверх, чаты и настройки сохраняются. Сборка должна быть подписана тем же ключом, что и установленная.", "The update installs over this one; chats and settings stay. The build must be signed with the same key."));
        r7.add(UItem.asShadow(r15.toString()));
        goto L27
    L24:
        if (TextUtils.isEmpty(r10.notes) == true) goto L26;
        r15.append(r10.notes);
        r15.append("\n\n");
        goto L26
    L18:
        if (r10.fingerprint.startsWith("v:") == true) goto L21;
        if (r6 == 4) goto L21;
        r7.add(UItem.asButton(6, IosgramConfig.t("Эта сборка уже установлена", "This Build Is Installed")));
        goto L21
    L12:
        if (r6 != 5) goto L14;
        String r16 = "Установить";
        String r17 = "Install";
    L15:
        r7.add(UItem.asButton(4, IosgramConfig.t(r16, r17)).accent());
        goto L16
    L14:
        r16 = "Загрузить и установить";
        r17 = "Download and Install";
        goto L15
    }

    private static String shortUrl(String r3) {
        String r4 = r3.replaceFirst("^https?://", "");
        if (r4.length() > 26) goto L5;
        return r4;
    L5:
        return r4.substring(0, 12) + "…" + r4.substring(r4.length() - 12);
    }

    protected void onClick(UItem r1, View r2, int r3, float r4, float r5) {
        switch(r1.id) {
            case 1: goto L29;
            case 2: goto L25;
            case 3: goto L20;
            case 4: goto L12;
            case 5: goto L9;
            case 6: goto L5;
            default: goto L34;
        };
    L5:
        IosgramUpdates.Info r6 = IosgramUpdates.available();
        if (r6 == null) goto L31;
        getContext().getSharedPreferences("iosgram", 0).edit().putString("upd_installed_fp", r6.fingerprint).apply();
        IosgramUpdates.check(null);
        return;
    L31:
        return;
    L9:
        IosgramUpdates.cancelDownload();
        return;
    L25:
        boolean r0 = !IosgramUpdates.autoCheck();
        IosgramUpdates.setAutoCheck(r0);
        if ((r2 instanceof TextCheckCell) == false) goto L33;
        ((TextCheckCell) r2).setChecked(r0);
        return;
    L33:
        return;
    L29:
        askUrl();
        return;
    L34:
        return;
    L12:
        if (IosgramUpdates.state() == 5) goto L14;
        IosgramUpdates.download();
        return;
    L14:
        if (IosgramUpdates.install(getParentActivity()) == true) goto L32;
        BulletinFactory.of(this).createSimpleBulletin(R$raw.info, IosgramConfig.t("Разрешите установку приложений для iOSgram и нажмите «Установить» ещё раз.", "Allow installing apps for iOSgram and tap Install again.")).show();
        return;
    L32:
        return;
    L20:
        if (TextUtils.isEmpty(IosgramUpdates.url()) == false) goto L23;
        askUrl();
        return;
    L23:
        IosgramUpdates.check(null);
    }

    private void askUrl() {
        Activity r0 = getParentActivity();
        if (r0 != null) goto L5;
        return;
    L5:
        final EditTextBoldCursor r1 = new EditTextBoldCursor(r0);
        IosFonts.textViewSetTextSize(r1, 1, 16.0f);
        IosFonts.textViewSetTypeface(r1, IosFonts.regular());
        r1.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        r1.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        r1.setHint("https://…/iosgram.apk");
        r1.setSingleLine(true);
        r1.setInputType(17);
        r1.setImeOptions(6);
        r1.setCursorColor(IosColors.accent());
        r1.setCursorSize(AndroidUtilities.dp(19.0f));
        r1.setCursorWidth(1.5f);
        GradientDrawable r2 = new GradientDrawable();
        r2.setCornerRadius(AndroidUtilities.dp(10.0f));
        if (Theme.isCurrentThemeDark() == false) goto L8;
        int r4 = -13882322;
    L9:
        r2.setColor(r4);
        r1.setBackground(r2);
        r1.setPadding(AndroidUtilities.dp(12.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(12.0f), AndroidUtilities.dp(10.0f));
        r1.setText(IosgramUpdates.url());
        r1.setSelection(r1.length());
        FrameLayout r3 = new FrameLayout(r0);
        r3.addView(r1, LayoutHelper.createFrame(-1, -2.0f, 48, 22.0f, 6.0f, 22.0f, 4.0f));
        AlertDialog r5 = new AlertDialog.Builder(r0).setTitle(IosgramConfig.t("Ссылка на обновление", "Update Link")).setMessage(IosgramConfig.t("APK-файл или JSON-манифест", "An APK file or a JSON manifest")).setView(r3).setPositiveButton(IosgramConfig.t("Готово", "Done"), new IosgramUpdateActivity$$ExternalSyntheticLambda0(this, r1)).setNegativeButton(IosgramConfig.t("Отмена", "Cancel"), null).create();
        r5.setOnShowListener(new IosgramUpdateActivity$$ExternalSyntheticLambda1(r1));
        showDialog(r5);
        return;
    L8:
        r4 = -1052684;
        goto L9
    }

    private /* synthetic */ void lambda$askUrl$0(EditTextBoldCursor r1, AlertDialog r2, int r3) {
        if (r1.getText() != null) goto L5;
        String r4 = "";
    L7:
        if (r4.isEmpty() == false) goto L9;
    L11:
        IosgramUpdates.setUrl(r4);
        if (r4.isEmpty() == true) goto L14;
        IosgramUpdates.check(null);
    L14:
        onUpdateStateChanged();
        return;
    L9:
        if (r4.matches("(?i)^https?://.*") == true) goto L11;
        r4 = "https://" + r4;
        goto L11
    L5:
        r4 = r1.getText().toString().trim();
        goto L7
    }

    static /* synthetic */ void lambda$askUrl$1(EditTextBoldCursor r0, DialogInterface r1) {
        r0.requestFocus();
        AndroidUtilities.showKeyboard(r0);
    }
}
