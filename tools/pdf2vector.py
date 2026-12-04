#!/usr/bin/env python3
"""
iOS vector imagesets (single-page PDF) -> Android VectorDrawable XML.

Usage:
  python3 tools/pdf2vector.py <ios repo> <out res dir> [--list out.tsv]

Scans every *.imageset with a PDF under the iOS asset catalogs of the main app
(submodules/TelegramUI/Images.xcassets and every submodules/**/<name>.xcassets except Watch/Wallet sticker packs),
converts each PDF page with PyMuPDF's display-list (get_drawings(extended=True)) to <vector>, and writes
res/drawable/ios_<catalog path>_<name>.xml.  A TSV index (resource name, iOS asset path, size) is written too, so
code can map "Chat List/Tabs/IconChats" -> R.drawable.ios_chat_list_tabs_iconchats.

Geometry handling
  * PyMuPDF returns top-left based coordinates (already y-flipped).
  * Figma/Sketch exports mostly draw "clip(path) + fill(page rect)"; such pairs collapse into one <path> with the clip
    geometry (fillType evenOdd when the clip used W*).  Other clipped fills become <group><clip-path/>…</group>.
  * Strokes keep width / cap / join; opacities become fillAlpha / strokeAlpha.
  * Colours are kept as drawn.  iOS renders most of these as template images; Android code tints them
    (ImageView#setColorFilter / Drawable#setTint) exactly as the iOS code does with generateTintedImage.
"""
import os, re, sys, json, math
import pymupdf as fitz
sys_path_dir = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, sys_path_dir)
from pdftrace import trace

def fmt(v):
    s = "%.3f" % v
    s = s.rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s

def path_data(items, close):
    out = []
    cur = None
    start = None
    for it in items:
        kind = it[0]
        if kind == "re":
            r = it[1]
            # orientation it[2]: 1 clockwise, -1 counter-clockwise (matters for non-zero winding)
            if len(it) > 2 and it[2] == -1:
                pts = [(r.x0, r.y0), (r.x0, r.y1), (r.x1, r.y1), (r.x1, r.y0)]
            else:
                pts = [(r.x0, r.y0), (r.x1, r.y0), (r.x1, r.y1), (r.x0, r.y1)]
            out.append("M%s,%s" % (fmt(pts[0][0]), fmt(pts[0][1])))
            for p in pts[1:]:
                out.append("L%s,%s" % (fmt(p[0]), fmt(p[1])))
            out.append("Z")
            cur = None
            continue
        if kind == "qu":
            q = it[1]
            pts = [q.ul, q.ur, q.lr, q.ll]
            out.append("M%s,%s" % (fmt(pts[0].x), fmt(pts[0].y)))
            for p in pts[1:]:
                out.append("L%s,%s" % (fmt(p.x), fmt(p.y)))
            out.append("Z")
            cur = None
            continue
        p0 = it[1]
        if cur is None or abs(cur.x - p0.x) > 1e-3 or abs(cur.y - p0.y) > 1e-3:
            if cur is not None and start is not None and close:
                out.append("Z")
            out.append("M%s,%s" % (fmt(p0.x), fmt(p0.y)))
            start = p0
        if kind == "l":
            p1 = it[2]
            out.append("L%s,%s" % (fmt(p1.x), fmt(p1.y)))
            cur = p1
        elif kind == "c":
            c1, c2, p1 = it[2], it[3], it[4]
            out.append("C%s,%s %s,%s %s,%s" % (fmt(c1.x), fmt(c1.y), fmt(c2.x), fmt(c2.y), fmt(p1.x), fmt(p1.y)))
            cur = p1
    if close and out and out[-1] != "Z":
        out.append("Z")
    return "".join(out)

def color(c, alpha=1.0):
    if c is None: return None
    if len(c) == 1: c = (c[0], c[0], c[0])
    if len(c) == 4:  # CMYK
        k = c[3]; c = ((1 - c[0]) * (1 - k), (1 - c[1]) * (1 - k), (1 - c[2]) * (1 - k))
    return "#%02X%02X%02X%02X" % (round(alpha * 255), round(c[0] * 255), round(c[1] * 255), round(c[2] * 255))

