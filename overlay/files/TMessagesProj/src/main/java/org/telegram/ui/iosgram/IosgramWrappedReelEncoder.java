package org.telegram.ui.iosgram;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.os.Build;
import android.view.Surface;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.video.InputSurface;
import org.telegram.messenger.video.audio_input.GeneralAudioInput;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicIntegerArray;

/**
 * Local Musical Reel: immutable Deck -> Canvas frames -> EGL surface H.264 + PCM/AAC, 30 fps, 24–45 seconds.
 * No song, frame or telemetry leaves the phone. Muted output contains no audio track at all.
 */
public final class IosgramWrappedReelEncoder {
    private static final int FPS = 30;
    private static final int SAMPLE_RATE = 44100;
    private static final int CHANNELS = 2;
    private static final int AUDIO_BITRATE = 128_000;
    private static final ExecutorService ENCODER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "iosgram-wrapped-reel"); t.setDaemon(true); t.setPriority(Thread.NORM_PRIORITY - 1); return t;
    });
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static final java.util.concurrent.atomic.AtomicReference<Session> ACTIVE = new java.util.concurrent.atomic.AtomicReference<>();
    private static volatile int activeAccount = -1;
    private static final AtomicIntegerArray GENERATIONS = new AtomicIntegerArray(org.telegram.messenger.UserConfig.MAX_ACCOUNT_COUNT);

    private IosgramWrappedReelEncoder() {}

    public interface Callback {
        void onProgress(float fraction, int width, int height);
        void onComplete(File file, Verification verification);
        void onError(String reason, Throwable error);
    }

    public static final class Session {
        private final AtomicBoolean cancelled = new AtomicBoolean(false);
        int account = -1, generation, storeGeneration;
        public void cancel() { cancelled.set(true); }
        public boolean isCancelled() { return cancelled.get(); }
        boolean isCurrent() {
            return !cancelled.get() && (account < 0 || GENERATIONS.get(account) == generation
                && IosgramWrappedStore.accountGeneration(account) == storeGeneration);
        }
    }

    public static final class Verification {
        public int width, height, videoTracks, audioTracks;
        public long videoDurationUs, audioDurationUs, durationDeltaUs, maxObservedDriftUs;
        public String videoMime = "", audioMime = "";
        public File credits;
    }

    public static Session exportAsync(int account, IosgramWrappedDeck.Deck deck,
                                      IosgramWrappedReelAudio.Soundtrack soundtrack, float fontScale, Callback callback) {
        return exportAsync(account, deck, soundtrack, fontScale, IosgramWrappedCanvas.cachedProvider(account), callback);
    }

    public static Session exportAsync(int account, IosgramWrappedDeck.Deck deck,
                                      IosgramWrappedReelAudio.Soundtrack soundtrack, float fontScale,
                                      IosgramWrappedCanvas.AssetProvider assetProvider, Callback callback) {
        Session session = new Session();
        if (account < 0 || account >= GENERATIONS.length()) { if (callback != null) AndroidUtilities.runOnUIThread(() -> callback.onError("encoder_busy_or_invalid_timeline", null)); return session; }
        session.account = account; session.generation = GENERATIONS.get(account); session.storeGeneration = IosgramWrappedStore.accountGeneration(account);
        if (deck == null) { if (callback != null) AndroidUtilities.runOnUIThread(() -> callback.onError("encoder_busy_or_invalid_timeline", null)); return session; }
        IosgramWrappedDeck.Timeline timeline = IosgramWrappedDeck.buildReelTimeline(deck);
        if (timeline.frames.isEmpty() || timeline.totalMs < 24_000L || timeline.totalMs > 45_000L || !RUNNING.compareAndSet(false, true)) {
            if (callback != null) AndroidUtilities.runOnUIThread(() -> callback.onError("encoder_busy_or_invalid_timeline", null));
            return session;
        }
        final IosgramWrappedReelAudio.Soundtrack audio = copyUsableSoundtrack(soundtrack);
        final IosgramWrappedCanvas.AssetProvider frozenAssets = assetProvider != null ? assetProvider : IosgramWrappedCanvas.cachedProvider(account);
        activeAccount = account;
        ACTIVE.set(session);
        ENCODER.execute(() -> {
            File output = null;
            try {
                checkCancel(session);
                Throwable firstVideoError = null;
                try {
                    output = encodeAttempt(account, deck, timeline, audio, fontScale, 1080, 1920, session, frozenAssets, callback);
                } catch (Throwable e) {
                    if (session.isCancelled()) throw e;
                    if (!(e instanceof VideoStageException)) throw e;
                    firstVideoError = e;
                    FileLog.e("Wrapped Reel 1080p fallback: " + e.getClass().getSimpleName());
                }
                if (output == null) {
                    try {
                        output = encodeAttempt(account, deck, timeline, audio, fontScale, 720, 1280, session, frozenAssets, callback);
                    } catch (Throwable second) {
                        if (firstVideoError != null) second.addSuppressed(firstVideoError);
                        throw second;
                    }
                }
                checkCancel(session);
                Verification verification = verify(output, audio != null);
                checkCancel(session);
                verification.credits = writeReelCredits(account, deck, output, audio, frozenAssets);
                checkCancel(session);
                trimReels(output.getParentFile(), output);
                final File done = output;
                if (callback != null) AndroidUtilities.runOnUIThread(() -> { if (session.isCurrent()) callback.onComplete(done, verification); });
            } catch (Throwable e) {
                if (output != null && output.exists()) output.delete();
                String reason = session.isCancelled() ? "cancelled" : e instanceof AudioStageException ? "audio_decode"
                    : e instanceof VideoStageException ? "video_codec" : "export_failed";
                if (!session.isCancelled()) FileLog.e("Wrapped Reel failed (" + reason + "): " + e.getClass().getSimpleName());
                if (callback != null) AndroidUtilities.runOnUIThread(() -> { if (session.isCurrent()) callback.onError(reason, e); });
            } finally {
                ACTIVE.compareAndSet(session, null);
                activeAccount = -1;
                RUNNING.set(false);
            }
        });
        return session;
    }

    public static void cancelAccount(final int account) {
        if (account < 0 || account >= GENERATIONS.length()) return;
        synchronized (IosgramWrappedStore.accountLifecycleLock(account)) {
            GENERATIONS.incrementAndGet(account);
            Session active = ACTIVE.get();
            if (active != null && activeAccount == account) active.cancel();
            deleteTree(new File(org.telegram.messenger.ApplicationLoader.applicationContext.getCacheDir(), "iosgram_wrapped_reels_" + account));
            deleteTree(new File(AndroidUtilities.getCacheDir(), "iosgram_wrapped_reels_" + account));
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) { if (child.isDirectory()) deleteTree(child); else child.delete(); }
        file.delete();
    }

    private static IosgramWrappedReelAudio.Soundtrack copyUsableSoundtrack(IosgramWrappedReelAudio.Soundtrack in) {
        if (in == null || !in.usable()) return null;
        IosgramWrappedReelAudio.Soundtrack out = new IosgramWrappedReelAudio.Soundtrack();
        out.localPath = in.localPath; out.sourceUri = in.sourceUri; out.title = in.title; out.artist = in.artist;
        out.durationMs = in.durationMs; out.offsetMs = in.offsetMs; out.muted = in.muted; out.origin = in.origin;
        return out;
    }

    private static File encodeAttempt(int account, IosgramWrappedDeck.Deck deck, IosgramWrappedDeck.Timeline timeline,
                                      IosgramWrappedReelAudio.Soundtrack soundtrack, float fontScale,
                                      int width, int height, Session session, IosgramWrappedCanvas.AssetProvider assets, Callback callback) throws Exception {
        File dir = new File(AndroidUtilities.getCacheDir(), "iosgram_wrapped_reels_" + account);
        if (!dir.exists()) dir.mkdirs();
        File temp = new File(dir, "encoding_" + System.nanoTime() + ".mp4");
        File output = new File(dir, "iOSgram_Wrapped_" + deck.facts.year + "_" + width + "p.mp4");
        MediaCodec video = null, audio = null;
        InputSurface inputSurface = null;
        GlBlitter blitter = null;
        AacInput aacInput = null;
        MediaMuxer muxer = null;
        Bitmap frameBitmap = null;
        IosgramWrappedCanvas renderer = new IosgramWrappedCanvas();
        boolean muxerStarted = false, success = false;
        long totalUs = timeline.totalMs * 1000L;
        int totalFrames = Math.round(timeline.totalMs * FPS / 1000f);
        try {
            checkCancel(session);
            // Video is configured first so unsupported 1080p fails quickly and falls back to 720p.
            MediaFormat videoFormat = MediaFormat.createVideoFormat("video/avc", width, height);
            videoFormat.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            videoFormat.setInteger(MediaFormat.KEY_BIT_RATE, width >= 1080 ? 8_000_000 : 4_500_000);
            videoFormat.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
            videoFormat.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
            try {
                video = MediaCodec.createEncoderByType("video/avc");
                video.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                inputSurface = new InputSurface(video.createInputSurface());
                video.start();
            } catch (Throwable e) { throw new VideoStageException(e); }

            if (soundtrack != null) {
                try {
                    aacInput = new AacInput(soundtrack, totalUs, session);
                    audio = aacInput.encoder;
                } catch (Throwable e) { throw new AudioStageException(e); }
            }

            try { frameBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888); }
            catch (Throwable e) { throw new VideoStageException(e); }
            Canvas frameCanvas = new Canvas(frameBitmap);
            inputSurface.makeCurrent();
            try { blitter = new GlBlitter(width, height, frameBitmap); }
            catch (Throwable e) { throw new VideoStageException(e); }
            Paint fade = new Paint();
            MediaCodec.BufferInfo videoInfo = new MediaCodec.BufferInfo();
            List<PendingSample> pending = new ArrayList<>();
            MediaFormat actualVideoFormat;
            try {
                drawFrame(frameCanvas, renderer, deck, timeline, assets, 0, width, height, fontScale, fade);
                blitter.draw(frameBitmap, 1f);
                inputSurface.setPresentationTime(0);
                if (!inputSurface.swapBuffers()) throw new VideoStageException("egl_swap");
                actualVideoFormat = drainUntilVideoFormat(video, videoInfo, pending, session);
            } catch (VideoStageException e) { throw e; }
            catch (Throwable e) { throw new VideoStageException(e); }

            MediaFormat actualAudioFormat = soundtrack != null ? aacInput.outputFormat : null;
            muxer = new MediaMuxer(temp.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int videoTrack = muxer.addTrack(actualVideoFormat);
            int audioTrack = actualAudioFormat != null ? muxer.addTrack(actualAudioFormat) : -1;
            muxer.start(); muxerStarted = true;
            if (aacInput != null) pending.addAll(aacInput.pending);
            Collections.sort(pending, Comparator.comparingLong(s -> s.info.presentationTimeUs));
            for (PendingSample sample : pending) {
                muxer.writeSampleData(sample.audio ? audioTrack : videoTrack, sample.data, sample.info);
            }
            pending.clear();

            long lastCallback = 0;
            for (int frameIndex = 1; frameIndex < totalFrames; frameIndex++) {
                checkCancel(session);
                long ptsUs = IosgramWrappedReelMath.videoPtsUs(frameIndex, FPS);
                if (aacInput != null) {
                    try { aacInput.pump(muxer, audioTrack, Math.min(totalUs, ptsUs + 500_000L), false); }
                    catch (Throwable e) { if (session.isCancelled()) throw e; throw new AudioStageException(e); }
                }
                try {
                    drawFrame(frameCanvas, renderer, deck, timeline, assets, ptsUs, width, height, fontScale, fade);
                    blitter.draw(frameBitmap, 1f);
                    inputSurface.setPresentationTime(IosgramWrappedReelMath.videoPtsNs(frameIndex, FPS));
                    if (!inputSurface.swapBuffers()) throw new VideoStageException("egl_swap");
                    drainVideo(video, muxer, videoTrack, videoInfo, false, session);
                } catch (VideoStageException e) { throw e; }
                catch (Throwable e) { if (session.isCancelled()) throw e; throw new VideoStageException(e); }
                long now = System.currentTimeMillis();
                if (callback != null && now - lastCallback > 250) {
                    lastCallback = now;
                    final float fraction = Math.min(0.99f, frameIndex / (float) totalFrames);
                    AndroidUtilities.runOnUIThread(() -> { if (session.isCurrent()) callback.onProgress(fraction, width, height); });
                }
            }
            try {
                video.signalEndOfInputStream();
                drainVideo(video, muxer, videoTrack, videoInfo, true, session);
            } catch (Throwable e) { if (session.isCancelled()) throw e; throw new VideoStageException(e); }
            if (aacInput != null) {
                try { aacInput.pump(muxer, audioTrack, totalUs, true); }
                catch (Throwable e) { if (session.isCancelled()) throw e; throw new AudioStageException(e); }
            }
            checkCancel(session);
            muxer.stop(); muxer.release(); muxer = null; muxerStarted = false;
            synchronized (session.account >= 0 ? IosgramWrappedStore.accountLifecycleLock(session.account) : session) {
                checkCancel(session);
                if (output.exists()) output.delete();
                if (!temp.renameTo(output)) throw new IllegalStateException("reel_finalize");
                success = true;
                return output;
            }
        } finally {
            renderer.release();
            if (frameBitmap != null) { try { frameBitmap.recycle(); } catch (Throwable ignore) {} }
            if (blitter != null) blitter.release();
            if (aacInput != null) aacInput.release();
            if (video != null) { try { video.stop(); } catch (Throwable ignore) {} try { video.release(); } catch (Throwable ignore) {} }
            if (inputSurface != null) { try { inputSurface.release(); } catch (Throwable ignore) {} }
            if (muxer != null) {
                if (muxerStarted) try { muxer.stop(); } catch (Throwable ignore) {}
                try { muxer.release(); } catch (Throwable ignore) {}
            }
            if (!success && temp.exists()) temp.delete();
        }
    }

    private static void drawFrame(Canvas canvas, IosgramWrappedCanvas renderer, IosgramWrappedDeck.Deck deck,
                                  IosgramWrappedDeck.Timeline timeline, IosgramWrappedCanvas.AssetProvider assets,
                                  long ptsUs, int width, int height, float fontScale, Paint fade) {
        long timeMs = ptsUs / 1000L;
        IosgramWrappedDeck.Frame frame = timeline.frameAt(timeMs);
        int index = timeline.frames.indexOf(frame);
        float progress = Math.max(0, Math.min(1f, (timeMs - frame.startMs) / (float) frame.durationMs));
        IosgramWrappedCanvas.State state = new IosgramWrappedCanvas.State();
        state.index = index; state.total = timeline.frames.size(); state.progress = progress; state.timeMs = timeMs;
        state.fontScale = fontScale; state.export = true; state.provider = assets;
        renderer.render(canvas, frame.slide, state, width, height);
        long localUs = ptsUs - frame.startMs * 1000L, leftUs = frame.durationMs * 1000L - localUs;
        float alpha = 0;
        if (index > 0 && localUs < 160_000L) alpha = 1f - localUs / 160_000f;
        else if (index < timeline.frames.size() - 1 && leftUs < 160_000L) alpha = 1f - leftUs / 160_000f;
        if (ptsUs < 240_000L) alpha = Math.max(alpha, 1f - ptsUs / 240_000f);
        if (timeline.totalMs * 1000L - ptsUs < 600_000L) alpha = Math.max(alpha, 1f - (timeline.totalMs * 1000L - ptsUs) / 600_000f);
        if (alpha > 0) { fade.setColor(Color.argb(Math.round(Math.min(1, alpha) * 255), 3, 7, 14)); canvas.drawRect(0, 0, width, height, fade); }
    }

    private static MediaFormat drainUntilVideoFormat(MediaCodec codec, MediaCodec.BufferInfo info,
                                                      List<PendingSample> pending, Session session) throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            checkCancel(session);
            int index = codec.dequeueOutputBuffer(info, 10_000);
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) return codec.getOutputFormat();
            if (index >= 0) {
                capture(codec, index, info, false, pending);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
            }
        }
        throw new VideoStageException("video_format_timeout");
    }

    private static void drainVideo(MediaCodec codec, MediaMuxer muxer, int track, MediaCodec.BufferInfo info,
                                   boolean finish, Session session) throws Exception {
        int idle = 0;
        while (true) {
            checkCancel(session);
            int index = codec.dequeueOutputBuffer(info, finish ? 10_000 : 0);
            if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!finish || ++idle > 300) {
                    if (finish) throw new VideoStageException("video_drain_timeout");
                    return;
                }
                continue;
            }
            idle = 0;
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) continue;
            if (index < 0) continue;
            ByteBuffer buffer = outputBuffer(codec, index);
            boolean eos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
            if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && info.presentationTimeUs >= 0) {
                info.presentationTimeUs = Math.max(0, info.presentationTimeUs);
                muxer.writeSampleData(track, buffer, info);
            }
            codec.releaseOutputBuffer(index, false);
            if (eos) return;
        }
    }

    private static void capture(MediaCodec codec, int index, MediaCodec.BufferInfo info, boolean audio, List<PendingSample> out) {
        if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && info.presentationTimeUs >= 0) {
            ByteBuffer buffer = outputBuffer(codec, index);
            byte[] bytes = new byte[info.size];
            buffer.position(info.offset); buffer.limit(info.offset + info.size); buffer.get(bytes);
            MediaCodec.BufferInfo copy = new MediaCodec.BufferInfo();
            copy.set(0, bytes.length, info.presentationTimeUs, info.flags & ~MediaCodec.BUFFER_FLAG_CODEC_CONFIG);
            out.add(new PendingSample(audio, ByteBuffer.wrap(bytes), copy));
        }
        codec.releaseOutputBuffer(index, false);
    }

    private static ByteBuffer outputBuffer(MediaCodec codec, int index) {
        ByteBuffer b = Build.VERSION.SDK_INT >= 21 ? codec.getOutputBuffer(index) : codec.getOutputBuffers()[index];
        if (b == null) throw new IllegalStateException("codec_output_null");
        return b;
    }

    private static final class PendingSample {
        final boolean audio; final ByteBuffer data; final MediaCodec.BufferInfo info;
        PendingSample(boolean audio, ByteBuffer data, MediaCodec.BufferInfo info) { this.audio = audio; this.data = data; this.info = info; }
    }

    /** Exact-PTS PCM reader + AAC encoder. A single music input is not halved like stock multi-input AudioRecoder. */
    private static final class AacInput {
        final GeneralAudioInput input;
        final MediaCodec encoder;
        final long totalUs;
        final Session session;
        final long totalShorts;
        final List<PendingSample> pending = new ArrayList<>();
        final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        MediaFormat outputFormat;
        long consumedShorts;
        long muxedShortsPtsUs;
        boolean inputDone, outputDone;

        AacInput(IosgramWrappedReelAudio.Soundtrack soundtrack, long totalUs, Session session) throws Exception {
            this.totalUs = totalUs; this.session = session;
            totalShorts = IosgramWrappedReelMath.exactShortCount(totalUs, SAMPLE_RATE, CHANNELS);
            input = new GeneralAudioInput(soundtrack.localPath);
            long offsetUs = soundtrack.offsetMs * 1000L;
            long trackUs = soundtrack.durationMs * 1000L;
            long clampedOffset = IosgramWrappedReelMath.clampedOffsetUs(offsetUs, trackUs, totalUs);
            input.setStartTimeUs(clampedOffset);
            input.setEndTimeUs(trackUs);
            if (IosgramWrappedReelMath.needsLoop(trackUs, clampedOffset, totalUs)) input.setLoopingEnabled(true);
            input.start(SAMPLE_RATE, CHANNELS);
            MediaFormat format = MediaFormat.createAudioFormat("audio/mp4a-latm", SAMPLE_RATE, CHANNELS);
            format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            format.setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE);
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384);
            encoder = MediaCodec.createEncoderByType("audio/mp4a-latm");
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            encoder.start();
            awaitFormat();
        }

        private void awaitFormat() throws Exception {
            long deadline = System.currentTimeMillis() + 5000;
            feed((int) Math.min(totalShorts, 4096L));
            while (System.currentTimeMillis() < deadline) {
                checkCancel(session);
                int index = encoder.dequeueOutputBuffer(info, 10_000);
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { outputFormat = encoder.getOutputFormat(); return; }
                if (index >= 0) capture(encoder, index, info, true, pending);
            }
            throw new AudioStageException("audio_format_timeout");
        }

        void pump(MediaMuxer muxer, int track, long targetUs, boolean finish) throws Exception {
            while ((!inputDone && muxedShortsPtsUs < targetUs) || finish && !inputDone) {
                int index = encoder.dequeueInputBuffer(finish ? 10_000 : 0);
                if (index >= 0) {
                    ByteBuffer byteBuffer = Build.VERSION.SDK_INT >= 21 ? encoder.getInputBuffer(index) : encoder.getInputBuffers()[index];
                    if (byteBuffer == null) throw new AudioStageException("audio_input_null");
                    ShortBuffer shorts = byteBuffer.asShortBuffer();
                    int queued = fill(shorts);
                    long pts = IosgramWrappedReelMath.audioPtsUs(consumedShorts, SAMPLE_RATE, CHANNELS);
                    consumedShorts += queued;
                    if (queued > 0) encoder.queueInputBuffer(index, 0, queued * 2, pts, 0);
                    else {
                        encoder.queueInputBuffer(index, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        inputDone = true;
                    }
                } else if (finish && index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    drain(muxer, track, true);
                }
                drain(muxer, track, false);
            }
            if (finish) drain(muxer, track, true);
        }

        /** Prime-feed helper advances consumedShorts once, just like pump. */
        private void feed(int maxShorts) throws Exception {
            long deadline = System.currentTimeMillis() + 2000;
            while (System.currentTimeMillis() < deadline) {
                int index = encoder.dequeueInputBuffer(10_000);
                if (index < 0) continue;
                ByteBuffer bytes = Build.VERSION.SDK_INT >= 21 ? encoder.getInputBuffer(index) : encoder.getInputBuffers()[index];
                ShortBuffer shorts = bytes.asShortBuffer();
                if (shorts.remaining() > maxShorts) shorts.limit(maxShorts);
                int queued = fill(shorts);
                long pts = IosgramWrappedReelMath.audioPtsUs(consumedShorts, SAMPLE_RATE, CHANNELS);
                consumedShorts += queued;
                encoder.queueInputBuffer(index, 0, queued * 2, pts, queued == 0 ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                if (queued == 0) inputDone = true;
                return;
            }
            throw new AudioStageException("audio_input_timeout");
        }

        private int fill(ShortBuffer out) {
            int count = 0, capacity = out.remaining();
            while (count < capacity && consumedShorts + count < totalShorts) {
                long position = consumedShorts + count;
                long frame = position / CHANNELS;
                long timeUs = frame * 1_000_000L / SAMPLE_RATE;
                short value = input.hasRemaining() ? input.getNext() : 0;
                out.put(IosgramWrappedReelMath.applyGain(value, IosgramWrappedReelMath.gainAt(timeUs, totalUs)));
                count++;
            }
            return count;
        }

        private void drain(MediaMuxer muxer, int track, boolean finish) throws Exception {
            int idle = 0;
            while (!outputDone) {
                checkCancel(session);
                int index = encoder.dequeueOutputBuffer(info, finish ? 10_000 : 0);
                if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (!finish) return;
                    if (++idle > 300) throw new AudioStageException("audio_drain_timeout");
                    continue;
                }
                idle = 0;
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) continue;
                if (index < 0) continue;
                ByteBuffer buffer = outputBuffer(encoder, index);
                boolean eos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && info.presentationTimeUs >= 0) {
                    muxer.writeSampleData(track, buffer, info);
                    muxedShortsPtsUs = info.presentationTimeUs;
                }
                encoder.releaseOutputBuffer(index, false);
                if (eos) { outputDone = true; return; }
            }
        }

        void release() {
            try { input.release(); } catch (Throwable ignore) {}
            try { encoder.stop(); } catch (Throwable ignore) {}
            try { encoder.release(); } catch (Throwable ignore) {}
        }
    }

    /** Minimal GL bitmap blitter into MediaCodec's recordable EGL input surface. */
    private static final class GlBlitter {
        private static final String VERTEX = "attribute vec4 aPosition; attribute vec2 aTexCoord; varying vec2 vTexCoord; void main(){gl_Position=aPosition;vTexCoord=aTexCoord;}";
        private static final String FRAGMENT = "precision mediump float; varying vec2 vTexCoord; uniform sampler2D uTexture; void main(){gl_FragColor=texture2D(uTexture,vTexCoord);}";
        private final FloatBuffer positions = floatBuffer(new float[]{-1,-1, 1,-1, -1,1, 1,1});
        private final FloatBuffer texCoords = floatBuffer(new float[]{0,1, 1,1, 0,0, 1,0});
        private final int program, texture, aPosition, aTexCoord, uTexture;
        private final int width, height;

        GlBlitter(int width, int height, Bitmap initial) {
            this.width = width; this.height = height;
            program = GLES20.glCreateProgram();
            int vs = shader(GLES20.GL_VERTEX_SHADER, VERTEX), fs = shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT);
            GLES20.glAttachShader(program, vs); GLES20.glAttachShader(program, fs); GLES20.glLinkProgram(program);
            int[] status = new int[1]; GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0);
            GLES20.glDeleteShader(vs); GLES20.glDeleteShader(fs);
            if (status[0] == 0) throw new IllegalStateException("gl_link");
            aPosition = GLES20.glGetAttribLocation(program, "aPosition");
            aTexCoord = GLES20.glGetAttribLocation(program, "aTexCoord");
            uTexture = GLES20.glGetUniformLocation(program, "uTexture");
            int[] textures = new int[1]; GLES20.glGenTextures(1, textures, 0); texture = textures[0];
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, initial, 0);
        }

        void draw(Bitmap bitmap, float alpha) {
            GLES20.glViewport(0, 0, width, height);
            GLES20.glClearColor(0, 0, 0, 1); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            GLES20.glUseProgram(program);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
            GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bitmap);
            GLES20.glUniform1i(uTexture, 0);
            GLES20.glEnableVertexAttribArray(aPosition); GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, positions);
            GLES20.glEnableVertexAttribArray(aTexCoord); GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 0, texCoords);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
            GLES20.glDisableVertexAttribArray(aPosition); GLES20.glDisableVertexAttribArray(aTexCoord);
        }

        void release() {
            try { int[] t = {texture}; GLES20.glDeleteTextures(1, t, 0); GLES20.glDeleteProgram(program); } catch (Throwable ignore) {}
        }
        private static FloatBuffer floatBuffer(float[] values) {
            FloatBuffer b = ByteBuffer.allocateDirect(values.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); b.put(values).position(0); return b;
        }
        private static int shader(int type, String source) {
            int shader = GLES20.glCreateShader(type); GLES20.glShaderSource(shader, source); GLES20.glCompileShader(shader);
            int[] ok = new int[1]; GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, ok, 0);
            if (ok[0] == 0) { GLES20.glDeleteShader(shader); throw new IllegalStateException("gl_shader"); }
            return shader;
        }
    }

    private static File writeReelCredits(int account, IosgramWrappedDeck.Deck deck, File media,
                                         IosgramWrappedReelAudio.Soundtrack audio, IosgramWrappedCanvas.AssetProvider assets) throws Exception {
        String text = IosgramWrappedCredits.format(IosgramWrappedShare.reelCredits(account, deck, assets),
            IosgramConfig.isRussian(), 0);
        if (audio != null) {
            text += (IosgramConfig.isRussian() ? "\n\nСаундтрек выбран пользователем локально: " : "\n\nUser-selected local soundtrack: ")
                + audio.displayName() + " • offset " + (audio.offsetMs / 1000L) + "s";
        }
        File credits = IosgramWrappedShare.creditsFileFor(media);
        File temp = new File(credits.getParentFile(), credits.getName() + ".tmp");
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(temp)) {
            out.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)); out.getFD().sync();
        }
        if (credits.exists() && !credits.delete()) { temp.delete(); throw new IllegalStateException("credits_replace"); }
        if (!temp.renameTo(credits)) { temp.delete(); throw new IllegalStateException("credits_finalize"); }
        return credits;
    }

    public static Verification verify(File file, boolean expectAudio) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(file.getAbsolutePath());
            Verification v = new Verification();
            int videoIndex = -1, audioIndex = -1;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat format = extractor.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                long duration = format.containsKey(MediaFormat.KEY_DURATION) ? format.getLong(MediaFormat.KEY_DURATION) : 0;
                if (mime != null && mime.startsWith("video/")) {
                    v.videoTracks++; videoIndex = i; v.videoMime = mime; v.videoDurationUs = duration;
                    v.width = format.getInteger(MediaFormat.KEY_WIDTH); v.height = format.getInteger(MediaFormat.KEY_HEIGHT);
                } else if (mime != null && mime.startsWith("audio/")) {
                    v.audioTracks++; audioIndex = i; v.audioMime = mime; v.audioDurationUs = duration;
                }
            }
            if (v.videoTracks != 1 || !"video/avc".equals(v.videoMime) || (expectAudio ? v.audioTracks != 1 || !"audio/mp4a-latm".equals(v.audioMime) : v.audioTracks != 0)) {
                throw new IllegalStateException("reel_track_contract");
            }
            if (v.videoDurationUs < 23_500_000L || v.videoDurationUs > 45_500_000L) throw new IllegalStateException("reel_duration_contract");
            long[] videoTimes = sampleTimes(extractor, videoIndex);
            if (videoTimes.length < 24 * FPS - FPS || videoTimes.length > 45 * FPS + FPS) throw new IllegalStateException("reel_frame_count");
            for (int i = 0; i < videoTimes.length; i++) {
                long expected = IosgramWrappedReelMath.videoPtsUs(i, FPS);
                if (Math.abs(videoTimes[i] - expected) > 1_000L) throw new IllegalStateException("reel_video_pts_drift");
            }
            if (expectAudio) {
                v.durationDeltaUs = Math.abs(v.videoDurationUs - v.audioDurationUs);
                if (v.durationDeltaUs >= 40_000L) throw new IllegalStateException("reel_av_duration_mismatch");
                extractor.unselectTrack(videoIndex);
                long[] audioTimes = sampleTimes(extractor, audioIndex);
                if (audioTimes.length == 0) throw new IllegalStateException("reel_audio_empty");
                long videoStart = videoTimes[0], audioStart = audioTimes[0];
                long videoEnd = videoTimes[videoTimes.length - 1] + 1_000_000L / FPS;
                // AAC-LC frames at 44.1 kHz are 1024 PCM frames (~23.22 ms).
                long audioEnd = audioTimes[audioTimes.length - 1] + 1024L * 1_000_000L / SAMPLE_RATE;
                v.maxObservedDriftUs = Math.max(Math.abs(videoStart - audioStart), Math.abs(videoEnd - audioEnd));
                if (v.maxObservedDriftUs >= 40_000L) throw new IllegalStateException("reel_av_pts_drift");
            }
            return v;
        } finally { extractor.release(); }
    }

    /** Extractor may expose B-frames in decode order; sorting validates the actual presentation timeline. */
    private static long[] sampleTimes(MediaExtractor extractor, int trackIndex) {
        extractor.selectTrack(trackIndex); extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
        long[] values = new long[4096]; int count = 0;
        while (true) {
            long time = extractor.getSampleTime();
            if (time < 0 || count >= values.length) break;
            values[count++] = time;
            if (!extractor.advance()) break;
        }
        long[] result = java.util.Arrays.copyOf(values, count);
        java.util.Arrays.sort(result);
        return result;
    }

    private static void checkCancel(Session session) {
        if (session != null && !session.isCurrent()) { session.cancel(); throw new RuntimeException("cancelled"); }
    }
    private static void trimReels(File dir, File keep) {
        File[] files = dir.listFiles(); if (files == null) return;
        File keepCredits = IosgramWrappedShare.creditsFileFor(keep);
        long total = keep.length() + (keepCredits.isFile() ? keepCredits.length() : 0);
        for (File f : files) {
            if (!f.isFile() || f.equals(keep) || f.equals(keepCredits)) continue;
            // One verified Reel + its exact attribution sidecar per account; stale/incomplete attempts never leak.
            f.delete();
        }
        if (total > 320L * 1024 * 1024) { keep.delete(); keepCredits.delete(); }
    }
    private static final class VideoStageException extends Exception {
        VideoStageException(Throwable cause) { super(cause); }
        VideoStageException(String message) { super(message); }
    }
    private static final class AudioStageException extends Exception {
        AudioStageException(Throwable cause) { super(cause); }
        AudioStageException(String message) { super(message); }
    }
}
