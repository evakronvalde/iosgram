"""Фильтрация персональных данных и секретов ПЕРЕД публикацией.

Требование ТЗ (раздел 18): приватный репозиторий — не разрешение хранить что попало.
Bugreport и системные журналы содержат идентификаторы, IP, имена Wi-Fi, данные других
приложений. Поэтому перед upload всё проходит через этот модуль, а в отчёт пишется,
что именно и сколько раз было заменено (без самих значений).

Что заменяется:
  * IPv4: приватные/локальные — полностью, публичные — последний октет (если включено);
  * IPv6 — полностью (кроме префиксов известных сервисов, если нужно для анализа);
  * MAC-адреса, серийные номера устройства, Android ID, IMEI/MEID;
  * имена Wi-Fi (SSID/BSSID), имя пользователя Windows, пути пользователя;
  * токены: GitHub, Bearer, JWT, длинные hex/base64-строки (>=32 символов);
  * ключи WireGuard/AmneziaWG (PrivateKey, PresharedKey) и MTProto-секреты в ссылках;
  * номера телефонов, e-mail, ссылки tg://proxy?...secret=...

Что НЕ трогаем: публичные IP Telegram/Cloudflare — они нужны для диагностики маршрутов
(и это инфраструктура сервисов, а не данные пользователя). Но и их можно маскировать
настройкой `privacy.redact_public_ips`.
"""

from __future__ import annotations

import ipaddress
import re
import shutil
import zipfile
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

# --- шаблоны ---------------------------------------------------------------

IPV4_RE = re.compile(r"\b(?:\d{1,3}\.){3}\d{1,3}\b")
IPV6_RE = re.compile(r"\b(?:[0-9a-fA-F]{1,4}:){2,7}[0-9a-fA-F]{1,4}\b")
MAC_RE = re.compile(r"\b(?:[0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}\b")
EMAIL_RE = re.compile(r"\b[\w.+-]+@[\w-]+\.[\w.-]{2,}\b")
PHONE_RE = re.compile(r"(?<!\d)(?:\+7|8)[\s(-]?\d{3}[\s)-]?\d{3}[\s-]?\d{2}[\s-]?\d{2}(?!\d)")
JWT_RE = re.compile(r"\beyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\b")
GITHUB_TOKEN_RE = re.compile(r"\b(?:ghp|gho|ghu|ghs|ghr|github_pat)_[A-Za-z0-9_]{20,}\b")
BEARER_RE = re.compile(r"(?i)\b(authorization\s*:\s*bearer|bearer)\s+[A-Za-z0-9._~+/=-]{16,}")
HEX32_RE = re.compile(r"\b[0-9a-fA-F]{32,}\b")
B64_LONG_RE = re.compile(r"\b[A-Za-z0-9+/]{40,}={0,2}\b")
WG_KEY_RE = re.compile(r"(?i)\b(PrivateKey|PresharedKey|PublicKey)\s*=\s*[A-Za-z0-9+/=]{20,}")
MT_SECRET_RE = re.compile(r"(?i)(secret=)[0-9a-fA-F]{16,}")
TG_PROXY_RE = re.compile(r"tg://proxy\?[^\s\"']+")
SSID_RE = re.compile(r'(?i)(SSID[=:]\s*"?)([^"\n,]{1,32})("?)')
BSSID_RE = re.compile(r'(?i)(BSSID[=:]\s*)([0-9A-Fa-f:]{17})')
ANDROID_ID_RE = re.compile(r'(?i)(android_id|aid)[=:]\s*([0-9a-f]{16})')
SERIAL_RE = re.compile(r'(?i)(ro\.serialno|serial(?:no)?)[=:\s]+\s*([A-Za-z0-9]{8,20})')
IMEI_RE = re.compile(r"(?i)\b(imei|meid)[=: ]+([0-9]{14,16})")
WIN_USER_RE = re.compile(r"(?i)(C:\\\\Users\\\\)([^\\\\\s]+)")
PACKAGE_PII_RE = re.compile(r"(?i)\b(?:com\.(?:whatsapp|viber|instagram|facebook|tiktok)[\w.]*)\b")


@dataclass
class RedactStats:
    counts: dict[str, int] = field(default_factory=dict)
    files_processed: int = 0
    bytes_in: int = 0
    bytes_out: int = 0
    skipped: list[str] = field(default_factory=list)

    def bump(self, key: str, n: int = 1) -> None:
        self.counts[key] = self.counts.get(key, 0) + n

    def as_dict(self) -> dict[str, Any]:
        return {
            "counts": self.counts,
            "files_processed": self.files_processed,
            "bytes_in": self.bytes_in,
            "bytes_out": self.bytes_out,
            "skipped": self.skipped,
            "total_replacements": sum(self.counts.values()),
        }


