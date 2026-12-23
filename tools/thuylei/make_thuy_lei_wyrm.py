"""Builds the great dragon that takes Thuy Lei's place in the second phase: a long, armoured, wingless serpent in the
colours of his robe. Black plated hide edged in gold, crimson silk for its frill, fins and ribbons, antlers and a crown
of spikes swept back from a snarling skull, long whiskers, a pearl held in one claw, and a heavy armoured tail ending in
a spiked club and a fan of silk.
Run from the project folder:
    python tools/thuylei/make_thuy_lei_wyrm.py

Writes models/thuylei/thuy_lei_wyrm.bbmodel, laid out in a gliding pose facing north (-z), one group per part that
will move on its own (head, jaw, eyes, each leg, the ribbons, the body in segments), and beside each a <part>_glow group
of what on it glows; then converts it for the game with tools/shared/convert_bbmodel.py.
"""
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import make_thuy_lei as base
from make_thuy_lei import PARTS, JOINTS, bone

base.SHEET = 2048
STEP = 10.0
SEGMENTS = 54
TAIL = SEGMENTS * STEP
# Laid out dead straight, for the game to bend along the dragon's flight; False gives a curved pose to look at
STRAIGHT = '--curved' not in sys.argv

base.PALETTE.update({
    "hide": [(22, 21, 28), (28, 27, 35), (34, 33, 42)],
    "hide_lit": [(44, 42, 54), (54, 52, 66), (64, 62, 78)],
    "hide_dark": [(10, 9, 13), (14, 13, 18)],
    "horn": [(26, 22, 30), (34, 29, 38), (44, 38, 50)],
    "gold": [(122, 92, 40), (150, 114, 50), (178, 140, 66)],
    "gold_dark": [(70, 52, 26), (84, 62, 30)],
    "gold_lit": [(204, 166, 86), (222, 186, 104)],
    "silk": [(96, 12, 22), (112, 16, 26), (128, 20, 32)],
    "silk_dark": [(54, 8, 14), (66, 10, 18)],
    "silk_lit": [(152, 26, 36), (170, 34, 42)],
    # the wings: one deep, near-black crimson, plain
    "wing": [(34, 5, 10), (38, 6, 11), (42, 7, 12)],
    "tooth": [(206, 196, 176), (224, 214, 194)],
    "eye": [(255, 40, 30), (255, 90, 50)],
    "spark": [(255, 196, 90), (255, 220, 140)],
    "slit": [(6, 4, 5)],
    "mouth": [(60, 8, 14), (74, 10, 18)],
    # what glows: drawn again full bright, in a layer of its own
    "glow": [(255, 34, 44), (255, 58, 52), (240, 24, 40)],
    "glow_hot": [(255, 150, 96), (255, 186, 124), (255, 210, 150)],
})
# Shapes of these materials go into a <part>_glow group of their own, drawn full bright over the rest
GLOWING = ("glow", "glow_hot")


def add(a, b):
    return tuple(p + q for p, q in zip(a, b))


def sub(a, b):
    return tuple(p - q for p, q in zip(a, b))


def mul(a, k):
    return tuple(p * k for p in a)


def dot(a, b):
    return sum(p * q for p, q in zip(a, b))


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def unit(a):
    n = math.sqrt(dot(a, a)) or 1.0
    return mul(a, 1.0 / n)


def spine(s):
    """Where the middle of the body is, s pixels along it from the base of the neck."""
    if STRAIGHT:
        return (0.0, 0.0, s)
    s = max(s, -1.0)
    sway = (max(s, 0.0) / TAIL) ** 1.3
    return (16.0 * math.sin(s / 75.0) * sway, 13.0 * math.sin(s / 58.0 + 0.5) + 10.0 * (max(s, 0.0) / TAIL) ** 2, s)


class Frame:
    """A place on the spine: x across it, y up from it, z back along it."""

    def __init__(self, s, pitch=0.0):
        self.o = spine(s)
        t = unit(sub(spine(s + 1.0), spine(s - 1.0)))
        up = unit(sub((0.0, 1.0, 0.0), mul(t, t[1])))
        if pitch:
            t, up = (unit(add(mul(t, math.cos(pitch)), mul(up, -math.sin(pitch)))),
                     unit(add(mul(up, math.cos(pitch)), mul(t, math.sin(pitch)))))
        self.t, self.u = t, up
        self.r = unit(cross(t, up))

    def at(self, x, y, z=0.0):
        return add(add(add(self.o, mul(self.r, x)), mul(self.u, y)), mul(self.t, z))

    def put(self, part, material, a, b, width, depth, over=0.3):
        bone(part, material, self.at(*a), self.at(*b), width, depth, over, face=self.u)


def new(name, joint):
    PARTS[name] = []
    JOINTS[name] = tuple(joint)


def radius(s):
    """Half the thickness of the body: slim at the neck, deepest at the chest, tapering to a point."""
    if s < 90:
        return 1.25 * (5.0 + 5.5 * math.sin(math.pi * 0.5 * min(1.0, s / 70.0)))
    # Full and heavy most of the way back, thinning only toward the club at the end
    return max(2.8, 13.0 - 10.2 * ((s - 90) / (TAIL - 90)) ** 1.25)


def segment(i):
    name = f"seg{i}"
    s = i * STEP + STEP / 2
    r = radius(s)
    f = Frame(s)
    new(name, f.o)
    h = STEP / 2 + 0.2
    # the core and, over it, the plates of the back
    f.put(name, "hide", (0, 0, -h), (0, 0, h), r * 1.85, r * 1.7)
    f.put(name, "hide_dark", (0, -r * 0.3, -h), (0, -r * 0.3, h), r * 1.95, r * 0.9)
    if r < 2.4:
        f.put(name, "silk", (0, r * 0.9, -h), (0, r * 0.9 + 1.4, h), 0.5, 1.4)
        for side in (-1, 1):
            f.put(name, "horn", (side * r, 0, -2.0), (side * (r + 3.2), -0.4, 4.0), 0.9, 0.9)
            f.put(name, "gold", (side * (r + 2.6), -0.3, 2.4), (side * (r + 3.3), -0.4, 4.2), 1.1, 1.1)
        return
    back = r * 0.82
    f.put(name, "hide_lit", (0, back, -h), (0, back, h - 1.2), r * 1.3, r * 0.5)
    f.put(name, "gold", (0, back + r * 0.28, -h), (0, back + r * 0.28, -h + 1.4), r * 1.36, 0.55)
    f.put(name, "gold_dark", (0, back + r * 0.28, h - 3.0), (0, back + r * 0.28, h - 1.6), r * 1.1, 0.4)
    for side in (-1, 1):
        # two rows of overlapping side plates, the lower ones staggered half a step
        for row, (y, lo, hi, material) in enumerate(((r * 0.5, -h, 0.5, "hide_lit"), (r * 0.5, 0.5, h, "hide"),
                                                    (-r * 0.05, -h + 2.5, h, "hide_lit"),
                                                    (-r * 0.05, -h, -h + 2.5, "hide"))):
            f.put(name, material, (side * r * 0.96, y, lo), (side * r * 0.96, y, hi), 1.3, r * 0.5)
            f.put(name, "gold_dark", (side * r * 1.02, y, hi - 0.6), (side * r * 1.02, y, hi - 0.15), 0.5, r * 0.5)
        f.put(name, "silk_dark", (side * r * 0.9, -r * 0.45, -h), (side * r * 0.9, -r * 0.45, h), 1.0, r * 0.28)
        if i % 3 == 1:
            # a crimson pendant hanging off the flank, gold at its foot
            f.put(name, "silk", (side * r, -r * 0.2, 0.0), (side * (r + 2.4), -r - 7.0, 3.0), 2.4, 0.5)
            f.put(name, "gold", (side * (r + 2.4), -r - 7.0, 3.0), (side * (r + 2.6), -r - 8.2, 3.2), 2.8, 0.7)
    # the belly: broad gold scutes with a lighter edge to each
    f.put(name, "gold_dark", (0, -r * 0.92, -h), (0, -r * 0.92, h), r * 1.2, r * 0.3)
    f.put(name, "gold", (0, -r * 1.02, -h + 0.5), (0, -r * 1.02, h - 1.4), r * 1.05, r * 0.2)
    f.put(name, "gold_lit", (0, -r * 1.1, h - 1.4), (0, -r * 1.1, h - 0.6), r * 1.0, r * 0.14)
    # the ridge: a blade on every segment with silk stretched between
    tall = 3.2 + r * 0.85
    f.put(name, "horn", (0, r * 0.95, -2.5), (0, r * 0.95 + tall, 3.0), 1.0, 1.0)
    f.put(name, "gold", (0, r * 0.95 + tall - 0.4, 2.4), (0, r * 0.95 + tall + 0.9, 3.4), 1.1, 1.1)
    f.put(name, "silk", (0, r * 0.95 + tall * 0.2, 3.0), (0, r * 0.95 + tall * 0.2, 7.2), 0.4, tall * 0.55)
    f.put(name, "silk_lit", (0, r * 0.95 + tall * 0.08, 3.0), (0, r * 0.95 + tall * 0.08, 7.2), 0.5, tall * 0.2)
    detail(f, name, i, r, h, back)
    glow(f, name, i, r, h, back)
    if i >= 12:
        tail_detail(f, name, i, r, h, back)
    if i % 4 == 0:
        # a gold ring round the body
        f.put(name, "gold", (0, 0, -h), (0, 0, -h + 1.0), r * 2.0, r * 1.84)
        f.put(name, "gold_lit", (0, r * 0.93, -h - 0.15), (0, r * 0.93, -h + 1.1), r * 1.2, 0.4)


