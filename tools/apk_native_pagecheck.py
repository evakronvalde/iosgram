#!/usr/bin/env python3
"""Require every packaged ELF shared library to support 16-KB Android pages.
  apk_native_pagecheck.py app.apk
"""
import glob
import os
import re
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

if len(sys.argv) != 2:
    raise SystemExit('usage: apk_native_pagecheck.py app.apk')

sdk = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or ''
ndk = os.environ.get('ANDROID_NDK_HOME')
if not ndk and sdk:
    versions = sorted(glob.glob(os.path.join(sdk, 'ndk', '*')))
    if versions:
        ndk = versions[-1]
if not ndk:
    raise SystemExit('Android NDK not found; set ANDROID_NDK_HOME or ANDROID_HOME')
readelf = os.path.join(ndk, 'toolchains', 'llvm', 'prebuilt', 'linux-x86_64', 'bin', 'llvm-readelf')
if not os.path.isfile(readelf):
    raise SystemExit(f'llvm-readelf not found: {readelf}')

page_size = 16 * 1024
apk = sys.argv[1]
with tempfile.TemporaryDirectory(prefix='apk_native_pagecheck_') as temp:
    with zipfile.ZipFile(apk) as archive:
        libraries = sorted(name for name in archive.namelist() if name.startswith('lib/') and name.endswith('.so'))
        if not libraries:
            raise SystemExit('APK has no packaged native libraries')
        failures = []
        for index, name in enumerate(libraries):
            path = Path(temp) / f'{index}-{Path(name).name}'
            path.write_bytes(archive.read(name))
            result = subprocess.run([readelf, '-lW', str(path)], capture_output=True, text=True, check=True)
            load_segments = []
            for line in result.stdout.splitlines():
                fields = line.split()
                if len(fields) < 8 or fields[0] != 'LOAD':
                    continue
                try:
                    offset = int(fields[1], 16)
                    address = int(fields[2], 16)
                    alignment = int(fields[-1], 16)
                except ValueError:
                    failures.append((name, 'unparseable PT_LOAD header'))
                    continue
                load_segments.append((offset, address, alignment))
            if not load_segments:
                failures.append((name, 'no PT_LOAD segments'))
                continue
            min_alignment = min(alignment for _, _, alignment in load_segments)
            print(f'{name}: minimum PT_LOAD alignment {min_alignment:#x}')
            for offset, address, alignment in load_segments:
                if alignment < page_size:
                    failures.append((name, f'PT_LOAD alignment {alignment:#x} is below 0x4000'))
                    break
                if offset % alignment != address % alignment:
                    failures.append((name, f'PT_LOAD offset/address incongruent for alignment {alignment:#x}'))
                    break
        print(f'native libraries: {len(libraries)}, alignment failures: {len(failures)}')
        for name, reason in failures:
            print(f'   FAIL {name}: {reason}')
        sys.exit(1 if failures else 0)
