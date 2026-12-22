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
#  2) Flowseal 4a338a0f / koted0 4f951021 parity: port 80 plain HTTP/WS (/apiws) for CF Worker,
#     plus optional embedded ByeDPI SOCKS5 forwarding (@worker_socks5), clean Cloudflare Anycast
#     edge IP override (@worker_edge_ip), and automatic Anycast IPv4 fallback on ISP NXDOMAIN.
git checkout -- . 2>/dev/null || true
rm -f memlimit_iosgram.go worker_port80_iosgram.go awg_warp_fast_iosgram.go
cat > memlimit_iosgram.go <<'EOF'
package main

import "runtime/debug"

func init() {
	// Balanced GC headroom (56 MiB / GOGC=50) so short parallel AWG/WARP probes (up to 6 gVisor
	// netstack instances) avoid GC thrashing; probes call debug.FreeOSMemory() right after finishing.
	debug.SetMemoryLimit(56 << 20)
	debug.SetGCPercent(50)
}
EOF

cat > awg_warp_fast_iosgram.go <<'EOF'
package main

/*
#include <stdlib.h>
*/
import "C"

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"net"
	"runtime/debug"
	"strings"
	"sync"
	"time"
)

const (
	awgWarpPromotedTTL          = 45 * time.Second
	awgWarpColoTimeout          = 1500 * time.Millisecond
	awgWarpStepTimeout          = 3200 * time.Millisecond
	awgWarpBatchMaxSize         = 8
	awgWarpBatchConcurrency     = 6
	awgWarpBatchReuseDelay      = 1500 * time.Millisecond
	awgWarpBatchDefaultFast     = 3200 * time.Millisecond
	awgWarpBatchDefaultExtra    = 6 * time.Second
)

type promotedAwgWarpEntry struct {
	hash       string
	dialer     *awgWarpDialer
	colo       string
	verifiedAt time.Time
	timer      *time.Timer
}

var (
	promotedAwgWarpMu   sync.Mutex
	promotedAwgWarp     *promotedAwgWarpEntry
	activeAwgWarpColoMu sync.RWMutex
	activeAwgWarpColo   string
)

func setActiveAwgWarpColo(colo string) {
	activeAwgWarpColoMu.Lock()
	activeAwgWarpColo = strings.ToUpper(strings.TrimSpace(colo))
	activeAwgWarpColoMu.Unlock()
}

func getActiveAwgWarpColo() string {
	activeAwgWarpColoMu.RLock()
	c := activeAwgWarpColo
	activeAwgWarpColoMu.RUnlock()
	return c
}

func awgWarpConfigHash(cfg awgWarpConfig) string {
	h := sha256.New()
	_, _ = io.WriteString(h, cfg.uapiConfig())
	_, _ = fmt.Fprintf(h, "\x00mtu=%d\x00", cfg.mtu)
	for _, addr := range cfg.addresses {
		_, _ = io.WriteString(h, addr.String())
		_, _ = io.WriteString(h, ",")
	}
	return hex.EncodeToString(h.Sum(nil))
}

func expirePromotedAwgWarp(entry *promotedAwgWarpEntry) {
	if entry == nil {
		return
	}
	promotedAwgWarpMu.Lock()
	if promotedAwgWarp != entry {
		promotedAwgWarpMu.Unlock()
		return
	}
	promotedAwgWarp = nil
	promotedAwgWarpMu.Unlock()
	if entry.dialer != nil {
		_ = entry.dialer.Close()
		debug.FreeOSMemory()
	}
}

func storePromotedAwgWarp(hash string, dialer *awgWarpDialer, colo string) {
	if dialer == nil || hash == "" {
		if dialer != nil {
			_ = dialer.Close()
		}
		return
	}
	entry := &promotedAwgWarpEntry{
		hash:       hash,
		dialer:     dialer,
		colo:       strings.ToUpper(strings.TrimSpace(colo)),
		verifiedAt: time.Now(),
	}
	entry.timer = time.AfterFunc(awgWarpPromotedTTL+time.Second, func() {
		expirePromotedAwgWarp(entry)
	})
	promotedAwgWarpMu.Lock()
	old := promotedAwgWarp
	promotedAwgWarp = entry
	promotedAwgWarpMu.Unlock()
	if old != nil {
		if old.timer != nil {
			old.timer.Stop()
		}
		if old.dialer != nil && old.dialer != dialer {
			_ = old.dialer.Close()
		}
	}
}

func takePromotedAwgWarp(hash string) (*awgWarpDialer, string) {
	if hash == "" {
		return nil, ""
	}
	promotedAwgWarpMu.Lock()
	entry := promotedAwgWarp
	if entry == nil {
		promotedAwgWarpMu.Unlock()
		return nil, ""
	}
	expired := time.Since(entry.verifiedAt) > awgWarpPromotedTTL || entry.dialer == nil || entry.dialer.closed.Load()
	if expired {
		promotedAwgWarp = nil
		promotedAwgWarpMu.Unlock()
		if entry.timer != nil {
			entry.timer.Stop()
		}
		if entry.dialer != nil {
			_ = entry.dialer.Close()
		}
		return nil, ""
	}
	if entry.hash != hash {
		promotedAwgWarpMu.Unlock()
		return nil, ""
	}
	promotedAwgWarp = nil
	promotedAwgWarpMu.Unlock()
	if entry.timer != nil {
		entry.timer.Stop()
	}
	return entry.dialer, entry.colo
}

func clearPromotedAwgWarp() {
	promotedAwgWarpMu.Lock()
	old := promotedAwgWarp
	promotedAwgWarp = nil
	promotedAwgWarpMu.Unlock()
	if old != nil {
		if old.timer != nil {
			old.timer.Stop()
		}
		if old.dialer != nil {
			_ = old.dialer.Close()
			debug.FreeOSMemory()
		}
	}
}

func isBlockedRuWarpColo(colo string) bool {
	switch strings.ToUpper(strings.TrimSpace(colo)) {
	case "DME", "LED", "KJA":
		return true
	default:
		return false
	}
}

// probeAwgWarpColo runs an in-tunnel /cdn-cgi/trace check after the WireGuard handshake
// is already established so it does not consume handshake budget or fail open early.
func probeAwgWarpColo(parent context.Context, dial func(context.Context, string, string) (net.Conn, error)) string {
	tctx, cancel := context.WithTimeout(parent, awgWarpColoTimeout)
	defer cancel()
	conn, err := dial(tctx, "tcp", "1.1.1.1:80")
	if err != nil {
		return ""
	}
	defer conn.Close()
	if dl, ok := tctx.Deadline(); ok {
		_ = conn.SetDeadline(dl)
	}
	if _, err := io.WriteString(conn, "GET /cdn-cgi/trace HTTP/1.0\r\nHost: 1.1.1.1\r\nConnection: close\r\n\r\n"); err != nil {
		return ""
	}
	body, _ := io.ReadAll(io.LimitReader(conn, 2048))
	for _, line := range strings.Split(string(body), "\n") {
		if strings.HasPrefix(line, "colo=") {
			return strings.ToUpper(strings.TrimSpace(strings.TrimPrefix(line, "colo=")))
		}
	}
	return ""
}

type awgWarpBatchResult struct {
	OK                bool     `json:"ok"`
	Index             int      `json:"index"`
	Code              string   `json:"code"`
	Endpoint          string   `json:"endpoint,omitempty"`
	Colo              string   `json:"colo,omitempty"`
	RttMs             int64    `json:"rtt_ms,omitempty"`
	LastHandshakeUnix int64    `json:"last_handshake_unix,omitempty"`
	TunnelTxBytes     uint64   `json:"tunnel_tx_bytes,omitempty"`
	TunnelRxBytes     uint64   `json:"tunnel_rx_bytes,omitempty"`
	Checked           int      `json:"checked"`
	Codes             []string `json:"codes,omitempty"`
}

