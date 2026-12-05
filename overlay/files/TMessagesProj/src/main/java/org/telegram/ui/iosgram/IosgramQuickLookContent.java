package org.telegram.ui.iosgram;

import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.Base64;
import android.util.Xml;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Locale;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * F9 Quick Look: recognises a file and turns it into a page for the viewer's WebView (iOS look, light / dark).
 * Everything here runs on a background thread.
 */
public final class IosgramQuickLookContent {

    public static final int TYPE_UNKNOWN = 0, TYPE_MARKDOWN = 1, TYPE_TEXT = 2, TYPE_CODE = 3, TYPE_JSON = 4, TYPE_CSV = 5,
        TYPE_HTML = 6, TYPE_SVG = 7, TYPE_PDF = 8, TYPE_IMAGE = 9, TYPE_AUDIO = 10, TYPE_VIDEO = 11, TYPE_ZIP = 12, TYPE_APK = 13,
        TYPE_DOCX = 14, TYPE_XLSX = 15, TYPE_PPTX = 16, TYPE_ODF = 17, TYPE_EPUB = 18, TYPE_RTF = 19, TYPE_FONT = 20,
        TYPE_NOTEBOOK = 21, TYPE_HEIC = 22, TYPE_TSV = 23, TYPE_XML = 24, TYPE_BINARY = 25;

    // 32d C7-05: 5 MB text/code/log limit with 200-line CSS content-visibility virtualization
    private static final long TEXT_LIMIT = 5L * 1024 * 1024;
    private static final int CHUNK_LINES = 200;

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

    private static boolean in(String[] list, String e) {
        for (String s : list) if (s.equals(e)) return true;
        return false;
    }

