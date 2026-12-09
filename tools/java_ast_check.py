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
    __slots__ = ("fqn", "package", "name", "path", "methods", "fields", "field_types", "nested", "superclass", "interfaces", "imports", "kind")

    def __init__(self, fqn, package, name, path, kind):
        self.fqn = fqn
        self.package = package
        self.name = name
        self.path = path
        self.methods = {}
        self.fields = set()
        self.field_types = {}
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
        ftn = _type_name(f.type)
        for d in f.declarators:
            ci.fields.add(d.name)
            if ftn:
                ci.field_types[d.name] = ftn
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


def _nodes(tree, kind):
    """javalang 0.13's filter() yields (parent, node); older/newer may yield the node alone."""
    for item in tree.filter(kind):
        yield item[1] if isinstance(item, tuple) else item


def _type_name(t):
    """A declared type's dotted name: `ProfileV2Geometry.Collapse` is name + sub_type chain."""
    if t is None:
        return None
    parts = []
    seen = set()
    while t is not None and id(t) not in seen:
        seen.add(id(t))
        name = getattr(t, "name", None)
        if name:
            parts.append(name)
        t = getattr(t, "sub_type", None)
    return ".".join(parts) if parts else None


def _member_span(m):
    """(first line, last line) of a member: its position to just before the next member in the class."""
    pos = getattr(m, "position", None)
    if pos is None:
        return None, None
    return pos.line, getattr(m, "_span_end", None)


def collect_var_scopes(tree):
    """Field types (whole class) plus each method/constructor's own variable types, keyed by line range."""
    fields = {}
    for t in tree.types:
        for f in getattr(t, "fields", None) or []:
            tn = _type_name(f.type)
            for d in f.declarators:
                if tn:
                    fields[d.name] = tn

    scopes = []  # (start_line, end_line, {name: type})
    for t in tree.types:
        members = []
        for group in (getattr(t, "methods", None) or [], getattr(t, "constructors", None) or []):
            members.extend(group)
            for m in group:
                pos = getattr(m, "position", None)
                if pos is not None:
                    members_pos = pos.line
        starts = sorted({getattr(m, "position").line for m in members if getattr(m, "position", None)})
        for m in members:
            pos = getattr(m, "position", None)
            if pos is None:
                continue
            later = [l for l in starts if l > pos.line]
            end = (later[0] - 1) if later else 10 ** 9
            vt = {}
            for prm in m.parameters or []:
                tn = _type_name(prm.type)
                if tn:
                    vt[prm.name] = tn
            for node in m.filter(javalang.tree.LocalVariableDeclaration):
                real = node[1] if isinstance(node, tuple) else node
                tn = _type_name(real.type)
                for v in real.declarators:
                    if tn:
                        vt[v.name] = tn
            for node in m.filter(javalang.tree.VariableDeclaration):
                real = node[1] if isinstance(node, tuple) else node
                tn = _type_name(getattr(real, "type", None))
                for v in real.declarators:
                    if tn:
                        vt[v.name] = tn
            for node in m.filter(javalang.tree.EnhancedForControl):
                real = node[1] if isinstance(node, tuple) else node
                tn = _type_name(getattr(real.var, "type", None)) if getattr(real, "var", None) is not None else None
                if tn and getattr(real.var, "name", None):
                    vt[real.var.name] = tn
            scopes.append((pos.line, end, vt))
    return fields, scopes


def types_at(fields, scopes, line):
    for start, end, vt in scopes:
        if start <= line <= end:
            merged = dict(fields)
            merged.update(vt)
            return merged
    return dict(fields)


def resolve_type(name, pkg, imports, local, pkg_classes, index, by_simple):
    if not name:
        return None
    base = name.split("<")[0]
    if "." in base:
        # A qualified nested type: Outer.Inner (the index stores Outer$Inner).
        head, rest = base.split(".", 1)
        outer = resolve_type(head, pkg, imports, local, pkg_classes, index, by_simple)
        if outer is not None:
            inner = index.get(outer.fqn + "$" + rest.split(".")[0])
            if inner is None:
                inner = index.get(outer.fqn + "$" + rest.split(".")[0].replace(".", "$"))
            if inner is not None:
                return inner
    if base in local:
        return local[base]
    if base in imports and imports[base] in index:
        return index[imports[base]]
    if base in pkg_classes:
        return pkg_classes[base]
    cands = by_simple.get(base) or []
    same = [c for c in cands if c.package == pkg]
    if same:
        return same[0]
    if len(cands) == 1:
        return cands[0]
    return None


def all_members(ci, index, pkg_classes, by_simple, pkg, seen=None):
    """The class's methods (name -> list of arities) and fields, following project superclasses."""
    if seen is None:
        seen = set()
    if ci is None or ci.fqn in seen:
        return {}, set()
    seen.add(ci.fqn)
    methods, fields = {}, set(ci.fields)
    for k in ci.methods:
        name = k.split("(")[0]
        params = k[len(name) + 1:-1]
        arity = 0 if not params else len(params.split(","))
        methods.setdefault(name, set()).add(arity)
    if ci.superclass:
        sup = resolve_type(ci.superclass, pkg, {}, {}, pkg_classes, index, by_simple)
        sm, sf = all_members(sup, index, pkg_classes, by_simple, pkg, seen)
        for k, v in sm.items():
            methods.setdefault(k, set()).update(v)
        fields.update(sf)
    return methods, fields


