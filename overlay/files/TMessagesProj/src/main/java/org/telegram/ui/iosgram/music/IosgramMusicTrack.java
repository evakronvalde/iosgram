package org.telegram.ui.iosgram.music;

import android.text.TextUtils;

import org.json.JSONException;
import org.json.JSONObject;
import org.telegram.tgnet.TLRPC;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.telegram.tlgen.*;

/**
 * Canonical track descriptor for the native multi-source music engine (Yandex Music, VK Music,
 * SoundCloud, YouTube Music). Produces a deterministic negative {@code docId} in the reserved
 * {@code -2_000_000_000_000_000_000L} range and a synthetic {@code TLRPC.TL_message} with
 * {@code attachPath = "iosmusic://<providerId>/<trackId>"} so {@code MediaController},
 * {@code IosgramMusicLibrary}, {@code IosgramMusicLikes}, and {@code IosgramNowPlaying} treat
 * native streams identically to Telegram / SAF tracks.
 */
public final class IosgramMusicTrack {

    public static final String SCHEME = "iosmusic";
    private static final long DOC_ID_MASK = 0x1FFFFFFFFFFFFFFFL;
    private static final long DOC_ID_PREFIX = -0x2000000000000000L; // [-4.61e18 .. -2.30e18), disjoint from SAF & Telegram

    public String providerId;
    public String trackId;
    public String title;
    public String artist;
    public String album;
    public int durationSec;
    public int trackNum;
    public String coverUrl;
    public String webUrl;
    public String streamHintUrl;
    public String mimeType;
    public boolean isHls;
    public boolean isPreview;
    public int previewDurationSec;
    public String qualityLabel;
    public String resolvedFromProviderId;
    public int addedDateSec;
    public long docId;
    /** True when YT Music flagged this item as an OMV/UGC music video rather than an official ATV album audio track. */
    public transient boolean isMusicVideo;

    public IosgramMusicTrack() {
    }

    public IosgramMusicTrack(String providerId, String trackId, String title, String artist, String album,
                             int durationSec, String coverUrl, String webUrl) {
        this.providerId = providerId != null ? providerId.trim().toLowerCase(Locale.ROOT) : "";
        this.trackId = trackId != null ? trackId.trim() : "";
        this.title = title != null ? title.trim() : "";
        this.artist = artist != null ? artist.trim() : "";
        this.album = !TextUtils.isEmpty(album) ? album.trim() : null;
        this.durationSec = Math.max(0, durationSec);
        this.coverUrl = !TextUtils.isEmpty(coverUrl) ? coverUrl.trim() : null;
        this.webUrl = !TextUtils.isEmpty(webUrl) ? webUrl.trim() : null;
        this.addedDateSec = (int) (System.currentTimeMillis() / 1000L);
        this.docId = computeDocId(this.providerId, this.trackId);
    }

    public long ensureDocId() {
        if (docId == 0) {
            docId = computeDocId(providerId, trackId);
        }
        return docId;
    }

    public static long computeDocId(String providerId, String trackId) {
        final String key = (providerId == null ? "" : providerId.toLowerCase(Locale.ROOT)) + ":" + (trackId == null ? "" : trackId);
        long h = 0xcbf29ce484222325L;
        final byte[] bytes = key.getBytes(StandardCharsets.UTF_8);
        for (byte b : bytes) {
            h ^= (b & 0xffL);
            h *= 0x100000001b3L;
        }
        final long low = h & DOC_ID_MASK;
        return DOC_ID_PREFIX | (low == 0 ? 1L : low);
    }

    public static boolean isProviderDocId(long docId) {
        return docId < 0 && (docId & ~DOC_ID_MASK) == DOC_ID_PREFIX;
    }

    public static boolean isMusicUri(String uri) {
        return uri != null && uri.startsWith("iosmusic://");
    }

    public String buildUri() {
        return SCHEME + "://" + (providerId == null ? "unknown" : providerId) + "/" + encodeSegment(trackId);
    }

    public static String parseProviderId(String uri) {
        if (!isMusicUri(uri)) return null;
        final String rest = uri.substring((SCHEME + "://").length());
        final int slash = rest.indexOf('/');
        if (slash <= 0) return null;
        return rest.substring(0, slash).toLowerCase(Locale.ROOT);
    }

    public static String parseTrackId(String uri) {
        if (!isMusicUri(uri)) return null;
        final String rest = uri.substring((SCHEME + "://").length());
        final int slash = rest.indexOf('/');
        if (slash <= 0 || slash + 1 >= rest.length()) return null;
        String id = rest.substring(slash + 1);
        final int q = id.indexOf('?');
        if (q >= 0) id = id.substring(0, q);
        return decodeSegment(id);
    }

    private static String encodeSegment(String raw) {
        if (TextUtils.isEmpty(raw)) return "";
        try {
            return android.net.Uri.encode(raw);
        } catch (Throwable ignore) {
            return raw;
        }
    }

    private static String decodeSegment(String encoded) {
        if (TextUtils.isEmpty(encoded)) return "";
        try {
            return android.net.Uri.decode(encoded);
        } catch (Throwable ignore) {
            return encoded;
        }
    }

