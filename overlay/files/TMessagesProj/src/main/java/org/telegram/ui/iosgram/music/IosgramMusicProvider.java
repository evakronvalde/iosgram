package org.telegram.ui.iosgram.music;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;

/**
 * Unified extensible contract for a native direct-HTTP music source (zero Telegram bots).
 * Providers declare explicit {@link Capability} flags so UI controls never pretend unsupported
 * operations or search tabs exist.
 */
public interface IosgramMusicProvider {

    enum Capability {
        SEARCH_TRACKS,
        SEARCH_ALBUMS,
        SEARCH_PLAYLISTS,
        SEARCH_ARTISTS,
        ARTIST_PAGE,
        PAGINATION,
        RESOLVE_URL,
        NO_AUTH_REQUIRED,
        OPTIONAL_AUTH,
        REQUIRED_AUTH,
        USER_LIBRARY,
        HIGH_BITRATE,
        HLS_STREAMS,
        PREVIEW_FALLBACK
    }

    enum SearchCategory {
        ALL,
        TRACKS,
        ALBUMS,
        PLAYLISTS,
        ARTISTS
    }

    enum ErrorKind {
        NONE,
        NETWORK_RESET,
        TIMEOUT,
        OFFLINE,
        PROXY_BLOCKED,
        RATE_LIMIT,
        AUTH_REQUIRED,
        AUTH_EXPIRED,
        PROVIDER_ERROR,
        PARSE_ERROR,
        UNAVAILABLE
    }

    /** Typed provider error separating network/TLS/proxy/auth/rate-limit/provider failures cleanly. */
    class ProviderException extends IOException {
        public final ErrorKind kind;
        public final int httpCode;

        public ProviderException(ErrorKind kind, int httpCode, String message) {
            super(message);
            this.kind = kind != null ? kind : ErrorKind.PROVIDER_ERROR;
            this.httpCode = httpCode;
        }

        public ProviderException(ErrorKind kind, int httpCode, String message, Throwable cause) {
            super(message, cause);
            this.kind = kind != null ? kind : ErrorKind.PROVIDER_ERROR;
            this.httpCode = httpCode;
        }
    }

    /** Thrown when a provider rejects credentials, lacks a required token, or requires captcha. */
    final class AuthException extends ProviderException {
        public final int code;

        public AuthException(String message, int code) {
            super(code == 0 ? ErrorKind.AUTH_REQUIRED : ErrorKind.AUTH_EXPIRED, code, message);
            this.code = code;
        }

        public AuthException(ErrorKind kind, String message, int code) {
            super(kind, code, message);
            this.code = code;
        }
    }

    final class SearchPage {
        public String providerId;
        public SearchCategory category = SearchCategory.ALL;
        public final ArrayList<IosgramMusicTrack> tracks = new ArrayList<>();
        public final ArrayList<IosgramMusicAlbum> albums = new ArrayList<>();
        public final ArrayList<IosgramMusicAlbum> playlists = new ArrayList<>();
        public final ArrayList<IosgramMusicArtist> artists = new ArrayList<>();
        public String nextCursor;
        public boolean hasMore;

        public boolean isEmpty() {
            return tracks.isEmpty() && albums.isEmpty() && playlists.isEmpty() && artists.isEmpty();
        }
    }

    /** Stable lowercase id: {@code "ytmusic"}, {@code "youtube"}, {@code "soundcloud"}, {@code "yandex"}, {@code "vk"}, {@code "audius"}, {@code "bandcamp"}. */
    String id();

    /** Human-readable provider title. */
    String displayName();

    /** Whether this provider requires an OAuth / session token for direct catalog search. */
    boolean requiresToken();

    /** Whether this provider supports supplying any token/cookie/custom endpoint at all. */
    default boolean supportsAuth() {
        final EnumSet<Capability> caps = capabilities();
        return caps.contains(Capability.OPTIONAL_AUTH) || caps.contains(Capability.REQUIRED_AUTH);
    }