CAP = {0: "butt", 1: "round", 2: "square"}
JOIN = {0: "miter", 1: "round", 2: "bevel"}

def cmds_to_pd(cmds):
    out = []
    for c in cmds:
        if c[0] == "Z":
            out.append("Z")
        elif c[0] == "C":
            out.append("C%s,%s %s,%s %s,%s" % tuple(fmt(v) for v in c[1:]))
        else:
            out.append("%s%s,%s" % (c[0], fmt(c[1]), fmt(c[2])))
    return "".join(out)

def cmds_bbox(cmds):
    xs, ys = [], []
    for c in cmds:
        xs += c[1::2]; ys += c[2::2]
    if not xs: return None
    return (min(xs), min(ys), max(xs), max(ys))

def as_rect(cmds):
    """axis-aligned rectangle (x0,y0,x1,y1) if the path is exactly one rectangle, else None"""
    pts = [c[1:3] for c in cmds if c[0] in "ML"]
    if any(c[0] == "C" for c in cmds) or sum(1 for c in cmds if c[0] == "M") != 1: return None
    if len(pts) == 5 and abs(pts[0][0] - pts[4][0]) < 1e-3 and abs(pts[0][1] - pts[4][1]) < 1e-3: pts = pts[:4]
    if len(pts) != 4: return None
    xs = sorted(set(round(p[0], 3) for p in pts)); ys = sorted(set(round(p[1], 3) for p in pts))
    if len(xs) != 2 or len(ys) != 2: return None
    for i in range(4):
        p, q = pts[i], pts[(i + 1) % 4]
        if abs(p[0] - q[0]) > 1e-3 and abs(p[1] - q[1]) > 1e-3: return None
    return (xs[0], ys[0], xs[1], ys[1])

def rect_covers(r, box, eps=0.02):
    return r[0] <= box[0] + eps and r[1] <= box[1] + eps and r[2] >= box[2] - eps and r[3] >= box[3] - eps

def isect(a, b):
    if a is None: return b
    if b is None: return a
    return (max(a[0], b[0]), max(a[1], b[1]), min(a[2], b[2]), min(a[3], b[3]))

def orientation(pd):
    """sign of the signed area (y-down: >0 = clockwise on screen) of the largest subpath of a pathData string"""
    toks = re.findall(r"[MLCZ]|-?[0-9]*\.?[0-9]+", pd)
    subs = []; cur = []; i = 0; cmd = None
    while i < len(toks):
        t = toks[i]
        if t in "MLCZ":
            cmd = t; i += 1
            if t == "M" and cur: subs.append(cur); cur = []
            continue
        n = 6 if cmd == "C" else 2
        v = [float(x) for x in toks[i:i + n]]; i += n
        cur.append((v[-2], v[-1]))
    if cur: subs.append(cur)
    best = 0.0
    for sp in subs:
        a = 0.0
        for k in range(len(sp)):
            x0, y0 = sp[k]; x1, y1 = sp[(k + 1) % len(sp)]
            a += x0 * y1 - x1 * y0
        if abs(a) > abs(best): best = a
    return 1 if best > 0 else -1

def lum(rgb):
    return 0.3 * rgb[0] + 0.59 * rgb[1] + 0.11 * rgb[2]

def _stops(samples, alpha, tol=1.5 / 255):
    """reduce mupdf's 256-sample colour ramp to the fewest stops whose linear interpolation stays within tol"""
    n = len(samples)
    idx = [0]
    i = 0
    while i < n - 1:
        j = i + 1
        while j + 1 < n:
            ok = True
            for k in range(i + 1, j + 1):
                t = (k - i) / float(j + 1 - i)
                for ch in range(4):
                    v = samples[i][ch] + (samples[j + 1][ch] - samples[i][ch]) * t
                    if abs(v - samples[k][ch]) > tol: ok = False; break
                if not ok: break
            if not ok: break
            j += 1
        idx.append(j)
        i = j
    out = []
    for k in idx:
        r, g, b, a = samples[k]
        out.append((k / float(n - 1), color((r, g, b), max(0.0, min(1.0, a * alpha)))))
    return out

