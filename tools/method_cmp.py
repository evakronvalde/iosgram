#!/usr/bin/env python3
"""method_cmp.py OURS JADX — per-method comparison (string literals + called names) to spot methods changed in 33e."""
import re, sys, collections
def methods(s):
    s2 = re.sub(r'//[^\n]*', '', s)
    out = {}
    for m in re.finditer(r'\n    (?:(?:public|private|protected|static|final|synchronized|native)\s+)*[\w<>\[\],.? ]+?\s+(\w+)\s*\([^)]*\)\s*(?:throws [\w., ]+)?\{', s2):
        st = s2.index('{', m.end() - 1); d = 0; k = st
        while k < len(s2):
            if s2[k] == '{': d += 1
            elif s2[k] == '}':
                d -= 1
                if d == 0: break
            k += 1
        name = m.group(1)
        if name.startswith('lambda'): continue
        out.setdefault(name, '')
        out[name] += s2[st:k]
    return out
def feat(b):
    c = collections.Counter(re.findall(r'"((?:[^"\\]|\\.)*)"', b))
    c.update('.' + x for x in re.findall(r'\.(\w+)\(', b) if x not in ('append', 'add', 'equals', 'hashCode', 'close', 'addSuppressed', 'toString', 'valueOf', 'size', 'get', 'put'))
    return c
a = methods(open(sys.argv[1]).read()); b = methods(open(sys.argv[2]).read())
for n in sorted(set(a) | set(b)):
    if n not in a: print(f'NEW-IN-33e {n} ({len(b[n])} ch)'); continue
    if n not in b: print(f'GONE-IN-33e {n}'); continue
    fa, fb = feat(a[n]), feat(b[n])
    plus = fb - fa; minus = fa - fb
    if plus or minus:
        print(f'CHANGED {n}: +{dict(list(plus.items())[:6])} -{dict(list(minus.items())[:6])}'[:400])
