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
else
  echo "INFO: javac not present in local sandbox; full JVM execution runs in CI workflow."
fi
