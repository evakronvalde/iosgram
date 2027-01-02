#!/usr/bin/env python3
"""33h-fix2: все ID ресурсов (const 0x7fXXXXXX), зашитые в dex, должны существовать в resources.arsc
(иначе Resources$NotFoundException, как в первой сборке 33h).  apk_rescheck.py app.apk"""
import glob, os, re, subprocess, sys, tempfile, zipfile
SDK = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or os.path.expanduser('~/.cache/buildenv/android-sdk')
BUILD_TOOLS = os.environ.get('ANDROID_BUILD_TOOLS')
if not BUILD_TOOLS:
    versions = sorted(glob.glob(os.path.join(SDK, 'build-tools', '*')))
    if not versions:
        raise SystemExit('Android build-tools not found; set ANDROID_HOME or ANDROID_BUILD_TOOLS')
    BUILD_TOOLS = versions[-1]
BT = BUILD_TOOLS
apk = sys.argv[1]
res = subprocess.run([os.path.join(BT, 'aapt2'), 'dump', 'resources', apk], capture_output=True, text=True, check=True).stdout
ids = {int(m.group(1), 16): m.group(2) for m in re.finditer(r'resource 0x([0-9a-f]{8}) (\S+)', res)}
types = {}
for i in ids:
    types.setdefault(i >> 16, 0)
tmp = tempfile.mkdtemp()
used = {}
with zipfile.ZipFile(apk) as z:
    for n in sorted(z.namelist()):
        if not re.match(r'^classes\d*\.dex$', n):
            continue
        z.extract(n, tmp)
        p = subprocess.Popen([os.path.join(BT, 'dexdump'), '-d', os.path.join(tmp, n)], stdout=subprocess.PIPE, text=True, errors='replace')
        meth = ''
        for line in p.stdout:
            if '|[' in line:
                meth = line.split('] ', 1)[-1].strip()
                continue
            m = re.search(r'\|[0-9a-f]{4}: const(?:/high16)? v\d+, #(?:int|float) [^/]*// #(7f[0-9a-f]{6})\b', line)
            if m:
                v = int(m.group(1), 16)
                if (v >> 16) in types:  # only known package/type ranges (skip colour/float literals)
                    used.setdefault(v, set()).add(meth)
        p.wait(); os.remove(os.path.join(tmp, n))
known_non_resource = {
    0x7f073efa: ('com.google.android.recaptcha.internal.zzvm.<init>:',),  # reCAPTCHA mixing constant, not an Android resource
    0x7f077ad9: ('org.telegram.tlgen.TLGen_contacts_ResolvedPeer.',),  # MTProto constructor ID (contacts.resolvedPeer; 13.5 generated class)
}
missing = {}
ignored = {}
for value, methods in used.items():
    if value in ids:
        continue
    allowed_methods = known_non_resource.get(value, ())
    if allowed_methods and all(any(method.startswith(prefix) for prefix in allowed_methods) for method in methods):
        ignored[value] = methods
    else:
        missing[value] = sorted(methods)[0]
print('resource-id constants in dex: %d, missing in arsc: %d, known non-resource constants ignored: %d' % (len(used), len(missing), len(ignored)))
for value, method in list(missing.items())[:30]:
    print('   0x%08x  used in %s' % (value, method))
sys.exit(1 if missing else 0)
