#!/usr/bin/env python3
"""Port one method from a Vineflower decompile into our jadx-cleaned naming.

usage: vf_port.py VF_DIR OUTER_CLASS METHOD [--index N]
  VF_DIR       directory with Vineflower output for the package (Outer.java + Outer$$ExternalSyntheticLambdaNN.java)
  OUTER_CLASS  simple class name, e.g. IosgramProfileV2Activity
  METHOD       method name to extract (first match unless --index)

Prints the converted method to stdout. Conversions:
  * new Outer$$ExternalSyntheticLambdaNN(caps) -> ((Iface) (p..) -> target(...))  (via $r8$lambda bridges)
  * lambda$foo$N -> lambda_foo_N   (jadx_clean naming)
  * string.X/drawable.X/raw.X/color.X/dimen.X -> R.<kind>.X
  * short nested-class names from VF imports -> Outer.Inner (e.g. User -> TLRPC.User)
Why: jadx mis-structures some big methods (duplicated tails, inverted booleans); Vineflower is
usually right on those. Review the output; captured vars must still be effectively final.
"""
import re, sys, os

vf_dir, outer, meth = sys.argv[1], sys.argv[2], sys.argv[3]
idx = int(sys.argv[sys.argv.index('--index') + 1]) if '--index' in sys.argv else 0
main = open(os.path.join(vf_dir, outer + '.java'), encoding='utf-8').read()

def extract_block(text, start):
    """from index of a line start, return text through the matching closing brace"""
    i = text.index('{', start); depth = 0; j = i
    in_str = None
    while j < len(text):
        c = text[j]
        if in_str:
            if c == '\\': j += 2; continue
            if c == in_str: in_str = None
        elif c == '/' and text[j:j+2] == '//':
            j = text.find('\n', j); continue
        elif c == '/' and text[j:j+2] == '/*':
            j = text.find('*/', j) + 2; continue
        elif c in '"\'': in_str = c
        elif c == '{': depth += 1
        elif c == '}':
            depth -= 1
            if depth == 0: return text[start:j + 1]
        j += 1
    raise SystemExit('unbalanced')

ms = [m for m in re.finditer(r'^ +(?:(?:public|private|protected|static|final|synchronized) )*(?!return\b|new\b|else\b|throw\b)[\w<>\[\].,]+(?: [\w<>\[\].,]+)? ' + re.escape(meth) + r'\([^;]*$', main, re.M)]
if not ms: raise SystemExit('method not found')
cands = [extract_block(main, m.start()) for m in ms]
if '--contains' in sys.argv:
    needle = sys.argv[sys.argv.index('--contains') + 1]
    cands = [c for c in cands if needle in c]
    if not cands: raise SystemExit('no candidate contains ' + needle)
body = cands[idx]
# inner-class outer reference
body = re.sub(r'(?:this\.)?this\$0\b', outer + '.this', body)

# ---- bridges: static ... $r8$lambda$X(params) { [return] expr; }
bridges = {}
for m in re.finditer(r'static [\w<>\[\]., ]+ (\$r8\$lambda\$[\w$-]+)(?:/\* \$VF was: (\$r8\$lambda\$[\w$-]+)\*/)?\(([^)]*)\) \{\s*(return )?(.*?);\s*\}', main, re.S):
    params = [p.strip().split()[-1] for p in m.group(3).split(',') if p.strip()]
    bridges[m.group(2) or m.group(1)] = (params, m.group(5).strip())

def split_args(s):
    out, depth, cur, q = [], 0, '', None
    for c in s:
        if q:
            cur += c
            if c == q and not cur.endswith('\\' + q): q = None
            continue
        if c in '"\'': q = c
        if c in '([{<' and c != '<': depth += 1
        if c in ')]}': depth -= 1
        if c == ',' and depth == 0: out.append(cur.strip()); cur = ''
        else: cur += c
    if cur.strip(): out.append(cur.strip())
    return out

def subst(expr, mapping):
    return re.sub(r'\b(' + '|'.join(re.escape(k) for k in sorted(mapping, key=len, reverse=True)) + r')\b(?!\()',
                  lambda m: mapping[m.group(1)], expr) if mapping else expr

