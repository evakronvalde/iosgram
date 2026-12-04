#!/usr/bin/env python3
"""
Evaluates the Telegram iOS default theme builders (Swift) into flat JSON token tables — exactly the themes iOS
constructs at runtime for a fresh install.

Source of truth: submodules/TelegramPresentationData/Sources/
  dayClassic  = makeDefaultDayPresentationTheme(day: false)            iOS default day theme
                (PresentationThemeSettings.defaultSettings: theme .builtin(.dayClassic))
  day         = makeDefaultDayPresentationTheme(day: true)             "Day"
  night       = customizeDefaultDarkPresentationTheme(makeDefaultDarkPresentationTheme(), editing: true,
                accentColor: 0x3e88f7, bubbleColors: [])                 iOS default night theme
                (automaticThemeSwitchSetting.theme = .builtin(.night); PresentationData.swift: a nil accent for
                .night becomes PresentationThemeAccentColor(baseColor: .blue) -> colorFor(.night) = 0x3e88f7;
                makePresentationTheme -> customizePresentationTheme(editing: true))
  nightBase   = makeDefaultDarkPresentationTheme() without customisation (reference only)
  nightTinted = makeDefaultDarkTintedPresentationTheme()               "Tinted" (best effort)
  For dayClassic/day/nightTinted customizePresentationTheme() returns the theme unchanged when there is no accent,
  bubble colours, background colours or wallpaper (MakePresentationTheme.swift), so the base builder is final.

The interpreter implements the Swift subset these builders use: block scopes, let/var, `if` with comma-separated
conditions and `if let` bindings, ternaries, ??, optional chaining, constructor calls with labelled args,
`withUpdated(...)` (nil keeps the old value), UIColor initialisers and the colour helpers of
Display/Source/UIKitUtils.swift (withAlphaComponent, withMultipliedAlpha, blitOver, mixedWith,
withMultiplied(hue:saturation:brightness:), withMultipliedBrightnessBy, lightness, hsb, brightness, saturation).
Anything it cannot evaluate is reported and kept as {"__unresolved": "..."}; nothing is silently dropped.

Usage: extract_ios_theme.py <ios_repo> <out_dir>
"""
import colorsys
import json
import math
import os
import re
import sys


# ------------------------------------------------------------------------------------------- colors
class Color:
    __slots__ = ("r", "g", "b", "a")

    def __init__(self, r, g, b, a=1.0):
        self.r, self.g, self.b, self.a = float(r), float(g), float(b), float(a)

    @staticmethod
    def rgb(v, a=1.0):
        v = int(v) & 0xffffff
        return Color(((v >> 16) & 255) / 255, ((v >> 8) & 255) / 255, (v & 255) / 255, a)

    @staticmethod
    def argb(v):
        v = int(v) & 0xffffffff
        return Color(((v >> 16) & 255) / 255, ((v >> 8) & 255) / 255, (v & 255) / 255, ((v >> 24) & 255) / 255)

    def hex(self):
        c = lambda x: max(0, min(255, int(round(x * 255))))
        return "#%02X%02X%02X%02X" % (c(self.a), c(self.r), c(self.g), c(self.b))  # Android ARGB

    def rgb_int(self):
        c = lambda x: max(0, min(255, int(x * 255)))  # UIColor.rgb truncates (UInt32(r * 255.0))
        return (c(self.r) << 16) | (c(self.g) << 8) | c(self.b)

    def hsb(self):
        return list(colorsys.rgb_to_hsv(self.r, self.g, self.b))

    def lightness(self):
        return 0.2126 * self.r + 0.7152 * self.g + 0.0722 * self.b

    def with_alpha(self, a):
        return Color(self.r, self.g, self.b, a)

    def mul_alpha(self, a):
        return Color(self.r, self.g, self.b, self.a * a)

    def blit_over(self, o, alpha):
        alpha = min(1, max(0, alpha))
        ra = max(0, min(1, alpha * self.a))
        k = 1 - ra
        return Color(self.r * ra + o.r * k, self.g * ra + o.g * k, self.b * ra + o.b * k, 1.0)

    def mixed_with(self, o, alpha):
        alpha = min(1, max(0, alpha))
        k = 1 - alpha
        return Color(self.r * k + o.r * alpha, self.g * k + o.g * alpha, self.b * k + o.b * alpha, self.a * k + o.a * alpha)

    def mul_hsb(self, h, s, b):
        hh, ss, vv = self.hsb()
        r, g, bb = colorsys.hsv_to_rgb(max(0, min(1, hh * h)), max(0, min(1, ss * s)), max(0, min(1, vv * b)))
        return Color(r, g, bb, self.a)

    def mul_brightness(self, f):
        hh, ss, vv = self.hsb()
        r, g, b = colorsys.hsv_to_rgb(hh, ss, max(0, min(1, vv * f)))
        return Color(r, g, b, self.a)

    def __eq__(self, o):
        return isinstance(o, Color) and self.hex() == o.hex()

    def __hash__(self):
        return hash(self.hex())


