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
git checkout -- mtproxyfrontend/runtime.go mtproxyfrontend/session.go mtproto_worker_route.go 2>/dev/null || true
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

with open("mtproxyfrontend/session.go", "r") as f:
    s = f.read()
old_chain = """func chainStreams(decryptor, encryptor cipher.Stream) StreamTransform {
\treturn func(chunk []byte) []byte {
\t\tplain := make([]byte, len(chunk))
\t\tdecryptor.XORKeyStream(plain, chunk)
\t\ttransformed := make([]byte, len(chunk))
\t\tencryptor.XORKeyStream(transformed, plain)
\t\treturn transformed
\t}
}"""
new_chain = """func chainStreams(decryptor, encryptor cipher.Stream) StreamTransform {
\treturn func(chunk []byte) []byte {
\t\tdecryptor.XORKeyStream(chunk, chunk)
\t\tencryptor.XORKeyStream(chunk, chunk)
\t\treturn chunk
\t}
}"""
assert old_chain in s, "chainStreams not found"
with open("mtproxyfrontend/session.go", "w") as f:
    f.write(s.replace(old_chain, new_chain, 1))

with open("mtproxyfrontend/runtime.go", "r") as f:
    r = f.read()
old_copy = """\tbuf := make([]byte, 64*1024)
\tfor {
\t\tn, err := src.Read(buf)
\t\tif n > 0 {
\t\t\tchunk := append([]byte(nil), buf[:n]...)
\t\t\tif transform != nil {
\t\t\t\tchunk = transform(chunk)
\t\t\t}"""
new_copy = """\tpbuf := copyBufPool.Get().(*[]byte)
\tdefer copyBufPool.Put(pbuf)
\tbuf := *pbuf
\tfor {
\t\tn, err := src.Read(buf)
\t\tif n > 0 {
\t\t\tchunk := buf[:n]
\t\t\tif transform != nil {
\t\t\t\tchunk = transform(chunk)
\t\t\t}"""
assert old_copy in r, "copyTransformed buf not found"
pool_decl = """var copyBufPool = sync.Pool{
\tNew: func() any {
\t\tb := make([]byte, 64*1024)
\t\treturn &b
\t},
}

func copyTransformed("""
r = r.replace("func copyTransformed(", pool_decl, 1).replace(old_copy, new_copy, 1)
with open("mtproxyfrontend/runtime.go", "w") as f:
    f.write(r)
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
EOF
GOOS=android GOARCH=arm64 CGO_ENABLED=1 CC="$CC" "$GO_BIN" build -buildmode=c-shared -trimpath -ldflags "-s -w -extldflags=-Wl,-z,max-page-size=16384" -o "$OUT/libtgwsproxy.so" .
rm -f "$OUT/libtgwsproxy.h"
"$CC" -shared -fPIC -O2 -Wl,-z,max-page-size=16384 -o "$OUT/libiosgramws.so" "$PROJECT/tools/wsproxy_jni.c" -L"$OUT" -ltgwsproxy -llog
ls -la "$OUT"
