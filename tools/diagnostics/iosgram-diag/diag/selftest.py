"""Самопроверка БЕЗ телефона: эмулятор устройства + локальные «серверы». Проверяет, что код работает (парсеры, охранник, пробы,
сценарии, отчёт). НЕ доказывает совместимость с реальным Telegram/Android - это покажет только запуск на устройстве."""
import hashlib, os, re, shutil, socket, struct, sys, tempfile, threading, time, types
from . import netprobe as npb
from .adb import Adb, ForbiddenCommand
from .redact import Redactor
from .device import parse_proc_net_tcp, classify_ip

DPI_PORT, WS_PORT, SECRET = 41234, 1080, bytes.fromhex("0123456789abcdef0123456789abcdef")


class FakeProc:
    def __init__(self, lines):
        import io
        self.stdout = io.BytesIO(("\n".join(lines) + "\n").encode()); self.terminate = lambda: None; self.wait = lambda timeout=None: 0


class FakeAdb(Adb):
    def __init__(self):
        super().__init__("fake-adb", serial="192.168.1.15:37123"); self.n = 0; self.pid = 12345; self.killed = False
        self.calls = []

    def run(self, args, timeout=30, with_serial=True):
        if args[:1] == ["version"]: return 0, "Android Debug Bridge version 1.0.41\n", ""
        if args[:1] == ["get-state"]: return 0, "device\n", ""
        if args[:1] == ["devices"]: return 0, "List of devices attached\n192.168.1.15:37123 device\n", ""
        if args[:1] == ["pull"]: return 1, "", "fake"
        return 0, "", ""

    def forward(self, lp, rp): return True
    def forward_remove(self, lp): pass

    def popen_logcat(self, a):
        t = time.time()
        return FakeProc(["%.3f %d 1 I IosgramByeDPI: listening 127.0.0.1:%d ipv4=true debug=false args=-Ku -a1 -An -o1 -At,r,s -d1" % (t, self.pid, DPI_PORT),
                         "%.3f %d 1 I TgWsProxy: Policy changed gen 1->2 selected_backend=cf_proxy_ws" % (t, self.pid),
                         "%.3f %d 1 I TgWsProxy: Worker TLS switched path host=x.workers.dev via_byedpi=true PrivateKey = AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=" % (t, self.pid),
                         "%.3f %d 2 E AndroidRuntime: FATAL EXCEPTION: main" % (t, self.pid)])

    def shell(self, cmd, timeout=30, check=False):
        self._guard(cmd); self.n += 1; self.calls.append(cmd)
        if "force-stop" in cmd: self.killed = True; return ""
        if cmd.startswith("monkey"): self.killed = False; return "Events injected: 1"
        if cmd.startswith("pidof"): return "" if self.killed else str(self.pid)
        if cmd.startswith("P=$(pidof"):
            if self.killed: return "PID=\n"
            return "PID=%d\n%d (org.telegram) S 1 1 1 0 -1 0 0 0 0 0 %d %d 0 0 20 0 60 0 1 1 1\nVmRSS:\t 300000 kB\nThreads:\t 60\n" % (self.pid, self.pid, self.n * 10, self.n * 5)
        if "ro.product.manufacturer" in cmd: return "samsung\n"
        if "ro.product.model" in cmd: return "SM-A556E\n"
        if "getprop ro.build.version.release" in cmd: return "17\n"
        if "getprop ro.build.version.sdk" in cmd: return "37\n"
        if cmd.startswith("getprop"): return "x\n"
        if "grep -m1 userId=" in cmd: return "    userId=10345\n"
        if "versionName" in cmd: return "    versionCode=7430\n    versionName=34.7\n"
        if cmd.strip() == "settings get global private_dns_mode": return "hostname\n"
        if cmd.strip() == "settings get global private_dns_specifier": return "dns.example.test\n"
        if cmd.startswith("cat /proc/net/tcp6"): return "  sl local rem st\n"
        if cmd.startswith("cat /proc/net/tcp"):
            def row(i, la, lp, ra, rp, st, uid): return "  %d: %s:%04X %s:%04X %s 00000000:00000000 00:00000000 00000000 %d 0 %d 1 0\n" % (i, la, lp, ra, rp, st, uid, 1000 + i)
            return ("  sl  local_address rem_address   st tx_queue rx_queue tr tm->when retrnsmt   uid  timeout inode\n" + row(0, "0100007F", WS_PORT, "00000000", 0, "0A", 10345) +
                    row(1, "0100007F", DPI_PORT, "00000000", 0, "0A", 10345) + row(2, "0F01A8C0", 50000, "33A79A95", 443, "01", 10345) +
                    row(3, "0100007F", 55555, "0100007F", DPI_PORT, "01", 10345) + row(4, "0F01A8C0", 50001, "A29F8C68", 443, "01", 10345))
        if cmd.startswith("dumpsys meminfo"):
            return "** MEMINFO **\n           TOTAL PSS: %d            TOTAL RSS: 310000\n Java Heap: 30000\n Native Heap: %d\n Views: 12\n Activities: 2\n" % (200000 + self.n * 20, 60000 + self.n * 15)
        if cmd.startswith("dumpsys battery"): return "  level: 77\n  temperature: 331\n  status: 3\n"
        if cmd.startswith("top -H"): return "  TID USER  %CPU NAME\n 100 u0a345 3.0 ciadpi\n 101 u0a345 1.0 tgws-go\n"
        if "task/*/comm" in cmd: return "  20 GoWorker\n  3 ciadpi\n  5 RenderThread\n"
        if "wc -l" in cmd and "task" in cmd: return "60\n"
        if "wc -l" in cmd and "/fd" in cmd: return "0\n"
        if cmd.startswith("cat /proc/") and "/stat" in cmd: return "%d (org) S 1 1 1 0 -1 0 0 0 0 0 %d %d 0 0 20\n" % (self.pid, self.n * 10, self.n * 5)
        if cmd.startswith("date +%s"): return str(int(time.time())) + "\n"
        if "dumpsys connectivity" in cmd: return ""
        if cmd.startswith("ls /sys/class/net"): return "wlan0 lo dummy0\n"
        if "ResumedActivity" in cmd: return "ResumedActivity: org.telegram.messenger.iosui/org.telegram.ui.LaunchActivity\n"
        if cmd.startswith("ping"): return "PING x (149.154.167.51) 56(84) bytes of data.\n64 bytes from x: time=21.5 ms\n1 packets transmitted, 1 received\n"
        if "batterystats" in cmd: return "  Uid u0a345: 12.5 ( cpu=5 )\n"
        if "dumpsys gfxinfo" in cmd: return "Total frames rendered: 1000\nJanky frames: 40 (4.00%)\n50th percentile: 6ms\n90th percentile: 12ms\n95th percentile: 17ms\n99th percentile: 40ms\n"
        return ""


