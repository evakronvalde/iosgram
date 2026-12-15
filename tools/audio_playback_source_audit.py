#!/usr/bin/env python3
"""Regression gate: VideoPlayer PCM sink must never access ExoPlayer off its application thread."""
import os
import re

REPO = os.environ.get("IOSGRAM_ANDROID_DIR") or os.environ.get("REPO") or os.path.expanduser("~/.cache/repos/android")
VIDEO_PLAYER = os.path.join(REPO, "TMessagesProj/src/main/java/org/telegram/ui/Components/VideoPlayer.java")
PCM_TAP = os.path.join(REPO, "TMessagesProj/src/main/java/org/telegram/ui/iosgram/IosgramMusicPcmTap.java")

checks = 0


def require(condition: bool, message: str) -> None:
    global checks
    checks += 1
    if not condition:
        raise AssertionError(message)


def java_block(source: str, marker: str) -> str:
    start = source.find(marker)
    require(start >= 0, f"missing Java block: {marker}")
    opening = source.find("{", start + len(marker))
    require(opening >= 0, f"missing opening brace: {marker}")
    depth = 0
    i = opening
    state = "code"
    quote = ""
    while i < len(source):
        c = source[i]
        n = source[i + 1] if i + 1 < len(source) else ""
        if state == "line_comment":
            if c == "\n":
                state = "code"
        elif state == "block_comment":
            if c == "*" and n == "/":
                state = "code"
                i += 1
        elif state == "string":
            if c == "\\":
                i += 1
            elif c == quote:
                state = "code"
        else:
            if c == "/" and n == "/":
                state = "line_comment"
                i += 1
            elif c == "/" and n == "*":
                state = "block_comment"
                i += 1
            elif c in ('"', "'"):
                state = "string"
                quote = c
            elif c == "{":
                depth += 1
            elif c == "}":
                depth -= 1
                if depth == 0:
                    return source[start:i + 1]
        i += 1
    raise AssertionError(f"unterminated Java block: {marker}")


def main() -> None:
    with open(VIDEO_PLAYER, encoding="utf-8") as f:
        video = f.read()
    with open(PCM_TAP, encoding="utf-8") as f:
        tap = f.read()

    require("private volatile long pcmPositionMs;" in video,
            "PCM renderer needs a thread-safe application-thread position snapshot")
    require("private volatile boolean mixedPlayWhenReady;" in video,
            "renderer-thread PCM gate must safely observe play/pause writes")
    require(video.count("pcmPositionMs = 0L;") == 3,
            "all three prepare paths must reset the PCM timeline")

    sink = java_block(video, "private class VisualizerBufferSink")
    flush = java_block(sink, "public void flush(")
    require("tapStartPositionSeconds = pcmPositionMs / 1000.0;" in flush,
            "flush must use the published position snapshot")
    forbidden = re.compile(r"\b(?:player|audioPlayer)\s*\.|\b(?:getCurrentPosition|getDuration|getPlaybackState|getPlayWhenReady)\s*\(")
    require(not forbidden.search(flush),
            "Media3 wrong-thread crash: TeeAudioProcessor.flush calls an ExoPlayer getter")

    handle = java_block(sink, "public void handleBuffer(")
    pcm_part = handle.split("if (audioVisualizerDelegate == null)", 1)[0]
    require(not forbidden.search(pcm_part),
            "PCM handleBuffer must not access ExoPlayer from the renderer thread")

    current = java_block(video, "public long getCurrentPosition()")
    require("notePcmPosition(position);" in current,
            "application-thread progress sampling must refresh the PCM snapshot")

    for signature in (
        "public void seekTo(long positionMs, boolean fast)",
        "public void seekTo(long positionMs, boolean fast, Runnable whenDone)",
        "public void seekToBack(long positionMs, boolean fast, Runnable whenDone)",
        "public void seekToForward(long positionMs, boolean fast, Runnable whenDone)",
    ):
        method = java_block(video, signature)
        publish = method.find("notePcmPosition(positionMs);")
        seek = method.find("player.seekTo(positionMs);")
        require(publish >= 0 and seek > publish, f"seek must publish position before renderer flush: {signature}")

    discontinuity = java_block(video, "public void onPositionDiscontinuity(Player.PositionInfo oldPosition")
    require("notePcmPosition(newPosition.positionMs);" in discontinuity,
            "application-thread discontinuity callback must refresh the PCM snapshot")

    require("buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)" in tap,
            "PCM tap must not consume TeeAudioProcessor's read-only input")
    require(tap.count("catch (Throwable ignore)") >= 2,
            "optional PCM consumer failures must never abort audio rendering")
    require(tap.count("if (sink == s) sink = null;") >= 2,
            "failed stale sink must not clear a newer profile attachment")

    print(f"✓ Audio playback source audit passed ({checks} checks; Media3 renderer-thread isolation)")


if __name__ == "__main__":
    main()
