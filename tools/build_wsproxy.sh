#!/usr/bin/env bash
# Build the Go WS proxy and its JNI bridge for arm64-v8a.
set -euo pipefail

PROJECT=${IOSGRAM_PROJECT_DIR:-$HOME/tg-ios2android}
EXT=${IOSGRAM_PROXY_SOURCE_DIR:-$HOME/.cache/ext/regstar}
NATIVE=${IOSGRAM_NATIVE_DIR:-$HOME/.cache/prebuilt-native}
CACHE=$HOME/.cache
REPO_URL=https://github.com/Regstar2/tg-ws-proxy-android.git

if [ ! -d "$EXT/.git" ]; then
  mkdir -p "$(dirname "$EXT")"
  git clone --depth 1 "$REPO_URL" "$EXT"
fi
if [ -n "${IOSGRAM_PROXY_COMMIT:-}" ]; then
  git -C "$EXT" fetch --depth 1 origin "$IOSGRAM_PROXY_COMMIT"
  git -C "$EXT" checkout --detach "$IOSGRAM_PROXY_COMMIT"
fi

GO_BIN=${IOSGRAM_GO_BIN:-$(command -v go || true)}
if [ -z "$GO_BIN" ]; then
  GO_BIN="$CACHE/go/bin/go"
  if [ ! -x "$GO_BIN" ]; then
    VERSION=$(curl -fsSL 'https://go.dev/dl/?mode=json' | python3 -c "import json,sys; print([f['filename'] for r in json.load(sys.stdin) for f in r['files'] if f['os']=='linux' and f['arch']=='amd64' and f['kind']=='archive'][0])")
    curl -fsSL -o "$CACHE/go.tgz" "https://go.dev/dl/$VERSION"
    mkdir -p "$CACHE/go"
    tar xzf "$CACHE/go.tgz" -C "$CACHE"
    rm "$CACHE/go.tgz"
  fi
fi

export GOPATH=${GOPATH:-$CACHE/gopath}
export GOMODCACHE=${GOMODCACHE:-$GOPATH/mod}
export GOCACHE=${GOCACHE:-$CACHE/gocache}
export GOTOOLCHAIN=local
NDK=${ANDROID_NDK_HOME:?ANDROID_NDK_HOME must be set}
CC="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android26-clang"
OUT="$NATIVE/arm64-v8a"
mkdir -p "$OUT"

cd "$EXT/native/tgwsproxy"
git checkout -- mtproxyfrontend/runtime.go mtproxyfrontend/session.go mtproto_worker_route.go mtproto_awg_route.go 2>/dev/null || true
python3 - <<'PY'
with open("mtproto_worker_route.go", "r") as f:
    mw = f.read()
old_loop_top = """\tvar lastErr error
\tvar lastReason string
\tfor i := 0; i < maxAttempts; i++ {"""
new_loop_top = """\tvar lastErr error
\tvar lastReason string
\tfor i := 0; i < maxAttempts; i++ {
\t\tif candidates[i].Transport == workerTransportChunkRelay && workerChunkRelayIncompatible(candidates[i].Domain) {
\t\t\tfor j := i + 1; j < maxAttempts; j++ {
\t\t\t\tif candidates[j].Domain == candidates[i].Domain && candidates[j].Transport == workerTransportLegacyWebSocket {
\t\t\t\t\tgoto skipIncompatibleChunkRelay
\t\t\t\t}
\t\t\t}
\t\t}
\t\tgoto runWorkerCandidate
\tskipIncompatibleChunkRelay:
\t\tcontinue
\trunWorkerCandidate:"""
assert old_loop_top in mw, "mtproto_worker_route loop top not found"

old_err_block = """\t\tif err != nil {
\t\t\tlastErr = err
\t\t\tlastReason = classifyWorkerConnectFailure(err)"""
new_err_block = """\t\tif err != nil {
\t\t\tlastErr = err
\t\t\tlastReason = classifyWorkerConnectFailure(err)
\t\t\tif transport == workerTransportChunkRelay && isChunkRelayProtocolIncompatible(err) {
\t\t\t\tmarkWorkerChunkRelayIncompatible(candidate.Domain)
\t\t\t\tlastReason = "worker_protocol_incompatible"
\t\t\t}"""
assert old_err_block in mw, "mtproto_worker_route err block not found"

