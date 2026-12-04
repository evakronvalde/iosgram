package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.net.Uri;
import android.text.TextUtils;
import android.widget.TextView;

import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.IDN;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Local safety check for links and files in chats:
 * - Zero friction when clean (opens immediately as usual).
 * - Calm, clear explanations when a link or attachment needs attention before opening.
 */
public final class IosgramSafetyGuard {

    private static final String KEY_ENABLED = "safety_guard_enabled";
    private static final Set<String> APPROVED_ONCE = Collections.newSetFromMap(new ConcurrentHashMap<>());

    private static final Pattern IPV4_HOST = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");
    private static final HashSet<String> EXEC_EXTS = new HashSet<>();
    private static final HashSet<String> DOC_DECOY_EXTS = new HashSet<>();

    static {
        Collections.addAll(EXEC_EXTS,
            "apk", "xapk", "apks", "dex", "exe", "scr", "msi", "bat", "cmd",
            "vbs", "vbe", "js", "jse", "wsf", "hta", "ps1", "pif", "com", "reg", "lnk", "jar", "sh"
        );
        Collections.addAll(DOC_DECOY_EXTS,
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "jpg", "jpeg", "png", "txt", "mp4", "mp3"
        );
    }

    private IosgramSafetyGuard() {
    }

    public static boolean enabled() {
        return IosgramConfig.prefs().getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(boolean on) {
        IosgramConfig.prefs().edit().putBoolean(KEY_ENABLED, on).apply();
    }

    public static boolean checkUrlBeforeOpen(Context context, String rawUrl, Runnable proceedAction) {
        if (!enabled() || TextUtils.isEmpty(rawUrl)) return false;
        final String key = "url:" + rawUrl;
        if (APPROVED_ONCE.remove(key)) return false;

        final ArrayList<String> reasons = analyzeUrl(rawUrl);
        if (reasons.isEmpty()) return false;

        final Activity act = findActivity(context);
        if (act == null || act.isFinishing()) return false;

        showRiskAlert(
            act,
            t("⚠️ Проверьте ссылку", "⚠️ Check This Link"),
            rawUrl.length() > 120 ? rawUrl.substring(0, 117) + "…" : rawUrl,
            reasons,
            () -> {
                APPROVED_ONCE.add(key);
                if (proceedAction != null) proceedAction.run();
            }
        );
        return true;
    }

    public static boolean checkFileBeforeOpen(Context context, File file, String displayFileName, Runnable proceedAction) {
        if (!enabled() || file == null || !file.exists()) return false;
        final String name = !TextUtils.isEmpty(displayFileName) ? displayFileName : file.getName();
        final String key = "file:" + file.getAbsolutePath();
        if (APPROVED_ONCE.remove(key)) return false;

        final ArrayList<String> reasons = analyzeFile(file, name);
        if (reasons.isEmpty()) return false;

        final Activity act = findActivity(context);
        if (act == null || act.isFinishing()) return false;

        showRiskAlert(
            act,
            t("⚠️ Проверьте файл", "⚠️ Check This File"),
            name,
            reasons,
            () -> {
                APPROVED_ONCE.add(key);
                if (proceedAction != null) proceedAction.run();
            }
        );
        return true;
    }

    private static ArrayList<String> analyzeUrl(String rawUrl) {
        final ArrayList<String> reasons = new ArrayList<>();
        final String trimmed = rawUrl.trim();
        final String lower = trimmed.toLowerCase(Locale.ROOT);

        if (lower.startsWith("tg://") || lower.startsWith("tonsite://")) return reasons;

        if (lower.startsWith("javascript:") || lower.startsWith("vbscript:") || lower.startsWith("data:text/html")) {
            reasons.add(t(
                "В адресе ссылки записан скрипт. При открытии он может получить доступ к данным открытой страницы.",
                "This link contains embedded code that can access data on the opened page."
            ));
            return reasons;
        }

        Uri uri;
        try {
            uri = Uri.parse(trimmed);
        } catch (Throwable e) {
            return reasons;
        }
        final String host = uri.getHost();
        if (TextUtils.isEmpty(host)) return reasons;
        final String hostLower = host.toLowerCase(Locale.ROOT);

        if (hostLower.equals("t.me") || hostLower.endsWith(".t.me")
            || hostLower.equals("telegram.org") || hostLower.endsWith(".telegram.org")
            || hostLower.equals("telegra.ph") || hostLower.equals("fragment.com")) {
            return reasons;
        }

        if (!TextUtils.isEmpty(uri.getUserInfo())) {
            reasons.add(t(
                "Часть адреса до символа «@» не относится к домену сайта, поэтому ссылка может вести на другой ресурс.",
                "The text before '@' is not part of the website domain, so this link may open a different site than expected."
            ));
        }

        if (IPV4_HOST.matcher(hostLower).matches()) {
            reasons.add(t(
                "Ссылка ведёт напрямую на числовой IP-адрес вместо обычного доменного имени.",
                "This link opens a numeric IP address directly instead of a regular domain name."
            ));
        }

        String unicodeHost = hostLower;
        try {
            unicodeHost = IDN.toUnicode(hostLower);
        } catch (Throwable ignore) {
        }
        if (hasMixedScripts(unicodeHost)) {
            reasons.add(t(
                "В названии сайта смешаны похожие буквы разных алфавитов. Из-за этого чужой сайт может выглядеть как знакомый.",
                "The domain mixes similar-looking letters from different alphabets, so an unfamiliar site may resemble one you know."
            ));
        }

        final String norm = normalizeLookalikes(unicodeHost);
        if ((norm.contains("telegram") && !hostLower.contains("telegram"))
            || norm.contains("teiegram") || norm.contains("teleram") || norm.contains("telegrarn")
            || norm.contains("fragmnet") || norm.contains("fragrnent")
            || norm.contains("stearncommunity") || norm.contains("steamcornmunity")) {
            reasons.add(t(
                "Адрес очень похож на домен Telegram, Fragment или другого известного сервиса, но отличается буквами. На такой странице лучше не вводить код входа и пароль.",
                "This address closely resembles Telegram, Fragment, or another known service with slight spelling differences. Avoid entering login codes or passwords there."
            ));
        }

        final String path = uri.getPath();
        if (!TextUtils.isEmpty(path)) {
            final String pl = path.toLowerCase(Locale.ROOT);
            final int dot = pl.lastIndexOf('.');
            if (dot >= 0 && dot < pl.length() - 1) {
                final String ext = pl.substring(dot + 1);
                if ("apk".equals(ext) || "exe".equals(ext) || "scr".equals(ext) || "msi".equals(ext) || "bat".equals(ext) || "vbs".equals(ext) || "hta".equals(ext)) {
                    reasons.add(t(
                        "Ссылка загружает программу или установочный файл (." + ext + "). Открывайте такие файлы только из знакомых источников.",
                        "This link downloads an application or installer file (." + ext + "). Only open installers from sources you trust."
                    ));
                }
            }
        }
        return reasons;
    }

    private static ArrayList<String> analyzeFile(File file, String fileName) {
        final ArrayList<String> reasons = new ArrayList<>();
        final String name = fileName != null ? fileName.trim() : file.getName();
        final String lower = name.toLowerCase(Locale.ROOT);

        if (name.indexOf('\u202E') >= 0 || name.indexOf('\u202D') >= 0) {
            reasons.add(t(
                "В имени файла есть скрытый символ разворота текста, из-за которого настоящее расширение выглядит иначе.",
                "The filename contains a hidden text-direction character that makes its real extension look different."
            ));
        }

        final int dot = lower.lastIndexOf('.');
        final String ext = (dot >= 0 && dot < lower.length() - 1) ? lower.substring(dot + 1) : "";

        if (dot > 0 && EXEC_EXTS.contains(ext)) {
            final String stem = lower.substring(0, dot);
            final int prevDot = stem.lastIndexOf('.');
            if (prevDot >= 0 && prevDot < stem.length() - 1) {
                final String prevExt = stem.substring(prevDot + 1);
                if (DOC_DECOY_EXTS.contains(prevExt)) {
                    reasons.add(t(
                        "У файла двойное расширение (." + prevExt + "." + ext + "): внешне он похож на обычный документ или снимок, но открывается как программа.",
                        "This file uses a double extension (." + prevExt + "." + ext + "), so it looks like a document or image while opening as a program."
                    ));
                }
            }
        }

        if ("apk".equals(ext) || "xapk".equals(ext) || "apks".equals(ext) || "dex".equals(ext)) {
            reasons.add(t(
                "Это установочный пакет приложения для Android (." + ext + "). Перед установкой проверьте разрешения, которые запросит система.",
                "This is an Android app installer (." + ext + "). Before installing, review the permissions Android asks you to grant."
            ));
            if ("apk".equals(ext)) {
                inspectApkRisks(file, reasons);
            }
            return reasons;
        }

        if (EXEC_EXTS.contains(ext)) {
            reasons.add(t(
                "Это исполняемый файл или сценарий (." + ext + "). При запуске на компьютере он сможет выполнять системные команды.",
                "This is an executable file or script (." + ext + ") that can run system commands when opened on a computer."
            ));
            return reasons;
        }

        if ("zip".equals(ext)) {
            inspectZipArchive(file, reasons);
            return reasons;
        }

        if ("html".equals(ext) || "htm".equals(ext) || "xhtml".equals(ext) || "mhtml".equals(ext) || "svg".equals(ext)) {
            inspectHtmlOrSvg(file, ext, reasons);
            return reasons;
        }

        return reasons;
    }

    private static void inspectApkRisks(File apkFile, ArrayList<String> reasons) {
        try (ZipFile zf = new ZipFile(apkFile)) {
            final ZipEntry manifest = zf.getEntry("AndroidManifest.xml");
            if (manifest != null && manifest.getSize() > 0 && manifest.getSize() < 4 * 1024 * 1024) {
                final byte[] buf = readUpTo(zf.getInputStream(manifest), 512 * 1024);
                final String ascii = extractPrintableStrings(buf);
                if (ascii.contains("BIND_ACCESSIBILITY_SERVICE")) {
                    reasons.add(t(
                        "Приложение может попросить доступ к «Спецвозможностям»: это даёт право видеть содержимое экрана и нажимать кнопки от вашего имени.",
                        "The app can ask for Accessibility access, which allows reading what is on your screen and tapping controls on your behalf."
                    ));
                }
                if (ascii.contains("RECEIVE_SMS") || ascii.contains("READ_SMS")) {
                    reasons.add(t(
                        "Приложение запрашивает доступ к чтению входящих СМС, в том числе кодов подтверждения.",
                        "The app requests permission to read incoming text messages, including verification codes."
                    ));
                }
                if (ascii.contains("BIND_DEVICE_ADMIN")) {
                    reasons.add(t(
                        "Приложение может запросить права администратора устройства. Чтобы удалить такое приложение позже, сначала понадобится отключить это право в настройках.",
                        "The app can request Device Administrator access, which requires turning that setting off before uninstalling it later."
                    ));
                }
                if (ascii.contains("REQUEST_INSTALL_PACKAGES")) {
                    reasons.add(t(
                        "Приложение запрашивает разрешение устанавливать другие программы.",
                        "The app requests permission to install additional apps."
                    ));
                }
                if (ascii.contains("SYSTEM_ALERT_WINDOW")) {
                    reasons.add(t(
                        "Приложение запрашивает показ окон поверх других программ.",
                        "The app requests permission to display windows over other apps."
                    ));
                }
            }
        } catch (Throwable ignore) {
        }
    }

    private static void inspectZipArchive(File zipFile, ArrayList<String> reasons) {
        try (ZipFile zf = new ZipFile(zipFile)) {
            final Enumeration<? extends ZipEntry> entries = zf.entries();
            int count = 0;
            long totalUncompressed = 0L;
            long totalCompressed = 0L;
            String dangerousEntry = null;
            boolean pathTraversal = false;

            while (entries.hasMoreElements() && count < 1500) {
                final ZipEntry e = entries.nextElement();
                count++;
                final String en = e.getName();
                if (en == null) continue;
                if (en.contains("../") || en.contains("..\\")) {
                    pathTraversal = true;
                }
                final String el = en.toLowerCase(Locale.ROOT);
                final int d = el.lastIndexOf('.');
                if (d >= 0 && d < el.length() - 1 && !e.isDirectory()) {
                    final String subExt = el.substring(d + 1);
                    if (EXEC_EXTS.contains(subExt)) {
                        dangerousEntry = en;
                    }
                }
                if (e.getSize() > 0) totalUncompressed += e.getSize();
                if (e.getCompressedSize() > 0) totalCompressed += e.getCompressedSize();
            }

            if (pathTraversal) {
                reasons.add(t(
                    "Некоторые файлы внутри архива указывают путь за пределами папки распаковки.",
                    "Some entries inside this archive reference paths outside the extraction folder."
                ));
            }
            if (dangerousEntry != null) {
                reasons.add(t(
                    "Внутри архива находится программа или установочный файл: «" + dangerousEntry + "».",
                    "This archive contains an executable or installer file: '" + dangerousEntry + "'."
                ));
            }
            if (totalCompressed > 0 && totalUncompressed > 400L * 1024L * 1024L && (totalUncompressed / totalCompressed) > 150L) {
                reasons.add(t(
                    "Файлы в архиве сжаты сильнее обычного и при распаковке займут очень много места в памяти.",
                    "This archive expands to a very large size when unpacked and may take up significant storage space."
                ));
            }
        } catch (Throwable ignore) {
        }
    }

    private static void inspectHtmlOrSvg(File file, String ext, ArrayList<String> reasons) {
        try (FileInputStream fis = new FileInputStream(file)) {
            final byte[] head = readUpTo(fis, 65536);
            final String content = new String(head, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            if (content.contains("type=\"password\"") || content.contains("type='password'") || content.contains("type=password")) {
                reasons.add(t(
                    "В файле ." + ext + " есть форма ввода пароля. Поскольку страница открывается из вложения, лучше не вводить на ней свои учётные данные.",
                    "This ." + ext + " file contains a password field. Because it opens from an attachment rather than a website, avoid entering your login details."
                ));
            }
            if (content.contains("<script") || content.contains("javascript:") || content.contains("onload=") || content.contains("onerror=")) {
                if (content.contains("atob(") || content.contains("eval(") || content.contains("fromcharcode") || content.contains("blob:") || content.contains("fetch(") || content.contains("xmlhttprequest")) {
                    reasons.add(t(
                        "Файл ." + ext + " содержит скрипт, который может обращаться к сети при открытии страницы в браузере.",
                        "This ." + ext + " file includes script code that can make network requests when opened in a browser."
                    ));
                } else {
                    reasons.add(t(
                        "Файл ." + ext + " содержит встроенный скрипт, выполняющийся при открытии страницы.",
                        "This ." + ext + " file includes script code that runs when the page is opened."
                    ));
                }
            }
        } catch (Throwable ignore) {
        }
    }

    private static byte[] readUpTo(InputStream is, int maxBytes) throws Exception {
        final byte[] tmp = new byte[Math.min(maxBytes, 8192)];
        final java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        int read;
        while (bos.size() < maxBytes && (read = is.read(tmp, 0, Math.min(tmp.length, maxBytes - bos.size()))) != -1) {
            bos.write(tmp, 0, read);
        }
        return bos.toByteArray();
    }

    private static String extractPrintableStrings(byte[] raw) {
        final StringBuilder sb = new StringBuilder(raw.length / 2);
        for (int i = 0; i < raw.length; i++) {
            final int b = raw[i] & 0xFF;
            if (b >= 32 && b <= 126) {
                sb.append((char) b);
            } else if (b != 0) {
                sb.append(' ');
            }
        }
        return sb.toString();
    }

    private static boolean hasMixedScripts(String host) {
        for (String label : host.split("\\.")) {
            boolean hasLat = false, hasCyr = false;
            for (int i = 0; i < label.length(); i++) {
                final char c = label.charAt(i);
                if ((c >= 'a' && c <= 'z')) hasLat = true;
                else if ((c >= 'а' && c <= 'я') || c == 'ё' || c == 'і' || c == 'ї') hasCyr = true;
                if (hasLat && hasCyr) return true;
            }
        }
        return false;
    }

    private static String normalizeLookalikes(String s) {
        return s.replace('а', 'a').replace('е', 'e').replace('о', 'o').replace('р', 'p')
            .replace('с', 'c').replace('х', 'x').replace('у', 'y').replace('і', 'i')
            .replace('0', 'o').replace('1', 'l');
    }

    private static void showRiskAlert(Activity activity, String title, String targetLabel, ArrayList<String> reasons, Runnable onOpenAnyway) {
        final StringBuilder msg = new StringBuilder();
        msg.append(targetLabel).append("\n\n");
        for (int i = 0; i < reasons.size(); i++) {
            msg.append(reasons.get(i));
            if (i < reasons.size() - 1) msg.append("\n\n");
        }
        msg.append("\n\n").append(t(
            "Открывайте его, только если доверяете отправителю.",
            "Only open it if you trust the person who sent it."
        ));

        final AlertDialog dialog = new AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(msg.toString())
            .setPositiveButton(t("Отмена", "Cancel"), null)
            .setNegativeButton(t("Всё равно открыть", "Open Anyway"), (d, w) -> {
                if (onOpenAnyway != null) onOpenAnyway.run();
            })
            .create();
        dialog.show();
        final TextView openBtn = (TextView) dialog.getButton(DialogInterface.BUTTON_NEGATIVE);
        if (openBtn != null) {
            openBtn.setTextColor(Theme.getColor(Theme.key_text_RedBold));
        }
    }

    private static Activity findActivity(Context ctx) {
        Context cur = ctx;
        while (cur instanceof ContextWrapper) {
            if (cur instanceof Activity) return (Activity) cur;
            cur = ((ContextWrapper) cur).getBaseContext();
        }
        return LaunchActivity.instance;
    }
}
