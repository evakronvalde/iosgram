package org.telegram.ui.iosgram;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.util.Base64;
import android.util.Xml;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Array;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ios.IosFonts$$ExternalSyntheticApiModelOutline1;
import org.xmlpull.v1.XmlPullParser;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramQuickLookContent {
    private static final int CHUNK_LINES = 200;
    private static final String[] CODE_EXT = null;
    private static final String[] TEXT_EXT = null;
    private static final long TEXT_LIMIT = 5242880;
    public static final int TYPE_APK = 13;
    public static final int TYPE_AUDIO = 10;
    public static final int TYPE_CODE = 3;
    public static final int TYPE_CSV = 5;
    public static final int TYPE_DOCX = 14;
    public static final int TYPE_EPUB = 18;
    public static final int TYPE_FONT = 20;
    public static final int TYPE_HEIC = 22;
    public static final int TYPE_HTML = 6;
    public static final int TYPE_IMAGE = 9;
    public static final int TYPE_JSON = 4;
    public static final int TYPE_MARKDOWN = 1;
    public static final int TYPE_NOTEBOOK = 21;
    public static final int TYPE_ODF = 17;
    public static final int TYPE_PDF = 8;
    public static final int TYPE_PPTX = 16;
    public static final int TYPE_RTF = 19;
    public static final int TYPE_SVG = 7;
    public static final int TYPE_TEXT = 2;
    public static final int TYPE_TSV = 23;
    public static final int TYPE_UNKNOWN = 0;
    public static final int TYPE_VIDEO = 11;
    public static final int TYPE_XLSX = 15;
    public static final int TYPE_XML = 24;
    public static final int TYPE_ZIP = 12;
    private static final Pattern URL = null;

    public static class Page {
        public String baseUrl;
        public String html;
        public boolean javascript;
        public File pdf;
        public int[][] pdfSizes;
        public String plainText;
        public boolean searchable;
        public boolean truncated;
        public String url;
        public boolean zoom;

        public Page() {
            this.searchable = true;
        }
    }

    public IosgramQuickLookContent() {
    }

    public static String ext(String r3) {
        if (r3 != null) goto L5;
        return "";
    L5:
        int r1 = r3.lastIndexOf(46);
        if (r1 >= 0) goto L8;
    L11:
        return "";
    L8:
        if (r1 >= (r3.length() - 1)) goto L11;
        return r3.substring(r1 + 1).toLowerCase(Locale.ROOT);
    }

    static {
        CODE_EXT = new String[]{"java", "kt", "kts", "c", "h", "cpp", "hpp", "cc", "cs", "m", "mm", "swift", "py", "rb", "go", "rs", "js", "mjs", "cjs", "ts", "tsx", "jsx", "php", "pl", "lua", "sh", "bash", "zsh", "fish", "bat", "cmd", "ps1", "sql", "gradle", "groovy", "scala", "dart", "r", "vue", "svelte", "css", "scss", "sass", "less", "yaml", "yml", "toml", "ini", "cfg", "conf", "properties", "dockerfile", "makefile", "cmake", "asm", "s", "hs", "ex", "exs", "erl", "clj", "nim", "zig", "v", "sol", "proto", "graphql", "tex", "diff", "patch"};
        TEXT_EXT = new String[]{"txt", "text", "log", "nfo", "srt", "vtt", "ass", "sub", "lrc", "readme", "license", "env", "gitignore", "editorconfig", "vcf", "ics", "eml", "csr", "pem", "crt", "key", "asc", "me", "1st", "rst", "adoc", "org", "list", "m3u", "m3u8", "pls", "cue", "url"};
        URL = Pattern.compile("(https?://[^\\s<>&\"]+[^\\s<>&\".,:;)\\]!?])");
    }

    private static boolean in(String[] r4, String r5) {
        int r0 = r4.length;
        int r2 = 0;
    L3:
        if (r2 >= r0) goto L9;
        if (r4[r2].equals(r5) == true) goto L6;
        r2 = r2 + 1;
        goto L3
    L6:
        return true;
    L9:
        return false;
    }

    public static int detect(File r24, String r25, String r26) {
        if (r25 == null) goto L5;
        String r1 = r25;
    L6:
        String r2 = ext(r1);
        r2.hashCode();
        byte r23 = -1;
        switch(r2.hashCode()) {
            case -1367286732: goto L262;
            case -79074375: goto L259;
            case 3479: goto L256;
            case 52316: goto L253;
            case 96323: goto L250;
            case 96338: goto L247;
            case 96710: goto L244;
            case 96796: goto L241;
            case 97669: goto L238;
            case 98299: goto L235;
            case 98793: goto L232;
            case 98822: goto L229;
            case 101110: goto L226;
            case 102340: goto L223;
            case 102575: goto L220;
            case 103065: goto L217;
            case 103649: goto L214;
            case 104085: goto L211;
            case 104987: goto L208;
            case 105441: goto L205;
            case 106314: goto L202;
            case 106458: goto L199;
            case 106479: goto L196;
            case 107969: goto L193;
            case 108089: goto L190;
            case 108166: goto L187;
            case 108184: goto L184;
            case 108272: goto L181;
            case 108273: goto L178;
            case 108308: goto L175;
            case 109883: goto L172;
            case 109886: goto L169;
            case 109887: goto L166;
            case 109961: goto L163;
            case 109967: goto L160;
            case 110369: goto L157;
            case 110383: goto L154;
            case 110834: goto L151;
            case 111145: goto L148;
            case 113234: goto L145;
            case 113252: goto L142;
            case 114276: goto L139;
            case 114581: goto L136;
            case 115159: goto L133;
            case 115174: goto L130;
            case 117484: goto L127;
            case 117691: goto L124;
            case 118807: goto L121;
            case 118897: goto L118;
            case 118985: goto L115;
            case 118993: goto L112;
            case 120609: goto L109;
            case 3000791: goto L106;
            case 3004753: goto L103;
            case 3006482: goto L100;
            case 3088949: goto L97;
            case 3088960: goto L94;
            case 3089487: goto L91;
            case 3120248: goto L88;
            case 3145576: goto L85;
            case 3198679: goto L82;
            case 3198682: goto L79;
            case 3213227: goto L76;
            case 3268712: goto L73;
            case 3271912: goto L70;
            case 3418175: goto L67;
            case 3447909: goto L64;
            case 3447929: goto L61;
            case 3447940: goto L58;
            case 3645325: goto L55;
            case 3645337: goto L52;
            case 3645340: goto L49;
            case 3655064: goto L46;
            case 3671716: goto L43;
            case 3682382: goto L40;
            case 3682393: goto L37;
            case 3682424: goto L34;
            case 100426086: goto L31;
            case 103753359: goto L28;
            case 105183909: goto L25;
            case 106756366: goto L22;
            case 113307034: goto L19;
            case 114035747: goto L16;
            case 246938863: goto L13;
            case 1631872387: goto L10;
            default: goto L264;
        };
    L264:
        switch(r23) {
            case 0: goto L451;
            case 1: goto L450;
            case 2: goto L449;
            case 3: goto L448;
            case 4: goto L447;
            case 5: goto L451;
            case 6: goto L447;
            case 7: goto L446;
            case 8: goto L445;
            case 9: goto L451;
            case 10: goto L451;
            case 11: goto L444;
            case 12: goto L443;
            case 13: goto L445;
            case 14: goto L443;
            case 15: goto L450;
            case 16: goto L441;
            case 17: goto L445;
            case 18: goto L451;
            case 19: goto L445;
            case 20: goto L443;
            case 21: goto L447;
            case 22: goto L448;
            case 23: goto L449;
            case 24: goto L441;
            case 25: goto L449;
            case 26: goto L448;
            case 27: goto L447;
            case 28: goto L448;
            case 29: goto L448;
            case 30: goto L439;
            case 31: goto L439;
            case 32: goto L439;
            case 33: goto L447;
            case 34: goto L447;
            case 35: goto L437;
            case 36: goto L439;
            case 37: goto L436;
            case 38: goto L445;
            case 39: goto L443;
            case 40: goto L435;
            case 41: goto L434;
            case 42: goto L432;
            case 43: goto L432;
            case 44: goto L437;
            case 45: goto L447;
            case 46: goto L451;
            case 47: goto L443;
            case 48: goto L451;
            case 49: goto L443;
            case 50: goto L443;
            case 51: goto L451;
            case 52: goto L451;
            case 53: goto L443;
            case 54: goto L445;
            case 55: goto L431;
            case 56: goto L431;
            case 57: goto L431;
            case 58: goto L429;
            case 59: goto L447;
            case 60: goto L428;
            case 61: goto L428;
            case 62: goto L441;
            case 63: goto L445;
            case 64: goto L450;
            case 65: goto L447;
            case 66: goto L426;
            case 67: goto L426;
            case 68: goto L426;
            case 69: goto L447;
            case 70: goto L448;
            case 71: goto L445;
            case 72: goto L437;
            case 73: goto L451;
            case 74: goto L424;
            case 75: goto L424;
            case 76: goto L424;
            case 77: goto L422;
            case 78: goto L449;
            case 79: goto L451;
            case 80: goto L443;
            case 81: goto L437;
            case 82: goto L441;
            case 83: goto L449;
            case 84: goto L450;
            default: goto L266;
        };
    L422:
        return 21;
    L424:
        return 15;
    L426:
        return 16;
    L428:
        return 22;
    L429:
        return 18;
    L431:
        return 14;
    L432:
        return 23;
    L434:
        return 7;
    L435:
        return 19;
    L436:
        return 8;
    L437:
        return 20;
    L439:
        return 17;
    L441:
        return 6;
    L444:
        return 5;
    L445:
        return 9;
    L446:
        return 13;
    L447:
        return 10;
    L448:
        return 11;
    L449:
        return 1;
    L450:
        return 4;
    L451:
        return 12;
    L266:
        if (in(CODE_EXT, r2) == false) goto L269;
        return 3;
    L269:
        if (in(TEXT_EXT, r2) == false) goto L271;
        return 2;
    L271:
        if (r26 == null) goto L455;
        String r0 = r26.toLowerCase(Locale.ROOT);
        if (r0.equals("application/pdf") == false) goto L276;
        return 8;
    L276:
        if (r0.startsWith("image/") == false) goto L284;
        if (r0.contains("heic") == false) goto L280;
    L282:
        return 22;
    L280:
        if (r0.contains("heif") == true) goto L282;
        return 9;
    L284:
        if (r0.startsWith("audio/") == false) goto L287;
        return 10;
    L287:
        if (r0.startsWith("video/") == false) goto L290;
        return 11;
    L290:
        if (r0.equals("text/markdown") == false) goto L293;
        return 1;
    L293:
        if (r0.equals("text/html") == false) goto L296;
        return 6;
    L296:
        if (r0.equals("text/csv") == false) goto L299;
        return 5;
    L299:
        if (r0.contains("json") == false) goto L302;
        return 4;
    L302:
        if (r0.contains("xml") == false) goto L305;
        return 24;
    L305:
        if (r0.startsWith("text/") == false) goto L308;
        return 2;
    L308:
        if (r0.equals("application/zip") == false) goto L455;
        return 12;
    L455:
        FileInputStream r3 = new FileInputStream(r24);     // Catch: Throwable -> L452
        byte[] r4 = new byte[4096];     // Catch: Throwable -> L414
        int r5 = r3.read(r4);     // Catch: Throwable -> L414
        if (r5 <= 0) goto L406;
        if (r5 <= 4) goto L325;
        int r27 = 24;
        if (r4[0] == 37) goto L318;
    L326:
        if (r5 <= 4) goto L338;
        if (r4[0] != 80) goto L338;
        if (r4[1] != 75) goto L338;
        if (r4[2] != 3) goto L338;
        if (r4[3] != 4) goto L338;
        r3.close();     // Catch: Throwable -> L452
        return 12;
    L338:
        if (r5 > 3) goto L340;
    L343:
        if (r5 > 8) goto L345;
    L352:
        if (r5 > 6) goto L354;
    L361:
        if (r5 > 5) goto L363;
    L375:
        int r6 = 0;
        int r7 = 0;
    L376:
        if (r6 >= r5) goto L381;
        if (r4[r6] != 0) goto L380;
        r7 = r7 + 1;     // Catch: Throwable -> L414
    L380:
        r6 = r6 + 1;     // Catch: Throwable -> L414
        goto L376
    L381:
        if (r7 == 0) goto L394;
        if (r5 <= 2) goto L392;
        byte r8 = r4[0];     // Catch: Throwable -> L414
        if ((r8 & 255) != 255) goto L388;
        if ((r4[1] & 255) == 254) goto L394;
    L388:
        if ((r8 & 255) != 254) goto L392;
        if ((r4[1] & 255) == 255) goto L394;
    L392:
        r3.close();     // Catch: Throwable -> L452
    L394:
        String r9 = new String(r4, 0, r5, StandardCharsets.UTF_8).trim();     // Catch: Throwable -> L414
        if (r9.startsWith("<!DOCTYPE html") == false) goto L397;
    L412:
        r3.close();     // Catch: Throwable -> L452
        return 6;
    L397:
        if (r9.startsWith("<html") == true) goto L412;
        if (r9.startsWith("<?xml") == false) goto L401;
    L410:
        r3.close();     // Catch: Throwable -> L452
        return r27;
    L401:
        if (r9.startsWith("<") == true) goto L410;
        if (r9.startsWith("{") == true) goto L408;
        if (r9.startsWith("[") == true) goto L408;
    L408:
        r3.close();     // Catch: Throwable -> L452
        return 4;
    L363:
        if (r4[0] != 123) goto L375;
        if (r4[1] != 92) goto L375;
        if (r4[2] != 114) goto L375;
        if (r4[3] != 116) goto L375;
        if (r4[4] != 102) goto L375;
        r3.close();     // Catch: Throwable -> L452
        return 19;
    L354:
        if (r4[0] != 71) goto L361;
        if (r4[1] != 73) goto L361;
        if (r4[2] != 70) goto L361;
    L359:
        r3.close();     // Catch: Throwable -> L452
        return 9;
    L345:
        if ((r4[0] & 255) != 137) goto L352;
        if (r4[1] != 80) goto L352;
        if (r4[2] != 78) goto L352;
        if (r4[3] == 71) goto L359;
    L340:
        if ((r4[0] & 255) != 255) goto L343;
        if ((r4[1] & 255) == 216) goto L359;
    L318:
        if (r4[1] != 80) goto L326;
        if (r4[2] != 68) goto L326;
        if (r4[3] != 70) goto L326;
        r3.close();     // Catch: Throwable -> L452
        return 8;
    L325:
        r27 = 24;
    L406:
        r3.close();     // Catch: Throwable -> L452
        return 2;
    L414:
        th = move-exception;
        r3.close();     // Catch: Throwable -> L418
        goto L421
    L461:
        throw th;     // Catch: Throwable -> L452
    L418:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L452
        throw th;     // Catch: Throwable -> L452
    L421:
        return 0;
    L443:
        return 24;
    L10:
        if (r2.equals("webmanifest") == false) goto L264;
        r23 = 84;
        goto L264
    L13:
        if (r2.equals("markdown") == false) goto L264;
        r23 = 83;
        goto L264
    L16:
        if (r2.equals("xhtml") == false) goto L264;
        r23 = 82;
        goto L264
    L19:
        if (r2.equals("woff2") == false) goto L264;
        r23 = 81;
        goto L264
    L22:
        if (r2.equals("plist") == false) goto L264;
        r23 = 80;
        goto L264
    L25:
        if (r2.equals("nupkg") == false) goto L264;
        r23 = 79;
        goto L264
    L28:
        if (r2.equals("mdown") == false) goto L264;
        r23 = 78;
        goto L264
    L31:
        if (r2.equals("ipynb") == false) goto L264;
        r23 = 77;
        goto L264
    L34:
        if (r2.equals("xltx") == false) goto L264;
        r23 = 76;
        goto L264
    L37:
        if (r2.equals("xlsx") == false) goto L264;
        r23 = 75;
        goto L264
    L40:
        if (r2.equals("xlsm") == false) goto L264;
        r23 = 74;
        goto L264
    L43:
        if (r2.equals("xapk") == false) goto L264;
        r23 = 73;
        goto L264
    L46:
        if (r2.equals("woff") == false) goto L264;
        r23 = 72;
        goto L264
    L49:
        if (r2.equals("webp") == false) goto L264;
        r23 = 71;
        goto L264
    L52:
        if (r2.equals("webm") == false) goto L264;
        r23 = 70;
        goto L264
    L55:
        if (r2.equals("weba") == false) goto L264;
        r23 = 69;
        goto L264
    L58:
        if (r2.equals("pptx") == false) goto L264;
        r23 = 68;
        goto L264
    L61:
        if (r2.equals("pptm") == false) goto L264;
        r23 = 67;
        goto L264
    L64:
        if (r2.equals("ppsx") == false) goto L264;
        r23 = 66;
        goto L264
    L67:
        if (r2.equals("opus") == false) goto L264;
        r23 = 65;
        goto L264
    L70:
        if (r2.equals("json") == false) goto L264;
        r23 = 64;
        goto L264
    L73:
        if (r2.equals("jpeg") == false) goto L264;
        r23 = 63;
        goto L264
    L76:
        if (r2.equals("html") == false) goto L264;
        r23 = 62;
        goto L264
    L79:
        if (r2.equals("heif") == false) goto L264;
        r23 = 61;
        goto L264
    L82:
        if (r2.equals("heic") == false) goto L264;
        r23 = 60;
        goto L264
    L85:
        if (r2.equals("flac") == false) goto L264;
        r23 = 59;
        goto L264
    L88:
        if (r2.equals("epub") == false) goto L264;
        r23 = 58;
        goto L264
    L91:
        if (r2.equals("dotx") == false) goto L264;
        r23 = 57;
        goto L264
    L94:
        if (r2.equals("docx") == false) goto L264;
        r23 = 56;
        goto L264
    L97:
        if (r2.equals("docm") == false) goto L264;
        r23 = 55;
        goto L264
    L100:
        if (r2.equals("avif") == false) goto L264;
        r23 = 54;
        goto L264
    L103:
        if (r2.equals("atom") == false) goto L264;
        r23 = 53;
        goto L264
    L106:
        if (r2.equals("apks") == false) goto L264;
        r23 = 52;
        goto L264
    L109:
        if (r2.equals("zip") == false) goto L264;
        r23 = 51;
        goto L264
    L112:
        if (r2.equals("xsl") == false) goto L264;
        r23 = 50;
        goto L264
    L115:
        if (r2.equals("xsd") == false) goto L264;
        r23 = 49;
        goto L264
    L118:
        if (r2.equals("xpi") == false) goto L264;
        r23 = 48;
        goto L264
    L121:
        if (r2.equals("xml") == false) goto L264;
        r23 = 47;
        goto L264
    L124:
        if (r2.equals("whl") == false) goto L264;
        r23 = 46;
        goto L264
    L127:
        if (r2.equals("wav") == false) goto L264;
        r23 = 45;
        goto L264
    L130:
        if (r2.equals("ttf") == false) goto L264;
        r23 = 44;
        goto L264
    L133:
        if (r2.equals("tsv") == false) goto L264;
        r23 = 43;
        goto L264
    L136:
        if (r2.equals("tab") == false) goto L264;
        r23 = 42;
        goto L264
    L139:
        if (r2.equals("svg") == false) goto L264;
        r23 = 41;
        goto L264
    L142:
        if (r2.equals("rtf") == false) goto L264;
        r23 = 40;
        goto L264
    L145:
        if (r2.equals("rss") == false) goto L264;
        r23 = 39;
        goto L264
    L148:
        if (r2.equals("png") == false) goto L264;
        r23 = 38;
        goto L264
    L151:
        if (r2.equals("pdf") == false) goto L264;
        r23 = 37;
        goto L264
    L154:
        if (r2.equals("ott") == false) goto L264;
        r23 = 36;
        goto L264
    L157:
        if (r2.equals("otf") == false) goto L264;
        r23 = 35;
        goto L264
    L160:
        if (r2.equals("ogg") == false) goto L264;
        r23 = 34;
        goto L264
    L163:
        if (r2.equals("oga") == false) goto L264;
        r23 = 33;
        goto L264
    L166:
        if (r2.equals("odt") == false) goto L264;
        r23 = 32;
        goto L264
    L169:
        if (r2.equals("ods") == false) goto L264;
        r23 = 31;
        goto L264
    L172:
        if (r2.equals("odp") == false) goto L264;
        r23 = 30;
        goto L264
    L175:
        if (r2.equals("mov") == false) goto L264;
        r23 = 29;
        goto L264
    L178:
        if (r2.equals("mp4") == false) goto L264;
        r23 = 28;
        goto L264
    L181:
        if (r2.equals("mp3") == false) goto L264;
        r23 = 27;
        goto L264
    L184:
        if (r2.equals("mkv") == false) goto L264;
        r23 = 26;
        goto L264
    L187:
        if (r2.equals("mkd") == false) goto L264;
        r23 = 25;
        goto L264
    L190:
        if (r2.equals("mht") == false) goto L264;
        r23 = 24;
        goto L264
    L193:
        if (r2.equals("mdx") == false) goto L264;
        r23 = 23;
        goto L264
    L196:
        if (r2.equals("m4v") == false) goto L264;
        r23 = 22;
        goto L264
    L199:
        if (r2.equals("m4a") == false) goto L264;
        r23 = 21;
        goto L264
    L202:
        if (r2.equals("kml") == false) goto L264;
        r23 = 20;
        goto L264
    L205:
        if (r2.equals("jpg") == false) goto L264;
        r23 = 19;
        goto L264
    L208:
        if (r2.equals("jar") == false) goto L264;
        r23 = 18;
        goto L264
    L211:
        if (r2.equals("ico") == false) goto L264;
        r23 = 17;
        goto L264
    L214:
        if (r2.equals("htm") == false) goto L264;
        r23 = 16;
        goto L264
    L217:
        if (r2.equals("har") == false) goto L264;
        r23 = 15;
        goto L264
    L220:
        if (r2.equals("gpx") == false) goto L264;
        r23 = 14;
        goto L264
    L223:
        if (r2.equals("gif") == false) goto L264;
        r23 = 13;
        goto L264
    L226:
        if (r2.equals("fb2") == false) goto L264;
        r23 = 12;
        goto L264
    L229:
        if (r2.equals("csv") == false) goto L264;
        r23 = 11;
        goto L264
    L232:
        if (r2.equals("crx") == false) goto L264;
        r23 = 10;
        goto L264
    L235:
        if (r2.equals("cbz") == false) goto L264;
        r23 = 9;
        goto L264
    L238:
        if (r2.equals("bmp") == false) goto L264;
        r23 = 8;
        goto L264
    L241:
        if (r2.equals("apk") == false) goto L264;
        r23 = 7;
        goto L264
    L244:
        if (r2.equals("amr") == false) goto L264;
        r23 = 6;
        goto L264
    L247:
        if (r2.equals("aar") == false) goto L264;
        r23 = 5;
        goto L264
    L250:
        if (r2.equals("aac") == false) goto L264;
        r23 = 4;
        goto L264
    L253:
        if (r2.equals("3gp") == false) goto L264;
        r23 = 3;
        goto L264
    L256:
        if (r2.equals("md") == false) goto L264;
        r23 = 2;
        goto L264
    L259:
        if (r2.equals("geojson") == false) goto L264;
        r23 = 1;
        goto L264
    L262:
        if (r2.equals("tgs-zip") == false) goto L264;
        r23 = 0;
        goto L264
    L5:
        r1 = r24.getName();
        goto L6
    }

    public static String typeName(int r2, String r3) {
        String r4 = ext(r3).toUpperCase(Locale.ROOT);
        if (r2 != 1) goto L5;
        return "Markdown";
    L5:
        if (r2 == 8) goto L47;
        if (r2 != 23) goto L9;
        return "TSV";
    L9:
        if (r2 != 4) goto L11;
        return "JSON";
    L11:
        if (r2 != 5) goto L13;
        return "CSV";
    L13:
        if (r2 == 20) goto L39;
        if (r2 == 21) goto L36;
        switch(r2) {
            case 12: goto L35;
            case 13: goto L33;
            case 14: goto L31;
            case 15: goto L29;
            case 16: goto L27;
            case 17: goto L24;
            case 18: goto L23;
            default: goto L18;
        };
    L24:
        return "OpenDocument";
    L18:
        if (r4.isEmpty() == true) goto L20;
        return r4;
    L20:
        return IosgramConfig.t("Файл", "File");
    L23:
        return IosgramConfig.t("Книга EPUB", "EPUB book");
    L27:
        return IosgramConfig.t("Презентация PowerPoint", "PowerPoint presentation");
    L29:
        return IosgramConfig.t("Таблица Excel", "Excel spreadsheet");
    L31:
        return IosgramConfig.t("Документ Word", "Word document");
    L33:
        return IosgramConfig.t("Приложение Android", "Android app");
    L35:
        return IosgramConfig.t("Архив ", "Archive ") + r4;
    L36:
        return "Jupyter Notebook";
    L39:
        return IosgramConfig.t("Шрифт ", "Font ") + r4;
    L47:
        return IosgramConfig.t("PDF-документ", "PDF document");
    }

    static byte[] readBytes(File r1, long r2) throws Exception {
        FileInputStream r0 = new FileInputStream(r1);
        byte[] r3 = readStream(r0, r2);     // Catch: Throwable -> L6
        r0.close();
        return r3;
    L6:
        th = move-exception;
        r0.close();     // Catch: Throwable -> L9
    L11:
        throw th;
    L9:
        th = move-exception;
        th.addSuppressed(th);
        goto L11
    }

    static byte[] readStream(InputStream r8, long r9) throws Exception {
        ByteArrayOutputStream r0 = new ByteArrayOutputStream();
        byte[] r1 = new byte[65536];
        long r2 = 0;
    L3:
        int r4 = r8.read(r1);
        if (r4 <= 0) goto L8;
        int r5 = (int) Math.min(r4, r9 - r2);
        r0.write(r1, 0, r5);
        r2 = r2 + ((long) r5);
        if (r2 < r9) goto L3;
    L8:
        return r0.toByteArray();
    }

    static String decode(byte[] r7) {
        int r2 = 0;
        int r3 = 1;
        if (r7.length < 2) goto L11;
        if ((r7[0] & 255) != 255) goto L11;
        if ((r7[1] & 255) != 254) goto L11;
        return new String(r7, 2, r7.length - 2, StandardCharsets.UTF_16LE);
    L11:
        if (r7.length < 2) goto L19;
        if ((r7[0] & 255) != 254) goto L19;
        if ((r7[1] & 255) != 255) goto L19;
        return new String(r7, 2, r7.length - 2, StandardCharsets.UTF_16BE);
    L19:
        if (r7.length >= 3) goto L21;
    L41:
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(r7, r2, r7.length - r2)).toString();
    L30:
        int r0 = r7.length - r2;
    L31:
        if (r3 > 3) goto L37;
        int r4 = r0 - r3;
        if (r4 <= 0) goto L37;
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(r7, r2, r4)).toString();
    L36:
        r3 = r3 + 1;
    L37:
        return new String(r7, r2, r7.length - r2, Charset.forName("windows-1251"));
    L40:
        return new String(r7, r2, r7.length - r2, StandardCharsets.ISO_8859_1);
    L21:
        if ((r7[0] & 255) != 239) goto L41;
        if ((r7[1] & 255) != 187) goto L41;
        if ((r7[2] & 255) != 191) goto L41;
        r2 = 3;
        goto L41
    }

    static String readText(File r5, Page r6) throws Exception {
        byte[] r2 = readBytes(r5, 5242880);
        if (r5.length() <= 5242880) goto L5;
        boolean r7 = true;
    L6:
        r6.truncated = r7;
        return decode(r2);
    L5:
        r7 = false;
        goto L6
    }

    static String esc(String r0) {
        return IosgramMarkdown.esc(r0);
    }

    static String escAttr(String r0) {
        return IosgramMarkdown.escAttr(r0);
    }

    static String fileUrl(File r0) {
        return Uri.fromFile(r0).toString();
    }

    public static String css(boolean r6, int r7, int r8, int r9) {
        String r10 = String.format(Locale.US, "#%06X", new Object[]{Integer.valueOf(r9 & 16777215)});
        StringBuilder r0 = new StringBuilder(":root{color-scheme:");
        if (r6 == false) goto L5;
        String r1 = "dark";
    L6:
        r0.append(r1);
        r0.append(";--bg:");
        String r2 = "#000";
        if (r6 == false) goto L9;
        String r3 = "#000";
    L10:
        r0.append(r3);
        r0.append(";--grouped:");
        String r4 = "#F2F2F7";
        if (r6 == false) goto L13;
        String r5 = "#000";
    L14:
        r0.append(r5);
        r0.append(";--card:");
        if (r6 == false) goto L17;
        String r11 = "#1C1C1E";
    L18:
        r0.append(r11);
        r0.append(";--label:");
        if (r6 == false) goto L21;
        r2 = "#fff";
    L21:
        r0.append(r2);
        r0.append(";--sec:");
        if (r6 == false) goto L24;
        String r12 = "rgba(235,235,245,.6)";
    L25:
        r0.append(r12);
        r0.append(";--sep:");
        if (r6 == false) goto L28;
        String r13 = "rgba(84,84,88,.65)";
    L29:
        r0.append(r13);
        r0.append(";--fill:");
        if (r6 == false) goto L32;
        String r14 = "rgba(118,118,128,.24)";
    L33:
        r0.append(r14);
        r0.append(";--acc:");
        r0.append(r10);
        r0.append(";--code:");
        if (r6 == false) goto L36;
        r4 = "#1C1C1E";
    L36:
        r0.append(r4);
        r0.append("}*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}html{background:var(--bg)}body{margin:0;padding:");
        r0.append(r7);
        r0.append("px 0 ");
        r0.append(r8);
        r0.append("px;background:var(--bg);color:var(--label);font:17px/1.47 -apple-system,'SF Pro Text',system-ui,Roboto,'Helvetica Neue',Arial,sans-serif;-webkit-text-size-adjust:100%;overflow-wrap:break-word}a{color:var(--acc);text-decoration:none}.doc{max-width:760px;margin:0 auto;padding:8px 20px 24px}.doc h1{font-size:30px;line-height:1.2;font-weight:700;margin:22px 0 12px;letter-spacing:-.4px}.doc h2{font-size:24px;line-height:1.25;font-weight:700;margin:24px 0 10px;padding-bottom:6px;border-bottom:.5px solid var(--sep)}.doc h3{font-size:20px;font-weight:600;margin:20px 0 8px}.doc h4,.doc h5,.doc h6{font-size:17px;font-weight:600;margin:18px 0 6px}.doc p{margin:0 0 14px}.doc ul,.doc ol{padding-left:26px;margin:0 0 14px}.doc li{margin:3px 0}.doc li.task{list-style:none;margin-left:-24px}.cb{display:inline-block;width:18px;height:18px;border-radius:50%;border:1.6px solid var(--sec);vertical-align:-3px;margin-right:8px}.cb.on{background:var(--acc);border-color:var(--acc);box-shadow:inset 0 0 0 3px var(--bg)}.doc blockquote{margin:0 0 14px;padding:2px 14px;border-left:3px solid var(--acc);color:var(--sec)}.doc hr{border:0;border-top:.5px solid var(--sep);margin:22px 0}.doc img{max-width:100%;border-radius:12px}code{font:14.5px/1.45 ui-monospace,'SF Mono',Menlo,'Roboto Mono',monospace;background:var(--fill);padding:1px 5px;border-radius:6px}pre{background:var(--code);border-radius:14px;padding:12px 14px;overflow:auto;margin:0 0 14px}pre code{background:none;padding:0;font-size:13.5px}.tw{overflow:auto;margin:0 0 14px;border-radius:14px;border:.5px solid var(--sep)}table{border-collapse:collapse;font-size:15px;min-width:100%}th,td{padding:8px 12px;border-bottom:.5px solid var(--sep);text-align:left;vertical-align:top;white-space:pre-wrap}th{font-weight:600;background:var(--fill);position:sticky;top:0}tr:last-child td{border-bottom:0}mark{background:rgba(255,214,10,.5);color:inherit}.src{margin:0;padding:8px 0 24px;font:13px/1.55 ui-monospace,'SF Mono',Menlo,'Roboto Mono',monospace;counter-reset:ln;white-space:pre-wrap;word-break:break-word}.src span.l{display:block;padding:0 16px 0 58px;position:relative;min-height:1.55em}.src span.l::before{counter-increment:ln;content:counter(ln);position:absolute;left:0;width:44px;text-align:right;color:var(--sec);opacity:.7;user-select:none}.chunk{content-visibility:auto;contain-intrinsic-size:auto 3200px}.plain{margin:0;padding:10px 18px 24px;font:15px/1.5 -apple-system,system-ui,Roboto,sans-serif;white-space:pre-wrap;word-break:break-word}.js{color:");
        if (r6 == false) goto L39;
        String r15 = "#FC6A5D";
    L40:
        r0.append(r15);
        r0.append("}.jn{color:");
        if (r6 == false) goto L43;
        String r16 = "#D0BF69";
    L44:
        r0.append(r16);
        r0.append("}.jb{color:");
        if (r6 == false) goto L47;
        String r17 = "#FC5FA3";
    L48:
        r0.append(r17);
        r0.append(";font-weight:600}.jk{color:");
        if (r6 == false) goto L51;
        String r18 = "#6BDFFF";
    L52:
        r0.append(r18);
        r0.append("}.grp{max-width:760px;margin:0 auto;padding:0 16px 24px}.hd{font-size:13px;text-transform:uppercase;color:var(--sec);margin:24px 16px 7px}.list{background:var(--card);border-radius:26px;overflow:hidden}.row{display:flex;align-items:center;gap:12px;min-height:52px;padding:8px 18px;position:relative}.row+.row::before{content:'';position:absolute;top:0;left:62px;right:0;border-top:.5px solid var(--sep)}.row .ic{width:32px;height:32px;border-radius:8px;flex:none;display:flex;align-items:center;justify-content:center;color:#fff;font-size:11px;font-weight:700}.row .tt{flex:1;min-width:0}.row .nm{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.row .sb{font-size:13px;color:var(--sec);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.row .vl{color:var(--sec);font-size:15px;flex:none}.row.tap{cursor:pointer;transition:background .15s}.row.tap:active{background:var(--fill)}.row.tap .chev{width:8px;height:13px;flex:none;margin-left:-4px;opacity:.5}.hero .zipic{width:96px;height:120px;display:block}.hero{display:flex;flex-direction:column;align-items:center;text-align:center;padding:28px 24px 8px}.hero img{width:96px;height:96px;border-radius:22px}.hero .big{width:96px;height:120px;border-radius:14px;background:var(--fill);display:flex;align-items:flex-end;justify-content:center;padding-bottom:16px;font-weight:700;color:var(--acc);font-size:18px;position:relative}.hero h1{font-size:22px;margin:14px 0 2px}.hero p{color:var(--sec);margin:0;font-size:15px}.tabs{position:sticky;top:");
        r0.append(r7);
        r0.append("px;z-index:3;display:flex;gap:6px;overflow:auto;padding:8px 16px;background:var(--bg)}.tabs button{border:0;border-radius:16px;padding:6px 14px;font:15px -apple-system,system-ui,sans-serif;background:var(--fill);color:var(--label);white-space:nowrap}.tabs button.on{background:var(--acc);color:#fff}.slide{background:var(--card);border-radius:18px;aspect-ratio:16/9;margin:0 16px 16px;padding:18px 22px;overflow:hidden;box-shadow:0 1px 6px rgba(0,0,0,.08);display:flex;flex-direction:column;justify-content:center}.slide .n{font-size:12px;color:var(--sec)}.slide h2{margin:4px 0 8px;font-size:22px}.slide p{margin:2px 0;font-size:15px}.media{display:flex;align-items:center;justify-content:center;min-height:calc(100vh - ");
        int r19 = r7 + r8;
        r0.append(r19);
        r0.append("px);padding:12px}.media video{max-width:100%;max-height:calc(100vh - ");
        int r20 = r19 + 24;
        r0.append(r20);
        r0.append("px);border-radius:14px;background:#000}.media img{max-width:100%;max-height:calc(100vh - ");
        r0.append(r20);
        r0.append("px)}.note{max-width:760px;margin:0 auto 10px;padding:0 20px;font-size:13px;color:var(--sec)}");
        return r0.toString();
    L51:
        r18 = "#0B4F79";
        goto L52
    L47:
        r17 = "#AA0D91";
        goto L48
    L43:
        r16 = "#1C00CF";
        goto L44
    L39:
        r15 = "#C41A16";
        goto L40
    L32:
        r14 = "rgba(118,118,128,.12)";
        goto L33
    L28:
        r13 = "rgba(60,60,67,.29)";
        goto L29
    L24:
        r12 = "rgba(60,60,67,.6)";
        goto L25
    L17:
        r11 = "#fff";
        goto L18
    L13:
        r5 = "#F2F2F7";
        goto L14
    L9:
        r3 = "#fff";
        goto L10
    L5:
        r1 = "light";
        goto L6
    }

    static String frame(String r2, String r3, String r4) {
        StringBuilder r0 = new StringBuilder("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><style>");
        r0.append(r2);
        r0.append("</style>");
        if (r4 != null) goto L5;
        r4 = "";
    L5:
        r0.append(r4);
        r0.append("</head><body>");
        r0.append(r3);
        r0.append("</body></html>");
        return r0.toString();
    }

    public static Page build(File r7, String r8, int r9, String r10, boolean r11) throws Exception {
        Page r0 = new Page();
        StringBuilder r1 = new StringBuilder();
        if (r7.getParentFile() == null) goto L5;
        File r2 = r7.getParentFile();
    L6:
        r1.append(fileUrl(r2));
        r1.append("/");
        r0.baseUrl = r1.toString();
        boolean r5 = false;
        switch(r9) {
            case 1: goto L81;
            case 2: goto L79;
            case 3: goto L77;
            case 4: goto L67;
            case 5: goto L61;
            case 6: goto L56;
            case 7: goto L56;
            case 8: goto L55;
            case 9: goto L34;
            case 10: goto L31;
            case 11: goto L29;
            case 12: goto L27;
            case 13: goto L26;
            case 14: goto L24;
            case 15: goto L22;
            case 16: goto L20;
            case 17: goto L18;
            case 18: goto L16;
            case 19: goto L13;
            case 20: goto L12;
            case 21: goto L10;
            case 22: goto L34;
            case 23: goto L61;
            case 24: goto L77;
            default: goto L8;
        };
    L8:
        return null;
    L13:
        String r12 = rtfToText(decodeRtfBytes(readBytes(r7, 5242880)));
        r0.plainText = r12;
        r0.html = frame(r10, "<pre class=\"plain\">" + linkify(esc(r12)) + "</pre>", null);
        return r0;
    L27:
        r0.html = frame(r10, zipListing(r7, r8), null);
        r0.javascript = true;
        return r0;
    L29:
        r0.searchable = false;
        r0.html = frame(r10, "<div class=\"media\"><video src=\"" + escAttr(fileUrl(r7)) + "\" controls playsinline autoplay></video></div>", null);
        return r0;
    L31:
        r0.searchable = false;
        r0.html = frame(r10 + "audio{width:100%;max-width:520px}", "<div class=\"hero\"><div class=\"big\" style=\"align-items:center;padding:0;font-size:44px\">♪</div><h1>" + esc(r8) + "</h1><p>" + esc(AndroidUtilities.formatFileSize(r7.length())) + "</p></div><div class=\"media\" style=\"min-height:0\"><audio src=\"" + escAttr(fileUrl(r7)) + "\" controls autoplay></audio></div>", null);
        return r0;
    L56:
        r0.url = fileUrl(r7);
        if (r9 != 6) goto L59;
        r5 = true;
    L59:
        r0.javascript = r5;
        r0.zoom = true;
        return r0;
    L61:
        String r13 = readText(r7, r0);
        r0.plainText = r13;
        StringBuilder r14 = new StringBuilder();
        r14.append(note(r0));
        if (r9 != 23) goto L64;
        char r15 = '\t';
    L65:
        r14.append(csvTable(r13, r15));
        r0.html = frame(r10, r14.toString(), null);
        return r0;
    L64:
        r15 = detectDelimiter(r13);
        goto L65
    L67:
        String r16 = readText(r7, r0);
        r0.plainText = r16;
        Object r17 = new JSONTokener(r16.trim()).nextValue();     // Catch: Throwable -> L83
        if ((r17 instanceof JSONObject) == false) goto L72;
        r16 = ((JSONObject) r17).toString(2);     // Catch: Throwable -> L83
    L74:
        r16 = r16.replace("\\/", "/");     // Catch: Throwable -> L83
        goto L75
    L72:
        if ((r17 instanceof JSONArray) == false) goto L74;
        r16 = ((JSONArray) r17).toString(2);     // Catch: Throwable -> L83
    L75:
        r0.html = frame(r10, note(r0) + "<pre class=\"src\">" + lines(highlightJson(r16)) + "</pre>", null);
        return r0;
    L77:
        String r18 = readText(r7, r0);
        r0.plainText = r18;
        r0.html = frame(r10, note(r0) + "<pre class=\"src\">" + lines(esc(r18)) + "</pre>", null);
        return r0;
    L79:
        String r19 = readText(r7, r0);
        r0.plainText = r19;
        r0.html = frame(r10, note(r0) + "<div class=\"plain\">" + chunkedPlain(r19) + "</div>", null);
        return r0;
    L81:
        String r20 = readText(r7, r0);
        r0.plainText = r20;
        r0.html = frame(r10, note(r0) + "<article class=\"doc\">" + IosgramMarkdown.toHtml(r20) + "</article>", null);
        return r0;
    L10:
        return notebook(r7, r0, r10);
    L12:
        return font(r7, r8, r0, r10);
    L16:
        return epub(r7, r0, r10);
    L18:
        return odf(r7, r0, r10);
    L20:
        return pptx(r7, r0, r10);
    L22:
        return xlsx(r7, r0, r10);
    L24:
        return docx(r7, r0, r10);
    L26:
        return apk(r7, r8, r0, r10);
    L34:
        if (r9 != 22) goto L36;
    L37:
        Bitmap r21 = BitmapFactory.decodeFile(r7.getAbsolutePath());
        if (r21 == null) goto L48;
        File r22 = new File(AndroidUtilities.getCacheDir(), "iosgram_ql_" + Math.abs(r7.getAbsolutePath().hashCode()) + ".jpg");
        FileOutputStream r23 = new FileOutputStream(r22);
        r21.compress(Bitmap.CompressFormat.JPEG, 92, r23);     // Catch: Throwable -> L42
        r23.close();
        r21.recycle();
        r7 = r22;
    L42:
        th = move-exception;
        r23.close();     // Catch: Throwable -> L45
    L47:
        throw th;
    L45:
        th = move-exception;
        th.addSuppressed(th);
    L48:
        r0.searchable = false;
        r0.zoom = true;
        StringBuilder r24 = new StringBuilder();
        r24.append(r10);
        r24.append("body{background:");
        if (r11 == false) goto L51;
        String r25 = "#000";
    L52:
        r24.append(r25);
        r24.append("}");
        r0.html = frame(r24.toString(), "<div class=\"media\"><img src=\"" + escAttr(fileUrl(r7)) + "\" alt=\"\"></div>", null);
        return r0;
    L51:
        r25 = "#fff";
        goto L52
    L36:
        if ("bmp".equals(ext(r8)) == false) goto L48;
    L55:
        return pdf(r7, r0, r10);
    L5:
        r2 = r7;
        goto L6
    }

    private static String note(Page r2) {
        if (r2.truncated == true) goto L5;
        return "";
    L5:
        return "<p class=\"note\">" + esc(IosgramConfig.t("Файл большой — показаны первые 5 МБ.", "The file is large — the first 5 MB are shown.")) + "</p>";
    }

    private static String lines(String r5) {
        StringBuilder r0 = new StringBuilder(r5.length() + 2048);
        String[] r6 = r5.split("\n", -1);
        if (r6.length > 1) goto L5;
    L7:
        int r1 = r6.length;
    L8:
        int r2 = 0;
    L10:
        if (r2 >= r1) goto L17;
        if ((r2 % 200) != 0) goto L16;
        if (r2 <= 0) goto L15;
        r0.append("</section>");
    L15:
        r0.append("<section class=\"chunk\">");
    L16:
        r0.append("<span class=\"l\">");
        r0.append(r6[r2]);
        r0.append("</span>");
        r2 = r2 + 1;
        goto L10
    L17:
        if (r1 <= 0) goto L20;
        r0.append("</section>");
    L20:
        return r0.toString();
    L5:
        if (r6[r6.length - 1].isEmpty() == false) goto L7;
        r1 = r6.length - 1;
        goto L8
    }

    private static String chunkedPlain(String r4) {
        if (r4 != null) goto L4;
        return "";
    L4:
        if (r4.isEmpty() == true) goto L28;
        String[] r0 = r4.split("\n", -1);
        StringBuilder r1 = new StringBuilder(r4.length() + 1024);
        int r5 = 0;
    L7:
        if (r5 >= r0.length) goto L17;
        if ((r5 % 200) != 0) goto L13;
        if (r5 <= 0) goto L12;
        r1.append("</section>");
    L12:
        r1.append("<section class=\"chunk\">");
    L13:
        r1.append(linkify(esc(r0[r5])));
        r5 = r5 + 1;
        if (r5 >= r0.length) goto L7;
        r1.append('\n');
        goto L7
    L17:
        if (r0.length <= 0) goto L20;
        r1.append("</section>");
    L20:
        return r1.toString();
    L28:
        return "";
    }

    private static String linkify(String r1) {
        return URL.matcher(r1).replaceAll("<a href=\"$1\">$1</a>");
    }

    private static String highlightJson(String r7) {
        String r8 = esc(r7);
        Matcher r0 = Pattern.compile("(\"(?:[^\"\\\\]|\\\\.)*\")(\\s*:)?|\\b(-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)\\b|\\b(true|false|null)\\b").matcher(r8);
        StringBuilder r1 = new StringBuilder(r8.length() + (r8.length() / 4));
        int r2 = 0;
    L4:
        if (r0.find() == false) goto L19;
        r1.append(r8, r2, r0.start());
        if (r0.group(1) == null) goto L15;
        r1.append("<span class=\"");
        if (r0.group(2) == null) goto L10;
        String r6 = "jk";
    L11:
        r1.append(r6);
        r1.append("\">");
        r1.append(r0.group(1));
        r1.append("</span>");
        if (r0.group(2) == null) goto L18;
        r1.append(r0.group(2));
    L18:
        r2 = r0.end();
        goto L4
    L10:
        r6 = "js";
        goto L11
    L15:
        if (r0.group(3) == null) goto L17;
        r1.append("<span class=\"jn\">");
        r1.append(r0.group(3));
        r1.append("</span>");
        goto L18
    L17:
        r1.append("<span class=\"jb\">");
        r1.append(r0.group(4));
        r1.append("</span>");
        goto L18
    L19:
        r1.append(r8.substring(r2));
        return r1.toString();
    }

    private static char detectDelimiter(String r10) {
        if (r10.length() <= 4000) goto L5;
        r10 = r10.substring(0, 4000);
    L5:
        char[] r2 = {',', ';', '\t', '|'};
        char r3 = ',';
        int r4 = -1;
        int r5 = 0;
    L6:
        if (r5 >= 4) goto L17;
        char r6 = r2[r5];
        int r7 = 0;
        int r8 = 0;
    L9:
        if (r7 >= r10.length()) goto L14;
        if (r10.charAt(r7) != r6) goto L13;
        r8 = r8 + 1;
    L13:
        r7 = r7 + 1;
        goto L9
    L14:
        if (r8 <= r4) goto L16;
        r3 = r6;
        r4 = r8;
    L16:
        r5 = r5 + 1;
        goto L6
    L17:
        return r3;
    }

    private static String csvTable(String r10, char r11) {
        ArrayList r0 = new ArrayList();
        ArrayList r1 = new ArrayList();
        StringBuilder r2 = new StringBuilder();
        int r3 = 0;
        int r4 = 0;
        boolean r5 = false;
    L4:
        if (r4 >= r10.length()) goto L36;
        if (r0.size() >= 5000) goto L36;
        char r6 = r10.charAt(r4);
        if (r5 == false) goto L17;
        if (r6 != '\"') goto L16;
        int r7 = r4 + 1;
        if (r7 < r10.length()) goto L13;
    L15:
        r5 = false;
    L34:
        r4 = r4 + 1;
        goto L4
    L13:
        if (r10.charAt(r7) != '\"') goto L15;
        r2.append('\"');
        r4 = r7;
        goto L34
    L16:
        r2.append(r6);
        goto L34
    L17:
        if (r6 == '\"') goto L19;
    L21:
        if (r6 != r11) goto L24;
        r1.add(r2.toString());
        r2.setLength(0);
        goto L34
    L24:
        if (r6 == '\n') goto L27;
        if (r6 == '\r') goto L27;
        r2.append(r6);
    L27:
        if (r6 != '\r') goto L33;
        int r8 = r4 + 1;
        if (r8 >= r10.length()) goto L33;
        if (r10.charAt(r8) != '\n') goto L33;
        r4 = r8;
    L33:
        r1.add(r2.toString());
        r2.setLength(0);
        r0.add(r1);
        r1 = new ArrayList();
        goto L34
    L19:
        if (r2.length() != 0) goto L21;
        r5 = true;
    L36:
        if (r2.length() <= 0) goto L38;
    L39:
        r1.add(r2.toString());
        r0.add(r1);
    L40:
        StringBuilder r12 = new StringBuilder("<div class=\"tw\" style=\"margin:8px 12px\"><table>");
    L42:
        if (r3 >= r0.size()) goto L56;
        r12.append("<tr>");
        Iterator r13 = ((ArrayList) r0.get(r3)).iterator();
    L45:
        if (r13.hasNext() == false) goto L55;
        String r9 = (String) r13.next();
        if (r3 != 0) goto L49;
        String r14 = "<th>";
    L50:
        r12.append(r14);
        r12.append(esc(r9));
        if (r3 != 0) goto L53;
        String r15 = "</th>";
    L54:
        r12.append(r15);
        goto L45
    L53:
        r15 = "</td>";
        goto L54
    L49:
        r14 = "<td>";
        goto L50
    L55:
        r12.append("</tr>");
        r3 = r3 + 1;
        goto L42
    L56:
        r12.append("</table></div>");
        if (r0.size() < 5000) goto L60;
        r12.append("<p class=\"note\">");
        r12.append(esc(IosgramConfig.t("Показаны первые 5000 строк.", "The first 5000 rows are shown.")));
        r12.append("</p>");
    L60:
        return r12.toString();
    L38:
        if (r1.isEmpty() == true) goto L40;
        goto L39
    }

    private static Page notebook(File r12, Page r13, String r14) throws Exception {
        String r15 = readText(r12, r13);
        r13.plainText = r15;
        StringBuilder r3 = new StringBuilder("<article class=\"doc\">");
        JSONArray r4 = new JSONObject(r15).optJSONArray("cells");     // Catch: Throwable -> L29
        int r6 = 0;
    L4:
        if (r4 == null) goto L30;
        if (r6 >= r4.length()) goto L30;
        JSONObject r7 = r4.getJSONObject(r6);     // Catch: Throwable -> L29
        String r8 = joinSource(r7.opt("source"));     // Catch: Throwable -> L29
        if ("markdown".equals(r7.optString("cell_type")) == false) goto L11;
        r3.append(IosgramMarkdown.toHtml(r8));     // Catch: Throwable -> L29
    L28:
        r6 = r6 + 1;
        goto L4
    L11:
        if ("code".equals(r7.optString("cell_type")) == false) goto L27;
        r3.append("<pre><code>");     // Catch: Throwable -> L29
        r3.append(esc(r8));     // Catch: Throwable -> L29
        r3.append("</code></pre>");     // Catch: Throwable -> L29
        JSONArray r9 = r7.optJSONArray("outputs");     // Catch: Throwable -> L29
        int r10 = 0;
    L13:
        if (r9 == null) goto L28;
        if (r10 >= r9.length()) goto L28;
        JSONObject r11 = r9.getJSONObject(r10);     // Catch: Throwable -> L29
        String r16 = joinSource(r11.opt("text"));     // Catch: Throwable -> L29
        JSONObject r17 = r11.optJSONObject("data");     // Catch: Throwable -> L29
        if (r16.isEmpty() == false) goto L24;
        if (r17 == null) goto L24;
        String r18 = joinSource(r17.opt("image/png"));     // Catch: Throwable -> L29
        if (r18.isEmpty() == true) goto L22;
        r3.append("<p><img src=\"data:image/png;base64,");     // Catch: Throwable -> L29
        r3.append(r18.replace("\n", ""));     // Catch: Throwable -> L29
        r3.append("\" alt=\"\"></p>");     // Catch: Throwable -> L29
    L26:
        r10 = r10 + 1;     // Catch: Throwable -> L29
        goto L13
    L22:
        r16 = joinSource(r17.opt("text/plain"));     // Catch: Throwable -> L29
    L24:
        if (r16.isEmpty() == true) goto L26;
        r3.append("<pre style=\"background:none;border:.5px solid var(--sep)\"><code>");     // Catch: Throwable -> L29
        r3.append(esc(r16));     // Catch: Throwable -> L29
        r3.append("</code></pre>");     // Catch: Throwable -> L29
        goto L26
    L27:
        r3.append("<pre>");     // Catch: Throwable -> L29
        r3.append(esc(r8));     // Catch: Throwable -> L29
        r3.append("</pre>");     // Catch: Throwable -> L29
    L30:
        r3.append("</article>");
        r13.html = frame(r14, r3.toString(), null);
        return r13;
    L29:
        r3.append("<pre class=\"src\">");
        r3.append(lines(esc(r15)));
        r3.append("</pre>");
        goto L30
    }

    private static String joinSource(Object r4) {
        if (r4 != null) goto L6;
        return "";
    L6:
        if ((r4 instanceof JSONArray) == false) goto L14;
        StringBuilder r0 = new StringBuilder();
        int r1 = 0;
    L8:
        JSONArray r2 = (JSONArray) r4;
        if (r1 >= r2.length()) goto L12;
        r0.append(r2.optString(r1));
        r1 = r1 + 1;
        goto L8
    L12:
        return r0.toString();
    L14:
        return String.valueOf(r4);
    }

    private static Page pdf(File r9, Page r10, String r11) throws Exception {
        ParcelFileDescriptor r0 = ParcelFileDescriptor.open(r9, 268435456);
        PdfRenderer r1 = new PdfRenderer(r0);
        int r2 = r1.getPageCount();
        r10.pdfSizes = (int[][]) Array.newInstance(Integer.TYPE, new int[]{r2, 2});
        int r4 = 0;
    L3:
        if (r4 >= r2) goto L5;
        PdfRenderer.Page r6 = r1.openPage(r4);
        r10.pdfSizes[r4][0] = r6.getWidth();
        r10.pdfSizes[r4][1] = r6.getHeight();
        r6.close();
        r4 = r4 + 1;
        goto L3
    L5:
        r1.close();
        r0.close();
        r10.pdf = r9;
        r10.searchable = false;
        r10.javascript = true;
        r10.zoom = true;
        StringBuilder r12 = new StringBuilder("<div id=\"pages\" style=\"padding:8px 10px 0\">");
        int r3 = 0;
    L6:
        if (r3 >= r2) goto L8;
        r12.append("<div class=\"pg\" data-i=\"");
        r12.append(r3);
        r12.append("\" style=\"aspect-ratio:");
        r12.append(r10.pdfSizes[r3][0]);
        r12.append('/');
        r12.append(Math.max(1, r10.pdfSizes[r3][1]));
        r12.append("\"><img id=\"p");
        r12.append(r3);
        r12.append("\" alt=\"\"></div>");
        r3 = r3 + 1;
        goto L6
    L8:
        r12.append("</div><div id=\"cnt\" class=\"cnt\"></div>");
        r10.html = frame(r11, r12.toString(), "<style>body{background:var(--grouped)}.pg{background:#fff;margin:0 auto 10px;max-width:900px;border-radius:6px;box-shadow:0 1px 6px rgba(0,0,0,.15);overflow:hidden}.pg img{width:100%;height:100%;display:block}.cnt{position:fixed;left:50%;bottom:28px;transform:translateX(-50%);background:rgba(30,30,32,.78);color:#fff;font:600 14px -apple-system,system-ui,sans-serif;border-radius:16px;padding:6px 14px;opacity:0;transition:opacity .3s;pointer-events:none}.cnt.on{opacity:1}</style><script>var asked={},tm=0;function setPage(i,u){var im=document.getElementById('p'+i);if(im)im.src=u}window.addEventListener('DOMContentLoaded',function(){var io=new IntersectionObserver(function(es){es.forEach(function(e){var i=+e.target.dataset.i;if(e.isIntersecting&&!asked[i]){asked[i]=1;Pdf.render(i)}})},{rootMargin:'1200px 0px'});document.querySelectorAll('.pg').forEach(function(d){io.observe(d)});var c=document.getElementById('cnt'),pg=document.querySelectorAll('.pg');window.addEventListener('scroll',function(){var y=window.innerHeight/2,cur=0;for(var k=0;k<pg.length;k++){var r=pg[k].getBoundingClientRect();if(r.top<y){cur=k}else break}c.textContent=(cur+1)+' / '+pg.length;c.classList.add('on');clearTimeout(tm);tm=setTimeout(function(){c.classList.remove('on')},1200)},{passive:true})});</script>");
        return r10;
    }

    private static String icon(String r4, int r5) {
        return "<div class=\"ic\" style=\"background:" + String.format(Locale.US, "#%06X", new Object[]{Integer.valueOf(r5 & 16777215)}) + "\">" + esc(r4) + "</div>";
    }

    private static int extColor(String r2) {
        r2.hashCode();
        byte r1 = -1;
        switch(r2.hashCode()) {
            case 1827: goto L108;
            case 3401: goto L105;
            case 3433: goto L102;
            case 3479: goto L99;
            case 3593: goto L96;
            case 96796: goto L93;
            case 98822: goto L90;
            case 99640: goto L87;
            case 102340: goto L84;
            case 104987: goto L81;
            case 105441: goto L78;
            case 106458: goto L75;
            case 108184: goto L72;
            case 108272: goto L69;
            case 108273: goto L66;
            case 108308: goto L63;
            case 109967: goto L60;
            case 110834: goto L57;
            case 111145: goto L54;
            case 112675: goto L51;
            case 114276: goto L48;
            case 115312: goto L45;
            case 117484: goto L42;
            case 118783: goto L39;
            case 118807: goto L36;
            case 120609: goto L33;
            case 3088960: goto L30;
            case 3145576: goto L27;
            case 3213227: goto L24;
            case 3254818: goto L21;
            case 3268712: goto L18;
            case 3271912: goto L15;
            case 3645337: goto L12;
            case 3645340: goto L9;
            case 3682393: goto L6;
            default: goto L110;
        };
    L110:
        switch(r1) {
            case 0: goto L127;
            case 1: goto L125;
            case 2: goto L125;
            case 3: goto L123;
            case 4: goto L125;
            case 5: goto L127;
            case 6: goto L121;
            case 7: goto L123;
            case 8: goto L119;
            case 9: goto L127;
            case 10: goto L119;
            case 11: goto L117;
            case 12: goto L115;
            case 13: goto L117;
            case 14: goto L115;
            case 15: goto L115;
            case 16: goto L117;
            case 17: goto L113;
            case 18: goto L119;
            case 19: goto L127;
            case 20: goto L119;
            case 21: goto L123;
            case 22: goto L117;
            case 23: goto L121;
            case 24: goto L125;
            case 25: goto L127;
            case 26: goto L123;
            case 27: goto L117;
            case 28: goto L125;
            case 29: goto L125;
            case 30: goto L119;
            case 31: goto L125;
            case 32: goto L115;
            case 33: goto L119;
            case 34: goto L121;
            default: goto L111;
        };
    L111:
        return -10827526;
    L113:
        return -50384;
    L115:
        return -5287202;
    L117:
        return -53931;
    L119:
        return -13318311;
    L121:
        return -13586088;
    L123:
        return -16745729;
    L125:
        return -27392;
    L127:
        return -7434605;
    L6:
        if (r2.equals("xlsx") == false) goto L110;
        r1 = 34;
        goto L110
    L9:
        if (r2.equals("webp") == false) goto L110;
        r1 = 33;
        goto L110
    L12:
        if (r2.equals("webm") == false) goto L110;
        r1 = 32;
        goto L110
    L15:
        if (r2.equals("json") == false) goto L110;
        r1 = 31;
        goto L110
    L18:
        if (r2.equals("jpeg") == false) goto L110;
        r1 = 30;
        goto L110
    L21:
        if (r2.equals("java") == false) goto L110;
        r1 = 29;
        goto L110
    L24:
        if (r2.equals("html") == false) goto L110;
        r1 = 28;
        goto L110
    L27:
        if (r2.equals("flac") == false) goto L110;
        r1 = 27;
        goto L110
    L30:
        if (r2.equals("docx") == false) goto L110;
        r1 = 26;
        goto L110
    L33:
        if (r2.equals("zip") == false) goto L110;
        r1 = 25;
        goto L110
    L36:
        if (r2.equals("xml") == false) goto L110;
        r1 = 24;
        goto L110
    L39:
        if (r2.equals("xls") == false) goto L110;
        r1 = 23;
        goto L110
    L42:
        if (r2.equals("wav") == false) goto L110;
        r1 = 22;
        goto L110
    L45:
        if (r2.equals("txt") == false) goto L110;
        r1 = 21;
        goto L110
    L48:
        if (r2.equals("svg") == false) goto L110;
        r1 = 20;
        goto L110
    L51:
        if (r2.equals("rar") == false) goto L110;
        r1 = 19;
        goto L110
    L54:
        if (r2.equals("png") == false) goto L110;
        r1 = 18;
        goto L110
    L57:
        if (r2.equals("pdf") == false) goto L110;
        r1 = 17;
        goto L110
    L60:
        if (r2.equals("ogg") == false) goto L110;
        r1 = 16;
        goto L110
    L63:
        if (r2.equals("mov") == false) goto L110;
        r1 = 15;
        goto L110
    L66:
        if (r2.equals("mp4") == false) goto L110;
        r1 = 14;
        goto L110
    L69:
        if (r2.equals("mp3") == false) goto L110;
        r1 = 13;
        goto L110
    L72:
        if (r2.equals("mkv") == false) goto L110;
        r1 = 12;
        goto L110
    L75:
        if (r2.equals("m4a") == false) goto L110;
        r1 = 11;
        goto L110
    L78:
        if (r2.equals("jpg") == false) goto L110;
        r1 = 10;
        goto L110
    L81:
        if (r2.equals("jar") == false) goto L110;
        r1 = 9;
        goto L110
    L84:
        if (r2.equals("gif") == false) goto L110;
        r1 = 8;
        goto L110
    L87:
        if (r2.equals("doc") == false) goto L110;
        r1 = 7;
        goto L110
    L90:
        if (r2.equals("csv") == false) goto L110;
        r1 = 6;
        goto L110
    L93:
        if (r2.equals("apk") == false) goto L110;
        r1 = 5;
        goto L110
    L96:
        if (r2.equals("py") == false) goto L110;
        r1 = 4;
        goto L110
    L99:
        if (r2.equals("md") == false) goto L110;
        r1 = 3;
        goto L110
    L102:
        if (r2.equals("kt") == false) goto L110;
        r1 = 2;
        goto L110
    L105:
        if (r2.equals("js") == false) goto L110;
        r1 = 1;
        goto L110
    L108:
        if (r2.equals("7z") == false) goto L110;
        r1 = 0;
        goto L110
    }

    private static String archiveIcon(String r5) {
        StringBuilder r0 = new StringBuilder("<svg class=\"zipic\" viewBox=\"0 0 96 120\" xmlns=\"http://www.w3.org/2000/svg\"><defs><linearGradient id=\"zg\" x1=\"0\" y1=\"0\" x2=\"0\" y2=\"1\"><stop offset=\"0\" stop-color=\"#C9CBD1\"/><stop offset=\"1\" stop-color=\"#9A9DA6\"/></linearGradient></defs><path d=\"M12 1.5h50L94.5 34v74.5a10 10 0 0 1-10 10H12a10 10 0 0 1-10-10V11.5a10 10 0 0 1 10-10z\" style=\"fill:var(--card);stroke:var(--sep)\" stroke-width=\"1.5\"/><path d=\"M62 1.5V24a10 10 0 0 0 10 10h22.5\" style=\"fill:var(--fill);stroke:var(--sep)\" stroke-width=\"1.5\" stroke-linejoin=\"round\"/>");
        int r2 = 0;
    L4:
        if (r2 >= 8) goto L10;
        int r3 = (r2 * 7) + 2;
        r0.append("<rect x=\"");
        if ((r2 % 2) != 0) goto L8;
        int r4 = 41;
    L9:
        r0.append(r4);
        r0.append("\" y=\"");
        r0.append(r3);
        r0.append("\" width=\"7\" height=\"4.5\" rx=\"1\" fill=\"url(#zg)\"/>");
        r2 = r2 + 1;
        goto L4
    L8:
        r4 = 48;
        goto L9
    L10:
        r0.append("<rect x=\"39\" y=\"60\" width=\"18\" height=\"26\" rx=\"5\" fill=\"url(#zg)\"/><rect x=\"44.5\" y=\"70\" width=\"7\" height=\"10\" rx=\"2.5\" style=\"fill:var(--card)\"/><text x=\"48\" y=\"108\" text-anchor=\"middle\" font-family=\"-apple-system,system-ui,sans-serif\" font-size=\"13\" font-weight=\"700\" style=\"fill:var(--sec)\">");
        if (r5.length() <= 5) goto L13;
        r5 = r5.substring(0, 5);
    L13:
        r0.append(esc(r5));
        r0.append("</text></svg>");
        return r0.toString();
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r10v0 */
    /* JADX WARN: Type inference failed for: r10v1, types: [java.lang.String] */
    /* JADX WARN: Type inference failed for: r10v6 */
    /* JADX WARN: Type inference failed for: r3v10, types: [java.lang.String] */
    /* JADX WARN: Type inference failed for: r3v13 */
    /* JADX WARN: Type inference failed for: r3v15 */
    /* JADX WARN: Type inference failed for: r3v16 */
    /* JADX WARN: Type inference failed for: r3v17 */
    /* JADX WARN: Type inference failed for: r3v4 */
    /* JADX WARN: Type inference failed for: r3v5, types: [java.lang.Object] */
    /* JADX WARN: Type inference failed for: r3v6 */
    /* JADX WARN: Type inference failed for: r3v9 */
    private static String zipListing(File r20, String r21) throws Exception {
        StringBuilder r0 = new StringBuilder();
        TreeMap r1 = new TreeMap();
        ArrayList r2 = new ArrayList();
        ZipFile r3 = new ZipFile(r20);
        Enumeration<? extends ZipEntry> r4 = r3.entries();     // Catch: Throwable -> L54
        long r9 = 0;
        int r8 = 0;
    L4:
        String r12 = "";
        if (r4.hasMoreElements() == false) goto L20;
        ZipEntry r11 = r4.nextElement();     // Catch: Throwable -> L54
        if (r11.isDirectory() == true) goto L4;
        r8 = r8 + 1;     // Catch: Throwable -> L54
        long r14 = Math.max(0, r11.getSize());     // Catch: Throwable -> L54
        r9 = r9 + r14;     // Catch: Throwable -> L54
        String r13 = r11.getName();     // Catch: Throwable -> L54
        int r15 = r13.lastIndexOf(47);     // Catch: Throwable -> L54
        if (r15 <= 0) goto L12;
        r12 = r13.substring(0, r15);     // Catch: Throwable -> L54
    L12:
        long[] r16 = (long[]) r1.get(r12);     // Catch: Throwable -> L54
        if (r16 != null) goto L15;
        r1.put(r12, new long[]{1, r14});     // Catch: Throwable -> L54
    L17:
        if (r2.size() >= 3000) goto L4;
        r2.add(new String[]{r13, String.valueOf(r14)});     // Catch: Throwable -> L54
        goto L4
    L15:
        r16[0] = r16[0] + 1;     // Catch: Throwable -> L54
        r16[1] = r16[1] + r14;     // Catch: Throwable -> L54
        goto L17
    L20:
        r3.close();
        r0.append("<div class=\"hero\">");
        r0.append(archiveIcon(ext(r21).toUpperCase(Locale.ROOT)));
        r0.append("<h1>");
        r0.append(esc(r21));
        r0.append("</h1><p>");
        r0.append(r8);
        r0.append(' ');
        r0.append(esc(IosgramConfig.t("файлов, ", "files, ")));
        r0.append(esc(AndroidUtilities.formatFileSize(r9)));
        r0.append(esc(IosgramConfig.t(" после распаковки", " unpacked")));
        r0.append("</p></div><div class=\"grp\">");
        Collections.sort(r2, new IosgramQuickLookContent$$ExternalSyntheticLambda4());
        Iterator r5 = r2.iterator();
        ?? r6 = 0;
    L22:
        if (r5.hasNext() == false) goto L47;
        String[] r7 = (String[]) r5.next();
        String r10 = r7[0];
        int r17 = r10.lastIndexOf(47);
        if (r17 <= 0) goto L26;
        ?? r18 = r10.substring(0, r17);
    L27:
        boolean r19 = r18.equals(r6);
        ?? r22 = r6;
        if (r19 == true) goto L36;
        if (r6 == 0) goto L31;
        r0.append("</div>");
    L31:
        r0.append("<div class=\"hd\">");
        if (r18.isEmpty() == false) goto L34;
        ?? r23 = "/";
    L35:
        r0.append(esc(r23));
        r0.append("</div><div class=\"list\">");
        r22 = r18;
        goto L36
    L34:
        r23 = r18;
    L36:
        if (r17 < 0) goto L38;
        String r24 = r10.substring(r17 + 1);
    L39:
        String r25 = ext(r24);
        r0.append("<div class=\"row tap\" data-p=\"");
        r0.append(escAttr(r10));
        r0.append("\" onclick=\"Ql.openEntry(this.dataset.p)\">");
        if (r25.isEmpty() == false) goto L43;
        String r26 = "—";
    L46:
        r0.append(icon(r26, extColor(r25)));
        r0.append("<div class=\"tt\"><div class=\"nm\">");
        r0.append(esc(r24));
        r0.append("</div></div><div class=\"vl\">");
        r0.append(esc(AndroidUtilities.formatFileSize(Long.parseLong(r7[1]))));
        r0.append("</div><svg class=\"chev\" viewBox=\"0 0 8 13\"><path d=\"M1.5 1.5l5 5-5 5\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/></svg></div>");
        r6 = r22;
        goto L22
    L43:
        if (r25.length() <= 4) goto L45;
        r26 = r25.substring(0, 4).toUpperCase(Locale.ROOT);
        goto L46
    L45:
        r26 = r25.toUpperCase(Locale.ROOT);
        goto L46
    L38:
        r24 = r10;
        goto L39
    L26:
        r18 = "";
        goto L27
    L47:
        if (r6 == 0) goto L50;
        r0.append("</div>");
    L50:
        if (r8 <= r2.size()) goto L52;
        r0.append("<p class=\"note\">");
        r0.append(esc(IosgramConfig.t("Показаны первые 3000 файлов.", "The first 3000 files are shown.")));
        r0.append("</p>");
    L52:
        r0.append("</div>");
        return r0.toString();
    L54:
        th = move-exception;
        r3.close();     // Catch: Throwable -> L58
        throw th;
    L58:
        th = move-exception;
        th.addSuppressed(th);
        throw th;
    }

    static /* synthetic */ int lambda$zipListing$0(String[] r1, String[] r2) {
        return r1[0].compareToIgnoreCase(r2[0]);
    }

    private static Page apk(File r16, String r17, Page r18, String r19) throws Exception {
        StringBuilder r6 = new StringBuilder();
        PackageManager r8 = ApplicationLoader.applicationContext.getPackageManager();     // Catch: Throwable -> L49
        PackageInfo r9 = r8.getPackageArchiveInfo(r16.getAbsolutePath(), 4096);     // Catch: Throwable -> L49
        if (r9 != null) goto L6;
    L51:
        r6.append(zipListing(r16, r17));
        r18.html = frame(r19, r6.toString(), null);
        r18.javascript = true;
        return r18;
    L6:
        if (r9.applicationInfo == null) goto L51;
        ApplicationInfo r10 = r9.applicationInfo;     // Catch: Throwable -> L49
        r10.sourceDir = r16.getAbsolutePath();     // Catch: Throwable -> L49
        r10.publicSourceDir = r16.getAbsolutePath();     // Catch: Throwable -> L49
        CharSequence r11 = r10.loadLabel(r8);     // Catch: Throwable -> L49
        int r12 = 0;
        Drawable r13 = r10.loadIcon(r8);     // Catch: Throwable -> L12
        Bitmap r14 = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);     // Catch: Throwable -> L12
        Canvas r7 = new Canvas(r14);     // Catch: Throwable -> L12
        r13.setBounds(0, 0, 192, 192);     // Catch: Throwable -> L12
        r13.draw(r7);     // Catch: Throwable -> L12
        ByteArrayOutputStream r15 = new ByteArrayOutputStream();     // Catch: Throwable -> L12
        r14.compress(Bitmap.CompressFormat.PNG, 100, r15);     // Catch: Throwable -> L12
        String r5 = "data:image/png;base64," + Base64.encodeToString(r15.toByteArray(), 2);     // Catch: Throwable -> L12
        r14.recycle();     // Catch: Throwable -> L53
    L13:
        r6.append("<div class=\"hero\">");     // Catch: Throwable -> L49
        if (r5 == null) goto L16;
        r6.append("<img src=\"");     // Catch: Throwable -> L49
        r6.append(r5);     // Catch: Throwable -> L49
        r6.append("\" alt=\"\">");     // Catch: Throwable -> L49
    L16:
        r6.append("<h1>");     // Catch: Throwable -> L49
        r6.append(esc(String.valueOf(r11)));     // Catch: Throwable -> L49
        r6.append("</h1><p>");     // Catch: Throwable -> L49
        r6.append(esc(r9.packageName));     // Catch: Throwable -> L49
        r6.append("</p></div><div class=\"grp\"><div class=\"hd\">");     // Catch: Throwable -> L49
        r6.append(esc(IosgramConfig.t("Информация", "Information")));     // Catch: Throwable -> L49
        r6.append("</div><div class=\"list\">");     // Catch: Throwable -> L49
        String r20 = IosgramConfig.t("Версия", "Version");     // Catch: Throwable -> L49
        StringBuilder r21 = new StringBuilder();     // Catch: Throwable -> L49
        if (r9.versionName == null) goto L19;
        String r110 = r9.versionName;     // Catch: Throwable -> L49
    L20:
        r21.append(r110);     // Catch: Throwable -> L49
        r21.append(" (");     // Catch: Throwable -> L49
        if (Build.VERSION.SDK_INT < 28) goto L23;
        long r111 = IosFonts$$ExternalSyntheticApiModelOutline1.m(r9);     // Catch: Throwable -> L49
    L24:
        r21.append(r111);     // Catch: Throwable -> L49
        r21.append(")");     // Catch: Throwable -> L49
        infoRow(r6, r20, r21.toString());     // Catch: Throwable -> L49
        if (Build.VERSION.SDK_INT < 24) goto L27;
        infoRow(r6, IosgramConfig.t("Мин. Android API", "Min Android API"), String.valueOf(IosFonts$$ExternalSyntheticApiModelOutline1.m(r10)));     // Catch: Throwable -> L49
    L27:
        infoRow(r6, IosgramConfig.t("Целевой API", "Target API"), String.valueOf(r10.targetSdkVersion));     // Catch: Throwable -> L49
        infoRow(r6, IosgramConfig.t("Размер", "Size"), AndroidUtilities.formatFileSize(r16.length()));     // Catch: Throwable -> L49
    L38:
        infoRow(r6, IosgramConfig.t("Установлено", "Installed"), IosgramConfig.t("нет", "no"));     // Catch: Throwable -> L49
    L39:
        r6.append("</div>");     // Catch: Throwable -> L49
        if (r9.requestedPermissions != null) goto L42;
    L47:
        r6.append("</div>");     // Catch: Throwable -> L49
        goto L51
    L42:
        if (r9.requestedPermissions.length <= 0) goto L47;
        r6.append("<div class=\"hd\">");     // Catch: Throwable -> L49
        r6.append(esc(IosgramConfig.t("Разрешения", "Permissions")));     // Catch: Throwable -> L49
        r6.append(" (");     // Catch: Throwable -> L49
        r6.append(r9.requestedPermissions.length);     // Catch: Throwable -> L49
        r6.append(")</div><div class=\"list\">");     // Catch: Throwable -> L49
        String[] r0 = r9.requestedPermissions;     // Catch: Throwable -> L49
        int r2 = r0.length;     // Catch: Throwable -> L49
    L44:
        if (r12 >= r2) goto L46;
        String r3 = r0[r12];     // Catch: Throwable -> L49
        r6.append("<div class=\"row\"><div class=\"tt\"><div class=\"nm\">");     // Catch: Throwable -> L49
        r6.append(esc(r3.replaceFirst("^android\\.permission\\.", "")));     // Catch: Throwable -> L49
        r6.append("</div></div></div>");     // Catch: Throwable -> L49
        r12 = r12 + 1;     // Catch: Throwable -> L49
        goto L44
    L46:
        r6.append("</div>");     // Catch: Throwable -> L49
        goto L47
    L29:
        if (Build.VERSION.SDK_INT < 33) goto L31;
        PackageInfo r22 = IosFonts$$ExternalSyntheticApiModelOutline1.m(r8, r9.packageName, IosFonts$$ExternalSyntheticApiModelOutline1.m(0));     // Catch: Throwable -> L38
    L32:
        String r23 = IosgramConfig.t("Установлено", "Installed");     // Catch: Throwable -> L38
        if (r22.versionName == null) goto L35;
        String r24 = r22.versionName;     // Catch: Throwable -> L38
    L36:
        infoRow(r6, r23, r24);     // Catch: Throwable -> L38
    L35:
        r24 = "✓";
        goto L36
    L31:
        r22 = r8.getPackageInfo(r9.packageName, 0);     // Catch: Throwable -> L38
        goto L32
    L23:
        r111 = r9.versionCode;     // Catch: Throwable -> L49
        goto L24
    L19:
        r110 = "—";
    L12:
        r5 = null;
    L49:
        th = move-exception;
        FileLog.e(th);
        goto L51
    }

    private static void infoRow(StringBuilder r1, String r2, String r3) {
        r1.append("<div class=\"row\"><div class=\"tt\"><div class=\"nm\">");
        r1.append(esc(r2));
        r1.append("</div></div><div class=\"vl\">");
        r1.append(esc(r3));
        r1.append("</div></div>");
    }

    private static XmlPullParser parser(ZipFile r5, String r6) throws Exception {
        ZipEntry r7 = r5.getEntry(r6);
        if (r7 != null) goto L5;
        return null;
    L5:
        XmlPullParser r1 = Xml.newPullParser();
        r1.setFeature("http://xmlpull.org/v1/doc/features.html#process-namespaces", false);
        r1.setInput(new ByteArrayInputStream(readStream(r5.getInputStream(r7), 67108864)), null);
        return r1;
    }

    private static HashMap<String, String> rels(ZipFile r3, String r4) {
        HashMap<String, String> r0 = new HashMap();
        XmlPullParser r5 = parser(r3, r4);     // Catch: Throwable -> L16
        if (r5 == null) goto L15;
        int r6 = r5.getEventType();     // Catch: Throwable -> L16
    L7:
        if (r6 == 1) goto L15;
        if (r6 != 2) goto L13;
        if ("Relationship".equals(r5.getName()) == false) goto L13;
        r0.put(r5.getAttributeValue(null, "Id"), r5.getAttributeValue(null, "Target"));     // Catch: Throwable -> L16
    L13:
        r6 = r5.next();     // Catch: Throwable -> L16
    L15:
        return r0;
    L16:
        th = move-exception;
        FileLog.e(th);
        return r0;
    }

    private static String imageDataUri(ZipFile r7, String r8) {
        ZipEntry r2 = r7.getEntry(r8);     // Catch: Throwable -> L27
        if (r2 == null) goto L26;
        if (r2.getSize() > 6291456) goto L26;
        byte[] r9 = readStream(r7.getInputStream(r2), 6291456);     // Catch: Throwable -> L27
        String r10 = ext(r8);     // Catch: Throwable -> L27
        if (r10.equals("png") == false) goto L11;
        String r3 = "image/png";
    L21:
        if (r10.equals("emf") == true) goto L26;
        if (r10.equals("wmf") == true) goto L26;
        return "data:" + r3 + ";base64," + Base64.encodeToString(r9, 2);
    L11:
        if (r10.equals("gif") == false) goto L14;
        r3 = "image/gif";
        goto L21
    L14:
        if (r10.equals("svg") == false) goto L17;
        r3 = "image/svg+xml";
        goto L21
    L17:
        if (r10.equals("webp") == false) goto L19;
        r3 = "image/webp";
        goto L21
    L19:
        r3 = "image/jpeg";
    L26:
        return null;
    }

    private static String attr(XmlPullParser r2, String r3) {
        int r0 = 0;
    L4:
        if (r0 >= r2.getAttributeCount()) goto L10;
        if (r3.equals(r2.getAttributeName(r0)) == true) goto L8;
        r0 = r0 + 1;
        goto L4
    L8:
        return r2.getAttributeValue(r0);
    L10:
        return null;
    }

    private static Page docx(File r28, Page r29, String r30) throws Exception {
        StringBuilder r1 = new StringBuilder("<article class=\"doc\">");
        StringBuilder r2 = new StringBuilder();
        ZipFile r3 = new ZipFile(r28);
        HashMap<String, String> r4 = rels(r3, "word/_rels/document.xml.rels");     // Catch: Throwable -> L180
        XmlPullParser r5 = parser(r3, "word/document.xml");     // Catch: Throwable -> L180
        if (r5 == null) goto L178;
        StringBuilder r7 = new StringBuilder();     // Catch: Throwable -> L180
        StringBuilder r8 = new StringBuilder();     // Catch: Throwable -> L180
        int r9 = r5.getEventType();     // Catch: Throwable -> L180
        String r10 = "p";
        String r14 = "p";
        int r12 = 0;
        boolean r13 = false;
        boolean r15 = false;
        boolean r16 = false;
        boolean r17 = false;
        boolean r18 = false;
        boolean r19 = false;
    L8:
        if (r9 == 1) goto L178;
        String r6 = r5.getName();     // Catch: Throwable -> L180
        int r23 = r12;
        boolean r24 = r13;
        boolean r25 = r15;
        StringBuilder r26 = r2;
        if (r9 == 2) goto L14;
        String r27 = r10;
        if (r9 == 3) goto L126;
    L174:
        StringBuilder r11 = r26;
        String r20 = r27;
    L175:
        r12 = r23;
        r13 = r24;
        r15 = r25;
    L176:
        r9 = r5.next();     // Catch: Throwable -> L180
        r10 = r20;
        r2 = r11;
        goto L8
    L126:
        switch(r6.hashCode()) {
            case 116269: goto L154;
            case 116271: goto L140;
            case 3604562: goto L137;
            case 3604577: goto L134;
            case 111741499: goto L129;
            default: goto L174;
        };     // Catch: Throwable -> L180
    L129:
        if (r6.equals("w:tbl") == false) goto L174;
        r12 = r23 - 1;     // Catch: Throwable -> L180
        r1.append("</table></div>");     // Catch: Throwable -> L180
    L131:
        r13 = r24;
    L132:
        r15 = r25;
    L122:
        r11 = r26;
        r20 = r27;
        goto L176
    L134:
        if (r6.equals("w:tr") == false) goto L174;
        r1.append("</tr>");     // Catch: Throwable -> L180
        goto L174
    L137:
        if (r6.equals("w:tc") == false) goto L174;
        r1.append("</td>");     // Catch: Throwable -> L180
        goto L174
    L140:
        if (r6.equals("w:r") == false) goto L174;
        String r0 = r8.toString();     // Catch: Throwable -> L180
        if (r0.isEmpty() == true) goto L152;
        if (r25 == false) goto L145;
        r0 = "<b>" + r0 + "</b>";     // Catch: Throwable -> L180
    L145:
        if (r17 == false) goto L147;
        r0 = "<i>" + r0 + "</i>";     // Catch: Throwable -> L180
    L147:
        if (r18 == false) goto L149;
        r0 = "<u>" + r0 + "</u>";     // Catch: Throwable -> L180
    L149:
        if (r19 == false) goto L151;
        r0 = "<s>" + r0 + "</s>";     // Catch: Throwable -> L180
    L151:
        r7.append(r0);     // Catch: Throwable -> L180
    L152:
        r13 = false;
        r12 = r23;
        goto L132
    L154:
        if (r6.equals("w:p") == false) goto L174;
        String r21 = r7.toString();     // Catch: Throwable -> L180
        if (r23 <= 0) goto L161;
        r20 = r27;
        if (r14.equals(r20) == false) goto L162;
        String r22 = "div";
    L164:
        if (r16 == false) goto L167;
        r1.append("<ul style=\"margin:0 0 4px\"><li>");     // Catch: Throwable -> L180
        r1.append(r21);     // Catch: Throwable -> L180
        r1.append("</li></ul>");     // Catch: Throwable -> L180
    L173:
        r11 = r26;
        r11.append(r21.replaceAll("<[^>]+>", ""));     // Catch: Throwable -> L180
        r11.append('\n');     // Catch: Throwable -> L180
        goto L175
    L167:
        if (r21.isEmpty() == false) goto L172;
        if (r23 <= 0) goto L170;
        String r31 = "";
    L171:
        r1.append(r31);     // Catch: Throwable -> L180
        goto L173
    L170:
        r31 = "<p></p>";
        goto L171
    L172:
        r1.append('<');     // Catch: Throwable -> L180
        r1.append(r22);     // Catch: Throwable -> L180
        r1.append('>');     // Catch: Throwable -> L180
        r1.append(r21);     // Catch: Throwable -> L180
        r1.append("</");     // Catch: Throwable -> L180
        r1.append(r22);     // Catch: Throwable -> L180
        r1.append('>');     // Catch: Throwable -> L180
    L162:
        r22 = r14;
        goto L164
    L161:
        r20 = r27;
        goto L162
    L14:
        r27 = r10;
        switch(r6.hashCode()) {
            case -1461348758: goto L108;
            case 116255: goto L98;
            case 116262: goto L89;
            case 116269: goto L86;
            case 116271: goto L83;
            case 116273: goto L80;
            case 116274: goto L76;
            case 3604019: goto L72;
            case 3604562: goto L69;
            case 3604577: goto L66;
            case 4426597: goto L63;
            case 111741458: goto L59;
            case 111741499: goto L56;
            case 163330948: goto L22;
            case 279619605: goto L18;
            default: goto L121;
        };
    L121:
        r12 = r23;
        goto L131
    L18:
        if (r6.equals("w:strike") == false) goto L121;
        if (r24 == false) goto L121;
        r19 = !"0".equals(attr(r5, "w:val"));     // Catch: Throwable -> L180
        goto L121
    L22:
        if (r6.equals("w:pStyle") == false) goto L121;
        String r32 = attr(r5, "w:val");     // Catch: Throwable -> L180
        if (r32 == null) goto L121;
        String r33 = r32.toLowerCase(Locale.ROOT);     // Catch: Throwable -> L180
        if (r33.equals("title") == false) goto L28;
    L53:
        String r34 = "h1";
    L54:
        r14 = r34;
        goto L121
    L28:
        if (r33.contains("heading1") == true) goto L53;
        if (r33.equals("1") == true) goto L53;
        if (r33.contains("заголовок1") == true) goto L53;
        if (r33.contains("heading2") == false) goto L36;
    L52:
        r34 = "h2";
        goto L54
    L36:
        if (r33.equals("2") == true) goto L52;
        if (r33.contains("заголовок2") == true) goto L52;
        if (r33.equals("subtitle") == true) goto L52;
        if (r33.contains("heading3") == false) goto L44;
    L51:
        r34 = "h3";
        goto L54
    L44:
        if (r33.contains("заголовок3") == true) goto L51;
        if (r33.contains("heading") == false) goto L49;
        r34 = "h4";
        goto L54
    L49:
        if (r33.contains("quote") == false) goto L121;
        r34 = "blockquote";
        goto L54
    L56:
        if (r6.equals("w:tbl") == false) goto L121;
        r12 = r23 + 1;     // Catch: Throwable -> L180
        r1.append("<div class=\"tw\"><table>");     // Catch: Throwable -> L180
        goto L131
    L59:
        if (r6.equals("w:tab") == false) goto L121;
        if (r24 == false) goto L121;
        r8.append("&emsp;");     // Catch: Throwable -> L180
        goto L121
    L63:
        if (r6.equals("w:numPr") == false) goto L121;
        r16 = true;
        goto L121
    L66:
        if (r6.equals("w:tr") == false) goto L121;
        r1.append("<tr>");     // Catch: Throwable -> L180
        goto L121
    L69:
        if (r6.equals("w:tc") == false) goto L121;
        r1.append("<td>");     // Catch: Throwable -> L180
        goto L121
    L72:
        if (r6.equals("w:br") == false) goto L121;
        if (r24 == false) goto L121;
        r8.append("<br>");     // Catch: Throwable -> L180
        goto L121
    L76:
        if (r6.equals("w:u") == false) goto L121;
        if (r24 == false) goto L121;
        r18 = !"none".equals(attr(r5, "w:val"));     // Catch: Throwable -> L180
        goto L121
    L80:
        if (r6.equals("w:t") == false) goto L121;
        r8.append(esc(r5.nextText()));     // Catch: Throwable -> L180
        goto L121
    L83:
        if (r6.equals("w:r") == false) goto L121;
        r8.setLength(0);     // Catch: Throwable -> L180
        r15 = false;
        r17 = false;
        r18 = false;
        r19 = false;
        r13 = true;
        r12 = r23;
        goto L122
    L86:
        if (r6.equals("w:p") == false) goto L121;
        r7.setLength(0);     // Catch: Throwable -> L180
        r16 = false;
        r12 = r23;
        r13 = r24;
        r15 = r25;
        r14 = r27;
        goto L122
    L89:
        if (r6.equals("w:i") == false) goto L121;
        if (r24 == false) goto L121;
        if ("0".equals(attr(r5, "w:val")) == false) goto L94;
    L96:
        r17 = false;
        goto L121
    L94:
        if ("false".equals(attr(r5, "w:val")) == true) goto L96;
        r17 = true;
        goto L121
    L98:
        if (r6.equals("w:b") == false) goto L121;
        if (r24 == false) goto L121;
        if ("0".equals(attr(r5, "w:val")) == false) goto L103;
    L105:
        r15 = false;
    L106:
        r12 = r23;
        r13 = r24;
        goto L122
    L103:
        if ("false".equals(attr(r5, "w:val")) == true) goto L105;
        r15 = true;
        goto L106
    L108:
        if (r6.equals("a:blip") == false) goto L121;
        String r35 = attr(r5, "r:embed");     // Catch: Throwable -> L180
        if (r35 == null) goto L112;
        String r36 = r4.get(r35);     // Catch: Throwable -> L180
    L113:
        if (r36 == null) goto L121;
        if (r36.startsWith("/") == false) goto L117;
        String r37 = r36.substring(1);     // Catch: Throwable -> L180
    L118:
        String r38 = imageDataUri(r3, r37);     // Catch: Throwable -> L180
        if (r38 == null) goto L121;
        r7.append("<img src=\"");     // Catch: Throwable -> L180
        r7.append(r38);     // Catch: Throwable -> L180
        r7.append("\" alt=\"\">");     // Catch: Throwable -> L180
        goto L121
    L117:
        r37 = "word/" + r36;     // Catch: Throwable -> L180
        goto L118
    L112:
        r36 = null;
    L178:
        r3.close();
        r1.append("</article>");
        r29.plainText = unescape(r2.toString());
        r29.html = frame(r30 + ".doc p:empty{height:6px;margin:0}", r1.toString(), null);
        return r29;
    L180:
        th = move-exception;
        r3.close();     // Catch: Throwable -> L184
        throw th;
    L184:
        th = move-exception;
        th.addSuppressed(th);
        throw th;
    }

    private static String unescape(String r2) {
        return r2.replace("&lt;", "<").replace("&gt;", ">").replace("&emsp;", "\t").replace("&amp;", "&");
    }

    private static int colIndex(String r4) {
        int r0 = 0;
        int r1 = 0;
    L4:
        if (r0 >= r4.length()) goto L11;
        char r2 = r4.charAt(r0);
        if (r2 < 'A') goto L11;
        if (r2 > 'Z') goto L11;
        r1 = (r1 * 26) + (r2 - '@');
        r0 = r0 + 1;
    L11:
        return r1 - 1;
    }

    private static String colName(int r3) {
        StringBuilder r0 = new StringBuilder();
        int r4 = r3 + 1;
    L3:
        if (r4 <= 0) goto L6;
        int r5 = r4 - 1;
        r0.insert(0, (char) ((r5 % 26) + 65));
        r4 = r5 / 26;
        goto L3
    L6:
        return r0.toString();
    }

    private static Page xlsx(File r24, Page r25, String r26) throws Exception {
        StringBuilder r2 = new StringBuilder();
        StringBuilder r3 = new StringBuilder();
        ZipFile r4 = new ZipFile(r24);
        ArrayList r5 = new ArrayList();     // Catch: Throwable -> L167
        XmlPullParser r6 = parser(r4, "xl/sharedStrings.xml");     // Catch: Throwable -> L167
        int r9 = 2;
        int r11 = 1;
        if (r6 != null) goto L181;
    L26:
        HashMap<String, String> r7 = rels(r4, "xl/_rels/workbook.xml.rels");     // Catch: Throwable -> L167
        ArrayList r12 = new ArrayList();     // Catch: Throwable -> L167
        XmlPullParser r13 = parser(r4, "xl/workbook.xml");     // Catch: Throwable -> L167
        if (r13 == null) goto L43;
        int r14 = r13.getEventType();     // Catch: Throwable -> L65
    L29:
        if (r14 == 1) goto L43;
        if (r14 != 2) goto L40;
        if ("sheet".equals(r13.getName()) == false) goto L40;
        String r15 = r7.get(attr(r13, "r:id"));     // Catch: Throwable -> L65
        if (r15 == null) goto L40;
        String r16 = attr(r13, "name");     // Catch: Throwable -> L65
        if (r15.startsWith("/") == false) goto L38;
        String r10 = r15.substring(1);     // Catch: Throwable -> L65
    L39:
        r12.add(new String[]{r16, r10});     // Catch: Throwable -> L65
        goto L40
    L38:
        r10 = "xl/" + r15;     // Catch: Throwable -> L65
    L40:
        r14 = r13.next();     // Catch: Throwable -> L65
    L43:
        String r17 = "";
        int r18 = 0;
        if (r12.size() <= 1) goto L54;
        r2.append("<div class=\"tabs\">");     // Catch: Throwable -> L65
        int r8 = 0;
    L47:
        if (r8 >= r12.size()) goto L53;
        r2.append("<button class=\"");     // Catch: Throwable -> L65
        if (r8 != 0) goto L51;
        String r19 = "on";
    L52:
        r2.append(r19);     // Catch: Throwable -> L65
        r2.append("\" onclick=\"sh(");     // Catch: Throwable -> L65
        r2.append(r8);     // Catch: Throwable -> L65
        r2.append(",this)\">");     // Catch: Throwable -> L65
        r2.append(esc(((String[]) r12.get(r8))[0]));     // Catch: Throwable -> L65
        r2.append("</button>");     // Catch: Throwable -> L65
        r8 = r8 + 1;     // Catch: Throwable -> L65
        goto L47
    L51:
        r19 = "";
        goto L52
    L53:
        r2.append("</div>");     // Catch: Throwable -> L65
    L54:
        int r20 = 0;
    L56:
        if (r20 >= r12.size()) goto L165;
        XmlPullParser r110 = parser(r4, ((String[]) r12.get(r20))[r11]);     // Catch: Throwable -> L167
        r2.append("<div class=\"sheet\" id=\"s");     // Catch: Throwable -> L167
        r2.append(r20);     // Catch: Throwable -> L167
        r2.append("\"");     // Catch: Throwable -> L167
        if (r20 != 0) goto L60;
        String r111 = r17;
    L61:
        r2.append(r111);     // Catch: Throwable -> L167
        r2.append(">");     // Catch: Throwable -> L167
        if (r110 != null) goto L67;
        r2.append("</div>");     // Catch: Throwable -> L65
        ZipFile r21 = r4;
        ArrayList r112 = r5;
        String r113 = r17;
    L162:
        r20 = r20 + 1;
        r17 = r113;
        r5 = r112;
        r4 = r21;
        r9 = 2;
        r11 = 1;
        r18 = 0;
    L65:
        th = move-exception;
        Throwable r1 = th;
        r21 = r4;
    L179:
        r21.close();     // Catch: Throwable -> L172
        throw r1;
    L172:
        th = move-exception;
        r1.addSuppressed(th);
        throw r1;
    L67:
        TreeMap r114 = new TreeMap();     // Catch: Throwable -> L167
        int r115 = r18;
        StringBuilder r116 = null;
        String r117 = null;
        String r22 = null;
        int r118 = r110.getEventType();     // Catch: Throwable -> L167
        int r119 = r115;
    L69:
        if (r118 == r11) goto L133;
        if (r118 != r9) goto L95;
        String r120 = r110.getName();     // Catch: Throwable -> L167
        r21 = r4;
        if ("row".equals(r120) == false) goto L83;
        String r23 = attr(r110, "r");     // Catch: Throwable -> L163
        if (r23 == null) goto L78;
        int r27 = Integer.parseInt(r23);     // Catch: Throwable -> L163
    L80:
        if (r27 > 3000) goto L134;
        r119 = r27;
    L94:
        String r121 = r17;
        StringBuilder r28 = r116;
        r5 = r5;
    L132:
        r118 = r110.next();     // Catch: Throwable -> L163
        r17 = r121;
        r5 = r5;
        r9 = 2;
        r11 = 1;
        r116 = r28;
        r4 = r21;
    L134:
        r112 = r5;
        r113 = r17;
        int r29 = r115;
        r2.append("<div class=\"tw\" style=\"margin:8px 12px\"><table><tr><th></th>");     // Catch: Throwable -> L163
        int r30 = 0;
    L137:
        if (r30 > r29) goto L139;
        r2.append("<th style=\"text-align:center\">");     // Catch: Throwable -> L163
        r2.append(colName(r30));     // Catch: Throwable -> L163
        r2.append("</th>");     // Catch: Throwable -> L163
        r30 = r30 + 1;     // Catch: Throwable -> L163
        goto L137
    L139:
        r2.append("</tr>");     // Catch: Throwable -> L163
        Iterator r31 = r114.entrySet().iterator();     // Catch: Throwable -> L163
    L141:
        if (r31.hasNext() == false) goto L161;
        Map.Entry r122 = (Map.Entry) r31.next();     // Catch: Throwable -> L163
        r2.append("<tr><th style=\"color:var(--sec);font-weight:400\">");     // Catch: Throwable -> L163
        r2.append(r122.getKey());     // Catch: Throwable -> L163
        r2.append("</th>");     // Catch: Throwable -> L163
        int r123 = 0;
    L143:
        if (r123 > r29) goto L160;
        String r124 = (String) ((TreeMap) r122.getValue()).get(Integer.valueOf(r123));     // Catch: Throwable -> L163
        if (r124 != null) goto L147;
    L149:
        String r125 = "<td>";
    L150:
        r2.append(r125);     // Catch: Throwable -> L163
        if (r124 != null) goto L153;
        String r126 = r113;
    L154:
        r2.append(r126);     // Catch: Throwable -> L163
        r2.append("</td>");     // Catch: Throwable -> L163
        if (r124 == null) goto L157;
        r3.append(r124);     // Catch: Throwable -> L163
    L157:
        if (r123 >= r29) goto L159;
        r3.append('\t');     // Catch: Throwable -> L163
    L159:
        r123 = r123 + 1;     // Catch: Throwable -> L163
        goto L143
    L153:
        r126 = esc(r124);     // Catch: Throwable -> L163
        goto L154
    L147:
        if (r124.matches("-?[\\d.,]+") == false) goto L149;
        r125 = "<td style=\"text-align:right\">";
        goto L150
    L160:
        r3.append('\n');     // Catch: Throwable -> L163
        r2.append("</tr>");     // Catch: Throwable -> L163
        goto L141
    L161:
        r2.append("</table></div></div>");     // Catch: Throwable -> L163
        goto L162
    L78:
        r27 = r119 + 1;     // Catch: Throwable -> L163
    L163:
        th = th;
    L169:
        r1 = th;
        goto L179
    L83:
        if ("c".equals(r120) == false) goto L86;
        r22 = attr(r110, "r");     // Catch: Throwable -> L163
        r117 = attr(r110, "t");     // Catch: Throwable -> L163
        r116 = new StringBuilder();     // Catch: Throwable -> L163
        goto L94
    L86:
        if ("v".equals(r120) == false) goto L88;
    L90:
        StringBuilder r32 = r116;
        if (r32 == null) goto L93;
        r32.append(r110.nextText());     // Catch: Throwable -> L163
    L93:
        r116 = r32;
        goto L94
    L88:
        if ("t".equals(r120) == true) goto L90;
        r32 = r116;
        goto L93
    L95:
        r21 = r4;
        r28 = r116;
        if (r118 == 3) goto L98;
    L131:
        r5 = r5;
        r121 = r17;
        r115 = r115;
        r117 = r117;
        goto L132
    L98:
        if ("c".equals(r110.getName()) == false) goto L131;
        if (r28 == null) goto L131;
        String r33 = r28.toString();     // Catch: Throwable -> L163
        String r127 = r117;
        if ("s".equals(r127) == false) goto L106;
        r33 = (String) r5.get(Integer.parseInt(r33.trim()));     // Catch: Throwable -> L176
    L104:
        r121 = r17;
    L116:
        if (r22 == null) goto L118;
        int r34 = colIndex(r22);     // Catch: Throwable -> L163
    L119:
        if (r34 >= 0) goto L121;
    L129:
        r5 = r5;
        r115 = r115;
    L130:
        r117 = r127;
        r28 = null;
        goto L132
    L121:
        if (r34 >= 80) goto L129;
        if (r33.isEmpty() == true) goto L129;
        TreeMap r128 = (TreeMap) r114.get(Integer.valueOf(r119));     // Catch: Throwable -> L163
        if (r128 != null) goto L128;
        Integer r129 = Integer.valueOf(r119);     // Catch: Throwable -> L163
        TreeMap r35 = new TreeMap();     // Catch: Throwable -> L163
        r114.put(r129, r35);     // Catch: Throwable -> L163
        r128 = r35;
    L128:
        r128.put(Integer.valueOf(r34), r33);     // Catch: Throwable -> L163
        r115 = Math.max(r115, r34);     // Catch: Throwable -> L163
        goto L130
    L118:
        r34 = 0;
        goto L119
    L106:
        if ("b".equals(r127) == false) goto L112;
        if ("1".equals(r33) == false) goto L110;
        r33 = "TRUE";
        goto L104
    L110:
        r33 = "FALSE";
        goto L104
    L112:
        if (r33.matches("-?\\d+\\.\\d{6,}") == false) goto L104;
        r121 = r17;
        r33 = String.valueOf(Math.round(Double.parseDouble(r33) * 1000000.0d) / 1000000.0d);     // Catch: Throwable -> L175
        goto L116
    L133:
        r21 = r4;
        goto L134
    L60:
        r111 = " style=\"display:none\"";
        goto L61
    L165:
        r4.close();
        r25.plainText = r3.toString();
        r25.html = frame(r26, r2.toString(), "<script>function sh(i,btn){document.querySelectorAll('.sheet').forEach(function(s,k){s.style.display=k===i?'':'none'});document.querySelectorAll('.tabs button').forEach(function(x){x.classList.toggle('on',x===btn)})}</script>");
        r25.javascript = true;
        return r25;
    L181:
        int r130 = r6.getEventType();     // Catch: Throwable -> L65
        StringBuilder r131 = null;
    L8:
        if (r130 == 1) goto L26;
        if (r130 == 2) goto L12;
    L14:
        if (r130 == 2) goto L16;
    L19:
        if (r130 != 3) goto L24;
        if ("si".equals(r6.getName()) == false) goto L24;
        if (r131 == null) goto L24;
        r5.add(r131.toString());     // Catch: Throwable -> L65
        r131 = null;
    L24:
        r130 = r6.next();     // Catch: Throwable -> L65
        goto L8
    L16:
        if ("t".equals(r6.getName()) == false) goto L19;
        if (r131 == null) goto L19;
        r131.append(r6.nextText());     // Catch: Throwable -> L65
        goto L24
    L12:
        if ("si".equals(r6.getName()) == false) goto L14;
        r131 = new StringBuilder();     // Catch: Throwable -> L65
    L167:
        th = th;
        r21 = r4;
        goto L169
    }

    private static Page pptx(File r20, Page r21, String r22) throws Exception {
        StringBuilder r3 = new StringBuilder("<div style=\"padding-top:10px\">");
        StringBuilder r4 = new StringBuilder();
        ZipFile r5 = new ZipFile(r20);
        TreeMap r6 = new TreeMap();     // Catch: Throwable -> L84
        Enumeration<? extends ZipEntry> r7 = r5.entries();     // Catch: Throwable -> L84
        Pattern r8 = Pattern.compile("ppt/slides/slide(\\d+)\\.xml");     // Catch: Throwable -> L84
    L4:
        int r10 = 1;
        if (r7.hasMoreElements() == false) goto L9;
        Matcher r9 = r8.matcher(r7.nextElement().getName());     // Catch: Throwable -> L84
        if (r9.matches() == false) goto L4;
        r6.put(Integer.valueOf(Integer.parseInt(r9.group(1))), r9.group());     // Catch: Throwable -> L84
        goto L4
    L9:
        Iterator r11 = r6.entrySet().iterator();     // Catch: Throwable -> L84
    L10:
        if (r11.hasNext() == false) goto L82;
        Map.Entry r12 = (Map.Entry) r11.next();     // Catch: Throwable -> L84
        XmlPullParser r13 = parser(r5, (String) r12.getValue());     // Catch: Throwable -> L84
        if (r13 == null) goto L10;
        HashMap<String, String> r14 = rels(r5, "ppt/slides/_rels/slide" + r12.getKey() + ".xml.rels");     // Catch: Throwable -> L84
        ArrayList r15 = new ArrayList();     // Catch: Throwable -> L84
        int r16 = r13.getEventType();     // Catch: Throwable -> L84
        Iterator r17 = r11;
        String r18 = null;
        String r19 = null;
        StringBuilder r110 = null;
        boolean r111 = false;
    L16:
        if (r16 == r10) goto L62;
        String r112 = r13.getName();     // Catch: Throwable -> L84
        Map.Entry r113 = r12;
        String r114 = r19;
        if (r16 == 2) goto L21;
        if (r16 == 3) goto L50;
    L60:
        r19 = r114;
    L61:
        r16 = r13.next();     // Catch: Throwable -> L84
        r12 = r113;
        r10 = 1;
        goto L16
    L50:
        if ("a:p".equals(r112) == false) goto L60;
        if (r110 == null) goto L60;
        String r0 = r110.toString().trim();     // Catch: Throwable -> L84
        if (r0.isEmpty() == true) goto L58;
        if (r111 == false) goto L57;
        if (r114 != null) goto L57;
        r19 = r0;
    L59:
        r110 = null;
    L57:
        r15.add(r0);     // Catch: Throwable -> L84
    L58:
        r19 = r114;
        goto L59
    L21:
        if ("p:sp".equals(r112) == false) goto L24;
        r19 = r114;
        r111 = false;
        goto L61
    L24:
        if ("p:ph".equals(r112) == false) goto L32;
        String r1 = attr(r13, "type");     // Catch: Throwable -> L84
        if ("title".equals(r1) == false) goto L28;
    L30:
        r111 = true;
        goto L60
    L28:
        if ("ctrTitle".equals(r1) == true) goto L30;
        r111 = false;
        goto L60
    L32:
        if ("a:p".equals(r112) == false) goto L35;
        r110 = new StringBuilder();     // Catch: Throwable -> L84
        goto L60
    L35:
        if ("a:t".equals(r112) == false) goto L39;
        if (r110 == null) goto L39;
        r110.append(r13.nextText());     // Catch: Throwable -> L84
    L39:
        if ("a:blip".equals(r112) == false) goto L60;
        if (r18 != null) goto L60;
        String r2 = r14.get(attr(r13, "r:embed"));     // Catch: Throwable -> L84
        if (r2 == null) goto L60;
        if (r2.startsWith("../") == false) goto L46;
        StringBuilder r23 = new StringBuilder();     // Catch: Throwable -> L84
        r23.append("ppt/");     // Catch: Throwable -> L84
        r2 = r2.substring(3);     // Catch: Throwable -> L84
    L47:
        r23.append(r2);     // Catch: Throwable -> L84
        r18 = imageDataUri(r5, r23.toString());     // Catch: Throwable -> L84
        goto L60
    L46:
        r23 = new StringBuilder();     // Catch: Throwable -> L84
        r23.append("ppt/slides/");     // Catch: Throwable -> L84
        goto L47
    L62:
        Map.Entry r115 = r12;
        String r116 = r19;
        r3.append("<div class=\"slide\"><div class=\"n\">");     // Catch: Throwable -> L84
        r3.append(esc(IosgramConfig.t("Слайд ", "Slide ")));     // Catch: Throwable -> L84
        r3.append(r115.getKey());     // Catch: Throwable -> L84
        r3.append("</div>");     // Catch: Throwable -> L84
        if (r116 == null) goto L65;
        r3.append("<h2>");     // Catch: Throwable -> L84
        r3.append(esc(r116));     // Catch: Throwable -> L84
        r3.append("</h2>");     // Catch: Throwable -> L84
    L65:
        int r117 = 0;
    L67:
        if (r117 >= Math.min(14, r15.size())) goto L69;
        r3.append("<p>");     // Catch: Throwable -> L84
        r3.append(esc((String) r15.get(r117)));     // Catch: Throwable -> L84
        r3.append("</p>");     // Catch: Throwable -> L84
        r117 = r117 + 1;     // Catch: Throwable -> L84
        goto L67
    L69:
        if (r18 != null) goto L71;
    L73:
        r3.append("</div>");     // Catch: Throwable -> L84
        r4.append(IosgramConfig.t("Слайд ", "Slide "));     // Catch: Throwable -> L84
        r4.append(r115.getKey());     // Catch: Throwable -> L84
        r4.append('\n');     // Catch: Throwable -> L84
        if (r116 == null) goto L76;
        r4.append(r116);     // Catch: Throwable -> L84
        r4.append('\n');     // Catch: Throwable -> L84
    L76:
        Iterator r24 = r15.iterator();     // Catch: Throwable -> L84
    L78:
        if (r24.hasNext() == false) goto L80;
        r4.append((String) r24.next());     // Catch: Throwable -> L84
        r4.append('\n');     // Catch: Throwable -> L84
        goto L78
    L80:
        r4.append('\n');     // Catch: Throwable -> L84
        r11 = r17;
        r10 = 1;
        goto L10
    L71:
        if (r15.size() >= 6) goto L73;
        r3.append("<img src=\"");     // Catch: Throwable -> L84
        r3.append(r18);     // Catch: Throwable -> L84
        r3.append("\" style=\"max-height:40%;max-width:60%;object-fit:contain;margin-top:8px;border-radius:8px\" alt=\"\">");     // Catch: Throwable -> L84
        goto L73
    L82:
        r5.close();
        r3.append("</div>");
        r21.plainText = r4.toString();
        r21.html = frame(r22 + "body{background:var(--grouped)}.slide{aspect-ratio:auto;min-height:calc((100vw - 32px) * 9 / 16)}", r3.toString(), null);
        return r21;
    L84:
        th = move-exception;
        r5.close();     // Catch: Throwable -> L88
        throw th;
    L88:
        th = move-exception;
        th.addSuppressed(th);
        throw th;
    }

    private static Page odf(File r16, Page r17, String r18) throws Exception {
        StringBuilder r1 = new StringBuilder("<article class=\"doc\">");
        StringBuilder r2 = new StringBuilder();
        ZipFile r3 = new ZipFile(r16);
        XmlPullParser r4 = parser(r3, "content.xml");     // Catch: Throwable -> L95
        if (r4 == null) goto L93;
        int r5 = r4.getEventType();     // Catch: Throwable -> L95
    L7:
        if (r5 == 1) goto L93;
        String r7 = r4.getName();     // Catch: Throwable -> L95
        int r6 = 2;
        if (r5 != 2) goto L54;
        switch(r7.hashCode()) {
            case -1934654893: goto L51;
            case -1845514027: goto L48;
            case -1071975733: goto L45;
            case -1059317971: goto L42;
            case -1004403768: goto L39;
            case -877021861: goto L30;
            case -877021853: goto L27;
            case -877021850: goto L24;
            case -452658910: goto L21;
            case 112472837: goto L18;
            case 2044053167: goto L15;
            default: goto L91;
        };     // Catch: Throwable -> L95
    L91:
        r5 = r4.next();     // Catch: Throwable -> L95
        goto L7
    L15:
        if (r7.equals("table:table-row") == false) goto L91;
        r1.append("<tr>");     // Catch: Throwable -> L95
        goto L91
    L18:
        if (r7.equals("draw:page") == false) goto L91;
        r1.append("<div class=\"slide\">");     // Catch: Throwable -> L95
        goto L91
    L21:
        if (r7.equals("table:table") == false) goto L91;
        r1.append("<div class=\"tw\"><table>");     // Catch: Throwable -> L95
        goto L91
    L24:
        if (r7.equals("text:s") == false) goto L91;
        r1.append(' ');     // Catch: Throwable -> L95
        goto L91
    L27:
        if (r7.equals("text:p") == false) goto L91;
        r1.append("<p>");     // Catch: Throwable -> L95
        goto L91
    L30:
        if (r7.equals("text:h") == false) goto L91;
        String r8 = attr(r4, "text:outline-level");     // Catch: Throwable -> L95
        if (r8 != null) goto L34;
        r8 = "2";
    L34:
        String r9 = r8.replaceAll("\\D", "");     // Catch: Throwable -> L95
        r1.append("<h");     // Catch: Throwable -> L95
        if (r9.isEmpty() == true) goto L37;
        r6 = Integer.parseInt(r9);     // Catch: Throwable -> L95
    L37:
        r1.append(Math.min(6, Math.max(1, r6)));     // Catch: Throwable -> L95
        r1.append('>');     // Catch: Throwable -> L95
        goto L91
    L39:
        if (r7.equals("text:tab") == false) goto L91;
        r1.append("&emsp;");     // Catch: Throwable -> L95
        goto L91
    L42:
        if (r7.equals("table:table-cell") == false) goto L91;
        r1.append("<td>");     // Catch: Throwable -> L95
        goto L91
    L45:
        if (r7.equals("text:list") == false) goto L91;
        r1.append("<ul>");     // Catch: Throwable -> L95
        goto L91
    L48:
        if (r7.equals("text:list-item") == false) goto L91;
        r1.append("<li>");     // Catch: Throwable -> L95
        goto L91
    L51:
        if (r7.equals("text:line-break") == false) goto L91;
        r1.append("<br>");     // Catch: Throwable -> L95
        goto L91
    L54:
        if (r5 != 4) goto L63;
        String r10 = r4.getText();     // Catch: Throwable -> L95
        if (r10 == null) goto L91;
        if (r10.trim().isEmpty() == true) goto L60;
    L61:
        r1.append(esc(r10));     // Catch: Throwable -> L95
        r2.append(r10);     // Catch: Throwable -> L95
        goto L91
    L60:
        if (r10.equals(" ") == false) goto L91;
    L63:
        if (r5 != 3) goto L91;
        switch(r7.hashCode()) {
            case -1845514027: goto L89;
            case -1071975733: goto L86;
            case -1059317971: goto L83;
            case -877021861: goto L80;
            case -877021853: goto L77;
            case -452658910: goto L74;
            case 112472837: goto L71;
            case 2044053167: goto L68;
            default: goto L91;
        };     // Catch: Throwable -> L95
    L68:
        if (r7.equals("table:table-row") == false) goto L91;
        r1.append("</tr>");     // Catch: Throwable -> L95
        r2.append('\n');     // Catch: Throwable -> L95
        goto L91
    L71:
        if (r7.equals("draw:page") == false) goto L91;
        r1.append("</div>");     // Catch: Throwable -> L95
        goto L91
    L74:
        if (r7.equals("table:table") == false) goto L91;
        r1.append("</table></div>");     // Catch: Throwable -> L95
        goto L91
    L77:
        if (r7.equals("text:p") == false) goto L91;
        r1.append("</p>");     // Catch: Throwable -> L95
        r2.append('\n');     // Catch: Throwable -> L95
        goto L91
    L80:
        if (r7.equals("text:h") == false) goto L91;
        r1.append("</h2>");     // Catch: Throwable -> L95
        r2.append('\n');     // Catch: Throwable -> L95
        goto L91
    L83:
        if (r7.equals("table:table-cell") == false) goto L91;
        r1.append("</td>");     // Catch: Throwable -> L95
        r2.append('\t');     // Catch: Throwable -> L95
        goto L91
    L86:
        if (r7.equals("text:list") == false) goto L91;
        r1.append("</ul>");     // Catch: Throwable -> L95
        goto L91
    L89:
        if (r7.equals("text:list-item") == false) goto L91;
        r1.append("</li>");     // Catch: Throwable -> L95
    L93:
        r3.close();
        r1.append("</article>");
        String r11 = r1.toString().replaceAll("<h(\\d)>(.*?)</h2>", "<h$1>$2</h$1>");
        r17.plainText = r2.toString();
        r17.html = frame(r18, r11, null);
        return r17;
    L95:
        th = move-exception;
        r3.close();     // Catch: Throwable -> L99
        throw th;
    L99:
        th = move-exception;
        th.addSuppressed(th);
        throw th;
    }

    private static Page epub(File r16, Page r17, String r18) throws Exception {
        StringBuilder r1 = new StringBuilder("<article class=\"doc\" style=\"font-family:'New York',Georgia,serif;font-size:18px;line-height:1.6\">");
        StringBuilder r2 = new StringBuilder();
        ZipFile r3 = new ZipFile(r16);
        XmlPullParser r4 = parser(r3, "META-INF/container.xml");     // Catch: Throwable -> L54
        if (r4 == null) goto L13;
        int r8 = r4.getEventType();     // Catch: Throwable -> L54
        String r9 = null;
    L6:
        if (r8 == 1) goto L14;
        if (r9 != null) goto L14;
        if (r8 != 2) goto L12;
        if ("rootfile".equals(r4.getName()) == false) goto L12;
        r9 = attr(r4, "full-path");     // Catch: Throwable -> L54
    L12:
        r8 = r4.next();     // Catch: Throwable -> L54
    L14:
        if (r9 != null) goto L16;
    L52:
        r3.close();
        r1.append("</article>");
        r17.plainText = unescape(r2.toString());
        r17.html = frame(r18, r1.toString(), null);
        return r17;
    L16:
        int r10 = 0;
        if (r9.contains("/") == true) goto L19;
        String r5 = "";
    L21:
        HashMap r11 = new HashMap();     // Catch: Throwable -> L54
        ArrayList r12 = new ArrayList();     // Catch: Throwable -> L54
        XmlPullParser r13 = parser(r3, r9);     // Catch: Throwable -> L54
        int r14 = r13.getEventType();     // Catch: Throwable -> L54
        String r15 = null;
    L22:
        if (r14 == 1) goto L37;
        if (r14 != 2) goto L36;
        String r19 = r13.getName();     // Catch: Throwable -> L54
        if ("item".equals(r19) == false) goto L28;
        r11.put(attr(r13, "id"), attr(r13, "href"));     // Catch: Throwable -> L54
        goto L36
    L28:
        if ("itemref".equals(r19) == false) goto L31;
        r12.add(attr(r13, "idref"));     // Catch: Throwable -> L54
        goto L36
    L31:
        if ("dc:title".equals(r19) == false) goto L33;
    L34:
        if (r15 != null) goto L36;
        r15 = r13.nextText();     // Catch: Throwable -> L54
        goto L36
    L33:
        if ("title".equals(r19) == true) goto L34;
    L36:
        r14 = r13.next();     // Catch: Throwable -> L54
        goto L22
    L37:
        if (r15 == null) goto L39;
        r1.append("<h1 style=\"text-align:center\">");     // Catch: Throwable -> L54
        r1.append(esc(r15));     // Catch: Throwable -> L54
        r1.append("</h1>");     // Catch: Throwable -> L54
    L39:
        Pattern r6 = Pattern.compile("<body[^>]*>(.*)</body>", 34);     // Catch: Throwable -> L54
        Iterator r20 = r12.iterator();     // Catch: Throwable -> L54
    L40:
        if (r20.hasNext() == false) goto L52;
        String r110 = (String) r11.get((String) r20.next());     // Catch: Throwable -> L54
        if (r110 == null) goto L40;
        ZipEntry r111 = r3.getEntry(r5 + URLDecoder.decode(r110, "UTF-8"));     // Catch: Throwable -> L54
        if (r111 == null) goto L40;
        String r112 = decode(readStream(r3.getInputStream(r111), 8388608));     // Catch: Throwable -> L54
        Matcher r113 = r6.matcher(r112);     // Catch: Throwable -> L54
        if (r113.find() == false) goto L49;
        r112 = r113.group(1);     // Catch: Throwable -> L54
    L49:
        String r114 = r112.replaceAll("(?is)<script.*?</script>", "").replaceAll("(?is)<style.*?</style>", "").replaceAll("(?is)<(img|image|svg)[^>]*>", "").replaceAll("(?is)</svg>", "").replaceAll("(?i)\\son\\w+=\"[^\"]*\"", "").replaceAll("(?i)\\s(class|style|id)=\"[^\"]*\"", "").replaceAll("(?i)href=\"[^\"#][^\"]*\"", "href=\"#\"");     // Catch: Throwable -> L54
        r1.append("<section>");     // Catch: Throwable -> L54
        r1.append(r114);     // Catch: Throwable -> L54
        r1.append("</section><hr>");     // Catch: Throwable -> L54
        r2.append(r114.replaceAll("<[^>]+>", ""));     // Catch: Throwable -> L54
        r2.append('\n');     // Catch: Throwable -> L54
        r10 = r10 + 1;
        if (r10 <= 400) goto L40;
    L19:
        r5 = r9.substring(0, r9.lastIndexOf(47) + 1);     // Catch: Throwable -> L54
        goto L21
    L13:
        r9 = null;
    L54:
        th = move-exception;
        r3.close();     // Catch: Throwable -> L58
        throw th;
    L58:
        th = move-exception;
        th.addSuppressed(th);
        throw th;
    }

    private static String decodeRtfBytes(byte[] r2) {
        return new String(r2, StandardCharsets.ISO_8859_1);
    }

    static String rtfToText(String r17) {
        StringBuilder r1 = new StringBuilder();
        ByteArrayOutputStream r2 = new ByteArrayOutputStream();
        Charset r3 = Charset.forName("windows-1251");
        int r4 = r17.length();
        int r8 = 0;
        int r9 = 0;
        int r10 = -1;
        int r11 = 0;
        int r12 = 1;
    L3:
        if (r8 >= r4) goto L190;
        char r13 = r17.charAt(r8);
        if (r13 != '\\') goto L11;
        int r5 = r8 + 1;
        if (r5 >= r4) goto L11;
        if (r17.charAt(r5) != '\'') goto L11;
    L14:
        if (r13 != '{') goto L25;
        r9 = r9 + 1;
        int r6 = r8 + 2;
        if (r6 >= r4) goto L188;
        if (r17.charAt(r8 + 1) != '\\') goto L188;
        if (r17.charAt(r6) != '*') goto L188;
        if (r10 >= 0) goto L188;
        r10 = r9;
    L188:
        r8 = r8 + 1;
        goto L3
    L25:
        if (r13 != '}') goto L30;
        if (r10 != r9) goto L28;
        r10 = -1;
    L28:
        r9 = r9 - 1;
        goto L188
    L30:
        if (r13 != '\\') goto L181;
        int r7 = r8 + 1;
        if (r7 >= r4) goto L181;
        char r14 = r17.charAt(r7);
        if (r14 == '\\') goto L177;
        if (r14 == '{') goto L177;
        if (r14 == '}') goto L177;
        if (r14 != '\'') goto L47;
        int r15 = r8 + 3;
        if (r15 >= r4) goto L47;
        if (r11 <= 0) goto L43;
        r11 = r11 - 1;
    L46:
        r8 = r15;
        goto L188
    L43:
        if (r10 >= 0) goto L46;
        r2.write(Integer.parseInt(r17.substring(r8 + 2, r8 + 4), 16));     // Catch: Exception -> L195
    L47:
        int r16 = r7;
    L48:
        if (r16 >= r4) goto L52;
        if (Character.isLetter(r17.charAt(r16)) == false) goto L52;
        r16 = r16 + 1;
    L52:
        String r18 = r17.substring(r7, r16);
        if (r16 < r4) goto L55;
    L63:
        int r19 = r16;
    L64:
        String r20 = r17.substring(r16, r19);
        if (r19 < r4) goto L67;
    L69:
        r8 = r19 - 1;
        if (r18.isEmpty() == true) goto L188;
        r18.hashCode();
        switch(r18.hashCode()) {
            case -1723054592: goto L144;
            case -1377934078: goto L141;
            case -1299683270: goto L138;
            case -1298759749: goto L135;
            case -1268861541: goto L132;
            case -1221270899: goto L129;
            case -1205256720: goto L126;
            case -1095065200: goto L123;
            case -1092853852: goto L120;
            case -923290294: goto L117;
            case -680911601: goto L114;
            case -628805253: goto L111;
            case 117: goto L108;
            case 3726: goto L105;
            case 110753: goto L102;
            case 113114: goto L99;
            case 114581: goto L96;
            case 3049826: goto L93;
            case 3237038: goto L90;
            case 3321844: goto L87;
            case 3440682: goto L84;
            case 3526211: goto L81;
            case 158213710: goto L78;
            case 531737594: goto L75;
            default: goto L145;
        };
    L145:
        byte r21 = -1;
    L147:
        switch(r21) {
            case 0: goto L175;
            case 1: goto L173;
            case 2: goto L171;
            case 3: goto L169;
            case 4: goto L167;
            case 5: goto L167;
            case 6: goto L167;
            case 7: goto L165;
            case 8: goto L167;
            case 9: goto L163;
            case 10: goto L167;
            case 11: goto L167;
            case 12: goto L157;
            case 13: goto L197;
            case 14: goto L153;
            case 15: goto L153;
            case 16: goto L151;
            case 17: goto L151;
            case 18: goto L167;
            case 19: goto L153;
            case 20: goto L167;
            case 21: goto L153;
            case 22: goto L167;
            case 23: goto L149;
            default: goto L188;
        };
    L149:
        if (r10 >= 0) goto L188;
        r1.append(8220);
        goto L188
    L151:
        if (r10 >= 0) goto L188;
        r1.append('\t');
        goto L188
    L153:
        if (r10 >= 0) goto L188;
        r1.append('\n');
        goto L188
    L157:
        if (r10 < 0) goto L201;
    L162:
        r11 = r12;
        goto L188
    L201:
        int r22 = Integer.parseInt(r20);     // Catch: Exception -> L196
        if (r22 >= 0) goto L161;
        r22 = r22 + 65536;     // Catch: Exception -> L196
    L161:
        r1.append((char) r22);     // Catch: Exception -> L196
        goto L162
    L163:
        if (r10 >= 0) goto L188;
        r1.append(8217);
        goto L188
    L165:
        if (r10 >= 0) goto L188;
        r1.append(8216);
        goto L188
    L167:
        if (r10 >= 0) goto L188;
        r10 = r9;
        goto L188
    L169:
        if (r10 >= 0) goto L188;
        r1.append(8211);
        goto L188
    L171:
        if (r10 >= 0) goto L188;
        r1.append(8212);
        goto L188
    L173:
        if (r10 >= 0) goto L188;
        r1.append(8226);
        goto L188
    L175:
        if (r10 >= 0) goto L188;
        r1.append(8221);
        goto L188
    L197:
        r12 = Integer.parseInt(r20);     // Catch: Exception -> L194
        goto L188
    L75:
        if (r18.equals("ldblquote") == false) goto L145;
        r21 = 23;
        goto L147
    L78:
        if (r18.equals("stylesheet") == false) goto L145;
        r21 = 22;
        goto L147
    L81:
        if (r18.equals("sect") == false) goto L145;
        r21 = 21;
        goto L147
    L84:
        if (r18.equals("pict") == false) goto L145;
        r21 = 20;
        goto L147
    L87:
        if (r18.equals("line") == false) goto L145;
        r21 = 19;
        goto L147
    L90:
        if (r18.equals("info") == false) goto L145;
        r21 = 18;
        goto L147
    L93:
        if (r18.equals("cell") == false) goto L145;
        r21 = 17;
        goto L147
    L96:
        if (r18.equals("tab") == false) goto L145;
        r21 = 16;
        goto L147
    L99:
        if (r18.equals("row") == false) goto L145;
        r21 = 15;
        goto L147
    L102:
        if (r18.equals("par") == false) goto L145;
        r21 = 14;
        goto L147
    L105:
        if (r18.equals("uc") == false) goto L145;
        r21 = 13;
        goto L147
    L108:
        if (r18.equals("u") == false) goto L145;
        r21 = 12;
        goto L147
    L111:
        if (r18.equals("colortbl") == false) goto L145;
        r21 = 11;
        goto L147
    L114:
        if (r18.equals("fonttbl") == false) goto L145;
        r21 = 10;
        goto L147
    L117:
        if (r18.equals("rquote") == false) goto L145;
        r21 = 9;
        goto L147
    L120:
        if (r18.equals("listoverridetable") == false) goto L145;
        r21 = 8;
        goto L147
    L123:
        if (r18.equals("lquote") == false) goto L145;
        r21 = 7;
        goto L147
    L126:
        if (r18.equals("listtable") == false) goto L145;
        r21 = 6;
        goto L147
    L129:
        if (r18.equals("header") == false) goto L145;
        r21 = 5;
        goto L147
    L132:
        if (r18.equals("footer") == false) goto L145;
        r21 = 4;
        goto L147
    L135:
        if (r18.equals("endash") == false) goto L145;
        r21 = 3;
        goto L147
    L138:
        if (r18.equals("emdash") == false) goto L145;
        r21 = 2;
        goto L147
    L141:
        if (r18.equals("bullet") == false) goto L145;
        r21 = 1;
        goto L147
    L144:
        if (r18.equals("rdblquote") == false) goto L145;
        r21 = 0;
        goto L147
    L67:
        if (r17.charAt(r19) != ' ') goto L69;
        r19 = r19 + 1;
        goto L69
    L55:
        if (r17.charAt(r16) != '-') goto L57;
    L58:
        r19 = r16 + 1;
    L59:
        if (r19 >= r4) goto L64;
        if (Character.isDigit(r17.charAt(r19)) == false) goto L64;
        r19 = r19 + 1;
        goto L59
    L57:
        if (Character.isDigit(r17.charAt(r16)) == false) goto L63;
    L177:
        if (r10 >= 0) goto L179;
        r1.append(r14);
    L179:
        r8 = r7;
    L181:
        if (r13 == '\r') goto L188;
        if (r13 == '\n') goto L188;
        if (r11 <= 0) goto L186;
        r11 = r11 - 1;
        goto L188
    L186:
        if (r10 >= 0) goto L188;
        r1.append(r13);
    L11:
        if (r2.size() <= 0) goto L14;
        r1.append(new String(r2.toByteArray(), r3));
        r2.reset();
        goto L14
    L190:
        if (r2.size() <= 0) goto L193;
        r1.append(new String(r2.toByteArray(), r3));
    L193:
        return r1.toString().replaceAll("\n{3,}", "\n\n").trim();
    }

    private static Page font(File r6, String r7, Page r8, String r9) {
        if (ext(r7).equals("otf") == false) goto L5;
        String r0 = "opentype";
    L11:
        String r1 = "<style>@font-face{font-family:QLFont;src:url('" + fileUrl(r6) + "') format('" + r0 + "')}.fx{font-family:QLFont;padding:0 20px}.fx p{margin:0 0 14px;overflow-wrap:anywhere}.fx .lb{font:13px -apple-system,system-ui,sans-serif;color:var(--sec);margin:18px 0 4px}</style>";
        StringBuilder r2 = new StringBuilder("<div class=\"hero\"><div class=\"big\" style=\"font-family:QLFont;font-size:44px;align-items:center;padding:0\">Аа</div><h1>");
        r2.append(esc(r7));
        r2.append("</h1><p>");
        r2.append(esc(AndroidUtilities.formatFileSize(r6.length())));
        r2.append("</p></div><div class=\"fx\"><div class=\"lb\">ABC  АБВ  123</div><p style=\"font-size:26px\">ABCDEFGHIJKLMNOPQRSTUVWXYZ<br>abcdefghijklmnopqrstuvwxyz<br>АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ<br>абвгдеёжзийклмнопрстуфхцчшщъыьэюя<br>0123456789 !?&amp;@#%₽$€()[]{}</p>");
        int[] r10 = {12, 16, 20, 28, 40, 56};
        int r3 = 0;
    L12:
        if (r3 >= 6) goto L18;
        int r4 = r10[r3];
        r2.append("<div class=\"lb\">");
        r2.append(r4);
        r2.append(" pt</div><p style=\"font-size:");
        r2.append(r4);
        r2.append("px\">");
        if (IosgramConfig.isRussian() == false) goto L16;
        String r5 = "Съешь же ещё этих мягких французских булок, да выпей чаю.";
    L17:
        r2.append(esc(r5));
        r2.append("</p>");
        r3 = r3 + 1;
        goto L12
    L16:
        r5 = "The quick brown fox jumps over the lazy dog.";
        goto L17
    L18:
        r2.append("</div>");
        r8.html = frame(r9, r2.toString(), r1);
        r8.searchable = false;
        return r8;
    L5:
        String r11 = "woff";
        if (ext(r7).equals("woff") == true) goto L9;
        r11 = "woff2";
        if (ext(r7).equals("woff2") == true) goto L9;
        r0 = "truetype";
    L9:
        r0 = r11;
        goto L11
    }
}
