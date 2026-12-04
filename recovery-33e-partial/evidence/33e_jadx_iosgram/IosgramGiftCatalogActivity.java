package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.R$raw;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Gifts.ResaleGiftsFragment;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public class IosgramGiftCatalogActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {
    private static final long[][] EDITION_BANDS = null;
    private static final long[][] PRICE_BANDS = null;
    private static final int SEG_ALL = 2;
    private static final int SEG_COLLECTIONS = 0;
    private static final int SEG_MARKET = 1;
    private static final int SORT_CHEAP = 1;
    private static final int SORT_EXPENSIVE = 2;
    private static final int SORT_MARKET = 3;
    private static final int SORT_NEW = 0;
    private static final int SORT_RARE = 4;
    private static final int T_EMPTY = 4;
    private static final int T_GIFT = 2;
    private static final int T_HEADER = 0;
    private static final int T_LOADING = 3;
    private static final int T_SECTION = 1;
    private Adapter adapter;
    private int editionBand;
    private TextView editionChip;
    private View headerView;
    private RecyclerListView listView;
    private int priceBand;
    private TextView priceChip;
    private String query;
    private TextView resetChip;
    private final ArrayList<Row> rows;
    private IosgramCatalogUi.SearchField searchField;
    private int segment;
    private int sort;
    private TextView sortChip;

    private class Adapter extends RecyclerListView.SelectionAdapter {
        final /* synthetic */ IosgramGiftCatalogActivity this$0;

        /* synthetic */ Adapter(IosgramGiftCatalogActivity r1, IosgramGiftCatalogActivityIA r2) {
            this(r1);
        }

        private Adapter(IosgramGiftCatalogActivity r1) {
            this.this$0 = r1;
        }

        public boolean isEnabled(RecyclerView.ViewHolder r1) {
            if (r1.getItemViewType() != 2) goto L6;
            return true;
        L6:
            return false;
        }

        public int getItemCount() {
            return IosgramGiftCatalogActivity.m3773$$Nest$fgetrows(this.this$0).size();
        }

        public int getItemViewType(int r1) {
            return ((Row) IosgramGiftCatalogActivity.m3773$$Nest$fgetrows(this.this$0).get(r1)).type;
        }

        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup r8, int r9) {
            if (r9 == 0) goto L15;
            if (r9 != 1) goto L6;
            TextView r7 = IosgramCatalogUi.sectionHeader(r8.getContext());
            r7.setPadding(AndroidUtilities.dp(21.0f), AndroidUtilities.dp(18.0f), AndroidUtilities.dp(21.0f), AndroidUtilities.dp(4.0f));
            View r10 = r7;
        L18:
            r10.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new RecyclerListView.Holder(r10);
        L6:
            if (r9 != 2) goto L8;
            FrameLayout r11 = new GiftCell(this.this$0, r8.getContext());
        L12:
            r10 = r11;
            goto L18
        L8:
            if (r9 == 3) goto L10;
            r10 = IosgramCatalogUi.emptyText(r8.getContext());
            goto L18
        L10:
            FrameLayout r12 = new FrameLayout(r8.getContext());
            RadialProgressView r13 = new RadialProgressView(r8.getContext());
            r13.setSize(AndroidUtilities.dp(26.0f));
            r13.setProgressColor(IosgramCatalogUi.gray());
            r12.addView(r13, LayoutHelper.createFrame(40, 40, 17));
            r12.setMinimumHeight(AndroidUtilities.dp(120.0f));
            r10 = r12;
            goto L18
        L15:
            if ((IosgramGiftCatalogActivity.m3772$$Nest$fgetheaderView(this.this$0).getParent() instanceof ViewGroup) == false) goto L17;
            ((ViewGroup) IosgramGiftCatalogActivity.m3772$$Nest$fgetheaderView(this.this$0).getParent()).removeView(IosgramGiftCatalogActivity.m3772$$Nest$fgetheaderView(this.this$0));
        L17:
            r11 = new FrameLayout(r8.getContext());
            r11.setClipChildren(false);
            r11.addView(IosgramGiftCatalogActivity.m3772$$Nest$fgetheaderView(this.this$0), LayoutHelper.createFrame(-1, -2.0f, 48, -11.0f, 0.0f, -11.0f, 0.0f));
            goto L12
        }

        public void onBindViewHolder(RecyclerView.ViewHolder r2, int r3) {
            Row r1 = (Row) IosgramGiftCatalogActivity.m3773$$Nest$fgetrows(this.this$0).get(r3);
            int r4 = r1.type;
            if (r4 != 1) goto L5;
        L11:
            ((TextView) r2.itemView).setText(r1.text);
            return;
        L5:
            if (r4 != 2) goto L7;
            ((GiftCell) r2.itemView).bind(r1.gift);
            return;
        L7:
            if (r4 == 4) goto L11;
        }
    }

    private class GiftCell extends FrameLayout {
        final IosgramCatalogUi.SquareImage image;
        final TextView price;
        final TextView sub;
        final /* synthetic */ IosgramGiftCatalogActivity this$0;
        final TextView title;

        /* JADX WARN: Multi-variable type inference failed */
        /* JADX WARN: Type inference failed for: r1v7, types: [android.view.View, org.telegram.ui.iosgram.IosgramCatalogUi$SquareImage] */
        GiftCell(IosgramGiftCatalogActivity r11, Context r12) {
            this.this$0 = r11;
            super(r12);
            setPadding(AndroidUtilities.dp(5.0f), AndroidUtilities.dp(5.0f), AndroidUtilities.dp(5.0f), AndroidUtilities.dp(5.0f));
            LinearLayout r13 = new LinearLayout(r12);
            r13.setOrientation(1);
            r13.setGravity(1);
            r13.setBackground(IosgramCatalogUi.plate(16.0f));
            r13.setPadding(AndroidUtilities.dp(8.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(8.0f), AndroidUtilities.dp(10.0f));
            addView(r13, LayoutHelper.createFrame(-1, -2.0f));
            ?? r1 = new IosgramCatalogUi.SquareImage(r12);
            this.image = r1;
            r1.setAspectFit(true);
            r13.addView(r1, LayoutHelper.createLinear(-1, -2, 10.0f, 0.0f, 10.0f, 6.0f));
            TextView r2 = new TextView(r12);
            this.title = r2;
            IosFonts.textViewSetTextSize(r2, 1, 13.0f);
            IosFonts.textViewSetTypeface(r2, IosFonts.semibold());
            r2.setTextColor(IosgramCatalogUi.text());
            r2.setGravity(17);
            r2.setMaxLines(2);
            r2.setEllipsize(TextUtils.TruncateAt.END);
            r2.setMinLines(2);
            r13.addView(r2, LayoutHelper.createLinear(-1, -2));
            TextView r3 = new TextView(r12);
            this.sub = r3;
            IosFonts.textViewSetTextSize(r3, 1, 11.0f);
            IosFonts.textViewSetTypeface(r3, IosFonts.regular());
            r3.setTextColor(IosgramCatalogUi.gray());
            r3.setGravity(17);
            r3.setSingleLine(true);
            r3.setEllipsize(TextUtils.TruncateAt.END);
            r13.addView(r3, LayoutHelper.createLinear(-1, -2, 0.0f, 2.0f, 0.0f, 0.0f));
            TextView r4 = new TextView(r12);
            this.price = r4;
            IosFonts.textViewSetTextSize(r4, 1, 12.0f);
            IosFonts.textViewSetTypeface(r4, IosFonts.semibold());
            r4.setGravity(17);
            r4.setSingleLine(true);
            r4.setPadding(AndroidUtilities.dp(9.0f), 0, AndroidUtilities.dp(9.0f), 0);
            r13.addView(r4, LayoutHelper.createLinear(-2, 24, 1, 0, 7, 0, 0));
        }

        void bind(TL_stars.StarGift r11) {
            IosgramCatalogUi.setSticker(this.image, r11.sticker, r11, 96, false);
            this.title.setText(Emoji.replaceEmoji(IosgramGiftArchive.name(r11), this.title.getPaint().getFontMetricsInt(), false));
            if (r11.availability_resale <= 0) goto L6;
            String r0 = LocaleController.formatNumber(r11.availability_resale, ' ') + IosgramConfig.t(" в продаже", " on sale");
        L9:
            this.sub.setText(r0);
            GradientDrawable r1 = new GradientDrawable();
            r1.setCornerRadius(AndroidUtilities.dp(12.0f));
            int r2 = IosColors.accent();
            if (r11.availability_resale <= 0) goto L15;
            if (r11.resell_min_stars <= 0) goto L15;
            String r12 = IosgramConfig.t("от ⭐ ", "from ⭐ ") + LocaleController.formatNumber(r11.resell_min_stars, ' ');
            r1.setColor(ColorUtils.setAlphaComponent(r2, 42));
            this.price.setTextColor(r2);
        L24:
            this.price.setBackground(r1);
            TextView r10 = this.price;
            r10.setText(Emoji.replaceEmoji(r12, r10.getPaint().getFontMetricsInt(), false));
            return;
        L15:
            if (r11.sold_out == false) goto L17;
        L19:
            r12 = IosgramConfig.t("распродан", "sold out");
            if (IosgramCatalogUi.dark() == false) goto L22;
            int r3 = 695629440;
        L23:
            r1.setColor(r3);
            this.price.setTextColor(IosgramCatalogUi.gray());
            goto L24
        L22:
            r3 = 343307904;
            goto L23
        L17:
            if (r11.stars <= 0) goto L19;
            r12 = "⭐ " + LocaleController.formatNumber(r11.stars, ' ');
            r1.setColor(ColorUtils.setAlphaComponent(-19712, 42));
            this.price.setTextColor(-1662720);
            goto L24
        L6:
            if (r11.availability_total <= 0) goto L8;
            r0 = IosgramConfig.t("Тираж ", "Edition ") + LocaleController.formatNumber(r11.availability_total, ' ');
            goto L9
        L8:
            r0 = IosgramConfig.t("Без лимита", "Unlimited");
            goto L9
        }
    }

    private static class Row {
        TL_stars.StarGift gift;
        String text;
        final int type;

        Row(int r1) {
            this.type = r1;
        }
    }

    public static /* synthetic */ void $r8$lambda$1pggxVqAIO_eYY00wOXvDbQgakg(IosgramGiftCatalogActivity r0, String r1) {
        r0.lambda$createView$0(r1);
    }

    /* JADX INFO: renamed from: $r8$lambda$CR-qWzwgWh44ggH1jb2uTkIXUYg, reason: not valid java name */
    public static /* synthetic */ void m3768$r8$lambda$CRqWzwgWh44ggH1jb2uTkIXUYg(IosgramGiftCatalogActivity r0, int r1, int r2) {
        r0.lambda$showMenu$8(r1, r2);
    }

    public static /* synthetic */ void $r8$lambda$OA4ysB9r33ADJ3mRrUPMb0D0968(IosgramGiftCatalogActivity r0, View r1, int r2) {
        r0.lambda$createView$2(r1, r2);
    }

    /* JADX INFO: renamed from: $r8$lambda$XgGjBFiipidu-igugRLuxmF9asw, reason: not valid java name */
    public static /* synthetic */ void m3769$r8$lambda$XgGjBFiipiduigugRLuxmF9asw(IosgramGiftCatalogActivity r0) {
        r0.lambda$filterRow$7();
    }

    /* JADX INFO: renamed from: $r8$lambda$Zdf_WA1J6RKIMk_HUshed-Eq1_I, reason: not valid java name */
    public static /* synthetic */ void m3770$r8$lambda$Zdf_WA1J6RKIMk_HUshedEq1_I(IosgramGiftCatalogActivity r0) {
        r0.lambda$filterRow$4();
    }

    public static /* synthetic */ void $r8$lambda$d99Y6e8eeN5knLSpNVHYMdpvtQE(IosgramGiftCatalogActivity r0) {
        r0.lambda$filterRow$5();
    }

    /* JADX INFO: renamed from: $r8$lambda$vfrvbDg3YBL8C-pewnKDQmeXMv0, reason: not valid java name */
    public static /* synthetic */ void m3771$r8$lambda$vfrvbDg3YBL8CpewnKDQmeXMv0(IosgramGiftCatalogActivity r0, int r1) {
        r0.lambda$createView$1(r1);
    }

    public static /* synthetic */ void $r8$lambda$vzqfAdefzwA7DcuFxuVBgiN9Fk4(IosgramGiftCatalogActivity r0) {
        r0.lambda$filterRow$6();
    }

    /* JADX INFO: renamed from: -$$Nest$fgetheaderView, reason: not valid java name */
    static /* bridge */ /* synthetic */ View m3772$$Nest$fgetheaderView(IosgramGiftCatalogActivity r0) {
        return r0.headerView;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetrows, reason: not valid java name */
    static /* bridge */ /* synthetic */ ArrayList m3773$$Nest$fgetrows(IosgramGiftCatalogActivity r0) {
        return r0.rows;
    }

    /* JADX INFO: renamed from: -$$Nest$fgetsearchField, reason: not valid java name */
    static /* bridge */ /* synthetic */ IosgramCatalogUi.SearchField m3774$$Nest$fgetsearchField(IosgramGiftCatalogActivity r0) {
        return r0.searchField;
    }

    public boolean isSupportEdgeToEdge() {
        return true;
    }

    protected boolean useSimpleActionBar() {
        return true;
    }

    public IosgramGiftCatalogActivity() {
        this.segment = 0;
        this.query = "";
        this.sort = 0;
        this.rows = new ArrayList();
    }

    public static String title() {
        return IosgramConfig.t("Каталог NFT-подарков", "NFT Gift Catalog");
    }

    static {
        PRICE_BANDS = new long[][]{new long[]{0, Long.MAX_VALUE}, new long[]{0, 1000}, new long[]{1000, 10000}, new long[]{10000, 100000}, new long[]{100000, Long.MAX_VALUE}};
        EDITION_BANDS = new long[][]{new long[]{0, Long.MAX_VALUE}, new long[]{1, 10000}, new long[]{10000, 100000}, new long[]{100000, 9223372036854775806L}, new long[]{Long.MAX_VALUE, Long.MAX_VALUE}};
    }

    public boolean onFragmentCreate() {
        getNotificationCenter().addObserver(this, NotificationCenter.starGiftsLoaded);
        StarsController.getInstance(this.currentAccount).loadStarGifts();
        return super.onFragmentCreate();
    }

    public void onFragmentDestroy() {
        getNotificationCenter().removeObserver(this, NotificationCenter.starGiftsLoaded);
        super.onFragmentDestroy();
    }

    public void didReceivedNotification(int r1, int r2, Object... r3) {
        if (r1 != NotificationCenter.starGiftsLoaded) goto L6;
        rebuild();
        return;
    }

    public View createView(Context r10) {
        setHasOwnBackground(true);
        this.simpleActionBar.setBackButtonImage(R$drawable.ic_ab_back);
        this.simpleActionBar.setTitle(title());
        this.simpleActionBar.setActionBarMenuOnItemClick(new AnonymousClass1(this));
        FrameLayout r0 = new FrameLayout(r10);
        r0.setBackgroundColor(IosgramCatalogUi.pageColor());
        this.fragmentView = r0;
        this.searchField = new IosgramCatalogUi.SearchField(r10, IosgramConfig.t("Поиск коллекций", "Search Collections"), new IosgramGiftCatalogActivity$$ExternalSyntheticLambda0(this));
        IosgramCatalogUi.Segmented r1 = new IosgramCatalogUi.Segmented(r10, new String[]{IosgramConfig.t("Коллекции", "Collections"), IosgramConfig.t("На маркете", "On Sale"), IosgramConfig.t("Все", "All")}, this.segment, new IosgramGiftCatalogActivity$$ExternalSyntheticLambda4(this));
        LinearLayout r2 = IosgramCatalogUi.header(r10, this.searchField, r1);
        this.headerView = r2;
        r2.addView(filterRow(r10), LayoutHelper.createLinear(-1, 34, 0.0f, 10.0f, 0.0f, 2.0f));
        this.headerView.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
        this.listView = new RecyclerListView(r10);
        GridLayoutManager r3 = new GridLayoutManager(r10, 3);
        r3.setSpanSizeLookup(new AnonymousClass2(this));
        this.listView.setLayoutManager(r3);
        this.listView.setItemAnimator(null);
        this.listView.setVerticalScrollBarEnabled(false);
        this.listView.setSelectorDrawableColor(0);
        this.listView.setPadding(AndroidUtilities.dp(11.0f), this.listView.getPaddingTop(), AndroidUtilities.dp(11.0f), this.listView.getPaddingBottom());
        this.listView.setClipToPadding(false);
        RecyclerListView r11 = this.listView;
        Adapter r4 = new Adapter(this, null);
        this.adapter = r4;
        r11.setAdapter(r4);
        this.listView.setOnItemClickListener(new IosgramGiftCatalogActivity$$ExternalSyntheticLambda5(this));
        this.listView.setOnScrollListener(new AnonymousClass3(this));
        r0.addView(this.listView, LayoutHelper.createFrame(-1, -1.0f));
        rebuild();
        return this.fragmentView;
    }

    private /* synthetic */ void lambda$createView$0(String r1) {
        this.query = r1;
        rebuild();
    }

    private /* synthetic */ void lambda$createView$1(int r1) {
        this.segment = r1;
        rebuild();
        RecyclerListView r0 = this.listView;
        if (r0 == null) goto L6;
        r0.scrollToPosition(0);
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
        if (r4.gift == null) goto L14;
        open(r4.gift);
        return;
    L14:
        return;
    }

    protected RecyclerListView getListViewForSimpleGlass() {
        return this.listView;
    }

    public void onInsets(int r1, int r2, int r3, int r4) {
        super.onInsets(r1, r2, r3, r4);
        RecyclerListView r5 = this.listView;
        if (r5 == null) goto L6;
        r5.setPadding(AndroidUtilities.dp(11.0f), this.listView.getPaddingTop(), AndroidUtilities.dp(11.0f), this.listView.getPaddingBottom());
        return;
    }

    public void onResume() {
        super.onResume();
        StarsController.getInstance(this.currentAccount).loadStarGifts();
    }

    public void onPause() {
        super.onPause();
        IosgramCatalogUi.SearchField r0 = this.searchField;
        if (r0 == null) goto L6;
        AndroidUtilities.hideKeyboard(r0.edit);
        return;
    }

    private static boolean collectible(TL_stars.StarGift r4) {
        if (r4.can_upgrade == false) goto L5;
        return true;
    L5:
        if (r4.upgrade_stars <= 0) goto L7;
        return true;
    L7:
        if (r4.availability_resale <= 0) goto L9;
        return true;
    L9:
        if (r4.upgrade_variants > 0) goto L16;
        return false;
    L16:
        return true;
    }

    private ArrayList<TL_stars.StarGift> source() {
        ArrayList<TL_stars.StarGift> r0 = new ArrayList();
        HashSet r1 = new HashSet();
        Iterator<TL_stars.StarGift> r5 = StarsController.getInstance(this.currentAccount).gifts.iterator();
    L4:
        if (r5.hasNext() == false) goto L22;
        TL_stars.StarGift r2 = r5.next();
        if ((r2 instanceof TL_stars.TL_starGift) == false) goto L4;
        if (r1.add(Long.valueOf(r2.id)) == false) goto L4;
        r0.add(r2);
        goto L4
    L22:
        Iterator<IosgramGiftArchive.Entry> r6 = IosgramGiftArchive.list(0, 0).iterator();     // Catch: Throwable -> L21
    L13:
        if (r6.hasNext() == false) goto L20;
        IosgramGiftArchive.Entry r3 = r6.next();     // Catch: Throwable -> L21
        if ((r3.gift instanceof TL_stars.TL_starGift) == false) goto L13;
        if (r1.add(Long.valueOf(r3.gift.id)) == false) goto L13;
        r0.add(r3.gift);     // Catch: Throwable -> L21
    L20:
        return r0;
    }

    private static String sortName(int r1) {
        if (r1 == 1) goto L19;
        if (r1 == 2) goto L17;
        if (r1 == 3) goto L15;
        if (r1 == 4) goto L13;
        return IosgramConfig.t("Сначала новые", "Newest First");
    L13:
        return IosgramConfig.t("Сначала редкие", "Rarest First");
    L15:
        return IosgramConfig.t("Больше на маркете", "Most on Sale");
    L17:
        return IosgramConfig.t("Сначала дорогие", "Most Expensive First");
    L19:
        return IosgramConfig.t("Сначала дешёвые", "Cheapest First");
    }

    private static String priceName(int r1) {
        if (r1 == 1) goto L19;
        if (r1 != 2) goto L7;
        return "⭐ 1 000 – 10 000";
    L7:
        if (r1 != 3) goto L9;
        return "⭐ 10 000 – 100 000";
    L9:
        if (r1 == 4) goto L13;
        return IosgramConfig.t("Любая цена", "Any Price");
    L13:
        return IosgramConfig.t("от ⭐ 100 000", "⭐ 100,000+");
    L19:
        return IosgramConfig.t("до ⭐ 1 000", "up to ⭐ 1,000");
    }

    private static String editionName(int r1) {
        if (r1 == 1) goto L19;
        if (r1 == 2) goto L17;
        if (r1 == 3) goto L15;
        if (r1 == 4) goto L13;
        return IosgramConfig.t("Любой тираж", "Any Edition");
    L13:
        return IosgramConfig.t("Без лимита", "Unlimited");
    L15:
        return IosgramConfig.t("Тираж от 100 тыс.", "Edition 100K+");
    L17:
        return IosgramConfig.t("Тираж 10–100 тыс.", "Edition 10K–100K");
    L19:
        return IosgramConfig.t("Тираж до 10 тыс.", "Edition < 10K");
    }

    private static long priceOf(TL_stars.StarGift r4) {
        if (r4.availability_resale <= 0) goto L9;
        if (r4.resell_min_stars <= 0) goto L9;
        return r4.resell_min_stars;
    L9:
        return r4.stars;
    }

    private static long editionOf(TL_stars.StarGift r2) {
        if (r2.availability_total > 0) goto L5;
        return Long.MAX_VALUE;
    L5:
        return r2.availability_total;
    }

    private TextView chip(Context r3, final Runnable r4) {
        TextView r2 = new TextView(r3);
        IosFonts.textViewSetTextSize(r2, 1, 14.0f);
        IosFonts.textViewSetTypeface(r2, IosFonts.medium());
        r2.setGravity(17);
        r2.setSingleLine(true);
        r2.setPadding(AndroidUtilities.dp(13.0f), 0, AndroidUtilities.dp(13.0f), 0);
        r2.setOnClickListener(new IosgramGiftCatalogActivity$$ExternalSyntheticLambda10(r4));
        return r2;
    }

    static /* synthetic */ void lambda$chip$3(Runnable r0, View r1) {
        r0.run();
    }

    private View filterRow(Context r12) {
        HorizontalScrollView r0 = new HorizontalScrollView(r12);
        r0.setHorizontalScrollBarEnabled(false);
        r0.setClipToPadding(false);
        r0.setPadding(AndroidUtilities.dp(16.0f), 0, AndroidUtilities.dp(16.0f), 0);
        LinearLayout r2 = new LinearLayout(r12);
        r2.setOrientation(0);
        r0.addView(r2, new FrameLayout.LayoutParams(-2, -1));
        this.sortChip = chip(r12, new IosgramGiftCatalogActivity$$ExternalSyntheticLambda6(this));
        this.priceChip = chip(r12, new IosgramGiftCatalogActivity$$ExternalSyntheticLambda7(this));
        this.editionChip = chip(r12, new IosgramGiftCatalogActivity$$ExternalSyntheticLambda8(this));
        this.resetChip = chip(r12, new IosgramGiftCatalogActivity$$ExternalSyntheticLambda9(this));
        r2.addView(this.sortChip, LayoutHelper.createLinear(-2, 34, 0.0f, 0.0f, 8.0f, 0.0f));
        r2.addView(this.priceChip, LayoutHelper.createLinear(-2, 34, 0.0f, 0.0f, 8.0f, 0.0f));
        r2.addView(this.editionChip, LayoutHelper.createLinear(-2, 34, 0.0f, 0.0f, 8.0f, 0.0f));
        r2.addView(this.resetChip, LayoutHelper.createLinear(-2, 34));
        updateChips();
        return r0;
    }

    private /* synthetic */ void lambda$filterRow$4() {
        showMenu(this.sortChip, 0);
    }

    private /* synthetic */ void lambda$filterRow$5() {
        showMenu(this.priceChip, 1);
    }

    private /* synthetic */ void lambda$filterRow$6() {
        showMenu(this.editionChip, 2);
    }

    private /* synthetic */ void lambda$filterRow$7() {
        this.sort = 0;
        this.editionBand = 0;
        this.priceBand = 0;
        updateChips();
        rebuild();
    }

    private void styleChip(TextView r3, String r4, boolean r5) {
        if (r3 != null) goto L4;
        return;
    L4:
        int r2 = IosColors.accent();
        GradientDrawable r0 = new GradientDrawable();
        r0.setCornerRadius(AndroidUtilities.dp(17.0f));
        if (r5 == true) goto L7;
        r2 = IosgramCatalogUi.plateColor();
    L7:
        r0.setColor(r2);
        r3.setBackground(r0);
        if (r5 == false) goto L10;
        int r6 = -1;
    L11:
        r3.setTextColor(r6);
        r3.setText(Emoji.replaceEmoji(r4 + "  ▾", r3.getPaint().getFontMetricsInt(), false));
        return;
    L10:
        r6 = IosgramCatalogUi.text();
        goto L11
    }

    private void updateChips() {
        TextView r0 = this.sortChip;
        String r1 = "⇅ " + sortName(this.sort);
        boolean r3 = true;
        int r4 = 0;
        if (this.sort == 0) goto L5;
        boolean r2 = true;
    L6:
        styleChip(r0, r1, r2);
        TextView r5 = this.priceChip;
        String r6 = priceName(this.priceBand);
        if (this.priceBand == 0) goto L9;
        boolean r7 = true;
    L10:
        styleChip(r5, r6, r7);
        TextView r8 = this.editionChip;
        String r9 = editionName(this.editionBand);
        if (this.editionBand == 0) goto L13;
        boolean r10 = true;
    L14:
        styleChip(r8, r9, r10);
        TextView r11 = this.resetChip;
        if (r11 != null) goto L17;
        return;
    L17:
        if (this.sort == 0) goto L19;
    L23:
        if (r3 == true) goto L25;
        r4 = 8;
    L25:
        r11.setVisibility(r4);
        GradientDrawable r12 = new GradientDrawable();
        r12.setCornerRadius(AndroidUtilities.dp(17.0f));
        r12.setColor(IosgramCatalogUi.plateColor());
        this.resetChip.setBackground(r12);
        this.resetChip.setTextColor(IosColors.accent());
        this.resetChip.setText(IosgramConfig.t("Сбросить", "Reset"));
        return;
    L19:
        if (this.priceBand != 0) goto L23;
        if (this.editionBand != 0) goto L23;
        r3 = false;
        goto L23
    L13:
        r10 = false;
        goto L14
    L9:
        r7 = false;
        goto L10
    L5:
        r2 = false;
        goto L6
    }

    private void showMenu(View r6, final int r7) {
        IosgramCatalogUi.SearchField r0 = this.searchField;
        if (r0 == null) goto L5;
        AndroidUtilities.hideKeyboard(r0.edit);
    L5:
        ItemOptions r8 = ItemOptions.makeOptions(this, r6);
        final int r1 = 0;
    L7:
        if (r1 >= 5) goto L26;
        boolean r2 = true;
        if (r7 != 0) goto L11;
        String r3 = sortName(r1);
    L14:
        if (r7 == 0) goto L16;
        if (r7 != 1) goto L23;
        if (this.priceBand == r1) goto L25;
    L24:
        r2 = false;
    L25:
        r8.addChecked(r2, r3, new IosgramGiftCatalogActivity$$ExternalSyntheticLambda3(this, r7, r1));
        r1 = r1 + 1;
        goto L7
    L23:
        if (this.editionBand == r1) goto L25;
    L16:
        if (this.sort != r1) goto L24;
    L11:
        if (r7 != 1) goto L13;
        r3 = priceName(r1);
        goto L14
    L13:
        r3 = editionName(r1);
        goto L14
    L26:
        r8.setGravity(3);
        r8.show();
    }

    private /* synthetic */ void lambda$showMenu$8(int r2, int r3) {
        if (r2 != 0) goto L5;
        this.sort = r3;
    L8:
        updateChips();
        rebuild();
        RecyclerListView r1 = this.listView;
        if (r1 == null) goto L12;
        r1.scrollToPosition(0);
        return;
    L12:
        return;
    L5:
        if (r2 != 1) goto L7;
        this.priceBand = r3;
        goto L8
    L7:
        this.editionBand = r3;
        goto L8
    }

    private void rebuild() {
        this.rows.clear();
        this.rows.add(new Row(0));
        StarsController r0 = StarsController.getInstance(this.currentAccount);
        ArrayList r1 = new ArrayList();
        String r3 = this.query;
        String r4 = "";
        if (r3 != null) goto L5;
        String r5 = "";
    L6:
        Iterator<TL_stars.StarGift> r6 = source().iterator();
    L8:
        if (r6.hasNext() == false) goto L45;
        TL_stars.StarGift r7 = r6.next();
        if (this.segment != 0) goto L14;
        if (collectible(r7) == false) goto L8;
    L14:
        if (this.segment != 1) goto L18;
        if (r7.availability_resale <= 0) goto L8;
    L18:
        if (r5.isEmpty() == true) goto L26;
        if (IosgramGiftArchive.name(r7).toLowerCase(Locale.ROOT).contains(r5) == true) goto L26;
        if (r7.title == null) goto L8;
        if (r7.title.toLowerCase(Locale.ROOT).contains(r5) == false) goto L8;
    L26:
        if (this.priceBand == 0) goto L34;
        long r11 = priceOf(r7);
        if (r11 <= 0) goto L8;
        long[] r8 = PRICE_BANDS[this.priceBand];
        if (r11 < r8[0]) goto L8;
        if (r11 >= r8[1]) goto L8;
    L34:
        if (this.editionBand == 0) goto L44;
        long r9 = editionOf(r7);
        int r12 = this.editionBand;
        if (r12 == 4) goto L38;
        long[] r10 = EDITION_BANDS[r12];
        if (r9 < r10[0]) goto L8;
        if (r9 >= r10[1]) goto L8;
    L38:
        if (r9 != Long.MAX_VALUE) goto L8;
    L44:
        r1.add(r7);
        goto L8
    L45:
        int r2 = this.sort;
        if (r2 == 1) goto L56;
        if (r2 == 2) goto L56;
        if (r2 != 4) goto L50;
        Collections.sort(r1, new IosgramGiftCatalogActivity$$ExternalSyntheticLambda12());
    L61:
        if (r1.isEmpty() == true) goto L63;
        Row r13 = new Row(1);
        Iterator r14 = r1.iterator();
        long r15 = 0;
    L79:
        if (r14.hasNext() == false) goto L81;
        r15 = r15 + Math.max(0, ((TL_stars.StarGift) r14.next()).availability_resale);
        goto L79
    L81:
        StringBuilder r16 = new StringBuilder();
        if (this.segment != 2) goto L84;
        String r17 = "Подарков: ";
        String r18 = "Gifts: ";
    L85:
        r16.append(IosgramConfig.t(r17, r18));
        r16.append(r1.size());
        if (r15 <= 0) goto L88;
        r4 = IosgramConfig.t(", в продаже ", ", on sale ") + LocaleController.formatNumber(r15, ' ');
    L88:
        r16.append(r4);
        r13.text = r16.toString();
        this.rows.add(r13);
        Iterator r19 = r1.iterator();
    L90:
        if (r19.hasNext() == false) goto L92;
        TL_stars.StarGift r20 = (TL_stars.StarGift) r19.next();
        Row r21 = new Row(2);
        r21.gift = r20;
        this.rows.add(r21);
    L92:
        Adapter r110 = this.adapter;
        if (r110 == null) goto L129;
        r110.notifyDataSetChanged();
        return;
    L129:
        return;
    L84:
        r17 = "Коллекций: ";
        r18 = "Collections: ";
        goto L85
    L63:
        if (r0.giftsLoaded == false) goto L65;
    L67:
        Row r22 = new Row(4);
        if (this.priceBand == 0) goto L70;
    L75:
        String r23 = "Под выбранные фильтры ничего не подходит.";
        String r24 = "Nothing matches the filters.";
    L76:
        r22.text = IosgramConfig.t(r23, r24);
        this.rows.add(r22);
        goto L92
    L70:
        if (this.editionBand != 0) goto L75;
        if (r5.isEmpty() == false) goto L74;
        r23 = "Здесь пока пусто.";
        r24 = "Nothing here yet.";
        goto L76
    L74:
        r23 = "Коллекций с таким названием нет.";
        r24 = "No collections with this name.";
        goto L76
    L65:
        if (r0.gifts.isEmpty() == false) goto L67;
        this.rows.add(new Row(3));
        goto L92
    L50:
        if (r2 != 3) goto L52;
    L55:
        Collections.sort(r1, new IosgramGiftCatalogActivity$$ExternalSyntheticLambda1());
        goto L61
    L52:
        if (this.segment != 1) goto L54;
        if (r2 == 0) goto L55;
    L54:
        Collections.sort(r1, new IosgramGiftCatalogActivity$$ExternalSyntheticLambda2());
    L56:
        if (r2 != 1) goto L58;
        final int r25 = 1;
    L59:
        Collections.sort(r1, new IosgramGiftCatalogActivity$$ExternalSyntheticLambda11(r25));
        goto L61
    L58:
        r25 = -1;
        goto L59
    L5:
        r5 = r3.toLowerCase(Locale.ROOT);
        goto L6
    }

    static /* synthetic */ int lambda$rebuild$9(int r8, TL_stars.StarGift r9, TL_stars.StarGift r10) {
        long r0 = priceOf(r9);
        long r11 = priceOf(r10);
        boolean r5 = false;
        if (r0 > 0) goto L5;
        boolean r7 = true;
    L7:
        if (r11 > 0) goto L9;
        r5 = true;
    L9:
        if (r7 == r5) goto L15;
        if (r0 > 0) goto L12;
        return 1;
    L12:
        return -1;
    L15:
        return r8 * Long.compare(r0, r11);
    L5:
        r7 = false;
        goto L7
    }

    static /* synthetic */ int lambda$rebuild$10(TL_stars.StarGift r2, TL_stars.StarGift r3) {
        return Long.compare(editionOf(r2), editionOf(r3));
    }

    static /* synthetic */ int lambda$rebuild$11(TL_stars.StarGift r2, TL_stars.StarGift r3) {
        return Long.compare(r3.availability_resale, r2.availability_resale);
    }

    static /* synthetic */ int lambda$rebuild$12(TL_stars.StarGift r2, TL_stars.StarGift r3) {
        int r0 = Integer.compare(r3.first_sale_date, r2.first_sale_date);
        if (r0 == 0) goto L6;
        return r0;
    L6:
        return Long.compare(r3.id, r2.id);
    }

    private void open(TL_stars.StarGift r10) {
        IosgramCatalogUi.SearchField r0 = this.searchField;
        if (r0 == null) goto L6;
        AndroidUtilities.hideKeyboard(r0.edit);
    L6:
        if (r10.availability_resale <= 0) goto L10;
        BaseFragment.BottomSheetParams r1 = new BaseFragment.BottomSheetParams();
        r1.transitionFromLeft = true;
        r1.allowNestedScroll = false;
        showAsSheet(new ResaleGiftsFragment(UserConfig.getInstance(this.currentAccount).getClientUserId(), IosgramGiftArchive.name(r10), r10.id, getResourceProvider()), r1);
        return;
    L10:
        if (collectible(r10) == false) goto L13;
        String r11 = IosgramConfig.t("На маркете пока нет NFT этой коллекции.", "No NFTs of this collection are on sale yet.");
    L16:
        BulletinFactory.of(this).createSimpleBulletin(R$raw.info, r11).show();
        return;
    L13:
        if (r10.sold_out == false) goto L15;
        r11 = IosgramConfig.t("Подарок распродан, и улучшить его до NFT нельзя.", "This gift is sold out and cannot be upgraded to an NFT.");
        goto L16
    L15:
        r11 = IosgramConfig.t("Обычный подарок: его можно купить в меню «Подарок» в профиле или чате.", "A regular gift: buy it from the Gift menu in a profile or chat.");
        goto L16
    }
}
