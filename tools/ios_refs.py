#!/usr/bin/env python3
"""ios_refs.py — per upstream file: Iosgram*/Ios* member refs present in 33e (jadx) but missing in ours."""
import os, re, sys, collections
J = os.path.expanduser('~/.cache/jadx33e/sources/org/telegram')
R = os.path.expanduser('~/.cache/repos/android/TMessagesProj/src/main/java/org/telegram')
pat = re.compile(r'\b(Ios[A-Z]\w*|Iosgram\w*)(?:\.(\w+))?')
NOISE = {'IosFonts.onNewPaint','IosFonts.textViewSetTextSize','IosFonts.textViewSetTypeface','IosFonts.paintSetTypeface','IosFonts.paintSetTextSize','IosFonts.typefaceDefault','IosFonts.typefaceDefaultBold','IosFonts.typefaceCreate','IosFonts.typefaceCreateStyle'}
def refs(path):
    try: s = open(path, encoding='utf-8', errors='ignore').read()
    except FileNotFoundError: return None
    s = re.sub(r'^import .*$', '', s, flags=re.M)
    c = collections.Counter()
    for m in pat.finditer(s):
        k = m.group(1) + ('.' + m.group(2) if m.group(2) else '')
        if k in NOISE: continue
        c[k] += 1
    return c
out = []
for root, _, fs in os.walk(J):
    rel = os.path.relpath(root, J)
    if rel.startswith('ui/iosgram') or rel.startswith('ui/ios'): continue
    for f in fs:
        if not f.endswith('.java') or '$' in f: continue
        a = refs(os.path.join(root, f))
        b = refs(os.path.join(R, rel, f))
        if b is None: b = collections.Counter()
        miss = sorted(k for k in a if k not in b and '.' in k)
        if miss: out.append((len(miss), os.path.join(rel, f), miss))
for n, p, m in sorted(out, key=lambda x: -x[0]):
    print(n, p, ' '.join(m))
