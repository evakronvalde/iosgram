#!/usr/bin/env python3
"""jadx_inline.py FILE... — in already-cleaned jadx output, inline D8 synthetic classes that jadx could not resolve
because they live in another dex (per-dex decompile):
  * new X$$ExternalSyntheticLambdaN(args)  -> Java lambda (body from the synthetic class, f$k -> args)
  * declarations of the synthetic type     -> its functional interface
  * X$$ExternalSynthetic{ApiModelOutline,Backport*}N.name(args) -> inlined 'return EXPR;' when name+arity is unique
Leaves anything it cannot handle untouched and reports it."""
import os, re, sys
JS = os.path.expanduser('~/.cache/jadx33e/sources')
INDEX = {}
for root, _, files in os.walk(JS):
    for f in files:
        if '$$ExternalSynthetic' in f:
            INDEX[f[:-5]] = os.path.join(root, f)

def balanced(s, i, o='(', c=')'):
    """s[i]==o; return index after matching c"""
    d = 0; k = i; instr = None
    while k < len(s):
        ch = s[k]
        if instr:
            if ch == '\\': k += 2; continue
            if ch == instr: instr = None
        elif ch in '"\'': instr = ch
        elif ch == o: d += 1
        elif ch == c:
            d -= 1
            if d == 0: return k + 1
        k += 1
    raise ValueError('unbalanced')

def split_args(a):
    out, d, cur, instr = [], 0, '', None
    k = 0
    while k < len(a):
        ch = a[k]
        if instr:
            cur += ch
            if ch == '\\': cur += a[k+1]; k += 2; continue
            if ch == instr: instr = None
        elif ch in '"\'': instr = ch; cur += ch
        elif ch in '([{<': d += 1; cur += ch
        elif ch in ')]}>': d -= 1; cur += ch
        elif ch == ',' and d == 0: out.append(cur.strip()); cur = ''
        else: cur += ch
        k += 1
    if cur.strip(): out.append(cur.strip())
    return out

def clean(s):
    s = re.sub(r'/\*.*?\*/', '', s, flags=re.S)
    s = re.sub(r'//[^\n]*', '', s)
    s = re.sub(r'\bR\$(\w+)\.', r'R.\1.', s)
    s = s.replace('j$.', 'java.')
    s = re.sub(r'\blambda\$(\w+?)\$(\d+)\b', r'lambda_\1_\2', s)
    s = re.sub(r'(?<![\w$])([A-Z]\w*)\$(?!\$)([A-Za-z_]\w*)(?![\w$])', lambda m: m.group(0) if m.group(2).startswith('ExternalSynthetic') else m.group(1) + '.' + m.group(2), s)
    return s

def parse_lambda(name):
    p = INDEX.get(name)
    if not p: return None
    s = clean(open(p, encoding='utf-8').read())
    m = re.search(r'class \w[\w$]* implements ([\w.<>, $]+?)\s*\{', s)
    iface = m.group(1).strip() if m else None
    fields = re.findall(r'public final ([\w.<>\[\], $?]+?) (f\$\d+);', s)
    # methods other than constructor
    meths = []
    for mm in re.finditer(r'public (?:final )?([\w.<>\[\], $?]+?) (\w+)\(([^)]*)\)\s*\{', s):
        if mm.group(2) == name.split('.')[-1]: continue
        start = s.index('{', mm.end() - 1); end = balanced(s, start, '{', '}')
        meths.append((mm.group(1), mm.group(2), mm.group(3), s[start + 1:end - 1].strip()))
    meths = [x for x in meths if not x[1].startswith(name)]
    ctor = re.search(re.escape(name) + r'\(([^)]*)\)\s*\{(.*?)\}', s, re.S)
    order = []
    if ctor:
        params = [p.strip().split()[-1] for p in ctor.group(1).split(',') if p.strip()]
        for pn in params:
            fm = re.search(r'this\.(f\$\d+) = ' + re.escape(pn) + ';', ctor.group(2))
            order.append(fm.group(1) if fm else None)
    return iface, order, meths

SIMPLE = re.compile(r'^(?:this|null|true|false|-?\d[\w.]*|"(?:[^"\\]|\\.)*"|[A-Za-z_]\w*)$')

