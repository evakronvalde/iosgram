#!/usr/bin/env python3
"""33f #5 (re-created in 33h): SF-Symbol-style tab-bar Lottie icons for iOSgram.

Same canvas as the stock iOS tab lotties (512x512, 60 fps, glyph ~±125 px around the centre, ~23 px strokes), so
IosTabItemView can draw them with the padded 48dp geometry (28dp optical glyph).  Glyphs are authored on the
24-unit SF grid used by IosgramTabGlyph / IosgramMusicGlyph; the animation is the iOS 17+ "bounce" symbol effect
(scale 100 → 84 → 108 → 100) plus a small per-icon accent.  The final frame is the rest pose (IosTabItemView shows
the last frame when idle).

usage: gen_tab_lotties.py <res/raw dir>
"""
import json, math, os, sys

U = 12.0           # px per grid unit
C = 256.0          # canvas centre
SW = 1.9 * U       # stroke width (≈ 23 px like ios_tab_chats)
K = 0.5523         # circle bezier constant
OP = 40


def P(x, y):
    return [round((x - 12) * U, 3), round((y - 12) * U, 3)]


def shape(vs, ins=None, outs=None, closed=False):
    n = len(vs)
    ins = ins or [[0, 0]] * n
    outs = outs or [[0, 0]] * n
    return {"ty": "sh", "ks": {"a": 0, "k": {"i": ins, "o": outs, "v": vs, "c": closed}}}


def poly(pts, closed=False):
    return shape([P(*p) for p in pts], closed=closed)


def line(x1, y1, x2, y2):
    return poly([(x1, y1), (x2, y2)])


def ellipse(cx, cy, rx, ry):
    vs = [P(cx, cy - ry), P(cx + rx, cy), P(cx, cy + ry), P(cx - rx, cy)]
    kx, ky = rx * K * U, ry * K * U
    ins = [[-kx, 0], [0, -ky], [kx, 0], [0, ky]]
    outs = [[kx, 0], [0, ky], [-kx, 0], [0, -ky]]
    return shape(vs, ins, outs, True)


def circle(cx, cy, r):
    return ellipse(cx, cy, r, r)


def rrect(x, y, w, h, r):
    r = min(r, w / 2, h / 2)
    k = r * K * U
    vs = [P(x + r, y), P(x + w - r, y), P(x + w, y + r), P(x + w, y + h - r),
          P(x + w - r, y + h), P(x + r, y + h), P(x, y + h - r), P(x, y + r)]
    ins = [[-k, 0], [0, 0], [0, -k], [0, 0], [k, 0], [0, 0], [0, k], [0, 0]]
    outs = [[0, 0], [k, 0], [0, 0], [0, k], [0, 0], [-k, 0], [0, 0], [0, -k]]
    return shape(vs, ins, outs, True)


def arc(cx, cy, r, a0, a1, prefix=None, suffix=None):
    """open path: optional straight prefix points, arc a0→a1 (degrees, y down), optional suffix points"""
    segs = max(1, int(math.ceil(abs(a1 - a0) / 90.0)))
    da = (a1 - a0) / segs
    k = 4.0 / 3.0 * math.tan(math.radians(da) / 4.0) * r * U
    vs, ins, outs = [], [], []
    for p in prefix or []:
        vs.append(P(*p)); ins.append([0, 0]); outs.append([0, 0])
    for i in range(segs + 1):
        a = math.radians(a0 + da * i)
        x, y = cx + r * math.cos(a), cy + r * math.sin(a)
        tx, ty = -math.sin(a), math.cos(a)
        vs.append(P(x, y))
        ins.append([round(-tx * k, 3), round(-ty * k, 3)] if i > 0 else [0, 0])
        outs.append([round(tx * k, 3), round(ty * k, 3)] if i < segs else [0, 0])
    for p in suffix or []:
        vs.append(P(*p)); ins.append([0, 0]); outs.append([0, 0])
    return shape(vs, ins, outs, False)


def star4(cx, cy, r):
    """SF 'sparkle': 4-point star with concave sides (quadratic edges through c + (v + n - 2c) * 0.28)"""
    pts = [(cx, cy - r), (cx + r, cy), (cx, cy + r), (cx - r, cy)]
    vs, ins, outs = [], [None] * 4, []
    for i, (x, y) in enumerate(pts):
        nx, ny = pts[(i + 1) % 4]
        qx, qy = cx + (x + nx - 2 * cx) * 0.28, cy + (y + ny - 2 * cy) * 0.28
        vs.append(P(x, y))
        outs.append([round((qx - x) * 2 / 3 * U, 3), round((qy - y) * 2 / 3 * U, 3)])
        ins[(i + 1) % 4] = [round((qx - nx) * 2 / 3 * U, 3), round((qy - ny) * 2 / 3 * U, 3)]
    return shape(vs, ins, outs, True)


