#!/usr/bin/env bash
# WARNING: overwrites hand/auto fixes made after recleaning (jadx_autofix.py + manual). Needs FORCE=1.
[ "$FORCE" = 1 ] || { echo "refusing without FORCE=1"; exit 1; }
# Re-runs jadx_clean.py for every class in research/recovery/replaced_with_jadx.txt (+ ProfileV2/DeletedFilter/WalReadPool),
# skipping ones that were hand-merged (IosgramConfig/IosFonts/WsProxy/WrappedSheet/Http), then re-applies manual synthetic fixes.
J=~/.cache/jadx33e/sources; O=~/.cache/repos/android/TMessagesProj/src/main/java; T=~/tg-ios2android/tools
for rel in $(grep -v "IosgramConfig\|IosFonts\|IosgramWsProxy.java\|IosgramWrappedSheet\|IosgramHttp" ~/tg-ios2android/research/recovery/replaced_with_jadx.txt) org/telegram/ui/iosgram/IosgramProfileV2Activity.java org/telegram/ui/iosgram/IosgramProfileV2Views.java org/telegram/ui/iosgram/IosgramDeletedFilterActivity.java org/telegram/ui/iosgram/IosgramWalReadPool.java; do python3 $T/jadx_clean.py $J/$rel $O/$rel; done 2>&1 | grep -v "cannot inline" | grep .
python3 $T/jadx_manual_fixes.py
