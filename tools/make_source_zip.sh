#!/usr/bin/env bash
# 31m: архив исходников iOSgram → ~/tg-ios2android/builds/iOSgram-<STAGE>-src.zip (старый удаляется).
# Архив — единственная копия overlay и крупных материалов в workspace (лимит снапшота ~128 МБ):
#   overlay (patch + новые файлы), tools, keys, release.keystore, docs, research (вкл. visual/strings), langpacks, fonts-src.
# Крупные папки, которые хранятся только в архиве, лежат в ~/.cache/ws-offload/zip-extra; после сброса песочницы
# они достаются из текущего архива.
set -e
T=~/tg-ios2android; REPO=${REPO:-~/.cache/repos/android}; OV=~/.cache/ws-offload/android-overlay
X=~/.cache/ws-offload/zip-extra; S=~/.cache/ws-offload/zipstage
OLD=$(ls -t $T/builds/*src*.zip 2>/dev/null | head -1 || true)
if [ ! -d $X/research ] && [ -n "$OLD" ]; then
  # unzip returns 11 when one of the patterns (e.g. langpacks) is absent — the rest is still extracted
  mkdir -p $X && cd $X && { unzip -qo "$OLD" 'tg-ios2android/research/visual/*' 'tg-ios2android/research/strings/*' 'tg-ios2android/langpacks/*' || true; }
  mkdir -p research; [ -d tg-ios2android/research ] && cp -a tg-ios2android/research/. research/
  [ -d tg-ios2android/langpacks ] && mv tg-ios2android/langpacks . ; rm -rf tg-ios2android
fi
if [ ! -d "$OV" ] && [ -n "$OLD" ]; then
  mkdir -p ~/.cache/ws-offload && cd ~/.cache/ws-offload && unzip -qo "$OLD" 'tg-ios2android/overlay/*' && mv tg-ios2android/overlay android-overlay && rm -rf tg-ios2android
fi
STAGE=${STAGE_OVERRIDE:-}; [ -n "$STAGE" ] || STAGE=$(grep -o 'STAGE = "[^"]*"' $REPO/TMessagesProj/src/main/java/org/telegram/ui/iosgram/IosgramConfig.java 2>/dev/null | cut -d'"' -f2)
[ -n "$STAGE" ] || STAGE=$(basename "$OLD" | sed 's/iOSgram-\(.*\)-src.zip/\1/')
rm -rf $S; D=$S/tg-ios2android; mkdir -p $D
cp -a $OV $D/overlay; rm -f $D/overlay/FILES.txt
(cd $D/overlay/files && find . -type f | sed 's|^\./||' | sort) > $D/overlay/FILES.txt
grep '^diff --git' $D/overlay/patches/0001-upstream.patch | awk '{print substr($3,3)}' > $S/modified.txt
( cd $D/overlay/patches && python3 - <<'PY' > $S/numstat.tsv
import re
cur=None; n={}
for l in open('0001-upstream.patch',encoding='utf-8',errors='replace'):
    if l.startswith('diff --git'): cur=l.split()[2][2:]; n[cur]=0
    elif cur and (l.startswith('+') or l.startswith('-')) and not l.startswith(('+++','---')): n[cur]+=1
for k,v in n.items(): print(f"{k}\t{v}")
PY
)
cp -a $T/tools $T/fonts-src $T/keys $D/ 2>/dev/null || cp -a $T/tools $T/fonts-src $D/
mkdir -p $D/research; [ -d $T/research ] && cp -a $T/research/. $D/research/; rm -f $D/research/wip.patch $D/research/wip_*backup*.patch
[ -d $X/research ] && cp -a $X/research/. $D/research/
if [ -d $X/langpacks ]; then cp -a $X/langpacks $D/; elif [ -d $T/langpacks ]; then cp -a $T/langpacks $D/; fi
mkdir -p $D/отчёты; cp $T/ОТЧЁТ_*.md $D/отчёты/
cp $T/ИСТОРИЯ_ПРОЕКТА.md $T/ОТСТУПЛЕНИЯ_ОТ_IOS.md $T/СТАТУС_ВСЕХ_ТЕГОВ_АУДИТА.md $T/release.keystore $T/README_KESTORE.txt $D/
cp $T/tools/zip/readme_head.md $S/   # gen_readme читает рядом с собой (modified.txt/numstat.tsv уже в $S)
cp $T/tools/zip/gen_readme.py $S/ && python3 $S/gen_readme.py $D
mkdir -p $T/builds
# 33g-recovery: NEVER delete other stages' zips here. Write to a temp file, verify, then replace only the same-stage zip.
TMPZ=$T/builds/.iOSgram-$STAGE-src.zip.part; rm -f "$TMPZ"
( cd $S && zip -qr -9 "$TMPZ" tg-ios2android )
unzip -tq "$TMPZ" >/dev/null || { echo "ZIP VERIFY FAILED: $TMPZ kept, nothing replaced"; exit 1; }
mv -f "$TMPZ" $T/builds/iOSgram-$STAGE-src.zip
echo "source zip: $T/builds/iOSgram-$STAGE-src.zip ($(du -h $T/builds/iOSgram-$STAGE-src.zip | cut -f1))"
