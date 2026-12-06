#!/usr/bin/env bash
# iOSgram Baseline Benchmark Suite for Samsung Galaxy A55 (SM-A556E, Android 16 / One UI 8)
# Package: org.telegram.messenger.iosui
# Usage:
#   ./a55_baseline.sh info                  # Collect device & APK info
#   ./a55_baseline.sh startup [runs]        # Cold + warm startup benchmark (default: 5 runs)
#   ./a55_baseline.sh soak [minutes] [auto] # Long memory + CPU + thermal + gfxinfo + net soak (default: 15 min)
#   ./a55_baseline.sh idle-start            # Reset batterystats before 2-8h overnight idle test (unplug cable after!)
#   ./a55_baseline.sh idle-end <dir>        # Collect overnight idle report into existing <dir>
#   ./a55_baseline.sh music [minutes]       # Background music + HLS + FGS soak (default: 20 min)
#   ./a55_baseline.sh full                  # Guided info + startup(5) + soak(15) + exit-info + summary
#
# Tip for REAL battery drain (mAh / %): connect via Wireless ADB and unplug USB cable!
#   adb pair IP:PAIR_PORT && adb connect IP:PORT

set -euo pipefail

PKG="org.telegram.messenger.iosui"
ACT="org.telegram.messenger.iosui/org.telegram.ui.LaunchActivity"
ADB="${ADB:-adb}"
TS="$(date +%Y%m%d_%H%M%S)"
OUT_ROOT="${OUT_ROOT:-./iosgram_bench}"

need_adb() {
  command -v "$ADB" >/dev/null 2>&1 || { echo "ERROR: adb not found in PATH (set ADB=/path/to/adb)" >&2; exit 1; }
  local state
  state="$("$ADB" get-state 2>/dev/null || true)"
  if [ "$state" != "device" ]; then
    echo "ERROR: No authorized ADB device (state='$state'). Run '$ADB devices' first." >&2
    exit 1
  fi
}

get_uid() {
  "$ADB" shell dumpsys package "$PKG" | tr -d '\r' | awk '/userId=|appId=/{for(i=1;i<=NF;i++) if($i~/^(userId|appId)=/){sub(/^(userId|appId)=/,"",$i); print $i; exit}}'
}

get_pid() {
  "$ADB" shell pidof -s "$PKG" 2>/dev/null | tr -d '\r' || true
}

get_ver() {
  "$ADB" shell dumpsys package "$PKG" | tr -d '\r' | awk '/versionCode=/{print $1; exit}' | sed 's/versionCode=//'
}

get_battery_kv() {
  "$ADB" shell dumpsys battery | tr -d '\r' | awk -F': ' -v k="$1" '$1 ~ k {print $2; exit}'
}

get_thermal_status() {
  "$ADB" shell dumpsys thermalservice 2>/dev/null | tr -d '\r' | awk -F': ' '/Thermal Status:/{print $2; exit}' || echo "N/A"
}

get_proc_cpu_pct() {
  local pid="$1"
  [ -z "$pid" ] && { echo "0"; return; }
  "$ADB" shell top -b -n 1 -p "$pid" 2>/dev/null | tr -d '\r' | awk -v p="$pid" '$1==p{print $9; exit}' || echo "0"
}

get_proc_threads() {
  local pid="$1"
  [ -z "$pid" ] && { echo "0"; return; }
  "$ADB" shell "grep -s '^Threads:' /proc/$pid/status" 2>/dev/null | tr -d '\r' | awk '{print $2}' || echo "N/A"
}