def detail(f, name, i, r, h, back):
    """Rivets, a scalloped second tier to the back plate, an engraved line down each flank and small side spurs."""
    f.put(name, "hide_lit", (0, back - r * 0.12, h - 2.0), (0, back - r * 0.12, h + 0.3), r * 1.55, r * 0.3)
    f.put(name, "gold_dark", (0, back - r * 0.3, h - 0.4), (0, back - r * 0.3, h + 0.35), r * 1.6, r * 0.12)
    # small overlapping scales across the back, staggered row to row
    for row, z in enumerate((-h + 0.4, -h + 3.4, h - 3.2)):
        for k, x in enumerate((-0.82, -0.41, 0.0, 0.41, 0.82) if row % 2 == 0 else (-0.62, -0.2, 0.2, 0.62)):
            f.put(name, "hide_lit" if (k + row) % 2 == 0 else "hide", (x * r, back + r * 0.3, z),
                  (x * r, back + r * 0.3, z + 2.8), r * 0.36, 0.5)
            f.put(name, "gold_dark", (x * r, back + r * 0.3, z + 2.8), (x * r, back + r * 0.3, z + 3.2), r * 0.36, 0.5)
    for side in (-1, 1):
        for row, y in enumerate((r * 0.75, r * 0.32, -r * 0.12, -r * 0.5)):
            for z in ((-h + 0.2, 0.0) if row % 2 == 0 else (-h + 2.7, 2.6)):
                f.put(name, "hide_lit" if row % 2 == 0 else "hide", (side * r * 1.03, y, z), (side * r * 1.03, y, z + 2.4),
                      0.5, r * 0.2)
                f.put(name, "gold_dark", (side * r * 1.04, y - r * 0.1, z), (side * r * 1.04, y - r * 0.1, z + 2.4), 0.4,
                      0.35)
        f.put(name, "horn", (0, r * 0.95, 1.5), (0, r * 0.95 + (3.2 + r * 0.85) * 0.5, 4.8), 0.7, 0.7)
        for z in (-h + 0.8, h - 3.0):
            f.put(name, "gold_lit", (side * r * 0.62, back + r * 0.3, z), (side * r * 0.62, back + r * 0.3, z + 0.8),
                  0.9, 0.9)
        f.put(name, "silk", (side * r * 1.0, r * 0.18, -h), (side * r * 1.0, r * 0.18, h), 0.5, 0.5)
        f.put(name, "silk_lit", (side * r * 1.0, r * 0.18, -h + 1.0), (side * r * 1.0, r * 0.18, -h + 2.0), 0.7, 0.7)
        f.put(name, "gold_lit", (side * r * 1.04, r * 0.5, 0.2), (side * r * 1.04, r * 0.5, 1.0), 0.8, 0.8)
        f.put(name, "gold_lit", (side * r * 1.04, -r * 0.05, -2.2), (side * r * 1.04, -r * 0.05, -1.4), 0.8, 0.8)
        f.put(name, "horn", (side * r * 0.72, back + r * 0.05, -1.0),
              (side * (r * 0.72 + 1.8), back + 2.6, 2.4), 0.8, 0.8)
        # fine scales: a row of small plates below the main ones, and ribs on the belly
        for z in (-3.2, -0.2, 2.8):
            f.put(name, "hide_dark", (side * r * 0.93, -r * 0.62, z), (side * r * 0.93, -r * 0.62, z + 2.4), 1.1,
                  r * 0.3)
            f.put(name, "gold_dark", (side * r * 0.6, -r * 0.98, z), (side * r * 0.6, -r * 0.98, z + 0.5), r * 0.5,
                  0.4)


def glow(f, name, i, r, h, back):
    """Crimson light from inside it: a line of it down the spine under the ridge, seams of it along the flanks
    between the plates, runes on every other segment, the tip of each ridge blade white hot, and the belly seams."""
    f.put(name, "glow", (0, back + r * 0.36, -h), (0, back + r * 0.36, h), 0.9, 0.4)
    tall = 3.2 + r * 0.85
    f.put(name, "glow_hot", (0, r * 0.95 + tall + 0.9, 2.6), (0, r * 0.95 + tall + 1.6, 3.2), 0.8, 0.8)
    for side in (-1, 1):
        f.put(name, "glow", (side * r * 1.05, r * 0.12, -h), (side * r * 1.05, r * 0.12, h), 0.4, 0.45)
        f.put(name, "glow", (side * r * 1.0, -r * 0.3, -h), (side * r * 1.0, -r * 0.3, h), 0.4, 0.3)
        if i % 2 == 0:
            # a rune: a short bar crossed by another
            f.put(name, "glow_hot", (side * r * 1.07, r * 0.48, -1.2), (side * r * 1.07, r * 0.48, 1.2), 0.4, 0.5)
            f.put(name, "glow", (side * r * 1.07, r * 0.3, 0.0), (side * r * 1.07, r * 0.66, 0.0), 0.4, 0.5)
    f.put(name, "glow", (0, -r * 1.06, h - 1.0), (0, -r * 1.06, h - 0.5), r * 1.0, 0.3)


