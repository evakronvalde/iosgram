"""Пошаговые сетевые пробы (с ПК). Стадии: dns -> tcp -> tls -> ws -> mtproto.
Первая упавшая стадия и есть «место поломки». Через `adb forward` можно проверить и локальные прокси внутри приложения."""
import base64, hashlib, os, socket, ssl, struct, time

try:
    from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes
    HAVE_CRYPTO = True
except Exception:  # pragma: no cover
    HAVE_CRYPTO = False

REQ_PQ_MULTI = 0xBE7E8EF1
RES_PQ = 0x05162463


def now_ms():
    return time.perf_counter() * 1000.0


def classify_exc(e):
    """Привести исключение к короткому коду + подсказке о возможной причине."""
    if isinstance(e, socket.timeout) or "timed out" in str(e).lower():
        return "timeout"
    if isinstance(e, ConnectionResetError) or "reset" in str(e).lower() or getattr(e, "errno", None) in (104, 10054):
        return "reset"
    if isinstance(e, ConnectionRefusedError) or getattr(e, "errno", None) in (111, 10061):
        return "refused"
    if isinstance(e, socket.gaierror):
        return "dns_fail"
    if isinstance(e, ssl.SSLCertVerificationError):
        return "tls_cert"
    if isinstance(e, ssl.SSLError):
        return "tls_error"
    if isinstance(e, (EOFError, BrokenPipeError)) or "closed" in str(e).lower():
        return "closed_by_peer"
    if isinstance(e, OSError) and getattr(e, "errno", None) in (101, 113, 10051, 10065):
        return "unreachable"
    return "error"


HINTS = {
    ("dns", "dns_fail"): "DNS не отдал адрес (на ПК - системный DNS ПК, а не Private DNS телефона).",
    ("tcp", "timeout"): "SYN без ответа: вероятна IP/порт-фильтрация (blackhole) адреса.",
    ("tcp", "reset"): "RST на SYN: активная блокировка IP/порта.",
    ("tcp", "refused"): "Порт закрыт на стороне назначения/промежуточного узла.",
    ("tls", "timeout"): "TCP прошёл, но ClientHello без ответа: типично для DPI, молча дропающего по SNI.",
    ("tls", "reset"): "TCP прошёл, RST сразу после ClientHello: типично для DPI, сбрасывающего по SNI.",
    ("tls", "closed_by_peer"): "Соединение закрыто после ClientHello: возможна блокировка по SNI.",
    ("tls", "tls_cert"): "Подмена сертификата (MITM/заглушка провайдера).",
    ("ws", "timeout"): "TLS есть, а WebSocket upgrade без ответа: фильтрация на уровне HTTP/Host или Cloudflare/сервер не отвечает.",
    ("ws", "closed_by_peer"): "TLS есть, WebSocket закрыт сразу.",
    ("mtproto", "timeout"): "Транспорт установлен, но Telegram не отвечает на req_pq: обрыв/замедление после handshake.",
    ("mtproto", "reset"): "Сброс в потоке MTProto после установки транспорта.",
    ("mtproto", "closed_by_peer"): "Сервер/прокси закрыл поток после первого пакета (неверный секрет, режим или маршрут не работает).",
}


class Result:
    def __init__(self, name, **meta):
        self.d = {"name": name, "stages": [], "ok": False, "failed_stage": None, "hint": None}
        self.d.update(meta)

    def stage(self, stage, ok, ms=None, err=None, **extra):
        rec = {"stage": stage, "ok": ok}
        if ms is not None: rec["ms"] = round(ms, 1)
        if err:
            rec["err"] = err[0]; rec["err_detail"] = str(err[1])[:200]
        rec.update(extra)
        self.d["stages"].append(rec)
        if not ok and self.d["failed_stage"] is None:
            self.d["failed_stage"] = stage
            if err:
                self.d["hint"] = HINTS.get((stage, err[0]))
        return ok

    def finish(self):
        self.d["ok"] = self.d["failed_stage"] is None and bool(self.d["stages"])
        return self.d


