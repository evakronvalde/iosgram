# Отчёт диагностики iOSgram

- **Устройство**: samsung SM-A556E (Android 17, SDK 37, OneUI 90000)
- **Пакет логов**: `org.telegram.messenger.iosui.diag` v`13.4.6` (debuggable=True)
- **Пакет Perfetto**: `org.telegram.messenger.iosui` v`13.4.6` (debuggable=False, profileable=False)
- **Private DNS**: mode=`hostname` host=`free.pereval.top`

## Perfetto и gfxinfo (FPS / джанк)

- Пакет: `org.telegram.messenger.iosui` (debuggable=False, profileable=False)
- Трасса: `20261222-215112_release.perfetto-trace` (200.0 МБ) — открывать на https://ui.perfetto.dev
- Кадры: **6023**, jank: **800 (13.28%)**, p50=14мс, p90=32мс, p95=44мс, p99=81мс

## Проверки ТСПУ

| Сайт | Вердикт | Что помогает |
|---|---|---|
| www.youtube.com | не устанавливается TCP: похоже на блок по адресу или порту | — |
| www.instagram.com | не устанавливается TCP: похоже на блок по адресу или порту | — |
| x.com | похоже на фильтр по SNI | TLS record split; |
| soundcloud.com | TLS не проходит с любым SNI: адрес, отпечаток или сам сервер | — |
| discord.com | похоже на фильтр по SNI | TLS record split; |
| api.cloudflareclient.com | похоже на фильтр по SNI | TLS record split; |
| web.telegram.org | не устанавливается TCP: похоже на блок по адресу или порту | — |
| ya.ru | TLS проходит напрямую | TLS record split; SNI TCP split; TCP OOB + TLS split; |

- Telegram DC TCP: **0/15** успешно.
  - Ошибки: 149.154.175.53:443=ТАЙМАУТ, 149.154.175.53:80=ТАЙМАУТ, 149.154.175.53:5222=ТАЙМАУТ, 149.154.167.51:443=ТАЙМАУТ, 149.154.167.51:80=ТАЙМАУТ, 149.154.167.51:5222=ТАЙМАУТ, 149.154.167.91:443=ТАЙМАУТ, 149.154.167.91:80=ТАЙМАУТ, 149.154.167.91:5222=ТАЙМАУТ, 149.154.175.100:443=ТАЙМАУТ, 149.154.175.100:80=ТАЙМАУТ, 149.154.175.100:5222=ТАЙМАУТ, 91.108.56.130:443=ТАЙМАУТ, 91.108.56.130:80=ТАЙМАУТ, 91.108.56.130:5222=ТАЙМАУТ
- Тест 16 КБ: проверено 3, подозрение на обрыв 10–30 КБ: **0**
- UDP/QUIC: stun(stun.cloudflare.com:3478)=OK, stun(stun.l.google.com:19302)=ТАЙМАУТ, dns(1.1.1.1:53)=OK, dns(77.88.8.8:53)=OK, quic_version(1.1.1.1:443)=OK, quic_version(www.google.com:443)=ТАЙМАУТ

## ByeDPI (пресеты)

- Контроль без обхода: **1/5**
| Пресет | OK | Жив после | Ошибка / аргументы |
|---|---|---|---|
| `rostelecom_end` | 4/5 | True | `-o1 -r-5+se -T 1 -At,r,s -r1+s` |
| `soundcloud_ttl7` | 4/5 | True | `-f-1 -t7 -n www.google.com -d1+s -r1+s` |
| `byebyedpi_default` | 3/5 | True | `-Ku -a1 -An -o1 -At,r,s -d1` |
| `classic_t2_big4` | 3/5 | True | `-T 1 -s0 -o1 -d1 -r1+s -At,r,s -o1 -r-5+se -At,r,s -d1 -s1+s -r1+s -As` |
| `ladder_aggressive` | 3/5 | True | `-d1 -d3+s -s6+s -d9+s -s12+s -d15+s -s20+s -d25+s -s30+s -d35+s -r1+s -S -a1 -As` |
| `megafon_yota_sack` | 3/5 | True | `-s1 -q1 -Y -Ar -s5 -o1+s -At -f-1 -r1+s -As -s1 -o1+s -s-1 -An` |
| `mts_fake_tls` | 3/5 | True | `-o1 -r-5+se -a1 -At,r,s -d1 -n google.com -Qr -f-1 -r2 -a1 -An` |
| `universal_rf` | 3/5 | True | `-T 1 -r1+s -o1 -d1 -s0 -At,r,s -o1 -r-5+se -At,r,s -d1+s -r1+s -At,r,s -q1+s -s2` |
| `better_byedpi` | 2/5 | True | `-Kt,h -d1 -s1+s -r1+s -An -Ku -a1 -An` |
| `disorder3_split25` | 2/5 | True | `-d3 -s25+s -r1+s` |
| `fake_sni_ttl5` | 2/5 | True | `-n www.google.com -q1+s -O1 -s25+s -t5` |
| `megafon_2026` | 2/5 | True | `-q1+s -s25+s -o5+s -As` |
| `oob_http_mix` | 2/5 | True | `-T 1 -o1 -r1+s -M h,d -At,r,s -d1+s -r1+s` |
| `tlsrec_auto_2026` | 2/5 | True | `-T 1 -r1+s -d1+s -At,r,s -o2 -r1+s -d1 -At,r,s -f-1 -t3 -n www.google.com -r1+s ` |
| `disorder_sni_fast` | 1/5 | True | `-T 1 -d1+s -r1+s -At,r,s -s1+s -r1+s -At,r,s -d2 -r2` |
| `rostelecom_oob25` | 1/5 | True | `-o1 -o25+s -T 1 -At,r,s -r1+s` |

