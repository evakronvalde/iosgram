package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.TextPaint;
import android.util.Base64;
import android.util.Xml;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Locale;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * F9 Quick Look: recognises a file and turns it into a page for the viewer's WebView (iOS look, light / dark).
 * Everything here runs on a background thread.
 */
public final class IosgramQuickLookContent {

    public static final String ASSET_HOST = "ql.iosgram.local";
    public static final String ASSET_BASE = "https://ql.iosgram.local/";
    public static final String INDEX_URL = ASSET_BASE + "index.html";
    public static final String DOC_URL = ASSET_BASE + "doc";
    public static final String ASSET_URL = ASSET_BASE + "asset";
    public static final String FONT_FALLBACK_URL = ASSET_BASE + "font-fallback.png";

    public static final int TYPE_UNKNOWN = 0, TYPE_MARKDOWN = 1, TYPE_TEXT = 2, TYPE_CODE = 3, TYPE_JSON = 4, TYPE_CSV = 5,
        TYPE_HTML = 6, TYPE_SVG = 7, TYPE_PDF = 8, TYPE_IMAGE = 9, TYPE_AUDIO = 10, TYPE_VIDEO = 11, TYPE_ZIP = 12, TYPE_APK = 13,
        TYPE_DOCX = 14, TYPE_XLSX = 15, TYPE_PPTX = 16, TYPE_ODF = 17, TYPE_EPUB = 18, TYPE_RTF = 19, TYPE_FONT = 20,
        TYPE_NOTEBOOK = 21, TYPE_HEIC = 22, TYPE_TSV = 23, TYPE_XML = 24, TYPE_BINARY = 25, TYPE_GZIP = 26, TYPE_TAR = 27;

    // 32d C7-05: 5 MB text/code/log limit with 200-line CSS content-visibility virtualization
    private static final long TEXT_LIMIT = 5L * 1024 * 1024;
    private static final int CHUNK_LINES = 200;
    private static final int HEX_PREVIEW_LIMIT = 16384;
    private static final int STRINGS_SCAN_LIMIT = 262144;
    private static final int STRINGS_MAX_ITEMS = 400;
    private static final long SHA256_SIZE_LIMIT = 16L * 1024 * 1024;

    public static String ext(String name) {
        if (name == null) return "";
        final int dot = name.lastIndexOf('.');
        return dot >= 0 && dot < name.length() - 1 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }

    private static final String[] CODE_EXT = {"java", "kt", "kts", "c", "h", "cpp", "hpp", "cc", "cs", "m", "mm", "swift", "py", "rb", "go", "rs",
        "js", "mjs", "cjs", "ts", "tsx", "jsx", "php", "pl", "lua", "sh", "bash", "zsh", "fish", "bat", "cmd", "ps1", "sql", "gradle", "groovy",
        "scala", "dart", "r", "vue", "svelte", "css", "scss", "sass", "less", "yaml", "yml", "toml", "ini", "cfg", "conf", "properties",
        "dockerfile", "makefile", "cmake", "asm", "s", "hs", "ex", "exs", "erl", "clj", "nim", "zig", "v", "sol", "proto", "graphql", "tex", "diff", "patch"};
    private static final String[] TEXT_EXT = {"txt", "text", "log", "nfo", "srt", "vtt", "ass", "sub", "lrc", "readme", "license", "env", "gitignore",
        "editorconfig", "vcf", "ics", "eml", "csr", "pem", "crt", "key", "asc", "me", "1st", "rst", "adoc", "org", "list", "m3u", "m3u8", "pls", "cue", "url"};

    private static final String[] BINARY_EXT = {"bin", "dat", "raw", "rom", "img", "iso", "dmg", "so", "dll", "exe", "msi", "elf",
        "o", "a", "lib", "dylib", "dex", "odex", "vdex", "art", "class", "pyc", "pyo", "wasm", "db", "sqlite", "sqlite3", "realm",
        "pb", "protobin", "onnx", "tflite", "pt", "pth", "safetensors", "gguf", "pak", "vpk", "wad", "sav", "bplist", "der", "cer",
        "p12", "pfx", "jks", "keystore", "bks", "pcap", "pcapng", "prof", "profm", "arsc", "flat", "bz2", "xz", "zst", "lz4", "7z",
        "rar", "cab", "deb", "rpm", "doc", "xls", "ppt", "psd", "ai", "indd", "blend", "fbx", "glb", "stl", "obb", "mid", "midi",
        "eot", "woff3", "lnk", "sys", "ko", "dmp", "core", "chk", "idx", "pack"};

    private static boolean in(String[] list, String e) {
        for (String s : list) if (s.equals(e)) return true;
        return false;
    }

    private static byte[] peekHeader(File f, int max) {
        if (f == null || !f.isFile()) return new byte[0];
        try (InputStream in = new FileInputStream(f)) {
            final byte[] b = new byte[max];
            int total = 0;
            int n;
            while (total < max && (n = in.read(b, total, max - total)) > 0) {
                total += n;
            }
            if (total == max) return b;
            final byte[] out = new byte[total];
            System.arraycopy(b, 0, out, 0, total);
            return out;
        } catch (Throwable ignore) {
            return new byte[0];
        }
    }

    private static boolean isFontMagic(byte[] b) {
        if (b == null || b.length < 4) return false;
        final int b0 = b[0] & 0xFF, b1 = b[1] & 0xFF, b2 = b[2] & 0xFF, b3 = b[3] & 0xFF;
        // TrueType (00 01 00 00) — check numTables sanity so arbitrary zero-prefixed binary isn't misclassified
        if (b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00 && b.length >= 12) {
            final int numTables = ((b[4] & 0xFF) << 8) | (b[5] & 0xFF);
            final int searchRange = ((b[6] & 0xFF) << 8) | (b[7] & 0xFF);
            return numTables >= 4 && numTables <= 128 && searchRange > 0 && (searchRange % 16) == 0;
        }
        // Apple TrueType 'true'
        if (b0 == 't' && b1 == 'r' && b2 == 'u' && b3 == 'e' && b.length >= 12) {
            final int numTables = ((b[4] & 0xFF) << 8) | (b[5] & 0xFF);
            return numTables >= 4 && numTables <= 128;
        }
        // OpenType CFF 'OTTO', WOFF 'wOFF', WOFF2 'wOF2', TrueType Collection 'ttcf'
        if (b0 == 'O' && b1 == 'T' && b2 == 'T' && b3 == 'O') return true;
        if (b0 == 'w' && b1 == 'O' && b2 == 'F' && (b3 == 'F' || b3 == '2')) return true;
        return b0 == 't' && b1 == 't' && b2 == 'c' && b3 == 'f';
    }

    private static boolean isTarMagic(byte[] b) {
        return b != null && b.length >= 263
            && b[257] == 'u' && b[258] == 's' && b[259] == 't' && b[260] == 'a' && b[261] == 'r';
    }

    private static boolean isGzipMagic(byte[] b) {
        return b != null && b.length >= 2 && (b[0] & 0xFF) == 0x1F && (b[1] & 0xFF) == 0x8B;
    }

    private static boolean isZipMagic(byte[] b) {
        return b != null && b.length >= 4 && b[0] == 'P' && b[1] == 'K'
            && ((b[2] == 3 && b[3] == 4) || (b[2] == 5 && b[3] == 6));
    }