    /** Explicit capability flags declared by this provider. */
    default EnumSet<Capability> capabilities() {
        final EnumSet<Capability> caps = EnumSet.of(
            Capability.SEARCH_TRACKS,
            Capability.SEARCH_ALBUMS,
            Capability.RESOLVE_URL
        );
        caps.add(requiresToken() ? Capability.REQUIRED_AUTH : Capability.NO_AUTH_REQUIRED);
        return caps;
    }

    /** Returns whether {@code category} is genuinely supported by this provider. */
    default boolean supportsCategory(SearchCategory category) {
        if (category == null || category == SearchCategory.ALL) return true;
        final EnumSet<Capability> caps = capabilities();
        switch (category) {
            case TRACKS: return caps.contains(Capability.SEARCH_TRACKS);
            case ALBUMS: return caps.contains(Capability.SEARCH_ALBUMS);
            case PLAYLISTS: return caps.contains(Capability.SEARCH_PLAYLISTS);
            case ARTISTS: return caps.contains(Capability.SEARCH_ARTISTS);
            default: return false;
        }
    }

    /** Short localized capability summary (respects Telegram lowercase langpacks via LocaleController). */
    default String capabilitySummary(boolean russian, boolean hasToken) {
        final EnumSet<Capability> caps = capabilities();
        final StringBuilder sb = new StringBuilder();
        if (hasToken) {
            sb.append(LocaleController.getString(R.string.IosMusicCapTokenSet));
        } else if (caps.contains(Capability.REQUIRED_AUTH)) {
            sb.append(LocaleController.getString(R.string.IosMusicCapTokenRequired));
        } else if (YandexMusicProvider.ID.equals(id())) {
            sb.append(LocaleController.getString(R.string.IosMusicCapPreview));
        } else {
            sb.append(LocaleController.getString(R.string.IosMusicCapNoKey));
        }
        if (caps.contains(Capability.HIGH_BITRATE) && (hasToken || !caps.contains(Capability.OPTIONAL_AUTH))) {
            sb.append(" · HQ");
        }
        if (caps.contains(Capability.USER_LIBRARY) && hasToken) {
            sb.append(" · ").append(LocaleController.getString(R.string.IosMusicCapLibrary));
        }
        return sb.toString();
    }

    /** Hint describing how to supply an optional/required token or cookie (empty if unsupported). */
    String tokenHint(boolean russian);

    /** Returns true if this provider recognizes and can import {@code url} (track/album/playlist). */
    boolean canResolveUrl(String url);

    /** Searches tracks/albums for {@code query} (default ALL category, first page). */
    SearchPage search(String query, int limit, String token) throws IOException;

    /** Category-aware, cursor-paginated catalog search off the UI thread. */
    default SearchPage search(String query, SearchCategory category, int limit, String cursor, String token) throws IOException {
        if (cursor != null && !cursor.isEmpty()) {
            final SearchPage empty = new SearchPage();
            empty.providerId = id();
            empty.category = category != null ? category : SearchCategory.ALL;
            return empty;
        }
        final SearchPage p = search(query, limit, token);
        p.providerId = id();
        p.category = category != null ? category : SearchCategory.ALL;
        return p;
    }

    /** Resolves a direct share link (track, album, or playlist) into tracks/albums off the UI thread. */
    SearchPage resolveUrl(String url, String token) throws IOException;

    /** Fetches full tracklist (or next track page when {@code stub.nextCursor} is set) of an album/playlist. */
    IosgramMusicAlbum fetchAlbum(IosgramMusicAlbum stub, String token) throws IOException;

    /** Fetches top tracks and releases for an artist page (if {@link Capability#ARTIST_PAGE}). */
    default IosgramMusicArtist fetchArtist(IosgramMusicArtist stub, String token) throws IOException {
        return stub;
    }

    /** Resolves a fresh direct audio stream URL (progressive MP3/M4A/Opus or HLS .m3u8) for playback. */
    IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException;

    /** Optional: fetches the authenticated user's saved/liked tracks (only if {@link Capability#USER_LIBRARY}). */
    default SearchPage fetchUserLibrary(String token, int limit) throws IOException {
        return new SearchPage();
    }
}
