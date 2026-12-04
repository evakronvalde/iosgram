package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.FileProvider;
import androidx.core.widget.NestedScrollView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Components.Switch;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * F5 «Скачать диалог»: large iOS sheet with the export options (format segmented control, grouped cards with
 * switches / checkmarks / value rows), a summary preview (count, photos, files, approximate size of every file)
 * and the export itself with progress and cancel; then «Сохранить в Загрузки» / «Поделиться» / «Открыть».
 */
public class IosgramExportSheet extends BottomSheet {

    private static final int STATE_OPTIONS = 0, STATE_COUNTING = 1, STATE_READY = 2, STATE_WRITING = 3, STATE_DONE = 4;

    private final BaseFragment fragment;
    private final int account;
    private final long dialogId;
    private final IosgramExport.Options options;
    private final SheetView sheet;
    private final LinearLayout content;
    private final NestedScrollView scroll;
    private final TextView primary;
    private final TextView status;
    private final RadialProgressView spinner;
    private Bitmap backdrop;

    private int state = STATE_OPTIONS;
    private IosgramExport export;
    private final ArrayList<File> files = new ArrayList<>();
    private String progressText = "";
    private boolean saved;

    static boolean isDark() {
        return Theme.isCurrentThemeDark();
    }

    static int textColor() {
        return isDark() ? 0xFFFFFFFF : 0xFF000000;
    }

    static int secondaryColor() {
        return isDark() ? 0x99EBEBF5 : 0x993C3C43;
    }

    static int cardColor() {
        // #71 L9: on the blurred sheet the groups are a light veil, not grey slabs
        if (false /* #73 N3: sheets always blur */) return isDark() ? 0xFF2C2C2E : 0xFFFFFFFF;
        return isDark() ? 0x1AFFFFFF : 0xB3FFFFFF;
    }

    static int sheetTint() {
        // #71 L9: the sheet is the chat menu's material (blur + contextMenu tint), not a 88 % grey
        if (false /* #73 N3: sheets always blur */) return sheetOpaque();
        if (false) return isDark() ? 0xA61C1C1E : 0xBFF2F2F7;
        return IosgramMaterial.blurTint(isDark());
    }

    /** The colour the header / bottom bar fade from: the tint, nearly opaque, so the rows melt away under them. */
    static int edgeColor() {
        final int c = false /* #73 N3: sheets always blur */ ? sheetOpaque() : (isDark() ? 0xFF1E1E1F : 0xFFF2F2F5);
        return (c & 0x00FFFFFF) | 0xF0000000;
    }

    static int sheetOpaque() {
        return isDark() ? 0xFF1C1C1E : 0xFFF2F2F7;
    }

    static int separatorColor() {
        return isDark() ? 0x5C545458 : 0x4A3C3C43;
    }

    static int accent() {
        return IosColors.accent();
    }

