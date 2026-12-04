package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.MimeTypeMap;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme$;
import org.telegram.ui.ChatActivity$;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.ios.IosFonts$$ExternalSyntheticApiModelOutline1;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramQuickLook extends BaseFragment {
    public static final String KEY_OPENED = "quicklook_opened";
    private final File file;
    private final String mime;
    private IosgramViewerChrome.GlassButton moreButton;
    private final String name;
    private IosgramQuickLookContent.Page page;
    private ParcelFileDescriptor pdfFd;
    private DispatchQueue pdfQueue;
    private PdfRenderer pdfRenderer;
    private FrameLayout root;
    private LinearLayout searchBar;
    private TextView searchCount;
    private EditText searchField;
    private boolean searching;
    private RadialProgressView spinner;
    private FrameLayout topBar;
    private int type;
    private WebView webView;

    private class Bridge {
        final /* synthetic */ IosgramQuickLook this$0;

        public static /* synthetic */ void $r8$lambda$5V1kgmDT8g1EIPjd6FxC_D09yQE(Bridge r0, File r1) {
            r0.lambda$openEntry$1(r1);
        }

        /* JADX INFO: renamed from: $r8$lambda$AlIH7h6IuFgvQ-yPXg-gP1AkTko, reason: not valid java name */
        public static /* synthetic */ void m4018$r8$lambda$AlIH7h6IuFgvQyPXggP1AkTko(IosgramQuickLook r0) {
            IosgramQuickLook.m4016$$Nest$mopenWith(r0);
        }

        public static /* synthetic */ void $r8$lambda$DiNBoIErg7A6jnKr_vbrdGrDtSU(Bridge r0) {
            r0.lambda$openEntry$0();
        }

        public static /* synthetic */ void $r8$lambda$GTyE_2We9SOtfr2jhhtApGubNdA(Bridge r0, String r1) {
            r0.lambda$openEntry$2(r1);
        }

        public static /* synthetic */ void $r8$lambda$Ottjtib1EruqiLz3DYWfB0eKGLo(IosgramQuickLook r0) {
            IosgramQuickLook.m4017$$Nest$mshare(r0);
        }

        /* synthetic */ Bridge(IosgramQuickLook r1, IosgramQuickLookIA r2) {
            this(r1);
        }

        private Bridge(IosgramQuickLook r1) {
            this.this$0 = r1;
        }

        @JavascriptInterface
        public void openWith() {
            final IosgramQuickLook r1 = this.this$0;
            AndroidUtilities.runOnUIThread(new IosgramQuickLook$Bridge$$ExternalSyntheticLambda2(r1));
        }

        @JavascriptInterface
        public void share() {
            final IosgramQuickLook r1 = this.this$0;
            AndroidUtilities.runOnUIThread(new IosgramQuickLook$Bridge$$ExternalSyntheticLambda3(r1));
        }

        @JavascriptInterface
        public void openEntry(final String r3) {
            if (r3 != null) goto L4;
            return;
        L4:
            if (r3.contains("..") == true) goto L8;
            Utilities.globalQueue.postRunnable(new IosgramQuickLook$Bridge$$ExternalSyntheticLambda4(this, r3));
            return;
        }

        private /* synthetic */ void lambda$openEntry$2(String r10) {
            ZipFile r1 = new ZipFile(IosgramQuickLook.m4009$$Nest$fgetfile(this.this$0));     // Catch: Throwable -> L58
            ZipEntry r2 = r1.getEntry(r10);     // Catch: Throwable -> L52
            if (r2 != null) goto L7;
        L50:
            r1.close();     // Catch: Throwable -> L58
            return;
        L7:
            if (r2.isDirectory() == true) goto L50;
            if (r2.getSize() <= 314572800) goto L11;
            AndroidUtilities.runOnUIThread(new IosgramQuickLook$Bridge$$ExternalSyntheticLambda0(this));     // Catch: Throwable -> L52
            goto L50
        L11:
            File r4 = AndroidUtilities.getCacheDir();     // Catch: Throwable -> L52
            StringBuilder r5 = new StringBuilder("iosgram_zip/");     // Catch: Throwable -> L52
            r5.append(Math.abs((IosgramQuickLook.m4009$$Nest$fgetfile(this.this$0).getAbsolutePath() + IosgramQuickLook.m4009$$Nest$fgetfile(this.this$0).length() + IosgramQuickLook.m4009$$Nest$fgetfile(this.this$0).lastModified()).hashCode()));     // Catch: Throwable -> L52
            File r3 = new File(r4, r5.toString());     // Catch: Throwable -> L52
            String r0 = r10.substring(Math.max(r10.lastIndexOf(47), r10.lastIndexOf(92)) + 1).replaceAll("[\\\\/:*?\"<>|]", "_");     // Catch: Throwable -> L52
            if (r0.isEmpty() == false) goto L14;
        L17:
            r0 = "file";
        L18:
            final File r6 = new File(new File(r3, String.valueOf(Math.abs(r10.hashCode()))), r0);     // Catch: Throwable -> L52
            if (r6.getCanonicalPath().startsWith(r3.getCanonicalPath() + File.separator) == false) goto L50;
            if (r6.exists() == true) goto L23;
        L24:
            r6.getParentFile().mkdirs();     // Catch: Throwable -> L52
            InputStream r11 = r1.getInputStream(r2);     // Catch: Throwable -> L52
            FileOutputStream r7 = new FileOutputStream(r6);     // Catch: Throwable -> L43
            byte[] r8 = new byte[65536];     // Catch: Throwable -> L37
        L28:
            int r9 = r11.read(r8);     // Catch: Throwable -> L37
            if (r9 <= 0) goto L32;
            r7.write(r8, 0, r9);     // Catch: Throwable -> L37
        L32:
            r7.close();     // Catch: Throwable -> L43
            if (r11 == null) goto L35;
            r11.close();     // Catch: Throwable -> L52
        L35:
            r1.close();     // Catch: Throwable -> L58
        L60:
            AndroidUtilities.runOnUIThread(new IosgramQuickLook$Bridge$$ExternalSyntheticLambda1(this, r6));
            return;
        L37:
            th = move-exception;
            r7.close();     // Catch: Throwable -> L40
        L42:
            throw th;     // Catch: Throwable -> L43
        L40:
            th = move-exception;
            th.addSuppressed(th);     // Catch: Throwable -> L43
        L43:
            th = move-exception;
            if (r11 != null) goto L66;
        L49:
            throw th;     // Catch: Throwable -> L52
        L66:
            r11.close();     // Catch: Throwable -> L47
        L47:
            th = move-exception;
            th.addSuppressed(th);     // Catch: Throwable -> L52
            goto L49
        L23:
            if (r6.length() == r2.getSize()) goto L35;
        L14:
            if (".".equals(r0) == true) goto L17;
            if ("..".equals(r0) == false) goto L18;
        L52:
            th = move-exception;
            r1.close();     // Catch: Throwable -> L55
        L57:
            throw th;     // Catch: Throwable -> L58
        L55:
            th = move-exception;
            th.addSuppressed(th);     // Catch: Throwable -> L58
        L58:
            th = move-exception;
            FileLog.e(th);
            r6 = null;
            goto L60
        }

        private /* synthetic */ void lambda$openEntry$0() {
            BulletinFactory.of(this.this$0).createSimpleBulletin(R$raw.error, IosgramConfig.t("Файл слишком большой для просмотра", "The file is too large to preview")).show();
        }

        private /* synthetic */ void lambda$openEntry$1(File r4) {
            IosgramQuickLook r3 = this.this$0;
            if (r4 != null) goto L6;
            BulletinFactory.of(r3).createSimpleBulletin(R$raw.error, IosgramConfig.t("Не удалось распаковать файл", "Couldn't unpack the file")).show();
            return;
        L6:
            r3.presentFragment(new IosgramQuickLook(r4, r4.getName(), null));
        }
    }

    private class PdfBridge {
        final /* synthetic */ IosgramQuickLook this$0;

        /* JADX INFO: renamed from: $r8$lambda$1-Cmtc18BinymBipYbbZ2NolEJM, reason: not valid java name */
        public static /* synthetic */ void m4019$r8$lambda$1Cmtc18BinymBipYbbZ2NolEJM(PdfBridge r0, int r1) {
            r0.lambda$render$1(r1);
        }

        public static /* synthetic */ void $r8$lambda$IyFdGGTG9yCkL8TiN53AHelO5tA(PdfBridge r0, int r1, String r2) {
            r0.lambda$render$0(r1, r2);
        }

        /* synthetic */ PdfBridge(IosgramQuickLook r1, IosgramQuickLookIA r2) {
            this(r1);
        }

        private PdfBridge(IosgramQuickLook r1) {
            this.this$0 = r1;
        }

        @JavascriptInterface
        public void render(final int r3) {
            if (IosgramQuickLook.m4010$$Nest$fgetpdfQueue(this.this$0) != null) goto L5;
            return;
        L5:
            IosgramQuickLook.m4010$$Nest$fgetpdfQueue(this.this$0).postRunnable(new IosgramQuickLook$PdfBridge$$ExternalSyntheticLambda0(this, r3));
        }

        private /* synthetic */ void lambda$render$1(final int r7) {
            if (IosgramQuickLook.m4011$$Nest$fgetpdfRenderer(this.this$0) == null) goto L29;
            if (r7 >= 0) goto L6;
            return;
        L6:
            if (r7 >= IosgramQuickLook.m4011$$Nest$fgetpdfRenderer(this.this$0).getPageCount()) goto L31;
            File r0 = new File(AndroidUtilities.getCacheDir(), "iosgram_pdf");     // Catch: Throwable -> L21
            r0.mkdirs();     // Catch: Throwable -> L21
            StringBuilder r2 = new StringBuilder();     // Catch: Throwable -> L21
            r2.append(Math.abs((IosgramQuickLook.m4009$$Nest$fgetfile(this.this$0).getAbsolutePath() + IosgramQuickLook.m4009$$Nest$fgetfile(this.this$0).length() + IosgramQuickLook.m4009$$Nest$fgetfile(this.this$0).lastModified()).hashCode()));     // Catch: Throwable -> L21
            r2.append("_");     // Catch: Throwable -> L21
            r2.append(r7);     // Catch: Throwable -> L21
            r2.append(".jpg");     // Catch: Throwable -> L21
            File r1 = new File(r0, r2.toString());     // Catch: Throwable -> L21
            if (r1.exists() == true) goto L19;
            PdfRenderer.Page r3 = IosgramQuickLook.m4011$$Nest$fgetpdfRenderer(this.this$0).openPage(r7);     // Catch: Throwable -> L21
            int r4 = Math.min(1700, Math.round(AndroidUtilities.displaySize.x * 1.6f));     // Catch: Throwable -> L21
            Bitmap r5 = Bitmap.createBitmap(r4, Math.min(Math.max(1, Math.round((r3.getHeight() * r4) / Math.max(1, r3.getWidth()))), r4 * 6), Bitmap.Config.ARGB_8888);     // Catch: Throwable -> L21
            new Canvas(r5).drawColor(-1);     // Catch: Throwable -> L21
            r3.render(r5, null, null, 1);     // Catch: Throwable -> L21
            r3.close();     // Catch: Throwable -> L21
            FileOutputStream r6 = new FileOutputStream(r1);     // Catch: Throwable -> L21
            r5.compress(Bitmap.CompressFormat.JPEG, 86, r6);     // Catch: Throwable -> L13
            r6.close();     // Catch: Throwable -> L21
            r5.recycle();     // Catch: Throwable -> L21
            goto L19
        L13:
            th = move-exception;
            r6.close();     // Catch: Throwable -> L16
        L18:
            throw th;     // Catch: Throwable -> L21
        L16:
            th = move-exception;
            th.addSuppressed(th);     // Catch: Throwable -> L21
        L19:
            final String r8 = Uri.fromFile(r1).toString();     // Catch: Throwable -> L21
            AndroidUtilities.runOnUIThread(new IosgramQuickLook$PdfBridge$$ExternalSyntheticLambda1(this, r7, r8));     // Catch: Throwable -> L21
            return;
        L21:
            th = move-exception;
            FileLog.e(th);
            return;
        L31:
            return;
        }

        private /* synthetic */ void lambda$render$0(int r3, String r4) {
            if (IosgramQuickLook.m4014$$Nest$fgetwebView(this.this$0) == null) goto L6;
            IosgramQuickLook.m4014$$Nest$fgetwebView(this.this$0).evaluateJavascript("setPage(" + r3 + ",'" + r4.replace("'", "\\'") + "')", null);
            return;
        }
    }

    public static /* synthetic */ boolean $r8$lambda$1gFSfehN1MHluGUiM_MqDuVOmmQ(IosgramQuickLook r0, TextView r1, int r2, KeyEvent r3) {
        return r0.lambda$buildTopBar$5(r1, r2, r3);
    }

    /* JADX INFO: renamed from: $r8$lambda$6lznBgTFpxr7XTm42PwQ0-0A-AY, reason: not valid java name */
    public static /* synthetic */ void m4005$r8$lambda$6lznBgTFpxr7XTm42PwQ00AAY(IosgramQuickLook r0, View r1) {
        r0.lambda$buildTopBar$3(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$AlIH7h6IuFgvQ-yPXg-gP1AkTko, reason: not valid java name */
    public static /* synthetic */ void m4006$r8$lambda$AlIH7h6IuFgvQyPXggP1AkTko(IosgramQuickLook r0) {
        r0.openWith();
    }

    public static /* synthetic */ void $r8$lambda$FLVJ3mPnyYhXtOfDc8mnyg59HKc(IosgramQuickLook r0, IosgramQuickLookContent.Page r1) {
        r0.lambda$load$9(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$H9FmVrCetEi6ULRgowWAmydNL-A, reason: not valid java name */
    public static /* synthetic */ void m4007$r8$lambda$H9FmVrCetEi6ULRgowWAmydNLA(IosgramQuickLook r0, String r1, boolean r2) {
        r0.lambda$load$10(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$L_x7k1QKPyBWrnFga7cdl_xmf8A(IosgramQuickLook r0, Uri r1) {
        r0.lambda$saveToDownloads$13(r1);
    }

    public static /* synthetic */ void $r8$lambda$Ottjtib1EruqiLz3DYWfB0eKGLo(IosgramQuickLook r0) {
        r0.share();
    }

    public static /* synthetic */ void $r8$lambda$RBDF1DMce8RL2V4PGTelAnoekew(IosgramQuickLook r0, View r1) {
        r0.lambda$buildTopBar$4(r1);
    }

    public static /* synthetic */ void $r8$lambda$RvdX4dLAtmJPI6gbnQf_TGW6pOA(IosgramQuickLook r0, View r1) {
        r0.lambda$buildTopBar$6(r1);
    }

    public static /* synthetic */ void $r8$lambda$UTJu_SXHsF1QtDqNxDT9X7Kt14Y(IosgramQuickLook r0, IosgramQuickLookContent.Page r1) {
        r0.lambda$show$11(r1);
    }

    public static /* synthetic */ WindowInsets $r8$lambda$drRNw80dILPF4z3H4lzHXqpBUQ8(IosgramQuickLook r0, View r1, WindowInsets r2) {
        return r0.lambda$createView$2(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$lb9Ga7XJtl_aoNxnEXt7dNQB0qs(IosgramQuickLook r0, int r1, int r2, boolean r3) {
        r0.lambda$createView$1(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$qEgTm0vOsisLdNNSRsHA83PD5HQ(IosgramQuickLook r0) {
        r0.saveToDownloads();
    }

    public static /* synthetic */ void $r8$lambda$sAq1fpRaots34mSijNUzLhIEKRI(IosgramQuickLook r0, View r1) {
        r0.lambda$buildTopBar$7(r1);
    }

    public static /* synthetic */ void $r8$lambda$stIwXmfwJRgTCqfu08nSynaQCLM(IosgramQuickLook r0, View r1) {
        r0.lambda$buildTopBar$8(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$t6mlB_kelzYHqoCt-eieA7AMBBU, reason: not valid java name */
    public static /* synthetic */ void m4008$r8$lambda$t6mlB_kelzYHqoCteieA7AMBBU(IosgramQuickLook r0) {
        r0.lambda$showMenu$12();
    }

    public static /* synthetic */ void $r8$lambda$tNyjEb9skh0gqicDkZ0JFxHWlxg(IosgramQuickLook r0) {
        r0.openSearch();
    }

    public static /* synthetic */ void $r8$lambda$wqatn0vgn4Qnv1pXnQfGyGqef18(IosgramQuickLook r0, DispatchQueue r1) {
        r0.lambda$onFragmentDestroy$0(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetfile, reason: not valid java name */
    static /* bridge */ /* synthetic */ File m4009$$Nest$fgetfile(IosgramQuickLook r0) {
        return r0.file;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetpdfQueue, reason: not valid java name */
    static /* bridge */ /* synthetic */ DispatchQueue m4010$$Nest$fgetpdfQueue(IosgramQuickLook r0) {
        return r0.pdfQueue;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetpdfRenderer, reason: not valid java name */
    static /* bridge */ /* synthetic */ PdfRenderer m4011$$Nest$fgetpdfRenderer(IosgramQuickLook r0) {
        return r0.pdfRenderer;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetsearchCount, reason: not valid java name */
    static /* bridge */ /* synthetic */ TextView m4012$$Nest$fgetsearchCount(IosgramQuickLook r0) {
        return r0.searchCount;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetspinner, reason: not valid java name */
    static /* bridge */ /* synthetic */ RadialProgressView m4013$$Nest$fgetspinner(IosgramQuickLook r0) {
        return r0.spinner;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetwebView, reason: not valid java name */
    static /* bridge */ /* synthetic */ WebView m4014$$Nest$fgetwebView(IosgramQuickLook r0) {
        return r0.webView;
    }

    /* JADX INFO: renamed from: -$$Nest$mhandleUrl, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m4015$$Nest$mhandleUrl(IosgramQuickLook r0, Uri r1) {
        return r0.handleUrl(r1);
    }

    /* JADX INFO: renamed from: -$$Nest$mopenWith, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4016$$Nest$mopenWith(IosgramQuickLook r0) {
        r0.openWith();
    }

    /* JADX INFO: renamed from: -$$Nest$mshare, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4017$$Nest$mshare(IosgramQuickLook r0) {
        r0.share();
    }

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    public boolean isSwipeBackEnabled(MotionEvent r1) {
        return false;
    }

    public static boolean open(File r4, String r5, String r6) {
        if (r4 != null) goto L5;
    L12:
        return false;
    L5:
        if (r4.exists() == false) goto L12;
        BaseFragment r1 = LaunchActivity.getLastFragment();
        if (r1 == null) goto L12;
        if (r1.getParentActivity() == null) goto L12;
        IosgramConfig.prefs().edit().putBoolean("quicklook_opened", true).apply();
        return r1.presentFragment(new IosgramQuickLook(r4, r5, r6));
    }

    public static boolean handlesExternally(File r2, String r3, String r4) {
        if (r2 != null) goto L5;
    L12:
        return false;
    L5:
        if (r2.exists() == false) goto L12;
        int r5 = IosgramQuickLookContent.detect(r2, r3, r4);
        if (r5 == 0) goto L12;
        if (r5 == 13) goto L12;
        return true;
    }

    public IosgramQuickLook(File r2, String r3, String r4) {
        this.file = r2;
        if (TextUtils.isEmpty(r3) == false) goto L5;
        r3 = r2.getName();
    L5:
        this.name = r3;
        this.mime = r4;
    }

    public boolean isLightStatusBar() {
        return !IosgramViewerChrome.dark();
    }

    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        WebView r0 = this.webView;
        if (r0 != null) goto L11;
    L6:
        final DispatchQueue r1 = this.pdfQueue;
        if (r1 == null) goto L13;
        r1.postRunnable(new IosgramQuickLook$$ExternalSyntheticLambda4(this, r1));
        return;
    L13:
        return;
    L11:
        r0.stopLoading();     // Catch: Throwable -> L10
        ((ViewGroup) this.webView.getParent()).removeView(this.webView);     // Catch: Throwable -> L10
        this.webView.destroy();     // Catch: Throwable -> L10
    L5:
        this.webView = null;
        goto L6
    }

    private /* synthetic */ void lambda$onFragmentDestroy$0(DispatchQueue r2) {
        PdfRenderer r0 = this.pdfRenderer;     // Catch: Throwable -> L10
        if (r0 == null) goto L5;
        r0.close();     // Catch: Throwable -> L10
    L5:
        ParcelFileDescriptor r1 = this.pdfFd;     // Catch: Throwable -> L10
        if (r1 == null) goto L8;
        r1.close();     // Catch: Throwable -> L10
    L8:
        r2.recycle();
    }

    public View createView(Context r5) {
        this.actionBar.setAddToContainer(false);
        FrameLayout r0 = new FrameLayout(r5);
        this.root = r0;
        r0.setBackgroundColor(IosgramViewerChrome.background());
        this.fragmentView = this.root;
        WebView r1 = new WebView(r5);
        this.webView = r1;
        r1.setBackgroundColor(IosgramViewerChrome.background());
        WebSettings r2 = this.webView.getSettings();
        r2.setAllowFileAccess(false);
        r2.setAllowContentAccess(false);
        r2.setAllowFileAccessFromFileURLs(false);
        r2.setAllowUniversalAccessFromFileURLs(false);
        r2.setDomStorageEnabled(true);
        r2.setBuiltInZoomControls(true);
        r2.setDisplayZoomControls(false);
        r2.setMediaPlaybackRequiresUserGesture(false);
        r2.setTextZoom(100);
        this.webView.setWebViewClient(new AnonymousClass1(this));
        this.webView.setFindListener(new IosgramQuickLook$$ExternalSyntheticLambda2(this));
        IosgramQuickLookIA r3 = null;
        this.webView.addJavascriptInterface(new Bridge(this, r3), "Ql");
        this.webView.addJavascriptInterface(new PdfBridge(this, r3), "Pdf");
        this.root.addView(this.webView, LayoutHelper.createFrame(-1, -1.0f));
        RadialProgressView r4 = new RadialProgressView(r5);
        this.spinner = r4;
        r4.setSize(AndroidUtilities.dp(28.0f));
        this.spinner.setProgressColor(IosgramViewerChrome.secondary());
        this.root.addView(this.spinner, LayoutHelper.createFrame(44, 44, 17));
        buildTopBar(r5);
        this.root.setOnApplyWindowInsetsListener(new IosgramQuickLook$$ExternalSyntheticLambda3(this));
        load();
        return this.root;
    }

    private /* synthetic */ void lambda$createView$1(int r3, int r4, boolean r5) {
        if (this.searchCount != null) goto L5;
        return;
    L5:
        EditText r0 = this.searchField;
        String r1 = "";
        if (r0 != null) goto L8;
    L11:
        TextView r2 = this.searchCount;
        if (r4 != 0) goto L17;
        if (r5 == false) goto L15;
        r1 = IosgramConfig.t("нет", "none");
    L15:
        r2.setText(r1);
        return;
    L17:
        r2.setText((r3 + 1) + IosgramConfig.t(" из ", " of ") + r4);
        return;
    L8:
        if (r0.getText().length() != 0) goto L11;
        this.searchCount.setText("");
    }

    private /* synthetic */ WindowInsets lambda$createView$2(View r7, WindowInsets r8) {
        if (Build.VERSION.SDK_INT < 30) goto L5;
        Insets r9 = ChatActivity$.ExternalSyntheticApiModelOutline0.m(r8, IosFonts$$ExternalSyntheticApiModelOutline1.m$1() | IosFonts$$ExternalSyntheticApiModelOutline1.m$2());
        int r0 = ChatActivity$.ExternalSyntheticApiModelOutline0.m(r9);
        int r1 = Theme$.ExternalSyntheticApiModelOutline0.m$2(r9);
        int r2 = Theme$.ExternalSyntheticApiModelOutline0.m(r9);
        int r10 = Theme$.ExternalSyntheticApiModelOutline0.m$1(r9);
    L6:
        FrameLayout r3 = this.topBar;
        if (r3 == null) goto L9;
        FrameLayout.LayoutParams r4 = (FrameLayout.LayoutParams) r3.getLayoutParams();
        r4.topMargin = AndroidUtilities.dp(2.0f) + r0;
        r4.leftMargin = r2;
        r4.rightMargin = r10;
        this.topBar.setLayoutParams(r4);
    L9:
        LinearLayout r5 = this.searchBar;
        if (r5 == null) goto L12;
        FrameLayout.LayoutParams r6 = (FrameLayout.LayoutParams) r5.getLayoutParams();
        r6.topMargin = r0 + AndroidUtilities.dp(2.0f);
        r6.leftMargin = r2;
        r6.rightMargin = r10;
        this.searchBar.setLayoutParams(r6);
    L12:
        WebView r11 = this.webView;
        if (r11 == null) goto L15;
        FrameLayout.LayoutParams r12 = (FrameLayout.LayoutParams) r11.getLayoutParams();
        r12.leftMargin = r2;
        r12.rightMargin = r10;
        r12.bottomMargin = r1;
        this.webView.setLayoutParams(r12);
    L15:
        return r8;
    L5:
        r0 = r8.getSystemWindowInsetTop();
        r1 = r8.getSystemWindowInsetBottom();
        r2 = r8.getSystemWindowInsetLeft();
        r10 = r8.getSystemWindowInsetRight();
        goto L6
    }

    private int topInset() {
        return AndroidUtilities.statusBarHeight;
    }

    private void buildTopBar(Context r18) {
        this.topBar = new FrameLayout(r18);
        IosgramViewerChrome.GlassButton r2 = new IosgramViewerChrome.GlassButton(r18, 0);
        r2.setContentDescription(IosgramConfig.t("Закрыть", "Close"));
        r2.setOnClickListener(new IosgramQuickLook$$ExternalSyntheticLambda5(this));
        this.topBar.addView(r2, LayoutHelper.createFrame(52, 52.0f, 19, 8.0f, 0.0f, 0.0f, 0.0f));
        IosgramViewerChrome.GlassCapsule r3 = new IosgramViewerChrome.GlassCapsule(r18);
        r3.setOrientation(1);
        r3.setGravity(17);
        r3.setPadding(AndroidUtilities.dp(20.0f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(20.0f), AndroidUtilities.dp(6.0f));
        TextView r6 = IosgramViewerChrome.title(r18);
        r6.setText(this.name);
        r3.addView(r6, LayoutHelper.createLinear(-2, -2, 17));
        TextView r7 = IosgramViewerChrome.subtitle(r18);
        r7.setText(IosgramQuickLookContent.typeName(IosgramQuickLookContent.detect(this.file, this.name, this.mime), this.name) + ", " + AndroidUtilities.formatFileSize(this.file.length()));
        r3.addView(r7, LayoutHelper.createLinear(-2, -2, 17));
        this.topBar.addView(r3, LayoutHelper.createFrame(-2, 52.0f, 17, 64.0f, 0.0f, 64.0f, 0.0f));
        IosgramViewerChrome.GlassButton r4 = new IosgramViewerChrome.GlassButton(r18, 1);
        this.moreButton = r4;
        r4.setContentDescription(IosgramConfig.t("Ещё", "More"));
        this.moreButton.setOnClickListener(new IosgramQuickLook$$ExternalSyntheticLambda6(this));
        this.topBar.addView(this.moreButton, LayoutHelper.createFrame(52, 52.0f, 21, 0.0f, 0.0f, 8.0f, 0.0f));
        this.root.addView(this.topBar, LayoutHelper.createFrame(-1, 56.0f, 48, 0.0f, 0.0f, 0.0f, 0.0f));
        ((FrameLayout.LayoutParams) this.topBar.getLayoutParams()).topMargin = topInset() + AndroidUtilities.dp(2.0f);
        LinearLayout r5 = new LinearLayout(r18);
        this.searchBar = r5;
        r5.setOrientation(0);
        this.searchBar.setGravity(16);
        this.searchBar.setVisibility(8);
        IosgramViewerChrome.GlassCapsule r8 = new IosgramViewerChrome.GlassCapsule(r18);
        r8.setOrientation(0);
        r8.setGravity(16);
        r8.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(4.0f), AndroidUtilities.dp(6.0f), AndroidUtilities.dp(4.0f));
        EditText r9 = new EditText(r18);
        this.searchField = r9;
        r9.setBackground(null);
        this.searchField.setSingleLine(true);
        IosFonts.textViewSetTextSize(this.searchField, 1, 17.0f);
        IosFonts.textViewSetTypeface(this.searchField, IosFonts.regular());
        this.searchField.setTextColor(IosgramViewerChrome.label());
        this.searchField.setHintTextColor(IosgramViewerChrome.secondary());
        this.searchField.setHint(IosgramConfig.t("Найти на странице", "Find on Page"));
        this.searchField.setInputType(524289);
        this.searchField.setImeOptions(3);
        this.searchField.setPadding(0, 0, 0, 0);
        this.searchField.addTextChangedListener(new AnonymousClass2(this));
        this.searchField.setOnEditorActionListener(new IosgramQuickLook$$ExternalSyntheticLambda7(this));
        r8.addView(this.searchField, LayoutHelper.createLinear(0, -2, 1.0f, 16));
        TextView r10 = IosgramViewerChrome.text(r18, 14.0f, IosFonts.regular(), IosgramViewerChrome.secondary());
        this.searchCount = r10;
        r8.addView(r10, LayoutHelper.createLinear(-2, -2, 16, 6, 0, 2, 0));
        IosgramViewerChrome.GlassButton r11 = new IosgramViewerChrome.GlassButton(r18, 7).plain();
        r11.setOnClickListener(new IosgramQuickLook$$ExternalSyntheticLambda8(this));
        r8.addView(r11, LayoutHelper.createLinear(40, 40, 16));
        IosgramViewerChrome.GlassButton r12 = new IosgramViewerChrome.GlassButton(r18, 8).plain();
        r12.setOnClickListener(new IosgramQuickLook$$ExternalSyntheticLambda9(this));
        r8.addView(r12, LayoutHelper.createLinear(40, 40, 16));
        this.searchBar.addView(r8, LayoutHelper.createLinear(0, 56, 1.0f, 16, 8, 0, 0, 0));
        IosgramViewerChrome.GlassButton r13 = new IosgramViewerChrome.GlassButton(r18, 11);
        r13.setContentDescription(IosgramConfig.t("Готово", "Done"));
        r13.setOnClickListener(new IosgramQuickLook$$ExternalSyntheticLambda10(this));
        this.searchBar.addView(r13, LayoutHelper.createLinear(52, 52, 16, 2, 0, 8, 0));
        this.root.addView(this.searchBar, LayoutHelper.createFrame(-1, 56, 48));
        ((FrameLayout.LayoutParams) this.searchBar.getLayoutParams()).topMargin = topInset() + AndroidUtilities.dp(2.0f);
    }

    private /* synthetic */ void lambda$buildTopBar$3(View r1) {
        finishFragment();
    }

    private /* synthetic */ void lambda$buildTopBar$4(View r1) {
        showMenu();
    }

    private /* synthetic */ boolean lambda$buildTopBar$5(TextView r1, int r2, KeyEvent r3) {
        if (r2 == 3) goto L9;
        if (r3 != null) goto L6;
        return false;
    L6:
        if (r3.getKeyCode() == 66) goto L9;
        return false;
    L9:
        WebView r0 = this.webView;
        if (r0 == null) goto L12;
        r0.findNext(true);
    L12:
        return true;
    }

    private /* synthetic */ void lambda$buildTopBar$6(View r1) {
        WebView r0 = this.webView;
        if (r0 == null) goto L6;
        r0.findNext(false);
        return;
    }

    private /* synthetic */ void lambda$buildTopBar$7(View r1) {
        WebView r0 = this.webView;
        if (r0 == null) goto L6;
        r0.findNext(true);
        return;
    }

    private /* synthetic */ void lambda$buildTopBar$8(View r1) {
        closeSearch();
    }

    private void load() {
        this.type = IosgramQuickLookContent.detect(this.file, this.name, this.mime);
        float r0 = AndroidUtilities.density;
        int r1 = Math.round((topInset() + AndroidUtilities.dp(64.0f)) / r0);
        int r2 = Math.round((AndroidUtilities.navigationBarHeight + AndroidUtilities.dp(16.0f)) / r0);
        final boolean r3 = IosgramViewerChrome.dark();
        final String r4 = IosgramQuickLookContent.css(r3, r1, r2, IosColors.accent());
        Utilities_globalQueue(new IosgramQuickLook$$ExternalSyntheticLambda14(this, r4, r3));
    }

    private /* synthetic */ void lambda$load$10(String r6, boolean r7) {
        final IosgramQuickLookContent.Page r0 = null;
        r0 = IosgramQuickLookContent.build(this.file, this.name, this.type, r6, r7);     // Catch: Throwable -> L5
        th = null;
    L7:
        if (r0 != null) goto L12;
        if (th == null) goto L10;
        boolean r8 = true;
    L11:
        r0 = unknownPage(r6, r8);
        goto L12
    L10:
        r8 = false;
    L12:
        AndroidUtilities.runOnUIThread(new IosgramQuickLook$$ExternalSyntheticLambda13(this, r0));
        return;
    L5:
        th = th;
        FileLog.e(th);
        goto L7
    }

    private /* synthetic */ void lambda$load$9(IosgramQuickLookContent.Page r1) {
        show(r1);
    }

    private static void Utilities_globalQueue(Runnable r1) {
        Utilities.globalQueue.postRunnable(r1);
    }

    private IosgramQuickLookContent.Page unknownPage(String r6, boolean r7) {
        IosgramQuickLookContent.Page r0 = new IosgramQuickLookContent.Page();
        String r1 = IosgramQuickLookContent.ext(this.name).toUpperCase(Locale.ROOT);
        StringBuilder r2 = new StringBuilder("<div class=\"hero\" style=\"padding-top:60px\"><div class=\"big\">");
        if (r1.isEmpty() == false) goto L5;
        r1 = "?";
    L5:
        r2.append(IosgramQuickLookContent.esc(r1));
        r2.append("</div><h1>");
        r2.append(IosgramQuickLookContent.esc(this.name));
        r2.append("</h1><p>");
        r2.append(IosgramQuickLookContent.esc(IosgramQuickLookContent.typeName(this.type, this.name) + ", " + AndroidUtilities.formatFileSize(this.file.length())));
        r2.append("</p><p style=\"margin-top:14px\">");
        if (r7 == false) goto L8;
        String r5 = IosgramConfig.t("Не удалось показать содержимое этого файла.", "Couldn’t show the contents of this file.");
    L9:
        r2.append(IosgramQuickLookContent.esc(r5));
        r2.append("</p></div><div style=\"padding:20px 24px\"><button style=\"display:block;width:100%;max-width:360px;margin:10px auto 0;height:50px;border:0;border-radius:25px;font:600 17px -apple-system,system-ui,sans-serif;background:var(--acc);color:#fff\" onclick=\"Ql.openWith()\">");
        r2.append(IosgramQuickLookContent.esc(IosgramConfig.t("Открыть в другом приложении", "Open in Another App")));
        r2.append("</button><button style=\"display:block;width:100%;max-width:360px;margin:10px auto 0;height:50px;border:0;border-radius:25px;font:600 17px -apple-system,system-ui,sans-serif;background:var(--fill);color:var(--acc)\" onclick=\"Ql.share()\">");
        r2.append(IosgramQuickLookContent.esc(IosgramConfig.t("Поделиться", "Share")));
        r2.append("</button></div>");
        r0.html = IosgramQuickLookContent.frame(r6, r2.toString(), null);
        r0.searchable = false;
        r0.javascript = true;
        return r0;
    L8:
        r5 = IosgramConfig.t("Предпросмотр для этого типа файлов недоступен.", "No preview is available for this kind of file.");
        goto L9
    }

    private void show(final IosgramQuickLookContent.Page r8) {
        WebView r0 = this.webView;
        if (r0 != null) goto L5;
        return;
    L5:
        this.page = r8;
        WebSettings r1 = r0.getSettings();
        boolean r2 = false;
        if (r8.url == null) goto L8;
    L10:
        boolean r3 = true;
    L11:
        r1.setAllowFileAccess(r3);
        r1.setJavaScriptEnabled(r8.javascript);
        r1.setSupportZoom(true);
        if (r8.url == null) goto L14;
        boolean r4 = true;
    L15:
        r1.setLoadWithOverviewMode(r4);
        if (r8.url == null) goto L18;
        r2 = true;
    L18:
        r1.setUseWideViewPort(r2);
        if (r8.pdf == null) goto L21;
        DispatchQueue r5 = new DispatchQueue("iosgramPdf");
        this.pdfQueue = r5;
        r5.postRunnable(new IosgramQuickLook$$ExternalSyntheticLambda11(this, r8));
    L21:
        String r6 = r8.url;
        WebView r7 = this.webView;
        if (r6 == null) goto L25;
        r7.loadUrl(r8.url);
        return;
    L25:
        r7.loadDataWithBaseURL(r8.baseUrl, r8.html, "text/html", "utf-8", null);
        return;
    L14:
        r4 = false;
        goto L15
    L8:
        if (r8.pdf != null) goto L10;
        r3 = false;
        goto L11
    }

    private /* synthetic */ void lambda$show$11(IosgramQuickLookContent.Page r2) {
        this.pdfFd = ParcelFileDescriptor.open(r2.pdf, 268435456);     // Catch: Throwable -> L4
        this.pdfRenderer = new PdfRenderer(this.pdfFd);     // Catch: Throwable -> L4
        return;
    L4:
        th = move-exception;
        FileLog.e(th);
    }

    private boolean handleUrl(Uri r4) {
        if (r4 != null) goto L6;
        return true;
    L6:
        if (r4.getScheme() != null) goto L8;
        String r1 = "";
    L10:
        if (r1.equals("file") == false) goto L12;
        return false;
    L12:
        if (r1.equals("data") == false) goto L14;
        return false;
    L14:
        if (r1.equals("about") == false) goto L16;
        return false;
    L16:
        if (r1.equals("javascript") == false) goto L18;
        return false;
    L18:
        if (r1.equals("http") == true) goto L24;
        if (r1.equals("https") == true) goto L24;
        Intent r2 = new Intent("android.intent.action.VIEW", r4);     // Catch: Throwable -> L30
        getParentActivity().startActivity(r2);     // Catch: Throwable -> L30
    L22:
        return true;
    L24:
        if (IosgramConfig.inAppBrowser() == false) goto L26;
        IosgramBrowser.open(r4.toString());
    L27:
        return true;
    L26:
        Browser.openUrl(getParentActivity(), r4);
        goto L27
    L8:
        r1 = r4.getScheme().toLowerCase(Locale.ROOT);
        goto L10
    }

    private void showMenu() {
        ItemOptions r0 = ItemOptions.makeOptions(this, this.moreButton);
        r0.add(R$drawable.msg_share, IosgramConfig.t("Поделиться", "Share"), new IosgramQuickLook$$ExternalSyntheticLambda15(this));
        r0.add(R$drawable.msg_openin, IosgramConfig.t("Открыть в другом приложении", "Open in Another App"), new IosgramQuickLook$$ExternalSyntheticLambda16(this));
        r0.add(R$drawable.msg_download, IosgramConfig.t("Сохранить в «Загрузки»", "Save to Downloads"), new IosgramQuickLook$$ExternalSyntheticLambda17(this));
        IosgramQuickLookContent.Page r1 = this.page;
        if (r1 != null) goto L5;
    L7:
        IosgramQuickLookContent.Page r2 = this.page;
        if (r2 != null) goto L10;
    L12:
        r0.setGravity(5);
        r0.show();
        return;
    L10:
        if (TextUtils.isEmpty(r2.plainText) == true) goto L12;
        r0.add(R$drawable.msg_copy, IosgramConfig.t("Скопировать текст", "Copy Text"), new IosgramQuickLook$$ExternalSyntheticLambda1(this));
        goto L12
    L5:
        if (r1.searchable == false) goto L7;
        r0.add(R$drawable.msg_search, IosgramConfig.t("Найти на странице", "Find on Page"), new IosgramQuickLook$$ExternalSyntheticLambda0(this));
        goto L7
    }

    private /* synthetic */ void lambda$showMenu$12() {
        AndroidUtilities.addToClipboard(this.page.plainText);
    }

    private Uri shareUri() {
        File r0 = this.file;
        if (AndroidUtilities.isInternalUri(Uri.fromFile(r0)) == false) goto L6;
        r0 = copyToShareable();
    L6:
        return FileProvider.getUriForFile(getParentActivity(), ApplicationLoader.getApplicationId() + ".provider", r0);
    }

    private File copyToShareable() {
        File r0 = ApplicationLoader.applicationContext.getExternalCacheDir();     // Catch: Throwable -> L29
        if (r0 == null) goto L5;
        File r1 = new File(r0, "iosgram_share");     // Catch: Throwable -> L29
        r1.mkdirs();     // Catch: Throwable -> L29
        File r2 = new File(r1, this.name.replaceAll("[\\\\/:*?\"<>|]", "_"));     // Catch: Throwable -> L29
        FileInputStream r3 = new FileInputStream(this.file);     // Catch: Throwable -> L29
        FileOutputStream r4 = new FileOutputStream(r2);     // Catch: Throwable -> L23
        byte[] r5 = new byte[65536];     // Catch: Throwable -> L17
    L10:
        int r6 = r3.read(r5);     // Catch: Throwable -> L17
        if (r6 <= 0) goto L14;
        r4.write(r5, 0, r6);     // Catch: Throwable -> L17
    L14:
        r4.close();     // Catch: Throwable -> L23
        r3.close();     // Catch: Throwable -> L29
        return r2;
    L17:
        th = move-exception;
        r4.close();     // Catch: Throwable -> L20
    L22:
        throw th;     // Catch: Throwable -> L23
    L20:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L23
    L23:
        th = move-exception;
        r3.close();     // Catch: Throwable -> L26
    L28:
        throw th;     // Catch: Throwable -> L29
    L26:
        th = move-exception;
        th.addSuppressed(th);     // Catch: Throwable -> L29
        goto L28
    L5:
        return this.file;
    L29:
        th = move-exception;
        FileLog.e(th);
        return this.file;
    }

    private String mimeType() {
        String r0 = this.mime;
        if (TextUtils.isEmpty(r0) == false) goto L6;
        r0 = MimeTypeMap.getSingleton().getMimeTypeFromExtension(IosgramQuickLookContent.ext(this.name));
    L6:
        if (TextUtils.isEmpty(r0) == false) goto L9;
        return "*/*";
    L9:
        return r0;
    }

    private void share() {
        Intent r0 = new Intent("android.intent.action.SEND");     // Catch: Throwable -> L4
        r0.setType(mimeType());     // Catch: Throwable -> L4
        r0.putExtra("android.intent.extra.STREAM", shareUri());     // Catch: Throwable -> L4
        r0.addFlags(1);     // Catch: Throwable -> L4
        getParentActivity().startActivity(Intent.createChooser(r0, IosgramConfig.t("Поделиться", "Share")));     // Catch: Throwable -> L4
        return;
    L4:
        th = move-exception;
        FileLog.e(th);
    }

    private void openWith() {
        Intent r0 = new Intent("android.intent.action.VIEW");     // Catch: Throwable -> L4
        r0.setDataAndType(shareUri(), mimeType());     // Catch: Throwable -> L4
        r0.addFlags(1);     // Catch: Throwable -> L4
        getParentActivity().startActivity(Intent.createChooser(r0, IosgramConfig.t("Открыть в…", "Open with…")));     // Catch: Throwable -> L4
        return;
    L4:
        th = move-exception;
        FileLog.e(th);
    }

    private void saveToDownloads() {
        File r0 = this.file;
        if (AndroidUtilities.isInternalUri(Uri.fromFile(r0)) == false) goto L5;
        r0 = copyToShareable();
    L5:
        MediaController.saveFile(r0.getAbsolutePath(), getParentActivity(), 2, this.name, mimeType(), new IosgramQuickLook$$ExternalSyntheticLambda12(this), true);
    }

    private /* synthetic */ void lambda$saveToDownloads$13(Uri r3) {
        if (r3 != null) goto L4;
        return;
    L4:
        if (getParentActivity() == null) goto L8;
        BulletinFactory.of(this).createSimpleBulletin(R$raw.ic_download, IosgramConfig.t("Сохранено в «Загрузки»", "Saved to Downloads")).show();
        return;
    }

    private void openSearch() {
        this.searching = true;
        this.topBar.setVisibility(8);
        this.searchBar.setVisibility(0);
        this.searchField.requestFocus();
        AndroidUtilities.showKeyboard(this.searchField);
    }

    private void closeSearch() {
        this.searching = false;
        AndroidUtilities.hideKeyboard(this.searchField);
        this.searchField.setText("");
        WebView r1 = this.webView;
        if (r1 == null) goto L5;
        r1.clearMatches();
    L5:
        this.searchBar.setVisibility(8);
        this.topBar.setVisibility(0);
    }

    public boolean onBackPressed(boolean r2) {
        if (this.searching == false) goto L9;
        if (r2 == false) goto L10;
        closeSearch();
        return false;
    L10:
        return false;
    L9:
        return super.onBackPressed(r2);
    }

    public void onResume() {
        super.onResume();
        WebView r0 = this.webView;
        if (r0 == null) goto L6;
        r0.onResume();
        return;
    }

    public void onPause() {
        super.onPause();
        WebView r0 = this.webView;
        if (r0 == null) goto L6;
        r0.onPause();
        return;
    }
}