def tail_detail(f, name, i, r, h, back):
    """The back half: spikes off the flanks, a keel of blades under it webbed with silk, a second row of blades along
    the back, extra bands of armour and a silk fin running down each side."""
    for side in (-1, 1):
        if i % 2 == 0:
            root = (side * r * 0.9, r * 0.25, -1.5)
            tip = (side * (r + 2.6 + r * 0.45), r * 0.55, 4.0)
            f.put(name, "horn", root, tip, 1.5, 1.5)
            f.put(name, "glow_hot", tip, (tip[0] + side * 0.8, tip[1] + 0.2, tip[2] + 1.8), 0.9, 0.9)
            f.put(name, "gold", root, (root[0] + side * 0.8, root[1], root[2] + 0.8), 2.2, 2.2)
        else:
            f.put(name, "horn", (side * r * 0.85, -r * 0.35, -1.0), (side * (r + 1.6 + r * 0.25), -r * 0.5, 3.0), 1.1,
                  1.1)
        # a twin row of blades down the back, either side of the ridge
        f.put(name, "horn", (side * r * 0.42, back + r * 0.3, -1.5), (side * r * 0.55, back + r * 0.3 + 2.0 + r * 0.35, 2.5),
              0.9, 0.9)
        f.put(name, "gold", (side * r * 0.55, back + r * 0.3 + 1.6 + r * 0.35, 2.0),
              (side * r * 0.57, back + r * 0.3 + 2.4 + r * 0.35, 2.8), 1.0, 1.0)
        # the side fin, a strip of silk along the flank
        f.put(name, "silk_dark" if i % 2 else "silk", (side * (r * 1.02 + 0.6), -r * 0.25, -h),
              (side * (r * 1.02 + 0.6), -r * 0.25, h), 0.5, r * 0.35)
        f.put(name, "gold_dark", (side * (r * 1.02 + 0.8), -r * 0.25 - r * 0.18, -h),
              (side * (r * 1.02 + 0.8), -r * 0.25 - r * 0.18, h), 0.5, 0.5)
    # the keel: a blade under every segment with silk stretched between
    deep = 2.0 + r * 0.45
    f.put(name, "horn", (0, -r * 1.05, -2.5), (0, -r * 1.05 - deep, 2.5), 1.1, 1.1)
    f.put(name, "silk", (0, -r * 1.05 - deep * 0.3, 2.5), (0, -r * 1.05 - deep * 0.3, 7.0), 0.4, deep * 0.6)
    f.put(name, "gold", (0, -r * 1.05 - deep + 0.4, 2.0), (0, -r * 1.05 - deep - 0.8, 2.8), 1.2, 1.2)
    if i % 2 == 0:
        f.put(name, "gold_dark", (0, 0, h - 1.2), (0, 0, h - 0.3), r * 2.02, r * 1.86)
        f.put(name, "hide_lit", (0, r * 0.2, h - 3.0), (0, r * 0.2, h - 1.2), r * 2.0, r * 1.5)


def chest():
    """Layered lames down the front of the chest like the robe, and a medallion."""
    for k, s in enumerate((44.0, 52.0, 60.0, 68.0, 76.0)):
        name = f"seg{int(s // STEP)}"
        f = Frame(s)
        r = radius(s)
        w = r * (1.05 - 0.07 * k)
        f.put(name, "hide_lit", (0, -r * 0.7, -3.8), (0, -r * 0.7, 3.8), w * 1.6, r * 0.5)
        f.put(name, "gold", (0, -r * 0.7 - 0.9, -3.8), (0, -r * 0.7 - 0.9, -2.6), w * 1.7, 0.7)
        f.put(name, "gold_dark", (0, -r * 0.7 - 0.5, 3.0), (0, -r * 0.7 - 0.5, 3.8), w * 1.5, 0.6)
        for x in (-0.6, 0.0, 0.6):
            f.put(name, "gold_lit", (x * w, -r * 0.7 - 1.2, -3.7), (x * w, -r * 0.7 - 1.2, -3.3), 0.7, 0.5)
    # a frill of silk blades round the neck, each edged in gold, and a collar of black plates
    for s, size in ((16.0, 0.8), (26.0, 1.0), (36.0, 1.2)):
        g = Frame(s)
        name = f"seg{int(s // STEP)}"
        q = radius(s)
        for side in (-1, 1):
            for up in (0.5, 1.0):
                tip = (side * (q + 8.0 * size), q * 0.2 + up * 7.0 * size, 5.0)
                g.put(name, "silk", (side * q * 0.8, q * 0.3, 0), tip, 1.0, 3.6 * size)
                g.put(name, "silk_lit", tip, (tip[0] + side * 1.8, tip[1] + 1.2, 8.0), 0.8, 1.8 * size)
                g.put(name, "gold", (side * q * 0.82, q * 0.3 + 1.6, 0), (tip[0], tip[1] + 1.6, 5.0), 0.5, 0.5)
        g.put(name, "gold", (0, 0, -4.5), (0, 0, -3.5), q * 2.1, q * 1.95)
        g.put(name, "hide_lit", (0, q * 0.6, -3.5), (0, q * 0.6, 3.5), q * 1.5, 1.6)
    f = Frame(60.0)
    r = radius(60.0)
    name = "seg6"
    f.put(name, "gold", (0, -r * 0.7 - 1.1, -1.6), (0, -r * 0.7 - 1.1, 1.6), 3.8, 3.8)
    f.put(name, "silk", (0, -r * 0.7 - 1.7, -0.9), (0, -r * 0.7 - 1.7, 0.9), 2.4, 2.4)
    f.put(name, "eye", (0, -r * 0.7 - 2.3, -0.4), (0, -r * 0.7 - 2.3, 0.4), 1.2, 1.2)


def leg(name, side, s, forward):
    k = 1.4
    f = Frame(s)
    r = radius(s)
    hip = f.at(side * r * 0.75, -r * 0.55, 0.0)
    new(name, hip)
    knee = f.at(side * (r + 7.0 * k), -r - 4.0 * k, 7.0 * k * forward)
    ankle = f.at(side * (r + 5.0 * k), -r - 15.0 * k, -3.0 * k * forward)
    bone(name, "hide", hip, knee, 6.5 * k, 6.5 * k, 2.0, face=f.u)
    bone(name, "gold", between3(hip, knee, 0.55), between3(hip, knee, 0.64), 7.2 * k, 7.2 * k, 0.0, face=f.u)
    bone(name, "hide_lit", knee, ankle, 4.6 * k, 4.6 * k, 1.6, face=f.u)
    bone(name, "gold", between3(knee, ankle, 0.1), between3(knee, ankle, 0.2), 5.4 * k, 5.4 * k, 0.0, face=f.u)
    bone(name, "gold_dark", between3(knee, ankle, 0.62), between3(knee, ankle, 0.7), 5.4 * k, 5.4 * k, 0.0, face=f.u)
    bone(name, "silk", knee, add(knee, mul(f.t, 6.0 * k * forward)), 1.4, 3.4, 0.0, face=f.u)  # the spur
    bone(name, "horn", ankle, add(ankle, mul(f.t, -5.0 * k)), 6.0 * k, 3.6 * k, 0.0, face=f.u)  # the foot
    for share in (0.18, 0.3, 0.42):
        bone(name, "hide_lit", between3(hip, knee, share), between3(hip, knee, share + 0.06), 7.0 * k, 7.0 * k, 0.0,
             face=f.u)
    for share in (0.3, 0.45):
        bone(name, "gold_dark", between3(knee, ankle, share), between3(knee, ankle, share + 0.04), 5.1 * k, 5.1 * k,
             0.0, face=f.u)
    bone(name, "gold", add(hip, mul(f.u, 2.0)), add(add(hip, mul(f.u, 2.0)), mul(f.t, 4.0 * forward)), 8.0, 3.0, 0.0,
         face=f.u)
    bone(name, "hide_lit", add(hip, mul(f.u, 4.0)), add(add(hip, mul(f.u, 4.0)), mul(f.t, 3.0 * forward)), 6.5, 2.0,
         0.0, face=f.u)
    for share in (0.15, 0.3, 0.45, 0.6, 0.75):
        fringe = between3(hip, knee, share)
        bone(name, "silk" if int(share * 20) % 2 else "silk_dark", add(fringe, mul(f.t, -2.8 * forward)),
             add(add(fringe, mul(f.t, -4.8 * forward)), mul(f.u, -5.0)), 1.2, 0.5, 0.0, face=f.u)
    anklet = add(ankle, mul(f.u, 1.2))
    bone(name, "silk", anklet, add(anklet, add(mul(f.r, side * 3.0), mul(f.u, -9.0))), 1.8, 0.5, 0.0, face=f.u)
    bone(name, "gold", add(anklet, add(mul(f.r, side * 3.0), mul(f.u, -9.0))),
         add(anklet, add(mul(f.r, side * 3.0), mul(f.u, -10.2))), 2.2, 1.0, 0.0, face=f.u)
    for dx in (-2.0, 0.0, 2.0):
        base_p = add(ankle, add(mul(f.r, dx * k), mul(f.t, -4.5 * k)))
        tip = add(add(base_p, mul(f.t, -3.5 * k)), add(mul(f.u, -2.5 * k), mul(f.r, dx * 0.3 * k)))
        bone(name, "gold", add(base_p, mul(f.t, 0.6)), add(base_p, mul(f.t, -0.4)), 2.2 * k, 2.2 * k, 0.0, face=f.u)
        bone(name, "hide_lit", base_p, tip, 1.8 * k, 1.8 * k, 0.2, face=f.u)
        bone(name, "gold_dark", between3(base_p, tip, 0.55), between3(base_p, tip, 0.65), 2.1 * k, 2.1 * k, 0.0,
             face=f.u)
        bone(name, "tooth", tip, add(tip, add(mul(f.t, -1.0), mul(f.u, -2.6 * k))), 1.1 * k, 1.1 * k, 0.2, face=f.u)
    bone(name, "tooth", ankle, add(add(ankle, mul(f.t, 3.0 * k)), mul(f.u, -3.0 * k)), 1.0 * k, 1.0 * k, 0.2, face=f.u)
    return f, ankle