    public static void show(BaseFragment fragment, long dialogId) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        if (IosgramExport.isProtected(fragment.getCurrentAccount(), dialogId)) {
            final AlertDialog.Builder b = new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider());
            b.setTitle(t("Экспорт чата", "Export Chat"));
            b.setMessage(t("В этом чате запрещено копирование и пересылка, поэтому экспорт недоступен.",
                "Copying and forwarding are restricted in this chat, so it can’t be exported."));
            b.setPositiveButton(t("ОК", "OK"), null);
            fragment.showDialog(b.create());
            return;
        }
        IosgramConfig.prefs().edit().putBoolean(IosgramExport.KEY_OPENED, true).apply();
        IosgramExport.queue().postRunnable(IosgramExport::cleanup);
        fragment.showDialog(new IosgramExportSheet(fragment, dialogId));
    }

    private IosgramExportSheet(BaseFragment fragment, long dialogId) {
        super(fragment.getParentActivity(), false, fragment.getResourceProvider());
        this.fragment = fragment;
        this.account = fragment.getCurrentAccount();
        this.dialogId = dialogId;
        this.options = IosgramExport.Options.load();
        final Context context = getContext();
        backdrop = false /* #73 N3: sheets always blur */ ? null : captureBackdrop(fragment.getParentActivity());
        export = new IosgramExport(account, dialogId, options);
        if (!export.canStats()) options.stats = false;

        setDimBehindAlpha(0x5C);
        fixNavigationBar(sheetOpaque());
        sheet = new SheetView(context);
        containerView = sheet;

        // header: ✕ · title / chat name
        final FrameLayout header = new FrameLayout(context);
        final LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setGravity(Gravity.CENTER_HORIZONTAL);
        final TextView title = text(17, IosFonts.semibold(), textColor());
        title.setText(t("Экспорт чата", "Export Chat"));
        title.setGravity(Gravity.CENTER);
        titles.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        final TextView subtitle = text(13, IosFonts.regular(), secondaryColor());
        subtitle.setSingleLine(true);
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        subtitle.setText(export.title);
        subtitle.setGravity(Gravity.CENTER);
        titles.addView(subtitle, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        header.addView(titles, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 64, 0, 64, 0));
        final CloseButton close = new CloseButton(context);
        close.setOnClickListener(v -> dismiss());
        close.setContentDescription(t("Закрыть", "Close"));
        header.addView(close, LayoutHelper.createFrame(44, 44, Gravity.LEFT | Gravity.CENTER_VERTICAL, 14, 0, 0, 0));
        header.setOnTouchListener((v, e) -> true);
        // #71 L9: the list runs under the header, which fades out instead of ending in a hard edge
        final View headerFade = new View(context);
        headerFade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{edgeColor(), edgeColor() & 0xD0FFFFFF, edgeColor() & 0x00FFFFFF}));
        sheet.addView(headerFade, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 104, Gravity.TOP));
        sheet.addView(header, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 64, Gravity.TOP, 0, 6, 0, 0));

        scroll = new NestedScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, dp(70), 0, dp(130));
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sheet.addView(scroll, 0, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP));

        // bottom: status line + the large capsule button
        final LinearLayout bottom = new LinearLayout(context);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(dp(16), dp(10), dp(16), dp(16));
        final GradientDrawable fade = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{edgeColor(), edgeColor() & 0xD0FFFFFF, edgeColor() & 0x00FFFFFF});
        bottom.setBackground(fade);
        bottom.setOnTouchListener((v, e) -> true);
        final LinearLayout statusRow = new LinearLayout(context);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER);
        spinner = new RadialProgressView(context);
        spinner.setSize(dp(16));
        spinner.setStrokeWidth(2f);
        spinner.setProgressColor(secondaryColor());
        statusRow.addView(spinner, LayoutHelper.createLinear(20, 20, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));
        status = text(13, IosFonts.regular(), secondaryColor());
        status.setGravity(Gravity.CENTER);
        statusRow.addView(status, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
        bottom.addView(statusRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
        primary = text(17, IosFonts.semibold(), 0xFFFFFFFF);
        primary.setGravity(Gravity.CENTER);
        primary.setSingleLine(true);
        primary.setEllipsize(TextUtils.TruncateAt.END);
        primary.setPadding(dp(16), 0, dp(16), 0);
        primary.setOnTouchListener((v, ev) -> {
            final int a = ev.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.97f).scaleY(0.97f).alpha(0.85f).setDuration(90).start();
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(150).start();
            }
            return false;
        });
        primary.setOnClickListener(v -> onPrimary());
        bottom.addView(primary, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52));
        sheet.addView(bottom, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));

        rebuild();
    }

    @Override
    protected boolean canDismissWithSwipe() {
        return state != STATE_WRITING && state != STATE_COUNTING;
    }

    @Override
    public void dismiss() {
        if (export != null && (state == STATE_COUNTING || state == STATE_WRITING)) {
            export.cancel();
        }
        options.save();
        super.dismiss();
        if (backdrop != null) {
            AndroidUtilities.runOnUIThread(() -> {
                if (backdrop != null) {
                    backdrop.recycle();
                    backdrop = null;
                }
            }, 400);
        }
    }

    // ---- content --------------------------------------------------------------------------------------------------

    private void optionsChanged() {
        if (state == STATE_READY || state == STATE_DONE) {
            state = STATE_OPTIONS;
            files.clear();
            saved = false;
        }
        options.save();
        rebuild();
    }

    private void rebuild() {
        final int scrollY = scroll.getScrollY();
        content.removeAllViews();
        if (state == STATE_DONE) {
            buildDone();
        } else {
            buildOptions();
        }
        updateBottom();
        scroll.post(() -> scroll.scrollTo(0, scrollY));
    }

    private boolean locked() {
        return state == STATE_COUNTING || state == STATE_WRITING;
    }

    private void buildOptions() {
        final boolean locked = locked();
        // format
        addHeader(t("Формат", "Format"));
        // #71 L10: + Markdown; the segments are in reading order, the stored values stay as they were
        final int[] formats = {IosgramExport.FORMAT_TXT, IosgramExport.FORMAT_MD, IosgramExport.FORMAT_HTML, IosgramExport.FORMAT_ZIP, IosgramExport.FORMAT_PDF};
        int selected = 0;
        for (int k = 0; k < formats.length; k++) if (formats[k] == options.format) selected = k;
        final Segmented seg = new Segmented(getContext(), new String[]{"TXT", "MD", "HTML", "ZIP", "PDF"}, selected, i -> {
            options.format = formats[i];
            optionsChanged();
        });
        seg.setEnabled(!locked);
        content.addView(seg, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40, 16, 0, 16, 0));
        addFooter(options.format == IosgramExport.FORMAT_ZIP
            ? t("Архив ZIP (index.html + папка media/): потоковая запись медиафайлов без наценки Base64 — идеально для больших чатов с фото, голосовыми и файлами.",
                "ZIP archive (index.html + media/ folder): streams media files directly without Base64 bloat — ideal for large chats with photos, voice messages and files.")
            : options.format == IosgramExport.FORMAT_HTML
            ? t("Страница, которая выглядит как чат Telegram: обои, пузыри, ответы, форматирование и поиск по сообщениям. Открывается в любом браузере.",
                "A page that looks like a Telegram chat: wallpaper, bubbles, replies, formatting and search. Opens in any browser.")
            : options.format == IosgramExport.FORMAT_PDF
            ? t("Документ для печати и чтения: пузыри, фото и форматирование, по страницам.",
                "A document for printing and reading: bubbles, photos and formatting, page by page.")
            : options.format == IosgramExport.FORMAT_MD
            ? t("Markdown: участники выделены, форматирование Telegram сохранено — жирный, курсив, зачёркнутый, спойлеры, код, цитаты и ссылки. Удобно для заметок и ИИ.",
                "Markdown: participants highlighted, Telegram formatting kept — bold, italic, strikethrough, spoilers, code, quotes and links. Handy for notes and AI.")
            : t("Простой текст: время, имя и сообщение — удобно искать и пересылать.",
                "Plain text: time, name and message — easy to search and share."));

        // messages
        // statistics (HTML, private chats) — #83: right under the format so it is not missed
        LinearLayout card;
        if (IosgramExport.isHtmlLike(options.format) && export.canStats()) {
            addHeader(t("Статистика", "Statistics"));
            card = card();
            icon("stats", org.telegram.ui.ios.IosListIcons.PURPLE);
            switchRow(card, t("Добавить статистику", "Include statistics"), options.stats, !locked, v -> {
                options.stats = v;
                optionsChanged();
            });
            addFooter(t("В шапке страницы появится кнопка со статистикой по экспортируемым сообщениям: кто пишет больше, активность, частые слова.",
                "The page header gets a statistics button for the exported messages: who writes more, activity, frequent words."));
        }

        addHeader(t("Сообщения", "Messages"));
        card = card();
        icon("chat", org.telegram.ui.ios.IosListIcons.BLUE);
        switchRow(card, t("Входящие", "Incoming"), options.incoming, !locked && (options.outgoing || !options.incoming), v -> {
            options.incoming = v;
            if (!options.incoming && !options.outgoing) options.outgoing = true;
            optionsChanged();
        });
        icon("share", org.telegram.ui.ios.IosListIcons.GREEN);
        switchRow(card, t("Исходящие", "Outgoing"), options.outgoing, !locked && (options.incoming || !options.outgoing), v -> {
            options.outgoing = v;
            if (!options.incoming && !options.outgoing) options.incoming = true;
            optionsChanged();
        });
        icon("intro", org.telegram.ui.ios.IosListIcons.GRAY);
        switchRow(card, t("Служебные события", "Service events"), options.service, !locked, v -> {
            options.service = v;
            optionsChanged();
        });

        // media
        addHeader(t("Медиа", "Media"));
        card = card();
        final boolean txt = IosgramExport.isText(options.format);
        final int media = txt && options.media == IosgramExport.MEDIA_INLINE ? IosgramExport.MEDIA_NAMES : options.media;
        if (!txt) {
            checkRow(card, t("Фото внутри файла", "Photos inside the file"), media == IosgramExport.MEDIA_INLINE, !locked, () -> {
                options.media = IosgramExport.MEDIA_INLINE;
                optionsChanged();
            });
        }
        checkRow(card, t("Только названия вложений", "Attachment names only"), media == IosgramExport.MEDIA_NAMES, !locked, () -> {
            options.media = IosgramExport.MEDIA_NAMES;
            optionsChanged();
        });
        checkRow(card, t("Без медиа", "No media"), media == IosgramExport.MEDIA_NONE, !locked, () -> {
            options.media = IosgramExport.MEDIA_NONE;
            optionsChanged();
        });
        // #83 X15: optional embedded stickers / voice / files (HTML with media inside)
        if (IosgramExport.isHtmlLike(options.format) && media == IosgramExport.MEDIA_INLINE) {
            addHeader(t("Также встроить", "Also embed"));
            card = card();
            icon("sticker", org.telegram.ui.ios.IosListIcons.ORANGE);
            switchRow(card, t("Стикеры", "Stickers"), options.inStickers, !locked, v -> {
                options.inStickers = v;
                optionsChanged();
            });
            icon("microphone", org.telegram.ui.ios.IosListIcons.RED);
            switchRow(card, t("Голосовые и кружки", "Voice and video messages"), options.inVoice, !locked, v -> {
                options.inVoice = v;
                optionsChanged();
            });
            icon("file", org.telegram.ui.ios.IosListIcons.TEAL);
            switchRow(card, t("Файлы и музыка (до 20 МБ)", "Files and music (up to 20 MB)"), options.inFiles, !locked, v -> {
                options.inFiles = v;
                optionsChanged();
            });
        }
        addFooter(txt ? t("В текстовый файл фото не встраиваются — вместо них пишется, что было вложено.", "Photos can’t be embedded in a text file — the attachment is described instead.")
            : t("Фото встраиваются в файл; стикеры, голосовые и файлы — по выбору выше (анимированные стикеры — кадром). Видео — названием и длительностью. Ещё не загруженное будет скачано.",
                "Photos are embedded into the file; stickers, voice messages and files — as chosen above (animated stickers as a still). Videos — by name and duration. Anything not downloaded yet will be downloaded."));

        // content
        addHeader(t("Содержимое", "Content"));
        card = card();
        icon("link", org.telegram.ui.ios.IosListIcons.BLUE);
        switchRow(card, t("Ссылки", "Links"), options.links, !locked, v -> {
            options.links = v;
            optionsChanged();
        });
        icon("emoji", org.telegram.ui.ios.IosListIcons.ORANGE);
        switchRow(card, t("Эмодзи", "Emoji"), options.emoji, !locked, v -> {
            options.emoji = v;
            optionsChanged();
        });
        icon("clock", org.telegram.ui.ios.IosListIcons.ORANGE);
        switchRow(card, t("Время сообщений", "Message time"), options.time, !locked, v -> {
            options.time = v;
            optionsChanged();
        });
        icon("tag", org.telegram.ui.ios.IosListIcons.GRAY);
        switchRow(card, t("ID сообщений", "Message IDs"), options.ids, !locked, v -> {
            options.ids = v;
            optionsChanged();
        });

        // period / amount
        addHeader(t("Период и объём", "Period and size"));
        card = card();
        final SimpleDateFormat df = new SimpleDateFormat("d MMM yyyy", localeOf());
        icon("timer", org.telegram.ui.ios.IosListIcons.RED);
        valueRow(card, t("С", "From"), options.dateFrom > 0 ? df.format(new Date(options.dateFrom * 1000L)) : t("Начала чата", "Beginning"), !locked, v -> pickDate(true));
        icon("timer", org.telegram.ui.ios.IosListIcons.RED);
        valueRow(card, t("По", "To"), options.dateTo > 0 ? df.format(new Date((options.dateTo - 1) * 1000L)) : t("Сегодня", "Today"), !locked, v -> pickDate(false));
        icon("messages", org.telegram.ui.ios.IosListIcons.VIOLET);
        valueRow(card, t("Сколько сообщений", "Messages"), options.limit > 0 ? t("Последние ", "Last ") + options.limit : t("Все", "All"), !locked, this::pickLimit);
        icon("file", org.telegram.ui.ios.IosListIcons.TEAL);
        valueRow(card, t("Разбить на файлы", "Split into files"), options.splitBy > 0 ? t("По ", "By ") + options.splitBy : t("Нет", "No"), !locked, this::pickSplit);
        if (options.dateFrom > 0 || options.dateTo > 0) {
            icon("update", org.telegram.ui.ios.IosListIcons.GRAY);
            buttonRow(card, t("Весь период", "Whole period"), !locked, () -> {
                options.dateFrom = 0;
                options.dateTo = 0;
                optionsChanged();
            });
        }
        addFooter(t("«Сколько сообщений» берёт самые новые из выбранного периода. Разбивка делит экспорт на несколько файлов по N сообщений.",
            "“Messages” takes the newest ones within the period. Splitting divides the export into several files of N messages."));

        // summary
        if (state == STATE_READY || state == STATE_WRITING) {
            final IosgramExport.Summary s = export.summary;
            addHeader(t("Сводка", "Summary"));
            card = card();
            infoRow(card, t("Сообщений", "Messages"), String.valueOf(s.messages - s.service) + (s.service > 0 ? " + " + s.service + " " + t("служ.", "service") : ""));
            if (options.media != IosgramExport.MEDIA_NONE) {
                infoRow(card, t("Фото", "Photos"), String.valueOf(s.photos));
                infoRow(card, t("Другие вложения", "Other attachments"), String.valueOf(s.otherMedia));
            }
            if (s.messages > 0) {
                final SimpleDateFormat d2 = new SimpleDateFormat("dd.MM.yyyy", localeOf());
                infoRow(card, t("Период", "Period"), d2.format(new Date(s.firstDate * 1000L)) + " — " + d2.format(new Date(s.lastDate * 1000L)));
            }
            long total = 0;
            for (long v : s.sizes) total += v;
            infoRow(card, t("Файлов", "Files"), s.parts.size() + " · ≈" + AndroidUtilities.formatFileSize(total));
            if (s.parts.size() > 1) {
                addHeader(t("Файлы", "Files"));
                card = card();
                for (int i = 0; i < s.parts.size(); i++) {
                    final int[] p = s.parts.get(i);
                    infoRow(card, t("Файл ", "File ") + (i + 1) + " · " + (p[1] - p[0]) + " " + t("сообщ.", "msgs"), "≈" + AndroidUtilities.formatFileSize(s.sizes.get(i)));
                    if (i >= 49 && s.parts.size() > 50) {
                        infoRow(card, "…", "+" + (s.parts.size() - 50));
                        break;
                    }
                }
            }
            addFooter(t("Размер примерный: точный зависит от фото и длины сообщений.", "The size is approximate: it depends on photos and message length."));
        }
    }

    private void buildDone() {
        final LinearLayout hero = new LinearLayout(getContext());
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        final CheckCircle check = new CheckCircle(getContext());
        hero.addView(check, LayoutHelper.createLinear(84, 84, Gravity.CENTER_HORIZONTAL, 0, 26, 0, 14));
        final TextView title = text(22, IosFonts.bold(), textColor());
        title.setGravity(Gravity.CENTER);
        title.setText(t("Готово", "Done"));
        hero.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        long total = 0;
        for (File f : files) total += f.length();
        final TextView sub = text(15, IosFonts.regular(), secondaryColor());
        sub.setGravity(Gravity.CENTER);
        sub.setText(files.size() == 1 ? t("Файл готов · ", "File is ready · ") + AndroidUtilities.formatFileSize(total)
            : t("Файлов: ", "Files: ") + files.size() + " · " + AndroidUtilities.formatFileSize(total));
        hero.addView(sub, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 32, 4, 32, 6));
        content.addView(hero, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        check.animateIn();

        addHeader(t("Файлы", "Files"));
        LinearLayout card = card();
        for (int i = 0; i < Math.min(files.size(), 50); i++) {
            final File f = files.get(i);
            valueRow(card, f.getName(), AndroidUtilities.formatFileSize(f.length()), true, v -> open(f));
        }
        addHeader(" ");
        card = card();
        icon("download", org.telegram.ui.ios.IosListIcons.BLUE);
        buttonRow(card, saved ? t("✓ Сохранено в «Загрузки»", "✓ Saved to Downloads") : t("Сохранить в «Загрузки»", "Save to Downloads"), !saved, this::saveAll);
        icon("share", org.telegram.ui.ios.IosListIcons.GREEN);
        buttonRow(card, t("Поделиться", "Share"), true, this::shareAll);
        if (!files.isEmpty()) {
            icon("file", org.telegram.ui.ios.IosListIcons.LIGHT_BLUE);
            buttonRow(card, t("Открыть", "Open"), true, () -> open(files.get(0)));
        }
        icon("settings", org.telegram.ui.ios.IosListIcons.GRAY);
        buttonRow(card, t("Изменить настройки", "Change options"), true, () -> {
            state = STATE_OPTIONS;
            files.clear();
            saved = false;
            rebuild();
        });
    }

    private void updateBottom() {
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(26));
        int color = accent();
        String text;
        boolean showStatus = false, spin = false;
        switch (state) {
            case STATE_COUNTING:
                text = t("Отменить", "Cancel");
                color = isDark() ? 0xFF3A3A3C : 0xFFE5E5EA;
                showStatus = true;
                spin = true;
                break;
            case STATE_READY: {
                long total = 0;
                for (long v : export.summary.sizes) total += v;
                final int n = export.summary.messages;
                text = n == 0 ? t("Нечего экспортировать", "Nothing to export") : t("Экспортировать", "Export") + " · ≈" + AndroidUtilities.formatFileSize(total);
                if (n == 0) color = isDark() ? 0xFF3A3A3C : 0xFFD1D1D6;
                break;
            }
            case STATE_WRITING:
                text = t("Отменить", "Cancel");
                color = isDark() ? 0xFF3A3A3C : 0xFFE5E5EA;
                showStatus = true;
                spin = true;
                break;
            case STATE_DONE:
                text = t("Готово", "Done");
                break;
            default:
                text = t("Подсчитать", "Count");
                showStatus = true;
                progressText = t("Сначала посчитаем сообщения и размер файлов", "First we’ll count messages and file sizes");
        }
        bg.setColor(color);
        primary.setBackground(bg);
        primary.setForeground(Theme.createRadSelectorDrawable(0x22000000, 26, 26));
        primary.setTextColor(state == STATE_COUNTING || state == STATE_WRITING ? (isDark() ? 0xFFFF453A : 0xFFFF3B30) : 0xFFFFFFFF);
        if (state == STATE_READY && export.summary.messages == 0) primary.setTextColor(secondaryColor());
        primary.setText(text);
        ((View) status.getParent()).setVisibility(showStatus ? View.VISIBLE : View.GONE);
        spinner.setVisibility(spin ? View.VISIBLE : View.GONE);
        status.setText(progressText);
    }

    private void setProgress(String text) {
        progressText = text;
        status.setText(text);
    }

    // ---- actions --------------------------------------------------------------------------------------------------

    private void onPrimary() {
        switch (state) {
            case STATE_OPTIONS:
                count();
                break;
            case STATE_COUNTING:
            case STATE_WRITING:
                export.cancel();
                state = STATE_OPTIONS;
                export = new IosgramExport(account, dialogId, options);
                rebuild();
                break;
            case STATE_READY:
                if (export.summary != null && export.summary.messages > 0) write();
                break;
            case STATE_DONE:
                dismiss();
                break;
        }
    }

    private void count() {
        options.save();
        final IosgramExport ex = new IosgramExport(account, dialogId, options);
        export = ex;
        state = STATE_COUNTING;
        progressText = t("Загружаем историю…", "Loading history…");
        rebuild();
        IosgramExport.queue().postRunnable(() -> {
            Throwable error = null;
            try {
                ex.load((done, total, stage) -> {
                    if (export == ex && state == STATE_COUNTING) setProgress(t("Загружено сообщений: ", "Messages loaded: ") + done);
                });
            } catch (Throwable e) {
                FileLog.e(e);
                error = e;
            }
            final Throwable err = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (export != ex || ex.isCancelled() || state != STATE_COUNTING) return;
                if (err != null || ex.summary == null) {
                    state = STATE_OPTIONS;
                    rebuild();
                    setProgress(t("Не удалось загрузить историю", "Couldn’t load the history"));
                    return;
                }
                state = STATE_READY;
                rebuild();
                scroll.postDelayed(() -> scroll.smoothScrollTo(0, content.getHeight()), 120);
            });
        });
    }

    private void write() {
        final IosgramExport ex = export;
        state = STATE_WRITING;
        progressText = t("Подготовка…", "Preparing…");
        rebuild();
        final IosgramExportWriters.Look look = IosgramExportWriters.Look.capture(ex);
        final ArrayList<File> out = new ArrayList<>();
        IosgramExport.queue().postRunnable(() -> {
            Throwable error = null;
            try {
                final IosgramExport.Progress progress = (done, total, stage) -> {
                    if (export != ex || state != STATE_WRITING) return;
                    if (stage == IosgramExport.STAGE_PHOTOS) {
                        setProgress(t("Фото: ", "Photos: ") + done + t(" из ", " of ") + total);
                    } else if (stage == IosgramExport.STAGE_DOCS) {
                        setProgress(t("Вложения: ", "Attachments: ") + done + t(" из ", " of ") + total);
                    } else {
                        setProgress(t("Запись: ", "Writing: ") + Math.min(100, total > 0 ? done * 100 / total : 0) + "%");
                    }
                };
                ex.resolvePhotos(progress);
                final IosgramExportWriters w = new IosgramExportWriters(ex, look);
                final File dir = new File(IosgramExport.outDir(), String.valueOf(System.currentTimeMillis()));
                dir.mkdirs();
                final int parts = ex.summary.parts.size();
                final String base = ex.baseName();
                final String ext = IosgramExport.extension(options.format);
                for (int i = 0; i < parts && !ex.isCancelled(); i++) {
                    final int[] p = ex.summary.parts.get(i);
                    final File f = new File(dir, parts > 1 ? base + " (" + (i + 1) + t(" из ", " of ") + parts + ")." + ext : base + "." + ext);
                    switch (options.format) {
                        case IosgramExport.FORMAT_TXT: w.writeTxt(f, p[0], p[1], i, parts, progress); break;
                        case IosgramExport.FORMAT_MD: w.writeMd(f, p[0], p[1], i, parts, progress); break;
                        case IosgramExport.FORMAT_PDF: w.writePdf(f, p[0], p[1], i, parts, progress); break;
                        case IosgramExport.FORMAT_ZIP: w.writeZip(f, p[0], p[1], i, parts, progress); break;
                        default: w.writeHtml(f, p[0], p[1], i, parts, progress); break;
                    }
                    out.add(f);
                }
            } catch (Throwable e) {
                FileLog.e(e);
                error = e;
            }
            final Throwable err = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (export != ex || ex.isCancelled() || state != STATE_WRITING) return;
                if (err != null || out.isEmpty()) {
                    state = STATE_READY;
                    rebuild();
                    setProgress(t("Не удалось записать файл", "Couldn’t write the file"));
                    ((View) status.getParent()).setVisibility(View.VISIBLE);
                    spinner.setVisibility(View.GONE);
                    return;
                }
                files.clear();
                files.addAll(out);
                saved = false;
                state = STATE_DONE;
                scroll.scrollTo(0, 0);
                rebuild();
            });
        });
    }

    private Uri uriOf(File f) {
        return FileProvider.getUriForFile(getContext(), ApplicationLoader.getApplicationId() + ".provider", f);
    }

    private void open(File f) {
        try {
            final Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uriOf(f), IosgramExport.mime(options.format));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            fragment.getParentActivity().startActivity(Intent.createChooser(intent, t("Открыть в…", "Open with…")));
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void shareAll() {
        try {
            final Intent intent;
            if (files.size() == 1) {
                intent = new Intent(Intent.ACTION_SEND);
                intent.putExtra(Intent.EXTRA_STREAM, uriOf(files.get(0)));
            } else {
                intent = new Intent(Intent.ACTION_SEND_MULTIPLE);
                final ArrayList<Uri> uris = new ArrayList<>();
                for (File f : files) uris.add(uriOf(f));
                intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            }
            intent.setType(IosgramExport.mime(options.format));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            fragment.getParentActivity().startActivity(Intent.createChooser(intent, t("Поделиться", "Share")));
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void saveAll() {
        final Activity activity = fragment.getParentActivity();
        if (activity == null || files.isEmpty()) return;
        if (android.os.Build.VERSION.SDK_INT < 29 && activity.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 4);
            return;
        }
        final int[] left = {files.size()};
        for (File f : files) {
            MediaController.saveFile(f.getAbsolutePath(), activity, 2, f.getName(), IosgramExport.mime(options.format), uri -> {
                if (--left[0] <= 0) {
                    saved = true;
                    if (state == STATE_DONE && isShowing()) rebuild();
                }
            }, true);
        }
    }

    private Locale localeOf() {
        try {
            return org.telegram.messenger.LocaleController.getInstance().getCurrentLocale();
        } catch (Throwable e) {
            return Locale.getDefault();
        }
    }

    private void pickDate(boolean from) {
        final Calendar c = Calendar.getInstance();
        final int value = from ? options.dateFrom : (options.dateTo > 0 ? options.dateTo - 1 : 0);
        int day = -1, month = 0, year = 0;
        if (value > 0) {
            c.setTimeInMillis(value * 1000L);
            day = c.get(Calendar.DAY_OF_MONTH);
            month = c.get(Calendar.MONTH);
            year = c.get(Calendar.YEAR);
        }
        try {
            final AlertDialog.Builder b = AlertsCreator.createDatePickerDialog(getContext(), -14, 0, 0, day, month, year,
                from ? t("Начало периода", "Period start") : t("Конец периода", "Period end"), false, (y, m, d) -> {
                    final Calendar k = Calendar.getInstance();
                    k.clear();
                    k.set(y, m, d, 0, 0, 0);
                    final int start = (int) (k.getTimeInMillis() / 1000L);
                    if (from) {
                        options.dateFrom = start;
                        if (options.dateTo > 0 && options.dateTo <= start) options.dateTo = 0;
                    } else {
                        k.add(Calendar.DAY_OF_MONTH, 1);
                        options.dateTo = (int) (k.getTimeInMillis() / 1000L);
                        if (options.dateFrom >= options.dateTo) options.dateFrom = 0;
                    }
                    optionsChanged();
                });
            if (b != null) b.show();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private void pickLimit(View anchor) {
        final int[] values = {0, 100, 500, 1000, 5000, 10000};
        final ItemOptions o = ItemOptions.makeOptions(sheet, resourcesProvider, anchor);
        boolean custom = true;
        for (int v : values) {
            if (v == options.limit) custom = false;
            o.addChecked(v == options.limit, v == 0 ? t("Все", "All") : t("Последние ", "Last ") + v, () -> {
                options.limit = v;
                optionsChanged();
            });
        }
        o.addChecked(custom, t("Другое…", "Custom…"), () -> askNumber(t("Сколько последних сообщений", "How many latest messages"), options.limit, n -> {
            options.limit = n;
            optionsChanged();
        }));
        o.setGravity(Gravity.RIGHT);
        o.show();
    }

    private void pickSplit(View anchor) {
        final int[] values = {0, 500, 1000, 2000, 5000, 10000};
        final ItemOptions o = ItemOptions.makeOptions(sheet, resourcesProvider, anchor);
        boolean custom = true;
        for (int v : values) {
            if (v == options.splitBy) custom = false;
            o.addChecked(v == options.splitBy, v == 0 ? t("Одним файлом", "Single file") : t("По ", "By ") + v + t(" сообщений", " messages"), () -> {
                options.splitBy = v;
                optionsChanged();
            });
        }
        o.addChecked(custom, t("Другое…", "Custom…"), () -> askNumber(t("Сообщений в одном файле", "Messages per file"), options.splitBy, n -> {
            options.splitBy = n;
            optionsChanged();
        }));
        o.setGravity(Gravity.RIGHT);
        o.show();
    }

    private void askNumber(String title, int current, Utilities.Callback<Integer> onDone) {
        final AlertDialog.Builder b = new AlertDialog.Builder(getContext(), resourcesProvider);
        b.setTitle(title);
        final EditTextBoldCursor edit = new EditTextBoldCursor(getContext());
        edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        edit.setTypeface(IosFonts.regular());
        edit.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider));
        edit.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, resourcesProvider));
        edit.setInputType(InputType.TYPE_CLASS_NUMBER);
        edit.setSingleLine(true);
        edit.setHint("1000");
        edit.setGravity(Gravity.CENTER);
        edit.setBackground(null);
        edit.setLineColors(Theme.getColor(Theme.key_windowBackgroundWhiteInputField, resourcesProvider), Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourcesProvider), Theme.getColor(Theme.key_text_RedBold, resourcesProvider));
        edit.setPadding(0, dp(8), 0, dp(8));
        edit.setCursorColor(accent());
        if (current > 0) edit.setText(String.valueOf(current));
        final FrameLayout wrap = new FrameLayout(getContext());
        wrap.addView(edit, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 24, 0, 24, 0));
        b.setView(wrap);
        b.setPositiveButton(t("Готово", "Done"), (d, w) -> {
            int n = 0;
            try {
                n = Integer.parseInt(edit.getText().toString().trim());
            } catch (Exception ignore) {
            }
            onDone.run(Math.max(0, Math.min(10_000_000, n)));
        });
        b.setNegativeButton(t("Отмена", "Cancel"), null);
        final AlertDialog dialog = b.create();
        dialog.setOnShowListener(d -> {
            edit.requestFocus();
            AndroidUtilities.showKeyboard(edit);
        });
        dialog.show();
    }

    // ---- building blocks ------------------------------------------------------------------------------------------

    private TextView text(float size, android.graphics.Typeface tf, int color) {
        final TextView tv = new TextView(getContext());
        tv.setTypeface(tf);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        tv.setTextColor(color);
        return tv;
    }

    private LinearLayout card() {
        final LinearLayout card = new LinearLayout(getContext());
        card.setOrientation(LinearLayout.VERTICAL);
        final GradientDrawable bg = new GradientDrawable();
        bg.setColor(cardColor());
        bg.setCornerRadius(dp(26));
        card.setBackground(bg);
        card.setClipToOutline(true);
        card.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(26));
            }
        });
        content.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 0));
        return card;
    }

    private void addHeader(String text) {
        final TextView tv = text(13, IosFonts.regular(), secondaryColor());
        tv.setAllCaps(true);
        tv.setText(text);
        content.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 32, 22, 32, 7));
    }

    private void addFooter(String text) {
        final TextView tv = text(13, IosFonts.regular(), secondaryColor());
        tv.setLineSpacing(dp(1), 1f);
        tv.setText(text);
        content.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 32, 8, 32, 0));
    }

    private void separator(LinearLayout card) {
        if (card.getChildCount() == 0) return;
        final View sep = new View(getContext());
        sep.setBackgroundColor(separatorColor());
        card.addView(sep, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 20, 0, 0, 0));
        sep.getLayoutParams().height = Math.max(1, dp(0.33f));
    }

    // #83 X15: iOS settings squares in front of the option rows
    private int rowIconGlyph, rowIconColor;

    private void icon(String glyph, int color) {
        rowIconGlyph = getContext().getResources().getIdentifier("ios_item_list_icons_" + glyph, "drawable", getContext().getPackageName());
        rowIconColor = color;
    }

    private LinearLayout baseRow(LinearLayout card, boolean enabled) {
        separator(card);
        final LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(rowIconGlyph != 0 ? 16 : 20), 0, dp(16), 0);
        row.setMinimumHeight(dp(52));
        row.setAlpha(enabled ? 1f : 0.45f);
        if (rowIconGlyph != 0) {
            final android.widget.ImageView iv = new android.widget.ImageView(getContext());
            iv.setImageDrawable(org.telegram.ui.ios.IosListIcons.square(rowIconGlyph, rowIconColor));
            row.addView(iv, LayoutHelper.createLinear(30, 30, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));
            rowIconGlyph = 0;
        }
        card.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return row;
    }

    private void switchRow(LinearLayout card, String title, boolean checked, boolean enabled, Utilities.Callback<Boolean> onChange) {
        final LinearLayout row = baseRow(card, enabled);
        final TextView tv = text(17, IosFonts.regular(), textColor());
        tv.setText(title);
        row.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 0, 13, 8, 13));
        final Switch sw = new Switch(getContext(), resourcesProvider);
        sw.setChecked(checked, false);
        sw.setClickable(false);
        row.addView(sw, LayoutHelper.createLinear(63, 28, Gravity.CENTER_VERTICAL));
        if (enabled) {
            row.setBackground(Theme.createSelectorDrawable(isDark() ? 0x14FFFFFF : 0x0F000000, Theme.RIPPLE_MASK_ALL));
            row.setOnClickListener(v -> {
                sw.setChecked(!sw.isChecked(), true);
                final boolean value = sw.isChecked();
                AndroidUtilities.runOnUIThread(() -> onChange.run(value), 180);
            });
        }
    }

    private void checkRow(LinearLayout card, String title, boolean checked, boolean enabled, Runnable onClick) {
        final LinearLayout row = baseRow(card, enabled);
        final TextView tv = text(17, IosFonts.regular(), textColor());
        tv.setText(title);
        row.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 0, 13, 8, 13));
        final CheckMark mark = new CheckMark(getContext());
        mark.setVisibility(checked ? View.VISIBLE : View.INVISIBLE);
        row.addView(mark, LayoutHelper.createLinear(22, 22, Gravity.CENTER_VERTICAL));
        if (enabled && !checked) {
            row.setBackground(Theme.createSelectorDrawable(isDark() ? 0x14FFFFFF : 0x0F000000, Theme.RIPPLE_MASK_ALL));
            row.setOnClickListener(v -> onClick.run());
        }
    }

    private void valueRow(LinearLayout card, String title, String value, boolean enabled, Utilities.Callback<View> onClick) {
        final LinearLayout row = baseRow(card, enabled);
        final TextView tv = text(17, IosFonts.regular(), textColor());
        tv.setText(title);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        row.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 0, 13, 8, 13));
        final TextView v = text(17, IosFonts.regular(), secondaryColor());
        v.setText(value);
        v.setSingleLine(true);
        row.addView(v, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));
        final Chevron ch = new Chevron(getContext());
        row.addView(ch, LayoutHelper.createLinear(9, 15, Gravity.CENTER_VERTICAL));
        if (enabled) {
            row.setBackground(Theme.createSelectorDrawable(isDark() ? 0x14FFFFFF : 0x0F000000, Theme.RIPPLE_MASK_ALL));
            row.setOnClickListener(x -> onClick.run(v));
        }
    }

    private void infoRow(LinearLayout card, String title, String value) {
        final LinearLayout row = baseRow(card, true);
        final TextView tv = text(17, IosFonts.regular(), textColor());
        tv.setText(title);
        row.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 0, 13, 8, 13));
        final TextView v = text(17, IosFonts.regular(), secondaryColor());
        v.setText(value);
        row.addView(v, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
    }

    private void buttonRow(LinearLayout card, String title, boolean enabled, Runnable onClick) {
        final LinearLayout row = baseRow(card, enabled);
        final TextView tv = text(17, IosFonts.regular(), accent());
        tv.setText(title);
        row.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 0, 13, 8, 13));
        if (enabled) {
            row.setBackground(Theme.createSelectorDrawable(isDark() ? 0x14FFFFFF : 0x0F000000, Theme.RIPPLE_MASK_ALL));
            row.setOnClickListener(v -> onClick.run());
        }
    }

    // ---- small iOS views ------------------------------------------------------------------------------------------

    /** iOS 26 segmented control: capsule track, raised capsule for the selected segment, sliding animation. */
    private static class Segmented extends View {
        private final String[] items;
        private int selected;
        private float pos;
        private final Utilities.Callback<Integer> onSelect;
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.text.TextPaint textPaint = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private ValueAnimator animator;

        Segmented(Context context, String[] items, int selected, Utilities.Callback<Integer> onSelect) {
            super(context);
            this.items = items;
            this.selected = selected;
            this.pos = selected;
            this.onSelect = onSelect;
            textPaint.setTextSize(dp(14));
            thumb.setShadowLayer(dp(4), 0, dp(1.5f), 0x1F000000);
            if (android.os.Build.VERSION.SDK_INT < 28) {
                setLayerType(LAYER_TYPE_SOFTWARE, null);
            }
        }

        @Override
        public void setEnabled(boolean enabled) {
            super.setEnabled(enabled);
            setAlpha(enabled ? 1f : 0.5f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float h = getHeight(), w = getWidth();
            track.setColor(isDark() ? 0x3D767680 : 0x1F767680);
            r.set(0, 0, w, h);
            canvas.drawRoundRect(r, h / 2f, h / 2f, track);
            final float seg = (w - dp(4)) / items.length;
            final float inset = dp(2);
            thumb.setColor(isDark() ? 0xFF636366 : 0xFFFFFFFF);
            r.set(inset + seg * pos, inset, inset + seg * (pos + 1), h - inset);
            canvas.drawRoundRect(r, (h - inset * 2) / 2f, (h - inset * 2) / 2f, thumb);
            for (int i = 0; i < items.length; i++) {
                final boolean sel = i == selected;
                textPaint.setTypeface(sel ? IosFonts.semibold() : IosFonts.medium());
                textPaint.setColor(textColor());
                final float tw = textPaint.measureText(items[i]);
                canvas.drawText(items[i], inset + seg * i + (seg - tw) / 2f, h / 2f - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (!isEnabled()) return false;
            if (e.getAction() == MotionEvent.ACTION_UP) {
                final int i = Math.max(0, Math.min(items.length - 1, (int) (e.getX() / (getWidth() / (float) items.length))));
                if (i != selected) {
                    final float from = pos;
                    selected = i;
                    if (animator != null) animator.cancel();
                    animator = ValueAnimator.ofFloat(from, i);
                    animator.setDuration(260);
                    animator.setInterpolator(org.telegram.ui.Components.CubicBezierInterpolator.EASE_OUT_QUINT);
                    animator.addUpdateListener(a -> {
                        pos = (float) a.getAnimatedValue();
                        invalidate();
                    });
                    animator.start();
                    performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                    postDelayed(() -> onSelect.run(i), 220);
                }
            }
            return true;
        }
    }

    /** iOS checkmark (list selection). */
    private static class CheckMark extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        CheckMark(Context context) {
            super(context);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2.2f));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            p.setColor(accent());
            final float w = getWidth(), h = getHeight();
            path.reset();
            path.moveTo(w * 0.18f, h * 0.52f);
            path.lineTo(w * 0.40f, h * 0.74f);
            path.lineTo(w * 0.84f, h * 0.26f);
            canvas.drawPath(path, p);
        }
    }

    /** iOS disclosure chevron. */
    private static class Chevron extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Chevron(Context context) {
            super(context);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2f));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            p.setColor(isDark() ? 0x4DEBEBF5 : 0x4D3C3C43);
            final float w = getWidth(), h = getHeight();
            canvas.drawLine(w * 0.2f, h * 0.12f, w * 0.8f, h * 0.5f, p);
            canvas.drawLine(w * 0.8f, h * 0.5f, w * 0.2f, h * 0.88f, p);
        }
    }

    /** Green circle with a drawn-in checkmark (the «done» hero). */
    private static class CheckCircle extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final android.graphics.PathMeasure measure = new android.graphics.PathMeasure();
        private final Path part = new Path();
        private float progress = 1f;

        CheckCircle(Context context) {
            super(context);
            fill.setColor(0xFF34C759);
            stroke.setColor(0xFFFFFFFF);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(6));
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
        }

        void animateIn() {
            progress = 0f;
            setScaleX(0.6f);
            setScaleY(0.6f);
            animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start();
            final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            a.setStartDelay(160);
            a.setDuration(320);
            a.addUpdateListener(v -> {
                progress = (float) v.getAnimatedValue();
                invalidate();
            });
            a.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), h = getHeight();
            canvas.drawCircle(w / 2f, h / 2f, Math.min(w, h) / 2f, fill);
            path.reset();
            path.moveTo(w * 0.29f, h * 0.52f);
            path.lineTo(w * 0.44f, h * 0.67f);
            path.lineTo(w * 0.72f, h * 0.36f);
            measure.setPath(path, false);
            part.reset();
            measure.getSegment(0, measure.getLength() * progress, part, true);
            canvas.drawPath(part, stroke);
        }
    }

    // ---- frosted backdrop / sheet (same as the statistics sheet) --------------------------------------------------

    private static final int BACKDROP_SCALE = 10;

    private static Bitmap captureBackdrop(Activity activity) {
        try {
            final View root = activity.getWindow().getDecorView();
            final int w = root.getWidth() / BACKDROP_SCALE, h = root.getHeight() / BACKDROP_SCALE;
            if (w <= 0 || h <= 0) return null;
            final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(bitmap);
            c.scale(1f / BACKDROP_SCALE, 1f / BACKDROP_SCALE);
            root.draw(c);
            return IosgramMaterial.blurBitmapGpuOrCpu(bitmap, Math.max(7, (int) (Math.max(w, h) / 120f)));
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private class SheetView extends FrameLayout {
        private final Path clip = new Path();
        private final RectF rect = new RectF();
        private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final int[] loc = new int[2];

        SheetView(Context context) {
            super(context);
            setWillNotDraw(false);
            setClipToOutline(true);
            setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override
                public void getOutline(View view, android.graphics.Outline outline) {
                    final int r = dp(38);
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight() + r, r);
                }
            });
            if (!IosgramMaterial.isSolid()) {
                // #71 L9: the colours under the sheet glow through, as under the chat menu
                final android.graphics.ColorMatrix m = new android.graphics.ColorMatrix();
                m.setSaturation(1.9f);
                bitmapPaint.setColorFilter(new android.graphics.ColorMatrixColorFilter(m));
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int fullW = MeasureSpec.getSize(widthMeasureSpec);
            if (fullW > dp(600)) {
                widthMeasureSpec = MeasureSpec.makeMeasureSpec(dp(540), MeasureSpec.EXACTLY);
            }
            final int h = MeasureSpec.getSize(heightMeasureSpec) - AndroidUtilities.statusBarHeight - dp(10);
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(Math.max(dp(200), h), MeasureSpec.EXACTLY));
        }

        @Override
        public void setTranslationY(float translationY) {
            super.setTranslationY(translationY);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float r = dp(38);
            rect.set(0, 0, getWidth(), getHeight() + r);
            clip.reset();
            clip.addRoundRect(rect, r, r, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            if (backdrop != null && !backdrop.isRecycled()) {
                getLocationOnScreen(loc);
                canvas.save();
                canvas.translate(-loc[0], -loc[1]);
                canvas.scale(BACKDROP_SCALE, BACKDROP_SCALE);
                canvas.drawBitmap(backdrop, 0, 0, bitmapPaint);
                canvas.restore();
                tint.setColor(sheetTint());
            } else {
                tint.setColor(sheetOpaque());
            }
            canvas.drawRect(0, 0, getWidth(), getHeight(), tint);
            canvas.restore();
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            canvas.save();
            canvas.clipPath(clip);
            super.dispatchDraw(canvas);
            canvas.restore();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            return true;
        }
    }

    private static class CloseButton extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);

        CloseButton(Context context) {
            super(context);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeWidth(dp(2.2f));
            setBackground(Theme.createCircleSelectorDrawable(isDark() ? 0x1FFFFFFF : 0x14000000, 0, 0));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float cx = getWidth() / 2f, cy = getHeight() / 2f;
            fill.setColor(isDark() ? 0x3D767680 : 0x1F767680);
            canvas.drawCircle(cx, cy, Math.min(cx, cy), fill);
            stroke.setColor(isDark() ? 0xFFEBEBF5 : 0xFF3C3C43);
            final float a = dp(6.5f);
            canvas.drawLine(cx - a, cy - a, cx + a, cy + a, stroke);
            canvas.drawLine(cx + a, cy - a, cx - a, cy + a, stroke);
        }
    }
}
