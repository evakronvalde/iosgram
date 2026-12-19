package org.telegram.ui.iosgram.assistant;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.audioinfo.AudioInfo;
import org.telegram.ui.ios.IosFonts;
import org.telegram.ui.iosgram.IosgramConfig;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Local audio inspection, real MP3 ID3v2.3 tag and cover rewriting (compatible with Telegram's
 * {@link AudioInfo} and Android {@link MediaMetadataRetriever}), video-to-audio extraction, and
 * 9:16 story track-card rendering.
 */
public final class IosgramAssistantAudio {

    private IosgramAssistantAudio() {
    }

    public static final class TrackMeta {
        public String title = "";
        public String artist = "";
        public String album = "";
        public String lyrics = "";
        public String coverPath = "";
        public int durationSec;
        public String ext = "";
        public boolean embeddedUpdated;
    }

    public static TrackMeta readMeta(String path, String fallbackTitle, String fallbackArtist, int fallbackDuration) {
        final TrackMeta meta = new TrackMeta();
        meta.title = fallbackTitle == null ? "" : fallbackTitle.trim();
        meta.artist = fallbackArtist == null ? "" : fallbackArtist.trim();
        meta.durationSec = Math.max(0, fallbackDuration);
        if (TextUtils.isEmpty(path)) return meta;
        final File f = new File(path);
        meta.ext = IosgramAssistantMedia.extensionOf(f.getName());
        if (!f.exists() || f.length() <= 0) return meta;

        byte[] coverBytes = null;
        try {
            if ("mp3".equals(meta.ext) || "m4a".equals(meta.ext)) {
                final AudioInfo info = AudioInfo.getAudioInfo(f);
                if (info != null) {
                    if (meta.title.isEmpty() && !TextUtils.isEmpty(info.getTitle())) meta.title = info.getTitle().trim();
                    if (meta.artist.isEmpty() && !TextUtils.isEmpty(info.getArtist())) meta.artist = info.getArtist().trim();
                    if (!TextUtils.isEmpty(info.getAlbum())) meta.album = info.getAlbum().trim();
                    if (!TextUtils.isEmpty(info.getLyrics())) meta.lyrics = info.getLyrics();
                    if (meta.durationSec <= 0 && info.getDuration() > 0) meta.durationSec = (int) (info.getDuration() / 1000L);
                    final Bitmap cov = info.getCover();
                    if (cov != null) {
                        final File cf = new File(IosgramAssistantConfig.mediaDir(), "cov_in_" + System.currentTimeMillis() + ".jpg");
                        IosgramAssistantMedia.saveJpeg(cov, cf, 90);
                        cov.recycle();
                        meta.coverPath = cf.getAbsolutePath();
                    }
                }
            }
        } catch (Throwable ignore) {
        }

        final MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(path);
            if (meta.title.isEmpty()) {
                final String t = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
                if (!TextUtils.isEmpty(t)) meta.title = t.trim();
            }
            if (meta.artist.isEmpty()) {
                final String a = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
                if (!TextUtils.isEmpty(a)) meta.artist = a.trim();
            }
            if (meta.album.isEmpty()) {
                final String al = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM);
                if (!TextUtils.isEmpty(al)) meta.album = al.trim();
            }
            if (meta.durationSec <= 0) {
                final String d = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                if (!TextUtils.isEmpty(d)) meta.durationSec = (int) Math.round(Long.parseLong(d) / 1000.0);
            }
            if (meta.coverPath.isEmpty()) {
                coverBytes = mmr.getEmbeddedPicture();
            }
        } catch (Throwable ignore) {
        } finally {
            try { mmr.release(); } catch (Throwable ignore) {}
        }

        if (meta.coverPath.isEmpty() && (coverBytes == null || coverBytes.length == 0) && "mp3".equals(meta.ext)) {
            coverBytes = extractRawId3Cover(f);
        }

        if (meta.coverPath.isEmpty() && coverBytes != null && coverBytes.length > 0) {
            try {
                final String cExt = isPng(coverBytes) ? ".png" : ".jpg";
                final File cf = new File(IosgramAssistantConfig.mediaDir(), "cov_in_" + System.currentTimeMillis() + cExt);
                if (isJpeg(coverBytes) || isPng(coverBytes)) {
                    try (FileOutputStream fos = new FileOutputStream(cf)) {
                        fos.write(coverBytes);
                    }
                    meta.coverPath = cf.getAbsolutePath();
                } else {
                    final Bitmap bmp = BitmapFactory.decodeByteArray(coverBytes, 0, coverBytes.length);
                    if (bmp != null) {
                        IosgramAssistantMedia.saveJpeg(bmp, cf, 92);
                        bmp.recycle();
                        meta.coverPath = cf.getAbsolutePath();
                    }
                }
            } catch (Throwable ignore) {
            }
        }

        if (meta.title.isEmpty()) {
            String base = f.getName();
            final int dot = base.lastIndexOf('.');
            if (dot > 0) base = base.substring(0, dot);
            meta.title = base;
        }
        return meta;
    }

    /**
     * Produces a new copy of an audio file with updated metadata.
     * For MP3, writes a real ID3v2.3.0 header (UTF-16BE with BOM + APIC JPEG cover) so any player
     * or Telegram recipient sees the exact title, artist, album, and cover.
     * For M4A/FLAC/OGG, copies the file cleanly (metadata is still attached when sending via
     * Telegram's {@code TLRPC.TL_documentAttributeAudio} and {@code document.thumbs}, and locally
     * through {@code IosgramMusicEdits}).
     */
    public static final class RewriteResult {
        public final File file;
        public final boolean id3Embedded;
        public final String normalizedCoverPath;

        public RewriteResult(File file, boolean id3Embedded, String normalizedCoverPath) {
            this.file = file;
            this.id3Embedded = id3Embedded;
            this.normalizedCoverPath = normalizedCoverPath;
        }
    }

    public static RewriteResult rewriteTrack(String srcPath, String title, String artist, String album,
                                             int durationSec, String coverPath) {
        if (TextUtils.isEmpty(srcPath)) return null;
        final File src = new File(srcPath);
        if (!src.exists() || src.length() <= 0) return null;

        String ext = IosgramAssistantMedia.extensionOf(src.getName());
        if (ext.isEmpty()) ext = "mp3";

        byte[] coverBytes = null;
        String finalCoverPath = "";
        if (!TextUtils.isEmpty(coverPath) && new File(coverPath).exists()) {
            coverBytes = IosgramAssistantMedia.buildSquareCoverJpeg(coverPath, 600, 90);
            if (coverBytes != null && coverBytes.length > 0) {
                try {
                    final File cf = new File(IosgramAssistantConfig.mediaDir(), "cov_out_" + System.currentTimeMillis() + ".jpg");
                    try (FileOutputStream fos = new FileOutputStream(cf)) {
                        fos.write(coverBytes);
                    }
                    finalCoverPath = cf.getAbsolutePath();
                } catch (Throwable ignore) {
                    finalCoverPath = coverPath;
                }
            }
        }
        // Always preserve existing embedded artwork from the source audio if no new cover was supplied
        if (coverBytes == null || coverBytes.length == 0) {
            final byte[] existing = extractEmbeddedCoverBytes(src);
            if (existing != null && existing.length > 0) {
                coverBytes = existing;
                if ((!isJpeg(coverBytes) && !isPng(coverBytes)) || coverBytes.length > 2_500_000) {
                    try {
                        final Bitmap bmp = BitmapFactory.decodeByteArray(coverBytes, 0, coverBytes.length);
                        if (bmp != null) {
                            final ByteArrayOutputStream baos = new ByteArrayOutputStream();
                            bmp.compress(Bitmap.CompressFormat.JPEG, 90, baos);
                            bmp.recycle();
                            if (baos.size() > 0) coverBytes = baos.toByteArray();
                        }
                    } catch (Throwable ignore) {
                    }
                }
                if (coverBytes != null && coverBytes.length > 0) {
                    try {
                        final String cExt = isPng(coverBytes) ? ".png" : ".jpg";
                        final File cf = new File(IosgramAssistantConfig.mediaDir(), "cov_out_" + System.currentTimeMillis() + cExt);
                        try (FileOutputStream fos = new FileOutputStream(cf)) {
                            fos.write(coverBytes);
                        }
                        finalCoverPath = cf.getAbsolutePath();
                    } catch (Throwable ignore) {
                    }
                }
            }
        }

        final String niceBase = IosgramAssistantFonts.sanitizeFilename(
            (TextUtils.isEmpty(artist) ? "" : artist + " - ") + (TextUtils.isEmpty(title) ? "track" : title)
        );
        final File out = new File(IosgramAssistantConfig.mediaDir(), niceBase + "_" + (System.currentTimeMillis() % 100000L) + "." + ext);

        if ("mp3".equals(ext)) {
            try {
                writeMp3WithId3v23(src, out, title, artist, album, durationSec, coverBytes);
                return new RewriteResult(out, true, finalCoverPath);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }

        try {
            if (AndroidUtilities.copyFile(src, out)) {
                return new RewriteResult(out, false, finalCoverPath);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return null;
    }

    private static void writeMp3WithId3v23(File src, File dst, String title, String artist, String album,
                                           int durationSec, byte[] coverJpeg) throws IOException {
        final byte[] preservedFrames = extractPreservedId3v23Frames(src);
        final byte[] tagBytes = buildId3v23Tag(title, artist, album, durationSec, coverJpeg, preservedFrames);
        final long fileLen = src.length();
        long skipBytes = 0L;
        boolean hasId3v1Tail = false;

        try (FileInputStream fis = new FileInputStream(src)) {
            final byte[] hdr = new byte[10];
            if (readFully(fis, hdr) == 10 && hdr[0] == 'I' && hdr[1] == 'D' && hdr[2] == '3') {
                final int ver = hdr[3] & 0xFF;
                final int flags = hdr[5] & 0xFF;
                final int size = ((hdr[6] & 0x7F) << 21)
                    | ((hdr[7] & 0x7F) << 14)
                    | ((hdr[8] & 0x7F) << 7)
                    | (hdr[9] & 0x7F);
                final boolean hasFooter = ver >= 4 && (flags & 0x10) != 0;
                skipBytes = 10L + size + (hasFooter ? 10L : 0L);
                if (skipBytes >= fileLen) skipBytes = 0L;
            }
        }

        if (fileLen - skipBytes > 128L) {
            try (FileInputStream fis = new FileInputStream(src)) {
                long toSkip = fileLen - 128L;
                while (toSkip > 0) {
                    final long s = fis.skip(toSkip);
                    if (s <= 0) break;
                    toSkip -= s;
                }
                final byte[] tail = new byte[3];
                if (toSkip == 0 && readFully(fis, tail) == 3 && tail[0] == 'T' && tail[1] == 'A' && tail[2] == 'G') {
                    hasId3v1Tail = true;
                }
            } catch (Throwable ignore) {
            }
        }

        final long audioBytesToCopy = fileLen - skipBytes - (hasId3v1Tail ? 128L : 0L);

        try (BufferedInputStream in = new BufferedInputStream(new FileInputStream(src), 65536);
             BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(dst), 65536)) {
            out.write(tagBytes);
            long remSkip = skipBytes;
            while (remSkip > 0) {
                final long s = in.skip(remSkip);
                if (s <= 0) {
                    if (in.read() < 0) break;
                    remSkip--;
                } else {
                    remSkip -= s;
                }
            }
            final byte[] buf = new byte[65536];
            long remaining = Math.max(0L, audioBytesToCopy);
            while (remaining > 0) {
                final int toRead = (int) Math.min(buf.length, remaining);
                final int r = in.read(buf, 0, toRead);
                if (r <= 0) break;
                out.write(buf, 0, r);
                remaining -= r;
            }
            out.flush();
        }
    }

    private static int readFully(FileInputStream in, byte[] buf) throws IOException {
        int off = 0;
        while (off < buf.length) {
            final int r = in.read(buf, off, buf.length - off);
            if (r < 0) break;
            off += r;
        }
        return off;
    }

    private static byte[] extractPreservedId3v23Frames(File src) {
        try (FileInputStream fis = new FileInputStream(src)) {
            final byte[] hdr = new byte[10];
            if (readFully(fis, hdr) != 10 || hdr[0] != 'I' || hdr[1] != 'D' || hdr[2] != '3') return null;
            final int ver = hdr[3] & 0xFF;
            if (ver != 3 && ver != 4) return null;
            final int tagFlags = hdr[5] & 0xFF;
            if ((tagFlags & 0x80) != 0) return null; // skip tag-level unsync safely
            final int tagSize = readSyncsafe(hdr, 6);
            if (tagSize <= 0 || tagSize > 8 * 1024 * 1024) return null;
            final byte[] body = new byte[tagSize];
            if (readFully(fis, body) != tagSize) return null;
            int pos = 0;
            if ((tagFlags & 0x40) != 0 && body.length >= 4) {
                final int extSize = ver >= 4 ? readSyncsafe(body, 0) : readBe32(body, 0) + 4;
                if (extSize > 0 && extSize < body.length) pos = extSize;
            }
            final ByteArrayOutputStream kept = new ByteArrayOutputStream();
            while (pos + 10 <= body.length) {
                final byte b0 = body[pos];
                if (b0 == 0) break; // padding
                final String id = new String(body, pos, 4, StandardCharsets.ISO_8859_1);
                int fSize = ver >= 4 ? readSyncsafe(body, pos + 4) : readBe32(body, pos + 4);
                if (ver >= 4 && (fSize < 0 || pos + 10 + fSize > body.length)) {
                    final int alt = readBe32(body, pos + 4);
                    if (alt > 0 && pos + 10 + alt <= body.length) fSize = alt;
                }
                final int fFlags2 = body[pos + 9] & 0xFF;
                pos += 10;
                if (fSize <= 0 || pos + fSize > body.length) break;
                final boolean overwrite = "TIT2".equals(id) || "TPE1".equals(id) || "TALB".equals(id)
                    || "TLEN".equals(id) || "APIC".equals(id);
                if (!overwrite && id.matches("[A-Z0-9]{4}") && fSize <= 512 * 1024) {
                    // Only carry forward standard uncompressed/unencrypted frames valid as ID3v2.3.
                    final boolean v23Skip = (ver == 3 && (fFlags2 & 0xC0) != 0)
                        || (ver >= 4 && ((fFlags2 & 0x0E) != 0 || "TDRC".equals(id)));
                    if (!v23Skip) {
                        writeFrameHeader(kept, id, fSize);
                        kept.write(body, pos, fSize);
                    } else if (ver >= 4 && "TDRC".equals(id) && fSize >= 5) {
                        // Map ID3v2.4 TDRC year (e.g. "2024-05-01") into ID3v2.3 TYER.
                        final String raw = new String(body, pos + 1, fSize - 1, StandardCharsets.ISO_8859_1).trim();
                        if (raw.length() >= 4 && raw.substring(0, 4).matches("\\d{4}")) {
                            writeLatinTextFrame(kept, "TYER", raw.substring(0, 4));
                        }
                    }
                }
                pos += fSize;
            }
            return kept.size() > 0 ? kept.toByteArray() : null;
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static byte[] buildId3v23Tag(String title, String artist, String album,
                                         int durationSec, byte[] coverJpeg, byte[] preservedFrames) throws IOException {
        final ByteArrayOutputStream frames = new ByteArrayOutputStream();
        if (!TextUtils.isEmpty(title)) writeTextFrame(frames, "TIT2", title);
        if (!TextUtils.isEmpty(artist)) writeTextFrame(frames, "TPE1", artist);
        if (!TextUtils.isEmpty(album)) writeTextFrame(frames, "TALB", album);
        if (durationSec > 0) writeLatinTextFrame(frames, "TLEN", String.valueOf(durationSec * 1000L));
        if (preservedFrames != null && preservedFrames.length > 0) frames.write(preservedFrames);
        if (coverJpeg != null && coverJpeg.length > 0) writeApicFrame(frames, coverJpeg);

        final byte[] body = frames.toByteArray();
        final int bodyLen = body.length;
        final ByteArrayOutputStream tag = new ByteArrayOutputStream(10 + bodyLen);
        tag.write('I');
        tag.write('D');
        tag.write('3');
        tag.write(3); // ID3v2.3
        tag.write(0);
        tag.write(0); // flags
        // Syncsafe 28-bit integer size
        tag.write((bodyLen >> 21) & 0x7F);
        tag.write((bodyLen >> 14) & 0x7F);
        tag.write((bodyLen >> 7) & 0x7F);
        tag.write(bodyLen & 0x7F);
        tag.write(body);
        return tag.toByteArray();
    }

    private static void writeTextFrame(ByteArrayOutputStream out, String id, String text) throws IOException {
        // ID3v2.3 encoding=1: UTF-16 with BOM (FE FF) + big-endian bytes (supports Cyrillic & Unicode fonts)
        final byte[] utf16 = text.getBytes(StandardCharsets.UTF_16BE);
        final int size = 1 + 2 + utf16.length + 2;
        writeFrameHeader(out, id, size);
        out.write(1); // UTF-16 with BOM
        out.write(0xFE);
        out.write(0xFF);
        out.write(utf16);
        out.write(0);
        out.write(0);
    }

    private static void writeLatinTextFrame(ByteArrayOutputStream out, String id, String text) throws IOException {
        final byte[] bytes = text.getBytes(StandardCharsets.ISO_8859_1);
        writeFrameHeader(out, id, 1 + bytes.length + 1);
        out.write(0); // ISO-8859-1
        out.write(bytes);
        out.write(0);
    }

    private static boolean isJpeg(byte[] b) {
        return b != null && b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8;
    }

    private static boolean isPng(byte[] b) {
        return b != null && b.length > 4 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    /** Extracts embedded artwork bytes from an audio file without relying on a single parser. */
    public static byte[] extractEmbeddedCoverBytes(File src) {
        if (src == null || !src.isFile() || src.length() <= 0) return null;
        final String ext = IosgramAssistantMedia.extensionOf(src.getName());
        if ("mp3".equals(ext)) {
            final byte[] raw = extractRawId3Cover(src);
            if (raw != null && raw.length > 64) return raw;
        }
        final MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(src.getAbsolutePath());
            final byte[] pic = mmr.getEmbeddedPicture();
            if (pic != null && pic.length > 64) return pic;
        } catch (Throwable ignore) {
        } finally {
            try { mmr.release(); } catch (Throwable ignore) {}
        }
        try {
            final AudioInfo info = AudioInfo.getAudioInfo(src);
            if (info != null) {
                final Bitmap cov = info.getCover();
                if (cov != null) {
                    try {
                        final ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        cov.compress(Bitmap.CompressFormat.JPEG, 92, baos);
                        if (baos.size() > 64) return baos.toByteArray();
                    } finally {
                        cov.recycle();
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    /** Direct raw ID3v2.2 (PIC) / v2.3 (APIC) / v2.4 (APIC) artwork extractor. */
    private static byte[] extractRawId3Cover(File src) {
        try (FileInputStream fis = new FileInputStream(src)) {
            final byte[] hdr = new byte[10];
            if (readFully(fis, hdr) != 10 || hdr[0] != 'I' || hdr[1] != 'D' || hdr[2] != '3') return null;
            final int ver = hdr[3] & 0xFF;
            final int tagFlags = hdr[5] & 0xFF;
            final int tagSize = ((hdr[6] & 0x7F) << 21)
                | ((hdr[7] & 0x7F) << 14)
                | ((hdr[8] & 0x7F) << 7)
                | (hdr[9] & 0x7F);
            if (tagSize <= 0 || tagSize > 16 * 1024 * 1024) return null;
            byte[] body = new byte[tagSize];
            final int got = readFully(fis, body);
            if (got <= 10) return null;
            int len = got;
            final boolean tagUnsync = (tagFlags & 0x80) != 0 && ver <= 3;
            if (tagUnsync) {
                body = undoUnsync(body, 0, len);
                len = body.length;
            }
            int pos = 0;
            if (ver >= 3 && (tagFlags & 0x40) != 0 && pos + 4 <= len) {
                final int extSize = ver >= 4 ? readSyncsafe(body, pos) : readBe32(body, pos);
                pos += (ver >= 4 ? Math.max(6, extSize) : (4 + Math.max(0, extSize)));
            }
            byte[] fallbackPic = null;
            while (pos < len) {
                if (body[pos] == 0) break; // padding
                if (ver == 2) {
                    if (pos + 6 > len) break;
                    final String id = new String(body, pos, 3, StandardCharsets.ISO_8859_1);
                    final int fSize = ((body[pos + 3] & 0xFF) << 16) | ((body[pos + 4] & 0xFF) << 8) | (body[pos + 5] & 0xFF);
                    pos += 6;
                    if (fSize <= 0 || pos + fSize > len) break;
                    if ("PIC".equals(id) && fSize > 6) {
                        final int enc = body[pos] & 0xFF;
                        final int picType = body[pos + 4] & 0xFF;
                        int p = pos + 5;
                        p = skipId3String(body, p, pos + fSize, enc);
                        if (p < pos + fSize) {
                            final byte[] img = slice(body, p, pos + fSize);
                            if (picType == 3) return img;
                            if (fallbackPic == null) fallbackPic = img;
                        }
                    }
                    pos += fSize;
                } else {
                    if (pos + 10 > len) break;
                    final String id = new String(body, pos, 4, StandardCharsets.ISO_8859_1);
                    int fSize = ver >= 4 ? readSyncsafe(body, pos + 4) : readBe32(body, pos + 4);
                    // Some encoders erroneously write non-syncsafe sizes in ID3v2.4
                    if (ver >= 4 && (fSize < 0 || pos + 10 + fSize > len)) {
                        final int alt = readBe32(body, pos + 4);
                        if (alt > 0 && pos + 10 + alt <= len) fSize = alt;
                    }
                    final int fFlags2 = body[pos + 9] & 0xFF;
                    pos += 10;
                    if (fSize <= 0 || pos + fSize > len) break;
                    if ("APIC".equals(id) && fSize > 6) {
                        final boolean compressed = (ver == 3 && (fFlags2 & 0x80) != 0) || (ver >= 4 && (fFlags2 & 0x08) != 0);
                        final boolean encrypted = (ver == 3 && (fFlags2 & 0x40) != 0) || (ver >= 4 && (fFlags2 & 0x04) != 0);
                        if (!compressed && !encrypted) {
                            byte[] frame = slice(body, pos, pos + fSize);
                            int off = 0;
                            if (ver >= 4 && ((fFlags2 & 0x02) != 0 || (tagFlags & 0x80) != 0)) {
                                frame = undoUnsync(frame, 0, frame.length);
                            }
                            if (ver >= 4 && (fFlags2 & 0x01) != 0 && frame.length >= 4) {
                                off += 4; // data length indicator
                            }
                            if (off + 4 < frame.length) {
                                final int enc = frame[off++] & 0xFF;
                                int mimeEnd = off;
                                while (mimeEnd < frame.length && frame[mimeEnd] != 0) mimeEnd++;
                                final String mime = new String(frame, off, mimeEnd - off, StandardCharsets.ISO_8859_1).trim();
                                off = mimeEnd + 1;
                                if (!"-->".equals(mime) && off < frame.length) {
                                    final int picType = frame[off++] & 0xFF;
                                    off = skipId3String(frame, off, frame.length, enc);
                                    if (off < frame.length) {
                                        final byte[] img = slice(frame, off, frame.length);
                                        if (picType == 3) return img;
                                        if (fallbackPic == null) fallbackPic = img;
                                    }
                                }
                            }
                        }
                    }
                    pos += fSize;
                }
            }
            return fallbackPic;
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static int readBe32(byte[] b, int o) {
        return ((b[o] & 0xFF) << 24) | ((b[o + 1] & 0xFF) << 16) | ((b[o + 2] & 0xFF) << 8) | (b[o + 3] & 0xFF);
    }

    private static int readSyncsafe(byte[] b, int o) {
        return ((b[o] & 0x7F) << 21) | ((b[o + 1] & 0x7F) << 14) | ((b[o + 2] & 0x7F) << 7) | (b[o + 3] & 0x7F);
    }

    private static int skipId3String(byte[] b, int pos, int end, int enc) {
        if (enc == 1 || enc == 2) {
            while (pos + 1 < end) {
                if (b[pos] == 0 && b[pos + 1] == 0) return pos + 2;
                pos += 2;
            }
            return end;
        }
        while (pos < end) {
            if (b[pos] == 0) return pos + 1;
            pos++;
        }
        return end;
    }

    private static byte[] undoUnsync(byte[] b, int start, int len) {
        final ByteArrayOutputStream out = new ByteArrayOutputStream(len);
        final int end = start + len;
        for (int i = start; i < end; i++) {
            final int v = b[i] & 0xFF;
            out.write(v);
            if (v == 0xFF && i + 1 < end && b[i + 1] == 0x00) i++;
        }
        return out.toByteArray();
    }

    private static byte[] slice(byte[] b, int from, int to) {
        final int n = Math.max(0, to - from);
        final byte[] r = new byte[n];
        System.arraycopy(b, from, r, 0, n);
        return r;
    }

    private static void writeApicFrame(ByteArrayOutputStream out, byte[] img) throws IOException {
        final byte[] mime = (isPng(img) ? "image/png" : "image/jpeg").getBytes(StandardCharsets.ISO_8859_1);
        // encoding(1) + mime + NUL(1) + pictureType(1, 0x03=FrontCover) + empty desc NUL(1) + image bytes
        final int size = 1 + mime.length + 1 + 1 + 1 + img.length;
        writeFrameHeader(out, "APIC", size);
        out.write(0); // ISO-8859-1 for MIME & description
        out.write(mime);
        out.write(0);
        out.write(3); // Front cover
        out.write(0); // empty description
        out.write(img);
    }

    private static void writeFrameHeader(ByteArrayOutputStream out, String id, int size) throws IOException {
        out.write(id.getBytes(StandardCharsets.ISO_8859_1));
        // ID3v2.3 uses regular 32-bit big-endian frame sizes (not syncsafe)
        out.write((size >> 24) & 0xFF);
        out.write((size >> 16) & 0xFF);
        out.write((size >> 8) & 0xFF);
        out.write(size & 0xFF);
        out.write(0);
        out.write(0);
    }

    /** Extracts the primary audio track from a video file into an .m4a container without re-encoding. */
    public static File extractAudioFromVideo(String videoPath) {
        if (TextUtils.isEmpty(videoPath)) return null;
        final MediaExtractor extractor = new MediaExtractor();
        MediaMuxer muxer = null;
        File out = null;
        try {
            extractor.setDataSource(videoPath);
            int audioTrack = -1;
            MediaFormat audioFormat = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                final MediaFormat fmt = extractor.getTrackFormat(i);
                final String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    audioTrack = i;
                    audioFormat = fmt;
                    break;
                }
            }
            if (audioTrack < 0 || audioFormat == null) return null;
            extractor.selectTrack(audioTrack);
            out = new File(IosgramAssistantConfig.mediaDir(), "audio_" + System.currentTimeMillis() + ".m4a");
            muxer = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            final int dstTrack = muxer.addTrack(audioFormat);
            muxer.start();
            final ByteBuffer buf = ByteBuffer.allocate(256 * 1024);
            final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (true) {
                info.offset = 0;
                info.size = extractor.readSampleData(buf, 0);
                if (info.size < 0) break;
                info.presentationTimeUs = extractor.getSampleTime();
                final int sampleFlags = extractor.getSampleFlags();
                info.flags = (sampleFlags & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                muxer.writeSampleData(dstTrack, buf, info);
                extractor.advance();
            }
            muxer.stop();
            return out.exists() && out.length() > 0 ? out : null;
        } catch (Throwable e) {
            FileLog.e(e);
            if (out != null && out.exists()) out.delete();
            return null;
        } finally {
            try { if (muxer != null) muxer.release(); } catch (Throwable ignore) {}
            try { extractor.release(); } catch (Throwable ignore) {}
        }
    }

    /** Renders a sleek 1080x1920 9:16 music story card featuring the track artwork, title, and artist. */
    public static File renderStoryCard(String title, String artist, String coverPath, int durationSec) {
        final int w = IosgramAssistantMedia.STORY_W;
        final int h = IosgramAssistantMedia.STORY_H;
        Bitmap cover = null;
        Bitmap bg = null;
        try {
            if (!TextUtils.isEmpty(coverPath) && new File(coverPath).exists()) {
                cover = IosgramAssistantMedia.decodeScaled(coverPath, 1080);
            }
            final Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(out);
            if (cover != null) {
                bg = IosgramAssistantMedia.makeBlurBackdrop(cover, w, h, 36);
                c.drawBitmap(bg, 0, 0, null);
                IosgramAssistantMedia.drawLinearGradient(c, w, h, 0x55000000, 0xCC0A0A0E);
            } else {
                IosgramAssistantMedia.drawLinearGradient(c, w, h, 0xFF1D2238, 0xFF0A0A0E);
            }

            // Glass card backing
            final int cardPadX = 110;
            final int cardW = w - cardPadX * 2;
            final int artSize = cardW - 96;
            final int cardTop = 360;
            final int cardH = artSize + 390;
            final RectF cardRect = new RectF(cardPadX, cardTop, cardPadX + cardW, cardTop + cardH);
            final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            cardPaint.setColor(0x42FFFFFF);
            c.drawRoundRect(cardRect, 58f, 58f, cardPaint);
            final Paint cardDark = new Paint(Paint.ANTI_ALIAS_FLAG);
            cardDark.setColor(0x78141418);
            c.drawRoundRect(cardRect, 58f, 58f, cardDark);
            final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(2.5f);
            rim.setColor(0x38FFFFFF);
            c.drawRoundRect(cardRect, 58f, 58f, rim);

            // Artwork
            final float artLeft = cardPadX + 48f;
            final float artTop = cardTop + 48f;
            final RectF artRect = new RectF(artLeft, artTop, artLeft + artSize, artTop + artSize);
            c.save();
            final Path clip = new Path();
            clip.addRoundRect(artRect, 40f, 40f, Path.Direction.CW);
            c.clipPath(clip);
            if (cover != null) {
                final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                final float scale = Math.max(artSize / (float) cover.getWidth(), artSize / (float) cover.getHeight());
                final float sw = cover.getWidth() * scale;
                final float sh = cover.getHeight() * scale;
                c.drawBitmap(cover, null, new RectF(
                    artRect.centerX() - sw * 0.5f,
                    artRect.centerY() - sh * 0.5f,
                    artRect.centerX() + sw * 0.5f,
                    artRect.centerY() + sh * 0.5f
                ), bp);
            } else {
                final Paint np = new Paint(Paint.ANTI_ALIAS_FLAG);
                np.setColor(0xFF2C2C34);
                c.drawRect(artRect, np);
                final TextPaint note = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                note.setColor(0xCCFFFFFF);
                note.setTextSize(180f);
                note.setTextAlign(Paint.Align.CENTER);
                c.drawText("\u266B", artRect.centerX(), artRect.centerY() + 62f, note);
            }
            c.restore();

            // Title & artist
            final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            tp.setColor(Color.WHITE);
            tp.setTextSize(54f);
            tp.setTypeface(IosFonts.bold() != null ? IosFonts.bold() : Typeface.DEFAULT_BOLD);
            final String safeTitle = TextUtils.isEmpty(title) ? IosgramConfig.t("Без названия", "Untitled") : title;
            final StaticLayout titleLayout = StaticLayout.Builder.obtain(safeTitle, 0, safeTitle.length(), tp, artSize)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();
            final float textY = artRect.bottom + 42f;
            c.save();
            c.translate(artLeft, textY);
            titleLayout.draw(c);
            c.restore();

            final TextPaint ap = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            ap.setColor(0xCCEBEBF5);
            ap.setTextSize(40f);
            ap.setTypeface(IosFonts.regular() != null ? IosFonts.regular() : Typeface.DEFAULT);
            final String safeArtist = TextUtils.isEmpty(artist) ? IosgramConfig.APP_NAME : artist;
            final CharSequence ellArtist = TextUtils.ellipsize(safeArtist, ap, artSize, TextUtils.TruncateAt.END);
            c.drawText(ellArtist, 0, ellArtist.length(), artLeft, textY + titleLayout.getHeight() + 50f, ap);

            // Minimal progress bar
            final float barY = cardRect.bottom - 92f;
            final Paint trackBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            trackBg.setColor(0x40FFFFFF);
            c.drawRoundRect(new RectF(artLeft, barY, artLeft + artSize, barY + 10f), 5f, 5f, trackBg);
            final Paint trackFg = new Paint(Paint.ANTI_ALIAS_FLAG);
            trackFg.setColor(Color.WHITE);
            c.drawRoundRect(new RectF(artLeft, barY, artLeft + artSize * 0.36f, barY + 10f), 5f, 5f, trackFg);

            if (durationSec > 0) {
                final TextPaint dp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                dp.setColor(0x99EBEBF5);
                dp.setTextSize(28f);
                c.drawText(formatDuration((int) (durationSec * 0.36f)), artLeft, barY + 46f, dp);
                dp.setTextAlign(Paint.Align.RIGHT);
                c.drawText(formatDuration(durationSec), artLeft + artSize, barY + 46f, dp);
            }

            // Subtle watermark
            final TextPaint wm = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            wm.setColor(0x88FFFFFF);
            wm.setTextSize(32f);
            wm.setTypeface(IosFonts.medium() != null ? IosFonts.medium() : Typeface.DEFAULT);
            wm.setTextAlign(Paint.Align.CENTER);
            c.drawText(IosgramConfig.APP_NAME, w * 0.5f, h - 180f, wm);

            final File f = new File(IosgramAssistantConfig.mediaDir(), "card_" + System.currentTimeMillis() + ".jpg");
            IosgramAssistantMedia.saveJpeg(out, f, 95);
            out.recycle();
            return f;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            if (cover != null) cover.recycle();
            if (bg != null) bg.recycle();
        }
    }

    public static String formatDuration(int sec) {
        final int s = Math.max(0, sec);
        final int m = s / 60;
        final int r = s % 60;
        return String.format(Locale.US, "%d:%02d", m, r);
    }

    public static int parseTimeToSec(String raw) {
        if (TextUtils.isEmpty(raw)) return -1;
        final String s = raw.trim();
        final String[] parts = s.split(":");
        try {
            if (parts.length == 1) return Math.max(0, Integer.parseInt(parts[0].trim()));
            if (parts.length == 2) return Math.max(0, Integer.parseInt(parts[0].trim()) * 60 + Integer.parseInt(parts[1].trim()));
            if (parts.length == 3) {
                return Math.max(0, Integer.parseInt(parts[0].trim()) * 3600
                    + Integer.parseInt(parts[1].trim()) * 60 + Integer.parseInt(parts[2].trim()));
            }
        } catch (Throwable ignore) {
        }
        return -1;
    }

    /** Trims an audio file between {@code startSec} and {@code endSec} using lossless muxing when possible, or PCM->AAC fallback. */
    public static File trimAudio(String srcPath, int startSec, int endSec) {
        if (TextUtils.isEmpty(srcPath) || endSec <= startSec) return null;
        final File src = new File(srcPath);
        if (!src.exists()) return null;
        final String ext = IosgramAssistantMedia.extensionOf(srcPath);
        if ("m4a".equals(ext) || "mp4".equals(ext) || "aac".equals(ext)) {
            MediaExtractor ex = null;
            MediaMuxer mux = null;
            final File out = new File(IosgramAssistantConfig.mediaDir(), "trim_" + System.currentTimeMillis() + ".m4a");
            try {
                ex = new MediaExtractor();
                ex.setDataSource(srcPath);
                int trackIdx = -1;
                MediaFormat fmt = null;
                for (int i = 0; i < ex.getTrackCount(); i++) {
                    final MediaFormat f = ex.getTrackFormat(i);
                    final String mime = f.getString(MediaFormat.KEY_MIME);
                    if (mime != null && mime.startsWith("audio/mp4a")) {
                        trackIdx = i;
                        fmt = f;
                        break;
                    }
                }
                if (trackIdx >= 0 && fmt != null) {
                    ex.selectTrack(trackIdx);
                    final long startUs = startSec * 1_000_000L;
                    final long endUs = endSec * 1_000_000L;
                    ex.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                    mux = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                    final int dstTrack = mux.addTrack(fmt);
                    mux.start();
                    final ByteBuffer buf = ByteBuffer.allocate(256 * 1024);
                    final MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
                    long basePts = -1L;
                    while (true) {
                        bi.size = ex.readSampleData(buf, 0);
                        if (bi.size < 0) break;
                        final long pts = ex.getSampleTime();
                        if (pts > endUs) break;
                        if (basePts < 0L) basePts = pts;
                        bi.presentationTimeUs = Math.max(0L, pts - basePts);
                        bi.offset = 0;
                        bi.flags = (ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                        mux.writeSampleData(dstTrack, buf, bi);
                        ex.advance();
                    }
                    mux.stop();
                    if (out.exists() && out.length() > 512) return out;
                }
            } catch (Throwable e) {
                FileLog.e(e);
                if (out.exists()) out.delete();
            } finally {
                if (mux != null) try { mux.release(); } catch (Throwable ignore) {}
                if (ex != null) try { ex.release(); } catch (Throwable ignore) {}
            }
        }
        // Universal fallback (MP3, OGG, FLAC, WAV): decode segment and encode to AAC .m4a
        return transcodeAudio(srcPath, startSec * 1_000_000L, endSec * 1_000_000L, 1.0f, "trim");
    }

    /** Changes audio playback speed/pitch (e.g. 0.82f slowed, 1.25f nightcore) and writes .m4a. */
    public static File changeSpeedAudio(String srcPath, float speed) {
        if (TextUtils.isEmpty(srcPath)) return null;
        final float safeSpeed = Math.max(0.55f, Math.min(1.65f, speed));
        return transcodeAudio(srcPath, 0L, Long.MAX_VALUE, safeSpeed, safeSpeed < 1f ? "slowed" : "fast");
    }

    private static final ThreadLocal<Boolean> LAST_HIT_CAP = new ThreadLocal<>();

    /** Returns and clears whether the last {@link #transcodeAudio} call on this thread hit the 8-minute cap. */
    public static boolean consumeLastCapHit() {
        final Boolean b = LAST_HIT_CAP.get();
        LAST_HIT_CAP.remove();
        return Boolean.TRUE.equals(b);
    }

    private static File transcodeAudio(String srcPath, long startUs, long endUs, float speed, String tag) {
        LAST_HIT_CAP.set(Boolean.FALSE);
        final File out = new File(IosgramAssistantConfig.mediaDir(), tag + "_" + System.currentTimeMillis() + ".m4a");
        MediaExtractor ex = null;
        MediaCodec dec = null;
        MediaCodec enc = null;
        MediaMuxer mux = null;
        try {
            ex = new MediaExtractor();
            ex.setDataSource(srcPath);
            int trackIdx = -1;
            MediaFormat inFmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                final MediaFormat f = ex.getTrackFormat(i);
                final String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    trackIdx = i;
                    inFmt = f;
                    break;
                }
            }
            if (trackIdx < 0 || inFmt == null) return null;
            ex.selectTrack(trackIdx);
            if (startUs > 0L) ex.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC);

            final String inMime = inFmt.getString(MediaFormat.KEY_MIME);
            int sampleRate = inFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? inFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
            int channels = Math.max(1, Math.min(2, inFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? inFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2));
            int rawChannels = inFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? inFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : channels;

            dec = MediaCodec.createDecoderByType(inMime);
            dec.configure(inFmt, null, null, 0);
            dec.start();

            final MediaFormat encFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels);
            encFmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            encFmt.setInteger(MediaFormat.KEY_BIT_RATE, 192_000);
            encFmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65536);
            enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
            enc.configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            enc.start();

            mux = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int muxTrack = -1;
            boolean muxStarted = false;

            final MediaCodec.BufferInfo dInfo = new MediaCodec.BufferInfo();
            final MediaCodec.BufferInfo eInfo = new MediaCodec.BufferInfo();
            boolean inDone = false;
            boolean decDone = false;
            boolean encInputDone = false;
            boolean encDone = false;
            boolean hitDurationCap = false;
            double resamplePos = 0.0;
            long writtenFrames = 0L;
            final long maxTotalFrames = (long) sampleRate * 480L; // cap 8 minutes for safety
            final ByteArrayOutputStream pcmQueue = new ByteArrayOutputStream(32768);
            int bytesPerFrame = channels * 2;
            final long timeoutUs = 5000L;

            while (!encDone) {
                if (!inDone) {
                    final int inIdx = dec.dequeueInputBuffer(timeoutUs);
                    if (inIdx >= 0) {
                        final ByteBuffer ib = dec.getInputBuffer(inIdx);
                        if (ib != null) {
                            final int n = ex.readSampleData(ib, 0);
                            final long pts = ex.getSampleTime();
                            if (n < 0 || pts > endUs) {
                                dec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                inDone = true;
                            } else {
                                dec.queueInputBuffer(inIdx, 0, n, pts, 0);
                                ex.advance();
                            }
                        }
                    }
                }
                if (!decDone && pcmQueue.size() < 65536) {
                    final int outIdx = dec.dequeueOutputBuffer(dInfo, timeoutUs);
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        final MediaFormat outFmt = dec.getOutputFormat();
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            rawChannels = Math.max(1, outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
                            channels = Math.min(2, rawChannels);
                            bytesPerFrame = channels * 2;
                        }
                    } else if (outIdx >= 0) {
                        final ByteBuffer ob = dec.getOutputBuffer(outIdx);
                        if (ob != null && dInfo.size > 0 && dInfo.presentationTimeUs >= startUs - 50_000L) {
                            ob.position(dInfo.offset);
                            ob.limit(dInfo.offset + dInfo.size);
                            final int inBytesPerFrame = rawChannels * 2;
                            final int inFrames = dInfo.size / inBytesPerFrame;
                            if (inFrames > 0) {
                                final short[] rawSamples = new short[inFrames * rawChannels];
                                ob.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(rawSamples);
                                // Downmix multi-channel PCM (>2ch) cleanly to stereo when needed.
                                final short[] samples;
                                if (rawChannels == channels) {
                                    samples = rawSamples;
                                } else {
                                    samples = new short[inFrames * channels];
                                    for (int f = 0; f < inFrames; f++) {
                                        for (int ch = 0; ch < channels; ch++) {
                                            samples[f * channels + ch] = rawSamples[f * rawChannels + ch];
                                        }
                                    }
                                }
                                if (Math.abs(speed - 1.0f) < 0.005f) {
                                    final byte[] pcm = new byte[samples.length * 2];
                                    ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(samples);
                                    pcmQueue.write(pcm);
                                } else if (inFrames > 1) {
                                    final byte[] pair = new byte[bytesPerFrame];
                                    while (resamplePos < inFrames - 1) {
                                        final int i0 = (int) resamplePos;
                                        final float frac = (float) (resamplePos - i0);
                                        for (int ch = 0; ch < channels; ch++) {
                                            final short s0 = samples[i0 * channels + ch];
                                            final short s1 = samples[(i0 + 1) * channels + ch];
                                            final short val = (short) Math.max(-32768, Math.min(32767, Math.round(s0 + (s1 - s0) * frac)));
                                            pair[ch * 2] = (byte) (val & 0xFF);
                                            pair[ch * 2 + 1] = (byte) ((val >> 8) & 0xFF);
                                        }
                                        pcmQueue.write(pair);
                                        resamplePos += speed;
                                    }
                                    resamplePos -= (inFrames - 1);
                                }
                            }
                        }
                        dec.releaseOutputBuffer(outIdx, false);
                        if ((dInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            decDone = true;
                        }
                    }
                }
                if (!encInputDone && (pcmQueue.size() > 0 || decDone)) {
                    final int eInIdx = enc.dequeueInputBuffer(timeoutUs);
                    if (eInIdx >= 0) {
                        final ByteBuffer eb = enc.getInputBuffer(eInIdx);
                        if (eb != null) {
                            eb.clear();
                            if (pcmQueue.size() > 0 && writtenFrames < maxTotalFrames) {
                                final byte[] all = pcmQueue.toByteArray();
                                final int take = Math.min(all.length, eb.capacity() - (eb.capacity() % bytesPerFrame));
                                eb.put(all, 0, take);
                                pcmQueue.reset();
                                if (take < all.length) pcmQueue.write(all, take, all.length - take);
                                final long ptsUs = (writtenFrames * 1_000_000L) / sampleRate;
                                writtenFrames += take / bytesPerFrame;
                                enc.queueInputBuffer(eInIdx, 0, take, ptsUs, 0);
                            } else {
                                if (writtenFrames >= maxTotalFrames && pcmQueue.size() > 0) {
                                    hitDurationCap = true;
                                }
                                enc.queueInputBuffer(eInIdx, 0, 0, (writtenFrames * 1_000_000L) / sampleRate, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                pcmQueue.reset();
                                encInputDone = true;
                                decDone = true;
                            }
                        }
                    }
                }
                int eOutIdx = enc.dequeueOutputBuffer(eInfo, timeoutUs);
                while (eOutIdx >= 0 || eOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (eOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxStarted) {
                            muxTrack = mux.addTrack(enc.getOutputFormat());
                            mux.start();
                            muxStarted = true;
                        }
                    } else {
                        final ByteBuffer eob = enc.getOutputBuffer(eOutIdx);
                        if (eob != null && eInfo.size > 0 && muxStarted && (eInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            eob.position(eInfo.offset);
                            eob.limit(eInfo.offset + eInfo.size);
                            mux.writeSampleData(muxTrack, eob, eInfo);
                        }
                        enc.releaseOutputBuffer(eOutIdx, false);
                        if ((eInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            encDone = true;
                            break;
                        }
                    }
                    eOutIdx = enc.dequeueOutputBuffer(eInfo, 0);
                }
            }
            if (hitDurationCap) {
                LAST_HIT_CAP.set(Boolean.TRUE);
                FileLog.e("IosgramAssistantAudio: transcodeAudio hit 8-minute safety cap for " + tag);
            }
            if (muxStarted) mux.stop();
            return (out.exists() && out.length() > 512) ? out : null;
        } catch (Throwable e) {
            FileLog.e(e);
            if (out.exists()) out.delete();
            return null;
        } finally {
            if (dec != null) {
                try { dec.stop(); } catch (Throwable ignore) {}
                try { dec.release(); } catch (Throwable ignore) {}
            }
            if (enc != null) {
                try { enc.stop(); } catch (Throwable ignore) {}
                try { enc.release(); } catch (Throwable ignore) {}
            }
            if (mux != null) try { mux.release(); } catch (Throwable ignore) {}
            if (ex != null) try { ex.release(); } catch (Throwable ignore) {}
        }
    }
}