get_uid_net_bytes() {
  # Prints "rx_bytes tx_bytes" from /proc/net/xt_qtaguid or dumpsys netstats fallback
  local uid="$1"
  [ -z "$uid" ] && { echo "0 0"; return; }
  "$ADB" shell dumpsys netstats detail 2>/dev/null | tr -d '\r' | awk -v u="uid=$uid " '
    index($0, u) > 0 { in_uid=1; next }
    /ident=\[/ { in_uid=0 }
    in_uid && /rb=/ {
      for(i=1;i<=NF;i++){
        if($i~/^rb=/){sub(/^rb=/,"",$i); rx+=$i+0}
        if($i~/^tb=/){sub(/^tb=/,"",$i); tx+=$i+0}
      }
    }
    END { printf "%.0f %.0f\n", rx+0, tx+0 }
  '
}

parse_meminfo_csv_row() {
  local raw="$1"
  printf '%s\n' "$raw" | awk '
    /Java Heap:/    { jh=$3 }
    /Native Heap:/  { nh=$3 }
    /Code:/         { code=$2 }
    /Stack:/        { st=$2 }
    /Graphics:/     { gr=$2 }
    /Private Other:/{ po=$3 }
    /System:/       { sys=$2 }
    /TOTAL PSS:/    { pss=$3; rss=$6 }
    /TOTAL:/ && pss=="" { pss=$2; pdirty=$3 }
    /TOTAL SWAP PSS:/ { sw=$4 }
    /Views:/        { views=$2; vri=$4 }
    /AppContexts:/  { ctx=$2; act=$4 }
    /WebViews:/     { wv=$2 }
    /EGL mtrack/    { egl=$3 }
    /GL mtrack/     { gl=$3 }
    END {
      printf "%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s\n",
        (pss?pss:0),(rss?rss:0),(jh?jh:0),(nh?nh:0),(code?code:0),
        (gr?gr:0),(egl?egl:0),(gl?gl:0),(sw?sw:0),
        (views?views:0),(vri?vri:0),(act?act:0),(wv?wv:0)
    }
  '
}

collect_info() {
  local dir="$1"
  mkdir -p "$dir"
  local f="$dir/device_info.txt"
  {
    echo "=== Timestamp ==="
    date -u +"%Y-%m-%dT%H:%M:%SZ"
    echo "=== Device ==="
    echo "model: $("$ADB" shell getprop ro.product.model | tr -d '\r')"
    echo "manufacturer: $("$ADB" shell getprop ro.product.manufacturer | tr -d '\r')"
    echo "device: $("$ADB" shell getprop ro.product.device | tr -d '\r')"
    echo "soc/board: $("$ADB" shell getprop ro.hardware | tr -d '\r') / $("$ADB" shell getprop ro.board.platform | tr -d '\r')"
    echo "abi: $("$ADB" shell getprop ro.product.cpu.abi | tr -d '\r')"
    echo "android: $("$ADB" shell getprop ro.build.version.release | tr -d '\r') (SDK $("$ADB" shell getprop ro.build.version.sdk | tr -d '\r'))"
    echo "one_ui: $("$ADB" shell getprop ro.build.version.oneui | tr -d '\r')"
    echo "build: $("$ADB" shell getprop ro.build.display.id | tr -d '\r')"
    echo "page_size: $("$ADB" shell getconf PAGESIZE 2>/dev/null | tr -d '\r' || echo N/A)"
    echo "ram: $("$ADB" shell grep MemTotal /proc/meminfo | tr -d '\r')"
    echo "display: $("$ADB" shell wm size | tr -d '\r') | $("$ADB" shell wm density | tr -d '\r')"
    echo "refresh_rate_setting: min=$("$ADB" shell settings get system min_refresh_rate | tr -d '\r') peak=$("$ADB" shell settings get system peak_refresh_rate | tr -d '\r') mode=$("$ADB" shell settings get secure refresh_rate_mode | tr -d '\r')"
    echo "power_save: $("$ADB" shell settings get global low_power | tr -d '\r')"
    echo "=== Battery & Thermal (start) ==="
    echo "level: $(get_battery_kv 'level')%"
    echo "temp_decidegC: $(get_battery_kv 'temperature')"
    echo "usb_powered: $(get_battery_kv 'USB powered')"
    echo "thermal_status: $(get_thermal_status)"
    echo "=== Package ($PKG) ==="
    "$ADB" shell dumpsys package "$PKG" | tr -d '\r' | grep -E 'versionCode=|versionName=|userId=|appId=|targetSdk=|minSdk=|firstInstallTime=|lastUpdateTime=|codePath=' | head -n 15
    echo "=== ART Compile Status ==="
    "$ADB" shell dumpsys package "$PKG" | tr -d '\r' | grep -A3 -E 'Dexopt state:|arm64:' | head -n 12 || true
  } > "$f"
  echo "[OK] Saved $f"
}

run_startup() {
  local dir="$1"
  local runs="${2:-5}"
  mkdir -p "$dir"
  local csv="$dir/startup.csv"
  echo "mode,run,wait_time_ms,total_time_ms,launch_state" > "$csv"
  echo ">>> Running $runs COLD starts (do not touch phone for ~45s)..."
  for i in $(seq 1 "$runs"); do
    "$ADB" shell am force-stop "$PKG"
    sleep 3
    local out wait_ms total_ms lstate
    out="$("$ADB" shell am start -W -n "$ACT" | tr -d '\r')"
    wait_ms="$(printf '%s\n' "$out" | awk '/WaitTime:/{print $2}')"
    total_ms="$(printf '%s\n' "$out" | awk '/TotalTime:/{print $2}')"
    lstate="$(printf '%s\n' "$out" | awk '/LaunchState:/{print $2}')"
    echo "cold,$i,${wait_ms:-0},${total_ms:-0},${lstate:-UNKNOWN}" | tee -a "$csv"
    sleep 2
  done

  echo ">>> Running $runs WARM starts..."
  for i in $(seq 1 "$runs"); do
    "$ADB" shell input keyevent 3
    sleep 2
    local out wait_ms total_ms lstate
    out="$("$ADB" shell am start -W -n "$ACT" | tr -d '\r')"
    wait_ms="$(printf '%s\n' "$out" | awk '/WaitTime:/{print $2}')"
    total_ms="$(printf '%s\n' "$out" | awk '/TotalTime:/{print $2}')"
    lstate="$(printf '%s\n' "$out" | awk '/LaunchState:/{print $2}')"
    echo "warm,$i,${wait_ms:-0},${total_ms:-0},${lstate:-UNKNOWN}" | tee -a "$csv"
    sleep 1
  done

  awk -F, '
    NR>1 && $1=="cold" { c[++nc]=$4; cs+=$4 }
    NR>1 && $1=="warm" { w[++nw]=$4; ws+=$4 }
    END {
      if(nc>0) printf "Cold TotalTime avg: %.1f ms (n=%d)\n", cs/nc, nc;
      if(nw>0) printf "Warm TotalTime avg: %.1f ms (n=%d)\n", ws/nw, nw;
    }
  ' "$csv" | tee "$dir/startup_summary.txt"
}

run_soak() {
  local dir="$1"
  local minutes="${2:-15}"
  local auto="${3:-manual}"
  local interval=60
  mkdir -p "$dir"

  local uid
  uid="$(get_uid)"
  echo ">>> Starting ${minutes}-minute SOAK test (mode=$auto, pkg=$PKG, uid=$uid)"
  echo "    Recommended actions during manual soak:"
  echo "    - Min 0-3: Fast 120Hz scroll in chat list (folders, stories, top header blur)"
  echo "    - Min 3-6: Open 5 heavy media chats, scroll up/down, open PhotoViewer & ActionSheets"
  echo "    - Min 6-9: Switch all tabs (Chats/Contacts/Music/Saved/News/Settings/MiniApp)"
  echo "    - Min 9-11: Toggle Light/Dark theme x2 + lock/unlock screen x2 (check Liquid Glass recovery!)"
  echo "    - Min 11-13: Toggle Lite Mode (Liquid Glass off -> on) in Power Saving"
  echo "    - Min 13-15: Open Profile V2, music search, return to chat list"

  "$ADB" shell dumpsys batterystats --reset >/dev/null 2>&1 || true
  "$ADB" shell dumpsys gfxinfo "$PKG" reset >/dev/null 2>&1 || true
  "$ADB" logcat -c >/dev/null 2>&1 || true

  local bat_start temp_start
  bat_start="$(get_battery_kv 'level')"
  temp_start="$(get_battery_kv 'temperature')"
  read -r rx0 tx0 <<< "$(get_uid_net_bytes "$uid")"

  local csv="$dir/soak_samples.csv"
  echo "minute,utc,pid,cpu_pct,threads,bat_pct,bat_temp_c,thermal,pss_kb,rss_kb,java_kb,native_kb,code_kb,graphics_kb,egl_kb,gl_kb,swap_pss_kb,views,viewroots,activities,webviews,net_rx_kb_delta,net_tx_kb_delta" > "$csv"

  # Screen dimensions for optional --auto scroll
  local sw=1080 sh=2340
  if [ "$auto" = "auto" ]; then
    local wh
    wh="$("$ADB" shell wm size | tr -d '\r' | awk '/Physical size:/{print $3; exit}')"
    sw="${wh%x*}"; sh="${wh#*x}"
  fi

  for m in $(seq 0 "$minutes"); do
    local utc pid cpu thr bat temp_raw temp_c therm mem_raw mem_row rx tx drx dtx
    utc="$(date -u +%H:%M:%S)"
    pid="$(get_pid)"
    cpu="$(get_proc_cpu_pct "$pid")"
    thr="$(get_proc_threads "$pid")"
    bat="$(get_battery_kv 'level')"
    temp_raw="$(get_battery_kv 'temperature')"
    temp_c="$(awk -v t="${temp_raw:-0}" 'BEGIN{printf "%.1f", t/10.0}')"
    therm="$(get_thermal_status)"
    if [ -n "$pid" ]; then
      mem_raw="$("$ADB" shell dumpsys meminfo "$PKG" | tr -d '\r')"
      mem_row="$(parse_meminfo_csv_row "$mem_raw")"
    else
      mem_row="0,0,0,0,0,0,0,0,0,0,0,0,0"
    fi
    read -r rx tx <<< "$(get_uid_net_bytes "$uid")"
    drx="$(( (rx - rx0) / 1024 ))"
    dtx="$(( (tx - tx0) / 1024 ))"
    echo "$m,$utc,${pid:-0},${cpu:-0},${thr:-0},${bat:-0},$temp_c,${therm:-N/A},$mem_row,$drx,$dtx" >> "$csv"
    printf "[%2d/%d min] PID=%s CPU=%s%% THR=%s BAT=%s%% TEMP=%sC PSS=%sKB NET=+%s/-%sKB\n" \
      "$m" "$minutes" "${pid:-dead}" "${cpu:-0}" "${thr:-0}" "${bat:-?}" "$temp_c" "$(echo "$mem_row" | cut -d, -f1)" "$drx" "$dtx"

    if [ "$m" -lt "$minutes" ]; then
      if [ "$auto" = "auto" ]; then
        local x=$((sw / 2)) y1=$((sh * 72 / 100)) y2=$((sh * 28 / 100))
        for _ in $(seq 1 12); do
          "$ADB" shell input swipe "$x" "$y1" "$x" "$y2" 220
          sleep 2
        done
        for _ in $(seq 1 12); do
          "$ADB" shell input swipe "$x" "$y2" "$x" "$y1" 220
          sleep 2
        done
        sleep 12
      else
        sleep "$interval"
      fi
    fi
  done

  echo ">>> Capturing final gfxinfo & trimMemory recovery..."
  "$ADB" shell dumpsys gfxinfo "$PKG" > "$dir/gfxinfo_full.txt" 2>&1 || true
  "$ADB" shell dumpsys meminfo "$PKG" > "$dir/meminfo_before_trim.txt" 2>&1 || true

  "$ADB" shell input keyevent 3
  sleep 3
  "$ADB" shell am send-trim-memory "$PKG" RUNNING_LOW >/dev/null 2>&1 || true
  sleep 5
  "$ADB" shell dumpsys meminfo "$PKG" > "$dir/meminfo_after_running_low.txt" 2>&1 || true
  "$ADB" shell am send-trim-memory "$PKG" COMPLETE >/dev/null 2>&1 || true
  sleep 5
  "$ADB" shell dumpsys meminfo "$PKG" > "$dir/meminfo_after_complete.txt" 2>&1 || true

  "$ADB" shell dumpsys batterystats "$PKG" > "$dir/batterystats_soak.txt" 2>&1 || true
  "$ADB" shell dumpsys activity exit-info "$PKG" > "$dir/exit_info.txt" 2>&1 || true
  "$ADB" logcat -d -v time '*:E' | grep -iE "telegram|iosgram|AndroidRuntime|FATAL|ExoPlayer|Media3|wsproxy|vosk|ForegroundService" > "$dir/logcat_errors.txt" || true

  local bat_end temp_end
  bat_end="$(get_battery_kv 'level')"
  temp_end="$(get_battery_kv 'temperature')"
  {
    echo "# iOSgram Soak Summary ($(date -u +"%Y-%m-%d %H:%M UTC"))"
    echo "- versionCode: $(get_ver)"
    echo "- duration_min: $minutes (mode=$auto)"
    echo "- usb_powered: $(get_battery_kv 'USB powered') (NOTE: for true battery %, run over Wireless ADB unplugged!)"
    echo "- battery: ${bat_start}% -> ${bat_end}% (delta $((bat_end - bat_start))%)"
    echo "- temp: $(awk -v a="${temp_start:-0}" -v b="${temp_end:-0}" 'BEGIN{printf "%.1fC -> %.1fC", a/10, b/10}')"
    echo ""
    echo "## Frame Timing (gfxinfo)"
    grep -E 'Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile|Missed Vsync|High input latency|Slow UI thread|Slow bitmap|Slow issue draw' "$dir/gfxinfo_full.txt" | head -n 16 || true
    echo ""
    echo "## Memory (PSS KB)"
    awk -F, 'NR==2{first=$9;min=$9;max=$9;s=$9;last=$9} NR>2{if($9<min)min=$9; if($9>max)max=$9; s+=$9; last=$9} END{if(NR>1) printf "- start=%s | min=%s | max=%s | end=%s | avg=%.0f KB\n", first, min, max, last, s/(NR-1)}' "$csv"
    echo "- before trim:      $(grep -m1 'TOTAL PSS:' "$dir/meminfo_before_trim.txt" | tr -d '\r' || true)"
    echo "- after RUN_LOW:    $(grep -m1 'TOTAL PSS:' "$dir/meminfo_after_running_low.txt" | tr -d '\r' || true)"
    echo "- after COMPLETE:   $(grep -m1 'TOTAL PSS:' "$dir/meminfo_after_complete.txt" | tr -d '\r' || true)"
    echo ""
    echo "## Errors in logcat"
    echo "- matching error lines: $(wc -l < "$dir/logcat_errors.txt")"
  } | tee "$dir/summary.md"
  echo "[OK] Soak report saved to: $dir"
}

run_idle_start() {
  local ver dir
  ver="$(get_ver)"
  dir="$OUT_ROOT/idle_${ver}_${TS}"
  mkdir -p "$dir"
  collect_info "$dir"
  "$ADB" shell dumpsys batterystats --reset >/dev/null 2>&1 || true
  "$ADB" shell dumpsys batterystats --enable full-wake-history >/dev/null 2>&1 || true
  local uid
  uid="$(get_uid)"
  read -r rx0 tx0 <<< "$(get_uid_net_bytes "$uid")"
  {
    echo "start_epoch=$(date +%s)"
    echo "start_utc=$(date -u +%Y-%m-%dT%H:%M:%SZ)"
    echo "start_bat=$(get_battery_kv 'level')"
    echo "start_temp=$(get_battery_kv 'temperature')"
    echo "uid=$uid"
    echo "rx0=$rx0"
    echo "tx0=$tx0"
  } > "$dir/idle_state.env"
  "$ADB" shell input keyevent 3
  echo "============================================================"
  echo "[OK] Idle baseline armed in: $dir"
  echo "1) NOW UNPLUG USB CABLE (or disconnect charger)."
  echo "2) Turn screen OFF and leave phone untouched for 2-8 hours."
  echo "3) Reconnect ADB and run:"
  echo "   $0 idle-end \"$dir\""
  echo "============================================================"
}

run_idle_end() {
  local dir="$1"
  [ -f "$dir/idle_state.env" ] || { echo "ERROR: $dir/idle_state.env not found" >&2; exit 1; }
  # shellcheck disable=SC1090
  source "$dir/idle_state.env"
  local end_epoch end_bat end_temp dur_min rx1 tx1
  end_epoch="$(date +%s)"
  dur_min="$(( (end_epoch - start_epoch) / 60 ))"
  end_bat="$(get_battery_kv 'level')"
  end_temp="$(get_battery_kv 'temperature')"
  read -r rx1 tx1 <<< "$(get_uid_net_bytes "$uid")"

  "$ADB" shell dumpsys batterystats --charged "$PKG" > "$dir/batterystats_idle.txt" 2>&1 || \
    "$ADB" shell dumpsys batterystats "$PKG" > "$dir/batterystats_idle.txt" 2>&1 || true
  "$ADB" shell dumpsys alarm | tr -d '\r' | grep -i -C 2 "$PKG" > "$dir/alarms_idle.txt" || true
  "$ADB" shell dumpsys jobscheduler | tr -d '\r' | grep -i -C 2 "$PKG" > "$dir/jobs_idle.txt" || true
  "$ADB" shell dumpsys procstats --hours 8 "$PKG" > "$dir/procstats_idle.txt" 2>&1 || true
  "$ADB" shell dumpsys activity exit-info "$PKG" > "$dir/exit_info_idle.txt" 2>&1 || true

  {
    echo "# iOSgram Overnight / Idle Baseline Summary"
    echo "- period: $start_utc -> $(date -u +%Y-%m-%dT%H:%M:%SZ) (${dur_min} min)"
    echo "- battery: ${start_bat}% -> ${end_bat}% (delta $((end_bat - start_bat))%, $(awk -v s="$start_bat" -v e="$end_bat" -v m="$dur_min" 'BEGIN{printf "%.2f", (m>0 ? (s-e)/(m/60.0) : 0)}') %/hour)"
    echo "- net delta (UID $uid): RX +$(( (rx1 - rx0)/1024 )) KB | TX +$(( (tx1 - tx0)/1024 )) KB"
    echo ""
    echo "## Batterystats excerpt"
    grep -E 'Total cpu time|Wake lock|Foreground|Mobile network|Wi-Fi network|Job |Alarm|Estimated power|Computed drain|Actual drain' "$dir/batterystats_idle.txt" | head -n 40 || true
  } | tee "$dir/idle_summary.md"
  echo "[OK] Idle report saved to: $dir/idle_summary.md"
}

cmd="${1:-help}"
case "$cmd" in
  info)
    need_adb
    dir="$OUT_ROOT/info_$(get_ver)_$TS"
    collect_info "$dir"
    cat "$dir/device_info.txt"
    ;;
  startup)
    need_adb
    dir="$OUT_ROOT/startup_$(get_ver)_$TS"
    collect_info "$dir"
    run_startup "$dir" "${2:-5}"
    ;;
  soak)
    need_adb
    dir="$OUT_ROOT/soak_$(get_ver)_$TS"
    collect_info "$dir"
    run_soak "$dir" "${2:-15}" "${3:-manual}"
    ;;
  music)
    need_adb
    dir="$OUT_ROOT/music_$(get_ver)_$TS"
    collect_info "$dir"
    echo ">>> Start music playback (progressive + HLS), test 5 quick skips, then lock screen."
    run_soak "$dir" "${2:-20}" manual
    ;;
  idle-start)
    need_adb
    run_idle_start
    ;;
  idle-end)
    need_adb
    [ -n "${2:-}" ] || { echo "Usage: $0 idle-end <idle_dir>" >&2; exit 1; }
    run_idle_end "$2"
    ;;
  full)
    need_adb
    dir="$OUT_ROOT/baseline_$(get_ver)_$TS"
    collect_info "$dir"
    run_startup "$dir" 5
    run_soak "$dir" 15 manual
    ;;
  *)
    sed -n '2,15p' "$0"
    ;;
esac
