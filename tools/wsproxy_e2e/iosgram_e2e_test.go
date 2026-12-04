package main

// iOSgram #79: end-to-end check of the MTProto frontend exactly as the app starts it.
// Copied into native/tgwsproxy by tools/wsproxy_e2e.sh, run with:  go test -run TestIosgramE2E -v
//   IOSGRAM_CFG     runtime config (the output of IosgramWsProxy.buildConfig)
//   IOSGRAM_DC      dc id (default 2), IOSGRAM_MEDIA=1 for a media connection
//   IOSGRAM_PROTO   dd (default, padded intermediate) | ee | ef
// It plays the Telegram client: obfuscated2 init with the secret, then req_pq_multi, and waits for resPQ.

import (
	"crypto/aes"
	"crypto/cipher"
	"crypto/rand"
	"crypto/sha256"
	"encoding/binary"
	"encoding/hex"
	"io"
	"net"
	"os"
	"strconv"
	"testing"
	"time"

	"tg-ws-proxy/mtproxyfrontend"
)

func iosgramStream(key, iv, secret []byte) cipher.Stream {
	h := sha256.New()
	h.Write(key)
	h.Write(secret)
	block, _ := aes.NewCipher(h.Sum(nil))
	return cipher.NewCTR(block, iv)
}

func TestIosgramE2E(t *testing.T) {
	initLogging(true)
	cfg := os.Getenv("IOSGRAM_CFG")
	secretHex := "0123456789abcdef0123456789abcdef"
	secret, _ := hex.DecodeString(secretHex)

	if p := os.Getenv("IOSGRAM_AWG"); p != "" {
		if err := globalAWGWarpRouteRuntime.Configure(p, true, true, true); err != nil {
			t.Logf("AWG configure: %v", err)
		}
	}
	dcOptMap, settings, err := parseRuntimeConfig(cfg)
	if err != nil {
		t.Fatalf("parseRuntimeConfig: %v", err)
	}
	if err := validateMtProtoRequestedRoutes(settings); err != nil {
		t.Fatalf("validate: %v", err)
	}
	setRuntimeSettings(settings)
	setCfProxyConfig(settings.CF)
	dcOptMu.Lock()
	dcOpt = dcOptMap
	dcOptMu.Unlock()
	t.Logf("routes=%v test=%v", routeKindStrings(settings.OrderedRoutes), settings.ForceTestDC)

	res := mtProtoRuntime.Start(mtproxyfrontend.Config{Host: "127.0.0.1", Port: 18443, Secret: secretHex, Verbose: true})
	if res.Err != nil {
		t.Fatalf("start: %v", res.Err)
	}
	defer mtProtoRuntime.Stop()
	startMtProtoWorkerPreconnect(dcOptMap, settings)
	if v := os.Getenv("IOSGRAM_POOL"); v != "" {
		n, _ := strconv.Atoi(v)
		setPoolSizeForIosgram(n)
		time.Sleep(2 * time.Second)
	}

	if v := os.Getenv("IOSGRAM_FLOOD"); v != "" {
		// #79: a stray test-backend slot reconnecting all the time next to the real account
		n, _ := strconv.Atoi(v)
		stop := make(chan struct{})
		defer close(stop)
		for i := 0; i < n; i++ {
			go iosgramFlood(secret, 10002, stop)
		}
		time.Sleep(5 * time.Second)
		t.Logf("flood running: %s", mtProtoStatusLine())
	}
	if v := os.Getenv("IOSGRAM_HOLD"); v != "" {
		n, _ := strconv.Atoi(v)
		t.Logf("HOLDING proxy on 127.0.0.1:18443 secret=%s for %ds", secretHex, n)
		time.Sleep(time.Duration(n) * time.Second)
		return
	}
	dc := 2
	if v := os.Getenv("IOSGRAM_DC"); v != "" {
		dc, _ = strconv.Atoi(v)
	}
	if os.Getenv("IOSGRAM_MEDIA") == "1" {
		dc = -dc
	}
	tag := byte(0xdd)
	switch os.Getenv("IOSGRAM_PROTO") {
	case "ee":
		tag = 0xee
	case "ef":
		tag = 0xef
	}

	conn, err := net.DialTimeout("tcp", "127.0.0.1:18443", 3*time.Second)
	if err != nil {
		t.Fatal(err)
	}
	defer conn.Close()

	init := make([]byte, 64)
	for {
		rand.Read(init)
		if init[0] != 0xef && binary.LittleEndian.Uint32(init[4:8]) != 0 {
			break
		}
	}
	init[56], init[57], init[58], init[59] = tag, tag, tag, tag
	binary.LittleEndian.PutUint16(init[60:62], uint16(int16(dc)))
	enc := iosgramStream(init[8:40], init[40:56], secret)
	rev := make([]byte, 48)
	for i := 0; i < 48; i++ {
		rev[i] = init[55-i]
	}
	dec := iosgramStream(rev[:32], rev[32:], secret)
	encInit := make([]byte, 64)
	enc.XORKeyStream(encInit, init)
	copy(init[56:], encInit[56:])

	rounds := 1
	if v := os.Getenv("IOSGRAM_ROUNDS"); v != "" {
		rounds, _ = strconv.Atoi(v)
	}
	gap := 0
	if v := os.Getenv("IOSGRAM_GAP"); v != "" {
		gap, _ = strconv.Atoi(v)
	}
	first := true
	for round := 1; round <= rounds; round++ {
		if round > 1 && gap > 0 {
			time.Sleep(time.Duration(gap) * time.Second)
		}
		body := make([]byte, 0, 40)
		body = binary.LittleEndian.AppendUint64(body, 0)
		body = binary.LittleEndian.AppendUint64(body, (uint64(time.Now().Unix())<<32)|uint64(round*4))
		body = binary.LittleEndian.AppendUint32(body, 20)
		body = binary.LittleEndian.AppendUint32(body, 0xbe7e8ef1)
		nonce := make([]byte, 16)
		rand.Read(nonce)
		body = append(body, nonce...)
		var pkt []byte
		if tag == 0xef {
			pkt = append([]byte{byte(len(body) / 4)}, body...)
		} else {
			pad := 0
			if tag == 0xdd {
				if v := os.Getenv("IOSGRAM_PAD"); v != "" {
					pad, _ = strconv.Atoi(v)
				}
			}
			l := uint32(len(body) + pad)
			if os.Getenv("IOSGRAM_ACK") == "1" {
				l |= 0x80000000
			}
			pkt = binary.LittleEndian.AppendUint32(nil, l)
			pkt = append(pkt, body...)
			padding := make([]byte, pad)
			rand.Read(padding)
			pkt = append(pkt, padding...)
		}
		encPkt := make([]byte, len(pkt))
		enc.XORKeyStream(encPkt, pkt)
		started := time.Now()
		if first {
			conn.Write(append(init, encPkt...))
			first = false
		} else {
			conn.Write(encPkt)
		}
		conn.SetReadDeadline(time.Now().Add(20 * time.Second))
		hdr := make([]byte, 4)
		if tag == 0xef {
			hdr = hdr[:1]
		}
		if _, err := io.ReadFull(conn, hdr); err != nil {
			t.Fatalf("round %d: NO RESPONSE after %v: %v\nstatus: %s", round, time.Since(started), err, mtProtoStatusLine())
		}
		dec.XORKeyStream(hdr, hdr)
		n := 0
		if tag == 0xef {
			n = int(hdr[0]) * 4
		} else {
			n = int(binary.LittleEndian.Uint32(hdr) & 0x7fffffff)
		}
		if n <= 0 || n > 4096 {
			t.Fatalf("round %d: bad length %d (hdr %x)", round, n, hdr)
		}
		resp := make([]byte, n)
		io.ReadFull(conn, resp)
		dec.XORKeyStream(resp, resp)
		if len(resp) >= 24 && binary.LittleEndian.Uint32(resp[20:24]) == 0x05162463 {
			t.Logf("OK resPQ round=%d dc=%d in %v", round, dc, time.Since(started))
		} else {
			t.Fatalf("round %d: unexpected response %x", round, resp)
		}
	}
	t.Logf("ALL %d ROUNDS OK\nstatus: %s", rounds, mtProtoStatusLine())
}

