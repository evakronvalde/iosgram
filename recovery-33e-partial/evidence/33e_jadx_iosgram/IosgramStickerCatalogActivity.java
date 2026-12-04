package org.telegram.ui.iosgram;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R$drawable;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC$TL_error;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.EmojiPacksAlert;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.StickersAlert;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramStickerCatalogActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {
    private static final Pattern LINK = null;
    private static final Pattern SHORT_NAME = null;
    private static final int TAB_EMOJI = 1;
    private static final int TAB_STICKERS = 0;
    private static final int T_EMPTY = 4;
    private static final int T_HEADER = 0;
    private static final int T_LOADING = 3;
    private static final int T_SECTION = 1;
    private static final int T_SET = 2;
    private Adapter adapter;
    private final ArrayList<Integer> auxReqs;
    private final HashSet<String> deepRequested;
    private final boolean[] endReached;
    private final ArrayList<TLRPC.StickerSetCovered> found;
    private final HashSet<Long> fullRequested;
    private View headerView;
    private int linkReq;
    private RecyclerListView listView;
    private int loadMoreReq;
    private boolean loadingMore;
    private final ArrayList<TLRPC.StickerSetCovered>[] popular;
    private String query;
    private final ArrayList<Row> rows;
    private IosgramCatalogUi.SearchField searchField;
    private int searchReq;
    private final Runnable searchRunnable;
    private String searchedFor;
    private boolean searching;
    private int tab;

    private class Adapter extends RecyclerListView.SelectionAdapter {
        final /* synthetic */ IosgramStickerCatalogActivity this$0;

        /* synthetic */ Adapter(IosgramStickerCatalogActivity r1, IosgramStickerCatalogActivityIA r2) {
            this(r1);
        }

        private Adapter(IosgramStickerCatalogActivity r1) {
            this.this$0 = r1;
        }

        public boolean isEnabled(RecyclerView.ViewHolder r1) {
            if (r1.getItemViewType() != 2) goto L6;
            return true;
        L6:
            return false;
        }

        public int getItemCount() {
            return IosgramStickerCatalogActivity.m4061$$Nest$fgetrows(this.this$0).size();
        }

        public int getItemViewType(int r1) {
            return ((Row) IosgramStickerCatalogActivity.m4061$$Nest$fgetrows(this.this$0).get(r1)).type;
        }

        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup r2, int r3) {
            if (r3 == 0) goto L14;
            if (r3 != 1) goto L6;
            View r1 = IosgramCatalogUi.sectionHeader(r2.getContext());
        L18:
            if (r1.getLayoutParams() != null) goto L20;
        L21:
            r1.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
        L23:
            return new RecyclerListView.Holder(r1);
        L20:
            if ((r1.getLayoutParams() instanceof RecyclerView.LayoutParams) == true) goto L23;
        L6:
            if (r3 != 2) goto L8;
            r1 = new SetCell(this.this$0, r2.getContext());
            goto L18
        L8:
            if (r3 == 3) goto L10;
            r1 = IosgramCatalogUi.emptyText(r2.getContext());
            goto L18
        L10:
            FrameLayout r4 = new FrameLayout(r2.getContext());
            RadialProgressView r5 = new RadialProgressView(r2.getContext());
            r5.setSize(AndroidUtilities.dp(26.0f));
            r5.setProgressColor(IosgramCatalogUi.gray());
            r4.addView(r5, LayoutHelper.createFrame(40, 40, 17));
            r4.setMinimumHeight(AndroidUtilities.dp(80.0f));
            r1 = r4;
            goto L18
        L14:
            if ((IosgramStickerCatalogActivity.m4060$$Nest$fgetheaderView(this.this$0).getParent() instanceof ViewGroup) == false) goto L16;
            ((ViewGroup) IosgramStickerCatalogActivity.m4060$$Nest$fgetheaderView(this.this$0).getParent()).removeView(IosgramStickerCatalogActivity.m4060$$Nest$fgetheaderView(this.this$0));
        L16:
            r1 = IosgramStickerCatalogActivity.m4060$$Nest$fgetheaderView(this.this$0);
            goto L18
        }

        public void onBindViewHolder(RecyclerView.ViewHolder r2, int r3) {
            Row r1 = (Row) IosgramStickerCatalogActivity.m4061$$Nest$fgetrows(this.this$0).get(r3);
            int r4 = r1.type;
            if (r4 != 1) goto L5;
        L11:
            ((TextView) r2.itemView).setText(r1.text);
            return;
        L5:
            if (r4 != 2) goto L7;
            ((SetCell) r2.itemView).bind(r1.set);
            return;
        L7:
            if (r4 == 4) goto L11;
        }
    }

    private static class Row {
        TLRPC.StickerSetCovered set;
        String text;
        final int type;

        Row(int r1) {
            this.type = r1;
        }
    }

    private class SetCell extends FrameLayout {
        final IosgramCatalogUi.Pill button;
        final BackupImageView cover;
        final IosgramCatalogUi.SquareImage[] previews;
        TLRPC.StickerSetCovered set;
        final LinearLayout strip;
        final TextView sub;
        final /* synthetic */ IosgramStickerCatalogActivity this$0;
        final TextView title;

        /* JADX INFO: renamed from: $r8$lambda$5t24anDRyeGs2k0fKGUrJi7H-E4, reason: not valid java name */
        public static /* synthetic */ void m4066$r8$lambda$5t24anDRyeGs2k0fKGUrJi7HE4(SetCell r0, TLRPC.StickerSetCovered r1, TLRPC.TL_messages_stickerSet r2) {
            r0.lambda$bind$1(r1, r2);
        }

        public static /* synthetic */ void $r8$lambda$Xp3koVfkftXq7udJgxjYMIoY2IA(SetCell r0, View r1) {
            r0.lambda$new$0(r1);
        }

        /* JADX WARN: Multi-variable type inference failed */
        SetCell(IosgramStickerCatalogActivity r14, Context r15) {
            this.this$0 = r14;
            super(r15);
            this.previews = new IosgramCatalogUi.SquareImage[5];
            setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(5.0f), AndroidUtilities.dp(16.0f), AndroidUtilities.dp(5.0f));
            FrameLayout r0 = new FrameLayout(r15);
            r0.setBackground(IosgramCatalogUi.plate(16.0f));
            addView(r0, LayoutHelper.createFrame(-1, -2.0f));
            View r1 = new BackupImageView(r15);
            this.cover = r1;
            r1.setAspectFit(true);
            r0.addView(r1, LayoutHelper.createFrame(48, 48.0f, 51, 14.0f, 12.0f, 0.0f, 0.0f));
            TextView r2 = new TextView(r15);
            this.title = r2;
            IosFonts.textViewSetTextSize(r2, 1, 16.0f);
            IosFonts.textViewSetTypeface(r2, IosFonts.semibold());
            r2.setTextColor(IosgramCatalogUi.text());
            r2.setSingleLine(true);
            r2.setEllipsize(TextUtils.TruncateAt.END);
            r0.addView(r2, LayoutHelper.createFrame(-1, -2.0f, 51, 74.0f, 16.0f, 120.0f, 0.0f));
            TextView r16 = new TextView(r15);
            this.sub = r16;
            IosFonts.textViewSetTextSize(r16, 1, 13.0f);
            IosFonts.textViewSetTypeface(r16, IosFonts.regular());
            r16.setTextColor(IosgramCatalogUi.gray());
            r16.setSingleLine(true);
            r16.setEllipsize(TextUtils.TruncateAt.END);
            r0.addView(r16, LayoutHelper.createFrame(-1, -2.0f, 51, 74.0f, 39.0f, 120.0f, 0.0f));
            IosgramCatalogUi.Pill r17 = new IosgramCatalogUi.Pill(r15);
            this.button = r17;
            r17.setOnClickListener(new IosgramStickerCatalogActivity$SetCell$$ExternalSyntheticLambda0(this));
            r0.addView(r17, LayoutHelper.createFrame(-2, 30.0f, 53, 0.0f, 21.0f, 14.0f, 0.0f));
            LinearLayout r18 = new LinearLayout(r15);
            this.strip = r18;
            r18.setOrientation(0);
            int r19 = 0;
        L3:
            IosgramCatalogUi.SquareImage[] r3 = this.previews;
            if (r19 >= r3.length) goto L10;
            r3[r19] = new IosgramCatalogUi.SquareImage(r15);
            this.previews[r19].setAspectFit(true);
            LinearLayout r4 = this.strip;
            GLSurfaceView r5 = this.previews[r19];
            if (r19 != 0) goto L8;
            int r9 = 0;
        L9:
            r4.addView(r5, LayoutHelper.createLinear(0, -2, 1.0f, r9, 0, 0, 0));
            r19 = r19 + 1;
            goto L3
        L8:
            r9 = 6;
            goto L9
        L10:
            r0.addView(this.strip, LayoutHelper.createFrame(-1, -2.0f, 51, 14.0f, 72.0f, 14.0f, 14.0f));
        }

        private /* synthetic */ void lambda$new$0(View r1) {
            IosgramStickerCatalogActivity.m4065$$Nest$mtoggle(this.this$0, this.set);
        }

        void bind(final TLRPC.StickerSetCovered r12) {
            this.set = r12;
            this.title.setText(r12.set.title);
            if (r12.set.emojis == false) goto L5;
            String r0 = "EmojiCount";
        L6:
            int r2 = 0;
            String r1 = LocaleController.formatPluralString(r0, r12.set.count, new Object[0]);
            if (r12.set.official == false) goto L9;
            r1 = r1 + ", " + IosgramConfig.t("официальный", "official");
        L9:
            this.sub.setText(r1);
            ArrayList r3 = new ArrayList();
            if ((r12 instanceof TLRPC.TL_stickerSetFullCovered) == false) goto L13;
            r3.addAll(((TLRPC.TL_stickerSetFullCovered) r12).documents);
        L13:
            if (r3.size() >= this.previews.length) goto L26;
            TLRPC.TL_messages_stickerSet r4 = this.this$0.getMediaDataController().getStickerSet(r12.set, true);
            if (r4 != null) goto L17;
        L21:
            if (r4 != null) goto L26;
            if (IosgramStickerCatalogActivity.m4059$$Nest$fgetfullRequested(this.this$0).contains(Long.valueOf(r12.set.id)) == true) goto L26;
            IosgramStickerCatalogActivity.m4059$$Nest$fgetfullRequested(this.this$0).add(Long.valueOf(r12.set.id));
            TLRPC.TL_inputStickerSetID r5 = new TLRPC.TL_inputStickerSetID();
            r5.id = r12.set.id;
            r5.access_hash = r12.set.access_hash;
            this.this$0.getMediaDataController().getStickerSet(r5, null, false, new IosgramStickerCatalogActivity$SetCell$$ExternalSyntheticLambda1(this, r12));
            goto L26
        L17:
            if (r4.documents == null) goto L21;
            if (r4.documents.size() <= r3.size()) goto L21;
            r3.clear();
            r3.addAll(r4.documents);
        L26:
            if (r3.isEmpty() == false) goto L31;
            if (r12.covers == null) goto L31;
            r3.addAll(r12.covers);
        L31:
            if (r3.isEmpty() == true) goto L33;
        L35:
            TLRPC.Document r6 = r12.cover;
            if (r6 != null) goto L43;
            Iterator r7 = r3.iterator();
        L39:
            if (r7.hasNext() == false) goto L43;
            TLRPC.Document r8 = (TLRPC.Document) r7.next();
            if (r8.id != r12.set.thumb_document_id) goto L39;
            r6 = r8;
        L43:
            if (r6 == null) goto L45;
        L47:
            IosgramCatalogUi.setSticker(this.cover, r6, r12, 48, false);
            int r9 = 0;
            int r10 = 0;
        L49:
            if (r9 >= this.previews.length) goto L63;
            if (r9 >= r3.size()) goto L53;
            TLRPC.Document r11 = (TLRPC.Document) r3.get(r9);
        L54:
            IosgramCatalogUi.SquareImage r13 = this.previews[r9];
            if (r11 == null) goto L57;
            int r14 = 0;
        L58:
            r13.setVisibility(r14);
            IosgramCatalogUi.SquareImage[] r15 = this.previews;
            if (r11 == null) goto L61;
            IosgramCatalogUi.setSticker(r15[r9], r11, r12, 60, true);
            r10 = r10 + 1;
        L62:
            r9 = r9 + 1;
            goto L49
        L61:
            r15[r9].clearImage();
            goto L62
        L57:
            r14 = 4;
            goto L58
        L53:
            r11 = null;
            goto L54
        L63:
            LinearLayout r16 = this.strip;
            if (r10 <= 0) goto L66;
            int r17 = 0;
        L67:
            r16.setVisibility(r17);
            FrameLayout.LayoutParams r18 = (FrameLayout.LayoutParams) this.cover.getLayoutParams();
            if (r10 != 0) goto L70;
            r2 = AndroidUtilities.dp(12.0f);
        L70:
            r18.bottomMargin = r2;
            updateButton();
            return;
        L66:
            r17 = 8;
            goto L67
        L45:
            if (r3.isEmpty() == true) goto L47;
            r6 = (TLRPC.Document) r3.get(0);
            goto L47
        L33:
            if (r12.cover == null) goto L35;
            r3.add(r12.cover);
            goto L35
        L5:
            r0 = "Stickers";
            goto L6
        }

        private /* synthetic */ void lambda$bind$1(TLRPC.StickerSetCovered r1, TLRPC.TL_messages_stickerSet r2) {
            if (r2 != null) goto L4;
            return;
        L4:
            if (this.set != r1) goto L8;
            bind(r1);
            return;
        }

        void updateButton() {
            TLRPC.StickerSetCovered r0 = this.set;
            if (r0 != null) goto L5;
            return;
        L5:
            if (r0.set == null) goto L13;
            boolean r1 = this.this$0.getMediaDataController().isStickerPackInstalled(this.set.set.id);
            IosgramCatalogUi.Pill r3 = this.button;
            if (r1 == false) goto L9;
            String r2 = "Добавлено";
            String r4 = "Added";
        L10:
            r3.set(IosgramConfig.t(r2, r4), !r1);
            return;
        L9:
            r2 = "Добавить";
            r4 = "Add";
            goto L10
        }
    }

    public static /* synthetic */ void $r8$lambda$0pcOGLqAD78flshXQghLqwblvdc(IosgramStickerCatalogActivity r0) {
        r0.runSearch();
    }

    public static /* synthetic */ void $r8$lambda$6HadRNnbOIPaWFLOmrJBZkLsMOs(IosgramStickerCatalogActivity r0, String r1, String r2, int r3, TLObject r4, TLRPC$TL_error r5) {
        r0.lambda$deepSearch$16(r1, r2, r3, r4, r5);
    }

    public static /* synthetic */ void $r8$lambda$AwmMa56VOJX0EYTYGfmARZbbbD4(IosgramStickerCatalogActivity r0, String r1, TLObject r2) {
        r0.lambda$runSearch$7(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$CpYD7ubvJHX4lhkwyS5CHiE-9jk, reason: not valid java name */
    public static /* synthetic */ void m4055$r8$lambda$CpYD7ubvJHX4lhkwyS5CHiE9jk(IosgramStickerCatalogActivity r0, String r1, int r2, TLObject r3) {
        r0.lambda$deepSearch$9(r1, r2, r3);
    }

    /* JADX INFO: renamed from: $r8$lambda$DcoP157FQuju4eu5s-lgNRl6glo, reason: not valid java name */
    public static /* synthetic */ void m4056$r8$lambda$DcoP157FQuju4eu5slgNRl6glo(IosgramStickerCatalogActivity r0) {
        r0.lambda$toggle$19();
    }

    /* JADX INFO: renamed from: $r8$lambda$GpfD2iegn1RDk8-EiqpZt5pb66c, reason: not valid java name */
    public static /* synthetic */ void m4057$r8$lambda$GpfD2iegn1RDk8EiqpZt5pb66c(IosgramStickerCatalogActivity r0, TLObject r1, String r2, String r3, int r4) {
        r0.lambda$deepSearch$15(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$HHCnii3mFf7J_SzEKkJ6Xl2gvBM(IosgramStickerCatalogActivity r0, String r1, String r2, int r3, TLObject r4, TLRPC$TL_error r5) {
        r0.lambda$deepSearch$12(r1, r2, r3, r4, r5);
    }

    public static /* synthetic */ void $r8$lambda$I6i7MBeW9Rsf_dTGpWDcDW_U5Nw(IosgramStickerCatalogActivity r0, String r1, int r2, TLObject r3, TLRPC$TL_error r4) {
        r0.lambda$deepSearch$10(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$IY8o0kOikcRisVAa_c1rqgSjK84(IosgramStickerCatalogActivity r0, String r1, int r2, TLObject r3, TLRPC$TL_error r4) {
        r0.lambda$fetchDeepSet$18(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$LVLkwg55rqLH9jcFvsrESAeeUH8(IosgramStickerCatalogActivity r0, View r1, int r2) {
        r0.lambda$createView$2(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$LqcnfqIpWqkuniV9o7sC9Ljw2Sw(IosgramStickerCatalogActivity r0, TLObject r1) {
        r0.lambda$loadMore$3(r1);
    }

    public static /* synthetic */ void $r8$lambda$NJeeS1YdYXBJKq6Q4h7eAngZdCE(IosgramStickerCatalogActivity r0, String r1, int r2, TLObject r3) {
        r0.lambda$fetchDeepSet$17(r1, r2, r3);
    }

    /* JADX INFO: renamed from: $r8$lambda$b-PaRnnkNYh1BrZIzDTjf6mxQjY, reason: not valid java name */
    public static /* synthetic */ void m4058$r8$lambda$bPaRnnkNYh1BrZIzDTjf6mxQjY(IosgramStickerCatalogActivity r0, String r1, String r2, int r3, TLObject r4, TLRPC$TL_error r5) {
        r0.lambda$deepSearch$14(r1, r2, r3, r4, r5);
    }

    public static /* synthetic */ void $r8$lambda$bweIg25cDT0hEUOQzP2YT8ztsCw(IosgramStickerCatalogActivity r0, String r1, int r2, TLObject r3, TLRPC$TL_error r4) {
        r0.lambda$runSearch$6(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$ca8zYJhL9EumBm2vPC6iDjSaLqU(IosgramStickerCatalogActivity r0, TLObject r1, TLRPC$TL_error r2) {
        r0.lambda$loadMore$4(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$ckpnWwGai774jxgssTrFlHBbU20(IosgramStickerCatalogActivity r0, TLObject r1, String r2, String r3, int r4) {
        r0.lambda$deepSearch$11(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$dARXirfvT5F9Nq7ZQtgfvI1oeCU(IosgramStickerCatalogActivity r0, int r1) {
        r0.lambda$createView$1(r1);
    }

    public static /* synthetic */ void $r8$lambda$sm77JRYbdKHxRCnutODnfh4uMm4(IosgramStickerCatalogActivity r0, TLObject r1, String r2, String r3, int r4) {
        r0.lambda$deepSearch$13(r1, r2, r3, r4);
    }

    public static /* synthetic */ void $r8$lambda$vw7YzCCF1WFrwMEAz9OBqL6b54I(IosgramStickerCatalogActivity r0, String r1) {
        r0.lambda$createView$0(r1);
    }

    public static /* synthetic */ void $r8$lambda$ycBmq2Ea2yGPFCXNqspXaFef8lY(IosgramStickerCatalogActivity r0, String r1, TLObject r2, TLRPC$TL_error r3) {
        r0.lambda$runSearch$8(r1, r2, r3);
    }

    public static /* synthetic */ void $r8$lambda$zf9liRxNsmIP6ukZfJknRsJ9IFQ(IosgramStickerCatalogActivity r0, String r1, int r2, TLObject r3) {
        r0.lambda$runSearch$5(r1, r2, r3);
    }

    /* JADX INFO: renamed from: -$$Nest$fgetfullRequested, reason: not valid java name */
    static /* bridge */ /* synthetic */ HashSet m4059$$Nest$fgetfullRequested(IosgramStickerCatalogActivity r0) {
        return r0.fullRequested;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetheaderView, reason: not valid java name */
    static /* bridge */ /* synthetic */ View m4060$$Nest$fgetheaderView(IosgramStickerCatalogActivity r0) {
        return r0.headerView;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetrows, reason: not valid java name */
    static /* bridge */ /* synthetic */ ArrayList m4061$$Nest$fgetrows(IosgramStickerCatalogActivity r0) {
        return r0.rows;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetsearchField, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramCatalogUi.SearchField m4062$$Nest$fgetsearchField(IosgramStickerCatalogActivity r0) {
        return r0.searchField;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetsearching, reason: not valid java name */
    static /* bridge */ /* synthetic */ boolean m4063$$Nest$fgetsearching(IosgramStickerCatalogActivity r0) {
        return r0.searching;
    }

    /* JADX INFO: renamed from: -$$Nest$mloadMore, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4064$$Nest$mloadMore(IosgramStickerCatalogActivity r0) {
        r0.loadMore();
    }

    /* JADX INFO: renamed from: -$$Nest$mtoggle, reason: not valid java name */
    static /* bridge */ /* synthetic */ void m4065$$Nest$mtoggle(IosgramStickerCatalogActivity r0, TLRPC.StickerSetCovered r1) {
        r0.toggle(r1);
    }

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    public IosgramStickerCatalogActivity() {
        this.query = "";
        this.popular = new ArrayList[]{new ArrayList(), new ArrayList()};
        this.endReached = new boolean[2];
        this.found = new ArrayList();
        this.rows = new ArrayList();
        this.auxReqs = new ArrayList();
        this.searchRunnable = new IosgramStickerCatalogActivity$$ExternalSyntheticLambda8(this);
        this.deepRequested = new HashSet();
        this.fullRequested = new HashSet();
    }

    public static String title() {
        return IosgramConfig.t("Каталог стикеров и эмодзи", "Sticker & Emoji Catalog");
    }

    public boolean onFragmentCreate() {
        getNotificationCenter().addObserver(this, NotificationCenter.featuredStickersDidLoad);
        getNotificationCenter().addObserver(this, NotificationCenter.featuredEmojiDidLoad);
        getNotificationCenter().addObserver(this, NotificationCenter.stickersDidLoad);
        getNotificationCenter().addObserver(this, NotificationCenter.groupStickersDidLoad);
        fillPopularFromCache(0);
        fillPopularFromCache(1);
        return super.onFragmentCreate();
    }

    public void onFragmentDestroy() {
        getNotificationCenter().removeObserver(this, NotificationCenter.featuredStickersDidLoad);
        getNotificationCenter().removeObserver(this, NotificationCenter.featuredEmojiDidLoad);
        getNotificationCenter().removeObserver(this, NotificationCenter.stickersDidLoad);
        getNotificationCenter().removeObserver(this, NotificationCenter.groupStickersDidLoad);
        AndroidUtilities.cancelRunOnUIThread(this.searchRunnable);
        cancelRequests();
        super.onFragmentDestroy();
    }

    private void cancelRequests() {
        if (this.searchReq == 0) goto L6;
        getConnectionsManager().cancelRequest(this.searchReq, true);
    L6:
        if (this.linkReq == 0) goto L8;
        getConnectionsManager().cancelRequest(this.linkReq, true);
    L8:
        int r0 = 0;
        this.linkReq = 0;
        this.searchReq = 0;
    L10:
        if (r0 >= this.auxReqs.size()) goto L12;
        getConnectionsManager().cancelRequest(this.auxReqs.get(r0).intValue(), true);
        r0 = r0 + 1;
        goto L10
    L12:
        this.auxReqs.clear();
    }

    private void fillPopularFromCache(int r8) {
        MediaDataController r1 = getMediaDataController();
        if (r8 != 1) goto L5;
        ArrayList r2 = r1.getFeaturedEmojiSets();
    L6:
        HashSet r3 = new HashSet();
        Iterator<TLRPC.StickerSetCovered> r4 = this.popular[r8].iterator();
    L8:
        if (r4.hasNext() == false) goto L12;
        TLRPC.StickerSetCovered r5 = r4.next();
        if (r5.set == null) goto L8;
        r3.add(Long.valueOf(r5.set.id));
        goto L8
    L12:
        ArrayList r6 = new ArrayList();
        if (r2 == null) goto L27;
        Iterator r7 = r2.iterator();
    L16:
        if (r7.hasNext() == false) goto L27;
        TLRPC.StickerSetCovered r9 = (TLRPC.StickerSetCovered) r7.next();
        if (r9 == null) goto L16;
        if (r9.set == null) goto L16;
        boolean r10 = r9.set.emojis;
        if (r8 != 1) goto L24;
        boolean r11 = true;
    L25:
        if (r10 != r11) goto L16;
        r6.add(r9);
        r3.remove(Long.valueOf(r9.set.id));
        goto L16
    L24:
        r11 = false;
    L27:
        Iterator<TLRPC.StickerSetCovered> r0 = this.popular[r8].iterator();
    L29:
        if (r0.hasNext() == false) goto L35;
        TLRPC.StickerSetCovered r12 = r0.next();
        if (r12.set == null) goto L29;
        if (r3.contains(Long.valueOf(r12.set.id)) == false) goto L29;
        r6.add(r12);
        goto L29
    L35:
        this.popular[r8].clear();
        this.popular[r8].addAll(r6);
        return;
    L5:
        r2 = r1.getFeaturedStickerSets();
        goto L6
    }

    public void didReceivedNotification(int r1, int r2, Object... r3) {
        int r4 = 0;
        if (r1 != NotificationCenter.featuredStickersDidLoad) goto L7;
        fillPopularFromCache(0);
        rebuild();
        return;
    L7:
        if (r1 != NotificationCenter.featuredEmojiDidLoad) goto L11;
        fillPopularFromCache(1);
        rebuild();
        return;
    L11:
        if (r1 == NotificationCenter.stickersDidLoad) goto L15;
        if (r1 == NotificationCenter.groupStickersDidLoad) goto L15;
        return;
    L15:
        if (this.listView != null) goto L17;
        return;
    L17:
        if (r4 >= this.listView.getChildCount()) goto L27;
        View r5 = this.listView.getChildAt(r4);
        if ((r5 instanceof SetCell) == false) goto L21;
        ((SetCell) r5).updateButton();
    L21:
        r4 = r4 + 1;
        goto L17
    }

    public View createView(Context r8) {
        setHasOwnBackground(true);
        this.simpleActionBar.setBackButtonImage(R$drawable.ic_ab_back);
        this.simpleActionBar.setTitle(title());
        this.simpleActionBar.setActionBarMenuOnItemClick(new AnonymousClass1(this));
        FrameLayout r1 = new FrameLayout(r8);
        r1.setBackgroundColor(IosgramCatalogUi.pageColor());
        this.fragmentView = r1;
        this.searchField = new IosgramCatalogUi.SearchField(r8, IosgramConfig.t("Название, ссылка или имя набора", "Name, link or set short name"), new IosgramStickerCatalogActivity$$ExternalSyntheticLambda19(this));
        IosgramCatalogUi.Segmented r2 = new IosgramCatalogUi.Segmented(r8, new String[]{IosgramConfig.t("Стикеры", "Stickers"), IosgramConfig.t("Эмодзи", "Emoji")}, this.tab, new IosgramStickerCatalogActivity$$ExternalSyntheticLambda20(this));
        LinearLayout r3 = IosgramCatalogUi.header(r8, this.searchField, r2);
        this.headerView = r3;
        r3.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
        this.listView = new RecyclerListView(r8);
        final LinearLayoutManager r4 = new LinearLayoutManager(r8);
        this.listView.setLayoutManager(r4);
        this.listView.setItemAnimator(null);
        this.listView.setVerticalScrollBarEnabled(false);
        this.listView.setSelectorDrawableColor(0);
        RecyclerListView r9 = this.listView;
        Adapter r6 = new Adapter(this, null);
        this.adapter = r6;
        r9.setAdapter(r6);
        this.listView.setOnItemClickListener(new IosgramStickerCatalogActivity$$ExternalSyntheticLambda1(this));
        this.listView.setOnScrollListener(new AnonymousClass2(this, r4));
        r1.addView(this.listView, LayoutHelper.createFrame(-1, -1.0f));
        getMediaDataController().loadFeaturedStickers(false, false);
        getMediaDataController().loadFeaturedStickers(true, false);
        rebuild();
        return this.fragmentView;
    }

    private /* synthetic */ void lambda$createView$0(String r3) {
        this.query = r3;
        AndroidUtilities.cancelRunOnUIThread(this.searchRunnable);
        cancelRequests();
        this.found.clear();
        this.searchedFor = null;
        boolean r4 = TextUtils.isEmpty(r3);
        this.searching = !r4;
        if (r4 == true) goto L5;
        AndroidUtilities.runOnUIThread(this.searchRunnable, 350);
    L5:
        rebuild();
    }

    private /* synthetic */ void lambda$createView$1(int r3) {
        this.tab = r3;
        AndroidUtilities.cancelRunOnUIThread(this.searchRunnable);
        cancelRequests();
        this.found.clear();
        this.searchedFor = null;
        boolean r4 = TextUtils.isEmpty(this.query);
        this.searching = !r4;
        if (r4 == true) goto L5;
        AndroidUtilities.runOnUIThread(this.searchRunnable, 50);
    L5:
        rebuild();
        RecyclerListView r2 = this.listView;
        if (r2 == null) goto L9;
        r2.scrollToPosition(0);
        return;
    }

    private /* synthetic */ void lambda$createView$2(View r2, int r3) {
        if (r3 >= 0) goto L4;
        return;
    L4:
        if (r3 >= this.rows.size()) goto L12;
        Row r4 = this.rows.get(r3);
        if (r4.type == 2) goto L8;
        return;
    L8:
        if (r4.set == null) goto L14;
        openSet(r4.set);
        return;
    L14:
        return;
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    public void onPause() {
        super.onPause();
        IosgramCatalogUi.SearchField r0 = this.searchField;
        if (r0 == null) goto L6;
        AndroidUtilities.hideKeyboard(r0.edit);
        return;
    }

    private void loadMore() {
        if (this.loadingMore == false) goto L5;
        return;
    L5:
        if (this.tab == 0) goto L7;
        return;
    L7:
        if (this.endReached[0] == true) goto L12;
        this.loadingMore = true;
        TLRPC.TL_messages_getOldFeaturedStickers r0 = new TLRPC.TL_messages_getOldFeaturedStickers();
        r0.offset = this.popular[0].size();
        r0.limit = 40;
        r0.hash = 0;
        this.loadMoreReq = getConnectionsManager().sendRequest(r0, new IosgramStickerCatalogActivity$$ExternalSyntheticLambda5(this));
        rebuild();
        return;
    }

    private /* synthetic */ void lambda$loadMore$4(final TLObject r1, TLRPC$TL_error r2) {
        AndroidUtilities.runOnUIThread(new IosgramStickerCatalogActivity$$ExternalSyntheticLambda14(this, r1));
    }

    private /* synthetic */ void lambda$loadMore$3(TLObject r8) {
        this.loadingMore = false;
        this.loadMoreReq = 0;
        if ((r8 instanceof TLRPC.TL_messages_featuredStickers) == false) goto L24;
        TLRPC.TL_messages_featuredStickers r9 = (TLRPC.TL_messages_featuredStickers) r8;
        HashSet r1 = new HashSet();
        Iterator<TLRPC.StickerSetCovered> r3 = this.popular[0].iterator();
    L6:
        if (r3.hasNext() == false) goto L10;
        TLRPC.StickerSetCovered r4 = r3.next();
        if (r4.set == null) goto L6;
        r1.add(Long.valueOf(r4.set.id));
        goto L6
    L10:
        Iterator r10 = r9.sets.iterator();
        int r5 = 0;
    L12:
        if (r10.hasNext() == false) goto L22;
        TLRPC.StickerSetCovered r6 = (TLRPC.StickerSetCovered) r10.next();
        if (r6 == null) goto L12;
        if (r6.set == null) goto L12;
        if (r6.set.emojis == true) goto L12;
        if (r1.add(Long.valueOf(r6.set.id)) == false) goto L12;
        this.popular[0].add(r6);
        r5 = r5 + 1;
        goto L12
    L22:
        if (r5 != 0) goto L25;
        this.endReached[0] = true;
    L25:
        rebuild();
        return;
    L24:
        this.endReached[0] = true;
        goto L25
    }

    static {
        LINK = Pattern.compile("(?:t(?:elegram)?\\.me/|tg://)(?:addstickers|addemoji)(?:\\?set=|/)([A-Za-z0-9_]{1,64})");
        SHORT_NAME = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{2,63}$");
    }

    private void runSearch() {
        final String r0 = this.query;
        if (TextUtils.isEmpty(r0) == true) goto L18;
        final int r1 = this.tab;
        if (r1 != 1) goto L7;
        TLRPC.TL_messages_searchEmojiStickerSets r3 = new TLRPC.TL_messages_searchEmojiStickerSets();
        r3.q = r0;
    L8:
        addLocalMatches(r0, r1);
        this.searchReq = getConnectionsManager().sendRequest(r3, new IosgramStickerCatalogActivity$$ExternalSyntheticLambda0(this, r0, r1), 2);
        deepSearch(r0, r1);
        Matcher r2 = LINK.matcher(r0);
        if (r2.find() == false) goto L12;
        String r4 = r2.group(1);
    L15:
        if (r4 == null) goto L19;
        TLRPC.TL_messages_getStickerSet r5 = new TLRPC.TL_messages_getStickerSet();
        TLRPC.TL_inputStickerSetShortName r6 = new TLRPC.TL_inputStickerSetShortName();
        r6.short_name = r4;
        r5.stickerset = r6;
        this.linkReq = getConnectionsManager().sendRequest(r5, new IosgramStickerCatalogActivity$$ExternalSyntheticLambda11(this, r0), 2);
        return;
    L19:
        return;
    L12:
        if (SHORT_NAME.matcher(r0).matches() == false) goto L14;
        r4 = r0;
        goto L15
    L14:
        r4 = null;
        goto L15
    L7:
        r3 = new TLRPC.TL_messages_searchStickerSets();
        ((TLRPC.TL_messages_searchStickerSets) r3).q = r0;
        goto L8
    }

    private /* synthetic */ void lambda$runSearch$6(final String r1, final int r2, final TLObject r3, TLRPC$TL_error r4) {
        AndroidUtilities.runOnUIThread(new IosgramStickerCatalogActivity$$ExternalSyntheticLambda18(this, r1, r2, r3));
    }

    private /* synthetic */ void lambda$runSearch$5(String r6, int r7, TLObject r8) {
        this.searchReq = 0;
        if (r6.equals(this.query) == true) goto L5;
        return;
    L5:
        if (r7 == this.tab) goto L7;
        return;
    L7:
        if ((r8 instanceof TLRPC.TL_messages_foundStickerSets) == false) goto L28;
        HashSet r1 = new HashSet();
        Iterator<TLRPC.StickerSetCovered> r2 = this.found.iterator();
    L10:
        if (r2.hasNext() == false) goto L14;
        TLRPC.StickerSetCovered r3 = r2.next();
        if (r3.set == null) goto L10;
        r1.add(Long.valueOf(r3.set.id));
        goto L10
    L14:
        Iterator r9 = ((TLRPC.TL_messages_foundStickerSets) r8).sets.iterator();
    L16:
        if (r9.hasNext() == false) goto L28;
        TLRPC.StickerSetCovered r4 = (TLRPC.StickerSetCovered) r9.next();
        if (r4 == null) goto L16;
        if (r4.set == null) goto L16;
        boolean r5 = r4.set.emojis;
        boolean r10 = true;
        if (r7 == 1) goto L24;
        r10 = false;
    L24:
        if (r5 != r10) goto L16;
        if (r1.add(Long.valueOf(r4.set.id)) == false) goto L16;
        this.found.add(r4);
    L28:
        this.searchedFor = r6;
        rebuild();
    }

    private /* synthetic */ void lambda$runSearch$8(final String r1, final TLObject r2, TLRPC$TL_error r3) {
        AndroidUtilities.runOnUIThread(new IosgramStickerCatalogActivity$$ExternalSyntheticLambda13(this, r1, r2));
    }

    private /* synthetic */ void lambda$runSearch$7(String r6, TLObject r7) {
        this.linkReq = 0;
        if (r6.equals(this.query) == true) goto L5;
        return;
    L5:
        if ((r7 instanceof TLRPC.TL_messages_stickerSet) == false) goto L24;
        TLRPC.TL_messages_stickerSet r8 = (TLRPC.TL_messages_stickerSet) r7;
        if (r8.set == null) goto L25;
        int r9 = 0;
    L10:
        if (r9 >= this.found.size()) goto L17;
        if (this.found.get(r9).set == null) goto L16;
        if (this.found.get(r9).set.id != r8.set.id) goto L16;
        this.found.remove(r9);
        r9 = r9 - 1;
    L16:
        r9 = r9 + 1;
        goto L10
    L17:
        TLRPC.StickerSetCovered r10 = new TLRPC.TL_stickerSetFullCovered();
        ((TLRPC.TL_stickerSetFullCovered) r10).set = r8.set;
        ((TLRPC.TL_stickerSetFullCovered) r10).documents = r8.documents;
        ((TLRPC.TL_stickerSetFullCovered) r10).packs = r8.packs;
        ((TLRPC.TL_stickerSetFullCovered) r10).keywords = r8.keywords;
        this.found.add(0, r10);
        rebuild();
        return;
    L25:
        return;
    }

    private void deepSearch(final String r8, final int r9) {
        this.deepRequested.clear();
        TLRPC.TL_messages_searchStickers r0 = new TLRPC.TL_messages_searchStickers();
        if (r9 != 1) goto L5;
        boolean r2 = true;
    L6:
        r0.emojis = r2;
        r0.q = r8;
        r0.emoticon = "";
        if (LocaleController.getInstance().getCurrentLocaleInfo() == null) goto L9;
        String r3 = LocaleController.getInstance().getCurrentLocaleInfo().getLangCode();
    L11:
        if (TextUtils.isEmpty(r3) == true) goto L13;
        r0.lang_code.add(r3);
    L13:
        r0.limit = 100;
        getConnectionsManager().sendRequest(r0, new IosgramStickerCatalogActivity$$ExternalSyntheticLambda2(this, r8, r9));
        if (r9 != 1) goto L16;
        final String r1 = "addemoji";
    L17:
        TLRPC.TL_messages_searchGlobal r4 = new TLRPC.TL_messages_searchGlobal();
        r4.q = r1 + " " + r8;
        r4.filter = new TLRPC.TL_inputMessagesFilterUrl();
        r4.offset_peer = new TLRPC.TL_inputPeerEmpty();
        r4.limit = 50;
        this.auxReqs.add(Integer.valueOf(getConnectionsManager().sendRequest(r4, new IosgramStickerCatalogActivity$$ExternalSyntheticLambda3(this, r1, r8, r9))));
        TLRPC.TL_channels_searchPosts r5 = new TLRPC.TL_channels_searchPosts();
        r5.flags |= 2;
        r5.query = r1 + " " + r8;
        r5.offset_peer = new TLRPC.TL_inputPeerEmpty();
        r5.limit = 100;
        this.auxReqs.add(Integer.valueOf(getConnectionsManager().sendRequest(r5, new IosgramStickerCatalogActivity$$ExternalSyntheticLambda4(this, r1, r8, r9))));
        return;
    L16:
        r1 = "addstickers";
        goto L17
    L9:
        r3 = null;
        goto L11
    L5:
        r2 = false;
        goto L6
    }

    private /* synthetic */ void lambda$deepSearch$10(final String r1, final int r2, final TLObject r3, TLRPC$TL_error r4) {
        AndroidUtilities.runOnUIThread(new IosgramStickerCatalogActivity$$ExternalSyntheticLambda7(this, r1, r2, r3));
    }

    private /* synthetic */ void lambda$deepSearch$9(String r4, int r5, TLObject r6) {
        if (r4.equals(this.query) == true) goto L5;
        return;
    L5:
        if (r5 == this.tab) goto L7;
        return;
    L7:
        if ((r6 instanceof TLRPC.TL_messages_foundStickers) == false) goto L29;
        Iterator r7 = ((TLRPC.TL_messages_foundStickers) r6).stickers.iterator();
        int r0 = 0;
    L10:
        if (r7.hasNext() == false) goto L30;
        TLRPC.InputStickerSet r1 = MessageObject.getInputStickerSet((TLRPC.Document) r7.next());
        if (r1 == null) goto L10;
        if (r0 >= 16) goto L10;
        if (fetchDeepSet(r1, r4, r5) == false) goto L10;
        r0 = r0 + 1;
        goto L10
    L30:
        return;
    }

    private /* synthetic */ void lambda$deepSearch$11(TLObject r1, String r2, String r3, int r4) {
        collectLinks(r1, r2, r3, r4);
    }

    private /* synthetic */ void lambda$deepSearch$12(final String r2, final String r3, final int r4, final TLObject r5, TLRPC$TL_error r6) {
        AndroidUtilities.runOnUIThread(new IosgramStickerCatalogActivity$$ExternalSyntheticLambda17(this, r5, r2, r3, r4));
    }

    private /* synthetic */ void lambda$deepSearch$16(final String r2, final String r3, final int r4, final TLObject r5, TLRPC$TL_error r6) {
        AndroidUtilities.runOnUIThread(new IosgramStickerCatalogActivity$$ExternalSyntheticLambda15(this, r5, r2, r3, r4));
    }

    private /* synthetic */ void lambda$deepSearch$15(TLObject r7, final String r8, final String r9, final int r10) {
        if ((r7 instanceof TLRPC.messages_Messages) == true) goto L5;
    L8:
        String r11 = r9.replaceAll("[^\\p{L}\\p{N}_]", "");
        if (r11.length() < 2) goto L22;
        StringBuilder r0 = new StringBuilder();
        r0.append(r11);
        if (r10 != 1) goto L13;
        String r2 = "emoji";
    L14:
        r0.append(r2);
        String r1 = r0.toString();
        if (r10 != 1) goto L17;
        String r3 = "эмодзи";
    L18:
        String[] r12 = {r11, r1, r3 + r11};
        int r4 = 0;
    L20:
        if (r4 >= 3) goto L24;
        String r5 = r12[r4];
        TLRPC.TL_channels_searchPosts r6 = new TLRPC.TL_channels_searchPosts();
        r6.flags |= 1;
        r6.hashtag = r5;
        r6.offset_peer = new TLRPC.TL_inputPeerEmpty();
        r6.limit = 100;
        this.auxReqs.add(Integer.valueOf(getConnectionsManager().sendRequest(r6, new IosgramStickerCatalogActivity$$ExternalSyntheticLambda16(this, r8, r9, r10))));
        r4 = r4 + 1;
        goto L20
    L24:
        return;
    L17:
        r3 = "стикеры";
        goto L18
    L13:
        r2 = "stickers";
        goto L14
    L22:
        return;
    L5:
        if (((TLRPC.messages_Messages) r7).messages.isEmpty() == true) goto L8;
        collectLinks(r7, r8, r9, r10);
    }

    private /* synthetic */ void lambda$deepSearch$13(TLObject r1, String r2, String r3, int r4) {
        collectLinks(r1, r2, r3, r4);
    }

    private /* synthetic */ void lambda$deepSearch$14(final String r2, final String r3, final int r4, final TLObject r5, TLRPC$TL_error r6) {
        AndroidUtilities.runOnUIThread(new IosgramStickerCatalogActivity$$ExternalSyntheticLambda12(this, r5, r2, r3, r4));
    }

    private void collectLinks(TLObject r6, String r7, String r8, int r9) {
        if (r8.equals(this.query) == true) goto L5;
        return;
    L5:
        if (r9 == this.tab) goto L7;
        return;
    L7:
        if ((r6 instanceof TLRPC.messages_Messages) == false) goto L50;
        Pattern r10 = Pattern.compile("(?:t\\.me|telegram\\.me)/" + r7 + "/([A-Za-z0-9_]{3,64})", 2);
        Iterator r11 = ((TLRPC.messages_Messages) r6).messages.iterator();
        int r0 = 0;
    L10:
        if (r11.hasNext() == false) goto L51;
        TLRPC.Message r1 = (TLRPC.Message) r11.next();
        if (r1.message == null) goto L14;
        String r3 = r1.message;
    L15:
        StringBuilder r2 = new StringBuilder(r3);
        if (r1.entities == null) goto L25;
        Iterator r4 = r1.entities.iterator();
    L19:
        if (r4.hasNext() == false) goto L25;
        TLRPC.MessageEntity r5 = (TLRPC.MessageEntity) r4.next();
        if ((r5 instanceof TLRPC.TL_messageEntityTextUrl) == false) goto L19;
        if (r5.url == null) goto L19;
        r2.append(' ');
        r2.append(r5.url);
    L25:
        Matcher r12 = r10.matcher(r2);
    L27:
        if (r12.find() == false) goto L10;
        if (r0 >= 24) goto L10;
        TLRPC.TL_inputStickerSetShortName r13 = new TLRPC.TL_inputStickerSetShortName();
        r13.short_name = r12.group(1);
        if (fetchDeepSet(r13, r8, r9) == false) goto L27;
        r0 = r0 + 1;
        goto L27
    L14:
        r3 = "";
        goto L15
    L51:
        return;
    }

    private boolean fetchDeepSet(TLRPC.InputStickerSet r9, final String r10, final int r11) {
        boolean r0 = r9 instanceof TLRPC.TL_inputStickerSetID;
        if (r0 == false) goto L6;
        String r1 = "id" + r9.id;
    L10:
        if (r1 != null) goto L12;
    L29:
        return false;
    L12:
        if (this.deepRequested.add(r1) == false) goto L29;
        Iterator<TLRPC.StickerSetCovered> r2 = this.found.iterator();
    L15:
        if (r2.hasNext() == false) goto L27;
        TLRPC.StickerSetCovered r3 = r2.next();
        if (r3.set == null) goto L15;
        if (r0 == false) goto L23;
        if (r3.set.id != r9.id) goto L23;
        return false;
    L23:
        if ((r9 instanceof TLRPC.TL_inputStickerSetShortName) == false) goto L15;
        if (r9.short_name.equalsIgnoreCase(r3.set.short_name) == false) goto L15;
        return false;
    L27:
        TLRPC.TL_messages_getStickerSet r4 = new TLRPC.TL_messages_getStickerSet();
        r4.stickerset = r9;
        getConnectionsManager().sendRequest(r4, new IosgramStickerCatalogActivity$$ExternalSyntheticLambda9(this, r10, r11), 2);
        return true;
    L6:
        if ((r9 instanceof TLRPC.TL_inputStickerSetShortName) == false) goto L8;
        r1 = "sn" + r9.short_name.toLowerCase();
        goto L10
    L8:
        r1 = null;
        goto L10
    }

    private /* synthetic */ void lambda$fetchDeepSet$18(final String r1, final int r2, final TLObject r3, TLRPC$TL_error r4) {
        AndroidUtilities.runOnUIThread(new IosgramStickerCatalogActivity$$ExternalSyntheticLambda10(this, r1, r2, r3));
    }

    private /* synthetic */ void lambda$fetchDeepSet$17(String r5, int r6, TLObject r7) {
        if (r5.equals(this.query) == true) goto L5;
        return;
    L5:
        if (r6 == this.tab) goto L7;
        return;
    L7:
        if ((r7 instanceof TLRPC.TL_messages_stickerSet) == false) goto L32;
        TLRPC.TL_messages_stickerSet r8 = (TLRPC.TL_messages_stickerSet) r7;
        if (r8.set == null) goto L33;
        boolean r0 = r8.set.emojis;
        boolean r1 = true;
        if (r6 == 1) goto L13;
        r1 = false;
    L13:
        if (r0 != r1) goto L34;
        Iterator<TLRPC.StickerSetCovered> r9 = this.found.iterator();
    L16:
        if (r9.hasNext() == false) goto L22;
        TLRPC.StickerSetCovered r2 = r9.next();
        if (r2.set == null) goto L16;
        if (r2.set.id != r8.set.id) goto L16;
        return;
    L22:
        TLRPC.StickerSetCovered r10 = new TLRPC.TL_stickerSetFullCovered();
        ((TLRPC.TL_stickerSetFullCovered) r10).set = r8.set;
        ((TLRPC.TL_stickerSetFullCovered) r10).documents = r8.documents;
        ((TLRPC.TL_stickerSetFullCovered) r10).packs = r8.packs;
        ((TLRPC.TL_stickerSetFullCovered) r10).keywords = r8.keywords;
        this.found.add(r10);
        this.searchedFor = r5;
        rebuild();
        return;
    L34:
        return;
    L33:
        return;
    }

    private static boolean matches(TLRPC.StickerSet r7, String r8) {
        if (r7 == null) goto L30;
        if (r8 == null) goto L30;
        String r9 = r8.trim().toLowerCase();
        if (r9.isEmpty() == false) goto L8;
        return false;
    L8:
        String r2 = "";
        if (r7.title == null) goto L11;
        String r1 = r7.title.toLowerCase();
    L13:
        if (r7.short_name == null) goto L16;
        r2 = r7.short_name.toLowerCase();
    L16:
        if (r1.contains(r9) == false) goto L18;
    L29:
        return true;
    L18:
        if (r2.contains(r9) == true) goto L29;
        String[] r10 = r9.split("\\s+");
        int r11 = r10.length;
        int r4 = 0;
    L20:
        if (r4 >= r11) goto L29;
        String r5 = r10[r4];
        if (r5.isEmpty() == true) goto L28;
        if (r1.contains(r5) == true) goto L28;
        if (r2.contains(r5) == true) goto L28;
        return false;
    L28:
        r4 = r4 + 1;
        goto L20
    L11:
        r1 = "";
    L30:
        return false;
    }

    private void addLocalMatches(String r6, int r7) {
        HashSet r0 = new HashSet();
        Iterator<TLRPC.StickerSetCovered> r1 = this.found.iterator();
    L4:
        if (r1.hasNext() == false) goto L8;
        TLRPC.StickerSetCovered r2 = r1.next();
        if (r2.set == null) goto L4;
        r0.add(Long.valueOf(r2.set.id));
        goto L4
    L8:
        MediaDataController r3 = getMediaDataController();
        if (r7 != 1) goto L11;
        int r4 = 5;
    L12:
        ArrayList r5 = r3.getStickerSets(r4);
        if (r5 == null) goto L26;
        Iterator r8 = r5.iterator();
    L16:
        if (r8.hasNext() == false) goto L26;
        TLRPC.TL_messages_stickerSet r9 = (TLRPC.TL_messages_stickerSet) r8.next();
        if (r9 == null) goto L16;
        if (r9.set == null) goto L16;
        if (matches(r9.set, r6) == false) goto L16;
        if (r0.add(Long.valueOf(r9.set.id)) == false) goto L16;
        TLRPC.StickerSetCovered r10 = new TLRPC.TL_stickerSetFullCovered();
        ((TLRPC.TL_stickerSetFullCovered) r10).set = r9.set;
        ((TLRPC.TL_stickerSetFullCovered) r10).documents = r9.documents;
        ((TLRPC.TL_stickerSetFullCovered) r10).packs = r9.packs;
        ((TLRPC.TL_stickerSetFullCovered) r10).keywords = r9.keywords;
        this.found.add(r10);
    L26:
        Iterator<TLRPC.StickerSetCovered> r11 = this.popular[r7].iterator();
    L28:
        if (r11.hasNext() == false) goto L36;
        TLRPC.StickerSetCovered r12 = r11.next();
        if (r12.set == null) goto L28;
        if (matches(r12.set, r6) == false) goto L28;
        if (r0.add(Long.valueOf(r12.set.id)) == false) goto L28;
        this.found.add(r12);
        goto L28
    L36:
        return;
    L11:
        r4 = 0;
        goto L12
    }

    private void rebuild() {
        this.rows.clear();
        this.rows.add(new Row(0));
        if (this.searching == true) goto L5;
        ArrayList<TLRPC.StickerSetCovered> r0 = this.popular[this.tab];
        Row r5 = new Row(1);
        if (this.tab != 1) goto L21;
        String r4 = "Популярные эмодзи";
        String r6 = "Trending Emoji";
    L22:
        r5.text = IosgramConfig.t(r4, r6);
        this.rows.add(r5);
        if (r0.isEmpty() == false) goto L25;
        this.rows.add(new Row(3));
    L34:
        Adapter r7 = this.adapter;
        if (r7 == null) goto L40;
        r7.notifyDataSetChanged();
        return;
    L40:
        return;
    L25:
        Iterator<TLRPC.StickerSetCovered> r1 = r0.iterator();
    L27:
        if (r1.hasNext() == false) goto L30;
        TLRPC.StickerSetCovered r8 = r1.next();
        Row r9 = new Row(2);
        r9.set = r8;
        this.rows.add(r9);
        goto L27
    L30:
        if (this.tab != 0) goto L34;
        if (this.endReached[0] == true) goto L34;
        this.rows.add(new Row(3));
        goto L34
    L21:
        r4 = "Популярные стикеры";
        r6 = "Trending Stickers";
        goto L22
    L5:
        if (this.found.isEmpty() == true) goto L7;
        Row r2 = new Row(1);
        r2.text = IosgramConfig.t("Найдено: ", "Found: ") + this.found.size();
        this.rows.add(r2);
        Iterator<TLRPC.StickerSetCovered> r3 = this.found.iterator();
    L16:
        if (r3.hasNext() == false) goto L34;
        TLRPC.StickerSetCovered r10 = r3.next();
        Row r11 = new Row(2);
        r11.set = r10;
        this.rows.add(r11);
        goto L16
    L7:
        if (this.searchedFor != null) goto L9;
    L13:
        this.rows.add(new Row(3));
        goto L34
    L9:
        if (this.searchReq != 0) goto L13;
        if (this.linkReq != 0) goto L13;
        Row r12 = new Row(4);
        r12.text = IosgramConfig.t("Ничего не найдено. Попробуйте другое слово или вставьте ссылку на набор.", "Nothing found. Try another word or paste a set link.");
        this.rows.add(r12);
        goto L34
    }

    private void openSet(TLRPC.StickerSetCovered r10) {
        if (getParentActivity() != null) goto L5;
        return;
    L5:
        if (isFinishing() == true) goto L19;
        if (r10 != null) goto L8;
        return;
    L8:
        if (r10.set == null) goto L21;
        IosgramCatalogUi.SearchField r0 = this.searchField;
        if (r0 == null) goto L12;
        AndroidUtilities.hideKeyboard(r0.edit);
    L12:
        TLRPC.InputStickerSet r4 = MediaDataController.getInputStickerSet(r10.set);
        if (r10.set.emojis == false) goto L16;
        ArrayList r11 = new ArrayList();
        r11.add(r4);
        showDialog(new EmojiPacksAlert(this, getParentActivity(), getResourceProvider(), r11));
        return;
    L16:
        showDialog(new StickersAlert(getParentActivity(), this, r4, null, null, getResourceProvider(), false));
        return;
    L21:
        return;
    }

    private void toggle(TLRPC.StickerSetCovered r8) {
        if (r8 != null) goto L4;
        return;
    L4:
        if (r8.set != null) goto L6;
        return;
    L6:
        if (getParentActivity() != null) goto L8;
        return;
    L8:
        if (getMediaDataController().isStickerPackInstalled(r8.set.id) == false) goto L10;
        getMediaDataController().toggleStickerSet(getParentActivity(), r8, 0, this, false, true);
    L11:
        AndroidUtilities.runOnUIThread(new IosgramStickerCatalogActivity$$ExternalSyntheticLambda6(this), 150);
        return;
    L10:
        getMediaDataController().toggleStickerSet(getParentActivity(), r8, 2, this, false, true);
        goto L11
    }

    private /* synthetic */ void lambda$toggle$19() {
        if (this.listView == null) goto L11;
        int r0 = 0;
    L6:
        if (r0 >= this.listView.getChildCount()) goto L15;
        View r1 = this.listView.getChildAt(r0);
        if ((r1 instanceof SetCell) == false) goto L10;
        ((SetCell) r1).updateButton();
    L10:
        r0 = r0 + 1;
        goto L6
    L15:
        return;
    }
}
