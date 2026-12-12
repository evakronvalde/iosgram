package org.telegram.ui.iosgram;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;
import android.webkit.MimeTypeMap;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicIntegerArray;

/** Full-song SAF/library copy, persisted trim/offset/mute and non-telemetry WRAPPED_PREVIEW playback. */
public final class IosgramWrappedReelAudio {
    public static final String PREVIEW_ORIGIN = "WRAPPED_PREVIEW";
    private static final long MAX_AUDIO_BYTES = 96L * 1024 * 1024;
    private static final long MIN_FULL_TRACK_MS = 24_000L;
    private static final String PREF = "wrapped_reel_audio_";
    private static MediaPlayer previewPlayer;
    private static AudioFocusRequest focusRequest;
    private static AudioManager.OnAudioFocusChangeListener focusListener;
    private static ValueAnimator previewFade;
    private static final AtomicIntegerArray GENERATIONS = new AtomicIntegerArray(org.telegram.messenger.UserConfig.MAX_ACCOUNT_COUNT);

    private IosgramWrappedReelAudio() {}

    public static final class Soundtrack {
        public String localPath = "";
        public String sourceUri = "";
        public String title = "";
        public String artist = "";
        public long durationMs;
        public long offsetMs;
        public boolean muted;
        public String origin = "local";

        public boolean usable() { return !muted && !TextUtils.isEmpty(localPath) && new File(localPath).isFile() && durationMs >= MIN_FULL_TRACK_MS; }
        public String displayName() { return TextUtils.isEmpty(artist) ? title : artist + " — " + title; }
    }

