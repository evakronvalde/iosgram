#!/usr/bin/env bash
# Восстанавливает ход восстановления после сброса песочницы (см. save_recovery_wip.sh)
set -e
REPO=~/.cache/repos/android; IN=~/tg-ios2android/research/recovery
if [ ! -d $REPO/.git ]; then mkdir -p $REPO && cd $REPO && git init -q . && git remote add origin https://github.com/DrKLO/Telegram.git; fi
cd $REPO; git fetch -q --depth 1 origin 6121048fa20114a8a44534ffad0758a5587be63d; git checkout -q -f 6121048fa20114a8a44534ffad0758a5587be63d; git clean -qfd
mkdir -p ~/.cache/src/32d; [ -d ~/.cache/src/32d/tg-ios2android ] || unzip -q ~/tg-ios2android/builds/iOSgram-32d-src.zip -d ~/.cache/src/32d
cp -a ~/.cache/src/32d/tg-ios2android/overlay/files/. $REPO/
xz -dc $IN/tracked.patch.xz | git apply --whitespace=nowarn
tar -xJf $IN/untracked.tar.xz -C $REPO
while read f; do [ -n "$f" ] && rm -f "$REPO/$f"; done < $IN/deleted.txt
echo "recovery WIP restored ($(cat $IN/SAVED_AT))"
