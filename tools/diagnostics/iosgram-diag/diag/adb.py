"""Обёртка над ADB. Главное правило: Private DNS и любые DNS-настройки менять НЕЛЬЗЯ.
Охранник _guard() блокирует опасные команды на уровне кода, а не «по договорённости»."""
import os, re, shutil, subprocess, sys, time

class AdbError(Exception):
    pass

class ForbiddenCommand(AdbError):
    pass

# Любая shell-команда, подходящая под эти шаблоны, отклоняется ДО отправки на телефон.
_FORBIDDEN = [
    (r"private_dns", "доступ к Private DNS через shell запрещён (даже чтение делается только через settings get)"),
    (r"\bsettings\s+(put|delete)\b", "запись системных настроек запрещена"),
    (r"\bresetprop\b|\bsetprop\b", "запись системных свойств запрещена"),
    (r"\bsu\b\s|^su$|\bmagisk\b", "root запрещён"),
    (r"\bpm\s+(clear|uninstall|disable|disable-user|hide|suspend)\b", "удаление/очистка данных приложения запрещены"),
    (r"\bcmd\s+(connectivity|netd|dnsresolver)\b", "изменение сетевых политик запрещено"),
    (r"\b(reboot|recovery|bootloader|fastboot|wipe|factory)\b", "перезагрузка/сброс запрещены"),
    (r"\bip\s+(rule|route|link|addr)\s+(add|del|delete|set|flush|replace)\b", "изменение маршрутов запрещено"),
    (r"\biptables\b|\bip6tables\b", "изменение firewall запрещено"),
    (r"\brm\s+-[a-zA-Z]*r", "рекурсивное удаление запрещено"),
]
_WIFI_RX = re.compile(r"\bsvc\s+(wifi|data)\b")
_GUARD = [(re.compile(p, re.I), why) for p, why in _FORBIDDEN]


def find_adb(explicit=None):
    cands = []
    if explicit:
        cands.append(explicit)
    here = os.path.dirname(os.path.abspath(__file__))
    root = os.path.dirname(here)
    exe = "adb.exe" if os.name == "nt" else "adb"
    cands += [os.path.join(root, "platform-tools", exe), os.path.join(os.getcwd(), "platform-tools", exe)]
    w = shutil.which("adb")
    if w:
        cands.append(w)
    if os.name == "nt":
        for base in (os.environ.get("LOCALAPPDATA", ""), os.environ.get("USERPROFILE", ""), "C:\\"):
            if base:
                cands += [os.path.join(base, "Android", "Sdk", "platform-tools", exe),
                          os.path.join(base, "platform-tools", exe), os.path.join(base, "adb", exe)]
    for c in cands:
        if c and os.path.isfile(c):
            return c
    return None


class Adb:
    def __init__(self, path, serial=None, timeline=None):
        self.path = path
        self.serial = serial
        self.tl = timeline
        self.last_endpoint = serial if serial and ":" in serial else None
        self.allow_wifi_toggle = False

    # ---------- низкоуровневое ----------
    def _base(self, with_serial=True):
        cmd = [self.path]
        if with_serial and self.serial:
            cmd += ["-s", self.serial]
        return cmd

    def run(self, args, timeout=30, with_serial=True):
        try:
            p = subprocess.run(self._base(with_serial) + list(args), capture_output=True, timeout=timeout,
                               encoding="utf-8", errors="replace")
            return p.returncode, p.stdout, p.stderr
        except subprocess.TimeoutExpired:
            return 124, "", "timeout"
        except FileNotFoundError:
            raise AdbError("adb не найден: %s" % self.path)

    def _guard(self, cmd):
        for rx, why in _GUARD:
            if rx.search(cmd):
                # единственное исключение: «settings get global private_dns_*» - только чтение
                if "private_dns" in cmd and re.fullmatch(r"\s*settings\s+get\s+global\s+private_dns_(mode|specifier)\s*", cmd):
                    return
                raise ForbiddenCommand("Заблокировано охранником: %s  [%s]" % (cmd[:120], why))
        if _WIFI_RX.search(cmd) and not self.allow_wifi_toggle:
            raise ForbiddenCommand("svc wifi/data разрешены только в сценарии 'цикл Wi-Fi' с USB-подключением")

    def shell(self, cmd, timeout=30, check=False):
        self._guard(cmd)
        rc, out, err = self.run(["shell", cmd], timeout=timeout)
        if check and rc != 0:
            raise AdbError("shell '%s' rc=%s err=%s" % (cmd[:80], rc, err.strip()[:200]))
        return out if out else (err if rc != 0 else "")

    def shell_rc(self, cmd, timeout=30):
        self._guard(cmd)
        rc, out, err = self.run(["shell", cmd], timeout=timeout)
        return rc, out, err

    # ---------- подключение ----------
    def devices(self):
        rc, out, _ = self.run(["devices", "-l"], with_serial=False, timeout=15)
        res = []
        for line in out.splitlines()[1:]:
            parts = line.split()
            if len(parts) >= 2:
                res.append({"serial": parts[0], "state": parts[1], "info": " ".join(parts[2:])})
        return res

    def version(self):
        rc, out, _ = self.run(["version"], with_serial=False, timeout=10)
        return out.strip().splitlines()[0] if out.strip() else "?"

    def pair(self, hostport, code):
        rc, out, err = self.run(["pair", hostport, code], with_serial=False, timeout=30)
        return rc == 0 and "Successfully" in (out + err), (out + err).strip()

    def connect(self, hostport):
        rc, out, err = self.run(["connect", hostport], with_serial=False, timeout=20)
        ok = "connected" in (out + err).lower() and "cannot" not in (out + err).lower() and "failed" not in (out + err).lower()
        if ok:
            self.serial = hostport
            self.last_endpoint = hostport
        return ok, (out + err).strip()

    def is_usb(self):
        return bool(self.serial) and ":" not in self.serial

    def ready(self):
        if not self.serial:
            return False
        rc, out, _ = self.run(["get-state"], timeout=8)
        return rc == 0 and out.strip() == "device"

    def ensure(self, attempts=3):
        """Проверить связь, при потере - переподключиться к последнему ip:port."""
        for i in range(attempts):
            if self.ready():
                return True
            if self.last_endpoint:
                self.connect(self.last_endpoint)
                if self.ready():
                    if self.tl:
                        self.tl.event("adb_reconnected", endpoint=self.last_endpoint)
                    return True
            time.sleep(2)
        if self.tl:
            self.tl.event("adb_lost", serial=self.serial)
        return False

    def getprop(self, name):
        return self.shell("getprop " + name, timeout=8).strip()

    def pull(self, remote, local, timeout=120):
        rc, out, err = self.run(["pull", remote, local], timeout=timeout)
        return rc == 0, (out + err).strip()

    def forward(self, local_port, remote_port):
        rc, out, err = self.run(["forward", "tcp:%d" % local_port, "tcp:%d" % remote_port], timeout=10)
        return rc == 0

    def forward_remove(self, local_port):
        self.run(["forward", "--remove", "tcp:%d" % local_port], timeout=10)

    def popen_logcat(self, args):
        return subprocess.Popen(self._base() + ["logcat"] + args, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
