package org.telegram.ui.iosgram;

import android.os.SystemClock;

import org.telegram.messenger.MessageObject;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

import java.util.List;

/** MediaController adapter. Reel preview uses its own MediaPlayer tagged WRAPPED_PREVIEW and never enters this tracker. */
public final class IosgramWrappedPlayback {
    private static final IosgramWrappedPlaybackSession[] SESSIONS = new IosgramWrappedPlaybackSession[UserConfig.MAX_ACCOUNT_COUNT];
    private IosgramWrappedPlayback() {}

    private static final class Track {
        int account; long docId; String key, title, artist; MessageObject message;
    }

    public static void onPlayStart(MessageObject message, long durationMs, boolean hasFullAudioFocus) {
        Track t = track(message); if (t == null) return;
        dispatch(t, session(t.account).start(t.key, "PLAYER", durationMs, -1L,
            SystemClock.elapsedRealtime(), System.currentTimeMillis(), hasFullAudioFocus));
    }

    public static void onResume(MessageObject message, long durationMs, long positionMs, boolean hasFullAudioFocus) {
        Track t = track(message); if (t == null) return;
        dispatch(t, session(t.account).resume(t.key, "PLAYER", durationMs, positionMs,
            SystemClock.elapsedRealtime(), System.currentTimeMillis(), hasFullAudioFocus));
    }

    public static void onPause(MessageObject message, long durationMs, long positionMs, boolean hadFullAudioFocus, float speed) {
        Track t = track(message); if (t == null) return;
        dispatch(t, session(t.account).pause(durationMs, positionMs,
            SystemClock.elapsedRealtime(), System.currentTimeMillis(), hadFullAudioFocus, speed));
    }

    public static void onFocusChanged(MessageObject message, long durationMs, long positionMs, boolean hasFullAudioFocus, float speed) {
        if (message == null) return;
        Track t = track(message);
        if (t == null) { close(message.currentAccount); return; }
        dispatch(t, session(t.account).focusChanged(durationMs, positionMs,
            SystemClock.elapsedRealtime(), System.currentTimeMillis(), hasFullAudioFocus, speed));
    }

    public static void onSeek(MessageObject message, long durationMs, long targetPositionMs) {
        Track t = track(message); if (t == null) return;
        dispatch(t, session(t.account).seek(durationMs, targetPositionMs,
            SystemClock.elapsedRealtime(), System.currentTimeMillis()));
    }

    public static void onStop(MessageObject message, long durationMs, long positionMs, boolean hadFullAudioFocus, float speed) {
        if (message == null) return;
        Track t = track(message);
        if (t == null) { close(message.currentAccount); return; }
        dispatch(t, session(t.account).stop(durationMs, positionMs,
            SystemClock.elapsedRealtime(), System.currentTimeMillis(), hadFullAudioFocus, speed));
    }

    public static void onProgress(MessageObject message, long durationMs, long progressMs,
                                  boolean hasFullAudioFocus, float playbackSpeed) {
        Track t = track(message);
        if (t == null) { if (message != null) close(message.currentAccount); return; }
        dispatch(t, session(t.account).sample(t.key, "PLAYER", durationMs, progressMs,
            SystemClock.elapsedRealtime(), System.currentTimeMillis(), true, hasFullAudioFocus, playbackSpeed));
    }

    /** Kept for source compatibility; callers should pass the actual music playback speed. */
    public static void onProgress(MessageObject message, long durationMs, long progressMs, boolean hasFullAudioFocus) {
        onProgress(message, durationMs, progressMs, hasFullAudioFocus, 1.0f);
    }

    public static void close(int account) {
        if (account < 0 || account >= SESSIONS.length) return;
        IosgramWrappedPlaybackSession session;
        synchronized (SESSIONS) { session = SESSIONS[account]; }
        if (session == null) return;
        // Metadata comes from the existing session row; Ledger/Store never overwrite it with empty close arguments.
        for (IosgramWrappedPlaybackSession.Event event : session.close(System.currentTimeMillis())) {
            IosgramWrappedStore.recordQualifiedPlaybackAsync(account, null, 0L, "", "", event);
        }
    }

    public static void clearAccount(int account) {
        if (account < 0 || account >= SESSIONS.length) return;
        synchronized (SESSIONS) { if (SESSIONS[account] != null) SESSIONS[account].clear(); SESSIONS[account] = null; }
    }

    private static Track track(MessageObject message) {
        if (message == null || message.currentAccount < 0 || message.currentAccount >= SESSIONS.length || !message.isMusic()) return null;
        TLRPC.Document document = message.getDocument();
        if (document == null || message.messageOwner != null && message.messageOwner.noforwards) return null;
        Track t = new Track(); t.account = message.currentAccount; t.message = message; t.docId = document.id;
        t.title = message.getMusicTitle(); t.artist = message.getMusicAuthor();
        t.key = IosgramWrappedMusic.canonicalTrackKey(document.id, t.title, t.artist);
        return t.key.isEmpty() ? null : t;
    }

    private static void dispatch(Track t, List<IosgramWrappedPlaybackSession.Event> events) {
        for (IosgramWrappedPlaybackSession.Event event : events) {
            boolean sameTrack = event.trackKey != null && event.trackKey.equals(t.key);
            IosgramWrappedStore.recordQualifiedPlaybackAsync(t.account, sameTrack ? t.message : null,
                sameTrack ? t.docId : 0L, sameTrack ? t.title : "", sameTrack ? t.artist : "", event);
        }
    }

    private static IosgramWrappedPlaybackSession session(int account) {
        synchronized (SESSIONS) {
            if (SESSIONS[account] == null) SESSIONS[account] = new IosgramWrappedPlaybackSession(account);
            return SESSIONS[account];
        }
    }
}
