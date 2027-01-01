package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.SimpleActionBarMenu;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ShareAlert;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iosgram.music.IosgramMusicAlbum;
import org.telegram.ui.iosgram.music.IosgramMusicArtist;
import org.telegram.ui.iosgram.music.IosgramMusicCatalogSheets;
import org.telegram.ui.iosgram.music.IosgramMusicProvider;
import org.telegram.ui.iosgram.music.IosgramMusicProviders;
import org.telegram.ui.iosgram.music.IosgramMusicStream;
import org.telegram.ui.iosgram.music.IosgramMusicTrack;
import org.telegram.ui.iosgram.music.YandexMusicProvider;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

/**
 * F4.4 «Моя музыка» — the music library of the account in the style of the Apple Music «Медиатека» (iOS 26):
 * pink section rows (Плейлисты · Артисты · Альбомы · Песни · Любимые · Загружено), «Недавно добавленные» as a cover
 * grid, album / playlist pages with a big cover and «Слушать / Перемешать», a floating mini player capsule.
 * One class for every page: {@link #mode} chooses the content.
 */
public class IosgramMyMusicActivity extends BaseFragment implements IosgramMusicLibrary.Listener, IosgramMusicLikes.Listener, NotificationCenter.NotificationCenterDelegate, org.telegram.ui.MainTabsActivity.TabFragmentDelegate, IosgramMusicProviders.PlaybackListener {

    public static final int MODE_LIBRARY = 0, MODE_PLAYLISTS = 1, MODE_ARTISTS = 2, MODE_ALBUMS = 3, MODE_SONGS = 4,
        MODE_DOWNLOADED = 5, MODE_FAVORITES = 6, MODE_ARTIST = 7, MODE_ALBUM = 8, MODE_PLAYLIST = 9, MODE_PICK = 10,
        MODE_SAF = 11;

    /** #68: the Telegram accent instead of the Apple Music pink */
    private static int accent() {
        return org.telegram.ui.ios.IosColors.accent();
    }
    private static final int ID_MORE = 1, ID_DONE = 2, ID_ALBUM_MORE = 3, ID_SOURCES = 4, ID_SAF_MANAGE = 5;

    public static String title() {
        return t("Моя музыка", "My Music");
    }

    private final int mode;
    private final String param;
    private final long playlistId;

    private RecyclerListView listView;
    private Adapter adapter;
    private GridLayoutManager layoutManager;
    private MiniPlayer miniPlayer;
    private ScopeBarCell floatingScopeBar;
    private View searchHeaderScrim;
    private int lastTopInset;
    private int lastScopeBarHeightPx;
    private SearchField searchField;
    private String query = "";
    private final ArrayList<Item> items = new ArrayList<>();
    /** the tracks of the page in the order they play */
    private ArrayList<IosgramMusicLibrary.Track> pageTracks = new ArrayList<>();
    private boolean rebuildScheduled;
    /** #72 M3: «Недавно добавленные» (0) / «Недавно прослушанные» (1) */
    private int recentTab;
    private int lastBottomInset;
    private boolean searchFocused;
    private long lastPreviewNotifiedDocId;
    /** Strict single-provider scoped search state with monotonic session ID & pagination */
    private String searchScope;
    private IosgramMusicProvider.SearchCategory searchCategory = IosgramMusicProvider.SearchCategory.ALL;
    private long activeSearchSessionId;
    private String serverQuery;
    private boolean serverLoading;
    private boolean catalogLoadingMore;
    private boolean catalogHasMore;
    private String catalogNextCursor;
    private boolean forceNextSearchRefresh;
    private final ArrayList<IosgramMusicLibrary.Track> serverTracks = new ArrayList<>();
    private final ArrayList<IosgramMusicLibrary.Track> botTracks = new ArrayList<>();
    private final ArrayList<IosgramMusicAlbum> catalogAlbums = new ArrayList<>();
    private final ArrayList<IosgramMusicAlbum> catalogPlaylists = new ArrayList<>();
    private final ArrayList<IosgramMusicArtist> catalogArtists = new ArrayList<>();
    private IosgramMusicProvider.ErrorKind catalogErrorKind = IosgramMusicProvider.ErrorKind.NONE;
    private String nativeSearchError;
    /** 33f #7: the songs of each «Плейлисты по вкусам» tile */
    private final java.util.HashMap<String, ArrayList<IosgramMusicLibrary.Track>> mixLists = new java.util.HashMap<>();

    private String ensureSearchScope() {
        if (TextUtils.isEmpty(searchScope)) {
            searchScope = IosgramMusicProviders.getSelectedSearchScope();
        }
        if (IosgramMusicProviders.SCOPE_TELEGRAM.equals(searchScope) && !IosgramMusicProviders.telegramChannelSearchEnabled()) {
            searchScope = IosgramMusicProviders.getSelectedSearchScope();
        }
        if (!IosgramMusicProviders.SCOPE_ALL.equals(searchScope)
            && !IosgramMusicProviders.SCOPE_LIBRARY.equals(searchScope)
            && !IosgramMusicProviders.SCOPE_TELEGRAM.equals(searchScope)) {
            final IosgramMusicProvider p = IosgramMusicProviders.get(searchScope);
            if (p == null || !IosgramMusicProviders.isProviderEnabled(p.id())) {
                searchScope = IosgramMusicProviders.getSelectedSearchScope();
            }
        }
        final ArrayList<IosgramMusicProvider.SearchCategory> cats = IosgramMusicProviders.categoriesForScope(searchScope);
        if (!cats.contains(searchCategory)) {
            searchCategory = IosgramMusicProvider.SearchCategory.ALL;
        }
        return searchScope;
    }

    private void clearCatalogState() {
        serverTracks.clear();
        botTracks.clear();
        catalogAlbums.clear();
        catalogPlaylists.clear();
        catalogArtists.clear();
        catalogNextCursor = null;
        catalogHasMore = false;
        catalogLoadingMore = false;
        catalogErrorKind = IosgramMusicProvider.ErrorKind.NONE;
        nativeSearchError = null;
    }

    private void selectSearchScope(String newScope) {
        if (TextUtils.isEmpty(newScope) || newScope.equals(searchScope)) return;
        searchScope = newScope;
        IosgramMusicProviders.setSelectedSearchScope(newScope);
        final ArrayList<IosgramMusicProvider.SearchCategory> cats = IosgramMusicProviders.categoriesForScope(searchScope);
        if (!cats.contains(searchCategory)) {
            searchCategory = IosgramMusicProvider.SearchCategory.ALL;
        }
        AndroidUtilities.cancelRunOnUIThread(serverSearchRunnable);
        activeSearchSessionId = IosgramMusicProviders.beginNewSearchSession();
        clearCatalogState();
        if (!TextUtils.isEmpty(query) && !IosgramMusicProviders.SCOPE_LIBRARY.equals(searchScope)) {
            serverQuery = query;
            serverLoading = true;
            forceNextSearchRefresh = false;
            rebuild();
            AndroidUtilities.runOnUIThread(serverSearchRunnable);
        } else {
            serverQuery = null;
            serverLoading = false;
            rebuild();
        }
    }

    private void selectSearchCategory(IosgramMusicProvider.SearchCategory newCat) {
        if (newCat == null || newCat == searchCategory) return;
        searchCategory = newCat;
        if (IosgramMusicProviders.SCOPE_LIBRARY.equals(ensureSearchScope())) {
            rebuild();
            return;
        }
        AndroidUtilities.cancelRunOnUIThread(serverSearchRunnable);
        activeSearchSessionId = IosgramMusicProviders.beginNewSearchSession();
        clearCatalogState();
        if (!TextUtils.isEmpty(query)) {
            serverQuery = query;
            serverLoading = true;
            forceNextSearchRefresh = false;
            rebuild();
            AndroidUtilities.runOnUIThread(serverSearchRunnable);
        } else {
            serverQuery = null;
            serverLoading = false;
            rebuild();
        }
    }

    private void retryCurrentSearch() {
        if (TextUtils.isEmpty(query)) return;
        AndroidUtilities.cancelRunOnUIThread(serverSearchRunnable);
        activeSearchSessionId = IosgramMusicProviders.beginNewSearchSession();
        clearCatalogState();
        serverQuery = query;
        serverLoading = true;
        forceNextSearchRefresh = true;
        rebuild();
        AndroidUtilities.runOnUIThread(serverSearchRunnable);
    }

    private void requestNextCatalogPage() {
        if (serverLoading || catalogLoadingMore || !catalogHasMore || TextUtils.isEmpty(catalogNextCursor)) return;
        final String scope = ensureSearchScope();
        if (IosgramMusicProviders.SCOPE_LIBRARY.equals(scope)
            || IosgramMusicProviders.SCOPE_TELEGRAM.equals(scope)
            || IosgramMusicProviders.SCOPE_ALL.equals(scope)) return;
        final String q = serverQuery;
        if (TextUtils.isEmpty(q)) return;
        final long sid = activeSearchSessionId;
        final String cursor = catalogNextCursor;
        catalogLoadingMore = true;
        rebuild();
        IosgramMusicProviders.searchScoped(scope, q, searchCategory, cursor, sid, false, res -> {
            if (sid != activeSearchSessionId || !q.equals(serverQuery)) return;
            catalogLoadingMore = false;
            if (res == null) {
                catalogHasMore = false;
                catalogNextCursor = null;
                rebuild();
                return;
            }
            if (res.errorKind != IosgramMusicProvider.ErrorKind.NONE && res.isEmpty()) {
                catalogHasMore = false;
                if (getParentActivity() != null && !TextUtils.isEmpty(res.errorSummary)) {
                    BulletinFactory.of(this).createErrorBulletin(res.errorSummary).show();
                }
                rebuild();
                return;
            }
            final java.util.HashSet<Long> seenDocs = new java.util.HashSet<>();
            for (IosgramMusicLibrary.Track existing : botTracks) seenDocs.add(existing.docId);
            for (IosgramMusicTrack mtr : res.tracks) {
                final IosgramMusicLibrary.Track dto = IosgramMusicLibrary.buildNativeTrackDto(currentAccount, mtr);
                if (dto != null && seenDocs.add(dto.docId)) {
                    botTracks.add(dto);
                }
            }
            final java.util.HashSet<String> seenAlbums = new java.util.HashSet<>();
            for (IosgramMusicAlbum a : catalogAlbums) seenAlbums.add(a.providerId + ":" + a.albumId);
            for (IosgramMusicAlbum a : res.albums) {
                if (a != null && seenAlbums.add(a.providerId + ":" + a.albumId)) catalogAlbums.add(a);
            }
            final java.util.HashSet<String> seenPlaylists = new java.util.HashSet<>();
            for (IosgramMusicAlbum p : catalogPlaylists) seenPlaylists.add(p.providerId + ":" + p.albumId);
            for (IosgramMusicAlbum p : res.playlists) {
                if (p != null && seenPlaylists.add(p.providerId + ":" + p.albumId)) catalogPlaylists.add(p);
            }
            final java.util.HashSet<String> seenArtists = new java.util.HashSet<>();
            for (IosgramMusicArtist ar : catalogArtists) seenArtists.add(ar.providerId + ":" + ar.artistId);
            for (IosgramMusicArtist ar : res.artists) {
                if (ar != null && seenArtists.add(ar.providerId + ":" + ar.artistId)) catalogArtists.add(ar);
            }
            catalogNextCursor = res.nextCursor;
            catalogHasMore = res.hasMore && !TextUtils.isEmpty(res.nextCursor);
            rebuild();
        });
    }

    private final Runnable serverSearchRunnable = () -> {
        final String q = serverQuery;
        if (TextUtils.isEmpty(q)) return;
        final String scope = ensureSearchScope();
        final boolean force = forceNextSearchRefresh;
        forceNextSearchRefresh = false;
        if (IosgramMusicProviders.SCOPE_LIBRARY.equals(scope)) {
            serverLoading = false;
            rebuild();
            return;
        }
        final long sid = IosgramMusicProviders.beginNewSearchSession();
        activeSearchSessionId = sid;
        clearCatalogState();
        // Explicit Telegram chat/channel search ONLY when the user explicitly enabled & chose the Telegram tab
        if (IosgramMusicProviders.SCOPE_TELEGRAM.equals(scope)) {
            if (!IosgramMusicProviders.telegramChannelSearchEnabled()) {
                serverLoading = false;
                rebuild();
                return;
            }
            lib().searchServer(q, res -> {
                if (sid != activeSearchSessionId || !q.equals(serverQuery)) return;
                serverLoading = false;
                serverTracks.clear();
                for (MessageObject mo : res) {
                    if (mo == null || mo.getDocument() == null) continue;
                    final IosgramMusicLibrary.Track tr = new IosgramMusicLibrary.Track();
                    tr.docId = mo.getDocument().id;
                    tr.setTransientMo(mo);
                    tr.title = mo.getMusicTitle();
                    tr.artist = mo.getMusicAuthor(false);
                    tr.duration = mo.getDuration();
                    tr.date = mo.messageOwner.date;
                    tr.groupedId = mo.messageOwner.grouped_id;
                    serverTracks.add(tr);
                }
                if (serverTracks.isEmpty() && !TextUtils.isEmpty(lib().lastSearchError)) {
                    catalogErrorKind = IosgramMusicProvider.ErrorKind.PROVIDER_ERROR;
                    nativeSearchError = lib().lastSearchError;
                }
                rebuild();
            });
            return;
        }
        // Strict single-provider (or explicit opt-in SCOPE_ALL) catalog search — zero Telegram mixing
        IosgramMusicProviders.searchScoped(scope, q, searchCategory, null, sid, force, res -> {
            if (sid != activeSearchSessionId || !q.equals(serverQuery)) return;
            serverLoading = false;
            clearCatalogState();
            if (res != null) {
                for (IosgramMusicTrack mtr : res.tracks) {
                    final IosgramMusicLibrary.Track dto = IosgramMusicLibrary.buildNativeTrackDto(currentAccount, mtr);
                    if (dto != null) botTracks.add(dto);
                }
                catalogAlbums.addAll(res.albums);
                catalogPlaylists.addAll(res.playlists);
                catalogArtists.addAll(res.artists);
                catalogNextCursor = res.nextCursor;
                catalogHasMore = res.hasMore && !TextUtils.isEmpty(res.nextCursor);
                catalogErrorKind = res.errorKind;
                nativeSearchError = res.errorSummary;
            }
            rebuild();
        });
    };

    public IosgramMyMusicActivity() {
        this(MODE_LIBRARY, null, 0);
    }

    public IosgramMyMusicActivity(int mode, String param, long playlistId) {
        this.mode = mode;
        this.param = param;
        this.playlistId = playlistId;
    }

    /** F6: shown as a bottom tab (no back button, content above the tab bar). */
    private boolean tabMode;

    public IosgramMyMusicActivity asTab() {
        tabMode = true;
        return this;
    }

    public boolean isTabMode() {
        return tabMode;
    }

    // ---- #78 S7: a real page of the tab bar — without TabFragmentDelegate MainTabsActivity gave this page no glass
    // capture, so the tab bar over «Музыка» was a flat plate, not liquid glass

    @Override
    public boolean canParentTabsSlide(android.view.MotionEvent ev, boolean forward) {
        return true;
    }

    @Override
    public void onParentScrollToTop() {
        if (listView != null) listView.smoothScrollToPosition(0);
    }

    @Override
    public org.telegram.utils.glass.source.GlassSourceRenderNode getGlassSource() {
        return getBaseSimpleGlass().getGlassSource();
    }

    @Override
    public org.telegram.utils.glass.source.GlassSourceRenderNode getFrostedGlassSource() {
        return getBaseSimpleGlass().getFrostedGlassSource();
    }

    /** #78 S7: the main page keeps its search field in the header (glass, the list scrolls under it). */
    private boolean pinnedSearch() {
        return mode == MODE_LIBRARY;
    }

    private static final int PINNED_SEARCH_H = 60;

    @Override
    public boolean drawEdgeNavigationBar() {
        return !tabMode && super.drawEdgeNavigationBar();
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true; // 30f fix: without it simpleActionBar is null → crash on opening «Моя музыка»
    }

    private IosgramMusicLibrary lib() {
        return IosgramMusicLibrary.get(currentAccount);
    }

    private boolean dark() {
        return Theme.isCurrentThemeDark();
    }

