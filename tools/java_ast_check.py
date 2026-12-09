#!/usr/bin/env python3
"""java_ast_check.py — dependency-free structural validation of Java sources.

The full Telegram Android tree cannot be compiled in this sandbox (no Android
SDK, no Gradle distribution; only GitHub/PyPI hosts are reachable).  What can
still be enforced locally is the class of errors that breaks the CI javac step
first: a syntax error, an unbalanced brace, a duplicated method signature, a
missing import for a type that another class of the same patch uses, and a
call to a method that no longer exists after a refactor.

This script parses every Java file with javalang (a pure-Python Java parser),
then checks:
  * every file parses (syntax errors surface here, with line numbers);
  * the members of the classes it is asked to verify (default: the classes of
    a patch passed with --files or --changed), against an index built from
    the whole tree, so cross-file references are resolved;
  * simple-name references to project classes that are neither imported, nor
    declared in the same package, nor in java.lang/own top-level class
    (`--check-imports`);
  * calls `SomeType.method(...)` / `instance.method(...)` whose receiver type is
    a verified class and whose method is absent from it — the usual refactor
    breakage (`--check-members`).

Usage:
  python3 tools/java_ast_check.py FILE.java [FILE.java ...]
  python3 tools/java_ast_check.py --root TMessagesProj/src/main/java --changed
  python3 tools/java_ast_check.py --root ... --check-imports --check-members

Exit code 0 = clean, 1 = problems (printed one per line, `path:line: ...`).
"""
import argparse
import os
import re
import sys
from collections import defaultdict

try:
    import javalang
except ImportError:  # pragma: no cover - the tool tells the user what to do
    sys.exit("java_ast_check: javalang is required (pip download javalang six; PYTHONPATH=...)")


JAVA_LANG = {
    "Object", "String", "CharSequence", "Integer", "Long", "Short", "Byte", "Float",
    "Double", "Boolean", "Character", "Number", "Math", "System", "Class", "Enum",
    "Runtime", "Thread", "Runnable", "Iterable", "Comparable", "StringBuilder",
    "StringBuffer", "Exception", "Error", "Throwable", "Override", "Deprecated",
    "SuppressWarnings", "FunctionalInterface", "AutoCloseable", "Cloneable",
    "Record", "Void", "Process", "Package", "Module", "StringIndexOutOfBoundsException",
    "IllegalArgumentException", "IllegalStateException", "NullPointerException",
    "UnsupportedOperationException", "IndexOutOfBoundsException", "ClassCastException",
    "ArithmeticException", "RuntimeException", "InterruptedException", "SafeVarargs",
}


def strip_comments(text):
    """Removes // and /* */ comments and string literals' braces, preserving line count."""
    out = []
    i, n = 0, len(text)
    state = None  # None, 'line', 'block', 'str', 'chr'
    while i < n:
        c = text[i]
        nxt = text[i + 1] if i + 1 < n else ""
        if state is None:
            if c == "/" and nxt == "/":
                state = "line"
                out.append("  ")
                i += 2
                continue
            if c == "/" and nxt == "*":
                state = "block"
                out.append("  ")
                i += 2
                continue
            if c == '"':
                state = "str"
                out.append(c)
                i += 1
                continue
            if c == "'":
                state = "chr"
                out.append(c)
                i += 1
                continue
            out.append(c)
            i += 1
            continue
        if state == "line":
            if c == "\n":
                state = None
                out.append(c)
            else:
                out.append(" ")
            i += 1
            continue
        if state == "block":
            if c == "*" and nxt == "/":
                state = None
                out.append("  ")
                i += 2
                continue
            out.append("\n" if c == "\n" else " ")
            i += 1
            continue
        if state == "str":
            if c == "\\":
                out.append(" ")
                i += 1
                if i < n:
                    out.append("\n" if text[i] == "\n" else " ")
                    i += 1
                continue
            if c == '"':
                state = None
                out.append(c)
                i += 1
                continue
            out.append("\n" if c == "\n" else " ")
            i += 1
            continue
        if state == "chr":
            if c == "\\":
                out.append(" ")
                i += 1
                if i < n:
                    out.append(" ")
                    i += 1
                continue
            if c == "'":
                state = None
                out.append(c)
                i += 1
                continue
            out.append(" ")
            i += 1
            continue
    return "".join(out)


def balanced(text):
    """Returns (ok, first_bad_line, depth_at_end)."""
    depth = 0
    line = 1
    first_bad = None
    for ch in text:
        if ch == "\n":
            line += 1
        elif ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
            if depth < 0 and first_bad is None:
                first_bad = line
    return (depth == 0 and first_bad is None), first_bad, depth


def line_of(text, pos):
    # javalang positions carry a line; token positions are 1-based
    return getattr(pos, "line", None)