def _serve_mtproto_front(port):
    from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes
    ls = socket.socket(); ls.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1); ls.bind(("127.0.0.1", port)); ls.listen(8)
    def handle(c):
        try:
            h = b""
            while len(h) < 64: h += c.recv(64 - len(h))
            rev = h[8:56][::-1]; ek, dk = hashlib.sha256(h[8:40] + SECRET).digest(), hashlib.sha256(rev[:32] + SECRET).digest()
            dec = Cipher(algorithms.AES(ek), modes.CTR(h[40:56])).decryptor(); enc = Cipher(algorithms.AES(dk), modes.CTR(rev[32:48])).encryptor(); dec.update(h)
            b = b""
            while len(b) < 4: b += c.recv(4 - len(b))
            ln = struct.unpack("<I", dec.update(b))[0]; body = b""
            while len(body) < ln: body += c.recv(ln - len(body))
            dec.update(body)
            resp = struct.pack("<qqI", 0, 1, 56) + struct.pack("<I", npb.RES_PQ) + os.urandom(52)
            c.sendall(enc.update(struct.pack("<I", len(resp)) + resp))
        except Exception: pass
        finally: c.close()
    def loop():
        while True:
            try: c, _ = ls.accept()
            except OSError: return
            threading.Thread(target=handle, args=(c,), daemon=True).start()
    threading.Thread(target=loop, daemon=True).start(); return ls


def _serve_fake_socks(port):
    ls = socket.socket(); ls.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1); ls.bind(("127.0.0.1", port)); ls.listen(8)
    def handle(c):
        try:
            c.recv(3); c.sendall(b"\x05\x00"); c.recv(512); c.sendall(b"\x05\x05\x00\x01\x00\x00\x00\x00\x00\x00")  # connection refused: нет внешней сети
        except Exception: pass
        finally: c.close()
    def loop():
        while True:
            try: c, _ = ls.accept()
            except OSError: return
            threading.Thread(target=handle, args=(c,), daemon=True).start()
    threading.Thread(target=loop, daemon=True).start(); return ls


