#!/usr/bin/env bash
# Среда сборки Telegram Android (по Dockerfile DrKLO): JDK 17, SDK 36, build-tools 36.0.0, NDK 27.2.12479018, CMake 3.22.1
set -e
ENV=${IOSGRAM_BUILD_ENV_DIR:-$HOME/.cache/buildenv}; mkdir -p "$ENV"; cd "$ENV"
# Optional low-memory swap for local sandboxes; CI runners should use their allocated RAM.
if [ "${IOSGRAM_ENABLE_SWAP:-0}" = "1" ] && ! grep -q /swapfile /proc/swaps; then
  sudo fallocate -l 6G /swapfile && sudo chmod 600 /swapfile && sudo /sbin/mkswap /swapfile && sudo /sbin/swapon /swapfile
fi
# Keep Gradle and Android user data outside the project tree.
export GRADLE_USER_HOME=${GRADLE_USER_HOME:-$HOME/.cache/gradle-home} ANDROID_USER_HOME=${ANDROID_USER_HOME:-$HOME/.cache/android-user}
mkdir -p "$GRADLE_USER_HOME" "$ANDROID_USER_HOME" && printf "org.gradle.jvmargs=-Xmx2560m -XX:MaxMetaspaceSize=1024m -XX:+UseSerialGC\norg.gradle.daemon=false\norg.gradle.parallel=false\norg.gradle.caching=true\norg.gradle.workers.max=1\nkotlin.compiler.execution.strategy=in-process\n" > "$GRADLE_USER_HOME/gradle.properties"
# JDK 17 (Temurin), or a JDK supplied by the CI runner.
JDK=${IOSGRAM_JDK_HOME:-$ENV/jdk17}
if [ ! -x "$JDK/bin/java" ]; then
  curl -fsSL -o "$ENV/jdk.tgz" "https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jdk/hotspot/normal/eclipse"
  mkdir -p "$JDK" && tar -xzf "$ENV/jdk.tgz" -C "$JDK" --strip-components=1 && rm "$ENV/jdk.tgz"
fi
export JAVA_HOME="$JDK" PATH="$JDK/bin:$PATH"
# Android SDK / cmdline-tools
SDK=${IOSGRAM_ANDROID_SDK_HOME:-$ENV/android-sdk}
if [ ! -x $SDK/cmdline-tools/latest/bin/sdkmanager ]; then
  curl -fsSL -o clt.zip https://dl.google.com/android/repository/commandlinetools-linux-15859902_latest.zip || \
  curl -fsSL -o clt.zip https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
  mkdir -p $SDK/cmdline-tools && unzip -q clt.zip -d $SDK/cmdline-tools && mv $SDK/cmdline-tools/cmdline-tools $SDK/cmdline-tools/latest && rm clt.zip
fi
yes | $SDK/cmdline-tools/latest/bin/sdkmanager --sdk_root=$SDK --licenses >/dev/null
$SDK/cmdline-tools/latest/bin/sdkmanager --sdk_root=$SDK "platforms;android-36" "build-tools;36.0.0" "platform-tools" ${WITH_NDK:+"cmake;3.22.1" "ndk;27.2.12479018"}
cat > "$ENV/env.sh" <<E2
export JAVA_HOME=$JDK
export ANDROID_HOME=$SDK ANDROID_SDK_ROOT=$SDK
export ANDROID_NDK_HOME=$SDK/ndk/27.2.12479018
export GRADLE_USER_HOME=\$HOME/.cache/gradle-home ANDROID_USER_HOME=\$HOME/.cache/android-user
export PATH=$JDK/bin:$SDK/platform-tools:$SDK/build-tools/36.0.0:$SDK/cmdline-tools/latest/bin:\$PATH
E2
echo "BUILD ENV READY"; du -sh "$ENV"
