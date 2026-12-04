#!/usr/bin/env bash
# WIP of the current round (not yet saved into the overlay) -> research/wip.patch (survives a sandbox reset).
#   mark base (right after apply_overlay):  bash tools/save_wip.sh --base
#   save:                                   bash tools/save_wip.sh
#   restore after bootstrap:                cd ~/.cache/repos/android && git apply --whitespace=nowarn ~/tg-ios2android/research/wip.patch
set -e
REPO=${REPO:-~/.cache/repos/android}
cd "$REPO"
if [ "$1" = "--base" ]; then
  git add -A >/dev/null 2>&1; T=$(git write-tree); C=$(git -c user.name=wip -c user.email=wip@local commit-tree "$T" -p HEAD -m wip-base); git update-ref refs/iosgram/base "$C"; git reset -q; echo "base $C"; exit 0
fi
git add -A >/dev/null 2>&1
git diff --cached --binary refs/iosgram/base -- . ':!*.kotlin*' > ~/tg-ios2android/research/wip.patch
git reset -q
echo "wip: $(grep -c '^diff --git' ~/tg-ios2android/research/wip.patch) files, $(wc -c < ~/tg-ios2android/research/wip.patch) bytes"
