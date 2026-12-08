#!/usr/bin/env bash
# Build the upstream Go WS proxy (Regstar2/tg-ws-proxy-android) and its JNI bridge for arm64-v8a,
# plus the embedded ByeDPI (hufrea/byedpi) library for RF music/web DPI bypass.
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
# Keep upstream Regstar2/tg-ws-proxy-android Go core intact, adding only:
#  1) mobile GC headroom (memlimit_iosgram.go)
#  2) Flowseal 4a338a0f / koted0 4f951021 parity: port 80 plain HTTP/WS (/apiws) for CF Worker when
#     cfproxy_no_tls=true or when port 443 TLS to *.workers.dev times out on RU TSPU/DPI.
git checkout -- . 2>/dev/null || true
rm -f memlimit_iosgram.go worker_port80_iosgram.go
cat > memlimit_iosgram.go <<'EOF'
package main

import "runtime/debug"

func init() {
	// Comfortable GC headroom (48 MiB / GOGC=100) for mobile devices without altering proxy routing or timers.
	debug.SetMemoryLimit(48 << 20)
	debug.SetGCPercent(100)
}
EOF

cat > worker_port80_iosgram.go <<'EOF'
package main

import (
	"context"
	"crypto/tls"
	"net"
	"sync/atomic"
	"time"
)

func dialWorkerPlainHTTP80(ctx context.Context, host string, timeout time.Duration) (net.Conn, error) {
	dialTimeout := timeout
	if dialTimeout <= 0 || dialTimeout > 8*time.Second {
		dialTimeout = 8 * time.Second
	}
	d := &net.Dialer{Timeout: dialTimeout}
	raw, err := d.DialContext(ctx, "tcp", joinAddr(host, 80))
	if err != nil {
		return nil, &wsStageError{Stage: "tcp_dial_port80", Err: err}
	}
	setSockOpts(raw)
	return raw, nil
}

func dialFlowsealWorkerConn(ctx context.Context, host, domain string, timeout time.Duration, profileState *atomic.Int32) (net.Conn, bool, error) {
	if getCfProxyConfig().NoTLS {
		if c, err := dialWorkerPlainHTTP80(ctx, host, timeout); err == nil {
			if logInfo != nil {
				logInfo.Printf("Worker WS connected via port 80 (no_tls) host=%s", host)
			}
			return c, false, nil
		} else if ctx.Err() != nil {
			return nil, false, err
		}
	}
	tlsConn, err := dialWorkerTLS(ctx, "tcp", joinAddr(host, 443), flowsealWorkerVerifiedTLSConfig(domain), timeout, profileState)
	if err == nil {
		return tlsConn, true, nil
	}
	if ctx.Err() == nil && !getCfProxyConfig().NoTLS && !isCertificateVerificationFailure(err) {
		// Flowseal commit 4a338a0f parity: auto-fallback to port 80 plain WS when TLS to *.workers.dev is dropped by DPI.
		if c80, err80 := dialWorkerPlainHTTP80(ctx, host, timeout); err80 == nil {
			if logInfo != nil {
				logInfo.Printf("Worker WS port 443 failed (%v), fell back to port 80 host=%s", err, host)
			}
			return c80, false, nil
		}
	}
	return nil, false, err
}

func flowsealTlsLogFields(c net.Conn) (uint16, uint16) {
	if tc, ok := c.(*tls.Conn); ok {
		st := tc.ConnectionState()
		return st.Version, st.CipherSuite
	}
	return 0, 0
}
EOF

python3 - <<'PY'
from pathlib import Path
p = Path("flowseal_websocket_connect.go")
src = p.read_text(encoding="utf-8")
old_dial = '''\ttlsNetConn, err := dialWorkerTLS(ctx, "tcp", joinAddr(host, 443), flowsealWorkerVerifiedTLSConfig(domain), time.Duration(timeout*float64(time.Second)), &profileState)
\tif err != nil {
\t\treturn nil, err
\t}
\ttlsConn := tlsNetConn.(*tls.Conn)'''
new_dial = '''\ttlsConn, _, err := dialFlowsealWorkerConn(ctx, host, domain, time.Duration(timeout*float64(time.Second)), &profileState)
\tif err != nil {
\t\treturn nil, err
\t}'''
old_log = '''\t\t\tstate := tlsConn.ConnectionState()
\t\t\tlogInfo.Printf("MTProto Worker transport ready session_id=%s remote=%s tls_version=%x cipher=%x tls_record_sizing=fixed worker_revision=%s",
\t\t\t\tflowsealSessionIDFromPath(path), tlsConn.RemoteAddr(), state.Version, state.CipherSuite,
\t\t\t\tflowsealResponseHeader(responseLines, "X-Tgws-Worker-Revision"))'''
new_log = '''\t\t\ttlsVer, tlsCipher := flowsealTlsLogFields(tlsConn)
\t\t\tlogInfo.Printf("MTProto Worker transport ready session_id=%s remote=%s tls_version=%x cipher=%x tls_record_sizing=fixed worker_revision=%s",
\t\t\t\tflowsealSessionIDFromPath(path), tlsConn.RemoteAddr(), tlsVer, tlsCipher,
\t\t\t\tflowsealResponseHeader(responseLines, "X-Tgws-Worker-Revision"))'''
assert old_dial in src, "old_dial not found in flowseal_websocket_connect.go"
assert old_log in src, "old_log not found in flowseal_websocket_connect.go"
src = src.replace(old_dial, new_dial, 1).replace(old_log, new_log, 1)
p.write_text(src, encoding="utf-8")
print("Patched flowseal_websocket_connect.go for port 80 fallback cleanly.")
PY

GOOS=android GOARCH=arm64 CGO_ENABLED=1 CC="$CC" "$GO_BIN" build -buildmode=c-shared -trimpath -ldflags "-s -w -extldflags=-Wl,-z,max-page-size=16384" -o "$OUT/libtgwsproxy.so" .
rm -f "$OUT/libtgwsproxy.h"
"$CC" -shared -fPIC -O2 -Wl,-z,max-page-size=16384 -o "$OUT/libiosgramws.so" "$PROJECT/tools/wsproxy_jni.c" -L"$OUT" -ltgwsproxy -llog

# Embedded ByeDPI (hufrea/byedpi, ciadpi) HTTP CONNECT + SOCKS5 library for RF music/web DPI bypass (YouTube, SoundCloud)
BYEDPI_COMMIT=${IOSGRAM_BYEDPI_COMMIT:-97bdf6b4735ae0d004bed76aee4af0372cd55ab7}
BYEDPI_DIR=${IOSGRAM_BYEDPI_SOURCE_DIR:-$CACHE/ext/byedpi}
if [ ! -d "$BYEDPI_DIR/.git" ]; then
  mkdir -p "$(dirname "$BYEDPI_DIR")"
  git clone --depth 1 https://github.com/hufrea/byedpi.git "$BYEDPI_DIR"
fi
git -C "$BYEDPI_DIR" fetch --depth 1 origin "$BYEDPI_COMMIT"
git -C "$BYEDPI_DIR" checkout --detach "$BYEDPI_COMMIT"
git -C "$BYEDPI_DIR" checkout -- desync.c conev.c 2>/dev/null || true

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