func probeAwgWarpSingleForBatch(
	batchCtx context.Context,
	path string,
	target string,
	confirmTarget string,
	fastTimeout time.Duration,
	requireReuse bool,
) (awgWarpBatchResult, *awgWarpDialer, string) {
	if batchCtx.Err() != nil {
		return awgWarpBatchResult{Index: -1, Code: "canceled"}, nil, ""
	}
	cfg, err := loadAwgWarpConfigFile(strings.TrimSpace(path))
	if err != nil {
		return awgWarpBatchResult{Index: -1, Code: "config_invalid"}, nil, ""
	}
	cfgHash := awgWarpConfigHash(cfg)
	dialer, err := newAwgWarpDialer(cfg)
	if err != nil {
		return awgWarpBatchResult{Index: -1, Code: "tunnel_init_failed"}, nil, ""
	}
	keep := false
	defer func() {
		if !keep {
			_ = dialer.Close()
		}
	}()
	if batchCtx.Err() != nil {
		return awgWarpBatchResult{Index: -1, Code: "canceled"}, nil, ""
	}

	started := time.Now()
	fastCtx, cancelFast := context.WithTimeout(batchCtx, fastTimeout)
	firstConn, err := dialer.DialContext(fastCtx, "tcp", target)
	cancelFast()
	if err != nil {
		if batchCtx.Err() != nil {
			return awgWarpBatchResult{Index: -1, Code: "canceled"}, nil, ""
		}
		failRes := awgWarpBatchResult{Index: -1, Code: "connect_failed"}
		if diag, dErr := dialer.Diagnostics(); dErr == nil {
			failRes.Endpoint = diag.Endpoint
			failRes.TunnelTxBytes = diag.TunnelTxBytes
			failRes.TunnelRxBytes = diag.TunnelRxBytes
			if !diag.LastHandshakeAt.IsZero() {
				failRes.LastHandshakeUnix = diag.LastHandshakeAt.Unix()
				failRes.Code = "handshake_ok_no_tcp"
			} else if diag.TunnelRxBytes == 0 {
				failRes.Code = "no_handshake"
			}
		}
		return failRes, nil, ""
	}
	rttMs := time.Since(started).Milliseconds()
	defer firstConn.Close()

	// Reject Russian Cloudflare anycast colos whose egress to Telegram is filtered.
	colo := probeAwgWarpColo(batchCtx, dialer.DialContext)
	if isBlockedRuWarpColo(colo) {
		return awgWarpBatchResult{Index: -1, Code: "blocked_ru_colo_" + strings.ToLower(colo), Endpoint: cfg.peer.endpoint, Colo: colo, RttMs: rttMs}, nil, ""
	}

	step2Ctx, cancelStep2 := context.WithTimeout(batchCtx, awgWarpStepTimeout)
	secondConn, err := dialer.DialContext(step2Ctx, "tcp", target)
	cancelStep2()
	if err != nil {
		return awgWarpBatchResult{Index: -1, Code: "parallel_connect_failed", Endpoint: cfg.peer.endpoint, Colo: colo, RttMs: rttMs}, nil, ""
	}
	_ = secondConn.Close()

	rt1Ctx, cancelRt1 := context.WithTimeout(batchCtx, awgWarpStepTimeout)
	err = probeAwgWarpTelegramRoundTrip(rt1Ctx, dialer.DialContext, target)
	cancelRt1()
	if err != nil {
		return awgWarpBatchResult{Index: -1, Code: "telegram_roundtrip_failed", Endpoint: cfg.peer.endpoint, Colo: colo, RttMs: rttMs}, nil, ""
	}

	if requireReuse {
		reuseTimer := time.NewTimer(awgWarpBatchReuseDelay)
		select {
		case <-batchCtx.Done():
			reuseTimer.Stop()
			return awgWarpBatchResult{Index: -1, Code: "reuse_wait_timeout", Endpoint: cfg.peer.endpoint, Colo: colo, RttMs: rttMs}, nil, ""
		case <-reuseTimer.C:
		}
		if confirmTarget != "" {
			rt2Ctx, cancelRt2 := context.WithTimeout(batchCtx, awgWarpStepTimeout)
			err = probeAwgWarpTelegramRoundTrip(rt2Ctx, dialer.DialContext, confirmTarget)
			cancelRt2()
			if err != nil {
				return awgWarpBatchResult{Index: -1, Code: "confirm_roundtrip_failed", Endpoint: cfg.peer.endpoint, Colo: colo, RttMs: rttMs}, nil, ""
			}
		} else {
			step3Ctx, cancelStep3 := context.WithTimeout(batchCtx, awgWarpStepTimeout)
			thirdConn, err := dialer.DialContext(step3Ctx, "tcp", target)
			cancelStep3()
			if err != nil {
				return awgWarpBatchResult{Index: -1, Code: "delayed_reuse_failed", Endpoint: cfg.peer.endpoint, Colo: colo, RttMs: rttMs}, nil, ""
			}
			_ = thirdConn.Close()
		}
	} else if confirmTarget != "" {
		rt2Ctx, cancelRt2 := context.WithTimeout(batchCtx, awgWarpStepTimeout)
		err = probeAwgWarpTelegramRoundTrip(rt2Ctx, dialer.DialContext, confirmTarget)
		cancelRt2()
		if err != nil {
			return awgWarpBatchResult{Index: -1, Code: "confirm_roundtrip_failed", Endpoint: cfg.peer.endpoint, Colo: colo, RttMs: rttMs}, nil, ""
		}
	}

	diag, err := dialer.Diagnostics()
	if err != nil {
		return awgWarpBatchResult{Index: -1, Code: "diagnostics_failed", Colo: colo, RttMs: rttMs}, nil, ""
	}
	res := awgWarpBatchResult{
		Index:         -1,
		Endpoint:      diag.Endpoint,
		Colo:          colo,
		RttMs:         rttMs,
		TunnelTxBytes: diag.TunnelTxBytes,
		TunnelRxBytes: diag.TunnelRxBytes,
	}
	if !diag.LastHandshakeAt.IsZero() {
		res.LastHandshakeUnix = diag.LastHandshakeAt.Unix()
	}
	if res.LastHandshakeUnix == 0 {
		res.Code = "no_handshake"
		return res, nil, ""
	}
	if res.TunnelTxBytes == 0 || res.TunnelRxBytes == 0 {
		res.Code = "no_tunnel_traffic"
		return res, nil, ""
	}
	if diag.AppBytesDown <= 0 {
		res.Code = "no_application_downstream"
		return res, nil, ""
	}
	res.OK = true
	res.Code = "ok"
	keep = true
	return res, dialer, cfgHash
}

func awgWarpCodeRank(code string) int {
	switch {
	case code == "ok":
		return 100
	case code == "no_application_downstream":
		return 95
	case code == "confirm_roundtrip_failed":
		return 90
	case code == "delayed_reuse_failed" || code == "reuse_wait_timeout":
		return 80
	case code == "telegram_roundtrip_failed":
		return 70
	case strings.HasPrefix(code, "blocked_ru_colo_"):
		return 60
	case code == "parallel_connect_failed":
		return 50
	case code == "handshake_ok_no_tcp":
		return 40
	case code == "no_tunnel_traffic":
		return 35
	case code == "no_handshake":
		return 20
	case code == "connect_failed":
		return 15
	case code == "tunnel_init_failed":
		return 10
	case code == "config_invalid":
		return 5
	default:
		return 0
	}
}

func probeAwgWarpBatch(
	paths []string,
	target string,
	confirmTarget string,
	fastTimeout time.Duration,
	totalTimeout time.Duration,
	requireReuse bool,
) awgWarpBatchResult {
	target = strings.TrimSpace(target)
	confirmTarget = strings.TrimSpace(confirmTarget)
	if len(paths) == 0 {
		return awgWarpBatchResult{Index: -1, Code: "empty_batch"}
	}
	if target == "" {
		return awgWarpBatchResult{Index: -1, Code: "probe_target_empty"}
	}
	if len(paths) > awgWarpBatchMaxSize {
		paths = paths[:awgWarpBatchMaxSize]
	}
	if fastTimeout <= 0 {
		fastTimeout = awgWarpBatchDefaultFast
	}
	if totalTimeout <= fastTimeout {
		totalTimeout = fastTimeout + awgWarpBatchDefaultExtra
	}

	batchCtx, cancelBatch := context.WithTimeout(context.Background(), totalTimeout)
	defer cancelBatch()

	conc := awgWarpBatchConcurrency
	if len(paths) < conc {
		conc = len(paths)
	}
	sem := make(chan struct{}, conc)
	codes := make([]string, len(paths))
	var (
		mu          sync.Mutex
		wg          sync.WaitGroup
		hasWinner   bool
		winner      awgWarpBatchResult
		hasBestFail bool
		bestFail    awgWarpBatchResult
	)

	for i, p := range paths {
		wg.Add(1)
		go func(idx int, cfgPath string) {
			defer wg.Done()
			select {
			case sem <- struct{}{}:
				defer func() { <-sem }()
			case <-batchCtx.Done():
				mu.Lock()
				if codes[idx] == "" {
					codes[idx] = "canceled"
				}
				mu.Unlock()
				return
			}
			res, dialer, cfgHash := probeAwgWarpSingleForBatch(batchCtx, cfgPath, target, confirmTarget, fastTimeout, requireReuse)
			res.Index = idx
			mu.Lock()
			codes[idx] = res.Code
			if res.OK && !hasWinner {
				hasWinner = true
				winner = res
				storePromotedAwgWarp(cfgHash, dialer, res.Colo)
				dialer = nil
				cancelBatch()
			} else if !res.OK && (!hasBestFail || awgWarpCodeRank(res.Code) > awgWarpCodeRank(bestFail.Code)) {
				hasBestFail = true
				bestFail = res
			}
			mu.Unlock()
			if dialer != nil {
				_ = dialer.Close()
			}
		}(i, p)
	}

	wg.Wait()
	debug.FreeOSMemory()

	if hasWinner {
		winner.Checked = len(paths)
		winner.Codes = codes
		return winner
	}
	if hasBestFail && bestFail.Code != "" && bestFail.Code != "canceled" {
		bestFail.Index = -1
		bestFail.Checked = len(paths)
		bestFail.Codes = codes
		return bestFail
	}
	return awgWarpBatchResult{
		Index:   -1,
		Code:    "no_handshake",
		Checked: len(paths),
		Codes:   codes,
	}
}