    public String providerBadge() {
        final String name = IosgramMusicProviders.displayNameFor(providerId);
        return isPreview ? (name + ", 30s") : name;
    }

    public TLRPC.TL_message buildSyntheticMessage(long clientUserId) {
        final long did = ensureDocId();
        final TLRPC.TL_message msg = new TLRPC.TL_message();
        int mid = -((int) (Math.abs(did) & 0x3FFFFFFFL));
        if (mid == 0) mid = -2;
        msg.id = mid;
        msg.dialog_id = clientUserId;
        final TLGen_Peer_peerUser peer = new TLGen_Peer_peerUser();
        peer.user_id = clientUserId;
        msg.peer_id = peer;
        msg.from_id = peer;
        msg.date = addedDateSec > 0 ? addedDateSec : (int) (System.currentTimeMillis() / 1000L);
        msg.out = true;
        msg.attachPath = buildUri();
        msg.message = webUrl != null ? webUrl : "";

        final TLRPC.TL_messageMediaDocument media = new TLRPC.TL_messageMediaDocument();
        final TLRPC.TL_document doc = new TLRPC.TL_document();
        doc.id = did;
        doc.date = msg.date;
        doc.size = Math.max(1024L * 256L, Math.max(1, durationSec) * 24_000L);
        doc.mime_type = !TextUtils.isEmpty(mimeType) ? mimeType : (isHls ? "application/x-mpegURL" : "audio/mpeg");
        doc.file_reference = new byte[0];

        final TLRPC.TL_documentAttributeAudio audioAttr = new TLRPC.TL_documentAttributeAudio();
        audioAttr.duration = Math.max(1, durationSec);
        audioAttr.title = !TextUtils.isEmpty(title) ? title : "Track";
        audioAttr.performer = !TextUtils.isEmpty(artist) ? artist : providerBadge();
        audioAttr.flags |= 3;
        doc.attributes.add(audioAttr);

        final TLRPC.TL_documentAttributeFilename fileAttr = new TLRPC.TL_documentAttributeFilename();
        final String safeName = (!TextUtils.isEmpty(title) ? title : "track").replaceAll("[\\\\/:*?\"<>|]+", "_");
        fileAttr.file_name = safeName + (isHls ? ".m3u8" : ".mp3");
        doc.attributes.add(fileAttr);

        media.document = doc;
        media.flags |= 1;
        msg.media = media;
        return msg;
    }

    public JSONObject toJson() throws JSONException {
        final JSONObject o = new JSONObject();
        o.put("p", providerId == null ? "" : providerId);
        o.put("id", trackId == null ? "" : trackId);
        o.put("t", title == null ? "" : title);
        o.put("ar", artist == null ? "" : artist);
        if (!TextUtils.isEmpty(album)) o.put("al", album);
        o.put("d", durationSec);
        if (trackNum > 0) o.put("tn", trackNum);
        if (!TextUtils.isEmpty(coverUrl)) o.put("c", coverUrl);
        if (!TextUtils.isEmpty(webUrl)) o.put("w", webUrl);
        if (!TextUtils.isEmpty(streamHintUrl)) o.put("sh", streamHintUrl);
        if (!TextUtils.isEmpty(mimeType)) o.put("m", mimeType);
        if (isHls) o.put("hls", true);
        if (isPreview) o.put("pv", true);
        if (previewDurationSec > 0) o.put("pvd", previewDurationSec);
        if (!TextUtils.isEmpty(qualityLabel)) o.put("ql", qualityLabel);
        o.put("dt", addedDateSec > 0 ? addedDateSec : (int) (System.currentTimeMillis() / 1000L));
        o.put("doc", ensureDocId());
        return o;
    }

    public static IosgramMusicTrack fromJson(JSONObject o) {
        if (o == null) return null;
        final String p = o.optString("p", "").trim();
        final String id = o.optString("id", "").trim();
        if (p.isEmpty() || id.isEmpty()) return null;
        final IosgramMusicTrack t = new IosgramMusicTrack();
        t.providerId = p.toLowerCase(Locale.ROOT);
        t.trackId = id;
        t.title = o.optString("t", "");
        t.artist = o.optString("ar", "");
        final String al = o.optString("al", "");
        t.album = al.isEmpty() ? null : al;
        t.durationSec = Math.max(0, o.optInt("d", 0));
        t.trackNum = Math.max(0, o.optInt("tn", 0));
        final String c = o.optString("c", "");
        t.coverUrl = c.isEmpty() ? null : c;
        final String w = o.optString("w", "");
        t.webUrl = w.isEmpty() ? null : w;
        final String sh = o.optString("sh", "");
        t.streamHintUrl = sh.isEmpty() ? null : sh;
        final String m = o.optString("m", "");
        t.mimeType = m.isEmpty() ? null : m;
        t.isHls = o.optBoolean("hls", false);
        t.isPreview = o.optBoolean("pv", false);
        t.previewDurationSec = Math.max(0, o.optInt("pvd", 0));
        final String ql = o.optString("ql", "");
        t.qualityLabel = ql.isEmpty() ? null : ql;
        t.addedDateSec = o.optInt("dt", (int) (System.currentTimeMillis() / 1000L));
        t.docId = o.optLong("doc", computeDocId(t.providerId, t.trackId));
        return t;
    }
}
