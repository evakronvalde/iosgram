#!/usr/bin/env python3
"""
Visual check of tools/pdf2vector.py output: every generated VectorDrawable is translated to a PDF content stream (same path data,
fill rules, nested clip groups, strokes, alpha; MuPDF's SVG reader ignores clipPath so SVG is not used) and rasterised with PyMuPDF next to the source PDF; the per-icon difference
(mean absolute alpha difference and share of differing pixels) is written to a TSV, and the worst offenders get
side-by-side PNGs.

Usage: python3 tools/verify_vectors.py <index.tsv> <res dir> <ios repo> <out dir>
"""
import os, re, sys
import xml.etree.ElementTree as ET
import pymupdf as fitz

A = "{http://schemas.android.com/apk/res/android}"
SCALE = 4

def vec_to_svg(path):
    root = ET.parse(path).getroot()
    vw, vh = root.get(A + "viewportWidth"), root.get(A + "viewportHeight")
    out = ['<svg xmlns="http://www.w3.org/2000/svg" width="%s" height="%s" viewBox="0 0 %s %s">' % (vw, vh, vw, vh)]
    defs = []
    n = [0]
    def col(c):
        if not c: return None, 1.0
        c = c.lstrip("#")
        if len(c) == 8:
            return "#" + c[2:], int(c[:2], 16) / 255.0
        return "#" + c[-6:], 1.0
    def walk(el, clip_ids):
        for ch in el:
            if ch.tag == "group":
                cp = ch.find("clip-path")
                ids = list(clip_ids)
                if cp is not None:
                    n[0] += 1
                    cid = "c%d" % n[0]
                    defs.append('<clipPath id="%s"><path d="%s"/></clipPath>' % (cid, cp.get(A + "pathData")))
                    ids.append(cid)
                walk(ch, ids)
            elif ch.tag == "path":
                f, fa = col(ch.get(A + "fillColor"))
                gr = ch.find("{http://schemas.android.com/aapt}attr")
                pat = None
                if gr is not None:   # gradient -> PDF axial/radial shading pattern (alpha: strongest stop)
                    g = gr.find("gradient")
                    its = [(float(it.get(A + "offset")), col(it.get(A + "color"))) for it in g.iter("item")]
                    f, fa = its[0][1][0], max(t[1][1] for t in its)
                    fns = []
                    for (o0, (c0, _)), (o1, (c1, _)) in zip(its, its[1:]):
                        fns.append("<< /FunctionType 2 /Domain [0 1] /C0 [%s] /C1 [%s] /N 1 >>" % (
                            " ".join("%.4f" % v for v in c0), " ".join("%.4f" % v for v in c1)))
                    bounds = " ".join("%.5f" % t[0] for t in its[1:-1])
                    enc = " ".join("0 1" for _ in fns)
                    fn = "<< /FunctionType 3 /Domain [0 1] /Functions [%s] /Bounds [%s] /Encode [%s] >>" % (" ".join(fns), bounds, enc) \
                        if len(fns) > 1 else fns[0]
                    gt = g.get(A + "type", "linear")
                    gv = lambda k: float(g.get(A + k, 0))
                    if gt == "radial":
                        sh = "<< /ShadingType 3 /ColorSpace /DeviceRGB /Coords [%s %s 0 %s %s %s] /Extend [true true] /Function %s >>" % (
                            gv("centerX"), gv("centerY"), gv("centerX"), gv("centerY"), gv("gradientRadius"), fn)
                    else:
                        sh = "<< /ShadingType 2 /ColorSpace /DeviceRGB /Coords [%s %s %s %s] /Extend [true true] /Function %s >>" % (
                            gv("startX"), gv("startY"), gv("endX"), gv("endY"), fn)
                    pat = "P%d" % len(pats)
                    pats[pat] = "<< /PatternType 2 /Matrix [1 0 0 -1 0 %s] /Shading %s >>" % (vh, sh)
                s, sa = col(ch.get(A + "strokeColor"))
                attrs = 'd="%s"' % ch.get(A + "pathData")
                attrs += ' fill="%s" fill-opacity="%.3f"' % (f, fa) if f else ' fill="none"'
                if ch.get(A + "fillType") == "evenOdd": attrs += ' fill-rule="evenodd"'
                if s:
                    attrs += ' stroke="%s" stroke-opacity="%.3f" stroke-width="%s" stroke-linecap="%s" stroke-linejoin="%s"' % (
                        s, sa, ch.get(A + "strokeWidth"), ch.get(A + "strokeLineCap", "butt"), ch.get(A + "strokeLineJoin", "miter"))
                p = "<path %s/>" % attrs
                for cid in reversed(clip_ids):
                    p = '<g clip-path="url(#%s)">%s</g>' % (cid, p)
                out.append(p)
    walk(root, [])
    out.insert(1, "<defs>%s</defs>" % "".join(defs))
    out.append("</svg>")
    return "\n".join(out)