NAMED = {
    "clear": Color(0, 0, 0, 0), "white": Color(1, 1, 1), "black": Color(0, 0, 0),
    "red": Color(1, 0, 0), "green": Color(0, 1, 0), "blue": Color(0, 0, 1),
    "gray": Color(.5, .5, .5), "lightGray": Color(2 / 3, 2 / 3, 2 / 3), "darkGray": Color(1 / 3, 1 / 3, 1 / 3),
}


class Unresolved:
    def __init__(self, src):
        self.src = src

    def __repr__(self):
        return "Unresolved(%s)" % self.src


class Obj(dict):
    pass


UICOLOR_INIT_RGB = object()


# ---------------------------------------------------------------------------------------- tokenizer
TOK = re.compile(r"""
    (?P<ws>[ \t\r]+|//[^\n]*|/\*.*?\*/)
  | (?P<nl>\n)
  | (?P<num>0x[0-9a-fA-F]+|\d+\.\d+|\d+)
  | (?P<str>"(?:[^"\\]|\\.)*")
  | (?P<id>\$?[A-Za-z_][A-Za-z0-9_]*|\$\d+)
  | (?P<op>\?\?|==|!=|<=|>=|&&|\|\||->|\\\.|\.\.\.|\.\.<|[-+*/(){}\[\],:.?!=<>&|;])
  | (?P<other>.)
""", re.S | re.X)


def tokenize(s):
    out, pos = [], 0
    while pos < len(s):
        m = TOK.match(s, pos)
        if not m:
            raise SyntaxError("bad char %r at %d: %r" % (s[pos], pos, s[pos:pos + 40]))
        pos = m.end()
        k = m.lastgroup
        if k == "ws":
            continue
        out.append((k, m.group(), m.start()))
    out.append(("eof", "", len(s)))
    return out


# --------------------------------------------------------------------------------------------- scope
class Scope:
    def __init__(self, parent=None, values=None):
        self.parent = parent
        self.vars = dict(values or {})

    def lookup(self, name):
        s = self
        while s is not None:
            if name in s.vars:
                return True, s.vars[name]
            s = s.parent
        return False, None

    def declare(self, name, value):
        self.vars[name] = value

    def assign(self, name, value):
        s = self
        while s is not None:
            if name in s.vars:
                s.vars[name] = value
                return
            s = s.parent
        self.vars[name] = value


