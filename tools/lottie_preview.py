#!/usr/bin/env python3
"""33h5: rough last-frame preview of a simple shape Lottie (sh/el/rc + fl/st, nested groups) → PNG. usage: in.json out.png"""
import json, sys, math
from PIL import Image, ImageDraw
def val(p):
    if p is None: return None
    if p.get('a') == 1:
        k = p['k']; last = k[-1]
        return last.get('s') or k[-2].get('e') or k[-2].get('s')
    return p['k']
def bez(sh, steps=16):
    v, i, o = sh['v'], sh['i'], sh['o']; pts = []; n = len(v)
    for a in range(n if sh.get('c') else n - 1):
        b = (a + 1) % n; p0 = v[a]; p1 = [v[a][0] + o[a][0], v[a][1] + o[a][1]]; p2 = [v[b][0] + i[b][0], v[b][1] + i[b][1]]; p3 = v[b]
        for s in range(steps + 1):
            t = s / steps; m = 1 - t
            pts.append((m**3*p0[0]+3*m*m*t*p1[0]+3*m*t*t*p2[0]+t**3*p3[0], m**3*p0[1]+3*m*m*t*p1[1]+3*m*t*t*p2[1]+t**3*p3[1]))
    return pts
def mat_of(ks):
    p = val(ks.get('p')) or [0, 0]; a = val(ks.get('a')) or [0, 0]; s = val(ks.get('s')) or [100, 100]; r = val(ks.get('r')) or 0
    if isinstance(r, list): r = r[0]
    c, sn = math.cos(math.radians(r)), math.sin(math.radians(r)); sx, sy = s[0] / 100, s[1] / 100
    def f(x, y):
        x -= a[0]; y -= a[1]; x *= sx; y *= sy; x, y = x*c - y*sn, x*sn + y*c; return (x + p[0], y + p[1])
    return f
def render(items, draw, T, S):
    paths = []; fills = []; strokes = []
    for it in items:
        if it['ty'] == 'sh': paths.append(bez(val(it['ks'])))
        elif it['ty'] == 'fl': fills.append(it)
        elif it['ty'] == 'st': strokes.append(it)
    for it in items:
        if it['ty'] == 'gr':
            tr = [x for x in it['it'] if x['ty'] == 'tr']; m = mat_of(tr[0]) if tr else (lambda x, y: (x, y))
            render(it['it'], draw, lambda x, y, m=m: T(*m(x, y)), S)
    for pth in paths:
        pp = [(x*S, y*S) for x, y in (T(*q) for q in pth)]
        if fills: draw.polygon(pp, fill=255)
        for st in strokes:
            w = val(st['w']); w = w[0] if isinstance(w, list) else w
            draw.line(pp, fill=255, width=max(1, int(w*S)), joint='curve')
d = json.load(open(sys.argv[1])); S = 0.25
im = Image.new('L', (int(d['w']*S), int(d['h']*S)), 0); dr = ImageDraw.Draw(im)
for L in d['layers'][::-1]:
    if L.get('ty') == 4: render(L['shapes'], dr, mat_of(L['ks']), S)
im.save(sys.argv[2])
