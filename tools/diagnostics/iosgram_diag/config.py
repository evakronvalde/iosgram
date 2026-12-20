"""Настройки комплекса: чтение JSON-конфигов, локальные переопределения, профили тестов.

Правило: конфиги лежат рядом с кодом (`config/`), локальные правки пользователя —
в `config/local.json` (не перезаписывается обновлениями) и в `config/device.local.json`.
Пользователю НЕ нужно ничего редактировать руками: GUI/мастер делает это сам.
"""

from __future__ import annotations

import copy
import json
import os
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

from .errors import EnvProblem

ROOT = Path(__file__).resolve().parent.parent          # tools/diagnostics
CONFIG_DIR = ROOT / "config"
DOCS_DIR = ROOT / "docs"
DEFAULT_WORKDIR = ROOT / "work"                        # рабочие данные/прогоны


def _read_json(path: Path) -> dict[str, Any]:
    if not path.exists():
        return {}
    try:
        with open(path, "r", encoding="utf-8") as fh:
            data = json.load(fh)
        if not isinstance(data, dict):
            raise EnvProblem(f"Файл {path.name} должен содержать JSON-объект")
        return data
    except json.JSONDecodeError as e:
        raise EnvProblem(f"Повреждён конфиг {path}: {e}") from e


def deep_merge(base: dict[str, Any], extra: dict[str, Any]) -> dict[str, Any]:
    out = copy.deepcopy(base)
    for k, v in extra.items():
        if isinstance(v, dict) and isinstance(out.get(k), dict):
            out[k] = deep_merge(out[k], v)
        else:
            out[k] = copy.deepcopy(v)
    return out


# Профили прогонов: что именно запускается. Значения — имена шагов планировщика.
PROFILES: dict[str, dict[str, Any]] = {
    "полный": {
        "title": "Полная диагностика",
        "description": "Все доступные проверки: среда, ADB, снимок состояния, сеть, маршруты, "
                       "ByeDPI, совместная работа, производительность, батарея, стабильность, UI, стресс.",
        "steps": [
            "env", "adb", "device", "privatedns_before", "app_info", "snapshot",
            "collect_baseline", "network", "routes", "byedpi", "byedpi_autotune",
            "interaction_matrix", "functional", "ui", "performance", "battery",
            "perfetto", "stability", "stress", "privatedns_after", "restore",
            "analysis", "report", "github",
        ],
    },
    "сеть": {
        "title": "Только сеть и маршруты",
        "description": "Стадии DNS→TCP→TLS→WS→MTProto, все маршруты WS-прокси, ByeDPI, "
                       "совместная работа, подбор стратегий.",
        "steps": [
            "env", "adb", "device", "privatedns_before", "app_info", "snapshot",
            "network", "routes", "byedpi", "byedpi_autotune", "interaction_matrix",
            "privatedns_after", "restore", "analysis", "report", "github",
        ],
    },
    "батарея": {
        "title": "Только батарея, температура и сон",
        "description": "batterystats, wakelocks, doze, температура, расход в разрезе конфигураций. "
                       "Требует времени: измерения идут паузами по расписанию.",
        "steps": [
            "env", "adb", "device", "privatedns_before", "app_info", "snapshot",
            "perfetto", "battery", "privatedns_after", "restore", "analysis", "report", "github",
        ],
    },
    "производительность": {
        "title": "Только CPU/RAM/Perfetto",
        "description": "Метрики CPU и памяти при разных режимах, трассы Perfetto, поиск утечек.",
        "steps": [
            "env", "adb", "device", "privatedns_before", "app_info", "snapshot",
            "performance", "perfetto", "privatedns_after", "restore", "analysis", "report", "github",
        ],
    },
    "стабильность": {
        "title": "Только стабильность и стресс",
        "description": "Многократные включения/выключения механизмов, перезапуски, фон, ANR/crash.",
        "steps": [
            "env", "adb", "device", "privatedns_before", "app_info", "snapshot",
            "functional", "stability", "stress", "privatedns_after", "restore",
            "analysis", "report", "github",
        ],
    },
    "минимум": {
        "title": "Быстрая проверка (5–10 минут)",
        "description": "Минимальный прогон, чтобы убедиться, что комплекс и телефон работают.",
        "steps": [
            "env", "adb", "device", "privatedns_before", "app_info", "snapshot",
            "network_basic", "privatedns_after", "restore", "analysis", "report",
        ],
    },
}

