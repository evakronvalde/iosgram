#!/usr/bin/env python3
"""3-way перенос дерева overlay (OURS на базе OLD_SHA) на новый апстрим (репо на NEW_SHA).
Использование: port_overlay_3way.py OURS_WORKTREE REPO OLD_SHA NEW_SHA
Для каждого изменённого файла апстрима: git merge-file (ours=OURS, base=OLD, theirs=NEW) -> REPO.
Новые (untracked) файлы копируются. Отчёт: /tmp/port_report.txt (CONFLICT/DELETED_UPSTREAM/ADDED_BOTH)."""
import os, subprocess, sys, shutil
ours, repo, old, new = sys.argv[1:5]
def git(cwd, *a, check=True):
    return subprocess.run(['git', *a], cwd=cwd, capture_output=True, check=check)
mod = git(ours, 'diff', '--name-only', old).stdout.decode().split('\n')
mod = [m for m in mod if m]
untr = git(ours, 'ls-files', '--others', '--exclude-standard').stdout.decode().split('\n')
untr = [u for u in untr if u and '/.kotlin/' not in u]
rep = []
tmp = '/tmp/port3'; os.makedirs(tmp, exist_ok=True)
def show(sha, path):
    r = git(repo, 'show', f'{sha}:{path}', check=False)
    return r.stdout if r.returncode == 0 else None
stats = {'clean_take_ours': 0, 'merged': 0, 'conflict': 0, 'deleted_upstream': 0, 'deleted_ours': 0, 'new': 0, 'added_both': 0}
for p in mod:
    op = os.path.join(ours, p)
    base = show(old, p); theirs = show(new, p)
    dst = os.path.join(repo, p)
    if not os.path.exists(op):  # мы удалили файл
        if theirs is not None and os.path.exists(dst):
            os.remove(dst)
        stats['deleted_ours'] += 1; rep.append(f'DELETED_OURS {p}' + ('' if base == theirs else ' (upstream changed it)'))
        continue
    mine = open(op, 'rb').read()
    if theirs is None:
        stats['deleted_upstream'] += 1; rep.append(f'DELETED_UPSTREAM {p}')
        os.makedirs(os.path.dirname(dst), exist_ok=True); open(dst, 'wb').write(mine); continue
    if base == theirs or base is None:
        os.makedirs(os.path.dirname(dst), exist_ok=True); open(dst, 'wb').write(mine); stats['clean_take_ours'] += 1; continue
    fo, fb, ft = (os.path.join(tmp, x) for x in ('o', 'b', 't'))
    open(fo, 'wb').write(mine); open(fb, 'wb').write(base); open(ft, 'wb').write(theirs)
    r = subprocess.run(['git', 'merge-file', '-L', 'ours-32d', '-L', 'base-old', '-L', 'theirs-new', fo, fb, ft], capture_output=True)
    shutil.copy(fo, dst)
    if r.returncode == 0:
        stats['merged'] += 1
    else:
        stats['conflict'] += 1; rep.append(f'CONFLICT {r.returncode} {p}')
for p in untr:
    src = os.path.join(ours, p); dst = os.path.join(repo, p)
    if show(new, p) is not None:
        stats['added_both'] += 1; rep.append(f'ADDED_BOTH {p}')
    os.makedirs(os.path.dirname(dst), exist_ok=True); shutil.copy2(src, dst); stats['new'] += 1
open('/tmp/port_report.txt', 'w').write('\n'.join(rep) + '\n')
print(stats)