def _mask_ipv4(match: re.Match[str], redact_public: bool, stats: RedactStats) -> str:
    ip = match.group(0)
    try:
        addr = ipaddress.ip_address(ip)
    except ValueError:
        return ip
    if addr.is_loopback:
        # 127.0.0.1 — не персональные данные, но важное доказательство (локальные порты
        # прокси и SOCKS). Оставляем как есть, иначе отчёт теряет смысл.
        stats.bump("ipv4_loopback_kept")
        return ip
    if addr.is_private or addr.is_link_local:
        stats.bump("ipv4_private")
        return "x.x.x.x"
    if redact_public:
        stats.bump("ipv4_public_masked")
        parts = ip.split(".")
        return ".".join(parts[:3] + ["x"])
    stats.bump("ipv4_public_kept")
    return ip


def redact_text(text: str, redact_public_ips: bool = False,
                stats: RedactStats | None = None) -> tuple[str, RedactStats]:
    """Возвращает очищенный текст и статистику замен."""
    stats = stats or RedactStats()
    out = text

    out = IPV4_RE.sub(lambda m: _mask_ipv4(m, redact_public_ips, stats), out)

    def _ipv6(m: re.Match[str]) -> str:
        stats.bump("ipv6")
        return "::"

    out = IPV6_RE.sub(_ipv6, out)
    out = MAC_RE.sub(lambda m: (stats.bump("mac") or "xx:xx:xx:xx:xx:xx"), out)
    out = BSSID_RE.sub(lambda m: (stats.bump("bssid") or f"{m.group(1)}xx:xx:xx:xx:xx:xx"), out)
    out = SSID_RE.sub(lambda m: (stats.bump("ssid") or f'{m.group(1)}<сеть скрыта>{m.group(3)}'), out)
    out = EMAIL_RE.sub(lambda m: (stats.bump("email") or "<e-mail скрыт>"), out)
    out = PHONE_RE.sub(lambda m: (stats.bump("phone") or "<телефон скрыт>"), out)
    out = JWT_RE.sub(lambda m: (stats.bump("jwt") or "<jwt скрыт>"), out)
    out = GITHUB_TOKEN_RE.sub(lambda m: (stats.bump("github_token") or "<токен GitHub скрыт>"), out)
    out = BEARER_RE.sub(lambda m: (stats.bump("bearer") or f"{m.group(1)} <bearer скрыт>"), out)
    out = WG_KEY_RE.sub(lambda m: (stats.bump("wg_key") or f"{m.group(1)} = <ключ скрыт>"), out)
    out = MT_SECRET_RE.sub(lambda m: (stats.bump("mt_secret") or f"{m.group(1)}<секрет скрыт>"), out)
    out = TG_PROXY_RE.sub(lambda m: (stats.bump("tg_proxy_link") or "tg://proxy?<скрыто>"), out)
    out = ANDROID_ID_RE.sub(lambda m: (stats.bump("android_id") or f"{m.group(1)}=<id скрыт>"), out)
    out = IMEI_RE.sub(lambda m: (stats.bump("imei") or f"{m.group(1)}=<скрыт>"), out)
    out = SERIAL_RE.sub(lambda m: (stats.bump("serial") or f"{m.group(1)}=<серийный номер скрыт>"), out)
    out = WIN_USER_RE.sub(lambda m: (stats.bump("win_user") or f"{m.group(1)}<пользователь>"), out)
    # длинные hex/base64 — только если это похоже на ключ, а не на хеш APK в отчёте
    def _hex(m: re.Match[str]) -> str:
        token = m.group(0)
        before = out[max(0, m.start() - 40):m.start()].lower()
        # Контрольные суммы файлов (sha1/sha256/md5) — это не секрет, а доказательство
        # целостности. Без них отчёт о публикации нельзя проверить.
        if len(token) in (32, 40, 64) and any(h in before for h in ("sha256", "sha1", "md5",
                                                                   "checksum", "контрольн")):
            return token
        if len(token) == 64 and m.string.find("sha256" + token) >= 0:
            return token
        stats.bump("hex_long")
        return "<hex скрыт>"

    out = HEX32_RE.sub(_hex, out)

    def _b64(m: re.Match[str]) -> str:
        token = m.group(0)
        # Чистый hex длиной 32/40/64 — это хеш, а не base64-секрет.
        if re.fullmatch(r"[0-9a-fA-F]{32}|[0-9a-fA-F]{40}|[0-9a-fA-F]{64}", token):
            stats.bump("hex_hash_kept")
            return token
        stats.bump("b64_long")
        return "<base64 скрыт>"

    out = B64_LONG_RE.sub(_b64, out)
    out = PACKAGE_PII_RE.sub(lambda m: (stats.bump("messenger_package") or "com.other.app"), out)
    return out, stats