# ----------------------------- обфускация MTProto -----------------------------
_BAD_FIRST = {0x44414548, 0x54534F50, 0x20544547, 0x4954504F, 0x02010316, 0xDDDDDDDD, 0xEEEEEEEE}


class Obf2:
    """obfuscated2 (клиентская сторона). secret=None - прямое соединение с DC/WS, иначе - режим MTProto-прокси."""
    def __init__(self, dc, proto=0xEEEEEEEE, secret=None):
        while True:
            init = bytearray(os.urandom(64))
            if init[0] == 0xEF: continue
            if struct.unpack("<I", bytes(init[:4]))[0] in _BAD_FIRST: continue
            if init[4:8] == b"\x00\x00\x00\x00": continue
            break
        init[56:60] = struct.pack("<I", proto)
        init[60:62] = struct.pack("<h", dc)
        rev = bytes(init[8:56])[::-1]
        ek, eiv, dk, div = bytes(init[8:40]), bytes(init[40:56]), rev[:32], rev[32:48]
        if secret:
            ek = hashlib.sha256(ek + secret).digest()
            dk = hashlib.sha256(dk + secret).digest()
        self.enc = Cipher(algorithms.AES(ek), modes.CTR(eiv)).encryptor()
        self.dec = Cipher(algorithms.AES(dk), modes.CTR(div)).decryptor()
        enc_init = self.enc.update(bytes(init))
        self.header = bytes(init[:56]) + enc_init[56:64]

    def e(self, data): return self.enc.update(data)
    def d(self, data): return self.dec.update(data)


def build_req_pq():
    nonce = os.urandom(16)
    msg_id = int(time.time() * (2 ** 32)) & ~3
    body = struct.pack("<I", REQ_PQ_MULTI) + nonce
    return struct.pack("<qqI", 0, msg_id, len(body)) + body


def frame_intermediate(payload, padded=False):
    if padded:
        payload += os.urandom(os.urandom(1)[0] % 4)
    return struct.pack("<I", len(payload)) + payload


def parse_secret(s):
    s = (s or "").strip().lower()
    if s.startswith("dd") and len(s) == 34: s = s[2:]
    if len(s) == 32:
        try: return bytes.fromhex(s)
        except ValueError: return None
    return None


def check_res_pq(plain):
    """plain = расшифрованный ответ после 4-байтной длины. Возвращает True, если это resPQ."""
    return len(plain) >= 24 and struct.unpack("<I", plain[20:24])[0] == RES_PQ


# ----------------------------- транспорты -----------------------------
class RawTransport:
    def __init__(self, sock): self.s = sock
    def send(self, b): self.s.sendall(b)
    def recv_exact(self, n):
        buf = b""
        while len(buf) < n:
            c = self.s.recv(n - len(buf))
            if not c: raise EOFError("closed")
            buf += c
        return buf
    def close(self):
        try: self.s.close()
        except Exception: pass


class WsTransport:
    def __init__(self, sock): self.s = sock; self.buf = b""
    def send(self, data):
        hdr = bytearray([0x82]); n = len(data); mask = os.urandom(4)
        if n < 126: hdr.append(0x80 | n)
        elif n < 65536: hdr.append(0x80 | 126); hdr += struct.pack(">H", n)
        else: hdr.append(0x80 | 127); hdr += struct.pack(">Q", n)
        self.s.sendall(bytes(hdr) + mask + bytes(b ^ mask[i % 4] for i, b in enumerate(data)))
    def _need(self, n):
        while len(self.buf) < n:
            c = self.s.recv(4096)
            if not c: raise EOFError("closed")
            self.buf += c
    def _frame(self):
        self._need(2); b1, b2 = self.buf[0], self.buf[1]; ln = b2 & 0x7F; off = 2
        if ln == 126: self._need(4); ln = struct.unpack(">H", self.buf[2:4])[0]; off = 4
        elif ln == 127: self._need(10); ln = struct.unpack(">Q", self.buf[2:10])[0]; off = 10
        self._need(off + ln); data = self.buf[off:off + ln]; self.buf = self.buf[off + ln:]
        return b1 & 0x0F, data
    def recv_exact(self, n):
        out = b""
        while len(out) < n:
            op, data = self._frame()
            if op == 8: raise EOFError("closed")
            if op in (1, 2, 0): out += data
        if len(out) > n: self.buf = b"" + self.buf  # лишние байты не ожидаем для req_pq
        return out[:n]
    def close(self):
        try: self.s.close()
        except Exception: pass


