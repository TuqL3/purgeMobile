"""Generates Purge's three Lottie animations (hand-authored vector shapes). Usage: python3 gen.py OUT_DIR"""
import json, math, os, sys

FR = 60
BLUE = [0x1E / 255, 0x4F / 255, 0xE0 / 255, 1]
LIGHT = [0xB6 / 255, 0xC4 / 255, 0xFF / 255, 1]
GREEN = [0x2E / 255, 0x9D / 255, 0x4F / 255, 1]
WHITE = [1, 1, 1, 1]
EASE_OUT = ({"x": 0.2, "y": 1}, {"x": 0.4, "y": 0})
EASE_IO = ({"x": 0.4, "y": 1}, {"x": 0.6, "y": 0})
LIN = ({"x": 1, "y": 1}, {"x": 0, "y": 0})


def r(v):
    return round(v, 2) if isinstance(v, float) else v


def st(v):
    return {"a": 0, "k": [r(x) for x in v] if isinstance(v, list) else r(v)}


def anim(kfs, ease=EASE_OUT):
    """kfs: [(t, value) | (t, value, 'hold')]; last keyframe carries only t and s."""
    out = []
    for i, kf in enumerate(kfs):
        t, v = kf[0], kf[1]
        k = {"t": t, "s": [r(x) for x in v] if isinstance(v, list) else [r(v)]}
        if i < len(kfs) - 1:
            if len(kf) > 2:
                k["h"] = 1
            else:
                k["i"], k["o"] = ease
        out.append(k)
    return {"a": 1, "k": out}


def tr(p=(0, 0), s=100, rot=0, o=100):
    return {"ty": "tr", "p": st(list(p)), "a": st([0, 0]), "s": st([s, s]) if not isinstance(s, dict) else s,
            "r": st(rot) if not isinstance(rot, dict) else rot, "o": st(o) if not isinstance(o, dict) else o}


def ell(d, p=(0, 0)):
    return {"ty": "el", "p": st(list(p)), "s": st([d, d])}


def path(vs, closed=False):
    z = [[0, 0]] * len(vs)
    return {"ty": "sh", "ks": {"a": 0, "k": {"i": z, "o": z, "v": [[r(x), r(y)] for x, y in vs], "c": closed}}}


def fill(c, o=100):
    return {"ty": "fl", "c": st(c), "o": st(o), "r": 1}


def stroke(c, w, o=100):
    return {"ty": "st", "c": st(c), "o": st(o), "w": st(w), "lc": 2, "lj": 2}


def trim(e, s=None):
    return {"ty": "tm", "s": s if s is not None else st(0), "e": e, "o": st(0), "m": 1}


def group(items, t=None):
    return {"ty": "gr", "it": items + [t or tr()]}


def layer(ind, name, shapes, op, p=(100, 100), s=None, o=None, rot=None):
    ks = {"o": o or st(100), "r": rot or st(0), "p": st([p[0], p[1], 0]) if isinstance(p, tuple) else p,
          "a": st([0, 0, 0]), "s": s or st([100, 100, 100])}
    return {"ddd": 0, "ind": ind, "ty": 4, "nm": name, "sr": 1, "ks": ks, "ao": 0, "shapes": shapes,
            "ip": 0, "op": op, "st": 0, "bm": 0}


def comp(name, op, layers):
    # Lottie draws the first layer on top.
    return {"v": "5.7.4", "fr": FR, "ip": 0, "op": op, "w": 200, "h": 200, "nm": name, "ddd": 0, "assets": [], "layers": layers}


def sparkle(size):
    w = size * 0.24
    return path([(0, -size), (w, -w), (size, 0), (w, w), (0, size), (-w, w), (-size, 0), (-w, -w)], True)


def s3(v):
    return [v, v, 100]


