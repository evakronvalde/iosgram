#!/usr/bin/env python3
"""Check that enabled manifest components and reflected Telegram classes exist in APK DEX.
Disabled manifest components are intentionally excluded from the runtime-class gate.
  apk_classcheck.py app.apk
"""
import glob
import os
import re
import subprocess
import sys
import tempfile
import zipfile

SDK = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or os.path.expanduser('~/.cache/buildenv/android-sdk')
BUILD_TOOLS = os.environ.get('ANDROID_BUILD_TOOLS')
if not BUILD_TOOLS:
    versions = sorted(glob.glob(os.path.join(SDK, 'build-tools', '*')))
    if not versions:
        raise SystemExit('Android build-tools not found; set ANDROID_HOME or ANDROID_BUILD_TOOLS')
    BUILD_TOOLS = versions[-1]
BT = BUILD_TOOLS
apk = sys.argv[1]
pkg_prefixes = ('org.telegram.', 'com.google.firebase.', 'androidx.', 'com.google.android.gms.', 'com.google.mlkit.')
component_types = {'activity', 'activity-alias', 'service', 'receiver', 'provider', 'application', 'meta-data', 'instrumentation'}


def resolve_name(value, package):
    if value.startswith('.') and package:
        return package + value
    if '.' not in value and package:
        return package + '.' + value
    return value


def read_components(manifest):
    components = []
    current = None
    in_application = False
    application_indent = -1
    for line in manifest.splitlines():
        element = re.match(r'\s*E: (\S+)', line)
        if element:
            indent = len(line) - len(line.lstrip())
            kind = element.group(1)
            if kind == 'application':
                in_application = True
                application_indent = indent
            elif in_application and indent <= application_indent:
                in_application = False
            if current is not None and indent <= current['indent']:
                current = None
            if kind in component_types and (in_application or kind == 'instrumentation'):
                current = {'type': kind, 'indent': indent, 'name': None, 'target': None, 'enabled': None}
                components.append(current)
            continue
        if current is None:
            continue
        indent = len(line) - len(line.lstrip())
        if indent != current['indent'] + 2:
            continue
        name = re.search(r'android:name\(0x01010003\)="([^"]+)"', line)
        if name:
            current['name'] = name.group(1)
        target = re.search(r'android:targetActivity\(0x01010202\)="([^"]+)"', line)
        if target:
            current['target'] = target.group(1)
        enabled = re.search(r'android:enabled\(0x0101000e\)=(true|false)', line)
        if enabled:
            current['enabled'] = enabled.group(1) == 'true'
    return components


defined = set()
strings = set()
with tempfile.TemporaryDirectory(prefix='apk_classcheck_') as tmp:
    with zipfile.ZipFile(apk) as z:
        dexes = [n for n in z.namelist() if re.match(r'^classes\d*\.dex$', n)]
        for name in dexes:
            z.extract(name, tmp)
            dex_path = os.path.join(tmp, name)
            out = subprocess.run([os.path.join(BT, 'dexdump'), dex_path], capture_output=True, text=True, errors='replace', check=True).stdout
            for match in re.finditer(r"Class descriptor  : 'L([^;]+);'", out):
                defined.add(match.group(1).replace('/', '.'))
            raw = open(dex_path, 'rb').read()
            for match in re.finditer(rb'(org\.telegram\.[A-Za-z0-9_.$]+)', raw):
                strings.add(match.group(1).decode())

manifest = subprocess.run([os.path.join(BT, 'aapt2'), 'dump', 'xmltree', '--file', 'AndroidManifest.xml', apk], capture_output=True, text=True, check=True).stdout
package_match = re.search(r'package="([^"]+)"', manifest)
package = package_match.group(1) if package_match else None
components = read_components(manifest)
application_enabled = all(c['enabled'] is not False for c in components if c['type'] == 'application')
need = set()
for component in components:
    kind = component['type']
    if not application_enabled or component['enabled'] is False:
        continue
    value = component['target'] if kind == 'activity-alias' else component['name']
    if not value:
        continue
    if value.startswith('com.google.firebase.components:'):
        value = value.split(':', 1)[1]
    value = resolve_name(value, package)
    if kind == 'meta-data':
        leaf = value.rsplit('.', 1)[-1]
        if not re.search(r'(Registrar|Initializer|Component)$', leaf) and not value.startswith('com.google.firebase.components:'):
            continue
        if not value.startswith(pkg_prefixes):
            continue
    need.add(value)

missing = sorted(name for name in need if name not in defined)
print('enabled manifest classes: %d, missing in dex: %d' % (len(need), len(missing)))
for name in missing[:60]:
    print('   MISSING', name)
candidates = {value.rstrip('.') for value in strings if re.search(r'\.[A-Z][A-Za-z0-9_$]*$', value.rstrip('.'))}
missing_strings = sorted(name for name in candidates if name not in defined and not name.startswith('org.telegram.messenger.iosui'))
print('org.telegram class-name strings: %d, not in dex: %d' % (len(candidates), len(missing_strings)))
for name in missing_strings[:80]:
    print('   string-only', name)
sys.exit(1 if missing else 0)