def shade_to_gradient(e, galpha, notes):
    if len(e) < 7 or e[1] not in (2, 3) or e[5] is None:
        return None
    _, typ, m, samples, alpha, coords, ncand = e
    if ncand > 1: notes.add("gradient-multi")
    a, b, c, d, ee, f = m
    T = lambda x, y: (a * x + c * y + ee, b * x + d * y + f)
    stops = _stops(samples, alpha * galpha)
    if typ == 2:
        (x0, y0), (x1, y1) = T(coords[0], coords[1]), T(coords[2], coords[3])
        if abs(abs(a * d - b * c) - (a * a + b * b)) > 1e-3 * (a * a + b * b): notes.add("gradient-skewed")
        return dict(type="linear", startX=x0, startY=y0, endX=x1, endY=y1, stops=stops)
    x0, y0, r0, x1, y1, r1 = coords
    if r0 > 1e-3 or abs(x0 - x1) > 1e-3 or abs(y0 - y1) > 1e-3: notes.add("gradient-radial-approx")
    cx, cy = T(x1, y1)
    sc = math.sqrt(abs(a * d - b * c))
    if abs(math.hypot(a, b) - math.hypot(c, d)) > 1e-3 * sc: notes.add("gradient-radial-elliptic")
    return dict(type="radial", centerX=cx, centerY=cy, gradientRadius=r1 * sc, stops=stops)