def mtproto_roundtrip(transport, dc, secret=None, padded=False, timeout=8):
    """Отправить req_pq_multi по обфусцированному транспорту, дождаться resPQ. -> (ok, ms, detail)"""
    obf = Obf2(dc, proto=0xDDDDDDDD if padded else 0xEEEEEEEE, secret=secret)
    t0 = now_ms()
    transport.send(obf.header + obf.e(frame_intermediate(build_req_pq(), padded)))
    ln = struct.unpack("<I", obf.d(transport.recv_exact(4)))[0]
    if ln > 4096 or ln < 24:
        return False, now_ms() - t0, "странная длина ответа %d (возможно, не MTProto)" % ln
    plain = obf.d(transport.recv_exact(ln))
    return check_res_pq(plain), now_ms() - t0, "resPQ" if check_res_pq(plain) else "ответ не resPQ"


# ----------------------------- прямые пробы с ПК -----------------------------
def _connect(host, port, timeout, res):
    t = now_ms()
    try:
        ip = socket.getaddrinfo(host, port, socket.AF_INET, socket.SOCK_STREAM)[0][4][0] if not host.replace(".", "").isdigit() else host
        res.stage("dns", True, now_ms() - t, ip=ip)
    except Exception as e:
        res.stage("dns", False, now_ms() - t, (classify_exc(e), e)); return None, None
    t = now_ms()
    try:
        s = socket.create_connection((ip, port), timeout=timeout)
        s.settimeout(timeout)
        res.stage("tcp", True, now_ms() - t, ip=ip)
        return s, ip
    except Exception as e:
        res.stage("tcp", False, now_ms() - t, (classify_exc(e), e)); return None, ip


def _tls(sock, sni, res, timeout, verify=True):
    t = now_ms()
    ctx = ssl.create_default_context()
    if not verify:
        ctx.check_hostname = False; ctx.verify_mode = ssl.CERT_NONE
    try:
        tls = ctx.wrap_socket(sock, server_hostname=sni)
        res.stage("tls", True, now_ms() - t, version=tls.version(), cipher=tls.cipher()[0] if tls.cipher() else None)
        return tls
    except ssl.SSLCertVerificationError as e:
        res.stage("tls", False, now_ms() - t, ("tls_cert", e)); return None
    except Exception as e:
        res.stage("tls", False, now_ms() - t, (classify_exc(e), e)); return None


def _ws_upgrade(tls, host, res, path="/apiws"):
    t = now_ms()
    key = base64.b64encode(os.urandom(16)).decode()
    req = ("GET %s HTTP/1.1\r\nHost: %s\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: %s\r\n"
           "Sec-WebSocket-Version: 13\r\nSec-WebSocket-Protocol: binary\r\nOrigin: https://web.telegram.org\r\n\r\n") % (path, host, key)
    try:
        tls.sendall(req.encode())
        data = b""
        while b"\r\n\r\n" not in data and len(data) < 8192:
            c = tls.recv(2048)
            if not c: raise EOFError("closed")
            data += c
        status = data.split(b"\r\n", 1)[0].decode("latin1")
        ok = " 101 " in status + " "
        res.stage("ws", ok, now_ms() - t, status=status, **({} if ok else {"err": ("ws_status", status), "err_detail": status}))
        if not ok and res.d["failed_stage"] is None:
            res.d["failed_stage"] = "ws"
        return ok
    except Exception as e:
        res.stage("ws", False, now_ms() - t, (classify_exc(e), e)); return False


def probe_tcp(name, host, port=443, timeout=6):
    r = Result(name, kind="tcp", target="%s:%d" % (host, port))
    s, _ = _connect(host, port, timeout, r)
    if s: s.close()
    return r.finish()


