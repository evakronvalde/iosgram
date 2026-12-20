"""Сбор сведений об устройстве и его диагностических возможностях.

Важно: мы НЕ предполагаем, что «Android 17 = Android 16 + мелочи». Модуль сначала
спрашивает само устройство (getprop/dumpsys), и только потом делает выводы о доступности
команд и API. Все факты попадают в manifest.json прогона.
"""

from __future__ import annotations

import re
import shutil
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from .errors import AdbError, AdbLost
from .version import APP_PACKAGE, get_package

# Команды/утилиты, наличие которых определяет, какие тесты можно выполнить.
CAPABILITY_PROBES: dict[str, str] = {
    "getprop": "getprop ro.build.version.release",
    "dumpsys": "dumpsys -l",
    "logcat": "logcat -d -t 1",
    "uiautomator": "uiautomator --help",
    "screencap": "screencap -h",
    "input": "input --help",
    "am": "am --help",
    "pm": "pm list packages -3",
    "settings_get": "settings get global private_dns_mode",
    "bugreport": "bugreport --help",
    "perfetto": "perfetto --help",
    "ping": "ping -c 1 -W 1 127.0.0.1",
    "nc": "toybox nc --help",
    "curl": "toybox curl --help",
    "wget": "toybox wget --help",
    "ss": "ss -h",
    "ip": "ip -h",
    "top": "top -n 1 -b -q",
    "monkey": "monkey --help",
    "dumpsys_meminfo": "dumpsys meminfo",
    "dumpsys_batterystats": "dumpsys batterystats --checkin | head -n 2",
    "dumpsys_thermalservice": "dumpsys thermalservice",
    "dumpsys_exit_info": "dumpsys activity exit-info --help",
    "cmd_wifi": "cmd wifi status",
    "cmd_netstats": "dumpsys netstats --poll",
    "dropbox": "dumpsys dropbox --print",
}

ONUI_KEYS = ("ro.build.version.oneui", "ro.build.version.sem", "ro.build.PDA", "ro.build.version.oneui")
ANDROID_SDK_NAMES = {
    34: "Android 14", 35: "Android 15", 36: "Android 16", 37: "Android 17",
}


def _prop(props: dict[str, str], *keys: str, default: str = "") -> str:
    for k in keys:
        if k in props and props[k].strip():
            return props[k].strip()
    return default


def parse_capabilities(results: dict[str, str]) -> dict[str, bool]:
    """Определяет доступность инструментов по выводу проб.

    Правило: команда считается доступной, если её вывод НЕ содержит типичных сообщений
    «not found / inaccessible / unknown».
    """
    bad = ("not found", "inaccessible or not found", "unknown option", "no such file",
           "usage: ", "unrecognized", "/system/bin/sh:")
    caps: dict[str, bool] = {}
    for key, out in results.items():
        low = (out or "").lower()
        caps[key] = bool(low.strip()) and not any(b in low for b in bad)
    # отдельные исключения: у --help код возврата часто ненулевой, но текст полезный
    for key in ("perfetto", "uiautomator", "bugreport", "nc", "curl", "wget", "ss", "ip"):
        if key in results and results[key].strip():
            caps[key] = "not found" not in results[key].lower()
    return caps


