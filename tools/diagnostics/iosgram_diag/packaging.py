"""Разбиение больших файлов на части + manifest + сборка обратно.

Зачем (ТЗ, раздел 18): GitHub ограничивает размер файла (100 МБ без LFS) и советует не
держать большие бинарники в обычном гит. Git LFS вводит квоты (и может потребовать оплату),
поэтому по умолчанию используется безопасная схема:

    <файл> → <файл>.part001, .part002, … + manifest.json (sha256 каждого файла и целого)

Сборка обратно — одной командой; проверка целостности — по sha256.
Ничего не удаляется автоматически: оригиналы остаются на диске пользователя.
"""

from __future__ import annotations

import hashlib
import json
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

CHUNK_SIZE = 20 * 1024 * 1024  # 20 МБ: безопасно для GitHub и для git-истории
LARGE_THRESHOLD = 45 * 1024 * 1024


def sha256_file(path: Path, chunk: int = 1 << 20) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for block in iter(lambda: fh.read(chunk), b""):
            h.update(block)
    return h.hexdigest()


@dataclass
class PartInfo:
    name: str
    size: int
    sha256: str

    def as_dict(self) -> dict[str, Any]:
        return {"name": self.name, "size": self.size, "sha256": self.sha256}


@dataclass
class SplitResult:
    original: str
    original_size: int
    original_sha256: str
    parts: list[PartInfo] = field(default_factory=list)
    manifest_path: str = ""
    created_utc: str = ""

    def as_dict(self) -> dict[str, Any]:
        return {
            "original": self.original,
            "original_size": self.original_size,
            "original_sha256": self.original_sha256,
            "parts": [p.as_dict() for p in self.parts],
            "manifest": self.manifest_path,
            "created_utc": self.created_utc,
        }


def needs_split(path: Path, threshold: int = LARGE_THRESHOLD) -> bool:
    try:
        return path.stat().st_size > threshold
    except OSError:
        return False


def split_file(path: Path, out_dir: Path | None = None,
               chunk_size: int = CHUNK_SIZE) -> SplitResult:
    """Режет файл на части и пишет manifest со всеми контрольными суммами."""
    path = Path(path)
    out_dir = Path(out_dir) if out_dir else path.parent
    out_dir.mkdir(parents=True, exist_ok=True)
    res = SplitResult(original=path.name, original_size=path.stat().st_size,
                      original_sha256=sha256_file(path),
                      created_utc=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"))
    index = 1
    with open(path, "rb") as src:
        while True:
            block = src.read(chunk_size)
            if not block:
                break
            part_path = out_dir / f"{path.name}.part{index:03d}"
            part_path.write_bytes(block)
            res.parts.append(PartInfo(name=part_path.name, size=len(block),
                                      sha256=hashlib.sha256(block).hexdigest()))
            index += 1
    manifest = out_dir / f"{path.name}.manifest.json"
    manifest.write_text(json.dumps(res.as_dict(), ensure_ascii=False, indent=2), encoding="utf-8")
    res.manifest_path = str(manifest)
    return res


def verify_split(manifest_path: Path) -> dict[str, Any]:
    """Проверяет, что части на месте и их sha256 совпадают с manifest."""
    manifest = json.loads(Path(manifest_path).read_text(encoding="utf-8"))
    base = Path(manifest_path).parent
    problems: list[str] = []
    for part in manifest.get("parts", []):
        p = base / part["name"]
        if not p.exists():
            problems.append(f"нет файла {part['name']}")
            continue
        if sha256_file(p) != part["sha256"]:
            problems.append(f"не совпала сумма {part['name']}")
    return {"ok": not problems, "problems": problems, "parts": len(manifest.get("parts", []))}


def reassemble(manifest_path: Path, out_path: Path | None = None) -> Path:
    """Склеивает части обратно и проверяет итоговый sha256."""
    manifest_path = Path(manifest_path)
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    base = manifest_path.parent
    out = Path(out_path) if out_path else base / (manifest["original"] + ".restored")
    with open(out, "wb") as dst:
        for part in manifest["parts"]:
            p = base / part["name"]
            with open(p, "rb") as src:
                for block in iter(lambda: src.read(1 << 20), b""):
                    dst.write(block)
    actual = sha256_file(out)
    if actual != manifest.get("original_sha256"):
        raise ValueError(f"Контрольная сумма не совпала: {actual} != "
                         f"{manifest.get('original_sha256')}")
    return out


def prepare_for_publish(directory: Path, threshold: int = LARGE_THRESHOLD) -> dict[str, Any]:
    """Готовит папку прогона к публикации: режет слишком большие файлы.

    Возвращает отчёт: что порезано, что осталось как есть, что исключено.
    """
    directory = Path(directory)
    report: dict[str, Any] = {"split": [], "kept": [], "excluded": []}
    for path in sorted(directory.rglob("*")):
        if not path.is_file():
            continue
        if ".part" in path.name or path.name.endswith(".manifest.json"):
            continue
        if needs_split(path, threshold):
            res = split_file(path)
            report["split"].append(res.as_dict())
            # оригинал остаётся локально, но помечается как не подлежащий коммиту
            report["excluded"].append(f"{path.name} (заменён частями, оригинал остаётся локально)")
        else:
            report["kept"].append(path.name)
    (directory / "packaging_report.json").write_text(
        json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    return report
