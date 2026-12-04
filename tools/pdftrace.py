#!/usr/bin/env python3
"""
Full-fidelity PDF display-list tracer for tools/pdf2vector.py.

PyMuPDF's get_drawings() ignores soft masks (/SMask in ExtGState) and transparency-group opacity: the mask's own
artwork is reported as ordinary fills, which made ~70 icons paint area the iOS asset does not.  This module runs the
page through a custom mupdf device and records the complete event stream:

  ("fill",   path, evenOdd, rgb, alpha)
  ("stroke", path, width, cap, join, miter, dashes, rgb, alpha)
  ("clip",   path, evenOdd)            -> push
  ("clipstroke", path, width, cap, join)-> push (stroked clip; converted as an outline-less approximation, flagged)
  ("mask",   luminosity, bc_rgb)       -> begin of mask artwork (push after "endmask")
  ("endmask",)
  ("pop",)
  ("group",  alpha, blend) / ("endgroup",)
  ("shade",) / ("image",) / ("text",)  -> unsupported, flagged

`path` is a list of commands in page space (top-left origin, pt): ("M",x,y) ("L",x,y) ("C",x1,y1,x2,y2,x3,y3) ("Z",)
"""
import math
import pymupdf
from pymupdf import mupdf


class _Walker(mupdf.FzPathWalker2):
    def __init__(self, ctm):
        super().__init__()
        self.use_virtual_moveto()
        self.use_virtual_lineto()
        self.use_virtual_curveto()
        self.use_virtual_closepath()
        self.ctm = ctm
        self.cmds = []

    def _t(self, x, y):
        p = mupdf.fz_transform_point(mupdf.fz_make_point(x, y), self.ctm)
        return p.x, p.y

    def moveto(self, ctx, x, y):
        self.cmds.append(("M",) + self._t(x, y))

    def lineto(self, ctx, x, y):
        self.cmds.append(("L",) + self._t(x, y))

    def curveto(self, ctx, x1, y1, x2, y2, x3, y3):
        self.cmds.append(("C",) + self._t(x1, y1) + self._t(x2, y2) + self._t(x3, y3))

    def closepath(self, ctx):
        self.cmds.append(("Z",))


_W = None


def _path(path, ctm):
    global _W
    if _W is None:
        _W = _Walker(mupdf.FzMatrix())
    w = _W
    w.ctm = mupdf.FzMatrix(ctm)
    w.cmds = []
    mupdf.fz_walk_path(mupdf.FzPath(mupdf.ll_fz_keep_path(path)), w, w.m_internal)
    return w.cmds


def _rgb(cs, color):
    if not cs:
        return (0.0, 0.0, 0.0)
    c = pymupdf.jm_lineart_color(cs, color)
    if c is None:
        return (0.0, 0.0, 0.0)
    return tuple(float(v) for v in c)