def between3(a, b, share):
    return tuple(p + (q - p) * share for p, q in zip(a, b))


def pearl(f, ankle):
    """Held in the claws of the right fore leg: a glowing pearl on a gold setting."""
    centre = add(add(ankle, mul(f.t, -8.5)), mul(f.u, -4.0))
    for tilt in ((0, 0, 0), (0, 45, 0), (45, 0, 45)):
        base.block("right_arm", "spark", centre, (4.2, 4.2, 4.2), tilt)
    base.block("right_arm", "eye", centre, (2.2, 2.2, 2.2), (0, 45, 0))
    for dx in (-1, 1):
        bone("right_arm", "gold", add(centre, mul(f.r, dx * 2.4)), add(centre, add(mul(f.r, dx * 2.6), mul(f.u, -3.0))),
             0.7, 0.7, 0.0, face=f.u)


def wing(side):
    name = "right_wing" if side == 1 else "left_wing"
    s = 62.0
    f = Frame(s)
    r = radius(s)
    shoulder = (side * r * 0.7, r * 0.8, 0.0)
    new(name, f.at(*shoulder))

    def w(x, y, z):
        return f.at(side * x, y, z)

    elbow = w(r * 0.7 + 34.0, r * 0.8 + 22.0, 10.0)
    wrist = w(r * 0.7 + 72.0, r * 0.8 + 24.0, 24.0)
    tips = [w(r * 0.7 + 112.0, r * 0.8 + 36.0, -8.0), w(r * 0.7 + 130.0, r * 0.8 + 28.0, 20.0),
            w(r * 0.7 + 122.0, r * 0.8 + 18.0, 52.0), w(r * 0.7 + 96.0, r * 0.8 + 8.0, 80.0),
            w(r * 0.7 + 58.0, r * 0.8 + 2.0, 102.0)]
    root = w(r * 0.7 + 4.0, r * 0.8 - 2.0, 84.0)
    start = f.at(*shoulder)
    # silk first, so the bones lie over it: fans from the wrist to the gaps between the spars, scalloped at the edge,
    # and from the shoulder to the stretch between the wrist and the body
    panels = [(wrist, tips[j], tips[j + 1], True) for j in range(len(tips) - 1)]
    panels += [(wrist, tips[-1], root, True), (start, wrist, root, False)]
    for origin, a, b, scalloped in panels:
        count = 9
        previous = None
        for k in range(count + 1):
            frac = k / count
            reach = 0.8 + 0.2 * abs(2.0 * frac - 1.0) if scalloped else 1.0
            end = between3(origin, between3(a, b, frac), reach)
            if k < count:
                mid = between3(origin, between3(a, b, (k + 0.5) / count),
                               0.8 + 0.2 * abs(2.0 * (k + 0.5) / count - 1.0) if scalloped else 1.0)
                span = math.dist(a, b) / count
                dark = between3(origin, mid, 0.3)
                # plain dark membrane, blacker near the bones, with nothing laid over it
                bone(name, "hide_dark", origin, dark, span * 0.4, 0.5, 0.0, face=f.u)
                bone(name, "wing", dark, mid, span * 1.25, 0.5, 0.0, face=f.u)
            if scalloped and previous is not None:
                bone(name, "gold", previous, end, 0.9, 0.9, 0.2, face=f.u)
            previous = end
    # the bones of the arm and the spars, thin and black with gold at each joint
    bone(name, "horn", start, elbow, 6.2, 5.4, 1.5, face=f.u)
    bone(name, "horn", elbow, wrist, 4.6, 4.2, 1.5, face=f.u)
    for a, b, width in ((start, elbow, 6.8), (elbow, wrist, 5.2)):
        for share in (0.3, 0.7):
            bone(name, "gold", between3(a, b, share - 0.03), between3(a, b, share + 0.03), width, width, 0.0, face=f.u)
    for joint, size in ((elbow, 6.2), (wrist, 5.4)):
        base.block(name, "gold", joint, (size, size, size), (0, 45, 0))
        base.block(name, "gold_lit", joint, (size * 0.5, size * 1.1, size * 0.5), (45, 0, 0))
    for index, tip in enumerate(tips):
        last = wrist
        for step in range(4):
            nxt = between3(wrist, tip, (step + 1) / 4)
            wide = 2.6 - step * 0.5
            bone(name, "horn", last, nxt, wide, wide, 0.4, face=f.u)
            if step < 3:
                bone(name, "gold", between3(last, nxt, 0.7), between3(last, nxt, 0.85), wide + 0.5, wide + 0.5, 0.0,
                     face=f.u)
            last = nxt
        # a hooked claw at the tip, and a tassel of silk and gold beads
        hook = add(tip, add(mul(f.u, 4.0), mul(f.t, -2.0)))
        bone(name, "tooth", tip, hook, 1.0, 1.0, 0.2, face=f.u)
        drop = add(tip, (0.0, -14.0, 0.0))
        bone(name, "wing", add(tip, (0.0, -1.0, 0.0)), drop, 1.2, 0.8, 0.0, face=f.u)
        bone(name, "gold", drop, add(drop, (0.0, -2.0, 0.0)), 2.2, 2.2, 0.0, face=f.u)
        bone(name, "wing", add(drop, (0.0, -2.0, 0.0)), add(drop, (0.0, -7.0, 0.0)), 1.6, 0.6, 0.0, face=f.u)
    # armour over the root of the wing: stepped plates with gold rims and a gem
    for k in range(3):
        y = r * 0.8 + 1.0 + k * 1.2
        half = 6.0 - k * 1.2
        f.put(name, "hide_lit" if k % 2 == 0 else "hide", (side * (r * 0.7 + 2.0), y, -half), (side * (r * 0.7 + 2.0), y, half),
              9.0 - k * 1.8, 1.4)
        f.put(name, "gold", (side * (r * 0.7 + 2.0), y + 0.7, -half), (side * (r * 0.7 + 2.0), y + 0.7, -half + 0.9),
              9.4 - k * 1.8, 0.5)
    base.block(name, "eye", f.at(side * (r * 0.7 + 2.0), r * 0.8 + 5.0, 0.0), (1.8, 1.8, 1.8), (0, 45, 0))
    # silk hanging from the arm like his sleeves, the hem in gold with a bead at each
    for k, share in enumerate((0.2, 0.45, 0.7, 0.9)):
        for a, b, drop in ((start, elbow, 10.0 + k * 2.0), (elbow, wrist, 14.0 - k * 2.0)):
            top = between3(a, b, share)
            foot = (top[0], top[1] - drop, top[2])
            bone(name, "wing", top, foot, 2.6, 0.5, 0.0, face=f.u)
            bone(name, "gold", foot, (foot[0], foot[1] - 0.8, foot[2]), 3.0, 0.8, 0.0, face=f.u)
            base.block(name, "gold_lit", (foot[0], foot[1] - 1.8, foot[2]), (1.2, 1.2, 1.2), (0, 0, 45))
    # thin secondary spars in each gap
    for j in range(len(tips) - 1):
        mid = between3(tips[j], tips[j + 1], 0.5)
        end = between3(wrist, mid, 0.84)
        bone(name, "horn", wrist, end, 1.1, 1.1, 0.3, face=f.u)
    for tip in tips:
        for share in (0.35, 0.62, 0.85):
            spot = between3(wrist, tip, share)
            bone(name, "tooth", spot, add(spot, add(mul(f.u, 3.2), mul(f.t, 1.2))), 0.9, 0.9, 0.2, face=f.u)
    # the wing's thumb claw at the wrist, and gold bands across the leading edge
    thumb = add(wrist, add(mul(f.u, 7.0), mul(f.t, -9.0)))
    bone(name, "tooth", wrist, thumb, 2.2, 2.2, 0.3, face=f.u)
    return name