//export ProbeAWGWarpBatch
func ProbeAWGWarpBatch(
	pathsJson *C.char,
	target *C.char,
	confirmTarget *C.char,
	fastTimeoutMs C.longlong,
	totalTimeoutMs C.longlong,
	requireReuse C.int,
) (result *C.char) {
	defer func() {
		if recover() != nil {
			result = cJSON(awgWarpBatchResult{Index: -1, Code: "native_batch_probe_panic"})
		}
	}()
	rawPaths := ""
	if pathsJson != nil {
		rawPaths = strings.TrimSpace(C.GoString(pathsJson))
	}
	var paths []string
	if err := json.Unmarshal([]byte(rawPaths), &paths); err != nil {
		return cJSON(awgWarpBatchResult{Index: -1, Code: "invalid_paths_json"})
	}
	tgt := ""
	if target != nil {
		tgt = strings.TrimSpace(C.GoString(target))
	}
	ctgt := ""
	if confirmTarget != nil {
		ctgt = strings.TrimSpace(C.GoString(confirmTarget))
	}
	return cJSON(probeAwgWarpBatch(
		paths,
		tgt,
		ctgt,
		time.Duration(fastTimeoutMs)*time.Millisecond,
		time.Duration(totalTimeoutMs)*time.Millisecond,
		requireReuse != 0,
	))
}

//export ClearPromotedAWGWarp
func ClearPromotedAWGWarp() C.int {
	clearPromotedAwgWarp()
	return 0
}

//export SetWorkerSocks5
func SetWorkerSocks5(addr *C.char) {
	if addr == nil {
		setIosgramWorkerSocks5("")
		return
	}
	setIosgramWorkerSocks5(C.GoString(addr))
}

//export ValidateAWGWarpConfigDetail
func ValidateAWGWarpConfigDetail(configPath *C.char) (result *C.char) {
	defer func() {
		if recover() != nil {
			result = cJSON(map[string]any{"ok": false, "error": "native_validate_panic"})
		}
	}()
	path := ""
	if configPath != nil {
		path = strings.TrimSpace(C.GoString(configPath))
	}
	if path == "" {
		return cJSON(map[string]any{"ok": false, "error": "config path is empty"})
	}
	if _, err := loadAwgWarpConfigFile(path); err != nil {
		return cJSON(map[string]any{"ok": false, "error": err.Error()})
	}
	return cJSON(map[string]any{"ok": true})
}

//export GetAWGWarpDiag
func GetAWGWarpDiag() (result *C.char) {
	defer func() {
		if recover() != nil {
			result = cJSON(map[string]any{"ok": false, "error": "native_diag_panic"})
		}
	}()
	diag, err := globalAWGWarpRouteRuntime.Diagnostics()
	if err != nil {
		return cJSON(map[string]any{"ok": false, "error": err.Error()})
	}
	var hsUnix, hsAge int64
	if !diag.LastHandshakeAt.IsZero() {
		hsUnix = diag.LastHandshakeAt.Unix()
		hsAge = int64(time.Since(diag.LastHandshakeAt).Seconds())
		if hsAge < 0 {
			hsAge = 0
		}
	}
	return cJSON(map[string]any{
		"ok":                     true,
		"endpoint":               diag.Endpoint,
		"colo":                   getActiveAwgWarpColo(),
		"last_handshake_unix":    hsUnix,
		"last_handshake_age_sec": hsAge,
		"tunnel_tx_bytes":        diag.TunnelTxBytes,
		"tunnel_rx_bytes":        diag.TunnelRxBytes,
		"app_up_bytes":           diag.AppBytesUp,
		"app_down_bytes":         diag.AppBytesDown,
	})
}
EOF

cat > worker_port80_iosgram.go <<'EOF'
package main