## WS-прокси, конфликт с ByeDPI и сторож

| Режим | Старт | Running | DC2 | DC4 | Рестартов сторожа |
|---|---|---|---|---|---|
| `auto / chunk_relay` | OK (45 мс) | True | ✓ 555 мс | ✓ 269 мс | 0 |
| `warp / chunk_relay` | OK (36 мс) | True | ✓ 112 мс | ✓ 182 мс | 0 |
| `warp_first / chunk_relay` | OK (49 мс) | True | ✓ 105 мс | ✓ 179 мс | 0 |
| `cf_first / chunk_relay` | OK (42 мс) | True | ✓ 288 мс | ✓ 320 мс | 0 |
| `cf_only / chunk_relay` | OK (32 мс) | True | ✓ 283 мс | ✓ 434 мс | 0 |
| `worker_first / chunk_relay` | OK (45 мс) | True | ✓ 855 мс | ✓ 785 мс | 0 |
| `worker_first / legacy_websocket` | OK (39 мс) | True | ✓ 286 мс | ✓ 1715 мс | 0 |
| `worker_only / chunk_relay` | OK (37 мс) | True | ✓ 754 мс | ✓ 769 мс | 0 |
| `worker_only / legacy_websocket` | OK (21 мс) | True | ✓ 388 мс | ✓ 4314 мс | 0 |
| `direct_with_fallback / chunk_relay` | OK (74 мс) | True | ✓ 10507 мс | ✓ 10673 мс | 0 |
| `direct_only / chunk_relay` | OK (31 мс) | True | ✗ SocketException: Connection reset | ✗ SocketException: Connection reset | 0 |
| `worker_only byedpi=true` | OK (33 мс) | True | ✓ 1157 мс | ✓ 1764 мс | 0 |
| `worker_only byedpi=false` | OK (45 мс) | True | ✓ 769 мс | ✓ 836 мс | 0 |
| `warp / auto` | OK (37 мс) | True | ✗ SocketException: Connection reset | ✗ SocketException: Connection reset | 0 |
| `warp / awg31_stun` | OK (44 мс) | True | ✓ 139 мс | ✓ 119 мс | 0 |
| `warp / awg31_sip` | OK (49 мс) | True | ✓ 272 мс | ✓ 173 мс | 0 |
| `warp / awg31_dns` | OK (65 мс) | True | ✓ 193 мс | ✓ 176 мс | 0 |
| `warp / awg31_dtls` | OK (70 мс) | True | ✗ SocketException: Connection reset | ✗ SocketException: Connection reset | 0 |
| `warp / awg31_quic` | OK (87 мс) | True | ✗ SocketException: Connection reset | ✗ SocketException: Connection reset | 0 |
| `warp / awg20` | OK (53 мс) | True | ✗ SocketException: Connection reset | ✗ SocketException: Connection reset | 0 |
| `warp / junk_only` | OK (42 мс) | True | ✗ SocketException: Connection reset | ✗ SocketException: Connection reset | 0 |

### Конфликт: перезапуск ByeDPI под активным ws-proxy
- start=`OK (23 мс)` before=`✓ 912 мс` byePort=`0` after=`✓ 1309 мс`

## WARP

