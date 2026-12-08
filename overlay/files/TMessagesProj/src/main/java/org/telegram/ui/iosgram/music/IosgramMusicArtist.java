package org.telegram.ui.iosgram.music;

import java.util.ArrayList;

/**
 * Typed artist descriptor returned by a native music provider (search or artist page browse).
 */
public final class IosgramMusicArtist {
    public String providerId;
    public String artistId;
    public String name;
    public String subtitle;
    public String description;
    public String avatarUrl;
    public String webUrl;
    public int followerCount;
    public int trackCount;
    public final ArrayList<IosgramMusicTrack> topTracks = new ArrayList<>();
    public final ArrayList<IosgramMusicAlbum> albums = new ArrayList<>();
    public final ArrayList<IosgramMusicAlbum> singles = new ArrayList<>();

    public IosgramMusicArtist() {
    }

    public IosgramMusicArtist(String providerId, String artistId, String name, String subtitle, String avatarUrl, String webUrl) {
        this.providerId = providerId;
        this.artistId = artistId;
        this.name = name;
        this.subtitle = subtitle;
        this.avatarUrl = avatarUrl;
        this.webUrl = webUrl;
    }

    public String providerBadge() {
        return IosgramMusicProviders.displayNameFor(providerId);
    }
}
