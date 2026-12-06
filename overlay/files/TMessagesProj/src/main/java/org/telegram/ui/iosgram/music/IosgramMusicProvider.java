package org.telegram.ui.iosgram.music;

import java.io.IOException;
import java.util.ArrayList;

/**
 * Contract for a native direct-HTTP music source (zero Telegram bots).
 */
public interface IosgramMusicProvider {

    final class SearchPage {
        public final ArrayList<IosgramMusicTrack> tracks = new ArrayList<>();
        public final ArrayList<IosgramMusicAlbum> albums = new ArrayList<>();
    }

    /** Stable lowercase id: {@code "yandex"}, {@code "vk"}, {@code "soundcloud"}, {@code "ytmusic"}. */
    String id();

    /** Human-readable provider title. */
    String displayName();

    /** Whether this provider requires an OAuth / session token to return full-length streams. */
    boolean requiresToken();

    /** Hint describing how to supply an optional/required token or cookie. */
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
}
