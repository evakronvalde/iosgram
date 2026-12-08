package org.telegram.ui.iosgram.music;

import java.util.ArrayList;

/**
 * Typed album or playlist descriptor returned by a native music provider (search or URL import).
 */
public final class IosgramMusicAlbum {

    public enum Kind {
        ALBUM,
        PLAYLIST
    }

    public String providerId;
    public String albumId;
    public Kind kind = Kind.ALBUM;
    public String title;
    public String artist;
    public String artistId;
    public String year;
    public String subtitle;
    public String description;
    public String coverUrl;
    public String webUrl;
    public boolean isExplicit;
    public int trackCount;
    public String nextCursor;
    public boolean hasMoreTracks;
    public final ArrayList<IosgramMusicTrack> tracks = new ArrayList<>();

    public IosgramMusicAlbum() {
    }

    public IosgramMusicAlbum(String providerId, String albumId, String title, String artist, String year, String coverUrl, String webUrl) {
        this(providerId, albumId, Kind.ALBUM, title, artist, year, coverUrl, webUrl);
    }

    public IosgramMusicAlbum(String providerId, String albumId, Kind kind, String title, String artist, String year, String coverUrl, String webUrl) {
        this.providerId = providerId;
        this.albumId = albumId;
        this.kind = kind != null ? kind : Kind.ALBUM;
        this.title = title;
        this.artist = artist;
        this.year = year;
        this.coverUrl = coverUrl;
        this.webUrl = webUrl;
    }

    public boolean isPlaylist() {
        return kind == Kind.PLAYLIST;
    }

    public String providerBadge() {
        return IosgramMusicProviders.displayNameFor(providerId);
    }
}
