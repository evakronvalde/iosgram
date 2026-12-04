#!/usr/bin/env python3
"""body_diff.py [subdir...] — rough per-class body divergence 33e(jadx) vs ours: multiset of called methods + string literals."""
import os, re, sys, collections
J = os.path.expanduser('~/.cache/jadx33e/sources'); O = os.path.expanduser('~/.cache/repos/android/TMessagesProj/src/main/java')
CALL = re.compile(r'\.([a-zA-Z_]\w*)\s*\('); STR = re.compile(r'"((?:[^"\\]|\\.){2,})"')
IGN = {'get','set','add','put','dp','dpf2','valueOf','getString','toString','equals','size','length','append','format','t','lerp','min','max','round','getColor','setColor','setAlpha','invalidate','post','run'}
subs = sys.argv[1:] or ['org/telegram/ui/iosgram', 'org/telegram/ui/ios']
def bag(s, own):
    s = re.sub(r'//[^\n]*|/\*.*?\*/', '', s, flags=re.S)
    c = collections.Counter(m for m in CALL.findall(s) if m not in IGN and not m.startswith(('lambda$','access$')))
    c.update('"' + x for x in STR.findall(s))
    return c
rows = []
for sub in subs:
    for root, _, files in os.walk(os.path.join(J, sub)):
        for f in files:
            if not f.endswith('.java') or '$' in f: continue
            rel = os.path.relpath(os.path.join(root, f), J); op = os.path.join(O, rel)
            if not os.path.exists(op): continue
            js = ''.join(open(os.path.join(root, g), encoding='utf-8', errors='replace').read() for g in os.listdir(root) if g == f or g.startswith(f[:-5] + '$'))
            a = bag(js, False); b = bag(open(op, encoding='utf-8', errors='replace').read(), True)
            extra = a - b
            # ignore font-hook rewrites
            for k in list(extra):
                if k in ('textViewSetTextSize','paintSetTextSize','paintSetTypeface','onNewPaint','textViewSetTypeface'): del extra[k]
            n = sum(extra.values())
            if n: rows.append((n, sum(a.values()), rel, extra.most_common(12)))
rows.sort(reverse=True)
for n, tot, rel, top in rows: print(f'{n:4d}/{tot:<5d} {rel}: {" ".join(f"{k}x{v}" for k, v in top)[:300]}')
