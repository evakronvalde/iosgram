"""Версия диагностического комплекса и «привязка» к исследуемому Release iOSGram.

Значения ниже — это ФАКТЫ, извлечённые из исходного кода Release v34.7-3c5396e
(см. tools/diagnostics/docs/06_RELEASE_ANALYSIS_RU.md). Они не «настройки ради настроек»:
на них опираются проверки «тестируем именно эту сборку».
"""

from __future__ import annotations

# --- сам комплекс ---------------------------------------------------------
SUITE_NAME = "iOSGram Diagnostic Suite"
SUITE_VERSION = "1.0.0"
SUITE_STAGE = "этап 5 (разработка)"

# --- исследуемый Release --------------------------------------------------
RELEASE_TAG = "v34.7-3c5396e"
RELEASE_NAME = "iOSgram 34.7 (3c5396e)"
RELEASE_COMMIT = "3c5396ea14942e5356c4272e5caa760ff1562564"
RELEASE_DATE_UTC = "2026-12-20T10:04:08Z"
RELEASE_BRANCH = "arena/8c51cf6e-iosgram"
RELEASE_APK = "iOSgram-34.7-arm64.apk"
RELEASE_APK_SHA256 = "943aea3b099d7cfc21e0f3e421a31e76f3e27214ab781aad656e5382146fbc67"

# --- приложение -----------------------------------------------------------
APP_PACKAGE = "org.telegram.messenger"

# Пакет может отличаться (форк, другая сборка). Мастер определяет его на телефоне
# и вызывает set_package(); по умолчанию — эталонный org.telegram.messenger.
_active_package = APP_PACKAGE


def set_package(name: str | None) -> None:
    """Запоминает пакет приложения на этот запуск (после проверки на телефоне)."""
    global _active_package
    _active_package = (name or "").strip() or APP_PACKAGE


def get_package() -> str:
    return _active_package
APP_STAGE = "34.7"
APP_UPSTREAM_VERSION = "13.4.6"
APP_UPSTREAM_CODE = 7421
APP_BUILD_CODE = 7430
# Псевдонимы для кода, который проверяет установленную версию (DeviceProbe/мастер/отчёт).
APP_VERSION_NAME = APP_UPSTREAM_VERSION
APP_VERSION_CODE = APP_BUILD_CODE

# Файлы настроек внутри приложения (недоступны без root; читаются/меняются только через UI).
PREFS_IOSGRAM = "iosgram"          # IosgramConfig.prefs()
PREFS_SYSTEM_CONFIG = "systemConfig"
PREFS_CRASH = "iosgram_crash"
CRASH_FILE_IN_APP = "iosgram_last_crash.txt"

# --- встроенные сетевые компоненты (JNI, в процессе приложения) -----------
WSPROXY_SO = "libtgwsproxy.so"
BYEDPI_SO = "libiosgramdpi.so"
NATIVE_LIBS = (WSPROXY_SO, BYEDPI_SO)
WSPROXY_UPSTREAM = "Regstar2/tg-ws-proxy-android"
WSPROXY_UPSTREAM_COMMIT = "c0b53bdb3fa37acdbca9a61ffb7d1d51c5386432"
BYEDPI_UPSTREAM = "hufrea/byedpi (ciadpi)"
BYEDPI_UPSTREAM_COMMIT = "ba532298de7b28cfe854aea83d061369d13ca290"
BYEDPI_VERSION_STRING = "ciadpi 0.17.3+38 (ba53229)"

# Порты локальных слушателей (только loopback).
WSPROXY_MT_PORT_DEFAULT = 1443   # MTProto-фронтенд по умолчанию (mtFrontend()==true)
WSPROXY_SOCKS_PORT_DEFAULT = 1080  # SOCKS5-фронтенд, если выбран тип SOCKS5
BYEDPI_PORT_PREFERRED = 1089     # «стабильный» порт, который выбирает IosgramDpiBypass

# Маршруты (строки режимов ровно как в IosgramWsProxy).
ROUTES = {
    "auto": "Авто",
    "warp": "Только WARP (AmneziaWG)",
    "warp_first": "Сначала WARP, затем запасные",
    "cf_first": "Сначала Cloudflare",
    "cf_only": "Только Cloudflare",
    "worker_first": "Сначала CF Worker",
    "worker_only": "Только CF Worker",
    "direct_with_fallback": "WebSocket, затем запасные",
    "direct_only": "Только WebSocket",
}

# Внутренние «бэкенды» маршрутов, которые видит Go-ядро.
BACKENDS = ("cf_proxy_ws", "direct_ws", "cf_worker_ws", "awg_warp")
# tcp_fallback в этой версии жёстко выключен: tokens.add("@route_tcp_fallback=0")
TCP_FALLBACK_ENABLED_IN_RELEASE = False

# 16 пресетов ByeDPI, вшитых в приложение (id -> аргументы ciadpi).
BYEDPI_PRESETS = {
    "universal_rf": "-T 1 -r1+s -o1 -d1 -s0 -At,r,s -o1 -r-5+se -At,r,s -d1+s -r1+s -At,r,s "
                    "-q1+s -s25+s -o5+s -At,r,s -s1 -q1 -Y -r1+s -At,r,s -Ku -a1 -An -o1 -d1",
    "classic_t2_big4": "-T 1 -s0 -o1 -d1 -r1+s -At,r,s -o1 -r-5+se -At,r,s -d1 -s1+s -r1+s -As",
    "byebyedpi_default": "-Ku -a1 -An -o1 -At,r,s -d1",
    "better_byedpi": "-Kt,h -d1 -s1+s -r1+s -An -Ku -a1 -An",
    "rostelecom_end": "-o1 -r-5+se -T 1 -At,r,s -r1+s",
    "rostelecom_oob25": "-o1 -o25+s -T 1 -At,r,s -r1+s",
    "megafon_2026": "-q1+s -s25+s -o5+s -As",
    "megafon_yota_sack": "-s1 -q1 -Y -Ar -s5 -o1+s -At -f-1 -r1+s -As -s1 -o1+s -s-1 -An",
    "mts_fake_tls": "-o1 -r-5+se -a1 -At,r,s -d1 -n google.com -Qr -f-1 -r2 -a1 -An",
    "ladder_aggressive": "-d1 -d3+s -s6+s -d9+s -s12+s -d15+s -s20+s -d25+s -s30+s -d35+s -r1+s -S -a1 -As",
    "fake_sni_ttl5": "-n www.google.com -q1+s -O1 -s25+s -t5",
    "soundcloud_ttl7": "-f-1 -t7 -n www.google.com -d1+s -r1+s",
    "disorder3_split25": "-d3 -s25+s -r1+s",
    "oob_http_mix": "-T 1 -o1 -r1+s -M h,d -At,r,s -d1+s -r1+s",
    "tlsrec_auto_2026": "-T 1 -r1+s -d1+s -At,r,s -o2 -r1+s -d1 -At,r,s -f-1 -t3 -n www.google.com "
                        "-r1+s -At,r,s -d1 -s1+s -r1+s",
    "disorder_sni_fast": "-T 1 -d1+s -r1+s -At,r,s -s1+s -r1+s -At,r,s -d2 -r2",
}