def convert(pdf_path):
    """returns W, H, elems, notes.  elems: dict(pd, fill, eo, clips=[(0, pd, eo, bbox)], stroke...)"""
    W, H, ev = trace(pdf_path)
    page = (0.0, 0.0, W, H)
    notes = set()
    clips = []          # stack entries: dict(pd, eo, bbox, noop)
    alphas = [1.0]      # group opacity stack
    rec = [dict(elems=[], base=0)]   # recording buffers; rec[0] = output, others = soft-mask artwork
    pending_mask = []   # stack of (luminosity, bc) for masks being recorded

    def eff_box():
        box = page
        for c in clips:
            if not c["noop"]: box = isect(box, c["bbox"])
        return box

    def active_clips():
        base = rec[-1]["base"]
        return [c for c in clips[base:] if not c["noop"]]

    def emit(e):
        rec[-1]["elems"].append(e)

    for e in ev:
        k = e[0]
        if k in ("clip", "clipstroke"):
            cmds = e[1]
            if k == "clipstroke":
                notes.add("stroked-clip")
            r = as_rect(cmds)
            box = cmds_bbox(cmds)
            noop = r is not None and rect_covers(r, eff_box())
            clips.append(dict(pd=cmds_to_pd(cmds), eo=bool(e[2]) if k == "clip" else False, bbox=box, noop=noop or not cmds))
        elif k == "pop":
            if clips: clips.pop()
        elif k == "group":
            alphas.append(alphas[-1] * e[1])
            if e[2] != 0: notes.add("blend-mode")
        elif k == "endgroup":
            if len(alphas) > 1: alphas.pop()
        elif k == "mask":
            pending_mask.append((e[1], e[2]))
            rec.append(dict(elems=[], base=len(clips)))
            alphas.append(1.0)
        elif k == "endmask":
            buf = rec.pop(); alphas.pop()
            lumin, bc = pending_mask.pop()
            tr = e[1] if len(e) > 1 else None
            invert = False
            if tr is not None:
                if isinstance(tr[0], str):
                    notes.add("mask-transfer-error")
                elif tr[0] > 0.99 and tr[2] < 0.01:
                    invert = True
                elif not (tr[0] < 0.01 and tr[2] > 0.99):
                    notes.add("mask-transfer")
            parts = []
            for m in buf["elems"]:
                if m.get("stroke") and not m.get("fill"):
                    notes.add("mask-stroke"); continue
                a = m.get("alpha", 1.0)
                if lumin:
                    l = lum(m["rgb"])
                    if l < 0.5:
                        if parts: notes.add("mask-luminosity-subtract")
                        continue
                    if l < 0.98: notes.add("mask-partial")
                if a < 0.98: notes.add("mask-partial")
                if m["clips"]: notes.add("mask-nested-clip")
                parts.append(m)
            if lumin and lum(bc) >= 0.5:
                notes.add("mask-luminosity-white-backdrop")
                parts = []   # treat as no-op mask
            if invert:
                if not parts:
                    clips.append(dict(pd="", eo=False, bbox=page, noop=True))
                    continue
                pd = "".join(m["pd"] for m in parts)
                if len(parts) > 1 or parts[0]["eo"]: notes.add("inverted-mask-approx")
                s_or = orientation(pd)
                x0, y0, x1, y1 = page
                if s_or > 0:   # shape is clockwise (y-down) -> page rect counter-clockwise
                    rect = "M%s,%sL%s,%sL%s,%sL%s,%sZ" % tuple(fmt(v) for v in (x0, y0, x0, y1, x1, y1, x1, y0))
                else:
                    rect = "M%s,%sL%s,%sL%s,%sL%s,%sZ" % tuple(fmt(v) for v in (x0, y0, x1, y0, x1, y1, x0, y1))
                clips.append(dict(pd=rect + pd, eo=False, bbox=page, noop=False))
                continue
            if not parts:
                if lumin and lum(bc) < 0.5 or not lumin:
                    # empty mask hides everything
                    clips.append(dict(pd="M0,0Z", eo=False, bbox=(0, 0, 0, 0), noop=False))
                else:
                    clips.append(dict(pd="", eo=False, bbox=page, noop=True))
                continue
            eos = set(m["eo"] for m in parts)
            pd = "".join(m["pd"] for m in parts)
            boxes = [m["bbox"] for m in parts if m["bbox"]]
            box = (min(b[0] for b in boxes), min(b[1] for b in boxes), max(b[2] for b in boxes), max(b[3] for b in boxes)) if boxes else page
            if len(parts) == 1 and parts[0]["eo"] or len(parts) > 1 and True in eos:
                notes.add("evenodd-clip")
            r = None
            if len(parts) == 1:
                r = parts[0].get("rect")
            noop = r is not None and rect_covers(r, eff_box())
            clips.append(dict(pd=pd, eo=len(parts) == 1 and parts[0]["eo"], bbox=box, noop=noop))
        elif k in ("fill", "stroke"):
            cmds = e[1]
            if not cmds: continue
            ga = alphas[-1]
            act = active_clips()
            if k == "fill":
                _, _, eo, rgb, a = e
                r = as_rect(cmds)
                if r is not None and act and rect_covers(r, isect(act[-1]["bbox"], page)):
                    c = act[-1]
                    emit(dict(pd=c["pd"], eo=c["eo"], rgb=rgb, alpha=a * ga, fill=color(rgb, a * ga), bbox=c["bbox"],
                              rect=None, clips=[(0, x["pd"], x["eo"], x["bbox"]) for x in act[:-1]]))
                    continue
                emit(dict(pd=cmds_to_pd(cmds), eo=eo, rgb=rgb, alpha=a * ga, fill=color(rgb, a * ga), bbox=cmds_bbox(cmds),
                          rect=r, clips=[(0, x["pd"], x["eo"], x["bbox"]) for x in act]))
            else:
                _, _, width, cap, join, miter, dashes, rgb, a = e
                if dashes: notes.add("dashed-stroke")
                if cap == 3: notes.add("triangle-cap")
                emit(dict(pd=cmds_to_pd(cmds), eo=False, rgb=rgb, alpha=a * ga, fill=None, stroke=color(rgb, a * ga),
                          width=width or 1.0, cap=CAP.get(cap, "butt"), join=JOIN.get(join, "miter"), miter=miter,
                          bbox=cmds_bbox(cmds), rect=None, clips=[(0, x["pd"], x["eo"], x["bbox"]) for x in act]))
        elif k == "shade":
            g = shade_to_gradient(e, alphas[-1], notes)
            if g is None:
                notes.add("gradient-unsupported"); continue
            act = active_clips()
            if act:
                c = act[-1]
                emit(dict(pd=c["pd"], eo=c["eo"], rgb=(0, 0, 0), alpha=1.0, fill=None, grad=g, bbox=c["bbox"], rect=None,
                          clips=[(0, x["pd"], x["eo"], x["bbox"]) for x in act[:-1]]))
            else:
                x0, y0, x1, y1 = page
                emit(dict(pd="M%s,%sL%s,%sL%s,%sL%s,%sZ" % tuple(fmt(v) for v in (x0, y0, x1, y0, x1, y1, x0, y1)), eo=False,
                          rgb=(0, 0, 0), alpha=1.0, fill=None, grad=g, bbox=page, rect=page, clips=[]))
        elif k in ("image", "clipimage"):
            notes.add("image")
        elif k in ("text", "cliptext"):
            notes.add("text")
    elems = rec[0]["elems"]
    # drop clips that are no longer needed: an element fully inside a clip's bbox where the clip is a plain rectangle
    for el in elems:
        if any(c[2] for c in el["clips"]): notes.add("evenodd-clip")
    return W, H, elems, notes