def probe_https(name, host, timeout=6, via_socks=None, verify=True):
    """DNS->TCP->TLS(SNI)->HTTP HEAD. via_socks=('127.0.0.1', port) - через SOCKS5 (например, ByeDPI)."""
    r = Result(name, kind="https", target=host, via=("socks5://%s:%d" % via_socks) if via_socks else "direct")
    if via_socks:
        s = socks5_open(via_socks, host, 443, timeout, r)
    else:
        s, _ = _connect(host, 443, timeout, r)
    if not s: return r.finish()
    tls = _tls(s, host, r, timeout, verify)
    if not tls:
        s.close(); return r.finish()
    t = now_ms()
    try:
        tls.sendall(("HEAD / HTTP/1.1\r\nHost: %s\r\nUser-Agent: Mozilla/5.0\r\nConnection: close\r\n\r\n" % host).encode())
        line = tls.recv(512).split(b"\r\n", 1)[0].decode("latin1")
        r.stage("http", line.startswith("HTTP/"), now_ms() - t, status=line) if line else r.stage("http", False, now_ms() - t, ("closed_by_peer", "пустой ответ"))
    except Exception as e:
        r.stage("http", False, now_ms() - t, (classify_exc(e), e))
    finally:
        try: tls.close()
        except Exception: pass
    return r.finish()


def probe_ws(name, ws_host, dc, timeout=8, do_mtproto=True, via_socks=None):
    r = Result(name, kind="ws", target=ws_host, dc=dc, via=("socks5://%s:%d" % via_socks) if via_socks else "direct")
    if via_socks:
        s = socks5_open(via_socks, ws_host, 443, timeout, r)
    else:
        s, _ = _connect(ws_host, 443, timeout, r)
    if not s: return r.finish()
    tls = _tls(s, ws_host, r, timeout)
    if not tls: s.close(); return r.finish()
    if not _ws_upgrade(tls, ws_host, r): tls.close(); return r.finish()
    if do_mtproto and HAVE_CRYPTO:
        t = now_ms()
        try:
            ok, ms, det = mtproto_roundtrip(WsTransport(tls), dc, None, False, timeout)
            r.stage("mtproto", ok, ms, None if ok else ("closed_by_peer", det), detail=det)
        except Exception as e:
            r.stage("mtproto", False, now_ms() - t, (classify_exc(e), e))
    elif do_mtproto:
        r.d["note"] = "MTProto-стадия пропущена: не установлен пакет cryptography"
    try: tls.close()
    except Exception: pass
    return r.finish()


def probe_dc_tcp(name, ip, dc, timeout=8, do_mtproto=True, via_socks=None):
    """Прямой TCP до IP датацентра :443 + req_pq (без WS)."""
    r = Result(name, kind="dc_tcp", target="%s:443" % ip, dc=dc, via=("socks5://%s:%d" % via_socks) if via_socks else "direct")
    s = socks5_open(via_socks, ip, 443, timeout, r) if via_socks else _connect(ip, 443, timeout, r)[0]
    if not s: return r.finish()
    if do_mtproto and HAVE_CRYPTO:
        t = now_ms()
        try:
            ok, ms, det = mtproto_roundtrip(RawTransport(s), dc, None, False, timeout)
            r.stage("mtproto", ok, ms, None if ok else ("closed_by_peer", det), detail=det)
        except Exception as e:
            r.stage("mtproto", False, now_ms() - t, (classify_exc(e), e))
    s.close()
    return r.finish()