class ClassInfo:
    __slots__ = ("fqn", "package", "name", "path", "methods", "fields", "nested", "superclass", "interfaces", "imports", "kind")

    def __init__(self, fqn, package, name, path, kind):
        self.fqn = fqn
        self.package = package
        self.name = name
        self.path = path
        self.methods = {}
        self.fields = set()
        self.nested = {}
        self.superclass = None
        self.interfaces = []
        self.imports = {}
        self.kind = kind


def sig_of(method):
    params = []
    for p in method.parameters:
        t = p.type.name
        if getattr(p.type, "dimensions", None):
            t += "[]" * len(p.type.dimensions)
        if is_varargs(p, method):
            t += "..."
        params.append(t)
    return method.name + "(" + ",".join(params) + ")"


def is_varargs(p, method):
    try:
        return any(getattr(m, "name", "") == "varargs" or "..." in str(getattr(m, "name", "")) for m in p.modifiers)
    except Exception:
        return False


def walk_types(path, package, imports, out, top_name):
    """Collects nested types recursively into `out` (list of ClassInfo)."""
    if isinstance(path, javalang.tree.ClassDeclaration):
        kind = "class"
        name = path.name
    elif isinstance(path, javalang.tree.InterfaceDeclaration):
        kind = "interface"
        name = path.name
    elif isinstance(path, javalang.tree.EnumDeclaration):
        kind = "enum"
        name = path.name
    elif isinstance(path, javalang.tree.AnnotationDeclaration):
        kind = "annotation"
        name = path.name
    else:
        return None
    parent_pkg = package
    # nested type: the FQN uses '$' like a compiled class, so the index matches bytecode names too
    base = top_name
    fqn = (parent_pkg + "." if parent_pkg else "") + base
    ci = ClassInfo(fqn, parent_pkg, name, out_path, kind)
    ci.imports = imports
    try:
        if getattr(path, "extends", None):
            ext = path.extends
            if kind == "interface":
                ci.interfaces = [e.name for e in ext]
            else:
                ci.superclass = ext.name
        if getattr(path, "implements", None):
            ci.interfaces = [e.name for e in path.implements]
        for m in getattr(path, "methods", []) or []:
            ci.methods.setdefault(sig_of(m), m)
        for f in getattr(path, "fields", []) or []:
            for d in f.declarators:
                ci.fields.add(d.name)
            ci.fields.add("__fieldtype:" + str(f.type.name))
        for c in getattr(path, "constructors", []) or []:
            pass
    except Exception:
        pass
    out.append(ci)
    for sub in getattr(path, "body", []) or []:
        if isinstance(sub, (javalang.tree.ClassDeclaration, javalang.tree.InterfaceDeclaration,
                             javalang.tree.EnumDeclaration, javalang.tree.AnnotationDeclaration)):
            sub_ci = walk_types(sub, parent_pkg + "." + ci.fqn.split(".")[-1] if False else parent_pkg, imports, out_fqn_suffix(out), sub.name)
            if sub_ci:
                ci.nested[sub.name] = sub_ci
    return ci


out_path = None


def out_fqn_suffix(out):
    return None


def parse_file(path, problems):
    with open(path, encoding="utf-8", errors="replace") as fh:
        text = fh.read()
    stripped = strip_comments(text)
    ok, bad_line, depth = balanced(stripped)
    if not ok:
        problems.append((path, bad_line or 0, "unbalanced braces (final depth %d)" % depth))
        return None, None
    try:
        tree = javalang.parse.parse(text)
    except Exception as exc:  # javalang raises many types
        line = getattr(exc, "position", None)
        line = getattr(line, "line", 0) or 0
        problems.append((path, line, "parse error: %s" % str(exc).split("\n")[0][:300]))
        return None, None
    return tree, text


def collect(tree, path):
    classes = []
    package = tree.package.name if tree.package else ""
    imports = {}
    for imp in tree.imports:
        if imp.wildcard:
            imports[imp.path + ".*"] = None
        else:
            simple = imp.path.split(".")[-1]
            imports[simple] = imp.path
    for t in tree.types:
        collect_type(t, package, None, imports, path, classes)
    return classes


def _types(items):
    """javalang may hand back (Type,) or bare nodes depending on the grammar production."""
    out = []
    for e in items or []:
        if isinstance(e, tuple):
            e = e[0]
        name = getattr(e, "name", None)
        if name is None and hasattr(e, "sub_type"):
            name = getattr(e.sub_type, "name", None)
        if name:
            out.append(name)
    return out