RIBBON_LINKS = 7
WHISKER_LINKS = 6


def ribbons(side):
    """Two long silk streamers off each shoulder, trailing back in slow curves, edged in gold and forked at the end.
    Each is cut into a chain of links of its own, every link jointed on the streamer where the one before it ends, so
    waves can roll down them without pulling them apart."""
    prefix = "right_ribbon" if side == 1 else "left_ribbon"
    f = Frame(66.0)
    r = radius(66.0)
    lanes = []
    for lane, (height, wide, length) in enumerate(((r * 0.45, 7.0, 190.0), (-r * 0.1, 5.0, 150.0))):
        points = []
        for k in range(15):
            t = k / 14
            z = 4.0 + t * length
            x = side * (r * 0.9 + 3.0 + 9.0 * math.sin(t * 5.0 + lane) * t + 12.0 * t)
            y = height - 10.0 * t + 6.0 * math.sin(t * 4.0 + lane * 1.7)
            points.append(f.at(x, y, z))
        lanes.append((wide, points))
    per = 14 // RIBBON_LINKS
    for lane, (wide, points) in enumerate(lanes):
        for j in range(RIBBON_LINKS):
            new(f"{prefix}{lane}_{j}", points[j * per])
        for k, (a, b) in enumerate(zip(points, points[1:])):
            name = f"{prefix}{lane}_{min(RIBBON_LINKS - 1, k // per)}"
            t = k / 14
            size = wide * (1.0 - 0.5 * t)
            bone(name, "silk" if k % 2 == 0 else "silk_lit", a, b, size, 0.5, 0.4, face=f.u)
            bone(name, "gold", add(a, mul(f.r, side * size * 0.5)), add(b, mul(f.r, side * size * 0.5)), 0.6, 0.8, 0.3,
                 face=f.u)
            bone(name, "gold", add(a, mul(f.r, -side * size * 0.5)), add(b, mul(f.r, -side * size * 0.5)), 0.6, 0.8,
                 0.3, face=f.u)
            if k % 3 == 1:
                bone(name, "gold_lit", between3(a, b, 0.3), between3(a, b, 0.55), size * 0.4, 1.0, 0.0, face=f.u)
        end = points[-1]
        name = f"{prefix}{lane}_{RIBBON_LINKS - 1}"
        for fork in (-1, 1):
            bone(name, "silk_lit", end, add(add(end, mul(f.t, 12.0)), add(mul(f.r, fork * 4.0), mul(f.u, -3.0))),
                 2.6, 0.5, 0.0, face=f.u)
            bone(name, "gold", add(end, mul(f.t, 12.0)), add(add(end, mul(f.t, 15.0)), add(mul(f.r, fork * 4.8),
                                                                                  mul(f.u, -3.6))), 1.6, 1.6, 0.0,
                 face=f.u)


