#!/usr/bin/env python3
"""jj_sig.py A B [subdir] [--show] — like jj_diff, but per changed method compares the multiset of significant tokens
(calls .name(, string literals, numbers, Capitalized refs), dropping D8/jadx noise. Prints only real deltas."""
import os, re, sys
from collections import Counter
sys.argv, extra = [a for a in sys.argv if not a.startswith('--')], [a for a in sys.argv if a.startswith('--')]
A, B = sys.argv[1], sys.argv[2]; sub = sys.argv[3] if len(sys.argv) > 3 else 'org/telegram'
SHOW = '--show' in extra
src = open(os.path.join(os.path.dirname(__file__), 'jj_diff.py')).read()
ns = {'re': re, 'sys': sys, 'os': os}; exec(src[src.index('def norm'):src.index('tot = 0')], ns)
norm, methods = ns['norm'], ns['methods']
NOISE = re.compile(r'^(m|CC|C\$|ExternalSynthetic\w*|f\$\d+|this|access\$\w+|lambda\$\w+|\$default\$\w+|getClass|requireNonNull|valueOf|intValue|longValue|floatValue|booleanValue|doubleValue|append|toString|StringBuilder|Integer|Long|Float|Boolean|Double|Object|String|Math|max|min|N|AnonymousClassN|\d|0|1|-1|true|false|null|run|onClick)$')
tokre = re.compile(r'"(?:[^"\\]|\\.)*"|\.([A-Za-z_]\w*)\s*\(|\b([A-Z]\w+)\b|(?<![\w.])(-?\d+(?:\.\d+)?f?)\b')
def sig(lines):
    c = Counter()
    for ln in lines:
        for m in tokre.finditer(ln):
            t = m.group(0) if m.group(0).startswith('"') else (m.group(1) or m.group(2) or m.group(3))
            if t is None or NOISE.match(t): continue
            if m.group(2) and not t.startswith('Ios'): continue
            if t in ('runOnUIThread', 'getInstance', 'postRunnable', 'post', 'lambda', 'accept', 'invoke', 'apply', 'call', 'onResult', 'run', 'get', 'set', 'm', 'r', 'onAnimationEnd', 'onAnimationUpdate', 'onAnimationStart', 'onAnimationCancel', 'onDismiss', 'onClick', 'onLongClick', 'onTouch', 'compare', 'test'): continue
            if t.startswith('"'): t = 'S:' + t
            c[t] += 1
    return c
tot = 0
_walk = [(os.path.dirname(os.path.join(A, sub)), [], [os.path.basename(sub)])] if sub.endswith('.java') else os.walk(os.path.join(A, sub))
for root, _, fs in _walk:
    for f in sorted(fs):
        if not f.endswith('.java'): continue
        pa = os.path.join(root, f); rel = os.path.relpath(pa, A); pb = os.path.join(B, rel)
        if not os.path.exists(pb): continue
        ta = norm(open(pa, encoding='utf-8', errors='replace').read()); tb = norm(open(pb, encoding='utf-8', errors='replace').read())
        if ta == tb: continue
        ma, mb = methods(ta), methods(tb); rep = []
        for k in ma:
            if k not in mb:
                if not re.search(r':(lambda\$|access\$|\$r8|m\d)', k): rep.append(f'  +33e {k.split(":",1)[1]} ({len(ma[k])} l)')
                continue
            if ma[k] == mb[k]: continue
            sa, sb = sig(ma[k]), sig(mb[k])
            plus, minus = sa - sb, sb - sa
            if plus or minus:
                rep.append(f'  ~ {k.split(":",1)[1]}  +{dict(plus)}  -{dict(minus)}'[:600 if not SHOW else 4000])
        for k in mb:
            if k not in ma and not re.search(r':(lambda\$|access\$|\$r8|m\d)', k): rep.append(f'  +ours {k.split(":",1)[1]} ({len(mb[k])} l)')
        if rep: tot += 1; print(rel); print('\n'.join(rep))
print(f'# files: {tot}', file=sys.stderr)
