#!/usr/bin/env bash
# Полное восстановление после сброса песочницы: среда, клон Android + сабмодули, overlay, нативка.
set -euo pipefail
export IOSGRAM_PROJECT_DIR=${IOSGRAM_PROJECT_DIR:-$HOME/tg-ios2android}
export IOSGRAM_ANDROID_DIR=${IOSGRAM_ANDROID_DIR:-$HOME/.cache/repos/android}
export IOSGRAM_BUILD_ENV_DIR=${IOSGRAM_BUILD_ENV_DIR:-$HOME/.cache/buildenv}
T=$IOSGRAM_PROJECT_DIR
REPO=$IOSGRAM_ANDROID_DIR
[ -f "$IOSGRAM_BUILD_ENV_DIR/env.sh" ] || bash "$T/tools/setup_build_env.sh"
mkdir -p "$(dirname "$REPO")"
BASE_SHA=378037ad3c81fe838d8e16fbf3af0b4b58e9f0df  # upstream 13.4.0 (7371); overlay patch is against this
if [ ! -d "$REPO/.git" ]; then
  mkdir -p "$REPO"
  git -C "$REPO" init -q .
  git -C "$REPO" remote add origin https://github.com/DrKLO/Telegram.git
  git -C "$REPO" fetch -q --depth 1 origin "$BASE_SHA"
  git -C "$REPO" checkout -q --detach FETCH_HEAD
fi
git -C "$REPO" submodule update --init --recursive --depth 1 --jobs 4
bash "$T/tools/apply_overlay.sh"
echo BOOTSTRAP_DONE
