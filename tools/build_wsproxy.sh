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
# Phase 12: Keep the upstream Regstar2/tg-ws-proxy-android Go core completely clean & unpatched
# (matches Regstar2/tgwsproxy-core & Regstar2/telegram-wsp without custom circuit breakers or timeout overrides).
git checkout -- . 2>/dev/null || true
rm -f memlimit_iosgram.go
cat > memlimit_iosgram.go <<'EOF'
package main

import "runtime/debug"

func init() {
	// Comfortable GC headroom (48 MiB / GOGC=100) for mobile devices without altering proxy routing or timers.
	debug.SetMemoryLimit(48 << 20)
	debug.SetGCPercent(100)
}
EOF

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
