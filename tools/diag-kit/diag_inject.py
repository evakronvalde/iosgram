#!/usr/bin/env python3
"""Добавляет приёмник диагностики, <profileable> и правила R8 в уже наложенный оверлей."""
import pathlib
import sys


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: diag_inject.py <android-repo-dir>")
    repo = pathlib.Path(sys.argv[1])

    manifest = repo / "TMessagesProj/src/main/AndroidManifest.xml"
    s = manifest.read_text(encoding="utf-8")
    if "IosgramDiagReceiver" not in s:
        if "</application>" not in s:
            raise SystemExit(f"ERROR: </application> not found in {manifest}")
        add = '        <profileable android:shell="true" />\n' if "<profileable" not in s else ""
        add += (
            '        <receiver android:name="org.telegram.ui.iosgram.IosgramDiagReceiver"\n'
            '            android:exported="true"\n'
            '            android:permission="android.permission.DUMP">\n'
            '            <intent-filter><action android:name="org.iosgram.DIAG" /></intent-filter>\n'
            '        </receiver>\n'
        )
        i = s.rindex("</application>")
        manifest.write_text(s[:i] + add + s[i:], encoding="utf-8")

    proguard = repo / "TMessagesProj/proguard-rules.pro"
    t = proguard.read_text(encoding="utf-8")
    if "# IosgramDiag" not in t:
        keep_classes = (
            "org.telegram.ui.iosgram.IosgramDiag",
            "org.telegram.ui.iosgram.IosgramDiagReceiver",
            "org.telegram.ui.iosgram.IosgramWsProxy",
            "org.telegram.ui.iosgram.IosgramWsProxyLog",
            "org.telegram.ui.iosgram.IosgramWsProxyWatchdog",
            "org.telegram.ui.iosgram.IosgramDpiBypass",
            "org.telegram.ui.iosgram.IosgramDpiBypass$BypassSSLSocketFactory",
        )
        rules = "".join(f"-keep class {cls} {{ *; }}\n" for cls in keep_classes)
        proguard.write_text(t + "\n# IosgramDiag\n" + rules, encoding="utf-8")

    print("diag: injected")


if __name__ == "__main__":
    main()