def run():
    ok = True
    def check(name, cond, extra=""):
        nonlocal ok
        print("  [%s] %s %s" % ("OK " if cond else "FAIL", name, extra), flush=True); ok = ok and bool(cond)
    print("== Самопроверка iosgram-diag ==", flush=True)
    a = Adb("x")
    for cmd, bad in (("settings put global private_dns_mode off", True), ("settings get global private_dns_mode", False), ("svc wifi disable", True), ("su -c id", True), ("pm clear x", True), ("dumpsys meminfo p", False)):
        try: a._guard(cmd); blocked = False
        except ForbiddenCommand: blocked = True
        check("охранник: '%s'" % cmd, blocked == bad)
    r = Redactor(); t = r.text("PrivateKey = abcdef\nhttps://a.b.workers.dev 192.168.1.50 +7 912 345 67 89 123456789:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA")
    check("маскирование секретов", all(x not in t for x in ("abcdef", "a.b.workers", "912 345", "AAAAAAAAAAAAAAAA")))
    check("парсер /proc/net/tcp + классификация", classify_ip("149.154.167.51") == "telegram_dc" and classify_ip("104.16.1.1") == "cloudflare")
    if not npb.HAVE_CRYPTO:
        print("  [SKIP] нет пакета cryptography - MTProto-проверки пропущены (pip install cryptography)"); return 1
    # WS-кадры
    a1, b1 = socket.socketpair(); ws = npb.WsTransport(a1); ws.send(b"hello-ws"); hdr = b1.recv(2); ln = hdr[1] & 0x7F; mask = b1.recv(4); pl = bytes(x ^ mask[i % 4] for i, x in enumerate(b1.recv(ln)))
    b1.sendall(bytes([0x82, 5]) + b"reply"); check("WebSocket-кадры (маска/разбор)", pl == b"hello-ws" and ws.recv_exact(5) == b"reply")
    # поднимаем «телефонные» порты на localhost
    s1 = _serve_mtproto_front(40000 + WS_PORT % 20000); s2 = _serve_fake_socks(40000 + DPI_PORT % 20000)
    # быстрые отказы для внешней сети
    real_gai, real_cc = socket.getaddrinfo, socket.create_connection
    socket.getaddrinfo = lambda h, *aa, **kw: real_gai(h, *aa, **kw) if h in ("127.0.0.1", "localhost") else (_ for _ in ()).throw(socket.gaierror(-2, "nodename nor servname"))
    def cc(addr, timeout=None, *aa, **kw):
        if addr[0] not in ("127.0.0.1",): raise socket.timeout("timed out")
        return real_cc(addr, timeout, *aa, **kw)
    socket.create_connection = cc
    real_sleep = time.sleep; time.sleep = lambda x: real_sleep(min(x, 0.02))
    tmp = tempfile.mkdtemp(prefix="diagtest_")
    try:
        from .session import Session
        from .scenarios import UI, run_matrix, stress_cycles
        from . import report
        adb = FakeAdb(); sess = Session(adb, "org.telegram.messenger.iosui", tmp, "selftest", mt_secret="dd" + SECRET.hex(), ws_port=WS_PORT)
        sess.start()
        obs = sess.observe("S01_all_off", settle=0)
        p = obs["probes"]
        check("порты определены (WS/ByeDPI)", p["ports"]["ws_proxy"] == WS_PORT and p["ports"]["byedpi"] == DPI_PORT, str(p["ports"]))
        check("MTProto через локальный прокси (adb forward, эмулятор)", all(r["ok"] for r in p["via_app_ws_proxy"]) and p["via_app_ws_proxy"], "")
        check("отказ внешней сети классифицируется по стадиям", all(r["failed_stage"] in ("dns", "tcp") for r in p["direct"]))
        check("через ByeDPI: отказ SOCKS5 -> стадия socks5_connect", all(r["failed_stage"] == "socks5_connect" for r in p["via_byedpi"]))
        m = run_matrix(sess, UI(auto_yes=True, log=lambda *a: None), which=["S02", "S04", "S05", "S11", "S12", "S13", "S10"])
        check("матрица: S12 автовосстановление определено", m.get("S12", {}).get("auto_recovered") is True, str({k: v for k, v in m.get("S12", {}).items() if k in ("status", "error")}))
        check("матрица: S10 пропущен без USB с причиной", m.get("S10", {}).get("status") == "skipped")
        st = stress_cycles(sess, UI(auto_yes=True, log=lambda *a: None), cycles=4, restarts=2)
        check("стресс: наклон PSS посчитан", st["pss_slope_kb_per_cycle"] is not None)
        real_sleep(1.0); sess.stop()
        check("Private DNS не менялся", sess.private_dns_ok is True)
        summ = report.build_report(sess, m, {})
        rp = open(os.path.join(sess.dir, "ai_report.md"), encoding="utf-8").read()
        check("отчёт создан и содержит выводы", "## 2. Выводы" in rp and len(summ["findings"]) > 0, "(находок: %d)" % len(summ["findings"]))
        check("секреты не попали в логи", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=" not in open(os.path.join(sess.dir, "logs", "logcat_proxy.txt"), encoding="utf-8").read())
        check("краш из лога найден", summ["log_stats"].get("fatal", 0) >= 1)
        # загрузка в «GitHub» (локальный bare-репозиторий), включая нарезку большого файла и защиту main
        import subprocess
        from . import github as gh
        if shutil.which("git"):
            bare = os.path.join(tmp, "remote.git"); seed = os.path.join(tmp, "seed")
            subprocess.run(["git", "init", "-q", "--bare", "-b", "main", bare], check=True); subprocess.run(["git", "clone", "-q", bare, seed], capture_output=True)
            open(os.path.join(seed, "README.md"), "w").write("x"); env = {"GIT_AUTHOR_NAME": "t", "GIT_AUTHOR_EMAIL": "t@t", "GIT_COMMITTER_NAME": "t", "GIT_COMMITTER_EMAIL": "t@t"}
            for cmd in (["git", "add", "."], ["git", "commit", "-q", "-m", "init"], ["git", "push", "-q", "origin", "HEAD:main"]):
                subprocess.run(cmd, cwd=seed, env={**os.environ, **env}, capture_output=True)
            with open(os.path.join(sess.dir, "traces", "big.bin"), "wb") as f: f.write(os.urandom(1024) * (55 * 1024))   # ~55 МБ -> должен быть разрезан
            open(os.path.join(sess.dir, "logs", "leak.txt"), "w").write("PrivateKey = ZZZZZZZZ\n")
            try:
                gh.Uploader("o/r", "main", os.path.join(tmp, "w0"), local_url="file://" + bare).prepare_clone(); check("запрет загрузки в main", False)
            except gh.UploadError: check("запрет загрузки в main", True)
            res = gh.full_upload("o/r", "diag", sess.dir, os.path.dirname(os.path.dirname(os.path.abspath(__file__))), os.path.join(tmp, "w1"), log=lambda *a: None, local_url="file://" + bare)
            heads = subprocess.run(["git", "ls-remote", "--heads", bare], capture_output=True, encoding="utf-8").stdout
            check("ветка diag создана, main не тронут", "refs/heads/diag" in heads and heads.count("refs/heads/main") == 1)
            check("большой файл разрезан на части", "big.bin" in res["split_files"])
            body = subprocess.run(["git", "--git-dir", bare, "show", "diag:diagnostics/runs/%s/logs/leak.txt" % os.path.basename(sess.dir)], capture_output=True, encoding="utf-8").stdout
            check("повторная чистка секретов перед отправкой", "ZZZZZZZZ" not in body)
            shutil.copytree(sess.dir, sess.dir + "-b"); root_tool = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
            try:
                r2 = gh.full_upload("o/r", "diag", sess.dir + "-b", root_tool, os.path.join(tmp, "w1"), log=lambda *a: None, local_url="file://" + bare)
                r3 = gh.full_upload("o/r", "diag", sess.dir + "-b", root_tool, os.path.join(tmp, "w2"), log=lambda *a: None, local_url="file://" + bare, do_test=False)
                n = subprocess.run(["git", "--git-dir", bare, "rev-list", "--count", "diag"], capture_output=True, encoding="utf-8").stdout.strip()
                check("повторная загрузка в существующую ветку (кэш и свежий клон), без force", r2["commit"] != res["commit"] and int(n) >= 4, "коммитов в diag: %s" % n)
            except Exception as e:
                check("повторная загрузка в существующую ветку", False, str(e)[:300])
        else:
            print("  [SKIP] git не найден - проверка загрузки пропущена")
        print("  Находки в тестовом прогоне:", [f["id"] for f in summ["findings"]])
    finally:
        socket.getaddrinfo, socket.create_connection = real_gai, real_cc; time.sleep = real_sleep
        s1.close(); s2.close(); shutil.rmtree(tmp, ignore_errors=True)
    print("== РЕЗУЛЬТАТ: %s ==" % ("ВСЁ В ПОРЯДКЕ" if ok else "ЕСТЬ ОШИБКИ"))
    return 0 if ok else 1
