#!/usr/bin/env bash
# Сохраняет ход восстановления (база: upstream 13.4.0 + overlay 32d из builds/iOSgram-32d-src.zip) в постоянный workspace:
#   research/recovery/tracked.patch.xz   — git diff отслеживаемых файлов апстрима (полный, против 13.4.0)
#   research/recovery/untracked.tar.xz   — новые файлы, которых нет в overlay 32d или которые от него отличаются
#   research/recovery/deleted.txt        — файлы overlay 32d, удалённые в ходе восстановления
# Восстановление: tools/restore_recovery_wip.sh
set -e
REPO=~/.cache/repos/android; OUT=~/tg-ios2android/research/recovery; OV32=~/.cache/src/32d/tg-ios2android/overlay/files
mkdir -p $OUT
[ -d $OV32 ] || { mkdir -p ~/.cache/src/32d && unzip -q ~/tg-ios2android/builds/iOSgram-32d-src.zip -d ~/.cache/src/32d; }
cd $REPO
git diff --binary | xz -6 > $OUT/tracked.patch.xz.tmp && mv $OUT/tracked.patch.xz.tmp $OUT/tracked.patch.xz
git ls-files --others --exclude-standard | grep -v "/\.kotlin/\|^buildSrc/\.kotlin\|^local.properties$" > /tmp/untracked.txt
: > /tmp/changed.txt
while read f; do [ -f "$OV32/$f" ] && cmp -s "$f" "$OV32/$f" || echo "$f" >> /tmp/changed.txt; done < /tmp/untracked.txt
tar -cJf $OUT/untracked.tar.xz.tmp -T /tmp/changed.txt && mv $OUT/untracked.tar.xz.tmp $OUT/untracked.tar.xz
(cd $OV32 && find . -type f | sed 's|^\./||') | while read f; do [ -e "$REPO/$f" ] || echo "$f"; done > $OUT/deleted.txt
date '+%F %T' > $OUT/SAVED_AT
echo "saved: $(du -h $OUT/tracked.patch.xz | cut -f1) tracked, $(wc -l < /tmp/changed.txt) untracked changed/new, $(wc -l < $OUT/deleted.txt) deleted"