# -------------------------------------------------------------------------------------- interpreter
class Interp:
    def __init__(self, source, notes):
        self.src = source
        self.t = tokenize(source)
        self.i = 0
        self.notes = notes
        self.stop_brace = False

    # token helpers ------------------------------------------------------------------------------
    def skip_nl(self):
        while self.t[self.i][0] == "nl":
            self.i += 1

    def peek(self, nl=True):
        j = self.i
        if nl:
            while self.t[j][0] == "nl":
                j += 1
        return self.t[j]

    def next(self, nl=True):
        if nl:
            self.skip_nl()
        tok = self.t[self.i]
        self.i += 1
        return tok

    def accept(self, val, nl=True):
        if self.peek(nl)[1] == val:
            self.next(nl)
            return True
        return False

    def expect(self, val):
        tok = self.next()
        if tok[1] != val:
            raise SyntaxError("expected %r got %r near: %s" % (val, tok[1], self.ctx(tok)))
        return tok

    def ctx(self, tok):
        return self.src[max(0, tok[2] - 80):tok[2] + 80].replace("\n", " ")

    def adjacent(self):
        prev, cur = self.t[self.i - 1], self.t[self.i]
        return prev[0] != "nl" and cur[0] != "nl" and prev[2] + len(prev[1]) == cur[2]

    def note(self, msg, tok=None):
        self.notes.append(msg + ((" @ " + self.ctx(tok)[60:140]) if tok else ""))

    # statements ---------------------------------------------------------------------------------
    def run_block(self, scope):
        """Runs statements until '}' or eof. Returns ('ret', value) on return."""
        while True:
            tok = self.peek()
            if tok[0] == "eof" or tok[1] == "}":
                return None
            r = self.statement(scope)
            if r is not None:
                return r

    def braced(self, scope, run):
        self.expect("{")
        if run:
            r = self.run_block(Scope(scope))
            self.expect("}")
            return r
        depth = 1
        while depth:
            tok = self.next()
            if tok[1] == "{":
                depth += 1
            elif tok[1] == "}":
                depth -= 1
            elif tok[0] == "eof":
                raise SyntaxError("unbalanced braces")
        return None

    def statement(self, scope):
        tok = self.next()
        v = tok[1]
        if v == ";":
            return None
        if v in ("let", "var"):
            if self.peek()[1] == "(":
                # tuple destructuring
                self.next()
                names = []
                while not self.accept(")"):
                    names.append(self.next()[1])
                    self.accept(",")
                self.expect("=")
                val = self.expr(scope)
                for n, name in enumerate(names):
                    scope.declare(name, val[n] if isinstance(val, list) and n < len(val) else Unresolved("tuple"))
                return None
            name = self.next()[1]
            if self.accept(":", False):
                self.skip_type()
            if self.accept("=", False):
                scope.declare(name, self.expr(scope))
            else:
                scope.declare(name, None)
            return None
        if v == "return":
            if self.peek(False)[0] in ("nl",) or self.peek(False)[1] == "}":
                return ("ret", None)
            return ("ret", self.expr(scope))
        if v == "if":
            return self.if_statement(scope, tok)
        if v in ("for", "while", "switch", "guard", "do"):
            self.note("unsupported statement '%s' skipped" % v, tok)
            # skip header until '{' then the block
            while self.peek()[1] != "{":
                self.next()
            self.braced(scope, False)
            if v == "guard":
                pass
            return None
        if tok[0] == "id":
            # assignment `name = expr` / `name.member = expr`
            j = self.i
            if self.t[j][1] == "=":
                self.i += 1
                scope.assign(v, self.expr(scope))
                return None
            self.i -= 1
            self.expr(scope)
            if self.peek(False)[1] == "=":
                self.next(False)
                self.expr(scope)
                self.note("member assignment ignored", tok)
            return None
        raise SyntaxError("unsupported statement %r near: %s" % (v, self.ctx(tok)))

    def if_statement(self, scope, tok):
        inner = Scope(scope)
        cond = self.conditions(inner, tok)
        r = None
        taken = False
        if cond is None:
            self.note("unknown if-condition -> else branch", tok)
            cond = False
        if cond:
            self.expect("{")
            r = self.run_block(inner)
            self.expect("}")
            taken = True
        else:
            self.braced(scope, False)
        while self.accept("else"):
            if self.accept("if"):
                inner2 = Scope(scope)
                c2 = self.conditions(inner2, tok) if not taken else None
                if not taken and c2:
                    self.expect("{")
                    r = self.run_block(inner2) or r
                    self.expect("}")
                    taken = True
                else:
                    if not taken and c2 is None:
                        self.note("unknown else-if condition -> skipped", tok)
                    self.braced(scope, False)
            else:
                if not taken:
                    r = self.braced(scope, True) or r
                else:
                    self.braced(scope, False)
                break
        return r

    def conditions(self, scope, tok):
        result = True
        while True:
            if self.peek()[1] in ("let", "var"):
                self.next()
                if self.peek()[1] == "(":
                    self.next()
                    names = []
                    while not self.accept(")"):
                        names.append(self.next()[1])
                        self.accept(",")
                    self.expect("=")
                    val = self.expr(scope, stop_brace=True)
                    ok = val is not None and not isinstance(val, Unresolved)
                    for n, name in enumerate(names):
                        scope.declare(name, val[n] if ok and isinstance(val, list) else None)
                else:
                    name = self.next()[1]
                    if self.accept(":"):
                        self.skip_type()
                    if self.accept("="):
                        val = self.expr(scope, stop_brace=True)
                    else:
                        val = scope.lookup(name)[1]
                    if isinstance(val, Unresolved):
                        ok = None
                    else:
                        ok = val is not None
                    scope.declare(name, val)
            elif self.peek()[1] == "case":
                # pattern matching is not supported
                while self.peek()[1] not in ("{", ","):
                    self.next()
                ok = None
            else:
                e = self.expr(scope, stop_brace=True)
                ok = e if isinstance(e, bool) else None
            if ok is None:
                result = None if result is not False else False
            elif ok is False:
                result = False
            if not self.accept(","):
                return result

    def skip_type(self):
        depth = 0
        while True:
            tok = self.peek(False)
            if tok[1] in ("[", "(", "<"):
                depth += 1
            elif tok[1] in ("]", ")", ">"):
                depth -= 1
            elif depth == 0 and (tok[1] in ("=", "{", ",") or tok[0] in ("nl", "eof")):
                return
            self.next(False)

    # expressions --------------------------------------------------------------------------------
    def expr(self, scope, stop_brace=False):
        saved = self.stop_brace
        self.stop_brace = stop_brace
        try:
            c = self.nil_coalesce(scope)
            if self.peek()[1] == "?" and not self.adjacent():
                self.next()
                a = self.expr(scope, stop_brace)
                self.expect(":")
                b = self.expr(scope, stop_brace)
                if isinstance(c, bool):
                    return a if c else b
                return Unresolved("ternary on %r" % (c,))
            return c
        finally:
            self.stop_brace = saved

    def nil_coalesce(self, scope):
        a = self.logic_or(scope)
        while self.accept("??"):
            b = self.logic_or(scope)
            if a is None:
                a = b
        return a

    def logic_or(self, scope):
        a = self.logic_and(scope)
        while self.accept("||"):
            b = self.logic_and(scope)
            a = (a or b) if isinstance(a, bool) and isinstance(b, bool) else (True if a is True or b is True else Unresolved("||"))
        return a

    def logic_and(self, scope):
        a = self.comparison(scope)
        while self.accept("&&"):
            b = self.comparison(scope)
            a = (a and b) if isinstance(a, bool) and isinstance(b, bool) else (False if a is False or b is False else Unresolved("&&"))
        return a

    def comparison(self, scope):
        a = self.additive(scope)
        tok = self.peek(False)
        if tok[1] in ("==", "!=", "<", ">", "<=", ">="):
            op = self.next()[1]
            b = self.additive(scope)
            if isinstance(a, Unresolved) or isinstance(b, Unresolved):
                return Unresolved("cmp")
            try:
                return {"==": lambda: a == b, "!=": lambda: a != b, "<": lambda: a < b, ">": lambda: a > b,
                        "<=": lambda: a <= b, ">=": lambda: a >= b}[op]()
            except TypeError:
                return Unresolved("cmp")
        return a

    def additive(self, scope):
        a = self.multiplicative(scope)
        while self.peek(False)[1] in ("+", "-"):
            op = self.next()[1]
            b = self.multiplicative(scope)
            if isinstance(a, (int, float)) and isinstance(b, (int, float)) and not isinstance(a, bool):
                a = a + b if op == "+" else a - b
            else:
                a = Unresolved("arith")
        return a

    def multiplicative(self, scope):
        a = self.unary(scope)
        while self.peek(False)[1] in ("*", "/"):
            op = self.next()[1]
            b = self.unary(scope)
            if isinstance(a, (int, float)) and isinstance(b, (int, float)):
                a = a * b if op == "*" else a / b
            else:
                a = Unresolved("arith")
        return a

    def unary(self, scope):
        if self.accept("!"):
            v = self.unary(scope)
            return (not v) if isinstance(v, bool) else Unresolved("!")
        if self.accept("-"):
            v = self.unary(scope)
            return -v if isinstance(v, (int, float)) else Unresolved("-")
        return self.postfix(scope, self.primary(scope))

    def args(self, scope):
        pos, lab = [], {}
        self.expect("(")
        while True:
            if self.accept(")"):
                return pos, lab
            self.skip_nl()
            label = None
            if self.t[self.i][0] == "id" and self.t[self.i + 1][1] == ":":
                label = self.t[self.i][1]
                self.i += 2
                if self.peek()[1] in (")", ","):  # label without value: `init(rgb:)`
                    pos.append(label + ":")
                    self.accept(",")
                    continue
            v = self.expr(scope)
            if label:
                lab[label] = v
            else:
                pos.append(v)
            if not self.accept(","):
                self.expect(")")
                return pos, lab

    def closure(self):
        self.expect("{")
        depth = 1
        start = self.i
        while depth:
            tok = self.next()
            if tok[1] == "{":
                depth += 1
            elif tok[1] == "}":
                depth -= 1
        return Unresolved("closure")

    def primary(self, scope):
        tok = self.next()
        k, v = tok[0], tok[1]
        if k == "num":
            return int(v, 16) if v.startswith("0x") else (float(v) if "." in v else int(v))
        if k == "str":
            return json.loads(v)
        if v == "(":
            e = self.expr(scope)
            if self.accept(","):
                items = [e]
                while True:
                    items.append(self.expr(scope))
                    if not self.accept(","):
                        break
                self.expect(")")
                return items
            self.expect(")")
            return e
        if v == "[":
            items = []
            while not self.accept("]"):
                items.append(self.expr(scope))
                if self.accept(":"):
                    self.expr(scope)
                self.accept(",")
            return items
        if v == ".":
            name = self.next()[1]
            if name in NAMED:
                return NAMED[name]
            if self.peek(False)[1] == "(" and self.adjacent():
                pos, lab = self.args(scope)
                o = Obj(lab)
                o["__case"] = name
                if pos:
                    o["__args"] = pos
                return o
            return "." + name
        if v == "\\.":
            return Unresolved("keypath " + self.next()[1])
        if k == "id":
            if v in ("true", "false"):
                return v == "true"
            if v == "nil":
                return None
            if v == "self":
                return Unresolved("self")
            if v in ("UIColor", "CGFloat", "Int32", "Int", "UInt32", "Double", "Float", "Int64"):
                if self.peek(False)[1] == "(" and self.adjacent():
                    pos, lab = self.args(scope)
                    return self.builtin_call(v, pos, lab)
                if self.peek(False)[1] == ".":
                    self.next(False)
                    name = self.next()[1]
                    if name in NAMED:
                        return NAMED[name]
                    if name == "init" and self.peek(False)[1] == "(":
                        pos, _ = self.args(scope)
                        return UICOLOR_INIT_RGB if pos == ["rgb:"] else Unresolved("init")
                    return Unresolved(v + "." + name)
                return Unresolved(v)
            if v in ("max", "min", "abs", "floor", "ceil", "round", "sqrt", "pow") and self.peek(False)[1] == "(":
                pos, _ = self.args(scope)
                if any(not isinstance(p, (int, float)) for p in pos):
                    return Unresolved(v)
                return {"max": max, "min": min, "abs": abs, "floor": math.floor, "ceil": math.ceil,
                        "round": round, "sqrt": math.sqrt, "pow": pow}[v](*pos)
            if self.peek(False)[1] == "(" and self.adjacent():
                pos, lab = self.args(scope)
                found, fn = scope.lookup(v)
                if found and callable(fn):
                    return fn(*pos, **lab)
                o = Obj(lab)
                o["__type"] = v
                if pos:
                    o["__args"] = pos
                return o
            found, val = scope.lookup(v)
            if found:
                return val
            return Unresolved(v)
        raise SyntaxError("unexpected %r near: %s" % (v, self.ctx(tok)))

    def builtin_call(self, typ, pos, lab):
        if typ == "UIColor":
            if "rgb" in lab:
                return Color.rgb(lab["rgb"], lab.get("alpha", 1.0))
            if "argb" in lab:
                return Color.argb(lab["argb"])
            if "white" in lab:
                w = lab["white"]
                return Color(w, w, w, lab.get("alpha", 1.0))
            if "red" in lab:
                return Color(lab["red"], lab["green"], lab["blue"], lab.get("alpha", 1.0))
            if "hue" in lab:
                r, g, b = colorsys.hsv_to_rgb(lab["hue"] % 1.0 if lab["hue"] != 1.0 else 1.0, lab["saturation"], lab["brightness"])
                return Color(r, g, b, lab.get("alpha", 1.0))
            return Unresolved("UIColor(%s)" % list(lab))
        if pos and isinstance(pos[0], (int, float)):
            return int(pos[0]) if typ.startswith(("Int", "UInt")) else float(pos[0])
        return pos[0] if pos else Unresolved(typ)

    def postfix(self, scope, val):
        while True:
            tok = self.peek(False)
            nxt = self.peek(True)
            if tok[1] == "." or (tok[0] == "nl" and nxt[1] == "." ):
                self.skip_nl()
                self.next(False)
                name_tok = self.next()
                name = name_tok[1]
                if self.peek(False)[1] == "(" and self.adjacent():
                    pos, lab = self.args(scope)
                    val = self.method(val, name, pos, lab, name_tok)
                elif self.peek(False)[1] == "{" and not self.stop_brace:
                    self.closure()
                    val = None if val is None else Unresolved("%s { closure }" % name)
                else:
                    val = self.member(val, name)
            elif tok[1] == "?" and self.adjacent() and self.t[self.i + 1][1] in (".", "["):
                self.next(False)
                if val is None:
                    # optional chaining on nil: consume the rest of the chain, result is nil
                    self.postfix(scope, Unresolved("nil-chain"))
                    return None
            elif tok[1] == "[" and self.adjacent():
                self.next(False)
                idx = self.expr(scope)
                self.expect("]")
                if isinstance(val, list) and isinstance(idx, int) and -len(val) <= idx < len(val):
                    val = val[idx]
                else:
                    val = Unresolved("subscript")
            elif tok[1] == "!" and self.adjacent():
                self.next(False)
            elif tok[1] == "{" and not self.stop_brace and self.adjacent() is False and isinstance(val, Unresolved):
                return val
            else:
                return val

    def member(self, val, name):
        if val is None:
            return None
        if isinstance(val, Color):
            if name == "rgb":
                return val.rgb_int()
            if name == "argb":
                return (int(round(val.a * 255)) << 24) | val.rgb_int()
            if name == "alpha":
                return val.a
            if name == "lightness":
                return val.lightness()
            if name == "hsb":
                return val.hsb()
            if name == "brightness":
                return val.hsb()[2]
            if name == "saturation":
                return val.hsb()[1]
            if name == "hue":
                return val.hsb()[0]
        if isinstance(val, list):
            if name.isdigit():
                return val[int(name)]
            if name == "isEmpty":
                return len(val) == 0
            if name == "count":
                return len(val)
            if name == "first":
                return val[0] if val else None
            if name == "last":
                return val[-1] if val else None
        if isinstance(val, float) and name == "isZero":
            return val == 0
        if isinstance(val, dict) and name in val:
            return val[name]
        if isinstance(val, Unresolved):
            return Unresolved(val.src + "." + name)
        return Unresolved("%s.%s" % (type(val).__name__, name))

    def method(self, val, name, pos, lab, tok):
        if val is None:
            return None
        if isinstance(val, Color):
            if name == "withAlphaComponent":
                return val.with_alpha(pos[0])
            if name == "withMultipliedAlpha":
                return val.mul_alpha(pos[0])
            if name == "blitOver":
                return val.blit_over(pos[0], lab["alpha"])
            if name == "mixedWith":
                return val.mixed_with(pos[0], lab["alpha"])
            if name == "withMultiplied":
                return val.mul_hsb(lab["hue"], lab["saturation"], lab["brightness"])
            if name == "withMultipliedBrightnessBy":
                return val.mul_brightness(pos[0])
        if isinstance(val, list):
            if name == "reversed":
                return list(reversed(val))
            if name == "map" and pos and pos[0] is UICOLOR_INIT_RGB:
                return [Color.rgb(x) if isinstance(x, int) else x for x in val]
        if isinstance(val, dict) and name == "withUpdated":
            o = Obj(val)
            for k, v in lab.items():
                if v is None:
                    continue
                if isinstance(v, Unresolved):
                    self.note("withUpdated(%s:) unresolved (%s) -> kept previous value" % (k, v.src), tok)
                    continue
                o[k] = v
            return o
        if isinstance(val, Unresolved) and name[:1].isupper():
            o = Obj(lab)
            o["__type"] = name
            if pos:
                o["__args"] = pos
            return o
        return Unresolved("%s.%s()" % (type(val).__name__, name))


