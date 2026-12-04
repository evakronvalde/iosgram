#!/usr/bin/env python3
"""swap_methods.py TARGET DONOR name1 [name2...] — replace method(s) `name` in TARGET with DONOR's version
(all overloads) and drop TARGET's jadx helper methods lambda_<name>_N."""
import re, sys
def spans(s, name, pref=r'(?:lambda_)?', raw=False):
    res = []
    for m in re.finditer(r'\n[ \t]*(?:@\w+[^\n]*\n[ \t]*)*(?:(?:public|private|protected|static|final|synchronized)\s+)*[\w<>\[\],.? ]+?\s+' + pref + (name if raw else re.escape(name)) + r'\s*\([^;{]*\)\s*(?:throws [\w., ]+)?\{', s):
        st = s.index('{', m.end() - 1); d = 0; k = st; instr = None
        while k < len(s):
            c = s[k]
            if instr:
                if c == '\\': k += 2; continue
                if c == instr: instr = None
            elif c in '"\'': instr = c
            elif c == '{': d += 1
            elif c == '}':
                d -= 1
                if d == 0: break
            k += 1
        res.append((m.start(), k + 1))
    return res
t = open(sys.argv[1]).read(); d = open(sys.argv[2]).read()
for name in sys.argv[3:]:
    ds = spans(d, name, '')
    assert ds, 'donor lacks ' + name
    donor = ''.join(d[a:b] for a, b in ds)
    ts = spans(t, name, '') + [x for x in spans(t, re.escape(name) + r'_\d+', 'lambda_', True)]
    ts = sorted(set(ts))
    assert ts, 'target lacks ' + name
    first = ts[0][0]
    for a, b in reversed(ts):
        t = t[:a] + t[b:]
    t = t[:first] + donor + t[first:]
    print(f'{name}: replaced {len(ts)} span(s) with {len(ds)} donor span(s)')
open(sys.argv[1], 'w').write(t)
