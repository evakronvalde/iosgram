#!/usr/bin/env bash
# Сохраняет текущие изменения клона обратно в overlay workspace:
#  - изменения отслеживаемых файлов апстрима -> patches/0001-upstream.patch
#  - новые (неотслеживаемые) файлы -> files/
set -e
REPO=${REPO:-~/.cache/repos/android}; OV=~/.cache/ws-offload/android-overlay   # рабочая копия вне снапшота (лимит ~128 МБ / 10k файлов)
cd "$REPO"
rm -rf "$OV/files"
mkdir -p "$OV/patches" "$OV/files"
git diff HEAD --binary > "$OV/patches/0001-upstream.patch"   # --binary: icon PNGs (30m: without it the whole patch failed to apply)
git ls-files --others --exclude-standard | grep -v "/\.kotlin/\|^buildSrc/\.kotlin" | while read f; do mkdir -p "$OV/files/$(dirname "$f")"; cp -a "$f" "$OV/files/$f"; done
echo "patch: $(grep -c '^diff --git' "$OV/patches/0001-upstream.patch") files changed; new files: $(git ls-files --others --exclude-standard | wc -l)"
# 31m: в workspace — только архив исходников builds/iOSgram-<STAGE>-src.zip (он же резервная копия overlay)
bash ~/tg-ios2android/tools/make_source_zip.sh
