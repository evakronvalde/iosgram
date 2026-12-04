#!/usr/bin/env python3
"""missing_vs_jadx.py — per class: ios*/Iosgram* identifiers and Cyrillic string literals present in 33e jadx but absent in our tree."""
import os, re, sys, collections
J = os.path.expanduser('~/.cache/jadx33e/sources'); O = os.path.expanduser('~/.cache/repos/android/TMessagesProj/src/main/java')
ID = re.compile(r'\b(?:ios|Ios|iosgram|Iosgram|IOS_|IOSGRAM)[A-Za-z0-9_]*')
CY = re.compile(r'"((?:[^"\\]|\\.)*[А-Яа-яЁё](?:[^"\\]|\\.)*)"')
res = []
FONT_HOOKS = {'textViewSetTextSize','paintSetTextSize','paintSetTypeface','onNewPaint','textViewSetTypeface','setTypeface','textPaintSetTypeface'}
IMPORT_ONLY_OK = {'iosgram','IosFonts','IosColorTokens','IosgramChatMenu','IosListIcons'}
for root, _, files in os.walk(os.path.join(J, 'org/telegram')):
    for f in files:
        if not f.endswith('.java'): continue
        top = f.split('$')[0] + ('' if f.split('$')[0].endswith('.java') else '.java')
        rel = os.path.relpath(os.path.join(root, top), J)
        op = os.path.join(O, rel)
        if not os.path.exists(op): continue
        js = open(os.path.join(root, f), encoding='utf-8', errors='replace').read()
        res.append((rel, js))
by = collections.defaultdict(str)
for rel, js in res: by[rel] += js
out = []
for rel, js in sorted(by.items()):
    os_ = open(os.path.join(O, rel), encoding='utf-8', errors='replace').read()
    ids = set(ID.findall(js)) - set(ID.findall(os_))
    ids = {i for i in ids if not re.match(r'(?:ios|Ios)$', i)}
    def noise(name):
        mem = set(re.findall(r'\b' + name + r'\.(\w+)', js))
        if not mem: return name in IMPORT_ONLY_OK
        return all(m.isupper() or re.match(r'[A-Z0-9_]+$', m) or m in FONT_HOOKS for m in mem)
    ids = {i for i in ids if not noise(i)}
    cys = {c for c in CY.findall(js) if c not in os_ and c.replace('\\n', '\n') not in os_}
    if ids or cys: out.append((len(ids) + len(cys), rel, sorted(ids), sorted(cys)))
out.sort(reverse=True)
tot = 0
for n, rel, ids, cys in out:
    tot += n
    print(f'{n:4d} {rel}\n      ids: {" ".join(ids)[:600]}\n      str: {" | ".join(cys)[:600]}')
print('TOTAL', tot, 'classes', len(out))
