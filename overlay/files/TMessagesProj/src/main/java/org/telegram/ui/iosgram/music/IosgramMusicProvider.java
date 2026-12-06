package org.telegram.ui.iosgram.music;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;

/**
 * Unified extensible contract for a native direct-HTTP music source (zero Telegram bots).
 * Providers declare explicit {@link Capability} flags so UI controls never pretend unsupported
 * operations exist.
 */
public interface IosgramMusicProvider {

    enum Capability {
        SEARCH_TRACKS,
        SEARCH_ALBUMS,
        RESOLVE_URL,
        NO_AUTH_REQUIRED,
        OPTIONAL_AUTH,
        REQUIRED_AUTH,
        USER_LIBRARY,
        HIGH_BITRATE,
        HLS_STREAMS,
        PREVIEW_FALLBACK
    }

    /** Thrown when a provider rejects credentials, hits rate limit, or requires captcha. */
    final class AuthException extends IOException {
        public final int code;
        public AuthException(String message, int code) {
            super(message);
            this.code = code;
        }
    }

    final class SearchPage {
        public final ArrayList<IosgramMusicTrack> tracks = new ArrayList<>();
        public final ArrayList<IosgramMusicAlbum> albums = new ArrayList<>();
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

    /** Short localized capability summary for the Music Sources screen. */
    default String capabilitySummary(boolean russian, boolean hasToken) {
        final EnumSet<Capability> caps = capabilities();
        final StringBuilder sb = new StringBuilder();
        if (hasToken) {
            sb.append(russian ? "Ключ подключён" : "Token configured");
        } else if (caps.contains(Capability.REQUIRED_AUTH)) {
            sb.append(russian ? "Нужен токен" : "Token required");
        } else {
            sb.append(russian ? "Без ключа" : "No key needed");
        }
        if (caps.contains(Capability.HIGH_BITRATE) && (hasToken || !caps.contains(Capability.OPTIONAL_AUTH))) {
            sb.append(" · HQ");
        }
        if (caps.contains(Capability.USER_LIBRARY) && hasToken) {
            sb.append(russian ? " · Медиатека" : " · Library");
        }
        return sb.toString();
    }

    /** Hint describing how to supply an optional/required token or cookie (empty if unsupported). */
    String tokenHint(boolean russian);

    /** Returns true if this provider recognizes and can import {@code url} (track/album/playlist). */
    boolean canResolveUrl(String url);

    /** Searches tracks and albums for {@code query} off the UI thread. */
    SearchPage search(String query, int limit, String token) throws IOException;

    /** Resolves a direct share link (track, album, or playlist) into tracks/albums off the UI thread. */
    SearchPage resolveUrl(String url, String token) throws IOException;

    /** Fetches full tracklist of an album/playlist returned by search. */
    IosgramMusicAlbum fetchAlbum(IosgramMusicAlbum stub, String token) throws IOException;

    /** Resolves a fresh direct audio stream URL (progressive MP3/M4A/Opus or HLS .m3u8) for playback. */
    IosgramMusicStream resolveStream(IosgramMusicTrack track, String token) throws IOException;

    /** Optional: fetches the authenticated user's saved/liked tracks (only if {@link Capability#USER_LIBRARY}). */
    default SearchPage fetchUserLibrary(String token, int limit) throws IOException {
        return new SearchPage();
    }
}