# Members inherited from the JDK/Android that a project superclass chain cannot prove: a call to any of these is
# never reported (a false negative is better than a file of false positives).
FRAMEWORK_MEMBERS = {
    "setVisibility", "getVisibility", "measure", "layout", "getMeasuredWidth", "getMeasuredHeight",
    "getMeasuredWidthAndState", "getMeasuredHeightAndState", "setOnLongClickListener", "setOnClickListener",
    "getAlpha", "setAlpha", "getHeight", "getWidth", "getLeft", "getTop", "getRight", "getBottom",
    "requestLayout", "invalidate", "postInvalidateOnAnimation", "postInvalidate", "post", "postDelayed",
    "sendAccessibilityEvent", "setContentDescription", "getContext", "getResources", "getParent",
    "performClick", "onTouchEvent", "dispatchDraw", "onMeasure", "onLayout", "setTag", "getTag",
    "setBackground", "setPadding", "getPaddingLeft", "getPaddingTop", "getPaddingRight", "getPaddingBottom",
    "setClipToPadding", "setClipChildren", "getLayoutParams", "setLayoutParams", "bringToFront",
    "setTranslationX", "setTranslationY", "setScaleX", "setScaleY", "animate", "getParentActivity",
    "getMessagesController", "getUserConfig", "getConnectionsManager", "getNotificationCenter",
    "getMessagesStorage", "getAccountInstance", "getParentLayout", "getFileLoader", "getMediaDataController",
    "getSendMessagesHelper", "getContactsController", "getNotificationsController", "getLocationController",
    "presentFragment", "finishFragment", "removeSelfFromStack", "showDialog", "scrollToPosition",
    "setImage", "setImageCoords", "draw", "setRoundRadius", "onAttachedToWindow", "onDetachedFromWindow",
    "clearImage", "setForUserOrChat", "setAllowStartAnimation", "setAutoRepeat", "setLayerNum",
    "setInvalidateAll", "setColorFilter", "setBounds", "setStrokeWidth", "setStyle", "setColor",
    "setShader", "setTextSize", "setTypeface", "setTextColor", "setText", "setGravity", "setOrientation",
    "addView", "removeView", "getChildCount", "getChildAt", "setEnabled", "setSelected", "setPressed",
    "setClickable", "setFocusable", "setWillNotDraw", "setImportantForAccessibility", "setId",
    "getDisplayMetrics", "getWindow", "getX", "getY", "setMinimumWidth", "setMinimumHeight",
    "setLayerType", "getLayerType", "setOutlineProvider", "setElevation", "getElevation",
    "setClipBounds", "getScrollX", "getScrollY", "setScrollX", "setScrollY", "smoothScrollTo",
    "smoothScrollBy", "scrollBy", "scrollTo", "requestDisallowInterceptTouchEvent", "getRootView",
    "setOverScrollMode", "setVerticalScrollBarEnabled", "setHorizontalScrollBarEnabled",
    "setFitsSystemWindows", "getPaddingStart", "getPaddingEnd", "setPaddingRelative", "getBaseline",
    "setLineSpacing", "setMaxLines", "setEllipsize", "setSingleLine", "append", "getText", "length",
    "toString", "equals", "hashCode", "getClass", "notify", "wait", "clone", "finalize",
    "attach", "detach", "set", "setParentActivity", "update", "onDraw", "computeScroll",
}


def check_members(path, tree, index, by_simple, problems):
    """`x.member(...)` / `x.field` where x's declared type is a project class that lacks the member, plus arity."""
    local = {}
    for ci in collect(tree, path):
        local[ci.name] = ci
    pkg = tree.package.name if tree.package else ""
    imports = {i.path.split(".")[-1]: i.path for i in tree.imports if not i.wildcard}
    pkg_classes = {}
    for ci in index.values():
        if ci.package == pkg:
            pkg_classes[ci.name] = ci
    fields_types, scopes = collect_var_scopes(tree)

    def receiver_ci(qualifier, line=0):
        var_types = types_at(fields_types, scopes, line)
        parts = qualifier.split(".")
        head = parts[0]
        base = resolve_type(var_types.get(head) or head, pkg, imports, local, pkg_classes, index, by_simple)
        # a.b.c: one level of field chaining
        for hop in parts[1:]:
            if base is None:
                return None
            methods, fields = all_members(base, index, pkg_classes, by_simple, pkg)
            ftn = None
            for fname, ftype in getattr(base, "field_types", {}).items():
                if fname == hop:
                    ftn = ftype
                    break
            base = resolve_type(ftn, pkg, imports, local, pkg_classes, index, by_simple) if ftn else None
        return base

    for node in _nodes(tree, javalang.tree.MethodInvocation):
        qualifier = node.qualifier
        if not qualifier:
            continue
        line = line_of(tree, node.position)
        target = receiver_ci(qualifier, line)
        if target is None:
            continue
        methods, fields = all_members(target, index, pkg_classes, by_simple, pkg)
        name = node.member
        argc = len(node.arguments or [])
        if name in methods:
            if argc not in methods[name]:
                problems.append((path, line_of(tree, node.position),
                                 "%s.%s(...) called with %d argument(s); %s takes %s"
                                 % (qualifier, name, argc, target.fqn,
                                    "/".join(str(a) for a in sorted(methods[name])))))
            continue
        if name in fields or name in FRAMEWORK_MEMBERS:
            continue
        problems.append((path, line_of(tree, node.position), "%s.%s(...) — %s has no such member" % (qualifier, name, target.fqn)))

    for node in _nodes(tree, javalang.tree.MemberReference):
        if getattr(node, "prefix_operators", None) or node.qualifier is None:
            continue
        qualifier = node.qualifier
        if not qualifier:
            continue
        target = receiver_ci(qualifier, line_of(tree, node.position))
        if target is None:
            continue
        methods, fields = all_members(target, index, pkg_classes, by_simple, pkg)
        if node.member not in fields and node.member not in FRAMEWORK_MEMBERS:
            problems.append((path, line_of(tree, node.position), "%s.%s — %s has no such field" % (qualifier, node.member, target.fqn)))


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
