package org.telegram.ui.iosgram;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.net.Uri;
import android.text.TextUtils;
import android.widget.TextView;
import j$.util.concurrent.ConcurrentHashMap;
import java.io.ByteArrayOutputStream;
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
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.LaunchActivity;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramSafetyGuard {
    private static final Set<String> APPROVED_ONCE = null;
    private static final HashSet<String> DOC_DECOY_EXTS = null;
    private static final HashSet<String> EXEC_EXTS = null;
    private static final Pattern IPV4_HOST = null;
    private static final String KEY_ENABLED = "safety_guard_enabled";

    static {
        APPROVED_ONCE = Collections.newSetFromMap(new ConcurrentHashMap());
        IPV4_HOST = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");
        HashSet<String> r0 = new HashSet();
        EXEC_EXTS = r0;
        HashSet<String> r1 = new HashSet();
        DOC_DECOY_EXTS = r1;
        Collections.addAll(r0, new String[]{"apk", "xapk", "apks", "dex", "exe", "scr", "msi", "bat", "cmd", "vbs", "vbe", "js", "jse", "wsf", "hta", "ps1", "pif", "com", "reg", "lnk", "jar", "sh"});
        Collections.addAll(r1, new String[]{"pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "jpg", "jpeg", "png", "txt", "mp4", "mp3"});
    }

    private IosgramSafetyGuard() {
    }

    public static boolean enabled() {
        return IosgramConfig.prefs().getBoolean("safety_guard_enabled", true);
    }

    public static void setEnabled(boolean r2) {
        IosgramConfig.prefs().edit().putBoolean("safety_guard_enabled", r2).apply();
    }

    public static boolean checkUrlBeforeOpen(Context r6, String r7, final Runnable r8) {
        if (enabled() == true) goto L5;
    L21:
        return false;
    L5:
        if (TextUtils.isEmpty(r7) == true) goto L21;
        final String r0 = "url:" + r7;
        if (APPROVED_ONCE.remove(r0) == false) goto L9;
        return false;
    L9:
        ArrayList<String> r2 = analyzeUrl(r7);
        if (r2.isEmpty() == false) goto L12;
        return false;
    L12:
        Activity r9 = findActivity(r6);
        if (r9 == null) goto L21;
        if (r9.isFinishing() == true) goto L21;
        String r3 = IosgramConfig.t("⚠️ Проверьте ссылку", "⚠️ Check This Link");
        if (r7.length() <= 120) goto L19;
        r7 = r7.substring(0, 117) + "…";
    L19:
        showRiskAlert(r9, r3, r7, r2, new IosgramSafetyGuard$$ExternalSyntheticLambda1(r0, r8));
        return true;
    }

    static /* synthetic */ void lambda$checkUrlBeforeOpen$0(String r1, Runnable r2) {
        APPROVED_ONCE.add(r1);
        if (r2 == null) goto L6;
        r2.run();
        return;
    }

    public static boolean checkFileBeforeOpen(Context r3, File r4, String r5, final Runnable r6) {
        if (enabled() == false) goto L22;
        if (r4 == null) goto L22;
        if (r4.exists() == false) goto L22;
        if (TextUtils.isEmpty(r5) == false) goto L10;
        r5 = r4.getName();
    L10:
        final String r0 = "file:" + r4.getAbsolutePath();
        if (APPROVED_ONCE.remove(r0) == false) goto L13;
        return false;
    L13:
        ArrayList<String> r7 = analyzeFile(r4, r5);
        if (r7.isEmpty() == false) goto L16;
        return false;
    L16:
        Activity r8 = findActivity(r3);
        if (r8 == null) goto L22;
        if (r8.isFinishing() == true) goto L22;
        showRiskAlert(r8, IosgramConfig.t("⚠️ Проверьте файл", "⚠️ Check This File"), r5, r7, new IosgramSafetyGuard$$ExternalSyntheticLambda0(r0, r6));
        return true;
    L22:
        return false;
    }

    static /* synthetic */ void lambda$checkFileBeforeOpen$1(String r1, Runnable r2) {
        APPROVED_ONCE.add(r1);
        if (r2 == null) goto L6;
        r2.run();
        return;
    }

    private static ArrayList<String> analyzeUrl(String r5) {
        ArrayList<String> r0 = new ArrayList();
        String r6 = r5.trim();
        String r1 = r6.toLowerCase(Locale.ROOT);
        if (r1.startsWith("tg://") == false) goto L5;
    L81:
        return r0;
    L5:
        if (r1.startsWith("tonsite://") == true) goto L81;
        if (r1.startsWith("javascript:") == false) goto L9;
    L80:
        r0.add(IosgramConfig.t("В адресе ссылки записан скрипт. При открытии он может получить доступ к данным открытой страницы.", "This link contains embedded code that can access data on the opened page."));
        goto L81
    L9:
        if (r1.startsWith("vbscript:") == true) goto L80;
        if (r1.startsWith("data:text/html") == true) goto L80;
        Uri r7 = Uri.parse(r6);     // Catch: Throwable -> L79
        String r2 = r7.getHost();
        if (TextUtils.isEmpty(r2) == true) goto L81;
        String r3 = r2.toLowerCase(Locale.ROOT);
        if (r3.equals("t.me") == true) goto L81;
        if (r3.endsWith(".t.me") == true) goto L81;
        if (r3.equals("telegram.org") == true) goto L81;
        if (r3.endsWith(".telegram.org") == true) goto L81;
        if (r3.equals("telegra.ph") == true) goto L81;
        if (r3.equals("fragment.com") == true) goto L81;
        if (TextUtils.isEmpty(r7.getUserInfo()) == true) goto L31;
        r0.add(IosgramConfig.t("Часть адреса до символа «@» не относится к домену сайта, поэтому ссылка может вести на другой ресурс.", "The text before '@' is not part of the website domain, so this link may open a different site than expected."));
    L31:
        if (IPV4_HOST.matcher(r3).matches() == false) goto L84;
        r0.add(IosgramConfig.t("Ссылка ведёт напрямую на числовой IP-адрес вместо обычного доменного имени.", "This link opens a numeric IP address directly instead of a regular domain name."));
    L84:
        String r4 = IDN.toUnicode(r3);     // Catch: Throwable -> L35
    L37:
        if (hasMixedScripts(r4) == false) goto L39;
        r0.add(IosgramConfig.t("В названии сайта смешаны похожие буквы разных алфавитов. Из-за этого чужой сайт может выглядеть как знакомый.", "The domain mixes similar-looking letters from different alphabets, so an unfamiliar site may resemble one you know."));
    L39:
        String r8 = normalizeLookalikes(r4);
        if (r8.contains("telegram") == false) goto L44;
        if (r3.contains("telegram") == true) goto L44;
    L57:
        r0.add(IosgramConfig.t("Адрес очень похож на домен Telegram, Fragment или другого известного сервиса, но отличается буквами. На такой странице лучше не вводить код входа и пароль.", "This address closely resembles Telegram, Fragment, or another known service with slight spelling differences. Avoid entering login codes or passwords there."));
    L58:
        String r9 = r7.getPath();
        if (TextUtils.isEmpty(r9) == true) goto L81;
        String r10 = r9.toLowerCase(Locale.ROOT);
        int r11 = r10.lastIndexOf(46);
        if (r11 < 0) goto L81;
        if (r11 >= (r10.length() - 1)) goto L81;
        String r12 = r10.substring(r11 + 1);
        if ("apk".equals(r12) == false) goto L67;
    L78:
        r0.add(IosgramConfig.t("Ссылка загружает программу или установочный файл (." + r12 + "). Открывайте такие файлы только из знакомых источников.", "This link downloads an application or installer file (." + r12 + "). Only open installers from sources you trust."));
        goto L81
    L67:
        if ("exe".equals(r12) == true) goto L78;
        if ("scr".equals(r12) == true) goto L78;
        if ("msi".equals(r12) == true) goto L78;
        if ("bat".equals(r12) == true) goto L78;
        if ("vbs".equals(r12) == true) goto L78;
        if ("hta".equals(r12) == false) goto L81;
    L44:
        if (r8.contains("teiegram") == true) goto L57;
        if (r8.contains("teleram") == true) goto L57;
        if (r8.contains("telegrarn") == true) goto L57;
        if (r8.contains("fragmnet") == true) goto L57;
        if (r8.contains("fragrnent") == true) goto L57;
        if (r8.contains("stearncommunity") == true) goto L57;
        if (r8.contains("steamcornmunity") == false) goto L58;
    L35:
        r4 = r3;
    L79:
        return r0;
    }

    private static ArrayList<String> analyzeFile(File r6, String r7) {
        ArrayList<String> r0 = new ArrayList();
        if (r7 == null) goto L5;
        String r8 = r7.trim();
    L6:
        String r1 = r8.toLowerCase(Locale.ROOT);
        if (r8.indexOf(8238) < 0) goto L9;
    L10:
        r0.add(IosgramConfig.t("В имени файла есть скрытый символ разворота текста, из-за которого настоящее расширение выглядит иначе.", "The filename contains a hidden text-direction character that makes its real extension look different."));
    L11:
        int r2 = r1.lastIndexOf(46);
        if (r2 >= 0) goto L14;
    L16:
        String r3 = "";
    L17:
        if (r2 <= 0) goto L28;
        if (EXEC_EXTS.contains(r3) == false) goto L28;
        String r4 = r1.substring(0, r2);
        int r9 = r4.lastIndexOf(46);
        if (r9 < 0) goto L28;
        if (r9 >= (r4.length() - 1)) goto L28;
        String r10 = r4.substring(r9 + 1);
        if (DOC_DECOY_EXTS.contains(r10) == false) goto L28;
        r0.add(IosgramConfig.t("У файла двойное расширение (." + r10 + "." + r3 + "): внешне он похож на обычный документ или снимок, но открывается как программа.", "This file uses a double extension (." + r10 + "." + r3 + "), so it looks like a document or image while opening as a program."));
    L28:
        if ("apk".equals(r3) == false) goto L30;
    L55:
        r0.add(IosgramConfig.t("Это установочный пакет приложения для Android (." + r3 + "). Перед установкой проверьте разрешения, которые запросит система.", "This is an Android app installer (." + r3 + "). Before installing, review the permissions Android asks you to grant."));
        if ("apk".equals(r3) == false) goto L58;
        inspectApkRisks(r6, r0);
    L58:
        return r0;
    L30:
        if ("xapk".equals(r3) == true) goto L55;
        if ("apks".equals(r3) == true) goto L55;
        if ("dex".equals(r3) == true) goto L55;
        if (EXEC_EXTS.contains(r3) == false) goto L40;
        r0.add(IosgramConfig.t("Это исполняемый файл или сценарий (." + r3 + "). При запуске на компьютере он сможет выполнять системные команды.", "This is an executable file or script (." + r3 + ") that can run system commands when opened on a computer."));
        return r0;
    L40:
        if ("zip".equals(r3) == false) goto L44;
        inspectZipArchive(r6, r0);
        return r0;
    L44:
        if ("html".equals(r3) == false) goto L46;
    L53:
        inspectHtmlOrSvg(r6, r3, r0);
        return r0;
    L46:
        if ("htm".equals(r3) == true) goto L53;
        if ("xhtml".equals(r3) == true) goto L53;
        if ("mhtml".equals(r3) == true) goto L53;
        if ("svg".equals(r3) == false) goto L58;
    L14:
        if (r2 >= (r1.length() - 1)) goto L16;
        r3 = r1.substring(r2 + 1);
        goto L17
    L9:
        if (r8.indexOf(8237) < 0) goto L11;
    L5:
        r8 = r6.getName();
        goto L6
    }

    private static void inspectApkRisks(File r5, ArrayList<String> r6) {
        ZipFile r0 = new ZipFile(r5);     // Catch: Throwable -> L34
        ZipEntry r7 = r0.getEntry("AndroidManifest.xml");     // Catch: Throwable -> L28
        if (r7 != null) goto L6;
    L26:
        r0.close();     // Catch: Throwable -> L34
        return;
    L6:
        if (r7.getSize() <= 0) goto L26;
        if (r7.getSize() >= 4194304) goto L26;
        String r8 = extractPrintableStrings(readUpTo(r0.getInputStream(r7), 524288));     // Catch: Throwable -> L28
        if (r8.contains("BIND_ACCESSIBILITY_SERVICE") == false) goto L13;
        r6.add(IosgramConfig.t("Приложение может попросить доступ к «Спецвозможностям»: это даёт право видеть содержимое экрана и нажимать кнопки от вашего имени.", "The app can ask for Accessibility access, which allows reading what is on your screen and tapping controls on your behalf."));     // Catch: Throwable -> L28
    L13:
        if (r8.contains("RECEIVE_SMS") == false) goto L15;
    L16:
        r6.add(IosgramConfig.t("Приложение запрашивает доступ к чтению входящих СМС, в том числе кодов подтверждения.", "The app requests permission to read incoming text messages, including verification codes."));     // Catch: Throwable -> L28
    L18:
        if (r8.contains("BIND_DEVICE_ADMIN") == false) goto L21;
        r6.add(IosgramConfig.t("Приложение может запросить права администратора устройства. Чтобы удалить такое приложение позже, сначала понадобится отключить это право в настройках.", "The app can request Device Administrator access, which requires turning that setting off before uninstalling it later."));     // Catch: Throwable -> L28
    L21:
        if (r8.contains("REQUEST_INSTALL_PACKAGES") == false) goto L24;
        r6.add(IosgramConfig.t("Приложение запрашивает разрешение устанавливать другие программы.", "The app requests permission to install additional apps."));     // Catch: Throwable -> L28
    L24:
        if (r8.contains("SYSTEM_ALERT_WINDOW") == false) goto L26;
        r6.add(IosgramConfig.t("Приложение запрашивает показ окон поверх других программ.", "The app requests permission to display windows over other apps."));     // Catch: Throwable -> L28
    L15:
        if (r8.contains("READ_SMS") == false) goto L18;
    L28:
        th = move-exception;
        r0.close();     // Catch: Throwable -> L31
    L33:
        throw th;     // Catch: Throwable -> L34
    L31:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L34
    }

    private static void inspectZipArchive(File r18, ArrayList<String> r19) {
        ZipFile r1 = new ZipFile(r18);     // Catch: Throwable -> L52
        Enumeration<? extends ZipEntry> r2 = r1.entries();     // Catch: Throwable -> L45
        int r3 = 0;
        String r7 = null;
        long r8 = 0;
        long r10 = 0;
        boolean r6 = false;
    L6:
        if (r2.hasMoreElements() == false) goto L32;
        if (r3 >= 1500) goto L32;
        ZipEntry r12 = r2.nextElement();     // Catch: Throwable -> L45
        r3 = r3 + 1;     // Catch: Throwable -> L45
        String r13 = r12.getName();     // Catch: Throwable -> L45
        if (r13 == null) goto L6;
        if (r13.contains("../") == false) goto L14;
    L15:
        r6 = true;
    L16:
        String r14 = r13.toLowerCase(Locale.ROOT);     // Catch: Throwable -> L45
        int r4 = r14.lastIndexOf(46);     // Catch: Throwable -> L45
        if (r4 < 0) goto L26;
        if (r4 >= (r14.length() - 1)) goto L26;
        if (r12.isDirectory() == true) goto L26;
        if (EXEC_EXTS.contains(r14.substring(r4 + 1)) == false) goto L26;
        r7 = r13;
    L26:
        if (r12.getSize() <= 0) goto L29;
        r8 = r8 + r12.getSize();     // Catch: Throwable -> L45
    L29:
        if (r12.getCompressedSize() <= 0) goto L6;
        r10 = r10 + r12.getCompressedSize();     // Catch: Throwable -> L45
        goto L6
    L14:
        if (r13.contains("..\\") == false) goto L16;
    L32:
        if (r6 == false) goto L34;
        r19.add(IosgramConfig.t("Некоторые файлы внутри архива указывают путь за пределами папки распаковки.", "Some entries inside this archive reference paths outside the extraction folder."));     // Catch: Throwable -> L45
    L34:
        if (r7 == null) goto L37;
        r19.add(IosgramConfig.t("Внутри архива находится программа или установочный файл: «" + r7 + "».", "This archive contains an executable or installer file: '" + r7 + "'."));     // Catch: Throwable -> L45
    L37:
        if (r10 > 0) goto L39;
    L43:
        r1.close();     // Catch: Throwable -> L52
        return;
    L39:
        if (r8 <= 419430400) goto L43;
        if ((r8 / r10) <= 150) goto L43;
        r19.add(IosgramConfig.t("Файлы в архиве сжаты сильнее обычного и при распаковке займут очень много места в памяти.", "This archive expands to a very large size when unpacked and may take up significant storage space."));     // Catch: Throwable -> L45
    L45:
        th = move-exception;
        r1.close();     // Catch: Throwable -> L49
    L66:
        throw th;     // Catch: Throwable -> L52
    L49:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L52
        throw th;     // Catch: Throwable -> L52
    }

    private static void inspectHtmlOrSvg(File r5, String r6, ArrayList<String> r7) {
        FileInputStream r1 = new FileInputStream(r5);     // Catch: Throwable -> L44
        String r8 = new String(readUpTo(r1, 65536), StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);     // Catch: Throwable -> L38
        if (r8.contains("type=\"password\"") == false) goto L9;
    L12:
        r7.add(IosgramConfig.t("В файле ." + r6 + " есть форма ввода пароля. Поскольку страница открывается из вложения, лучше не вводить на ней свои учётные данные.", "This ." + r6 + " file contains a password field. Because it opens from an attachment rather than a website, avoid entering your login details."));     // Catch: Throwable -> L38
    L14:
        if (r8.contains("<script") == true) goto L23;
        if (r8.contains("javascript:") == true) goto L23;
        if (r8.contains("onload=") == true) goto L23;
        if (r8.contains("onerror=") == true) goto L23;
    L36:
        r1.close();     // Catch: Throwable -> L44
        return;
    L23:
        if (r8.contains("atob(") == false) goto L25;
    L35:
        r7.add(IosgramConfig.t("Файл ." + r6 + " содержит скрипт, который может обращаться к сети при открытии страницы в браузере.", "This ." + r6 + " file includes script code that can make network requests when opened in a browser."));     // Catch: Throwable -> L38
        goto L36
    L25:
        if (r8.contains("eval(") == true) goto L35;
        if (r8.contains("fromcharcode") == true) goto L35;
        if (r8.contains("blob:") == true) goto L35;
        if (r8.contains("fetch(") == true) goto L35;
        if (r8.contains("xmlhttprequest") == true) goto L35;
        r7.add(IosgramConfig.t("Файл ." + r6 + " содержит встроенный скрипт, выполняющийся при открытии страницы.", "This ." + r6 + " file includes script code that runs when the page is opened."));     // Catch: Throwable -> L38
        goto L36
    L9:
        if (r8.contains("type='password'") == true) goto L12;
        if (r8.contains("type=password") == false) goto L14;
    L38:
        th = move-exception;
        r1.close();     // Catch: Throwable -> L41
    L43:
        throw th;     // Catch: Throwable -> L44
    L41:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L44
    }

    private static byte[] readUpTo(InputStream r6, int r7) throws Exception {
        int r0 = Math.min(r7, 8192);
        byte[] r1 = new byte[r0];
        ByteArrayOutputStream r2 = new ByteArrayOutputStream();
    L4:
        if (r2.size() >= r7) goto L9;
        int r3 = r6.read(r1, 0, Math.min(r0, r7 - r2.size()));
        if (r3 == (-1)) goto L9;
        r2.write(r1, 0, r3);
    L9:
        return r2.toByteArray();
    }

    private static String extractPrintableStrings(byte[] r5) {
        StringBuilder r0 = new StringBuilder(r5.length / 2);
        int r1 = 0;
    L4:
        if (r1 >= r5.length) goto L14;
        int r2 = r5[r1] & 255;
        if (r2 >= 32) goto L8;
    L10:
        if (r2 == 0) goto L12;
        r0.append(' ');
    L12:
        r1 = r1 + 1;
        goto L4
    L8:
        if (r2 > 126) goto L10;
        r0.append((char) r2);
        goto L12
    L14:
        return r0.toString();
    }

    private static boolean hasMixedScripts(String r10) {
        String[] r11 = r10.split("\\.");
        int r0 = r11.length;
        int r2 = 0;
    L3:
        if (r2 >= r0) goto L28;
        String r3 = r11[r2];
        int r4 = 0;
        boolean r5 = false;
        boolean r6 = false;
    L6:
        if (r4 >= r3.length()) goto L27;
        char r7 = r3.charAt(r4);
        if (r7 < 'a') goto L13;
        if (r7 > 'z') goto L13;
        r5 = true;
    L23:
        if (r5 == false) goto L26;
        if (r6 == false) goto L26;
        return true;
    L26:
        r4 = r4 + 1;
    L13:
        if (r7 < 1072) goto L17;
        if (r7 > 1103) goto L17;
    L22:
        r6 = true;
    L17:
        if (r7 == 1105) goto L22;
        if (r7 == 1110) goto L22;
        if (r7 != 1111) goto L23;
    L27:
        r2 = r2 + 1;
        goto L3
    L28:
        return false;
    }

    private static String normalizeLookalikes(String r3) {
        return r3.replace(1072, 'a').replace(1077, 'e').replace(1086, 'o').replace(1088, 'p').replace(1089, 'c').replace(1093, 'x').replace(1091, 'y').replace(1110, 'i').replace('0', 'o').replace('1', 'l');
    }

    private static void showRiskAlert(Activity r3, String r4, String r5, ArrayList<String> r6, final Runnable r7) {
        StringBuilder r0 = new StringBuilder();
        r0.append(r5);
        r0.append("\n\n");
        int r1 = 0;
    L4:
        if (r1 >= r6.size()) goto L9;
        r0.append(r6.get(r1));
        if (r1 >= (r6.size() - 1)) goto L8;
        r0.append("\n\n");
    L8:
        r1 = r1 + 1;
        goto L4
    L9:
        r0.append("\n\n");
        r0.append(IosgramConfig.t("Открывайте его, только если доверяете отправителю.", "Only open it if you trust the person who sent it."));
        AlertDialog r8 = new AlertDialog.Builder(r3).setTitle(r4).setMessage(r0.toString()).setPositiveButton(IosgramConfig.t("Отмена", "Cancel"), null).setNegativeButton(IosgramConfig.t("Всё равно открыть", "Open Anyway"), new IosgramSafetyGuard$$ExternalSyntheticLambda2(r7)).create();
        r8.show();
        TextView r9 = (TextView) r8.getButton(-2);
        if (r9 == null) goto L16;
        r9.setTextColor(Theme.getColor(Theme.key_text_RedBold));
        return;
    }

    static /* synthetic */ void lambda$showRiskAlert$2(Runnable r0, AlertDialog r1, int r2) {
        if (r0 == null) goto L5;
        r0.run();
        return;
    }

    private static Activity findActivity(Context r1) {
    L3:
        if ((r1 instanceof ContextWrapper) == false) goto L10;
        if ((r1 instanceof Activity) == true) goto L7;
        r1 = ((ContextWrapper) r1).getBaseContext();
        goto L3
    L7:
        return (Activity) r1;
    L10:
        return LaunchActivity.instance;
    }
}
