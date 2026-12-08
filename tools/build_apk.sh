#!/usr/bin/env bash
# Сборка APK (debug, arm64-v8a) с наложенным overlay.
# Нативная часть (C/C++, ~20 мин) собирается один раз и кэшируется в ~/.cache/prebuilt-native;
# дальше Java/ресурсы пересобираются за ~10 мин.
#   build_apk.sh            — обычная сборка
#   build_apk.sh --native   — принудительно пересобрать нативные библиотеки
set -euo pipefail
if [ "${IOSGRAM_ENABLE_SWAP:-0}" = "1" ] && ! grep -q /swapfile /proc/swaps; then
  sudo fallocate -l 6G /swapfile && sudo chmod 600 /swapfile && sudo /sbin/mkswap /swapfile && sudo /sbin/swapon /swapfile
fi
T=${IOSGRAM_PROJECT_DIR:-$HOME/tg-ios2android}
REPO=${IOSGRAM_ANDROID_DIR:-$HOME/.cache/repos/android}
NATIVE=${IOSGRAM_NATIVE_DIR:-$HOME/.cache/prebuilt-native}
BUILD_ENV=${IOSGRAM_BUILD_ENV_DIR:-$HOME/.cache/buildenv}
[ -f "$BUILD_ENV/env.sh" ] || bash "$T/tools/setup_build_env.sh"
source "$BUILD_ENV/env.sh"
cd "$REPO"; echo "sdk.dir=$ANDROID_HOME" > local.properties
if [ "${1:-}" = "--native" ] || [ ! -f $NATIVE/arm64-v8a/libtmessages.49.so ]; then
  # 33a PERF-01: Release (-O2 -DNDEBUG -fno-lto -g0) CMake/Ninja build in ~/.cache/cxx-rel (16 KB page aligned)
  CMAKE_BIN=$ANDROID_HOME/cmake/3.22.1/bin
  CXX_REL=$HOME/.cache/cxx-rel
  rm -rf "$CXX_REL" && mkdir -p "$CXX_REL"
  $CMAKE_BIN/cmake -S "$REPO/TMessagesProj/jni" -B "$CXX_REL" -G Ninja \
    -DCMAKE_BUILD_TYPE=Release \
    -DANDROID_ABI=arm64-v8a \
    -DANDROID_PLATFORM=android-23 \
    -DANDROID_NDK="$ANDROID_NDK_HOME" \
    -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
    -DANDROID_STL=c++_static \
    -DCMAKE_C_FLAGS_RELEASE="-O2 -DNDEBUG -fno-lto -g0" \
    -DCMAKE_CXX_FLAGS_RELEASE="-O2 -DNDEBUG -fno-lto -g0" \
    -DCMAKE_SHARED_LINKER_FLAGS="-Wl,-z,max-page-size=16384"
  $CMAKE_BIN/ninja -C "$CXX_REL" -j "$(nproc 2>/dev/null || echo 4)" tmessages.49 twidget
  STRIP=$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip
  mkdir -p "$NATIVE/arm64-v8a"
  for l in libtmessages.49.so libtwidget.so; do $STRIP --strip-unneeded -o "$NATIVE/arm64-v8a/$l" "$CXX_REL/$l" || $STRIP --strip-unneeded -o "$NATIVE/arm64-v8a/$l" "$CXX_REL/twidget/$l"; done
  rm -rf "$CXX_REL"
fi
PROXY_HASH="$(sha256sum "$T/tools/build_wsproxy.sh" "$T/tools/byedpi_jni.c" "$T/tools/wsproxy_jni.c" | awk '{print $1}' | sha256sum | awk '{print $1}')"
CACHED_PROXY_HASH="$(cat "$NATIVE/arm64-v8a/proxy_sources.sha256" 2>/dev/null || true)"
if [ ! -f "$NATIVE/arm64-v8a/libtgwsproxy.so" ] || [ ! -f "$NATIVE/arm64-v8a/libiosgramws.so" ] || [ ! -f "$NATIVE/arm64-v8a/libiosgramdpi.so" ] || [ "$CACHED_PROXY_HASH" != "$PROXY_HASH" ]; then
  bash "$T/tools/build_wsproxy.sh"
  echo "$PROXY_HASH" > "$NATIVE/arm64-v8a/proxy_sources.sha256"