@dataclass
class DeviceInfo:
    serial: str = ""
    model: str = ""
    device: str = ""
    manufacturer: str = ""
    android_release: str = ""
    sdk: int = 0
    oneui: str = ""
    build_id: str = ""
    fingerprint: str = ""
    abi: str = ""
    abis: list[str] = field(default_factory=list)
    screen: dict[str, Any] = field(default_factory=dict)
    app_version_name: str = ""
    app_version_code: int = 0
    app_uid: int = 0
    app_target_sdk: int = 0
    app_debuggable: bool = False
    app_installed: bool = False
    app_in_other_profiles: list[str] = field(default_factory=list)
    native_libs: list[str] = field(default_factory=list)
    battery: dict[str, Any] = field(default_factory=dict)
    network: dict[str, Any] = field(default_factory=dict)
    capabilities: dict[str, bool] = field(default_factory=dict)
    root: dict[str, Any] = field(default_factory=dict)
    security: dict[str, Any] = field(default_factory=dict)
    collected_at_utc: str = ""
    raw: dict[str, str] = field(default_factory=dict)

    def as_dict(self) -> dict[str, Any]:
        return {
            "serial": self.serial,
            "model": self.model,
            "device": self.device,
            "manufacturer": self.manufacturer,
            "android_release": self.android_release,
            "android_sdk": self.sdk,
            "android_sdk_name": ANDROID_SDK_NAMES.get(self.sdk, ""),
            "oneui": self.oneui,
            "build_id": self.build_id,
            "fingerprint": self.fingerprint,
            "abi": self.abi,
            "abis": self.abis,
            "screen": self.screen,
            "app": {
                "package": get_package(),
                "installed": self.app_installed,
                "in_other_profiles": self.app_in_other_profiles,
                "version_name": self.app_version_name,
                "version_code": self.app_version_code,
                "target_sdk": self.app_target_sdk,
                "uid": self.app_uid,
                "debuggable": self.app_debuggable,
                "native_libs": self.native_libs,
            },
            "battery": self.battery,
            "network": self.network,
            "capabilities": self.capabilities,
            "root": self.root,
            "security": self.security,
            "collected_at_utc": self.collected_at_utc,
        }

    @property
    def is_expected_device(self) -> bool:
        return "SM-A556" in self.model.upper()

    def summary_ru(self) -> str:
        lines = [
            f"Устройство: {self.manufacturer} {self.model} (кодовое имя: {self.device or '?'})",
            f"Android: {self.android_release} (API {self.sdk})"
            + (f", One UI {self.oneui}" if self.oneui else ""),
            f"Сборка: {self.build_id}",
            f"Приложение: {get_package()} "
            + (f"версия {self.app_version_name} ({self.app_version_code})"
               if self.app_installed else "НЕ УСТАНОВЛЕНО в основном профиле"),
        ]
        if self.app_in_other_profiles:
            lines.append("Найдено в других профилях: " + ", ".join(self.app_in_other_profiles)
                         + " — комплекс работает с основным профилем.")
        if self.native_libs:
            lines.append("Встроенные библиотеки: " + ", ".join(sorted(self.native_libs)))
        if self.app_installed and not self.app_debuggable:
            lines.append("Приложение не debuggable: приватные файлы настроек без root недоступны — "
                         "состояние снимаем через интерфейс, журналы и сетевые таблицы.")
        return "\n".join(lines)


# --- разбор (чистые функции) ------------------------------------------------

def parse_users(text: str) -> list[dict[str, Any]]:
    """Разбирает `pm list users`: идентификатор и имя профиля (Secure Folder и т. п.)."""
    users: list[dict[str, Any]] = []
    for line in text.splitlines():
        m = re.search(r"UserInfo\{(\d+):([^:}]*):", line)
        if not m:
            continue
        flags = ""
        fm = re.search(r"flags=([0-9a-fA-Fx]+)", line)
        if fm:
            flags = fm.group(1)
        users.append({"id": int(m.group(1)), "name": m.group(2).strip(), "flags": flags})
    return users


def parse_packages(text: str) -> list[str]:
    """Разбирает вывод `pm list packages` в список имён пакетов."""
    out: list[str] = []
    for line in text.splitlines():
        line = line.strip()
        if line.startswith("package:"):
            name = line[len("package:"):].strip()
            if name:
                out.append(name)
    return out


def related_packages(packages: list[str], needles: tuple[str, ...] = ("telegram", "iosgram",
                                                                     "messenger")) -> list[str]:
    """Пакеты, похожие на целевое приложение (другой пакет, другой профиль)."""
    found: list[str] = []
    for name in packages:
        low = name.lower()
        if any(n in low for n in needles) and name not in found:
            found.append(name)
    return found


def parse_package_dump(text: str) -> dict[str, Any]:
    """Достаёт версию/uid/targetSdk/debuggable из `dumpsys package <pkg>`."""
    info: dict[str, Any] = {"installed": False}
    m = re.search(r"versionName=([^\s]+)", text)
    if m:
        info["version_name"] = m.group(1)
        info["installed"] = True
    m = re.search(r"versionCode=(\d+)", text)
    if m:
        info["version_code"] = int(m.group(1))
    m = re.search(r"targetSdk=(\d+)", text)
    if m:
        info["target_sdk"] = int(m.group(1))
    m = re.search(r"userId=(\d+)", text)
    if m:
        info["uid"] = int(m.group(1))
    m = re.search(r"pkgFlags=\[([^\]]*)\]", text)
    flags = m.group(1) if m else ""
    info["debuggable"] = "DEBUGGABLE" in flags
    m = re.search(r"primaryCpuAbi=([^\s]+)", text)
    if m:
        info["abi"] = m.group(1)
    return info


