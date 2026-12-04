package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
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
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;

/**
 * #72 M4: «Обновление ПО» of iOSgram, laid out like iOS Settings → General → Software Update: the app icon and the
 * version on top, the state line (checking / up to date / new build with its notes), «Загрузить и установить» with a
 * progress bar, the update link and the automatic check.
 */
public class IosgramUpdateActivity extends UniversalFragment implements IosgramUpdates.Listener {

    private static final int ID_URL = 1, ID_AUTO = 2, ID_CHECK = 3, ID_INSTALL = 4, ID_CANCEL = 5, ID_MARK_CURRENT = 6;

    private HeaderView header;

    public static CharSequence title() {
        return t("Обновление ПО", "Software Update");
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public boolean onFragmentCreate() {
        IosgramUpdates.addListener(this);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        IosgramUpdates.removeListener(this);
        super.onFragmentDestroy();
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        header = new HeaderView(context);
        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        return fragmentView;
    }

    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    protected CharSequence getTitle() {
        return title();
    }

    @Override
    public void onUpdateStateChanged() {
        if (header != null) header.update();
        if (listView != null && listView.adapter != null) listView.adapter.update(true);
    }

    private static String size(long bytes) {
        return bytes > 0 ? AndroidUtilities.formatFileSize(bytes) : "";
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (header == null) header = new HeaderView(getContext());
        header.update();
        items.add(UItem.asCustom(header));

        final int state = IosgramUpdates.state();
        final IosgramUpdates.Info info = IosgramUpdates.available();
        final boolean hasUrl = !TextUtils.isEmpty(IosgramUpdates.url());

        if (state == IosgramUpdates.STATE_AVAILABLE || state == IosgramUpdates.STATE_READY || state == IosgramUpdates.STATE_DOWNLOADING) {
            items.add(UItem.asHeader(t("Доступно", "Available")));
            if (state == IosgramUpdates.STATE_DOWNLOADING) {
                items.add(UItem.asButton(ID_CANCEL, t("Отменить загрузку", "Cancel Download")).red());
            } else {
                items.add(UItem.asButton(ID_INSTALL, state == IosgramUpdates.STATE_READY ? t("Установить", "Install") : t("Загрузить и установить", "Download and Install")).accent());
            }
            if (info != null && !info.fingerprint.startsWith("v:") && state != IosgramUpdates.STATE_DOWNLOADING) {
                items.add(UItem.asButton(ID_MARK_CURRENT, t("Эта сборка уже установлена", "This Build Is Installed")));
            }
            final StringBuilder sb = new StringBuilder();
            if (info != null && !TextUtils.isEmpty(info.notes)) sb.append(info.notes).append("\n\n");
            sb.append(t("Обновление ставится поверх, чаты и настройки сохраняются. Сборка должна быть подписана тем же ключом, что и установленная.",
                "The update installs over this one; chats and settings stay. The build must be signed with the same key."));
            items.add(UItem.asShadow(sb.toString()));
        }

        items.add(UItem.asHeader(t("Проверка", "Check")));
        items.add(UItem.asButton(ID_CHECK, state == IosgramUpdates.STATE_CHECKING ? t("Проверяем…", "Checking…") : t("Проверить обновления", "Check for Updates")).accent());
        final UItem auto = UItem.asCheck(ID_AUTO, t("Проверять автоматически", "Automatic Check")).setChecked(IosgramUpdates.autoCheck());
        auto.iconResId = org.telegram.messenger.R.drawable.ios_item_list_icons_clock; // #97: icons on every setting row
        items.add(auto);
        final long last = IosgramUpdates.lastCheck();
        items.add(UItem.asShadow(t("Раз в сутки при запуске; о новой сборке расскажет плашка внизу экрана. Загрузка и установка — только по вашему нажатию.",
            "Once a day on launch; a new build is announced at the bottom of the screen. Download and install only when you tap.")
            + (last > 0 ? "\n" + t("Последняя проверка: ", "Last check: ") + LocaleController.formatDateTime(last / 1000, true) : "")));

        items.add(UItem.asHeader(t("Источник", "Source")));
        items.add(UItem.asButton(ID_URL, org.telegram.messenger.R.drawable.ios_item_list_icons_link, t("Ссылка на обновление", "Update Link"), hasUrl ? shortUrl(IosgramUpdates.url()) : t("Не задана", "Not Set")));
        items.add(UItem.asShadow(t("Укажите HTTPS-ссылку на JSON-манифест, например {\"version\": \"33e\", \"url\": \"https://…/app.apk\", \"sha256\": \"64 шестнадцатеричных символа\", \"notes\": \"…\"}. Контрольная сумма обязательна; перенаправления на HTTP и прямые ссылки на APK не принимаются. Перед установкой также проверяется подпись приложения. Сборки Telegram сюда не приходят.",
            "Use an HTTPS JSON manifest, for example {\"version\": \"33e\", \"url\": \"https://…/app.apk\", \"sha256\": \"64 hexadecimal characters\", \"notes\": \"…\"}. The checksum is required; HTTP redirects and direct APK links are rejected. The app signing identity is also checked before installation. Telegram builds never arrive here.")));
    }

    private static String shortUrl(String url) {
        String s = url.replaceFirst("^https?://", "");
        return s.length() > 26 ? s.substring(0, 12) + "…" + s.substring(s.length() - 12) : s;
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        switch (item.id) {
            case ID_URL:
                askUrl();
                break;
            case ID_AUTO: {
                final boolean v = !IosgramUpdates.autoCheck();
                IosgramUpdates.setAutoCheck(v);
                if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(v);
                break;
            }
            case ID_CHECK:
                if (TextUtils.isEmpty(IosgramUpdates.url())) {
                    askUrl();
                } else {
                    IosgramUpdates.check(null);
                }
                break;
            case ID_INSTALL:
                if (IosgramUpdates.state() == IosgramUpdates.STATE_READY) {
                    if (!IosgramUpdates.install(getParentActivity())) {
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.info,
                            t("Разрешите установку приложений для " + IosgramConfig.APP_NAME + " и нажмите «Установить» ещё раз.",
                                "Allow installing apps for " + IosgramConfig.APP_NAME + " and tap Install again.")).show();
                    }
                } else {
                    IosgramUpdates.download();
                }
                break;
            case ID_CANCEL:
                IosgramUpdates.cancelDownload();
                break;
            case ID_MARK_CURRENT: {
                final IosgramUpdates.Info info = IosgramUpdates.available();
                if (info == null) return;
                getContext().getSharedPreferences("iosgram", Context.MODE_PRIVATE).edit().putString("upd_installed_fp", info.fingerprint).apply();
                IosgramUpdates.check(null);
                break;
            }
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    private void askUrl() {
        final Context context = getParentActivity();
        if (context == null) return;
        final EditTextBoldCursor edit = new EditTextBoldCursor(context);
        edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        edit.setTypeface(IosFonts.regular());
        edit.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        edit.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        edit.setHint("https://…/iosgram.apk");
        edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        edit.setImeOptions(EditorInfo.IME_ACTION_DONE);
        edit.setCursorColor(org.telegram.ui.ios.IosColors.accent());
        edit.setCursorSize(dp(19));
        edit.setCursorWidth(1.5f);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(10));
        bg.setColor(Theme.isCurrentThemeDark() ? 0xFF2C2C2E : 0xFFEFEFF4);
        edit.setBackground(bg);
        edit.setPadding(dp(12), dp(10), dp(12), dp(10));
        edit.setText(IosgramUpdates.url());
        edit.setSelection(edit.length());
        final FrameLayout wrap = new FrameLayout(context);
        wrap.addView(edit, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 22, 6, 22, 4));
        final AlertDialog d = new AlertDialog.Builder(context)
            .setTitle(t("Ссылка на обновление", "Update Link"))
            .setMessage(t("HTTPS JSON-манифест с обязательным SHA-256", "HTTPS JSON manifest with required SHA-256"))
            .setView(wrap)
            .setPositiveButton(t("Готово", "Done"), (di, w) -> {
                String url = edit.getText() == null ? "" : edit.getText().toString().trim();
                if (!url.isEmpty() && !url.matches("(?i)^https?://.*")) url = "https://" + url;
                IosgramUpdates.setUrl(url);
                if (!url.isEmpty()) IosgramUpdates.check(null);
                onUpdateStateChanged();
            })
            .setNegativeButton(t("Отмена", "Cancel"), null)
            .create();
        d.setOnShowListener(di -> {
            edit.requestFocus();
            AndroidUtilities.showKeyboard(edit);
        });
        showDialog(d);
    }

