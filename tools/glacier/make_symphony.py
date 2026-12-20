"""Builds the Symphony of Ember: a black dragon's breastplate, with a crimson heart, a ridge of spines down the back,
horned pauldrons and clawed vambraces, in grey and dark red. Run from the project folder.

Writes mesh/glacier/symphony.json (what is worn and held), textures/entity/glacier/symphony.png (its own small
palette) and models/glacier/symphony_of_ember.bbmodel to look at in Blockbench.

A player model faces -z, its right arm at -x, with y down; every part is in pixels. The body is hung on the torso, each
arm on its own shoulder.
"""
import base64
import json
import math
import sys
import uuid
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
from convert_bbmodel import ASSETS, write_png

ROOT = Path(__file__).resolve().parents[2]
TEXTURE = ASSETS / "textures/entity/glacier/symphony.png"
OUT = ASSETS / "mesh/glacier/symphony.json"
PROJECT = ROOT / "models/glacier/symphony_of_ember.bbmodel"

SIZE = 64
CELL = 8

# Materials: a cell each in the palette, and whether it shines in the dark. Dark plum plate like nether brick, edged
# in gold, with molten orange showing through the seams.
(PLUM, PLUMD, PLUML, GOLD, GOLDD, GOLDL, GLOW, GLOWHOT, BLACK, EYE) = range(10)
COLOURS = {PLUM: (24, 23, 30), PLUMD: (9, 8, 12), PLUML: (50, 48, 60), GOLD: (136, 102, 42), GOLDD: (78, 57, 28),
           GOLDL: (190, 150, 72), GLOW: (118, 16, 26), GLOWHOT: (160, 26, 36), BLACK: (16, 16, 20),
           EYE: (255, 40, 30)}
GLOWING = {EYE}

# Pixel-art patterns, painted a pixel at a time like any Minecraft texture and stretched over a whole face. Each is
# (column, row, rows of letters); a letter is a palette colour. They live to the right of the palette.
LETTERS = {"P": PLUM, "D": PLUMD, "L": PLUML, "G": GOLD, "H": GOLDD, "I": GOLDL, "C": GLOW, "O": GLOW, "Y": GLOWHOT, "K": BLACK,
           "E": EYE}
(BRICK, PLATE, FLAME, GOLDLINE, RIVET, CHAIN, WEAVE, STRAP, SASH, CUFFBAND, DIAMOND, STITCH, FRINGE, ZIG, LEAF, BICEP_A, BICEP_B, CUFF, SEAM) = range(20, 39)
FLAMES = {FLAME}
FLAT = {}  # patterns are not used: all the detail is modelled


PATTERNS = {
    BRICK: (32, 0, ["DDDDDDDD", "PPPLPDPP", "PLPPPDPP", "PPPPPDPL", "DDDDDDDD", "PDPPLPPP", "PDLPPPPP", "PDPPPPLP"]),
    PLATE: (42, 0, ["GGGGGGGG", "GDDDDDDG", "GPPLPPPG", "GPPPPLPG", "GPLPPPPG", "GPPPPPLG", "GDDDDDDG", "GGGGGGGG"]),
    FLAME: (52, 0, ["GGGGGGGG", "GDDDDDDG", "GDGGGGDG", "GDGDDGDG", "GDGDDGDG", "GDGGGGDG", "GDDDDDDG", "GGGGGGGG"]),
    GOLDLINE: (32, 10, ["GGGGGGGG", "HCHGHCHG"]),
    CHAIN: (32, 14, ["GDDGDDGD", "DGHDGHDG", "GDDGDDGD"]),
    WEAVE: (42, 14, ["PLPPPLPP", "PPPLPPPL", "PLPPPLPP", "PPCPPPCP"]),
    STRAP: (52, 10, ["PCP", "DDD", "PCP", "DDD", "PCP", "DDD", "PCP", "DDD"]),
    SASH: (32, 20, ["GGGGGGGGGGGG", "CCHCCCCHCCCC", "CCCCCCCCCCCC", "CCHCCCCHCCCC", "GGGGGGGGGGGG"]),
    CUFFBAND: (46, 20, ["CCCCCC", "PGPPGP", "CCCCCC"]),
    DIAMOND: (32, 26, ["GGGGGGGG", "GDDDDDDD", "GDGGGGGD", "GDGDDDGD", "GDGDGGGD", "GDGDDDDD", "GDGGGGGG", "GDDDDDDD"]),
    STITCH: (42, 26, ["DDDDDDDD", "GDGDGDGD", "DDDDDDDD"]),
    BICEP_A: (32, 42, ["LLLLLL", "PGPPGP"]),
    BICEP_B: (40, 42, ["DDDDDD", "PPCPPC"]),
    CUFF: (48, 42, ["CCCCCC", "PGPPGP"]),
    SEAM: (56, 42, ["GPG", "GPG", "GCG", "GPG", "GPG", "GPG", "GCG", "GPG"]),
    ZIG: (32, 36, ["DGGDDGGD", "GDDGGDDG"]),
    LEAF: (42, 36, ["DDGDDDGD", "DGHGDGHG", "GHHHGHHH", "DGHGDGHG"]),
    FRINGE: (52, 26, ["GGGG", "CDCD", "CDCD", "CDCD", "DCDC"]),
    RIVET: (42, 10, ["GGGG", "GIIG", "GIIG", "GGGG"]),
}


def sub(a, b):
    return [a[i] - b[i] for i in range(3)]


def add(a, b):
    return [a[i] + b[i] for i in range(3)]


def mul(a, k):
    return [x * k for x in a]


def cross(a, b):
    return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]


def unit(a):
    length = math.sqrt(sum(x * x for x in a)) or 1.0
    return [x / length for x in a]