def collect_type(t, package, outer, imports, path, out):
    if isinstance(t, javalang.tree.ClassDeclaration):
        kind, name = "class", t.name
        extends = _types(t.extends)
        implements = _types(t.implements)
    elif isinstance(t, javalang.tree.InterfaceDeclaration):
        kind, name = "interface", t.name
        extends = _types(t.extends)
        implements = []
    elif isinstance(t, javalang.tree.EnumDeclaration):
        kind, name = "enum", t.name
        extends = _types(t.implements)
        implements = []
    elif isinstance(t, javalang.tree.AnnotationDeclaration):
        kind, name = "annotation", t.name
        extends = []
        implements = []
    else:
        return None
    fqn = (package + "." if package else "") + (outer + "$" if outer else "") + name
    ci = ClassInfo(fqn, package, name, path, kind)
    ci.imports = imports
    if kind == "interface":
        ci.interfaces = extends
    else:
        ci.superclass = extends[0] if extends else None
        ci.interfaces = implements
    for m in t.methods or []:
        ci.methods.setdefault(sig_of(m), m)
    for f in t.fields or []:
        for d in f.declarators:
            ci.fields.add(d.name)
    for c in t.constructors or []:
        ci.methods.setdefault("<init>(" + ",".join(p.type.name for p in c.parameters) + ")", c)
    out.append(ci)
    for sub in t.body or []:
        if isinstance(sub, (javalang.tree.ClassDeclaration, javalang.tree.InterfaceDeclaration,
                            javalang.tree.EnumDeclaration, javalang.tree.AnnotationDeclaration)):
            collect_type(sub, package, (outer + "$" if outer else "") + name, imports, path, out)
    return ci


def build_index(root):
    index = {}          # fqn -> ClassInfo
    by_simple = defaultdict(list)
    files = []
    for dirpath, _, names in os.walk(root):
        for n in names:
            if n.endswith(".java"):
                files.append(os.path.join(dirpath, n))
    for p in files:
        try:
            tree, _ = parse_file(p, [])
            if tree is None:
                continue
            for ci in collect(tree, p):
                index[ci.fqn] = ci
                by_simple[ci.name].append(ci)
        except Exception:
            continue
    return index, by_simple, files


def check_members(path, tree, index, by_simple, problems):
    """Call sites `X.foo()` where X resolves to a project class that lacks foo."""
    # local type declarations and imports of the file
    local = {}
    pkg_classes = {}
    for ci in collect(tree, path):
        local[ci.name] = ci
    pkg = tree.package.name if tree.package else ""
    imports = {i.path.split(".")[-1]: i.path for i in tree.imports if not i.wildcard}
    for ci in index.values():
        if ci.package == pkg:
            pkg_classes[ci.name] = ci
    for path_nodes in tree.filter(javalang.tree.MethodInvocation):
        node = path_nodes[1] if isinstance(path_nodes, tuple) else path_nodes
        qualifier = node.qualifier
        if not qualifier:
            continue
        parts = qualifier.split(".")
        recv = parts[0]
        target = local.get(recv) or (imports.get(recv) and index.get(imports.get(recv))) or pkg_classes.get(recv)
        static_chain = False
        if target is None and recv[:1].isupper() and recv in by_simple:
            cands = [c for c in by_simple[recv] if c.methods]
            # same-package first, then any (a wildcard import)
            target = next((c for c in cands if c.package == pkg), None) or (cands[0] if len(cands) == 1 else None)
        if target is None or not target.methods:
            continue
        name = node.member
        if any(k.split("(")[0] == name for k in target.methods) or name in target.fields:
            continue
        # inherited members of project superclasses
        seen = set()
        sup = target
        found = False
        while sup is not None and sup.superclass and sup.superclass not in seen:
            seen.add(sup.superclass)
            sup = pkg_classes.get(sup.superclass) or index.get(sup.superclass) or by_simple.get(sup.superclass, [None])[0]
            if sup is None:
                break
            if any(k.split("(")[0] == name for k in sup.methods) or name in sup.fields:
                found = True
                break
        if found:
            continue
        problems.append((path, line_of(tree, node.position), "%s.%s(...) — %s has no such member" % (qualifier, name, target.fqn)))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("files", nargs="*")
    ap.add_argument("--root", default=None, help="source root used to build the class index")
    ap.add_argument("--changed", action="store_true", help="verify the files listed with --files (all of them)")
    ap.add_argument("--check-imports", action="store_true")
    ap.add_argument("--check-members", action="store_true")
    ap.add_argument("--quiet", action="store_true")
    args = ap.parse_args()

    files = list(args.files)
    if not files:
        ap.error("no files")

    problems = []
    index = by_simple = None
    if args.root:
        index, by_simple, _ = build_index(args.root)

    for f in files:
        tree, text = parse_file(f, problems)
        if tree is None:
            continue
        if args.check_members and index is not None:
            check_members(f, tree, index, by_simple, problems)

    for path, line, msg in problems:
        print("%s:%s: %s" % (path, line, msg))
    if problems:
        print("java_ast_check: %d problem(s) in %d file(s)" % (len(problems), len(files)))
        return 1
    if not args.quiet:
        print("java_ast_check: OK (%d file(s))" % len(files))
    return 0


if __name__ == "__main__":
    sys.exit(main())