fi
# libs extracted from an old APK that come from AARs → "2 files found with path" in mergeNativeLibs
rm -f $NATIVE/arm64-v8a/liblanguage_id_l2c_jni.so $NATIVE/arm64-v8a/libdatastore_shared_counter.so $NATIVE/arm64-v8a/libjnidispatch.so $NATIVE/arm64-v8a/libvosk.so $NATIVE/arm64-v8a/libjnidispatch.so $NATIVE/arm64-v8a/libvosk.so $NATIVE/arm64-v8a/libjnidispatch.so $NATIVE/arm64-v8a/libvosk.so
# --native-only: только нативная часть (Java-исходники в это время можно править)
[ "${1:-}" = "--native-only" ] && { echo NATIVE_DONE; exit 0; }
# 33h: R8 на 2 ГБ RAM — сначала всё до minify отдельной JVM, затем R8 в свежей JVM (меньше мусора в куче → меньше свопа)
GARGS="-Pandroid.injected.build.abi=arm64-v8a -Pandroid.injected.testOnly=false -PprebuiltNative=$NATIVE"
if [ "${1:-}" != "--repack-only" ]; then
  if [ "${1:-}" != "--r8-only" ]; then
    ./gradlew --no-daemon --console=plain :TMessagesProj_App:processAfatDebugResources :TMessagesProj_App:mergeAfatDebugJavaResource :TMessagesProj_App:mergeAfatDebugGeneratedProguardFiles :TMessagesProj_App:expandAfatDebugArtProfileWildcards :TMessagesProj_App:mergeAfatDebugStartupProfile :TMessagesProj_App:compileAfatDebugJavaWithJavac :TMessagesProj:bundleLibRuntimeToJarDebug $GARGS
    [ "${1:-}" = "--javac-only" ] && { echo JAVAC_DONE; exit 0; }
  fi
  ./gradlew --no-daemon --console=plain :TMessagesProj_App:assembleAfatDebug -Pandroid.injected.build.abi=arm64-v8a -Pandroid.injected.testOnly=false -PprebuiltNative=$NATIVE
  [ "${1:-}" = "--r8-only" ] && { echo R8_DONE; exit 0; }