TEXT_SUFFIXES = {".txt", ".log", ".json", ".jsonl", ".csv", ".md", ".xml", ".html", ".yml",
                 ".yaml", ".cfg", ".ini", ".properties"}
BINARY_SKIP = {".png", ".jpg", ".jpeg", ".webp", ".perfetto-trace", ".zip", ".gz", ".apk",
               ".so", ".pftrace", ".mp4", ".wav"}


def redact_file(path: Path, out_path: Path | None = None, redact_public_ips: bool = False,
                stats: RedactStats | None = None) -> tuple[Path, RedactStats]:
    """Фильтрует один текстовый файл. Бинарные файлы копируются как есть (в них нет текста ПД)."""
    stats = stats or RedactStats()
    path = Path(path)
    out_path = Path(out_path) if out_path else path
    if path.suffix.lower() in BINARY_SKIP:
        if out_path != path:
            shutil.copy2(path, out_path)
        stats.skipped.append(f"{path.name} (бинарный, не фильтруется)")
        return out_path, stats
    if path.suffix.lower() not in TEXT_SUFFIXES and path.suffix:
        if out_path != path:
            shutil.copy2(path, out_path)
        stats.skipped.append(f"{path.name} (неизвестный тип, копирован без анализа)")
        return out_path, stats
    try:
        text = path.read_text(encoding="utf-8", errors="replace")
    except OSError:
        stats.skipped.append(f"{path.name} (не читается)")
        return out_path, stats
    clean, stats = redact_text(text, redact_public_ips=redact_public_ips, stats=stats)
    stats.files_processed += 1
    stats.bytes_in += len(text.encode("utf-8"))
    stats.bytes_out += len(clean.encode("utf-8"))
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(clean, encoding="utf-8")
    return out_path, stats


def redact_tree(src: Path, dst: Path, redact_public_ips: bool = False) -> RedactStats:
    """Рекурсивно фильтрует дерево файлов (используется перед публикацией)."""
    stats = RedactStats()
    src, dst = Path(src), Path(dst)
    for path in src.rglob("*"):
        if not path.is_file():
            continue
        rel = path.relative_to(src)
        redact_file(path, dst / rel, redact_public_ips=redact_public_ips, stats=stats)
    return stats


# --- bugreport -------------------------------------------------------------

BUGREPORT_KEEP_MARKERS = (
    "Build fingerprint", "Build type", "Kernel", "------ SYSTEM LOG", "------ EVENT LOG",
    "Package [org.telegram.messenger]", "ActivityManager", "ANR in", "FATAL EXCEPTION",
    "Estimated power use", "Battery History", "Network stats", "Perfetto", "thermal",
)


def bugreport_excerpt(zip_path: Path, out_path: Path, max_chars: int = 2_000_000,
                      redact_public_ips: bool = True) -> Path:
    """Делает безопасную выжимку bugreport (без публикации сырого архива).

    Сырой bugreport содержит данные других приложений и устройства. Мы оставляем только
    строки, релевантные нашему приложению и сбоям, и фильтруем ПД.
    """
    stats = RedactStats()
    chunks: list[str] = []
    total = 0
    try:
        with zipfile.ZipFile(zip_path) as zf:
            for name in zf.namelist():
                if name.endswith("/") or total > max_chars:
                    continue
                if not name.endswith((".txt", ".log", ".proto")):
                    continue
                try:
                    raw = zf.read(name).decode("utf-8", errors="replace")
                except (KeyError, OSError, zipfile.BadZipFile):
                    continue
                kept: list[str] = []
                for line in raw.splitlines():
                    if any(marker in line for marker in BUGREPORT_KEEP_MARKERS):
                        kept.append(line)
                if kept:
                    block = f"\n===== {name} =====\n" + "\n".join(kept[:4000])
                    clean, stats = redact_text(block, redact_public_ips=redact_public_ips,
                                               stats=stats)
                    chunks.append(clean)
                    total += len(clean)
    except (zipfile.BadZipFile, OSError) as e:
        chunks.append(f"Не удалось прочитать bugreport: {e}")
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text("\n".join(chunks), encoding="utf-8")
    stats_path = out_path.with_suffix(out_path.suffix + ".redaction.json")
    import json

    stats_path.write_text(json.dumps(stats.as_dict(), ensure_ascii=False, indent=2),
                          encoding="utf-8")
    return out_path