    /** Type by extension, then by MIME type, then by sniffing the first bytes. */
    public static int detect(File f, String name, String mime) {
        final String e = ext(name != null ? name : f.getName());
        switch (e) {
            case "md": case "markdown": case "mdown": case "mkd": case "mdx": return TYPE_MARKDOWN;
            case "json": case "geojson": case "webmanifest": case "har": return TYPE_JSON;
            case "ipynb": return TYPE_NOTEBOOK;
            case "csv": return TYPE_CSV;
            case "tsv": case "tab": return TYPE_TSV;
            case "html": case "htm": case "xhtml": case "mht": return TYPE_HTML;
            case "svg": return TYPE_SVG;
            case "xml": case "plist": case "xsd": case "xsl": case "rss": case "atom": case "kml": case "gpx": case "fb2": return TYPE_XML;
            case "pdf": return TYPE_PDF;
            case "jpg": case "jpeg": case "png": case "gif": case "webp": case "bmp": case "ico": case "avif": return TYPE_IMAGE;
            case "heic": case "heif": return TYPE_HEIC;
            case "mp3": case "m4a": case "aac": case "ogg": case "oga": case "opus": case "wav": case "flac": case "amr": case "weba": return TYPE_AUDIO;
            case "mp4": case "m4v": case "webm": case "mkv": case "3gp": case "mov": return TYPE_VIDEO;
            case "zip": case "jar": case "aar": case "xapk": case "apks": case "cbz": case "whl": case "nupkg": case "crx": case "xpi": case "tgs-zip": return TYPE_ZIP;
            case "apk": return TYPE_APK;
            case "docx": case "docm": case "dotx": return TYPE_DOCX;
            case "xlsx": case "xlsm": case "xltx": return TYPE_XLSX;
            case "pptx": case "pptm": case "ppsx": return TYPE_PPTX;
            case "odt": case "ods": case "odp": case "ott": return TYPE_ODF;
            case "epub": return TYPE_EPUB;
            case "rtf": return TYPE_RTF;
            case "ttf": case "otf": case "woff": case "woff2": return TYPE_FONT;
            case "prof": case "profm": return TYPE_BINARY;
        }
        if (in(CODE_EXT, e)) return TYPE_CODE;
        if (in(TEXT_EXT, e)) return TYPE_TEXT;
        if (mime != null) {
            final String m = mime.toLowerCase(Locale.ROOT);
            if (m.equals("application/pdf")) return TYPE_PDF;
            if (m.startsWith("image/")) return m.contains("heic") || m.contains("heif") ? TYPE_HEIC : TYPE_IMAGE;
            if (m.startsWith("audio/")) return TYPE_AUDIO;
            if (m.startsWith("video/")) return TYPE_VIDEO;
            if (m.equals("text/markdown")) return TYPE_MARKDOWN;
            if (m.equals("text/html")) return TYPE_HTML;
            if (m.equals("text/csv")) return TYPE_CSV;
            if (m.contains("json")) return TYPE_JSON;
            if (m.contains("xml")) return TYPE_XML;
            if (m.startsWith("text/")) return TYPE_TEXT;
            if (m.equals("application/zip")) return TYPE_ZIP;
        }
        // sniff
        try (InputStream in = new FileInputStream(f)) {
            final byte[] b = new byte[4096];
            final int n = in.read(b);
            if (n <= 0) return TYPE_TEXT;
            if (n > 4 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F') return TYPE_PDF;
            if (n > 4 && b[0] == 'P' && b[1] == 'K' && b[2] == 3 && b[3] == 4) return TYPE_ZIP;
            if (n > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8) return TYPE_IMAGE;
            if (n > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return TYPE_IMAGE;
            if (n > 6 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F') return TYPE_IMAGE;
            if (n > 5 && b[0] == '{' && b[1] == '\\' && b[2] == 'r' && b[3] == 't' && b[4] == 'f') return TYPE_RTF;
            int zeros = 0;
            for (int i = 0; i < n; i++) if (b[i] == 0) zeros++;
            if (zeros == 0 || (n > 2 && ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE || (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF))) {
                final String s = new String(b, 0, n, StandardCharsets.UTF_8).trim();
                if (s.startsWith("<!DOCTYPE html") || s.startsWith("<html")) return TYPE_HTML;
                if (s.startsWith("<?xml") || s.startsWith("<")) return TYPE_XML;
                if (s.startsWith("{") || s.startsWith("[")) return TYPE_JSON;
                return TYPE_TEXT;
            }
        } catch (Throwable ignore) {
        }
        return TYPE_BINARY;
    }

    public static String typeName(int type, String name) {
        final String e = ext(name).toUpperCase(Locale.ROOT);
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
            case TYPE_ZIP: return "pack".equals(e) ? t("Пакет эмодзи", "Emoji pack") : t("Архив ", "Archive ") + e;
            case TYPE_FONT: return t("Шрифт ", "Font ") + e;
            case TYPE_NOTEBOOK: return "Jupyter Notebook";
            case TYPE_BINARY:
                if ("prof".equals(e)) return "Android ART baseline profile";
                if ("profm".equals(e)) return "Android ART profile metadata";
                if ("pack".equals(e)) return t("Пакет данных", "Packed data");
                return t("Бинарный файл", "Binary file") + (e.isEmpty() ? "" : " · " + e.toUpperCase(Locale.ROOT));
            default: return e.isEmpty() ? t("Файл", "File") : e;
        }
    }

    // ---- reading --------------------------------------------------------------------------------------------------

    public static class Page {
        public String html;          // page to show (loadDataWithBaseURL)
        public String url;           // or a URL to load directly (file://…)
        public String baseUrl;       // base for relative links / images
        public String plainText;     // for «Копировать текст» (text-like types)
        public boolean searchable = true;
        public boolean javascript;
        public boolean nativeBridge;
        public boolean zoom;
        public boolean truncated;
        public File pdf;             // PDF: rendered lazily through the bridge
        public int[][] pdfSizes;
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

    /** A bounded hex/ASCII preview for binary formats without a native renderer (e.g. ART profiles). */
    private static Page binaryPreview(File file, String name, Page page, String css) throws Exception {
        final int limit = 2048;
        final byte[] data = readBytes(file, limit);
        page.truncated = file.length() > data.length;
        final StringBuilder dump = new StringBuilder(data.length * 4);
        for (int offset = 0; offset < data.length; offset += 16) {
            dump.append(String.format(Locale.ROOT, "%08X  ", offset));
            final StringBuilder ascii = new StringBuilder(16);
            for (int col = 0; col < 16; col++) {
                final int index = offset + col;
                if (index < data.length) {
                    final int value = data[index] & 0xFF;
                    dump.append(String.format(Locale.ROOT, "%02X ", value));
                    ascii.append(value >= 32 && value < 127 ? (char) value : '.');
                } else {
                    dump.append("   ");
                }
            }
            dump.append(" |").append(ascii).append("|\n");
        }
        page.plainText = dump.toString();
        final String info = typeName(TYPE_BINARY, name) + " · " + AndroidUtilities.formatFileSize(file.length());
        final String note = page.truncated
            ? t("Показаны первые 2 КБ бинарных данных.", "Showing the first 2 KB of binary data.")
            : t("Бинарное содержимое файла.", "Binary file contents.");
        page.html = frame(css, "<article class=\"doc\"><h1>" + esc(name) + "</h1><p>" + esc(info) + "</p><p class=\"note\">"
            + esc(note) + "</p><pre class=\"src\">" + lines(esc(page.plainText)) + "</pre></article>", null);
        return page;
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
        p.baseUrl = fileUrl(f.getParentFile() != null ? f.getParentFile() : f) + "/";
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
                p.url = fileUrl(f);
                // User-supplied local documents are untrusted; render them without script execution or native bridges.
                p.javascript = false;
                p.zoom = true;
                return p;
            case TYPE_IMAGE:
            case TYPE_HEIC: {
                File img = f;
                if (type == TYPE_HEIC || "bmp".equals(ext(name))) {
                    final Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
                    if (b != null) {
                        img = new File(AndroidUtilities.getCacheDir(), "iosgram_ql_" + Math.abs(f.getAbsolutePath().hashCode()) + ".jpg");
                        try (java.io.FileOutputStream fos = new java.io.FileOutputStream(img)) {
                            b.compress(Bitmap.CompressFormat.JPEG, 92, fos);
                        }
                        b.recycle();
                    }
                }
                p.searchable = false;
                p.zoom = true;
                p.html = frame(css + "body{background:" + (dark ? "#000" : "#fff") + "}", "<div class=\"media\"><img src=\"" + escAttr(fileUrl(img)) + "\" alt=\"\"></div>", null);
                return p;
            }
            case TYPE_VIDEO:
                p.searchable = false;
                p.html = frame(css, "<div class=\"media\"><video src=\"" + escAttr(fileUrl(f)) + "\" controls playsinline autoplay></video></div>", null);
                return p;
            case TYPE_AUDIO:
                p.searchable = false;
                p.html = frame(css + "audio{width:100%;max-width:520px}", "<div class=\"hero\"><div class=\"big\" style=\"align-items:center;padding:0;font-size:44px\">♪</div><h1>"
                    + esc(name) + "</h1><p>" + esc(AndroidUtilities.formatFileSize(f.length())) + "</p></div><div class=\"media\" style=\"min-height:0\"><audio src=\""
                    + escAttr(fileUrl(f)) + "\" controls autoplay></audio></div>", null);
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
        return null;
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

    private static Page font(File f, String name, Page p, String css) {
        final String fmt = ext(name).equals("otf") ? "opentype" : ext(name).equals("woff") ? "woff" : ext(name).equals("woff2") ? "woff2" : "truetype";
        final String head = "<style>@font-face{font-family:QLFont;src:url('" + fileUrl(f) + "') format('" + fmt + "')}.fx{font-family:QLFont;padding:0 20px}"
            + ".fx p{margin:0 0 14px;overflow-wrap:anywhere}.fx .lb{font:13px -apple-system,system-ui,sans-serif;color:var(--sec);margin:18px 0 4px}</style>";
        final String pangramRu = "Съешь же ещё этих мягких французских булок, да выпей чаю.";
        final String pangramEn = "The quick brown fox jumps over the lazy dog.";
        final StringBuilder b = new StringBuilder("<div class=\"hero\"><div class=\"big\" style=\"font-family:QLFont;font-size:44px;align-items:center;padding:0\">Аа</div><h1>")
            .append(esc(name)).append("</h1><p>").append(esc(AndroidUtilities.formatFileSize(f.length()))).append("</p></div><div class=\"fx\">");
        b.append("<div class=\"lb\">ABC · АБВ · 123</div><p style=\"font-size:26px\">ABCDEFGHIJKLMNOPQRSTUVWXYZ<br>abcdefghijklmnopqrstuvwxyz<br>АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ<br>абвгдеёжзийклмнопрстуфхцчшщъыьэюя<br>0123456789 !?&amp;@#%₽$€()[]{}</p>");
        for (int size : new int[]{12, 16, 20, 28, 40, 56}) {
            b.append("<div class=\"lb\">").append(size).append(" pt</div><p style=\"font-size:").append(size).append("px\">").append(esc(IosgramConfig.isRussian() ? pangramRu : pangramEn)).append("</p>");
        }
        b.append("</div>");
        p.html = frame(css, b.toString(), head);
        p.searchable = false;
        return p;
    }
}
