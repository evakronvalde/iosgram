#!/usr/bin/env python3
"""jj_file.py A B [subdir] — file-level significant-token delta (robust to lambda inlining moving code between methods)."""
import os, re, sys
from collections import Counter
here = os.path.dirname(os.path.abspath(__file__))
src = open(os.path.join(here, 'jj_sig.py')).read()
A, B = sys.argv[1], sys.argv[2]; sub = sys.argv[3] if len(sys.argv) > 3 else 'org/telegram'
d = open(os.path.join(here, 'jj_diff.py')).read()
ns = {'re': re, 'sys': sys, 'os': os}; exec(d[d.index('def norm'):d.index('SIG =')], ns)
ns2 = {'re': re, 'Counter': Counter}
exec(src[src.index('NOISE ='):src.rindex('tot = 0')], ns2)
norm, sig = ns['norm'], ns2['sig']
res = []
for root, _, fs in os.walk(os.path.join(A, sub)):
    for f in fs:
        if not f.endswith('.java'): continue
        pa = os.path.join(root, f); rel = os.path.relpath(pa, A); pb = os.path.join(B, rel)
        if not os.path.exists(pb): res.append((999, rel, 'NOFILE-OURS', '')); continue
        ta = norm(open(pa, encoding='utf-8', errors='replace').read()); tb = norm(open(pb, encoding='utf-8', errors='replace').read())
        if ta == tb: continue
        sa, sb = sig(ta.split('\n')), sig(tb.split('\n'))
        p, m = sa - sb, sb - sa
        n = sum(p.values()) + sum(m.values())
        if n: res.append((n, rel, dict(p.most_common(30)), dict(m.most_common(30))))
res.sort(key=lambda t: -t[0])
for n, rel, p, m in res: print(f'{n:5d} {rel}\n      +33e {p}\n      -ours {m}')