- Режимы обфускации: `auto` (OK (7 мс)), `awg31_stun` (OK (5 мс)), `awg31_sip` (OK (26 мс)), `awg31_dns` (OK (5 мс)), `awg31_dtls` (OK (17 мс)), `awg31_quic` (OK (10 мс)), `awg20` (OK (6 мс)), `junk_only` (OK (16 мс))
| Endpoint | мс | Ответ ядра |
|---|---|---|
| `engage.cloudflareclient.com:2408` | 3381 | `{"ok":true,"code":"ok","endpoint":"162.159.192.1:2408","last_handshake_unix":179` |
| `162.159.195.1:2408` | 3388 | `{"ok":true,"code":"ok","endpoint":"162.159.195.1:2408","last_handshake_unix":179` |
| `162.159.192.1:2408` | 3412 | `{"ok":true,"code":"ok","endpoint":"162.159.192.1:2408","last_handshake_unix":179` |
| `162.159.192.7:880` | 3422 | `{"ok":true,"code":"ok","endpoint":"162.159.192.7:880","last_handshake_unix":1797` |
| `162.159.193.1:500` | 3441 | `{"ok":true,"code":"ok","endpoint":"162.159.193.1:500","last_handshake_unix":1797` |
| `8.35.211.1:2408` | 3471 | `{"ok":true,"code":"ok","endpoint":"8.35.211.1:2408","last_handshake_unix":179796` |
| `8.39.125.1:2408` | 3471 | `{"ok":true,"code":"ok","endpoint":"8.39.125.1:2408","last_handshake_unix":179796` |
| `162.159.195.10:943` | 3472 | `{"ok":true,"code":"ok","endpoint":"162.159.195.10:943","last_handshake_unix":179` |
| `8.34.146.9:500` | 3509 | `{"ok":true,"code":"ok","endpoint":"8.34.146.9:500","last_handshake_unix":1797966` |
| `8.47.69.1:2408` | 3514 | `{"ok":true,"code":"ok","endpoint":"8.47.69.1:2408","last_handshake_unix":1797966` |
| `8.39.125.10:4500` | 3521 | `{"ok":true,"code":"ok","endpoint":"8.39.125.10:4500","last_handshake_unix":17979` |
| `8.34.146.1:2408` | 3523 | `{"ok":true,"code":"ok","endpoint":"8.34.146.1:2408","last_handshake_unix":179796` |
| `162.159.192.1:4500` | 3523 | `{"ok":true,"code":"ok","endpoint":"162.159.192.1:4500","last_handshake_unix":179` |
| `162.159.195.2:7156` | 3527 | `{"ok":true,"code":"ok","endpoint":"162.159.195.2:7156","last_handshake_unix":179` |
| `162.159.192.12:1701` | 3530 | `{"ok":true,"code":"ok","endpoint":"162.159.192.12:1701","last_handshake_unix":17` |

## Выдержки из logcat (E/proxy, ошибки, краши)

- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:56:57.941 E/proxy   ( 1884): split cancel: pos=1-0, n=262`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:56:59.258 E/proxy   ( 1884): recv: Connection timed out`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:56:59.511 E/proxy   ( 1884): split cancel: pos=1-0, n=258`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:56:59.695 E/proxy   ( 1884): split cancel: pos=1-0, n=261`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:01.114 E/proxy   ( 1884): recv: Connection timed out`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:03.803 E/proxy   ( 1884): recv: No route to host`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:07.902 E/proxy   ( 1884): connect error fd=925 dst=31.13.72.174:443 errno=110 (Connection timed out)`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:07.902 E/proxy   ( 1884): socks5 connect failed fd=918 errno=110 (Connection timed out) -> rep=0x04`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:10.459 E/proxy   ( 1884): connect error fd=1016 dst=31.13.72.174:443 errno=110 (Connection timed out)`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:10.459 E/proxy   ( 1884): socks5 connect failed fd=1043 errno=110 (Connection timed out) -> rep=0x04`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:10.995 E/proxy   ( 1884): split cancel: pos=1-0, n=252`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:11.260 E/proxy   ( 1884): recv: Connection reset by peer`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:11.263 E/proxy   ( 1884): accept: Invalid argument`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:12.766 E/proxy   ( 1884): recv: Connection timed out`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:15.802 E/proxy   ( 1884): connect error fd=1080 dst=142.251.152.4:443 errno=110 (Connection timed out)`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:15.802 E/proxy   ( 1884): socks5 connect failed fd=1091 errno=110 (Connection timed out) -> rep=0x04`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:16.126 E/proxy   ( 1884): recv: Connection timed out`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:18.746 E/proxy   ( 1884): recv: No route to host`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:21.786 E/proxy   ( 1884): connect error fd=257 dst=31.13.72.174:443 errno=110 (Connection timed out)`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:21.786 E/proxy   ( 1884): socks5 connect failed fd=259 errno=110 (Connection timed out) -> rep=0x04`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:24.137 E/proxy   ( 1884): accept: Invalid argument`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:32.923 E/proxy   ( 1884): connect error fd=343 dst=31.13.72.174:443 errno=110 (Connection timed out)`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:32.923 E/proxy   ( 1884): socks5 connect failed fd=350 errno=110 (Connection timed out) -> rep=0x04`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:35.236 E/proxy   ( 1884): accept: Invalid argument`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:44.283 E/proxy   ( 1884): connect error fd=343 dst=31.13.72.174:443 errno=110 (Connection timed out)`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:44.283 E/proxy   ( 1884): socks5 connect failed fd=350 errno=110 (Connection timed out) -> rep=0x04`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:46.650 E/proxy   ( 1884): connect error fd=269 dst=31.13.72.174:443 errno=110 (Connection timed out)`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:46.650 E/proxy   ( 1884): socks5 connect failed fd=372 errno=110 (Connection timed out) -> rep=0x04`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:51.319 E/proxy   ( 1884): accept: Invalid argument`
- `[logcat_20261222-215112_3_byedpi.txt] 12-22 21:57:55.482 E/proxy   ( 1884): connect error fd=272 dst=31.13.72.174:443 errno=110 (Connection timed out)`
