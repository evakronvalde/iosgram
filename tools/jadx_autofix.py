#!/usr/bin/env python3
"""jadx_autofix.py [javac.log] — mechanical fixes for jadx output driven by javac errors:
  * 'cannot assign a value to final variable X' -> drop `final` from X's nearest preceding declaration
  * 'incompatible types: A cannot be converted to B' on `... = X;`/`(X)` where X declared as `A X =` -> retype to B
Only touches files under ui/iosgram and ui/ios (jadx-recovered)."""
import re, sys, collections
log = open(sys.argv[1] if len(sys.argv) > 1 else '/tmp/javac.log', encoding='utf-8', errors='replace').read().split('\n')
edits = collections.defaultdict(list)
for i, l in enumerate(log):
    m = re.match(r'(/\S+/ui/ios(?:gram)?/\S+\.java):(\d+): error: (.*)', l)
    if not m: continue
    edits[m.group(1)].append((int(m.group(2)), m.group(3), log[i + 1] if i + 1 < len(log) else ''))
total = 0
for path, errs in edits.items():
    lines = open(path, encoding='utf-8').read().split('\n')
    done = set()
    for ln, msg, src in errs:
        m = re.match(r'cannot assign a value to final variable (\w+)', msg)
        if m:
            v = m.group(1)
            for k in range(ln - 1, -1, -1):
                if re.search(r'\bfinal\s+[\w.<>\[\], ?]+\s+' + v + r'\b\s*[=;:,)]', lines[k]):
                    if (k, 'f') in done: break
                    lines[k] = re.sub(r'\bfinal\s+(?=[\w.<>\[\], ?]+\s+' + v + r'\b)', '', lines[k], count=1)
                    done.add((k, 'f')); total += 1; break
            continue
        m = re.match(r'incompatible types: ([\w.]+) cannot be converted to ([\w.]+)', msg)
        if m:
            a, b = m.group(1), m.group(2)
            line = lines[ln - 1]
            vm = re.search(r'=\s*(\w+);\s*$', line) or re.search(r'\((\w+)\);\s*$', line)
            if not vm: continue
            v = vm.group(1)
            for k in range(ln - 1, -1, -1):
                dm = re.search(r'(?<![\w.])((?:\w+\.)*' + re.escape(a.split('.')[-1]) + r')\s+' + v + r'\s*=', lines[k])
                if dm:
                    if (k, 't') in done: break
                    lines[k] = lines[k][:dm.start(1)] + b + lines[k][dm.end(1):]
                    done.add((k, 't')); total += 1; break
    open(path, 'w', encoding='utf-8').write('\n'.join(lines))
print('autofix edits:', total)

# ---- pass 2: whole-file regex rules (idempotent) ----
import os, glob
ROOT = os.path.expanduser('~/.cache/repos/android/TMessagesProj/src/main/java/org/telegram/ui/')
n2 = 0
for path in glob.glob(ROOT + 'iosgram/*.java') + glob.glob(ROOT + 'ios/**/*.java', recursive=True):
    s = open(path, encoding='utf-8').read(); o = s
    # View x = new Foo(...) -> Foo x = new Foo(...)   (jadx widens local types)
    s = re.sub(r'\b(final )?(?:View|ViewGroup\.LayoutParams|ViewGroup) (\w+) = new ([A-Z][\w.]*)(?=\()', lambda m: f'{m.group(1) or ""}{m.group(3)} {m.group(2)} = new {m.group(3)}', s)
    # declarations placed before super(...) in constructors
    def mv(m):
        return m.group(1) + m.group(3) + m.group(2)
    s = re.sub(r'(\) \{\n)((?:[ \t]+[\w.<>\[\]]+ \w+;\n)+)([ \t]+super\([^\n]*\);\n)', mv, s)
    if s != o:
        open(path, 'w', encoding='utf-8').write(s); n2 += 1
print('pass2 files changed:', n2)
# ---- pass 3 (log-driven): raw for-each "Object cannot be converted to T" -> Object loop var + cast ----
n3 = 0
_fe = re.compile(r'for \(([\w.]+) (\w+) : (.+)\) \{\s*$')
for i, l in enumerate(log):
    m0 = re.search(r'(/\S+\.java):(\d+): error: incompatible types: Object cannot be converted to', l)
    if not m0: continue
    p, n = m0.group(1), int(m0.group(2))
    try: L = open(p, encoding='utf-8').read().split('\n')
    except OSError: continue
    m = _fe.search(L[n-1])
    if not m or 'Obj : ' in L[n-1]: continue
    t, v, e = m.groups()
    L[n-1] = L[n-1][:m.start()] + f'for (Object {v}Obj : {e}) {{ {t} {v} = ({t}) {v}Obj;'
    open(p, 'w', encoding='utf-8').write('\n'.join(L)); n3 += 1
print('pass3 for-each casts:', n3)
# ---- pass 4 (log-driven): "referenced from an inner class must be final" -> final copy before the anon class ----
n4 = 0
_items4 = set()
for i, l in enumerate(log):
    m0 = re.search(r'(/\S+\.java):(\d+): error: local variables referenced from an inner class must be final', l)
    if not m0 or i + 2 >= len(log): continue
    src_line, caret = log[i+1], log[i+2]
    col = caret.index('^') if '^' in caret else -1
    if col < 0: continue
    mv = re.match(r'[A-Za-z_]\w*', src_line[col:])
    if mv: _items4.add((m0.group(1), int(m0.group(2)), mv.group(0)))
# bottom-up per file so inserted lines don't shift pending line numbers
for p, n, v in sorted(_items4, key=lambda t: (t[0], -t[1])):
    L = open(p, encoding='utf-8').read().split('\n')
    # find declared type, searching upward
    typ = None
    for k in range(n - 2, max(0, n - 400), -1):
        md = re.search(r'(?:for \(|^\s*(?:final )?)([\w.]+(?:<[^=;]*>)?(?:\[\])*) ' + re.escape(v) + r'\b\s*(?:=|;|:)', L[k])
        if md and md.group(1) not in ('return', 'new', 'else'):
            typ = md.group(1); break
    if not typ: print('pass4: no type for', v, p, n); continue
    # statement start containing the anonymous class / lambda
    k = n - 1
    while k > 0 and not re.search(r'new [\w.<>]+\([^)]*\)\s*\{|->', L[k]): k -= 1
    # "}, new Runnable() {" continues an expression: climb to the statement start at the same indent
    _ind0 = len(L[k]) - len(L[k].lstrip())
    while k > 0 and L[k].lstrip().startswith(('}', ')')):
        k -= 1
        while k > 0 and (len(L[k]) - len(L[k].lstrip()) != _ind0 or not L[k].strip()): k -= 1
    ind = re.match(r'\s*', L[k]).group(0)
    nv = v + 'Final'
    L[n-1] = re.sub(r'\b' + re.escape(v) + r'\b', nv, L[n-1])
    L.insert(k, f'{ind}final {typ} {nv} = {v};')
    open(p, 'w', encoding='utf-8').write('\n'.join(L)); n4 += 1
print('pass4 final copies:', n4)