    /** iOS Software Update header: icon, «iOSgram 13.2.2 (30m)», the state line and the progress bar. */
    private class HeaderView extends FrameLayout {
        private final IconView icon;
        private final TextView name, status;
        private final ProgressLine line;

        HeaderView(Context context) {
            super(context);
            icon = new IconView(context);
            addView(icon, LayoutHelper.createFrame(76, 76, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 18, 0, 0));
            name = new TextView(context);
            name.setTypeface(IosFonts.semibold());
            name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            name.setGravity(Gravity.CENTER);
            addView(name, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 24, 104, 24, 0));
            status = new TextView(context);
            status.setTypeface(IosFonts.regular());
            status.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            status.setGravity(Gravity.CENTER);
            status.setLineSpacing(dp(2), 1f);
            addView(status, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 32, 132, 32, 0));
            line = new ProgressLine(context);
            addView(line, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 22, Gravity.TOP, 48, 0, 48, 0));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int w = MeasureSpec.getSize(widthMeasureSpec);
            status.measure(MeasureSpec.makeMeasureSpec(w - dp(64), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            final int statusBottom = dp(132) + status.getMeasuredHeight();
            final boolean showLine = line.getVisibility() == VISIBLE;
            ((LayoutParams) line.getLayoutParams()).topMargin = statusBottom + dp(8);
            final int h = statusBottom + (showLine ? dp(34) : dp(18));
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }

        void update() {
            final int textColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
            final int gray = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2);
            name.setTextColor(textColor);
            status.setTextColor(gray);
            name.setText(IosgramConfig.APP_NAME + " " + IosgramUpdates.versionName() + " (" + IosgramConfig.STAGE + ")");
            final IosgramUpdates.Info info = IosgramUpdates.available();
            String s;
            switch (IosgramUpdates.state()) {
                case IosgramUpdates.STATE_CHECKING:
                    s = t("Проверка наличия обновлений…", "Checking for Update…");
                    break;
                case IosgramUpdates.STATE_UP_TO_DATE:
                    s = t("Установлена последняя версия " + IosgramConfig.APP_NAME + ".", IosgramConfig.APP_NAME + " is up to date.");
                    break;
                case IosgramUpdates.STATE_AVAILABLE:
                case IosgramUpdates.STATE_READY:
                case IosgramUpdates.STATE_DOWNLOADING: {
                    final StringBuilder sb = new StringBuilder();
                    if (info != null && !TextUtils.isEmpty(info.version)) sb.append(t("Доступна версия ", "Version ")).append(info.version).append(t("", " available"));
                    else sb.append(t("Доступна новая сборка", "A new build is available"));
                    if (info != null && info.size > 0) sb.append(" · ").append(size(info.size));
                    if (info != null && info.modified > 0) sb.append("\n").append(LocaleController.formatDateTime(info.modified / 1000, true));
                    if (IosgramUpdates.state() == IosgramUpdates.STATE_DOWNLOADING) {
                        sb.append("\n").append(t("Загрузка… ", "Downloading… "));
                        if (IosgramUpdates.totalBytes() > 0) {
                            sb.append(Math.round(IosgramUpdates.progress() * 100)).append("% · ")
                              .append(AndroidUtilities.formatFileSize(IosgramUpdates.downloadedBytes()))
                              .append(" / ").append(AndroidUtilities.formatFileSize(IosgramUpdates.totalBytes()));
                        } else if (IosgramUpdates.downloadedBytes() > 0) {
                            sb.append(AndroidUtilities.formatFileSize(IosgramUpdates.downloadedBytes()));
                        } else {
                            sb.append(Math.round(IosgramUpdates.progress() * 100)).append("%");
                        }
                    } else if (IosgramUpdates.state() == IosgramUpdates.STATE_READY) {
                        sb.append("\n").append(t("Загружено, можно устанавливать", "Downloaded, ready to install"));
                    }
                    s = sb.toString();
                    break;
                }
                case IosgramUpdates.STATE_ERROR:
                    s = t("Не удалось проверить обновление", "Unable to Check for Update") + (TextUtils.isEmpty(IosgramUpdates.error()) ? "" : "\n" + IosgramUpdates.error());
                    break;
                default:
                    s = TextUtils.isEmpty(IosgramUpdates.url())
                        ? t("Укажите ссылку на обновление ниже — и " + IosgramConfig.APP_NAME + " сможет обновляться сам.", "Set the update link below so " + IosgramConfig.APP_NAME + " can update itself.")
                        : t("Нажмите «Проверить обновления».", "Tap Check for Updates.");
            }
            status.setText(s);
            line.setVisibility(IosgramUpdates.state() == IosgramUpdates.STATE_DOWNLOADING ? VISIBLE : GONE);
            line.invalidate();
            requestLayout();
        }
    }

    private static class IconView extends View {
        private final RectF r = new RectF();

        IconView(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            r.set(0, 0, getWidth(), getHeight());
            IosgramAppIcon.draw(canvas, r, IosgramAppIcon.color(IosgramAppIcon.currentBg()), IosgramAppIcon.color(IosgramAppIcon.currentGlyph()), false);
        }
    }

    private static class ProgressLine extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        ProgressLine(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float h = dp(5), top = (getHeight() - h) / 2f;
            r.set(0, top, getWidth(), top + h);
            p.setColor(Theme.isCurrentThemeDark() ? 0xFF3A3A3C : 0xFFE5E5EA);
            canvas.drawRoundRect(r, h / 2f, h / 2f, p);
            r.right = getWidth() * IosgramUpdates.progress();
            p.setColor(org.telegram.ui.ios.IosColors.accent());
            canvas.drawRoundRect(r, h / 2f, h / 2f, p);
        }
    }
}