# --------------------------------------------------------------------------------------- extraction
def function_source(src, name):
    m = re.search(r"func\s+" + re.escape(name) + r"\s*\(", src)
    if not m:
        raise KeyError(name)
    i, depth = m.end() - 1, 0
    params_start = i + 1
    while True:
        c = src[i]
        if c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                break
        i += 1
    params = src[params_start:i]
    i = src.index("{", i)
    start, depth = i + 1, 0
    while True:
        c = src[i]
        if c == "{":
            depth += 1
        elif c == "}":
            depth -= 1
            if depth == 0:
                return params, src[start:i]
        i += 1


def param_defaults(params, notes, globals_scope):
    """Parses `label name: Type = default` lists -> {name: default value (evaluated) or None}."""
    out = {}
    depth, cur, parts = 0, "", []
    for ch in params:
        if ch in "([<":
            depth += 1
        elif ch in ")]>":
            depth -= 1
        if ch == "," and depth == 0:
            parts.append(cur)
            cur = ""
        else:
            cur += ch
    if cur.strip():
        parts.append(cur)
    labels = {}
    for p in parts:
        head, _, default = p.partition("=")
        names = head.split(":")[0].split()
        label, name = (names[0], names[-1]) if names else (None, None)
        val = None
        if default.strip():
            it = Interp(default.strip(), notes)
            try:
                val = it.expr(Scope(globals_scope))
            except Exception:
                val = None
        out[name] = val
        labels[label] = name
    return out, labels


