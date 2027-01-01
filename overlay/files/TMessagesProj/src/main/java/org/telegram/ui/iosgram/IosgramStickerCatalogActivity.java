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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.EmojiPacksAlert;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.StickersAlert;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.telegram.tlgen.*;

/**
 * #74 O2: «Каталог стикеров» in Settings — popular (featured/trending) sticker and emoji sets with endless paging, a
 * server search over all public sets (messages.searchStickerSets / searchEmojiStickerSets) and a direct lookup by a
 * pack link or short name (t.me/addstickers/…, t.me/addemoji/…). Every set is an iOS plate: cover, title, count,
 * an «Добавить / Добавлено» capsule and a strip of five previews; a tap opens the set.
 */
public class IosgramStickerCatalogActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    public static String title() {
        return t("Каталог стикеров и эмодзи", "Sticker & Emoji Catalog"); // #76 Q8
    }

    private static final int TAB_STICKERS = 0, TAB_EMOJI = 1;
    private static final int T_HEADER = 0, T_SECTION = 1, T_SET = 2, T_LOADING = 3, T_EMPTY = 4;

    private int tab;
    private String query = "";

    private RecyclerListView listView;
    private Adapter adapter;
    private View headerView;
    private IosgramCatalogUi.SearchField searchField;

    @SuppressWarnings("unchecked")
    private final ArrayList<TLGen_StickerSetCovered>[] popular = new ArrayList[]{new ArrayList<>(), new ArrayList<>()};
    private final boolean[] endReached = new boolean[2];
    private boolean loadingMore;
    private int loadMoreReq;

    private final ArrayList<TLGen_StickerSetCovered> found = new ArrayList<>();
    private boolean searching;
    private int searchReq, linkReq;
    private String searchedFor;

    private static class Row {
        final int type;
        String text;
        TLGen_StickerSetCovered set;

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
        getNotificationCenter().addObserver(this, NotificationCenter.featuredStickersDidLoad);
        getNotificationCenter().addObserver(this, NotificationCenter.featuredEmojiDidLoad);
        getNotificationCenter().addObserver(this, NotificationCenter.stickersDidLoad);
        getNotificationCenter().addObserver(this, NotificationCenter.groupStickersDidLoad);
        fillPopularFromCache(TAB_STICKERS);
        fillPopularFromCache(TAB_EMOJI);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        getNotificationCenter().removeObserver(this, NotificationCenter.featuredStickersDidLoad);
        getNotificationCenter().removeObserver(this, NotificationCenter.featuredEmojiDidLoad);
        getNotificationCenter().removeObserver(this, NotificationCenter.stickersDidLoad);
        getNotificationCenter().removeObserver(this, NotificationCenter.groupStickersDidLoad);
        AndroidUtilities.cancelRunOnUIThread(searchRunnable);
        cancelRequests();
        super.onFragmentDestroy();
    }

    private final ArrayList<Integer> auxReqs = new ArrayList<>();

    private void cancelRequests() {
        if (searchReq != 0) getConnectionsManager().cancelRequest(searchReq, true);
        if (linkReq != 0) getConnectionsManager().cancelRequest(linkReq, true);
        searchReq = linkReq = 0;
        for (int i = 0; i < auxReqs.size(); i++) {
            getConnectionsManager().cancelRequest(auxReqs.get(i), true);
        }
        auxReqs.clear();
    }

    private void fillPopularFromCache(int which) {
        final ArrayList<TLGen_StickerSetCovered> src = which == TAB_EMOJI
            ? getMediaDataController().getFeaturedEmojiSets() : getMediaDataController().getFeaturedStickerSets();
        final HashSet<Long> have = new HashSet<>();
        for (TLGen_StickerSetCovered s : popular[which]) if (s.set != null) have.add(s.set.id);
        final ArrayList<TLGen_StickerSetCovered> merged = new ArrayList<>();
        if (src != null) {
            for (TLGen_StickerSetCovered s : src) {
                if (s != null && s.set != null && s.set.emojis == (which == TAB_EMOJI)) { // #76 Q8: only this tab's type
                    merged.add(s);
                    have.remove(s.set.id);
                }
            }
        }
        // keep the pages loaded beyond the cached head
        for (TLGen_StickerSetCovered s : popular[which]) {
            if (s.set != null && have.contains(s.set.id)) merged.add(s);
        }
        popular[which].clear();
        popular[which].addAll(merged);
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.featuredStickersDidLoad) {
            fillPopularFromCache(TAB_STICKERS);
            rebuild();
        } else if (id == NotificationCenter.featuredEmojiDidLoad) {
            fillPopularFromCache(TAB_EMOJI);
            rebuild();
        } else if (id == NotificationCenter.stickersDidLoad || id == NotificationCenter.groupStickersDidLoad) {
            if (listView != null) {
                for (int i = 0; i < listView.getChildCount(); i++) {
                    final View c = listView.getChildAt(i);
                    if (c instanceof SetCell) ((SetCell) c).updateButton();
                }
            }
        }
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

        searchField = new IosgramCatalogUi.SearchField(context, t("Название, ссылка или имя набора", "Name, link or set short name"), q -> {
            query = q;
            AndroidUtilities.cancelRunOnUIThread(searchRunnable);
            cancelRequests();
            found.clear();
            searchedFor = null;
            searching = !TextUtils.isEmpty(q);
            if (searching) AndroidUtilities.runOnUIThread(searchRunnable, 350);
            rebuild();
        });
        final IosgramCatalogUi.Segmented segmented = new IosgramCatalogUi.Segmented(context,
            new String[]{t("Стикеры", "Stickers"), t("Эмодзи", "Emoji")}, tab, idx -> {
                tab = idx;
                AndroidUtilities.cancelRunOnUIThread(searchRunnable);
                cancelRequests();
                found.clear();
                searchedFor = null;
                searching = !TextUtils.isEmpty(query);
                if (searching) AndroidUtilities.runOnUIThread(searchRunnable, 50);
                rebuild();
                if (listView != null) listView.scrollToPosition(0);
            });
        headerView = IosgramCatalogUi.header(context, searchField, segmented);
        headerView.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        listView = new RecyclerListView(context);
        final LinearLayoutManager lm = new LinearLayoutManager(context);
        listView.setLayoutManager(lm);
        listView.setItemAnimator(null);
        listView.setVerticalScrollBarEnabled(false);
        listView.setSelectorDrawableColor(0);
        listView.setAdapter(adapter = new Adapter());
        listView.setOnItemClickListener((view, position) -> {
            if (position < 0 || position >= rows.size()) return;
            final Row r = rows.get(position);
            if (r.type == T_SET && r.set != null) openSet(r.set);
        });
        listView.setOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING && searchField != null && searchField.edit.hasFocus()) {
                    AndroidUtilities.hideKeyboard(searchField.edit);
                }
            }

            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (!searching && lm.findLastVisibleItemPosition() >= rows.size() - 4) loadMore();
            }
        });
        frame.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        getMediaDataController().loadFeaturedStickers(false, false);
        getMediaDataController().loadFeaturedStickers(true, false);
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
    public void onPause() {
        super.onPause();
        if (searchField != null) AndroidUtilities.hideKeyboard(searchField.edit);
    }

    // ---- data ------------------------------------------------------------------------------------------------------

    private void loadMore() {
        if (loadingMore || tab != TAB_STICKERS || endReached[TAB_STICKERS]) return;
        loadingMore = true;
        final TLMethod_messages_getOldFeaturedStickers req = new TLMethod_messages_getOldFeaturedStickers();
        req.offset = popular[TAB_STICKERS].size();
        req.limit = 40;
        req.hash = 0;
        loadMoreReq = getConnectionsManager().sendRequest((org.telegram.tgnet.TLMethod<?>) req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            loadingMore = false;
            loadMoreReq = 0;
            if (res instanceof TLGen_messages_FeaturedStickers_featuredStickers) {
                final TLGen_messages_FeaturedStickers_featuredStickers r = (TLGen_messages_FeaturedStickers_featuredStickers) res;
                final HashSet<Long> have = new HashSet<>();
                for (TLGen_StickerSetCovered s : popular[TAB_STICKERS]) if (s.set != null) have.add(s.set.id);
                int added = 0;
                for (TLGen_StickerSetCovered s : r.sets) {
                    if (s != null && s.set != null && !s.set.emojis && have.add(s.set.id)) {
                        popular[TAB_STICKERS].add(s);
                        added++;
                    }
                }
                if (added == 0) endReached[TAB_STICKERS] = true;
            } else {
                endReached[TAB_STICKERS] = true;
            }
            rebuild();
        }));
        rebuild();
    }

    private static final Pattern LINK = Pattern.compile("(?:t(?:elegram)?\\.me/|tg://)(?:addstickers|addemoji)(?:\\?set=|/)([A-Za-z0-9_]{1,64})");
    private static final Pattern SHORT_NAME = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{2,63}$");

    private final Runnable searchRunnable = this::runSearch;

    private void runSearch() {
        final String q = query;
        if (TextUtils.isEmpty(q)) return;
        final int forTab = tab;
        final TLObject req;
        if (forTab == TAB_EMOJI) {
            final TLMethod_messages_searchEmojiStickerSets r = new TLMethod_messages_searchEmojiStickerSets();
            r.q = q;
            req = r;
        } else {
            final TLMethod_messages_searchStickerSets r = new TLMethod_messages_searchStickerSets();
            r.q = q;
            req = r;
        }
        // #76 Q8: the server index misses many sets — the own and the popular sets that match go first
        addLocalMatches(q, forTab);
        searchReq = getConnectionsManager().sendRequest((org.telegram.tgnet.TLMethod<?>) req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            searchReq = 0;
            if (!q.equals(query) || forTab != tab) return;
            if (res instanceof TLGen_messages_FoundStickerSets_foundStickerSets) {
                final HashSet<Long> have = new HashSet<>();
                for (TLGen_StickerSetCovered s : found) if (s.set != null) have.add(s.set.id);
                for (TLGen_StickerSetCovered s : ((TLGen_messages_FoundStickerSets_foundStickerSets) res).sets) {
                    if (s != null && s.set != null && s.set.emojis == (forTab == TAB_EMOJI) && have.add(s.set.id)) found.add(s);
                }
            }
            searchedFor = q;
            rebuild();
        }), ConnectionsManager.RequestFlagFailOnServerErrors);

        // #83 X12: the set index (searchStickerSets) knows mostly official / featured sets. User sets are found two more
        // ways — the sticker keyword search (any set whose stickers match, the same index the in-chat sticker search uses)
        // and pack links posted in public channels (how the sticker-catalogue sites find them).
        deepSearch(q, forTab);

        // a pack link or a short name: ask for that exact set too (it is not always in the search index)
        String shortName = null;
        final Matcher m = LINK.matcher(q);
        if (m.find()) {
            shortName = m.group(1);
        } else if (SHORT_NAME.matcher(q).matches()) {
            shortName = q;
        }
        if (shortName != null) {
            final TLMethod_messages_getStickerSet r = new TLMethod_messages_getStickerSet();
            final TLGen_InputStickerSet_inputStickerSetShortName in = new TLGen_InputStickerSet_inputStickerSetShortName();
            in.short_name = shortName;
            r.stickerset = in;
            linkReq = getConnectionsManager().sendRequest(r, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                linkReq = 0;
                if (!q.equals(query)) return;
                if (res instanceof TLRPC.TL_messages_stickerSet) {
                    final TLRPC.TL_messages_stickerSet set = (TLRPC.TL_messages_stickerSet) res;
                    if (set.set == null) return;
                    for (int i = 0; i < found.size(); i++) {
                        if (found.get(i).set != null && found.get(i).set.id == set.set.id) found.remove(i--);
                    }
                    final TLGen_StickerSetCovered_stickerSetFullCovered covered = new TLGen_StickerSetCovered_stickerSetFullCovered();
                    covered.set = set.set;
                    covered.documents = set.documents;
                    covered.packs = set.packs;
                    covered.keywords = set.keywords;
                    found.add(0, covered);
                    rebuild();
                }
            }), ConnectionsManager.RequestFlagFailOnServerErrors);
        }
    }


    private final HashSet<String> deepRequested = new HashSet<>();

    private void deepSearch(final String q, final int forTab) {
        deepRequested.clear();
        final TLMethod_messages_searchStickers ss = new TLMethod_messages_searchStickers();
        ss.emojis = forTab == TAB_EMOJI;
        ss.q = q;
        ss.emoticon = "";
        final String lang = org.telegram.messenger.LocaleController.getInstance().getCurrentLocaleInfo() != null
            ? org.telegram.messenger.LocaleController.getInstance().getCurrentLocaleInfo().getLangCode() : null;
        if (!TextUtils.isEmpty(lang)) ss.lang_code.add(lang);
        ss.limit = 100;
        getConnectionsManager().sendRequest(ss, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (!q.equals(query) || forTab != tab) return;
            if (res instanceof TLGen_messages_FoundStickers_foundStickers) {
                int asked = 0;
                for (TLRPC.Document d : ((TLGen_messages_FoundStickers_foundStickers) res).stickers) {
                    final TLGen_InputStickerSet in = org.telegram.messenger.MessageObject.getInputStickerSet(d);
                    if (in != null && asked < 16 && fetchDeepSet(in, q, forTab)) asked++;
                }
            }
        }));
        final String prefix = forTab == TAB_EMOJI ? "addemoji" : "addstickers";
        // pack links in the chats and channels you are in
        final TLMethod_messages_searchGlobal sg = new TLMethod_messages_searchGlobal();
        sg.q = prefix + " " + q;
        sg.filter = new TLGen_MessagesFilter_inputMessagesFilterUrl();
        sg.offset_peer = new TLGen_InputPeer_inputPeerEmpty();
        sg.limit = 50;
        auxReqs.add(getConnectionsManager().sendRequest(sg, (res, err) -> AndroidUtilities.runOnUIThread(() -> collectLinks(res, prefix, q, forTab))));
        // #97 (17): …and in ALL public channels, not only the ones you follow (channels.searchPosts — the public post
        // search; after the small free quota Telegram wants Premium for a text query, then the free hashtag search)
        final TLMethod_channels_searchPosts posts = new TLMethod_channels_searchPosts();
        posts.query = prefix + " " + q;
        posts.offset_peer = new TLGen_InputPeer_inputPeerEmpty();
        posts.limit = 100;
        auxReqs.add(getConnectionsManager().sendRequest(posts, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (res instanceof TLGen_messages_Messages && !((TLGen_messages_Messages) res).messages.isEmpty()) {
                collectLinks(res, prefix, q, forTab);
                return;
            }
            final String tag = q.replaceAll("[^\\p{L}\\p{N}_]", "");
            if (tag.length() < 2) return;
            for (String h : new String[]{tag, tag + (forTab == TAB_EMOJI ? "emoji" : "stickers"), (forTab == TAB_EMOJI ? "эмодзи" : "стикеры") + tag}) {
                final TLMethod_channels_searchPosts byTag = new TLMethod_channels_searchPosts();
                byTag.hashtag = h;
                byTag.offset_peer = new TLGen_InputPeer_inputPeerEmpty();
                byTag.limit = 100;
                auxReqs.add(getConnectionsManager().sendRequest(byTag, (r2, e2) -> AndroidUtilities.runOnUIThread(() -> collectLinks(r2, prefix, q, forTab))));
            }
        })));
    }

    private void collectLinks(TLObject res, String prefix, String q, int forTab) {
        if (!q.equals(query) || forTab != tab) return;
        if (!(res instanceof TLGen_messages_Messages)) return;
        final Pattern link = Pattern.compile("(?:t\\.me|telegram\\.me)/" + prefix + "/([A-Za-z0-9_]{3,64})", Pattern.CASE_INSENSITIVE);
        int asked = 0;
        for (TLRPC.Message msg : ((TLGen_messages_Messages) res).messages) {
            final StringBuilder text = new StringBuilder(msg.message != null ? msg.message : "");
            if (msg.entities != null) {
                for (TLRPC.MessageEntity e : msg.entities) {
                    if (e instanceof TLRPC.TL_messageEntityTextUrl && e.url != null) text.append(' ').append(e.url);
                }
            }
            final Matcher m = link.matcher(text);
            while (m.find() && asked < 24) {
                final TLGen_InputStickerSet_inputStickerSetShortName in = new TLGen_InputStickerSet_inputStickerSetShortName();
                in.short_name = m.group(1);
                if (fetchDeepSet(in, q, forTab)) asked++;
            }
        }
    }

    /** @return true when a request was sent (the set was not known / requested yet). */
    private boolean fetchDeepSet(TLGen_InputStickerSet in, final String q, final int forTab) {
        final String key = in instanceof TLGen_InputStickerSet_inputStickerSetID ? "id" + in.id
            : in instanceof TLGen_InputStickerSet_inputStickerSetShortName ? "sn" + in.short_name.toLowerCase() : null;
        if (key == null || !deepRequested.add(key)) return false;
        for (TLGen_StickerSetCovered c : found) {
            if (c.set == null) continue;
            if (in instanceof TLGen_InputStickerSet_inputStickerSetID && c.set.id == in.id) return false;
            if (in instanceof TLGen_InputStickerSet_inputStickerSetShortName && in.short_name.equalsIgnoreCase(c.set.short_name)) return false;
        }
        final TLMethod_messages_getStickerSet r = new TLMethod_messages_getStickerSet();
        r.stickerset = in;
        getConnectionsManager().sendRequest(r, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (!q.equals(query) || forTab != tab) return;
            if (!(res instanceof TLRPC.TL_messages_stickerSet)) return;
            final TLRPC.TL_messages_stickerSet set = (TLRPC.TL_messages_stickerSet) res;
            if (set.set == null || set.set.emojis != (forTab == TAB_EMOJI)) return;
            for (TLGen_StickerSetCovered c : found) {
                if (c.set != null && c.set.id == set.set.id) return;
            }
            final TLGen_StickerSetCovered_stickerSetFullCovered covered = new TLGen_StickerSetCovered_stickerSetFullCovered();
            covered.set = set.set;
            covered.documents = set.documents;
            covered.packs = set.packs;
            covered.keywords = set.keywords;
            found.add(covered);
            searchedFor = q;
            rebuild();
        }), ConnectionsManager.RequestFlagFailOnServerErrors);
        return true;
    }

    private static boolean matches(TLRPC.StickerSet set, String q) {
        if (set == null || q == null) return false;
        final String needle = q.trim().toLowerCase();
        if (needle.isEmpty()) return false;
        final String title = set.title != null ? set.title.toLowerCase() : "";
        final String shortName = set.short_name != null ? set.short_name.toLowerCase() : "";
        if (title.contains(needle) || shortName.contains(needle)) return true;
        // every word of the query somewhere in the title
        for (String w : needle.split("\\s+")) {
            if (!w.isEmpty() && !title.contains(w) && !shortName.contains(w)) return false;
        }
        return true;
    }

    private void addLocalMatches(String q, int forTab) {
        final HashSet<Long> have = new HashSet<>();
        for (TLGen_StickerSetCovered c : found) if (c.set != null) have.add(c.set.id);
        final ArrayList<TLRPC.TL_messages_stickerSet> own = getMediaDataController().getStickerSets(
            forTab == TAB_EMOJI ? org.telegram.messenger.MediaDataController.TYPE_EMOJIPACKS : org.telegram.messenger.MediaDataController.TYPE_IMAGE);
        if (own != null) {
            for (TLRPC.TL_messages_stickerSet set : own) {
                if (set == null || set.set == null || !matches(set.set, q) || !have.add(set.set.id)) continue;
                final TLGen_StickerSetCovered_stickerSetFullCovered covered = new TLGen_StickerSetCovered_stickerSetFullCovered();
                covered.set = set.set;
                covered.documents = set.documents;
                covered.packs = set.packs;
                covered.keywords = set.keywords;
                found.add(covered);
            }
        }
        for (TLGen_StickerSetCovered c : popular[forTab]) {
            if (c.set != null && matches(c.set, q) && have.add(c.set.id)) found.add(c);
        }
    }

    private void rebuild() {
        rows.clear();
        rows.add(new Row(T_HEADER));
        if (searching) {
            if (found.isEmpty()) {
                if (searchedFor == null || searchReq != 0 || linkReq != 0) {
                    rows.add(new Row(T_LOADING));
                } else {
                    final Row e = new Row(T_EMPTY);
                    e.text = t("Ничего не найдено. Попробуйте другое слово или вставьте ссылку на набор.", "Nothing found. Try another word or paste a set link.");
                    rows.add(e);
                }
            } else {
                final Row s = new Row(T_SECTION);
                s.text = t("Найдено: ", "Found: ") + found.size();
                rows.add(s);
                for (TLGen_StickerSetCovered c : found) {
                    final Row r = new Row(T_SET);
                    r.set = c;
                    rows.add(r);
                }
            }
        } else {
            final ArrayList<TLGen_StickerSetCovered> list = popular[tab];
            final Row s = new Row(T_SECTION);
            s.text = tab == TAB_EMOJI ? t("Популярные эмодзи", "Trending Emoji") : t("Популярные стикеры", "Trending Stickers");
            rows.add(s);
            if (list.isEmpty()) {
                rows.add(new Row(T_LOADING));
            } else {
                for (TLGen_StickerSetCovered c : list) {
                    final Row r = new Row(T_SET);
                    r.set = c;
                    rows.add(r);
                }
                if (tab == TAB_STICKERS && !endReached[TAB_STICKERS]) rows.add(new Row(T_LOADING));
            }
        }
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void openSet(TLGen_StickerSetCovered set) {
        if (getParentActivity() == null || isFinishing() || set == null || set.set == null) return;
        if (searchField != null) AndroidUtilities.hideKeyboard(searchField.edit);
        final TLGen_InputStickerSet input = MediaDataController.getInputStickerSet(set.set);
        if (set.set.emojis) {
            final ArrayList<TLGen_InputStickerSet> sets = new ArrayList<>();
            sets.add(input);
            showDialog(new EmojiPacksAlert(this, getParentActivity(), getResourceProvider(), sets));
        } else {
            showDialog(new StickersAlert(getParentActivity(), this, input, null, null, getResourceProvider(), false));
        }
    }

    private void toggle(TLGen_StickerSetCovered set) {
        if (set == null || set.set == null || getParentActivity() == null) return;
        final boolean installed = getMediaDataController().isStickerPackInstalled(set.set.id);
        if (installed) {
            getMediaDataController().toggleStickerSet(getParentActivity(), set, 0, this, false, true);
        } else {
            getMediaDataController().toggleStickerSet(getParentActivity(), set, 2, this, false, true);
        }
        AndroidUtilities.runOnUIThread(() -> {
            if (listView == null) return;
            for (int i = 0; i < listView.getChildCount(); i++) {
                final View c = listView.getChildAt(i);
                if (c instanceof SetCell) ((SetCell) c).updateButton();
            }
        }, 150);
    }

    // ---- cells -----------------------------------------------------------------------------------------------------

    private final HashSet<Long> fullRequested = new HashSet<>();

    private class SetCell extends FrameLayout {
        final BackupImageView cover;
        final TextView title, sub;
        final IosgramCatalogUi.Pill button;
        final IosgramCatalogUi.SquareImage[] previews = new IosgramCatalogUi.SquareImage[5];
        final LinearLayout strip;
        TLGen_StickerSetCovered set;

        SetCell(Context context) {
            super(context);
            setPadding(dp(16), dp(5), dp(16), dp(5));
            final FrameLayout card = new FrameLayout(context);
            card.setBackground(IosgramCatalogUi.plate(16));
            addView(card, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            cover = new BackupImageView(context);
            cover.setAspectFit(true);
            card.addView(cover, LayoutHelper.createFrame(48, 48, Gravity.LEFT | Gravity.TOP, 14, 12, 0, 0));
            title = new TextView(context);
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            title.setTypeface(IosFonts.semibold());
            title.setTextColor(IosgramCatalogUi.text());
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(title, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 74, 16, 120, 0));
            sub = new TextView(context);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            sub.setTypeface(IosFonts.regular());
            sub.setTextColor(IosgramCatalogUi.gray());
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(sub, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 74, 39, 120, 0));
            button = new IosgramCatalogUi.Pill(context);
            button.setOnClickListener(v -> toggle(set));
            card.addView(button, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 30, Gravity.RIGHT | Gravity.TOP, 0, 21, 14, 0));

            strip = new LinearLayout(context);
            strip.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < previews.length; i++) {
                previews[i] = new IosgramCatalogUi.SquareImage(context);
                previews[i].setAspectFit(true);
                strip.addView(previews[i], LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, i == 0 ? 0 : 6, 0, 0, 0));
            }
            card.addView(strip, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 14, 72, 14, 14));
        }

        void bind(TLGen_StickerSetCovered s) {
            set = s;
            title.setText(s.set.title);
            String count = LocaleController.formatPluralString(s.set.emojis ? "EmojiCount" : "Stickers", s.set.count);
            if (s.set.official) count = count + ", " + t("официальный", "official");
            sub.setText(count);
            final ArrayList<TLRPC.Document> docs = new ArrayList<>();
            if (s instanceof TLGen_StickerSetCovered_stickerSetFullCovered) {
                docs.addAll(((TLGen_StickerSetCovered_stickerSetFullCovered) s).documents);
            }
            if (docs.size() < previews.length) {
                // #83 X12: featured sets come with one cover only — the full set (cached by MediaDataController) gives 5
                final TLRPC.TL_messages_stickerSet full = getMediaDataController().getStickerSet(s.set, true);
                if (full != null && full.documents != null && full.documents.size() > docs.size()) {
                    docs.clear();
                    docs.addAll(full.documents);
                } else if (full == null && !fullRequested.contains(s.set.id)) {
                    fullRequested.add(s.set.id);
                    final TLGen_InputStickerSet_inputStickerSetID in = new TLGen_InputStickerSet_inputStickerSetID();
                    in.id = s.set.id;
                    in.access_hash = s.set.access_hash;
                    final TLGen_StickerSetCovered bound = s;
                    final long setId = s.set.id;
                    getMediaDataController().getStickerSet(in, null, false, res -> AndroidUtilities.runOnUIThread(() -> {
                        fullRequested.remove(setId);
                        if (res != null && set == bound) bind(bound);
                    }));
                }
            }
            if (docs.isEmpty() && s.covers != null) docs.addAll(s.covers);
            if (docs.isEmpty() && s.cover != null) docs.add(s.cover);
            TLRPC.Document coverDoc = s.cover;
            if (coverDoc == null) {
                for (TLRPC.Document d : docs) {
                    if (d.id == s.set.thumb_document_id) {
                        coverDoc = d;
                        break;
                    }
                }
            }
            if (coverDoc == null && !docs.isEmpty()) coverDoc = docs.get(0);
            IosgramCatalogUi.setSticker(cover, coverDoc, s, 48, false);
            int shown = 0;
            for (int i = 0; i < previews.length; i++) {
                final TLRPC.Document d = i < docs.size() ? docs.get(i) : null;
                previews[i].setVisibility(d != null ? VISIBLE : INVISIBLE);
                if (d != null) {
                    IosgramCatalogUi.setSticker(previews[i], d, s, 60, true);
                    shown++;
                } else {
                    previews[i].clearImage();
                }
            }
            strip.setVisibility(shown > 0 ? VISIBLE : GONE);
            final LayoutParams lp = (LayoutParams) cover.getLayoutParams();
            lp.bottomMargin = shown == 0 ? dp(12) : 0;
            updateButton();
        }

        void updateButton() {
            if (set == null || set.set == null) return;
            final boolean installed = getMediaDataController().isStickerPackInstalled(set.set.id);
            button.set(installed ? t("Добавлено", "Added") : t("Добавить", "Add"), !installed);
        }
    }

    private class Adapter extends RecyclerListView.SelectionAdapter {
        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return holder.getItemViewType() == T_SET;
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
                case T_HEADER:
                    if (headerView.getParent() instanceof ViewGroup) ((ViewGroup) headerView.getParent()).removeView(headerView);
                    v = headerView;
                    break;
                case T_SECTION:
                    v = IosgramCatalogUi.sectionHeader(parent.getContext());
                    break;
                case T_SET:
                    v = new SetCell(parent.getContext());
                    break;
                case T_LOADING: {
                    final FrameLayout f = new FrameLayout(parent.getContext());
                    final org.telegram.ui.Components.RadialProgressView p = new org.telegram.ui.Components.RadialProgressView(parent.getContext());
                    p.setSize(dp(26));
                    p.setProgressColor(IosgramCatalogUi.gray());
                    f.addView(p, LayoutHelper.createFrame(40, 40, Gravity.CENTER));
                    v = f;
                    v.setMinimumHeight(dp(80));
                    break;
                }
                default:
                    v = IosgramCatalogUi.emptyText(parent.getContext());
                    break;
            }
            if (v.getLayoutParams() == null || !(v.getLayoutParams() instanceof RecyclerView.LayoutParams)) {
                v.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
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
                case T_SET:
                    ((SetCell) holder.itemView).bind(r.set);
                    break;
            }
        }
    }
}