old_success_block = """\t\tif logInfo != nil {
\t\t\tlogInfo.Printf("MTProto Worker connected session_id=%s worker_transport=%s worker_host=%s worker_dst=%s", sessionID, transport, candidate.Domain, target)
\t\t}"""
new_success_block = """\t\tif transport == workerTransportChunkRelay {
\t\t\tclearWorkerChunkRelayIncompatible(candidate.Domain)
\t\t}
\t\tif logInfo != nil {
\t\t\tlogInfo.Printf("MTProto Worker connected session_id=%s worker_transport=%s worker_host=%s worker_dst=%s", sessionID, transport, candidate.Domain, target)
\t\t}"""
assert old_success_block in mw, "mtproto_worker_route success block not found"

mw = mw.replace(old_loop_top, new_loop_top, 1).replace(old_err_block, new_err_block, 1).replace(old_success_block, new_success_block, 1)
with open("mtproto_worker_route.go", "w") as f:
    f.write(mw)

# NOTE (Phase 7): keep upstream mtproxyfrontend/session.go (chainStreams) and runtime.go (copyTransformed)
# fresh-slice copies intact — reusing a sync.Pool slice across gvisor netstack (AWG/WARP) or async
# HTTP chunk_relay writes can race and corrupt AES-CTR cipherstreams, producing down_bytes=0 stalls.
# Instead, hook AWG/WARP duplex-blackhole cooldown in mtproto_awg_route.go so mode=warp cleanly fails
# over to cf_worker_ws / cf_proxy_ws / direct_ws when WARP connects TCP but receives 0 app bytes.
with open("mtproto_awg_route.go", "r") as f:
    awg = f.read()
old_awg_connect = """\tresult := mtproxyfrontend.OutboundResult{
\t\tSelectedBackend: mtProtoAWGWarpBackend,
\t\tFallbackUsed:    false,
\t}"""
new_awg_connect = """\tresult := mtproxyfrontend.OutboundResult{
\t\tSelectedBackend: mtProtoAWGWarpBackend,
\t\tFallbackUsed:    false,
\t}
\tif awgWarpInBlackholeCooldown() {
\t\tresult.Reason = "awg_warp_duplex_cooldown"
\t\tresult.Err = fmt.Errorf("AWG/WARP temporarily skipped after repeated zero-downlink sessions")
\t\treturn nil, result
\t}"""
assert old_awg_connect in awg, "mtproto_awg_route Connect header not found"
old_awg_conn = """type mtProtoAWGWarpDiagnosticsConn struct {
\tnet.Conn
\trequest     mtproxyfrontend.OutboundRequest
\tinnerTarget string
\tonce        sync.Once
}

func (c *mtProtoAWGWarpDiagnosticsConn) Close() error {
\terr := c.Conn.Close()
\tc.once.Do(func() {
\t\tlogMtProtoAWGWarpDiagnostics("closed", c.request, c.innerTarget)
\t})
\treturn err
}"""
new_awg_conn = """type mtProtoAWGWarpDiagnosticsConn struct {
\tnet.Conn
\trequest     mtproxyfrontend.OutboundRequest
\tinnerTarget string
\topenedAt    time.Time
\tupBytes     int64
\tdownBytes   int64
\tmu          sync.Mutex
\tonce        sync.Once
}

func (c *mtProtoAWGWarpDiagnosticsConn) Read(p []byte) (int, error) {
\tn, err := c.Conn.Read(p)
\tif n > 0 {
\t\tc.mu.Lock()
\t\tc.downBytes += int64(n)
\t\tc.mu.Unlock()
\t\tnoteAwgWarpDownlinkOK()
\t}
\treturn n, err
}

func (c *mtProtoAWGWarpDiagnosticsConn) Write(p []byte) (int, error) {
\tn, err := c.Conn.Write(p)
\tif n > 0 {
\t\tc.mu.Lock()
\t\tc.upBytes += int64(n)
\t\tc.mu.Unlock()
\t}
\treturn n, err
}

func (c *mtProtoAWGWarpDiagnosticsConn) Close() error {
\terr := c.Conn.Close()
\tc.once.Do(func() {
\t\tc.mu.Lock()
\t\tup, dn := c.upBytes, c.downBytes
\t\topened := c.openedAt
\t\tc.mu.Unlock()
\t\tif dn == 0 && up > 0 && !opened.IsZero() && time.Since(opened) >= 4*time.Second {
\t\t\tnoteAwgWarpZeroDownlink(c.innerTarget, up, time.Since(opened))
\t\t}
\t\tlogMtProtoAWGWarpDiagnostics("closed", c.request, c.innerTarget)
\t})
\treturn err
}"""
assert old_awg_conn in awg, "mtproto_awg_route DiagnosticsConn not found"
old_awg_ret = """\treturn &mtProtoAWGWarpDiagnosticsConn{
\t\tConn:        conn,
\t\trequest:     request,
\t\tinnerTarget: address,
\t}, result"""
new_awg_ret = """\treturn &mtProtoAWGWarpDiagnosticsConn{
\t\tConn:        conn,
\t\trequest:     request,
\t\tinnerTarget: address,
\t\topenedAt:    time.Now(),
\t}, result"""
assert old_awg_ret in awg, "mtproto_awg_route return not found"
awg = awg.replace(old_awg_connect, new_awg_connect, 1).replace(old_awg_conn, new_awg_conn, 1).replace(old_awg_ret, new_awg_ret, 1)
with open("mtproto_awg_route.go", "w") as f:
    f.write(awg)
