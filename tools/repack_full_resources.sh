#!/usr/bin/env bash
# 33h-fix: возвращает в R8-APK полную (неурезанную) таблицу ресурсов той же сборки.
# Нужен, если optimized resource shrinker выкинул ресурсы (NotFoundException при старте).
# Код (dex), assets и lib берутся из APK, а resources.arsc + res/ + AndroidManifest.xml — из
# linked-resources-proto-format (processResources той же сборки), сконвертированного в binary.
# ID ресурсов в dex совпадают с полной таблицей (урезанная таблица только теряет записи, не перенумеровывает).
#   repack_full_resources.sh builds/iOSgram-33h-arm64.apk
set -e
APK=${1:?apk}; T=~/tg-ios2android; REPO=~/.cache/repos/android; K=$T/keys
source ~/.cache/buildenv/env.sh; BT=$(ls -d $ANDROID_HOME/build-tools/* | tail -1)
PROTO=$REPO/TMessagesProj_App/build/intermediates/linked_resources_proto_format/afatDebug/processAfatDebugResources/linked-resources-proto-format-afatDebug.ap_
$BT/aapt2 convert --output-format binary -o /tmp/full_bin.ap_ "$PROTO"
python3 - "$APK" /tmp/full_bin.ap_ /tmp/fix_unsigned.apk <<'PY'
import sys, zipfile
apk, ap, out = sys.argv[1:]
def sig(n): return n.startswith('META-INF/') and any(n.endswith(e) for e in ('.SF', '.RSA', '.DSA', '.EC', 'MANIFEST.MF'))
with zipfile.ZipFile(apk) as za, zipfile.ZipFile(ap) as zr, zipfile.ZipFile(out, 'w') as zo:
    def put(info, data):
        ni = zipfile.ZipInfo(info.filename, date_time=(1981, 1, 1, 1, 1, 2)); ni.external_attr = info.external_attr or (0o644 << 16)
        stored = info.compress_type == zipfile.ZIP_STORED or info.filename == 'resources.arsc'
        if stored: zo.writestr(ni, data, compress_type=zipfile.ZIP_STORED)
        else: zo.writestr(ni, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)
    for i in zr.infolist(): put(i, zr.read(i.filename))
    for i in za.infolist():
        n = i.filename
        if n in ('AndroidManifest.xml', 'resources.arsc') or n.startswith('res/') or sig(n): continue
        put(i, za.read(n))
PY
$BT/zipalign -f -P 16 4 /tmp/fix_unsigned.apk /tmp/fix_aligned.apk && rm -f /tmp/fix_unsigned.apk /tmp/full_bin.ap_
$BT/apksigner sign --ks $T/release.keystore --ks-key-alias androidkey --ks-pass pass:android --key-pass pass:android \
  --next-signer --ks $K/iosgram-release.jks --ks-key-alias iosgram --ks-pass file:$K/iosgram-release.password \
  --lineage $K/iosgram-lineage.bin --rotation-min-sdk-version 28 --out "$APK" /tmp/fix_aligned.apk
rm -f /tmp/fix_aligned.apk "$APK.idsig"
$BT/aapt2 dump resources "$APK" | grep "type string"
echo "APK: $APK ($(du -h "$APK" | cut -f1))"
