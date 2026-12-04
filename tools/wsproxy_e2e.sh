#!/bin/bash
# #79: end-to-end test of the tg-ws-proxy Go core on Linux, playing the Telegram client (obfuscated2 + req_pq_multi).
#   bash tools/wsproxy_e2e.sh cf|worker DOMAIN|warp CONF [extra env: IOSGRAM_DC=4 IOSGRAM_MEDIA=1 IOSGRAM_ROUNDS=5 IOSGRAM_GAP=4 IOSGRAM_PAD=40 IOSGRAM_ACK=1 IOSGRAM_POOL=8]
set -e
EXT=~/.cache/ext/regstar/native/tgwsproxy
[ -d $EXT ] || git clone --depth 1 https://github.com/Regstar2/tg-ws-proxy-android ~/.cache/ext/regstar
cp ~/tg-ios2android/tools/wsproxy_e2e/iosgram_e2e_test.go $EXT/
export PATH=~/.cache/go/bin:$PATH GOPATH=~/.cache/gopath GOMODCACHE=~/.cache/gopath/mod GOCACHE=~/.cache/gocache GOTOOLCHAIN=local GOFLAGS=-mod=mod
BASE='@connection_mode=auto,@cfproxy=1,@cfproxy_priority=0,@cfproxy_only=0,@cfproxy_no_tls=1'
case "$1" in
  cf) CFG="$BASE,@route_order=cf_proxy_ws,@route_cf_proxy_ws=1,@preferred_route=cf_proxy_ws,@route_fallback=0,@worker_enabled=0";;
  worker) CFG="$BASE,@route_order=worker_ws,@route_worker_ws=1,@preferred_route=worker_ws,@route_fallback=0,@worker_enabled=1,@worker_transport=chunk_relay,@worker_domain=$2,@worker_destination_mode=preserve_original_dst";;
  warp) CFG="$BASE,@route_order=awg_warp,@route_awg_warp=1,@preferred_route=awg_warp,@route_fallback=0,@awg_warp_config_path=$2,@worker_enabled=0"; export IOSGRAM_AWG=$2;;
  *) echo "usage: $0 cf|worker DOMAIN|warp CONF"; exit 1;;
esac
cd $EXT && IOSGRAM_CFG="$CFG,@auto_strategy=balanced" go test -run TestIosgramE2E -count=1 -v . 2>&1 | grep -E "OK resPQ|ALL|NO RESPONSE|unexpected|bad length|FAIL|status:|AWG/WARP connect"
