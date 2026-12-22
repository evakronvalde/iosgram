#!/usr/bin/env python3
"""Добавляет диагностические изменения в уже наложенное дерево Android-проекта.

Режимы:
- обычный (по умолчанию): <profileable android:shell="true" />, IosgramDiagReceiver и правила R8.
- --profileable-only (или IOSGRAM_PROFILEABLE_ONLY=1): только <profileable android:shell="true" />
  для чистой релизной сборки под Perfetto (FPS/jank).
- --diag-pkg (или IOSGRAM_DIAG_PKG=1): отдельная параллельно устанавливаемая debuggable-сборка
  `org.telegram.messenger.iosui.diag` («iOSgram (debug)»), не затрагивающая основной iOSgram.
"""
import argparse
import os
import pathlib
import re


def inject_profileable_and_receiver(manifest: pathlib.Path, profileable_only: bool) -> None:
    s = manifest.read_text(encoding="utf-8")
    if "</application>" not in s:
        raise SystemExit(f"ERROR: </application> not found in {manifest}")
    add = ""
    if "<profileable" not in s:
        add += '        <profileable android:shell="true" />\n'
    if not profileable_only and "IosgramDiagReceiver" not in s:
        add += (
            '        <receiver android:name="org.telegram.ui.iosgram.IosgramDiagReceiver"\n'
            '            android:exported="true"\n'
            '            android:permission="android.permission.DUMP">\n'
            '            <intent-filter><action android:name="org.iosgram.DIAG" /></intent-filter>\n'
            '        </receiver>\n'
        )
    if add:
        i = s.rindex("</application>")
        manifest.write_text(s[:i] + add + s[i:], encoding="utf-8")


def inject_proguard_keeps(proguard: pathlib.Path) -> None:
    t = proguard.read_text(encoding="utf-8")
    if "# IosgramDiag" in t:
        return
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


def patch_diag_package(repo: pathlib.Path) -> None:
    gradle = repo / "TMessagesProj_App/build.gradle"
    if not gradle.exists():
        raise SystemExit(f"ERROR: {gradle} not found")
    src = gradle.read_text(encoding="utf-8")

    if 'applicationIdSuffix ".iosui.diag"' not in src:
        # Меняем только внутри блока buildTypes -> debug { ... } (первое вхождение до standalone/release).
        m = re.search(r"(buildTypes\s*\{\s*debug\s*\{)(.*?)(^\s*\}\s*\n\s*(?:standalone|release)\s*\{)", src, re.DOTALL | re.MULTILINE)
        if not m:
            raise SystemExit(f"ERROR: buildTypes.debug block not found in {gradle}")
        head, body, tail = m.group(1), m.group(2), m.group(3)
        body, n_id = re.subn(r'applicationIdSuffix\s+"\.iosui"', 'applicationIdSuffix ".iosui.diag"', body, count=1)
        body, n_dbg = re.subn(r"\bdebuggable\s+false\b", "debuggable true", body, count=1)
        body, n_jni = re.subn(r"\bjniDebuggable\s+false\b", "jniDebuggable true", body, count=1)
        if n_id != 1:
            raise SystemExit(f"ERROR: applicationIdSuffix \".iosui\" not found in debug block of {gradle}")
        if n_dbg != 1:
            raise SystemExit(f"ERROR: debuggable false not found in debug block of {gradle}")
        if n_jni == 0:
            body = re.sub(r"(\bdebuggable\s+true\b)", r"\1\n            jniDebuggable true", body, count=1)
        src = src[: m.start()] + head + body + tail + src[m.end() :]

    if "// IosgramDiag: skip GoogleServices" not in src:
        src = src.rstrip() + (
            "\n\n// IosgramDiag: skip GoogleServices for .iosui.diag (secret google-services.json targets .iosui)\n"
            "tasks.matching { it.name.toLowerCase().contains('debug') && it.name.contains('GoogleServices') }\n"
            "    .configureEach { enabled = false }\n"
        )
    gradle.write_text(src, encoding="utf-8")

    # Переименовываем ярлык приложения, чтобы не путать с основным iOSgram.
    for res_rel in ("TMessagesProj/src/main/res", "TMessagesProj_App/src/main/res"):
        res_dir = repo / res_rel
        if not res_dir.exists():
            continue
        for xml in sorted(res_dir.glob("values*/strings.xml")):
            text = xml.read_text(encoding="utf-8")
            updated = re.sub(
                r'(<string\s+name="(?:AppName|AppNameBeta)">)iOSgram(</string>)',
                r"\1iOSgram (debug)\2",
                text,
            )
            if updated != text:
                xml.write_text(updated, encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(description="Inject IosgramDiag / profileable / .iosui.diag settings")
    parser.add_argument("repo", help="Path to Android repo directory")
    parser.add_argument(
        "--diag-pkg",
        action="store_true",
        default=os.environ.get("IOSGRAM_DIAG_PKG") == "1",
        help="Switch debug buildType to parallel debuggable package .iosui.diag",
    )
    parser.add_argument(
        "--profileable-only",
        action="store_true",
        default=os.environ.get("IOSGRAM_PROFILEABLE_ONLY") == "1",
        help="Only add <profileable android:shell=\"true\" /> without receiver or R8 keeps",
    )
    args = parser.parse_args()
    repo = pathlib.Path(args.repo)

    if args.diag_pkg and args.profileable_only:
        raise SystemExit("ERROR: --diag-pkg and --profileable-only cannot be used together")

    manifest = repo / "TMessagesProj/src/main/AndroidManifest.xml"
    inject_profileable_and_receiver(manifest, profileable_only=args.profileable_only)

    if not args.profileable_only:
        inject_proguard_keeps(repo / "TMessagesProj/proguard-rules.pro")

    if args.diag_pkg:
        patch_diag_package(repo)
        print("diag: injected (debuggable .iosui.diag)")
    elif args.profileable_only:
        print("diag: injected (profileable only)")
    else:
        print("diag: injected (release + receiver)")


if __name__ == "__main__":
    main()