TOK = re.compile(r"[MLCZmlcz]|-?[0-9]*\.?[0-9]+(?:e-?[0-9]+)?")

def pd_to_ops(pd):
    toks = TOK.findall(pd)
    out = []; i = 0; cmd = None
    while i < len(toks):
        t = toks[i]
        if t in "MLCZ":
            cmd = t; i += 1
            if t == "Z": out.append("h")
            continue
        n = {"M": 2, "L": 2, "C": 6}[cmd]
        vals = toks[i:i + n]; i += n
        out.append(" ".join(vals) + " " + {"M": "m", "L": "l", "C": "c"}[cmd])
        if cmd == "M": cmd = "L"
    return "\n".join(out)

CAPS = {"butt": 0, "round": 1, "square": 2}
JOINS = {"miter": 0, "round": 1, "bevel": 2}

def vec_to_pdf(path):
    """VectorDrawable -> one-page PDF (exact same semantics: nested clip groups intersect, clips are non-zero,
    alpha via ExtGState), rasterised by the same engine as the source PDF."""
    root = ET.parse(path).getroot()
    vw, vh = float(root.get(A + "viewportWidth")), float(root.get(A + "viewportHeight"))
    gs = {}
    pats = {}
    ops = ["1 0 0 -1 0 %s cm" % vh]
    def alpha_gs(fa, sa):
        key = (round(fa, 3), round(sa, 3))
        if key not in gs: gs[key] = "G%d" % len(gs)
        return gs[key]
    def col(c):
        if not c: return None, 1.0
        c = c.lstrip("#")
        if len(c) == 8: a, c = int(c[:2], 16) / 255.0, c[2:]
        else: a, c = 1.0, c[-6:]
        return tuple(int(c[k:k + 2], 16) / 255.0 for k in (0, 2, 4)), a
    def walk(el):
        for ch in el:
            if ch.tag == "group":
                ops.append("q")
                for cp in ch.findall("clip-path"):
                    ops.append(pd_to_ops(cp.get(A + "pathData")) + "\nW n")
                walk(ch)
                ops.append("Q")
            elif ch.tag == "path":
                f, fa = col(ch.get(A + "fillColor"))
                gr = ch.find("{http://schemas.android.com/aapt}attr")
                pat = None
                if gr is not None:   # gradient -> PDF axial/radial shading pattern (alpha: strongest stop)
                    g = gr.find("gradient")
                    its = [(float(it.get(A + "offset")), col(it.get(A + "color"))) for it in g.iter("item")]
                    f, fa = its[0][1][0], max(t[1][1] for t in its)
                    fns = []
                    for (o0, (c0, _)), (o1, (c1, _)) in zip(its, its[1:]):
                        fns.append("<< /FunctionType 2 /Domain [0 1] /C0 [%s] /C1 [%s] /N 1 >>" % (
                            " ".join("%.4f" % v for v in c0), " ".join("%.4f" % v for v in c1)))
                    bounds = " ".join("%.5f" % t[0] for t in its[1:-1])
                    enc = " ".join("0 1" for _ in fns)
                    fn = "<< /FunctionType 3 /Domain [0 1] /Functions [%s] /Bounds [%s] /Encode [%s] >>" % (" ".join(fns), bounds, enc) \
                        if len(fns) > 1 else fns[0]
                    gt = g.get(A + "type", "linear")
                    gv = lambda k: float(g.get(A + k, 0))
                    if gt == "radial":
                        sh = "<< /ShadingType 3 /ColorSpace /DeviceRGB /Coords [%s %s 0 %s %s %s] /Extend [true true] /Function %s >>" % (
                            gv("centerX"), gv("centerY"), gv("centerX"), gv("centerY"), gv("gradientRadius"), fn)
                    else:
                        sh = "<< /ShadingType 2 /ColorSpace /DeviceRGB /Coords [%s %s %s %s] /Extend [true true] /Function %s >>" % (
                            gv("startX"), gv("startY"), gv("endX"), gv("endY"), fn)
                    pat = "P%d" % len(pats)
                    pats[pat] = "<< /PatternType 2 /Matrix [1 0 0 -1 0 %s] /Shading %s >>" % (vh, sh)
                s, sa = col(ch.get(A + "strokeColor"))
                pd = pd_to_ops(ch.get(A + "pathData"))
                ops.append("q /%s gs" % alpha_gs(fa * float(ch.get(A + "fillAlpha", 1)), sa * float(ch.get(A + "strokeAlpha", 1))))
                if pat: ops.append("/Pattern cs /%s scn" % pat)
                elif f: ops.append("%.4f %.4f %.4f rg" % f)
                if s:
                    ops.append("%.4f %.4f %.4f RG %s w %d J %d j %s M" % (s + (ch.get(A + "strokeWidth", "0"),
                               CAPS[ch.get(A + "strokeLineCap", "butt")], JOINS[ch.get(A + "strokeLineJoin", "miter")],
                               ch.get(A + "strokeMiterLimit", "4"))))
                eo = ch.get(A + "fillType") == "evenOdd"
                op = ("B*" if eo else "B") if (f and s) else (("f*" if eo else "f") if f else ("S" if s else "n"))
                ops.append(pd + "\n" + op + "\nQ")
    walk(root)
    doc = fitz.open()
    page = doc.new_page(width=vw, height=vh)
    res = "<< /ExtGState << %s >> /Pattern << %s >> >>" % (" ".join("/%s << /ca %s /CA %s >>" % (n, k[0], k[1]) for k, n in gs.items()),
                                                         " ".join("/%s %s" % kv for kv in pats.items()))
    doc.xref_set_key(page.xref, "Resources", res)
    x = doc.get_new_xref()
    doc.update_object(x, "<<>>")
    doc.update_stream(x, "\n".join(ops).encode())
    doc.xref_set_key(page.xref, "Contents", "%d 0 R" % x)
    return doc