class Program:
    def __init__(self, files):
        self.src = "\n".join(open(f, encoding="utf-8").read() for f in files)
        self.notes = []
        self.globals = Scope(None, {})
        g = self.globals
        g.declare("defaultBuiltinWallpaper", lambda *a, **k: Unresolved("defaultBuiltinWallpaper(...)"))
        g.declare("PresentationThemeReference", lambda *a, **k: None)
        # top-level `let x = ...` constants (colours, gradient arrays) – may span several lines
        for m in re.finditer(r"^(?:public |private |fileprivate )?let\s+(\w+)\s*(?::\s*[\w\[\]?]+)?\s*=\s*", self.src, re.M):
            name = m.group(1)
            it = Interp(self.src[m.end():m.end() + 4000], [])
            try:
                val = it.expr(g)
                if not isinstance(val, Unresolved) and not (isinstance(val, Obj) and "__type" in val and val["__type"].startswith("make")):
                    g.declare(name, val)
            except Exception:
                pass

    def call(self, func, **args):
        params, body = function_source(self.src, func)
        defaults, labels = param_defaults(params, self.notes, self.globals)
        values = dict(defaults)
        for k, v in args.items():
            values[labels.get(k, k)] = v
        scope = Scope(self.globals, values)
        it = Interp(body, self.notes)
        r = it.run_block(scope)
        if not r:
            raise RuntimeError("no return in " + func)
        return r[1]