def inline_lambdas(src, path, report):
    pat = re.compile(r'new ([A-Z][\w$]*?\$\$ExternalSyntheticLambda\d+)\(')
    out = []; pos = 0; n = 0
    words = set(re.findall(r'\b\w+\b', src))
    while True:
        m = pat.search(src, pos)
        if not m: break
        name = m.group(1); info = parse_lambda(name)
        end = balanced(src, m.end() - 1)
        args = split_args(src[m.end():end - 1])
        if not info or len(info[2]) != 1 or len(info[1]) != len(args) or None in info[1]:
            report.append(f'{path}: cannot inline {name}'); out.append(src[pos:end]); pos = end; continue
        iface, order, meths = info
        ret, mname, params, body = meths[0]
        sub = dict(zip(order, args))
        bad = [a for a in args if not SIMPLE.match(a)]
        if bad:
            report.append(f'{path}: {name} complex capture {bad} (inlined anyway)')
        pnames = []
        rename = {}
        for p in [x.strip() for x in params.split(',') if x.strip()]:
            pn = p.split()[-1]
            nn = pn if pn not in words else pn + '_'
            rename[pn] = nn; pnames.append(nn)
        def repl_f(mm):
            a = sub[mm.group(1)]
            return a if SIMPLE.match(a) else '(' + a + ')'
        b = re.sub(r'this\.(f\$\d+)', repl_f, body)
        for o, nn in rename.items():
            if o != nn: b = re.sub(r'\b' + re.escape(o) + r'\b', nn, b)
        b = b.replace('this.this.', 'this.')
        stmts = [x for x in b.split('\n') if x.strip()]
        plist = '(' + ', '.join(pnames) + ')' if len(pnames) != 1 else pnames[0]
        one = b.strip()
        if one.count(';') == 1 and one.endswith(';') and '\n' not in one and not one.startswith(('if', 'for', 'while', 'try', 'throw')):
            expr = one[:-1]
            if expr.startswith('return '): expr = expr[7:]
            lam = f'{plist} -> {expr}'
        else:
            lam = plist + ' -> {\n' + b + '\n}'
        out.append(src[pos:m.start()]); out.append(lam); pos = end; n += 1
        if iface:
            src_decl_iface = iface.split(',')[0].strip()
            INLINED[name] = src_decl_iface
    out.append(src[pos:])
    s = ''.join(out)
    for name, iface in INLINED.items():
        s = re.sub(r'\b' + re.escape(name) + r'\b(?=\s+[\w$]+\s*[;=,)])', iface, s)
    s = re.sub(r'\b[a-z]\w*\$\$ExternalSyntheticLambda(\d+)\b', r'lambdaRef\1', s)
    return s, n

def inline_statics(src, path, report):
    pat = re.compile(r'(?<![\w$])([A-Z][\w$]*?\$\$ExternalSynthetic(?:ApiModelOutline|Backport\w*?)\d+)\.([\w$]+)\(')
    out = []; pos = 0; n = 0
    while True:
        m = pat.search(src, pos)
        if not m: break
        end = balanced(src, m.end() - 1)
        args = split_args(src[m.end():end - 1])
        p = INDEX.get(m.group(1)); cand = []
        if p:
            s = clean(open(p, encoding='utf-8').read())
            for mm in re.finditer(r'public static ([\w.<>\[\], $?]+?) ([\w$]+)\(([^)]*)\)\s*\{', s):
                ps = [x.strip() for x in mm.group(3).split(',') if x.strip()]
                if mm.group(2) == m.group(2) and len(ps) == len(args):
                    st = s.index('{', mm.end() - 1); en = balanced(s, st, '{', '}')
                    cand.append((ps, s[st + 1:en - 1].strip()))
        if len(cand) != 1 or not re.match(r'^(?:return )?[^;]*;$', cand[0][1]):
            report.append(f'{path}: cannot inline {m.group(1)}.{m.group(2)}/{len(args)} ({len(cand)} cand)')
            out.append(src[pos:end]); pos = end; continue
        ps, body = cand[0]
        expr = body[:-1]
        if expr.startswith('return '): expr = expr[7:]
        for p_, a in zip(ps, args):
            expr = re.sub(r'\b' + re.escape(p_.split()[-1]) + r'\b', '(' + a + ')' if not SIMPLE.match(a) else a, expr)
        out.append(src[pos:m.start()]); out.append('(' + expr + ')' if ' ' in expr or '?' in expr else expr); pos = end; n += 1
    out.append(src[pos:])
    return ''.join(out), n

def fix_anon_f0(src, path, report):
    """jadx renders a same-dex synthetic lambda as an anonymous class but keeps 'this.f$0' for the captured
    outer instance -> 'Outer.this'."""
    out = []; pos = 0; n = 0
    for m in re.finditer(r'\{ // from class: ([\w.$]+)\$\$ExternalSyntheticLambda\d+\n', src):
        if m.start() < pos: continue
        end = balanced(src, m.start(), '{', '}')
        block = src[m.start():end]
        if 'this.f$' not in block: continue
        outer = re.split(r'[.$]', m.group(1))[-1]
        if re.search(r'this\.f\$[1-9]', block): report.append(f'{path}: anon lambda {m.group(1)} uses f$1+')
        block = re.sub(r'\bthis\.f\$0\b', outer + '.this', block)
        out.append(src[pos:m.start()]); out.append(block); pos = end; n += 1
    out.append(src[pos:])
    return ''.join(out), n

INLINED = {}
if __name__ == '__main__':
    report = []
    for f in sys.argv[1:]:
        s = open(f, encoding='utf-8').read()
        s, _ = fix_anon_f0(s, f, report)
        for _ in range(3):
            s, a = inline_lambdas(s, f, report)
            s, b = inline_statics(s, f, report)
            if not a and not b: break
        open(f, 'w', encoding='utf-8').write(s)
    print('\n'.join(report))
