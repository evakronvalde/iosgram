#!/usr/bin/env python3
"""String-literal diff jadx33e vs repo: literals present in the 33e APK class but absent from our source
(robust to jadx noise). usage: lit_diff.py REPO_ROOT JADX_ROOT [subdir]  -> per-file report"""
import os, re, sys
R, J = sys.argv[1], sys.argv[2]
sub = sys.argv[3] if len(sys.argv) > 3 else ''
lit = re.compile(r'"((?:[^"\\\n]|\\.)*)"')
def lits(p):
    try: s = open(p, encoding='utf-8', errors='replace').read()
    except FileNotFoundError: return None
    s = re.sub(r'//[^\n]*', '', s)  # crude; literals with // rare
    return set(m.group(1) for m in lit.finditer(s))
def norm(x):
    try: return x.encode('latin1', 'backslashreplace').decode('unicode_escape')
    except Exception: return x
for root, _, files in os.walk(os.path.join(J, sub)):
    for f in files:
        if not f.endswith('.java'): continue
        jp = os.path.join(root, f); rel = os.path.relpath(jp, J)
        rp = os.path.join(R, rel)
        jl = lits(jp); rl = lits(rp)
        if rl is None:
            # inner/renamed classes: skip if any repo file contains them
            print(f'NOFILE {rel} ({len(jl)} lits)'); continue
        rs = set(norm(x) for x in rl) | rl
        miss = sorted(x for x in jl if x not in rl and norm(x) not in rs and len(x) > 1)
        if miss: print(f'MISS {rel} {len(miss)}: ' + ' | '.join(m[:60] for m in miss[:25]))