# 1. Scanning: magnifier circling over two expanding rings. Loops; frame 0 == last frame.
def scan():
    op = 96
    half = op // 2

    def ring(ind, offset):
        a, b = 30, 100  # scale range
        oa, ob = 70, 0  # opacity range
        if offset == 0:
            sc = anim([(0, s3(a)), (op, s3(b))], LIN)
            oo = anim([(0, oa), (op, ob)], LIN)
        else:  # starts half way through, wraps at `half`
            mid, omid = (a + b) / 2, (oa + ob) / 2
            sc = anim([(0, s3(mid)), (half, s3(b), "h"), (half + 0.5, s3(a)), (op, s3(mid))], LIN)
            oo = anim([(0, omid), (half, ob, "h"), (half + 0.5, oa), (op, omid)], LIN)
        return layer(ind, f"ring{ind}", [group([ell(176), stroke(BLUE, 5)])], op, s=sc, o=oo)

    # Magnifier: lens centred on the layer origin, handle to the lower right.
    lens = group([ell(64), fill(BLUE, 22)])
    rim = group([ell(64), stroke(BLUE, 11)])
    handle = group([path([(24, 24), (48, 48)]), stroke(BLUE, 14)])
    glint = group([{"ty": "sh", "ks": {"a": 0, "k": {"i": [[0, 0], [-10, 0]], "o": [[0, -12], [0, 0]],
                                                    "v": [[-17, 4], [-4, -17]], "c": False}}}, stroke(BLUE, 5, 70)])
    c = 92  # lens centre sits up-left so the whole magnifier is centred
    pos = anim([(0, [c, c, 0]), (24, [c + 10, c - 6, 0]), (48, [c, c - 12, 0]), (72, [c - 10, c - 6, 0]), (op, [c, c, 0])], EASE_IO)
    mag = layer(1, "magnifier", [glint, handle, rim, lens], op, p=pos)
    return comp("scan", op, [mag, ring(2, 0), ring(3, half)])


# 2. Cleaning: a swoosh sweeps across, then three sparkles pop in and stay. Plays once.
def clean():
    op = 84
    swoosh_path = {"ty": "sh", "ks": {"a": 0, "k": {"i": [[0, 0], [-50, 10], [0, 0]], "o": [[40, 40], [50, -10], [0, 0]],
                                                    "v": [[22, 120], [100, 150], [178, 96]], "c": False}}}
    swoosh = layer(4, "swoosh", [group([swoosh_path, stroke(BLUE, 12, 55),
                                         trim(anim([(0, 0), (26, 100)], EASE_IO), anim([(10, 0), (40, 100)], EASE_IO))])], op, p=(0, 0))
    dust = []
    for i, (x, y, d) in enumerate([(60, 150, 10), (88, 162, 7), (120, 158, 9)]):
        o = anim([(6 + i * 4, 0), (14 + i * 4, 80), (40 + i * 4, 0)], LIN)
        p = anim([(6 + i * 4, [x, y, 0]), (40 + i * 4, [x - 8, y + 14, 0])], EASE_OUT)
        dust.append(layer(5 + i, f"dust{i}", [group([ell(d), fill(LIGHT)])], op, p=p, o=o))

    def spark(ind, x, y, size, color, t0, final=100):
        sc = anim([(t0, s3(0)), (t0 + 14, s3(final * 1.25)), (t0 + 26, s3(final))], EASE_OUT)
        rot = anim([(t0, -45), (t0 + 26, 0)], EASE_OUT)
        return layer(ind, f"spark{ind}", [group([sparkle(size), fill(color)])], op, p=(x, y), s=sc, rot=rot)

    return comp("clean", op, [spark(1, 100, 86, 52, BLUE, 22), spark(2, 152, 50, 24, GREEN, 34), spark(3, 52, 52, 18, BLUE, 44),
                              swoosh] + dust)


# 3. Done: green disc pops, check draws itself, a ring of short rays bursts out and fades. Plays once.
def done():
    op = 72
    disc = layer(9, "disc", [group([ell(120), fill(GREEN)])], op,
                 s=anim([(0, s3(0)), (14, s3(112)), (24, s3(100))], EASE_OUT))
    check = layer(1, "check", [group([path([(-28, 2), (-8, 22), (30, -18)]), stroke(WHITE, 13),
                                      trim(anim([(14, 0), (34, 100)], EASE_IO))])], op)
    rays = []
    for i in range(8):
        a = math.radians(i * 45 - 90)
        x1, y1, x2, y2 = 70 * math.cos(a), 70 * math.sin(a), 92 * math.cos(a), 92 * math.sin(a)
        t0 = 16
        rays.append(group([path([(x1, y1), (x2, y2)]), stroke(GREEN if i % 2 == 0 else BLUE, 7),
                           trim(anim([(t0, 0), (t0 + 12, 100)], EASE_OUT), anim([(t0 + 6, 0), (t0 + 22, 100)], EASE_OUT))]))
    burst = layer(2, "burst", rays, op)
    return comp("done", op, [check, burst, disc])


if __name__ == "__main__":
    out = sys.argv[1]
    for name, c in [("anim_scan", scan()), ("anim_clean", clean()), ("anim_done", done())]:
        f = os.path.join(out, name + ".json")
        with open(f, "w") as fh:
            json.dump(c, fh, separators=(",", ":"))
        print(name, os.path.getsize(f), "bytes")
