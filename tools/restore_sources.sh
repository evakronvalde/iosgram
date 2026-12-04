#!/usr/bin/env bash
# Восстанавливает рабочее окружение проекта TG iOS -> Android.
# Большие репозитории и APK лежат в ~/.cache (не входит в снапшот workspace),
# поэтому в начале каждого этапа запускать:  bash ~/tg-ios2android/tools/restore_sources.sh
set -e
R=~/.cache/repos; T=~/.cache/tools; A=~/.cache/apk
mkdir -p "$R" "$T" "$A"

# --- Исходники (зафиксированные коммиты этапа 1, 2026-11-23) ---
clone() { # dir url branch commit
  if [ ! -d "$R/$1/.git" ]; then git clone --depth 1 --branch "$3" --single-branch "$2" "$R/$1"; fi
  echo "$1 @ $(git -C "$R/$1" rev-parse --short HEAD) (expected $4)"
}
clone ios          https://github.com/TelegramMessenger/Telegram-iOS.git master 4334a025cf   # release-13.5 == master HEAD
clone android      https://github.com/DrKLO/Telegram.git                 master 378037ad3c   # 13.4.0 (7371)
# clone android-dev2 https://github.com/DrKLO/Telegram.git                 dev2   80aa0d7699   # "Redesign WIP" (12.2.10), исторический
# сабмодули Android (media3, tgcalls, abseil, libyuv, opus, twidget…) — нужны для сборки APK
( cd ~/.cache/repos/android && git submodule update --init --recursive --depth 1 --jobs 4 )
# среда сборки + применение overlay: tools/setup_build_env.sh, tools/apply_overlay.sh, tools/build_apk.sh

# --- Android Beta APK 13.3.0 (7341) с APKMirror ---
APK="$A/telegram-beta-13.3.0-7341.apk"
if [ ! -s "$APK" ]; then
  UA="Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36"
  B=https://www.apkmirror.com
  P=/apk/telegram-fz-llc/telegram-beta/telegram-beta-13-3-0-release/telegram-beta-13-3-0-2-android-apk-download
  CJ=$(mktemp)
  K=$(curl -sL -A "$UA" -c $CJ -b $CJ "$B$P/" | grep -o 'download/?key=[0-9a-f]*' | head -1)
  L=$(curl -sL -A "$UA" -c $CJ -b $CJ -e "$B$P/" "$B$P/$K" | grep -o 'href="[^"]*download.php?[^"]*"' | head -1 | sed 's/href="//;s/"$//;s/&amp;/\&/g')
  curl -sL -A "$UA" -c $CJ -b $CJ -e "$B$P/" "$B$L" -o "$APK"
fi
ls -la "$APK"

# --- Инструменты ---
[ -x "$T/jadx/bin/jadx" ] || { curl -sL https://github.com/skylot/jadx/releases/download/v1.5.7/jadx-1.5.7.zip -o $T/jadx.zip && unzip -q -o $T/jadx.zip -d $T/jadx; }
[ -x "$T/ffmpeg" ] || { curl -sL https://johnvansickle.com/ffmpeg/releases/ffmpeg-release-amd64-static.tar.xz -o $T/ff.tar.xz && tar xf $T/ff.tar.xz -C $T && cp $T/ffmpeg-*-static/ff{mpeg,probe} $T/; }
python3 -c "import pymupdf" 2>/dev/null || pip install -q pymupdf
echo "OK"
