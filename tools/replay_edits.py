#!/usr/bin/env python3
"""Проигрывает edit-события из chat_events (JSONL) по дереву репозитория.
replay_edits.py EVENTS.jsonl --mids PREFIX[,PREFIX] [--apply] [--report out.txt]
Без --apply только проверяет (в памяти, последовательно), с --apply пишет файлы.
Путь .cache/repos/android/X -> ~/.cache/repos/android/X ; tg-ios2android/X -> ~/tg-ios2android/X"""
import json, os, sys, argparse
ap = argparse.ArgumentParser(); ap.add_argument('events'); ap.add_argument('--mids', required=True)
ap.add_argument('--apply', action='store_true'); ap.add_argument('--report'); ap.add_argument('--skip', default='')
a = ap.parse_args()
H = os.path.expanduser('~')
mids = a.mids.split(','); skip = set(int(x) for x in a.skip.split(',') if x)
def real(p):
    if p.startswith('/'): return p
    return os.path.join(H, p)
cache = {}
ok = fail = 0; lines = []
idx = 0
for l in open(a.events, encoding='utf-8'):
    e = json.loads(l)
    if not any(e['mid'].startswith(m) for m in mids): continue
    if e['type'] not in ('edit', 'write'): continue
    if e['path'].startswith('tg-ios2android/') and not e['path'].startswith('tg-ios2android/tools/'): continue  # reports/docs
    idx += 1
    p = real(e['path'])
    if e['type'] == 'write':
        if e.get('content') is not None:
            cache[p] = e['content']; ok += 1; lines.append(f'#{idx} WRITE {e["path"]}')
        else:
            lines.append(f'#{idx} WRITE-NOCONTENT {e["path"]}')
        continue
    if p not in cache:
        cache[p] = open(p, encoding='utf-8').read() if os.path.exists(p) else None
    s = cache[p]
    if e.get('seq'):
        old = '\n'.join(b for m, b in e['seq'] if m in '- '); new = '\n'.join(b for m, b in e['seq'] if m in '+ ')
    else:
        old = '\n'.join(e['old']); new = '\n'.join(e['new'])
    if idx in skip:
        lines.append(f'#{idx} SKIP {e["path"]}'); continue
    if s is None:
        fail += 1; lines.append(f'#{idx} NOFILE {e["path"]}'); continue
    if e.get('plus') is not None and (len(e['new']) != e['plus'] or len(e['old']) != e['minus']):
        lines.append(f'#{idx} TRUNCATED(+{e["plus"]}/{len(e["new"])} -{e["minus"]}/{len(e["old"])}) {e["path"]}'); continue
    if not old and not new:
        lines.append(f'#{idx} EMPTY {e["path"]}'); continue
    n = s.count(old) if old else 0
    if n == 1:
        cache[p] = s.replace(old, new, 1); ok += 1; lines.append(f'#{idx} OK {e["path"]}')
    else:
        # already applied?
        if new and s.count(new) == 1 and n == 0:
            lines.append(f'#{idx} ALREADY {e["path"]}'); ok += 1; continue
        fail += 1; lines.append(f'#{idx} FAIL(count={n}) {e["path"]} :: {old[:160]!r}')
if a.apply:
    for p, s in cache.items():
        if s is not None: open(p, 'w', encoding='utf-8').write(s)
rep = '\n'.join(lines)
if a.report: open(a.report, 'w').write(rep + '\n')
print(rep[-6000:] if not a.report else '')
print(f'ok={ok} fail={fail}')
