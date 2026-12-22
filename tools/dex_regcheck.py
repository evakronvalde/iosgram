#!/usr/bin/env python3
"""33h-fix2: офлайн-проверка DEX на чтение неинициализированных регистров (то, что ART отвергает как
VerifyError "type=Undefined"). Поток данных по всем достижимым инструкциям, включая рёбра в обработчики
исключений (состояние ДО бросающей инструкции, как в ART). Типы не проверяются — только определённость.

  dex_regcheck.py app.apk            # все classes*.dex
  dex_regcheck.py classes3.dex ...
Выход: 0 — проблем нет, 1 — найдены методы с чтением неопределённых регистров.
"""
import os, re, struct, subprocess, sys, tempfile, zipfile, glob

SDK = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or os.path.expanduser('~/.cache/buildenv/android-sdk')
BUILD_TOOLS = os.environ.get('ANDROID_BUILD_TOOLS')
if not BUILD_TOOLS:
    versions = sorted(glob.glob(os.path.join(SDK, 'build-tools', '*')))
    if not versions:
        raise SystemExit('Android build-tools not found; set ANDROID_HOME or ANDROID_BUILD_TOOLS')
    BUILD_TOOLS = versions[-1]
BT = BUILD_TOOLS
WIDE_T = ('long', 'double')

INS_RE = re.compile(r'^([0-9a-f]{6}): (.{38}|[0-9a-f ]+?)\s*\|([0-9a-f]{4}): (\S+)\s*(.*)$')
HDR_RE = re.compile(r'^([0-9a-f]{6}):\s+\|\[([0-9a-f]{6})\] (.*)$')
REG_RE = re.compile(r'\bv(\d+)\b')


def regs_in(s):
    return [int(x) for x in REG_RE.findall(s.split(', L')[0].split(' // ')[0].split(', #')[0])]


def is_throwing(op):
    b = op.split('/')[0]
    if b.startswith(('invoke', 'iget', 'iput', 'sget', 'sput', 'aget', 'aput', 'new-', 'filled-new-array',
                     'monitor', 'check-cast', 'instance-of', 'array-length', 'throw', 'fill-array-data',
                     'const-string', 'const-class', 'const-method')):
        return True
    if b in ('div-int', 'rem-int', 'div-long', 'rem-long'):
        return True
    return False


def wide_name(t):
    return t in WIDE_T