def parse_battery(text: str) -> dict[str, Any]:
    out: dict[str, Any] = {}
    for key, pattern, caster in (
        ("level", r"level:\s*(\d+)", int),
        ("scale", r"scale:\s*(\d+)", int),
        ("temperature_c", r"temperature:\s*(-?\d+)", lambda v: int(v) / 10.0),
        ("voltage_mv", r"voltage:\s*(\d+)", int),
        ("status", r"status:\s*(\d+)", int),
        ("health", r"health:\s*(\d+)", int),
        ("ac_powered", r"AC powered:\s*(\w+)", str),
        ("usb_powered", r"USB powered:\s*(\w+)", str),
        ("wireless_powered", r"Wireless powered:\s*(\w+)", str),
    ):
        m = re.search(pattern, text)
        if m:
            try:
                out[key] = caster(m.group(1))
            except (TypeError, ValueError):
                out[key] = m.group(1)
    return out


def parse_network(text: str) -> dict[str, Any]:
    """Разбирает `dumpsys connectivity` (активная сеть, транспорт, VPN)."""
    out: dict[str, Any] = {"wifi": False, "cellular": False, "vpn": False, "ethernet": False}
    low = text.lower()
    if "transport_wifi" in low or "wifi" in low:
        out["wifi"] = "transport_wifi" in low
    out["cellular"] = "transport_cellular" in low or "transport_cell" in low
    out["vpn"] = "transport_vpn" in low
    out["ethernet"] = "transport_ethernet" in low
    m = re.search(r"Active default network:\s*(\S+)", text)
    if m:
        out["active_network"] = m.group(1)
    m = re.search(r"NetworkAgentInfo\{network\{(\d+)\}", text)
    if m:
        out["network_id"] = m.group(1)
    # «Validated» — важный признак: система считает, что интернет работает
    out["validated"] = "VALIDATED" in text
    # наличие tun-интерфейса = активный VPN (проверяем отдельно, без включения)
    out["tun_interface"] = bool(re.search(r"\btun\d\b", text))
    return out


def parse_screen(text_size: str, text_density: str, text_display: str = "") -> dict[str, Any]:
    info: dict[str, Any] = {}
    m = re.search(r"(\d+)x(\d+)", text_size)
    if m:
        info["width"], info["height"] = int(m.group(1)), int(m.group(2))
    m = re.search(r"(\d+)", text_density)
    if m:
        info["density"] = int(m.group(1))
    m = re.search(r"mBaseDisplayInfo.*?fps=([\d.]+)", text_display, re.S)
    if m:
        info["refresh_hz"] = float(m.group(1))
    m = re.search(r"init=(\d+)x(\d+)", text_display)
    if m:
        info["width"], info["height"] = int(m.group(1)), int(m.group(2))
    return info


def parse_root_state(text: str) -> dict[str, Any]:
    """Определяет, есть ли root (нам он НЕ нужен, но факт фиксируем)."""
    out: dict[str, Any] = {"uid": "unknown", "su_binary": False, "root_granted": False}
    m = re.search(r"uid=(\d+)", text)
    if m:
        out["uid"] = m.group(1)
        out["root_granted"] = m.group(1) == "0"
    if "/system/xbin/su" in text or "/system/bin/su" in text:
        out["su_binary"] = True
    return out


def parse_native_libs(apk_entries: list[str]) -> list[str]:
    """Выбирает из списка файлов APK интересующие нас .so."""
    interesting = ("libtgwsproxy.so", "libiosgramdpi.so", "libgojni.so", "libtmessages")
    found = set()
    for name in apk_entries:
        base = name.rsplit("/", 1)[-1]
        if any(base.startswith(i) or base == i for i in interesting):
            found.add(base)
    return sorted(found)


