#!/usr/bin/env bash
# 33h2: быстрое восстановление после сброса песочницы (без пересборки нативки):
# среда сборки, клон апстрима 13.4.0, overlay из последнего src-архива, Java-сабмодули, нативные .so из последнего APK.
set -e
T=~/tg-ios2android
mkdir -p ~/.cache/prebuilt-native/arm64-v8a
APK=$(ls -t $T/builds/*.apk | head -1)
[ -f ~/.cache/prebuilt-native/arm64-v8a/libtmessages.49.so ] || (cd /tmp && rm -rf nat && unzip -qo "$APK" 'lib/arm64-v8a/libtmessages.49.so' 'lib/arm64-v8a/libtwidget.so' 'lib/arm64-v8a/libtgwsproxy.so' 'lib/arm64-v8a/libiosgramws.so' -d nat && mv nat/lib/arm64-v8a/*.so ~/.cache/prebuilt-native/arm64-v8a/)
bash $T/tools/setup_build_env.sh
if [ ! -d ~/.cache/repos/android/.git ]; then
  mkdir -p ~/.cache/repos/android && cd ~/.cache/repos/android && git init -q . && git remote add origin https://github.com/DrKLO/Telegram.git
  git fetch -q --depth 1 origin 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7 && git checkout -q FETCH_HEAD
fi
cd ~/.cache/repos/android && git submodule update --init --depth 1 TMessagesProj_Modules/media TMessagesProj_Modules/jlatexmath
bash $T/tools/apply_overlay.sh
# src-архив: research/langpacks — в zip-extra, чтобы следующий архив их не потерял
X=~/.cache/ws-offload/zip-extra; Z=$(ls -t $T/builds/*src*.zip | head -1)
if [ ! -d $X/research ]; then mkdir -p $X && cd $X && { unzip -qo "$Z" 'tg-ios2android/research/*' 'tg-ios2android/langpacks/*' || true; }; mkdir -p research; cp -a tg-ios2android/research/. research/; [ -d tg-ios2android/langpacks ] && mv tg-ios2android/langpacks .; rm -rf tg-ios2android; fi
echo RESTORE_DONE
