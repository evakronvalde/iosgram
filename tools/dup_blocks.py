#!/usr/bin/env python3
"""Flag repeated blocks (>=N identical normalized lines) inside one file — jadx 'duplicated tail' symptom."""
import re, sys, glob
N = 6
def norm(l):
    l = l.strip()
    l = re.sub(r'\b([a-z][A-Za-z]*?)\d+\b', r'\1#', l)
    return l
for p in sys.argv[1:]:
    L = open(p, encoding='utf-8').read().split('\n')
    n = [norm(x) for x in L]
    seen = {}
    hits = []
    for i in range(len(n) - N):
        win = tuple(n[i:i+N])
        if sum(1 for x in win if len(x) > 12) < N - 1 or any(x in ('}', '') for x in win[:2]): continue
        if win in seen and i - seen[win] >= N and i - seen[win] < 400:
            hits.append((seen[win] + 1, i + 1))
        else:
            seen.setdefault(win, i)
    # merge consecutive
    out = []
    for a, b in hits:
        if out and b - out[-1][1] <= 1 and a - out[-1][0] <= 1: out[-1] = (out[-1][0], b, out[-1][2] + 1)
        elif out and b - out[-1][1] < N and a - out[-1][0] < N: out[-1] = (out[-1][0], b, out[-1][2] + 1)
        else: out.append((a, b, 1))
    for a, b, k in out:
        print(f'{p.split("/")[-1]}:{a} ~ :{b}  ({k + N - 1} lines)  {L[b-1].strip()[:90]}')