    private int textColor() {
        return Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider());
    }

    private int grayColor() {
        return Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider());
    }

    private int fillColor() {
        return dark() ? 0xFF1C1C1E : 0xFFEFEFF4;
    }

    // ---- lifecycle ---------------------------------------------------------------------------------------------

    @Override
    public boolean onFragmentCreate() {
        lib().addListener(this);
        IosgramMusicLikes.addListener(this);
        IosgramMusicProviders.addPlaybackListener(this);
        Bulletin.addDelegate(this, new Bulletin.Delegate() {
            @Override
            public int getBottomOffset(int tag) {
                final int addition = tabMode
                    ? org.telegram.ui.ios.tabbar.IosTabBarMetrics.contentBottomInsetAdditionPx(lastBottomInset)
                    : 0;
                final int miniH = (miniPlayer != null && miniPlayer.getVisibility() == View.VISIBLE) ? dp(78) : 0;
                return lastBottomInset + addition + miniH + dp(8);
            }
        });
        final NotificationCenter nc = getNotificationCenter();
        nc.addObserver(this, NotificationCenter.messagePlayingDidStart);
        nc.addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        nc.addObserver(this, NotificationCenter.messagePlayingDidReset);
        nc.addObserver(this, NotificationCenter.fileLoaded);
        nc.addObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        lib().load();
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        lib().removeListener(this);
        IosgramMusicLikes.removeListener(this);
        IosgramMusicProviders.removePlaybackListener(this);
        Bulletin.removeDelegate(this);
        final NotificationCenter nc = getNotificationCenter();
        nc.removeObserver(this, NotificationCenter.messagePlayingDidStart);
        nc.removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        nc.removeObserver(this, NotificationCenter.messagePlayingDidReset);
        nc.removeObserver(this, NotificationCenter.fileLoaded);
        nc.removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        AndroidUtilities.cancelRunOnUIThread(serverSearchRunnable);
        IosgramMusicProviders.cancelAllActiveSearches();
        super.onFragmentDestroy();
    }

    @Override
    public void onStreamPreview(IosgramMusicTrack track, IosgramMusicStream stream) {
        if (isFinishing() || getParentActivity() == null || fragmentView == null || track == null) return;
        if (mode != MODE_LIBRARY && !tabMode) return;
        final long did = track.ensureDocId();
        if (did == lastPreviewNotifiedDocId) return;
        lastPreviewNotifiedDocId = did;
        final String msg = YandexMusicProvider.ID.equals(track.providerId)
            ? LocaleController.getString(R.string.IosMusicPreviewNoticeYandex)
            : LocaleController.formatString(R.string.IosMusicPreviewNoticeGeneric, IosgramMusicProviders.displayNameFor(track.providerId));
        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, msg).show();
    }

    @Override
    public void onStreamError(IosgramMusicTrack track, IosgramMusicProvider.ErrorKind kind, String message) {
        if (isFinishing() || getParentActivity() == null || fragmentView == null) return;
        if (mode != MODE_LIBRARY && !tabMode) return;
        final String prov = track != null ? IosgramMusicProviders.displayNameFor(track.providerId) : title();
        final String detail = !TextUtils.isEmpty(message) ? message : LocaleController.formatString(R.string.IosMusicErrUnavailable, prov);
        final String text = detail.startsWith(prov)
            ? detail
            : LocaleController.formatString(R.string.IosMusicPlaybackFailed, prov, detail);
        BulletinFactory.of(this).createErrorBulletin(text).show();
    }

    @Override
    public void onLibraryChanged() {
        scheduleRebuild();
    }

    @Override
    public void onLikesChanged() {
        scheduleRebuild();
    }

    private final Runnable rescanRunnable = () -> lib().rescanFiles();

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.fileLoaded) {
            final String loadedName = args.length > 0 && args[0] instanceof String ? (String) args[0] : "";
            if (loadedName.startsWith("http") || loadedName.startsWith("athumb") || loadedName.endsWith(".jpg")
                    || loadedName.endsWith(".png") || loadedName.endsWith(".webp") || loadedName.endsWith(".tgs")) {
                return;
            }
            AndroidUtilities.cancelRunOnUIThread(rescanRunnable);
            AndroidUtilities.runOnUIThread(rescanRunnable, 1500);
            return;
        }
        if (id == NotificationCenter.messagePlayingProgressDidChanged) {
            if (miniPlayer != null) miniPlayer.updateProgress();
            return;
        }
        if (miniPlayer != null) miniPlayer.update();
        if (listView != null) {
            for (int i = 0; i < listView.getChildCount(); i++) {
                final View c = listView.getChildAt(i);
                if (c instanceof SongCell) ((SongCell) c).updatePlaying();
            }
        }
    }

    private void scheduleRebuild() {
        if (rebuildScheduled) return;
        rebuildScheduled = true;
        AndroidUtilities.runOnUIThread(() -> {
            rebuildScheduled = false;
            rebuild();
        }, 120);
    }

    private String pageTitle() {
        switch (mode) {
            case MODE_PLAYLISTS: return t("Плейлисты", "Playlists");
            case MODE_ARTISTS: return t("Артисты", "Artists");
            case MODE_ALBUMS: return t("Альбомы", "Albums");
            case MODE_SONGS: return t("Все песни", "All Songs"); // 33g: «песни» said nothing
            case MODE_DOWNLOADED: return t("Загружено", "Downloaded");
            case MODE_FAVORITES: return t("Любимые песни", "Favourite Songs");
            case MODE_SAF: return t("Локальные папки", "Local Folders");
            case MODE_ARTIST: return param;
            case MODE_ALBUM: return "";
            case MODE_PLAYLIST: return "";
            case MODE_PICK: return t("Добавить музыку", "Add Music");
            default: return title();
        }
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        if (!tabMode) {
            simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        }
        simpleActionBar.setTitle(pageTitle());
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == ID_MORE) {
                    showPlaylistMenu();
                } else if (id == ID_DONE) {
                    finishFragment();
                } else if (id == ID_ALBUM_MORE) {
                    final IosgramMusicLibrary.Album al = lib().album(param);
                    if (al != null) showAlbumMenu(simpleActionBar, al);
                } else if (id == ID_SOURCES) {
                    presentFragment(new IosgramMusicSourcesActivity(() -> {
                        ensureSearchScope();
                        if (!TextUtils.isEmpty(query)) {
                            retryCurrentSearch();
                        } else {
                            rebuild();
                        }
                    }));
                } else if (id == ID_SAF_MANAGE) {
                    showSafManageMenu();
                }
            }
        });
        if (mode == MODE_PLAYLIST) {
            final SimpleActionBarMenu menu = simpleActionBar.createMenu();
            menu.addItem(ID_MORE, R.drawable.ic_ab_other);
        } else if (mode == MODE_SAF) {
            final SimpleActionBarMenu menu = simpleActionBar.createMenu();
            menu.addItem(ID_SAF_MANAGE, R.drawable.ic_ab_other);
        } else if (mode == MODE_ALBUM) {
            final SimpleActionBarMenu menu = simpleActionBar.createMenu();
            menu.addItem(ID_ALBUM_MORE, R.drawable.ic_ab_other); // #72 M3: edit the album
        } else if (mode == MODE_PICK) {
            final SimpleActionBarMenu menu = simpleActionBar.createMenu();
            menu.addItem(ID_DONE, R.drawable.ic_ab_done);
        } else if (mode == MODE_LIBRARY || mode == MODE_ALBUMS || mode == MODE_SONGS) {
            final SimpleActionBarMenu menu = simpleActionBar.createMenu();
            menu.addItem(ID_SOURCES, R.drawable.msg_settings);
        }

        final FrameLayout frame = new FrameLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }
        };
        // #69: the settings look — black (night) / grouped grey (day) page, the menu rows on rounded plates
        frame.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray, getResourceProvider()));
        fragmentView = frame;

        searchField = new SearchField(context);

        listView = new RecyclerListView(context);
        layoutManager = new GridLayoutManager(context, 2);
        layoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return position >= 0 && position < items.size() && items.get(position).type == T_TILE ? 1 : 2;
            }
        });
        listView.setLayoutManager(layoutManager);
        listView.setItemAnimator(null);
        listView.setVerticalScrollBarEnabled(false);
        listView.setSelectorDrawableColor(0); // #69: cells draw their own press in their shape (no rectangle over the plates)
        listView.setAdapter(adapter = new Adapter());
        listView.setOnItemClickListener((view, position) -> onItemClick(view, position));
        listView.setOnItemLongClickListener((view, position) -> {
            if (position < 0 || position >= items.size()) return false;
            final Item it = items.get(position);
            if (it.type == T_SONG && mode != MODE_PICK) {
                showTrackMenu(view, it.track);
                return true;
            }
            if (it.type == T_PLAYLIST && it.playlist != null) {
                showPlaylistRowMenu(view, it.playlist);
                return true;
            }
            if (it.type == T_TILE && it.album != null) {
                showAlbumMenu(view, it.album);
                return true;
            }
            if (it.type == T_TILE && it.track != null && mode != MODE_PICK) {
                showTrackMenu(view, it.track);
                return true;
            }
            return false;
        });
        listView.setOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING && searchField != null && searchField.edit.hasFocus()) {
                    AndroidUtilities.hideKeyboard(searchField.edit);
                }
            }

            @Override
            public void onScrolled(RecyclerView recyclerView, int dx, int dy) {
                if (dy > 0 && mode == MODE_LIBRARY && !TextUtils.isEmpty(query)
                    && catalogHasMore && !catalogLoadingMore && !serverLoading && layoutManager != null) {
                    final int last = layoutManager.findLastVisibleItemPosition();
                    if (last >= 0 && last >= items.size() - 5) {
                        requestNextCatalogPage();
                    }
                }
            }
        });
        frame.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        if (pinnedSearch()) {
            // Phase 31: smooth soft top scrim that stops right at the list top padding (never overlaps first rows).
            searchHeaderScrim = new View(context);
            final int scrimBg = Theme.getColor(Theme.key_windowBackgroundGray, getResourceProvider());
            final int rgb = scrimBg & 0x00FFFFFF;
            searchHeaderScrim.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{
                    scrimBg,
                    scrimBg,
                    rgb | 0xF0000000,
                    rgb | 0xCC000000,
                    rgb | 0x7A000000,
                    rgb | 0x26000000,
                    rgb
                }));
            searchHeaderScrim.setClickable(false);
            searchHeaderScrim.setFocusable(false);
            frame.addView(searchHeaderScrim, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 1, Gravity.TOP));
            frame.addView(searchField, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, PINNED_SEARCH_H, Gravity.TOP));
            // Phase 9 #4: keep ScopeBarCell as a floating sibling overlay of listView (NEVER inside listView!)
            // so every filter pill gets real live GPU Liquid Glass without RenderNode recursion / SIGSEGV.
            floatingScopeBar = new ScopeBarCell(context, true);
            floatingScopeBar.setVisibility(View.GONE);
            frame.addView(floatingScopeBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        }

        miniPlayer = new MiniPlayer(context);
        frame.addView(miniPlayer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 60, Gravity.BOTTOM, 16, 0, 16, 12));
        miniPlayer.update();

        if (tabMode) {
            // #75 P7: a page of MainTabsActivity gets no insets from an ActionBarLayout (as CallLogActivity does it):
            // without this the list padding missed the status bar — the search slid under the header — and the
            // mini player sat at the screen bottom under the tab bar
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(fragmentView, this::onInsetsInternal);
        }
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

    private void syncFloatingScopeBar(boolean show) {
        if (floatingScopeBar == null) {
            return;
        }
        if (show) {
            floatingScopeBar.bind();
            if (floatingScopeBar.getVisibility() != View.VISIBLE) {
                floatingScopeBar.setVisibility(View.VISIBLE);
            }
            final boolean twoRows = floatingScopeBar.categoryScroll.getVisibility() == View.VISIBLE;
            final int wantH = dp(twoRows ? 82 : 44);
            if (wantH != lastScopeBarHeightPx) {
                lastScopeBarHeightPx = wantH;
                applyOverlayInsets();
            }
        } else {
            if (floatingScopeBar.getVisibility() != View.GONE) {
                floatingScopeBar.setVisibility(View.GONE);
            }
            if (lastScopeBarHeightPx != 0) {
                lastScopeBarHeightPx = 0;
                applyOverlayInsets();
            }
        }
    }

    private void applyOverlayInsets() {
        final int top = lastTopInset;
        final int bottom = lastBottomInset;
        final int addition = tabMode ? org.telegram.ui.ios.tabbar.IosTabBarMetrics.contentBottomInsetAdditionPx(bottom) : 0;
        final int searchH = pinnedSearch() ? dp(PINNED_SEARCH_H) : 0;
        final int scopeH = (floatingScopeBar != null && floatingScopeBar.getVisibility() == View.VISIBLE) ? lastScopeBarHeightPx : 0;
        if ((tabMode || searchH > 0) && listView != null) {
            final int oldPadTop = listView.getPaddingTop();
            org.telegram.utils.glass.BaseFragmentSimpleGlass.setListViewParams(listView, top, bottom, ActionBar.getCurrentActionBarHeight() + searchH + scopeH + dp(10), (tabMode ? addition : 0) + dp(76));
            if (oldPadTop != listView.getPaddingTop() && layoutManager != null && layoutManager.findFirstVisibleItemPosition() <= 1) {
                listView.scrollToPosition(0);
            }
        }
        if (searchH > 0 && searchField != null && searchField.getParent() instanceof FrameLayout) {
            final ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) searchField.getLayoutParams();
            final int tm = top + ActionBar.getCurrentActionBarHeight() - dp(4);
            if (lp.topMargin != tm) {
                lp.topMargin = tm;
                searchField.setLayoutParams(lp);
            }
            if (floatingScopeBar != null && floatingScopeBar.getParent() instanceof FrameLayout) {
                final ViewGroup.MarginLayoutParams slp = (ViewGroup.MarginLayoutParams) floatingScopeBar.getLayoutParams();
                final int stm = tm + searchH - dp(2);
                if (slp.topMargin != stm) {
                    slp.topMargin = stm;
                    floatingScopeBar.setLayoutParams(slp);
                }
            }
            if (searchHeaderScrim != null && searchHeaderScrim.getParent() instanceof FrameLayout) {
                final ViewGroup.LayoutParams glp = searchHeaderScrim.getLayoutParams();
                final int scrimH = top + ActionBar.getCurrentActionBarHeight() + searchH + scopeH + dp(6);
                if (glp.height != scrimH) {
                    glp.height = scrimH;
                    searchHeaderScrim.setLayoutParams(glp);
                }
            }
        }
        if (miniPlayer != null) {
            final ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) miniPlayer.getLayoutParams();
            lp.bottomMargin = bottom + addition + dp(10);
            miniPlayer.setLayoutParams(lp);
        }
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        lastTopInset = top;
        lastBottomInset = bottom;
        super.onInsets(left, top, right, bottom);
        applyOverlayInsets();
    }

    @Override
    public void onResume() {
        super.onResume();
        lib().refresh(false);
        if (miniPlayer != null) miniPlayer.update();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (searchField != null) AndroidUtilities.hideKeyboard(searchField.edit);
    }

    // ---- content -----------------------------------------------------------------------------------------------

    private static final int T_ROW = 0, T_HEADER = 1, T_TILE = 2, T_SONG = 3, T_ARTIST = 4, T_PLAYLIST = 5, T_BUTTONS = 6,
        T_HERO = 7, T_SEARCH = 8, T_EMPTY = 9, T_SPACE = 10, T_FOOTER = 11, T_NEW_PLAYLIST = 12, T_RECENT_HEADER = 13,
        T_GAP = 14, T_MORE = 15, T_SORT = 16, T_SCOPE_BAR = 17, T_STATE_CARD = 18, T_LOADING = 19, T_LOAD_MORE = 20;

    /** #83 X16: long lists are shown in pages («Показать ещё») — a big account has thousands of tracks */
    private static final int PAGE = 100;
    private int shownLimit = PAGE;
    /** #83 X16: the order of «Песни» / «Любимые» / «Загружено»: 0 title, 1 artist, 2 date added, 3 duration */
    private static final String KEY_SORT = "music_sort";

    private static int sortMode() {
        return IosgramConfig.prefs().getInt(KEY_SORT, 0);
    }

    private static String sortName(int m) {
        switch (m) {
            case 1: return t("По артисту", "By Artist");
            case 2: return t("По дате добавления", "By Date Added");
            case 3: return t("По длительности", "By Duration");
            default: return t("По названию", "By Title");
        }
    }

    private static void sortTracks(ArrayList<IosgramMusicLibrary.Track> list, int m) {
        switch (m) {
            case 1:
                Collections.sort(list, (a, b) -> {
                    final int c = a.artistOrUnknown().compareToIgnoreCase(b.artistOrUnknown());
                    return c != 0 ? c : String.valueOf(a.title).compareToIgnoreCase(String.valueOf(b.title));
                });
                break;
            case 2:
                Collections.sort(list, (a, b) -> Integer.compare(b.date, a.date));
                break;
            case 3:
                Collections.sort(list, (a, b) -> Double.compare(b.duration, a.duration));
                break;
            default:
                break; // the library already sorts by title
        }
    }

    private void showSortMenu(View anchor) {
        final org.telegram.ui.Components.ItemOptions o = org.telegram.ui.Components.ItemOptions.makeOptions(this, anchor);
        final int cur = sortMode();
        for (int m = 0; m < 4; m++) {
            final int mm = m;
            o.add(m == cur ? R.drawable.checkbig : 0, sortName(m), () -> {
                IosgramConfig.prefs().edit().putInt(KEY_SORT, mm).apply();
                shownLimit = PAGE;
                rebuild();
            });
        }
        o.setGravity(Gravity.LEFT).show();
    }

    private static class Item {
        int type;
        int glyph;
        int column;
        int number;
        int pageMode;
        String text, sub, key;
        IosgramMusicLibrary.Track track;
        IosgramMusicLibrary.Album album;
        IosgramMusicAlbum nativeAlbum;
        IosgramMusicArtist nativeArtist;
        IosgramMusicProvider.ErrorKind errorKind;
        IosgramMusicBots.AlbumHit remoteAlbum;
        IosgramMusicBots.Source botSource;
        IosgramMusicLibrary.Playlist playlist;
        boolean divider;
        /** #101: an album cover — never guessed from the iTunes search (it gave other albums' covers) */
        boolean noGuess;
        /** T_ROW: first / last row of its plate */
        boolean first, last;

        Item(int type) {
            this.type = type;
        }
    }

    private boolean matches(IosgramMusicLibrary.Track t) {
        if (TextUtils.isEmpty(query)) return true;
        final String q = query.toLowerCase(Locale.ROOT);
        return t.title != null && t.title.toLowerCase(Locale.ROOT).contains(q)
            || t.artist != null && t.artist.toLowerCase(Locale.ROOT).contains(q)
            || t.album != null && t.album.toLowerCase(Locale.ROOT).contains(q);
    }

    private void addRow(int glyph, String text, int pageMode) {
        final Item it = new Item(T_ROW);
        it.glyph = glyph;
        it.text = text;
        it.pageMode = pageMode;
        it.divider = true;
        items.add(it);
    }

    private void addHeader(String text) {
        final Item it = new Item(T_HEADER);
        it.text = text;
        items.add(it);
    }

    private void addSongs(ArrayList<IosgramMusicLibrary.Track> list, boolean numbered) {
        for (int i = 0; i < list.size(); i++) {
            final Item it = new Item(T_SONG);
            it.track = list.get(i);
            it.number = numbered ? i + 1 : 0;
            it.divider = i < list.size() - 1;
            items.add(it);
        }
    }

    private ArrayList<Item> recentTiles(ArrayList<IosgramMusicLibrary.Track> list, String key) {
        final ArrayList<Item> tiles = new ArrayList<>();
        for (IosgramMusicLibrary.Track tr : list) {
            final Item it = new Item(T_TILE);
            it.track = tr;
            it.key = key;
            it.text = tr.title;
            it.sub = tr.artistOrUnknown();
            tiles.add(it);
        }
        return tiles;
    }

    private void addTiles(ArrayList<Item> tiles) {
        for (int i = 0; i < tiles.size(); i++) {
            tiles.get(i).column = i % 2;
            items.add(tiles.get(i));
        }
    }

    private void addButtons() {
        items.add(new Item(T_BUTTONS));
    }

    private void addEmpty(String text) {
        final Item it = new Item(T_EMPTY);
        it.text = text;
        items.add(it);
    }

    private void addFooter(ArrayList<IosgramMusicLibrary.Track> list) {
        if (list.isEmpty()) return;
        long sec = 0;
        for (IosgramMusicLibrary.Track t : list) sec += (long) (t.duration > 0 ? t.duration : (t.mo() != null ? t.mo().getDuration() : 0));
        final Item it = new Item(T_FOOTER);
        final long min = Math.max(1, Math.round(sec / 60.0));
        it.text = songsCount(list.size()) + ", " + (min >= 60
            ? plural((int) (min / 60), "час", "часа", "часов", "hour", "hours") + " " + plural((int) (min % 60), "минута", "минуты", "минут", "minute", "minutes")
            : plural((int) min, "минута", "минуты", "минут", "minute", "minutes"));
        items.add(it);
    }

    static String plural(int n, String one, String few, String many, String enOne, String enMany) {
        if (!IosgramConfig.isRussian()) return n + " " + (n == 1 ? enOne : enMany);
        final int m10 = n % 10, m100 = n % 100;
        final String w = m10 == 1 && m100 != 11 ? one : m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14) ? few : many;
        return n + " " + w;
    }

    static String songsCount(int n) {
        return plural(n, "песня", "песни", "песен", "song", "songs");
    }

    private void rebuild() {
        if (listView == null) return;
        items.clear();
        final IosgramMusicLibrary lib = lib();
        ArrayList<IosgramMusicLibrary.Track> tracks = new ArrayList<>();
        if (mode != MODE_LIBRARY && floatingScopeBar != null) {
            syncFloatingScopeBar(false);
        }
        switch (mode) {
            case MODE_LIBRARY: {
                if (!pinnedSearch()) items.add(new Item(T_SEARCH));
                final String activeScope = ensureSearchScope();
                final boolean showScope = searchFocused || !TextUtils.isEmpty(query);
                if (floatingScopeBar != null) {
                    syncFloatingScopeBar(showScope);
                } else if (showScope) {
                    items.add(new Item(T_SCOPE_BAR));
                }
                if (!TextUtils.isEmpty(query)) {
                    final String q = query.toLowerCase(Locale.ROOT);
                    if (IosgramMusicProviders.SCOPE_LIBRARY.equals(activeScope)) {
                        // Local library-only search (zero external network or Telegram queries)
                        serverQuery = null;
                        serverLoading = false;
                        AndroidUtilities.cancelRunOnUIThread(serverSearchRunnable);
                        int found = 0;
                        if (searchCategory == IosgramMusicProvider.SearchCategory.ALL || searchCategory == IosgramMusicProvider.SearchCategory.ARTISTS) {
                            final ArrayList<String> artistHits = new ArrayList<>();
                            final int maxA = searchCategory == IosgramMusicProvider.SearchCategory.ALL ? 5 : 40;
                            for (String a : lib.artists()) {
                                if (a.toLowerCase(Locale.ROOT).contains(q)) artistHits.add(a);
                                if (artistHits.size() >= maxA) break;
                            }
                            if (!artistHits.isEmpty()) {
                                addHeader(LocaleController.getString(R.string.IosMusicCatArtists));
                                for (int i = 0; i < artistHits.size(); i++) {
                                    final Item it = new Item(T_ARTIST);
                                    it.text = artistHits.get(i);
                                    it.track = lib.firstSongOf(it.text);
                                    it.divider = i < artistHits.size() - 1;
                                    items.add(it);
                                }
                                found += artistHits.size();
                            }
                        }
                        if (searchCategory == IosgramMusicProvider.SearchCategory.ALL || searchCategory == IosgramMusicProvider.SearchCategory.ALBUMS) {
                            final ArrayList<Item> albumTiles = new ArrayList<>();
                            final int maxAl = searchCategory == IosgramMusicProvider.SearchCategory.ALL ? 4 : 40;
                            for (IosgramMusicLibrary.Album al : lib.albums()) {
                                if (!al.title.toLowerCase(Locale.ROOT).contains(q) && !al.artist.toLowerCase(Locale.ROOT).contains(q)) continue;
                                final Item it = new Item(T_TILE);
                                it.album = al;
                                it.track = coverTrack(al);
                                it.noGuess = true;
                                it.text = al.title;
                                it.sub = al.artist;
                                albumTiles.add(it);
                                if (albumTiles.size() >= maxAl) break;
                            }
                            if (!albumTiles.isEmpty()) {
                                addHeader(LocaleController.getString(R.string.IosMusicCatAlbums));
                                addTiles(albumTiles);
                                found += albumTiles.size();
                            }
                        }
                        if (searchCategory == IosgramMusicProvider.SearchCategory.ALL || searchCategory == IosgramMusicProvider.SearchCategory.PLAYLISTS) {
                            final ArrayList<IosgramMusicLibrary.Playlist> plHits = new ArrayList<>();
                            for (IosgramMusicLibrary.Playlist pl : lib.playlists()) {
                                if (pl.name != null && pl.name.toLowerCase(Locale.ROOT).contains(q)) plHits.add(pl);
                            }
                            if (!plHits.isEmpty()) {
                                addHeader(LocaleController.getString(R.string.IosMusicCatPlaylists));
                                for (int i = 0; i < plHits.size(); i++) {
                                    final Item it = new Item(T_PLAYLIST);
                                    it.playlist = plHits.get(i);
                                    it.divider = i < plHits.size() - 1;
                                    items.add(it);
                                }
                                found += plHits.size();
                            }
                        }
                        if (searchCategory == IosgramMusicProvider.SearchCategory.ALL || searchCategory == IosgramMusicProvider.SearchCategory.TRACKS) {
                            for (IosgramMusicLibrary.Track tr : lib.songs()) if (matches(tr)) tracks.add(tr);
                            if (!tracks.isEmpty()) {
                                addHeader(LocaleController.getString(R.string.IosMusicCatTracks));
                                addSongs(tracks, false);
                                found += tracks.size();
                            }
                        }
                        if (found == 0) {
                            addEmpty(LocaleController.formatString(R.string.IosMusicNothingIn,
                                IosgramMusicProviders.displayNameFor(IosgramMusicProviders.SCOPE_LIBRARY)));
                        }
                        break;
                    }

                    // Strict single-provider (or explicit opt-in SCOPE_ALL / SCOPE_TELEGRAM) search
                    if (!query.equals(serverQuery)) {
                        serverQuery = query;
                        serverLoading = true;
                        activeSearchSessionId = IosgramMusicProviders.beginNewSearchSession();
                        clearCatalogState();
                        AndroidUtilities.cancelRunOnUIThread(serverSearchRunnable);
                        AndroidUtilities.runOnUIThread(serverSearchRunnable, 350);
                    }

                    if (serverLoading) {
                        final Item loadingItem = new Item(T_LOADING);
                        loadingItem.text = LocaleController.formatString(R.string.IosMusicSearchingIn,
                            IosgramMusicProviders.displayNameFor(activeScope));
                        items.add(loadingItem);
                        break;
                    }

                    if (IosgramMusicProviders.SCOPE_TELEGRAM.equals(activeScope)) {
                        if (!serverTracks.isEmpty()) {
                            addHeader(LocaleController.getString(R.string.IosMusicTelegramSource));
                            for (int i = 0; i < serverTracks.size(); i++) {
                                final Item it = new Item(T_SONG);
                                it.track = serverTracks.get(i);
                                it.key = "server";
                                it.divider = i < serverTracks.size() - 1;
                                items.add(it);
                            }
                        } else if (!TextUtils.isEmpty(nativeSearchError)) {
                            final Item st = new Item(T_STATE_CARD);
                            st.key = activeScope;
                            st.errorKind = catalogErrorKind;
                            st.text = nativeSearchError;
                            items.add(st);
                        } else {
                            addEmpty(LocaleController.formatString(R.string.IosMusicNothingIn,
                                LocaleController.getString(R.string.IosMusicTelegramSource)));
                        }
                        break;
                    }

                    // Phase 31: smart search ranking — put Songs first for song/title queries (e.g. "deftones cut hands"),
                    // and only lead with Artists when the query closely matches the top artist's exact name.
                    int found = 0;
                    final String qNorm = query.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{Nd}]+", " ").trim();
                    final boolean exactArtistQuery;
                    if (!catalogArtists.isEmpty() && !qNorm.isEmpty() && catalogArtists.get(0) != null && catalogArtists.get(0).name != null) {
                        final String topArtist = catalogArtists.get(0).name.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{Nd}]+", " ").trim();
                        exactArtistQuery = topArtist.equals(qNorm) || (topArtist.startsWith(qNorm) && qNorm.length() >= 3 && !qNorm.contains(" "));
                    } else {
                        exactArtistQuery = false;
                    }
                    final boolean exactAlbumQuery;
                    if (!exactArtistQuery && !catalogAlbums.isEmpty() && !qNorm.isEmpty() && catalogAlbums.get(0) != null && catalogAlbums.get(0).title != null) {
                        final String topAlbum = catalogAlbums.get(0).title.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{Nd}]+", " ").trim();
                        exactAlbumQuery = topAlbum.equals(qNorm);
                    } else {
                        exactAlbumQuery = false;
                    }
                    final boolean songsFirst = searchCategory == IosgramMusicProvider.SearchCategory.ALL
                        && !botTracks.isEmpty() && !exactArtistQuery && !exactAlbumQuery;
                    final Runnable emitTracks = () -> {
                        if (botTracks.isEmpty()) return;
                        addHeader(LocaleController.getString(R.string.IosMusicCatTracks));
                        final boolean showBadge = IosgramMusicProviders.SCOPE_ALL.equals(activeScope);
                        for (int i = 0; i < botTracks.size(); i++) {
                            final Item it = new Item(T_SONG);
                            it.track = botTracks.get(i);
                            it.key = showBadge ? "bots_all" : "bots";
                            it.divider = i < botTracks.size() - 1;
                            items.add(it);
                        }
                    };
                    if (songsFirst) {
                        emitTracks.run();
                        found += botTracks.size();
                    }
                    if (!catalogArtists.isEmpty()) {
                        addHeader(LocaleController.getString(R.string.IosMusicCatArtists));
                        final int maxA = searchCategory == IosgramMusicProvider.SearchCategory.ALL ? Math.min(exactArtistQuery ? 3 : 5, catalogArtists.size()) : catalogArtists.size();
                        for (int i = 0; i < maxA; i++) {
                            final IosgramMusicArtist ar = catalogArtists.get(i);
                            final Item it = new Item(T_ARTIST);
                            it.nativeArtist = ar;
                            it.text = ar.name;
                            it.sub = ar.subtitle;
                            it.divider = i < maxA - 1;
                            items.add(it);
                        }
                        found += maxA;
                    }
                    if (!songsFirst && exactArtistQuery && !botTracks.isEmpty()) {
                        emitTracks.run();
                        found += botTracks.size();
                    }
                    if (!catalogAlbums.isEmpty()) {
                        addHeader(LocaleController.getString(R.string.IosMusicCatAlbums));
                        final ArrayList<Item> albumTiles = new ArrayList<>();
                        final int maxAl = searchCategory == IosgramMusicProvider.SearchCategory.ALL ? Math.min(6, catalogAlbums.size()) : catalogAlbums.size();
                        for (int i = 0; i < maxAl; i++) {
                            final IosgramMusicAlbum al = catalogAlbums.get(i);
                            final Item it = new Item(T_TILE);
                            it.nativeAlbum = al;
                            it.noGuess = true;
                            it.text = al.title;
                            it.sub = buildAlbumTileSub(al, IosgramMusicProviders.SCOPE_ALL.equals(activeScope));
                            albumTiles.add(it);
                        }
                        addTiles(albumTiles);
                        found += albumTiles.size();
                    }
                    if (!songsFirst && !exactArtistQuery && !botTracks.isEmpty()) {
                        emitTracks.run();
                        found += botTracks.size();
                    }
                    if (!catalogPlaylists.isEmpty()) {
                        addHeader(LocaleController.getString(R.string.IosMusicCatPlaylists));
                        final ArrayList<Item> plTiles = new ArrayList<>();
                        final int maxPl = searchCategory == IosgramMusicProvider.SearchCategory.ALL ? Math.min(6, catalogPlaylists.size()) : catalogPlaylists.size();
                        for (int i = 0; i < maxPl; i++) {
                            final IosgramMusicAlbum pl = catalogPlaylists.get(i);
                            final Item it = new Item(T_TILE);
                            it.nativeAlbum = pl;
                            it.noGuess = true;
                            it.text = pl.title;
                            it.sub = buildAlbumTileSub(pl, IosgramMusicProviders.SCOPE_ALL.equals(activeScope));
                            plTiles.add(it);
                        }
                        addTiles(plTiles);
                        found += plTiles.size();
                    }
                    if (found > 0 && catalogHasMore && !TextUtils.isEmpty(catalogNextCursor)) {
                        final Item lm = new Item(T_LOAD_MORE);
                        lm.text = catalogLoadingMore
                            ? LocaleController.getString(R.string.IosMusicLoadingMore)
                            : LocaleController.getString(R.string.IosMusicLoadMore);
                        items.add(lm);
                    }
                    if (found == 0) {
                        if (catalogErrorKind != IosgramMusicProvider.ErrorKind.NONE || !TextUtils.isEmpty(nativeSearchError)) {
                            final Item st = new Item(T_STATE_CARD);
                            st.key = activeScope;
                            st.errorKind = catalogErrorKind;
                            st.text = nativeSearchError;
                            items.add(st);
                        } else {
                            addEmpty(LocaleController.formatString(R.string.IosMusicNothingIn,
                                IosgramMusicProviders.displayNameFor(activeScope)));
                        }
                    }
                    break;
                }
                if (serverQuery != null || serverLoading) {
                    serverQuery = null;
                    serverLoading = false;
                    AndroidUtilities.cancelRunOnUIThread(serverSearchRunnable);
                    IosgramMusicProviders.cancelAllActiveSearches();
                    clearCatalogState();
                }
                final ArrayList<IosgramMusicLibrary.Track> played = lib.recentlyPlayed(6);
                // #83 X16: the two shelves repeated each other — «Недавно добавленные» skips what is already in
                // «Недавно прослушанные»
                final ArrayList<IosgramMusicLibrary.Track> added = new ArrayList<>();
                for (IosgramMusicLibrary.Track tr : lib.recentlyAdded(12 + played.size())) {
                    if (!played.contains(tr) && added.size() < 12) added.add(tr);
                }
                addRow(IosgramMusicGlyph.PLAYLISTS, t("Плейлисты", "Playlists"), MODE_PLAYLISTS);
                addRow(IosgramMusicGlyph.ARTISTS, t("Артисты", "Artists"), MODE_ARTISTS);
                addRow(IosgramMusicGlyph.ALBUMS, t("Альбомы", "Albums"), MODE_ALBUMS);
                addRow(IosgramMusicGlyph.SONGS, t("Все песни", "All Songs"), MODE_SONGS);
                items.add(new Item(T_GAP)); // #83 X16: sections like in Settings — library / your songs
                addRow(IosgramMusicGlyph.HEART, t("Любимые песни", "Favourite Songs"), MODE_FAVORITES);
                addRow(IosgramMusicGlyph.DOWNLOADED, t("Загружено", "Downloaded"), MODE_DOWNLOADED);
                // 33g: nobody knows what «SAF» is; a folder glyph instead of the albums one
                addRow(IosgramMusicGlyph.FOLDERS, t("Локальные папки", "Local Folders"), MODE_SAF);
                items.get(items.size() - 1).divider = false;
                // #97 «Рекомендации»: songs from your chats by the artists you play and like, not played yet.
                // #101: the first shelf — under the library rows, above «Недавно прослушанные»
                // #102: a bigger pool before taking out «Недавно добавленные» — with 12 the newest songs of your artists were
                // often all among the recently added ones, and the shelf stayed empty until more songs came from the server
                final ArrayList<IosgramMusicLibrary.Track> rec = lib.recommendations(48);
                rec.removeAll(added);
                while (rec.size() > 12) rec.remove(rec.size() - 1);
                if (!rec.isEmpty()) {
                    addHeader(t("Рекомендации", "Recommended"));
                    addTiles(recentTiles(rec, "rec"));
                }
                // 33f #7: «Плейлисты по вкусам» — personal mixes (cover = the mix's first song)
                mixLists.clear();
                final ArrayList<Item> mixTiles = new ArrayList<>();
                for (IosgramMusicLibrary.Mix mx : lib.mixes()) {
                    if (mx.tracks.isEmpty()) continue;
                    mixLists.put(mx.key, mx.tracks);
                    final Item it = new Item(T_TILE);
                    it.track = coverTrack(mx.tracks);
                    it.key = mx.key;
                    it.text = mx.title;
                    it.sub = mx.subtitle + ", " + mx.tracks.size();
                    mixTiles.add(it);
                }
                if (!mixTiles.isEmpty()) {
                    addHeader(t("Плейлисты по вкусам", "Made for You"));
                    addTiles(mixTiles);
                }
                final ArrayList<IosgramMusicLibrary.Playlist> userPlaylists = lib.playlists();
                if (!userPlaylists.isEmpty()) {
                    addHeader(t("Ваши плейлисты", "Your Playlists"));
                    for (IosgramMusicLibrary.Playlist playlist : userPlaylists) {
                        final Item it = new Item(T_PLAYLIST);
                        it.playlist = playlist;
                        it.text = playlist.name;
                        it.sub = songsCount(lib.tracksOf(playlist).size());
                        items.add(it);
                    }
                }
                if (!added.isEmpty() || !played.isEmpty()) {
                    // #73 N14: «Недавно добавленные», then «Недавно прослушанные» under it (side by side the titles were cut)
                    if (!played.isEmpty()) {
                        addHeader(t("Недавно прослушанные", "Recently Played"));
                        addTiles(recentTiles(played, "played"));
                    }
                    if (!added.isEmpty()) {
                        addHeader(t("Недавно добавленные", "Recently Added"));
                        addTiles(recentTiles(added, "added"));
                    }
                } else if (lib.isLoaded() && !lib.isRefreshing()) {
                    addEmpty(t("Здесь появится музыка из ваших чатов и каналов: всё, что вам присылали и что вы слушали.",
                        "Music from your chats and channels will appear here."));
                } else {
                    addEmpty(t("Собираем музыку из чатов…", "Collecting music from your chats…"));
                }
                break;
            }
            case MODE_PLAYLISTS: {
                items.add(new Item(T_NEW_PLAYLIST));
                final Item fav = new Item(T_PLAYLIST);
                fav.key = "fav";
                fav.number = -1;
                fav.text = t("Любимые песни", "Favourite Songs");
                fav.sub = songsCount(lib.liked().size());
                items.add(fav);
                // 32d C8-02: Smart Auto-Playlists
                final Item top25 = new Item(T_PLAYLIST);
                top25.key = "smart_top25";
                top25.number = -2;
                top25.text = t("Топ-25 хитов", "Top 25 Most Played");
                top25.sub = songsCount(lib.smartTop25().size());
                items.add(top25);
                final Item recAdd = new Item(T_PLAYLIST);
                recAdd.key = "smart_recent";
                recAdd.number = -3;
                recAdd.text = t("Недавно добавленные", "Recently Added");
                recAdd.sub = songsCount(lib.recentlyAdded(50).size());
                items.add(recAdd);
                final Item rare = new Item(T_PLAYLIST);
                rare.key = "smart_rare";
                rare.number = -4;
                rare.text = t("Редко слушаемые", "Rarely Played");
                rare.sub = songsCount(lib.smartRarelyPlayed(40).size());
                items.add(rare);
                for (IosgramMusicLibrary.Playlist p : lib.playlists()) {
                    final Item it = new Item(T_PLAYLIST);
                    it.playlist = p;
                    it.text = p.name;
                    it.sub = songsCount(lib.tracksOf(p).size());
                    items.add(it);
                }
                break;
            }
            case MODE_ARTISTS: {
                items.add(new Item(T_SEARCH));
                final String q = query.toLowerCase(Locale.ROOT);
                final ArrayList<String> artists = lib.artists();
                int n = 0;
                for (String a : artists) {
                    if (!q.isEmpty() && !a.toLowerCase(Locale.ROOT).contains(q)) continue;
                    final Item it = new Item(T_ARTIST);
                    it.text = a;
                    it.track = lib.firstSongOf(a); // #101: from the index (was a scan of the library per row)
                    it.divider = true;
                    items.add(it);
                    n++;
                }
                if (n == 0) addEmpty(q.isEmpty() ? t("Нет артистов", "No Artists") : t("Ничего не найдено", "No Results"));
                break;
            }
            case MODE_ALBUMS: {
                items.add(new Item(T_SEARCH));
                final String q = query.toLowerCase(Locale.ROOT);
                final ArrayList<Item> tiles = new ArrayList<>();
                for (IosgramMusicLibrary.Album al : lib.albums()) {
                    if (!q.isEmpty() && !al.title.toLowerCase(Locale.ROOT).contains(q) && !al.artist.toLowerCase(Locale.ROOT).contains(q)) continue;
                    final Item it = new Item(T_TILE);
                    it.album = al;
                    it.track = coverTrack(al);
                    it.noGuess = true;
                    it.text = al.title;
                    it.sub = al.artist;
                    tiles.add(it);
                }
                addTiles(tiles);
                if (tiles.isEmpty()) {
                    addEmpty(q.isEmpty() ? t("Альбомы появятся, когда в чатах будут треки с тегом альбома (после загрузки файла) или альбомы, отправленные одним сообщением.",
                        "Albums appear for tracks with an album tag (after the file is downloaded) or albums sent as one message.") : t("Ничего не найдено", "No Results"));
                }
                break;
            }
            case MODE_SONGS:
            case MODE_DOWNLOADED:
            case MODE_FAVORITES:
            case MODE_SAF:
            case MODE_PICK: {
                final ArrayList<IosgramMusicLibrary.Track> src = mode == MODE_SAF ? lib.safTracks()
                    : mode == MODE_DOWNLOADED ? lib.downloaded()
                    : mode == MODE_FAVORITES ? lib.liked() : lib.songs();
                if (mode == MODE_SAF && TextUtils.isEmpty(query)) {
                    final Item addFolder = new Item(T_NEW_PLAYLIST);
                    addFolder.key = "saf_add";
                    items.add(addFolder);
                }
                items.add(new Item(T_SEARCH));
                for (IosgramMusicLibrary.Track tr : src) if (matches(tr)) tracks.add(tr);
                if (mode != MODE_PICK && (mode != MODE_FAVORITES || sortMode() != 0)) sortTracks(tracks, sortMode());
                if (!tracks.isEmpty() && mode != MODE_PICK && TextUtils.isEmpty(query)) addButtons();
                if (tracks.size() > 1 && mode != MODE_PICK) items.add(new Item(T_SORT));
                // #83 X16: a page at a time — the whole list still plays, only the rows are limited
                if (tracks.size() > shownLimit + PAGE / 5) {
                    addSongs(new ArrayList<>(tracks.subList(0, shownLimit)), false);
                    final Item more = new Item(T_MORE);
                    more.number = tracks.size() - shownLimit;
                    items.add(more);
                } else {
                    addSongs(tracks, false);
                }
                if (tracks.isEmpty()) {
                    if (!TextUtils.isEmpty(query)) {
                        addEmpty(t("Ничего не найдено", "No Results"));
                    } else if (mode == MODE_SAF) {
                        addEmpty(t("Добавьте любую папку с музыкой на телефоне (MP3, FLAC, M4A, OGG, WAV) — песни появятся в общей медиатеке.",
                            "Add any music folder on your phone (MP3, FLAC, M4A, OGG, WAV) — songs will appear across your library."));
                    } else if (mode == MODE_FAVORITES) {
                        addEmpty(t("Нажмите ♥︎ у песни — в плеере, в меню сообщения или здесь, — и она появится в этом списке.",
                            "Tap ♥︎ on a song — in the player, in the message menu or here — to add it to this list."));
                    } else if (mode == MODE_DOWNLOADED) {
                        addEmpty(t("Здесь будут песни, файлы которых уже загружены на это устройство.", "Songs downloaded to this device will appear here."));
                    } else {
                        addEmpty(lib.isRefreshing() ? t("Собираем музыку из чатов…", "Collecting music from your chats…") : t("Нет песен", "No Songs"));
                    }
                } else if (mode != MODE_PICK) {
                    addFooter(tracks);
                }
                break;
            }
            case MODE_ARTIST: {
                final ArrayList<IosgramMusicLibrary.Track> src = lib.songsOf(param);
                tracks.addAll(src);
                final ArrayList<Item> tiles = new ArrayList<>();
                final String artistK = IosgramMusicLibrary.artistKey(param);
                for (IosgramMusicLibrary.Album al : lib.albums()) {
                    // #101: merged albums («Разные артисты») show on the page of every artist that has songs in them
                    boolean mine = al.artist.equalsIgnoreCase(param);
                    for (int ti = 0; !mine && ti < al.tracks.size(); ti++) {
                        mine = IosgramMusicLibrary.artistKey(al.tracks.get(ti).artistOrUnknown()).equals(artistK);
                    }
                    if (!mine) continue;
                    final Item it = new Item(T_TILE);
                    it.album = al;
                    it.track = coverTrack(al);
                    it.noGuess = true;
                    it.text = al.title;
                    it.sub = al.artist;
                    tiles.add(it);
                }
                if (!tracks.isEmpty()) {
                    final Item hero = new Item(T_HERO);
                    hero.track = !tiles.isEmpty() && tiles.get(0).track != null ? tiles.get(0).track : tracks.get(0);
                    hero.noGuess = true;
                    hero.text = param;
                    hero.sub = (!tiles.isEmpty() ? tiles.size() + " " + t("альб.", "alb.") + "  " : "")
                        + tracks.size() + " " + t("песен", "songs");
                    items.add(hero);
                    addButtons();
                }
                if (!tiles.isEmpty()) {
                    addHeader(t("Альбомы", "Albums"));
                    addTiles(tiles);
                    addHeader(t("Песни", "Songs"));
                }
                addSongs(tracks, false);
                addFooter(tracks);
                break;
            }
            case MODE_ALBUM: {
                final IosgramMusicLibrary.Album al = lib.album(param);
                if (al == null) {
                    addEmpty(t("Альбом не найден", "Album not found"));
                    break;
                }
                tracks.addAll(al.tracks);
                final Item hero = new Item(T_HERO);
                hero.track = coverTrack(al);
                hero.noGuess = true;
                hero.text = al.title;
                hero.sub = al.artist;
                items.add(hero);
                addButtons();
                addSongs(tracks, true);
                addFooter(tracks);
                break;
            }
            case MODE_PLAYLIST: {
                final boolean smartOrFav = playlistId < 0;
                final IosgramMusicLibrary.Playlist p = smartOrFav ? null : lib.playlist(playlistId);
                if (!smartOrFav && p == null) {
                    addEmpty(t("Плейлист удалён", "Playlist deleted"));
                    break;
                }
                if (playlistId == -2) tracks.addAll(lib.smartTop25());
                else if (playlistId == -3) tracks.addAll(lib.recentlyAdded(50));
                else if (playlistId == -4) tracks.addAll(lib.smartRarelyPlayed(40));
                else tracks.addAll(smartOrFav ? lib.liked() : lib.tracksOf(p));
                final Item hero = new Item(T_HERO);
                hero.track = (playlistId == -1 || tracks.isEmpty()) ? null : coverTrack(tracks);
                hero.glyph = playlistId == -1 ? IosgramMusicGlyph.HEART_FILL : IosgramMusicGlyph.PLAYLISTS;
                hero.text = playlistId == -1 ? t("Любимые песни", "Favourite Songs")
                    : playlistId == -2 ? t("Топ-25 хитов", "Top 25 Most Played")
                    : playlistId == -3 ? t("Недавно добавленные", "Recently Added")
                    : playlistId == -4 ? t("Редко слушаемые", "Rarely Played")
                    : p.name;
                hero.sub = smartOrFav && playlistId < -1 ? t("Умный плейлист", "Smart Playlist") : t("Плейлист", "Playlist");
                hero.playlist = p;
                items.add(hero);
                if (!tracks.isEmpty()) addButtons();
                if (!smartOrFav) {
                    final Item add = new Item(T_NEW_PLAYLIST);
                    add.key = "add";
                    items.add(add);
                }
                addSongs(tracks, false);
                if (tracks.isEmpty() && playlistId == -1) {
                    addEmpty(t("Нажмите ♥︎ у песни, и она появится здесь.", "Tap ♥︎ on a song to add it here."));
                }
                addFooter(tracks);
                break;
            }
        }
        items.add(new Item(T_SPACE));
        for (int i = 0; i < items.size(); i++) {
            final Item it = items.get(i);
            if (it.type != T_ROW) continue;
            it.first = i == 0 || items.get(i - 1).type != T_ROW;
            it.last = i == items.size() - 1 || items.get(i + 1).type != T_ROW;
            it.divider = !it.last;
        }
        pageTracks = tracks;
        adapter.notifyDataSetChanged();
    }

    // ---- actions -----------------------------------------------------------------------------------------------

    private void onItemClick(View view, int position) {
        if (position < 0 || position >= items.size()) return;
        final Item it = items.get(position);
        switch (it.type) {
            case T_ROW:
                if (it.botSource != null) {
                    IosgramMusicBots.dispatchToBotChat(this, it.botSource, query);
                } else {
                    presentFragment(new IosgramMyMusicActivity(it.pageMode, null, 0));
                }
                break;
            case T_MORE:
                shownLimit += PAGE * 2;
                rebuild();
                break;
            case T_LOAD_MORE:
                requestNextCatalogPage();
                break;
            case T_SORT:
                showSortMenu(view);
                break;
            case T_TILE:
                if (it.nativeAlbum != null) {
                    IosgramMusicCatalogSheets.showAlbumOrPlaylist(this, currentAccount, it.nativeAlbum);
                } else if (it.remoteAlbum != null) {
                    IosgramMusicBots.showRemoteAlbumSheet(this, it.remoteAlbum, searchQ -> {
                        if (searchField != null && searchField.edit != null) {
                            searchField.edit.setText(searchQ);
                            searchField.edit.setSelection(searchQ.length());
                        }
                    });
                } else if (it.album != null) {
                    presentFragment(new IosgramMyMusicActivity(MODE_ALBUM, it.album.key, 0));
                } else if (it.track != null && it.key != null && mixLists.containsKey(it.key)) {
                    final ArrayList<IosgramMusicLibrary.Track> mix = mixLists.get(it.key);
                    play(mix, mix.get(0), null);
                } else if (it.track != null) {
                    final ArrayList<IosgramMusicLibrary.Track> recent = "played".equals(it.key) && mode == MODE_LIBRARY ? lib().recentlyPlayed(60)
                        : "rec".equals(it.key) ? lib().recommendations(40) : lib().recentlyAdded(200);
                    play(recent.contains(it.track) ? recent : new ArrayList<>(Collections.singletonList(it.track)), it.track, null);
                }
                break;
            case T_ARTIST:
                if (it.nativeArtist != null) {
                    IosgramMusicCatalogSheets.showArtist(this, currentAccount, it.nativeArtist);
                } else {
                    presentFragment(new IosgramMyMusicActivity(MODE_ARTIST, it.text, 0));
                }
                break;
            case T_PLAYLIST:
                presentFragment(new IosgramMyMusicActivity(MODE_PLAYLIST, null, it.playlist != null ? it.playlist.id : (it.number < 0 ? it.number : -1)));
                break;
            case T_NEW_PLAYLIST:
                if ("saf_add".equals(it.key)) {
                    IosgramSafMusic.requestAddFolder(this);
                } else if ("add".equals(it.key)) {
                    presentFragment(new IosgramMyMusicActivity(MODE_PICK, null, playlistId));
                } else {
                    askPlaylistName(null, null, name -> {
                        final IosgramMusicLibrary.Playlist p = lib().createPlaylist(name);
                        presentFragment(new IosgramMyMusicActivity(MODE_PLAYLIST, null, p.id));
                    });
                }
                break;
            case T_SONG:
                if (mode == MODE_PICK) {
                    togglePick(it.track);
                    if (view instanceof SongCell) ((SongCell) view).updatePick();
                } else {
                    final boolean isCatalog = "bots".equals(it.key) || "bots_all".equals(it.key);
                    play(isCatalog ? botTracks : "server".equals(it.key) ? serverTracks : pageTracks, it.track, null);
                }
                break;
        }
    }

    /** @param order null — keep the current shuffle state (tap on a song); true/false — «Перемешать» / «Слушать» */
    private void play(ArrayList<IosgramMusicLibrary.Track> list, IosgramMusicLibrary.Track start, Boolean order) {
        if (list == null || list.isEmpty()) return;
        if (order != null) {
            final boolean shuffle = order;
            if (shuffle != org.telegram.messenger.SharedConfig.shuffleMusic || org.telegram.messenger.SharedConfig.playOrderReversed) {
                org.telegram.messenger.SharedConfig.setPlaybackOrderType(shuffle ? 2 : 0);
            }
        }
        if (start == null) {
            start = order != null && order ? list.get(org.telegram.messenger.Utilities.random.nextInt(list.size())) : list.get(0);
        }
        // 32c MUS-15 + 32d C5-04: notify user when local/deleted track is missing, while allowing content:// SAF URIs
        final MessageObject startMo = start != null ? start.mo() : null;
        final String attach = startMo != null && startMo.messageOwner != null ? startMo.messageOwner.attachPath : null;
        if (start == null || startMo == null || (startMo.getDocument() == null && TextUtils.isEmpty(attach))) {
            BulletinFactory.of(this).createErrorBulletin(t("Исходный аудиофайл недоступен или удалён", "Audio file is unavailable or was deleted")).show();
            return;
        }
        if (!TextUtils.isEmpty(attach) && startMo.getId() < 0
                && !attach.startsWith("content://") && !attach.startsWith("iosmusic://")) {
            final java.io.File local = new java.io.File(attach);
            if (!local.exists() || local.length() == 0) {
                BulletinFactory.of(this).createErrorBulletin(t("Локальный аудиофайл был перемещён или удалён", "Local audio file was moved or deleted")).show();
                return;
            }
        }
        if (!MediaController.getInstance().iosgramSetPlaylist(IosgramMusicLibrary.messages(list), startMo)) {
            BulletinFactory.of(this).createErrorBulletin(t("Не удалось воспроизвести трек", "Unable to play this track")).show();
            return;
        }
        if (miniPlayer != null) miniPlayer.update();
    }

    private boolean picked(IosgramMusicLibrary.Track t) {
        final IosgramMusicLibrary.Playlist p = lib().playlist(playlistId);
        return p != null && p.docs.contains(t.docId);
    }

    private void togglePick(IosgramMusicLibrary.Track t) {
        final IosgramMusicLibrary.Playlist p = lib().playlist(playlistId);
        if (p == null) return;
        if (p.docs.contains(t.docId)) {
            lib().removeFromPlaylist(p, t.docId);
        } else {
            lib().addToPlaylist(p, t.mo());
        }
    }

    private void showTrackMenu(View anchor, IosgramMusicLibrary.Track t) {
        if (t == null || getParentActivity() == null) return;
        final MessageObject tmo = t.mo();
        final int iconColor = Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, getResourceProvider());
        final boolean liked = IosgramMusicLikes.isLiked(tmo);
        final MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
        final ItemOptions o = ItemOptions.makeOptions(this, anchor);
        if (playing != null && playing.isMusic() && tmo != null && !MediaController.getInstance().isPlayingMessage(tmo)) {
            o.add(new IosgramMusicGlyph(IosgramMusicGlyph.PLAY_NEXT, 24, iconColor), t("Воспроизвести далее", "Play Next"), () -> {
                if (MediaController.getInstance().iosgramPlayNext(tmo)) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, t("Песня будет следующей", "Will play next")).show();
                }
            });
            o.add(new IosgramMusicGlyph(IosgramMusicGlyph.SONGS, 24, iconColor), t("В конец очереди", "Play Later"), () -> {
                if (MediaController.getInstance().iosgramPlayLater(tmo)) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, t("Добавлено в конец очереди", "Added to end of queue")).show();
                }
            });
        }
        o.add(new IosgramMusicGlyph(liked ? IosgramMusicGlyph.HEART_FILL : IosgramMusicGlyph.HEART, 24, iconColor),
            liked ? t("Убрать из любимых", "Remove from Favourites") : t("Нравится", "Love"), () -> IosgramMusicLikes.toggle(tmo));
        o.add(new IosgramMusicGlyph(IosgramMusicGlyph.PLAYLISTS, 24, iconColor), t("Добавить в плейлист…", "Add to a Playlist…"), () -> showAddToPlaylist(anchor, tmo));
        if (t.album != null || !TextUtils.isEmpty(t.artist)) {
            if (mode != MODE_ARTIST && !TextUtils.isEmpty(t.artist)) {
                o.add(new IosgramMusicGlyph(IosgramMusicGlyph.ARTISTS, 24, iconColor), t("Перейти к артисту", "Go to Artist"), () -> presentFragment(new IosgramMyMusicActivity(MODE_ARTIST, t.artistOrUnknown(), 0)));
            }
        }
        if (!t.safLocal && !t.nativeProvider && lib().track(t.docId) != null) {
            o.add(R.drawable.msg_edit, t("Изменить…", "Edit…"), () -> IosgramMusicEditSheet.editTrack(this, lib().track(t.docId)));
        }
        if (t.nativeProvider && lib().track(t.docId) == null && tmo != null) {
            o.add(new IosgramMusicGlyph(IosgramMusicGlyph.PLUS, 24, iconColor),
                t("Добавить в медиатеку", "Add to Library"), () -> {
                    lib().addMessageObject(tmo);
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, t("Добавлено в медиатеку", "Added to Library")).show();
                });
        }
        if (tmo != null) {
            o.add(R.drawable.iosgram_settings_features, t("В ассистента", "Send to Assistant"),
                () -> org.telegram.ui.iosgram.assistant.IosgramAssistantBridge.forwardOne(this, tmo, tmo.getDialogId(), t("Моя музыка", "My Music")));
        }
        if (!t.safLocal && !t.nativeProvider) {
            o.add(R.drawable.msg_message, t("Показать в чате", "Show in Chat"), () -> openMessage(tmo));
            o.add(R.drawable.msg_shareout, t("Поделиться песней…", "Share Song…"), () -> {
                if (getParentActivity() != null && tmo != null) showDialog(ShareAlert.createShareAlert(getParentActivity(), tmo, null, false, null, false));
            });
        } else if (t.nativeProvider) {
            if (tmo != null) IosgramMusicProviders.prefetchTrackForShare(tmo);
            o.add(R.drawable.msg_shareout, t("Поделиться песней…", "Share Song…"), () -> {
                if (getParentActivity() != null && tmo != null) {
                    IosgramMusicProviders.prefetchTrackForShare(tmo);
                    showDialog(ShareAlert.createShareAlert(getParentActivity(), tmo, null, false, null, false));
                }
            });
            if (tmo != null && tmo.messageOwner != null && !TextUtils.isEmpty(tmo.messageOwner.message)) {
                final String shareUrl = tmo.messageOwner.message;
                o.add(R.drawable.msg_link, t("Скопировать ссылку", "Copy Track Link"), () -> {
                    if (AndroidUtilities.addToClipboard(shareUrl)) {
                        BulletinFactory.of(this).createCopyBulletin(t("Ссылка скопирована", "Link copied")).show();
                    }
                });
            }
        }
        if (mode == MODE_PLAYLIST && playlistId > 0) {
            final IosgramMusicLibrary.Playlist p = lib().playlist(playlistId);
            if (p != null) {
                o.add(R.drawable.msg_delete, t("Удалить из плейлиста", "Remove from Playlist"), true, () -> lib().removeFromPlaylist(p, t.docId));
            }
        } else if (mode != MODE_FAVORITES && !t.safLocal) {
            o.add(R.drawable.msg_delete, t("Удалить из Моей музыки", "Remove from My Music"), true, () -> {
                lib().remove(t);
                if (IosgramMusicLikes.isLiked(tmo)) IosgramMusicLikes.toggle(tmo);
            });
        }
        o.setGravity(Gravity.RIGHT).show();
    }

    private void showAlbumMenu(View anchor, IosgramMusicLibrary.Album al) {
        final int iconColor = Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, getResourceProvider());
        final ItemOptions o = ItemOptions.makeOptions(this, anchor);
        o.add(new IosgramMusicGlyph(IosgramMusicGlyph.PLAY, 24, iconColor), t("Слушать", "Play"), () -> play(al.tracks, null, false));
        o.add(new IosgramMusicGlyph(IosgramMusicGlyph.SHUFFLE, 24, iconColor), t("Перемешать", "Shuffle"), () -> play(al.tracks, null, true));
        o.add(new IosgramMusicGlyph(IosgramMusicGlyph.DOWNLOADED, 24, iconColor), t("Скачать весь альбом", "Download Album"), () -> {
            int queued = 0;
            for (IosgramMusicLibrary.Track tr : al.tracks) {
                final MessageObject trMo = tr.mo();
                if (!lib().isDownloaded(tr) && trMo != null && trMo.getDocument() != null) {
                    FileLoader.getInstance(currentAccount).loadFile(trMo.getDocument(), trMo, FileLoader.PRIORITY_NORMAL, 0);
                    queued++;
                }
            }
            BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_download,
                queued > 0 ? t("Загрузка альбома начата (" + queued + ")", "Downloading album (" + queued + ")")
                           : t("Все песни альбома уже загружены", "Album already downloaded")).show();
        });
        boolean allLiked = !al.tracks.isEmpty();
        for (IosgramMusicLibrary.Track tr : al.tracks) {
            if (!IosgramMusicLikes.isLiked(tr.mo())) {
                allLiked = false;
                break;
            }
        }
        final boolean loved = allLiked;
        o.add(new IosgramMusicGlyph(loved ? IosgramMusicGlyph.HEART_FILL : IosgramMusicGlyph.HEART, 24, iconColor),
            loved ? t("Убрать из любимых", "Remove from Favourites") : t("Нравится", "Love"), () -> {
                final ArrayList<IosgramMusicLibrary.Track> list = new ArrayList<>(al.tracks);
                for (IosgramMusicLibrary.Track tr : list) {
                    final MessageObject trMo = tr.mo();
                    if (trMo != null && IosgramMusicLikes.isLiked(trMo) == loved) IosgramMusicLikes.toggle(trMo);
                }
                BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, loved
                    ? t("Альбом убран из любимых", "Album removed from Favourites")
                    : t("Песни альбома добавлены в «Любимые песни»", "Album songs added to Favourite Songs")).show();
            });
        o.add(R.drawable.msg_edit, t("Изменить альбом…", "Edit Album…"), () -> IosgramMusicEditSheet.editAlbum(this, al));
        o.add(R.drawable.msg_delete, t("Удалить из Моей музыки", "Remove from My Music"), true, () -> {
            final AlertDialog d = new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(t("Удалить альбом?", "Remove Album?"))
                .setMessage(t("Альбом «" + al.title + "» пропадёт из Моей музыки. Сами сообщения в чатах останутся.",
                    "“" + al.title + "” will be removed from My Music. The messages in your chats stay."))
                .setPositiveButton(t("Удалить", "Remove"), (di, w) -> {
                    final ArrayList<IosgramMusicLibrary.Track> list = new ArrayList<>(al.tracks);
                    for (IosgramMusicLibrary.Track tr : list) {
                        final MessageObject trMo = tr.mo();
                        if (trMo != null && IosgramMusicLikes.isLiked(trMo)) IosgramMusicLikes.toggle(trMo);
                    }
                    lib().removeAll(list);
                    if (mode == MODE_ALBUM) finishFragment();
                })
                .setNegativeButton(t("Отмена", "Cancel"), null)
                .create();
            showDialog(d);
            final View b = d.getButton(AlertDialog.BUTTON_POSITIVE);
            if (b instanceof TextView) ((TextView) b).setTextColor(Theme.getColor(Theme.key_text_RedBold, getResourceProvider()));
        });
        o.setGravity(Gravity.RIGHT).show();
    }

    private static IosgramMusicLibrary.Track coverTrack(IosgramMusicLibrary.Album album) {
        return album == null ? null : coverTrack(album.tracks);
    }

    private static IosgramMusicLibrary.Track coverTrack(ArrayList<IosgramMusicLibrary.Track> tracks) {
        IosgramMusicLibrary.Track fallback = null;
        IosgramMusicLibrary.Track remoteCover = null;
        for (IosgramMusicLibrary.Track track : tracks) {
            if (track == null) continue;
            if (fallback == null) fallback = track;
            final MessageObject message = track.mo();
            final TLRPC.Document document = message != null ? message.getDocument() : null;
            if (document == null) continue;
            if (IosgramMusicEdits.cover(document.id) != null) return track;
            final TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(document.thumbs, 360);
            if (thumb instanceof TLRPC.TL_photoSize || thumb instanceof TLRPC.TL_photoSizeProgressive) return track;
            if (remoteCover == null && !TextUtils.isEmpty(message.getArtworkUrl(false))) remoteCover = track;
        }
        return remoteCover != null ? remoteCover : fallback;
    }

    /** #72 M3: after an edit in {@link IosgramMusicEditSheet}; the album key may change (new name / artist). */
    void onEdited(String newAlbumKey) {
        lib().editsChanged();
        if (mode == MODE_ALBUM && newAlbumKey != null && !newAlbumKey.equals(param)) {
            presentFragment(new IosgramMyMusicActivity(MODE_ALBUM, newAlbumKey, 0), true);
        }
    }

    private void showAddToPlaylist(View anchor, MessageObject mo) {
        final ItemOptions o = ItemOptions.makeOptions(this, anchor);
        final int iconColor = Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, getResourceProvider());
        o.add(new IosgramMusicGlyph(IosgramMusicGlyph.PLUS, 24, iconColor), t("Новый плейлист…", "New Playlist…"), () -> askPlaylistName(null, null, name -> {
            final IosgramMusicLibrary.Playlist p = lib().createPlaylist(name);
            lib().addToPlaylist(p, mo);
            BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, t("Добавлено в «" + name + "»", "Added to “" + name + "”")).show();
        }));
        for (IosgramMusicLibrary.Playlist p : lib().playlists()) {
            o.add(new IosgramMusicGlyph(IosgramMusicGlyph.PLAYLISTS, 24, iconColor), p.name, () -> {
                final boolean added = lib().addToPlaylist(p, mo);
                BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, added ? t("Добавлено в «" + p.name + "»", "Added to “" + p.name + "”") : t("Песня уже в этом плейлисте", "Already in this playlist")).show();
            });
        }
        o.setGravity(Gravity.RIGHT).show();
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode == IosgramSafMusic.REQ_OPEN_SAF_TREE && getParentActivity() != null) {
            IosgramSafMusic.handleActivityResult(getParentActivity(), requestCode, resultCode, data, () -> {
                rebuild();
                BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, t("Локальная папка подключена", "Local folder connected")).show();
            });
        }
    }

    private void showSafManageMenu() {
        final View anchor = simpleActionBar;
        final ItemOptions o = ItemOptions.makeOptions(this, anchor);
        final int iconColor = Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, getResourceProvider());
        o.add(new IosgramMusicGlyph(IosgramMusicGlyph.PLUS, 24, iconColor), t("Подключить папку…", "Connect Folder…"), () -> IosgramSafMusic.requestAddFolder(this));
        o.add(R.drawable.msg_retry, t("Пересканировать папки", "Rescan Folders"), () -> {
            IosgramSafMusic.rescanAllFolders(() -> {
                rebuild();
                BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, t("Папки обновлены", "Folders rescanned")).show();
            });
        });
        for (String uriStr : IosgramSafMusic.getFolderUris()) {
            final String u = uriStr;
            String label = android.net.Uri.decode(u);
            if (label.length() > 36) label = "…" + label.substring(label.length() - 35);
            o.add(R.drawable.msg_delete, t("Отключить ", "Remove ") + label, true, () -> IosgramSafMusic.removeFolder(u, this::rebuild));
        }
        o.setGravity(Gravity.RIGHT).show();
    }

    private void showPlaylistMenu() {
        if (playlistId < 0) {
            final String plName = playlistId == -1 ? t("Любимые песни", "Favourite Songs")
                : playlistId == -2 ? t("Топ-25 хитов", "Top 25 Most Played")
                : playlistId == -3 ? t("Недавно добавленные", "Recently Added")
                : t("Редко слушаемые", "Rarely Played");
            ItemOptions.makeOptions(this, simpleActionBar)
                .add(R.drawable.msg_shareout, t("Экспорт в .m3u8", "Export as .m3u8"), () -> IosgramSafMusic.exportPlaylist(getParentActivity(), currentAccount, plName, pageTracks, false))
                .add(R.drawable.msg_shareout, t("Экспорт в .json", "Export as .json"), () -> IosgramSafMusic.exportPlaylist(getParentActivity(), currentAccount, plName, pageTracks, true))
                .setGravity(Gravity.RIGHT)
                .show();
            return;
        }
        final IosgramMusicLibrary.Playlist p = lib().playlist(playlistId);
        if (p == null) return;
        View anchor = simpleActionBar;
        showPlaylistRowMenu(anchor, p);
    }

    private void showPlaylistRowMenu(View anchor, IosgramMusicLibrary.Playlist p) {
        final int iconColor = Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, getResourceProvider());
        ItemOptions.makeOptions(this, anchor)
            .add(new IosgramMusicGlyph(IosgramMusicGlyph.PLUS, 24, iconColor), t("Добавить музыку", "Add Music"), () -> presentFragment(new IosgramMyMusicActivity(MODE_PICK, null, p.id)))
            .add(R.drawable.msg_shareout, t("Экспорт в .m3u8", "Export as .m3u8"), () -> IosgramSafMusic.exportPlaylist(getParentActivity(), currentAccount, p.name, lib().tracksOf(p), false))
            .add(R.drawable.msg_shareout, t("Экспорт в .json", "Export as .json"), () -> IosgramSafMusic.exportPlaylist(getParentActivity(), currentAccount, p.name, lib().tracksOf(p), true))
            .add(R.drawable.msg_edit, t("Переименовать", "Rename"), () -> askPlaylistName(t("Переименовать плейлист", "Rename Playlist"), p.name, name -> lib().renamePlaylist(p, name)))
            .add(R.drawable.msg_delete, t("Удалить плейлист", "Delete Playlist"), true, () -> {
                final AlertDialog d = new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                    .setTitle(t("Удалить плейлист?", "Delete Playlist?"))
                    .setMessage(t("Плейлист «" + p.name + "» будет удалён. Песни останутся в Моей музыке.", "“" + p.name + "” will be deleted. The songs stay in My Music."))
                    .setPositiveButton(t("Удалить", "Delete"), (di, w) -> {
                        lib().deletePlaylist(p);
                        if (mode == MODE_PLAYLIST) finishFragment();
                    })
                    .setNegativeButton(t("Отмена", "Cancel"), null)
                    .create();
                showDialog(d);
                final View b = d.getButton(AlertDialog.BUTTON_POSITIVE);
                if (b instanceof TextView) ((TextView) b).setTextColor(Theme.getColor(Theme.key_text_RedBold, getResourceProvider()));
            })
            .setGravity(Gravity.RIGHT)
            .show();
    }

    private interface NameCallback {
        void onName(String name);
    }

    private void askPlaylistName(String title, String initial, NameCallback cb) {
        final Context context = getParentActivity();
        if (context == null) return;
        final EditTextBoldCursor edit = new EditTextBoldCursor(context);
        edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        edit.setTypeface(IosFonts.regular());
        edit.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        edit.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, getResourceProvider()));
        edit.setHint(t("Название плейлиста", "Playlist Name"));
        edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        edit.setImeOptions(EditorInfo.IME_ACTION_DONE);
        edit.setCursorColor(accent());
        edit.setCursorSize(dp(20));
        edit.setCursorWidth(1.5f);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(10));
        bg.setColor(Theme.isCurrentThemeDark() ? 0xFF2C2C2E : 0xFFEFEFF4);
        edit.setBackground(bg);
        edit.setPadding(dp(12), dp(10), dp(12), dp(10));
        if (initial != null) {
            edit.setText(initial);
            edit.setSelection(initial.length());
        }
        final FrameLayout wrap = new FrameLayout(context);
        wrap.addView(edit, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 22, 6, 22, 4));
        final AlertDialog[] holder = new AlertDialog[1];
        final Runnable done = () -> {
            final String name = edit.getText() == null ? "" : edit.getText().toString().trim();
            if (name.isEmpty()) {
                AndroidUtilities.shakeViewSpring(edit, -4);
                return;
            }
            if (holder[0] != null) holder[0].dismiss();
            cb.onName(name.length() > 64 ? name.substring(0, 64) : name);
        };
        final AlertDialog d = new AlertDialog.Builder(context, getResourceProvider())
            .setTitle(title != null ? title : t("Новый плейлист", "New Playlist"))
            .setView(wrap)
            .setPositiveButton(initial != null ? t("Готово", "Done") : t("Создать", "Create"), null)
            .setNegativeButton(t("Отмена", "Cancel"), null)
            .create();
        holder[0] = d;
        d.setOnShowListener(di -> {
            final View b = d.getButton(AlertDialog.BUTTON_POSITIVE);
            if (b != null) b.setOnClickListener(v -> done.run());
            edit.requestFocus();
            AndroidUtilities.showKeyboard(edit);
        });
        edit.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE || event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER) {
                done.run();
                return true;
            }
            return false;
        });
        showDialog(d);
    }

    private void openMessage(MessageObject mo) {
        if (mo == null || mo.currentAccount != currentAccount) return;
        final long did = mo.getDialogId();
        final Bundle args = new Bundle();
        if (DialogObject.isEncryptedDialog(did)) {
            args.putInt("enc_id", DialogObject.getEncryptedChatId(did));
        } else if (DialogObject.isUserDialog(did)) {
            args.putLong("user_id", did);
        } else {
            args.putLong("chat_id", -did);
        }
        args.putInt("message_id", mo.getId());
        presentFragment(new ChatActivity(args));
    }

    // ---- views -------------------------------------------------------------------------------------------------

    /** Square (or round) artwork with the gray placeholder note under it. */
    private class CoverView extends FrameLayout {
        final BackupImageView image;
        float radiusDp;
        boolean round;
        private String boundKey;

        CoverView(Context context, float radiusDp) {
            super(context);
            this.radiusDp = radiusDp;
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    final float r = round ? view.getWidth() / 2f : dp(CoverView.this.radiusDp);
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
                }
            });
            setClipToOutline(true);
            image = new BackupImageView(context);
            // #72 M3: covers fade in smoothly when they really load (network / disk).
            // #97: no forced fade for covers already in memory — entering the tab showed every cover fading in again.
            image.getImageReceiver().setCrossfadeDuration(200);
            image.getImageReceiver().setForceCrossfade(false);
            addView(image, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            setPlaceholder(IosgramMusicGlyph.SONGS, false);
        }

        void setPlaceholder(int glyph, boolean pink) {
            final GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, pink
                ? new int[]{0xFFFB5C74, 0xFFFA233B}
                : dark() ? new int[]{0xFF3A3A3C, 0xFF2C2C2E} : new int[]{0xFFE5E5EA, 0xFFD1D1D6});
            final int glyphColor = pink ? Color.WHITE : dark() ? 0xFF8E8E93 : 0xFFAEAEB2;
            final IosgramMusicGlyph gl = new IosgramMusicGlyph(glyph, 24, glyphColor);
            setBackground(new Drawable() {
                @Override
                public void draw(Canvas canvas) {
                    g.setBounds(getBounds());
                    g.draw(canvas);
                    final int s = (int) (Math.min(getBounds().width(), getBounds().height()) * 0.42f);
                    final int cx = getBounds().centerX(), cy = getBounds().centerY();
                    gl.setBounds(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2);
                    gl.draw(canvas);
                }

                @Override
                public void setAlpha(int alpha) {
                }

                @Override
                public void setColorFilter(android.graphics.ColorFilter colorFilter) {
                }

                @Override
                public int getOpacity() {
                    return android.graphics.PixelFormat.TRANSLUCENT;
                }
            });
        }

        void bindUrl(String url, String filter) {
            final String key = "url:" + url;
            if (key.equals(boundKey)) return;
            boundKey = key;
            if (TextUtils.isEmpty(url)) {
                image.clearImage();
                return;
            }
            image.setImage(url, filter, null);
        }

        void bind(MessageObject mo, int sizeDp) {
            bind(mo, sizeDp, true);
        }

        void bind(MessageObject mo, int sizeDp, boolean allowGuess) {
            final String own = mo != null && mo.getDocument() != null ? IosgramMusicEdits.cover(mo.getDocument().id) : null;
            final String key = (mo == null ? "" : mo.getDocument() != null ? String.valueOf(mo.getDocument().id) : String.valueOf(mo.getId())) + (own != null ? own : "") + (allowGuess ? "" : "|ng");
            if (key.equals(boundKey)) return;
            boundKey = key;
            if (mo == null) {
                image.clearImage();
                return;
            }
            final String filterOwn = sizeDp + "_" + sizeDp;
            if (own != null) {
                image.setImage(ImageLocation.getForPath(own), filterOwn, null, null, null, 0, 1, mo); // #72 M3: own cover
                return;
            }
            final TLRPC.Document doc = mo.getDocument();
            ImageLocation thumbLocation = null;
            final TLRPC.PhotoSize thumb = doc != null ? FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 360) : null;
            // #80: the full picture from the file's tags (when the song is on the device) instead of the 90–320 px thumb
            final String hq = IosgramCoverCache.get(mo, () -> {
                if (key.equals(boundKey)) {
                    boundKey = null;
                    bind(mo, sizeDp, allowGuess);
                }
            });
            if (hq != null) {
                thumbLocation = ImageLocation.getForPath(hq);
            } else if (thumb instanceof TLRPC.TL_photoSize || thumb instanceof TLRPC.TL_photoSizeProgressive) {
                thumbLocation = ImageLocation.getForDocument(thumb, doc);
            }
            final String filter = sizeDp + "_" + sizeDp;
            final String attachPath = mo.messageOwner != null ? mo.messageOwner.attachPath : null;
            final boolean isNative = org.telegram.ui.iosgram.music.IosgramMusicTrack.isMusicUri(attachPath);
            final org.telegram.ui.iosgram.music.IosgramMusicTrack ntr = isNative
                ? org.telegram.ui.iosgram.music.IosgramMusicProviders.findTrackByUri(attachPath) : null;
            if (thumbLocation != null) {
                // Keep the authentic cover (provider cover / ID3 APIC / embedded Telegram thumb); never overwrite with fuzzy iTunes guess
                image.setImage(thumbLocation, filter, null, null, null, 0, 1, mo);
            } else if (ntr != null && !TextUtils.isEmpty(ntr.coverUrl)) {
                image.setImage(ImageLocation.getForPath(ntr.coverUrl), filter, null, null, null, 0, 1, mo);
            } else if (!isNative && allowGuess) {
                final String art = MessageObject.iosgramStrictArtworkUrl(doc, sizeDp <= 100);
                if (!TextUtils.isEmpty(art)) {
                    image.setImage(ImageLocation.getForPath(art), filter, null, null, null, 0, 1, mo);
                } else {
                    image.clearImage();
                }
            } else {
                image.clearImage();
            }
        }
    }

    /** #69: a menu row on a rounded plate, as in Settings (plate 16 dp from the edges, radius 26, inset divider). */
    private class RowCell extends FrameLayout {
        final ImageView icon;
        final TextView text;
        final ImageView chevron;
        boolean divider, first, last;
        private final Paint plate = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint press = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path = new android.graphics.Path();
        private final RectF rect = new RectF();
        private final float[] radii = new float[8];
        private float pressed;
        private ValueAnimator pressAnimator;

        RowCell(Context context) {
            super(context);
            setWillNotDraw(false);
            icon = new ImageView(context);
            icon.setScaleType(ImageView.ScaleType.CENTER);
            addView(icon, LayoutHelper.createFrame(30, 30, Gravity.LEFT | Gravity.CENTER_VERTICAL, 30, 0, 0, 0));
            text = new TextView(context);
            text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            text.setTypeface(IosFonts.regular());
            text.setTextColor(textColor());
            text.setSingleLine(true);
            text.setEllipsize(TextUtils.TruncateAt.END);
            addView(text, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 74, 0, 56, 0));
            chevron = new ImageView(context);
            chevron.setScaleType(ImageView.ScaleType.CENTER);
            chevron.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.CHEVRON, 14, dark() ? 0xFF5A5A5E : 0xFFC4C4C7).setStrokeUnits(2.6f));
            addView(chevron, LayoutHelper.createFrame(20, 20, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 30, 0));
        }

        void set(Item it) {
            icon.setImageDrawable(new RowIcon(it.glyph)); // #72 M3: white glyph on a coloured square, as in Settings
            text.setText(it.text);
            divider = it.divider;
            first = it.first;
            last = it.last;
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(52), MeasureSpec.EXACTLY));
        }

        @Override
        public void setPressed(boolean p) {
            final boolean was = isPressed();
            super.setPressed(p);
            if (was == p) return;
            if (pressAnimator != null) pressAnimator.cancel();
            pressAnimator = ValueAnimator.ofFloat(pressed, p ? 1f : 0f);
            pressAnimator.setDuration(p ? 60 : 280);
            pressAnimator.addUpdateListener(a -> {
                pressed = (float) a.getAnimatedValue();
                invalidate();
            });
            pressAnimator.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float r = dp(26);
            rect.set(dp(16), 0, getWidth() - dp(16), getHeight());
            final float rt = first ? r : 0, rb = last ? r : 0;
            radii[0] = radii[1] = radii[2] = radii[3] = rt;
            radii[4] = radii[5] = radii[6] = radii[7] = rb;
            path.rewind();
            path.addRoundRect(rect, radii, android.graphics.Path.Direction.CW);
            plate.setColor(Theme.getColor(Theme.key_windowBackgroundWhite, getResourceProvider()));
            canvas.drawPath(path, plate);
            if (pressed > 0) {
                press.setColor(Theme.getColor(Theme.key_listSelector, getResourceProvider()));
                press.setAlpha((int) (press.getAlpha() * pressed));
                canvas.drawPath(path, press);
            }
            if (divider) canvas.drawLine(dp(74), getHeight() - 1, getWidth() - dp(16), getHeight() - 1, Theme.dividerPaint);
        }
    }

    /** #72 M3: the Settings look — a white glyph on a coloured rounded square (30 dp, radius 8). */
    private static int rowColor(int glyph) {
        if (IosgramAccent.accentIcons()) return accent(); // #73 N15
        if (glyph == IosgramMusicGlyph.PLAYLISTS) return 0xFFFF9500;
        if (glyph == IosgramMusicGlyph.ARTISTS) return 0xFFFF2D55;
        if (glyph == IosgramMusicGlyph.ALBUMS) return 0xFF5856D6;
        if (glyph == IosgramMusicGlyph.SONGS) return 0xFF007AFF;
        if (glyph == IosgramMusicGlyph.HEART) return 0xFFFF3B30;
        if (glyph == IosgramMusicGlyph.DOWNLOADED) return 0xFF34C759;
        if (glyph == IosgramMusicGlyph.FOLDERS) return 0xFF5AC8FA;
        return accent();
    }

    private static class RowIcon extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final IosgramMusicGlyph glyph;
        private final RectF r = new RectF();

        private Drawable lib;

        private final boolean fullCanvasGlyph;

        RowIcon(int g) {
            fullCanvasGlyph = g == IosgramMusicGlyph.FOLDERS;
            p.setColor(rowColor(g));
            glyph = new IosgramMusicGlyph(g == IosgramMusicGlyph.HEART ? IosgramMusicGlyph.HEART_FILL : g, 18, Color.WHITE);
            // #77 R0: filled SF Symbols as on the iPhone (music.note.list, music.mic, square.stack.fill, music.note,
            // star.fill, arrow.down.circle.fill) — see tools/gen_music_glyphs.py
            final int res;
            switch (g) {
                case IosgramMusicGlyph.PLAYLISTS: res = org.telegram.messenger.R.drawable.iosgram_lib_playlists; break;
                case IosgramMusicGlyph.ARTISTS: res = org.telegram.messenger.R.drawable.iosgram_lib_artists; break;
                case IosgramMusicGlyph.ALBUMS: res = org.telegram.messenger.R.drawable.iosgram_lib_albums; break;
                case IosgramMusicGlyph.SONGS: res = org.telegram.messenger.R.drawable.iosgram_lib_songs; break;
                case IosgramMusicGlyph.HEART: res = org.telegram.messenger.R.drawable.iosgram_lib_favorites; break;
                case IosgramMusicGlyph.DOWNLOADED: res = org.telegram.messenger.R.drawable.iosgram_lib_downloaded; break;
                case IosgramMusicGlyph.FOLDERS: res = org.telegram.messenger.R.drawable.ios_item_list_icons_folder; break;
                default: res = 0;
            }
            if (res != 0) {
                try {
                    lib = androidx.core.content.ContextCompat.getDrawable(org.telegram.messenger.ApplicationLoader.applicationContext, res).mutate();
                    lib.setColorFilter(new android.graphics.PorterDuffColorFilter(Color.WHITE, android.graphics.PorterDuff.Mode.SRC_IN));
                } catch (Throwable e) {
                    lib = null;
                }
            }
        }

        @Override
        public int getIntrinsicWidth() {
            return dp(30);
        }

        @Override
        public int getIntrinsicHeight() {
            return dp(30);
        }

        @Override
        public void draw(Canvas canvas) {
            r.set(getBounds());
            canvas.drawRoundRect(r, dp(8), dp(8), p);
            final int cx = getBounds().centerX(), cy = getBounds().centerY();
            if (lib != null) {
                // the iOS item-list folder glyph is drawn on a 30 pt canvas (own padding) — give it the whole square
                final int s = fullCanvasGlyph ? Math.min(getBounds().width(), getBounds().height()) : dp(21);
                lib.setBounds(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2);
                lib.draw(canvas);
                return;
            }
            final int s = dp(19);
            glyph.setBounds(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2);
            glyph.draw(canvas);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    private class HeaderCell extends FrameLayout {
        final TextView text;

        HeaderCell(Context context) {
            super(context);
            text = new TextView(context);
            text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 19); // #72 M3: smaller (was 22)
            text.setTypeface(IosFonts.bold());
            text.setTextColor(textColor());
            text.setSingleLine(true);
            addView(text, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.BOTTOM, 20, 20, 16, 8));
        }
    }

    /** #72 M3: «Недавно добавленные · Недавно прослушанные» — two titles side by side, the chosen one is bright. */
    private class RecentHeaderCell extends LinearLayout {
        final TextView[] tabs = new TextView[2];

        RecentHeaderCell(Context context) {
            super(context);
            setOrientation(HORIZONTAL);
            setPadding(dp(20), dp(20), dp(16), dp(8));
            final String[] names = {t("Недавно добавленные", "Recently Added"), t("Недавно прослушанные", "Recently Played")};
            for (int i = 0; i < 2; i++) {
                final int idx = i;
                final TextView tv = new TextView(context);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 19);
                tv.setTypeface(IosFonts.bold());
                tv.setSingleLine(true);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                tv.setText(names[i]);
                tv.setOnClickListener(v -> {
                    if (recentTab == idx) return;
                    recentTab = idx;
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                    rebuild();
                });
                tabs[i] = tv;
                addView(tv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, i == 0 ? 14 : 0, 0));
            }
        }

        void set(int count) {
            tabs[1].setVisibility(count > 1 ? VISIBLE : GONE);
            for (int i = 0; i < 2; i++) {
                final LayoutParams lp = (LayoutParams) tabs[i].getLayoutParams();
                lp.weight = count > 1 ? 1f : 0f;
                lp.width = count > 1 ? 0 : LayoutHelper.WRAP_CONTENT;
                tabs[i].setTextColor(i == recentTab ? textColor() : (dark() ? 0xFF5A5A5E : 0xFFB4B4B8));
            }
            requestLayout();
        }
    }

    private class TileCell extends LinearLayout {
        final CoverView cover;
        final TextView title, sub;
        int column;

        TileCell(Context context) {
            super(context);
            setOrientation(VERTICAL);
            cover = new CoverView(context, 14); // #69: rounder (was 8)
            cover.setElevation(dp(1));
            addView(cover, new LayoutParams(LayoutHelper.MATCH_PARENT, 0));
            title = new TextView(context);
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            title.setTypeface(IosFonts.medium());
            title.setTextColor(textColor());
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 7, 0, 0));
            sub = new TextView(context);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            sub.setTypeface(IosFonts.regular());
            sub.setTextColor(grayColor());
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 16));
        }

        @Override
        public void setPressed(boolean pressed) {
            final boolean was = isPressed();
            super.setPressed(pressed);
            if (was != pressed) {
                // iOS: a pressed tile dims (no highlight rectangle)
                cover.animate().alpha(pressed ? 0.6f : 1f).setDuration(pressed ? 60 : 240).start();
            }
        }

        void set(Item it) {
            column = it.column;
            setPadding(column == 0 ? dp(16) : dp(7), 0, column == 0 ? dp(7) : dp(16), 0);
            if (it.nativeAlbum != null) {
                cover.setPlaceholder(it.nativeAlbum.isPlaylist() ? IosgramMusicGlyph.PLAYLISTS : IosgramMusicGlyph.ALBUMS, false);
                cover.bindUrl(it.nativeAlbum.coverUrl, "180_180");
            } else if (it.remoteAlbum != null && !TextUtils.isEmpty(it.remoteAlbum.artworkUrl)) {
                cover.bindUrl(it.remoteAlbum.artworkUrl, "180_180");
            } else {
                cover.bind(it.track != null ? it.track.mo() : null, 180, !it.noGuess);
            }
            title.setText(it.text);
            sub.setText(it.sub);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int w = MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight();
            cover.getLayoutParams().height = w;
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        }
    }

    private class SongCell extends FrameLayout {
        final CoverView cover;
        final TextView number;
        final TextView title, sub;
        final ImageView more;
        final ImageView heart;
        IosgramMusicLibrary.Track track;
        boolean divider, numbered;

        SongCell(Context context) {
            super(context);
            setWillNotDraw(false);
            cover = new CoverView(context, 8); // #100: a bit rounder (was 5)
            addView(cover, LayoutHelper.createFrame(48, 48, Gravity.LEFT | Gravity.CENTER_VERTICAL, 16, 0, 0, 0));
            number = new TextView(context);
            number.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            number.setTypeface(IosFonts.regular());
            number.setTextColor(grayColor());
            number.setGravity(Gravity.CENTER);
            addView(number, LayoutHelper.createFrame(30, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 12, 0, 0, 0));
            final LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            title = new TextView(context);
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            title.setTypeface(IosFonts.semibold());
            title.setTextColor(textColor());
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(title);
            sub = new TextView(context);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            sub.setTypeface(IosFonts.regular());
            sub.setTextColor(grayColor());
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
            addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 78, 0, 72, 0));
            heart = new ImageView(context);
            heart.setScaleType(ImageView.ScaleType.CENTER);
            // #80: 12 dp was barely visible next to the 22 dp ⋯ — 17 dp like the iOS Music «favourited» star
            heart.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.HEART_FILL, 17, accent()));
            addView(heart, LayoutHelper.createFrame(24, 24, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 46, 0));
            more = new ImageView(context);
            more.setScaleType(ImageView.ScaleType.CENTER);
            more.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, getResourceProvider()), Theme.RIPPLE_MASK_CIRCLE_20DP));
            more.setOnClickListener(v -> {
                if (track == null) return;
                if (mode == MODE_PICK) {
                    togglePick(track);
                    updatePick();
                } else {
                    showTrackMenu(SongCell.this, track);
                }
            });
            addView(more, LayoutHelper.createFrame(44, 44, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 6, 0));
            setBackground(Theme.getSelectorDrawable(false));
        }

        void set(Item it) {
            track = it.track;
            divider = it.divider;
            numbered = it.number > 0;
            cover.setVisibility(numbered ? GONE : VISIBLE);
            number.setVisibility(numbered ? VISIBLE : GONE);
            number.setText(String.valueOf(it.number));
            if (!numbered) cover.bind(track.mo(), 48);
            final ViewGroup texts = (ViewGroup) title.getParent();
            final LayoutParams lp = (LayoutParams) texts.getLayoutParams();
            lp.leftMargin = dp(numbered ? 52 : 78);
            title.setText(track.title);
            final StringBuilder sb = new StringBuilder(track.artistOrUnknown());
            if (mode != MODE_ALBUM && !TextUtils.isEmpty(track.album)) sb.append(", ").append(track.album);
            final boolean isSingleScopeResult = "bots".equals(it.key);
            if (track.nativeProvider && !isSingleScopeResult && !TextUtils.isEmpty(track.providerBadge)) {
                sb.append(", ").append(track.providerBadge);
            }
            if (track.duration > 1 && ("bots".equals(it.key) || "bots_all".equals(it.key))) {
                sb.append(", ").append(IosgramMusicCatalogSheets.formatDuration((int) Math.round(track.duration)));
            }
            if (track.isPreview) {
                sb.append(", ").append(LocaleController.getString(R.string.IosMusicPreviewShort));
            }
            sub.setText(sb);
            sub.setVisibility(numbered && mode == MODE_ALBUM ? GONE : VISIBLE);
            if (mode == MODE_PICK) {
                updatePick();
            } else {
                more.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.MORE, 22, textColor()));
            }
            heart.setVisibility(mode != MODE_PICK && mode != MODE_FAVORITES && IosgramMusicLikes.isLiked(track.mo()) ? VISIBLE : GONE);
            updatePlaying();
            invalidate();
        }

        void updatePick() {
            if (track == null) return;
            final boolean p = picked(track);
            more.setImageDrawable(new IosgramMusicGlyph(p ? IosgramMusicGlyph.CHECK : IosgramMusicGlyph.PLUS, 22, accent()).setStrokeUnits(2.4f));
        }

        void updatePlaying() {
            if (track == null) return;
            final MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
            final boolean current = playing != null && playing.getDocument() != null && playing.getDocument().id == track.docId;
            title.setTextColor(current ? accent() : textColor());
            if (numbered) number.setTextColor(current ? accent() : grayColor());
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(numbered ? 50 : 64), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (divider) canvas.drawLine(dp(numbered ? 52 : 78), getHeight() - 1, getWidth(), getHeight() - 1, Theme.dividerPaint);
        }
    }

    private class ArtistCell extends FrameLayout {
        final CoverView cover;
        final TextView name;
        final TextView subtitle;
        boolean divider;

        ArtistCell(Context context) {
            super(context);
            setWillNotDraw(false);
            cover = new CoverView(context, 24);
            cover.round = true;
            cover.setPlaceholder(IosgramMusicGlyph.ARTISTS, false);
            addView(cover, LayoutHelper.createFrame(48, 48, Gravity.LEFT | Gravity.CENTER_VERTICAL, 16, 0, 0, 0));
            final LinearLayout col = new LinearLayout(context);
            col.setOrientation(LinearLayout.VERTICAL);
            name = new TextView(context);
            name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            name.setTypeface(IosFonts.medium());
            name.setTextColor(textColor());
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(name);
            subtitle = new TextView(context);
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            subtitle.setTypeface(IosFonts.regular());
            subtitle.setTextColor(grayColor());
            subtitle.setSingleLine(true);
            subtitle.setEllipsize(TextUtils.TruncateAt.END);
            subtitle.setVisibility(GONE);
            col.addView(subtitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
            addView(col, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 78, 0, 44, 0));
            final ImageView chevron = new ImageView(context);
            chevron.setScaleType(ImageView.ScaleType.CENTER);
            chevron.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.CHEVRON, 16, dark() ? 0xFF5A5A5E : 0xFFC4C4C7).setStrokeUnits(2.6f));
            addView(chevron, LayoutHelper.createFrame(20, 20, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 16, 0));
            setBackground(Theme.getSelectorDrawable(false));
        }

        void set(Item it) {
            name.setText(it.text);
            if (!TextUtils.isEmpty(it.sub)) {
                subtitle.setText(it.sub);
                subtitle.setVisibility(VISIBLE);
            } else {
                subtitle.setVisibility(GONE);
            }
            if (it.nativeArtist != null) {
                cover.bindUrl(it.nativeArtist.avatarUrl, "96_96");
            } else {
                cover.bind(it.track != null ? it.track.mo() : null, 48);
            }
            divider = it.divider;
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(64), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (divider) canvas.drawLine(dp(78), getHeight() - 1, getWidth(), getHeight() - 1, Theme.dividerPaint);
        }
    }

    private class PlaylistCell extends FrameLayout {
        final CoverView cover;
        final TextView name, sub;

        PlaylistCell(Context context) {
            super(context);
            setWillNotDraw(false);
            cover = new CoverView(context, 10); // #100: a bit rounder (was 6)
            addView(cover, LayoutHelper.createFrame(60, 60, Gravity.LEFT | Gravity.CENTER_VERTICAL, 16, 0, 0, 0));
            final LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            name = new TextView(context);
            name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            name.setTypeface(IosFonts.medium());
            name.setTextColor(textColor());
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(name);
            sub = new TextView(context);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            sub.setTypeface(IosFonts.regular());
            sub.setTextColor(grayColor());
            sub.setSingleLine(true);
            texts.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
            addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 90, 0, 44, 0));
            final ImageView chevron = new ImageView(context);
            chevron.setScaleType(ImageView.ScaleType.CENTER);
            chevron.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.CHEVRON, 16, dark() ? 0xFF5A5A5E : 0xFFC4C4C7).setStrokeUnits(2.6f));
            addView(chevron, LayoutHelper.createFrame(20, 20, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 16, 0));
            setBackground(Theme.getSelectorDrawable(false));
        }

        void set(Item it) {
            name.setText(it.text);
            name.setTextColor(textColor());
            sub.setVisibility(VISIBLE);
            sub.setText(it.sub);
            if (it.playlist == null) {
                cover.setPlaceholder(it.number < -1 ? IosgramMusicGlyph.SONGS : IosgramMusicGlyph.HEART_FILL, it.number == -1 || it.number == 0);
                final ArrayList<IosgramMusicLibrary.Track> smartTracks = it.number == -1 ? lib().liked()
                    : it.number == -2 ? lib().smartTop25()
                    : it.number == -3 ? lib().recentlyAdded(50)
                    : it.number == -4 ? lib().smartRarelyPlayed(40) : new ArrayList<>();
                final IosgramMusicLibrary.Track artworkTrack = coverTrack(smartTracks);
                cover.bind(artworkTrack != null ? artworkTrack.mo() : null, 60);
            } else {
                cover.setPlaceholder(IosgramMusicGlyph.PLAYLISTS, false);
                final ArrayList<IosgramMusicLibrary.Track> tr = lib().tracksOf(it.playlist);
                final IosgramMusicLibrary.Track artworkTrack = coverTrack(tr);
                cover.bind(artworkTrack != null ? artworkTrack.mo() : null, 60);
            }
        }

        void setNew(String key) {
            name.setText("saf_add".equals(key) ? t("Добавить папку с музыкой…", "Add Music Folder…")
                : "add".equals(key) ? t("Добавить музыку", "Add Music") : t("Новый плейлист…", "New Playlist…"));
            name.setTextColor(accent());
            sub.setVisibility(GONE);
            cover.boundKey = null;
            cover.image.clearImage();
            final GradientDrawable g = new GradientDrawable();
            g.setColor(fillColor());
            cover.setBackground(g);
            final ImageView plus = new ImageView(getContext());
            cover.removeAllViews();
            cover.addView(cover.image, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            plus.setScaleType(ImageView.ScaleType.CENTER);
            plus.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.PLUS, 28, accent()).setStrokeUnits(2.2f));
            cover.addView(plus, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(76), MeasureSpec.EXACTLY));
        }
    }

    private class ButtonsCell extends LinearLayout {
        ButtonsCell(Context context) {
            super(context);
            setOrientation(HORIZONTAL);
            setPadding(dp(16), dp(10), dp(16), dp(14));
            addView(button(context, IosgramMusicGlyph.PLAY, t("Слушать", "Play"), false), LayoutHelper.createLinear(0, 48, 1f, 0, 0, 7, 0));
            addView(button(context, IosgramMusicGlyph.SHUFFLE, t("Перемешать", "Shuffle"), true), LayoutHelper.createLinear(0, 48, 1f, 7, 0, 0, 0));
        }

        private View button(Context context, int glyph, String text, boolean shuffle) {
            final LinearLayout b = new LinearLayout(context);
            b.setOrientation(HORIZONTAL);
            b.setGravity(Gravity.CENTER);
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(12));
            bg.setColor(fillColor());
            b.setBackground(bg);
            b.setForeground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, getResourceProvider()), Theme.RIPPLE_MASK_ROUNDRECT_6DP));
            final ImageView iv = new ImageView(context);
            iv.setImageDrawable(new IosgramMusicGlyph(glyph, 18, accent()).setStrokeUnits(2.4f));
            b.addView(iv, LayoutHelper.createLinear(18, 18, Gravity.CENTER_VERTICAL, 0, 0, 7, 0));
            final TextView tv = new TextView(context);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            tv.setTypeface(IosFonts.semibold());
            tv.setTextColor(accent());
            tv.setText(text);
            tv.setSingleLine(true);
            b.addView(tv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
            b.setOnClickListener(v -> play(pageTracks, null, shuffle));
            return b;
        }
    }

    private class HeroCell extends LinearLayout {
        final CoverView cover;
        final TextView title, sub;

        HeroCell(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            cover = new CoverView(context, 16);
            cover.setElevation(dp(14));
            addView(cover, new LayoutParams(0, 0));
            title = new TextView(context);
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 21);
            title.setTypeface(IosFonts.semibold());
            title.setTextColor(textColor());
            title.setGravity(Gravity.CENTER);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 18, 24, 0));
            sub = new TextView(context);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            sub.setTypeface(IosFonts.regular());
            sub.setTextColor(accent());
            sub.setGravity(Gravity.CENTER);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 1, 24, 4));
            setPadding(0, dp(12), 0, 0);
        }

        void set(Item it) {
            if (it.track == null) {
                cover.setPlaceholder(it.glyph == IosgramMusicGlyph.HEART_FILL ? IosgramMusicGlyph.HEART_FILL : IosgramMusicGlyph.PLAYLISTS, it.glyph == IosgramMusicGlyph.HEART_FILL);
                cover.bind(null, 260);
            } else {
                cover.bind(it.track.mo(), 260, !it.noGuess);
            }
            title.setText(it.text);
            sub.setText(it.sub);
            sub.setOnClickListener(mode == MODE_ALBUM ? v -> presentFragment(new IosgramMyMusicActivity(MODE_ARTIST, it.sub, 0)) : null);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int side = Math.min(dp(270), (int) (MeasureSpec.getSize(widthMeasureSpec) * 0.66f));
            final LayoutParams lp = (LayoutParams) cover.getLayoutParams();
            lp.width = side;
            lp.height = side;
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        }
    }

    /** iOS search field (rounded, magnifier), one instance per page — the list never recreates it. */
    private class SearchField extends FrameLayout {
        final EditTextBoldCursor edit;
        final ImageView clear;

        SearchField(Context context) {
            super(context);
            final FrameLayout box = new FrameLayout(context);
            // #69: a glass pill (glass fill + 0.8 pt rim), as the search capsules of the app
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(22));
            final int glassFill = org.telegram.ui.ios.IosGlass.legacyFill(org.telegram.ui.ios.IosGlass.Kind.PANEL, dark(), 0);
            bg.setColor(dark() ? 0xFF1C1C1E : 0xFFFFFFFF);
            bg.setStroke(Math.max(1, dp(0.8f)), org.telegram.ui.ios.IosGlass.legacyRim(glassFill, dark()));
            org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable glassBg = null;
            if (pinnedSearch()) {
                // #78 S7: liquid glass, like the tab bar (the list scrolls under the field)
                try {
                    glassBg = getBaseSimpleGlass().factory.create(box, org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl.mainTabs(getResourceProvider()));
                    glassBg.setRadius(dp(22));
                    glassBg.setPadding(0);
                } catch (Throwable e) {
                    glassBg = null;
                }
            }
            box.setBackground(glassBg != null ? glassBg : bg);
            box.setElevation(glassBg != null ? 0 : dp(2));
            box.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(22));
                }
            });
            final ImageView mag = new ImageView(context);
            mag.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.SEARCH, 18, 0xFF8E8E93).setStrokeUnits(2.4f));
            box.addView(mag, LayoutHelper.createFrame(18, 18, Gravity.LEFT | Gravity.CENTER_VERTICAL, 14, 0, 0, 0));
            edit = new EditTextBoldCursor(context);
            edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
            edit.setTypeface(IosFonts.regular());
            edit.setTextColor(textColor());
            edit.setHintTextColor(0xFF8E8E93);
            edit.setHint(t("Поиск музыки", "Search Music"));
            edit.setSingleLine(true);
            edit.setBackground(null);
            edit.setPadding(0, 0, 0, 0);
            edit.setCursorColor(accent());
            edit.setCursorSize(dp(19));
            edit.setCursorWidth(1.5f);
            edit.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            box.addView(edit, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.LEFT, 40, 0, 38, 0));
            clear = new ImageView(context);
            clear.setScaleType(ImageView.ScaleType.CENTER);
            final GradientDrawable cbg = new GradientDrawable();
            cbg.setShape(GradientDrawable.OVAL);
            cbg.setColor(0xFF8E8E93);
            clear.setBackground(cbg);
            // #78 S7: iOS xmark.circle.fill — 20 pt grey circle, a crisp 7 pt cross drawn here (the glyph was tiny / blurred)
            clear.setImageDrawable(new Drawable() {
                private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                {
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                    p.setStrokeWidth(dp(1.7f));
                }

                @Override
                public void draw(@androidx.annotation.NonNull android.graphics.Canvas canvas) {
                    p.setColor(dark() ? 0xFF1C1C1E : 0xFFFFFFFF);
                    final android.graphics.Rect b = getBounds();
                    final float cx = b.exactCenterX(), cy = b.exactCenterY(), h = dp(3.6f);
                    canvas.drawLine(cx - h, cy - h, cx + h, cy + h, p);
                    canvas.drawLine(cx + h, cy - h, cx - h, cy + h, p);
                }

                @Override
                public int getIntrinsicWidth() {
                    return dp(20);
                }

                @Override
                public int getIntrinsicHeight() {
                    return dp(20);
                }

                @Override
                public void setAlpha(int alpha) {
                }

                @Override
                public void setColorFilter(android.graphics.ColorFilter colorFilter) {
                }

                @Override
                public int getOpacity() {
                    return android.graphics.PixelFormat.TRANSLUCENT;
                }
            });
            clear.setVisibility(GONE);
            // #76 Q10: the 18 dp ✕ was nearly impossible to hit (taps fell to the list / the field) — a 44 dp touch
            // target around it, and the text is cleared explicitly
            final FrameLayout clearHit = new FrameLayout(context) {
                @Override
                public boolean onTouchEvent(android.view.MotionEvent ev) {
                    if (clear.getVisibility() != VISIBLE) return false;
                    if (ev.getAction() == android.view.MotionEvent.ACTION_UP) {
                        edit.setText("");
                        edit.requestFocus(); // #78 S7: iOS keeps the field active after ⊗
                        edit.setSelection(0);
                    }
                    return true;
                }
            };
            clearHit.addView(clear, LayoutHelper.createFrame(20, 20, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 12, 0));
            clearHit.setClickable(true);
            box.addView(clearHit, LayoutHelper.createFrame(44, LayoutHelper.MATCH_PARENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL));
            addView(box, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 44, Gravity.TOP, 16, 6, 16, 10));
            edit.setOnFocusChangeListener((v, hasFocus) -> {
                if (mode == MODE_LIBRARY && searchFocused != hasFocus) {
                    searchFocused = hasFocus;
                    if (TextUtils.isEmpty(query)) {
                        // Phase 8 #16: defer rebuild out of synchronous focus callback to prevent RecyclerView re-entrancy
                        v.post(() -> {
                            if (listView != null && TextUtils.isEmpty(query)) {
                                rebuild();
                            }
                        });
                    }
                }
            });
            edit.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    AndroidUtilities.hideKeyboard(edit);
                    if (mode == MODE_LIBRARY && !TextUtils.isEmpty(query)) {
                        AndroidUtilities.cancelRunOnUIThread(serverSearchRunnable);
                        serverQuery = query;
                        serverLoading = true;
                        rebuild();
                        AndroidUtilities.runOnUIThread(serverSearchRunnable);
                    }
                    return true;
                }
                return false;
            });
            edit.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    query = s == null ? "" : s.toString().trim();
                    clear.setVisibility(s != null && s.length() > 0 ? VISIBLE : GONE);
                    rebuild();
                }
            });
        }
    }

    private static String buildAlbumTileSub(IosgramMusicAlbum al, boolean includeProvider) {
        if (al == null) return "";
        final StringBuilder sb = new StringBuilder();
        if (!TextUtils.isEmpty(al.artist)) sb.append(al.artist);
        if (!TextUtils.isEmpty(al.year)) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(al.year);
        } else if (al.trackCount > 0) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(IosgramMusicCatalogSheets.formatTrackCount(al.trackCount));
        }
        if (includeProvider) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(IosgramMusicProviders.displayNameFor(al.providerId));
        }
        return sb.toString();
    }

    private static String categoryLabel(IosgramMusicProvider.SearchCategory cat) {
        switch (cat) {
            case TRACKS: return LocaleController.getString(R.string.IosMusicCatTracks);
            case ALBUMS: return LocaleController.getString(R.string.IosMusicCatAlbums);
            case PLAYLISTS: return LocaleController.getString(R.string.IosMusicCatPlaylists);
            case ARTISTS: return LocaleController.getString(R.string.IosMusicCatArtists);
            default: return LocaleController.getString(R.string.IosMusicCatAll);
        }
    }

    private GradientDrawable chipBg(int color, float radiusDp) {
        final GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    /** Horizontal iOS 26 Liquid Glass pill switcher for single-provider selection + category tabs. */
    private class ScopeBarCell extends LinearLayout {
        final LinearLayout providerRow;
        final LinearLayout categoryRow;
        final HorizontalScrollView categoryScroll;
        final boolean allowLiveGlass;

        ScopeBarCell(Context context) {
            this(context, false);
        }

        ScopeBarCell(Context context, boolean allowLiveGlass) {
            super(context);
            this.allowLiveGlass = allowLiveGlass;
            setOrientation(VERTICAL);
            setPadding(0, dp(2), 0, dp(6));
            setClipChildren(false);
            setClipToPadding(false);

            final HorizontalScrollView pScroll = new HorizontalScrollView(context);
            pScroll.setHorizontalScrollBarEnabled(false);
            pScroll.setOverScrollMode(OVER_SCROLL_NEVER);
            pScroll.setClipChildren(false);
            pScroll.setClipToPadding(false);
            providerRow = new LinearLayout(context);
            providerRow.setOrientation(HORIZONTAL);
            providerRow.setClipChildren(false);
            providerRow.setClipToPadding(false);
            providerRow.setPadding(dp(16), dp(2), dp(16), dp(4));
            pScroll.addView(providerRow, new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
            addView(pScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            categoryScroll = new HorizontalScrollView(context);
            categoryScroll.setHorizontalScrollBarEnabled(false);
            categoryScroll.setOverScrollMode(OVER_SCROLL_NEVER);
            categoryScroll.setClipChildren(false);
            categoryScroll.setClipToPadding(false);
            categoryRow = new LinearLayout(context);
            categoryRow.setOrientation(HORIZONTAL);
            categoryRow.setClipChildren(false);
            categoryRow.setClipToPadding(false);
            categoryRow.setPadding(dp(16), dp(2), dp(16), dp(2));
            categoryScroll.addView(categoryRow, new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
            addView(categoryScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        }

        private TextView makePill(String label, boolean selected, boolean compact, Runnable onTap) {
            final boolean isDark = dark();
            final int acc = accent();
            final float radiusPx = dp(compact ? 15f : 17f);
            final TextView tv = new TextView(getContext()) {
                private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                private final RectF rf = new RectF();
                @Override
                protected void onDraw(Canvas canvas) {
                    final float w = getWidth();
                    final float h = getHeight();
                    if (w > 0 && h > 0) {
                        final float r = h * 0.5f;
                        if (selected) {
                            // Clear, unmistakable translucent accent liquid-glass tint + bright top specular rim
                            rf.set(0f, 0f, w, h);
                            tintPaint.setStyle(Paint.Style.FILL);
                            tintPaint.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(acc, isDark ? 0xC8 : 0xE2));
                            canvas.drawRoundRect(rf, r, r, tintPaint);
                            final float sw = AndroidUtilities.dpf2(0.85f);
                            rf.set(sw * 0.5f, sw * 0.5f, w - sw * 0.5f, h - sw * 0.5f);
                            rimPaint.setStyle(Paint.Style.STROKE);
                            rimPaint.setStrokeWidth(sw);
                            rimPaint.setColor(isDark ? 0x66FFFFFF : 0x80FFFFFF);
                            canvas.drawRoundRect(rf, r, r, rimPaint);
                        } else if (allowLiveGlass) {
                            // Crisp glass specular rim on unselected Liquid Glass pills
                            final float sw = AndroidUtilities.dpf2(0.75f);
                            rf.set(sw * 0.5f, sw * 0.5f, w - sw * 0.5f, h - sw * 0.5f);
                            rimPaint.setStyle(Paint.Style.STROKE);
                            rimPaint.setStrokeWidth(sw);
                            rimPaint.setColor(isDark ? 0x33FFFFFF : 0x26000000);
                            canvas.drawRoundRect(rf, r, r, rimPaint);
                        }
                    }
                    super.onDraw(canvas);
                }
            };
            tv.setText(label);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, compact ? 12.5f : 13.5f);
            tv.setTypeface(selected ? IosFonts.semibold() : IosFonts.medium());
            tv.setSingleLine(true);
            final int fg = selected
                ? Color.WHITE
                : (isDark ? 0xD9F2F2F7 : 0xCC1C1C1E);
            tv.setTextColor(fg);

            org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable pillGlass = null;
            if (allowLiveGlass) {
                // Safe! floatingScopeBar is a sibling OVER listView (never recorded into listView's RenderNode).
                try {
                    final org.telegram.utils.glass.BaseFragmentSimpleGlass sg = getBaseSimpleGlass();
                    if (sg != null && sg.factory != null) {
                        pillGlass = sg.factory.create(tv,
                            org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl.mainTabs(getResourceProvider()));
                        pillGlass.setRadius(radiusPx);
                        pillGlass.setPadding(0);
                    }
                } catch (Throwable ignore) {
                    pillGlass = null;
                }
            }
            if (pillGlass != null) {
                tv.setBackground(pillGlass);
                tv.setClipToOutline(true);
                tv.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getHeight() * 0.5f);
                    }
                });
                tv.setElevation(0f);
            } else {
                tv.setBackground(org.telegram.ui.ios.IosLiquidPillDrawable.filterPill(selected, isDark));
                tv.setElevation(selected ? dp(1.5f) : 0f);
            }
            tv.setPadding(dp(compact ? 13 : 15), dp(compact ? 6 : 7.5f), dp(compact ? 13 : 15), dp(compact ? 6 : 7.5f));
            tv.setOnClickListener(v -> onTap.run());
            return tv;
        }

        void bind() {
            final String active = ensureSearchScope();
            providerRow.removeAllViews();
            for (IosgramMusicProvider p : IosgramMusicProviders.all()) {
                if (!IosgramMusicProviders.isProviderEnabled(p.id())) continue;
                final String pid = p.id();
                providerRow.addView(makePill(p.displayName(), pid.equals(active), false, () -> selectSearchScope(pid)),
                    LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 7, 0));
            }
            providerRow.addView(makePill(LocaleController.getString(R.string.IosMusicAllSources),
                IosgramMusicProviders.SCOPE_ALL.equals(active), false,
                () -> selectSearchScope(IosgramMusicProviders.SCOPE_ALL)),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 7, 0));
            providerRow.addView(makePill(LocaleController.getString(R.string.IosMusicLibrarySource),
                IosgramMusicProviders.SCOPE_LIBRARY.equals(active), false,
                () -> selectSearchScope(IosgramMusicProviders.SCOPE_LIBRARY)),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 7, 0));
            if (IosgramMusicProviders.telegramChannelSearchEnabled()) {
                providerRow.addView(makePill(LocaleController.getString(R.string.IosMusicTelegramSource),
                    IosgramMusicProviders.SCOPE_TELEGRAM.equals(active), false,
                    () -> selectSearchScope(IosgramMusicProviders.SCOPE_TELEGRAM)),
                    LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 0));
            }

            final ArrayList<IosgramMusicProvider.SearchCategory> cats = IosgramMusicProviders.categoriesForScope(active);
            categoryRow.removeAllViews();
            if (cats.size() <= 1 || TextUtils.isEmpty(query)) {
                categoryScroll.setVisibility(GONE);
                return;
            }
            categoryScroll.setVisibility(VISIBLE);
            for (int i = 0; i < cats.size(); i++) {
                final IosgramMusicProvider.SearchCategory c = cats.get(i);
                categoryRow.addView(makePill(categoryLabel(c), c == searchCategory, true, () -> selectSearchCategory(c)),
                    LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, i < cats.size() - 1 ? 6 : 0, 0));
            }
        }
    }

    /** Native iOS ContentUnavailableView-style error / auth / offline state card with Liquid Glass actions. */
    private class StateCardCell extends FrameLayout {
        final LinearLayout card;
        final FrameLayout iconBadge;
        final ImageView iconIv;
        final TextView titleTv;
        final TextView messageTv;
        final LinearLayout actionsRow;

        StateCardCell(Context context) {
            super(context);
            setPadding(dp(16), dp(22), dp(16), dp(22));
            card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setPadding(dp(24), dp(28), dp(24), dp(24));

            iconBadge = new FrameLayout(context);
            iconIv = new ImageView(context);
            iconIv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            iconBadge.addView(iconIv, LayoutHelper.createFrame(28, 28, Gravity.CENTER));
            card.addView(iconBadge, LayoutHelper.createLinear(56, 56, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 14));

            titleTv = new TextView(context);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
            titleTv.setTypeface(IosFonts.semibold());
            titleTv.setTextColor(textColor());
            titleTv.setGravity(Gravity.CENTER);
            card.addView(titleTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

            messageTv = new TextView(context);
            messageTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            messageTv.setTypeface(IosFonts.regular());
            messageTv.setTextColor(grayColor());
            messageTv.setGravity(Gravity.CENTER);
            messageTv.setLineSpacing(dp(2.5f), 1f);
            card.addView(messageTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

            actionsRow = new LinearLayout(context);
            actionsRow.setOrientation(LinearLayout.HORIZONTAL);
            actionsRow.setGravity(Gravity.CENTER);
            card.addView(actionsRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            addView(card, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        private TextView makeBtn(String label, boolean primary, Runnable tap) {
            final TextView tv = new TextView(getContext());
            tv.setText(label);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            tv.setTypeface(IosFonts.semibold());
            final boolean isDark = dark();
            tv.setTextColor(primary ? (isDark ? Color.WHITE : accent()) : textColor());
            tv.setBackground(org.telegram.ui.ios.IosLiquidPillDrawable.actionCapsule(primary, isDark));
            tv.setPadding(dp(18), dp(10), dp(18), dp(10));
            tv.setSingleLine(true);
            tv.setOnClickListener(v -> tap.run());
            return tv;
        }

        void bind(Item it) {
            final boolean isDark = dark();
            card.setBackground(new org.telegram.ui.ios.IosLiquidPillDrawable(false, isDark, 0, 26));
            final String scope = it.key != null ? it.key : ensureSearchScope();
            final IosgramMusicProvider.ErrorKind kind = it.errorKind != null ? it.errorKind : IosgramMusicProvider.ErrorKind.PROVIDER_ERROR;
            final String provName = IosgramMusicProviders.displayNameFor(scope);

            final int glyphRes;
            final int badgeTint;
            final String heading;
            if (kind == IosgramMusicProvider.ErrorKind.AUTH_REQUIRED || kind == IosgramMusicProvider.ErrorKind.AUTH_EXPIRED) {
                glyphRes = R.drawable.ios_item_list_icons_key;
                badgeTint = 0xFFFF9F0A;
                heading = t("Нужна авторизация: ", "Sign In Required: ") + provName;
            } else if (kind == IosgramMusicProvider.ErrorKind.OFFLINE) {
                glyphRes = R.drawable.ios_item_list_icons_proxy;
                badgeTint = 0xFF8E8E93;
                heading = t("Нет подключения к сети", "No Internet Connection");
            } else if (kind == IosgramMusicProvider.ErrorKind.PROXY_BLOCKED || kind == IosgramMusicProvider.ErrorKind.NETWORK_RESET || kind == IosgramMusicProvider.ErrorKind.TIMEOUT) {
                glyphRes = R.drawable.ios_item_list_icons_proxy;
                badgeTint = accent();
                heading = provName + " " + t("не отвечает", "Unavailable");
            } else if (kind == IosgramMusicProvider.ErrorKind.NONE) {
                glyphRes = R.drawable.ios_chat_list_search_music;
                badgeTint = 0xFF8E8E93;
                heading = t("Ничего не найдено", "No Results");
            } else {
                glyphRes = R.drawable.ios_item_list_icons_data;
                badgeTint = 0xFF8E8E93;
                heading = provName;
            }
            iconBadge.setBackground(new org.telegram.ui.ios.IosLiquidPillDrawable(true, isDark, badgeTint, 28));
            iconIv.setImageResource(glyphRes);
            iconIv.setColorFilter(isDark ? Color.WHITE : badgeTint, android.graphics.PorterDuff.Mode.SRC_IN);

            titleTv.setText(heading);
            final StringBuilder msg = new StringBuilder(!TextUtils.isEmpty(it.text)
                ? it.text
                : LocaleController.formatString(R.string.IosMusicNothingIn, provName));
            if (kind == IosgramMusicProvider.ErrorKind.NETWORK_RESET || kind == IosgramMusicProvider.ErrorKind.TIMEOUT) {
                msg.append("\n").append(t(
                    "Попробуйте повторить или указать прокси для музыки в «Источниках».",
                    "Try again or set a Music Proxy in Sources."));
            }
            messageTv.setText(msg);

            actionsRow.removeAllViews();
            final IosgramMusicProvider prov = IosgramMusicProviders.get(scope);
            final boolean isAuth = kind == IosgramMusicProvider.ErrorKind.AUTH_REQUIRED || kind == IosgramMusicProvider.ErrorKind.AUTH_EXPIRED;
            if (isAuth && prov != null && prov.supportsAuth()) {
                actionsRow.addView(makeBtn(LocaleController.getString(R.string.IosMusicConfigureToken), true,
                    () -> IosgramMusicCatalogSheets.showTokenDialog(IosgramMyMusicActivity.this, prov, IosgramMyMusicActivity.this::retryCurrentSearch)),
                    LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 5, 0, 5, 0));
            } else {
                actionsRow.addView(makeBtn(LocaleController.getString(R.string.IosMusicRetry), true,
                    IosgramMyMusicActivity.this::retryCurrentSearch),
                    LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 5, 0, 5, 0));
            }
            actionsRow.addView(makeBtn(LocaleController.getString(R.string.IosMusicOpenSources), false,
                () -> presentFragment(new IosgramMusicSourcesActivity(() -> {
                    ensureSearchScope();
                    retryCurrentSearch();
                }))),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 5, 0, 5, 0));
        }
    }

    private class LoadingCell extends LinearLayout {
        final TextView label;

        LoadingCell(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER);
            setPadding(dp(24), dp(36), dp(24), dp(36));
            // Phase 9 bonus fix: stock android.widget.ProgressBar rendered as a tiny 3px gray dot on dark OneUI
            final org.telegram.ui.Components.RadialProgressView spinner = new org.telegram.ui.Components.RadialProgressView(context);
            spinner.setSize(dp(26));
            spinner.setProgressColor(accent());
            addView(spinner, LayoutHelper.createLinear(34, 34));
            label = new TextView(context);
            label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            label.setTypeface(IosFonts.regular());
            label.setTextColor(grayColor());
            label.setGravity(Gravity.CENTER);
            addView(label, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));
        }
    }

    private class EmptyCell extends FrameLayout {
        final TextView text;

        EmptyCell(Context context) {
            super(context);
            text = new TextView(context);
            text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            text.setTypeface(IosFonts.regular());
            text.setTextColor(grayColor());
            text.setGravity(Gravity.CENTER);
            text.setLineSpacing(dp(2), 1f);
            addView(text, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 36, 40, 36, 40));
        }
    }

    /** #83 X16: «Показать ещё» (centred, accent) / the sort line (left, accent). */
    private class LinkCell extends FrameLayout {
        final TextView text;

        LinkCell(Context context) {
            super(context);
            text = new TextView(context);
            text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            text.setTypeface(IosFonts.medium());
            text.setSingleLine(true);
            text.setEllipsize(TextUtils.TruncateAt.END);
            addView(text, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 20, 10, 20, 10));
        }

        void set(CharSequence s, boolean centred) {
            text.setText(s);
            text.setTextColor(accent());
            text.setGravity(centred ? Gravity.CENTER : Gravity.LEFT);
        }
    }

    private class FooterCell extends FrameLayout {
        final TextView text;

        FooterCell(Context context) {
            super(context);
            text = new TextView(context);
            text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            text.setTypeface(IosFonts.regular());
            text.setTextColor(grayColor());
            text.setGravity(Gravity.LEFT);
            addView(text, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 16, 12, 16, 8));
        }
    }

    /** iOS 26 Apple Music floating mini player capsule. */
    /**
     * #72 M3: the mini player of «Моя музыка» in the page aesthetic — a plate like the menu rows (same colour, radius,
     * 16 dp edges), rounded cover, title + author, a filled accent play button, «next», and a thin accent progress line
     * along the bottom edge of the plate. Appears with a spring from below.
     */
    private class MiniPlayer extends FrameLayout {
        final CoverView cover;
        final TextView title, sub;
        final ImageView playPause, forward;
        private final Paint plate = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final android.graphics.Path clip = new android.graphics.Path();
        private float progress;
        private boolean pausedShown;
        private boolean glyphSet;
        private boolean initializedVis;
        private float swipeDownX, swipeDownY, swipeLastDx;
        private long swipeDownMs;
        private boolean swiping;

        MiniPlayer(Context context) {
            super(context);
            setWillNotDraw(false);
            setElevation(dp(6));
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getHeight() / 2f); // #77 R2: pill
                    outline.setAlpha(dark() ? 0.5f : 0.18f);
                }
            });
            cover = new CoverView(context, 12);
            addView(cover, LayoutHelper.createFrame(42, 42, Gravity.LEFT | Gravity.CENTER_VERTICAL, 11, 0, 0, 0));
            final LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            title = new TextView(context);
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            title.setTypeface(IosFonts.semibold());
            title.setTextColor(textColor());
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(title);
            sub = new TextView(context);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            sub.setTypeface(IosFonts.boldText() ? IosFonts.regular() : IosFonts.medium()); // #80: Bold Text — one step under the title
            sub.setTextColor(grayColor());
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
            addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 63, 0, 106, 0));
            playPause = new ImageView(context);
            playPause.setScaleType(ImageView.ScaleType.CENTER);
            // #77 R2: iOS 26 mini player — a plain play glyph, no filled circle
            playPause.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, getResourceProvider()), Theme.RIPPLE_MASK_CIRCLE_20DP));
            playPause.setOnClickListener(v -> {
                final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
                if (mo == null) return;
                v.animate().scaleX(0.86f).scaleY(0.86f).setDuration(80).withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(new android.view.animation.OvershootInterpolator(2.5f)).start()).start();
                if (MediaController.getInstance().isMessagePaused()) {
                    MediaController.getInstance().playMessage(mo);
                } else {
                    MediaController.getInstance().pauseMessage(mo);
                }
            });
            addView(playPause, LayoutHelper.createFrame(42, 42, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 52, 0));
            forward = new ImageView(context);
            forward.setScaleType(ImageView.ScaleType.CENTER);
            forward.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, getResourceProvider()), Theme.RIPPLE_MASK_CIRCLE_20DP));
            forward.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.FORWARD, 24, textColor()));
            forward.setOnClickListener(v -> MediaController.getInstance().playNextMessage());
            addView(forward, LayoutHelper.createFrame(42, 42, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 12, 0));
            setOnClickListener(v -> {
                if (getParentActivity() != null) IosgramNowPlaying.showFull(getParentActivity());
            });
            setVisibility(GONE);
        }

        private boolean isOverControl(float x, float y) {
            return (x >= playPause.getLeft() - dp(4) && x <= playPause.getRight() + dp(4) && y >= playPause.getTop() && y <= playPause.getBottom())
                || (x >= forward.getLeft() - dp(4) && x <= forward.getRight() + dp(4) && y >= forward.getTop() && y <= forward.getBottom());
        }

        @Override
        public boolean onInterceptTouchEvent(android.view.MotionEvent ev) {
            final int act = ev.getActionMasked();
            if (act == android.view.MotionEvent.ACTION_DOWN) {
                swipeDownX = ev.getX();
                swipeDownY = ev.getY();
                swipeLastDx = 0f;
                swipeDownMs = android.os.SystemClock.uptimeMillis();
                swiping = false;
                return false;
            }
            if (act == android.view.MotionEvent.ACTION_MOVE && swipeDownX >= dp(18) && !isOverControl(swipeDownX, swipeDownY)) {
                final float dx = ev.getX() - swipeDownX;
                final float dy = ev.getY() - swipeDownY;
                final int slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.25f) {
                    swiping = true;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }
            }
            return super.onInterceptTouchEvent(ev);
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent ev) {
            final int act = ev.getActionMasked();
            if (act == android.view.MotionEvent.ACTION_DOWN) {
                swipeDownX = ev.getX();
                swipeDownY = ev.getY();
                swipeLastDx = 0f;
                swipeDownMs = android.os.SystemClock.uptimeMillis();
                swiping = false;
            } else if (act == android.view.MotionEvent.ACTION_MOVE && swipeDownX >= dp(18) && !isOverControl(swipeDownX, swipeDownY)) {
                final float dx = ev.getX() - swipeDownX;
                final float dy = ev.getY() - swipeDownY;
                final int slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if (!swiping && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.25f) {
                    swiping = true;
                    setPressed(false);
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (swiping) {
                    swipeLastDx = dx;
                    final float maxShift = dp(64);
                    final float tx = Math.max(-maxShift, Math.min(maxShift, dx * 0.55f));
                    setTranslationX(tx);
                    setAlpha(1f - Math.min(0.32f, Math.abs(tx) / dp(140)));
                    return true;
                }
            } else if ((act == android.view.MotionEvent.ACTION_UP || act == android.view.MotionEvent.ACTION_CANCEL) && swiping) {
                final float dx = swipeLastDx;
                final long dt = Math.max(1L, android.os.SystemClock.uptimeMillis() - swipeDownMs);
                final float vel = Math.abs(dx) * 1000f / dt;
                swiping = false;
                swipeLastDx = 0f;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                if (act == android.view.MotionEvent.ACTION_UP && (Math.abs(dx) >= dp(46) || (Math.abs(dx) >= dp(24) && vel >= dp(360)))) {
                    try { performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); } catch (Throwable ignore) {}
                    if (dx < 0) MediaController.getInstance().playNextMessage();
                    else MediaController.getInstance().playPreviousMessage();
                }
                animate().translationX(0f).alpha(1f).setDuration(220)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(1.2f)).start();
                return true;
            }
            return super.onTouchEvent(ev);
        }

        private org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable glass;
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            post(this::ensureGlass);
        }

        /** Phase 9 #5: true live GPU Liquid Glass pill (same sg.factory + mainTabs provider as tab bar &amp; search bar, NOT frosted blur). */
        private void ensureGlass() {
            if (glass != null || getHeight() <= 0) return;
            try {
                final org.telegram.utils.glass.BaseFragmentSimpleGlass sg = getBaseSimpleGlass();
                if (sg != null && sg.factory != null) {
                    glass = sg.factory.create(this,
                        org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl.mainTabs(getResourceProvider()));
                } else if (sg != null && sg.frostedFactory != null) {
                    glass = sg.frostedFactory.create(this)
                        .setColorProvider(org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl.mainTabs(getResourceProvider()));
                } else if (simpleActionBar != null) {
                    glass = simpleActionBar.createMenuGlass(this);
                }
            } catch (Throwable e) {
                org.telegram.messenger.FileLog.e(e);
                glass = null;
            }
            if (glass != null) {
                glass.setRadius(getHeight() / 2f);
                glass.setPadding(0);
                setBackground(glass);
                setClipToOutline(true);
                setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getHeight() * 0.5f);
                    }
                });
                setElevation(0);
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (glass != null) glass.setRadius(h / 2f);
            else post(this::ensureGlass);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float r = getHeight() / 2f;
            rect.set(0, 0, getWidth(), getHeight());
            clip.rewind();
            clip.addRoundRect(rect, r, r, android.graphics.Path.Direction.CW);
            if (glass == null) {
                // fallback: neutral frosted glass fill with a thin rim (matches Now Playing)
                final int f = IosgramMaterial.fallbackTint(dark());
                plate.setColor(f);
                canvas.drawPath(clip, plate);
                rim.setStyle(Paint.Style.STROKE);
                rim.setStrokeWidth(Math.max(1, dp(0.8f)));
                rim.setColor(org.telegram.ui.ios.IosGlass.legacyRim(f, dark()));
                canvas.drawPath(clip, rim);
            }
            // progress line inside the pill, inset by the radius so it follows the capsule shape
            final float h = dp(2f);
            final float left = r * 0.7f, right = getWidth() - r * 0.7f, y = getHeight() - dp(5);
            track.setColor(dark() ? 0x1FFFFFFF : 0x14000000);
            canvas.drawRoundRect(left, y - h, right, y, h / 2, h / 2, track);
            progressPaint.setColor(accent());
            canvas.drawRoundRect(left, y - h, left + (right - left) * progress, y, h / 2, h / 2, progressPaint);
        }

        private long smoothAnchorMs;
        private float smoothAnchorProgress = -1f;
        private int smoothAnchorMsgId;
        private boolean smoothPosted;
        private final Runnable smoothRunnable = new Runnable() {
            @Override
            public void run() {
                smoothPosted = false;
                if (!isAttachedToWindow() || getVisibility() != VISIBLE || getWindowVisibility() != VISIBLE
                        || !org.telegram.messenger.ApplicationLoader.isScreenOn
                        || org.telegram.messenger.ApplicationLoader.mainInterfacePaused
                        || MediaController.getInstance().isMessagePaused()) {
                    return;
                }
                updateProgress();
            }
        };

        private float computeSmooth(MessageObject mo) {
            if (mo == null) return 0f;
            final float raw = Math.max(0f, Math.min(1f, mo.audioProgress));
            final int id = mo.getId();
            final long now = android.os.SystemClock.elapsedRealtime();
            if (id != smoothAnchorMsgId || smoothAnchorProgress < 0f || Math.abs(raw - smoothAnchorProgress) > 0.0001f) {
                smoothAnchorMsgId = id;
                smoothAnchorProgress = raw;
                smoothAnchorMs = now;
            }
            final MediaController mc = MediaController.getInstance();
            final long docId = mo.getDocument() != null ? mo.getDocument().id : 0L;
            if (mc.isMessagePaused() || mc.isDownloadingCurrentMessage()
                    || IosgramMusicProviders.isResolvingStream(docId)) {
                return raw;
            }
            // Never extrapolate forward from 0 while stream is resolving/buffering or duration is placeholder (<= 1s)
            final double durSec = mo.getDuration();
            if (durSec <= 1.5 || (raw <= 0.0001f && mo.audioProgressSec <= 0)) {
                return raw;
            }
            final float speed = Math.max(0.25f, mc.getPlaybackSpeed(true));
            final float dtSec = Math.min(0.6f, Math.max(0f, (now - smoothAnchorMs) / 1000f));
            return Math.max(0f, Math.min(1f, smoothAnchorProgress + (float) ((dtSec * speed) / durSec)));
        }

        void updateProgress() {
            final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
            final float p = computeSmooth(mo);
            if (Math.abs(p - progress) > 0.0002f) {
                progress = p;
                invalidate();
            }
            if (!smoothPosted && mo != null && !MediaController.getInstance().isMessagePaused()
                    && isAttachedToWindow() && getVisibility() == VISIBLE && getWindowVisibility() == VISIBLE
                    && org.telegram.messenger.ApplicationLoader.isScreenOn
                    && !org.telegram.messenger.ApplicationLoader.mainInterfacePaused) {
                smoothPosted = true;
                postOnAnimation(smoothRunnable);
            }
        }

        void update() {
            final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
            final boolean show = mo != null && mo.isMusic();
            if (show) {
                title.setText(mo.getMusicTitle());
                sub.setText(mo.getMusicAuthor());
                cover.bind(mo, 42);
                final boolean paused = MediaController.getInstance().isMessagePaused();
                if (!glyphSet || paused != pausedShown) {
                    glyphSet = true;
                    pausedShown = paused;
                    playPause.setImageDrawable(new IosgramMusicGlyph(paused ? IosgramMusicGlyph.PLAY : IosgramMusicGlyph.PAUSE, 22, textColor()));
                }
                updateProgress();
            }
            final boolean first = !initializedVis;
            initializedVis = true;
            if (show != (getVisibility() == VISIBLE)) {
                animate().cancel();
                if (show) {
                    setVisibility(VISIBLE);
                    setTranslationX(0f);
                    if (first) {
                        setAlpha(1f);
                        setScaleX(1f);
                        setScaleY(1f);
                        setTranslationY(0f);
                    } else {
                        setAlpha(0f);
                        setScaleX(0.94f);
                        setScaleY(0.94f);
                        setTranslationY(dp(28));
                        animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0).setDuration(340)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(1.05f)).start();
                    }
                } else {
                    if (first) {
                        setVisibility(GONE);
                    } else {
                        animate().alpha(0f).translationY(dp(28)).setDuration(180).withEndAction(() -> setVisibility(GONE)).start();
                    }
                }
            }
        }
    }

    /**
     * Phase 32 #6: Reusable floating liquid-glass mini-player with left/right swipe-to-skip for sub-screens
     * (e.g. remote artist / album / playlist fragments in {@link org.telegram.ui.iosgram.music.IosgramMusicCatalogSheets}).
     */
    public static final class FloatingMiniPlayer extends FrameLayout implements NotificationCenter.NotificationCenterDelegate {
        private final BaseFragment host;
        private final org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory glassFactory;
        private final Runnable onVisChanged;
        private final BackupImageView cover;
        private final TextView title, sub;
        private final ImageView playPause, forward;
        private final Paint plate = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final android.graphics.Path clip = new android.graphics.Path();
        private org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable glass;
        private float progress;
        private boolean pausedShown, glyphSet, initializedVis, observing;
        private String boundCoverKey;
        private float swipeDownX, swipeDownY, swipeLastDx;
        private long swipeDownMs;
        private boolean swiping;
        private boolean smoothPosted;

        private final Runnable smoothRunnable = () -> {
            smoothPosted = false;
            if (!isAttachedToWindow() || getVisibility() != VISIBLE || getWindowVisibility() != VISIBLE
                    || !org.telegram.messenger.ApplicationLoader.isScreenOn
                    || org.telegram.messenger.ApplicationLoader.mainInterfacePaused
                    || MediaController.getInstance().isMessagePaused()) {
                return;
            }
            updateProgress();
        };

        public static FloatingMiniPlayer attach(
                BaseFragment host,
                FrameLayout parent,
                org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory glassFactory,
                Runnable onVisChanged) {
            final FloatingMiniPlayer mp = new FloatingMiniPlayer(host.getContext() != null ? host.getContext() : parent.getContext(), host, glassFactory, onVisChanged);
            parent.addView(mp, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 60, Gravity.BOTTOM, 16, 0, 16, 12));
            mp.update();
            return mp;
        }

        private FloatingMiniPlayer(Context context, BaseFragment host,
                org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory glassFactory,
                Runnable onVisChanged) {
            super(context);
            this.host = host;
            this.glassFactory = glassFactory;
            this.onVisChanged = onVisChanged;
            setWillNotDraw(false);
            setClipToOutline(true);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getHeight() * 0.5f);
                }
            });
            cover = new BackupImageView(context);
            cover.setRoundRadius(dp(12));
            addView(cover, LayoutHelper.createFrame(42, 42, Gravity.LEFT | Gravity.CENTER_VERTICAL, 11, 0, 0, 0));

            final LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            title = new TextView(context);
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            title.setTypeface(IosFonts.semibold());
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(title);
            sub = new TextView(context);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            sub.setTypeface(IosFonts.boldText() ? IosFonts.regular() : IosFonts.medium());
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
            addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 63, 0, 106, 0));

            playPause = new ImageView(context);
            playPause.setScaleType(ImageView.ScaleType.CENTER);
            playPause.setOnClickListener(v -> {
                final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
                if (mo == null) return;
                if (MediaController.getInstance().isMessagePaused()) MediaController.getInstance().playMessage(mo);
                else MediaController.getInstance().pauseMessage(mo);
            });
            addView(playPause, LayoutHelper.createFrame(42, 42, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 52, 0));

            forward = new ImageView(context);
            forward.setScaleType(ImageView.ScaleType.CENTER);
            forward.setOnClickListener(v -> MediaController.getInstance().playNextMessage());
            addView(forward, LayoutHelper.createFrame(42, 42, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

            setOnClickListener(v -> {
                final android.app.Activity act = host.getParentActivity();
                if (act != null) IosgramNowPlaying.showFull(act);
            });
            applyThemeColors();
            setVisibility(GONE);
        }

        public boolean isPlayerVisible() {
            return getVisibility() == VISIBLE;
        }

        public void applyBottomInset(int bottomInsetPx) {
            if (getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                final ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) getLayoutParams();
                final int want = bottomInsetPx + dp(10);
                if (lp.bottomMargin != want) {
                    lp.bottomMargin = want;
                    setLayoutParams(lp);
                }
            }
        }

        private void applyThemeColors() {
            final int fg = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, host.getResourceProvider());
            final int gr = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, host.getResourceProvider());
            title.setTextColor(fg);
            sub.setTextColor(gr);
            forward.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.FORWARD, 24, fg));
            glyphSet = false;
        }

        private void ensureGlass() {
            if (glass != null || glassFactory == null || getHeight() <= 0) return;
            try {
                glass = glassFactory.create(this,
                    org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl.mainTabs(host.getResourceProvider()));
                if (glass != null) {
                    glass.setRadius(getHeight() * 0.5f);
                    glass.setPadding(0);
                    setBackground(glass);
                    setClipToOutline(true);
                    setOutlineProvider(new ViewOutlineProvider() {
                        @Override
                        public void getOutline(View view, Outline outline) {
                            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getHeight() * 0.5f);
                        }
                    });
                    setElevation(0);
                }
            } catch (Throwable ignore) {
                glass = null;
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!observing) {
                observing = true;
                final NotificationCenter nc = NotificationCenter.getInstance(host.getCurrentAccount());
                nc.addObserver(this, NotificationCenter.messagePlayingDidStart);
                nc.addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
                nc.addObserver(this, NotificationCenter.messagePlayingDidReset);
                nc.addObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
            }
            post(this::ensureGlass);
            update();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (observing) {
                observing = false;
                final NotificationCenter nc = NotificationCenter.getInstance(host.getCurrentAccount());
                nc.removeObserver(this, NotificationCenter.messagePlayingDidStart);
                nc.removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
                nc.removeObserver(this, NotificationCenter.messagePlayingDidReset);
                nc.removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
            }
            removeCallbacks(smoothRunnable);
            smoothPosted = false;
            super.onDetachedFromWindow();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (glass != null) glass.setRadius(h * 0.5f);
            else post(this::ensureGlass);
        }

        @Override
        public void didReceivedNotification(int id, int account, Object... args) {
            if (id == NotificationCenter.messagePlayingProgressDidChanged) {
                updateProgress();
            } else {
                update();
            }
        }

        private boolean isOverControl(float x, float y) {
            return (x >= playPause.getLeft() - dp(4) && x <= playPause.getRight() + dp(4) && y >= playPause.getTop() && y <= playPause.getBottom())
                || (x >= forward.getLeft() - dp(4) && x <= forward.getRight() + dp(4) && y >= forward.getTop() && y <= forward.getBottom());
        }

        @Override
        public boolean onInterceptTouchEvent(android.view.MotionEvent ev) {
            final int act = ev.getActionMasked();
            if (act == android.view.MotionEvent.ACTION_DOWN) {
                swipeDownX = ev.getX();
                swipeDownY = ev.getY();
                swipeLastDx = 0f;
                swipeDownMs = android.os.SystemClock.uptimeMillis();
                swiping = false;
                return false;
            }
            if (act == android.view.MotionEvent.ACTION_MOVE && swipeDownX >= dp(18) && !isOverControl(swipeDownX, swipeDownY)) {
                final float dx = ev.getX() - swipeDownX;
                final float dy = ev.getY() - swipeDownY;
                final int slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.25f) {
                    swiping = true;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }
            }
            return super.onInterceptTouchEvent(ev);
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent ev) {
            final int act = ev.getActionMasked();
            if (act == android.view.MotionEvent.ACTION_DOWN) {
                swipeDownX = ev.getX();
                swipeDownY = ev.getY();
                swipeLastDx = 0f;
                swipeDownMs = android.os.SystemClock.uptimeMillis();
                swiping = false;
            } else if (act == android.view.MotionEvent.ACTION_MOVE && swipeDownX >= dp(18) && !isOverControl(swipeDownX, swipeDownY)) {
                final float dx = ev.getX() - swipeDownX;
                final float dy = ev.getY() - swipeDownY;
                final int slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if (!swiping && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.25f) {
                    swiping = true;
                    setPressed(false);
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (swiping) {
                    swipeLastDx = dx;
                    final float maxShift = dp(64);
                    final float tx = Math.max(-maxShift, Math.min(maxShift, dx * 0.55f));
                    setTranslationX(tx);
                    setAlpha(1f - Math.min(0.32f, Math.abs(tx) / dp(140)));
                    return true;
                }
            } else if ((act == android.view.MotionEvent.ACTION_UP || act == android.view.MotionEvent.ACTION_CANCEL) && swiping) {
                final float dx = swipeLastDx;
                final long dt = Math.max(1L, android.os.SystemClock.uptimeMillis() - swipeDownMs);
                final float vel = Math.abs(dx) * 1000f / dt;
                swiping = false;
                swipeLastDx = 0f;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                if (act == android.view.MotionEvent.ACTION_UP && (Math.abs(dx) >= dp(46) || (Math.abs(dx) >= dp(24) && vel >= dp(360)))) {
                    try { performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); } catch (Throwable ignore) {}
                    if (dx < 0) MediaController.getInstance().playNextMessage();
                    else MediaController.getInstance().playPreviousMessage();
                }
                animate().translationX(0f).alpha(1f).setDuration(220)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(1.2f)).start();
                return true;
            }
            return super.onTouchEvent(ev);
        }

        private void bindCover(MessageObject mo) {
            final TLRPC.Document doc = mo.getDocument();
            final String key = doc != null ? String.valueOf(doc.id) : String.valueOf(mo.getId());
            if (key.equals(boundCoverKey)) return;
            boundCoverKey = key;
            final String own = doc != null ? IosgramMusicEdits.cover(doc.id) : null;
            if (own != null) {
                cover.setImage(ImageLocation.getForPath(own), "42_42", null, null, null, 0, 1, mo);
                return;
            }
            final String attachPath = mo.messageOwner != null ? mo.messageOwner.attachPath : null;
            final org.telegram.ui.iosgram.music.IosgramMusicTrack ntr = org.telegram.ui.iosgram.music.IosgramMusicTrack.isMusicUri(attachPath)
                ? org.telegram.ui.iosgram.music.IosgramMusicProviders.findTrackByUri(attachPath) : null;
            final TLRPC.PhotoSize thumb = doc != null ? FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 360) : null;
            if (thumb instanceof TLRPC.TL_photoSize || thumb instanceof TLRPC.TL_photoSizeProgressive) {
                cover.setImage(ImageLocation.getForDocument(thumb, doc), "42_42", null, null, null, 0, 1, mo);
            } else if (ntr != null && !TextUtils.isEmpty(ntr.coverUrl)) {
                cover.setImage(ImageLocation.getForPath(ntr.coverUrl), "42_42", null, null, null, 0, 1, mo);
            } else {
                cover.getImageReceiver().clearImage();
                final boolean d = Theme.isCurrentThemeDark();
                cover.setBackground(Theme.createRoundRectDrawable(dp(12), d ? 0xFF3A3A3C : 0xFFE5E5EA));
            }
        }

        public void update() {
            final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
            final boolean show = mo != null && mo.isMusic();
            if (show) {
                title.setText(mo.getMusicTitle());
                sub.setText(mo.getMusicAuthor());
                bindCover(mo);
                final boolean paused = MediaController.getInstance().isMessagePaused();
                if (!glyphSet || paused != pausedShown) {
                    glyphSet = true;
                    pausedShown = paused;
                    final int fg = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, host.getResourceProvider());
                    playPause.setImageDrawable(new IosgramMusicGlyph(paused ? IosgramMusicGlyph.PLAY : IosgramMusicGlyph.PAUSE, 22, fg));
                }
                updateProgress();
            }
            final boolean first = !initializedVis;
            initializedVis = true;
            if (show != (getVisibility() == VISIBLE)) {
                animate().cancel();
                if (show) {
                    setVisibility(VISIBLE);
                    setTranslationX(0f);
                    if (first) {
                        setAlpha(1f); setScaleX(1f); setScaleY(1f); setTranslationY(0f);
                    } else {
                        setAlpha(0f); setScaleX(0.94f); setScaleY(0.94f); setTranslationY(dp(24));
                        animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(300)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(1.05f)).start();
                    }
                } else {
                    setVisibility(GONE);
                }
                if (onVisChanged != null) onVisChanged.run();
            }
        }

        public void updateProgress() {
            final MessageObject mo = MediaController.getInstance().getPlayingMessageObject();
            final float p = mo != null ? Math.max(0f, Math.min(1f, mo.audioProgress)) : 0f;
            if (Math.abs(p - progress) > 0.0005f) {
                progress = p;
                invalidate();
            }
            if (!smoothPosted && mo != null && !MediaController.getInstance().isMessagePaused()
                    && isAttachedToWindow() && getVisibility() == VISIBLE && getWindowVisibility() == VISIBLE) {
                smoothPosted = true;
                postOnAnimation(smoothRunnable);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float r = getHeight() * 0.5f;
            rect.set(0, 0, getWidth(), getHeight());
            clip.rewind();
            clip.addRoundRect(rect, r, r, android.graphics.Path.Direction.CW);
            final boolean d = Theme.isCurrentThemeDark();
            if (glass == null) {
                final int f = IosgramMaterial.fallbackTint(d);
                plate.setColor(f);
                canvas.drawPath(clip, plate);
                rim.setStyle(Paint.Style.STROKE);
                rim.setStrokeWidth(Math.max(1, dp(0.8f)));
                rim.setColor(org.telegram.ui.ios.IosGlass.legacyRim(f, d));
                canvas.drawPath(clip, rim);
            }
            final float h = dp(2f);
            final float left = r * 0.7f, right = getWidth() - r * 0.7f, y = getHeight() - dp(5);
            track.setColor(d ? 0x1FFFFFFF : 0x14000000);
            canvas.drawRoundRect(left, y - h, right, y, h * 0.5f, h * 0.5f, track);
            progressPaint.setColor(accent());
            canvas.drawRoundRect(left, y - h, left + (right - left) * progress, y, h * 0.5f, h * 0.5f, progressPaint);
        }
    }

    private class Adapter extends RecyclerListView.SelectionAdapter {
        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            final int t = holder.getItemViewType();
            return t == T_ROW || t == T_TILE || t == T_SONG || t == T_ARTIST || t == T_PLAYLIST || t == T_NEW_PLAYLIST || t == T_MORE || t == T_LOAD_MORE || t == T_SORT;
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        @Override
        public int getItemViewType(int position) {
            return items.get(position).type;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            final Context context = parent.getContext();
            View view;
            switch (viewType) {
                case T_ROW: view = new RowCell(context); break;
                case T_HEADER: view = new HeaderCell(context); break;
                case T_RECENT_HEADER: view = new RecentHeaderCell(context); break;
                case T_TILE: view = new TileCell(context); break;
                case T_SONG: view = new SongCell(context); break;
                case T_ARTIST: view = new ArtistCell(context); break;
                case T_PLAYLIST:
                case T_NEW_PLAYLIST: view = new PlaylistCell(context); break;
                case T_BUTTONS: view = new ButtonsCell(context); break;
                case T_HERO: view = new HeroCell(context); break;
                case T_SEARCH:
                    AndroidUtilities.removeFromParent(searchField);
                    view = searchField;
                    break;
                case T_EMPTY: view = new EmptyCell(context); break;
                case T_SCOPE_BAR: view = new ScopeBarCell(context); break;
                case T_STATE_CARD: view = new StateCardCell(context); break;
                case T_LOADING: view = new LoadingCell(context); break;
                case T_FOOTER: view = new FooterCell(context); break;
                case T_MORE:
                case T_LOAD_MORE:
                case T_SORT: view = new LinkCell(context); break;
                case T_GAP:
                    view = new View(context);
                    view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(20)));
                    return new RecyclerListView.Holder(view);
                default:
                    view = new View(context);
                    view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(96)));
                    return new RecyclerListView.Holder(view);
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            final Item it = items.get(position);
            final View v = holder.itemView;
            switch (it.type) {
                case T_ROW: ((RowCell) v).set(it); break;
                case T_HEADER: ((HeaderCell) v).text.setText(it.text); break;
                case T_RECENT_HEADER: ((RecentHeaderCell) v).set(it.number); break;
                case T_TILE: ((TileCell) v).set(it); break;
                case T_SONG: ((SongCell) v).set(it); break;
                case T_ARTIST: ((ArtistCell) v).set(it); break;
                case T_PLAYLIST: ((PlaylistCell) v).set(it); break;
                case T_NEW_PLAYLIST: ((PlaylistCell) v).setNew(it.key); break;
                case T_HERO: ((HeroCell) v).set(it); break;
                case T_EMPTY: ((EmptyCell) v).text.setText(it.text); break;
                case T_SCOPE_BAR: ((ScopeBarCell) v).bind(); break;
                case T_STATE_CARD: ((StateCardCell) v).bind(it); break;
                case T_LOADING: ((LoadingCell) v).label.setText(it.text); break;
                case T_FOOTER: ((FooterCell) v).text.setText(it.text); break;
                case T_MORE: ((LinkCell) v).set(t("Показать ещё", "Show More") + ", " + it.number, true); break;
                case T_LOAD_MORE: ((LinkCell) v).set(it.text, true); break;
                case T_SORT: ((LinkCell) v).set(t("Сортировка: ", "Sort: ") + sortName(sortMode()).toLowerCase(Locale.getDefault()) + " ▾", false); break;
            }
        }
    }
}