class Part:
    """The quads of one body part. Each shape is a few quads with an outward normal."""

    def __init__(self):
        self.quads = []

    def quad(self, points, material, normal=None, centre=None):
        material = FLAT.get(material, material)
        if normal is None:
            normal = unit(cross(sub(points[1], points[0]), sub(points[2], points[0])))
            if centre is not None and sum(normal[i] * (points[0][i] - centre[i]) for i in range(3)) < 0:
                normal = mul(normal, -1)
        if material in PATTERNS:
            x0, y0, rows = PATTERNS[material]
            w, h = len(rows[0]), len(rows)
            corners = ((x0 + 0.05, y0 + 0.05), (x0 + w - 0.05, y0 + 0.05), (x0 + w - 0.05, y0 + h - 0.05),
                       (x0 + 0.05, y0 + h - 0.05))
        else:
            cx, cy = (material % 4) * CELL, (material // 4) * CELL
            corners = ((cx + 2, cy + 2), (cx + 6, cy + 2), (cx + 6, cy + 6), (cx + 2, cy + 6))
        vertices = [[round(p[0], 3), round(p[1], 3), round(p[2], 3),
                     corners[j][0] / SIZE, corners[j][1] / SIZE] for j, p in enumerate(points)]
        self.quads.append({"normal": [round(k, 4) for k in normal], "vertices": vertices,
                           "glow": material in GLOWING})

    def solid(self, ring0, ring1, material):
        """Two rings of four corners, joined into a closed shape."""
        points = ring0 + ring1
        centre = [sum(p[i] for p in points) / 8 for i in range(3)]
        for i in range(4):
            j = (i + 1) % 4
            self.quad([ring0[i], ring0[j], ring1[j], ring1[i]], material, centre=centre)
        self.quad(ring0, material, centre=centre)
        self.quad(ring1, material, centre=centre)

    def box(self, low, high, material):
        (x0, y0, z0), (x1, y1, z1) = low, high
        self.solid([[x0, y0, z0], [x1, y0, z0], [x1, y0, z1], [x0, y0, z1]],
                   [[x0, y1, z0], [x1, y1, z0], [x1, y1, z1], [x0, y1, z1]], material)

    def block(self, centre, size, material, rotation=0.0, tilt=0.0):
        """A box about its centre, turned in the plane of the chest and then about the shoulders."""
        corners = []
        for dy in (-1, 1):
            ring = []
            for dx, dz in ((-1, -1), (1, -1), (1, 1), (-1, 1)):
                x, y, z = dx * size[0] / 2, dy * size[1] / 2, dz * size[2] / 2
                c, s_ = math.cos(math.radians(rotation)), math.sin(math.radians(rotation))
                x, y = x * c - y * s_, x * s_ + y * c
                c, s_ = math.cos(math.radians(tilt)), math.sin(math.radians(tilt))
                y, z = y * c - z * s_, y * s_ + z * c
                ring.append([centre[0] + x, centre[1] + y, centre[2] + z])
            corners.append(ring)
        self.solid(corners[0], corners[1], material)

    def taper(self, start, end, w0, w1, material):
        """A rod that narrows from one end to the other."""
        axis = unit(sub(end, start))
        side = unit(cross(axis, [0, 1, 0] if abs(axis[1]) < 0.9 else [1, 0, 0]))
        up = unit(cross(axis, side))
        ring = lambda c, w: [add(c, add(mul(side, sx * w / 2), mul(up, sy * w / 2)))
                             for sx, sy in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
        self.solid(ring(start, w0), ring(end, w1), material)

    def tier(self, y0, y1, top, bottom, material):
        """A block whose top and bottom are different sizes: (x0, x1, z0, z1) at y0 above, at y1 below."""
        def ring(y, e):
            return [[e[0], y, e[2]], [e[1], y, e[2]], [e[1], y, e[3]], [e[0], y, e[3]]]
        self.solid(ring(y0, top), ring(y1, bottom), material)

    def bar(self, start, end, width, height, material):
        """A square-ended rod from one point to another."""
        axis = unit(sub(end, start))
        side = unit(cross(axis, [0, 1, 0] if abs(axis[1]) < 0.9 else [1, 0, 0]))
        up = unit(cross(axis, side))
        offsets = [add(mul(side, -width / 2), mul(up, -height / 2)), add(mul(side, width / 2), mul(up, -height / 2)),
                   add(mul(side, width / 2), mul(up, height / 2)), add(mul(side, -width / 2), mul(up, height / 2))]
        self.solid([add(start, o) for o in offsets], [add(end, o) for o in offsets], material)

    def spike(self, base, direction, length, width, material):
        """A four-sided horn standing on a point, pointing along a direction."""
        axis = unit(direction)
        side = unit(cross(axis, [0, 1, 0] if abs(axis[1]) < 0.9 else [1, 0, 0]))
        up = unit(cross(axis, side))
        ring = [add(base, add(mul(side, sx * width / 2), mul(up, sy * width / 2)))
                for sx, sy in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
        tip = add(base, mul(axis, length))
        centre = add(base, mul(axis, length / 3))
        for i in range(4):
            self.quad([ring[i], ring[(i + 1) % 4], tip, tip], material, centre=centre)
        self.quad(ring, material, centre=centre)

    def sheet(self, points, material):
        """A thin membrane, lit from both sides."""
        normal = unit(cross(sub(points[1], points[0]), sub(points[2], points[0])))
        padded = (points + [points[-1]])[:4]
        self.quad(padded, material, normal=normal)
        self.quad(list(reversed(padded)), material, normal=mul(normal, -1))


K = 1.22  # Thuy Lei's torso is a little shorter than a player's, so heights stretch


class Robe:
    """Draws in Thuy Lei's own measurements (y up, shoulders at 28), onto a body that hangs down from the shoulders."""

    def __init__(self, part, top=28.3, mirror=1, shift=(0.0, 0.0)):
        self.part, self.top, self.mirror, self.shift = part, top, mirror, shift

    def at(self, p):
        return [p[0] * self.mirror + self.shift[0], (self.top - p[1]) * K + self.shift[1], p[2]]

    def block(self, centre, size, material, turn=0.0):
        self.part.block(self.at(centre), [size[0], size[1] * K, size[2]], material, -turn * self.mirror)

    def bone(self, a, b, width, depth, material):
        self.part.bar(self.at(a), self.at(b), width, depth, material)

    def fang(self, base, length, width, material=GOLD, lean=0.0):
        self.part.spike(self.at(base), [lean * self.mirror, 1, -0.1], length * K, width, material)


def horn(r, base, control, tip, width, material, segments=9, rings=True, control2=None):
    """A horn curving along a quadratic path from base through control to tip, narrowing as it goes. Points are in the
    robe's measurements."""
    def point(t):
        if control2 is not None:
            return [(1 - t) ** 3 * base[i] + 3 * (1 - t) ** 2 * t * control[i] + 3 * (1 - t) * t * t * control2[i]
                    + t ** 3 * tip[i] for i in range(3)]
        return [(1 - t) ** 2 * base[i] + 2 * (1 - t) * t * control[i] + t * t * tip[i] for i in range(3)]
    for i in range(segments):
        a, b = i / segments, (i + 1) / segments
        # A flared root, a smooth taper, and a lighter, harder tip
        def girth(t):
            return width * (1 - t * 0.93) * (1 + 0.3 * max(0.0, 1 - t / 0.12))
        w0, w1 = girth(a), girth(b)
        at_tip = b > 0.8
        r.part.taper(r.at(point(a)), r.at(point(b)), w0, w1, PLUML if at_tip else material)
        # Raised ridges up the horn, alternating bronze rings and dark grooves, and a gold collar at the root
        if rings and i % 3 == 1 and b < 0.8:
            r.part.taper(r.at(point(a + (b - a) * 0.35)), r.at(point(a + (b - a) * 0.65)), w0 * 1.22, w0 * 1.22, GOLDD)
        if rings and i % 3 == 2 and b < 0.8:
            r.part.taper(r.at(point(a + (b - a) * 0.4)), r.at(point(a + (b - a) * 0.6)), w0 * 1.1, w0 * 1.1, PLUML)
        if rings and i == 0:
            r.part.taper(r.at(point(a)), r.at(point(a + (b - a) * 0.5)), w0 * 1.35, w0 * 1.25, GOLD)


def new_hanger(hang, group, pivot, weight, phase):
    """A hanging piece: its quads swing about a pivot (in its parent's pixels) when worn. Weight is how freely it swings."""
    part = Part()
    hang.append({"group": group, "pivot": list(pivot), "weight": weight, "phase": phase, "part": part})
    return part


def mirrored(part, side):
    """Draws boxes for the right arm's measurements, mirrored for the left."""
    def flip(x0, x1):
        return (x0, x1) if side == -1 else (-x1, -x0)

    def box(a, b, material):
        x0, x1 = flip(a[0], b[0])
        part.box([x0, a[1], a[2]], [x1, b[1], b[2]], material)

    def tier(y0, y1, top, bottom, material):
        part.tier(y0, y1, (*flip(top[0], top[1]), top[2], top[3]), (*flip(bottom[0], bottom[1]), bottom[2], bottom[3]),
                  material)

    def slab(centre, size, material, turn=0.0):
        part.block([centre[0] if side == -1 else -centre[0], centre[1], centre[2]], size, material, turn * -side)
    return box, tier, slab


def body(hang):
    """Thuy Lei's slim robe in blocks and layers: every detail stands out of the cloth as real geometry."""
    part = Part()
    box, tier = part.box, part.tier
    # The robe in four stepped layers, each ending in a raised gold lip, with pleats down the front and back
    layers = ((-0.4, 3.0, 4.7, 2.7), (3.0, 6.0, 4.55, 2.65), (6.0, 9.0, 4.4, 2.6), (9.0, 12.0, 4.3, 2.55))
    for i, (y0, y1, w, d) in enumerate(layers):
        box([-w, y0, -d], [w, y1, d], PLUM)
        box([-w - 0.25, y1 - 0.4, -d - 0.25], [w + 0.25, y1, d + 0.25], GOLDD)
        box([-w - 0.3, y1 - 0.15, -d - 0.3], [w + 0.3, y1, d + 0.3], GOLDD)
        box([-w - 0.12, y0 + 0.05, -d - 0.12], [w + 0.12, y0 + 0.4, d + 0.12], PLUMD)
        box([-w - 0.2, y1 - 0.55, -d - 0.2], [w + 0.2, y1 - 0.4, d + 0.2], PLUMD)
        for x in (-3.3, -1.6, 1.6, 3.3):
            box([x - 0.2, y0 + 0.2, -d - 0.2], [x + 0.2, y1 - 0.5, -d], PLUML)
            box([x - 0.2, y0 + 0.2, d, ], [x + 0.2, y1 - 0.5, d + 0.2], PLUML)
    # Gorget: two stepped rings round the neck and a stepped yoke over the shoulders
    box([-3.9, -1.0, -3.1], [3.9, 0.2, 3.1], PLUML)
    box([-3.5, -1.8, -2.8], [3.5, -1.0, 2.8], PLUM)
    box([-3.95, -0.5, -3.15], [3.95, -0.1, 3.15], GOLD)
    box([-3.6, -1.9, -2.9], [3.6, -1.6, 2.9], GOLD)
    tier(0.2, 0.9, (-5.0, 5.0, -2.9, 2.9), (-4.7, 4.7, -2.85, 2.85), PLUML)
    box([-5.05, 0.8, -2.95], [5.05, 1.1, 2.95], GOLD)
    # Lapel plates either side of the collar: three stepped lames, each with a gold lip
    for side in (-1, 1):
        for i, (y0, y1) in enumerate(((1.1, 2.9), (2.9, 4.7), (4.7, 6.5))):
            x0, x1 = side * (2.5 + i * 0.25), side * (4.55 - i * 0.2)
            box([min(x0, x1), y0, -3.3 - i * 0.05], [max(x0, x1), y1, -2.75], PLUML)
            box([min(x0, x1) - 0.05, y1 - 0.3, -3.4 - i * 0.05], [max(x0, x1) + 0.05, y1, -2.8], GOLD)
            box([min(x0, x1) + 0.3, y0 + 0.3, -3.45 - i * 0.05], [max(x0, x1) - 0.3, y1 - 0.5, -3.3 - i * 0.05], PLUMD)
    # The crossing collar: crimson over crimson, each strap edged in raised gold, with gold buttons down it
    box([-1.2, -0.2, -2.9], [1.2, 3.4, -2.75], GOLDL)
    part.bar([-2.9, -0.3, -3.0], [1.9, 8.4, -3.0], 1.7, 0.4, GLOW)
    part.bar([-3.55, -0.3, -3.1], [1.3, 8.4, -3.1], 0.35, 0.25, GOLD)
    part.bar([-2.2, -0.3, -3.1], [2.5, 8.4, -3.1], 0.35, 0.25, GOLD)
    part.bar([2.9, -0.3, -2.95], [0.3, 4.6, -2.95], 1.6, 0.35, GLOWHOT)
    part.bar([2.3, -0.3, -3.1], [-0.3, 4.6, -3.1], 0.3, 0.2, GOLD)
    for t in (0.2, 0.4, 0.6, 0.8):
        x, y = -2.9 + 4.8 * t, -0.3 + 8.7 * t
        part.block([x, y, -3.3], [0.55, 0.55, 0.35], GOLDL, 45)
    # Upper body detail: ribbed abdomen lames, side ribs, rivets on the yoke, and stepped chest plates under the collar
    for k, y in enumerate((6.4, 7.3, 8.2)):
        w = 4.45 - k * 0.05
        box([-w, y, -3.0], [w, y + 0.7, -2.7], PLUML)
        box([-w + 0.2, y + 0.55, -3.1], [w - 0.2, y + 0.75, -2.95], GOLDD)
        for x in (-3.5, -2.2, 2.2, 3.5):
            box([x - 0.2, y + 0.15, -3.15], [x + 0.2, y + 0.5, -3.0], GOLDL)
    for sx in (-1, 1):
        for k in range(5):
            y = 1.2 + k * 1.55
            box([sx * 4.35, y, -2.2], [sx * 4.95, y + 0.9, 2.2], PLUML if k % 2 == 0 else PLUMD)
            box([sx * 4.9, y + 0.2, -1.6], [sx * 5.1, y + 0.6, 1.6], GOLDD)
        # chest plate: a framed panel with a crimson inlay and stepped corner studs
        cx0, cx1 = sorted((sx * 0.9, sx * 4.2))
        box([cx0, 4.0, -3.05], [cx1, 6.2, -2.8], PLUMD)
        box([cx0 + 0.25, 4.25, -3.2], [cx1 - 0.25, 5.95, -3.05], PLUML)
        box([cx0 + 0.7, 4.75, -3.3], [cx1 - 0.7, 5.45, -3.2], GLOW)
        for yy in (4.05, 5.65):
            for xx in (cx0 + 0.1, cx1 - 0.5):
                box([xx, yy, -3.3], [xx + 0.4, yy + 0.4, -3.1], GOLDL)
    for x in range(-4, 5):
        box([x * 1.1 - 0.25, -0.1, -3.2], [x * 1.1 + 0.25, 0.9, -2.9], GOLDL)
    box([-4.4, 3.3, 2.8], [4.4, 3.6, 3.0], GOLD)
    box([-4.2, 5.3, 2.8], [4.2, 5.6, 3.0], GOLD)
    # A cord of fang pendants at the neck, each a stepped tooth
    pendants = new_hanger(hang, "body", (0.0, 0.1, -3.3), 0.5, 0.0)
    for x, drop in ((-2.4, 1.2), (-1.2, 1.9), (0.0, 2.6), (1.2, 1.9), (2.4, 1.2)):
        pendants.box([x - 0.4, 0.1, -3.35], [x + 0.4, 0.1 + drop, -3.15], GOLDL)
        pendants.box([x - 0.25, 0.1 + drop, -3.3], [x + 0.25, 0.1 + drop + 0.6, -3.18], GOLDL)
    # The sash: a crimson wrap over a gold belt, a stepped buckle, a knot at the left hip and long ends, a token at the right
    box([-4.6, 9.4, -2.8], [4.6, 12.4, 0.0], GLOW)
    box([-4.6, 9.4, 0.0], [4.6, 12.4, 2.8], PLUM)
    box([-4.75, 9.3, -2.95], [4.75, 9.8, 2.95], GOLD)
    box([-4.75, 12.0, -2.95], [4.75, 12.5, 2.95], GOLD)
    box([-4.7, 10.6, -2.9], [4.7, 11.2, 2.9], GOLDD)
    for x in (-3.6, -2.4, 2.4, 3.6):
        box([x - 0.3, 10.5, -3.15], [x + 0.3, 11.3, -2.85], GOLDL)
    part.block([0, 10.9, -3.0], [3.0, 3.0, 0.35], GOLD, 45)
    part.block([0, 10.9, -3.25], [2.2, 2.2, 0.35], PLUML, 45)
    part.block([0, 10.9, -3.5], [1.4, 1.4, 0.35], GOLD, 45)
    part.block([0, 10.9, -3.7], [0.6, 0.6, 0.3], GOLDL, 45)
    part.block([-3.2, 10.8, -3.0], [2.2, 2.2, 1.0], GLOW, 45)
    part.block([-3.2, 10.8, -3.5], [1.2, 1.2, 0.6], GLOWHOT, 45)
    for dx, tilt in ((-0.9, 28), (0.9, -28)):
        part.block([-3.2 + dx, 10.5, -3.4], [1.4, 0.8, 0.6], GLOW, tilt)
    for i, (x0, x1, yb) in enumerate(((-3.7, -4.5, 22.0), (-2.9, -2.8, 20.2))):
        end = new_hanger(hang, "body", (x0, 11.8, -3.2), 1.0 - i * 0.12, 1.7 * i)
        n = 12
        wid = 1.5 - i * 0.2
        for k in range(n):
            t0, t1 = k / n, (k + 1) / n
            ya, yb2 = 11.8 + (yb - 11.8) * t0, 11.8 + (yb - 11.8) * t1 + 0.05
            xc = x0 + (x1 - x0) * (t0 + t1) / 2
            w = wid * (1.0 - 0.18 * t0)
            z = -3.2 - 0.1 * (k % 2)
            end.box([xc - w / 2, ya, z - 0.15], [xc + w / 2, yb2, z + 0.15], GLOW if k % 2 == 0 else GLOWHOT)
            end.box([xc - w / 2 - 0.2, ya, z - 0.1], [xc - w / 2, yb2, z + 0.2], GOLD)
            end.box([xc + w / 2, ya, z - 0.1], [xc + w / 2 + 0.2, yb2, z + 0.2], GOLD)
            end.box([xc - w / 2 + 0.2, ya + 0.1, z - 0.3], [xc + w / 2 - 0.2, ya + 0.3, z - 0.15], GOLDD)
            if k % 3 == 1:
                end.box([xc - 0.2, ya + 0.35, z - 0.35], [xc + 0.2, ya + 0.8, z - 0.15], GOLDL)
            if k % 4 == 2:
                end.box([xc - w / 2 - 0.25, ya, z - 0.2], [xc + w / 2 + 0.25, ya + 0.3, z + 0.25], PLUML)
        end.box([x0 - wid / 2 - 0.3, 11.7, -3.55], [x0 + wid / 2 + 0.3, 12.8, -3.1], GOLD)
        end.box([x0 - 0.3, 11.9, -3.75], [x0 + 0.3, 12.6, -3.55], GOLDL)
        end.box([x1 - 0.9, yb, -3.55], [x1 + 0.9, yb + 0.7, -3.0], GOLD)
        end.box([x1 - 0.7, yb + 0.7, -3.5], [x1 + 0.7, yb + 1.5, -3.1], GOLDD)
        for f in (-0.6, -0.2, 0.2, 0.6):
            end.box([x1 + f - 0.1, yb + 1.5, -3.4], [x1 + f + 0.1, yb + 3.0 - abs(f), -3.25], GLOWHOT)
            end.box([x1 + f - 0.12, yb + 3.0 - abs(f), -3.42], [x1 + f + 0.12, yb + 3.4 - abs(f), -3.23], GOLDL)
    token = new_hanger(hang, "body", (3.9, 11.8, -3.0), 0.7, 3.1)
    token.box([3.3, 11.8, -3.1], [4.5, 13.0, -2.8], GOLDD)
    token.box([3.5, 13.0, -3.25], [4.3, 14.8, -2.9], GOLD)
    token.box([3.65, 14.8, -3.3], [4.15, 15.6, -3.0], GOLDL)
    # The belt, built up: plates along the gold band with studs, a scalloped lower edge, chain swags from the buckle,
    # pouches at the hips and charms on short chains
    for k in range(-4, 5):
        if abs(k) < 2:
            continue
        box([k * 1.05 - 0.45, 10.0, -3.0], [k * 1.05 + 0.45, 11.8, -2.8], PLUML)
        box([k * 1.05 - 0.4, 10.1, -3.12], [k * 1.05 + 0.4, 10.4, -3.0], GOLDD)
        box([k * 1.05 - 0.4, 11.4, -3.12], [k * 1.05 + 0.4, 11.7, -3.0], GOLDD)
        box([k * 1.05 - 0.15, 10.7, -3.2], [k * 1.05 + 0.15, 11.1, -3.0], GOLDL)
    for sx in (-1, 1):
        for k in range(1, 5):
            box([sx * 4.62, 10.0, -2.2 + k * 1.0 - 0.45], [sx * 4.95, 11.8, -2.2 + k * 1.0 + 0.45], PLUML)
            box([sx * 4.9, 10.8, -2.2 + k * 1.0 - 0.15], [sx * 5.05, 11.1, -2.2 + k * 1.0 + 0.15], GOLDL)
        # a pouch with a flap and a stud at each hip
        box([sx * 4.9, 11.9, -1.6], [sx * 6.0, 14.4, 0.2], PLUM)
        box([sx * 4.85, 11.9, -1.7], [sx * 6.1, 12.9, 0.3], PLUML)
        box([sx * 4.8, 12.75, -1.75], [sx * 6.15, 13.0, 0.35], GOLDD)
        box([sx * 6.0, 12.1, -0.9], [sx * 6.25, 12.6, -0.3], GOLDL)
        box([sx * 5.2, 14.4, -1.5], [sx * 5.9, 14.7, 0.1], GOLDD)
    for k in range(-4, 5):
        box([k * 1.05 - 0.4, 12.5, -3.0], [k * 1.05 + 0.4, 13.1, -2.7], GOLDD)
        box([k * 1.05 - 0.25, 13.1, -2.95], [k * 1.05 + 0.25, 13.5, -2.75], GOLD)
        box([k * 1.05 - 0.4, 12.5, 2.7], [k * 1.05 + 0.4, 13.1, 3.0], GOLDD)
    for sx in (-1, 1):
        prev = (sx * 1.4, 11.7)
        for t in range(1, 6):
            x = sx * (1.4 + 3.0 * t / 5)
            y = 11.7 + 1.5 * math.sin(math.pi * t / 5)
            part.bar([prev[0], prev[1], -3.55], [x, y, -3.55], 0.4, 0.3, GOLDL)
            part.block([x, y, -3.6], [0.5, 0.5, 0.3], GOLD, 45)
            prev = (x, y)
    for n, cx in enumerate((-2.4, 0.0, 2.4)):
        charm = new_hanger(hang, "body", (cx, 12.5, -3.1), 1.0, 0.8 * n)
        charm.bar([cx, 12.5, -3.1], [cx, 14.4, -3.15], 0.25, 0.2, GOLDL)
        charm.block([cx, 15.0, -3.2], [1.1, 1.1, 0.35], GOLD, 45)
        charm.block([cx, 15.0, -3.45], [0.55, 0.55, 0.3], GOLDL, 45)
        charm.box([cx - 0.2, 15.7, -3.3], [cx + 0.2, 16.4, -3.1], GOLDD)
    # A bow at the back of the sash, with two ends
    for sx in (-1, 1):
        part.block([sx * 1.1, 10.8, 3.2], [1.6, 1.8, 0.7], PLUML, sx * 24)
        part.block([sx * 1.1, 10.8, 3.5], [0.9, 1.0, 0.4], GOLDD, sx * 24)
        tail = new_hanger(hang, "body", (sx * 0.6, 11.4, 3.3), 0.95, 2.2 + sx)
        tail.bar([sx * 0.6, 11.4, 3.3], [sx * 1.1, 15.8, 3.4], 1.0, 0.35, PLUML)
        tail.box([sx * 1.1 - 0.5, 15.8, 3.25], [sx * 1.1 + 0.5, 16.6, 3.6], GOLD)
    box([-0.5, 10.3, 3.0], [0.5, 11.5, 3.6], GOLD)
    # The skirt: three hanging tiers of plate, front and back, each a little shorter and edged in raised gold
    for x0, x1 in ((-4.5, -1.7), (1.7, 4.5)):
        for z0, z1, out in ((-2.75, -2.45, -1), (2.45, 2.75, 1)):
            panel = new_hanger(hang, "body", ((x0 + x1) / 2, 12.4, (z0 + z1) / 2), 0.45, 0.9 * (x0 > 0) + 1.8 * (out > 0))
            for i, (y0, y1) in enumerate(((12.4, 14.0), (14.0, 15.4), (15.4, 16.6))):
                shrink = i * 0.25
                a0, a1 = x0 + shrink, x1 - shrink
                lo, hi = (z0 - 0.1 * i, z1) if out < 0 else (z0, z1 + 0.1 * i)
                panel.box([a0, y0, lo], [a1, y1, hi], PLUML if i % 2 else PLUM)
                panel.box([a0 - 0.05, y1 - 0.3, lo - 0.1 if out < 0 else lo], [a1 + 0.05, y1, hi + 0.1 if out > 0 else hi], GOLDD)
                panel.box([a0 + 0.1, y0, lo - 0.12 if out < 0 else lo], [a1 - 0.1, y0 + 0.3, hi + 0.12 if out > 0 else hi], PLUMD)
    # The back: a stepped backplate, a spine of stacked blocks with gold caps, side lames, the serpent
    for i, (y0, y1) in enumerate(((0.3, 3.3), (3.3, 6.3), (6.3, 9.3))):
        w = 4.3 - i * 0.2
        box([-w, y0, 2.6], [w, y1, 3.2], PLUML if i % 2 == 0 else PLUM)
        box([-w - 0.05, y1 - 0.3, 2.55], [w + 0.05, y1, 3.3], GOLD)
    for i, y in enumerate((0.6, 2.6, 4.6, 6.6, 8.6)):
        box([-0.8 + i * 0.08, y, 3.2], [0.8 - i * 0.08, y + 1.5, 3.7], PLUML)
        box([-0.55 + i * 0.08, y + 1.5, 3.2], [0.55 - i * 0.08, y + 1.8, 3.75], GOLD)
    for side in (-1, 1):
        for i, y in enumerate((1.0, 3.8, 6.6)):
            box([side * 2.0, y, 3.2], [side * 4.0, y + 2.2, 3.5], PLUML if i % 2 else PLUM)
            box([side * 2.0, y + 1.9, 3.2], [side * 4.0, y + 2.2, 3.6], GOLD)
    # Curving horns on the back, in dark plum with gold rings
    r = Robe(part)
    for side in (-1, 1):
        box([side * 1.9 - 1.1, 2.1, 3.0], [side * 1.9 + 1.1, 4.3, 3.6], GOLDD)
        box([side * 1.9 - 0.85, 2.35, 3.5], [side * 1.9 + 0.85, 4.05, 4.1], GOLD)
        horn(r, (side * 1.9, 25.8, 3.8), (side * 3.8, 26.6, 4.5), (side * 3.4, 29.0, 6.5), 1.25, PLUMD, 28,
             control2=(side * 4.4, 30.4, 5.5))
        box([side * 1.9 - 0.95, 6.35, 3.0], [side * 1.9 + 0.95, 8.25, 3.55], GOLDD)
        box([side * 1.9 - 0.7, 6.6, 3.5], [side * 1.9 + 0.7, 8.0, 4.05], GOLD)
        horn(r, (side * 1.9, 22.2, 3.8), (side * 3.4, 22.8, 4.5), (side * 3.0, 25.0, 6.3), 1.05, PLUMD, 28,
             control2=(side * 4.0, 26.2, 5.5))
    return part.quads


def arm(side, hang):
    """The right arm is drawn at x -3 to 1; the left is its mirror. A slim sleeve, finely layered in plate and ridges."""
    part = Part()
    box, tier, slab = mirrored(part, side)
    # Mantle: three narrow overlapping lames over the shoulder, each edged in dark bronze, with studs along the crest
    for i, (y0, y1, out) in enumerate(((-3.0, -2.2, 0.0), (-2.3, -1.6, 0.2), (-1.7, -1.0, 0.4))):
        box([-4.0 - out, y0, -2.7 - out * 0.2], [1.4 + out * 0.2, y1, 2.7 + out * 0.2], PLUML if i % 2 == 0 else PLUM)
        box([-4.1 - out, y1 - 0.22, -2.8 - out * 0.2], [1.5 + out * 0.2, y1, 2.8 + out * 0.2], GOLDD)
        box([-3.95 - out, y0, -2.75 - out * 0.2], [1.35 + out * 0.2, y0 + 0.2, 2.75 + out * 0.2], PLUMD)
    box([-4.5, -3.0, -2.2], [-3.9, -0.8, 2.2], GOLDD)
    for z in (-1.6, -0.5, 0.6, 1.7):
        box([-4.4, -3.3, z - 0.25], [-3.9, -3.0, z + 0.25], GOLDL)
    # One horn off each shoulder, rising and then bending back and down, on a stepped base
    r = Robe(part, mirror=1 if side == -1 else -1, shift=(4.1 if side == -1 else -4.1, -2.0))
    box([-3.9, -3.5, -1.7], [-2.1, -2.5, 1.7], GOLDD)
    box([-3.7, -3.9, -1.4], [-2.3, -3.4, 1.4], GOLD)
    horn(r, (-7.1, 29.3, 0.0), (-7.4, 31.6, 0.6), (-4.6, 24.2, 8.6), 1.45, PLUMD, 30, control2=(-6.4, 33.6, 4.6))
    # Upper arm: slim black core, six fine bands (bronze lip, steel, shadow groove), plates and straps
    box([-3.35, -0.9, -2.4], [1.35, 5.0, 2.4], PLUM)
    for y in (-0.6, 0.35, 1.3, 2.25, 3.2, 4.15):
        box([-3.55, y, -2.6], [1.55, y + 0.22, 2.6], GOLDD)
        box([-3.5, y + 0.22, -2.55], [1.5, y + 0.55, 2.55], PLUML)
        box([-3.45, y + 0.55, -2.5], [1.45, y + 0.72, 2.5], PLUMD)
    for z0, z1, d in ((-3.0, -2.5, 1), (2.5, 3.0, -1)):
        box([-2.7, 0.0, z0], [0.7, 4.4, z1], PLUML)
        box([-2.45, 0.3, z0 - 0.08 if d > 0 else z0], [0.45, 4.1, z1 + (0.08 if d < 0 else 0)], GOLDD)
        box([-2.2, 0.6, z0 - 0.16 if d > 0 else z0], [0.2, 3.8, z1 + (0.16 if d < 0 else 0)], PLUMD)
        box([-0.7, 0.8, z0 - 0.24 if d > 0 else z0], [-0.3, 3.6, z1 + (0.24 if d < 0 else 0)], GLOW)
        for y in (0.2, 4.0):
            for x in (-2.55, 0.55):
                box([x - 0.15, y, z0 - 0.2 if d > 0 else z1], [x + 0.15, y + 0.35, z0 if d > 0 else z1 + 0.2], GOLDL)
    for i, (y0, y1) in enumerate(((0.0, 1.6), (1.6, 3.0), (3.0, 4.4))):
        box([-4.1 - 0.1 * (2 - i), y0, -1.5 + i * 0.15], [-3.5, y1, 1.5 - i * 0.15], PLUML)
        box([-4.15 - 0.1 * (2 - i), y1 - 0.2, -1.5 + i * 0.15], [-3.5, y1, 1.5 - i * 0.15], GOLDD)
    for dx in (-3.05, 1.05):
        box([dx - 0.25, -0.7, -2.7], [dx + 0.25, 4.7, -2.45], GOLDD)
    # Elbow guard: a stepped pyramid with studs at its corners
    box([-4.3, 1.6, -1.6], [-3.6, 4.4, 1.6], PLUML)
    box([-4.7, 2.2, -1.1], [-4.3, 3.8, 1.1], GOLDD)
    box([-4.9, 2.8, -0.5], [-4.7, 3.2, 0.5], GOLDL)
    for y, z in ((1.8, -1.3), (1.8, 1.3), (4.0, -1.3), (4.0, 1.3)):
        box([-4.5, y, z - 0.2], [-4.2, y + 0.3, z + 0.2], GOLDL)
    # Cuff: crimson, flaring a little, between bronze rims, with a short fringe
    box([-3.6, 4.8, -2.6], [1.6, 5.1, 2.6], GOLDD)
    cuff = new_hanger(hang, "right_arm" if side == -1 else "left_arm", (side * 1.0, 4.95, 0.0), 0.3, 0.7 if side == -1 else 1.9)
    cbox, ctier, _s = mirrored(cuff, side)
    ctier(4.95, 6.6, (-3.5, 1.5, -2.5, 2.5), (-3.95, 1.95, -2.9, 2.9), GLOW)
    cbox([-4.1, 6.4, -3.05], [2.1, 6.75, 3.05], GOLDD)
    cbox([-4.0, 6.0, -2.95], [2.0, 6.15, 2.95], PLUMD)
    fringe = new_hanger(hang, "right_arm" if side == -1 else "left_arm", (side * 1.0, 6.75, -2.9),
                        0.8, 1.3 if side == -1 else 2.6)
    fbox, _t, _s = mirrored(fringe, side)
    for x in (-3.2, -2.0, -0.8, 0.4, 1.4):
        fbox([x - 0.25, 6.75, -3.0], [x + 0.25, 7.5, -2.8], GLOWHOT)
        fbox([x - 0.25, 7.5, -3.0], [x + 0.25, 7.75, -2.8], GOLD)
    # Gauntlet: a narrowing forearm in five ringed segments, a ridge of lames outside, a plate on the back, a vambrace in front
    tier(6.9, 10.4, (-3.15, 1.15, -2.25, 2.25), (-2.85, 0.85, -1.95, 1.95), PLUM)
    for i, y in enumerate((7.15, 7.9, 8.65, 9.4)):
        inset = i * 0.05
        box([-3.3 + inset, y, -2.4 + inset], [1.3 - inset, y + 0.2, 2.4 - inset], GOLDD if i % 2 == 0 else PLUML)
        box([-3.25 + inset, y + 0.2, -2.35 + inset], [1.25 - inset, y + 0.4, 2.35 - inset], PLUMD)
    for i, (y0, y1) in enumerate(((7.1, 8.2), (8.2, 9.3), (9.3, 10.3))):
        box([-3.7 - 0.12 * (2 - i), y0, -1.5 + i * 0.15], [-3.15, y1, 1.5 - i * 0.15], PLUML)
        box([-3.75 - 0.12 * (2 - i), y1 - 0.2, -1.5 + i * 0.15], [-3.15, y1, 1.5 - i * 0.15], GOLDD)
    for i, (y0, y1) in enumerate(((7.1, 8.5), (8.5, 9.9))):
        box([-2.5, y0, 2.25], [0.5, y1, 2.55 + 0.1 * i], PLUML if i == 0 else PLUM)
        box([-2.5, y1 - 0.22, 2.25], [0.5, y1, 2.65 + 0.1 * i], GOLDD)
    box([-2.5, 7.2, -2.7], [0.5, 10.1, -2.25], PLUML)
    box([-2.25, 7.5, -2.8], [0.25, 9.8, -2.7], PLUMD)
    box([-1.3, 7.7, -2.9], [-0.7, 9.6, -2.8], GLOW)
    for y in (7.3, 9.7):
        for x in (-2.35, 0.35):
            box([x - 0.15, y, -2.9], [x + 0.15, y + 0.35, -2.7], GOLDL)
    # The dragon's head on the back of the hand, a little smaller, standing off the vambrace
    dz = 0.35
    box([-1.8, 8.1, -3.3 + dz], [-0.2, 10.0, -2.85 + dz], PLUMD)
    box([-1.45, 8.7, -3.7 + dz], [-0.55, 9.7, -3.3 + dz], PLUML)
    box([-1.6, 9.7, -3.8 + dz], [-0.4, 10.15, -3.3 + dz], PLUMD)
    box([-1.5, 9.5, -3.85 + dz], [-0.5, 9.7, -3.8 + dz], GOLDL)
    box([-1.95, 8.2, -3.5 + dz], [-1.65, 9.0, -3.25 + dz], PLUML)
    box([-0.35, 8.2, -3.5 + dz], [-0.05, 9.0, -3.25 + dz], PLUML)
    for x in (-1.75, -0.15):
        box([x, 8.15, -3.55 + dz], [x + 0.3, 8.5, -3.4 + dz], EYE)
    box([-1.05, 7.4, -3.35 + dz], [-0.95, 8.2, -3.1 + dz], GOLD)
    # Knuckle guard: four small stepped plates, each with a stud
    for i in range(4):
        x0 = -2.85 + i * 0.95
        box([x0, 10.3, -2.4], [x0 + 0.85, 11.1, -1.4], PLUML)
        box([x0 + 0.1, 11.1, -2.2], [x0 + 0.75, 11.45, -1.5], PLUMD)
        box([x0 + 0.28, 10.55, -2.55], [x0 + 0.58, 10.85, -2.4], GOLD)
    box([-3.1, 10.2, -2.5], [1.1, 10.45, 2.5], GOLDD)
    return part.quads


def shell(box, low, high):
    """A solid core under the plates, so no part of the wearer shows between them."""
    part = Part()
    part.box(low, high, PLUMD)
    box.extend(part.quads)


def build():
    hang = []
    parts = {"body": body(hang)}
    for name, side in (("right_arm", -1), ("left_arm", 1)):
        sleeve = arm(side, hang)
        shell(sleeve, [-3.1 if side == -1 else -1.1, -2.4, -2.1], [1.1 if side == -1 else 3.1, 10.6, 2.1])
        parts[name] = sleeve
    parts["hangers"] = [{"group": h["group"], "pivot": h["pivot"], "weight": h["weight"], "phase": h["phase"],
                         "quads": h["part"].quads} for h in hang]
    return parts


def paint():
    """The palette: a flat cell for each material, with a little grain so the plates are not flat."""
    rows = []
    for y in range(SIZE):
        row = []
        for x in range(SIZE):
            index = (y // CELL) * 4 + x // CELL if x < 32 and y < 32 else -1
            r, g, b = COLOURS.get(index, (0, 0, 0))
            grain = 7 if (x // 2 + y // 2) % 2 else 0
            if index in GLOWING:
                grain = 0
            r, g, b = (min(255, c + grain) for c in (r, g, b))
            row.append(bytes((r, g, b, 255 if index in COLOURS else 0)))
        rows.append(row)
    for x0, y0, art in PATTERNS.values():
        for dy, line in enumerate(art):
            for dx, letter in enumerate(line):
                r, g, b = COLOURS[LETTERS[letter]]
                rows[y0 + dy][x0 + dx] = bytes((r, g, b, 255))
    return rows


def project(parts):
    """The same shape as Blockbench meshes, standing on the ground the way a player would wear it."""
    pivots = {"body": (0, 0, 0), "right_arm": (-5, 2, 0), "left_arm": (5, 2, 0)}
    elements = []
    flat = {k: v for k, v in parts.items() if k != "hangers"}
    for n, h in enumerate(parts["hangers"]):
        flat[f"hang_{n}_{h['group']}"] = h["quads"]
        pivots[f"hang_{n}_{h['group']}"] = pivots[h["group"]]
    for part, quads in flat.items():
        vertices, faces = {}, {}
        for i, quad in enumerate(quads):
            keys, uvs = [], {}
            for j, (x, y, z, u, v) in enumerate(quad["vertices"]):
                key = f"v{i}_{j}"
                px, py, pz = (x + pivots[part][0], y + pivots[part][1], z + pivots[part][2])
                vertices[key] = [round(px, 3), round(24 - py, 3), round(pz, 3)]
                uvs[key] = [round(u * SIZE, 3), round(v * SIZE, 3)]
                keys.append(key)
            # Triangles repeat their last corner
            unique = keys[:3] if vertices[keys[-1]] == vertices[keys[-2]] else keys
            faces[f"f{i}"] = {"vertices": unique, "uv": {k: uvs[k] for k in unique}, "texture": 0}
        elements.append({"name": part, "type": "mesh", "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, part)),
                         "origin": [0, 0, 0], "rotation": [0, 0, 0], "vertices": vertices, "faces": faces})
    png = "data:image/png;base64," + base64.b64encode(TEXTURE.read_bytes()).decode("ascii")
    return {"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False},
            "name": "symphony_of_ember", "resolution": {"width": SIZE, "height": SIZE}, "elements": elements,
            "outliner": [e["uuid"] for e in elements],
            "textures": [{"name": "symphony.png", "id": "0", "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, "texture")),
                          "width": SIZE, "height": SIZE, "uv_width": SIZE, "uv_height": SIZE, "source": png}]}


def main():
    write_png(TEXTURE, paint())
    parts = build()
    OUT.write_text(json.dumps(parts, separators=(",", ":")) + "\n", encoding="utf-8")
    PROJECT.write_text(json.dumps(project(parts)) + "\n", encoding="utf-8")
    print("wrote", OUT.name, {part: len(quads) for part, quads in parts.items() if part != "hangers"}, len(parts["hangers"]),
          "hanging pieces and", PROJECT.name)


if __name__ == "__main__":
    main()
