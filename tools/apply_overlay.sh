#!/usr/bin/env bash
# Накладывает наш overlay на чистый клон Android (~/.cache/repos/android):
#  1) files/   — новые файлы (наши классы, шрифты, ресурсы), копируются как есть
#  2) patches/ — изменения существующих файлов апстрима (git apply, по порядку имён)
set -euo pipefail
T=${IOSGRAM_PROJECT_DIR:-$HOME/tg-ios2android}
REPO=${IOSGRAM_ANDROID_DIR:-${REPO:-$HOME/.cache/repos/android}}
OV=${IOSGRAM_OVERLAY_DIR:-$HOME/.cache/ws-offload/android-overlay}
if [ -d "$T/overlay/patches" ] && [ ! -d "$OV/patches" ]; then OV="$T/overlay"; fi
if [ ! -d "$OV/patches" ]; then   # recover overlay from a source archive or the legacy tarball
  mkdir -p "$HOME/.cache/ws-offload"
  Z=$(ls -t "$T"/builds/iOSgram-*src*.zip 2>/dev/null | head -1 || true)
  if [ -n "$Z" ]; then (cd "$HOME/.cache/ws-offload" && unzip -qo "$Z" 'tg-ios2android/overlay/*' && mv tg-ios2android/overlay android-overlay && rm -rf tg-ios2android)
  else tar -xJf "$T/android-overlay.tar.xz" -C "$HOME/.cache/ws-offload"; fi
fi
cd "$REPO"
git checkout -q -- .
git clean -qfd -e '*.iml'          # clean upstream tree before applying overlay
cp -a "$OV/files/." "$REPO/"
shopt -s nullglob
patches=("$OV"/patches/*.patch)
if [ "${#patches[@]}" -eq 0 ]; then
  echo "ERROR: no overlay patch files found in $OV/patches" >&2
  exit 1
fi
for p in "${patches[@]}"; do
  git apply --whitespace=nowarn ${APPLY_EXCLUDE:-} "$p"
  echo "applied $(basename "$p")"
done
echo "overlay applied to $REPO"