def stroke(w=SW):
    return {"ty": "st", "c": {"a": 0, "k": [1, 1, 1, 1]}, "o": {"a": 0, "k": 100}, "w": {"a": 0, "k": round(w, 2)},
            "lc": 2, "lj": 2, "ml": 4}


def fill():
    return {"ty": "fl", "c": {"a": 0, "k": [1, 1, 1, 1]}, "o": {"a": 0, "k": 100}, "r": 1}


def kf(frames, dims):
    """frames: [(t, value)] → animated property with iOS spring-ish easing"""
    if len(frames) == 1:
        return {"a": 0, "k": frames[0][1]}
    out = []
    for i, (t, v) in enumerate(frames):
        v = v if isinstance(v, list) else [v]
        e = {"t": t, "s": v}
        if i < len(frames) - 1:
            e["i"] = {"x": [0.35] * dims, "y": [1] * dims}
            e["o"] = {"x": [0.45] * dims, "y": [0] * dims}
        out.append(e)
    return {"a": 1, "k": out}


def tr(p=(0, 0), a=(0, 0), s=None, r=None, o=None):
    return {"ty": "tr", "p": {"a": 0, "k": list(p)}, "a": {"a": 0, "k": list(a)},
            "s": s or {"a": 0, "k": [100, 100]}, "r": r or {"a": 0, "k": 0},
            "o": o or {"a": 0, "k": 100}, "sk": {"a": 0, "k": 0}, "sa": {"a": 0, "k": 0}}


def group(items, name, t=None):
    return {"ty": "gr", "nm": name, "it": items + [t or tr()]}


BOUNCE = [(0, [100, 100]), (9, [84, 84]), (21, [108, 108]), (33, [100, 100])]


def bounce(delay=0, lo=84, hi=108):
    return kf([(delay, [100, 100]), (delay + 9, [lo, lo]), (delay + 21, [hi, hi]), (delay + 33, [100, 100])], 2)


def tab_squash_scale():
    """Official iOS 13.5 TabChats squash-and-stretch scale envelope."""
    return kf([
        (1, [100, 100]),
        (9, [92, 80]),
        (20, [105, 112]),
        (28, [100, 95]),
        (36, [100, 100]),
    ], 2)


def tab_hop_pos(ax, ay):
    """Official iOS 13.5 TabChats vertical hop envelope (+38 -> -24 -> +6 -> 0 on 512px canvas)."""
    cx, cy = C + ax, C + ay
    return {
        "a": 1,
        "k": [
            {"t": 0, "s": [cx, cy, 0], "i": {"x": 0.4, "y": 1}, "o": {"x": 0.3, "y": 0}, "to": [0, 0, 0], "ti": [0, 0, 0]},
            {"t": 8, "s": [cx, cy + 38, 0], "i": {"x": 0.7, "y": 1}, "o": {"x": 0.6, "y": 0}, "to": [0, 0, 0], "ti": [0, 0, 0]},
            {"t": 19, "s": [cx, cy - 24, 0], "i": {"x": 0.4, "y": 1}, "o": {"x": 0.3, "y": 0}, "to": [0, 0, 0], "ti": [0, 0, 0]},
            {"t": 27, "s": [cx, cy + 6, 0], "i": {"x": 0.7, "y": 1}, "o": {"x": 0.3, "y": 0}, "to": [0, 0, 0], "ti": [0, 0, 0]},
            {"t": 34, "s": [cx, cy, 0]},
        ],
    }


def wobble(a, delay=0):
    return kf([(delay, 0), (delay + 10, -a), (delay + 22, a * 0.55), (delay + 34, 0)], 1)


def layer(name, groups, s=None, r=None, p=None, anchor=(0, 0)):
    ks = {"o": {"a": 0, "k": 100}, "r": r or {"a": 0, "k": 0},
          "p": p or {"a": 0, "k": [C + anchor[0], C + anchor[1], 0]}, "a": {"a": 0, "k": [anchor[0], anchor[1], 0]},
          "s": s or {"a": 0, "k": [100, 100, 100]}}
    return {"ddd": 0, "ind": 1, "ty": 4, "nm": name, "sr": 1, "ks": ks, "ao": 0, "shapes": groups,
            "ip": 0, "op": OP, "st": 0, "bm": 0}