def to_xml(W, H, elems):
    L = ['<?xml version="1.0" encoding="utf-8"?>',
         '<!-- Generated by tools/pdf2vector.py from the Telegram-iOS asset catalog. -->',
         '<vector xmlns:android="http://schemas.android.com/apk/res/android"' + (' xmlns:aapt="http://schemas.android.com/aapt"' if any(e.get("grad") for e in elems) else ""),
         '    android:width="%sdp" android:height="%sdp"' % (fmt(W), fmt(H)),
         '    android:viewportWidth="%s" android:viewportHeight="%s">' % (fmt(W), fmt(H))]
    for e in elems:
        ind = "    "
        opened = 0
        for c in e["clips"]:
            L.append(ind + "<group>")
            L.append(ind + '    <clip-path android:pathData="%s"/>' % c[1])
            ind += "    "
            opened += 1
        attrs = ['android:pathData="%s"' % e["pd"]]
        if e.get("grad"):
            g = e["grad"]
            if e.get("eo"): attrs.append('android:fillType="evenOdd"')
            L.append(ind + "<path " + ("\n" + ind + "    ").join(attrs) + ">")
            ga = ['android:type="%s"' % g["type"]]
            for key in ("startX", "startY", "endX", "endY", "centerX", "centerY", "gradientRadius"):
                if key in g: ga.append('android:%s="%s"' % (key, fmt(g[key])))
            ga.append('android:tileMode="clamp"')
            L.append(ind + '    <aapt:attr name="android:fillColor">')
            L.append(ind + "        <gradient " + " ".join(ga) + ">")
            for off, col in g["stops"]:
                L.append(ind + '            <item android:offset="%s" android:color="%s"/>' % (fmt(off), col))
            L.append(ind + "        </gradient>")
            L.append(ind + "    </aapt:attr>")
            L.append(ind + "</path>")
            for _ in range(opened):
                ind = ind[:-4]
                L.append(ind + "</group>")
            continue
        if e.get("fill"):
            attrs.append('android:fillColor="%s"' % e["fill"])
            if e.get("eo"):
                attrs.append('android:fillType="evenOdd"')
        if e.get("stroke"):
            attrs += ['android:strokeColor="%s"' % e["stroke"], 'android:strokeWidth="%s"' % fmt(e["width"]),
                      'android:strokeLineCap="%s"' % e["cap"], 'android:strokeLineJoin="%s"' % e["join"]]
            if e["join"] == "miter" and abs(e.get("miter", 4) - 4) > 0.01:
                attrs.append('android:strokeMiterLimit="%s"' % fmt(e["miter"]))
        L.append(ind + "<path " + ("\n" + ind + "    ").join(attrs) + "/>")
        for _ in range(opened):
            ind = ind[:-4]
            L.append(ind + "</group>")
    L.append("</vector>")
    return "\n".join(L) + "\n"

