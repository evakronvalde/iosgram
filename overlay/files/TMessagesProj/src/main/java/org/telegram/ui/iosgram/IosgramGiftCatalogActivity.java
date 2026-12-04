package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Gifts.ResaleGiftsFragment;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;

/**
 * #74 O2: «Каталог NFT-подарков» in Settings — every collectible gift collection Telegram has (the star gift catalog
 * from payments.getStarGifts plus the delisted/sold-out gifts iOSgram archived), as an iOS grid: the gift sticker, the
 * collection name, how many are on the market or the edition size, and the lowest market price. Segments: collections
 * (upgradable), on the market (resale > 0) and all gifts; a search over the names. A tap opens the collection's
 * market (the stock ResaleGiftsFragment: every NFT of the collection with models, backdrops, symbols and prices).
 */
public class IosgramGiftCatalogActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    public static String title() {
        return t("Каталог NFT-подарков", "NFT Gift Catalog");
    }

    private static final int SEG_COLLECTIONS = 0, SEG_MARKET = 1, SEG_ALL = 2;
    private static final int T_HEADER = 0, T_SECTION = 1, T_GIFT = 2, T_LOADING = 3, T_EMPTY = 4;

    private int segment = SEG_COLLECTIONS;
    private String query = "";

    // #83 X13: filters — sort, price band, edition size
    private static final int SORT_NEW = 0, SORT_CHEAP = 1, SORT_EXPENSIVE = 2, SORT_MARKET = 3, SORT_RARE = 4;
    private static final long[][] PRICE_BANDS = {{0, Long.MAX_VALUE}, {0, 1000}, {1000, 10000}, {10000, 100000}, {100000, Long.MAX_VALUE}};
    private static final long[][] EDITION_BANDS = {{0, Long.MAX_VALUE}, {1, 10000}, {10000, 100000}, {100000, Long.MAX_VALUE - 1}, {Long.MAX_VALUE, Long.MAX_VALUE}};
    private int sort = SORT_NEW, priceBand, editionBand;
    private TextView sortChip, priceChip, editionChip, resetChip;

    private RecyclerListView listView;
    private Adapter adapter;
    private View headerView;
    private IosgramCatalogUi.SearchField searchField;

    private static class Row {
        final int type;
        String text;
        TL_stars.StarGift gift;

        Row(int type) {
            this.type = type;
        }
    }

    private final ArrayList<Row> rows = new ArrayList<>();

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public boolean onFragmentCreate() {
        getNotificationCenter().addObserver(this, NotificationCenter.starGiftsLoaded);
        StarsController.getInstance(currentAccount).loadStarGifts();
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        getNotificationCenter().removeObserver(this, NotificationCenter.starGiftsLoaded);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.starGiftsLoaded) rebuild();
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(title());
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        final FrameLayout frame = new FrameLayout(context);
        frame.setBackgroundColor(IosgramCatalogUi.pageColor());
        fragmentView = frame;

        searchField = new IosgramCatalogUi.SearchField(context, t("Поиск коллекций", "Search Collections"), q -> {
            query = q;
            rebuild();
        });
        final IosgramCatalogUi.Segmented segmented = new IosgramCatalogUi.Segmented(context,
            new String[]{t("Коллекции", "Collections"), t("На маркете", "On Sale"), t("Все", "All")}, segment, idx -> {
                segment = idx;
                rebuild();
                if (listView != null) listView.scrollToPosition(0);
            });
        headerView = IosgramCatalogUi.header(context, searchField, segmented);
        ((LinearLayout) headerView).addView(filterRow(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 34, 0, 10, 0, 2));
        headerView.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        listView = new RecyclerListView(context);
        final GridLayoutManager lm = new GridLayoutManager(context, 3);
        lm.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return position >= 0 && position < rows.size() && rows.get(position).type == T_GIFT ? 1 : 3;
            }
        });
        listView.setLayoutManager(lm);
        listView.setItemAnimator(null);
        listView.setVerticalScrollBarEnabled(false);
        listView.setSelectorDrawableColor(0);
        listView.setPadding(dp(11), listView.getPaddingTop(), dp(11), listView.getPaddingBottom());
        listView.setClipToPadding(false);
        listView.setAdapter(adapter = new Adapter());
        listView.setOnItemClickListener((view, position) -> {
            if (position < 0 || position >= rows.size()) return;
            final Row r = rows.get(position);
            if (r.type == T_GIFT && r.gift != null) open(r.gift);
        });
        listView.setOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING && searchField != null && searchField.edit.hasFocus()) {
                    AndroidUtilities.hideKeyboard(searchField.edit);
                }
            }
        });
        frame.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        rebuild();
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
    public void onInsets(int left, int top, int right, int bottom) {
        super.onInsets(left, top, right, bottom);
        // the glass helper resets the side padding; the grid keeps 11 + 5 = 16 dp from the screen edges
        if (listView != null) {
            listView.setPadding(dp(11), listView.getPaddingTop(), dp(11), listView.getPaddingBottom());
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        StarsController.getInstance(currentAccount).loadStarGifts();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (searchField != null) AndroidUtilities.hideKeyboard(searchField.edit);
    }

    // ---- data ------------------------------------------------------------------------------------------------------

    private static boolean collectible(TL_stars.StarGift g) {
        return g.can_upgrade || g.upgrade_stars > 0 || g.availability_resale > 0 || g.upgrade_variants > 0;
    }

    private ArrayList<TL_stars.StarGift> source() {
        final ArrayList<TL_stars.StarGift> all = new ArrayList<>();
        final HashSet<Long> ids = new HashSet<>();
        for (TL_stars.StarGift g : StarsController.getInstance(currentAccount).gifts) {
            if (g instanceof TL_stars.TL_starGift && ids.add(g.id)) all.add(g);
        }
        // gifts that left the catalog are still collections on the market — iOSgram's archive remembers them
        try {
            for (IosgramGiftArchive.Entry e : IosgramGiftArchive.list(IosgramGiftArchive.FILTER_ALL, IosgramGiftArchive.H_NONE)) {
                if (e.gift instanceof TL_stars.TL_starGift && ids.add(e.gift.id)) all.add(e.gift);
            }
        } catch (Throwable ignore) {
        }
        return all;
    }

    // ---- filters -----------------------------------------------------------------------------------------------------

    private static String sortName(int s) {
        switch (s) {
            case SORT_CHEAP: return t("Сначала дешёвые", "Cheapest First");
            case SORT_EXPENSIVE: return t("Сначала дорогие", "Most Expensive First");
            case SORT_MARKET: return t("Больше на маркете", "Most on Sale");
            case SORT_RARE: return t("Сначала редкие", "Rarest First");
            default: return t("Сначала новые", "Newest First");
        }
    }

    private static String priceName(int b) {
        switch (b) {
            case 1: return t("до ⭐ 1 000", "up to ⭐ 1,000");
            case 2: return "⭐ 1 000 – 10 000";
            case 3: return "⭐ 10 000 – 100 000";
            case 4: return t("от ⭐ 100 000", "⭐ 100,000+");
            default: return t("Любая цена", "Any Price");
        }
    }

    private static String editionName(int b) {
        switch (b) {
            case 1: return t("Тираж до 10 тыс.", "Edition < 10K");
            case 2: return t("Тираж 10–100 тыс.", "Edition 10K–100K");
            case 3: return t("Тираж от 100 тыс.", "Edition 100K+");
            case 4: return t("Без лимита", "Unlimited");
            default: return t("Любой тираж", "Any Edition");
        }
    }

    /** The price used by the filters: the lowest market price when on sale, the catalog price otherwise. */
    private static long priceOf(TL_stars.StarGift g) {
        if (g.availability_resale > 0 && g.resell_min_stars > 0) return g.resell_min_stars;
        return g.stars;
    }

    private static long editionOf(TL_stars.StarGift g) {
        return g.availability_total > 0 ? g.availability_total : Long.MAX_VALUE;
    }

    private TextView chip(Context context, Runnable onClick) {
        final TextView v = new TextView(context);
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        v.setTypeface(IosFonts.medium());
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setPadding(dp(13), 0, dp(13), 0);
        v.setOnClickListener(x -> onClick.run());
        return v;
    }

    private View filterRow(Context context) {
        final android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(context);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        hs.setPadding(dp(16), 0, dp(16), 0);
        final LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        sortChip = chip(context, () -> showMenu(sortChip, 0));
        priceChip = chip(context, () -> showMenu(priceChip, 1));
        editionChip = chip(context, () -> showMenu(editionChip, 2));
        resetChip = chip(context, () -> {
            sort = SORT_NEW;
            priceBand = editionBand = 0;
            updateChips();
            rebuild();
        });
        row.addView(sortChip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 34, 0, 0, 8, 0));
        row.addView(priceChip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 34, 0, 0, 8, 0));
        row.addView(editionChip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 34, 0, 0, 8, 0));
        row.addView(resetChip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 34));
        updateChips();
        return hs;
    }

    private void styleChip(TextView v, String text, boolean active) {
        if (v == null) return;
        final int accent = IosColors.accent();
        final android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(17));
        bg.setColor(active ? accent : IosgramCatalogUi.plateColor());
        v.setBackground(bg);
        v.setTextColor(active ? 0xFFFFFFFF : IosgramCatalogUi.text());
        v.setText(Emoji.replaceEmoji(text + "  ▾", v.getPaint().getFontMetricsInt(), false));
    }

    private void updateChips() {
        styleChip(sortChip, "⇅ " + sortName(sort), sort != SORT_NEW);
        styleChip(priceChip, priceName(priceBand), priceBand != 0);
        styleChip(editionChip, editionName(editionBand), editionBand != 0);
        if (resetChip != null) {
            final boolean any = sort != SORT_NEW || priceBand != 0 || editionBand != 0;
            resetChip.setVisibility(any ? View.VISIBLE : View.GONE);
            final android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setCornerRadius(dp(17));
            bg.setColor(IosgramCatalogUi.plateColor());
            resetChip.setBackground(bg);
            resetChip.setTextColor(IosColors.accent());
            resetChip.setText(t("Сбросить", "Reset"));
        }
    }

    private void showMenu(View anchor, int which) {
        if (searchField != null) AndroidUtilities.hideKeyboard(searchField.edit);
        final org.telegram.ui.Components.ItemOptions o = org.telegram.ui.Components.ItemOptions.makeOptions(this, anchor);
        final int n = which == 0 ? 5 : 5;
        for (int i = 0; i < n; i++) {
            final int idx = i;
            final String label = which == 0 ? sortName(i) : which == 1 ? priceName(i) : editionName(i);
            final boolean checked = which == 0 ? sort == i : which == 1 ? priceBand == i : editionBand == i;
            o.addChecked(checked, label, () -> {
                if (which == 0) sort = idx;
                else if (which == 1) priceBand = idx;
                else editionBand = idx;
                updateChips();
                rebuild();
                if (listView != null) listView.scrollToPosition(0);
            });
        }
        o.setGravity(Gravity.LEFT);
        o.show();
    }

    private void rebuild() {
        rows.clear();
        rows.add(new Row(T_HEADER));
        final StarsController sc = StarsController.getInstance(currentAccount);
        final ArrayList<TL_stars.StarGift> list = new ArrayList<>();
        final String q = query == null ? "" : query.toLowerCase(Locale.ROOT);
        for (TL_stars.StarGift g : source()) {
            if (segment == SEG_COLLECTIONS && !collectible(g)) continue;
            if (segment == SEG_MARKET && g.availability_resale <= 0) continue;
            if (!q.isEmpty()) {
                final String name = IosgramGiftArchive.name(g).toLowerCase(Locale.ROOT);
                if (!name.contains(q) && !(g.title != null && g.title.toLowerCase(Locale.ROOT).contains(q))) continue;
            }
            if (priceBand != 0) {
                final long p = priceOf(g);
                if (p <= 0 || p < PRICE_BANDS[priceBand][0] || p >= PRICE_BANDS[priceBand][1]) continue;
            }
            if (editionBand != 0) {
                final long e = editionOf(g);
                if (editionBand == 4 ? e != Long.MAX_VALUE : (e < EDITION_BANDS[editionBand][0] || e >= EDITION_BANDS[editionBand][1])) continue;
            }
            list.add(g);
        }
        if (sort == SORT_CHEAP || sort == SORT_EXPENSIVE) {
            final int dir = sort == SORT_CHEAP ? 1 : -1;
            Collections.sort(list, (a, b) -> {
                final long pa = priceOf(a), pb = priceOf(b);
                if ((pa <= 0) != (pb <= 0)) return pa <= 0 ? 1 : -1; // gifts without a price go last
                return dir * Long.compare(pa, pb);
            });
        } else if (sort == SORT_RARE) {
            Collections.sort(list, (a, b) -> Long.compare(editionOf(a), editionOf(b)));
        } else if (sort == SORT_MARKET || segment == SEG_MARKET && sort == SORT_NEW) {
            Collections.sort(list, (a, b) -> Long.compare(b.availability_resale, a.availability_resale));
        } else {
            Collections.sort(list, (a, b) -> {
                final int c = Integer.compare(b.first_sale_date, a.first_sale_date);
                return c != 0 ? c : Long.compare(b.id, a.id);
            });
        }
        if (list.isEmpty()) {
            if (!sc.giftsLoaded && sc.gifts.isEmpty()) {
                rows.add(new Row(T_LOADING));
            } else {
                final Row e = new Row(T_EMPTY);
                e.text = (priceBand != 0 || editionBand != 0) ? t("Под выбранные фильтры ничего не подходит.", "Nothing matches the filters.") : q.isEmpty() ? t("Здесь пока пусто.", "Nothing here yet.") : t("Коллекций с таким названием нет.", "No collections with this name.");
                rows.add(e);
            }
        } else {
            final Row s = new Row(T_SECTION);
            long onSale = 0;
            for (TL_stars.StarGift g : list) onSale += Math.max(0, g.availability_resale);
            s.text = (segment == SEG_ALL ? t("Подарков: ", "Gifts: ") : t("Коллекций: ", "Collections: ")) + list.size()
                + (onSale > 0 ? t(" · на маркете ", " · on sale ") + LocaleController.formatNumber(onSale, ' ') : "");
            rows.add(s);
            for (TL_stars.StarGift g : list) {
                final Row r = new Row(T_GIFT);
                r.gift = g;
                rows.add(r);
            }
        }
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void open(TL_stars.StarGift gift) {
        if (searchField != null) AndroidUtilities.hideKeyboard(searchField.edit);
        if (gift.availability_resale > 0) {
            final BaseFragment.BottomSheetParams params = new BaseFragment.BottomSheetParams();
            params.transitionFromLeft = true;
            params.allowNestedScroll = false;
            final ResaleGiftsFragment fragment = new ResaleGiftsFragment(UserConfig.getInstance(currentAccount).getClientUserId(),
                IosgramGiftArchive.name(gift), gift.id, getResourceProvider());
            showAsSheet(fragment, params);
        } else {
            final String info;
            if (collectible(gift)) {
                info = t("На маркете пока нет NFT этой коллекции.", "No NFTs of this collection are on sale yet.");
            } else if (gift.sold_out) {
                info = t("Подарок распродан, и улучшить его до NFT нельзя.", "This gift is sold out and cannot be upgraded to an NFT.");
            } else {
                info = t("Обычный подарок: его можно купить в меню «Подарок» в профиле или чате.", "A regular gift: buy it from the Gift menu in a profile or chat.");
            }
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, info).show();
        }
    }

    // ---- cells -----------------------------------------------------------------------------------------------------

    private class GiftCell extends FrameLayout {
        final IosgramCatalogUi.SquareImage image;
        final TextView title, sub, price;

        GiftCell(Context context) {
            super(context);
            setPadding(dp(5), dp(5), dp(5), dp(5));
            final LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setBackground(IosgramCatalogUi.plate(16));
            card.setPadding(dp(8), dp(10), dp(8), dp(10));
            addView(card, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            image = new IosgramCatalogUi.SquareImage(context);
            image.setAspectFit(true);
            card.addView(image, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 10, 0, 10, 6));
            title = new TextView(context);
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            title.setTypeface(IosFonts.semibold());
            title.setTextColor(IosgramCatalogUi.text());
            title.setGravity(Gravity.CENTER);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setMinLines(2);
            card.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            sub = new TextView(context);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            sub.setTypeface(IosFonts.regular());
            sub.setTextColor(IosgramCatalogUi.gray());
            sub.setGravity(Gravity.CENTER);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
            price = new TextView(context);
            price.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            price.setTypeface(IosFonts.semibold());
            price.setGravity(Gravity.CENTER);
            price.setSingleLine(true);
            price.setPadding(dp(9), 0, dp(9), 0);
            card.addView(price, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 24, Gravity.CENTER_HORIZONTAL, 0, 7, 0, 0));
        }

        void bind(TL_stars.StarGift g) {
            IosgramCatalogUi.setSticker(image, g.sticker, g, 96, false);
            title.setText(Emoji.replaceEmoji(IosgramGiftArchive.name(g), title.getPaint().getFontMetricsInt(), false));
            final String subText;
            if (g.availability_resale > 0) {
                subText = LocaleController.formatNumber(g.availability_resale, ' ') + t(" в продаже", " on sale");
            } else if (g.availability_total > 0) {
                subText = t("Тираж ", "Edition ") + LocaleController.formatNumber(g.availability_total, ' ');
            } else {
                subText = t("Без лимита", "Unlimited");
            }
            sub.setText(subText);
            final android.graphics.drawable.GradientDrawable pbg = new android.graphics.drawable.GradientDrawable();
            pbg.setCornerRadius(dp(12));
            final CharSequence priceText;
            final int accent = IosColors.accent();
            if (g.availability_resale > 0 && g.resell_min_stars > 0) {
                priceText = t("от ⭐ ", "from ⭐ ") + LocaleController.formatNumber(g.resell_min_stars, ' ');
                pbg.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 0x2A));
                price.setTextColor(accent);
            } else if (!g.sold_out && g.stars > 0) {
                priceText = "⭐ " + LocaleController.formatNumber(g.stars, ' ');
                pbg.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(0xFFFFB300, 0x2A));
                price.setTextColor(0xFFE6A100);
            } else {
                priceText = t("распродан", "sold out");
                pbg.setColor(IosgramCatalogUi.dark() ? 0x29767680 : 0x14767680);
                price.setTextColor(IosgramCatalogUi.gray());
            }
            price.setBackground(pbg);
            price.setText(Emoji.replaceEmoji(priceText, price.getPaint().getFontMetricsInt(), false));
        }
    }

    private class Adapter extends RecyclerListView.SelectionAdapter {
        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return holder.getItemViewType() == T_GIFT;
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        @Override
        public int getItemViewType(int position) {
            return rows.get(position).type;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final View v;
            switch (viewType) {
                case T_HEADER: {
                    if (headerView.getParent() instanceof ViewGroup) ((ViewGroup) headerView.getParent()).removeView(headerView);
                    // the list has an 11 dp side padding for the grid; the header undoes it
                    final FrameLayout wrap = new FrameLayout(parent.getContext());
                    wrap.setClipChildren(false);
                    wrap.addView(headerView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, -11, 0, -11, 0));
                    v = wrap;
                    break;
                }
                case T_SECTION: {
                    final TextView tv = IosgramCatalogUi.sectionHeader(parent.getContext());
                    tv.setPadding(dp(21), dp(18), dp(21), dp(4));
                    v = tv;
                    break;
                }
                case T_GIFT:
                    v = new GiftCell(parent.getContext());
                    break;
                case T_LOADING: {
                    final FrameLayout f = new FrameLayout(parent.getContext());
                    final org.telegram.ui.Components.RadialProgressView p = new org.telegram.ui.Components.RadialProgressView(parent.getContext());
                    p.setSize(dp(26));
                    p.setProgressColor(IosgramCatalogUi.gray());
                    f.addView(p, LayoutHelper.createFrame(40, 40, Gravity.CENTER));
                    f.setMinimumHeight(dp(120));
                    v = f;
                    break;
                }
                default:
                    v = IosgramCatalogUi.emptyText(parent.getContext());
                    break;
            }
            v.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            final Row r = rows.get(position);
            switch (r.type) {
                case T_SECTION:
                case T_EMPTY:
                    ((TextView) holder.itemView).setText(r.text);
                    break;
                case T_GIFT:
                    ((GiftCell) holder.itemView).bind(r.gift);
                    break;
            }
        }
    }
}