def synth_lambda(nn, caps):
    p = os.path.join(vf_dir, f'{outer}$$ExternalSyntheticLambda{nn}.java')
    s = open(p, encoding='utf-8').read()
    impl = re.search(r'implements ([\w.]+)', s).group(1)
    imps = {i.split('.')[-1]: i for i in re.findall(r'^import ([\w.]+);', s, re.M)}
    fq = imps.get(impl, impl)
    # qualify nested android types: android.view.View.OnClickListener -> View.OnClickListener is fine via FQN
    m = re.search(r'public final [\w<>\[\]., ]+ \w+\(([^)]*)\) \{\s*(return )?(.*?);\s*\}', s, re.S)
    params = [x.strip().split()[-1] for x in m.group(1).split(',') if x.strip()]
    call = m.group(3).strip()
    mapping = {f'this.f${i}': caps[i] for i in range(len(caps))}
    call = call.replace('this.f$', 'F$$')  # protect
    for i in range(len(caps)): call = call.replace(f'F$${i}', f'@@CAP{i}@@')
    lam_params = [f'p{i}' for i in range(len(params))]
    call = subst(call, dict(zip(params, lam_params)))
    mb = re.match(r'[\w.]*?(\$r8\$lambda\$[\w$-]+)\((.*)\)$', call, re.S)
    if mb and mb.group(1) in bridges:
        bparams, bexpr = bridges[mb.group(1)]
        args = split_args(mb.group(2))
        call = subst(bexpr, dict(zip(bparams, ['@@ARG%d@@' % i for i in range(len(args))])))
        for i, a in enumerate(args): call = call.replace('@@ARG%d@@' % i, a)
    for i, c in enumerate(caps): call = call.replace(f'@@CAP{i}@@', c)
    call = re.sub(r'^this\.', 'this.', call)
    return f'(({fq}) ({", ".join(lam_params)}) -> {call})'

def repl_new(m):
    nn = m.group(1); args = split_args(m.group(2))
    return synth_lambda(nn, args)

# replace innermost-first: synthetic constructor calls never nest synthetic calls in practice
pat = re.compile(re.escape(outer) + r'\$\$ExternalSyntheticLambda(\d+)\(((?:[^()]|\([^()]*\))*)\)')
body = re.sub(r'new ' + pat.pattern, lambda m: repl_new(m), body)

def _iface(nn):
    s2 = open(os.path.join(vf_dir, f'{outer}$$ExternalSyntheticLambda{nn}.java'), encoding='utf-8').read()
    impl = re.search(r'implements ([\w.]+)', s2).group(1)
    imps = {i.split('.')[-1]: i for i in re.findall(r'^import ([\w.]+);', s2, re.M)}
    return imps.get(impl, impl)
body = re.sub(re.escape(outer) + r'\$\$ExternalSyntheticLambda(\d+)\b', lambda m: _iface(m.group(1)), body)
body = re.sub(r'\blambda\$(\w+?)\$(\d+)\b', r'lambda_\1_\2', body)
body = re.sub(r'(?<![\w.])(string|drawable|raw|color|dimen|id|style|plurals)\.(?=[A-Za-z_])', r'R.\1.', body)
for imp in re.findall(r'^import ([\w.]+);', main, re.M):
    segs = imp.split('.')
    REPO = os.path.expanduser('~/.cache/repos/android/TMessagesProj/src/main/java/')
    # capitalized *packages* exist in Telegram (org.telegram.ui.ActionBar, ...Components, PhoneFormat):
    # treat as nested only if the outer segment is a real class file (or a non-org (android) import)
    is_nested = len(segs) >= 3 and segs[-2][:1].isupper() and segs[-2] != 'R' and (
        os.path.exists(REPO + '/'.join(segs[:-1]) + '.java') or segs[0] != 'org')
    if is_nested:
        inner, outer_cls = segs[-1], segs[-2]
        body = re.sub(r'(?<![\w.$])' + re.escape(inner) + r'\b', f'{outer_cls}.{inner}', body)
print(body)
