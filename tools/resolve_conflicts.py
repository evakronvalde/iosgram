#!/usr/bin/env python3
"""resolve_conflicts.py FILE SPEC...  — по порядку хунков <<<<<<< ... >>>>>>>:
SPEC: o (ours) | t (theirs) | ot | to | f:/path/to/text (кастомный текст из файла) | s:ПОДСТРОКА=>ЗАМЕНА применяется к ours (можно несколько через ;;)"""
import sys, re
path = sys.argv[1]; specs = sys.argv[2:]
s = open(path, encoding='utf-8').read()
pat = re.compile(r'^<<<<<<< [^\n]*\n(.*?)^=======\n(.*?)^>>>>>>> [^\n]*\n', re.S | re.M)
hunks = list(pat.finditer(s))
assert len(hunks) == len(specs), f'{path}: {len(hunks)} hunks, {len(specs)} specs'
out = []; pos = 0
for m, sp in zip(hunks, specs):
    o, t = m.group(1), m.group(2)
    out.append(s[pos:m.start()])
    if sp == 'o': r = o
    elif sp == 't': r = t
    elif sp == 'ot': r = o + t
    elif sp == 'to': r = t + o
    elif sp.startswith('f:'): r = open(sp[2:], encoding='utf-8').read()
    elif sp.startswith('s:'):
        r = o
        for rule in sp[2:].split(';;'):
            a, b = rule.split('=>', 1)
            assert a in r, f'{path}: substring not found: {a}'
            r = r.replace(a, b)
    else: raise SystemExit('bad spec ' + sp)
    out.append(r); pos = m.end()
out.append(s[pos:])
open(path, 'w', encoding='utf-8').write(''.join(out))
print('resolved', len(hunks), path)
