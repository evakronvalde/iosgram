#!/usr/bin/env bash
# #74 O6: локальная автосборка iOSgram (без GitHub, репозиторий не публикуется).
#
#   tools/autobuild.sh                 — одна сборка: APK + update.json в папку выдачи
#   tools/autobuild.sh --watch         — следить за исходниками и собирать после каждой правки
#                                        (сборка стартует, когда правок нет QUIET секунд)
#   tools/autobuild.sh --serve [PORT]  — раздать папку выдачи по локальной сети (http, порт 8765)
#   tools/autobuild.sh --watch --serve — и то, и другое
#
# Папка выдачи (OUT_DIR, по умолчанию ~/iosgram-updates):
#   iosgram-<версия>.apk    — последние KEEP сборок
#   latest.apk              — копия последней
#   update.json             — манифест для «Функции iOSgram → Обновление ПО»:
#                             {"version","url","notes","size","sha256"}; url относительный — приложение
#                             разрешает его от адреса манифеста.
# В приложении в «Обновление ПО» один раз вставить ссылку http://<IP-компьютера>:8765/update.json
# (скрипт печатает её при --serve). Телефон и компьютер — в одной Wi-Fi-сети; снаружи — через
# Tailscale/ZeroTier или любую синхронизируемую папку (Яндекс Диск, Google Drive, Syncthing) с прямой ссылкой.
#
# Переменные: OUT_DIR, PORT (8765), QUIET (60), KEEP (3), POLL (20), NOTES ("" → из ОТЧЁТ_<stage>.md).
set -u
T=~/tg-ios2android
REPO=~/.cache/repos/android
SRC=$REPO/TMessagesProj/src/main
OUT_DIR=${OUT_DIR:-$HOME/iosgram-updates}
PORT=${PORT:-8765}
QUIET=${QUIET:-60}
KEEP=${KEEP:-3}
POLL=${POLL:-20}
LOCK=/tmp/iosgram-autobuild.lock
STAMP=$OUT_DIR/.last-build-stamp

WATCH=0; SERVE=0
while [ $# -gt 0 ]; do
  case "$1" in
    --watch) WATCH=1 ;;
    --serve) SERVE=1; if [ "${2:-}" != "" ] && [[ "$2" =~ ^[0-9]+$ ]]; then PORT=$2; shift; fi ;;
    -h|--help) sed -n '2,24p' "$0"; exit 0 ;;
    *) echo "неизвестный ключ: $1"; exit 2 ;;
  esac
  shift
done
mkdir -p "$OUT_DIR"

stage() {
  grep -o 'STAGE = "[^"]*"' $SRC/java/org/telegram/ui/iosgram/IosgramConfig.java | head -1 | cut -d'"' -f2
}

lan_ip() {
  ip -4 route get 1.1.1.1 2>/dev/null | awk '{for(i=1;i<=NF;i++) if($i=="src"){print $(i+1); exit}}'
}

build_once() {
  exec 9>"$LOCK"
  if ! flock -n 9; then echo "[autobuild] сборка уже идёт"; return 1; fi
  local st ver log apk out size sha notes
  st=$(stage); ver="$st-$(date +%y%m%d-%H%M)"
  log=$OUT_DIR/build-$ver.log
  echo "[autobuild] $(date '+%F %T') сборка $ver → $log"
  touch "$STAMP.new"
  if ! bash $T/tools/build_apk.sh > "$log" 2>&1; then
    echo "[autobuild] ОШИБКА сборки, см. $log (хвост):"; tail -n 25 "$log"
    rm -f "$STAMP.new"; return 1
  fi
  apk=$(ls -t $T/builds/iOSgram-*-arm64.apk | head -1)
  [ -f "$apk" ] || { echo "[autobuild] нет $apk"; return 1; }
  out=$OUT_DIR/iosgram-$ver.apk
  cp "$apk" "$out"; cp "$apk" "$OUT_DIR/latest.apk"
  size=$(stat -c %s "$out"); sha=$(sha256sum "$out" | cut -d' ' -f1)
  notes=${NOTES:-}
  if [ -z "$notes" ] && [ -f "$T/ОТЧЁТ_$st.md" ]; then
    notes=$(grep -m 12 -E '^(- |\* |[0-9]+\. )' "$T/ОТЧЁТ_$st.md" | sed 's/^[-*] //' | head -c 1500)
  fi
  python3 - "$OUT_DIR/update.json" "$ver" "$(basename "$out")" "$notes" "$size" "$sha" <<'PY'
import json, sys
path, ver, url, notes, size, sha = sys.argv[1:7]
json.dump({"version": ver, "url": url, "notes": notes, "size": int(size), "sha256": sha},
          open(path, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
PY
  # старые сборки и логи
  ls -1t "$OUT_DIR"/iosgram-*.apk 2>/dev/null | tail -n +$((KEEP + 1)) | xargs -r rm -f
  ls -1t "$OUT_DIR"/build-*.log 2>/dev/null | tail -n +$((KEEP + 1)) | xargs -r rm -f
  mv -f "$STAMP.new" "$STAMP"
  echo "[autobuild] готово: $out ($((size / 1048576)) МБ), манифест update.json обновлён"
}

changed_since_stamp() {
  [ -f "$STAMP" ] || return 0
  [ -n "$(find $SRC/java $SRC/res $SRC/assets -newer "$STAMP" -type f -print -quit 2>/dev/null)" ]
}

newest_change_age() {
  local newest
  newest=$(find $SRC/java $SRC/res $SRC/assets -type f -newer "$STAMP" -printf '%T@\n' 2>/dev/null | sort -n | tail -1)
  [ -z "$newest" ] && { echo 999999; return; }
  echo $(( $(date +%s) - ${newest%.*} ))
}

if [ $SERVE = 1 ]; then
  python3 -m http.server "$PORT" --bind 0.0.0.0 --directory "$OUT_DIR" > /tmp/iosgram-serve.log 2>&1 &
  SERVE_PID=$!
  trap 'kill $SERVE_PID 2>/dev/null' EXIT
  echo "[autobuild] раздача: http://$(lan_ip):$PORT/update.json  (вставьте в «Обновление ПО»)"
fi

if [ $WATCH = 1 ]; then
  echo "[autobuild] слежу за $SRC (тишина $QUIET с, опрос $POLL с). Ctrl+C — выход."
  while true; do
    if changed_since_stamp && [ "$(newest_change_age)" -ge "$QUIET" ]; then
      build_once || true
    fi
    sleep "$POLL"
  done
else
  build_once
  if [ $SERVE = 1 ]; then echo "[autobuild] раздача работает, Ctrl+C — выход"; wait; fi
fi
