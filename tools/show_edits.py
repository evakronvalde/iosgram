#!/usr/bin/env python3
"""show_edits.py BASENAME [MINMID] — print edits (old/new, truncation) for a file from events3w."""
import json, sys, os
ev = [json.loads(l) for l in open(os.path.expanduser('~/.cache/dl/events3w.jsonl'))]
mn = sys.argv[2] if len(sys.argv) > 2 else '01a23279'
for e in ev:
    if e['type'] == 'edit' and e['path'].endswith('/' + sys.argv[1]) and e['mid'] >= mn:
        full = e.get('plus') == len(e['new']) and e.get('minus') == len(e['old'])
        print(f"=== {e['mid'][:13]} {'FULL' if full else 'TRUNC'} +{e.get('plus')} -{e.get('minus')}")
        for l in e['old']: print('  -' + l[:200])
        for l in e['new']: print('  +' + l[:200])