def alpha_pix(doc):
    pg = doc[0]
    pm = pg.get_pixmap(matrix=fitz.Matrix(SCALE, SCALE), alpha=True)
    return pm

def main():
    index, res, ios, out = sys.argv[1:5]
    os.makedirs(out, exist_ok=True)
    rows = []
    lines = open(index).read().splitlines()[1:]
    for ln in lines:
        name, pdf, size, n = ln.split("\t")[:4]
        try:
            a = alpha_pix(fitz.open(os.path.join(ios, pdf)))
            b = alpha_pix(vec_to_pdf(os.path.join(res, "drawable", name + ".xml")))
        except Exception as ex:
            rows.append((name, -1, -1, -1, str(ex)[:80]))
            continue
        if (a.width, a.height) != (b.width, b.height):
            rows.append((name, -1, -1, -1, "size %dx%d vs %dx%d" % (a.width, a.height, b.width, b.height)))
            continue
        sa, sb = a.samples, b.samples
        tot = 0; diff = 0; cnt = 0
        for i in range(3, len(sa), 4):
            d = abs(sa[i] - sb[i])
            tot += d
            if d > 64: diff += 1
            cnt += 1
        cov = sum(1 for i in range(3, len(sa), 4) if sa[i] > 0) or 1
        csum = 0; cn = 0
        for i in range(0, len(sa), 4):
            if sa[i + 3] > 200 and sb[i + 3] > 200:
                csum += (abs(sa[i] - sb[i]) + abs(sa[i + 1] - sb[i + 1]) + abs(sa[i + 2] - sb[i + 2])) / 3.0; cn += 1
        crow = round(csum / cn / 255 * 100, 2) if cn else 0.0
        rows.append((name, round(tot / cnt / 255 * 100, 3), round(diff / cov * 100, 2), crow, ""))
        if diff / cov > 0.02:
            # side-by-side for inspection
            w, h = a.width, a.height
            pm = fitz.Pixmap(fitz.csRGB, fitz.IRect(0, 0, w * 2 + 8, h), False)
            pm.set_rect(pm.irect, (255, 255, 255))
            for src, ox in ((a, 0), (b, w + 8)):
                for y in range(h):
                    for x in range(w):
                        al = src.samples[(y * w + x) * 4 + 3]
                        if al:
                            v = 255 - al
                            pm.set_pixel(x + ox, y, (v, v, v))
            pm.save(os.path.join(out, name + ".png"))
    rows.sort(key=lambda r: -r[2])
    with open(os.path.join(out, "vector_check.tsv"), "w") as f:
        f.write("resource\tmean_abs_alpha_diff_%\tdiffering_pixels_%_of_coverage\tmean_rgb_diff_%_opaque\terror\n")
        for r in rows: f.write("\t".join(map(str, r)) + "\n")
    bad = [r for r in rows if r[2] > 2 or r[2] < 0]
    print("checked %d, >2%% differing or error: %d" % (len(rows), len(bad)))
    for r in bad[:25]: print("  ", r)

if __name__ == "__main__":
    main()
