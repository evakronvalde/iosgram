#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="${IOSGRAM_PROJECT_DIR:-$(cd "$(dirname "$0")/.." && pwd)}"
ANDROID_DIR="${IOSGRAM_ANDROID_DIR:-${REPO:-$HOME/.cache/repos/android}}"

python3 "$PROJECT_DIR/tools/phase18_source_audit.py"
python3 "$PROJECT_DIR/tools/audio_playback_source_audit.py"
python3 "$PROJECT_DIR/tools/assistant_source_audit.py"

if command -v javac >/dev/null 2>&1; then
  TEST_OUT="$(mktemp -d)"
  PROFILE_V2_OUT="$(mktemp -d)"
  PCM_OUT="$(mktemp -d)"
  trap 'rm -rf "$TEST_OUT" "$PROFILE_V2_OUT" "$PCM_OUT"' EXIT
  IOSGRAM_PKG="$ANDROID_DIR/TMessagesProj/src/main/java/org/telegram/ui/iosgram"

  javac -encoding UTF-8 -d "$TEST_OUT" \
    "$IOSGRAM_PKG/IosgramWrappedTopics.java" \
    "$IOSGRAM_PKG/IosgramWrappedMusic.java" \
    "$IOSGRAM_PKG/IosgramWrappedEngine.java" \
    "$IOSGRAM_PKG/IosgramWrappedEntities.java" \
    "$IOSGRAM_PKG/IosgramWrappedCore.java" \
    "$IOSGRAM_PKG/IosgramWrappedNarrative.java" \
    "$PROJECT_DIR/tools/Phase18VerificationTest.java" \
    "$PROJECT_DIR/tools/Phase19VerificationTest.java" \
    "$PROJECT_DIR/tools/Phase23ProfileV2VerificationTest.java" \
    "$PROJECT_DIR/tools/Phase24WrappedVerificationTest.java" \
    "$PROJECT_DIR/tools/Phase25ProfileV2VerificationTest.java"
  java -ea -cp "$TEST_OUT" Phase18VerificationTest
  java -ea -cp "$TEST_OUT" Phase19VerificationTest "$PROJECT_DIR" "$ANDROID_DIR"
  java -ea -cp "$TEST_OUT" Phase23ProfileV2VerificationTest "$PROJECT_DIR" "$ANDROID_DIR"
  java -ea -cp "$TEST_OUT" Phase24WrappedVerificationTest "$PROJECT_DIR" "$ANDROID_DIR"
  java -ea -cp "$TEST_OUT" Phase25ProfileV2VerificationTest "$PROJECT_DIR" "$ANDROID_DIR"

  javac -encoding UTF-8 -d "$PROFILE_V2_OUT" \
    "$IOSGRAM_PKG/IosgramProfileV2Model.java" \
    "$IOSGRAM_PKG/IosgramProfileV2Orbit.java" \
    "$IOSGRAM_PKG/IosgramProfileV2MusicAnalysis.java" \
    "$PROJECT_DIR/tools/ProfileV2ModelVerificationTest.java" \
    "$PROJECT_DIR/tools/ProfileV2OrbitVerificationTest.java" \
    "$PROJECT_DIR/tools/ProfileV2MusicVerificationTest.java"
  java -ea -cp "$PROFILE_V2_OUT" org.telegram.ui.iosgram.ProfileV2ModelVerificationTest
  java -ea -cp "$PROFILE_V2_OUT" org.telegram.ui.iosgram.ProfileV2OrbitVerificationTest
  java -ea -cp "$PROFILE_V2_OUT" org.telegram.ui.iosgram.ProfileV2MusicVerificationTest

  mkdir -p "$PCM_OUT/src/androidx/media3/common" "$PCM_OUT/classes"
  cat > "$PCM_OUT/src/androidx/media3/common/C.java" <<'EOF'
package androidx.media3.common;
public final class C {
    public static final int ENCODING_PCM_16BIT = 2;
    public static final int ENCODING_PCM_FLOAT = 4;
}
EOF
  javac -encoding UTF-8 -d "$PCM_OUT/classes" \
    "$PCM_OUT/src/androidx/media3/common/C.java" \
    "$IOSGRAM_PKG/IosgramMusicPcmTap.java" \
    "$PROJECT_DIR/tools/ProfileV2PcmTapVerificationTest.java"
  java -ea -cp "$PCM_OUT/classes" org.telegram.ui.iosgram.ProfileV2PcmTapVerificationTest

  AST_OUT="$(mktemp -d)"
  javac -encoding UTF-8 -d "$AST_OUT" \
    "$IOSGRAM_PKG/assistant/IosgramAssistantPromptTools.java" \
    "$PROJECT_DIR/tools/AssistantVerificationTest.java"
  java -ea -cp "$AST_OUT" org.telegram.ui.iosgram.assistant.AssistantVerificationTest
  rm -rf "$AST_OUT"
else
  echo "INFO: javac not present in local sandbox; full JVM execution runs in CI workflow."
fi