def res_name(catalog_rel):
    s = catalog_rel.lower()
    s = re.sub(r"\.imageset$", "", s)
    s = re.sub(r"[^a-z0-9]+", "_", s).strip("_")
    return "ios_" + s

def main():
    ios, out_res = sys.argv[1], sys.argv[2]
    idx_path = None
    if "--list" in sys.argv:
        idx_path = sys.argv[sys.argv.index("--list") + 1]
    sub = os.path.join(ios, "submodules")
    catalogs = []
    for root, dirs, files in os.walk(sub):
        if root.endswith(".xcassets"):
            catalogs.append(root)
            dirs[:] = [x for x in dirs]
    drawable = os.path.join(out_res, "drawable")
    os.makedirs(drawable, exist_ok=True)
    index = []
    seen = {}
    stats = dict(ok=0, empty=0, fail=0, unsupported=0)
    for cat in sorted(catalogs):
        catname = os.path.basename(cat)[:-len(".xcassets")]
        prefix = "" if catname == "Images" and cat.endswith("TelegramUI/Images.xcassets") else catname + "/"
        for root, dirs, files in os.walk(cat):
            if not root.endswith(".imageset"):
                continue
            pdfs = [f for f in files if f.lower().endswith(".pdf")]
            if not pdfs:
                continue
            rel = prefix + os.path.relpath(root, cat)
            name = res_name(rel)
            if name in seen:
                k = 2
                while "%s_%d" % (name, k) in seen: k += 1
                name = "%s_%d" % (name, k)
            seen[name] = rel
            try:
                W, H, elems, notes = convert(os.path.join(root, pdfs[0]))
            except Exception as ex:
                stats["fail"] += 1
                print("FAIL", rel, ex)
                continue
            if notes: stats["with_notes"] = stats.get("with_notes", 0) + 1
            if not elems:
                stats["empty"] += 1
                continue
            if any(el.get("grad") for el in elems):
                # gradient fills (aapt:attr <gradient>) need API 24; minSdk is 23 -> drawable-v24 gets the gradient,
                # drawable/ gets the same icon with the gradient replaced by its middle stop colour.
                v24 = os.path.join(out_res, "drawable-v24")
                os.makedirs(v24, exist_ok=True)
                with open(os.path.join(v24, name + ".xml"), "w") as f:
                    f.write(to_xml(W, H, elems))
                flat = []
                for el in elems:
                    if el.get("grad"):
                        st = el["grad"]["stops"]
                        el = dict(el, grad=None, fill=st[len(st) // 2][1])
                    flat.append(el)
                with open(os.path.join(drawable, name + ".xml"), "w") as f:
                    f.write(to_xml(W, H, flat))
            else:
                with open(os.path.join(drawable, name + ".xml"), "w") as f:
                    f.write(to_xml(W, H, elems))
            stats["ok"] += 1
            index.append((name, os.path.relpath(os.path.join(root, pdfs[0]), ios), "%sx%s" % (fmt(W), fmt(H)), len(elems), ",".join(sorted(notes))))
    if idx_path:
        with open(idx_path, "w") as f:
            f.write("resource\tios_pdf\tsize_pt\telements\tnotes\n")
            for r in index: f.write("\t".join(map(str, r)) + "\n")
    print(json.dumps(stats))

if __name__ == "__main__":
    main()