class _Dev(mupdf.FzDevice2):
    def __init__(self):
        super().__init__()
        for n in ("fill_path", "stroke_path", "clip_path", "clip_stroke_path", "pop_clip", "begin_mask", "end_mask",
                  "begin_group", "end_group", "fill_shade", "fill_image", "fill_image_mask", "clip_image_mask",
                  "fill_text", "stroke_text", "clip_text", "clip_stroke_text"):
            getattr(self, "use_virtual_" + n)()
        self.ev = []

    def fill_path(self, ctx, path, even_odd, ctm, cs, color, alpha, cp):
        self.ev.append(("fill", _path(path, ctm), bool(even_odd), _rgb(cs, color), float(alpha)))

    def stroke_path(self, ctx, path, stroke, ctm, cs, color, alpha, cp):
        f = math.sqrt(abs(ctm.a * ctm.d - ctm.b * ctm.c))
        dashes = []
        if stroke.dash_len:
            dashes = [f * mupdf.floats_getitem(stroke.dash_list, i) for i in range(stroke.dash_len)]
        self.ev.append(("stroke", _path(path, ctm), f * stroke.linewidth, int(stroke.start_cap), int(stroke.linejoin),
                        float(stroke.miterlimit), dashes, _rgb(cs, color), float(alpha)))

    def clip_path(self, ctx, path, even_odd, ctm, scissor):
        self.ev.append(("clip", _path(path, ctm), bool(even_odd)))

    def clip_stroke_path(self, ctx, path, stroke, ctm, scissor):
        f = math.sqrt(abs(ctm.a * ctm.d - ctm.b * ctm.c))
        self.ev.append(("clipstroke", _path(path, ctm), f * stroke.linewidth, int(stroke.start_cap), int(stroke.linejoin)))

    def pop_clip(self, ctx):
        self.ev.append(("pop",))

    def begin_mask(self, ctx, area, luminosity, cs, bc, cp):
        bcc = (0.0, 0.0, 0.0)
        try:
            if cs and bc is not None:
                bcc = _rgb(cs, bc)
        except Exception:
            pass
        self.ev.append(("mask", bool(luminosity), bcc))

    def end_mask(self, ctx, fn):
        # transfer function (/TR) of the soft mask: Figma uses { 0 gt { 0 } { 1 } ifelse } to invert a mask
        tr = None
        if fn is not None:
            try:
                vals = []
                for x in (0.0, 0.5, 1.0):
                    i = mupdf.new_floats(1)
                    mupdf.floats_setitem(i, 0, x)
                    r = mupdf.ll_fz_eval_function(fn, i, 1, 1)
                    vals.append(float(r if not isinstance(r, (tuple, list)) else r[0]))
                tr = tuple(vals)
            except Exception as ex:
                tr = ("error", str(ex))
        self.ev.append(("endmask", tr))

    def begin_group(self, ctx, area, cs, isolated, knockout, blendmode, alpha):
        self.ev.append(("group", float(alpha), int(blendmode)))

    def end_group(self, ctx):
        self.ev.append(("endgroup",))

    def fill_shade(self, ctx, shd, ctm, alpha, cp):
        # fz_shade's coordinate union is not exposed by the bindings: coords come from the PDF dictionaries (see
        # trace()), the colour ramp from mupdf's pre-sampled 256-entry function table (exact, colour-converted).
        try:
            stride = int(shd.function_stride)
            n = stride
            cs = shd.colorspace
            ncomp = mupdf.ll_fz_colorspace_n(cs) if cs else 3
            samples = []
            for i in range(256):
                v = [mupdf.floats_getitem(shd.function, i * stride + k) for k in range(stride)]
                col = v[:ncomp]
                a = v[ncomp] if stride > ncomp else 1.0
                if ncomp == 1: col = [col[0]] * 3
                elif ncomp == 4:
                    c, m, y, kk = col; col = [(1 - c) * (1 - kk), (1 - m) * (1 - kk), (1 - y) * (1 - kk)]
                samples.append((col[0], col[1], col[2], a))
            sm = shd.matrix
            m = mupdf.fz_concat(mupdf.fz_make_matrix(sm.a, sm.b, sm.c, sm.d, sm.e, sm.f), mupdf.fz_make_matrix(ctm.a, ctm.b, ctm.c, ctm.d, ctm.e, ctm.f))
            self.ev.append(("shade", int(shd.type), (m.a, m.b, m.c, m.d, m.e, m.f), samples, float(alpha)))
        except Exception as ex:
            self.ev.append(("shade", -1, str(ex)))

    def fill_image(self, ctx, img, ctm, alpha, cp):
        self.ev.append(("image",))

    def fill_image_mask(self, ctx, img, ctm, cs, color, alpha, cp):
        self.ev.append(("image",))

    def clip_image_mask(self, ctx, img, ctm, scissor):
        self.ev.append(("clipimage",))

    def _glyphs(self, text, ctm):
        """outline every glyph of a text object into one path (page space)"""
        cmds = []
        span = text.head
        while span:
            sp = mupdf.FzTextSpan(span)
            font = sp.font()
            for i in range(sp.m_internal.len):
                it = sp.items(i)
                if it.gid < 0:
                    continue
                m = sp.m_internal.trm
                try:
                    gp = mupdf.ll_fz_outline_glyph(font.m_internal, it.gid, mupdf.fz_make_matrix(m.a, m.b, m.c, m.d, it.x, it.y))
                except Exception as ex:
                    gp = None
                if gp is None:
                    self.glyph_fail = True
                    continue
                cmds += _path(gp, ctm)
            span = span.next
        return cmds

    def fill_text(self, ctx, text, ctm, cs, color, alpha, cp):
        cmds = self._glyphs(text, ctm)
        if cmds:
            self.ev.append(("fill", cmds, False, _rgb(cs, color), float(alpha)))
        self.ev.append(("text",))

    def stroke_text(self, ctx, text, stroke, ctm, cs, color, alpha, cp):
        self.ev.append(("text-stroke",))

    def clip_text(self, ctx, text, ctm, scissor):
        self.ev.append(("clip", self._glyphs(text, ctm), False))
        self.ev.append(("text",))

    def clip_stroke_text(self, ctx, text, stroke, ctm, scissor):
        self.ev.append(("clip", [], False))
        self.ev.append(("text-stroke",))


def trace(pdf_path):
    doc = pymupdf.open(pdf_path)
    page = doc[0]
    dev = _Dev()
    mupdf.fz_run_page(page.this, dev, mupdf.FzMatrix(), mupdf.FzCookie())
    r = page.rect
    W, H = r.width, r.height
    ev = dev.ev
    # shading dictionaries in document order: (type, coords)
    import re as _re
    shadings = []
    for x in range(1, doc.xref_length()):
        try:
            o = doc.xref_object(x)
        except Exception:
            continue
        ts = _re.findall(r"/ShadingType\s+(\d)", o)
        cs_ = _re.findall(r"/Coords\s*\[([^\]]*)\]", o)
        for t, c in zip(ts, cs_):
            shadings.append((int(t), [float(v) for v in c.split()]))
    used = {}
    out = []
    for e in ev:
        if e[0] == "shade" and e[1] in (2, 3):
            cands = [sh for sh in shadings if sh[0] == e[1]]
            k = used.get(e[1], 0); used[e[1]] = k + 1
            coords = cands[k][1] if k < len(cands) else None
            e = e + (coords, len(cands))
        out.append(e)
    ev = out
    doc.close()
    return W, H, ev


if __name__ == "__main__":
    import sys
    W, H, ev = trace(sys.argv[1])
    print(W, H)
    for e in ev:
        if e[0] in ("fill", "stroke", "clip", "clipstroke"):
            print(e[0], len(e[1]), e[1][:2], e[2:])
        else:
            print(e)