    private static boolean looksBinaryBytes(byte[] b) {
        if (b == null || b.length == 0) return false;
        // UTF-16 BOM -> text
        if (b.length >= 2 && (((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE)
            || ((b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF))) {
            return false;
        }
        // Apple binary plist or Android compiled binary XML (AXML)
        if (b.length >= 8 && b[0] == 'b' && b[1] == 'p' && b[2] == 'l' && b[3] == 'i'
            && b[4] == 's' && b[5] == 't' && b[6] == '0') {
            return true;
        }
        if (b.length >= 4 && (b[0] & 0xFF) == 0x03 && (b[1] & 0xFF) == 0x00 && (b[2] & 0xFF) == 0x08 && (b[3] & 0xFF) == 0x00) {
            return true;
        }
        int ctrl = 0;
        for (int i = 0; i < b.length; i++) {
            final int v = b[i] & 0xFF;
            if (v == 0) return true;
            if (v < 0x09 || (v >= 0x0E && v < 0x20 && v != 0x1B)) ctrl++;
        }
        return b.length >= 16 && (ctrl * 100 / b.length) > 15;
    }

    /** Type by extension, then by MIME type, then by sniffing the first bytes. */
    public static int detect(File f, String name, String mime) {
        final String nm = name != null ? name : (f != null ? f.getName() : "");
        final String lower = nm.toLowerCase(Locale.ROOT);
        final String e = ext(nm);
        final byte[] head = peekHeader(f, 4096);
        if (lower.endsWith(".tar.gz") || "tgz".equals(e) || "gz".equals(e) || "gzip".equals(e) || "tgs".equals(e)) {
            return isGzipMagic(head) ? TYPE_GZIP : TYPE_BINARY;
        }
        switch (e) {
            case "md": case "markdown": case "mdown": case "mkd": case "mdx": return TYPE_MARKDOWN;
            case "json": case "geojson": case "webmanifest": case "har": case "lottie":
                return looksBinaryBytes(head) ? TYPE_BINARY : TYPE_JSON;
            case "ipynb": return looksBinaryBytes(head) ? TYPE_BINARY : TYPE_NOTEBOOK;
            case "csv": return looksBinaryBytes(head) ? TYPE_BINARY : TYPE_CSV;
            case "tsv": case "tab": return looksBinaryBytes(head) ? TYPE_BINARY : TYPE_TSV;
            case "html": case "htm": case "xhtml": case "mht": return looksBinaryBytes(head) ? TYPE_BINARY : TYPE_HTML;
            case "svg": return looksBinaryBytes(head) ? TYPE_BINARY : TYPE_SVG;
            case "xml": case "plist": case "xsd": case "xsl": case "rss": case "atom": case "kml": case "gpx": case "fb2":
                return looksBinaryBytes(head) ? TYPE_BINARY : TYPE_XML;
            case "pdf": return TYPE_PDF;
            case "jpg": case "jpeg": case "png": case "gif": case "webp": case "bmp": case "ico": case "avif": return TYPE_IMAGE;
            case "heic": case "heif": return TYPE_HEIC;
            case "mp3": case "m4a": case "m4b": case "aac": case "ogg": case "oga": case "opus": case "wav": case "flac": case "amr": case "weba": return TYPE_AUDIO;
            case "mp4": case "m4v": case "webm": case "mkv": case "3gp": case "mov": return TYPE_VIDEO;
            case "zip": case "jar": case "aar": case "aab": case "ipa": case "xapk": case "apks": case "cbz": case "whl": case "nupkg": case "crx": case "xpi": case "tgs-zip":
                return head.length == 0 || isZipMagic(head) ? TYPE_ZIP : TYPE_BINARY;
            case "tar": return head.length == 0 || isTarMagic(head) ? TYPE_TAR : TYPE_BINARY;
            case "apk": return TYPE_APK;
            case "docx": case "docm": case "dotx": return isZipMagic(head) ? TYPE_DOCX : TYPE_BINARY;
            case "xlsx": case "xlsm": case "xltx": return isZipMagic(head) ? TYPE_XLSX : TYPE_BINARY;
            case "pptx": case "pptm": case "ppsx": return isZipMagic(head) ? TYPE_PPTX : TYPE_BINARY;
            case "odt": case "ods": case "odp": case "ott": return isZipMagic(head) ? TYPE_ODF : TYPE_BINARY;
            case "epub": return isZipMagic(head) ? TYPE_EPUB : TYPE_BINARY;
            case "rtf": return TYPE_RTF;
            case "ttf": case "otf": case "woff": case "woff2": case "ttc": case "otc": return TYPE_FONT;
            case "attheme": case "tdesktop-palette":
                return looksBinaryBytes(head) ? TYPE_BINARY : TYPE_TEXT;
            case "tdesktop-theme":
                return isZipMagic(head) ? TYPE_ZIP : (looksBinaryBytes(head) ? TYPE_BINARY : TYPE_TEXT);
        }
        if (in(BINARY_EXT, e)) {
            if ("pack".equals(e) && isZipMagic(head)) return TYPE_ZIP;
            return TYPE_BINARY;
        }
        if (in(CODE_EXT, e)) return looksBinaryBytes(head) ? TYPE_BINARY : TYPE_CODE;
        if (in(TEXT_EXT, e)) return looksBinaryBytes(head) ? TYPE_BINARY : TYPE_TEXT;
        if (mime != null) {
            final String m = mime.toLowerCase(Locale.ROOT);
            if (m.startsWith("font/") || m.contains("font-ttf") || m.contains("font-otf") || m.contains("font-sfnt")
                || m.contains("font-woff") || m.equals("application/vnd.ms-opentype")) return TYPE_FONT;
            if (m.equals("application/pdf")) return TYPE_PDF;
            if (m.startsWith("image/")) return m.contains("heic") || m.contains("heif") ? TYPE_HEIC : TYPE_IMAGE;
            if (m.startsWith("audio/")) return TYPE_AUDIO;
            if (m.startsWith("video/")) return TYPE_VIDEO;
            if (m.equals("application/gzip") || m.equals("application/x-gzip")) return isGzipMagic(head) ? TYPE_GZIP : TYPE_BINARY;
            if (m.equals("application/x-tar")) return isTarMagic(head) ? TYPE_TAR : TYPE_BINARY;
            if (m.equals("application/zip") || m.equals("application/x-zip-compressed")) return isZipMagic(head) ? TYPE_ZIP : TYPE_BINARY;
            if (!looksBinaryBytes(head)) {
                if (m.equals("text/markdown")) return TYPE_MARKDOWN;
                if (m.equals("text/html")) return TYPE_HTML;
                if (m.equals("text/csv")) return TYPE_CSV;
                if (m.contains("json")) return TYPE_JSON;
                if (m.contains("xml")) return TYPE_XML;
                if (m.startsWith("text/")) return TYPE_TEXT;
            }
        }
        // sniff magic bytes
        if (head.length == 0) return TYPE_TEXT;
        final int n = head.length;
        if (n >= 4 && head[0] == '%' && head[1] == 'P' && head[2] == 'D' && head[3] == 'F') return TYPE_PDF;
        if (isZipMagic(head)) return TYPE_ZIP;
        if (isGzipMagic(head)) return TYPE_GZIP;
        if (isTarMagic(head)) return TYPE_TAR;
        if (isFontMagic(head)) return TYPE_FONT;
        if (n >= 3 && (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF) return TYPE_IMAGE;
        if (n >= 8 && (head[0] & 0xFF) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G') return TYPE_IMAGE;
        if (n >= 6 && head[0] == 'G' && head[1] == 'I' && head[2] == 'F' && head[3] == '8') return TYPE_IMAGE;
        if (n >= 12 && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
            && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P') return TYPE_IMAGE;
        if (n >= 5 && head[0] == '{' && head[1] == '\\' && head[2] == 'r' && head[3] == 't' && head[4] == 'f') return TYPE_RTF;
        if (!looksBinaryBytes(head)) {
            final String s = new String(head, 0, n, StandardCharsets.UTF_8).trim();
            if (s.startsWith("<!DOCTYPE html") || s.startsWith("<!doctype html") || s.startsWith("<html")) return TYPE_HTML;
            if (s.startsWith("<?xml") || (s.startsWith("<") && s.contains(">"))) return TYPE_XML;
            if (s.startsWith("{") || s.startsWith("[")) return TYPE_JSON;
            return TYPE_TEXT;
        }
        return TYPE_BINARY;
    }

    public static String typeName(int type, String name) {
        final String el = ext(name);
        final String e = el.toUpperCase(Locale.ROOT);
        switch (type) {
            case TYPE_MARKDOWN: return "Markdown";
            case TYPE_JSON: return "JSON";
            case TYPE_CSV: return "CSV";
            case TYPE_TSV: return "TSV";
            case TYPE_PDF: return t("PDF-документ", "PDF document");
            case TYPE_DOCX: return t("Документ Word", "Word document");
            case TYPE_XLSX: return t("Таблица Excel", "Excel spreadsheet");
            case TYPE_PPTX: return t("Презентация PowerPoint", "PowerPoint presentation");
            case TYPE_ODF: return "OpenDocument";
            case TYPE_EPUB: return t("Книга EPUB", "EPUB book");
            case TYPE_APK: return t("Приложение Android", "Android app");
            case TYPE_ZIP: return "pack".equals(el) ? t("Пакет эмодзи", "Emoji pack") : t("Архив ", "Archive ") + (e.isEmpty() ? "ZIP" : e);
            case TYPE_GZIP: return "tgs".equals(el) ? t("Стикер TGS (GZIP)", "TGS sticker (GZIP)") : t("Архив ", "Archive ") + (e.isEmpty() ? "GZIP" : e);
            case TYPE_TAR: return t("Архив TAR", "TAR archive");
            case TYPE_FONT: return t("Шрифт ", "Font ") + (e.isEmpty() ? "SFNT" : e);
            case TYPE_NOTEBOOK: return "Jupyter Notebook";
            case TYPE_BINARY:
                if ("prof".equals(el)) return "Android ART baseline profile";
                if ("profm".equals(el)) return "Android ART profile metadata";
                if ("pack".equals(el)) return t("Пакет данных", "Packed data");
                if ("dex".equals(el) || "odex".equals(el) || "vdex".equals(el)) return "Android Dalvik/ART (" + e + ")";
                if ("so".equals(el) || "elf".equals(el)) return t("Библиотека ELF", "ELF binary");
                if ("db".equals(el) || "sqlite".equals(el) || "sqlite3".equals(el)) return t("База данных SQLite", "SQLite database");
                if ("wasm".equals(el)) return "WebAssembly";
                return t("Бинарный файл", "Binary file") + (e.isEmpty() ? "" : " · " + e);
            default: return e.isEmpty() ? t("Файл", "File") : e;
        }
    }

    // ---- reading --------------------------------------------------------------------------------------------------

    public static class Page {
        public String html;          // page to show (served from https://ql.iosgram.local/index.html)
        public String url;           // optional direct URL
        public String baseUrl;       // legacy base for relative links
        public String plainText;     // for «Копировать текст» (text-like types)
        public boolean searchable = true;
        public boolean javascript;
        public boolean nativeBridge;
        public boolean zoom;
        public boolean truncated;
        public File pdf;             // PDF: rendered lazily through the bridge
        public int[][] pdfSizes;
        public File assetFile;       // local file served at https://ql.iosgram.local/asset (or /doc)
        public String assetMime;     // Content-Type for assetFile
        public boolean allowDirectDoc; // true for TYPE_HTML / TYPE_SVG rendered at /doc without JS
        public boolean fontFallback; // true for TYPE_FONT: enables lazy native FreeType specimen PNG at /font-fallback.png
    }

    static byte[] readBytes(File f, long limit) throws Exception {
        try (InputStream in = new FileInputStream(f)) {
            return readStream(in, limit);
        }
    }

    static byte[] readStream(InputStream in, long limit) throws Exception {
        final ByteArrayOutputStream bos = new ByteArrayOutputStream();
        final byte[] buf = new byte[65536];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            final int take = (int) Math.min(n, limit - total);
            bos.write(buf, 0, take);
            total += take;
            if (total >= limit) break;
        }
        return bos.toByteArray();
    }

    /** UTF-8 (strict) → UTF-16 by BOM → windows-1251 fallback. */
    static String decode(byte[] b) {
        if (b.length >= 2 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE) return new String(b, 2, b.length - 2, StandardCharsets.UTF_16LE);
        if (b.length >= 2 && (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF) return new String(b, 2, b.length - 2, StandardCharsets.UTF_16BE);
        int off = b.length >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF ? 3 : 0;
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(b, off, b.length - off)).toString();
        } catch (CharacterCodingException e) {
            // a truncated multi-byte sequence at the end of a cut file is fine
            try {
                int len = b.length - off;
                for (int cut = 1; cut <= 3 && len - cut > 0; cut++) {
                    try {
                        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                            .decode(ByteBuffer.wrap(b, off, len - cut)).toString();
                    } catch (CharacterCodingException ignore) {
                    }
                }
                return new String(b, off, b.length - off, Charset.forName("windows-1251"));
            } catch (Throwable t2) {
                return new String(b, off, b.length - off, StandardCharsets.ISO_8859_1);
            }
        }
    }

    static String readText(File f, Page page) throws Exception {
        final byte[] b = readBytes(f, TEXT_LIMIT);
        page.truncated = f.length() > TEXT_LIMIT;
        return decode(b);
    }

    /** Rich binary inspector fallback when a dedicated format parser fails or returns null. */
    public static Page binaryFallback(File file, String name, int originalType, String css, boolean parseFailed) throws Exception {
        final Page p = new Page();
        p.baseUrl = ASSET_BASE;
        final String banner = parseFailed
            ? t("Не удалось разобрать как ", "Could not parse as ") + typeName(originalType, name)
              + t(" — показан бинарный просмотр.", " — showing binary inspector.")
            : t("Предпросмотр для этого формата недоступен — показан бинарный просмотр.", "No native preview for this format — showing binary inspector.");
        return binaryPreview(file, name, p, css, banner);
    }

    /** A rich bounded hex/ASCII + strings + signature preview for any binary file. */
    private static Page binaryPreview(File file, String name, Page page, String css) throws Exception {
        return binaryPreview(file, name, page, css, null);
    }

    private static Page binaryPreview(File file, String name, Page page, String css, String banner) throws Exception {
        final long fileSize = file.length();
        final byte[] hexData = readBytes(file, HEX_PREVIEW_LIMIT);
        final byte[] scanData = fileSize <= HEX_PREVIEW_LIMIT ? hexData : readBytes(file, STRINGS_SCAN_LIMIT);
        page.truncated = fileSize > hexData.length;

        final String detected = detectMagicDescription(scanData, name);
        final double entropy = shannonEntropy(scanData, Math.min(scanData.length, 65536));
        final String sha256 = fileSize <= SHA256_SIZE_LIMIT ? computeSha256(file) : null;

        final StringBuilder plain = new StringBuilder(hexData.length * 4);
        final StringBuilder hexHtml = new StringBuilder(hexData.length * 8);
        for (int offset = 0; offset < hexData.length; offset += 16) {
            final String offStr = String.format(Locale.ROOT, "%08X", offset);
            plain.append(offStr).append("  ");
            hexHtml.append("<span class=\"hr\"><span class=\"ho\">").append(offStr).append("</span><span class=\"hb\">");
            final StringBuilder asciiPlain = new StringBuilder(16);
            final StringBuilder asciiHtml = new StringBuilder(32);
            for (int col = 0; col < 16; col++) {
                if (col == 8) {
                    plain.append(' ');
                    hexHtml.append(' ');
                }
                final int index = offset + col;
                if (index < hexData.length) {
                    final int value = hexData[index] & 0xFF;
                    final String hx = String.format(Locale.ROOT, "%02X", value);
                    plain.append(hx).append(' ');
                    if (value == 0) {
                        hexHtml.append("<i class=\"hz\">00</i> ");
                    } else {
                        hexHtml.append(hx).append(' ');
                    }
                    if (value >= 32 && value < 127) {
                        final char c = (char) value;
                        asciiPlain.append(c);
                        if (c == '&') asciiHtml.append("&amp;");
                        else if (c == '<') asciiHtml.append("&lt;");
                        else if (c == '>') asciiHtml.append("&gt;");
                        else asciiHtml.append(c);
                    } else {
                        asciiPlain.append('.');
                        asciiHtml.append("<i class=\"hz\">.</i>");
                    }
                } else {
                    plain.append("   ");
                    hexHtml.append("   ");
                }
            }
            plain.append(" |").append(asciiPlain).append("|\n");
            hexHtml.append("</span><span class=\"ha\">").append(asciiHtml).append("</span></span>\n");
        }
        page.plainText = plain.toString();

        final ArrayList<String[]> strings = extractAsciiStrings(scanData, 4, STRINGS_MAX_ITEMS);
        final String e = ext(name).toUpperCase(Locale.ROOT);
        final String badge = e.isEmpty() ? "BIN" : (e.length() > 5 ? e.substring(0, 5) : e);

        final StringBuilder b = new StringBuilder(hexHtml.length() + 4096);
        b.append("<div class=\"hero\"><div class=\"big\">").append(esc(badge)).append("</div><h1>")
            .append(esc(name)).append("</h1><p>")
            .append(esc(detected)).append(" · ").append(esc(AndroidUtilities.formatFileSize(fileSize)))
            .append("</p></div>");
        if (banner != null) {
            b.append("<p class=\"note\" style=\"text-align:center;margin-top:8px\">").append(esc(banner)).append("</p>");
        }
        b.append("<div class=\"grp\"><div class=\"bact\">")
            .append("<button class=\"bp\" onclick=\"Ql.openWith()\">").append(esc(t("Открыть в…", "Open With…"))).append("</button>")
            .append("<button class=\"bs\" onclick=\"Ql.share()\">").append(esc(t("Поделиться", "Share"))).append("</button>")
            .append("</div>");
        b.append("<div class=\"hd\">").append(esc(t("Сведения", "Information"))).append("</div><div class=\"list\">");
        metaRow(b, t("Сигнатура", "Signature"), detected);
        metaRow(b, t("Размер", "Size"), AndroidUtilities.formatFileSize(fileSize) + " (" + String.format(Locale.ROOT, "%,d", fileSize) + " B)");
        if (scanData.length > 0) {
            final String entHint = entropy >= 7.5 ? t(" (сжат / зашифрован)", " (compressed / encrypted)")
                : entropy >= 5.5 ? t(" (плотные данные)", " (dense data)")
                : t(" (структурированный)", " (structured)");
            metaRow(b, t("Энтропия", "Entropy"), String.format(Locale.ROOT, "%.2f / 8.00", entropy) + entHint);
        }
        if (sha256 != null) {
            metaRow(b, "SHA-256", sha256);
        } else {
            metaRow(b, "SHA-256", t("файл > 16 МБ", "file > 16 MB"));
        }
        b.append("</div>");

        if (fileSize == 0) {
            b.append("<p class=\"note\" style=\"margin-top:16px;text-align:center\">")
                .append(esc(t("Файл пустой (0 байт).", "Empty file (0 bytes)."))).append("</p></div>");
        } else {
            b.append("<div class=\"btabs\">")
                .append("<button id=\"bt0\" class=\"on\" onclick=\"btab(0)\">Hex (")
                .append(esc(AndroidUtilities.formatFileSize(hexData.length))).append(")</button>")
                .append("<button id=\"bt1\" onclick=\"btab(1)\">").append(esc(t("Строки", "Strings")))
                .append(" (").append(strings.size()).append(")</button></div>");
            b.append("<div id=\"bp0\"><p class=\"note\" style=\"padding:0 4px;margin-top:8px\">")
                .append(esc(page.truncated
                    ? t("Показаны первые 16 КБ из ", "Showing first 16 KB of ") + AndroidUtilities.formatFileSize(fileSize) + "."
                    : t("Полный шестнадцатеричный дамп файла.", "Full hexadecimal dump of the file.")))
                .append("</p><div class=\"hw\"><pre class=\"hx\">").append(hexHtml).append("</pre></div></div>");
            b.append("<div id=\"bp1\" style=\"display:none\">");
            if (strings.isEmpty()) {
                b.append("<p class=\"note\" style=\"padding:12px 4px\">")
                    .append(esc(t("Печатных ASCII-строк (≥ 4 символов) в первых 256 КБ не найдено.", "No printable ASCII strings (≥ 4 chars) found in the first 256 KB.")))
                    .append("</p>");
            } else {
                b.append("<p class=\"note\" style=\"padding:0 4px;margin-top:8px\">")
                    .append(esc(t("Печатные строки из первых ", "Printable strings from the first ")
                        + AndroidUtilities.formatFileSize(scanData.length)
                        + (strings.size() >= STRINGS_MAX_ITEMS ? t(" (лимит 400).", " (capped at 400).") : ".")))
                    .append("</p><div class=\"list\">");
                for (String[] item : strings) {
                    b.append("<div class=\"srow\"><span class=\"so\">").append(item[0])
                        .append("</span><span class=\"st\">").append(esc(item[1])).append("</span></div>");
                }
                b.append("</div>");
            }
            b.append("</div></div>");
        }

        final String extra = "<style>body{background:var(--grouped)}"
            + ".bact{display:flex;gap:10px;margin:14px 0 4px}.bact button{flex:1;height:44px;border:0;border-radius:22px;font:600 15px -apple-system,system-ui,sans-serif;cursor:pointer}"
            + ".bact .bp{background:var(--acc);color:#fff}.bact .bs{background:var(--fill);color:var(--acc)}"
            + ".mr{display:flex;justify-content:space-between;align-items:flex-start;gap:12px;padding:11px 18px;font-size:14.5px;position:relative}"
            + ".mr+.mr::before{content:'';position:absolute;top:0;left:18px;right:0;border-top:.5px solid var(--sep)}"
            + ".mr .mk{color:var(--sec);flex:none}.mr .mv{text-align:right;word-break:break-all;font-family:ui-monospace,'SF Mono',Menlo,monospace;font-size:13px}"
            + ".btabs{display:flex;gap:8px;margin:18px 0 6px}.btabs button{flex:1;height:36px;border:0;border-radius:18px;font:600 14px -apple-system,system-ui,sans-serif;background:var(--fill);color:var(--label);cursor:pointer}"
            + ".btabs button.on{background:var(--acc);color:#fff}"
            + ".hw{background:var(--card);border-radius:18px;overflow:auto;-webkit-overflow-scrolling:touch;padding:12px 14px}"
            + ".hx{margin:0;padding:0;background:none;border-radius:0;font:11.5px/1.55 ui-monospace,'SF Mono',Menlo,'Roboto Mono',monospace;white-space:pre;overflow:visible}"
            + ".hr{display:inline}.ho{color:var(--acc);opacity:.85;margin-right:10px;user-select:none}.hb{margin-right:10px}.ha{color:var(--sec)}.hz{font-style:normal;opacity:.38}"
            + ".srow{display:flex;gap:10px;padding:8px 14px;font:12.5px/1.4 ui-monospace,'SF Mono',Menlo,monospace;position:relative}"
            + ".srow+.srow::before{content:'';position:absolute;top:0;left:14px;right:0;border-top:.5px solid var(--sep)}"
            + ".so{color:var(--acc);opacity:.85;flex:none;user-select:none}.st{word-break:break-all;min-width:0}</style>"
            + "<script>function btab(i){var p0=document.getElementById('bp0'),p1=document.getElementById('bp1'),t0=document.getElementById('bt0'),t1=document.getElementById('bt1');"
            + "if(p0)p0.style.display=i===0?'':'none';if(p1)p1.style.display=i===1?'':'none';"
            + "if(t0)t0.className=i===0?'on':'';if(t1)t1.className=i===1?'on':'';}</script>";
        page.html = frame(css, b.toString(), extra);
        page.javascript = true;
        page.nativeBridge = true;
        return page;
    }

    private static void metaRow(StringBuilder b, String key, String value) {
        b.append("<div class=\"mr\"><span class=\"mk\">").append(esc(key))
            .append("</span><span class=\"mv\">").append(esc(value)).append("</span></div>");
    }

    private static double shannonEntropy(byte[] data, int len) {
        if (data == null || len <= 0) return 0.0;
        final int[] freq = new int[256];
        for (int i = 0; i < len; i++) freq[data[i] & 0xFF]++;
        double ent = 0.0;
        final double inv = 1.0 / len;
        final double ln2 = Math.log(2.0);
        for (int c : freq) {
            if (c > 0) {
                final double p = c * inv;
                ent -= p * (Math.log(p) / ln2);
            }
        }
        return ent;
    }

    private static String computeSha256(File file) {
        try {
            final MessageDigest md = MessageDigest.getInstance("SHA-256");
            final byte[] buf = new byte[65536];
            try (InputStream in = new FileInputStream(file)) {
                int n;
                while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            }
            final byte[] d = md.digest();
            final StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte x : d) sb.append(String.format(Locale.ROOT, "%02x", x & 0xFF));
            return sb.toString();
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static ArrayList<String[]> extractAsciiStrings(byte[] data, int minLen, int maxItems) {
        final ArrayList<String[]> out = new ArrayList<>();
        if (data == null || data.length == 0) return out;
        int start = -1;
        for (int i = 0; i <= data.length; i++) {
            final int v = i < data.length ? (data[i] & 0xFF) : 0;
            final boolean ok = (v >= 0x20 && v < 0x7F) || v == '\t';
            if (ok) {
                if (start < 0) start = i;
            } else if (start >= 0) {
                final int len = i - start;
                if (len >= minLen) {
                    final int take = Math.min(len, 240);
                    String s = new String(data, start, take, StandardCharsets.US_ASCII).trim();
                    if (s.length() >= minLen) {
                        if (len > take) s = s + "…";
                        out.add(new String[]{String.format(Locale.ROOT, "%06X", start), s});
                        if (out.size() >= maxItems) break;
                    }
                }
                start = -1;
            }
        }
        return out;
    }

    private static boolean startsWith(byte[] b, int... sig) {
        if (b == null || b.length < sig.length) return false;
        for (int i = 0; i < sig.length; i++) {
            if ((b[i] & 0xFF) != sig[i]) return false;
        }
        return true;
    }

    private static String detectMagicDescription(byte[] b, String name) {
        if (b == null || b.length == 0) return t("Пустой файл", "Empty file");
        if (startsWith(b, 0x7F, 'E', 'L', 'F')) {
            final String bits = b.length > 4 ? (b[4] == 2 ? "64-bit" : b[4] == 1 ? "32-bit" : "?") : "";
            final String end = b.length > 5 ? (b[5] == 1 ? "LE" : b[5] == 2 ? "BE" : "") : "";
            String arch = "";
            if (b.length >= 20) {
                final int em = b[5] == 2 ? (((b[18] & 0xFF) << 8) | (b[19] & 0xFF)) : ((b[18] & 0xFF) | ((b[19] & 0xFF) << 8));
                if (em == 0xB7) arch = " AArch64";
                else if (em == 0x28) arch = " ARM";
                else if (em == 0x3E) arch = " x86-64";
                else if (em == 0x03) arch = " x86";
                else if (em == 0xF3) arch = " RISC-V";
            }
            return ("ELF " + bits + " " + end + arch).trim();
        }
        if (startsWith(b, 'M', 'Z')) return "Windows PE/COFF (MZ)";
        if (startsWith(b, 0xCF, 0xFA, 0xED, 0xFE) || startsWith(b, 0xFE, 0xED, 0xFA, 0xCF)) return "Mach-O 64-bit";
        if (startsWith(b, 0xCE, 0xFA, 0xED, 0xFE) || startsWith(b, 0xFE, 0xED, 0xFA, 0xCE)) return "Mach-O 32-bit";
        if (startsWith(b, 0xCA, 0xFE, 0xBA, 0xBE)) {
            return b.length >= 8 && (b[7] & 0xFF) >= 45 ? "Java Class bytecode" : "Mach-O Universal (FAT)";
        }
        if (startsWith(b, 'd', 'e', 'x', '\n')) return "Android Dalvik DEX";
        if (startsWith(b, 'd', 'e', 'y', '\n')) return "Android Optimized ODEX";
        if (startsWith(b, 'v', 'd', 'e', 'x')) return "Android ART VDEX";
        if (startsWith(b, 'p', 'r', 'o', 0)) return "Android ART baseline profile";
        if (startsWith(b, 'p', 'r', 'm', 0)) return "Android ART profile metadata";
        if (startsWith(b, 0x03, 0x00, 0x08, 0x00)) return "Android Binary XML (AXML)";
        if (startsWith(b, 0x02, 0x00, 0x0C, 0x00)) return "Android Resource Table (ARSC)";
        if (startsWith(b, 0x00, 'a', 's', 'm')) return "WebAssembly (WASM)";
        if (startsWith(b, 'S', 'Q', 'L', 'i', 't', 'e', ' ', 'f', 'o', 'r', 'm', 'a', 't', ' ', '3', 0)) {
            if (b.length >= 20) {
                int pageSz = ((b[16] & 0xFF) << 8) | (b[17] & 0xFF);
                if (pageSz == 1) pageSz = 65536;
                return "SQLite 3 (" + pageSz + " B/page)";
            }
            return "SQLite 3 database";
        }
        if (startsWith(b, 'b', 'p', 'l', 'i', 's', 't', '0')) return "Apple Binary Property List";
        if (startsWith(b, 'P', 'K', 3, 4) || startsWith(b, 'P', 'K', 5, 6)) return "ZIP / PKWARE container";
        if (startsWith(b, 0x1F, 0x8B)) return "GZIP compressed data";
        if (startsWith(b, 'B', 'Z', 'h')) return "BZIP2 compressed data";
        if (startsWith(b, 0xFD, '7', 'z', 'X', 'Z', 0x00)) return "XZ (LZMA2) compressed data";
        if (startsWith(b, 0x28, 0xB5, 0x2F, 0xFD)) return "Zstandard (zstd) archive";
        if (startsWith(b, 0x04, 0x22, 0x4D, 0x18)) return "LZ4 frame";
        if (startsWith(b, '7', 'z', 0xBC, 0xAF, 0x27, 0x1C)) return "7-Zip archive";
        if (startsWith(b, 'R', 'a', 'r', '!', 0x1A, 0x07, 0x01, 0x00)) return "RAR 5 archive";
        if (startsWith(b, 'R', 'a', 'r', '!', 0x1A, 0x07, 0x00)) return "RAR 4 archive";
        if (isTarMagic(b)) return "POSIX TAR archive";
        if (startsWith(b, '%', 'P', 'D', 'F')) return "PDF document";
        if (startsWith(b, 0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1)) return "Microsoft OLE2 (DOC/XLS/PPT/MSI)";
        if (startsWith(b, 'O', 'T', 'T', 'O')) return "OpenType font (CFF)";
        if (startsWith(b, 'w', 'O', 'F', 'F')) return "WOFF web font";
        if (startsWith(b, 'w', 'O', 'F', '2')) return "WOFF2 web font";
        if (startsWith(b, 't', 't', 'c', 'f')) return "TrueType Font Collection (TTC)";
        if (isFontMagic(b)) return "TrueType font (SFNT)";
        if (startsWith(b, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) return "PNG image";
        if (startsWith(b, 0xFF, 0xD8, 0xFF)) return "JPEG image";
        if (startsWith(b, 'G', 'I', 'F', '8')) return "GIF image";
        if (startsWith(b, '8', 'B', 'P', 'S')) return "Adobe Photoshop (PSD)";
        if (startsWith(b, 'B', 'M')) return "BMP bitmap";
        if (startsWith(b, 'R', 'I', 'F', 'F') && b.length >= 12) {
            return "RIFF container (" + new String(b, 8, 4, StandardCharsets.US_ASCII) + ")";
        }
        if (b.length >= 12 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') {
            return "ISO BMFF / MP4 (" + new String(b, 8, 4, StandardCharsets.US_ASCII).trim() + ")";
        }
        if (startsWith(b, 0x1A, 0x45, 0xDF, 0xA3)) return "Matroska / WebM (EBML)";
        if (startsWith(b, 'O', 'g', 'g', 'S')) return "Ogg container";
        if (startsWith(b, 'f', 'L', 'a', 'C')) return "FLAC audio";
        if (startsWith(b, 'I', 'D', '3')) return "MP3 audio (ID3)";
        if (startsWith(b, 'G', 'G', 'U', 'F')) return "GGUF ML model weights";
        if (startsWith(b, 'P', 'A', 'R', '1')) return "Apache Parquet";
        if (startsWith(b, 0x89, 'H', 'D', 'F', 0x0D, 0x0A, 0x1A, 0x0A)) return "HDF5 binary data";
        if (startsWith(b, 0x0A, 0x0D, 0x0D, 0x0A)) return "PCAPNG packet capture";
        if (startsWith(b, 0xD4, 0xC3, 0xB2, 0xA1) || startsWith(b, 0xA1, 0xB2, 0xC3, 0xD4)) return "PCAP packet capture";
        if (startsWith(b, 0x30, 0x82)) return "ASN.1 DER certificate / key";
        if (startsWith(b, 'g', 'l', 'T', 'F')) return "glTF binary 3D model (GLB)";
        return typeName(TYPE_BINARY, name);
    }

    private static Page gzipPreview(File f, String name, Page p, String css) throws Exception {
        final byte[] out;
        boolean cut = false;
        final long maxOut = 2L * 1024 * 1024;
        try (InputStream raw = new BufferedInputStream(new FileInputStream(f));
             GZIPInputStream gz = new GZIPInputStream(raw)) {
            final ByteArrayOutputStream bos = new ByteArrayOutputStream();
            final byte[] buf = new byte[32768];
            long total = 0;
            int n;
            while ((n = gz.read(buf)) > 0) {
                if (total + n > maxOut) {
                    bos.write(buf, 0, (int) (maxOut - total));
                    cut = true;
                    break;
                }
                bos.write(buf, 0, n);
                total += n;
            }
            out = bos.toByteArray();
        }
        if (isTarMagic(out)) {
            return tarFromBytes(out, name, f.length(), cut, p, css);
        }
        if (!looksBinaryBytes(out)) {
            final String text = decode(out);
            p.plainText = text;
            p.truncated = cut;
            final String note = "<p class=\"note\">" + esc(t("Распаковано из GZIP: ", "Decompressed from GZIP: ")
                + AndroidUtilities.formatFileSize(f.length()) + " → " + AndroidUtilities.formatFileSize(out.length)
                + (cut ? t(" (показаны первые 2 МБ).", " (first 2 MB shown).") : ".")) + "</p>";
            final String trimmed = text.trim();
            if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                String pretty = text;
                if (text.length() <= 512 * 1024) {
                    try {
                        final Object o = new JSONTokener(trimmed).nextValue();
                        if (o instanceof JSONObject) pretty = ((JSONObject) o).toString(2);
                        else if (o instanceof JSONArray) pretty = ((JSONArray) o).toString(2);
                        pretty = pretty.replace("\\/", "/");
                    } catch (Throwable ignore) {
                    }
                }
                p.html = frame(css, note + "<pre class=\"src\">" + lines(highlightJson(pretty)) + "</pre>", null);
            } else {
                p.html = frame(css, note + "<pre class=\"src\">" + lines(esc(text)) + "</pre>", null);
            }
            return p;
        }
        return binaryPreview(f, name, p, css, t("GZIP-архив с бинарным содержимым (", "GZIP archive with binary contents (")
            + AndroidUtilities.formatFileSize(out.length) + (cut ? "+" : "") + ").");
    }

    private static Page tarPreview(File f, String name, Page p, String css) throws Exception {
        final ArrayList<String[]> rows = new ArrayList<>();
        long totalSize = 0;
        boolean cut = false;
        try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
            final byte[] hdr = new byte[512];
            while (rows.size() < 2000) {
                int r = readFully(in, hdr);
                if (r < 512) break;
                boolean allZero = true;
                for (int i = 0; i < 512; i++) if (hdr[i] != 0) { allZero = false; break; }
                if (allZero) break;
                final String entryName = tarString(hdr, 0, 100);
                final String prefix = tarString(hdr, 345, 155);
                final String full = prefix.isEmpty() ? entryName : prefix + "/" + entryName;
                final long sz = tarOctal(hdr, 124, 12);
                final byte typeFlag = hdr[156];
                if (typeFlag != '5' && !full.endsWith("/") && !full.isEmpty() && typeFlag != 'x' && typeFlag != 'g') {
                    rows.add(new String[]{full, String.valueOf(sz)});
                    totalSize += sz;
                }
                final long skipBytes = ((sz + 511L) / 512L) * 512L;
                long skipped = 0;
                while (skipped < skipBytes) {
                    final long s = in.skip(skipBytes - skipped);
                    if (s <= 0) {
                        if (in.read() < 0) break;
                        skipped++;
                    } else {
                        skipped += s;
                    }
                }
            }
            if (rows.size() >= 2000) cut = true;
        }
        return buildTarPage(rows, name, f.length(), totalSize, cut, p, css);
    }

    private static Page tarFromBytes(byte[] tar, String name, long compressedSize, boolean cutStream, Page p, String css) {
        final ArrayList<String[]> rows = new ArrayList<>();
        long totalSize = 0;
        int off = 0;
        while (off + 512 <= tar.length && rows.size() < 2000) {
            boolean allZero = true;
            for (int i = 0; i < 512; i++) if (tar[off + i] != 0) { allZero = false; break; }
            if (allZero) break;
            final String entryName = tarString(tar, off, 100);
            final String prefix = tarString(tar, off + 345, 155);
            final String full = prefix.isEmpty() ? entryName : prefix + "/" + entryName;
            final long sz = tarOctal(tar, off + 124, 12);
            final byte typeFlag = tar[off + 156];
            if (typeFlag != '5' && !full.endsWith("/") && !full.isEmpty() && typeFlag != 'x' && typeFlag != 'g') {
                rows.add(new String[]{full, String.valueOf(sz)});
                totalSize += sz;
            }
            final long adv = 512L + ((sz + 511L) / 512L) * 512L;
            if (adv <= 0 || off + adv > Integer.MAX_VALUE) break;
            off += (int) adv;
        }
        return buildTarPage(rows, name, compressedSize, totalSize, cutStream || rows.size() >= 2000, p, css);
    }

    private static Page buildTarPage(ArrayList<String[]> rows, String name, long archiveSize, long totalSize, boolean cut, Page p, String css) {
        final StringBuilder b = new StringBuilder();
        b.append("<div class=\"hero\"><div class=\"big\">TAR</div><h1>").append(esc(name)).append("</h1><p>")
            .append(rows.size()).append(cut ? "+ " : " ").append(esc(t("файлов", "files")))
            .append(" · ").append(esc(AndroidUtilities.formatFileSize(archiveSize)))
            .append(" → ").append(esc(AndroidUtilities.formatFileSize(totalSize))).append("</p></div>");
        if (cut) {
            b.append("<p class=\"note\" style=\"text-align:center\">")
                .append(esc(t("Показана часть содержимого большого архива.", "Showing a partial listing of a large archive."))).append("</p>");
        }
        b.append("<div class=\"grp\"><div class=\"list\">");
        for (String[] r : rows) {
            final String path = r[0];
            final int slash = path.lastIndexOf('/');
            final String fname = slash >= 0 ? path.substring(slash + 1) : path;
            final String dir = slash >= 0 ? path.substring(0, slash) : "";
            final String e = ext(fname);
            final String ic = e.isEmpty() ? "•" : (e.length() > 4 ? e.substring(0, 4).toUpperCase(Locale.ROOT) : e.toUpperCase(Locale.ROOT));
            b.append("<div class=\"row\"><div class=\"ic\" style=\"background:#8E8E93\">").append(esc(ic))
                .append("</div><div class=\"tt\"><div class=\"nm\">").append(esc(fname)).append("</div>");
            if (!dir.isEmpty()) b.append("<div class=\"sb\">").append(esc(dir)).append("</div>");
            b.append("</div><div class=\"vl\">").append(esc(AndroidUtilities.formatFileSize(Long.parseLong(r[1])))).append("</div></div>");
        }
        b.append("</div></div>");
        p.html = frame(css + "body{background:var(--grouped)}", b.toString(), null);
        return p;
    }

    private static int readFully(InputStream in, byte[] buf) throws Exception {
        int total = 0;
        while (total < buf.length) {
            final int n = in.read(buf, total, buf.length - total);
            if (n <= 0) break;
            total += n;
        }
        return total;
    }

    private static String tarString(byte[] b, int off, int len) {
        int end = off;
        final int max = Math.min(b.length, off + len);
        while (end < max && b[end] != 0) end++;
        return new String(b, off, end - off, StandardCharsets.UTF_8).trim();
    }

    private static long tarOctal(byte[] b, int off, int len) {
        long val = 0;
        final int max = Math.min(b.length, off + len);
        for (int i = off; i < max; i++) {
            final byte c = b[i];
            if (c == 0 || c == ' ') {
                if (val != 0) break;
                continue;
            }
            if (c >= '0' && c <= '7') val = (val << 3) | (c - '0');
        }
        return val;
    }

    private static String mediaMimeForExt(String name, String fallback) {
        final String e = ext(name);
        switch (e) {
            case "jpg": case "jpeg": return "image/jpeg";
            case "png": return "image/png";
            case "gif": return "image/gif";
            case "webp": return "image/webp";
            case "bmp": return "image/bmp";
            case "ico": return "image/x-icon";
            case "avif": return "image/avif";
            case "svg": return "image/svg+xml";
            case "html": case "htm": case "xhtml": return "text/html";
            case "mp4": case "m4v": return "video/mp4";
            case "webm": return "video/webm";
            case "mkv": return "video/x-matroska";
            case "3gp": return "video/3gpp";
            case "mov": return "video/quicktime";
            case "mp3": return "audio/mpeg";
            case "m4a": case "m4b": case "aac": return "audio/mp4";
            case "ogg": case "oga": case "opus": return "audio/ogg";
            case "wav": return "audio/wav";
            case "flac": return "audio/flac";
            case "amr": return "audio/amr";
            case "weba": return "audio/webm";
            default: return fallback;
        }
    }

    static String esc(String s) {
        return IosgramMarkdown.esc(s);
    }

    static String escAttr(String s) {
        return IosgramMarkdown.escAttr(s);
    }

    static String fileUrl(File f) {
        return android.net.Uri.fromFile(f).toString();
    }

    // ---- page frame -----------------------------------------------------------------------------------------------

    public static String css(boolean dark, int topPx, int bottomPx, int accent) {
        final String acc = String.format(Locale.US, "#%06X", accent & 0xFFFFFF);
        return ":root{color-scheme:" + (dark ? "dark" : "light") + ";--bg:" + (dark ? "#000" : "#fff") + ";--grouped:" + (dark ? "#000" : "#F2F2F7")
            + ";--card:" + (dark ? "#1C1C1E" : "#fff") + ";--label:" + (dark ? "#fff" : "#000") + ";--sec:" + (dark ? "rgba(235,235,245,.6)" : "rgba(60,60,67,.6)")
            + ";--sep:" + (dark ? "rgba(84,84,88,.65)" : "rgba(60,60,67,.29)") + ";--fill:" + (dark ? "rgba(118,118,128,.24)" : "rgba(118,118,128,.12)")
            + ";--acc:" + acc + ";--code:" + (dark ? "#1C1C1E" : "#F2F2F7") + "}"
            + "*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}"
            + "html{background:var(--bg)}body{margin:0;padding:" + topPx + "px 0 " + bottomPx + "px;background:var(--bg);color:var(--label);"
            + "font:17px/1.47 -apple-system,'SF Pro Text',system-ui,Roboto,'Helvetica Neue',Arial,sans-serif;-webkit-text-size-adjust:100%;overflow-wrap:break-word}"
            + "a{color:var(--acc);text-decoration:none}"
            + ".doc{max-width:760px;margin:0 auto;padding:8px 20px 24px}"
            + ".doc h1{font-size:30px;line-height:1.2;font-weight:700;margin:22px 0 12px;letter-spacing:-.4px}"
            + ".doc h2{font-size:24px;line-height:1.25;font-weight:700;margin:24px 0 10px;padding-bottom:6px;border-bottom:.5px solid var(--sep)}"
            + ".doc h3{font-size:20px;font-weight:600;margin:20px 0 8px}.doc h4,.doc h5,.doc h6{font-size:17px;font-weight:600;margin:18px 0 6px}"
            + ".doc p{margin:0 0 14px}.doc ul,.doc ol{padding-left:26px;margin:0 0 14px}.doc li{margin:3px 0}"
            + ".doc li.task{list-style:none;margin-left:-24px}.cb{display:inline-block;width:18px;height:18px;border-radius:50%;border:1.6px solid var(--sec);vertical-align:-3px;margin-right:8px}"
            + ".cb.on{background:var(--acc);border-color:var(--acc);box-shadow:inset 0 0 0 3px var(--bg)}"
            + ".doc blockquote{margin:0 0 14px;padding:2px 14px;border-left:3px solid var(--acc);color:var(--sec)}"
            + ".doc hr{border:0;border-top:.5px solid var(--sep);margin:22px 0}.doc img{max-width:100%;border-radius:12px}"
            + "code{font:14.5px/1.45 ui-monospace,'SF Mono',Menlo,'Roboto Mono',monospace;background:var(--fill);padding:1px 5px;border-radius:6px}"
            + "pre{background:var(--code);border-radius:14px;padding:12px 14px;overflow:auto;margin:0 0 14px}pre code{background:none;padding:0;font-size:13.5px}"
            + ".tw{overflow:auto;margin:0 0 14px;border-radius:14px;border:.5px solid var(--sep)}table{border-collapse:collapse;font-size:15px;min-width:100%}"
            + "th,td{padding:8px 12px;border-bottom:.5px solid var(--sep);text-align:left;vertical-align:top;white-space:pre-wrap}th{font-weight:600;background:var(--fill);position:sticky;top:0}"
            + "tr:last-child td{border-bottom:0}mark{background:rgba(255,214,10,.5);color:inherit}"
            + ".src{margin:0;padding:8px 0 24px;font:13px/1.55 ui-monospace,'SF Mono',Menlo,'Roboto Mono',monospace;counter-reset:ln;white-space:pre-wrap;word-break:break-word}"
            + ".src span.l{display:block;padding:0 16px 0 58px;position:relative;min-height:1.55em}"
            + ".src span.l::before{counter-increment:ln;content:counter(ln);position:absolute;left:0;width:44px;text-align:right;color:var(--sec);opacity:.7;user-select:none}"
            + ".chunk{content-visibility:auto;contain-intrinsic-size:auto 3200px}"
            + ".plain{margin:0;padding:10px 18px 24px;font:15px/1.5 -apple-system,system-ui,Roboto,sans-serif;white-space:pre-wrap;word-break:break-word}"
            + ".js{color:" + (dark ? "#FC6A5D" : "#C41A16") + "}.jn{color:" + (dark ? "#D0BF69" : "#1C00CF") + "}.jb{color:" + (dark ? "#FC5FA3" : "#AA0D91") + ";font-weight:600}"
            + ".jk{color:" + (dark ? "#6BDFFF" : "#0B4F79") + "}"
            + ".grp{max-width:760px;margin:0 auto;padding:0 16px 24px}.hd{font-size:13px;text-transform:uppercase;color:var(--sec);margin:24px 16px 7px}"
            + ".list{background:var(--card);border-radius:26px;overflow:hidden}.row{display:flex;align-items:center;gap:12px;min-height:52px;padding:8px 18px;position:relative}"
            + ".row+.row::before{content:'';position:absolute;top:0;left:62px;right:0;border-top:.5px solid var(--sep)}"
            + ".row .ic{width:32px;height:32px;border-radius:8px;flex:none;display:flex;align-items:center;justify-content:center;color:#fff;font-size:11px;font-weight:700}"
            + ".row .tt{flex:1;min-width:0}.row .nm{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.row .sb{font-size:13px;color:var(--sec);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}"
            + ".row .vl{color:var(--sec);font-size:15px;flex:none}.row.tap{cursor:pointer;transition:background .15s}.row.tap:active{background:var(--fill)}"
            + ".row.tap .chev{width:8px;height:13px;flex:none;margin-left:-4px;opacity:.5}"
            + ".hero .zipic{width:96px;height:120px;display:block}"
            + ".hero{display:flex;flex-direction:column;align-items:center;text-align:center;padding:28px 24px 8px}.hero img{width:96px;height:96px;border-radius:22px}"
            + ".hero .big{width:96px;height:120px;border-radius:14px;background:var(--fill);display:flex;align-items:flex-end;justify-content:center;padding-bottom:16px;font-weight:700;color:var(--acc);font-size:18px;position:relative}"
            + ".hero h1{font-size:22px;margin:14px 0 2px}.hero p{color:var(--sec);margin:0;font-size:15px}"
            + ".tabs{position:sticky;top:" + topPx + "px;z-index:3;display:flex;gap:6px;overflow:auto;padding:8px 16px;background:var(--bg)}"
            + ".tabs button{border:0;border-radius:16px;padding:6px 14px;font:15px -apple-system,system-ui,sans-serif;background:var(--fill);color:var(--label);white-space:nowrap}"
            + ".tabs button.on{background:var(--acc);color:#fff}"
            + ".slide{background:var(--card);border-radius:18px;aspect-ratio:16/9;margin:0 16px 16px;padding:18px 22px;overflow:hidden;box-shadow:0 1px 6px rgba(0,0,0,.08);display:flex;flex-direction:column;justify-content:center}"
            + ".slide .n{font-size:12px;color:var(--sec)}.slide h2{margin:4px 0 8px;font-size:22px}.slide p{margin:2px 0;font-size:15px}"
            + ".media{display:flex;align-items:center;justify-content:center;min-height:calc(100vh - " + (topPx + bottomPx) + "px);padding:12px}"
            + ".media video{max-width:100%;max-height:calc(100vh - " + (topPx + bottomPx + 24) + "px);border-radius:14px;background:#000}"
            + ".media img{max-width:100%;max-height:calc(100vh - " + (topPx + bottomPx + 24) + "px)}"
            + ".note{max-width:760px;margin:0 auto 10px;padding:0 20px;font-size:13px;color:var(--sec)}";
    }

    static String frame(String css, String body, String extraHead) {
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
            + "<style>" + css + "</style>" + (extraHead == null ? "" : extraHead) + "</head><body>" + body + "</body></html>";
    }

    // ---- builders -------------------------------------------------------------------------------------------------

    public static Page build(File f, String name, int type, String css, boolean dark) throws Exception {
        final Page p = new Page();
        p.baseUrl = ASSET_BASE;
        if (f.length() == 0 && type != TYPE_BINARY) {
            p.searchable = false;
            p.html = frame(css, "<div class=\"hero\" style=\"padding-top:60px\"><div class=\"big\">0 B</div><h1>"
                + esc(name) + "</h1><p>" + esc(t("Файл пустой (0 байт).", "Empty file (0 bytes).")) + "</p></div>", null);
            return p;
        }
        switch (type) {
            case TYPE_MARKDOWN: {
                final String md = readText(f, p);
                p.plainText = md;
                p.html = frame(css, note(p) + "<article class=\"doc\">" + IosgramMarkdown.toHtml(md) + "</article>", null);
                return p;
            }
            case TYPE_JSON: {
                final String text = readText(f, p);
                p.plainText = text;
                String pretty = text;
                try {
                    final Object o = new JSONTokener(text.trim()).nextValue();
                    if (o instanceof JSONObject) pretty = ((JSONObject) o).toString(2);
                    else if (o instanceof JSONArray) pretty = ((JSONArray) o).toString(2);
                    pretty = pretty.replace("\\/", "/");
                } catch (Throwable ignore) {
                }
                p.html = frame(css, note(p) + "<pre class=\"src\">" + lines(highlightJson(pretty)) + "</pre>", null);
                return p;
            }
            case TYPE_NOTEBOOK:
                return notebook(f, p, css);
            case TYPE_CSV:
            case TYPE_TSV: {
                final String text = readText(f, p);
                p.plainText = text;
                p.html = frame(css, note(p) + csvTable(text, type == TYPE_TSV ? '\t' : detectDelimiter(text)), null);
                return p;
            }
            case TYPE_CODE:
            case TYPE_XML: {
                final String text = readText(f, p);
                p.plainText = text;
                p.html = frame(css, note(p) + "<pre class=\"src\">" + lines(esc(text)) + "</pre>", null);
                return p;
            }
            case TYPE_TEXT: {
                final String text = readText(f, p);
                p.plainText = text;
                p.html = frame(css, note(p) + "<div class=\"plain\">" + chunkedPlain(text) + "</div>", null);
                return p;
            }
            case TYPE_HTML:
            case TYPE_SVG:
                // User-supplied local documents are untrusted; serve strictly through /doc with CSP script-src 'none'.
                p.allowDirectDoc = true;
                p.assetFile = f;
                p.assetMime = type == TYPE_SVG ? "image/svg+xml" : "text/html";
                p.javascript = false;
                p.zoom = true;
                return p;
            case TYPE_IMAGE:
            case TYPE_HEIC: {
                File img = f;
                String imgMime = mediaMimeForExt(name, "image/*");
                if (type == TYPE_HEIC || "bmp".equals(ext(name))) {
                    final Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
                    if (b != null) {
                        img = new File(AndroidUtilities.getCacheDir(), "iosgram_ql_" + Math.abs(f.getAbsolutePath().hashCode()) + ".jpg");
                        try (java.io.FileOutputStream fos = new java.io.FileOutputStream(img)) {
                            b.compress(Bitmap.CompressFormat.JPEG, 92, fos);
                        }
                        b.recycle();
                        imgMime = "image/jpeg";
                    }
                }
                p.assetFile = img;
                p.assetMime = imgMime;
                p.searchable = false;
                p.zoom = true;
                p.html = frame(css + "body{background:" + (dark ? "#000" : "#fff") + "}", "<div class=\"media\"><img src=\"" + ASSET_URL + "\" alt=\"\"></div>", null);
                return p;
            }
            case TYPE_VIDEO:
                p.assetFile = f;
                p.assetMime = mediaMimeForExt(name, "video/mp4");
                p.searchable = false;
                p.html = frame(css, "<div class=\"media\"><video src=\"" + ASSET_URL + "\" controls playsinline autoplay></video></div>", null);
                return p;
            case TYPE_AUDIO:
                p.assetFile = f;
                p.assetMime = mediaMimeForExt(name, "audio/mpeg");
                p.searchable = false;
                p.html = frame(css + "audio{width:100%;max-width:520px}", "<div class=\"hero\"><div class=\"big\" style=\"align-items:center;padding:0;font-size:44px\">♪</div><h1>"
                    + esc(name) + "</h1><p>" + esc(AndroidUtilities.formatFileSize(f.length())) + "</p></div><div class=\"media\" style=\"min-height:0\"><audio src=\""
                    + ASSET_URL + "\" controls autoplay></audio></div>", null);
                return p;
            case TYPE_PDF:
                return pdf(f, p, css);
            case TYPE_APK:
                return apk(f, name, p, css);
            case TYPE_ZIP:
                p.html = frame(css, zipListing(f, name), null);
                p.javascript = true;
                p.nativeBridge = true;
                return p;
            case TYPE_GZIP:
                return gzipPreview(f, name, p, css);
            case TYPE_TAR:
                return tarPreview(f, name, p, css);
            case TYPE_DOCX:
                return docx(f, p, css);
            case TYPE_XLSX:
                return xlsx(f, p, css);
            case TYPE_PPTX:
                return pptx(f, p, css);
            case TYPE_ODF:
                return odf(f, p, css);
            case TYPE_EPUB:
                return epub(f, p, css);
            case TYPE_RTF: {
                final String text = rtfToText(decodeRtfBytes(readBytes(f, TEXT_LIMIT)));
                p.plainText = text;
                p.html = frame(css, "<pre class=\"plain\">" + linkify(esc(text)) + "</pre>", null);
                return p;
            }
            case TYPE_FONT:
                return font(f, name, p, css);
            case TYPE_BINARY:
                return binaryPreview(f, name, p, css);
        }
        return binaryPreview(f, name, p, css);
    }

    private static String note(Page p) {
        return p.truncated ? "<p class=\"note\">" + esc(t("Файл большой — показаны первые 5 МБ.", "The file is large — the first 5 MB are shown.")) + "</p>" : "";
    }

    private static String lines(String escapedHtml) {
        final StringBuilder b = new StringBuilder(escapedHtml.length() + 2048);
        final String[] ls = escapedHtml.split("\n", -1);
        final int n = ls.length > 1 && ls[ls.length - 1].isEmpty() ? ls.length - 1 : ls.length;
        for (int i = 0; i < n; i++) {
            if (i % CHUNK_LINES == 0) {
                if (i > 0) b.append("</section>");
                b.append("<section class=\"chunk\">");
            }
            b.append("<span class=\"l\">").append(ls[i]).append("</span>");
        }
        if (n > 0) b.append("</section>");
        return b.toString();
    }

    private static String chunkedPlain(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        final String[] ls = raw.split("\n", -1);
        final StringBuilder b = new StringBuilder(raw.length() + 1024);
        for (int i = 0; i < ls.length; i++) {
            if (i % CHUNK_LINES == 0) {
                if (i > 0) b.append("</section>");
                b.append("<section class=\"chunk\">");
            }
            b.append(linkify(esc(ls[i])));
            if (i + 1 < ls.length) b.append('\n');
        }
        if (ls.length > 0) b.append("</section>");
        return b.toString();
    }

    private static final Pattern URL = Pattern.compile("(https?://[^\\s<>&\"]+[^\\s<>&\".,:;)\\]!?])");

    private static String linkify(String escaped) {
        return URL.matcher(escaped).replaceAll("<a href=\"$1\">$1</a>");
    }

    private static String highlightJson(String json) {
        final String e = esc(json);
        final Matcher m = Pattern.compile("(\"(?:[^\"\\\\]|\\\\.)*\")(\\s*:)?|\\b(-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)\\b|\\b(true|false|null)\\b").matcher(e);
        final StringBuilder b = new StringBuilder(e.length() + e.length() / 4);
        int last = 0;
        while (m.find()) {
            b.append(e, last, m.start());
            if (m.group(1) != null) {
                b.append("<span class=\"").append(m.group(2) != null ? "jk" : "js").append("\">").append(m.group(1)).append("</span>");
                if (m.group(2) != null) b.append(m.group(2));
            } else if (m.group(3) != null) {
                b.append("<span class=\"jn\">").append(m.group(3)).append("</span>");
            } else {
                b.append("<span class=\"jb\">").append(m.group(4)).append("</span>");
            }
            last = m.end();
        }
        b.append(e.substring(last));
        return b.toString();
    }

    private static char detectDelimiter(String text) {
        final String head = text.length() > 4000 ? text.substring(0, 4000) : text;
        final char[] cands = {',', ';', '\t', '|'};
        char best = ',';
        int bestCount = -1;
        for (char c : cands) {
            int count = 0;
            for (int i = 0; i < head.length(); i++) if (head.charAt(i) == c) count++;
            if (count > bestCount) {
                bestCount = count;
                best = c;
            }
        }
        return best;
    }

    private static String csvTable(String text, char d) {
        final ArrayList<ArrayList<String>> rows = new ArrayList<>();
        ArrayList<String> row = new ArrayList<>();
        final StringBuilder cell = new StringBuilder();
        boolean q = false;
        for (int i = 0; i < text.length() && rows.size() < 5000; i++) {
            final char c = text.charAt(i);
            if (q) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else q = false;
                } else cell.append(c);
            } else if (c == '"' && cell.length() == 0) {
                q = true;
            } else if (c == d) {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString());
                cell.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else cell.append(c);
        }
        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString());
            rows.add(row);
        }
        final StringBuilder b = new StringBuilder("<div class=\"tw\" style=\"margin:8px 12px\"><table>");
        for (int r = 0; r < rows.size(); r++) {
            b.append("<tr>");
            for (String c : rows.get(r)) b.append(r == 0 ? "<th>" : "<td>").append(esc(c)).append(r == 0 ? "</th>" : "</td>");
            b.append("</tr>");
        }
        b.append("</table></div>");
        if (rows.size() >= 5000) b.append("<p class=\"note\">").append(esc(t("Показаны первые 5000 строк.", "The first 5000 rows are shown."))).append("</p>");
        return b.toString();
    }

    private static Page notebook(File f, Page p, String css) throws Exception {
        final String text = readText(f, p);
        p.plainText = text;
        final StringBuilder b = new StringBuilder("<article class=\"doc\">");
        try {
            final JSONObject nb = new JSONObject(text);
            final JSONArray cells = nb.optJSONArray("cells");
            for (int i = 0; cells != null && i < cells.length(); i++) {
                final JSONObject c = cells.getJSONObject(i);
                final String src = joinSource(c.opt("source"));
                if ("markdown".equals(c.optString("cell_type"))) {
                    b.append(IosgramMarkdown.toHtml(src));
                } else if ("code".equals(c.optString("cell_type"))) {
                    b.append("<pre><code>").append(esc(src)).append("</code></pre>");
                    final JSONArray outs = c.optJSONArray("outputs");
                    for (int k = 0; outs != null && k < outs.length(); k++) {
                        final JSONObject o = outs.getJSONObject(k);
                        String out = joinSource(o.opt("text"));
                        final JSONObject data = o.optJSONObject("data");
                        if (out.isEmpty() && data != null) {
                            final String png = joinSource(data.opt("image/png"));
                            if (!png.isEmpty()) {
                                b.append("<p><img src=\"data:image/png;base64,").append(png.replace("\n", "")).append("\" alt=\"\"></p>");
                                continue;
                            }
                            out = joinSource(data.opt("text/plain"));
                        }
                        if (!out.isEmpty()) b.append("<pre style=\"background:none;border:.5px solid var(--sep)\"><code>").append(esc(out)).append("</code></pre>");
                    }
                } else {
                    b.append("<pre>").append(esc(src)).append("</pre>");
                }
            }
        } catch (Throwable e) {
            b.append("<pre class=\"src\">").append(lines(esc(text))).append("</pre>");
        }
        b.append("</article>");
        p.html = frame(css, b.toString(), null);
        return p;
    }

    private static String joinSource(Object o) {
        if (o == null) return "";
        if (o instanceof JSONArray) {
            final StringBuilder b = new StringBuilder();
            for (int i = 0; i < ((JSONArray) o).length(); i++) b.append(((JSONArray) o).optString(i));
            return b.toString();
        }
        return String.valueOf(o);
    }

    // ---- PDF (pages rendered lazily by the viewer through a JS bridge) -------------------------------------------

    private static Page pdf(File f, Page p, String css) throws Exception {
        final android.os.ParcelFileDescriptor fd = android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY);
        final android.graphics.pdf.PdfRenderer r = new android.graphics.pdf.PdfRenderer(fd);
        final int n = r.getPageCount();
        p.pdfSizes = new int[n][2];
        for (int i = 0; i < n; i++) {
            final android.graphics.pdf.PdfRenderer.Page pg = r.openPage(i);
            p.pdfSizes[i][0] = pg.getWidth();
            p.pdfSizes[i][1] = pg.getHeight();
            pg.close();
        }
        r.close();
        fd.close();
        p.pdf = f;
        p.searchable = false;
        p.javascript = true;
        p.nativeBridge = true;
        p.zoom = true;
        final StringBuilder b = new StringBuilder();
        b.append("<div id=\"pages\" style=\"padding:8px 10px 0\">");
        for (int i = 0; i < n; i++) {
            b.append("<div class=\"pg\" data-i=\"").append(i).append("\" style=\"aspect-ratio:").append(p.pdfSizes[i][0]).append('/').append(Math.max(1, p.pdfSizes[i][1]))
                .append("\"><img id=\"p").append(i).append("\" alt=\"\"></div>");
        }
        b.append("</div><div id=\"cnt\" class=\"cnt\"></div>");
        final String extra = "<style>body{background:var(--grouped)}.pg{background:#fff;margin:0 auto 10px;max-width:900px;border-radius:6px;box-shadow:0 1px 6px rgba(0,0,0,.15);overflow:hidden}"
            + ".pg img{width:100%;height:100%;display:block}.cnt{position:fixed;left:50%;bottom:28px;transform:translateX(-50%);background:rgba(30,30,32,.78);color:#fff;"
            + "font:600 14px -apple-system,system-ui,sans-serif;border-radius:16px;padding:6px 14px;opacity:0;transition:opacity .3s;pointer-events:none}.cnt.on{opacity:1}</style>"
            + "<script>var asked={},tm=0;function setPage(i,u){var im=document.getElementById('p'+i);if(im)im.src=u}"
            + "window.addEventListener('DOMContentLoaded',function(){var io=new IntersectionObserver(function(es){es.forEach(function(e){var i=+e.target.dataset.i;"
            + "if(e.isIntersecting&&!asked[i]){asked[i]=1;Pdf.render(i)}})},{rootMargin:'1200px 0px'});document.querySelectorAll('.pg').forEach(function(d){io.observe(d)});"
            + "var c=document.getElementById('cnt'),pg=document.querySelectorAll('.pg');window.addEventListener('scroll',function(){var y=window.innerHeight/2,cur=0;"
            + "for(var k=0;k<pg.length;k++){var r=pg[k].getBoundingClientRect();if(r.top<y){cur=k}else break}c.textContent=(cur+1)+' / '+pg.length;c.classList.add('on');"
            + "clearTimeout(tm);tm=setTimeout(function(){c.classList.remove('on')},1200)},{passive:true})});</script>";
        p.html = frame(css, b.toString(), extra);
        return p;
    }

    // ---- archives -------------------------------------------------------------------------------------------------

    private static String icon(String label, int color) {
        return "<div class=\"ic\" style=\"background:" + String.format(Locale.US, "#%06X", color & 0xFFFFFF) + "\">" + esc(label) + "</div>";
    }

    private static int extColor(String e) {
        switch (e) {
            case "jpg": case "jpeg": case "png": case "gif": case "webp": case "svg": return 0xFF34C759;
            case "mp3": case "m4a": case "ogg": case "wav": case "flac": return 0xFFFF2D55;
            case "mp4": case "mov": case "mkv": case "webm": return 0xFFAF52DE;
            case "pdf": return 0xFFFF3B30;
            case "zip": case "rar": case "7z": case "jar": case "apk": return 0xFF8E8E93;
            case "doc": case "docx": case "txt": case "md": return 0xFF007AFF;
            case "xls": case "xlsx": case "csv": return 0xFF30B158;
            case "xml": case "json": case "html": case "js": case "java": case "kt": case "py": return 0xFFFF9500;
            default: return 0xFF5AC8FA;
        }
    }

    /** #68 H2.2: the archive document of iOS Files — a page with a folded corner, a zipper and its pull tab. */
    private static String archiveIcon(String label) {
        final StringBuilder z = new StringBuilder();
        z.append("<svg class=\"zipic\" viewBox=\"0 0 96 120\" xmlns=\"http://www.w3.org/2000/svg\">")
            .append("<defs><linearGradient id=\"zg\" x1=\"0\" y1=\"0\" x2=\"0\" y2=\"1\"><stop offset=\"0\" stop-color=\"#C9CBD1\"/><stop offset=\"1\" stop-color=\"#9A9DA6\"/></linearGradient></defs>")
            .append("<path d=\"M12 1.5h50L94.5 34v74.5a10 10 0 0 1-10 10H12a10 10 0 0 1-10-10V11.5a10 10 0 0 1 10-10z\" style=\"fill:var(--card);stroke:var(--sep)\" stroke-width=\"1.5\"/>")
            .append("<path d=\"M62 1.5V24a10 10 0 0 0 10 10h22.5\" style=\"fill:var(--fill);stroke:var(--sep)\" stroke-width=\"1.5\" stroke-linejoin=\"round\"/>");
        for (int i = 0; i < 8; i++) {
            final int y = 2 + i * 7;
            z.append("<rect x=\"").append(i % 2 == 0 ? 41 : 48).append("\" y=\"").append(y).append("\" width=\"7\" height=\"4.5\" rx=\"1\" fill=\"url(#zg)\"/>");
        }
        z.append("<rect x=\"39\" y=\"60\" width=\"18\" height=\"26\" rx=\"5\" fill=\"url(#zg)\"/>")
            .append("<rect x=\"44.5\" y=\"70\" width=\"7\" height=\"10\" rx=\"2.5\" style=\"fill:var(--card)\"/>")
            .append("<text x=\"48\" y=\"108\" text-anchor=\"middle\" font-family=\"-apple-system,system-ui,sans-serif\" font-size=\"13\" font-weight=\"700\" style=\"fill:var(--sec)\">")
            .append(esc(label.length() > 5 ? label.substring(0, 5) : label)).append("</text></svg>");
        return z.toString();
    }

    private static String zipListing(File f, String name) throws Exception {
        final StringBuilder b = new StringBuilder();
        long total = 0;
        int files = 0;
        final TreeMap<String, long[]> folders = new TreeMap<>();
        final ArrayList<String[]> rows = new ArrayList<>();
        try (ZipFile zip = new ZipFile(f)) {
            final Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                final ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                files++;
                final long size = Math.max(0, e.getSize());
                total += size;
                final String path = e.getName();
                final int slash = path.lastIndexOf('/');
                final String dir = slash > 0 ? path.substring(0, slash) : "";
                final long[] agg = folders.get(dir);
                if (agg == null) folders.put(dir, new long[]{1, size});
                else {
                    agg[0]++;
                    agg[1] += size;
                }
                if (rows.size() < 3000) rows.add(new String[]{path, String.valueOf(size)});
            }
        }
        b.append("<div class=\"hero\">").append(archiveIcon(ext(name).toUpperCase(Locale.ROOT))).append("<h1>").append(esc(name)).append("</h1><p>")
            .append(files).append(' ').append(esc(t("файлов · ", "files · "))).append(esc(AndroidUtilities.formatFileSize(total))).append(esc(t(" после распаковки", " unpacked")))
            .append("</p></div><div class=\"grp\">");
        Collections.sort(rows, (a, c) -> a[0].compareToIgnoreCase(c[0]));
        String lastDir = null;
        for (String[] r : rows) {
            final String path = r[0];
            final int slash = path.lastIndexOf('/');
            final String dir = slash > 0 ? path.substring(0, slash) : "";
            if (!dir.equals(lastDir)) {
                if (lastDir != null) b.append("</div>");
                b.append("<div class=\"hd\">").append(esc(dir.isEmpty() ? "/" : dir)).append("</div><div class=\"list\">");
                lastDir = dir;
            }
            final String fname = slash >= 0 ? path.substring(slash + 1) : path;
            final String e = ext(fname);
            // #68 H2.1: a tap opens the file in the same viewer (Ql.openEntry → unpacked into the cache)
            b.append("<div class=\"row tap\" data-p=\"").append(escAttr(path)).append("\" onclick=\"Ql.openEntry(this.dataset.p)\">")
                .append(icon(e.isEmpty() ? "•" : e.length() > 4 ? e.substring(0, 4).toUpperCase(Locale.ROOT) : e.toUpperCase(Locale.ROOT), extColor(e)))
                .append("<div class=\"tt\"><div class=\"nm\">").append(esc(fname)).append("</div></div><div class=\"vl\">")
                .append(esc(AndroidUtilities.formatFileSize(Long.parseLong(r[1])))).append("</div>")
                .append("<svg class=\"chev\" viewBox=\"0 0 8 13\"><path d=\"M1.5 1.5l5 5-5 5\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/></svg></div>");
        }
        if (lastDir != null) b.append("</div>");
        if (files > rows.size()) b.append("<p class=\"note\">").append(esc(t("Показаны первые 3000 файлов.", "The first 3000 files are shown."))).append("</p>");
        b.append("</div>");
        return b.toString();
    }

    private static Page apk(File f, String name, Page p, String css) throws Exception {
        final StringBuilder b = new StringBuilder();
        try {
            final PackageManager pm = ApplicationLoader.applicationContext.getPackageManager();
            final PackageInfo info = pm.getPackageArchiveInfo(f.getAbsolutePath(), PackageManager.GET_PERMISSIONS);
            if (info != null && info.applicationInfo != null) {
                final ApplicationInfo ai = info.applicationInfo;
                ai.sourceDir = f.getAbsolutePath();
                ai.publicSourceDir = f.getAbsolutePath();
                final CharSequence label = ai.loadLabel(pm);
                String iconUri = null;
                try {
                    final Drawable d = ai.loadIcon(pm);
                    final Bitmap bm = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
                    final Canvas c = new Canvas(bm);
                    d.setBounds(0, 0, 192, 192);
                    d.draw(c);
                    final ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    bm.compress(Bitmap.CompressFormat.PNG, 100, bos);
                    iconUri = "data:image/png;base64," + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
                    bm.recycle();
                } catch (Throwable ignore) {
                }
                b.append("<div class=\"hero\">");
                if (iconUri != null) b.append("<img src=\"").append(iconUri).append("\" alt=\"\">");
                b.append("<h1>").append(esc(String.valueOf(label))).append("</h1><p>").append(esc(info.packageName)).append("</p></div><div class=\"grp\"><div class=\"hd\">")
                    .append(esc(t("Информация", "Information"))).append("</div><div class=\"list\">");
                infoRow(b, t("Версия", "Version"), (info.versionName != null ? info.versionName : "—") + " (" + (Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode) + ")");
                if (Build.VERSION.SDK_INT >= 24) infoRow(b, t("Мин. Android API", "Min Android API"), String.valueOf(ai.minSdkVersion));
                infoRow(b, t("Целевой API", "Target API"), String.valueOf(ai.targetSdkVersion));
                infoRow(b, t("Размер", "Size"), AndroidUtilities.formatFileSize(f.length()));
                try {
                    final PackageInfo installed = pm.getPackageInfo(info.packageName, 0);
                    infoRow(b, t("Установлено", "Installed"), installed.versionName != null ? installed.versionName : "✓");
                } catch (Throwable ignore) {
                    infoRow(b, t("Установлено", "Installed"), t("нет", "no"));
                }
                b.append("</div>");
                if (info.requestedPermissions != null && info.requestedPermissions.length > 0) {
                    b.append("<div class=\"hd\">").append(esc(t("Разрешения", "Permissions"))).append(" · ").append(info.requestedPermissions.length).append("</div><div class=\"list\">");
                    for (String perm : info.requestedPermissions) {
                        b.append("<div class=\"row\"><div class=\"tt\"><div class=\"nm\">").append(esc(perm.replaceFirst("^android\\.permission\\.", ""))).append("</div></div></div>");
                    }
                    b.append("</div>");
                }
                b.append("</div>");
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        b.append(zipListing(f, name));
        p.html = frame(css, b.toString(), null);
        p.javascript = true; // #68 H2.1: the entries of the APK listing open too (Ql.openEntry)
        p.nativeBridge = true;
        return p;
    }

    private static void infoRow(StringBuilder b, String k, String v) {
        b.append("<div class=\"row\"><div class=\"tt\"><div class=\"nm\">").append(esc(k)).append("</div></div><div class=\"vl\">").append(esc(v)).append("</div></div>");
    }

    // ---- Office Open XML ------------------------------------------------------------------------------------------

    private static XmlPullParser parser(ZipFile zip, String entry) throws Exception {
        final ZipEntry e = zip.getEntry(entry);
        if (e == null) return null;
        final XmlPullParser xp = Xml.newPullParser();
        xp.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
        xp.setInput(new java.io.ByteArrayInputStream(readStream(zip.getInputStream(e), 64L * 1024 * 1024)), null);
        return xp;
    }

    private static HashMap<String, String> rels(ZipFile zip, String entry) {
        final HashMap<String, String> map = new HashMap<>();
        try {
            final XmlPullParser xp = parser(zip, entry);
            if (xp == null) return map;
            for (int ev = xp.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = xp.next()) {
                if (ev == XmlPullParser.START_TAG && "Relationship".equals(xp.getName())) {
                    map.put(xp.getAttributeValue(null, "Id"), xp.getAttributeValue(null, "Target"));
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return map;
    }

    private static String imageDataUri(ZipFile zip, String path) {
        try {
            final ZipEntry e = zip.getEntry(path);
            if (e == null || e.getSize() > 6L * 1024 * 1024) return null;
            final byte[] bytes = readStream(zip.getInputStream(e), 6L * 1024 * 1024);
            final String x = ext(path);
            final String mime = x.equals("png") ? "image/png" : x.equals("gif") ? "image/gif" : x.equals("svg") ? "image/svg+xml" : x.equals("webp") ? "image/webp" : "image/jpeg";
            if (x.equals("emf") || x.equals("wmf")) return null;
            return "data:" + mime + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (Throwable e) {
            return null;
        }
    }

    private static String attr(XmlPullParser xp, String name) {
        for (int i = 0; i < xp.getAttributeCount(); i++) {
            if (name.equals(xp.getAttributeName(i))) return xp.getAttributeValue(i);
        }
        return null;
    }

    private static Page docx(File f, Page p, String css) throws Exception {
        final StringBuilder b = new StringBuilder("<article class=\"doc\">");
        final StringBuilder plain = new StringBuilder();
        try (ZipFile zip = new ZipFile(f)) {
            final HashMap<String, String> rel = rels(zip, "word/_rels/document.xml.rels");
            final XmlPullParser xp = parser(zip, "word/document.xml");
            if (xp != null) {
                String pTag = "p";
                boolean bold = false, italic = false, underline = false, strike = false, inRun = false, list = false;
                final StringBuilder para = new StringBuilder();
                final StringBuilder run = new StringBuilder();
                int tableDepth = 0;
                for (int ev = xp.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = xp.next()) {
                    final String n = xp.getName();
                    if (ev == XmlPullParser.START_TAG) {
                        switch (n) {
                            case "w:p": pTag = "p"; list = false; para.setLength(0); break;
                            case "w:pStyle": {
                                final String v = attr(xp, "w:val");
                                if (v != null) {
                                    final String lv = v.toLowerCase(Locale.ROOT);
                                    if (lv.equals("title") || lv.contains("heading1") || lv.equals("1") || lv.contains("заголовок1")) pTag = "h1";
                                    else if (lv.contains("heading2") || lv.equals("2") || lv.contains("заголовок2") || lv.equals("subtitle")) pTag = "h2";
                                    else if (lv.contains("heading3") || lv.contains("заголовок3")) pTag = "h3";
                                    else if (lv.contains("heading")) pTag = "h4";
                                    else if (lv.contains("quote")) pTag = "blockquote";
                                }
                                break;
                            }
                            case "w:numPr": list = true; break;
                            case "w:r": inRun = true; bold = italic = underline = strike = false; run.setLength(0); break;
                            case "w:b": if (inRun) bold = !"0".equals(attr(xp, "w:val")) && !"false".equals(attr(xp, "w:val")); break;
                            case "w:i": if (inRun) italic = !"0".equals(attr(xp, "w:val")) && !"false".equals(attr(xp, "w:val")); break;
                            case "w:u": if (inRun) underline = !"none".equals(attr(xp, "w:val")); break;
                            case "w:strike": if (inRun) strike = !"0".equals(attr(xp, "w:val")); break;
                            case "w:t": run.append(esc(xp.nextText())); break;
                            case "w:tab": if (inRun) run.append("&emsp;"); break;
                            case "w:br": if (inRun) run.append("<br>"); break;
                            case "w:tbl": tableDepth++; b.append("<div class=\"tw\"><table>"); break;
                            case "w:tr": b.append("<tr>"); break;
                            case "w:tc": b.append("<td>"); break;
                            case "a:blip": {
                                final String id = attr(xp, "r:embed");
                                final String target = id != null ? rel.get(id) : null;
                                if (target != null) {
                                    final String uri = imageDataUri(zip, target.startsWith("/") ? target.substring(1) : "word/" + target);
                                    if (uri != null) para.append("<img src=\"").append(uri).append("\" alt=\"\">");
                                }
                                break;
                            }
                        }
                    } else if (ev == XmlPullParser.END_TAG) {
                        switch (n) {
                            case "w:r": {
                                String s = run.toString();
                                if (!s.isEmpty()) {
                                    if (bold) s = "<b>" + s + "</b>";
                                    if (italic) s = "<i>" + s + "</i>";
                                    if (underline) s = "<u>" + s + "</u>";
                                    if (strike) s = "<s>" + s + "</s>";
                                    para.append(s);
                                }
                                inRun = false;
                                break;
                            }
                            case "w:p": {
                                final String html = para.toString();
                                final String tag = tableDepth > 0 && pTag.equals("p") ? "div" : pTag;
                                if (list) b.append("<ul style=\"margin:0 0 4px\"><li>").append(html).append("</li></ul>");
                                else if (html.isEmpty()) b.append(tableDepth > 0 ? "" : "<p></p>");
                                else b.append('<').append(tag).append('>').append(html).append("</").append(tag).append('>');
                                plain.append(html.replaceAll("<[^>]+>", "")).append('\n');
                                break;
                            }
                            case "w:tc": b.append("</td>"); break;
                            case "w:tr": b.append("</tr>"); break;
                            case "w:tbl": tableDepth--; b.append("</table></div>"); break;
                        }
                    }
                }
            }
        }
        b.append("</article>");
        p.plainText = unescape(plain.toString());
        p.html = frame(css + ".doc p:empty{height:6px;margin:0}", b.toString(), null);
        return p;
    }

    private static String unescape(String s) {
        return s.replace("&lt;", "<").replace("&gt;", ">").replace("&emsp;", "\t").replace("&amp;", "&");
    }

    private static int colIndex(String ref) {
        int c = 0;
        for (int i = 0; i < ref.length(); i++) {
            final char ch = ref.charAt(i);
            if (ch >= 'A' && ch <= 'Z') c = c * 26 + (ch - 'A' + 1);
            else break;
        }
        return c - 1;
    }

    private static String colName(int i) {
        final StringBuilder b = new StringBuilder();
        i++;
        while (i > 0) {
            final int r = (i - 1) % 26;
            b.insert(0, (char) ('A' + r));
            i = (i - 1) / 26;
        }
        return b.toString();
    }

    private static Page xlsx(File f, Page p, String css) throws Exception {
        final StringBuilder b = new StringBuilder();
        final StringBuilder plain = new StringBuilder();
        try (ZipFile zip = new ZipFile(f)) {
            // shared strings
            final ArrayList<String> shared = new ArrayList<>();
            XmlPullParser xp = parser(zip, "xl/sharedStrings.xml");
            if (xp != null) {
                StringBuilder cur = null;
                for (int ev = xp.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = xp.next()) {
                    if (ev == XmlPullParser.START_TAG && "si".equals(xp.getName())) cur = new StringBuilder();
                    else if (ev == XmlPullParser.START_TAG && "t".equals(xp.getName()) && cur != null) cur.append(xp.nextText());
                    else if (ev == XmlPullParser.END_TAG && "si".equals(xp.getName()) && cur != null) {
                        shared.add(cur.toString());
                        cur = null;
                    }
                }
            }
            // sheets
            final HashMap<String, String> rel = rels(zip, "xl/_rels/workbook.xml.rels");
            final ArrayList<String[]> sheets = new ArrayList<>();
            xp = parser(zip, "xl/workbook.xml");
            if (xp != null) {
                for (int ev = xp.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = xp.next()) {
                    if (ev == XmlPullParser.START_TAG && "sheet".equals(xp.getName())) {
                        final String target = rel.get(attr(xp, "r:id"));
                        if (target != null) sheets.add(new String[]{attr(xp, "name"), target.startsWith("/") ? target.substring(1) : "xl/" + target});
                    }
                }
            }
            if (sheets.size() > 1) {
                b.append("<div class=\"tabs\">");
                for (int i = 0; i < sheets.size(); i++) {
                    b.append("<button class=\"").append(i == 0 ? "on" : "").append("\" onclick=\"sh(").append(i).append(",this)\">").append(esc(sheets.get(i)[0])).append("</button>");
                }
                b.append("</div>");
            }
            for (int s = 0; s < sheets.size(); s++) {
                xp = parser(zip, sheets.get(s)[1]);
                b.append("<div class=\"sheet\" id=\"s").append(s).append("\"").append(s == 0 ? "" : " style=\"display:none\"").append(">");
                if (xp == null) {
                    b.append("</div>");
                    continue;
                }
                final TreeMap<Integer, TreeMap<Integer, String>> grid = new TreeMap<>();
                int maxCol = 0;
                int row = 0;
                String ref = null, type = null;
                StringBuilder val = null;
                for (int ev = xp.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = xp.next()) {
                    if (ev == XmlPullParser.START_TAG) {
                        final String n = xp.getName();
                        if ("row".equals(n)) {
                            final String r = attr(xp, "r");
                            row = r != null ? Integer.parseInt(r) : row + 1;
                            if (row > 3000) break;
                        } else if ("c".equals(n)) {
                            ref = attr(xp, "r");
                            type = attr(xp, "t");
                            val = new StringBuilder();
                        } else if (("v".equals(n) || "t".equals(n)) && val != null) {
                            val.append(xp.nextText());
                        }
                    } else if (ev == XmlPullParser.END_TAG && "c".equals(xp.getName()) && val != null) {
                        String v = val.toString();
                        if ("s".equals(type)) {
                            try {
                                v = shared.get(Integer.parseInt(v.trim()));
                            } catch (Throwable ignore) {
                            }
                        } else if ("b".equals(type)) {
                            v = "1".equals(v) ? "TRUE" : "FALSE";
                        } else if (v.matches("-?\\d+\\.\\d{6,}")) {
                            try {
                                v = String.valueOf((double) Math.round(Double.parseDouble(v) * 1e6) / 1e6);
                            } catch (Throwable ignore) {
                            }
                        }
                        final int col = ref != null ? colIndex(ref) : 0;
                        if (col >= 0 && col < 80 && !v.isEmpty()) {
                            TreeMap<Integer, String> r = grid.get(row);
                            if (r == null) grid.put(row, r = new TreeMap<>());
                            r.put(col, v);
                            maxCol = Math.max(maxCol, col);
                        }
                        val = null;
                    }
                }
                b.append("<div class=\"tw\" style=\"margin:8px 12px\"><table><tr><th></th>");
                for (int c = 0; c <= maxCol; c++) b.append("<th style=\"text-align:center\">").append(colName(c)).append("</th>");
                b.append("</tr>");
                for (java.util.Map.Entry<Integer, TreeMap<Integer, String>> e : grid.entrySet()) {
                    b.append("<tr><th style=\"color:var(--sec);font-weight:400\">").append(e.getKey()).append("</th>");
                    for (int c = 0; c <= maxCol; c++) {
                        final String v = e.getValue().get(c);
                        final boolean num = v != null && v.matches("-?[\\d.,]+");
                        b.append(num ? "<td style=\"text-align:right\">" : "<td>").append(v == null ? "" : esc(v)).append("</td>");
                        if (v != null) plain.append(v);
                        if (c < maxCol) plain.append('\t');
                    }
                    plain.append('\n');
                    b.append("</tr>");
                }
                b.append("</table></div></div>");
            }
        }
        p.plainText = plain.toString();
        p.html = frame(css, b.toString(), "<script>function sh(i,btn){document.querySelectorAll('.sheet').forEach(function(s,k){s.style.display=k===i?'':'none'});"
            + "document.querySelectorAll('.tabs button').forEach(function(x){x.classList.toggle('on',x===btn)})}</script>");
        p.javascript = true;
        return p;
    }

    private static Page pptx(File f, Page p, String css) throws Exception {
        final StringBuilder b = new StringBuilder("<div style=\"padding-top:10px\">");
        final StringBuilder plain = new StringBuilder();
        try (ZipFile zip = new ZipFile(f)) {
            final TreeMap<Integer, String> slides = new TreeMap<>();
            final Enumeration<? extends ZipEntry> en = zip.entries();
            final Pattern sp = Pattern.compile("ppt/slides/slide(\\d+)\\.xml");
            while (en.hasMoreElements()) {
                final Matcher m = sp.matcher(en.nextElement().getName());
                if (m.matches()) slides.put(Integer.parseInt(m.group(1)), m.group());
            }
            for (java.util.Map.Entry<Integer, String> s : slides.entrySet()) {
                final XmlPullParser xp = parser(zip, s.getValue());
                if (xp == null) continue;
                final HashMap<String, String> rel = rels(zip, "ppt/slides/_rels/slide" + s.getKey() + ".xml.rels");
                final ArrayList<String> paras = new ArrayList<>();
                String title = null;
                boolean titleShape = false;
                String image = null;
                StringBuilder para = null;
                for (int ev = xp.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = xp.next()) {
                    final String n = xp.getName();
                    if (ev == XmlPullParser.START_TAG) {
                        if ("p:sp".equals(n)) titleShape = false;
                        else if ("p:ph".equals(n)) {
                            final String type = attr(xp, "type");
                            titleShape = "title".equals(type) || "ctrTitle".equals(type);
                        } else if ("a:p".equals(n)) para = new StringBuilder();
                        else if ("a:t".equals(n) && para != null) para.append(xp.nextText());
                        else if ("a:blip".equals(n) && image == null) {
                            final String target = rel.get(attr(xp, "r:embed"));
                            if (target != null) image = imageDataUri(zip, target.startsWith("../") ? "ppt/" + target.substring(3) : "ppt/slides/" + target);
                        }
                    } else if (ev == XmlPullParser.END_TAG && "a:p".equals(n) && para != null) {
                        final String text = para.toString().trim();
                        if (!text.isEmpty()) {
                            if (titleShape && title == null) title = text;
                            else paras.add(text);
                        }
                        para = null;
                    }
                }
                b.append("<div class=\"slide\"><div class=\"n\">").append(esc(t("Слайд ", "Slide "))).append(s.getKey()).append("</div>");
                if (title != null) b.append("<h2>").append(esc(title)).append("</h2>");
                for (int i = 0; i < Math.min(14, paras.size()); i++) b.append("<p>").append(esc(paras.get(i))).append("</p>");
                if (image != null && paras.size() < 6) b.append("<img src=\"").append(image).append("\" style=\"max-height:40%;max-width:60%;object-fit:contain;margin-top:8px;border-radius:8px\" alt=\"\">");
                b.append("</div>");
                plain.append(t("Слайд ", "Slide ")).append(s.getKey()).append('\n');
                if (title != null) plain.append(title).append('\n');
                for (String x : paras) plain.append(x).append('\n');
                plain.append('\n');
            }
        }
        b.append("</div>");
        p.plainText = plain.toString();
        p.html = frame(css + "body{background:var(--grouped)}.slide{aspect-ratio:auto;min-height:calc((100vw - 32px) * 9 / 16)}", b.toString(), null);
        return p;
    }

    private static Page odf(File f, Page p, String css) throws Exception {
        final StringBuilder b = new StringBuilder("<article class=\"doc\">");
        final StringBuilder plain = new StringBuilder();
        try (ZipFile zip = new ZipFile(f)) {
            final XmlPullParser xp = parser(zip, "content.xml");
            if (xp != null) {
                for (int ev = xp.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = xp.next()) {
                    final String n = xp.getName();
                    if (ev == XmlPullParser.START_TAG) {
                        switch (n) {
                            case "text:h": {
                                String lvl = attr(xp, "text:outline-level");
                                if (lvl == null) lvl = "2";
                                final String digits = lvl.replaceAll("\\D", "");
                                b.append("<h").append(Math.min(6, Math.max(1, digits.isEmpty() ? 2 : Integer.parseInt(digits)))).append('>');
                                break;
                            }
                            case "text:p": b.append("<p>"); break;
                            case "text:list": b.append("<ul>"); break;
                            case "text:list-item": b.append("<li>"); break;
                            case "table:table": b.append("<div class=\"tw\"><table>"); break;
                            case "table:table-row": b.append("<tr>"); break;
                            case "table:table-cell": b.append("<td>"); break;
                            case "text:s": b.append(' '); break;
                            case "text:tab": b.append("&emsp;"); break;
                            case "text:line-break": b.append("<br>"); break;
                            case "draw:page": b.append("<div class=\"slide\">"); break;
                        }
                    } else if (ev == XmlPullParser.TEXT) {
                        final String text = xp.getText();
                        if (text != null && !text.trim().isEmpty() || text != null && text.equals(" ")) {
                            b.append(esc(text));
                            plain.append(text);
                        }
                    } else if (ev == XmlPullParser.END_TAG) {
                        switch (n) {
                            case "text:h": b.append("</h2>"); plain.append('\n'); break;
                            case "text:p": b.append("</p>"); plain.append('\n'); break;
                            case "text:list": b.append("</ul>"); break;
                            case "text:list-item": b.append("</li>"); break;
                            case "table:table": b.append("</table></div>"); break;
                            case "table:table-row": b.append("</tr>"); plain.append('\n'); break;
                            case "table:table-cell": b.append("</td>"); plain.append('\t'); break;
                            case "draw:page": b.append("</div>"); break;
                        }
                    }
                }
            }
        }
        b.append("</article>");
        String html = b.toString().replaceAll("<h(\\d)>(.*?)</h2>", "<h$1>$2</h$1>");
        p.plainText = plain.toString();
        p.html = frame(css, html, null);
        return p;
    }

    private static Page epub(File f, Page p, String css) throws Exception {
        final StringBuilder b = new StringBuilder("<article class=\"doc\" style=\"font-family:'New York',Georgia,serif;font-size:18px;line-height:1.6\">");
        final StringBuilder plain = new StringBuilder();
        try (ZipFile zip = new ZipFile(f)) {
            // container → OPF
            String opf = null;
            XmlPullParser xp = parser(zip, "META-INF/container.xml");
            if (xp != null) {
                for (int ev = xp.getEventType(); ev != XmlPullParser.END_DOCUMENT && opf == null; ev = xp.next()) {
                    if (ev == XmlPullParser.START_TAG && "rootfile".equals(xp.getName())) opf = attr(xp, "full-path");
                }
            }
            if (opf != null) {
                final String base = opf.contains("/") ? opf.substring(0, opf.lastIndexOf('/') + 1) : "";
                final HashMap<String, String> manifest = new HashMap<>();
                final ArrayList<String> spine = new ArrayList<>();
                xp = parser(zip, opf);
                String title = null;
                for (int ev = xp.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = xp.next()) {
                    if (ev == XmlPullParser.START_TAG) {
                        final String n = xp.getName();
                        if ("item".equals(n)) manifest.put(attr(xp, "id"), attr(xp, "href"));
                        else if ("itemref".equals(n)) spine.add(attr(xp, "idref"));
                        else if (("dc:title".equals(n) || "title".equals(n)) && title == null) title = xp.nextText();
                    }
                }
                if (title != null) b.append("<h1 style=\"text-align:center\">").append(esc(title)).append("</h1>");
                final Pattern body = Pattern.compile("<body[^>]*>(.*)</body>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
                int count = 0;
                for (String id : spine) {
                    final String href = manifest.get(id);
                    if (href == null) continue;
                    final ZipEntry e = zip.getEntry(base + java.net.URLDecoder.decode(href, "UTF-8"));
                    if (e == null) continue;
                    String x = decode(readStream(zip.getInputStream(e), 8L * 1024 * 1024));
                    final Matcher m = body.matcher(x);
                    if (m.find()) x = m.group(1);
                    x = x.replaceAll("(?is)<script.*?</script>", "").replaceAll("(?is)<style.*?</style>", "")
                        .replaceAll("(?is)<(img|image|svg)[^>]*>", "").replaceAll("(?is)</svg>", "").replaceAll("(?i)\\son\\w+=\"[^\"]*\"", "")
                        .replaceAll("(?i)\\s(class|style|id)=\"[^\"]*\"", "").replaceAll("(?i)href=\"[^\"#][^\"]*\"", "href=\"#\"");
                    b.append("<section>").append(x).append("</section><hr>");
                    plain.append(x.replaceAll("<[^>]+>", "")).append('\n');
                    if (++count > 400) break;
                }
            }
        }
        b.append("</article>");
        p.plainText = unescape(plain.toString());
        p.html = frame(css, b.toString(), null);
        return p;
    }

    private static String decodeRtfBytes(byte[] b) {
        return new String(b, StandardCharsets.ISO_8859_1);
    }

    /** Minimal RTF → text: groups with \* destinations dropped, \par / \line breaks, \'hh (cp1251) and \\uN characters. */
    static String rtfToText(String rtf) {
        final StringBuilder out = new StringBuilder();
        final ByteArrayOutputStream pending = new ByteArrayOutputStream();
        final Charset cp = Charset.forName("windows-1251");
        int depth = 0;
        int skipDepth = -1;
        int ucSkip = 1;
        int toSkip = 0;
        final int n = rtf.length();
        for (int i = 0; i < n; i++) {
            final char c = rtf.charAt(i);
            if (c != '\\' || i + 1 >= n || rtf.charAt(i + 1) != '\'') {
                if (pending.size() > 0) {
                    out.append(new String(pending.toByteArray(), cp));
                    pending.reset();
                }
            }
            if (c == '{') {
                depth++;
                if (i + 2 < n && rtf.charAt(i + 1) == '\\' && rtf.charAt(i + 2) == '*' && skipDepth < 0) skipDepth = depth;
                continue;
            }
            if (c == '}') {
                if (skipDepth == depth) skipDepth = -1;
                depth--;
                continue;
            }
            if (c == '\\' && i + 1 < n) {
                final char d = rtf.charAt(i + 1);
                if (d == '\\' || d == '{' || d == '}') {
                    if (skipDepth < 0) out.append(d);
                    i++;
                    continue;
                }
                if (d == '\'' && i + 3 < n) {
                    if (toSkip > 0) {
                        toSkip--;
                    } else if (skipDepth < 0) {
                        try {
                            pending.write(Integer.parseInt(rtf.substring(i + 2, i + 4), 16));
                        } catch (Exception ignore) {
                        }
                    }
                    i += 3;
                    continue;
                }
                int j = i + 1;
                while (j < n && Character.isLetter(rtf.charAt(j))) j++;
                final String word = rtf.substring(i + 1, j);
                int k = j;
                if (k < n && (rtf.charAt(k) == '-' || Character.isDigit(rtf.charAt(k)))) {
                    k++;
                    while (k < n && Character.isDigit(rtf.charAt(k))) k++;
                }
                final String num = rtf.substring(j, k);
                if (k < n && rtf.charAt(k) == ' ') k++;
                i = k - 1;
                if (word.isEmpty()) continue;
                switch (word) {
                    case "fonttbl": case "colortbl": case "stylesheet": case "info": case "pict": case "header": case "footer": case "listtable": case "listoverridetable":
                        if (skipDepth < 0) skipDepth = depth;
                        break;
                    case "par": case "line": case "row": case "sect": if (skipDepth < 0) out.append('\n'); break;
                    case "tab": case "cell": if (skipDepth < 0) out.append('\t'); break;
                    case "uc": try { ucSkip = Integer.parseInt(num); } catch (Exception ignore) { } break;
                    case "u":
                        if (skipDepth < 0) {
                            try {
                                int v = Integer.parseInt(num);
                                if (v < 0) v += 65536;
                                out.append((char) v);
                            } catch (Exception ignore) {
                            }
                        }
                        toSkip = ucSkip;
                        break;
                    case "emdash": if (skipDepth < 0) out.append('—'); break;
                    case "endash": if (skipDepth < 0) out.append('–'); break;
                    case "bullet": if (skipDepth < 0) out.append('•'); break;
                    case "lquote": if (skipDepth < 0) out.append('‘'); break;
                    case "rquote": if (skipDepth < 0) out.append('’'); break;
                    case "ldblquote": if (skipDepth < 0) out.append('“'); break;
                    case "rdblquote": if (skipDepth < 0) out.append('”'); break;
                }
                continue;
            }
            if (c == '\r' || c == '\n') continue;
            if (toSkip > 0) {
                toSkip--;
                continue;
            }
            if (skipDepth < 0) out.append(c);
        }
        if (pending.size() > 0) out.append(new String(pending.toByteArray(), cp));
        return out.toString().replaceAll("\n{3,}", "\n\n").trim();
    }

    private static final class FontMeta {
        String formatLabel;
        String mime;
        String cssFormat;
        String family;
        String style;
        String version;
        int glyphCount = -1;
        int unitsPerEm = -1;
    }

    private static int u16(byte[] b, int off) {
        return ((b[off] & 0xFF) << 8) | (b[off + 1] & 0xFF);
    }

    private static int i32(byte[] b, int off) {
        return ((b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16) | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF);
    }

    private static FontMeta readFontMeta(File f, String name) {
        final FontMeta m = new FontMeta();
        final byte[] hdr = peekHeader(f, 16);
        final String e = ext(name);
        if (startsWith(hdr, 'w', 'O', 'F', '2')) {
            m.formatLabel = "WOFF2";
            m.mime = "font/woff2";
            m.cssFormat = "woff2";
            return m;
        } else if (startsWith(hdr, 'w', 'O', 'F', 'F')) {
            m.formatLabel = "WOFF";
            m.mime = "font/woff";
            m.cssFormat = "woff";
            return m;
        } else if (startsWith(hdr, 'O', 'T', 'T', 'O')) {
            m.formatLabel = "OpenType (CFF)";
            m.mime = "font/otf";
            m.cssFormat = "opentype";
        } else if (startsWith(hdr, 't', 't', 'c', 'f')) {
            m.formatLabel = "TrueType Collection";
            m.mime = "font/collection";
            m.cssFormat = null;
        } else if (startsWith(hdr, 0x00, 0x01, 0x00, 0x00) || startsWith(hdr, 't', 'r', 'u', 'e')) {
            m.formatLabel = "TrueType (SFNT)";
            m.mime = "font/ttf";
            m.cssFormat = "truetype";
        } else if ("otf".equals(e)) {
            m.formatLabel = "OpenType";
            m.mime = "font/otf";
            m.cssFormat = "opentype";
        } else if ("woff".equals(e)) {
            m.formatLabel = "WOFF";
            m.mime = "font/woff";
            m.cssFormat = "woff";
            return m;
        } else if ("woff2".equals(e)) {
            m.formatLabel = "WOFF2";
            m.mime = "font/woff2";
            m.cssFormat = "woff2";
            return m;
        } else if ("ttc".equals(e) || "otc".equals(e)) {
            m.formatLabel = "Font Collection";
            m.mime = "font/collection";
            m.cssFormat = null;
        } else {
            m.formatLabel = "TrueType";
            m.mime = "font/ttf";
            m.cssFormat = "truetype";
        }
        // Parse SFNT directory (name, head, maxp) from a bounded prefix via RandomAccessFile
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(f, "r")) {
            final long fLen = raf.length();
            if (fLen < 16) return m;
            long tableDirOff = 0;
            if (startsWith(hdr, 't', 't', 'c', 'f')) {
                if (fLen < 16) return m;
                raf.seek(8);
                final int numFonts = raf.readInt();
                if (numFonts <= 0 || numFonts > 256) return m;
                tableDirOff = raf.readInt() & 0xFFFFFFFFL;
            }
            if (tableDirOff + 12 > fLen) return m;
            raf.seek(tableDirOff);
            final byte[] dirHead = new byte[12];
            raf.readFully(dirHead);
            final int numTables = u16(dirHead, 4);
            if (numTables <= 0 || numTables > 128 || tableDirOff + 12 + numTables * 16L > fLen) return m;
            final byte[] entries = new byte[numTables * 16];
            raf.readFully(entries);
            long nameOff = -1, nameLen = 0, headOff = -1, maxpOff = -1;
            for (int i = 0; i < numTables; i++) {
                final int p = i * 16;
                final int tag = i32(entries, p);
                final long off = i32(entries, p + 8) & 0xFFFFFFFFL;
                final long len = i32(entries, p + 12) & 0xFFFFFFFFL;
                if (tag == 0x6E616D65) { nameOff = off; nameLen = len; }       // 'name'
                else if (tag == 0x68656164 && len >= 20) headOff = off;         // 'head'
                else if (tag == 0x6D617870 && len >= 6) maxpOff = off;          // 'maxp'
            }
            if (headOff >= 0 && headOff + 20 <= fLen) {
                raf.seek(headOff + 18);
                m.unitsPerEm = raf.readUnsignedShort();
            }
            if (maxpOff >= 0 && maxpOff + 6 <= fLen) {
                raf.seek(maxpOff + 4);
                m.glyphCount = raf.readUnsignedShort();
            }
            if (nameOff >= 0 && nameLen >= 6 && nameLen <= 512 * 1024 && nameOff + nameLen <= fLen) {
                final byte[] nt = new byte[(int) nameLen];
                raf.seek(nameOff);
                raf.readFully(nt);
                final int count = u16(nt, 2);
                final int strOff = u16(nt, 4);
                int famScore = -1, subScore = -1, verScore = -1;
                for (int i = 0; i < count && 6 + (i + 1) * 12 <= nt.length; i++) {
                    final int r = 6 + i * 12;
                    final int pid = u16(nt, r);
                    final int eid = u16(nt, r + 2);
                    final int lid = u16(nt, r + 4);
                    final int nid = u16(nt, r + 6);
                    final int slen = u16(nt, r + 8);
                    final int soff = strOff + u16(nt, r + 10);
                    if (slen <= 0 || soff < 0 || soff + slen > nt.length) continue;
                    final boolean isUnicode = (pid == 3 && (eid == 1 || eid == 10)) || pid == 0;
                    final boolean isMac = pid == 1 && eid == 0;
                    if (!isUnicode && !isMac) continue;
                    int score = isUnicode ? 2 : 1;
                    if (pid == 3 && lid == 0x0409) score += 2; // en-US preferred
                    if (nid == 16) score += 10; // Typographic Family overrides ID 1
                    if (nid == 17) score += 10; // Typographic Subfamily overrides ID 2
                    final String val = new String(nt, soff, slen, isUnicode ? StandardCharsets.UTF_16BE : StandardCharsets.ISO_8859_1).trim();
                    if (val.isEmpty()) continue;
                    if ((nid == 1 || nid == 16) && score > famScore) { famScore = score; m.family = val; }
                    else if ((nid == 2 || nid == 17) && score > subScore) { subScore = score; m.style = val; }
                    else if (nid == 5 && score > verScore) { verScore = score; m.version = val; }
                }
            }
        } catch (Throwable ignore) {
        }
        return m;
    }

    /** Lazy native FreeType/HarfBuzz fallback PNG when WebView rejects a font (e.g. .ttc collections). */
    public static byte[] renderNativeFontFallbackPng(File f, boolean dark) {
        try {
            final Typeface tf = Typeface.createFromFile(f);
            if (tf == null) return null;
            final int w = 1080;
            final int pad = 54;
            final TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
            p.setTypeface(tf);
            p.setLetterSpacing(0f);
            p.setColor(dark ? 0xFFFFFFFF : 0xFF000000);

            final TextPaint lb = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            lb.setColor(dark ? 0x99EBEBF5 : 0x993C3C43);
            lb.setTextSize(30f);

            final String pangram = IosgramConfig.isRussian()
                ? "Съешь же ещё этих мягких французских булок, да выпей чаю."
                : "The quick brown fox jumps over the lazy dog.";
            final String[] blocks = {
                "ABCDEFGHIJKLMNOPQRSTUVWXYZ",
                "abcdefghijklmnopqrstuvwxyz",
                "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ",
                "абвгдеёжзийклмнопрстуфхцчшщъыьэюя",
                "0123456789  !?&@#%₽$€()[]{}"
            };
            final int[] sizes = {28, 36, 46, 62, 86, 118};

            final ArrayList<String> lines = new ArrayList<>();
            final ArrayList<Float> lineSizes = new ArrayList<>();
            final ArrayList<Boolean> isLabel = new ArrayList<>();
            lines.add("ABC · АБВ · 123"); lineSizes.add(30f); isLabel.add(true);
            for (String blk : blocks) {
                wrapLine(blk, p, 54f, w - pad * 2, lines, lineSizes, isLabel);
            }
            for (int sz : sizes) {
                lines.add((sz / 2) + " pt"); lineSizes.add(30f); isLabel.add(true);
                wrapLine(pangram, p, sz, w - pad * 2, lines, lineSizes, isLabel);
            }
            int h = pad;
            for (int i = 0; i < lines.size(); i++) {
                final float sz = lineSizes.get(i);
                h += isLabel.get(i) ? (int) (sz * 1.9f) : (int) (sz * 1.38f);
            }
            h = Math.min(Math.max(h + pad, 400), 6000);
            final Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(bmp);
            c.drawColor(dark ? Color.BLACK : Color.WHITE);
            float y = pad;
            for (int i = 0; i < lines.size() && y < h; i++) {
                final float sz = lineSizes.get(i);
                if (isLabel.get(i)) {
                    y += sz * 1.4f;
                    c.drawText(lines.get(i), pad, y, lb);
                    y += sz * 0.5f;
                } else {
                    p.setTextSize(sz);
                    p.setLetterSpacing(0f);
                    y += sz * 1.12f;
                    c.drawText(lines.get(i), pad, y, p);
                    y += sz * 0.26f;
                }
            }
            final ByteArrayOutputStream bos = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.PNG, 95, bos);
            bmp.recycle();
            return bos.toByteArray();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static void wrapLine(String text, TextPaint p, float size, int maxW,
                                 ArrayList<String> outLines, ArrayList<Float> outSizes, ArrayList<Boolean> outLabel) {
        p.setTextSize(size);
        p.setLetterSpacing(0f);
        int start = 0;
        final int n = text.length();
        while (start < n) {
            int count = p.breakText(text, start, n, true, maxW, null);
            if (count <= 0) count = 1;
            int end = start + count;
            if (end < n) {
                final int sp = text.lastIndexOf(' ', end);
                if (sp > start) end = sp;
            }
            outLines.add(text.substring(start, end).trim());
            outSizes.add(size);
            outLabel.add(false);
            start = end;
            while (start < n && text.charAt(start) == ' ') start++;
        }
    }

    private static boolean fontSupportsCyrillic(File f) {
        if (f == null || !f.exists() || android.os.Build.VERSION.SDK_INT < 23) {
            return true; // JS canvas check refines woff/woff2 & older APIs
        }
        final String lower = f.getName().toLowerCase(Locale.ROOT);
        if (lower.endsWith(".woff") || lower.endsWith(".woff2")) {
            return true; // Typeface cannot parse WOFF containers; JS canvas handles them accurately
        }
        try {
            final android.graphics.Typeface tf = android.graphics.Typeface.createFromFile(f);
            if (tf == null) return true;
            final android.graphics.Paint paint = new android.graphics.Paint();
            paint.setTypeface(tf);
            // Distinct Cyrillic glyphs absent from Latin/Greek: Ж, Д, Ф, я, щ
            final String[] probes = {"Ж", "Д", "Ф", "я", "щ"};
            int hit = 0;
            for (String g : probes) {
                if (paint.hasGlyph(g)) hit++;
            }
            return hit >= 3;
        } catch (Throwable ignore) {
            return true;
        }
    }

    private static Page font(File f, String name, Page p, String css) {
        final FontMeta meta = readFontMeta(f, name);
        final boolean hasCyr = fontSupportsCyrillic(f);
        p.assetFile = f;
        p.assetMime = meta.mime;
        p.fontFallback = true;
        final String fmtClause = meta.cssFormat != null ? " format('" + meta.cssFormat + "')" : "";
        final String head = "<style>"
            + "@font-face{font-family:'QLPreviewFont';src:url('" + ASSET_URL + "')" + fmtClause + ";font-display:block}"
            + ".hero .big.fbig{font-family:'QLPreviewFont',serif;font-weight:400;font-style:normal;font-synthesis:none;font-size:44px;align-items:center;padding:0}"
            + ".fx{font-family:'QLPreviewFont',serif;font-weight:400;font-style:normal;font-synthesis:none;padding:0 20px 28px;max-width:760px;margin:0 auto}"
            + ".fx p{margin:0 0 14px;overflow-wrap:anywhere;line-height:1.35}"
            + ".fx .lb{font:13px/1.3 -apple-system,system-ui,sans-serif;color:var(--sec);margin:20px 0 6px;display:flex;justify-content:space-between;align-items:center}"
            + ".fbox-wrap{position:relative}"
            + ".fbox{width:100%;min-height:76px;height:96px;padding:12px 14px 20px;border-radius:14px;border:.5px solid var(--sep);background:var(--card);color:var(--label);box-sizing:border-box;"
            + "font-family:'QLPreviewFont',serif;font-size:24px;line-height:1.3;font-weight:400;font-style:normal;font-synthesis:none;resize:vertical;outline:none}"
            + ".fbox-grip{position:absolute;left:0;right:0;bottom:0;height:20px;display:flex;align-items:center;justify-content:center;cursor:ns-resize;touch-action:none}"
            + ".fbox-grip::after{content:'';width:36px;height:4px;border-radius:2px;background:var(--sep)}"
            + ".fmeta{max-width:760px;margin:10px auto 4px;padding:0 16px}"
            + ".fmeta .mr{display:flex;justify-content:space-between;gap:12px;padding:9px 16px;font-size:14px;position:relative}"
            + ".fmeta .mr+.mr::before{content:'';position:absolute;top:0;left:16px;right:0;border-top:.5px solid var(--sep)}"
            + ".fmeta .mk{color:var(--sec);flex:none}.fmeta .mv{text-align:right;word-break:break-word}"
            + "#ffb{display:none;max-width:760px;margin:8px auto 24px;padding:0 8px}#ffb img{width:100%;height:auto;display:block;border-radius:12px}"
            + "#fst{text-align:center;font-size:12.5px;color:var(--sec);margin:6px 20px 4px}</style>";
        final String pangramRu = "Съешь же ещё этих мягких французских булок, да выпей чаю.";
        final String pangramEn = "The quick brown fox jumps over the lazy dog.";
        final boolean useCyr = IosgramConfig.isRussian() && hasCyr;
        final String displayTitle = meta.family != null && !meta.family.isEmpty()
            ? (meta.style != null && !meta.style.isEmpty() ? meta.family + " — " + meta.style : meta.family)
            : name;
        final StringBuilder b = new StringBuilder();
        b.append("<div class=\"hero\"><div class=\"big fbig\" id=\"fhero\">").append(useCyr ? "Аа" : "Aa").append("</div><h1>")
            .append(esc(displayTitle)).append("</h1><p>")
            .append(esc(meta.formatLabel)).append(" · ").append(esc(AndroidUtilities.formatFileSize(f.length())))
            .append(!hasCyr ? " · " + esc(t("только латиница", "Latin only")) : "")
            .append("</p></div><div id=\"fst\"></div>");
        if (meta.family != null || meta.glyphCount > 0 || meta.version != null) {
            b.append("<div class=\"fmeta\"><div class=\"list\" style=\"background:var(--code)\">");
            if (meta.family != null) metaRow(b, t("Семейство", "Family"), meta.family);
            if (meta.style != null) metaRow(b, t("Начертание", "Style"), meta.style);
            if (meta.glyphCount > 0) metaRow(b, t("Глифов", "Glyphs"), String.valueOf(meta.glyphCount));
            if (meta.unitsPerEm > 0) metaRow(b, "UPM", String.valueOf(meta.unitsPerEm));
            if (meta.version != null) metaRow(b, t("Версия", "Version"), meta.version);
            b.append("</div></div>");
        }
        b.append("<div class=\"fx\" id=\"fweb\">");
        b.append("<div class=\"lb\"><span>").append(esc(t("Свой текст", "Custom text")))
            .append("</span><span id=\"fboxSz\">24 pt</span></div>")
            .append("<div class=\"fbox-wrap\"><textarea class=\"fbox\" id=\"fbox\" rows=\"2\" spellcheck=\"false\" placeholder=\"")
            .append(escAttr(t("Введите текст для проверки шрифта…", "Type here to test the font…"))).append("\">")
            .append(esc(useCyr ? "Привет, мир! 0123456789" : "Hello, world! 0123456789"))
            .append("</textarea><div class=\"fbox-grip\" id=\"fboxGrip\" title=\"")
            .append(escAttr(t("Потяните для изменения размера шрифта", "Drag to resize font"))).append("\"></div></div>");
        b.append("<div class=\"lb\" id=\"falphaLb\">").append(hasCyr ? "ABC · АБВ · 123" : "ABC · 123")
            .append("</div><p id=\"falpha\" style=\"font-size:26px\">ABCDEFGHIJKLMNOPQRSTUVWXYZ<br>abcdefghijklmnopqrstuvwxyz<br>")
            .append(hasCyr ? "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ<br>абвгдеёжзийклмнопрстуфхцчшщъыьэюя<br>0123456789 !?&amp;@#%₽$€()[]{}</p>"
                           : "0123456789 !?&amp;@#%$€()[]{}</p>");
        final String primary = useCyr ? pangramRu : pangramEn;
        if (hasCyr) {
            final String secondary = useCyr ? pangramEn : pangramRu;
            b.append("<div class=\"lb\" id=\"fsecLb\">22 pt · ").append(useCyr ? "Latin" : "Кириллица")
                .append("</div><p id=\"fsec\" style=\"font-size:22px\">").append(esc(secondary)).append("</p>");
        }
        for (int size : new int[]{12, 16, 20, 28, 40, 56}) {
            b.append("<div class=\"lb\">").append(size).append(" pt</div><p class=\"fscale\" style=\"font-size:").append(size).append("px\">").append(esc(primary)).append("</p>");
        }
        b.append("</div><div id=\"ffb\"><img id=\"ffbImg\" alt=\"\"></div>");
        final String errMsg = esc(t("Не удалось декодировать этот файл шрифта.", "Could not decode this font file.")).replace("'", "\\'");
        final String fbMsg = esc(t("Отрисовано системным движком FreeType.", "Rendered via native FreeType engine.")).replace("'", "\\'");
        final String noCyrNote = esc(t("Шрифт без кириллицы — показана латиница.", "No Cyrillic glyphs — showing Latin.")).replace("'", "\\'");
        final String enEsc = esc(pangramEn).replace("'", "\\'");
        final String script = "<script>(function(){"
            + "var box=document.getElementById('fbox'),grip=document.getElementById('fboxGrip'),szLb=document.getElementById('fboxSz');"
            + "function syncFontSize(h){if(!box)return;var pt=Math.round(Math.max(14,Math.min(96,24*(h/96))));box.style.fontSize=pt+'px';if(szLb)szLb.textContent=pt+' pt';}"
            + "if(box&&window.ResizeObserver){var ro=new ResizeObserver(function(){syncFontSize(box.offsetHeight);});ro.observe(box);}"
            + "if(box&&grip){var sy=0,sh=96,drag=false;"
            + "grip.addEventListener('pointerdown',function(e){drag=true;sy=e.clientY;sh=box.offsetHeight;try{grip.setPointerCapture(e.pointerId);}catch(_){}e.preventDefault();});"
            + "grip.addEventListener('pointermove',function(e){if(!drag)return;var nh=Math.max(64,Math.min(420,sh+(e.clientY-sy)));box.style.height=nh+'px';syncFontSize(nh);e.preventDefault();});"
            + "grip.addEventListener('pointerup',function(){drag=false;});grip.addEventListener('pointercancel',function(){drag=false;});}"
            + "function switchToLatin(){"
            + "var h=document.getElementById('fhero');if(h)h.textContent='Aa';"
            + "if(box&&box.value==='Привет, мир! 0123456789')box.value='Hello, world! 0123456789';"
            + "var al=document.getElementById('falphaLb');if(al)al.textContent='ABC · 123';"
            + "var ap=document.getElementById('falpha');if(ap)ap.innerHTML='ABCDEFGHIJKLMNOPQRSTUVWXYZ<br>abcdefghijklmnopqrstuvwxyz<br>0123456789 !?&amp;@#%$€()[]{}';"
            + "var sl=document.getElementById('fsecLb'),sp=document.getElementById('fsec');if(sl)sl.style.display='none';if(sp)sp.style.display='none';"
            + "var sc=document.querySelectorAll('.fscale');for(var i=0;i<sc.length;i++)sc[i].textContent='" + enEsc + "';"
            + "var st=document.getElementById('fst');if(st&&!st.textContent)st.textContent='" + noCyrNote + "';}"
            + "function detectCyrCanvas(){try{var c=document.createElement('canvas');c.width=240;c.height=64;var g=c.getContext('2d');"
            + "function snap(fam){g.clearRect(0,0,240,64);g.fillStyle='#000';g.font='40px '+fam;g.fillText('ЖДФящ',4,48);return g.getImageData(0,0,240,64).data;}"
            + "var a=snap('\"QLPreviewFont\",monospace'),b=snap('monospace');var d=0;for(var i=3;i<a.length;i+=4){if(Math.abs(a[i]-b[i])>16)d++;}"
            + "var a2=snap('\"QLPreviewFont\",serif'),b2=snap('serif');var d2=0;for(var j=3;j<a2.length;j+=4){if(Math.abs(a2[j]-b2[j])>16)d2++;}"
            + "if(d<12&&d2<12)switchToLatin();}catch(_){}}"
            + "function fallback(){var st=document.getElementById('fst'),fw=document.getElementById('fweb'),fb=document.getElementById('ffb'),im=document.getElementById('ffbImg');"
            + "im.onload=function(){if(fw)fw.style.display='none';if(fb)fb.style.display='block';if(st)st.textContent='" + fbMsg + "'};"
            + "im.onerror=function(){if(st){st.style.color='#FF453A';st.textContent='" + errMsg + "'}};"
            + "im.src='" + FONT_FALLBACK_URL + "';}"
            + "if(!document.fonts||!document.fonts.load){fallback();return;}"
            + "document.fonts.load('28px \"QLPreviewFont\"').then(function(list){"
            + "var ok=false;for(var i=0;i<list.length;i++){if(list[i].status==='loaded')ok=true;}"
            + "if(!ok){fallback();}else{" + (hasCyr ? "detectCyrCanvas();" : "") + "}},fallback);})();</script>";
        p.html = frame(css, b.toString() + script, head);
        p.searchable = false;
        p.javascript = true;
        p.nativeBridge = false;
        return p;
    }
}