def uses_defs(op, args):
    """returns (uses, defs) register lists (wide pairs expanded)."""
    b = op.split('/')[0]
    suf = op[len(b):]
    r = regs_in(args)
    W = lambda x: [x, x + 1]
    if b in ('nop', 'return-void', 'goto') or b.endswith('-data'):
        return [], []
    if b in ('move', 'move-object'):
        return [r[1]], [r[0]]
    if b == 'move-wide':
        return W(r[1]), W(r[0])
    if b in ('move-result', 'move-result-object', 'move-exception'):
        return [], [r[0]]
    if b == 'move-result-wide':
        return [], W(r[0])
    if b in ('return', 'return-object', 'monitor-enter', 'monitor-exit', 'throw', 'fill-array-data',
             'packed-switch', 'sparse-switch'):
        return [r[0]], []
    if b == 'return-wide':
        return W(r[0]), []
    if b.startswith('const-wide'):
        return [], W(r[0])
    if b.startswith('const'):
        return [], [r[0]]
    if b == 'check-cast':
        return [r[0]], [r[0]]
    if b in ('instance-of', 'array-length', 'new-array'):
        return [r[1]], [r[0]]
    if b == 'new-instance':
        return [], [r[0]]
    if b.startswith(('filled-new-array', 'invoke')):
        inner = args[args.find('{') + 1:args.find('}')]
        return [int(x) for x in REG_RE.findall(inner)], []
    if b.startswith('if-'):
        return (r[:1] if b.endswith('z') else r[:2]), []
    if b.startswith('aget'):
        return [r[1], r[2]], (W(r[0]) if b == 'aget-wide' else [r[0]])
    if b.startswith('aput'):
        return (W(r[0]) if b == 'aput-wide' else [r[0]]) + [r[1], r[2]], []
    if b.startswith('iget'):
        return [r[1]], (W(r[0]) if b == 'iget-wide' else [r[0]])
    if b.startswith('iput'):
        return (W(r[0]) if b == 'iput-wide' else [r[0]]) + [r[1]], []
    if b.startswith('sget'):
        return [], (W(r[0]) if b == 'sget-wide' else [r[0]])
    if b.startswith('sput'):
        return (W(r[0]) if b == 'sput-wide' else [r[0]]), []
    if b.startswith('cmp'):
        w = b in ('cmp-long', 'cmpl-double', 'cmpg-double')
        return (W(r[1]) + W(r[2])) if w else [r[1], r[2]], [r[0]]
    if '-to-' in b:
        s, d = b.split('-to-')
        return (W(r[1]) if wide_name(s) else [r[1]]), (W(r[0]) if wide_name(d) else [r[0]])
    if b in ('neg-int', 'not-int', 'neg-float', 'neg-long', 'not-long', 'neg-double'):
        w = b.split('-')[1] in WIDE_T
        return (W(r[1]) if w else [r[1]]), (W(r[0]) if w else [r[0]])
    m = re.match(r'^(r?sub|add|mul|div|rem|and|or|xor|shl|shr|ushr)-(int|long|float|double)$', b)
    if m:
        kind, t = m.groups()
        w = t in WIDE_T
        shift = kind in ('shl', 'shr', 'ushr')
        if suf in ('/lit8', '/lit16') or (b == 'rsub-int' and suf == ''):
            return [r[1]], [r[0]]
        if suf == '/2addr':
            a = W(r[0]) if w else [r[0]]
            bb = [r[1]] if (shift or not w) else W(r[1])
            return a + bb, a
        a = W(r[0]) if w else [r[0]]
        bb = W(r[1]) if w else [r[1]]
        c = [r[2]] if (shift or not w) else W(r[2])
        return bb + c, a
    raise ValueError('unknown op ' + op)


def targets(op, args, addr):
    b = op.split('/')[0]
    if b == 'goto' or b.startswith('if-'):
        head = args.split('//')[0].strip()
        m_abs = re.search(r'(?:^|[\s,])([0-9a-f]{1,8})$', head)
        if m_abs:
            return int(m_abs.group(1), 16)
        m_rel = re.search(r'(?:^|[\s,])([+-][0-9a-f]+)$', head)
        if m_rel:
            return addr + int(m_rel.group(1), 16)
        m = re.search(r'([0-9a-f]{4,8}) // ', args)
        if m:
            return int(m.group(1), 16)
        m_rel2 = re.search(r'//\s*([+-][0-9a-f]+)', args)
        if m_rel2:
            return addr + int(m_rel2.group(1), 16)
    return None


def check_method(name, nregs, nins, insns, catches, dexbytes, codebase, problems):
    if not insns:
        return
    order = [a for a, _, _ in insns]
    idx = {a: i for i, a in enumerate(order)}
    ops = insns
    succ = {}
    exc = {}
    for i, (a, op, args) in enumerate(ops):
        b = op.split('/')[0]
        s = []
        nxt = order[i + 1] if i + 1 < len(order) else None
        if b.endswith('-data'):
            succ[a] = []
            continue
        if b in ('return-void', 'return', 'return-object', 'return-wide', 'throw'):
            pass
        elif b == 'goto':
            s.append(targets(op, args, a))
        elif b.startswith('if-'):
            s += [targets(op, args, a), nxt]
        elif b in ('packed-switch', 'sparse-switch'):
            m = re.search(r', ([0-9a-f]{4,8}) //', args)
            if not m:
                s.append(nxt)
                succ[a] = [x for x in s if x is not None]
                continue
            pay = int(m.group(1), 16)
            off = codebase + 16 + 2 * pay
            ident, size = struct.unpack_from('<HH', dexbytes, off)
            if ident == 0x100:
                tg = struct.unpack_from('<%di' % size, dexbytes, off + 8)
            else:
                tg = struct.unpack_from('<%di' % size, dexbytes, off + 4 + 4 * size)
            s += [a + t for t in tg] + [nxt]
        else:
            s.append(nxt)
        succ[a] = [x for x in s if x is not None]
        if is_throwing(op):
            hs = [h for (st, en, hl) in catches if st <= a < en for h in hl]
            if hs:
                exc[a] = hs
    full = (1 << nregs) - 1
    entry = 0
    for v in range(nregs - nins, nregs):
        entry |= 1 << v
    state = {order[0]: entry}
    work = [order[0]]
    reported = set()
    while work:
        a = work.pop()
        st = state[a]
        _, op, args = ops[idx[a]]
        try:
            u, d = uses_defs(op, args)
        except Exception as e:
            problems.append((name, a, 'parse: %s %s (%s)' % (op, args[:60], e)))
            return
        for v in u:
            if not (st >> v) & 1 and (a, v) not in reported:
                reported.add((a, v))
                problems.append((name, a, '%s %s  — v%d undefined' % (op, args[:70], v)))
        out = st
        for v in d:
            out |= 1 << v
        edges = [(t, out) for t in succ.get(a, [])] + [(h, st) for h in exc.get(a, [])]
        for t, s in edges:
            if t not in idx:
                continue
            if t in state:
                ns = state[t] & s
                if ns != state[t]:
                    state[t] = ns
                    work.append(t)
            else:
                state[t] = s
                work.append(t)


