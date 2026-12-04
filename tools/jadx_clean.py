#!/usr/bin/env python3
"""jadx_clean.py SRC DST — makes a jadx-decompiled class compilable-ish: R$x. -> R.x., strips JADX comments."""
import re, sys
s = open(sys.argv[1], encoding='utf-8').read()
s = re.sub(r'\bR\$(\w+)\.', r'R.\1.', s)
s = re.sub(r'/\* JADX (?:INFO|WARN)[^*]*?\*/\n?', '', s)
s = re.sub(r'^\s*/\* (?:JADX INFO|renamed from)[^\n]*\*/\n', '', s, flags=re.M)
s = s.replace('/* synthetic */ ', '').replace('/* bridge */ ', '')
s = re.sub(r'^/\* loaded from:.*\n', '', s, flags=re.M)
# desugar artifacts: j$.util.Map.-EL.getOrDefault(map, k, d) -> map.getOrDefault(k, d)
s = re.sub(r'(?:j\$\.util\.(?:\w+\.)*)?\b\w+\.-EL\.(\w+)\(([\w.]+(?:\(\))?), ', r'\2.\1(', s)
s = re.sub(r'(?:j\$\.util\.(?:\w+\.)*)?\b\w+\.-EL\.(\w+)\(([\w.]+(?:\(\))?)\)', r'\2.\1()', s)
# methods that only forward to an interface default implementation are redundant -> drop them
s = re.sub(r'\n[ \t]*(?:@Override[^\n]*\n[ \t]*)?public [^\n]*\{\n[ \t]*(?:return )?[\w.$-]+?[.$-]CC\.\$default\$\w+\(this[^;\n]*\);\n[ \t]*\}\n', '\n', s)
# default-method bridges: X.Y.-CC.$default$m(this, a) -> X.Y.super.m(a)
s = re.sub(r'([\w.]+)\.-CC\.\$default\$(\w+)\(this, ', r'\1.super.\2(', s)
s = re.sub(r'([\w.]+)\.-CC\.\$default\$(\w+)\(this\)', r'\1.super.\2()', s)
# jadx prints cross-package synthetic refs as X$.ExternalSynthetic…
s = re.sub(r'\$\.(ExternalSynthetic)', r'$$\1', s)
# core-library desugaring namespace
s = s.replace('j$.', 'java.')
# R8 synthetic API-model outlines with no args are pure class-verification stubs -> drop the statement
s = re.sub(r'^\s*[\w$]+\$\$ExternalSynthetic\w+\.m[\w$]*\(\);\n', '', s, flags=re.M)
# imports of synthetic classes (X$$..., X$) are never needed
s = re.sub(r'^import [\w.$]*(?:\$\$\w+|\$);\n', '', s, flags=re.M)
s = re.sub(r'^import [\w.]*\$[\w.$]*;\n', lambda m: m.group(0) if '$$' not in m.group(0) else '', s, flags=re.M)
# inner-class binary names in imports / code: TLRPC$TL_error -> TLRPC.TL_error, R$raw -> R.raw
s = re.sub(r'^(import [\w.]+?)\$(\w+);', lambda m: m.group(1) + '.' + m.group(2) + ';' if not m.group(1).split('.')[-1] == 'R' else m.group(1)[:-2] + '.R;' , s, flags=re.M)
s = re.sub(r'(?<![\w$])([A-Z]\w*)\$(?!\$)([A-Za-z_]\w*)(?![\w$])', lambda m: m.group(0) if m.group(2).startswith('ExternalSynthetic') else m.group(1) + '.' + m.group(2), s)
s = re.sub(r'\blambda\$(\w+?)\$(\d+)\b', r'lambda_\1_\2', s)
s = re.sub(r'^import org\.telegram\.messenger\.R\.\w+;\n', '', s, flags=re.M)
s = re.sub(r'^import [\w.$]*\$CC;\n', '', s, flags=re.M)
s = s.replace('import java.util.DesugarTimeZone;', 'import java.util.TimeZone;').replace('DesugarTimeZone.', 'TimeZone.')
_seen = set(); _lines = []
for _l in s.split('\n'):
    if _l.startswith('import '):
        if _l in _seen: continue
        _seen.add(_l)
    _lines.append(_l)
s = '\n'.join(_lines)
open(sys.argv[2], 'w', encoding='utf-8').write(s)
import subprocess, os
subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'jadx_inline.py'), sys.argv[2]])