def s3(prop):
    """2-d scale keyframes → 3-d layer scale"""
    if prop["a"] == 0:
        return {"a": 0, "k": prop["k"] + [100]}
    k = []
    for e in prop["k"]:
        e2 = dict(e)
        e2["s"] = e["s"] + [100]
        if "i" in e:
            e2["i"] = {"x": e["i"]["x"] + [0.35], "y": e["i"]["y"] + [1]}
            e2["o"] = {"x": e["o"]["x"] + [0.45], "y": e["o"]["y"] + [0]}
        k.append(e2)
    return {"a": 1, "k": k}


def anim(name, groups, extra_r=None, anchor=(0, 0)):
    return {"v": "4.8.0", "fr": 60, "ip": 0, "op": OP, "w": 512, "h": 512, "nm": name, "ddd": 0, "assets": [],
            "layers": [layer(name, groups, s=s3(tab_squash_scale()), r=extra_r, p=tab_hop_pos(*anchor), anchor=anchor)]}


def pt(x, y):
    q = P(x, y)
    return q


# ------------------------------------------------------------------------------------------------ glyphs
def g_music():
    # SF "music.note.2" (beamed quavers).  33h5 #5: the 33f glyph was ~16 units tall with flat 2.85x2.3 heads and
    # read as squashed next to the other tab icons; now ~18.4 units tall with SF's rounder heads (like the iOS Music tab)
    Y = lambda y: 12 + (y - 12) * 1.12
    beam = poly([(8.6, Y(6.4)), (19.6, Y(3.6)), (19.6, Y(6.9)), (8.6, Y(9.7))], closed=True)
    heads = [ellipse(6.3, Y(17.6), 2.9, 2.55), ellipse(17.3, Y(15.4), 2.9, 2.55)]
    stems = [line(8.6, Y(7.2), 8.6, Y(17.4)), line(19.6, Y(4.4), 19.6, Y(15.2))]
    return [group([beam, fill()], "beam"), group(heads + [fill()], "heads"), group(stems + [stroke(1.75 * U)], "stems")]


def g_saved():
    # 33h5 #4: SF "bookmark.fill" — the tab used R.raw.saved_messages, the round bulletin badge of Android Telegram
    # (a white disc with a small bookmark cut out), which looked nothing like the other filled tab glyphs
    r = 2.6
    k = r * K * U
    vs = [P(5.2 + r, 2.4), P(18.8 - r, 2.4), P(18.8, 2.4 + r), P(18.8, 21.0), P(12.0, 16.2), P(5.2, 21.0), P(5.2, 2.4 + r)]
    ins = [[-k, 0], [0, 0], [0, -k], [0, 0], [0, 0], [0, 0], [0, 0]]
    outs = [[0, 0], [k, 0], [0, 0], [0, 0], [0, 0], [0, 0], [0, -k]]
    mark = shape(vs, ins, outs, True)
    return [group([mark, fill(), stroke(1.2 * U)], "bookmark",
                  tr(p=P(12, 2.4), a=P(12, 2.4), s=kf([(0, [100, 100]), (10, [100, 86]), (22, [100, 106]), (32, [100, 100])], 2)))]


def g_news():
    page = rrect(2.6, 3.6, 15.6, 16.8, 2.4)
    spine = arc(19.7, 18.9, 1.5, 0, 90, prefix=[(18.2, 7.4), (21.2, 7.4), (21.2, 18.9)]) if False else \
        poly([(18.2, 7.4), (21.4, 7.4), (21.4, 18.6)])
    tail = arc(19.6, 18.6, 1.8, 0, 90)
    head = rrect(5.6, 6.8, 4.6, 4.2, 0.9)
    lines = [line(12.6, 7.4, 15.4, 7.4), line(12.6, 10.4, 15.4, 10.4), line(5.8, 13.8, 15.4, 13.8),
             line(5.8, 16.9, 15.4, 16.9)]
    return [group([page, spine, tail] + lines + [stroke()], "paper"), group([head, fill()], "headline")]


def g_spark():
    big = group([star4(10.2, 13.2, 7.6), fill()], "big",
                tr(p=P(10.2, 13.2), a=P(10.2, 13.2), s=bounce(4, 70, 112)))
    s1 = group([star4(18.6, 5.4, 3.5), fill()], "s1", tr(p=P(18.6, 5.4), a=P(18.6, 5.4), s=bounce(8, 40, 125)))
    s2 = group([star4(19.4, 17.6, 2.4), fill()], "s2", tr(p=P(19.4, 17.6), a=P(19.4, 17.6), s=bounce(12, 30, 130)))
    return [big, s1, s2]


