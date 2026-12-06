package org.telegram.ui.iosgram.music;

import java.util.ArrayList;

/**
 * Album or playlist descriptor returned by a native music provider (search or URL import).
 */
public final class IosgramMusicAlbum {
    public String providerId;
    public String albumId;
    public String title;
    public String artist;
    public String year;
    public String coverUrl;
    public String webUrl;
    public int trackCount;
    public final ArrayList<IosgramMusicTrack> tracks = new ArrayList<>();

    public IosgramMusicAlbum() {
    }

    public IosgramMusicAlbum(String providerId, String albumId, String title, String artist, String year, String coverUrl, String webUrl) {
        this.providerId = providerId;
        this.albumId = albumId;
        this.title = title;
        this.artist = artist;
        this.year = year;
        this.coverUrl = coverUrl;
        this.webUrl = webUrl;
    }

    public String providerBadge() {
        if ("yandex".equals(providerId)) return "Yandex Music";
        if ("vk".equals(providerId)) return "VK Music";
        if ("soundcloud".equals(providerId)) return "SoundCloud";
        if ("ytmusic".equals(providerId)) return "YouTube Music";
        return providerId != null ? providerId : "";
    }
}