def check_dex(path):
    data = open(path, 'rb').read()
    p = subprocess.Popen([os.path.join(BT, 'dexdump'), '-d', path], stdout=subprocess.PIPE,
                         stderr=subprocess.DEVNULL, text=True, errors='replace', bufsize=1 << 20)
    problems = []
    cur = None
    nregs = nins = 0
    n_methods = 0

    def flush():
        nonlocal cur, n_methods
        if cur and cur['insns']:
            n_methods += 1
            check_method(cur['name'], cur['regs'], cur['ins'], cur['insns'], cur['catches'], data, cur['base'], problems)
        cur = None

    mode = None
    for line in p.stdout:
        if line.startswith('      registers     :'):
            nregs = int(line.split(':')[1]); continue
        if line.startswith('      ins           :'):
            nins = int(line.split(':')[1]); continue
        m = HDR_RE.match(line)
        if m:
            flush()
            cur = {'name': m.group(3), 'regs': nregs, 'ins': nins, 'insns': [], 'catches': [], 'base': int(m.group(2), 16)}
            mode = 'code'
            continue
        if cur is None:
            continue
        if mode == 'code':
            m = INS_RE.match(line.rstrip('\n'))
            if m:
                cur['insns'].append((int(m.group(3), 16), m.group(4), m.group(5)))
                continue
            if line.startswith('      catches'):
                mode = 'catch'
                if '(none)' in line:
                    flush(); mode = None
                continue
        elif mode == 'catch':
            s = line.strip()
            m = re.match(r'^0x([0-9a-f]+) - 0x([0-9a-f]+)$', s)
            if m:
                cur['catches'].append((int(m.group(1), 16), int(m.group(2), 16), []))
                continue
            m = re.match(r'^.* -> 0x([0-9a-f]+)$', s)
            if m and cur['catches']:
                cur['catches'][-1][2].append(int(m.group(1), 16))
                continue
            flush(); mode = None
    flush()
    p.wait()
    return n_methods, problems


def main():
    files = []
    tmp = tempfile.mkdtemp(prefix='regcheck_')
    for a in sys.argv[1:]:
        if a.endswith('.apk'):
            with zipfile.ZipFile(a) as z:
                for n in sorted(z.namelist()):
                    if re.match(r'^classes\d*\.dex$', n):
                        z.extract(n, tmp); files.append(os.path.join(tmp, n))
        else:
            files.append(a)
    total = 0
    for f in files:
        n, probs = check_dex(f)
        meths = sorted({x[0] for x in probs})
        print('%s: %d methods checked, %d with undefined-register reads' % (os.path.basename(f), n, len(meths)))
        for x in probs[:40]:
            print('   %s @%04x: %s' % x)
        total += len(meths)
    for f in files:
        if f.startswith(tmp):
            os.remove(f)
    print('TOTAL methods with problems:', total)
    sys.exit(1 if total else 0)


if __name__ == '__main__':
    main()