def g_globe():
    outer = circle(12, 12, 9.2)
    mer = ellipse(12, 12, 4.0, 9.2)
    eq = line(2.8, 12, 21.2, 12)
    lat1 = line(4.3, 7.4, 19.7, 7.4)
    lat2 = line(4.3, 16.6, 19.7, 16.6)
    m = group([mer, stroke()], "meridian",
              tr(p=P(12, 12), a=P(12, 12), s=kf([(0, [100, 100]), (14, [20, 100]), (30, [100, 100])], 2)))
    return [m, group([outer, eq, lat1, lat2, stroke()], "globe")]


def g_game():
    body = rrect(2.2, 6.8, 19.6, 11.6, 5.8)
    dpad = [line(7.6, 10.4, 7.6, 14.8), line(5.4, 12.6, 9.8, 12.6)]
    btn = group([circle(15.6, 11.3, 1.15), circle(17.9, 13.9, 1.15), fill()], "buttons",
                tr(p=P(16.7, 12.6), a=P(16.7, 12.6), s=bounce(10, 60, 130)))
    return [btn, group([body] + dpad + [stroke()], "pad")]


def g_bag():
    body = rrect(3.8, 8.0, 16.4, 13.4, 2.6)
    handle = arc(12, 7.2, 3.6, 180, 360, prefix=[(8.4, 10.6)], suffix=[(15.6, 10.6)])
    h = group([handle, stroke()], "handle",
              tr(p=P(12, 8), a=P(12, 8), s=kf([(0, [100, 100]), (10, [100, 82]), (22, [100, 108]), (32, [100, 100])], 2)))
    return [h, group([body, stroke()], "bag")]


def g_bolt():
    pts = [(13.6, 2.2), (4.8, 13.6), (11.4, 13.6), (10.2, 21.8), (19.2, 10.2), (12.6, 10.2)]
    b = poly(pts, closed=True)
    return [group([b, fill(), stroke(1.2 * U)], "bolt",
                  tr(o=kf([(0, 100), (6, 35), (12, 100), (18, 55), (26, 100)], 1)))]


def g_wand():
    stick = line(4.0, 20.0, 14.6, 9.4)
    tip = line(14.6, 9.4, 17.2, 6.8)
    stars = [group([star4(19.4, 11.6, 2.2), fill()], "st1", tr(p=P(19.4, 11.6), a=P(19.4, 11.6), s=bounce(10, 30, 130))),
             group([star4(12.6, 4.2, 2.0), fill()], "st2", tr(p=P(12.6, 4.2), a=P(12.6, 4.2), s=bounce(14, 30, 130))),
             group([star4(19.8, 3.6, 1.6), fill()], "st3", tr(p=P(19.8, 3.6), a=P(19.8, 3.6), s=bounce(6, 30, 130)))]
    return stars + [group([stick, stroke()], "stick"), group([tip, stroke(2.9 * U)], "tip")]


def g_grid():
    out = []
    for i, (x, y) in enumerate([(3.4, 3.4), (13.0, 3.4), (3.4, 13.0), (13.0, 13.0)]):
        cx, cy = x + 3.8, y + 3.8
        out.append(group([rrect(x, y, 7.6, 7.6, 2.2), stroke()], "sq%d" % i,
                         tr(p=P(cx, cy), a=P(cx, cy), s=bounce(i * 3, 70, 112))))
    return out


ICONS = {
    "ios_tab_music": (g_music, wobble(9)),
    "ios_tab_saved": (g_saved, None),
    "ios_tab_bot_spark": (g_spark, None),
    "ios_tab_bot_globe": (g_globe, wobble(8)),
    "ios_tab_bot_game": (g_game, wobble(7)),
    "ios_tab_bot_bag": (g_bag, None),
    "ios_tab_bot_bolt": (g_bolt, wobble(6)),
    "ios_tab_bot_wand": (g_wand, wobble(14)),
    "ios_tab_bot_grid": (g_grid, None),
}

if __name__ == "__main__":
    out_dir = sys.argv[1]
    for name, (fn, rot) in ICONS.items():
        data = anim(name, fn(), extra_r=rot)
        with open(os.path.join(out_dir, name + ".json"), "w") as f:
            json.dump(data, f, separators=(",", ":"))
        print(name, os.path.getsize(os.path.join(out_dir, name + ".json")))