PY
cat > memlimit_iosgram.go <<'EOF'
package main

import (
	"runtime/debug"
	"strings"
	"sync"
	"time"
)

func init() {
	// Give Go GC comfortable headroom (48 MiB / GOGC=100) so bridge bursts don't spin GC CPU.
	debug.SetMemoryLimit(48 << 20)
	debug.SetGCPercent(100)
}

var chunkRelayIncompatibleDomains = struct {
	sync.Mutex
	until map[string]time.Time
}{until: make(map[string]time.Time)}

func workerChunkRelayIncompatible(domain string) bool {
	key := workerCircuitKey(domain)
	if key == "" {
		return false
	}
	now := time.Now()
	chunkRelayIncompatibleDomains.Lock()
	defer chunkRelayIncompatibleDomains.Unlock()
	exp, ok := chunkRelayIncompatibleDomains.until[key]
	if !ok {
		return false
	}
	if !now.Before(exp) {
		delete(chunkRelayIncompatibleDomains.until, key)
		return false
	}
	return true
}

func markWorkerChunkRelayIncompatible(domain string) {
	key := workerCircuitKey(domain)
	if key == "" {
		return
	}
	chunkRelayIncompatibleDomains.Lock()
	chunkRelayIncompatibleDomains.until[key] = time.Now().Add(30 * time.Minute)
	chunkRelayIncompatibleDomains.Unlock()
	if logInfo != nil {
		logInfo.Printf("Worker chunk_relay incompatible on domain=%s; caching legacy_websocket preference for 30m", key)
	}
}

func clearWorkerChunkRelayIncompatible(domain string) {
	key := workerCircuitKey(domain)
	if key == "" {
		return
	}
	chunkRelayIncompatibleDomains.Lock()
	delete(chunkRelayIncompatibleDomains.until, key)
	chunkRelayIncompatibleDomains.Unlock()
}

func isChunkRelayProtocolIncompatible(err error) bool {
	if err == nil {
		return false
	}
	if status, _, ok := chunkRelayHTTPErrorDetails(err); ok {
		return status == 400 || status == 403 || status == 404 || status == 405 || status == 426 || status == 200
	}
	msg := strings.ToLower(err.Error())
	return strings.Contains(msg, "missing relay revision") ||
		strings.Contains(msg, "open chunk relay: http 200") ||
		strings.Contains(msg, "open chunk relay: http 400") ||
		strings.Contains(msg, "open chunk relay: http 404") ||
		strings.Contains(msg, "open chunk relay: http 405") ||
		strings.Contains(msg, "open chunk relay: http 426")
}

// Phase 7: AWG/WARP duplex-blackhole tracker.
// If the WARP inner TCP handshake to Telegram succeeds but zero downlink bytes arrive across
// 3 consecutive sessions (>= 4 s each), place awg_warp in a 90 s cooldown so mode=warp cleanly
// falls over to cf_worker_ws / cf_proxy_ws / direct_ws instead of looping forever at down_bytes=0.
var awgWarpBlackhole = struct {
	sync.Mutex
	zeroStreak int
	until      time.Time
}{}

func awgWarpInBlackholeCooldown() bool {
	now := time.Now()
	awgWarpBlackhole.Lock()
	defer awgWarpBlackhole.Unlock()
	if awgWarpBlackhole.until.IsZero() {
		return false
	}
	if !now.Before(awgWarpBlackhole.until) {
		awgWarpBlackhole.until = time.Time{}
		awgWarpBlackhole.zeroStreak = 0
		return false
	}
	return true
}

