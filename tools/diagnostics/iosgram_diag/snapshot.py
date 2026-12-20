"""Резервная копия состояния ДО тестов.

Что именно сохраняем (и почему):
  1. Private DNS — отдельно и неизменно (только чтение);
  2. состояние приложения, которое тесты могут менять: WS-прокси (вкл/выкл, маршрут, тип,
     порт, пул, Worker, «Worker через ByeDPI», «CF без TLS»), ByeDPI (режим, пресет,
     своя команда, IPv4/DoH/отладочный лог);
  3. сведения об устройстве и сети (для отчёта);
  4. системные настройки, которые МЫ НЕ МЕНЯЕМ, но фиксируем как контроль (adb_enabled,
     airplane_mode, private_dns_*, battery saver) — чтобы доказать неизменность;
  5. контрольные суммы всех сохранённых файлов.

Приложение не debuggable, поэтому «копия настроек» — это НЕ файл SharedPreferences, а
задокументированные значения, прочитанные из интерфейса + журналов. Откат (restore.py)
возвращает именно их через интерфейс, с проверкой результата. Это ограничение честно
указано в отчёте.
"""

from __future__ import annotations

import hashlib
import json
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from .errors import AdbError, StepFailed
from .privatedns import PrivateDns


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


@dataclass
class StateSnapshot:
    """Снимок изменяемого состояния."""

    created_utc: str = ""
    app_version: str = ""
    device: dict[str, Any] = field(default_factory=dict)
    private_dns: dict[str, Any] = field(default_factory=dict)
    wsproxy: dict[str, Any] = field(default_factory=dict)
    byedpi: dict[str, Any] = field(default_factory=dict)
    system_control: dict[str, Any] = field(default_factory=dict)
    network: dict[str, Any] = field(default_factory=dict)
    notes: list[str] = field(default_factory=list)
    path: str = ""
    checksums: dict[str, str] = field(default_factory=dict)

    def as_dict(self) -> dict[str, Any]:
        return {
            "created_utc": self.created_utc,
            "app_version": self.app_version,
            "device": self.device,
            "private_dns": self.private_dns,
            "wsproxy": self.wsproxy,
            "byedpi": self.byedpi,
            "system_control": self.system_control,
            "network": self.network,
            "notes": self.notes,
        }

    def save(self, directory: Path) -> Path:
        directory.mkdir(parents=True, exist_ok=True)
        path = directory / "state_snapshot.json"
        with open(path, "w", encoding="utf-8") as fh:
            json.dump(self.as_dict(), fh, ensure_ascii=False, indent=2)
        self.path = str(path)
        self.checksums = {path.name: sha256_file(path)}
        with open(directory / "state_snapshot.sha256", "w", encoding="utf-8") as fh:
            for name, digest in self.checksums.items():
                fh.write(f"{digest}  {name}\n")
        return path

    @staticmethod
    def load(path: Path) -> "StateSnapshot":
        data = json.loads(Path(path).read_text(encoding="utf-8"))
        snap = StateSnapshot(
            created_utc=data.get("created_utc", ""), app_version=data.get("app_version", ""),
            device=data.get("device", {}), private_dns=data.get("private_dns", {}),
            wsproxy=data.get("wsproxy", {}), byedpi=data.get("byedpi", {}),
            system_control=data.get("system_control", {}), network=data.get("network", {}),
            notes=data.get("notes", []), path=str(path),
        )
        return snap


CONTROL_SETTINGS = (
    "adb_enabled",
    "airplane_mode_on",
    "private_dns_mode",
    "private_dns_specifier",
    "low_power",
    "stay_on_while_plugged_in",
)


class Snapshotter:
    """Создаёт и сохраняет снимок состояния."""

    def __init__(self, adb, log, device_info=None, nav=None, wsproxy=None, byedpi=None,
                 pdns: PrivateDns | None = None) -> None:
        self.adb = adb
        self.log = log
        self.device_info = device_info
        self.nav = nav
        self.wsproxy = wsproxy
        self.byedpi = byedpi
        self.pdns = pdns or PrivateDns(adb, log)

    def capture(self, include_ui: bool = True) -> StateSnapshot:
        snap = StateSnapshot(created_utc=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"))
        if self.device_info is not None:
            snap.app_version = getattr(self.device_info, "app_version_name", "")
            snap.device = self.device_info.as_dict()
        dns = self.pdns.snapshot()
        snap.private_dns = dns.as_dict()
        snap.system_control = self._control_settings()
        snap.network = self._network()
        if include_ui and self.wsproxy is not None:
            try:
                snap.wsproxy = self.wsproxy.state().as_dict()
            except (StepFailed, AdbError) as e:
                snap.notes.append(f"Не удалось снять состояние WS-прокси: {e}")
                self.log.warn(snap.notes[-1])
        if include_ui and self.byedpi is not None:
            try:
                snap.byedpi = self.byedpi.state().as_dict()
            except (StepFailed, AdbError) as e:
                snap.notes.append(f"Не удалось снять состояние ByeDPI: {e}")
                self.log.warn(snap.notes[-1])
        snap.notes.append(
            "Настройки приложения прочитаны из интерфейса (приложение не debuggable, "
            "прямой доступ к SharedPreferences без root невозможен).")
        return snap

    def _control_settings(self) -> dict[str, Any]:
        out: dict[str, Any] = {}
        for key in CONTROL_SETTINGS:
            try:
                value = self.adb.shell(f"settings get global {key}", check=False, timeout=15).strip()
                out[key] = value
            except AdbError:
                out[key] = "?"
        try:
            out["selinux"] = self.adb.shell("getenforce", check=False, timeout=10).strip()
        except AdbError:
            pass
        return out

    def _network(self) -> dict[str, Any]:
        from .device import parse_network

        try:
            text = self.adb.shell("dumpsys connectivity", check=False, timeout=45)
        except AdbError:
            return {}
        state = parse_network(text)
        # Wi-Fi SSID НЕ сохраняем (личные данные) — только тип сети и статус валидации
        return {
            "wifi": state.get("wifi"), "cellular": state.get("cellular"),
            "vpn": state.get("vpn"), "validated": state.get("validated"),
            "tun_interface": state.get("tun_interface"),
            "airplane_mode": None,
        }


def compare_control(before: dict[str, Any], after: dict[str, Any]) -> list[dict[str, str]]:
    """Сравнивает контрольные настройки; возвращает расхождения (для отчёта)."""
    diffs: list[dict[str, str]] = []
    for key, old in before.items():
        new = after.get(key)
        if new is None:
            continue
        if str(old) != str(new):
            diffs.append({"key": key, "before": str(old), "after": str(new)})
    return diffs