def head():
    f = Frame(0.0)
    f.t = unit(add(f.t, mul(f.u, -0.1)))
    HS = 1.35
    plain = f.at
    f.at = lambda x, y, z=0.0: plain(x * HS, y * HS, z * HS)
    new("head", f.o)
    new("jaw", f.at(0, -4.0, -3.0))
    new("eyes", f.o)
    p = lambda m, a, b, w, d, over=0.3: f.put("head", m, a, b, w * HS, d * HS, over)  # noqa: E731
    # skull, brow, snout and nose
    p("hide", (0, 1.0, 5.0), (0, 1.0, -9.0), 17.0, 13.0)
    p("hide_lit", (0, 7.2, 2.0), (0, 7.2, -9.0), 11.0, 1.8)
    p("hide", (0, 0.4, -9.0), (0, 0.4, -24.0), 12.0, 10.0)
    p("hide", (0, 0.0, -24.0), (0, -0.4, -36.0), 10.0, 8.2)
    p("hide_lit", (0, 0.0, -36.0), (0, -0.3, -42.0), 10.6, 7.4)
    p("hide_dark", (0, -4.0, -9.0), (0, -4.0, -40.0), 11.5, 1.6)
    p("gold", (0, 5.5, -10.0), (0, 5.0, -38.0), 2.6, 0.9)  # the gold crest down the nose
    for z in (-13.0, -19.0, -25.0, -31.0):
        p("gold_lit", (0, 5.5, z), (0, 5.5, z + 1.2), 3.6, 1.1)
    p("silk", (0, 3.4, -9.0), (0, 3.2, -37.0), 1.2, 1.8)
    for side in (-1, 1):
        # cheek plates stepping back, gold at the rim; a heavy brow over the eye; the nostril flare
        for k, (z, size, y) in enumerate(((-6.0, 7.0, -0.8), (-1.0, 6.0, 0.4), (3.0, 5.0, 1.4))):
            p("hide_lit", (side * 8.6, y, z - 3.0), (side * 8.6, y, z + 3.0), 1.8, size)
            p("gold", (side * 9.6, y, z - 3.0), (side * 9.6, y, z + 2.4), 0.6, size - 0.6)
        p("hide_lit", (side * 5.5, 6.6, -2.0), (side * 8.2, 5.6, -16.0), 3.0, 3.6)
        p("gold", (side * 5.7, 8.2, -3.0), (side * 8.4, 7.2, -15.0), 1.0, 1.0)
        p("hide_dark", (side * 5.4, 2.6, -8.0), (side * 5.4, 2.6, -15.0), 2.4, 3.4)
        p("hide_lit", (side * 5.9, -1.0, -38.0), (side * 7.4, -1.0, -42.0), 3.4, 3.8)
        p("slit", (side * 3.4, 0.4, -42.3), (side * 3.4, 0.4, -42.8), 1.6, 1.4)
        # fangs and the teeth behind them
        for z, long in ((-39.0, 5.2), (-34.0, 2.4), (-29.0, 2.6), (-24.0, 2.2), (-19.0, 2.0), (-14.0, 2.0)):
            x = side * (3.8 if z < -28 else 4.6 if z < -17 else 5.2)
            p("tooth", (x, -3.6, z), (x, -3.6 - long, z + 0.4), 1.0, 1.0)
        # a big antler: a beam swept back with three tines, collared in gold
        beam = [(side * 4.6, 7.0, 0.0), (side * 7.4, 11.5, 5.0), (side * 9.6, 16.5, 13.0), (side * 10.2, 21.0, 23.0),
                (side * 9.0, 24.0, 33.0)]
        for k, (a, b) in enumerate(zip(beam, beam[1:])):
            wide = (4.4, 3.6, 2.8, 2.0)[k]
            p("horn", a, b, wide, wide)
            p("gold", between3(a, b, 0.04), between3(a, b, 0.14), wide + 0.8, wide + 0.8)
            p("hide_lit", between3(a, b, 0.5), between3(a, b, 0.58), wide + 0.4, wide + 0.4)
        p("gold", beam[0], add(beam[0], (0, -0.1, 0.9)), 6.0, 5.6)
        for (a, b, c, wide) in ((beam[1], (side * 12.5, 18.0, 4.0), (side * 13.0, 22.0, 3.5), 2.0),
                                (beam[2], (side * 15.0, 24.0, 13.0), (side * 15.6, 28.5, 14.5), 1.7),
                                (beam[3], (side * 14.0, 27.0, 24.0), (side * 14.6, 32.0, 28.0), 1.4)):
            p("horn", a, b, wide, wide)
            p("horn", b, c, wide * 0.7, wide * 0.7)
            p("gold", between3(b, c, 0.75), c, wide * 0.8, wide * 0.8)
        p("gold_lit", beam[4], add(beam[4], (side * 0.2, 3.0, 5.0)), 1.6, 1.6)
        # a second, lower horn swept out and back from the cheek
        low = [(side * 9.0, -1.0, 0.0), (side * 13.5, 0.5, 6.0), (side * 16.5, 3.5, 14.0), (side * 17.0, 7.5, 22.0)]
        for k, (a, b) in enumerate(zip(low, low[1:])):
            wide = (3.0, 2.2, 1.4)[k]
            p("horn", a, b, wide, wide)
            p("gold", between3(a, b, 0.05), between3(a, b, 0.16), wide + 0.6, wide + 0.6)
        # fins behind the jaw: silk blades fanned out, gold along the top of each
        for k, (y, x, far) in enumerate(((4.0, 11.0, 16.0), (0.5, 13.0, 15.0), (-3.0, 12.5, 13.0), (-6.0, 10.0, 11.0))):
            p("silk", (side * 8.0, y * 0.6, 3.0), (side * x, y, 3.0 + far), 1.0, 4.4)
            p("silk_lit", (side * x, y, 3.0 + far), (side * (x + 1.2), y + 0.4, 6.0 + far), 0.8, 2.2)
            p("gold", (side * 8.2, y * 0.6 + 2.2, 3.0), (side * (x + 0.2), y + 2.2, 3.0 + far), 0.5, 0.5)
        # whiskers, long and curling, a gold bead at each bend
        whisker = [(side * 4.0, -1.0, -40.0), (side * 11.0, 0.5, -42.0), (side * 19.0, 2.0, -36.0),
                   (side * 25.0, 1.0, -24.0), (side * 28.0, 4.0, -10.0), (side * 31.0, 9.0, 4.0),
                   (side * 33.0, 14.0, 18.0)]
        # each span its own link, jointed at the bend before it, so the whiskers can curl and stream
        prefix = "right_whisker" if side == 1 else "left_whisker"
        for k, (a, b) in enumerate(zip(whisker, whisker[1:])):
            name = f"{prefix}{k}"
            new(name, f.at(*a))
            wide = 1.5 - k * 0.18
            f.put(name, "gold" if k % 2 == 0 else "gold_dark", a, b, wide * HS, wide * HS)
            f.put(name, "gold_lit", b, add(b, (0.0, 0.0, 0.4)), (wide + 1.0) * HS, (wide + 1.0) * HS)
    # more on the skull: ridges across the crown, studs along the brow, rings round the eyes, a horn on the nose,
    # spurs from the cheek and a flowing mane down the neck
    for z in (-1.0, 1.5, 4.0):
        p("hide_lit", (0, 8.0 - z * 0.15, z), (0, 8.0 - z * 0.15, z + 1.4), 9.0 - z * 0.6, 1.2)
        p("gold_dark", (0, 8.7 - z * 0.15, z), (0, 8.7 - z * 0.15, z + 0.5), 8.0 - z * 0.6, 0.4)
    p("horn", (0, 2.0, -40.0), (0, 8.0, -37.0), 2.6, 2.6)
    p("gold", (0, 7.2, -37.6), (0, 8.4, -36.8), 2.8, 2.8)
    for side in (-1, 1):
        for z in (-5.0, -8.0, -11.0, -14.0):
            p("gold_lit", (side * (6.2 + (z + 5.0) * -0.2), 8.6 + (z + 5.0) * 0.1, z),
              (side * (6.2 + (z + 5.0) * -0.2), 8.6 + (z + 5.0) * 0.1, z + 0.8), 1.0, 1.0)
        ring = [(side * 3.6, 5.2, -11.0), (side * 8.4, 5.2, -11.0), (side * 8.4, 1.6, -11.0), (side * 3.6, 1.6, -11.0)]
        for a, b in zip(ring, ring[1:] + ring[:1]):
            p("gold_dark", a, b, 0.7, 0.7)
        p("horn", (side * 9.5, -1.2, -6.0), (side * 13.0, -3.2, -1.0), 2.0, 2.0)
        p("horn", (side * 9.5, 0.6, -10.0), (side * 12.5, -0.4, -6.0), 1.5, 1.5)
        p("gold", (side * 12.2, -3.0, -1.8), (side * 13.0, -3.4, -0.8), 2.2, 2.2)
        for z in (-36.0, -31.0, -26.0, -21.0):
            p("tooth", (side * 2.6, -3.4, z + 1.5), (side * 2.6, -3.4 - 1.2, z + 1.7), 0.6, 0.6)
        for k, (y, x, far) in enumerate(((7.0, 3.0, 26.0), (5.0, 5.0, 30.0), (3.0, 6.5, 28.0))):
            p("silk", (side * 3.0, y, 4.0), (side * x, y - 2.0, 4.0 + far), 1.0, 3.0)
            p("gold", (side * 3.0, y + 1.4, 4.0), (side * x, y - 0.6, 4.0 + far), 0.4, 0.4)
    # stepped plates down the snout, a curtain of small scales along the lip, nostril flares, horns over the eyes,
    # petals round the brow jewel and more silk down the neck
    for k in range(7):
        z = -12.0 - k * 3.6
        p("hide_lit" if k % 2 == 0 else "hide", (0, 5.0, z), (0, 5.0, z - 3.2), 7.4 - k * 0.5, 0.9)
        p("gold_dark", (0, 5.5, z - 3.2), (0, 5.5, z - 3.7), 7.4 - k * 0.5, 0.5)
    for side in (-1, 1):
        for k in range(9):
            z = -6.0 - k * 3.6
            p("hide" if k % 2 else "hide_lit", (side * 6.0 - side * k * 0.12, -2.2, z), (side * 6.0 - side * k * 0.12, -2.2, z - 3.0),
              0.9, 2.4)
            p("gold_dark", (side * 6.2 - side * k * 0.12, -3.6, z), (side * 6.2 - side * k * 0.12, -3.6, z - 3.0), 0.5,
              0.5)
        p("horn", (side * 4.4, 1.0, -41.0), (side * 7.4, 4.0, -37.0), 1.6, 1.6)
        p("gold", (side * 6.6, 3.2, -38.0), (side * 7.4, 4.0, -37.0), 1.9, 1.9)
        p("horn", (side * 6.0, 8.0, -6.0), (side * 8.6, 13.0, -1.0), 2.0, 2.0)
        p("gold", (side * 6.4, 8.4, -5.5), (side * 7.0, 9.6, -4.6), 2.5, 2.5)
        p("gold", (side * 3.6, 7.0, -9.5), (side * 8.8, 7.4, -9.5), 0.8, 0.8)
        for z in (-30.0, -25.0, -20.0):
            base.block("head", "gold_lit", f.at(side * 10.4, 1.6, z), (1.8 * HS, 1.8 * HS, 1.8 * HS), (0, 45, 0))
    for dx, dy in ((0, 3.4), (0, -3.4), (3.6, 0), (-3.6, 0)):
        p("gold", (0, 7.4, -9.4), (dx, 7.4 + dy, -9.4), 1.0, 0.8)
    for k in range(5):
        p("silk", (0, 6.0, 6.0 + k * 5.0), (0, 11.0 + k * 0.8, 10.0 + k * 5.0), 1.0, 3.2)
        p("gold", (0, 6.5, 6.0 + k * 5.0), (0, 11.5 + k * 0.8, 10.0 + k * 5.0), 0.4, 0.4)
    menace(f, p, HS)
    # the pearl on the brow, and the eyes in their sockets
    base.block("head", "gold", f.at(0, 7.4, -9.0), (4.4 * HS, 4.4 * HS, 2.0 * HS), (0, 0, 45))
    base.block("eyes", "eye", f.at(0, 7.4, -9.7), (2.4 * HS, 2.4 * HS, 1.4 * HS), (0, 0, 45))
    for side in (-1, 1):
        # narrow and slanted hard down toward the snout, under the brow
        base.block("eyes", "eye", f.at(side * 6.0, 3.6, -11.6), (3.8 * HS, 1.3 * HS, 1.4 * HS), (0, 0, side * 30))
        base.block("eyes", "spark", f.at(side * 5.6, 3.6, -12.4), (1.6 * HS, 0.6 * HS, 0.4 * HS), (0, 0, side * 30))
    # the glow of its throat, seen between the teeth
    for z in (-10.0, -18.0, -26.0):
        base.block("eyes", "eye", f.at(0, -2.6, z), (4.0 * HS, 0.6 * HS, 6.0 * HS), (0, 0, 0))
    # the jaw, with a tongue and a double row of teeth, and a beard of silk blades
    j = lambda m, a, b, w, d, over=0.3: f.put("jaw", m, a, b, w * HS, d * HS, over)  # noqa: E731
    j("hide", (0, -5.6, -2.0), (0, -6.0, -22.0), 11.0, 3.4)
    j("hide", (0, -6.0, -22.0), (0, -6.0, -37.0), 8.2, 3.0)
    j("gold", (0, -8.2, -3.0), (0, -8.2, -36.0), 5.0, 0.7)
    for z in (-8.0, -16.0, -24.0, -32.0):
        j("gold_lit", (0, -8.4, z), (0, -8.4, z + 1.2), 6.0, 0.9)
        j("hide_lit", (0, -6.4, z), (0, -6.4, z - 5.0), 10.0 - (z + 8.0) * -0.1, 1.0)
    j("hide_dark", (0, -5.0, -3.0), (0, -5.0, -36.0), 9.0, 1.2)
    j("mouth", (0, -3.8, -4.0), (0, -3.8, -34.0), 6.0, 0.8)
    j("silk_lit", (0, -3.6, -6.0), (0, -3.6, -26.0), 2.2, 0.7)
    for tine in (-1, 1):
        j("silk_lit", (0, -3.6, -26.0), (tine * 1.8, -3.6, -33.0), 1.0, 0.7)
    # ribs of the throat, gold and black in turn
    for k in range(9):
        z = -6.0 - k * 3.4
        j("hide_lit" if k % 2 else "gold_dark", (0, -9.6, z), (0, -9.6, z - 2.2), 8.4 - k * 0.5, 1.0)
        j("gold_lit", (0, -10.2, z), (0, -10.2, z - 0.5), 6.0 - k * 0.4, 0.5)
    for side in (-1, 1):
        for z, long in ((-35.0, 3.0), (-30.0, 1.8), (-25.0, 2.0), (-20.0, 1.8), (-15.0, 1.7)):
            j("tooth", (side * 3.4, -4.2, z), (side * 3.4, -4.2 + long, z + 0.3), 0.9, 0.9)
        j("horn", (side * 5.0, -6.6, -4.0), (side * 7.0, -10.0, 3.0), 1.8, 1.8)
    for k, (x, far, drop) in enumerate(((-3.0, 5.0, 5.0), (0.0, 7.0, 7.0), (3.0, 5.0, 5.0))):
        j("silk", (x, -8.0, -34.0), (x * 1.6, -8.0 - drop, -34.0 + far), 1.4, 2.6)
        j("gold", (x * 1.6, -8.0 - drop, -34.0 + far), (x * 1.6, -9.5 - drop, -34.0 + far), 1.8, 1.8)