func mtProtoStatusLine() string {
	return mtProtoRuntime.StatusString()
}

func setPoolSizeForIosgram(n int) {
	poolSize = n
}

func iosgramFlood(secret []byte, dc int, stop chan struct{}) {
	for {
		select {
		case <-stop:
			return
		default:
		}
		conn, err := net.DialTimeout("tcp", "127.0.0.1:18443", time.Second)
		if err != nil {
			time.Sleep(100 * time.Millisecond)
			continue
		}
		init := make([]byte, 64)
		for {
			rand.Read(init)
			if init[0] != 0xef && binary.LittleEndian.Uint32(init[4:8]) != 0 {
				break
			}
		}
		init[56], init[57], init[58], init[59] = 0xdd, 0xdd, 0xdd, 0xdd
		binary.LittleEndian.PutUint16(init[60:62], uint16(int16(dc)))
		enc := iosgramStream(init[8:40], init[40:56], secret)
		e := make([]byte, 64)
		enc.XORKeyStream(e, init)
		copy(init[56:], e[56:])
		body := make([]byte, 44)
		binary.LittleEndian.PutUint32(body, 40)
		rand.Read(body[4:])
		enc.XORKeyStream(body, body)
		conn.Write(append(init, body...))
		conn.SetReadDeadline(time.Now().Add(3 * time.Second))
		b := make([]byte, 64)
		conn.Read(b)
		conn.Close()
		time.Sleep(50 * time.Millisecond)
	}
}