func noteAwgWarpDownlinkOK() {
	awgWarpBlackhole.Lock()
	awgWarpBlackhole.zeroStreak = 0
	awgWarpBlackhole.until = time.Time{}
	awgWarpBlackhole.Unlock()
}

func noteAwgWarpZeroDownlink(target string, upBytes int64, dur time.Duration) {
	awgWarpBlackhole.Lock()
	awgWarpBlackhole.zeroStreak++
	streak := awgWarpBlackhole.zeroStreak
	triggered := false
	if streak >= 3 && time.Now().After(awgWarpBlackhole.until) {
		awgWarpBlackhole.until = time.Now().Add(90 * time.Second)
		triggered = true
	}
	awgWarpBlackhole.Unlock()
	if triggered && logInfo != nil {
		logInfo.Printf("AWG/WARP duplex blackhole detected (streak=%d target=%s up_bytes=%d dur_ms=%d); cooling down awg_warp for 90s to allow fallback", streak, target, upBytes, dur.Milliseconds())
	}
}
EOF
GOOS=android GOARCH=arm64 CGO_ENABLED=1 CC="$CC" "$GO_BIN" build -buildmode=c-shared -trimpath -ldflags "-s -w -extldflags=-Wl,-z,max-page-size=16384" -o "$OUT/libtgwsproxy.so" .
rm -f "$OUT/libtgwsproxy.h"
"$CC" -shared -fPIC -O2 -Wl,-z,max-page-size=16384 -o "$OUT/libiosgramws.so" "$PROJECT/tools/wsproxy_jni.c" -L"$OUT" -ltgwsproxy -llog

# Phase 7: build embedded ByeDPI (hufrea/byedpi, ciadpi) SOCKS5 library for RF music/web DPI bypass (YouTube, SoundCloud)
BYEDPI_COMMIT=${IOSGRAM_BYEDPI_COMMIT:-97bdf6b4735ae0d004bed76aee4af0372cd55ab7}
BYEDPI_DIR=${IOSGRAM_BYEDPI_SOURCE_DIR:-$CACHE/ext/byedpi}
if [ ! -d "$BYEDPI_DIR/.git" ]; then
  mkdir -p "$(dirname "$BYEDPI_DIR")"
  git clone --depth 1 https://github.com/hufrea/byedpi.git "$BYEDPI_DIR"
fi
git -C "$BYEDPI_DIR" fetch --depth 1 origin "$BYEDPI_COMMIT"
git -C "$BYEDPI_DIR" checkout --detach "$BYEDPI_COMMIT"
BYEDPI_OBJ=$(mktemp -d)
trap 'rm -rf "$BYEDPI_OBJ"' EXIT
for f in packets.c conev.c desync.c mpool.c extend.c; do
  "$CC" -D_DEFAULT_SOURCE -I"$BYEDPI_DIR" -std=c99 -O2 -fPIC -Wno-unused -Wno-unused-parameter -c "$BYEDPI_DIR/$f" -o "$BYEDPI_OBJ/${f%.c}.o"
done
"$CC" -D_DEFAULT_SOURCE -Dmain=ciadpi_main -I"$BYEDPI_DIR" -std=c99 -O2 -fPIC -Wno-unused -Wno-unused-parameter -c "$BYEDPI_DIR/main.c" -o "$BYEDPI_OBJ/main.o"
"$CC" -D_DEFAULT_SOURCE -Dsignal=ciadpi_noop_signal -I"$BYEDPI_DIR" -std=c99 -O2 -fPIC -Wno-unused -Wno-unused-parameter -c "$BYEDPI_DIR/proxy.c" -o "$BYEDPI_OBJ/proxy.o"
"$CC" -D_DEFAULT_SOURCE -I"$BYEDPI_DIR" -std=c99 -O2 -fPIC -Wno-unused-function -c "$PROJECT/tools/byedpi_jni.c" -o "$BYEDPI_OBJ/byedpi_jni.o"
"$CC" -shared -fPIC -O2 -Wl,-z,max-page-size=16384 -Wl,--strip-all -o "$OUT/libiosgramdpi.so" "$BYEDPI_OBJ"/*.o -llog
rm -rf "$BYEDPI_OBJ"
trap - EXIT
ls -la "$OUT"