def menace(f, p, HS):
    """What makes the head frightening: a heavy brow slanted down in a scowl, sabre fangs and tusks, teeth all along
    the lips with the gums bared, a crown of spikes fanned back over the skull, spikes off the cheeks, the chin and the
    ridge of the snout."""
    for side in (-1, 1):
        # the scowl: a thick ridge low at the snout, rising to the outer corner, overhanging the eye
        p("hide_dark", (side * 2.6, 7.6, -15.0), (side * 9.6, 10.2, -6.0), 3.6, 3.2)
        p("hide_lit", (side * 2.8, 9.2, -14.6), (side * 9.8, 11.8, -5.6), 2.4, 1.2)
        p("gold", (side * 2.8, 6.4, -15.4), (side * 9.8, 9.0, -6.4), 0.8, 0.8)
        # sabre fangs from the upper jaw, and the gums bared above the teeth
        p("tooth", (side * 3.8, -3.4, -36.5), (side * 4.2, -13.0, -35.0), 1.8, 1.8)
        p("tooth", (side * 4.8, -3.4, -27.0), (side * 5.2, -9.0, -26.0), 1.3, 1.3)
        p("mouth", (side * 4.6, -2.8, -40.0), (side * 5.6, -2.8, -10.0), 1.2, 1.6)
        for k in range(12):
            z = -39.0 + k * 2.4
            x = side * (3.6 + min(k, 8) * 0.18)
            p("tooth", (x, -3.6, z), (x, -3.6 - (2.6 if k % 2 else 1.6), z + 0.3), 0.8, 0.8)
        # a crown of spikes fanned back over the skull, longest in the middle
        for k in range(5):
            root = (side * (2.6 + k * 1.3), 8.0 - k * 0.6, 1.0 + k * 2.2)
            tip = (side * (5.0 + k * 3.2), 13.0 + (2 - abs(k - 2)) * 2.4, 12.0 + k * 4.0)
            p("horn", root, tip, 1.9 - k * 0.15, 1.9 - k * 0.15)
            p("glow_hot", tip, add(tip, (side * 0.6, 1.2, 2.6)), 0.9, 0.9)
            p("gold", root, add(root, (0, 0.2, 1.0)), 2.6, 2.6)
        # spikes off the cheeks, fanned out and back
        for y, out, back in ((-1.0, 19.0, 6.0), (-4.0, 17.0, 9.0), (-7.0, 13.0, 11.0)):
            p("horn", (side * 9.0, y, -3.0), (side * out, y - 3.0, back), 1.5, 1.5)
            p("tooth", (side * out, y - 3.0, back), (side * (out + 1.2), y - 3.6, back + 2.0), 0.8, 0.8)
    for side in (-1, 1):
        # glowing nostrils, and veins of light running back from the eyes over the skull
        p("glow", (side * 3.4, 0.4, -42.4), (side * 3.4, 0.4, -42.9), 1.4, 1.2)
        p("glow", (side * 7.6, 5.0, -10.0), (side * 6.0, 8.6, 2.0), 0.5, 0.5)
        p("glow", (side * 8.8, 2.2, -9.0), (side * 9.6, 0.6, 3.0), 0.5, 0.5)
        p("glow", (side * 5.6, 4.4, -16.0), (side * 3.0, 5.4, -30.0), 0.4, 0.4)
    # spikes up the ridge of the snout, raking back
    for z in (-34.0, -29.0, -24.0, -19.0, -14.0):
        p("horn", (0, 5.6, z), (0, 9.0 + (z + 34.0) * 0.06, z + 3.0), 1.4, 1.4)
        p("tooth", (0, 9.0 + (z + 34.0) * 0.06, z + 3.0), (0, 9.8 + (z + 34.0) * 0.06, z + 4.2), 0.8, 0.8)
    # tusks up from the lower jaw and spikes down from the chin
    j = lambda m, a, b, w, d, over=0.3: f.put("jaw", m, a, b, w * HS, d * HS, over)  # noqa: E731
    for side in (-1, 1):
        j("tooth", (side * 3.2, -4.6, -34.5), (side * 3.8, 2.6, -36.0), 1.5, 1.5)
        j("mouth", (side * 4.0, -4.4, -36.0), (side * 4.6, -4.4, -6.0), 1.0, 1.4)
        for k in range(10):
            z = -33.0 + k * 2.6
            j("tooth", (side * 3.4, -4.4, z), (side * 3.4, -4.4 + (1.8 if k % 2 else 1.2), z + 0.3), 0.7, 0.7)
        for z in (-30.0, -22.0, -14.0):
            j("horn", (side * 3.6, -8.6, z), (side * 5.6, -13.0, z + 4.0), 1.3, 1.3)
    j("horn", (0, -8.8, -34.0), (0, -14.0, -30.0), 1.8, 1.8)