import (
	"context"
	"crypto/tls"
	"encoding/binary"
	"errors"
	"fmt"
	"io"
	"net"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

var (
	iosgramWorkerCfgMu      sync.RWMutex
	iosgramWorkerSocks5Addr string
	iosgramWorkerEdgeIPAddr string
	iosgramCachedEdgeIPAddr string
	// 0 = prefer SOCKS5 (ByeDPI) when configured; 1 = prefer direct after ByeDPI failed & direct succeeded.
	iosgramWorkerSocksSticky atomic.Int32
	// Clean Cloudflare Anycast IPv4 edges used only when ISP DNS fails (NXDOMAIN / no such host).
	iosgramCFEdgeIPs = []string{
		"188.114.96.3",
		"162.159.135.42",
		"104.16.132.229",
		"104.18.2.161",
		"172.64.155.209",
	}
)

func setIosgramWorkerSocks5(addr string) {
	addr = strings.TrimSpace(addr)
	iosgramWorkerCfgMu.Lock()
	if iosgramWorkerSocks5Addr != addr {
		iosgramWorkerSocksSticky.Store(0)
	}
	iosgramWorkerSocks5Addr = addr
	iosgramWorkerCfgMu.Unlock()
}

func getIosgramWorkerSocks5() string {
	iosgramWorkerCfgMu.RLock()
	v := iosgramWorkerSocks5Addr
	iosgramWorkerCfgMu.RUnlock()
	return v
}

func setIosgramWorkerEdgeIP(ip string) {
	ip = strings.TrimSpace(ip)
	if ip != "" && net.ParseIP(ip) == nil {
		ip = ""
	}
	iosgramWorkerCfgMu.Lock()
	iosgramWorkerEdgeIPAddr = ip
	iosgramCachedEdgeIPAddr = ""
	iosgramWorkerCfgMu.Unlock()
}

func getIosgramWorkerEdgeIP() string {
	iosgramWorkerCfgMu.RLock()
	v := iosgramWorkerEdgeIPAddr
	iosgramWorkerCfgMu.RUnlock()
	return v
}

func getIosgramCachedEdgeIP() string {
	iosgramWorkerCfgMu.RLock()
	v := iosgramCachedEdgeIPAddr
	iosgramWorkerCfgMu.RUnlock()
	return v
}

func setIosgramCachedEdgeIP(ip string) {
	iosgramWorkerCfgMu.Lock()
	iosgramCachedEdgeIPAddr = ip
	iosgramWorkerCfgMu.Unlock()
}

type socks5ReplyError struct {
	code byte
}

func (e *socks5ReplyError) Error() string {
	return fmt.Sprintf("socks5 connect rejected (rep=0x%02x)", e.code)
}

func isWorkerDNSFailure(err error) bool {
	if err == nil {
		return false
	}
	var dnsErr *net.DNSError
	if errors.As(err, &dnsErr) && (dnsErr.IsNotFound || strings.Contains(strings.ToLower(dnsErr.Err), "no such host")) {
		return true
	}
	var s5 *socks5ReplyError
	if errors.As(err, &s5) && (s5.code == 0x04 || s5.code == 0x01) {
		return true
	}
	low := strings.ToLower(err.Error())
	return strings.Contains(low, "no such host") || strings.Contains(low, "nxdomain")
}

// Minimal RFC 1928 SOCKS5 TCP CONNECT client (no-auth) for forwarding Worker traffic
// through iOSgram's embedded libiosgramdpi.so (ByeDPI / ciadpi) listener.
func dialViaSocks5(ctx context.Context, proxyAddr, targetHost string, targetPort int, timeout time.Duration) (net.Conn, error) {
	if timeout <= 0 {
		timeout = 6 * time.Second
	}
	deadline := time.Now().Add(timeout)
	if ctxDeadline, ok := ctx.Deadline(); ok && ctxDeadline.Before(deadline) {
		deadline = ctxDeadline
	}
	d := &net.Dialer{Deadline: deadline}
	conn, err := d.DialContext(ctx, "tcp", proxyAddr)
	if err != nil {
		return nil, err
	}
	_ = conn.SetDeadline(deadline)

	if _, err := conn.Write([]byte{0x05, 0x01, 0x00}); err != nil {
		_ = conn.Close()
		return nil, err
	}
	var authResp [2]byte
	if _, err := io.ReadFull(conn, authResp[:]); err != nil {
		_ = conn.Close()
		return nil, err
	}
	if authResp[0] != 0x05 || authResp[1] != 0x00 {
		_ = conn.Close()
		return nil, fmt.Errorf("socks5 auth failed: %x %x", authResp[0], authResp[1])
	}

	req := make([]byte, 0, 7+len(targetHost))
	req = append(req, 0x05, 0x01, 0x00)
	if ip := net.ParseIP(targetHost); ip != nil {
		if ip4 := ip.To4(); ip4 != nil {
			req = append(req, 0x01)
			req = append(req, ip4...)
		} else {
			req = append(req, 0x04)
			req = append(req, ip.To16()...)
		}
	} else {
		if len(targetHost) == 0 || len(targetHost) > 255 {
			_ = conn.Close()
			return nil, fmt.Errorf("socks5 invalid hostname length: %d", len(targetHost))
		}
		req = append(req, 0x03, byte(len(targetHost)))
		req = append(req, targetHost...)
	}
	var portBuf [2]byte
	binary.BigEndian.PutUint16(portBuf[:], uint16(targetPort))
	req = append(req, portBuf[:]...)

	if _, err := conn.Write(req); err != nil {
		_ = conn.Close()
		return nil, err
	}
	var hdr [4]byte
	if _, err := io.ReadFull(conn, hdr[:]); err != nil {
		_ = conn.Close()
		return nil, err
	}
	if hdr[0] != 0x05 {
		_ = conn.Close()
		return nil, fmt.Errorf("socks5 bad reply version: 0x%02x", hdr[0])
	}
	if hdr[1] != 0x00 {
		_ = conn.Close()
		return nil, &socks5ReplyError{code: hdr[1]}
	}
	var skipLen int
	switch hdr[3] {
	case 0x01:
		skipLen = 4 + 2
	case 0x04:
		skipLen = 16 + 2
	case 0x03:
		var lb [1]byte
		if _, err := io.ReadFull(conn, lb[:]); err != nil {
			_ = conn.Close()
			return nil, err
		}
		skipLen = int(lb[0]) + 2
	default:
		_ = conn.Close()
		return nil, fmt.Errorf("socks5 bad atyp: 0x%02x", hdr[3])
	}
	if skipLen > 0 {
		if _, err := io.CopyN(io.Discard, conn, int64(skipLen)); err != nil {
			_ = conn.Close()
			return nil, err
		}
	}
	_ = conn.SetDeadline(time.Time{})
	return conn, nil
}

func dialWorkerRawOne(ctx context.Context, network, targetHost string, port int, socksAddr string, timeout time.Duration) (net.Conn, error) {
	if socksAddr != "" {
		raw, err := dialViaSocks5(ctx, socksAddr, targetHost, port, timeout)
		if err != nil {
			return nil, err
		}
		setSockOpts(raw)
		return raw, nil
	}
	if network == "" {
		network = "tcp"
	}
	d := &net.Dialer{Timeout: timeout}
	raw, err := d.DialContext(ctx, network, joinAddr(targetHost, port))
	if err != nil {
		return nil, err
	}
	setSockOpts(raw)
	return raw, nil
}

func workerEdgeFallbackList() []string {
	cached := getIosgramCachedEdgeIP()
	out := make([]string, 0, len(iosgramCFEdgeIPs)+1)
	if cached != "" {
		out = append(out, cached)
	}
	for _, ip := range iosgramCFEdgeIPs {
		if ip != cached {
			out = append(out, ip)
		}
	}
	return out
}

func dialWorkerTLSOnce(ctx context.Context, network, targetHost string, port int, socksAddr string, config *tls.Config, timeout time.Duration, profileState *atomic.Int32) (net.Conn, error) {
	return workerTLSConnect(ctx, config, profileState, func(profile *tls.Config) (net.Conn, error) {
		dialTimeout := timeout
		if dialTimeout <= 0 || dialTimeout > 10*time.Second {
			dialTimeout = 10 * time.Second
		}
		raw, err := dialWorkerRawOne(ctx, network, targetHost, port, socksAddr, dialTimeout)
		if err != nil {
			return nil, &wsStageError{Stage: "tcp_dial", Err: err}
		}
		conn := tls.Client(raw, profile)
		handshakeCtx, cancel := context.WithTimeout(ctx, dialTimeout)
		defer cancel()
		if err := conn.HandshakeContext(handshakeCtx); err != nil {
			_ = conn.Close()
			return nil, &wsStageError{Stage: "tls_handshake", Err: err}
		}
		return conn, nil
	})
}

func dialWorkerTLSWithBypass(ctx context.Context, network, address string, config *tls.Config, timeout time.Duration, profileState *atomic.Int32) (net.Conn, error) {
	host, portStr, splitErr := net.SplitHostPort(address)
	port := 443
	if splitErr != nil {
		host = address
	} else if p, err := strconv.Atoi(portStr); err == nil && p > 0 {
		port = p
	}
	explicitEdge := getIosgramWorkerEdgeIP()
	dialHost := host
	if explicitEdge != "" {
		dialHost = explicitEdge
	}
	socksAddr := getIosgramWorkerSocks5()

	var primarySocks, secondarySocks string
	hasFallback := false
	if socksAddr != "" {
		hasFallback = true
		if iosgramWorkerSocksSticky.Load() == 1 {
			primarySocks = ""
			secondarySocks = socksAddr
		} else {
			primarySocks = socksAddr
			secondarySocks = ""
		}
	}

	primaryTimeout := timeout
	if primaryTimeout <= 0 || primaryTimeout > 10*time.Second {
		primaryTimeout = 10 * time.Second
	}
	if hasFallback && primaryTimeout > 6*time.Second {
		primaryTimeout = 6 * time.Second
	}

	conn, err := dialWorkerTLSOnce(ctx, network, dialHost, port, primarySocks, config, primaryTimeout, profileState)
	if err == nil {
		return conn, nil
	}

	// If ISP DNS returned NXDOMAIN / no such host (and user didn't pin an edge IP), try clean Cloudflare Anycast IPs.
	if ctx.Err() == nil && explicitEdge == "" && net.ParseIP(dialHost) == nil && isWorkerDNSFailure(err) {
		for _, cfIP := range workerEdgeFallbackList() {
			if ctx.Err() != nil {
				break
			}
			edgeConn, edgeErr := dialWorkerTLSOnce(ctx, "tcp4", cfIP, port, primarySocks, config, 4*time.Second, profileState)
			if edgeErr == nil {
				setIosgramCachedEdgeIP(cfIP)
				if logInfo != nil {
					logInfo.Printf("Worker DNS failed for %s; connected via CF Anycast %s (byedpi=%v)", host, cfIP, primarySocks != "")
				}
				return edgeConn, nil
			}
		}
	}

	// If primary path failed (and not a cert verification error or caller cancel), try secondary (direct <-> ByeDPI).
	if hasFallback && ctx.Err() == nil && !isCertificateVerificationFailure(err) {
		secTimeout := 5 * time.Second
		if timeout > 0 && timeout < secTimeout {
			secTimeout = timeout
		}
		conn2, err2 := dialWorkerTLSOnce(ctx, network, dialHost, port, secondarySocks, config, secTimeout, profileState)
		if err2 == nil {
			if secondarySocks == "" {
				iosgramWorkerSocksSticky.Store(1)
			} else {
				iosgramWorkerSocksSticky.Store(0)
			}
			if logInfo != nil {
				logInfo.Printf("Worker TLS switched path host=%s via_byedpi=%v", host, secondarySocks != "")
			}
			return conn2, nil
		}
	}
	return nil, err
}

func dialWorkerPlainHTTP80(ctx context.Context, host string, timeout time.Duration) (net.Conn, error) {
	dialTimeout := timeout
	if dialTimeout <= 0 || dialTimeout > 8*time.Second {
		dialTimeout = 8 * time.Second
	}
	explicitEdge := getIosgramWorkerEdgeIP()
	dialHost := host
	if explicitEdge != "" {
		dialHost = explicitEdge
	}
	socksAddr := getIosgramWorkerSocks5()
	if socksAddr != "" {
		t1 := dialTimeout
		if t1 > 5*time.Second {
			t1 = 5 * time.Second
		}
		if raw, err := dialWorkerRawOne(ctx, "tcp", dialHost, 80, socksAddr, t1); err == nil {
			return raw, nil
		} else if ctx.Err() == nil && explicitEdge == "" && net.ParseIP(dialHost) == nil && isWorkerDNSFailure(err) {
			for _, cfIP := range workerEdgeFallbackList() {
				if ctx.Err() != nil {
					break
				}
				if rawCF, errCF := dialWorkerRawOne(ctx, "tcp4", cfIP, 80, socksAddr, 3*time.Second); errCF == nil {
					setIosgramCachedEdgeIP(cfIP)
					return rawCF, nil
				}
			}
		}
	}
	raw, err := dialWorkerRawOne(ctx, "tcp", dialHost, 80, "", dialTimeout)
	if err == nil {
		return raw, nil
	}
	if ctx.Err() == nil && explicitEdge == "" && net.ParseIP(dialHost) == nil && isWorkerDNSFailure(err) {
		for _, cfIP := range workerEdgeFallbackList() {
			if ctx.Err() != nil {
				break
			}
			if rawCF, errCF := dialWorkerRawOne(ctx, "tcp4", cfIP, 80, "", 3*time.Second); errCF == nil {
				setIosgramCachedEdgeIP(cfIP)
				return rawCF, nil
			}
		}
	}
	return nil, &wsStageError{Stage: "tcp_dial_port80", Err: err}
}

func dialFlowsealWorkerConn(ctx context.Context, host, domain string, timeout time.Duration, profileState *atomic.Int32) (net.Conn, bool, error) {
	if getCfProxyConfig().NoTLS {
		if c, err := dialWorkerPlainHTTP80(ctx, host, timeout); err == nil {
			if logInfo != nil {
				logInfo.Printf("Worker WS connected via port 80 (no_tls) host=%s byedpi=%v", host, getIosgramWorkerSocks5() != "")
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

# 1. Patch flowseal_websocket_connect.go for port 80 plain WS + fallback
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
p.write_text(src.replace(old_dial, new_dial, 1).replace(old_log, new_log, 1), encoding="utf-8")

# 2. Patch worker_tls.go so both chunk_relay and legacy_websocket route through dialWorkerTLSWithBypass
wt = Path("worker_tls.go")
wtsrc = wt.read_text(encoding="utf-8")
old_wt = '''func dialWorkerTLS(ctx context.Context, network, address string, config *tls.Config, timeout time.Duration, profileState *atomic.Int32) (net.Conn, error) {
\treturn workerTLSConnect(ctx, config, profileState, func(profile *tls.Config) (net.Conn, error) {
\t\tdialTimeout := timeout
\t\tif dialTimeout > 10*time.Second {
\t\t\tdialTimeout = 10 * time.Second
\t\t}
\t\tdialer := &net.Dialer{Timeout: dialTimeout}
\t\traw, err := dialer.DialContext(ctx, network, address)
\t\tif err != nil {
\t\t\treturn nil, &wsStageError{Stage: "tcp_dial", Err: err}
\t\t}
\t\tsetSockOpts(raw)
\t\tconn := tls.Client(raw, profile)
\t\thandshakeCtx, cancel := context.WithTimeout(ctx, timeout)
\t\tdefer cancel()
\t\tif err := conn.HandshakeContext(handshakeCtx); err != nil {
\t\t\t_ = conn.Close()
\t\t\treturn nil, &wsStageError{Stage: "tls_handshake", Err: err}
\t\t}
\t\treturn conn, nil
\t})
}'''
new_wt = '''func dialWorkerTLS(ctx context.Context, network, address string, config *tls.Config, timeout time.Duration, profileState *atomic.Int32) (net.Conn, error) {
\treturn dialWorkerTLSWithBypass(ctx, network, address, config, timeout, profileState)
}'''
assert old_wt in wtsrc, "old_wt not found in worker_tls.go"
wt.write_text(wtsrc.replace(old_wt, new_wt, 1), encoding="utf-8")

# 3. Patch tg-ws-proxy.go config token parser to accept @worker_socks5 and @worker_edge_ip
main_go = Path("tg-ws-proxy.go")
msrc = main_go.read_text(encoding="utf-8")
old_tok = '''\t\t\tcase "worker_transport":
\t\t\t\tsettings.Worker.Transport = normalizeWorkerTransport(val)'''
new_tok = '''\t\t\tcase "worker_transport":
\t\t\t\tsettings.Worker.Transport = normalizeWorkerTransport(val)
\t\t\tcase "worker_socks5":
\t\t\t\tsetIosgramWorkerSocks5(val)
\t\t\tcase "worker_edge_ip":
\t\t\t\tsetIosgramWorkerEdgeIP(val)'''
assert old_tok in msrc, "old_tok not found in tg-ws-proxy.go"
msrc = msrc.replace(old_tok, new_tok, 1)

# 3b. Keep IPv6 DC overrides in parseCIDRPool (split only on first ':' and strip brackets)
old_cidr = '''\t\tparts := strings.Split(pair, ":")
\t\tif len(parts) == 2 {
\t\t\tdcRaw := strings.TrimSpace(parts[0])
\t\t\tipRaw := strings.TrimSpace(parts[1])'''
new_cidr = '''\t\tparts := strings.SplitN(pair, ":", 2)
\t\tif len(parts) == 2 {
\t\t\tdcRaw := strings.TrimSpace(parts[0])
\t\t\tipRaw := strings.Trim(strings.TrimSpace(parts[1]), "[]")'''
assert old_cidr in msrc, "old_cidr not found in tg-ws-proxy.go"
msrc = msrc.replace(old_cidr, new_cidr, 1)

# 3c. Avoid double Policy changed (gen 1->2, 3->4, ...) when setRuntimeSettings is immediately followed by setCfProxyConfig
old_set_pair_tab = '''\tsetRuntimeSettings(settings)
\tsetCfProxyConfig(settings.CF)'''
new_set_pair_tab = '''\tsettings.CF = normalizeCfProxyConfig(settings.CF)
\tcfCfgMu.Lock()
\tcfCfg = settings.CF
\tcfCfgMu.Unlock()
\tsetRuntimeSettings(settings)'''
old_set_pair_spc = '''    setRuntimeSettings(settings)
    setCfProxyConfig(settings.CF)'''
new_set_pair_spc = '''    settings.CF = normalizeCfProxyConfig(settings.CF)
    cfCfgMu.Lock()
    cfCfg = settings.CF
    cfCfgMu.Unlock()
    setRuntimeSettings(settings)'''
pair_hits = msrc.count(old_set_pair_tab) + msrc.count(old_set_pair_spc)
assert pair_hits >= 2, f"expected >=2 setRuntimeSettings/setCfProxyConfig pairs, got {pair_hits}"
msrc = msrc.replace(old_set_pair_tab, new_set_pair_tab).replace(old_set_pair_spc, new_set_pair_spc)
main_go.write_text(msrc, encoding="utf-8")

# 4. Patch awg_warp_provisioning_export.go:
#    - include `colo` in probe JSON
#    - check colo AFTER firstConn (once WG handshake is already up, avoiding fail-open / wasted budget)
#    - promote the verified live awgWarpDialer instead of discarding its UDP srcPort / ECMP path
#    - release gVisor/AWG memory via debug.FreeOSMemory() when a non-promoted dialer closes (defer LIFO)
awg_go = Path("awg_warp_provisioning_export.go")
asrc = awg_go.read_text(encoding="utf-8")
old_imp = '\t"net"\n\t"strings"\n'
new_imp = '\t"net"\n\t"runtime/debug"\n\t"strings"\n'
assert old_imp in asrc, "old_imp not found in awg_warp_provisioning_export.go"
asrc = asrc.replace(old_imp, new_imp, 1)

old_res_struct = '\tEndpoint          string `json:"endpoint,omitempty"`\n'
new_res_struct = '\tEndpoint          string `json:"endpoint,omitempty"`\n\tColo              string `json:"colo,omitempty"`\n'
assert old_res_struct in asrc, "old_res_struct not found in awg_warp_provisioning_export.go"
asrc = asrc.replace(old_res_struct, new_res_struct, 1)

old_dial_init = '''\tdialer, err := newAwgWarpDialerFromFile(path)
\tif err != nil {
\t\treturn awgWarpProbeResult{Code: "config_or_tunnel_init_failed"}
\t}
\tdefer dialer.Close()'''
new_dial_init = '''\tcfg, err := loadAwgWarpConfigFile(path)
\tif err != nil {
\t\treturn awgWarpProbeResult{Code: "config_invalid"}
\t}
\tcfgHash := awgWarpConfigHash(cfg)
\tdialer, err := newAwgWarpDialer(cfg)
\tif err != nil {
\t\treturn awgWarpProbeResult{Code: "config_or_tunnel_init_failed"}
\t}
\tkeepDialer := false
\tdefer func() {
\t\tif !keepDialer {
\t\t\tdebug.FreeOSMemory()
\t\t}
\t}()
\tdefer func() {
\t\tif !keepDialer {
\t\t\t_ = dialer.Close()
\t\t}
\t}()'''
assert old_dial_init in asrc, "old_dial_init not found in awg_warp_provisioning_export.go"
asrc = asrc.replace(old_dial_init, new_dial_init, 1)

old_after_first = '''\tfirstConn, err := dialer.DialContext(ctx, "tcp", target)
\tif err != nil {
\t\treturn awgWarpProbeResult{Code: "connect_failed"}
\t}
\tdefer firstConn.Close()'''
new_after_first = '''\tfirstConn, err := dialer.DialContext(ctx, "tcp", target)
\tif err != nil {
\t\treturn awgWarpProbeResult{Code: "connect_failed"}
\t}
\tdefer firstConn.Close()

\t// Check Cloudflare edge colo AFTER handshake + firstConn succeeded so we neither burn
\t// handshake budget nor fail open before the tunnel is up.
\tcolo := probeAwgWarpColo(ctx, dialer.DialContext)
\tif isBlockedRuWarpColo(colo) {
\t\treturn awgWarpProbeResult{Code: "blocked_ru_colo_" + strings.ToLower(colo), Colo: colo}
\t}'''
assert old_after_first in asrc, "old_after_first not found in awg_warp_provisioning_export.go"
asrc = asrc.replace(old_after_first, new_after_first, 1)

old_ok_ret = '''\tresult.OK = true
\tresult.Code = "ok"
\treturn result'''
new_ok_ret = '''\tresult.Colo = colo
\tresult.OK = true
\tresult.Code = "ok"
\tkeepDialer = true
\tstorePromotedAwgWarp(cfgHash, dialer, colo)
\treturn result'''
assert old_ok_ret in asrc, "old_ok_ret not found in awg_warp_provisioning_export.go"
asrc = asrc.replace(old_ok_ret, new_ok_ret, 1)
awg_go.write_text(asrc, encoding="utf-8")

# 5. Patch awg_warp_route_runtime.go: cache by normalized config hash & adopt promoted live probe dialer
rt_go = Path("awg_warp_route_runtime.go")
rsrc = rt_go.read_text(encoding="utf-8")
old_rt_struct = '''type awgWarpRouteRuntime struct {
\tmu     sync.RWMutex
\tpolicy awgWarpRoutePolicy
\tdialer *awgWarpDialer
}'''
new_rt_struct = '''type awgWarpRouteRuntime struct {
\tmu         sync.RWMutex
\tpolicy     awgWarpRoutePolicy
\tdialer     *awgWarpDialer
\tconfigHash string
}'''
assert old_rt_struct in rsrc, "old_rt_struct not found in awg_warp_route_runtime.go"
rsrc = rsrc.replace(old_rt_struct, new_rt_struct, 1)

old_rt_cfg = '''\tr.mu.RLock()
\tunchanged := r.policy.Enabled &&
\t\tr.policy.ConfigPath == configPath &&
\t\tr.dialer != nil
\texisting := r.dialer
\tr.mu.RUnlock()

\tif unchanged {
\t\tr.mu.Lock()
\t\tr.policy.Preferred = preferred
\t\tr.policy.AllowFallback = allowFallback
\t\tr.mu.Unlock()
\t\treturn nil
\t}

\tfresh, err := newAwgWarpDialerFromFile(configPath)
\tif err != nil {
\t\treturn err
\t}

\tr.mu.Lock()
\told := r.dialer
\tr.dialer = fresh
\tr.policy = awgWarpRoutePolicy{
\t\tEnabled:       true,
\t\tPreferred:     preferred,
\t\tAllowFallback: allowFallback,
\t\tConfigPath:    configPath,
\t}
\tr.mu.Unlock()'''
new_rt_cfg = '''\tcfg, err := loadAwgWarpConfigFile(configPath)
\tif err != nil {
\t\treturn err
\t}
\tcfgHash := awgWarpConfigHash(cfg)

\tr.mu.RLock()
\tunchanged := r.policy.Enabled &&
\t\tr.configHash == cfgHash &&
\t\tr.dialer != nil &&
\t\t!r.dialer.closed.Load()
\texisting := r.dialer
\tr.mu.RUnlock()

\tif unchanged {
\t\tr.mu.Lock()
\t\tr.policy.Preferred = preferred
\t\tr.policy.AllowFallback = allowFallback
\t\tr.policy.ConfigPath = configPath
\t\tr.mu.Unlock()
\t\treturn nil
\t}

\tvar fresh *awgWarpDialer
\tif promoted, pColo := takePromotedAwgWarp(cfgHash); promoted != nil {
\t\tfresh = promoted
\t\tsetActiveAwgWarpColo(pColo)
\t\tif logInfo != nil {
\t\t\tlogInfo.Printf("AWG/WARP promoted live probed tunnel endpoint=%s colo=%s", cfg.peer.endpoint, pColo)
\t\t}
\t} else {
\t\tfresh, err = newAwgWarpDialer(cfg)
\t\tif err != nil {
\t\t\treturn err
\t\t}
\t\tsetActiveAwgWarpColo("")
\t}

\tr.mu.Lock()
\told := r.dialer
\tr.dialer = fresh
\tr.configHash = cfgHash
\tr.policy = awgWarpRoutePolicy{
\t\tEnabled:       true,
\t\tPreferred:     preferred,
\t\tAllowFallback: allowFallback,
\t\tConfigPath:    configPath,
\t}
\tr.mu.Unlock()'''
assert old_rt_cfg in rsrc, "old_rt_cfg not found in awg_warp_route_runtime.go"
rsrc = rsrc.replace(old_rt_cfg, new_rt_cfg, 1)

old_rt_reset = '''\tr.dialer = nil
\tr.policy = awgWarpRoutePolicy{}
\tr.mu.Unlock()'''
new_rt_reset = '''\tr.dialer = nil
\tr.configHash = ""
\tr.policy = awgWarpRoutePolicy{}
\tr.mu.Unlock()
\tsetActiveAwgWarpColo("")'''
assert old_rt_reset in rsrc, "old_rt_reset not found in awg_warp_route_runtime.go"
rsrc = rsrc.replace(old_rt_reset, new_rt_reset, 1)
rt_go.write_text(rsrc, encoding="utf-8")

# 6. Patch awg_warp_config.go: full standalone AmneziaWG 1.5/2.0/3.1 .conf compatibility
#    (UTF-8 BOM, empty optional values, PresharedKey, ListenPort, PersistentKeepalive ranges,
#     MTU=auto, harmless client keys ignored, legacy <c> CPS tag rewritten to <r 4>).
cfg_go = Path("awg_warp_config.go")
csrc = cfg_go.read_text(encoding="utf-8")

old_cfg_st = '''type awgWarpConfig struct {
\tprivateKeyHex string
\taddresses     []netip.Addr
\tmtu           int
\tdeviceOptions []awgWarpOption
\tpeer          awgWarpPeerConfig
}

type awgWarpPeerConfig struct {
\tpublicKeyHex        string
\tendpoint            string
\tallowedIPs          []netip.Prefix
\tpersistentKeepalive string
}'''
new_cfg_st = '''type awgWarpConfig struct {
\tprivateKeyHex string
\tlistenPort    string
\taddresses     []netip.Addr
\tmtu           int
\tdeviceOptions []awgWarpOption
\tpeer          awgWarpPeerConfig
}

type awgWarpPeerConfig struct {
\tpublicKeyHex        string
\tpresharedKeyHex     string
\tendpoint            string
\tallowedIPs          []netip.Prefix
\tpersistentKeepalive string
}'''
assert old_cfg_st in csrc, "old_cfg_st not found in awg_warp_config.go"
csrc = csrc.replace(old_cfg_st, new_cfg_st, 1)

old_scan = '\tscanner := bufio.NewScanner(strings.NewReader(text))'
new_scan = '\ttext = strings.TrimPrefix(text, "\\uFEFF")\n\tscanner := bufio.NewScanner(strings.NewReader(text))'
assert old_scan in csrc, "old_scan not found in awg_warp_config.go"
csrc = csrc.replace(old_scan, new_scan, 1)

old_empty = '''\t\tif key == "" || value == "" {
\t\t\treturn awgWarpConfig{}, fmt.Errorf("empty AWG/WARP key or value on line %d", lineNumber)
\t\t}'''
new_empty = '''\t\tif key == "" {
\t\t\treturn awgWarpConfig{}, fmt.Errorf("empty AWG/WARP key on line %d", lineNumber)
\t\t}
\t\tif value == "" {
\t\t\tswitch strings.ToLower(key) {
\t\t\tcase "i1", "i2", "i3", "i4", "i5", "dns", "presharedkey", "headerprotectionkey",
\t\t\t\t"table", "listenport", "saveconfig", "preup", "postup", "predown", "postdown",
\t\t\t\t"fwmark", "includedapplications", "excludedapplications", "clientid", "reserved",
\t\t\t\t"jc", "jmin", "jmax", "s1", "s2", "s3", "s4", "h1", "h2", "h3", "h4",
\t\t\t\t"description", "name":
\t\t\t\tcontinue
\t\t\t}
\t\t\treturn awgWarpConfig{}, fmt.Errorf("empty AWG/WARP value for %q on line %d", key, lineNumber)
\t\t}'''
assert old_empty in csrc, "old_empty not found in awg_warp_config.go"
csrc = csrc.replace(old_empty, new_empty, 1)

old_mtu = '''\tcase "mtu":
\t\tmtu, err := strconv.Atoi(value)
\t\tif err != nil || mtu < 576 || mtu > 65535 {
\t\t\treturn errors.New("MTU must be an integer in range 576..65535")
\t\t}
\t\tcfg.mtu = mtu
\t\treturn nil
\tcase "dns", "table":
\t\t// The PoC does not route system traffic or rely on in-tunnel DNS.
\t\treturn nil'''
new_mtu = '''\tcase "mtu":
\t\tif strings.EqualFold(value, "auto") {
\t\t\treturn nil
\t\t}
\t\tmtu, err := strconv.Atoi(value)
\t\tif err != nil || mtu < 576 || mtu > 65535 {
\t\t\treturn errors.New("MTU must be an integer in range 576..65535")
\t\t}
\t\tcfg.mtu = mtu
\t\treturn nil
\tcase "listenport":
\t\tif value == "0" {
\t\t\treturn nil
\t\t}
\t\tport, err := strconv.ParseUint(value, 10, 16)
\t\tif err != nil || port == 0 {
\t\t\treturn errors.New("ListenPort must be an integer in range 1..65535")
\t\t}
\t\tcfg.listenPort = strconv.FormatUint(port, 10)
\t\treturn nil
\tcase "dns", "table", "saveconfig", "preup", "postup", "predown", "postdown",
\t\t"fwmark", "includedapplications", "excludedapplications", "clientid", "reserved",
\t\t"description", "name":
\t\t// Not applicable to the embedded userspace netstack tunnel.
\t\treturn nil'''
assert old_mtu in csrc, "old_mtu not found in awg_warp_config.go"
csrc = csrc.replace(old_mtu, new_mtu, 1)

old_opt_sw = '''\t\tcase "header_protection_key":'''
new_opt_sw = '''\t\tcase "i1", "i2", "i3", "i4", "i5":
\t\t\t// amneziawg-go/v3 removed the legacy <c> counter CPS tag used in older AWG 1.5/2.0 configs.
\t\t\tnormalizedValue = strings.NewReplacer("<c>", "<r 4>", "<C>", "<r 4>", "<c >", "<r 4>", "<C >", "<r 4>").Replace(value)
\t\tcase "header_protection_key":'''
assert old_opt_sw in csrc, "old_opt_sw not found in awg_warp_config.go"
csrc = csrc.replace(old_opt_sw, new_opt_sw, 1)

old_peer_tail = '''\tcase "persistentkeepalive":
\t\tif cfg.peer.persistentKeepalive != "" {
\t\t\treturn errors.New("duplicate PersistentKeepalive")
\t\t}
\t\tseconds, err := strconv.ParseUint(value, 10, 16)
\t\tif err != nil {
\t\t\treturn errors.New("PersistentKeepalive must be an integer in range 0..65535")
\t\t}
\t\tcfg.peer.persistentKeepalive = strconv.FormatUint(seconds, 10)
\t\treturn nil
\tcase "presharedkey":
\t\treturn errors.New("PresharedKey is outside the initial AWG/WARP PoC scope")
\tdefault:
\t\treturn fmt.Errorf("unsupported [Peer] field %q", key)'''
new_peer_tail = '''\tcase "persistentkeepalive":
\t\tif cfg.peer.persistentKeepalive != "" {
\t\t\treturn errors.New("duplicate PersistentKeepalive")
\t\t}
\t\tlow, high, err := parseAwgUint32Range(value)
\t\tif err != nil || high > 65535 {
\t\t\treturn errors.New("PersistentKeepalive must be an integer or range in 0..65535")
\t\t}
\t\tif low == high {
\t\t\tcfg.peer.persistentKeepalive = strconv.FormatUint(low, 10)
\t\t} else {
\t\t\tcfg.peer.persistentKeepalive = fmt.Sprintf("%d-%d", low, high)
\t\t}
\t\treturn nil
\tcase "presharedkey":
\t\tif cfg.peer.presharedKeyHex != "" {
\t\t\treturn errors.New("duplicate PresharedKey")
\t\t}
\t\tkeyHex, err := decodeWireGuardKey(value)
\t\tif err != nil {
\t\t\treturn fmt.Errorf("invalid PresharedKey: %w", err)
\t\t}
\t\tcfg.peer.presharedKeyHex = keyHex
\t\treturn nil
\tcase "clientid", "reserved", "description", "name":
\t\treturn nil
\tdefault:
\t\treturn fmt.Errorf("unsupported [Peer] field %q", key)'''
assert old_peer_tail in csrc, "old_peer_tail not found in awg_warp_config.go"
csrc = csrc.replace(old_peer_tail, new_peer_tail, 1)

old_uapi_priv = '\tfmt.Fprintf(&b, "private_key=%s\\n", cfg.privateKeyHex)\n'
new_uapi_priv = '\tfmt.Fprintf(&b, "private_key=%s\\n", cfg.privateKeyHex)\n\tif cfg.listenPort != "" {\n\t\tfmt.Fprintf(&b, "listen_port=%s\\n", cfg.listenPort)\n\t}\n'
assert old_uapi_priv in csrc, "old_uapi_priv not found in awg_warp_config.go"
csrc = csrc.replace(old_uapi_priv, new_uapi_priv, 1)

old_uapi_pub = '\tfmt.Fprintf(&b, "public_key=%s\\n", cfg.peer.publicKeyHex)\n'
new_uapi_pub = '\tfmt.Fprintf(&b, "public_key=%s\\n", cfg.peer.publicKeyHex)\n\tif cfg.peer.presharedKeyHex != "" {\n\t\tfmt.Fprintf(&b, "preshared_key=%s\\n", cfg.peer.presharedKeyHex)\n\t}\n'
assert old_uapi_pub in csrc, "old_uapi_pub not found in awg_warp_config.go"
csrc = csrc.replace(old_uapi_pub, new_uapi_pub, 1)
cfg_go.write_text(csrc, encoding="utf-8")

# 7. Patch tgwsroute/cfpool.go: avoid 6-hour full-pool lockout after transient DNS failures
#    (e.g. Samsung MARs/Doze dropping background DNS). Keep progressive backoff on repeat failures,
#    clear cached-upstream DNS penalties on validated network recovery, and allow bounded 45s
#    exhaustion retry for DNS when no timeout candidates exist (never shortening 403/429).
cfpool_go = Path("tgwsroute/cfpool.go")
fpsrc = cfpool_go.read_text(encoding="utf-8")

old_dns_const = "\tcachedUpstreamDNSCooldownSeconds = 6 * 60 * 60\n"
new_dns_const = "\tcachedUpstreamDNSCooldownSeconds = 60\n"
assert old_dns_const in fpsrc, "old_dns_const not found in tgwsroute/cfpool.go"
fpsrc = fpsrc.replace(old_dns_const, new_dns_const, 1)

old_dns_apply = '''\tif source == CFDomainSourceCachedUpstream && IsCFDNSFailure(kind) {
\t\thealth.CooldownUntil = now + cachedUpstreamDNSCooldownSeconds
\t}'''
new_dns_apply = '''\tif source == CFDomainSourceCachedUpstream && IsCFDNSFailure(kind) && health.ConsecutiveFailures == 1 {
\t\thealth.CooldownUntil = now + cachedUpstreamDNSCooldownSeconds
\t}'''
assert old_dns_apply in fpsrc, "old_dns_apply not found in tgwsroute/cfpool.go"
fpsrc = fpsrc.replace(old_dns_apply, new_dns_apply, 1)

old_reset_to = '''\t\tif health.LastFailureReason == CFFailureTimeout {
\t\t\thealth.CooldownUntil = 0
\t\t\thealth.ConsecutiveFailures = 0
\t\t}'''
new_reset_to = '''\t\tif health.LastFailureReason == CFFailureTimeout ||
\t\t\t(health.LastFailureReason == CFFailureDNS && health.Source == CFDomainSourceCachedUpstream) {
\t\t\thealth.CooldownUntil = 0
\t\t\thealth.ConsecutiveFailures = 0
\t\t}'''
assert old_reset_to in fpsrc, "old_reset_to not found in tgwsroute/cfpool.go"
fpsrc = fpsrc.replace(old_reset_to, new_reset_to, 1)

old_sched_tail = '''\t\t\tif health.LastFailureReason != CFFailureTimeout || protected[domain] {
\t\t\t\tcontinue
\t\t\t}
\t\t\tretryAt := maxFloat(now, health.LastFailureAt+cfPoolEarlyTimeoutCheckSeconds)
\t\t\tif retryAt < health.CooldownUntil && (chosen == nil || retryAt < chosenAt) {
\t\t\t\tchosen, chosenAt = health, retryAt
\t\t\t}
\t\t}
\t}
\tif chosen == nil {
\t\treturn false
\t}'''
new_sched_tail = '''\t\t\tif health.LastFailureReason != CFFailureTimeout || protected[domain] {
\t\t\t\tcontinue
\t\t\t}
\t\t\tretryAt := maxFloat(now, health.LastFailureAt+cfPoolEarlyTimeoutCheckSeconds)
\t\t\tif retryAt < health.CooldownUntil && (chosen == nil || retryAt < chosenAt) {
\t\t\t\tchosen, chosenAt = health, retryAt
\t\t\t}
\t\t}
\t}
\tif chosen == nil {
\t\t// When the whole pool was knocked out by a transient DNS outage (no timeout entries),
\t\t// allow one bounded early probe for DNS while still keeping 403/429 protected.
\t\tfor domain := range seen {
\t\t\tif protected[domain] {
\t\t\t\tcontinue
\t\t\t}
\t\t\thealth := p.health[cfDomainHealthKey{DC: dc, Domain: domain}]
\t\t\tif health == nil || health.LastFailureReason != CFFailureDNS {
\t\t\t\tcontinue
\t\t\t}
\t\t\tretryAt := maxFloat(now, health.LastFailureAt+cfPoolEarlyTimeoutCheckSeconds)
\t\t\tif retryAt < health.CooldownUntil && (chosen == nil || retryAt < chosenAt) {
\t\t\t\tchosen, chosenAt = health, retryAt
\t\t\t}
\t\t}
\t}
\tif chosen == nil {
\t\treturn false
\t}'''
assert old_sched_tail in fpsrc, "old_sched_tail not found in tgwsroute/cfpool.go"
fpsrc = fpsrc.replace(old_sched_tail, new_sched_tail, 1)
cfpool_go.write_text(fpsrc, encoding="utf-8")

# 8. Patch mtproto_ws_route.go: fail fast on blackholed direct_ws IPs (5s dial instead of 10s,
#    and do not burn another 10-20s on secondary domain names after a timeout).
wsr_go = Path("mtproto_ws_route.go")
wsrc = wsr_go.read_text(encoding="utf-8")

old_dws_dial = "\t\tws, err := c.dial(target, domain, path, 10)\n"
new_dws_dial = "\t\tws, err := c.dial(target, domain, path, 5)\n"
assert old_dws_dial in wsrc, "old_dws_dial not found in mtproto_ws_route.go"
wsrc = wsrc.replace(old_dws_dial, new_dws_dial, 1)

old_dws_to = '''\t\t\tif directWSErrorTimedOut(err) {
\t\t\t\ttimedOut = true
\t\t\t}
\t\t\tvar wsErr *WsHandshakeError
\t\t\tif errors.As(err, &wsErr) && wsErr.IsRedirect() {
\t\t\t\tcontinue
\t\t\t}
\t\t\tlogDomainConnectFailure(prefix, domain, target, err)
\t\t\tcontinue'''
new_dws_to = '''\t\t\tif directWSErrorTimedOut(err) {
\t\t\t\ttimedOut = true
\t\t\t}
\t\t\tvar wsErr *WsHandshakeError
\t\t\tif errors.As(err, &wsErr) && wsErr.IsRedirect() {
\t\t\t\tcontinue
\t\t\t}
\t\t\tlogDomainConnectFailure(prefix, domain, target, err)
\t\t\tif timedOut {
\t\t\t\tbreak
\t\t\t}
\t\t\tcontinue'''
assert old_dws_to in wsrc, "old_dws_to not found in mtproto_ws_route.go"
wsrc = wsrc.replace(old_dws_to, new_dws_to, 1)
wsr_go.write_text(wsrc, encoding="utf-8")

print("Patched flowseal_websocket_connect.go, worker_tls.go, tg-ws-proxy.go, awg_warp_{provisioning_export,route_runtime,config}.go, tgwsroute/cfpool.go, and mtproto_ws_route.go cleanly.")
PY

GOOS=android GOARCH=arm64 CGO_ENABLED=1 CC="$CC" "$GO_BIN" build -buildmode=c-shared -trimpath -ldflags "-s -w -extldflags=-Wl,-z,max-page-size=16384" -o "$OUT/libtgwsproxy.so" .
rm -f "$OUT/libtgwsproxy.h"
"$CC" -shared -fPIC -O2 -Wl,-z,max-page-size=16384 -o "$OUT/libiosgramws.so" "$PROJECT/tools/wsproxy_jni.c" -L"$OUT" -ltgwsproxy -llog

# Embedded ByeDPI (hufrea/byedpi, ciadpi v0.17.3+38, ba53229) HTTP CONNECT + SOCKS5 library for RF DPI bypass.
# Pinned to ba532298de7b28cfe854aea83d061369d13ca290 (exact same submodule commit used by romanvht/ByeByeDPI 1.7.5-1.8.3),
# keeping original on_fin(), -T timeout auto-trigger, and full ssl_err detection intact.
BYEDPI_COMMIT=${IOSGRAM_BYEDPI_COMMIT:-ba532298de7b28cfe854aea83d061369d13ca290}
BYEDPI_DIR=${IOSGRAM_BYEDPI_SOURCE_DIR:-$CACHE/ext/byedpi}
if [ ! -d "$BYEDPI_DIR/.git" ]; then
  mkdir -p "$(dirname "$BYEDPI_DIR")"
  git clone --depth 1 https://github.com/hufrea/byedpi.git "$BYEDPI_DIR"
fi
git -C "$BYEDPI_DIR" fetch --depth 1 origin "$BYEDPI_COMMIT"
git -C "$BYEDPI_DIR" checkout --detach "$BYEDPI_COMMIT"
git -C "$BYEDPI_DIR" checkout -- . 2>/dev/null || true

# Patch ByeDPI (ba53229) for actionable Android logcat diagnostics under tag "proxy":
#  - error.h: honor -x1 / -x2 on ANDROID_APP by promoting DEBUG/VERBOSE traces to INFO so they
#    are not dropped on ROMs that suppress DEBUG logcat priority for app PIDs.
#  - proxy.c: always log real errno + strerror + destination ip:port / SOCKS5 reply code on connect
#    failures so rep=0x04 clearly distinguishes ETIMEDOUT vs EHOSTUNREACH vs DNS failure.
python3 - "$BYEDPI_DIR" <<'PY'
import sys
from pathlib import Path

d = Path(sys.argv[1])

eh = d / "error.h"
esrc = eh.read_text(encoding="utf-8")
old_log = '''    #define LOG(s, str, ...) \\
        __android_log_print(s, "proxy", str, ##__VA_ARGS__)'''
new_log = '''    #define LOG(s, str, ...) \\
        __android_log_print( \\
            ((params.debug >= 1 && (s) == ANDROID_LOG_DEBUG) || (params.debug >= 2 && (s) == ANDROID_LOG_VERBOSE)) \\
                ? ANDROID_LOG_INFO : (s), \\
            "proxy", str, ##__VA_ARGS__)'''
assert old_log in esrc, "old_log not found in byedpi/error.h"
eh.write_text(esrc.replace(old_log, new_log, 1), encoding="utf-8")

px = d / "proxy.c"
psrc = px.read_text(encoding="utf-8")

old_resp = '''    else if (flag == FLAG_S5) {
        switch (unie(e)) {
            case 0: e = S_ER_OK;
                break;
            case ECONNREFUSED: 
                e = S_ER_CONN;
                break;
            case EHOSTUNREACH:
            case ETIMEDOUT: 
                e = S_ER_HOST;
                break;
            case ENETUNREACH: 
                e = S_ER_NET;
                break;
            default: e = S_ER_GEN;
        }
        return resp_s5_error(fd, e);
    }
    else if (flag == FLAG_HTTP) {
        if (!e) {
            static const char r[] = "HTTP/1.1 200 OK\\r\\n\\r\\n";
            return send(fd, r, sizeof(r) - 1, 0);
        }
        static const char r[] = "HTTP/1.1 503 Fail\\r\\n\\r\\n";
        return send(fd, r, sizeof(r) - 1, 0);
    }'''
new_resp = '''    else if (flag == FLAG_S5) {
        int orig_e = unie(e);
        switch (orig_e) {
            case 0: e = S_ER_OK;
                break;
            case ECONNREFUSED: 
                e = S_ER_CONN;
                break;
            case EHOSTUNREACH:
            case ETIMEDOUT: 
                e = S_ER_HOST;
                break;
            case ENETUNREACH: 
                e = S_ER_NET;
                break;
            default: e = S_ER_GEN;
        }
        if (orig_e) {
            LOG(LOG_E, "socks5 connect failed fd=%d errno=%d (%s) -> rep=0x%02x\\n",
                fd, orig_e, strerror(orig_e), e);
        }
        return resp_s5_error(fd, e);
    }
    else if (flag == FLAG_HTTP) {
        if (!e) {
            static const char r[] = "HTTP/1.1 200 OK\\r\\n\\r\\n";
            return send(fd, r, sizeof(r) - 1, 0);
        }
        int orig_e = unie(e);
        LOG(LOG_E, "http connect failed fd=%d errno=%d (%s) -> 503\\n",
            fd, orig_e, strerror(orig_e));
        static const char r[] = "HTTP/1.1 503 Fail\\r\\n\\r\\n";
        return send(fd, r, sizeof(r) - 1, 0);
    }'''
assert old_resp in psrc, "old_resp not found in byedpi/proxy.c"
psrc = psrc.replace(old_resp, new_resp, 1)

old_on_conn = '''    if (resp_error(val->pair->fd,
            error, val->pair->flag) < 0) {
        uniperror("send");
        return -1;
    }'''
new_on_conn = '''    if (error && (val->addr.sa.sa_family == AF_INET || val->addr.sa.sa_family == AF_INET6)) {
        INIT_ADDR_STR(val->addr);
        LOG(LOG_E, "connect error fd=%d dst=%s:%d errno=%d (%s)\\n",
            val->fd, ADDR_STR, ntohs(val->addr.in.sin_port), error, strerror(error));
    }
    if (resp_error(val->pair->fd,
            error, val->pair->flag) < 0) {
        uniperror("send");
        return -1;
    }'''
assert old_on_conn in psrc, "old_on_conn not found in byedpi/proxy.c"
psrc = psrc.replace(old_on_conn, new_on_conn, 1)
px.write_text(psrc, encoding="utf-8")
print("Patched byedpi error.h and proxy.c for Android logcat diagnostics.")
PY

BYEDPI_OBJ=$(mktemp -d)
trap 'rm -rf "$BYEDPI_OBJ"' EXIT
# Compile all *.c except win_service.c (matching ByeByeDPI CMakeLists.txt) with -DANDROID_APP so
# ciadpi LOG()/uniperror() write directly to Android logcat under tag "proxy".
for src in "$BYEDPI_DIR"/*.c; do
  base="$(basename "$src")"
  case "$base" in
    win_service.c) continue ;;
    main.c)
      "$CC" -D_DEFAULT_SOURCE -DANDROID_APP -Dmain=ciadpi_main -I"$BYEDPI_DIR" -std=c99 -O2 -fPIC -Wno-unused -Wno-unused-parameter -c "$src" -o "$BYEDPI_OBJ/${base%.c}.o"
      ;;
    proxy.c)
      "$CC" -D_DEFAULT_SOURCE -DANDROID_APP -Dsignal=ciadpi_noop_signal -I"$BYEDPI_DIR" -std=c99 -O2 -fPIC -Wno-unused -Wno-unused-parameter -c "$src" -o "$BYEDPI_OBJ/${base%.c}.o"
      ;;
    *)
      "$CC" -D_DEFAULT_SOURCE -DANDROID_APP -I"$BYEDPI_DIR" -std=c99 -O2 -fPIC -Wno-unused -Wno-unused-parameter -c "$src" -o "$BYEDPI_OBJ/${base%.c}.o"
      ;;
  esac
done
"$CC" -D_DEFAULT_SOURCE -DANDROID_APP -I"$BYEDPI_DIR" -std=c99 -O2 -fPIC -Wno-unused-function -c "$PROJECT/tools/byedpi_jni.c" -o "$BYEDPI_OBJ/byedpi_jni.o"
"$CC" -shared -fPIC -O2 -Wl,-z,max-page-size=16384 -Wl,--strip-all -o "$OUT/libiosgramdpi.so" "$BYEDPI_OBJ"/*.o -llog
rm -rf "$BYEDPI_OBJ"
trap - EXIT
ls -la "$OUT"
