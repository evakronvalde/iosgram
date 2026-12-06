package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.EditTextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iosgram.music.IosgramMusicAlbum;
import org.telegram.ui.iosgram.music.IosgramMusicCatalogSheets;
import org.telegram.ui.iosgram.music.IosgramMusicProvider;
import org.telegram.ui.iosgram.music.IosgramMusicProviders;
import org.telegram.ui.iosgram.music.IosgramMusicTrack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure iOS 13.5 Inset Grouped screen for configuring the Native Multi-Source Music Engine
 * (YouTube Music, YouTube, SoundCloud, Yandex Music, VK Music, Audius, Bandcamp),
 * Android Keystore-encrypted tokens, personal library import (shown strictly for providers
 * supporting {@link IosgramMusicProvider.Capability#USER_LIBRARY}), direct link import,
 * async audio cache management, and MTProto proxy HTTP privacy. Zero Telegram bots.
 */
public class IosgramMusicSourcesActivity extends UniversalFragment {

    private static final int ID_LINK_INPUT = 1;
    private static final int ID_IMPORT_LINK = 2;
    private static final int ID_ALBUM_CATALOG = 3;
    private static final int ID_STRICT_PROXY_HTTP = 4;
    private static final int ID_TG_CHANNELS = 5;
    private static final int ID_CLEAR_CACHE = 6;
    private static final int ID_CROSS_FALLBACK = 7;
    private static final int ID_PROVIDER_TOGGLE_BASE = 100;
    private static final int ID_PROVIDER_TOKEN_BASE = 200;
    private static final int ID_PROVIDER_LIBRARY_BASE = 300;

    private final Runnable onChanged;
    private EditTextCell linkInputCell;
    private boolean importingLink;
    private boolean importingLibrary;
    private long cachedAudioBytes = -1L;
    private int bottomInsetPx;

    @Override
    public boolean onFragmentCreate() {
        Bulletin.addDelegate(this, new Bulletin.Delegate() {
            @Override
            public int getBottomOffset(int tag) {
                return bottomInsetPx + dp(8);
            }
        });
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        Bulletin.removeDelegate(this);
        super.onFragmentDestroy();
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        bottomInsetPx = bottom;
        super.onInsets(left, top, right, bottom);
    }

    public IosgramMusicSourcesActivity() {
        this(null);
    }

    public IosgramMusicSourcesActivity(Runnable onChanged) {
        this.onChanged = onChanged;
    }

    public static String title() {
        return t("Источники музыки", "Music Sources");
    }

    public static String summary() {
        int active = 0;
        for (IosgramMusicProvider p : IosgramMusicProviders.all()) {
            if (!IosgramMusicProviders.isProviderEnabled(p.id())) continue;
            if (!p.requiresToken() || IosgramMusicProviders.hasToken(p.id())) {
                active++;
            }
        }
        return active + " " + t("источн.", "sources");
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    protected CharSequence getTitle() {
        return title();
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
    public View createView(Context context) {
        setHasOwnBackground(true);
        linkInputCell = new EditTextCell(context,
            t("Ссылка YouTube, SoundCloud, Яндекс, ВК, Audius, Bandcamp", "YouTube, SoundCloud, Yandex, VK, Audius, or Bandcamp link"),
            false, false, -1, getResourceProvider());
        linkInputCell.editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        linkInputCell.editText.setImeOptions(EditorInfo.IME_ACTION_DONE);
        linkInputCell.editText.setTypeface(IosFonts.regular());
        linkInputCell.setDivider(true);
        linkInputCell.editText.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitLinkImport();
                return true;
            }
            return false;
        });

        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        refreshCacheSizeAsync();
        return fragmentView;
    }

    private void refreshCacheSizeAsync() {
        IosgramMusicProviders.getAudioCacheBytesAsync(bytes -> {
            cachedAudioBytes = bytes != null ? bytes : 0L;
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(false);
            }
        });
    }

    private static UItem icon(UItem item, int resId) {
        item.iconResId = resId;
        return item;
    }

    private void submitLinkImport() {
        if (importingLink || linkInputCell == null || linkInputCell.editText.getText() == null) return;
        final String raw = linkInputCell.editText.getText().toString().trim();
        if (raw.isEmpty()) return;
        if (!IosgramMusicProviders.looksLikeSupportedUrl(raw)) {
            BulletinFactory.of(this).createErrorBulletin(
                t("Вставьте прямую ссылку YouTube / YT Music, SoundCloud, Яндекс Музыки, ВК, Audius или Bandcamp",
                    "Paste a direct YouTube / YT Music, SoundCloud, Yandex Music, VK, Audius, or Bandcamp link")).show();
            return;
        }
        importingLink = true;
        AndroidUtilities.hideKeyboard(linkInputCell.editText);
        BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_download,
            t("Загружаем треки по ссылке…", "Importing tracks from link…")).show();
        IosgramMusicProviders.resolveUrlAsync(raw, res -> {
            importingLink = false;
            if (res == null || (res.tracks.isEmpty() && res.albums.isEmpty() && res.playlists.isEmpty())) {
                final String err = res != null && !TextUtils.isEmpty(res.errorSummary) ? (": " + res.errorSummary) : "";
                BulletinFactory.of(this).createErrorBulletin(
                    t("Не удалось импортировать ссылку", "Unable to import link") + err).show();
                return;
            }
            linkInputCell.editText.setText("");
            IosgramMusicProviders.saveTracksToLibrary(res.tracks);
            final IosgramMusicAlbum importedCol = !res.albums.isEmpty() ? res.albums.get(0)
                : (!res.playlists.isEmpty() ? res.playlists.get(0) : null);
            if (importedCol != null && res.tracks.size() > 1) {
                final IosgramMusicLibrary lib = IosgramMusicLibrary.get(currentAccount);
                final IosgramMusicLibrary.Playlist pl = lib.createPlaylist(!TextUtils.isEmpty(importedCol.title) ? importedCol.title : "Imported");
                final long uid = UserConfig.getInstance(currentAccount).getClientUserId();
                for (IosgramMusicTrack tr : res.tracks) {
                    lib.addToPlaylist(pl, new MessageObject(currentAccount, tr.buildSyntheticMessage(uid), false, false));
                }
            }
            if (onChanged != null) onChanged.run();
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
            BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                t("Добавлено треков: " + res.tracks.size(), "Imported " + res.tracks.size() + " tracks")).show();
        });
    }

    private void importPersonalLibrary(IosgramMusicProvider provider) {
        if (importingLibrary || provider == null) return;
        importingLibrary = true;
        BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_download,
            t("Импортируем треки из ", "Importing library from ") + provider.displayName() + "…").show();
        IosgramMusicProviders.fetchUserLibraryAsync(provider.id(), 100, res -> {
            importingLibrary = false;
            if (res == null || res.tracks.isEmpty()) {
                final String err = res != null && !TextUtils.isEmpty(res.errorSummary) ? (": " + res.errorSummary) : "";
                BulletinFactory.of(this).createErrorBulletin(
                    t("Не удалось загрузить медиатеку", "Failed to load library") + err).show();
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                return;
            }
            IosgramMusicProviders.saveTracksToLibrary(res.tracks);
            final IosgramMusicLibrary lib = IosgramMusicLibrary.get(currentAccount);
            final IosgramMusicLibrary.Playlist pl = lib.createPlaylist(provider.displayName() + " · " + t("Избранное", "Library"));
            final long uid = UserConfig.getInstance(currentAccount).getClientUserId();
            for (IosgramMusicTrack tr : res.tracks) {
                lib.addToPlaylist(pl, new MessageObject(currentAccount, tr.buildSyntheticMessage(uid), false, false));
            }
            if (onChanged != null) onChanged.run();
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
            BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check,
                t("Импортировано треков: " + res.tracks.size(), "Imported " + res.tracks.size() + " tracks")).show();
        });
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        final List<IosgramMusicProvider> providers = IosgramMusicProviders.all();
        final boolean ru = IosgramConfig.isRussian();

        items.add(UItem.asHeader(t("Прямые источники (без ботов)", "Direct Sources (Bot-Free)")));
        for (int i = 0; i < providers.size(); i++) {
            final IosgramMusicProvider p = providers.get(i);
            final boolean enabled = IosgramMusicProviders.isProviderEnabled(p.id());
            final boolean hasTok = IosgramMusicProviders.hasToken(p.id());
            final String authErr = IosgramMusicProviders.getLastAuthError(p.id());
            final String subtitle = !TextUtils.isEmpty(authErr)
                ? t("Ошибка токена", "Token error")
                : p.capabilitySummary(ru, hasTok);
            items.add(icon(UItem.asCheck(ID_PROVIDER_TOGGLE_BASE + i, p.displayName() + " · " + subtitle),
                R.drawable.ios_item_list_icons_play).setChecked(enabled));
        }
        items.add(UItem.asShadow(t(
            "Поиск, обложки и поток воспроизведения (включая HLS) идут напрямую по HTTPS в обход Telegram-ботов: YouTube Music, YouTube, SoundCloud, Яндекс Музыка, ВК Музыка, Audius и Bandcamp.",
            "Search, artwork, and playback (including HLS) run directly over HTTPS with zero Telegram bots: YouTube Music, YouTube, SoundCloud, Yandex Music, VK Music, Audius, and Bandcamp.")));

        // Hide auth rows for providers that do not support authorization at all (e.g., Audius, Bandcamp)
        items.add(UItem.asHeader(t("Токены и авторизация", "Tokens & Authorization")));
        for (int i = 0; i < providers.size(); i++) {
            final IosgramMusicProvider p = providers.get(i);
            if (!p.supportsAuth()) continue;
            final boolean hasTok = IosgramMusicProviders.hasToken(p.id());
            final String authErr = IosgramMusicProviders.getLastAuthError(p.id());
            final String state = !TextUtils.isEmpty(authErr)
                ? t("Обновить", "Renew")
                : (hasTok ? t("Зашифрован", "Encrypted")
                    : (p.requiresToken() ? t("Указать", "Set") : t("Необязательно", "Optional")));
            items.add(UItem.asButton(ID_PROVIDER_TOKEN_BASE + i, R.drawable.ios_item_list_icons_key,
                p.displayName(), state));
        }
        items.add(UItem.asShadow(t(
            "Все токены и cookies шифруются ключом AES-256-GCM в Android Keystore и никогда не сохраняются в открытом виде. Токен ВК передаётся только в теле HTTPS POST.",
            "All tokens and cookies are encrypted with AES-256-GCM inside Android Keystore and are never saved in plaintext. VK tokens are sent only in HTTPS POST bodies.")));

        // Only show "Import My Library" controls for providers that support USER_LIBRARY AND have a configured token
        boolean hasLibraryActions = false;
        for (int i = 0; i < providers.size(); i++) {
            final IosgramMusicProvider p = providers.get(i);
            if (p.capabilities().contains(IosgramMusicProvider.Capability.USER_LIBRARY)
                && IosgramMusicProviders.hasToken(p.id())) {
                if (!hasLibraryActions) {
                    items.add(UItem.asHeader(t("Личная медиатека", "Personal Library")));
                    hasLibraryActions = true;
                }
                items.add(UItem.asButton(ID_PROVIDER_LIBRARY_BASE + i, R.drawable.ios_item_list_icons_download,
                    t("Импортировать из ", "Import from ") + p.displayName(),
                    t("до 100", "up to 100")));
            }
        }
        if (hasLibraryActions) {
            items.add(UItem.asShadow(t(
                "Загружает ваши лайкнутые/сохранённые треки в «Мою музыку» и создаёт отдельный плейлист.",
                "Imports your liked/saved tracks into My Music and creates a dedicated playlist.")));
        }

        items.add(UItem.asHeader(t("Импорт по ссылке", "Import by Link")));
        if (linkInputCell != null) {
            items.add(UItem.asCustom(ID_LINK_INPUT, linkInputCell));
        }
        items.add(UItem.asButton(ID_IMPORT_LINK, R.drawable.ios_item_list_icons_add,
            t("Импортировать трек или плейлист", "Import Track or Playlist")).accent());
        items.add(UItem.asShadow(t(
            "Поддерживаются ссылки music.youtube.com, youtube.com / youtu.be / shorts, soundcloud.com, music.yandex.ru (вкл. lk.-плейлисты), vk.com/audio, audius.co и *.bandcamp.com.",
            "Supports music.youtube.com, youtube.com / youtu.be / shorts, soundcloud.com, music.yandex.ru (incl. lk. playlists), vk.com/audio, audius.co, and *.bandcamp.com.")));

        items.add(UItem.asHeader(t("Каталог, кэш и прокси", "Catalog, Cache & Proxy")));
        items.add(icon(UItem.asCheck(ID_ALBUM_CATALOG,
            t("Искать альбомы наряду с песнями", "Search Albums Alongside Songs")),
            R.drawable.ios_item_list_icons_folder)
            .setChecked(IosgramMusicBots.catalogAlbumSearchEnabled()));
        items.add(icon(UItem.asCheck(ID_TG_CHANNELS,
            t("Вкладка поиска по чатам Telegram", "Show Telegram Chats Search Tab")),
            R.drawable.ios_item_list_icons_messages)
            .setChecked(IosgramMusicProviders.telegramChannelSearchEnabled()));
        items.add(icon(UItem.asCheck(ID_CROSS_FALLBACK,
            LocaleController.getString(R.string.IosMusicCrossFallbackToggle)),
            R.drawable.ios_item_list_icons_data)
            .setChecked(IosgramMusicProviders.allowCrossProviderFallback()));
        items.add(icon(UItem.asCheck(ID_STRICT_PROXY_HTTP,
            t("Разрешить прямые запросы при MTProto-прокси", "Allow direct lookups with an MTProto proxy")),
            R.drawable.ios_item_list_icons_photo)
            .setChecked(!IosgramConfig.strictNoDirectHttpUnderMtproto()));

        final String cacheLabel = cachedAudioBytes < 0L
            ? "…"
            : String.format(Locale.US, "%.1f MB / 512 MB", cachedAudioBytes / (1024.0 * 1024.0));
        items.add(UItem.asButton(ID_CLEAR_CACHE, R.drawable.ios_item_list_icons_delete,
            t("Очистить аудиокэш потоков", "Clear Stream Audio Cache"), cacheLabel));
        items.add(UItem.asShadow(
            LocaleController.getString(R.string.IosMusicCrossFallbackNote) + "\n\n"
            + LocaleController.getString(R.string.IosMusicWsProxyNote) + "\n\n"
            + t(
                "Полные треки кэшируются локально (до 512 МБ LRU, после 4 сек. воспроизведения; 30-с превью не кэшируются).",
                "Full tracks are cached locally (up to 512 MB LRU, after 4 s of playback; 30 s previews are never cached).")));
    }

    private void showTokenDialog(IosgramMusicProvider provider) {
        IosgramMusicCatalogSheets.showTokenDialog(this, provider, () -> {
            if (onChanged != null) onChanged.run();
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
        });
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item == null) return;
        if (item.id == ID_IMPORT_LINK) {
            submitLinkImport();
            return;
        }
        if (item.id == ID_ALBUM_CATALOG) {
            final boolean next = !IosgramMusicBots.catalogAlbumSearchEnabled();
            IosgramMusicBots.setCatalogAlbumSearchEnabled(next);
            if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(next);
            if (onChanged != null) onChanged.run();
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
            return;
        }
        if (item.id == ID_TG_CHANNELS) {
            final boolean next = !IosgramMusicProviders.telegramChannelSearchEnabled();
            IosgramMusicProviders.setTelegramChannelSearchEnabled(next);
            if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(next);
            if (onChanged != null) onChanged.run();
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
            return;
        }
        if (item.id == ID_CROSS_FALLBACK) {
            final boolean next = !IosgramMusicProviders.allowCrossProviderFallback();
            IosgramMusicProviders.setAllowCrossProviderFallback(next);
            if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(next);
            if (onChanged != null) onChanged.run();
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
            return;
        }
        if (item.id == ID_STRICT_PROXY_HTTP) {
            final boolean strictNext = !IosgramConfig.strictNoDirectHttpUnderMtproto();
            IosgramConfig.setStrictNoDirectHttpUnderMtproto(strictNext);
            if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(!strictNext);
            if (onChanged != null) onChanged.run();
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
            return;
        }
        if (item.id == ID_CLEAR_CACHE) {
            cachedAudioBytes = 0L;
            if (listView != null && listView.adapter != null) listView.adapter.update(false);
            IosgramMusicProviders.clearAudioCacheAsync(() -> {
                refreshCacheSizeAsync();
                BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete,
                    t("Аудиокэш очищен", "Stream audio cache cleared")).show();
            });
            return;
        }
        final List<IosgramMusicProvider> providers = IosgramMusicProviders.all();
        if (item.id >= ID_PROVIDER_TOGGLE_BASE && item.id < ID_PROVIDER_TOGGLE_BASE + providers.size()) {
            final IosgramMusicProvider p = providers.get(item.id - ID_PROVIDER_TOGGLE_BASE);
            final boolean next = !IosgramMusicProviders.isProviderEnabled(p.id());
            IosgramMusicProviders.setProviderEnabled(p.id(), next);
            if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(next);
            if (onChanged != null) onChanged.run();
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
            return;
        }
        if (item.id >= ID_PROVIDER_TOKEN_BASE && item.id < ID_PROVIDER_TOKEN_BASE + providers.size()) {
            final IosgramMusicProvider p = providers.get(item.id - ID_PROVIDER_TOKEN_BASE);
            showTokenDialog(p);
            return;
        }
        if (item.id >= ID_PROVIDER_LIBRARY_BASE && item.id < ID_PROVIDER_LIBRARY_BASE + providers.size()) {
            final IosgramMusicProvider p = providers.get(item.id - ID_PROVIDER_LIBRARY_BASE);
            importPersonalLibrary(p);
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        final List<IosgramMusicProvider> providers = IosgramMusicProviders.all();
        if (item != null && item.id >= ID_PROVIDER_TOGGLE_BASE && item.id < ID_PROVIDER_TOGGLE_BASE + providers.size()) {
            final IosgramMusicProvider p = providers.get(item.id - ID_PROVIDER_TOGGLE_BASE);
            if (!p.supportsAuth()) return false;
            final ItemOptions opts = ItemOptions.makeOptions(this, view)
                .add(R.drawable.msg_settings, t("Настроить токен…", "Configure Token…"), () -> showTokenDialog(p));
            if (p.capabilities().contains(IosgramMusicProvider.Capability.USER_LIBRARY) && IosgramMusicProviders.hasToken(p.id())) {
                opts.add(R.drawable.msg_download, t("Импортировать медиатеку", "Import My Library"), () -> importPersonalLibrary(p));
            }
            opts.setGravity(Gravity.RIGHT).show();
            return true;
        }
        return false;
    }
}