def tail_end():
    """A great tuft of crimson silk at the end, solid like a flame: a fin flaring out from the tail like a torch, taller
    above than below and lying flat across as well, so that it is full from every side, layered dark at the heart to
    bright at the rim, and breaking at the back into three broad tongues curling up, back and down. A band of gold
    armour where it grows from the tail."""
    name = f"seg{SEGMENTS - 1}"
    f = Frame(TAIL - 4.0)
    side = f.r

    def plate(material, a, b, thick, deep):
        bone(name, material, f.at(*a), f.at(*b), thick, deep, 0.0, face=side)

    # where it grows from the tail
    f.put(name, "gold", (0, 0, -1.0), (0, 0, 1.0), 7.4, 7.4)
    f.put(name, "hide_lit", (0, 0, 1.0), (0, 0, 6.0), 6.4, 6.4)
    f.put(name, "gold_dark", (0, 0, 6.0), (0, 0, 7.0), 6.8, 6.8)
    length = 46.0
    rows = 23
    for k in range(rows):
        z0 = 2.0 + k * length / rows
        z1 = z0 + length / rows + 0.6
        t = k / (rows - 1)
        # the outline: flaring out from the tail like a torch, taller above than below
        high = 3.5 + 17.0 * t ** 0.8
        low = 3.0 + 11.0 * t ** 0.9
        wide = 3.0 + 11.0 * t ** 0.8
        layers(z0, z1, high, low, wide)
        if k % 3 == 0:
            for v in (0.35, 0.7):
                plate("glow", (0, high * v, z0), (0, high * v + 0.8, z0), 2.6, z1 - z0)
                plate("glow", (0, -low * v - 0.8, z0), (0, -low * v, z0), 2.6, z1 - z0)
    # and at the back it breaks into three broad tongues of flame, each filled to its tip, curling up, back and down
    base_z = 2.0 + length
    for top, bottom, rise, reach in ((20.5, 7.0, 16.0, 34.0), (8.0, -5.0, 3.0, 40.0), (-4.0, -14.0, -11.0, 28.0)):
        steps = 14
        for k in range(steps):
            u = k / steps
            z0 = base_z + reach * u
            z1 = z0 + reach / steps + 0.6
            # drawn in toward the tip, which bends as it goes
            shrink = (1.0 - u) ** 0.9
            bend = rise * u * u
            centre = (top + bottom) / 2.0 + bend
            half = (top - bottom) / 2.0 * shrink
            span_wide = 9.0 * shrink
            layers(z0, z1, centre + half, -(centre - half), span_wide)
            # a glowing vein down the middle of each tongue, white hot at the tip
            plate("glow_hot" if k > steps - 4 else "glow", (0, centre - 0.5, z0), (0, centre + 0.5, z0), 2.7,
                  z1 - z0)


def layers(z0, z1, high, low, wide):
    """One slice of the tail's flame: layered from the dark heart to the bright rim, standing and lying flat, with a
    gold edge above and below."""
    name = f"seg{SEGMENTS - 1}"
    f = Frame(TAIL - 4.0)
    mid = (high + low) / 2.0
    centre = (high - low) / 2.0
    for share, material, thick in ((1.0, "silk_dark", 1.6), (0.82, "silk", 2.0), (0.55, "silk_lit", 2.3)):
        bone(name, material, f.at(0, centre - mid * share, z0), f.at(0, centre + mid * share, z0), thick, z1 - z0, 0.0,
             face=f.r)
        if wide > 0.5:
            bone(name, material, f.at(-wide * share, centre, z0), f.at(wide * share, centre, z0), z1 - z0, thick * 0.7,
                 0.0, face=f.u)
    bone(name, "gold", f.at(0, high - 0.4, z0), f.at(0, high + 0.5, z0), 1.0, z1 - z0, 0.0, face=f.r)
    bone(name, "gold_dark", f.at(0, -low - 0.4, z0), f.at(0, -low + 0.4, z0), 1.0, z1 - z0, 0.0, face=f.r)


def main():
    PARTS.clear()
    JOINTS.clear()
    for i in range(SEGMENTS):
        segment(i)
    chest()
    tail_end()
    head()
    for name, side, s, forward in (("right_arm", 1, 74.0, 1.0), ("left_arm", -1, 74.0, 1.0),
                                   ("right_leg", 1, 176.0, -1.0), ("left_leg", -1, 176.0, -1.0)):
        f, ankle = leg(name, side, s, forward)
        if name == "right_arm":
            pearl(f, ankle)
    ribbons(1)
    ribbons(-1)
    split_glow()
    base.write("thuy_lei_wyrm")
    if STRAIGHT:
        # Only the straight model goes to the game; the curved one is only to look at
        sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
        import convert_bbmodel
        convert_bbmodel.main(str(base.ROOT / "models/thuylei/thuy_lei_wyrm.bbmodel"), "thuy_lei_wyrm")


def split_glow():
    """Moves everything that glows into a <part>_glow group beside its part, turning on the same joint."""
    for part in list(PARTS):
        lit = [shape for shape in PARTS[part] if shape["material"] in GLOWING]
        if lit:
            PARTS[part] = [shape for shape in PARTS[part] if shape["material"] not in GLOWING]
            PARTS[part + "_glow"] = lit
            JOINTS[part + "_glow"] = JOINTS[part]


if __name__ == "__main__":
    main()