# --- сбор с устройства ------------------------------------------------------

class DeviceProbe:
    def __init__(self, adb, log) -> None:
        self.adb = adb
        self.log = log

    def _shell(self, cmd: str, timeout: float = 30, default: str = "") -> str:
        try:
            return self.adb.shell(cmd, check=False, timeout=timeout)
        except (AdbError, AdbLost) as e:
            self.log.debug(f"не удалось выполнить «{cmd[:80]}»: {e}")
            return default

    def collect(self, package: str | None = None) -> DeviceInfo:
        package = package or get_package()
        info = DeviceInfo(serial=self.adb.serial or "")
        info.collected_at_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        props_raw = self._shell("getprop", timeout=40)
        from .privatedns import parse_props

        props = parse_props(props_raw)
        info.raw["getprop"] = props_raw[:8000]
        info.model = _prop(props, "ro.product.model", "ro.product.vendor.model")
        info.device = _prop(props, "ro.product.device")
        info.manufacturer = _prop(props, "ro.product.manufacturer")
        info.android_release = _prop(props, "ro.build.version.release")
        sdk = _prop(props, "ro.build.version.sdk")
        info.sdk = int(sdk) if sdk.isdigit() else 0
        info.oneui = _prop(props, "ro.build.version.oneui", "ro.build.version.sem",
                           "ro.build.version.oneui_minor")
        info.build_id = _prop(props, "ro.build.display.id", "ro.build.id")
        info.fingerprint = _prop(props, "ro.build.fingerprint")
        info.abi = _prop(props, "ro.product.cpu.abi")
        abis = _prop(props, "ro.product.cpu.abilist")
        info.abis = [a for a in abis.split(",") if a]
        info.screen = parse_screen(self._shell("wm size"), self._shell("wm density"),
                                   self._shell("dumpsys display | head -n 40"))
        info.app_uid = 0
        pkg = self._shell(f"dumpsys package {package}", timeout=60)
        pinfo = parse_package_dump(pkg)
        # pm path — самый надёжный признак установки: работает и на новых версиях Android.
        path_out = self._shell(f"pm path {package}", timeout=30)
        info.app_installed = (pinfo.get("installed", False) or "package:" in path_out
                              or f"Package [{package}]" in pkg)
        info.app_version_name = pinfo.get("version_name", "")
        info.app_version_code = pinfo.get("version_code", 0)
        info.app_target_sdk = pinfo.get("target_sdk", 0)
        info.app_debuggable = bool(pinfo.get("debuggable", False))
        info.app_uid = pinfo.get("uid", 0)
        info.battery = parse_battery(self._shell("dumpsys battery", timeout=30))
        info.network = parse_network(self._shell("dumpsys connectivity", timeout=60))
        info.network["airplane_mode"] = self._shell(
            "settings get global airplane_mode_on", timeout=15).strip() in ("1", "true")
        info.network["wifi_enabled"] = self._shell("cmd wifi status", timeout=20).lower().find(
            "wifi is enabled") >= 0
        info.root = parse_root_state(self._shell("id; ls /system/xbin/su /system/bin/su 2>&1", timeout=20))
        info.security = {
            "selinux": self._shell("getenforce", timeout=15).strip(),
            "verified_boot": _prop(props, "ro.boot.verifiedbootstate", "ro.boot.veritymode"),
            "build_tags": _prop(props, "ro.build.tags"),
            "adb_enabled": self._shell("settings get global adb_enabled", timeout=15).strip(),
        }
        if not info.app_installed:
            info.app_in_other_profiles = self._search_other_profiles(package)
        info.capabilities = self._probe_capabilities()
        if info.app_installed:
            info.native_libs = self._native_libs(package)
        self.log.info(f"Устройство: {info.model}, Android {info.android_release} (API {info.sdk}), "
                      f"One UI {info.oneui or '?'}")
        return info

    def users(self) -> list[dict[str, Any]]:
        """Профили телефона: основной, рабочий, Secure Folder и т. п."""
        return parse_users(self._shell("pm list users", timeout=30)) or [{"id": 0,
                                                                         "name": "owner"}]

    def package_installed(self, package: str) -> bool:
        """`pm path` — самый надёжный признак установки (dumpsys меняется от версии к версии)."""
        if not package:
            return False
        out = self._shell(f"pm path {package}", timeout=30)
        return "package:" in out

    def find_related(self) -> list[dict[str, Any]]:
        """Похожие приложения по всем профилям: [{'user_id', 'user_name', 'package'}]."""
        found: list[dict[str, Any]] = []
        users = parse_users(self._shell("pm list users", timeout=30)) or [{"id": 0,
                                                                          "name": "owner"}]
        for user in users:
            listing = self._shell(f"pm list packages --user {user['id']}", timeout=60)
            for name in related_packages(parse_packages(listing)):
                found.append({"user_id": user["id"], "user_name": user["name"],
                              "package": name})
        return found

    def third_party_packages(self, limit: int = 40) -> list[str]:
        """Сторонние приложения: подсказка, если имя пакета неизвестно."""
        names = parse_packages(self._shell("pm list packages -3", timeout=60))
        return sorted(names)[:limit]

    def _search_other_profiles(self, package: str) -> list[str]:
        """Ищет приложение в других профилях: рабочий профиль, Secure Folder, клон приложения.

        Возвращает строки вида «профиль 150 (Secure Folder): org.telegram.messenger».
        """
        found: list[str] = []
        try:
            users = parse_users(self._shell("pm list users", timeout=30)) or [{"id": 0,
                                                                              "name": "owner"}]
        except (AdbError, AdbLost):
            return found
        for user in users:
            uid = user["id"]
            try:
                listing = self._shell(f"pm list packages --user {uid}", timeout=60)
            except (AdbError, AdbLost):
                continue
            names = parse_packages(listing)
            if package in names:
                found.append(f"профиль {uid} ({user['name']})")
                continue
            near = related_packages(names)
            for name in near[:3]:
                found.append(f"профиль {uid} ({user['name']}): похожий пакет {name}")
        return found

    def _probe_capabilities(self) -> dict[str, bool]:
        raw: dict[str, str] = {}
        for key, cmd in CAPABILITY_PROBES.items():
            try:
                res = self.adb.shell_result(cmd, timeout=25)
                raw[key] = (res.out + res.err)[:600]
            except (AdbError, AdbLost) as e:
                raw[key] = f"error: {e}"
        caps = parse_capabilities(raw)
        missing = [k for k, v in caps.items() if not v]
        if missing:
            self.log.warn("Недоступные инструменты на устройстве: " + ", ".join(missing))
        else:
            self.log.info("Все диагностические инструменты на устройстве доступны")
        return caps

    def _native_libs(self, package: str) -> list[str]:
        """Список .so в APK. Так мы подтверждаем наличие libtgwsproxy/libiosgramdpi БЕЗ root."""
        try:
            paths = self.adb.shell(f"pm path {package}", timeout=30)
        except AdbError:
            return []
        apk_paths = [ln.split(":", 1)[1].strip() for ln in paths.splitlines() if ln.startswith("package:")]
        if not apk_paths:
            return []
        import tempfile
        import zipfile

        libs: set[str] = set()
        with tempfile.TemporaryDirectory() as tmp:
            for idx, remote in enumerate(apk_paths[:4]):
                local = Path(tmp) / f"part{idx}.apk"
                try:
                    self.adb.pull(remote, local, timeout=600)
                except AdbError as e:
                    self.log.debug(f"не удалось скачать {remote}: {e}")
                    continue
                try:
                    with zipfile.ZipFile(local) as zf:
                        names = [n for n in zf.namelist() if n.startswith("lib/")]
                        libs.update(parse_native_libs(names))
                        # сохраняем карту ABI для отчёта
                        abis = {n.split("/")[1] for n in names if n.count("/") > 1}
                        self.log.debug(f"ABI в APK: {sorted(abis)}")
                except (zipfile.BadZipFile, OSError) as e:
                    self.log.debug(f"APK повреждён или не читается: {e}")
                finally:
                    try:
                        local.unlink()
                    except OSError:
                        pass
        return sorted(libs)


def disk_free_hint(path: Path) -> str:
    try:
        free = shutil.disk_usage(path).free / (1024 ** 3)
        return f"{free:.1f} ГБ свободно"
    except OSError:
        return "неизвестно"
