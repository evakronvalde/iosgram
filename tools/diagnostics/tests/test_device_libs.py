"""Библиотеки в APK читаются с телефона без скачивания (иначе через Wi-Fi это минуты)."""

from __future__ import annotations

import io
import re
import tempfile
import unittest
import zipfile
from pathlib import Path

from iosgram_diag.device import (DeviceProbe, parse_central_directory, parse_eocd,
                                 parse_native_libs, parse_unzip_listing)
from iosgram_diag.log import Logger


class ZipParsersTest(unittest.TestCase):
    @staticmethod
    def _zip_bytes(names: list[str]) -> bytes:
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w", zipfile.ZIP_STORED) as zf:
            for name in names:
                zf.writestr(name, b"x" * 64)
        return buf.getvalue()

    def test_parse_central_directory(self):
        data = self._zip_bytes(["lib/arm64-v8a/libtgwsproxy.so", "lib/arm64-v8a/libiosgramdpi.so",
                                "classes.dex"])
        names = parse_central_directory(data)
        self.assertIn("lib/arm64-v8a/libtgwsproxy.so", names)
        self.assertIn("classes.dex", names)
        self.assertEqual(parse_native_libs(names),
                         ["libiosgramdpi.so", "libtgwsproxy.so"])

    def test_parse_eocd(self):
        data = self._zip_bytes(["a.txt"])
        eocd = parse_eocd(data[-65536:])
        self.assertIsNotNone(eocd)
        offset, size = eocd
        self.assertGreater(size, 0)
        names = parse_central_directory(data[offset:offset + size])
        self.assertEqual(names, ["a.txt"])

    def test_parse_eocd_garbage(self):
        self.assertIsNone(parse_eocd(b"no zip here"))

    def test_parse_unzip_listing(self):
        text = ("Archive:  /data/app/base.apk\n"
                "  Length      Date    Time    Name\n"
                "---------  ---------- -----   ----\n"
                "   123456  2024-01-01 10:00   lib/arm64-v8a/libtgwsproxy.so\n"
                "     1024  2024-01-01 10:00   AndroidManifest.xml\n"
                "---------                     -------\n"
                "   124480                     2 files\n")
        self.assertEqual(parse_unzip_listing(text),
                         ["lib/arm64-v8a/libtgwsproxy.so", "AndroidManifest.xml"])


class FakeDdAdb:
    """Подражает adb: dd читает куски файла, pull не нужен."""

    serial = "fake"
    DD_RE = re.compile(r"dd if='(?P<path>[^']+)' bs=(?P<bs>\d+) skip=(?P<skip>\d+) "
                       r"count=(?P<count>\d+)")

    def __init__(self, apk_path: Path) -> None:
        self.apk_path = apk_path
        self.pull_calls = 0

    def shell(self, cmd: str, check: bool = False, timeout: float = 30) -> str:
        if cmd.startswith("pm path"):
            return f"package:{self.apk_path}\n"
        if cmd.startswith("unzip -l"):
            return "unzip: not found\n"
        if cmd.startswith("stat -c %s"):
            return str(self.apk_path.stat().st_size)
        return ""

    def exec_out(self, cmd: str, timeout: float = 60) -> bytes:
        m = self.DD_RE.search(cmd)
        if not m:
            return b""
        offset = int(m.group("skip")) * int(m.group("bs"))
        count = int(m.group("count")) * int(m.group("bs"))
        return self.apk_path.read_bytes()[offset:offset + count]

    def pull(self, remote: str, local, timeout=None):
        self.pull_calls += 1
        raise AssertionError("скачивать APK не нужно")


class RemoteLibsTest(unittest.TestCase):
    def test_libs_read_without_pull(self):
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w", zipfile.ZIP_STORED) as zf:
            zf.writestr("lib/arm64-v8a/libtgwsproxy.so", b"y" * 4096)
            zf.writestr("lib/arm64-v8a/libiosgramdpi.so", b"z" * 4096)
            zf.writestr("classes.dex", b"d" * 1024)
        with tempfile.TemporaryDirectory() as tmp:
            apk = Path(tmp) / "base.apk"
            apk.write_bytes(buf.getvalue())
            adb = FakeDdAdb(apk)
            probe = DeviceProbe(adb, Logger(echo=False))
            libs = probe._native_libs("org.telegram.messenger")
        self.assertEqual(libs, ["libiosgramdpi.so", "libtgwsproxy.so"])
        self.assertEqual(adb.pull_calls, 0)