def flatten(v, prefix, out, unresolved):
    if isinstance(v, Color):
        out[prefix] = v.hex()
    elif isinstance(v, dict):
        if "__case" in v and len(v) == 1:
            out[prefix] = "." + v["__case"]
            return
        for k, x in v.items():
            if k in ("__type", "__case"):
                continue
            flatten(x, prefix + "." + k if prefix else k, out, unresolved)
    elif isinstance(v, list):
        if v and all(isinstance(x, Color) for x in v):
            out[prefix] = [x.hex() for x in v]
        else:
            for n, x in enumerate(v):
                flatten(x, "%s[%d]" % (prefix, n), out, unresolved)
    elif isinstance(v, Unresolved):
        out[prefix] = {"__unresolved": v.src}
        unresolved.append(prefix)
    elif v is None or isinstance(v, (bool, int, float, str)):
        out[prefix] = v
    else:
        out[prefix] = repr(v)


def main():
    ios, out_dir = sys.argv[1], sys.argv[2]
    base = os.path.join(ios, "submodules/TelegramPresentationData/Sources")
    day = os.path.join(base, "DefaultDayPresentationTheme.swift")
    dark = os.path.join(base, "DefaultDarkPresentationTheme.swift")
    tinted = os.path.join(base, "DefaultDarkTintedPresentationTheme.swift")
    os.makedirs(out_dir, exist_ok=True)

    def day_theme(is_day):
        p = Program([day])
        return p, p.call("makeDefaultDayPresentationTheme", serviceBackgroundColor=None, day=is_day, preview=False)

    def night_base():
        p = Program([dark, day])
        return p, p.call("makeDefaultDarkPresentationTheme", preview=False)

    def night():
        p = Program([dark, day])
        t = p.call("makeDefaultDarkPresentationTheme", preview=False)
        return p, p.call("customizeDefaultDarkPresentationTheme", theme=t, editing=True, title=None,
                         accentColor=Color.rgb(0x3e88f7), backgroundColors=[], bubbleColors=[],
                         animateBubbleColors=False, wallpaper=None, baseColor=None)

    def night_tinted():
        p = Program([tinted, dark, day])
        return p, p.call("makeDefaultDarkTintedPresentationTheme", preview=False)

    jobs = [("dayClassic", lambda: day_theme(False)), ("day", lambda: day_theme(True)),
            ("night", night), ("nightBase", night_base), ("nightTinted", night_tinted)]
    summary = {}
    for name, job in jobs:
        try:
            prog, theme = job()
        except Exception as e:
            import traceback
            traceback.print_exc()
            print("FAIL", name, type(e).__name__, str(e)[:400])
            continue
        tokens, unresolved = {}, []
        flatten(theme, "", tokens, unresolved)
        if name == "night":
            # customizeDefaultDarkPresentationTheme: barIconForeground = accentColor.flatMap { $0.rgb == 0xffffff ? .clear : .white }
            # (closure not interpreted); accent 0x3e88f7 is not white -> .white
            tokens["chat.message.incoming.polls.barIconForeground"] = NAMED["white"].hex()
            prog.notes = [n for n in prog.notes if "barIconForeground" not in n]
        with open(os.path.join(out_dir, name + ".json"), "w") as f:
            json.dump(tokens, f, indent=1, ensure_ascii=False, sort_keys=True)
        colors = sum(1 for v in tokens.values() if isinstance(v, str) and v.startswith("#"))
        notes = sorted(set(prog.notes))
        summary[name] = {"tokens": len(tokens), "colors": colors, "unresolved": unresolved, "notes": notes}
        print("%-12s tokens=%d colors=%d unresolved=%d notes=%d" % (name, len(tokens), colors, len(unresolved), len(notes)))
        for u in unresolved:
            print("   unresolved:", u, tokens[u])
        for n in notes:
            print("   note:", n[:220])
    json.dump(summary, open(os.path.join(out_dir, "_summary.json"), "w"), indent=1, ensure_ascii=False)


if __name__ == "__main__":
    main()