STEP_TITLES: dict[str, str] = {
    "env": "Проверка среды Windows",
    "adb": "Проверка ADB и подключения телефона",
    "device": "Сбор сведений об устройстве",
    "privatedns_before": "Фиксация Private DNS (до тестов)",
    "app_info": "Проверка версии приложения и встроенных библиотек",
    "snapshot": "Резервная копия состояния (до тестов)",
    "collect_baseline": "Сбор журналов и метрик «как есть» (baseline)",
    "network": "Диагностика сети по стадиям (DNS→TCP→TLS→WS→MTProto)",
    "network_basic": "Быстрая проверка сети",
    "routes": "Проверка маршрутов WS-прокси",
    "byedpi": "Проверка ByeDPI и его стратегий",
    "byedpi_autotune": "Автоматический подбор стратегий ByeDPI",
    "interaction_matrix": "Совместная работа WS-прокси и ByeDPI (матрица сценариев)",
    "functional": "Функциональные тесты приложения",
    "ui": "UI-тесты и проверка интерфейса",
    "performance": "Производительность CPU/RAM",
    "battery": "Батарея, температура, wakelocks",
    "perfetto": "Трассы Perfetto",
    "stability": "Стабильность: crash/ANR/перезапуски",
    "stress": "Нагрузочные и стресс-тесты",
    "privatedns_after": "Проверка неизменности Private DNS (после тестов)",
    "restore": "Восстановление исходного состояния",
    "analysis": "Анализ и сравнение с прошлыми прогонами",
    "report": "Формирование отчёта",
    "github": "Публикация результатов в приватный GitHub",
}


@dataclass
class Settings:
    """Итоговые настройки одного запуска."""

    data: dict[str, Any] = field(default_factory=dict)
    root: Path = ROOT

    # --- доступ к вложенным значениям ---
    def get(self, dotted: str, default: Any = None) -> Any:
        cur: Any = self.data
        for part in dotted.split("."):
            if not isinstance(cur, dict) or part not in cur:
                return default
            cur = cur[part]
        return cur

    def set(self, dotted: str, value: Any) -> None:
        parts = dotted.split(".")
        cur = self.data
        for part in parts[:-1]:
            cur = cur.setdefault(part, {})
        cur[parts[-1]] = value

    # --- часто используемые ---
    @property
    def workdir(self) -> Path:
        p = Path(self.get("paths.workdir", str(DEFAULT_WORKDIR)))
        if not p.is_absolute():
            p = self.root / p
        return p

    @property
    def runs_dir(self) -> Path:
        return self.workdir / "runs"

    @property
    def snapshots_dir(self) -> Path:
        return self.workdir / "snapshots"

    @property
    def logs_dir(self) -> Path:
        return self.workdir / "logs"

    def resolve(self, maybe_relative: str | Path) -> Path:
        p = Path(maybe_relative)
        return p if p.is_absolute() else (self.root / p)

    # --- служебное ---
    def save_local(self, patch: dict[str, Any]) -> Path:
        path = CONFIG_DIR / "local.json"
        current = _read_json(path)
        merged = deep_merge(current, patch)
        path.parent.mkdir(parents=True, exist_ok=True)
        with open(path, "w", encoding="utf-8") as fh:
            json.dump(merged, fh, ensure_ascii=False, indent=2)
        return path


def load_settings(overrides: dict[str, Any] | None = None) -> Settings:
    """Читает config/diag.json, накладывает local.json, затем переданные overrides."""
    base = _read_json(CONFIG_DIR / "diag.json")
    if not base:
        raise EnvProblem(f"Не найден или пуст конфиг: {CONFIG_DIR / 'diag.json'}")
    local = _read_json(CONFIG_DIR / "local.json")
    data = deep_merge(base, local)
    if overrides:
        data = deep_merge(data, overrides)
    # переменные окружения — самый приоритетный, но минимальный набор
    env_adb = os.environ.get("IOSGRAM_DIAG_ADB")
    if env_adb:
        data.setdefault("adb", {})["path"] = env_adb
    env_serial = os.environ.get("IOSGRAM_DIAG_SERIAL")
    if env_serial:
        data.setdefault("adb", {})["serial"] = env_serial
    return Settings(data=data)


def find_adb_candidates() -> list[Path]:
    """Ищет adb.exe в типичных местах Windows и в PATH."""
    cands: list[Path] = []
    env_local = os.environ.get("LOCALAPPDATA")
    env_prog = os.environ.get("ProgramFiles")
    env_prog86 = os.environ.get("ProgramFiles(x86)")
    patterns = []
    if env_local:
        patterns += [
            Path(env_local) / "Android" / "Sdk" / "platform-tools" / "adb.exe",
            Path(env_local) / "Android" / "Sdk" / "platform-tools" / "adb",
        ]
    if env_prog:
        patterns += [Path(env_prog) / "Android" / "platform-tools" / "adb.exe"]
    if env_prog86:
        patterns += [Path(env_prog86) / "Android" / "platform-tools" / "adb.exe"]
    patterns += [Path("C:/Android/platform-tools/adb.exe"), Path("C:/adb/adb.exe")]
    for p in patterns:
        if p.exists():
            cands.append(p)
    for p in os.environ.get("PATH", "").split(os.pathsep):
        if not p:
            continue
        for name in ("adb.exe", "adb"):
            cand = Path(p) / name
            if cand.exists():
                cands.append(cand)
    # без дублей, в порядке обнаружения
    seen: set[str] = set()
    out: list[Path] = []
    for c in cands:
        key = str(c).lower()
        if key not in seen:
            seen.add(key)
            out.append(c)
    return out


def profile_steps(profile: str) -> list[str]:
    prof = PROFILES.get(profile)
    if prof is None:
        raise EnvProblem(f"Неизвестный профиль «{profile}». Доступно: {', '.join(PROFILES)}")
    return list(prof["steps"])


def load_json_config(name: str) -> dict[str, Any]:
    return _read_json(CONFIG_DIR / name)