# ----------------------------- SOCKS5 -----------------------------
def socks5_open(proxy, host, port, timeout, res=None):
    """Открыть соединение через SOCKS5 (без авторизации). Стадии пишет в res, если он передан."""
    t = now_ms()
    try:
        s = socket.create_connection(proxy, timeout=timeout); s.settimeout(timeout)
        if res: res.stage("proxy_tcp", True, now_ms() - t)
    except Exception as e:
        if res: res.stage("proxy_tcp", False, now_ms() - t, (classify_exc(e), e))
        return None
    t = now_ms()
    try:
        s.sendall(b"\x05\x01\x00")
        if s.recv(2) != b"\x05\x00": raise EOFError("closed: SOCKS5 greeting rejected")
        h = host.encode()
        try:
            addr = b"\x01" + socket.inet_aton(host)
        except OSError:
            addr = b"\x03" + bytes([len(h)]) + h
        s.sendall(b"\x05\x01\x00" + addr + struct.pack(">H", port))
        rep = s.recv(4)
        if len(rep) < 4 or rep[1] != 0:
            raise ConnectionRefusedError("SOCKS5 rep=0x%02x" % (rep[1] if len(rep) > 1 else 255))
        skip = {1: 6, 4: 18}.get(rep[3])
        if skip is None: skip = s.recv(1)[0] + 2
        s.recv(skip)
        if res: res.stage("socks5_connect", True, now_ms() - t, target="%s:%d" % (host, port))
        return s
    except Exception as e:
        if res: res.stage("socks5_connect", False, now_ms() - t, (classify_exc(e), e))
        try: s.close()
        except Exception: pass
        return None


def socks5_probe_only(proxy, timeout=3):
    """Отвечает ли порт как SOCKS5-сервер (05 00)? -> True/False/None."""
    try:
        s = socket.create_connection(proxy, timeout=timeout); s.settimeout(timeout)
        s.sendall(b"\x05\x01\x00"); d = s.recv(2); s.close()
        return d == b"\x05\x00"
    except Exception:
        return None


def probe_app_mtproto(name, local_port, dc, secret_hex, timeout=10):
    """Через локальный MTProto-фронтенд WS-прокси приложения (adb forward -> 127.0.0.1:порт)."""
    r = Result(name, kind="app_mtproto", target="127.0.0.1:%d (adb forward)" % local_port, dc=dc)
    sec = parse_secret(secret_hex)
    if not HAVE_CRYPTO:
        r.d["note"] = "нет пакета cryptography"; return r.finish()
    if sec is None:
        r.d["note"] = "секрет не задан/неверный формат (ожидается 32 hex или dd+32 hex)"; r.d["skipped"] = True; return r.finish()
    s, _ = _connect("127.0.0.1", local_port, timeout, r)
    if not s: return r.finish()
    t = now_ms()
    try:
        ok, ms, det = mtproto_roundtrip(RawTransport(s), dc, sec, True, timeout)
        r.stage("mtproto", ok, ms, None if ok else ("closed_by_peer", det), detail=det)
    except Exception as e:
        r.stage("mtproto", False, now_ms() - t, (classify_exc(e), e))
    s.close()
    return r.finish()


def probe_app_socks(name, local_port, dc, ip, timeout=10):
    """Через локальный SOCKS5-фронтенд (если в приложении выбран тип прокси SOCKS5)."""
    return probe_dc_tcp(name, ip, dc, timeout, True, via_socks=("127.0.0.1", local_port))


def throughput_via_socks(proxy, host="speed.cloudflare.com", path="/__down?bytes=2000000", timeout=15):
    """Скорость скачивания через SOCKS5 (ByeDPI). Небольшой объём (2 МБ), чтобы не грузить сеть."""
    r = Result("throughput", kind="throughput", target=host, via="socks5://%s:%d" % proxy)
    s = socks5_open(proxy, host, 443, timeout, r)
    if not s: return r.finish()
    tls = _tls(s, host, r, timeout)
    if not tls: return r.finish()
    t = now_ms(); got = 0
    try:
        tls.sendall(("GET %s HTTP/1.1\r\nHost: %s\r\nConnection: close\r\n\r\n" % (path, host)).encode())
        while True:
            c = tls.recv(65536)
            if not c: break
            got += len(c)
        dt = (now_ms() - t) / 1000.0
        r.stage("download", got > 100000, dt * 1000, bytes=got, kbps=round(got * 8 / 1000 / max(dt, 0.001), 1))
    except Exception as e:
        r.stage("download", False, now_ms() - t, (classify_exc(e), e), bytes=got)
    return r.finish()
