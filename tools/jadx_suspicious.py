#!/usr/bin/env python3
"""List methods that jadx flagged with 'Code duplicated' / 'Code restructure failed' (structurally suspicious:
duplicated tails, inverted conditions). usage: jadx_suspicious.py JADX_FILE..."""
import re, sys
sig = re.compile(r'^\s{4,12}(?:@\w+(?:\([^)]*\))? )*(?:(?:public|private|protected|static|final|synchronized|abstract|/\* synthetic \*/) )*[\w<>\[\]., $?]+ (\w+)\([^;]*\)\s*(?:throws [\w., ]+)?\{\s*$')
for p in sys.argv[1:]:
    lines = open(p, encoding='utf-8').read().split('\n'); pend = 0; res = {}
    for ln in lines:
        if 'JADX WARN: Code duplicated' in ln or 'Code restructure failed' in ln or 'Removed duplicated region' in ln:
            pend += 1; continue
        m = sig.match(ln)
        if m and pend and not ln.strip().startswith(('if', 'for', 'while', 'switch', 'catch', 'else', 'return', 'new ')):
            res[m.group(1)] = res.get(m.group(1), 0) + pend; pend = 0
    if res: print(p.split('/')[-1], res)
