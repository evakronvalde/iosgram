"""Маскирование секретов и персональных данных перед упаковкой результатов."""
import re
from collections import Counter

# (имя, regex, замена). Порядок важен: сначала самые специфичные.
_RULES = [
    ("wg_private_key", re.compile(r"(?im)^(\s*PrivateKey\s*=\s*)\S+"), r"\1<REDACTED_PRIVATE_KEY>"),
    ("wg_preshared_key", re.compile(r"(?im)^(\s*PresharedKey\s*=\s*)\S+"), r"\1<REDACTED_PSK>"),
    ("bot_token", re.compile(r"\b\d{6,12}:[A-Za-z0-9_-]{30,}\b"), "<REDACTED_BOT_TOKEN>"),
    ("api_key", re.compile(r"\b(?:sk|pk|AIza|ghp|gho|github_pat)[-_A-Za-z0-9]{20,}\b"), "<REDACTED_API_KEY>"),
    ("mtproto_secret", re.compile(r"\b(?:dd|ee)[0-9a-fA-F]{32}(?:[0-9a-fA-F]{2,})?\b"), "<REDACTED_MT_SECRET>"),
    ("secret_kv", re.compile(r"(?i)\b(secret|token|password|passwd|authorization|api[_-]?key|private[_-]?key)\b(\s*[=:]\s*)([^\s,;\"']+)"), r"\1\2<REDACTED>"),
    ("workers_dev", re.compile(r"\b[a-z0-9][a-z0-9-]*(?:\.[a-z0-9-]+)*\.workers\.dev\b", re.I), "<REDACTED>.workers.dev"),
    ("email", re.compile(r"\b[\w.+-]+@[\w-]+\.[\w.-]+\b"), "<REDACTED_EMAIL>"),
    ("phone", re.compile(r"(?<![\w.])\+\d[\d\s().-]{8,16}\d\b"), "<REDACTED_PHONE>"),
    ("mac", re.compile(r"\b(?:[0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}\b"), "<REDACTED_MAC>"),
    ("ssid", re.compile(r'(?i)\b(SSID|mWifiInfo SSID|ssid)(\s*[:=]\s*)("[^"\n]*"|[^\s,\n]+)'), r"\1\2<REDACTED_SSID>"),
    ("bssid", re.compile(r"(?i)\b(BSSID)(\s*[:=]\s*)\S+"), r"\1\2<REDACTED_BSSID>"),
    ("wg_base64_key", re.compile(r"(?<![A-Za-z0-9+/=])[A-Za-z0-9+/]{43}=(?![A-Za-z0-9+/=])"), "<REDACTED_B64_KEY>"),
    # локальные адреса сети: 192.168.a.b -> 192.168.a.x (топология сохраняется, хост скрыт)
    ("lan_ip", re.compile(r"\b(192\.168\.\d{1,3}\.)\d{1,3}\b"), r"\1x"),
    ("lan_ip10", re.compile(r"\b(10\.\d{1,3}\.\d{1,3}\.)\d{1,3}\b"), r"\1x"),
    ("lan_ip172", re.compile(r"\b(172\.(?:1[6-9]|2\d|3[01])\.\d{1,3}\.)\d{1,3}\b"), r"\1x"),
]


class Redactor:
    def __init__(self, enabled=True, extra_literals=None):
        self.enabled = enabled
        self.counts = Counter()
        self.literals = [x for x in (extra_literals or []) if x and len(x) >= 4]

    def text(self, s):
        if not self.enabled or not s:
            return s
        for lit in self.literals:
            if lit in s:
                self.counts["literal"] += s.count(lit)
                s = s.replace(lit, "<REDACTED_LITERAL>")
        for name, rx, rep in _RULES:
            s, n = rx.subn(rep, s)
            if n:
                self.counts[name] += n
        return s

    def report(self):
        return {"enabled": self.enabled, "replacements": dict(self.counts),
                "note": "Переписки и медиа не читаются. Публичные IP Telegram/Cloudflare сохранены намеренно - они нужны для анализа."}
