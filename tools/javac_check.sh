#!/usr/bin/env bash
# Java-only compile check → /tmp/javac.log (EXIT line at the end)
if ! grep -q /swapfile /proc/swaps; then sudo fallocate -l 6G /swapfile && sudo chmod 600 /swapfile && sudo /sbin/mkswap /swapfile && sudo /sbin/swapon /swapfile; fi
cd ~/.cache/repos/android && source ~/.cache/buildenv/env.sh && echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew --no-daemon --console=plain -I $HOME/tg-ios2android/tools/gradle_maxerrs.init.gradle :TMessagesProj:compileDebugJavaWithJavac -Pandroid.injected.build.abi=arm64-v8a -PprebuiltNative=$HOME/.cache/prebuilt-native > /tmp/javac.log 2>&1
RC=$?
echo "EXIT $RC" >> /tmp/javac.log
exit $RC