    public static Intent pickerIntent() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/mpeg", "audio/mp4", "audio/aac", "audio/ogg", "audio/flac", "audio/wav", "audio/x-wav"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        return intent;
    }

    public static Soundtrack current(int account) {
        SharedPreferences p = IosgramConfig.prefs();
        String prefix = PREF + account + "_";
        Soundtrack s = new Soundtrack();
        s.localPath = p.getString(prefix + "path", ""); s.sourceUri = p.getString(prefix + "uri", "");
        s.title = p.getString(prefix + "title", ""); s.artist = p.getString(prefix + "artist", "");
        s.durationMs = p.getLong(prefix + "duration", 0); s.offsetMs = p.getLong(prefix + "offset", 0);
        s.muted = p.getBoolean(prefix + "muted", false); s.origin = p.getString(prefix + "origin", "local");
        return TextUtils.isEmpty(s.localPath) && TextUtils.isEmpty(s.sourceUri) ? null : s;
    }

    public static Soundtrack importSafBlocking(final int account, Intent resultData) throws Exception {
        if (account < 0 || account >= GENERATIONS.length() || resultData == null || resultData.getData() == null) throw new IllegalArgumentException("audio_missing");
        final int generation = GENERATIONS.get(account), storeGeneration = IosgramWrappedStore.accountGeneration(account);
        Uri uri = resultData.getData();
        Context context = ApplicationLoader.applicationContext;
        boolean permissionTaken = false, published = false;
        try {
            try {
                context.getContentResolver().takePersistableUriPermission(uri,
                    resultData.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
                permissionTaken = true;
            } catch (Throwable ignore) {}
            String mime = context.getContentResolver().getType(uri);
            if (mime != null && !mime.startsWith("audio/") && !"application/ogg".equals(mime)) throw new IllegalArgumentException("audio_type");
            File target = new File(cacheDir(account), "soundtrack_" + IosgramWrappedSanitizer.sha256(uri.toString()).substring(0, 20) + extension(mime));
            File temp = new File(target.getParentFile(), target.getName() + "." + System.nanoTime() + ".tmp");
            try {
                try (InputStream in = context.getContentResolver().openInputStream(uri); FileOutputStream out = new FileOutputStream(temp)) {
                    if (in == null) throw new IllegalArgumentException("audio_unavailable");
                    copyBounded(in, out); out.getFD().sync();
                }
                Metadata meta = probe(temp.getAbsolutePath(), context, null);
                Soundtrack soundtrack = new Soundtrack();
                soundtrack.localPath = target.getAbsolutePath(); soundtrack.sourceUri = uri.toString(); soundtrack.title = meta.title;
                soundtrack.artist = meta.artist; soundtrack.durationMs = meta.durationMs; soundtrack.offsetMs = 0; soundtrack.origin = "saf";
                synchronized (IosgramWrappedStore.accountLifecycleLock(account)) {
                    requireCurrent(account, generation, storeGeneration);
                    if (target.exists() && !target.delete()) throw new IllegalArgumentException("audio_cache_replace");
                    if (!temp.renameTo(target)) throw new IllegalArgumentException("audio_cache");
                    if (!save(account, soundtrack)) { target.delete(); throw new IllegalArgumentException("audio_save"); }
                    trimAudioCache(account, target); published = true; return soundtrack;
                }
            } finally { if (temp.exists()) temp.delete(); }
        } finally {
            if (permissionTaken && !published) releaseUri(uri);
        }
    }

    /** Only full SAF or cached Telegram documents qualify; native-provider streaming previews never do. */
    public static Soundtrack importLibraryTrackBlocking(int account, IosgramMusicLibrary.Track track) throws Exception {
        if (track == null || track.isPreview || track.nativeProvider || track.duration < MIN_FULL_TRACK_MS / 1000.0) {
            throw new IllegalArgumentException("preview_not_allowed");
        }
        if (track.dialogId != 0 && (MessagesController.getInstance(account).isPeerNoForwards(track.dialogId)
            || IosgramHiddenChats.isHidden(account, track.dialogId))) throw new IllegalArgumentException("protected_track");
        if (track.safLocal) {
            for (IosgramSafMusic.SafEntry entry : IosgramSafMusic.entries()) {
                if (entry.docId == track.docId && !TextUtils.isEmpty(entry.uri)) {
                    Intent data = new Intent(); data.setData(Uri.parse(entry.uri)); data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    return importSafBlocking(account, data);
                }
            }
            if (track.messageOwner != null && !TextUtils.isEmpty(track.messageOwner.attachPath)
                && track.messageOwner.attachPath.startsWith("content://")) {
                Intent data = new Intent(); data.setData(Uri.parse(track.messageOwner.attachPath)); data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                return importSafBlocking(account, data);
            }
            throw new IllegalArgumentException("audio_unavailable");
        }
        TLRPC.Message message = track.messageOwner;
        if (message == null || message.noforwards) throw new IllegalArgumentException("audio_unavailable");
        File source = !TextUtils.isEmpty(message.attachPath) && new File(message.attachPath).isFile()
            ? new File(message.attachPath) : FileLoader.getInstance(account).getPathToMessage(message);
        if (source == null || !source.isFile() || source.length() > MAX_AUDIO_BYTES) throw new IllegalArgumentException("download_full_track_first");
        final int generation = GENERATIONS.get(account), storeGeneration = IosgramWrappedStore.accountGeneration(account);
        File target = new File(cacheDir(account), "soundtrack_tg_" + Math.abs(track.docId) + extensionFromName(source.getName()));
        File temp = new File(target.getParentFile(), target.getName() + "." + System.nanoTime() + ".tmp");
        try {
            try (InputStream in = new FileInputStream(source); FileOutputStream out = new FileOutputStream(temp)) {
                copyBounded(in, out); out.getFD().sync();
            }
            Metadata meta = probe(temp.getAbsolutePath(), ApplicationLoader.applicationContext, null);
            Soundtrack soundtrack = new Soundtrack();
            soundtrack.localPath = target.getAbsolutePath(); soundtrack.title = TextUtils.isEmpty(meta.title) ? safe(track.title, "Track") : meta.title;
            soundtrack.artist = TextUtils.isEmpty(meta.artist) ? safe(track.artist, "") : meta.artist;
            soundtrack.durationMs = meta.durationMs; soundtrack.origin = "telegram_cache";
            synchronized (IosgramWrappedStore.accountLifecycleLock(account)) {
                requireCurrent(account, generation, storeGeneration);
                if (!temp.renameTo(target)) throw new IllegalArgumentException("audio_cache");
                if (!save(account, soundtrack)) { target.delete(); throw new IllegalArgumentException("audio_save"); }
                trimAudioCache(account, target); return soundtrack;
            }
        } finally { if (temp.exists()) temp.delete(); }
    }

    /** Finds the qualified #1 track only when an actual full local/cached song exists. */
    public static IosgramMusicLibrary.Track favoriteSuggestion(int account, List<IosgramWrappedDeck.Item> rankedTracks) {
        if (rankedTracks == null || rankedTracks.isEmpty()) return null;
        String wanted = rankedTracks.get(0).id;
        for (IosgramMusicLibrary.Track track : IosgramMusicLibrary.get(account).songs()) {
            if (track == null || track.isPreview || track.nativeProvider || track.duration < MIN_FULL_TRACK_MS / 1000.0) continue;
            String key = IosgramWrappedMusic.canonicalTrackKey(track.docId, track.title, track.artist);
            if (wanted.equals(key) && IosgramMusicLibrary.get(account).isDownloaded(track)) return track;
        }
        return null;
    }

    public static void setMuted(int account, boolean muted) {
        IosgramConfig.prefs().edit().putBoolean(PREF + account + "_muted", muted).apply();
        if (muted) stopPreview();
    }

    public static void setOffsetMs(int account, long offsetMs) {
        Soundtrack s = current(account);
        long max = s != null ? Math.max(0, s.durationMs - MIN_FULL_TRACK_MS) : 0;
        IosgramConfig.prefs().edit().putLong(PREF + account + "_offset", Math.max(0, Math.min(max, offsetMs))).apply();
    }

    public static void clearAccount(final int account) {
        if (account < 0 || account >= GENERATIONS.length()) return;
        synchronized (IosgramWrappedStore.accountLifecycleLock(account)) {
            GENERATIONS.incrementAndGet(account);
            stopPreview();
            SharedPreferences p = IosgramConfig.prefs();
            String prefix = PREF + account + "_";
            String uri = p.getString(prefix + "uri", "");
            if (!TextUtils.isEmpty(uri)) releaseUri(Uri.parse(uri));
            p.edit().remove(prefix + "path").remove(prefix + "uri").remove(prefix + "title").remove(prefix + "artist")
                .remove(prefix + "duration").remove(prefix + "offset").remove(prefix + "muted").remove(prefix + "origin").commit();
            deleteDir(new File(ApplicationLoader.applicationContext.getCacheDir(), "iosgram_wrapped_audio_" + account));
        }
    }

    private static void requireCurrent(int account, int generation, int storeGeneration) {
        if (GENERATIONS.get(account) != generation || IosgramWrappedStore.accountGeneration(account) != storeGeneration) {
            throw new IllegalArgumentException("stale_account_generation");
        }
    }

    private static void releaseUri(Uri uri) {
        if (uri == null) return;
        try { ApplicationLoader.applicationContext.getContentResolver().releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch (Throwable ignore) {}
    }

    private static boolean save(int account, Soundtrack s) {
        String prefix = PREF + account + "_";
        return IosgramConfig.prefs().edit().putString(prefix + "path", s.localPath).putString(prefix + "uri", s.sourceUri)
            .putString(prefix + "title", s.title).putString(prefix + "artist", s.artist).putLong(prefix + "duration", s.durationMs)
            .putLong(prefix + "offset", s.offsetMs).putBoolean(prefix + "muted", s.muted).putString(prefix + "origin", s.origin).commit();
    }

    private static final class Metadata { long durationMs; String title = "", artist = ""; }

    private static Metadata probe(String path, Context context, Uri uri) throws Exception {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            if (uri != null && !new File(path).isFile()) retriever.setDataSource(context, uri); else retriever.setDataSource(path);
            String duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            String hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO);
            long ms = duration != null ? Long.parseLong(duration) : 0;
            if ("no".equalsIgnoreCase(hasAudio) || ms < MIN_FULL_TRACK_MS || ms > 4L * 3600_000L) throw new IllegalArgumentException("full_track_required");
            Metadata m = new Metadata(); m.durationMs = ms;
            m.title = safe(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE), new File(path).getName());
            m.artist = safe(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST), "");
            return m;
        } finally { retriever.release(); }
    }

    /** Independent player deliberately never calls WrappedStore/MusicLibrary telemetry. */
    public static synchronized void togglePreview(Soundtrack soundtrack, long reelDurationMs) {
        stopPreview();
        if (soundtrack == null || !soundtrack.usable()) return;
        try {
            Context context = ApplicationLoader.applicationContext;
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            focusListener = focus -> { if (focus == AudioManager.AUDIOFOCUS_LOSS || focus == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) stopPreview(); };
            if (Build.VERSION.SDK_INT >= 26) {
                focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setOnAudioFocusChangeListener(focusListener).build();
                if (am != null && am.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return;
            } else if (am != null && am.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return;
            MediaPlayer player = new MediaPlayer();
            previewPlayer = player;
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setDataSource(soundtrack.localPath);
            player.setVolume(0.82f, 0.82f);
            player.setOnCompletionListener(mp -> stopPreview());
            player.setOnErrorListener((mp, what, extra) -> { stopPreview(); return true; });
            player.prepare();
            long end = Math.min(soundtrack.durationMs, soundtrack.offsetMs + Math.max(MIN_FULL_TRACK_MS, reelDurationMs));
            player.seekTo((int) Math.min(Integer.MAX_VALUE, soundtrack.offsetMs));
            player.start();
            // Fade out and stop before the selected excerpt ends; this callback is not a telemetry event.
            long playFor = Math.max(800, end - soundtrack.offsetMs - 700);
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> fadePreview(player), playFor);
        } catch (Throwable e) {
            FileLog.e("WRAPPED_PREVIEW failed: " + e.getClass().getSimpleName());
            stopPreview();
        }
    }

    private static synchronized void fadePreview(MediaPlayer player) {
        if (previewPlayer != player) return;
        if (previewFade != null) previewFade.cancel();
        previewFade = ValueAnimator.ofFloat(0.82f, 0f);
        previewFade.setDuration(650);
        previewFade.addUpdateListener(animation -> {
            if (previewPlayer == player) {
                float volume = (Float) animation.getAnimatedValue();
                try { player.setVolume(volume, volume); } catch (Throwable ignore) {}
            }
        });
        previewFade.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) { if (previewPlayer == player) stopPreview(); }
            @Override public void onAnimationCancel(android.animation.Animator animation) { }
        });
        previewFade.start();
    }

    public static synchronized void stopPreview() {
        if (previewFade != null) { previewFade.cancel(); previewFade = null; }
        if (previewPlayer != null) {
            try { previewPlayer.stop(); } catch (Throwable ignore) {}
            try { previewPlayer.release(); } catch (Throwable ignore) {}
            previewPlayer = null;
        }
        Context context = ApplicationLoader.applicationContext;
        if (context != null && focusListener != null) {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                if (Build.VERSION.SDK_INT >= 26 && focusRequest != null) am.abandonAudioFocusRequest(focusRequest);
                else am.abandonAudioFocus(focusListener);
            }
        }
        focusRequest = null; focusListener = null;
    }

    private static File cacheDir(int account) {
        File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "iosgram_wrapped_audio_" + account);
        if (!dir.exists()) dir.mkdirs(); return dir;
    }

    private static void copyFileBounded(File from, File to) throws Exception {
        File temp = new File(to.getParentFile(), to.getName() + "." + System.nanoTime() + ".tmp");
        try (InputStream in = new FileInputStream(from); FileOutputStream out = new FileOutputStream(temp)) {
            copyBounded(in, out); out.getFD().sync();
            if (!temp.renameTo(to)) throw new IllegalArgumentException("audio_cache");
        } finally { if (temp.exists()) temp.delete(); }
    }

    private static void copyBounded(InputStream in, FileOutputStream out) throws Exception {
        byte[] buf = new byte[16384]; int n; long total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n; if (total > MAX_AUDIO_BYTES) throw new IllegalArgumentException("audio_too_large"); out.write(buf, 0, n);
        }
        if (total < 4096) throw new IllegalArgumentException("audio_empty");
    }

    private static void trimAudioCache(int account, File keep) {
        File[] files = cacheDir(account).listFiles(); if (files == null) return;
        java.util.Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        long total = 0;
        for (File f : files) {
            if (!f.isFile()) continue;
            total += f.length();
            if ((!f.equals(keep) && total > MAX_AUDIO_BYTES) || total > MAX_AUDIO_BYTES * 2) f.delete();
        }
    }

    private static String extension(String mime) {
        String ext = mime != null ? MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) : null;
        return TextUtils.isEmpty(ext) ? ".audio" : "." + ext.toLowerCase(Locale.ROOT);
    }
    private static String extensionFromName(String name) {
        int dot = name != null ? name.lastIndexOf('.') : -1;
        if (dot < 0 || dot == name.length() - 1) return ".audio";
        String ext = name.substring(dot).toLowerCase(Locale.ROOT);
        return ext.matches("\\.[a-z0-9]{2,5}") ? ext : ".audio";
    }
    private static String safe(String value, String fallback) {
        if (TextUtils.isEmpty(value)) return fallback;
        String clean = value.replaceAll("[\\p{Cc}\\p{Cf}]+", " ").trim();
        return clean.length() > 180 ? clean.substring(0, 179) + "…" : clean;
    }
    private static void deleteDir(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles(); if (children != null) for (File child : children) deleteDir(child);
        file.delete();
    }
}
