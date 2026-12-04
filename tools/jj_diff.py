#!/usr/bin/env python3
"""jj_diff.py A_ROOT B_ROOT [subdir] [--files-only] — jadx-vs-jadx per-method diff (A=33e APK, B=our build).
Both trees come from the same jadx, so decompiler noise mostly cancels. Lambda/anon numbering is normalized.
Prints per file: +A (method only in 33e), +B (only ours), ~ (changed: n diff lines)."""
import os, re, sys, difflib
A, B = sys.argv[1], sys.argv[2]
args = [a for a in sys.argv[3:] if not a.startswith('--')]
sub = args[0] if args else 'org/telegram'
SHOW = '--show' in sys.argv
def norm(s):
    s = re.sub(r'/\*.*?\*/', '', s, flags=re.S)
    s = re.sub(r'//[^\n]*', '', s)
    s = re.sub(r'^import [^\n]*\n', '', s, flags=re.M)
    s = re.sub(r'\$\$ExternalSyntheticLambda\d+', '$$L', s)
    s = re.sub(r'\$\$ExternalSyntheticOutline\d+', '$$O', s)
    s = re.sub(r'\$\$ExternalSyntheticApiModelOutline\d+', '$$A', s)
    s = re.sub(r'(lambda\$\w+?\$)\d+', r'\1N', s)
    s = re.sub(r'AnonymousClass\d+', 'AnonymousClassN', s)
    s = re.sub(r'\b(r|i|z|j|f|str|obj)\d+\b', r'\1#', s)
    s = re.sub(r'R\.(\w+)\.(\w+)', r'R.\1.\2', s)
    s = re.sub(r'0x[0-9a-f]{7,8}\b', 'HEX', s)  # resource ids
    return s
SIG = re.compile(r'^(\s+)(?:@\w+(?:\([^)]*\))?\s+)*(?:(?:public|private|protected|static|final|synchronized|abstract|native|default)\s+)*[\w<>\[\]., ?$]+\s+([\w$]+)\(([^)]*)\)\s*(?:throws [\w., $]+)?\s*\{\s*$')
CLS = re.compile(r'^(\s*)(?:[\w@]+\s+)*(?:class|interface|enum|record)\s+([\w$]+)')
def methods(text):
    L = text.split('\n'); out = {}; i = 0; stack = []
    while i < len(L):
        ln = L[i]
        cm = CLS.match(ln)
        if cm and ln.rstrip().endswith('{'):
            ind = len(cm.group(1))
            while stack and stack[-1][0] >= ind: stack.pop()
            stack.append((ind, cm.group(2))); i += 1; continue
        m = SIG.match(ln)
        if m and not ln.strip().startswith(('if ', 'for ', 'while ', 'switch ', 'catch ', 'else', 'return ', 'new ', 'synchronized (')):
            ind = len(m.group(1)); body = [ln]; depth = ln.count('{') - ln.count('}'); j = i + 1
            while j < len(L) and depth > 0:
                body.append(L[j]); depth += L[j].count('{') - L[j].count('}'); j += 1
            while stack and stack[-1][0] >= ind: stack.pop()
            cp = '.'.join(c for _, c in stack[1:])
            key = f'{ind}:{cp + "." if cp else ""}{m.group(2)}({",".join(p.strip().split(" ")[0] for p in m.group(3).split(",") if p.strip())})'
            k = key; n = 2
            while k in out: k = f'{key}#{n}'; n += 1
            out[k] = [x.strip() for x in body if x.strip()]
            i = j; continue
        i += 1
    return out
tot = 0
for root, _, fs in os.walk(os.path.join(A, sub)):
    for f in sorted(fs):
        if not f.endswith('.java'): continue
        pa = os.path.join(root, f); rel = os.path.relpath(pa, A); pb = os.path.join(B, rel)
        ta = norm(open(pa, encoding='utf-8', errors='replace').read())
        if not os.path.exists(pb): print(f'NOFILE-OURS {rel}'); continue
        tb = norm(open(pb, encoding='utf-8', errors='replace').read())
        if ta == tb: continue
        ma, mb = methods(ta), methods(tb)
        rep = []
        for k in ma:
            if k not in mb: rep.append(f'  +33e {k.split(":",1)[1]} ({len(ma[k])} l)')
            elif ma[k] != mb[k]:
                d = [x for x in difflib.unified_diff(mb[k], ma[k], lineterm='', n=0) if x[:1] in '+-' and not x.startswith(('+++', '---'))]
                if d:
                    rep.append(f'  ~ {k.split(":",1)[1]} ({len(d)} dl)')
                    if SHOW: rep += ['      ' + x[:200] for x in d[:40]]
        for k in mb:
            if k not in ma: rep.append(f'  +ours {k.split(":",1)[1]} ({len(mb[k])} l)')
        if rep:
            tot += 1; print(rel); print('\n'.join(rep))
print(f'# files with diffs: {tot}', file=sys.stderr)
for root, _, fs in os.walk(os.path.join(B, sub)):
    for f in fs:
        rel = os.path.relpath(os.path.join(root, f), B)
        if f.endswith('.java') and not os.path.exists(os.path.join(A, rel)): print(f'NOFILE-33e {rel}')
