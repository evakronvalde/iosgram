#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="${IOSGRAM_PROJECT_DIR:-$(cd "$(dirname "$0")/.." && pwd)}"
ANDROID_DIR="${IOSGRAM_ANDROID_DIR:-${REPO:-$HOME/.cache/repos/android}}"

python3 "$PROJECT_DIR/tools/phase18_source_audit.py"

if command -v javac >/dev/null 2>&1; then
  TEST_OUT="$(mktemp -d)"
  trap 'rm -rf "$TEST_OUT"' EXIT
  IOSGRAM_PKG="$ANDROID_DIR/TMessagesProj/src/main/java/org/telegram/ui/iosgram"
  javac -encoding UTF-8 -d "$TEST_OUT" \
    "$IOSGRAM_PKG/IosgramWrappedTopics.java" \
    "$IOSGRAM_PKG/IosgramWrappedMusic.java" \
    "$IOSGRAM_PKG/IosgramWrappedEngine.java" \
    "$PROJECT_DIR/tools/Phase18VerificationTest.java" \
    "$PROJECT_DIR/tools/Phase19VerificationTest.java"
  java -ea -cp "$TEST_OUT" Phase18VerificationTest
  java -ea -cp "$TEST_OUT" Phase19VerificationTest "$PROJECT_DIR" "$ANDROID_DIR"

  PROFILE_V2_OUT="$(mktemp -d)"
  trap 'rm -rf "$TEST_OUT" "$PROFILE_V2_OUT"' EXIT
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
else
  echo "INFO: javac not present in local sandbox; full JVM execution runs in CI workflow."
fi