fi
mkdir -p $T/builds ~/.cache/ws-offload/builds
# в workspace держим только последний APK (лимит снапшота ~128 МБ)
find $T/builds -name "*.apk" -exec mv {} ~/.cache/ws-offload/builds/ \;
STAGE=$(grep -o 'STAGE = "[^"]*"' $REPO/TMessagesProj/src/main/java/org/telegram/ui/iosgram/IosgramConfig.java | cut -d'"' -f2)
OUT=$T/builds/iOSgram-${STAGE:-dev}-arm64.apk
BT=$(ls -d $ANDROID_HOME/build-tools/* | tail -1)
SRC_APK="TMessagesProj_App/build/outputs/apk/afat/debug/app.apk"
[ -f "$SRC_APK" ] || SRC_APK="TMessagesProj_App/build/intermediates/apk/afat/debug/app.apk"
if [ -f "TMessagesProj_App/build/intermediates/apk/afat/debug/app.apk" ] && [ "TMessagesProj_App/build/intermediates/apk/afat/debug/app.apk" -nt "$SRC_APK" ]; then
  SRC_APK="TMessagesProj_App/build/intermediates/apk/afat/debug/app.apk"
fi
R8_MARKER="TMessagesProj_App/build/intermediates/dex/afatDebug/minifyAfatDebugWithR8"
# инкрементальная упаковка оставляет в APK «дыры» (+15 МБ за 3 сборки) — пересобираем zip и подписываем тем же ключом
python3 - "$BT/d8" "$SRC_APK" "/tmp/repacked9.apk" "$R8_MARKER" <<'PY'
import glob, os, shutil, subprocess, sys, tempfile, zipfile
d8, src_apk, dst_apk, r8_marker = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4]
r8_already_ran = os.path.isdir(r8_marker)
tmpd = tempfile.mkdtemp(prefix='dexopt_')
try:
    outd = os.path.join(tmpd, 'out')
    os.makedirs(outd, exist_ok=True)
    if r8_already_ran:
        with zipfile.ZipFile(src_apk, 'r') as zin:
            for info in zin.infolist():
                if info.filename.startswith('classes') and info.filename.endswith('.dex') and '/' not in info.filename:
                    with open(os.path.join(outd, info.filename), 'wb') as f:
                        f.write(zin.read(info.filename))
    else:
        dex_in = []
        jdollar_dex = []
        with zipfile.ZipFile(src_apk, 'r') as zin:
            for info in zin.infolist():
                if info.filename.startswith('classes') and info.filename.endswith('.dex') and '/' not in info.filename:
                    raw = zin.read(info.filename)
                    if b'Lj$/' in raw:
                        jdollar_dex.append(raw)
                    else:
                        p_in = os.path.join(tmpd, info.filename)
                        with open(p_in, 'wb') as f:
                            f.write(raw)
                        dex_in.append(p_in)
        subprocess.check_call([d8, '-JXmx1536m', '--release', '--min-api', '23', '--output', outd] + sorted(dex_in))
        next_idx = len([fn for fn in os.listdir(outd) if fn.endswith('.dex')]) + 1
        for raw in jdollar_dex:
            with open(os.path.join(outd, f'classes{next_idx}.dex'), 'wb') as f:
                f.write(raw)
            next_idx += 1
    with zipfile.ZipFile(src_apk, 'r') as zin, zipfile.ZipFile(dst_apk, 'w') as zout:
        for fn in sorted(os.listdir(outd)):
            if fn.endswith('.dex'):
                ni = zipfile.ZipInfo(fn, date_time=(1981, 1, 1, 1, 1, 2))
                ni.external_attr = 0o644 << 16
                with open(os.path.join(outd, fn), 'rb') as f:
                    zout.writestr(ni, f.read(), compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)
        for info in zin.infolist():
            if info.filename.startswith('classes') and info.filename.endswith('.dex') and '/' not in info.filename:
                continue
            if info.filename.startswith('META-INF/') and any(info.filename.endswith(ext) for ext in ('.SF', '.RSA', '.DSA', '.EC', 'MANIFEST.MF')):
                continue
            data = zin.read(info.filename)
            ni = zipfile.ZipInfo(info.filename, date_time=(1981, 1, 1, 1, 1, 2))
            ni.external_attr = info.external_attr
            ni.create_system = info.create_system
            if info.compress_type == zipfile.ZIP_STORED:
                zout.writestr(ni, data, compress_type=zipfile.ZIP_STORED)
            else:
                zout.writestr(ni, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)
finally:
    shutil.rmtree(tmpd, ignore_errors=True)
PY
$BT/zipalign -f -P 16 4 /tmp/repacked9.apk /tmp/aligned.apk
rm -f /tmp/repacked9.apk
# Clean single-key signing (v1+v2+v3 with private keys/iosgram-release.jks ONLY) for primary APK:
# Drops the leaked public DrKLO/Telegram release.keystore (androidkey/pass:android) that triggers AV false positives.
# Also emits an optional dual-signed v3 lineage bridge APK (*-upgrade-lineage.apk) so existing 73909 users can
# optionally in-place upgrade to export a full v2 settings backup before clean-installing the pure key APK.
K=$T/keys
BRIDGE_OUT="${OUT%.apk}-upgrade-lineage.apk"
rm -f "$BRIDGE_OUT" "$BRIDGE_OUT.idsig"
if [ -f $K/iosgram-release.jks ]; then
  $BT/apksigner sign --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
    --ks $K/iosgram-release.jks --ks-key-alias iosgram --ks-pass file:$K/iosgram-release.password \
    --out $OUT /tmp/aligned.apk
  if [ -f $T/release.keystore ] && [ -f $K/iosgram-lineage.bin ]; then
    $BT/apksigner sign --ks $T/release.keystore --ks-key-alias androidkey --ks-pass pass:android --key-pass pass:android \
      --next-signer --ks $K/iosgram-release.jks --ks-key-alias iosgram --ks-pass file:$K/iosgram-release.password \
      --lineage $K/iosgram-lineage.bin --rotation-min-sdk-version 28 --out "$BRIDGE_OUT" /tmp/aligned.apk
    echo "=== Bridge lineage APK certs ==="
    $BT/apksigner verify -v --print-certs "$BRIDGE_OUT" | grep -E "Verified using|Signer #|DN:"
    rm -f "$BRIDGE_OUT.idsig"
  fi
else
  echo "WARNING: нет keys/iosgram-release.jks — подпись только публичным ключом"
  $BT/apksigner sign --ks $T/release.keystore --ks-pass pass:android --ks-key-alias androidkey --key-pass pass:android --out $OUT /tmp/aligned.apk
fi
echo "=== Primary clean APK certs ==="
$BT/apksigner verify -v --print-certs $OUT | grep -E "Verified using|Signer #|DN:"
rm -f /tmp/aligned.apk $OUT.idsig
echo "APK: $OUT ($(du -h $OUT | cut -f1))"
if [ -f "$BRIDGE_OUT" ]; then echo "BRIDGE APK: $BRIDGE_OUT ($(du -h "$BRIDGE_OUT" | cut -f1))"; fi
# проверка: APK с testOnly=true телефон не ставит («Приложение не установлено»)
if $BT/aapt2 dump xmltree --file AndroidManifest.xml $OUT | grep -E "testOnly.*=true" > /dev/null; then echo "ERROR: testOnly=true в APK"; exit 3; fi
echo "testOnly: OK"
# 33h-fix2: «ворота» перед выдачей — обе ошибки первой сборки 33h ловятся здесь
#   apk_rescheck  — ID ресурсов из кода есть в resources.arsc (NotFoundException при старте)
#   dex_regcheck  — нет чтения неинициализированных регистров (VerifyError от ART)
#   apk_classcheck — enabled manifest classes are present in DEX
#   apk_native_pagecheck — every packaged ELF PT_LOAD supports 16-KB pages
NSTR=$($BT/aapt2 dump resources $OUT | grep -o "type string id=[0-9a-f]* entryCount=[0-9]*" | grep -o "[0-9]*$")
echo "strings in arsc: $NSTR"; [ "${NSTR:-0}" -ge 12000 ] || { echo "GATE FAIL: strings $NSTR < 12000"; exit 3; }
python3 "$T/tools/apk_rescheck.py" "$OUT"
python3 "$T/tools/dex_regcheck.py" "$OUT" > /tmp/regcheck.log || { tail -20 /tmp/regcheck.log; echo "GATE FAIL: unverifiable dex"; exit 3; }
tail -1 /tmp/regcheck.log
python3 "$T/tools/apk_classcheck.py" "$OUT"
python3 "$T/tools/apk_native_pagecheck.py" "$OUT"
echo GATES_OK
